package com.myplayer.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// ── Dual UI Theme Modes (User-selectable: Original UI vs Website Crimson Poster UI) ──
enum class AppUiTheme(
    val key: String,
    val displayName: String,
    val tagline: String
) {
    ORIGINAL(
        key = "original",
        displayName = "Original UI",
        tagline = "Signature monochrome & purple glass"
    ),
    CRIMSON_POSTER(
        key = "crimson_poster",
        displayName = "Crimson Poster",
        tagline = "Editorial crimson, gold & midnight OLED"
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

    fun toggle() {
        val next = !isDarkMode
        isDarkMode = next
        onThemeChanged?.invoke(next)
    }

    fun setDark(enabled: Boolean) {
        isDarkMode = enabled
        onThemeChanged?.invoke(enabled)
    }

    @JvmName("applyUiTheme")
    fun setUiTheme(theme: AppUiTheme) {
        if (uiTheme == theme) return
        uiTheme = theme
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

// ── Crimson Poster Website Palette (style.css Day Warm Paper + Night Midnight OLED) ──
// Day Mode tokens
val CrimsonHeroRed          = Color(0xFFC81D18) // --hero-bg
val CrimsonBrightRed        = Color(0xFFE8302A) // meta theme-color / accent pop
val CrimsonDeepRed          = Color(0xFF9B1410) // deep gradient stop
val CrimsonGold             = Color(0xFFF7C61D) // --s1-bg
val CrimsonTeal             = Color(0xFF0D736B) // --s2-bg
val CrimsonMagenta          = Color(0xFFC01860) // --s3-bg
val CrimsonEmerald          = Color(0xFF0E7745) // --s5-bg
val CrimsonRoyalBlue        = Color(0xFF1A52D4) // --s6-bg
val CrimsonInkNavy          = Color(0xFF0F1B38) // --s4-right-bg
val CrimsonLiveGreen        = Color(0xFF38E54D) // live indicator dot

val CrimsonDayBg            = Color(0xFFFBF7EE) // --chrome-bg (warm paper)
val CrimsonDaySurface       = Color(0xFFFFFFFF) // crisp poster white card
val CrimsonDaySurfaceLow    = Color(0xFFF6EFE1) // warm cream subtle panel
val CrimsonDaySurfaceHigh   = Color(0xFFEEE5D3) // warm parchment elevated pill
val CrimsonDayInk           = Color(0xFF111111) // --chrome-text
val CrimsonDayMuted         = Color(0xFF5A564D) // --chrome-muted
val CrimsonDayBorder        = Color(0x2E111111) // subtle ink hairline

// Night Mode tokens (Midnight OLED Listening Stage)
val CrimsonNightBg          = Color(0xFF090E1C) // --chrome-bg (dark)
val CrimsonNightHero        = Color(0xFF0E1730) // --hero-bg (dark)
val CrimsonNightSurfaceLow  = Color(0xFF0D152B) // console / CTA bg
val CrimsonNightSurface     = Color(0xFF121E3D) // --s1-bg elevated navy
val CrimsonNightSurfaceHigh = Color(0xFF1B2B52) // highlighted navy pill
val CrimsonNightInk         = Color(0xFFF8FAFC) // --chrome-text (dark)
val CrimsonNightMuted       = Color(0xFF94A3B8) // --chrome-muted (dark)
val CrimsonNightGold        = Color(0xFFF5C518) // gold highlight (dark)
val CrimsonNightCyan        = Color(0xFF00D2FF) // cyan accent (dark)
val CrimsonNightBorder      = Color(0x26FFFFFF) // crisp translucent dark hairline

/** Multi-color section/card block matching docs/style.css Day & Night poster bands. */
data class PosterBlockPalette(
    val bg: Color,
    val fg: Color,
    val mutedFg: Color,
    val border: Color,
    val badgeBg: Color,
    val badgeFg: Color
)

private val CrimsonPosterDayBlocks = listOf(
    // 0: Hero Crimson (--hero-bg)
    PosterBlockPalette(
        bg = CrimsonHeroRed,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.86f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    ),
    // 1: Vibrant Gold (--s1-bg)
    PosterBlockPalette(
        bg = CrimsonGold,
        fg = CrimsonDayInk,
        mutedFg = Color(0xFF2B2618),
        border = CrimsonDayInk,
        badgeBg = CrimsonDayInk,
        badgeFg = CrimsonGold
    ),
    // 2: Deep Teal (--s2-bg)
    PosterBlockPalette(
        bg = CrimsonTeal,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.86f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    ),
    // 3: Bold Magenta (--s3-bg)
    PosterBlockPalette(
        bg = CrimsonMagenta,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.86f),
        border = CrimsonDayInk,
        badgeBg = PureWhite,
        badgeFg = CrimsonDayInk
    ),
    // 4: Emerald Green (--s5-bg)
    PosterBlockPalette(
        bg = CrimsonEmerald,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.86f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    ),
    // 5: Royal Blue (--s6-bg)
    PosterBlockPalette(
        bg = CrimsonRoyalBlue,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.86f),
        border = CrimsonDayInk,
        badgeBg = PureWhite,
        badgeFg = CrimsonDayInk
    ),
    // 6: Midnight Ink Navy (--s4-right-bg)
    PosterBlockPalette(
        bg = CrimsonInkNavy,
        fg = PureWhite,
        mutedFg = PureWhite.copy(alpha = 0.86f),
        border = CrimsonDayInk,
        badgeBg = CrimsonGold,
        badgeFg = CrimsonDayInk
    )
)

private val CrimsonPosterNightBlocks = listOf(
    // 0: Crimson Stage
    PosterBlockPalette(
        bg = Color(0xFF2A111A),
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = CrimsonBrightRed.copy(alpha = 0.75f),
        badgeBg = CrimsonBrightRed,
        badgeFg = PureWhite
    ),
    // 1: Gold Stage
    PosterBlockPalette(
        bg = Color(0xFF241D0C),
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = CrimsonNightGold.copy(alpha = 0.75f),
        badgeBg = CrimsonNightGold,
        badgeFg = CrimsonNightBg
    ),
    // 2: Deep Teal Stage (--s2-bg dark)
    PosterBlockPalette(
        bg = Color(0xFF0D2538),
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = CrimsonNightCyan.copy(alpha = 0.70f),
        badgeBg = CrimsonNightCyan,
        badgeFg = CrimsonNightBg
    ),
    // 3: Magenta Plum Stage (--s3-bg dark)
    PosterBlockPalette(
        bg = Color(0xFF2B1234),
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = Color(0xFFF43F8E).copy(alpha = 0.75f),
        badgeBg = Color(0xFFF43F8E),
        badgeFg = PureWhite
    ),
    // 4: Emerald Slate Stage (--s5-bg dark)
    PosterBlockPalette(
        bg = Color(0xFF0F2429),
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = CrimsonLiveGreen.copy(alpha = 0.70f),
        badgeBg = CrimsonLiveGreen,
        badgeFg = CrimsonNightBg
    ),
    // 5: Royal Blue Stage (--s6-bg dark)
    PosterBlockPalette(
        bg = Color(0xFF10204A),
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = Color(0xFF60A5FA).copy(alpha = 0.75f),
        badgeBg = Color(0xFF60A5FA),
        badgeFg = CrimsonNightBg
    ),
    // 6: Midnight Navy Stage
    PosterBlockPalette(
        bg = CrimsonNightHero,
        fg = CrimsonNightInk,
        mutedFg = CrimsonNightMuted,
        border = CrimsonNightGold.copy(alpha = 0.55f),
        badgeBg = CrimsonNightGold,
        badgeFg = CrimsonNightBg
    )
)

fun crimsonPosterBlock(index: Int, isDark: Boolean = ThemeState.isDarkMode): PosterBlockPalette {
    val pool = if (isDark) CrimsonPosterNightBlocks else CrimsonPosterDayBlocks
    return pool[Math.floorMod(index, pool.size)]
}

// ── Theme Tokens (dual-theme + day/night adaptive for legacy & direct token callers) ──
val Primary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonBrightRed else CrimsonHeroRed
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
        if (ThemeState.isDarkMode) Color(0xFF3E1622) else Color(0xFFFCE2E0)
    } else {
        if (ThemeState.isDarkMode) Color(0xFF3A3A42) else Color(0xFFEDEDEF)
    }

val OnPrimaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightInk else CrimsonHeroRed
    } else {
        if (ThemeState.isDarkMode) PureWhite else MyPlayerDayTextPrimary
    }

val Secondary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightMuted else CrimsonDayMuted
    } else {
        if (ThemeState.isDarkMode) MyPlayerTextSecondary else MyPlayerDayTextSecondary
    }

val OnSecondary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightBg else PureWhite
    } else {
        if (ThemeState.isDarkMode) CharcoalPrimary else PureWhite
    }

val SecondaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightHero else Color(0xFFFFF3C4)
    } else {
        if (ThemeState.isDarkMode) Color(0xFF1B1B20) else Color(0xFFF5F5F7)
    }

val OnSecondaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightGold else CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) PureWhite else MyPlayerDayTextPrimary
    }

val Tertiary: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightGold else CrimsonTeal
    } else {
        Color(0xFF8B5CF6)
    }

val OnTertiary: Color
    get() = if (ThemeState.isCrimsonTheme && ThemeState.isDarkMode) CrimsonNightBg else PureWhite

val TertiaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) Color(0xFF2B2614) else Color(0xFFD6F0ED)
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurfaceHigh else MyPlayerDaySurfaceHigh
    }

val OnTertiaryContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightGold else CrimsonTeal
    } else {
        PureWhite
    }

