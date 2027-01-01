package com.myplayer.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.myplayer.app.data.preferences.StudioDarkMode
import com.myplayer.app.data.preferences.StudioRuntimeBridge

/** Default Material 3 Expressive primary seed (warm amber) when dynamic color is off and no custom swatch is chosen. */
val ExpressiveDefaultSeedColor = Color(0xFFFFA726)

/** Expressive rounded shapes applied globally in AppUiTheme.ORIGINAL. */
val StudioExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Exact 3-step neutral AMOLED surface ladder applied over any dark ColorScheme when Pure Black is enabled. */
fun ColorScheme.applyExpressivePureBlack(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF141414),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1F1F1F),
    surfaceContainerHighest = Color(0xFF1F1F1F),
    surfaceBright = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFF1F1F1F)
)

/** Pure-Kotlin tonal-spot Material 3 Expressive palette generator (zero extra dependencies, opaque containers). */
fun buildExpressiveColorScheme(
    seedColor: Color,
    darkTheme: Boolean,
    pureBlack: Boolean
): ColorScheme {
    val tertiarySeed = lerp(seedColor, Color(0xFFFF7043), 0.42f)
    val secondarySeed = lerp(seedColor, if (darkTheme) Color(0xFF9C98A6) else Color(0xFF6B6575), 0.58f)

    val scheme = if (darkTheme) {
        val bgBase = lerp(Color(0xFF111114), seedColor, 0.035f)
        val primary = lerp(seedColor, PureWhite, 0.24f)
        val primaryContainer = lerp(seedColor, Color(0xFF171412), 0.62f)
        val onPrimaryContainer = lerp(seedColor, PureWhite, 0.78f)
        val secondary = lerp(secondarySeed, PureWhite, 0.28f)
        val secondaryContainer = lerp(secondarySeed, Color(0xFF17161B), 0.66f)
        val onSecondaryContainer = lerp(secondarySeed, PureWhite, 0.80f)
        val tertiary = lerp(tertiarySeed, PureWhite, 0.22f)
        val tertiaryContainer = lerp(tertiarySeed, Color(0xFF1A1412), 0.64f)
        val onTertiaryContainer = lerp(tertiarySeed, PureWhite, 0.80f)

        darkColorScheme(
            primary = primary,
            onPrimary = contrastInkFor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = lerp(seedColor, Color(0xFF2B2216), 0.35f),
            secondary = secondary,
            onSecondary = contrastInkFor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = contrastInkFor(tertiary),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = bgBase,
            onBackground = Color(0xFFECE9F0),
            surface = bgBase,
            onSurface = Color(0xFFECE9F0),
            surfaceVariant = lerp(Color(0xFF2A2932), seedColor, 0.06f),
            onSurfaceVariant = Color(0xFFC8C3CF),
            surfaceDim = lerp(Color(0xFF0E0E11), seedColor, 0.03f),
            surfaceBright = lerp(Color(0xFF34333C), seedColor, 0.07f),
            surfaceContainerLowest = lerp(Color(0xFF0C0C0F), seedColor, 0.02f),
            surfaceContainerLow = lerp(Color(0xFF15151A), seedColor, 0.04f),
            surfaceContainer = lerp(Color(0xFF1A1A20), seedColor, 0.05f),
            surfaceContainerHigh = lerp(Color(0xFF23222A), seedColor, 0.06f),
            surfaceContainerHighest = lerp(Color(0xFF2C2B34), seedColor, 0.07f),
            outline = Color(0xFF918C99),
            outlineVariant = Color(0xFF47444F),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        )
    } else {
        val bgBase = lerp(Color(0xFFFDFCFF), seedColor, 0.025f)
        val primary = lerp(seedColor, Color(0xFF1F160C), 0.30f)
        val primaryContainer = lerp(seedColor, PureWhite, 0.72f)
        val onPrimaryContainer = lerp(seedColor, Color(0xFF1B1206), 0.74f)
        val secondary = lerp(secondarySeed, Color(0xFF231E29), 0.25f)
        val secondaryContainer = lerp(secondarySeed, PureWhite, 0.78f)
        val onSecondaryContainer = lerp(secondarySeed, Color(0xFF1D1822), 0.76f)
        val tertiary = lerp(tertiarySeed, Color(0xFF2A140B), 0.30f)
        val tertiaryContainer = lerp(tertiarySeed, PureWhite, 0.74f)
        val onTertiaryContainer = lerp(tertiarySeed, Color(0xFF230F07), 0.76f)

        lightColorScheme(
            primary = primary,
            onPrimary = contrastInkFor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = lerp(seedColor, PureWhite, 0.35f),
            secondary = secondary,
            onSecondary = contrastInkFor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = contrastInkFor(tertiary),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = bgBase,
            onBackground = Color(0xFF1C1B1F),
            surface = bgBase,
            onSurface = Color(0xFF1C1B1F),
            surfaceVariant = lerp(Color(0xFFE9E6EE), seedColor, 0.05f),
            onSurfaceVariant = Color(0xFF49454F),
            surfaceDim = lerp(Color(0xFFDCD9E1), seedColor, 0.04f),
            surfaceBright = bgBase,
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = lerp(Color(0xFFF6F3FA), seedColor, 0.03f),
            surfaceContainer = lerp(Color(0xFFF0EDF4), seedColor, 0.04f),
            surfaceContainerHigh = lerp(Color(0xFFEAE7EF), seedColor, 0.05f),
            surfaceContainerHighest = lerp(Color(0xFFE4E1E9), seedColor, 0.06f),
            outline = Color(0xFF79747E),
            outlineVariant = Color(0xFFCAC4D0),
            error = Color(0xFFB3261E),
            onError = PureWhite,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410E0B)
        )
    }

    return if (darkTheme && pureBlack) scheme.applyExpressivePureBlack() else scheme
}

