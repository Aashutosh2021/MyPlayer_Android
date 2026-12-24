package com.myplayer.app

import android.content.ContextWrapper
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.data.local.dao.CachedLyricsDao
import com.myplayer.app.data.local.entity.CachedLyricsEntity
import com.myplayer.app.data.lyrics.LyricsRepository
import com.myplayer.app.data.update.UpdateChecker
import com.myplayer.app.di.YouTubeUserAgentAligner
import com.myplayer.app.dualbud.audio.DualChannelMixer
import com.myplayer.app.dualbud.audio.TestAudioOutputDevice
import com.myplayer.app.dualbud.model.DualChannelId
import com.myplayer.app.myplayerfx.AudioFxService
import com.myplayer.app.myplayerfx.audio.CustomSpatialBand
import com.myplayer.app.myplayerfx.audio.DolbyAtmosMode
import com.myplayer.app.myplayerfx.audio.Multiband8d16dAudioProcessor
import com.myplayer.app.myplayerfx.audio.SpatialAudioProcessor
import com.myplayer.app.myplayerfx.audio.SpatialImager8dParams
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import com.myplayer.app.myplayerfx.audio.SpatialParams
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@UnstableApi
class BugAuditRegressionTest {

    @Test
    fun youTubeUserAgentAligner_matchesClientParamOnYoutubeHostsOnly() {
        val iosUa = YouTubeUserAgentAligner.resolveForHostAndClient("rr3---sn-abc.googlevideo.com", "IOS")
        assertTrue(iosUa != null && iosUa.contains("iOS", ignoreCase = true))

        val vrUa = YouTubeUserAgentAligner.resolveForHostAndClient("manifest.googlevideo.com", "ANDROID_VR")
        assertTrue(vrUa != null && vrUa.contains("vr.oculus", ignoreCase = true))

        val tvUa = YouTubeUserAgentAligner.resolveForHostAndClient("www.youtube.com", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
        val webUa = YouTubeUserAgentAligner.resolveForHostAndClient("rr1.googlevideo.com", "WEB")
        assertTrue(tvUa != null && tvUa == webUa && tvUa.contains("Chrome/"))

        assertNull(YouTubeUserAgentAligner.resolveForHostAndClient("rr1.googlevideo.com", "ANDROID"))
        assertNull(YouTubeUserAgentAligner.resolveForHostAndClient("example.com", "IOS"))
        assertNull(YouTubeUserAgentAligner.resolveForHostAndClient(null, "IOS"))
    }

    @Test
    fun multiband8d16d_handlesLowSampleRatesAndNaNWithoutCrashing() {
        for (rate in listOf(8000, 11025)) {
            val service = AudioFxService().apply {
                imager8d = SpatialImager8dParams(
                    orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT,
                    customBands = listOf(
                        CustomSpatialBand(50f, 5000f),
                        CustomSpatialBand(5000f, 12000f),
                        CustomSpatialBand(Float.NaN, Float.NaN, width = Float.NaN, depth = Float.NaN)
                    ),
                    soundstageWidth = Float.NaN,
                    orbitDepth = Float.NaN
                )
            }
            val processor = Multiband8d16dAudioProcessor(service)
            processor.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
            processor.flush()

            val frames = 1024
            val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until frames) {
                val s = (sin(2.0 * PI * 440.0 * i / rate) * 10000.0).toInt().toShort()
                buf.putShort(s)
                buf.putShort(s)
            }
            buf.flip()
            processor.queueInput(buf)
            val out = processor.getOutput()
            assertEquals("Output byte count mismatch at ${rate}Hz", frames * 4, out.remaining())
        }
    }

