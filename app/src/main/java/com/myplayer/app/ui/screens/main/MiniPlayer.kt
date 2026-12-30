package com.myplayer.app.ui.screens.main

import com.myplayer.app.ui.theme.liquidGlassSurface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.preferences.StudioMiniPlayerAction
import com.myplayer.app.data.preferences.StudioMiniPlayerBgStyle
import com.myplayer.app.data.preferences.StudioMiniPlayerDesign
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.ui.common.AlbumArtImage
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.CrimsonMiniPlayerBg
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.contrastInkFor
import kotlin.math.roundToLong

// Signature Purple-to-Magenta Gradient from MyPlayer
private val MiniPurpleStart = Color(0xFF5D218E)
private val MiniPurpleMid = Color(0xFF831886)
private val MiniMagentaEnd = Color(0xFFA70F7B)
private val MiniThumbCore = Color(0xFF24093A)

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t
private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * MyPlayer MiniPlayer dispatcher:
 * - When `!ThemeState.isCrimsonTheme && StudioRuntimeBridge.snapshot.useStudioMiniPlayer`,
 *   renders [StudioMiniPlayer] with all 4 Studio designs, 5 background styles + independent
 *   pure-black mode, 3 customizable action slots covering all 12 actions, and smooth collapse.
 * - Otherwise renders the legacy MyPlayer protruding Purple-Magenta / Crimson MiniPlayer untouched.
 */
@Composable
fun MiniPlayer(
    song: SongEntity,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPlayerClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    collapseProgress: Float = 0f,
    modifier: Modifier = Modifier,
    mainViewModel: MainViewModel = hiltViewModel(),
    onStartRadio: () -> Unit = {},
    onDownload: () -> Unit = {},
    onSleepTimer: () -> Unit = {},
    onToggleShuffle: () -> Unit = { mainViewModel.toggleShuffle() },
    onCycleRepeat: () -> Unit = { mainViewModel.cycleRepeatMode() },
    onAddToPlaylist: () -> Unit = {},
    onSubscribeArtist: () -> Unit = {},
    onViewArtist: () -> Unit = {},
    isArtistSubscribed: Boolean = false
) {
    val studioSnap = StudioRuntimeBridge.snapshot
    val studioMiniEnabled = studioSnap.useStudioMiniPlayer

    if (!ThemeState.isCrimsonTheme && studioMiniEnabled) {
        StudioMiniPlayer(
            song = song,
            isPlaying = isPlaying,
            collapseProgress = collapseProgress,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onPlayerClick = onPlayerClick,
            onStartRadio = onStartRadio,
            onDownload = onDownload,
            onSleepTimer = onSleepTimer,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onAddToPlaylist = onAddToPlaylist,
            onSubscribeArtist = onSubscribeArtist,
            onViewArtist = onViewArtist,
            isArtistSubscribed = isArtistSubscribed,
            mainViewModel = mainViewModel,
            modifier = modifier
        )
    } else {
        LegacyMyPlayerMiniPlayer(
            song = song,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPlayerClick = onPlayerClick,
            onPreviousClick = onPreviousClick,
            collapseProgress = collapseProgress,
            modifier = modifier,
            mainViewModel = mainViewModel
        )
    }
}

