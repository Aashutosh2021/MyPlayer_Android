package com.myplayer.app.playback.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.playback.AudioOutputRouterManager
import com.myplayer.app.playback.BitPerfectUsbController
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-Resolution USB DAC Format & Sample-Rate Matcher (up to 384 kHz / 16-, 24-, 32-bit PCM).
 *
 * Guarantees ExoPlayer's `AudioTrack` matches the exact `(sampleRate, encoding)` negotiated via
 * Android 14+ `AudioManager.setPreferredMixerAttributes(MIXER_BEHAVIOR_BIT_PERFECT)` without
 * degrading audio quality:
 * 1. Exact `(sampleRate, encoding)` matches pass through untouched (`AudioFormat.NOT_SET`).
 * 2. Same-rate integer upscaling (`16 -> 24`, `16 -> 32`, `24 -> 32`) uses exact bit shifting
 *    with zero float round-trip distortion; LE/BE conversions copy samples losslessly.
 * 3. Narrowing conversions (`24 -> 16`, `32 -> 16`, `32 -> 24`, `FLOAT -> 16/24`) apply inline
 *    TPDF dither (`r1 - r2` over 1 LSB) before rounding.
 * 4. Sample-rate mismatches use a 16-tap Kaiser-windowed sinc FIR resampler (`beta = 6.0`,
 *    anti-aliasing cutoff scaled by `min(1.0, outRate / inRate) * 0.92` when downsampling)
 *    backed by a 16-frame circular per-channel history buffer for glitch-free buffer boundaries.
 */
