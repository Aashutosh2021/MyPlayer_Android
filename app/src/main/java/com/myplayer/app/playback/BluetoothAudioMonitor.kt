package com.myplayer.app.playback

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class BluetoothCodecTelemetry(
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val codecName: String = "",
    val sampleRateHz: Int = 0,
    val bitsPerSample: Int = 0,
    val bitrateNote: String = "",
    val isLeAudio: Boolean = false,
    val hasConnectPermission: Boolean = true
) {
    /** Compact label suitable for the Now Playing header badge, e.g. `LDAC • 96k/24` or `AAC • 48k`. */
    val badgeLabel: String
        get() {
            if (!isConnected) return ""
            val base = when {
                codecName.isNotBlank() -> codecName
                isLeAudio -> "LC3 • LE"
                else -> "BT AUDIO"
            }
            val ratePart = when {
                sampleRateHz >= 1000 && sampleRateHz % 1000 == 0 -> "${sampleRateHz / 1000}k"
                sampleRateHz >= 1000 -> "${"%.1f".format(sampleRateHz / 1000.0)}k"
                else -> ""
            }
            val bitPart = if (bitsPerSample >= 16) "$bitsPerSample" else ""
            val spec = listOf(ratePart, bitPart).filter { it.isNotEmpty() }.joinToString("/")
            return if (spec.isNotEmpty()) "$base • $spec" else base
        }
}

/**
 * Pure parser for Android [BluetoothCodecConfig] fields so bitmasks, vendor names, and LDAC
 * nominal tiers can be verified deterministically in JVM unit tests.
 */
object BluetoothCodecParser {
    fun parseCodecName(codecType: Int, extendedCodecName: String? = null): String {
        val ext = extendedCodecName?.trim().orEmpty()
        if (ext.isNotEmpty()) {
            return when {
                ext.contains("LHDC", ignoreCase = true) -> "LHDC"
                ext.contains("APTX_LOSS", ignoreCase = true) -> "aptX Lossless"
                ext.contains("APTX_ADAPT", ignoreCase = true) -> "aptX Adaptive"
                ext.contains("SSC", ignoreCase = true) || ext.contains("SAMSUNG", ignoreCase = true) -> "SSC"
                else -> ext.replace('_', ' ')
            }
        }
        return when (codecType) {
            0 -> "SBC"
            1 -> "AAC"
            2 -> "aptX"
            3 -> "aptX HD"
            4 -> "LDAC"
            5 -> "LC3"
            6 -> "Opus"
            else -> if (codecType > 6) "LHDC / HD" else "BT Audio"
        }
    }

    fun parseSampleRateHz(sampleRateMaskOrHz: Int): Int {
        if (sampleRateMaskOrHz in 8000..384000) return sampleRateMaskOrHz
        return when {
            (sampleRateMaskOrHz and 0x20) != 0 -> 192_000
            (sampleRateMaskOrHz and 0x10) != 0 -> 176_400
            (sampleRateMaskOrHz and 0x08) != 0 -> 96_000
            (sampleRateMaskOrHz and 0x04) != 0 -> 88_200
            (sampleRateMaskOrHz and 0x02) != 0 -> 48_000
            (sampleRateMaskOrHz and 0x01) != 0 -> 44_100
            else -> 0
        }
    }

    fun parseBitsPerSample(bitsMaskOrValue: Int): Int {
        if (bitsMaskOrValue == 16 || bitsMaskOrValue == 24 || bitsMaskOrValue == 32) return bitsMaskOrValue
        return when {
            (bitsMaskOrValue and 0x04) != 0 -> 32
            (bitsMaskOrValue and 0x02) != 0 -> 24
            (bitsMaskOrValue and 0x01) != 0 -> 16
            else -> 0
        }
    }

    fun parseLdacBitrateNote(codecType: Int, codecSpecific1: Long): String {
        if (codecType != 4) return ""
        return when (codecSpecific1) {
            1000L -> "990 kbps"
            1001L -> "660 kbps"
            1002L -> "330 kbps"
            1003L -> "ABR"
            else -> ""
        }
    }
}

/**
 * Tracks active Bluetooth audio devices (A2DP + LE Audio) for:
 * 1. Live Bluetooth codec telemetry badge (LDAC / LHDC / aptX / AAC / SBC / LC3) in Now Playing.
 * 2. Safe Resume-on-Bluetooth-Connect when a new BT headset connects after service startup.
 */
