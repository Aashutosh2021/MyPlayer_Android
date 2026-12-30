package com.myplayer.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.myplayer.app.data.backup.RedownloadQueueWorker
import com.myplayer.app.data.download.DownloadWorker
import com.myplayer.app.data.local.dao.CachedLyricsDao
import com.myplayer.app.data.local.dao.DownloadedSongDao
import com.myplayer.app.data.local.dao.FolderDao
import com.myplayer.app.data.local.dao.SongDao
import com.myplayer.app.data.local.entity.DownloadedSongEntity
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.local.prefs.PreferencesManager
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val downloadedSongDao: DownloadedSongDao,
    private val songDao: SongDao,
    private val folderDao: FolderDao,
    private val cachedLyricsDao: CachedLyricsDao,
    private val lyricsRepository: com.myplayer.app.data.lyrics.LyricsRepository,
    private val okHttpClient: OkHttpClient,
    private val preferencesManager: PreferencesManager,
    private val innertubeApi: com.myplayer.app.data.online.InnertubeApi
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val _manualProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val batchJobs = ConcurrentHashMap<Long, Job>()
    private val _playlistBatchStatus = MutableStateFlow<Map<Long, Pair<Int, Int>>>(emptyMap())
    val playlistBatchStatus: StateFlow<Map<Long, Pair<Int, Int>>> = _playlistBatchStatus.asStateFlow()

    private val workManagerFlow: Flow<List<WorkInfo>> = flow {
        try {
            emitAll(WorkManager.getInstance(context).getWorkInfosByTagFlow("download"))
        } catch (e: Exception) {
            Log.w("DownloadRepository", "Could not observe WorkManager download tag flow", e)
            emit(emptyList())
        }
    }

    val downloadProgress: StateFlow<Map<String, Int>> = combine(
        workManagerFlow,
        _manualProgress
    ) { workInfos, manual ->
        val terminalIds = workInfos
            .filter { it.state.isFinished }
            .mapNotNull { info ->
                info.tags.firstOrNull { it.startsWith("videoId_") }?.removePrefix("videoId_")
            }
            .toSet()

        if (terminalIds.isNotEmpty()) {
            _manualProgress.update { current -> current - terminalIds }
        }

        val activeMap = workInfos
            .filter { info ->
                info.state == WorkInfo.State.ENQUEUED ||
                info.state == WorkInfo.State.RUNNING ||
                info.state == WorkInfo.State.BLOCKED
            }
            .mapNotNull { info ->
                val videoId = info.tags.firstOrNull { it.startsWith("videoId_") }
                    ?.removePrefix("videoId_")
                    ?: return@mapNotNull null
                val prog = info.progress.getInt(DownloadWorker.KEY_PROGRESS, 0)
                videoId to prog
            }
            .toMap()
        (manual - terminalIds) + activeMap
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    fun setDownloadProgress(videoId: String, progress: Int) {
        _manualProgress.update { it + (videoId to progress) }
    }

    fun removeDownload(videoId: String) {
        _manualProgress.update { it - videoId }
    }

    fun isDownloading(videoId: String): Boolean {
        return downloadProgress.value.containsKey(videoId)
    }

    fun cancelPlaylistBatchDownload(playlistId: Long) {
        batchJobs.remove(playlistId)?.cancel()
        _playlistBatchStatus.update { it - playlistId }
    }

    fun startSequentialDownloads(
        playlistId: Long,
        songs: List<PlayableSong.Online>,
        resolveSong: suspend (PlayableSong.Online) -> OnlineSong?
    ) {
        if (songs.isEmpty()) return
        if (batchJobs[playlistId]?.isActive == true) return
        val job = scope.launch {
            try {
                var nextResolvedDeferred: kotlinx.coroutines.Deferred<OnlineSong?>? = null
                songs.forEachIndexed { index, song ->
                    _playlistBatchStatus.update { it + (playlistId to (index + 1 to songs.size)) }
                    val resolved = if (nextResolvedDeferred != null) {
                        nextResolvedDeferred!!.await()
                    } else {
                        runCatching { resolveSong(song) }.getOrNull()
                    }
                    // Pre-resolve the next track concurrently while current track downloads
                    nextResolvedDeferred = songs.getOrNull(index + 1)?.let { upcoming ->
                        async { runCatching { resolveSong(upcoming) }.getOrNull() }
                    }
                    if (resolved == null || isDownloaded(resolved.videoId)) return@forEachIndexed
                    if (!startDownload(resolved)) return@forEachIndexed
                    withTimeoutOrNull(1500L) {
                        downloadProgress.first { it.containsKey(resolved.videoId) }
                    }
                    downloadProgress.first { !it.containsKey(resolved.videoId) }
                }
            } finally {
                batchJobs.remove(playlistId)
                _playlistBatchStatus.update { it - playlistId }
            }
        }
        batchJobs[playlistId] = job
    }

    fun getAllDownloads(): Flow<List<DownloadedSongEntity>> = downloadedSongDao.getAllDownloads()

    suspend fun isDownloaded(videoId: String): Boolean = withContext(Dispatchers.IO) {
        downloadedSongDao.existsById(videoId)
    }

    private fun isNetworkBlockedByWifiOnly(): Boolean {
        if (!StudioRuntimeBridge.snapshot.downloadOnWifiOnly) return false
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return false
            cm.isActiveNetworkMetered
        }.getOrDefault(false)
    }

    /**
     * Schedules an expedited background download for the given [song] (Offline in-app library).
     */
    fun startDownload(song: OnlineSong): Boolean {
        val streamUrl = song.streamUrl
        if (streamUrl.isNullOrBlank()) {
            Log.e("DownloadRepository", "[DOWNLOAD] No stream URL for ${song.videoId}")
            com.myplayer.app.telemetry.MyPlayerTelemetry.recordMessage(
                tag = "DownloadRepository",
                message = "No stream URL for download",
                extra = mapOf("videoId" to song.videoId, "op" to "startDownload")
            )
            return false
        }

        Log.i("DownloadRepository", "[DOWNLOAD] Scheduling expedited download for: ${song.title} (${song.videoId})")
        setDownloadProgress(song.videoId, 0)

        val data = workDataOf(
            DownloadWorker.KEY_VIDEO_ID to song.videoId,
            DownloadWorker.KEY_TITLE to song.title,
            DownloadWorker.KEY_ARTIST to song.artist,
            DownloadWorker.KEY_THUMBNAIL_URL to song.thumbnailUrl,
            DownloadWorker.KEY_DURATION_MS to song.durationMs,
            DownloadWorker.KEY_STREAM_URL to streamUrl
        )

        val wifiOnly = StudioRuntimeBridge.snapshot.downloadOnWifiOnly
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(data)
            .setConstraints(constraints)
            .addTag("download")
            .addTag("videoId_${song.videoId}")
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        return try {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "download_${song.videoId}",
                ExistingWorkPolicy.REPLACE,
                request
            )
            Log.i("DownloadRepository", "[DOWNLOAD] Successfully enqueued WorkManager job for: ${song.videoId}")
            true
        } catch (e: Exception) {
            Log.e("DownloadRepository", "[DOWNLOAD] Failed to enqueue WorkManager job for ${song.videoId}", e)
            com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                throwable = e,
                tag = "DownloadRepository",
                extra = mapOf("videoId" to song.videoId, "op" to "enqueueDownload")
            )
            removeDownload(song.videoId)
            false
        }
    }

    /**
     * Downloads and saves the song as a user-accessible `.mp3` or `.m4a` file into the configured
     * download/local folder path, or defaults to public `Music/myplayer`, and indexes it in `SongDao`.
     */
    suspend fun exportSongToDeviceStorage(
        song: OnlineSong,
        formatExt: String = "mp3"
    ): Result<String> = withContext(Dispatchers.IO) {
        val ext = if (formatExt.lowercase().trim() == "m4a") "m4a" else "mp3"
        val mimeType = if (ext == "mp3") "audio/mpeg" else "audio/mp4"

        val safeTitle = song.title
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ")
            .replace(Regex(" {2,}"), " ")
            .trim()
            .take(55)
            .ifBlank { "Track_${song.videoId}" }
        val safeArtist = song.artist
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ")
            .replace(Regex(" {2,}"), " ")
            .trim()
            .take(40)
            .ifBlank { "MyPlayer" }

        val displayFileName = "$safeTitle - $safeArtist.$ext"
        var tempSourceFile: File? = null

        runCatching {
            setDownloadProgress(song.videoId, 1)

            // 1. Check if already downloaded locally; if so, reuse local audio bytes without re-downloading!
            val existingDownload = downloadedSongDao.getById(song.videoId)
            val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val stagingFile = File(cacheDir, "export_${song.videoId}_${System.currentTimeMillis()}.$ext")
            tempSourceFile = stagingFile

            var copiedFromLocal = false
            if (existingDownload != null) {
                copiedFromLocal = copyExistingPathToFile(existingDownload.localPath, stagingFile)
            }
            val rawStreamUrl = song.streamUrl
            if (!copiedFromLocal && !rawStreamUrl.isNullOrBlank() &&
                (rawStreamUrl.startsWith("/") || rawStreamUrl.startsWith("content://") || rawStreamUrl.startsWith("file://"))
            ) {
                copiedFromLocal = copyExistingPathToFile(rawStreamUrl, stagingFile)
            }

            if (!copiedFromLocal) {
                if (isNetworkBlockedByWifiOnly()) {
                    throw IOException("Wi-Fi only download is enabled in Settings")
                }
                val streamUrl = song.streamUrl?.takeIf { it.startsWith("http") }
                    ?: throw IllegalStateException("No valid audio stream URL to download")
                downloadHttpStreamToFile(song.videoId, streamUrl, stagingFile)
            }

            if (!stagingFile.exists() || stagingFile.length() <= 0L) {
                throw IOException("Downloaded audio file is empty")
            }

            var savedDisplayLocation = "${Environment.DIRECTORY_MUSIC}/myplayer/$displayFileName"
            var localPlayablePath: String? = null

            // 2. Save ONLY to the configured download/local folder path when set
            val targetFolderUriStr = preferencesManager.downloadFolderUri.firstOrNull()?.takeIf { it.isNotBlank() }

            if (!targetFolderUriStr.isNullOrBlank()) {
                try {
                    if (targetFolderUriStr.startsWith("content://")) {
                        val treeUri = Uri.parse(targetFolderUriStr)
                        val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                        if (rootDoc != null && rootDoc.exists()) {
                            rootDoc.findFile(displayFileName)?.delete()
                            val destDoc = rootDoc.createFile(mimeType, displayFileName)
                            if (destDoc != null) {
                                context.contentResolver.openOutputStream(destDoc.uri)?.use { out ->
                                    FileInputStream(stagingFile).use { input -> input.copyTo(out) }
                                }
                                localPlayablePath = destDoc.uri.toString()
                                savedDisplayLocation = "${rootDoc.name ?: "Custom Folder"}/$displayFileName"
                            }
                        }
                    } else {
                        val dir = File(targetFolderUriStr)
                        if (dir.exists() || dir.mkdirs()) {
                            val destFile = File(dir, displayFileName)
                            stagingFile.copyTo(destFile, overwrite = true)
                            localPlayablePath = destFile.absolutePath
                            savedDisplayLocation = destFile.absolutePath
                            MediaScannerConnection.scanFile(
                                context.applicationContext,
                                arrayOf(destFile.absolutePath),
                                arrayOf(mimeType),
                                null
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.w("DownloadRepository", "Configured folder write failed: ${e.message}", e)
                }

                // Scoped-storage fallback when a public filesystem path isn't directly writable via File API
                if (localPlayablePath == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !targetFolderUriStr.startsWith("content://")) {
                    val extRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
                    val normalizedTarget = targetFolderUriStr.trimEnd('/', '\\')
                    if (normalizedTarget.startsWith("$extRoot/", ignoreCase = true)) {
                        val relPath = normalizedTarget.substring(extRoot.length + 1)
                        val isDownloadsTree = relPath.substringBefore('/').lowercase() in setOf("download", "downloads", "documents")
                        val uri = writeToMediaStore(
                            sourceFile = stagingFile,
                            title = song.title,
                            artist = song.artist,
                            displayFileName = displayFileName,
                            mimeType = mimeType,
                            relativePath = relPath,
                            useDownloadsCollection = isDownloadsTree
                        )
                        if (uri != null) {
                            localPlayablePath = uri.toString()
                            savedDisplayLocation = "$relPath/$displayFileName"
                        }
                    }
                }
            }

            // 3. Otherwise save ONE copy to default public Music/myplayer
            if (localPlayablePath == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val defaultRelPath = "${Environment.DIRECTORY_MUSIC}/myplayer"
                    val audioUri = writeToMediaStore(
                        sourceFile = stagingFile,
                        title = song.title,
                        artist = song.artist,
                        displayFileName = displayFileName,
                        mimeType = mimeType,
                        relativePath = defaultRelPath,
                        useDownloadsCollection = false
                    )
                    if (audioUri != null) {
                        localPlayablePath = audioUri.toString()
                        savedDisplayLocation = "$defaultRelPath/$displayFileName"
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val publicDir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        "myplayer"
                    ).apply { mkdirs() }
                    val destFile = File(publicDir, displayFileName)
                    stagingFile.copyTo(destFile, overwrite = true)
                    localPlayablePath = destFile.absolutePath
                    savedDisplayLocation = destFile.absolutePath
                    MediaScannerConnection.scanFile(
                        context.applicationContext,
                        arrayOf(destFile.absolutePath),
                        arrayOf(mimeType),
                        null
                    )
                }
            }

            // 4. Fallback persistent copy in app's external Music folder if localPlayablePath is still null
            if (localPlayablePath == null) {
                val appMusicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
                appMusicDir.mkdirs()
                val fallbackFile = File(appMusicDir, displayFileName)
                stagingFile.copyTo(fallbackFile, overwrite = true)
                localPlayablePath = fallbackFile.absolutePath
            }

            // 5. Save offline thumbnail/poster locally + fetch & cache offline lyrics!
            val localId = "local_${md5Hex(localPlayablePath!!).take(16)}"
            val offlineArtUri = downloadExportThumbnailLocally(
                videoId = song.videoId.ifBlank { localId },
                remoteThumbnailUrl = song.thumbnailUrl,
                audioSavedPath = localPlayablePath!!
            )
            songDao.insertSong(
                SongEntity(
                    id = localId,
                    title = song.title,
                    artist = song.artist,
                    album = "MyPlayer (${ext.uppercase()})",
                    duration = song.durationMs,
                    path = localPlayablePath!!,
                    albumArt = offlineArtUri?.ifBlank { null } ?: song.thumbnailUrl.ifBlank { null },
                    dateAdded = System.currentTimeMillis(),
                    playCount = 0,
                    videoId = song.videoId.takeIf { it.length == 11 }
                )
            )
            runCatching {
                val lyricId = song.videoId.ifBlank { localId }
                val lyricsResult = lyricsRepository.fetchLyrics(
                    songId = lyricId,
                    trackName = song.title,
                    artistName = song.artist,
                    durationSeconds = (song.durationMs / 1000L).toInt(),
                    localPath = localPlayablePath
                )
                val lrcText = lyricsResult?.syncedLyrics?.takeIf { it.isNotBlank() }
                    ?: lyricsResult?.plainLyrics?.takeIf { it.isNotBlank() }
                if (!lrcText.isNullOrBlank()) {
                    lyricsRepository.saveOfflineLrcFile(lyricId, lrcText)
                    if (localId != lyricId) {
                        lyricsRepository.saveOfflineLrcFile(localId, lrcText)
                        lyricsRepository.saveCustomLyrics(localId, song.title, song.artist, lrcText)
                    }
                    val savedAudioPath = localPlayablePath!!
                    if (!savedAudioPath.startsWith("content://")) {
                        val audioFile = File(savedAudioPath)
                        audioFile.parentFile?.let { parent ->
                            runCatching { File(parent, "${audioFile.nameWithoutExtension}.lrc").writeText(lrcText) }
                        }
                    }
                }
            }

            setDownloadProgress(song.videoId, 100)
            savedDisplayLocation
        }.onFailure { err ->
            if (err !is kotlinx.coroutines.CancellationException) {
                com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                    throwable = err,
                    tag = "DownloadRepository",
                    extra = mapOf("videoId" to song.videoId, "op" to "exportFile", "format" to ext)
                )
            }
        }.also {
            removeDownload(song.videoId)
            runCatching { tempSourceFile?.delete() }
        }
    }

    private fun writeToMediaStore(
        sourceFile: File,
        title: String,
        artist: String,
        displayFileName: String,
        mimeType: String,
        relativePath: String,
        useDownloadsCollection: Boolean
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        var insertedUri: Uri? = null
        return try {
            val collectionUri = if (useDownloadsCollection) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                if (!useDownloadsCollection) {
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.ARTIST, artist)
                    put(MediaStore.Audio.Media.ALBUM, "MyPlayer Downloads")
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                }
            }
            val uri = context.contentResolver.insert(collectionUri, values) ?: return null
            insertedUri = uri
            val out = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Failed to open MediaStore output stream for $uri")
            out.use { output ->
                FileInputStream(sourceFile).use { input -> input.copyTo(output) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            insertedUri?.let { uri ->
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
            Log.w("DownloadRepository", "MediaStore insert failed: ${e.message}")
            null
        }
    }

    private fun copyExistingPathToFile(sourcePath: String, targetFile: File): Boolean {
        return try {
            when {
                sourcePath.startsWith("content://") || sourcePath.startsWith("file://") -> {
                    val uri = Uri.parse(sourcePath)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(targetFile).use { out -> input.copyTo(out) }
                    } ?: return false
                    targetFile.exists() && targetFile.length() > 0L
                }
                else -> {
                    val src = File(sourcePath)
                    if (src.exists() && src.length() > 0L) {
                        src.copyTo(targetFile, overwrite = true)
                        true
                    } else false
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun downloadHttpStreamToFile(videoId: String, streamUrl: String, targetFile: File) {
        val alignedClient = okHttpClient.newBuilder()
            .addInterceptor(com.myplayer.app.di.YouTubeUserAgentInterceptor())
            .build()
        val userAgent = "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip"
        val chunkSize = 4L * 1024L * 1024L
        var activeStreamUrl = streamUrl
        var renewedDuringTransfer = false

        var totalSize = DownloadWorker.extractQueryContentLength(activeStreamUrl)
        if (totalSize <= 0L) {
            try {
                val headReq = Request.Builder()
                    .url(activeStreamUrl)
                    .addHeader("User-Agent", userAgent)
                    .addHeader("Range", "bytes=0-0")
                    .build()
                val probeCode = alignedClient.newCall(headReq).execute().use { response ->
                    val cr = response.header("Content-Range")
                    val parsedFromRange = cr?.substringAfterLast('/')?.toLongOrNull()
                    totalSize = when {
                        parsedFromRange != null && parsedFromRange > 0L -> parsedFromRange
                        response.code == 200 -> response.body?.contentLength()?.takeIf { it > 0L } ?: -1L
                        else -> -1L
                    }
                    response.code
                }
                if ((probeCode == 403 || probeCode == 410) && !renewedDuringTransfer) {
                    renewedDuringTransfer = true
                    innertubeApi.getStreamUrl(videoId, forceRefresh = true)?.let { refreshed ->
                        activeStreamUrl = refreshed
                        totalSize = DownloadWorker.extractQueryContentLength(refreshed)
                    }
                }
            } catch (_: Exception) {}
        }

        java.io.BufferedOutputStream(FileOutputStream(targetFile), 65536).use { out ->
            var downloaded = 0L
            var serverIgnoredRange = false
            var lastReportedPct = 0
            while (true) {
                val endOffset = if (totalSize > 0) minOf(downloaded + chunkSize - 1, totalSize - 1) else downloaded + chunkSize - 1
                var bytesReadThisChunk = -1L
                var lastErr: Exception? = null

                var attempt = 1
                while (attempt <= 4) {
                    try {
                        val req = Request.Builder()
                            .url(activeStreamUrl)
                            .addHeader("User-Agent", userAgent)
                            .addHeader("Range", "bytes=$downloaded-$endOffset")
                            .build()

                        var needsRenewalRetry = false
                        bytesReadThisChunk = alignedClient.newCall(req).execute().use { response ->
                            if ((response.code == 403 || response.code == 410) && !renewedDuringTransfer) {
                                needsRenewalRetry = true
                                return@use -2L
                            }
                            if (response.code == 416) return@use -1L
                            if (!response.isSuccessful && response.code != 206) throw IOException("HTTP ${response.code}")
                            if (response.code == 200) serverIgnoredRange = true
                            if (totalSize <= 0L) {
                                val cr = response.header("Content-Range")
                                val fromRange = cr?.substringAfterLast('/')?.toLongOrNull()
                                if (fromRange != null && fromRange > 0L) {
                                    totalSize = fromRange
                                } else if (response.code == 200) {
                                    response.body?.contentLength()?.takeIf { it > 0L }?.let { totalSize = it }
                                }
                            }
                            val body = response.body ?: throw IOException("Empty body")
                            val stream = body.byteStream()
                            val buf = ByteArray(65536)
                            var readChunk = 0L
                            while (true) {
                                val r = stream.read(buf)
                                if (r == -1) break
                                out.write(buf, 0, r)
                                readChunk += r
                                if (totalSize > 0L) {
                                    val pct = (((downloaded + readChunk).toFloat() / totalSize) * 100f).toInt().coerceIn(1, 99)
                                    if (pct >= lastReportedPct + 4) {
                                        lastReportedPct = pct
                                        setDownloadProgress(videoId, pct)
                                    }
                                }
                            }
                            readChunk
                        }
                        if (needsRenewalRetry) {
                            renewedDuringTransfer = true
                            val refreshed = innertubeApi.getStreamUrl(videoId, forceRefresh = true)
                                ?: throw IOException("Failed to refresh expired stream URL")
                            val oldItag = runCatching {
                                Uri.parse(activeStreamUrl).takeIf { it.isHierarchical }?.getQueryParameter("itag")
                            }.getOrNull()
                            val newItag = runCatching {
                                Uri.parse(refreshed).takeIf { it.isHierarchical }?.getQueryParameter("itag")
                            }.getOrNull()
                            if (downloaded > 0L && oldItag != null && newItag != null && oldItag != newItag) {
                                throw IOException("Stream itag changed ($oldItag -> $newItag) on renewal")
                            }
                            if (downloaded == 0L) {
                                val refreshedLen = DownloadWorker.extractQueryContentLength(refreshed)
                                totalSize = if (refreshedLen > 0L) refreshedLen else -1L
                            }
                            activeStreamUrl = refreshed
                            lastErr = null
                            continue
                        }
                        lastErr = null
                        break
                    } catch (e: Exception) {
                        lastErr = e
                        if (attempt < 4) delay(250L * attempt)
                        attempt++
                    }
                }
                if (lastErr != null) throw lastErr
                if (bytesReadThisChunk <= 0L) break

                downloaded += bytesReadThisChunk
                if (totalSize > 0) {
                    val prog = ((downloaded.toFloat() / totalSize) * 100).toInt().coerceIn(1, 99)
                    if (prog > lastReportedPct) {
                        lastReportedPct = prog
                        setDownloadProgress(videoId, prog)
                    }
                } else {
                    setDownloadProgress(videoId, 50)
                }

                if (serverIgnoredRange) break
                if (totalSize > 0 && downloaded >= totalSize) break
                if (bytesReadThisChunk < chunkSize && totalSize == -1L) break
            }
            out.flush()
        }
    }

    private fun downloadExportThumbnailLocally(
        videoId: String,
        remoteThumbnailUrl: String,
        audioSavedPath: String
    ): String? {
        val artDir = File(context.filesDir, "artwork").apply { mkdirs() }
        val localArtFile = File(artDir, "$videoId.jpg")
        if (localArtFile.exists() && localArtFile.length() > 512L) {
            return Uri.fromFile(localArtFile).toString()
        }
        val candidates = buildList {
            if (remoteThumbnailUrl.startsWith("http://") || remoteThumbnailUrl.startsWith("https://")) {
                add(remoteThumbnailUrl)
            }
            if (videoId.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
                add("https://i.ytimg.com/vi/$videoId/hq720.jpg")
                add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                add("https://img.youtube.com/vi/$videoId/hqdefault.jpg")
            }
        }.distinct()
        for (url in candidates) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.size > 512) {
                            localArtFile.writeBytes(bytes)
                            if (!audioSavedPath.startsWith("content://")) {
                                val audioFile = File(audioSavedPath)
                                audioFile.parentFile?.let { parent ->
                                    runCatching { File(parent, "${audioFile.nameWithoutExtension}.jpg").writeBytes(bytes) }
                                }
                            }
                            return Uri.fromFile(localArtFile).toString()
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return remoteThumbnailUrl.ifBlank { null }
    }

    private fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun deleteDownload(entity: DownloadedSongEntity) {
        try {
            if (entity.localPath.startsWith("content://")) {
                val uri = android.net.Uri.parse(entity.localPath)
                val doc = androidx.documentfile.provider.DocumentFile.fromSingleUri(context, uri)
                doc?.delete()
            } else {
                val file = File(entity.localPath)
                if (file.exists()) {
                    file.delete()
                }
                file.parentFile?.let { parent ->
                    File(parent, "${file.nameWithoutExtension}.lrc").takeIf { it.exists() }?.delete()
                    File(parent, "${file.nameWithoutExtension}.jpg").takeIf { it.exists() }?.delete()
                }
            }
            val localArt = File(File(context.filesDir, "artwork"), "${entity.id}.jpg")
            if (localArt.exists()) {
                localArt.delete()
            }
            val localLrc = File(File(context.filesDir, "lyrics"), "${entity.id}.lrc")
            if (localLrc.exists()) {
                localLrc.delete()
            }
        } catch (e: Exception) {
            Log.e("DownloadRepository", "Could not delete file", e)
        }

        try {
            cachedLyricsDao.deleteLyricsForSong(entity.id)
        } catch (e: Exception) {
            Log.e("DownloadRepository", "Could not delete cached lyrics for ${entity.id}", e)
        }

        downloadedSongDao.deleteById(entity.id)
        removeDownload(entity.id)
        Log.i("DownloadRepository", "Deleted download record for ${entity.id}. PlaybackSourceResolver will route online on next play.")
    }

    suspend fun deleteDownloadById(videoId: String) = withContext(Dispatchers.IO) {
        try {
            WorkManager.getInstance(context).cancelUniqueWork("download_$videoId")
        } catch (e: Exception) {
            Log.e("DownloadRepository", "Could not cancel WorkManager download task for $videoId", e)
        }

        removeDownload(videoId)

        val entity = downloadedSongDao.getById(videoId)
        if (entity != null) {
            deleteDownload(entity)
        } else {
            downloadedSongDao.deleteById(videoId)
            try {
                cachedLyricsDao.deleteLyricsForSong(videoId)
            } catch (e: Exception) {
                Log.e("DownloadRepository", "Could not delete cached lyrics for $videoId", e)
            }
        }
    }

    suspend fun performIntegrityCheck() {
        if (RedownloadQueueWorker.isQueuePending(context)) {
            Log.i("DownloadRepository", "Integrity check skipped — redownload queue is active.")
            return
        }
        val downloads = withContext(Dispatchers.IO) {
            downloadedSongDao.getAllDownloadsSync()
        }

        withContext(Dispatchers.IO) {
            val toDelete = mutableListOf<String>()
            val seenFilePaths = mutableSetOf<String>()

            for (download in downloads) {
                val path = download.localPath
                if (path in seenFilePaths) {
                    toDelete.add(download.id)
                    continue
                }
                seenFilePaths.add(path)

                val workInfos: List<WorkInfo> = try {
                    WorkManager.getInstance(context).getWorkInfosForUniqueWork("download_${download.id}").get()
                } catch (e: Exception) {
                    emptyList()
                }
                
                var isDownloading = false
                for (info in workInfos) {
                    if (info.state == WorkInfo.State.ENQUEUED || 
                        info.state == WorkInfo.State.RUNNING || 
                        info.state == WorkInfo.State.BLOCKED) {
                        isDownloading = true
                        break
                    }
                }

                if (isDownloading) continue

                val fileExists = try {
                    if (path.startsWith("content://") || path.startsWith("file://")) {
                        val uri = android.net.Uri.parse(path)
                        if (uri.scheme == "file") {
                            val f = File(uri.path ?: "")
                            f.exists() && f.length() > 0L
                        } else {
                            val viaAfd = runCatching {
                                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                                    afd.length == android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH || afd.length > 0L
                                } ?: false
                            }.getOrNull()
                            if (viaAfd == true) {
                                true
                            } else {
                                runCatching {
                                    context.contentResolver.openInputStream(uri)?.use { true } ?: false
                                }.getOrDefault(false)
                            }
                        }
                    } else {
                        val file = File(path)
                        file.exists() && file.length() > 0L
                    }
                } catch (e: Exception) {
                    false
                }

                if (!fileExists) {
                    toDelete.add(download.id)
                }
            }

            if (toDelete.isNotEmpty()) {
                for (id in toDelete) {
                    downloadedSongDao.deleteById(id)
                }
            }
        }
    }

    fun searchDownloads(query: String): Flow<List<DownloadedSongEntity>> =
        downloadedSongDao.searchDownloads(query)
}
