package com.myplayer.app.ui.screens.nowplaying.studio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.myplayer.app.data.artwork.model.ArtworkModel
import com.myplayer.app.data.preferences.StudioPlayerBgStyle
import com.myplayer.app.data.preferences.StudioPlayerButtonsStyle
import com.myplayer.app.data.preferences.StudioPlayerDesign
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSliderStyle
import com.myplayer.app.playback.AudioQualityInfo
import com.myplayer.app.ui.screens.nowplaying.formatDuration
import com.myplayer.app.ui.theme.ThemeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Full-screen Now Playing host for the 6 Studio Player Designs:
 * CLASSIC, FULL_ART, RECORD, CASSETTE, RADIO, and VIDEO.
 */
@Composable
fun StudioNowPlayingScreen(
    title: String?,
    artist: String?,
    artUri: String?,
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onBackClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onOptionsClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    audioQuality: AudioQualityInfo = AudioQualityInfo(),
    onQualityBadgeClick: () -> Unit = {},
    studioSnapshot: StudioSettingsSnapshot = StudioRuntimeBridge.snapshot,
    showInternalDockButtons: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val design = studioSnapshot.playerDesign
    val sliderStyle = studioSnapshot.sliderStyle
    val bgStyle = studioSnapshot.playerBgStyle
    val buttonsStyle = studioSnapshot.playerButtonsStyle
    val cropAlbumArt = studioSnapshot.cropAlbumArt
    val hideThumbnail = studioSnapshot.hidePlayerThumbnail
    val swipeThumbnail = studioSnapshot.swipeThumbnail
    val swipeSensitivity = studioSnapshot.swipeSensitivity
    val videoOnMobile = studioSnapshot.videoOnMobile

    val hasValidDuration = durationMs > 0L
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val rawProgress = if (hasValidDuration) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val displayProgress = if (isScrubbing) scrubFraction else rawProgress
    val displayPosMs = if (isScrubbing && hasValidDuration) (scrubFraction * durationMs).toLong() else positionMs

    val appContext = remember(context) { context.applicationContext }
    val initialArtModel = remember(artUri, title, artist) {
        resolveStudioArtModelInitial(artUri, title, artist)
    }
    val resolvedArtModel by produceState<Any?>(
        initialValue = initialArtModel,
        key1 = artUri,
        key2 = title,
        key3 = artist
    ) {
        value = initialArtModel
        val resolved = withContext(Dispatchers.IO) {
            resolveStudioArtModelIo(appContext, artUri, title, artist)
        }
        if (resolved != value) {
            value = resolved
        }
    }
    val imageRequest = remember(context, resolvedArtModel, artUri, title, artist) {
        resolvedArtModel?.let { model ->
            val stableKey = artUri?.takeIf { it.isNotBlank() } ?: "${artist.orEmpty()}_${title.orEmpty()}"
            ImageRequest.Builder(context)
                .data(model)
                .diskCacheKey(stableKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(true)
                .build()
        }
    }

    val isDarkPalette = design == StudioPlayerDesign.FULL_ART ||
        design == StudioPlayerDesign.VIDEO ||
        bgStyle != StudioPlayerBgStyle.DEFAULT ||
        ThemeState.isDarkMode ||
        ThemeState.isLiquidGlassTheme
    val effectivePureBlack = isDarkPalette && studioSnapshot.pureBlack

    val ink = if (isDarkPalette) Color.White else cs.onBackground
    val mutedInk = ink.copy(alpha = 0.68f)

    val palette = remember(buttonsStyle, cs.primary, cs.onPrimary, cs.tertiary, cs.onTertiary, ink, isDarkPalette) {
        when (buttonsStyle) {
            StudioPlayerButtonsStyle.PRIMARY -> StudioButtonPalette(
                playBg = cs.primary,
                playFg = cs.onPrimary,
                activeAccent = cs.primary,
                chipBg = cs.primary.copy(alpha = 0.16f),
                inactiveTrack = ink.copy(alpha = 0.22f)
            )
            StudioPlayerButtonsStyle.TERTIARY -> StudioButtonPalette(
                playBg = cs.tertiary,
                playFg = cs.onTertiary,
                activeAccent = cs.tertiary,
                chipBg = cs.tertiary.copy(alpha = 0.16f),
                inactiveTrack = ink.copy(alpha = 0.22f)
            )
            StudioPlayerButtonsStyle.DEFAULT -> StudioButtonPalette(
                playBg = if (isDarkPalette) Color.White else cs.onBackground,
                playFg = if (isDarkPalette) Color(0xFF101318) else cs.background,
                activeAccent = if (isDarkPalette) Color.White else cs.primary,
                chipBg = ink.copy(alpha = 0.12f),
                inactiveTrack = ink.copy(alpha = 0.24f)
            )
        }
    }

    val onSliderChange: (Float) -> Unit = { frac ->
        isScrubbing = true
        scrubFraction = frac.coerceIn(0f, 1f)
    }
    val onSliderFinished: () -> Unit = {
        if (hasValidDuration) onSeek((scrubFraction * durationMs).toLong())
        isScrubbing = false
    }

    val isMeteredNetwork = remember(context) {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.isActiveNetworkMetered == true
        }.getOrDefault(false)
    }

    Box(modifier = modifier.fillMaxSize()) {
        StudioBackgroundLayer(
            bgStyle = bgStyle,
            pureBlack = effectivePureBlack,
            imageRequest = imageRequest,
            hideThumbnail = hideThumbnail,
            primaryColor = cs.primary,
            surfaceColor = cs.background
        )

        val safeTitle = title?.ifBlank { "No song playing" } ?: "No song playing"
        val safeArtist = artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist"

        when (design) {
            StudioPlayerDesign.CLASSIC -> ClassicStudioLayout(
                title = safeTitle,
                artist = safeArtist,
                imageRequest = imageRequest,
                cropAlbumArt = cropAlbumArt,
                hideThumbnail = hideThumbnail,
                swipeThumbnail = swipeThumbnail,
                swipeSensitivity = swipeSensitivity,
                displayProgress = displayProgress,
                displayPosMs = displayPosMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                sliderStyle = sliderStyle,
                palette = palette,
                ink = ink,
                mutedInk = mutedInk,
                audioQuality = audioQuality,
                onQualityBadgeClick = onQualityBadgeClick,
                onSliderChange = onSliderChange,
                onSliderFinished = onSliderFinished,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOpenLyrics = onOpenLyrics,
                onOptionsClick = onOptionsClick,
                showInternalDockButtons = showInternalDockButtons
            )

            StudioPlayerDesign.FULL_ART -> FullArtStudioLayout(
                title = safeTitle,
                artist = safeArtist,
                imageRequest = imageRequest,
                cropAlbumArt = cropAlbumArt,
                hideThumbnail = hideThumbnail,
                swipeThumbnail = swipeThumbnail,
                swipeSensitivity = swipeSensitivity,
                displayProgress = displayProgress,
                displayPosMs = displayPosMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                sliderStyle = sliderStyle,
                palette = palette,
                audioQuality = audioQuality,
                onQualityBadgeClick = onQualityBadgeClick,
                onSliderChange = onSliderChange,
                onSliderFinished = onSliderFinished,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOpenLyrics = onOpenLyrics,
                onOptionsClick = onOptionsClick,
                showInternalDockButtons = showInternalDockButtons
            )

            StudioPlayerDesign.RECORD -> RecordStudioLayout(
                title = safeTitle,
                artist = safeArtist,
                imageRequest = imageRequest,
                cropAlbumArt = cropAlbumArt,
                hideThumbnail = hideThumbnail,
                displayProgress = displayProgress,
                displayPosMs = displayPosMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                sliderStyle = sliderStyle,
                palette = palette,
                ink = ink,
                mutedInk = mutedInk,
                onSeekFraction = { frac -> if (hasValidDuration) onSeek((frac.coerceIn(0f, 1f) * durationMs).toLong()) },
                onSliderChange = onSliderChange,
                onSliderFinished = onSliderFinished,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOptionsClick = onOptionsClick,
                showInternalDockButtons = showInternalDockButtons
            )

            StudioPlayerDesign.CASSETTE -> CassetteStudioLayout(
                title = safeTitle,
                artist = safeArtist,
                imageRequest = imageRequest,
                hideThumbnail = hideThumbnail,
                displayProgress = displayProgress,
                displayPosMs = displayPosMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                palette = palette,
                ink = ink,
                mutedInk = mutedInk,
                onSeekFraction = { frac -> if (hasValidDuration) onSeek((frac.coerceIn(0f, 1f) * durationMs).toLong()) },
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOptionsClick = onOptionsClick,
                showInternalDockButtons = showInternalDockButtons
            )

            StudioPlayerDesign.RADIO -> RadioStudioLayout(
                title = safeTitle,
                artist = safeArtist,
                imageRequest = imageRequest,
                cropAlbumArt = cropAlbumArt,
                hideThumbnail = hideThumbnail,
                displayProgress = displayProgress,
                displayPosMs = displayPosMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                palette = palette,
                ink = ink,
                mutedInk = mutedInk,
                onSeekFraction = { frac -> if (hasValidDuration) onSeek((frac.coerceIn(0f, 1f) * durationMs).toLong()) },
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOptionsClick = onOptionsClick,
                showInternalDockButtons = showInternalDockButtons
            )

            StudioPlayerDesign.VIDEO -> VideoStudioLayout(
                title = safeTitle,
                artist = safeArtist,
                imageRequest = imageRequest,
                cropAlbumArt = cropAlbumArt,
                hideThumbnail = hideThumbnail,
                swipeThumbnail = swipeThumbnail,
                swipeSensitivity = swipeSensitivity,
                showDataSaverPill = isMeteredNetwork && !videoOnMobile,
                allowVideoLookup = !isMeteredNetwork || videoOnMobile,
                displayProgress = displayProgress,
                displayPosMs = displayPosMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                sliderStyle = sliderStyle,
                palette = palette,
                audioQuality = audioQuality,
                onQualityBadgeClick = onQualityBadgeClick,
                onSliderChange = onSliderChange,
                onSliderFinished = onSliderFinished,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onToggleFavorite = onToggleFavorite,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOpenLyrics = onOpenLyrics,
                onOptionsClick = onOptionsClick,
                showInternalDockButtons = showInternalDockButtons
            )
        }
    }
}

