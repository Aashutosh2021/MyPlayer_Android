package com.myplayer.app.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Synchronous, zero-flash runtime bridge between [StudioSettingsStore] (DataStore)
 * and live Compose UI (`MyPlayerTheme`, `MainActivity`, `MainScreen`, `FloatingNavBar`,
 * `HomeScreen`, `LyricsTab`, and Settings sub-screens).
 */
object StudioRuntimeBridge {
    private const val PREFS_NAME = "studio_runtime_prefs"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_DYNAMIC_THEME = "dynamic_theme"
    private const val KEY_PURE_BLACK = "pure_black"
    private const val KEY_SELECTED_COLOR_ARGB = "selected_theme_color_argb"
    private const val KEY_PLAYER_DESIGN = "player_design"
    private const val KEY_SLIDER_STYLE = "slider_style"
    private const val KEY_MINI_PLAYER_DESIGN = "mini_player_design"
    private const val KEY_DEFAULT_TAB = "default_tab"
    private const val KEY_GRID_SIZE = "grid_size"
    private const val KEY_NAV_BAR_STYLE = "nav_bar_style"
    private const val KEY_SLIM_NAV_BAR = "slim_nav_bar"
    private const val KEY_SHOW_HOME_GREETING = "show_home_greeting"
    private const val KEY_SHOW_HOME_SEARCH = "show_home_search_bar"
    private const val KEY_FESTIVAL_TOUCHES = "festival_touches"
    private const val KEY_DISABLE_SCREENSHOT = "disable_screenshot"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_LYRICS_POSITION = "lyrics_position"
    private const val KEY_LYRICS_TEXT_SIZE = "lyrics_text_size"
    private const val KEY_LYRICS_LINE_SPACING = "lyrics_line_spacing"
    private const val KEY_LYRICS_GLOW = "lyrics_glow"

    var snapshot by mutableStateOf(StudioSettingsSnapshot())

    /** Live height of MyPlayer's floating bottom navigation bar + MiniPlayer for safe padding. */
    var bottomBarPadding by mutableStateOf(0.dp)