@Singleton
class BluetoothAudioMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val ACTION_A2DP_CODEC_CHANGED = "android.bluetooth.a2dp.profile.action.CODEC_CONFIG_CHANGED"
        private const val ACTION_A2DP_ACTIVE_CHANGED = "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED"
        private const val EXTRA_CODEC_STATUS = "android.bluetooth.extra.CODEC_STATUS"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _telemetry = MutableStateFlow(BluetoothCodecTelemetry())
    val telemetry: StateFlow<BluetoothCodecTelemetry> = _telemetry.asStateFlow()

    @Volatile
    var resumeOnConnectEnabled: Boolean = false

    @Volatile
    var onBluetoothConnectedForResume: (() -> Unit)? = null

    private var started = false
    private var initialCallbackSeen = false
    private var a2dpProxy: BluetoothA2dp? = null
    private var pendingCodecRefresh: Runnable? = null

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) {
                a2dpProxy = proxy
                refreshFromSystem(codecStatusFromIntent = null)
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val hasBt = addedDevices.any { isBluetoothOutputType(it.type) }
            refreshFromSystem(codecStatusFromIntent = null)
            // AudioDeviceCallback immediately fires with existing devices on registration;
            // only auto-resume on subsequent hot-plug connections.
            if (!initialCallbackSeen) {
                initialCallbackSeen = true
                return
            }
            if (hasBt && resumeOnConnectEnabled) {
                onBluetoothConnectedForResume?.invoke()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshFromSystem(codecStatusFromIntent = null)
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == ACTION_A2DP_CODEC_CHANGED) {
                val statusParcelable = extractCodecStatus(intent)
                pendingCodecRefresh?.let { mainHandler.removeCallbacks(it) }
                val runnable = Runnable {
                    pendingCodecRefresh = null
                    refreshFromSystem(codecStatusFromIntent = statusParcelable)
                }
                pendingCodecRefresh = runnable
                mainHandler.postDelayed(runnable, 500L)
            } else {
                refreshFromSystem(codecStatusFromIntent = null)
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        initialCallbackSeen = false

        runCatching {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(ACTION_A2DP_CODEC_CHANGED)
                addAction(ACTION_A2DP_ACTIVE_CHANGED)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
            ContextCompat.registerReceiver(context, btReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        bindA2dpProxyIfPermitted()
        refreshFromSystem(codecStatusFromIntent = null)
    }

    fun stop() {
        if (!started) return
        started = false
        pendingCodecRefresh?.let { mainHandler.removeCallbacks(it) }
        pendingCodecRefresh = null
        onBluetoothConnectedForResume = null
        runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        runCatching { context.unregisterReceiver(btReceiver) }
        runCatching {
            val proxy = a2dpProxy
            if (proxy != null) {
                btManager?.adapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            }
        }
        a2dpProxy = null
    }

    fun hasBtConnectPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun bindA2dpProxyIfPermitted() {
        if (!hasBtConnectPermission()) return
        val adapter = btManager?.adapter ?: return
        if (a2dpProxy == null && adapter.isEnabled) {
            runCatching { adapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP) }
        }
    }

    private fun isBluetoothOutputType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_HEARING_AID) {
            return true
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
    }

    private fun isLeAudioType(type: Int): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
    }

    fun refreshFromSystem(codecStatusFromIntent: Any? = null) {
        val am = audioManager ?: return
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val btDevices = outputs.filter { isBluetoothOutputType(it.type) }
        if (btDevices.isEmpty()) {
            _telemetry.value = BluetoothCodecTelemetry(isConnected = false)
            return
        }

        // Prefer A2DP / BLE_HEADSET over generic broadcast/hearing-aid entries
        val preferred = btDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            ?: btDevices.firstOrNull { isLeAudioType(it.type) }
            ?: btDevices.first()

        val productName = preferred.productName?.toString()?.trim().orEmpty().ifBlank { "Bluetooth Audio" }
        val leAudio = isLeAudioType(preferred.type)
        val permitted = hasBtConnectPermission()

        if (!permitted) {
            _telemetry.value = BluetoothCodecTelemetry(
                isConnected = true,
                deviceName = productName,
                codecName = if (leAudio) "LC3" else "BT Audio",
                isLeAudio = leAudio,
                hasConnectPermission = false
            )
            return
        }

        bindA2dpProxyIfPermitted()
        val statusObj = codecStatusFromIntent ?: resolveCodecStatusReflective(preferred)
        val configObj = statusObj?.let { extractCodecConfig(it) }

        if (configObj != null) {
            val parsed = readCodecConfig(configObj)
            _telemetry.value = BluetoothCodecTelemetry(
                isConnected = true,
                deviceName = productName,
                codecName = parsed.codecName,
                sampleRateHz = parsed.sampleRateHz,
                bitsPerSample = parsed.bitsPerSample,
                bitrateNote = parsed.bitrateNote,
                isLeAudio = leAudio,
                hasConnectPermission = true
            )
        } else {
            _telemetry.value = BluetoothCodecTelemetry(
                isConnected = true,
                deviceName = productName,
                codecName = if (leAudio) "LC3" else "BT Audio",
                isLeAudio = leAudio,
                hasConnectPermission = true
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun extractCodecStatus(intent: Intent): Any? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(EXTRA_CODEC_STATUS, android.bluetooth.BluetoothCodecStatus::class.java)
            } else {
                intent.getParcelableExtra(EXTRA_CODEC_STATUS)
            }
        }.getOrNull()
    }

    private fun resolveCodecStatusReflective(preferredAudioDevice: AudioDeviceInfo): Any? {
        val proxy = a2dpProxy ?: return null
        val connectedDevices: List<BluetoothDevice> = runCatching { proxy.connectedDevices }.getOrNull() ?: return null
        if (connectedDevices.isEmpty()) return null

        val targetAddr = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) preferredAudioDevice.address else ""
        }.getOrNull().orEmpty()
        val matched = if (targetAddr.isNotBlank()) {
            connectedDevices.firstOrNull { it.address.equals(targetAddr, ignoreCase = true) }
        } else null
        val btDevice = matched ?: connectedDevices.firstOrNull() ?: return null

        return runCatching {
            val method = proxy.javaClass.getMethod("getCodecStatus", BluetoothDevice::class.java)
            method.invoke(proxy, btDevice)
        }.getOrNull()
    }

    private fun extractCodecConfig(statusObj: Any): Any? {
        return runCatching {
            val m = statusObj.javaClass.getMethod("getCodecConfig")
            m.invoke(statusObj)
        }.getOrNull()
    }

    private data class ParsedCodec(
        val codecName: String,
        val sampleRateHz: Int,
        val bitsPerSample: Int,
        val bitrateNote: String
    )

    private fun readCodecConfig(configObj: Any): ParsedCodec {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && configObj is BluetoothCodecConfig) {
            val extName = if (Build.VERSION.SDK_INT >= 35) {
                runCatching { configObj.extendedCodecType?.codecName }.getOrNull()
            } else {
                runCatching {
                    val m = configObj.javaClass.getMethod("getExtendedCodecType")
                    val extObj = m.invoke(configObj)
                    extObj?.javaClass?.getMethod("getCodecName")?.invoke(extObj) as? String
                }.getOrNull()
            }
            @Suppress("DEPRECATION")
            val codecType = configObj.codecType
            val sr = BluetoothCodecParser.parseSampleRateHz(configObj.sampleRate)
            val bits = BluetoothCodecParser.parseBitsPerSample(configObj.bitsPerSample)
            val spec1 = configObj.codecSpecific1
            return ParsedCodec(
                codecName = BluetoothCodecParser.parseCodecName(codecType, extName),
                sampleRateHz = sr,
                bitsPerSample = bits,
                bitrateNote = BluetoothCodecParser.parseLdacBitrateNote(codecType, spec1)
            )
        }

        // Reflective path for API 28..32 where BluetoothCodecConfig was hidden
        val codecType = runCatching { configObj.javaClass.getMethod("getCodecType").invoke(configObj) as? Int }.getOrNull() ?: -1
        val srMask = runCatching { configObj.javaClass.getMethod("getSampleRate").invoke(configObj) as? Int }.getOrNull() ?: 0
        val bitsMask = runCatching { configObj.javaClass.getMethod("getBitsPerSample").invoke(configObj) as? Int }.getOrNull() ?: 0
        val spec1 = runCatching { configObj.javaClass.getMethod("getCodecSpecific1").invoke(configObj) as? Long }.getOrNull() ?: 0L
        return ParsedCodec(
            codecName = BluetoothCodecParser.parseCodecName(codecType, null),
            sampleRateHz = BluetoothCodecParser.parseSampleRateHz(srMask),
            bitsPerSample = BluetoothCodecParser.parseBitsPerSample(bitsMask),
            bitrateNote = BluetoothCodecParser.parseLdacBitrateNote(codecType, spec1)
        )
    }
}
