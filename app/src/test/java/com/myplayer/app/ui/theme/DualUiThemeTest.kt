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
    fun themeState_crimsonUiEnforcesLightModeOnlyAndAdaptsColorTokensCleanly() {
        val prevDark = ThemeState.isDarkMode
        val prevTheme = ThemeState.uiTheme
        val prevUiCallback = ThemeState.onUiThemeChanged
        val prevDarkCallback = ThemeState.onThemeChanged
        val uiCallbackEvents = mutableListOf<AppUiTheme>()
        val darkCallbackEvents = mutableListOf<Boolean>()
        try {
            ThemeState.uiTheme = AppUiTheme.ORIGINAL
            ThemeState.isDarkMode = true
            ThemeState.onUiThemeChanged = { uiCallbackEvents += it }
            ThemeState.onThemeChanged = { darkCallbackEvents += it }

            // Re-selecting the current theme must not re-fire persistence callbacks
            ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
            assertFalse(ThemeState.isCrimsonTheme)
            assertTrue(ThemeState.effectiveDarkMode)
            assertTrue(uiCallbackEvents.isEmpty())

            // Switching to Crimson UI must automatically force Light Mode (Dark Mode removed from Crimson UI)
            ThemeState.setUiTheme(AppUiTheme.CRIMSON_POSTER)
            assertTrue(ThemeState.isCrimsonTheme)
            assertFalse(ThemeState.isDarkMode)
            assertFalse(ThemeState.effectiveDarkMode)
            assertEquals(listOf(AppUiTheme.CRIMSON_POSTER), uiCallbackEvents)
            assertEquals(listOf(false), darkCallbackEvents)
            assertEquals(CrimsonHeroRed, Primary)
            assertEquals(CrimsonDayBg, Background)
            assertEquals(CrimsonDayInk, Outline)

            // Trying to enable Dark Mode while Crimson UI is active must keep Light Mode locked
            ThemeState.setDark(true)
            assertFalse(ThemeState.isDarkMode)
            assertFalse(ThemeState.effectiveDarkMode)
            ThemeState.toggle()
            assertFalse(ThemeState.isDarkMode)
            assertFalse(ThemeState.effectiveDarkMode)

            // Switching back to Original UI restores Dark/Light mode toggling
            ThemeState.toggleUiTheme()
            assertEquals(AppUiTheme.ORIGINAL, ThemeState.uiTheme)
            assertFalse(ThemeState.isCrimsonTheme)
            ThemeState.setDark(true)
            assertTrue(ThemeState.isDarkMode)
            assertTrue(ThemeState.effectiveDarkMode)
            assertEquals(listOf(AppUiTheme.CRIMSON_POSTER, AppUiTheme.ORIGINAL), uiCallbackEvents)
        } finally {
            ThemeState.onUiThemeChanged = prevUiCallback
            ThemeState.onThemeChanged = prevDarkCallback
            ThemeState.isDarkMode = prevDark
            ThemeState.uiTheme = prevTheme
        }
    }

    @Test
    fun crimsonPosterBlock_exposesLightOnlyMultiColorNeoBrutalistBands() {
        val dayBgs = (0..6).map { crimsonPosterBlock(it).bg }
        assertEquals(7, dayBgs.distinct().size)
        assertEquals(CrimsonHeroRed, dayBgs[0])
        assertEquals(CrimsonEmerald, dayBgs[1])
        assertEquals(CrimsonRoyalBlue, dayBgs[2])
        assertEquals(CrimsonGold, dayBgs[3])
        assertEquals(CrimsonMagenta, dayBgs[4])
        assertEquals(CrimsonTeal, dayBgs[5])
        assertEquals(CrimsonDayBg, dayBgs[6])

        // Even if isDark=true is passed by a legacy caller, Crimson UI stays strictly Light Mode
        assertEquals(crimsonPosterBlock(0, isDark = false), crimsonPosterBlock(0, isDark = true))
        assertEquals(crimsonPosterBlock(0), crimsonPosterBlock(7))
    }
}
