package com.myplayer.app.myplayerfx

import com.myplayer.app.myplayerfx.audio.LoudnessParams
import com.myplayer.app.myplayerfx.audio.ReplayGainParams
import com.myplayer.app.myplayerfx.audio.ReverbParams
import com.myplayer.app.myplayerfx.audio.SpatialImager8dParams
import com.myplayer.app.myplayerfx.audio.SpatialParams
import com.myplayer.app.myplayerfx.audio.VolumeCurve
import javax.inject.Inject
import javax.inject.Singleton

/** the audio fx settings every player's effects read at the start of each buffer */
@Singleton
class AudioFxService @Inject constructor() {
    @Volatile
    var reverb: ReverbParams = ReverbParams()

    @Volatile
    var loudness: LoudnessParams = LoudnessParams()

    @Volatile
    var spatial: SpatialParams = SpatialParams()

    @Volatile
    var imager8d: SpatialImager8dParams = SpatialImager8dParams()

    /** replaced, never mutated: the sink notices a new curve by identity */
    @Volatile
    var volumeCurve: VolumeCurve = VolumeCurve()

    /** "even out songs": youtube's loudness numbers, or a file's own replaygain */
    @Volatile
    var normalize: Boolean = true

    @Volatile
    var replayGain: ReplayGainParams = ReplayGainParams()

    /** how much the loudness stage is pulling peaks down right now, in db (0 or less), for the meter */
    @Volatile
    var loudnessReductionDb: Float = 0f

    /**
     * When true (Bit-Perfect Mode or USB Exclusive Output), all MyPlayerFX DSP stages
     * (Spatial, Reverb, Loudness) and digital ReplayGain/VolumeCurve attenuation are bypassed
     * so bit-exact PCM reaches the USB DAC.
     */
    @Volatile
    var bitPerfectBypass: Boolean = false

    /**
     * When true (USB DAC connected with Software Volume disabled), keeps digital sink gain at
     * unity (1.0f) so the USB DAC handles volume in hardware.
     */
    @Volatile
    var hardwareVolumeBypass: Boolean = false
}
