package com.myplayer.app.data.recommendation.api

import android.util.Log
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.model.RecommendationSeed
import com.myplayer.app.data.recommendation.state.RecommendationUserStateDetector
import com.myplayer.app.data.recommendation.strategy.SongContextClassifier
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Routes recommendation requests to the optimal source based on the user's
 * playback history and current playback context:
 * - Cold Start (no playback history) -> LastFmRecommendationSource (Collaborative Graph + On-Device AI)
 * - Returning User / Online Song -> Parallel blend of YouTubeRadioSource (~60%) +
 *   Stash-style CollaborativeDiscoverySource (ListenBrainz/Last.fm graph, ~40%) to break
 *   the YouTube Radio echo chamber while preserving categoryLocked isolation.
 * - Automatic graceful fallback hierarchy between sources.
 */
@Singleton
class RecommendationSourceRouter : RecommendationSource {
    private val userStateDetector: RecommendationUserStateDetector
    private val lastFmSource: LastFmRecommendationSource
    private val youTubeRadioSource: YouTubeRecommendationSource
    private val collaborativeDiscoverySource: CollaborativeDiscoverySource?

    @Inject
    constructor(
        userStateDetector: RecommendationUserStateDetector,
        lastFmSource: LastFmRecommendationSource,
        youTubeRadioSource: YouTubeRecommendationSource,
        collaborativeDiscoverySource: CollaborativeDiscoverySource
    ) {
        this.userStateDetector = userStateDetector
        this.lastFmSource = lastFmSource
        this.youTubeRadioSource = youTubeRadioSource
        this.collaborativeDiscoverySource = collaborativeDiscoverySource
    }

    /** Backwards-compatible 3-arg constructor used by existing unit tests. */
    constructor(
        userStateDetector: RecommendationUserStateDetector,
        lastFmSource: LastFmRecommendationSource,
        youTubeRadioSource: YouTubeRecommendationSource
    ) {
        this.userStateDetector = userStateDetector
        this.lastFmSource = lastFmSource
        this.youTubeRadioSource = youTubeRadioSource
        this.collaborativeDiscoverySource = null
    }

    companion object {
        private const val TAG = "RecoSourceRouter"
    }

    override val sourceName: String = "RecommendationSourceRouter"

    override suspend fun fetchRawRecommendations(seed: RecommendationSeed): List<OnlineSong> = coroutineScope {
        val userState = userStateDetector.detectUserState()

        val isColdStart = userState.isColdStart ||
            seed.songId.isBlank() ||
            seed.source.equals("cold_start", ignoreCase = true)

        if (isColdStart) {
            Log.d(TAG, "RECOMMENDATION_SOURCE_SELECTED: Cold start detected (totalPlays=${userState.totalPlaysCount}) -> LastFm/CollaborativeSource")
            return@coroutineScope lastFmSource.fetchRawRecommendations(seed)
        }

        Log.d(TAG, "RECOMMENDATION_SOURCE_SELECTED: Existing user / online seed ('${seed.songId}') -> YouTubeRadio + CollaborativeBlend")

        val ytDeferred = async { youTubeRadioSource.fetchRawRecommendations(seed) }
        val collabDeferred = async {
            if (!seed.categoryLocked && collaborativeDiscoverySource != null) {
                withTimeoutOrNull(4200L) {
                    collaborativeDiscoverySource.fetchRawRecommendations(seed)
                }.orEmpty()
            } else {
                emptyList()
            }
        }

        val ytCandidates = ytDeferred.await()
        val collabCandidates = collabDeferred.await()

        val blended = interleaveSources(ytCandidates, collabCandidates)

        if (blended.isNotEmpty()) {
            if (!seed.categoryLocked) {
                val seedCtx = SongContextClassifier.analyze(seed.title, seed.artist, seed.album)
                val offVibeCount = blended.count { cand ->
                    val candCtx = SongContextClassifier.analyze(cand.title, cand.artist, "")
                    SongContextClassifier.languageConflict(seedCtx, candCtx) ||
                        SongContextClassifier.genreConflict(seedCtx, candCtx)
                }
                val onVibeCount = blended.size - offVibeCount
                if (offVibeCount > 0 && onVibeCount < 6) {
                    val tasteCandidates = runCatching { lastFmSource.fetchRawRecommendations(seed) }
                        .getOrDefault(emptyList())
                    if (tasteCandidates.isNotEmpty()) {
                        val seen = HashSet<String>(blended.size + tasteCandidates.size)
                        return@coroutineScope (blended + tasteCandidates).filter { seen.add(it.videoId) }
                    }
                }
            }
            return@coroutineScope blended
        }

        Log.w(TAG, "RECOMMENDATION_FALLBACK: YouTube radio + collaborative graph produced 0 results, falling back to LastFm/AI source")
        lastFmSource.fetchRawRecommendations(seed)
    }

    internal fun interleaveSources(
        primary: List<OnlineSong>,
        collaborative: List<OnlineSong>
    ): List<OnlineSong> {
        if (collaborative.isEmpty()) return primary
        if (primary.isEmpty()) return collaborative

        val merged = mutableListOf<OnlineSong>()
        val seenIds = HashSet<String>()
        val seenTitleArtist = HashSet<String>()

        fun tryAdd(song: OnlineSong): Boolean {
            val taKey = "${song.title.trim().lowercase()}|${song.artist.trim().lowercase()}"
            if (!seenIds.add(song.videoId)) return false
            if (song.title.isNotBlank() && !seenTitleArtist.add(taKey)) return false
            merged.add(song)
            return true
        }

        // 2 primary (YouTube Radio vibe) : 1 collaborative (ListenBrainz/Last.fm fresh discovery)
        var pIdx = 0
        var cIdx = 0
        while (pIdx < primary.size || cIdx < collaborative.size) {
            repeat(2) {
                if (pIdx < primary.size) tryAdd(primary[pIdx++])
            }
            if (cIdx < collaborative.size) tryAdd(collaborative[cIdx++])
        }
        return merged
    }
}
