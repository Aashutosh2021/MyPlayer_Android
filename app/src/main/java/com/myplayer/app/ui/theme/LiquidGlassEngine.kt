package com.myplayer.app.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Live ambient backdrops for the Liquid Glass 3rd UI Theme Mode.
 * Each preset pairs flowing silk/prism geometry with a matching luminous accent.
 */
enum class LiquidGlassBackdrop(
    val key: String,
    val displayName: String,
    val modeIndex: Int,
    val primaryAccent: Color,
    val swatchColors: List<Color>
) {
    EMERALD_SILK(
        key = "emerald_silk",
        displayName = "Emerald Silk",
        modeIndex = 0,
        primaryAccent = Color(0xFFFF6B2B),
        swatchColors = listOf(Color(0xFF041407), Color(0xFF15701A), Color(0xFFAEE85C))
    ),
    AMBER_SILK(
        key = "amber_silk",
        displayName = "Amber Silk",
        modeIndex = 1,
        primaryAccent = Color(0xFFFF7A2F),
        swatchColors = listOf(Color(0xFF1C0A02), Color(0xFFA8510F), Color(0xFFFFC75C))
    ),
    OBSIDIAN_PRISM(
        key = "obsidian_prism",
        displayName = "Obsidian Prism",
        modeIndex = 2,
        primaryAccent = Color(0xFFFF5A1F),
        swatchColors = listOf(Color(0xFF06070A), Color(0xFF1A1D26), Color(0xFFFF5A1F))
    );

    companion object {
        fun fromKey(key: String?): LiquidGlassBackdrop =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EMERALD_SILK
    }
}

/**
 * Shared frame-synchronized state between [LiquidGlassBackdropLayer] and every
 * [Modifier.liquidGlassSurface] card/pill/dock on screen.
 *
 * Because Android's per-node RenderEffect cannot sample pixels behind a composable,
 * every Liquid Glass surface reads [phase], [screenWidthPx], and [screenHeightPx]
 * along with its own root screen position to refract the exact silk waves passing
 * directly underneath it in real time at 60–120fps.
 */
object LiquidGlassClock {
    var phase by mutableFloatStateOf(0f)
    var screenWidthPx by mutableFloatStateOf(1080f)
    var screenHeightPx by mutableFloatStateOf(2400f)
}

/**
 * Shared AGSL silk wave field used identically by both the full-screen backdrop
 * and every refracting Liquid Glass surface.
 */
private const val SILK_FIELD_AGSL_FN = """
float3 sampleSilk(float2 screenCoord, float2 res, float timeVal, float mode) {
    float2 uv = screenCoord / max(res, float2(1.0));
    float aspect = res.x / max(res.y, 1.0);
    float2 p = (uv - 0.5) * float2(aspect, 1.0) * 2.15;
    float t = timeVal * 0.45;

    float w1 = sin(p.x * 3.1 + p.y * 1.45 + t + sin(p.y * 2.35 - t * 0.75) * 1.15);
    float w2 = cos(p.x * 2.15 - p.y * 2.65 - t * 0.65 + cos(p.x * 1.85 + t) * 0.90);
    float w3 = sin((p.x + p.y) * 4.2 + w1 * 1.4 - t * 0.50);

    float ridge = pow(clamp(0.5 + 0.5 * sin(w1 * 2.15 + w2 * 1.55 + w3 * 0.65), 0.0, 1.0), 1.45);
    float sheen = pow(clamp(0.5 + 0.5 * cos(w1 * 3.4 - w2 * 2.0), 0.0, 1.0), 4.2);

    float3 deepCol;
    float3 midCol;
    float3 hiCol;

    if (mode < 0.5) {
        // Emerald Silk
        deepCol = float3(0.012, 0.068, 0.020);
        midCol  = float3(0.078, 0.420, 0.095);
        hiCol   = float3(0.660, 0.940, 0.360);
    } else if (mode < 1.5) {
        // Amber Silk
        deepCol = float3(0.105, 0.038, 0.010);
        midCol  = float3(0.640, 0.300, 0.055);
        hiCol   = float3(0.990, 0.760, 0.340);
    } else {
        // Obsidian Prism
        deepCol = float3(0.025, 0.028, 0.038);
        midCol  = float3(0.110, 0.125, 0.165);
        hiCol   = float3(0.980, 0.350, 0.110);
    }

    float3 col = mix(deepCol, midCol, smoothstep(0.08, 0.78, ridge));
    col = mix(col, hiCol, smoothstep(0.56, 1.0, sheen) * (mode > 1.5 ? 0.55 : 0.84));
    float vig = 1.0 - smoothstep(0.45, 1.25, length(uv - 0.5) * 1.35) * 0.28;
    return col * vig;
}
"""

