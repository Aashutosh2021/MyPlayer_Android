package com.myplayer.app.playback.usb

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import com.myplayer.app.data.preferences.PhoneHiResSampleRate
import com.myplayer.app.myplayerfx.AudioFxService
import com.myplayer.app.myplayerfx.audio.CustomSpatialBand
import com.myplayer.app.myplayerfx.audio.Multiband8d16dAudioProcessor
import com.myplayer.app.myplayerfx.audio.SpatialImager8dParams
import com.myplayer.app.myplayerfx.audio.SpatialOrbitMode
import com.myplayer.app.playback.ActiveNativeTransport
import com.myplayer.app.playback.BitPerfectUsbController
import com.myplayer.app.playback.UsbDacStatus
import com.myplayer.app.playback.UsbOutputTier
import com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class UsbDacPipelineTest {

    // -------------------------------------------------------------------------
    // 1) PassPcm
    // -------------------------------------------------------------------------

    @Test
    fun passPcm_sourceBitDepth_parsesFlac16And24AndAlac24() {
        val flac16 = buildFlacStreamInfoCsd(sampleRate = 44_100, channels = 2, bitsPerSample = 16)
        val flac24 = buildFlacStreamInfoCsd(sampleRate = 96_000, channels = 2, bitsPerSample = 24)
        val alac24 = buildAlacSpecificConfigCsd(bitsPerSample = 24)

        val fmtFlac16 = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_FLAC)
            .setInitializationData(listOf(flac16))
            .build()
        val fmtFlac24 = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_FLAC)
            .setInitializationData(listOf(flac24))
            .build()
        val fmtAlac24 = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_ALAC)
            .setInitializationData(listOf(alac24))
            .build()

        assertEquals(16, PassPcm.sourceBitDepth(fmtFlac16))
        assertEquals(24, PassPcm.sourceBitDepth(fmtFlac24))
        assertEquals(24, PassPcm.sourceBitDepth(fmtAlac24))
    }

    @Test
    fun passPcm_integerUpscale16To24And16To32_isExactBitShift() {
        val samples = shortArrayOf(Short.MIN_VALUE, -12345, -1, 0, 1, 12345, Short.MAX_VALUE, -256)
        val input16 = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { input16.putShort(it) }

        // 16 -> 24
        input16.rewind()
        val out24 = ByteBuffer.allocate(samples.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        val exact24 = PassPcm.convert(
            input = input16,
            encoding = C.ENCODING_PCM_16BIT,
            channels = 2,
            sourceBits = 16,
            outBits = 24,
            output = out24
        )
        assertTrue("16 -> 24 integer packing must remain bit-exact", exact24)
        out24.flip()
        for (s in samples) {
            assertEquals(s.toInt() shl 8, readSigned24Le(out24))
        }

        // 16 -> 32
        input16.rewind()
        val out32 = ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        val exact32 = PassPcm.convert(
            input = input16,
            encoding = C.ENCODING_PCM_16BIT,
            channels = 2,
            sourceBits = 16,
            outBits = 32,
            output = out32
        )
        assertTrue("16 -> 32 integer packing must remain bit-exact", exact32)
        out32.flip()
        for (s in samples) {
            assertEquals(s.toInt() shl 16, out32.int)
        }
    }

    @Test
    fun passPcm_recover24AndIsExact24_supportsBothFloatScalings() {
        val testValues = intArrayOf(-8_388_608, -4_194_304, -123_456, -1, 0, 1, 123_456, 4_194_304, 8_388_607)
        val media3Factor = 1.0 / 0x7FFFFFFF

        for (sample in testValues) {
            val scaledPow2 = sample / 8_388_608.0f
            assertEquals(sample, PassPcm.recover24(scaledPow2))
            assertTrue("Expected exact 24-bit match for 2^23 scaling on $sample", PassPcm.isExact24(scaledPow2, sample))

            val scaledMedia3 = (media3Factor * (sample shl 8)).toFloat()
            assertEquals(sample, PassPcm.recover24(scaledMedia3))
            assertTrue("Expected exact 24-bit match for 1/0x7FFFFFFF scaling on $sample", PassPcm.isExact24(scaledMedia3, sample))
        }

        // Non-quantized float should not claim exact 24-bit match against an arbitrary wrong sample
        assertFalse(PassPcm.isExact24(0.5f, 123))
    }

    @Test
    fun passPcm_24To16TpdfDither_preservesSilenceAndBoundsNonZeroSignal() {
        // Silence block (24-bit zeros) followed by non-zero signal including extremes and half-LSB steps
        val silenceFrames = 32
        val signalSamples = IntArray(64)
        for (i in signalSamples.indices) {
            signalSamples[i] = when (i) {
                0 -> -8_388_608
                1 -> 8_388_607
                else -> 128 // exact +0.5 LSB at 16-bit to exercise TPDF rounding
            }
        }
        val totalSamples = silenceFrames * 2 + signalSamples.size
        val in24 = ByteBuffer.allocate(totalSamples * 3).order(ByteOrder.LITTLE_ENDIAN)
        repeat(silenceFrames * 2) { writeSigned24Le(in24, 0) }
        for (s in signalSamples) writeSigned24Le(in24, s)
        in24.flip()

        val out16 = ByteBuffer.allocate(totalSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        val exact = PassPcm.convert(
            input = in24,
            encoding = C.ENCODING_PCM_24BIT,
            channels = 2,
            sourceBits = 24,
            outBits = 16,
            output = out16
        )
        assertFalse("24 -> 16 narrowing conversion is not bit-exact", exact)
        out16.flip()

        // Digital silence must stay exact 0
        repeat(silenceFrames * 2) { idx ->
            assertEquals("Silence sample #$idx must remain 0", 0, out16.short.toInt())
        }

        // Non-zero signal must stay within 16-bit bounds and within +-1 LSB of ideal un-dithered value
        val halfLsbResults = mutableSetOf<Int>()
        for (i in signalSamples.indices) {
            val outSample = out16.short.toInt()
            assertTrue(outSample in -32_768..32_767)
            val ideal = (signalSamples[i] / 256.0).roundToInt().coerceIn(-32_768, 32_767)
            assertTrue(
                "Dithered sample $outSample deviated > 1 LSB from $ideal",
                abs(outSample - ideal) <= 1
            )
            if (i >= 2) halfLsbResults += outSample
        }
        // TPDF dither over +0.5 LSB (128 / 256) should produce both 0 and 1 across 62 samples
        assertTrue("Expected TPDF dither to distribute half-LSB values across {0, 1}, got $halfLsbResults", halfLsbResults.size >= 2)
    }

    // -------------------------------------------------------------------------
    // 2) UsbAudioDescriptors
    // -------------------------------------------------------------------------

    @Test
    fun usbAudioDescriptors_parseUac2AndBuild96k24BitPlans() {
        val raw = buildMinimalUac2Descriptors()
        val desc = UsbAudioDescriptors.parse(raw)

        assertEquals(0x0200, desc.bcdUsb)
        assertEquals(1, desc.settings.size)

        val alt = desc.settings.first()
        assertTrue(alt.uac2)
        assertEquals(0, alt.controlInterface)
        assertEquals(1, alt.streamingInterface)
        assertEquals(1, alt.alt)
        assertEquals(2, alt.channels)
        assertEquals(24, alt.bitResolution)
        assertEquals(0x0A, alt.clockId)
        assertEquals(0x01, alt.endpoint?.address)
        assertEquals(0x81, alt.feedback?.address)

        val volume = desc.volume
        assertNotNull("Expected Feature Unit 0x06 volume unit", volume)
        assertEquals(0x06, volume!!.unitId)
        assertEquals(0, volume.controlInterface)
        assertTrue(volume.uac2)

        val plans = UsbAudioDescriptors.plans(desc, rate = 96_000, channels = 2, sourceBits = 24)
        assertEquals(1, plans.size)
        val plan = plans.first()
        assertEquals(96_000, plan.rate)
        assertEquals(2, plan.channels)
        assertEquals(24, plan.bitResolution)
        assertEquals(0x0A, plan.clockId)
        assertEquals(0x01, plan.endpoint)
        assertEquals(0x81, plan.feedbackEndpoint)

        val encoded = UsbAudioDescriptors.encodePlans(plans)
        assertEquals(26, UsbAudioDescriptors.PLAN_INT_STRIDE)
        assertEquals(UsbAudioDescriptors.PLAN_INT_STRIDE, encoded.size)
        assertEquals(96_000, encoded[14])
        assertEquals(2, encoded[15])
        assertEquals(24, encoded[17])
    }

    // -------------------------------------------------------------------------
    // 3) UsbDacVolume
    // -------------------------------------------------------------------------

    @Test
    fun usbDacVolume_openAppliesSafetyAttenuationSetsAndRestoresOriginal() {
        val unit = UsbAudioDescriptors.VolumeUnit(
            controlInterface = 0,
            unitId = 0x06,
            uac2 = true,
            channels = listOf(1, 2)
        )
        // Pre-session level: -6.0 dB (-1536 in 1/256 dB)
        val channelCur = mutableMapOf(1 to -6 * 256, 2 to -6 * 256)
        val minQ8 = -64 * 256 // -64.0 dB
        val maxQ8 = 0         //   0.0 dB
        val resQ8 = 128       //   0.5 dB step

        val transfer = UsbControlTransfer { type, request, value, index, data ->
            assertEquals((0x06 shl 8) or 0, index)
            val ch = value and 0xFF
            when {
                type == 0xA1 && request == 0x01 -> { // UAC2 GET_CUR
                    val cur = channelCur[ch] ?: return@UsbControlTransfer -1
                    data[0] = cur.toByte()
                    data[1] = (cur shr 8).toByte()
                    2
                }
                type == 0xA1 && request == 0x02 -> { // UAC2 GET_RANGE
                    if (data.size == 2) {
                        data[0] = 1
                        data[1] = 0
                        2
                    } else if (data.size >= 8) {
                        writeLe16(data, 0, 1)
                        writeLe16(data, 2, minQ8)
                        writeLe16(data, 4, maxQ8)
                        writeLe16(data, 6, resQ8)
                        8
                    } else {
                        -1
                    }
                }
                type == 0x21 && request == 0x01 -> { // SET_CUR
                    val newVal = (data[0].toInt() and 0xFF) or (data[1].toInt() shl 8)
                    channelCur[ch] = newVal
                    2
                }
                else -> -1
            }
        }

        val volume = UsbDacVolume.open(transfer, unit)
        assertNotNull(volume)
        volume!!

        assertEquals(-6.0, volume.originalDb, 1e-6)
        assertEquals(-64.0, volume.minDb, 1e-6)
        assertEquals(0.0, volume.maxDb, 1e-6)
        assertTrue("Initial attenuation must be <= ${UsbDacVolume.StartDb} dB", volume.currentDb <= UsbDacVolume.StartDb.toDouble())
        assertEquals(-40.0, volume.currentDb, 1e-6)

        val applied = volume.set(-20.0)
        assertEquals(-20.0, applied, 1e-6)
        assertEquals(-20.0, volume.currentDb, 1e-6)
        assertEquals(-20 * 256, channelCur[1])
        assertEquals(-20 * 256, channelCur[2])

        volume.release(restoreOriginal = true)
        assertTrue(volume.isReleased)
        assertEquals(-6 * 256, channelCur[1])
        assertEquals(-6 * 256, channelCur[2])
    }

    // -------------------------------------------------------------------------
    // 4) UsbBitPerfectFormatProcessor
    // -------------------------------------------------------------------------

    @Test
    fun usbBitPerfectFormatProcessor_downsample192k24BitTo96k_keepsContinuousPhaseAcrossBuffers() {
        val controller = createConfiguredController(
            targetRateHz = 96_000,
            targetMedia3Encoding = C.ENCODING_PCM_24BIT,
            targetBitDepth = 24
        )
        try {
            val processor = UsbBitPerfectFormatProcessor(controller)
            val inFormat = AudioProcessor.AudioFormat(192_000, 2, C.ENCODING_PCM_24BIT)
            val outFormat = processor.configure(inFormat)

            assertEquals(96_000, outFormat.sampleRate)
            assertEquals(2, outFormat.channelCount)
            assertEquals(C.ENCODING_PCM_24BIT, outFormat.encoding)
            processor.flush()
            assertTrue(processor.isActive())

            val freqHz = 1_000.0
            val amplitude = 0.5 * 8_388_608.0
            val framesPerBuffer = 480
            val bufferCount = 4
            val leftSamples = mutableListOf<Double>()
            val boundaryIndices = mutableListOf<Int>()

            var inFrameCursor = 0
            for (b in 0 until bufferCount) {
                val buf = ByteBuffer.allocateDirect(framesPerBuffer * 2 * 3).order(ByteOrder.LITTLE_ENDIAN)
                for (f in 0 until framesPerBuffer) {
                    val sample = (sin(2.0 * PI * freqHz * inFrameCursor / 192_000.0) * amplitude)
                        .roundToInt()
                        .coerceIn(-8_388_608, 8_388_607)
                    writeSigned24Le(buf, sample)
                    writeSigned24Le(buf, sample)
                    inFrameCursor++
                }
                buf.flip()
                processor.queueInput(buf)
                val out = processor.getOutput()
                if (b > 0) boundaryIndices += leftSamples.size
                while (out.remaining() >= 6) {
                    val l = readSigned24Le(out)
                    val r = readSigned24Le(out)
                    assertEquals("Stereo channels should match for identical L/R input", l.toDouble(), r.toDouble(), 2.0)
                    leftSamples += l / 8_388_608.0
                }
            }

            processor.queueEndOfStream()
            val tail = processor.getOutput()
            while (tail.remaining() >= 6) {
                val l = readSigned24Le(tail)
                readSigned24Le(tail)
                leftSamples += l / 8_388_608.0
            }

            val expectedTotalOutFrames = (framesPerBuffer * bufferCount) / 2
            assertTrue(
                "Expected ~$expectedTotalOutFrames output frames, got ${leftSamples.size}",
                abs(leftSamples.size - expectedTotalOutFrames) <= 2
            )

            // Check no boundary jump across concatenated multi-buffer stream
            val maxExpectedStep = 2.0 * PI * (freqHz / 96_000.0) * 0.5 * 1.25
            for (boundary in boundaryIndices) {
                val step = abs(leftSamples[boundary] - leftSamples[boundary - 1])
                assertTrue(
                    "Phase discontinuity at buffer boundary $boundary: step=$step > $maxExpectedStep",
                    step <= maxExpectedStep
                )
            }

            // Fit steady-state region (skip startup transient and flush tail) to 1 kHz @ 96 kHz sine
            val startIdx = 16
            val endIdx = leftSamples.size - 16
            val omega = 2.0 * PI * freqHz / 96_000.0
            var sumSin2 = 0.0
            var sumCos2 = 0.0
            var sumSinCos = 0.0
            var sumYSin = 0.0
            var sumYCos = 0.0
            for (n in startIdx until endIdx) {
                val s = sin(omega * n)
                val c = cos(omega * n)
                val y = leftSamples[n]
                sumSin2 += s * s
                sumCos2 += c * c
                sumSinCos += s * c
                sumYSin += y * s
                sumYCos += y * c
            }
            val det = sumSin2 * sumCos2 - sumSinCos * sumSinCos
            val aSin = (sumYSin * sumCos2 - sumYCos * sumSinCos) / det
            val bCos = (sumYCos * sumSin2 - sumYSin * sumSinCos) / det
            val fittedAmp = sqrt(aSin * aSin + bCos * bCos)
            assertEquals(0.5, fittedAmp, 0.015)

            var sqErr = 0.0
            val count = endIdx - startIdx
            for (n in startIdx until endIdx) {
                val expected = aSin * sin(omega * n) + bCos * cos(omega * n)
                val diff = leftSamples[n] - expected
                sqErr += diff * diff
            }
            val rmsErr = sqrt(sqErr / count)
            assertTrue("Expected clean sine waveform (rmsErr=$rmsErr)", rmsErr < 0.005)
        } finally {
            resetSharedControllerStatus()
        }
    }

    @Test
    fun usbBitPerfectFormatProcessor_phoneHiResUpsample48kTo96k_whenUsbDisconnected() {
        val controller = createConfiguredController(
            targetRateHz = 0,
            targetMedia3Encoding = C.ENCODING_INVALID,
            targetBitDepth = 16
        )
        resetSharedControllerStatus()
        val phoneRateField = BitPerfectUsbController::class.java
            .getDeclaredField("phoneOutputSampleRateHz")
            .apply { isAccessible = true }

        try {
            phoneRateField.setInt(controller, 96_000)
            val processor = UsbBitPerfectFormatProcessor(controller)
            val inFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
            val outFormat = processor.configure(inFormat)

            assertEquals(96_000, outFormat.sampleRate)
            assertEquals(2, outFormat.channelCount)
            assertEquals(C.ENCODING_PCM_16BIT, outFormat.encoding)
            processor.flush()
            assertTrue(processor.isActive())

            val freqHz = 1_000.0
            val amplitude = 0.5 * 32_768.0
            val framesPerBuffer = 480
            val bufferCount = 2
            val outSamples = mutableListOf<Int>()
            var inFrameCursor = 0

            for (b in 0 until bufferCount) {
                val buf = ByteBuffer.allocateDirect(framesPerBuffer * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (f in 0 until framesPerBuffer) {
                    val sample = (sin(2.0 * PI * freqHz * inFrameCursor / 48_000.0) * amplitude)
                        .roundToInt()
                        .coerceIn(-32_768, 32_767)
                    buf.putShort(sample.toShort())
                    buf.putShort(sample.toShort())
                    inFrameCursor++
                }
                buf.flip()
                processor.queueInput(buf)
                val out = processor.getOutput()
                while (out.remaining() >= 4) {
                    val l = out.short.toInt()
                    val r = out.short.toInt()
                    assertEquals("Stereo channels should match for identical L/R input", l.toDouble(), r.toDouble(), 2.0)
                    assertTrue("Sample $l out of 16-bit bounds", l in -32_768..32_767)
                    outSamples += l
                }
            }

            processor.queueEndOfStream()
            val tail = processor.getOutput()
            while (tail.remaining() >= 4) {
                val l = tail.short.toInt()
                val r = tail.short.toInt()
                assertEquals("Stereo tail channels should match", l.toDouble(), r.toDouble(), 2.0)
                assertTrue("Tail sample $l out of 16-bit bounds", l in -32_768..32_767)
                outSamples += l
            }

            val expectedTotalOutFrames = framesPerBuffer * bufferCount * 2
            assertTrue(
                "Expected ~$expectedTotalOutFrames output frames, got ${outSamples.size}",
                abs(outSamples.size - expectedTotalOutFrames) <= 4
            )
            val peakAbs = outSamples.maxOf { abs(it) }
            assertTrue("Expected non-zero upsampled signal, got peakAbs=$peakAbs", peakAbs > 1_000)

            phoneRateField.setInt(controller, 48_000)
            assertEquals(AudioProcessor.AudioFormat.NOT_SET, processor.configure(inFormat))
            processor.flush()
            assertFalse(processor.isActive())

            phoneRateField.setInt(controller, 0)
            assertEquals(AudioProcessor.AudioFormat.NOT_SET, processor.configure(inFormat))
            processor.flush()
            assertFalse(processor.isActive())
        } finally {
            resetSharedControllerStatus()
        }
    }

    @Test
    fun phoneHiResSampleRate_fromHzAndEffectiveOutputResolution_behavesCleanly() {
        assertEquals(PhoneHiResSampleRate.AUTO, PhoneHiResSampleRate.fromHz(0))
        assertEquals(PhoneHiResSampleRate.HZ_48000, PhoneHiResSampleRate.fromHz(48_000))
        assertEquals(PhoneHiResSampleRate.HZ_88200, PhoneHiResSampleRate.fromHz(88_200))
        assertEquals(PhoneHiResSampleRate.HZ_96000, PhoneHiResSampleRate.fromHz(96_000))
        assertEquals(PhoneHiResSampleRate.AUTO, PhoneHiResSampleRate.fromHz(98_000))

        // Priority: USB bit-perfect > phone Hi-Res > source rate > 48_000
        assertEquals(
            192_000,
            PhoneHiResSampleRate.resolveEffectiveOutputSampleRateHz(
                sourceSampleRateHz = 44_100,
                selected = PhoneHiResSampleRate.HZ_96000,
                usbBitPerfectActive = true,
                usbActiveSampleRateHz = 192_000
            )
        )
        assertEquals(
            96_000,
            PhoneHiResSampleRate.resolveEffectiveOutputSampleRateHz(
                sourceSampleRateHz = 44_100,
                selected = PhoneHiResSampleRate.HZ_96000,
                usbBitPerfectActive = true,
                usbActiveSampleRateHz = 0
            )
        )
        assertEquals(
            88_200,
            PhoneHiResSampleRate.resolveEffectiveOutputSampleRateHz(
                sourceSampleRateHz = 44_100,
                selected = PhoneHiResSampleRate.HZ_88200,
                usbBitPerfectActive = false,
                usbActiveSampleRateHz = 192_000
            )
        )
        assertEquals(
            44_100,
            PhoneHiResSampleRate.resolveEffectiveOutputSampleRateHz(
                sourceSampleRateHz = 44_100,
                selected = PhoneHiResSampleRate.AUTO,
                usbBitPerfectActive = false,
                usbActiveSampleRateHz = 0
            )
        )
        assertEquals(
            48_000,
            PhoneHiResSampleRate.resolveEffectiveOutputSampleRateHz(
                sourceSampleRateHz = null,
                selected = PhoneHiResSampleRate.AUTO,
                usbBitPerfectActive = false,
                usbActiveSampleRateHz = 0
            )
        )
    }

    // -------------------------------------------------------------------------
    // 5) UsbDirectAudioSink native DSP chain
    // -------------------------------------------------------------------------

    @Test
    fun usbDirectAudioSink_nativeDspChain_bitExactBypassWhenInactiveAndPans24Bit96kWhenActive() {
        val controller = createConfiguredController(
            targetRateHz = 96_000,
            targetMedia3Encoding = C.ENCODING_PCM_24BIT,
            targetBitDepth = 24
        )
        try {
            val fxService = AudioFxService().apply {
                imager8d = SpatialImager8dParams(
                    orbitMode = SpatialOrbitMode.MODE_5BAND_SPLIT,
                    customBands = listOf(
                        CustomSpatialBand(
                            minHz = 400f,
                            maxHz = 2000f,
                            rotateEnabled = false,
                            width = 1.0f,
                            depth = 1.0f,
                            speedHz = 0f,
                            angleDeg = 90f
                        )
                    )
                )
            }
            val processor = Multiband8d16dAudioProcessor(fxService)
            var dspActive = false
            val dummyDelegate = Proxy.newProxyInstance(
                AudioSink::class.java.classLoader,
                arrayOf(AudioSink::class.java)
            ) { _, _, _ -> null } as AudioSink

            val sink = UsbDirectAudioSink(
                delegate = dummyDelegate,
                controller = controller,
                hapticsAnalyzer = null,
                dspProcessors = arrayOf(processor),
                isDspActive = { dspActive }
            )

            val sampleRate = 96_000
            val channels = 2
            val format24 = Format.Builder()
                .setSampleRate(sampleRate)
                .setChannelCount(channels)
                .setPcmEncoding(C.ENCODING_PCM_24BIT)
                .build()

            val transport = ActiveNativeTransport(
                tier = UsbOutputTier.NONE,
                handle = 0L,
                sampleRate = sampleRate,
                channels = channels,
                wireBits = 24,
                sourceChannels = channels,
                capacityFrames = 4096,
                usbConnection = null,
                dacVolume = null,
                onReleased = {}
            )

            val sinkClass = UsbDirectAudioSink::class.java
            val configuredFormatField = sinkClass.getDeclaredField("configuredFormat").apply { isAccessible = true }
            val sourceBitsField = sinkClass.getDeclaredField("sourceBits").apply { isAccessible = true }
            val nativeTransportField = sinkClass.getDeclaredField("nativeTransport").apply { isAccessible = true }
            val pendingOutField = sinkClass.getDeclaredField("pendingOut").apply { isAccessible = true }
            val releasedField = ActiveNativeTransport::class.java.getDeclaredField("released").apply { isAccessible = true }

            configuredFormatField.set(sink, format24)
            sourceBitsField.setInt(sink, 24)
            nativeTransportField.set(sink, transport)

            val frames = 9_600
            val inputSamples = IntArray(frames) { i ->
                (sin(2.0 * PI * 1000.0 * i / sampleRate) * 0.5 * 8_388_608.0)
                    .roundToInt()
                    .coerceIn(-8_388_608, 8_388_607)
            }

            fun build24BitStereoBuffer(): ByteBuffer {
                val buf = ByteBuffer.allocateDirect(frames * channels * 3).order(ByteOrder.LITTLE_ENDIAN)
                for (s in inputSamples) {
                    writeSigned24Le(buf, s)
                    writeSigned24Le(buf, s)
                }
                buf.flip()
                return buf
            }

            // 1) isDspActive = false -> bit-exact 24-bit passthrough
            val inBypass = build24BitStereoBuffer()
            sink.handleBuffer(inBypass, 0L, 1)

            val bypassOut = (pendingOutField.get(sink) as? ByteBuffer)?.duplicate()?.order(ByteOrder.LITTLE_ENDIAN)
            assertNotNull("Expected pendingOut buffer on bit-exact bypass path", bypassOut)
            bypassOut!!
            assertEquals(frames * channels * 3, bypassOut.remaining())
            for (i in 0 until frames) {
                val outL = readSigned24Le(bypassOut)
                val outR = readSigned24Le(bypassOut)
                assertEquals("Bit-exact bypass L mismatch at frame $i", inputSamples[i], outL)
                assertEquals("Bit-exact bypass R mismatch at frame $i", inputSamples[i], outR)
            }
            assertSame("Native transport must remain open after bypass buffer", transport, nativeTransportField.get(sink))
            assertFalse("Native transport must not be released after bypass buffer", releasedField.getBoolean(transport))

            // 2) isDspActive = true -> 400..2000 Hz static +90 deg Right pans 24-bit output Right without closing transport
            dspActive = true
            val inDsp = build24BitStereoBuffer()
            sink.handleBuffer(inDsp, 0L, 1)

            val dspOut = (pendingOutField.get(sink) as? ByteBuffer)?.duplicate()?.order(ByteOrder.LITTLE_ENDIAN)
            assertNotNull("Expected pendingOut buffer on active native DSP path", dspOut)
            dspOut!!
            assertEquals(frames * channels * 3, dspOut.remaining())

            var leftEnergy = 0L
            var rightEnergy = 0L
            for (i in 0 until frames) {
                val l = readSigned24Le(dspOut)
                val r = readSigned24Le(dspOut)
                if (i >= frames / 4) {
                    leftEnergy += abs(l.toLong())
                    rightEnergy += abs(r.toLong())
                }
            }
            assertTrue(
                "Expected 24-bit DSP output panned hard Right (R=$rightEnergy L=$leftEnergy)",
                rightEnergy > leftEnergy * 3
            )
            assertSame("Native transport must remain open after DSP buffer", transport, nativeTransportField.get(sink))
            assertFalse("Native transport must not be released after DSP buffer", releasedField.getBoolean(transport))
        } finally {
            resetSharedControllerStatus()
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun buildFlacStreamInfoCsd(sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val out = ByteArray(42)
        out[0] = 'f'.code.toByte()
        out[1] = 'L'.code.toByte()
        out[2] = 'a'.code.toByte()
        out[3] = 'C'.code.toByte()
        // Last metadata block (0x80) | STREAMINFO (0), length = 34
        out[4] = 0x80.toByte()
        out[5] = 0x00
        out[6] = 0x00
        out[7] = 34
        // STREAMINFO starts at offset 8; bytes 10..13 pack sampleRate(20b), channels-1(3b), bps-1(5b)
        val packed = ((sampleRate and 0xFFFFF) shl 12) or
            (((channels - 1) and 0x7) shl 9) or
            (((bitsPerSample - 1) and 0x1F) shl 4)
        out[8 + 10] = (packed ushr 24).toByte()
        out[8 + 11] = (packed ushr 16).toByte()
        out[8 + 12] = (packed ushr 8).toByte()
        out[8 + 13] = packed.toByte()
        return out
    }

    private fun buildAlacSpecificConfigCsd(bitsPerSample: Int): ByteArray {
        // 36-byte 'alac' atom: 4-byte size + 'alac' + 4-byte version/flags + 24-byte ALACSpecificConfig
        val out = ByteArray(36)
        out[3] = 36
        out[4] = 'a'.code.toByte()
        out[5] = 'l'.code.toByte()
        out[6] = 'a'.code.toByte()
        out[7] = 'c'.code.toByte()
        val configBase = 12
        out[configBase + 4] = 0 // compatibleVersion == 0
        out[configBase + 5] = bitsPerSample.toByte()
        return out
    }

    private fun buildMinimalUac2Descriptors(): ByteArray {
        val parts = listOf(
            // Device descriptor (bcdUSB = 0x0200)
            byteArrayOf(
                18, 0x01, 0x00, 0x02, 0xEF.toByte(), 0x02, 0x01, 64,
                0x34, 0x12, 0x78, 0x56, 0x00, 0x01, 1, 2, 3, 1
            ),
            // Configuration descriptor (config = 1)
            byteArrayOf(9, 0x02, 0x00, 0x00, 2, 1, 0, 0x80.toByte(), 50),
            // Interface 0 Alt 0: AudioControl (UAC2 protocol 0x20)
            byteArrayOf(9, 0x04, 0, 0, 0, 1, 1, 0x20, 0),
            // AC Header (UAC2)
            byteArrayOf(9, 0x24, 0x01, 0x00, 0x02, 0x01, 0x09, 0x00, 0x00),
            // Clock Source (id = 0x0A)
            byteArrayOf(8, 0x24, 0x0A, 0x0A, 0x03, 0x07, 0x00, 0x00),
            // Input Terminal (id = 0x01, type = 0x0101 USB Streaming, clock = 0x0A, 2ch)
            byteArrayOf(
                17, 0x24, 0x02, 0x01, 0x01, 0x01, 0x00, 0x0A,
                2, 0x03, 0x00, 0x00, 0x00, 0, 0, 0, 0
            ),
            // Feature Unit (id = 0x06, source = 0x01, Master + 2ch; Master has RW volume = 0x0C)
            byteArrayOf(
                18, 0x24, 0x06, 0x06, 0x01,
                0x0F, 0x00, 0x00, 0x00, // ch 0 (master): mute + volume RW
                0x00, 0x00, 0x00, 0x00, // ch 1
                0x00, 0x00, 0x00, 0x00, // ch 2
                0x00
            ),
            // Output Terminal (id = 0x03, type = 0x0301 Speaker, source = 0x06, clock = 0x0A)
            byteArrayOf(12, 0x24, 0x03, 0x03, 0x01, 0x03, 0x00, 0x06, 0x0A, 0, 0, 0),
            // Interface 1 Alt 0: AudioStreaming zero-bandwidth
            byteArrayOf(9, 0x04, 1, 0, 0, 1, 2, 0x20, 0),
            // Interface 1 Alt 1: AudioStreaming 2ch 24-bit
            byteArrayOf(9, 0x04, 1, 1, 2, 1, 2, 0x20, 0),
            // AS General (UAC2): terminalLink = 1, formatType = 1, bmFormats = PCM(1), 2ch
            byteArrayOf(16, 0x24, 0x01, 0x01, 0x00, 0x01, 0x01, 0x00, 0x00, 0x00, 2, 0x03, 0, 0, 0, 0),
            // AS Format Type I (UAC2): subslot = 4, bitResolution = 24
            byteArrayOf(6, 0x24, 0x02, 0x01, 4, 24),
            // Isochronous Async Data OUT endpoint 0x01, maxPacket = 512, interval = 1, sync = 0x81
            byteArrayOf(9, 0x05, 0x01, 0x05, 0x00, 0x02, 0x01, 0x00, 0x81.toByte()),
            // Isochronous Feedback IN endpoint 0x81, maxPacket = 4, interval = 4
            byteArrayOf(9, 0x05, 0x81.toByte(), 0x11, 0x04, 0x00, 0x04, 0x00, 0x00),
        )
        val total = parts.sumOf { it.size }
        val result = ByteArray(total)
        var pos = 0
        for (p in parts) {
            p.copyInto(result, pos)
            pos += p.size
        }
        return result
    }

    private fun readSigned24Le(buf: ByteBuffer): Int {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() // sign-extended
        return (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun writeSigned24Le(buf: ByteBuffer, sample: Int) {
        buf.put((sample and 0xFF).toByte())
        buf.put(((sample ushr 8) and 0xFF).toByte())
        buf.put(((sample ushr 16) and 0xFF).toByte())
    }

    private fun writeLe16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    @Suppress("UNCHECKED_CAST")
    private fun createConfiguredController(
        targetRateHz: Int,
        targetMedia3Encoding: Int,
        targetBitDepth: Int,
    ): BitPerfectUsbController {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = theUnsafeField.get(null)
        val allocateInstance = unsafeClass.getMethod("allocateInstance", Class::class.java)
        val controller = allocateInstance.invoke(unsafe, BitPerfectUsbController::class.java) as BitPerfectUsbController

        val sharedStatusField = BitPerfectUsbController::class.java
            .getDeclaredField("sharedStatus")
            .apply { isAccessible = true }
        val sharedStatus = sharedStatusField.get(null) as MutableStateFlow<UsbDacStatus>
        sharedStatus.value = UsbDacStatus(
            connected = true,
            deviceName = "Test USB DAC",
            activeSampleRateHz = targetRateHz,
            bitPerfectActive = true,
            activeBitDepth = targetBitDepth,
            activeTier = UsbOutputTier.BIT_PERFECT_MIXER,
        )

        BitPerfectUsbController::class.java.getDeclaredField("status")
            .apply { isAccessible = true }
            .set(controller, sharedStatus.asStateFlow())
        BitPerfectUsbController::class.java.getDeclaredField("activeMedia3PcmEncoding")
            .apply { isAccessible = true }
            .setInt(controller, targetMedia3Encoding)
        BitPerfectUsbController::class.java.getDeclaredField("activeTargetSampleRateHz")
            .apply { isAccessible = true }
            .setInt(controller, targetRateHz)

        return controller
    }

    @Suppress("UNCHECKED_CAST")
    private fun resetSharedControllerStatus() {
        val sharedStatusField = BitPerfectUsbController::class.java
            .getDeclaredField("sharedStatus")
            .apply { isAccessible = true }
        val sharedStatus = sharedStatusField.get(null) as MutableStateFlow<UsbDacStatus>
        sharedStatus.value = UsbDacStatus()
    }
}
