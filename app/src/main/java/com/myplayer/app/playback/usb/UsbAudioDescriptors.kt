package com.myplayer.app.playback.usb

/**
 * Parses USB Audio Class (UAC1, UAC2, and UAC3 basic) raw descriptors and builds ranked
 * [UsbPlan] candidates for streaming PCM directly over `usbdevfs`.
 */
internal object UsbAudioDescriptors {

    /**
     * One candidate USB audio streaming configuration for the native driver (`UsbPassNative.usbOpen`).
     * Encodes to the 26-int stride expected by `usb_pass.cpp`.
     */
    data class UsbPlan(
        val controlInterface: Int,
        val streamingInterface: Int,
        val alt: Int,
        val uac2: Boolean,
        /** UAC2 clock source entity ID, and optional clock selector entity + pin (0 when none). */
        val clockId: Int,
        val selectorId: Int,
        val selectorPin: Int,
        val endpoint: Int,
        val endpointAttributes: Int,
        val maxPacket: Int,
        val interval: Int,
        /** UAC1: endpoint accepts `SET_CUR` sampling frequency control requests. */
        val rateControl: Boolean,
        /** Explicit feedback IN endpoint address, or `-1`. */
        val feedbackEndpoint: Int,
        val feedbackMaxPacket: Int,
        val rate: Int,
        /** Wire channel count on the DAC; extra channels beyond [sourceChannels] are zero-padded natively. */
        val channels: Int,
        /** Bytes per sample slot on the wire (`2..4`) and valid bit resolution (`16..32`). */
        val subslot: Int,
        val bitResolution: Int,
        /** Channel count written by the player. */
        val sourceChannels: Int = channels,
        /** Implicit feedback capture stream when an async output has no explicit feedback endpoint. */
        val implicit: Implicit? = null,
    ) {
        /** Serializes this plan into the 26-int layout read by `usb_pass.cpp`. */
        fun toIntArray(): IntArray {
            val imp = implicit
            return intArrayOf(
                controlInterface,
                streamingInterface,
                alt,
                if (uac2) 1 else 0,
                clockId,
                selectorId,
                selectorPin,
                endpoint,
                endpointAttributes,
                maxPacket,
                interval,
                if (rateControl) 1 else 0,
                feedbackEndpoint,
                feedbackMaxPacket,
                rate,
                channels,
                subslot,
                bitResolution,
                sourceChannels,
                imp?.streamingInterface ?: -1,
                imp?.alt ?: 0,
                imp?.endpoint ?: -1,
                imp?.maxPacket ?: 0,
                imp?.interval ?: 1,
                imp?.frameBytes ?: 0,
                if (imp?.rateControl == true) 1 else 0,
            )
        }
    }

    /** Capture stream used to pace an asynchronous output endpoint via implicit feedback. */
    data class Implicit(
        val streamingInterface: Int,
        val alt: Int,
        val endpoint: Int,
        val maxPacket: Int,
        val interval: Int,
        val frameBytes: Int,
        val rateControl: Boolean,
    )

    /** Unambiguous Feature Unit hardware volume node on the path from streaming terminal to output. */
    data class VolumeUnit(
        val controlInterface: Int,
        val unitId: Int,
        val uac2: Boolean,
        val channels: List<Int>,
    )

    data class Endpoint(
        val address: Int,
        val attributes: Int,
        val maxPacket: Int,
        val interval: Int,
        val syncAddress: Int,
        val rateControl: Boolean,
    ) {
        val isIn: Boolean get() = address and 0x80 != 0
        val isAsync: Boolean get() = (attributes shr 2) and 3 == 1
        val isImplicitFeedback: Boolean get() = (attributes shr 4) and 3 == 2
    }

