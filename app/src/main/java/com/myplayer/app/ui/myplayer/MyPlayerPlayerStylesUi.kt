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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPlayerMultiStyleNowPlayingScreen(



    myplayerState: MyPlayerUiStateHolder,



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



    automixTelemetry: com.myplayer.app.playback.automix.AutoMixTelemetry =
        com.myplayer.app.playback.automix.AutoMixTelemetry(),



    btCodecTelemetry: com.myplayer.app.playback.BluetoothCodecTelemetry =
        com.myplayer.app.playback.BluetoothCodecTelemetry(),



    onOpenCustomizeStyles: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenRingtoneDialog: (() -> Unit)? = null,



    styleOverride: PlayerStyleMode? = null,



    isPreviewMode: Boolean = false,



    lyricsViewModel: LyricsViewModel? = if (isPreviewMode) null else hiltViewModel()



) {



    val activeStyle = styleOverride ?: myplayerState.playerStyle







    // ── Day/Night bridge: custom player styles flip with the app-wide theme ──
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val isDarkPlayer = ThemeState.isDarkMode || isLiquidGlass
    val onBg = if (isDarkPlayer) Color.White else CharcoalPrimary
    val myplayerSec = if (isDarkPlayer) MyPlayerTextSecondary else SlateSecondary



    val positionMs = positionState.value.coerceAtLeast(0L)



    val safeDuration = if (durationMs > 0L) durationMs else 1L



    val progress = (positionMs.toFloat() / safeDuration.toFloat()).let {



        if (it.isNaN() || it.isInfinite()) 0f else it.coerceIn(0f, 1f)



    }



    val hasSong = !title.isNullOrBlank()







    var showSleepTimer by remember { mutableStateOf(false) }



    var showRemoveConfirm by remember { mutableStateOf(false) }



    var showQualityDetails by remember { mutableStateOf(false) }

    var showAutoMixPopup by remember { mutableStateOf(false) }



    var showCustomLyricsDialog by remember { mutableStateOf(false) }



    var showLyricsBottomSheet by remember { mutableStateOf(false) }



    var showOptionsMenu by remember { mutableStateOf(false) }







    // Observe real synced lyrics from LyricsViewModel (when not in static style-picker preview)



    val lyricsState = lyricsViewModel?.lyricsState?.collectAsStateWithLifecycle()?.value



    val lyricsPositionState = lyricsViewModel?.currentPosition?.collectAsStateWithLifecycle()



        ?: positionState







    // Extract current active lyric line for the compact bottom lyrics pill on Default/Turntable/Poster



    val currentLyricSnippet = remember(lyricsState, positionMs) {



        when (val st = lyricsState) {



            is LyricsUiState.Loading -> "Loading lyrics..."



            is LyricsUiState.Found -> {
                val currentPositionMs = positionMs
                val currentLine = st.syncedLines.lastOrNull { it.timestampMs <= currentPositionMs }?.text
                    ?: parseCurrentSyncedLine(st.result.syncedLyrics, currentPositionMs)
                currentLine.ifBlank { st.result.plainLyrics?.lines()?.firstOrNull { it.isNotBlank() } ?: "Tap to view lyrics" }
            }



            else -> "No lyrics found • Tap to add lyrics"



        }



    }







    // Dialogs (Audio Quality, Sleep Timer, Remove Download, Custom Lyrics, Full Lyrics Sheet)



    if (!isPreviewMode) {



        if (showQualityDetails) {
            val liveUsbStatus by com.myplayer.app.playback.BitPerfectUsbController.liveStatus.collectAsState()
            com.myplayer.app.ui.screens.nowplaying.SignalPathInspectorDialog(
                qualityInfo = audioQuality,
                eqEnabled = myplayerState.eqEnabled,
                spatialEnabled = myplayerState.spatialAudioEnabled,
                usbStatus = liveUsbStatus,
                onDismiss = { showQualityDetails = false }
            )
        }

        if (showAutoMixPopup && automixTelemetry.phase != com.myplayer.app.playback.automix.AutoMixPhase.IDLE) {
            com.myplayer.app.ui.screens.nowplaying.AutoMixPopupDialog(
                telemetry = automixTelemetry,
                onDismiss = { showAutoMixPopup = false }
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







        if (showRemoveConfirm) {



            AlertDialog(



                onDismissRequest = { showRemoveConfirm = false },



                containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(if (isDarkPlayer) MyPlayerSurface else PureWhite),



                titleContentColor = onBg,



                textContentColor = myplayerSec,



                title = { Text("Remove Download?") },



                text = { Text("This will remove the downloaded audio from your device.") },



                confirmButton = {



                    TextButton(



                        onClick = { onRemoveDownloadClick(); showRemoveConfirm = false },



                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF5252))



                    ) { Text("Remove") }



                },



                dismissButton = {



                    TextButton(onClick = { showRemoveConfirm = false }) {



                        Text("Cancel", color = myplayerSec)



                    }



                }



            )



        }







        if (showCustomLyricsDialog && lyricsViewModel != null) {



            val currentLyricsText = when (val st = lyricsState) {



                is LyricsUiState.Found -> st.result.syncedLyrics ?: st.result.plainLyrics ?: ""



                else -> ""



            }



            CustomLyricsDialog(



                initialLyrics = currentLyricsText,



                trackTitle = title,



                trackArtist = artist,



                onDismiss = { showCustomLyricsDialog = false },



                onSave = { customText -> lyricsViewModel.saveCustomLyrics(customText) },



                onDelete = if (lyricsState is LyricsUiState.Found) {



                    { lyricsViewModel.deleteLyrics() }



                } else null



            )



        }







        if (showOptionsMenu) {



            Box(



                modifier = Modifier



                    .fillMaxWidth()



                    .statusBarsPadding()



                    .padding(top = 14.dp, end = 22.dp)



                    .wrapContentSize(Alignment.TopEnd)



            ) {



                DropdownMenu(
                    expanded = showOptionsMenu,
                    onDismissRequest = { showOptionsMenu = false },
                    containerColor = if (isLiquidGlass) Color.Transparent else if (isDarkPlayer) MyPlayerSurface else PureWhite,
                    modifier = Modifier.liquidGlassDialogSurface(borderRadius = 18.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Up Next / Queue", color = onBg) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = onBg) },
                        onClick = { showOptionsMenu = false; onOpenQueue() }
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



                                    color = onBg



                                )



                            },



                            leadingIcon = {



                                Icon(



                                    if (isDownloaded) Icons.Filled.CheckCircle else Icons.Filled.Download,



                                    contentDescription = null,



                                    tint = NeonLimePrimary



                                )



                            },



                            onClick = {

                                showOptionsMenu = false

                                if (isDownloaded) showRemoveConfirm = true else if (!isDownloading) onDownloadClick()

                            }

                        )

                        DropdownMenuItem(
                            text = { Text("Download MP3 File (Save to Phone)", color = onBg) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.AudioFile,
                                    contentDescription = null,
                                    tint = NeonLimePrimary
                                )
                            },
                            onClick = {
                                showOptionsMenu = false
                                onExportAudioFileClick("mp3")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Download M4A File (Save to Phone)", color = onBg) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.SaveAlt,
                                    contentDescription = null,
                                    tint = NeonLimePrimary
                                )
                            },
                            onClick = {
                                showOptionsMenu = false
                                onExportAudioFileClick("m4a")
                            }
                        )

                    }



                    DropdownMenuItem(



                        text = { Text("Sleep Timer", color = onBg) },



                        leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null, tint = NeonLimePrimary) },



                        onClick = {



                            showOptionsMenu = false



                            showSleepTimer = true



                        }



                    )
                    if (onOpenRingtoneDialog != null) {
                        DropdownMenuItem(
                            text = { Text("Set as Ringtone / Alarm", color = onBg) },
                            leadingIcon = { Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = NeonLimePrimary) },
                            onClick = {
                                showOptionsMenu = false
                                onOpenRingtoneDialog()
                            }
                        )
                    }



                    DropdownMenuItem(



                        text = { Text("Audio Details", color = onBg) },



                        leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = NeonLimePrimary) },



                        onClick = {



                            showOptionsMenu = false



                            showQualityDetails = true



                        }



                    )



                    DropdownMenuItem(



                        text = { Text("Settings", color = myplayerSec) },



                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = myplayerSec) },



                        onClick = {



                            showOptionsMenu = false



                            onNavigateToSettings()



                        }



                    )



                }



            }



        }







        if (showLyricsBottomSheet && lyricsViewModel != null && activeStyle != PlayerStyleMode.RADIAL_MYPLAYER) {



            ModalBottomSheet(
                onDismissRequest = { showLyricsBottomSheet = false },
                containerColor = if (isLiquidGlass) Color.Transparent else if (isDarkPlayer) MyPlayerBlack else PureWhite,
                contentColor = onBg,
                dragHandle = if (isLiquidGlass) null else ({ BottomSheetDefaults.DragHandle() })
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassDialogSurface(
                            borderRadius = 28.dp,
                            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .navigationBarsPadding()
                ) {



                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.SpaceBetween,



                        verticalAlignment = Alignment.CenterVertically



                    ) {



                        Column(modifier = Modifier.weight(1f)) {



                            Text(



                                text = title ?: "Lyrics",



                                fontSize = 18.sp,



                                fontWeight = FontWeight.Bold,



                                color = onBg,



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis



                            )



                            Text(



                                text = artist ?: "",



                                fontSize = 13.sp,



                                color = myplayerSec,



                                maxLines = 1



                            )



                        }



                        TextButton(onClick = {



                            showLyricsBottomSheet = false



                            showCustomLyricsDialog = true



                        }) {



                            Icon(Icons.Default.EditNote, contentDescription = null, tint = NeonLimePrimary)



                            Spacer(Modifier.width(4.dp))



                            Text("Edit Lyrics", color = NeonLimePrimary)



                        }



                    }



                    Spacer(Modifier.height(12.dp))



                    if (lyricsState != null) {



                        LyricsTab(



                            lyricsState = lyricsState,



                            positionMs = lyricsPositionState,



                            onSeek = onSeek,



                            onAddCustomLyrics = {



                                showLyricsBottomSheet = false



                                showCustomLyricsDialog = true



                            },
                            onRetryLyrics = { lyricsViewModel?.retryLyrics() },



                            modifier = Modifier



                                .fillMaxWidth()



                                .height(420.dp)



                        )



                    }



                    Spacer(Modifier.height(16.dp))



                }



            }



        }



    }







    when (activeStyle) {



        // ── STYLE 1: YOUR COMPLETE SIGNATURE MYPLAYER RADIAL SCREEN ──────────



        PlayerStyleMode.RADIAL_MYPLAYER -> {



            NowPlayingVisual(



                title = title,



                artist = artist,



                artUri = artUri,



                durationMs = safeDuration,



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



                onOptions = { showOptionsMenu = true },



                lyricsContent = {



                    if (!isPreviewMode && lyricsState != null) {



                        LyricsTab(



                            lyricsState = lyricsState,



                            positionMs = lyricsPositionState,



                            onSeek = onSeek,



                            onAddCustomLyrics = { showCustomLyricsDialog = true },
                            onRetryLyrics = { lyricsViewModel?.retryLyrics() },



                            modifier = Modifier



                                .fillMaxWidth()



                                .height(450.dp)



                        )



                    }



                }



            )



        }







                // ── STYLE 2: MYPLAYER DEFAULT STYLE (01:10 - 01:13, 01:39) ─────────────



        PlayerStyleMode.DEFAULT -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isLiquidGlass) Color.Transparent else if (isDarkPlayer) MyPlayerBlack else Color(0xFFF4F6F9))
            ) {
                MyPlayerAnimatedCanvasOverlay(enabled = myplayerState.enableAnimatedCanvas, isPlaying = isPlaying)
                MyPlayerAtmosphereBlurBox(state = myplayerState)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.60f)
                ) {
                    if (!com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.hidePlayerThumbnail) {
                        AlbumArtImage(
                            uri = artUri ?: "",
                            title = title,
                            artist = artist,
                            size = 500.dp,
                            shape = themeShape(0.dp),
                            iconSize = 96.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(if (isDarkPlayer) 0xFF141923 else 0xFFE6EAF0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = onBg.copy(alpha = 0.35f),
                                modifier = Modifier.size(88.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isLiquidGlass) {
                                        listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Transparent,
                                            Color(0x66060D09)
                                        )
                                    } else {
                                        listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Transparent,
                                            Color(if (isDarkPlayer) 0xFF08141E else 0xFFF4F6F9)
                                        )
                                    }
                                )
                            )
                    )
                }







                // Top Bar: Back Button on Left + Grab Handle Center + Sleep/Download on Right



                Row(



                    modifier = Modifier



                        .fillMaxWidth()



                        .statusBarsPadding()



                        .padding(horizontal = 20.dp, vertical = 12.dp),



                    horizontalArrangement = Arrangement.SpaceBetween,



                    verticalAlignment = Alignment.CenterVertically



                ) {



                    MyPlayerCircleIconButton(icon = Icons.Default.KeyboardArrowDown, onClick = onBackClick)



                    Box(



                        modifier = Modifier



                            .width(44.dp)



                            .height(4.dp)



                            .clip(CircleShape)



                            .background(onBg.copy(alpha = 0.45f))



                    )



                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {



                        MyPlayerCircleIconButton(



                            icon = if (isDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,



                            onClick = { if (isDownloaded) showRemoveConfirm = true else onDownloadClick() }



                        )



                        MyPlayerCircleIconButton(



                            icon = Icons.AutoMirrored.Filled.QueueMusic,



                            onClick = onOpenQueue



                        )



                        MyPlayerCircleIconButton(



                            icon = Icons.Default.MoreVert,



                            onClick = { showOptionsMenu = true }



                        )



                    }



                }







                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(
                            start = if (isLiquidGlass) 14.dp else 24.dp,
                            end = if (isLiquidGlass) 14.dp else 24.dp,
                            top = 12.dp,
                            bottom = if (isLiquidGlass && !isPreviewMode) 90.dp else 16.dp
                        )
                        .liquidGlassIfActive(borderRadius = 26.dp, tintColor = Color(0x4C0A140E))
                        .then(if (isLiquidGlass) Modifier.padding(horizontal = 16.dp, vertical = 14.dp) else Modifier)
                ) {



                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.SpaceBetween,



                        verticalAlignment = Alignment.CenterVertically



                    ) {



                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {



                            Row(verticalAlignment = Alignment.CenterVertically) {



                                Text(



                                    text = title ?: "No song playing",



                                    fontSize = 24.sp,



                                    fontWeight = FontWeight.ExtraBold,



                                    color = onBg,



                                    maxLines = 1,



                                    overflow = TextOverflow.Ellipsis,



                                    modifier = Modifier.weight(1f, fill = false)



                                )



                                if (myplayerState.audioFormatBadge) {
                                    Spacer(Modifier.width(8.dp))
                                    com.myplayer.app.ui.screens.nowplaying.AudioQualityMixBadge(
                                        telemetry = automixTelemetry,
                                        onOpenAutoMix = { showAutoMixPopup = true },
                                        onOpenQualityDetails = { showQualityDetails = true },
                                    ) {
                                        MyPlayerFormatBadge(audioQuality.format.ifBlank { "AAC" }, audioQuality.sampleRateHz)
                                    }
                                }
                                if (btCodecTelemetry.isConnected) {
                                    Spacer(Modifier.width(6.dp))
                                    MyPlayerBluetoothCodecBadge(telemetry = btCodecTelemetry)
                                }



                            }



                            Spacer(Modifier.height(2.dp))



                            Text(



                                text = artist ?: "",



                                fontSize = 15.sp,



                                color = onBg.copy(alpha = 0.72f),



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis



                            )



                        }







                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {



                            MyPlayerCircleIconButton(



                                icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,



                                onClick = onToggleFavorite



                            )



                            // Opens Lyrics Sheet (NOT Style Picker!)



                            MyPlayerCircleIconButton(



                                icon = Icons.Default.Lyrics,



                                onClick = { showLyricsBottomSheet = true }



                            )



                        }



                    }







                    Spacer(Modifier.height(14.dp))







                    com.myplayer.app.ui.screens.nowplaying.studio.StudioSliderBar(



                        value = progress,



                        onValueChange = { onSeek((it * safeDuration).toLong()) },



                        style = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.sliderStyle,



                        activeColor = onBg,



                        inactiveColor = onBg.copy(alpha = 0.22f),



                        thumbColor = onBg,



                        isPlaying = isPlaying



                    )



                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.SpaceBetween



                    ) {



                        Text(formatMs(positionMs), fontSize = 12.sp, color = onBg.copy(alpha = 0.75f))



                        Text(formatMs(safeDuration), fontSize = 12.sp, color = onBg.copy(alpha = 0.75f))



                    }







                    Spacer(Modifier.height(8.dp))







                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.SpaceBetween,



                        verticalAlignment = Alignment.CenterVertically



                    ) {



                        IconButton(onClick = onToggleShuffle) {



                            Icon(



                                Icons.Default.Shuffle,



                                null,



                                tint = if (isShuffleOn) NeonLimePrimary else onBg.copy(alpha = 0.55f)



                            )



                        }



                        IconButton(onClick = onPreviousClick, modifier = Modifier.size(56.dp)) {



                            Icon(Icons.Default.FastRewind, null, tint = onBg, modifier = Modifier.size(38.dp))



                        }



                        IconButton(onClick = onPlayPauseClick, modifier = Modifier.size(68.dp)) {



                            Icon(



                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,



                                null,



                                tint = onBg,



                                modifier = Modifier.size(48.dp)



                            )



                        }



                        IconButton(onClick = onNextClick, modifier = Modifier.size(56.dp)) {



                            Icon(Icons.Default.FastForward, null, tint = onBg, modifier = Modifier.size(38.dp))



                        }



                        IconButton(onClick = onCycleRepeatMode) {



                            Icon(



                                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,



                                null,



                                tint = if (repeatMode != 0) NeonLimePrimary else onBg.copy(alpha = 0.55f)



                            )



                        }



                    }







                    Spacer(Modifier.height(14.dp))







                    // Reserve clean bottom space for unified NowPlayingBottomDockBar (keep pill in style preview)
                    if (!isPreviewMode) {
                        if (!isLiquidGlass) Spacer(Modifier.height(82.dp))
                    } else Surface(
                        shape = themeShape(24.dp),
                        color = if (isLiquidGlass) Color.Transparent else onBg.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .liquidGlassPill(shape = themeShape(24.dp), borderRadius = 24.dp)
                            .clickable { showLyricsBottomSheet = true }
                    ) {



                        Row(



                            modifier = Modifier



                                .fillMaxSize()



                                .padding(horizontal = 20.dp),



                            verticalAlignment = Alignment.CenterVertically,



                            horizontalArrangement = Arrangement.SpaceBetween



                        ) {



                            Text(



                                text = currentLyricSnippet,



                                fontSize = 14.sp,



                                fontWeight = FontWeight.SemiBold,



                                color = onBg.copy(alpha = 0.85f),



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis,



                                modifier = Modifier.weight(1f)



                            )



                            Icon(



                                Icons.Default.KeyboardArrowUp,



                                contentDescription = "Expand Lyrics",



                                tint = onBg.copy(alpha = 0.7f)



                            )



                        }



                    }



                }



            }



        }







        // ── STYLE 3: MYPLAYER TURNTABLE STYLE (FIXED CENTER ALIGNMENT & LYRICS) ─



        PlayerStyleMode.TURNTABLE -> {



            val infinite = rememberInfiniteTransition(label = "turntableSpin")



            val vinylAngle by infinite.animateFloat(



                initialValue = 0f,



                targetValue = 360f,



                animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),



                label = "lpRotation"



            )



            val effectiveAngle = if (isPlaying) vinylAngle else 0f







            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isLiquidGlass) {
                            Modifier.background(Color.Transparent)
                        } else {
                            Modifier.background(
                                Brush.verticalGradient(
                                    listOf(
                                        if (isDarkPlayer) Color(0xFF0A141D) else Color(0xFFF8F9FB),
                                        if (isDarkPlayer) Color(0xFF071A24) else Color(0xFFEFF2F6),
                                        if (isDarkPlayer) Color(0xFF050A0E) else Color(0xFFE4E9EF)
                                    )
                                )
                            )
                        }
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {



                // Top Bar: Back Button on Left and Options on Right



                Row(



                    modifier = Modifier



                        .fillMaxWidth()



                        .statusBarsPadding()



                        .padding(horizontal = 20.dp, vertical = 12.dp),



                    horizontalArrangement = Arrangement.SpaceBetween,



                    verticalAlignment = Alignment.CenterVertically



                ) {



                    MyPlayerCircleIconButton(



                        icon = Icons.Default.KeyboardArrowDown,



                        onClick = onBackClick



                    )



                    MyPlayerCircleIconButton(



                        icon = Icons.Default.MoreVert,



                        onClick = { showOptionsMenu = true }



                    )



                }







                // Unified Turntable Platter Box: Vinyl Grooves & Center Artwork share the EXACT same center!



                Box(



                    modifier = Modifier



                        .fillMaxWidth()



                        .height(430.dp)



                        .padding(top = 28.dp)



                ) {



                    Box(



                        modifier = Modifier



                            .size(376.dp)



                            .offset(x = (-48).dp, y = 34.dp),



                        contentAlignment = Alignment.Center



                    ) {



                        Canvas(modifier = Modifier.fillMaxSize()) {



                            val r = size.minDimension / 2f



                            drawCircle(color = Color(0xFF0B0B0D), radius = r)



                            for (ring in 1..8) {



                                drawCircle(



                                    color = Color.White.copy(alpha = if (ring % 2 == 0) 0.07f else 0.03f),



                                    radius = r * (0.54f + ring * 0.052f),



                                    style = Stroke(width = 1.5.dp.toPx())



                                )



                            }



                        }







                        // Perfectly centered rotating Album Art inside the Vinyl LP



                        Box(



                            modifier = Modifier



                                .size(216.dp)



                                .rotate(effectiveAngle)



                                .clip(CircleShape)



                                .border(4.dp, Color(0xFF1A1A1F), CircleShape),



                            contentAlignment = Alignment.Center



                        ) {



                            AlbumArtImage(



                                uri = artUri ?: "",



                                title = title,



                                artist = artist,



                                size = 216.dp,



                                shape = CircleShape,



                                iconSize = 56.dp



                            )



                            // Vinyl center spindle hole



                            Box(



                                modifier = Modifier



                                    .size(18.dp)



                                    .clip(CircleShape)



                                    .background(Color(0xFF0B0B0D))



                                    .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape)



                            )



                        }



                    }







                    // Tonearm on the Right (01:53)



                    Canvas(modifier = Modifier.fillMaxSize()) {



                        val pivotX = size.width * 0.86f



                        val pivotY = size.height * 0.12f



                        drawRoundRect(



                            color = Color(0xFF1C2026),



                            topLeft = Offset(pivotX - 28.dp.toPx(), pivotY - 22.dp.toPx()),



                            size = Size(56.dp.toPx(), 64.dp.toPx()),



                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())



                        )



                        val endX = size.width * 0.62f



                        val endY = size.height * 0.72f



                        drawLine(



                            color = Color(0xFFD0D5DD),



                            start = Offset(pivotX, pivotY + 18.dp.toPx()),



                            end = Offset(endX, endY),



                            strokeWidth = 6.5.dp.toPx(),



                            cap = StrokeCap.Round



                        )



                        rotate(24f, pivot = Offset(endX, endY)) {



                            drawRoundRect(



                                color = Color(0xFF15181E),



                                topLeft = Offset(endX - 15.dp.toPx(), endY - 8.dp.toPx()),



                                size = Size(30.dp.toPx(), 50.dp.toPx()),



                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())



                            )



                        }



                    }



                }







                // Bottom Track Info + Horizontal Controls + Seekbar + Lyrics Pill



                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(
                            start = if (isLiquidGlass) 14.dp else 24.dp,
                            end = if (isLiquidGlass) 14.dp else 24.dp,
                            top = 10.dp,
                            bottom = if (isLiquidGlass && !isPreviewMode) 88.dp else 14.dp
                        )
                        .liquidGlassIfActive(borderRadius = 26.dp, tintColor = Color(0x4C0A140E))
                        .then(if (isLiquidGlass) Modifier.padding(horizontal = 16.dp, vertical = 14.dp) else Modifier)
                ) {



                    // Song Title & Artist



                    Row(



                        verticalAlignment = Alignment.CenterVertically,



                        horizontalArrangement = Arrangement.spacedBy(12.dp),



                        modifier = Modifier.fillMaxWidth()



                    ) {



                        // Opens Lyrics Sheet (NOT Style Picker!)



                        MyPlayerCircleIconButton(



                            icon = Icons.Default.KeyboardArrowUp,



                            onClick = { showLyricsBottomSheet = true }



                        )



                        Column(modifier = Modifier.weight(1f)) {



                            Row(verticalAlignment = Alignment.CenterVertically) {



                                Text(



                                    text = title ?: "Khat",



                                    fontSize = 22.sp,



                                    fontWeight = FontWeight.ExtraBold,



                                    color = onBg,



                                    maxLines = 1,



                                    overflow = TextOverflow.Ellipsis,



                                    modifier = Modifier.weight(1f, fill = false)



                                )



                                Spacer(Modifier.width(8.dp))
                                com.myplayer.app.ui.screens.nowplaying.AudioQualityMixBadge(
                                    telemetry = automixTelemetry,
                                    onOpenAutoMix = { showAutoMixPopup = true },
                                    onOpenQualityDetails = { showQualityDetails = true },
                                ) {
                                    MyPlayerFormatBadge(audioQuality.format.ifBlank { "AAC" }, audioQuality.sampleRateHz)
                                }
                                if (btCodecTelemetry.isConnected) {
                                    Spacer(Modifier.width(6.dp))
                                    MyPlayerBluetoothCodecBadge(telemetry = btCodecTelemetry)
                                }



                            }



                            Text(



                                text = artist ?: "Navjot Ahuja",



                                fontSize = 14.sp,



                                color = onBg.copy(alpha = 0.72f),



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis



                            )



                        }



                    }







                    Spacer(Modifier.height(10.dp))







                    // Horizontal Playback Controls (Prev, Play/Pause, Next, Like) between Song Name & Seekbar



                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.SpaceEvenly,



                        verticalAlignment = Alignment.CenterVertically



                    ) {



                        MyPlayerPillControlButton(



                            icon = Icons.Default.FastRewind,



                            onClick = onPreviousClick



                        )



                        MyPlayerPillControlButton(



                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,



                            onClick = onPlayPauseClick



                        )



                        MyPlayerPillControlButton(



                            icon = Icons.Default.FastForward,



                            onClick = onNextClick



                        )



                        MyPlayerPillControlButton(



                            icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,



                            onClick = onToggleFavorite,



                            tint = if (isFavorite) Color(0xFFFF3B30) else onBg



                        )



                    }







                    Spacer(Modifier.height(8.dp))







                    // Seekbar / Slider



                    com.myplayer.app.ui.screens.nowplaying.studio.StudioSliderBar(



                        value = progress,



                        onValueChange = { onSeek((it * safeDuration).toLong()) },



                        style = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.sliderStyle,



                        activeColor = onBg,



                        inactiveColor = onBg.copy(alpha = 0.20f),



                        thumbColor = onBg,



                        isPlaying = isPlaying,



                        modifier = Modifier.fillMaxWidth()



                    )







                    Row(



                        modifier = Modifier



                            .fillMaxWidth()



                            .padding(horizontal = 4.dp),



                        horizontalArrangement = Arrangement.SpaceBetween



                    ) {



                        Text(



                            text = formatMs(positionMs),



                            fontSize = 12.sp,



                            color = onBg.copy(alpha = 0.6f)



                        )



                        Text(



                            text = formatMs(durationMs),



                            fontSize = 12.sp,



                            color = onBg.copy(alpha = 0.6f)



                        )



                    }







                    Spacer(Modifier.height(6.dp))







                    // Reserve clean bottom space for unified NowPlayingBottomDockBar (keep pill in style preview)
                    if (!isPreviewMode) {
                        if (!isLiquidGlass) Spacer(Modifier.height(82.dp))
                    } else Surface(
                        shape = themeShape(24.dp),
                        color = if (isLiquidGlass) Color.Transparent else onBg.copy(alpha = 0.08f),
                        border = if (isLiquidGlass) null else BorderStroke(1.dp, onBg.copy(alpha = 0.1f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .liquidGlassPill(shape = themeShape(24.dp), borderRadius = 24.dp)
                            .clickable { showLyricsBottomSheet = true }
                    ) {



                        Row(



                            modifier = Modifier



                                .fillMaxSize()



                                .padding(horizontal = 20.dp),



                            verticalAlignment = Alignment.CenterVertically,



                            horizontalArrangement = Arrangement.SpaceBetween



                        ) {



                            Text(



                                text = currentLyricSnippet,



                                fontSize = 14.sp,



                                fontWeight = FontWeight.SemiBold,



                                color = onBg.copy(alpha = 0.85f),



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis,



                                modifier = Modifier.weight(1f)



                            )



                            Icon(



                                Icons.Default.Lyrics,



                                contentDescription = "Lyrics",



                                tint = onBg.copy(alpha = 0.65f),



                                modifier = Modifier.size(18.dp)



                            )



                        }



                    }



                }



            }



        }







        // ── STYLE 4: MYPLAYER POSTER STYLE (01:43 - 01:45, FIXED BOUNDS) ────────



        PlayerStyleMode.POSTER -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isLiquidGlass) Color.Transparent else if (isDarkPlayer) MyPlayerBlack else Color(0xFFF5F7FA))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                MyPlayerAnimatedCanvasOverlay(enabled = myplayerState.enableAnimatedCanvas, isPlaying = isPlaying)
                MyPlayerAtmosphereBlurBox(state = myplayerState)



                Box(



                    modifier = Modifier



                        .fillMaxWidth()



                        .fillMaxHeight(0.66f)



                ) {



                    if (!com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.hidePlayerThumbnail) {
                        AlbumArtImage(



                            uri = artUri ?: "",



                            title = title,



                            artist = artist,



                            size = 520.dp,



                            shape = themeShape(0.dp),



                            iconSize = 96.dp



                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(if (isDarkPlayer) 0xFF141923 else 0xFFE6EAF0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = onBg.copy(alpha = 0.35f),
                                modifier = Modifier.size(88.dp)
                            )
                        }
                    }



                    Canvas(modifier = Modifier.fillMaxSize()) {



                        val w = size.width



                        val h = size.height



                        val wavePath = Path().apply {



                            moveTo(0f, h * 0.90f)



                            quadraticBezierTo(w * 0.55f, h * 0.96f, w, h * 0.74f)



                        }



                        drawPath(



                            path = wavePath,



                            color = Color.White.copy(alpha = 0.35f),



                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)



                        )



                    }



                }







                Row(



                    modifier = Modifier



                        .fillMaxWidth()



                        .padding(20.dp),



                    horizontalArrangement = Arrangement.SpaceBetween,



                    verticalAlignment = Alignment.CenterVertically



                ) {



                    MyPlayerCircleIconButton(



                        icon = Icons.Default.Lyrics,



                        onClick = { showLyricsBottomSheet = true }



                    )



                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {



                        MyPlayerCircleIconButton(



                            icon = Icons.AutoMirrored.Filled.QueueMusic,



                            onClick = onOpenQueue



                        )



                        MyPlayerCircleIconButton(



                            icon = Icons.Default.MoreVert,



                            onClick = { showOptionsMenu = true }



                        )



                        MyPlayerCircleIconButton(



                            icon = Icons.Default.KeyboardArrowDown,



                            onClick = onBackClick



                        )



                    }



                }







                // Large Poster Title on Left with end padding so it never collides with right controls!
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 92.dp, bottom = if (isPreviewMode) 28.dp else 104.dp)
                        .liquidGlassIfActive(borderRadius = 24.dp, tintColor = Color(0x520A140E))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {



                    Text(



                        text = title ?: "Khat",



                        fontSize = 36.sp,



                        lineHeight = 40.sp,



                        fontWeight = FontWeight.ExtraBold,



                        color = onBg,



                        maxLines = 2,



                        overflow = TextOverflow.Ellipsis



                    )



                    Spacer(Modifier.height(4.dp))



                    Text(



                        text = artist ?: "Navjot Ahuja",



                        fontSize = 15.sp,



                        color = onBg.copy(alpha = 0.72f),



                        maxLines = 1,



                        overflow = TextOverflow.Ellipsis



                    )



                    Spacer(Modifier.height(10.dp))



                    com.myplayer.app.ui.screens.nowplaying.studio.StudioSliderBar(



                        value = progress,



                        onValueChange = { onSeek((it * safeDuration).toLong()) },



                        style = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.sliderStyle,



                        activeColor = onBg,



                        inactiveColor = onBg.copy(alpha = 0.22f),



                        thumbColor = onBg,



                        isPlaying = isPlaying



                    )



                }







                // Vertical Control Column on Bottom-Right



                Column(



                    modifier = Modifier



                        .align(Alignment.BottomEnd)



                        .padding(end = 24.dp, bottom = if (isPreviewMode) 28.dp else 108.dp),



                    verticalArrangement = Arrangement.spacedBy(10.dp)



                ) {



                    MyPlayerPillControlButton(



                        icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,



                        onClick = onToggleFavorite



                    )



                    MyPlayerPillControlButton(icon = Icons.Default.FastRewind, onClick = onPreviousClick)



                    MyPlayerPillControlButton(



                        icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,



                        onClick = onPlayPauseClick



                    )



                    MyPlayerPillControlButton(icon = Icons.Default.FastForward, onClick = onNextClick)



                }



            }



        }







        // ── STYLE 5 & 6: MYPLAYER TIMELINE & LYRICS STAGE (01:46 - 01:49) ──────



        PlayerStyleMode.TIMELINE, PlayerStyleMode.LYRICS_STAGE -> {



            val isLyricsStage = activeStyle == PlayerStyleMode.LYRICS_STAGE



            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .then(if (isLiquidGlass) Modifier.padding(horizontal = 14.dp, vertical = 10.dp) else Modifier),
                verticalArrangement = if (isLiquidGlass) Arrangement.spacedBy(12.dp) else Arrangement.Top
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.52f)
                        .liquidGlassIfActive(borderRadius = 28.dp, tintColor = Color(0x4E0B150E))
                        .then(
                            if (isLiquidGlass) Modifier
                            else Modifier.background(if (isDarkPlayer) Color(0xFF536878) else Color(0xFFD5DEE6))
                        )
                        .padding(24.dp)
                ) {



                    if (isLyricsStage) {



                        Column(



                            modifier = Modifier



                                .fillMaxSize()



                                .padding(bottom = 72.dp)



                        ) {



                            Text(



                                text = title ?: "Khat",



                                fontSize = 32.sp,



                                fontWeight = FontWeight.ExtraBold,



                                color = onBg.copy(alpha = 0.65f),



                                maxLines = 1,



                                overflow = TextOverflow.Ellipsis,



                                modifier = Modifier.padding(end = 48.dp)



                            )



                            Spacer(Modifier.height(8.dp))



                            if (!isPreviewMode && lyricsState != null) {



                                LyricsTab(



                                    lyricsState = lyricsState,



                                    positionMs = lyricsPositionState,



                                    onSeek = onSeek,



                                    onAddCustomLyrics = { showCustomLyricsDialog = true },
                                    onRetryLyrics = { lyricsViewModel?.retryLyrics() },



                                    modifier = Modifier.fillMaxWidth().weight(1f)



                                )



                            } else {



                                Text(



                                    text = currentLyricSnippet,



                                    fontSize = 16.sp,



                                    fontWeight = FontWeight.SemiBold,



                                    color = onBg.copy(alpha = 0.85f)



                                )



                            }



                        }



                    } else {



                        Row(



                            verticalAlignment = Alignment.CenterVertically,



                            horizontalArrangement = Arrangement.spacedBy(12.dp),



                            modifier = Modifier



                                .align(Alignment.TopStart)



                                .padding(end = 52.dp)



                        ) {



                            AlbumArtImage(



                                uri = artUri ?: "",



                                title = title,



                                artist = artist,



                                size = 48.dp,



                                shape = themeShape(10.dp),



                                iconSize = 24.dp



                            )



                            Column {



                                Text(title ?: "Khat", fontWeight = FontWeight.Bold, color = onBg, maxLines = 1)



                                Text(artist ?: "Navjot Ahuja", fontSize = 12.sp, color = onBg.copy(alpha = 0.75f), maxLines = 1)



                            }



                        }



                    }







                    Row(



                        modifier = Modifier.align(Alignment.TopEnd),



                        horizontalArrangement = Arrangement.spacedBy(8.dp)



                    ) {



                        MyPlayerCircleIconButton(



                            icon = Icons.AutoMirrored.Filled.QueueMusic,



                            onClick = onOpenQueue



                        )



                        MyPlayerCircleIconButton(



                            icon = Icons.Default.MoreVert,



                            onClick = { showOptionsMenu = true }



                        )



                        MyPlayerCircleIconButton(



                            icon = Icons.Default.KeyboardArrowDown,



                            onClick = onBackClick



                        )



                    }







                    Text(



                        text = formatMs(positionMs),



                        fontSize = 64.sp,



                        fontWeight = FontWeight.ExtraBold,



                        color = onBg,



                        modifier = Modifier.align(Alignment.BottomStart)



                    )



                }







                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.48f)
                        .liquidGlassIfActive(borderRadius = 28.dp, tintColor = Color(0x5609120D))
                        .then(
                            if (isLiquidGlass) Modifier
                            else Modifier.background(if (isDarkPlayer) Color(0xFF34434E) else Color(0xFFE7EDF3))
                        )
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = if (isPreviewMode) 24.dp else 104.dp)
                ) {



                    Text(



                        text = formatMs(safeDuration),



                        fontSize = 64.sp,



                        fontWeight = FontWeight.ExtraBold,



                        color = onBg.copy(alpha = 0.55f),



                        modifier = Modifier.align(Alignment.TopStart)



                    )







                    com.myplayer.app.ui.screens.nowplaying.studio.StudioSliderBar(



                        value = progress,



                        onValueChange = { onSeek((it * safeDuration).toLong()) },



                        style = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.sliderStyle,



                        activeColor = onBg,



                        inactiveColor = onBg.copy(alpha = 0.25f),



                        thumbColor = onBg,



                        isPlaying = isPlaying,



                        modifier = Modifier



                            .fillMaxWidth()



                            .align(Alignment.Center)



                    )







                    Row(



                        modifier = Modifier.align(Alignment.BottomCenter),



                        horizontalArrangement = Arrangement.spacedBy(12.dp)



                    ) {



                        MyPlayerCircleIconButton(icon = Icons.Default.FastRewind, onClick = onPreviousClick)



                        MyPlayerCircleIconButton(



                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,



                            onClick = onPlayPauseClick



                        )



                        MyPlayerCircleIconButton(icon = Icons.Default.FastForward, onClick = onNextClick)



                    }



                }



            }



        }



    }



}







