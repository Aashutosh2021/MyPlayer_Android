package com.myplayer.app.data.download

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.myplayer.app.data.analytics.ListeningAnalyticsStore
import com.myplayer.app.data.local.dao.DownloadedSongDao
import com.myplayer.app.data.local.dao.PlayedSongHistoryDao
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.repository.DownloadRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.firstOrNull

/**
 * Background worker that automatically downloads the user's most-played online
 * songs (up to [SmartDownloadManager.smartDownloadLimit]) while on Wi-Fi.
 */
@HiltWorker
class SmartDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val smartDownloadManager: SmartDownloadManager,
    private val listeningAnalyticsStore: ListeningAnalyticsStore,
    private val playedSongHistoryDao: PlayedSongHistoryDao,
    private val downloadedSongDao: DownloadedSongDao,
    private val downloadRepository: DownloadRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (smartDownloadManager.offlineModeEnabled.value) {
            return Result.success()
        }
        val limit = smartDownloadManager.smartDownloadLimit.value
        val existingIds = downloadedSongDao.getAllDownloads()
            .firstOrNull()
            .orEmpty()
            .map { it.id }
            .toHashSet()

        if (existingIds.size >= limit) {
            Log.d(TAG, "Smart downloads already at limit ($limit)")
            return Result.success()
        }

        val remainingSlots = (limit - existingIds.size).coerceAtMost(MAX_PER_RUN)
        val candidates = mutableListOf<OnlineSong>()

        // 1. Prefer top-played tracks from ListeningAnalyticsStore
        for (stat in listeningAnalyticsStore.getTopOnlineSongIds(limit = limit)) {
            if (stat.songId !in existingIds && stat.songId.length >= 6) {
                candidates.add(
                    OnlineSong(
                        videoId = stat.songId,
                        title = stat.title,
                        artist = stat.artist,
                        thumbnailUrl = "https://i.ytimg.com/vi/${stat.songId}/hqdefault.jpg",
                        durationMs = stat.durationMs
                    )
                )
            }
            if (candidates.size >= remainingSlots) break
        }

        // 2. Fallback to recent played history if analytics store is still warming up
        if (candidates.size < remainingSlots) {
            val cutoff = System.currentTimeMillis() - 30L * 86_400_000L
            val recent = playedSongHistoryDao.getPlayedHistory(cutoff).firstOrNull().orEmpty()
            val seen = candidates.map { it.videoId }.toHashSet()
            for (item in recent) {
                if (!item.isOnline || item.id in existingIds || item.id in seen) continue
                seen.add(item.id)
                candidates.add(
                    OnlineSong(
                        videoId = item.id,
                        title = item.title,
                        artist = item.artist,
                        thumbnailUrl = item.thumbnailUrl ?: "https://i.ytimg.com/vi/${item.id}/hqdefault.jpg",
                        durationMs = item.durationMs
                    )
                )
                if (candidates.size >= remainingSlots) break
            }
        }

        var queued = 0
        for (song in candidates) {
            runCatching {
                downloadRepository.startDownload(song)
                queued++
            }.onFailure {
                Log.w(TAG, "Smart download enqueue failed for ${song.videoId}: ${it.message}")
            }
        }
        Log.i(TAG, "SmartDownloadWorker queued $queued top tracks")
        return Result.success()
    }

    companion object {
        private const val TAG = "SmartDownloadWorker"
        private const val MAX_PER_RUN = 5
    }
}
