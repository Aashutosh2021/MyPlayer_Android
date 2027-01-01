package com.myplayer.app.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.myplayer.app.data.local.dao.DownloadedSongDao
import com.myplayer.app.data.local.dao.SongDao
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.preferences.AudioSettingsRepository
import com.myplayer.app.data.preferences.StreamQuality
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackSourceResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadedSongDao: DownloadedSongDao,
    private val songDao: SongDao,
    private val innertubeApi: InnertubeApi,
    private val losslessStreamResolver: LosslessStreamResolver,
    private val audioSettingsRepository: AudioSettingsRepository
) {
    private val _currentAudioQuality = MutableStateFlow(AudioQualityInfo())
    val currentAudioQuality: StateFlow<AudioQualityInfo> = _currentAudioQuality.asStateFlow()

    private val _isResolving = MutableStateFlow(false)
    val isResolving: StateFlow<Boolean> = _isResolving.asStateFlow()

    private val streamUrlTimestamps = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val urlToVideoId = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val STREAM_URL_TTL_MS = 5 * 60 * 60 * 1000L

    private val prefs by lazy { context.getSharedPreferences("spotify_yt_id_mapping", Context.MODE_PRIVATE) }
    private val spotifyToYoutubeIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activePrefetchJob: Job? = null

    suspend fun resolve(
        request: PlayRequest,
        updateQualityState: Boolean = true,
        setCustomError: ((String) -> Unit)? = null
    ): String? {
        val localUri = request.localUri
        val quickId = (localUri?.removePrefix("online://") ?: request.songId)
            .removePrefix("online://")
            .removePrefix("spotify:track:")
            .removePrefix("spotify:")
            .trim()
        val mappedQuickId = spotifyToYoutubeIdCache[quickId] ?: prefs.getString(quickId, null) ?: quickId

        // 1. ALWAYS check if song is downloaded locally FIRST!
        // Fixes the bug where an online cached URL was returned even when the user was offline and had the song downloaded.
        val downloaded = withContext(Dispatchers.IO) {
            try {
                downloadedSongDao.getById(request.songId)
                    ?: downloadedSongDao.getById(quickId)
                    ?: downloadedSongDao.getById(mappedQuickId)
            } catch (_: Exception) { null }
        }
        if (downloaded != null && checkLocalFileExists(downloaded.localPath)) {
            Log.d("PlaybackSourceResolver", "Playing from local downloaded file: ${downloaded.localPath}")
            if (updateQualityState) {
                _currentAudioQuality.value = losslessStreamResolver.inspectQuality(downloaded.localPath, isLocalFile = true)
            }
            return downloaded.localPath
        }

        // 2. Pure local device audio file
        if (!localUri.isNullOrBlank() &&
            (localUri.startsWith("content://") || localUri.startsWith("file://") || localUri.startsWith("/"))
        ) {
            if (checkLocalFileExists(localUri)) {
                if (updateQualityState) {
                    _currentAudioQuality.value = losslessStreamResolver.inspectQuality(localUri, isLocalFile = true)
                }
                return localUri
            } else if (request.songId.startsWith("local_")) {
                setCustomError?.invoke("Local audio file not accessible. Grant Audio permission & tap Scan in Library.")
                return null
            }
        }

        // 3. Fast in-memory stream URL cache (<1ms) when network is available
        if (isNetworkAvailable() && mappedQuickId.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
            val targetQuality = currentTargetQuality()
            val fastCachedUrl = innertubeApi.getCachedStreamUrl(mappedQuickId, targetQuality)
            if (!fastCachedUrl.isNullOrBlank()) {
                Log.d("PlaybackSourceResolver", "0ms instant cache hit for $mappedQuickId")
                if (!mappedQuickId.isNullOrBlank()) urlToVideoId[fastCachedUrl] = mappedQuickId
                if (updateQualityState) {
                    _currentAudioQuality.value = losslessStreamResolver.inspectQuality(fastCachedUrl, isLocalFile = false)
                }
                return fastCachedUrl
            }
        }

        // 4. Direct HTTP URL
        if (!request.streamUrl.isNullOrBlank() && request.streamUrl.startsWith("http")) {
            if (!mappedQuickId.isNullOrBlank()) urlToVideoId[request.streamUrl] = mappedQuickId
            if (updateQualityState) {
                _currentAudioQuality.value = losslessStreamResolver.inspectQuality(request.streamUrl, isLocalFile = false)
            }
            return request.streamUrl
        } else if (!localUri.isNullOrBlank() && (localUri.startsWith("http://") || localUri.startsWith("https://"))) {
            if (!mappedQuickId.isNullOrBlank()) urlToVideoId[localUri] = mappedQuickId
            if (updateQualityState) {
                _currentAudioQuality.value = losslessStreamResolver.inspectQuality(localUri, isLocalFile = false)
            }
            return localUri
        }

        var cleanId = mappedQuickId
        if (cleanId.isBlank()) {
            setCustomError?.invoke("Invalid track ID")
            return null
        }

        // 5. If cleanId is a 22-char Spotify ID, map to 11-char YouTube ID
        val isYouTubeId = cleanId.matches(Regex("^[a-zA-Z0-9_-]{11}$"))
        if (!isYouTubeId) {
            val dbSong = withContext(Dispatchers.IO) {
                try { songDao.getSongById(request.songId) } catch (_: Exception) { null }
            }
            val existingYtId = dbSong?.videoId?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{11}$")) }
            if (existingYtId != null) {
                spotifyToYoutubeIdCache[quickId] = existingYtId
                prefs.edit().putString(quickId, existingYtId).apply()
                cleanId = existingYtId

                // Also check if this mapped YouTube ID is downloaded locally!
                val mappedDownload = withContext(Dispatchers.IO) {
                    try { downloadedSongDao.getById(existingYtId) } catch (_: Exception) { null }
                }
                if (mappedDownload != null && checkLocalFileExists(mappedDownload.localPath)) {
                    if (updateQualityState) {
                        _currentAudioQuality.value = losslessStreamResolver.inspectQuality(mappedDownload.localPath, isLocalFile = true)
                    }
                    return mappedDownload.localPath
                }
            } else {
                val qTitle = request.title.ifBlank { dbSong?.title ?: request.metadata["title"] ?: "" }
                val qArtist = request.artist.ifBlank { dbSong?.artist ?: request.metadata["artist"] ?: "" }
                if (qTitle.isNotBlank()) {
                    val matchedYtId = withContext(Dispatchers.IO) {
                        try {
                            innertubeApi.search("$qTitle $qArtist".trim(), filtered = true)
                                .songs.firstOrNull()?.videoId
                        } catch (e: Exception) {
                            Log.w("PlaybackSourceResolver", "Spotify->YouTube match failed for $cleanId", e)
                            null
                        }
                    }
                    if (!matchedYtId.isNullOrBlank()) {
                        spotifyToYoutubeIdCache[quickId] = matchedYtId
                        prefs.edit().putString(quickId, matchedYtId).apply()
                        cleanId = matchedYtId
                        prefetchScope.launch {
                            try {
                                songDao.updateSongVideoId(request.songId, matchedYtId)
                                songDao.updateSongPath(request.songId, "online://$matchedYtId")
                                if (dbSong != null) {
                                    songDao.insertSongs(
                                        listOf(dbSong.copy(videoId = matchedYtId, path = "online://$matchedYtId"))
                                    )
                                }
                            } catch (_: Exception) {}
                        }
                    } else {
                        setCustomError?.invoke("Could not find stream for '$qTitle'")
                        return null
                    }
                } else {
                    setCustomError?.invoke("Could not find stream for '${request.songId}'")
                    return null
                }
            }
        }

        return resolveOnlineStream(cleanId, setCustomError, forceRefresh = false, updateQualityState = updateQualityState)
    }

    private suspend fun checkLocalFileExists(filePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (filePath.startsWith("content://") || filePath.startsWith("file://")) {
                val uri = Uri.parse(filePath)
                if (uri.scheme == "file") {
                    val f = File(uri.path ?: return@withContext false)
                    return@withContext f.exists() && f.length() > 0L
                }
                val viaAfd = runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        afd.length == android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH || afd.length > 0L
                    } ?: false
                }.getOrNull()
                if (viaAfd == true) return@withContext true
                return@withContext runCatching {
                    context.contentResolver.openInputStream(uri)?.use { true } ?: false
                }.getOrDefault(false)
            } else {
                val file = File(filePath)
                file.exists() && file.length() > 0L
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun resolveFreshStreamUrl(
        videoId: String,
        setCustomError: ((String) -> Unit)? = null,
        excludedClients: Set<String> = emptySet()
    ): String? {
        streamUrlTimestamps.remove(videoId)
        return resolveOnlineStream(
            videoId,
            setCustomError = setCustomError,
            forceRefresh = true,
            excludedClients = excludedClients
        )
    }

    fun renewExpiredUrlBlocking(failedUrl: String): String? {
        val videoId = urlToVideoId[failedUrl] ?: innertubeApi.findVideoIdForUrl(failedUrl) ?: return null
        val failedClient = runCatching { android.net.Uri.parse(failedUrl).getQueryParameter("c") }.getOrNull()
        innertubeApi.invalidateCachedStreamUrl(videoId)
        streamUrlTimestamps.remove(videoId)
        val fresh = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            resolveFreshStreamUrl(videoId, excludedClients = setOfNotNull(failedClient))
        }
        if (!fresh.isNullOrBlank()) {
            urlToVideoId[fresh] = videoId
        }
        return fresh
    }

    fun cancelPrefetches() {
        activePrefetchJob?.cancel()
        innertubeApi.cancelAllPrefetches()
    }

    private suspend fun currentTargetQuality(): StreamQuality {
        val config = audioSettingsRepository.configFlow.firstOrNull()
        val saveDataOnMobile = StudioRuntimeBridge.snapshot.saveDataOnMobile
        // Automatically step down quality on slow or metered (data-saver) connections so streams stay efficient
        return when {
            isSlowConnection() -> StreamQuality.LOW
            saveDataOnMobile && isMeteredConnection() -> {
                val configured = if (isWifiConnected()) config?.wifiQuality else config?.mobileQuality
                if (configured == StreamQuality.LOW) StreamQuality.LOW else StreamQuality.MEDIUM
            }
            isWifiConnected() -> config?.wifiQuality ?: StreamQuality.HIGH
            else -> config?.mobileQuality ?: StreamQuality.MEDIUM
        }
    }

    suspend fun resolveOnlineStream(
        videoId: String,
        setCustomError: ((String) -> Unit)? = null,
        forceRefresh: Boolean = false,
        updateQualityState: Boolean = true,
        excludedClients: Set<String> = emptySet()
    ): String? {
        _isResolving.value = true
        try {
            val targetQuality = currentTargetQuality()
            if (!forceRefresh) {
                val cached = innertubeApi.getCachedStreamUrl(videoId, targetQuality)
                if (!cached.isNullOrBlank()) {
                    val ts = streamUrlTimestamps[videoId]
                    val expiredByResolver = ts != null && (System.currentTimeMillis() - ts) >= STREAM_URL_TTL_MS
                    if (!expiredByResolver) {
                        if (ts == null) streamUrlTimestamps[videoId] = System.currentTimeMillis()
                        urlToVideoId[cached] = videoId
                        Log.d("PlaybackSourceResolver", "Instant cache hit for $videoId (<1ms)")
                        if (updateQualityState) {
                            _currentAudioQuality.value = losslessStreamResolver.inspectQuality(cached, isLocalFile = false)
                        }
                        return cached
                    }
                }
            }

            if (!isNetworkAvailable()) {
                Log.e("PlaybackSourceResolver", "Offline, cannot play online song: $videoId")
                setCustomError?.invoke("No internet connection. Cannot stream song.")
                return null
            }

            Log.d("PlaybackSourceResolver", "Resolving stream URL for videoId: $videoId (quality=${targetQuality.name}, forceRefresh=$forceRefresh)")
            // Bounded retry with short backoff so transient Doze / screen-off socket hiccups
            // recover automatically instead of immediately failing with a stream error.
            val retryDelaysMs = longArrayOf(0L, 450L)
            var streamUrl: String? = null
            for (attempt in retryDelaysMs.indices) {
                val backoff = retryDelaysMs[attempt]
                if (backoff > 0L) {
                    kotlinx.coroutines.delay(backoff)
                    if (!isNetworkAvailable()) break
                }
                val attemptForceRefresh = forceRefresh || attempt > 0
                streamUrl = withContext(Dispatchers.IO) {
                    try {
                        innertubeApi.getStreamUrl(
                            videoId,
                            targetQuality = targetQuality,
                            forceRefresh = attemptForceRefresh,
                            excludedClients = excludedClients
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("PlaybackSourceResolver", "Attempt ${attempt + 1}/${retryDelaysMs.size} failed for $videoId: ${e.message}")
                        null
                    }
                }
                if (!streamUrl.isNullOrBlank()) break
            }

            if (!streamUrl.isNullOrBlank()) {
                streamUrlTimestamps[videoId] = System.currentTimeMillis()
                urlToVideoId[streamUrl] = videoId
                if (updateQualityState) {
                    _currentAudioQuality.value = losslessStreamResolver.inspectQuality(streamUrl, isLocalFile = false)
                }
                return streamUrl
            } else {
                setCustomError?.invoke("Failed to load audio stream. Please check connection.")
                return null
            }
        } finally {
            _isResolving.value = false
        }
    }

    fun updateDecodedFormat(format: androidx.media3.common.Format) {
        val current = _currentAudioQuality.value
        val sampleRate = if (format.sampleRate > 0) format.sampleRate else current.sampleRateHz
        val parsedBits = com.myplayer.app.playback.usb.PassPcm.sourceBitDepth(format)
        val mime = format.sampleMimeType.orEmpty().lowercase()
        val detectedCodec = when {
            mime.contains("flac") -> "FLAC"
            mime.contains("alac") -> "ALAC"
            mime.contains("opus") -> "OPUS"
            mime.contains("eac3") -> "EAC3"
            mime.contains("ac4") -> "AC4"
            mime.contains("mp4a") || mime.contains("aac") -> "AAC"
            mime.contains("mpeg") -> "MP3"
            mime.contains("raw") -> "PCM"
            else -> current.format
        }
        val isLosslessCodec = current.isLossless ||
            detectedCodec in setOf("FLAC", "ALAC", "PCM") ||
            (parsedBits != null && parsedBits >= 24)
        val bitDepth = parsedBits ?: current.bitDepth ?: 16
        val bitrateKbps = if (format.bitrate > 0) format.bitrate / 1000 else current.bitrateKbps
        _currentAudioQuality.value = current.copy(
            format = detectedCodec,
            bitDepth = bitDepth,
            sampleRateHz = sampleRate,
            bitrateKbps = bitrateKbps,
            isLossless = isLosslessCodec,
        )
    }

    fun isMeteredConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /**
     * Detects slow or congested networks (< 1500 kbps downstream bandwidth estimate)
     * so we can pick lighter Opus audio streams that buffer 9s chunks effortlessly.
     */
    fun isSlowConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val downKbps = caps.linkDownstreamBandwidthKbps
        return downKbps in 1..1500
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) return true
        return cm.allNetworks.any { network ->
            cm.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
    }

    fun prefetchVisibleStreams(videoIds: List<String>) {
        innertubeApi.prefetchVisibleStreams(videoIds)
    }

    fun prefetchSongs(requests: List<PlayRequest>) {
        if (requests.isEmpty()) return
        activePrefetchJob?.cancel()
        activePrefetchJob = prefetchScope.launch {
            kotlinx.coroutines.coroutineScope {
                requests.take(3).forEach { req ->
                    launch {
                        if (!isActive) return@launch
                        try {
                            resolve(req, updateQualityState = false)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
    }
}