package com.myplayer.app.ui.myplayer







import android.content.Context



import androidx.compose.animation.*



import androidx.compose.animation.core.*



import androidx.compose.foundation.*



import androidx.activity.compose.BackHandler



import androidx.compose.foundation.gestures.detectDragGestures



import androidx.compose.foundation.gestures.detectHorizontalDragGestures



import androidx.compose.foundation.gestures.detectTapGestures



import androidx.compose.foundation.interaction.MutableInteractionSource



import androidx.compose.foundation.layout.*



import androidx.compose.foundation.lazy.*



import androidx.compose.foundation.lazy.grid.GridCells



import androidx.compose.foundation.lazy.grid.LazyVerticalGrid



import androidx.compose.foundation.lazy.grid.items



import androidx.compose.foundation.pager.HorizontalPager



import androidx.compose.foundation.pager.rememberPagerState



import androidx.compose.foundation.shape.CircleShape



import androidx.compose.foundation.shape.RoundedCornerShape



import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight



import androidx.compose.material.icons.automirrored.filled.ArrowBack



import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.MenuBook



import androidx.compose.material.icons.filled.*



import androidx.compose.material3.*



import androidx.compose.runtime.*



import androidx.compose.ui.Alignment



import androidx.compose.ui.Modifier



import androidx.compose.ui.draw.alpha



import androidx.compose.ui.draw.clip



import androidx.compose.ui.draw.rotate



import androidx.compose.ui.draw.scale



import androidx.compose.ui.draw.shadow



import androidx.compose.ui.geometry.CornerRadius



import androidx.compose.ui.geometry.Offset



import androidx.compose.ui.geometry.Size



import androidx.compose.ui.graphics.*



import androidx.compose.ui.graphics.drawscope.DrawScope



import androidx.compose.ui.graphics.drawscope.Stroke



import androidx.compose.ui.graphics.drawscope.rotate



import androidx.compose.ui.graphics.vector.ImageVector



import androidx.compose.ui.input.pointer.pointerInput



import androidx.compose.ui.layout.ContentScale



import androidx.compose.ui.layout.boundsInWindow



import androidx.compose.ui.layout.onGloballyPositioned



import androidx.compose.ui.platform.LocalView



import com.myplayer.app.myplayerfx.audio.MyPlayerAudioTap



import kotlinx.coroutines.flow.first



import androidx.compose.ui.platform.LocalContext



import androidx.compose.ui.text.font.FontFamily



import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight



import androidx.compose.ui.text.style.TextAlign



import androidx.compose.ui.text.style.TextOverflow



import androidx.compose.ui.unit.Dp



import androidx.compose.ui.unit.dp



import androidx.compose.ui.unit.sp



import androidx.compose.ui.window.Dialog



import androidx.compose.ui.window.DialogProperties



import com.myplayer.app.data.local.entity.SongEntity



import com.myplayer.app.data.recommendation.model.RecommendationSong



import com.myplayer.app.data.spotify.SpotifyIntegrationManager
import com.myplayer.app.data.youtube.YouTubeIntegrationManager



import com.myplayer.app.playback.AudioOutputRouterManager

import com.myplayer.app.playback.AudioQualityInfo

import com.myplayer.app.myplayerfx.EightDSettings
import com.myplayer.app.myplayerfx.LoudnessSettings
import com.myplayer.app.myplayerfx.PlaybackSettings
import com.myplayer.app.myplayerfx.ReverbSettings
import com.myplayer.app.myplayerfx.SpatialSettings
import com.myplayer.app.myplayerfx.VolumeSettings
import com.myplayer.app.ui.myplayer.audiolab.AudioLabPage
import com.myplayer.app.ui.myplayer.audiolab.FxCardStack
import com.myplayer.app.ui.myplayer.audiolab.FxPresetsSection
import com.myplayer.app.ui.myplayer.audiolab.LabChip
import com.myplayer.app.ui.myplayer.audiolab.LabChips
import com.myplayer.app.ui.myplayer.audiolab.LabCollapsible
import com.myplayer.app.ui.myplayer.audiolab.LabPanel
import com.myplayer.app.ui.myplayer.audiolab.LabSlider
import com.myplayer.app.ui.myplayer.audiolab.LabStage
import com.myplayer.app.ui.myplayer.audiolab.LabTitle
import com.myplayer.app.ui.myplayer.audiolab.SpeedPicture
import com.myplayer.app.ui.myplayer.audiolab.VolumeCurvePicture
import com.myplayer.app.ui.myplayer.audiolab.activeEffects
import com.myplayer.app.ui.myplayer.mixer.BusScreen
import com.myplayer.app.ui.myplayer.mixer.LiveprogEditorScreen
import com.myplayer.app.ui.myplayer.mixer.MixerCard
import com.myplayer.app.ui.myplayer.mixer.MixerScreen
import com.myplayer.app.ui.myplayer.stage.StageCard
import com.myplayer.app.ui.myplayer.stage.StageScreen



