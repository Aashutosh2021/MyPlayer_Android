package com.myplayer.app.ui.screens.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myplayer.app.data.lyrics.LyricsScript
import com.myplayer.app.ui.myplayer.MyPlayerAccentGreen
import com.myplayer.app.ui.myplayer.MyPlayerAccentPurple
import com.myplayer.app.ui.myplayer.rememberMyPlayerUiStateHolder
import com.myplayer.app.ui.theme.*

/**
 * Lyrics tab for NowPlayingScreen.
 * Displays synced lyrics with real-time line highlighting, Lyrics Shader gradient,
 * and High Quality Bloom glow from Appearance settings.
 */
@Composable
fun LyricsTab(
    lyricsState: LyricsUiState,
    positionMs: State<Long>,
    onSeek: (Long) -> Unit = {},
    onAddCustomLyrics: () -> Unit = {},
    onRetryLyrics: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val isDark = ThemeState.effectiveDarkMode
    val textColor = when {
        isCrimson -> PureWhite
        isDark -> Color.White
        else -> CharcoalPrimary
    }
    val textMuted = when {
        isCrimson -> PureWhite.copy(alpha = 0.85f)
        isDark -> Color.White.copy(alpha = 0.7f)
        else -> SlateSecondary
    }
    val iconBg = when {
        isCrimson -> CrimsonGold
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> CharcoalPrimary.copy(alpha = 0.06f)
    }
    val iconTint = when {
        isCrimson -> CrimsonDayInk
        isDark -> Color.White.copy(alpha = 0.6f)
        else -> CharcoalPrimary.copy(alpha = 0.6f)
    }
    val btnBg = when {
        isCrimson -> CrimsonGold
        isDark -> Color.White.copy(alpha = 0.15f)
        else -> CharcoalPrimary
    }
    val btnText = when {
        isCrimson -> CrimsonDayInk
        isDark -> Color.White
        else -> PureWhite
    }
    val iconCircleShape = themeCircleOrSquare()
    val btnShape = themeShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentAlignment = Alignment.TopCenter
    ) {
        when (lyricsState) {
            is LyricsUiState.Idle,
            is LyricsUiState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (lyricsState is LyricsUiState.Loading) {
                        CircularProgressIndicator(color = textColor, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Fetching lyrics...", style = MaterialTheme.typography.bodyMedium, color = textMuted)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                                .clip(iconCircleShape)
                                .background(iconBg)
                                .then(if (isCrimson) Modifier.border(BorderStroke(2.dp, CrimsonDayInk), iconCircleShape) else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.MusicNote, null, tint = iconTint, modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("Play a song to see lyrics", style = MaterialTheme.typography.bodyMedium, color = textMuted)
                    }
                }
            }

            is LyricsUiState.NotFound -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                            .clip(iconCircleShape)
                            .background(iconBg)
                            .then(if (isCrimson) Modifier.border(BorderStroke(2.dp, CrimsonDayInk), iconCircleShape) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = iconTint, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("No lyrics found", style = MaterialTheme.typography.titleMedium, color = textColor)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Lyrics not available online for this song",
                        style = MaterialTheme.typography.bodySmall,
                        color = textMuted
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onRetryLyrics,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = btnBg,
                                contentColor = btnText
                            ),
                            border = if (isCrimson) BorderStroke(2.dp, CrimsonDayInk) else null,
                            shape = btnShape,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Retry Lyrics",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Retry",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = btnText
                            )
                        }

                        OutlinedButton(
                            onClick = onAddCustomLyrics,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isCrimson) PureWhite else Color.Transparent,
                                contentColor = if (isCrimson) CrimsonDayInk else textColor
                            ),
                            border = BorderStroke(
                                if (isCrimson) 2.dp else 1.dp,
                                if (isCrimson) CrimsonDayInk else textColor.copy(alpha = 0.3f)
                            ),
                            shape = btnShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        ) {
                            Icon(
                                Icons.Filled.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Add Custom",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isCrimson) CrimsonDayInk else textColor
                            )
                        }
                    }
                }
            }

            is LyricsUiState.Found -> {
                if (lyricsState.syncedLines.isNotEmpty()) {
                    SyncedLyricsView(
                        lines = lyricsState.syncedLines,
                        positionMs = positionMs,
                        onSeek = onSeek
                    )
                } else {
                    PlainLyricsView(text = lyricsState.result.plainLyrics ?: "")
                }

                LyricsScriptPicker(modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp, end = 48.dp))

                val shareContext = androidx.compose.ui.platform.LocalContext.current
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            val lines = if (lyricsState.syncedLines.isNotEmpty()) {
                                val idx = lyricsState.syncedLines.indexOfLast { it.first <= positionMs.value }.coerceAtLeast(0)
                                lyricsState.syncedLines.drop(idx).map { it.second }.filter { it.isNotBlank() }.take(5)
                                    .ifEmpty { lyricsState.syncedLines.map { it.second }.filter { it.isNotBlank() }.take(5) }
                            } else {
                                (lyricsState.result.plainLyrics ?: "").lines().filter { it.isNotBlank() }.take(5)
                            }
                            if (lines.isNotEmpty()) {
                                LyricCardExporter.shareLyricCardPng(
                                    context = shareContext,
                                    songTitle = lyricsState.result.trackName,
                                    artistName = lyricsState.result.artistName,
                                    selectedLines = lines
                                )
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = "Share Lyric Card",
                            tint = textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onAddCustomLyrics,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Edit Lyrics",
                            tint = textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsView(
    lines: List<Pair<Long, String>>,
    positionMs: State<Long>,
    onSeek: (Long) -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val isDark = ThemeState.effectiveDarkMode
    val baseColor = if (isCrimson || isDark) Color.White else CharcoalPrimary
    val myplayerState = rememberMyPlayerUiStateHolder()

    val infinite = rememberInfiniteTransition(label = "lyricsShaderAnim")
    val shaderShift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 520f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lyricShaderShift"
    )

    val activeIndexState = remember(lines) {
        derivedStateOf {
            val pos = positionMs.value
            var lo = 0
            var hi = lines.size - 1
            var idx = -1
            while (lo <= hi) {
                val mid = (lo + hi) / 2
                if (lines[mid].first <= pos) { idx = mid; lo = mid + 1 } else hi = mid - 1
            }
            idx
        }
    }
    val activeIndex by activeIndexState

    val listState = rememberLazyListState()

    LaunchedEffect(lines) {
        snapshotFlow { activeIndexState.value }.collect { index ->
            if (index >= 0) {
                val target = (index - 2).coerceAtLeast(0)
                if (myplayerState.smoothAnimations) {
                    listState.animateScrollToItem(index = target)
                } else {
                    listState.scrollToItem(index = target)
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(lines, key = { index, _ -> "synced_$index" }) { index, (timestampMs, lyricLine) ->
            val isActive = index == activeIndex
            val isPast = index < activeIndex

            val scale by animateFloatAsState(
                targetValue = if (isActive) 1.15f else 1f,
                animationSpec = if (myplayerState.smoothAnimations) {
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                } else {
                    snap()
                },
                label = "lyricScale"
            )
            val color by animateColorAsState(
                targetValue = when {
                    isActive -> baseColor
                    isPast -> baseColor.copy(alpha = 0.55f)
                    else -> baseColor.copy(alpha = 0.35f)
                },
                animationSpec = if (myplayerState.smoothAnimations) tween(300) else snap(),
                label = "lyricColor"
            )

            val lyricBoxShape = themeShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isCrimson && isActive) {
                            Modifier
                                .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, shadowColor = CrimsonDayInk, enabled = true)
                                .background(CrimsonGold, lyricBoxShape)
                                .border(BorderStroke(2.dp, CrimsonDayInk), lyricBoxShape)
                        } else {
                            Modifier
                                .clip(lyricBoxShape)
                                .then(
                                    if (!isCrimson && isActive && myplayerState.highQualityBloom) {
                                        Modifier.background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    MyPlayerAccentGreen.copy(alpha = 0.18f),
                                                    MyPlayerAccentPurple.copy(alpha = 0.16f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                    } else Modifier
                                )
                        }
                    )
                    .clickable { onSeek(timestampMs) }
                    .padding(vertical = if (isCrimson && isActive) 10.dp else 6.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                val activeShadow = if (!isCrimson && isActive && myplayerState.highQualityBloom) {
                    Shadow(
                        color = MyPlayerAccentGreen.copy(alpha = 0.72f),
                        offset = Offset.Zero,
                        blurRadius = 26f
                    )
                } else null

                val textStyle = when {
                    isCrimson && isActive -> MaterialTheme.typography.bodyLarge.copy(
                        color = CrimsonDayInk,
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        lineHeight = 26.sp
                    )
                    !isCrimson && isActive && myplayerState.lyricsShader -> MaterialTheme.typography.bodyLarge.copy(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                baseColor,
                                MyPlayerAccentGreen,
                                Color(0xFF38BDF8),
                                baseColor
                            ),
                            start = Offset(shaderShift, 0f),
                            end = Offset(shaderShift + 240f, 60f)
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        lineHeight = 26.sp,
                        shadow = activeShadow
                    )
                    else -> MaterialTheme.typography.bodyLarge.copy(
                        color = color,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        shadow = activeShadow
                    )
                }

                Text(
                    text = lyricLine.ifBlank { "•" },
                    style = textStyle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }
        }
    }
}

@Composable
private fun PlainLyricsView(text: String) {
    val isCrimson = ThemeState.isCrimsonTheme
    val isDark = ThemeState.effectiveDarkMode
    val textColor = if (isCrimson || isDark) Color.White else CharcoalPrimary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val linesOfText = text.lines()
        items(linesOfText.size, key = { "plain_$it" }) { i ->
            Text(
                text = linesOfText[i],
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 26.sp),
                color = textColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Original / Hinglish / हिन्दी / اردو chips; hidden for English lyrics. */
@Composable
private fun LyricsScriptPicker(modifier: Modifier = Modifier, viewModel: LyricsViewModel = hiltViewModel()) {
    val detected by viewModel.detectedScript.collectAsStateWithLifecycle()
    if (!detected.convertible) return
    val mode by viewModel.scriptMode.collectAsStateWithLifecycle()
    val converting by viewModel.converting.collectAsStateWithLifecycle()
    val isCrimson = ThemeState.isCrimsonTheme
    val isDark = ThemeState.effectiveDarkMode
    val fg = if (isCrimson || isDark) Color.White else CharcoalPrimary
    val chipShape = themeShape(50.dp)

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isOtherNonLatin = detected == com.myplayer.app.data.lyrics.DetectedScript.OTHER_NON_LATIN
        val options = if (isOtherNonLatin) {
            listOf(LyricsScript.ORIGINAL, LyricsScript.HINGLISH)
        } else {
            LyricsScript.values().toList()
        }
        options.forEach { option ->
            val selected = option == mode
            val chipLabel = if (isOtherNonLatin && option == LyricsScript.HINGLISH) {
                "English (ABC)"
            } else {
                option.label
            }
            Text(
                text = chipLabel,
                fontSize = 12.sp,
                fontWeight = if (selected || isCrimson) FontWeight.ExtraBold else FontWeight.Medium,
                color = when {
                    isCrimson -> CrimsonDayInk
                    selected -> if (isDark) CharcoalPrimary else PureWhite
                    else -> fg.copy(alpha = 0.75f)
                },
                modifier = Modifier
                    .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                    .clip(chipShape)
                    .background(
                        when {
                            isCrimson && selected -> CrimsonGold
                            isCrimson -> PureWhite
                            selected -> fg
                            else -> fg.copy(alpha = 0.10f)
                        }
                    )
                    .then(if (isCrimson) Modifier.border(BorderStroke(2.dp, CrimsonDayInk), chipShape) else Modifier)
                    .clickable { viewModel.setScriptMode(option) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        if (converting) CircularProgressIndicator(color = fg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
    }
}
