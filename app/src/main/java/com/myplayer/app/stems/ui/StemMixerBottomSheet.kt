package com.myplayer.app.stems.ui

import com.myplayer.app.ui.theme.liquidGlassIfActive

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.myplayer.app.stems.model.StemMixPreset
import com.myplayer.app.stems.model.StemMixState
import com.myplayer.app.stems.model.StemModelTier
import com.myplayer.app.stems.model.StemSeparationState
import com.myplayer.app.stems.model.StemManualMotionStyle
import com.myplayer.app.stems.model.StemManualPath
import com.myplayer.app.stems.model.StemSpatial8dConfig
import com.myplayer.app.stems.model.StemSpatialAnchor
import com.myplayer.app.stems.model.StemSpatialMotionMode
import com.myplayer.app.stems.model.StemSpatialPoint
import com.myplayer.app.stems.model.StemSpatialTelemetry
import com.myplayer.app.stems.model.StemType
import com.myplayer.app.ui.myplayer.MyPlayerAccentGreen
import com.myplayer.app.ui.myplayer.MyPlayerCardBorder
import com.myplayer.app.ui.myplayer.MyPlayerSurface
import com.myplayer.app.ui.myplayer.MyPlayerSurfaceHigh
import com.myplayer.app.ui.myplayer.MyPlayerTextPrimary
import com.myplayer.app.ui.myplayer.MyPlayerTextSecondary
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.contrastInkFor
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.themeShape
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * On-Device 4-Stem Mixer Card (Vocals, Drums, Bass, Music & BG) with integrated
 * 3D / 8D Binaural Spatial Audio controls for earbuds, earphones, and IEMs.
 *
 * IMPORTANT: Intentionally does NOT apply its own `verticalScroll` so it can be embedded safely
 * inside [StemStudioScreen]'s scrollable Column without triggering Compose's nested-scroll
 * infinity-height crash.
 */
