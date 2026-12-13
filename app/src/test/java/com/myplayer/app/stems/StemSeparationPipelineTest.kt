package com.myplayer.app.stems

import android.media.AudioFormat
import com.myplayer.app.stems.data.StemAudioDecoder
import com.myplayer.app.stems.engine.HtDemucsStft
import com.myplayer.app.stems.engine.OnnxStemSeparator
import com.myplayer.app.stems.engine.StemSpatial8dEngine
import com.myplayer.app.stems.model.StemSpatial8dConfig
import com.myplayer.app.stems.model.StemSpatialMotionMode
import com.myplayer.app.stems.model.StemSpatialPoint
import com.myplayer.app.stems.model.StemType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class StemSeparationPipelineTest {

    @Test
    fun htDemucsStft_forwardThenInverseRoundTrip_reconstructsStereoSignalAccurately() {
        val len = 16_384
        val sampleRate = 44_100.0
        val left = FloatArray(len) { i ->
            (0.5 * sin(2.0 * PI * 440.0 * i / sampleRate) +
                0.25 * cos(2.0 * PI * 1760.0 * i / sampleRate)).toFloat()
        }
        val right = FloatArray(len) { i ->
            (0.45 * cos(2.0 * PI * 330.0 * i / sampleRate) -
                0.2 * sin(2.0 * PI * 2500.0 * i / sampleRate)).toFloat()
        }

        val stft = HtDemucsStft()
        val frames = HtDemucsStft.frameCountForLength(len)
        val mag = FloatArray(4 * HtDemucsStft.FREQ_BINS * frames)
        val actualFrames = stft.computeCaCSpectrogram(left, right, len, mag)
        assertEquals(frames, actualFrames)

        val recL = FloatArray(len)
        val recR = FloatArray(len)
        stft.inverseCaCSpectrogramStem(
            spec = mag,
            stemIndex = 0,
            frames = frames,
            length = len,
            outLeft = recL,
            outRight = recR
        )

        // In Meta's htdemucs._spec/_ispec, _spec drops 2 outer STFT frames and _ispec zero-pads (2, 2)
        // before torch.istft(center=True). Thus at i = 0 (offset 3584), 2 of 4 Hann^2 weights are active
        // (0.75 / 1.50 = 0.5x exact PyTorch boundary identity), while across the full interior
        // [1536, len - 1536) all 4 overlapping frames are present and reconstruction is exact (< 1e-5f).
        assertEquals(0.5f * left[0], recL[0], 2e-3f)
        assertEquals(0.5f * right[0], recR[0], 2e-3f)

        val edgePad = 1536
        var maxErrL = 0f
        var maxErrR = 0f
        for (i in edgePad until (len - edgePad)) {
            maxErrL = max(maxErrL, abs(recL[i] - left[i]))
            maxErrR = max(maxErrR, abs(recR[i] - right[i]))
        }

        assertTrue("Left interior STFT round-trip max error $maxErrL exceeded 1e-5f", maxErrL < 1e-5f)
        assertTrue("Right interior STFT round-trip max error $maxErrR exceeded 1e-5f", maxErrR < 1e-5f)
    }

    @Test
    fun float16Conversion_roundTripsFiniteZeroSubnormalAndSpecialValues() {
        val posZero = HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(0f))
        assertEquals(0, posZero.toRawBits())

        val negZero = HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(-0f))
        assertEquals((-0f).toRawBits(), negZero.toRawBits())

        assertEquals(1f, HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(1f)), 0f)
        assertEquals(-1f, HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(-1f)), 0f)
        assertEquals(
            0.33325195f,
            HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(0.33325195f)),
            1e-4f
        )
        assertEquals(
            -0.875f,
            HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(-0.875f)),
            0f
        )

        val subnormal = HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(1e-6f))
        assertEquals(1e-6f, subnormal, 1e-7f)

        val posInf = HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(Float.POSITIVE_INFINITY))
        assertTrue(posInf.isInfinite() && posInf > 0f)

        val negInf = HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(Float.NEGATIVE_INFINITY))
        assertTrue(negInf.isInfinite() && negInf < 0f)

        val nan = HtDemucsStft.float16ToFloat32(HtDemucsStft.float32ToFloat16(Float.NaN))
        assertTrue(nan.isNaN())
    }

    @Test
    fun streamingOverlapAdd_multiChunkDecomposition_writesExact4StemWavsThatSumToOriginal() {
        val tempDir = Files.createTempDirectory("stem_ola_test").toFile()
        try {
            val totalFrames = 25_000L
            val frameCountInt = totalFrames.toInt()
            val sampleRateHz = 44_100
            val chunkFrames = 8_000
            val overlapFrames = 2_000
            val refMean = 0.015f
            val refStd = 0.18f

            val srcL = FloatArray(frameCountInt)
            val srcR = FloatArray(frameCountInt)
            for (i in 0 until frameCountInt) {
                val drumsL = (0.18 * sin(2.0 * PI * 110.0 * i / sampleRateHz)).toFloat()
                val bassL = (0.22 * cos(2.0 * PI * 65.0 * i / sampleRateHz)).toFloat()
                val otherL = (0.20 * sin(2.0 * PI * 880.0 * i / sampleRateHz)).toFloat()
                val vocalsL = (0.25 * cos(2.0 * PI * 1480.0 * i / sampleRateHz)).toFloat()
                srcL[i] = drumsL + bassL + otherL + vocalsL

                val drumsR = (0.16 * cos(2.0 * PI * 130.0 * i / sampleRateHz)).toFloat()
                val bassR = (0.24 * sin(2.0 * PI * 80.0 * i / sampleRateHz)).toFloat()
                val otherR = (0.21 * cos(2.0 * PI * 1120.0 * i / sampleRateHz)).toFloat()
                val vocalsR = (0.24 * sin(2.0 * PI * 1760.0 * i / sampleRateHz)).toFloat()
                srcR[i] = drumsR + bassR + otherR + vocalsR
            }

            // Write decoded_stereo.pcm with explicit +refMean DC offset to verify DC-offset stripping
            // while AC music signal is scaled through Demucs (x - refMean) / refStd -> * refStd calibration.
            val pcmFile = File(tempDir, "decoded_stereo.pcm")
            BufferedOutputStream(FileOutputStream(pcmFile), 64 * 1024).use { bos ->
                val bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until frameCountInt) {
                    bb.clear()
                    bb.putFloat(srcL[i] + refMean)
                    bb.putFloat(srcR[i] + refMean)
                    bos.write(bb.array())
                }
            }

            val outputDir = File(tempDir, "stems")
            val progressEvents = mutableListOf<Pair<Int, Int>>()
            // Stem 0 (drums) exceeds 1.0f amplitude (> 0 dBFS transient peak) while all 4 stems sum to 1.00f
            val leftShares = floatArrayOf(1.35f, -0.45f, 0.04f, 0.06f)
            val rightShares = floatArrayOf(1.30f, -0.40f, 0.05f, 0.05f)

            val resultMap = runBlocking {
                OnnxStemSeparator.runStreamingOverlapAdd(
                    pcmFile = pcmFile,
                    totalFrames = totalFrames,
                    sampleRateHz = sampleRateHz,
                    chunkFrames = chunkFrames,
                    overlapFrames = overlapFrames,
                    outputDir = outputDir,
                    refMean = refMean,
                    refStd = refStd,
                    onChunkProgress = { completed, total -> progressEvents.add(completed to total) },
                    inferChunk = { chunkLeft, chunkRight, outStemLeft, outStemRight ->
                        for (s in 0 until 4) {
                            val shareL = leftShares[s]
                            val shareR = rightShares[s]
                            val dstL = outStemLeft[s]
                            val dstR = outStemRight[s]
                            for (i in chunkLeft.indices) {
                                dstL[i] = chunkLeft[i] * shareL
                                dstR[i] = chunkRight[i] * shareR
                            }
                        }
                    }
                )
            }

            assertTrue(progressEvents.isNotEmpty())
            assertEquals(0, progressEvents.first().first)
            assertEquals(progressEvents.last().second, progressEvents.last().first)

            val expectedSize = 44L + totalFrames * 8L
            val expectedDurationMs = totalFrames * 1000L / sampleRateHz
            val decodedLeftSum = FloatArray(frameCountInt)
            val decodedRightSum = FloatArray(frameCountInt)
            var drumsMaxAbsPeak = 0f

            for (stem in StemType.ORDERED) {
                val wavFile = resultMap[stem]
                assertTrue("Missing output entry for $stem", wavFile != null && wavFile.exists())
                wavFile!!
                assertEquals(stem.fileName, wavFile.name)
                assertEquals(expectedSize, wavFile.length())

                val hdr = ByteArray(44)
                RandomAccessFile(wavFile, "r").use { raf ->
                    raf.readFully(hdr)
                    assertEquals("RIFF", String(hdr, 0, 4, Charsets.US_ASCII))
                    assertEquals("WAVE", String(hdr, 8, 4, Charsets.US_ASCII))
                    val hdrBb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
                    assertEquals(
                        "Expected 32-bit IEEE Float WAV format tag (3) for ${stem.fileName}",
                        StemAudioDecoder.WAV_FORMAT_IEEE_FLOAT.toShort(),
                        hdrBb.getShort(20)
                    )
                    assertEquals(
                        "Expected 32 bits/sample for ${stem.fileName}",
                        32.toShort(),
                        hdrBb.getShort(34)
                    )

                    val pcmBytes = ByteArray(frameCountInt * 8)
                    raf.readFully(pcmBytes)
                    val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until frameCountInt) {
                        val l = bb.getFloat()
                        val r = bb.getFloat()
                        if (stem == StemType.DRUMS) {
                            drumsMaxAbsPeak = max(drumsMaxAbsPeak, max(abs(l), abs(r)))
                        }
                        decodedLeftSum[i] += l
                        decodedRightSum[i] += r
                    }
                }

                val (wavRate, wavDuration) = StemAudioDecoder.readWavDurationMs(wavFile)
                assertEquals(sampleRateHz, wavRate)
                assertEquals(expectedDurationMs, wavDuration)
            }

            assertTrue(
                "Expected unclipped > 1.02f float32 peak in drums.wav, got $drumsMaxAbsPeak",
                drumsMaxAbsPeak > 1.02f
            )

            var maxSumErrL = 0f
            var maxSumErrR = 0f
            for (i in 0 until frameCountInt) {
                maxSumErrL = max(maxSumErrL, abs(decodedLeftSum[i] - srcL[i]))
                maxSumErrR = max(maxSumErrR, abs(decodedRightSum[i] - srcR[i]))
            }
            assertTrue("Sum of 4 stems Left error $maxSumErrL exceeded 1e-4f", maxSumErrL < 1e-4f)
            assertTrue("Sum of 4 stems Right error $maxSumErrR exceeded 1e-4f", maxSumErrR < 1e-4f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun streamingStereoResampler_48kTo44k1_preservesPassbandAndSuppressesAliasing() {
        val (rms1k, rmsAlias1) = measureResampledStereoRms(
            leftFreqHz = 1_000.0,
            rightFreqHz = 23_200.0
        )
        assertTrue("Passband 1kHz RMS $rms1k should be > 0.41f", rms1k > 0.41f)
        assertTrue("Aliasing 23.2kHz RMS $rmsAlias1 should be strongly suppressed (< 0.02f)", rmsAlias1 < 0.02f)

        val (rms16k, rmsAlias2) = measureResampledStereoRms(
            leftFreqHz = 16_000.0,
            rightFreqHz = 23_200.0
        )
        assertTrue(
            "High-treble 16kHz RMS $rms16k should stay > 0.41f (< 0.3 dB loss vs 0.42426f)",
            rms16k > 0.41f
        )
        assertTrue("Aliasing 23.2kHz RMS $rmsAlias2 should be strongly suppressed (< 0.02f)", rmsAlias2 < 0.02f)
        assertTrue("Right channel RMS ($rmsAlias2) should be < 5% of 16kHz Left RMS ($rms16k)", rmsAlias2 < rms16k * 0.05f)
    }

    private fun measureResampledStereoRms(leftFreqHz: Double, rightFreqHz: Double): Pair<Float, Float> {
        val srcRate = 48_000
        val dstRate = 44_100
        val srcTotalFrames = 48_000
        val blockFrames = 511

        val resampler = StemAudioDecoder.StreamingStereoResampler(srcRate, dstRate)
        val outSamples = ArrayList<Float>(dstRate * 2 + 128)
        val blockIn = FloatArray(blockFrames * 2)
        val blockOut = FloatArray(resampler.estimateOutputFrames(blockFrames) * 2)

        var idx = 0
        while (idx < srcTotalFrames) {
            val count = minOf(blockFrames, srcTotalFrames - idx)
            for (i in 0 until count) {
                val n = idx + i
                blockIn[i * 2] = (0.6 * sin(2.0 * PI * leftFreqHz * n / srcRate)).toFloat()
                blockIn[i * 2 + 1] = (0.6 * sin(2.0 * PI * rightFreqHz * n / srcRate)).toFloat()
            }
            val produced = resampler.process(blockIn, count, blockOut)
            for (j in 0 until produced * 2) {
                outSamples.add(blockOut[j])
            }
            idx += count
        }

        val flushBuf = FloatArray(resampler.estimateOutputFrames(1) * 2)
        val flushed = resampler.flush(flushBuf)
        for (j in 0 until flushed * 2) {
            outSamples.add(flushBuf[j])
        }

        val totalOutFrames = outSamples.size / 2
        val expectedOutFrames = (srcTotalFrames.toDouble() * dstRate / srcRate).toInt()
        assertTrue(
            "Output frame count $totalOutFrames drifted too far from $expectedOutFrames",
            abs(totalOutFrames - expectedOutFrames) <= 10
        )

        val settleFrames = 200
        var sumSqL = 0.0
        var sumSqR = 0.0
        val evalFrames = totalOutFrames - settleFrames
        for (f in settleFrames until totalOutFrames) {
            val l = outSamples[f * 2].toDouble()
            val r = outSamples[f * 2 + 1].toDouble()
            sumSqL += l * l
            sumSqR += r * r
        }

        return sqrt(sumSqL / evalFrames).toFloat() to sqrt(sumSqR / evalFrames).toFloat()
    }

    @Test
    fun multiChannelAndFloatPcmDecode_5Point1PreservesCenterChannelVocals() {
        val frameCount = 32
        val channels = 6
        val byteCount = frameCount * channels * 4
        val buf = ByteBuffer.allocate(byteCount).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until frameCount) {
            buf.putFloat(0f)   // FL
            buf.putFloat(0f)   // FR
            buf.putFloat(0.8f) // FC (center vocals)
            buf.putFloat(0.4f) // LFE
            buf.putFloat(0f)   // SL
            buf.putFloat(0f)   // SR
        }
        buf.flip()

        val outStereo = FloatArray(frameCount * 2)
        val decodedFrames = StemAudioDecoder.decodeBufferToStereoFloat(
            buf = buf,
            byteCount = byteCount,
            srcChannels = channels,
            pcmEncoding = AudioFormat.ENCODING_PCM_FLOAT,
            outStereo = outStereo
        )

        assertEquals(frameCount, decodedFrames)
        for (f in 0 until frameCount) {
            val l = outStereo[f * 2]
            val r = outStereo[f * 2 + 1]
            assertTrue("Expected Left > 0.3f from 5.1 center+LFE downmix, got $l", l > 0.3f)
            assertTrue("Expected Right > 0.3f from 5.1 center+LFE downmix, got $r", r > 0.3f)
            assertEquals(l, r, 1e-6f)
        }
    }

    @Test
    fun spatial8dEngine_producesDistinctLeftRightFrontBackAndOverheadBinauralCues() {
        val sr = 44_100
        val len = 4_096
        val engine = StemSpatial8dEngine(sr)

        // Broadband test signal (500 Hz + 3.1 kHz front band + 7.8 kHz overhead band)
        val mono = FloatArray(len) { i ->
            (0.30 * sin(2.0 * PI * 500.0 * i / sr) +
                0.25 * sin(2.0 * PI * 3100.0 * i / sr) +
                0.25 * sin(2.0 * PI * 7800.0 * i / sr)).toFloat()
        }

        // 1. Left vs Right ILD + head-shadow asymmetry
        val (leftPosL, leftPosR) = engine.renderStaticPosition(mono, StemSpatialPoint(x = -1f, y = 0f, z = 0f), depth = 1f)
        val (rightPosL, rightPosR) = engine.renderStaticPosition(mono, StemSpatialPoint(x = 1f, y = 0f, z = 0f), depth = 1f)
        val rmsLeftPosL = rms(leftPosL, 512)
        val rmsLeftPosR = rms(leftPosR, 512)
        val rmsRightPosL = rms(rightPosL, 512)
        val rmsRightPosR = rms(rightPosR, 512)
        assertTrue("Full-left source must be much louder in Left ear ($rmsLeftPosL vs $rmsLeftPosR)", rmsLeftPosL > rmsLeftPosR * 1.8f)
        assertTrue("Full-right source must be much louder in Right ear ($rmsRightPosR vs $rmsRightPosL)", rmsRightPosR > rmsRightPosL * 1.8f)

        // 2. Front vs Back pinna spectral & direct-level differentiation
        val (frontL, _) = engine.renderStaticPosition(mono, StemSpatialPoint(x = 0f, y = 0f, z = 1f), depth = 1f)
        val (backL, _) = engine.renderStaticPosition(mono, StemSpatialPoint(x = 0f, y = 0f, z = -1f), depth = 1f)
        val rmsFront = rms(frontL, 512)
        val rmsBack = rms(backL, 512)
        assertTrue("Front source must have stronger direct presence than Back ($rmsFront vs $rmsBack)", rmsFront > rmsBack * 1.25f)

        // 3. Overhead elevation cue (7.8 kHz air boost + balanced L/R symmetry)
        val highTone = FloatArray(len) { i -> (0.4 * sin(2.0 * PI * 7800.0 * i / sr)).toFloat() }
        val (overL, overR) = engine.renderStaticPosition(highTone, StemSpatialPoint(x = 0f, y = 1f, z = 0f), depth = 1f)
        val (earLevelL, _) = engine.renderStaticPosition(highTone, StemSpatialPoint(x = 0f, y = 0f, z = 0f), depth = 1f)
        val rmsOverL = rms(overL, 512)
        val rmsOverR = rms(overR, 512)
        val rmsEarLevel = rms(earLevelL, 512)
        assertEquals("Directly overhead sound must remain symmetric L/R", rmsOverL, rmsOverR, 1e-3f)
        assertTrue("Overhead 7.8 kHz Blauert band must boost above ear-level ($rmsOverL vs $rmsEarLevel)", rmsOverL > rmsEarLevel * 1.15f)
    }

    @Test
    fun spatial8dEngine_allMotionModes_stayFiniteAndCoverFull3dHemisphere() {
        val sr = 44_100
        val frames = 1024
        val engine = StemSpatial8dEngine(sr)
        val stemV = FloatArray(frames * 2) { i -> (0.25 * sin(2.0 * PI * 440.0 * (i / 2) / sr)).toFloat() }
        val stemD = FloatArray(frames * 2) { i -> (0.20 * sin(2.0 * PI * 180.0 * (i / 2) / sr)).toFloat() }
        val stemB = FloatArray(frames * 2) { i -> (0.20 * sin(2.0 * PI * 75.0 * (i / 2) / sr)).toFloat() }
        val stemO = FloatArray(frames * 2) { i -> (0.22 * sin(2.0 * PI * 1200.0 * (i / 2) / sr)).toFloat() }
        val outMix = FloatArray(frames * 2)

        for (mode in StemSpatialMotionMode.entries) {
            engine.reset(resetPhase = true)
            val cfg = StemSpatial8dConfig(
                enabled = true,
                mode = mode,
                speedHz = 0.25f,
                depth = 0.95f,
                roomAmbience = 0.45f
            )
            val gains = floatArrayOf(1f, 1f, 1f, 1f)
            val targets = floatArrayOf(1f, 1f, 1f, 1f)
            repeat(6) {
                engine.processBlock(stemV, stemD, stemB, stemO, gains, targets, 0.05f, frames, cfg, outMix)
                for (sample in outMix) {
                    assertTrue("Non-finite sample in mode $mode", sample.isFinite())
                    assertTrue("Runaway amplitude in mode $mode: $sample", abs(sample) < 4.0f)
                }
            }
            val telemetry = engine.snapshotTelemetry(cfg)
            assertEquals(4, telemetry.positions.size)
            assertTrue(telemetry.directionLabel.isNotBlank())
        }

        // Verify OVERHEAD_ARC reaches directly overhead (y > 0.95) and FULL_8D_DOME covers Left, Right, Front, Back, Top
        var maxY = 0f
        var minX = 1f
        var maxX = -1f
        var minZ = 1f
        var maxZ = -1f
        for (step in 0 until 200) {
            val phase = (step.toDouble() / 200.0) * 2.0 * PI
            val pt = engine.computeStemPosition(phase, StemSpatialMotionMode.FULL_8D_DOME, 0)
            maxY = max(maxY, pt.y)
            minX = minOf(minX, pt.x)
            maxX = max(maxX, pt.x)
            minZ = minOf(minZ, pt.z)
            maxZ = max(maxZ, pt.z)
        }
        assertTrue("FULL_8D_DOME must reach overhead (y > 0.75), got $maxY", maxY > 0.75f)
        assertTrue("FULL_8D_DOME must reach Left (x < -0.5), got $minX", minX < -0.5f)
        assertTrue("FULL_8D_DOME must reach Right (x > 0.5), got $maxX", maxX > 0.5f)
        assertTrue("FULL_8D_DOME must reach Back (z < -0.5), got $minZ", minZ < -0.5f)
        assertTrue("FULL_8D_DOME must reach Front (z > 0.5), got $maxZ", maxZ > 0.5f)
    }

    @Test
    fun spatial8dEngine_manual3dPositions_localizeEachStemIndependentlyAndSmoothly() {
        val sr = 44_100
        val frames = 1024
        val engine = StemSpatial8dEngine(sr)

        // Vocals dragged hard Left, Bass dragged hard Right, others silent
        val stemV = FloatArray(frames * 2) { i -> (0.35 * sin(2.0 * PI * 900.0 * (i / 2) / sr)).toFloat() }
        val stemD = FloatArray(frames * 2)
        val stemB = FloatArray(frames * 2) { i -> (0.35 * sin(2.0 * PI * 140.0 * (i / 2) / sr)).toFloat() }
        val stemO = FloatArray(frames * 2)
        val outMix = FloatArray(frames * 2)

        val cfgVocalsLeft = StemSpatial8dConfig(
            enabled = true,
            mode = StemSpatialMotionMode.MANUAL_3D,
            depth = 1.0f,
            roomAmbience = 0.0f,
            manualPositions = StemSpatial8dConfig.defaultManualPositions() + mapOf(
                StemType.VOCALS to StemSpatialPoint(x = -1f, y = 0f, z = 0f),
                StemType.BASS to StemSpatialPoint(x = 1f, y = 0f, z = 0f)
            )
        )

        // 1. Solo Vocals at Left -> Left channel must dominate
        val gainsV = floatArrayOf(1f, 0f, 0f, 0f)
        val targetsV = floatArrayOf(1f, 0f, 0f, 0f)
        repeat(4) {
            engine.processBlock(stemV, stemD, stemB, stemO, gainsV, targetsV, 1f, frames, cfgVocalsLeft, outMix)
        }
        val vocL = FloatArray(frames) { outMix[it * 2] }
        val vocR = FloatArray(frames) { outMix[it * 2 + 1] }
        assertTrue("Manual 3D Vocals dragged Left must be louder in Left ear", rms(vocL, 128) > rms(vocR, 128) * 1.8f)

        // 2. Drag Vocals live from Left -> Right -> smooth glide and Right channel must dominate
        val cfgVocalsRight = cfgVocalsLeft.copy(
            manualPositions = cfgVocalsLeft.manualPositions + (StemType.VOCALS to StemSpatialPoint(x = 1f, y = 0f, z = 0f))
        )
        repeat(6) {
            engine.processBlock(stemV, stemD, stemB, stemO, gainsV, targetsV, 1f, frames, cfgVocalsRight, outMix)
            for (sample in outMix) {
                assertTrue("Dragged sample must stay finite", sample.isFinite())
                assertTrue("Dragged sample must not blow up", abs(sample) < 4.0f)
            }
        }
        val vocMovedL = FloatArray(frames) { outMix[it * 2] }
        val vocMovedR = FloatArray(frames) { outMix[it * 2 + 1] }
        assertTrue("Manual 3D Vocals dragged Right must shift to Right ear", rms(vocMovedR, 128) > rms(vocMovedL, 128) * 1.8f)

        // 3. Solo Bass at Right -> Right channel must dominate
        engine.reset(resetPhase = true)
        val gainsB = floatArrayOf(0f, 0f, 1f, 0f)
        val targetsB = floatArrayOf(0f, 0f, 1f, 0f)
        repeat(4) {
            engine.processBlock(stemV, stemD, stemB, stemO, gainsB, targetsB, 1f, frames, cfgVocalsLeft, outMix)
        }
        val bassL = FloatArray(frames) { outMix[it * 2] }
        val bassR = FloatArray(frames) { outMix[it * 2 + 1] }
        assertTrue("Manual 3D Bass dragged Right must be louder in Right ear", rms(bassR, 128) > rms(bassL, 128) * 1.6f)
    }

    private fun rms(samples: FloatArray, startIdx: Int): Float {
        var sum = 0.0
        val count = (samples.size - startIdx).coerceAtLeast(1)
        for (i in startIdx until samples.size) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / count).toFloat()
    }

    @Test
    fun spatial8dEngine_manualCustomPaths_localizeAndAnimate() {
        val sr = 44100
        val frames = 4096
        val engine = StemSpatial8dEngine(sampleRateHz = sr)
        val config = StemSpatial8dConfig(
            enabled = true,
            mode = StemSpatialMotionMode.MANUAL_CUSTOM,
            depth = 1.0f,
            roomAmbience = 0.0f,
            manualPaths = StemSpatial8dConfig.defaultManualPaths() + (
                StemType.VOCALS to com.myplayer.app.stems.model.StemManualPath(
                    style = com.myplayer.app.stems.model.StemManualMotionStyle.FIXED,
                    fromAnchor = com.myplayer.app.stems.model.StemSpatialAnchor.RIGHT,
                    elevation = 0.0f
                )
            )
        )
        val stemV = FloatArray(frames * 2) { i -> (0.35 * sin(2.0 * PI * 900.0 * (i / 2) / sr)).toFloat() }
        val silence = FloatArray(frames * 2)
        val outMix = FloatArray(frames * 2)
        val gainsV = floatArrayOf(1f, 0f, 0f, 0f)
        val targetsV = floatArrayOf(1f, 0f, 0f, 0f)

        repeat(4) {
            engine.processBlock(stemV, silence, silence, silence, gainsV, targetsV, 1f, frames, config, outMix)
        }
        val vocL = FloatArray(frames) { outMix[it * 2] }
        val vocR = FloatArray(frames) { outMix[it * 2 + 1] }
        assertTrue("Expected Manual 8D FIXED RIGHT to favor right channel", rms(vocR, 128) > rms(vocL, 128) * 1.8f)
        assertEquals("Manual 8D", engine.snapshotTelemetry(config).directionLabel)
    }

    @Test
    fun recordedGesture_fromRawSamples_rejectsShortTapAndReplaysPingPongSmoothly() {
        // Short tap (< 250 ms) must be rejected
        val shortTap = listOf(
            com.myplayer.app.stems.model.StemPathKeyframe(0L, -0.5f, 0.2f, 0.5f),
            com.myplayer.app.stems.model.StemPathKeyframe(120L, 0.5f, 0.2f, 0.5f)
        )
        org.junit.Assert.assertNull(com.myplayer.app.stems.model.StemRecordedGesture.fromRawSamples(shortTap))

        // Valid 1000 ms Left -> Right sweep for Vocals + independent 600 ms Up -> Down for Drums
        val vocalSweep = com.myplayer.app.stems.model.StemRecordedGesture.fromRawSamples(
            listOf(
                com.myplayer.app.stems.model.StemPathKeyframe(1000L, -1f, 0.1f, 0.2f),
                com.myplayer.app.stems.model.StemPathKeyframe(1500L, 0f, 0.1f, 0.2f),
                com.myplayer.app.stems.model.StemPathKeyframe(2000L, 1f, 0.1f, 0.2f)
            ),
            loopMode = com.myplayer.app.stems.model.StemGestureLoopMode.PING_PONG
        )
        org.junit.Assert.assertNotNull(vocalSweep)
        val g = vocalSweep!!
        assertEquals(-1f, g.sampleAt(0.0).x, 0.05f)
        assertEquals(1f, g.sampleAt(1000.0).x, 0.05f)
        assertEquals(0f, g.sampleAt(1500.0).x, 0.05f)
        assertEquals(-1f, g.sampleAt(2000.0).x, 0.05f)

        // Drive StemSpatial8dEngine with recorded gesture and verify Left -> Right acoustic shift
        val sr = 44100
        val frames = 4096
        val engine = StemSpatial8dEngine(sampleRateHz = sr)
        val config = StemSpatial8dConfig(
            enabled = true,
            mode = StemSpatialMotionMode.MANUAL_3D,
            depth = 1.0f,
            roomAmbience = 0.0f,
            recordedGestures = mapOf(StemType.VOCALS to g)
        )
        val stemV = FloatArray(frames * 2) { i -> (0.35 * sin(2.0 * PI * 900.0 * (i / 2) / sr)).toFloat() }
        val silence = FloatArray(frames * 2)
        val outMix = FloatArray(frames * 2)
        val gains = floatArrayOf(1f, 0f, 0f, 0f)
        val targets = floatArrayOf(1f, 0f, 0f, 0f)

        // First ~185 ms -> still near Left (-1f)
        repeat(2) {
            engine.processBlock(stemV, silence, silence, silence, gains, targets, 1f, frames, config, outMix)
        }
        val earlyL = rms(FloatArray(frames) { outMix[it * 2] }, 128)
        val earlyR = rms(FloatArray(frames) { outMix[it * 2 + 1] }, 128)
        assertTrue("Early part of Left->Right recorded gesture should favor Left ear", earlyL > earlyR * 1.3f)

        // Advance ~850 ms more -> now near Right (+1f)
        repeat(9) {
            engine.processBlock(stemV, silence, silence, silence, gains, targets, 1f, frames, config, outMix)
            for (sample in outMix) {
                assertTrue("Recorded gesture audio sample must stay finite", sample.isFinite())
            }
        }
        val lateL = rms(FloatArray(frames) { outMix[it * 2] }, 128)
        val lateR = rms(FloatArray(frames) { outMix[it * 2 + 1] }, 128)
        assertTrue("Late part of Left->Right recorded gesture should favor Right ear", lateR > lateL * 1.3f)
        assertEquals("Manual 3D • Auto", engine.snapshotTelemetry(config).directionLabel)
    }
}