// ── Crimson Neo-Brutalist UI — Strictly Light Mode Only ──
private fun crimsonPosterColorScheme(p: CrimsonCustomPalette) = lightColorScheme(
    primary                 = p.band1,
    onPrimary               = contrastInkFor(p.band1),
    primaryContainer        = Color(0xFFFCE3E0),
    onPrimaryContainer      = CrimsonDayInk,
    secondary               = CrimsonDayInk,
    onSecondary             = PureWhite,
    secondaryContainer      = p.band4,
    onSecondaryContainer    = contrastInkFor(p.band4),
    tertiary                = p.band3,
    onTertiary              = contrastInkFor(p.band3),
    tertiaryContainer       = Color(0xFFD6F0ED),
    onTertiaryContainer     = CrimsonDayInk,
    background              = p.canvasBg,
    onBackground            = contrastInkFor(p.canvasBg),
    surface                 = CrimsonDaySurface,
    onSurface               = CrimsonDayInk,
    surfaceVariant          = CrimsonDaySurfaceLow,
    onSurfaceVariant        = CrimsonDayMuted,
    surfaceContainerLowest  = CrimsonDaySurface,
    surfaceContainerLow     = CrimsonDaySurfaceLow,
    surfaceContainer        = CrimsonDaySurface,
    surfaceContainerHigh    = CrimsonDaySurfaceHigh,
    surfaceContainerHighest = Color(0xFFFFE58F),
    outline                 = CrimsonDayInk,
    outlineVariant          = CrimsonDayInk,
    error                   = Color(0xFFB3261E),
    onError                 = PureWhite,
    errorContainer          = Color(0xFFFFDAD6),
    onErrorContainer        = Color(0xFF93000A)
)

/** Sharp 0.dp Neo-Brutalist shapes applied globally to Material3 components in Crimson UI. */
val CrimsonBrutalistShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

