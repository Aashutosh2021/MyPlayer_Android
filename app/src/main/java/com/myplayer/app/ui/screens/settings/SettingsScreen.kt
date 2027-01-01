package com.myplayer.app.ui.screens.settings

import com.myplayer.app.ui.theme.LiquidGlassBackdropLayer
import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill
import com.myplayer.app.ui.theme.liquidGlassSurface

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.FileDownloadDone
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GroupWork
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.myplayer.app.BuildConfig
import com.myplayer.app.data.local.entity.PlayedSongHistoryEntity
import com.myplayer.app.data.update.UpdateChecker
import com.myplayer.app.ui.components.MyPlayerInAppUpdateSheet
import com.myplayer.app.ui.components.WhatsNewDialog
import com.myplayer.app.ui.myplayer.MyPlayerAccentGreen
import com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge
import com.myplayer.app.ui.myplayer.MyPlayerFunnyVibeCheckSettingsCard
import com.myplayer.app.ui.myplayer.MyPlayerInteractiveFeatureTour
import com.myplayer.app.ui.theme.DualUiInteractiveTourOverlay
import com.myplayer.app.ui.theme.DualUiTourPrefs
import com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager
import com.myplayer.app.ui.myplayer.MyPlayerUiStateHolder
import com.myplayer.app.ui.opentune.OpenTuneAutoEqDialog
import com.myplayer.app.ui.opentune.OpenTuneCastDialog
import com.myplayer.app.ui.opentune.OpenTuneGroupCard
import com.myplayer.app.ui.opentune.OpenTuneGroupLabel
import com.myplayer.app.ui.opentune.OpenTuneMultiOutputStudioDialog
import com.myplayer.app.ui.opentune.OpenTuneNavRow
import com.myplayer.app.ui.opentune.OpenTunePillSegmented
import com.myplayer.app.ui.opentune.OpenTuneRecognizeDialog
import com.myplayer.app.ui.opentune.OpenTuneReplayDialog
import com.myplayer.app.ui.opentune.OpenTuneRowDivider
import com.myplayer.app.ui.opentune.OpenTuneSettingRow
import com.myplayer.app.ui.opentune.OpenTuneSponsorBlockDialog
import com.myplayer.app.ui.opentune.OpenTuneToggleRow
import com.myplayer.app.ui.opentune.OpenTuneUiPrefs
import com.myplayer.app.ui.theme.CrimsonColorCustomizerSection
import com.myplayer.app.ui.theme.NeonLimePrimary
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.UiThemePickerSection
import com.myplayer.app.data.preferences.StudioDarkMode
import com.myplayer.app.ui.screens.settings.studio.StudioAccountCard
import com.myplayer.app.ui.screens.settings.studio.StudioAiTranslationScreen
import com.myplayer.app.ui.screens.settings.studio.StudioAlarmSection
import com.myplayer.app.ui.screens.settings.studio.StudioAndroidAutoSettingsScreen
import com.myplayer.app.ui.screens.settings.studio.StudioAppearanceSubScreen
import com.myplayer.app.ui.screens.settings.studio.StudioBugReportDialog
import com.myplayer.app.ui.screens.settings.studio.StudioConnectionSettingsScreen
import com.myplayer.app.ui.screens.settings.studio.StudioContentSettingsScreen
import com.myplayer.app.ui.screens.settings.studio.StudioDiscordAdvancedSection
import com.myplayer.app.ui.screens.settings.studio.StudioHubCard
import com.myplayer.app.ui.screens.settings.studio.StudioHubRowItem
import com.myplayer.app.ui.screens.settings.studio.StudioLyricsSettingsScreen
import com.myplayer.app.ui.screens.settings.studio.StudioMultiSourceImportDialog
import com.myplayer.app.ui.screens.settings.studio.StudioPlaybackExtrasSection
import com.myplayer.app.ui.screens.settings.studio.StudioPrivacySettingsScreen
import com.myplayer.app.ui.screens.settings.studio.StudioQuickToggleRow
import com.myplayer.app.ui.screens.settings.studio.StudioRomanizationScreen
import com.myplayer.app.ui.screens.settings.studio.StudioScrobbleConfigSection
import com.myplayer.app.ui.screens.settings.studio.StudioSearchPill
import com.myplayer.app.ui.screens.settings.studio.StudioSectionHeader
import com.myplayer.app.ui.screens.settings.studio.StudioStorageSettingsScreen
import com.myplayer.app.ui.screens.settings.studio.StudioSubScreenScaffold
import com.myplayer.app.ui.screens.settings.studio.StudioUpdaterSummaryCard
import com.myplayer.app.ui.screens.settings.studio.LookAndFeelScreen
import com.myplayer.app.ui.screens.settings.studio.PlayerDesignGalleryScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi

private data class SettingsCategoryMeta(
    val key: String,
    val title: String,
    val summary: String,
    val icon: ImageVector
)

private data class SearchableSettingEntry(
    val categoryKey: String,
    val categoryTitle: String,
    val groupTitle: String,
    val title: String,
    val summary: String,
    val render: @Composable () -> Unit
)

private val SETTINGS_CATEGORY_LIST = listOf(
    SettingsCategoryMeta(
        key = "account",
        title = "Account & integrations",
        summary = "Display name, YouTube Music, Spotify, SyncPlay, DualBud and Wi-Fi Cast",
        icon = Icons.Filled.Person
    ),
    SettingsCategoryMeta(
        key = "history",
        title = "Listening history & Replay",
        summary = "Song History (last 15 days), Replay stats & milestones",
        icon = Icons.Filled.History
    ),
    SettingsCategoryMeta(
        key = "audio",
        title = "Sound and quality",
        summary = "Streaming quality, 15-band EQ, AutoEq (8,000+ headphones) & Audio FX Lab",
        icon = Icons.Filled.GraphicEq
    ),
    SettingsCategoryMeta(
        key = "playback",
        title = "Playback & SponsorBlock",
        summary = "Automix crossfade, autoplay recommendations, skip silence and SponsorBlock",
        icon = Icons.Filled.PlayCircle
    ),
    SettingsCategoryMeta(
        key = "lyrics",
        title = "Lyrics",
        summary = "Synced lyrics, shaders, word-by-word glow and script transliteration",
        icon = Icons.Filled.Lyrics
    ),
    SettingsCategoryMeta(
        key = "look",
        title = "Appearance",
        summary = "UI Style (Original / Crimson Light-Only), Light & Dark mode, OLED and colors",
        icon = Icons.Filled.Palette
    ),
    SettingsCategoryMeta(
        key = "player",
        title = "Player & Navigation",
        summary = "6 signature player styles, MyPlayer Glass vs Classic MiniPlayer and dock bar",
        icon = Icons.Filled.Album
    ),
    SettingsCategoryMeta(
        key = "motion",
        title = "Motion and feel",
        summary = "Smooth 120 FPS animations, transitions and interactive mood vibe-check",
        icon = Icons.Filled.Animation
    ),
    SettingsCategoryMeta(
        key = "library",
        title = "Home and Library",
        summary = "Speed dial, Daylist, Quick picks, Made for you mixes and playlist imports",
        icon = Icons.Filled.LibraryMusic
    ),
    SettingsCategoryMeta(
        key = "data",
        title = "Downloads and storage",
        summary = "Local music folders, phone audio scanner, download path and JSON backups",
        icon = Icons.Filled.Storage
    ),
    SettingsCategoryMeta(
        key = "support",
        title = "Help, Tour & Support",
        summary = "User Manual, Interactive Feature Tour, Buy Me a Coffee (UPI) & Bug Report",
        icon = Icons.AutoMirrored.Filled.MenuBook
    ),
    SettingsCategoryMeta(
        key = "about",
        title = "About",
        summary = "Updates, What's new in v${BuildConfig.VERSION_NAME}, official website & notifications",
        icon = Icons.Filled.Info
    )
)

