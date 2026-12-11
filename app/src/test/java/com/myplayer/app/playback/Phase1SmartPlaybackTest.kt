package com.myplayer.app.playback

import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1SmartPlaybackTest {

    @Test
    fun `zero volume gate pauses on drop to zero and resumes when restored`() {
        val gate = ZeroVolumeGate()

        // First baseline sample initializes state without triggering side effects
        assertEquals(ZeroVolumeGate.Action.NONE, gate.onVolumeSample(volume = 50, isMuted = false, isPlaying = true, isCasting = false))

        // Drop to zero while playing -> auto-pause
        assertEquals(ZeroVolumeGate.Action.PAUSE, gate.onVolumeSample(volume = 0, isMuted = false, isPlaying = true, isCasting = false))
        assertTrue(gate.pausedByZeroVolume)

        // Raising volume while paused -> auto-resume
        assertEquals(ZeroVolumeGate.Action.RESUME, gate.onVolumeSample(volume = 25, isMuted = false, isPlaying = false, isCasting = false))
        assertFalse(gate.pausedByZeroVolume)
    }

    @Test
    fun `zero volume gate ignores mute when manual action occurred or casting`() {
        val gate = ZeroVolumeGate()
        gate.onVolumeSample(volume = 40, isMuted = false, isPlaying = true, isCasting = false)
        gate.onVolumeSample(volume = 0, isMuted = false, isPlaying = true, isCasting = false)
        gate.onManualAction()
        assertEquals(ZeroVolumeGate.Action.NONE, gate.onVolumeSample(volume = 30, isMuted = false, isPlaying = false, isCasting = false))

        val castGate = ZeroVolumeGate()
        castGate.onVolumeSample(volume = 30, isMuted = false, isPlaying = true, isCasting = true)
        assertEquals(ZeroVolumeGate.Action.NONE, castGate.onVolumeSample(volume = 0, isMuted = true, isPlaying = true, isCasting = true))
    }

    @Test
    fun `sleep timer schedule evaluator handles weekdays weekends and overnight window`() {
        assertTrue(SleepTimerScheduleEvaluator.isDayMatching(DayOfWeek.WEDNESDAY, "weekdays"))
        assertFalse(SleepTimerScheduleEvaluator.isDayMatching(DayOfWeek.SUNDAY, "weekdays"))
        assertTrue(SleepTimerScheduleEvaluator.isDayMatching(DayOfWeek.SATURDAY, "weekends"))

        // Scheduled at 22:30 on weekdays; 01:15 AM Saturday started on Friday night -> still matches weekdays!
        assertTrue(
            SleepTimerScheduleEvaluator.isWithinScheduleWindow(
                nowTime = LocalTime.of(1, 15),
                dayOfWeek = DayOfWeek.SATURDAY,
                mode = "weekdays",
                startHHmm = "22:30"
            )
        )
        // 15:00 PM is outside the 6-hour bedtime window starting at 22:30
        assertFalse(
            SleepTimerScheduleEvaluator.isWithinScheduleWindow(
                nowTime = LocalTime.of(15, 0),
                dayOfWeek = DayOfWeek.WEDNESDAY,
                mode = "weekdays",
                startHHmm = "22:30"
            )
        )
    }

    @Test
    fun `sleep timer cosine fade gain smoothly tapers from 1 to 0`() {
        assertEquals(1f, SleepTimerScheduleEvaluator.computeFadeGain(60_000L, 45_000L), 0.001f)
        assertEquals(0.5f, SleepTimerScheduleEvaluator.computeFadeGain(22_500L, 45_000L), 0.01f)
        assertEquals(0f, SleepTimerScheduleEvaluator.computeFadeGain(0L, 45_000L), 0.001f)
    }

    @Test
    fun `bluetooth codec parser formats LDAC and vendor LHDC telemetry accurately`() {
        assertEquals("LDAC", BluetoothCodecParser.parseCodecName(4))
        assertEquals("LHDC", BluetoothCodecParser.parseCodecName(100, "CODEC_TYPE_LHDC_V5"))
        assertEquals("990 kbps", BluetoothCodecParser.parseLdacBitrateNote(4, 1000L))
        assertEquals(96_000, BluetoothCodecParser.parseSampleRateHz(0x08))
        assertEquals(24, BluetoothCodecParser.parseBitsPerSample(0x02))

        val telemetry = BluetoothCodecTelemetry(
            isConnected = true,
            deviceName = "WH-1000XM5",
            codecName = "LDAC",
            sampleRateHz = 96_000,
            bitsPerSample = 24
        )
        assertEquals("LDAC • 96k/24", telemetry.badgeLabel)
    }
}
