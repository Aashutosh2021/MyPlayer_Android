package com.myplayer.app.ui.screens.nowplaying

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.playback.BitPerfectUsbController
import com.myplayer.app.ui.common.AlbumArtImage
import com.myplayer.app.ui.theme.CharcoalPrimary
import com.myplayer.app.ui.theme.ThemeState

/**
 * Active overlay mode for ALL Now Playing screens (Radial, Default, Turntable,
 * Poster, Timeline, and Lyrics Stage).
 */
enum class NowPlayingOverlayMode {
    PLAYER,
    LYRICS,
    QUEUE
}

/**
 * Resolves the currently active audio output device label + icon for the center
 * capsule caption (e.g., "USB DAC", "Bluetooth", "Headphones", "This phone").
 */
@Composable
private fun rememberActiveAudioOutput(): Pair<String, ImageVector> {
    val context = LocalContext.current
    val usbStatus by BitPerfectUsbController.liveStatus.collectAsState()
    return remember(usbStatus.connected, usbStatus.deviceName, context) {
        if (usbStatus.connected) {
            val label = usbStatus.deviceName?.takeIf { it.isNotBlank() } ?: "USB DAC"
            return@remember label to Icons.Filled.Usb
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val bt = outputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            if (bt != null) {
                val name = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                return@remember name to Icons.Filled.BluetoothAudio
            }
            val wired = outputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
            if (wired != null) {
                return@remember "Headphones" to Icons.Filled.Headphones
            }
        }
        "This phone" to Icons.Filled.PhoneAndroid
    }
}

/**
 * Unified Apple-Music / Mochy-style Bottom Dock Bar anchored at the bottom of
 * EVERY Now Playing style:
 *   [ Lyrics ]   (  Output  |  Shuffle  |  Repeat  )   [ Queue ]
 *                          "This phone"
 */
