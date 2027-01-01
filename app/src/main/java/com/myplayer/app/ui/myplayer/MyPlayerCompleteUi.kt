package com.myplayer.app.ui.myplayer







import android.content.Context



import androidx.compose.animation.*



import androidx.compose.animation.core.*



import androidx.compose.foundation.*



import androidx.activity.compose.BackHandler



import androidx.compose.foundation.gestures.detectDragGestures



import androidx.compose.foundation.gestures.detectHorizontalDragGestures



import androidx.compose.foundation.gestures.detectTapGestures



import androidx.compose.foundation.interaction.MutableInteractionSource



import androidx.compose.foundation.layout.*



import androidx.compose.foundation.lazy.*



import androidx.compose.foundation.lazy.grid.GridCells



import androidx.compose.foundation.lazy.grid.LazyVerticalGrid



import androidx.compose.foundation.lazy.grid.items



import androidx.compose.foundation.pager.HorizontalPager



import androidx.compose.foundation.pager.rememberPagerState



import androidx.compose.foundation.shape.CircleShape



import androidx.compose.foundation.shape.RoundedCornerShape



import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight



import androidx.compose.material.icons.automirrored.filled.ArrowBack



import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.MenuBook



import androidx.compose.material.icons.filled.*



import androidx.compose.material3.*



import androidx.compose.runtime.*



import androidx.compose.ui.Alignment



import androidx.compose.ui.Modifier



import androidx.compose.ui.draw.alpha



import androidx.compose.ui.draw.clip



import androidx.compose.ui.draw.rotate



import androidx.compose.ui.draw.scale



import androidx.compose.ui.draw.shadow



import androidx.compose.ui.geometry.CornerRadius



import androidx.compose.ui.geometry.Offset



import androidx.compose.ui.geometry.Size



import androidx.compose.ui.graphics.*



import androidx.compose.ui.graphics.drawscope.DrawScope



import androidx.compose.ui.graphics.drawscope.Stroke



import androidx.compose.ui.graphics.drawscope.rotate



import androidx.compose.ui.graphics.vector.ImageVector



import androidx.compose.ui.input.pointer.pointerInput



import androidx.compose.ui.layout.ContentScale



import androidx.compose.ui.layout.boundsInWindow



import androidx.compose.ui.layout.onGloballyPositioned



import androidx.compose.ui.platform.LocalView



import com.myplayer.app.myplayerfx.audio.MyPlayerAudioTap



import kotlinx.coroutines.flow.first



import androidx.compose.ui.platform.LocalContext



import androidx.compose.ui.text.font.FontFamily



import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight



import androidx.compose.ui.text.style.TextAlign



import androidx.compose.ui.text.style.TextOverflow



import androidx.compose.ui.unit.Dp



import androidx.compose.ui.unit.dp



import androidx.compose.ui.unit.sp



import androidx.compose.ui.window.Dialog



import androidx.compose.ui.window.DialogProperties



import com.myplayer.app.data.local.entity.SongEntity



import com.myplayer.app.data.recommendation.model.RecommendationSong



import com.myplayer.app.data.spotify.SpotifyIntegrationManager
import com.myplayer.app.data.youtube.YouTubeIntegrationManager



import com.myplayer.app.playback.AudioOutputRouterManager

import com.myplayer.app.playback.AudioQualityInfo

import com.myplayer.app.myplayerfx.EightDSettings
import com.myplayer.app.myplayerfx.LoudnessSettings
import com.myplayer.app.myplayerfx.PlaybackSettings
import com.myplayer.app.myplayerfx.ReverbSettings
import com.myplayer.app.myplayerfx.SpatialSettings
import com.myplayer.app.myplayerfx.VolumeSettings
import com.myplayer.app.ui.myplayer.audiolab.AudioLabPage
import com.myplayer.app.ui.myplayer.audiolab.FxCardStack
import com.myplayer.app.ui.myplayer.audiolab.FxPresetsSection
import com.myplayer.app.ui.myplayer.audiolab.LabChip
import com.myplayer.app.ui.myplayer.audiolab.LabChips
import com.myplayer.app.ui.myplayer.audiolab.LabCollapsible
import com.myplayer.app.ui.myplayer.audiolab.LabPanel
import com.myplayer.app.ui.myplayer.audiolab.LabSlider
import com.myplayer.app.ui.myplayer.audiolab.LabStage
import com.myplayer.app.ui.myplayer.audiolab.LabTitle
import com.myplayer.app.ui.myplayer.audiolab.SpeedPicture
import com.myplayer.app.ui.myplayer.audiolab.VolumeCurvePicture
import com.myplayer.app.ui.myplayer.audiolab.activeEffects
import com.myplayer.app.ui.myplayer.mixer.BusScreen
import com.myplayer.app.ui.myplayer.mixer.LiveprogEditorScreen
import com.myplayer.app.ui.myplayer.mixer.MixerCard
import com.myplayer.app.ui.myplayer.mixer.MixerScreen
import com.myplayer.app.ui.myplayer.stage.StageCard
import com.myplayer.app.ui.myplayer.stage.StageScreen



