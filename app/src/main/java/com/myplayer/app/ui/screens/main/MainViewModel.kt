package com.myplayer.app.ui.screens.main

import androidx.lifecycle.ViewModel
import com.myplayer.app.playback.MusicController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

import androidx.lifecycle.viewModelScope
import android.util.Log
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.repository.DownloadRepository
import com.myplayer.app.data.repository.MusicRepository
import com.myplayer.app.data.repository.PlayableSong

@HiltViewModel
class MainViewModel @Inject constructor(
    val musicController: MusicController,
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val innertubeApi: InnertubeApi,
    private val audioPlaybackStore: com.myplayer.app.data.preferences.AudioPlaybackStore,
    private val settingsDataStore: com.myplayer.app.data.local.datastore.SettingsDataStore,
    private val aiModel: com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel,
    private val recommendationCoordinator: com.myplayer.app.data.recommendation.RecommendationCoordinator
) : ViewModel() {

    init {
        viewModelScope.launch {
            try {
                downloadRepository.performIntegrityCheck()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Integrity check failed on startup", e)
            }
        }
    }

    val currentSong = musicController.currentSong
    val currentOnlineSong = musicController.currentOnlineSong
    val isPlaying = musicController.isPlaying
    val currentPosition = musicController.currentPosition
    val currentDuration = musicController.currentDuration
    val sleepTimerRemainingSeconds = musicController.sleepTimerRemainingSeconds
    val sleepTimerPauseWhenSongEnd = musicController.sleepTimerPauseWhenSongEnd
    val bluetoothCodecTelemetry = musicController.bluetoothCodecTelemetry
    val sleepTimerFadeSeconds: StateFlow<Int> = settingsDataStore.sleepTimerFadeSeconds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 45)
    val sleepTimerStopAfterSong: StateFlow<Boolean> = settingsDataStore.sleepTimerStopAfterSong
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val isShuffleOn = musicController.isShuffleOn
    val repeatMode = musicController.repeatMode
    val currentAudioQuality = musicController.currentAudioQuality
    val phoneHiResSampleRateHz: StateFlow<Int> = audioPlaybackStore.stateFlow
        .map { it.phoneHiResSampleRateHz }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun setPhoneHiResSampleRateHz(hz: Int) {
        viewModelScope.launch { audioPlaybackStore.setPhoneHiResSampleRateHz(hz) }
    }
    val automixTelemetry = musicController.automixTelemetry
    fun setPlaylistMixContext(playlistId: Long?, mixItEnabled: Boolean) =
        musicController.setPlaylistMixContext(playlistId, mixItEnabled)
    val playbackQueue = musicController.playbackQueue
    val playbackError = musicController.playbackError
    fun clearPlaybackError() = musicController.clearPlaybackError()

    fun playSong(song: com.myplayer.app.data.repository.PlayableSong) {
        recommendationCoordinator.setActiveCategory(null)
        musicController.playSong(song)
    }
    fun playPlaylist(songs: List<com.myplayer.app.data.repository.PlayableSong>, startIndex: Int) {
        recommendationCoordinator.setActiveCategory(null)
        musicController.playPlaylist(songs, startIndex)
    }
    fun playOnlineTrackById(videoId: String, title: String? = null, artist: String? = null) {
        recommendationCoordinator.setActiveCategory(null)
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return
        if (!title.isNullOrBlank()) {
            val track = OnlineSong(
                videoId = cleanId,
                title = title,
                artist = artist?.takeIf { it.isNotBlank() } ?: "YouTube Music",
                thumbnailUrl = "https://img.youtube.com/vi/$cleanId/hqdefault.jpg",
                durationMs = 0L,
                streamUrl = "online://$cleanId"
            )
            musicController.playOnlineSongs(listOf(track), 0)
            return
        }
        viewModelScope.launch {
            val resolved = runCatching { innertubeApi.getSongByVideoId(cleanId) }.getOrNull()
            val track = resolved ?: OnlineSong(
                videoId = cleanId,
                title = "Track",
                artist = artist?.takeIf { it.isNotBlank() } ?: "YouTube Music",
                thumbnailUrl = "https://img.youtube.com/vi/$cleanId/hqdefault.jpg",
                durationMs = 0L,
                streamUrl = "online://$cleanId"
            )
            musicController.playOnlineSongs(listOf(track), 0)
        }
    }

    fun playExternalYouTubePlaylist(playlistId: String) {
        recommendationCoordinator.setActiveCategory(null)
        val clean = playlistId.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val browseId = if (clean.startsWith("VL")) clean else "VL$clean"
            val item = InnertubeApi.ExploreShelfItem(
                title = "YouTube Playlist",
                subtitle = "YouTube Music",
                thumbnailUrl = "",
                browseId = browseId,
                playlistId = clean.removePrefix("VL")
            )
            val page = runCatching { innertubeApi.fetchCollectionSongs(item) }.getOrNull()
            if (page != null && page.songs.isNotEmpty()) {
                musicController.playOnlineSongs(page.songs, 0)
            }
        }
    }

    fun searchAndPlayExternalQuery(query: String) {
        recommendationCoordinator.setActiveCategory(null)
        val clean = query.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val page = runCatching { innertubeApi.search(clean, filtered = false) }.getOrNull()
            val songs = page?.songs.orEmpty()
            if (songs.isNotEmpty()) {
                musicController.playOnlineSongs(songs, 0)
            }
        }
    }

    fun playLocalAudioUri(context: android.content.Context, uriString: String) {
        recommendationCoordinator.setActiveCategory(null)
        val clean = uriString.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val app = context.applicationContext
            val song = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val uri = android.net.Uri.parse(clean)
                var title: String? = null
                var artist: String? = null
                var album: String? = null
                var durationMs = 0L
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    if (clean.startsWith("/")) {
                        retriever.setDataSource(clean)
                    } else {
                        retriever.setDataSource(app, uri)
                    }
                    title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
                    artist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    album = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                } catch (_: Throwable) {
                } finally {
                    runCatching { retriever.release() }
                }

                if (title.isNullOrBlank()) {
                    runCatching {
                        app.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (idx >= 0) {
                                    title = cursor.getString(idx)?.substringBeforeLast('.')
                                }
                            }
                        }
                    }
                }

                SongEntity(
                    id = "ext_${clean.hashCode()}",
                    title = title?.takeIf { it.isNotBlank() } ?: "Audio Track",
                    artist = artist?.takeIf { it.isNotBlank() } ?: "Local Audio",
                    album = album?.takeIf { it.isNotBlank() } ?: "External",
                    duration = durationMs.coerceAtLeast(0L),
                    path = clean,
                    albumArt = null,
                    dateAdded = System.currentTimeMillis()
                )
            }
            musicController.playSong(PlayableSong.Local(song))
        }
    }
    fun playQueueIndex(index: Int) = musicController.playQueueIndex(index)
    fun removeFromQueue(index: Int) = musicController.removeFromQueue(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = musicController.moveQueueItem(fromIndex, toIndex)
    fun playNextInQueue(index: Int) = musicController.playNextInQueue(index)
    fun playPause() = musicController.playPause()
    fun skipToNext() = musicController.skipToNext()

    /** Switches playback to a pure category queue when triggered from the Vibe-Check popup. */
    fun switchVibeFromPopup(category: com.myplayer.app.ui.myplayer.MyPlayerVibeCategory) {
        val targetCategory = category.targetSwitchCategory()
        if (targetCategory == null) {
            skipToNext()
            return
        }
        recommendationCoordinator.setActiveCategory(targetCategory)
        viewModelScope.launch {
            val recos = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { aiModel.generateCategoryRecommendations(targetCategory, limit = 35) }
                    .getOrDefault(emptyList())
            }
            if (recos.isNotEmpty()) {
                val onlineSongs = recos.map { song ->
                    OnlineSong(
                        videoId = song.videoId,
                        title = song.title,
                        artist = song.artist,
                        thumbnailUrl = song.thumbnailUrl,
                        durationMs = song.durationMs,
                        durationText = "${song.durationMs / 60000}:${"%02d".format((song.durationMs % 60000) / 1000)}",
                        streamUrl = "online://${song.videoId}"
                    )
                }
                musicController.playOnlineSongs(onlineSongs, 0)
            } else {
                skipToNext()
            }
        }
    }
    fun skipToPrevious() = musicController.skipToPrevious()
    fun seekTo(positionMs: Long) = musicController.seekTo(positionMs)
    fun startSleepTimer(minutes: Int) = musicController.startSleepTimer(
        minutes = minutes,
        fadeOutSeconds = sleepTimerFadeSeconds.value,
        stopAfterCurrentSong = sleepTimerStopAfterSong.value
    )
    fun startEndOfTrackSleepTimer() = musicController.startEndOfTrackSleepTimer(
        fadeOutSeconds = sleepTimerFadeSeconds.value
    )
    fun setSleepTimerFadeSeconds(seconds: Int) {
        viewModelScope.launch { settingsDataStore.setSleepTimerFadeSeconds(seconds) }
    }
    fun setSleepTimerStopAfterSong(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSleepTimerStopAfterSong(enabled) }
    }
    fun cancelSleepTimer() = musicController.cancelSleepTimer()
    fun cycleSleepTimerQuick() {
        val remaining = sleepTimerRemainingSeconds.value
        val isEndOfTrack = sleepTimerPauseWhenSongEnd.value
        when {
            isEndOfTrack -> cancelSleepTimer()
            remaining <= 0L -> startSleepTimer(15)
            remaining <= 15 * 60L -> startSleepTimer(30)
            remaining <= 30 * 60L -> startSleepTimer(45)
            remaining <= 45 * 60L -> startSleepTimer(60)
            else -> startEndOfTrackSleepTimer()
        }
    }

    fun startRadioForCurrentSong() {
        val online = currentOnlineSong.value
        val local = currentSong.value
        val seedVideoId = online?.videoId?.takeIf { it.isNotBlank() }
            ?: local?.videoId?.takeIf { it.isNotBlank() }
            ?: local?.path?.takeIf { it.startsWith("online://") }?.removePrefix("online://")?.takeIf { it.isNotBlank() }
            ?: local?.id?.takeIf { youtubeIdRegex.matches(it) }
        val query = listOfNotNull(
            online?.title ?: local?.title,
            online?.artist ?: local?.artist
        ).joinToString(" ").trim()

        viewModelScope.launch {
            val radioSongs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val resolvedSeedId = seedVideoId ?: if (query.isNotBlank()) {
                    runCatching { innertubeApi.search(query, filtered = true).songs.firstOrNull()?.videoId }.getOrNull()
                } else null

                if (!resolvedSeedId.isNullOrBlank()) {
                    runCatching { innertubeApi.getNextRadioTracks(resolvedSeedId) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            if (radioSongs.isNotEmpty()) {
                if (seedVideoId != null) {
                    musicController.replaceUpcomingOnlineQueue(seedVideoId, radioSongs)
                } else {
                    musicController.playOnlineSongs(radioSongs, 0)
                }
            } else if (query.isNotBlank()) {
                val fallback = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { innertubeApi.search("$query radio mix", filtered = false).songs }.getOrDefault(emptyList())
                }
                if (fallback.isNotEmpty()) {
                    if (seedVideoId != null) {
                        musicController.replaceUpcomingOnlineQueue(seedVideoId, fallback)
                    } else {
                        musicController.playOnlineSongs(fallback, 0)
                    }
                }
            }
        }
    }
    fun toggleShuffle() = musicController.setShuffleEnabled(!musicController.isShuffleOn.value)
    fun cycleRepeatMode() = musicController.cycleRepeatMode()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val isFavorite: StateFlow<Boolean> = combine(currentSong, currentOnlineSong) { local, online ->
        val isLocalDeviceFile = local != null && (
            local.path.startsWith("/") ||
                local.path.startsWith("content://") ||
                local.path.startsWith("file://")
            )
        when {
            isLocalDeviceFile && local != null -> local.id
            online != null && online.videoId.isNotBlank() -> online.videoId
            local != null && !local.videoId.isNullOrBlank() -> local.videoId
            else -> local?.id
        }
    }.flatMapLatest { songId ->
        if (songId != null) {
            musicRepository.isFavorite(songId)
        } else {
            flowOf(false)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun toggleFavorite() {
        val local = currentSong.value
        val online = currentOnlineSong.value
        val isLocalDeviceFile = local != null && (
            local.path.startsWith("/") ||
                local.path.startsWith("content://") ||
                local.path.startsWith("file://")
            )
        val playable = when {
            isLocalDeviceFile && local != null -> PlayableSong.Local(local)
            online != null && online.videoId.isNotBlank() -> PlayableSong.Online(
                id = online.videoId,
                title = online.title.ifBlank { local?.title ?: "Unknown Title" },
                artist = online.artist.ifBlank { local?.artist ?: "Unknown Artist" },
                durationMs = online.durationMs.takeIf { it > 0L } ?: (local?.duration ?: 0L),
                thumbnailUrl = online.thumbnailUrl.ifBlank { local?.albumArt }
            )
            local != null -> PlayableSong.Local(local)
            else -> return
        }

        val currentlyFavorite = isFavorite.value
        viewModelScope.launch {
            musicRepository.toggleFavorite(playable, currentlyFavorite)
        }
    }

    // ── Downloads ───────────────────────────────────────────────────────────
    val downloadedIds: StateFlow<Set<String>> = downloadRepository.getAllDownloads()
        .map { downloads -> downloads.map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    // videoId currently being resolved/queued for download
    private val _resolvingDownloadId = MutableStateFlow<String?>(null)

    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError.asStateFlow()
    fun clearDownloadError() { _downloadError.value = null }

    /**
     * Resolves the downloadable metadata for the currently playing track regardless
     * of whether it was initiated as a direct OnlineSong or mapped as a SongEntity.
     */
    fun getDownloadableTrack(
        online: OnlineSong?,
        local: SongEntity?,
        downloadedSet: Set<String>
    ): OnlineSong? {
        if (online != null && online.videoId.isNotBlank()) {
            return online
        }
        if (local != null) {
            val videoId = local.videoId?.takeIf { it.isNotBlank() }
                ?: if (local.path.startsWith("online://")) {
                    local.path.removePrefix("online://").takeIf { it.isNotBlank() }
                } else null
                ?: if (downloadedSet.contains(local.id)) {
                    local.id
                } else null
                ?: if (local.id.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
                    local.id
                } else null

            if (videoId != null) {
                val streamUrl = if (local.path.startsWith("http://") || local.path.startsWith("https://")) {
                    local.path
                } else null
                return OnlineSong(
                    videoId = videoId,
                    title = local.title,
                    artist = local.artist,
                    thumbnailUrl = local.albumArt ?: "",
                    durationMs = local.duration,
                    streamUrl = streamUrl
                )
            }
        }
        return null
    }

    /** True if any song is currently loaded (canDownload flag for UI). */
    val isCurrentSongOnline: StateFlow<Boolean> = combine(currentOnlineSong, currentSong, downloadedIds) { online, local, _ ->
        online != null || local != null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** True if the currently playing online song is already downloaded. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val isCurrentSongDownloaded: StateFlow<Boolean> =
        combine(currentOnlineSong, currentSong, downloadedIds) { online, local, ids ->
            val track = getDownloadableTrack(online, local, ids)
            track != null && ids.contains(track.videoId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** True while the current online song's download is being resolved or is in progress. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val isCurrentSongDownloading: StateFlow<Boolean> =
        combine(currentOnlineSong, currentSong, downloadRepository.downloadProgress, _resolvingDownloadId) { online, local, progress, resolving ->
            val track = getDownloadableTrack(online, local, downloadedIds.value)
            val id = track?.videoId ?: ""
            id.isNotEmpty() && (resolving == id || progress.containsKey(id))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val youtubeIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")

    /**
     * Resolves the stream URL for the currently playing online song and queues a download.
     * Supports both direct 11-char YouTube IDs and 22-char Spotify IDs (resolving via search & caching).
     */
    fun downloadCurrentSong() {
        val currentLocal = currentSong.value
        val currentOnline = currentOnlineSong.value
        val song = getDownloadableTrack(currentOnline, currentLocal, downloadedIds.value)

        if (song == null) {
            // Track is a pure local file already stored on device storage
            if (currentLocal != null) {
                Log.i("MainViewModel", "[DOWNLOAD] Song '${currentLocal.title}' is pure local storage file")
                _downloadError.value = "This song is already available on your device storage"
            } else {
                Log.w("MainViewModel", "[DOWNLOAD] No downloadable track in Now Playing")
            }
            return
        }

        val rawId = song.videoId
            .removePrefix("online://")
            .removePrefix("spotify:")
            .trim()
        if (rawId.isBlank()) return

        Log.i("MainViewModel", "[DOWNLOAD] Click received for '${song.title}' ($rawId)")

        // Case 3 — Already downloaded
        if (downloadedIds.value.contains(rawId)) {
            Log.i("MainViewModel", "[DOWNLOAD] Song '$rawId' already downloaded, skipping")
            _downloadError.value = "Already downloaded and available offline"
            return
        }

        // Case 2 — Already downloading (prevent duplicate jobs)
        if (_resolvingDownloadId.value == song.videoId || downloadRepository.isDownloading(rawId)) {
            Log.i("MainViewModel", "[DOWNLOAD] Song '$rawId' is already downloading, skipping duplicate")
            return
        }

        _downloadError.value = null
        _resolvingDownloadId.value = song.videoId

        viewModelScope.launch {
            try {
                // Step 1: Check if rawId is already an 11-char YouTube videoId.
                // If it's a 22-char Spotify ID, resolve it to an 11-char YouTube videoId first!
                val realYtId = if (youtubeIdRegex.matches(rawId)) {
                    rawId
                } else {
                    val query = "${song.title} ${song.artist}".trim()
                    val matchedYtId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            innertubeApi.search(query, filtered = true).songs.firstOrNull()?.videoId
                                ?: innertubeApi.search(query, filtered = false).songs.firstOrNull()?.videoId
                        }.getOrNull()
                    }
                    if (!matchedYtId.isNullOrBlank()) {
                        musicRepository.cacheResolvedYoutubeId(
                            originalId = song.videoId,
                            rawSpotifyId = rawId,
                            youtubeVideoId = matchedYtId
                        )
                    }
                    matchedYtId
                }

                if (realYtId.isNullOrBlank()) {
                    val msg = "Download failed: could not match song on YouTube"
                    Log.e("MainViewModel", "[DOWNLOAD] $msg for '${song.title}' ($rawId)")
                    _downloadError.value = msg
                    return@launch
                }

                if (downloadedIds.value.contains(realYtId) || downloadRepository.isDownloaded(realYtId)) {
                    _downloadError.value = "Already downloaded and available offline"
                    return@launch
                }

                // Step 2: Grab stream URL from memory cache (0ms if song is already playing!) or fetch it
                var streamUrl = song.streamUrl?.takeIf { it.startsWith("http") }
                if (streamUrl.isNullOrBlank()) {
                    streamUrl = innertubeApi.getCachedStreamUrl(realYtId)
                }
                if (streamUrl.isNullOrBlank()) {
                    Log.i("MainViewModel", "[DOWNLOAD] Resolving stream URL via InnertubeApi for: $realYtId")
                    streamUrl = innertubeApi.getStreamUrl(realYtId)
                }

                if (streamUrl.isNullOrBlank()) {
                    val msg = "Download failed: no valid media URL"
                    Log.e("MainViewModel", "[DOWNLOAD] $msg for '${song.title}' ($realYtId)")
                    _downloadError.value = msg
                    return@launch
                }

                // Step 3: Start download with the valid 11-char YouTube videoId and streamUrl
                Log.i("MainViewModel", "[DOWNLOAD] Enqueuing download in DownloadRepository for '${song.title}' ($realYtId)")
                val enqueued = downloadRepository.startDownload(
                    song.copy(
                        videoId = realYtId,
                        streamUrl = streamUrl
                    )
                )
                if (!enqueued) {
                    val msg = "Download failed: could not schedule download"
                    Log.e("MainViewModel", "[DOWNLOAD] $msg for '${song.title}' ($realYtId)")
                    _downloadError.value = msg
                }
            } catch (e: com.myplayer.app.data.online.YouTubeStreamBlockedException) {
                val msg = com.myplayer.app.playback.userErrorMessage("This track can't be downloaded right now.", e)
                Log.e("MainViewModel", "[DOWNLOAD] $msg for '${song.title}' ($rawId)", e)
                _downloadError.value = msg
            } catch (e: Exception) {
                val msg = com.myplayer.app.playback.userErrorMessage("Download failed. Please try again.", e)
                Log.e("MainViewModel", "[DOWNLOAD] $msg for '${song.title}' ($rawId)", e)
                _downloadError.value = msg
            } finally {
                if (_resolvingDownloadId.value == song.videoId) {
                    _resolvingDownloadId.value = null
                }
            }
        }
    }

    fun removeCurrentSongDownload() {
        val song = getDownloadableTrack(currentOnlineSong.value, currentSong.value, downloadedIds.value) ?: return
        Log.i("MainViewModel", "[DOWNLOAD] Removing download for '${song.title}' (${song.videoId})")
        viewModelScope.launch {
            downloadRepository.deleteDownloadById(song.videoId)
        }
    }

    /**
     * Downloads and exports the currently playing song as a standalone user-accessible
     * .mp3 or .m4a audio file in the device's Downloads/MyPlayer & Music/MyPlayer folder.
     */
    fun exportCurrentSongAsFile(formatExt: String = "mp3") {
        val currentLocal = currentSong.value
        val currentOnline = currentOnlineSong.value
        val song = getDownloadableTrack(currentOnline, currentLocal, downloadedIds.value)
            ?: currentLocal?.let {
                OnlineSong(
                    videoId = it.videoId ?: it.id,
                    title = it.title,
                    artist = it.artist,
                    thumbnailUrl = it.albumArt ?: "",
                    durationMs = it.duration,
                    streamUrl = it.path
                )
            }
            ?: return

        val extLabel = formatExt.uppercase()
        _downloadError.value = "Saving '${song.title}' as .$extLabel to device storage..."

        viewModelScope.launch {
            try {
                val rawId = song.videoId.removePrefix("online://").removePrefix("spotify:").trim()
                var streamOrLocalPath = song.streamUrl
                var realYtId = rawId

                val alreadyLocal = !streamOrLocalPath.isNullOrBlank() &&
                    (streamOrLocalPath.startsWith("/") || streamOrLocalPath.startsWith("content://") || streamOrLocalPath.startsWith("file://"))

                if (!alreadyLocal && !downloadRepository.isDownloaded(rawId)) {
                    if (!youtubeIdRegex.matches(rawId)) {
                        val query = "${song.title} ${song.artist}".trim()
                        val matchedYtId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                innertubeApi.search(query, filtered = true).songs.firstOrNull()?.videoId
                                    ?: innertubeApi.search(query, filtered = false).songs.firstOrNull()?.videoId
                            }.getOrNull()
                        }
                        if (!matchedYtId.isNullOrBlank()) {
                            realYtId = matchedYtId
                        }
                    }
                    if (streamOrLocalPath.isNullOrBlank() || !streamOrLocalPath.startsWith("http")) {
                        streamOrLocalPath = innertubeApi.getCachedStreamUrl(realYtId)
                            ?: innertubeApi.getStreamUrl(realYtId)
                    }
                }

                val res = downloadRepository.exportSongToDeviceStorage(
                    song.copy(videoId = realYtId, streamUrl = streamOrLocalPath),
                    formatExt = formatExt
                )
                res.onSuccess { savedLocation ->
                    _downloadError.value = "Saved $extLabel to: $savedLocation"
                }.onFailure { err ->
                    _downloadError.value = com.myplayer.app.playback.userErrorMessage("Failed to save $extLabel file.", err)
                }
            } catch (e: Exception) {
                _downloadError.value = com.myplayer.app.playback.userErrorMessage("Failed to save $extLabel file.", e)
            }
        }
    }
}