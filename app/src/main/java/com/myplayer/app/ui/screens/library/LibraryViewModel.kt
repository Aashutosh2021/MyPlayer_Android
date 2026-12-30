package com.myplayer.app.ui.screens.library

import com.myplayer.app.playback.MusicController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myplayer.app.data.local.dao.PlayedSongHistoryDao
import com.myplayer.app.data.local.datastore.SettingsDataStore
import com.myplayer.app.data.local.entity.FolderEntity
import com.myplayer.app.data.local.entity.PlayedSongHistoryEntity
import com.myplayer.app.data.local.entity.PlaylistEntity
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.repository.DownloadRepository
import com.myplayer.app.data.repository.HybridLibraryRepository
import com.myplayer.app.data.repository.MediaScanner
import com.myplayer.app.data.repository.MusicRepository
import com.myplayer.app.data.repository.PlayableSong
import com.myplayer.app.data.repository.PlaylistRepository
import com.myplayer.app.data.spotify.SpotifyIntegrationManager
import com.myplayer.app.data.youtube.YouTubeIntegrationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlaylistOfflineInfo(
    val totalCount: Int = 0,
    val downloadedCount: Int = 0,
    val remainingCount: Int = 0
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val hybridLibraryRepository: HybridLibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val playedSongHistoryDao: PlayedSongHistoryDao,
    private val settingsDataStore: SettingsDataStore,
    private val innertubeApi: InnertubeApi,
    val spotifyManager: SpotifyIntegrationManager,
    val youtubeManager: YouTubeIntegrationManager,
    private val musicController: MusicController,
    private val mediaScanner: MediaScanner
) : ViewModel() {

    private fun PlayableSong.toSongEntity(): SongEntity = when (this) {
        is PlayableSong.Local -> entity
        is PlayableSong.Downloaded -> SongEntity(
            id = entity.id,
            title = entity.title,
            artist = entity.artist,
            album = entity.album.ifBlank { "Downloads" },
            duration = entity.durationMs,
            path = entity.localPath,
            albumArt = entity.thumbnailUrl,
            dateAdded = entity.downloadedAt,
            videoId = entity.id
        )
        is PlayableSong.Online -> SongEntity(
            id = id,
            title = title,
            artist = artist,
            album = "Online",
            duration = durationMs,
            path = "online://$id",
            albumArt = thumbnailUrl,
            dateAdded = System.currentTimeMillis(),
            videoId = id
        )
    }

    fun playNext(song: PlayableSong) {
        musicController.playSongNext(song.toSongEntity())
    }

    fun addToQueue(song: PlayableSong) {
        musicController.addSongToQueue(song.toSongEntity())
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val hasFolders = repository.getAllFolders().first().isNotEmpty()
            if (mediaScanner.hasAudioPermission() || hasFolders) {
                repository.rescanAllFolders()
            }
        }
    }

    val playlists: StateFlow<List<PlaylistEntity>> = repository.getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlistStats: StateFlow<Map<Long, PlaylistOfflineInfo>> = combine(
        repository.getAllPlaylistSongs(),
        downloadRepository.getAllDownloads(),
        repository.getAllSongs()
    ) { crossRefs, downloads, allSongs ->
        crossRefs.groupBy { it.playlistId }.mapValues { (_, refs) ->
            val resolved = PlaylistRepository.resolvePlaylistSongsForRefs(
                refs = refs.sortedBy { it.position },
                joinedSongs = emptyList(),
                allSongs = allSongs,
                downloadedSongs = downloads
            )
            val downloaded = resolved.count { it is PlayableSong.Downloaded }
            val remaining = resolved.count { it is PlayableSong.Online }
            PlaylistOfflineInfo(
                totalCount = resolved.size,
                downloadedCount = downloaded,
                remainingCount = remaining
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val playlistBatchStatus: StateFlow<Map<Long, Pair<Int, Int>>> = downloadRepository.playlistBatchStatus

    fun togglePlaylistDownload(playlistId: Long) {
        if (downloadRepository.playlistBatchStatus.value.containsKey(playlistId)) {
            downloadRepository.cancelPlaylistBatchDownload(playlistId)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val remaining = repository.getSongsInPlaylistAsPlayable(playlistId)
                .first()
                .filterIsInstance<PlayableSong.Online>()
            if (remaining.isEmpty()) {
                _importStatusMessage.value = "All songs in this playlist are already downloaded!"
                return@launch
            }
            downloadRepository.startSequentialDownloads(playlistId, remaining) { song ->
                resolveToOnlineSong(song, innertubeApi, repository)
            }
        }
    }

    // Downloaded songs strictly sorted in alphabetical order (case-insensitive)
    val downloadedSongs: StateFlow<List<PlayableSong>> = downloadRepository.getAllDownloads()
        .map { list ->
            list.filter { d ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = d.id,
                    artist = d.artist,
                    durationSec = if (d.durationMs > 0L) (d.durationMs / 1000L).toInt() else null
                )
            }
            .sortedBy { it.title.lowercase() }
            .map { PlayableSong.Downloaded(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Pure local songs scanned from user's device / configured local folders
    val localSongs: StateFlow<List<PlayableSong>> = repository.getAllSongs()
        .map { list ->
            list.filter { song ->
                !song.path.startsWith("online://") &&
                    !song.id.startsWith("spotify:") &&
                    (song.id.startsWith("local_") || song.videoId.isNullOrBlank()) &&
                    !StudioRuntimeBridge.isTrackBlocked(
                        id = song.videoId ?: song.id,
                        artist = song.artist,
                        durationSec = if (song.duration > 0L) (song.duration / 1000L).toInt() else null
                    )
            }
            .sortedBy { it.title.lowercase() }
            .map { PlayableSong.Local(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localFolders: StateFlow<List<FolderEntity>> = repository.getAllFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hybridLibrary: StateFlow<List<PlayableSong>> = hybridLibraryRepository.getHybridLibrary()
        .map { list ->
            list.filter { song ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = song.id,
                    artist = song.artist,
                    durationSec = if (song.durationMs > 0L) (song.durationMs / 1000L).toInt() else null
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<PlayableSong>> = repository.getFavoriteSongs()
        .map { list ->
            list.filter { s ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = s.videoId ?: s.id,
                    artist = s.artist,
                    durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null
                )
            }.map { PlayableSong.Local(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userName: StateFlow<String> = settingsDataStore.userName
        .map { it.ifBlank { "YOU" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "YOU")

    val recentHistory: StateFlow<List<PlayedSongHistoryEntity>> = playedSongHistoryDao.getPlayedHistory(0L)
        .map { list ->
            list.filter { h ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = h.id,
                    artist = h.artist,
                    durationSec = if (h.durationMs > 0L) (h.durationMs / 1000L).toInt() else null
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayedEntities: StateFlow<List<SongEntity>> = repository.getMostPlayedSongs()
        .map { list ->
            val topLimit = StudioRuntimeBridge.snapshot.topSize.coerceIn(10, 500)
            list.filter { s ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = s.videoId ?: s.id,
                    artist = s.artist,
                    durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null
                )
            }.take(topLimit)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedSongEntities: StateFlow<List<SongEntity>> = repository.getFavoriteSongs()
        .map { list ->
            list.filter { s ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = s.videoId ?: s.id,
                    artist = s.artist,
                    durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedSongEntities: StateFlow<List<SongEntity>> = downloadRepository.getAllDownloads()
        .map { list ->
            list.filter { d ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = d.id,
                    artist = d.artist,
                    durationSec = if (d.durationMs > 0L) (d.durationMs / 1000L).toInt() else null
                )
            }.map { d ->
                SongEntity(
                    id = d.id,
                    title = d.title,
                    artist = d.artist,
                    album = d.album.ifBlank { "Downloaded" },
                    duration = d.durationMs,
                    path = d.localPath,
                    albumArt = d.thumbnailUrl,
                    dateAdded = d.downloadedAt,
                    videoId = d.id
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isImportingPlaylist = MutableStateFlow(false)
    val isImportingPlaylist: StateFlow<Boolean> = _isImportingPlaylist.asStateFlow()

    private val _isScanningLocal = MutableStateFlow(false)
    val isScanningLocal: StateFlow<Boolean> = _isScanningLocal.asStateFlow()

    private val _importStatusMessage = MutableStateFlow<String?>(null)
    val importStatusMessage: StateFlow<String?> = _importStatusMessage.asStateFlow()

    fun clearImportStatusMessage() {
        _importStatusMessage.value = null
    }

    fun addLocalFolder(uri: String, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanningLocal.value = true
            try {
                repository.addFolder(uri, name)
                val count = repository.getAllSongs().first().count { song ->
                    !song.path.startsWith("online://") &&
                        !song.path.startsWith("http") &&
                        !song.id.startsWith("spotify:") &&
                        (song.id.startsWith("local_") || song.videoId.isNullOrBlank())
                }
                _importStatusMessage.value = if (count > 0) {
                    "Added local folder '$name' ($count local ${if (count == 1) "file" else "files"} indexed)!"
                } else {
                    "Added local folder '$name', but no audio files were found."
                }
            } catch (e: Exception) {
                _importStatusMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to scan selected folder.", e)
            } finally {
                _isScanningLocal.value = false
            }
        }
    }

    fun rescanLocalSongs() {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanningLocal.value = true
            try {
                val hasFolders = repository.getAllFolders().first().isNotEmpty()
                if (!mediaScanner.hasAudioPermission() && !hasFolders) {
                    _importStatusMessage.value = "Audio permission is required to scan local music on this phone."
                    return@launch
                }
                repository.rescanAllFolders()
                val count = repository.getAllSongs().first().count { song ->
                    !song.path.startsWith("online://") &&
                        !song.path.startsWith("http") &&
                        !song.id.startsWith("spotify:") &&
                        (song.id.startsWith("local_") || song.videoId.isNullOrBlank())
                }
                _importStatusMessage.value = if (count > 0) {
                    "Found $count local audio ${if (count == 1) "file" else "files"}!"
                } else {
                    "No local audio files found on this device. Try selecting a folder."
                }
            } catch (e: Exception) {
                _importStatusMessage.value = com.myplayer.app.playback.userErrorMessage("Couldn't scan local audio files.", e)
            } finally {
                _isScanningLocal.value = false
            }
        }
    }

    fun exportSongAsFile(song: PlayableSong, formatExt: String = "mp3") {
        viewModelScope.launch(Dispatchers.IO) {
            val extLabel = formatExt.uppercase()
            try {
                val rawId = song.id.removePrefix("online://").removePrefix("spotify:").trim()
                val localOrStreamUrl = when (song) {
                    is PlayableSong.Downloaded -> song.entity.localPath
                    is PlayableSong.Local -> song.entity.path.takeIf { !it.startsWith("online://") }
                    else -> null
                } ?: innertubeApi.getCachedStreamUrl(rawId) ?: innertubeApi.getStreamUrl(rawId)

                val res = downloadRepository.exportSongToDeviceStorage(
                    OnlineSong(
                        videoId = rawId,
                        title = song.title,
                        artist = song.artist,
                        thumbnailUrl = song.thumbnailUrl ?: "",
                        durationMs = song.durationMs,
                        streamUrl = localOrStreamUrl
                    ),
                    formatExt = formatExt
                )
                res.onSuccess { savedLoc ->
                    _importStatusMessage.value = "Saved $extLabel file to: $savedLoc"
                }.onFailure { err ->
                    _importStatusMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to save $extLabel file.", err)
                }
            } catch (e: Exception) {
                _importStatusMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to save $extLabel file.", e)
            }
        }
    }

    fun importSpotifyPlaylist(urlOrId: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            _isImportingPlaylist.value = true
            val res = spotifyManager.importPlaylistByUrl(urlOrId)
            _isImportingPlaylist.value = false
            res.onSuccess { (title, count) ->
                val msg = "Imported '$title' ($count songs) from Spotify!"
                _importStatusMessage.value = msg
                onResult(true, msg)
            }.onFailure { err ->
                val msg = com.myplayer.app.playback.userErrorMessage("Failed to import Spotify playlist.", err)
                _importStatusMessage.value = msg
                onResult(false, msg)
            }
        }
    }

    fun importYouTubePlaylist(urlOrId: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            _isImportingPlaylist.value = true
            val res = youtubeManager.importPlaylistByUrl(urlOrId)
            _isImportingPlaylist.value = false
            res.onSuccess { (title, count) ->
                val msg = "Imported '$title' ($count songs) from YouTube!"
                _importStatusMessage.value = msg
                onResult(true, msg)
            }.onFailure { err ->
                val msg = com.myplayer.app.playback.userErrorMessage("Failed to import YouTube playlist.", err)
                _importStatusMessage.value = msg
                onResult(false, msg)
            }
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch { repository.createPlaylist(name) }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch { repository.deletePlaylist(playlist) }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch { repository.renamePlaylist(playlistId, newName) }
    }

    fun addSongToPlaylist(playlistId: Long, song: PlayableSong) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, song, -1)
        }
    }

    fun deleteDownload(videoId: String) {
        viewModelScope.launch {
            downloadRepository.deleteDownloadById(videoId)
        }
    }
}