import com.myplayer.app.ui.common.AlbumArtImage



import androidx.hilt.navigation.compose.hiltViewModel



import androidx.lifecycle.compose.collectAsStateWithLifecycle



import androidx.media3.common.Player



import com.myplayer.app.ui.screens.nowplaying.CustomLyricsDialog



import com.myplayer.app.ui.screens.nowplaying.NowPlayingVisual



import com.myplayer.app.ui.screens.nowplaying.LyricsTab



import com.myplayer.app.ui.screens.nowplaying.LyricsUiState



import com.myplayer.app.ui.screens.nowplaying.LyricsViewModel



import com.myplayer.app.ui.screens.nowplaying.SleepTimerDialog



import com.myplayer.app.ui.screens.settings.SpotifyLoginDialog
import com.myplayer.app.ui.screens.settings.YouTubeLoginDialog



import com.myplayer.app.ui.theme.*



import kotlinx.coroutines.delay



import kotlinx.coroutines.launch



import java.text.SimpleDateFormat



import java.util.*



import kotlin.math.*



import kotlin.random.Random








// ═════════════════════════════════════════════════════════════════════════════



// 1. MYPLAYER DARK THEME PALETTE & PLAYER STYLE ENUM (INCLUDES MYPLAYER RADIAL!)



// ═════════════════════════════════════════════════════════════════════════════







enum class MyPlayerAccentOption(val label: String, val color: Color) {
    PURE_EDITORIAL("Pure Silver", Color(0xFFE2E8F0)),
    CRIMSON_RED("Crimson Red", Color(0xFFE53935)),
    ELECTRIC_PURPLE("Electric Violet", Color(0xFF8B5CF6)),
    OCEAN_CYAN("Ocean Cyan", Color(0xFF38BDF8)),
    SUNSET_CORAL("Sunset Rose", Color(0xFFFF5E7E)),
    ROYAL_GOLD("Royal Gold", Color(0xFFF59E0B))
}

object MyPlayerAppearanceThemeBridge {
    var amoledBlack by mutableStateOf(false)
    var accentOption by mutableStateOf(MyPlayerAccentOption.PURE_EDITORIAL)

    fun resolveOrMigrateAccent(raw: String?): MyPlayerAccentOption =
        runCatching {
            MyPlayerAccentOption.valueOf(raw ?: MyPlayerAccentOption.PURE_EDITORIAL.name)
        }.getOrDefault(MyPlayerAccentOption.PURE_EDITORIAL)

    fun initFromPrefs(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE)
            amoledBlack = prefs.getBoolean("amoled_black", false)
            val saved = prefs.getString("accent_option", MyPlayerAccentOption.PURE_EDITORIAL.name)
            val resolved = resolveOrMigrateAccent(saved)
            accentOption = resolved
            if (saved != resolved.name) {
                prefs.edit().putString("accent_option", resolved.name).apply()
            }
        } catch (_: Exception) {}
    }
}

val MyPlayerBlack: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonDayBg
    ThemeState.isLiquidGlassTheme -> Color.Transparent
    ThemeState.isDarkMode -> if (MyPlayerAppearanceThemeBridge.amoledBlack || com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.pureBlack) Color(0xFF000000) else Color(0xFF111114)
    else -> Color(0xFFF7F8FA)
}

val MyPlayerSurface: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonDaySurface
    ThemeState.isLiquidGlassTheme -> Color(0x5C0E1712)
    ThemeState.isDarkMode -> if (MyPlayerAppearanceThemeBridge.amoledBlack || com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.pureBlack) Color(0xFF141414) else Color(0xFF1A1A20)
    else -> Color(0xFFFFFFFF)
}

val MyPlayerSurfaceHigh: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonDaySurfaceHigh
    ThemeState.isLiquidGlassTheme -> Color(0x7016241C)
    ThemeState.isDarkMode -> if (MyPlayerAppearanceThemeBridge.amoledBlack || com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.pureBlack) Color(0xFF1F1F1F) else Color(0xFF23222A)
    else -> Color(0xFFEFEFF2)
}

val MyPlayerCardBorder: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonDayInk
    ThemeState.isLiquidGlassTheme -> Color(0x4DFFFFFF)
    ThemeState.isDarkMode -> if (MyPlayerAppearanceThemeBridge.amoledBlack || com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.pureBlack) Color(0xFF1F1F1F) else Color(0xFF47444F)
    else -> Color(0xFFE2E2E8)
}

val MyPlayerTextPrimary: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonDayInk
    ThemeState.isLiquidGlassTheme -> Color.White
    ThemeState.isDarkMode -> Color(0xFFF5F5F7)
    else -> Color(0xFF17171C)
}

val MyPlayerTextSecondary: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonDayMuted
    ThemeState.isLiquidGlassTheme -> Color(0xCCFFFFFF)
    ThemeState.isDarkMode -> Color(0xFF9A9AA6)
    else -> Color(0xFF6B6B76)
}

