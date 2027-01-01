package com.myplayer.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.studioCustomizationDataStore by preferencesDataStore(name = "studio_customization_prefs")

enum class StudioDarkMode(val label: String) {
    AUTO("Follow System"),
    ON("Dark"),
    OFF("Light")
}

enum class StudioPlayerDesign(val label: String) {
    CLASSIC("Classic"),
    FULL_ART("Full Art"),
    RECORD("Record"),
    CASSETTE("Cassette"),
    RADIO("Radio"),
    VIDEO("Video")
}

enum class StudioSliderStyle(val label: String) {
    CAPSULE("Capsule"),
    WAVY("Wavy"),
    SLIM("Slim"),
    SQUIGGLY("Squiggly")
}

enum class StudioMiniPlayerDesign(val label: String) {
    FLAT("Flat"),
    MODERN("Modern"),
    ROUNDED("Rounded"),
    FLOATING("Floating")
}

enum class StudioMiniPlayerAction(val id: String, val label: String) {
    PLAY_PAUSE("play_pause", "Play / Pause"),
    PREVIOUS("previous", "Previous"),
    NEXT("next", "Next"),
    LIKE("like", "Like"),
    ADD_TO_PLAYLIST("add_to_playlist", "Add to Playlist"),
    SUBSCRIBE_ARTIST("subscribe_artist", "Subscribe Artist"),
    VIEW_ARTIST("view_artist", "View Artist"),
    START_RADIO("start_radio", "Start Radio"),
    DOWNLOAD("download", "Download"),
    SLEEP_TIMER("sleep_timer", "Sleep Timer"),
    SHUFFLE("shuffle", "Shuffle"),
    REPEAT("repeat", "Repeat");

    companion object {
        fun fromId(id: String): StudioMiniPlayerAction? =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) || it.name.equals(id.trim(), ignoreCase = true) }
    }
}

enum class StudioMiniPlayerBgStyle(val label: String) {
    DEFAULT("Default"),
    TRANSPARENT("Transparent"),
    BLUR("Blur"),
    GRADIENT("Gradient"),
    PURE_BLACK("Pure Black")
}

enum class StudioLyricsPosition(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class StudioDefaultTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    LIBRARY("Library")
}

enum class StudioGridSize(val label: String) {
    BIG("Big"),
    SMALL("Small")
}

enum class StudioNavBarStyle(val label: String) {
    PILL("Pill"),
    GRADIENT("Gradient"),
    UNDERLINE("Underline"),
    OUTLINED("Outlined")
}

enum class StudioPlayerBgStyle(val label: String) {
    DEFAULT("Default"),
    GRADIENT("Gradient"),
    BLUR("Blur")
}

enum class StudioPlayerButtonsStyle(val label: String) {
    DEFAULT("Default"),
    PRIMARY("Primary"),
    TERTIARY("Tertiary")
}

enum class StudioDensityScale(val scale: Float, val label: String) {
    NATIVE(1.0f, "Native (100%)"),
    SLIGHTLY_COMPACT(0.85f, "Slightly Compact (85%)"),
    COMPACT(0.75f, "Compact (75%)"),
    VERY_COMPACT(0.65f, "Very Compact (65%)"),
    ULTRA_COMPACT(0.55f, "Ultra Compact (55%)")
}

enum class StudioLoudnessLevel(val label: String) {
    AGGRESSIVE("Aggressive"),
    LOUD("Loud"),
    BALANCED("Balanced"),
    QUIET("Quiet")
}

enum class StudioSpatialSound(val label: String) {
    OFF("Off"),
    SURROUND("Surround"),
    ORBIT("Orbit")
}

enum class StudioQuickPicksMode(val label: String) {
    QUICK_PICKS("Quick Picks"),
    LAST_LISTEN("Last Listen")
}

enum class StudioLyricsAnimStyle(val label: String) {
    KARAOKE("Karaoke"),
    FADE("Fade")
}

enum class StudioSecureDns(val label: String) {
    OFF("Off"),
    CLOUDFLARE("Cloudflare (1.1.1.1)"),
    GOOGLE("Google (8.8.8.8)")
}

data class AiProviderPreset(
    val id: String,
    val label: String,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>
)

object StudioCatalogs {
    val DefaultLyricsProviderOrder: List<String> = listOf(
        "Paxsenix",
        "LrcLib",
        "BetterLyrics",
        "YouTubeSubtitle",
        "YouTube",
        "KuGou",
        "LyricsPlus"
    )

    val DefaultRomanizeLanguages: Map<String, Boolean> = linkedMapOf(
        "Japanese" to true,
        "Korean" to true,
        "Chinese" to true,
        "Hindi" to true,
        "Punjabi" to true,
        "Russian" to true,
        "Ukrainian" to true,
        "Serbian" to true,
        "Bulgarian" to true,
        "Belarusian" to true,
        "Kyrgyz" to true,
        "Macedonian" to true
    )

    val DefaultAndroidAutoSections: List<Pair<String, Boolean>> = listOf(
        "foryou" to true,
        "liked" to true,
        "songs" to true,
        "artists" to true,
        "albums" to true,
        "playlists" to true
    )

    val DefaultMiniPlayerButtons: Map<StudioMiniPlayerDesign, List<StudioMiniPlayerAction>> = mapOf(
        StudioMiniPlayerDesign.FLAT to listOf(
            StudioMiniPlayerAction.PLAY_PAUSE,
            StudioMiniPlayerAction.NEXT,
            StudioMiniPlayerAction.LIKE
        ),
        StudioMiniPlayerDesign.ROUNDED to listOf(
            StudioMiniPlayerAction.PREVIOUS,
            StudioMiniPlayerAction.PLAY_PAUSE,
            StudioMiniPlayerAction.NEXT
        ),
        StudioMiniPlayerDesign.MODERN to listOf(
            StudioMiniPlayerAction.SUBSCRIBE_ARTIST,
            StudioMiniPlayerAction.ADD_TO_PLAYLIST,
            StudioMiniPlayerAction.LIKE
        ),
        StudioMiniPlayerDesign.FLOATING to listOf(
            StudioMiniPlayerAction.SUBSCRIBE_ARTIST,
            StudioMiniPlayerAction.ADD_TO_PLAYLIST,
            StudioMiniPlayerAction.LIKE
        )
    )

    val LanguageOptions: Map<String, String> = linkedMapOf(
        "system" to "System Default",
        "en" to "English",
        "hi" to "Hindi",
        "pa" to "Punjabi",
        "ur" to "Urdu",
        "bn" to "Bengali",
        "ta" to "Tamil",
        "te" to "Telugu",
        "mr" to "Marathi",
        "gu" to "Gujarati",
        "kn" to "Kannada",
        "ml" to "Malayalam",
        "or" to "Odia",
        "as" to "Assamese",
        "ne" to "Nepali",
        "si" to "Sinhala",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh-CN" to "Chinese (Simplified)",
        "zh-TW" to "Chinese (Traditional)",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "it" to "Italian",
        "pt" to "Portuguese",
        "ru" to "Russian",
        "uk" to "Ukrainian",
        "pl" to "Polish",
        "nl" to "Dutch",
        "sv" to "Swedish",
        "no" to "Norwegian",
        "da" to "Danish",
        "fi" to "Finnish",
        "tr" to "Turkish",
        "ar" to "Arabic",
        "fa" to "Persian",
        "he" to "Hebrew",
        "th" to "Thai",
        "vi" to "Vietnamese",
        "id" to "Indonesian",
        "ms" to "Malay",
        "tl" to "Filipino",
        "el" to "Greek",
        "cs" to "Czech",
        "ro" to "Romanian",
        "hu" to "Hungarian"
    )

    val CountryOptions: Map<String, String> = linkedMapOf(
        "system" to "System Default",
        "IN" to "India",
        "US" to "United States",
        "GB" to "United Kingdom",
        "CA" to "Canada",
        "AU" to "Australia",
        "NZ" to "New Zealand",
        "JP" to "Japan",
        "KR" to "South Korea",
        "CN" to "China",
        "TW" to "Taiwan",
        "HK" to "Hong Kong",
        "SG" to "Singapore",
        "MY" to "Malaysia",
        "ID" to "Indonesia",
        "PH" to "Philippines",
        "TH" to "Thailand",
        "VN" to "Vietnam",
        "PK" to "Pakistan",
        "BD" to "Bangladesh",
        "LK" to "Sri Lanka",
        "NP" to "Nepal",
        "AE" to "United Arab Emirates",
        "SA" to "Saudi Arabia",
        "EG" to "Egypt",
        "TR" to "Turkey",
        "IL" to "Israel",
        "DE" to "Germany",
        "FR" to "France",
        "IT" to "Italy",
        "ES" to "Spain",
        "PT" to "Portugal",
        "NL" to "Netherlands",
        "BE" to "Belgium",
        "CH" to "Switzerland",
        "AT" to "Austria",
        "SE" to "Sweden",
        "NO" to "Norway",
        "DK" to "Denmark",
        "FI" to "Finland",
        "PL" to "Poland",
        "CZ" to "Czechia",
        "RO" to "Romania",
        "HU" to "Hungary",
        "GR" to "Greece",
        "RU" to "Russia",
        "UA" to "Ukraine",
        "BR" to "Brazil",
        "MX" to "Mexico",
        "AR" to "Argentina",
        "CL" to "Chile",
        "CO" to "Colombia",
        "ZA" to "South Africa",
        "NG" to "Nigeria",
        "KE" to "Kenya"
    )