private data class StudioButtonPalette(
    val playBg: Color,
    val playFg: Color,
    val activeAccent: Color,
    val chipBg: Color,
    val inactiveTrack: Color
)

private val STUDIO_YT_ID_REGEX = Regex("""/vi/([a-zA-Z0-9_-]{11})/""")

private fun resolveStudioArtModelInitial(
    artUri: String?,
    title: String?,
    artist: String?
): Any? {
    val cleanArt = artUri?.trim().orEmpty()
    return when {
        cleanArt.startsWith("/") -> Uri.fromFile(File(cleanArt))
        cleanArt.startsWith("file://") || cleanArt.startsWith("content://") -> Uri.parse(cleanArt)
        !title.isNullOrBlank() || !artist.isNullOrBlank() -> ArtworkModel(
            title = title,
            artist = artist,
            localUri = cleanArt.ifBlank { null }
        )
        else -> cleanArt.ifBlank { null }
    }
}

private fun resolveStudioArtModelIo(
    context: Context,
    artUri: String?,
    title: String?,
    artist: String?
): Any? {
    val cleanArt = artUri?.trim().orEmpty()
    return when {
        cleanArt.startsWith("/") -> Uri.fromFile(File(cleanArt))
        cleanArt.startsWith("file://") || cleanArt.startsWith("content://") -> Uri.parse(cleanArt)
        else -> {
            val ytId = STUDIO_YT_ID_REGEX.find(cleanArt)?.groupValues?.getOrNull(1)
            val localArtFile = ytId?.let { File(File(context.filesDir, "artwork"), "$it.jpg") }
            if (localArtFile != null && localArtFile.exists() && localArtFile.length() > 512L) {
                Uri.fromFile(localArtFile)
            } else if (!title.isNullOrBlank() || !artist.isNullOrBlank()) {
                ArtworkModel(
                    title = title,
                    artist = artist,
                    localUri = cleanArt.ifBlank { null }
                )
            } else {
                cleanArt.ifBlank { null }
            }
        }
    }
}