import com.myplayer.app.ui.common.AlbumArtImage



import androidx.hilt.navigation.compose.hiltViewModel



import androidx.lifecycle.compose.collectAsStateWithLifecycle



import androidx.media3.common.Player



import com.myplayer.app.ui.screens.nowplaying.CustomLyricsDialog



import com.myplayer.app.ui.screens.nowplaying.NowPlayingVisual



import com.myplayer.app.ui.screens.nowplaying.LyricsTab



import com.myplayer.app.ui.screens.nowplaying.LyricsUiState



import com.myplayer.app.ui.screens.nowplaying.LyricsViewModel



import com.myplayer.app.ui.screens.nowplaying.SleepTimerDialog



import com.myplayer.app.ui.screens.settings.SpotifyLoginDialog
import com.myplayer.app.ui.screens.settings.YouTubeLoginDialog



import com.myplayer.app.ui.theme.*



import kotlinx.coroutines.delay



import kotlinx.coroutines.launch



import java.text.SimpleDateFormat



import java.util.*



import kotlin.math.*



import kotlin.random.Random

@Composable
fun MyPlayerPrimaryPillButton(



    text: String,



    enabled: Boolean = true,



    modifier: Modifier = Modifier.fillMaxWidth(),



    onClick: () -> Unit



) {



    val isDark = ThemeState.isDarkMode
    val isLiquidGlass = ThemeState.isLiquidGlassTheme

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = themeShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                isLiquidGlass -> Color.Transparent
                ThemeState.isCrimsonTheme -> CrimsonHeroRed
                else -> MaterialTheme.colorScheme.primary
            },
            contentColor = when {
                isLiquidGlass || ThemeState.isCrimsonTheme -> Color.White
                else -> MaterialTheme.colorScheme.onPrimary
            },
            disabledContainerColor = when {
                isLiquidGlass -> Color(0x380E1712)
                ThemeState.isCrimsonTheme -> if (isDark) Color(0xFF222228) else Color(0xFFE4E4EB)
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            disabledContentColor = if (isLiquidGlass || ThemeState.isCrimsonTheme) MyPlayerTextSecondary else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = if (ThemeState.isCrimsonTheme) BorderStroke(2.dp, CrimsonDayInk) else null,
        modifier = modifier
            .height(56.dp)
            .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
            .liquidGlassPill(
                shape = themeShape(28.dp),
                borderRadius = 28.dp,
                accentColor = MyPlayerAccentGreen,
                active = enabled
            )
    ) {



        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Bold)



    }



}







@Composable



fun MyPlayerSecondaryPillButton(



    text: String,



    modifier: Modifier = Modifier.fillMaxWidth(),



    onClick: () -> Unit



) {



    val isDark = ThemeState.isDarkMode
    val isLiquidGlass = ThemeState.isLiquidGlassTheme

    Button(
        onClick = onClick,
        shape = themeShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                isLiquidGlass -> Color.Transparent
                ThemeState.isCrimsonTheme -> CrimsonDaySurface
                else -> MaterialTheme.colorScheme.secondaryContainer
            },
            contentColor = when {
                isLiquidGlass -> Color.White
                ThemeState.isCrimsonTheme -> if (isDark) Color.White else Color(0xFF17171C)
                else -> MaterialTheme.colorScheme.onSecondaryContainer
            }
        ),
        border = if (ThemeState.isCrimsonTheme) BorderStroke(2.dp, CrimsonDayInk) else null,
        modifier = modifier
            .height(56.dp)
            .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
            .liquidGlassPill(shape = themeShape(28.dp), borderRadius = 28.dp)
    ) {



        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Bold)



    }



}







