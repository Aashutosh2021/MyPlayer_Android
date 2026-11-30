package com.myplayer.app.playback.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.playback.BitPerfectUsbController
import java.nio.ByteBuffer

/**
 * Zero-loss PCM bit-depth packer for Android 14+ `MIXER_BEHAVIOR_BIT_PERFECT` USB DAC output.
 *
 * Many modern USB-C DACs (CS43131, ESS Sabre, AKM) only expose `MIXER_BEHAVIOR_BIT_PERFECT`
 * at 24-bit packed or 32-bit PCM, while Opus/AAC/MP3/CD decoders output 16-bit PCM.
 * Android's AudioFlinger silently falls back to the OS mixer if the `AudioTrack` encoding does
 * not exactly match `AudioMixerAttributes.format.encoding`.
 *
 * When a USB DAC negotiates 24-bit or 32-bit bit-perfect mode, this processor losslessly
 * zero-pads 16-bit PCM samples into the exact target encoding so `DefaultAudioSink` opens a
 * direct hardware `AudioTrack` bypassing the Android OS mixer. When bit-perfect is inactive
 * or encodings already match, it returns `AudioFormat.NOT_SET` (zero CPU overhead).
 */
@UnstableApi
class UsbBitPerfectFormatProcessor(
    private val bitPerfectUsbController: BitPerfectUsbController
) : BaseAudioProcessor() {

    private var targetEncoding: Int = C.ENCODING_INVALID

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val status = bitPerfectUsbController.status.value
        val desired = bitPerfectUsbController.activeMedia3PcmEncoding
        if (!status.connected || !status.bitPerfectActive || desired == C.ENCODING_INVALID) {
            targetEncoding = C.ENCODING_INVALID
            return AudioFormat.NOT_SET
        }
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            (desired == C.ENCODING_PCM_24BIT || desired == C.ENCODING_PCM_32BIT)
        ) {
            targetEncoding = desired
            return AudioFormat(
                inputAudioFormat.sampleRate,
                inputAudioFormat.channelCount,
                desired
            )
        }
        targetEncoding = C.ENCODING_INVALID
        return AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val sampleCount = remaining / 2
        when (targetEncoding) {
            C.ENCODING_PCM_24BIT -> {
                val out = replaceOutputBuffer(sampleCount * 3)
                for (i in 0 until sampleCount) {
                    val lo = inputBuffer.get()
                    val hi = inputBuffer.get()
                    out.put(0)
                    out.put(lo)
                    out.put(hi)
                }
                out.flip()
            }
            C.ENCODING_PCM_32BIT -> {
                val out = replaceOutputBuffer(sampleCount * 4)
                for (i in 0 until sampleCount) {
                    val lo = inputBuffer.get()
                    val hi = inputBuffer.get()
                    out.put(0)
                    out.put(0)
                    out.put(lo)
                    out.put(hi)
                }
                out.flip()
            }
            else -> {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
            }
        }
    }

    override fun onReset() {
        targetEncoding = C.ENCODING_INVALID
    }
}