@Composable
private fun StudioBackgroundLayer(
    bgStyle: StudioPlayerBgStyle,
    pureBlack: Boolean,
    imageRequest: ImageRequest?,
    hideThumbnail: Boolean,
    primaryColor: Color,
    surfaceColor: Color
) {
    val baseBg = if (pureBlack) Color.Black else surfaceColor
    when (bgStyle) {
        StudioPlayerBgStyle.DEFAULT -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(baseBg)
            )
        }

        StudioPlayerBgStyle.GRADIENT -> {
            val top = lerp(primaryColor, Color.Black, 0.52f)
            val mid = lerp(primaryColor, Color(0xFF0E1117), 0.78f)
            val bottom = if (pureBlack) Color.Black else Color(0xFF090B0F)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(top, mid, bottom)))
            )
        }

        StudioPlayerBgStyle.BLUR -> {
            Box(modifier = Modifier.fillMaxSize().background(if (pureBlack) Color.Black else Color(0xFF0B0D12))) {
                if (!hideThumbnail && imageRequest != null) {
                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.fillMaxSize().blur(38.dp)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.62f else 0.34f,
                        modifier = blurMod
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Black.copy(alpha = 0.64f),
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    subtitle: String,
    ink: Color,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOptionsClick: () -> Unit,
    showQueueButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = ink,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                text = "NOW PLAYING",
                color = ink.copy(alpha = 0.62f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Text(
                text = subtitle,
                color = ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showQueueButton) {
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.12f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onOptionsClick,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "Options",
                    tint = ink,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun Modifier.studioSwipeToSkip(
    enabled: Boolean,
    sensitivity: Float,
    onNext: () -> Unit,
    onPrevious: () -> Unit
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(stiffness = 450f),
        label = "studio_swipe_offset"
    )
    val thresholdPx = with(density) {
        (140.dp * (1.25f - sensitivity.coerceIn(0.1f, 1f))).toPx().coerceAtLeast(36f)
    }
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)
    return this
        .graphicsLayer { translationX = animatedOffset * 0.35f }
        .pointerInput(enabled, thresholdPx) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-thresholdPx * 1.6f, thresholdPx * 1.6f)
                },
                onDragEnd = {
                    when {
                        dragOffsetX <= -thresholdPx -> latestOnNext()
                        dragOffsetX >= thresholdPx -> latestOnPrevious()
                    }
                    dragOffsetX = 0f
                },
                onDragCancel = { dragOffsetX = 0f }
            )
        }
}

