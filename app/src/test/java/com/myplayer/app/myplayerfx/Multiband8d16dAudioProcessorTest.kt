package com.myplayer.app.myplayerfx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.myplayerfx.audio.Multiband8d16dAudioProcessor
import com.myplayer.app.myplayerfx.audio.SpatialImager8dParams
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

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
}
