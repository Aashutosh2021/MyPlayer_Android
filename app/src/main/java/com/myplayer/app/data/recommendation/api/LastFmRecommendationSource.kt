package com.myplayer.app.data.recommendation.api

import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel
import com.myplayer.app.data.recommendation.model.RecommendationSeed
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class LastFmRecommendationSource : RecommendationSource {
    private val aiModel: OnDeviceMusicAiModel?
    private val collaborativeSource: CollaborativeDiscoverySource?

    @Inject
    constructor(
        aiModel: OnDeviceMusicAiModel,
        collaborativeSource: CollaborativeDiscoverySource
    ) {
        this.aiModel = aiModel
        this.collaborativeSource = collaborativeSource
    }

    constructor(aiModel: OnDeviceMusicAiModel?) {
        this.aiModel = aiModel
        this.collaborativeSource = null
    }

    constructor() : this(null)

    override val sourceName: String = "CollaborativeAndOnDeviceAiSource"

    override suspend fun fetchRawRecommendations(seed: RecommendationSeed): List<OnlineSong> = coroutineScope {
        val collabDeferred = async {
            collaborativeSource?.let { src ->
                withTimeoutOrNull(4200L) { src.fetchRawRecommendations(seed) }.orEmpty()
            }.orEmpty()
        }
        val aiDeferred = async {
            val model = aiModel ?: return@async emptyList()
            model.generateRecommendations(limit = 40).map { reco ->
                OnlineSong(
                    videoId = reco.videoId,
                    title = reco.title,
                    artist = reco.artist,
                    thumbnailUrl = reco.thumbnailUrl,
                    durationMs = reco.durationMs,
                    durationText = "",
                    streamUrl = null
                )
            }
        }

        val collabSongs = collabDeferred.await()
        val aiSongs = aiDeferred.await()
        if (collabSongs.isEmpty()) return@coroutineScope aiSongs
        if (aiSongs.isEmpty()) return@coroutineScope collabSongs

        // Interleave Stash-style collaborative discoveries with OnDeviceMusicAiModel candidates
        val merged = mutableListOf<OnlineSong>()
        val seenIds = HashSet<String>()
        var cIdx = 0
        var aIdx = 0
        while (cIdx < collabSongs.size || aIdx < aiSongs.size) {
            if (aIdx < aiSongs.size) {
                val s = aiSongs[aIdx++]
                if (seenIds.add(s.videoId)) merged.add(s)
            }
            if (cIdx < collabSongs.size) {
                val s = collabSongs[cIdx++]
                if (seenIds.add(s.videoId)) merged.add(s)
            }
        }
        merged
    }
}
