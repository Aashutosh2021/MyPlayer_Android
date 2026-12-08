package com.myplayer.app.ui.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import com.myplayer.app.ui.myplayer.MyPlayerAccentOption
import com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge
import com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager
import com.myplayer.app.ui.myplayer.MyPlayerUiStateHolder
import com.myplayer.app.ui.theme.AppUiTheme
import com.myplayer.app.ui.theme.ThemeState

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
        onReplayTour: () -> Unit = {}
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
        val pathSeg = uri.pathSegments.firstOrNull()?.lowercase().orEmpty()

        fun navTo(route: String) {
            navController.navigate(route) { launchSingleTop = true }
        }

        when (host) {
            // â”€â”€ 1. Main Bottom Tabs & Core Screens â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
            "home" -> navigateToBottomTab(Screen.Home.route)
            "search" -> navigateToBottomTab(Screen.Search.route)
            "library", "downloads", "liked", "playlists", "local" -> navigateToBottomTab(Screen.Library.route)
            "trending", "hotlist", "explore", "genres" -> navigateToBottomTab(Screen.Trending.route)
            "nowplaying", "player" -> navTo(Screen.NowPlaying.route)
            "settings" -> navigateToBottomTab(Screen.Settings.route)
            "notifications", "inbox" -> navTo(Screen.RemoteNotifications.route)

            // â”€â”€ 2. UI Theme, Appearance & Player Styles â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
            "appearance" -> navTo(Screen.MyPlayerAppearance.route)
            "playerstyles", "styles", "customizeplayer" -> onOpenStylePicker()
            "theme" -> {
                when (pathSeg) {
                    "crimson", "brutalist" -> {
                        ThemeState.setUiTheme(AppUiTheme.CRIMSON_POSTER)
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
                val chosen = when (pathSeg) {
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

            // â”€â”€ 3. Audio FX Lab, Equalizer, AutoEQ & AI 4-Stem Studio â”€â”€â”€â”€â”€â”€â”€
            "audiolab", "audiofx", "fx", "reverb", "loudness", "spatial", "dolby", "crossfade" -> {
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
            "equalizer", "eq", "autoeq", "headphones" -> navTo(Screen.MyPlayerEqualizer.route)
            "stems", "stemstudio", "karaoke", "acapella" -> navTo(Screen.StemStudio.route)
            "audioplayback", "playback", "hires", "usbdac", "dac" -> navTo(Screen.AudioPlayback.route)

            // â”€â”€ 4. Multi-Device, Social, Support & Tour â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
            "dualbud", "splitbuds" -> navTo(Screen.DualBud.route)
            "syncplay", "jam", "party" -> navTo(Screen.SyncPlay.route)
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