val Background: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightBg else CrimsonDayBg
    } else {
        if (ThemeState.isDarkMode) MyPlayerBlack else MyPlayerDayBackground
    }

val OnBackground: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightInk else CrimsonDayInk
    } else {
        if (ThemeState.isDarkMode) MyPlayerTextPrimary else MyPlayerDayTextPrimary
    }

val Surface: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightHero else CrimsonDaySurface
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurface else MyPlayerDaySurface
    }

val SurfaceVariant: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightSurface else CrimsonDaySurfaceHigh
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurfaceHigh else MyPlayerDaySurfaceHigh
    }

val Outline: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightBorder else CrimsonDayBorder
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
        if (ThemeState.isDarkMode) CrimsonNightBg else CrimsonDaySurface
    } else {
        if (ThemeState.isDarkMode) MyPlayerBlack else MyPlayerDayBackground
    }
val SurfaceContainerLow: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightSurfaceLow else CrimsonDaySurfaceLow
    } else {
        if (ThemeState.isDarkMode) Color(0xFF101014) else MyPlayerDaySurface
    }
val SurfaceContainer: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightHero else CrimsonDaySurface
    } else {
        if (ThemeState.isDarkMode) MyPlayerSurface else Color(0xFFF2F2F4)
    }
val SurfaceContainerHigh: Color   get() = SurfaceVariant
val SurfaceContainerHighest: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightSurfaceHigh else CrimsonDaySurfaceHigh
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
        if (ThemeState.isDarkMode) Color(0xFF000000).copy(alpha = 0.42f) else CrimsonDayInk.copy(alpha = 0.14f)
    } else {
        if (ThemeState.isDarkMode) Color(0xFF000000).copy(alpha = 0.25f) else Color(0xFF171C26).copy(alpha = 0.06f)
    }

val ClayShadowInnerLight: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) CrimsonNightGold.copy(alpha = 0.16f) else Color(0xFFFFFFFF).copy(alpha = 0.90f)
    } else {
        if (ThemeState.isDarkMode) Color(0xFFFFFFFF).copy(alpha = 0.06f) else Color(0xFFFFFFFF).copy(alpha = 0.80f)
    }

val ClayShadowInnerDark: Color
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) Color(0xFF000000).copy(alpha = 0.45f) else CrimsonDayInk.copy(alpha = 0.14f)
    } else {
        if (ThemeState.isDarkMode) Color(0xFF000000).copy(alpha = 0.35f) else Color(0xFF171C26).copy(alpha = 0.05f)
    }

val GradientPrimarySecondary: List<Color>
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) listOf(CrimsonBrightRed, CrimsonNightGold) else listOf(CrimsonHeroRed, CrimsonGold)
    } else {
        if (ThemeState.isDarkMode) listOf(PureWhite, SilverMuted) else listOf(CharcoalPrimary, SlateSecondary)
    }

val GradientPrimaryTertiary: List<Color>
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) listOf(CrimsonNightGold, CrimsonNightCyan) else listOf(CrimsonHeroRed, CrimsonTeal)
    } else {
        if (ThemeState.isDarkMode) listOf(PureWhite, SlateSecondary) else listOf(CharcoalPrimary, SilverMuted)
    }

val GradientBannerCard: List<Color>
    get() = if (ThemeState.isCrimsonTheme) {
        if (ThemeState.isDarkMode) listOf(CrimsonNightSurface, CrimsonNightBg) else listOf(CrimsonHeroRed, CrimsonDeepRed)
    } else {
        if (ThemeState.isDarkMode) listOf(MyPlayerSurfaceHigh, MyPlayerBlack) else listOf(SoftGraySurface, PureWhite)
    }