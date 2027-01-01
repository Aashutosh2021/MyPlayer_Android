package com.myplayer.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.myplayer.app.data.local.dao.DownloadedSongDao
import com.myplayer.app.data.local.dao.PlayedSongHistoryDao
import com.myplayer.app.data.local.entity.PlayedSongHistoryEntity
import com.myplayer.app.playback.PlaybackCompletionGuard
import com.myplayer.app.data.local.entity.DownloadedSongEntity
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.local.datastore.SettingsDataStore
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.repository.MusicRepository
import com.myplayer.app.data.repository.PlayableSong
import kotlinx.coroutines.flow.firstOrNull
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

interface SyncPlaybackInterceptor {
    fun onPlayRequested(song: SongEntity, startIndex: Int): Boolean
    fun onPauseRequested(): Boolean = false
    fun onResumeRequested(): Boolean = false
    fun onSeekRequested(positionMs: Long): Boolean = false
    fun onTrackSkipRequested(isNext: Boolean): Boolean = false
    fun onPlayerIsPlayingChanged(isPlaying: Boolean, positionMs: Long) {}
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Singleton
class MusicController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val settingsDataStore: SettingsDataStore,
    private val playbackCompletionGuard: PlaybackCompletionGuard,
    private val sleepTimerManager: SleepTimerManager,
    private val playbackErrorHandler: PlaybackErrorHandler,
    private val playbackStateManager: PlaybackStateManager,
    private val playbackRouter: PlaybackRouter,
    private val playbackEventBus: PlaybackEventBus,
    private val downloadedSongDao: DownloadedSongDao,
    private val playedSongHistoryDao: PlayedSongHistoryDao,
    private val playbackSourceResolver: PlaybackSourceResolver,
    private val mediaItemFactory: MediaItemFactory,
    private val audioFeatureManagers: AudioFeatureManagers,
    private val bluetoothAudioMonitor: BluetoothAudioMonitor,
    private val audioFxService: com.myplayer.app.myplayerfx.AudioFxService,
    private val listeningAnalyticsStore: com.myplayer.app.data.analytics.ListeningAnalyticsStore,
    private val scrobbleManager: com.myplayer.app.data.integrations.ScrobbleManager,
    private val discordRpcManager: com.myplayer.app.data.integrations.DiscordRpcManager,
    private val stemPlaybackMixer: dagger.Lazy<com.myplayer.app.stems.engine.StemPlaybackMixer>,
    private val simpleCache: dagger.Lazy<androidx.media3.datasource.cache.SimpleCache>
) : PlaybackRouterDelegate {
    // IMPORTANT: MediaController.verifyApplicationThread() enforces that ALL MediaController
    // API calls (currentPosition, duration, seekTo, play, pause, setMediaItem, etc.) must
    // be made from the application (Main) thread. This scope must stay on Dispatchers.Main.
    // Heavy background work (DB, network) inside coroutines uses withContext(Dispatchers.IO).
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    // Keep a local copy of the queue so we can map MediaItem → SongEntity
    private val _songQueue: MutableList<SongEntity> = java.util.Collections.synchronizedList(mutableListOf<SongEntity>())
    // Tracks manually queued ("Play Next" / "Add to Queue") song keys so they play right after
    // the active track in FIFO order and override Shuffle mode (matching Spotify / YouTube Music).
    private val priorityQueuedKeys = LinkedHashSet<String>()
    private val _playbackQueue = MutableStateFlow<List<SongEntity>>(emptyList())
    val playbackQueue: StateFlow<List<SongEntity>> = _playbackQueue.asStateFlow()

    @Volatile var syncPlaybackInterceptor: SyncPlaybackInterceptor? = null

    // Playback history stack (Phase R9/R10)
    private val playbackHistory = java.util.Stack<Int>()
    private var isNavigatingHistory = false
    private var lastIndex = C.INDEX_UNSET
    @Volatile private var currentQueueIndex: Int = 0
    @Volatile private var lastSkipToNextEventMs: Long = 0L
    @Volatile private var lastSkipToNextMediaId: String? = null

    // Online playback recovery & bounded retry state
    private val onlineRetryCount = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val inPlaceRetryCount = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val playbackActionToken = java.util.concurrent.atomic.AtomicLong(0L)
    private var activeRecoveryJob: Job? = null
    private var bufferingWatchdogJob: Job? = null

    private fun cancelBufferingStallWatchdog() {
        bufferingWatchdogJob?.cancel()
        bufferingWatchdogJob = null
    }

    private fun scheduleBufferingStallWatchdog() {
        bufferingWatchdogJob?.cancel()
        bufferingWatchdogJob = scope.launch {
            delay(14_000L)
            withContext(Dispatchers.Main) {
                val ctrl = mediaController ?: return@withContext
                if (ctrl.playbackState != Player.STATE_BUFFERING || !ctrl.playWhenReady || ctrl.isPlaying) {
                    return@withContext
                }
                if (activeRecoveryJob?.isActive == true) return@withContext
                val currentItem = ctrl.currentMediaItem ?: return@withContext
                val mediaId = currentItem.mediaId
                val uriStr = currentItem.localConfiguration?.uri?.toString()
                if (!isOnlineTrack(mediaId, uriStr)) return@withContext
                val videoId = extractVideoId(mediaId, uriStr) ?: return@withContext
                val resumePos = ctrl.currentPosition.coerceAtLeast(playbackStateManager.currentPosition.value).coerceAtLeast(0L)
                Log.w("MusicController", "[BUFFERING_STALL_RECOVERY] Online track $videoId stalled in BUFFERING >14s at ${resumePos}ms; refreshing stream URL")
                playbackStateManager.updateMachineState(PlaybackMachineState.RECOVERING)

                var freshUrl: String? = null
                for (attempt in 1..2) {
                    freshUrl = withContext(Dispatchers.IO) {
                        runCatching { playbackSourceResolver.resolveFreshStreamUrl(videoId) }.getOrNull()
                    }
                    if (!freshUrl.isNullOrBlank()) break
                    if (attempt == 1) delay(1_200L)
                }

                val activeCtrl = mediaController ?: return@withContext
                if (activeCtrl.playbackState != Player.STATE_BUFFERING ||
                    !activeCtrl.playWhenReady ||
                    activeCtrl.isPlaying ||
                    activeCtrl.currentMediaItem?.mediaId != mediaId
                ) {
                    return@withContext
                }
                if (!freshUrl.isNullOrBlank()) {
                    val meta = activeCtrl.currentMediaItem?.mediaMetadata
                    val freshItem = mediaItemFactory.createMediaItem(
                        songId = mediaId.ifBlank { videoId },
                        path = freshUrl,
                        title = meta?.title?.toString() ?: "Online Song",
                        artist = meta?.artist?.toString() ?: "",
                        albumArt = meta?.artworkUri?.toString() ?: "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
                    )
                    activeCtrl.setMediaItem(freshItem, resumePos)
                    activeCtrl.prepare()
                    activeCtrl.play()
                    playbackStateManager.updatePlayingState(true)
                    playbackErrorHandler.clearPlaybackError()
                } else {
                    // Never leave playback stuck permanently in RECOVERING; surface clean retryable state
                    playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
                    playbackStateManager.updatePlayingState(false)
                }
            }
        }
    }
    private var currentRecoveryToken: Long = 0L
    private var isCurrentTrackAutoplayRecommendation: Boolean = false

    val currentSong: StateFlow<SongEntity?> = playbackStateManager.currentSong
    val currentOnlineSong: StateFlow<OnlineSong?> = playbackStateManager.currentOnlineSong
    val isPlaying: StateFlow<Boolean> = playbackStateManager.isPlaying
    val playbackError: StateFlow<String?> = playbackErrorHandler.playbackError
    val currentPosition: StateFlow<Long> = playbackStateManager.currentPosition
    val currentDuration: StateFlow<Long> = playbackStateManager.currentDuration
    val isShuffleOn: StateFlow<Boolean> = playbackStateManager.isShuffleOn
    val repeatMode: StateFlow<Int> = playbackStateManager.repeatMode
    val sleepTimerRemainingSeconds: StateFlow<Long> = sleepTimerManager.sleepTimerRemainingSeconds
    val sleepTimerPauseWhenSongEnd: StateFlow<Boolean> = sleepTimerManager.pauseWhenSongEnd
    val bluetoothCodecTelemetry: StateFlow<BluetoothCodecTelemetry> = bluetoothAudioMonitor.telemetry
    val currentAudioQuality: StateFlow<AudioQualityInfo> = playbackRouter.currentAudioQuality
    val automixTelemetry: StateFlow<com.myplayer.app.playback.automix.AutoMixTelemetry> = audioFeatureManagers.automixTelemetry

    fun setPlaylistMixContext(playlistId: Long?, mixItEnabled: Boolean) {
        audioFeatureManagers.setPlaylistMixContext(playlistId, mixItEnabled)
    }

    private var positionJob: Job? = null
    private data class PendingHistoryEntry(
        val songId: String,
        val title: String,
        val artist: String,
        val art: String?,
        val dur: Long,
        val isOnline: Boolean,
        var recorded: Boolean = false
    )
    @Volatile private var pendingHistoryEntry: PendingHistoryEntry? = null

    private val playbackPrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun shouldAutoLoadMore(): Boolean {
        val s = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        if (!s.autoLoadMore || !s.autoRadioQueue) return false
        if (s.disableLoadMoreWhenRepeatAll && playbackStateManager.repeatMode.value == Player.REPEAT_MODE_ALL) {
            return false
        }
        return true
    }

    private fun getPersistedRepeatMode(): Int {
        val s = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        if (!s.rememberShuffleRepeat) return Player.REPEAT_MODE_OFF
        return playbackPrefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
    }

    private fun saveRepeatMode(mode: Int) {
        if (com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.rememberShuffleRepeat) {
            playbackPrefs.edit().putInt(KEY_REPEAT_MODE, mode).apply()
        }
    }

    private fun getPersistedShuffleMode(): Boolean {
        val s = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        if (!s.rememberShuffleRepeat && !s.persistentShuffle) return false
        return playbackPrefs.getBoolean(KEY_SHUFFLE_MODE, false)
    }

    private fun saveShuffleMode(enabled: Boolean) {
        val s = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        if (s.rememberShuffleRepeat || s.persistentShuffle) {
            playbackPrefs.edit().putBoolean(KEY_SHUFFLE_MODE, enabled).apply()
        }
    }

    private fun persistQueueSnapshot() {
        val persistent = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.persistentQueue
        if (!persistent) {
            playbackPrefs.edit()
                .remove(KEY_SAVED_QUEUE)
                .remove(KEY_SAVED_QUEUE_INDEX)
                .apply()
            return
        }
        val snapshot: List<SongEntity>
        val activeIdx: Int
        synchronized(_songQueue) {
            if (_songQueue.isEmpty()) {
                playbackPrefs.edit()
                    .remove(KEY_SAVED_QUEUE)
                    .remove(KEY_SAVED_QUEUE_INDEX)
                    .apply()
                return
            }
            snapshot = _songQueue.take(MAX_PERSISTED_QUEUE_ITEMS)
            activeIdx = currentQueueIndex.coerceIn(0, (snapshot.size - 1).coerceAtLeast(0))
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                val arr = org.json.JSONArray()
                snapshot.forEach { s ->
                    arr.put(
                        org.json.JSONObject()
                            .put("id", s.id)
                            .put("title", s.title)
                            .put("artist", s.artist)
                            .put("album", s.album)
                            .put("duration", s.duration)
                            .put("path", s.path)
                            .put("albumArt", s.albumArt ?: "")
                            .put("dateAdded", s.dateAdded)
                            .put("playCount", s.playCount)
                            .put("videoId", s.videoId ?: "")
                    )
                }
                playbackPrefs.edit()
                    .putString(KEY_SAVED_QUEUE, arr.toString())
                    .putInt(KEY_SAVED_QUEUE_INDEX, activeIdx)
                    .apply()
            }
        }
    }

    private fun restorePersistedQueueIfEnabled() {
        if (!com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.persistentQueue) return
        if (_songQueue.isNotEmpty()) return
        if (mediaController?.currentMediaItem != null) return
        val raw = playbackPrefs.getString(KEY_SAVED_QUEUE, null) ?: return
        val savedIdx = playbackPrefs.getInt(KEY_SAVED_QUEUE_INDEX, 0)
        scope.launch(Dispatchers.IO) {
            val restored = runCatching {
                val arr = org.json.JSONArray(raw)
                buildList(arr.length().coerceAtMost(MAX_PERSISTED_QUEUE_ITEMS)) {
                    for (i in 0 until arr.length().coerceAtMost(MAX_PERSISTED_QUEUE_ITEMS)) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        if (id.isBlank()) continue
                        add(
                            SongEntity(
                                id = id,
                                title = o.optString("title"),
                                artist = o.optString("artist"),
                                album = o.optString("album"),
                                duration = o.optLong("duration", 0L),
                                path = o.optString("path"),
                                albumArt = o.optString("albumArt").takeIf { it.isNotBlank() },
                                dateAdded = o.optLong("dateAdded", 0L),
                                playCount = o.optInt("playCount", 0),
                                videoId = o.optString("videoId").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (restored.isEmpty()) return@launch
            withContext(Dispatchers.Main) {
                if (!com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.persistentQueue) return@withContext
                if (_songQueue.isNotEmpty() || mediaController?.currentMediaItem != null) return@withContext
                val safeIdx = savedIdx.coerceIn(0, restored.lastIndex)
                synchronized(_songQueue) {
                    _songQueue.clear()
                    _songQueue.addAll(restored)
                    currentQueueIndex = safeIdx
                    _playbackQueue.value = _songQueue.toList()
                }
                if (playbackStateManager.currentSong.value == null) {
                    playbackStateManager.updateCurrentSong(restored[safeIdx])
                }
            }
        }
    }

    private fun recordHistoryEntry(entry: PendingHistoryEntry) {
        if (entry.recorded) return
        if (com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.pauseListenHistory) return
        entry.recorded = true
        scope.launch(Dispatchers.IO) {
            try {
                playedSongHistoryDao.insertOrUpdate(
                    PlayedSongHistoryEntity(
                        id = entry.songId,
                        title = entry.title,
                        artist = entry.artist,
                        thumbnailUrl = entry.art,
                        durationMs = entry.dur,
                        isOnline = entry.isOnline,
                        playedAt = System.currentTimeMillis()
                    )
                )
                listeningAnalyticsStore.recordPlay(
                    songId = entry.songId,
                    title = entry.title,
                    artist = entry.artist,
                    durationMs = entry.dur,
                    isOnline = entry.isOnline
                )
            } catch (e: Exception) {
                Log.e("MusicController", "Failed to record played history for ${entry.songId}", e)
            }
        }
    }

    init {
        // Restore persisted repeat and shuffle states immediately for UI/state flows
        val savedRepeat = getPersistedRepeatMode()
        val savedShuffle = getPersistedShuffleMode()
        playbackStateManager.updateRepeatMode(savedRepeat)
        playbackStateManager.updateShuffle(savedShuffle)

        initializeMediaController()

        scope.launch {
            playbackEventBus.events.collect { event ->
                if (event is PlaybackEvent.PlayRequestReady) {
                    cancelActiveRecovery("Received PlayRequestReady")
                    Log.d("MusicController", "Received PlayRequestReady event: playing ${event.requests.size} items")
                    val targetReq = event.requests.getOrNull(event.startIndex)
                    if (targetReq != null) {
                        isCurrentTrackAutoplayRecommendation = (targetReq.playbackSource == PlaybackSourceType.RECOMMENDATION)
                        val artUrl = targetReq.albumArt?.ifBlank { "https://img.youtube.com/vi/${targetReq.songId}/hqdefault.jpg" }
                            ?: "https://img.youtube.com/vi/${targetReq.songId}/hqdefault.jpg"
                        val newEntity = SongEntity(
                            id = targetReq.songId,
                            title = targetReq.title,
                            artist = targetReq.artist,
                            album = if (targetReq.playbackSource == PlaybackSourceType.RECOMMENDATION) "Recommended" else "Online",
                            duration = 0L,
                            path = targetReq.streamUrl ?: targetReq.localUri ?: "online://${targetReq.songId}",
                            albumArt = artUrl,
                            dateAdded = System.currentTimeMillis(),
                            videoId = targetReq.songId
                        )
                        val playIndex = if (_songQueue.isNotEmpty() &&
                            (_songQueue.last().id == newEntity.id || _songQueue.last().videoId == newEntity.videoId)
                        ) {
                            _songQueue[_songQueue.lastIndex] = newEntity
                            _songQueue.lastIndex
                        } else {
                            _songQueue.add(newEntity)
                            _songQueue.lastIndex
                        }
                        _playbackQueue.value = _songQueue.toList()
                        persistQueueSnapshot()
                        playOnlineQueueIndex(playIndex)
                    }
                } else if (event is PlaybackEvent.SkipToNextRequested) {
                    val activeMediaId = mediaController?.currentMediaItem?.mediaId
                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    val isEnded = mediaController?.playbackState == Player.STATE_ENDED
                    val isDuplicateForSameTrack = !isEnded && !activeMediaId.isNullOrBlank() &&
                        activeMediaId == lastSkipToNextMediaId &&
                        (nowMs - lastSkipToNextEventMs) < 600L
                    if (isDuplicateForSameTrack || audioFeatureManagers.isCrossfading) {
                        Log.d("MusicController", "Ignoring duplicate/in-progress SkipToNextRequested for $activeMediaId")
                    } else {
                        lastSkipToNextMediaId = activeMediaId
                        lastSkipToNextEventMs = nowMs
                        if (!activeMediaId.isNullOrBlank()) {
                            playbackCompletionGuard.isAlreadyHandled(activeMediaId)
                        }
                        skipToNext(fromAutoCrossfade = audioFeatureManagers.awaitingOnlineCrossfadeNext)
                    }
                } else if (event is PlaybackEvent.SkipToPreviousRequested) {
                    skipToPrevious()
                }
            }
        }
    }

    private fun initializeMediaController() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post {
                initializeMediaController()
            }
            return
        }

        try {
            context.startService(android.content.Intent(context, MusicService::class.java))
        } catch (_: Exception) {}

        val sessionToken = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, sessionToken)
            .setApplicationLooper(Looper.getMainLooper())
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    Log.w("MusicController", "MediaController disconnected from MusicService session. Rebuilding connection...")
                    mediaController = null
                    scope.launch(Dispatchers.Main.immediate) {
                        delay(500)
                        initializeMediaController()
                    }
                }
            })
            .buildAsync()

        mediaControllerFuture = future
        future.addListener({
            try {
                mediaController = future.get()
                setupController()
                Log.d("MusicController", "MediaController successfully connected to MusicService on thread ${Thread.currentThread().name}")
            } catch (e: Exception) {
                Log.e("MusicController", "Failed to connect MediaController", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun setupController() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { setupController() }
            return
        }
        val controller = mediaController ?: return
        val savedRepeat = getPersistedRepeatMode()
        val savedShuffle = getPersistedShuffleMode()
        val effectiveSavedRepeat = if (controller.mediaItemCount <= 1 && savedRepeat == Player.REPEAT_MODE_ALL) {
            Player.REPEAT_MODE_OFF
        } else {
            savedRepeat
        }
        controller.repeatMode = effectiveSavedRepeat
        controller.shuffleModeEnabled = savedShuffle
        playbackStateManager.updateRepeatMode(savedRepeat)
        playbackStateManager.updateShuffle(savedShuffle)
        updateCurrentSong()
        restorePersistedQueueIfEnabled()

        controller.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                super.onMediaItemTransition(mediaItem, reason)
                val controller = mediaController
                if (controller != null) {
                    val mediaId = mediaItem?.mediaId
                    val resolvedQueueIdx = _songQueue.indexOfFirst {
                        !mediaId.isNullOrBlank() && (it.id == mediaId || it.videoId == mediaId)
                    }.takeIf { it != -1 } ?: currentQueueIndex

                    Log.d("MusicController", "[TRANSITION] reason=$reason queueIdx=$resolvedQueueIdx mediaId=$mediaId")

                    // When Shuffle is ON in a multi-item local ExoPlayer queue, natural track end triggers
                    // MEDIA_ITEM_TRANSITION_REASON_AUTO to a random index. Redirect to the manually queued
                    // priority track so "Add to Queue" / "Play Next" always plays next even under Shuffle.
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                        playbackStateManager.isShuffleOn.value &&
                        lastIndex != C.INDEX_UNSET &&
                        controller.mediaItemCount == _songQueue.size
                    ) {
                        val priorityIdx = synchronized(_songQueue) {
                            val nextPriority = resolvePriorityNextIndexLocked(lastIndex)
                            if (nextPriority != null && nextPriority != resolvedQueueIdx) {
                                consumePriorityAtLocked(nextPriority)
                                nextPriority
                            } else {
                                null
                            }
                        }
                        if (priorityIdx != null && priorityIdx in 0 until controller.mediaItemCount) {
                            Log.d("MusicController", "[TRANSITION] Redirecting shuffled auto-advance to priority queued index $priorityIdx")
                            playbackHistory.push(lastIndex)
                            currentQueueIndex = priorityIdx
                            lastIndex = priorityIdx
                            controller.seekTo(priorityIdx, C.TIME_UNSET)
                            return
                        }
                    }

                    if (!mediaId.isNullOrBlank()) {
                        synchronized(_songQueue) {
                            priorityQueuedKeys.remove(mediaId)
                            _songQueue.getOrNull(resolvedQueueIdx)?.let { priorityQueuedKeys.remove(queueKey(it)) }
                        }
                    }

                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                        // Only allow single-item repeat when user explicitly selected REPEAT_MODE_ONE
                        if (controller.mediaItemCount <= 1 && playbackStateManager.repeatMode.value != Player.REPEAT_MODE_ONE) {
                            Log.d("MusicController", "Single track repeat intercepted - advancing queue")
                            handlePlaybackEnded()
                            return
                        }
                    }

                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                        !audioFeatureManagers.isCrossfading &&
                        !isNavigatingHistory
                    ) {
                        playbackHistory.clear()
                        lastIndex = resolvedQueueIdx
                        isNavigatingHistory = false
                    } else {
                        if (lastIndex != C.INDEX_UNSET && lastIndex != resolvedQueueIdx) {
                            if (!isNavigatingHistory) {
                                playbackHistory.push(lastIndex)
                            }
                        }
                        lastIndex = resolvedQueueIdx
                        isNavigatingHistory = false
                    }

                    currentQueueIndex = resolvedQueueIdx
                    playbackRouter.onTrackTransition(scope, this@MusicController, resolvedQueueIdx)
                }

                updateCurrentSong()
                playbackStateManager.updatePosition(0L)
                playbackStateManager.updateDuration(0L)
                playbackCompletionGuard.reset()

                mediaItem?.let { item ->
                    runCatching {
                        val mixer = stemPlaybackMixer.get()
                        val stemTrackId = mixer.activeTrack.value?.trackId
                        if (stemTrackId != null && stemTrackId != item.mediaId) {
                            mixer.stop()
                        }
                    }
                    val vId = extractVideoId(item.mediaId, item.localConfiguration?.uri?.toString())
                    if (vId != null) {
                        onlineRetryCount.remove(vId)
                    }
                    val isOnline = isOnlineTrack(item.mediaId, item.localConfiguration?.uri?.toString())
                    val songId = item.mediaId
                    val queueEntity = _songQueue.firstOrNull { it.id == songId || it.videoId == songId }
                    val title = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
                        ?: queueEntity?.title
                        ?: ""
                    val artist = item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() }
                        ?: queueEntity?.artist
                        ?: ""
                    val art = item.mediaMetadata.artworkUri?.toString()
                        ?: queueEntity?.albumArt
                        ?: if (isOnline && !songId.isNullOrBlank()) "https://img.youtube.com/vi/$songId/hqdefault.jpg" else null
                    val dur = queueEntity?.duration?.takeIf { it > 0L }
                        ?: controller?.duration?.coerceAtLeast(0L)
                        ?: 0L

                    playbackEventBus.emit(
                        PlaybackEvent.SongStarted(
                            songId = songId,
                            title = title,
                            artist = artist,
                            isOnline = isOnline
                        )
                    )

                    if (!songId.isNullOrBlank() && title.isNotBlank()) {
                        val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
                        val entry = PendingHistoryEntry(
                            songId = songId,
                            title = title,
                            artist = artist,
                            art = art,
                            dur = dur,
                            isOnline = isOnline
                        )
                        pendingHistoryEntry = entry
                        if (!studio.pauseListenHistory && studio.historyDuration <= 0f) {
                            recordHistoryEntry(entry)
                        }
                        val albumName = queueEntity?.album.orEmpty()
                        scope.launch(Dispatchers.IO) {
                            try {
                                scrobbleManager.onTrackStarted(
                                    songId = songId,
                                    title = title,
                                    artist = artist,
                                    durationMs = dur
                                )
                                discordRpcManager.updatePlaying(
                                    title = title,
                                    artist = artist,
                                    durationMs = dur,
                                    album = albumName,
                                    songId = songId
                                )
                            } catch (e: Exception) {
                                Log.e("MusicController", "Failed to notify integrations for $songId", e)
                            }
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                super.onIsPlayingChanged(isPlaying)
                playbackStateManager.updatePlayingState(isPlaying)
                if (isPlaying) {
                    startPositionUpdater()
                    val mediaId = mediaController?.currentMediaItem?.mediaId
                    if (mediaId != null) {
                        onlineRetryCount.remove(mediaId)
                        inPlaceRetryCount.remove(mediaId)
                        extractVideoId(mediaId, mediaController?.currentMediaItem?.localConfiguration?.uri?.toString())?.let {
                            onlineRetryCount.remove(it)
                            inPlaceRetryCount.remove(it)
                        }
                    }
                } else {
                    stopPositionUpdater()
                    discordRpcManager.clearPresence()
                }
                val pos = mediaController?.currentPosition ?: 0L
                syncPlaybackInterceptor?.onPlayerIsPlayingChanged(isPlaying, pos)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                val dur = mediaController?.duration ?: 0L
                if (dur > 0L) {
                    playbackStateManager.updateDuration(dur)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) {
                    scheduleBufferingStallWatchdog()
                } else {
                    cancelBufferingStallWatchdog()
                }
                if (playbackState == Player.STATE_READY) {
                    val dur = mediaController?.duration ?: 0L
                    if (dur > 0L) {
                        playbackStateManager.updateDuration(dur)
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    if (activeRecoveryJob?.isActive == true) {
                        Log.d("MusicController", "Ignoring STATE_ENDED while online recovery is active")
                        return
                    }
                    if (audioFeatureManagers.isCrossfading || audioFeatureManagers.awaitingOnlineCrossfadeNext) {
                        Log.d("MusicController", "Ignoring STATE_ENDED while crossfade transition is active")
                        return
                    }
                    val mediaId = mediaController?.currentMediaItem?.mediaId
                    if (!playbackCompletionGuard.isAlreadyHandled(mediaId)) {
                        handlePlaybackEnded()
                    } else {
                        Log.d("MusicController", "PlaybackCompletionGuard rejected duplicate completion for $mediaId")
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val controller = mediaController ?: return
                val currentItem = controller.currentMediaItem
                val mediaId = currentItem?.mediaId ?: ""
                val uriStr = currentItem?.localConfiguration?.uri?.toString()
                val malformedCacheKey = if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED) {
                    currentItem?.localConfiguration?.customCacheKey
                } else null
                val isOnline = isOnlineTrack(mediaId, uriStr)
                val videoId = if (isOnline) extractVideoId(mediaId, uriStr) else null

                // Bounded 2-attempt in-place recovery for AudioTrack / timeout errors on both online & local tracks.
                val isInPlaceRecoverable = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT
                if (isInPlaceRecoverable) {
                    val recoveryKey = mediaId.ifBlank { videoId.orEmpty() }.ifBlank { "active" }
                    val attempt = (inPlaceRetryCount[recoveryKey] ?: 0) + 1
                    if (attempt <= 2) {
                        inPlaceRetryCount[recoveryKey] = attempt
                        Log.w("MusicController", "[IN_PLACE_RECOVERY] ${error.errorCodeName} on $recoveryKey (attempt $attempt/2)")
                        playbackStateManager.updateMachineState(PlaybackMachineState.RECOVERING)
                        val token = ++currentRecoveryToken
                        activeRecoveryJob?.cancel()
                        activeRecoveryJob = scope.launch {
                            delay(600L)
                            if (token != currentRecoveryToken || !isActive) return@launch
                            withContext(Dispatchers.Main) {
                                if (token != currentRecoveryToken || !isActive) return@withContext
                                val ctrl = mediaController ?: return@withContext
                                val activeMediaId = ctrl.currentMediaItem?.mediaId ?: ""
                                if (mediaId.isNotBlank() && activeMediaId != mediaId) return@withContext
                                if (!ctrl.playWhenReady) return@withContext
                                val resumePos = ctrl.currentPosition.takeIf { it > 0L }
                                    ?: playbackStateManager.currentPosition.value.coerceAtLeast(0L)
                                ctrl.seekTo(resumePos)
                                ctrl.prepare()
                                ctrl.play()
                                playbackStateManager.updatePlayingState(true)
                                playbackErrorHandler.clearPlaybackError()
                            }
                        }
                        return
                    }
                    inPlaceRetryCount.remove(recoveryKey)
                    handleOnlineFailureExhausted(mediaId, videoId ?: "", error, isOnline)
                    return
                }

                val isRetryable = isOnline && !videoId.isNullOrBlank() && isRetryableOnlineError(error)

                if (isOnline && videoId != null) {
                    Log.w("MusicController", "[ONLINE_PLAYBACK_ERROR] videoId=$videoId errorCode=${error.errorCode} errorCodeName=${error.errorCodeName}")
                } else {
                    Log.w("MusicController", "Player error for $mediaId: ${error.errorCodeName} (isOnline=$isOnline)")
                }

                if (!isRetryable || videoId.isNullOrBlank()) {
                    handleOnlineFailureExhausted(mediaId, videoId ?: "", error, isOnline)
                    return
                }

                val retryAttempt = (onlineRetryCount[videoId] ?: 0) + 1
                onlineRetryCount[videoId] = retryAttempt

                if (retryAttempt > MAX_ONLINE_RETRIES) {
                    Log.e("MusicController", "[ONLINE_RECOVERY_EXHAUSTED] videoId=$videoId exceeded $MAX_ONLINE_RETRIES attempts")
                    onlineRetryCount.remove(videoId)
                    handleOnlineFailureExhausted(mediaId, videoId, error, isOnline)
                    return
                }

                playbackStateManager.updateMachineState(PlaybackMachineState.RECOVERING)
                val token = ++currentRecoveryToken
                activeRecoveryJob?.cancel()
                activeRecoveryJob = scope.launch {
                    val delayMs = RETRY_DELAYS_MS.getOrElse(retryAttempt - 1) { 1500L }
                    if (delayMs > 0L) {
                        delay(delayMs)
                    }
                    if (token != currentRecoveryToken || !isActive) {
                        Log.d("MusicController", "Recovery cancelled before attempt $retryAttempt for $videoId")
                        return@launch
                    }

                    if (!malformedCacheKey.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                simpleCache.get().removeResource(malformedCacheKey)
                                Log.i("MusicController", "Evicted malformed cache entry: $malformedCacheKey")
                            }
                        }
                    }

                    val isStreamExpired = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                    Log.i("MusicController", "[ONLINE_RECOVERY_RESOLVE] videoId=$videoId attempt=$retryAttempt/$MAX_ONLINE_RETRIES expired=$isStreamExpired")
                    val freshUrl = withContext(Dispatchers.IO) {
                        try {
                            playbackSourceResolver.resolveFreshStreamUrl(videoId)
                        } catch (e: Exception) {
                            Log.e("MusicController", "Exception while resolving stream URL for $videoId", e)
                            null
                        }
                    }

                    if (token != currentRecoveryToken || !isActive) {
                        Log.d("MusicController", "Recovery cancelled after resolution for $videoId")
                        return@launch
                    }

                    if (!freshUrl.isNullOrBlank()) {
                        Log.i("MusicController", "[ONLINE_RECOVERY_SUCCESS] videoId=$videoId on attempt $retryAttempt")
                        withContext(Dispatchers.Main) {
                            if (token != currentRecoveryToken || !isActive) return@withContext
                            val ctrl = mediaController ?: return@withContext
                            val activeMediaId = ctrl.currentMediaItem?.mediaId
                            if (activeMediaId != null && activeMediaId != mediaId && activeMediaId != videoId) {
                                Log.w("MusicController", "Active track changed during recovery from $mediaId to $activeMediaId")
                                return@withContext
                            }

                            val qIndex = _songQueue.indexOfFirst { it.id == mediaId || it.videoId == videoId }
                            val queueEntity = if (qIndex != -1) _songQueue[qIndex] else null
                            if (qIndex != -1 && queueEntity != null) {
                                _songQueue[qIndex] = queueEntity.copy(path = freshUrl)
                                _playbackQueue.value = _songQueue.toList()
                            }
                            val onlineSong = playbackStateManager.currentOnlineSong.value
                            if (onlineSong != null && (onlineSong.videoId == videoId || onlineSong.videoId == mediaId)) {
                                playbackStateManager.updateCurrentOnlineSong(onlineSong.copy(streamUrl = freshUrl))
                            }

                            val currentItemMeta = ctrl.currentMediaItem?.mediaMetadata
                            val title = currentItemMeta?.title?.toString() ?: queueEntity?.title ?: "Online Song"
                            val artist = currentItemMeta?.artist?.toString() ?: queueEntity?.artist ?: ""
                            val artworkUri = currentItemMeta?.artworkUri?.toString()
                                ?: queueEntity?.albumArt
                                ?: "https://img.youtube.com/vi/$videoId/hqdefault.jpg"

                            val freshMediaItem = mediaItemFactory.createMediaItem(
                                songId = mediaId.ifBlank { videoId },
                                path = freshUrl,
                                title = title,
                                artist = artist,
                                albumArt = artworkUri
                            )

                            val resumePos = ctrl.currentPosition.takeIf { it > 0L }
                                ?: playbackStateManager.currentPosition.value.coerceAtLeast(0L)

                            if (ctrl.mediaItemCount <= 1) {
                                ctrl.setMediaItem(freshMediaItem, resumePos)
                            } else {
                                val idx = ctrl.currentMediaItemIndex
                                if (idx in 0 until ctrl.mediaItemCount) {
                                    ctrl.replaceMediaItem(idx, freshMediaItem)
                                    ctrl.seekTo(idx, resumePos)
                                } else {
                                    ctrl.setMediaItem(freshMediaItem, resumePos)
                                }
                            }
                            ctrl.prepare()
                            ctrl.play()
                            playbackStateManager.updatePlayingState(true)
                            playbackErrorHandler.clearPlaybackError()
                        }
                    } else {
                        Log.e("MusicController", "[ONLINE_RECOVERY_FAILED] videoId=$videoId attempt $retryAttempt returned null")
                        withContext(Dispatchers.Main) {
                            if (token != currentRecoveryToken || !isActive) return@withContext
                            if (retryAttempt < MAX_ONLINE_RETRIES) {
                                onPlayerError(error)
                            } else {
                                onlineRetryCount.remove(videoId)
                                handleOnlineFailureExhausted(mediaId, videoId, error, isOnline = true)
                            }
                        }
                    }
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                super.onShuffleModeEnabledChanged(shuffleModeEnabled)
                playbackStateManager.updateShuffle(shuffleModeEnabled)
                saveShuffleMode(shuffleModeEnabled)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                super.onRepeatModeChanged(repeatMode)
                // Do not overwrite user's REPEAT_MODE_ALL when ExoPlayer has a 1-item online queue
                val userMode = playbackStateManager.repeatMode.value
                if (repeatMode == Player.REPEAT_MODE_OFF && userMode == Player.REPEAT_MODE_ALL) {
                    return
                }
                playbackStateManager.updateRepeatMode(repeatMode)
                saveRepeatMode(repeatMode)
            }
        })
    }

    private fun handlePlaybackEnded() {
        val controller = mediaController
        val mediaId = controller?.currentMediaItem?.mediaId ?: ""

        // 1. Repeat One: replay the current song immediately
        if (playbackStateManager.repeatMode.value == Player.REPEAT_MODE_ONE) {
            playbackCompletionGuard.reset() // <-- CRITICAL FIX: Reset guard so song loops infinitely!
            if (controller != null && controller.mediaItemCount > 0) {
                controller.seekTo(0L)
                controller.play()
            } else if (currentQueueIndex in _songQueue.indices) {
                playOnlineQueueIndex(currentQueueIndex)
            }
            return
        }

        val currentIndex = synchronized(_songQueue) {
            _songQueue.indexOfFirst {
                !mediaId.isBlank() && (it.id == mediaId || it.videoId == mediaId)
            }.takeIf { it != -1 } ?: currentQueueIndex
        }

        // 1b. Manually queued priority track ("Play Next" / "Add to Queue") always plays next,
        // even when Shuffle is ON.
        val priorityNext = synchronized(_songQueue) {
            resolvePriorityNextIndexLocked(currentIndex)?.let { idx ->
                consumePriorityAtLocked(idx)
                idx to _songQueue[idx]
            }
        }
        if (priorityNext != null) {
            val (priorityIdx, prioritySong) = priorityNext
            if (currentIndex in _songQueue.indices) playbackHistory.push(currentIndex)
            Log.d("MusicController", "Advancing to manually queued priority song at index $priorityIdx")
            if (controller != null && !isOnlineEntity(prioritySong) &&
                controller.mediaItemCount == _songQueue.size &&
                priorityIdx in 0 until controller.mediaItemCount
            ) {
                controller.seekTo(priorityIdx, C.TIME_UNSET)
                controller.play()
            } else {
                playOnlineQueueIndex(priorityIdx)
            }
            return
        }

        // 2. Multi-item pure local queue inside ExoPlayer
        if (controller != null && controller.mediaItemCount > 1 && controller.hasNextMediaItem()) {
            controller.seekToNext()
            return
        }

        // 3. Shuffle Mode: pick a random unplayed song from _songQueue
        if (playbackStateManager.isShuffleOn.value && _songQueue.size > 1) {
            val validIndices = _songQueue.indices.filter { it != currentIndex }
            val nextIndex = validIndices.randomOrNull() ?: 0
            if (currentIndex in _songQueue.indices) playbackHistory.push(currentIndex)
            Log.d("MusicController", "Shuffle selected next queue song at index $nextIndex")
            playOnlineQueueIndex(nextIndex)
            return
        }

        // 4. Normal Sequential Next in _songQueue
        if (currentIndex != -1 && currentIndex + 1 < _songQueue.size) {
            playbackHistory.push(currentIndex)
            Log.d("MusicController", "Advancing to next queue song at index ${currentIndex + 1}")
            playOnlineQueueIndex(currentIndex + 1)
            return
        }

        // 5. Repeat All: loop back to index 0
        if (playbackStateManager.repeatMode.value == Player.REPEAT_MODE_ALL && _songQueue.isNotEmpty()) {
            if (currentIndex in _songQueue.indices) playbackHistory.push(currentIndex)
            Log.d("MusicController", "Queue loop under REPEAT_MODE_ALL, restarting from index 0")
            playbackCompletionGuard.reset()
            playOnlineQueueIndex(0)
            return
        }

        // 6. Queue finished & Repeat Off -> request Autoplay Recommendation
        if (shouldAutoLoadMore()) {
            Log.d("MusicController", "Queue ended, emitting SongCompleted for autoplay recommendation")
            playbackEventBus.emit(PlaybackEvent.SongCompleted(mediaId))
        } else {
            Log.d("MusicController", "Queue ended and auto-load-more disabled")
            playbackStateManager.updatePlayingState(false)
        }
    }

    private fun runOnApplicationThread(action: (MediaController) -> Unit) {
        val controller = mediaController ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (controller.isConnected) {
                action(controller)
            }
        } else {
            Handler(Looper.getMainLooper()).post {
                val c = mediaController
                if (c != null && c.isConnected) {
                    action(c)
                }
            }
        }
    }

    private fun startPositionUpdater() {
        positionJob?.cancel()
        positionJob = scope.launch(Dispatchers.Main.immediate) {
            val controller = mediaController
            Log.d("MusicController", "PositionUpdater: started on thread=${Thread.currentThread().name} connected=${controller?.isConnected} state=${controller?.playbackState}")
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null && ctrl.isConnected) {
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        val pos = ctrl.currentPosition
                        playbackStateManager.updatePosition(pos)
                        scrobbleManager.onPlaybackProgress(pos)
                        val pendingHist = pendingHistoryEntry
                        if (pendingHist != null && !pendingHist.recorded) {
                            val thresholdMs = (com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.historyDuration * 1000f).toLong().coerceAtLeast(0L)
                            if (pos >= thresholdMs) {
                                recordHistoryEntry(pendingHist)
                            }
                        }
                        val dur = ctrl.duration
                        if (dur > 0L) {
                            playbackStateManager.updateDuration(dur)
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            val c = mediaController
                            if (c != null && c.isConnected) {
                                val pos = c.currentPosition
                                playbackStateManager.updatePosition(pos)
                                val dur = c.duration
                                if (dur > 0L) {
                                    playbackStateManager.updateDuration(dur)
                                }
                            }
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopPositionUpdater() {
        positionJob?.cancel()
        positionJob = null
        if (Looper.myLooper() == Looper.getMainLooper()) {
            val controller = mediaController
            if (controller != null && controller.isConnected) {
                playbackStateManager.updatePosition(controller.currentPosition)
            }
        } else {
            scope.launch(Dispatchers.Main.immediate) {
                val controller = mediaController
                if (controller != null && controller.isConnected) {
                    playbackStateManager.updatePosition(controller.currentPosition)
                }
            }
        }
    }

    /**
     * Resolves locally downloaded artwork (`filesDir/artwork/<id>.jpg` or companion `.jpg`)
     * before falling back to remote URLs so offline playback always displays the song poster
     * even when the song's DB/playlist metadata still holds a googleusercontent.com URL.
     */
    private fun resolveOfflineArtworkUri(song: SongEntity): String? {
        val artDir = java.io.File(context.filesDir, "artwork")
        val candidateIds = listOfNotNull(
            song.videoId?.takeIf { it.isNotBlank() },
            song.id.removePrefix("online://").removePrefix("spotify:").takeIf { it.isNotBlank() },
            song.id.takeIf { it.isNotBlank() }
        ).distinct()
        for (cid in candidateIds) {
            val localArtFile = java.io.File(artDir, "$cid.jpg")
            if (localArtFile.exists() && localArtFile.length() > 512L) {
                return android.net.Uri.fromFile(localArtFile).toString()
            }
        }
        if (song.path.startsWith("/") || song.path.startsWith("file://")) {
            val cleanPath = if (song.path.startsWith("file://")) android.net.Uri.parse(song.path).path else song.path
            if (!cleanPath.isNullOrBlank()) {
                val audioFile = java.io.File(cleanPath)
                val companionJpg = audioFile.parentFile?.let { java.io.File(it, "${audioFile.nameWithoutExtension}.jpg") }
                if (companionJpg != null && companionJpg.exists() && companionJpg.length() > 512L) {
                    return android.net.Uri.fromFile(companionJpg).toString()
                }
            }
        }
        return when {
            !song.albumArt.isNullOrBlank() -> song.albumArt
            !song.videoId.isNullOrBlank() -> "https://img.youtube.com/vi/${song.videoId}/hqdefault.jpg"
            else -> null
        }
    }

    private fun updateCurrentSong() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { updateCurrentSong() }
            return
        }
        val controller = mediaController ?: return
        val currentItem = controller.currentMediaItem
        val mediaId = currentItem?.mediaId
        val uriStr = currentItem?.localConfiguration?.uri?.toString()

        val song = if (currentItem != null) {
            _songQueue.firstOrNull {
                (!mediaId.isNullOrBlank() && (it.id == mediaId || it.videoId == mediaId)) ||
                (!uriStr.isNullOrBlank() && it.path == uriStr)
            } ?: if (controller.mediaItemCount == _songQueue.size && controller.currentMediaItemIndex in _songQueue.indices) {
                val candidate = _songQueue[controller.currentMediaItemIndex]
                if (mediaId.isNullOrBlank() || candidate.id == mediaId || candidate.videoId == mediaId) {
                    candidate
                } else null
            } else null
        } else null

        if (song != null) {
            val resolvedArt = resolveOfflineArtworkUri(song)
            val songWithArt = if (song.albumArt != resolvedArt && !resolvedArt.isNullOrBlank()) {
                song.copy(albumArt = resolvedArt)
            } else {
                song
            }
            playbackStateManager.updateCurrentSong(songWithArt)
        } else if (currentItem != null) {
            val metadata = currentItem.mediaMetadata
            val isLocalFallback = isDefinitelyLocalPath(uriStr)
            val ytId = if (isLocalFallback) null else mediaId?.takeIf { it.isNotBlank() }
            val localArtFile = ytId?.let { java.io.File(java.io.File(context.filesDir, "artwork"), "$it.jpg") }
            val resolvedArt = when {
                localArtFile != null && localArtFile.exists() && localArtFile.length() > 512L ->
                    android.net.Uri.fromFile(localArtFile).toString()
                metadata.artworkUri != null ->
                    metadata.artworkUri.toString()
                ytId != null ->
                    "https://img.youtube.com/vi/$ytId/hqdefault.jpg"
                else -> null
            }
            val fallbackSong = SongEntity(
                id = mediaId ?: java.util.UUID.randomUUID().toString(),
                title = metadata.title?.toString() ?: "Unknown Track",
                artist = metadata.artist?.toString() ?: "Unknown Artist",
                album = metadata.albumTitle?.toString() ?: "Music",
                duration = controller.duration.coerceAtLeast(0L),
                path = uriStr ?: "",
                albumArt = resolvedArt,
                dateAdded = System.currentTimeMillis(),
                videoId = ytId
            )
            playbackStateManager.updateCurrentSong(fallbackSong)
        }

        if (currentItem != null) {
            val isLocal = isDefinitelyLocalPath(uriStr) || isDefinitelyLocalPath(song?.path)
            val isOnline = uriStr?.startsWith("http") == true ||
                uriStr?.startsWith("online://") == true ||
                (!isLocal && mediaId != null && mediaId.length == 11)
            if (isOnline && !mediaId.isNullOrBlank()) {
                val metadata = currentItem.mediaMetadata
                val art = song?.albumArt ?: metadata.artworkUri?.toString() ?: "https://img.youtube.com/vi/$mediaId/hqdefault.jpg"
                val onlineSong = OnlineSong(
                    videoId = mediaId,
                    title = song?.title ?: metadata.title?.toString() ?: "Unknown Track",
                    artist = song?.artist ?: metadata.artist?.toString() ?: "Unknown Artist",
                    thumbnailUrl = art,
                    durationMs = controller.duration.coerceAtLeast(0L),
                    durationText = "",
                    streamUrl = uriStr ?: "online://$mediaId"
                )
                playbackStateManager.updateCurrentOnlineSong(onlineSong)
            }
        }
    }

    // ── Online Playback Recovery Helpers ──────────────────────────────────────

    private fun isDefinitelyLocalPath(path: String?): Boolean =
        !path.isNullOrBlank() && (path.startsWith("/") || path.startsWith("file://") || path.startsWith("content://"))

    private fun isOnlineTrack(mediaId: String?, uriStr: String?): Boolean {
        if (mediaId.isNullOrBlank() && uriStr.isNullOrBlank()) return false
        if (uriStr?.startsWith("http://") == true ||
            uriStr?.startsWith("https://") == true ||
            uriStr?.startsWith("online://") == true) {
            return true
        }
        val queueItem = _songQueue.firstOrNull { it.id == mediaId || it.videoId == mediaId }
        if (queueItem != null) {
            val path = queueItem.path
            if (path.startsWith("http") || path.startsWith("online://")) return true
            if (isDefinitelyLocalPath(path)) {
                if (path.startsWith("content://") || queueItem.videoId.isNullOrBlank()) {
                    return false
                }
                val fsPath = if (path.startsWith("file://")) {
                    Uri.parse(path).path ?: path.removePrefix("file://")
                } else {
                    path
                }
                return !java.io.File(fsPath).exists()
            }
            if (!queueItem.videoId.isNullOrBlank()) return true
        }
        if (isDefinitelyLocalPath(uriStr)) {
            return false
        }
        val onlineSong = playbackStateManager.currentOnlineSong.value
        if (onlineSong != null && (onlineSong.videoId == mediaId || onlineSong.streamUrl == uriStr)) {
            return true
        }
        if (mediaId != null && mediaId.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
            return true
        }
        return false
    }

    private fun extractVideoId(mediaId: String?, uriStr: String?): String? {
        val queueItem = _songQueue.firstOrNull { it.id == mediaId || it.videoId == mediaId }
        queueItem?.videoId?.let { if (it.isNotBlank()) return it }
        val onlineSong = playbackStateManager.currentOnlineSong.value
        if (onlineSong != null && onlineSong.videoId.isNotBlank()) {
            if (onlineSong.videoId == mediaId || onlineSong.streamUrl == uriStr) {
                return onlineSong.videoId
            }
        }
        if (mediaId != null) {
            if (mediaId.startsWith("online://")) return mediaId.removePrefix("online://")
            if (mediaId.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) return mediaId
        }
        if (uriStr != null && uriStr.startsWith("online://")) {
            return uriStr.removePrefix("online://")
        }
        return queueItem?.id?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{11}$")) }
    }

    private fun isRetryableOnlineError(error: PlaybackException): Boolean {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
            else -> {
                val cause = error.cause
                cause is java.io.IOException ||
                cause is java.net.SocketTimeoutException ||
                cause is java.net.UnknownHostException ||
                cause is androidx.media3.datasource.HttpDataSource.HttpDataSourceException
            }
        }
    }

    private fun handleOnlineFailureExhausted(
        mediaId: String,
        videoId: String,
        error: PlaybackException,
        isOnline: Boolean = isOnlineTrack(mediaId, mediaController?.currentMediaItem?.localConfiguration?.uri?.toString())
    ) {
        val isAutoplayTrack = isCurrentTrackAutoplayRecommendation ||
            _songQueue.firstOrNull { it.id == mediaId || it.videoId == videoId }?.album == "Recommended"

        val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        val autoSkip = studio.autoSkipNextOnError
        if (isAutoplayTrack) {
            Log.w("MusicController", "[AUTOPLAY_SKIP_FAILED_TRACK] videoId=$videoId, advancing to next recommendation")
            playbackEventBus.emit(PlaybackEvent.SongError(mediaId.ifBlank { videoId }, "Exhausted retries"))
            if (shouldAutoLoadMore()) {
                playbackEventBus.emit(PlaybackEvent.AutoplayRequested)
            } else {
                playbackStateManager.updatePlayingState(false)
                playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
            }
        } else {
            val ctrl = mediaController
            val currentMediaId = mediaId.ifBlank { videoId }
            val currentIndex = _songQueue.indexOfFirst {
                it.id == currentMediaId || it.videoId == currentMediaId
            }
            val hasNextInQueue = (ctrl?.hasNextMediaItem() == true) || (currentIndex != -1 && currentIndex + 1 < _songQueue.size)
            playbackEventBus.emit(PlaybackEvent.SongError(currentMediaId, error.message ?: "Playback failed"))
            playbackErrorHandler.handleError(error, hasNextInQueue, isOnline = isOnline, videoId = videoId.ifBlank { null })
            if (hasNextInQueue) {
                skipToNext()
            } else if (autoSkip && shouldAutoLoadMore()) {
                playbackEventBus.emit(PlaybackEvent.AutoplayRequested)
            } else {
                playbackStateManager.updatePlayingState(false)
                playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
            }
        }
    }

    private fun cancelActiveRecovery(reason: String) {
        if (activeRecoveryJob != null) {
            Log.d("MusicController", "Cancelling active recovery: $reason")
            activeRecoveryJob?.cancel()
            activeRecoveryJob = null
        }
        currentRecoveryToken++
        onlineRetryCount.clear()
        inPlaceRetryCount.clear()
    }

    private fun stopAuxiliaryAudioForManualSwitch(pauseActiveController: Boolean = false) {
        audioFeatureManagers.abortActiveCrossfade(scope)
        runCatching {
            val mixer = stemPlaybackMixer.get()
            if (mixer.activeTrack.value != null || mixer.isPlaying.value) {
                mixer.stop()
            }
        }
        if (pauseActiveController) {
            runOnApplicationThread { it.pause() }
        }
    }

    // ── Local Playback ────────────────────────────────────────────────────────

    private fun normalizeQueueForStudio(
        songs: List<SongEntity>,
        startIndex: Int
    ): Pair<List<SongEntity>, Int> {
        if (songs.isEmpty()) return songs to 0
        val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        var list = songs
        var idx = startIndex.coerceIn(0, songs.size - 1)
        val anchorSong = list[idx]

        if (studio.preventDuplicateTracks && list.size > 1) {
            val seen = HashSet<String>()
            val deduped = ArrayList<SongEntity>(list.size)
            val anchorKey = queueKey(anchorSong)
            var newAnchorIdx = 0
            list.forEachIndexed { i, item ->
                val key = queueKey(item)
                if (i == idx) {
                    if (seen.add(key)) {
                        newAnchorIdx = deduped.size
                        deduped.add(item)
                    } else {
                        newAnchorIdx = deduped.indexOfFirst { queueKey(it) == anchorKey }.coerceAtLeast(0)
                    }
                } else if (seen.add(key)) {
                    deduped.add(item)
                }
            }
            list = deduped
            idx = newAnchorIdx.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        }

        if (studio.shufflePlaylistFirst && playbackStateManager.isShuffleOn.value && list.size > 1) {
            val head = list[idx]
            val tail = list.filterIndexed { i, _ -> i != idx }.shuffled()
            list = buildList(list.size) {
                add(head)
                addAll(tail)
            }
            idx = 0
        }
        return list to idx
    }

    fun playSongs(songs: List<SongEntity>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        playbackErrorHandler.clearPlaybackError()
        val (normalizedSongs, clampedIndex) = normalizeQueueForStudio(songs, startIndex)
        playbackActionToken.incrementAndGet()
        stopAuxiliaryAudioForManualSwitch()
        cancelActiveRecovery("playSongs")
        isNavigatingHistory = false
        isCurrentTrackAutoplayRecommendation = false
        val selectedSong = normalizedSongs[clampedIndex]

        if (syncPlaybackInterceptor?.onPlayRequested(selectedSong, clampedIndex) == true) {
            Log.d("MusicController", "[SYNC PLAY INTERCEPT] Intercepted playback request for: ${selectedSong.title}")
            val resolvedArt = selectedSong.albumArt ?: selectedSong.videoId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
            val songWithArt = if (selectedSong.albumArt.isNullOrBlank() && !resolvedArt.isNullOrBlank()) {
                selectedSong.copy(albumArt = resolvedArt)
            } else {
                selectedSong
            }
            val updatedSongs = normalizedSongs.toMutableList()
            updatedSongs[clampedIndex] = songWithArt
            _songQueue.clear()
            priorityQueuedKeys.clear()
            _songQueue.addAll(updatedSongs)
            _playbackQueue.value = _songQueue.toList()
            persistQueueSnapshot()
            playbackStateManager.updateCurrentSong(songWithArt)
            return
        }

        Log.d("MusicController", "[QUEUE_CREATED] size=${normalizedSongs.size} startIndex=$clampedIndex firstId=${normalizedSongs.firstOrNull()?.id}")
        _songQueue.clear()
            priorityQueuedKeys.clear()
        _songQueue.addAll(normalizedSongs)
        _playbackQueue.value = _songQueue.toList()
        currentQueueIndex = clampedIndex
        persistQueueSnapshot()

        val rawTarget = normalizedSongs[clampedIndex]
        val resolvedTargetArt = resolveOfflineArtworkUri(rawTarget)
        val targetSong = if (!resolvedTargetArt.isNullOrBlank() && rawTarget.albumArt != resolvedTargetArt) {
            rawTarget.copy(albumArt = resolvedTargetArt)
        } else rawTarget
        val isTargetLocal = isDefinitelyLocalPath(targetSong.path)
        if (isTargetLocal) {
            playbackStateManager.updateCurrentOnlineSong(null)
        } else {
            val resolvedVideoId = targetSong.videoId ?: targetSong.path.removePrefix("online://").takeIf { it.isNotBlank() } ?: targetSong.id
            playbackStateManager.updateCurrentOnlineSong(
                OnlineSong(
                    videoId = resolvedVideoId,
                    title = targetSong.title,
                    artist = targetSong.artist,
                    thumbnailUrl = resolvedTargetArt ?: "https://img.youtube.com/vi/$resolvedVideoId/hqdefault.jpg",
                    durationMs = targetSong.duration
                )
            )
        }
        playbackStateManager.updateCurrentSong(targetSong)
        playbackStateManager.updatePosition(0L)

        val requests = normalizedSongs.map { song ->
            val isLocalFile = isDefinitelyLocalPath(song.path)
            PlayRequest(
                songId = song.id,
                title = song.title,
                artist = song.artist,
                playbackSource = if (isLocalFile) PlaybackSourceType.LOCAL else PlaybackSourceType.ONLINE,
                localUri = if (isLocalFile) song.path else null,
                albumArt = song.albumArt
            )
        }

        playbackRouter.play(scope, this, requests, clampedIndex)
    }

    /**
     * Unified play dispatcher: plays any PlayableSong regardless of source.
     */
    fun playSong(song: PlayableSong) {
        when (song) {
            is PlayableSong.Local -> playSongs(listOf(song.entity), 0)
            is PlayableSong.Downloaded -> playDownloadedSong(song.entity)
            is PlayableSong.Online -> {
                val onlineSong = OnlineSong(
                    videoId = song.id,
                    title = song.title,
                    artist = song.artist,
                    thumbnailUrl = song.thumbnailUrl ?: "",
                    durationMs = song.durationMs
                )
                playOnlineSong(onlineSong)
            }
        }
    }

    /**
     * Queue an entire playlist and start playback from [startIndex].
     * Supports Local, Downloaded, and Online songs. Converts all to SongEntity for ExoPlayer queue.
     */
    fun playPlaylist(songs: List<PlayableSong>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val entities = songs.map { playable ->
            when (playable) {
                is PlayableSong.Local -> playable.entity
                is PlayableSong.Downloaded -> SongEntity(
                    id = playable.entity.id,
                    title = playable.entity.title,
                    artist = playable.entity.artist,
                    album = playable.entity.album.ifBlank { "Downloads" },
                    duration = playable.entity.durationMs,
                    path = playable.entity.localPath,
                    albumArt = playable.entity.thumbnailUrl,
                    dateAdded = playable.entity.downloadedAt,
                    videoId = playable.entity.id
                )
                is PlayableSong.Online -> SongEntity(
                    id = playable.id,
                    title = playable.title,
                    artist = playable.artist,
                    album = "YouTube Music",
                    duration = playable.durationMs,
                    path = "online://${playable.id}",
                    albumArt = playable.thumbnailUrl,
                    dateAdded = System.currentTimeMillis(),
                    videoId = playable.id
                )
            }
        }
        if (entities.isEmpty()) return
        cancelActiveRecovery("playDownloadedSongs")
        isCurrentTrackAutoplayRecommendation = false
        val clampedIndex = startIndex.coerceIn(0, entities.size - 1)
        playSongs(entities, clampedIndex)
    }

    // ── Online Streaming ──────────────────────────────────────────────────────

    fun playOnlineSongs(songs: List<OnlineSong>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        playbackErrorHandler.clearPlaybackError()
        playbackActionToken.incrementAndGet()
        stopAuxiliaryAudioForManualSwitch()
        cancelActiveRecovery("playOnlineSongs")
        isNavigatingHistory = false
        isCurrentTrackAutoplayRecommendation = false
        val clampedIndex = startIndex.coerceIn(0, songs.size - 1)
        val selectedSong = songs[clampedIndex]

        val rawSynthetics = songs.map { s ->
            val artUrl = s.thumbnailUrl.ifBlank { "https://img.youtube.com/vi/${s.videoId}/hqdefault.jpg" }
            SongEntity(
                id = s.videoId,
                title = s.title,
                artist = s.artist,
                album = "Online",
                duration = s.durationMs,
                path = s.streamUrl ?: "online://${s.videoId}",
                albumArt = artUrl,
                dateAdded = System.currentTimeMillis(),
                videoId = s.videoId
            )
        }
        val (syntheticSongs, normalizedStartIdx) = normalizeQueueForStudio(rawSynthetics, clampedIndex)
        val selectedSynthetic = syntheticSongs[normalizedStartIdx]

        if (syncPlaybackInterceptor?.onPlayRequested(selectedSynthetic, normalizedStartIdx) == true) {
            Log.d("MusicController", "[SYNC PLAY INTERCEPT] Intercepted online playback request for: ${selectedSynthetic.title}")
            _songQueue.clear()
            priorityQueuedKeys.clear()
            _songQueue.addAll(syntheticSongs)
            _playbackQueue.value = _songQueue.toList()
            persistQueueSnapshot()
            playbackStateManager.updateCurrentSong(selectedSynthetic)
            playbackStateManager.updateCurrentOnlineSong(selectedSong)
            return
        }

        _songQueue.clear()
            priorityQueuedKeys.clear()
        _songQueue.addAll(syntheticSongs)
        _playbackQueue.value = _songQueue.toList()
        persistQueueSnapshot()

        playOnlineQueueIndex(normalizedStartIdx)
    }

    /**
     * Replaces everything AFTER the currently playing online song with [upcoming] without touching
     * ExoPlayer or the playing track (MusicController's _songQueue alone decides what plays next).
     * Does nothing if the user already moved on to another song in the meantime.
     */
    fun replaceUpcomingOnlineQueue(currentVideoId: String, upcoming: List<OnlineSong>) {
        if (upcoming.isEmpty()) return
        val idx = _songQueue.indexOfFirst { it.videoId == currentVideoId || it.id == currentVideoId }
        if (idx == -1 || idx != currentQueueIndex) return

        val kept = _songQueue.subList(0, idx + 1).toList()
        val keptIds = kept.map { it.videoId ?: it.id }.toSet()
        val tail = upcoming
            .filter { it.videoId !in keptIds }
            .distinctBy { it.videoId }
            .map { s ->
                val artUrl = s.thumbnailUrl.ifBlank { "https://img.youtube.com/vi/${s.videoId}/hqdefault.jpg" }
                SongEntity(
                    id = s.videoId,
                    title = s.title,
                    artist = s.artist,
                    album = "Online",
                    duration = s.durationMs,
                    path = s.streamUrl ?: "online://${s.videoId}",
                    albumArt = artUrl,
                    dateAdded = System.currentTimeMillis(),
                    videoId = s.videoId
                )
            }
        if (tail.isEmpty()) return

        _songQueue.clear()
            priorityQueuedKeys.clear()
        _songQueue.addAll(kept)
        _songQueue.addAll(tail)
        _playbackQueue.value = _songQueue.toList()
        persistQueueSnapshot()
    }

    fun playOnlineQueueIndex(index: Int, fromAutoCrossfade: Boolean = false) {
        if (index !in _songQueue.indices) return
        playbackErrorHandler.clearPlaybackError()
        if (!fromAutoCrossfade) {
            stopAuxiliaryAudioForManualSwitch()
        }
        cancelActiveRecovery("playOnlineQueueIndex")
        currentQueueIndex = index
        val rawTargetEntity = _songQueue[index]
        val isTargetOnline = isOnlineEntity(rawTargetEntity)
        val vId = rawTargetEntity.videoId ?: rawTargetEntity.id
        val artUrl = resolveOfflineArtworkUri(rawTargetEntity)
            ?: if (isTargetOnline) "https://img.youtube.com/vi/$vId/hqdefault.jpg" else null
        val targetEntity = if (!artUrl.isNullOrBlank() && rawTargetEntity.albumArt != artUrl) {
            rawTargetEntity.copy(albumArt = artUrl)
        } else {
            rawTargetEntity
        }
        if (isTargetOnline) {
            val onlineSong = OnlineSong(
                videoId = vId,
                title = targetEntity.title,
                artist = targetEntity.artist,
                thumbnailUrl = artUrl ?: "https://img.youtube.com/vi/$vId/hqdefault.jpg",
                durationMs = targetEntity.duration,
                durationText = "",
                streamUrl = if (targetEntity.path.startsWith("http")) targetEntity.path else null
            )
            playbackStateManager.updateCurrentSong(targetEntity)
            playbackStateManager.updateCurrentOnlineSong(onlineSong)
        } else {
            playbackStateManager.updateCurrentOnlineSong(null)
            playbackStateManager.updateCurrentSong(targetEntity)
        }
        if (!fromAutoCrossfade) {
            playbackStateManager.updatePosition(0L)
            playbackStateManager.updateDuration(targetEntity.duration)
        }

        val requests = _songQueue.map { entity ->
            val entityIsLocal = isDefinitelyLocalPath(entity.path)
            val entityVid = if (entityIsLocal) entity.id else (entity.videoId ?: entity.id)
            val entityArt = entity.albumArt ?: if (!entityIsLocal) "https://img.youtube.com/vi/$entityVid/hqdefault.jpg" else null
            PlayRequest(
                songId = entityVid,
                title = entity.title,
                artist = entity.artist,
                playbackSource = if (entityIsLocal) PlaybackSourceType.LOCAL else PlaybackSourceType.ONLINE,
                localUri = entity.path,
                streamUrl = if (entity.path.startsWith("http")) entity.path else null,
                albumArt = entityArt
            )
        }
        playbackRouter.play(scope, this, requests, index)
    }

    fun playOnlineSong(song: OnlineSong) {
        playOnlineSongs(listOf(song), 0)
    }

    fun playDownloadedSongs(songs: List<DownloadedSongEntity>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        playbackActionToken.incrementAndGet()
        val entities = songs.map { d ->
            SongEntity(
                id = d.id,
                title = d.title,
                artist = d.artist,
                album = d.album.ifBlank { "Downloads" },
                duration = d.durationMs,
                path = d.localPath,
                albumArt = d.thumbnailUrl,
                dateAdded = d.downloadedAt,
                videoId = d.id
            )
        }
        val clampedIndex = startIndex.coerceIn(0, entities.size - 1)
        playSongs(entities, clampedIndex)
    }

    fun playDownloadedSong(song: DownloadedSongEntity) {
        scope.launch {
            val downloads = withContext(Dispatchers.IO) {
                downloadedSongDao.getAllDownloadsSync()
            }
            if (downloads.isEmpty()) {
                val localSong = SongEntity(
                    id = song.id,
                    title = song.title,
                    artist = song.artist,
                    album = song.album.ifBlank { "Downloads" },
                    duration = song.durationMs,
                    path = song.localPath,
                    albumArt = song.thumbnailUrl,
                    dateAdded = song.downloadedAt,
                    videoId = song.id
                )
                playSongs(listOf(localSong), 0)
                return@launch
            }

            val startIndex = downloads.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
            playDownloadedSongs(downloads, startIndex)
        }
    }

    // ── Controls ──────────────────────────────────────────────────────────────

    fun playPause() {
        if (playbackStateManager.isPlaying.value) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        playbackActionToken.incrementAndGet()
        if (syncPlaybackInterceptor?.onResumeRequested() == true) {
            return
        }
        playbackErrorHandler.clearPlaybackError()
        try {
            context.startService(android.content.Intent(context, MusicService::class.java))
        } catch (_: Exception) {}
        runOnApplicationThread { controller ->
            val needsRecovery = controller.playerError != null ||
                controller.playbackState == Player.STATE_IDLE ||
                controller.playbackState == Player.STATE_ENDED ||
                (controller.playbackState == Player.STATE_BUFFERING && !controller.isPlaying) ||
                controller.mediaItemCount == 0 ||
                playbackStateManager.playbackMachineState.value == PlaybackMachineState.FAILED

            if (needsRecovery) {
                val activeSong = _songQueue.getOrNull(currentQueueIndex)
                    ?: playbackStateManager.currentSong.value
                val activeOnline = playbackStateManager.currentOnlineSong.value
                val videoId = activeSong?.let { extractVideoId(it.id, it.path) }
                    ?: activeOnline?.videoId
                val isOnline = activeOnline != null ||
                    (activeSong != null && isOnlineTrack(activeSong.id, activeSong.path))

                if (isOnline && !videoId.isNullOrBlank()) {
                    val savedPos = playbackStateManager.currentPosition.value.coerceAtLeast(0L)
                    val title = activeSong?.title ?: activeOnline?.title ?: "Online Song"
                    val artist = activeSong?.artist ?: activeOnline?.artist ?: ""
                    val art = activeSong?.albumArt ?: activeOnline?.thumbnailUrl
                        ?: "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
                    val songId = activeSong?.id ?: videoId
                    Log.i("MusicController", "Resuming idle/failed online track $videoId at ${savedPos}ms")
                    playbackStateManager.updateMachineState(PlaybackMachineState.RECOVERING)
                    scope.launch {
                        val freshUrl = withContext(Dispatchers.IO) {
                            runCatching { playbackSourceResolver.resolveFreshStreamUrl(videoId) }.getOrNull()
                        }
                        if (!freshUrl.isNullOrBlank()) {
                            withContext(Dispatchers.Main) {
                                val ctrl = mediaController ?: return@withContext
                                val freshItem = mediaItemFactory.createMediaItem(
                                    songId = songId,
                                    path = freshUrl,
                                    title = title,
                                    artist = artist,
                                    albumArt = art
                                )
                                ctrl.setMediaItem(freshItem, savedPos)
                                ctrl.prepare()
                                ctrl.play()
                                playbackStateManager.updatePlayingState(true)
                                playbackErrorHandler.clearPlaybackError()
                            }
                        } else {
                            playbackStateManager.updatePlayingState(false)
                            playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
                            playbackErrorHandler.setCustomError("Failed to load audio stream. Please check connection.")
                        }
                    }
                    return@runOnApplicationThread
                } else if (controller.mediaItemCount > 0) {
                    controller.prepare()
                    controller.play()
                    return@runOnApplicationThread
                }
            }
            controller.play()
        }
    }

    fun pause() {
        if (syncPlaybackInterceptor?.onPauseRequested() == true) {
            return
        }
        runOnApplicationThread { it.pause() }
    }

    fun skipToNext(fromAutoCrossfade: Boolean = false) {
        playbackErrorHandler.clearPlaybackError()
        if (!fromAutoCrossfade) {
            stopAuxiliaryAudioForManualSwitch()
        }
        cancelActiveRecovery("skipToNext")
        if (syncPlaybackInterceptor?.onTrackSkipRequested(isNext = true) == true) {
            return
        }
        runOnApplicationThread { controller ->
            val currentMediaId = controller.currentMediaItem?.mediaId ?: ""
            if (currentMediaId.isNotEmpty()) {
                playbackEventBus.emit(PlaybackEvent.SongSkipped(currentMediaId))
            }
            val currentIndex = synchronized(_songQueue) {
                _songQueue.indexOfFirst {
                    !currentMediaId.isBlank() && (it.id == currentMediaId || it.videoId == currentMediaId)
                }.takeIf { it != -1 } ?: currentQueueIndex
            }

            val priorityNext = synchronized(_songQueue) {
                resolvePriorityNextIndexLocked(currentIndex)?.let { idx ->
                    consumePriorityAtLocked(idx)
                    idx to _songQueue[idx]
                }
            }
            if (priorityNext != null) {
                val (priorityIdx, prioritySong) = priorityNext
                if (currentIndex in _songQueue.indices) playbackHistory.push(currentIndex)
                if (!isOnlineEntity(prioritySong) &&
                    controller.mediaItemCount == _songQueue.size &&
                    priorityIdx in 0 until controller.mediaItemCount
                ) {
                    controller.seekTo(priorityIdx, C.TIME_UNSET)
                    controller.play()
                } else {
                    playOnlineQueueIndex(priorityIdx, fromAutoCrossfade = fromAutoCrossfade)
                }
                return@runOnApplicationThread
            }

            if (controller.mediaItemCount > 1 && controller.hasNextMediaItem()) {
                controller.seekToNext()
                return@runOnApplicationThread
            }

            if (playbackStateManager.isShuffleOn.value && _songQueue.size > 1) {
                val nextIndex = _songQueue.indices.filter { it != currentIndex }.randomOrNull() ?: 0
                if (currentIndex in _songQueue.indices) playbackHistory.push(currentIndex)
                playOnlineQueueIndex(nextIndex, fromAutoCrossfade = fromAutoCrossfade)
            } else if (currentIndex != -1 && currentIndex + 1 < _songQueue.size) {
                playbackHistory.push(currentIndex)
                playOnlineQueueIndex(currentIndex + 1, fromAutoCrossfade = fromAutoCrossfade)
            } else if (playbackStateManager.repeatMode.value == Player.REPEAT_MODE_ALL && _songQueue.isNotEmpty()) {
                if (currentIndex in _songQueue.indices) playbackHistory.push(currentIndex)
                playOnlineQueueIndex(0, fromAutoCrossfade = fromAutoCrossfade)
            } else if (playbackStateManager.repeatMode.value == Player.REPEAT_MODE_ONE && currentIndex in _songQueue.indices) {
                controller.seekTo(0L)
                controller.play()
            } else {
                if (shouldAutoLoadMore()) {
                    playbackEventBus.emit(PlaybackEvent.SongCompleted(currentMediaId))
                }
            }
        }
    }

    fun skipToPrevious() {
        playbackErrorHandler.clearPlaybackError()
        stopAuxiliaryAudioForManualSwitch()
        cancelActiveRecovery("skipToPrevious")
        if (syncPlaybackInterceptor?.onTrackSkipRequested(isNext = false) == true) {
            return
        }
        runOnApplicationThread { controller ->
            Log.d("MusicController", "[SKIP_PREV] pos=${controller.currentPosition} hasPrev=${controller.hasPreviousMediaItem()} historySize=${playbackHistory.size}")
            if (controller.currentPosition > 3000L) {
                controller.seekTo(0L)
                return@runOnApplicationThread
            }
            if (!playbackHistory.isEmpty()) {
                val prevIndex = playbackHistory.pop()
                if (prevIndex in _songQueue.indices) {
                    isNavigatingHistory = true
                    playOnlineQueueIndex(prevIndex)
                    return@runOnApplicationThread
                }
            }
            if (controller.mediaItemCount > 1 && controller.hasPreviousMediaItem()) {
                controller.seekToPrevious()
                return@runOnApplicationThread
            }
            val currentMediaId = controller.currentMediaItem?.mediaId ?: ""
            val currentIndex = _songQueue.indexOfFirst {
                (!currentMediaId.isNullOrBlank() && (it.id == currentMediaId || it.videoId == currentMediaId))
            }.takeIf { it != -1 } ?: currentQueueIndex
            if (currentIndex > 0) {
                playOnlineQueueIndex(currentIndex - 1)
                return@runOnApplicationThread
            }
            controller.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        if (syncPlaybackInterceptor?.onSeekRequested(positionMs) == true) {
            return
        }
        runOnApplicationThread { it.seekTo(positionMs) }
        playbackStateManager.updatePosition(positionMs)
    }

    private fun resolveSeekStepMs(): Long {
        val s = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        val totalSec = (s.seekAmountSeconds + if (s.seekExtraSeconds) 5 else 0).coerceIn(1, 60)
        return totalSec * 1000L
    }

    fun seekForward() {
        val cur = getCurrentPosition()
        val dur = playbackStateManager.currentDuration.value
        val target = if (dur > 0L && dur != C.TIME_UNSET) {
            (cur + resolveSeekStepMs()).coerceAtMost(dur)
        } else {
            cur + resolveSeekStepMs()
        }
        seekTo(target)
    }

    fun seekBackward() {
        val cur = getCurrentPosition()
        seekTo((cur - resolveSeekStepMs()).coerceAtLeast(0L))
    }

    fun getCurrentPosition(): Long {
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            mediaController?.currentPosition ?: playbackStateManager.currentPosition.value
        } else {
            playbackStateManager.currentPosition.value
        }
    }

    /** Clears the one-shot playback error after the UI has shown it. */
    fun clearPlaybackError() { playbackErrorHandler.clearPlaybackError() }

    // ── Sleep Timer ───────────────────────────────────────────────────────────

    private fun remainingSongMsForSleepTimer(): Long {
        val dur = playbackStateManager.currentDuration.value
        val pos = playbackStateManager.currentPosition.value
        return if (dur > 0L && dur != C.TIME_UNSET) (dur - pos).coerceAtLeast(0L) else -1L
    }

    fun startSleepTimer(
        minutes: Int,
        fadeOutSeconds: Int = 45,
        stopAfterCurrentSong: Boolean = false
    ) {
        sleepTimerManager.startSleepTimer(
            scope = scope,
            minutes = minutes,
            fadeOutSeconds = fadeOutSeconds,
            stopAfterCurrentSongOnTimeout = stopAfterCurrentSong,
            remainingSongMsProvider = ::remainingSongMsForSleepTimer,
            onFadeGainChanged = { gain -> audioFxService.sleepTimerGainMultiplier = gain },
            onTimerEnd = { pause() }
        )
    }

    fun startEndOfTrackSleepTimer(fadeOutSeconds: Int = 45) {
        sleepTimerManager.startEndOfTrackTimer(
            scope = scope,
            fadeOutSeconds = fadeOutSeconds,
            remainingSongMsProvider = ::remainingSongMsForSleepTimer,
            onFadeGainChanged = { gain -> audioFxService.sleepTimerGainMultiplier = gain },
            onTimerEnd = { pause() }
        )
    }

    fun cancelSleepTimer() {
        sleepTimerManager.cancelSleepTimer()
    }

    // ── Shuffle & Repeat ──────────────────────────────────────────────────────

    fun setShuffleEnabled(enabled: Boolean) {
        runOnApplicationThread { it.shuffleModeEnabled = enabled }
        playbackStateManager.updateShuffle(enabled)
        saveShuffleMode(enabled)
    }

    fun setRepeatMode(mode: Int) {
        runOnApplicationThread { controller ->
            val effectiveExoRepeat = if (controller.mediaItemCount <= 1 && mode == Player.REPEAT_MODE_ALL) {
                Player.REPEAT_MODE_OFF
            } else {
                mode
            }
            controller.repeatMode = effectiveExoRepeat
        }
        playbackStateManager.updateRepeatMode(mode)
        saveRepeatMode(mode)
    }

    fun cycleRepeatMode() {
        val current = playbackStateManager.repeatMode.value
        val next = when (current) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        setRepeatMode(next)
    }

    // ── PlaybackRouterDelegate Implementation ──────────────────────────────────

    override fun playMediaItems(mediaItems: List<MediaItem>, startIndex: Int) {
        playbackErrorHandler.clearPlaybackError()
        playbackActionToken.incrementAndGet()
        runOnApplicationThread { controller ->
            if (startIndex >= 0 && startIndex < mediaItems.size) {
                val userRepeat = playbackStateManager.repeatMode.value
                val effectiveExoRepeat = if (mediaItems.size <= 1 && userRepeat == Player.REPEAT_MODE_ALL) {
                    Player.REPEAT_MODE_OFF
                } else {
                    userRepeat
                }
                controller.repeatMode = effectiveExoRepeat
                controller.setMediaItems(mediaItems, startIndex, C.TIME_UNSET)
                controller.prepare()
                controller.play()

                val targetItem = mediaItems.getOrNull(startIndex)
                val mId = targetItem?.mediaId
                val uriStr = targetItem?.localConfiguration?.uri?.toString()
                val song = if (targetItem != null) {
                    _songQueue.firstOrNull {
                        (!mId.isNullOrBlank() && (it.id == mId || it.videoId == mId)) ||
                        (!uriStr.isNullOrBlank() && it.path == uriStr)
                    } ?: if (mediaItems.size == _songQueue.size && startIndex in _songQueue.indices) {
                        val candidate = _songQueue[startIndex]
                        if (mId.isNullOrBlank() || candidate.id == mId || candidate.videoId == mId) {
                            candidate
                        } else null
                    } else null
                } else null

                val effectiveSong = song ?: if (targetItem != null) {
                    val meta = targetItem.mediaMetadata
                    val art = meta.artworkUri?.toString() ?: mId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
                    SongEntity(
                        id = mId ?: java.util.UUID.randomUUID().toString(),
                        title = meta.title?.toString() ?: "Unknown Track",
                        artist = meta.artist?.toString() ?: "Unknown Artist",
                        album = meta.albumTitle?.toString() ?: "Online",
                        duration = controller.duration.coerceAtLeast(0L),
                        path = uriStr ?: "",
                        albumArt = art,
                        dateAdded = System.currentTimeMillis(),
                        videoId = mId
                    )
                } else null

                if (effectiveSong != null) {
                    val resolvedArt = resolveOfflineArtworkUri(effectiveSong)
                    val songWithArt = if (!resolvedArt.isNullOrBlank() && effectiveSong.albumArt != resolvedArt) {
                        effectiveSong.copy(albumArt = resolvedArt)
                    } else {
                        effectiveSong
                    }
                    playbackStateManager.updateCurrentSong(songWithArt)
                    playbackStateManager.updatePosition(0L)
                    playbackStateManager.updatePlayingState(true)
                }
            }
        }
    }

    override fun prepareMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
        onPrepared: () -> Unit
    ) {
        prepareMediaItems(mediaItems, startIndex, startPositionMs, onPrepared, onError = null)
    }

    fun prepareMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long = 0L,
        onPrepared: () -> Unit = {},
        onError: ((PlaybackException) -> Unit)? = null
    ) {
        playbackActionToken.incrementAndGet()
        runOnApplicationThread { controller ->
            if (startIndex >= 0 && startIndex < mediaItems.size) {
                controller.setMediaItems(mediaItems, startIndex, startPositionMs)
                controller.playWhenReady = false
                controller.prepare()

                val targetItem = mediaItems.getOrNull(startIndex)
                val mId = targetItem?.mediaId
                val uriStr = targetItem?.localConfiguration?.uri?.toString()
                val song = if (targetItem != null) {
                    _songQueue.firstOrNull {
                        (!mId.isNullOrBlank() && (it.id == mId || it.videoId == mId)) ||
                        (!uriStr.isNullOrBlank() && it.path == uriStr)
                    }
                } else null ?: if (mediaItems.size == _songQueue.size && startIndex in _songQueue.indices) {
                    _songQueue[startIndex]
                } else null

                if (song != null) {
                    val resolvedArt = song.albumArt ?: song.videoId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
                    val songWithArt = if (song.albumArt.isNullOrBlank() && !resolvedArt.isNullOrBlank()) {
                        song.copy(albumArt = resolvedArt)
                    } else {
                        song
                    }
                    playbackStateManager.updateCurrentSong(songWithArt)
                    playbackStateManager.updatePosition(startPositionMs)
                    playbackStateManager.updatePlayingState(false)
                }

                if (controller.playbackState == Player.STATE_READY) {
                    onPrepared()
                } else {
                    val listener = object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                                controller.removeListener(this)
                                onPrepared()
                            }
                        }
                        override fun onPlayerError(error: PlaybackException) {
                            controller.removeListener(this)
                            Log.e("MusicController", "prepareMediaItems player error", error)
                            if (onError != null) {
                                onError.invoke(error)
                            } else {
                                playbackStateManager.updatePlayingState(false)
                                playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
                            }
                        }
                    }
                    controller.addListener(listener)
                }
            }
        }
    }

    fun prepareForSync(song: SongEntity, startPositionMs: Long = 0L, onPrepared: () -> Unit = {}) {
        val resolvedArt = song.albumArt ?: song.videoId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
        val songWithArt = if (song.albumArt.isNullOrBlank() && !resolvedArt.isNullOrBlank()) {
            song.copy(albumArt = resolvedArt)
        } else {
            song
        }

        if (!_songQueue.any { it.id == songWithArt.id || (it.videoId != null && it.videoId == songWithArt.videoId) }) {
            _songQueue.clear()
            priorityQueuedKeys.clear()
            _songQueue.add(songWithArt)
            _playbackQueue.value = _songQueue.toList()
        }
        playbackStateManager.updateCurrentSong(songWithArt)

        val request = PlayRequest(
            songId = songWithArt.id,
            title = songWithArt.title,
            artist = songWithArt.artist,
            playbackSource = if (isDefinitelyLocalPath(songWithArt.path)) PlaybackSourceType.LOCAL else PlaybackSourceType.ONLINE,
            localUri = songWithArt.path,
            streamUrl = if (songWithArt.path.startsWith("http")) songWithArt.path else null,
            albumArt = songWithArt.albumArt
        )
        playbackRouter.prepare(scope, this, request, startPositionMs, onPrepared)
    }

    fun startPreparedSyncPlayback(positionMs: Long = 0L) {
        playbackActionToken.incrementAndGet()
        runOnApplicationThread { controller ->
            if (positionMs > 0L && Math.abs(controller.currentPosition - positionMs) > 1000L) {
                controller.seekTo(positionMs)
            }
            controller.playWhenReady = true
            controller.play()
            playbackStateManager.updatePlayingState(true)
        }
    }

    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) {
        runOnApplicationThread { controller ->
            if (index in 0 until controller.mediaItemCount) {
                controller.replaceMediaItem(index, mediaItem)
            } else if (index == controller.mediaItemCount) {
                controller.addMediaItem(mediaItem)
            }
        }
    }

    override fun stopPlayback() {
        runOnApplicationThread { controller ->
            controller.stop()
            playbackStateManager.updatePlayingState(false)
            playbackStateManager.updatePosition(0L)
            playbackStateManager.updateDuration(0L)
            playbackStateManager.updateCurrentSong(null)
            playbackStateManager.updateCurrentOnlineSong(null)
        }
    }

    override fun getMediaItemAt(index: Int): MediaItem? {
        val controller = mediaController ?: return null
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return null
        }
        if (index >= 0 && index < controller.mediaItemCount) {
            return controller.getMediaItemAt(index)
        }
        return null
    }

    override fun onStreamResolving(request: PlayRequest) {
        if (audioFeatureManagers.shouldKeepOutgoingPlayingOnResolve) {
            return
        }
        val resolveToken = playbackActionToken.incrementAndGet()
        // Keep machine state as RESOLVING BEFORE pausing ExoPlayer so MusicService retains
        // its WakeLock, WifiLock, and foreground priority while resolving online streams with screen off!
        playbackStateManager.updateMachineState(PlaybackMachineState.RESOLVING)
        runOnApplicationThread { controller ->
            if (playbackActionToken.get() == resolveToken &&
                playbackStateManager.playbackMachineState.value == PlaybackMachineState.RESOLVING
            ) {
                runCatching { controller.pause() }
            }
        }
        playbackStateManager.updatePlayingState(false)
        playbackStateManager.updatePosition(0L)
    }

    override fun onStreamResolutionFailed(request: PlayRequest, error: String) {
        val isAutoplay = isCurrentTrackAutoplayRecommendation ||
            request.playbackSource == PlaybackSourceType.RECOMMENDATION ||
            _songQueue.firstOrNull { it.id == request.songId || it.videoId == request.songId }?.album == "Recommended"

        if (isAutoplay) {
            Log.w("MusicController", "[AUTOPLAY_RESOLUTION_FAILED] songId=${request.songId}, advancing to next recommendation. Error: $error")
            scope.launch(Dispatchers.Main) {
                playbackEventBus.emit(PlaybackEvent.SongError(request.songId, error))
                if (shouldAutoLoadMore()) {
                    playbackEventBus.emit(PlaybackEvent.AutoplayRequested)
                } else {
                    playbackStateManager.updatePlayingState(false)
                    playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
                }
            }
        } else {
            // Preserve currentSong / currentOnlineSong metadata & queue so the NowPlaying screen
            // NEVER resets to "No song playing / Unknown Artist", and tapping Play retries cleanly!
            playbackErrorHandler.setCustomError(error)
            runOnApplicationThread { controller ->
                controller.pause()
            }
            playbackStateManager.updatePlayingState(false)
            playbackStateManager.updateMachineState(PlaybackMachineState.FAILED)
        }
    }

    override fun setCustomError(message: String) {
        playbackErrorHandler.setCustomError(message)
    }

    override fun getMediaItemCount(): Int {
        val controller = mediaController ?: return _songQueue.size
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return _songQueue.size
        }
        return controller.mediaItemCount
    }

    override fun getNextPlayRequest(): PlayRequest? {
        val currentMediaId = if (Looper.myLooper() == Looper.getMainLooper()) {
            mediaController?.currentMediaItem?.mediaId
        } else {
            playbackStateManager.currentSong.value?.id ?: playbackStateManager.currentOnlineSong.value?.videoId
        }
        val currentIndex = _songQueue.indexOfFirst {
            !currentMediaId.isNullOrBlank() && (it.id == currentMediaId || it.videoId == currentMediaId)
        }.takeIf { it != -1 } ?: currentQueueIndex

        val priorityIdx = synchronized(_songQueue) { resolvePriorityNextIndexLocked(currentIndex) }
        val nextIndex = when {
            priorityIdx != null -> priorityIdx
            playbackStateManager.isShuffleOn.value && _songQueue.size > 1 ->
                _songQueue.indices.filter { it != currentIndex }.randomOrNull() ?: (currentIndex + 1)
            else -> currentIndex + 1
        }

        if (nextIndex in _songQueue.indices) {
            val nextEntity = _songQueue[nextIndex]
            val vId = nextEntity.videoId ?: nextEntity.id
            return PlayRequest(
                songId = vId,
                title = nextEntity.title,
                artist = nextEntity.artist,
                playbackSource = if (isOnlineEntity(nextEntity)) PlaybackSourceType.ONLINE else PlaybackSourceType.LOCAL,
                localUri = nextEntity.path,
                streamUrl = if (nextEntity.path.startsWith("http")) nextEntity.path else null,
                albumArt = nextEntity.albumArt
            )
        }
        return null
    }

    // ── ARIA SDK Helpers ──────────────────────────────────────────────────────

    fun getMediaController(): MediaController? = mediaController

    fun getSongQueue(): List<SongEntity> = synchronized(_songQueue) { _songQueue.toList() }

    fun setPlaybackSpeed(speed: Float) {
        runOnApplicationThread { it.setPlaybackSpeed(speed) }
    }

    fun getPlaybackSpeed(): Float {
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            mediaController?.playbackParameters?.speed ?: 1.0f
        } else {
            1.0f
        }
    }

    fun setPlayerVolume(volume: Float) {
        runOnApplicationThread { it.volume = volume }
    }

    fun getPlayerVolume(): Float {
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            mediaController?.volume ?: 1.0f
        } else {
            1.0f
        }
    }

    private fun buildLocalMediaItem(song: SongEntity): MediaItem {
        return mediaItemFactory.createMediaItem(
            songId = song.id,
            path = song.path,
            title = song.title,
            artist = song.artist,
            albumArt = song.albumArt
        )
    }

    private fun isOnlineEntity(song: SongEntity): Boolean {
        if (isDefinitelyLocalPath(song.path)) return false
        return song.path.startsWith("online://") ||
            song.path.startsWith("http") ||
            (song.videoId != null && song.videoId.length == 11)
    }

    private fun onlineSongToEntity(song: OnlineSong): SongEntity {
        return SongEntity(
            id = song.videoId,
            title = song.title,
            artist = song.artist,
            album = "Online",
            duration = song.durationMs,
            path = song.streamUrl?.takeIf { it.isNotBlank() } ?: "online://${song.videoId}",
            albumArt = song.thumbnailUrl,
            dateAdded = System.currentTimeMillis(),
            videoId = song.videoId
        )
    }

    /**
     * Inserts [song] immediately after the currently playing track so that Crossfade / Fade-Out
     * or Next smoothly transitions into it. If nothing is currently playing, starts playing it immediately.
     */
    fun playSongNext(song: SongEntity) {
        val isOnline = isOnlineEntity(song)
        val shouldStartNow = synchronized(_songQueue) { _songQueue.isEmpty() }
        if (shouldStartNow) {
            if (isOnline) {
                playOnlineSongs(
                    listOf(
                        OnlineSong(
                            videoId = song.videoId ?: song.id,
                            title = song.title,
                            artist = song.artist,
                            thumbnailUrl = song.albumArt ?: "",
                            durationMs = song.duration,
                            durationText = "",
                            streamUrl = song.path
                        )
                    ),
                    0
                )
            } else {
                playSongs(listOf(song), 0)
            }
            return
        }

        val (queueSizeBeforeOp, insertIdx, removedDupIdx) = synchronized(_songQueue) {
            val beforeSize = _songQueue.size
            val activeIdx = resolveActiveQueueIndexLocked()
            val activeId = _songQueue.getOrNull(activeIdx)?.let { it.videoId ?: it.id }
            // Remove any non-playing duplicate so queue stays clean
            val dupIdx = _songQueue.indexOfFirst { idxSong ->
                val matches = (idxSong.id == song.id) || (song.videoId != null && idxSong.videoId == song.videoId)
                matches && (idxSong.videoId ?: idxSong.id) != activeId
            }
            var adjustedActive = activeIdx
            var removedIdx = -1
            if (dupIdx != -1 && dupIdx != activeIdx) {
                _songQueue.removeAt(dupIdx)
                removedIdx = dupIdx
                if (dupIdx < adjustedActive) adjustedActive -= 1
            }
            val targetIdx = (adjustedActive + 1).coerceIn(0, _songQueue.size)
            _songQueue.add(targetIdx, song)
            priorityQueuedKeys.add(queueKey(song))
            currentQueueIndex = adjustedActive.coerceIn(0, (_songQueue.size - 1).coerceAtLeast(0))
            _playbackQueue.value = _songQueue.toList()
            Triple(beforeSize, targetIdx, removedIdx)
        }

        runOnApplicationThread { controller ->
            val controllerMirrorsQueue = controller.mediaItemCount > 1 && controller.mediaItemCount == queueSizeBeforeOp
            if (!isOnline && song.path.isNotBlank()) {
                if (controllerMirrorsQueue) {
                    if (removedDupIdx != -1 && removedDupIdx in 0 until controller.mediaItemCount && removedDupIdx != controller.currentMediaItemIndex) {
                        controller.removeMediaItem(removedDupIdx)
                    }
                    val safeIdx = insertIdx.coerceIn(0, controller.mediaItemCount)
                    controller.addMediaItem(safeIdx, buildLocalMediaItem(song))
                }
            } else if (isOnline && controller.mediaItemCount > 1) {
                val curIdx = controller.currentMediaItemIndex
                if (curIdx >= 0 && curIdx + 1 < controller.mediaItemCount) {
                    controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
                }
            }
        }
    }

    fun playOnlineSongNext(song: OnlineSong) {
        playSongNext(onlineSongToEntity(song))
    }

    fun addOnlineSongToQueue(song: OnlineSong) {
        addSongToQueue(onlineSongToEntity(song))
    }

    /**
     * Adds [song] to the priority "Next in Queue" section immediately after the currently playing
     * track (in FIFO order behind any previously queued songs, before the remaining playlist),
     * matching Spotify and YouTube Music behavior in both normal and Shuffle modes.
     */
    fun addSongToQueue(song: SongEntity) {
        val isOnline = isOnlineEntity(song)
        val shouldStartNow = synchronized(_songQueue) { _songQueue.isEmpty() }
        if (shouldStartNow) {
            playSongNext(song)
            return
        }
        val (queueSizeBeforeOp, insertIdx, removedDupIdx) = synchronized(_songQueue) {
            val beforeSize = _songQueue.size
            val activeIdx = resolveActiveQueueIndexLocked()
            val activeKey = _songQueue.getOrNull(activeIdx)?.let { queueKey(it) }
            val newKey = queueKey(song)
            // Remove any non-playing duplicate so re-queuing moves it cleanly into the priority block
            val dupIdx = _songQueue.indexOfFirst { idxSong ->
                val matches = (idxSong.id == song.id) || (song.videoId != null && idxSong.videoId == song.videoId)
                matches && queueKey(idxSong) != activeKey
            }
            var adjustedActive = activeIdx
            var removedIdx = -1
            if (dupIdx != -1 && dupIdx != activeIdx) {
                _songQueue.removeAt(dupIdx)
                removedIdx = dupIdx
                if (dupIdx < adjustedActive) adjustedActive -= 1
            }
            val targetIdx = computeAddToQueueInsertIndex(
                activeIdx = adjustedActive,
                queueKeys = _songQueue.map { queueKey(it) },
                priorityKeys = priorityQueuedKeys
            )
            _songQueue.add(targetIdx, song)
            priorityQueuedKeys.add(newKey)
            currentQueueIndex = adjustedActive.coerceIn(0, (_songQueue.size - 1).coerceAtLeast(0))
            _playbackQueue.value = _songQueue.toList()
            Triple(beforeSize, targetIdx, removedIdx)
        }
        runOnApplicationThread { controller ->
            val controllerMirrorsQueue = controller.mediaItemCount > 1 && controller.mediaItemCount == queueSizeBeforeOp
            if (!isOnline && song.path.isNotBlank()) {
                if (controllerMirrorsQueue) {
                    if (removedDupIdx != -1 && removedDupIdx in 0 until controller.mediaItemCount && removedDupIdx != controller.currentMediaItemIndex) {
                        controller.removeMediaItem(removedDupIdx)
                    }
                    val safeIdx = insertIdx.coerceIn(0, controller.mediaItemCount)
                    controller.addMediaItem(safeIdx, buildLocalMediaItem(song))
                }
            } else if (isOnline && controller.mediaItemCount > 1) {
                val curIdx = controller.currentMediaItemIndex
                if (curIdx >= 0 && curIdx + 1 < controller.mediaItemCount) {
                    controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
                }
            }
        }
    }

    fun playQueueIndex(index: Int) {
        stopAuxiliaryAudioForManualSwitch()
        val queueSnapshot = synchronized(_songQueue) { _songQueue.toList() }
        if (index !in queueSnapshot.indices) return
        val target = queueSnapshot[index]
        val isOnline = isOnlineEntity(target)
        runOnApplicationThread { controller ->
            if (!isOnline && controller.mediaItemCount == queueSnapshot.size && index in 0 until controller.mediaItemCount) {
                controller.seekTo(index, C.TIME_UNSET)
                controller.play()
            } else {
                playOnlineQueueIndex(index)
            }
        }
    }

    private fun resolveActiveQueueIndexLocked(): Int {
        val currentMediaId = playbackStateManager.currentSong.value?.id
            ?: playbackStateManager.currentOnlineSong.value?.videoId
        if (!currentMediaId.isNullOrBlank()) {
            val found = _songQueue.indexOfFirst { it.id == currentMediaId || it.videoId == currentMediaId }
            if (found != -1) return found
        }
        return currentQueueIndex.coerceIn(0, (_songQueue.size - 1).coerceAtLeast(0))
    }

    fun removeFromQueue(index: Int) {
        val queueSizeBeforeOp = synchronized(_songQueue) {
            if (index !in _songQueue.indices) return
            val activeIdx = resolveActiveQueueIndexLocked()
            if (index == activeIdx) return
            val beforeSize = _songQueue.size
            val removed = _songQueue.removeAt(index)
            priorityQueuedKeys.remove(queueKey(removed))
            if (index < currentQueueIndex) {
                currentQueueIndex = (currentQueueIndex - 1).coerceAtLeast(0)
            }
            _playbackQueue.value = _songQueue.toList()
            beforeSize
        }
        persistQueueSnapshot()
        runOnApplicationThread { controller ->
            val controllerMirrorsQueue = controller.mediaItemCount > 1 && controller.mediaItemCount == queueSizeBeforeOp
            if (controllerMirrorsQueue && index in 0 until controller.mediaItemCount && index != controller.currentMediaItemIndex) {
                controller.removeMediaItem(index)
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val queueSizeBeforeOp = synchronized(_songQueue) {
            if (fromIndex !in _songQueue.indices || toIndex !in _songQueue.indices || fromIndex == toIndex) return
            val beforeSize = _songQueue.size
            val activeId = _songQueue.getOrNull(resolveActiveQueueIndexLocked())?.let { it.videoId ?: it.id }
            val moved = _songQueue.removeAt(fromIndex)
            _songQueue.add(toIndex, moved)
            val newActiveIdx = if (!activeId.isNullOrBlank()) {
                _songQueue.indexOfFirst { it.id == activeId || it.videoId == activeId }
            } else -1
            if (newActiveIdx != -1) {
                currentQueueIndex = newActiveIdx
            } else {
                currentQueueIndex = computeMovedCurrentIndex(currentQueueIndex, fromIndex, toIndex)
            }
            _playbackQueue.value = _songQueue.toList()
            beforeSize
        }
        persistQueueSnapshot()
        runOnApplicationThread { controller ->
            val controllerMirrorsQueue = controller.mediaItemCount > 1 && controller.mediaItemCount == queueSizeBeforeOp
            if (controllerMirrorsQueue && fromIndex in 0 until controller.mediaItemCount && toIndex in 0 until controller.mediaItemCount) {
                controller.moveMediaItem(fromIndex, toIndex)
            }
        }
    }

    fun playNextInQueue(index: Int) {
        val targetIndex = synchronized(_songQueue) {
            if (index !in _songQueue.indices) return
            val activeIdx = resolveActiveQueueIndexLocked()
            val target = computePlayNextTargetIndex(index, activeIdx, _songQueue.size) ?: return
            priorityQueuedKeys.add(queueKey(_songQueue[index]))
            target
        }
        if (index != targetIndex) {
            moveQueueItem(index, targetIndex)
        }
    }

    private fun queueKey(song: SongEntity): String =
        song.videoId?.takeIf { it.isNotBlank() } ?: song.id

    private fun resolvePriorityNextIndexLocked(currentIndex: Int): Int? {
        val nextIdx = currentIndex + 1
        if (nextIdx !in _songQueue.indices) return null
        val key = queueKey(_songQueue[nextIdx])
        return if (key in priorityQueuedKeys) nextIdx else null
    }

    private fun consumePriorityAtLocked(index: Int) {
        _songQueue.getOrNull(index)?.let { priorityQueuedKeys.remove(queueKey(it)) }
    }

    companion object {
        const val PREFS_NAME = "playback_preferences"
        const val KEY_REPEAT_MODE = "playback_repeat_mode"
        const val KEY_SHUFFLE_MODE = "playback_shuffle_mode"
        const val KEY_SAVED_QUEUE = "saved_playback_queue_json"
        const val KEY_SAVED_QUEUE_INDEX = "saved_playback_queue_index"
        const val MAX_PERSISTED_QUEUE_ITEMS = 100
        const val MAX_ONLINE_RETRIES = 3
        val RETRY_DELAYS_MS = longArrayOf(500L, 1500L, 3000L)

        internal fun computeMovedCurrentIndex(currentIndex: Int, fromIndex: Int, toIndex: Int): Int = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }

        internal fun computePlayNextTargetIndex(index: Int, activeIdx: Int, queueSize: Int): Int? {
            if (index !in 0 until queueSize || index == activeIdx) return null
            val desired = if (index < activeIdx) activeIdx else (activeIdx + 1)
            return desired.coerceIn(0, queueSize - 1)
        }

        /**
         * Computes the Spotify/YT Music "Add to Queue" insertion index:
         * places the new track at the end of the contiguous priority-queued block immediately
         * following [activeIdx], before the remaining playlist tracks.
         */
        internal fun computeAddToQueueInsertIndex(
            activeIdx: Int,
            queueKeys: List<String>,
            priorityKeys: Set<String>
        ): Int {
            if (queueKeys.isEmpty()) return 0
            var insertIdx = (activeIdx + 1).coerceIn(0, queueKeys.size)
            while (insertIdx < queueKeys.size && queueKeys[insertIdx] in priorityKeys) {
                insertIdx++
            }
            return insertIdx
        }
    }
}