val MyPlayerAccentGreen: Color get() = when {
    ThemeState.isCrimsonTheme -> CrimsonHeroRed
    ThemeState.isLiquidGlassTheme -> ThemeState.liquidGlassBackdrop.primaryAccent
    else -> {
        val customArgb = com.myplayer.app.data.preferences.StudioRuntimeBridge.resolveCustomColorArgb()
        when {
            customArgb != null -> Color(customArgb)
            !ThemeState.isDarkMode && MyPlayerAppearanceThemeBridge.accentOption == MyPlayerAccentOption.PURE_EDITORIAL -> Color(0xFF17171C)
            else -> MyPlayerAppearanceThemeBridge.accentOption.color
        }
    }
}
val MyPlayerAccentPurple = Color(0xFF8B5CF6)







/**



 * All 6 Selectable Player Styles in Settings -> Appearance -> Customize Player:



 * Includes the 5 MyPlayer styles from the video + your signature MYPLAYER RADIAL screen!



 */



enum class PlayerStyleMode(val title: String, val subtitle: String) {



    RADIAL_MYPLAYER("Radial (MyPlayer)", "Signature Neon Radial Dial + 3D Tilt Art + Synced Lyrics"),



    DEFAULT("Default", "Full-bleed gradient cover, format badge & bottom lyrics pill"),



    TURNTABLE("Turntable", "Spinning vinyl LP record with realistic tonearm & floating controls"),



    POSTER("Poster", "Editorial full-bleed poster with curved wave seek arc"),



    TIMELINE("Timeline", "Minimalist split-screen giant timer card"),



    LYRICS_STAGE("Lyrics stage", "Immersive synced lyrics stage with split timer")



}







//Rainbow 10-band colors matching video (02:49 - 03:33)



val EqRainbowColors = listOf(



    Color(0xFFE57399), // 31 Hz



    Color(0xFFF08CAE), // 62 Hz



    Color(0xFFBA8FF7), // 125 Hz



    Color(0xFF8B9DF8), // 250 Hz



    Color(0xFF64B5F6), // 500 Hz



    Color(0xFF4DD0E1), // 1.0k Hz



    Color(0xFF81C784), // 2.0k Hz



    Color(0xFFDCE775), // 4.0k Hz



    Color(0xFFFFD54F), // 8.0k Hz



    Color(0xFFFF8A65)  // 16k Hz



)







val Eq10Frequencies = listOf("31", "62", "125", "250", "500", "1.0k", "2.0k", "4.0k", "8.0k", "16k")







enum class MyPlayerEqPreset(val label: String, val gains: FloatArray) {
    STUDIO_MASTER("Studio Master", floatArrayOf(2.6f, 2.2f, 0.0f, -2.6f, -0.6f, 1.2f, 3.0f, 4.0f, 4.4f, 4.8f)),
    CUSTOM("Custom", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    FLAT("Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    ACOUSTIC("Acoustic", floatArrayOf(2.8f, 2.0f, 1.0f, 1.0f, 1.8f, 2.0f, 1.2f, 1.0f, 1.3f, 1.5f)),
    VOCAL_CLARITY("Vocal Clarity", floatArrayOf(-1.2f, -0.5f, 0.2f, 1.0f, 2.5f, 3.5f, 2.7f, 2.0f, 1.5f, 1.0f)),
    CLASSICAL("Classical", floatArrayOf(2.8f, 2.0f, 1.0f, 0.0f, 0.0f, 0.5f, 1.2f, 2.0f, 2.8f, 3.0f)),
    JAZZ("Jazz", floatArrayOf(2.2f, 1.5f, 0.5f, -0.5f, 0.2f, 1.0f, 1.8f, 2.0f, 2.5f, 2.5f)),
    ROCK("Rock", floatArrayOf(3.8f, 3.0f, 0.8f, -1.0f, -0.8f, 0.5f, 2.0f, 3.0f, 3.8f, 4.0f)),
    POP("Pop", floatArrayOf(-0.8f, 0.0f, 1.2f, 2.0f, 1.8f, 1.0f, 0.5f, 1.0f, 1.8f, 2.5f)),
    TREBLE_AIR("Treble Air", floatArrayOf(0.0f, 0.0f, -0.5f, -0.5f, 0.2f, 1.0f, 1.8f, 3.0f, 4.0f, 5.0f)),
    DEEP_BASS_CLEAN("Deep Bass Clean", floatArrayOf(4.8f, 3.5f, 1.8f, 0.0f, -0.5f, 0.0f, 0.0f, 0.0f, 0.5f, 0.5f)),
    ELECTRONIC("Electronic", floatArrayOf(4.2f, 3.0f, 1.2f, -0.5f, 0.5f, 2.0f, 2.5f, 2.5f, 3.3f, 4.0f)),
    RNB("R&B", floatArrayOf(4.8f, 3.5f, 1.5f, -0.5f, -0.8f, 0.5f, 1.8f, 2.5f, 3.0f, 3.0f))
}







@Stable



class MyPlayerUiStateHolder(context: Context) {



    private val prefs = context.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE)







    var onboardingDone by mutableStateOf(prefs.getBoolean("onboarding_done", false))



    var featureTourDone by mutableStateOf(prefs.getBoolean("feature_tour_done", false))



    var username by mutableStateOf(prefs.getString("username", "Aashutosh") ?: "Aashutosh")



    var profileId by mutableStateOf(prefs.getString("profile_id", "USR#6014956565") ?: "USR#6014956565")



    var joinedDate by mutableStateOf(



        prefs.getString(



            "joined_date",



            SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())



        ) ?: "Oct 28, 2026"



    )



