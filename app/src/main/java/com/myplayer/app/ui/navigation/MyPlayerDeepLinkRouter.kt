package com.myplayer.app.ui.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import com.myplayer.app.playback.AudioOutputRouterManager
import com.myplayer.app.playback.MultiOutputScenario
import com.myplayer.app.stems.model.StemMixPreset
import com.myplayer.app.ui.myplayer.MyPlayerAccentOption
import com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge
import com.myplayer.app.ui.myplayer.MyPlayerEqPreset
import com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager
import com.myplayer.app.ui.myplayer.MyPlayerUiStateHolder
import com.myplayer.app.ui.myplayer.PlayerStyleMode
import com.myplayer.app.ui.theme.AppUiTheme
import com.myplayer.app.ui.theme.CrimsonColorSlot
import com.myplayer.app.ui.theme.CrimsonCustomPalette
import com.myplayer.app.ui.theme.CrimsonPalettePresets
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.parseHexColorOrNull

/**
 * Centralized Deep Link Router for MyPlayer (`myplayer://...`).
 *
 * Works seamlessly from:
 * - Android System Push Notifications (`action_url` intent extra)
 * - In-App Remote Notification Popup Dialogs & Notifications Center
 * - External links (website banners, WhatsApp, QR codes) via AndroidManifest `myplayer://` intent filter
 */
object MyPlayerDeepLinkRouter {

    /** Pending raw `myplayer://...` URI observed by [MainScreen]. */
    var pendingDeepLink by mutableStateOf<String?>(null)
        private set

    /** Pending sub-screen inside [MyPlayerAudioFxScreen] ("stage3d", "mixer", "eq10"). */
    var pendingAudioLabSubScreen by mutableStateOf<String?>(null)
        private set

    /** Pending [StemMixPreset] applied automatically when [StemStudioScreen] opens via deep link. */
    var pendingStemPreset by mutableStateOf<StemMixPreset?>(null)
        private set

    /** Pending Listen Together / SyncPlay room code from `myplayer://syncplay/join?code=XXXX`. */
    var pendingSyncPlayRoomCode by mutableStateOf<String?>(null)
        private set

    /** Pending auto-host trigger from `myplayer://syncplay/host`. */
    var pendingSyncPlayAutoHost by mutableStateOf(false)
        private set

