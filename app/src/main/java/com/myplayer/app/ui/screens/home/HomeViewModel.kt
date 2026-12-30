package com.myplayer.app.ui.screens.home

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myplayer.app.data.local.datastore.SettingsDataStore
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.recognize.ShazamRecognizer
import com.myplayer.app.data.recommendation.RecommendationCoordinator
import com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel
import com.myplayer.app.data.recommendation.model.RecommendationSong
import com.myplayer.app.data.repository.DownloadRepository
import com.myplayer.app.data.repository.MusicRepository
import com.myplayer.app.data.repository.RecentHistoryRepository
import com.myplayer.app.playback.MusicController
import com.myplayer.app.ui.screens.search.SearchQueueComposer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MusicRepository,
    val musicController: MusicController,
    private val settingsDataStore: SettingsDataStore,
    private val downloadRepository: DownloadRepository,
    private val recommendationCoordinator: RecommendationCoordinator,
    private val recentHistoryRepository: RecentHistoryRepository,
    val innertubeApi: InnertubeApi,
    private val aiModel: OnDeviceMusicAiModel,
    val spotifyManager: com.myplayer.app.data.spotify.SpotifyIntegrationManager,
    val youtubeManager: com.myplayer.app.data.youtube.YouTubeIntegrationManager,
    val shazamRecognizer: ShazamRecognizer,
    private val playedSongHistoryDao: com.myplayer.app.data.local.dao.PlayedSongHistoryDao,
    private val playbackEventBus: com.myplayer.app.playback.PlaybackEventBus
) : ViewModel() {


    val selectedCategory = MutableStateFlow("All")

    val isSpotifyLoggedIn = spotifyManager.isLoggedIn
    val spotifyUsername = spotifyManager.username
    val isSpotifySyncing = spotifyManager.isSyncing

    val isYouTubeLoggedIn = youtubeManager.isLoggedIn
    val youtubeUsername = youtubeManager.username
    val isYouTubeSyncing = youtubeManager.isSyncing

    private var aiTrainingJob: Job? = null

    private val _showTasteOnboarding = MutableStateFlow(!aiModel.hasCompletedTasteOnboarding())
    val showTasteOnboarding: StateFlow<Boolean> = _showTasteOnboarding.asStateFlow()

    private val _selectedLanguages = MutableStateFlow(aiModel.getSelectedLanguages())
    val selectedLanguages: StateFlow<Set<String>> = _selectedLanguages.asStateFlow()

    private val _selectedGenres = MutableStateFlow(aiModel.getSelectedGenres())
    val selectedGenres: StateFlow<Set<String>> = _selectedGenres.asStateFlow()

    private val _selectedArtists = MutableStateFlow(aiModel.getSelectedArtists())
    val selectedArtists: StateFlow<Set<String>> = _selectedArtists.asStateFlow()

    fun openTasteSelector() {
        _selectedLanguages.value = aiModel.getSelectedLanguages()
        _selectedGenres.value = aiModel.getSelectedGenres()
        _selectedArtists.value = aiModel.getSelectedArtists()
        _showTasteOnboarding.value = true
    }

    fun dismissTasteSelector() {
        _showTasteOnboarding.value = false
    }

    fun saveUserTastePreferences(
        languages: Set<String>,
        genres: Set<String>,
        artists: Set<String>
    ) {
        _selectedLanguages.value = languages
        _selectedGenres.value = genres
        _selectedArtists.value = artists
        _showTasteOnboarding.value = false
        viewModelScope.launch(Dispatchers.IO) {
            aiModel.saveUserTasteProfile(languages, genres, artists)
            // Refresh Home feed and World Trending Hotlist according to new taste (keep pure category lists isolated)
            launch { refreshAiRecommendations() }
            launch { refreshTrendingMusic() }
        }
    }

    private val _categoryRecommendations = MutableStateFlow<Map<String, List<RecommendationSong>>>(emptyMap())

    private val _aiRecommendations = MutableStateFlow<List<RecommendationSong>>(emptyList())

    val recommendations: StateFlow<List<RecommendationSong>> = combine(
        selectedCategory,
        _aiRecommendations,
        _categoryRecommendations,
        recommendationCoordinator.queueState
    ) { category, aiList, catMap, liveQueue ->
        val raw = if (category == "All") {
            aiList.ifEmpty { liveQueue }
        } else {
            catMap[category] ?: emptyList()
        }
        raw.filter { reco ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = reco.videoId,
                artist = reco.artist,
                isExplicit = reco.metadata["isExplicit"] == "true",
                isVideo = reco.metadata["isVideo"] == "true",
                durationSec = if (reco.durationMs > 0L) (reco.durationMs / 1000L).toInt() else null
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isLoadingRecommendations = MutableStateFlow(true)
    val isLoadingRecommendations: StateFlow<Boolean> = _isLoadingRecommendations.asStateFlow()

    private val _feedGeneration = MutableStateFlow(0)
    val feedGeneration: StateFlow<Int> = _feedGeneration.asStateFlow()

    private val _hotlistSongs = MutableStateFlow<List<RecommendationSong>>(emptyList())
    val hotlistSongs: StateFlow<List<RecommendationSong>> = _hotlistSongs.asStateFlow()

    private val _isLoadingHotlist = MutableStateFlow(true)
    val isLoadingHotlist: StateFlow<Boolean> = _isLoadingHotlist.asStateFlow()

    val userName: StateFlow<String> = settingsDataStore.userName
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val isDarkMode: StateFlow<Boolean> = settingsDataStore.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun toggleDarkMode() {
        viewModelScope.launch {
            settingsDataStore.setDarkMode(!isDarkMode.value)
        }
    }

    private val downloadedEntities: Flow<List<SongEntity>> = downloadRepository.getAllDownloads()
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

    val recentSongs: StateFlow<List<SongEntity>> = combine(
        playedSongHistoryDao.getPlayedHistory(0L),
        downloadedEntities
    ) { played, downloaded ->
        val downloadedById = downloaded.associateBy { it.id }
        val playedEntities = played.map { h ->
            val local = downloadedById[h.id]
            SongEntity(
                id = h.id,
                title = h.title,
                artist = h.artist,
                album = local?.album ?: if (h.isOnline) "Online" else "History",
                duration = if (h.durationMs > 0L) h.durationMs else (local?.duration ?: 0L),
                path = local?.path ?: if (h.isOnline) "online://${h.id}" else h.id,
                albumArt = h.thumbnailUrl?.takeIf { it.isNotBlank() } ?: local?.albumArt,
                dateAdded = h.playedAt,
                videoId = if (h.isOnline) h.id else local?.videoId
            )
        }
        (playedEntities + downloaded)
            .distinctBy { it.id }
            .filter { s ->
                !StudioRuntimeBridge.isTrackBlocked(
                    id = s.videoId ?: s.id,
                    artist = s.artist,
                    durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayed: StateFlow<List<SongEntity>> = repository.getMostPlayedSongs()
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

    val favoriteSongs: StateFlow<List<SongEntity>> = repository.getFavoriteSongs()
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

    val allSongs: StateFlow<List<SongEntity>> = downloadedEntities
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

    val deviceLocalSongs: StateFlow<List<SongEntity>> = repository.getAllSongs()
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
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val displayedDownloadedSongs: StateFlow<List<SongEntity>> = combine(
        selectedCategory,
        downloadedEntities
    ) { category, songs ->
        val allowed = songs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null
            )
        }
        if (category == "All") {
            allowed
        } else {
            val keywords = getGenreKeywords(category)
            allowed.filter { song ->
                val text = "${song.title} ${song.artist} ${song.album}".lowercase()
                keywords.any { kw -> text.contains(kw) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentSong = musicController.currentSong
    val isPlaying = musicController.isPlaying

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val current = settingsDataStore.userName.first()
            if (current.isBlank()) {
                val savedName = context.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE)
                    .getString("username", "") ?: ""
                if (savedName.isNotBlank()) {
                    settingsDataStore.setUserName(savedName)
                }
            }
        }

        // 1. Load initial Home recommendations & World Trending Hotlist in parallel
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val recentPlayed = playedSongHistoryDao.getPlayedHistory(0L).first()
                if (recentPlayed.isNotEmpty()) {
                    aiModel.syncPlayedHistorySignals(recentPlayed)
                }
            }
            launch {
                refreshAiRecommendations()
                val topIds = _aiRecommendations.value.take(6).map { it.videoId }
                if (topIds.isNotEmpty()) {
                    innertubeApi.prefetchVisibleStreams(topIds)
                }
            }
            launch {
                refreshTrendingMusic()
            }
        }

        // 2. Sync local library signals on IO thread after 2 seconds
        viewModelScope.launch(Dispatchers.IO) {
            delay(2_000L)
            combine(mostPlayed, favoriteSongs, downloadedEntities) { most, fav, down ->
                val favIds = fav.map { it.id }.toSet()
                val allSongsList = (fav + most + down).distinctBy { it.id }
                allSongsList to favIds
            }.collect { (localSignals, favIds) ->
                if (localSignals.isNotEmpty()) {
                    aiModel.syncLibrarySignals(localSignals, favIds)
                }
            }
        }

        // 3. Background Spotify & YouTube Music sync (delayed 4s so it NEVER slows down app startup)
        viewModelScope.launch(Dispatchers.IO) {
            delay(4_000L)
            var shouldRefresh = false
            if (spotifyManager.isLoggedIn.value) {
                runCatching { spotifyManager.syncSpotifyTasteIntoAi() }
                shouldRefresh = true
            }
            if (youtubeManager.isLoggedIn.value) {
                runCatching { youtubeManager.syncYouTubeTasteIntoAi() }
                shouldRefresh = true
            }
            if (shouldRefresh) {
                refreshAiRecommendations()
            }
        }

        // 4. Observe played song — WAIT 4 SECONDS after click before doing ANY AI, Spotify or YouTube work!
        viewModelScope.launch {
            combine(
                musicController.currentSong,
                musicController.currentOnlineSong
            ) { local, online ->
                when {
                    online != null -> arrayOf(online.videoId, online.title, online.artist, online.durationMs.toString())
                    local != null -> arrayOf(local.videoId ?: local.id, local.title, local.artist, local.duration.toString())
                    else -> null
                }
            }.collect { played ->
                if (played != null && played[0].isNotBlank()) {
                    val playedId = played[0]
                    val playedTitle = played[1]
                    val playedArtist = played[2]
                    val playedDur = played[3].toLongOrNull() ?: 0L

                    aiTrainingJob?.cancel()
                    aiTrainingJob = viewModelScope.launch(Dispatchers.IO) {
                        delay(4_000L)
                        // Keep explicit category playback completely separate from user taste learning.
                        if (recommendationCoordinator.getActiveCategory() != null) {
                            return@launch
                        }

                        aiModel.onSongTransition(
                            videoId = playedId,
                            title = playedTitle,
                            artist = playedArtist,
                            durationMs = playedDur
                        )

                        if (spotifyManager.isLoggedIn.value || youtubeManager.isLoggedIn.value) {
                            delay(8_000L)
                            val stillPlayingSame =
                                (musicController.currentOnlineSong.value?.title == playedTitle) ||
                                (musicController.currentSong.value?.title == playedTitle)

                            if (stillPlayingSame) {
                                var updatedRecos = false
                                if (spotifyManager.isLoggedIn.value) {
                                    val newSpotifyRecos = spotifyManager.reportPlayedSongAndFetchSpotifyRecommendations(
                                        title = playedTitle,
                                        artist = playedArtist,
                                        syncToSpotifyLibrary = true
                                    )
                                    if (newSpotifyRecos.isNotEmpty()) updatedRecos = true
                                }
                                if (youtubeManager.isLoggedIn.value) {
                                    val newYtRecos = youtubeManager.reportPlayedSongAndFetchYouTubeRecommendations(
                                        videoId = playedId,
                                        title = playedTitle,
                                        artist = playedArtist
                                    )
                                    if (newYtRecos.isNotEmpty()) updatedRecos = true
                                }
                                if (updatedRecos) {
                                    refreshAiRecommendations()
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Periodic auto-refresh every 15 minutes
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(15 * 60 * 1000L)
                runCatching { refreshAiRecommendations() }
            }
        }

        // 6. Real-time explicit skip learning (Next button / notification skip)
        viewModelScope.launch(Dispatchers.IO) {
            playbackEventBus.events.collect { event ->
                if (event is com.myplayer.app.playback.PlaybackEvent.SongSkipped) {
                    aiModel.onExplicitSkip(event.songId)
                }
            }
        }
    }

    fun syncSpotifyTasteAndRefresh() {
        viewModelScope.launch {
            spotifyManager.syncSpotifyTasteIntoAi()
            refreshAiRecommendations()
        }
    }

    fun syncYouTubeTasteAndRefresh() {
        viewModelScope.launch {
            youtubeManager.syncYouTubeTasteIntoAi()
            refreshAiRecommendations()
        }
    }

    fun refreshTrendingMusic() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingHotlist.value = true
            try {
                val topLimit = StudioRuntimeBridge.snapshot.topSize.coerceIn(10, 500)
                val worldTrending = aiModel.generateWorldTrendingHotlist(limit = topLimit)
                    .filter { reco ->
                        !StudioRuntimeBridge.isTrackBlocked(
                            id = reco.videoId,
                            artist = reco.artist,
                            isExplicit = reco.metadata["isExplicit"] == "true",
                            isVideo = reco.metadata["isVideo"] == "true",
                            durationSec = if (reco.durationMs > 0L) (reco.durationMs / 1000L).toInt() else null
                        )
                    }
                if (worldTrending.isNotEmpty()) {
                    _hotlistSongs.value = worldTrending
                    innertubeApi.prefetchVisibleStreams(worldTrending.take(2).map { it.videoId })
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error in HomeViewModel", e)
            } finally {
                _isLoadingHotlist.value = false
            }
        }
    }

    private var homeRefreshJob: kotlinx.coroutines.Job? = null
    private var homeRadioExtendJob: kotlinx.coroutines.Job? = null

    fun refreshHomeFeed() {
        homeRefreshJob?.cancel()
        homeRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            _isLoadingRecommendations.value = true
            try {
                // 1. Analyze latest listening history (online + offline) before generating a fresh mix
                runCatching {
                    val recentPlayed = playedSongHistoryDao.getPlayedHistory(0L).first()
                    if (recentPlayed.isNotEmpty()) {
                        aiModel.syncPlayedHistorySignals(recentPlayed)
                    }
                }
                // 2. Refresh YouTube Music personalized seeds if logged in (bounded timeout)
                if (youtubeManager.isLoggedIn.value) {
                    runCatching {
                        kotlinx.coroutines.withTimeoutOrNull(3_500L) {
                            youtubeManager.syncYouTubeTasteIntoAi()
                        }
                    }
                }
                // 3. Re-fetch AI feed and active pure category if open (no taste mixed into category)
                val activeCategory = selectedCategory.value
                val aiJob = launch { refreshAiRecommendations(forceRefresh = true, manageLoadingState = false) }
                val categoryJob = if (activeCategory != "All") {
                    launch {
                        runCatching {
                            val freshCat = aiModel.generateCategoryRecommendations(activeCategory, limit = 35)
                            if (freshCat.isNotEmpty()) {
                                _categoryRecommendations.value = _categoryRecommendations.value + (activeCategory to freshCat)
                            }
                        }
                    }
                } else null
                val hotlistJob = launch {
                    _isLoadingHotlist.value = true
                    try {
                        val topLimit = StudioRuntimeBridge.snapshot.topSize.coerceIn(10, 500)
                        val worldTrending = aiModel.generateWorldTrendingHotlist(limit = topLimit)
                            .filter { reco ->
                                !StudioRuntimeBridge.isTrackBlocked(
                                    id = reco.videoId,
                                    artist = reco.artist,
                                    isExplicit = reco.metadata["isExplicit"] == "true",
                                    isVideo = reco.metadata["isVideo"] == "true",
                                    durationSec = if (reco.durationMs > 0L) (reco.durationMs / 1000L).toInt() else null
                                )
                            }
                        if (worldTrending.isNotEmpty()) {
                            _hotlistSongs.value = worldTrending
                            innertubeApi.prefetchVisibleStreams(worldTrending.take(2).map { it.videoId })
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("HomeViewModel", "Error refreshing hotlist", e)
                    } finally {
                        _isLoadingHotlist.value = false
                    }
                }
                aiJob.join()
                categoryJob?.join()
                hotlistJob.join()
                _feedGeneration.update { it + 1 }
            } finally {
                _isLoadingRecommendations.value = false
            }
        }
    }

    private suspend fun refreshAiRecommendations(
        forceRefresh: Boolean = false,
        manageLoadingState: Boolean = true
    ) {
        if (manageLoadingState) _isLoadingRecommendations.value = true
        try {
            val list = aiModel.generateRecommendations(limit = 45, forceRefresh = forceRefresh)
            if (list.isNotEmpty()) {
                _aiRecommendations.value = list
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("HomeViewModel", "Error in HomeViewModel", e)
        } finally {
            if (manageLoadingState) _isLoadingRecommendations.value = false
        }
    }

    fun selectCategory(category: String) {
        selectedCategory.value = category
        if (category == "All") return
        if (_categoryRecommendations.value.containsKey(category)) return

        viewModelScope.launch {
            _isLoadingRecommendations.value = true
            try {
                val results = aiModel.generateCategoryRecommendations(category, limit = 35)
                _categoryRecommendations.value = _categoryRecommendations.value + (category to results)
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error in HomeViewModel", e)
            } finally {
                _isLoadingRecommendations.value = false
            }
        }
    }

    private fun getGenreKeywords(category: String): List<String> = when (category.lowercase()) {
        "deep focus", "focus" -> listOf("focus", "ambient", "drone", "study", "lofi", "lo-fi", "instrumental", "calm", "binaural", "relax")
        "acoustic chill", "relax" -> listOf("acoustic", "guitar", "unplugged", "folk", "indie", "warm", "strings", "chill", "vocal")
        "late night", "sleep" -> listOf("night", "synthwave", "electro", "retro", "midnight", "drive", "dark", "neon", "after hours", "sleep")
        "discoveries", "energize" -> listOf("discover", "indie", "new", "fresh", "rising", "alt", "underground", "gems", "energy")
        "party" -> listOf("party", "dance", "club", "dj", "remix", "edm", "disco", "celebration", "fest", "bass", "electro", "house", "groove", "rave")
        "blues", "romance" -> listOf("blues", "soul", "jazz", "r&b", "rhythm", "acoustic", "guitar", "swing", "love", "romance")
        "sad" -> listOf("sad", "slow", "cry", "broken", "heartbreak", "tear", "alone", "lonely", "dark", "pain", "melancholy", "grief")
        "hip hop" -> listOf("hip hop", "hiphop", "rap", "trap", "flow", "rhyme", "drank", "drill", "freestyle", "cypher", "mc")
        "chill" -> listOf("chill", "lofi", "lo-fi", "relax", "calm", "peace", "ambient", "meditation", "sleep", "soft", "breeze", "easy")
        "workout" -> listOf("workout", "gym", "fitness", "run", "running", "energy", "power", "motivation", "hard", "pump", "training", "beast")
        "pop" -> listOf("pop", "hit", "summer", "dance", "upbeat", "mainstream", "billboard", "chart", "star")
        else -> listOf(category.lowercase())
    }

    fun playCategory(category: String, onStartPlaying: () -> Unit = {}) {
        selectCategory(category)
        viewModelScope.launch {
            val cached = _categoryRecommendations.value[category]
            val songsToPlay = if (!cached.isNullOrEmpty()) {
                cached
            } else {
                try {
                    aiModel.generateCategoryRecommendations(category, limit = 35).also { fetched ->
                        if (fetched.isNotEmpty()) {
                            _categoryRecommendations.update { it + (category to fetched) }
                        }
                    }
                } catch (e: Exception) {
                    emptyList()
                }
            }
            if (songsToPlay.isNotEmpty()) {
                playCategoryRecommendations(songsToPlay, 0, category)
                withContext(Dispatchers.Main) {
                    onStartPlaying()
                }
            }
        }
    }

    fun setUserName(name: String) {
        viewModelScope.launch {
            settingsDataStore.setUserName(name)
        }
    }

    fun playSong(songs: List<SongEntity>, startIndex: Int) {
        recommendationCoordinator.setActiveCategory(null)
        musicController.playSongs(songs, startIndex)
        val song = songs.getOrNull(startIndex) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.incrementPlayCount(song.id)
            repository.addRecentHistory(song.id)
        }
    }

    fun toggleFavorite(song: SongEntity, isCurrentlyFavorite: Boolean) {
        if (!isCurrentlyFavorite) {
            aiModel.onPositiveFeedback(song.videoId ?: song.id, song.title, song.artist, song.duration)
        }
        viewModelScope.launch { repository.toggleFavorite(com.myplayer.app.data.repository.PlayableSong.Local(song), isCurrentlyFavorite) }
    }

    /** Plays a pure category queue without SearchQueueComposer/YouTube Radio overwrite or user taste lock. */
    fun playCategoryRecommendations(
        songs: List<RecommendationSong>,
        startIndex: Int = 0,
        category: String
    ) {
        if (songs.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, songs.size - 1)
        val onlineSongs = songs.map { song ->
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
        playCategoryOnlineSongs(onlineSongs, clampedIndex, category)
    }

    fun playCategoryOnlineSongs(
        songs: List<OnlineSong>,
        startIndex: Int = 0,
        category: String
    ) {
        if (songs.isEmpty()) return
        homeRadioExtendJob?.cancel()
        recommendationCoordinator.setActiveCategory(category)
        val clampedIndex = startIndex.coerceIn(0, songs.size - 1)
        val mapped = songs.map { song ->
            if (song.streamUrl.isNullOrBlank()) song.copy(streamUrl = "online://${song.videoId}") else song
        }
        musicController.playOnlineSongs(mapped, clampedIndex)
        viewModelScope.launch(Dispatchers.IO) {
            repository.addRecentHistory(mapped[clampedIndex].videoId)
        }
    }

    fun playRecommendedSongs(songs: List<RecommendationSong>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        recommendationCoordinator.setActiveCategory(null)
        val clampedIndex = startIndex.coerceIn(0, songs.size - 1)
        val onlineSongs = songs.map { song ->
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
        playOnlineSongs(onlineSongs, clampedIndex)
    }

    fun playDeveloperPlaylist(songs: List<OnlineSong>, startIndex: Int = 0) {
        recommendationCoordinator.setActiveCategory(null)
        val playable = songs.filter { it.videoId.isNotBlank() }.map { song ->
            if (song.streamUrl.isNullOrBlank()) {
                song.copy(streamUrl = "online://${song.videoId}")
            } else {
                song
            }
        }
        if (playable.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, playable.size - 1)
        musicController.playOnlineSongs(playable, clampedIndex)
        viewModelScope.launch(Dispatchers.IO) {
            repository.addRecentHistory(playable[clampedIndex].videoId)
        }
    }

    fun playOnlineSongs(songs: List<OnlineSong>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        recommendationCoordinator.setActiveCategory(null)
        val clampedIndex = startIndex.coerceIn(0, songs.size - 1)
        val mapped = songs.map { song ->
            if (song.streamUrl.isNullOrBlank()) {
                song.copy(streamUrl = "online://${song.videoId}")
            } else {
                song
            }
        }
        val selected = mapped[clampedIndex]
        // Filter the Home feed to vibe/language-compatible tracks so English/Pop sessions
        // (e.g. Ed Sheeran / The Weeknd) never jump into unrelated Hindi 90s tracks.
        val (composedQueue, composedStart) = SearchQueueComposer.compose(selected, mapped)
        musicController.playOnlineSongs(composedQueue, composedStart)
        extendHomeQueueWithRadio(selected, composedQueue.drop(1))

        viewModelScope.launch(Dispatchers.IO) {
            repository.addRecentHistory(selected.videoId)
        }
    }

    private fun extendHomeQueueWithRadio(selected: OnlineSong, vettedBackup: List<OnlineSong>) {
        homeRadioExtendJob?.cancel()
        homeRadioExtendJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val radio = innertubeApi.getNextRadioTracks(selected.videoId)
                if (radio.isEmpty()) return@launch
                val tail = SearchQueueComposer.composeRadioTail(
                    selected = selected,
                    radio = radio,
                    vettedSearch = vettedBackup
                )
                if (tail.isNotEmpty()) {
                    musicController.replaceUpcomingOnlineQueue(selected.videoId, tail)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HomeViewModel", "Home radio extension failed for ${selected.videoId}", e)
            }
        }
    }

    fun playSongNext(song: SongEntity) {
        musicController.playSongNext(song)
    }

    fun addSongToQueue(song: SongEntity) {
        musicController.addSongToQueue(song)
    }

    fun playRecommendedSongNext(song: RecommendationSong) {
        musicController.playOnlineSongNext(
            OnlineSong(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                durationMs = song.durationMs,
                durationText = "${song.durationMs / 60000}:${"%02d".format((song.durationMs % 60000) / 1000)}",
                streamUrl = "online://${song.videoId}"
            )
        )
    }

    fun addRecommendedSongToQueue(song: RecommendationSong) {
        musicController.addOnlineSongToQueue(
            OnlineSong(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                durationMs = song.durationMs,
                durationText = "${song.durationMs / 60000}:${"%02d".format((song.durationMs % 60000) / 1000)}",
                streamUrl = "online://${song.videoId}"
            )
        )
    }

    fun playOnlineSongNext(song: OnlineSong) {
        musicController.playOnlineSongNext(song)
    }

    fun addOnlineSongToQueue(song: OnlineSong) {
        musicController.addOnlineSongToQueue(song)
    }

    fun playRecommendedSong(song: RecommendationSong) {
        playRecommendedSongs(listOf(song), 0)
    }

    /** Searches YouTube Music for a Shazam-recognized track and starts playback immediately. */
    fun playRecognizedSong(title: String, artist: String, coverUrl: String?, onStarted: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val found = runCatching {
                innertubeApi.search("$title $artist".trim(), filtered = true).songs.firstOrNull()
            }.getOrNull()
            if (found != null) {
                val track = if (found.thumbnailUrl.isBlank() && !coverUrl.isNullOrBlank()) {
                    found.copy(thumbnailUrl = coverUrl)
                } else {
                    found
                }
                withContext(Dispatchers.Main) {
                    musicController.playOnlineSong(track)
                    onStarted()
                }
            }
        }
    }
}