    var pickedArtists by mutableStateOf(



        prefs.getStringSet("picked_artists", setOf("Arijit Singh", "Atif Aslam", "Pritam"))?.toSet()



            ?: setOf("Arijit Singh", "Atif Aslam", "Pritam")



    )







    // Player Appearance & Style (Defaulting to RADIAL_MYPLAYER or TURNTABLE - user selectable!)



    var playerStyle by mutableStateOf(



        runCatching {



            PlayerStyleMode.valueOf(prefs.getString("player_style", PlayerStyleMode.RADIAL_MYPLAYER.name)!!)



        }.getOrDefault(PlayerStyleMode.RADIAL_MYPLAYER)



    )



    var lyricsAnimStyle by mutableIntStateOf(prefs.getInt("lyrics_anim_style", 1))



    var lyricsShader by mutableStateOf(prefs.getBoolean("lyrics_shader", true))
    var highQualityBloom by mutableStateOf(prefs.getBoolean("hq_bloom", true))
    var audioFormatBadge by mutableStateOf(prefs.getBoolean("audio_format_badge", true))
    var showSampleRate by mutableStateOf(prefs.getBoolean("show_sample_rate", true))
    var enableYoutubeBg by mutableStateOf(prefs.getBoolean("yt_bg", false))
    var enableAnimatedCanvas by mutableStateOf(prefs.getBoolean("anim_canvas", true))
    var canvasWifiOnly by mutableStateOf(prefs.getBoolean("canvas_wifi_only", true))
    var glassBlur by mutableStateOf(prefs.getBoolean("glass_blur", true))
    var progressiveBlur by mutableStateOf(prefs.getBoolean("progressive_blur", true))
    var blurStrengthPx by mutableFloatStateOf(prefs.getFloat("blur_strength", 25f))
    var smoothAnimations by mutableStateOf(prefs.getBoolean("smooth_animations", true))
    var amoledBlack by mutableStateOf(prefs.getBoolean("amoled_black", false))
    var accentOption by mutableStateOf(
        MyPlayerAppearanceThemeBridge.resolveOrMigrateAccent(
            prefs.getString("accent_option", MyPlayerAccentOption.PURE_EDITORIAL.name)
        ).also { resolved ->
            if (prefs.getString("accent_option", null) != resolved.name) {
                prefs.edit().putString("accent_option", resolved.name).apply()
            }
        }
    )

    // Funny Mood & Vibe-Check Pop-Up Settings
    private var _vibePopupEnabled by mutableStateOf(prefs.getBoolean("vibe_popup_enabled", true))
    var vibePopupEnabled: Boolean
        get() = _vibePopupEnabled
        set(value) {
            _vibePopupEnabled = value
            prefs.edit().putBoolean("vibe_popup_enabled", value).apply()
            MyPlayerVibeCheckManager.enabled = value
        }

    private var _vibePopupIntervalMin by mutableIntStateOf(prefs.getInt("vibe_popup_interval_min", 15))
    var vibePopupIntervalMin: Int
        get() = _vibePopupIntervalMin
        set(value) {
            _vibePopupIntervalMin = value
            prefs.edit().putInt("vibe_popup_interval_min", value).apply()
            MyPlayerVibeCheckManager.thresholdMinutes = value
        }

    private var _remoteNotificationsEnabled by mutableStateOf(prefs.getBoolean("remote_notifs_enabled", true))

    var remoteNotificationsEnabled: Boolean
        get() = _remoteNotificationsEnabled
        set(value) {
            _remoteNotificationsEnabled = value
            prefs.edit().putBoolean("remote_notifs_enabled", value).apply()
            MyPlayerRemoteNotificationManager.enabled = value
        }







    // General & Playback Settings



    var disableUpdateNotice by mutableStateOf(prefs.getBoolean("disable_update_notice", false))



    var offlineMode by mutableStateOf(prefs.getBoolean("offline_mode", false))



    var localAutoMetadata by mutableStateOf(prefs.getBoolean("local_auto_metadata", true))



    var disableAutoPlayVideo by mutableStateOf(prefs.getBoolean("disable_yt_video", false))



    var dontSkipOnFailure by mutableStateOf(prefs.getBoolean("dont_skip_failure", false))



    var skipTimeoutSec by mutableFloatStateOf(prefs.getFloat("skip_timeout_sec", 6f))



    var keepPlayingWhenClosed by mutableStateOf(prefs.getBoolean("keep_playing_closed", true))



    var savePlayerLastState by mutableStateOf(prefs.getBoolean("save_last_state", true))



    var skipSilence by mutableStateOf(prefs.getBoolean("skip_silence", false))







    // Audio Lab: Equalizer, Reverb, Loudness, Spatial, Speed, Crossfade



