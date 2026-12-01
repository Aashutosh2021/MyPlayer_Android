package com.myplayer.app.playback

import com.myplayer.app.data.preferences.AudioPlaybackState
import com.myplayer.app.data.preferences.LoudnessMode
import com.myplayer.app.playback.dsd.DsdNativeDecimator
import com.myplayer.app.playback.haptics.HapticPulseListener
import com.myplayer.app.playback.haptics.MusicHapticsAnalyzer
import com.myplayer.app.playback.usb.PassBlocker
import com.myplayer.app.playback.usb.detectPassBlockers
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DsdAiffHapticsPassBlockersTest {

    @Test
    fun dsdDecimationAndBadgesSelectProperRates() {
        assertEquals(16, DsdNativeDecimator.chooseDecimationFactor(2_822_400))
        assertEquals(32, DsdNativeDecimator.chooseDecimationFactor(5_644_800))
        assertEquals(64, DsdNativeDecimator.chooseDecimationFactor(11_289_600))
        assertEquals(128, DsdNativeDecimator.chooseDecimationFactor(22_579_200))

        assertEquals("DSD64", DsdNativeDecimator.dsdBadgeForRate(2_822_400))
        assertEquals("DSD128", DsdNativeDecimator.dsdBadgeForRate(5_644_800))
        assertEquals("DSD256", DsdNativeDecimator.dsdBadgeForRate(11_289_600))
        assertEquals("DSD512", DsdNativeDecimator.dsdBadgeForRate(22_579_200))
    }

    @Test
    fun headerInspectorDecodesDsfAndIeee80() {
        // IEEE 80-bit extended representation of 44100.0 = 0x400E, mantissa = 0xAC440000_00000000
        val ext44100 = byteArrayOf(
            0x40, 0x0E,
            0xAC.toByte(), 0x44, 0, 0, 0, 0, 0, 0
        )
        assertEquals(44100.0, AudioHeaderInspector.decodeIeeeExtended80(ext44100, 0), 0.1)

        // Minimal synthetic DSF header (DSD chunk 28B + fmt chunk 52B)
        val dsf = ByteArray(80)
        "DSD ".toByteArray().copyInto(dsf, 0)
        dsf[4] = 28 // DSD chunk size LE (fmt starts at offset 28)
        "fmt ".toByteArray().copyInto(dsf, 28)
        dsf[32] = 52 // fmt chunk size LE
        dsf[52] = 2 // fmt + 24: channel_num = 2
        // fmt + 28 (offset 56): 2822400 Hz = 0x002B1100 LE
        dsf[56] = 0x00; dsf[57] = 0x11; dsf[58] = 0x2B; dsf[59] = 0x00
        dsf[60] = 1 // fmt + 32: bits_per_sample = 1

        val info = AudioHeaderInspector.inspectStream(ByteArrayInputStream(dsf), "track.dsf")
        assertNotNull(info)
        assertTrue(info!!.isDsd)
        assertEquals("DSD64", info.dsdBadge)
        assertEquals(176_400, info.dsdOutputRateHz)
        assertEquals(2, info.channels)
    }

    @Test
    fun musicHapticsAnalyzerDetectsKickSurge() {
        var kickCount = 0
        val analyzer = MusicHapticsAnalyzer(object : HapticPulseListener {
            override fun onHapticPulse(
                bassEnergy: Float,
                vocalEnergy: Float,
                isKick: Boolean,
                isSharpTransient: Boolean,
                leadTimeMs: Long
            ) {
                if (isKick) kickCount++
            }
        })
        analyzer.isAnalysisActive = true

        // Warm up quiet baseline for 20 windows, then hit a bass transient
        repeat(20) { analyzer.evaluateWindowForTest(bassRms = 0.002f, vocalRms = 0.001f) }
        repeat(3) { analyzer.evaluateWindowForTest(bassRms = 0.35f, vocalRms = 0.02f) }

        assertTrue("Expected at least 1 detected kick pulse", kickCount >= 1)
    }

    @Test
    fun passBlockersDetectsEveryConflict() {
        val state = AudioPlaybackState(
            eqEnabled = true,
            studioMasterClarity = true,
            loudnessMode = LoudnessMode.TRACK,
            crossfadeEnabled = true,
            musicHapticsEnabled = true,
        )
        val blockers = detectPassBlockers(state, playbackSpeed = 1.25f)
        assertEquals(
            setOf(
                PassBlocker.EQUALIZER,
                PassBlocker.AUDIO_FX,
                PassBlocker.NORMALIZATION,
                PassBlocker.SPEED,
                PassBlocker.TRANSITIONS,
                PassBlocker.HAPTICS,
            ),
            blockers
        )
        val clean = detectPassBlockers(AudioPlaybackState(studioMasterClarity = false), playbackSpeed = 1.0f)
        assertTrue(clean.isEmpty())
    }
}
