package com.myplayer.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualUiThemeTest {

    @Test
    fun appUiThemeFromKey_resolvesKnownAndFallsBackToOriginal() {
        assertEquals(AppUiTheme.ORIGINAL, AppUiTheme.fromKey("original"))
        assertEquals(AppUiTheme.CRIMSON_POSTER, AppUiTheme.fromKey("crimson_poster"))
        assertEquals(AppUiTheme.CRIMSON_POSTER, AppUiTheme.fromKey("CRIMSON_POSTER"))
        assertEquals(AppUiTheme.ORIGINAL, AppUiTheme.fromKey("unknown"))
        assertEquals(AppUiTheme.ORIGINAL, AppUiTheme.fromKey(null))
    }

    @Test
    fun themeState_switchesUiThemeAndAdaptsColorTokensCleanly() {
        val prevDark = ThemeState.isDarkMode
        val prevTheme = ThemeState.uiTheme
        val prevCallback = ThemeState.onUiThemeChanged
        val callbackEvents = mutableListOf<AppUiTheme>()
        try {
            ThemeState.uiTheme = AppUiTheme.ORIGINAL
            ThemeState.isDarkMode = true
            ThemeState.onUiThemeChanged = { callbackEvents += it }

            // Re-selecting the current theme must not re-fire persistence callbacks
            ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
            assertFalse(ThemeState.isCrimsonTheme)
            assertTrue(callbackEvents.isEmpty())

            // Switch to Crimson Poster in night & day modes
            ThemeState.setUiTheme(AppUiTheme.CRIMSON_POSTER)
            assertTrue(ThemeState.isCrimsonTheme)
            assertEquals(listOf(AppUiTheme.CRIMSON_POSTER), callbackEvents)
            assertEquals(CrimsonBrightRed, Primary)
            assertEquals(CrimsonNightBg, Background)

            ThemeState.isDarkMode = false
            assertEquals(CrimsonHeroRed, Primary)
            assertEquals(CrimsonDayBg, Background)

            // Toggle back to Original
            ThemeState.toggleUiTheme()
            assertEquals(AppUiTheme.ORIGINAL, ThemeState.uiTheme)
            assertFalse(ThemeState.isCrimsonTheme)
            assertEquals(listOf(AppUiTheme.CRIMSON_POSTER, AppUiTheme.ORIGINAL), callbackEvents)
        } finally {
            ThemeState.onUiThemeChanged = prevCallback
            ThemeState.isDarkMode = prevDark
            ThemeState.uiTheme = prevTheme
        }
    }

    @Test
    fun crimsonPosterBlock_exposesWebsiteMultiColorPaletteAcrossDayAndNight() {
        val dayBgs = (0..6).map { crimsonPosterBlock(it, isDark = false).bg }
        assertEquals(7, dayBgs.distinct().size)
        assertEquals(CrimsonHeroRed, dayBgs[0])
        assertEquals(CrimsonGold, dayBgs[1])
        assertEquals(CrimsonTeal, dayBgs[2])
        assertEquals(CrimsonMagenta, dayBgs[3])
        assertEquals(CrimsonEmerald, dayBgs[4])
        assertEquals(CrimsonRoyalBlue, dayBgs[5])
        assertEquals(CrimsonInkNavy, dayBgs[6])

        // Night mode preserves distinct multi-hue dark stages + glowing borders
        val nightBlocks = (0..6).map { crimsonPosterBlock(it, isDark = true) }
        assertEquals(7, nightBlocks.map { it.bg }.distinct().size)
        assertEquals(crimsonPosterBlock(0, isDark = false), crimsonPosterBlock(7, isDark = false))
    }
}
