package com.myplayer.app.myplayerfx.audio

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.myplayerfx.AudioFxService
import com.myplayer.app.myplayerfx.stage.StageNative
import com.myplayer.app.myplayerfx.stage.StageParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** 3d sims: hands the song to the native room; a surround song changes the channel count, so the room only takes one over from the next song */
@UnstableApi
@Suppress("DEPRECATION")
class StageAudioProcessor(
    private val service: AudioFxService,
    private val context: Context? = null,
) : AudioProcessor {

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0
    private var handle = 0L

    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    // a direct copy of the input for the rare buffer that isn't direct, since the native side reads memory directly
    private var directCopy: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    private var pushed: StageParams? = null
    // true while the room only passes the song through, so it can be skipped without the native call
    private var idle = true

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return notSet()
        return when (inputAudioFormat.channelCount) {
            // defer loading libmyplayerstage until stage is actually turned on
            2 -> {
                pendingFormat = inputAudioFormat
                inputAudioFormat
            }
            in 3..8 -> if (!service.bitPerfectBypass && service.stage.enabled && StageNative.loaded) {
                context?.let { StageNative.ensureHrtfLoaded(it) }
                pendingFormat = inputAudioFormat
                AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
            } else notSet()
            else -> notSet()
        }
    }

    private fun notSet(): AudioProcessor.AudioFormat {
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        return AudioProcessor.AudioFormat.NOT_SET
    }

    override fun isActive(): Boolean = pendingFormat != AudioProcessor.AudioFormat.NOT_SET

    // skips both the buffer copy and native library load while stereo stage is switched off or bit-perfect bypass is active
    fun canBypass(): Boolean {
        if (service.bitPerfectBypass) {
            if (handle != 0L) release()
            return true
        }
        if (channels != 2) return false
        val enabled = service.stage.enabled
        if (idle && !enabled) {
            if (handle != 0L) release()
            return true
        }
        return enabled && !StageNative.loaded
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        if (channels == 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        if (service.bitPerfectBypass) {
            if (handle != 0L) release()
            passthroughOrDownmix(inputBuffer)
            return
        }
        val params = service.stage
        // skip allocating the c++ room engine (2-7 mb) while 3d stage is off and already settled dry
        if (channels == 2 && idle && !params.enabled) {
            if (handle != 0L) release()
            val out = replaceOutputBuffer(bytes)
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (handle == 0L) {
            if (!StageNative.loaded) {
                passthroughOrDownmix(inputBuffer)
                return
            }
            context?.let { StageNative.ensureHrtfLoaded(it) }
            handle = StageNative.create(sampleRate, channels)
            pushed = null
            if (handle == 0L) {
                passthroughOrDownmix(inputBuffer)
                return
            }
        }
        if (params !== pushed) {
            StageNative.setParams(handle, params.values)
            pushed = params
        }
        val frames = bytes / (2 * channels)
        val source = if (inputBuffer.isDirect) inputBuffer else copyToDirect(inputBuffer)
        val out = replaceOutputBuffer(frames * 4)
        idle = StageNative.process(handle, source, source.position(), out, frames)
        out.position(0)
        out.limit(frames * 4)
        inputBuffer.position(inputBuffer.limit())
        if (!idle) StageNative.levels(handle, service.stageLevels)
        else if (!params.enabled && channels == 2) release()
    }

    private fun passthroughOrDownmix(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (channels <= 2) {
            val out = replaceOutputBuffer(bytes)
            out.put(inputBuffer)
            out.flip()
            return
        }
        val frames = bytes / (2 * channels)
        val out = replaceOutputBuffer(frames * 4)
        for (f in 0 until frames) {
            val fl = inputBuffer.getShort().toFloat()
            val fr = inputBuffer.getShort().toFloat()
            var l = fl
            var r = fr
            when (channels) {
                3 -> {
                    val fc = inputBuffer.getShort().toFloat()
                    l += 0.707f * fc
                    r += 0.707f * fc
                }
                4 -> {
                    val bl = inputBuffer.getShort().toFloat()
                    val br = inputBuffer.getShort().toFloat()
                    l += 0.707f * bl
                    r += 0.707f * br
                }
                5 -> {
                    val fc = inputBuffer.getShort().toFloat()
                    val bl = inputBuffer.getShort().toFloat()
                    val br = inputBuffer.getShort().toFloat()
                    l += 0.707f * (fc + bl)
                    r += 0.707f * (fc + br)
                }
                6 -> {
                    val fc = inputBuffer.getShort().toFloat()
                    inputBuffer.getShort() // LFE
                    val bl = inputBuffer.getShort().toFloat()
                    val br = inputBuffer.getShort().toFloat()
                    l += 0.707f * (fc + bl)
                    r += 0.707f * (fc + br)
                }
                7 -> {
                    val fc = inputBuffer.getShort().toFloat()
                    inputBuffer.getShort() // LFE
                    val bc = inputBuffer.getShort().toFloat()
                    val sl = inputBuffer.getShort().toFloat()
                    val sr = inputBuffer.getShort().toFloat()
                    l += 0.707f * (fc + sl + 0.707f * bc)
                    r += 0.707f * (fc + sr + 0.707f * bc)
                }
                else -> {
                    val fc = inputBuffer.getShort().toFloat()
                    inputBuffer.getShort() // LFE
                    val bl = inputBuffer.getShort().toFloat()
                    val br = inputBuffer.getShort().toFloat()
                    val sl = inputBuffer.getShort().toFloat()
                    val sr = inputBuffer.getShort().toFloat()
                    for (c in 8 until channels) inputBuffer.getShort()
                    l += 0.707f * (fc + bl + sl)
                    r += 0.707f * (fc + br + sr)
                }
            }
            out.putShort(l.roundToInt().coerceIn(-32768, 32767).toShort())
            out.putShort(r.roundToInt().coerceIn(-32768, 32767).toShort())
        }
        if (inputBuffer.hasRemaining()) inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    private fun copyToDirect(input: ByteBuffer): ByteBuffer {
        val size = input.remaining()
        if (directCopy.capacity() < size) directCopy = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        directCopy.clear()
        directCopy.put(input.duplicate())
        directCopy.flip()
        return directCopy
    }

    private fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (buffer.capacity() < size) {
            buffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        } else {
            buffer.clear()
        }
        outputBuffer = buffer
        return buffer
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === EMPTY_BUFFER

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        val format = pendingFormat
        if (format == AudioProcessor.AudioFormat.NOT_SET) return
        if (format.sampleRate != sampleRate || format.channelCount != channels) {
            release()
            sampleRate = format.sampleRate
            channels = format.channelCount
        }
        // only spin up the native room engine when stage is enabled or decoding surround (and not in bit-perfect bypass)
        if (!service.bitPerfectBypass && (service.stage.enabled || channels > 2) && StageNative.loaded) {
            context?.let { StageNative.ensureHrtfLoaded(it) }
            if (handle == 0L) handle = StageNative.create(sampleRate, channels)
            else StageNative.clear(handle)
        } else if (handle != 0L) {
            release()
        }
        pushed = null
        idle = true
    }

    override fun reset() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        release()
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
    }

    private fun release() {
        if (handle != 0L) StageNative.destroy(handle)
        handle = 0L
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
    }
}