private val SETTINGS_HOME_GROUPS = listOf(
    "You" to listOf("account", "history"),
    "Listening" to listOf("audio", "playback", "lyrics"),
    "Look and feel" to listOf("look", "player", "motion"),
    "Your music" to listOf("library", "data"),
    "App" to listOf("support", "about")
)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToDualBud: () -> Unit = {},
    onNavigateToSyncPlay: () -> Unit = {},
    onNavigateToAudioPlayback: (() -> Unit)? = null,
    myplayerState: MyPlayerUiStateHolder? = null,
    onNavigateToPlayerStyles: () -> Unit = {},
    onNavigateToMyPlayerAppearance: () -> Unit = {},
    onNavigateToMyPlayerAudioLab: () -> Unit = {},
    onNavigateToStemStudio: () -> Unit = {},
    onNavigateToRemoteNotifications: () -> Unit = {},
    bottomPadding: Dp = 120.dp,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        OpenTuneUiPrefs.load(context)
    }

    val isAutoplayEnabled by viewModel.isAutoplayEnabled.collectAsStateWithLifecycle()
    val downloadFolderUri by viewModel.downloadFolderUri.collectAsStateWithLifecycle()
    val localFolders by viewModel.localFolders.collectAsStateWithLifecycle()
    val localSongsCount by viewModel.localSongsCount.collectAsStateWithLifecycle()
    val isScanningLocal by viewModel.isScanningLocal.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val userEmail by com.myplayer.app.telemetry.MyPlayerTelemetry.userEmail.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val audioConfig by viewModel.audioConfig.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val favoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val playedHistory by viewModel.playedHistory.collectAsStateWithLifecycle()

    val isSpotifyLoggedIn by viewModel.isSpotifyLoggedIn.collectAsStateWithLifecycle()
    val spotifyUsername by viewModel.spotifyUsername.collectAsStateWithLifecycle()
    val isSpotifySyncing by viewModel.isSpotifySyncing.collectAsStateWithLifecycle()
    val spotifySyncMessage by viewModel.spotifySyncMessage.collectAsStateWithLifecycle()

    val isYouTubeLoggedIn by viewModel.isYouTubeLoggedIn.collectAsStateWithLifecycle()
    val youtubeUsername by viewModel.youtubeUsername.collectAsStateWithLifecycle()
    val isYouTubeSyncing by viewModel.isYouTubeSyncing.collectAsStateWithLifecycle()

    val zeroVolumeAutoPause by viewModel.zeroVolumeAutoPause.collectAsStateWithLifecycle()
    val resumeOnBtConnect by viewModel.resumeOnBluetoothConnect.collectAsStateWithLifecycle()
    val sleepFadeSec by viewModel.sleepTimerFadeSeconds.collectAsStateWithLifecycle()
    val sleepStopAfterSong by viewModel.sleepTimerStopAfterSong.collectAsStateWithLifecycle()
    val sleepScheduleEnabled by viewModel.sleepTimerScheduleEnabled.collectAsStateWithLifecycle()
    val sleepScheduleMode by viewModel.sleepTimerScheduleMode.collectAsStateWithLifecycle()
    val sleepScheduleTime by viewModel.sleepTimerScheduleTime.collectAsStateWithLifecycle()
    val sleepScheduleMinutes by viewModel.sleepTimerScheduleMinutes.collectAsStateWithLifecycle()
    var showSleepScheduleDialog by remember { mutableStateOf(false) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var openCategoryKey by rememberSaveable { mutableStateOf<String?>(null) }
    var activeStudioScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var accountCardExpanded by rememberSaveable { mutableStateOf(false) }
    var showMultiSourceImportDialog by remember { mutableStateOf(false) }
    var showBugReportDialog by remember { mutableStateOf(false) }

    val studioSettings by viewModel.studioSettings.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val activeAccountKey by viewModel.activeAccountKey.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val importSummary by viewModel.importSummary.collectAsStateWithLifecycle()
    val downloadedSongsSizeBytes by viewModel.downloadedSongsSizeBytes.collectAsStateWithLifecycle()
    val releaseChangelog by viewModel.releaseChangelog.collectAsStateWithLifecycle()
    val isLoadingChangelog by viewModel.isLoadingChangelog.collectAsStateWithLifecycle()
    val changelogError by viewModel.changelogError.collectAsStateWithLifecycle()
    var showSavedAccountsDialog by remember { mutableStateOf(false) }
    var showLogoutChoiceDialog by remember { mutableStateOf(false) }
    var showClearDownloadsConfirmDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestorePreview by remember { mutableStateOf<com.myplayer.app.data.backup.BackupPreview?>(null) }
    var isInspectingBackup by remember { mutableStateOf(false) }
    val systemDark = isSystemInDarkTheme()
    val applyStudioThemeMode: (StudioDarkMode, Boolean) -> Unit = { mode, pureBlack ->
        com.myplayer.app.data.preferences.StudioRuntimeBridge.applyDarkMode(context, mode, pureBlack)
        viewModel.updateStudioSettings {
            setDarkMode(mode)
            setPureBlack(pureBlack)
        }
        val targetDark = when (mode) {
            StudioDarkMode.AUTO -> systemDark
            StudioDarkMode.ON -> true
            StudioDarkMode.OFF -> false
        }
        if (!ThemeState.isCrimsonTheme) {
            ThemeState.setDark(targetDark)
        }
        myplayerState?.amoledBlack = pureBlack
        com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.amoledBlack = pureBlack
    }

    var showManualFolderDialog by remember { mutableStateOf(false) }
    var manualFolderPathInput by remember { mutableStateOf("/storage/emulated/0/Music") }
    var showDialogText by remember { mutableStateOf<String?>(null) }
    var isLoadingDialog by remember { mutableStateOf(false) }
    var showSpotifyDialog by remember { mutableStateOf(false) }
    var showYouTubeDialog by remember { mutableStateOf(false) }
    var youtubeDialogInitialTab by remember { mutableIntStateOf(0) }
    var showNameDialog by remember { mutableStateOf(false) }
    var editNameInput by remember { mutableStateOf("") }
    var showEmailDialog by remember { mutableStateOf(false) }
    var editEmailInput by remember { mutableStateOf("") }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var showUserManualDialog by remember { mutableStateOf(false) }
    var showDonateDialog by remember { mutableStateOf(false) }
    var showInteractiveTour by remember { mutableStateOf(false) }
    var showDualUiTour by remember { mutableStateOf(false) }
    var showAudioSettingsDialog by remember { mutableStateOf(false) }
    var showAudioPlaybackScreen by remember { mutableStateOf(false) }

    // OpenTune Feature Dialogs
    var showAutoEqDialog by remember { mutableStateOf(false) }
    var showSponsorBlockDialog by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var showMultiOutputStudioDialog by remember { mutableStateOf(false) }
    val multiOutputState by viewModel.audioOutputRouterManager.state.collectAsStateWithLifecycle()
    var showReplayDialog by remember { mutableStateOf(false) }
    var showAnalyticsDialog by remember { mutableStateOf(false) }
    var showDiscordRpcDialog by remember { mutableStateOf(false) }
    var showScrobbleDialog by remember { mutableStateOf(false) }
    val offlineModeEnabled by viewModel.smartDownloadManager.offlineModeEnabled.collectAsStateWithLifecycle()
    val smartDownloadsEnabled by viewModel.smartDownloadManager.smartDownloadsEnabled.collectAsStateWithLifecycle()
    val smartDownloadLimit by viewModel.smartDownloadManager.smartDownloadLimit.collectAsStateWithLifecycle()
    val discordRpcEnabled by viewModel.discordRpcManager.enabled.collectAsStateWithLifecycle()
    val discordRpcConnected by viewModel.discordRpcManager.connected.collectAsStateWithLifecycle()
    val lastFmEnabled by viewModel.scrobbleManager.lastFmEnabled.collectAsStateWithLifecycle()
    val listenBrainzEnabled by viewModel.scrobbleManager.listenBrainzEnabled.collectAsStateWithLifecycle()
    val pendingScrobbles by viewModel.scrobbleManager.pendingQueueCount.collectAsStateWithLifecycle()
    var showSongHistoryDialog by remember { mutableStateOf(false) }
    var showRecognizeDialog by remember { mutableStateOf(false) }

    val pendingCategory = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingSettingsCategory
    LaunchedEffect(pendingCategory) {
        val category = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeSettingsCategory()
        if (!category.isNullOrBlank()) {
            openCategoryKey = category
        }
    }

            // ── Update Theme/Bridge synchronously on any Studio Settings change ──
            BackHandler(enabled = activeStudioScreen != null || openCategoryKey != null) {
                when (activeStudioScreen) {
                    "player_design_gallery" -> activeStudioScreen = "look_and_feel"
                    "studio_ai_translation", "studio_romanization" -> activeStudioScreen = "studio_lyrics"
                    null -> openCategoryKey = null
                    else -> activeStudioScreen = null
                }
            }

    LaunchedEffect(spotifySyncMessage) {
        spotifySyncMessage?.let {
            showDialogText = it
            viewModel.clearSpotifySyncMessage()
        }
    }

    if (showInteractiveTour && myplayerState != null) {
        Dialog(
            onDismissRequest = { showInteractiveTour = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (ThemeState.isLiquidGlassTheme) {
                    LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
                }
                MyPlayerInteractiveFeatureTour(
                    myplayerState = myplayerState,
                    onApplyEqToEngine = { enabled, gains, preamp ->
                        MyPlayerAudioFxDspBridge.setEq(enabled, gains, preamp)
                    },
                    onFinishTour = {
                        myplayerState.completeFeatureTour()
                        showInteractiveTour = false
                    }
                )
            }
        }
    }

    if (showDualUiTour) {
        Dialog(
            onDismissRequest = { /* Strictly click-gated until walkthrough completes */ },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            )
        ) {
            DualUiInteractiveTourOverlay(
                onComplete = {
                    DualUiTourPrefs.markCompleted(context)
                    showDualUiTour = false
                }
            )
        }
    }

    if (showAudioPlaybackScreen) {
        com.myplayer.app.ui.settings.AudioAndPlaybackScreen(
            store = viewModel.audioPlaybackStore,
            featureManagers = viewModel.audioFeatureManagers,
            onBack = { showAudioPlaybackScreen = false },
            myplayerState = myplayerState
        )
        return
    }

    if (showMultiSourceImportDialog) {
        StudioMultiSourceImportDialog(
            onImportUrl = { url ->
                showMultiSourceImportDialog = false
                viewModel.importMultiSourcePlaylist(url)
            },
            onDismiss = { showMultiSourceImportDialog = false }
        )
    }

    if (showBugReportDialog) {
        val deviceSummary = "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        StudioBugReportDialog(
            appVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            deviceSummary = deviceSummary,
            onSendEmail = { category, notes ->
                showBugReportDialog = false
                sendEmail(
                    context = context,
                    recipient = DEVELOPER_EMAIL,
                    subject = "[MyPlayer $category] v${BuildConfig.VERSION_NAME} (vc${BuildConfig.VERSION_CODE})",
                    body = """
                        Hi Developer,

                        Category: $category
                        ${notes.ifBlank { "[Describe the issue here]" }}

                        --- Device Diagnostics ---
                        App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
                        Device: $deviceSummary
                    """.trimIndent()
                )
            },
            onCopyInfo = { text ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("MyPlayer Diagnostics", text))
                Toast.makeText(context, "Diagnostics copied", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showBugReportDialog = false }
        )
    }

    when (activeStudioScreen) {
        "look_and_feel" -> {
            LookAndFeelScreen(
                snapshot = studioSettings,
                onUpdate = { block -> viewModel.updateStudioSettings(block) },
                store = viewModel.studioSettingsStore,
                onApplyThemeMode = applyStudioThemeMode,
                onOpenPlayerDesignGallery = { activeStudioScreen = "player_design_gallery" },
                onBack = { activeStudioScreen = null }
            )
            return
        }
        "player_design_gallery" -> {
            val activeMpStyle = myplayerState?.playerStyle ?: runCatching {
                val raw = context.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE)
                    .getString("player_style", com.myplayer.app.ui.myplayer.PlayerStyleMode.RADIAL_MYPLAYER.name)
                com.myplayer.app.ui.myplayer.PlayerStyleMode.valueOf(raw ?: com.myplayer.app.ui.myplayer.PlayerStyleMode.RADIAL_MYPLAYER.name)
            }.getOrDefault(com.myplayer.app.ui.myplayer.PlayerStyleMode.RADIAL_MYPLAYER)
            PlayerDesignGalleryScreen(
                current = studioSettings.playerDesign,
                useStudioPlayerDesign = studioSettings.useStudioPlayerDesign,
                activeMyPlayerStyle = activeMpStyle,
                onApply = { design ->
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.applyStudioPlayerDesign(context, design)
                    viewModel.updateStudioSettings { selectStudioPlayerDesign(design) }
                    activeStudioScreen = "look_and_feel"
                },
                onSelectMyPlayerStyle = { style ->
                    myplayerState?.updatePlayerStyle(style) ?: runCatching {
                        context.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE)
                            .edit()
                            .putString("player_style", style.name)
                            .apply()
                    }
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.applyUseStudioPlayerDesign(context, false)
                    viewModel.updateStudioSettings { setUseStudioPlayerDesign(false) }
                    activeStudioScreen = "look_and_feel"
                },
                onBack = { activeStudioScreen = "look_and_feel" },
                sliderStyle = studioSettings.sliderStyle
            )
            return
        }
        "studio_appearance" -> {
            StudioAppearanceSubScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null }
            )
            return
        }
        "studio_content" -> {
            StudioContentSettingsScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null },
                onOpenPlaylistImport = { showMultiSourceImportDialog = true }
            )
            return
        }
        "studio_lyrics" -> {
            StudioLyricsSettingsScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null },
                onOpenAiTranslation = { activeStudioScreen = "studio_ai_translation" },
                onOpenRomanization = { activeStudioScreen = "studio_romanization" }
            )
            return
        }
        "studio_ai_translation" -> {
            StudioAiTranslationScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = "studio_lyrics" }
            )
            return
        }
        "studio_romanization" -> {
            StudioRomanizationScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = "studio_lyrics" }
            )
            return
        }
        "studio_android_auto" -> {
            val playlistOptions = remember(allPlaylists) {
                listOf("auto" to "Auto (Last used)", "liked" to "Liked Songs") +
                    allPlaylists.map { it.id.toString() to it.name }
            }
            StudioAndroidAutoSettingsScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null },
                availablePlaylists = playlistOptions
            )
            return
        }
        "studio_connection" -> {
            StudioConnectionSettingsScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null }
            )
            return
        }
        "studio_privacy" -> {
            StudioPrivacySettingsScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null },
                onClearListenHistory = {
                    viewModel.clearPlayedHistory()
                    Toast.makeText(context, "Listening history cleared", Toast.LENGTH_SHORT).show()
                },
                onClearSearchHistory = {
                    viewModel.clearSearchHistory()
                    Toast.makeText(context, "Search history cleared", Toast.LENGTH_SHORT).show()
                }
            )
            return
        }
        "studio_storage" -> {
            StudioStorageSettingsScreen(
                snapshot = studioSettings,
                store = viewModel.studioSettingsStore,
                onBack = { activeStudioScreen = null }
            )
            return
        }
        "updater" -> {
            var betaFlag by remember { mutableStateOf(viewModel.updateChecker.includeBetaReleases) }
            val expandedTags = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
            LaunchedEffect(Unit) {
                viewModel.fetchReleaseChangelog()
            }
            StudioSubScreenScaffold(
                title = "Updater",
                onBack = { activeStudioScreen = null }
            ) {
                item(key = "updater_summary") {
                    StudioUpdaterSummaryCard(
                        currentVersion = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                        autoCheck = studioSettings.autoCheckUpdates,
                        notificationsEnabled = studioSettings.updateNotificationsEnabled,
                        betaEnabled = betaFlag,
                        onAutoCheckChange = { enabled ->
                            viewModel.updateStudioSettings { setAutoCheckUpdates(enabled) }
                        },
                        onNotificationsChange = { enabled ->
                            viewModel.updateStudioSettings { setUpdateNotificationsEnabled(enabled) }
                        },
                        onBetaChange = { enabled ->
                            betaFlag = enabled
                            viewModel.updateChecker.includeBetaReleases = enabled
                        },
                        onCheckNow = { viewModel.checkForUpdates() }
                    )
                }
                item(key = "updater_changelog_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp, end = 4.dp)
                    ) {
                        Text(
                            text = "Release changelog",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { viewModel.fetchReleaseChangelog() },
                            enabled = !isLoadingChangelog
                        ) {
                            Text("Refresh")
                        }
                    }
                }
                if (isLoadingChangelog && releaseChangelog.isEmpty()) {
                    item(key = "updater_changelog_loading") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Loading releases from GitHub...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (!changelogError.isNullOrBlank() && releaseChangelog.isEmpty()) {
                    item(key = "updater_changelog_error") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = changelogError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                OutlinedButton(onClick = { viewModel.fetchReleaseChangelog() }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                } else {
                    items(releaseChangelog, key = { it.tagName.ifBlank { it.name } }) { entry ->
                        val key = entry.tagName.ifBlank { entry.name }
                        val isExpanded = expandedTags[key] == true
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedTags[key] = !isExpanded }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = entry.name.ifBlank { entry.tagName },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (entry.isPrerelease) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                                ) {
                                                    Text(
                                                        text = "Beta",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = listOf(entry.tagName, entry.publishedAt)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) {
                                            Icons.Rounded.KeyboardArrowUp
                                        } else {
                                            Icons.Rounded.KeyboardArrowDown
                                        },
                                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AnimatedVisibility(visible = isExpanded) {
                                    Column {
                                        Spacer(Modifier.height(10.dp))
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = entry.body.ifBlank { "No release notes provided." },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return
        }
    }

    if (showAudioSettingsDialog) {
        com.myplayer.app.ui.settings.AudioPlaybackSettingsDialog(
            config = audioConfig,
            onDismiss = { showAudioSettingsDialog = false },
            onWifiQualityChange = { viewModel.updateWifiQuality(it) },
            onMobileQualityChange = { viewModel.updateMobileQuality(it) },
            onClarityChange = { viewModel.updateClarityPreset(it) },
            onDolbyToggle = { enabled, width -> viewModel.updateTrueDolby(enabled, width) },
            onLoudnessToggle = { enabled, gain -> viewModel.updateLoudness(enabled, gain) },
            onSkipSilenceToggle = { viewModel.updateSkipSilence(it) }
        )
    }

    if (showAutoEqDialog) {
        OpenTuneAutoEqDialog(
            autoEqManager = viewModel.autoEqManager,
            onApplied = { model ->
                val msg = if (model == "None") "AutoEq headphone profile reset."
                else "Applied AutoEq curve for $model!"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAutoEqDialog = false }
        )
    }

    if (showSponsorBlockDialog) {
        OpenTuneSponsorBlockDialog(
            sponsorBlockManager = viewModel.sponsorBlockManager,
            onDismiss = { showSponsorBlockDialog = false }
        )
    }

    if (showCastDialog) {
        val castSong by viewModel.musicController.currentSong.collectAsStateWithLifecycle()
        val castOnlineSong by viewModel.musicController.currentOnlineSong.collectAsStateWithLifecycle()
        OpenTuneCastDialog(
            localCastManager = viewModel.localCastManager,
            currentSong = castSong,
            currentOnlineSong = castOnlineSong,
            onDismiss = { showCastDialog = false }
        )
    }

    if (showMultiOutputStudioDialog && com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
        OpenTuneMultiOutputStudioDialog(
            routerManager = viewModel.audioOutputRouterManager,
            onOpenDlnaCast = { showCastDialog = true },
            onDismiss = { showMultiOutputStudioDialog = false }
        )
    }

    if (showReplayDialog) {
        OpenTuneReplayDialog(
            mostPlayed = mostPlayed,
            favoriteSongs = favoriteSongs,
            downloadedSongs = downloadedSongs,
            onPlaySong = { viewModel.playSong(it) },
            onDismiss = { showReplayDialog = false }
        )
    }

    if (showAnalyticsDialog) {
        ListeningAnalyticsDialog(
            analyticsStore = viewModel.listeningAnalyticsStore,
            userName = userName,
            onDismiss = { showAnalyticsDialog = false }
        )
    }

    if (showDiscordRpcDialog) {
        DiscordRpcSettingsDialog(
            discordRpcManager = viewModel.discordRpcManager,
            onDismiss = { showDiscordRpcDialog = false }
        )
    }

    if (showScrobbleDialog) {
        ScrobblingSettingsDialog(
            scrobbleManager = viewModel.scrobbleManager,
            onDismiss = { showScrobbleDialog = false }
        )
    }

    if (showSongHistoryDialog) {
        SongHistoryDialog(
            playedHistory = playedHistory,
            onPlaySong = { viewModel.playHistorySong(it) },
            onDeleteSong = { viewModel.deletePlayedHistoryItem(it) },
            onClearHistory = { viewModel.clearPlayedHistory() },
            onDismiss = { showSongHistoryDialog = false }
        )
    }

    if (com.myplayer.app.BuildConfig.DEBUG && showRecognizeDialog) {
        OpenTuneRecognizeDialog(
            shazamRecognizer = viewModel.shazamRecognizer,
            onPlayMatchedSong = { title, artist, coverUrl ->
                Toast.makeText(context, "Playing: $title — $artist", Toast.LENGTH_SHORT).show()
                viewModel.playRecognizedSong(title, artist, coverUrl)
            },
            onDismiss = { showRecognizeDialog = false }
        )
    }

    if (showWhatsNewDialog) {
        WhatsNewDialog(onDismiss = { showWhatsNewDialog = false })
    }

    if (showUserManualDialog) {
        UserManualDialog(
            onDismiss = { showUserManualDialog = false },
            onNavigateToPlayerStyles = onNavigateToPlayerStyles,
            onNavigateToAudioPlayback = {
                if (onNavigateToAudioPlayback != null) {
                    onNavigateToAudioPlayback()
                } else {
                    showAudioPlaybackScreen = true
                }
            },
            onNavigateToAudioLab = onNavigateToMyPlayerAudioLab,
            onNavigateToDualBud = onNavigateToDualBud,
            onNavigateToSyncPlay = onNavigateToSyncPlay,
            onConnectSpotify = { showSpotifyDialog = true },
            onConnectYouTube = { showYouTubeDialog = true }
        )
    }

    if (showSpotifyDialog) {
        SpotifyLoginDialog(
            spotifyManager = viewModel.spotifyManager,
            onDismiss = { showSpotifyDialog = false },
            onLoginSuccess = { user ->
                showDialogText = "Connected to Spotify as $user! Taste profile synced into AI recommendations."
            }
        )
    }

    if (showYouTubeDialog) {
        YouTubeLoginDialog(
            youtubeManager = viewModel.youtubeManager,
            initialTab = youtubeDialogInitialTab,
            onDismiss = { showYouTubeDialog = false },
            onLoginSuccess = { info ->
                showDialogText = if (youtubeDialogInitialTab == 1) {
                    "Imported YouTube playlist: $info!"
                } else {
                    "YouTube Music connected ($info)! Playlists & personalized recommendations are syncing to your Library."
                }
            }
        )
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportBackup(it) }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isInspectingBackup = true
                val preview = viewModel.inspectBackup(uri)
                isInspectingBackup = false
                if (preview != null) {
                    pendingRestoreUri = uri
                    pendingRestorePreview = preview
                } else {
                    Toast.makeText(context, "Could not read backup preview", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val playlistFileImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val displayName = DocumentFile.fromSingleUri(context, uri)?.name
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "playlist.m3u"
            viewModel.importPlaylistFile(context, uri, displayName)
        }
    }

    val localMusicFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val folderName = DocumentFile.fromTreeUri(context, uri)?.name
                ?: uri.lastPathSegment?.substringAfterLast(':')
                ?: "Local Music"
            viewModel.addLocalMusicFolder(uri.toString(), folderName)
        }
    }

    val customDownloadFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setDownloadFolder(uri.toString())
            showDialogText = "Download folder updated! New offline & MP3/M4A files will be saved here."
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.rescanLocalMusic()
        } else {
            Toast.makeText(context, "Audio permission is required to scan local songs", Toast.LENGTH_SHORT).show()
        }
    }

    val pendingSettingsAction = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingSettingsAction
    LaunchedEffect(pendingSettingsAction) {
        when (com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeSettingsAction()) {
            "YOUTUBE_LOGIN" -> {
                youtubeDialogInitialTab = 0
                showYouTubeDialog = true
            }
            "YOUTUBE_IMPORT" -> {
                youtubeDialogInitialTab = 1
                showYouTubeDialog = true
            }
            "SPOTIFY_LOGIN" -> showSpotifyDialog = true
            "CAST" -> showCastDialog = true
            "HISTORY" -> showSongHistoryDialog = true
            "REPLAY" -> showReplayDialog = true
            "RECOGNIZE" -> showRecognizeDialog = true
            "SPONSORBLOCK" -> showSponsorBlockDialog = true
            "AUTOEQ_DIALOG" -> showAutoEqDialog = true
            "AUDIO_QUICK_DIALOG" -> showAudioSettingsDialog = true
            "MANUAL" -> showUserManualDialog = true
            "FEATURE_TOUR" -> showInteractiveTour = true
            "DONATE" -> showDonateDialog = true
            "UPDATE" -> viewModel.checkForUpdates()
            "SCAN" -> if (!isScanningLocal) {
                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    android.Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    android.Manifest.permission.READ_EXTERNAL_STORAGE
                }
                audioPermissionLauncher.launch(perm)
            }
            "MANUAL_FOLDER" -> showManualFolderDialog = true
            "EDIT_NAME" -> {
                editNameInput = userName
                showNameDialog = true
            }
            "EDIT_EMAIL" -> {
                editEmailInput = userEmail.orEmpty()
                showEmailDialog = true
            }
        }
    }

    if (showManualFolderDialog) {
        AlertDialog(
            onDismissRequest = { showManualFolderDialog = false },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Set Local Music Folder Path", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter the folder path on your device containing your local MP3 / M4A / FLAC / WAV songs, or use 'Open System Folder Picker' to browse:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = manualFolderPathInput,
                        onValueChange = { manualFolderPathInput = it },
                        singleLine = true,
                        label = { Text("Local Folder Path") },
                        placeholder = { Text("/storage/emulated/0/Music") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            showManualFolderDialog = false
                            localMusicFolderLauncher.launch(null)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open System Folder Picker")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = manualFolderPathInput.trim()
                        if (cleaned.isNotBlank()) {
                            val name = cleaned.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { "Local Music" }
                            viewModel.addLocalMusicFolder(cleaned, name)
                            showManualFolderDialog = false
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save & Scan Path", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualFolderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LaunchedEffect(backupState) {
        when (val state = backupState) {
            is BackupRestoreState.Loading -> {
                isLoadingDialog = true
                showDialogText = state.progress ?: "Creating backup file..."
            }
            is BackupRestoreState.Success -> {
                isLoadingDialog = false
                showDialogText = state.message
            }
            is BackupRestoreState.Error -> {
                isLoadingDialog = false
                showDialogText = "Error: ${state.error}"
            }
            BackupRestoreState.Idle -> {}
        }
    }

    LaunchedEffect(restoreState) {
        when (val state = restoreState) {
            is BackupRestoreState.Loading -> {
                isLoadingDialog = true
                showDialogText = state.progress ?: "Restoring database & downloads..."
            }
            is BackupRestoreState.Success -> {
                isLoadingDialog = false
                showDialogText = state.message
            }
            is BackupRestoreState.Error -> {
                isLoadingDialog = false
                showDialogText = "Error: ${state.error}"
            }
            BackupRestoreState.Idle -> {}
        }
    }

    if (showSleepScheduleDialog) {
        var schedEnabled by remember(sleepScheduleEnabled) { mutableStateOf(sleepScheduleEnabled) }
        var schedMode by remember(sleepScheduleMode) { mutableStateOf(sleepScheduleMode) }
        var schedTime by remember(sleepScheduleTime) { mutableStateOf(sleepScheduleTime) }
        var schedMins by remember(sleepScheduleMinutes) { mutableIntStateOf(sleepScheduleMinutes) }
        var schedFade by remember(sleepFadeSec) { mutableIntStateOf(sleepFadeSec) }
        var schedStopAfter by remember(sleepStopAfterSong) { mutableStateOf(sleepStopAfterSong) }

        AlertDialog(
            onDismissRequest = { showSleepScheduleDialog = false },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Sleep Timer & Schedule", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OpenTuneToggleRow(
                        title = "Scheduled Auto Sleep Timer",
                        summary = "Arms automatically when playback starts during bedtime window",
                        icon = Icons.Filled.Timer,
                        checked = schedEnabled,
                        onChange = { schedEnabled = it }
                    )
                    Text("Repeat Days", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("daily" to "Daily", "weekdays" to "Weekdays", "weekends" to "Weekends").forEach { (id, label) ->
                            val selected = schedMode == id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f).clickable { schedMode = id }
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                    Text("Bedtime Start", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("21:30", "22:30", "23:30", "00:00").forEach { t ->
                            val selected = schedTime == t
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f).clickable { schedTime = t }
                            ) {
                                Text(
                                    text = t,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                    Text("Duration & Fade-Out", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 30, 45, 60).forEach { mins ->
                            val selected = schedMins == mins
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f).clickable { schedMins = mins }
                            ) {
                                Text(
                                    text = "${mins}m",
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "No fade", 30 to "30s", 45 to "45s", 60 to "60s").forEach { (sec, label) ->
                            val selected = schedFade == sec
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f).clickable { schedFade = sec }
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                    OpenTuneToggleRow(
                        title = "Stop after current song finishes",
                        summary = "Finishes playing track instead of cutting mid-chorus",
                        icon = Icons.Filled.PlayArrow,
                        checked = schedStopAfter,
                        onChange = { schedStopAfter = it }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setSleepTimerFadeSeconds(schedFade)
                        viewModel.setSleepTimerStopAfterSong(schedStopAfter)
                        viewModel.updateSleepTimerSchedule(schedEnabled, schedMode, schedTime, schedMins)
                        showSleepScheduleDialog = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showSleepScheduleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDonateDialog) {
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { showDonateDialog = false },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    Icons.Filled.LocalCafe,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    "Buy Me a Coffee",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "MyPlayer is 100% free and open with zero ads. If you enjoy using the app, consider supporting its development with a small contribution!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "UPI ID (GPay / PhonePe / Paytm)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    DEVELOPER_UPI_ID,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(DEVELOPER_UPI_ID))
                                Toast.makeText(context, "UPI ID copied: $DEVELOPER_UPI_ID", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = "Copy UPI ID",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val upiUri = Uri.parse("upi://pay?pa=$DEVELOPER_UPI_ID&pn=Ashutosh%20Gupta&cu=INR&tn=Support%20MyPlayer")
                        val upiIntent = Intent(Intent.ACTION_VIEW, upiUri)
                        try {
                            context.startActivity(Intent.createChooser(upiIntent, "Pay with UPI"))
                        } catch (_: Exception) {
                            clipboard.setText(AnnotatedString(DEVELOPER_UPI_ID))
                            Toast.makeText(context, "No UPI app found. UPI ID copied to clipboard!", Toast.LENGTH_LONG).show()
                        }
                        showDonateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Pay with UPI (GPay)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDonateDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
            title = { Text("Set Display Name", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column {
                    Text("Enter your name to show on the Home Screen:", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = editNameInput,
                        onValueChange = { editNameInput = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Your Name", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editNameInput.isNotBlank()) {
                            val trimmed = editNameInput.trim()
                            viewModel.setUserName(trimmed)
                            myplayerState?.completeOnboarding(trimmed, myplayerState.pickedArtists)
                            com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                                name = trimmed,
                                email = userEmail
                            )
                        }
                        showNameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNameDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showEmailDialog) {
        val isEmailValid = com.myplayer.app.telemetry.MyPlayerTelemetry.isValidEmail(editEmailInput)
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
            title = { Text("Account Email", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column {
                    Text(
                        "Add your email address for bug support & feedback (never spam):",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = editEmailInput,
                        onValueChange = { editEmailInput = it },
                        singleLine = true,
                        isError = editEmailInput.isNotBlank() && !isEmailValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            errorBorderColor = MaterialTheme.colorScheme.error,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("you@example.com", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) },
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (editEmailInput.isNotBlank() && !isEmailValid) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Please enter a valid email address",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = isEmailValid,
                    onClick = {
                        com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                            name = userName.ifBlank { myplayerState?.username },
                            email = editEmailInput
                        )
                        Toast.makeText(context, "Email saved", Toast.LENGTH_SHORT).show()
                        showEmailDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmailDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDialogText != null) {
        AlertDialog(
            onDismissRequest = {
                if (!isLoadingDialog) {
                    showDialogText = null
                    viewModel.resetStates()
                }
            },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(if (isLoadingDialog) "Please Wait" else "MyPlayer Status", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLoadingDialog) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(16.dp))
                    }
                    Text(showDialogText!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                if (!isLoadingDialog) {
                    TextButton(
                        onClick = {
                            showDialogText = null
                            viewModel.resetStates()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    when (val state = updateState) {
        ManualUpdateState.Idle -> {}
        ManualUpdateState.Checking -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Checking for Updates", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(16.dp))
                        Text("Connecting to GitHub...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = {}
            )
        }
        is ManualUpdateState.Available -> {
            MyPlayerInAppUpdateSheet(
                updateInfo = state.updateInfo,
                inAppUpdateManager = viewModel.inAppUpdateManager,
                userName = userName,
                onSnooze24h = {
                    viewModel.updateChecker.snoozeUpdateFor24Hours(state.updateInfo.updateKey)
                    viewModel.resetUpdateState()
                },
                onDismiss = { viewModel.resetUpdateState() }
            )
        }
        ManualUpdateState.UpToDate -> {
            AlertDialog(
                onDismissRequest = { viewModel.resetUpdateState() },
                containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Up to Date", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "You're using the latest version of MyPlayer (v${BuildConfig.VERSION_NAME}).",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.resetUpdateState() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        is ManualUpdateState.NoInternet -> {
            AlertDialog(
                onDismissRequest = { viewModel.resetUpdateState() },
                containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(24.dp),
                icon = {
                    Icon(
                        Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = { Text("No Internet Connection", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                text = { Text(state.message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.resetUpdateState() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        is ManualUpdateState.Error -> {
            AlertDialog(
                onDismissRequest = { viewModel.resetUpdateState() },
                containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Update Check", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                text = { Text(state.message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.resetUpdateState() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }

    val openAudioPlaybackAction: () -> Unit = {
        if (onNavigateToAudioPlayback != null) {
            onNavigateToAudioPlayback()
        } else {
            showAudioPlaybackScreen = true
        }
    }

    // Build all searchable setting entries across every category
    val allEntries: List<SearchableSettingEntry> = listOfNotNull(
        // 1. Account & integrations
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Profile",
            title = "Display Name",
            summary = userName.ifBlank { "Tap to set your name for Home greeting & Speed dial" },
            render = {
                OpenTuneNavRow(
                    title = "Display Name",
                    summary = userName.ifBlank { "Tap to set your name" },
                    icon = Icons.Filled.Person,
                    onClick = {
                        editNameInput = userName
                        showNameDialog = true
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Profile",
            title = "Email Address",
            summary = userEmail?.takeIf { it.isNotBlank() } ?: "Not set — tap to add email for feedback & bug help",
            render = {
                OpenTuneNavRow(
                    title = "Email Address",
                    summary = userEmail?.takeIf { it.isNotBlank() } ?: "Not set — tap to add email",
                    icon = Icons.Filled.Email,
                    dot = userEmail.isNullOrBlank(),
                    onClick = {
                        editEmailInput = userEmail.orEmpty()
                        showEmailDialog = true
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "YouTube Music",
            title = if (isYouTubeLoggedIn) "YouTube Music Connected ($youtubeUsername)" else "Sign in to YouTube Music",
            summary = "Sync your playlists, liked songs and personalized AI recommendations",
            render = {
                if (!isYouTubeLoggedIn) {
                    OpenTuneNavRow(
                        title = "Sign in to YouTube Music",
                        summary = "Sync your playlists, liked songs and personalized recommendations",
                        icon = Icons.Filled.PlayCircleFilled,
                        onClick = {
                            youtubeDialogInitialTab = 0
                            showYouTubeDialog = true
                        }
                    )
                } else {
                    Column {
                        OpenTuneNavRow(
                            title = "YouTube Music ($youtubeUsername)",
                            summary = if (isYouTubeSyncing) "Syncing YouTube Music..." else "Tap to sync playlists & AI taste now",
                            icon = Icons.Filled.CheckCircle,
                            dot = true,
                            onClick = { if (!isYouTubeSyncing) viewModel.syncYouTube() }
                        )
                        OpenTuneRowDivider()
                        OpenTuneNavRow(
                            title = "Import YouTube Playlist by Link",
                            summary = "Paste any YouTube or YouTube Music playlist URL",
                            icon = Icons.Filled.PlaylistAdd,
                            onClick = {
                                youtubeDialogInitialTab = 1
                                showYouTubeDialog = true
                            }
                        )
                        OpenTuneRowDivider()
                        OpenTuneNavRow(
                            title = "Disconnect YouTube Music",
                            summary = "Choose to keep or clear synced library data",
                            icon = Icons.Filled.Delete,
                            onClick = { showLogoutChoiceDialog = true }
                        )
                    }
                }
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Connected services",
            title = if (isSpotifyLoggedIn) "Spotify Connected (@$spotifyUsername)" else "Connect Spotify",
            summary = "Import your Spotify top tracks, playlists and taste profile",
            render = {
                if (!isSpotifyLoggedIn) {
                    OpenTuneNavRow(
                        title = "Connect Spotify",
                        summary = "Import your Spotify top tracks, playlists & taste profile",
                        icon = Icons.Filled.MusicNote,
                        onClick = { showSpotifyDialog = true }
                    )
                } else {
                    Column {
                        OpenTuneNavRow(
                            title = "Spotify (@$spotifyUsername)",
                            summary = if (isSpotifySyncing) "Syncing Spotify Library..." else "Tap to refresh Spotify playlists & AI recommendations",
                            icon = Icons.Filled.CheckCircle,
                            dot = true,
                            onClick = { if (!isSpotifySyncing) viewModel.syncSpotify() }
                        )
                        OpenTuneRowDivider()
                        OpenTuneNavRow(
                            title = "Disconnect Spotify",
                            summary = "Clear Spotify session cookies and tokens",
                            icon = Icons.Filled.Delete,
                            onClick = {
                                viewModel.logoutSpotify()
                                showDialogText = "Disconnected from Spotify."
                            }
                        )
                    }
                }
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Listen together & multi-device",
            title = "Listen Together & SyncPlay",
            summary = "Share a room code (Nostr) or sync over local Wi-Fi with friends",
            render = {
                OpenTuneNavRow(
                    title = "Listen Together & SyncPlay",
                    summary = "Online room codes (Nostr) & local Wi-Fi synchronized listening",
                    icon = Icons.Filled.GroupWork,
                    onClick = onNavigateToSyncPlay
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Listen together & multi-device",
            title = "Dual Bud Mode",
            summary = "Play two independent songs simultaneously in left & right earbuds",
            render = {
                OpenTuneNavRow(
                    title = "Dual Bud Mode",
                    summary = "Play two independent songs simultaneously in left & right earbuds",
                    icon = Icons.Filled.Headphones,
                    onClick = onNavigateToDualBud
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Listen together & multi-device",
            title = "Cast to Wi-Fi Speakers & TVs (DLNA)",
            summary = "Stream audio to DLNA / UPnP network speakers and Smart TVs",
            render = {
                OpenTuneNavRow(
                    title = "Cast to Wi-Fi Speakers & TVs",
                    summary = "Discover DLNA / UPnP speakers on your local Wi-Fi",
                    icon = Icons.Filled.Cast,
                    onClick = { showCastDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Social & Scrobbling",
            title = "Discord Rich Presence (RPC)",
            summary = "Show live Listening to [Song] on MyPlayer status on Discord",
            render = {
                OpenTuneNavRow(
                    title = "Discord Rich Presence (RPC)",
                    summary = when {
                        discordRpcConnected -> "Connected • Showing live track on Discord"
                        discordRpcEnabled -> "Enabled • Tap to manage Discord token"
                        else -> "Show live Listening status on your Discord profile"
                    },
                    icon = Icons.Filled.GroupWork,
                    onClick = { showDiscordRpcDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "account",
            categoryTitle = "Account & integrations",
            groupTitle = "Social & Scrobbling",
            title = "Last.fm & ListenBrainz Scrobbling",
            summary = "Auto-scrobble plays to Last.fm and ListenBrainz with offline retry queue",
            render = {
                val activeServices = buildList {
                    if (lastFmEnabled) add("Last.fm")
                    if (listenBrainzEnabled) add("ListenBrainz")
                }
                OpenTuneNavRow(
                    title = "Last.fm & ListenBrainz Scrobbling",
                    summary = if (activeServices.isNotEmpty()) {
                        "Active: ${activeServices.joinToString(" + ")}" + if (pendingScrobbles > 0) " • $pendingScrobbles queued" else ""
                    } else {
                        "Connect Last.fm or ListenBrainz (with offline scrobble queue)"
                    },
                    icon = Icons.Filled.Sync,
                    onClick = { showScrobbleDialog = true }
                )
            }
        ),

        // 2. Listening history & Replay
        SearchableSettingEntry(
            categoryKey = "history",
            categoryTitle = "Listening history & Replay",
            groupTitle = "Listening history",
            title = "Song History",
            summary = "Songs played in the last 15 days (${playedHistory.size})",
            render = {
                OpenTuneNavRow(
                    title = "Song History",
                    summary = if (playedHistory.isEmpty()) "No songs played in the last 15 days" else "${playedHistory.size} songs played in the last 15 days",
                    icon = Icons.Filled.History,
                    onClick = { showSongHistoryDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "history",
            categoryTitle = "Listening history & Replay",
            groupTitle = "Your year & stats",
            title = "Replay & Wrapped",
            summary = "Weekly, monthly, yearly and all-time top songs, artists & minutes",
            render = {
                OpenTuneNavRow(
                    title = "Replay & Wrapped",
                    summary = "Weekly, monthly, yearly and all-time listening milestones",
                    icon = Icons.Filled.History,
                    onClick = { showReplayDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "history",
            categoryTitle = "Listening history & Replay",
            groupTitle = "Your year & stats",
            title = "Listening Analytics, Clock & Receipt",
            summary = "24-hour Listening Clock, streaks, top tracks/artists & shareable Listening Receipt PNG",
            render = {
                OpenTuneNavRow(
                    title = "Listening Analytics & Receipt",
                    summary = "24-hour Listening Clock, streaks & shareable Receipt PNG",
                    icon = Icons.Filled.Celebration,
                    onClick = { showAnalyticsDialog = true }
                )
            }
        ),
        if (com.myplayer.app.BuildConfig.DEBUG) SearchableSettingEntry(
            categoryKey = "history",
            categoryTitle = "Listening history & Replay",
            groupTitle = "Discovery tools",
            title = "What's this song? (Shazam Recognizer)",
            summary = "Identify any song playing around you using microphone fingerprinting",
            render = {
                OpenTuneNavRow(
                    title = "What's this song? (Recognize)",
                    summary = "Hold your phone up to identify music playing nearby",
                    icon = Icons.Filled.Mic,
                    onClick = { showRecognizeDialog = true }
                )
            }
        ) else null,

        // 3. Sound and quality
        SearchableSettingEntry(
            categoryKey = "audio",
            categoryTitle = "Sound and quality",
            groupTitle = "Equalizer & headphone correction",
            title = "Headphone correction (AutoEq)",
            summary = "Active: ${OpenTuneUiPrefs.activeAutoEqModel} • 8,000+ measured headphone profiles",
            render = {
                OpenTuneNavRow(
                    title = "Headphone correction (AutoEq)",
                    summary = "Measured neutral frequency correction for 8,000+ headphones",
                    value = OpenTuneUiPrefs.activeAutoEqModel,
                    icon = Icons.Filled.Headphones,
                    onClick = { showAutoEqDialog = true }
                )
            }
        ),
        if (com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) SearchableSettingEntry(
            categoryKey = "audio",
            categoryTitle = "Sound and quality",
            groupTitle = "Equalizer & headphone correction",
            title = "Separate App Sound & Audio Output Router (Earbuds / Speaker / Reels)",
            summary = "Route MyPlayer to Speaker or Earbuds while playing Instagram Reels or Movies simultaneously",
            render = {
                OpenTuneNavRow(
                    title = "Separate App Sound & Output Router",
                    summary = "${multiOutputState.activeRouteSummary} • Vol ${(multiOutputState.independentAppVolume * 100).toInt()}%",
                    icon = Icons.Filled.Speaker,
                    onClick = { showMultiOutputStudioDialog = true }
                )
            }
        ) else null,
        SearchableSettingEntry(
            categoryKey = "audio",
            categoryTitle = "Sound and quality",
            groupTitle = "Equalizer & headphone correction",
            title = "Equalizer & Streaming Quality Hub",
            summary = "15-band Equalizer, 7 Quality Tiers, Lossless & Bit-Perfect USB DAC",
            render = {
                OpenTuneNavRow(
                    title = "Audio & Streaming Output",
                    summary = "15-Band Equalizer, 7 Quality Tiers, Lossless & Bit-Perfect USB DAC",
                    icon = Icons.Filled.GraphicEq,
                    onClick = openAudioPlaybackAction
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "audio",
            categoryTitle = "Sound and quality",
            groupTitle = "Equalizer & headphone correction",
            title = "Studio Audio FX Lab & 10-Band ISO EQ",
            summary = "Apple Crossfade, Reverb, 3D Spatial Audio, Loudness Boost, Speed & Pitch",
            render = {
                OpenTuneNavRow(
                    title = "Studio Audio FX Lab",
                    summary = "Apple Crossfade, Reverb, 3D Spatial, Loudness Boost, Speed & Pitch",
                    icon = Icons.Filled.Tune,
                    onClick = onNavigateToMyPlayerAudioLab
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "audio",
            categoryTitle = "Sound and quality",
            groupTitle = "AI 4-Stem Separation",
            title = "AI 4-Stem Studio (On-Device)",
            summary = "Isolate Vocals, Drums, Bass & Background Music offline on your phone",
            render = {
                OpenTuneNavRow(
                    title = "AI 4-Stem Studio (On-Device)",
                    summary = "Separate Vocals, Drums, Bass & Music offline • Karaoke & Acapella",
                    icon = Icons.Filled.AutoAwesome,
                    onClick = onNavigateToStemStudio
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "audio",
            categoryTitle = "Sound and quality",
            groupTitle = "Quick streaming quality",
            title = "Wi-Fi & Mobile Streaming Dialog",
            summary = "Wi-Fi: ${audioConfig.wifiQuality.name} • Mobile: ${audioConfig.mobileQuality.name} • Clarity: ${audioConfig.clarityPreset.name}",
            render = {
                OpenTuneNavRow(
                    title = "Quick Streaming & Clarity Dialog",
                    summary = "Wi-Fi: ${audioConfig.wifiQuality.name} • Mobile: ${audioConfig.mobileQuality.name}",
                    icon = Icons.Filled.Equalizer,
                    onClick = { showAudioSettingsDialog = true }
                )
            }
        ),

        // 4. Playback & SponsorBlock
        SearchableSettingEntry(
            categoryKey = "playback",
            categoryTitle = "Playback & SponsorBlock",
            groupTitle = "Autoplay & queue",
            title = "Autoplay similar songs",
            summary = "Automatically play AI-recommended songs when the queue ends",
            render = {
                OpenTuneToggleRow(
                    title = "Autoplay similar songs",
                    summary = "Automatically play similar songs when the queue ends",
                    icon = Icons.Filled.AutoAwesome,
                    checked = isAutoplayEnabled,
                    onChange = { viewModel.setAutoplayEnabled(it) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "playback",
            categoryTitle = "Playback & SponsorBlock",
            groupTitle = "Between songs",
            title = "Skip silence",
            summary = "Trim dead air at the start and end of tracks",
            render = {
                OpenTuneToggleRow(
                    title = "Skip silence",
                    summary = "Automatically skip silent gaps in audio tracks",
                    icon = Icons.Filled.FastForward,
                    checked = audioConfig.skipSilence,
                    onChange = { viewModel.updateSkipSilence(it) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "playback",
            categoryTitle = "Playback & SponsorBlock",
            groupTitle = "Smart playback essentials",
            title = "Zero-Volume Auto-Pause & Resume",
            summary = "Auto-pause when media volume hits 0 and resume cleanly when turned back up",
            render = {
                OpenTuneToggleRow(
                    title = "Zero-Volume Auto-Pause & Resume",
                    summary = "Pause when muted/0 and resume at safe level on volume up",
                    icon = Icons.Filled.VolumeOff,
                    checked = zeroVolumeAutoPause,
                    onChange = { viewModel.setZeroVolumeAutoPause(it) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "playback",
            categoryTitle = "Playback & SponsorBlock",
            groupTitle = "Smart playback essentials",
            title = "Resume on Bluetooth Connect",
            summary = "Automatically resume paused playback when Bluetooth headphones connect",
            render = {
                OpenTuneToggleRow(
                    title = "Resume on Bluetooth Connect",
                    summary = "Auto-resume paused queue when BT earbuds/speakers connect",
                    icon = Icons.Filled.BluetoothAudio,
                    checked = resumeOnBtConnect,
                    onChange = { viewModel.setResumeOnBluetoothConnect(it) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "playback",
            categoryTitle = "Playback & SponsorBlock",
            groupTitle = "Smart playback essentials",
            title = "Sleep Timer Fade & Schedule",
            summary = if (sleepScheduleEnabled) {
                "Scheduled $sleepScheduleMode @ $sleepScheduleTime (${sleepScheduleMinutes}m • ${sleepFadeSec}s fade)"
            } else {
                "Configure ${sleepFadeSec}s fade-out, stop-after-song & daily/weekday schedule"
            },
            render = {
                OpenTuneNavRow(
                    title = "Sleep Timer Fade & Schedule",
                    summary = if (sleepScheduleEnabled) {
                        "Active: $sleepScheduleMode at $sleepScheduleTime (${sleepScheduleMinutes}m)"
                    } else {
                        "Smooth ${sleepFadeSec}s fade-out • Daily / weekday scheduler"
                    },
                    icon = Icons.Filled.Timer,
                    dot = sleepScheduleEnabled,
                    onClick = { showSleepScheduleDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "playback",
            categoryTitle = "Playback & SponsorBlock",
            groupTitle = "Music videos",
            title = "SponsorBlock",
            summary = if (OpenTuneUiPrefs.sponsorBlockEnabled) {
                "On — skipping ${OpenTuneUiPrefs.sponsorBlockCategories.size} non-music segment types"
            } else {
                "Off — tap to choose segments to skip"
            },
            render = {
                OpenTuneNavRow(
                    title = "SponsorBlock",
                    summary = if (OpenTuneUiPrefs.sponsorBlockEnabled) {
                        "On • Skipping ${OpenTuneUiPrefs.sponsorBlockCategories.size} segment categories"
                    } else {
                        "Off • Tap to configure skipped video segments"
                    },
                    icon = Icons.Filled.PlayCircle,
                    onClick = { showSponsorBlockDialog = true }
                )
            }
        ),

        // 5. Lyrics
        SearchableSettingEntry(
            categoryKey = "lyrics",
            categoryTitle = "Lyrics",
            groupTitle = "Display & shaders",
            title = "Lyrics Appearance, Blur & Shaders",
            summary = "Configure synced lyrics glow, progressive blur, font scale & script transliteration",
            render = {
                OpenTuneNavRow(
                    title = "Lyrics Shaders, Glow & Appearance",
                    summary = "Word-by-word highlight, progressive blur, bloom & transliteration",
                    icon = Icons.Filled.Lyrics,
                    onClick = onNavigateToMyPlayerAppearance
                )
            }
        ),

        // 6. Appearance
        SearchableSettingEntry(
            categoryKey = "look",
            categoryTitle = "Appearance",
            groupTitle = "UI Theme Style",
            title = "App UI Theme (Original vs Crimson UI)",
            summary = "Active: ${ThemeState.uiTheme.displayName} • Switch between Original UI and Light-only Neo-Brutalist Crimson UI",
            render = {
                OpenTuneSettingRow(
                    title = "UI Theme Style",
                    summary = "Active: ${ThemeState.uiTheme.displayName} — switches live in-place without restarting",
                    icon = Icons.Filled.Palette,
                    below = {
                        UiThemePickerSection(
                            selectedTheme = ThemeState.uiTheme,
                            isDarkMode = ThemeState.effectiveDarkMode,
                            onSelectTheme = { ThemeState.setUiTheme(it) },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "look",
            categoryTitle = "Appearance",
            groupTitle = "Crimson Colors",
            title = "Crimson UI Custom Colors (Bands, Navbar & More)",
            summary = "Customize multi-color poster bands, navbar, active tab, MiniPlayer & canvas colors",
            render = {
                if (ThemeState.isCrimsonTheme) {
                    OpenTuneSettingRow(
                        title = "Crimson UI Colors",
                        summary = "Customize multi-color bands, navbar, MiniPlayer & background",
                        icon = Icons.Filled.ColorLens,
                        below = {
                            CrimsonColorCustomizerSection(
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    )
                } else {
                    OpenTuneSettingRow(
                        title = "Crimson UI Colors",
                        summary = "Select Crimson UI above to customize band, navbar & surface colors live",
                        icon = Icons.Filled.ColorLens
                    )
                }
            }
        ),
        SearchableSettingEntry(
            categoryKey = "look",
            categoryTitle = "Appearance",
            groupTitle = "Theme",
            title = "Theme Mode",
            summary = when {
                ThemeState.isCrimsonTheme -> "Light Mode locked (Crimson UI is Light Mode only)"
                ThemeState.isDarkMode -> "Dark theme active"
                else -> "Light theme active"
            },
            render = {
                if (ThemeState.isCrimsonTheme) {
                    OpenTuneSettingRow(
                        title = "Theme",
                        summary = "Crimson UI is strictly Light Mode only • Switch to Original UI to use Dark Mode",
                        icon = Icons.Filled.LightMode
                    )
                } else {
                    OpenTuneSettingRow(
                        title = "Theme",
                        summary = "Switch between Light and Dark appearance",
                        icon = Icons.Filled.DarkMode,
                        below = {
                            OpenTunePillSegmented(
                                options = listOf(false, true),
                                selected = ThemeState.isDarkMode,
                                label = { isDark -> if (isDark) "Dark" else "Light" },
                                onSelect = { isDark -> ThemeState.setDark(isDark) }
                            )
                        }
                    )
                }
            }
        ),
        SearchableSettingEntry(
            categoryKey = "look",
            categoryTitle = "Appearance",
            groupTitle = "Customization & Live Preview",
            title = "Theme, Player, Mini-player & Home Customizer",
            summary = "Color palettes, slider style, mini-player buttons, lyrics & Home bar with live preview",
            render = {
                OpenTuneNavRow(
                    title = "Theme, Player, Mini-player & Home",
                    summary = "Customize color themes, sliders, mini-player buttons & nav bar with live preview",
                    icon = Icons.Rounded.Style,
                    onClick = { activeStudioScreen = "look_and_feel" }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "look",
            categoryTitle = "Appearance",
            groupTitle = "Customization & Live Preview",
            title = "Display, Gestures & Library Cards",
            summary = "High refresh rate, density, swipe gestures, album art crop & auto-playlists",
            render = {
                OpenTuneNavRow(
                    title = "Display, Gestures & Library Cards",
                    summary = "High refresh rate, density, swipe gestures, album art crop & auto-playlists",
                    icon = Icons.Rounded.Palette,
                    onClick = { activeStudioScreen = "studio_appearance" }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "look",
            categoryTitle = "Appearance",
            groupTitle = "Glass & shaders",
            title = if (ThemeState.LIQUID_GLASS_UI_ENABLED) {
                "Player Appearance & Liquid Glass Shaders"
            } else {
                "Player Appearance & Glass Shaders"
            },
            summary = "Glass blur, progressive blur, bloom & animated canvas settings",
            render = {
                OpenTuneNavRow(
                    title = "Player Appearance & Glass Shaders",
                    summary = "Glass blur, progressive blur, bloom & animated canvas settings",
                    icon = Icons.Filled.BlurOn,
                    onClick = onNavigateToMyPlayerAppearance
                )
            }
        ),

        // 7. Player & Navigation
        SearchableSettingEntry(
            categoryKey = "player",
            categoryTitle = "Player & Navigation",
            groupTitle = "Now Playing layout",
            title = "Customize Player Styles (12 Styles)",
            summary = if (studioSettings.useStudioPlayerDesign) {
                "Active: Studio • ${studioSettings.playerDesign.label} • 6 MyPlayer + 6 Studio styles"
            } else {
                "Active: MyPlayer • ${myplayerState?.playerStyle?.title ?: "Radial (MyPlayer)"} • 6 MyPlayer + 6 Studio styles"
            },
            render = {
                OpenTuneNavRow(
                    title = "Customize Player Styles",
                    summary = if (studioSettings.useStudioPlayerDesign) {
                        "Active: Studio • ${studioSettings.playerDesign.label} • 12 styles"
                    } else {
                        "Active: MyPlayer • ${myplayerState?.playerStyle?.title ?: "Radial (MyPlayer)"} • 12 styles"
                    },
                    icon = Icons.Filled.Palette,
                    onClick = { activeStudioScreen = "player_design_gallery" }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "player",
            categoryTitle = "Player & Navigation",
            groupTitle = "MiniPlayer design",
            title = "MiniPlayer Style",
            summary = if (com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.useStudioMiniPlayer) {
                "MyPlayer Sleek Glass MiniPlayer (Circular progress ring around Play)"
            } else {
                "MyPlayer Classic Protruding Purple-Magenta MiniPlayer"
            },
            render = {
                val useStudioMini = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.useStudioMiniPlayer
                OpenTuneSettingRow(
                    title = "MiniPlayer Style",
                    summary = "Choose between MyPlayer's glass pill miniplayer or classic protruding card",
                    icon = Icons.Filled.Album,
                    below = {
                        OpenTunePillSegmented(
                            options = listOf(true, false),
                            selected = useStudioMini,
                            label = { isGlass -> if (isGlass) "MyPlayer Glass" else "MyPlayer Classic" },
                            onSelect = { isOpenTune ->
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.applyUseStudioMiniPlayer(context, isOpenTune)
                                viewModel.updateStudioSettings { setUseStudioMiniPlayer(isOpenTune) }
                                OpenTuneUiPrefs.useOpenTuneMiniPlayer = isOpenTune
                                OpenTuneUiPrefs.save(context)
                            }
                        )
                    }
                )
            }
        ),

        // 8. Motion and feel
        SearchableSettingEntry(
            categoryKey = "motion",
            categoryTitle = "Motion and feel",
            groupTitle = "Smoothness",
            title = "Smooth 120 FPS Page Animations",
            summary = "Spring page transitions, scale-in reveals and dock lens motion",
            render = {
                OpenTuneToggleRow(
                    title = "Smooth Page & Dock Animations",
                    summary = "Spring page transitions and stretching dock capsule lens",
                    icon = Icons.Filled.Animation,
                    checked = myplayerState?.smoothAnimations ?: true,
                    onChange = { enabled ->
                        myplayerState?.let {
                            it.smoothAnimations = enabled
                            it.saveAppearanceToPrefs()
                        }
                    }
                )
            }
        ),

        // 9. Home and Library
        SearchableSettingEntry(
            categoryKey = "library",
            categoryTitle = "Home and Library",
            groupTitle = "Home screen sections",
            title = "Speed dial on Home",
            summary = "Show 3x3 paged grid of your most played & favorite songs at the top of Home",
            render = {
                OpenTuneToggleRow(
                    title = "Speed dial on Home",
                    summary = "3x3 paged square cover grid at the top of Home",
                    icon = Icons.Filled.Explore,
                    checked = OpenTuneUiPrefs.showSpeedDialOnHome,
                    onChange = {
                        OpenTuneUiPrefs.showSpeedDialOnHome = it
                        OpenTuneUiPrefs.save(context)
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "library",
            categoryTitle = "Home and Library",
            groupTitle = "Home screen sections",
            title = "Daylist Hero Card on Home",
            summary = "Show time-of-day dynamic mix card (Morning, Afternoon, Evening, Late Night)",
            render = {
                OpenTuneToggleRow(
                    title = "Daylist on Home",
                    summary = "Dynamic time-of-day mix card on Home",
                    icon = Icons.Filled.AutoAwesome,
                    checked = OpenTuneUiPrefs.showDaylistOnHome,
                    onChange = {
                        OpenTuneUiPrefs.showDaylistOnHome = it
                        OpenTuneUiPrefs.save(context)
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "library",
            categoryTitle = "Home and Library",
            groupTitle = "Home screen sections",
            title = "Quick picks & Made for you mixes on Home",
            summary = "Show 4-row paged Quick picks and Daily Mixes shelves on Home",
            render = {
                OpenTuneToggleRow(
                    title = "Quick picks & Made for you mixes",
                    summary = "4-row paged Quick picks and Daily Mixes shelves on Home",
                    icon = Icons.Filled.LibraryMusic,
                    checked = OpenTuneUiPrefs.showQuickPicksOnHome,
                    onChange = {
                        OpenTuneUiPrefs.showQuickPicksOnHome = it
                        OpenTuneUiPrefs.showMixesOnHome = it
                        OpenTuneUiPrefs.save(context)
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "library",
            categoryTitle = "Home and Library",
            groupTitle = "Home screen sections",
            title = "Festival wishes banner",
            summary = "Show greeting banners on festival days",
            render = {
                OpenTuneToggleRow(
                    title = "Festival wishes on Home",
                    summary = "Greet you on regional & global festivals",
                    icon = Icons.Filled.Celebration,
                    checked = OpenTuneUiPrefs.showFestivalBanner,
                    onChange = {
                        OpenTuneUiPrefs.showFestivalBanner = it
                        OpenTuneUiPrefs.save(context)
                    }
                )
            }
        ),

        // 10. Downloads and storage
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Smart Downloads & Offline Mode",
            title = "Offline Mode (Downloaded Only)",
            summary = "Restrict playback and recommendations to downloaded & local tracks only",
            render = {
                OpenTuneToggleRow(
                    title = "Offline Mode (Downloaded Only)",
                    summary = "Pause background online syncs & Smart Downloads while offline",
                    icon = Icons.Filled.CloudOff,
                    checked = offlineModeEnabled,
                    onChange = { viewModel.smartDownloadManager.setOfflineMode(it) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Smart Downloads & Offline Mode",
            title = "Smart Downloads (Auto-Download Top Played)",
            summary = "Automatically download your top $smartDownloadLimit most-played songs on Wi-Fi",
            render = {
                OpenTuneToggleRow(
                    title = "Smart Downloads (Top $smartDownloadLimit Songs)",
                    summary = "Auto-download most-played tracks on Wi-Fi in background",
                    icon = Icons.Filled.FileDownloadDone,
                    checked = smartDownloadsEnabled,
                    onChange = { viewModel.smartDownloadManager.setSmartDownloadsEnabled(it) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Smart Downloads & Offline Mode",
            title = "Smart Download Limit ($smartDownloadLimit tracks) & Sync Now",
            summary = "Cycle limit (10 / 20 / 50) or trigger Smart Downloads right now",
            render = {
                OpenTuneNavRow(
                    title = "Smart Download Limit: $smartDownloadLimit songs (Tap to cycle & sync)",
                    summary = "Tap to cycle 10 -> 20 -> 50 and run Smart Download now",
                    icon = Icons.Filled.Download,
                    onClick = {
                        val next = when (smartDownloadLimit) {
                            10 -> 20
                            20 -> 50
                            else -> 10
                        }
                        viewModel.smartDownloadManager.setSmartDownloadLimit(next)
                        viewModel.smartDownloadManager.triggerSmartDownloadNow()
                        Toast.makeText(context, "Smart Download limit set to $next & syncing top tracks", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Music on this phone",
            title = "Select Local Music Folder",
            summary = "Grant access to any folder on your phone to play local MP3, M4A, FLAC & WAV songs",
            render = {
                OpenTuneNavRow(
                    title = "Select Local Music Folder",
                    summary = "Grant access to any folder on your phone for MP3, M4A, FLAC & WAV files",
                    icon = Icons.Filled.FolderOpen,
                    onClick = { localMusicFolderLauncher.launch(null) }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Music on this phone",
            title = "Set Local Folder Path Manually",
            summary = "Type or paste a local directory path (e.g. /storage/emulated/0/Music)",
            render = {
                OpenTuneNavRow(
                    title = "Set Local Folder Path Manually",
                    summary = "Type or paste a local directory path (e.g. /storage/emulated/0/Music)",
                    icon = Icons.Filled.CreateNewFolder,
                    onClick = { showManualFolderDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Music on this phone",
            title = "Scan All Phone Local Songs ($localSongsCount songs)",
            summary = "Index all local audio files on your phone into Library > Local Files",
            render = {
                OpenTuneNavRow(
                    title = if (isScanningLocal) "Scanning Local Audio Files..." else "Scan All Phone Local Songs ($localSongsCount songs)",
                    summary = "Index all local audio files on your phone into Library > Local Files",
                    icon = Icons.Filled.LibraryMusic,
                    onClick = {
                        if (!isScanningLocal) {
                            val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                android.Manifest.permission.READ_MEDIA_AUDIO
                            } else {
                                android.Manifest.permission.READ_EXTERNAL_STORAGE
                            }
                            audioPermissionLauncher.launch(perm)
                        }
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Downloads",
            title = "Set Download Folder Path",
            summary = if (downloadFolderUri.isNullOrBlank()) {
                "Default: Local Folder or Music/myplayer (Tap to choose custom folder)"
            } else {
                "Custom Folder: $downloadFolderUri"
            },
            render = {
                Column {
                    OpenTuneNavRow(
                        title = "Set Download Folder Path",
                        summary = if (downloadFolderUri.isNullOrBlank()) {
                            "Default: Local Folder or Music/myplayer"
                        } else {
                            "Custom Folder: $downloadFolderUri"
                        },
                        icon = Icons.Filled.Download,
                        onClick = { customDownloadFolderLauncher.launch(null) }
                    )
                    if (!downloadFolderUri.isNullOrBlank()) {
                        OpenTuneRowDivider()
                        OpenTuneNavRow(
                            title = "Reset Download Folder to Default",
                            summary = "Save MP3 / M4A files to configured Local Folder or Music/myplayer",
                            icon = Icons.Filled.Restore,
                            onClick = {
                                viewModel.setDownloadFolder(null)
                                showDialogText = "Download folder reset to default (Local Folder or Music/myplayer)."
                            }
                        )
                    }
                    OpenTuneRowDivider()
                    OpenTuneNavRow(
                        title = "Clear All Downloads",
                        summary = "${downloadedSongs.size} songs • ${formatStorageBytes(downloadedSongsSizeBytes)}",
                        icon = Icons.Filled.Delete,
                        onClick = { showClearDownloadsConfirmDialog = true }
                    )
                }
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Backup & restore",
            title = "Import M3U / CSV Playlist",
            summary = "Import .m3u, .m3u8 or .csv playlist files and match songs automatically",
            render = {
                OpenTuneNavRow(
                    title = "Import M3U / CSV Playlist",
                    summary = "Pick a .m3u, .m3u8 or .csv file to build a MyPlayer playlist",
                    icon = Icons.Filled.PlaylistAdd,
                    onClick = {
                        playlistFileImportLauncher.launch(
                            arrayOf(
                                "audio/x-mpegurl",
                                "application/x-mpegurl",
                                "audio/mpegurl",
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "application/octet-stream"
                            )
                        )
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Backup & restore",
            title = "Export Backup (Create Backup)",
            summary = "Save library, playlists, favorites, history and settings to JSON",
            render = {
                OpenTuneNavRow(
                    title = "Export backup",
                    summary = "Save likes, playlists, history and settings to a JSON file",
                    icon = Icons.Filled.Backup,
                    onClick = { backupLauncher.launch("myplayer_backup.json") }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "data",
            categoryTitle = "Downloads and storage",
            groupTitle = "Backup & restore",
            title = "Restore Backup (Import Data)",
            summary = "Load a previously exported backup file & auto-restore downloads",
            render = {
                OpenTuneNavRow(
                    title = "Restore backup",
                    summary = "Import playlists and auto-restore downloaded music",
                    icon = Icons.Filled.SettingsBackupRestore,
                    onClick = { restoreLauncher.launch(arrayOf("application/json")) }
                )
            }
        ),

        // 11. Help, Tour & Support
        SearchableSettingEntry(
            categoryKey = "support",
            categoryTitle = "Help, Tour & Support",
            groupTitle = "Guides & interactive tour",
            title = "User Manual & Feature Guide",
            summary = "Complete guide to gestures, audio engine, equalizer, styles & access paths",
            render = {
                OpenTuneNavRow(
                    title = "User Manual & Feature Guide",
                    summary = "Complete guide to gestures, audio engine, equalizer, styles & access paths",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    onClick = { showUserManualDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "support",
            categoryTitle = "Help, Tour & Support",
            groupTitle = "Guides & interactive tour",
            title = "v7.4 Dual UI Guided Tour",
            summary = "Replay the click-through walkthrough for Original UI, Crimson UI & Color Studio",
            render = {
                OpenTuneNavRow(
                    title = "v7.4 Dual UI Guided Tour",
                    summary = "Step-by-step interactive tour of Original UI, Crimson UI & Color Studio",
                    icon = Icons.Filled.Palette,
                    onClick = { showDualUiTour = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "support",
            categoryTitle = "Help, Tour & Support",
            groupTitle = "Guides & interactive tour",
            title = "Interactive Feature Tour",
            summary = "Replay the step-by-step click-through tour of Player Styles, EQ, Audio FX & Crossfade",
            render = {
                if (myplayerState != null) {
                    OpenTuneNavRow(
                        title = "Interactive Feature Tour",
                        summary = "Step-by-step tour of Player Styles, EQ, Audio FX & Crossfade",
                        icon = Icons.Filled.Explore,
                        onClick = {
                            myplayerState.startFeatureTour()
                            showInteractiveTour = true
                        }
                    )
                }
            }
        ),
        SearchableSettingEntry(
            categoryKey = "support",
            categoryTitle = "Help, Tour & Support",
            groupTitle = "Support development",
            title = "Buy Me a Coffee (UPI Donate)",
            summary = "Support MyPlayer development via GPay, PhonePe, or UPI (0% fees)",
            render = {
                OpenTuneNavRow(
                    title = "Buy Me a Coffee",
                    summary = "Support MyPlayer development via GPay, PhonePe, or UPI (0% fees)",
                    icon = Icons.Filled.LocalCafe,
                    onClick = {
                        MyPlayerRemoteNotificationManager.highlightDonateSection = false
                        showDonateDialog = true
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "support",
            categoryTitle = "Help, Tour & Support",
            groupTitle = "Contact developer",
            title = "Complaint & Bug Report",
            summary = "Send complaints, bugs, or feedback to $DEVELOPER_EMAIL",
            render = {
                OpenTuneNavRow(
                    title = "Complaint & Bug Report",
                    summary = "Send complaints, bugs, or feedback to $DEVELOPER_EMAIL",
                    icon = Icons.Filled.Feedback,
                    onClick = {
                        sendEmail(
                            context = context,
                            recipient = DEVELOPER_EMAIL,
                            subject = "[MyPlayer Complaint / Bug Report] v${BuildConfig.VERSION_NAME}",
                            body = """
                                Hi Developer,

                                --- Complaint / Bug Details ---
                                [Please describe your complaint, bug, or feedback here]

                                --- Device & System Diagnostics ---
                                App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
                                Device: ${Build.MANUFACTURER} ${Build.MODEL}
                                Android Version: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
                            """.trimIndent()
                        )
                    }
                )
            }
        ),

        // 12. About
        SearchableSettingEntry(
            categoryKey = "about",
            categoryTitle = "About",
            groupTitle = "Updates",
            title = "What's New in v${BuildConfig.VERSION_NAME}",
            summary = "See new features and improvements in this release",
            render = {
                OpenTuneNavRow(
                    title = "What's New in v${BuildConfig.VERSION_NAME}",
                    summary = "See new features and improvements in this release",
                    icon = Icons.Filled.Info,
                    onClick = { showWhatsNewDialog = true }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "about",
            categoryTitle = "About",
            groupTitle = "Updates",
            title = "In-App Updater & Check for Updates",
            summary = "Download and install new MyPlayer APK releases directly inside the app",
            render = {
                OpenTuneNavRow(
                    title = "Check for updates (In-App Installer)",
                    summary = "Download & install new APK updates directly inside MyPlayer",
                    icon = Icons.Filled.SystemUpdate,
                    onClick = { viewModel.checkForUpdates() }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "about",
            categoryTitle = "About",
            groupTitle = "Updates",
            title = "Include Beta & Nightly Releases",
            summary = "Check GitHub pre-release / beta builds in the in-app updater",
            render = {
                var betaEnabled by remember { mutableStateOf(viewModel.updateChecker.includeBetaReleases) }
                OpenTuneToggleRow(
                    title = "Include Beta & Nightly Updates",
                    summary = "Receive bleeding-edge pre-release APK builds inside the app",
                    icon = Icons.Filled.Download,
                    checked = betaEnabled,
                    onChange = {
                        betaEnabled = it
                        viewModel.updateChecker.includeBetaReleases = it
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "about",
            categoryTitle = "About",
            groupTitle = "Updates",
            title = "Notifications Center",
            summary = "View announcements and remote updates",
            render = {
                OpenTuneNavRow(
                    title = "Notifications Center",
                    summary = "View announcements and remote updates",
                    icon = Icons.Filled.Notifications,
                    dot = MyPlayerRemoteNotificationManager.unreadCount > 0,
                    onClick = onNavigateToRemoteNotifications
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "about",
            categoryTitle = "About",
            groupTitle = "Community & website",
            title = "Official Website",
            summary = UpdateChecker.UPDATE_WEBSITE_URL,
            render = {
                OpenTuneNavRow(
                    title = "Official Website",
                    summary = UpdateChecker.UPDATE_WEBSITE_URL,
                    icon = Icons.Filled.Language,
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.UPDATE_WEBSITE_URL)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                )
            }
        ),
        SearchableSettingEntry(
            categoryKey = "about",
            categoryTitle = "About",
            groupTitle = "Community & website",
            title = "Powered By",
            summary = "FlexFly Company Pvt Ltd • MyPlayer v${BuildConfig.VERSION_NAME}",
            render = {
                OpenTuneSettingRow(
                    title = "Powered By",
                    summary = "FlexFly Company Pvt Ltd • MyPlayer v${BuildConfig.VERSION_NAME}",
                    icon = Icons.Filled.MusicNote
                )
            }
        )
    )

    val mainListState = rememberLazyListState()
    val isDonateHighlighted = MyPlayerRemoteNotificationManager.highlightDonateSection
    val activeCategory = SETTINGS_CATEGORY_LIST.firstOrNull { it.key == openCategoryKey }

    AnimatedContent(
        targetState = activeCategory,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentKey = { it?.key ?: "settings_root" },
        transitionSpec = {
            val forward = targetState != null
            val enter = fadeIn(tween(200)) + slideInHorizontally(tween(240)) { if (forward) it / 6 else -it / 6 }
            val exit = fadeOut(tween(150))
            enter togetherWith exit
        },
        label = "openTuneSettingsTransition"
    ) { categoryPage ->
        if (categoryPage != null) {
            // ── Category Detail Page (OpenTune Clean Subpage Layout) ──────────
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 36.dp)
            ) {
                item(key = "subpage_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { openCategoryKey = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = categoryPage.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = categoryPage.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                val categoryEntries = allEntries.filter { it.categoryKey == categoryPage.key }
                categoryEntries.groupBy { it.groupTitle }.forEach { (groupName, rows) ->
                    item(key = "group_label_$groupName") {
                        OpenTuneGroupLabel(text = groupName)
                    }
                    item(key = "group_card_$groupName") {
                        OpenTuneGroupCard {
                            rows.forEachIndexed { idx, entry ->
                                if (idx > 0) OpenTuneRowDivider()
                                entry.render()
                            }
                            // Also render configured local folders inside "Music on this phone"
                            if (categoryPage.key == "data" && groupName == "Music on this phone" && localFolders.isNotEmpty()) {
                                localFolders.forEach { folder ->
                                    OpenTuneRowDivider()
                                    OpenTuneNavRow(
                                        title = "Folder: ${folder.name}",
                                        summary = "${folder.uri} • Tap to remove",
                                        icon = Icons.Filled.Folder,
                                        onClick = { viewModel.removeLocalMusicFolder(folder) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Studio Extra Controls inside matching MyPlayer categories
                if (categoryPage.key == "playback") {
                    item(key = "studio_playback_extras") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            StudioPlaybackExtrasSection(
                                snapshot = studioSettings,
                                store = viewModel.studioSettingsStore
                            )
                        }
                    }
                    item(key = "studio_alarm_section") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            StudioAlarmSection(
                                onAlarmsChanged = {
                                    com.myplayer.app.data.alarm.MusicAlarmScheduler.syncAll(context)
                                }
                            )
                        }
                    }
                }
                if (categoryPage.key == "account") {
                    item(key = "studio_discord_advanced") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            StudioDiscordAdvancedSection(
                                snapshot = studioSettings,
                                onUpdate = { updated ->
                                    viewModel.updateStudioSettings {
                                        setDiscordAdvancedMode(updated.discordAdvancedMode)
                                        setDiscordActivityType(updated.discordActivityType)
                                        setDiscordActivityName(updated.discordActivityName)
                                        setDiscordStateTemplate(updated.discordStateTemplate)
                                        setDiscordDetailsTemplate(updated.discordDetailsTemplate)
                                        setDiscordButton1Enabled(updated.discordButton1Enabled)
                                        setDiscordButton1Label(updated.discordButton1Label)
                                        setDiscordButton1Url(updated.discordButton1Url)
                                        setDiscordButton2Enabled(updated.discordButton2Enabled)
                                        setDiscordButton2Label(updated.discordButton2Label)
                                        setDiscordButton2Url(updated.discordButton2Url)
                                        setDiscordUserStatus(updated.discordUserStatus)
                                    }
                                }
                            )
                        }
                    }
                    item(key = "studio_scrobble_config") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            StudioScrobbleConfigSection(
                                snapshot = studioSettings,
                                onUpdate = { updated ->
                                    viewModel.updateStudioSettings {
                                        setLastfmUseNowPlaying(updated.lastfmUseNowPlaying)
                                        setLastfmUseSendLikes(updated.lastfmUseSendLikes)
                                        setScrobbleMinDurationSec(updated.scrobbleMinDurationSec)
                                        setScrobbleDelayPercent(updated.scrobbleDelayPercent)
                                        setScrobbleDelaySeconds(updated.scrobbleDelaySeconds)
                                    }
                                }
                            )
                        }
                    }
                }
                if (categoryPage.key == "about") {
                    item(key = "studio_updater_card") {
                        var betaFlag by remember { mutableStateOf(viewModel.updateChecker.includeBetaReleases) }
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            StudioUpdaterSummaryCard(
                                currentVersion = BuildConfig.VERSION_NAME,
                                versionCode = BuildConfig.VERSION_CODE,
                                autoCheck = studioSettings.autoCheckUpdates,
                                notificationsEnabled = studioSettings.updateNotificationsEnabled,
                                betaEnabled = betaFlag,
                                onAutoCheckChange = { enabled -> viewModel.updateStudioSettings { setAutoCheckUpdates(enabled) } },
                                onNotificationsChange = { enabled -> viewModel.updateStudioSettings { setUpdateNotificationsEnabled(enabled) } },
                                onBetaChange = { enabled ->
                                    betaFlag = enabled
                                    viewModel.updateChecker.includeBetaReleases = enabled
                                },
                                onCheckNow = { viewModel.checkForUpdates() }
                            )
                        }
                    }
                }

                // Preserve Desi Mood Vibe-Check card inside Sound/Audio & Motion pages!
                if ((categoryPage.key == "audio" || categoryPage.key == "motion") && myplayerState != null) {
                    item(key = "vibe_card_section") {
                        OpenTuneGroupLabel(text = "Desi Mood Vibe-Check")
                    }
                    item(key = "vibe_card_section_body") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            MyPlayerFunnyVibeCheckSettingsCard(myplayerState = myplayerState)
                        }
                    }
                }
            }
        } else {
            // ── Root Settings Page (Studio Design Layout with MyPlayer Theme Colors) ─
            val q = searchQuery.trim()
            LazyColumn(
                state = mainListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 32.dp)
            ) {
                // Clean Studio Top Bar (← Settings + Notification Bell)
                item(key = "root_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp)
                        )
                        IconButton(onClick = onNavigateToRemoteNotifications) {
                            Box {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = "Notifications",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                                if (MyPlayerRemoteNotificationManager.unreadCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
                }

                // 1. Studio Account Card
                item(key = "studio_account_card") {
                    val isSignedIn = userName.isNotBlank() || isYouTubeLoggedIn || isSpotifyLoggedIn
                    val accountTitle = userName.ifBlank { "Add an account" }
                    val accountSub = buildList {
                        if (userEmail?.isNotBlank() == true) add(userEmail!!)
                        if (isYouTubeLoggedIn) add("YouTube ($youtubeUsername)")
                        if (isSpotifyLoggedIn) add("Spotify (@$spotifyUsername)")
                    }.joinToString(" · ").ifBlank {
                        "Sign in with YouTube Music or Spotify for playlists and sync"
                    }
                    StudioAccountCard(
                        name = accountTitle,
                        subtitle = accountSub,
                        isSignedIn = isSignedIn,
                        expanded = accountCardExpanded,
                        onToggleExpand = { accountCardExpanded = !accountCardExpanded },
                        onSignInClick = {
                            if (userName.isBlank()) {
                                editNameInput = userName
                                showNameDialog = true
                            } else {
                                openCategoryKey = "account"
                            }
                        },
                        onManageClick = {
                            viewModel.refreshSavedAccounts()
                            showSavedAccountsDialog = true
                        },
                        expandedContent = {
                            OpenTuneNavRow(
                                title = "Switch Saved Account",
                                summary = if (savedAccounts.isEmpty()) {
                                    "Manage saved YouTube Music accounts"
                                } else {
                                    "${savedAccounts.size} saved account(s) • Tap to switch"
                                },
                                icon = Icons.Rounded.SwitchAccount,
                                onClick = {
                                    viewModel.refreshSavedAccounts()
                                    showSavedAccountsDialog = true
                                }
                            )
                            OpenTuneRowDivider()
                            OpenTuneNavRow(
                                title = "Display Name",
                                summary = userName.ifBlank { "Tap to set your name" },
                                icon = Icons.Filled.Person,
                                onClick = {
                                    editNameInput = userName
                                    showNameDialog = true
                                }
                            )
                            OpenTuneRowDivider()
                            OpenTuneNavRow(
                                title = "Email Address",
                                summary = userEmail?.takeIf { it.isNotBlank() } ?: "Add email for feedback & support",
                                icon = Icons.Filled.Email,
                                onClick = {
                                    editEmailInput = userEmail.orEmpty()
                                    showEmailDialog = true
                                }
                            )
                            OpenTuneRowDivider()
                            OpenTuneNavRow(
                                title = if (isYouTubeLoggedIn) "YouTube Music ($youtubeUsername)" else "Sign in to YouTube Music",
                                summary = if (isYouTubeLoggedIn) "Connected • Tap to sync" else "Sync playlists & liked songs",
                                icon = Icons.Filled.PlayCircleFilled,
                                onClick = {
                                    if (isYouTubeLoggedIn && !isYouTubeSyncing) viewModel.syncYouTube()
                                    else {
                                        youtubeDialogInitialTab = 0
                                        showYouTubeDialog = true
                                    }
                                }
                            )
                            OpenTuneRowDivider()
                            OpenTuneNavRow(
                                title = if (isSpotifyLoggedIn) "Spotify (@$spotifyUsername)" else "Connect Spotify",
                                summary = if (isSpotifyLoggedIn) "Connected • Tap to sync" else "Import & sync Spotify playlists",
                                icon = Icons.Filled.MusicNote,
                                onClick = {
                                    if (isSpotifyLoggedIn && !isSpotifySyncing) viewModel.syncSpotify()
                                    else showSpotifyDialog = true
                                }
                            )
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // 2. Studio Pill Search Field
                item(key = "search_bar") {
                    StudioSearchPill(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search settings"
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // 3. Studio 3-Tile Quick Toggles (Auto / Dynamic / Pure black) — MyPlayer colors!
                if (q.isEmpty()) {
                    item(key = "studio_quick_toggles") {
                        val modeLabel = when (studioSettings.darkMode) {
                            StudioDarkMode.AUTO -> "Auto"
                            StudioDarkMode.ON -> "Dark"
                            StudioDarkMode.OFF -> "Light"
                        }
                        StudioQuickToggleRow(
                            darkModeLabel = modeLabel,
                            isDarkActive = studioSettings.darkMode != StudioDarkMode.AUTO,
                            onCycleDarkMode = {
                                val next = when (studioSettings.darkMode) {
                                    StudioDarkMode.AUTO -> StudioDarkMode.ON
                                    StudioDarkMode.ON -> StudioDarkMode.OFF
                                    StudioDarkMode.OFF -> StudioDarkMode.AUTO
                                }
                                applyStudioThemeMode(next, studioSettings.pureBlack)
                            },
                            dynamicActive = studioSettings.dynamicTheme,
                            onToggleDynamic = {
                                val nextDynamic = !studioSettings.dynamicTheme
                                val nextArgb = when {
                                    nextDynamic -> 0
                                    studioSettings.selectedThemeColorArgb != 0 -> studioSettings.selectedThemeColorArgb
                                    else -> com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption.color.toArgb()
                                }
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.applyThemeColor(
                                    context,
                                    nextArgb,
                                    dynamic = nextDynamic
                                )
                                viewModel.updateStudioSettings {
                                    setThemeColor(dynamic = nextDynamic, argb = nextArgb)
                                }
                            },
                            pureBlackActive = studioSettings.pureBlack,
                            onTogglePureBlack = {
                                val nextBlack = !studioSettings.pureBlack
                                applyStudioThemeMode(studioSettings.darkMode, nextBlack)
                            }
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }

                // Highlighted Donate Banner if triggered by Remote Notification
                if (isDonateHighlighted) {
                    item(key = "donate_highlight_banner") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .clickable {
                                    MyPlayerRemoteNotificationManager.highlightDonateSection = false
                                    showDonateDialog = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Support MyPlayer",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "100% free app • Zero ads • Tap to donate via UPI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Button(
                                    onClick = {
                                        MyPlayerRemoteNotificationManager.highlightDonateSection = false
                                        showDonateDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("Donate", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (q.isNotEmpty()) {
                    // ── Search Results Mode ───────────────────────────────────
                    val hits = allEntries.filter { entry ->
                        entry.title.contains(q, ignoreCase = true) ||
                            entry.summary.contains(q, ignoreCase = true) ||
                            entry.groupTitle.contains(q, ignoreCase = true) ||
                            entry.categoryTitle.contains(q, ignoreCase = true)
                    }
                    if (hits.isEmpty()) {
                        item(key = "no_hits") {
                            Text(
                                text = "No settings match \"$q\".",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        hits.groupBy { "${it.categoryTitle} · ${it.groupTitle}" }.forEach { (where, rows) ->
                            item(key = "hit_label_$where") {
                                OpenTuneGroupLabel(text = where)
                            }
                            item(key = "hit_card_$where") {
                                OpenTuneGroupCard {
                                    rows.forEachIndexed { idx, entry ->
                                        if (idx > 0) OpenTuneRowDivider()
                                        entry.render()
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ── MyPlayer Categorized Hub (Customization lives inside Appearance) ─
                    item(key = "sec_personalize") {
                        Spacer(Modifier.height(14.dp))
                        StudioSectionHeader("PERSONALIZE")
                        StudioHubCard(
                            rows = listOf(
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Palette,
                                    title = "Appearance",
                                    subtitle = "Themes, color palettes, player, mini-player, gestures, shaders & UI style",
                                    badgeTone = 0,
                                    onClick = { openCategoryKey = "look" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "Player & Navigation",
                                    subtitle = "Active style: ${myplayerState?.playerStyle?.title ?: "Radial"} • 6 MyPlayer styles & dock",
                                    badgeTone = 1,
                                    onClick = { openCategoryKey = "player" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Filled.Animation,
                                    title = "Motion and feel",
                                    subtitle = "Smooth 120 FPS transitions, dock lens & mood vibe-check",
                                    badgeTone = 2,
                                    onClick = { openCategoryKey = "motion" }
                                )
                            )
                        )
                    }

                    item(key = "sec_playback") {
                        Spacer(Modifier.height(18.dp))
                        StudioSectionHeader("PLAYBACK")
                        StudioHubCard(
                            rows = listOf(
                                StudioHubRowItem(
                                    icon = Icons.Rounded.PlayCircle,
                                    title = "Player and audio",
                                    subtitle = "Quality, crossfade, sleep timer, alarm, queue & EQ",
                                    badgeTone = 0,
                                    onClick = { openCategoryKey = "playback" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Filled.GraphicEq,
                                    title = "Sound, AutoEq & FX Lab",
                                    subtitle = "Streaming quality, 15-band EQ, 4-Stem Studio & Audio Lab",
                                    badgeTone = 1,
                                    onClick = { openCategoryKey = "audio" }
                                )
                            )
                        )
                    }

                    item(key = "sec_content") {
                        Spacer(Modifier.height(18.dp))
                        StudioSectionHeader("CONTENT")
                        StudioHubCard(
                            rows = listOf(
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Public,
                                    title = "Content",
                                    subtitle = "Region, explicit, video songs, Shorts, hidden & blocked",
                                    badgeTone = 0,
                                    onClick = { activeStudioScreen = "studio_content" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Lyrics,
                                    title = "Lyrics",
                                    subtitle = "Sources, sync, AI translation, romanization & display",
                                    badgeTone = 1,
                                    onClick = { activeStudioScreen = "studio_lyrics" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.DirectionsCar,
                                    title = "Android Auto",
                                    subtitle = "In-car layout, visible sections & quick-add playlist",
                                    badgeTone = 2,
                                    onClick = { activeStudioScreen = "studio_android_auto" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Filled.LibraryMusic,
                                    title = "Home and Library",
                                    subtitle = "Home feed cards, Speed dial, Daylist & Quick picks",
                                    badgeTone = 0,
                                    onClick = { openCategoryKey = "library" }
                                )
                            )
                        )
                    }

                    item(key = "sec_connections") {
                        Spacer(Modifier.height(18.dp))
                        StudioSectionHeader("CONNECTIONS")
                        StudioHubCard(
                            rows = listOf(
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Extension,
                                    title = "Integrations",
                                    subtitle = "Discord Rich Presence, Last.fm, ListenBrainz, Spotify & YT",
                                    badgeTone = 0,
                                    onClick = { openCategoryKey = "account" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Groups,
                                    title = "SyncPlay & DualBud",
                                    subtitle = "Listen Together rooms, split-earbud DualBud & Wi-Fi Cast",
                                    badgeTone = 1,
                                    onClick = onNavigateToSyncPlay
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Wifi,
                                    title = "Connection",
                                    subtitle = "Proxy, Secure DNS (DoH) & connection test",
                                    badgeTone = 2,
                                    onClick = { activeStudioScreen = "studio_connection" }
                                )
                            )
                        )
                    }

                    item(key = "sec_privacy_data") {
                        Spacer(Modifier.height(18.dp))
                        StudioSectionHeader("PRIVACY & DATA")
                        StudioHubCard(
                            rows = listOf(
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Security,
                                    title = "Privacy",
                                    subtitle = "Pause/clear history, screenshot protection & listening data",
                                    badgeTone = 0,
                                    onClick = { activeStudioScreen = "studio_privacy" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Storage,
                                    title = "Storage",
                                    subtitle = "$localSongsCount local • ${downloadedSongs.size} downloads • Cache limits",
                                    badgeTone = 1,
                                    onClick = { activeStudioScreen = "studio_storage" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Backup,
                                    title = "Backup and restore",
                                    subtitle = "Export/restore JSON, local folders & multi-source import",
                                    badgeTone = 2,
                                    onClick = { openCategoryKey = "data" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Filled.History,
                                    title = "Listening history & Replay",
                                    subtitle = "15-day Song History, Replay stats & analytics",
                                    badgeTone = 0,
                                    onClick = { openCategoryKey = "history" }
                                )
                            )
                        )
                    }

                    item(key = "sec_about") {
                        Spacer(Modifier.height(18.dp))
                        StudioSectionHeader("ABOUT")
                        StudioHubCard(
                            rows = listOf(
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Info,
                                    title = "About",
                                    subtitle = "v${BuildConfig.VERSION_NAME} (vc${BuildConfig.VERSION_CODE}) • Developer & website",
                                    badgeDot = MyPlayerRemoteNotificationManager.unreadCount > 0,
                                    badgeTone = 0,
                                    onClick = { openCategoryKey = "about" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.NewReleases,
                                    title = "What's new",
                                    subtitle = "New features and fixes in v${BuildConfig.VERSION_NAME}",
                                    badgeTone = 1,
                                    onClick = { showWhatsNewDialog = true }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.BugReport,
                                    title = "Report a problem",
                                    subtitle = "Send category bug report with device diagnostics",
                                    badgeTone = 2,
                                    onClick = { showBugReportDialog = true }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.SystemUpdate,
                                    title = "Updater",
                                    subtitle = "Check for updates, beta channel & release changelog",
                                    badgeTone = 0,
                                    onClick = { activeStudioScreen = "updater" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.AutoMirrored.Filled.MenuBook,
                                    title = "Help, Tour & Support",
                                    subtitle = "User manual, interactive tours & developer support",
                                    badgeTone = 1,
                                    onClick = { openCategoryKey = "support" }
                                ),
                                StudioHubRowItem(
                                    icon = Icons.Rounded.Link,
                                    title = "Open supported links",
                                    subtitle = "Handle YouTube & MyPlayer links by default",
                                    badgeTone = 1,
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            runCatching {
                                                val intent = Intent(
                                                    android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                                                    Uri.parse("package:${context.packageName}")
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                context.startActivity(intent)
                                            }
                                        } else {
                                            Toast.makeText(context, "Supported on Android 12+", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            )
                        )
                    }

                    // Quick Access Desi Mood Vibe-Check card preserved
                    if (myplayerState != null) {
                        item(key = "quick_lab_label") {
                            Spacer(Modifier.height(14.dp))
                            StudioSectionHeader("QUICK MOOD LAB")
                        }
                        item(key = "quick_lab_cards") {
                            MyPlayerFunnyVibeCheckSettingsCard(myplayerState = myplayerState)
                        }
                    }

                    item(key = "footer_text") {
                        Text(
                            text = "MyPlayer v${BuildConfig.VERSION_NAME} (vc${BuildConfig.VERSION_CODE}) • Powered by FlexFly Company Pvt Ltd",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 20.dp)
                        )
                    }
                }
            }
        }
    }

    if (isInspectingBackup) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Inspecting Backup...", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Reading backup contents before restore...")
                }
            },
            confirmButton = {}
        )
    }

    val previewToConfirm = pendingRestorePreview
    val uriToRestore = pendingRestoreUri
    if (previewToConfirm != null && uriToRestore != null) {
        AlertDialog(
            onDismissRequest = {
                pendingRestorePreview = null
                pendingRestoreUri = null
            },
            title = { Text("Backup Preview", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Review what will be restored from this backup:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("• Playlists: ${previewToConfirm.playlists}")
                    Text("• Favorites: ${previewToConfirm.favorites}")
                    Text("• History entries: ${previewToConfirm.history}")
                    Text("• Studio settings: ${if (previewToConfirm.hasStudioSettings) "Included" else "Not included"}")
                    Text("• Music alarms: ${previewToConfirm.alarmsCount}")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = uriToRestore
                        pendingRestorePreview = null
                        pendingRestoreUri = null
                        viewModel.importBackup(target)
                    }
                ) {
                    Text("Restore Backup", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRestorePreview = null
                        pendingRestoreUri = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSavedAccountsDialog) {
        AlertDialog(
            onDismissRequest = { showSavedAccountsDialog = false },
            title = { Text("Saved Accounts", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (savedAccounts.isEmpty()) {
                        Text(
                            "No saved YouTube Music accounts yet. Sign in to add one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        savedAccounts.forEach { account ->
                            val isActive = account.key == activeAccountKey
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSavedAccountsDialog = false
                                        viewModel.switchSavedAccount(account.key)
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    if (account.avatar.isNotBlank()) {
                                        AsyncImage(
                                            model = account.avatar,
                                            contentDescription = account.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = account.name.ifBlank { account.email.ifBlank { "YouTube Account" } },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (isActive) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOf(account.handle, account.email)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isActive) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (isActive) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Active",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeSavedAccount(account.key) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove account",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            showSavedAccountsDialog = false
                            youtubeDialogInitialTab = 0
                            showYouTubeDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add another account")
                    }
                    if (isYouTubeLoggedIn) {
                        TextButton(
                            onClick = {
                                showSavedAccountsDialog = false
                                showLogoutChoiceDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Disconnect YouTube Music",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedAccountsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showLogoutChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutChoiceDialog = false },
            title = { Text("Disconnect YouTube Music", fontWeight = FontWeight.Bold) },
            text = {
                Text("Do you want to keep your synced playlists and liked songs in MyPlayer, or clear synced library data too?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutChoiceDialog = false
                        viewModel.logoutYouTube(clearLibrary = false)
                        showDialogText = "Disconnected from YouTube Music. Your library data was kept."
                    }
                ) {
                    Text("Keep library data")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLogoutChoiceDialog = false
                        viewModel.logoutYouTube(clearLibrary = true)
                        showDialogText = "Disconnected from YouTube Music and cleared synced library data."
                    }
                ) {
                    Text("Clear library data", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    if (showClearDownloadsConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearDownloadsConfirmDialog = false },
            title = { Text("Clear all downloads?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This removes all ${downloadedSongs.size} offline downloaded song(s) (${formatStorageBytes(downloadedSongsSizeBytes)}). Your playlists will remain intact."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        showClearDownloadsConfirmDialog = false
                        viewModel.clearAllDownloads()
                    }
                ) {
                    Text("Clear all")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDownloadsConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (!importProgress.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Importing Playlist...", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(importProgress.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {}
        )
    }

    val summary = importSummary
    if (summary != null) {
        AlertDialog(
            onDismissRequest = { viewModel.clearImportSummary() },
            title = { Text("Import Complete", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "\"${summary.playlistName}\"",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Matched ${summary.matched} of ${summary.total} tracks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (summary.missing.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Not found (${summary.missing.size}):",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        summary.missing.take(50).forEach { missingTitle ->
                            Text(
                                text = "• $missingTitle",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (summary.missing.size > 50) {
                            Text(
                                text = "...and ${summary.missing.size - 50} more",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.clearImportSummary() }) {
                    Text("Done")
                }
            }
        )
    }
}

private fun formatStorageBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
        else -> String.format(java.util.Locale.US, "%.0f KB", kb)
    }
}

private const val DEVELOPER_EMAIL = "flexflycompany.in@gmail.com"
private const val DEVELOPER_UPI_ID = "gaashutoshgupta52-2@okaxis"

private fun sendEmail(
    context: Context,
    recipient: String,
    subject: String,
    body: String = ""
) {
    try {
        val mailtoUri = Uri.parse("mailto:$recipient?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        val emailIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooserIntent = Intent.createChooser(emailIntent, "Send Email via...").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooserIntent)
    } catch (_: Exception) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Developer Email", recipient))
            Toast.makeText(
                context,
                "No email app found. Email copied to clipboard: $recipient",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Please contact: $recipient",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

@Composable
private fun SongHistoryDialog(
    playedHistory: List<PlayedSongHistoryEntity>,
    onPlaySong: (PlayedSongHistoryEntity) -> Unit,
    onDeleteSong: (String) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Clear Listening History?") },
            text = { Text("This will clear your played songs history from the last 15 days.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (ThemeState.isLiquidGlassTheme) {
                LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.background
            ) {
                Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Song History",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${playedHistory.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Played in last 15 days",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { showClearConfirmDialog = true },
                            enabled = playedHistory.isNotEmpty()
                        ) {
                            Text(
                                text = "Clear all",
                                color = if (playedHistory.isNotEmpty()) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                if (playedHistory.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "No songs played in the last 15 days",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Songs you play or download will appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(playedHistory.size, key = { i -> "settings_history_${playedHistory[i].id}" }) { i ->
                            val song = playedHistory[i]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (ThemeState.isLiquidGlassTheme) {
                                            Modifier.liquidGlassSurface(
                                                borderRadius = 16.dp,
                                                tintColor = Color(0x4D0A140D),
                                                refractionStrength = 1.05f,
                                                dispersionStrength = 1.0f,
                                                elevation = 8.dp
                                            )
                                        } else {
                                            Modifier
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                        }
                                    )
                                    .clickable { onPlaySong(song) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!song.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = song.thumbnailUrl,
                                            contentDescription = song.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!song.isOnline) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.FileDownloadDone,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Spacer(Modifier.width(2.dp))
                                                    Text(
                                                        text = "Downloaded",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Cloud,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Spacer(Modifier.width(2.dp))
                                                    Text(
                                                        text = "Online",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = "${song.artist.ifBlank { "Unknown" }} • ${formatRelativeTime(song.playedAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onPlaySong(song) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteSong(song.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove from history",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

private fun formatRelativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = (now - timestamp).coerceAtLeast(0L)
    val minutes = diff / (60 * 1000)
    val hours = diff / (60 * 60 * 1000)
    val days = diff / (24 * 60 * 60 * 1000)

    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days == 1L -> "Yesterday"
        days < 15 -> "${days}d ago"
        else -> "15d ago"
    }
}