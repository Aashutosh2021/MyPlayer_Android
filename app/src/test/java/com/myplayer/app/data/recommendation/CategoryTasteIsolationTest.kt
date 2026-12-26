package com.myplayer.app.data.recommendation

import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel
import com.myplayer.app.data.recommendation.model.RecommendationSeed
import com.myplayer.app.data.recommendation.model.RecommendationSong
import com.myplayer.app.data.recommendation.strategy.SmartRankingStrategy
import com.myplayer.app.data.recommendation.strategy.SongContextClassifier
import com.myplayer.app.ui.myplayer.MyPlayerVibeCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryTasteIsolationTest {

    @Test
    fun analyzeCategory_energizeMapsToUpbeatAndOpposesSad() {
        val energize = SongContextClassifier.analyzeCategory("Energize")
        assertTrue(energize.mood.intersect(setOf("happy", "party", "workout")).isNotEmpty())

        val tumHiHo = SongContextClassifier.analyzeSong("Tum Hi Ho", "Arijit Singh")
        assertTrue(SongContextClassifier.moodOpposes(energize.mood, tumHiHo.mood))

        val sadTrack = SongContextClassifier.analyzeSong("Heartbreak Sad Pain", "Some Artist")
        assertTrue(SongContextClassifier.moodOpposes(energize.mood, sadTrack.mood))
    }

    @Test
    fun analyzeCategory_chillOpposesPartyAndWorkout() {
        val chill = SongContextClassifier.analyzeCategory("Chill")
        val party = SongContextClassifier.analyzeSong("Party Dance Club", "DJ Party")
        val workout = SongContextClassifier.analyzeSong("Workout Gym Energy", "Gym Beats")

        assertTrue(SongContextClassifier.moodOpposes(chill.mood, party.mood))
        assertTrue(SongContextClassifier.moodOpposes(chill.mood, workout.mood))
    }

    @Test
    fun buildPureCategoryQueries_returnsPureNonBlankQueriesForCategory() {
        val energizeQueries = OnDeviceMusicAiModel.buildPureCategoryQueries("Energize")
        assertEquals(3, energizeQueries.size)
        assertTrue(energizeQueries.all { it.isNotBlank() })
        assertTrue(
            energizeQueries.all { q ->
                val lower = q.lowercase()
                lower.contains("energetic") || lower.contains("upbeat") || lower.contains("energy")
            }
        )

        val chillQueries = OnDeviceMusicAiModel.buildPureCategoryQueries("Chill")
        assertEquals(3, chillQueries.size)
        assertTrue(chillQueries.all { it.isNotBlank() && it.lowercase().contains("chill") })

        val sadQueries = OnDeviceMusicAiModel.buildPureCategoryQueries("Sad")
        assertEquals(3, sadQueries.size)
        assertTrue(sadQueries.all { it.isNotBlank() && it.lowercase().contains("sad") })
    }

    @Test
    fun filterAndRankPureCategoryTracks_dropsOppositeMoodPushesRecentLastAndCapsArtist() {
        val candidates = listOf(
            OnlineSong("sad_recent", "Sad Heartbreak Dard", "Arijit Singh", "", 240_000L),
            OnlineSong("sad_fresh", "Khairiyat Bewafa Cry", "Artist Sad", "", 240_000L),
            OnlineSong("en_recent", "Energetic Party Dance", "DJ One", "", 200_000L),
            OnlineSong("en_1", "Upbeat Happy Anthem", "Artist Alpha", "", 190_000L),
            OnlineSong("en_2", "Party Dance Banger", "Artist Beta", "", 195_000L),
            OnlineSong("en_3", "Workout Gym Energy Pump", "Artist Gamma", "", 210_000L),
            OnlineSong("same_1", "Party Dance Remix 1", "DJ Same", "", 180_000L),
            OnlineSong("same_2", "Upbeat Hype Banger 2", "DJ Same", "", 185_000L),
            OnlineSong("same_3", "Workout Energy Club 3", "DJ Same", "", 190_000L)
        )

        val recentIds = setOf("sad_recent", "en_recent")
        val ranked = OnDeviceMusicAiModel.filterAndRankPureCategoryTracks(
            category = "Energize",
            candidates = candidates,
            recentVideoIds = recentIds,
            limit = 20
        )

        assertTrue(ranked.none { it.videoId == "sad_recent" || it.videoId == "sad_fresh" })

        val freshExpected = setOf("en_1", "en_2", "en_3")
        val recentIndex = ranked.indexOfFirst { it.videoId == "en_recent" }
        assertTrue("Expected en_recent to be present after fresh tracks", recentIndex >= freshExpected.size)
        assertFalse(ranked.first().videoId == "en_recent")
        assertTrue(ranked.take(recentIndex).none { it.videoId in recentIds })
        assertTrue(freshExpected.all { id -> ranked.take(recentIndex).any { it.videoId == id } })
        assertEquals(ranked.lastIndex, recentIndex)

        val sameArtistCount = ranked.count { it.artist == "DJ Same" }
        assertTrue("Expected at most 2 tracks from DJ Same, got $sameArtistCount", sameArtistCount <= 2)
    }

    @Test
    fun scoreAndRank_categoryLockedDropsOppositeMoodSong() {
        val strategy = SmartRankingStrategy()
        val seed = RecommendationSeed(
            songId = "s1",
            artist = "DJ X",
            title = "Energy Track",
            genre = "Energize",
            mood = "Energize",
            categoryLocked = true
        )

        val candidates = listOf(
            RecommendationSong("e1", "Upbeat Party Anthem", "DJ Alpha", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong("e2", "Workout Energy Boost", "DJ Beta", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong("e3", "Dance Club Groove", "DJ Gamma", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong("e4", "Hype Banger Vibes", "DJ Delta", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong("e5", "Fitness Pump Energy", "DJ Epsilon", durationMs = 200_000L, thumbnailUrl = ""),
            RecommendationSong("sad_1", "Sad Heartbreak Dard", "Arijit Singh", durationMs = 240_000L, thumbnailUrl = "")
        )

        val ranked = strategy.scoreAndRank(seed, candidates)
        assertEquals(5, ranked.size)
        assertTrue(ranked.none { it.videoId == "sad_1" })
        assertTrue(ranked.none { it.reason.contains("Mood Opposite") })
    }

    @Test
    fun targetSwitchCategory_returnsExpectedMapping() {
        assertEquals("Energize", MyPlayerVibeCategory.SAD_HEARTBREAK.targetSwitchCategory())
        assertEquals("Energize", MyPlayerVibeCategory.CHILL_LOFI.targetSwitchCategory())
        assertEquals("Party", MyPlayerVibeCategory.PARTY_BANGER.targetSwitchCategory())
        assertEquals("Workout", MyPlayerVibeCategory.WORKOUT_HUSTLE.targetSwitchCategory())
        assertNull(MyPlayerVibeCategory.ROMANTIC_LOVE.targetSwitchCategory())
        assertNull(MyPlayerVibeCategory.DEVOTIONAL_PEACE.targetSwitchCategory())
    }
}