@UnstableApi
class UsbBitPerfectFormatProcessor(
    private val bitPerfectUsbController: BitPerfectUsbController
) : BaseAudioProcessor() {

    private var inRate: Int = 0
    private var outRate: Int = 0
    private var inEncoding: Int = C.ENCODING_INVALID
    private var outEncoding: Int = C.ENCODING_INVALID
    private var channelCount: Int = 2

    private var resamplerStep: Double = 1.0
    private var resamplerCutoff: Double = 1.0
    private var phase: Double = 0.0
    private var histWriteIdx: Int = 0
    private var primedFrames: Int = 0

    // Circular history of 16 frames * up to 8 channels; zero per-sample allocations.
    private var history: DoubleArray = DoubleArray(HISTORY_FRAMES * MAX_CHANNELS)
    private val tapWeights: DoubleArray = DoubleArray(HISTORY_FRAMES)
    // Precomputed polyphase Kaiser-sinc filter bank (256 phases x 16 taps = ~32 KB) so 96/192 kHz
    // upsampling does ZERO per-sample sin()/sqrt()/besselI0() calls on the real-time audio thread.
    private var polyphaseTable: DoubleArray = DoubleArray(0)
    private var polyphaseCutoff: Double = -1.0

    // Fast inline xorshift32 state for TPDF dither (must remain non-zero).
    private var rngState: Int = 0x13579BDF

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (!isSupportedInputEncoding(inputAudioFormat.encoding) ||
            inputAudioFormat.channelCount !in 1..MAX_CHANNELS ||
            inputAudioFormat.sampleRate <= 0
        ) {
            resetInternal()
            return AudioFormat.NOT_SET
        }

        val status = bitPerfectUsbController.status.value
        val maxRateHz = maxOf(BitPerfectUsbController.MAX_USB_DAC_SAMPLE_RATE_HZ, MAX_SUPPORTED_RATE_HZ)
        val phoneRateHz = bitPerfectUsbController.resolveSafePhoneOutputSampleRateHz(inputAudioFormat.sampleRate)

        val (effectiveOutRate, effectiveOutEnc) = if (status.connected && status.bitPerfectActive) {
            val desiredEnc = bitPerfectUsbController.activeMedia3PcmEncoding
            val desiredRate = bitPerfectUsbController.activeTargetSampleRateHz.coerceIn(0, maxRateHz)
            val outEnc = when (desiredEnc) {
                C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT -> desiredEnc
                else -> defaultLittleEndianOutputEncoding(inputAudioFormat.encoding)
            }
            val outRate = if (desiredRate > 0) {
                desiredRate
            } else {
                inputAudioFormat.sampleRate.coerceAtMost(maxRateHz)
            }
            outRate to outEnc
        } else if (phoneRateHz > 0 && !AudioOutputRouterManager.isSplitBluetoothPinActive) {
            phoneRateHz.coerceIn(8_000, maxRateHz) to defaultLittleEndianOutputEncoding(inputAudioFormat.encoding)
        } else {
            resetInternal()
            return AudioFormat.NOT_SET
        }

        if (effectiveOutEnc == inputAudioFormat.encoding && effectiveOutRate == inputAudioFormat.sampleRate) {
            resetInternal()
            return AudioFormat.NOT_SET
        }

        inRate = inputAudioFormat.sampleRate
        outRate = effectiveOutRate
        inEncoding = inputAudioFormat.encoding
        outEncoding = effectiveOutEnc
        channelCount = inputAudioFormat.channelCount

        val requiredHistory = HISTORY_FRAMES * channelCount
        if (history.size < requiredHistory) {
            history = DoubleArray(requiredHistory)
        }
        clearResamplerState()
        resamplerStep = inRate.toDouble() / outRate.toDouble()
        resamplerCutoff = if (outRate < inRate) {
            (outRate.toDouble() / inRate.toDouble()).coerceAtMost(1.0) * DOWNSAMPLE_CUTOFF_SCALE
        } else {
            1.0
        }
        if (inRate != outRate) {
            ensurePolyphaseTable(resamplerCutoff)
        }

        return AudioFormat(outRate, channelCount, outEncoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (inRate <= 0 || outRate <= 0) return
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val inBytesPerSample = bytesPerSample(inEncoding)
        val outBytesPerSample = bytesPerSample(outEncoding)
        val inFrameBytes = inBytesPerSample * channelCount
        val inFrames = remaining / inFrameBytes
        if (inFrames <= 0) return

        if (inRate == outRate) {
            processSameRate(inputBuffer, inFrames, outBytesPerSample)
            return
        }

        val maxOutFrames = ceil(inFrames.toDouble() / resamplerStep).toInt() + 2
        val out = replaceOutputBuffer(maxOutFrames * channelCount * outBytesPerSample)
        val chCount = channelCount
        val inEnc = inEncoding
        val outEnc = outEncoding

        for (f in 0 until inFrames) {
            val writeBase = histWriteIdx * chCount
            for (ch in 0 until chCount) {
                history[writeBase + ch] = readNormalizedDouble(inputBuffer, inEnc)
            }
            histWriteIdx = (histWriteIdx + 1) and HISTORY_MASK
            primedFrames++

            if (primedFrames > HALF_TAPS) {
                emitInterpolatedFramesForCurrentCenter(out, chCount, outEnc)
            }
        }

        out.flip()
    }

    override fun onQueueEndOfStream() {
        if (inRate <= 0 || outRate <= 0 || inRate == outRate || primedFrames <= 0) return
        val chCount = channelCount
        val outBytesPerSample = bytesPerSample(outEncoding)
        val maxTailOutFrames = ceil(HALF_TAPS.toDouble() / resamplerStep).toInt() + 2
        val out = replaceOutputBuffer(maxTailOutFrames * chCount * outBytesPerSample)

        // Push 8 zero frames to flush the causal 8-frame group delay of the 16-tap FIR kernel.
        for (i in 0 until HALF_TAPS) {
            val writeBase = histWriteIdx * chCount
            for (ch in 0 until chCount) {
                history[writeBase + ch] = 0.0
            }
            histWriteIdx = (histWriteIdx + 1) and HISTORY_MASK
            primedFrames++

            if (primedFrames > HALF_TAPS) {
                emitInterpolatedFramesForCurrentCenter(out, chCount, outEncoding)
            }
        }

        clearResamplerState()
        out.flip()
    }

    override fun onFlush() {
        clearResamplerState()
    }

    override fun onReset() {
        resetInternal()
    }

    private fun resetInternal() {
        inRate = 0
        outRate = 0
        inEncoding = C.ENCODING_INVALID
        outEncoding = C.ENCODING_INVALID
        channelCount = 2
        resamplerStep = 1.0
        resamplerCutoff = 1.0
        clearResamplerState()
    }

    private fun clearResamplerState() {
        phase = 0.0
        histWriteIdx = 0
        primedFrames = 0
        history.fill(0.0)
    }

    private fun ensurePolyphaseTable(cutoff: Double) {
        if (polyphaseTable.size == (POLYPHASE_PHASES + 1) * HISTORY_FRAMES && abs(polyphaseCutoff - cutoff) < 1e-9) {
            return
        }
        val table = DoubleArray((POLYPHASE_PHASES + 1) * HISTORY_FRAMES)
        for (p in 0..POLYPHASE_PHASES) {
            val frac = p.toDouble() / POLYPHASE_PHASES.toDouble()
            computeKaiserSincTaps(frac, cutoff)
            val base = p * HISTORY_FRAMES
            for (t in 0 until HISTORY_FRAMES) {
                table[base + t] = tapWeights[t]
            }
        }
        polyphaseTable = table
        polyphaseCutoff = cutoff
    }

    private fun emitInterpolatedFramesForCurrentCenter(
        out: ByteBuffer,
        chCount: Int,
        outEnc: Int
    ) {
        // After writing frame n and advancing histWriteIdx, frame (n - 8) sits at (histWriteIdx - 9).
        val centerFrameIdx = (histWriteIdx - HALF_TAPS - 1 + HISTORY_FRAMES) and HISTORY_MASK
        val table = polyphaseTable
        val step = resamplerStep

        while (phase < 1.0) {
            val scaled = phase * POLYPHASE_PHASES
            val idx0 = scaled.toInt().coerceIn(0, POLYPHASE_PHASES - 1)
            val alpha = scaled - idx0
            val base0 = idx0 * HISTORY_FRAMES
            val base1 = base0 + HISTORY_FRAMES

            for (ch in 0 until chCount) {
                var acc = 0.0
                for (t in 0 until HISTORY_FRAMES) {
                    val slot = (centerFrameIdx + (t - 7) + HISTORY_FRAMES) and HISTORY_MASK
                    val w0 = table[base0 + t]
                    val w = w0 + (table[base1 + t] - w0) * alpha
                    acc += history[slot * chCount + ch] * w
                }
                writeDoubleWithDither(out, outEnc, acc)
            }
            phase += step
        }
        phase -= 1.0
    }

    private fun computeKaiserSincTaps(frac: Double, cutoff: Double) {
        var weightSum = 0.0
        for (t in 0 until HISTORY_FRAMES) {
            val x = (t - 7).toDouble() - frac
            val ratio = x / HALF_TAPS_DOUBLE
            val argSq = 1.0 - ratio * ratio
            val window = if (argSq > 0.0) {
                besselI0(KAISER_BETA * sqrt(argSq)) * INV_I0_BETA
            } else {
                INV_I0_BETA
            }
            val u = PI * cutoff * x
            val sincVal = if (abs(u) < 1e-12) 1.0 else sin(u) / u
            val w = cutoff * sincVal * window
            tapWeights[t] = w
            weightSum += w
        }
        if (weightSum > 1e-12) {
            val invSum = 1.0 / weightSum
            for (t in 0 until HISTORY_FRAMES) {
                tapWeights[t] *= invSum
            }
        }
    }

    private fun processSameRate(
        inputBuffer: ByteBuffer,
        inFrames: Int,
        outBytesPerSample: Int
    ) {
        val totalSamples = inFrames * channelCount
        val out = replaceOutputBuffer(totalSamples * outBytesPerSample)
        val inEnc = inEncoding
        val outEnc = outEncoding

        when {
            inEnc == C.ENCODING_PCM_16BIT && outEnc == C.ENCODING_PCM_24BIT -> {
                for (i in 0 until totalSamples) writePcm24Le(out, readPcm16Le(inputBuffer) shl 8)
            }
            inEnc == C.ENCODING_PCM_16BIT && outEnc == C.ENCODING_PCM_32BIT -> {
                for (i in 0 until totalSamples) writePcm32Le(out, readPcm16Le(inputBuffer) shl 16)
            }
            inEnc == C.ENCODING_PCM_16BIT && outEnc == C.ENCODING_PCM_16BIT -> {
                for (i in 0 until totalSamples) writePcm16Le(out, readPcm16Le(inputBuffer))
            }

            (inEnc == C.ENCODING_PCM_24BIT || inEnc == C.ENCODING_PCM_24BIT_BIG_ENDIAN) &&
                outEnc == C.ENCODING_PCM_32BIT -> {
                val bigEndian = inEnc == C.ENCODING_PCM_24BIT_BIG_ENDIAN
                for (i in 0 until totalSamples) {
                    val s24 = if (bigEndian) readPcm24Be(inputBuffer) else readPcm24Le(inputBuffer)
                    writePcm32Le(out, s24 shl 8)
                }
            }
            (inEnc == C.ENCODING_PCM_24BIT || inEnc == C.ENCODING_PCM_24BIT_BIG_ENDIAN) &&
                outEnc == C.ENCODING_PCM_24BIT -> {
                val bigEndian = inEnc == C.ENCODING_PCM_24BIT_BIG_ENDIAN
                for (i in 0 until totalSamples) {
                    val s24 = if (bigEndian) readPcm24Be(inputBuffer) else readPcm24Le(inputBuffer)
                    writePcm24Le(out, s24)
                }
            }
            (inEnc == C.ENCODING_PCM_24BIT || inEnc == C.ENCODING_PCM_24BIT_BIG_ENDIAN) &&
                outEnc == C.ENCODING_PCM_16BIT -> {
                val bigEndian = inEnc == C.ENCODING_PCM_24BIT_BIG_ENDIAN
                for (i in 0 until totalSamples) {
                    val s24 = if (bigEndian) readPcm24Be(inputBuffer) else readPcm24Le(inputBuffer)
                    val s16 = Math.round(s24.toDouble() / 256.0 + nextTpdfLsb())
                        .coerceIn(-32768L, 32767L).toInt()
                    writePcm16Le(out, s16)
                }
            }

            (inEnc == C.ENCODING_PCM_32BIT || inEnc == C.ENCODING_PCM_32BIT_BIG_ENDIAN) &&
                outEnc == C.ENCODING_PCM_32BIT -> {
                val bigEndian = inEnc == C.ENCODING_PCM_32BIT_BIG_ENDIAN
                for (i in 0 until totalSamples) {
                    val s32 = if (bigEndian) readPcm32Be(inputBuffer) else readPcm32Le(inputBuffer)
                    writePcm32Le(out, s32)
                }
            }
            (inEnc == C.ENCODING_PCM_32BIT || inEnc == C.ENCODING_PCM_32BIT_BIG_ENDIAN) &&
                outEnc == C.ENCODING_PCM_24BIT -> {
                val bigEndian = inEnc == C.ENCODING_PCM_32BIT_BIG_ENDIAN
                for (i in 0 until totalSamples) {
                    val s32 = if (bigEndian) readPcm32Be(inputBuffer) else readPcm32Le(inputBuffer)
                    val s24 = Math.round(s32.toDouble() / 256.0 + nextTpdfLsb())
                        .coerceIn(-8388608L, 8388607L).toInt()
                    writePcm24Le(out, s24)
                }
            }
            (inEnc == C.ENCODING_PCM_32BIT || inEnc == C.ENCODING_PCM_32BIT_BIG_ENDIAN) &&
                outEnc == C.ENCODING_PCM_16BIT -> {
                val bigEndian = inEnc == C.ENCODING_PCM_32BIT_BIG_ENDIAN
                for (i in 0 until totalSamples) {
                    val s32 = if (bigEndian) readPcm32Be(inputBuffer) else readPcm32Le(inputBuffer)
                    val s16 = Math.round(s32.toDouble() / 65536.0 + nextTpdfLsb())
                        .coerceIn(-32768L, 32767L).toInt()
                    writePcm16Le(out, s16)
                }
            }

            inEnc == C.ENCODING_PCM_FLOAT -> {
                for (i in 0 until totalSamples) {
                    val f = readPcmFloatLe(inputBuffer)
                    if (outEnc == C.ENCODING_PCM_32BIT) {
                        val s32 = Math.round(f.toDouble() * PCM_32_SCALE)
                            .coerceIn(-2147483648L, 2147483647L).toInt()
                        writePcm32Le(out, s32)
                    } else {
                        writeDoubleWithDither(out, outEnc, f.toDouble())
                    }
                }
            }
        }

        out.flip()
    }

    private fun isSupportedInputEncoding(encoding: Int): Boolean = when (encoding) {
        C.ENCODING_PCM_16BIT,
        C.ENCODING_PCM_24BIT,
        C.ENCODING_PCM_24BIT_BIG_ENDIAN,
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_32BIT_BIG_ENDIAN,
        C.ENCODING_PCM_FLOAT -> true
        else -> false
    }

    private fun defaultLittleEndianOutputEncoding(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_16BIT -> C.ENCODING_PCM_16BIT
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> C.ENCODING_PCM_24BIT
        else -> C.ENCODING_PCM_32BIT
    }

    private fun bytesPerSample(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
        else -> 2
    }

    private fun readPcm16Le(buf: ByteBuffer): Int {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt()
        return (b1 shl 8) or b0
    }

    private fun readPcm24Le(buf: ByteBuffer): Int {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt()
        return (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun readPcm24Be(buf: ByteBuffer): Int {
        val b2 = buf.get().toInt()
        val b1 = buf.get().toInt() and 0xFF
        val b0 = buf.get().toInt() and 0xFF
        return (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun readPcm32Le(buf: ByteBuffer): Int {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() and 0xFF
        val b3 = buf.get().toInt()
        return (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun readPcm32Be(buf: ByteBuffer): Int {
        val b3 = buf.get().toInt()
        val b2 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b0 = buf.get().toInt() and 0xFF
        return (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun readPcmFloatLe(buf: ByteBuffer): Float {
        val f = Float.fromBits(readPcm32Le(buf))
        return if (f.isNaN()) 0f else f
    }

    private fun readNormalizedDouble(buf: ByteBuffer, encoding: Int): Double = when (encoding) {
        C.ENCODING_PCM_16BIT -> readPcm16Le(buf).toDouble() / PCM_16_SCALE
        C.ENCODING_PCM_24BIT -> readPcm24Le(buf).toDouble() / PCM_24_SCALE
        C.ENCODING_PCM_24BIT_BIG_ENDIAN -> readPcm24Be(buf).toDouble() / PCM_24_SCALE
        C.ENCODING_PCM_32BIT -> readPcm32Le(buf).toDouble() / PCM_32_SCALE
        C.ENCODING_PCM_32BIT_BIG_ENDIAN -> readPcm32Be(buf).toDouble() / PCM_32_SCALE
        C.ENCODING_PCM_FLOAT -> readPcmFloatLe(buf).toDouble()
        else -> 0.0
    }

    private fun writeDoubleWithDither(out: ByteBuffer, encoding: Int, sample: Double) {
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val s16 = Math.round(sample * PCM_16_SCALE + nextTpdfLsb())
                    .coerceIn(-32768L, 32767L).toInt()
                writePcm16Le(out, s16)
            }
            C.ENCODING_PCM_24BIT -> {
                val s24 = Math.round(sample * PCM_24_SCALE + nextTpdfLsb())
                    .coerceIn(-8388608L, 8388607L).toInt()
                writePcm24Le(out, s24)
            }
            C.ENCODING_PCM_32BIT -> {
                val s32 = Math.round(sample * PCM_32_SCALE + nextTpdfLsb())
                    .coerceIn(-2147483648L, 2147483647L).toInt()
                writePcm32Le(out, s32)
            }
        }
    }

    private fun writePcm16Le(out: ByteBuffer, s16: Int) {
        out.put((s16 and 0xFF).toByte())
        out.put(((s16 ushr 8) and 0xFF).toByte())
    }

    private fun writePcm24Le(out: ByteBuffer, s24: Int) {
        out.put((s24 and 0xFF).toByte())
        out.put(((s24 ushr 8) and 0xFF).toByte())
        out.put(((s24 ushr 16) and 0xFF).toByte())
    }

    private fun writePcm32Le(out: ByteBuffer, s32: Int) {
        out.put((s32 and 0xFF).toByte())
        out.put(((s32 ushr 8) and 0xFF).toByte())
        out.put(((s32 ushr 16) and 0xFF).toByte())
        out.put(((s32 ushr 24) and 0xFF).toByte())
    }

    private fun nextUniform01(): Double {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return (x.toLong() and 0xFFFFFFFFL).toDouble() * INV_2_POW_32
    }

    private fun nextTpdfLsb(): Double = nextUniform01() - nextUniform01()

    private companion object {
        private const val MAX_SUPPORTED_RATE_HZ = 384_000
        private const val MAX_CHANNELS = 8
        private const val HISTORY_FRAMES = 16
        private const val HISTORY_MASK = HISTORY_FRAMES - 1
        private const val HALF_TAPS = 8
        private const val HALF_TAPS_DOUBLE = 8.0
        private const val POLYPHASE_PHASES = 256
        private const val KAISER_BETA = 6.0
        private const val DOWNSAMPLE_CUTOFF_SCALE = 0.92
        private const val PCM_16_SCALE = 32768.0
        private const val PCM_24_SCALE = 8388608.0
        private const val PCM_32_SCALE = 2147483648.0
        private const val INV_2_POW_32 = 1.0 / 4294967296.0

        private val INV_I0_BETA = 1.0 / besselI0(KAISER_BETA)

        private fun besselI0(x: Double): Double {
            val ax = abs(x)
            val y = (ax * 0.5) * (ax * 0.5)
            var sum = 1.0
            var term = 1.0
            var k = 1
            while (k <= 32) {
                term *= y / (k * k).toDouble()
                sum += term
                if (term <= sum * 1e-15) break
                k++
            }
            return sum
        }
    }
}
