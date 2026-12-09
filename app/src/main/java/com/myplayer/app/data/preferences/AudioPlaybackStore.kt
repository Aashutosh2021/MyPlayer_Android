package com.myplayer.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myplayer.app.playback.BitPerfectUsbController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.audioPlaybackDataStore by preferencesDataStore(name = "audio_playback_master_prefs")

enum class AudioQualityTier(
    val title: String,
    val badge: String,
    val subtitle: String,
    val qobuzFormatId: Int?
) {
    DOLBY_ATMOS("Dolby Atmos", "ATMOS", "Spatial Immersive Audio • Master Audio", 28),
    HI_RES_MAX("Hi-Res Audio (Max)", "24-BIT / 192k", "Up to 24-bit / 192 kHz • Lossless Studio FLAC", 27),
    HI_RES_96("Hi-Res Audio", "24-BIT / 96k", "24-bit / 96 kHz • Lossless Studio FLAC", 7),
    CD_LOSSLESS("CD Lossless", "16-BIT / 44.1k", "16-bit / 44.1 kHz • Lossless CD FLAC", 6),
    STANDARD_320("Standard Quality", "320 kbps", "320 kbps • MP3 / AAC", 5),
    DATA_SAVER("Data Saver", "96 kbps", "96 kbps • High Efficiency AAC", 4),
    YOUTUBE_MUSIC("YouTube Music", "YOUTUBE", "128-256 kbps • YouTube Music AAC / Opus stream", -1)
}

enum class LoudnessMode(val id: String, val title: String, val description: String) {
    OFF("off", "Off", "Play tracks at their original level"),
    TRACK("track", "Track", "Match every track to -14 LUFS (needs ReplayGain tags)"),
    ALBUM("album", "Album", "Keep intentional album dynamics (falls back to track tags)")
}

enum class SpatialMode(val title: String, val description: String) {
    SPEAKERS("Virtual 3D Speakers", "Simulates external stereo speakers ±30° in front of you"),
    CROSSFEED("BS2B Crossfeed", "Blends binaural channels to eliminate headphone fatigue")
}

enum class PhoneHiResSampleRate(val hz: Int, val label: String, val subtitle: String) {
    AUTO(0, "Auto", "Match track native sample rate"),
    HZ_48000(48_000, "48 kHz", "Standard phone Hi-Res output"),
    HZ_88200(88_200, "88.2 kHz", "2× CD studio Hi-Res upsampling"),
    HZ_96000(96_000, "96 kHz", "Hi-Res 96 kHz Kaiser-sinc upsampling");

    companion object {
        fun fromHz(hz: Int): PhoneHiResSampleRate = entries.firstOrNull { it.hz == hz } ?: AUTO

        fun resolveEffectiveOutputSampleRateHz(
            sourceSampleRateHz: Int?,
            selected: PhoneHiResSampleRate,
            usbBitPerfectActive: Boolean,
            usbActiveSampleRateHz: Int
        ): Int {
            if (usbBitPerfectActive && usbActiveSampleRateHz > 0) return usbActiveSampleRateHz
            if (selected.hz > 0) return selected.hz
            return sourceSampleRateHz?.takeIf { it > 0 } ?: 48_000
        }
    }
}