    val AiProviderPresets: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "OpenRouter",
            label = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1/chat/completions",
            defaultModel = "google/gemini-2.5-flash-lite",
            suggestedModels = listOf(
                "google/gemini-2.5-flash-lite",
                "google/gemini-2.5-flash",
                "openai/gpt-4o-mini",
                "anthropic/claude-3.5-haiku",
                "meta-llama/llama-3.3-70b-instruct"
            )
        ),
        AiProviderPreset(
            id = "OpenAI",
            label = "OpenAI",
            baseUrl = "https://api.openai.com/v1/chat/completions",
            defaultModel = "gpt-4o-mini",
            suggestedModels = listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4.1-nano", "gpt-4o")
        ),
        AiProviderPreset(
            id = "Perplexity",
            label = "Perplexity",
            baseUrl = "https://api.perplexity.ai/chat/completions",
            defaultModel = "sonar",
            suggestedModels = listOf("sonar", "sonar-pro")
        ),
        AiProviderPreset(
            id = "Claude",
            label = "Claude",
            baseUrl = "https://api.anthropic.com/v1/messages",
            defaultModel = "claude-3-5-haiku-latest",
            suggestedModels = listOf("claude-3-5-haiku-latest", "claude-sonnet-4-20250514")
        ),
        AiProviderPreset(
            id = "Gemini",
            label = "Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            defaultModel = "gemini-2.5-flash-lite",
            suggestedModels = listOf("gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-2.5-pro")
        ),
        AiProviderPreset(
            id = "XAi",
            label = "xAI (Grok)",
            baseUrl = "https://api.x.ai/v1/chat/completions",
            defaultModel = "grok-3-mini",
            suggestedModels = listOf("grok-3-mini", "grok-3")
        ),
        AiProviderPreset(
            id = "Mistral",
            label = "Mistral",
            baseUrl = "https://api.mistral.ai/v1/chat/completions",
            defaultModel = "mistral-small-latest",
            suggestedModels = listOf("mistral-small-latest", "mistral-medium-latest", "open-mistral-nemo")
        ),
        AiProviderPreset(
            id = "DeepL",
            label = "DeepL",
            baseUrl = "https://api-free.deepl.com/v2/translate",
            defaultModel = "deepl-translate",
            suggestedModels = listOf("deepl-translate")
        ),
        AiProviderPreset(
            id = "Custom",
            label = "Custom (OpenAI-compatible)",
            baseUrl = "",
            defaultModel = "",
            suggestedModels = emptyList()
        )
    )

    val TranslateModes: List<String> = listOf("Literal", "Transliterate", "Poetic", "Natural")
    val DeepLFormalityOptions: List<String> = listOf("default", "more", "less", "prefer_more", "prefer_less")
    val ProxyTypes: List<String> = listOf("HTTP", "SOCKS")
    val DiscordActivityTypes: Map<String, String> = linkedMapOf(
        "0" to "Playing",
        "2" to "Listening",
        "3" to "Watching",
        "5" to "Competing"
    )
    val DiscordUserStatuses: List<String> = listOf("online", "idle", "dnd", "invisible")

    fun findAiPreset(providerId: String): AiProviderPreset? =
        AiProviderPresets.firstOrNull { it.id.equals(providerId, ignoreCase = true) }
}

data class StudioSettingsSnapshot(
    // Theme / Look & Feel
    val darkMode: StudioDarkMode = StudioDarkMode.AUTO,
    val dynamicTheme: Boolean = true,
    val pureBlack: Boolean = false,
    val pureBlackMiniPlayer: Boolean = false,
    val selectedThemeColorArgb: Int = 0,
    val playerDesign: StudioPlayerDesign = StudioPlayerDesign.CLASSIC,
    val useStudioPlayerDesign: Boolean = false,
    val sliderStyle: StudioSliderStyle = StudioSliderStyle.CAPSULE,
    val miniPlayerDesign: StudioMiniPlayerDesign = StudioMiniPlayerDesign.FLAT,
    val useStudioMiniPlayer: Boolean = true,
    val miniPlayerButtons: Map<StudioMiniPlayerDesign, List<StudioMiniPlayerAction>> = StudioCatalogs.DefaultMiniPlayerButtons,
    val miniPlayerBgStyle: StudioMiniPlayerBgStyle = StudioMiniPlayerBgStyle.DEFAULT,
    val lyricsPosition: StudioLyricsPosition = StudioLyricsPosition.CENTER,
    val defaultTab: StudioDefaultTab = StudioDefaultTab.HOME,
    val gridSize: StudioGridSize = StudioGridSize.BIG,
    val navBarStyle: StudioNavBarStyle = StudioNavBarStyle.PILL,
    val slimNavBar: Boolean = false,
    val showHomeGreeting: Boolean = true,
    val showHomeSearchBar: Boolean = true,
    val festivalTouches: Boolean = true,

    // Appearance
    val enableHighRefreshRate: Boolean = true,
    val enableLandscapeScaling: Boolean = false,
    val playerBgStyle: StudioPlayerBgStyle = StudioPlayerBgStyle.DEFAULT,
    val hidePlayerThumbnail: Boolean = false,
    val cropAlbumArt: Boolean = true,
    val playerButtonsStyle: StudioPlayerButtonsStyle = StudioPlayerButtonsStyle.DEFAULT,
    val swipeThumbnail: Boolean = true,
    val swipeSensitivity: Float = 0.73f,
    val swipeToSong: Boolean = true,
    val swipeToRemoveSong: Boolean = false,
    val listenTogetherInTopBar: Boolean = true,
    val densityScale: StudioDensityScale = StudioDensityScale.NATIVE,
    val showLikedPlaylist: Boolean = true,
    val showDownloadedPlaylist: Boolean = true,
    val showTopPlaylist: Boolean = true,
    val showCachedPlaylist: Boolean = true,
    val showUploadedPlaylist: Boolean = true,

    // Player & Queue
    val saveDataOnMobile: Boolean = true,
    val videoOnMobile: Boolean = false,
    val crossfadeGapless: Boolean = true,
    val historyDuration: Float = 30f,
    val skipSilenceInstant: Boolean = false,
    val loudnessLevel: StudioLoudnessLevel = StudioLoudnessLevel.BALANCED,
    val spatialSound: StudioSpatialSound = StudioSpatialSound.OFF,
    val audioOffload: Boolean = false,
    val ignoreAudioFocus: Boolean = false,
    val varispeed: Boolean = false,
    val audioTrackPlaybackParams: Boolean = false,
    val seekAmountSeconds: Int = 10,
    val seekExtraSeconds: Boolean = false,
    val persistentQueue: Boolean = true,
    val autoLoadMore: Boolean = true,
    val autoRadioQueue: Boolean = true,
    val disableLoadMoreWhenRepeatAll: Boolean = false,
    val autoDownloadOnLike: Boolean = false,
    val downloadOnWifiOnly: Boolean = false,
    val similarContent: Boolean = true,
    val persistentShuffle: Boolean = false,
    val rememberShuffleRepeat: Boolean = true,
    val shufflePlaylistFirst: Boolean = false,
    val preventDuplicateTracks: Boolean = false,
    val autoSkipNextOnError: Boolean = false,
    val stopMusicOnTaskClear: Boolean = false,
    val pauseOnMute: Boolean = false,
    val keepScreenOn: Boolean = false,

    // Content
    val contentLanguage: String = "system",
    val contentCountry: String = "system",
    val appLanguage: String = "system",
    val hideExplicit: Boolean = false,
    val hideVideoSongs: Boolean = false,
    val hideYoutubeShorts: Boolean = false,
    val hiddenSongIds: Set<String> = emptySet(),
    val blockedArtists: Set<String> = emptySet(),
    val addToPlaylistAtTop: Boolean = true,
    val showArtistDescription: Boolean = true,
    val showArtistSubscriberCount: Boolean = true,
    val showMonthlyListeners: Boolean = true,
    val showMostStatsPlaylists: Boolean = true,
    val showWrappedCard: Boolean = false,
    val randomizeHomeOrder: Boolean = true,
    val topSize: Int = 50,
    val quickPicksMode: StudioQuickPicksMode = StudioQuickPicksMode.QUICK_PICKS,
    val offlineHomeCached: Boolean = true,
    val offlineHomeDownloaded: Boolean = true,
    val offlineHomeDevice: Boolean = true,

    // Lyrics & AI Translation & Romanization
    val enableLrcLib: Boolean = true,
    val enableKugou: Boolean = true,
    val enableBetterLyrics: Boolean = true,
    val enablePaxsenix: Boolean = true,
    val enableLyricsPlus: Boolean = true,
    val lyricsProviderOrder: List<String> = StudioCatalogs.DefaultLyricsProviderOrder,
    val aiProvider: String = "OpenRouter",
    val aiBaseUrl: String = "https://openrouter.ai/api/v1/chat/completions",
    val aiApiKey: String = "",
    val aiModel: String = "google/gemini-2.5-flash-lite",
    val deeplApiKey: String = "",
    val deeplFormality: String = "default",
    val translateMode: String = "Literal",
    val aiSystemPrompt: String = "",
    val translateLanguage: String = "en",
    val lyricsRomanizeAsMain: Boolean = false,
    val lyricsRomanizeCyrillicByLine: Boolean = false,
    val romanizeLanguages: Map<String, Boolean> = StudioCatalogs.DefaultRomanizeLanguages,
    val lyricsTextSize: Float = 36f,
    val lyricsLineSpacing: Float = 1.3f,
    val lyricsAnimStyle: StudioLyricsAnimStyle = StudioLyricsAnimStyle.KARAOKE,
    val lyricsGlowEffect: Boolean = true,
    val respectAgentPositioning: Boolean = true,
    val lyricsClick: Boolean = true,
    val hideStatusBarOnFullscreen: Boolean = false,

    // Android Auto
    val androidAutoSections: List<Pair<String, Boolean>> = StudioCatalogs.DefaultAndroidAutoSections,
    val androidAutoTargetPlaylist: String = "auto",
    val androidAutoYoutubePlaylists: Boolean = false,

    // Storage
    val localMusicFolders: Set<String> = emptySet(),
    val localMusicMinDurationSec: Int = 0,
    val localMusicMinSizeKb: Int = 0,
    val enableSongCache: Boolean = true,
    val maxSongCacheSizeMb: Int = 1024,
    val maxImageCacheSizeMb: Int = 512,

    // Connection
    val proxyEnabled: Boolean = false,
    val proxyType: String = "HTTP",
    val proxyUrl: String = "",
    val proxyUsername: String = "",
    val proxyPassword: String = "",
    val secureDns: StudioSecureDns = StudioSecureDns.OFF,

    // Privacy & Updater
    val pauseListenHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val disableScreenshot: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val updateNotificationsEnabled: Boolean = true,

    // Integrations extras
    val discordAdvancedMode: Boolean = false,
    val discordActivityType: String = "2",
    val discordActivityName: String = "",
    val discordStateTemplate: String = "{artist.name}",
    val discordDetailsTemplate: String = "{song.name}",
    val discordButton1Enabled: Boolean = true,
    val discordButton1Label: String = "Listen on YouTube Music",
    val discordButton1Url: String = "https://music.youtube.com/watch?v={song.id}",
    val discordButton2Enabled: Boolean = true,
    val discordButton2Label: String = "Visit MyPlayer",
    val discordButton2Url: String = "https://github.com/Aashutosh2021/MyPlayer_Android",
    val discordUserStatus: String = "online",
    val lastfmUseNowPlaying: Boolean = false,
    val lastfmUseSendLikes: Boolean = false,
    val lastfmCustomApiKey: String = "",
    val lastfmCustomApiSecret: String = "",
    val scrobbleMinDurationSec: Int = 30,
    val scrobbleDelayPercent: Float = 0.5f,
    val scrobbleDelaySeconds: Int = 180
) {
    fun getMiniPlayerButtons(design: StudioMiniPlayerDesign): List<StudioMiniPlayerAction> =
        miniPlayerButtons[design] ?: StudioCatalogs.DefaultMiniPlayerButtons.getValue(design)

    fun moveProvider(from: Int, to: Int): List<String> =
        StudioSettingsStore.reorderList(lyricsProviderOrder, from, to)
}