@Composable
private fun StudioTransportRow(
    isPlaying: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    palette: StudioButtonPalette,
    ink: Color,
    onToggleShuffle: () -> Unit,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (isShuffleOn) palette.activeAccent else ink.copy(alpha = 0.54f),
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(onClick = onPreviousClick, modifier = Modifier.size(52.dp)) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = ink,
                modifier = Modifier.size(34.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(68.dp)
                .shadow(12.dp, CircleShape, spotColor = palette.playBg.copy(alpha = 0.4f))
                .clip(CircleShape)
                .background(palette.playBg)
                .clickable(onClick = onPlayPauseClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = palette.playFg,
                modifier = Modifier.size(36.dp)
            )
        }
        IconButton(onClick = onNextClick, modifier = Modifier.size(52.dp)) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = ink,
                modifier = Modifier.size(34.dp)
            )
        }
        IconButton(onClick = onCycleRepeatMode, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = if (repeatMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Repeat",
                tint = if (repeatMode > 0) palette.activeAccent else ink.copy(alpha = 0.54f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun StudioTimeRow(
    positionMs: Long,
    durationMs: Long,
    ink: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = formatDuration(positionMs.coerceAtLeast(0L)),
            color = ink.copy(alpha = 0.78f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = if (durationMs > 0L) formatDuration(durationMs) else "--:--",
            color = ink.copy(alpha = 0.62f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun StudioPlaceholderArt(
    ink: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    listOf(ink.copy(alpha = 0.14f), ink.copy(alpha = 0.05f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = ink.copy(alpha = 0.42f),
            modifier = Modifier.size(72.dp)
        )
    }
}

// ── 1. CLASSIC ───────────────────────────────────────────────────────────────

@Composable
private fun ClassicStudioLayout(
    title: String,
    artist: String,
    imageRequest: ImageRequest?,
    cropAlbumArt: Boolean,
    hideThumbnail: Boolean,
    swipeThumbnail: Boolean,
    swipeSensitivity: Float,
    displayProgress: Float,
    displayPosMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    sliderStyle: StudioSliderStyle,
    palette: StudioButtonPalette,
    ink: Color,
    mutedInk: Color,
    audioQuality: AudioQualityInfo,
    onQualityBadgeClick: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOptionsClick: () -> Unit,
    showInternalDockButtons: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioTopBar(
            subtitle = "Classic",
            ink = ink,
            onBackClick = onBackClick,
            onOpenQueue = onOpenQueue,
            onOptionsClick = onOptionsClick,
            showQueueButton = showInternalDockButtons
        )

        Spacer(modifier = Modifier.weight(0.5f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .aspectRatio(1f)
                .studioSwipeToSkip(swipeThumbnail, swipeSensitivity, onNextClick, onPreviousClick)
                .shadow(24.dp, RoundedCornerShape(26.dp), spotColor = Color.Black.copy(alpha = 0.45f))
                .clip(RoundedCornerShape(26.dp))
                .background(ink.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (!hideThumbnail && imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                StudioPlaceholderArt(ink = ink, modifier = Modifier.fillMaxSize())
            }
        }

        Spacer(modifier = Modifier.weight(0.7f))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = ink,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = artist,
                        color = mutedInk,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) Color(0xFFFF4D67) else ink.copy(alpha = 0.72f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            StudioSliderBar(
                value = displayProgress,
                onValueChange = onSliderChange,
                onValueChangeFinished = onSliderFinished,
                style = sliderStyle,
                activeColor = palette.activeAccent,
                inactiveColor = palette.inactiveTrack,
                thumbColor = palette.activeAccent,
                isPlaying = isPlaying
            )
            StudioTimeRow(positionMs = displayPosMs, durationMs = durationMs, ink = ink)

            Spacer(Modifier.height(12.dp))

            StudioTransportRow(
                isPlaying = isPlaying,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                palette = palette,
                ink = ink,
                onToggleShuffle = onToggleShuffle,
                onPreviousClick = onPreviousClick,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onCycleRepeatMode = onCycleRepeatMode
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
            ) {
                if (showInternalDockButtons) {
                    StudioActionChip(
                        icon = Icons.Rounded.Lyrics,
                        label = "Lyrics",
                        bg = palette.chipBg,
                        ink = ink,
                        onClick = onOpenLyrics
                    )
                }
                StudioActionChip(
                    icon = Icons.Rounded.GraphicEq,
                    label = audioQuality.displayBadge.ifBlank { "HQ" },
                    bg = palette.chipBg,
                    ink = ink,
                    onClick = onQualityBadgeClick
                )
                if (showInternalDockButtons) {
                    StudioActionChip(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = "Queue",
                        bg = palette.chipBg,
                        ink = ink,
                        onClick = onOpenQueue
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    ink: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(34.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
            Text(label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

// ── 2. FULL ART ──────────────────────────────────────────────────────────────

@Composable
private fun FullArtStudioLayout(
    title: String,
    artist: String,
    imageRequest: ImageRequest?,
    cropAlbumArt: Boolean,
    hideThumbnail: Boolean,
    swipeThumbnail: Boolean,
    swipeSensitivity: Float,
    displayProgress: Float,
    displayPosMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    sliderStyle: StudioSliderStyle,
    palette: StudioButtonPalette,
    audioQuality: AudioQualityInfo,
    onQualityBadgeClick: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOptionsClick: () -> Unit,
    showInternalDockButtons: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .studioSwipeToSkip(swipeThumbnail, swipeSensitivity, onNextClick, onPreviousClick)
    ) {
        if (!hideThumbnail && imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = title,
                contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF252D3F), Color(0xFF0C0E13))))
            ) {
                StudioPlaceholderArt(ink = Color.White, modifier = Modifier.fillMaxSize())
            }
        }

        // Top & Bottom gradient scrims for crisp readability over any cover.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.52f),
                        0.22f to Color.Transparent,
                        0.48f to Color.Black.copy(alpha = 0.25f),
                        0.72f to Color.Black.copy(alpha = 0.78f),
                        1.0f to Color.Black.copy(alpha = 0.96f)
                    )
                )
        )

        StudioTopBar(
            subtitle = "Full Art",
            ink = Color.White,
            onBackClick = onBackClick,
            onOpenQueue = onOpenQueue,
            onOptionsClick = onOptionsClick,
            showQueueButton = showInternalDockButtons,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 92.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) Color(0xFFFF4D67) else Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioActionChip(
                    icon = Icons.Rounded.GraphicEq,
                    label = audioQuality.displayBadge.ifBlank { "HI-RES" },
                    bg = Color.White.copy(alpha = 0.16f),
                    ink = Color.White,
                    onClick = onQualityBadgeClick
                )
                if (showInternalDockButtons) {
                    StudioActionChip(
                        icon = Icons.Rounded.Lyrics,
                        label = "Lyrics",
                        bg = Color.White.copy(alpha = 0.16f),
                        ink = Color.White,
                        onClick = onOpenLyrics
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            StudioSliderBar(
                value = displayProgress,
                onValueChange = onSliderChange,
                onValueChangeFinished = onSliderFinished,
                style = sliderStyle,
                activeColor = palette.activeAccent,
                inactiveColor = Color.White.copy(alpha = 0.28f),
                thumbColor = palette.activeAccent,
                isPlaying = isPlaying
            )
            StudioTimeRow(positionMs = displayPosMs, durationMs = durationMs, ink = Color.White)

            Spacer(Modifier.height(12.dp))

            StudioTransportRow(
                isPlaying = isPlaying,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                palette = palette,
                ink = Color.White,
                onToggleShuffle = onToggleShuffle,
                onPreviousClick = onPreviousClick,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onCycleRepeatMode = onCycleRepeatMode
            )
        }
    }
}

// ── 3. RECORD (Spinning Vinyl + Pivoted Tonearm + Drag/Angle Seek) ───────────

@Composable
private fun RecordStudioLayout(
    title: String,
    artist: String,
    imageRequest: ImageRequest?,
    cropAlbumArt: Boolean,
    hideThumbnail: Boolean,
    displayProgress: Float,
    displayPosMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    sliderStyle: StudioSliderStyle,
    palette: StudioButtonPalette,
    ink: Color,
    mutedInk: Color,
    onSeekFraction: (Float) -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOptionsClick: () -> Unit,
    showInternalDockButtons: Boolean = false
) {
    val spinAngle = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        while (isActive && isPlaying) {
            val target = spinAngle.value + 360f
            spinAngle.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 8500, easing = LinearEasing)
            )
            if (spinAngle.value >= 360f) spinAngle.snapTo(spinAngle.value % 360f)
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 24f + displayProgress * 12f else 2f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 180f),
        label = "tonearm_angle"
    )

    var lastAngleDeg by remember { mutableFloatStateOf(0f) }
    var scrubAccumProgress by remember { mutableFloatStateOf(displayProgress) }
    val latestDisplayProgress by rememberUpdatedState(displayProgress)
    val latestOnSeekFraction by rememberUpdatedState(onSeekFraction)
    val latestOnSliderChange by rememberUpdatedState(onSliderChange)
    val latestOnSliderFinished by rememberUpdatedState(onSliderFinished)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioTopBar(
            subtitle = "Vinyl Record",
            ink = ink,
            onBackClick = onBackClick,
            onOpenQueue = onOpenQueue,
            onOptionsClick = onOptionsClick,
            showQueueButton = showInternalDockButtons
        )

        Spacer(modifier = Modifier.weight(0.5f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            // Spinning Vinyl LP disc with direct angle/horizontal seek gesture.
            Box(
                modifier = Modifier
                    .fillMaxSize(0.88f)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                lastAngleDeg = Math.toDegrees(atan2((start.y - cy).toDouble(), (start.x - cx).toDouble())).toFloat()
                                scrubAccumProgress = latestDisplayProgress
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val curr = Math.toDegrees(atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble())).toFloat()
                                var delta = curr - lastAngleDeg
                                if (delta > 180f) delta -= 360f
                                if (delta < -180f) delta += 360f
                                lastAngleDeg = curr
                                val combined = (delta / 360f) + (dragAmount.x / (size.width * 2.5f))
                                scrubAccumProgress = (scrubAccumProgress + combined).coerceIn(0f, 1f)
                                latestOnSliderChange(scrubAccumProgress)
                            },
                            onDragEnd = { latestOnSeekFraction(scrubAccumProgress); latestOnSliderFinished() },
                            onDragCancel = { latestOnSliderFinished() }
                        )
                    }
                    .graphicsLayer { rotationZ = spinAngle.value },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    // Disc base
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF1A1B20), Color(0xFF0B0C0F), Color(0xFF17181E)),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                    // Grooves
                    for (i in 1..14) {
                        val gr = r * (0.42f + i * 0.038f)
                        drawCircle(
                            color = Color.White.copy(alpha = if (i % 3 == 0) 0.10f else 0.04f),
                            radius = gr,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    // Diagonal specular reflection wedges
                    drawArc(
                        color = Color.White.copy(alpha = 0.09f),
                        startAngle = -55f,
                        sweepAngle = 38f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = size
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.07f),
                        startAngle = 125f,
                        sweepAngle = 36f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = size
                    )
                    // Subtle outer rim
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = r - 1.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Center album art label
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.42f)
                        .clip(CircleShape)
                        .border(2.5.dp, Color(0xFF23252C), CircleShape)
                        .background(Color(0xFF1F222A)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!hideThumbnail && imageRequest != null) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = title,
                            contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(34.dp))
                    }
                    // Spindle hole
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B0C0F))
                            .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    )
                }
            }

            // Pivoted Tonearm anchored near top-right corner.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(width = 56.dp, height = 175.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.75f, 0.12f)
                        rotationZ = tonearmAngle
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pivot = Offset(size.width * 0.75f, size.height * 0.12f)
                    val elbow = Offset(size.width * 0.58f, size.height * 0.72f)
                    val head = Offset(size.width * 0.30f, size.height * 0.90f)
                    // Base mount
                    drawCircle(color = Color(0xFF3E4149), radius = 16.dp.toPx(), center = pivot)
                    drawCircle(color = Color(0xFFC2C6CE), radius = 9.dp.toPx(), center = pivot)
                    // Arm tube
                    drawLine(Color(0xFFD8DCE3), pivot, elbow, strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(Color(0xFFD8DCE3), elbow, head, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                    // Cartridge headshell
                    drawRoundRect(
                        color = palette.activeAccent,
                        topLeft = Offset(head.x - 8.dp.toPx(), head.y - 6.dp.toPx()),
                        size = Size(16.dp.toPx(), 18.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(0.6f))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = mutedInk, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        "Favorite",
                        tint = if (isFavorite) Color(0xFFFF4D67) else ink.copy(alpha = 0.72f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            StudioSliderBar(
                value = displayProgress,
                onValueChange = onSliderChange,
                onValueChangeFinished = onSliderFinished,
                style = sliderStyle,
                activeColor = palette.activeAccent,
                inactiveColor = palette.inactiveTrack,
                thumbColor = palette.activeAccent,
                isPlaying = isPlaying
            )
            StudioTimeRow(positionMs = displayPosMs, durationMs = durationMs, ink = ink)
            Spacer(Modifier.height(10.dp))
            StudioTransportRow(
                isPlaying = isPlaying,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                palette = palette,
                ink = ink,
                onToggleShuffle = onToggleShuffle,
                onPreviousClick = onPreviousClick,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onCycleRepeatMode = onCycleRepeatMode
            )
        }
    }
}

// ── 4. CASSETTE (Dual Reels + Tape Pack Transfer + 36-Bar Waveform Seek) ────

@Composable
private fun CassetteStudioLayout(
    title: String,
    artist: String,
    imageRequest: ImageRequest?,
    hideThumbnail: Boolean,
    displayProgress: Float,
    displayPosMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    palette: StudioButtonPalette,
    ink: Color,
    mutedInk: Color,
    onSeekFraction: (Float) -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOptionsClick: () -> Unit,
    showInternalDockButtons: Boolean = false
) {
    val reelSpin = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        while (isActive && isPlaying) {
            val target = reelSpin.value + 360f
            reelSpin.animateTo(target, tween(3400, easing = LinearEasing))
            if (reelSpin.value >= 360f) reelSpin.snapTo(reelSpin.value % 360f)
        }
    }

    val waveformHeights = remember(title, artist) {
        val seed = (title + artist).hashCode()
        List(36) { i ->
            val v = abs(sin((i * 0.58) + (seed % 17) * 0.37) * 0.65 + cos(i * 1.13) * 0.35).toFloat()
            v.coerceIn(0.18f, 1.0f)
        }
    }

    val latestOnSeekFraction by rememberUpdatedState(onSeekFraction)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioTopBar(
            subtitle = "Cassette Deck",
            ink = ink,
            onBackClick = onBackClick,
            onOpenQueue = onOpenQueue,
            onOptionsClick = onOptionsClick,
            showQueueButton = showInternalDockButtons
        )

        Spacer(modifier = Modifier.weight(0.5f))

        // Cassette shell
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .aspectRatio(1.52f)
                .shadow(20.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2B2E36), Color(0xFF191B21))))
                .border(1.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            // Corner screws
            listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd).forEach { align ->
                Box(
                    modifier = Modifier
                        .align(align)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF6B707B))
                )
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Label sticker
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF3ECDD))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!hideThumbnail && imageRequest != null) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(5.dp))
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SIDE A  •  ${formatDuration(displayPosMs)}", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB34124), fontFamily = FontFamily.Monospace)
                        Text(title, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1E1E1E), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, fontSize = 11.sp, color = Color(0xFF555555), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Transparent tape window with dual reels & progress-proportional tape packs
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 10.dp, horizontal = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0E0F13))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cy = size.height / 2f
                        val leftCx = size.width * 0.28f
                        val rightCx = size.width * 0.72f
                        val maxPack = size.height * 0.44f
                        val minPack = size.height * 0.20f
                        val leftPackR = minPack + (maxPack - minPack) * (1f - displayProgress)
                        val rightPackR = minPack + (maxPack - minPack) * displayProgress

                        // Tape ribbon connecting bottom edges
                        drawLine(
                            color = Color(0xFF3E2920),
                            start = Offset(leftCx, cy + leftPackR * 0.7f),
                            end = Offset(rightCx, cy + rightPackR * 0.7f),
                            strokeWidth = 3.dp.toPx()
                        )
                        // Tape packs
                        drawCircle(Color(0xFF3B241A), leftPackR, Offset(leftCx, cy))
                        drawCircle(Color(0xFF3B241A), rightPackR, Offset(rightCx, cy))

                        // Rotating white reel hubs with 6 spokes
                        listOf(leftCx, rightCx).forEach { cx ->
                            val hubR = size.height * 0.17f
                            drawCircle(Color(0xFFE7E8EC), hubR, Offset(cx, cy))
                            drawCircle(Color(0xFF14151A), hubR * 0.56f, Offset(cx, cy))
                            rotate(degrees = reelSpin.value, pivot = Offset(cx, cy)) {
                                for (k in 0 until 6) {
                                    val ang = k * 60.0 * PI / 180.0
                                    val sx = cx + (hubR * 0.58f) * cos(ang).toFloat()
                                    val sy = cy + (hubR * 0.58f) * sin(ang).toFloat()
                                    val ex = cx + (hubR * 0.92f) * cos(ang).toFloat()
                                    val ey = cy + (hubR * 0.92f) * sin(ang).toFloat()
                                    drawLine(Color(0xFF2B2E36), Offset(sx, sy), Offset(ex, ey), strokeWidth = 2.dp.toPx())
                                }
                            }
                        }
                    }
                }

                // Bottom trapezoid capstan bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(14.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF121318)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("TYPE II  •  CrO₂  •  90", fontSize = 8.sp, color = Color.White.copy(alpha = 0.45f), fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.weight(0.45f))

        // 36-bar interactive waveform seek strip
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            latestOnSeekFraction((offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f))
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            latestOnSeekFraction((change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f))
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                waveformHeights.forEachIndexed { idx, h ->
                    val frac = idx.toFloat() / waveformHeights.size.toFloat()
                    val played = frac <= displayProgress
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(h)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (played) palette.activeAccent else ink.copy(alpha = 0.22f))
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            StudioTimeRow(positionMs = displayPosMs, durationMs = durationMs, ink = ink)

            Spacer(Modifier.height(14.dp))

            // Tactile retro transport deck keys
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ink.copy(alpha = 0.08f))
                    .border(1.dp, ink.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RetroDeckKey(
                    icon = Icons.Rounded.Shuffle,
                    active = isShuffleOn,
                    activeColor = palette.activeAccent,
                    ink = ink,
                    onClick = onToggleShuffle
                )
                RetroDeckKey(
                    icon = Icons.Rounded.SkipPrevious,
                    active = false,
                    activeColor = palette.activeAccent,
                    ink = ink,
                    onClick = onPreviousClick
                )
                Box(
                    modifier = Modifier
                        .size(width = 68.dp, height = 46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.playBg)
                        .clickable(onClick = onPlayPauseClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (isPlaying) "Pause" else "Play",
                        tint = palette.playFg,
                        modifier = Modifier.size(28.dp)
                    )
                }
                RetroDeckKey(
                    icon = Icons.Rounded.SkipNext,
                    active = false,
                    activeColor = palette.activeAccent,
                    ink = ink,
                    onClick = onNextClick
                )
                RetroDeckKey(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    active = isFavorite,
                    activeColor = Color(0xFFFF4D67),
                    ink = ink,
                    onClick = onToggleFavorite
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (repeatMode > 0) "Repeat: ${if (repeatMode == 1) "One" else "All"} (tap to cycle)" else "Repeat: Off (tap to cycle)",
                color = mutedInk,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(onClick = onCycleRepeatMode)
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun RetroDeckKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: Color,
    ink: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.2f) else ink.copy(alpha = 0.08f))
            .border(1.dp, if (active) activeColor.copy(alpha = 0.5f) else ink.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = if (active) activeColor else ink, modifier = Modifier.size(21.dp))
    }
}

