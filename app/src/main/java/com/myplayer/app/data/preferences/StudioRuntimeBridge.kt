package com.myplayer.app.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Synchronous, zero-flash runtime bridge between [StudioSettingsStore] (DataStore)
 * and live Compose UI, playback services, lyrics providers, network routing,
 * and integrations. Persists the full snapshot as JSON so no field is dropped
 * or reset to mismatched defaults on cold start.
 */
object StudioRuntimeBridge {
    private const val PREFS_NAME = "studio_runtime_prefs"
    private const val KEY_SNAPSHOT_JSON = "studio_snapshot_json"

    // Legacy scalar keys kept for migration of pre-JSON installs.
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

    @Volatile
    private var initialized = false
    private val prefsWriterExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "studio-prefs-writer").apply { isDaemon = true }
    }
    private val itagQueryRegex = Regex("""[?&]itag=([^&#]+)""", RegexOption.IGNORE_CASE)

    var snapshot by mutableStateOf(StudioSettingsSnapshot())

    /** Live height of MyPlayer's floating bottom navigation bar + MiniPlayer for safe padding. */
    var bottomBarPadding by mutableStateOf(0.dp)

    fun initFromPrefs(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            try {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val jsonRaw = prefs.getString(KEY_SNAPSHOT_JSON, null)
                if (!jsonRaw.isNullOrBlank()) {
                    snapshot = decodeSnapshotFromJson(jsonRaw)
                    initialized = true
                    return
                }
                // Legacy scalar migration fallback using exact StudioSettingsSnapshot defaults.
                val defaults = StudioSettingsSnapshot()
                snapshot = defaults.copy(
                    darkMode = parseEnum(prefs.getString(KEY_DARK_MODE, defaults.darkMode.name), defaults.darkMode),
                    dynamicTheme = prefs.getBoolean(KEY_DYNAMIC_THEME, defaults.dynamicTheme),
                    pureBlack = prefs.getBoolean(KEY_PURE_BLACK, defaults.pureBlack),
                    selectedThemeColorArgb = prefs.getInt(KEY_SELECTED_COLOR_ARGB, defaults.selectedThemeColorArgb),
                    playerDesign = parseEnum(prefs.getString(KEY_PLAYER_DESIGN, defaults.playerDesign.name), defaults.playerDesign),
                    sliderStyle = parseEnum(prefs.getString(KEY_SLIDER_STYLE, defaults.sliderStyle.name), defaults.sliderStyle),
                    miniPlayerDesign = parseEnum(prefs.getString(KEY_MINI_PLAYER_DESIGN, defaults.miniPlayerDesign.name), defaults.miniPlayerDesign),
                    defaultTab = parseEnum(prefs.getString(KEY_DEFAULT_TAB, defaults.defaultTab.name), defaults.defaultTab),
                    gridSize = parseEnum(prefs.getString(KEY_GRID_SIZE, defaults.gridSize.name), defaults.gridSize),
                    navBarStyle = parseEnum(prefs.getString(KEY_NAV_BAR_STYLE, defaults.navBarStyle.name), defaults.navBarStyle),
                    slimNavBar = prefs.getBoolean(KEY_SLIM_NAV_BAR, defaults.slimNavBar),
                    showHomeGreeting = prefs.getBoolean(KEY_SHOW_HOME_GREETING, defaults.showHomeGreeting),
                    showHomeSearchBar = prefs.getBoolean(KEY_SHOW_HOME_SEARCH, defaults.showHomeSearchBar),
                    festivalTouches = prefs.getBoolean(KEY_FESTIVAL_TOUCHES, defaults.festivalTouches),
                    disableScreenshot = prefs.getBoolean(KEY_DISABLE_SCREENSHOT, defaults.disableScreenshot),
                    keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, defaults.keepScreenOn),
                    lyricsPosition = parseEnum(prefs.getString(KEY_LYRICS_POSITION, defaults.lyricsPosition.name), defaults.lyricsPosition),
                    lyricsTextSize = prefs.getFloat(KEY_LYRICS_TEXT_SIZE, defaults.lyricsTextSize),
                    lyricsLineSpacing = prefs.getFloat(KEY_LYRICS_LINE_SPACING, defaults.lyricsLineSpacing),
                    lyricsGlowEffect = prefs.getBoolean(KEY_LYRICS_GLOW, defaults.lyricsGlowEffect)
                )
            } catch (_: Exception) {
            } finally {
                initialized = true
            }
        }
    }

    fun syncSnapshot(context: Context, next: StudioSettingsSnapshot) {
        if (next == snapshot) return
        snapshot = next
        initialized = true
        val appContext = context.applicationContext
        prefsWriterExecutor.execute {
            try {
                val encoded = encodeSnapshotToJson(next)
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_SNAPSHOT_JSON, encoded)
                    .apply()
            } catch (_: Exception) {}
        }
    }

    fun hasStreamItagChanged(originalUrl: String?, renewedUrl: String?): Boolean {
        val orig = originalUrl?.let { itagQueryRegex.find(it)?.groupValues?.getOrNull(1)?.trim() }
        val fresh = renewedUrl?.let { itagQueryRegex.find(it)?.groupValues?.getOrNull(1)?.trim() }
        if (orig.isNullOrBlank() || fresh.isNullOrBlank()) return false
        return !orig.equals(fresh, ignoreCase = true)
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
            pureBlack = pureBlack
        )
        syncSnapshot(context, updated)
    }

    fun applyStudioPlayerDesign(context: Context, design: StudioPlayerDesign) {
        syncSnapshot(context, snapshot.copy(playerDesign = design, useStudioPlayerDesign = true))
    }

    fun applyUseStudioPlayerDesign(context: Context, enabled: Boolean) {
        syncSnapshot(context, snapshot.copy(useStudioPlayerDesign = enabled))
    }

    fun applyUseStudioMiniPlayer(context: Context, enabled: Boolean) {
        syncSnapshot(context, snapshot.copy(useStudioMiniPlayer = enabled))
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

    fun isTrackBlocked(
        id: String?,
        artist: String?,
        isExplicit: Boolean = false,
        isVideo: Boolean = false,
        durationSec: Int? = null,
        isShort: Boolean = false,
        state: StudioSettingsSnapshot = snapshot
    ): Boolean {
        if (!id.isNullOrBlank() && id in state.hiddenSongIds) return true
        if (!artist.isNullOrBlank() && state.blockedArtists.isNotEmpty()) {
            val normalizedArtist = artist.trim().lowercase()
            val blocked = state.blockedArtists.any { entry ->
                val token = entry.trim().lowercase()
                token.isNotEmpty() && (normalizedArtist == token || normalizedArtist.contains(token))
            }
            if (blocked) return true
        }
        if (state.hideExplicit && isExplicit) return true
        if (state.hideVideoSongs && isVideo) return true
        if (state.hideYoutubeShorts && (isShort || (isVideo && durationSec != null && durationSec in 1..60))) {
            return true
        }
        return false
    }

    fun computeScrobbleThresholdMs(
        durationMs: Long,
        state: StudioSettingsSnapshot = snapshot
    ): Long? {
        if (durationMs <= 0L) return null
        val minMs = state.scrobbleMinDurationSec.coerceAtLeast(0) * 1000L
        if (durationMs < minMs) return null
        val byPercent = (durationMs * state.scrobbleDelayPercent.coerceIn(0.1f, 1.0f)).toLong()
        val bySeconds = state.scrobbleDelaySeconds.coerceIn(10, 600) * 1000L
        return minOf(byPercent, bySeconds).coerceAtLeast(1_000L)
    }

    fun isProviderEnabled(provider: String, state: StudioSettingsSnapshot = snapshot): Boolean =
        when (provider.trim().lowercase()) {
            "lrclib" -> state.enableLrcLib
            "kugou" -> state.enableKugou
            "betterlyrics" -> state.enableBetterLyrics
            "paxsenix" -> state.enablePaxsenix
            "lyricsplus" -> state.enableLyricsPlus
            else -> true
        }

    fun providerOrderScore(provider: String, state: StudioSettingsSnapshot = snapshot): Int {
        if (!isProviderEnabled(provider, state)) return Int.MAX_VALUE
        val target = provider.trim().lowercase()
        val idx = state.lyricsProviderOrder.indexOfFirst { it.trim().lowercase() == target }
        return if (idx >= 0) idx else state.lyricsProviderOrder.size
    }

    fun encodeSnapshotToJson(s: StudioSettingsSnapshot): String {
        val o = JSONObject()
        // Theme / Look & Feel
        o.put("darkMode", s.darkMode.name)
        o.put("dynamicTheme", s.dynamicTheme)
        o.put("pureBlack", s.pureBlack)
        o.put("pureBlackMiniPlayer", s.pureBlackMiniPlayer)
        o.put("selectedThemeColorArgb", s.selectedThemeColorArgb)
        o.put("playerDesign", s.playerDesign.name)
        o.put("useStudioPlayerDesign", s.useStudioPlayerDesign)
        o.put("sliderStyle", s.sliderStyle.name)
        o.put("miniPlayerDesign", s.miniPlayerDesign.name)
        o.put("useStudioMiniPlayer", s.useStudioMiniPlayer)
        val mpButtons = JSONObject()
        s.miniPlayerButtons.forEach { (design, actions) ->
            mpButtons.put(design.name, JSONArray(actions.map { it.id }))
        }
        o.put("miniPlayerButtons", mpButtons)
        o.put("miniPlayerBgStyle", s.miniPlayerBgStyle.name)
        o.put("lyricsPosition", s.lyricsPosition.name)
        o.put("defaultTab", s.defaultTab.name)
        o.put("gridSize", s.gridSize.name)
        o.put("navBarStyle", s.navBarStyle.name)
        o.put("slimNavBar", s.slimNavBar)
        o.put("showHomeGreeting", s.showHomeGreeting)
        o.put("showHomeSearchBar", s.showHomeSearchBar)
        o.put("festivalTouches", s.festivalTouches)

        // Appearance
        o.put("enableHighRefreshRate", s.enableHighRefreshRate)
        o.put("enableLandscapeScaling", s.enableLandscapeScaling)
        o.put("playerBgStyle", s.playerBgStyle.name)
        o.put("hidePlayerThumbnail", s.hidePlayerThumbnail)
        o.put("cropAlbumArt", s.cropAlbumArt)
        o.put("playerButtonsStyle", s.playerButtonsStyle.name)
        o.put("swipeThumbnail", s.swipeThumbnail)
        o.put("swipeSensitivity", s.swipeSensitivity.toDouble())
        o.put("swipeToSong", s.swipeToSong)
        o.put("swipeToRemoveSong", s.swipeToRemoveSong)
        o.put("listenTogetherInTopBar", s.listenTogetherInTopBar)
        o.put("densityScale", s.densityScale.name)
        o.put("showLikedPlaylist", s.showLikedPlaylist)
        o.put("showDownloadedPlaylist", s.showDownloadedPlaylist)
        o.put("showTopPlaylist", s.showTopPlaylist)
        o.put("showCachedPlaylist", s.showCachedPlaylist)
        o.put("showUploadedPlaylist", s.showUploadedPlaylist)

        // Player & Queue
        o.put("saveDataOnMobile", s.saveDataOnMobile)
        o.put("videoOnMobile", s.videoOnMobile)
        o.put("crossfadeGapless", s.crossfadeGapless)
        o.put("historyDuration", s.historyDuration.toDouble())
        o.put("skipSilenceInstant", s.skipSilenceInstant)
        o.put("loudnessLevel", s.loudnessLevel.name)
        o.put("spatialSound", s.spatialSound.name)
        o.put("audioOffload", s.audioOffload)
        o.put("ignoreAudioFocus", s.ignoreAudioFocus)
        o.put("varispeed", s.varispeed)
        o.put("audioTrackPlaybackParams", s.audioTrackPlaybackParams)
        o.put("seekAmountSeconds", s.seekAmountSeconds)
        o.put("seekExtraSeconds", s.seekExtraSeconds)
        o.put("persistentQueue", s.persistentQueue)
        o.put("autoLoadMore", s.autoLoadMore)
        o.put("autoRadioQueue", s.autoRadioQueue)
        o.put("disableLoadMoreWhenRepeatAll", s.disableLoadMoreWhenRepeatAll)
        o.put("autoDownloadOnLike", s.autoDownloadOnLike)
        o.put("downloadOnWifiOnly", s.downloadOnWifiOnly)
        o.put("similarContent", s.similarContent)
        o.put("persistentShuffle", s.persistentShuffle)
        o.put("rememberShuffleRepeat", s.rememberShuffleRepeat)
        o.put("shufflePlaylistFirst", s.shufflePlaylistFirst)
        o.put("preventDuplicateTracks", s.preventDuplicateTracks)
        o.put("autoSkipNextOnError", s.autoSkipNextOnError)
        o.put("stopMusicOnTaskClear", s.stopMusicOnTaskClear)
        o.put("pauseOnMute", s.pauseOnMute)
        o.put("keepScreenOn", s.keepScreenOn)

        // Content
        o.put("contentLanguage", s.contentLanguage)
        o.put("contentCountry", s.contentCountry)
        o.put("appLanguage", s.appLanguage)
        o.put("hideExplicit", s.hideExplicit)
        o.put("hideVideoSongs", s.hideVideoSongs)
        o.put("hideYoutubeShorts", s.hideYoutubeShorts)
        o.put("hiddenSongIds", JSONArray(s.hiddenSongIds.toList()))
        o.put("blockedArtists", JSONArray(s.blockedArtists.toList()))
        o.put("addToPlaylistAtTop", s.addToPlaylistAtTop)
        o.put("showArtistDescription", s.showArtistDescription)
        o.put("showArtistSubscriberCount", s.showArtistSubscriberCount)
        o.put("showMonthlyListeners", s.showMonthlyListeners)
        o.put("showMostStatsPlaylists", s.showMostStatsPlaylists)
        o.put("showWrappedCard", s.showWrappedCard)
        o.put("randomizeHomeOrder", s.randomizeHomeOrder)
        o.put("topSize", s.topSize)
        o.put("quickPicksMode", s.quickPicksMode.name)
        o.put("offlineHomeCached", s.offlineHomeCached)
        o.put("offlineHomeDownloaded", s.offlineHomeDownloaded)
        o.put("offlineHomeDevice", s.offlineHomeDevice)

        // Lyrics & AI Translation & Romanization
        o.put("enableLrcLib", s.enableLrcLib)
        o.put("enableKugou", s.enableKugou)
        o.put("enableBetterLyrics", s.enableBetterLyrics)
        o.put("enablePaxsenix", s.enablePaxsenix)
        o.put("enableLyricsPlus", s.enableLyricsPlus)
        o.put("lyricsProviderOrder", JSONArray(s.lyricsProviderOrder))
        o.put("aiProvider", s.aiProvider)
        o.put("aiBaseUrl", s.aiBaseUrl)
        o.put("aiApiKey", s.aiApiKey)
        o.put("aiModel", s.aiModel)
        o.put("deeplApiKey", s.deeplApiKey)
        o.put("deeplFormality", s.deeplFormality)
        o.put("translateMode", s.translateMode)
        o.put("aiSystemPrompt", s.aiSystemPrompt)
        o.put("translateLanguage", s.translateLanguage)
        o.put("lyricsRomanizeAsMain", s.lyricsRomanizeAsMain)
        o.put("lyricsRomanizeCyrillicByLine", s.lyricsRomanizeCyrillicByLine)
        val romObj = JSONObject()
        s.romanizeLanguages.forEach { (k, v) -> romObj.put(k, v) }
        o.put("romanizeLanguages", romObj)
        o.put("lyricsTextSize", s.lyricsTextSize.toDouble())
        o.put("lyricsLineSpacing", s.lyricsLineSpacing.toDouble())
        o.put("lyricsAnimStyle", s.lyricsAnimStyle.name)
        o.put("lyricsGlowEffect", s.lyricsGlowEffect)
        o.put("respectAgentPositioning", s.respectAgentPositioning)
        o.put("lyricsClick", s.lyricsClick)
        o.put("hideStatusBarOnFullscreen", s.hideStatusBarOnFullscreen)

        // Android Auto
        val aaArr = JSONArray()
        s.androidAutoSections.forEach { (k, v) ->
            aaArr.put(JSONObject().put("k", k).put("v", v))
        }
        o.put("androidAutoSections", aaArr)
        o.put("androidAutoTargetPlaylist", s.androidAutoTargetPlaylist)
        o.put("androidAutoYoutubePlaylists", s.androidAutoYoutubePlaylists)

        // Storage
        o.put("localMusicFolders", JSONArray(s.localMusicFolders.toList()))
        o.put("localMusicMinDurationSec", s.localMusicMinDurationSec)
        o.put("localMusicMinSizeKb", s.localMusicMinSizeKb)
        o.put("enableSongCache", s.enableSongCache)
        o.put("maxSongCacheSizeMb", s.maxSongCacheSizeMb)
        o.put("maxImageCacheSizeMb", s.maxImageCacheSizeMb)

        // Connection
        o.put("proxyEnabled", s.proxyEnabled)
        o.put("proxyType", s.proxyType)
        o.put("proxyUrl", s.proxyUrl)
        o.put("proxyUsername", s.proxyUsername)
        o.put("proxyPassword", s.proxyPassword)
        o.put("secureDns", s.secureDns.name)

        // Privacy & Updater
        o.put("pauseListenHistory", s.pauseListenHistory)
        o.put("pauseSearchHistory", s.pauseSearchHistory)
        o.put("disableScreenshot", s.disableScreenshot)
        o.put("autoCheckUpdates", s.autoCheckUpdates)
        o.put("updateNotificationsEnabled", s.updateNotificationsEnabled)

        // Integrations extras
        o.put("discordAdvancedMode", s.discordAdvancedMode)
        o.put("discordActivityType", s.discordActivityType)
        o.put("discordActivityName", s.discordActivityName)
        o.put("discordStateTemplate", s.discordStateTemplate)
        o.put("discordDetailsTemplate", s.discordDetailsTemplate)
        o.put("discordButton1Enabled", s.discordButton1Enabled)
        o.put("discordButton1Label", s.discordButton1Label)
        o.put("discordButton1Url", s.discordButton1Url)
        o.put("discordButton2Enabled", s.discordButton2Enabled)
        o.put("discordButton2Label", s.discordButton2Label)
        o.put("discordButton2Url", s.discordButton2Url)
        o.put("discordUserStatus", s.discordUserStatus)
        o.put("lastfmUseNowPlaying", s.lastfmUseNowPlaying)
        o.put("lastfmUseSendLikes", s.lastfmUseSendLikes)
        o.put("lastfmCustomApiKey", s.lastfmCustomApiKey)
        o.put("lastfmCustomApiSecret", s.lastfmCustomApiSecret)
        o.put("scrobbleMinDurationSec", s.scrobbleMinDurationSec)
        o.put("scrobbleDelayPercent", s.scrobbleDelayPercent.toDouble())
        o.put("scrobbleDelaySeconds", s.scrobbleDelaySeconds)
        return o.toString()
    }

    fun decodeSnapshotFromJson(raw: String): StudioSettingsSnapshot {
        val d = StudioSettingsSnapshot()
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return d

        val mpButtons = LinkedHashMap(d.miniPlayerButtons)
        o.optJSONObject("miniPlayerButtons")?.let { obj ->
            StudioMiniPlayerDesign.entries.forEach { design ->
                val arr = obj.optJSONArray(design.name) ?: return@forEach
                val parsed = mutableListOf<StudioMiniPlayerAction>()
                for (i in 0 until arr.length()) {
                    StudioMiniPlayerAction.fromId(arr.optString(i))?.let { if (it !in parsed) parsed.add(it) }
                }
                if (parsed.size == 3) mpButtons[design] = parsed
            }
        }

        val romMap = LinkedHashMap(d.romanizeLanguages)
        o.optJSONObject("romanizeLanguages")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                romMap[k] = obj.optBoolean(k, romMap[k] ?: true)
            }
        }

        val aaList = o.optJSONArray("androidAutoSections")?.let { arr ->
            val out = mutableListOf<Pair<String, Boolean>>()
            val seen = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val k = item.optString("k")
                if (k.isNotEmpty() && seen.add(k)) out.add(k to item.optBoolean("v", true))
            }
            d.androidAutoSections.forEach { (k, v) -> if (seen.add(k)) out.add(k to v) }
            out.ifEmpty { d.androidAutoSections }
        } ?: d.androidAutoSections

        val providerOrder = o.optJSONArray("lyricsProviderOrder")?.let { arr ->
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val p = arr.optString(i).trim()
                if (p.isNotEmpty() && p !in out) out.add(p)
            }
            d.lyricsProviderOrder.forEach { if (it !in out) out.add(it) }
            out
        } ?: d.lyricsProviderOrder

        return StudioSettingsSnapshot(
            // Theme / Look & Feel
            darkMode = parseEnum(o.optString("darkMode", d.darkMode.name), d.darkMode),
            dynamicTheme = o.optBoolean("dynamicTheme", d.dynamicTheme),
            pureBlack = o.optBoolean("pureBlack", d.pureBlack),
            pureBlackMiniPlayer = o.optBoolean("pureBlackMiniPlayer", d.pureBlackMiniPlayer),
            selectedThemeColorArgb = o.optInt("selectedThemeColorArgb", d.selectedThemeColorArgb),
            playerDesign = parseEnum(o.optString("playerDesign", d.playerDesign.name), d.playerDesign),
            useStudioPlayerDesign = o.optBoolean("useStudioPlayerDesign", d.useStudioPlayerDesign),
            sliderStyle = parseEnum(o.optString("sliderStyle", d.sliderStyle.name), d.sliderStyle),
            miniPlayerDesign = parseEnum(o.optString("miniPlayerDesign", d.miniPlayerDesign.name), d.miniPlayerDesign),
            useStudioMiniPlayer = o.optBoolean("useStudioMiniPlayer", d.useStudioMiniPlayer),
            miniPlayerButtons = mpButtons,
            miniPlayerBgStyle = parseEnum(o.optString("miniPlayerBgStyle", d.miniPlayerBgStyle.name), d.miniPlayerBgStyle),
            lyricsPosition = parseEnum(o.optString("lyricsPosition", d.lyricsPosition.name), d.lyricsPosition),
            defaultTab = parseEnum(o.optString("defaultTab", d.defaultTab.name), d.defaultTab),
            gridSize = parseEnum(o.optString("gridSize", d.gridSize.name), d.gridSize),
            navBarStyle = parseEnum(o.optString("navBarStyle", d.navBarStyle.name), d.navBarStyle),
            slimNavBar = o.optBoolean("slimNavBar", d.slimNavBar),
            showHomeGreeting = o.optBoolean("showHomeGreeting", d.showHomeGreeting),
            showHomeSearchBar = o.optBoolean("showHomeSearchBar", d.showHomeSearchBar),
            festivalTouches = o.optBoolean("festivalTouches", d.festivalTouches),

            // Appearance
            enableHighRefreshRate = o.optBoolean("enableHighRefreshRate", d.enableHighRefreshRate),
            enableLandscapeScaling = o.optBoolean("enableLandscapeScaling", d.enableLandscapeScaling),
            playerBgStyle = parseEnum(o.optString("playerBgStyle", d.playerBgStyle.name), d.playerBgStyle),
            hidePlayerThumbnail = o.optBoolean("hidePlayerThumbnail", d.hidePlayerThumbnail),
            cropAlbumArt = o.optBoolean("cropAlbumArt", d.cropAlbumArt),
            playerButtonsStyle = parseEnum(o.optString("playerButtonsStyle", d.playerButtonsStyle.name), d.playerButtonsStyle),
            swipeThumbnail = o.optBoolean("swipeThumbnail", d.swipeThumbnail),
            swipeSensitivity = o.optDouble("swipeSensitivity", d.swipeSensitivity.toDouble()).toFloat().coerceIn(0.1f, 1.0f),
            swipeToSong = o.optBoolean("swipeToSong", d.swipeToSong),
            swipeToRemoveSong = o.optBoolean("swipeToRemoveSong", d.swipeToRemoveSong),
            listenTogetherInTopBar = o.optBoolean("listenTogetherInTopBar", d.listenTogetherInTopBar),
            densityScale = parseEnum(o.optString("densityScale", d.densityScale.name), d.densityScale),
            showLikedPlaylist = o.optBoolean("showLikedPlaylist", d.showLikedPlaylist),
            showDownloadedPlaylist = o.optBoolean("showDownloadedPlaylist", d.showDownloadedPlaylist),
            showTopPlaylist = o.optBoolean("showTopPlaylist", d.showTopPlaylist),
            showCachedPlaylist = o.optBoolean("showCachedPlaylist", d.showCachedPlaylist),
            showUploadedPlaylist = o.optBoolean("showUploadedPlaylist", d.showUploadedPlaylist),

            // Player & Queue
            saveDataOnMobile = o.optBoolean("saveDataOnMobile", d.saveDataOnMobile),
            videoOnMobile = o.optBoolean("videoOnMobile", d.videoOnMobile),
            crossfadeGapless = o.optBoolean("crossfadeGapless", d.crossfadeGapless),
            historyDuration = o.optDouble("historyDuration", d.historyDuration.toDouble()).toFloat().coerceAtLeast(0f),
            skipSilenceInstant = o.optBoolean("skipSilenceInstant", d.skipSilenceInstant),
            loudnessLevel = parseEnum(o.optString("loudnessLevel", d.loudnessLevel.name), d.loudnessLevel),
            spatialSound = parseEnum(o.optString("spatialSound", d.spatialSound.name), d.spatialSound),
            audioOffload = o.optBoolean("audioOffload", d.audioOffload),
            ignoreAudioFocus = o.optBoolean("ignoreAudioFocus", d.ignoreAudioFocus),
            varispeed = o.optBoolean("varispeed", d.varispeed),
            audioTrackPlaybackParams = o.optBoolean("audioTrackPlaybackParams", d.audioTrackPlaybackParams),
            seekAmountSeconds = o.optInt("seekAmountSeconds", d.seekAmountSeconds).coerceIn(1, 60),
            seekExtraSeconds = o.optBoolean("seekExtraSeconds", d.seekExtraSeconds),
            persistentQueue = o.optBoolean("persistentQueue", d.persistentQueue),
            autoLoadMore = o.optBoolean("autoLoadMore", d.autoLoadMore),
            autoRadioQueue = o.optBoolean("autoRadioQueue", d.autoRadioQueue),
            disableLoadMoreWhenRepeatAll = o.optBoolean("disableLoadMoreWhenRepeatAll", d.disableLoadMoreWhenRepeatAll),
            autoDownloadOnLike = o.optBoolean("autoDownloadOnLike", d.autoDownloadOnLike),
            downloadOnWifiOnly = o.optBoolean("downloadOnWifiOnly", d.downloadOnWifiOnly),
            similarContent = o.optBoolean("similarContent", d.similarContent),
            persistentShuffle = o.optBoolean("persistentShuffle", d.persistentShuffle),
            rememberShuffleRepeat = o.optBoolean("rememberShuffleRepeat", d.rememberShuffleRepeat),
            shufflePlaylistFirst = o.optBoolean("shufflePlaylistFirst", d.shufflePlaylistFirst),
            preventDuplicateTracks = o.optBoolean("preventDuplicateTracks", d.preventDuplicateTracks),
            autoSkipNextOnError = o.optBoolean("autoSkipNextOnError", d.autoSkipNextOnError),
            stopMusicOnTaskClear = o.optBoolean("stopMusicOnTaskClear", d.stopMusicOnTaskClear),
            pauseOnMute = o.optBoolean("pauseOnMute", d.pauseOnMute),
            keepScreenOn = o.optBoolean("keepScreenOn", d.keepScreenOn),

            // Content
            contentLanguage = o.optString("contentLanguage", d.contentLanguage),
            contentCountry = o.optString("contentCountry", d.contentCountry),
            appLanguage = o.optString("appLanguage", d.appLanguage),
            hideExplicit = o.optBoolean("hideExplicit", d.hideExplicit),
            hideVideoSongs = o.optBoolean("hideVideoSongs", d.hideVideoSongs),
            hideYoutubeShorts = o.optBoolean("hideYoutubeShorts", d.hideYoutubeShorts),
            hiddenSongIds = readStringSet(o, "hiddenSongIds"),
            blockedArtists = readStringSet(o, "blockedArtists"),
            addToPlaylistAtTop = o.optBoolean("addToPlaylistAtTop", d.addToPlaylistAtTop),
            showArtistDescription = o.optBoolean("showArtistDescription", d.showArtistDescription),
            showArtistSubscriberCount = o.optBoolean("showArtistSubscriberCount", d.showArtistSubscriberCount),
            showMonthlyListeners = o.optBoolean("showMonthlyListeners", d.showMonthlyListeners),
            showMostStatsPlaylists = o.optBoolean("showMostStatsPlaylists", d.showMostStatsPlaylists),
            showWrappedCard = o.optBoolean("showWrappedCard", d.showWrappedCard),
            randomizeHomeOrder = o.optBoolean("randomizeHomeOrder", d.randomizeHomeOrder),
            topSize = o.optInt("topSize", d.topSize).coerceIn(10, 500),
            quickPicksMode = parseEnum(o.optString("quickPicksMode", d.quickPicksMode.name), d.quickPicksMode),
            offlineHomeCached = o.optBoolean("offlineHomeCached", d.offlineHomeCached),
            offlineHomeDownloaded = o.optBoolean("offlineHomeDownloaded", d.offlineHomeDownloaded),
            offlineHomeDevice = o.optBoolean("offlineHomeDevice", d.offlineHomeDevice),

            // Lyrics & AI Translation & Romanization
            enableLrcLib = o.optBoolean("enableLrcLib", d.enableLrcLib),
            enableKugou = o.optBoolean("enableKugou", d.enableKugou),
            enableBetterLyrics = o.optBoolean("enableBetterLyrics", d.enableBetterLyrics),
            enablePaxsenix = o.optBoolean("enablePaxsenix", d.enablePaxsenix),
            enableLyricsPlus = o.optBoolean("enableLyricsPlus", d.enableLyricsPlus),
            lyricsProviderOrder = providerOrder,
            aiProvider = o.optString("aiProvider", d.aiProvider),
            aiBaseUrl = o.optString("aiBaseUrl", d.aiBaseUrl),
            aiApiKey = o.optString("aiApiKey", d.aiApiKey),
            aiModel = o.optString("aiModel", d.aiModel),
            deeplApiKey = o.optString("deeplApiKey", d.deeplApiKey),
            deeplFormality = o.optString("deeplFormality", d.deeplFormality),
            translateMode = o.optString("translateMode", d.translateMode),
            aiSystemPrompt = o.optString("aiSystemPrompt", d.aiSystemPrompt),
            translateLanguage = o.optString("translateLanguage", d.translateLanguage),
            lyricsRomanizeAsMain = o.optBoolean("lyricsRomanizeAsMain", d.lyricsRomanizeAsMain),
            lyricsRomanizeCyrillicByLine = o.optBoolean("lyricsRomanizeCyrillicByLine", d.lyricsRomanizeCyrillicByLine),
            romanizeLanguages = romMap,
            lyricsTextSize = o.optDouble("lyricsTextSize", d.lyricsTextSize.toDouble()).toFloat().coerceIn(14f, 64f),
            lyricsLineSpacing = o.optDouble("lyricsLineSpacing", d.lyricsLineSpacing.toDouble()).toFloat().coerceIn(0.8f, 2.5f),
            lyricsAnimStyle = parseEnum(o.optString("lyricsAnimStyle", d.lyricsAnimStyle.name), d.lyricsAnimStyle),
            lyricsGlowEffect = o.optBoolean("lyricsGlowEffect", d.lyricsGlowEffect),
            respectAgentPositioning = o.optBoolean("respectAgentPositioning", d.respectAgentPositioning),
            lyricsClick = o.optBoolean("lyricsClick", d.lyricsClick),
            hideStatusBarOnFullscreen = o.optBoolean("hideStatusBarOnFullscreen", d.hideStatusBarOnFullscreen),

            // Android Auto
            androidAutoSections = aaList,
            androidAutoTargetPlaylist = o.optString("androidAutoTargetPlaylist", d.androidAutoTargetPlaylist),
            androidAutoYoutubePlaylists = o.optBoolean("androidAutoYoutubePlaylists", d.androidAutoYoutubePlaylists),

            // Storage
            localMusicFolders = readStringSet(o, "localMusicFolders"),
            localMusicMinDurationSec = o.optInt("localMusicMinDurationSec", d.localMusicMinDurationSec).coerceAtLeast(0),
            localMusicMinSizeKb = o.optInt("localMusicMinSizeKb", d.localMusicMinSizeKb).coerceAtLeast(0),
            enableSongCache = o.optBoolean("enableSongCache", d.enableSongCache),
            maxSongCacheSizeMb = o.optInt("maxSongCacheSizeMb", d.maxSongCacheSizeMb).coerceAtLeast(64),
            maxImageCacheSizeMb = o.optInt("maxImageCacheSizeMb", d.maxImageCacheSizeMb).coerceAtLeast(32),

            // Connection
            proxyEnabled = o.optBoolean("proxyEnabled", d.proxyEnabled),
            proxyType = o.optString("proxyType", d.proxyType),
            proxyUrl = o.optString("proxyUrl", d.proxyUrl),
            proxyUsername = o.optString("proxyUsername", d.proxyUsername),
            proxyPassword = o.optString("proxyPassword", d.proxyPassword),
            secureDns = parseEnum(o.optString("secureDns", d.secureDns.name), d.secureDns),

            // Privacy & Updater
            pauseListenHistory = o.optBoolean("pauseListenHistory", d.pauseListenHistory),
            pauseSearchHistory = o.optBoolean("pauseSearchHistory", d.pauseSearchHistory),
            disableScreenshot = o.optBoolean("disableScreenshot", d.disableScreenshot),
            autoCheckUpdates = o.optBoolean("autoCheckUpdates", d.autoCheckUpdates),
            updateNotificationsEnabled = o.optBoolean("updateNotificationsEnabled", d.updateNotificationsEnabled),

            // Integrations extras
            discordAdvancedMode = o.optBoolean("discordAdvancedMode", d.discordAdvancedMode),
            discordActivityType = o.optString("discordActivityType", d.discordActivityType),
            discordActivityName = o.optString("discordActivityName", d.discordActivityName),
            discordStateTemplate = o.optString("discordStateTemplate", d.discordStateTemplate),
            discordDetailsTemplate = o.optString("discordDetailsTemplate", d.discordDetailsTemplate),
            discordButton1Enabled = o.optBoolean("discordButton1Enabled", d.discordButton1Enabled),
            discordButton1Label = o.optString("discordButton1Label", d.discordButton1Label),
            discordButton1Url = o.optString("discordButton1Url", d.discordButton1Url),
            discordButton2Enabled = o.optBoolean("discordButton2Enabled", d.discordButton2Enabled),
            discordButton2Label = o.optString("discordButton2Label", d.discordButton2Label),
            discordButton2Url = o.optString("discordButton2Url", d.discordButton2Url),
            discordUserStatus = o.optString("discordUserStatus", d.discordUserStatus),
            lastfmUseNowPlaying = o.optBoolean("lastfmUseNowPlaying", d.lastfmUseNowPlaying),
            lastfmUseSendLikes = o.optBoolean("lastfmUseSendLikes", d.lastfmUseSendLikes),
            lastfmCustomApiKey = o.optString("lastfmCustomApiKey", d.lastfmCustomApiKey),
            lastfmCustomApiSecret = o.optString("lastfmCustomApiSecret", d.lastfmCustomApiSecret),
            scrobbleMinDurationSec = o.optInt("scrobbleMinDurationSec", d.scrobbleMinDurationSec).coerceIn(0, 600),
            scrobbleDelayPercent = o.optDouble("scrobbleDelayPercent", d.scrobbleDelayPercent.toDouble()).toFloat().coerceIn(0.1f, 1.0f),
            scrobbleDelaySeconds = o.optInt("scrobbleDelaySeconds", d.scrobbleDelaySeconds).coerceIn(10, 600)
        )
    }

    private fun readStringSet(o: JSONObject, key: String): Set<String> {
        val arr = o.optJSONArray(key) ?: return emptySet()
        val out = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val v = arr.optString(i).trim()
            if (v.isNotEmpty()) out.add(v)
        }
        return out
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
