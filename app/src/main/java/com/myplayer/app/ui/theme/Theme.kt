package com.myplayer.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.myplayer.app.data.preferences.StudioDarkMode
import com.myplayer.app.data.preferences.StudioRuntimeBridge

/**
 * App-wide MyPlayer theme with Dual UI Theme support:
 * - Original UI: Smooth rounded Material3 glass (Light & Dark)
 * - Crimson UI: Light-Mode-ONLY Neo-Brutalist Poster UI (sharp 0.dp square edges, solid black ink borders, multi-color bands)
 */
private val MyPlayerNightColorScheme = darkColorScheme(
    primary                 = PureWhite,                 // white accent on dark
    onPrimary               = CharcoalPrimary,           // dark text/icon on white
    primaryContainer        = Color(0xFF3A3A42),         // MyPlayer primary pill
    onPrimaryContainer      = Color(0xFFFFFFFF),
    secondary               = Color(0xFF9A9AA6),         // MyPlayer secondary text
    onSecondary             = CharcoalPrimary,
    secondaryContainer      = Color(0xFF1B1B20),         // MyPlayer secondary pill
    onSecondaryContainer    = Color(0xFFFFFFFF),
    tertiary                = Color(0xFF8B5CF6),         // MyPlayer accent purple
    onTertiary              = Color(0xFFFFFFFF),
    background              = Color(0xFF070709),         // MyPlayerBlack
    onBackground            = Color(0xFFF5F5F7),         // MyPlayerTextPrimary
    surface                 = Color(0xFF141418),         // MyPlayerSurface
    onSurface               = Color(0xFFF5F5F7),
    surfaceVariant          = Color(0xFF1E1E24),         // MyPlayerSurfaceHigh
    onSurfaceVariant        = Color(0xFF9A9AA6),         // MyPlayerTextSecondary
    surfaceContainerLowest  = Color(0xFF070709),
    surfaceContainerLow     = Color(0xFF101014),
    surfaceContainer        = Color(0xFF141418),
    surfaceContainerHigh    = Color(0xFF1E1E24),
    surfaceContainerHighest = Color(0xFF282830),
    outline                 = Color(0xFF282830),         // MyPlayerCardBorder
    outlineVariant          = Color(0xFF282830),
    error                   = Color(0xFFFF5252),
    onError                 = PureWhite,
    errorContainer          = Color(0xFF3A1A1C),
    onErrorContainer        = Color(0xFFFFB4AB)
)

private val MyPlayerDayColorScheme = lightColorScheme(
    primary                 = Color(0xFF17171C),         // near-black accent on light
    onPrimary               = Color(0xFFFFFFFF),
    primaryContainer        = Color(0xFFEDEDEF),         // light primary pill
    onPrimaryContainer      = Color(0xFF17171C),
    secondary               = Color(0xFF6B6B76),         // light secondary text
    onSecondary             = Color(0xFFFFFFFF),
    secondaryContainer      = Color(0xFFF5F5F7),         // light secondary pill
    onSecondaryContainer    = Color(0xFF17171C),
    tertiary                = Color(0xFF8B5CF6),
    onTertiary              = Color(0xFFFFFFFF),
    background              = Color(0xFFFFFFFF),
    onBackground            = Color(0xFF17171C),
    surface                 = Color(0xFFF7F7F9),
    onSurface               = Color(0xFF17171C),
    surfaceVariant          = Color(0xFFEFEFF2),
    onSurfaceVariant        = Color(0xFF6B6B76),
    surfaceContainerLowest  = Color(0xFFFFFFFF),
    surfaceContainerLow     = Color(0xFFF7F7F9),
    surfaceContainer        = Color(0xFFF2F2F4),
    surfaceContainerHigh    = Color(0xFFEFEFF2),
    surfaceContainerHighest = Color(0xFFE2E2E8),
    outline                 = Color(0xFFE2E2E8),
    outlineVariant          = Color(0xFFE2E2E8),
    error                   = Color(0xFFD32F2F),
    onError                 = Color(0xFFFFFFFF),
    errorContainer          = Color(0xFFFFDAD6),
    onErrorContainer        = Color(0xFF93000A)
)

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
            // Night = light icons, day = dark icons.
            controller.isAppearanceLightStatusBars = !effectiveDarkTheme
            controller.isAppearanceLightNavigationBars = !effectiveDarkTheme
        }
    }

    val crimsonPalette = ThemeState.crimsonPalette
    val studioCustomArgb = StudioRuntimeBridge.resolveCustomColorArgb(studioSnap)
    val useDynamicColor = studioSnap.dynamicTheme &&
        studioCustomArgb == null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val userAccent = studioCustomArgb?.let { Color(it) }
        ?: com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption.color
    val isAmoled = effectiveDarkTheme && (com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.amoledBlack || studioSnap.pureBlack)
    val colorScheme = when (resolvedUiTheme) {
        AppUiTheme.ORIGINAL -> if (useDynamicColor) {
            if (effectiveDarkTheme) {
                val base = dynamicDarkColorScheme(context)
                if (isAmoled) {
                    base.copy(
                        background = Color(0xFF000000),
                        surface = Color(0xFF000000),
                        surfaceContainerLowest = Color(0xFF000000)
                    )
                } else base
            } else {
                dynamicLightColorScheme(context)
            }
        } else if (effectiveDarkTheme) {
            val onAccent = contrastInkFor(userAccent)
            MyPlayerNightColorScheme.copy(
                primary = userAccent,
                onPrimary = onAccent,
                primaryContainer = userAccent.copy(alpha = 0.22f),
                onPrimaryContainer = Color.White,
                tertiary = userAccent,
                onTertiary = onAccent,
                background = if (isAmoled) Color(0xFF000000) else Color(0xFF070709),
                surface = if (isAmoled) Color(0xFF000000) else Color(0xFF141418),
                surfaceContainerLowest = if (isAmoled) Color(0xFF000000) else Color(0xFF070709)
            )
        } else {
            val dayPrimary = if (studioCustomArgb == null &&
                com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption ==
                com.myplayer.app.ui.myplayer.MyPlayerAccentOption.PURE_EDITORIAL
            ) Color(0xFF17171C) else userAccent
            val dayPrimaryContainer = dayPrimary.copy(alpha = 0.14f)
            val blendedDayContainer = dayPrimaryContainer.compositeOver(MyPlayerDayColorScheme.surface)
            MyPlayerDayColorScheme.copy(
                primary = dayPrimary,
                onPrimary = contrastInkFor(dayPrimary),
                primaryContainer = dayPrimaryContainer,
                onPrimaryContainer = contrastInkFor(blendedDayContainer),
                tertiary = dayPrimary,
                onTertiary = contrastInkFor(dayPrimary)
            )
        }
        AppUiTheme.CRIMSON_POSTER -> crimsonPosterColorScheme(crimsonPalette)
        AppUiTheme.LIQUID_GLASS -> liquidGlassColorScheme(ThemeState.liquidGlassBackdrop)
    }

    val shapes = when (resolvedUiTheme) {
        AppUiTheme.ORIGINAL -> MaterialTheme.shapes
        AppUiTheme.CRIMSON_POSTER -> CrimsonBrutalistShapes
        AppUiTheme.LIQUID_GLASS -> LiquidGlassShapes
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes      = shapes,
        typography  = Typography,
        content     = content
    )
}