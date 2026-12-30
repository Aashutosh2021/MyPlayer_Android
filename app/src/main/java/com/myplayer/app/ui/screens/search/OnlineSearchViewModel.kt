package com.myplayer.app.ui.screens.search

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.myplayer.app.data.artist.ArtistInfo
import com.myplayer.app.data.artist.ArtistSearchRepository
import com.myplayer.app.data.local.dao.PlayedSongHistoryDao
import com.myplayer.app.data.local.entity.PlayedSongHistoryEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.repository.DownloadRepository
import com.myplayer.app.data.repository.MusicRepository
import com.myplayer.app.data.repository.OnlineSearchRepository
import com.myplayer.app.data.repository.PlayableSong
import com.myplayer.app.playback.MusicController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class OnlineSearchViewModel @Inject constructor(
    private val searchRepository: OnlineSearchRepository,
    private val downloadRepository: DownloadRepository,
    val innertubeApi: InnertubeApi,
    val musicController: MusicController,
    private val musicRepository: MusicRepository,
    private val playedSongHistoryDao: PlayedSongHistoryDao,
    val artistSearchRepository: ArtistSearchRepository,
    private val recommendationCoordinator: com.myplayer.app.data.recommendation.RecommendationCoordinator
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _isLoadingStream = MutableStateFlow<String?>(null) // videoId currently loading
    val isLoadingStream: StateFlow<String?> = _isLoadingStream.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()
 
    val downloadProgress: StateFlow<Map<String, Int>> = downloadRepository.downloadProgress

    val playlists = musicRepository.getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addSongToPlaylist(playlistId: Long, song: OnlineSong) {
        viewModelScope.launch {
            val playable = PlayableSong.Online(
                id = song.videoId,
                title = song.title,
                artist = song.artist,
                durationMs = song.durationMs,
                thumbnailUrl = song.thumbnailUrl
            )
            musicRepository.addSongToPlaylist(playlistId, playable, -1)
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songs: List<OnlineSong>) {
        viewModelScope.launch {
            for (song in songs) {
                val playable = PlayableSong.Online(
                    id = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMs,
                    thumbnailUrl = song.thumbnailUrl
                )
                musicRepository.addSongToPlaylist(playlistId, playable, -1)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val searchResults: Flow<PagingData<OnlineSong>> = _query
        .map { it.trim() }
        .debounce(400)
        .distinctUntilChanged()
        .filter { it.length >= 2 }
        .flatMapLatest { q -> searchRepository.search(q) }
        .cachedIn(viewModelScope)

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val matchingArtists: StateFlow<List<ArtistInfo>> = _query
        .map { it.trim() }
        .debounce(350)
        .distinctUntilChanged()
        .flatMapLatest { q ->
            flow {
                if (q.length < 2 || InnertubeApi.extractYouTubeVideoId(q) != null) {
                    emit(emptyList())
                } else {
                    val artists = runCatching {
                        artistSearchRepository.search(q, limit = 6)
                    }.getOrNull().orEmpty()
                        .distinctBy { it.name.trim().lowercase() }
                    emit(artists)
                }
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSearches = searchRepository.getRecentSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Track which songs are already downloaded
        viewModelScope.launch {
            downloadRepository.getAllDownloads().collect { downloads ->
                _downloadedIds.value = downloads.map { it.id }.toSet()
            }
        }
        // Save settled search queries automatically even if the user doesn't press the keyboard Search key
        @OptIn(FlowPreview::class)
        viewModelScope.launch(Dispatchers.IO) {
            _query
                .map { it.trim() }
                .debounce(1800)
                .distinctUntilChanged()
                .filter { it.length >= 2 }
                .collect { settled ->
                    if (!StudioRuntimeBridge.snapshot.pauseSearchHistory) {
                        runCatching { searchRepository.saveSearch(settled) }
                    }
                }
        }
    }

    fun onQueryChange(q: String) {
        _query.value = q
    }

    private fun persistCurrentQueryIfNeeded(explicitQuery: String? = null) {
        if (StudioRuntimeBridge.snapshot.pauseSearchHistory) return
        val q = (explicitQuery ?: _query.value).trim()
        if (q.length < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { searchRepository.saveSearch(q) }
        }
    }

    fun onSearch(q: String) {
        val trimmed = q.trim()
        if (trimmed.isBlank()) return
        _query.value = trimmed
        persistCurrentQueryIfNeeded(trimmed)
    }

    fun deleteRecentSearch(query: String) {
        viewModelScope.launch {
            searchRepository.deleteSearch(query)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch(Dispatchers.IO) {
            searchRepository.clearAllSearches()
        }
    }

    /**
     * Resolves the stream URL and plays the song immediately,
     * queueing remaining search results so playback advances continuously.
     */
    fun playNext(song: OnlineSong) {
        musicController.playOnlineSongNext(song)
    }

    fun addToQueue(song: OnlineSong) {
        musicController.addOnlineSongToQueue(song)
    }

    fun playSongFromSearch(song: OnlineSong, contextSongs: List<OnlineSong> = emptyList()) {
        recommendationCoordinator.setActiveCategory(null)
        persistCurrentQueryIfNeeded()
        viewModelScope.launch {
            _isLoadingStream.value = song.videoId
            try {
                // Record in played history
                withContext(Dispatchers.IO) {
                    playedSongHistoryDao.insertOrUpdate(
                        PlayedSongHistoryEntity(
                            id = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            thumbnailUrl = song.thumbnailUrl,
                            durationMs = song.durationMs,
                            isOnline = true,
                            playedAt = System.currentTimeMillis()
                        )
                    )
                }

                if (contextSongs.isNotEmpty()) {
                    // Compose the queue in the selected song's context so next track
                    // continues the vibe, not the next same-title YouTube search result.
                    val (orderedList, index) = SearchQueueComposer.compose(song, contextSongs)
                    musicController.playOnlineSongs(orderedList, index)
                    extendQueueWithRadio(song, orderedList.drop(1))
                } else {
                    musicController.playOnlineSong(song)
                    extendQueueWithRadio(song, emptyList())
                }
            } catch (e: com.myplayer.app.data.online.YouTubeStreamBlockedException) {
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("This track isn't available right now.", e)
            } catch (e: Exception) {
                Log.e("OnlineSearchViewModel", "Stream failed", e)
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("Couldn't play this song. Please try again.", e)
            } finally {
                _isLoadingStream.value = null
            }
        }
    }

    /**
     * After playback has started, swap the upcoming part of the queue for YouTube Music's radio of
     * the selected song (vibe-matched by YouTube), vetted by [SearchQueueComposer]. The first song
     * is never delayed by this; on any failure the search-based queue simply stays.
     */
    private var radioExtensionJob: kotlinx.coroutines.Job? = null

    private fun extendQueueWithRadio(seed: OnlineSong, vettedSearch: List<OnlineSong>) {
        radioExtensionJob?.cancel()
        radioExtensionJob = viewModelScope.launch {
            try {
                val radio = withContext(Dispatchers.IO) { innertubeApi.getNextRadioTracks(seed.videoId) }
                if (radio.isEmpty()) return@launch
                val tail = SearchQueueComposer.composeRadioTail(seed, radio, vettedSearch)
                if (tail.isNotEmpty()) musicController.replaceUpcomingOnlineQueue(seed.videoId, tail)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OnlineSearchViewModel", "Radio queue extension failed", e)
            }
        }
    }

    fun streamSong(song: OnlineSong) {
        playSongFromSearch(song, emptyList())
    }

    /**
     * Plays a track directly from the Artist Hub while strictly preserving the Artist Hub's
     * exact song list order (no SearchQueueComposer reordering and no YouTube Radio replacement),
     * so the next song is always the next song in the Artist Hub list.
     */
    /** Plays a pure category/mood/genre list without SearchQueueComposer or YouTube Radio mixing. */
    fun playCategorySongs(songs: List<OnlineSong>, startIndex: Int, category: String) {
        if (songs.isEmpty()) return
        radioExtensionJob?.cancel()
        recommendationCoordinator.setActiveCategory(category)
        val clampedIndex = startIndex.coerceIn(0, songs.size - 1)
        val mapped = songs.map { s ->
            if (s.streamUrl.isNullOrBlank()) s.copy(streamUrl = "online://${s.videoId}") else s
        }
        musicController.playOnlineSongs(mapped, clampedIndex)
    }

    fun playSongFromArtistHub(song: OnlineSong, artistSongs: List<OnlineSong>) {
        radioExtensionJob?.cancel()
        recommendationCoordinator.setActiveCategory(null)
        viewModelScope.launch {
            _isLoadingStream.value = song.videoId
            try {
                withContext(Dispatchers.IO) {
                    playedSongHistoryDao.insertOrUpdate(
                        PlayedSongHistoryEntity(
                            id = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            thumbnailUrl = song.thumbnailUrl,
                            durationMs = song.durationMs,
                            isOnline = true,
                            playedAt = System.currentTimeMillis()
                        )
                    )
                }

                val baseList = artistSongs.ifEmpty { listOf(song) }
                val startIndex = baseList.indexOfFirst { it.videoId == song.videoId }.let { idx ->
                    if (idx >= 0) idx else 0
                }
                musicController.playOnlineSongs(baseList, startIndex)
            } catch (e: com.myplayer.app.data.online.YouTubeStreamBlockedException) {
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("This track isn't available right now.", e)
            } catch (e: Exception) {
                Log.e("OnlineSearchViewModel", "Artist Hub stream failed", e)
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("Couldn't play this song. Please try again.", e)
            } finally {
                _isLoadingStream.value = null
            }
        }
    }

    fun playArtistSongs(songs: List<OnlineSong>, shuffle: Boolean) {
        if (songs.isEmpty()) return
        val ordered = if (shuffle) songs.shuffled() else songs
        playSongFromArtistHub(ordered.first(), ordered)
    }

    /**
     * Resolves the stream URL and then queues a download.
     */
    fun downloadSong(song: OnlineSong) {
        persistCurrentQueryIfNeeded()
        viewModelScope.launch {
            Log.i("DOWNLOAD_DEBUG", "DOWNLOAD BUTTON CLICKED for: ${song.title} (${song.videoId})")
            if (downloadRepository.isDownloaded(song.videoId)) {
                Log.i("DOWNLOAD_DEBUG", "Already downloaded, skipping")
                _errorMessage.value = "Already available offline"
                return@launch
            }

            _isLoadingStream.value = song.videoId + "_dl"
            try {
                Log.i("DOWNLOAD_DEBUG", "Resolving stream URL...")
                val url = innertubeApi.getStreamUrl(song.videoId)
                if (url != null) {
                    Log.i("DOWNLOAD_DEBUG", "STREAM URL RECEIVED: ${url.take(80)}...")
                    val started = downloadRepository.startDownload(song.copy(streamUrl = url))
                    if (started) {
                        Log.i("DOWNLOAD_DEBUG", "Foreground download service started for ${song.title}")
                    } else {
                        Log.e("DOWNLOAD_DEBUG", "Failed to start download service for ${song.title}")
                        _errorMessage.value = "Could not start download for '${song.title}'"
                    }
                } else {
                    Log.e("DOWNLOAD_DEBUG", "Stream URL was NULL")
                    _errorMessage.value = "Could not resolve download URL for '${song.title}'"
                }
            } catch (e: com.myplayer.app.data.online.YouTubeStreamBlockedException) {
                Log.e("DOWNLOAD_DEBUG", "YouTube blocked: ${e.message}")
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("This track can't be downloaded right now.", e)
            } catch (e: Exception) {
                Log.e("DOWNLOAD_DEBUG", "Download resolution FAILED", e)
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("Download failed. Please try again.", e)
            } finally {
                _isLoadingStream.value = null
            }
        }
    }

    fun clearError() { _errorMessage.value = null }

    fun deleteDownload(videoId: String) {
        viewModelScope.launch {
            downloadRepository.deleteDownloadById(videoId)
        }
    }

    fun exportSongAsFile(song: OnlineSong, formatExt: String = "mp3") {
        viewModelScope.launch {
            val extLabel = formatExt.uppercase()
            _errorMessage.value = "Saving '${song.title}' as .$extLabel to device storage..."
            _isLoadingStream.value = song.videoId + "_dl"
            try {
                val url = if (downloadRepository.isDownloaded(song.videoId)) {
                    song.streamUrl
                } else {
                    innertubeApi.getCachedStreamUrl(song.videoId) ?: innertubeApi.getStreamUrl(song.videoId)
                }
                val res = downloadRepository.exportSongToDeviceStorage(
                    song.copy(streamUrl = url),
                    formatExt = formatExt
                )
                res.onSuccess { savedLoc ->
                    _errorMessage.value = "Saved $extLabel to: $savedLoc"
                }.onFailure { err ->
                    _errorMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to save $extLabel file.", err)
                }
            } catch (e: Exception) {
                _errorMessage.value = com.myplayer.app.playback.userErrorMessage("Failed to save $extLabel file.", e)
            } finally {
                _isLoadingStream.value = null
            }
        }
    }
}