    /** One usable alternate setting of an AudioStreaming interface. */
    data class UsbPcmAlt(
        val controlInterface: Int,
        val streamingInterface: Int,
        val alt: Int,
        val uac2: Boolean,
        val terminalLink: Int,
        val channels: Int,
        val subslot: Int,
        val bitResolution: Int,
        /** UAC1 supported sample-rate ranges (`low..high`; discrete rates have `low == high`). */
        val rates: List<Pair<Int, Int>>,
        val endpoint: Endpoint?,
        val feedback: Endpoint?,
        val clockId: Int = 0,
        val selectorId: Int = 0,
        val selectorPin: Int = 0,
        /** UAC3 basic device: packet-size inferred format fixed at 48 kHz. */
        val basic: Boolean = false,
        /** Fallback clock sources on the same control interface if [clockId] rejects a rate. */
        val otherClocks: List<Int> = emptyList(),
    )

    data class UsbDacDescription(
        val bcdUsb: Int,
        val alts: List<UsbPcmAlt>,
        val volume: VolumeUnit?,
        val captures: List<UsbPcmAlt> = emptyList(),
    ) {
        val settings: List<UsbPcmAlt> get() = alts
    }

    private class Entity(
        val id: Int,
        val subtype: Int,
        val source: List<Int>,
        val clock: Int,
        val terminalType: Int,
        val volumeChannels: List<Int>,
    )

    /**
     * Parses raw USB descriptors. When [activeConfig] is provided, only descriptors belonging
     * to that USB configuration are considered (preventing UAC2/UAC3 dual-config mixing).
     */
    fun parse(bytes: ByteArray, activeConfig: Int? = null): UsbDacDescription {
        var bcdUsb = 0
        var config = -1
        var wantedConfig = activeConfig
        var iface = -1
        var alt = 0
        var ifaceClass = 0
        var ifaceSub = 0
        var protocol = 0
        var control = -1
        val controlProtocol = HashMap<Int, Int>()
        val headers = mutableSetOf<Int>()
        val entities = HashMap<Pair<Int, Int>, Entity>()
        val outs = mutableListOf<UsbPcmAlt>()
        val ins = mutableListOf<UsbPcmAlt>()
        var current: UsbPcmAlt? = null
        var endpoints = mutableListOf<Endpoint>()

        fun finish() {
            val setting = current ?: return
            current = null
            val found = endpoints
            endpoints = mutableListOf()
            val iso = found.filter { it.attributes and 3 == 1 }
            val out = iso.firstOrNull { !it.isIn && (it.attributes shr 4) and 3 == 0 }
            val input = iso.firstOrNull { it.isIn && (it.attributes shr 4) and 3 != 1 }
            val data = out ?: input ?: return
            val feedback = if (out == null) {
                null
            } else {
                iso.firstOrNull { ep -> ep.isIn && ((ep.attributes shr 4) and 3 == 1 || ep.address == out.syncAddress) }
            }
            val full = if (setting.basic) basicFormat(setting, data) ?: return else setting
            val done = full.copy(endpoint = data, feedback = feedback)
            if (out != null) outs += done else ins += done
        }

        var offset = 0
        while (offset + 2 <= bytes.size) {
            val length = bytes[offset].toInt() and 0xff
            if (length < 2 || offset + length > bytes.size) break
            val d = bytes.copyOfRange(offset, offset + length)
            offset += length
            fun u(i: Int) = if (i < d.size) d[i].toInt() and 0xff else 0
            fun u16(i: Int) = u(i) or (u(i + 1) shl 8)
            fun u24(i: Int) = u16(i) or (u(i + 2) shl 16)
            val type = u(1)
            if (type == 0x01) bcdUsb = u16(2)
            if (type == 0x02) {
                finish()
                config = u(5)
                if (wantedConfig == null) wantedConfig = config
                continue
            }
            if (config != -1 && config != wantedConfig) continue
            when (type) {
                0x04 -> {
                    finish()
                    iface = u(2)
                    alt = u(3)
                    ifaceClass = u(5)
                    ifaceSub = u(6)
                    protocol = u(7)
                    if (ifaceClass == 1 && ifaceSub == 1) {
                        control = iface
                        controlProtocol[iface] = protocol
                    }
                    if (ifaceClass == 1 && ifaceSub == 2 && alt > 0 && control >= 0) {
                        val family = controlProtocol[control] ?: 0
                        val basic = family == 0x30 && control !in headers
                        if (family != 0x30 || basic) {
                            current = UsbPcmAlt(
                                controlInterface = control,
                                streamingInterface = iface,
                                alt = alt,
                                uac2 = family == 0x20,
                                terminalLink = 0,
                                channels = 0,
                                subslot = 0,
                                bitResolution = 0,
                                rates = emptyList(),
                                endpoint = null,
                                feedback = null,
                                basic = basic,
                            )
                        }
                    }
                }
                0x05 -> if (current != null && length >= 7) {
                    val packet = u16(4)
                    endpoints += Endpoint(
                        address = u(2),
                        attributes = u(3),
                        maxPacket = (packet and 0x7ff) * (1 + ((packet shr 11) and 3)),
                        interval = u(6),
                        syncAddress = if (length >= 9) u(8) else 0,
                        rateControl = false,
                    )
                }
                0x25 -> if (current != null && length >= 4 && u(2) == 1 && endpoints.isNotEmpty() && current?.uac2 == false) {
                    val last = endpoints.removeAt(endpoints.lastIndex)
                    endpoints += last.copy(rateControl = u(3) and 1 != 0)
                }
                0x24 -> when {
                    ifaceClass == 1 && ifaceSub == 1 -> {
                        if (u(2) == 0x01) headers += iface
                        controlEntity(d, protocol == 0x20)?.let { entities[iface to it.id] = it }
                    }
                    current != null && current?.basic == false -> current = streamingEntity(current!!, d, ::u, ::u24)
                }
            }
        }
        finish()

        fun usable(s: UsbPcmAlt) =
            s.endpoint != null && s.channels in 1..MAX_CHANNELS && s.subslot in 2..4 && s.bitResolution in 16..32

        val pcm = outs.filter(::usable).map { s -> if (s.uac2) withClock(s, entities) else s }
        val captures = ins.filter(::usable).map { s -> if (s.uac2) withClock(s, entities) else s }
        return UsbDacDescription(bcdUsb, pcm, volumeUnit(pcm, entities), captures)
    }

