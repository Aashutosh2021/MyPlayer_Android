package com.myplayer.app.stems.ui

import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import com.myplayer.app.stems.model.SeparatedStemTrack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.myplayer.app.ui.myplayer.MyPlayerAccentGreen
import com.myplayer.app.ui.myplayer.MyPlayerBlack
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

/**
 * Full-screen On-Device AI 4-Stem Studio Screen (`Screen.StemStudio`).
 * Lets the user either:
 * 1. Separate the currently playing track in 1 tap, OR
 * 2. Pick ANY local audio file from storage via Android's document picker,
 * then mix Vocals, Drums, Bass, and Music & BG live with zero drift.
 */
@Composable
fun StemStudioScreen(
    currentTrackId: String?,
    currentTrackTitle: String?,
    currentTrackArtist: String?,
    currentSourceUri: String?,
    onPauseMainPlayer: () -> Unit,
    onBack: () -> Unit,
    viewModel: StemViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isCrimson = ThemeState.isCrimsonTheme

    val pendingPreset = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingStemPreset
    LaunchedEffect(pendingPreset) {
        com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeStemPreset()?.let { preset ->
            viewModel.applyPreset(preset)
        }
    }

    val savedTracks by viewModel.savedTracks.collectAsState()
    var pickedTrackId by remember { mutableStateOf<String?>(null) }
    var pickedTitle by remember { mutableStateOf<String?>(null) }
    var pickedArtist by remember { mutableStateOf<String?>(null) }
    var pickedUri by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<SeparatedStemTrack?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var savedSongsExpanded by remember { mutableStateOf(false) }

    val activeTrackId = pickedTrackId ?: currentTrackId.orEmpty()
    val activeTitle = pickedTitle ?: currentTrackTitle?.takeIf { it.isNotBlank() } ?: "No song selected"
    val activeArtist = pickedArtist ?: currentTrackArtist?.takeIf { it.isNotBlank() } ?: "Pick a local audio file below"
    val activeSourceUri = pickedUri ?: currentSourceUri.orEmpty()

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            var displayName = "Local Audio"
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.takeIf { it.isNotBlank() }?.let { displayName = it.substringBeforeLast('.') }
                    }
                }
            }
            pickedTrackId = "picked_${uri.toString().hashCode()}"
            pickedTitle = displayName
            pickedArtist = "Device Audio"
            pickedUri = uri.toString()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MyPlayerBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MyPlayerTextPrimary
                    )
                }
                Column {
                    Text(
                        text = if (isCrimson) "AI 4-STEM STUDIO" else "AI 4-Stem Studio",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MyPlayerTextPrimary
                    )
                    Text(
                        text = "On-Device • Vocals, Drums, Bass & Music",
                        fontSize = 12.sp,
                        color = MyPlayerTextSecondary
                    )
                }
            }
            if (savedTracks.isNotEmpty()) {
                IconButton(onClick = { showClearAllDialog = true }) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = "Clear All Saved Stems",
                        tint = MyPlayerTextSecondary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Source Song Card + "Pick Audio File" button
            Surface(
                shape = themeShape(20.dp),
                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
                border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (isCrimson) 2.dp else 1.dp, if (isCrimson) CrimsonDayInk else MyPlayerCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassIfActive(borderRadius = 20.dp, shape = themeShape(20.dp), elevation = 12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(themeCircleOrSquare())
                                .background(MyPlayerAccentGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MyPlayerAccentGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTitle,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = MyPlayerTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeArtist,
                                fontSize = 12.sp,
                                color = MyPlayerTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            shape = themeShape(14.dp),
                            border = BorderStroke(1.dp, MyPlayerAccentGreen),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                tint = MyPlayerAccentGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Pick Song File", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)
                        }
                        if (pickedUri != null && !currentSourceUri.isNullOrBlank()) {
                            Button(
                                onClick = {
                                    pickedTrackId = null
                                    pickedTitle = null
                                    pickedArtist = null
                                    pickedUri = null
                                },
                                shape = themeShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MyPlayerSurfaceHigh,
                                    contentColor = MyPlayerTextPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Use Now Playing", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text(
                        text = "Note: Stem separation works only with .mp3 or .m4a audio files.",
                        fontSize = 11.sp,
                        color = MyPlayerTextSecondary
                    )
                }
            }

            // Dedicated Saved Separated Songs Dropdown (1-tap instant load + individual delete)
            if (savedTracks.isNotEmpty()) {
                val selectedSavedTrack = savedTracks.firstOrNull { it.trackId == activeTrackId }
                Surface(
                    shape = themeShape(20.dp),
                    color = MyPlayerSurface,
                    border = BorderStroke(
                        if (isCrimson) 2.dp else 1.dp,
                        if (isCrimson) CrimsonDayInk else MyPlayerCardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { savedSongsExpanded = !savedSongsExpanded }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCrimson) "SAVED SEPARATED SONGS (${savedTracks.size})" else "Saved Separated Songs (${savedTracks.size})",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MyPlayerTextPrimary
                                )
                                Text(
                                    text = when {
                                        selectedSavedTrack != null && !savedSongsExpanded ->
                                            "Loaded: ${selectedSavedTrack.title}"
                                        savedSongsExpanded ->
                                            "Tap any song to load 4 stems • Delete individually"
                                        else ->
                                            "Tap to choose from ${savedTracks.size} saved song${if (savedTracks.size == 1) "" else "s"}"
                                    },
                                    fontSize = 11.sp,
                                    color = if (selectedSavedTrack != null && !savedSongsExpanded) MyPlayerAccentGreen else MyPlayerTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (savedSongsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (savedSongsExpanded) "Collapse saved songs" else "Expand saved songs",
                                tint = MyPlayerTextPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = savedSongsExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                savedTracks.forEach { saved ->
                                    val isSelected = activeTrackId == saved.trackId
                                    val sizeMb = viewModel.trackSizeMb(saved)
                                    val sizeLabel = if (sizeMb >= 1f) String.format("%.1f MB", sizeMb) else "< 1 MB"
                                    Surface(
                                        shape = themeShape(14.dp),
                                        color = if (isSelected) MyPlayerAccentGreen.copy(alpha = 0.16f) else MyPlayerSurfaceHigh,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) MyPlayerAccentGreen else MyPlayerCardBorder
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                pickedTrackId = saved.trackId
                                                pickedTitle = saved.title
                                                pickedArtist = saved.artist.ifBlank { "Saved Stems" }
                                                pickedUri = saved.stemFiles.values.firstOrNull()?.absolutePath
                                                    ?: "saved://${saved.trackId}"
                                                savedSongsExpanded = false
                                                viewModel.loadSavedTrack(saved)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(themeCircleOrSquare())
                                                    .background(MyPlayerAccentGreen.copy(alpha = 0.18f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = MyPlayerAccentGreen,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = saved.title,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MyPlayerTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${saved.artist.ifBlank { "Saved Stems" }} • 4 Stems • $sizeLabel",
                                                    fontSize = 11.sp,
                                                    color = MyPlayerTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { pendingDeleteTrack = saved },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete ${saved.title}",
                                                    tint = Color(0xFFE53935),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeSourceUri.isBlank()) {
                Surface(
                    shape = themeShape(20.dp),
                    color = MyPlayerSurface,
                    border = BorderStroke(1.dp, MyPlayerCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MyPlayerAccentGreen,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "Play any song or tap \"Pick Song File\"",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MyPlayerTextPrimary
                        )
                        Text(
                            text = "Isolate Vocals, Drums, Bass, and Background Music 100% offline on your phone.",
                            fontSize = 12.sp,
                            color = MyPlayerTextSecondary
                        )
                    }
                }
            } else {
                StemMixerBottomSheet(
                    trackId = activeTrackId.ifBlank { "track_${activeSourceUri.hashCode()}" },
                    trackTitle = activeTitle,
                    trackArtist = activeArtist,
                    sourceUri = activeSourceUri,
                    onPauseMainPlayer = onPauseMainPlayer,
                    onDismiss = onBack,
                    viewModel = viewModel
                )
            }

            Spacer(Modifier.height(160.dp))
        }
    }

    pendingDeleteTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTrack = null },
            containerColor = if (ThemeState.isLiquidGlassTheme) Color(0xDC0A140E) else MyPlayerSurface,
            title = {
                Text(
                    text = "Delete Saved Stems?",
                    fontWeight = FontWeight.ExtraBold,
                    color = MyPlayerTextPrimary
                )
            },
            text = {
                Text(
                    text = "Only \"${target.title}\" will be removed from saved separated songs. Your other saved songs will stay untouched.",
                    color = MyPlayerTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSavedTrack(target.trackId)
                        if (pickedTrackId == target.trackId) {
                            pickedTrackId = null
                            pickedTitle = null
                            pickedArtist = null
                            pickedUri = null
                        }
                        pendingDeleteTrack = null
                    }
                ) {
                    Text("Delete", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTrack = null }) {
                    Text("Cancel", color = MyPlayerTextSecondary)
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = if (ThemeState.isLiquidGlassTheme) Color(0xDC0A140E) else MyPlayerSurface,
            title = {
                Text(
                    text = "Clear All Saved Stems?",
                    fontWeight = FontWeight.ExtraBold,
                    color = MyPlayerTextPrimary
                )
            },
            text = {
                Text(
                    text = "This will delete all ${savedTracks.size} saved separated songs. To remove just one song, use the delete icon next to it.",
                    color = MyPlayerTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearCache()
                        pickedTrackId = null
                        pickedTitle = null
                        pickedArtist = null
                        pickedUri = null
                        showClearAllDialog = false
                    }
                ) {
                    Text("Delete All", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", color = MyPlayerTextSecondary)
                }
            }
        )
    }
}
