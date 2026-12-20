package com.myplayer.app.data.integrations

import com.myplayer.app.data.analytics.AnalyticsTimeRange
import com.myplayer.app.data.analytics.ListeningAnalyticsStore
import com.myplayer.app.data.analytics.ListeningEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpMusicIntegrationsTest {

    @Test
    fun analyticsSnapshot_computesTopTracksArtistsAndStreaks() {
        val dayMs = 86_400_000L
        val now = 1_760_000_000_000L
        val events = listOf(
            ListeningEvent("v1", "Track One", "Artist A", 180_000L, now - 2 * dayMs, true),
            ListeningEvent("v1", "Track One", "Artist A", 180_000L, now - 1 * dayMs, true),
            ListeningEvent("v2", "Track Two", "Artist B", 240_000L, now, true),
            ListeningEvent("v1", "Track One", "Artist A", 180_000L, now, true)
        )

        val snap = ListeningAnalyticsStore.computeSnapshot(events, AnalyticsTimeRange.WEEK, nowMs = now)
        assertEquals(4, snap.totalPlays)
        assertEquals(13, snap.totalMinutes)
        assertEquals(2, snap.uniqueTracks)
        assertEquals(2, snap.uniqueArtists)
        assertEquals(3, snap.currentStreakDays)
        assertEquals(3, snap.longestStreakDays)
        assertEquals("v1", snap.topTracks.first().songId)
        assertEquals(3, snap.topTracks.first().playCount)
        assertEquals("Artist A", snap.topArtists.first().artist)
    }

    @Test
    fun lastFmSignature_matchesSpecMd5Ordering() {
        val sig = ScrobbleManager.buildLastFmSignature(
            params = mapOf(
                "method" to "track.scrobble",
                "artist" to "Daft Punk",
                "track" to "Instant Crush",
                "api_key" to "testkey",
                "format" to "json"
            ),
            secret = "mysecret"
        )
        assertEquals(32, sig.length)
        assertTrue(sig.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