private inline val Pair<Long, String>.timestampMs: Long get() = first
internal inline val Pair<Long, String>.text: String get() = second

private fun parseCurrentSyncedLine(lrcText: String?, positionMs: Long): String {
    if (lrcText.isNullOrBlank()) return ""
    val regex = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?\](.*)""")
    var latestLine = ""
    for (rawLine in lrcText.lines()) {



        val match = regex.find(rawLine.trim()) ?: continue



        val min = match.groupValues[1].toLongOrNull() ?: 0L



        val sec = match.groupValues[2].toLongOrNull() ?: 0L



        val msStr = match.groupValues[3]



        val ms = when (msStr.length) {



            2 -> (msStr.toLongOrNull() ?: 0L) * 10L



            3 -> msStr.toLongOrNull() ?: 0L



            else -> 0L



        }



        val timeMs = (min * 60_000L) + (sec * 1_000L) + ms



        val text = match.groupValues[4].trim()



        if (timeMs <= positionMs + 300L && text.isNotBlank()) {



            latestLine = text



        }



    }



    return latestLine



}







/**



 * Player Style Picker Carousel Screen (`Styles` screen at 01:39 - 01:52 in video)



 * Each card passes `styleOverride = style` and `isPreviewMode = true` so all 6 styles



 * (Radial MyPlayer, Default, Turntable, Poster, Timeline, Lyrics stage) render distinctly!



 */



@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface MyPlayerPlayerStylesStudioEntryPoint {
    fun studioSettingsStore(): com.myplayer.app.data.preferences.StudioSettingsStore
}

@OptIn(ExperimentalFoundationApi::class)



@Composable



fun MyPlayerPlayerStylesPickerScreen(



    myplayerState: MyPlayerUiStateHolder,



    previewTitle: String = "Khat",



    previewArtist: String = "Navjot Ahuja",



    previewArtUri: String? = null,



    onBack: () -> Unit



) {



    val pickerContext = LocalContext.current
    val pickerAppContext = pickerContext.applicationContext
    val pickerScope = rememberCoroutineScope()
    val studioStore = remember(pickerAppContext) {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                pickerAppContext,
                MyPlayerPlayerStylesStudioEntryPoint::class.java
            ).studioSettingsStore()
        }.getOrNull()
    }
    val isStudioActive = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.useStudioPlayerDesign
    val styles = PlayerStyleMode.entries



    val initialPage = styles.indexOf(myplayerState.playerStyle).coerceAtLeast(0)



    val pagerState = rememberPagerState(initialPage = initialPage) { styles.size }



    val currentHighlighted = styles.getOrElse(pagerState.currentPage.coerceIn(0, styles.lastIndex)) { styles.first() }







    Box(modifier = Modifier.fillMaxSize()) {
        if (ThemeState.isLiquidGlassTheme) {
            com.myplayer.app.ui.theme.LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
        }
    Column(



        modifier = Modifier



            .fillMaxSize()



            .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerBlack)



            .statusBarsPadding()



            .navigationBarsPadding()



    ) {



        Box(



            modifier = Modifier



                .fillMaxWidth()



                .padding(horizontal = 20.dp, vertical = 14.dp)



        ) {



            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(42.dp)
                    .liquidGlassPill(shape = CircleShape)
                    .clip(CircleShape)
                    .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface)
            ) {



                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MyPlayerTextPrimary)



            }







            Column(



                modifier = Modifier.align(Alignment.Center),



                horizontalAlignment = Alignment.CenterHorizontally



            ) {



                Text("Styles", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                Text(currentHighlighted.title, fontSize = 13.sp, color = MyPlayerTextSecondary)



            }



        }







        HorizontalPager(



            state = pagerState,



            contentPadding = PaddingValues(horizontal = 36.dp),



            pageSpacing = 16.dp,



            modifier = Modifier.weight(1f)



        ) { page ->



            val style = styles[page]



            val isSelected = !isStudioActive && myplayerState.playerStyle == style



            Surface(



                shape = themeShape(32.dp),



                border = BorderStroke(



                    width = if (isSelected) 2.5.dp else 1.dp,



                    color = if (isSelected) {
                        if (ThemeState.isLiquidGlassTheme) ThemeState.liquidGlassBackdrop.primaryAccent else NeonLimePrimary
                    } else MyPlayerCardBorder



                ),



                modifier = Modifier



                    .fillMaxSize()



                    .clip(themeShape(32.dp))



            ) {



                val dummyPos = remember { mutableLongStateOf(36_000L) }



                MyPlayerMultiStyleNowPlayingScreen(



                    myplayerState = myplayerState,



                    title = previewTitle,



                    artist = previewArtist,



                    artUri = previewArtUri,



                    durationMs = 296_000L,



                    isPlaying = true,



                    positionState = dummyPos,



                    onPlayPauseClick = {},



                    onNextClick = {},



                    onPreviousClick = {},



                    onSeek = {},



                    onBackClick = {},



                    isFavorite = true,



                    styleOverride = style,



                    isPreviewMode = true



                )



            }



        }







        Spacer(Modifier.height(14.dp))







        Row(



            modifier = Modifier.fillMaxWidth(),



            horizontalArrangement = Arrangement.Center



        ) {



            styles.forEachIndexed { idx, _ ->



                val active = idx == pagerState.currentPage



                Box(



                    modifier = Modifier



                        .padding(horizontal = 4.dp)



                        .size(if (active) 8.dp else 6.dp)



                        .clip(CircleShape)



                        .background(if (active) MyPlayerTextPrimary else MyPlayerTextPrimary.copy(alpha = 0.28f))



                )



            }



        }







        Spacer(Modifier.height(14.dp))







        Row(



            modifier = Modifier



                .fillMaxWidth()



                .padding(horizontal = 24.dp, vertical = 12.dp),



            horizontalArrangement = Arrangement.spacedBy(12.dp)



        ) {



            MyPlayerSecondaryPillButton(



                text = "Cancel",



                modifier = Modifier.weight(1f),



                onClick = onBack



            )



            MyPlayerPrimaryPillButton(



                text = if (!isStudioActive && myplayerState.playerStyle == currentHighlighted) "Active ✓" else "Set Style",



                modifier = Modifier.weight(1f),



                onClick = {



                    val targetStyle = styles.getOrElse(pagerState.currentPage.coerceIn(0, styles.lastIndex)) { currentHighlighted }



                    runCatching { myplayerState.updatePlayerStyle(targetStyle) }
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.applyUseStudioPlayerDesign(pickerContext, false)
                    studioStore?.let { store ->
                        pickerScope.launch {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                                runCatching { store.setUseStudioPlayerDesign(false) }
                            }
                        }
                    }



                    onBack()



                }



            )



        }



    }
    }



}







// ═════════════════════════════════════════════════════════════════════════════



// 5. MYPLAYER SEARCH SCREEN: MOODS & MOMENTS + GENRES + TOP RESULT (00:46 - 01:09)



// ═════════════════════════════════════════════════════════════════════════════







data class MyPlayerMoodGenreItem(



    val title: String,



    val bgColor: Color,



    val coverUrl1: String = "",



    val coverUrl2: String = ""



)







val MYPLAYER_MOODS = listOf(



    MyPlayerMoodGenreItem(



        title = "Chill",



        bgColor = Color(0xFF425468),



        coverUrl1 = "https://i.ytimg.com/vi/jfKfPfyJRdk/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/5qap5aO4i9A/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Commute",



        bgColor = Color(0xFF6B653B),



        coverUrl1 = "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/kTJczUoc26U/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Diwali",



        bgColor = Color(0xFF684738),



        coverUrl1 = "https://i.ytimg.com/vi/BddP6PYo2gs/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/RLzC55ai0eo/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Energize",



        bgColor = Color(0xFF3E6340),



        coverUrl1 = "https://i.ytimg.com/vi/fJ9rUzIMcZQ/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/7wtfhZwyrcc/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Feel good",



        bgColor = Color(0xFF3C5E3E),



        coverUrl1 = "https://i.ytimg.com/vi/ZbZSe6N_BXs/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/OPf0YbXqDm0/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Focus",



        bgColor = Color(0xFF3B3B3F),



        coverUrl1 = "https://i.ytimg.com/vi/DWcJFNfaw9c/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/lTRiuFIWV54/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Gaming",



        bgColor = Color(0xFF3A4968),



        coverUrl1 = "https://i.ytimg.com/vi/60ItHLz5WEA/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/m7Bc3pLyij0/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Party",



        bgColor = Color(0xFF526638),



        coverUrl1 = "https://i.ytimg.com/vi/IcrbM1l_BoI/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/2Vv-BfVoq4g/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Romance",



        bgColor = Color(0xFF5E2F36),



        coverUrl1 = "https://i.ytimg.com/vi/Umqb9KENgmk/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/IJq0yyWug1k/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Sad",



        bgColor = Color(0xFF3D385B),



        coverUrl1 = "https://i.ytimg.com/vi/hLQl3WQQoQ0/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/RgKAFK5djSk/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Sleep",



        bgColor = Color(0xFF46365E),



        coverUrl1 = "https://i.ytimg.com/vi/1ZYbU82GVz4/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/2OEL4P1Rz04/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Workout",



        bgColor = Color(0xFF664938),



        coverUrl1 = "https://i.ytimg.com/vi/btPJPFnesV4/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/uelHwf8o7_U/hqdefault.jpg"



    )



)







val MYPLAYER_GENRES = listOf(



    MyPlayerMoodGenreItem(



        title = "African",



        bgColor = Color(0xFF3B663E),



        coverUrl1 = "https://i.ytimg.com/vi/WcIcVapfqXw/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/ye9J4aG78J0/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Arabic",



        bgColor = Color(0xFF684738),



        coverUrl1 = "https://i.ytimg.com/vi/N7SLI2ab3F8/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/SmM0653YvXU/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Bengali",



        bgColor = Color(0xFF385E3D),



        coverUrl1 = "https://i.ytimg.com/vi/qfdShSZZxlg/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/6wNFJIbTxNk/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Bhojpuri",



        bgColor = Color(0xFF593866),



        coverUrl1 = "https://i.ytimg.com/vi/9bZkp7q19f0/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Carnatic classical",



        bgColor = Color(0xFF3B5A68),



        coverUrl1 = "https://i.ytimg.com/vi/YR12Z8f1Dh8/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/jADTdg-o8i0/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Classical",



        bgColor = Color(0xFF424248),



        coverUrl1 = "https://i.ytimg.com/vi/4Tr0otuiQuU/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/GRxofEmo3HA/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Country & Americana",



        bgColor = Color(0xFF4A6638),



        coverUrl1 = "https://i.ytimg.com/vi/1vrEljMfXYo/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/bg1sT4ILG0w/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Dance & electronic",



        bgColor = Color(0xFF385E56),



        coverUrl1 = "https://i.ytimg.com/vi/60ItHLz5WEA/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/IcrbM1l_BoI/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Desi hip-hop",



        bgColor = Color(0xFF5D3A3A),



        coverUrl1 = "https://i.ytimg.com/vi/pnMQLrS5s64/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/3tmd-ClpJxA/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Hindi",



        bgColor = Color(0xFF663B48),



        coverUrl1 = "https://i.ytimg.com/vi/RLzC55ai0eo/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/BddP6PYo2gs/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Hip-hop",



        bgColor = Color(0xFF684B38),



        coverUrl1 = "https://i.ytimg.com/vi/tvTRZJ-4EyI/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/DRS_PpOrUZ4/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Indian Indie",



        bgColor = Color(0xFF563866),



        coverUrl1 = "https://i.ytimg.com/vi/5Eqb_-j3FDA/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/SlPhMPnQ58k/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Indian pop",



        bgColor = Color(0xFF633845),



        coverUrl1 = "https://i.ytimg.com/vi/kffacxfA7G4/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/JGwWNGJdvx8/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Indie & alternative",



        bgColor = Color(0xFF384D66),



        coverUrl1 = "https://i.ytimg.com/vi/bpOSxM0rNPM/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/fJ9rUzIMcZQ/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "J-Pop",



        bgColor = Color(0xFF463866),



        coverUrl1 = "https://i.ytimg.com/vi/ZRtdQ81jPUQ/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/by4SYYWlhEs/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Jazz",



        bgColor = Color(0xFF685838),



        coverUrl1 = "https://i.ytimg.com/vi/vmDDOFXSgAs/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/zqNTltOGh5c/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "K-Pop",



        bgColor = Color(0xFF523866),



        coverUrl1 = "https://i.ytimg.com/vi/gdZLi9oWNZg/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/IHNzOHi8sJs/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Kannada",



        bgColor = Color(0xFF586638),



        coverUrl1 = "https://i.ytimg.com/vi/P2KRKxAb2ek/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/hcMzwMrr1tE/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Latin",



        bgColor = Color(0xFF685F38),



        coverUrl1 = "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/OSUXR6sP6H8/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Malayalam",



        bgColor = Color(0xFF38663E),



        coverUrl1 = "https://i.ytimg.com/vi/0G2VxhV_gXM/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/tOM-nWPcR4U/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Marathi",



        bgColor = Color(0xFF385366),



        coverUrl1 = "https://i.ytimg.com/vi/H6be8dM8xWw/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/2Vv-BfVoq4g/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Metal",



        bgColor = Color(0xFF3C3C42),



        coverUrl1 = "https://i.ytimg.com/vi/CD-E-LDc384/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/CSvFpBOe8eY/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Monsoon",



        bgColor = Color(0xFF5D6638),



        coverUrl1 = "https://i.ytimg.com/vi/Umqb9KENgmk/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/IJq0yyWug1k/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Pop",



        bgColor = Color(0xFF5D3866),



        coverUrl1 = "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/JGwWNGJdvx8/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "Punjabi",



        bgColor = Color(0xFF684838),



        coverUrl1 = "https://i.ytimg.com/vi/twCHVhk8iMU/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/6xoB4ZiKKn0/hqdefault.jpg"



    ),



    MyPlayerMoodGenreItem(



        title = "R&B & soul",



        bgColor = Color(0xFF384766),



        coverUrl1 = "https://i.ytimg.com/vi/fHI8X4OXluQ/hqdefault.jpg",



        coverUrl2 = "https://i.ytimg.com/vi/uPD0QOGTmMI/hqdefault.jpg"



    )



)







@Composable



fun MyPlayerMoodGenreCard(



    item: MyPlayerMoodGenreItem,



    onClick: () -> Unit,



    modifier: Modifier = Modifier,



    overrideCoverUrl1: String? = null,



    overrideCoverUrl2: String? = null



) {



    val thumb1 = overrideCoverUrl1?.takeIf { it.isNotBlank() } ?: item.coverUrl1



    val thumb2 = overrideCoverUrl2?.takeIf { it.isNotBlank() } ?: item.coverUrl2







    Box(



        modifier = modifier



            .height(82.dp)



            .clip(themeShape(18.dp))



            .background(item.bgColor)



            .clickable(onClick = onClick)



            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp)



    ) {



        Text(



            text = item.title,



            fontSize = 14.sp,



            fontWeight = FontWeight.Bold,



            color = Color.White,



            maxLines = 2,



            modifier = Modifier



                .align(Alignment.CenterStart)



                .fillMaxWidth(0.55f)



        )







        // Two Tilted Overlapping Album Thumbnails on the Right (exact match to MyPlayer-Music Search screen)



        Box(



            modifier = Modifier



                .align(Alignment.CenterEnd)



                .size(width = 78.dp, height = 64.dp)



        ) {



            // Back tilted album card (left, rotated -12 deg)



            Box(



                modifier = Modifier



                    .size(46.dp)



                    .align(Alignment.CenterStart)



                    .graphicsLayer {



                        rotationZ = -12f



                        shadowElevation = 8f



                    }



                    .clip(themeShape(10.dp))



                    .background(Color.Black.copy(alpha = 0.45f))



                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), themeShape(10.dp))



            ) {



                if (thumb1.isNotBlank()) {



                    AlbumArtImage(



                        uri = thumb1,



                        title = item.title,



                        artist = null,



                        size = 46.dp,



                        shape = themeShape(10.dp),



                        iconSize = 20.dp



                    )



                }



            }







            // Front tilted album card (right, rotated +10 deg)



            Box(



                modifier = Modifier



                    .size(48.dp)



                    .align(Alignment.CenterEnd)



                    .graphicsLayer {



                        rotationZ = 10f



                        shadowElevation = 12f



                    }



                    .clip(themeShape(10.dp))



                    .background(Color.Black.copy(alpha = 0.65f))



                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), themeShape(10.dp))



            ) {



                if (thumb2.isNotBlank()) {



                    AlbumArtImage(



                        uri = thumb2,



                        title = item.title,



                        artist = null,



                        size = 48.dp,



                        shape = themeShape(10.dp),



                        iconSize = 20.dp



                    )



                }



            }



        }



    }



}







// ═════════════════════════════════════════════════════════════════════════════



// 6. MYPLAYER AUDIO LAB: 10-BAND GRAPH & SWEEPABLE BANDS + AUTOEQ + AUDIO FX



//    (02:46 - 04:34 IN VIDEO)



// ═════════════════════════════════════════════════════════════════════════════