@Composable
fun NowPlayingBottomDockBar(
    overlayMode: NowPlayingOverlayMode,
    isShuffleOn: Boolean,
    repeatMode: Int,
    queueCount: Int,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOutputClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (outputLabel, outputIcon) = rememberActiveAudioOutput()
    val useDarkPalette = ThemeState.isDarkMode || overlayMode != NowPlayingOverlayMode.PLAYER

    val glassFill = if (useDarkPalette) Color(0xFF1A1D26).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.86f)
    val glassBorder = if (useDarkPalette) Color.White.copy(alpha = 0.16f) else CharcoalPrimary.copy(alpha = 0.12f)
    val inactiveIconTint = if (useDarkPalette) Color.White.copy(alpha = 0.86f) else CharcoalPrimary.copy(alpha = 0.85f)
    val activePillBg = if (useDarkPalette) Color.White else CharcoalPrimary
    val activePillIcon = if (useDarkPalette) Color(0xFF12141A) else Color.White
    val captionTint = if (useDarkPalette) Color.White.copy(alpha = 0.72f) else CharcoalPrimary.copy(alpha = 0.68f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
            .padding(top = 4.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Synced Lyrics Toggle Button
            val lyricsActive = overlayMode == NowPlayingOverlayMode.LYRICS
            Surface(
                onClick = onToggleLyrics,
                shape = RoundedCornerShape(14.dp),
                color = if (lyricsActive) activePillBg else glassFill,
                border = if (lyricsActive) null else BorderStroke(1.dp, glassBorder),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = "Lyrics",
                        tint = if (lyricsActive) activePillIcon else inactiveIconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Center: Frosted 3-Icon Glass Capsule (Audio Output | Shuffle | Repeat)
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = glassFill,
                border = BorderStroke(1.dp, glassBorder),
                modifier = Modifier.height(46.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Audio Output / Signal Path
                    IconButton(
                        onClick = onOutputClick,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = outputIcon,
                            contentDescription = "Audio Output",
                            tint = inactiveIconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Shuffle Toggle
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isShuffleOn) activePillBg else Color.Transparent)
                            .clickable(onClick = onToggleShuffle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (isShuffleOn) activePillIcon else inactiveIconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Repeat Cycle
                    val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (repeatActive) activePillBg else Color.Transparent)
                            .clickable(onClick = onCycleRepeat),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatActive) activePillIcon else inactiveIconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Right: Queue / Up Next Toggle Button
            val queueActive = overlayMode == NowPlayingOverlayMode.QUEUE
            Surface(
                onClick = onToggleQueue,
                shape = RoundedCornerShape(14.dp),
                color = if (queueActive) activePillBg else glassFill,
                border = if (queueActive) null else BorderStroke(1.dp, glassBorder),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = if (queueCount > 0) "Queue ($queueCount)" else "Queue",
                        tint = if (queueActive) activePillIcon else inactiveIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = outputLabel,
            color = captionTint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Full-screen atmospheric inline overlay for Queue ("Up Next") and Synced Lyrics,
 * matching the reference screen recording:
 *   - Top mini track header (album art + title + artist + options)
 *   - Middle scrollable Queue (with drag/reorder, play-next, remove, tap-to-play)
 *     or Synced Lyrics view
 *   - Anchored playback progress slider + Previous / Play-Pause / Next controls
 *   - Leaves clean clearance at bottom for the persistent [NowPlayingBottomDockBar]
 */
@Composable
fun NowPlayingInlineOverlay(
    overlayMode: NowPlayingOverlayMode,
    title: String?,
    artist: String?,
    artUri: String?,
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    queue: List<SongEntity>,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onOptionsClick: () -> Unit,
    onCloseOverlay: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onPlayNextInQueue: (Int) -> Unit,
    lyricsContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = overlayMode != NowPlayingOverlayMode.PLAYER,
        enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 18 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 18 },
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1016))
        ) {
            // Blurred Album Art Atmospheric Backdrop
            if (!artUri.isNullOrBlank()) {
                AsyncImage(
                    model = artUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(48.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xD911141C),
                                Color(0xEB0E1016),
                                Color(0xF70A0C11)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // 1. Mini Now-Playing Top Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumArtImage(
                        uri = artUri,
                        contentDescription = title,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCloseOverlay)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onCloseOverlay)
                    ) {
                        Text(
                            text = title?.ifBlank { "Not Playing" } ?: "Not Playing",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        onClick = onOptionsClick,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.MoreHoriz,
                                contentDescription = "More options",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 2. Main Switchable Middle Area (Queue or Lyrics)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AnimatedContent(
                        targetState = overlayMode,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                        label = "nowPlayingOverlayContent"
                    ) { mode ->
                        when (mode) {
                            NowPlayingOverlayMode.QUEUE -> {
                                InlineQueueContent(
                                    queue = queue,
                                    currentTitle = title,
                                    currentArtist = artist,
                                    onPlayQueueIndex = onPlayQueueIndex,
                                    onRemoveQueueItem = onRemoveQueueItem,
                                    onMoveQueueItem = onMoveQueueItem,
                                    onPlayNextInQueue = onPlayNextInQueue,
                                    onSkipNext = onNextClick
                                )
                            }
                            NowPlayingOverlayMode.LYRICS -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    lyricsContent()
                                }
                            }
                            NowPlayingOverlayMode.PLAYER -> Unit
                        }
                    }
                }

                // 3. Anchored Playback Scrubber + Transport Controls (matches recording)
                OverlayTransportControls(
                    durationMs = durationMs,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                    onSeek = onSeek,
                    onPreviousClick = onPreviousClick,
                    onPlayPauseClick = onPlayPauseClick,
                    onNextClick = onNextClick
                )

                // Reserve space for persistent NowPlayingBottomDockBar anchored at BottomCenter
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(78.dp)
                )
            }
        }
    }
}

