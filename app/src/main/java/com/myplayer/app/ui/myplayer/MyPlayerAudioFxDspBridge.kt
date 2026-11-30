package com.myplayer.app.ui.myplayer

import android.content.Context
import com.myplayer.app.myplayerfx.AudioFxService
import com.myplayer.app.myplayerfx.audio.LoudnessParams
import com.myplayer.app.myplayerfx.audio.ReplayGainMode
import com.myplayer.app.myplayerfx.audio.ReplayGainParams
import com.myplayer.app.myplayerfx.audio.ReverbParams
import com.myplayer.app.myplayerfx.audio.VolumeCurve
import com.myplayer.app.myplayerfx.audio.SpatialMode
import com.myplayer.app.myplayerfx.audio.SpatialImager8dParams
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import com.myplayer.app.myplayerfx.audio.SpatialParams
import com.myplayer.app.playback.dsp.MasterAudioDspProcessor
import com.myplayer.app.playback.dsp.MyPlayerCrossmixStyle
import kotlin.math.pow

/**
 * Real-time Audio Lab DSP Bridge.
 * Connects the Compose Audio Lab UI (10-Band Rainbow Equalizer, AutoEQ, Reverb, Loudness,
 * Spatial 3D, Dolby Atmos Surround, Playback Speed/Pitch, Exponential Volume, and MyPlayer
 * Crossfade) directly to [MasterAudioDspProcessor], [AudioFxService], and [MusicService].
 */
object MyPlayerAudioFxDspBridge {
    // ---- 0. Equalizer (10 bands, +-12 dB) ----
    @Volatile var eqEnabled: Boolean = false
    @Volatile private var eqGainsDb: FloatArray = FloatArray(10)
    @Volatile var eqPreampDb: Float = 0f
    @Volatile var eqAutoPreamp: Boolean = true

    // ---- 1. Reverb ----
    @Volatile var reverbEnabled: Boolean = false
    @Volatile var reverbMix: Float = 0.50f
    @Volatile var reverbRoomSize: Float = 0.55f
    @Volatile var reverbDamping: Float = 0.45f
    @Volatile var reverbWet: Float = 0.60f
    @Volatile var reverbDry: Float = 1.00f
    @Volatile var reverbWidth: Float = 1.00f
    @Volatile var reverbPreDelayMs: Float = 12f
    @Volatile var reverbLowCutHz: Float = 180f

    // ---- 2. Loudness ----
    @Volatile var loudnessEnabled: Boolean = false
    @Volatile var loudnessBoostDb: Float = 4.0f
    @Volatile var loudnessCompression: Float = 0.30f
    @Volatile var loudnessPresetName: String = "Punchy"
    @Volatile var evenOutSongs: Boolean = true
    @Volatile var replayGainPreampDb: Float = 3.0f

    // ---- 3. Spatial / surround / mono ----
    @Volatile var spatialEnabled: Boolean = false
    @Volatile var spatialIsSpeakersMode: Boolean = false
    @Volatile var headShadowHz: Float = 700f
    @Volatile var crossfeedDb: Float = -4.5f
    @Volatile var speakerAngleDeg: Float = 30f
    @Volatile var spatialAmount: Float = 1.0f
    @Volatile var monoEnabled: Boolean = false
    @Volatile var dolbySurroundEnabled: Boolean = false

    // ---- 3b. 8D / 16D Multi-Band Spatial Orbit + 3-Band Stereo Imager + Headphone Surround+ ----
    @Volatile var orbitMode: SpatialOrbitMode = SpatialOrbitMode.OFF
    @Volatile var orbitSpeedHz: Float = 0.12f
    @Volatile var orbitDepth: Float = 0.85f
    @Volatile var stereoImagerEnabled: Boolean = false
    @Volatile var lowWidth: Float = 0.0f
    @Volatile var midWidth: Float = 1.0f
    @Volatile var highWidth: Float = 1.0f
    @Volatile var lowCrossoverHz: Float = 160f
    @Volatile var highCrossoverHz: Float = 3565f
    @Volatile var headphoneSurroundPlus: Boolean = false