@Composable
fun StemMixerBottomSheet(
    trackId: String,
    trackTitle: String,
    trackArtist: String,
    sourceUri: String,
    onPauseMainPlayer: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: StemViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.separationState.collectAsState()
    val mixState by viewModel.mixState.collectAsState()
    val spatialConfig by viewModel.spatial8dConfig.collectAsState()
    val spatialTelemetry by viewModel.spatialTelemetry.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val selectedTier by viewModel.selectedTier.collectAsState()
    val downloadedTiers by viewModel.downloadedTiers.collectAsState()
    val isCrimson = ThemeState.isCrimsonTheme
    val recommended = viewModel.recommendedTier()
    val ramGb = (viewModel.deviceRamMb() / 1024f).roundToInt().coerceAtLeast(2)

    LaunchedEffect(trackId, trackTitle, trackArtist) {
        viewModel.syncSelectedTrack(trackId, trackTitle, trackArtist)
    }

    LaunchedEffect(state) {
        if (state is StemSeparationState.Ready) {
            onPauseMainPlayer()
            viewModel.onTrackReady()
        }
    }

    Surface(
        shape = themeShape(24.dp),
        color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
        border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (isCrimson) 2.dp else 1.dp, if (isCrimson) CrimsonDayInk else MyPlayerCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(themeCircleOrSquare())
                            .background(MyPlayerAccentGreen.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MyPlayerAccentGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "AI 4-Stem Studio (On-Device)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MyPlayerTextPrimary
                        )
                        Text(
                            text = "$trackTitle • $trackArtist",
                            fontSize = 12.sp,
                            color = MyPlayerTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = MyPlayerTextPrimary)
                }
            }

            when (val s = state) {
                is StemSeparationState.Idle, is StemSeparationState.Error -> {
                    if (s is StemSeparationState.Error) {
                        Surface(
                            shape = themeShape(14.dp),
                            color = Color(0xFFD32F2F).copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color(0xFFD32F2F)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = s.message,
                                color = Color(0xFFFF6B6B),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // RAM Guidance Banner (no models bundled in APK — user chooses by RAM)
                    Surface(
                        shape = themeShape(14.dp),
                        color = MyPlayerAccentGreen.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, MyPlayerAccentGreen.copy(alpha = 0.40f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = null,
                                tint = MyPlayerAccentGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Your Phone RAM: ~${ramGb} GB • Recommended: ${recommended.title}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MyPlayerTextPrimary
                                )
                                Text(
                                    text = "Choose a model based on your phone's RAM. It downloads once inside the app for offline use.",
                                    fontSize = 11.sp,
                                    color = MyPlayerTextSecondary
                                )
                            }
                        }
                    }

                    // 3 RAM-Based Model Options
                    StemModelTier.entries.forEach { tier ->
                        val isSelected = selectedTier == tier
                        val isDownloaded = tier in downloadedTiers
                        val isRecommended = tier == recommended
                        Surface(
                            shape = themeShape(16.dp),
                            color = if (isSelected) MyPlayerAccentGreen.copy(alpha = 0.14f) else MyPlayerSurfaceHigh,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MyPlayerAccentGreen else MyPlayerCardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectTier(tier) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = tier.title,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = MyPlayerTextPrimary
                                        )
                                        Surface(
                                            shape = themeShape(6.dp),
                                            color = if (isRecommended) MyPlayerAccentGreen else MyPlayerSurface,
                                            border = BorderStroke(1.dp, if (isRecommended) MyPlayerAccentGreen else MyPlayerCardBorder)
                                        ) {
                                            Text(
                                                text = if (isRecommended) "${tier.ramBadge} ★" else tier.ramBadge,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isRecommended) contrastInkFor(MyPlayerAccentGreen) else MyPlayerTextSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = tier.subtitle,
                                        fontSize = 11.sp,
                                        color = MyPlayerTextSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isDownloaded) "READY" else "${tier.approxSizeMb} MB",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDownloaded) MyPlayerAccentGreen else MyPlayerTextSecondary
                                    )
                                    if (isDownloaded) {
                                        IconButton(
                                            onClick = { viewModel.deleteModel(tier) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete Model",
                                                tint = MyPlayerTextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val selectedDownloaded = selectedTier in downloadedTiers
                    if (!selectedDownloaded) {
                        // First-time user downloads chosen model explicitly
                        Button(
                            onClick = { viewModel.downloadSelectedModel(selectedTier) },
                            shape = themeShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MyPlayerAccentGreen,
                                contentColor = contrastInkFor(MyPlayerAccentGreen)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Download ${selectedTier.title} (${selectedTier.approxSizeMb} MB)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                viewModel.checkCachedOrStart(
                                    context = context,
                                    trackId = trackId,
                                    title = trackTitle,
                                    artist = trackArtist,
                                    sourceUri = sourceUri
                                )
                            },
                            shape = themeShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MyPlayerAccentGreen,
                                contentColor = contrastInkFor(MyPlayerAccentGreen)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = "Separate 4 Stems (Vocals • Drums • Bass • Music)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                is StemSeparationState.DownloadingModel -> {
                    StemProgressCard(
                        headline = "Downloading ${s.tier.title}...",
                        detail = "${(s.progress * 100).toInt()}% • ~${s.tier.approxSizeMb} MB (Saved offline)",
                        progress = s.progress,
                        onCancel = { viewModel.cancelSeparation(context) }
                    )
                }

                is StemSeparationState.Decoding -> {
                    StemProgressCard(
                        headline = "Decoding audio stream...",
                        detail = "${(s.progress * 100).toInt()}% • Preparing 44.1 kHz stereo PCM",
                        progress = s.progress,
                        onCancel = { viewModel.cancelSeparation(context) }
                    )
                }

                is StemSeparationState.Separating -> {
                    val detailText = when {
                        s.totalChunks <= 0 -> "Initializing AI stem engine..."
                        s.completedChunks == 0 -> "Processing Chunk 1 / ${s.totalChunks} (0%)"
                        else -> "Chunk ${s.completedChunks} / ${s.totalChunks} (${(s.progress * 100).toInt()}%)"
                    }
                    StemProgressCard(
                        headline = "Isolating 4 Stems On-Device...",
                        detail = detailText,
                        progress = s.progress,
                        onCancel = { viewModel.cancelSeparation(context) }
                    )
                }

                is StemSeparationState.SavingStems -> {
                    StemProgressCard(
                        headline = "Caching isolated stems...",
                        detail = "${(s.progress * 100).toInt()}% • Zero-drift WAV sync ready",
                        progress = s.progress,
                        onCancel = { viewModel.cancelSeparation(context) }
                    )
                }

                is StemSeparationState.Ready -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StemMixPreset.entries) { preset ->
                            val active = mixState.activePreset == preset
                            Surface(
                                shape = themeShape(18.dp),
                                color = if (active) MyPlayerAccentGreen else MyPlayerSurfaceHigh,
                                border = BorderStroke(1.dp, if (active) MyPlayerAccentGreen else MyPlayerCardBorder),
                                modifier = Modifier.clickable { viewModel.applyPreset(preset) }
                            ) {
                                Text(
                                    text = preset.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) contrastInkFor(MyPlayerAccentGreen) else MyPlayerTextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    StemType.ORDERED.forEach { stem ->
                        StemFaderRow(
                            stem = stem,
                            mixState = mixState,
                            onGainChange = { viewModel.setStemGain(stem, it) },
                            onToggleMute = { viewModel.toggleMute(stem) },
                            onToggleSolo = { viewModel.toggleSolo(stem) },
                            onExport = {
                                viewModel.exportStemToMusic(context, trackId, trackTitle, stem) { res ->
                                    res.onSuccess { savedPath ->
                                        Toast.makeText(context, "Saved ${stem.label}: $savedPath", Toast.LENGTH_LONG).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onShare = {
                                viewModel.shareStemFile(context, trackId, trackTitle, stem).onFailure { err ->
                                    Toast.makeText(context, "Share failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    // 3D / 8D Binaural Spatial Audio Card (3D Sims Interactive Stage + Auto 8D Modes)
                    StemSpatial8dCard(
                        config = spatialConfig,
                        telemetry = spatialTelemetry,
                        mixState = mixState,
                        onToggleEnabled = { viewModel.setSpatial8dEnabled(it) },
                        onSelectMode = { viewModel.setSpatial8dMode(it) },
                        onSpeedChange = { viewModel.setSpatial8dSpeed(it) },
                        onDepthChange = { viewModel.setSpatial8dDepth(it) },
                        onRoomChange = { viewModel.setSpatial8dRoomAmbience(it) },
                        onMoveStem = { stem, point -> viewModel.captureAndMoveStem(stem, point) },
                        onResetManualPositions = { viewModel.resetManualSpatialPositions() },
                        onToggleSwapLeftRight = { viewModel.setSpatial8dSwapLeftRight(it) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = { viewModel.togglePlayPause() },
                            shape = themeCircleOrSquare(),
                            color = MyPlayerAccentGreen,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = "Play or Pause Stems",
                                    tint = contrastInkFor(MyPlayerAccentGreen),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val safeDuration = durationMs.coerceAtLeast(1L)
                            Slider(
                                value = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { frac -> viewModel.seekTo((frac * safeDuration).toLong()) },
                                colors = SliderDefaults.colors(
                                    thumbColor = MyPlayerAccentGreen,
                                    activeTrackColor = MyPlayerAccentGreen
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(formatTimeMs(positionMs), fontSize = 11.sp, color = MyPlayerTextSecondary)
                                Text(formatTimeMs(durationMs), fontSize = 11.sp, color = MyPlayerTextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StemSpatial8dCard(
    config: StemSpatial8dConfig,
    telemetry: StemSpatialTelemetry,
    mixState: StemMixState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMode: (StemSpatialMotionMode) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDepthChange: (Float) -> Unit,
    onRoomChange: (Float) -> Unit,
    onMoveStem: (StemType, StemSpatialPoint) -> Unit,
    onResetManualPositions: () -> Unit,
    onToggleSwapLeftRight: (Boolean) -> Unit
) {
    var selectedStem by remember { mutableStateOf(StemType.VOCALS) }

    Surface(
        shape = themeShape(16.dp),
        color = if (config.enabled) MyPlayerAccentGreen.copy(alpha = 0.10f) else MyPlayerSurfaceHigh,
        border = BorderStroke(
            width = if (config.enabled) 1.5.dp else 1.dp,
            color = if (config.enabled) MyPlayerAccentGreen else MyPlayerCardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(themeCircleOrSquare())
                            .background(
                                if (config.enabled) MyPlayerAccentGreen.copy(alpha = 0.24f)
                                else MyPlayerSurface
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = "3D / 8D Spatial Audio",
                            tint = if (config.enabled) MyPlayerAccentGreen else MyPlayerTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "3D / 8D Spatial Stage",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = MyPlayerTextPrimary
                            )
                            if (config.enabled) {
                                Surface(
                                    shape = themeShape(6.dp),
                                    color = MyPlayerAccentGreen
                                ) {
                                    Text(
                                        text = telemetry.directionLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = contrastInkFor(MyPlayerAccentGreen),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Drag Vocals, Drums, Bass & Music in 3D • Best on IEMs/Earbuds",
                            fontSize = 11.sp,
                            color = MyPlayerTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = contrastInkFor(MyPlayerAccentGreen),
                        checkedTrackColor = MyPlayerAccentGreen,
                        uncheckedThumbColor = MyPlayerTextSecondary,
                        uncheckedTrackColor = MyPlayerSurface
                    )
                )
            }

            if (config.enabled) {
                // Interactive 3D Sims-style Stage Room — drag any stem orb with your finger
                StemSpatial3dRoom(
                    config = config,
                    telemetry = telemetry,
                    mixState = mixState,
                    selectedStem = selectedStem,
                    onSelectStem = { selectedStem = it },
                    onMoveStem = onMoveStem,
                    onResetAll = onResetManualPositions
                )

                // Mode Selector (Manual 3D first + Auto 8D motion presets)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StemSpatialMotionMode.entries) { mode ->
                        val selected = config.mode == mode
                        Surface(
                            shape = themeShape(14.dp),
                            color = if (selected) MyPlayerAccentGreen else MyPlayerSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MyPlayerAccentGreen else MyPlayerCardBorder
                            ),
                            modifier = Modifier.clickable { onSelectMode(mode) }
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) contrastInkFor(MyPlayerAccentGreen) else MyPlayerTextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Text(
                    text = config.mode.description,
                    fontSize = 11.sp,
                    color = MyPlayerTextSecondary
                )

                // Manual 3D Per-Stem Quick Controls (Selection pills, Height slider, Quick Spots, Swap L/R)
                if (config.mode == StemSpatialMotionMode.MANUAL_CUSTOM) {
                    StemManual3dControlPanel(
                        config = config,
                        selectedStem = selectedStem,
                        onSelectStem = { selectedStem = it },
                        onMoveStem = onMoveStem,
                        onResetAll = onResetManualPositions,
                        onToggleSwapLeftRight = onToggleSwapLeftRight
                    )
                }

                // Orbit Speed Slider (only needed in Auto 8D motion modes)
                if (config.mode != StemSpatialMotionMode.MANUAL_CUSTOM) {
                    SpatialSliderRow(
                        label = "Orbit Speed",
                        valueLabel = String.format("%.2f Hz", config.speedHz),
                        value = config.speedHz,
                        valueRange = 0.04f..0.45f,
                        onValueChange = onSpeedChange
                    )
                }

                // 3D Depth Slider (ITD / ILD / Front-Back / Overhead)
                SpatialSliderRow(
                    label = "3D Depth (L/R • F/B • Overhead)",
                    valueLabel = "${(config.depth * 100).roundToInt()}%",
                    value = config.depth,
                    valueRange = 0.10f..1.0f,
                    onValueChange = onDepthChange
                )

                // Room Ambience / Out-of-Head Externalization Slider
                SpatialSliderRow(
                    label = "IEM Room Space",
                    valueLabel = "${(config.roomAmbience * 100).roundToInt()}%",
                    value = config.roomAmbience,
                    valueRange = 0f..1.0f,
                    onValueChange = onRoomChange
                )
            }
        }
    }
}

@Composable
private fun StemManual3dControlPanel(
    config: StemSpatial8dConfig,
    selectedStem: StemType,
    onSelectStem: (StemType) -> Unit,
    onMoveStem: (StemType, StemSpatialPoint) -> Unit,
    onResetAll: () -> Unit,
    onToggleSwapLeftRight: (Boolean) -> Unit
) {
    val activePoint = config.manualPositionFor(selectedStem)
    val stemAccent = Color(selectedStem.accentHex)
    val quickSpots = remember {
        listOf(
            "Front" to StemSpatialPoint(0f, 0.20f, 0.85f),
            "Left" to StemSpatialPoint(-0.90f, 0.15f, 0f),
            "Right" to StemSpatialPoint(0.90f, 0.15f, 0f),
            "Back" to StemSpatialPoint(0f, 0.15f, -0.85f),
            "Overhead" to StemSpatialPoint(0f, 0.95f, 0.05f),
            "Center" to StemSpatialPoint(0f, 0.10f, 0.15f)
        )
    }

    Surface(
        shape = themeShape(14.dp),
        color = MyPlayerSurface,
        border = BorderStroke(1.dp, MyPlayerCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Manual 3D Position",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MyPlayerTextPrimary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = themeShape(8.dp),
                        color = if (config.swapLeftRight) MyPlayerAccentGreen else MyPlayerSurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (config.swapLeftRight) MyPlayerAccentGreen else MyPlayerCardBorder
                        ),
                        modifier = Modifier.clickable { onToggleSwapLeftRight(!config.swapLeftRight) }
                    ) {
                        Text(
                            text = if (config.swapLeftRight) "L⇄R Swapped" else "Swap L/R",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (config.swapLeftRight) contrastInkFor(MyPlayerAccentGreen) else MyPlayerTextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = themeShape(8.dp),
                        color = MyPlayerSurfaceHigh,
                        border = BorderStroke(1.dp, MyPlayerCardBorder),
                        modifier = Modifier.clickable { onResetAll() }
                    ) {
                        Text(
                            text = "Reset",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MyPlayerTextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 4 Stem Selector Pills showing live direction badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StemType.ORDERED.forEach { stem ->
                    val isSelected = stem == selectedStem
                    val accent = Color(stem.accentHex)
                    val spotBadge = config.manualPositionFor(stem).shortDirectionBadge()
                    Surface(
                        shape = themeShape(10.dp),
                        color = if (isSelected) accent.copy(alpha = 0.22f) else MyPlayerSurfaceHigh,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else MyPlayerCardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectStem(stem) }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(themeCircleOrSquare())
                                        .background(accent)
                                )
                                Text(
                                    text = stem.shortLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSelected) accent else MyPlayerTextPrimary,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = spotBadge,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MyPlayerTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 1-Handed Height (Overhead) Slider for the selected stem
            SpatialSliderRow(
                label = "${selectedStem.label} Height (Overhead)",
                valueLabel = "${(activePoint.y * 100).roundToInt()}%",
                value = activePoint.y,
                valueRange = 0f..1.0f,
                onValueChange = { elev ->
                    onMoveStem(selectedStem, activePoint.copy(y = elev))
                }
            )

            // Quick Snap Spot chips (optional 1-tap presets alongside free finger drag)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickSpots) { (label, targetPoint) ->
                    Surface(
                        shape = themeShape(10.dp),
                        color = MyPlayerSurfaceHigh,
                        border = BorderStroke(1.dp, stemAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable { onMoveStem(selectedStem, targetPoint) }
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MyPlayerTextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MyPlayerTextPrimary
            )
            Text(
                text = valueLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MyPlayerAccentGreen
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MyPlayerAccentGreen,
                activeTrackColor = MyPlayerAccentGreen
            )
        )
    }
}

@Composable
private fun StemProgressCard(
    headline: String,
    detail: String,
    progress: Float,
    onCancel: () -> Unit
) {
    Surface(
        shape = themeShape(16.dp),
        color = MyPlayerSurfaceHigh,
        border = BorderStroke(1.dp, MyPlayerCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(headline, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = MyPlayerTextPrimary)
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = MyPlayerAccentGreen,
                trackColor = MyPlayerCardBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(themeShape(4.dp))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = detail,
                    fontSize = 12.sp,
                    color = MyPlayerTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onCancel,
                    shape = themeShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 12.sp,
                        color = MyPlayerTextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun StemFaderRow(
    stem: StemType,
    mixState: StemMixState,
    onGainChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit
) {
    val accent = Color(stem.accentHex)
    val gain = mixState.gains[stem] ?: 1f
    val isMuted = stem in mixState.muted
    val isSoloed = stem in mixState.soloed

    Surface(
        shape = themeShape(14.dp),
        color = MyPlayerSurfaceHigh,
        border = BorderStroke(1.dp, if (isSoloed) accent else MyPlayerCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(themeCircleOrSquare())
                            .background(accent)
                    )
                    Text(stem.label, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MyPlayerTextPrimary)
                    Text(
                        text = "${(mixState.effectiveGain(stem) * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = themeShape(8.dp),
                        color = MyPlayerSurface,
                        border = BorderStroke(1.dp, MyPlayerCardBorder),
                        modifier = Modifier
                            .size(width = 28.dp, height = 26.dp)
                            .clickable(onClick = onExport)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Export ${stem.label} WAV",
                                tint = MyPlayerTextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Surface(
                        shape = themeShape(8.dp),
                        color = MyPlayerSurface,
                        border = BorderStroke(1.dp, MyPlayerCardBorder),
                        modifier = Modifier
                            .size(width = 28.dp, height = 26.dp)
                            .clickable(onClick = onShare)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share ${stem.label} WAV",
                                tint = MyPlayerTextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    StemToggleChip(
                        label = "M",
                        active = isMuted,
                        activeColor = Color(0xFFE53935),
                        onClick = onToggleMute
                    )
                    StemToggleChip(
                        label = "S",
                        active = isSoloed,
                        activeColor = accent,
                        onClick = onToggleSolo
                    )
                }
            }
            Slider(
                value = gain,
                onValueChange = onGainChange,
                valueRange = 0f..1.5f,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent
                )
            )
        }
    }
}

@Composable
private fun StemToggleChip(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = themeShape(8.dp),
        color = if (active) activeColor else MyPlayerSurface,
        border = BorderStroke(1.dp, if (active) activeColor else MyPlayerCardBorder),
        modifier = Modifier
            .size(width = 32.dp, height = 26.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (active) contrastInkFor(activeColor) else MyPlayerTextSecondary
            )
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