    @Test
    fun dualChannelMixer_enqueueSamplesPreservesWholeStereoFrameAlignmentUnderTightFifo() {
        val device = TestAudioOutputDevice(sampleRate = 48000)
        val mixer = DualChannelMixer(outputDevice = device, sampleRate = 48000)
        mixer.start(startWorkerLoop = false)
        try {
            // Leave only 10 slots remaining in the 48000-sample FIFO
            val prefill = ShortArray(47990) { 100.toShort() }
            mixer.enqueueSamples(DualChannelId.LEFT, prefill, 0, prefill.size, 48000, 1)

            // Push 100 interleaved stereo frames (200 samples) at 44.1 kHz
            val stereo44k = ShortArray(200) { idx -> if (idx % 2 == 0) 500 else -500 }
            val accepted = mixer.enqueueSamples(
                channel = DualChannelId.LEFT,
                inputPcm = stereo44k,
                offset = 0,
                count = stereo44k.size,
                sourceSampleRate = 44100,
                sourceChannels = 2
            )
            assertTrue("Expected partial enqueue > 0, got $accepted", accepted > 0)
            assertTrue("Expected partial enqueue < 200, got $accepted", accepted < stereo44k.size)
            assertEquals("Consumed sample count must stay stereo-frame aligned (even)", 0, accepted % 2)
        } finally {
            mixer.stop()
        }
    }

    @Test
    fun updateChecker_extractVersionAndCompareIgnoreChangelogNumbers() {
        assertEquals("3.2.1", UpdateChecker.extractVersion("v3.2.1", "Release 9.9", "MyPlayer-4.0.apk"))
        assertEquals("4.10.2", UpdateChecker.extractVersion("latest", "MyPlayer 4.10.2", null))
        assertEquals("2.5.0", UpdateChecker.extractVersion("", "Bugfix update", "MyPlayer-arm64-v8a-v2.5.0.apk"))
        assertTrue(UpdateChecker.isNewerVersion("2.10", "2.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("2.9.9", "2.10"))

        // Same versionName with higher versionCode must trigger an update popup
        assertEquals(80, UpdateChecker.extractVersionCode("v7.5-vc80", "v7.5", "MyPlayer-v7.5-release.apk"))
        assertEquals(81, UpdateChecker.extractVersionCode("v7.5", "MyPlayer v7.5 (81)", "MyPlayer-v7.5-release.apk"))
        assertEquals(82, UpdateChecker.extractVersionCode("v7.5", "MyPlayer v7.5", "MyPlayer-v7.5-b82-release.apk"))
        assertEquals(83, UpdateChecker.extractVersionCode("v7.5", "v7.5", "MyPlayer-v7.5.apk", "Version Code: 83\n- Fixed bugs"))
        assertEquals(null, UpdateChecker.extractVersionCode("v7.5", "v7.5", "MyPlayer-v7.5-release.apk", "Fixed 96 kHz Hi-Res audio on Android 16/17"))

        assertTrue(UpdateChecker.isNewerRelease("7.5", 80, "7.5", 79))
        assertFalse(UpdateChecker.isNewerRelease("7.5", 79, "7.5", 79))
        assertFalse(UpdateChecker.isNewerRelease("7.5", 78, "7.5", 79))
        assertFalse(UpdateChecker.isNewerRelease("7.5", null, "7.5", 79))
        assertTrue(UpdateChecker.isNewerRelease("7.6", null, "7.5", 79))
        assertFalse(UpdateChecker.isNewerRelease("7.4", 99, "7.5", 79))
    }

    @Test
    fun lyricsRepository_extractEmbeddedLyricsBytesReadsId3v2UsltUtf8() {
        val repo = LyricsRepository(
            context = object : ContextWrapper(null) {
                private val dir = File(System.getProperty("java.io.tmpdir"), "bug_audit_lyrics_test")
                override fun getCacheDir(): File = dir
                override fun getFilesDir(): File = dir
                override fun getExternalFilesDir(type: String?): File = dir
                override fun getApplicationContext() = this
            },
            okHttpClient = OkHttpClient(),
            cachedLyricsDao = object : CachedLyricsDao {
                override suspend fun getLyricsForSong(songId: String): CachedLyricsEntity? = null
                override suspend fun getLyricsForSongOrMetadata(songId: String, trackName: String, artistName: String): CachedLyricsEntity? = null
                override suspend fun insertLyrics(lyrics: CachedLyricsEntity) {}
                override suspend fun deleteLyricsForSong(songId: String) {}
                override suspend fun deleteLyricsByMetadata(trackName: String, artistName: String) {}
                override fun getAllCachedLyricsSync(): List<CachedLyricsEntity> = emptyList()
                override fun insertCachedLyrics(lyrics: List<CachedLyricsEntity>) {}
            }
        )

        val lyricsBody = "[00:01.00]Hello world"
        val usltPayload = ByteArrayOutputStream().apply {
            write(3) // UTF-8 encoding
            write("eng".toByteArray(Charsets.US_ASCII))
            write(0) // Empty content descriptor NUL-terminated
            write(lyricsBody.toByteArray(Charsets.UTF_8))
        }.toByteArray()

        val tagSize = 10 + usltPayload.size
        val id3Bytes = ByteArrayOutputStream().apply {
            // ID3v2.3 header (sync-safe size)
            write("ID3".toByteArray(Charsets.US_ASCII))
            write(3)
            write(0)
            write(0)
            write((tagSize shr 21) and 0x7F)
            write((tagSize shr 14) and 0x7F)
            write((tagSize shr 7) and 0x7F)
            write(tagSize and 0x7F)
            // USLT frame header
            write("USLT".toByteArray(Charsets.US_ASCII))
            write((usltPayload.size shr 24) and 0xFF)
            write((usltPayload.size shr 16) and 0xFF)
            write((usltPayload.size shr 8) and 0xFF)
            write(usltPayload.size and 0xFF)
            write(0)
            write(0)
            write(usltPayload)
        }.toByteArray()

        assertEquals(lyricsBody, repo.extractEmbeddedLyricsBytes(ByteArrayInputStream(id3Bytes)))
    }

    @Test
    fun customSpatialBand_roundTripAndOctave6BandProcessCleanly() {
        val raw = CustomSpatialBand.serializeList(CustomSpatialBand.PRO_OCTAVE_6_BANDS)
        val restored = CustomSpatialBand.deserializeList(raw)
        assertEquals(6, restored.size)
        assertEquals(200f, restored.first().minHz, 0.01f)
        assertEquals(12800f, restored.last().maxHz, 0.01f)

        val service = AudioFxService().apply {
            imager8d = SpatialImager8dParams(
                orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT,
                customBands = restored
            )
        }
        val processor = Multiband8d16dAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val frames = 1024
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 1000.0 * i / 48000.0) * 12000.0).toInt().toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        processor.queueInput(buf)
        val out = processor.getOutput()
        assertEquals(frames * 4, out.remaining())
    }