    /** MyPlayer volume curve (power 2), applied by MyPlayerVolumeSink. */
    @Volatile var exponentialVolumeEnabled: Boolean = false

    // ---- 4. MyPlayer Smooth Crossfade, Crossmix Style & Pause Fade ----
    @Volatile var crossfadeEnabled: Boolean = true
    @Volatile var manualCrossfadeEnabled: Boolean = false
    @Volatile var crossfadeSeconds: Float = 5.0f
    @Volatile var crossmixStyle: MyPlayerCrossmixStyle = MyPlayerCrossmixStyle.SilkBlend
    @Volatile var keepGaplessAlbums: Boolean = true
    @Volatile var pauseFadeEnabled: Boolean = true
    @Volatile var pauseFadeSeconds: Float = 2.0f
    val pauseFadeDurationSec: Float get() = pauseFadeSeconds

    val isAnyCrossfadeActive: Boolean
        get() = crossfadeEnabled

    // ---- Speed / pitch: applied through ExoPlayer PlaybackParameters ----
    private var lastSpeed = 1.0f
    private var lastPitch = 1.0f

    /** Assigning the hook immediately applies the last known speed/pitch (service may start after the UI). */
    var onUpdatePlaybackSpeedPitch: ((speed: Float, pitch: Float) -> Unit)? = null
        set(value) {
            field = value
            value?.invoke(lastSpeed, lastPitch)
        }

    var onUpdateCrossfadeConfig: ((enabled: Boolean, seconds: Int) -> Unit)? = null
        set(value) {
            field = value
            value?.invoke(crossfadeEnabled, crossfadeSeconds.toInt().coerceIn(1, 12))
        }

    fun getInterpolated15BandGains(): FloatArray {
        return MasterAudioDspProcessor.map10BandsTo15Bands(eqGainsDb)
    }

    private var audioFx: AudioFxService? = null
    private var masterDsp: MasterAudioDspProcessor? = null

    /** Called once when the player is built; whatever the UI already set is pushed right away. */
    fun attach(fx: AudioFxService, dsp: MasterAudioDspProcessor? = null) {
        audioFx = fx
        if (dsp != null) {
            masterDsp = dsp
        }
        pushFx()
        pushEqToMasterDsp()
    }

    fun attachMasterDsp(dsp: MasterAudioDspProcessor) {
        masterDsp = dsp
        pushEqToMasterDsp()
    }

    /** Applies the 10-band Rainbow Equalizer & AutoEQ directly to MasterAudioDspProcessor! */
    fun setEq(enabled: Boolean, gains10: List<Float>, preampDb: Float) {
        eqGainsDb = FloatArray(10) { gains10.getOrElse(it) { 0f }.coerceIn(-12f, 12f) }
        eqPreampDb = preampDb.coerceIn(-12f, 12f)
        eqEnabled = enabled
        pushEqToMasterDsp()
    }

    fun getEqGains10(): FloatArray = eqGainsDb.clone()

    private fun pushEqToMasterDsp() {
        masterDsp?.updateFromAudioLab10Band(
            enabled = eqEnabled,
            gains10 = eqGainsDb,
            preampDb = eqPreampDb,
            autoPreamp = eqAutoPreamp
        )
    }