/** Luminous optical glass color scheme designed over live LiquidGlassBackdropLayer silk. */
private fun liquidGlassColorScheme(backdrop: LiquidGlassBackdrop) = darkColorScheme(
    primary                 = backdrop.primaryAccent,
    onPrimary               = PureWhite,
    primaryContainer        = backdrop.primaryAccent.copy(alpha = 0.28f),
    onPrimaryContainer      = PureWhite,
    secondary               = Color(0xFFD6E8DB),
    onSecondary             = Color(0xFF0A140E),
    secondaryContainer      = Color(0x52121D16),
    onSecondaryContainer    = PureWhite,
    tertiary                = Color(0xFFA8F568),
    onTertiary              = Color(0xFF0A140E),
    background              = Color.Transparent,
    onBackground            = PureWhite,
    surface                 = Color(0x660E1712),
    onSurface               = PureWhite,
    surfaceVariant          = Color(0x5C131F18),
    onSurfaceVariant        = Color(0xCCFFFFFF),
    surfaceContainerLowest  = Color(0x400A100C),
    surfaceContainerLow     = Color(0x520E1712),
    surfaceContainer        = Color(0x66121C16),
    surfaceContainerHigh    = Color(0x7818251E),
    surfaceContainerHighest = Color(0x8C203028),
    outline                 = Color(0x55FFFFFF),
    outlineVariant          = Color(0x38FFFFFF),
    error                   = Color(0xFFFF5E5E),
    onError                 = PureWhite,
    errorContainer          = Color(0x664A1515),
    onErrorContainer        = Color(0xFFFFDAD6)
)

val LiquidGlassShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MyPlayerTheme(
    darkTheme: Boolean = ThemeState.isDarkMode,
    uiTheme: AppUiTheme = ThemeState.uiTheme,
    content: @Composable () -> Unit
) {
    val resolvedUiTheme = if (!ThemeState.LIQUID_GLASS_UI_ENABLED && uiTheme == AppUiTheme.LIQUID_GLASS) {
        AppUiTheme.ORIGINAL
    } else {
        uiTheme
    }
    val studioSnap = StudioRuntimeBridge.snapshot
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current

    // Crimson UI is strictly Light Mode; Liquid Glass uses luminous white ink over dark silk
    val effectiveDarkTheme = when (resolvedUiTheme) {
        AppUiTheme.CRIMSON_POSTER -> false
        AppUiTheme.LIQUID_GLASS -> true
        AppUiTheme.ORIGINAL -> when (studioSnap.darkMode) {
            StudioDarkMode.AUTO -> systemDark
            StudioDarkMode.ON -> true
            StudioDarkMode.OFF -> false
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !effectiveDarkTheme
            controller.isAppearanceLightNavigationBars = !effectiveDarkTheme
        }
    }

    val crimsonPalette = ThemeState.crimsonPalette
    val studioCustomArgb = StudioRuntimeBridge.resolveCustomColorArgb(studioSnap)
    val useDynamicColor = studioSnap.dynamicTheme &&
        studioCustomArgb == null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val bridgeAccent = com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption
    val seedColor = studioCustomArgb?.let { Color(it) }
        ?: if (bridgeAccent == com.myplayer.app.ui.myplayer.MyPlayerAccentOption.PURE_EDITORIAL) {
            ExpressiveDefaultSeedColor
        } else {
            bridgeAccent.color
        }
    val isAmoled = effectiveDarkTheme &&
        (com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.amoledBlack || studioSnap.pureBlack)

    val colorScheme = when (resolvedUiTheme) {
        AppUiTheme.ORIGINAL -> if (useDynamicColor) {
            if (effectiveDarkTheme) {
                val base = dynamicDarkColorScheme(context)
                if (isAmoled) base.applyExpressivePureBlack() else base
            } else {
                dynamicLightColorScheme(context)
            }
        } else {
            buildExpressiveColorScheme(
                seedColor = seedColor,
                darkTheme = effectiveDarkTheme,
                pureBlack = isAmoled
            )
        }
        AppUiTheme.CRIMSON_POSTER -> crimsonPosterColorScheme(crimsonPalette)
        AppUiTheme.LIQUID_GLASS -> liquidGlassColorScheme(ThemeState.liquidGlassBackdrop)
    }

    val shapes = when (resolvedUiTheme) {
        AppUiTheme.ORIGINAL -> StudioExpressiveShapes
        AppUiTheme.CRIMSON_POSTER -> CrimsonBrutalistShapes
        AppUiTheme.LIQUID_GLASS -> LiquidGlassShapes
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = shapes,
        typography = Typography,
        content = content
    )
}
