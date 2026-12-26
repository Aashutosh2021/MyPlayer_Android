package com.myplayer.app.playback

import androidx.media3.common.Player
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.update.InAppUpdateManager
import com.myplayer.app.di.YouTubeUserAgentAligner
import com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class V75PlaybackAndInstallRegressionTest {

    @Test
    fun normalizeVideoIdOrDirectUrl_handlesIdsUrlsAndBlank() {
        assertEquals(
            "qH1eRWlJpsY" to null,
            InnertubeApi.normalizeVideoIdOrDirectUrl("qH1eRWlJpsY")
        )
        assertEquals(
            "qH1eRWlJpsY" to null,
            InnertubeApi.normalizeVideoIdOrDirectUrl("online://qH1eRWlJpsY")
        )
        assertEquals(
            "qH1eRWlJpsY" to null,
            InnertubeApi.normalizeVideoIdOrDirectUrl("https://www.youtube.com/watch?v=qH1eRWlJpsY&list=RD")
        )
        val directUrl = "https://rr2---sn-abc.googlevideo.com/videoplayback?expire=123&itag=251"
        assertEquals(
            null to directUrl,
            InnertubeApi.normalizeVideoIdOrDirectUrl(directUrl)
        )
        assertEquals(
            null to null,
            InnertubeApi.normalizeVideoIdOrDirectUrl("  ")
        )
    }

    @Test
    fun parseVisitorDataFromSwJsData_parsesJsonFallbackRegexAndEmpty() {
        val structured = ")]}'\n\n[[\"yt.sw.adr\",0,[[[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\",\"j\",\"k\",\"l\",\"m\",\"CgtKNlFakeVisitorData123456\"]]]]]"
        assertEquals(
            "CgtKNlFakeVisitorData123456",
            InnertubeApi.parseVisitorDataFromSwJsData(structured)
        )

        val fallback = "foo \"CgtAbcDef_1234567890-=\" bar"
        assertEquals(
            "CgtAbcDef_1234567890-=",
            InnertubeApi.parseVisitorDataFromSwJsData(fallback)
        )

        assertNull(InnertubeApi.parseVisitorDataFromSwJsData("{}"))
    }

    @Test
    fun userAgentAligner_mapsVisionOsAndWebEmbeddedAndRejectsLegacyAndroidAndNonYt() {
        val visionUa = YouTubeUserAgentAligner.resolveForHostAndClient(
            "rr3---sn-abc.googlevideo.com",
            "VISIONOS"
        )
        assertNotNull(visionUa)
        assertTrue(visionUa!!.contains("Version/18.0 Safari"))

        assertNull(YouTubeUserAgentAligner.resolveForHostAndClient("example.com", "VISIONOS"))
        assertNull(YouTubeUserAgentAligner.resolveForHostAndClient("rr1.googlevideo.com", "ANDROID"))

        val embedUa = YouTubeUserAgentAligner.resolveForHostAndClient(
            "rr1.googlevideo.com",
            "WEB_EMBEDDED_PLAYER"
        )
        assertNotNull(embedUa)
        assertTrue(embedUa!!.contains("Chrome/"))
    }

    @Test
    fun didOutgoingReachEndDuringUnpromotedCrossfade_detectsEofAndNearEof() {
        assertTrue(
            didOutgoingReachEndDuringUnpromotedCrossfade(
                playbackState = Player.STATE_ENDED,
                durationMs = 180_000L,
                positionMs = 10_000L
            )
        )
        assertTrue(
            didOutgoingReachEndDuringUnpromotedCrossfade(
                playbackState = Player.STATE_READY,
                durationMs = 180_000L,
                positionMs = 179_800L
            )
        )
        assertTrue(
            didOutgoingReachEndDuringUnpromotedCrossfade(
                playbackState = Player.STATE_READY,
                durationMs = 180_000L,
                positionMs = 179_650L
            )
        )
        assertFalse(
            didOutgoingReachEndDuringUnpromotedCrossfade(
                playbackState = Player.STATE_READY,
                durationMs = 180_000L,
                positionMs = 120_000L
            )
        )
        assertFalse(
            didOutgoingReachEndDuringUnpromotedCrossfade(
                playbackState = Player.STATE_READY,
                durationMs = 0L,
                positionMs = 0L
            )
        )
    }

    @Test
    fun crossfadeEnabled_defaultsToFalse() {
        assertFalse(MyPlayerAudioFxDspBridge.crossfadeEnabled)
    }

    @Test
    fun isValidApkZipStructure_validatesExpectedSizeTruncationAndRequiredEntries() {
        val validZip = createTempZip(listOf("AndroidManifest.xml", "classes.dex"))
        val truncatedZip = File.createTempFile("myplayer_truncated_", ".apk")
        val missingDexZip = createTempZip(listOf("AndroidManifest.xml"))
        val missingManifestZip = createTempZip(listOf("classes.dex"))
        validZip.deleteOnExit()
        truncatedZip.deleteOnExit()
        missingDexZip.deleteOnExit()
        missingManifestZip.deleteOnExit()

        try {
            val fullBytes = validZip.readBytes()
            truncatedZip.writeBytes(fullBytes.copyOf(fullBytes.size / 2))

            assertTrue(
                InAppUpdateManager.isValidApkZipStructure(
                    file = validZip,
                    expectedBytes = -1L,
                    minBytes = 10L
                )
            )
            assertTrue(
                InAppUpdateManager.isValidApkZipStructure(
                    file = validZip,
                    expectedBytes = validZip.length(),
                    minBytes = 10L
                )
            )
            assertFalse(
                InAppUpdateManager.isValidApkZipStructure(
                    file = validZip,
                    expectedBytes = validZip.length() + 1L,
                    minBytes = 10L
                )
            )
            assertFalse(
                InAppUpdateManager.isValidApkZipStructure(
                    file = truncatedZip,
                    expectedBytes = -1L,
                    minBytes = 10L
                )
            )
            assertFalse(
                InAppUpdateManager.isValidApkZipStructure(
                    file = missingDexZip,
                    expectedBytes = -1L,
                    minBytes = 10L
                )
            )
            assertFalse(
                InAppUpdateManager.isValidApkZipStructure(
                    file = missingManifestZip,
                    expectedBytes = -1L,
                    minBytes = 10L
                )
            )
        } finally {
            validZip.delete()
            truncatedZip.delete()
            missingDexZip.delete()
            missingManifestZip.delete()
        }
    }

    private fun createTempZip(entryNames: List<String>): File {
        val file = File.createTempFile("myplayer_test_", ".apk")
        val payload = ByteArray(64) { index -> (index + 1).toByte() }
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            for (name in entryNames) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(payload)
                zos.closeEntry()
            }
        }
        return file
    }
}