@Composable
private fun StudioMiniPlayer(
    song: SongEntity,
    isPlaying: Boolean,
    collapseProgress: Float,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onPlayerClick: () -> Unit,
    onStartRadio: () -> Unit,
    onDownload: () -> Unit,
    onSleepTimer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSubscribeArtist: () -> Unit,
    onViewArtist: () -> Unit,
    isArtistSubscribed: Boolean,
    mainViewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val t = collapseProgress.coerceIn(0f, 1f)
    val isCompact = t > 0.35f
    val studioSnap = StudioRuntimeBridge.snapshot
    val design = studioSnap.miniPlayerDesign
    val bgStyle = studioSnap.miniPlayerBgStyle
    val isPureBlackMini = studioSnap.pureBlackMiniPlayer || bgStyle == StudioMiniPlayerBgStyle.PURE_BLACK
    val isDark = ThemeState.effectiveDarkMode
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val cs = MaterialTheme.colorScheme

    val isFavorite by mainViewModel.isFavorite.collectAsStateWithLifecycle()
    val repeatMode by mainViewModel.repeatMode.collectAsStateWithLifecycle()
    val isShuffleOn by mainViewModel.isShuffleOn.collectAsStateWithLifecycle()
    val isDownloaded by mainViewModel.isCurrentSongDownloaded.collectAsStateWithLifecycle()
    val isDownloading by mainViewModel.isCurrentSongDownloading.collectAsStateWithLifecycle()
    val sleepTimerRemaining by mainViewModel.sleepTimerRemainingSeconds.collectAsStateWithLifecycle()
    val sleepTimerPauseEnd by mainViewModel.sleepTimerPauseWhenSongEnd.collectAsStateWithLifecycle()
    val isSleepTimerActive = sleepTimerRemaining > 0 || sleepTimerPauseEnd

    // Swipe-to-skip respecting Studio swipe settings without interfering with vertical gestures.
    val swipeEnabled = studioSnap.swipeToSong
    val sensitivity = studioSnap.swipeSensitivity.coerceIn(0.1f, 1.0f)
    val swipeThresholdPx = with(LocalDensity.current) {
        (110f - sensitivity * 65f).dp.toPx()
    }
    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = swipeOffsetX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "studioMiniSwipe"
    )

    // Design-specific geometry smoothly morphed as collapseProgress goes 0f -> 1f
    val isFlat = design == StudioMiniPlayerDesign.FLAT
    val isModern = design == StudioMiniPlayerDesign.MODERN
    val isRounded = design == StudioMiniPlayerDesign.ROUNDED
    val isFloating = design == StudioMiniPlayerDesign.FLOATING
    val usesCircularArtRing = isModern || isFloating

    val outerHorizontalPad = if (isFloating) lerpDp(8.dp, 0.dp, t) else 0.dp
    val outerVerticalPad = if (isFloating) lerpDp(2.dp, 0.dp, t) else 0.dp
    val cornerRadius = when (design) {
        StudioMiniPlayerDesign.FLAT -> lerpDp(8.dp, 29.dp, t)
        StudioMiniPlayerDesign.MODERN -> lerpDp(32.dp, 29.dp, t)
        StudioMiniPlayerDesign.ROUNDED -> lerpDp(34.dp, 29.dp, t)
        StudioMiniPlayerDesign.FLOATING -> lerpDp(18.dp, 29.dp, t)
    }
    val containerShape = RoundedCornerShape(cornerRadius)
    val cardElevation = when (design) {
        StudioMiniPlayerDesign.FLOATING -> lerpDp(12.dp, 6.dp, t)
        StudioMiniPlayerDesign.FLAT -> lerpDp(2.dp, 4.dp, t)
        StudioMiniPlayerDesign.MODERN, StudioMiniPlayerDesign.ROUNDED -> lerpDp(6.dp, 5.dp, t)
    }

    // Colors driven by pureBlackMiniPlayer (independent of global pureBlack) and miniPlayerBgStyle
    val onMini = when {
        isPureBlackMini -> Color.White
        bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> cs.onPrimary
        else -> cs.onSurface
    }
    val onMiniMuted = when {
        isPureBlackMini -> Color.White.copy(alpha = 0.68f)
        bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> cs.onPrimary.copy(alpha = 0.80f)
        else -> cs.onSurfaceVariant
    }
    val accentColor = when {
        isPureBlackMini -> cs.primary
        bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> cs.onPrimary
        else -> cs.primary
    }
    val playBtnBg = when {
        isPureBlackMini -> Color.White
        bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> cs.onPrimary
        else -> cs.primary
    }
    val playBtnTint = when {
        isPureBlackMini -> Color.Black
        bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> cs.primary
        else -> cs.onPrimary
    }
    val borderColor = when {
        isPureBlackMini -> Color.White.copy(alpha = 0.16f)
        bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> Color.White.copy(alpha = 0.22f)
        bgStyle == StudioMiniPlayerBgStyle.TRANSPARENT ->
            if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.12f)
        bgStyle == StudioMiniPlayerBgStyle.BLUR ->
            if (isDark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.65f)
        isDark -> Color.White.copy(alpha = 0.14f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    val defaultSurface = remember(isRounded, isDark, cs.surfaceContainerHighest, cs.primary) {
        val base = if (isDark) {
            lerpColor(Color(0xFF16191F), cs.surfaceContainerHighest.copy(alpha = 1f), 0.5f)
        } else {
            lerpColor(Color(0xFFF3F4F8), cs.surfaceContainerHighest.copy(alpha = 1f), 0.5f)
        }
        val tinted = if (isRounded) lerpColor(base, cs.primary, 0.10f) else base
        tinted.copy(alpha = 0.97f)
    }
    val gradientBrush = remember(cs.primary, cs.tertiary, cs.surfaceContainerHighest, isDark) {
        Brush.horizontalGradient(
            listOf(
                cs.primary,
                cs.primary.copy(alpha = 0.82f),
                cs.tertiary.copy(alpha = 0.88f)
            )
        )
    }
    val blurTintBrush = remember(cs.primary, cs.tertiary, cs.surfaceContainerHighest, isDark) {
        Brush.verticalGradient(
            if (isDark) {
                listOf(
                    cs.surfaceContainerHighest.copy(alpha = 0.72f),
                    cs.primary.copy(alpha = 0.22f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.76f),
                    cs.primary.copy(alpha = 0.14f)
                )
            }
        )
    }

    // Configured 3 customizable action slots for this design
    val configuredActions = remember(design, studioSnap.miniPlayerButtons) {
        studioSnap.getMiniPlayerButtons(design).take(3)
    }
    val compactActions = remember(configuredActions) {
        // Keep Play/Pause + secondary quick control when docked between the two nav orbs
        if (StudioMiniPlayerAction.PLAY_PAUSE in configuredActions) {
            val secondary = configuredActions.firstOrNull { it == StudioMiniPlayerAction.NEXT }
                ?: configuredActions.firstOrNull { it != StudioMiniPlayerAction.PLAY_PAUSE }
            listOfNotNull(StudioMiniPlayerAction.PLAY_PAUSE, secondary)
        } else {
            listOf(StudioMiniPlayerAction.PLAY_PAUSE, StudioMiniPlayerAction.NEXT)
        }
    }

    val handleAction: (StudioMiniPlayerAction) -> Unit = { action ->
        when (action) {
            StudioMiniPlayerAction.PLAY_PAUSE -> onPlayPauseClick()
            StudioMiniPlayerAction.PREVIOUS -> onPreviousClick()
            StudioMiniPlayerAction.NEXT -> onNextClick()
            StudioMiniPlayerAction.LIKE -> mainViewModel.toggleFavorite()
            StudioMiniPlayerAction.ADD_TO_PLAYLIST -> onAddToPlaylist()
            StudioMiniPlayerAction.SUBSCRIBE_ARTIST -> onSubscribeArtist()
            StudioMiniPlayerAction.VIEW_ARTIST -> onViewArtist()
            StudioMiniPlayerAction.START_RADIO -> onStartRadio()
            StudioMiniPlayerAction.DOWNLOAD -> onDownload()
            StudioMiniPlayerAction.SLEEP_TIMER -> onSleepTimer()
            StudioMiniPlayerAction.SHUFFLE -> onToggleShuffle()
            StudioMiniPlayerAction.REPEAT -> onCycleRepeat()
        }
    }

    val swipeModifier = if (swipeEnabled) {
        Modifier.pointerInput(swipeThresholdPx, onNextClick, onPreviousClick) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { _, dragAmount ->
                    swipeOffsetX = (swipeOffsetX + dragAmount).coerceIn(-220f, 220f)
                },
                onDragEnd = {
                    when {
                        swipeOffsetX < -swipeThresholdPx -> onNextClick()
                        swipeOffsetX > swipeThresholdPx -> onPreviousClick()
                    }
                    swipeOffsetX = 0f
                },
                onDragCancel = { swipeOffsetX = 0f }
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = outerHorizontalPad, vertical = outerVerticalPad)
            .graphicsLayer {
                translationX = animatedOffsetX * 0.35f
                rotationZ = (animatedOffsetX / 80f).coerceIn(-1.8f, 1.8f)
            }
            .shadow(
                elevation = cardElevation,
                shape = containerShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.22f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.6f else 0.28f)
            )
            .then(
                if (isLiquidGlass && bgStyle == StudioMiniPlayerBgStyle.BLUR && !isPureBlackMini) {
                    Modifier.liquidGlassSurface(
                        borderRadius = cornerRadius,
                        shape = containerShape,
                        tintColor = Color(0x520C1610),
                        refractionStrength = 1.1f,
                        dispersionStrength = 1.15f,
                        elevation = cardElevation
                    )
                } else {
                    Modifier
                        .clip(containerShape)
                        .then(
                            when {
                                isPureBlackMini -> Modifier.background(Color.Black)
                                bgStyle == StudioMiniPlayerBgStyle.GRADIENT -> Modifier.background(gradientBrush)
                                bgStyle == StudioMiniPlayerBgStyle.TRANSPARENT -> Modifier.background(
                                    if (isDark) Color(0xFF14141F).copy(alpha = 0.44f)
                                    else Color.White.copy(alpha = 0.50f)
                                )
                                bgStyle == StudioMiniPlayerBgStyle.BLUR -> Modifier.background(Color.Transparent)
                                else -> Modifier.background(defaultSurface)
                            }
                        )
                        .border(width = if (isFlat && !isCompact) 0.75.dp else 1.dp, color = borderColor, shape = containerShape)
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onPlayerClick
            )
    ) {
        // Frosted background-only blur layer so text and icons stay razor sharp.
        if (bgStyle == StudioMiniPlayerBgStyle.BLUR && !isPureBlackMini && !isLiquidGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .blur(18.dp)
                    .background(blurTintBrush)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        if (isDark) Color.White.copy(alpha = 0.06f)
                        else Color.White.copy(alpha = 0.24f)
                    )
            )
        }

        // Crisp 2dp top linear progress bar for FLAT design (isolated scope for 500ms ticks)
        if (isFlat) {
            StudioFlatProgressBar(
                songDurationMs = song.duration,
                mainViewModel = mainViewModel,
                trackColor = onMini.copy(alpha = 0.14f),
                accentColor = accentColor,
                modifier = Modifier.align(Alignment.TopStart)
            )
        }

        // Main horizontal content row
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = lerpDp(if (isFlat) 10.dp else 8.dp, 7.dp, t),
                    end = lerpDp(if (isFlat) 8.dp else 10.dp, 6.dp, t),
                    top = if (isFlat) 2.dp else 0.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Album Artwork (with 3dp circular progress ring for MODERN & FLOATING)
            val artContainerSize = if (usesCircularArtRing) lerpDp(48.dp, 42.dp, t) else lerpDp(46.dp, 40.dp, t)
            val innerArtSize = if (usesCircularArtRing) lerpDp(39.dp, 34.dp, t) else artContainerSize
            val artShape = if (usesCircularArtRing) CircleShape else RoundedCornerShape(lerpDp(if (isFlat) 6.dp else 12.dp, 14.dp, t))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(artContainerSize)
            ) {
                AlbumArtImage(
                    uri = song.albumArt,
                    title = song.title,
                    artist = song.artist,
                    size = innerArtSize,
                    shape = artShape,
                    iconSize = lerpDp(20.dp, 16.dp, t)
                )
                if (usesCircularArtRing) {
                    StudioCircularArtProgressRing(
                        songDurationMs = song.duration,
                        mainViewModel = mainViewModel,
                        trackColor = onMini.copy(alpha = 0.20f),
                        accentColor = accentColor,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }

            // Track Info (horizontal swipe-to-skip attached here so it stays effortless and isolated)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(swipeModifier)
                    .padding(start = lerpDp(12.dp, 9.dp, t), end = lerpDp(8.dp, 4.dp, t)),
                contentAlignment = Alignment.CenterStart
            ) {
                AnimatedContent(
                    targetState = song.title to song.artist,
                    transitionSpec = {
                        (slideInHorizontally { it / 2 } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally { -it / 2 } + fadeOut(tween(140)))
                    },
                    label = "studioMiniTitleArtist"
                ) { (title, artist) ->
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = title.ifBlank { "Unknown Track" },
                            fontSize = lerpFloat(14.5f, 13f, t).sp,
                            fontWeight = FontWeight.Bold,
                            color = onMini,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = artist.ifBlank { "Unknown Artist" },
                            fontSize = lerpFloat(12f, 10.5f, t).sp,
                            fontWeight = FontWeight.Normal,
                            color = onMiniMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Action Buttons: 3 customizable slots when expanded, smooth compact 2-slot mode when collapsed
            val displayedActions = if (isCompact) compactActions else configuredActions
            val btnSize = if (isCompact) 34.dp else 36.dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 2.dp else 4.dp)
            ) {
                displayedActions.forEach { action ->
                    val isPlayPause = action == StudioMiniPlayerAction.PLAY_PAUSE
                    val showCircularPlayPill = isPlayPause && (!isFlat || isCompact)
                    val isActionActive = when (action) {
                        StudioMiniPlayerAction.LIKE -> isFavorite
                        StudioMiniPlayerAction.SHUFFLE -> isShuffleOn
                        StudioMiniPlayerAction.REPEAT -> repeatMode != Player.REPEAT_MODE_OFF
                        StudioMiniPlayerAction.DOWNLOAD -> isDownloaded
                        StudioMiniPlayerAction.SLEEP_TIMER -> isSleepTimerActive
                        StudioMiniPlayerAction.SUBSCRIBE_ARTIST -> isArtistSubscribed
                        else -> false
                    }
                    val activeTint = when {
                        action == StudioMiniPlayerAction.LIKE && isFavorite ->
                            if (bgStyle == StudioMiniPlayerBgStyle.GRADIENT) onMini else Color(0xFFFF4D6D)
                        isActionActive -> accentColor
                        else -> onMini.copy(alpha = if (isPlayPause) 0.96f else 0.86f)
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(btnSize)
                            .clip(CircleShape)
                            .then(
                                if (showCircularPlayPill) Modifier.background(playBtnBg) else Modifier
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { handleAction(action) }
                            )
                    ) {
                        if (action == StudioMiniPlayerAction.DOWNLOAD && isDownloading) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = when (action) {
                                    StudioMiniPlayerAction.PLAY_PAUSE ->
                                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                                    StudioMiniPlayerAction.PREVIOUS -> Icons.Rounded.SkipPrevious
                                    StudioMiniPlayerAction.NEXT -> Icons.Rounded.SkipNext
                                    StudioMiniPlayerAction.LIKE ->
                                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
                                    StudioMiniPlayerAction.ADD_TO_PLAYLIST -> Icons.AutoMirrored.Rounded.PlaylistAdd
                                    StudioMiniPlayerAction.SUBSCRIBE_ARTIST ->
                                        if (isArtistSubscribed) Icons.Rounded.Check else Icons.Rounded.PersonAdd
                                    StudioMiniPlayerAction.VIEW_ARTIST -> Icons.Rounded.Person
                                    StudioMiniPlayerAction.START_RADIO -> Icons.Rounded.Radio
                                    StudioMiniPlayerAction.DOWNLOAD ->
                                        if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download
                                    StudioMiniPlayerAction.SLEEP_TIMER -> Icons.Rounded.Bedtime
                                    StudioMiniPlayerAction.SHUFFLE -> Icons.Rounded.Shuffle
                                    StudioMiniPlayerAction.REPEAT ->
                                        if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                                },
                                contentDescription = action.label,
                                tint = if (showCircularPlayPill) playBtnTint else activeTint,
                                modifier = Modifier.size(if (isPlayPause) 21.dp else 20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Crisp 2dp bottom linear progress indicator for ROUNDED capsule design (isolated scope for 500ms ticks)
        if (isRounded) {
            StudioRoundedProgressBar(
                songDurationMs = song.duration,
                mainViewModel = mainViewModel,
                trackColor = onMini.copy(alpha = 0.14f),
                accentColor = accentColor,
                horizontalPadding = lerpDp(24.dp, 20.dp, t),
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

/**
 * Legacy MyPlayer Signature MiniPlayer with Open/Close Navbar Morphing Support (`collapseProgress` 0f -> 1f):
 * - Kept untouched for `CRIMSON_POSTER` theme and when `useStudioMiniPlayer == false`.
 */
@Composable
private fun LegacyMyPlayerMiniPlayer(
    song: SongEntity,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPlayerClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    collapseProgress: Float = 0f,
    modifier: Modifier = Modifier,
    mainViewModel: MainViewModel = hiltViewModel()
) {
    val t = collapseProgress.coerceIn(0f, 1f)
    val isFavorite by mainViewModel.isFavorite.collectAsStateWithLifecycle()
    val repeatMode by mainViewModel.repeatMode.collectAsStateWithLifecycle()

    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    var showMultiOutputDialog by remember { mutableStateOf(false) }
    if (showMultiOutputDialog && com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
        com.myplayer.app.ui.opentune.OpenTuneMultiOutputStudioDialog(
            onDismiss = { showMultiOutputDialog = false }
        )
    }
    val animatedOffsetX by animateFloatAsState(
        targetValue = swipeOffsetX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "miniSwipe"
    )

    // Smoothly interpolate geometry from Open (t=0f) to Docked-Between-Orbs (t=1f)
    val topOverhangPadding = lerpDp(16.dp, 0.dp, t)
    val horizontalOuterPad = lerpDp(2.dp, 0.dp, t)
    val cornerRadius = lerpDp(24.dp, 29.dp, t)
    val artWidth = lerpDp(102.dp, 44.dp, t)
    val artHeight = lerpDp(70.dp, 44.dp, t)
    val artStartPad = lerpDp(14.dp, 7.dp, t)
    val artTopPad = lerpDp(0.dp, 7.dp, t)
    val artCorner = lerpDp(18.dp, 14.dp, t)
    val textStartPad = lerpDp(114.dp, 48.dp, t)
    val expandedContentAlpha = (1f - t * 2.2f).coerceIn(0f, 1f)
    val compactControlsAlpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalOuterPad)
            .graphicsLayer {
                translationX = animatedOffsetX * 0.35f
                rotationZ = (animatedOffsetX / 60f).coerceIn(-2.5f, 2.5f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        swipeOffsetX = (swipeOffsetX + dragAmount).coerceIn(-220f, 220f)
                    },
                    onDragEnd = {
                        if (swipeOffsetX < -100f) {
                            onNextClick()
                        } else if (swipeOffsetX > 100f) {
                            onPreviousClick()
                        }
                        swipeOffsetX = 0f
                    },
                    onDragCancel = { swipeOffsetX = 0f }
                )
            }
    ) {
        val isCrimson = ThemeState.isCrimsonTheme
        val isLiquidGlass = ThemeState.isLiquidGlassTheme
        val cardShape = if (isCrimson) RectangleShape else RoundedCornerShape(cornerRadius)
        val playBtnShape = if (isCrimson) RectangleShape else CircleShape
        val artShape = if (isCrimson) RectangleShape else RoundedCornerShape(artCorner)
        val cardGradient = if (isCrimson) {
            listOf(CrimsonMiniPlayerBg, CrimsonMiniPlayerBg)
        } else {
            listOf(MiniPurpleStart, MiniPurpleMid, MiniMagentaEnd)
        }
        val miniInk = if (isCrimson) contrastInkFor(CrimsonMiniPlayerBg) else Color.White
        val cardBorderWidth = if (isCrimson) 2.5.dp else 1.dp
        val cardBorderColor = if (isCrimson) {
            CrimsonDayInk
        } else {
            Color.White.copy(alpha = lerpFloat(0.12f, 0.22f, t))
        }
        val playBtnBg = Color.White
        val playBtnTint = when {
            isCrimson -> CrimsonDayInk
            isLiquidGlass -> ThemeState.liquidGlassBackdrop.primaryAccent
            else -> MiniPurpleMid
        }
        val seekActiveColor = if (isCrimson) {
            if (miniInk == CrimsonDayInk) CrimsonDayInk else CrimsonGold
        } else Color.White
        val thumbCoreColor = if (isCrimson) CrimsonDayInk else MiniThumbCore

        // 1. Main Signature MiniPlayer Card (Original Purple-Magenta OR Neo-Brutalist Crimson Square)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topOverhangPadding)
                .then(
                    if (isCrimson) {
                        Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, shadowColor = CrimsonDayInk, enabled = true)
                    } else {
                        Modifier.shadow(elevation = 14.dp, shape = cardShape, spotColor = Color.Black)
                    }
                )
                .then(
                    if (isLiquidGlass) {
                        Modifier.liquidGlassSurface(
                            borderRadius = cornerRadius,
                            shape = cardShape,
                            tintColor = Color(0xC40C1610),
                            refractionStrength = 1.1f,
                            dispersionStrength = 1.15f,
                            elevation = 16.dp
                        )
                    } else {
                        Modifier
                            .clip(cardShape)
                            .background(Brush.horizontalGradient(colors = cardGradient))
                            .border(
                                width = cardBorderWidth,
                                color = cardBorderColor,
                                shape = cardShape
                            )
                    }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onPlayerClick
                )
                .padding(
                    top = lerpDp(8.dp, 6.dp, t),
                    bottom = lerpDp(8.dp, 6.dp, t),
                    start = lerpDp(14.dp, 8.dp, t),
                    end = lerpDp(14.dp, 10.dp, t)
                )
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = if (t > 0.6f) Arrangement.Center else Arrangement.SpaceBetween
            ) {
                // Top Row: Title & "by Artist" + (When Docked t > 0.35f: inline Play/Pause & Next on the right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = textStartPad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AnimatedContent(
                        targetState = song.title to song.artist,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                        transitionSpec = {
                            (slideInHorizontally { it / 2 } + fadeIn(tween(200)))
                                .togetherWith(slideOutHorizontally { -it / 2 } + fadeOut(tween(150)))
                        },
                        label = "miniTitleArtistAnim"
                    ) { (title, artist) ->
                        Column(
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.heightIn(min = lerpDp(44.dp, 38.dp, t))
                        ) {
                            Text(
                                text = title.ifBlank { "Unknown Track" },
                                fontSize = lerpFloat(16f, 14f, t).sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = miniInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = buildAnnotatedString {
                                    if (t < 0.5f) {
                                        withStyle(
                                            SpanStyle(
                                                color = miniInk.copy(alpha = 0.80f),
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append("by  ")
                                        }
                                    }
                                    withStyle(
                                        SpanStyle(
                                            color = miniInk.copy(alpha = if (t < 0.5f) 1f else 0.85f),
                                            fontWeight = if (t < 0.5f) FontWeight.Bold else FontWeight.Medium
                                        )
                                    ) {
                                        append(artist.ifBlank { "Unknown Artist" })
                                    }
                                },
                                fontSize = lerpFloat(12f, 11.5f, t).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Quick Audio Output Router / Separate Sound button when MiniPlayer is expanded (debug only)
                    if (com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED &&
                        expandedContentAlpha > 0.01f && compactControlsAlpha <= 0.01f
                    ) {
                        Box(
                            modifier = Modifier
                                .alpha(expandedContentAlpha)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable { showMultiOutputDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Speaker,
                                contentDescription = "Audio Output & Separate Sound",
                                tint = miniInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Compact inline Play/Pause + Next controls that smoothly appear when docked between the two circles
                    if (compactControlsAlpha > 0.01f) {
                        Row(
                            modifier = Modifier.alpha(compactControlsAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .then(
                                        if (isCrimson) {
                                            Modifier.brutalistShadow(2.5.dp, 2.5.dp, CrimsonDayInk, enabled = true)
                                        } else {
                                            Modifier.shadow(4.dp, playBtnShape)
                                        }
                                    )
                                    .clip(playBtnShape)
                                    .background(playBtnBg)
                                    .then(if (isCrimson) Modifier.border(2.dp, CrimsonDayInk, playBtnShape) else Modifier)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onPlayPauseClick
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = playBtnTint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onNextClick
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = "Next",
                                    tint = miniInk,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Section (Expanded State): Left Interactive Ring-Thumb Seekbar + Right 5 Action Buttons
                if (expandedContentAlpha > 0.01f) {
                    Spacer(Modifier.height(lerpDp(6.dp, 0.dp, t)))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(expandedContentAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left Half: Custom Ring-Thumb Seekbar + Time Labels (isolated scope for 500ms ticks)
                        LegacyMiniPlayerSeekSection(
                            songDurationMs = song.duration,
                            mainViewModel = mainViewModel,
                            miniInk = miniInk,
                            isCrimson = isCrimson,
                            seekActiveColor = seekActiveColor,
                            thumbCoreColor = thumbCoreColor,
                            modifier = Modifier
                                .weight(0.46f)
                                .padding(end = 12.dp)
                        )

                        // Right Half: Heart | Previous | Solid White Circle Play/Pause | Next | Repeat
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = miniInk,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { mainViewModel.toggleFavorite() }
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onPreviousClick
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = miniInk,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .then(
                                        if (isCrimson) {
                                            Modifier.brutalistShadow(3.dp, 3.dp, CrimsonDayInk, enabled = true)
                                        } else {
                                            Modifier.shadow(4.dp, playBtnShape)
                                        }
                                    )
                                    .clip(playBtnShape)
                                    .background(playBtnBg)
                                    .then(if (isCrimson) Modifier.border(2.dp, CrimsonDayInk, playBtnShape) else Modifier)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onPlayPauseClick
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = playBtnTint,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onNextClick
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = "Next",
                                    tint = miniInk,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Filled.RepeatOne
                            } else {
                                Icons.Filled.Repeat
                            }
                            Icon(
                                imageVector = repeatIcon,
                                contentDescription = "Repeat",
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF) miniInk else miniInk.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { mainViewModel.cycleRepeatMode() }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // 2. Protruding Top-Left Rounded Rectangular Album Art (Smoothly scales from 102x70dp overhang -> 44x44dp inset)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = artStartPad, top = artTopPad)
                .size(width = artWidth, height = artHeight)
                .then(
                    if (isCrimson) {
                        Modifier.brutalistShadow(3.dp, 3.dp, CrimsonDayInk, enabled = true)
                    } else {
                        Modifier.shadow(elevation = lerpDp(10.dp, 4.dp, t), shape = artShape)
                    }
                )
                .clip(artShape)
                .background(if (isCrimson) CrimsonGold else Color(0xFF28123D))
                .border(
                    if (isCrimson) 2.dp else 1.dp,
                    if (isCrimson) CrimsonDayInk else Color.White.copy(alpha = 0.22f),
                    artShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onPlayerClick
                ),
            contentAlignment = Alignment.Center
        ) {
            AlbumArtImage(
                uri = song.albumArt,
                title = song.title,
                artist = song.artist,
                size = artWidth,
                shape = RoundedCornerShape(artCorner),
                iconSize = lerpDp(28.dp, 20.dp, t)
            )
        }
    }
}

@Composable
private fun StudioFlatProgressBar(
    songDurationMs: Long,
    mainViewModel: MainViewModel,
    trackColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val livePositionMs by mainViewModel.currentPosition.collectAsStateWithLifecycle()
    val liveDurationMs by mainViewModel.currentDuration.collectAsStateWithLifecycle()
    val effectiveDurationMs = when {
        liveDurationMs > 0L -> liveDurationMs
        songDurationMs > 0L -> songDurationMs
        else -> 1L
    }
    val progress = (livePositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress)
                .background(accentColor)
        )
    }
}

@Composable
private fun StudioRoundedProgressBar(
    songDurationMs: Long,
    mainViewModel: MainViewModel,
    trackColor: Color,
    accentColor: Color,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier
) {
    val livePositionMs by mainViewModel.currentPosition.collectAsStateWithLifecycle()
    val liveDurationMs by mainViewModel.currentDuration.collectAsStateWithLifecycle()
    val effectiveDurationMs = when {
        liveDurationMs > 0L -> liveDurationMs
        songDurationMs > 0L -> songDurationMs
        else -> 1L
    }
    val progress = (livePositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(bottom = 2.dp)
            .height(2.dp)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress)
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}

@Composable
private fun StudioCircularArtProgressRing(
    songDurationMs: Long,
    mainViewModel: MainViewModel,
    trackColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val livePositionMs by mainViewModel.currentPosition.collectAsStateWithLifecycle()
    val liveDurationMs by mainViewModel.currentDuration.collectAsStateWithLifecycle()
    val effectiveDurationMs = when {
        liveDurationMs > 0L -> liveDurationMs
        songDurationMs > 0L -> songDurationMs
        else -> 1L
    }
    val progress = (livePositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

    Canvas(modifier = modifier) {
        val strokeWidth = 3.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = accentColor,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = stroke
        )
    }
}

@Composable
private fun LegacyMiniPlayerSeekSection(
    songDurationMs: Long,
    mainViewModel: MainViewModel,
    miniInk: Color,
    isCrimson: Boolean,
    seekActiveColor: Color,
    thumbCoreColor: Color,
    modifier: Modifier = Modifier
) {
    val livePositionMs by mainViewModel.currentPosition.collectAsStateWithLifecycle()
    val liveDurationMs by mainViewModel.currentDuration.collectAsStateWithLifecycle()
    val effectiveDurationMs = when {
        liveDurationMs > 0L -> liveDurationMs
        songDurationMs > 0L -> songDurationMs
        else -> 1L
    }
    val progress = (livePositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .pointerInput(effectiveDurationMs) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        mainViewModel.seekTo((frac * effectiveDurationMs).roundToLong())
                    }
                }
        ) {
            val w = size.width
            val cy = size.height / 2f
            val thumbX = (progress * w).coerceIn(
                7.dp.toPx(),
                (w - 7.dp.toPx()).coerceAtLeast(7.dp.toPx())
            )

            drawLine(
                color = miniInk.copy(alpha = if (isCrimson) 0.45f else 0.85f),
                start = Offset(0f, cy),
                end = Offset(w, cy),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = seekActiveColor,
                start = Offset(0f, cy),
                end = Offset(thumbX, cy),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = seekActiveColor,
                radius = 7.dp.toPx(),
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = thumbCoreColor,
                radius = 4.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatMiniPlayerTime(livePositionMs),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = miniInk.copy(alpha = 0.94f)
            )
            Text(
                text = formatMiniPlayerTime(effectiveDurationMs),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = miniInk.copy(alpha = 0.94f)
            )
        }
    }
}

private fun formatMiniPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