    var eqEnabled by mutableStateOf(prefs.getBoolean("myplayer_eq_enabled", true))



    var eqPreset by mutableStateOf(MyPlayerEqPreset.FLAT)

    var customEqPresets by mutableStateOf<List<Pair<String, List<Float>>>>(emptyList())

    var activeCustomEqPresetName by mutableStateOf<String?>(null)

    fun saveCustomEqPreset(name: String, bands: List<Float>): Boolean {
        val clean = name.trim().replace("|", "").replace(";", "").take(28)
        if (clean.isBlank()) return false
        val normalizedBands = if (bands.size == 10) {
            bands.map { it.coerceIn(-12f, 12f) }
        } else {
            List(10) { idx -> bands.getOrElse(idx) { eqBands.getOrElse(idx) { 0f } }.coerceIn(-12f, 12f) }
        }
        val updated = customEqPresets.filterNot { it.first.equals(clean, ignoreCase = true) } + (clean to normalizedBands)
        customEqPresets = updated
        activeCustomEqPresetName = clean
        eqPreset = MyPlayerEqPreset.CUSTOM
        eqBands = normalizedBands
        eqEnabled = true
        saveAudioLabToPrefs()
        return true
    }

    fun deleteCustomEqPreset(name: String) {
        customEqPresets = customEqPresets.filterNot { it.first.equals(name, ignoreCase = true) }
        if (activeCustomEqPresetName.equals(name, ignoreCase = true)) {
            activeCustomEqPresetName = null
        }
        saveAudioLabToPrefs()
    }



    var eqBands by mutableStateOf(MyPlayerEqPreset.FLAT.gains.toList())



    var preampDb by mutableFloatStateOf(0f)



    var autoPreamp by mutableStateOf(true)



    var selectedAutoEqModel by mutableStateOf<String?>(null)







    var reverbEnabled by mutableStateOf(false)



    var reverbPreset by mutableStateOf("Room")



    var reverbMix by mutableFloatStateOf(0.50f)



    var reverbRoomSize by mutableFloatStateOf(0.55f)



    var reverbDamping by mutableFloatStateOf(0.45f)



    var reverbWet by mutableFloatStateOf(0.60f)







    var loudnessEnabled by mutableStateOf(false)



    var evenOutSongs by mutableStateOf(true)



    var replayGainMode by mutableStateOf("Track")



    var replayGainPreampDb by mutableFloatStateOf(3.0f)







    var spatialAudioEnabled by mutableStateOf(false)



    var spatialMode by mutableStateOf("Crossfeed") // Crossfeed | Speakers



    var spatialPreset by mutableStateOf("Light")   // Light | Natural | Strong



    var headShadowHz by mutableFloatStateOf(700f)



    var crossfeedDb by mutableFloatStateOf(-4.5f)



    var spatialAmount by mutableFloatStateOf(1.0f)



    var monoAudio by mutableStateOf(false)



    var dolbyAtmosSurround by mutableStateOf(false)







    var playbackSpeedMode by mutableStateOf("Normal")



    var playbackSpeed by mutableFloatStateOf(1.0f)



    var preservePitch by mutableStateOf(true)



    var pitchSemitones by mutableFloatStateOf(0f)



    var exponentialVolume by mutableStateOf(false)







    var autoCrossfade by mutableStateOf(false)



    var manualCrossfade by mutableStateOf(false)



    var crossfadeLengthSec by mutableFloatStateOf(5f)



    var keepGaplessAlbums by mutableStateOf(true)



    var enablePauseFade by mutableStateOf(true)



    var pauseFadeLengthSec by mutableFloatStateOf(2f)







    init {



        // All property initialisers above have run; restore the saved Audio Lab settings.



        loadAudioLabFromPrefs()
        MyPlayerAppearanceThemeBridge.amoledBlack = amoledBlack
        MyPlayerAppearanceThemeBridge.accentOption = accentOption
        MyPlayerVibeCheckManager.enabled = _vibePopupEnabled
        MyPlayerVibeCheckManager.thresholdMinutes = _vibePopupIntervalMin
        MyPlayerRemoteNotificationManager.enabled = _remoteNotificationsEnabled
        MyPlayerRemoteNotificationManager.startAutoPolling(context.applicationContext)
    }

    fun appearanceSignature(): List<Any?> = listOf(
        playerStyle, lyricsAnimStyle, lyricsShader, highQualityBloom,
        audioFormatBadge, showSampleRate, enableYoutubeBg, enableAnimatedCanvas,
        canvasWifiOnly, glassBlur, progressiveBlur, blurStrengthPx,
        smoothAnimations, amoledBlack, accentOption
    )

