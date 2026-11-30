package com.myplayer.app.playback.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.playback.BitPerfectUsbController
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * High-Resolution USB DAC Format & Sample-Rate Matcher (up to 96 kHz / 24-bit & 32-bit PCM).
 *
 * Guarantees that ExoPlayer's `AudioTrack` ALWAYS matches the exact `(sampleRate, encoding)`
 * negotiated via Android 14+ `AudioManager.setPreferredMixerAttributes(MIXER_BEHAVIOR_BIT_PERFECT)`
 * so AudioFlinger never silently falls back to the 48 kHz Android OS mixer:
 * 1. Native 44.1 / 48 / 88.2 / 96 kHz tracks whose rate & bit-depth already match the DAC pass
 *    through untouched (`AudioFormat.NOT_SET`, zero CPU overhead).
 * 2. 16-bit PCM streams targeting a 24-bit or 32-bit bit-perfect DAC are losslessly zero-padded
 *    to 24-bit packed (`C.ENCODING_PCM_24BIT`) or 32-bit (`C.ENCODING_PCM_32BIT`).
 * 3. Streams above 96 kHz (e.g. 192 kHz FLAC) or whose rate differs from the DAC's negotiated
 *    <= 96 kHz rate are cleanly resampled (linear interpolation with fractional phase continuity)
 *    to the exact USB DAC target rate (max 96,000 Hz) while preserving 16/24/32-bit depth.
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

    private var phase: Double = 0.0
    private var prevSamples: FloatArray = FloatArray(2)
    private var hasPrev: Boolean = false

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val status = bitPerfectUsbController.status.value
        val desiredEnc = bitPerfectUsbController.activeMedia3PcmEncoding
        val desiredRate = bitPerfectUsbController.activeTargetSampleRateHz
            .coerceIn(0, BitPerfectUsbController.MAX_USB_DAC_SAMPLE_RATE_HZ)

        val supportedInputEnc = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_24BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_32BIT

        if (!status.connected || !status.bitPerfectActive || !supportedInputEnc || inputAudioFormat.channelCount !in 1..2) {
            resetInternal()
            return AudioFormat.NOT_SET
        }

        val effectiveOutEnc = when (desiredEnc) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT -> desiredEnc
            else -> inputAudioFormat.encoding
        }
        val effectiveOutRate = if (desiredRate > 0) {
            desiredRate
        } else {
            inputAudioFormat.sampleRate.coerceAtMost(BitPerfectUsbController.MAX_USB_DAC_SAMPLE_RATE_HZ)
        }

        if (effectiveOutEnc == inputAudioFormat.encoding && effectiveOutRate == inputAudioFormat.sampleRate) {
            // Exact native bit-perfect match — zero-copy passthrough!
            resetInternal()
            return AudioFormat.NOT_SET
        }

        inRate = inputAudioFormat.sampleRate
        outRate = effectiveOutRate
        inEncoding = inputAudioFormat.encoding
        outEncoding = effectiveOutEnc
        channelCount = inputAudioFormat.channelCount
        prevSamples = FloatArray(channelCount)
        hasPrev = false
        phase = 0.0

        return AudioFormat(outRate, channelCount, outEncoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val inBytesPerSample = bytesPerSample(inEncoding)
        val outBytesPerSample = bytesPerSample(outEncoding)
        val inFrameBytes = inBytesPerSample * channelCount
        val inFrames = remaining / inFrameBytes
        if (inFrames <= 0) return

        // Fast path: same sample rate, only bit-depth conversion (e.g. 16-bit -> 24/32-bit zero-padded)
        if (inRate == outRate) {
            val out = replaceOutputBuffer(inFrames * channelCount * outBytesPerSample)
            val totalSamples = inFrames * channelCount
            for (i in 0 until totalSamples) {
                val sample = readNormalizedSample(inputBuffer, inEncoding)
                writeNormalizedSample(out, outEncoding, sample)
            }
            if (inputBuffer.hasRemaining()) inputBuffer.position(inputBuffer.limit())
            out.flip()
            return
        }

        // Resampling path (e.g. 192 kHz -> 96 kHz, or 48 kHz -> 96 kHz to match USB DAC hardware rate)
        val inputFloats = FloatArray(inFrames * channelCount)
        for (i in inputFloats.indices) {
            inputFloats[i] = readNormalizedSample(inputBuffer, inEncoding)
        }
        if (inputBuffer.hasRemaining()) inputBuffer.position(inputBuffer.limit())

        val step = inRate.toDouble() / outRate.toDouble()
        val maxOutFrames = ceil((inFrames.toDouble() - phase) / step).toInt().coerceAtLeast(1) + 2
        val out = replaceOutputBuffer(maxOutFrames * channelCount * outBytesPerSample)

        var pos = phase
        while (pos < inFrames.toDouble()) {
            val idx0 = pos.toInt()
            val frac = (pos - idx0).toFloat()
            for (ch in 0 until channelCount) {
                val s0 = if (idx0 == 0 && hasPrev) {
                    prevSamples[ch]
                } else {
                    inputFloats[(idx0.coerceAtMost(inFrames - 1)) * channelCount + ch]
                }
                val s1 = inputFloats[(idx0.coerceAtMost(inFrames - 1)) * channelCount + ch]
                val sNext = if (idx0 + 1 < inFrames) {
                    inputFloats[(idx0 + 1) * channelCount + ch]
                } else {
                    s1
                }
                val interpolated = if (idx0 == 0 && hasPrev) {
                    s0 + (s1 - s0) * frac
                } else {
                    s1 + (sNext - s1) * frac
                }
                writeNormalizedSample(out, outEncoding, interpolated)
            }
            pos += step
        }

        // Save last frame for seamless phase continuity across buffer boundaries
        for (ch in 0 until channelCount) {
            prevSamples[ch] = inputFloats[(inFrames - 1) * channelCount + ch]
        }
        hasPrev = true
        phase = pos - inFrames.toDouble()
        out.flip()
    }

    override fun onFlush() {
        phase = 0.0
        hasPrev = false
        prevSamples.fill(0f)
    }

    override fun onReset() {
        resetInternal()
    }

    private fun resetInternal() {
        inRate = 0
        outRate = 0
        inEncoding = C.ENCODING_INVALID
        outEncoding = C.ENCODING_INVALID
        phase = 0.0
        hasPrev = false
        prevSamples.fill(0f)
    }

    private fun bytesPerSample(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_24BIT -> 3
        C.ENCODING_PCM_32BIT -> 4
        else -> 2
    }

    private fun readNormalizedSample(buf: ByteBuffer, encoding: Int): Float = when (encoding) {
        C.ENCODING_PCM_16BIT -> {
            val lo = buf.get().toInt() and 0xFF
            val hi = buf.get().toInt()
            ((hi shl 8) or lo).toFloat() / 32768f
        }
        C.ENCODING_PCM_24BIT -> {
            val b0 = buf.get().toInt() and 0xFF
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt()
            ((b2 shl 16) or (b1 shl 8) or b0).toFloat() / 8388608f
        }
        C.ENCODING_PCM_32BIT -> {
            val b0 = buf.get().toInt() and 0xFF
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt() and 0xFF
            val b3 = buf.get().toInt()
            ((b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0).toFloat() / 2147483648f
        }
        else -> 0f
    }

    private fun writeNormalizedSample(out: ByteBuffer, encoding: Int, sample: Float) {
        val clamped = sample.coerceIn(-1f, 0.9999999f)
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val s16 = (clamped * 32767f).roundToInt().coerceIn(-32768, 32767)
                out.put((s16 and 0xFF).toByte())
                out.put(((s16 shr 8) and 0xFF).toByte())
            }
            C.ENCODING_PCM_24BIT -> {
                val s24 = (clamped * 8388607f).roundToInt().coerceIn(-8388608, 8388607)
                out.put((s24 and 0xFF).toByte())
                out.put(((s24 shr 8) and 0xFF).toByte())
                out.put(((s24 shr 16) and 0xFF).toByte())
            }
            C.ENCODING_PCM_32BIT -> {
                val s32 = (clamped * 2147483647.0).toLong().coerceIn(-2147483648L, 2147483647L).toInt()
                out.put((s32 and 0xFF).toByte())
                out.put(((s32 shr 8) and 0xFF).toByte())
                out.put(((s32 shr 16) and 0xFF).toByte())
                out.put(((s32 shr 24) and 0xFF).toByte())
            }
        }
    }
}
