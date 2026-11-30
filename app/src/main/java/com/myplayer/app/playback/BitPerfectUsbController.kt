package com.myplayer.app.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class UsbDacStatus(
    val connected: Boolean = false,
    val deviceName: String? = null,
    val activeSampleRateHz: Int = 0,
    val bitPerfectActive: Boolean = false
)

/**
 * Bit-Perfect USB DAC Output & Direct Routing Controller for MyPlayer.
 *
 * Fixes:
 * 1. Tracks the live stream's actual sample rate (44.1/48/96/192 kHz) and PCM encoding instead of
 *    hardcoding 44100 Hz / 24-bit packed (which caused format mismatch silence/stutter on 48 kHz
 *    YouTube/Opus streams and 16-bit AudioTrack pipelines).
 * 2. Queries `AudioManager.getSupportedMixerAttributes(dac)` on Android 14+ (API 34+) so only
 *    formats the connected USB DAC genuinely supports for `MIXER_BEHAVIOR_BIT_PERFECT` are selected.
 * 3. Re-applies bit-perfect mixer attributes and `ExoPlayer.setPreferredAudioDevice(dac)` automatically
 *    on USB DAC hot-plug, and cleanly clears them on unplug so audio never gets stuck silent.
 * 4. Works gracefully on Android 9–13 (API 28–33) and non-bit-perfect dongles by still routing
 *    directly to the USB DAC when USB Exclusive Output is enabled.
 */