    fun saveAppearanceToPrefs() {
        MyPlayerAppearanceThemeBridge.amoledBlack = amoledBlack
        MyPlayerAppearanceThemeBridge.accentOption = accentOption
        try {
            prefs.edit()
                .putString("player_style", playerStyle.name)
                .putInt("lyrics_anim_style", lyricsAnimStyle)
                .putBoolean("lyrics_shader", lyricsShader)
                .putBoolean("hq_bloom", highQualityBloom)
                .putBoolean("audio_format_badge", audioFormatBadge)
                .putBoolean("show_sample_rate", showSampleRate)
                .putBoolean("yt_bg", enableYoutubeBg)
                .putBoolean("anim_canvas", enableAnimatedCanvas)
                .putBoolean("canvas_wifi_only", canvasWifiOnly)
                .putBoolean("glass_blur", glassBlur)
                .putBoolean("progressive_blur", progressiveBlur)
                .putFloat("blur_strength", blurStrengthPx)
                .putBoolean("smooth_animations", smoothAnimations)
                .putBoolean("amoled_black", amoledBlack)
                .putString("accent_option", accentOption.name)
                .apply()
        } catch (_: Exception) {}
    }







    /** Every Audio Lab value that must reach the engine / be saved. snapshotFlow watches this. */



    fun audioLabSignature(): List<Any?> = listOf(



        eqEnabled, eqPreset, eqBands, preampDb, autoPreamp, selectedAutoEqModel,



        reverbEnabled, reverbPreset, reverbMix, reverbRoomSize, reverbDamping, reverbWet,



        loudnessEnabled, evenOutSongs, replayGainMode, replayGainPreampDb,



        spatialAudioEnabled, spatialMode, spatialPreset, headShadowHz, crossfeedDb, spatialAmount,



        monoAudio, dolbyAtmosSurround,



        playbackSpeedMode, playbackSpeed, preservePitch, pitchSemitones, exponentialVolume,



        autoCrossfade, manualCrossfade, crossfadeLengthSec, keepGaplessAlbums, enablePauseFade, pauseFadeLengthSec



    )







    private fun loadAudioLabFromPrefs() {



        eqEnabled = prefs.getBoolean("myplayer_eq_enabled", eqEnabled)



        prefs.getString("al_eq_preset", null)?.let { n ->



            MyPlayerEqPreset.values().firstOrNull { it.name == n }?.let { eqPreset = it }



        }



        prefs.getString("al_eq_bands", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 }?.let { eqBands = it }
        prefs.getString("al_custom_eq_presets", null)?.let { raw ->
            val parsed = raw.split(";").mapNotNull { entry ->
                val parts = entry.split("|")
                if (parts.size != 2) return@mapNotNull null
                val pName = parts[0].trim()
                val pBands = parts[1].split(",").mapNotNull { it.toFloatOrNull() }
                if (pName.isNotBlank() && pBands.size == 10) pName to pBands else null
            }
            customEqPresets = parsed
        }
        activeCustomEqPresetName = prefs.getString("al_active_custom_eq_preset", null)



        preampDb = prefs.getFloat("al_preamp", preampDb)



        autoPreamp = prefs.getBoolean("al_auto_preamp", autoPreamp)



        selectedAutoEqModel = prefs.getString("al_autoeq_model", selectedAutoEqModel)







        reverbEnabled = prefs.getBoolean("al_reverb_on", reverbEnabled)



        reverbPreset = prefs.getString("al_reverb_preset", reverbPreset) ?: reverbPreset



        reverbMix = prefs.getFloat("al_reverb_mix", reverbMix)



        reverbRoomSize = prefs.getFloat("al_reverb_room", reverbRoomSize)



        reverbDamping = prefs.getFloat("al_reverb_damp", reverbDamping)



        reverbWet = prefs.getFloat("al_reverb_wet", reverbWet)







        loudnessEnabled = prefs.getBoolean("al_loud_on", loudnessEnabled)



        evenOutSongs = prefs.getBoolean("al_even_out", evenOutSongs)



        replayGainMode = prefs.getString("al_rg_mode", replayGainMode) ?: replayGainMode



        replayGainPreampDb = prefs.getFloat("al_rg_preamp", replayGainPreampDb)







        spatialAudioEnabled = prefs.getBoolean("al_spatial_on", spatialAudioEnabled)



        spatialMode = prefs.getString("al_spatial_mode", spatialMode) ?: spatialMode



        spatialPreset = prefs.getString("al_spatial_preset", spatialPreset) ?: spatialPreset



        headShadowHz = prefs.getFloat("al_head_shadow", headShadowHz)



        crossfeedDb = prefs.getFloat("al_crossfeed_db", crossfeedDb)



        spatialAmount = prefs.getFloat("al_spatial_amount", spatialAmount)



        monoAudio = prefs.getBoolean("al_mono", monoAudio)



        dolbyAtmosSurround = prefs.getBoolean("al_dolby", dolbyAtmosSurround)







        playbackSpeedMode = prefs.getString("al_speed_mode", playbackSpeedMode) ?: playbackSpeedMode



        playbackSpeed = prefs.getFloat("al_speed", playbackSpeed)



        preservePitch = prefs.getBoolean("al_preserve_pitch", preservePitch)



        pitchSemitones = prefs.getFloat("al_pitch_semis", pitchSemitones)



        exponentialVolume = prefs.getBoolean("al_exp_volume", exponentialVolume)







        autoCrossfade = prefs.getBoolean("al_auto_xfade", false)



        manualCrossfade = prefs.getBoolean("al_manual_xfade", manualCrossfade)



        crossfadeLengthSec = prefs.getFloat("al_xfade_len", crossfadeLengthSec)



        keepGaplessAlbums = prefs.getBoolean("al_gapless", keepGaplessAlbums)



        enablePauseFade = prefs.getBoolean("al_pause_fade", enablePauseFade)



        pauseFadeLengthSec = prefs.getFloat("al_pause_fade_len", pauseFadeLengthSec)



    }







