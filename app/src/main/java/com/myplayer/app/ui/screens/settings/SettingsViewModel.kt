package com.myplayer.app.ui.screens.settings

import android.content.Context
import java.io.IOException
import java.net.UnknownHostException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myplayer.app.cast.LocalCastManager
import com.myplayer.app.data.backup.BackupRestoreManager
import com.myplayer.app.data.local.datastore.SettingsDataStore
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.local.prefs.PreferencesManager
import com.myplayer.app.data.preferences.AudioPlaybackConfig
import com.myplayer.app.data.preferences.AudioSettingsRepository
import com.myplayer.app.data.preferences.ClarityPreset
import com.myplayer.app.data.preferences.StreamQuality
import com.myplayer.app.data.recognize.ShazamRecognizer
import com.myplayer.app.data.repository.DownloadRepository
import com.myplayer.app.data.sponsorblock.SponsorBlockManager
import com.myplayer.app.data.update.InAppUpdateManager
import com.myplayer.app.data.update.NoInternetException
import com.myplayer.app.data.update.UpdateChecker
import com.myplayer.app.data.update.UpdateInfo
import com.myplayer.app.playback.MusicController
import com.myplayer.app.playback.dsp.AutoEqManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

data class PlaylistImportSummary(
    val playlistName: String,
    val total: Int,
    val matched: Int,
    val missing: List<String>
)

data class ReleaseNoteEntry(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val isPrerelease: Boolean = false
)

sealed interface BackupRestoreState {
    object Idle : BackupRestoreState
    data class Loading(val progress: String? = null) : BackupRestoreState
    data class Success(val message: String) : BackupRestoreState
    data class Error(val error: String) : BackupRestoreState
}