    /**
     * Selects and ranks all [UsbPlan]s that can stream [channels] channels of [bits]-bit PCM
     * at [rate] Hz without loss, ordered by exact channel match, narrowest channel count,
     * narrowest subslot, and narrowest bit resolution, then fallback clocks.
     */
    fun choose(desc: UsbDacDescription, channels: Int, bits: Int, rate: Int): List<UsbPlan> =
        desc.alts
            .filter { it.channels >= channels && it.bitResolution >= bits && it.subslot * 8 >= it.bitResolution }
            .filter { s -> s.uac2 || s.rates.any { (low, high) -> rate in low..high } }
            .sortedWith(compareBy({ it.channels != channels }, { it.channels }, { it.subslot }, { it.bitResolution }))
            .flatMap { s -> planFor(desc, s, rate, channels) }

    fun plans(desc: UsbDacDescription, rate: Int, channels: Int, sourceBits: Int): List<UsbPlan> =
        choose(desc, channels, sourceBits, rate)

    fun encodePlans(plans: List<UsbPlan>): IntArray {
        if (plans.isEmpty()) return IntArray(0)
        val out = IntArray(plans.size * PLAN_INT_STRIDE)
        plans.forEachIndexed { index, plan ->
            plan.toIntArray().copyInto(out, index * PLAN_INT_STRIDE)
        }
        return out
    }

    private fun basicFormat(s: UsbPcmAlt, endpoint: Endpoint): UsbPcmAlt? {
        val (channels, bytes) = BasicPackets[endpoint.maxPacket] ?: return null
        return s.copy(
            channels = channels,
            subslot = bytes,
            bitResolution = bytes * 8,
            rates = listOf(48_000 to 48_000),
            terminalLink = 0,
        )
    }

    private val BasicPackets = mapOf(
        0x60 to (1 to 2), 0x90 to (1 to 3), 0xC0 to (2 to 2), 0x120 to (2 to 3),
        0x62 to (1 to 2), 0x93 to (1 to 3), 0xC4 to (2 to 2), 0x126 to (2 to 3),
    )