    fun saveAudioLabToPrefs() {



        prefs.edit()



            .putBoolean("myplayer_eq_enabled", eqEnabled)



            .putString("al_eq_preset", eqPreset.name)



            .putString("al_eq_bands", eqBands.joinToString(","))
            .putString(
                "al_custom_eq_presets",
                customEqPresets.joinToString(";") { (n, b) -> "$n|${b.joinToString(",")}" }
            )
            .putString("al_active_custom_eq_preset", activeCustomEqPresetName)



            .putFloat("al_preamp", preampDb)



            .putBoolean("al_auto_preamp", autoPreamp)



            .putString("al_autoeq_model", selectedAutoEqModel)



            .putBoolean("al_reverb_on", reverbEnabled)



            .putString("al_reverb_preset", reverbPreset)



            .putFloat("al_reverb_mix", reverbMix)



            .putFloat("al_reverb_room", reverbRoomSize)



            .putFloat("al_reverb_damp", reverbDamping)



            .putFloat("al_reverb_wet", reverbWet)



            .putBoolean("al_loud_on", loudnessEnabled)



            .putBoolean("al_even_out", evenOutSongs)



            .putString("al_rg_mode", replayGainMode)



            .putFloat("al_rg_preamp", replayGainPreampDb)



            .putBoolean("al_spatial_on", spatialAudioEnabled)



            .putString("al_spatial_mode", spatialMode)



            .putString("al_spatial_preset", spatialPreset)



            .putFloat("al_head_shadow", headShadowHz)



            .putFloat("al_crossfeed_db", crossfeedDb)



            .putFloat("al_spatial_amount", spatialAmount)



            .putBoolean("al_mono", monoAudio)



            .putBoolean("al_dolby", dolbyAtmosSurround)



            .putString("al_speed_mode", playbackSpeedMode)



            .putFloat("al_speed", playbackSpeed)



            .putBoolean("al_preserve_pitch", preservePitch)



            .putFloat("al_pitch_semis", pitchSemitones)



            .putBoolean("al_exp_volume", exponentialVolume)



            .putBoolean("al_auto_xfade", autoCrossfade)



            .putBoolean("al_manual_xfade", manualCrossfade)



            .putFloat("al_xfade_len", crossfadeLengthSec)



            .putBoolean("al_gapless", keepGaplessAlbums)



            .putBoolean("al_pause_fade", enablePauseFade)



            .putFloat("al_pause_fade_len", pauseFadeLengthSec)



            .apply()



    }







    fun completeOnboarding(name: String, artists: Set<String>) {



        username = name



        pickedArtists = artists



        onboardingDone = true



        prefs.edit()



            .putBoolean("onboarding_done", true)



            .putString("username", username)



            .putStringSet("picked_artists", artists)



            .apply()



    }







    fun completeFeatureTour() {



        featureTourDone = true



        prefs.edit().putBoolean("feature_tour_done", true).apply()



    }







    fun startFeatureTour() {



        featureTourDone = false



        prefs.edit().putBoolean("feature_tour_done", false).apply()



    }







    fun updatePlayerStyle(style: PlayerStyleMode) {



        playerStyle = style



        try {



            prefs.edit().putString("player_style", style.name).apply()



        } catch (_: Exception) {}



    }



}







/** Process-wide shared holder — every screen reads/writes the same instance,



 *  so a style set in the picker applies live everywhere (incl. NowPlayingScreen). */



private var sharedMyPlayerUiStateHolder: MyPlayerUiStateHolder? = null







@Composable



fun rememberMyPlayerUiStateHolder(): MyPlayerUiStateHolder {



    val context = LocalContext.current



    return remember {



        sharedMyPlayerUiStateHolder ?: MyPlayerUiStateHolder(context.applicationContext).also { sharedMyPlayerUiStateHolder = it }



    }



}







// ═════════════════════════════════════════════════════════════════════════════



// 2. MYPLAYER PLAY LOGO & METALLIC PROFILE ID CARD (00:01 - 00:18, 00:38, 01:24)



// ═════════════════════════════════════════════════════════════════════════════













@Composable



