package com.myplayer.app.ui.screens.settings.studio

import android.content.res.Configuration
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.myplayer.app.data.preferences.StudioSliderStyle
import com.myplayer.app.ui.theme.ThemeState
import kotlin.math.PI
import kotlin.math.sin

/**
 * Centered 2x2 visual picker for player slider styles: Capsule, Wavy, Slim, Squiggly.
 * Renders each style live with Compose/Canvas using MyPlayer MaterialTheme colors only.
 */
@Composable
fun SliderStylePickerDialog(
    current: StudioSliderStyle,
    onSelect: (StudioSliderStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val dialogShape = if (isCrimson) RectangleShape else RoundedCornerShape(28.dp)
    val tileHeight = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        92.dp
    } else {
        null
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = if (isCrimson) BorderStroke(2.dp, cs.outline) else null,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "Player slider style",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SliderStyleTile(
                            label = StudioSliderStyle.CAPSULE.label,
                            selected = current == StudioSliderStyle.CAPSULE,
                            onClick = { onSelect(StudioSliderStyle.CAPSULE) },
                            height = tileHeight
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                StudioSliderPreviewCanvas(
                                    style = StudioSliderStyle.CAPSULE,
                                    progress = 0.42f,
                                    activeColor = cs.primary,
                                    inactiveColor = cs.onSurface.copy(alpha = 0.16f),
                                    thumbColor = cs.onPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp),
                                    compact = true
                                )
                            }
                        }

                        SliderStyleTile(
                            label = StudioSliderStyle.WAVY.label,
                            selected = current == StudioSliderStyle.WAVY,
                            onClick = { onSelect(StudioSliderStyle.WAVY) },
                            height = tileHeight
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                StudioSliderPreviewCanvas(
                                    style = StudioSliderStyle.WAVY,
                                    progress = 0.52f,
                                    activeColor = cs.primary,
                                    inactiveColor = cs.onSurface.copy(alpha = 0.16f),
                                    thumbColor = cs.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp),
                                    compact = true
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SliderStyleTile(
                            label = StudioSliderStyle.SLIM.label,
                            selected = current == StudioSliderStyle.SLIM,
                            onClick = { onSelect(StudioSliderStyle.SLIM) },
                            height = tileHeight
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                StudioSliderPreviewCanvas(
                                    style = StudioSliderStyle.SLIM,
                                    progress = 0.62f,
                                    activeColor = cs.primary,
                                    inactiveColor = cs.onSurface.copy(alpha = 0.16f),
                                    thumbColor = cs.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp),
                                    compact = true
                                )
                            }
                        }

                        SliderStyleTile(
                            label = StudioSliderStyle.SQUIGGLY.label,
                            selected = current == StudioSliderStyle.SQUIGGLY,
                            onClick = { onSelect(StudioSliderStyle.SQUIGGLY) },
                            height = tileHeight
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                StudioSliderPreviewCanvas(
                                    style = StudioSliderStyle.SQUIGGLY,
                                    progress = 0.52f,
                                    activeColor = cs.primary,
                                    inactiveColor = cs.onSurface.copy(alpha = 0.16f),
                                    thumbColor = cs.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp),
                                    compact = true
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Cancel",
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.SliderStyleTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    height: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val shape = if (isCrimson) RectangleShape else RoundedCornerShape(18.dp)
    val bgColor = if (selected) cs.primary.copy(alpha = 0.08f) else cs.surfaceContainer
    val borderColor = if (selected) cs.primary else cs.outlineVariant.copy(alpha = if (isCrimson) 1f else 0.7f)

    Box(
        modifier = Modifier
            .then(if (height != null) Modifier.height(height) else Modifier.aspectRatio(1f))
            .weight(1f)
            .clip(shape)
            .background(bgColor, shape)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
    ) {
        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(20.dp)
                    .clip(if (isCrimson) RectangleShape else CircleShape)
                    .background(cs.primary)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = cs.onPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            content()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) cs.primary else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Shared live Canvas renderer for all four Studio slider styles.
 * Reused across SliderStylePickerDialog, LookAndFeelScreen, and PlayerDesignGalleryScreen.
 */
@Composable
internal fun StudioSliderPreviewCanvas(
    style: StudioSliderStyle,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color = activeColor,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    animate: Boolean = true
) {
    val clampedProgress = progress.coerceIn(0.05f, 0.95f)
    val shouldAnimate = animate && (style == StudioSliderStyle.WAVY || style == StudioSliderStyle.SQUIGGLY)
    val phase = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "slider_wave_${style.name}")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (style == StudioSliderStyle.WAVY) 2200 else 1500,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "slider_phase"
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val endX = w * clampedProgress

        when (style) {
            StudioSliderStyle.CAPSULE -> {
                val trackH = if (compact) (h * 0.56f).coerceIn(8.dp.toPx(), 16.dp.toPx()) else (h * 0.62f).coerceIn(6.dp.toPx(), 12.dp.toPx())
                val corner = CornerRadius(trackH / 2f, trackH / 2f)
                val top = cy - trackH / 2f
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, top),
                    size = Size(w, trackH),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, top),
                    size = Size(endX.coerceAtLeast(trackH), trackH),
                    cornerRadius = corner
                )
                val handleW = (if (compact) 2.5.dp else 2.dp).toPx()
                val handleH = trackH * 0.52f
                val handleX = (endX - handleW * 2.1f).coerceAtLeast(trackH * 0.35f)
                drawRoundRect(
                    color = thumbColor.copy(alpha = 0.9f),
                    topLeft = Offset(handleX, cy - handleH / 2f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(handleW / 2f, handleW / 2f)
                )
            }

            StudioSliderStyle.SLIM -> {
                val trackH = (if (compact) 3.5.dp else 3.dp).toPx()
                val corner = CornerRadius(trackH / 2f, trackH / 2f)
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(w, trackH),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(endX, trackH),
                    cornerRadius = corner
                )
                val barW = (if (compact) 3.dp else 2.5.dp).toPx()
                val barH = (if (compact) 14.dp else 10.dp).toPx()
                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(endX - barW / 2f, cy - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }

            StudioSliderStyle.WAVY -> {
                val strokePx = (if (compact) 3.2.dp else 2.4.dp).toPx()
                val thumbR = (if (compact) 5.5.dp else 4.dp).toPx()
                val gapPx = thumbR + 3.dp.toPx()
                val amp = (if (compact) 3.4.dp else 2.4.dp).toPx()
                val wavelength = (if (compact) 22.dp else 16.dp).toPx()
                val waveEnd = (endX - gapPx).coerceAtLeast(0f)

                if (waveEnd > 0f) {
                    val path = Path()
                    val step = 2f
                    var x = 0f
                    while (x <= waveEnd) {
                        val y = cy + amp * sin((x / wavelength) * (2f * PI.toFloat()) - phase)
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += step
                    }
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                val trackStart = (endX + gapPx).coerceAtMost(w)
                if (trackStart < w) {
                    drawLine(
                        color = inactiveColor,
                        start = Offset(trackStart, cy),
                        end = Offset(w, cy),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                // End stop dot on inactive track
                drawCircle(
                    color = activeColor.copy(alpha = 0.7f),
                    radius = strokePx * 0.55f,
                    center = Offset(w - strokePx, cy)
                )

                drawCircle(
                    color = thumbColor,
                    radius = thumbR,
                    center = Offset(endX, cy)
                )
            }

            StudioSliderStyle.SQUIGGLY -> {
                val strokePx = (if (compact) 2.8.dp else 2.2.dp).toPx()
                val thumbW = (if (compact) 4.dp else 3.dp).toPx()
                val thumbH = (if (compact) 15.dp else 11.dp).toPx()
                val amp = (if (compact) 4.4.dp else 3.dp).toPx()
                val wavelength = (if (compact) 14.dp else 10.dp).toPx()
                val waveEnd = (endX - thumbW * 0.8f).coerceAtLeast(0f)

                if (waveEnd > 0f) {
                    val path = Path()
                    val step = 1.5f
                    var x = 0f
                    while (x <= waveEnd) {
                        val envelope = ((waveEnd - x) / (wavelength * 0.5f)).coerceIn(0f, 1f)
                        val y = cy + amp * envelope * sin((x / wavelength) * (2f * PI.toFloat()) - phase)
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += step
                    }
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                drawLine(
                    color = inactiveColor,
                    start = Offset(endX, cy),
                    end = Offset(w, cy),
                    strokeWidth = strokePx * 0.9f,
                    cap = StrokeCap.Round
                )

                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(endX - thumbW / 2f, cy - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
                )
            }
        }
    }
}
