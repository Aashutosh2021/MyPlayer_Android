package com.myplayer.app.ui.screens.library

import android.widget.Toast
import androidx.compose.material.icons.filled.SkipNext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myplayer.app.data.local.entity.PlayedSongHistoryEntity
import com.myplayer.app.data.local.entity.PlaylistEntity
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.repository.PlayableSong
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.myplayer.app.R
import com.myplayer.app.ui.common.AlbumArtImage
import com.myplayer.app.ui.opentune.OpenTuneReplayDialog
import com.myplayer.app.ui.theme.*
import com.myplayer.app.ui.myplayer.*
import java.util.Calendar
import java.util.concurrent.TimeUnit

private var hasAutoRequestedAudioPermInSession = false

private enum class LibrarySubPage(val title: String) {
    LIKED("Liked"),
    DOWNLOADS("Downloads"),
    LOCAL("On this phone"),
    PLAYLISTS("Playlists"),
    HISTORY("History")
}

@Composable
fun LibraryScreen(
    onPlaylistClick: (Long) -> Unit,
    onPlaySong: (List<PlayableSong>, Int) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    myplayerState: MyPlayerUiStateHolder? = null,
    onOpenCustomizeStyles: () -> Unit = {},
    onOpenAudioLab: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onNavigateToSyncPlay: () -> Unit = {},
    onNavigateToDualBud: () -> Unit = {},
    bottomPadding: Dp = 100.dp,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val studioSnap = StudioRuntimeBridge.snapshot
    val topLimit = studioSnap.topSize.coerceIn(10, 500)
    val hiddenSongIds = studioSnap.hiddenSongIds
    val blockedArtists = studioSnap.blockedArtists
    val hideExplicit = studioSnap.hideExplicit
    val hideVideoSongs = studioSnap.hideVideoSongs
    val hideYoutubeShorts = studioSnap.hideYoutubeShorts

    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistStats by viewModel.playlistStats.collectAsStateWithLifecycle()
    val playlistBatchStatus by viewModel.playlistBatchStatus.collectAsStateWithLifecycle()
    val rawDownloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val rawLocalSongs by viewModel.localSongs.collectAsStateWithLifecycle()
    val isScanningLocal by viewModel.isScanningLocal.collectAsStateWithLifecycle()
    val rawFavoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val rawRecentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val rawMostPlayedEntities by viewModel.mostPlayedEntities.collectAsStateWithLifecycle()
    val rawLikedSongEntities by viewModel.likedSongEntities.collectAsStateWithLifecycle()
    val rawDownloadedSongEntities by viewModel.downloadedSongEntities.collectAsStateWithLifecycle()

    val downloadedSongs = remember(rawDownloadedSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawDownloadedSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.id,
                artist = s.artist,
                durationSec = if (s.durationMs > 0L) (s.durationMs / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val localSongs = remember(rawLocalSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawLocalSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.id,
                artist = s.artist,
                durationSec = if (s.durationMs > 0L) (s.durationMs / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val favoriteSongs = remember(rawFavoriteSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawFavoriteSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.id,
                artist = s.artist,
                durationSec = if (s.durationMs > 0L) (s.durationMs / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val recentHistory = remember(rawRecentHistory, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawRecentHistory.filter { h ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = h.id,
                artist = h.artist,
                durationSec = if (h.durationMs > 0L) (h.durationMs / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val mostPlayedEntities = remember(rawMostPlayedEntities, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts, topLimit) {
        rawMostPlayedEntities.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }.take(topLimit)
    }
    val likedSongEntities = remember(rawLikedSongEntities, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawLikedSongEntities.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val downloadedSongEntities = remember(rawDownloadedSongEntities, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawDownloadedSongEntities.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val isSpotifyConnected by viewModel.spotifyManager.isLoggedIn.collectAsStateWithLifecycle()
    val isYouTubeConnected by viewModel.youtubeManager.isLoggedIn.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    val localFolderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val folderName = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, uri)?.name ?: "Local Music"
            viewModel.addLocalFolder(uri.toString(), folderName)
        }
    }

    val audioPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.rescanLocalSongs()
        } else {
            Toast.makeText(
                context,
                "Audio permission is required to scan local music on this phone",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasAutoRequestedAudioPermInSession) {
            val perm = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                android.Manifest.permission.READ_MEDIA_AUDIO
            } else {
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            }
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                perm
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            hasAutoRequestedAudioPermInSession = true
            if (!granted) {
                audioPermLauncher.launch(perm)
            }
        }
    }

    var selectedSection by rememberSaveable { mutableStateOf<LibrarySubPage?>(null) }
    var selectedPlaylistSourceFilter by rememberSaveable { mutableStateOf("ALL") }
    var sortAscending by rememberSaveable { mutableStateOf(true) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showReplayDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var songToAddToPlaylist by remember { mutableStateOf<PlayableSong?>(null) }
    var songToRemoveDownload by remember { mutableStateOf<PlayableSong?>(null) }

    val pendingLibrarySection = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingLibrarySection
    LaunchedEffect(pendingLibrarySection) {
        when (com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeLibrarySection()) {
            "LIKED" -> selectedSection = LibrarySubPage.LIKED
            "DOWNLOADS" -> selectedSection = LibrarySubPage.DOWNLOADS
            "LOCAL" -> selectedSection = LibrarySubPage.LOCAL
            "PLAYLISTS" -> selectedSection = LibrarySubPage.PLAYLISTS
            "HISTORY" -> selectedSection = LibrarySubPage.HISTORY
            "REPLAY" -> showReplayDialog = true
        }
    }

    BackHandler(enabled = selectedSection != null) {
        selectedSection = null
    }

    // Playlist rename flow (grid-level "Rename" action): target playlist + name buffer
    var playlistToRename by remember { mutableStateOf<PlaylistEntity?>(null) }
    var renameInput by remember { mutableStateOf("") }

    if (showReplayDialog) {
        OpenTuneReplayDialog(
            mostPlayed = mostPlayedEntities,
            favoriteSongs = likedSongEntities,
            downloadedSongs = downloadedSongEntities,
            recentHistory = recentHistory,
            onPlaySong = { entity ->
                showReplayDialog = false
                val playable = if (entity.path.startsWith("online://") ||
                    (entity.videoId != null && entity.path == entity.videoId)
                ) {
                    PlayableSong.Online(
                        id = entity.videoId ?: entity.id,
                        title = entity.title,
                        artist = entity.artist,
                        durationMs = entity.duration,
                        thumbnailUrl = entity.albumArt
                    )
                } else {
                    PlayableSong.Local(entity)
                }
                onPlaySong(listOf(playable), 0)
            },
            onDismiss = { showReplayDialog = false }
        )
    }

    songToRemoveDownload?.let { song ->
        AlertDialog(
            onDismissRequest = { songToRemoveDownload = null },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.primary,
            textContentColor = MaterialTheme.colorScheme.secondary,
            title = { Text("Remove Download?", fontWeight = FontWeight.Bold) },
            text = { Text("This will remove the downloaded audio file from your device storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDownload(song.id)
                        songToRemoveDownload = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { songToRemoveDownload = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
                ) { Text("Cancel") }
            }
        )
    }

    val importStatusMessage by viewModel.importStatusMessage.collectAsStateWithLifecycle()
    importStatusMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearImportStatusMessage() },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.primary,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Playlist Import", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearImportStatusMessage() }) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        val trimmedInput = newPlaylistName.trim()
        val isSpotifyInput = trimmedInput.contains("spotify.com") ||
            trimmedInput.contains("spotify:playlist") ||
            (trimmedInput.length == 22 && !trimmedInput.contains(" "))
        val isYouTubeInput = trimmedInput.contains("youtube.com") ||
            trimmedInput.contains("youtu.be") ||
            trimmedInput.contains("list=") ||
            trimmedInput.startsWith("PL") ||
            trimmedInput.startsWith("VLPL") ||
            trimmedInput.startsWith("OLAK5uy_")

        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false; newPlaylistName = "" },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.primary,
            textContentColor = MaterialTheme.colorScheme.secondary,
            title = {
                Text(
                    when {
                        isYouTubeInput -> "Import YouTube Playlist"
                        isSpotifyInput -> "Import Spotify Playlist"
                        else -> "Create or Import Playlist"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Playlist name, YouTube link, or Spotify link") },
                        placeholder = { Text("e.g. Gym Mix or https://music.youtube.com/playlist?list=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            focusedLabelColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            unfocusedLabelColor = MaterialTheme.colorScheme.secondary,
                            cursorColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Text(
                        text = "Tip: Paste any YouTube Music, YouTube, or Spotify playlist URL to import all tracks into MyPlayer!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (trimmedInput.isNotBlank()) {
                            when {
                                isYouTubeInput -> viewModel.importYouTubePlaylist(trimmedInput)
                                isSpotifyInput -> viewModel.importSpotifyPlaylist(trimmedInput)
                                else -> viewModel.createPlaylist(trimmedInput)
                            }
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        if (isYouTubeInput || isSpotifyInput) "Import" else "Create",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreatePlaylistDialog = false; newPlaylistName = "" },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
                ) { Text("Cancel") }
            }
        )
    }

    playlistToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistToRename = null; renameInput = "" },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.primary,
            textContentColor = MaterialTheme.colorScheme.secondary,
            title = { Text("Rename Playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        unfocusedLabelColor = MaterialTheme.colorScheme.secondary,
                        cursorColor = MaterialTheme.colorScheme.primary
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newName = renameInput.trim()
                        if (newName.isNotBlank()) {
                            viewModel.renamePlaylist(target.id, newName)
                            renameInput = ""
                            playlistToRename = null
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) { Text("Rename", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { playlistToRename = null; renameInput = "" },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
                ) { Text("Cancel") }
            }
        )
    }

    songToAddToPlaylist?.let { song ->
        AlertDialog(
            onDismissRequest = { songToAddToPlaylist = null },
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.primary,
            textContentColor = MaterialTheme.colorScheme.secondary,
            title = { Text("Add to Playlist", fontWeight = FontWeight.Bold) },
            text = {
                if (playlists.isEmpty()) {
                    Text("No playlists available. Create one first.")
                } else {
                    val orderedForAdd = remember(playlists) {
                        playlists.sortedWith(
                            compareBy<PlaylistEntity> {
                                when (it.source) {
                                    PlaylistEntity.SOURCE_MANUAL -> 0
                                    PlaylistEntity.SOURCE_YOUTUBE -> 1
                                    PlaylistEntity.SOURCE_SPOTIFY -> 2
                                    else -> 3
                                }
                            }.thenByDescending { it.createdAt }
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(orderedForAdd.size, key = { orderedForAdd[it].id }) { idx ->
                            val playlist = orderedForAdd[idx]
                            val sourceTag = when (playlist.source) {
                                PlaylistEntity.SOURCE_YOUTUBE -> "YouTube Playlist"
                                PlaylistEntity.SOURCE_SPOTIFY -> "Spotify Playlist"
                                else -> "Normal Playlist"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        viewModel.addSongToPlaylist(playlist.id, song)
                                        songToAddToPlaylist = null
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (playlist.source) {
                                        PlaylistEntity.SOURCE_YOUTUBE -> Icons.Filled.PlayCircleFilled
                                        PlaylistEntity.SOURCE_SPOTIFY -> Icons.Filled.GraphicEq
                                        else -> Icons.AutoMirrored.Filled.QueueMusic
                                    },
                                    contentDescription = null,
                                    tint = when (playlist.source) {
                                        PlaylistEntity.SOURCE_YOUTUBE -> Color(0xFFFF0033)
                                        PlaylistEntity.SOURCE_SPOTIFY -> Color(0xFF1DB954)
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = sourceTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { songToAddToPlaylist = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) { Text("Close") }
            }
        )
    }

    val activeSubPage = selectedSection
    if (activeSubPage != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedSection = null }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = activeSubPage.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeSubPage == LibrarySubPage.LOCAL) {
                        OutlinedButton(
                            onClick = { localFolderLauncher.launch(null) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Folder", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                val perm = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    android.Manifest.permission.READ_MEDIA_AUDIO
                                } else {
                                    android.Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                audioPermLauncher.launch(perm)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isScanningLocal) "Scanning" else "Scan", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(onClick = { sortAscending = !sortAscending }) {
                        Icon(Icons.Filled.SwapVert, contentDescription = "Sort", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { showCreatePlaylistDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "New Playlist", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            when (activeSubPage) {
                LibrarySubPage.LIKED -> HybridSongsTab(
                    songs = remember(favoriteSongs, sortAscending) {
                        if (sortAscending) favoriteSongs.sortedBy { it.title.lowercase() }
                        else favoriteSongs.sortedByDescending { it.title.lowercase() }
                    },
                    onPlaySong = onPlaySong,
                    onPlayNext = {
                        viewModel.playNext(it)
                        Toast.makeText(context, "Playing next: ${it.title}", Toast.LENGTH_SHORT).show()
                    },
                    onAddToQueue = {
                        viewModel.addToQueue(it)
                        Toast.makeText(context, "Added to queue: ${it.title}", Toast.LENGTH_SHORT).show()
                    },
                    onAddToPlaylist = { songToAddToPlaylist = it },
                    onRemoveDownload = { songToRemoveDownload = it },
                    onExportFile = { song, fmt -> viewModel.exportSongAsFile(song, fmt) },
                    bottomPadding = bottomPadding
                )
                LibrarySubPage.DOWNLOADS -> HybridSongsTab(
                    songs = remember(downloadedSongs, sortAscending) {
                        if (sortAscending) downloadedSongs.sortedBy { it.title.lowercase() }
                        else downloadedSongs.sortedByDescending { it.title.lowercase() }
                    },
                    onPlaySong = onPlaySong,
                    onPlayNext = {
                        viewModel.playNext(it)
                        Toast.makeText(context, "Playing next: ${it.title}", Toast.LENGTH_SHORT).show()
                    },
                    onAddToQueue = {
                        viewModel.addToQueue(it)
                        Toast.makeText(context, "Added to queue: ${it.title}", Toast.LENGTH_SHORT).show()
                    },
                    onAddToPlaylist = { songToAddToPlaylist = it },
                    onRemoveDownload = { songToRemoveDownload = it },
                    onExportFile = { song, fmt -> viewModel.exportSongAsFile(song, fmt) },
                    bottomPadding = bottomPadding
                )
                LibrarySubPage.LOCAL -> HybridSongsTab(
                    songs = remember(localSongs, sortAscending) {
                        if (sortAscending) localSongs.sortedBy { it.title.lowercase() }
                        else localSongs.sortedByDescending { it.title.lowercase() }
                    },
                    onPlaySong = onPlaySong,
                    onPlayNext = {
                        viewModel.playNext(it)
                        Toast.makeText(context, "Playing next: ${it.title}", Toast.LENGTH_SHORT).show()
                    },
                    onAddToQueue = {
                        viewModel.addToQueue(it)
                        Toast.makeText(context, "Added to queue: ${it.title}", Toast.LENGTH_SHORT).show()
                    },
                    onAddToPlaylist = { songToAddToPlaylist = it },
                    onRemoveDownload = { songToRemoveDownload = it },
                    onExportFile = { song, fmt -> viewModel.exportSongAsFile(song, fmt) },
                    isLocalTab = true,
                    onSelectLocalFolder = { localFolderLauncher.launch(null) },
                    onScanDeviceAudio = {
                        val perm = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            android.Manifest.permission.READ_MEDIA_AUDIO
                        } else {
                            android.Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        audioPermLauncher.launch(perm)
                    },
                    bottomPadding = bottomPadding
                )
                LibrarySubPage.PLAYLISTS -> PlaylistsTab(
                    playlists = remember(playlists, sortAscending) {
                        if (sortAscending) playlists.sortedByDescending { it.createdAt }
                        else playlists.sortedBy { it.createdAt }
                    },
                    selectedSourceFilter = selectedPlaylistSourceFilter,
                    onSelectSourceFilter = { selectedPlaylistSourceFilter = it },
                    favoriteSongs = favoriteSongs,
                    playlistStats = playlistStats,
                    playlistBatchStatus = playlistBatchStatus,
                    onTogglePlaylistDownload = viewModel::togglePlaylistDownload,
                    onPlayFavoriteSongs = { onPlaySong(favoriteSongs, 0) },
                    onCreatePlaylist = { showCreatePlaylistDialog = true },
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onRenamePlaylist = { playlist ->
                        playlistToRename = playlist
                        renameInput = playlist.name
                    },
                    onPlaylistClick = onPlaylistClick,
                    bottomPadding = bottomPadding
                )
                LibrarySubPage.HISTORY -> ListeningHistorySubPage(
                    history = remember(recentHistory, sortAscending) {
                        if (sortAscending) recentHistory.sortedByDescending { it.playedAt }
                        else recentHistory.sortedBy { it.playedAt }
                    },
                    downloadedSongs = downloadedSongEntities,
                    onPlaySong = onPlaySong,
                    bottomPadding = bottomPadding
                )
            }
        }
        return
    }

    val badgeContainerColor = if (ThemeState.isDarkMode) Color(0xFFD6B966) else MaterialTheme.colorScheme.primaryContainer
    val badgeIconTint = if (ThemeState.isDarkMode) Color(0xFF1F1B10) else MaterialTheme.colorScheme.onPrimaryContainer
    val tileSurfaceColor = if (ThemeState.isDarkMode) Color(0xFF1B1A1E) else MaterialTheme.colorScheme.surfaceContainer

    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding + 28.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // ── OpenTune Library PageHeader ─────────────────────────────────────
        item(key = "opentune_library_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Library",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .height(50.dp)
                        .liquidGlassPill(shape = CircleShape)
                        .clip(CircleShape)
                        .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(
                            if (ThemeState.isLiquidGlassTheme) Modifier
                            else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape)
                        )
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedSection = LibrarySubPage.HISTORY }) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Listening history",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // ── "YOUR LISTENING EXPERIENCE" Horizontal Cards ────────────────────
        if (studioSnap.showMostStatsPlaylists) {
            item(key = "opentune_replay_cards") {
                OpenTuneLibraryExperienceCards(
                    userName = userName,
                    recentHistory = recentHistory,
                    mostPlayed = mostPlayedEntities,
                    favoriteSongs = likedSongEntities,
                    onClick = { showReplayDialog = true },
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }

        // ── 2-Column Shortcut Pill Grid + Spotify Row ───────────────────────
        item(key = "opentune_shortcuts_grid") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isCrimson = ThemeState.isCrimsonTheme
                val s0 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(0) else null
                val s1 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(1) else null
                val s2 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(2) else null
                val s3 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(3) else null
                val s4 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(4) else null
                val s5 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(5) else null
                val s6 = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(6) else null

                data class ShortcutSpec(
                    val icon: ImageVector,
                    val title: String,
                    val subtitle: String,
                    val block: com.myplayer.app.ui.theme.PosterBlockPalette?,
                    val onClick: () -> Unit
                )

                val cachedCount = remember(recentHistory) {
                    recentHistory.count { it.isOnline }
                }
                val visibleShortcuts = remember(
                    studioSnap.showLikedPlaylist,
                    studioSnap.showDownloadedPlaylist,
                    studioSnap.showUploadedPlaylist,
                    studioSnap.showTopPlaylist,
                    studioSnap.showCachedPlaylist,
                    studioSnap.showMostStatsPlaylists,
                    favoriteSongs.size,
                    downloadedSongs.size,
                    localSongs.size,
                    topLimit,
                    cachedCount,
                    recentHistory.size,
                    s0, s1, s2, s3, s4, s5, s6,
                    onNavigateToDualBud,
                    onOpenAudioLab,
                    onNavigateToSyncPlay
                ) {
                    buildList {
                        if (studioSnap.showLikedPlaylist) {
                            add(ShortcutSpec(Icons.Filled.Favorite, "Liked", "${favoriteSongs.size} songs", s0) { selectedSection = LibrarySubPage.LIKED })
                        }
                        if (studioSnap.showDownloadedPlaylist) {
                            add(ShortcutSpec(Icons.Filled.Download, "Downloads", if (downloadedSongs.isEmpty()) "Offline songs" else "${downloadedSongs.size} songs", s1) { selectedSection = LibrarySubPage.DOWNLOADS })
                        }
                        if (studioSnap.showUploadedPlaylist) {
                            add(ShortcutSpec(Icons.Filled.LibraryMusic, "On this phone", if (localSongs.isEmpty()) "Local files" else "${localSongs.size} files", s2) { selectedSection = LibrarySubPage.LOCAL })
                        }
                        if (studioSnap.showTopPlaylist) {
                            add(ShortcutSpec(Icons.Filled.History, "Replay", "Top $topLimit songs", s3) { showReplayDialog = true })
                        }
                        if (studioSnap.showCachedPlaylist) {
                            add(ShortcutSpec(Icons.Filled.CloudDone, "Cached", if (cachedCount == 0) "Stream history" else "$cachedCount cached", s4) { selectedSection = LibrarySubPage.HISTORY })
                        }
                        add(ShortcutSpec(Icons.Filled.Headphones, "DualBud", "Split L/R audio", s4, onNavigateToDualBud))
                        add(ShortcutSpec(Icons.Filled.Tune, "Audio Lab", "15-band EQ & FX", s5, onOpenAudioLab))
                        add(ShortcutSpec(Icons.Filled.Groups, "Listen together", "Rooms with friends, in sync", s6, onNavigateToSyncPlay))
                        if (studioSnap.showMostStatsPlaylists) {
                            add(ShortcutSpec(Icons.Filled.Schedule, "History", if (recentHistory.isEmpty()) "Recently played" else "${recentHistory.size} played", s3) { selectedSection = LibrarySubPage.HISTORY })
                        }
                    }
                }

                visibleShortcuts.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { spec ->
                            OpenTuneLibraryShortcut(
                                icon = spec.icon,
                                title = spec.title,
                                subtitle = spec.subtitle,
                                badgeColor = spec.block?.badgeBg ?: badgeContainerColor,
                                badgeTint = spec.block?.badgeFg ?: badgeIconTint,
                                cardColor = spec.block?.bg ?: tileSurfaceColor,
                                titleColor = spec.block?.fg ?: MaterialTheme.colorScheme.onSurface,
                                subtitleColor = spec.block?.mutedFg ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                borderColor = spec.block?.border,
                                onClick = spec.onClick,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Spotify Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassIfActive(borderRadius = 20.dp, tintColor = Color(0x460B150E))
                        .clip(RoundedCornerShape(20.dp))
                        .bouncyPopClick { showCreatePlaylistDialog = true }
                        .padding(horizontal = if (ThemeState.isLiquidGlassTheme) 12.dp else 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1DB954)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = "Spotify",
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp)
                    ) {
                        Text(
                            text = "Spotify",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isSpotifyConnected) "Connected • Import from link" else "Connect or import",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ── Separated Playlists: Normal, YouTube & Spotify ──────────────────
        val normalPlaylists = playlists.filter { it.source == PlaylistEntity.SOURCE_MANUAL }
        val youtubePlaylists = playlists.filter { it.source == PlaylistEntity.SOURCE_YOUTUBE }
        val spotifyPlaylists = playlists.filter { it.source == PlaylistEntity.SOURCE_SPOTIFY }

        // 1. Normal Playlists (Manually created by user — ALWAYS visible, never buried by imports)
        item(key = "opentune_normal_playlists_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Normal Playlists",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (normalPlaylists.isNotEmpty()) {
                        Text(
                            text = "(${normalPlaylists.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = {
                        selectedPlaylistSourceFilter = if (normalPlaylists.isNotEmpty()) PlaylistEntity.SOURCE_MANUAL else "ALL"
                        selectedSection = LibrarySubPage.PLAYLISTS
                    }
                ) {
                    Text(
                        text = "Show all",
                        fontWeight = FontWeight.SemiBold,
                        color = if (ThemeState.isDarkMode) Color(0xFFD6B966) else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item(key = "opentune_normal_playlist_tiles") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                item(key = "tile_new") {
                    OpenTunePlaylistTile(
                        title = "New playlist",
                        subtitle = "Create manually",
                        cardColor = tileSurfaceColor,
                        onClick = { showCreatePlaylistDialog = true }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
                if (studioSnap.showLikedPlaylist) {
                    item(key = "tile_liked") {
                        OpenTunePlaylistTile(
                            title = "Liked Music",
                            subtitle = "Auto playlist · ${favoriteSongs.size} songs",
                            background = Brush.verticalGradient(listOf(Color(0xFF8C6AF0), Color(0xFFF95AAE))),
                            cardColor = tileSurfaceColor,
                            onClick = { selectedSection = LibrarySubPage.LIKED }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }
                }
                items(normalPlaylists, key = { "pl_normal_${it.id}" }) { playlist ->
                    val stats = playlistStats[playlist.id]
                    val countText = stats?.let { "${it.totalCount} songs" } ?: "Playlist"
                    OpenTunePlaylistTile(
                        title = playlist.name,
                        subtitle = "Normal · $countText",
                        cardColor = tileSurfaceColor,
                        onClick = { onPlaylistClick(playlist.id) }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
            }
        }

        // 2. YouTube Playlists Section
        if (youtubePlaylists.isNotEmpty() || isYouTubeConnected) {
            item(key = "opentune_youtube_playlists_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF0033)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "YouTube Playlists",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (youtubePlaylists.isNotEmpty()) {
                            Text(
                                text = "(${youtubePlaylists.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            selectedPlaylistSourceFilter = PlaylistEntity.SOURCE_YOUTUBE
                            selectedSection = LibrarySubPage.PLAYLISTS
                        }
                    ) {
                        Text(
                            text = "Show all",
                            fontWeight = FontWeight.SemiBold,
                            color = if (ThemeState.isDarkMode) Color(0xFFD6B966) else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item(key = "opentune_youtube_playlist_tiles") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    item(key = "tile_import_youtube") {
                        OpenTunePlaylistTile(
                            title = "Import YouTube",
                            subtitle = "From YTM link",
                            cardColor = tileSurfaceColor,
                            onClick = { showCreatePlaylistDialog = true }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF0033)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    items(youtubePlaylists, key = { "pl_yt_${it.id}" }) { playlist ->
                        val stats = playlistStats[playlist.id]
                        val countText = stats?.let { "${it.totalCount} songs" } ?: "YouTube Music"
                        OpenTunePlaylistTile(
                            title = playlist.name,
                            subtitle = "YouTube · $countText",
                            cardColor = tileSurfaceColor,
                            onClick = { onPlaylistClick(playlist.id) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0x26FF0033)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayCircleFilled,
                                    contentDescription = null,
                                    tint = Color(0xFFFF0033),
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Spotify Playlists Section
        if (spotifyPlaylists.isNotEmpty() || isSpotifyConnected) {
            item(key = "opentune_spotify_playlists_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1DB954)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "Spotify Playlists",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (spotifyPlaylists.isNotEmpty()) {
                            Text(
                                text = "(${spotifyPlaylists.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            selectedPlaylistSourceFilter = PlaylistEntity.SOURCE_SPOTIFY
                            selectedSection = LibrarySubPage.PLAYLISTS
                        }
                    ) {
                        Text(
                            text = "Show all",
                            fontWeight = FontWeight.SemiBold,
                            color = if (ThemeState.isDarkMode) Color(0xFFD6B966) else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item(key = "opentune_spotify_playlist_tiles") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    item(key = "tile_import_spotify") {
                        OpenTunePlaylistTile(
                            title = "Import Spotify",
                            subtitle = "From playlist link",
                            cardColor = tileSurfaceColor,
                            onClick = { showCreatePlaylistDialog = true }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1DB954)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    items(spotifyPlaylists, key = { "pl_sp_${it.id}" }) { playlist ->
                        val stats = playlistStats[playlist.id]
                        val countText = stats?.let { "${it.totalCount} songs" } ?: "Spotify"
                        OpenTunePlaylistTile(
                            title = playlist.name,
                            subtitle = "Spotify · $countText",
                            cardColor = tileSurfaceColor,
                            onClick = { onPlaylistClick(playlist.id) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0x261DB954)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = Color(0xFF1DB954),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenTuneLibraryExperienceCards(
    userName: String,
    recentHistory: List<PlayedSongHistoryEntity>,
    mostPlayed: List<SongEntity>,
    favoriteSongs: List<SongEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val calendar = remember { Calendar.getInstance() }
    val year = calendar.get(Calendar.YEAR)
    val firstPlayedAt = remember(recentHistory, mostPlayed) {
        recentHistory.minOfOrNull { it.playedAt } ?: System.currentTimeMillis()
    }
    val memberSince = remember(firstPlayedAt) {
        val c = Calendar.getInstance().apply { timeInMillis = firstPlayedAt }
        "%02d/%02d".format(c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR) % 100)
    }
    val totalPlays = recentHistory.size.coerceAtLeast(mostPlayed.size)
    val totalMinutes = remember(recentHistory, mostPlayed) {
        val histMs = recentHistory.sumOf { it.durationMs.coerceAtLeast(0L) }
        val localMs = mostPlayed.sumOf { it.duration.coerceAtLeast(0L) }
        TimeUnit.MILLISECONDS.toMinutes(maxOf(histMs, localMs))
    }
    val topSong = recentHistory.firstOrNull()?.let { it.title to it.artist }
        ?: mostPlayed.firstOrNull()?.let { it.title to it.artist }
        ?: favoriteSongs.firstOrNull()?.let { it.title to it.artist }
    val topArtist = remember(recentHistory, mostPlayed, favoriteSongs) {
        recentHistory.groupBy { it.artist.ifBlank { "Unknown Artist" } }
            .maxByOrNull { it.value.size }
            ?.let { it.key to "${it.value.size} plays" }
            ?: mostPlayed.firstOrNull()?.let { it.artist.ifBlank { "Unknown Artist" } to "Top Artist" }
    }
    val topAlbum = remember(mostPlayed, favoriteSongs) {
        (mostPlayed + favoriteSongs).firstOrNull { it.album.isNotBlank() }?.let { it.album to it.artist }
    }

    data class ExpCardData(
        val value: String,
        val label: String,
        val detail: String,
        val top: Color,
        val bottom: Color
    )

    val cards = remember(totalMinutes, totalPlays, year, topSong, topArtist, topAlbum) {
        buildList {
            add(
                ExpCardData(
                    value = "$totalMinutes",
                    label = "MINUTES LISTENED",
                    detail = "${if (totalPlays == 1) "1 Play" else "$totalPlays Plays"} · $year",
                    top = Color(0xFF5E1C5C),
                    bottom = Color(0xFF2E1030)
                )
            )
            topSong?.let { (title, artist) ->
                add(
                    ExpCardData(
                        value = title,
                        label = "TOP SONG",
                        detail = artist.ifBlank { "MyPlayer Library" },
                        top = Color(0xFF6B2466),
                        bottom = Color(0xFF321234)
                    )
                )
            }
            topArtist?.let { (artist, playsLabel) ->
                add(
                    ExpCardData(
                        value = artist,
                        label = "TOP ARTIST",
                        detail = playsLabel,
                        top = Color(0xFF2F4B49),
                        bottom = Color(0xFF17221F)
                    )
                )
            }
            topAlbum?.let { (album, artist) ->
                add(
                    ExpCardData(
                        value = album,
                        label = "TOP ALBUM",
                        detail = artist.ifBlank { "Collection" },
                        top = Color(0xFF15558A),
                        bottom = Color(0xFF0B2A47)
                    )
                )
            }
        }
    }

    val isCrimson = ThemeState.isCrimsonTheme
    val expBlockIndices = remember { listOf(0, 1, 2, 5) } // Crimson, Gold, Deep Teal, Royal Blue
    val listState = rememberLazyListState()
    val lift = remember { Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 18f) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cardWidth = (maxWidth - 56.dp).coerceAtMost(420.dp)
        LazyRow(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(listState),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(cards) { idx, face ->
                val block = if (isCrimson) {
                    com.myplayer.app.ui.theme.crimsonPosterBlock(expBlockIndices[idx % expBlockIndices.size])
                } else null
                val fg = block?.fg ?: Color.White
                val mutedFg = block?.mutedFg ?: Color.White.copy(alpha = 0.78f)
                val bgBrush = if (block != null) {
                    Brush.linearGradient(listOf(block.bg, block.bg.copy(alpha = 0.92f)))
                } else {
                    Brush.linearGradient(listOf(face.top, face.bottom))
                }
                val cardShape = com.myplayer.app.ui.theme.themeShape(28.dp)
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(198.dp)
                        .brutalistShadow(offsetX = 5.dp, offsetY = 5.dp)
                        .clip(cardShape)
                        .background(bgBrush)
                        .then(
                            if (block != null) Modifier.border(BorderStroke(2.5.dp, block.border), cardShape)
                            else Modifier
                        )
                        .bouncyPopClick(onClick = onClick)
                        .padding(horizontal = 22.dp, vertical = 18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "YOUR LISTENING EXPERIENCE",
                            modifier = Modifier.weight(1f),
                            color = mutedFg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = face.value,
                        color = fg,
                        style = TextStyle(
                            fontSize = if (face.value.length > 14) 26.sp else 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 32.sp,
                            shadow = if (block != null && !ThemeState.isDarkMode && idx == 1) null else lift
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = face.label,
                        color = mutedFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = userName.uppercase(),
                                color = fg,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = face.detail,
                                color = mutedFg,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "MEMBER SINCE",
                                color = mutedFg,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = memberSince,
                                color = fg,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenTuneLibraryShortcut(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeColor: Color,
    badgeTint: Color,
    cardColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color? = null
) {
    val isCrimsonTile = ThemeState.isCrimsonTheme
    val isLiquidGlassTile = ThemeState.isLiquidGlassTheme
    val tileShape = com.myplayer.app.ui.theme.themeShape(20.dp)
    val badgeShape = com.myplayer.app.ui.theme.themeShape(13.dp)
    Row(
        modifier = modifier
            .height(72.dp)
            .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
            .liquidGlassIfActive(borderRadius = 20.dp, shape = tileShape)
            .clip(tileShape)
            .background(if (isLiquidGlassTile) Color.Transparent else cardColor)
            .then(
                if (!isLiquidGlassTile && borderColor != null) Modifier.border(BorderStroke(if (isCrimsonTile) 2.dp else 1.5.dp, borderColor), tileShape)
                else Modifier
            )
            .bouncyPopClick(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(badgeShape)
                .background(badgeColor)
                .then(if (isCrimsonTile) Modifier.border(BorderStroke(1.5.dp, com.myplayer.app.ui.theme.CrimsonDayInk), badgeShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpenTunePlaylistTile(
    title: String,
    subtitle: String,
    cardColor: Color,
    background: Brush? = null,
    onClick: () -> Unit,
    art: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .width(164.dp)
            .clip(RoundedCornerShape(20.dp))
            .bouncyPopClick(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(
                    if (background == null) Modifier.liquidGlassIfActive(borderRadius = 20.dp)
                    else Modifier
                )
                .clip(RoundedCornerShape(20.dp))
                .then(
                    when {
                        background != null -> Modifier.background(background)
                        ThemeState.isLiquidGlassTheme -> Modifier
                        else -> Modifier.background(cardColor)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            art()
        }
        Text(
            text = title,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            modifier = Modifier.padding(horizontal = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ListeningHistorySubPage(
    history: List<PlayedSongHistoryEntity>,
    downloadedSongs: List<SongEntity>,
    onPlaySong: (List<PlayableSong>, Int) -> Unit,
    bottomPadding: Dp
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val downloadedById = remember(downloadedSongs) { downloadedSongs.associateBy { it.id } }
    val filtered = remember(history, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) history
        else history.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }
    val playables = remember(filtered, downloadedById) {
        filtered.map { entry ->
            val dl = downloadedById[entry.id]
            when {
                dl != null -> PlayableSong.Local(dl)
                entry.isOnline -> PlayableSong.Online(
                    id = entry.id,
                    title = entry.title,
                    artist = entry.artist,
                    durationMs = entry.durationMs,
                    thumbnailUrl = entry.thumbnailUrl
                )
                else -> PlayableSong.Local(
                    SongEntity(
                        id = entry.id,
                        title = entry.title,
                        artist = entry.artist,
                        album = "History",
                        duration = entry.durationMs,
                        path = entry.id,
                        albumArt = entry.thumbnailUrl,
                        dateAdded = entry.playedAt
                    )
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (history.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search listening history...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (history.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "No listening history yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Songs you listen to will be saved here so you can always find them again.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No history entries match \"$searchQuery\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = bottomPadding + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    filtered,
                    key = { idx, item -> "hist_${item.id}_${item.playedAt}_$idx" }
                ) { index, entry ->
                    val rel = remember(entry.playedAt) {
                        com.myplayer.app.ui.opentune.formatRelativePlayedTime(entry.playedAt)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onPlaySong(playables, index) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtImage(
                            uri = entry.thumbnailUrl,
                            title = entry.title,
                            artist = entry.artist,
                            size = 48.dp,
                            shape = RoundedCornerShape(10.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (rel.isNotEmpty()) "${entry.artist} · $rel" else entry.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (entry.durationMs > 0L) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatDuration(entry.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HybridSongsTab(
    songs: List<PlayableSong>,
    onPlaySong: (List<PlayableSong>, Int) -> Unit,
    onPlayNext: (PlayableSong) -> Unit = {},
    onAddToQueue: (PlayableSong) -> Unit = {},
    onAddToPlaylist: (PlayableSong) -> Unit,
    onRemoveDownload: (PlayableSong) -> Unit,
    onExportFile: (PlayableSong, String) -> Unit = { _, _ -> },
    isLocalTab: Boolean = false,
    onSelectLocalFolder: () -> Unit = {},
    onScanDeviceAudio: () -> Unit = {},
    bottomPadding: Dp
) {
    if (songs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (isLocalTab) Icons.Filled.FolderOpen else Icons.Filled.LibraryMusic,
                    null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    if (isLocalTab) "No local songs indexed yet" else "No songs yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (isLocalTab) "Select your local music folder or scan your phone storage to play local MP3 / M4A / FLAC files"
                    else "Download songs online or search to add music",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isLocalTab) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSelectLocalFolder,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Select Local Folder", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onScanDeviceAudio,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan All Device Audio", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    val heroSong = songs.first()

    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp, top = 8.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        // ── Editorial Album / Library Header (Exact Match to Image 2 Right Screen) ──
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isCrimsonLib = ThemeState.isCrimsonTheme
                val libHeroShape = com.myplayer.app.ui.theme.themeShape(22.dp)
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .then(
                            if (isCrimsonLib) Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, enabled = true)
                            else Modifier.shadow(12.dp, libHeroShape, spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        )
                        .clip(libHeroShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(if (isCrimsonLib) Modifier.border(BorderStroke(2.5.dp, com.myplayer.app.ui.theme.CrimsonDayInk), libHeroShape) else Modifier)
                ) {
                    AlbumArtImage(
                        uri = heroSong.thumbnailUrl,
                        title = heroSong.title,
                        artist = heroSong.artist,
                        size = 112.dp,
                        shape = libHeroShape,
                        iconSize = 40.dp
                    )
                }

                Spacer(Modifier.width(18.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Collection • ${songs.size} songs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "My Library",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 26.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = heroSong.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // ── Dual [Play] & [Shuffle] Action Buttons ──
            val isCrimsonBtn = ThemeState.isCrimsonTheme
            val isLiquidGlassBtn = ThemeState.isLiquidGlassTheme
            val libBtnShape = com.myplayer.app.ui.theme.themeShape(14.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { onPlaySong(songs, 0) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        .liquidGlassPill(
                            shape = libBtnShape,
                            borderRadius = 14.dp,
                            accentColor = ThemeState.liquidGlassBackdrop.primaryAccent,
                            active = true
                        ),
                    shape = libBtnShape,
                    border = if (isCrimsonBtn) BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk) else null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLiquidGlassBtn) Color.Transparent else MaterialTheme.colorScheme.primary,
                        contentColor = if (isLiquidGlassBtn) Color.White else MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(Icons.Filled.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Play", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (isLiquidGlassBtn) Color.White else MaterialTheme.colorScheme.onPrimary)
                }

                Button(
                    onClick = {
                        val shuffled = songs.shuffled()
                        onPlaySong(shuffled, 0)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        .liquidGlassPill(shape = libBtnShape, borderRadius = 14.dp),
                    shape = libBtnShape,
                    border = if (isCrimsonBtn) BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk) else null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLiquidGlassBtn) Color.Transparent else if (isCrimsonBtn) Color.White else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text("Shuffle", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Spacer(Modifier.height(20.dp))
        }

        // ── Numbered Track List (01, 02, 03... like Image 2 Right Screen) ────────
        itemsIndexed(songs, key = { index, song -> "${song.id}_$index" }) { index, song ->
            HybridSongItem(
                index = index,
                song = song,
                onPlaySong = { onPlaySong(songs, index) },
                onPlayNext = { onPlayNext(song) },
                onAddToQueue = { onAddToQueue(song) },
                onAddToPlaylist = { onAddToPlaylist(song) },
                onRemoveDownload = { onRemoveDownload(song) },
                onExportFile = { fmt -> onExportFile(song, fmt) }
            )
        }
    }
}

@Composable
fun HybridSongItem(
    index: Int = 0,
    song: PlayableSong,
    onPlaySong: () -> Unit,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onAddToPlaylist: () -> Unit,
    onRemoveDownload: () -> Unit,
    onExportFile: (String) -> Unit = {}
) {
    var showMenu by remember { mutableStateOf(false) }
    val trackNum = "%02d".format(index + 1)
    val durationSec = (song.durationMs / 1000).coerceAtLeast(0L)
    val durationFormatted = if (durationSec > 0) " • %d:%02d".format(durationSec / 60, durationSec % 60) else ""

    val isCrimsonSong = ThemeState.isCrimsonTheme
    val isLiquidGlassSong = ThemeState.isLiquidGlassTheme
    val songRowShape = com.myplayer.app.ui.theme.themeShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isCrimsonSong || isLiquidGlassSong) 4.dp else 0.dp)
            .slidePopIn(index)
            .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
            .liquidGlassIfActive(borderRadius = 16.dp, shape = songRowShape, tintColor = Color(0x440B150E), elevation = 6.dp)
            .clip(songRowShape)
            .then(
                if (isCrimsonSong) {
                    Modifier
                        .background(Color.White)
                        .border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), songRowShape)
                } else Modifier
            )
            .bouncyPopClick(onClick = onPlaySong)
            .padding(vertical = 12.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 2-Digit Track Number ("01", "02", "03"...)
        Text(
            text = trackNum,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(34.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${song.artist}$durationFormatted",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Filled.MoreHoriz,
                    contentDescription = "More",
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (showMenu) {
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = if (isLiquidGlassSong) Color.Transparent else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .liquidGlassDialogSurface(borderRadius = 16.dp)
                        .then(if (!isLiquidGlassSong) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier)
                ) {
                    DropdownMenuItem(
                        text = { Text("Play Next", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Icons.Filled.SkipNext, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { showMenu = false; onPlayNext() }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Queue", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = { showMenu = false; onAddToQueue() }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = { showMenu = false; onAddToPlaylist() }
                    )
                    DropdownMenuItem(
                        text = { Text("Download MP3 File (Save to Phone)", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.AudioFile, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { showMenu = false; onExportFile("mp3") }
                    )
                    DropdownMenuItem(
                        text = { Text("Download M4A File (Save to Phone)", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.SaveAlt, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { showMenu = false; onExportFile("m4a") }
                    )
                    if (song is PlayableSong.Downloaded) {
                        DropdownMenuItem(
                            text = { Text("Remove Download", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; onRemoveDownload() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsTab(
    playlists: List<PlaylistEntity>,
    selectedSourceFilter: String = "ALL",
    onSelectSourceFilter: (String) -> Unit = {},
    favoriteSongs: List<PlayableSong>,
    playlistStats: Map<Long, PlaylistOfflineInfo> = emptyMap(),
    playlistBatchStatus: Map<Long, Pair<Int, Int>> = emptyMap(),
    onTogglePlaylistDownload: (Long) -> Unit = {},
    onPlayFavoriteSongs: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onRenamePlaylist: (PlaylistEntity) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    bottomPadding: Dp
) {
    val normalPlaylists = remember(playlists) { playlists.filter { it.source == PlaylistEntity.SOURCE_MANUAL } }
    val youtubePlaylists = remember(playlists) { playlists.filter { it.source == PlaylistEntity.SOURCE_YOUTUBE } }
    val spotifyPlaylists = remember(playlists) { playlists.filter { it.source == PlaylistEntity.SOURCE_SPOTIFY } }

    val filterOptions = remember(playlists.size, normalPlaylists.size, youtubePlaylists.size, spotifyPlaylists.size) {
        listOf(
            "ALL" to "All (${playlists.size})",
            PlaylistEntity.SOURCE_MANUAL to "Normal (${normalPlaylists.size})",
            PlaylistEntity.SOURCE_YOUTUBE to "YouTube (${youtubePlaylists.size})",
            PlaylistEntity.SOURCE_SPOTIFY to "Spotify (${spotifyPlaylists.size})"
        )
    }

    val sectionsToDisplay = remember(selectedSourceFilter, normalPlaylists, youtubePlaylists, spotifyPlaylists) {
        when (selectedSourceFilter) {
            PlaylistEntity.SOURCE_MANUAL -> listOf(Triple("NORMAL PLAYLISTS", PlaylistEntity.SOURCE_MANUAL, normalPlaylists))
            PlaylistEntity.SOURCE_YOUTUBE -> listOf(Triple("YOUTUBE PLAYLISTS", PlaylistEntity.SOURCE_YOUTUBE, youtubePlaylists))
            PlaylistEntity.SOURCE_SPOTIFY -> listOf(Triple("SPOTIFY PLAYLISTS", PlaylistEntity.SOURCE_SPOTIFY, spotifyPlaylists))
            else -> buildList {
                if (normalPlaylists.isNotEmpty()) add(Triple("NORMAL PLAYLISTS", PlaylistEntity.SOURCE_MANUAL, normalPlaylists))
                if (youtubePlaylists.isNotEmpty()) add(Triple("YOUTUBE PLAYLISTS", PlaylistEntity.SOURCE_YOUTUBE, youtubePlaylists))
                if (spotifyPlaylists.isNotEmpty()) add(Triple("SPOTIFY PLAYLISTS", PlaylistEntity.SOURCE_SPOTIFY, spotifyPlaylists))
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding + 20.dp, top = 8.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Category Filter Chips (All / Normal / YouTube / Spotify) ─────────
        item(key = "playlist_source_chips") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filterOptions, key = { it.first }) { (key, label) ->
                    val isSelected = selectedSourceFilter == key
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectSourceFilter(key) },
                        label = {
                            Text(
                                text = label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = when (key) {
                            PlaylistEntity.SOURCE_YOUTUBE -> ({
                                Icon(
                                    imageVector = Icons.Filled.PlayCircleFilled,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFFFF0033),
                                    modifier = Modifier.size(16.dp)
                                )
                            })
                            PlaylistEntity.SOURCE_SPOTIFY -> ({
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFF1DB954),
                                    modifier = Modifier.size(16.dp)
                                )
                            })
                            PlaylistEntity.SOURCE_MANUAL -> ({
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            })
                            else -> null
                        }
                    )
                }
            }
        }

        // ── Pinned Feature: Liked Songs Hero Card ────────────────────────────
        if (favoriteSongs.isNotEmpty() && (selectedSourceFilter == "ALL" || selectedSourceFilter == PlaylistEntity.SOURCE_MANUAL)) {
            item(key = "liked_songs_hero_card") {
                val isCrimsonLiked = ThemeState.isCrimsonTheme
                val isLiquidGlassLiked = ThemeState.isLiquidGlassTheme
                val likedShape = com.myplayer.app.ui.theme.themeShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .slidePopIn(0)
                        .then(
                            when {
                                isLiquidGlassLiked -> Modifier.liquidGlassIfActive(
                                    borderRadius = 18.dp,
                                    shape = likedShape,
                                    tintColor = ThemeState.liquidGlassBackdrop.primaryAccent.copy(alpha = 0.22f)
                                )
                                isCrimsonLiked -> Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, enabled = true)
                                else -> Modifier.shadow(4.dp, likedShape, spotColor = Color(0x10171C26))
                            }
                        )
                        .clip(likedShape)
                        .background(
                            when {
                                isLiquidGlassLiked -> Color.Transparent
                                isCrimsonLiked -> Color.White
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        )
                        .then(if (isCrimsonLiked) Modifier.border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), likedShape) else Modifier)
                        .bouncyPopClick(onClick = onPlayFavoriteSongs)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .shadow(8.dp, RoundedCornerShape(16.dp), spotColor = Color(0x33171C26))
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primaryContainer))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Liked Songs",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${favoriteSongs.size} tracks • Auto-synced",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .shadow(2.dp, CircleShape, spotColor = Color(0x14000000))
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        val totalShown = sectionsToDisplay.sumOf { it.third.size }
        if (totalShown == 0) {
            item(key = "empty_playlists_state") {
                val emptyTitle = when (selectedSourceFilter) {
                    PlaylistEntity.SOURCE_MANUAL -> "No normal playlists yet"
                    PlaylistEntity.SOURCE_YOUTUBE -> "No YouTube playlists yet"
                    PlaylistEntity.SOURCE_SPOTIFY -> "No Spotify playlists yet"
                    else -> "No playlists yet"
                }
                val emptySubtitle = when (selectedSourceFilter) {
                    PlaylistEntity.SOURCE_YOUTUBE -> "Sync YouTube Music in Settings or paste a YouTube Music playlist URL"
                    PlaylistEntity.SOURCE_SPOTIFY -> "Sync Spotify in Settings or paste a Spotify playlist URL"
                    else -> "Create a custom playlist to organize your favorite tracks"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(emptyTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        Text(emptySubtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(onClick = onCreatePlaylist) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedSourceFilter == PlaylistEntity.SOURCE_MANUAL || selectedSourceFilter == "ALL") "Create Playlist" else "Import Playlist")
                        }
                    }
                }
            }
        } else {
            sectionsToDisplay.forEach { (sectionTitle, sectionSource, sectionList) ->
                if (sectionList.isEmpty()) return@forEach

                item(key = "header_$sectionSource") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when (sectionSource) {
                                PlaylistEntity.SOURCE_YOUTUBE -> Icon(
                                    imageVector = Icons.Filled.PlayCircleFilled,
                                    contentDescription = null,
                                    tint = Color(0xFFFF0033),
                                    modifier = Modifier.size(16.dp)
                                )
                                PlaylistEntity.SOURCE_SPOTIFY -> Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = Color(0xFF1DB954),
                                    modifier = Modifier.size(16.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp
                                ),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = "${sectionList.size} Playlist${if (sectionList.size != 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                items(sectionList.size, key = { "pl_row_${sectionList[it].id}" }) { index ->
                    val playlist = sectionList[index]
                    var showDeleteConfirm by remember { mutableStateOf(false) }

                    if (showDeleteConfirm) {
                        AlertDialog(
                            onDismissRequest = { showDeleteConfirm = false },
                            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
                            titleContentColor = MaterialTheme.colorScheme.primary,
                            textContentColor = MaterialTheme.colorScheme.secondary,
                            title = { Text("Delete Playlist?", fontWeight = FontWeight.Bold) },
                            text = { Text("Are you sure you want to delete '${playlist.name}'?") },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        onDeletePlaylist(playlist)
                                        showDeleteConfirm = false
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) { Text("Delete", fontWeight = FontWeight.Bold) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                            }
                        )
                    }

                    val isCrimsonPl = ThemeState.isCrimsonTheme
                    val isLiquidGlassPl = ThemeState.isLiquidGlassTheme
                    val plShape = com.myplayer.app.ui.theme.themeShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .slidePopIn(index + 1)
                            .then(
                                when {
                                    isLiquidGlassPl -> Modifier.liquidGlassIfActive(borderRadius = 16.dp, shape = plShape)
                                    isCrimsonPl -> Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, enabled = true)
                                    else -> Modifier.shadow(2.dp, plShape, spotColor = Color(0x0A000000))
                                }
                            )
                            .clip(plShape)
                            .background(if (isLiquidGlassPl) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLowest)
                            .then(if (isCrimsonPl) Modifier.border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), plShape) else Modifier)
                            .bouncyPopClick { onPlaylistClick(playlist.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val iconBgColor = when (playlist.source) {
                            PlaylistEntity.SOURCE_YOUTUBE -> Color(0x1FFF0033)
                            PlaylistEntity.SOURCE_SPOTIFY -> Color(0x1F1DB954)
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val iconTint = when (playlist.source) {
                            PlaylistEntity.SOURCE_YOUTUBE -> Color(0xFFFF0033)
                            PlaylistEntity.SOURCE_SPOTIFY -> Color(0xFF1DB954)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        val iconVec = when (playlist.source) {
                            PlaylistEntity.SOURCE_YOUTUBE -> Icons.Filled.PlayCircleFilled
                            PlaylistEntity.SOURCE_SPOTIFY -> Icons.Filled.GraphicEq
                            else -> Icons.AutoMirrored.Filled.QueueMusic
                        }
                        val sourceLabel = when (playlist.source) {
                            PlaylistEntity.SOURCE_YOUTUBE -> "YouTube"
                            PlaylistEntity.SOURCE_SPOTIFY -> "Spotify"
                            else -> "Normal"
                        }

                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .shadow(3.dp, RoundedCornerShape(12.dp), spotColor = Color(0x14171C26))
                                .clip(RoundedCornerShape(12.dp))
                                .background(iconBgColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                iconVec,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(Modifier.width(14.dp))

                        val stats = playlistStats[playlist.id] ?: PlaylistOfflineInfo()
                        val batchProgress = playlistBatchStatus[playlist.id]
                        val subtitleText = if (stats.totalCount > 0) {
                            "$sourceLabel • ${stats.downloadedCount}/${stats.totalCount} downloaded • ${formatDate(playlist.createdAt)}"
                        } else {
                            "$sourceLabel • 0 songs • ${formatDate(playlist.createdAt)}"
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (batchProgress != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onTogglePlaylistDownload(playlist.id) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(4.dp))
                                Text("${batchProgress.first}/${batchProgress.second}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        } else if (stats.remainingCount > 0) {
                            IconButton(onClick = { onTogglePlaylistDownload(playlist.id) }) {
                                Icon(Icons.Filled.Download, contentDescription = "Download remaining", tint = MaterialTheme.colorScheme.primary)
                            }
                        } else if (stats.totalCount > 0) {
                            Icon(
                                Icons.Filled.DownloadDone,
                                contentDescription = "All downloaded",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp).size(20.dp)
                            )
                        }

                        IconButton(onClick = { onRenamePlaylist(playlist) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Rename", tint = MaterialTheme.colorScheme.secondary)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}


private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun formatDate(timestamp: Long): String {
    val sdf = java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault())
    return sdf.format(java.util.Date(timestamp))
}