fun MyPlayerProfileIdCard(



    username: String,



    profileId: String,



    joinedDate: String,



    metallicLight: Boolean = false,



    onEditClick: (() -> Unit)? = null,



    modifier: Modifier = Modifier



) {



    val displayUser = username.ifBlank { "{username}" }



    val isOriginalProfile = !ThemeState.isCrimsonTheme && !ThemeState.isLiquidGlassTheme

    val bgBrush = if (metallicLight) {



        Brush.linearGradient(



            colors = listOf(Color(0xFFE6E8EC), Color(0xFFBDC2C9), Color(0xFFD8DCE2)),



            start = Offset.Zero,



            end = Offset(700f, 350f)



        )



    } else if (isOriginalProfile) {



        Brush.linearGradient(



            colors = listOf(



                MaterialTheme.colorScheme.surfaceContainerHigh,



                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),



                MaterialTheme.colorScheme.surfaceContainerHigh



            ),



            start = Offset.Zero,



            end = Offset(700f, 350f)



        )



    } else {



        Brush.linearGradient(



            colors = listOf(Color(0xFF232329), Color(0xFF19191E), Color(0xFF282830)),



            start = Offset.Zero,



            end = Offset(700f, 350f)



        )



    }



    val textColor = when {
        metallicLight -> Color(0xFF121215)
        isOriginalProfile -> MaterialTheme.colorScheme.onSurface
        else -> Color.White
    }



    val subTextColor = when {
        metallicLight -> Color(0xFF494B52)
        isOriginalProfile -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> Color(0xFF9A9AA6)
    }







    Box(



        modifier = modifier



            .fillMaxWidth()



            .height(172.dp)



            .shadow(if (isOriginalProfile) 4.dp else 16.dp, themeShape(22.dp))



            .clip(themeShape(22.dp))



            .background(bgBrush)



            .then(
                if (isOriginalProfile && !metallicLight) Modifier
                else Modifier.border(1.dp, Color.White.copy(alpha = if (metallicLight) 0.6f else 0.12f), themeShape(22.dp))
            )



    ) {



        Row(modifier = Modifier.fillMaxSize()) {



            // Left Main Pass Area



            Column(



                modifier = Modifier



                    .weight(1f)



                    .padding(20.dp),



                verticalArrangement = Arrangement.SpaceBetween



            ) {



                Text(



                    text = "PROFILE $profileId",



                    fontSize = 11.sp,



                    fontFamily = FontFamily.Monospace,



                    color = subTextColor,



                    letterSpacing = 0.5.sp



                )







                Row(



                    verticalAlignment = Alignment.CenterVertically,



                    horizontalArrangement = Arrangement.spacedBy(16.dp)



                ) {



                    // Avatar Circle



                    Box(



                        modifier = Modifier



                            .size(72.dp)



                            .clip(CircleShape)



                            .background(if (metallicLight) Color(0xFF5A5D64) else Color(0xFF32323A)),



                        contentAlignment = Alignment.Center



                    ) {



                        Icon(



                            imageVector = Icons.Default.Add,



                            contentDescription = "Avatar",



                            tint = Color.White.copy(alpha = 0.85f),



                            modifier = Modifier.size(28.dp)



                        )



                    }







                    Column {



                        if (metallicLight) {



                            Text(



                                text = "ID CARD OF",



                                fontSize = 10.sp,



                                fontFamily = FontFamily.Monospace,



                                color = subTextColor



                            )



                        }



                        Row(verticalAlignment = Alignment.CenterVertically) {



                            Text(



                                text = displayUser,



                                fontSize = 22.sp,



                                fontWeight = FontWeight.ExtraBold,



                                color = textColor,



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis



                            )



                            if (onEditClick != null) {



                                Spacer(Modifier.width(6.dp))



                                Icon(



                                    imageVector = Icons.Default.Edit,



                                    contentDescription = "Edit Name",



                                    tint = subTextColor,



                                    modifier = Modifier



                                        .size(16.dp)



                                        .clickable { onEditClick() }



                                )



                            }



                        }



                        Spacer(Modifier.height(2.dp))



                        Text(



                            text = "Joined at $joinedDate",



                            fontSize = 11.sp,



                            color = subTextColor



                        )



                    }



                }



            }







            // Perforated Vertical Divider



            Canvas(



                modifier = Modifier



                    .fillMaxHeight()



                    .width(2.dp)



                    .padding(vertical = 10.dp)



            ) {



                val dashHeight = 8f



                val gap = 8f



                var y = 0f



                while (y < size.height) {



                    drawLine(



                        color = subTextColor.copy(alpha = 0.35f),



                        start = Offset(0f, y),



                        end = Offset(0f, (y + dashHeight).coerceAtMost(size.height)),



                        strokeWidth = 2f



                    )



                    y += dashHeight + gap



                }



            }







            // Right Vertical Stub ("Aashutosh's CARD")



            Box(



                modifier = Modifier



                    .fillMaxHeight()



                    .width(42.dp)



                    .background(Color.Black.copy(alpha = if (metallicLight) 0.08f else 0.25f)),



                contentAlignment = Alignment.Center



            ) {



                Text(



                    text = "$displayUser's CARD •",



                    fontSize = 11.sp,



                    fontFamily = FontFamily.Monospace,



                    fontWeight = FontWeight.Bold,



                    color = subTextColor,



                    maxLines = 1,



                    modifier = Modifier.rotate(90f)



                )



            }



        }



    }



}







// ═════════════════════════════════════════════════════════════════════════════



// 3. 5-STEP MYPLAYER ONBOARDING FLOW (00:04 - 00:39 IN VIDEO)



// ═════════════════════════════════════════════════════════════════════════════







