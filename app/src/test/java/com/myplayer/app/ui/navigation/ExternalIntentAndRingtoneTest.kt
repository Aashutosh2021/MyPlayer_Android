package com.myplayer.app.ui.navigation

import com.myplayer.app.data.ringtone.MyPlayerRingtoneHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalIntentAndRingtoneTest {

    @Test
    fun `parses youtube watch short music and shorts URLs and share text`() {
        assertEquals(
            ParsedExternalIntent.YouTubeVideo("dQw4w9WgXcQ"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s")
        )
        assertEquals(
            ParsedExternalIntent.YouTubeVideo("abcDEF12345"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("Check out this song https://youtu.be/abcDEF12345?si=xyz")
        )
        assertEquals(
            ParsedExternalIntent.YouTubeVideo("xyz98765432"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("https://music.youtube.com/watch?v=xyz98765432")
        )
        assertEquals(
            ParsedExternalIntent.YouTubeVideo("shortId1234"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("https://youtube.com/shorts/shortId1234")
        )
    }

    @Test
    fun `parses youtube playlists search queries and local audio extensions`() {
        assertEquals(
            ParsedExternalIntent.YouTubePlaylist("PL1234567890"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("https://music.youtube.com/playlist?list=PL1234567890")
        )
        assertEquals(
            ParsedExternalIntent.YouTubePlaylist("OLAK5uy_abc"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("https://music.youtube.com/browse/VLOLAK5uy_abc")
        )
        assertEquals(
            ParsedExternalIntent.SearchQuery("daft punk"),
            ExternalIntentParser.parseYouTubeUrlOrShareText("https://www.youtube.com/results?search_query=daft+punk")
        )
        assertTrue(ExternalIntentParser.isAudioUriOrMime("file:///storage/emulated/0/Music/song.flac", null))
        assertTrue(ExternalIntentParser.isAudioUriOrMime("content://media/external/audio/media/42", "audio/mpeg"))
        assertFalse(ExternalIntentParser.isAudioUriOrMime("https://example.com/page.html", "text/html"))
    }

    @Test
    fun `sanitizes ringtone titles safely`() {
        assertEquals("Midnight City Remix", MyPlayerRingtoneHelper.sanitizeRingtoneTitle("Midnight: City / Remix!"))
        assertEquals("MyPlayer Audio", MyPlayerRingtoneHelper.sanitizeRingtoneTitle("   ///   "))
    }
}