sealed interface ManualUpdateState {
    object Idle : ManualUpdateState
    object Checking : ManualUpdateState
    data class Available(val updateInfo: UpdateInfo) : ManualUpdateState
    object UpToDate : ManualUpdateState
    data class NoInternet(val message: String) : ManualUpdateState
    data class Error(val message: String) : ManualUpdateState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: com.myplayer.app.data.repository.MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val preferencesManager: PreferencesManager,
    private val backupRestoreManager: BackupRestoreManager,
    val updateChecker: UpdateChecker,
    val inAppUpdateManager: InAppUpdateManager,
    val spotifyManager: com.myplayer.app.data.spotify.SpotifyIntegrationManager,
    val youtubeManager: com.myplayer.app.data.youtube.YouTubeIntegrationManager,
    private val audioSettingsRepository: AudioSettingsRepository,
    val audioPlaybackStore: com.myplayer.app.data.preferences.AudioPlaybackStore,
    val audioFeatureManagers: com.myplayer.app.playback.AudioFeatureManagers,
    val autoEqManager: AutoEqManager,
    val sponsorBlockManager: SponsorBlockManager,
    val localCastManager: LocalCastManager,
    val audioOutputRouterManager: com.myplayer.app.playback.AudioOutputRouterManager,
    val shazamRecognizer: ShazamRecognizer,
    val musicController: MusicController,
    private val innertubeApi: com.myplayer.app.data.online.InnertubeApi,
    private val playedSongHistoryDao: com.myplayer.app.data.local.dao.PlayedSongHistoryDao,
    private val downloadedSongDao: com.myplayer.app.data.local.dao.DownloadedSongDao,
    val listeningAnalyticsStore: com.myplayer.app.data.analytics.ListeningAnalyticsStore,
    val smartDownloadManager: com.myplayer.app.data.download.SmartDownloadManager,
    val discordRpcManager: com.myplayer.app.data.integrations.DiscordRpcManager,
    val scrobbleManager: com.myplayer.app.data.integrations.ScrobbleManager,
    val studioSettingsStore: com.myplayer.app.data.preferences.StudioSettingsStore,
    private val recentSearchDao: com.myplayer.app.data.local.dao.RecentSearchDao,
    private val okHttpClient: okhttp3.OkHttpClient
) : ViewModel() {

    val studioSettings: StateFlow<com.myplayer.app.data.preferences.StudioSettingsSnapshot> =
        studioSettingsStore.settingsFlow
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
            )

    val allPlaylists: StateFlow<List<com.myplayer.app.data.local.entity.PlaylistEntity>> =
        musicRepository.getAllPlaylists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<com.myplayer.app.data.local.entity.PlaylistEntity>> = allPlaylists

    private val _importProgress = MutableStateFlow<String?>(null)
    val importProgress: StateFlow<String?> = _importProgress.asStateFlow()

    private val _importSummary = MutableStateFlow<PlaylistImportSummary?>(null)
    val importSummary: StateFlow<PlaylistImportSummary?> = _importSummary.asStateFlow()

    fun clearImportSummary() {
        _importSummary.value = null
    }

    private val _savedAccounts = MutableStateFlow(
        com.myplayer.app.data.account.SavedAccountsStore.getAll(context)
    )
    val savedAccounts: StateFlow<List<com.myplayer.app.data.account.SavedAccount>> =
        _savedAccounts.asStateFlow()

    private val _activeAccountKey = MutableStateFlow(
        com.myplayer.app.data.account.SavedAccountsStore.getActiveKey(context)
    )
    val activeAccountKey: StateFlow<String?> = _activeAccountKey.asStateFlow()

    private val _releaseChangelog = MutableStateFlow<List<ReleaseNoteEntry>>(emptyList())
    val releaseChangelog: StateFlow<List<ReleaseNoteEntry>> = _releaseChangelog.asStateFlow()

    private val _isLoadingChangelog = MutableStateFlow(false)
    val isLoadingChangelog: StateFlow<Boolean> = _isLoadingChangelog.asStateFlow()

    private val _changelogError = MutableStateFlow<String?>(null)
    val changelogError: StateFlow<String?> = _changelogError.asStateFlow()

    fun updateStudioSettings(block: suspend com.myplayer.app.data.preferences.StudioSettingsStore.() -> Unit) {
        viewModelScope.launch {
            studioSettingsStore.block()
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { recentSearchDao.clearAll() }
        }
    }

    fun importMultiSourcePlaylist(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        val source = com.myplayer.app.data.`import`.MultiSourcePlaylistImporter.detectSource(trimmed)
        if (source == null) {
            importYouTubePlaylist(trimmed)
            return
        }
        viewModelScope.launch {
            _importProgress.value = "Reading ${source.label} playlist..."
            val result = com.myplayer.app.data.`import`.MultiSourcePlaylistImporter.read(source, trimmed, okHttpClient)
            result.onSuccess { imported ->
                matchAndCreateImportedPlaylist(imported.name, imported.tracks)
            }.onFailure { err ->
                _importProgress.value = null
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage(
                    "Couldn't import from ${source.label}. Check the link and try again.",
                    err
                )
            }
        }
    }

    fun importPlaylistFile(context: Context, uri: Uri, displayName: String) {
        viewModelScope.launch {
            _importProgress.value = "Reading $displayName..."
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IOException("Could not open playlist file")
                }
                val fallbackName = displayName
                    .substringBeforeLast('.')
                    .trim()
                    .ifBlank { "Imported Playlist" }
                val lowerName = displayName.lowercase()
                val isM3u = lowerName.endsWith(".m3u") ||
                    lowerName.endsWith(".m3u8") ||
                    text.trimStart().startsWith("#EXTM3U", ignoreCase = true) ||
                    text.contains("#EXTINF", ignoreCase = true)
                val parsed = if (isM3u) {
                    com.myplayer.app.data.`import`.MultiSourcePlaylistImporter.parseM3u(text, fallbackName)
                } else {
                    com.myplayer.app.data.`import`.MultiSourcePlaylistImporter.parseCsv(text, fallbackName)
                }
                if (parsed.tracks.isEmpty()) {
                    _importProgress.value = null
                    _spotifySyncMessage.value = "No playable tracks found in \"$displayName\"."
                    return@launch
                }
                matchAndCreateImportedPlaylist(parsed.name, parsed.tracks)
            } catch (e: Exception) {
                _importProgress.value = null
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage(
                    "Failed to import playlist file \"$displayName\".",
                    e
                )
            }
        }
    }

    private suspend fun matchAndCreateImportedPlaylist(
        playlistName: String,
        tracks: List<com.myplayer.app.data.`import`.ImportedSourceTrack>
    ) {
        val total = tracks.size
        if (total == 0) {
            _importProgress.value = null
            _importSummary.value = PlaylistImportSummary(playlistName, 0, 0, emptyList())
            return
        }
        try {
            val semaphore = Semaphore(3)
            val completed = AtomicInteger(0)
            val matchedResults = withContext(Dispatchers.IO) {
                coroutineScope {
                    tracks.mapIndexed { index, track ->
                        async {
                            semaphore.withPermit {
                                val query = listOf(track.title, track.artist)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" ")
                                    .trim()
                                val found = if (query.isBlank()) {
                                    null
                                } else {
                                    withTimeoutOrNull(8_000L) {
                                        runCatching {
                                            innertubeApi.search(query, filtered = true).songs.firstOrNull()
                                                ?: innertubeApi.search(query, filtered = false).songs.firstOrNull()
                                        }.getOrNull()
                                    }
                                }
                                val done = completed.incrementAndGet()
                                _importProgress.value = "Matching $done/$total: ${track.title}"
                                Triple(index, track, found)
                            }
                        }
                    }.awaitAll()
                }
            }.sortedBy { it.first }

            val matchedSongs = matchedResults.mapNotNull { it.third }
            val missingTitles = matchedResults
                .filter { it.third == null }
                .map { (_, track, _) ->
                    if (track.artist.isNotBlank()) "${track.title} — ${track.artist}" else track.title
                }

            if (matchedSongs.isNotEmpty()) {
                _importProgress.value = "Saving \"${playlistName}\" (${matchedSongs.size} tracks)..."
                val playlistId = musicRepository.createPlaylist(playlistName)
                if (playlistId > 0L) {
                    matchedSongs.forEachIndexed { idx, online ->
                        musicRepository.addSongToPlaylist(
                            playlistId = playlistId,
                            song = com.myplayer.app.data.repository.PlayableSong.Online(
                                id = online.videoId,
                                title = online.title,
                                artist = online.artist,
                                durationMs = online.durationMs,
                                thumbnailUrl = online.thumbnailUrl.ifBlank { null }
                            ),
                            position = idx
                        )
                    }
                }
            }

            _importSummary.value = PlaylistImportSummary(
                playlistName = playlistName,
                total = total,
                matched = matchedSongs.size,
                missing = missingTitles
            )
        } finally {
            _importProgress.value = null
        }
    }

    fun refreshSavedAccounts() {
        _savedAccounts.value = com.myplayer.app.data.account.SavedAccountsStore.getAll(context)
        _activeAccountKey.value = com.myplayer.app.data.account.SavedAccountsStore.getActiveKey(context)
    }

    fun switchSavedAccount(accountId: String) {
        viewModelScope.launch {
            runCatching { youtubeManager.switchSavedAccount(accountId) }
                .onSuccess {
                    refreshSavedAccounts()
                    _spotifySyncMessage.value = "Switched YouTube Music account."
                }
                .onFailure { e ->
                    _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage(
                        "Failed to switch account.",
                        e
                    )
                }
        }
    }

    fun removeSavedAccount(accountId: String) {
        com.myplayer.app.data.account.SavedAccountsStore.remove(context, accountId)
        refreshSavedAccounts()
    }

    fun fetchReleaseChangelog(): StateFlow<List<ReleaseNoteEntry>> {
        if (_isLoadingChangelog.value) return _releaseChangelog.asStateFlow()
        _isLoadingChangelog.value = true
        _changelogError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val request = okhttp3.Request.Builder()
                    .url("https://api.github.com/repos/Aashutosh2021/MyPlayer_Android/releases?per_page=10")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "MyPlayer-Android")
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    val array = org.json.JSONArray(body)
                    val entries = buildList(array.length()) {
                        for (i in 0 until array.length()) {
                            val obj = array.optJSONObject(i) ?: continue
                            val tag = obj.optString("tag_name").trim()
                            val name = obj.optString("name").trim().ifBlank { tag }
                            val notes = obj.optString("body").trim()
                            val published = obj.optString("published_at").take(10)
                            val prerelease = obj.optBoolean("prerelease", false)
                            if (tag.isNotBlank() || name.isNotBlank()) {
                                add(
                                    ReleaseNoteEntry(
                                        tagName = tag,
                                        name = name,
                                        body = notes,
                                        publishedAt = published,
                                        isPrerelease = prerelease
                                    )
                                )
                            }
                        }
                    }
                    _releaseChangelog.value = entries
                }
            } catch (e: Exception) {
                _changelogError.value = com.myplayer.app.playback.userErrorMessage(
                    "Couldn't load release changelog. Check your connection and try again.",
                    e
                )
            } finally {
                _isLoadingChangelog.value = false
            }
        }
        return _releaseChangelog.asStateFlow()
    }

    val audioConfig = audioSettingsRepository.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AudioPlaybackConfig())

    val mostPlayed: StateFlow<List<SongEntity>> = musicRepository.getMostPlayedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<SongEntity>> = musicRepository.getFavoriteSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedSongs: StateFlow<List<SongEntity>> = downloadRepository.getAllDownloads()
        .map { list ->
            list.map { d ->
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

    val downloadedSongsSizeBytes: StateFlow<Long> = downloadRepository.getAllDownloads()
        .map { list ->
            list.sumOf { d ->
                if (d.fileSizeBytes > 0L) d.fileSizeBytes
                else runCatching { java.io.File(d.localPath).length() }.getOrDefault(0L)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun clearAllDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            val all = downloadedSongDao.getAllDownloadsSync()
            all.forEach { entity ->
                runCatching { downloadRepository.deleteDownloadById(entity.id) }
            }
            _spotifySyncMessage.value = if (all.isEmpty()) {
                "No downloaded songs to clear."
            } else {
                "Cleared ${all.size} downloaded song(s)."
            }
        }
    }

    fun playSong(song: SongEntity) {
        musicController.playSongs(listOf(song), 0)
    }

    private val fifteenDaysCutoff = System.currentTimeMillis() - 15L * 24 * 60 * 60 * 1000L

    val playedHistory: StateFlow<List<com.myplayer.app.data.local.entity.PlayedSongHistoryEntity>> =
        playedSongHistoryDao
            .getPlayedHistory(fifteenDaysCutoff)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                playedSongHistoryDao.pruneOldHistory(fifteenDaysCutoff)
                val downloads = downloadedSongDao.getAllDownloadsSync()
                downloads.filter { it.downloadedAt >= fifteenDaysCutoff }.forEach { dl ->
                    playedSongHistoryDao.insertOrUpdate(
                        com.myplayer.app.data.local.entity.PlayedSongHistoryEntity(
                            id = dl.id,
                            title = dl.title,
                            artist = dl.artist,
                            thumbnailUrl = dl.thumbnailUrl,
                            durationMs = dl.durationMs,
                            isOnline = false,
                            playedAt = dl.downloadedAt
                        )
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Failed to sync initial played history", e)
            }
        }
    }

    fun deletePlayedHistoryItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            playedSongHistoryDao.deleteById(id)
        }
    }

    fun clearPlayedHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            playedSongHistoryDao.clearHistory()
        }
    }

    fun playHistorySong(song: com.myplayer.app.data.local.entity.PlayedSongHistoryEntity) {
        viewModelScope.launch {
            try {
                val dl = withContext(Dispatchers.IO) {
                    downloadedSongDao.getById(song.id)?.takeIf { java.io.File(it.localPath).exists() }
                }
                if (dl != null) {
                    val localEntity = SongEntity(
                        id = dl.id,
                        title = dl.title,
                        artist = dl.artist,
                        album = dl.album.ifBlank { "Downloaded" },
                        duration = dl.durationMs,
                        path = dl.localPath,
                        albumArt = dl.thumbnailUrl,
                        dateAdded = dl.downloadedAt,
                        videoId = dl.id
                    )
                    musicController.playSongs(listOf(localEntity), 0)
                    withContext(Dispatchers.IO) {
                        playedSongHistoryDao.insertOrUpdate(
                            song.copy(playedAt = System.currentTimeMillis(), isOnline = false)
                        )
                    }
                } else {
                    val url = innertubeApi.getStreamUrl(song.id)
                    if (url != null) {
                        val onlineSong = com.myplayer.app.data.online.model.OnlineSong(
                            videoId = song.id,
                            title = song.title,
                            artist = song.artist,
                            thumbnailUrl = song.thumbnailUrl ?: "https://img.youtube.com/vi/${song.id}/hqdefault.jpg",
                            durationMs = song.durationMs,
                            streamUrl = url
                        )
                        musicController.playOnlineSong(onlineSong)
                        withContext(Dispatchers.IO) {
                            playedSongHistoryDao.insertOrUpdate(
                                song.copy(playedAt = System.currentTimeMillis(), isOnline = true)
                            )
                        }
                    } else {
                        _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage(
                            "Couldn't play '${song.title}'.",
                            "Could not resolve stream URL"
                        )
                    }
                }
            } catch (e: Exception) {
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage(
                    "Couldn't play this song. Please try again.",
                    e
                )
            }
        }
    }

    val isSpotifyLoggedIn = spotifyManager.isLoggedIn
    val spotifyUsername = spotifyManager.username
    val isSpotifySyncing = spotifyManager.isSyncing

    private val _spotifySyncMessage = MutableStateFlow<String?>(null)
    val spotifySyncMessage = _spotifySyncMessage.asStateFlow()

    val isYouTubeLoggedIn = youtubeManager.isLoggedIn
    val youtubeUsername = youtubeManager.username
    val isYouTubeSyncing = youtubeManager.isSyncing

    fun clearSpotifySyncMessage() {
        _spotifySyncMessage.value = null
    }

    fun showStatusMessage(msg: String) {
        _spotifySyncMessage.value = msg
    }

    fun syncSpotify() {
        viewModelScope.launch {
            val res = spotifyManager.syncAllSpotifyLibraryAndPlaylists()
            res.onSuccess { result ->
                _spotifySyncMessage.value = "Synced ${result.playlistsCount} playlists & ${result.totalTracksSynced} songs from Spotify!"
            }.onFailure { e ->
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage("Spotify sync failed. Please try again.", e)
            }
        }
    }

    fun syncSpotifyTaste() {
        syncSpotify()
    }

    fun logoutSpotify() {
        spotifyManager.logout()
    }

    fun syncYouTube() {
        viewModelScope.launch {
            val res = youtubeManager.syncAllYouTubeLibraryAndPlaylists()
            res.onSuccess { result ->
                _spotifySyncMessage.value =
                    "Synced ${result.playlistsCount} YouTube playlists, ${result.likedSongsCount} liked songs & ${result.recommendationsCount} AI recommendations!"
            }.onFailure { e ->
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage("YouTube sync failed. Please try again.", e)
            }
        }
    }

    fun importYouTubePlaylist(urlOrId: String) {
        viewModelScope.launch {
            _spotifySyncMessage.value = "Importing YouTube playlist..."
            val res = youtubeManager.importPlaylistByUrl(urlOrId)
            res.onSuccess { (title, count) ->
                _spotifySyncMessage.value = "Imported '$title' ($count songs) from YouTube!"
            }.onFailure { e ->
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to import YouTube playlist.", e)
            }
        }
    }

    fun logoutYouTube(clearLibrary: Boolean = false) {
        viewModelScope.launch {
            youtubeManager.logout(clearLibrary = clearLibrary)
            refreshSavedAccounts()
        }
    }

    private val _backupState = MutableStateFlow<BackupRestoreState>(BackupRestoreState.Idle)
    val backupState = _backupState.asStateFlow()

    private val _restoreState = MutableStateFlow<BackupRestoreState>(BackupRestoreState.Idle)
    val restoreState = _restoreState.asStateFlow()

    private val _updateState = MutableStateFlow<ManualUpdateState>(ManualUpdateState.Idle)
    val updateState = _updateState.asStateFlow()

    val isAutoplayEnabled = settingsDataStore.isAutoplayEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val downloadFolderUri = preferencesManager.downloadFolderUri
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val localFolders = musicRepository.getAllFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localSongsCount = musicRepository.getAllSongs().map { songs ->
        songs.count { !it.path.startsWith("online://") && !it.id.startsWith("spotify:") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _isScanningLocal = MutableStateFlow(false)
    val isScanningLocal = _isScanningLocal.asStateFlow()

    fun addLocalMusicFolder(uri: String, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanningLocal.value = true
            try {
                musicRepository.addFolder(uri, name)
                _spotifySyncMessage.value = "Added local music folder '$name' & scanned audio files!"
            } catch (e: Exception) {
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to scan folder.", e)
            } finally {
                _isScanningLocal.value = false
            }
        }
    }

    fun removeLocalMusicFolder(folder: com.myplayer.app.data.local.entity.FolderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            musicRepository.removeFolder(folder)
            _spotifySyncMessage.value = "Removed folder '${folder.name}'."
        }
    }

    fun rescanLocalMusic() {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanningLocal.value = true
            try {
                musicRepository.rescanAllFolders()
                _spotifySyncMessage.value = "Scanned local storage for audio files! Open Library > Local Files to play."
            } catch (e: Exception) {
                _spotifySyncMessage.value = com.myplayer.app.playback.userErrorMessage("Local scan failed.", e)
            } finally {
                _isScanningLocal.value = false
            }
        }
    }

    val userName = settingsDataStore.userName
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    fun setAutoplayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoplayEnabled(enabled)
        }
    }

    val zeroVolumeAutoPause = settingsDataStore.zeroVolumeAutoPause
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val resumeOnBluetoothConnect = settingsDataStore.resumeOnBluetoothConnect
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val sleepTimerFadeSeconds = settingsDataStore.sleepTimerFadeSeconds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 45)

    val sleepTimerStopAfterSong = settingsDataStore.sleepTimerStopAfterSong
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val sleepTimerScheduleEnabled = settingsDataStore.sleepTimerScheduleEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val sleepTimerScheduleMode = settingsDataStore.sleepTimerScheduleMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "daily")

    val sleepTimerScheduleTime = settingsDataStore.sleepTimerScheduleTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "22:30")

    val sleepTimerScheduleMinutes = settingsDataStore.sleepTimerScheduleMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)

    fun setZeroVolumeAutoPause(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setZeroVolumeAutoPause(enabled) }
    }

    fun setResumeOnBluetoothConnect(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setResumeOnBluetoothConnect(enabled) }
    }

    fun setSleepTimerFadeSeconds(seconds: Int) {
        viewModelScope.launch { settingsDataStore.setSleepTimerFadeSeconds(seconds) }
    }

    fun setSleepTimerStopAfterSong(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSleepTimerStopAfterSong(enabled) }
    }

    fun updateSleepTimerSchedule(enabled: Boolean, mode: String, timeHHmm: String, minutes: Int) {
        viewModelScope.launch {
            settingsDataStore.setSleepTimerScheduleEnabled(enabled)
            settingsDataStore.setSleepTimerScheduleMode(mode)
            settingsDataStore.setSleepTimerScheduleTime(timeHHmm)
            settingsDataStore.setSleepTimerScheduleMinutes(minutes)
        }
    }

    fun setUserName(name: String) {
        viewModelScope.launch {
            settingsDataStore.setUserName(name)
        }
    }

    fun setDownloadFolder(uri: String?) {
        viewModelScope.launch {
            preferencesManager.setDownloadFolderUri(uri)
        }
    }

    fun updateWifiQuality(quality: StreamQuality) {
        viewModelScope.launch { audioSettingsRepository.updateWifiQuality(quality) }
    }

    fun updateMobileQuality(quality: StreamQuality) {
        viewModelScope.launch { audioSettingsRepository.updateMobileQuality(quality) }
    }

    fun updateClarityPreset(preset: ClarityPreset) {
        viewModelScope.launch { audioSettingsRepository.updateClarityPreset(preset) }
    }

    fun updateTrueDolby(enabled: Boolean, width: Float = 0.45f) {
        viewModelScope.launch { audioSettingsRepository.updateTrueDolby(enabled, width) }
    }

    fun updateLoudness(enabled: Boolean, gainMb: Int = 600) {
        viewModelScope.launch { audioSettingsRepository.updateLoudness(enabled, gainMb) }
    }

    fun updateSkipSilence(enabled: Boolean) {
        viewModelScope.launch { audioSettingsRepository.updateSkipSilence(enabled) }
    }

    fun resetStates() {
        _backupState.value = BackupRestoreState.Idle
        _restoreState.value = BackupRestoreState.Idle
    }

    fun checkForUpdates() {
        _updateState.value = ManualUpdateState.Checking
        viewModelScope.launch {
            try {
                if (!updateChecker.isOnline()) {
                    _updateState.value = ManualUpdateState.NoInternet(
                        "No internet connection. Please turn off Airplane Mode or connect to Wi-Fi / mobile data and try again."
                    )
                    return@launch
                }
                val update = updateChecker.checkForUpdate()
                if (update != null) {
                    _updateState.value = ManualUpdateState.Available(update)
                } else {
                    _updateState.value = ManualUpdateState.UpToDate
                }
            } catch (e: NoInternetException) {
                _updateState.value = ManualUpdateState.NoInternet(
                    com.myplayer.app.playback.userErrorMessage("No internet connection detected.", e)
                )
            } catch (e: UnknownHostException) {
                _updateState.value = ManualUpdateState.NoInternet(
                    "Unable to reach GitHub. Please check your internet connection or turn off Airplane Mode."
                )
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("Unable to resolve host", ignoreCase = true) == true ->
                        "No internet connection. Please turn off Airplane Mode or check your network."
                    e.message?.contains("rate limit", ignoreCase = true) == true ->
                        "GitHub rate limit reached. Please try again later."
                    else ->
                        com.myplayer.app.playback.userErrorMessage("Failed to check for updates. Please try again later.", e)
                }
                _updateState.value = ManualUpdateState.Error(errorMsg)
            }
        }
    }

    fun resetUpdateState() {
        _updateState.value = ManualUpdateState.Idle
    }

    fun exportBackup(uri: Uri) {
        _backupState.value = BackupRestoreState.Loading()
        viewModelScope.launch {
            try {
                val json = backupRestoreManager.generateBackup()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IOException("Could not open file for writing")
                }
                _backupState.value = BackupRestoreState.Success("Backup created successfully!")
            } catch (e: Exception) {
                _backupState.value = BackupRestoreState.Error(
                    com.myplayer.app.playback.userErrorMessage("Failed to write backup file.", e)
                )
            }
        }
    }

    suspend fun inspectBackup(uri: Uri): com.myplayer.app.data.backup.BackupPreview? =
        withContext(Dispatchers.IO) {
            backupRestoreManager.inspectBackup(uri).getOrNull()
        }

    fun importBackup(uri: Uri) {
        _restoreState.value = BackupRestoreState.Loading()
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader().use { it.readText() }
                    } ?: throw IOException("Could not read backup file")
                }
                backupRestoreManager.restoreBackup(json)
                _restoreState.value = BackupRestoreState.Success(
                    "Backup restored! Playlists are ready — missing downloads will be re-downloaded in the background."
                )
            } catch (e: Exception) {
                _restoreState.value = BackupRestoreState.Error(
                    com.myplayer.app.playback.userErrorMessage("Failed to restore backup file.", e)
                )
            }
        }
    }

    fun playRecognizedSong(title: String, artist: String, coverUrl: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val query = "$title $artist".trim()
            val found = runCatching {
                innertubeApi.search(query, filtered = true).songs.firstOrNull()
                    ?: innertubeApi.search(query, filtered = false).songs.firstOrNull()
            }.getOrNull()
            if (found != null) {
                val track = if (found.thumbnailUrl.isBlank() && !coverUrl.isNullOrBlank()) {
                    found.copy(thumbnailUrl = coverUrl)
                } else {
                    found
                }
                withContext(Dispatchers.Main) {
                    musicController.playOnlineSong(track)
                }
            }
        }
    }
}
