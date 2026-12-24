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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.myplayer.app.ui.common.AlbumArtImage
import androidx.compose.ui.graphics.RectangleShape
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.CrimsonMiniPlayerBg
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.contrastInkFor
import com.myplayer.app.ui.theme.ThemeState
import kotlin.math.roundToLong

// Signature Purple-to-Magenta Gradient from MyPlayer
private val MiniPurpleStart = Color(0xFF5D218E)
private val MiniPurpleMid = Color(0xFF831886)
private val MiniMagentaEnd = Color(0xFFA70F7B)
private val MiniThumbCore = Color(0xFF24093A)

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t
private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * MyPlayer Signature MiniPlayer with Open/Close Navbar Morphing Support (`collapseProgress` 0f -> 1f):
 * - At `collapseProgress = 0f` (Expanded / Open):
 *   100% identical to your signature Purple-Magenta MiniPlayer:
 *   Protruding 102x70dp top-left Album Art, Title + "by Artist", Ring-Thumb Seekbar (0:59 — 3:22),
 *   and 5 buttons (Heart, Previous, Solid White Play/Pause, Next, Repeat).
 * - As `collapseProgress -> 1f` (Closed / Docked between Left Active Tab Circle & Right Search Circle):
 *   Smoothly tucks into the 58.dp center dock pill between the two circular buttons while keeping
 *   your exact Purple-Magenta gradient, rounded album art, Title/Artist, and White Circle Play/Pause + Next!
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
    mainViewModel: MainViewModel = hiltViewModel()
) {
    val t = collapseProgress.coerceIn(0f, 1f)
    val livePositionMs by mainViewModel.currentPosition.collectAsStateWithLifecycle()
    val liveDurationMs by mainViewModel.currentDuration.collectAsStateWithLifecycle()
    val isFavorite by mainViewModel.isFavorite.collectAsStateWithLifecycle()
    val repeatMode by mainViewModel.repeatMode.collectAsStateWithLifecycle()

    val effectiveDurationMs = remember(song.duration, liveDurationMs) {
        when {
            liveDurationMs > 0L -> liveDurationMs
            song.duration > 0L -> song.duration
            else -> 1L
        }
    }
    val progress = (livePositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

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
                            tintColor = Color(0x520C1610),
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
                        // Left Half: Custom Ring-Thumb Seekbar + Time Labels (0:59 ... 3:22)
                        Column(
                            modifier = Modifier
                                .weight(0.46f)
                                .padding(end = 12.dp)
                        ) {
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

private fun formatMiniPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}