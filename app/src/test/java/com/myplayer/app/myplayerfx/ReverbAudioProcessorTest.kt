package com.myplayer.app.myplayerfx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.myplayerfx.audio.ReverbAudioProcessor
import com.myplayer.app.myplayerfx.audio.ReverbParams
import com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@UnstableApi
class ReverbAudioProcessorTest {

    private fun makeBurstAndSilencePcm(
        sampleRate: Int = 48000,
        burstFrames: Int = 4800,
        silenceFrames: Int = 9600
    ): Pair<ShortArray, ShortArray> {
        val burst = ShortArray(burstFrames * 2)
        for (i in 0 until burstFrames) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).toInt().toShort()
            burst[i * 2] = s
            burst[i * 2 + 1] = s
        }
        val silence = ShortArray(silenceFrames * 2)
        return burst to silence
    }

    private fun processShorts(processor: ReverbAudioProcessor, input: ShortArray): ShortArray {
        val buf = ByteBuffer.allocateDirect(input.size * 2).order(ByteOrder.nativeOrder())
        for (s in input) buf.putShort(s)
        buf.flip()
        processor.queueInput(buf)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())
        val result = ShortArray(out.remaining() / 2)
        for (i in result.indices) {
            result[i] = out.getShort()
        }
        return result
    }

    private fun maxAbs(samples: ShortArray): Int {
        var m = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > m) m = a
        }
        return m
    }

    @Test
    fun configureAndFlush_activatesStereoPcm16() {
        val service = AudioFxService()
        val processor = ReverbAudioProcessor(service)
        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)

        val configured = processor.configure(format)
        assertEquals(format, configured)
        processor.flush()
        assertTrue(processor.isActive())
    }

    @Test
    fun reverbDisabled_outputsDryPcmIdentically() {
        val service = AudioFxService().apply {
            reverb = ReverbParams(enabled = false)
        }
        val processor = ReverbAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val (burst, silence) = makeBurstAndSilencePcm()
        val outBurst = processShorts(processor, burst)
        val outSilence = processShorts(processor, silence)

        assertArrayEquals(burst, outBurst)
        assertArrayEquals(silence, outSilence)
    }

    @Test
    fun reverbEnabled_roomAndHallPresets_produceDecayingTailInTrailingSilence() {
        val presets = listOf(
            // Room preset
            ReverbParams(
                enabled = true, mix = 0.50f, roomSize = 0.55f, damping = 0.45f,
                wet = 0.60f, dry = 1.00f, width = 1.00f, preDelayMs = 12f, lowCutHz = 180f
            ),
            // Hall preset
            ReverbParams(
                enabled = true, mix = 0.50f, roomSize = 0.78f, damping = 0.35f,
                wet = 0.60f, dry = 1.00f, width = 1.00f, preDelayMs = 25f, lowCutHz = 150f
            )
        )

        for (preset in presets) {
            val service = AudioFxService().apply { reverb = preset }
            val processor = ReverbAudioProcessor(service)
            processor.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
            processor.flush()

            val (burst, silence) = makeBurstAndSilencePcm()
            val outBurst = processShorts(processor, burst)
            val outTailFirst = processShorts(processor, silence)
            val outTailLater = processShorts(processor, silence)

            assertFalse("Wet burst should differ from dry input", burst.contentEquals(outBurst))
            val firstPeak = maxAbs(outTailFirst)
            val laterPeak = maxAbs(outTailLater)
            assertTrue("Trailing silence must contain non-zero reverb tail (peak=$firstPeak)", firstPeak > 50)
            assertTrue(
                "Reverb tail should decay over time (firstPeak=$firstPeak, laterPeak=$laterPeak)",
                laterPeak < firstPeak
            )
        }
    }

    @Test
    fun bitPerfectBypass_bypassesToDryAndResumesWhenDisabled() {
        val service = AudioFxService().apply {
            reverb = ReverbParams(enabled = true)
            bitPerfectBypass = true
        }
        val processor = ReverbAudioProcessor(service)
        processor.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val (burst, silence) = makeBurstAndSilencePcm()
        assertArrayEquals(burst, processShorts(processor, burst))
        assertArrayEquals(silence, processShorts(processor, silence))

        service.bitPerfectBypass = false
        val outBurst = processShorts(processor, burst)
        val outTail = processShorts(processor, silence)
        assertFalse("Reverb should resume once bitPerfectBypass is cleared", burst.contentEquals(outBurst))
        assertTrue("Reverb tail should appear once bitPerfectBypass is cleared", maxAbs(outTail) > 50)
    }

    @Test
    fun dspBridge_attachAndPushFx_propagatesReverbEnabled() {
        val service = AudioFxService()
        val prevEnabled = MyPlayerAudioFxDspBridge.reverbEnabled
        try {
            MyPlayerAudioFxDspBridge.reverbEnabled = true
            MyPlayerAudioFxDspBridge.attach(service)
            MyPlayerAudioFxDspBridge.pushFx()
            assertTrue(service.reverb.enabled)
        } finally {
            MyPlayerAudioFxDspBridge.reverbEnabled = prevEnabled
            MyPlayerAudioFxDspBridge.pushFx()
        }
    }
}
