package com.myplayer.app.playback.usb

import com.myplayer.app.data.preferences.AudioPlaybackState
import com.myplayer.app.data.preferences.LoudnessMode
import kotlin.math.abs
import kotlinx.serialization.Serializable

/**
 * Software DSP or playback features that alter PCM samples or route away from bit-exact
 * hardware passthrough.
 */
enum class PassBlocker(val label: String) {
    EQUALIZER("Equalizer"),
    AUDIO_FX("Audio FX / Spatial"),
    NORMALIZATION("Loudness Normalization"),
    SPEED("Playback Speed"),
    TRANSITIONS("Crossfade / AutoMix"),
    HAPTICS("Music Haptics")
}

/** Snapshot of user FX settings before a one-tap bypass so they can be restored anytime. */
@Serializable
data class PassBlockersSnapshot(
    val eqEnabled: Boolean = false,
    val studioMasterClarity: Boolean = false,
    val spatialAudioEnabled: Boolean = false,
    val dolbySurroundAtmos: Boolean = false,
    val loudnessModeName: String = LoudnessMode.OFF.name,
    val crossfadeEnabled: Boolean = false,
    val musicHapticsEnabled: Boolean = false,
)

/**
 * Computes which active MyPlayer settings currently alter bit-exact PCM on non-direct paths or
 * conflict with USB Bit-Perfect playback.
 */
fun detectPassBlockers(
    state: AudioPlaybackState,
    extraFxActive: Boolean = false,
    playbackSpeed: Float = 1f,
): Set<PassBlocker> = buildSet {
    if (state.eqEnabled) add(PassBlocker.EQUALIZER)
    if (state.studioMasterClarity || state.spatialAudioEnabled || state.dolbySurroundAtmos ||
        state.systemAudioEffects || extraFxActive
    ) {
        add(PassBlocker.AUDIO_FX)
    }
    if (state.loudnessMode != LoudnessMode.OFF) add(PassBlocker.NORMALIZATION)
    if (abs(playbackSpeed - 1f) > 0.01f) add(PassBlocker.SPEED)
    if (state.crossfadeEnabled) add(PassBlocker.TRANSITIONS)
    if (state.musicHapticsEnabled) add(PassBlocker.HAPTICS)
}