enum class ClarityOutputPreset(
    val index: Int,
    val key: String,
    val title: String,
    val description: String,
    val trimsDb: FloatArray
) {
    REFERENCE(0, "reference", "Reference", "Unmodified shipping curve; every stage trim is 0 dB.", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    SPEAKER(1, "speaker", "Speaker", "Reduced sub-bass lift (-1.5 dB) and gentler air (-0.5 dB) for small drivers.", floatArrayOf(0f, -1.5f, 0f, 0f, 0f, -0.5f, 0f, 0f)),
    HEADPHONE(2, "headphone", "Headphone", "Lighter bass (-0.5 dB) and softer presence (-1.0 dB) for close-coupled drivers.", floatArrayOf(0f, -0.5f, 0f, 0f, -1.0f, 0f, 0f, 0f)),
    DAC(3, "dac", "DAC", "Gentler air (-1.5 dB shelf, -1.0 dB exciter) for revealing chains.", floatArrayOf(0f, 0f, 0f, 0f, 0f, -1.5f, 0f, -1.0f))
}

enum class Eq15Preset(val label: String, val gainsDb: FloatArray) {
    // 15 Standard ISO 2/3-octave center frequencies: 25, 40, 63, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10000, 16000 Hz
    DEFAULT("Default", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    STUDIO_MASTER("Studio Master", floatArrayOf(2.6f, 2.8f, 2.2f, 0.6f, -1.8f, -2.6f, -1.2f, 0.0f, 1.2f, 2.4f, 3.6f, 4.0f, 4.2f, 4.5f, 4.8f)),
    ACOUSTIC("Acoustic", floatArrayOf(3.0f, 2.5f, 2.0f, 1.5f, 0.5f, 1.0f, 1.5f, 2.0f, 2.0f, 1.5f, 1.0f, 1.0f, 1.0f, 1.5f, 1.5f)),
    VOCAL_CLARITY("Vocal Clarity", floatArrayOf(-1.5f, -1.0f, -0.5f, 0f, 0.5f, 1.0f, 2.0f, 3.0f, 3.5f, 3.0f, 2.5f, 2.0f, 1.5f, 1.5f, 1.0f)),
    CLASSICAL("Classical", floatArrayOf(3.0f, 2.5f, 2.0f, 1.5f, 0.5f, 0f, 0f, 0f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.0f)),
    JAZZ("Jazz", floatArrayOf(2.5f, 2.0f, 1.5f, 1.0f, 0f, -0.5f, 0f, 0.5f, 1.0f, 1.5f, 2.0f, 2.0f, 2.5f, 2.5f, 2.5f)),
    ROCK("Rock", floatArrayOf(4.0f, 3.5f, 3.0f, 1.5f, 0f, -1.0f, -1.0f, -0.5f, 0.5f, 1.5f, 2.5f, 3.0f, 3.5f, 4.0f, 4.0f)),
    POP("Pop", floatArrayOf(-1.0f, -0.5f, 0.0f, 1.0f, 1.5f, 2.0f, 2.0f, 1.5f, 1.0f, 0.5f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f)),
    TREBLE_AIR("Treble Air", floatArrayOf(0f, 0f, 0f, -0.5f, -0.5f, -0.5f, 0f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 3.5f, 4.5f, 5.0f)),
    DEEP_BASS_CLEAN("Deep Bass Clean", floatArrayOf(5.0f, 4.5f, 3.5f, 2.5f, 1.0f, 0f, -0.5f, -0.5f, 0f, 0f, 0f, 0f, 0.5f, 0.5f, 0.5f)),
    ELECTRONIC("Electronic", floatArrayOf(4.5f, 4.0f, 3.0f, 2.0f, 0.5f, -0.5f, 0f, 1.0f, 2.0f, 2.5f, 2.5f, 2.5f, 3.0f, 3.5f, 4.0f)),
    RNB("R&B", floatArrayOf(5.0f, 4.5f, 3.5f, 2.0f, 1.0f, -0.5f, -1.0f, -0.5f, 0.5f, 1.5f, 2.0f, 2.5f, 3.0f, 3.0f, 3.0f))
}

data class AudioPlaybackState(
    val streamingQuality: AudioQualityTier = AudioQualityTier.DOLBY_ATMOS,
    val downloadQuality: AudioQualityTier = AudioQualityTier.DOLBY_ATMOS,
    val bitPerfectMode: Boolean = false,
    val crossfadeEnabled: Boolean = false,
    val crossfadeSeconds: Int = 6,
    val keepScreenAwakeLyrics: Boolean = false,
    val downloadSyncedLyrics: Boolean = true,
    val usbExclusiveOutput: Boolean = false,
    val internalDirectOutput: Boolean = false,
    val softwareVolumeUsb: Boolean = false,
    val loudnessMode: LoudnessMode = LoudnessMode.OFF,
    val eqEnabled: Boolean = false,
    val eqPreset: Eq15Preset = Eq15Preset.DEFAULT,
    val eqBandGains: List<Float> = Eq15Preset.DEFAULT.gainsDb.toList(),
    val customEqPresets: List<Pair<String, List<Float>>> = emptyList(),
    val activeCustomEqPresetName: String? = null,
    val systemAudioEffects: Boolean = false,
    val studioMasterClarity: Boolean = true,
    val clarityOutputPreset: ClarityOutputPreset = ClarityOutputPreset.REFERENCE,
    val claritySpatialBypass: Boolean = false,
    val dolbySurroundAtmos: Boolean = false,
    val spatialAudioEnabled: Boolean = false,
    val spatialMode: SpatialMode = SpatialMode.SPEAKERS,
    val spatialSpeakerAngle: Float = 30f,
    val spatialAmount: Float = 1.0f,
    val musicHapticsEnabled: Boolean = false,
    val musicHapticsMode: com.myplayer.app.playback.haptics.MusicHapticsMode =
        com.myplayer.app.playback.haptics.MusicHapticsMode.WHOLE_SONG,
    val musicHapticsIntensity: com.myplayer.app.playback.haptics.MusicHapticsIntensity =
        com.myplayer.app.playback.haptics.MusicHapticsIntensity.MEDIUM,
    val autoMixProEnabled: Boolean = true,
    val hasPassBlockersSnapshot: Boolean = false,
    val phoneHiResSampleRateHz: Int = 0,
)

object AudioQualityFallbackHelper {
    fun getQualityFallbackChain(selectedTier: AudioQualityTier): List<AudioQualityTier> {
        return when (selectedTier) {
            // Strictly plays YouTube Music as-is (never upgrades)
            AudioQualityTier.YOUTUBE_MUSIC -> listOf(AudioQualityTier.YOUTUBE_MUSIC)
            AudioQualityTier.DATA_SAVER -> listOf(AudioQualityTier.DATA_SAVER)

            // Atmos -> Hi-Res Max -> Hi-Res 96 -> CD -> 320 kbps -> YouTube
            AudioQualityTier.DOLBY_ATMOS -> listOf(
                AudioQualityTier.DOLBY_ATMOS,
                AudioQualityTier.HI_RES_MAX,
                AudioQualityTier.HI_RES_96,
                AudioQualityTier.CD_LOSSLESS,
                AudioQualityTier.STANDARD_320,
                AudioQualityTier.YOUTUBE_MUSIC
            )

            // Hi-Res Max -> Hi-Res 96 -> CD -> 320 -> YouTube
            AudioQualityTier.HI_RES_MAX -> listOf(
                AudioQualityTier.HI_RES_MAX,
                AudioQualityTier.HI_RES_96,
                AudioQualityTier.CD_LOSSLESS,
                AudioQualityTier.STANDARD_320,
                AudioQualityTier.YOUTUBE_MUSIC
            )

            AudioQualityTier.HI_RES_96 -> listOf(
                AudioQualityTier.HI_RES_96,
                AudioQualityTier.CD_LOSSLESS,
                AudioQualityTier.STANDARD_320,
                AudioQualityTier.YOUTUBE_MUSIC
            )

            AudioQualityTier.CD_LOSSLESS -> listOf(
                AudioQualityTier.CD_LOSSLESS,
                AudioQualityTier.STANDARD_320,
                AudioQualityTier.YOUTUBE_MUSIC
            )

            AudioQualityTier.STANDARD_320 -> listOf(
                AudioQualityTier.STANDARD_320,
                AudioQualityTier.YOUTUBE_MUSIC
            )
        }
    }
}

@Singleton
class AudioPlaybackStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private object Keys {
        val STREAM_QUALITY = stringPreferencesKey("stream_quality")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val BIT_PERFECT = booleanPreferencesKey("bit_perfect")
        val CROSSFADE = booleanPreferencesKey("crossfade")
        val CROSSFADE_SECONDS = androidx.datastore.preferences.core.intPreferencesKey("crossfade_seconds")
        val KEEP_AWAKE_LYRICS = booleanPreferencesKey("keep_awake_lyrics")
        val DOWNLOAD_LRC = booleanPreferencesKey("download_lrc")
        val USB_EXCLUSIVE = booleanPreferencesKey("usb_exclusive")
        val INTERNAL_DIRECT = booleanPreferencesKey("internal_direct")
        val SW_VOLUME_USB = booleanPreferencesKey("sw_volume_usb")
        val LOUDNESS_MODE = stringPreferencesKey("loudness_mode")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS_CSV = stringPreferencesKey("eq_bands_csv")
        val EQ_CUSTOM_PRESETS = stringPreferencesKey("eq_custom_presets_v1")
        val EQ_ACTIVE_CUSTOM_PRESET = stringPreferencesKey("eq_active_custom_preset_v1")
        val LYRICS_SCRIPT_MODE = stringPreferencesKey("lyrics_script_mode_v1")
        val SYSTEM_FX = booleanPreferencesKey("system_fx")
        val STUDIO_CLARITY = booleanPreferencesKey("studio_clarity")
        val CLARITY_PRESET = stringPreferencesKey("clarity_preset")
        val CLARITY_SPATIAL_BYPASS = booleanPreferencesKey("clarity_spatial_bypass")
        val DOLBY_SURROUND_ATMOS = booleanPreferencesKey("dolby_surround_atmos")
        val SPATIAL_AUDIO_ENABLED = booleanPreferencesKey("spatial_audio_enabled")
        val SPATIAL_MODE = stringPreferencesKey("spatial_mode")
        val SPATIAL_SPEAKER_ANGLE = androidx.datastore.preferences.core.floatPreferencesKey("spatial_speaker_angle")
        val SPATIAL_AMOUNT = androidx.datastore.preferences.core.floatPreferencesKey("spatial_amount")
        val MUSIC_HAPTICS_ENABLED = booleanPreferencesKey("music_haptics_enabled")
        val MUSIC_HAPTICS_MODE = stringPreferencesKey("music_haptics_mode")
        val MUSIC_HAPTICS_INTENSITY = stringPreferencesKey("music_haptics_intensity")
        val AUTOMIX_PRO_ENABLED = booleanPreferencesKey("automix_pro_enabled")
        val PASS_BLOCKERS_SNAPSHOT = stringPreferencesKey("pass_blockers_snapshot")
        val PHONE_HI_RES_SAMPLE_RATE_HZ = androidx.datastore.preferences.core.intPreferencesKey("phone_hi_res_sample_rate_hz")
    }

    val stateFlow: Flow<AudioPlaybackState> = context.audioPlaybackDataStore.data.map { prefs ->
        val preset = runCatching { Eq15Preset.valueOf(prefs[Keys.EQ_PRESET] ?: "DEFAULT") }.getOrDefault(Eq15Preset.DEFAULT)
        val savedBands = prefs[Keys.EQ_BANDS_CSV]?.split(",")?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 15 } ?: preset.gainsDb.toList()
        val savedCustomPresets = prefs[Keys.EQ_CUSTOM_PRESETS]
            ?.split(";")
            ?.mapNotNull { entry ->
                val parts = entry.split("|")
                if (parts.size != 2) return@mapNotNull null
                val pName = parts[0].trim()
                val pBands = parts[1].split(",").mapNotNull { it.toFloatOrNull() }
                if (pName.isNotBlank() && pBands.size == 15) pName to pBands else null
            } ?: emptyList()
        val activeCustomName = prefs[Keys.EQ_ACTIVE_CUSTOM_PRESET]?.takeIf { it.isNotBlank() }

        AudioPlaybackState(
            streamingQuality = runCatching { AudioQualityTier.valueOf(prefs[Keys.STREAM_QUALITY] ?: "DOLBY_ATMOS") }.getOrDefault(AudioQualityTier.DOLBY_ATMOS),
            downloadQuality = runCatching { AudioQualityTier.valueOf(prefs[Keys.DOWNLOAD_QUALITY] ?: "DOLBY_ATMOS") }.getOrDefault(AudioQualityTier.DOLBY_ATMOS),
            bitPerfectMode = (android.os.Build.VERSION.SDK_INT >= BitPerfectUsbController.MIN_DIRECT_DAC_API) && (prefs[Keys.BIT_PERFECT] ?: false),
            crossfadeEnabled = prefs[Keys.CROSSFADE] ?: false,
            crossfadeSeconds = (prefs[Keys.CROSSFADE_SECONDS] ?: 6).coerceIn(1, 12),
            keepScreenAwakeLyrics = prefs[Keys.KEEP_AWAKE_LYRICS] ?: false,
            downloadSyncedLyrics = prefs[Keys.DOWNLOAD_LRC] ?: true,
            usbExclusiveOutput = (android.os.Build.VERSION.SDK_INT >= BitPerfectUsbController.MIN_DIRECT_DAC_API) && (prefs[Keys.USB_EXCLUSIVE] ?: false),
            internalDirectOutput = prefs[Keys.INTERNAL_DIRECT] ?: false,
            softwareVolumeUsb = prefs[Keys.SW_VOLUME_USB] ?: false,
            loudnessMode = runCatching { LoudnessMode.valueOf(prefs[Keys.LOUDNESS_MODE] ?: "OFF") }.getOrDefault(LoudnessMode.OFF),
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPreset = preset,
            eqBandGains = savedBands,
            customEqPresets = savedCustomPresets,
            activeCustomEqPresetName = activeCustomName,
            systemAudioEffects = prefs[Keys.SYSTEM_FX] ?: false,
            studioMasterClarity = prefs[Keys.STUDIO_CLARITY] ?: true,
            clarityOutputPreset = runCatching { ClarityOutputPreset.valueOf(prefs[Keys.CLARITY_PRESET] ?: "REFERENCE") }.getOrDefault(ClarityOutputPreset.REFERENCE),
            claritySpatialBypass = prefs[Keys.CLARITY_SPATIAL_BYPASS] ?: false,
            dolbySurroundAtmos = prefs[Keys.DOLBY_SURROUND_ATMOS] ?: false,
            spatialAudioEnabled = prefs[Keys.SPATIAL_AUDIO_ENABLED] ?: false,
            spatialMode = runCatching { SpatialMode.valueOf(prefs[Keys.SPATIAL_MODE] ?: "SPEAKERS") }.getOrDefault(SpatialMode.SPEAKERS),
            spatialSpeakerAngle = prefs[Keys.SPATIAL_SPEAKER_ANGLE] ?: 30f,
            spatialAmount = prefs[Keys.SPATIAL_AMOUNT] ?: 1.0f,
            musicHapticsEnabled = prefs[Keys.MUSIC_HAPTICS_ENABLED] ?: false,
            musicHapticsMode = com.myplayer.app.playback.haptics.MusicHapticsMode.fromName(prefs[Keys.MUSIC_HAPTICS_MODE]),
            musicHapticsIntensity = com.myplayer.app.playback.haptics.MusicHapticsIntensity.fromName(prefs[Keys.MUSIC_HAPTICS_INTENSITY]),
            autoMixProEnabled = prefs[Keys.AUTOMIX_PRO_ENABLED] ?: true,
            hasPassBlockersSnapshot = !prefs[Keys.PASS_BLOCKERS_SNAPSHOT].isNullOrBlank(),
            phoneHiResSampleRateHz = PhoneHiResSampleRate.fromHz(prefs[Keys.PHONE_HI_RES_SAMPLE_RATE_HZ] ?: 0).hz,
        )
    }

    suspend fun update(transform: (MutablePreferences) -> Unit) {
        context.audioPlaybackDataStore.edit(transform)
    }

    suspend fun setStreamingQuality(tier: AudioQualityTier) = update { it[Keys.STREAM_QUALITY] = tier.name }
    suspend fun setDownloadQuality(tier: AudioQualityTier) = update { it[Keys.DOWNLOAD_QUALITY] = tier.name }
    suspend fun setBitPerfect(enabled: Boolean) = update {
        val allow = enabled && android.os.Build.VERSION.SDK_INT >= BitPerfectUsbController.MIN_DIRECT_DAC_API
        it[Keys.BIT_PERFECT] = allow
        if (!allow) it[Keys.USB_EXCLUSIVE] = false
    }
    suspend fun setCrossfade(enabled: Boolean) = update { it[Keys.CROSSFADE] = enabled }
    suspend fun setCrossfade(enabled: Boolean, seconds: Int) = update {
        it[Keys.CROSSFADE] = enabled
        it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(1, 12)
    }
    suspend fun setCrossfadeSeconds(seconds: Int) = update { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(1, 12) }
    suspend fun setKeepAwakeLyrics(enabled: Boolean) = update { it[Keys.KEEP_AWAKE_LYRICS] = enabled }
    suspend fun setDownloadSyncedLyrics(enabled: Boolean) = update { it[Keys.DOWNLOAD_LRC] = enabled }
    suspend fun setUsbExclusive(enabled: Boolean) = update {
        val allow = enabled && android.os.Build.VERSION.SDK_INT >= BitPerfectUsbController.MIN_DIRECT_DAC_API
        it[Keys.USB_EXCLUSIVE] = allow
        if (allow) it[Keys.BIT_PERFECT] = true
    }
    suspend fun setInternalDirect(enabled: Boolean) = update { it[Keys.INTERNAL_DIRECT] = enabled }
    suspend fun setSoftwareVolumeUsb(enabled: Boolean) = update { it[Keys.SW_VOLUME_USB] = enabled }
    suspend fun setLoudnessMode(mode: LoudnessMode) = update { it[Keys.LOUDNESS_MODE] = mode.name }
    suspend fun setEqEnabled(enabled: Boolean) = update { it[Keys.EQ_ENABLED] = enabled }
    suspend fun setEqPreset(preset: Eq15Preset) = update {
        it[Keys.EQ_PRESET] = preset.name
        it[Keys.EQ_BANDS_CSV] = preset.gainsDb.joinToString(",")
        it.remove(Keys.EQ_ACTIVE_CUSTOM_PRESET)
        // Picking a preset must audibly apply it, even if the EQ switch was off before.
        it[Keys.EQ_ENABLED] = true
    }

    suspend fun saveCustomEqPreset(name: String, bands: List<Float>) = update { prefs ->
        val clean = name.trim().replace("|", "").replace(";", "").take(28)
        if (clean.isBlank()) return@update
        val safeBands = when {
            bands.size == 15 -> bands.map { it.coerceIn(-12f, 12f) }
            bands.size == 10 -> com.myplayer.app.playback.dsp.MasterAudioDspProcessor
                .map10BandsTo15Bands(bands.toFloatArray())
                .map { it.coerceIn(-12f, 12f) }
            else -> {
                val stored = prefs[Keys.EQ_BANDS_CSV]?.split(",")?.mapNotNull { it.toFloatOrNull() }
                    ?.takeIf { it.size == 15 }
                stored ?: List(15) { 0f }
            }
        }
        val existing = prefs[Keys.EQ_CUSTOM_PRESETS]
            ?.split(";")
            ?.mapNotNull { entry ->
                val parts = entry.split("|")
                if (parts.size != 2) return@mapNotNull null
                val pName = parts[0].trim()
                val pBands = parts[1].split(",").mapNotNull { it.toFloatOrNull() }
                if (pName.isNotBlank() && pBands.size == 15) pName to pBands else null
            } ?: emptyList()
        val updated = existing.filterNot { it.first.equals(clean, ignoreCase = true) } + (clean to safeBands)
        prefs[Keys.EQ_CUSTOM_PRESETS] = updated.joinToString(";") { (n, b) -> "$n|${b.joinToString(",")}" }
        prefs[Keys.EQ_ACTIVE_CUSTOM_PRESET] = clean
        prefs[Keys.EQ_BANDS_CSV] = safeBands.joinToString(",")
        prefs[Keys.EQ_ENABLED] = true
    }

    suspend fun selectCustomEqPreset(name: String, bands: List<Float>) = update { prefs ->
        if (bands.size != 15) return@update
        prefs[Keys.EQ_ACTIVE_CUSTOM_PRESET] = name
        prefs[Keys.EQ_BANDS_CSV] = bands.joinToString(",")
        prefs[Keys.EQ_ENABLED] = true
    }

    suspend fun deleteCustomEqPreset(name: String) = update { prefs ->
        val existing = prefs[Keys.EQ_CUSTOM_PRESETS]
            ?.split(";")
            ?.mapNotNull { entry ->
                val parts = entry.split("|")
                if (parts.size != 2) return@mapNotNull null
                val pName = parts[0].trim()
                val pBands = parts[1].split(",").mapNotNull { it.toFloatOrNull() }
                if (pName.isNotBlank() && pBands.size == 15) pName to pBands else null
            } ?: emptyList()
        val updated = existing.filterNot { it.first.equals(name, ignoreCase = true) }
        prefs[Keys.EQ_CUSTOM_PRESETS] = updated.joinToString(";") { (n, b) -> "$n|${b.joinToString(",")}" }
        if (prefs[Keys.EQ_ACTIVE_CUSTOM_PRESET].equals(name, ignoreCase = true)) {
            prefs.remove(Keys.EQ_ACTIVE_CUSTOM_PRESET)
        }
    }

    val lyricsScriptModeFlow: Flow<String> = context.audioPlaybackDataStore.data.map { prefs ->
        prefs[Keys.LYRICS_SCRIPT_MODE] ?: "ORIGINAL"
    }

    suspend fun setLyricsScriptMode(modeName: String) = update {
        it[Keys.LYRICS_SCRIPT_MODE] = modeName
    }
    suspend fun setEqBandGain(index: Int, gainDb: Float, currentBands: List<Float>) = update {
        if (index !in 0..14) return@update
        // Read the freshest saved bands inside the transaction; the passed list may be stale
        // when several slider events arrive before DataStore has emitted the previous write.
        val stored = it[Keys.EQ_BANDS_CSV]?.split(",")?.mapNotNull { v -> v.toFloatOrNull() }
            ?.takeIf { l -> l.size == 15 }
        val base = stored ?: currentBands.takeIf { l -> l.size == 15 } ?: List(15) { 0f }
        val updated = base.toMutableList().apply { this[index] = gainDb.coerceIn(-12f, 12f) }
        it[Keys.EQ_BANDS_CSV] = updated.joinToString(",")
        it[Keys.EQ_ENABLED] = true
        it.remove(Keys.EQ_ACTIVE_CUSTOM_PRESET)
    }
    suspend fun setSystemAudioEffects(enabled: Boolean) = update { it[Keys.SYSTEM_FX] = enabled }
    suspend fun setStudioMasterClarity(enabled: Boolean) = update { it[Keys.STUDIO_CLARITY] = enabled }
    suspend fun setClarityOutputPreset(preset: ClarityOutputPreset) = update { it[Keys.CLARITY_PRESET] = preset.name }
    suspend fun setClaritySpatialBypass(enabled: Boolean) = update { it[Keys.CLARITY_SPATIAL_BYPASS] = enabled }
    suspend fun setDolbySurroundAtmos(enabled: Boolean) = update { it[Keys.DOLBY_SURROUND_ATMOS] = enabled }
    suspend fun setSpatialAudioEnabled(enabled: Boolean) = update { it[Keys.SPATIAL_AUDIO_ENABLED] = enabled }
    suspend fun setSpatialMode(mode: SpatialMode) = update { it[Keys.SPATIAL_MODE] = mode.name }
    suspend fun setSpatialSpeakerAngle(angle: Float) = update { it[Keys.SPATIAL_SPEAKER_ANGLE] = angle.coerceIn(15f, 60f) }
    suspend fun setSpatialAmount(amount: Float) = update { it[Keys.SPATIAL_AMOUNT] = amount.coerceIn(0f, 1f) }
    suspend fun setMusicHapticsEnabled(enabled: Boolean) = update { it[Keys.MUSIC_HAPTICS_ENABLED] = enabled }
    suspend fun setMusicHapticsMode(mode: com.myplayer.app.playback.haptics.MusicHapticsMode) = update {
        it[Keys.MUSIC_HAPTICS_MODE] = mode.name
    }
    suspend fun setMusicHapticsIntensity(intensity: com.myplayer.app.playback.haptics.MusicHapticsIntensity) = update {
        it[Keys.MUSIC_HAPTICS_INTENSITY] = intensity.name
    }
    suspend fun setAutoMixProEnabled(enabled: Boolean) = update { it[Keys.AUTOMIX_PRO_ENABLED] = enabled }
    suspend fun setPhoneHiResSampleRateHz(hz: Int) = update {
        it[Keys.PHONE_HI_RES_SAMPLE_RATE_HZ] = PhoneHiResSampleRate.fromHz(hz).hz
    }

    suspend fun bypassPassBlockers(currentState: AudioPlaybackState) = update { prefs ->
        val snap = com.myplayer.app.playback.usb.PassBlockersSnapshot(
            eqEnabled = currentState.eqEnabled,
            studioMasterClarity = currentState.studioMasterClarity,
            spatialAudioEnabled = currentState.spatialAudioEnabled,
            dolbySurroundAtmos = currentState.dolbySurroundAtmos,
            loudnessModeName = currentState.loudnessMode.name,
            crossfadeEnabled = currentState.crossfadeEnabled,
            musicHapticsEnabled = currentState.musicHapticsEnabled,
        )
        prefs[Keys.PASS_BLOCKERS_SNAPSHOT] = kotlinx.serialization.json.Json.encodeToString(
            com.myplayer.app.playback.usb.PassBlockersSnapshot.serializer(),
            snap
        )
        prefs[Keys.EQ_ENABLED] = false
        prefs[Keys.STUDIO_CLARITY] = false
        prefs[Keys.SPATIAL_AUDIO_ENABLED] = false
        prefs[Keys.DOLBY_SURROUND_ATMOS] = false
        prefs[Keys.SYSTEM_FX] = false
        prefs[Keys.LOUDNESS_MODE] = LoudnessMode.OFF.name
        prefs[Keys.CROSSFADE] = false
        prefs[Keys.MUSIC_HAPTICS_ENABLED] = false
    }

    suspend fun restorePassBlockers() = update { prefs ->
        val raw = prefs[Keys.PASS_BLOCKERS_SNAPSHOT] ?: return@update
        val snap = runCatching {
            kotlinx.serialization.json.Json.decodeFromString(
                com.myplayer.app.playback.usb.PassBlockersSnapshot.serializer(),
                raw
            )
        }.getOrNull() ?: return@update
        prefs[Keys.EQ_ENABLED] = snap.eqEnabled
        prefs[Keys.STUDIO_CLARITY] = snap.studioMasterClarity
        prefs[Keys.SPATIAL_AUDIO_ENABLED] = snap.spatialAudioEnabled
        prefs[Keys.DOLBY_SURROUND_ATMOS] = snap.dolbySurroundAtmos
        prefs[Keys.LOUDNESS_MODE] = snap.loudnessModeName
        prefs[Keys.CROSSFADE] = snap.crossfadeEnabled
        prefs[Keys.MUSIC_HAPTICS_ENABLED] = snap.musicHapticsEnabled
        prefs.remove(Keys.PASS_BLOCKERS_SNAPSHOT)
    }
}