@Singleton
class StudioSettingsStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private object Keys {
        // Theme / Look & Feel
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val DYNAMIC_THEME = booleanPreferencesKey("dynamic_theme")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val PURE_BLACK_MINI_PLAYER = booleanPreferencesKey("pure_black_mini_player")
        val SELECTED_THEME_COLOR_ARGB = intPreferencesKey("selected_theme_color_argb")
        val PLAYER_DESIGN = stringPreferencesKey("player_design")
        val USE_STUDIO_PLAYER_DESIGN = booleanPreferencesKey("use_studio_player_design")
        val SLIDER_STYLE = stringPreferencesKey("slider_style")
        val MINI_PLAYER_DESIGN = stringPreferencesKey("mini_player_design")
        val USE_STUDIO_MINI_PLAYER = booleanPreferencesKey("use_studio_mini_player")
        val MINI_PLAYER_BG_STYLE = stringPreferencesKey("mini_player_bg_style")
        val LYRICS_POSITION = stringPreferencesKey("lyrics_position")
        val DEFAULT_TAB = stringPreferencesKey("default_tab")
        val GRID_SIZE = stringPreferencesKey("grid_size")
        val NAV_BAR_STYLE = stringPreferencesKey("nav_bar_style")
        val SLIM_NAV_BAR = booleanPreferencesKey("slim_nav_bar")
        val SHOW_HOME_GREETING = booleanPreferencesKey("show_home_greeting")
        val SHOW_HOME_SEARCH_BAR = booleanPreferencesKey("show_home_search_bar")
        val FESTIVAL_TOUCHES = booleanPreferencesKey("festival_touches")

        fun miniPlayerButtonsKey(design: StudioMiniPlayerDesign): Preferences.Key<String> =
            stringPreferencesKey("mini_player_buttons_${design.name.lowercase()}")

        // Appearance
        val ENABLE_HIGH_REFRESH_RATE = booleanPreferencesKey("enable_high_refresh_rate")
        val ENABLE_LANDSCAPE_SCALING = booleanPreferencesKey("enable_landscape_scaling")
        val PLAYER_BG_STYLE = stringPreferencesKey("player_bg_style")
        val HIDE_PLAYER_THUMBNAIL = booleanPreferencesKey("hide_player_thumbnail")
        val CROP_ALBUM_ART = booleanPreferencesKey("crop_album_art")
        val PLAYER_BUTTONS_STYLE = stringPreferencesKey("player_buttons_style")
        val SWIPE_THUMBNAIL = booleanPreferencesKey("swipe_thumbnail")
        val SWIPE_SENSITIVITY = floatPreferencesKey("swipe_sensitivity")
        val SWIPE_TO_SONG = booleanPreferencesKey("swipe_to_song")
        val SWIPE_TO_REMOVE_SONG = booleanPreferencesKey("swipe_to_remove_song")
        val LISTEN_TOGETHER_IN_TOP_BAR = booleanPreferencesKey("listen_together_in_top_bar")
        val DENSITY_SCALE = stringPreferencesKey("density_scale")
        val SHOW_LIKED_PLAYLIST = booleanPreferencesKey("show_liked_playlist")
        val SHOW_DOWNLOADED_PLAYLIST = booleanPreferencesKey("show_downloaded_playlist")
        val SHOW_TOP_PLAYLIST = booleanPreferencesKey("show_top_playlist")
        val SHOW_CACHED_PLAYLIST = booleanPreferencesKey("show_cached_playlist")
        val SHOW_UPLOADED_PLAYLIST = booleanPreferencesKey("show_uploaded_playlist")

        // Player & Queue
        val SAVE_DATA_ON_MOBILE = booleanPreferencesKey("save_data_on_mobile")
        val VIDEO_ON_MOBILE = booleanPreferencesKey("video_on_mobile")
        val CROSSFADE_GAPLESS = booleanPreferencesKey("crossfade_gapless")
        val HISTORY_DURATION = floatPreferencesKey("history_duration")
        val SKIP_SILENCE_INSTANT = booleanPreferencesKey("skip_silence_instant")
        val LOUDNESS_LEVEL = stringPreferencesKey("loudness_level")
        val SPATIAL_SOUND = stringPreferencesKey("spatial_sound")
        val AUDIO_OFFLOAD = booleanPreferencesKey("audio_offload")
        val IGNORE_AUDIO_FOCUS = booleanPreferencesKey("ignore_audio_focus")
        val VARISPEED = booleanPreferencesKey("varispeed")
        val AUDIO_TRACK_PLAYBACK_PARAMS = booleanPreferencesKey("audio_track_playback_params")
        val SEEK_AMOUNT_SECONDS = intPreferencesKey("seek_amount_seconds")
        val SEEK_EXTRA_SECONDS = booleanPreferencesKey("seek_extra_seconds")
        val PERSISTENT_QUEUE = booleanPreferencesKey("persistent_queue")
        val AUTO_LOAD_MORE = booleanPreferencesKey("auto_load_more")
        val AUTO_RADIO_QUEUE = booleanPreferencesKey("auto_radio_queue")
        val DISABLE_LOAD_MORE_WHEN_REPEAT_ALL = booleanPreferencesKey("disable_load_more_when_repeat_all")
        val AUTO_DOWNLOAD_ON_LIKE = booleanPreferencesKey("auto_download_on_like")
        val DOWNLOAD_ON_WIFI_ONLY = booleanPreferencesKey("download_on_wifi_only")
        val SIMILAR_CONTENT = booleanPreferencesKey("similar_content")
        val PERSISTENT_SHUFFLE = booleanPreferencesKey("persistent_shuffle")
        val REMEMBER_SHUFFLE_REPEAT = booleanPreferencesKey("remember_shuffle_repeat")
        val SHUFFLE_PLAYLIST_FIRST = booleanPreferencesKey("shuffle_playlist_first")
        val PREVENT_DUPLICATE_TRACKS = booleanPreferencesKey("prevent_duplicate_tracks")
        val AUTO_SKIP_NEXT_ON_ERROR = booleanPreferencesKey("auto_skip_next_on_error")
        val STOP_MUSIC_ON_TASK_CLEAR = booleanPreferencesKey("stop_music_on_task_clear")
        val PAUSE_ON_MUTE = booleanPreferencesKey("pause_on_mute")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")

        // Content
        val CONTENT_LANGUAGE = stringPreferencesKey("content_language")
        val CONTENT_COUNTRY = stringPreferencesKey("content_country")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val HIDE_EXPLICIT = booleanPreferencesKey("hide_explicit")
        val HIDE_VIDEO_SONGS = booleanPreferencesKey("hide_video_songs")
        val HIDE_YOUTUBE_SHORTS = booleanPreferencesKey("hide_youtube_shorts")
        val HIDDEN_SONG_IDS = stringSetPreferencesKey("hidden_song_ids")
        val BLOCKED_ARTISTS = stringSetPreferencesKey("blocked_artists")
        val ADD_TO_PLAYLIST_AT_TOP = booleanPreferencesKey("add_to_playlist_at_top")
        val SHOW_ARTIST_DESCRIPTION = booleanPreferencesKey("show_artist_description")
        val SHOW_ARTIST_SUBSCRIBER_COUNT = booleanPreferencesKey("show_artist_subscriber_count")
        val SHOW_MONTHLY_LISTENERS = booleanPreferencesKey("show_monthly_listeners")
        val SHOW_MOST_STATS_PLAYLISTS = booleanPreferencesKey("show_most_stats_playlists")
        val SHOW_WRAPPED_CARD = booleanPreferencesKey("show_wrapped_card")
        val RANDOMIZE_HOME_ORDER = booleanPreferencesKey("randomize_home_order")
        val TOP_SIZE = intPreferencesKey("top_size")
        val QUICK_PICKS_MODE = stringPreferencesKey("quick_picks_mode")
        val OFFLINE_HOME_CACHED = booleanPreferencesKey("offline_home_cached")
        val OFFLINE_HOME_DOWNLOADED = booleanPreferencesKey("offline_home_downloaded")
        val OFFLINE_HOME_DEVICE = booleanPreferencesKey("offline_home_device")

        // Lyrics & AI Translation & Romanization
        val ENABLE_LRCLIB = booleanPreferencesKey("enable_lrclib")
        val ENABLE_KUGOU = booleanPreferencesKey("enable_kugou")
        val ENABLE_BETTER_LYRICS = booleanPreferencesKey("enable_better_lyrics")
        val ENABLE_PAXSENIX = booleanPreferencesKey("enable_paxsenix")
        val ENABLE_LYRICS_PLUS = booleanPreferencesKey("enable_lyrics_plus")
        val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val DEEPL_API_KEY = stringPreferencesKey("deepl_api_key")
        val DEEPL_FORMALITY = stringPreferencesKey("deepl_formality")
        val TRANSLATE_MODE = stringPreferencesKey("translate_mode")
        val AI_SYSTEM_PROMPT = stringPreferencesKey("ai_system_prompt")
        val TRANSLATE_LANGUAGE = stringPreferencesKey("translate_language")
        val LYRICS_ROMANIZE_AS_MAIN = booleanPreferencesKey("lyrics_romanize_as_main")
        val LYRICS_ROMANIZE_CYRILLIC_BY_LINE = booleanPreferencesKey("lyrics_romanize_cyrillic_by_line")
        val ROMANIZE_LANGUAGES = stringPreferencesKey("romanize_languages")
        val LYRICS_TEXT_SIZE = floatPreferencesKey("lyrics_text_size")
        val LYRICS_LINE_SPACING = floatPreferencesKey("lyrics_line_spacing")
        val LYRICS_ANIM_STYLE = stringPreferencesKey("lyrics_anim_style")
        val LYRICS_GLOW_EFFECT = booleanPreferencesKey("lyrics_glow_effect")
        val RESPECT_AGENT_POSITIONING = booleanPreferencesKey("respect_agent_positioning")
        val LYRICS_CLICK = booleanPreferencesKey("lyrics_click")
        val HIDE_STATUS_BAR_ON_FULLSCREEN = booleanPreferencesKey("hide_status_bar_on_fullscreen")

        // Android Auto
        val ANDROID_AUTO_SECTIONS = stringPreferencesKey("android_auto_sections")
        val ANDROID_AUTO_TARGET_PLAYLIST = stringPreferencesKey("android_auto_target_playlist")
        val ANDROID_AUTO_YOUTUBE_PLAYLISTS = booleanPreferencesKey("android_auto_youtube_playlists")