    private fun controlEntity(d: ByteArray, uac2: Boolean): Entity? {
        fun u(i: Int) = if (i < d.size) d[i].toInt() and 0xff else 0
        fun u16(i: Int) = u(i) or (u(i + 1) shl 8)
        val subtype = u(2)
        return when (subtype) {
            0x02 -> Entity(u(3), subtype, emptyList(), if (uac2) u(7) else 0, u16(4), emptyList())
            0x03 -> Entity(u(3), subtype, listOf(u(7)), if (uac2) u(8) else 0, u16(4), emptyList())
            0x04 -> Entity(u(3), subtype, (0 until u(4).coerceAtMost((d.size - 5).coerceAtLeast(0))).map { u(5 + it) }, 0, 0, emptyList())
            0x05 -> Entity(u(3), subtype, (0 until u(4).coerceAtMost((d.size - 5).coerceAtLeast(0))).map { u(5 + it) }, 0, 0, emptyList())
            0x06 -> Entity(u(3), subtype, listOf(u(4)), 0, 0, featureVolume(d, uac2))
            0x0a -> if (uac2) Entity(u(3), subtype, emptyList(), 0, 0, emptyList()) else null
            0x0b -> if (uac2) Entity(u(3), subtype, (0 until u(4).coerceAtMost((d.size - 5).coerceAtLeast(0))).map { u(5 + it) }, 0, 0, emptyList()) else null
            0x0c -> if (uac2) Entity(u(3), subtype, listOf(u(4)), 0, 0, emptyList()) else null
            else -> null
        }
    }

    private fun featureVolume(d: ByteArray, uac2: Boolean): List<Int> {
        fun u(i: Int) = if (i < d.size) d[i].toInt() and 0xff else 0
        val size = if (uac2) 4 else u(5)
        val start = if (uac2) 5 else 6
        if (size <= 0 || d.size <= start + 1) return emptyList()
        val count = (d.size - start - 1) / size
        return (0 until count).filter { ch ->
            val first = u(start + ch * size)
            if (uac2) (first shr 2) and 3 == 3 else first and 0x02 != 0
        }
    }

    private fun streamingEntity(s: UsbPcmAlt, d: ByteArray, u: (Int) -> Int, u24: (Int) -> Int): UsbPcmAlt = when {
        u(2) == 1 && s.uac2 -> if (u(5) == 1 && (u(6) and 1) != 0) s.copy(terminalLink = u(3), channels = u(10)) else s.copy(terminalLink = u(3), channels = 0)
        u(2) == 1 -> if ((u(5) or (u(6) shl 8)) == 1) s.copy(terminalLink = u(3)) else s.copy(terminalLink = u(3), subslot = -1)
        u(2) == 2 && u(3) == 1 && s.uac2 -> s.copy(subslot = u(4), bitResolution = u(5))
        u(2) == 2 && u(3) == 1 && s.subslot >= 0 -> {
            val count = u(7)
            val rates = if (count == 0) {
                if (d.size >= 14) listOf(u24(8) to u24(11)) else emptyList()
            } else {
                val bounded = minOf(count, (d.size - 8).coerceAtLeast(0) / 3)
                (0 until bounded).map {
                    val r = u24(8 + it * 3)
                    r to r
                }
            }
            s.copy(channels = u(4), subslot = u(5), bitResolution = u(6), rates = rates)
        }
        else -> s
    }

    private fun withClock(s: UsbPcmAlt, entities: Map<Pair<Int, Int>, Entity>): UsbPcmAlt {
        var id = entities[s.controlInterface to s.terminalLink]?.clock ?: 0
        var selector = 0
        var pin = 0
        for (step in 0 until 4) {
            val entity = entities[s.controlInterface to id] ?: break
            when (entity.subtype) {
                0x0b -> {
                    val index = entity.source.indexOfFirst { src -> entities[s.controlInterface to src]?.subtype == 0x0a }.coerceAtLeast(0)
                    selector = entity.id
                    pin = index + 1
                    id = entity.source.getOrElse(index) { 0 }
                }
                0x0c -> id = entity.source.firstOrNull() ?: 0
                else -> break
            }
        }
        val isSource = entities[s.controlInterface to id]?.subtype == 0x0a
        val others = entities.values
            .filter { it.subtype == 0x0a && entities[s.controlInterface to it.id] === it && it.id != id }
            .map { it.id }
            .sorted()
        return s.copy(clockId = if (isSource) id else 0, selectorId = selector, selectorPin = pin, otherClocks = others)
    }