@Composable
fun MyPlayerFormatBadge(formatText: String, sampleRateHz: Int? = null) {
    val myplayerState = rememberMyPlayerUiStateHolder()
    if (!myplayerState.audioFormatBadge) return
    val isDark = ThemeState.isDarkMode
    val cleanFormat = formatText.ifBlank { "AAC" }.uppercase()
    val rateSuffix = if (myplayerState.showSampleRate) {
        val hz = sampleRateHz?.takeIf { it > 0 } ?: 48000
        val khz = hz / 1000.0
        val khzStr = if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "${"%.1f".format(khz)} kHz"
        " • $khzStr"
    } else ""
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    Surface(
        shape = themeShape(6.dp),
        color = when {
            isLiquidGlass -> Color.Transparent
            isCrimson -> CrimsonGold
            isDark -> MyPlayerAccentGreen.copy(alpha = 0.18f)
            else -> Color.Black.copy(alpha = 0.10f)
        },
        border = if (isLiquidGlass) null else BorderStroke(if (isCrimson) 1.5.dp else 0.8.dp, if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen.copy(alpha = 0.45f)),
        modifier = Modifier.liquidGlassPill(
            shape = themeShape(6.dp),
            borderRadius = 6.dp,
            accentColor = MyPlayerAccentGreen,
            active = true,
            elevation = 4.dp
        )
    ) {
        Text(
            text = "$cleanFormat$rateSuffix",
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (isCrimson) CrimsonDayInk else if (isLiquidGlass) Color.White else if (isDark) MyPlayerAccentGreen else CharcoalPrimary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun MyPlayerBluetoothCodecBadge(telemetry: com.myplayer.app.playback.BluetoothCodecTelemetry) {
    if (!telemetry.isConnected || telemetry.badgeLabel.isBlank()) return
    val isDark = ThemeState.isDarkMode
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val tintColor = when {
        isCrimson -> CrimsonDayInk
        isLiquidGlass -> Color.White
        isDark -> Color(0xFF7DD3FC)
        else -> CharcoalPrimary
    }
    Surface(
        shape = themeShape(6.dp),
        color = when {
            isLiquidGlass -> Color.Transparent
            isCrimson -> Color.White
            isDark -> Color(0xFF38BDF8).copy(alpha = 0.16f)
            else -> Color.Black.copy(alpha = 0.08f)
        },
        border = if (isLiquidGlass) null else BorderStroke(
            width = if (isCrimson) 1.5.dp else 0.8.dp,
            color = if (isCrimson) CrimsonDayInk else Color(0xFF38BDF8).copy(alpha = 0.45f)
        ),
        modifier = Modifier.liquidGlassPill(
            shape = themeShape(6.dp),
            borderRadius = 6.dp,
            accentColor = Color(0xFF38BDF8),
            active = true,
            elevation = 4.dp
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.BluetoothAudio,
                contentDescription = "Bluetooth Codec",
                tint = tintColor,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = telemetry.badgeLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tintColor,
                maxLines = 1
            )
        }
    }
}







@Composable



fun MyPlayerCircleIconButton(



    icon: ImageVector,



    onClick: () -> Unit,



    modifier: Modifier = Modifier,



    tint: Color = if (ThemeState.isDarkMode) Color.White else CharcoalPrimary,



    circleBg: Color = if (ThemeState.isDarkMode) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)



) {



    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    Box(
        modifier = modifier
            .size(42.dp)
            .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
            .liquidGlassPill(shape = themeCircleOrSquare())
            .clip(themeCircleOrSquare())
            .background(if (isLiquidGlass) Color.Transparent else if (ThemeState.isCrimsonTheme) CrimsonDaySurface else circleBg)
            .then(
                if (ThemeState.isCrimsonTheme) Modifier.border(2.dp, CrimsonDayInk, RectangleShape)
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {



        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))



    }



}







@Composable



fun MyPlayerPillControlButton(



    icon: ImageVector,



    onClick: () -> Unit,



    tint: Color = Color.Unspecified



) {



    val isDark = ThemeState.isDarkMode
    val isLiquidGlass = ThemeState.isLiquidGlassTheme

    val resolvedTint = if (tint == Color.Unspecified) {
        if (isDark || isLiquidGlass) Color.White else CharcoalPrimary
    } else tint

    Box(
        modifier = Modifier
            .size(width = 58.dp, height = 44.dp)
            .liquidGlassPill(shape = themeShape(22.dp), borderRadius = 22.dp)
            .clip(themeShape(22.dp))
            .background(
                when {
                    isLiquidGlass -> Color.Transparent
                    isDark -> Color(0xFF18222C).copy(alpha = 0.88f)
                    else -> PureWhite.copy(alpha = 0.92f)
                }
            )
            .then(
                if (!isLiquidGlass) {
                    Modifier.border(
                        1.dp,
                        if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                        themeShape(22.dp)
                    )
                } else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {



        Icon(icon, contentDescription = null, tint = resolvedTint, modifier = Modifier.size(22.dp))



    }



}







internal fun formatMs(ms: Long): String {



    val totalSec = (ms / 1000L).coerceAtLeast(0L)



    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)



}







// ═════════════════════════════════════════════════════════════════════════════



// 8. MYPLAYER HOME SCREEN + HERO NOW-PLAYING BANNER + PROFILE SHEET (00:40-00:45, 01:23, 04:45-04:50)



// ═════════════════════════════════════════════════════════════════════════════














@Composable
fun MyPlayerAnimatedCanvasOverlay(
    enabled: Boolean,
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val infinite = rememberInfiniteTransition(label = "myplayerAnimCanvas")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 7500 else 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "canvasPhase"
    )
    val accent = MyPlayerAccentGreen
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Flowing aurora orbs
        val orb1 = Offset(
            x = w * (0.28f + 0.18f * cos(phase)),
            y = h * (0.26f + 0.14f * sin(phase * 1.3f))
        )
        val orb2 = Offset(
            x = w * (0.72f + 0.16f * sin(phase * 0.9f)),
            y = h * (0.44f + 0.15f * cos(phase * 1.1f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                center = orb1,
                radius = maxOf(w, h) * 0.48f
            ),
            radius = maxOf(w, h) * 0.48f,
            center = orb1
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(MyPlayerAccentPurple.copy(alpha = 0.18f), Color.Transparent),
                center = orb2,
                radius = maxOf(w, h) * 0.44f
            ),
            radius = maxOf(w, h) * 0.44f,
            center = orb2
        )
        // Subtle animated soundwave ribbons
        val ribbonPath = Path().apply {
            val baseY = h * 0.56f
            moveTo(0f, baseY)
            val steps = 28
            for (i in 1..steps) {
                val frac = i / steps.toFloat()
                val x = w * frac
                val y = baseY + sin(phase * 2f + frac * 6.2f) * (h * 0.045f)
                lineTo(x, y)
            }
        }
        drawPath(
            path = ribbonPath,
            color = accent.copy(alpha = 0.16f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun MyPlayerAtmosphereBlurBox(
    state: MyPlayerUiStateHolder,
    modifier: Modifier = Modifier
) {
    if (!state.glassBlur && !state.progressiveBlur) return
    val normStrength = (state.blurStrengthPx / 50f).coerceIn(0f, 1f)
    if (normStrength <= 0.01f) return
    val isDark = ThemeState.isDarkMode
    val tintBase = if (isDark) MyPlayerBlack else Color.White
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (state.progressiveBlur) {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to tintBase.copy(alpha = 0.10f * normStrength),
                            0.38f to MyPlayerAccentGreen.copy(alpha = 0.06f * normStrength),
                            0.72f to tintBase.copy(alpha = 0.48f * normStrength),
                            1.0f to tintBase.copy(alpha = 0.78f * normStrength)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            tintBase.copy(alpha = 0.28f * normStrength),
                            tintBase.copy(alpha = 0.38f * normStrength)
                        )
                    )
                }
            )
    )
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface MyPlayerAppearanceStudioEntryPoint {
    fun studioSettingsStore(): com.myplayer.app.data.preferences.StudioSettingsStore
}

@Composable
fun MyPlayerAppearanceSettingsScreen(
    myplayerState: MyPlayerUiStateHolder,
    onOpenStylesPicker: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val studioStore = remember(appContext) {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                appContext,
                MyPlayerAppearanceStudioEntryPoint::class.java
            ).studioSettingsStore()
        }.getOrNull()
    }
    val hasCustomStudioColor = com.myplayer.app.data.preferences.StudioRuntimeBridge.resolveCustomColorArgb() != null
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val infinite = rememberInfiniteTransition(label = "appearanceShaderPreview")
    val shaderShift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shaderShift"
    )
    val cardShape = themeShape(24.dp)
    val cardBorderWidth = if (isCrimson) 2.dp else 1.dp

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MyPlayerBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = if (isCrimson) {
                    Modifier
                        .fillMaxWidth()
                        .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
                        .background(CrimsonHeroRed, RectangleShape)
                        .border(2.dp, CrimsonDayInk, RectangleShape)
                        .padding(16.dp)
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        .liquidGlassPill(shape = themeCircleOrSquare())
                        .clip(themeCircleOrSquare())
                        .background(if (isLiquidGlass) Color.Transparent else if (isCrimson) CrimsonDaySurface else MyPlayerSurface)
                        .then(
                            if (isCrimson) Modifier.border(2.dp, CrimsonDayInk, RectangleShape)
                            else Modifier
                        )
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (isCrimson) CrimsonDayInk else MyPlayerTextPrimary
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Appearance",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isCrimson) Color.White else MyPlayerTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Every setting below updates your player, lyrics & theme live in real time",
                    fontSize = 13.sp,
                    color = if (isCrimson) Color.White.copy(alpha = 0.92f) else MyPlayerTextSecondary
                )
            }
        }

        // ── LIVE INTERACTIVE PREVIEW STAGE (Reacts immediately to every toggle & slider!) ──
        item {
            val blurRatio = if (myplayerState.glassBlur || myplayerState.progressiveBlur) {
                (myplayerState.blurStrengthPx / 50f).coerceIn(0f, 1f)
            } else 0f
            val previewShape = if (isCrimson) themeShape(26.dp) else RoundedCornerShape(24.dp)
            Surface(
                shape = previewShape,
                color = if (isLiquidGlass) Color.Transparent else if (isCrimson) CrimsonRoyalBlue else MaterialTheme.colorScheme.surfaceContainer,
                border = if (isLiquidGlass || !isCrimson) null else BorderStroke(
                    width = 2.5.dp,
                    color = CrimsonDayInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalistShadow(offsetX = 5.dp, offsetY = 5.dp)
                    .liquidGlassIfActive(borderRadius = 26.dp, shape = previewShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(194.dp)
                        .clip(previewShape)
                        .background(
                            when {
                                isLiquidGlass -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                                isCrimson -> Brush.linearGradient(
                                    colors = listOf(CrimsonRoyalBlue, CrimsonInkNavy)
                                )
                                else -> Brush.linearGradient(
                                    colors = listOf(
                                        MyPlayerSurfaceHigh,
                                        MyPlayerBlack,
                                        MyPlayerSurface
                                    )
                                )
                            }
                        )
                ) {
                    if (!isCrimson) {
                        MyPlayerAnimatedCanvasOverlay(
                            enabled = myplayerState.enableAnimatedCanvas,
                            isPlaying = true
                        )
                        MyPlayerAtmosphereBlurBox(state = myplayerState)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = themeCircleOrSquare(),
                                    color = if (isCrimson) CrimsonGold else MyPlayerAccentGreen.copy(alpha = 0.18f),
                                    border = BorderStroke(
                                        width = if (isCrimson) 2.dp else 1.dp,
                                        color = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Text(
                                        text = "LIVE PREVIEW • ${myplayerState.playerStyle.title.uppercase()}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (myplayerState.glassBlur || myplayerState.progressiveBlur) {
                                    Text(
                                        text = "Blur ${(blurRatio * 50).toInt()}px",
                                        fontSize = 11.sp,
                                        fontWeight = if (isCrimson) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCrimson) Color.White else MyPlayerTextSecondary
                                    )
                                }
                            }
                            if (myplayerState.audioFormatBadge) {
                                MyPlayerFormatBadge(formatText = "FLAC", sampleRateHz = 96000)
                            }
                        }

                        // Center Live Lyrics Shader + High Quality Bloom Preview
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (myplayerState.highQualityBloom && !isCrimson) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(44.dp)
                                        .clip(themeShape(22.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    MyPlayerAccentGreen.copy(alpha = 0.24f),
                                                    MyPlayerAccentPurple.copy(alpha = 0.22f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }
                            val previewBaseColor = if (isCrimson) Color.White else MyPlayerTextPrimary
                            val previewTextStyle = if (myplayerState.lyricsShader) {
                                androidx.compose.ui.text.TextStyle(
                                    brush = Brush.linearGradient(
                                        colors = if (isCrimson) {
                                            listOf(Color.White, CrimsonGold, Color.White)
                                        } else {
                                            listOf(
                                                MyPlayerTextPrimary,
                                                MyPlayerAccentGreen,
                                                Color(0xFF38BDF8),
                                                MyPlayerTextPrimary
                                            )
                                        },
                                        start = Offset(shaderShift, 0f),
                                        end = Offset(shaderShift + 260f, 80f)
                                    ),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    shadow = if (myplayerState.highQualityBloom) {
                                        Shadow(
                                            color = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen.copy(alpha = 0.75f),
                                            offset = if (isCrimson) Offset(2f, 2f) else Offset.Zero,
                                            blurRadius = if (isCrimson) 0f else 24f
                                        )
                                    } else null
                                )
                            } else {
                                androidx.compose.ui.text.TextStyle(
                                    color = previewBaseColor,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    shadow = if (myplayerState.highQualityBloom) {
                                        Shadow(
                                            color = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen.copy(alpha = 0.65f),
                                            offset = if (isCrimson) Offset(2f, 2f) else Offset.Zero,
                                            blurRadius = if (isCrimson) 0f else 22f
                                        )
                                    } else null
                                )
                            }
                            Text(
                                text = "♪ Feel the music come alive in real time ♪",
                                style = previewTextStyle,
                                textAlign = TextAlign.Center
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildList {
                                    if (myplayerState.lyricsShader) add("Shader ON")
                                    if (myplayerState.highQualityBloom) add("Bloom ON")
                                    if (myplayerState.enableAnimatedCanvas) add("Canvas ON")
                                    if (myplayerState.smoothAnimations) add("60fps Anim")
                                }.joinToString(" • ").ifBlank { "Standard Visuals" },
                                fontSize = 11.sp,
                                fontWeight = if (isCrimson) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCrimson) Color.White.copy(alpha = 0.9f) else MyPlayerTextSecondary
                            )
                            Text(
                                text = "Switch Style →",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isCrimson) CrimsonGold else MyPlayerAccentGreen,
                                modifier = Modifier.clickable(onClick = onOpenStylesPicker)
                            )
                        }
                    }
                }
            }
        }

        // 1. Customize Player Row -> Opens the 6-Style Pager (including Radial MyPlayer!)
        item {
            Text(
                if (isCrimson) "PLAYER APPEARANCE" else "Player appearance",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isCrimson) CrimsonDayInk else MyPlayerTextSecondary
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = if (isCrimson) themeShape(22.dp) else RoundedCornerShape(24.dp),
                color = if (isLiquidGlass) Color.Transparent else if (isCrimson) MyPlayerSurface else MaterialTheme.colorScheme.surfaceContainer,
                border = if (isLiquidGlass || !isCrimson) null else BorderStroke(cardBorderWidth, MyPlayerCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
                    .liquidGlassIfActive(borderRadius = 22.dp)
                    .clickable(onClick = onOpenStylesPicker)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                            .clip(themeCircleOrSquare())
                            .background(if (isCrimson) CrimsonGold else MyPlayerAccentGreen.copy(alpha = 0.16f))
                            .then(
                                if (isCrimson) Modifier.border(2.dp, CrimsonDayInk, RectangleShape)
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Album,
                            null,
                            tint = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Customize player style",
                            fontWeight = FontWeight.ExtraBold,
                            color = MyPlayerTextPrimary
                        )
                        Text(
                            "Active: ${myplayerState.playerStyle.title} • Tap to switch (Radial, Turntable, Poster, Timeline, Lyrics)",
                            fontSize = 12.sp,
                            fontWeight = if (isCrimson) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCrimson) CrimsonHeroRed else MyPlayerAccentGreen
                        )
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        null,
                        tint = if (isCrimson) CrimsonDayInk else MyPlayerTextSecondary
                    )
                }
            }
        }

        // 2. Player & Lyrics Visual Toggles
        item {
            Surface(
                shape = cardShape,
                color = if (isLiquidGlass) Color.Transparent else if (isCrimson) MyPlayerSurface else MaterialTheme.colorScheme.surfaceContainer,
                border = if (isLiquidGlass || !isCrimson) null else BorderStroke(cardBorderWidth, MyPlayerCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
                    .liquidGlassIfActive(borderRadius = 24.dp, shape = cardShape)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MyPlayerSwitchRow(
                        title = "Lyrics Shader",
                        subtitle = "Animated gradient glow across active sung lyrics",
                        checked = myplayerState.lyricsShader,
                        onCheckedChange = {
                            myplayerState.lyricsShader = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                    MyPlayerSwitchRow(
                        title = "High quality bloom",
                        subtitle = "Soft neon halo & shadow bloom behind active lyrics",
                        checked = myplayerState.highQualityBloom,
                        onCheckedChange = {
                            myplayerState.highQualityBloom = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                    MyPlayerSwitchRow(
                        title = "Audio format badge",
                        subtitle = "Show codec badge (FLAC / AAC / OPUS) next to song title",
                        checked = myplayerState.audioFormatBadge,
                        onCheckedChange = {
                            myplayerState.audioFormatBadge = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                    MyPlayerSwitchRow(
                        title = "Show sample rate",
                        subtitle = "Append stream sample rate (e.g. 48 kHz / 96 kHz) to format badge",
                        checked = myplayerState.showSampleRate,
                        onCheckedChange = {
                            myplayerState.showSampleRate = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                    MyPlayerSwitchRow(
                        title = "Enable animated canvas",
                        subtitle = "Looping aurora & soundwave visuals behind player artwork",
                        checked = myplayerState.enableAnimatedCanvas,
                        onCheckedChange = {
                            myplayerState.enableAnimatedCanvas = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                }
            }
        }

        // 3. Theme Mode & Accent Palette
        item {
            Text(
                if (isCrimson) "THEME & ACCENT PALETTE" else "Theme & Accent Palette",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isCrimson) CrimsonDayInk else MyPlayerTextSecondary
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = cardShape,
                color = if (isLiquidGlass) Color.Transparent else if (isCrimson) MyPlayerSurface else MaterialTheme.colorScheme.surfaceContainer,
                border = if (isLiquidGlass || !isCrimson) null else BorderStroke(cardBorderWidth, MyPlayerCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
                    .liquidGlassIfActive(borderRadius = 24.dp, shape = cardShape)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("UI Theme Style", fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary, fontSize = 15.sp)
                        Text(
                            text = if (ThemeState.LIQUID_GLASS_UI_ENABLED) {
                                "Switch live between Original UI, Crimson UI, and Optical Liquid Glass (no restart)"
                            } else {
                                "Switch live between Original UI and Crimson UI (no restart)"
                            },
                            color = MyPlayerTextSecondary,
                            fontSize = 12.sp
                        )
                        UiThemePickerSection(
                            selectedTheme = ThemeState.uiTheme,
                            isDarkMode = ThemeState.effectiveDarkMode,
                            onSelectTheme = { ThemeState.setUiTheme(it) }
                        )
                    }
                    if (!isCrimson && !isLiquidGlass) {
                        MyPlayerSwitchRow(
                            title = "Dark Mode",
                            subtitle = if (ThemeState.isDarkMode) "Night theme active across all screens" else "Day light theme active",
                            checked = ThemeState.isDarkMode,
                            onCheckedChange = { ThemeState.setDark(it) }
                        )
                        if (ThemeState.isDarkMode) {
                            MyPlayerSwitchRow(
                                title = "AMOLED Pitch Black",
                                subtitle = "Pure #000000 OLED background for maximum contrast",
                                checked = myplayerState.amoledBlack,
                                onCheckedChange = { enabled ->
                                    myplayerState.amoledBlack = enabled
                                    myplayerState.saveAppearanceToPrefs()
                                    val bridge = com.myplayer.app.data.preferences.StudioRuntimeBridge
                                    bridge.applyDarkMode(appContext, bridge.snapshot.darkMode, enabled)
                                    scope.launch {
                                        studioStore?.setPureBlack(enabled)
                                    }
                                }
                            )
                        }
                    } else if (isCrimson) {
                        Text(
                            text = "Crimson UI runs strictly in Light Mode. Switch to Original UI to use Dark Mode.",
                            color = CrimsonHeroRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        CrimsonColorCustomizerSection(
                            palette = ThemeState.crimsonPalette,
                            onUpdateSlot = { slot, color -> ThemeState.updateCrimsonColor(slot, color) },
                            onApplyPreset = { chosen -> ThemeState.setCrimsonPalette(chosen) },
                            onReset = { ThemeState.resetCrimsonPalette() }
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Accent Color", fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary, fontSize = 15.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(MyPlayerAccentOption.entries) { option ->
                                val selected = !hasCustomStudioColor && myplayerState.accentOption == option
                                Surface(
                                    shape = themeShape(20.dp),
                                    color = when {
                                        isLiquidGlass -> Color.Transparent
                                        isCrimson -> if (selected) CrimsonGold else CrimsonDaySurface
                                        else -> if (selected) option.color.copy(alpha = 0.22f) else MyPlayerSurfaceHigh
                                    },
                                    border = if (isLiquidGlass) null else BorderStroke(
                                        width = if (isCrimson) 2.dp else if (selected) 1.5.dp else 1.dp,
                                        color = if (isCrimson) CrimsonDayInk else if (selected) option.color else MyPlayerCardBorder
                                    ),
                                    modifier = Modifier
                                        .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                        .liquidGlassPill(
                                            shape = themeShape(20.dp),
                                            borderRadius = 20.dp,
                                            accentColor = option.color,
                                            active = selected
                                        )
                                        .clickable {
                                            myplayerState.accentOption = option
                                            myplayerState.saveAppearanceToPrefs()
                                            com.myplayer.app.data.preferences.StudioRuntimeBridge.applyThemeColor(
                                                appContext,
                                                argb = 0,
                                                dynamic = false
                                            )
                                            scope.launch {
                                                studioStore?.setThemeColor(dynamic = false, argb = 0)
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(themeCircleOrSquare())
                                                .background(option.color)
                                                .then(
                                                    if (isCrimson) Modifier.border(1.5.dp, CrimsonDayInk, RectangleShape)
                                                    else Modifier
                                                )
                                        )
                                        Text(
                                            text = option.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isCrimson) CrimsonDayInk else if (selected) option.color else MyPlayerTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Global Appearance (Blur, Progressive Blur, Blur Strength, Smooth Animations)
        item {
            Text(
                if (isCrimson) "GLOBAL APPEARANCE" else "Global Appearance",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isCrimson) CrimsonDayInk else MyPlayerTextSecondary
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = cardShape,
                color = if (isLiquidGlass) Color.Transparent else if (isCrimson) MyPlayerSurface else MaterialTheme.colorScheme.surfaceContainer,
                border = if (isLiquidGlass || !isCrimson) null else BorderStroke(cardBorderWidth, MyPlayerCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
                    .liquidGlassIfActive(borderRadius = 24.dp, shape = cardShape)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MyPlayerSwitchRow(
                        title = "Blur",
                        subtitle = "Glass blur across player and navigation",
                        checked = myplayerState.glassBlur,
                        onCheckedChange = {
                            myplayerState.glassBlur = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                    MyPlayerSwitchRow(
                        title = "Progressive blur",
                        subtitle = "Smooth progressive gradient blur on Now Playing backdrop",
                        checked = myplayerState.progressiveBlur,
                        onCheckedChange = {
                            myplayerState.progressiveBlur = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Blur strength", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)
                            Text(
                                "${myplayerState.blurStrengthPx.toInt()}px",
                                color = if (isCrimson) CrimsonHeroRed else MyPlayerAccentGreen,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Slider(
                            value = myplayerState.blurStrengthPx,
                            onValueChange = {
                                myplayerState.blurStrengthPx = it
                            },
                            onValueChangeFinished = {
                                myplayerState.saveAppearanceToPrefs()
                            },
                            valueRange = 0f..50f,
                            colors = SliderDefaults.colors(
                                thumbColor = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen,
                                activeTrackColor = if (isCrimson) CrimsonHeroRed else MyPlayerAccentGreen,
                                inactiveTrackColor = if (isCrimson) CrimsonDaySurfaceHigh else Color.Unspecified
                            )
                        )
                    }
                    MyPlayerSwitchRow(
                        title = "Animation",
                        subtitle = "Smooth UI transitions, lyric spring scaling & screen motion",
                        checked = myplayerState.smoothAnimations,
                        onCheckedChange = {
                            myplayerState.smoothAnimations = it
                            myplayerState.saveAppearanceToPrefs()
                        }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(90.dp)) }
    }
}

// 11. REAL-TIME MYPLAYER AUDIO FX DSP ENGINE & FULL PIXEL-ACCURATE AUDIO FX SCREEN



//     (100% Matching 00:00 - 01:01 of Uploaded Video + MyPlayer-Music DSP Formulas)



// ═════════════════════════════════════════════════════════════════════════════







