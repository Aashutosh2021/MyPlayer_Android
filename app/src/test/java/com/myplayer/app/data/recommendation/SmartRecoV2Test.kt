package com.myplayer.app.data.recommendation

import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.api.CollaborativeDiscoverySource
import com.myplayer.app.data.recommendation.api.LastFmRecommendationSource
import com.myplayer.app.data.recommendation.api.RecommendationSourceRouter
import com.myplayer.app.data.recommendation.api.YouTubeRecommendationSource
import com.myplayer.app.data.recommendation.model.RecommendationSeed
import com.myplayer.app.data.recommendation.model.RecommendationSong
import com.myplayer.app.data.recommendation.queue.QueueMetrics
import com.myplayer.app.data.recommendation.queue.RecentPlaybackWindow
import com.myplayer.app.data.recommendation.queue.RecommendationFilter
import com.myplayer.app.data.recommendation.queue.RecommendationHistory
import com.myplayer.app.data.recommendation.queue.RecommendationHistoryState
import com.myplayer.app.data.recommendation.state.RecommendationUserState
import com.myplayer.app.data.recommendation.state.RecommendationUserStateDetector
import com.myplayer.app.data.recommendation.strategy.DiscoveryMode
import com.myplayer.app.data.recommendation.strategy.SmartRankingStrategy
import com.myplayer.app.data.repository.RecentHistoryRepository
import com.myplayer.app.playback.PlaybackStateManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SmartRecoV2Test {

    @Test
    fun recommendationHistory_persistsAcrossRestartsAndExpiresAfter7Days() {
        val tmpFile = File.createTempFile("reco_hist_test_", ".json").apply { delete(); deleteOnExit() }
        var nowMs = 1_700_000_000_000L

        val h1 = RecommendationHistory(storageFile = tmpFile, clock = { nowMs })
        h1.recordState("vid_served", RecommendationHistoryState.PLAYED)
        h1.recordState("vid_skipped", RecommendationHistoryState.SKIPPED)
        h1.blacklistArtist("Bad Artist")

        // Simulate app restart 2 days later
        nowMs += 2L * 24L * 3600L * 1000L
        val h2 = RecommendationHistory(storageFile = tmpFile, clock = { nowMs })
        assertTrue(h2.hasBeenServed("vid_served"))
        assertTrue(h2.hasBeenRejected("vid_skipped"))
        assertTrue(h2.isBlacklisted("any_id", "bad artist"))

        // Advance to 8 days later: served expires (>7d), skipped still blocked (<14d), blacklist permanent
        nowMs += 6L * 24L * 3600L * 1000L
        val h3 = RecommendationHistory(storageFile = tmpFile, clock = { nowMs })
        assertFalse(h3.hasBeenServed("vid_served"))
        assertTrue(h3.hasBeenRejected("vid_skipped"))
        assertTrue(h3.isBlacklisted("any_id", "Bad Artist"))
    }

    @Test
    fun recentPlaybackWindow_persistsAcrossRestartsAndExpiresAfter7Days() {
        val tmpFile = File.createTempFile("recent_win_test_", ".json").apply { delete(); deleteOnExit() }
        var nowMs = 1_700_000_000_000L

        val w1 = RecentPlaybackWindow(storageFile = tmpFile, clock = { nowMs })
        w1.add("track_a")
        w1.add("track_b")

        // Restart 3 days later -> still remembered
        nowMs += 3L * 24L * 3600L * 1000L
        val w2 = RecentPlaybackWindow(storageFile = tmpFile, clock = { nowMs })
        assertTrue(w2.contains("track_a"))
        assertTrue(w2.contains("track_b"))

        // Advance past 7 days -> expired
        nowMs += 5L * 24L * 3600L * 1000L
        val w3 = RecentPlaybackWindow(storageFile = tmpFile, clock = { nowMs })
        assertFalse(w3.contains("track_a"))
    }

    @Test
    fun recommendationFilter_dropsBlacklistedArtistsAndTracks() {
        val history = RecommendationHistory()
        history.blacklistArtist("Spam AI Artist")
        history.blacklistTrack("blocked_vid")

        val filter = RecommendationFilter(history, RecentPlaybackWindow(), QueueMetrics())
        val candidates = listOf(
            RecommendationSong(videoId = "ok_1", title = "Good Song", artist = "Arijit Singh", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong(videoId = "ok_2", title = "Slop", artist = "Spam AI Artist", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong(videoId = "blocked_vid", title = "Nope", artist = "Other", durationMs = 200_000L, thumbnailUrl = "")
        )

        val result = filter.filter(candidates, seed = null, currentlyQueuedIds = emptySet())
        assertEquals(listOf("ok_1"), result.map { it.videoId })
    }

    @Test
    fun collaborativeDiscoveryParsers_parseLastFmAndListenBrainzJson() {
        val lastFmJson = """
            {"similartracks":{"track":[
                {"name":"Tum Hi Ho","artist":{"name":"Arijit Singh"}},
                {"name":"Channa Mereya","artist":{"name":"Pritam"}}
            ]}}
        """.trimIndent()
        val lfm = CollaborativeDiscoverySource.parseLastFmSimilarTracksJson(lastFmJson)
        assertEquals(2, lfm.size)
        assertEquals("Tum Hi Ho", lfm[0].title)
        assertEquals("Arijit Singh", lfm[0].artist)

        val lbPlaylistsJson = """
            {"playlists":[
                {"playlist":{"title":"Weekly Exploration for aashutosh","identifier":"https://listenbrainz.org/playlist/abc-123"}},
                {"playlist":{"title":"Weekly Jams for aashutosh","identifier":"https://listenbrainz.org/playlist/def-456"}},
                {"playlist":{"title":"Random Other","identifier":"https://listenbrainz.org/playlist/zzz-999"}}
            ]}
        """.trimIndent()
        val ids = CollaborativeDiscoverySource.parseListenBrainzPlaylistIds(lbPlaylistsJson)
        assertEquals(listOf("abc-123", "def-456"), ids)

        val jspfJson = """
            {"playlist":{"track":[
                {"title":"Kun Faya Kun","creator":"A.R. Rahman"}
            ]}}
        """.trimIndent()
        val jspfTracks = CollaborativeDiscoverySource.parseListenBrainzJspfTracks(jspfJson)
        assertEquals(1, jspfTracks.size)
        assertEquals("Kun Faya Kun", jspfTracks[0].title)
    }

    @Test
    fun routerInterleave_blendsYouTubeAndCollaborativeWithoutDuplicates() {
        val fakeDetector = object : RecommendationUserStateDetector(
            recentHistoryRepository = RecentHistoryRepository(object : com.myplayer.app.data.local.dao.RecentHistoryDao {
                override fun getRecentHistory() = kotlinx.coroutines.flow.emptyFlow<List<com.myplayer.app.data.local.entity.SongEntity>>()
                override fun addRecent(history: com.myplayer.app.data.local.entity.RecentHistoryEntity) {}
                override fun getAllRecentHistorySync() = emptyList<com.myplayer.app.data.local.entity.RecentHistoryEntity>()
                override suspend fun getHistoryCount() = 0
                override suspend fun getRecentHistoryEntries(limit: Int) = emptyList<com.myplayer.app.data.local.entity.RecentHistoryEntity>()
                override fun insertRecentHistory(recent: List<com.myplayer.app.data.local.entity.RecentHistoryEntity>) {}
            }),
            recommendationHistory = RecommendationHistory(),
            playbackStateManager = PlaybackStateManager()
        ) {
            override suspend fun detectUserState() = RecommendationUserState(true, true, false)
        }
        val okHttp = okhttp3.OkHttpClient()
        val api = com.myplayer.app.data.online.InnertubeApi(okHttp, com.myplayer.app.security.StringEncryptionManager())
        val router = RecommendationSourceRouter(fakeDetector, LastFmRecommendationSource(), YouTubeRecommendationSource(api))

        val yt = listOf(
            OnlineSong("y1", "Song 1", "Artist 1", "", 180_000L),
            OnlineSong("y2", "Song 2", "Artist 2", "", 180_000L),
            OnlineSong("y3", "Song 3", "Artist 3", "", 180_000L)
        )
        val collab = listOf(
            OnlineSong("c1", "Fresh Gem 1", "New Artist A", "", 180_000L),
            OnlineSong("y2", "Song 2", "Artist 2", "", 180_000L), // duplicate
            OnlineSong("c2", "Fresh Gem 2", "New Artist B", "", 180_000L)
        )

        val merged = router.interleaveSources(yt, collab)
        assertEquals(listOf("y1", "y2", "c1", "y3", "c2"), merged.map { it.videoId })
    }

    @Test
    fun smartRankingStrategy_freshDiscoveryBoostsCollaborativeGraphOverFamiliar() {
        val strategy = SmartRankingStrategy()
        val seed = RecommendationSeed(songId = "s1", title = "Seed", artist = "Seed Artist")
        val ytCandidate = RecommendationSong(videoId = "yt1", title = "Mainstream Hit", artist = "Other", durationMs = 180_000L, thumbnailUrl = "", source = "YouTubeRadio", popularityScore = 95)
        val collabCandidate = RecommendationSong(videoId = "cb1", title = "Hidden Discovery", artist = "Indie", durationMs = 180_000L, thumbnailUrl = "", source = "CollaborativeDiscoverySource", popularityScore = 35)

        strategy.discoveryMode = DiscoveryMode.FRESH_DISCOVERY
        val freshRanked = strategy.scoreAndRank(seed, listOf(ytCandidate, collabCandidate))
        assertEquals("cb1", freshRanked.first().videoId)

        strategy.discoveryMode = DiscoveryMode.FAMILIAR
        val familiarRanked = strategy.scoreAndRank(seed, listOf(ytCandidate, collabCandidate))
        assertEquals("yt1", familiarRanked.first().videoId)
    }
}