    fun syncFromUiState(state: MyPlayerUiStateHolder, loudnessPreset: MyPlayerLoudnessPreset = MyPlayerLoudnessPreset.PUNCHY) {
        eqAutoPreamp = state.autoPreamp
        setEq(state.eqEnabled, state.eqBands, state.preampDb)

        reverbEnabled = state.reverbEnabled
        reverbMix = state.reverbMix
        reverbRoomSize = state.reverbRoomSize
        reverbDamping = state.reverbDamping
        reverbWet = state.reverbWet

        loudnessEnabled = state.loudnessEnabled
        evenOutSongs = state.evenOutSongs
        replayGainPreampDb = state.replayGainPreampDb

        spatialEnabled = state.spatialAudioEnabled
        spatialIsSpeakersMode = (state.spatialMode == "Speakers")
        headShadowHz = state.headShadowHz
        crossfeedDb = state.crossfeedDb
        spatialAmount = state.spatialAmount

        monoEnabled = state.monoAudio
        dolbySurroundEnabled = state.dolbyAtmosSurround
        exponentialVolumeEnabled = state.exponentialVolume

        // Sync Crossfade settings from Audio Lab / Onboarding / Tour
        val xfadeOn = state.autoCrossfade
        val xfadeSec = state.crossfadeLengthSec.coerceIn(1f, 12f)
        val xfadeChanged = (xfadeOn != crossfadeEnabled) || (xfadeSec != crossfadeSeconds)
        crossfadeEnabled = xfadeOn
        manualCrossfadeEnabled = state.manualCrossfade
        crossfadeSeconds = xfadeSec
        keepGaplessAlbums = state.keepGaplessAlbums
        pauseFadeEnabled = state.enablePauseFade
        pauseFadeSeconds = state.pauseFadeLengthSec
        if (xfadeChanged) {
            onUpdateCrossfadeConfig?.invoke(xfadeOn, xfadeSec.toInt().coerceIn(1, 12))
        }

        pushFx()

        val spd = state.playbackSpeed.coerceIn(0.25f, 3.0f)
        val effPitch = if (state.preservePitch) {
            2.0f.pow(state.pitchSemitones / 12.0f)
        } else {
            spd
        }.coerceIn(0.25f, 3.0f)
        if (spd != lastSpeed || effPitch != lastPitch) {
            lastSpeed = spd
            lastPitch = effPitch
            onUpdatePlaybackSpeedPitch?.invoke(spd, effPitch)
        }
    }