    private fun volumeUnit(settings: List<UsbPcmAlt>, entities: Map<Pair<Int, Int>, Entity>): VolumeUnit? {
        val setting = settings.firstOrNull { !it.basic } ?: return null
        val control = setting.controlInterface
        val outputs = entities.values.filter { it.subtype == 0x03 && it.terminalType != 0x0101 && entities[control to it.id] === it }
        val found = mutableSetOf<VolumeUnit>()
        for (output in outputs) {
            var id = output.source.firstOrNull() ?: continue
            var unit: VolumeUnit? = null
            val seen = mutableSetOf<Int>()
            while (id != setting.terminalLink && seen.add(id)) {
                val entity = entities[control to id] ?: break
                if (unit == null && entity.subtype == 0x06 && entity.volumeChannels.isNotEmpty()) {
                    val channels = if (0 in entity.volumeChannels) listOf(0) else entity.volumeChannels.filter { it in 1..setting.channels }
                    unit = VolumeUnit(control, entity.id, setting.uac2, channels)
                }
                if (entity.source.size != 1) break
                id = entity.source.first()
            }
            if (id == setting.terminalLink && unit != null) found += unit
        }
        return found.singleOrNull()
    }

    private fun planFor(desc: UsbDacDescription, s: UsbPcmAlt, rate: Int, sourceChannels: Int): List<UsbPlan> {
        val data = s.endpoint ?: return emptyList()
        if (data.interval !in 1..4 || data.maxPacket == 0) return emptyList()
        val implicit = if (data.isAsync && s.feedback == null) implicitFor(desc, s, rate) ?: return emptyList() else null
        if (!s.uac2 && !data.rateControl && s.rates != listOf(rate to rate)) return emptyList()
        if (s.uac2 && s.clockId == 0) return emptyList()
        val base = UsbPlan(
            controlInterface = s.controlInterface,
            streamingInterface = s.streamingInterface,
            alt = s.alt,
            uac2 = s.uac2,
            clockId = s.clockId,
            selectorId = s.selectorId,
            selectorPin = s.selectorPin,
            endpoint = data.address,
            endpointAttributes = data.attributes,
            maxPacket = data.maxPacket,
            interval = data.interval,
            rateControl = data.rateControl,
            feedbackEndpoint = s.feedback?.address ?: -1,
            feedbackMaxPacket = s.feedback?.maxPacket ?: 0,
            rate = rate,
            channels = s.channels,
            subslot = s.subslot,
            bitResolution = s.bitResolution,
            sourceChannels = sourceChannels,
            implicit = implicit,
        )
        return listOf(base) + s.otherClocks.map { base.copy(clockId = it, selectorId = 0, selectorPin = 0) }
    }

    private fun implicitFor(desc: UsbDacDescription, out: UsbPcmAlt, rate: Int): Implicit? {
        val fits = desc.captures.filter { c ->
            c.controlInterface == out.controlInterface && (c.uac2 || c.rates.any { (low, high) -> rate in low..high })
        }
        val capture = fits.firstOrNull { it.endpoint?.isImplicitFeedback == true } ?: fits.firstOrNull() ?: return null
        val ep = capture.endpoint ?: return null
        if (ep.interval !in 1..4 || ep.maxPacket == 0) return null
        return Implicit(
            streamingInterface = capture.streamingInterface,
            alt = capture.alt,
            endpoint = ep.address,
            maxPacket = ep.maxPacket,
            interval = ep.interval,
            frameBytes = capture.channels * capture.subslot,
            rateControl = ep.rateControl,
        )
    }

    private const val MAX_CHANNELS = 8
    const val PLAN_INT_STRIDE = 26
}
