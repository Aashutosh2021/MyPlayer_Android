package com.myplayer.app.myplayerfx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.myplayerfx.audio.CustomSpatialBand
import com.myplayer.app.myplayerfx.audio.Multiband8d16dAudioProcessor
import com.myplayer.app.myplayerfx.audio.SpatialImager8dParams
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class Multiband8d16dAudioProcessorTest {

    private fun processTone(
        params: SpatialImager8dParams,
        freqHz: Double = 1000.0,
        frames: Int = 4800,
        sampleRate: Int = 48000
    ): Pair<Long, Long> {
        val service = AudioFxService().apply { imager8d = params }
        val processor = Multiband8d16dAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRate) * 14000.0).toInt().toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        processor.queueInput(buf)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())

        var sumL = 0L
        var sumR = 0L
        var idx = 0
        while (out.remaining() >= 4) {
            val l = abs(out.getShort().toInt()).toLong()
            val r = abs(out.getShort().toInt()).toLong()
            if (idx >= frames / 4) {
                sumL += l
                sumR += r
            }
            idx++
        }
        return sumL to sumR
    }

    @Test
    fun mode16dFixedAngle_pansMidBandByAngleAndCounterRotationRunsCleanly() {
        val rightPanned = processTone(
            SpatialImager8dParams(
                orbitMode = SpatialOrbitMode.MODE_16D,
                midOrbitDepth = 1.0f,
                midOrbitSpeedHz = 0.0f,
                midOrbitAngleDeg = 90f,
                highOrbitSpeedHz = -0.25f
            )
        )
        val leftPanned = processTone(
            SpatialImager8dParams(
                orbitMode = SpatialOrbitMode.MODE_16D,
                midOrbitDepth = 1.0f,
                midOrbitSpeedHz = 0.0f,
                midOrbitAngleDeg = -90f,
                highOrbitSpeedHz = -0.25f
            )
        )
        assertTrue("Expected right > left at +90 deg: $rightPanned", rightPanned.second > rightPanned.first)
        assertTrue("Expected left > right at -90 deg: $leftPanned", leftPanned.first > leftPanned.second)
    }

    @Test
    fun mode5BandSplit_complementaryPeel_zeroDryCenterLeakOnStaticPannedBand() {
        val sampleRate = 48_000
        val frames = 9_600
        val params = SpatialImager8dParams(
            orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT,
            customBands = listOf(
                CustomSpatialBand(
                    minHz = 500f,
                    maxHz = 2000f,
                    rotateEnabled = false,
                    width = 1.0f,
                    depth = 1.0f,
                    speedHz = 0f,
                    angleDeg = 90f
                )
            )
        )

        val panned1k = processTone(params, freqHz = 1000.0, frames = frames, sampleRate = sampleRate)
        assertTrue(
            "Expected 500..2000 Hz tone panned hard Right with zero dry leak: $panned1k",
            panned1k.second > panned1k.first * 3
        )

        val centered120 = processTone(params, freqHz = 120.0, frames = frames, sampleRate = sampleRate)
        var inSum120 = 0L
        for (i in (frames / 4) until frames) {
            val s = (sin(2.0 * PI * 120.0 * i / sampleRate) * 14000.0).toInt()
            inSum120 += abs(s).toLong()
        }
        val imbalance = abs(centered120.first - centered120.second).toDouble() / maxOf(centered120.first, 1L)
        assertTrue(
            "Expected 120 Hz outside 500..2000 Hz to remain balanced centered (imbalance=$imbalance, $centered120)",
            imbalance < 0.08
        )
        assertTrue(
            "Expected 120 Hz amplitude > 80% of input (outL=${centered120.first}, in=$inSum120)",
            centered120.first > inSum120 * 0.80
        )
    }

    @Test
    fun mode5BandSplit_rotatingBand_movesSoundAcrossLeftAndRightEvenFromHardLeftInput() {
        val sampleRate = 48_000
        val totalFrames = 96_000
        val chunkFrames = 4_800
        val params = SpatialImager8dParams(
            orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT,
            customBands = listOf(
                CustomSpatialBand(
                    minHz = 300f,
                    maxHz = 3000f,
                    rotateEnabled = true,
                    width = 1.0f,
                    depth = 1.0f,
                    speedHz = 0.5f,
                    angleDeg = 0f
                )
            )
        )

        val service = AudioFxService().apply { imager8d = params }
        val processor = Multiband8d16dAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        var q1Left = 0L
        var q1Right = 0L
        var q3Left = 0L
        var q3Right = 0L

        var frameIdx = 0
        val buf = ByteBuffer.allocateDirect(chunkFrames * 4).order(ByteOrder.nativeOrder())
        while (frameIdx < totalFrames) {
            buf.clear()
            for (f in 0 until chunkFrames) {
                val s = (sin(2.0 * PI * 1000.0 * (frameIdx + f) / sampleRate) * 14000.0).toInt().toShort()
                buf.putShort(s)
                buf.putShort(0)
            }
            buf.flip()
            processor.queueInput(buf)
            val out = processor.getOutput().order(ByteOrder.nativeOrder())
            while (out.remaining() >= 4) {
                val l = abs(out.getShort().toInt()).toLong()
                val r = abs(out.getShort().toInt()).toLong()
                if (frameIdx in 21_600 until 26_400) {
                    q1Left += l
                    q1Right += r
                } else if (frameIdx in 69_600 until 74_400) {
                    q3Left += l
                    q3Right += r
                }
                frameIdx++
            }
        }

        assertTrue("Expected Q1 (t~0.5s) Right > Left from hard-Left input: L=$q1Left R=$q1Right", q1Right > q1Left)
        assertTrue("Expected Q3 (t~1.5s) Left > Right from hard-Left input: L=$q3Left R=$q3Right", q3Left > q3Right)
    }

    @Test
    fun mode5BandSplit_unityFlatReconstructionWhenAllBandsNeutral() {
        val sampleRate = 48_000
        val totalFrames = 28_800
        val warmupFrames = 14_400
        val params = SpatialImager8dParams(
            orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT,
            customBands = CustomSpatialBand.DEFAULT_5_BANDS.map {
                it.copy(rotateEnabled = false, width = 1.0f, depth = 0f, angleDeg = 0f)
            }
        )

        val service = AudioFxService().apply { imager8d = params }
        val processor = Multiband8d16dAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val buf = ByteBuffer.allocateDirect(totalFrames * 4).order(ByteOrder.nativeOrder())
        var inSqSum = 0.0
        for (i in 0 until totalFrames) {
            val t = i.toDouble() / sampleRate
            val mixed = ((sin(2.0 * PI * 90.0 * t) +
                sin(2.0 * PI * 700.0 * t) +
                sin(2.0 * PI * 4200.0 * t)) * 4000.0).toInt().toShort()
            buf.putShort(mixed)
            buf.putShort(mixed)
            if (i >= warmupFrames) {
                val d = mixed.toDouble()
                inSqSum += d * d
            }
        }
        buf.flip()
        processor.queueInput(buf)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())

        var outSqSumL = 0.0
        var outSqSumR = 0.0
        var idx = 0
        while (out.remaining() >= 4) {
            val l = out.getShort().toDouble()
            val r = out.getShort().toDouble()
            if (idx >= warmupFrames) {
                outSqSumL += l * l
                outSqSumR += r * r
            }
            idx++
        }

        val count = (totalFrames - warmupFrames).toDouble()
        val rmsIn = sqrt(inSqSum / count)
        val rmsOutL = sqrt(outSqSumL / count)
        val rmsOutR = sqrt(outSqSumR / count)
        val errL = abs(rmsOutL - rmsIn) / rmsIn
        val errR = abs(rmsOutR - rmsIn) / rmsIn
        assertTrue("Expected Left RMS within +-5% of input (errL=$errL, in=$rmsIn, outL=$rmsOutL)", errL <= 0.05)
        assertTrue("Expected Right RMS within +-5% of input (errR=$errR, in=$rmsIn, outR=$rmsOutR)", errR <= 0.05)
    }

    @Test
    fun mono1ChAndFloatEncoding_upmixesAndOrbitsCleanly() {
        val monoService = AudioFxService().apply {
            imager8d = SpatialImager8dParams(
                orbitMode = SpatialOrbitMode.MODE_16D,
                midOrbitAngleDeg = -90f,
                midOrbitSpeedHz = 0f,
                midOrbitDepth = 1f
            )
        }
        val monoProc = Multiband8d16dAudioProcessor(monoService)
        val monoOutFmt = monoProc.configure(AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))
        assertEquals(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT), monoOutFmt)
        monoProc.flush()

        val monoFrames = 9_600
        val monoBuf = ByteBuffer.allocateDirect(monoFrames * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until monoFrames) {
            val s = (sin(2.0 * PI * 1000.0 * i / 48_000.0) * 14000.0).toInt().toShort()
            monoBuf.putShort(s)
        }
        monoBuf.flip()
        monoProc.queueInput(monoBuf)
        val monoOut = monoProc.getOutput().order(ByteOrder.nativeOrder())
        var monoSumL = 0L
        var monoSumR = 0L
        var monoIdx = 0
        while (monoOut.remaining() >= 4) {
            val l = abs(monoOut.getShort().toInt()).toLong()
            val r = abs(monoOut.getShort().toInt()).toLong()
            if (monoIdx >= monoFrames / 4) {
                monoSumL += l
                monoSumR += r
            }
            monoIdx++
        }
        assertTrue("Expected mono 1ch upmixed and panned Left (L=$monoSumL R=$monoSumR)", monoSumL > monoSumR * 3)

        val floatSr = 96_000
        val floatTotalFrames = 192_000
        val floatChunkFrames = 9_600
        val floatService = AudioFxService().apply {
            imager8d = SpatialImager8dParams(
                orbitMode = SpatialOrbitMode.MODE_8D,
                orbitSpeedHz = 0.5f,
                orbitDepth = 1f
            )
        }
        val floatProc = Multiband8d16dAudioProcessor(floatService)
        val floatOutFmt = floatProc.configure(AudioProcessor.AudioFormat(floatSr, 2, C.ENCODING_PCM_FLOAT))
        assertEquals(AudioProcessor.AudioFormat(floatSr, 2, C.ENCODING_PCM_FLOAT), floatOutFmt)
        floatProc.flush()

        var q1Right = 0.0
        var q1Left = 0.0
        var q3Left = 0.0
        var q3Right = 0.0
        var frameIdx = 0
        val floatBuf = ByteBuffer.allocateDirect(floatChunkFrames * 8).order(ByteOrder.nativeOrder())
        while (frameIdx < floatTotalFrames) {
            floatBuf.clear()
            for (f in 0 until floatChunkFrames) {
                val s = (sin(2.0 * PI * 1000.0 * (frameIdx + f) / floatSr) * 0.5).toFloat()
                floatBuf.putFloat(s)
                floatBuf.putFloat(s)
            }
            floatBuf.flip()
            floatProc.queueInput(floatBuf)
            val out = floatProc.getOutput().order(ByteOrder.nativeOrder())
            while (out.remaining() >= 8) {
                val l = out.getFloat()
                val r = out.getFloat()
                assertTrue("Expected finite float L in [-1, 1], got $l", l.isFinite() && l in -1f..1f)
                assertTrue("Expected finite float R in [-1, 1], got $r", r.isFinite() && r in -1f..1f)
                if (frameIdx in 43_200 until 52_800) {
                    q1Left += abs(l)
                    q1Right += abs(r)
                } else if (frameIdx in 139_200 until 148_800) {
                    q3Left += abs(l)
                    q3Right += abs(r)
                }
                frameIdx++
            }
        }
        assertTrue("Expected float 8D Q1 Right > Left: L=$q1Left R=$q1Right", q1Right > q1Left)
        assertTrue("Expected float 8D Q3 Left > Right: L=$q3Left R=$q3Right", q3Left > q3Right)
    }

    @Test
    fun switchingToFixedZeroSpeed_resetsAccumulatedPhaseDeterministically() {
        val sampleRate = 48_000
        val service = AudioFxService().apply {
            imager8d = SpatialImager8dParams(
                orbitMode = SpatialOrbitMode.MODE_16D,
                midOrbitSpeedHz = 0.37f,
                midOrbitDepth = 1f,
                midOrbitAngleDeg = 0f
            )
        }
        val processor = Multiband8d16dAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val warmupFrames = 15_000
        val warmupBuf = ByteBuffer.allocateDirect(warmupFrames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until warmupFrames) {
            val s = (sin(2.0 * PI * 1000.0 * i / sampleRate) * 14000.0).toInt().toShort()
            warmupBuf.putShort(s)
            warmupBuf.putShort(s)
        }
        warmupBuf.flip()
        processor.queueInput(warmupBuf)
        processor.getOutput()

        service.imager8d = service.imager8d.copy(
            midOrbitSpeedHz = 0f,
            midOrbitAngleDeg = 90f,
            midOrbitDepth = 1f
        )

        val fixedFrames = 4_800
        val fixedBuf = ByteBuffer.allocateDirect(fixedFrames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until fixedFrames) {
            val s = (sin(2.0 * PI * 1000.0 * (warmupFrames + i) / sampleRate) * 14000.0).toInt().toShort()
            fixedBuf.putShort(s)
            fixedBuf.putShort(s)
        }
        fixedBuf.flip()
        processor.queueInput(fixedBuf)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())

        var sumL = 0L
        var sumR = 0L
        var idx = 0
        while (out.remaining() >= 4) {
            val l = abs(out.getShort().toInt()).toLong()
            val r = abs(out.getShort().toInt()).toLong()
            if (idx >= fixedFrames / 4) {
                sumL += l
                sumR += r
            }
            idx++
        }
        assertTrue("Expected phase reset to +90 deg Right (R=$sumR L=$sumL)", sumR > sumL * 3)
    }
}
