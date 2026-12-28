package com.myplayer.app.playback.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.data.preferences.ClarityPreset
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
@Singleton
class LastWaveDspAudioProcessor @Inject constructor() : BaseAudioProcessor() {

    @Volatile private var clarityPreset: ClarityPreset = ClarityPreset.OFF
    @Volatile private var trueDolbyEnabled: Boolean = false
    @Volatile private var spatialWidth: Float = 0.45f
    @Volatile var isDualBudActive: Boolean = false // DualBud safety flag!
    @Volatile private var bitPerfectBypass: Boolean = false

    private val childDeckProcessors = CopyOnWriteArrayList<LastWaveDspAudioProcessor>()

    /**
     * Creates an isolated per-player [LastWaveDspAudioProcessor] with identical Clarity High-Shelf
     * Biquad & True-Dolby Spatial Widening settings so crossfade decks never drop quality or share filter state.
     */
    fun createDeckProcessor(): LastWaveDspAudioProcessor {
        val child = LastWaveDspAudioProcessor().also {
            it.isDualBudActive = this.isDualBudActive
            it.bitPerfectBypass = this.bitPerfectBypass
            it.updateDspConfig(this.clarityPreset, this.trueDolbyEnabled, this.spatialWidth)
        }
        childDeckProcessors.add(child)
        return child
    }

    fun releaseDeckProcessor(deckProcessor: LastWaveDspAudioProcessor?) {
        if (deckProcessor != null) {
            childDeckProcessors.remove(deckProcessor)
        }
    }

    // Biquad High-Shelf Filter state (Left & Right channels)
    private var x1L = 0f; private var x2L = 0f; private var y1L = 0f; private var y2L = 0f
    private var x1R = 0f; private var x2R = 0f; private var y1R = 0f; private var y2R = 0f
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f

    fun updateDspConfig(preset: ClarityPreset, dolby: Boolean, width: Float) {
        this.clarityPreset = preset
        this.trueDolbyEnabled = dolby
        this.spatialWidth = width.coerceIn(0f, 1f)
        if (inputAudioFormat.sampleRate > 0) {
            calculateHighShelfCoeffs(inputAudioFormat.sampleRate, 3800f, preset.highShelfGainDb)
        }
        for (child in childDeckProcessors) {
            child.isDualBudActive = this.isDualBudActive
            child.bitPerfectBypass = this.bitPerfectBypass
            child.updateDspConfig(preset, dolby, width)
        }
    }

    fun setBitPerfectBypass(enabled: Boolean) {
        this.bitPerfectBypass = enabled
        for (child in childDeckProcessors) {
            child.bitPerfectBypass = enabled
        }
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioFormat.NOT_SET
        }
        calculateHighShelfCoeffs(inputAudioFormat.sampleRate, 3800f, clarityPreset.highShelfGainDb)
        return inputAudioFormat
    }

    private fun calculateHighShelfCoeffs(sampleRate: Int, freq: Float, gainDb: Float) {
        updateBiquadCoefficients(sampleRate, freq, gainDb)
    }

    private fun updateBiquadCoefficients(sampleRate: Int, freq: Float, gainDb: Float) {
        if (gainDb == 0f) {
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
            return
        }
        val safeFreq = if (sampleRate > 0) minOf(3800f, sampleRate * 0.45f) else freq
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = (2.0 * Math.PI * safeFreq / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val alpha = sin(w0) / 2f * sqrt(2f)

        val a0 = (a + 1f) - (a - 1f) * cosW0 + 2f * sqrt(a) * alpha
        b0 = (a * ((a + 1f) + (a - 1f) * cosW0 + 2f * sqrt(a) * alpha)) / a0
        b1 = (-2f * a * ((a - 1f) + (a + 1f) * cosW0)) / a0
        b2 = (a * ((a + 1f) + (a - 1f) * cosW0 - 2f * sqrt(a) * alpha)) / a0
        a1 = (2f * ((a - 1f) - (a + 1f) * cosW0)) / a0
        a2 = ((a + 1f) - (a - 1f) * cosW0 - 2f * sqrt(a) * alpha) / a0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val bypassDsp = bitPerfectBypass || (clarityPreset == ClarityPreset.OFF && !trueDolbyEnabled)

        if (bypassDsp) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val clarityActive = clarityPreset != ClarityPreset.OFF
        val dolbyActive = trueDolbyEnabled && !isDualBudActive
        val sideGain = 0.5f * (1f + spatialWidth * 0.85f)
        val cB0 = b0; val cB1 = b1; val cB2 = b2; val cA1 = a1; val cA2 = a2
        var lx1 = x1L; var lx2 = x2L; var ly1 = y1L; var ly2 = y2L
        var rx1 = x1R; var rx2 = x2R; var ry1 = y1R; var ry2 = y2R
        val inv32768 = 1f / 32768f

        while (inputBuffer.remaining() >= 4) {
            var left = inputBuffer.short * inv32768
            var right = inputBuffer.short * inv32768

            // 1. Apply Clarity High-Shelf Biquad Filter
            if (clarityActive) {
                var outL = cB0 * left + cB1 * lx1 + cB2 * lx2 - cA1 * ly1 - cA2 * ly2
                var outR = cB0 * right + cB1 * rx1 + cB2 * rx2 - cA1 * ry1 - cA2 * ry2

                if (!outL.isFinite() || !outR.isFinite()) {
                    lx1 = 0f; lx2 = 0f; ly1 = 0f; ly2 = 0f
                    rx1 = 0f; rx2 = 0f; ry1 = 0f; ry2 = 0f
                    outL = 0f
                    outR = 0f
                } else {
                    lx2 = lx1; lx1 = left; ly2 = ly1; ly1 = outL
                    rx2 = rx1; rx1 = right; ry2 = ry1; ry1 = outR
                }
                left = outL
                right = outR
            }

            // 2. Apply True-Dolby Mid-Side Spatial Widening (Bypassed if DualBud Mode is ON)
            if (dolbyActive) {
                val mid = (left + right) * 0.5f
                val side = (left - right) * sideGain
                left = mid + side
                right = mid - side
            }

            if (!left.isFinite()) left = 0f
            if (!right.isFinite()) right = 0f

            // Soft-clipping limiter to prevent digital distortion
            val clampedL = (left.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            val clampedR = (right.coerceIn(-1f, 1f) * 32767f).toInt().toShort()

            outputBuffer.putShort(clampedL)
            outputBuffer.putShort(clampedR)
        }
        x1L = lx1; x2L = lx2; y1L = ly1; y2L = ly2
        x1R = rx1; x2R = rx2; y1R = ry1; y2R = ry2
        if (inputBuffer.hasRemaining()) inputBuffer.position(inputBuffer.limit())
        outputBuffer.flip()
    }
}
