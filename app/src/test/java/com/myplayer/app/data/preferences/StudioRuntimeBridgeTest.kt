package com.myplayer.app.data.preferences

import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioRuntimeBridgeTest {

    private var savedBottomPadding = 0.dp
    private var savedSnapshot = StudioSettingsSnapshot()

    @After
    fun tearDown() {
        StudioRuntimeBridge.bottomBarPadding = savedBottomPadding
        StudioRuntimeBridge.snapshot = savedSnapshot
    }

    @Test
    fun playerDesigns_excludeRingDesign() {
        val names = StudioPlayerDesign.entries.map { it.name }
        assertFalse("RING design must be removed", names.contains("RING"))
        assertEquals(6, StudioPlayerDesign.entries.size)
    }

    @Test
    fun resolveCustomColorArgb_respectsDynamicThemeAndZeroSentinel() {
        assertNull(
            StudioRuntimeBridge.resolveCustomColorArgb(
                StudioSettingsSnapshot(dynamicTheme = true, selectedThemeColorArgb = 0xFF8B5CF6.toInt())
            )
        )
        assertNull(
            StudioRuntimeBridge.resolveCustomColorArgb(
                StudioSettingsSnapshot(dynamicTheme = false, selectedThemeColorArgb = 0)
            )
        )
        assertEquals(
            0xFF38BDF8.toInt(),
            StudioRuntimeBridge.resolveCustomColorArgb(
                StudioSettingsSnapshot(dynamicTheme = false, selectedThemeColorArgb = 0xFF38BDF8.toInt())
            )
        )
    }

    @Test
    fun resolveDefaultTabRoute_mapsAllTabsCorrectly() {
        assertEquals("home", StudioRuntimeBridge.resolveDefaultTabRoute(StudioDefaultTab.HOME))
        assertEquals("search", StudioRuntimeBridge.resolveDefaultTabRoute(StudioDefaultTab.SEARCH))
        assertEquals("library", StudioRuntimeBridge.resolveDefaultTabRoute(StudioDefaultTab.LIBRARY))
    }

    @Test
    fun resolveSafeBottomPadding_clearsFloatingBottomNavBar() {
        StudioRuntimeBridge.bottomBarPadding = 160.dp
        assertEquals(184.dp, StudioRuntimeBridge.resolveSafeBottomPadding(systemNavInset = 24.dp, extra = 24.dp))

        StudioRuntimeBridge.bottomBarPadding = 0.dp
        assertEquals(48.dp, StudioRuntimeBridge.resolveSafeBottomPadding(systemNavInset = 24.dp, extra = 24.dp))
    }

    @Test
    fun jsonRoundTrip_preservesAllKeyFlagsAndIndependentPureBlackMiniPlayer() {
        val original = StudioSettingsSnapshot(
            darkMode = StudioDarkMode.ON,
            dynamicTheme = false,
            pureBlack = true,
            pureBlackMiniPlayer = false,
            selectedThemeColorArgb = 0xFF10B981.toInt(),
            playerDesign = StudioPlayerDesign.CASSETTE,
            useStudioPlayerDesign = true,
            sliderStyle = StudioSliderStyle.SQUIGGLY,
            miniPlayerDesign = StudioMiniPlayerDesign.FLOATING,
            useStudioMiniPlayer = false,
            miniPlayerButtons = StudioCatalogs.DefaultMiniPlayerButtons + mapOf(
                StudioMiniPlayerDesign.FLOATING to listOf(
                    StudioMiniPlayerAction.START_RADIO,
                    StudioMiniPlayerAction.DOWNLOAD,
                    StudioMiniPlayerAction.SLEEP_TIMER
                )
            ),
            lyricsProviderOrder = listOf("LyricsPlus", "KuGou", "LrcLib", "Paxsenix", "BetterLyrics", "YouTubeSubtitle", "YouTube"),
            hiddenSongIds = setOf("abc123", "xyz789"),
            blockedArtists = setOf("Blocked Band"),
            scrobbleMinDurationSec = 45,
            scrobbleDelayPercent = 0.6f,
            scrobbleDelaySeconds = 120,
            maxSongCacheSizeMb = 2048,
            maxImageCacheSizeMb = 256,
            secureDns = StudioSecureDns.CLOUDFLARE,
            proxyEnabled = true,
            proxyType = "SOCKS",
            proxyUrl = "127.0.0.1:9050"
        )
        val encoded = StudioRuntimeBridge.encodeSnapshotToJson(original)
        val decoded = StudioRuntimeBridge.decodeSnapshotFromJson(encoded)

        assertEquals(original.darkMode, decoded.darkMode)
        assertEquals(original.dynamicTheme, decoded.dynamicTheme)
        assertTrue(decoded.pureBlack)
        assertFalse(decoded.pureBlackMiniPlayer)
        assertEquals(original.selectedThemeColorArgb, decoded.selectedThemeColorArgb)
        assertEquals(StudioPlayerDesign.CASSETTE, decoded.playerDesign)
        assertTrue(decoded.useStudioPlayerDesign)
        assertEquals(StudioSliderStyle.SQUIGGLY, decoded.sliderStyle)
        assertEquals(StudioMiniPlayerDesign.FLOATING, decoded.miniPlayerDesign)
        assertFalse(decoded.useStudioMiniPlayer)
        assertEquals(
            listOf(
                StudioMiniPlayerAction.START_RADIO,
                StudioMiniPlayerAction.DOWNLOAD,
                StudioMiniPlayerAction.SLEEP_TIMER
            ),
            decoded.getMiniPlayerButtons(StudioMiniPlayerDesign.FLOATING)
        )
        assertEquals(original.lyricsProviderOrder, decoded.lyricsProviderOrder)
        assertEquals(original.hiddenSongIds, decoded.hiddenSongIds)
        assertEquals(original.blockedArtists, decoded.blockedArtists)
        assertEquals(45, decoded.scrobbleMinDurationSec)
        assertEquals(0.6f, decoded.scrobbleDelayPercent, 0.001f)
        assertEquals(120, decoded.scrobbleDelaySeconds)
        assertEquals(2048, decoded.maxSongCacheSizeMb)
        assertEquals(256, decoded.maxImageCacheSizeMb)
        assertEquals(StudioSecureDns.CLOUDFLARE, decoded.secureDns)
        assertTrue(decoded.proxyEnabled)
        assertEquals("SOCKS", decoded.proxyType)
        assertEquals("127.0.0.1:9050", decoded.proxyUrl)
    }

    @Test
    fun isTrackBlocked_appliesHiddenIdsArtistsExplicitVideoAndShorts() {
        val state = StudioSettingsSnapshot(
            hiddenSongIds = setOf("hide_me"),
            blockedArtists = setOf("Spam Artist"),
            hideExplicit = true,
            hideVideoSongs = true,
            hideYoutubeShorts = true
        )
        assertTrue(StudioRuntimeBridge.isTrackBlocked(id = "hide_me", artist = "Good", state = state))
        assertTrue(StudioRuntimeBridge.isTrackBlocked(id = "ok", artist = "feat. spam artist", state = state))
        assertTrue(StudioRuntimeBridge.isTrackBlocked(id = "ok", artist = "Good", isExplicit = true, state = state))
        assertTrue(StudioRuntimeBridge.isTrackBlocked(id = "ok", artist = "Good", isVideo = true, state = state))
        assertTrue(StudioRuntimeBridge.isTrackBlocked(id = "ok", artist = "Good", isShort = true, state = state))
        assertFalse(StudioRuntimeBridge.isTrackBlocked(id = "ok", artist = "Good Artist", isExplicit = false, isVideo = false, durationSec = 200, state = state))
    }

    @Test
    fun isTrackBlocked_shortsRuleRequiresShortFlagOrShortVideo() {
        val state = StudioSettingsSnapshot(hideYoutubeShorts = true, hideVideoSongs = false)
        assertFalse(StudioRuntimeBridge.isTrackBlocked(id = "audio_short", artist = "Good", isVideo = false, durationSec = 45, state = state))
        assertTrue(StudioRuntimeBridge.isTrackBlocked(id = "video_short", artist = "Good", isVideo = true, durationSec = 45, state = state))
        assertFalse(StudioRuntimeBridge.isTrackBlocked(id = "video_long", artist = "Good", isVideo = true, durationSec = 240, state = state))
    }

    @Test
    fun computeScrobbleThresholdMs_enforcesMinDurationPercentAndMaxDelay() {
        val state = StudioSettingsSnapshot(
            scrobbleMinDurationSec = 30,
            scrobbleDelayPercent = 0.5f,
            scrobbleDelaySeconds = 180
        )
        assertNull(StudioRuntimeBridge.computeScrobbleThresholdMs(0L, state))
        assertNull(StudioRuntimeBridge.computeScrobbleThresholdMs(29_000L, state))
        assertEquals(100_000L, StudioRuntimeBridge.computeScrobbleThresholdMs(200_000L, state))
        assertEquals(180_000L, StudioRuntimeBridge.computeScrobbleThresholdMs(600_000L, state))
    }

    @Test
    fun providerOrderScore_respectsEnabledFlagsAndUserRanking() {
        val state = StudioSettingsSnapshot(
            enablePaxsenix = false,
            enableLrcLib = true,
            enableKugou = true,
            lyricsProviderOrder = listOf("Paxsenix", "LrcLib", "KuGou", "BetterLyrics", "YouTubeSubtitle", "YouTube", "LyricsPlus")
        )
        assertEquals(Int.MAX_VALUE, StudioRuntimeBridge.providerOrderScore("Paxsenix", state))
        assertTrue(StudioRuntimeBridge.providerOrderScore("LrcLib", state) < StudioRuntimeBridge.providerOrderScore("KuGou", state))
        assertTrue(StudioRuntimeBridge.isProviderEnabled("LyricsPlus", state))
        assertFalse(StudioRuntimeBridge.isProviderEnabled("Paxsenix", state))
    }

    @Test
    fun audioTrackPlaybackParams_defaultsToFalseForSafeAudioSinkBehavior() {
        assertFalse(StudioSettingsSnapshot().audioTrackPlaybackParams)
        val decodedEmpty = StudioRuntimeBridge.decodeSnapshotFromJson("{}")
        assertFalse(decodedEmpty.audioTrackPlaybackParams)
    }

    @Test
    fun hasStreamItagChanged_detectsMismatchedItagsAndIgnoresMissing() {
        val opus = "https://rr1---sn.googlevideo.com/videoplayback?expire=123&itag=251&source=youtube"
        val opusRenewed = "https://rr2---sn.googlevideo.com/videoplayback?expire=456&ITAG=251&source=youtube"
        val aac = "https://rr2---sn.googlevideo.com/videoplayback?expire=456&itag=140&source=youtube"
        val noItag = "https://rr2---sn.googlevideo.com/videoplayback?expire=456&source=youtube"

        assertFalse(StudioRuntimeBridge.hasStreamItagChanged(opus, opusRenewed))
        assertTrue(StudioRuntimeBridge.hasStreamItagChanged(opus, aac))
        assertFalse(StudioRuntimeBridge.hasStreamItagChanged(opus, noItag))
        assertFalse(StudioRuntimeBridge.hasStreamItagChanged(null, aac))
    }
}