    fun dispatch(rawUrl: String?) {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank()) return
        if (trimmed.startsWith("myplayer://", ignoreCase = true)) {
            pendingDeepLink = trimmed
        }
    }

    fun consume(): String? {
        val current = pendingDeepLink
        pendingDeepLink = null
        return current
    }

    fun consumeAudioLabSubScreen(): String? {
        val current = pendingAudioLabSubScreen
        pendingAudioLabSubScreen = null
        return current
    }

    fun consumeStemPreset(): StemMixPreset? {
        val current = pendingStemPreset
        pendingStemPreset = null
        return current
    }

    fun consumeSyncPlayRoomCode(): String? {
        val current = pendingSyncPlayRoomCode
        pendingSyncPlayRoomCode = null
        return current
    }

    fun consumeSyncPlayAutoHost(): Boolean {
        val current = pendingSyncPlayAutoHost
        pendingSyncPlayAutoHost = false
        return current
    }

    fun isInternalDeepLink(url: String?): Boolean {
        return url?.trim()?.startsWith("myplayer://", ignoreCase = true) == true
    }

    /**
     * Executes any `myplayer://` deep link inside [MainScreen] and returns `true` if handled.
     */
    fun execute(
        rawUrl: String,
        context: Context,
        navController: NavHostController,
        myplayerState: MyPlayerUiStateHolder,
        navigateToBottomTab: (String) -> Unit,
        onOpenStylePicker: () -> Unit,
        onReplayTour: () -> Unit = {},
        onOpenWhatsNew: () -> Unit = {},
        onOpenSeparateSound: () -> Unit = {}
    ): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
            return true
        }
        if (!trimmed.startsWith("myplayer://", ignoreCase = true)) return false

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        val seg1 = uri.pathSegments.getOrNull(0)?.lowercase().orEmpty()
        val seg2 = uri.pathSegments.getOrNull(1)?.lowercase().orEmpty()

        fun navTo(route: String) {
            navController.navigate(route) { launchSingleTop = true }
        }

        fun applyCrimsonPresetByKey(key: String) {
            val matched = when (key) {
                "classic", "default", "crimson" -> CrimsonCustomPalette.Default
                "neon", "neonpop", "pop" -> CrimsonPalettePresets.firstOrNull { it.name.contains("Neon", ignoreCase = true) }?.palette
                "bauhaus", "retro", "retrobauhaus" -> CrimsonPalettePresets.firstOrNull { it.name.contains("Bauhaus", ignoreCase = true) }?.palette
                "pastel", "pastelposter" -> CrimsonPalettePresets.firstOrNull { it.name.contains("Pastel", ignoreCase = true) }?.palette
                else -> null
            }
            if (matched != null) {
                ThemeState.setCrimsonPalette(matched)
            }
        }

        fun applyCrimsonQueryColors(targetUri: Uri): Boolean {
            var palette = ThemeState.crimsonPalette
            var changed = false
            CrimsonColorSlot.entries.forEach { slot ->
                val rawHex = targetUri.getQueryParameter(slot.key)
                    ?: targetUri.getQueryParameter(slot.name.lowercase())
                if (!rawHex.isNullOrBlank()) {
                    parseHexColorOrNull(rawHex)?.let { color ->
                        palette = slot.write(palette, color)
                        changed = true
                    }
                }
            }
            if (changed) {
                ThemeState.setCrimsonPalette(palette)
            }
            return changed
        }

        when (host) {
            // -- 1. Main Bottom Tabs & Core Screens --
            "home" -> navigateToBottomTab(Screen.Home.route)
            "search" -> navigateToBottomTab(Screen.Search.route)
            "library", "downloads", "liked", "playlists", "local" -> navigateToBottomTab(Screen.Library.route)
            "playlist" -> {
                val playlistId = seg1.toLongOrNull() ?: uri.getQueryParameter("id")?.toLongOrNull()
                if (playlistId != null && playlistId > 0L) {
                    navTo("playlist_detail/$playlistId")
                } else {
                    navigateToBottomTab(Screen.Library.route)
                }
            }
            "trending", "hotlist", "explore", "genres" -> navigateToBottomTab(Screen.Trending.route)
            "nowplaying", "player" -> navTo(Screen.NowPlaying.route)
            "settings" -> navigateToBottomTab(Screen.Settings.route)
            "notifications", "inbox" -> navTo(Screen.RemoteNotifications.route)
            "whatsnew", "changelog" -> {
                navigateToBottomTab(Screen.Home.route)
                onOpenWhatsNew()
            }

            // -- 2. Dual UI, Crimson UI & Crimson Color Studio --
            "crimson" -> {
                ThemeState.setUiTheme(AppUiTheme.CRIMSON_POSTER)
                when (seg1) {
                    "home" -> navigateToBottomTab(Screen.Home.route)
                    "reset" -> {
                        ThemeState.resetCrimsonPalette()
                        navTo(Screen.MyPlayerAppearance.route)
                    }
                    "preset" -> {
                        applyCrimsonPresetByKey(seg2.ifBlank { uri.getQueryParameter("name").orEmpty().lowercase() })
                        navTo(Screen.MyPlayerAppearance.route)
                    }
                    "custom", "palette" -> {
                        applyCrimsonQueryColors(uri)
                        navTo(Screen.MyPlayerAppearance.route)
                    }
                    "studio", "colors", "customize" -> {
                        applyCrimsonQueryColors(uri)
                        navTo(Screen.MyPlayerAppearance.route)
                    }
                    "tour" -> {
                        onReplayTour()
                        navigateToBottomTab(Screen.Home.route)
                    }
                    else -> {
                        if (seg1.isNotBlank()) applyCrimsonPresetByKey(seg1)
                        applyCrimsonQueryColors(uri)
                        if (uri.getQueryParameter("stay") == "home") {
                            navigateToBottomTab(Screen.Home.route)
                        } else {
                            navTo(Screen.MyPlayerAppearance.route)
                        }
                    }
                }
            }
            "ui" -> {
                when (seg1) {
                    "crimson", "brutalist", "poster" -> {
                        ThemeState.setUiTheme(AppUiTheme.CRIMSON_POSTER)
                        if (seg2.isNotBlank()) applyCrimsonPresetByKey(seg2)
                        applyCrimsonQueryColors(uri)
                        navigateToBottomTab(Screen.Home.route)
                    }
                    "original", "classic", "glass" -> {
                        ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
                        navigateToBottomTab(Screen.Home.route)
                    }
                    "toggle", "switch" -> {
                        ThemeState.toggleUiTheme()
                        navigateToBottomTab(Screen.Home.route)
                    }
                    "tour", "walkthrough" -> {
                        onReplayTour()
                        navigateToBottomTab(Screen.Home.route)
                    }
                    "picker", "studio", "customize" -> navTo(Screen.MyPlayerAppearance.route)
                    else -> navTo(Screen.MyPlayerAppearance.route)
                }
            }
            "appearance" -> navTo(Screen.MyPlayerAppearance.route)
            "playerstyles", "styles", "customizeplayer" -> {
                val chosenStyle = when (seg1) {
                    "radial", "myplayer" -> PlayerStyleMode.RADIAL_MYPLAYER
                    "default", "classic" -> PlayerStyleMode.DEFAULT
                    "turntable", "vinyl" -> PlayerStyleMode.TURNTABLE
                    "poster", "editorial" -> PlayerStyleMode.POSTER
                    "timeline", "timer" -> PlayerStyleMode.TIMELINE
                    "lyrics", "lyricsstage", "stage" -> PlayerStyleMode.LYRICS_STAGE
                    else -> null
                }
                if (chosenStyle != null) {
                    myplayerState.updatePlayerStyle(chosenStyle)
                    navTo(Screen.NowPlaying.route)
                } else {
                    onOpenStylePicker()
                }
            }
            "theme" -> {
                when (seg1) {
                    "crimson", "brutalist" -> {
                        ThemeState.setUiTheme(AppUiTheme.CRIMSON_POSTER)
                        if (seg2.isNotBlank()) applyCrimsonPresetByKey(seg2)
                        applyCrimsonQueryColors(uri)
                    }
                    "original", "classic" -> {
                        ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
                    }
                    "dark", "night" -> {
                        ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
                        ThemeState.setDark(true)
                    }
                    "light", "day" -> {
                        ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
                        ThemeState.setDark(false)
                    }
                    "amoled", "black" -> {
                        ThemeState.setUiTheme(AppUiTheme.ORIGINAL)
                        ThemeState.setDark(true)
                        myplayerState.amoledBlack = true
                        myplayerState.saveAppearanceToPrefs()
                    }
                }
                navTo(Screen.MyPlayerAppearance.route)
            }
            "accent" -> {
                val chosen = when (seg1) {
                    "red", "crimson" -> MyPlayerAccentOption.CRIMSON_RED
                    "neon", "green", "lime" -> MyPlayerAccentOption.NEON_GREEN
                    "purple", "violet" -> MyPlayerAccentOption.ELECTRIC_PURPLE
                    "cyan", "blue", "ocean" -> MyPlayerAccentOption.OCEAN_CYAN
                    "rose", "pink", "coral" -> MyPlayerAccentOption.SUNSET_CORAL
                    "gold", "yellow" -> MyPlayerAccentOption.ROYAL_GOLD
                    "silver", "white", "editorial" -> MyPlayerAccentOption.PURE_EDITORIAL
                    else -> null
                }
                if (chosen != null) {
                    myplayerState.accentOption = chosen
                    myplayerState.saveAppearanceToPrefs()
                }
                navTo(Screen.MyPlayerAppearance.route)
            }

            // -- 3. Audio FX Lab, 3D Stage, Mixer Rack, Equalizer & AI 4-Stem Studio --
            "audiolab", "audiofx", "fx", "reverb", "loudness" -> {
                if (host == "reverb" && seg1.isNotBlank()) {
                    myplayerState.reverbEnabled = seg1 != "off"
                    if (seg1 != "off" && seg1 != "on") {
                        myplayerState.reverbPreset = seg1.replaceFirstChar { it.uppercase() }
                    }
                    myplayerState.saveAudioLabToPrefs()
                }
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "stage", "stage3d" -> {
                pendingAudioLabSubScreen = "stage3d"
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "mixer", "mixerrack" -> {
                pendingAudioLabSubScreen = "mixer"
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "spatial" -> {
                if (seg1 == "off" || seg1 == "reset") {
                    MyPlayerAudioFxDspBridge.orbitMode = SpatialOrbitMode.OFF
                    MyPlayerAudioFxDspBridge.eightDEnabled = false
                    MyPlayerAudioFxDspBridge.pushFx()
                    MyPlayerAudioFxDspBridge.saveFineTune(context)
                }
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "dolby", "atmos" -> {
                MyPlayerAudioFxDspBridge.dolbySurroundEnabled = seg1 != "off"
                MyPlayerAudioFxDspBridge.pushFx()
                MyPlayerAudioFxDspBridge.saveFineTune(context)
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "crossfade" -> {
                if (seg1 == "on") {
                    myplayerState.autoCrossfade = true
                    myplayerState.saveAudioLabToPrefs()
                } else if (seg1 == "off") {
                    myplayerState.autoCrossfade = false
                    myplayerState.saveAudioLabToPrefs()
                }
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "8d" -> {
                MyPlayerAudioFxDspBridge.orbitMode = SpatialOrbitMode.MODE_8D
                MyPlayerAudioFxDspBridge.eightDEnabled = true
                MyPlayerAudioFxDspBridge.pushFx()
                MyPlayerAudioFxDspBridge.saveFineTune(context)
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "16d" -> {
                MyPlayerAudioFxDspBridge.orbitMode = SpatialOrbitMode.MODE_16D
                MyPlayerAudioFxDspBridge.eightDEnabled = true
                MyPlayerAudioFxDspBridge.pushFx()
                MyPlayerAudioFxDspBridge.saveFineTune(context)
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "bandsplit", "5band", "customsplit" -> {
                MyPlayerAudioFxDspBridge.orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT
                MyPlayerAudioFxDspBridge.eightDEnabled = true
                MyPlayerAudioFxDspBridge.pushFx()
                MyPlayerAudioFxDspBridge.saveFineTune(context)
                navTo(Screen.MyPlayerAudioLab.route)
            }
            "equalizer", "eq", "autoeq", "headphones" -> {
                val matchedEq = when (seg1) {
                    "studio", "master" -> MyPlayerEqPreset.STUDIO_MASTER
                    "flat", "reset" -> MyPlayerEqPreset.FLAT
                    "acoustic" -> MyPlayerEqPreset.ACOUSTIC
                    "vocal", "vocals" -> MyPlayerEqPreset.VOCAL_CLARITY
                    "classical" -> MyPlayerEqPreset.CLASSICAL
                    "jazz" -> MyPlayerEqPreset.JAZZ
                    "rock" -> MyPlayerEqPreset.ROCK
                    "pop" -> MyPlayerEqPreset.POP
                    "treble", "air" -> MyPlayerEqPreset.TREBLE_AIR
                    "bass", "deepbass" -> MyPlayerEqPreset.DEEP_BASS_CLEAN
                    "electronic", "edm" -> MyPlayerEqPreset.ELECTRONIC
                    "rnb" -> MyPlayerEqPreset.RNB
                    else -> null
                }
                if (matchedEq != null) {
                    myplayerState.eqEnabled = true
                    myplayerState.eqPreset = matchedEq
                    myplayerState.eqBands = matchedEq.gains.toList()
                    myplayerState.saveAudioLabToPrefs()
                    MyPlayerAudioFxDspBridge.setEq(true, myplayerState.eqBands, myplayerState.preampDb)
                }
                navTo(Screen.MyPlayerEqualizer.route)
            }
            "stems", "stemstudio" -> {
                pendingStemPreset = when (seg1) {
                    "karaoke", "instrumental" -> StemMixPreset.KARAOKE
                    "acapella", "vocals" -> StemMixPreset.ACAPELLA
                    "drumless", "nodrums" -> StemMixPreset.DRUMLESS
                    "bass", "bassboost" -> StemMixPreset.BASS_BOOST
                    "original", "reset" -> StemMixPreset.ORIGINAL
                    else -> null
                }
                navTo(Screen.StemStudio.route)
            }
            "karaoke" -> {
                pendingStemPreset = StemMixPreset.KARAOKE
                navTo(Screen.StemStudio.route)
            }
            "acapella" -> {
                pendingStemPreset = StemMixPreset.ACAPELLA
                navTo(Screen.StemStudio.route)
            }
            "audioplayback", "playback", "hires", "usbdac", "dac", "dsd", "haptics", "automix" -> {
                navTo(Screen.AudioPlayback.route)
            }

            // -- 4. Multi-Device, Social, Support & Dual-UI Tour --
            "dualbud", "splitbuds" -> navTo(Screen.DualBud.route)
            "separatesound", "separate-sound", "multioutput", "multi-output", "outputrouter", "output-router" -> {
                if (AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
                    val router = AudioOutputRouterManager.getInstance(context)
                    when (seg1) {
                        "bt", "bluetooth", "scenario1" ->
                            router.applyScenario(MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE)
                        "speaker", "phone", "scenario2" ->
                            router.applyScenario(MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS)
                        "dual", "split", "scenario3" ->
                            router.applyScenario(MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS)
                        "default", "off", "reset" ->
                            router.applyScenario(MultiOutputScenario.DEFAULT_SYSTEM)
                    }
                    onOpenSeparateSound()
                }
            }
            "syncplay", "jam", "party", "meld" -> {
                val queryCode = uri.getQueryParameter("code")?.trim()?.uppercase()?.take(8).orEmpty()
                when (seg1) {
                    "join" -> {
                        val code = seg2.uppercase().take(8).ifBlank { queryCode }
                        if (code.isNotBlank()) {
                            pendingSyncPlayRoomCode = code
                        }
                    }
                    "host", "create" -> {
                        pendingSyncPlayAutoHost = true
                    }
                    else -> {
                        if (queryCode.isNotBlank()) {
                            pendingSyncPlayRoomCode = queryCode
                        }
                    }
                }
                navTo(Screen.SyncPlay.route)
            }
            "donate", "coffee", "support" -> {
                MyPlayerRemoteNotificationManager.highlightDonateSection = true
                navigateToBottomTab(Screen.Settings.route)
            }
            "tour", "guide", "onboarding" -> {
                onReplayTour()
                navigateToBottomTab(Screen.Home.route)
            }
            else -> {
                // Unknown host falls back safely to Home
                navigateToBottomTab(Screen.Home.route)
            }
        }
        return true
    }
}
