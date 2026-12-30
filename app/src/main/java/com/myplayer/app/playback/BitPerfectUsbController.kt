package com.myplayer.app.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.myplayer.app.playback.usb.PassPcm
import com.myplayer.app.playback.usb.UsbAudioDescriptors
import com.myplayer.app.playback.usb.UsbDacVolume
import com.myplayer.app.playback.usb.UsbPassNative
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.pow

internal fun computeSafePhoneOutputSampleRateHz(
    inputSampleRateHz: Int,
    requestedHz: Int,
    hasBtOutput: Boolean,
    btSampleRates: List<Int>,
    hasWiredOutput: Boolean,
    wiredSampleRates: List<Int>,
    sdkInt: Int,
    manufacturer: String,
    crossfadeActive: Boolean
): Int {
    if (requestedHz <= 0) return 0
    if (requestedHz <= 48_000) return requestedHz
    val safe48Floor = maxOf(inputSampleRateHz.coerceAtMost(48_000), 48_000)

    if (hasBtOutput) {
        if (crossfadeActive) {
            return safe48Floor
        }
        if (btSampleRates.isNotEmpty() && btSampleRates.any { it >= requestedHz }) {
            return requestedHz
        }
        // Standard Bluetooth A2DP/BLE (SBC/AAC/aptX/SSC/LC3) runs at 44.1/48 kHz
        return safe48Floor
    }

    if (hasWiredOutput) {
        if (wiredSampleRates.isNotEmpty() && wiredSampleRates.none { it >= requestedHz }) {
            return wiredSampleRates.maxOrNull()?.coerceAtMost(requestedHz) ?: 48_000
        }
    }

    val isLegacySamsung = sdkInt <= Build.VERSION_CODES.TIRAMISU &&
        manufacturer.equals("samsung", ignoreCase = true)
    if (isLegacySamsung || crossfadeActive) {
        return safe48Floor
    }

    return requestedHz
}

enum class UsbOutputTier(val label: String) {
    NONE("Standard AudioTrack"),
    BIT_PERFECT_MIXER("Android 14+ Bit-Perfect Mixer"),
    AAUDIO_EXCLUSIVE("AAudio Exclusive Direct"),
    USB_DIRECT("Direct USB Audio (usbdevfs)")
}

data class UsbDacStatus(
    val connected: Boolean = false,
    val deviceName: String? = null,
    val activeSampleRateHz: Int = 0,
    val bitPerfectActive: Boolean = false,
    val activeBitDepth: Int = 16,
    val requiresAndroid14: Boolean = Build.VERSION.SDK_INT < 24,
    val activeTier: UsbOutputTier = UsbOutputTier.NONE,
    val permissionRequired: Boolean = false,
    val hardwareVolumeSupported: Boolean = false,
    val hardwareVolumeDb: Double? = null,
    val supportedSampleRates: List<Int> = emptyList(),
)

