package com.myplayer.app.myplayerfx.audio

import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.myplayer.app.myplayerfx.AudioFxService
import com.myplayer.app.playback.AudioOutputRouterManager
import com.myplayer.app.playback.dsp.MyPlayerCrossmixAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * MyPlayer's unified Volume & MyPlayer Clock Sink (merges `MyPlayerVolumeSink` + MyPlayer `CrossmixClockSink`):
 * 1. Forwards presentation timestamps (`onInputTimestamp`) and stream offsets (`onStreamOffset`)
 *    to [crossmixProcessor] so sample-accurate transitions stay locked to the track's clock.
 * 2. Applies the exponential [VolumeCurve], track [ReplayGainTags], and Multi-Output Studio's
 *    independent app volume multiplier identically on both primary and crossfade decks.
 * 3. Bypasses digital ReplayGain & VolumeCurve attenuation when Bit-Perfect or USB Hardware Volume
 *    mode is active so bit-exact PCM reaches the DAC.
 * 4. Deduplicates native `AudioTrack.setVolume` calls to prevent startup buffer jitter.
 */
@UnstableApi
class MyPlayerVolumeSink(
    delegate: AudioSink,
    private val audioFx: AudioFxService,
    private val replayGain: ReplayGainTags,
    private val crossmixProcessor: MyPlayerCrossmixAudioProcessor? = null,
) : ForwardingAudioSink(delegate) {

    private var lastTimestampUs = Long.MIN_VALUE
    private var requestedVolume = 1f
    private var appliedCurve: VolumeCurve? = null
    private var appliedReplayGain = 1f
    private var appliedIndependentVolume = 1f
    private var appliedSleepTimerGain = 1f
    private var appliedUnityBypass = false
    private var lastDispatchedGain = -1f

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (presentationTimeUs != lastTimestampUs) {
            lastTimestampUs = presentationTimeUs
            crossmixProcessor?.onInputTimestamp(presentationTimeUs)
        }
        val unityBypass = audioFx.bitPerfectBypass || audioFx.hardwareVolumeBypass
        val currentIndVol = AudioOutputRouterManager.currentIndependentVolumeMultiplier
        val currentSleepGain = audioFx.sleepTimerGainMultiplier.coerceIn(0f, 1f)
        val currentRg = replayGainFactor()
        if (unityBypass != appliedUnityBypass ||
            audioFx.volumeCurve !== appliedCurve ||
            abs(currentRg - appliedReplayGain) > 0.0005f ||
            abs(currentIndVol - appliedIndependentVolume) > 0.0005f ||
            abs(currentSleepGain - appliedSleepTimerGain) > 0.0005f
        ) {
            applyVolume()
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        lastTimestampUs = Long.MIN_VALUE
        lastDispatchedGain = -1f
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        applyVolume()
    }

    override fun play() {
        applyVolume()
        super.play()
    }

    override fun setVolume(volume: Float) {
        requestedVolume = volume
        applyVolume()
    }

    override fun flush() {
        lastTimestampUs = Long.MIN_VALUE
        lastDispatchedGain = -1f
        super.flush()
    }

    override fun reset() {
        lastTimestampUs = Long.MIN_VALUE
        lastDispatchedGain = -1f
        super.reset()
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        crossmixProcessor?.onStreamOffset(outputStreamOffsetUs)
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    private fun applyVolume() {
        val unityBypass = audioFx.bitPerfectBypass || audioFx.hardwareVolumeBypass
        appliedUnityBypass = unityBypass
        val curve = audioFx.volumeCurve
        appliedCurve = curve
        appliedReplayGain = replayGainFactor()
        appliedIndependentVolume = AudioOutputRouterManager.currentIndependentVolumeMultiplier
        appliedSleepTimerGain = audioFx.sleepTimerGainMultiplier.coerceIn(0f, 1f)

        val targetGain = if (audioFx.bitPerfectBypass) {
            if (requestedVolume <= 0.0001f || appliedSleepTimerGain <= 0.0001f) 0f else 1.0f
        } else if (unityBypass) {
            // Preserve unity digital gain (or ExoPlayer focus ducking/crossfade volume) for USB DACs
            (requestedVolume.coerceIn(0f, 1f) * appliedSleepTimerGain).coerceIn(0f, 1f)
        } else {
            val userGain = curve.gain(appliedIndependentVolume.coerceIn(0f, 1f))
            (requestedVolume.coerceIn(0f, 1f) * userGain * appliedReplayGain * appliedSleepTimerGain).coerceIn(0f, 2f)
        }

        if (abs(targetGain - lastDispatchedGain) > 0.0004f) {
            lastDispatchedGain = targetGain
            super.setVolume(targetGain)
        }
    }

    private fun replayGainFactor() = replayGain.linear(audioFx.replayGain, audioFx.normalize)
}
