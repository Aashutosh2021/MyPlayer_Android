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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myplayer.app.R
import com.myplayer.app.data.lyrics.DetectedScript
import com.myplayer.app.data.lyrics.LyricsScript
import com.myplayer.app.data.lyrics.RichLyricLine
import com.myplayer.app.data.preferences.StudioLyricsAnimStyle
import com.myplayer.app.data.preferences.StudioLyricsPosition
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.ui.myplayer.MyPlayerAccentGreen
import com.myplayer.app.ui.myplayer.MyPlayerAccentPurple
import com.myplayer.app.ui.myplayer.rememberMyPlayerUiStateHolder
import com.myplayer.app.ui.theme.*

private val LEAKED_AGENT_TAG_REGEX = Regex("""\{agent:([^}]+)\}""", RegexOption.IGNORE_CASE)
private val LEAKED_BG_TAG_REGEX = Regex("""\{bg\}""", RegexOption.IGNORE_CASE)
private val LEAKED_LYRIC_META_REGEX = Regex("""\{(?:agent:[^}]+|bg)\}""", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

private fun cleanVisibleLyricText(raw: String): String =
    LEAKED_LYRIC_META_REGEX.replace(raw, "").replace(MULTI_SPACE_REGEX, " ").trim()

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
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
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
        isLiquidGlass -> Color.Transparent
        isCrimson -> CrimsonGold
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> CharcoalPrimary.copy(alpha = 0.06f)
    }
    val iconTint = when {
        isCrimson -> CrimsonDayInk
        isLiquidGlass -> Color.White
        isDark -> Color.White.copy(alpha = 0.6f)
        else -> CharcoalPrimary.copy(alpha = 0.6f)
    }
    val btnBg = when {
        isLiquidGlass -> Color.Transparent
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
                                .liquidGlassPill(shape = iconCircleShape)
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
                            .liquidGlassPill(shape = iconCircleShape)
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
                            modifier = Modifier
                                .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                                .liquidGlassPill(
                                    shape = btnShape,
                                    borderRadius = 14.dp,
                                    accentColor = ThemeState.liquidGlassBackdrop.primaryAccent,
                                    active = true
                                )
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
                            border = if (isLiquidGlass) null else BorderStroke(
                                if (isCrimson) 2.dp else 1.dp,
                                if (isCrimson) CrimsonDayInk else textColor.copy(alpha = 0.3f)
                            ),
                            shape = btnShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                                .liquidGlassPill(shape = btnShape, borderRadius = 14.dp)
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
                val lyricsVm: LyricsViewModel = hiltViewModel()
                val lyricsOffsetMs by lyricsVm.lyricsOffsetMs.collectAsStateWithLifecycle()
                var showOffsetBar by remember { mutableStateOf(false) }
                var showShareSheet by remember { mutableStateOf(false) }
                val effectivePositionMs = remember(positionMs, lyricsOffsetMs) {
                    derivedStateOf { (positionMs.value + lyricsOffsetMs).coerceAtLeast(0L) }
                }

                if (showShareSheet) {
                    val allLines = remember(lyricsState) {
                        if (lyricsState.syncedLines.isNotEmpty()) {
                            lyricsState.syncedLines.map { cleanVisibleLyricText(it.second) }.filter { it.isNotBlank() }
                        } else {
                            (lyricsState.result.plainLyrics ?: "").lines().map { cleanVisibleLyricText(it) }.filter { it.isNotBlank() }
                        }
                    }
                    val activeIdx = remember(lyricsState, effectivePositionMs.value) {
                        if (lyricsState.syncedLines.isNotEmpty()) {
                            lyricsState.syncedLines.indexOfLast { it.first <= effectivePositionMs.value }.coerceAtLeast(0)
                        } else 0
                    }
                    val initialSet = remember(allLines, activeIdx) {
                        (activeIdx until (activeIdx + 4).coerceAtMost(allLines.size)).toSet()
                    }
                    ShareLyricsDialog(
                        songTitle = lyricsState.result.trackName,
                        artistName = lyricsState.result.artistName,
                        allLines = allLines,
                        initialSelectedIndices = initialSet,
                        onDismiss = { showShareSheet = false }
                    )
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LyricsScriptPicker(modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (lyricsState.syncedLines.isNotEmpty()) {
                                Surface(
                                    onClick = { showOffsetBar = !showOffsetBar },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (lyricsOffsetMs != 0L || showOffsetBar) MyPlayerAccentGreen.copy(alpha = 0.22f) else iconBg
                                ) {
                                    Text(
                                        text = if (lyricsOffsetMs == 0L) "±ms" else "${if (lyricsOffsetMs > 0) "+" else ""}${lyricsOffsetMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (lyricsOffsetMs != 0L) MyPlayerAccentGreen else textColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showShareSheet = true },
                                modifier = Modifier
                                    .size(34.dp)
                                    .liquidGlassPill(shape = CircleShape)
                            ) {
                                Icon(
                                    Icons.Filled.Share,
                                    contentDescription = "Share Lyric Card",
                                    tint = if (isLiquidGlass) Color.White else textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = onAddCustomLyrics,
                                modifier = Modifier
                                    .size(34.dp)
                                    .liquidGlassPill(shape = CircleShape)
                            ) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "Edit Lyrics",
                                    tint = if (isLiquidGlass) Color.White else textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    if (showOffsetBar && lyricsState.syncedLines.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(-500L to "-0.5s", -100L to "-0.1s").forEach { (delta, label) ->
                                Surface(
                                    onClick = { lyricsVm.adjustLyricsOffset(delta) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = iconBg
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = textColor, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                            Surface(
                                onClick = { lyricsVm.resetLyricsOffset() },
                                shape = RoundedCornerShape(10.dp),
                                color = MyPlayerAccentPurple.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "${if (lyricsOffsetMs > 0) "+" else ""}${lyricsOffsetMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            listOf(100L to "+0.1s", 500L to "+0.5s").forEach { (delta, label) ->
                                Surface(
                                    onClick = { lyricsVm.adjustLyricsOffset(delta) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = iconBg
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = textColor, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (lyricsState.syncedLines.isNotEmpty()) {
                            SyncedLyricsView(
                                lines = lyricsState.syncedLines,
                                positionMs = effectivePositionMs,
                                onSeek = onSeek,
                                richLines = lyricsState.result.richLines,
                                secondaryLines = lyricsState.secondaryLines
                            )
                        } else {
                            PlainLyricsView(
                                text = lyricsState.result.plainLyrics ?: "",
                                secondaryLines = lyricsState.secondaryLines
                            )
                        }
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
    onSeek: (Long) -> Unit,
    richLines: List<RichLyricLine> = emptyList(),
    secondaryLines: List<String?> = emptyList()
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val isDark = ThemeState.effectiveDarkMode
    val baseColor = if (isCrimson || isDark) Color.White else CharcoalPrimary
    val myplayerState = rememberMyPlayerUiStateHolder()
    val studioSnap = StudioRuntimeBridge.snapshot
    val isKaraoke = studioSnap.lyricsAnimStyle == StudioLyricsAnimStyle.KARAOKE
    val baseAlign = when (studioSnap.lyricsPosition) {
        StudioLyricsPosition.LEFT -> TextAlign.Start
        StudioLyricsPosition.CENTER -> TextAlign.Center
        StudioLyricsPosition.RIGHT -> TextAlign.End
    }
    val scaledFontSp = (studioSnap.lyricsTextSize * 0.48f).coerceIn(13f, 24f)
    val activeFontSp = (scaledFontSp + 1.5f).sp
    val baseFontSp = scaledFontSp.sp
    val lyricLineHeightSp = (scaledFontSp * studioSnap.lyricsLineSpacing.coerceIn(1.1f, 1.85f)).sp

    val hasMultiAgent = remember(richLines, lines) {
        val agents = HashSet<String>()
        richLines.forEach { it.agent?.trim()?.lowercase()?.let(agents::add) }
        if (agents.size < 2) {
            lines.forEach { (_, raw) ->
                LEAKED_AGENT_TAG_REGEX.find(raw)?.groupValues?.get(1)?.trim()?.lowercase()?.let(agents::add)
            }
        }
        agents.contains("v2") || agents.size > 1
    }

    val richLinesByTime = remember(richLines) {
        buildMap<Long, RichLyricLine>(richLines.size) {
            richLines.forEach { putIfAbsent(it.timeMs, it) }
        }
    }

    val shouldAnimateShader = studioSnap.lyricsGlowEffect &&
        studioSnap.lyricsAnimStyle != StudioLyricsAnimStyle.KARAOKE &&
        !isCrimson &&
        myplayerState.lyricsShader
    val shaderShiftState: State<Float>? = if (shouldAnimateShader) {
        val infinite = rememberInfiniteTransition(label = "lyricsShaderAnim")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 520f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "lyricShaderShift"
        )
    } else {
        null
    }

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
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(lines, key = { index, _ -> "synced_$index" }) { index, (timestampMs, rawLyricLine) ->
            val isActive = index == activeIndex
            val isPast = index < activeIndex
            val richLine = richLines.getOrNull(index)?.takeIf { it.timeMs == timestampMs }
                ?: richLinesByTime[timestampMs]
            val leakedAgent = LEAKED_AGENT_TAG_REGEX.find(rawLyricLine)?.groupValues?.get(1)?.trim()?.lowercase()
            val agent = richLine?.agent?.trim()?.lowercase() ?: leakedAgent
            val isBgLine = richLine?.isBackground == true || LEAKED_BG_TAG_REGEX.containsMatchIn(rawLyricLine)
            val displayLine = cleanVisibleLyricText(rawLyricLine)
            val secondaryText = secondaryLines.getOrNull(index)?.let { cleanVisibleLyricText(it) }?.takeIf { it.isNotBlank() }

            val lineAlign = if (studioSnap.respectAgentPositioning && hasMultiAgent) {
                when {
                    isBgLine -> TextAlign.Center
                    agent == "v2" -> TextAlign.End
                    agent == "v1" -> TextAlign.Start
                    else -> baseAlign
                }
            } else {
                baseAlign
            }
            val boxAlignment = when (lineAlign) {
                TextAlign.Start -> Alignment.CenterStart
                TextAlign.End -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val columnAlignment = when (lineAlign) {
                TextAlign.Start -> Alignment.Start
                TextAlign.End -> Alignment.End
                else -> Alignment.CenterHorizontally
            }

            val scale by animateFloatAsState(
                targetValue = when {
                    !isActive -> 1f
                    isKaraoke -> 1.12f
                    else -> 1.05f
                },
                animationSpec = if (myplayerState.smoothAnimations) {
                    if (isKaraoke) {
                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                    } else {
                        tween(420)
                    }
                } else {
                    snap()
                },
                label = "lyricScale"
            )
            val color by animateColorAsState(
                targetValue = when {
                    isActive -> baseColor.copy(alpha = if (isBgLine) 0.90f else 1f)
                    isPast -> baseColor.copy(alpha = if (isBgLine) 0.42f else 0.55f)
                    else -> baseColor.copy(alpha = if (isBgLine) 0.25f else 0.35f)
                },
                animationSpec = if (myplayerState.smoothAnimations) tween(if (isKaraoke) 260 else 420) else snap(),
                label = "lyricColor"
            )

            val lyricBoxShape = themeShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        when {
                            isCrimson && isActive -> {
                                Modifier
                                    .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, shadowColor = CrimsonDayInk, enabled = true)
                                    .background(CrimsonGold, lyricBoxShape)
                                    .border(BorderStroke(2.dp, CrimsonDayInk), lyricBoxShape)
                            }
                            isLiquidGlass && isActive -> {
                                Modifier.liquidGlassSurface(
                                    borderRadius = 18.dp,
                                    shape = lyricBoxShape,
                                    tintColor = ThemeState.liquidGlassBackdrop.primaryAccent.copy(alpha = 0.22f),
                                    refractionStrength = 1.15f,
                                    dispersionStrength = 1.2f,
                                    elevation = 10.dp
                                )
                            }
                            else -> {
                                Modifier
                                    .clip(lyricBoxShape)
                                    .then(
                                        if (!isCrimson && isActive && myplayerState.highQualityBloom && studioSnap.lyricsGlowEffect) {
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
                        }
                    )
                    .then(
                        if (studioSnap.lyricsClick) Modifier.clickable { onSeek(timestampMs) } else Modifier
                    )
                    .padding(vertical = if ((isCrimson || isLiquidGlass) && isActive) 10.dp else 6.dp, horizontal = 14.dp),
                contentAlignment = boxAlignment
            ) {
                val activeShadow = if (!isCrimson && isActive && myplayerState.highQualityBloom && studioSnap.lyricsGlowEffect) {
                    Shadow(
                        color = MyPlayerAccentGreen.copy(alpha = 0.72f),
                        offset = Offset.Zero,
                        blurRadius = 26f
                    )
                } else null

                val effectiveFontSp = if (isBgLine) {
                    ((if (isActive) activeFontSp.value else baseFontSp.value) * 0.88f).coerceAtLeast(11f).sp
                } else if (isActive) {
                    activeFontSp
                } else {
                    baseFontSp
                }

                val nextTimestampMs = lines.getOrNull(index + 1)?.first ?: (timestampMs + 4_000L)
                val karaokeProgress = if (isActive && isKaraoke && !isCrimson) {
                    val pos = positionMs.value
                    val matchedWords = richLine?.words?.takeIf { it.isNotEmpty() && richLine.text.trim() == displayLine }
                    if (matchedWords != null) {
                        val firstStart = matchedWords.first().startMs
                        val lastEnd = matchedWords.last().endMs.coerceAtLeast(firstStart + 200L)
                        ((pos - firstStart).toFloat() / (lastEnd - firstStart).toFloat()).coerceIn(0f, 1f)
                    } else {
                        val dur = (nextTimestampMs - timestampMs).coerceAtLeast(400L)
                        ((pos - timestampMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    }
                } else 0f

                val textStyle = when {
                    isCrimson && isActive -> MaterialTheme.typography.bodyLarge.copy(
                        color = CrimsonDayInk,
                        fontWeight = FontWeight.Black,
                        fontSize = effectiveFontSp,
                        lineHeight = lyricLineHeightSp
                    )
                    !isCrimson && isActive && isKaraoke && myplayerState.lyricsShader && studioSnap.lyricsGlowEffect -> {
                        val stop = karaokeProgress.coerceIn(0.02f, 0.98f)
                        MaterialTheme.typography.bodyLarge.copy(
                            brush = Brush.horizontalGradient(
                                0f to baseColor,
                                (stop - 0.04f).coerceAtLeast(0f) to MyPlayerAccentGreen,
                                stop to Color(0xFF38BDF8),
                                (stop + 0.08f).coerceAtMost(1f) to baseColor.copy(alpha = 0.42f),
                                1f to baseColor.copy(alpha = 0.42f)
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = effectiveFontSp,
                            lineHeight = lyricLineHeightSp,
                            shadow = activeShadow
                        )
                    }
                    !isCrimson && isActive && isKaraoke -> {
                        val stop = karaokeProgress.coerceIn(0.02f, 0.98f)
                        MaterialTheme.typography.bodyLarge.copy(
                            brush = Brush.horizontalGradient(
                                0f to baseColor,
                                stop to baseColor,
                                (stop + 0.09f).coerceAtMost(1f) to baseColor.copy(alpha = 0.42f),
                                1f to baseColor.copy(alpha = 0.42f)
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = effectiveFontSp,
                            lineHeight = lyricLineHeightSp,
                            shadow = activeShadow
                        )
                    }
                    !isCrimson && isActive && myplayerState.lyricsShader && studioSnap.lyricsGlowEffect -> {
                        val shaderShift = shaderShiftState?.value ?: 0f
                        MaterialTheme.typography.bodyLarge.copy(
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
                            fontSize = effectiveFontSp,
                            lineHeight = lyricLineHeightSp,
                            shadow = activeShadow
                        )
                    }
                    else -> MaterialTheme.typography.bodyLarge.copy(
                        color = color,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = effectiveFontSp,
                        lineHeight = lyricLineHeightSp,
                        shadow = activeShadow
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                    horizontalAlignment = columnAlignment
                ) {
                    Text(
                        text = displayLine.ifBlank { "•" },
                        style = textStyle,
                        textAlign = lineAlign,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (secondaryText != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = secondaryText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = (scaledFontSp * 0.72f).coerceAtLeast(11f).sp,
                                lineHeight = (scaledFontSp * 0.92f).coerceAtLeast(14f).sp,
                                color = if (isCrimson && isActive) {
                                    CrimsonDayInk.copy(alpha = 0.72f)
                                } else {
                                    baseColor.copy(alpha = if (isActive) 0.72f else 0.34f)
                                },
                                fontWeight = FontWeight.Normal
                            ),
                            textAlign = lineAlign,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlainLyricsView(
    text: String,
    secondaryLines: List<String?> = emptyList()
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val isDark = ThemeState.effectiveDarkMode
    val textColor = if (isCrimson || isDark) Color.White else CharcoalPrimary
    val studioSnap = StudioRuntimeBridge.snapshot
    val lyricAlign = when (studioSnap.lyricsPosition) {
        StudioLyricsPosition.LEFT -> TextAlign.Start
        StudioLyricsPosition.CENTER -> TextAlign.Center
        StudioLyricsPosition.RIGHT -> TextAlign.End
    }
    val plainFontSp = (studioSnap.lyricsTextSize * 0.48f).coerceIn(13f, 24f)
    val plainLineHeightSp = (plainFontSp * studioSnap.lyricsLineSpacing.coerceIn(1.1f, 1.85f)).sp
    val linesOfText = remember(text) { text.lines().map { cleanVisibleLyricText(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(linesOfText.size, key = { "plain_$it" }) { i ->
            val secondaryText = secondaryLines.getOrNull(i)?.let { cleanVisibleLyricText(it) }?.takeIf { it.isNotBlank() }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = linesOfText[i],
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = plainFontSp.sp, lineHeight = plainLineHeightSp),
                    color = textColor,
                    textAlign = lyricAlign,
                    modifier = Modifier.fillMaxWidth()
                )
                if (secondaryText != null) {
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = (plainFontSp * 0.72f).coerceAtLeast(11f).sp,
                            lineHeight = (plainFontSp * 0.92f).coerceAtLeast(14f).sp
                        ),
                        color = textColor.copy(alpha = 0.55f),
                        textAlign = lyricAlign,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** Clean translation image dropdown button for selecting lyrics language (Original / English / Hinglish / हिन्दी / اردو). */
@Composable
private fun LyricsScriptPicker(modifier: Modifier = Modifier, viewModel: LyricsViewModel = hiltViewModel()) {
    val detected by viewModel.detectedScript.collectAsStateWithLifecycle()
    val mode by viewModel.scriptMode.collectAsStateWithLifecycle()
    val converting by viewModel.converting.collectAsStateWithLifecycle()
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val isDark = ThemeState.effectiveDarkMode
    val fg = if (isCrimson || isDark) Color.White else CharcoalPrimary
    val chipShape = themeShape(50.dp)

    val options = when (detected) {
        DetectedScript.OTHER_NON_LATIN -> listOf(LyricsScript.ORIGINAL, LyricsScript.ENGLISH, LyricsScript.HINGLISH)
        DetectedScript.ENGLISH, DetectedScript.UNKNOWN -> listOf(LyricsScript.ORIGINAL, LyricsScript.ENGLISH)
        else -> LyricsScript.values().toList()
    }
    val effectiveMode = if (mode in options) mode else LyricsScript.ORIGINAL
    fun labelFor(option: LyricsScript): String =
        if (detected == DetectedScript.OTHER_NON_LATIN && option == LyricsScript.HINGLISH) "Romanized" else option.label

    var menuExpanded by remember { mutableStateOf(false) }
    val isTranslated = effectiveMode != LyricsScript.ORIGINAL

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                    .liquidGlassPill(
                        shape = chipShape,
                        borderRadius = 50.dp,
                        accentColor = ThemeState.liquidGlassBackdrop.primaryAccent,
                        active = isTranslated
                    )
                    .clip(chipShape)
                    .background(
                        when {
                            isLiquidGlass -> Color.Transparent
                            isCrimson && isTranslated -> CrimsonGold
                            isCrimson -> PureWhite
                            isTranslated -> fg.copy(alpha = 0.20f)
                            else -> fg.copy(alpha = 0.11f)
                        }
                    )
                    .then(
                        if (!isLiquidGlass && (isCrimson || isTranslated)) {
                            Modifier.border(
                                BorderStroke(if (isCrimson) 2.dp else 1.dp, if (isCrimson) CrimsonDayInk else fg.copy(alpha = 0.40f)),
                                chipShape
                            )
                        } else Modifier
                    )
                    .clickable { menuExpanded = true }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_lyrics_translate),
                    contentDescription = "Select lyrics language",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp)
                )
                if (isTranslated) {
                    Text(
                        text = labelFor(effectiveMode),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCrimson) CrimsonDayInk else fg
                    )
                }
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Open language menu",
                    tint = if (isCrimson) CrimsonDayInk else fg.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = when {
                    isLiquidGlass -> Color.Transparent
                    isCrimson -> PureWhite
                    isDark -> Color(0xFF1F1F23)
                    else -> PureWhite
                },
                modifier = Modifier.liquidGlassDialogSurface(borderRadius = 16.dp)
            ) {
                options.forEach { option ->
                    val selected = option == effectiveMode
                    val itemColor = if (isCrimson) CrimsonDayInk else if (isDark) Color.White else CharcoalPrimary
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = labelFor(option),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = itemColor
                            )
                        },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = if (isCrimson) CrimsonDayInk else MyPlayerAccentGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            viewModel.setScriptMode(option)
                            menuExpanded = false
                        }
                    )
                }
            }
        }

        if (converting) {
            CircularProgressIndicator(color = fg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        }
    }
}
