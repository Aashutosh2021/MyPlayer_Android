package com.myplayer.app.data.recommendation.queue

import com.myplayer.app.data.recommendation.model.RecommendationSeed
import com.myplayer.app.data.recommendation.model.RecommendationSong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecommendationFilter @Inject constructor(
    private val history: RecommendationHistory,
    private val recentPlaybackWindow: RecentPlaybackWindow,
    private val metrics: QueueMetrics
) {
    fun filter(
        candidates: List<RecommendationSong>,
        seed: RecommendationSeed?,
        currentlyQueuedIds: Set<String>
    ): List<RecommendationSong> {
        val filtered = mutableListOf<RecommendationSong>()
        val seenIds = mutableSetOf<String>()
        val cleanSeedId = seed?.songId?.removePrefix("online://")?.trim()

        for (song in candidates) {
            // Duplicate within candidates
            if (!seenIds.add(song.videoId)) {
                metrics.recordDuplicateFiltered()
                continue
            }

            // Already queued
            if (currentlyQueuedIds.contains(song.videoId)) {
                metrics.recordDuplicateFiltered()
                continue
            }

            // Current seed song
            if (!seed?.songId.isNullOrBlank() && (seed?.songId == song.videoId || (!cleanSeedId.isNullOrBlank() && cleanSeedId == song.videoId))) {
                metrics.recordRejected()
                continue
            }

            // Permanently blacklisted track or artist
            if (history.isBlacklisted(song.videoId, song.artist)) {
                metrics.recordRejected()
                continue
            }

            // Recently played in persistent 7-day playback window
            if (recentPlaybackWindow.contains(song.videoId)) {
                metrics.recordRejected()
                continue
            }

            // Previously served within 7-day cooldown
            if (history.hasBeenServed(song.videoId)) {
                metrics.recordRejected()
                continue
            }

            // Previously rejected/skipped within 14-day cooldown
            if (history.hasBeenRejected(song.videoId)) {
                metrics.recordRejected()
                continue
            }

            filtered.add(song)
        }

        return filtered
    }
}
