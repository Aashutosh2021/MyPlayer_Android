package com.myplayer.app.stems

import android.media.AudioFormat
import com.myplayer.app.stems.data.StemAudioDecoder
import com.myplayer.app.stems.engine.HtDemucsStft
import com.myplayer.app.stems.engine.OnnxStemSeparator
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

            val pcmFile = File(tempDir, "decoded_stereo.pcm")
            BufferedOutputStream(FileOutputStream(pcmFile), 64 * 1024).use { bos ->
                val bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until frameCountInt) {
                    bb.clear()
                    bb.putFloat(srcL[i])
                    bb.putFloat(srcR[i])
                    bos.write(bb.array())
                }
            }

            val outputDir = File(tempDir, "stems")
            val progressEvents = mutableListOf<Pair<Int, Int>>()
            val leftShares = floatArrayOf(0.15f, 0.25f, 0.20f, 0.40f)
            val rightShares = floatArrayOf(0.10f, 0.30f, 0.25f, 0.35f)

            val resultMap = runBlocking {
                OnnxStemSeparator.runStreamingOverlapAdd(
                    pcmFile = pcmFile,
                    totalFrames = totalFrames,
                    sampleRateHz = sampleRateHz,
                    chunkFrames = chunkFrames,
                    overlapFrames = overlapFrames,
                    outputDir = outputDir,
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

            val expectedSize = 44L + totalFrames * 4L
            val expectedDurationMs = totalFrames * 1000L / sampleRateHz
            val decodedLeftSum = FloatArray(frameCountInt)
            val decodedRightSum = FloatArray(frameCountInt)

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

                    val pcmBytes = ByteArray(frameCountInt * 4)
                    raf.readFully(pcmBytes)
                    val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until frameCountInt) {
                        decodedLeftSum[i] += bb.getShort() / 32767f
                        decodedRightSum[i] += bb.getShort() / 32767f
                    }
                }

                val (wavRate, wavDuration) = StemAudioDecoder.readWavDurationMs(wavFile)
                assertEquals(sampleRateHz, wavRate)
                assertEquals(expectedDurationMs, wavDuration)
            }

            var maxSumErrL = 0f
            var maxSumErrR = 0f
            for (i in 0 until frameCountInt) {
                maxSumErrL = max(maxSumErrL, abs(decodedLeftSum[i] - srcL[i]))
                maxSumErrR = max(maxSumErrR, abs(decodedRightSum[i] - srcR[i]))
            }
            assertTrue("Sum of 4 stems Left error $maxSumErrL exceeded 5e-4f", maxSumErrL < 5e-4f)
            assertTrue("Sum of 4 stems Right error $maxSumErrR exceeded 5e-4f", maxSumErrR < 5e-4f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun streamingStereoResampler_48kTo44k1_preservesPassbandAndSuppressesAliasing() {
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
                blockIn[i * 2] = (0.6 * sin(2.0 * PI * 1000.0 * n / srcRate)).toFloat()
                blockIn[i * 2 + 1] = (0.6 * sin(2.0 * PI * 23_000.0 * n / srcRate)).toFloat()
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

        val rmsL = sqrt(sumSqL / evalFrames).toFloat()
        val rmsR = sqrt(sumSqR / evalFrames).toFloat()

        assertTrue("Passband 1kHz RMS $rmsL should be > 0.38f", rmsL > 0.38f)
        assertTrue("Aliasing 23kHz RMS $rmsR should be heavily attenuated (< 0.05f)", rmsR < 0.05f)
        assertTrue("Right channel RMS ($rmsR) should be < 15% of Left RMS ($rmsL)", rmsR < rmsL * 0.15f)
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
}
