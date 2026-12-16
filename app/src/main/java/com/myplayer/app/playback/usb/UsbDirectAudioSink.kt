package com.myplayer.app.playback.usb

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.myplayer.app.playback.ActiveNativeTransport
import com.myplayer.app.playback.BitPerfectUsbController
import com.myplayer.app.playback.UsbOutputTier
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Synchronous multi-tier USB DAC & Direct Audio `AudioSink`:
 * - Intercepts `configure()` BEFORE Android `AudioTrack` opens so:
 *   1) Tier 1 (`USB_DIRECT` usbdevfs) & Tier 2 (`AAUDIO_EXCLUSIVE`) claim exclusive hardware access.
 *      - When no Audio FX / EQ is active (`!isDspActive()`): streams 100% bit-exact integer PCM via [PassPcm].
 *      - When Audio FX Lab / EQ IS active (`isDspActive()`): runs the deck's real-time [dspProcessors]
 *        chain live on the decoded audio before packing 24/32-bit PCM to the USB DAC — zero USB rebind!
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
    private val dspProcessors: Array<AudioProcessor> = emptyArray(),
    private val isDspActive: () -> Boolean = { false },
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

    private var dspPcm16Scratch: ByteBuffer? = null
    private var dspChannelScratch: ByteBuffer? = null
    private var nativeDspConfigured: Boolean = false
    private var nativeDspInRate: Int = 0
    private var nativeDspInChannels: Int = 0
    private var nativeDspOutFormat: AudioProcessor.AudioFormat = AudioProcessor.AudioFormat.NOT_SET

    private var nativeResampler: com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor? = null
    private var nativeResamplerActive: Boolean = false
    private var nativeResamplerInRate: Int = 0
    private var nativeResamplerInChannels: Int = 0
    private var nativeResamplerInEncoding: Int = C.ENCODING_INVALID
    private var nativeResamplerOutEncoding: Int = C.ENCODING_INVALID

    private var currentVolume: Float = 1f
    private var savedSkipSilence: Boolean = false
    private var lastAnalyzedBuffer: ByteBuffer? = null
    private var lastAnalyzedPos: Int = -1
    @Volatile
    private var preferredOutputDevice: android.media.AudioDeviceInfo? = null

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

        val splitNonUsbActive = com.myplayer.app.playback.AudioOutputRouterManager.isSplitOutputPinActive &&
            preferredOutputDevice?.let { dev ->
                dev.type != android.media.AudioDeviceInfo.TYPE_USB_DEVICE &&
                    dev.type != android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY &&
                    dev.type != 22 /* TYPE_USB_HEADSET */
            } != false

        val desiredNativeRate = controller.resolveTargetSampleRateHz(inputFormat.sampleRate)
        val canStayOpen = !splitNonUsbActive && nativeTransport?.let { t ->
            t.sampleRate == desiredNativeRate &&
                t.sourceChannels == inputFormat.channelCount &&
                t.wireBits >= bits &&
                ((controller.isUsbExclusiveEnabled && t.tier == UsbOutputTier.USB_DIRECT) ||
                    (!controller.isUsbExclusiveEnabled && (controller.isInternalDirectEnabled || controller.isBitPerfectRequested()) &&
                        t.tier == UsbOutputTier.AAUDIO_EXCLUSIVE))
        } == true

        if (!canStayOpen) {
            closeNativeTransport(waitHandback = false)
            if (!splitNonUsbActive &&
                (controller.isUsbExclusiveEnabled || controller.isInternalDirectEnabled) &&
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
            resetNativeResampler()
            return
        }
        resetNativeDspChain()
        resetNativeResampler()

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
        super.setVolume(currentVolume)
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
                val runDsp = dspProcessors.isNotEmpty() && isDspActive()
                val stageBuffer: ByteBuffer
                val stageFormat: Format
                val stageBits: Int
                if (runDsp) {
                    val dspResult = processNativeDspChain(buffer, format, transport.sourceChannels)
                    stageBuffer = dspResult.first
                    stageFormat = dspResult.second
                    stageBits = 16
                } else {
                    if (nativeDspConfigured) {
                        resetNativeDspChain()
                    }
                    stageBuffer = buffer
                    stageFormat = format
                    stageBits = sourceBits
                }

                if (hapticsAnalyzer != null && stageBuffer.hasRemaining()) {
                    hapticsAnalyzer.analyze(
                        buffer = stageBuffer.duplicate(),
                        format = stageFormat,
                        presentationTimeUs = presentationTimeUs,
                        positionUs = { getCurrentPositionUs(false) },
                        playbackSpeed = { 1f },
                    )
                }

                ensureNativeResampler(stageFormat, transport.sampleRate)
                val pcmInput = if (nativeResamplerActive && nativeResampler != null) {
                    val resampler = nativeResampler!!
                    resampler.queueInput(stageBuffer.duplicate())
                    resampler.output
                } else {
                    stageBuffer
                }
                val pcmFormat = if (nativeResamplerActive && nativeResampler != null) {
                    stageFormat.buildUpon()
                        .setSampleRate(transport.sampleRate)
                        .apply {
                            if (nativeResamplerOutEncoding != C.ENCODING_INVALID) {
                                setPcmEncoding(nativeResamplerOutEncoding)
                            }
                        }
                        .build()
                } else {
                    stageFormat
                }
                convertBuffer(pcmInput, pcmFormat, stageBits, transport).also {
                    pendingOut = it
                    pendingSource = buffer
                }
            } else {
                pendingOut!!
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Native PCM/DSP conversion failed, falling back to AudioTrack: ${t.message}")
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

    /**
     * Executes the deck's [dspProcessors] chain (`MasterAudioDspProcessor`, `Mixer`, `Stage`,
     * `Multiband8d16d`, `Spatial`, `Reverb`, `Loudness`) on Direct USB / AAudio Exclusive streams
     * whenever the user enables any Audio FX Lab / EQ control.
     */
    private fun processNativeDspChain(
        source: ByteBuffer,
        inFormat: Format,
        targetChannels: Int,
    ): Pair<ByteBuffer, Format> {
        val dup = source.duplicate()
        val inChannels = inFormat.channelCount.coerceIn(1, 8)
        val inBps = PassPcm.bytesPerSample(inFormat.pcmEncoding).coerceAtLeast(2)
        val frames = dup.remaining() / (inBps * inChannels)
        if (frames <= 0) {
            val empty = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
            val outFmt = inFormat.buildUpon()
                .setChannelCount(targetChannels)
                .setPcmEncoding(C.ENCODING_PCM_16BIT)
                .build()
            return empty to outFmt
        }

        val pcm16Bytes = frames * inChannels * 2
        val pcm16Buf = if (inFormat.pcmEncoding == C.ENCODING_PCM_16BIT) {
            val copy = dspPcm16Scratch?.takeIf { it.capacity() >= pcm16Bytes }
                ?: ByteBuffer.allocateDirect(maxOf(pcm16Bytes, 16_384)).order(ByteOrder.nativeOrder()).also {
                    dspPcm16Scratch = it
                }
            copy.clear()
            copy.put(dup)
            copy.flip()
            copy
        } else {
            val conv = dspPcm16Scratch?.takeIf { it.capacity() >= pcm16Bytes }
                ?: ByteBuffer.allocateDirect(maxOf(pcm16Bytes, 16_384)).order(ByteOrder.LITTLE_ENDIAN).also {
                    dspPcm16Scratch = it
                }
            conv.clear()
            PassPcm.convert(
                input = dup,
                encoding = inFormat.pcmEncoding,
                channels = inChannels,
                sourceBits = sourceBits,
                outBits = 16,
                output = conv,
                muted = false,
            )
            conv.flip()
            conv.order(ByteOrder.nativeOrder())
        }

        if (!nativeDspConfigured || nativeDspInRate != inFormat.sampleRate || nativeDspInChannels != inChannels) {
            var curFmt = AudioProcessor.AudioFormat(inFormat.sampleRate, inChannels, C.ENCODING_PCM_16BIT)
            for (proc in dspProcessors) {
                val next = proc.configure(curFmt)
                proc.flush()
                if (next != AudioProcessor.AudioFormat.NOT_SET && proc.isActive) {
                    curFmt = next
                }
            }
            nativeDspOutFormat = curFmt
            nativeDspConfigured = true
            nativeDspInRate = inFormat.sampleRate
            nativeDspInChannels = inChannels
        }

        var curBuf: ByteBuffer = pcm16Buf
        for (proc in dspProcessors) {
            if (!proc.isActive) continue
            proc.queueInput(curBuf)
            curBuf = proc.output.order(ByteOrder.nativeOrder())
            if (!curBuf.hasRemaining()) break
        }

        val outRate = if (nativeDspOutFormat.sampleRate > 0) nativeDspOutFormat.sampleRate else inFormat.sampleRate
        val outCh = if (nativeDspOutFormat.channelCount > 0) nativeDspOutFormat.channelCount else inChannels
        val applySoftVol = controller.isSoftwareVolumeUsb && !muted && currentVolume in 0f..0.999f

        val finalBuf = if (outCh == targetChannels && !applySoftVol) {
            curBuf
        } else {
            val outFrames = curBuf.remaining() / (2 * outCh.coerceAtLeast(1))
            val needed = outFrames * targetChannels * 2
            val chBuf = dspChannelScratch?.takeIf { it.capacity() >= needed }
                ?: ByteBuffer.allocateDirect(maxOf(needed, 16_384)).order(ByteOrder.nativeOrder()).also {
                    dspChannelScratch = it
                }
            chBuf.clear()
            val vol = if (applySoftVol) currentVolume.coerceIn(0f, 1f) else 1f
            for (f in 0 until outFrames) {
                if (outCh == 2 && targetChannels == 1) {
                    val l = curBuf.short.toInt()
                    val r = curBuf.short.toInt()
                    val m = (((l + r) * 0.5f) * vol).roundToInt().coerceIn(-32768, 32767).toShort()
                    chBuf.putShort(m)
                } else if (outCh == 1 && targetChannels == 2) {
                    val m = (curBuf.short.toInt() * vol).roundToInt().coerceIn(-32768, 32767).toShort()
                    chBuf.putShort(m)
                    chBuf.putShort(m)
                } else {
                    for (c in 0 until targetChannels) {
                        val s = if (c < outCh) curBuf.short.toInt() else 0
                        chBuf.putShort((s * vol).roundToInt().coerceIn(-32768, 32767).toShort())
                    }
                    for (c in targetChannels until outCh) {
                        curBuf.short
                    }
                }
            }
            chBuf.flip()
            chBuf
        }

        val stageFmt = inFormat.buildUpon()
            .setSampleRate(outRate)
            .setChannelCount(targetChannels)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .build()
        return finalBuf to stageFmt
    }

    private fun ensureNativeResampler(stageFormat: Format, targetSampleRate: Int) {
        if (stageFormat.sampleRate == targetSampleRate) {
            if (nativeResamplerActive) {
                resetNativeResampler()
            }
            return
        }
        if (nativeResamplerActive &&
            nativeResamplerInRate == stageFormat.sampleRate &&
            nativeResamplerInChannels == stageFormat.channelCount &&
            nativeResamplerInEncoding == stageFormat.pcmEncoding
        ) {
            return
        }
        val resampler = nativeResampler ?: com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor(controller).also {
            nativeResampler = it
        }
        val procIn = AudioProcessor.AudioFormat(
            stageFormat.sampleRate,
            stageFormat.channelCount,
            stageFormat.pcmEncoding,
        )
        val procOut = resampler.configure(procIn)
        resampler.flush()
        nativeResamplerActive = procOut != AudioProcessor.AudioFormat.NOT_SET && procOut.sampleRate == targetSampleRate
        nativeResamplerInRate = stageFormat.sampleRate
        nativeResamplerInChannels = stageFormat.channelCount
        nativeResamplerInEncoding = stageFormat.pcmEncoding
        nativeResamplerOutEncoding = if (nativeResamplerActive) procOut.encoding else C.ENCODING_INVALID
    }

    private fun resetNativeResampler() {
        nativeResampler?.reset()
        nativeResamplerActive = false
        nativeResamplerInRate = 0
        nativeResamplerInChannels = 0
        nativeResamplerInEncoding = C.ENCODING_INVALID
        nativeResamplerOutEncoding = C.ENCODING_INVALID
    }

    private fun flushNativeDspChain() {
        if (!nativeDspConfigured) return
        for (proc in dspProcessors) {
            runCatching { proc.flush() }
        }
    }

    private fun resetNativeDspChain() {
        if (!nativeDspConfigured) return
        nativeDspConfigured = false
        nativeDspInRate = 0
        nativeDspInChannels = 0
        nativeDspOutFormat = AudioProcessor.AudioFormat.NOT_SET
        for (proc in dspProcessors) {
            runCatching { proc.reset() }
        }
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

    private fun convertBuffer(
        buffer: ByteBuffer,
        format: Format,
        inSourceBits: Int,
        transport: ActiveNativeTransport
    ): ByteBuffer {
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
            sourceBits = inSourceBits,
            outBits = transport.wireBits,
            output = target,
            muted = muted,
        )
        target.flip()
        return target
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val transport = nativeTransport ?: return super.getCurrentPositionUs(sourceEnded)
        configuredFormat ?: return AudioSink.CURRENT_POSITION_NOT_SET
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
        flushNativeDspChain()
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
        resetNativeDspChain()
        resetNativeResampler()
        closeNativeTransport(waitHandback = false)
        configuredFormat = null
        super.reset()
    }

    override fun release() {
        resetNativeDspChain()
        resetNativeResampler()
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

    override fun setPreferredDevice(audioDeviceInfo: android.media.AudioDeviceInfo?) {
        preferredOutputDevice = audioDeviceInfo
        if (audioDeviceInfo != null &&
            audioDeviceInfo.type != android.media.AudioDeviceInfo.TYPE_USB_DEVICE &&
            audioDeviceInfo.type != android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY &&
            audioDeviceInfo.type != 22 /* TYPE_USB_HEADSET */ &&
            nativeTransport != null
        ) {
            closeNativeTransport(waitHandback = false)
        }
        super.setPreferredDevice(audioDeviceInfo)
    }

    override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) {
        if (nativeTransport == null && !controller.isBitPerfectRequested()) {
            super.setAuxEffectInfo(auxEffectInfo)
        }
    }

    private fun closeNativeTransport(waitHandback: Boolean) {
        resetNativeDspChain()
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
