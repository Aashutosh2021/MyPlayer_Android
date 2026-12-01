package com.myplayer.app.playback.usb

import kotlin.math.floor

/** Control-pipe transport for UAC Feature Unit volume requests. */
internal fun interface UsbControlTransfer {
    fun transfer(type: Int, request: Int, value: Int, index: Int, data: ByteArray): Int
}

/**
 * UAC1/UAC2 Feature Unit hardware volume controller (`1/256 dB` units).
 *
 * On [open], attenuates the DAC safely to `<= -40 dB` ([StartDb]) and verifies with `GET_CUR`
 * read-back before audio plays. On [release], restores the DAC's original pre-session level.
 */
internal class UsbDacVolume private constructor(
    private val transfer: UsbControlTransfer,
    private val unit: UsbAudioDescriptors.VolumeUnit,
    private val ranges: List<IntRange>,
    private val steps: List<Int>,
    /** Pre-session per-channel values in 1/256 dB, restored on [release]. */
    private val original: List<Int>,
    val minDb: Double,
    val maxDb: Double,
) {
    var currentDb: Double = minDb
        private set

    @Volatile
    var isReleased: Boolean = false
        private set

    /** Quietest channel as found before opening, so restored levels never exceed the DAC's previous setting. */
    val originalDb: Double get() = original.min() / 256.0

    /** Sets every channel to [db] (clamped to `[minDb, maxDb]`) and returns the `GET_CUR` read-back dB. */
    @Synchronized
    fun set(db: Double): Double {
        if (isReleased) return currentDb
        val target = floor(db.coerceIn(minDb, maxDb) * 256.0).toInt()
        apply(unit.channels.indices.map { target })
        return currentDb
    }

    /** Steps volume by [deltaDb] relative to [currentDb] and returns the `GET_CUR` read-back dB. */
    @Synchronized
    fun step(deltaDb: Double): Double {
        if (isReleased || deltaDb == 0.0) return currentDb
        val maxStepDb = (steps.maxOfOrNull { it.coerceAtLeast(1) } ?: 1) / 256.0
        val effectiveDelta = if (deltaDb > 0.0) maxOf(deltaDb, maxStepDb) else deltaDb
        return set(currentDb + effectiveDelta)
    }

    /** Restores the DAC's original pre-session dB level and marks this controller released. */
    @Synchronized
    fun release(restoreOriginal: Boolean = true) {
        if (isReleased) return
        if (restoreOriginal) {
            runCatching { apply(original) }
        }
        isReleased = true
    }

    private fun apply(targets: List<Int>): Boolean {
        var loudest = Short.MIN_VALUE.toInt()
        var readBackOk = true
        unit.channels.forEachIndexed { i, channel ->
            val range = ranges[i]
            val step = steps[i].coerceAtLeast(1)
            // Round down to the DAC's step grid so hardware output never ends up louder than asked.
            val value = if (targets[i] <= range.first) {
                range.first
            } else {
                range.first + (targets[i].coerceAtMost(range.last) - range.first) / step * step
            }
            val bytes = byteArrayOf(value.toByte(), (value shr 8).toByte())
            transfer.transfer(0x21, SET_CUR, (VOLUME_CONTROL shl 8) or channel, index(), bytes)
            val settled = read(if (unit.uac2) UAC2_CUR else UAC1_GET_CUR, channel)
            if (settled == null) readBackOk = false
            loudest = maxOf(loudest, settled ?: value)
        }
        currentDb = loudest / 256.0
        return readBackOk
    }

    private fun index() = (unit.unitId shl 8) or unit.controlInterface

    private fun read(request: Int, channel: Int): Int? = Companion.read(transfer, unit, request, channel)

    companion object {
        private const val VOLUME_CONTROL = 0x02
        private const val SET_CUR = 0x01
        private const val UAC2_CUR = 0x01
        private const val UAC2_RANGE = 0x02
        private const val UAC1_GET_CUR = 0x81
        private const val UAC1_GET_MIN = 0x82
        private const val UAC1_GET_MAX = 0x83
        private const val UAC1_GET_RES = 0x84

        /** Startup safety attenuation ceiling in dB before any audio is written. */
        const val StartDb = -40

        /**
         * Opens a hardware volume controller for an active native USB handle (`UsbPassNative.usbOpen`),
         * applies startup safety attenuation (`<= -40 dB`), and confirms via `GET_CUR` read-back.
         */
        fun open(handle: Long, unit: UsbAudioDescriptors.VolumeUnit): UsbDacVolume? {
            if (handle == 0L) return null
            val transfer = UsbControlTransfer { type, request, value, index, data ->
                UsbPassNative.usbControl(handle, type, request, value, index, data)
            }
            return open(transfer, unit)
        }

        internal fun open(transfer: UsbControlTransfer, unit: UsbAudioDescriptors.VolumeUnit): UsbDacVolume? {
            if (unit.channels.isEmpty()) return null
            val ranges = mutableListOf<IntRange>()
            val steps = mutableListOf<Int>()
            val original = mutableListOf<Int>()
            for (channel in unit.channels) {
                val current = read(transfer, unit, if (unit.uac2) UAC2_CUR else UAC1_GET_CUR, channel) ?: return null
                original += current
                if (unit.uac2) {
                    val head = ByteArray(2)
                    val index = (unit.unitId shl 8) or unit.controlInterface
                    if (transfer.transfer(0xa1, UAC2_RANGE, (VOLUME_CONTROL shl 8) or channel, index, head) != 2) return null
                    val count = (head[0].toInt() and 0xff) or ((head[1].toInt() and 0xff) shl 8)
                    if (count !in 1..16) return null
                    val all = ByteArray(2 + count * 6)
                    if (transfer.transfer(0xa1, UAC2_RANGE, (VOLUME_CONTROL shl 8) or channel, index, all) != all.size) return null
                    fun s16(at: Int) = (all[at].toInt() and 0xff) or (all[at + 1].toInt() shl 8)
                    ranges += s16(2)..s16(2 + (count - 1) * 6 + 2)
                    steps += (0 until count).minOf { s16(2 + it * 6 + 4) }
                } else {
                    val min = read(transfer, unit, UAC1_GET_MIN, channel) ?: return null
                    val max = read(transfer, unit, UAC1_GET_MAX, channel) ?: return null
                    ranges += min..max
                    steps += read(transfer, unit, UAC1_GET_RES, channel) ?: 1
                }
            }
            val minDb = ranges.maxOf { it.first } / 256.0
            val maxDb = minOf(ranges.minOf { it.last }, 0) / 256.0
            if (minDb >= maxDb || minDb > StartDb) return null
            val volume = UsbDacVolume(transfer, unit, ranges, steps, original, minDb, maxDb)
            val readBackOk = volume.apply(original.map { minOf(it, StartDb * 256) })
            if (!readBackOk || volume.currentDb > StartDb.toDouble()) {
                volume.release(restoreOriginal = true)
                return null
            }
            return volume
        }

        private fun read(transfer: UsbControlTransfer, unit: UsbAudioDescriptors.VolumeUnit, request: Int, channel: Int): Int? {
            val data = ByteArray(2)
            val got = transfer.transfer(
                0xa1,
                request,
                (VOLUME_CONTROL shl 8) or channel,
                (unit.unitId shl 8) or unit.controlInterface,
                data,
            )
            return if (got == 2) ((data[0].toInt() and 0xff) or (data[1].toInt() shl 8)) else null
        }
    }
}
