package com.myplayer.app.ui.screens.nowplaying

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.myplayer.app.playback.AudioQualityInfo
import com.myplayer.app.ui.common.AlbumArtImage
import com.myplayer.app.ui.myplayer.*
import com.myplayer.app.ui.theme.*
import kotlinx.coroutines.launch

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface NowPlayingStudioSettingsEntryPoint {
    fun studioSettingsStore(): com.myplayer.app.data.preferences.StudioSettingsStore
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    title: String?,
    artist: String?,
    artUri: String?,
    durationMs: Long,
    isPlaying: Boolean,
    positionState: State<Long>,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onBackClick: () -> Unit,
    sleepTimerRemaining: Long = -1L,
    sleepTimerPauseWhenSongEnd: Boolean = false,
    sleepTimerFadeSeconds: Int = 45,
    sleepTimerStopAfterSong: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onStartSleepTimer: (Int) -> Unit = {},
    onStartEndOfTrackSleepTimer: () -> Unit = {},
    onSleepFadeSecondsChange: (Int) -> Unit = {},
    onSleepStopAfterSongChange: (Boolean) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    isShuffleOn: Boolean = false,
    onToggleShuffle: () -> Unit = {},
    repeatMode: Int = 0,
    onCycleRepeatMode: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    canDownload: Boolean = true,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onDownloadClick: () -> Unit = {},
    onRemoveDownloadClick: () -> Unit = {},
    onExportAudioFileClick: (String) -> Unit = {},
    audioQuality: AudioQualityInfo = AudioQualityInfo(),
    btCodecTelemetry: com.myplayer.app.playback.BluetoothCodecTelemetry = com.myplayer.app.playback.BluetoothCodecTelemetry(),
    automixTelemetry: com.myplayer.app.playback.automix.AutoMixTelemetry = com.myplayer.app.playback.automix.AutoMixTelemetry(),
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
    queue: List<com.myplayer.app.data.local.entity.SongEntity> = emptyList(),
    onPlayQueueIndex: (Int) -> Unit = {},
    onRemoveQueueItem: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onPlayNextInQueue: (Int) -> Unit = {},
    myplayerState: MyPlayerUiStateHolder = rememberMyPlayerUiStateHolder(),
    onOpenCustomizeStyles: () -> Unit = {},
    onOpenStemStudio: () -> Unit = {},
    currentLocalPath: String? = null,
    onOpenRingtoneDialog: (() -> Unit)? = null,
    phoneHiResSampleRateHz: Int = 0,
    onSelectPhoneHiResSampleRate: (Int) -> Unit = {}
) {
    var showSleepTimer by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var showQualityDetails by remember { mutableStateOf(false) }
    var showCustomLyricsDialog by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showLyricsDialog by remember { mutableStateOf(false) }
    var showMultiOutputStudio by remember { mutableStateOf(false) }
    var showRingtoneDialog by remember { mutableStateOf(false) }
    var overlayMode by remember { mutableStateOf(NowPlayingOverlayMode.PLAYER) }

    BackHandler(enabled = overlayMode != NowPlayingOverlayMode.PLAYER) {
        overlayMode = NowPlayingOverlayMode.PLAYER
    }



    val hasSong = !title.isNullOrBlank()
    val duration = durationMs.coerceAtLeast(0L)

    val positionMs = positionState.value

    val liveUsbStatus by com.myplayer.app.playback.BitPerfectUsbController.liveStatus.collectAsState()
    val selectedPhoneRate = com.myplayer.app.data.preferences.PhoneHiResSampleRate.fromHz(phoneHiResSampleRateHz)
    val effectiveOutputSampleRateHz = com.myplayer.app.data.preferences.PhoneHiResSampleRate.resolveEffectiveOutputSampleRateHz(
        sourceSampleRateHz = audioQuality.sampleRateHz,
        selected = selectedPhoneRate,
        usbBitPerfectActive = liveUsbStatus.bitPerfectActive,
        usbActiveSampleRateHz = liveUsbStatus.activeSampleRateHz
    )
    val effectiveAudioQuality = remember(audioQuality, effectiveOutputSampleRateHz) {
        audioQuality.copy(sampleRateHz = effectiveOutputSampleRateHz)
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isTabletLayout = configuration.screenWidthDp >= 600 ||
        configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    val pendingNowPlayingAction = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingNowPlayingAction
    val pendingLyricsScript = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingLyricsScript
    LaunchedEffect(pendingNowPlayingAction, pendingLyricsScript) {
        val scriptName = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeLyricsScript()
        if (!scriptName.isNullOrBlank()) {
            runCatching { com.myplayer.app.data.lyrics.LyricsScript.valueOf(scriptName) }
                .getOrNull()
                ?.let { lyricsViewModel.setScriptMode(it) }
        }
        when (com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeNowPlayingAction()) {
            "LYRICS" -> {
                if (isTabletLayout && myplayerState.playerStyle == PlayerStyleMode.RADIAL_MYPLAYER) {
                    showLyricsDialog = true
                } else {
                    overlayMode = NowPlayingOverlayMode.LYRICS
                }
            }
            "QUEUE" -> overlayMode = NowPlayingOverlayMode.QUEUE
            "SLEEPTIMER" -> showSleepTimer = true
            "QUALITY" -> showQualityDetails = true
        }
    }

    if (showRingtoneDialog) {
        com.myplayer.app.ui.components.RingtoneDialog(
            localPathOrUri = currentLocalPath,
            title = title,
            artist = artist,
            onDismiss = { showRingtoneDialog = false }
        )
    }

    if (showSleepTimer) {
        SleepTimerDialog(
            currentRemaining = sleepTimerRemaining,
            pauseWhenSongEnd = sleepTimerPauseWhenSongEnd,
            fadeOutSeconds = sleepTimerFadeSeconds,
            stopAfterSong = sleepTimerStopAfterSong,
            onFadeOutSecondsChange = onSleepFadeSecondsChange,
            onStopAfterSongChange = onSleepStopAfterSongChange,
            onStartEndOfTrack = { onStartEndOfTrackSleepTimer(); showSleepTimer = false },
            onDismiss = { showSleepTimer = false },
            onStart = { minutes -> onStartSleepTimer(minutes); showSleepTimer = false },
            onCancel = { onCancelSleepTimer(); showSleepTimer = false }
        )
    }

    if (showLyricsDialog) {
        val lyricsState by lyricsViewModel.lyricsState.collectAsStateWithLifecycle()
        val lyricsPositionState = lyricsViewModel.currentPosition.collectAsStateWithLifecycle()
                ModalBottomSheet(
                    onDismissRequest = { showLyricsDialog = false },
                    containerColor = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
                    dragHandle = null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassDialogSurface(
                                borderRadius = 28.dp,
                                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                            )
                            .padding(16.dp)
                    ) {
                LyricsTab(
                    lyricsState = lyricsState,
                    positionMs = lyricsPositionState,
                    onSeek = onSeek,
                    onAddCustomLyrics = { showCustomLyricsDialog = true },
                    onRetryLyrics = { lyricsViewModel.retryLyrics() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                )
            }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remove Download?") },
            text = { Text("This will remove the downloaded audio from your device.") },
            confirmButton = {
                TextButton(
                    onClick = { onRemoveDownloadClick(); showRemoveConfirm = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancel") }
            },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showQualityDetails) {
        SignalPathInspectorDialog(
            qualityInfo = audioQuality,
            eqEnabled = myplayerState.eqEnabled,
            spatialEnabled = myplayerState.spatialAudioEnabled,
            usbStatus = liveUsbStatus,
            phoneHiResSampleRateHz = phoneHiResSampleRateHz,
            onSelectPhoneHiResSampleRate = onSelectPhoneHiResSampleRate,
            onDismiss = { showQualityDetails = false }
        )
    }

    if (showMultiOutputStudio && com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
        com.myplayer.app.ui.opentune.OpenTuneMultiOutputStudioDialog(
            onDismiss = { showMultiOutputStudio = false }
        )
    }

    val keepAwakeLyrics by lyricsViewModel.keepScreenAwakeLyrics.collectAsStateWithLifecycle()
    val studioSnapshot = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
    val localView = androidx.compose.ui.platform.LocalView.current
    val localContext = androidx.compose.ui.platform.LocalContext.current
    val nowPlayingScope = rememberCoroutineScope()
    val studioSettingsStore = remember(localContext) {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                localContext.applicationContext,
                NowPlayingStudioSettingsEntryPoint::class.java
            ).studioSettingsStore()
        }.getOrNull()
    }
    val activeQueueSong = remember(queue, title, artist, currentLocalPath) {
        queue.firstOrNull { song ->
            (!currentLocalPath.isNullOrBlank() && song.path == currentLocalPath) ||
                (!title.isNullOrBlank() && song.title == title && (artist.isNullOrBlank() || song.artist == artist))
        }
    }
    val hideSongId = remember(activeQueueSong, currentLocalPath, title) {
        activeQueueSong?.let { it.videoId?.takeIf { v -> v.isNotBlank() } ?: it.id }
            ?.takeIf { it.isNotBlank() }
            ?: currentLocalPath?.takeIf { it.isNotBlank() }
            ?: title?.trim()?.takeIf { it.isNotBlank() }
    }
    val cleanArtistName = artist?.trim().orEmpty()
    val shouldKeepScreenOn = keepAwakeLyrics || studioSnapshot.keepScreenOn
    DisposableEffect(shouldKeepScreenOn) {
        localView.keepScreenOn = shouldKeepScreenOn
        onDispose { localView.keepScreenOn = false }
    }
    DisposableEffect(studioSnapshot.hideStatusBarOnFullscreen) {
        val activity = generateSequence(localContext) { (it as? android.content.ContextWrapper)?.baseContext }
            .firstOrNull { it is android.app.Activity } as? android.app.Activity
        val window = activity?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, localView) }
        if (studioSnapshot.hideStatusBarOnFullscreen && controller != null) {
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            if (studioSnapshot.hideStatusBarOnFullscreen && controller != null) {
                controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    if (showCustomLyricsDialog) {
        val lyricsState by lyricsViewModel.lyricsState.collectAsStateWithLifecycle()
        val currentLyrics = when (val state = lyricsState) {
            is LyricsUiState.Found -> state.result.syncedLyrics ?: state.result.plainLyrics ?: ""
            else -> ""
        }
        val isCustomPresent = lyricsState is LyricsUiState.Found
        CustomLyricsDialog(
            initialLyrics = currentLyrics,
            trackTitle = title,
            trackArtist = artist,
            onDismiss = { showCustomLyricsDialog = false },
            onSave = { lyricsViewModel.saveCustomLyrics(it) },
            onDelete = if (isCustomPresent) ({ lyricsViewModel.deleteLyrics() }) else null
        )
    }

    val showTabletRadial = !studioSnapshot.useStudioPlayerDesign &&
        isTabletLayout && myplayerState.playerStyle == PlayerStyleMode.RADIAL_MYPLAYER
    Box(modifier = Modifier.fillMaxSize()) {
        if (studioSnapshot.useStudioPlayerDesign) {
            com.myplayer.app.ui.screens.nowplaying.studio.StudioNowPlayingScreen(
                title = title,
                artist = artist,
                artUri = artUri,
                durationMs = duration,
                positionMs = positionMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onSeek = onSeek,
                onBackClick = onBackClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onOptionsClick = { showMoreSheet = true },
                onOpenQueue = { overlayMode = NowPlayingOverlayMode.QUEUE },
                onOpenLyrics = { overlayMode = NowPlayingOverlayMode.LYRICS },
                audioQuality = effectiveAudioQuality,
                onQualityBadgeClick = { showQualityDetails = true },
                studioSnapshot = studioSnapshot,
                showInternalDockButtons = false,
                modifier = Modifier.fillMaxSize()
            )
        } else if (showTabletRadial) {
            TabletPlayerScreen(
                title = title,
                artist = artist,
                artUri = artUri,
                durationMs = duration,
                positionMs = positionMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                queue = queue,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onSeek = onSeek,
                onBackClick = onBackClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onPlayQueueIndex = onPlayQueueIndex,
                onSleepTimerClick = { showSleepTimer = true },
                onAudioQualityClick = { showQualityDetails = true },
                onOptionsClick = { showMoreSheet = true },
                onLyricsClick = { showLyricsDialog = true }
            )
        } else if (ThemeState.isCrimsonTheme || myplayerState.playerStyle == PlayerStyleMode.RADIAL_MYPLAYER) {
            NowPlayingVisual(
                title = title,
                artist = artist,
                artUri = artUri,
                durationMs = duration,
                positionMs = positionMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleEnabled = isShuffleOn,
                repeatMode = repeatMode,
                onPlayPause = onPlayPauseClick,
                onPrevious = onPreviousClick,
                onNext = onNextClick,
                onSeek = onSeek,
                onFavorite = onToggleFavorite,
                onShuffle = onToggleShuffle,
                onRepeat = onCycleRepeatMode,
                onBack = onBackClick,
                onOptions = { showMoreSheet = true },
                onOpenQueue = { overlayMode = NowPlayingOverlayMode.QUEUE },
                audioQuality = effectiveAudioQuality,
                btCodecTelemetry = btCodecTelemetry,
                onQualityBadgeClick = { showQualityDetails = true },
                lyricsContent = {
                    val lyricsState by lyricsViewModel.lyricsState.collectAsStateWithLifecycle()
                    val lyricsPositionState = lyricsViewModel.currentPosition.collectAsStateWithLifecycle()
                    LyricsTab(
                        lyricsState = lyricsState,
                        positionMs = lyricsPositionState,
                        onSeek = onSeek,
                        onAddCustomLyrics = { showCustomLyricsDialog = true },
                        onRetryLyrics = { lyricsViewModel.retryLyrics() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(450.dp)
                    )
                }
            )
        } else {
            // Saved MyPlayer style (Turntable/Poster/Timeline/Lyrics Stage/Default) —
            // switches live the moment "Set Style" is pressed in the picker.
            MyPlayerMultiStyleNowPlayingScreen(
                myplayerState = myplayerState,
                title = title,
                artist = artist,
                artUri = artUri,
                durationMs = duration,
                isPlaying = isPlaying,
                positionState = positionState,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onSeek = onSeek,
                onBackClick = onBackClick,
                sleepTimerRemaining = sleepTimerRemaining,
                sleepTimerPauseWhenSongEnd = sleepTimerPauseWhenSongEnd,
                sleepTimerFadeSeconds = sleepTimerFadeSeconds,
                sleepTimerStopAfterSong = sleepTimerStopAfterSong,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onStartSleepTimer = onStartSleepTimer,
                onStartEndOfTrackSleepTimer = onStartEndOfTrackSleepTimer,
                onSleepFadeSecondsChange = onSleepFadeSecondsChange,
                onSleepStopAfterSongChange = onSleepStopAfterSongChange,
                onCancelSleepTimer = onCancelSleepTimer,
                isShuffleOn = isShuffleOn,
                onToggleShuffle = onToggleShuffle,
                repeatMode = repeatMode,
                onCycleRepeatMode = onCycleRepeatMode,
                onNavigateToSettings = onNavigateToSettings,
                canDownload = canDownload,
                isDownloaded = isDownloaded,
                isDownloading = isDownloading,
                onDownloadClick = onDownloadClick,
                onRemoveDownloadClick = onRemoveDownloadClick,
                onExportAudioFileClick = onExportAudioFileClick,
                audioQuality = effectiveAudioQuality,
                btCodecTelemetry = btCodecTelemetry,
                automixTelemetry = automixTelemetry,
                lyricsViewModel = lyricsViewModel,
                onOpenCustomizeStyles = onOpenCustomizeStyles,
                onOpenQueue = { overlayMode = NowPlayingOverlayMode.QUEUE },
                onOpenRingtoneDialog = onOpenRingtoneDialog ?: { showRingtoneDialog = true }
            )
        }

        // Options Dropdown Menu anchored at top right
        if (showMoreSheet) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 14.dp, end = 22.dp)
                    .wrapContentSize(Alignment.TopEnd)
            ) {
                DropdownMenu(
                    expanded = showMoreSheet,
                    onDismissRequest = { showMoreSheet = false },
                    containerColor = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .liquidGlassDialogSurface(borderRadius = 18.dp)
                        .then(if (!ThemeState.isLiquidGlassTheme) Modifier.background(MaterialTheme.colorScheme.surfaceContainer) else Modifier)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (queue.isNotEmpty()) "Up Next / Queue (${queue.size})" else "Up Next / Queue",
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Filled.QueueMusic,
                                null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = { showMoreSheet = false; overlayMode = NowPlayingOverlayMode.QUEUE }
                    )
                    if (hasSong && canDownload) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when {
                                        isDownloaded -> "Remove Offline Download"
                                        isDownloading -> "Downloading..."
                                        else -> "Download Offline"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isDownloaded) Icons.Filled.CheckCircle else Icons.Filled.Download,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showMoreSheet = false
                                if (isDownloaded) showRemoveConfirm = true else if (!isDownloading) onDownloadClick()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Download MP3 File (Save to Phone)",
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.AudioFile,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                showMoreSheet = false
                                onExportAudioFileClick("mp3")
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Download M4A File (Save to Phone)",
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.SaveAlt,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                showMoreSheet = false
                                onExportAudioFileClick("m4a")
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Sleep Timer", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { showMoreSheet = false; showSleepTimer = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Set as Ringtone / Alarm", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { showMoreSheet = false; (onOpenRingtoneDialog ?: { showRingtoneDialog = true })() }
                    )
                    if (com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
                        DropdownMenuItem(
                            text = { Text("Multi-Output & Separate Sound (Speaker / Buds)", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.Speaker, null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = { showMoreSheet = false; showMultiOutputStudio = true }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("AI 4-Stem Studio (Vocals • Drums • Bass)", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { showMoreSheet = false; onOpenStemStudio() }
                    )
                    DropdownMenuItem(
                        text = { Text("Audio Quality (${effectiveAudioQuality.displayBadge})", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.GraphicEq, null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { showMoreSheet = false; showQualityDetails = true }
                    )
                    if (hasSong && !hideSongId.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = { Text("Hide Song", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.VisibilityOff, null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = {
                                showMoreSheet = false
                                val targetId = hideSongId
                                val currentSnap = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                    localContext,
                                    currentSnap.copy(hiddenSongIds = currentSnap.hiddenSongIds + targetId)
                                )
                                nowPlayingScope.launch {
                                    runCatching { studioSettingsStore?.addHiddenSongId(targetId) }
                                }
                                android.widget.Toast.makeText(
                                    localContext,
                                    "Song hidden",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                onNextClick()
                            }
                        )
                    }
                    if (hasSong && cleanArtistName.isNotBlank() && !cleanArtistName.equals("Unknown Artist", ignoreCase = true)) {
                        DropdownMenuItem(
                            text = { Text("Block Artist", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMoreSheet = false
                                val currentSnap = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                    localContext,
                                    currentSnap.copy(blockedArtists = currentSnap.blockedArtists + cleanArtistName)
                                )
                                nowPlayingScope.launch {
                                    runCatching { studioSettingsStore?.addBlockedArtist(cleanArtistName) }
                                }
                                android.widget.Toast.makeText(
                                    localContext,
                                    "Blocked $cleanArtistName",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Settings", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Settings, null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { showMoreSheet = false; onNavigateToSettings() }
                    )
                }
            }
        }

        if (!showTabletRadial) {
            NowPlayingInlineOverlay(
                overlayMode = overlayMode,
                title = title,
                artist = artist,
                artUri = artUri,
                durationMs = duration,
                positionMs = positionMs,
                isPlaying = isPlaying,
                queue = queue,
                onPlayPauseClick = onPlayPauseClick,
                onPreviousClick = onPreviousClick,
                onNextClick = onNextClick,
                onSeek = onSeek,
                onOptionsClick = { showMoreSheet = true },
                onCloseOverlay = { overlayMode = NowPlayingOverlayMode.PLAYER },
                onPlayQueueIndex = { idx -> onPlayQueueIndex(idx) },
                onRemoveQueueItem = onRemoveQueueItem,
                onMoveQueueItem = onMoveQueueItem,
                onPlayNextInQueue = onPlayNextInQueue,
                lyricsContent = {
                    val lyricsState by lyricsViewModel.lyricsState.collectAsStateWithLifecycle()
                    val lyricsPositionState = lyricsViewModel.currentPosition.collectAsStateWithLifecycle()
                    LyricsTab(
                        lyricsState = lyricsState,
                        positionMs = lyricsPositionState,
                        onSeek = onSeek,
                        onAddCustomLyrics = { showCustomLyricsDialog = true },
                        onRetryLyrics = { lyricsViewModel.retryLyrics() },
                        modifier = Modifier.fillMaxSize()
                    )
                },
                modifier = Modifier.fillMaxSize()
            )

            NowPlayingBottomDockBar(
                overlayMode = overlayMode,
                queueCount = queue.size,
                onToggleLyrics = {
                    overlayMode = if (overlayMode == NowPlayingOverlayMode.LYRICS) {
                        NowPlayingOverlayMode.PLAYER
                    } else {
                        NowPlayingOverlayMode.LYRICS
                    }
                },
                onToggleQueue = {
                    overlayMode = if (overlayMode == NowPlayingOverlayMode.QUEUE) {
                        NowPlayingOverlayMode.PLAYER
                    } else {
                        NowPlayingOverlayMode.QUEUE
                    }
                },
                onOutputClick = { showQualityDetails = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
fun SleepTimerDialog(
    currentRemaining: Long,
    pauseWhenSongEnd: Boolean = false,
    fadeOutSeconds: Int = 45,
    stopAfterSong: Boolean = false,
    onFadeOutSecondsChange: (Int) -> Unit = {},
    onStopAfterSongChange: (Boolean) -> Unit = {},
    onStartEndOfTrack: () -> Unit = {},
    onDismiss: () -> Unit,
    onStart: (Int) -> Unit,
    onCancel: () -> Unit
) {
    val options = listOf(5, 10, 15, 30, 45, 60)
    val fadeOptions = listOf(0, 30, 45, 60)
    val isActive = currentRemaining > 0 || pauseWhenSongEnd

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (ThemeState.isLiquidGlassTheme) Color(0xD80A140E) else MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = { Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (isActive) "Sleep Timer Active" else "Set Sleep Timer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pauseWhenSongEnd && currentRemaining <= 0) {
                    Text(
                        text = "Pausing smoothly when the current song ends",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else if (currentRemaining > 0) {
                    val suffix = if (stopAfterSong) " + end of track" else ""
                    Text(
                        text = "Pausing in ${currentRemaining / 60}m ${currentRemaining % 60}s$suffix",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text("Select duration or finish cleanly after the current track.")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { minutes ->
                                OutlinedButton(
                                    onClick = { onStart(minutes) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .brutalistShadow(offsetX = 2.5.dp, offsetY = 2.5.dp)
                                        .liquidGlassPill(shape = themeShape(12.dp), borderRadius = 12.dp),
                                    shape = themeShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (ThemeState.isCrimsonTheme) Color.White else Color.Transparent,
                                        contentColor = if (ThemeState.isLiquidGlassTheme) Color.White else MaterialTheme.colorScheme.primary
                                    ),
                                    border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, CardBorderOlive)
                                ) {
                                    Text("${minutes}m", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onStartEndOfTrack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .brutalistShadow(offsetX = 2.5.dp, offsetY = 2.5.dp)
                            .liquidGlassPill(shape = themeShape(12.dp), borderRadius = 12.dp),
                        shape = themeShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (ThemeState.isCrimsonTheme) Color.White else Color.Transparent,
                            contentColor = if (ThemeState.isLiquidGlassTheme) Color.White else MaterialTheme.colorScheme.primary
                        ),
                        border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, CardBorderOlive)
                    ) {
                        Text("Stop After Current Song", fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Finish playing current song",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = stopAfterSong,
                        onCheckedChange = onStopAfterSongChange
                    )
                }
                Text("Smooth fade-out", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    fadeOptions.forEach { sec ->
                        FilterChip(
                            selected = fadeOutSeconds == sec,
                            onClick = { onFadeOutSecondsChange(sec) },
                            label = { Text(if (sec == 0) "Off" else "${sec}s") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isActive) {
                    TextButton(onClick = onCancel, colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF5252))) {
                        Text("Cancel Timer")
                    }
                }
                TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    Text("Close")
                }
            }
        }
    )
}

fun formatDuration(durationMs: Long): String {
    val s = durationMs / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun CustomLyricsDialog(
    initialLyrics: String = "",
    trackTitle: String?,
    trackArtist: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var text by remember(initialLyrics) { mutableStateOf(initialLyrics) }
    val clipboardManager = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (ThemeState.isLiquidGlassTheme) Color(0xD80A140E) else MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Icon(
                Icons.Filled.EditNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Add Custom Lyrics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (!trackTitle.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$trackTitle ${if (!trackArtist.isNullOrBlank()) "• $trackArtist" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Enter or paste plain text lyrics or synced LRC lines (e.g. [00:15.20] line):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = {
                        Text(
                            "Paste lyrics here...\n\nPlain text or [mm:ss.xx] timestamped lines supported.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    shape = themeShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = CardBorderOlive,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val clip = clipboardManager.getText()?.text
                            if (!clip.isNullOrBlank()) {
                                text = clip
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste from Clipboard", style = MaterialTheme.typography.labelMedium)
                    }

                    if (text.isNotBlank()) {
                        Text(
                            text = "${text.lines().size} lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (text.isNotBlank()) {
                        onSave(text)
                        onDismiss()
                    }
                },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContentColor = TextMuted
                ),
                shape = themeShape(10.dp),
                border = if (ThemeState.isCrimsonTheme) BorderStroke(2.dp, CrimsonDayInk) else null,
                modifier = Modifier.brutalistShadow(offsetX = 2.5.dp, offsetY = 2.5.dp)
            ) {
                Text("Save Lyrics", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete()
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF5252))
                    ) {
                        Text("Remove")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}