        // Storage
        val LOCAL_MUSIC_FOLDERS = stringSetPreferencesKey("local_music_folders")
        val LOCAL_MUSIC_MIN_DURATION_SEC = intPreferencesKey("local_music_min_duration_sec")
        val LOCAL_MUSIC_MIN_SIZE_KB = intPreferencesKey("local_music_min_size_kb")
        val ENABLE_SONG_CACHE = booleanPreferencesKey("enable_song_cache")
        val MAX_SONG_CACHE_SIZE_MB = intPreferencesKey("max_song_cache_size_mb")
        val MAX_IMAGE_CACHE_SIZE_MB = intPreferencesKey("max_image_cache_size_mb")

        // Connection
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_TYPE = stringPreferencesKey("proxy_type")
        val PROXY_URL = stringPreferencesKey("proxy_url")
        val PROXY_USERNAME = stringPreferencesKey("proxy_username")
        val PROXY_PASSWORD = stringPreferencesKey("proxy_password")
        val SECURE_DNS = stringPreferencesKey("secure_dns")

        // Privacy & Updater
        val PAUSE_LISTEN_HISTORY = booleanPreferencesKey("pause_listen_history")
        val PAUSE_SEARCH_HISTORY = booleanPreferencesKey("pause_search_history")
        val DISABLE_SCREENSHOT = booleanPreferencesKey("disable_screenshot")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val UPDATE_NOTIFICATIONS_ENABLED = booleanPreferencesKey("update_notifications_enabled")