/** Active native USB (`usbdevfs`) or `AAudio` exclusive output transport owned by [UsbDirectAudioSink]. */
internal class ActiveNativeTransport(
    val tier: UsbOutputTier,
    val handle: Long,
    val sampleRate: Int,
    val channels: Int,
    val wireBits: Int,
    val sourceChannels: Int,
    val capacityFrames: Int,
    private val usbConnection: UsbDeviceConnection?,
    val dacVolume: UsbDacVolume?,
    private val onReleased: () -> Unit,
) {
    @Volatile
    private var released = false

    fun write(buffer: java.nio.ByteBuffer): Int {
        if (released || handle == 0L) return 0
        val offset = buffer.position()
        val length = buffer.remaining()
        val written = when (tier) {
            UsbOutputTier.USB_DIRECT -> UsbPassNative.usbWrite(handle, buffer, offset, length)
            UsbOutputTier.AAUDIO_EXCLUSIVE -> UsbPassNative.exclusiveWrite(handle, buffer, offset, length)
            else -> 0
        }
        if (written > 0) buffer.position(offset + written)
        return written
    }

    fun play(playing: Boolean) {
        if (released || handle == 0L) return
        when (tier) {
            UsbOutputTier.USB_DIRECT -> UsbPassNative.usbPlay(handle, playing)
            UsbOutputTier.AAUDIO_EXCLUSIVE -> UsbPassNative.exclusivePlay(handle, playing)
            else -> Unit
        }
    }

    fun flush() {
        if (released || handle == 0L) return
        when (tier) {
            UsbOutputTier.USB_DIRECT -> UsbPassNative.usbFlush(handle)
            UsbOutputTier.AAUDIO_EXCLUSIVE -> UsbPassNative.exclusiveFlush(handle)
            else -> Unit
        }
    }

    fun playedFrames(): Long {
        if (released || handle == 0L) return 0L
        return when (tier) {
            UsbOutputTier.USB_DIRECT -> UsbPassNative.usbPlayed(handle)
            UsbOutputTier.AAUDIO_EXCLUSIVE -> UsbPassNative.exclusivePlayed(handle)
            else -> 0L
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { dacVolume?.release(restoreOriginal = true) }
        runCatching {
            when (tier) {
                UsbOutputTier.USB_DIRECT -> UsbPassNative.usbClose(handle)
                UsbOutputTier.AAUDIO_EXCLUSIVE -> UsbPassNative.exclusiveClose(handle)
                else -> Unit
            }
        }
        runCatching { usbConnection?.close() }
        onReleased()
    }
}

/**
 * Unified Multi-Tier Bit-Perfect & USB DAC Controller for MyPlayer.
 *
 * Output tiers (in priority order when enabled):
 * 1. Direct USB Isochronous (`usbdevfs` via `libmyplayerusb.so`, API 24+) — bypasses Android's
 *    audio stack completely, sets DAC clock via UAC1/2/3 `SAM_FREQ_CONTROL`, and controls UAC Feature
 *    Unit hardware volume safely starting at <= -40 dB.
 * 2. Exclusive `AAudio` (`AAUDIO_SHARING_MODE_EXCLUSIVE`, API 27+) — bypasses AudioFlinger mixing
 *    for USB DACs and internal/wired outputs when enabled, strictly verified against granted rate/format.
 * 3. Synchronous Android 14+ `MIXER_BEHAVIOR_BIT_PERFECT` (API 34+) — configured synchronously
 *    inside [UsbDirectAudioSink.configure] before `AudioTrack` opens (up to 384 kHz, 16/24/32-bit,
 *    multi-channel), eliminating rebind glitches and OS mixer SRC.
 */
@OptIn(UnstableApi::class)
@Singleton
class BitPerfectUsbController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "BitPerfectUsb"
        private const val ACTION_USB_PERMISSION = "com.myplayer.app.USB_DAC_PERMISSION"
        private const val DEFAULT_STREAM_SAMPLE_RATE_HZ = 48_000
        private const val HAND_BACK_WAIT_MS = 1_500L
        const val MIN_DIRECT_DAC_API = 24
        const val MAX_USB_DAC_SAMPLE_RATE_HZ = 384_000

        fun isAndroid14OrHigher(): Boolean = Build.VERSION.SDK_INT >= 34

        @Volatile
        var isDirectUsbRoutingActive: Boolean = false
            private set

        private val sharedStatus = MutableStateFlow(UsbDacStatus())
        val liveStatus: StateFlow<UsbDacStatus> = sharedStatus.asStateFlow()

        @Volatile
        private var activeInstance: BitPerfectUsbController? = null

        fun requestUsbPermission(): Boolean = activeInstance?.requestUsbPermission() ?: false
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _status get() = sharedStatus
    val status: StateFlow<UsbDacStatus> = sharedStatus.asStateFlow()

    @Volatile
    var isEnabled: Boolean = false
        private set

    @Volatile
    var isUsbExclusiveEnabled: Boolean = false
        private set

    @Volatile
    var isInternalDirectEnabled: Boolean = false
        private set

    @Volatile
    var isSoftwareVolumeUsb: Boolean = false
        private set

    @Volatile
    private var lastStreamSampleRateHz: Int = DEFAULT_STREAM_SAMPLE_RATE_HZ

    @Volatile
    private var lastPcmEncoding: Int = AudioFormat.ENCODING_PCM_16BIT

    @Volatile
    private var lastChannelCount: Int = 2

    @Volatile
    private var lastAppliedMixerKey: String? = null

    @Volatile
    private var lastAppliedMixerDac: AudioDeviceInfo? = null

    /** Prevents prompt loops once permission dialog is shown for the same attached device. */
    @Volatile
    private var promptedUsbDeviceKey: String? = null

    @Volatile
    private var activeNativeTransportRef: ActiveNativeTransport? = null

    @Volatile
    private var lastUsbDirectClosedAtMs: Long = 0L

    /** Negative cache of failed `(tier:rate:bits:deviceId)` combinations cleared on hotplug/settings change. */
    private val failedTransportKeys = ConcurrentHashMap.newKeySet<String>()

    /** Callback notified when USB permission or settings change so active sinks can refresh. */
    var onOutputConfigChanged: (() -> Unit)? = null

    @Volatile
    var activeMedia3PcmEncoding: Int = C.ENCODING_INVALID
        private set

    @Volatile
    var activeTargetSampleRateHz: Int = 0
        private set

    @Volatile
    var isCurrentTrackOnline: Boolean = false
        private set

    @Volatile
    var phoneOutputSampleRateHz: Int = 0
        private set

    @Volatile
    var isCrossfadeConfigured: Boolean = false

    fun setCurrentTrackIsOnline(online: Boolean) {
        isCurrentTrackOnline = online
    }

    fun setPhoneOutputSampleRateHz(hz: Int) {
        val sanitized = com.myplayer.app.data.preferences.PhoneHiResSampleRate.fromHz(hz).hz
        if (phoneOutputSampleRateHz == sanitized) return
        phoneOutputSampleRateHz = sanitized
        failedTransportKeys.clear()
        onOutputConfigChanged?.invoke()
    }

    /**
     * Resolves a safe phone-output upsampling target for non-USB routes (Bluetooth A2DP/BLE,
     * wired 3.5mm/USB-C earphones, or internal speaker).
     *
     * On Samsung OneUI / Android <= 13, forcing a 96 kHz AudioTrack on Bluetooth A2DP (44.1/48 kHz)
     * or wired routes that don't natively advertise 96 kHz triggers Direct/UHQA mixer rebinds that
     * drop stream volume sharply (e.g. 30% -> 5%) on every song transition.
     */
    fun resolveSafePhoneOutputSampleRateHz(inputSampleRateHz: Int): Int {
        val requested = phoneOutputSampleRateHz
        if (requested <= 0) return 0
        if (requested <= 48_000) return requested

        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull().orEmpty()

        val btOutput = outputs.firstOrNull { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
                dev.type == AudioDeviceInfo.TYPE_HEARING_AID
        }
        val wiredOutput = outputs.firstOrNull { dev ->
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                dev.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }

        return computeSafePhoneOutputSampleRateHz(
            inputSampleRateHz = inputSampleRateHz,
            requestedHz = requested,
            hasBtOutput = btOutput != null,
            btSampleRates = btOutput?.sampleRates?.filter { it > 0 }.orEmpty(),
            hasWiredOutput = wiredOutput != null,
            wiredSampleRates = wiredOutput?.sampleRates?.filter { it > 0 }.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            crossfadeActive = isCrossfadeConfigured
        )
    }

    /**
     * Resolves the target DAC sample rate for [inputSampleRateHz].
     * Online streams (typically 44.1/48 kHz) are upsampled to 96 kHz when a connected USB DAC
     * supports 96 kHz, matching local 96 kHz FLAC playback.
     */
    fun resolveTargetSampleRateHz(inputSampleRateHz: Int): Int {
        val baseRate = (if (inputSampleRateHz > 0) inputSampleRateHz else DEFAULT_STREAM_SAMPLE_RATE_HZ)
            .coerceAtMost(MAX_USB_DAC_SAMPLE_RATE_HZ)
        val dac = findConnectedUsbDac()
        val usbAttached = dac != null || findUsbAudioDevice() != null
        if (!usbAttached) {
            if (phoneOutputSampleRateHz > 0) {
                return resolveSafePhoneOutputSampleRateHz(baseRate).takeIf { it > 0 } ?: baseRate
            }
            return baseRate
        }
        if (!isCurrentTrackOnline || baseRate >= 96_000) return baseRate
        val dacRates = dac?.sampleRates?.filter { it in 8_000..MAX_USB_DAC_SAMPLE_RATE_HZ }.orEmpty()
        if (96_000 in dacRates) return 96_000
        if (dacRates.any { it >= 96_000 }) return pickBestSampleRate(dacRates.toIntArray(), 96_000)
        if (dacRates.isEmpty()) return 96_000
        return baseRate
    }

    private val managedPlayers = Collections.newSetFromMap(
        Collections.synchronizedMap(WeakHashMap<ExoPlayer, Boolean>())
    )

    private val usbPinnedPlayers = Collections.newSetFromMap(
        Collections.synchronizedMap(WeakHashMap<ExoPlayer, Boolean>())
    )

    private val mediaAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private fun isUsbAudioDeviceType(device: AudioDeviceInfo): Boolean = when (device.type) {
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> true
        else -> false
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (addedDevices.none(::isUsbAudioDeviceType)) return
            failedTransportKeys.clear()
            handleDeviceTopologyChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.none(::isUsbAudioDeviceType)) return
            failedTransportKeys.clear()
            promptedUsbDeviceKey = null
            handleDeviceTopologyChanged()
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    failedTransportKeys.clear()
                    handleDeviceTopologyChanged()
                    maybeRequestUsbPermission(force = false)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    failedTransportKeys.clear()
                    promptedUsbDeviceKey = null
                    handleDeviceTopologyChanged()
                }
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    Log.i(TAG, "USB DAC permission result: granted=$granted")
                    if (granted) {
                        failedTransportKeys.clear()
                        onOutputConfigChanged?.invoke()
                    }
                    handleDeviceTopologyChanged()
                }
                "android.media.VOLUME_CHANGED_ACTION" -> {
                    syncVolumeToActiveNativeDac()
                }
            }
        }
    }

    init {
        activeInstance = this
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
                addAction(ACTION_USB_PERMISSION)
                addAction("android.media.VOLUME_CHANGED_ACTION")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(usbReceiver, filter)
            }
        }
        handleDeviceTopologyChanged()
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

    fun isBitPerfectRequested(): Boolean = isEnabled || isUsbExclusiveEnabled

    fun setBitPerfectEnabled(
        enabled: Boolean,
        streamSampleRateHz: Int = lastStreamSampleRateHz,
        usbExclusive: Boolean = isUsbExclusiveEnabled,
        internalDirect: Boolean = isInternalDirectEnabled,
        softwareVolumeUsb: Boolean = isSoftwareVolumeUsb,
    ) {
        val prevUsb = isUsbExclusiveEnabled
        val prevBitPerfect = isEnabled
        val prevInternal = isInternalDirectEnabled
        isEnabled = enabled
        isUsbExclusiveEnabled = usbExclusive
        isInternalDirectEnabled = internalDirect
        isSoftwareVolumeUsb = softwareVolumeUsb
        if (streamSampleRateHz > 0) {
            lastStreamSampleRateHz = streamSampleRateHz
        }
        failedTransportKeys.clear()

        val activeDac = findConnectedUsbDac()
        val activeUsbDev = findUsbAudioDevice()
        isDirectUsbRoutingActive = (isEnabled || isUsbExclusiveEnabled) && (activeDac != null || activeUsbDev != null)

        if (isUsbExclusiveEnabled && activeUsbDev != null && usbManager?.hasPermission(activeUsbDev) == false) {
            maybeRequestUsbPermission(force = prevUsb != usbExclusive)
        }

        if (!isBitPerfectRequested()) {
            clearBitPerfectMixer()
            activeMedia3PcmEncoding = C.ENCODING_INVALID
            activeTargetSampleRateHz = 0
            if (activeNativeTransportRef?.tier == UsbOutputTier.USB_DIRECT ||
                activeNativeTransportRef?.tier == UsbOutputTier.AAUDIO_EXCLUSIVE
            ) {
                activeNativeTransportRef?.release()
            }
            applyPreferredUsbRouteToAllPlayers()
            if (prevBitPerfect != enabled || prevUsb != usbExclusive || prevInternal != internalDirect) {
                onOutputConfigChanged?.invoke()
            }
        } else {
            val rebindNeeded = if (activeDac != null && Build.VERSION.SDK_INT >= 34 && activeNativeTransportRef == null) {
                applyBitPerfectForRate(lastStreamSampleRateHz, lastPcmEncoding, lastChannelCount)
            } else {
                false
            }
            applyPreferredUsbRouteToAllPlayers()
            if (rebindNeeded || prevBitPerfect != enabled || prevUsb != usbExclusive || prevInternal != internalDirect) {
                onOutputConfigChanged?.invoke()
            }
        }
        refreshUsbState()
    }

    /**
     * Called from ExoPlayer's `AnalyticsListener.onAudioInputFormatChanged` to keep metadata synced.
     * Note: actual AudioTrack / USB negotiation happens synchronously inside [UsbDirectAudioSink.configure].
     */
    fun onStreamFormatChanged(
        sampleRateHz: Int,
        media3PcmEncoding: Int = C.ENCODING_PCM_16BIT,
        channelCount: Int = 2,
    ) {
        val validRate = if (sampleRateHz > 0) sampleRateHz else DEFAULT_STREAM_SAMPLE_RATE_HZ
        val androidEncoding = mapMedia3EncodingToAudioFormat(media3PcmEncoding)
        lastStreamSampleRateHz = validRate
        lastPcmEncoding = androidEncoding
        if (channelCount in 1..8) lastChannelCount = channelCount
        refreshUsbState()
    }

    /** Called when user explicitly taps "Grant USB DAC Access" in settings. */
    fun requestUsbPermission(): Boolean = maybeRequestUsbPermission(force = true)

    fun maybeRequestUsbPermission(force: Boolean): Boolean {
        val mgr = usbManager ?: return false
        val usbDev = findUsbAudioDevice() ?: return false
        if (mgr.hasPermission(usbDev)) return true
        val key = "${usbDev.vendorId}:${usbDev.productId}:${usbDev.deviceId}"
        if (!force && promptedUsbDeviceKey == key) return false
        promptedUsbDeviceKey = key
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pi = PendingIntent.getBroadcast(context, 0, intent, flags)
        runCatching { mgr.requestPermission(usbDev, pi) }
        return false
    }

    /**
     * Called synchronously inside [UsbDirectAudioSink.configure] before `DefaultAudioSink` creates
     * an `AudioTrack`, ensuring Android 14+ `MIXER_BEHAVIOR_BIT_PERFECT` matches exact source rate,
     * channels, and integer bit depth on frame 0 with zero rebind stutter.
     */
    fun prepareMixerForConfigure(
        sampleRateHz: Int,
        channelCount: Int,
        media3PcmEncoding: Int,
        sourceBits: Int,
    ): Boolean {
        if (!isBitPerfectRequested()) {
            clearBitPerfectMixer()
            activeMedia3PcmEncoding = C.ENCODING_INVALID
            activeTargetSampleRateHz = 0
            return false
        }
        val preferredAndroidEnc = when {
            sourceBits >= 32 || media3PcmEncoding == C.ENCODING_PCM_32BIT || media3PcmEncoding == C.ENCODING_PCM_32BIT_BIG_ENDIAN ->
                AudioFormat.ENCODING_PCM_32BIT
            sourceBits >= 24 || media3PcmEncoding == C.ENCODING_PCM_24BIT || media3PcmEncoding == C.ENCODING_PCM_24BIT_BIG_ENDIAN || media3PcmEncoding == C.ENCODING_PCM_FLOAT ->
                AudioFormat.ENCODING_PCM_24BIT_PACKED
            else -> AudioFormat.ENCODING_PCM_16BIT
        }
        return applyBitPerfectForRate(sampleRateHz, preferredAndroidEnc, channelCount)
    }

    /** Attempts to open Tier 1 Direct USB (`usbdevfs`) or Tier 2 Exclusive `AAudio`. Returns null to fall back cleanly. */
    internal fun openNativeTransportIfEligible(
        sampleRate: Int,
        channels: Int,
        sourceBits: Int,
    ): ActiveNativeTransport? {
        if (!UsbPassNative.loaded) return null
        if (sampleRate <= 0 || channels !in 1..8) return null

        // Tier 1: Direct USB Audio (usbdevfs, API 24+)
        if (isUsbExclusiveEnabled) {
            val usbDev = findUsbAudioDevice()
            val mgr = usbManager
            if (usbDev != null && mgr != null) {
                if (mgr.hasPermission(usbDev)) {
                    tryOpenDirectUsb(mgr, usbDev, sampleRate, channels, sourceBits)?.let { return it }
                } else {
                    refreshUsbState()
                }
            }
        }

        // Tier 2: AAudio EXCLUSIVE (API 27+) for USB DAC (when Direct USB unavailable/unpermitted) or wired/internal DAC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && (isUsbExclusiveEnabled || isInternalDirectEnabled)) {
            val targetDevice = when {
                isUsbExclusiveEnabled -> findConnectedUsbDac()
                isInternalDirectEnabled -> findConnectedWiredOrInternalDac()
                else -> null
            }
            if (targetDevice != null || isInternalDirectEnabled) {
                tryOpenExclusiveAAudio(targetDevice, sampleRate, channels, sourceBits)?.let { return it }
            }
        }
        return null
    }

    private fun tryOpenDirectUsb(
        mgr: UsbManager,
        device: UsbDevice,
        rate: Int,
        channels: Int,
        sourceBits: Int,
    ): ActiveNativeTransport? {
        val failKey = "usb:${device.vendorId}:${device.productId}:$rate:$channels:$sourceBits"
        if (failKey in failedTransportKeys) return null

        val conn = runCatching { mgr.openDevice(device) }.getOrNull() ?: return null
        var handle = 0L
        var volumeCtrl: UsbDacVolume? = null
        try {
            val rawDesc = conn.rawDescriptors ?: throw IllegalStateException("empty descriptors")
            val activeConfig = if (device.configurationCount > 0) device.getConfiguration(0).id else 1
            val parsed = UsbAudioDescriptors.parse(rawDesc, activeConfig)
                ?: throw IllegalStateException("no USB audio streaming interface")
            val candidatePlans = UsbAudioDescriptors.plans(parsed, rate, channels, sourceBits)
            if (candidatePlans.isEmpty()) throw IllegalStateException("no matching USB alt for ${rate}Hz ${sourceBits}bit")

            val bcdUsb = if (rawDesc.size >= 4) {
                (rawDesc[2].toInt() and 0xFF) or ((rawDesc[3].toInt() and 0xFF) shl 8)
            } else 0x0200

            val encoded = UsbAudioDescriptors.encodePlans(candidatePlans)
            handle = UsbPassNative.usbOpen(conn.fileDescriptor, encoded, bcdUsb)
            if (handle == 0L) throw IllegalStateException("usbOpen returned 0")
            val chosenIdx = UsbPassNative.usbChosen(handle)
            val chosenPlan = candidatePlans.getOrNull(chosenIdx) ?: candidatePlans.first()
            val capFrames = UsbPassNative.usbCapacity(handle).coerceAtLeast(1024)

            if (!isSoftwareVolumeUsb && parsed.volume != null) {
                volumeCtrl = UsbDacVolume.open(handle, parsed.volume)
                if (volumeCtrl != null) {
                    val sysVol = currentSystemVolumeNormalized()
                    val db = volumeToHardwareDb(sysVol, volumeCtrl.minDb, volumeCtrl.maxDb)
                    volumeCtrl.set(db)
                }
            }

            // Safety: on fixed-volume DACs (no UAC Feature Unit), avoid blasting full 0 dBFS into
            // low-impedance headphones if user isn't at full volume and software volume isn't opted in.
            val sysVol = currentSystemVolumeNormalized()
            if (volumeCtrl == null && !isSoftwareVolumeUsb && sysVol < 0.96f) {
                throw IllegalStateException("fixed-volume USB DAC while system volume < 96%")
            }

            val rates = parsed.settings.flatMap { alt ->
                if (alt.uac2) emptyList() else alt.rates.flatMap { (lo, hi) -> if (lo == hi) listOf(lo) else listOf(lo, hi) }
            }.distinct().sorted()

            val transport = ActiveNativeTransport(
                tier = UsbOutputTier.USB_DIRECT,
                handle = handle,
                sampleRate = chosenPlan.rate,
                channels = chosenPlan.channels,
                wireBits = chosenPlan.subslot * 8,
                sourceChannels = chosenPlan.sourceChannels,
                capacityFrames = capFrames,
                usbConnection = conn,
                dacVolume = volumeCtrl,
                onReleased = {
                    if (activeNativeTransportRef?.handle == handle) activeNativeTransportRef = null
                    lastUsbDirectClosedAtMs = SystemClock.elapsedRealtime()
                    refreshUsbState()
                }
            )
            activeNativeTransportRef = transport
            activeTargetSampleRateHz = chosenPlan.rate
            activeMedia3PcmEncoding = mapAudioFormatToMedia3Encoding(
                when {
                    sourceBits >= 32 -> AudioFormat.ENCODING_PCM_32BIT
                    sourceBits >= 24 -> AudioFormat.ENCODING_PCM_24BIT_PACKED
                    else -> AudioFormat.ENCODING_PCM_16BIT
                }
            )
            _status.value = UsbDacStatus(
                connected = true,
                deviceName = device.productName ?: findConnectedUsbDac()?.productName?.toString() ?: "USB-C External DAC",
                activeSampleRateHz = chosenPlan.rate,
                bitPerfectActive = true,
                activeBitDepth = sourceBits.coerceAtLeast(chosenPlan.bitResolution),
                activeTier = UsbOutputTier.USB_DIRECT,
                permissionRequired = false,
                hardwareVolumeSupported = volumeCtrl != null,
                hardwareVolumeDb = volumeCtrl?.currentDb,
                supportedSampleRates = rates.ifEmpty { listOf(chosenPlan.rate) },
            )
            Log.i(TAG, "Tier 1 USB_DIRECT open: ${chosenPlan.rate}Hz ${chosenPlan.subslot * 8}bit ${chosenPlan.channels}ch hwVol=${volumeCtrl != null}")
            return transport
        } catch (t: Throwable) {
            Log.w(TAG, "USB_DIRECT skipped/failed ($failKey): ${t.message}")
            failedTransportKeys.add(failKey)
            runCatching { volumeCtrl?.release(restoreOriginal = true) }
            if (handle != 0L) {
                runCatching { UsbPassNative.usbClose(handle) }
                lastUsbDirectClosedAtMs = SystemClock.elapsedRealtime()
            }
            runCatching { conn.close() }
            return null
        }
    }

    private fun tryOpenExclusiveAAudio(
        targetDevice: AudioDeviceInfo?,
        rate: Int,
        channels: Int,
        sourceBits: Int,
    ): ActiveNativeTransport? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        val devId = targetDevice?.id ?: 0
        val wireBits = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> 16
            sourceBits >= 32 -> 32
            sourceBits >= 24 -> 24
            else -> 16
        }
        if (sourceBits > 16 && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null

        val failKey = "aaudio:$devId:$rate:$channels:$wireBits"
        if (failKey in failedTransportKeys) return null

        return try {
            val handle = UsbPassNative.exclusiveOpen(rate, channels, wireBits, devId)
            if (handle == 0L) return null
            val capFrames = UsbPassNative.exclusiveCapacity(handle).coerceAtLeast(1024)
            val isUsbDev = targetDevice?.type in setOf(
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
            )
            val transport = ActiveNativeTransport(
                tier = UsbOutputTier.AAUDIO_EXCLUSIVE,
                handle = handle,
                sampleRate = rate,
                channels = channels,
                wireBits = wireBits,
                sourceChannels = channels,
                capacityFrames = capFrames,
                usbConnection = null,
                dacVolume = null,
                onReleased = {
                    if (activeNativeTransportRef?.handle == handle) activeNativeTransportRef = null
                    refreshUsbState()
                }
            )
            activeNativeTransportRef = transport
            activeTargetSampleRateHz = rate
            activeMedia3PcmEncoding = mapAudioFormatToMedia3Encoding(
                when {
                    wireBits >= 32 -> AudioFormat.ENCODING_PCM_32BIT
                    wireBits >= 24 -> AudioFormat.ENCODING_PCM_24BIT_PACKED
                    else -> AudioFormat.ENCODING_PCM_16BIT
                }
            )
            _status.value = UsbDacStatus(
                connected = isUsbDev || findConnectedUsbDac() != null,
                deviceName = targetDevice?.productName?.toString() ?: "Exclusive Audio Output",
                activeSampleRateHz = rate,
                bitPerfectActive = true,
                activeBitDepth = wireBits,
                activeTier = UsbOutputTier.AAUDIO_EXCLUSIVE,
                permissionRequired = isUsbExclusiveEnabled && findUsbAudioDevice()?.let { usbManager?.hasPermission(it) == false } == true,
                hardwareVolumeSupported = false,
                supportedSampleRates = targetDevice?.sampleRates?.filter { it > 0 }?.distinct()?.sorted() ?: listOf(rate),
            )
            Log.i(TAG, "Tier 2 AAUDIO_EXCLUSIVE open: dev=${targetDevice?.productName} ${rate}Hz ${wireBits}bit ${channels}ch")
            transport
        } catch (t: Throwable) {
            Log.w(TAG, "AAUDIO_EXCLUSIVE refused ($failKey): ${t.message}")
            failedTransportKeys.add(failKey)
            null
        }
    }

    /** Wait briefly after releasing usbdevfs so kernel `snd-usb-audio` re-attaches cleanly before normal output. */
    fun waitForUsbHandbackIfNeeded() {
        val elapsed = SystemClock.elapsedRealtime() - lastUsbDirectClosedAtMs
        if (lastUsbDirectClosedAtMs == 0L || elapsed >= HAND_BACK_WAIT_MS) return
        if (findConnectedUsbDac() != null) return
        val usbPresent = findUsbAudioDevice() != null
        if (!usbPresent) return
        val deadline = SystemClock.elapsedRealtime() + (HAND_BACK_WAIT_MS - elapsed)
        while (SystemClock.elapsedRealtime() < deadline) {
            if (findConnectedUsbDac() != null) break
            try {
                Thread.sleep(60L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }
    }

    fun markTransportFailure(tier: UsbOutputTier, rate: Int, channels: Int, bits: Int) {
        val devId = when (tier) {
            UsbOutputTier.USB_DIRECT -> findUsbAudioDevice()?.let { "${it.vendorId}:${it.productId}" } ?: "usb"
            UsbOutputTier.AAUDIO_EXCLUSIVE -> (findConnectedUsbDac()?.id ?: findConnectedWiredOrInternalDac()?.id ?: 0).toString()
            else -> return
        }
        val prefix = if (tier == UsbOutputTier.USB_DIRECT) "usb" else "aaudio"
        failedTransportKeys.add("$prefix:$devId:$rate:$channels:$bits")
    }

    fun syncVolumeToActiveNativeDac() {
        val transport = activeNativeTransportRef ?: return
        val volCtrl = transport.dacVolume ?: return
        if (transport.tier != UsbOutputTier.USB_DIRECT || isSoftwareVolumeUsb) return
        val db = volumeToHardwareDb(currentSystemVolumeNormalized(), volCtrl.minDb, volCtrl.maxDb)
        val applied = runCatching { volCtrl.set(db) }.getOrNull() ?: return
        _status.value = _status.value.copy(hardwareVolumeDb = applied)
    }

    private fun currentSystemVolumeNormalized(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        return cur.toFloat() / max.toFloat()
    }

    private fun volumeToHardwareDb(norm: Float, minDb: Double, maxDb: Double): Double {
        if (norm <= 0.001f) return minDb
        val floorDb = maxOf(minDb, -62.0)
        val topDb = minOf(maxDb, 0.0)
        val tapered = floorDb + (topDb - floorDb) * norm.toDouble().pow(0.75)
        return tapered.coerceIn(minDb, maxDb)
    }

    fun applyBitPerfectForRate(
        sampleRateHz: Int,
        pcmEncoding: Int = lastPcmEncoding,
        channelCount: Int = lastChannelCount,
    ): Boolean {
        val effectiveRate = (if (sampleRateHz > 0) sampleRateHz else DEFAULT_STREAM_SAMPLE_RATE_HZ)
            .coerceAtMost(MAX_USB_DAC_SAMPLE_RATE_HZ)
        lastStreamSampleRateHz = effectiveRate
        lastPcmEncoding = pcmEncoding
        lastChannelCount = channelCount.coerceIn(1, 8)

        val dac = findConnectedUsbDac()
        if (dac == null || !isBitPerfectRequested()) {
            clearBitPerfectMixer()
            activeMedia3PcmEncoding = C.ENCODING_INVALID
            activeTargetSampleRateHz = 0
            isDirectUsbRoutingActive = isBitPerfectRequested() && findUsbAudioDevice() != null
            refreshUsbState()
            return false
        }
        isDirectUsbRoutingActive = true

        val requestedTargetRate = resolveTargetSampleRateHz(effectiveRate)
        val targetRate = pickBestSampleRate(dac.sampleRates, requestedTargetRate)
        if (Build.VERSION.SDK_INT < 34) {
            lastAppliedMixerKey = null
            activeMedia3PcmEncoding = C.ENCODING_INVALID
            activeTargetSampleRateHz = 0
            refreshUsbState(activeSampleRate = targetRate)
            return false
        }

        val encodingPriority = buildEncodingPriority(pcmEncoding)
        val supportedBitPerfect = runCatching {
            audioManager.getSupportedMixerAttributes(dac)
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
        }.getOrDefault(emptyList())

        if (supportedBitPerfect.isNotEmpty()) {
            val bestMatch = selectBestSupportedMixerAttributes(
                candidates = supportedBitPerfect,
                requestedSampleRate = requestedTargetRate,
                requestedChannels = lastChannelCount,
                encodingPriority = encodingPriority,
            )
            if (bestMatch != null) {
                val matchedRate = bestMatch.format.sampleRate
                val matchedEnc = bestMatch.format.encoding
                val matchedCh = bestMatch.format.channelCount
                val mixerKey = "${dac.id}:$matchedRate:$matchedEnc:$matchedCh"
                if (mixerKey == lastAppliedMixerKey && _status.value.activeTier == UsbOutputTier.BIT_PERFECT_MIXER) {
                    return false
                }
                if (lastAppliedMixerKey != null) {
                    runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, lastAppliedMixerDac ?: dac) }
                }
                val applied = runCatching {
                    audioManager.setPreferredMixerAttributes(mediaAttributes, dac, bestMatch)
                }.getOrDefault(false)
                val verified = applied && runCatching {
                    audioManager.getPreferredMixerAttributes(mediaAttributes, dac)
                        ?.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                }.getOrDefault(true)
                if (verified) {
                    lastAppliedMixerKey = mixerKey
                    lastAppliedMixerDac = dac
                    activeMedia3PcmEncoding = mapAudioFormatToMedia3Encoding(matchedEnc)
                    activeTargetSampleRateHz = matchedRate
                    val bits = encodingToBitDepth(matchedEnc)
                    _status.value = UsbDacStatus(
                        connected = true,
                        deviceName = dac.productName?.toString(),
                        activeSampleRateHz = matchedRate,
                        bitPerfectActive = true,
                        activeBitDepth = bits,
                        activeTier = UsbOutputTier.BIT_PERFECT_MIXER,
                        permissionRequired = isUsbExclusiveEnabled && findUsbAudioDevice()?.let { usbManager?.hasPermission(it) == false } == true,
                        supportedSampleRates = dac.sampleRates.filter { it > 0 }.distinct().sorted(),
                    )
                    Log.d(TAG, "Tier 3 BIT_PERFECT_MIXER active on ${dac.productName} @ ${matchedRate}Hz ${bits}bit ${matchedCh}ch")
                    return true
                }
            }
        }

        // Constructed AudioMixerAttributes fallback on API 34+
        val channelMask = channelMaskForCount(lastChannelCount)
        for (encoding in encodingPriority) {
            val mixerKey = "${dac.id}:$targetRate:$encoding:$lastChannelCount"
            if (mixerKey == lastAppliedMixerKey && _status.value.activeTier == UsbOutputTier.BIT_PERFECT_MIXER) {
                return false
            }
            val format = runCatching {
                AudioFormat.Builder()
                    .setSampleRate(targetRate)
                    .setEncoding(encoding)
                    .setChannelMask(channelMask)
                    .build()
            }.getOrNull() ?: continue

            val mixerAttrs = AudioMixerAttributes.Builder(format)
                .setMixerBehavior(AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT)
                .build()

            if (lastAppliedMixerKey != null) {
                runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, lastAppliedMixerDac ?: dac) }
            }
            val applied = runCatching {
                audioManager.setPreferredMixerAttributes(mediaAttributes, dac, mixerAttrs)
            }.getOrDefault(false)
            if (applied) {
                lastAppliedMixerKey = mixerKey
                lastAppliedMixerDac = dac
                activeMedia3PcmEncoding = mapAudioFormatToMedia3Encoding(encoding)
                activeTargetSampleRateHz = targetRate
                val bits = encodingToBitDepth(encoding)
                _status.value = UsbDacStatus(
                    connected = true,
                    deviceName = dac.productName?.toString(),
                    activeSampleRateHz = targetRate,
                    bitPerfectActive = true,
                    activeBitDepth = bits,
                    activeTier = UsbOutputTier.BIT_PERFECT_MIXER,
                    permissionRequired = isUsbExclusiveEnabled && findUsbAudioDevice()?.let { usbManager?.hasPermission(it) == false } == true,
                    supportedSampleRates = dac.sampleRates.filter { it > 0 }.distinct().sorted(),
                )
                return true
            }
        }

        lastAppliedMixerKey = null
        lastAppliedMixerDac = null
        activeMedia3PcmEncoding = C.ENCODING_INVALID
        activeTargetSampleRateHz = 0
        runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, dac) }
        refreshUsbState(activeSampleRate = targetRate)
        return false
    }

    fun onServiceDestroyed() {
        activeNativeTransportRef?.release()
        clearBitPerfectMixer()
        isDirectUsbRoutingActive = false
    }

    private fun handleDeviceTopologyChanged() {
        val dac = findConnectedUsbDac()
        val usbDev = findUsbAudioDevice()
        if (dac == null && usbDev == null) {
            activeNativeTransportRef?.release()
            clearBitPerfectMixer()
            activeMedia3PcmEncoding = C.ENCODING_INVALID
            activeTargetSampleRateHz = 0
            isDirectUsbRoutingActive = false
            _status.value = UsbDacStatus(connected = false)
            applyPreferredUsbRouteToAllPlayers()
            return
        }

        isDirectUsbRoutingActive = isBitPerfectRequested()
        if (isBitPerfectRequested()) {
            applyPreferredUsbRouteToAllPlayers()
            if (isUsbExclusiveEnabled && usbDev != null && usbManager?.hasPermission(usbDev) == false) {
                maybeRequestUsbPermission(force = false)
            }
            onOutputConfigChanged?.invoke()
        } else {
            clearBitPerfectMixer()
        }
        refreshUsbState()
    }

    private fun applyPreferredUsbRouteToAllPlayers() {
        val snapshot = synchronized(managedPlayers) { managedPlayers.toList() }
        for (player in snapshot) {
            applyPreferredUsbRouteToPlayer(player)
        }
    }

    private fun applyPreferredUsbRouteToPlayer(player: ExoPlayer) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val targetDac = if (isBitPerfectRequested()) findConnectedUsbDac() else null
        isDirectUsbRoutingActive = targetDac != null || (isBitPerfectRequested() && findUsbAudioDevice() != null)
        // Never overwrite Separate Sound / Multi-Output preferred device pinning (e.g. Bluetooth / Speaker)
        if (AudioOutputRouterManager.isSplitOutputPinActive && targetDac == null) {
            usbPinnedPlayers.remove(player)
            return
        }
        if (targetDac != null) {
            if (AudioOutputRouterManager.isSplitOutputPinActive) return
            usbPinnedPlayers.add(player)
            mainHandler.post {
                if (!AudioOutputRouterManager.isSplitOutputPinActive) {
                    runCatching {
                        player.setPreferredAudioDevice(targetDac)
                    }.onFailure { e ->
                        Log.w(TAG, "Failed setPreferredAudioDevice(usb=$targetDac): ${e.message}")
                    }
                }
            }
        } else if (usbPinnedPlayers.remove(player)) {
            mainHandler.post {
                if (!AudioOutputRouterManager.isSplitOutputPinActive) {
                    runCatching {
                        player.setPreferredAudioDevice(null)
                    }.onFailure { e ->
                        Log.w(TAG, "Failed clearing USB setPreferredAudioDevice: ${e.message}")
                    }
                }
            }
        }
    }

    private fun clearBitPerfectMixer() {
        val prevDac = lastAppliedMixerDac
        lastAppliedMixerKey = null
        lastAppliedMixerDac = null
        if (Build.VERSION.SDK_INT >= 34) {
            val target = findConnectedUsbDac() ?: prevDac
            target?.let { dac ->
                runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, dac) }
            }
        }
    }

    private fun refreshUsbState(activeSampleRate: Int = 0) {
        val native = activeNativeTransportRef
        if (native != null) {
            _status.value = _status.value.copy(
                connected = true,
                bitPerfectActive = true,
                activeSampleRateHz = native.sampleRate,
                activeBitDepth = native.wireBits,
                activeTier = native.tier,
                hardwareVolumeSupported = native.dacVolume != null,
                hardwareVolumeDb = native.dacVolume?.currentDb,
            )
            return
        }
        val audioDac = findConnectedUsbDac()
        val usbDev = findUsbAudioDevice()
        val connected = audioDac != null || usbDev != null
        val permRequired = connected && isUsbExclusiveEnabled && usbDev != null && (usbManager?.hasPermission(usbDev) == false)
        val rates = audioDac?.sampleRates?.filter { it > 0 }?.distinct()?.sorted().orEmpty()
        val mixerActive = _status.value.activeTier == UsbOutputTier.BIT_PERFECT_MIXER && lastAppliedMixerKey != null && audioDac != null && isBitPerfectRequested()
        _status.value = UsbDacStatus(
            connected = connected,
            deviceName = audioDac?.productName?.toString() ?: usbDev?.productName ?: usbDev?.deviceName,
            activeSampleRateHz = when {
                !connected -> 0
                mixerActive -> activeTargetSampleRateHz
                activeSampleRate > 0 -> activeSampleRate
                else -> lastStreamSampleRateHz
            },
            bitPerfectActive = mixerActive,
            activeBitDepth = if (mixerActive) encodingToBitDepth(mapMedia3EncodingToAudioFormat(activeMedia3PcmEncoding)) else 16,
            activeTier = if (mixerActive) UsbOutputTier.BIT_PERFECT_MIXER else UsbOutputTier.NONE,
            permissionRequired = permRequired,
            hardwareVolumeSupported = false,
            supportedSampleRates = rates,
        )
    }

    fun findUsbAudioDevice(): UsbDevice? {
        val devices = usbManager?.deviceList?.values ?: return null
        return devices.firstOrNull { dev ->
            (0 until dev.interfaceCount).any { idx ->
                val intf = dev.getInterface(idx)
                intf.interfaceClass == UsbConstants.USB_CLASS_AUDIO && intf.interfaceSubclass == 2
            }
        }
    }

    fun findConnectedUsbDac(): AudioDeviceInfo? {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
        }.getOrDefault(emptyList())

        return outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY }
    }

    private fun findConnectedWiredOrInternalDac(): AudioDeviceInfo? {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
        }.getOrDefault(emptyList())
        return outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            } else null
    }

    private fun pickBestSampleRate(supported: IntArray?, requestedHz: Int): Int {
        val cappedRequest = requestedHz.coerceAtMost(MAX_USB_DAC_SAMPLE_RATE_HZ)
        if (supported == null || supported.isEmpty()) return cappedRequest
        val pool = supported.filter { it in 8_000..MAX_USB_DAC_SAMPLE_RATE_HZ }
        if (pool.isEmpty()) return cappedRequest
        if (cappedRequest in pool) return cappedRequest
        pool.filter { it % cappedRequest == 0 }.maxOrNull()?.let { return it }
        return pool.minByOrNull { abs(it - cappedRequest) } ?: cappedRequest
    }

    private fun buildEncodingPriority(streamEncoding: Int): IntArray {
        val ordered = LinkedHashSet<Int>()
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
        requestedChannels: Int,
        encodingPriority: IntArray,
    ): AudioMixerAttributes? {
        if (Build.VERSION.SDK_INT < 34 || candidates.isEmpty()) return null
        val cappedRequest = requestedSampleRate.coerceAtMost(MAX_USB_DAC_SAMPLE_RATE_HZ)
        val chCandidates = candidates.filter {
            it.format.channelCount == requestedChannels
        }.ifEmpty {
            candidates.filter {
                it.format.channelMask == AudioFormat.CHANNEL_OUT_STEREO || it.format.channelCount == 2
            }.ifEmpty { candidates }
        }
        val withinCap = chCandidates.filter {
            it.format.sampleRate in 8_000..MAX_USB_DAC_SAMPLE_RATE_HZ
        }.ifEmpty { chCandidates }

        for (enc in encodingPriority) {
            val byEnc = withinCap.filter { it.format.encoding == enc }
            if (byEnc.isEmpty()) continue
            byEnc.firstOrNull { it.format.sampleRate == cappedRequest }?.let { return it }
            byEnc.filter { it.format.sampleRate > 0 && it.format.sampleRate % cappedRequest == 0 }
                .maxByOrNull { it.format.sampleRate }
                ?.let { return it }
            byEnc.minByOrNull { abs(it.format.sampleRate - cappedRequest) }?.let { return it }
        }
        return withinCap.minByOrNull { abs(it.format.sampleRate - cappedRequest) }
    }

    private fun channelMaskForCount(channels: Int): Int = when (channels) {
        1 -> AudioFormat.CHANNEL_OUT_MONO
        2 -> AudioFormat.CHANNEL_OUT_STEREO
        4 -> AudioFormat.CHANNEL_OUT_QUAD
        6 -> AudioFormat.CHANNEL_OUT_5POINT1
        8 -> AudioFormat.CHANNEL_OUT_7POINT1_SURROUND
        else -> AudioFormat.CHANNEL_OUT_STEREO
    }

    private fun mapMedia3EncodingToAudioFormat(media3Encoding: Int): Int {
        return when (media3Encoding) {
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> AudioFormat.ENCODING_PCM_24BIT_PACKED
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> AudioFormat.ENCODING_PCM_32BIT
            C.ENCODING_PCM_FLOAT -> AudioFormat.ENCODING_PCM_24BIT_PACKED
            else -> AudioFormat.ENCODING_PCM_16BIT
        }
    }

    private fun mapAudioFormatToMedia3Encoding(androidEncoding: Int): Int {
        return when (androidEncoding) {
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> C.ENCODING_PCM_24BIT
            AudioFormat.ENCODING_PCM_32BIT -> C.ENCODING_PCM_32BIT
            else -> C.ENCODING_PCM_16BIT
        }
    }

    private fun encodingToBitDepth(androidEncoding: Int): Int {
        return when (androidEncoding) {
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
            AudioFormat.ENCODING_PCM_32BIT -> 32
            else -> 16
        }
    }
}