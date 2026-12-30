package com.myplayer.app.ui.screens.nowplaying.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.preferences.StudioSliderStyle
import kotlin.math.PI
import kotlin.math.sin

/**
 * Unified Studio seekbar supporting four distinct visual styles:
 * [StudioSliderStyle.CAPSULE], [StudioSliderStyle.WAVY],
 * [StudioSliderStyle.SLIM], and [StudioSliderStyle.SQUIGGLY].
 */
@Composable
fun StudioSliderBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    style: StudioSliderStyle = StudioRuntimeBridge.snapshot.sliderStyle,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = activeColor.copy(alpha = 0.24f),
    thumbColor: Color = activeColor,
    isPlaying: Boolean = true,
    enabled: Boolean = true
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    val displayValue = (if (isDragging) dragValue else value).coerceIn(0f, 1f)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val wavePath = remember { Path() }

    val shouldAnimateWave = isPlaying && !isDragging &&
        (style == StudioSliderStyle.WAVY || style == StudioSliderStyle.SQUIGGLY)
    val phaseState: State<Float>? = if (shouldAnimateWave) {
        val infiniteTransition = rememberInfiniteTransition(label = "studio_slider_phase")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (style == StudioSliderStyle.SQUIGGLY) 950 else 1600,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "slider_wave_phase"
        )
    } else {
        null
    }
    val phaseProvider: () -> Float = { phaseState?.value ?: 0f }

    val amplitudeFactor by animateFloatAsState(
        targetValue = if (isPlaying && !isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "slider_wave_amp"
    )

    val capsuleHeight by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 10.dp,
        animationSpec = spring(stiffness = 500f),
        label = "capsule_height"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.28f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "thumb_scale"
    )

    val gestureModifier = Modifier
        .fillMaxWidth()
        .height(34.dp)
        .then(
            if (enabled) {
                Modifier
                    .pointerInput(enabled) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            dragValue = frac
                            latestOnValueChange(frac)
                            latestOnValueChangeFinished()
                        }
                    }
                    .pointerInput(enabled) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                dragValue = frac
                                latestOnValueChange(frac)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                dragValue = frac
                                latestOnValueChange(frac)
                            },
                            onDragEnd = {
                                isDragging = false
                                latestOnValueChangeFinished()
                            },
                            onDragCancel = {
                                isDragging = false
                                latestOnValueChangeFinished()
                            }
                        )
                    }
            } else {
                Modifier
            }
        )

    Canvas(modifier = modifier.then(gestureModifier)) {
        val w = size.width
        val cy = size.height / 2f
        val horizontalPad = when (style) {
            StudioSliderStyle.CAPSULE -> 4.dp.toPx()
            StudioSliderStyle.WAVY -> 8.dp.toPx()
            StudioSliderStyle.SLIM -> 6.dp.toPx()
            StudioSliderStyle.SQUIGGLY -> 6.dp.toPx()
        }
        val trackStart = horizontalPad
        val trackEnd = (w - horizontalPad).coerceAtLeast(trackStart + 1f)
        val trackLen = trackEnd - trackStart
        val activeX = trackStart + trackLen * displayValue
        val effectivePhase = phaseProvider()

        when (style) {
            StudioSliderStyle.CAPSULE -> {
                val trackH = capsuleHeight.toPx()
                val topY = cy - trackH / 2f
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(trackStart, topY),
                    size = Size(trackLen, trackH),
                    cornerRadius = corner
                )
                val filledW = (activeX - trackStart).coerceAtLeast(0f)
                if (filledW > 0f) {
                    val drawW = filledW.coerceAtLeast(trackH).coerceAtMost(trackLen)
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(trackStart, topY),
                        size = Size(drawW, trackH),
                        cornerRadius = corner
                    )
                    // Subtle integrated inner pill thumb near the leading edge.
                    val pillH = (trackH * 0.52f).coerceAtLeast(3.dp.toPx())
                    val pillW = (3.5.dp.toPx()).coerceAtMost(drawW * 0.5f)
                    val pillX = (trackStart + drawW - pillW - trackH * 0.24f).coerceAtLeast(trackStart + 2.dp.toPx())
                    drawRoundRect(
                        color = if (thumbColor == activeColor) Color.White.copy(alpha = 0.85f) else thumbColor,
                        topLeft = Offset(pillX, cy - pillH / 2f),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
                    )
                }
            }

            StudioSliderStyle.WAVY -> {
                val strokeW = 3.5.dp.toPx()
                // Inactive straight track from thumb to end.
                if (activeX < trackEnd) {
                    drawLine(
                        color = inactiveColor,
                        start = Offset(activeX, cy),
                        end = Offset(trackEnd, cy),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
                // Active animated sine wave.
                if (activeX > trackStart + 1f) {
                    val ampPx = 4.2.dp.toPx() * amplitudeFactor
                    val wavelengthPx = 28.dp.toPx()
                    val stepPx = 2.5.dp.toPx()
                    wavePath.reset()
                    var x = trackStart
                    var first = true
                    while (x <= activeX) {
                        val rel = (x - trackStart) / wavelengthPx
                        val y = cy + sin((rel * 2.0 * PI) - effectivePhase).toFloat() * ampPx
                        if (first) {
                            wavePath.moveTo(x, y)
                            first = false
                        } else {
                            wavePath.lineTo(x, y)
                        }
                        x += stepPx
                    }
                    val endRel = (activeX - trackStart) / wavelengthPx
                    val endY = cy + sin((endRel * 2.0 * PI) - effectivePhase).toFloat() * ampPx
                    wavePath.lineTo(activeX, endY)
                    drawPath(
                        path = wavePath,
                        color = activeColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                // Circular thumb with subtle halo while dragging.
                val baseR = 6.5.dp.toPx()
                if (isDragging) {
                    drawCircle(
                        color = thumbColor.copy(alpha = 0.24f),
                        radius = baseR * 2.0f,
                        center = Offset(activeX, cy)
                    )
                }
                drawCircle(
                    color = thumbColor,
                    radius = baseR * thumbScale,
                    center = Offset(activeX, cy)
                )
            }

            StudioSliderStyle.SLIM -> {
                val strokeW = 3.dp.toPx()
                drawLine(
                    color = inactiveColor,
                    start = Offset(trackStart, cy),
                    end = Offset(trackEnd, cy),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                if (activeX > trackStart) {
                    drawLine(
                        color = activeColor,
                        start = Offset(trackStart, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
                val baseR = 5.dp.toPx()
                if (isDragging) {
                    drawCircle(
                        color = thumbColor.copy(alpha = 0.24f),
                        radius = baseR * 2.2f,
                        center = Offset(activeX, cy)
                    )
                }
                drawCircle(
                    color = thumbColor,
                    radius = baseR * thumbScale,
                    center = Offset(activeX, cy)
                )
            }

            StudioSliderStyle.SQUIGGLY -> {
                val strokeW = 3.dp.toPx()
                if (activeX < trackEnd) {
                    drawLine(
                        color = inactiveColor,
                        start = Offset(activeX, cy),
                        end = Offset(trackEnd, cy),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
                if (activeX > trackStart + 1f) {
                    val ampPx = 3.4.dp.toPx() * amplitudeFactor
                    val wavelengthPx = 18.dp.toPx()
                    val stepPx = 2.dp.toPx()
                    wavePath.reset()
                    var x = trackStart
                    var first = true
                    while (x <= activeX) {
                        val rel = (x - trackStart) / wavelengthPx
                        val edgeFade = ((activeX - x) / 10.dp.toPx()).coerceIn(0f, 1f)
                        val y = cy + sin((rel * 2.0 * PI) - effectivePhase * 2f).toFloat() * ampPx * edgeFade
                        if (first) {
                            wavePath.moveTo(x, y)
                            first = false
                        } else {
                            wavePath.lineTo(x, y)
                        }
                        x += stepPx
                    }
                    wavePath.lineTo(activeX, cy)
                    drawPath(
                        path = wavePath,
                        color = activeColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                // Compact vertical pill thumb.
                val pillW = 4.dp.toPx() * (if (isDragging) 1.25f else 1f)
                val pillH = 18.dp.toPx() * (if (isDragging) 1.2f else 1f)
                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(activeX - pillW / 2f, cy - pillH / 2f),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
                )
            }
        }
    }
}
