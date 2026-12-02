package com.myplayer.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// ── Dual UI Theme Modes (User-selectable: Original UI vs Neo-Brutalist Crimson Poster UI) ──
enum class AppUiTheme(
    val key: String,
    val displayName: String,
    val tagline: String
) {
    ORIGINAL(
        key = "original",
        displayName = "Original UI",
        tagline = "Signature smooth rounded glass (Light & Dark)"
    ),
    CRIMSON_POSTER(
        key = "crimson_poster",
        displayName = "Crimson UI",
        tagline = "Light-only Neo-Brutalist • Multi-color & sharp edges"
    );

    companion object {
        fun fromKey(key: String?): AppUiTheme =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ORIGINAL
    }
}

// ── Theme State Bridge (0ms instant sync across App, DataStore & SharedPreferences) ──
object ThemeState {
    var isDarkMode by mutableStateOf(true)
    var uiTheme by mutableStateOf(AppUiTheme.ORIGINAL)
    var onThemeChanged: ((Boolean) -> Unit)? = null
    var onUiThemeChanged: ((AppUiTheme) -> Unit)? = null

    val isCrimsonTheme: Boolean
        get() = uiTheme == AppUiTheme.CRIMSON_POSTER

    /** Crimson UI is strictly Light Mode only; Dark Mode applies exclusively to Original UI. */
    val effectiveDarkMode: Boolean
        get() = !isCrimsonTheme && isDarkMode

    fun toggle() {
        if (isCrimsonTheme) {
            if (isDarkMode) {
                isDarkMode = false
                onThemeChanged?.invoke(false)
            }
            return
        }
        val next = !isDarkMode
        isDarkMode = next
        onThemeChanged?.invoke(next)
    }

    fun setDark(enabled: Boolean) {
        val resolved = if (isCrimsonTheme) false else enabled
        if (isDarkMode == resolved) return
        isDarkMode = resolved
        onThemeChanged?.invoke(resolved)
    }

    @JvmName("applyUiTheme")
    fun setUiTheme(theme: AppUiTheme) {
        if (uiTheme == theme) {
            if (theme == AppUiTheme.CRIMSON_POSTER && isDarkMode) {
                isDarkMode = false
                onThemeChanged?.invoke(false)
            }
            return
        }
        uiTheme = theme
        if (theme == AppUiTheme.CRIMSON_POSTER && isDarkMode) {
            isDarkMode = false
            onThemeChanged?.invoke(false)
        }
        onUiThemeChanged?.invoke(theme)
    }

    fun toggleUiTheme() {
        setUiTheme(
            if (uiTheme == AppUiTheme.ORIGINAL) AppUiTheme.CRIMSON_POSTER else AppUiTheme.ORIGINAL
        )
    }
}

// ── Exact Reference Palette (171C26, 6C7689, A4AAB7, FFFFFF) ──────────────
val CharcoalPrimary      = Color(0xFF171C26) // Primary dark charcoal ink
val SlateSecondary       = Color(0xFF6C7689) // Secondary text / artist
val SilverMuted          = Color(0xFFA4AAB7) // Muted icons / numbers / inactive wave
val PureWhite            = Color(0xFFFFFFFF) // Main background & cards
val SoftGraySurface      = Color(0xFFF3F5F8) // Secondary button / active row pill
val PureBlack            = Color(0xFF000000)

// ── Original MyPlayer palettes (mirrors ui.myplayer values; hex hardcoded to avoid a cycle) ──
// Night (dark)
private val MyPlayerBlack         = Color(0xFF070709)
private val MyPlayerSurface       = Color(0xFF141418)
private val MyPlayerSurfaceHigh   = Color(0xFF1E1E24)
private val MyPlayerCardBorder    = Color(0xFF282830)
private val MyPlayerTextPrimary   = Color(0xFFF5F5F7)
private val MyPlayerTextSecondary = Color(0xFF9A9AA6)
// Day (light)
private val MyPlayerDayBackground = Color(0xFFFFFFFF)
private val MyPlayerDaySurface    = Color(0xFFF7F7F9)
private val MyPlayerDaySurfaceHigh = Color(0xFFEFEFF2)
private val MyPlayerDayCardBorder = Color(0xFFE2E2E8)
private val MyPlayerDayTextPrimary = Color(0xFF17171C)
private val MyPlayerDayTextSecondary = Color(0xFF6B6B76)