    /** Fine-tune sliders that live only inside the Audio FX screen are remembered here. */
    fun saveFineTune(context: Context) {
        context.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE).edit()
            .putFloat("fx_reverb_dry", reverbDry)
            .putFloat("fx_reverb_width", reverbWidth)
            .putFloat("fx_reverb_predelay", reverbPreDelayMs)
            .putFloat("fx_reverb_lowcut", reverbLowCutHz)
            .putFloat("fx_loud_boost", loudnessBoostDb)
            .putFloat("fx_loud_comp", loudnessCompression)
            .putString("fx_loud_preset", loudnessPresetName)
            .putFloat("fx_speaker_angle", speakerAngleDeg)
            .putString("fx_myplayer_crossmix_style", crossmixStyle.name)
            .putString("fx_orbit_mode", orbitMode.name)
            .putFloat("fx_orbit_speed", orbitSpeedHz)
            .putFloat("fx_orbit_depth", orbitDepth)
            .putBoolean("fx_imager_on", stereoImagerEnabled)
            .putFloat("fx_imager_low_w", lowWidth)
            .putFloat("fx_imager_mid_w", midWidth)
            .putFloat("fx_imager_high_w", highWidth)
            .putFloat("fx_imager_low_xover", lowCrossoverHz)
            .putFloat("fx_imager_high_xover", highCrossoverHz)
            .putBoolean("fx_hp_surround_plus", headphoneSurroundPlus)
            .apply()
    }

    fun loadFineTune(context: Context) {
        val p = context.getSharedPreferences("myplayer_ui_prefs", Context.MODE_PRIVATE)
        reverbDry = p.getFloat("fx_reverb_dry", reverbDry)
        reverbWidth = p.getFloat("fx_reverb_width", reverbWidth)
        reverbPreDelayMs = p.getFloat("fx_reverb_predelay", reverbPreDelayMs)
        reverbLowCutHz = p.getFloat("fx_reverb_lowcut", reverbLowCutHz)
        loudnessBoostDb = p.getFloat("fx_loud_boost", loudnessBoostDb)
        loudnessCompression = p.getFloat("fx_loud_comp", loudnessCompression)
        loudnessPresetName = p.getString("fx_loud_preset", loudnessPresetName) ?: loudnessPresetName
        speakerAngleDeg = p.getFloat("fx_speaker_angle", speakerAngleDeg)
        crossfadeEnabled = p.getBoolean("al_auto_xfade", crossfadeEnabled)
        manualCrossfadeEnabled = p.getBoolean("al_manual_xfade", manualCrossfadeEnabled)
        crossfadeSeconds = p.getFloat("al_xfade_len", crossfadeSeconds).coerceIn(1f, 12f)
        keepGaplessAlbums = p.getBoolean("al_gapless_albums", keepGaplessAlbums)
        val savedStyle = p.getString("fx_myplayer_crossmix_style", null)
        if (!savedStyle.isNullOrBlank()) {
            runCatching { MyPlayerCrossmixStyle.valueOf(savedStyle) }.getOrNull()?.let { crossmixStyle = it }
        }
        p.getString("fx_orbit_mode", null)?.let { modeName ->
            runCatching { SpatialOrbitMode.valueOf(modeName) }.getOrNull()?.let { orbitMode = it }
        }
        orbitSpeedHz = p.getFloat("fx_orbit_speed", orbitSpeedHz).coerceIn(0.04f, 0.40f)
        orbitDepth = p.getFloat("fx_orbit_depth", orbitDepth).coerceIn(0f, 1f)
        stereoImagerEnabled = p.getBoolean("fx_imager_on", stereoImagerEnabled)
        lowWidth = p.getFloat("fx_imager_low_w", lowWidth).coerceIn(0f, 2f)
        midWidth = p.getFloat("fx_imager_mid_w", midWidth).coerceIn(0f, 2f)
        highWidth = p.getFloat("fx_imager_high_w", highWidth).coerceIn(0f, 2f)
        lowCrossoverHz = p.getFloat("fx_imager_low_xover", lowCrossoverHz).coerceIn(60f, 500f)
        highCrossoverHz = p.getFloat("fx_imager_high_xover", highCrossoverHz).coerceIn(1500f, 10_000f)
        headphoneSurroundPlus = p.getBoolean("fx_hp_surround_plus", headphoneSurroundPlus)
        pushFx()
        pushEqToMasterDsp()
    }

    fun pushFx() {
        val fx = audioFx ?: return
        fx.reverb = ReverbParams(
            reverbEnabled, reverbMix, reverbRoomSize, reverbDamping, reverbWet,
            reverbDry, reverbWidth, reverbPreDelayMs, reverbLowCutHz,
        )
        fx.loudness = LoudnessParams(loudnessEnabled, loudnessBoostDb, loudnessCompression)
        fx.spatial = SpatialParams(
            enabled = spatialEnabled,
            mode = if (spatialIsSpeakersMode) SpatialMode.Speakers else SpatialMode.Crossfeed,
            cutoffHz = headShadowHz,
            feedDb = kotlin.math.abs(crossfeedDb),
            speakerAngle = speakerAngleDeg,
            amount = spatialAmount,
            surround = dolbySurroundEnabled,
            mono = monoEnabled,
        )
        fx.imager8d = SpatialImager8dParams(
            orbitMode = orbitMode,
            orbitSpeedHz = orbitSpeedHz,
            orbitDepth = orbitDepth,
            imagerEnabled = stereoImagerEnabled,
            lowWidth = lowWidth,
            midWidth = midWidth,
            highWidth = highWidth,
            lowCrossoverHz = lowCrossoverHz,
            highCrossoverHz = highCrossoverHz,
            headphoneSurroundPlus = headphoneSurroundPlus,
        )
        fx.normalize = evenOutSongs
        fx.replayGain = ReplayGainParams(ReplayGainMode.Track, replayGainPreampDb)
        val curve = VolumeCurve(enabled = exponentialVolumeEnabled)
        if (curve != fx.volumeCurve) fx.volumeCurve = curve
    }
}