@Composable
private fun InlineQueueContent(
    queue: List<SongEntity>,
    currentTitle: String?,
    currentArtist: String?,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onPlayNextInQueue: (Int) -> Unit,
    onSkipNext: () -> Unit
) {
    val currentIdx = remember(queue, currentTitle, currentArtist) {
        queue.indexOfFirst {
            it.title.equals(currentTitle.orEmpty(), ignoreCase = true) &&
                (currentArtist.isNullOrBlank() || it.artist.equals(currentArtist, ignoreCase = true))
        }
    }

    val upcomingEntries = remember(queue, currentIdx) {
        if (currentIdx >= 0) {
            queue.mapIndexed { idx, song -> idx to song }.filter { it.first > currentIdx }
        } else {
            queue.mapIndexed { idx, song -> idx to song }
        }
    }

    val earlierEntries = remember(queue, currentIdx) {
        if (currentIdx > 0) {
            queue.mapIndexed { idx, song -> idx to song }.filter { it.first < currentIdx }
        } else {
            emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        // Queue Title Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Queue",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                val subtitle = when {
                    queue.isEmpty() -> "No songs in queue"
                    upcomingEntries.isNotEmpty() -> "Up Next • ${upcomingEntries.size} ${if (upcomingEntries.size == 1) "song" else "songs"}"
                    else -> "End of queue • ${queue.size} ${if (queue.size == 1) "song" else "songs"}"
                }
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (upcomingEntries.isNotEmpty()) {
                Surface(
                    onClick = onSkipNext,
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Skip to next",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Skip",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Your Up Next queue is empty",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Play a playlist, album, or radio to see and reorder upcoming tracks.",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        } else {
            val minUpcomingIdx = if (currentIdx >= 0) currentIdx + 1 else 0
            val maxQueueIdx = queue.lastIndex

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (upcomingEntries.isNotEmpty()) {
                    itemsIndexed(
                        items = upcomingEntries,
                        key = { _, (origIdx, song) -> "up_${origIdx}_${song.id}" }
                    ) { posInUpcoming, (origIdx, song) ->
                        QueueSongItemRow(
                            song = song,
                            originalIndex = origIdx,
                            isUpNextFirst = posInUpcoming == 0,
                            canMoveUp = origIdx > minUpcomingIdx,
                            canMoveDown = origIdx < maxQueueIdx,
                            canPlayNext = posInUpcoming > 0 && currentIdx >= 0,
                            onPlayClick = { onPlayQueueIndex(origIdx) },
                            onRemoveClick = { onRemoveQueueItem(origIdx) },
                            onMoveUpClick = { onMoveQueueItem(origIdx, origIdx - 1) },
                            onMoveDownClick = { onMoveQueueItem(origIdx, origIdx + 1) },
                            onPlayNextClick = { onPlayNextInQueue(origIdx) }
                        )
                    }
                } else {
                    item(key = "up_next_empty_hint") {
                        Text(
                            text = "No more upcoming songs. Tap any track below to replay.",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }

                if (earlierEntries.isNotEmpty()) {
                    item(key = "earlier_header") {
                        Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Earlier in Queue",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    itemsIndexed(
                        items = earlierEntries,
                        key = { _, (origIdx, song) -> "prev_${origIdx}_${song.id}" }
                    ) { _, (origIdx, song) ->
                        QueueSongItemRow(
                            song = song,
                            originalIndex = origIdx,
                            isUpNextFirst = false,
                            canMoveUp = origIdx > 0,
                            canMoveDown = origIdx < currentIdx - 1,
                            canPlayNext = currentIdx >= 0,
                            dimmed = true,
                            onPlayClick = { onPlayQueueIndex(origIdx) },
                            onRemoveClick = { onRemoveQueueItem(origIdx) },
                            onMoveUpClick = { onMoveQueueItem(origIdx, origIdx - 1) },
                            onMoveDownClick = { onMoveQueueItem(origIdx, origIdx + 1) },
                            onPlayNextClick = { onPlayNextInQueue(origIdx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSongItemRow(
    song: SongEntity,
    originalIndex: Int,
    isUpNextFirst: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canPlayNext: Boolean,
    dimmed: Boolean = false,
    onPlayClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onMoveUpClick: () -> Unit,
    onMoveDownClick: () -> Unit,
    onPlayNextClick: () -> Unit
) {
    var showRowMenu by remember { mutableStateOf(false) }
    var dragAccumulatedPx by remember(originalIndex, song.id) { mutableFloatStateOf(0f) }
    val stepThresholdPx = with(LocalDensity.current) { 46.dp.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = dragAccumulatedPx.coerceIn(-stepThresholdPx, stepThresholdPx) * 0.35f
            }
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isUpNextFirst) Color.White.copy(alpha = 0.10f) else Color.Transparent
            )
            .clickable(onClick = onPlayClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Drag / Reorder Handle (= icon from reference recording)
        Box(
            modifier = Modifier
                .size(width = 32.dp, height = 42.dp)
                .pointerInput(originalIndex, canMoveUp, canMoveDown) {
                    detectVerticalDragGestures(
                        onDragEnd = { dragAccumulatedPx = 0f },
                        onDragCancel = { dragAccumulatedPx = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumulatedPx += dragAmount
                            if (dragAccumulatedPx <= -stepThresholdPx && canMoveUp) {
                                dragAccumulatedPx = 0f
                                onMoveUpClick()
                            } else if (dragAccumulatedPx >= stepThresholdPx && canMoveDown) {
                                dragAccumulatedPx = 0f
                                onMoveDownClick()
                            }
                        }
                    )
                }
                .clickable { showRowMenu = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.DragHandle,
                contentDescription = "Reorder track",
                tint = Color.White.copy(alpha = if (dimmed) 0.32f else 0.55f),
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(Modifier.width(4.dp))

        AlbumArtImage(
            uri = song.albumArt,
            contentDescription = song.title,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.title,
                    color = Color.White.copy(alpha = if (dimmed) 0.72f else 1f),
                    fontSize = 15.sp,
                    fontWeight = if (isUpNextFirst) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUpNextFirst) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.20f)
                    ) {
                        Text(
                            text = "NEXT",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.artist,
                color = Color.White.copy(alpha = if (dimmed) 0.45f else 0.65f),
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Quick Remove / Skip from Queue
        IconButton(
            onClick = onRemoveClick,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove from queue",
                tint = Color.White.copy(alpha = 0.52f),
                modifier = Modifier.size(17.dp)
            )
        }

        // Row Actions Menu (Play Now, Play Next, Move Up/Down, Remove)
        Box {
            IconButton(
                onClick = { showRowMenu = true },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Track queue actions",
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(18.dp)
                )
            }

            DropdownMenu(
                expanded = showRowMenu,
                onDismissRequest = { showRowMenu = false },
                modifier = Modifier.background(Color(0xFF1E222D))
            ) {
                DropdownMenuItem(
                    text = { Text("Play Now", color = Color.White) },
                    leadingIcon = { Icon(Icons.Filled.PlayArrow, null, tint = Color.White) },
                    onClick = { showRowMenu = false; onPlayClick() }
                )
                if (canPlayNext) {
                    DropdownMenuItem(
                        text = { Text("Play Next", color = Color.White) },
                        leadingIcon = { Icon(Icons.Filled.PlaylistPlay, null, tint = Color.White) },
                        onClick = { showRowMenu = false; onPlayNextClick() }
                    )
                }
                if (canMoveUp) {
                    DropdownMenuItem(
                        text = { Text("Move Up", color = Color.White) },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, null, tint = Color.White) },
                        onClick = { showRowMenu = false; onMoveUpClick() }
                    )
                }
                if (canMoveDown) {
                    DropdownMenuItem(
                        text = { Text("Move Down", color = Color.White) },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, null, tint = Color.White) },
                        onClick = { showRowMenu = false; onMoveDownClick() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Remove from Queue", color = Color(0xFFFF6B6B)) },
                    leadingIcon = { Icon(Icons.Filled.Close, null, tint = Color(0xFFFF6B6B)) },
                    onClick = { showRowMenu = false; onRemoveClick() }
                )
            }
        }
    }
}

@Composable
private fun OverlayTransportControls(
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val liveFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .padding(top = 6.dp, bottom = 4.dp)
    ) {
        Slider(
            value = displayFraction,
            onValueChange = {
                isScrubbing = true
                scrubFraction = it
            },
            onValueChangeFinished = {
                if (durationMs > 0L) {
                    onSeek((scrubFraction * durationMs).toLong())
                }
                isScrubbing = false
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(displayPosMs),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (durationMs > 0L) formatDuration(durationMs) else "--:--",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPreviousClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            Surface(
                onClick = onPlayPauseClick,
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF101218),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            IconButton(
                onClick = onNextClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}