// ── Crimson Neo-Brutalist Light Poster Palette (Strictly Light Mode Only) ──
val CrimsonHeroRed          = Color(0xFFC81912) // Bold poster crimson red band
val CrimsonBrightRed        = Color(0xFFE8302A) // High-energy accent red
val CrimsonDeepRed          = Color(0xFF9B1410) // Deep red highlight
val CrimsonEmerald          = Color(0xFF0E7A43) // Bold forest/emerald green band
val CrimsonRoyalBlue        = Color(0xFF144BC6) // Bold cobalt/royal blue band
val CrimsonGold             = Color(0xFFF7C61D) // Vivid sunburst yellow/gold band
val CrimsonMagenta          = Color(0xFFC01860) // Bold berry/magenta band
val CrimsonTeal             = Color(0xFF0D736B) // Deep poster teal band
val CrimsonInkNavy          = Color(0xFF0F1B38) // Deep ink navy accent
val CrimsonLiveGreen        = Color(0xFF38E54D) // Live indicator dot

val CrimsonDayBg            = Color(0xFFFBF7EE) // Warm cream paper canvas
val CrimsonDaySurface       = Color(0xFFFFFFFF) // Crisp poster white card
val CrimsonDaySurfaceLow    = Color(0xFFF6EFE1) // Warm cream subtle panel
val CrimsonDaySurfaceHigh   = Color(0xFFFFF3C4) // Warm sunlit highlight
val CrimsonDayInk           = Color(0xFF111111) // Solid comic black ink / borders / hard shadows
val CrimsonDayMuted         = Color(0xFF3E3B34) // High-contrast muted ink
val CrimsonDayBorder        = Color(0xFF111111) // Crisp solid Neo-Brutalist black border

/** Multi-color section/card block matching the MyPlayer Poster multi-band Light UI. */
data class PosterBlockPalette(
    val bg: Color,
    val fg: Color,
    val mutedFg: Color,
    val border: Color,
    val badgeBg: Color,
    val badgeFg: Color
)

private val CrimsonPosterDayBlocks = listOf(
    // 0: Bold Crimson Red band
    PosterBlockPalette(
        bg = CrimsonHeroRed,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.90f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    ),
    // 1: Bold Emerald Green band
    PosterBlockPalette(
        bg = CrimsonEmerald,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.90f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    ),
    // 2: Bold Royal Blue band
    PosterBlockPalette(
        bg = CrimsonRoyalBlue,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.90f),
        border = CrimsonDayInk,
        badgeBg = PureWhite,
        badgeFg = CrimsonDayInk
    ),
    // 3: Vivid Sunburst Yellow/Gold band
    PosterBlockPalette(
        bg = CrimsonGold,
        fg = CrimsonDayInk,
        mutedFg = Color(0xFF2B2618),
        border = CrimsonDayInk,
        badgeBg = CrimsonDayInk,
        badgeFg = CrimsonGold
    ),
    // 4: Bold Berry Magenta band
    PosterBlockPalette(
        bg = CrimsonMagenta,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.90f),
        border = CrimsonDayInk,
        badgeBg = PureWhite,
        badgeFg = CrimsonDayInk
    ),
    // 5: Deep Poster Teal band
    PosterBlockPalette(
        bg = CrimsonTeal,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.90f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    ),
    // 6: Crisp Daylight Paper White band
    PosterBlockPalette(
        bg = CrimsonDayBg,
        fg = CrimsonDayInk,
        mutedFg = CrimsonDayMuted,
        border = CrimsonDayInk,
        badgeBg = CrimsonHeroRed,
        badgeFg = PureWhite
    )
)

/** Returns the Light-mode Neo-Brutalist multi-color poster block (Crimson UI is Light Mode only). */
fun crimsonPosterBlock(index: Int, @Suppress("UNUSED_PARAMETER") isDark: Boolean = false): PosterBlockPalette {
    return CrimsonPosterDayBlocks[Math.floorMod(index, CrimsonPosterDayBlocks.size)]
}

// ── Theme Tokens (Original Light/Dark + Crimson Light-Only Neo-Brutalist) ──
val Primary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonHeroRed
    } else {
        if (ThemeState.isDarkMode) PureWhite else MyPlayerDayTextPrimary
    }

val OnPrimary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        PureWhite
    } else {
        if (ThemeState.isDarkMode) CharcoalPrimary else PureWhite
    }

val PrimaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        Color(0xFFFCE2E0)
    } else {
        if (ThemeState.isDarkMode) Color(0xFF3A3A42) else Color(0xFFEDEDEF)
    }

val OnPrimaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) PureWhite else MyPlayerDayTextPrimary
    }

val Secondary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayMuted
    } else {
        if (ThemeState.isDarkMode) MyPlayerTextSecondary else MyPlayerDayTextSecondary
    }

val OnSecondary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        PureWhite
    } else {
        if (ThemeState.isDarkMode) CharcoalPrimary else PureWhite
    }

val SecondaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonGold
    } else {
        if (ThemeState.isDarkMode) Color(0xFF1B1B20) else Color(0xFFF5F5F7)
    }

val OnSecondaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) PureWhite else MyPlayerDayTextPrimary
    }

val Tertiary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonRoyalBlue
    } else {
        Color(0xFF8B5CF6)
    }

val OnTertiary: Color
    get() = PureWhite

val TertiaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        Color(0xFFD6F0ED)
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurfaceHigh else MyPlayerDaySurfaceHigh
    }

val OnTertiaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        PureWhite
    }

val Background: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayBg
    } else {
        if (ThemeState.isDarkMode) MyPlayerBlack else MyPlayerDayBackground
    }

val OnBackground: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) MyPlayerTextPrimary else MyPlayerDayTextPrimary
    }

val Surface: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDaySurface
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurface else MyPlayerDaySurface
    }

val SurfaceVariant: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDaySurfaceLow
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurfaceHigh else MyPlayerDaySurfaceHigh
    }

val Outline: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) MyPlayerCardBorder else MyPlayerDayCardBorder
    }

val CardBorderOlive: Color      get() = Outline
val OutlineVariant: Color       get() = CardBorderOlive

val Error                       = Color(0xFFD32F2F)
val OnError                     = PureWhite
val ErrorContainer              = Color(0xFFFFDAD6)
val OnErrorContainer            = Color(0xFF93000A)

val NeonLimePrimary: Color      get() = Primary
val OnNeonLime: Color           get() = OnPrimary
val ClayPrimary: Color          get() = Primary
val OnClayPrimary: Color        get() = OnPrimary
val ClaySecondary: Color        get() = Secondary
val ClayTertiary: Color         get() = Secondary

// ── Backgrounds & Surfaces ────────────────────────────────────────────────
val DeepOliveBackground: Color    get() = Background
val CloudBlueBackground: Color    get() = Background
val SurfaceLight: Color           get() = Surface
val SurfaceContainerLowest: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDaySurface
    } else {
        if (ThemeState.isDarkMode) MyPlayerBlack else MyPlayerDayBackground
    }
val SurfaceContainerLow: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDaySurfaceLow
    } else {
        if (ThemeState.isDarkMode) Color(0xFF101014) else MyPlayerDaySurface
    }
val SurfaceContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDaySurface
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurface else Color(0xFFF2F2F4)
    }
val SurfaceContainerHigh: Color   get() = SurfaceVariant
val SurfaceContainerHighest: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDaySurfaceHigh
    } else {
        Outline
    }

// ── Text & Content ────────────────────────────────────────────────────────
val OnSurface: Color        get() = OnBackground
val OnSurfaceVariant: Color get() = Secondary
val TextMuted: Color        get() = Secondary

// ── Borders & Shadows ─────────────────────────────────────────────────────
val NeonLimeGlow: Color     get() = Primary

val ClayShadowOuter: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) Color(0xFF000000).copy(alpha = 0.25f) else Color(0xFF171C26).copy(alpha = 0.06f)
    }

val ClayShadowInnerLight: Color
    get() = if (ThemeState.isCrimsonTheme) {
        PureWhite
    } else {
        if (ThemeState.isDarkMode) Color(0xFFFFFFFF).copy(alpha = 0.06f) else Color(0xFFFFFFFF).copy(alpha = 0.80f)
    }

val ClayShadowInnerDark: Color
    get() = if (ThemeState.isCrimsonTheme) {
        CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) Color(0xFF000000).copy(alpha = 0.35f) else Color(0xFF171C26).copy(alpha = 0.05f)
    }

val GradientPrimarySecondary: List<Color>
    get() = if (ThemeState.isCrimsonTheme) {
        listOf(CrimsonHeroRed, CrimsonGold)
    } else {
        if (ThemeState.isDarkMode) listOf(PureWhite, SilverMuted) else listOf(CharcoalPrimary, SlateSecondary)
    }

val GradientPrimaryTertiary: List<Color>
    get() = if (ThemeState.isCrimsonTheme) {
        listOf(CrimsonEmerald, CrimsonRoyalBlue)
    } else {
        if (ThemeState.isDarkMode) listOf(PureWhite, SlateSecondary) else listOf(CharcoalPrimary, SilverMuted)
    }

val GradientBannerCard: List<Color>
    get() = if (ThemeState.isCrimsonTheme) {
        listOf(CrimsonHeroRed, CrimsonHeroRed)
    } else {
        if (ThemeState.isDarkMode) listOf(MyPlayerSurfaceHigh, MyPlayerBlack) else listOf(SoftGraySurface, PureWhite)
    }