package com.myplayer.app.data.lyrics

import com.myplayer.app.data.`import`.MultiSourcePlaylistImporter
import com.myplayer.app.data.`import`.PlaylistSourceType
import com.myplayer.app.data.videoart.MusicVideoRow
import com.myplayer.app.data.videoart.VideoArtFinder
import com.myplayer.app.data.videoart.VideoArtSong
import com.myplayer.app.data.videoart.VideoArtSource
import com.myplayer.app.data.videoart.WebVideoRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedPortsTest {

    // -------------------------------------------------------------------------
    // OfflineRomanizers
    // -------------------------------------------------------------------------

    @Test
    fun romanizeHindi_transliteratesDevanagariWordsAndConjuncts() {
        assertEquals("tum hee ho", OfflineRomanizers.romanizeHindi("तुम ही हो"))
        assertEquals("dil", OfflineRomanizers.romanizeHindi("दिल"))
        assertEquals("ksh", OfflineRomanizers.romanizeHindi("क्ष"))
    }

    @Test
    fun romanizePunjabi_transliteratesGurmukhiAndAdhakGemination() {
        assertEquals("dil", OfflineRomanizers.romanizePunjabi("ਦਿਲ"))
        assertEquals("pkkaa", OfflineRomanizers.romanizePunjabi("ਪੱਕਾ"))
        assertEquals("Ek Onkar", OfflineRomanizers.romanizePunjabi("ੴ"))
    }

    @Test
    fun romanizeKorean_transliteratesHangulAndBatchimLinking() {
        assertEquals("sarang", OfflineRomanizers.romanizeKorean("사랑"))
        assertEquals("annyeong", OfflineRomanizers.romanizeKorean("안녕"))
        assertEquals("meogeo", OfflineRomanizers.romanizeKorean("먹어"))
        assertEquals("eumak", OfflineRomanizers.romanizeKorean("음악"))
    }

    @Test
    fun romanizeCyrillic_handlesRussianUkrainianSerbianAndEdgeCases() {
        assertEquals("privet", OfflineRomanizers.romanizeCyrillic("привет"))
        assertEquals("yeshchyo", OfflineRomanizers.romanizeCyrillic("ещё"))
        assertEquals("evo", OfflineRomanizers.romanizeCyrillic("его"))
        assertEquals("kovo", OfflineRomanizers.romanizeCyrillic("кого"))
        assertEquals("privit", OfflineRomanizers.romanizeCyrillic("привіт"))
        assertEquals("liubov i", OfflineRomanizers.romanizeCyrillic("любов і"))
        assertEquals("ljubav", OfflineRomanizers.romanizeCyrillic("љубав"))
        assertNull(OfflineRomanizers.romanizeCyrillic("hello world"))
        assertNull(OfflineRomanizers.romanizeCyrillic("е"))
        assertNull(OfflineRomanizers.romanizeCyrillic(""))
    }

    @Test
    fun detectAndRomanize_detectsEnabledScriptsAndSkipsLatinOrDisabled() {
        assertEquals("tum hee ho", OfflineRomanizers.detectAndRomanize("तुम ही हो"))
        assertEquals("dil", OfflineRomanizers.detectAndRomanize("ਦਿਲ"))
        assertEquals("sarang", OfflineRomanizers.detectAndRomanize("사랑"))
        assertEquals("privet", OfflineRomanizers.detectAndRomanize("привет"))
        assertNull(OfflineRomanizers.detectAndRomanize("hello world"))
        assertNull(OfflineRomanizers.detectAndRomanize("   "))
        assertNull(
            OfflineRomanizers.detectAndRomanize(
                text = "तुम ही हो",
                enabledLanguages = mapOf("Hindi" to false),
            ),
        )
    }

    @Test
    fun romanizeMultiline_preservesBlankAndLatinLines() {
        val input = "तुम ही हो\n\nhello\n사랑"
        assertEquals("tum hee ho\n\nhello\nsarang", OfflineRomanizers.romanizeMultiline(input))
    }

    // -------------------------------------------------------------------------
    // EnhancedTTMLParser
    // -------------------------------------------------------------------------

    @Test
    fun parseTTML_wordSyncAndToLRC_preservesTimingAndSkipsTranslationAndRoman() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="00:10.000" ttm:agent="v1">
                    <span begin="00:10.000" end="00:10.500">Hello</span>
                    <span begin="00:10.600" end="00:11.000">world</span>
                    <span ttm:role="x-translation">Hola mundo</span>
                    <span ttm:role="x-roman">helo werld</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = EnhancedTTMLParser.parseTTML(ttml)
        assertEquals(1, parsed.size)
        val line = parsed[0]
        assertEquals("Hello world", line.text)
        assertEquals(10.0, line.startTime, 1e-6)
        assertEquals("v1", line.agent)
        assertFalse(line.isBackground)
        assertEquals(2, line.words.size)
        assertEquals("Hello", line.words[0].text)
        assertEquals(10.0, line.words[0].startTime, 1e-6)
        assertEquals(10.5, line.words[0].endTime, 1e-6)
        assertEquals("world", line.words[1].text)
        assertEquals(10.6, line.words[1].startTime, 1e-6)
        assertEquals(11.0, line.words[1].endTime, 1e-6)

        val lrc = EnhancedTTMLParser.toLRC(parsed)
        assertEquals("[00:10.00]Hello world\n<Hello:10.0:10.5|world:10.6:11.0>\n", lrc)
        assertFalse("x-translation must be skipped", lrc.contains("Hola mundo"))
        assertFalse("x-roman must be skipped", lrc.contains("helo werld"))
    }

    @Test
    fun parseTTML_handlesAgentsAndBackgroundRoleInToLRC() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="00:01.000" ttm:agent="v1">
                    <span>Main vocal</span>
                  </p>
                  <p begin="00:01.200" ttm:agent="v1">
                    <span ttm:role="x-bg">Ooh yeah</span>
                  </p>
                  <p begin="00:02.000" ttm:agent="v1000">
                    <span>Group vocal</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = EnhancedTTMLParser.parseTTML(ttml)
        assertEquals(3, parsed.size)
        assertEquals("v1", parsed[0].agent)
        assertTrue(parsed[1].isBackground)
        assertEquals("v1000", parsed[2].agent)

        val lrc = EnhancedTTMLParser.toLRC(parsed)
        assertTrue("Expected {agent:v1} tag", lrc.contains("[00:01.00]{agent:v1}Main vocal"))
        assertTrue("Expected {bg} tag", lrc.contains("[00:01.20]{bg}Ooh yeah"))
        assertTrue("v1000 should map to {agent:v2} when v1 exists", lrc.contains("[00:02.00]{agent:v2}Group vocal"))
    }

    @Test
    fun parseTTML_appliesLyricOffsetAndVariousTimeFormats() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <head>
                <metadata>
                  <audio lyricOffset="0.5"/>
                </metadata>
              </head>
              <body>
                <div>
                  <p begin="1.5s"><span>Seconds</span></p>
                  <p begin="2000ms"><span>Millis</span></p>
                  <p begin="00:03.50"><span>Clock</span></p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = EnhancedTTMLParser.parseTTML(ttml)
        assertEquals(3, parsed.size)
        assertEquals(2.0, parsed[0].startTime, 1e-6)
        assertEquals(2.5, parsed[1].startTime, 1e-6)
        assertEquals(4.0, parsed[2].startTime, 1e-6)
        assertTrue(EnhancedTTMLParser.parseTTML("").isEmpty())
        assertTrue(EnhancedTTMLParser.parseTTML("<invalid").isEmpty())
    }

    // -------------------------------------------------------------------------
    // MultiSourcePlaylistImporter.detectSource
    // -------------------------------------------------------------------------

    @Test
    fun detectSource_identifiesAllSupportedServicesAndRejectsUnknown() {
        // Spotify
        assertEquals(
            PlaylistSourceType.SPOTIFY,
            MultiSourcePlaylistImporter.detectSource("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertEquals(
            PlaylistSourceType.SPOTIFY,
            MultiSourcePlaylistImporter.detectSource("https://open.spotify.com/intl-hi/album/4aawyAB9vmqN3uQ7FjRGTy"),
        )
        assertEquals(
            PlaylistSourceType.SPOTIFY,
            MultiSourcePlaylistImporter.detectSource("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertEquals(
            PlaylistSourceType.SPOTIFY,
            MultiSourcePlaylistImporter.detectSource("https://spotify.link/abc123"),
        )

        // Apple Music
        assertEquals(
            PlaylistSourceType.APPLE_MUSIC,
            MultiSourcePlaylistImporter.detectSource(
                "https://music.apple.com/us/playlist/todays-hits/pl.f4d106fed2bd41149aaacabb233eb5eb",
            ),
        )
        assertEquals(
            PlaylistSourceType.APPLE_MUSIC,
            MultiSourcePlaylistImporter.detectSource("https://music.apple.com/in/album/rockstar/123456789"),
        )

        // JioSaavn
        assertEquals(
            PlaylistSourceType.JIOSAAVN,
            MultiSourcePlaylistImporter.detectSource("https://www.jiosaavn.com/featured/hindi-hit-songs/ZODS,iR6M14_"),
        )
        assertEquals(
            PlaylistSourceType.JIOSAAVN,
            MultiSourcePlaylistImporter.detectSource("https://www.jiosaavn.com/s/playlist/user/my-list/abc123_XYZ"),
        )
        assertEquals(
            PlaylistSourceType.JIOSAAVN,
            MultiSourcePlaylistImporter.detectSource("https://www.jiosaavn.com/album/aashiqui-2/xyz-123"),
        )

        // Deezer
        assertEquals(
            PlaylistSourceType.DEEZER,
            MultiSourcePlaylistImporter.detectSource("https://www.deezer.com/playlist/908622995"),
        )
        assertEquals(
            PlaylistSourceType.DEEZER,
            MultiSourcePlaylistImporter.detectSource("https://www.deezer.com/en/album/302127"),
        )
        assertEquals(
            PlaylistSourceType.DEEZER,
            MultiSourcePlaylistImporter.detectSource("https://link.deezer.com/s/31abc"),
        )

        // Gaana
        assertEquals(
            PlaylistSourceType.GAANA,
            MultiSourcePlaylistImporter.detectSource("https://gaana.com/playlist/gaana-dj-bollywood-top-50"),
        )
        assertEquals(
            PlaylistSourceType.GAANA,
            MultiSourcePlaylistImporter.detectSource("https://gaana.com/album/aashiqui-2"),
        )

        // Unknown / empty
        assertNull(MultiSourcePlaylistImporter.detectSource("https://music.youtube.com/playlist?list=RDCLAK5uy_abc"))
        assertNull(MultiSourcePlaylistImporter.detectSource("https://example.com/playlist/123"))
        assertNull(MultiSourcePlaylistImporter.detectSource("not a url"))
        assertNull(MultiSourcePlaylistImporter.detectSource(""))
        assertNull(MultiSourcePlaylistImporter.detectSource("   "))
    }

    // -------------------------------------------------------------------------
    // VideoArtFinder.find
    // -------------------------------------------------------------------------

    @Test
    fun videoArtFinder_prefersOfficialMusicVideoOverLyricAndCoverVideos() = runBlocking {
        val song = VideoArtSong(title = "Dynamite", artists = listOf("BTS"), length = 199)
        val musicRows = listOf(
            MusicVideoRow(
                videoId = "cover000001",
                title = "Dynamite (Acoustic Cover)",
                artist = "BTS",
                musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
                views = 500_000_000L,
                length = 200,
            ),
            MusicVideoRow(
                videoId = "lyric000001",
                title = "Dynamite (Official Lyric Video)",
                artist = "BTS",
                musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
                views = 900_000_000L,
                length = 199,
            ),
            MusicVideoRow(
                videoId = "official001",
                title = "Dynamite (Official MV)",
                artist = "BTS",
                musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
                views = 50_000_000L,
                length = 204,
            ),
        )

        var webSearchCalled = false
        val result = VideoArtFinder.find(
            song = song,
            musicSearch = { musicRows },
            webSearch = {
                webSearchCalled = true
                emptyList()
            },
        )

        val pick = result.pick
        assertNotNull(pick)
        assertEquals("official001", pick!!.videoId)
        assertEquals(VideoArtSource.OFFICIAL, pick.source)
        assertFalse("webSearch should not be called when OFFICIAL MV is found", webSearchCalled)
    }

    @Test
    fun videoArtFinder_fallsBackToScoredThenLyricWhenNoOfficialMvExists() = runBlocking {
        val song = VideoArtSong(title = "Rolling in the Deep", artists = listOf("Adele"), length = 228)
        val onlyLyricMusic = listOf(
            MusicVideoRow(
                videoId = "lyricOnly01",
                title = "Rolling in the Deep (Official Lyric Video)",
                artist = "Adele",
                musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
                views = 100_000_000L,
                length = 228,
            ),
        )
        val webRows = listOf(
            WebVideoRow(
                videoId = "coverWeb001",
                title = "Rolling in the Deep (Cover)",
                channel = "Random Singer",
                artistBadge = false,
                verified = true,
                views = 50_000_000L,
                length = 225,
            ),
            WebVideoRow(
                videoId = "officialWeb",
                title = "Adele - Rolling in the Deep (Official Music Video)",
                channel = "Adele",
                artistBadge = true,
                verified = true,
                views = 2_000_000_000L,
                length = 234,
            ),
        )

        val scoredResult = VideoArtFinder.find(
            song = song,
            musicSearch = { onlyLyricMusic },
            webSearch = { webRows },
        )
        assertNotNull(scoredResult.pick)
        assertEquals("officialWeb", scoredResult.pick!!.videoId)
        assertEquals(VideoArtSource.SCORED, scoredResult.pick!!.source)

        val lyricFallback = VideoArtFinder.find(
            song = song,
            musicSearch = { onlyLyricMusic },
            webSearch = { emptyList() },
        )
        assertNotNull(lyricFallback.pick)
        assertEquals("lyricOnly01", lyricFallback.pick!!.videoId)
        assertEquals(VideoArtSource.LYRIC, lyricFallback.pick!!.source)
    }
}
