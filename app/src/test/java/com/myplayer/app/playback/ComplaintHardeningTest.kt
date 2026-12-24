package com.myplayer.app.playback

import android.os.Build
import com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel
import com.myplayer.app.ui.opentune.formatRelativePlayedTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ComplaintHardeningTest {

    @Test
    fun legacySamsungAndroid13_caps96kTo48k() {
        val result = computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = 48_000,
            requestedHz = 96_000,
            hasBtOutput = false,
            btSampleRates = emptyList(),
            hasWiredOutput = false,
            wiredSampleRates = emptyList(),
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            manufacturer = "samsung",
            crossfadeActive = false
        )
        assertEquals(48_000, result)
    }

    @Test
    fun crossfadeActive_capsNonUsb96kTo48kEvenOnAndroid14Plus() {
        val speakerResult = computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = 96_000,
            requestedHz = 96_000,
            hasBtOutput = false,
            btSampleRates = emptyList(),
            hasWiredOutput = false,
            wiredSampleRates = emptyList(),
            sdkInt = 34,
            manufacturer = "Google",
            crossfadeActive = true
        )
        assertEquals(48_000, speakerResult)

        val btResult = computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = 44_100,
            requestedHz = 96_000,
            hasBtOutput = true,
            btSampleRates = listOf(48_000, 96_000),
            hasWiredOutput = false,
            wiredSampleRates = emptyList(),
            sdkInt = 34,
            manufacturer = "Google",
            crossfadeActive = true
        )
        assertEquals(48_000, btResult)
    }

    @Test
    fun bluetoothWith96kAndNoCrossfade_allows96k() {
        val result = computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = 48_000,
            requestedHz = 96_000,
            hasBtOutput = true,
            btSampleRates = listOf(44_100, 48_000, 96_000),
            hasWiredOutput = false,
            wiredSampleRates = emptyList(),
            sdkInt = 34,
            manufacturer = "OnePlus",
            crossfadeActive = false
        )
        assertEquals(96_000, result)
    }

    @Test
    fun bluetoothWithout96k_capsTo48k() {
        val result = computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = 44_100,
            requestedHz = 96_000,
            hasBtOutput = true,
            btSampleRates = listOf(44_100, 48_000),
            hasWiredOutput = false,
            wiredSampleRates = emptyList(),
            sdkInt = 35,
            manufacturer = "vivo",
            crossfadeActive = false
        )
        assertEquals(48_000, result)
    }

    @Test
    fun wiredWithout96k_capsToHighestSupported() {
        val result = computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = 48_000,
            requestedHz = 96_000,
            hasBtOutput = false,
            btSampleRates = emptyList(),
            hasWiredOutput = true,
            wiredSampleRates = listOf(44_100, 48_000),
            sdkInt = 34,
            manufacturer = "Google",
            crossfadeActive = false
        )
        assertEquals(48_000, result)
    }

    @Test
    fun requested48kOrLower_passesThroughUnchanged() {
        assertEquals(
            48_000,
            computeSafePhoneOutputSampleRateHz(
                inputSampleRateHz = 44_100,
                requestedHz = 48_000,
                hasBtOutput = true,
                btSampleRates = listOf(44_100),
                hasWiredOutput = false,
                wiredSampleRates = emptyList(),
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                manufacturer = "samsung",
                crossfadeActive = true
            )
        )
    }

    @Test
    fun antiRepetition_demotesRecentAndShownAndBoostsNovelOnRefresh() {
        val base = 10.0f
        val veryRecent = OnDeviceMusicAiModel.applyAntiRepetitionScore(
            baseScore = base,
            videoId = "v1",
            veryRecentIds = setOf("v1"),
            olderRecentIds = emptySet(),
            previousShownIds = emptySet(),
            forceRefresh = false
        )
        assertEquals(1.8f, veryRecent, 0.001f)

        val olderRecent = OnDeviceMusicAiModel.applyAntiRepetitionScore(
            baseScore = base,
            videoId = "v2",
            veryRecentIds = emptySet(),
            olderRecentIds = setOf("v2"),
            previousShownIds = emptySet(),
            forceRefresh = false
        )
        assertEquals(4.8f, olderRecent, 0.001f)

        val coldShown = OnDeviceMusicAiModel.applyAntiRepetitionScore(
            baseScore = base,
            videoId = "v3",
            veryRecentIds = emptySet(),
            olderRecentIds = emptySet(),
            previousShownIds = setOf("v3"),
            forceRefresh = false
        )
        assertEquals(5.2f, coldShown, 0.001f)

        val refreshShown = OnDeviceMusicAiModel.applyAntiRepetitionScore(
            baseScore = base,
            videoId = "v3",
            veryRecentIds = emptySet(),
            olderRecentIds = emptySet(),
            previousShownIds = setOf("v3"),
            forceRefresh = true,
            jitter = 0f
        )
        assertEquals(2.5f, refreshShown, 0.001f)

        val refreshNovel = OnDeviceMusicAiModel.applyAntiRepetitionScore(
            baseScore = base,
            videoId = "v4",
            veryRecentIds = emptySet(),
            olderRecentIds = emptySet(),
            previousShownIds = setOf("v3"),
            forceRefresh = true,
            jitter = 0f
        )
        assertEquals(14.5f, refreshNovel, 0.001f)
    }

    @Test
    fun rotateSeeds_shiftsAcrossCycles() {
        val seeds = listOf("a", "b", "c", "d", "e", "f")
        val c0 = OnDeviceMusicAiModel.rotateSeeds(seeds, 0, 3)
        val c1 = OnDeviceMusicAiModel.rotateSeeds(seeds, 1, 3)
        val c3 = OnDeviceMusicAiModel.rotateSeeds(seeds, 3, 3)
        assertEquals(listOf("a", "b", "c"), c0)
        assertEquals(listOf("b", "c", "d"), c1)
        assertEquals(listOf("d", "e", "f"), c3)
        assertNotEquals(c0, c3)
    }

    @Test
    fun formatRelativePlayedTime_formatsHumanLabels() {
        val now = 1_700_000_000_000L
        assertEquals("", formatRelativePlayedTime(0L, now))
        assertEquals("Just now", formatRelativePlayedTime(now - 20_000L, now))
        assertEquals("15m ago", formatRelativePlayedTime(now - 15 * 60_000L, now))
        assertEquals("3h ago", formatRelativePlayedTime(now - 3 * 3_600_000L, now))
        assertEquals("Yesterday", formatRelativePlayedTime(now - 26 * 3_600_000L, now))
        assertEquals("4d ago", formatRelativePlayedTime(now - 4 * 86_400_000L, now))
        assertEquals("2w ago", formatRelativePlayedTime(now - 15 * 86_400_000L, now))
    }
}
