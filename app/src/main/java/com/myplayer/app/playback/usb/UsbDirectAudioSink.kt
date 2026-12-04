package com.myplayer.app.playback.usb

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.myplayer.app.playback.ActiveNativeTransport
import com.myplayer.app.playback.BitPerfectUsbController
import com.myplayer.app.playback.UsbOutputTier
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Synchronous multi-tier USB DAC & Direct Audio `AudioSink`:
 * - Intercepts `configure()` BEFORE Android `AudioTrack` opens so:
 *   1) Tier 1 (`USB_DIRECT` usbdevfs) & Tier 2 (`AAUDIO_EXCLUSIVE`) claim exclusive hardware access
 *      and stream bit-exact integer PCM via [PassPcm].
 *   2) Tier 3 (`BIT_PERFECT_MIXER` API 34+) synchronously programs `AudioManager.setPreferredMixerAttributes`
 *      for exact sample rate/channels/bit-depth BEFORE [DefaultAudioSink] configures `AudioTrack`.
 *   3) Any Tier 1/2 open or runtime write failure seamlessly closes the native stream and falls back
 *      to [delegate] (`DefaultAudioSink`) with zero silence.
 */
@OptIn(UnstableApi::class)
class UsbDirectAudioSink(
    delegate: AudioSink,
    private val controller: BitPerfectUsbController,
    private val hapticsAnalyzer: com.myplayer.app.playback.haptics.MusicHapticsAnalyzer? = null,
) : ForwardingAudioSink(delegate) {

    companion object {
        private const val TAG = "UsbDirectAudioSink"
    }

    private var listener: AudioSink.Listener? = null
    @Volatile
    private var sourceFormat: Format? = null
    private var configuredFormat: Format? = null
    private var sourceBits: Int = 16

    private var nativeTransport: ActiveNativeTransport? = null
    private var nativePlaying: Boolean = false
    private var playing: Boolean = false
    private var muted: Boolean = false
    private var startUs: Long = C.TIME_UNSET
    private var writtenFrames: Long = 0L
    private var queuedFrames: Long = 0L
    private var draining: Boolean = false
    private var pendingOut: ByteBuffer? = null
    private var pendingSource: ByteBuffer? = null
    private var scratch: ByteBuffer? = null
    private var nativeResampler: com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor? = null
    private var nativeResamplerActive: Boolean = false
    private var nativeResamplerOutEncoding: Int = C.ENCODING_INVALID

    private var currentVolume: Float = 1f
    private var savedSkipSilence: Boolean = false
    private var lastAnalyzedBuffer: ByteBuffer? = null
    private var lastAnalyzedPos: Int = -1

    fun setSourceFormat(format: Format?) {
        sourceFormat = format
    }

    override fun setListener(listener: AudioSink.Listener) {
        this.listener = listener
        super.setListener(listener)
    }

    override fun supportsFormat(format: Format): Boolean =
        getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun getFormatSupport(format: Format): Int {
        if ((controller.isBitPerfectRequested() || controller.isInternalDirectEnabled) &&
            format.pcmEncoding in PassPcm.Encodings &&
            format.channelCount in 1..8
        ) {
            return AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        }
        return super.getFormatSupport(format)
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        val bits = PassPcm.sourceBits(inputFormat.pcmEncoding, sourceFormat)
        sourceBits = bits
        configuredFormat = inputFormat
        pendingOut = null
        pendingSource = null
        draining = false

        val desiredNativeRate = controller.resolveTargetSampleRateHz(inputFormat.sampleRate)
        val canStayOpen = nativeTransport?.let { t ->
            t.sampleRate == desiredNativeRate &&
                t.sourceChannels == inputFormat.channelCount &&
                t.wireBits >= bits &&
                ((controller.isUsbExclusiveEnabled && t.tier == UsbOutputTier.USB_DIRECT) ||
                    (!controller.isUsbExclusiveEnabled && (controller.isInternalDirectEnabled || controller.isBitPerfectRequested()) &&
                        t.tier == UsbOutputTier.AAUDIO_EXCLUSIVE))
        } == true

        if (!canStayOpen) {
            closeNativeTransport(waitHandback = false)
            if ((controller.isUsbExclusiveEnabled || controller.isInternalDirectEnabled) &&
                inputFormat.pcmEncoding in PassPcm.Encodings &&
                inputFormat.channelCount in 1..8
            ) {
                nativeTransport = controller.openNativeTransportIfEligible(
                    sampleRate = desiredNativeRate,
                    channels = inputFormat.channelCount,
                    sourceBits = bits,
                )
            }
        }

        val activeNative = nativeTransport
        if (activeNative != null) {
            if (activeNative.sampleRate != inputFormat.sampleRate) {
                val resampler = nativeResampler ?: com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor(controller).also {
                    nativeResampler = it
                }
                val procIn = androidx.media3.common.audio.AudioProcessor.AudioFormat(
                    inputFormat.sampleRate,
                    inputFormat.channelCount,
                    inputFormat.pcmEncoding,
                )
                val procOut = resampler.configure(procIn)
                resampler.flush()
                nativeResamplerActive = procOut != androidx.media3.common.audio.AudioProcessor.AudioFormat.NOT_SET &&
                    procOut.sampleRate == activeNative.sampleRate
                nativeResamplerOutEncoding = if (nativeResamplerActive) procOut.encoding else C.ENCODING_INVALID
            } else {
                nativeResampler?.reset()
                nativeResamplerActive = false
                nativeResamplerOutEncoding = C.ENCODING_INVALID
            }
            return
        }
        nativeResampler?.reset()
        nativeResamplerActive = false
        nativeResamplerOutEncoding = C.ENCODING_INVALID

        // Wait briefly for kernel snd-usb-audio rebind if a previous Direct USB stream just released.
        controller.waitForUsbHandbackIfNeeded()

        // Synchronous Android 14+ MIXER_BEHAVIOR_BIT_PERFECT negotiation BEFORE AudioTrack creation.
        controller.prepareMixerForConfigure(
            sampleRateHz = inputFormat.sampleRate,
            channelCount = inputFormat.channelCount,
            media3PcmEncoding = inputFormat.pcmEncoding,
            sourceBits = bits,
        )
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val transport = nativeTransport
        if (transport == null) {
            if (hapticsAnalyzer != null && buffer.hasRemaining()) {
                val pos = buffer.position()
                if (lastAnalyzedBuffer !== buffer || lastAnalyzedPos != pos) {
                    lastAnalyzedBuffer = buffer
                    lastAnalyzedPos = pos
                    hapticsAnalyzer.analyze(
                        buffer = buffer.duplicate(),
                        format = configuredFormat,
                        presentationTimeUs = presentationTimeUs,
                        positionUs = { super.getCurrentPositionUs(false) },
                        playbackSpeed = { super.getPlaybackParameters().speed },
                    )
                }
            }
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        lastAnalyzedBuffer = null
        lastAnalyzedPos = -1
        val format = configuredFormat ?: return true
        draining = false

        if (startUs == C.TIME_UNSET) {
            startUs = presentationTimeUs
        } else if (pendingOut == null) {
            val expected = startUs + framesToUs(queuedFrames, transport.sampleRate)
            if (abs(presentationTimeUs - expected) > 200_000L) {
                startUs += presentationTimeUs - expected
                listener?.onPositionDiscontinuity()
            }
        }

        val out = try {
            if (pendingOut == null || pendingSource !== buffer) {
                val pcmInput = if (nativeResamplerActive && nativeResampler != null) {
                    val resampler = nativeResampler!!
                    resampler.queueInput(buffer.duplicate())
                    resampler.output
                } else {
                    buffer
                }
                val pcmFormat = if (nativeResamplerActive && nativeResampler != null) {
                    format.buildUpon()
                        .setSampleRate(transport.sampleRate)
                        .apply {
                            if (nativeResamplerOutEncoding != C.ENCODING_INVALID) {
                                setPcmEncoding(nativeResamplerOutEncoding)
                            }
                        }
                        .build()
                } else {
                    format
                }
                convertBuffer(pcmInput, pcmFormat, transport).also {
                    pendingOut = it
                    pendingSource = buffer
                }
            } else {
                pendingOut!!
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Native PCM conversion failed, falling back to AudioTrack: ${t.message}")
            return fallbackFromNative(transport, format, buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        val frameBytes = transport.sourceChannels * (transport.wireBits / 8)
        val wroteBytes = try {
            transport.write(out)
        } catch (t: Throwable) {
            Log.w(TAG, "Native transport write failed (${transport.tier}), failing over cleanly: ${t.message}")
            return fallbackFromNative(transport, format, buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        writtenFrames += wroteBytes / frameBytes

        if (playing && !nativePlaying) {
            runCatching {
                transport.play(true)
                nativePlaying = true
            }.onFailure {
                return fallbackFromNative(transport, format, buffer, presentationTimeUs, encodedAccessUnitCount)
            }
        }

        if (out.hasRemaining()) return false

        buffer.position(buffer.limit())
        queuedFrames += out.limit() / frameBytes
        pendingOut = null
        pendingSource = null
        return true
    }

    private fun fallbackFromNative(
        failed: ActiveNativeTransport,
        format: Format,
        originalBuffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        controller.markTransportFailure(failed.tier, failed.sampleRate, failed.sourceChannels, sourceBits)
        closeNativeTransport(waitHandback = failed.tier == UsbOutputTier.USB_DIRECT)
        controller.prepareMixerForConfigure(
            sampleRateHz = format.sampleRate,
            channelCount = format.channelCount,
            media3PcmEncoding = format.pcmEncoding,
            sourceBits = sourceBits,
        )
        runCatching { super.configure(format, 0, null) }
        super.setVolume(currentVolume)
        if (playing) super.play()
        return super.handleBuffer(originalBuffer, presentationTimeUs, encodedAccessUnitCount)
    }

    private fun convertBuffer(buffer: ByteBuffer, format: Format, transport: ActiveNativeTransport): ByteBuffer {
        val dup = buffer.duplicate()
        val inBps = PassPcm.bytesPerSample(format.pcmEncoding).coerceAtLeast(2)
        val frames = dup.remaining() / (inBps * format.channelCount)
        val outSize = frames * transport.sourceChannels * (transport.wireBits / 8)
        val target = scratch?.takeIf { it.capacity() >= outSize }
            ?: ByteBuffer.allocateDirect(maxOf(outSize, 16_384)).order(ByteOrder.LITTLE_ENDIAN).also { scratch = it }
        target.clear()
        PassPcm.convert(
            input = dup,
            encoding = format.pcmEncoding,
            channels = format.channelCount,
            sourceBits = sourceBits,
            outBits = transport.wireBits,
            output = target,
            muted = muted,
        )
        target.flip()
        return target
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val transport = nativeTransport ?: return super.getCurrentPositionUs(sourceEnded)
        val format = configuredFormat ?: return AudioSink.CURRENT_POSITION_NOT_SET
        if (startUs == C.TIME_UNSET) return AudioSink.CURRENT_POSITION_NOT_SET
        val played = runCatching { transport.playedFrames() }.getOrDefault(writtenFrames)
        return startUs + framesToUs(minOf(played, writtenFrames), transport.sampleRate)
    }

    override fun playToEndOfStream() {
        val transport = nativeTransport
        if (transport == null) {
            super.playToEndOfStream()
            return
        }
        draining = true
        pendingOut?.let { out ->
            val frameBytes = transport.sourceChannels * (transport.wireBits / 8)
            val wrote = runCatching { transport.write(out) }.getOrDefault(0)
            writtenFrames += wrote / frameBytes
            if (!out.hasRemaining()) {
                pendingSource?.let { it.position(it.limit()) }
                queuedFrames += out.limit() / frameBytes
                pendingOut = null
                pendingSource = null
            }
        }
        if (playing && !nativePlaying) {
            runCatching {
                transport.play(true)
                nativePlaying = true
            }
        }
    }

    override fun isEnded(): Boolean {
        val transport = nativeTransport ?: return super.isEnded()
        if (!draining || pendingOut != null) return false
        return runCatching { transport.playedFrames() >= writtenFrames }.getOrDefault(true)
    }

    override fun hasPendingData(): Boolean {
        val transport = nativeTransport ?: return super.hasPendingData()
        return runCatching { transport.playedFrames() < writtenFrames }.getOrDefault(false)
    }

    override fun play() {
        playing = true
        val transport = nativeTransport
        if (transport != null) {
            if (writtenFrames > 0L && !nativePlaying) {
                runCatching {
                    transport.play(true)
                    nativePlaying = true
                }
            }
        } else {
            super.play()
        }
    }

    override fun pause() {
        playing = false
        val transport = nativeTransport
        if (transport != null) {
            if (nativePlaying) runCatching { transport.play(false) }
            nativePlaying = false
        } else {
            super.pause()
        }
    }

    override fun flush() {
        lastAnalyzedBuffer = null
        lastAnalyzedPos = -1
        hapticsAnalyzer?.flush()
        nativeResampler?.flush()
        nativeTransport?.let {
            runCatching { it.flush() }
            nativePlaying = false
            startUs = C.TIME_UNSET
            writtenFrames = 0L
            queuedFrames = 0L
            pendingOut = null
            pendingSource = null
            draining = false
        }
        super.flush()
    }

    override fun reset() {
        lastAnalyzedBuffer = null
        lastAnalyzedPos = -1
        hapticsAnalyzer?.reset()
        nativeResampler?.reset()
        nativeResamplerActive = false
        nativeResamplerOutEncoding = C.ENCODING_INVALID
        closeNativeTransport(waitHandback = false)
        configuredFormat = null
        super.reset()
    }

    override fun release() {
        closeNativeTransport(waitHandback = false)
        configuredFormat = null
        super.release()
    }

    override fun setVolume(volume: Float) {
        currentVolume = volume
        muted = volume <= 0.0001f
        if (nativeTransport == null) {
            super.setVolume(volume)
        }
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        val effective = if (nativeTransport != null || controller.isBitPerfectRequested()) {
            PlaybackParameters.DEFAULT
        } else {
            playbackParameters
        }
        super.setPlaybackParameters(effective)
    }

    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {
        savedSkipSilence = skipSilenceEnabled
        super.setSkipSilenceEnabled(if (nativeTransport != null || controller.isBitPerfectRequested()) false else skipSilenceEnabled)
    }

    override fun setAudioAttributes(audioAttributes: AudioAttributes) {
        super.setAudioAttributes(audioAttributes)
    }

    override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) {
        if (nativeTransport == null && !controller.isBitPerfectRequested()) {
            super.setAuxEffectInfo(auxEffectInfo)
        }
    }

    private fun closeNativeTransport(waitHandback: Boolean) {
        val t = nativeTransport ?: return
        nativeTransport = null
        nativePlaying = false
        startUs = C.TIME_UNSET
        writtenFrames = 0L
        queuedFrames = 0L
        pendingOut = null
        pendingSource = null
        draining = false
        val wasUsb = t.tier == UsbOutputTier.USB_DIRECT
        runCatching { t.release() }
        if (waitHandback && wasUsb) {
            controller.waitForUsbHandbackIfNeeded()
        }
    }

    private fun framesToUs(frames: Long, rate: Int): Long = frames * 1_000_000L / rate.coerceAtLeast(1)
}