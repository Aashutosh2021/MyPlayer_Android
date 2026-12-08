package com.myplayer.app.stems.ui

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

    var pickedTrackId by remember { mutableStateOf<String?>(null) }
    var pickedTitle by remember { mutableStateOf<String?>(null) }
    var pickedArtist by remember { mutableStateOf<String?>(null) }
    var pickedUri by remember { mutableStateOf<String?>(null) }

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
            IconButton(onClick = { viewModel.clearCache() }) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = "Clear Stem Cache",
                    tint = MyPlayerTextSecondary
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Source Song Card + "Pick Audio File" button
            Surface(
                shape = themeShape(20.dp),
                color = MyPlayerSurface,
                border = BorderStroke(if (isCrimson) 2.dp else 1.dp, if (isCrimson) CrimsonDayInk else MyPlayerCardBorder),
                modifier = Modifier.fillMaxWidth()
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
}