// ── 5. RADIO (Analog FM Dial + Speaker Grille + AudioManager Volume Knob) ───

@Composable
private fun RadioStudioLayout(
    title: String,
    artist: String,
    imageRequest: ImageRequest?,
    cropAlbumArt: Boolean,
    hideThumbnail: Boolean,
    displayProgress: Float,
    displayPosMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    palette: StudioButtonPalette,
    ink: Color,
    mutedInk: Color,
    onSeekFraction: (Float) -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOptionsClick: () -> Unit,
    showInternalDockButtons: Boolean = false
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVolume = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var volumeFraction by remember {
        mutableFloatStateOf(
            runCatching {
                (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8).toFloat() / maxVolume.toFloat()
            }.getOrDefault(0.5f)
        )
    }
    var lastVolumeInt by remember { mutableIntStateOf((volumeFraction * maxVolume).roundToInt()) }
    val latestOnSeekFraction by rememberUpdatedState(onSeekFraction)

    DisposableEffect(context, audioManager, maxVolume) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC)
                    if (streamType == AudioManager.STREAM_MUSIC) {
                        val vol = runCatching {
                            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)
                        }.getOrNull() ?: return
                        val clamped = vol.coerceIn(0, maxVolume)
                        lastVolumeInt = clamped
                        volumeFraction = clamped.toFloat() / maxVolume.toFloat()
                    }
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val frequencyMhz = 88.0f + displayProgress * 20.0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioTopBar(
            subtitle = "FM Radio",
            ink = ink,
            onBackClick = onBackClick,
            onOpenQueue = onOpenQueue,
            onOptionsClick = onOptionsClick,
            showQueueButton = showInternalDockButtons
        )

        Spacer(Modifier.height(8.dp))

        // Analog FM Dial Window (tap/drag needle to seek!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .height(106.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2B2214), Color(0xFF17120A))))
                .border(1.5.dp, Color(0xFFD99B4E).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        latestOnSeekFraction((offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        latestOnSeekFraction((change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f))
                    }
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = String.format("%.1f MHz", frequencyMhz),
                        color = Color(0xFFFFCA6A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = if (isPlaying) "ON AIR" else "STANDBY",
                        color = if (isPlaying) Color(0xFFFF5A4E) else Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    )
                }

                Box(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ticks = 40
                        val yBase = size.height * 0.78f
                        for (i in 0..ticks) {
                            val x = size.width * (i.toFloat() / ticks.toFloat())
                            val major = i % 5 == 0
                            val h = if (major) 20.dp.toPx() else 10.dp.toPx()
                            drawLine(
                                color = Color(0xFFFFDF9B).copy(alpha = if (major) 0.85f else 0.35f),
                                start = Offset(x, yBase),
                                end = Offset(x, yBase - h),
                                strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx()
                            )
                        }
                        val needleX = size.width * displayProgress.coerceIn(0f, 1f)
                        drawLine(
                            color = Color(0xFFFF3B30),
                            start = Offset(needleX, 0f),
                            end = Offset(needleX, size.height),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(Color(0xFFFF6B61), 5.dp.toPx(), Offset(needleX, yBase))
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("88", "92", "96", "100", "104", "108").forEach { freq ->
                        Text(freq, color = Color(0xFFE6C88C).copy(alpha = 0.65f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Vintage speaker grille with artwork inset
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1A1B1E))
                .border(1.dp, ink.copy(alpha = 0.14f), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 12.dp.toPx()
                var y = step
                while (y < size.height) {
                    var x = step
                    while (x < size.width) {
                        drawCircle(Color.White.copy(alpha = 0.08f), 2.dp.toPx(), Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.76f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, Color(0xFFD99B4E).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .background(Color(0xFF111216)),
                contentAlignment = Alignment.Center
            ) {
                if (!hideThumbnail && imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = title,
                        contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    StudioPlaceholderArt(ink = Color.White, modifier = Modifier.fillMaxSize())
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = mutedInk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        "Favorite",
                        tint = if (isFavorite) Color(0xFFFF4D67) else ink.copy(alpha = 0.72f)
                    )
                }
            }

            StudioTimeRow(positionMs = displayPosMs, durationMs = durationMs, ink = ink)

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Interactive AudioManager rotary volume knob
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .pointerInput(audioManager, maxVolume) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val delta = (-dragAmount.y + dragAmount.x) / 220f
                                    volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                                    val nextVol = (volumeFraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                    if (nextVol != lastVolumeInt) {
                                        lastVolumeInt = nextVol
                                        runCatching {
                                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2f
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color(0xFF3E424A), Color(0xFF1C1E24))),
                                radius = r - 2.dp.toPx()
                            )
                            drawCircle(
                                color = Color(0xFFD99B4E).copy(alpha = 0.65f),
                                radius = r - 2.dp.toPx(),
                                style = Stroke(2.dp.toPx())
                            )
                            val knobDeg = -135f + volumeFraction * 270f
                            val rad = (knobDeg - 90f) * PI / 180.0
                            val ix = center.x + (r * 0.60f) * cos(rad).toFloat()
                            val iy = center.y + (r * 0.60f) * sin(rad).toFloat()
                            drawCircle(Color(0xFFFFCA6A), 4.dp.toPx(), Offset(ix, iy))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.VolumeUp, null, tint = mutedInk, modifier = Modifier.size(12.dp))
                        Text("${(volumeFraction * 100).roundToInt()}%", color = mutedInk, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                // Compact transport buttons beside knob
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (isShuffleOn) palette.activeAccent else ink.copy(alpha = 0.55f), modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onPreviousClick, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = ink, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(palette.playBg)
                            .clickable(onClick = onPlayPauseClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (isPlaying) "Pause" else "Play",
                            tint = palette.playFg,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = onNextClick, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Next", tint = ink, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = onCycleRepeatMode, modifier = Modifier.size(38.dp)) {
                        Icon(
                            if (repeatMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            "Repeat",
                            tint = if (repeatMode > 0) palette.activeAccent else ink.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

// ── 6. VIDEO (Top 68% Ken-Burns Stage + Data-Saver Pill + Compact Controls) ──

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface StudioVideoArtEntryPoint {
    fun innertubeApi(): com.myplayer.app.data.online.InnertubeApi
}

@Composable
private fun VideoStudioLayout(
    title: String,
    artist: String,
    imageRequest: ImageRequest?,
    cropAlbumArt: Boolean,
    hideThumbnail: Boolean,
    swipeThumbnail: Boolean,
    swipeSensitivity: Float,
    showDataSaverPill: Boolean,
    allowVideoLookup: Boolean,
    displayProgress: Float,
    displayPosMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    sliderStyle: StudioSliderStyle,
    palette: StudioButtonPalette,
    audioQuality: AudioQualityInfo,
    onQualityBadgeClick: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOptionsClick: () -> Unit,
    showInternalDockButtons: Boolean = false
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val videoArtPick by produceState<com.myplayer.app.data.videoart.VideoArtPick?>(
        initialValue = null,
        key1 = title,
        key2 = artist,
        key3 = allowVideoLookup
    ) {
        if (!allowVideoLookup || title.isBlank() || title == "No song playing") {
            value = null
            return@produceState
        }
        val cleanedArtists = com.myplayer.app.data.videoart.VideoArtText.splitArtists(
            listOf(artist).filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
        )
        val song = com.myplayer.app.data.videoart.VideoArtSong(
            title = title,
            artists = cleanedArtists,
            length = (durationMs / 1000L).toInt().coerceAtLeast(0)
        )
        value = withContext(Dispatchers.IO) {
            runCatching {
                val api = dagger.hilt.android.EntryPointAccessors.fromApplication(
                    appContext,
                    StudioVideoArtEntryPoint::class.java
                ).innertubeApi()
                com.myplayer.app.data.videoart.VideoArtFinder.find(
                    song = song,
                    musicSearch = { q ->
                        runCatching {
                            api.search(q, filtered = false).songs.map { row ->
                                com.myplayer.app.data.videoart.MusicVideoRow(
                                    videoId = row.videoId,
                                    title = row.title,
                                    artist = row.artist,
                                    musicVideoType = if (row.isVideo) "MUSIC_VIDEO_TYPE_OMV" else null,
                                    views = 0L,
                                    length = (row.durationMs / 1000L).toInt().coerceAtLeast(0)
                                )
                            }
                        }.getOrDefault(emptyList())
                    },
                    webSearch = { q ->
                        runCatching {
                            val extractor = org.schabi.newpipe.extractor.ServiceList.YouTube.getSearchExtractor(
                                q,
                                listOf("videos"),
                                ""
                            )
                            extractor.fetchPage()
                            extractor.initialPage?.items.orEmpty().mapNotNull { item ->
                                val stream = item as? org.schabi.newpipe.extractor.stream.StreamInfoItem
                                    ?: return@mapNotNull null
                                val vid = com.myplayer.app.data.online.InnertubeApi
                                    .extractYouTubeVideoId(stream.url.orEmpty())
                                    ?: return@mapNotNull null
                                com.myplayer.app.data.videoart.WebVideoRow(
                                    videoId = vid,
                                    title = stream.name.orEmpty(),
                                    channel = stream.uploaderName.orEmpty(),
                                    artistBadge = stream.isUploaderVerified,
                                    verified = stream.isUploaderVerified,
                                    views = stream.viewCount.coerceAtLeast(0L),
                                    length = stream.duration.coerceAtLeast(0L).toInt()
                                )
                            }
                        }.getOrDefault(emptyList())
                    }
                ).pick
            }.getOrNull()
        }
    }
    val videoThumbRequest = remember(context, videoArtPick?.videoId, allowVideoLookup) {
        val vid = videoArtPick?.videoId?.takeIf { allowVideoLookup && it.isNotBlank() } ?: return@remember null
        ImageRequest.Builder(context)
            .data("https://img.youtube.com/vi/$vid/hqdefault.jpg")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(true)
            .build()
    }

    val kbScaleState: State<Float>?
    val kbOffsetState: State<Float>?
    if (isPlaying) {
        val kenBurnsTransition = rememberInfiniteTransition(label = "video_ken_burns")
        kbScaleState = kenBurnsTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
            label = "kb_scale"
        )
        kbOffsetState = kenBurnsTransition.animateFloat(
            initialValue = -18f,
            targetValue = 18f,
            animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
            label = "kb_offset"
        )
    } else {
        kbScaleState = null
        kbOffsetState = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090D))
            .navigationBarsPadding()
            .padding(bottom = 92.dp)
    ) {
        // Top ~66% full-width video stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.66f)
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .studioSwipeToSkip(swipeThumbnail, swipeSensitivity, onNextClick, onPreviousClick)
                .background(Color(0xFF10141D))
        ) {
            if (!hideThumbnail && (imageRequest != null || videoThumbRequest != null)) {
                val kenBurnsMod = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = kbScaleState?.value ?: 1.02f
                        scaleX = s
                        scaleY = s
                        translationX = kbOffsetState?.value ?: 0f
                    }
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = title,
                        contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                        modifier = kenBurnsMod
                    )
                }
                if (videoThumbRequest != null) {
                    AsyncImage(
                        model = videoThumbRequest,
                        contentDescription = videoArtPick?.title ?: title,
                        contentScale = ContentScale.Crop,
                        modifier = kenBurnsMod
                    )
                }
            } else {
                StudioPlaceholderArt(ink = Color.White, modifier = Modifier.fillMaxSize())
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.56f),
                            0.24f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1.0f to Color(0xFF07090D)
                        )
                    )
            )

            StudioTopBar(
                subtitle = "Video Stage",
                ink = Color.White,
                onBackClick = onBackClick,
                onOpenQueue = onOpenQueue,
                onOptionsClick = onOptionsClick,
                showQueueButton = showInternalDockButtons,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Bottom badges inside video stage
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Videocam, null, tint = Color(0xFFFF5A5F), modifier = Modifier.size(14.dp))
                        Text(
                            text = if (videoArtPick != null) "VIDEO ART" else "VIDEO",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    }
                }
                if (showDataSaverPill) {
                    Surface(
                        color = Color(0xFF2B2214).copy(alpha = 0.86f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color(0xFFFFCA6A).copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "DATA SAVER",
                            color = Color(0xFFFFCA6A),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Bottom ~34% compact controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.34f)
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (showInternalDockButtons) {
                    IconButton(onClick = onOpenLyrics) {
                        Icon(Icons.Rounded.Lyrics, "Lyrics", tint = Color.White.copy(alpha = 0.82f))
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        "Favorite",
                        tint = if (isFavorite) Color(0xFFFF4D67) else Color.White.copy(alpha = 0.82f)
                    )
                }
            }

            Column {
                StudioSliderBar(
                    value = displayProgress,
                    onValueChange = onSliderChange,
                    onValueChangeFinished = onSliderFinished,
                    style = sliderStyle,
                    activeColor = palette.activeAccent,
                    inactiveColor = Color.White.copy(alpha = 0.24f),
                    thumbColor = palette.activeAccent,
                    isPlaying = isPlaying
                )
                StudioTimeRow(positionMs = displayPosMs, durationMs = durationMs, ink = Color.White)
            }

            StudioTransportRow(
                isPlaying = isPlaying,
                isShuffleOn = isShuffleOn,
                repeatMode = repeatMode,
                palette = palette,
                ink = Color.White,
                onToggleShuffle = onToggleShuffle,
                onPreviousClick = onPreviousClick,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onCycleRepeatMode = onCycleRepeatMode
            )
        }
    }
}