        // Integrations extras
        val DISCORD_ADVANCED_MODE = booleanPreferencesKey("discord_advanced_mode")
        val DISCORD_ACTIVITY_TYPE = stringPreferencesKey("discord_activity_type")
        val DISCORD_ACTIVITY_NAME = stringPreferencesKey("discord_activity_name")
        val DISCORD_STATE_TEMPLATE = stringPreferencesKey("discord_state_template")
        val DISCORD_DETAILS_TEMPLATE = stringPreferencesKey("discord_details_template")
        val DISCORD_BUTTON1_ENABLED = booleanPreferencesKey("discord_button1_enabled")
        val DISCORD_BUTTON1_LABEL = stringPreferencesKey("discord_button1_label")
        val DISCORD_BUTTON1_URL = stringPreferencesKey("discord_button1_url")
        val DISCORD_BUTTON2_ENABLED = booleanPreferencesKey("discord_button2_enabled")
        val DISCORD_BUTTON2_LABEL = stringPreferencesKey("discord_button2_label")
        val DISCORD_BUTTON2_URL = stringPreferencesKey("discord_button2_url")
        val DISCORD_USER_STATUS = stringPreferencesKey("discord_user_status")
        val LASTFM_USE_NOW_PLAYING = booleanPreferencesKey("lastfm_use_now_playing")
        val LASTFM_USE_SEND_LIKES = booleanPreferencesKey("lastfm_use_send_likes")
        val LASTFM_CUSTOM_API_KEY = stringPreferencesKey("lastfm_custom_api_key")
        val LASTFM_CUSTOM_API_SECRET = stringPreferencesKey("lastfm_custom_api_secret")
        val SCROBBLE_MIN_DURATION_SEC = intPreferencesKey("scrobble_min_duration_sec")
        val SCROBBLE_DELAY_PERCENT = floatPreferencesKey("scrobble_delay_percent")
        val SCROBBLE_DELAY_SECONDS = intPreferencesKey("scrobble_delay_seconds")
    }

    val settingsFlow: Flow<StudioSettingsSnapshot> =
        context.studioCustomizationDataStore.data.map { prefs -> prefs.toSnapshot() }

    private fun Preferences.toSnapshot(): StudioSettingsSnapshot = StudioSettingsSnapshot(
        // Theme / Look & Feel
        darkMode = parseEnum(this[Keys.DARK_MODE], StudioDarkMode.AUTO),
        dynamicTheme = this[Keys.DYNAMIC_THEME] ?: true,
        pureBlack = this[Keys.PURE_BLACK] ?: false,
        pureBlackMiniPlayer = this[Keys.PURE_BLACK_MINI_PLAYER] ?: false,
        selectedThemeColorArgb = this[Keys.SELECTED_THEME_COLOR_ARGB] ?: 0,
        playerDesign = parseEnum(this[Keys.PLAYER_DESIGN], StudioPlayerDesign.CLASSIC),
        useStudioPlayerDesign = this[Keys.USE_STUDIO_PLAYER_DESIGN] ?: false,
        sliderStyle = parseEnum(this[Keys.SLIDER_STYLE], StudioSliderStyle.CAPSULE),
        miniPlayerDesign = parseEnum(this[Keys.MINI_PLAYER_DESIGN], StudioMiniPlayerDesign.FLAT),
        useStudioMiniPlayer = this[Keys.USE_STUDIO_MINI_PLAYER] ?: true,
        miniPlayerButtons = decodeAllMiniPlayerButtons(this),
        miniPlayerBgStyle = parseEnum(this[Keys.MINI_PLAYER_BG_STYLE], StudioMiniPlayerBgStyle.DEFAULT),
        lyricsPosition = parseEnum(this[Keys.LYRICS_POSITION], StudioLyricsPosition.CENTER),
        defaultTab = parseEnum(this[Keys.DEFAULT_TAB], StudioDefaultTab.HOME),
        gridSize = parseEnum(this[Keys.GRID_SIZE], StudioGridSize.BIG),
        navBarStyle = parseEnum(this[Keys.NAV_BAR_STYLE], StudioNavBarStyle.PILL),
        slimNavBar = this[Keys.SLIM_NAV_BAR] ?: false,
        showHomeGreeting = this[Keys.SHOW_HOME_GREETING] ?: true,
        showHomeSearchBar = this[Keys.SHOW_HOME_SEARCH_BAR] ?: true,
        festivalTouches = this[Keys.FESTIVAL_TOUCHES] ?: true,

        // Appearance
        enableHighRefreshRate = this[Keys.ENABLE_HIGH_REFRESH_RATE] ?: true,
        enableLandscapeScaling = this[Keys.ENABLE_LANDSCAPE_SCALING] ?: false,
        playerBgStyle = parseEnum(this[Keys.PLAYER_BG_STYLE], StudioPlayerBgStyle.DEFAULT),
        hidePlayerThumbnail = this[Keys.HIDE_PLAYER_THUMBNAIL] ?: false,
        cropAlbumArt = this[Keys.CROP_ALBUM_ART] ?: true,
        playerButtonsStyle = parseEnum(this[Keys.PLAYER_BUTTONS_STYLE], StudioPlayerButtonsStyle.DEFAULT),
        swipeThumbnail = this[Keys.SWIPE_THUMBNAIL] ?: true,
        swipeSensitivity = (this[Keys.SWIPE_SENSITIVITY] ?: 0.73f).coerceIn(0.1f, 1.0f),
        swipeToSong = this[Keys.SWIPE_TO_SONG] ?: true,
        swipeToRemoveSong = this[Keys.SWIPE_TO_REMOVE_SONG] ?: false,
        listenTogetherInTopBar = this[Keys.LISTEN_TOGETHER_IN_TOP_BAR] ?: true,
        densityScale = parseEnum(this[Keys.DENSITY_SCALE], StudioDensityScale.NATIVE),
        showLikedPlaylist = this[Keys.SHOW_LIKED_PLAYLIST] ?: true,
        showDownloadedPlaylist = this[Keys.SHOW_DOWNLOADED_PLAYLIST] ?: true,
        showTopPlaylist = this[Keys.SHOW_TOP_PLAYLIST] ?: true,
        showCachedPlaylist = this[Keys.SHOW_CACHED_PLAYLIST] ?: true,
        showUploadedPlaylist = this[Keys.SHOW_UPLOADED_PLAYLIST] ?: true,

        // Player & Queue
        saveDataOnMobile = this[Keys.SAVE_DATA_ON_MOBILE] ?: true,
        videoOnMobile = this[Keys.VIDEO_ON_MOBILE] ?: false,
        crossfadeGapless = this[Keys.CROSSFADE_GAPLESS] ?: true,
        historyDuration = (this[Keys.HISTORY_DURATION] ?: 30f).coerceAtLeast(0f),
        skipSilenceInstant = this[Keys.SKIP_SILENCE_INSTANT] ?: false,
        loudnessLevel = parseEnum(this[Keys.LOUDNESS_LEVEL], StudioLoudnessLevel.BALANCED),
        spatialSound = parseEnum(this[Keys.SPATIAL_SOUND], StudioSpatialSound.OFF),
        audioOffload = this[Keys.AUDIO_OFFLOAD] ?: false,
        ignoreAudioFocus = this[Keys.IGNORE_AUDIO_FOCUS] ?: false,
        varispeed = this[Keys.VARISPEED] ?: false,
        audioTrackPlaybackParams = this[Keys.AUDIO_TRACK_PLAYBACK_PARAMS] ?: false,
        seekAmountSeconds = (this[Keys.SEEK_AMOUNT_SECONDS] ?: 10).coerceIn(1, 60),
        seekExtraSeconds = this[Keys.SEEK_EXTRA_SECONDS] ?: false,
        persistentQueue = this[Keys.PERSISTENT_QUEUE] ?: true,
        autoLoadMore = this[Keys.AUTO_LOAD_MORE] ?: true,
        autoRadioQueue = this[Keys.AUTO_RADIO_QUEUE] ?: true,
        disableLoadMoreWhenRepeatAll = this[Keys.DISABLE_LOAD_MORE_WHEN_REPEAT_ALL] ?: false,
        autoDownloadOnLike = this[Keys.AUTO_DOWNLOAD_ON_LIKE] ?: false,
        downloadOnWifiOnly = this[Keys.DOWNLOAD_ON_WIFI_ONLY] ?: false,
        similarContent = this[Keys.SIMILAR_CONTENT] ?: true,
        persistentShuffle = this[Keys.PERSISTENT_SHUFFLE] ?: false,
        rememberShuffleRepeat = this[Keys.REMEMBER_SHUFFLE_REPEAT] ?: true,
        shufflePlaylistFirst = this[Keys.SHUFFLE_PLAYLIST_FIRST] ?: false,
        preventDuplicateTracks = this[Keys.PREVENT_DUPLICATE_TRACKS] ?: false,
        autoSkipNextOnError = this[Keys.AUTO_SKIP_NEXT_ON_ERROR] ?: false,
        stopMusicOnTaskClear = this[Keys.STOP_MUSIC_ON_TASK_CLEAR] ?: false,
        pauseOnMute = this[Keys.PAUSE_ON_MUTE] ?: false,
        keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: false,

        // Content
        contentLanguage = this[Keys.CONTENT_LANGUAGE] ?: "system",
        contentCountry = this[Keys.CONTENT_COUNTRY] ?: "system",
        appLanguage = this[Keys.APP_LANGUAGE] ?: "system",
        hideExplicit = this[Keys.HIDE_EXPLICIT] ?: false,
        hideVideoSongs = this[Keys.HIDE_VIDEO_SONGS] ?: false,
        hideYoutubeShorts = this[Keys.HIDE_YOUTUBE_SHORTS] ?: false,
        hiddenSongIds = this[Keys.HIDDEN_SONG_IDS] ?: emptySet(),
        blockedArtists = this[Keys.BLOCKED_ARTISTS] ?: emptySet(),
        addToPlaylistAtTop = this[Keys.ADD_TO_PLAYLIST_AT_TOP] ?: true,
        showArtistDescription = this[Keys.SHOW_ARTIST_DESCRIPTION] ?: true,
        showArtistSubscriberCount = this[Keys.SHOW_ARTIST_SUBSCRIBER_COUNT] ?: true,
        showMonthlyListeners = this[Keys.SHOW_MONTHLY_LISTENERS] ?: true,
        showMostStatsPlaylists = this[Keys.SHOW_MOST_STATS_PLAYLISTS] ?: true,
        showWrappedCard = this[Keys.SHOW_WRAPPED_CARD] ?: false,
        randomizeHomeOrder = this[Keys.RANDOMIZE_HOME_ORDER] ?: true,
        topSize = (this[Keys.TOP_SIZE] ?: 50).coerceIn(10, 500),
        quickPicksMode = parseEnum(this[Keys.QUICK_PICKS_MODE], StudioQuickPicksMode.QUICK_PICKS),
        offlineHomeCached = this[Keys.OFFLINE_HOME_CACHED] ?: true,
        offlineHomeDownloaded = this[Keys.OFFLINE_HOME_DOWNLOADED] ?: true,
        offlineHomeDevice = this[Keys.OFFLINE_HOME_DEVICE] ?: true,

        // Lyrics & AI Translation & Romanization
        enableLrcLib = this[Keys.ENABLE_LRCLIB] ?: true,
        enableKugou = this[Keys.ENABLE_KUGOU] ?: true,
        enableBetterLyrics = this[Keys.ENABLE_BETTER_LYRICS] ?: true,
        enablePaxsenix = this[Keys.ENABLE_PAXSENIX] ?: true,
        enableLyricsPlus = this[Keys.ENABLE_LYRICS_PLUS] ?: true,
        lyricsProviderOrder = decodeProviderOrder(this[Keys.LYRICS_PROVIDER_ORDER]),
        aiProvider = this[Keys.AI_PROVIDER] ?: "OpenRouter",
        aiBaseUrl = this[Keys.AI_BASE_URL] ?: "https://openrouter.ai/api/v1/chat/completions",
        aiApiKey = this[Keys.AI_API_KEY] ?: "",
        aiModel = this[Keys.AI_MODEL] ?: "google/gemini-2.5-flash-lite",
        deeplApiKey = this[Keys.DEEPL_API_KEY] ?: "",
        deeplFormality = this[Keys.DEEPL_FORMALITY] ?: "default",
        translateMode = this[Keys.TRANSLATE_MODE] ?: "Literal",
        aiSystemPrompt = this[Keys.AI_SYSTEM_PROMPT] ?: "",
        translateLanguage = this[Keys.TRANSLATE_LANGUAGE] ?: "en",
        lyricsRomanizeAsMain = this[Keys.LYRICS_ROMANIZE_AS_MAIN] ?: false,
        lyricsRomanizeCyrillicByLine = this[Keys.LYRICS_ROMANIZE_CYRILLIC_BY_LINE] ?: false,
        romanizeLanguages = decodeBooleanMap(
            this[Keys.ROMANIZE_LANGUAGES],
            StudioCatalogs.DefaultRomanizeLanguages
        ),
        lyricsTextSize = (this[Keys.LYRICS_TEXT_SIZE] ?: 36f).coerceIn(14f, 64f),
        lyricsLineSpacing = (this[Keys.LYRICS_LINE_SPACING] ?: 1.3f).coerceIn(0.8f, 2.5f),
        lyricsAnimStyle = parseEnum(this[Keys.LYRICS_ANIM_STYLE], StudioLyricsAnimStyle.KARAOKE),
        lyricsGlowEffect = this[Keys.LYRICS_GLOW_EFFECT] ?: true,
        respectAgentPositioning = this[Keys.RESPECT_AGENT_POSITIONING] ?: true,
        lyricsClick = this[Keys.LYRICS_CLICK] ?: true,
        hideStatusBarOnFullscreen = this[Keys.HIDE_STATUS_BAR_ON_FULLSCREEN] ?: false,

        // Android Auto
        androidAutoSections = decodeBooleanPairs(
            this[Keys.ANDROID_AUTO_SECTIONS],
            StudioCatalogs.DefaultAndroidAutoSections
        ),
        androidAutoTargetPlaylist = this[Keys.ANDROID_AUTO_TARGET_PLAYLIST] ?: "auto",
        androidAutoYoutubePlaylists = this[Keys.ANDROID_AUTO_YOUTUBE_PLAYLISTS] ?: false,

        // Storage
        localMusicFolders = this[Keys.LOCAL_MUSIC_FOLDERS] ?: emptySet(),
        localMusicMinDurationSec = (this[Keys.LOCAL_MUSIC_MIN_DURATION_SEC] ?: 0).coerceAtLeast(0),
        localMusicMinSizeKb = (this[Keys.LOCAL_MUSIC_MIN_SIZE_KB] ?: 0).coerceAtLeast(0),
        enableSongCache = this[Keys.ENABLE_SONG_CACHE] ?: true,
        maxSongCacheSizeMb = (this[Keys.MAX_SONG_CACHE_SIZE_MB] ?: 1024).coerceAtLeast(64),
        maxImageCacheSizeMb = (this[Keys.MAX_IMAGE_CACHE_SIZE_MB] ?: 512).coerceAtLeast(32),

        // Connection
        proxyEnabled = this[Keys.PROXY_ENABLED] ?: false,
        proxyType = this[Keys.PROXY_TYPE] ?: "HTTP",
        proxyUrl = this[Keys.PROXY_URL] ?: "",
        proxyUsername = this[Keys.PROXY_USERNAME] ?: "",
        proxyPassword = this[Keys.PROXY_PASSWORD] ?: "",
        secureDns = parseEnum(this[Keys.SECURE_DNS], StudioSecureDns.OFF),

        // Privacy & Updater
        pauseListenHistory = this[Keys.PAUSE_LISTEN_HISTORY] ?: false,
        pauseSearchHistory = this[Keys.PAUSE_SEARCH_HISTORY] ?: false,
        disableScreenshot = this[Keys.DISABLE_SCREENSHOT] ?: false,
        autoCheckUpdates = this[Keys.AUTO_CHECK_UPDATES] ?: true,
        updateNotificationsEnabled = this[Keys.UPDATE_NOTIFICATIONS_ENABLED] ?: true,

        // Integrations extras
        discordAdvancedMode = this[Keys.DISCORD_ADVANCED_MODE] ?: false,
        discordActivityType = this[Keys.DISCORD_ACTIVITY_TYPE] ?: "2",
        discordActivityName = this[Keys.DISCORD_ACTIVITY_NAME] ?: "",
        discordStateTemplate = this[Keys.DISCORD_STATE_TEMPLATE] ?: "{artist.name}",
        discordDetailsTemplate = this[Keys.DISCORD_DETAILS_TEMPLATE] ?: "{song.name}",
        discordButton1Enabled = this[Keys.DISCORD_BUTTON1_ENABLED] ?: true,
        discordButton1Label = this[Keys.DISCORD_BUTTON1_LABEL] ?: "Listen on YouTube Music",
        discordButton1Url = this[Keys.DISCORD_BUTTON1_URL] ?: "https://music.youtube.com/watch?v={song.id}",
        discordButton2Enabled = this[Keys.DISCORD_BUTTON2_ENABLED] ?: true,
        discordButton2Label = this[Keys.DISCORD_BUTTON2_LABEL] ?: "Visit MyPlayer",
        discordButton2Url = this[Keys.DISCORD_BUTTON2_URL] ?: "https://github.com/Aashutosh2021/MyPlayer_Android",
        discordUserStatus = this[Keys.DISCORD_USER_STATUS] ?: "online",
        lastfmUseNowPlaying = this[Keys.LASTFM_USE_NOW_PLAYING] ?: false,
        lastfmUseSendLikes = this[Keys.LASTFM_USE_SEND_LIKES] ?: false,
        lastfmCustomApiKey = this[Keys.LASTFM_CUSTOM_API_KEY] ?: "",
        lastfmCustomApiSecret = this[Keys.LASTFM_CUSTOM_API_SECRET] ?: "",
        scrobbleMinDurationSec = (this[Keys.SCROBBLE_MIN_DURATION_SEC] ?: 30).coerceIn(0, 600),
        scrobbleDelayPercent = (this[Keys.SCROBBLE_DELAY_PERCENT] ?: 0.5f).coerceIn(0.1f, 1.0f),
        scrobbleDelaySeconds = (this[Keys.SCROBBLE_DELAY_SECONDS] ?: 180).coerceIn(10, 600)
    )

    private suspend fun editPrefs(block: (MutablePreferences) -> Unit) {
        context.studioCustomizationDataStore.edit(block)
    }

    // ─── Theme / Look & Feel ──────────────────────────────────────────────────

    suspend fun setDarkMode(value: StudioDarkMode) = editPrefs { it[Keys.DARK_MODE] = value.name }
    suspend fun setDarkModeAndPureBlack(mode: StudioDarkMode, pureBlack: Boolean) = editPrefs {
        it[Keys.DARK_MODE] = mode.name
        it[Keys.PURE_BLACK] = pureBlack
    }
    suspend fun setDynamicTheme(value: Boolean) = editPrefs { it[Keys.DYNAMIC_THEME] = value }
    suspend fun setPureBlack(value: Boolean) = editPrefs { it[Keys.PURE_BLACK] = value }
    suspend fun setPureBlackMiniPlayer(value: Boolean) = editPrefs { it[Keys.PURE_BLACK_MINI_PLAYER] = value }
    suspend fun setSelectedThemeColorArgb(value: Int) = editPrefs { it[Keys.SELECTED_THEME_COLOR_ARGB] = value }
    suspend fun setThemeColor(dynamic: Boolean, argb: Int) = editPrefs {
        it[Keys.DYNAMIC_THEME] = dynamic
        it[Keys.SELECTED_THEME_COLOR_ARGB] = if (dynamic) 0 else argb
    }
    suspend fun setPlayerDesign(value: StudioPlayerDesign) = editPrefs { it[Keys.PLAYER_DESIGN] = value.name }
    suspend fun setUseStudioPlayerDesign(value: Boolean) = editPrefs { it[Keys.USE_STUDIO_PLAYER_DESIGN] = value }
    suspend fun selectStudioPlayerDesign(value: StudioPlayerDesign) = editPrefs {
        it[Keys.PLAYER_DESIGN] = value.name
        it[Keys.USE_STUDIO_PLAYER_DESIGN] = true
    }
    suspend fun setSliderStyle(value: StudioSliderStyle) = editPrefs { it[Keys.SLIDER_STYLE] = value.name }
    suspend fun setMiniPlayerDesign(value: StudioMiniPlayerDesign) = editPrefs { it[Keys.MINI_PLAYER_DESIGN] = value.name }
    suspend fun setUseStudioMiniPlayer(value: Boolean) = editPrefs { it[Keys.USE_STUDIO_MINI_PLAYER] = value }
    suspend fun setMiniPlayerBgStyle(value: StudioMiniPlayerBgStyle) = editPrefs { it[Keys.MINI_PLAYER_BG_STYLE] = value.name }
    suspend fun setLyricsPosition(value: StudioLyricsPosition) = editPrefs { it[Keys.LYRICS_POSITION] = value.name }
    suspend fun setDefaultTab(value: StudioDefaultTab) = editPrefs { it[Keys.DEFAULT_TAB] = value.name }
    suspend fun setGridSize(value: StudioGridSize) = editPrefs { it[Keys.GRID_SIZE] = value.name }
    suspend fun setNavBarStyle(value: StudioNavBarStyle) = editPrefs { it[Keys.NAV_BAR_STYLE] = value.name }
    suspend fun setSlimNavBar(value: Boolean) = editPrefs { it[Keys.SLIM_NAV_BAR] = value }
    suspend fun setShowHomeGreeting(value: Boolean) = editPrefs { it[Keys.SHOW_HOME_GREETING] = value }
    suspend fun setShowHomeSearchBar(value: Boolean) = editPrefs { it[Keys.SHOW_HOME_SEARCH_BAR] = value }
    suspend fun setFestivalTouches(value: Boolean) = editPrefs { it[Keys.FESTIVAL_TOUCHES] = value }

    suspend fun setMiniPlayerButtons(design: StudioMiniPlayerDesign, actions: List<StudioMiniPlayerAction>) =
        editPrefs { prefs ->
            val sanitized = normalizeMiniPlayerButtons(design, actions)
            prefs[Keys.miniPlayerButtonsKey(design)] = encodeMiniPlayerButtons(sanitized)
        }

    suspend fun updateMiniPlayerSlot(
        design: StudioMiniPlayerDesign,
        slotIndex: Int,
        action: StudioMiniPlayerAction
    ) = editPrefs { prefs ->
        val key = Keys.miniPlayerButtonsKey(design)
        val current = decodeMiniPlayerButtons(design, prefs[key]).toMutableList()
        if (slotIndex !in current.indices) return@editPrefs

        val existingIndex = current.indexOf(action)
        if (existingIndex == slotIndex) return@editPrefs

        if (existingIndex >= 0) {
            // Swap positions when the action is already assigned to another slot.
            val displaced = current[slotIndex]
            current[slotIndex] = action
            current[existingIndex] = displaced
        } else {
            current[slotIndex] = action
        }
        prefs[key] = encodeMiniPlayerButtons(current)
    }

    suspend fun resetMiniPlayerButtons(design: StudioMiniPlayerDesign) = editPrefs { prefs ->
        prefs.remove(Keys.miniPlayerButtonsKey(design))
    }

    // ─── Appearance ───────────────────────────────────────────────────────────

    suspend fun setEnableHighRefreshRate(value: Boolean) = editPrefs { it[Keys.ENABLE_HIGH_REFRESH_RATE] = value }
    suspend fun setEnableLandscapeScaling(value: Boolean) = editPrefs { it[Keys.ENABLE_LANDSCAPE_SCALING] = value }
    suspend fun setPlayerBgStyle(value: StudioPlayerBgStyle) = editPrefs { it[Keys.PLAYER_BG_STYLE] = value.name }
    suspend fun setHidePlayerThumbnail(value: Boolean) = editPrefs { it[Keys.HIDE_PLAYER_THUMBNAIL] = value }
    suspend fun setCropAlbumArt(value: Boolean) = editPrefs { it[Keys.CROP_ALBUM_ART] = value }
    suspend fun setPlayerButtonsStyle(value: StudioPlayerButtonsStyle) = editPrefs { it[Keys.PLAYER_BUTTONS_STYLE] = value.name }
    suspend fun setSwipeThumbnail(value: Boolean) = editPrefs { it[Keys.SWIPE_THUMBNAIL] = value }
    suspend fun setSwipeSensitivity(value: Float) = editPrefs { it[Keys.SWIPE_SENSITIVITY] = value.coerceIn(0.1f, 1.0f) }
    suspend fun setSwipeToSong(value: Boolean) = editPrefs { it[Keys.SWIPE_TO_SONG] = value }
    suspend fun setSwipeToRemoveSong(value: Boolean) = editPrefs { it[Keys.SWIPE_TO_REMOVE_SONG] = value }
    suspend fun setListenTogetherInTopBar(value: Boolean) = editPrefs { it[Keys.LISTEN_TOGETHER_IN_TOP_BAR] = value }
    suspend fun setDensityScale(value: StudioDensityScale) = editPrefs { it[Keys.DENSITY_SCALE] = value.name }
    suspend fun setShowLikedPlaylist(value: Boolean) = editPrefs { it[Keys.SHOW_LIKED_PLAYLIST] = value }
    suspend fun setShowDownloadedPlaylist(value: Boolean) = editPrefs { it[Keys.SHOW_DOWNLOADED_PLAYLIST] = value }
    suspend fun setShowTopPlaylist(value: Boolean) = editPrefs { it[Keys.SHOW_TOP_PLAYLIST] = value }
    suspend fun setShowCachedPlaylist(value: Boolean) = editPrefs { it[Keys.SHOW_CACHED_PLAYLIST] = value }
    suspend fun setShowUploadedPlaylist(value: Boolean) = editPrefs { it[Keys.SHOW_UPLOADED_PLAYLIST] = value }

    // ─── Player & Queue ───────────────────────────────────────────────────────

    suspend fun setSaveDataOnMobile(value: Boolean) = editPrefs { it[Keys.SAVE_DATA_ON_MOBILE] = value }
    suspend fun setVideoOnMobile(value: Boolean) = editPrefs { it[Keys.VIDEO_ON_MOBILE] = value }
    suspend fun setCrossfadeGapless(value: Boolean) = editPrefs { it[Keys.CROSSFADE_GAPLESS] = value }
    suspend fun setHistoryDuration(value: Float) = editPrefs { it[Keys.HISTORY_DURATION] = value.coerceAtLeast(0f) }
    suspend fun setSkipSilenceInstant(value: Boolean) = editPrefs { it[Keys.SKIP_SILENCE_INSTANT] = value }
    suspend fun setLoudnessLevel(value: StudioLoudnessLevel) = editPrefs { it[Keys.LOUDNESS_LEVEL] = value.name }
    suspend fun setSpatialSound(value: StudioSpatialSound) = editPrefs { it[Keys.SPATIAL_SOUND] = value.name }
    suspend fun setAudioOffload(value: Boolean) = editPrefs { it[Keys.AUDIO_OFFLOAD] = value }
    suspend fun setIgnoreAudioFocus(value: Boolean) = editPrefs { it[Keys.IGNORE_AUDIO_FOCUS] = value }
    suspend fun setVarispeed(value: Boolean) = editPrefs { it[Keys.VARISPEED] = value }
    suspend fun setAudioTrackPlaybackParams(value: Boolean) = editPrefs { it[Keys.AUDIO_TRACK_PLAYBACK_PARAMS] = value }
    suspend fun setSeekAmountSeconds(value: Int) = editPrefs { it[Keys.SEEK_AMOUNT_SECONDS] = value.coerceIn(1, 60) }
    suspend fun setSeekExtraSeconds(value: Boolean) = editPrefs { it[Keys.SEEK_EXTRA_SECONDS] = value }
    suspend fun setPersistentQueue(value: Boolean) = editPrefs { it[Keys.PERSISTENT_QUEUE] = value }
    suspend fun setAutoLoadMore(value: Boolean) = editPrefs { it[Keys.AUTO_LOAD_MORE] = value }
    suspend fun setAutoRadioQueue(value: Boolean) = editPrefs { it[Keys.AUTO_RADIO_QUEUE] = value }
    suspend fun setDisableLoadMoreWhenRepeatAll(value: Boolean) = editPrefs { it[Keys.DISABLE_LOAD_MORE_WHEN_REPEAT_ALL] = value }
    suspend fun setAutoDownloadOnLike(value: Boolean) = editPrefs { it[Keys.AUTO_DOWNLOAD_ON_LIKE] = value }
    suspend fun setDownloadOnWifiOnly(value: Boolean) = editPrefs { it[Keys.DOWNLOAD_ON_WIFI_ONLY] = value }
    suspend fun setSimilarContent(value: Boolean) = editPrefs { it[Keys.SIMILAR_CONTENT] = value }
    suspend fun setPersistentShuffle(value: Boolean) = editPrefs { it[Keys.PERSISTENT_SHUFFLE] = value }
    suspend fun setRememberShuffleRepeat(value: Boolean) = editPrefs { it[Keys.REMEMBER_SHUFFLE_REPEAT] = value }
    suspend fun setShufflePlaylistFirst(value: Boolean) = editPrefs { it[Keys.SHUFFLE_PLAYLIST_FIRST] = value }
    suspend fun setPreventDuplicateTracks(value: Boolean) = editPrefs { it[Keys.PREVENT_DUPLICATE_TRACKS] = value }
    suspend fun setAutoSkipNextOnError(value: Boolean) = editPrefs { it[Keys.AUTO_SKIP_NEXT_ON_ERROR] = value }
    suspend fun setStopMusicOnTaskClear(value: Boolean) = editPrefs { it[Keys.STOP_MUSIC_ON_TASK_CLEAR] = value }
    suspend fun setPauseOnMute(value: Boolean) = editPrefs { it[Keys.PAUSE_ON_MUTE] = value }
    suspend fun setKeepScreenOn(value: Boolean) = editPrefs { it[Keys.KEEP_SCREEN_ON] = value }

    // ─── Content ──────────────────────────────────────────────────────────────

    suspend fun setContentLanguage(value: String) = editPrefs { it[Keys.CONTENT_LANGUAGE] = value }
    suspend fun setContentCountry(value: String) = editPrefs { it[Keys.CONTENT_COUNTRY] = value }
    suspend fun setAppLanguage(value: String) = editPrefs { it[Keys.APP_LANGUAGE] = value }
    suspend fun setHideExplicit(value: Boolean) = editPrefs { it[Keys.HIDE_EXPLICIT] = value }
    suspend fun setHideVideoSongs(value: Boolean) = editPrefs { it[Keys.HIDE_VIDEO_SONGS] = value }
    suspend fun setHideYoutubeShorts(value: Boolean) = editPrefs { it[Keys.HIDE_YOUTUBE_SHORTS] = value }
    suspend fun setHiddenSongIds(value: Set<String>) = editPrefs { it[Keys.HIDDEN_SONG_IDS] = value }
    suspend fun addHiddenSongId(songId: String) = editPrefs { prefs ->
        val trimmed = songId.trim()
        if (trimmed.isNotEmpty()) {
            prefs[Keys.HIDDEN_SONG_IDS] = (prefs[Keys.HIDDEN_SONG_IDS] ?: emptySet()) + trimmed
        }
    }
    suspend fun removeHiddenSongId(songId: String) = editPrefs { prefs ->
        prefs[Keys.HIDDEN_SONG_IDS] = (prefs[Keys.HIDDEN_SONG_IDS] ?: emptySet()) - songId
    }
    suspend fun setBlockedArtists(value: Set<String>) = editPrefs { it[Keys.BLOCKED_ARTISTS] = value }
    suspend fun addBlockedArtist(artist: String) = editPrefs { prefs ->
        val trimmed = artist.trim()
        if (trimmed.isNotEmpty()) {
            prefs[Keys.BLOCKED_ARTISTS] = (prefs[Keys.BLOCKED_ARTISTS] ?: emptySet()) + trimmed
        }
    }
    suspend fun removeBlockedArtist(artist: String) = editPrefs { prefs ->
        prefs[Keys.BLOCKED_ARTISTS] = (prefs[Keys.BLOCKED_ARTISTS] ?: emptySet()) - artist
    }
    suspend fun setAddToPlaylistAtTop(value: Boolean) = editPrefs { it[Keys.ADD_TO_PLAYLIST_AT_TOP] = value }
    suspend fun setShowArtistDescription(value: Boolean) = editPrefs { it[Keys.SHOW_ARTIST_DESCRIPTION] = value }
    suspend fun setShowArtistSubscriberCount(value: Boolean) = editPrefs { it[Keys.SHOW_ARTIST_SUBSCRIBER_COUNT] = value }
    suspend fun setShowMonthlyListeners(value: Boolean) = editPrefs { it[Keys.SHOW_MONTHLY_LISTENERS] = value }
    suspend fun setShowMostStatsPlaylists(value: Boolean) = editPrefs { it[Keys.SHOW_MOST_STATS_PLAYLISTS] = value }
    suspend fun setShowWrappedCard(value: Boolean) = editPrefs { it[Keys.SHOW_WRAPPED_CARD] = value }
    suspend fun setRandomizeHomeOrder(value: Boolean) = editPrefs { it[Keys.RANDOMIZE_HOME_ORDER] = value }
    suspend fun setTopSize(value: Int) = editPrefs { it[Keys.TOP_SIZE] = value.coerceIn(10, 500) }
    suspend fun setQuickPicksMode(value: StudioQuickPicksMode) = editPrefs { it[Keys.QUICK_PICKS_MODE] = value.name }
    suspend fun setOfflineHomeCached(value: Boolean) = editPrefs { it[Keys.OFFLINE_HOME_CACHED] = value }
    suspend fun setOfflineHomeDownloaded(value: Boolean) = editPrefs { it[Keys.OFFLINE_HOME_DOWNLOADED] = value }
    suspend fun setOfflineHomeDevice(value: Boolean) = editPrefs { it[Keys.OFFLINE_HOME_DEVICE] = value }

    // ─── Lyrics & AI Translation & Romanization ──────────────────────────────

    suspend fun setEnableLrcLib(value: Boolean) = editPrefs { it[Keys.ENABLE_LRCLIB] = value }
    suspend fun setEnableKugou(value: Boolean) = editPrefs { it[Keys.ENABLE_KUGOU] = value }
    suspend fun setEnableBetterLyrics(value: Boolean) = editPrefs { it[Keys.ENABLE_BETTER_LYRICS] = value }
    suspend fun setEnablePaxsenix(value: Boolean) = editPrefs { it[Keys.ENABLE_PAXSENIX] = value }
    suspend fun setEnableLyricsPlus(value: Boolean) = editPrefs { it[Keys.ENABLE_LYRICS_PLUS] = value }

    suspend fun setLyricsProviderOrder(order: List<String>) = editPrefs { prefs ->
        val normalized = normalizeProviderOrder(order)
        prefs[Keys.LYRICS_PROVIDER_ORDER] = normalized.joinToString(LIST_DELIMITER)
    }

    suspend fun moveProvider(from: Int, to: Int) = editPrefs { prefs ->
        val current = decodeProviderOrder(prefs[Keys.LYRICS_PROVIDER_ORDER])
        val reordered = reorderList(current, from, to)
        prefs[Keys.LYRICS_PROVIDER_ORDER] = reordered.joinToString(LIST_DELIMITER)
    }

    suspend fun setAiProvider(value: String) = editPrefs { it[Keys.AI_PROVIDER] = value }
    suspend fun setAiProviderPreset(preset: AiProviderPreset) = editPrefs { prefs ->
        prefs[Keys.AI_PROVIDER] = preset.id
        if (preset.baseUrl.isNotEmpty()) prefs[Keys.AI_BASE_URL] = preset.baseUrl
        if (preset.defaultModel.isNotEmpty()) prefs[Keys.AI_MODEL] = preset.defaultModel
    }
    suspend fun setAiBaseUrl(value: String) = editPrefs { it[Keys.AI_BASE_URL] = value }
    suspend fun setAiApiKey(value: String) = editPrefs { it[Keys.AI_API_KEY] = value }
    suspend fun setAiModel(value: String) = editPrefs { it[Keys.AI_MODEL] = value }
    suspend fun setDeeplApiKey(value: String) = editPrefs { it[Keys.DEEPL_API_KEY] = value }
    suspend fun setDeeplFormality(value: String) = editPrefs { it[Keys.DEEPL_FORMALITY] = value }
    suspend fun setTranslateMode(value: String) = editPrefs { it[Keys.TRANSLATE_MODE] = value }
    suspend fun setAiSystemPrompt(value: String) = editPrefs { it[Keys.AI_SYSTEM_PROMPT] = value }
    suspend fun setTranslateLanguage(value: String) = editPrefs { it[Keys.TRANSLATE_LANGUAGE] = value }
    suspend fun setLyricsRomanizeAsMain(value: Boolean) = editPrefs { it[Keys.LYRICS_ROMANIZE_AS_MAIN] = value }
    suspend fun setLyricsRomanizeCyrillicByLine(value: Boolean) = editPrefs { it[Keys.LYRICS_ROMANIZE_CYRILLIC_BY_LINE] = value }
    suspend fun setRomanizeLanguages(value: Map<String, Boolean>) = editPrefs { prefs ->
        prefs[Keys.ROMANIZE_LANGUAGES] = encodeBooleanMap(value)
    }
    suspend fun setRomanizeLanguage(language: String, enabled: Boolean) = editPrefs { prefs ->
        val current = decodeBooleanMap(
            prefs[Keys.ROMANIZE_LANGUAGES],
            StudioCatalogs.DefaultRomanizeLanguages
        ).toMutableMap()
        current[language] = enabled
        prefs[Keys.ROMANIZE_LANGUAGES] = encodeBooleanMap(current)
    }
    suspend fun setLyricsTextSize(value: Float) = editPrefs { it[Keys.LYRICS_TEXT_SIZE] = value.coerceIn(14f, 64f) }
    suspend fun setLyricsLineSpacing(value: Float) = editPrefs { it[Keys.LYRICS_LINE_SPACING] = value.coerceIn(0.8f, 2.5f) }
    suspend fun setLyricsAnimStyle(value: StudioLyricsAnimStyle) = editPrefs { it[Keys.LYRICS_ANIM_STYLE] = value.name }
    suspend fun setLyricsGlowEffect(value: Boolean) = editPrefs { it[Keys.LYRICS_GLOW_EFFECT] = value }
    suspend fun setRespectAgentPositioning(value: Boolean) = editPrefs { it[Keys.RESPECT_AGENT_POSITIONING] = value }
    suspend fun setLyricsClick(value: Boolean) = editPrefs { it[Keys.LYRICS_CLICK] = value }
    suspend fun setHideStatusBarOnFullscreen(value: Boolean) = editPrefs { it[Keys.HIDE_STATUS_BAR_ON_FULLSCREEN] = value }

    // ─── Android Auto ─────────────────────────────────────────────────────────

    suspend fun setAndroidAutoSections(sections: List<Pair<String, Boolean>>) = editPrefs { prefs ->
        prefs[Keys.ANDROID_AUTO_SECTIONS] = encodeBooleanPairs(sections)
    }
    suspend fun setAndroidAutoSectionEnabled(key: String, enabled: Boolean) = editPrefs { prefs ->
        val current = decodeBooleanPairs(
            prefs[Keys.ANDROID_AUTO_SECTIONS],
            StudioCatalogs.DefaultAndroidAutoSections
        ).toMutableList()
        val index = current.indexOfFirst { it.first == key }
        if (index >= 0) {
            current[index] = key to enabled
        } else {
            current.add(key to enabled)
        }
        prefs[Keys.ANDROID_AUTO_SECTIONS] = encodeBooleanPairs(current)
    }
    suspend fun moveAndroidAutoSection(from: Int, to: Int) = editPrefs { prefs ->
        val current = decodeBooleanPairs(
            prefs[Keys.ANDROID_AUTO_SECTIONS],
            StudioCatalogs.DefaultAndroidAutoSections
        )
        prefs[Keys.ANDROID_AUTO_SECTIONS] = encodeBooleanPairs(reorderList(current, from, to))
    }
    suspend fun setAndroidAutoTargetPlaylist(value: String) = editPrefs { it[Keys.ANDROID_AUTO_TARGET_PLAYLIST] = value }
    suspend fun setAndroidAutoYoutubePlaylists(value: Boolean) = editPrefs { it[Keys.ANDROID_AUTO_YOUTUBE_PLAYLISTS] = value }

    // ─── Storage ──────────────────────────────────────────────────────────────

    suspend fun setLocalMusicFolders(value: Set<String>) = editPrefs { it[Keys.LOCAL_MUSIC_FOLDERS] = value }
    suspend fun addLocalMusicFolder(folder: String) = editPrefs { prefs ->
        val trimmed = folder.trim()
        if (trimmed.isNotEmpty()) {
            prefs[Keys.LOCAL_MUSIC_FOLDERS] = (prefs[Keys.LOCAL_MUSIC_FOLDERS] ?: emptySet()) + trimmed
        }
    }
    suspend fun removeLocalMusicFolder(folder: String) = editPrefs { prefs ->
        prefs[Keys.LOCAL_MUSIC_FOLDERS] = (prefs[Keys.LOCAL_MUSIC_FOLDERS] ?: emptySet()) - folder
    }
    suspend fun setLocalMusicMinDurationSec(value: Int) = editPrefs { it[Keys.LOCAL_MUSIC_MIN_DURATION_SEC] = value.coerceAtLeast(0) }
    suspend fun setLocalMusicMinSizeKb(value: Int) = editPrefs { it[Keys.LOCAL_MUSIC_MIN_SIZE_KB] = value.coerceAtLeast(0) }
    suspend fun setEnableSongCache(value: Boolean) = editPrefs { it[Keys.ENABLE_SONG_CACHE] = value }
    suspend fun setMaxSongCacheSizeMb(value: Int) = editPrefs { it[Keys.MAX_SONG_CACHE_SIZE_MB] = value.coerceAtLeast(64) }
    suspend fun setMaxImageCacheSizeMb(value: Int) = editPrefs { it[Keys.MAX_IMAGE_CACHE_SIZE_MB] = value.coerceAtLeast(32) }

    // ─── Connection ───────────────────────────────────────────────────────────

    suspend fun setProxyEnabled(value: Boolean) = editPrefs { it[Keys.PROXY_ENABLED] = value }
    suspend fun setProxyType(value: String) = editPrefs { it[Keys.PROXY_TYPE] = value }
    suspend fun setProxyUrl(value: String) = editPrefs { it[Keys.PROXY_URL] = value }
    suspend fun setProxyUsername(value: String) = editPrefs { it[Keys.PROXY_USERNAME] = value }
    suspend fun setProxyPassword(value: String) = editPrefs { it[Keys.PROXY_PASSWORD] = value }
    suspend fun setSecureDns(value: StudioSecureDns) = editPrefs { it[Keys.SECURE_DNS] = value.name }

    // ─── Privacy & Updater ────────────────────────────────────────────────────

    suspend fun setPauseListenHistory(value: Boolean) = editPrefs { it[Keys.PAUSE_LISTEN_HISTORY] = value }
    suspend fun setPauseSearchHistory(value: Boolean) = editPrefs { it[Keys.PAUSE_SEARCH_HISTORY] = value }
    suspend fun setDisableScreenshot(value: Boolean) = editPrefs { it[Keys.DISABLE_SCREENSHOT] = value }
    suspend fun setAutoCheckUpdates(value: Boolean) = editPrefs { it[Keys.AUTO_CHECK_UPDATES] = value }
    suspend fun setUpdateNotificationsEnabled(value: Boolean) = editPrefs { it[Keys.UPDATE_NOTIFICATIONS_ENABLED] = value }

    // ─── Integrations Extras ──────────────────────────────────────────────────

    suspend fun setDiscordAdvancedMode(value: Boolean) = editPrefs { it[Keys.DISCORD_ADVANCED_MODE] = value }
    suspend fun setDiscordActivityType(value: String) = editPrefs { it[Keys.DISCORD_ACTIVITY_TYPE] = value }
    suspend fun setDiscordActivityName(value: String) = editPrefs { it[Keys.DISCORD_ACTIVITY_NAME] = value }
    suspend fun setDiscordStateTemplate(value: String) = editPrefs { it[Keys.DISCORD_STATE_TEMPLATE] = value }
    suspend fun setDiscordDetailsTemplate(value: String) = editPrefs { it[Keys.DISCORD_DETAILS_TEMPLATE] = value }
    suspend fun setDiscordButton1Enabled(value: Boolean) = editPrefs { it[Keys.DISCORD_BUTTON1_ENABLED] = value }
    suspend fun setDiscordButton1Label(value: String) = editPrefs { it[Keys.DISCORD_BUTTON1_LABEL] = value }
    suspend fun setDiscordButton1Url(value: String) = editPrefs { it[Keys.DISCORD_BUTTON1_URL] = value }
    suspend fun setDiscordButton2Enabled(value: Boolean) = editPrefs { it[Keys.DISCORD_BUTTON2_ENABLED] = value }
    suspend fun setDiscordButton2Label(value: String) = editPrefs { it[Keys.DISCORD_BUTTON2_LABEL] = value }
    suspend fun setDiscordButton2Url(value: String) = editPrefs { it[Keys.DISCORD_BUTTON2_URL] = value }
    suspend fun setDiscordUserStatus(value: String) = editPrefs { it[Keys.DISCORD_USER_STATUS] = value }
    suspend fun setLastfmUseNowPlaying(value: Boolean) = editPrefs { it[Keys.LASTFM_USE_NOW_PLAYING] = value }
    suspend fun setLastfmUseSendLikes(value: Boolean) = editPrefs { it[Keys.LASTFM_USE_SEND_LIKES] = value }
    suspend fun setLastfmCustomApiKey(value: String) = editPrefs { it[Keys.LASTFM_CUSTOM_API_KEY] = value.trim() }
    suspend fun setLastfmCustomApiSecret(value: String) = editPrefs { it[Keys.LASTFM_CUSTOM_API_SECRET] = value.trim() }
    suspend fun setScrobbleMinDurationSec(value: Int) = editPrefs { it[Keys.SCROBBLE_MIN_DURATION_SEC] = value.coerceIn(0, 600) }
    suspend fun setScrobbleDelayPercent(value: Float) = editPrefs { it[Keys.SCROBBLE_DELAY_PERCENT] = value.coerceIn(0.1f, 1.0f) }
    suspend fun setScrobbleDelaySeconds(value: Int) = editPrefs { it[Keys.SCROBBLE_DELAY_SECONDS] = value.coerceIn(10, 600) }

    suspend fun resetAllDefaults() = editPrefs { it.clear() }

    companion object {
        private const val LIST_DELIMITER = ","
        private const val PAIR_DELIMITER = ":"
        private const val MINI_PLAYER_SLOT_COUNT = 3

        fun <T> reorderList(items: List<T>, from: Int, to: Int): List<T> {
            if (items.size <= 1) return items
            if (from !in items.indices || to !in items.indices || from == to) return items
            val mutable = items.toMutableList()
            val item = mutable.removeAt(from)
            mutable.add(to, item)
            return mutable
        }

        private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
            if (raw.isNullOrBlank()) return default
            return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
        }

        private fun decodeAllMiniPlayerButtons(prefs: Preferences): Map<StudioMiniPlayerDesign, List<StudioMiniPlayerAction>> =
            StudioMiniPlayerDesign.entries.associateWith { design ->
                decodeMiniPlayerButtons(design, prefs[Keys.miniPlayerButtonsKey(design)])
            }

        private fun decodeMiniPlayerButtons(
            design: StudioMiniPlayerDesign,
            raw: String?
        ): List<StudioMiniPlayerAction> {
            val defaults = StudioCatalogs.DefaultMiniPlayerButtons.getValue(design)
            if (raw.isNullOrBlank()) return defaults
            val parsed = raw.split(LIST_DELIMITER)
                .mapNotNull { StudioMiniPlayerAction.fromId(it) }
                .distinct()
            return normalizeMiniPlayerButtons(design, parsed)
        }

        private fun normalizeMiniPlayerButtons(
            design: StudioMiniPlayerDesign,
            actions: List<StudioMiniPlayerAction>
        ): List<StudioMiniPlayerAction> {
            val defaults = StudioCatalogs.DefaultMiniPlayerButtons.getValue(design)
            val result = actions.distinct().toMutableList()
            for (fallback in defaults + StudioMiniPlayerAction.entries) {
                if (result.size >= MINI_PLAYER_SLOT_COUNT) break
                if (fallback !in result) result.add(fallback)
            }
            return result.take(MINI_PLAYER_SLOT_COUNT)
        }

        private fun encodeMiniPlayerButtons(actions: List<StudioMiniPlayerAction>): String =
            actions.joinToString(LIST_DELIMITER) { it.id }

        private fun decodeProviderOrder(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return StudioCatalogs.DefaultLyricsProviderOrder
            val parsed = raw.split(LIST_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return normalizeProviderOrder(parsed)
        }

        private fun normalizeProviderOrder(order: List<String>): List<String> {
            val result = order.map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toMutableList()
            for (provider in StudioCatalogs.DefaultLyricsProviderOrder) {
                if (provider !in result) result.add(provider)
            }
            return result
        }

        private fun encodeBooleanMap(map: Map<String, Boolean>): String =
            map.entries.joinToString(LIST_DELIMITER) { "${it.key}$PAIR_DELIMITER${it.value}" }

        private fun decodeBooleanMap(raw: String?, defaults: Map<String, Boolean>): Map<String, Boolean> {
            val result = LinkedHashMap<String, Boolean>(defaults)
            if (raw.isNullOrBlank()) return result
            raw.split(LIST_DELIMITER).forEach { entry ->
                val idx = entry.lastIndexOf(PAIR_DELIMITER)
                if (idx <= 0) return@forEach
                val key = entry.substring(0, idx).trim()
                val value = entry.substring(idx + 1).trim().toBooleanStrictOrNull() ?: return@forEach
                if (key.isNotEmpty()) result[key] = value
            }
            return result
        }

        private fun encodeBooleanPairs(pairs: List<Pair<String, Boolean>>): String =
            pairs.joinToString(LIST_DELIMITER) { "${it.first}$PAIR_DELIMITER${it.second}" }

        private fun decodeBooleanPairs(
            raw: String?,
            defaults: List<Pair<String, Boolean>>
        ): List<Pair<String, Boolean>> {
            if (raw.isNullOrBlank()) return defaults
            val parsed = mutableListOf<Pair<String, Boolean>>()
            val seen = mutableSetOf<String>()
            raw.split(LIST_DELIMITER).forEach { entry ->
                val idx = entry.lastIndexOf(PAIR_DELIMITER)
                if (idx <= 0) return@forEach
                val key = entry.substring(0, idx).trim()
                val value = entry.substring(idx + 1).trim().toBooleanStrictOrNull() ?: return@forEach
                if (key.isNotEmpty() && seen.add(key)) {
                    parsed.add(key to value)
                }
            }
            defaults.forEach { (key, defaultValue) ->
                if (seen.add(key)) parsed.add(key to defaultValue)
            }
            return parsed
        }
    }
}