@OptIn(UnstableApi::class)
@Singleton
class BitPerfectUsbController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "BitPerfectUsb"
        private const val DEFAULT_STREAM_SAMPLE_RATE_HZ = 48000
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow(UsbDacStatus())
    val status: StateFlow<UsbDacStatus> = _status.asStateFlow()

    @Volatile
    var isEnabled: Boolean = false
        private set

    @Volatile
    var isUsbExclusiveEnabled: Boolean = false
        private set

    @Volatile
    private var lastStreamSampleRateHz: Int = DEFAULT_STREAM_SAMPLE_RATE_HZ

    @Volatile
    private var lastPcmEncoding: Int = AudioFormat.ENCODING_PCM_16BIT

    @Volatile
    private var lastAppliedMixerKey: String? = null

    private val managedPlayers = Collections.newSetFromMap(
        Collections.synchronizedMap(WeakHashMap<ExoPlayer, Boolean>())
    )

    private val mediaAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            handleDeviceTopologyChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            handleDeviceTopologyChanged()
        }
    }

    init {
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        }
        refreshUsbState()
    }

    fun registerPlayer(player: ExoPlayer?) {
        if (player == null) return
        managedPlayers.add(player)
        applyPreferredUsbRouteToPlayer(player)
    }

    fun unregisterPlayer(player: ExoPlayer?) {
        if (player == null) return
        managedPlayers.remove(player)
    }

    fun setBitPerfectEnabled(
        enabled: Boolean,
        streamSampleRateHz: Int = lastStreamSampleRateHz,
        usbExclusive: Boolean = isUsbExclusiveEnabled
    ) {
        isEnabled = enabled
        isUsbExclusiveEnabled = usbExclusive
        if (streamSampleRateHz > 0) {
            lastStreamSampleRateHz = streamSampleRateHz
        }
        if (!enabled) {
            clearBitPerfectMixer()
        } else {
            applyBitPerfectForRate(lastStreamSampleRateHz, lastPcmEncoding)
        }
        applyPreferredUsbRouteToAllPlayers()
    }

    /**
     * Called from ExoPlayer's `AnalyticsListener.onAudioInputFormatChanged` whenever a new track's
     * decoded audio format becomes known (e.g. 48 kHz Opus, 44.1 kHz MP3, 96/192 kHz FLAC).
     */
    fun onStreamFormatChanged(sampleRateHz: Int, media3PcmEncoding: Int = C.ENCODING_PCM_16BIT) {
        val validRate = if (sampleRateHz > 0) sampleRateHz else DEFAULT_STREAM_SAMPLE_RATE_HZ
        val androidEncoding = mapMedia3EncodingToAudioFormat(media3PcmEncoding)
        val changed = (validRate != lastStreamSampleRateHz || androidEncoding != lastPcmEncoding)
        lastStreamSampleRateHz = validRate
        lastPcmEncoding = androidEncoding

        if (isEnabled && (changed || !_status.value.bitPerfectActive)) {
            applyBitPerfectForRate(validRate, androidEncoding)
        }
    }

    fun applyBitPerfectForRate(
        sampleRateHz: Int,
        pcmEncoding: Int = lastPcmEncoding
    ): Boolean {
        val effectiveRate = if (sampleRateHz > 0) sampleRateHz else DEFAULT_STREAM_SAMPLE_RATE_HZ
        lastStreamSampleRateHz = effectiveRate
        lastPcmEncoding = pcmEncoding

        val dac = findConnectedUsbDac()
        if (dac == null || !isEnabled) {
            lastAppliedMixerKey = null
            _status.value = UsbDacStatus(
                connected = dac != null,
                deviceName = dac?.productName?.toString(),
                activeSampleRateHz = 0,
                bitPerfectActive = false
            )
            return false
        }

        val targetRate = pickBestSampleRate(dac.sampleRates, effectiveRate)

        if (Build.VERSION.SDK_INT < 34) {
            // Android 9–13 does not have MIXER_BEHAVIOR_BIT_PERFECT API; still report connected DAC
            // and let DSP bypass + preferred USB routing deliver clean direct output.
            lastAppliedMixerKey = null
            _status.value = UsbDacStatus(
                connected = true,
                deviceName = dac.productName?.toString(),
                activeSampleRateHz = targetRate,
                bitPerfectActive = false
            )
            return false
        }

        // Build preferred encoding priority starting with the ACTUAL AudioTrack PCM encoding so
        // Android's AudioFlinger matches ExoPlayer's AudioTrack instead of failing on a 24-bit vs 16-bit mismatch.
        val encodingPriority = buildEncodingPriority(pcmEncoding)

        // 1. Query the USB DAC's actual supported bit-perfect mixer attributes on Android 14+.
        val supportedBitPerfect = runCatching {
            audioManager.getSupportedMixerAttributes(dac)
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
        }.getOrDefault(emptyList())

        if (supportedBitPerfect.isNotEmpty()) {
            val bestMatch = selectBestSupportedMixerAttributes(
                candidates = supportedBitPerfect,
                requestedSampleRate = effectiveRate,
                encodingPriority = encodingPriority
            )
            if (bestMatch != null) {
                val matchedRate = bestMatch.format.sampleRate
                val matchedEnc = bestMatch.format.encoding
                val mixerKey = "${dac.id}:$matchedRate:$matchedEnc"
                if (mixerKey == lastAppliedMixerKey && _status.value.bitPerfectActive) {
                    return true
                }
                // Clear previous attributes before switching rates/encodings to prevent HAL lockups on some DACs.
                if (lastAppliedMixerKey != null) {
                    runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, dac) }
                }
                val applied = runCatching {
                    audioManager.setPreferredMixerAttributes(mediaAttributes, dac, bestMatch)
                }.getOrDefault(false)
                if (applied) {
                    lastAppliedMixerKey = mixerKey
                    Log.d(TAG, "Bit-perfect USB active (queried) on ${dac.productName} @ ${matchedRate}Hz enc=$matchedEnc")
                    _status.value = UsbDacStatus(
                        connected = true,
                        deviceName = dac.productName?.toString(),
                        activeSampleRateHz = matchedRate,
                        bitPerfectActive = true
                    )
                    return true
                }
            }
        }

        // 2. Fallback: construct AudioMixerAttributes manually using encodingPriority.
        for (encoding in encodingPriority) {
            val mixerKey = "${dac.id}:$targetRate:$encoding"
            if (mixerKey == lastAppliedMixerKey && _status.value.bitPerfectActive) {
                return true
            }
            val format = runCatching {
                AudioFormat.Builder()
                    .setSampleRate(targetRate)
                    .setEncoding(encoding)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            }.getOrNull() ?: continue

            val mixerAttrs = AudioMixerAttributes.Builder(format)
                .setMixerBehavior(AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT)
                .build()

            if (lastAppliedMixerKey != null) {
                runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, dac) }
            }

            val applied = runCatching {
                audioManager.setPreferredMixerAttributes(mediaAttributes, dac, mixerAttrs)
            }.getOrDefault(false)

            if (applied) {
                lastAppliedMixerKey = mixerKey
                Log.d(TAG, "Bit-perfect USB active (fallback) on ${dac.productName} @ ${targetRate}Hz enc=$encoding")
                _status.value = UsbDacStatus(
                    connected = true,
                    deviceName = dac.productName?.toString(),
                    activeSampleRateHz = targetRate,
                    bitPerfectActive = true
                )
                return true
            }
        }

        // Bit-perfect mixer rejected by DAC/OEM HAL — clear any stale preferred attributes so
        // standard USB DAC audio output continues working without silence!
        lastAppliedMixerKey = null
        runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, dac) }
        _status.value = UsbDacStatus(
            connected = true,
            deviceName = dac.productName?.toString(),
            activeSampleRateHz = targetRate,
            bitPerfectActive = false
        )
        return false
    }

    private fun handleDeviceTopologyChanged() {
        val dac = findConnectedUsbDac()
        if (dac == null) {
            lastAppliedMixerKey = null
            _status.value = UsbDacStatus(
                connected = false,
                deviceName = null,
                activeSampleRateHz = 0,
                bitPerfectActive = false
            )
            applyPreferredUsbRouteToAllPlayers()
            return
        }

        if (isEnabled) {
            applyBitPerfectForRate(lastStreamSampleRateHz, lastPcmEncoding)
        } else {
            refreshUsbState()
        }
        applyPreferredUsbRouteToAllPlayers()
    }

    private fun applyPreferredUsbRouteToAllPlayers() {
        val snapshot = synchronized(managedPlayers) { managedPlayers.toList() }
        for (player in snapshot) {
            applyPreferredUsbRouteToPlayer(player)
        }
    }

    private fun applyPreferredUsbRouteToPlayer(player: ExoPlayer) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val targetDac = if (isUsbExclusiveEnabled) findConnectedUsbDac() else null
        mainHandler.post {
            runCatching {
                player.setPreferredAudioDevice(targetDac)
            }.onFailure { e ->
                Log.w(TAG, "Failed to setPreferredAudioDevice(usb=$targetDac): ${e.message}")
            }
        }
    }

    private fun clearBitPerfectMixer() {
        lastAppliedMixerKey = null
        if (Build.VERSION.SDK_INT >= 34) {
            findConnectedUsbDac()?.let { dac ->
                runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, dac) }
            }
        }
        refreshUsbState()
    }

    private fun refreshUsbState() {
        val dac = findConnectedUsbDac()
        _status.value = _status.value.copy(
            connected = dac != null,
            deviceName = dac?.productName?.toString(),
            activeSampleRateHz = if (dac == null) 0 else _status.value.activeSampleRateHz,
            bitPerfectActive = if (dac == null) false else _status.value.bitPerfectActive
        )
    }

    private fun findConnectedUsbDac(): AudioDeviceInfo? {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
        }.getOrDefault(emptyList())

        // Prefer dedicated USB DAC (TYPE_USB_DEVICE), then USB headset/dongle (TYPE_USB_HEADSET),
        // then USB accessory.
        return outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY }
    }

    private fun pickBestSampleRate(supported: IntArray?, requestedHz: Int): Int {
        if (supported == null || supported.isEmpty()) return requestedHz
        if (requestedHz in supported) return requestedHz
        supported.filter { it > 0 && it % requestedHz == 0 }.minOrNull()?.let { return it }
        return supported.filter { it > 0 }.minByOrNull { abs(it - requestedHz) } ?: requestedHz
    }

    private fun buildEncodingPriority(streamEncoding: Int): IntArray {
        val ordered = LinkedHashSet<Int>()
        // DefaultAudioSink in MyPlayer runs with enableFloatOutput = false, so 16-bit PCM streams
        // MUST match ENCODING_PCM_16BIT first; 24/32-bit streams try their native bit-depth first.
        when (streamEncoding) {
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                ordered.add(AudioFormat.ENCODING_PCM_24BIT_PACKED)
                ordered.add(AudioFormat.ENCODING_PCM_32BIT)
                ordered.add(AudioFormat.ENCODING_PCM_16BIT)
            }
            AudioFormat.ENCODING_PCM_32BIT -> {
                ordered.add(AudioFormat.ENCODING_PCM_32BIT)
                ordered.add(AudioFormat.ENCODING_PCM_24BIT_PACKED)
                ordered.add(AudioFormat.ENCODING_PCM_16BIT)
            }
            else -> {
                ordered.add(AudioFormat.ENCODING_PCM_16BIT)
                ordered.add(AudioFormat.ENCODING_PCM_24BIT_PACKED)
                ordered.add(AudioFormat.ENCODING_PCM_32BIT)
            }
        }
        return ordered.toIntArray()
    }

    private fun selectBestSupportedMixerAttributes(
        candidates: List<AudioMixerAttributes>,
        requestedSampleRate: Int,
        encodingPriority: IntArray
    ): AudioMixerAttributes? {
        if (Build.VERSION.SDK_INT < 34 || candidates.isEmpty()) return null
        val stereoCandidates = candidates.filter {
            it.format.channelMask == AudioFormat.CHANNEL_OUT_STEREO || it.format.channelCount == 2
        }.ifEmpty { candidates }

        for (enc in encodingPriority) {
            val byEnc = stereoCandidates.filter { it.format.encoding == enc }
            if (byEnc.isEmpty()) continue
            byEnc.firstOrNull { it.format.sampleRate == requestedSampleRate }?.let { return it }
            byEnc.filter { it.format.sampleRate > 0 && it.format.sampleRate % requestedSampleRate == 0 }
                .minByOrNull { it.format.sampleRate }
                ?.let { return it }
            byEnc.minByOrNull { abs(it.format.sampleRate - requestedSampleRate) }?.let { return it }
        }
        return stereoCandidates.minByOrNull { abs(it.format.sampleRate - requestedSampleRate) }
    }

    private fun mapMedia3EncodingToAudioFormat(media3Encoding: Int): Int {
        return when (media3Encoding) {
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> AudioFormat.ENCODING_PCM_24BIT_PACKED
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> AudioFormat.ENCODING_PCM_32BIT
            else -> AudioFormat.ENCODING_PCM_16BIT
        }
    }
}
