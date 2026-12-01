// StageOutput.kt

package com.myplayer.app.myplayerfx.stage

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.os.Build

enum class OutputKind { PHONE, WIRED, BLUETOOTH, USB_DAC, HDMI }

/** where the music is playing, and whether that's a speaker (3d sound made for two ears doesn't work there) */
data class StageOutput(
    /** stays the same for one device across connections, so a choice made by hand sticks to it */
    val key: String,
    /** blank for the phone's speaker and wired headphones, the ui names those itself */
    val name: String,
    val kind: OutputKind,
    val guessedSpeaker: Boolean,
) {
    fun isSpeaker(settings: StageSettings): Boolean = settings.outputKinds[key] ?: guessedSpeaker

    companion object {
        val PhoneSpeaker = StageOutput("phone", "", OutputKind.PHONE, guessedSpeaker = true)

        // the kinds of bluetooth device that are boxes in a room rather than something on your ears
        private val SpeakerClasses = setOf(
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
            BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER,
        )

        fun kindOf(type: Int): OutputKind? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            -> OutputKind.PHONE
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            -> OutputKind.WIRED
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID,
            -> OutputKind.BLUETOOTH
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            -> OutputKind.USB_DAC
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC,
            -> OutputKind.HDMI
            else -> null
        }

        fun of(context: Context, device: AudioDeviceInfo?): StageOutput {
            if (device == null) return PhoneSpeaker
            val kind = kindOf(device.type) ?: return PhoneSpeaker
            if (kind == OutputKind.PHONE) return PhoneSpeaker
            val name = if (kind == OutputKind.WIRED) "" else device.productName?.toString()?.trim().orEmpty()
            val speaker = when {
                kind == OutputKind.HDMI -> true
                device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER -> true
                device.type == AudioDeviceInfo.TYPE_LINE_ANALOG || device.type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
                    device.type == AudioDeviceInfo.TYPE_AUX_LINE -> true
                kind == OutputKind.BLUETOOTH -> bluetoothSpeaker(context, device.address)
                else -> false
            }
            return StageOutput("${kind.name}:${device.type}:$name", name, kind, speaker)
        }

        // without the nearby devices permission there's no way to tell, and most bluetooth music goes to earbuds
        private fun bluetoothSpeaker(context: Context, address: String?): Boolean {
            if (address.isNullOrBlank()) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) return false
            return runCatching {
                val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
                adapter?.getRemoteDevice(address)?.bluetoothClass?.deviceClass in SpeakerClasses
            }.getOrDefault(false)
        }
    }
}