    @Test
    fun dolbyAtmosAppleVocal360_locksCenterLeadAndOrbitsBackingVocal360() {
        val sr = 16000 // fast deterministic test (~10s audio = 160,000 frames)
        val service = AudioFxService().apply {
            spatial = SpatialParams(
                surround = true,
                atmosMode = DolbyAtmosMode.APPLE_VOCAL_360,
                atmosObjectSeparation = 0.90f,
                atmosDomeImmersion = 0.90f
            )
        }

        // 1. Pure correlated center lead vocal (L == R) stays centered even at peak +90° orbit (~2.9s)
        val leadProc = SpatialAudioProcessor(service)
        leadProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_16BIT))
        leadProc.flush()
        val totalFrames = sr * 4
        val leadBuf = ByteBuffer.allocateDirect(totalFrames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until totalFrames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 14000.0).toInt().toShort()
            leadBuf.putShort(s)
            leadBuf.putShort(s)
        }
        leadBuf.flip()
        leadProc.queueInput(leadBuf)
        val leadOut = leadProc.getOutput().order(ByteOrder.nativeOrder())
        var centerSumL = 0.0
        var centerSumR = 0.0
        val measureStart = (sr * 2.5).toInt()
        val measureEnd = (sr * 3.3).toInt()
        for (i in 0 until totalFrames) {
            val l = kotlin.math.abs(leadOut.getShort().toInt()).toDouble()
            val r = kotlin.math.abs(leadOut.getShort().toInt()).toDouble()
            if (i in measureStart until measureEnd) {
                centerSumL += l
                centerSumR += r
            }
        }
        val centerImbalance = kotlin.math.abs(centerSumL - centerSumR) / (centerSumL + centerSumR + 1.0)
        assertTrue("Expected correlated center vocal to stay centered (<8% imbalance), got $centerImbalance", centerImbalance < 0.08)
        assertTrue("Expected healthy non-attenuated output energy, got $centerSumL", centerSumL > 1_000_000.0)

        // 2. Stereo/out-of-phase backing vocal layer revolves from Right (+90° @ ~2.9s) to Left (-90° @ ~8.6s)
        val objProc = SpatialAudioProcessor(service)
        objProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_16BIT))
        objProc.flush()
        val orbitFrames = sr * 10
        val objBuf = ByteBuffer.allocateDirect(orbitFrames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until orbitFrames) {
            val sL = (sin(2.0 * PI * 880.0 * i / sr) * 13000.0).toInt().toShort()
            val sR = (-sL.toInt()).toShort()
            objBuf.putShort(sL)
            objBuf.putShort(sR)
        }
        objBuf.flip()
        objProc.queueInput(objBuf)
        val objOut = objProc.getOutput().order(ByteOrder.nativeOrder())

        var rightQuarterL = 0.0; var rightQuarterR = 0.0
        var leftQuarterL = 0.0; var leftQuarterR = 0.0
        for (i in 0 until orbitFrames) {
            val l = kotlin.math.abs(objOut.getShort().toInt()).toDouble()
            val r = kotlin.math.abs(objOut.getShort().toInt()).toDouble()
            if (i in (sr * 2.5).toInt() until (sr * 3.3).toInt()) {
                rightQuarterL += l; rightQuarterR += r
            } else if (i in (sr * 8.2).toInt() until (sr * 9.0).toInt()) {
                leftQuarterL += l; leftQuarterR += r
            }
        }
        assertTrue("Expected R > L at +90° orbit ($rightQuarterL vs $rightQuarterR)", rightQuarterR > rightQuarterL * 1.15)
        assertTrue("Expected L > R at -90° orbit ($leftQuarterL vs $leftQuarterR)", leftQuarterL > leftQuarterR * 1.15)
    }

    @Test
    fun dolbyAtmos71AndRearPinnaNotch_attenuates8kHzBehindHeadAndHandlesAllModesSafely() {
        val sr = 48000
        val service = AudioFxService().apply {
            spatial = SpatialParams(surround = true, atmosMode = DolbyAtmosMode.STUDIO_7_1_4)
        }
        val frames = 2400

        fun measure8kChannelEnergy(activeChannel: Int): Double {
            val proc = SpatialAudioProcessor(service)
            proc.configure(AudioProcessor.AudioFormat(sr, 8, C.ENCODING_PCM_16BIT))
            proc.flush()
            val buf = ByteBuffer.allocateDirect(frames * 8 * 2).order(ByteOrder.nativeOrder())
            for (i in 0 until frames) {
                val tone = (sin(2.0 * PI * 7800.0 * i / sr) * 14000.0).toInt().toShort()
                for (ch in 0 until 8) {
                    buf.putShort(if (ch == activeChannel) tone else 0)
                }
            }
            buf.flip()
            proc.queueInput(buf)
            val out = proc.getOutput().order(ByteOrder.nativeOrder())
            var energy = 0.0
            for (i in 0 until frames) {
                val l = out.getShort().toDouble()
                val r = out.getShort().toDouble()
                if (i > 400) energy += l * l + r * r
            }
            return energy
        }

        val frontLeft8k = measure8kChannelEnergy(activeChannel = 0) // FL (-30°)
        val rearLeft8k = measure8kChannelEnergy(activeChannel = 4)  // BL (-145° with -9 dB @ 7.8 kHz pinna notch)
        assertTrue("Expected rear 7.8kHz pinna notch to attenuate BL < FL ($rearLeft8k vs $frontLeft8k)", rearLeft8k < frontLeft8k * 0.45)

        // Low sample-rate (8000 Hz) + NaN safety across all 3 Atmos modes
        for (atmosMode in DolbyAtmosMode.entries) {
            service.spatial = SpatialParams(
                surround = true,
                atmosMode = atmosMode,
                atmosObjectSeparation = Float.NaN,
                atmosDomeImmersion = Float.NaN
            )
            val proc = SpatialAudioProcessor(service)
            proc.configure(AudioProcessor.AudioFormat(8000, 2, C.ENCODING_PCM_16BIT))
            proc.flush()
            val buf = ByteBuffer.allocateDirect(512 * 4).order(ByteOrder.nativeOrder())
            repeat(512) {
                buf.putShort(6000)
                buf.putShort(-6000)
            }
            buf.flip()
            proc.queueInput(buf)
            assertEquals(512 * 4, proc.getOutput().remaining())
        }
    }
}