/**
 * AGSL shader for the full-screen animated silk / prism backdrop (Android 13+ / API 33+).
 */
private const val LIQUID_SILK_BACKDROP_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uMode;
""" + SILK_FIELD_AGSL_FN + """
half4 main(float2 fragCoord) {
    return half4(sampleSilk(fragCoord, uRes, uTime, uMode), 1.0);
}
"""

/**
 * True optical Liquid Glass surface AGSL shader (Android 13+ / API 33+):
 * 1. Evaluates the exact live silk field at `uTopLeft + fragCoord` (synchronized to screen space).
 * 2. Computes a rounded-box SDF meniscus bevel (`rimBend`) + convex liquid dome (`lensDome`)
 *    so silk waves visibly bend, curl, and magnify through every glass edge as you scroll.
 * 3. Applies 3-channel RGB chromatic wavelength dispersion along curved rims.
 * 4. Composites real glossy glass reflections: a scroll-reactive diagonal studio reflection band,
 *    wet top meniscus sheen, inner caustic concentration, and dual-directional Fresnel specular rims.
 */
private const val LIQUID_GLASS_SURFACE_AGSL = """
uniform float2 uSize;
uniform float2 uTopLeft;
uniform float2 uScreenRes;
uniform float uTime;
uniform float uMode;
uniform float uRadius;
uniform float uRefract;
uniform float uDispersion;
uniform float4 uTint;
""" + SILK_FIELD_AGSL_FN + """
float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 sdGrad(float2 p, float2 b, float r) {
    float e = 0.90;
    float dx = sdRoundedBox(p + float2(e, 0.0), b, r) - sdRoundedBox(p - float2(e, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, e), b, r) - sdRoundedBox(p - float2(0.0, e), b, r);
    return normalize(float2(dx, dy) + float2(1e-5));
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float rad = min(uRadius, min(halfSize.x, halfSize.y));
    float2 local = fragCoord - halfSize;
    float d = sdRoundedBox(local, halfSize, rad);

    if (d > 1.0) {
        return half4(0.0);
    }

    float distFromEdge = max(-d, 0.0);
    float minHalf = min(halfSize.x, halfSize.y);
    float bevelWidth = clamp(minHalf * 0.48, 12.0, 34.0);
    float edgeNorm = clamp(1.0 - distFromEdge / max(bevelWidth, 1.0), 0.0, 1.0);
    float bevelCurve = pow(edgeNorm, 2.0);

    float2 grad = sdGrad(local, halfSize, rad);

    // 1. Physical Liquid Meniscus Refraction + Interior Convex Lens Dome
    float2 rimBend = grad * (bevelCurve * 52.0 * uRefract);
    float2 domeBend = (local / halfSize) * (12.0 * uRefract);
    float2 totalOffset = rimBend + domeBend;

    float2 screenPos = uTopLeft + fragCoord;

    // 2. Chromatic Wavelength Dispersion (3-channel R/G/B split along curved glass bevel, fast 1-sample interior)
    float3 refracted;
    if (bevelCurve > 0.015) {
        float disp = (bevelCurve * 0.40 + 0.04) * uDispersion;
        float3 colR = sampleSilk(screenPos - totalOffset * (1.0 + disp), uScreenRes, uTime, uMode);
        float3 colG = sampleSilk(screenPos - totalOffset,                uScreenRes, uTime, uMode);
        float3 colB = sampleSilk(screenPos - totalOffset * (1.0 - disp), uScreenRes, uTime, uMode);
        refracted = float3(colR.r, colG.g, colB.b) * 1.20;
    } else {
        refracted = sampleSilk(screenPos - totalOffset, uScreenRes, uTime, uMode) * 1.18;
    }

    // Optical glass body tinting so white foreground text & icons stay crisp
    float tintStrength = clamp(uTint.a * 0.65, 0.14, 0.56);
    float3 glassCol = mix(refracted, uTint.rgb, tintStrength);

    // 3. Real Glass Reflections
    // 3a. Scroll- & position-reactive dual-band glossy studio reflection across upper face
    float2 normLocal = local / max(halfSize, float2(1.0));
    float scrollShift = sin(uTopLeft.y * 0.0028 + uTopLeft.x * 0.0014 + uTime * 0.18) * 0.20;
    float diag = normLocal.x * 0.44 + normLocal.y * 0.89 + scrollShift;
    float mainReflection = smoothstep(-0.16, -0.76, diag) * smoothstep(-1.18, -0.56, diag);
    float crispBand = smoothstep(0.055, 0.0, abs(diag + 0.42)) * 0.20;
    float secondaryStreak = smoothstep(0.04, 0.0, abs(diag - 0.52)) * 0.08;
    glassCol += float3(0.96, 0.99, 1.0) * (mainReflection * 0.24 + crispBand + secondaryStreak);

    // 3b. Wet top meniscus reflection arc + subtle bottom internal bounce
    float yNorm = fragCoord.y / max(uSize.y, 1.0);
    float topWet = smoothstep(0.42, 0.0, yNorm);
    float bottomBounce = smoothstep(0.76, 1.0, yNorm);
    glassCol += float3(1.0) * (topWet * topWet * 0.15);
    glassCol += (refracted * 0.35 + float3(0.18, 0.24, 0.22)) * (bottomBounce * bottomBounce * 0.12);

    // 3c. Inner caustic light concentration just inside the curved meniscus bevel
    float caustic = smoothstep(bevelWidth * 0.96, bevelWidth * 0.20, distFromEdge)
                  * smoothstep(0.0, 4.5, distFromEdge);
    glassCol += (refracted * 0.60 + float3(0.24, 0.32, 0.28)) * (caustic * 0.34);

    // 3d. Dual-directional Fresnel Specular Rim + Prismatic Edge Glint
    float2 l1 = normalize(float2(-0.62, -0.78)); // Top-left key light
    float2 l2 = normalize(float2(0.68, 0.73));   // Bottom-right bounce light
    float spec1 = pow(max(dot(-grad, l1), 0.0), 2.2);
    float spec2 = pow(max(dot(-grad, l2), 0.0), 2.6);

    float rimSharp = smoothstep(3.8, 0.0, distFromEdge);
    float rimSoft = smoothstep(10.5, 0.0, distFromEdge);

    // Specular white highlight along curved rim
    glassCol += float3(1.0) * (rimSharp * (0.30 + 0.64 * spec1 + 0.36 * spec2));
    glassCol += float3(0.92, 0.98, 1.0) * (rimSoft * (0.13 * spec1 + 0.09 * spec2));

    // Prismatic rainbow dispersion glint right at the beveled edge
    float3 prism = float3(
        0.5 + 0.5 * sin(grad.x * 3.4 + grad.y * 1.2 + 0.3),
        0.5 + 0.5 * sin(grad.x * 3.4 + grad.y * 1.2 + 2.4),
        0.5 + 0.5 * sin(grad.x * 3.4 + grad.y * 1.2 + 4.5)
    );
    glassCol += prism * (rimSharp * 0.34 * uDispersion);

    // Crisp outer edge separation
    float edgeAlpha = smoothstep(0.8, -0.6, d);
    return half4(clamp(glassCol, 0.0, 1.0), half(edgeAlpha));
}
"""

/**
 * Full-screen animated optical silk / prism backdrop rendered behind the app when
 * [AppUiTheme.LIQUID_GLASS] is active. Drives [LiquidGlassClock] so every floating
 * glass surface refracts the exact live waves directly behind it.
 */
@Composable
fun LiquidGlassBackdropLayer(
    backdrop: LiquidGlassBackdrop = ThemeState.liquidGlassBackdrop,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "liquidSilkTime")
    val phaseState: State<Float> = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 62.83185f, // 20 * PI seamless slow drift
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 48_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "silkPhase"
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember {
            runCatching { RuntimeShader(LIQUID_SILK_BACKDROP_AGSL) }.getOrNull()
        }
        if (shader != null) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .onSizeChanged { sz ->
                        if (sz.width > 0 && sz.height > 0) {
                            LiquidGlassClock.screenWidthPx = sz.width.toFloat()
                            LiquidGlassClock.screenHeightPx = sz.height.toFloat()
                        }
                    }
                    .drawWithCache {
                        shader.setFloatUniform("uRes", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                        val brush = ShaderBrush(shader)
                        onDrawBehind {
                            val currentPhase = phaseState.value
                            LiquidGlassClock.phase = currentPhase
                            shader.setFloatUniform("uTime", currentPhase)
                            shader.setFloatUniform("uMode", backdrop.modeIndex.toFloat())
                            drawRect(brush = brush)
                        }
                    }
            )
            return
        }
    }

    // Android 9–12 graceful fallback: rich luminous multi-layer silk gradient
    val colors = backdrop.swatchColors
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.width > 0 && sz.height > 0) {
                    LiquidGlassClock.screenWidthPx = sz.width.toFloat()
                    LiquidGlassClock.screenHeightPx = sz.height.toFloat()
                }
            }
            .drawWithCache {
                val brush = Brush.linearGradient(
                    colors = listOf(colors[0], colors[1], colors[0], colors[2].copy(alpha = 0.65f), colors[0]),
                    start = Offset(0f, 0f),
                    end = Offset(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                )
                onDrawBehind {
                    LiquidGlassClock.phase = phaseState.value
                    drawRect(brush = brush)
                }
            }
    )
}

/**
 * Optical Liquid Glass surface modifier:
 * - On Android 13+ (API 33+): renders a true synchronized-coordinate AGSL [RuntimeShader]
 *   that physically refracts the live silk backdrop behind this exact box with meniscus edge
 *   bending, convex dome magnification, RGB chromatic dispersion, diagonal studio reflection,
 *   and dual-directional Fresnel specular rims — while keeping child text 100% razor sharp.
 * - On Android 9–12 (API 28–32): renders a rich glossy multi-layer optical glass fill with
 *   diagonal studio reflection sheen, inner caustic highlight, and prismatic rim bevels.
 */
fun Modifier.liquidGlassSurface(
    borderRadius: Dp = 24.dp,
    shape: Shape = RoundedCornerShape(borderRadius),
    tintColor: Color = Color(0x520B150E),
    refractionStrength: Float = 1.0f,
    dispersionStrength: Float = 1.0f,
    elevation: Dp = 14.dp
): Modifier = composed {
    val density = LocalDensity.current
    val isCircle = shape == CircleShape
    val radiusPx = with(density) { borderRadius.toPx() }
    var topLeftInRoot by remember { mutableStateOf(Offset.Zero) }
    val backdropMode = ThemeState.liquidGlassBackdrop.modeIndex.toFloat()

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_SURFACE_AGSL) }.getOrNull()
        } else null
    }

    this
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.50f),
            spotColor = Color.Black.copy(alpha = 0.72f)
        )
        .onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            if (pos != topLeftInRoot) {
                topLeftInRoot = pos
            }
        }
        .clip(shape)
        .drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val maxCorner = minOf(w, h) * 0.5f
            val clampedRad = if (isCircle) maxCorner else radiusPx.coerceAtMost(maxCorner)
            val corner = CornerRadius(clampedRad, clampedRad)
            val strokePx = 1.35.dp.toPx()
            val halfStroke = strokePx / 2f

            val shaderBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                ShaderBrush(agslShader)
            } else {
                null
            }

            // Fallback brushes for Android 9–12 (API 28–32)
            val fallbackBase = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.22f),
                    tintColor.copy(alpha = (tintColor.alpha + 0.26f).coerceAtMost(0.86f)),
                    Color.Black.copy(alpha = 0.44f)
                )
            )
            val fallbackDiagonalReflection = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.09f),
                    Color.Transparent,
                    Color.White.copy(alpha = 0.08f)
                ),
                start = Offset(0f, 0f),
                end = Offset(w * 0.85f, h * 0.75f)
            )
            val fallbackCaustic = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(w * 0.35f, h * 0.25f),
                radius = maxOf(w, h) * 0.75f
            )

            // Crisp prismatic outer specular bevel rendered above content edges
            val rimBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.82f),
                    Color(0x8CB4FFD4),
                    Color.White.copy(alpha = 0.16f),
                    Color(0x7CFF8C3B),
                    Color.White.copy(alpha = 0.50f)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )

            onDrawWithContent {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    agslShader != null &&
                    shaderBrush != null
                ) {
                    agslShader.setFloatUniform("uSize", w, h)
                    agslShader.setFloatUniform("uTopLeft", topLeftInRoot.x, topLeftInRoot.y)
                    agslShader.setFloatUniform(
                        "uScreenRes",
                        LiquidGlassClock.screenWidthPx.coerceAtLeast(1f),
                        LiquidGlassClock.screenHeightPx.coerceAtLeast(1f)
                    )
                    agslShader.setFloatUniform("uTime", LiquidGlassClock.phase)
                    agslShader.setFloatUniform("uMode", backdropMode)
                    agslShader.setFloatUniform("uRadius", clampedRad)
                    agslShader.setFloatUniform("uRefract", refractionStrength)
                    agslShader.setFloatUniform("uDispersion", dispersionStrength)
                    agslShader.setFloatUniform(
                        "uTint",
                        tintColor.red,
                        tintColor.green,
                        tintColor.blue,
                        tintColor.alpha
                    )
                    drawRoundRect(
                        brush = shaderBrush,
                        cornerRadius = corner
                    )
                } else {
                    drawRoundRect(brush = fallbackBase, cornerRadius = corner)
                    drawRoundRect(brush = fallbackDiagonalReflection, cornerRadius = corner)
                    drawRoundRect(brush = fallbackCaustic, cornerRadius = corner)
                }

                drawContent()

                // Razor-sharp outer specular bevel rim
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(
                        (w - strokePx).coerceAtLeast(0f),
                        (h - strokePx).coerceAtLeast(0f)
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = strokePx)
                )
            }
        }
}

/**
 * Applies [liquidGlassSurface] ONLY when [AppUiTheme.LIQUID_GLASS] is active.
 */
fun Modifier.liquidGlassIfActive(
    borderRadius: Dp = 22.dp,
    shape: Shape = RoundedCornerShape(borderRadius),
    tintColor: Color = Color(0x520B150E),
    refractionStrength: Float = 1.0f,
    dispersionStrength: Float = 1.0f,
    elevation: Dp = 12.dp
): Modifier = if (ThemeState.isLiquidGlassTheme) {
    this.liquidGlassSurface(
        borderRadius = borderRadius,
        shape = shape,
        tintColor = tintColor,
        refractionStrength = refractionStrength,
        dispersionStrength = dispersionStrength,
        elevation = elevation
    )
} else {
    this
}

/**
 * Luminous Liquid Glass pill/button modifier with optional accent tint infusion when active.
 */
fun Modifier.liquidGlassPill(
    shape: Shape = CircleShape,
    borderRadius: Dp = 50.dp,
    accentColor: Color? = null,
    active: Boolean = false,
    elevation: Dp = 10.dp
): Modifier {
    if (!ThemeState.isLiquidGlassTheme) return this
    val baseTint = if (active && accentColor != null) {
        Color(
            red = (accentColor.red * 0.55f + 0.04f).coerceIn(0f, 1f),
            green = (accentColor.green * 0.55f + 0.06f).coerceIn(0f, 1f),
            blue = (accentColor.blue * 0.55f + 0.05f).coerceIn(0f, 1f),
            alpha = 0.62f
        )
    } else if (active) {
        Color(0x781B2C22)
    } else {
        Color(0x540B150E)
    }
    return this.liquidGlassSurface(
        borderRadius = borderRadius,
        shape = shape,
        tintColor = baseTint,
        refractionStrength = if (active) 1.15f else 1.0f,
        dispersionStrength = if (active) 1.2f else 1.0f,
        elevation = elevation
    )
}

/**
 * Dialog container fill that adapts to dark optical emerald glass when [AppUiTheme.LIQUID_GLASS] is active.
 */
fun liquidGlassDialogColor(fallback: Color): Color =
    if (ThemeState.isLiquidGlassTheme) Color(0xDC0A140E) else fallback

/**
 * Optical Liquid Glass container modifier tailored for modal dialogs and bottom sheets.
 */
fun Modifier.liquidGlassDialogSurface(
    borderRadius: Dp = 26.dp,
    shape: Shape = RoundedCornerShape(borderRadius),
    tintColor: Color = Color(0x8A0A130E),
    elevation: Dp = 20.dp
): Modifier = if (ThemeState.isLiquidGlassTheme) {
    this.liquidGlassSurface(
        borderRadius = borderRadius,
        shape = shape,
        tintColor = tintColor,
        refractionStrength = 1.15f,
        dispersionStrength = 1.15f,
        elevation = elevation
    )
} else {
    this
}