    fun initFromPrefs(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val darkMode = runCatching {
                StudioDarkMode.valueOf(prefs.getString(KEY_DARK_MODE, StudioDarkMode.AUTO.name) ?: StudioDarkMode.AUTO.name)
            }.getOrDefault(StudioDarkMode.AUTO)
            val playerDesign = runCatching {
                StudioPlayerDesign.valueOf(
                    prefs.getString(KEY_PLAYER_DESIGN, StudioPlayerDesign.CLASSIC.name) ?: StudioPlayerDesign.CLASSIC.name
                )
            }.getOrDefault(StudioPlayerDesign.CLASSIC)
            val sliderStyle = runCatching {
                StudioSliderStyle.valueOf(
                    prefs.getString(KEY_SLIDER_STYLE, StudioSliderStyle.SLIM.name) ?: StudioSliderStyle.SLIM.name
                )
            }.getOrDefault(StudioSliderStyle.SLIM)
            val miniDesign = runCatching {
                StudioMiniPlayerDesign.valueOf(
                    prefs.getString(KEY_MINI_PLAYER_DESIGN, StudioMiniPlayerDesign.MODERN.name) ?: StudioMiniPlayerDesign.MODERN.name
                )
            }.getOrDefault(StudioMiniPlayerDesign.MODERN)
            val defaultTab = runCatching {
                StudioDefaultTab.valueOf(
                    prefs.getString(KEY_DEFAULT_TAB, StudioDefaultTab.HOME.name) ?: StudioDefaultTab.HOME.name
                )
            }.getOrDefault(StudioDefaultTab.HOME)
            val gridSize = runCatching {
                StudioGridSize.valueOf(
                    prefs.getString(KEY_GRID_SIZE, StudioGridSize.SMALL.name) ?: StudioGridSize.SMALL.name
                )
            }.getOrDefault(StudioGridSize.SMALL)
            val navBarStyle = runCatching {
                StudioNavBarStyle.valueOf(
                    prefs.getString(KEY_NAV_BAR_STYLE, StudioNavBarStyle.PILL.name) ?: StudioNavBarStyle.PILL.name
                )
            }.getOrDefault(StudioNavBarStyle.PILL)
            val lyricsPos = runCatching {
                StudioLyricsPosition.valueOf(
                    prefs.getString(KEY_LYRICS_POSITION, StudioLyricsPosition.CENTER.name) ?: StudioLyricsPosition.CENTER.name
                )
            }.getOrDefault(StudioLyricsPosition.CENTER)

            snapshot = snapshot.copy(
                darkMode = darkMode,
                dynamicTheme = prefs.getBoolean(KEY_DYNAMIC_THEME, true),
                pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false),
                pureBlackMiniPlayer = prefs.getBoolean(KEY_PURE_BLACK, false),
                selectedThemeColorArgb = prefs.getInt(KEY_SELECTED_COLOR_ARGB, 0),
                playerDesign = playerDesign,
                sliderStyle = sliderStyle,
                miniPlayerDesign = miniDesign,
                defaultTab = defaultTab,
                gridSize = gridSize,
                navBarStyle = navBarStyle,
                slimNavBar = prefs.getBoolean(KEY_SLIM_NAV_BAR, false),
                showHomeGreeting = prefs.getBoolean(KEY_SHOW_HOME_GREETING, true),
                showHomeSearchBar = prefs.getBoolean(KEY_SHOW_HOME_SEARCH, true),
                festivalTouches = prefs.getBoolean(KEY_FESTIVAL_TOUCHES, true),
                disableScreenshot = prefs.getBoolean(KEY_DISABLE_SCREENSHOT, false),
                keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
                lyricsPosition = lyricsPos,
                lyricsTextSize = prefs.getFloat(KEY_LYRICS_TEXT_SIZE, 36f),
                lyricsLineSpacing = prefs.getFloat(KEY_LYRICS_LINE_SPACING, 1.3f),
                lyricsGlowEffect = prefs.getBoolean(KEY_LYRICS_GLOW, true)
            )
        } catch (_: Exception) {}
    }

    fun syncSnapshot(context: Context, next: StudioSettingsSnapshot) {
        snapshot = next
        try {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DARK_MODE, next.darkMode.name)
                .putBoolean(KEY_DYNAMIC_THEME, next.dynamicTheme)
                .putBoolean(KEY_PURE_BLACK, next.pureBlack)
                .putInt(KEY_SELECTED_COLOR_ARGB, next.selectedThemeColorArgb)
                .putString(KEY_PLAYER_DESIGN, next.playerDesign.name)
                .putString(KEY_SLIDER_STYLE, next.sliderStyle.name)
                .putString(KEY_MINI_PLAYER_DESIGN, next.miniPlayerDesign.name)
                .putString(KEY_DEFAULT_TAB, next.defaultTab.name)
                .putString(KEY_GRID_SIZE, next.gridSize.name)
                .putString(KEY_NAV_BAR_STYLE, next.navBarStyle.name)
                .putBoolean(KEY_SLIM_NAV_BAR, next.slimNavBar)
                .putBoolean(KEY_SHOW_HOME_GREETING, next.showHomeGreeting)
                .putBoolean(KEY_SHOW_HOME_SEARCH, next.showHomeSearchBar)
                .putBoolean(KEY_FESTIVAL_TOUCHES, next.festivalTouches)
                .putBoolean(KEY_DISABLE_SCREENSHOT, next.disableScreenshot)
                .putBoolean(KEY_KEEP_SCREEN_ON, next.keepScreenOn)
                .putString(KEY_LYRICS_POSITION, next.lyricsPosition.name)
                .putFloat(KEY_LYRICS_TEXT_SIZE, next.lyricsTextSize)
                .putFloat(KEY_LYRICS_LINE_SPACING, next.lyricsLineSpacing)
                .putBoolean(KEY_LYRICS_GLOW, next.lyricsGlowEffect)
                .apply()
        } catch (_: Exception) {}
    }

    fun applyThemeColor(context: Context, argb: Int, dynamic: Boolean) {
        val updated = snapshot.copy(
            dynamicTheme = dynamic,
            selectedThemeColorArgb = if (dynamic) 0 else argb
        )
        syncSnapshot(context, updated)
    }

    fun applyDarkMode(context: Context, mode: StudioDarkMode, pureBlack: Boolean) {
        val updated = snapshot.copy(
            darkMode = mode,
            pureBlack = pureBlack,
            pureBlackMiniPlayer = pureBlack
        )
        syncSnapshot(context, updated)
    }

    fun resolveCustomColorArgb(state: StudioSettingsSnapshot = snapshot): Int? =
        if (!state.dynamicTheme && state.selectedThemeColorArgb != 0) state.selectedThemeColorArgb else null

    fun resolveDefaultTabRoute(tab: StudioDefaultTab = snapshot.defaultTab): String = when (tab) {
        StudioDefaultTab.HOME -> "home"
        StudioDefaultTab.SEARCH -> "search"
        StudioDefaultTab.LIBRARY -> "library"
    }

    fun resolveSafeBottomPadding(systemNavInset: Dp, extra: Dp = 24.dp): Dp =
        maxOf(systemNavInset, bottomBarPadding) + extra
}
