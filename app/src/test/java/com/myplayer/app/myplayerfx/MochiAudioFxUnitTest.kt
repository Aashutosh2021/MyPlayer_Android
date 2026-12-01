package com.myplayer.app.myplayerfx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.myplayerfx.audio.EightDAudioProcessor
import com.myplayer.app.myplayerfx.audio.EightDParams
import com.myplayer.app.myplayerfx.audio.SpatialAudioProcessor
import com.myplayer.app.myplayerfx.audio.SpatialMode
import com.myplayer.app.myplayerfx.audio.SpatialParams
import com.myplayer.app.myplayerfx.audio.VolumeCurve
import com.myplayer.app.myplayerfx.stage.StageListener
import com.myplayer.app.myplayerfx.stage.StageNative
import com.myplayer.app.myplayerfx.stage.StageObject
import com.myplayer.app.myplayerfx.stage.StageParams
import com.myplayer.app.myplayerfx.stage.StagePresets
import com.myplayer.app.myplayerfx.stage.StageSettings
import com.myplayer.app.myplayerfx.stage.StageSource
import com.myplayer.app.myplayerfx.stage.StageSpeakers
import com.myplayer.app.myplayerfx.stage.StageWalls
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

@UnstableApi
class MochiAudioFxUnitTest {

    private val stereoFormat = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)

    private fun makeSineStereoShorts(
        frames: Int = 4800,
        sampleRate: Int = 48000,
        amplitude: Int = 16000,
        freqHz: Double = 440.0,
    ): ShortArray {
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude).toInt().toShort()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        return pcm
    }

    private fun makeAsymmetricStereoShorts(
        frames: Int = 1024,
        leftVal: Short = 14000,
        rightVal: Short = -4000,
    ): ShortArray {
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            pcm[i * 2] = leftVal
            pcm[i * 2 + 1] = rightVal
        }
        return pcm
    }

    private fun shortsToBytes(samples: ShortArray): ByteArray {
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.nativeOrder())
        for (s in samples) buf.putShort(s)
        return buf.array()
    }

    private fun processBytes(processor: AudioProcessor, inputBytes: ByteArray): ByteArray {
        val inBuf = ByteBuffer.allocateDirect(inputBytes.size).order(ByteOrder.nativeOrder())
        inBuf.put(inputBytes)
        inBuf.flip()
        processor.queueInput(inBuf)
        val outBuf = processor.getOutput().order(ByteOrder.nativeOrder())
        val out = ByteArray(outBuf.remaining())
        outBuf.get(out)
        return out
    }

    private fun bytesToShorts(bytes: ByteArray): ShortArray {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder())
        val shorts = ShortArray(bytes.size / 2)
        for (i in shorts.indices) {
            shorts[i] = buf.getShort()
        }
        return shorts
    }

    // -------------------------------------------------------------------------
    // 1. EightDAudioProcessor
    // -------------------------------------------------------------------------

    @Test
    fun eightD_activePanningModifiesStereoSmoothlyWithoutClipping() {
        val service = AudioFxService().apply {
            eightD = EightDParams(
                enabled = true,
                rotationSpeedHz = 0.5f,
                depth = 1.0f,
                reverbLevel = 0.4f,
            )
        }
        val processor = EightDAudioProcessor(service)
        assertEquals(stereoFormat, processor.configure(stereoFormat))
        processor.flush()

        assertFalse("Active 8D must not report canBypass()", processor.canBypass())

        // Ramp-up buffer (100ms at 48kHz) + second buffer well past the 10ms smoothing ramp
        val dry1 = makeSineStereoShorts(frames = 4800, amplitude = 32767)
        val dry2 = makeSineStereoShorts(frames = 4800, amplitude = 32767)
        val out1 = bytesToShorts(processBytes(processor, shortsToBytes(dry1)))
        val out2 = bytesToShorts(processBytes(processor, shortsToBytes(dry2)))

        assertEquals(dry1.size, out1.size)
        assertEquals(dry2.size, out2.size)

        // Smooth ramp-up: frame 10 has smoothedEnabled = 11 / 480 (~2.3%), so output stays close to dry
        // (full wet at theta=PI/4 would attenuate by ~29% / ~5227, whereas ramp-up is ~120)
        val sampleIdx = 20
        assertTrue(
            "Initial ramp-up sample should stay close to dry (out=${out1[sampleIdx]}, dry=${dry1[sampleIdx]})",
            abs(out1[sampleIdx].toInt() - dry1[sampleIdx].toInt()) <= 200
        )

        // After ramp-up, output differs from dry and pans asymmetrically between L and R
        assertFalse("8D output after ramp-up must differ from dry input", dry2.contentEquals(out2))

        var maxChannelDelta = 0
        for (i in 0 until 4800) {
            val l = out2[i * 2].toInt()
            val r = out2[i * 2 + 1].toInt()
            assertTrue("Left sample out of Short range: $l", l in Short.MIN_VALUE.toInt()..Short.MAX_VALUE.toInt())
            assertTrue("Right sample out of Short range: $r", r in Short.MIN_VALUE.toInt()..Short.MAX_VALUE.toInt())
            val delta = abs(l - r)
            if (delta > maxChannelDelta) maxChannelDelta = delta
        }
        assertTrue("8D panning should create noticeable L/R channel separation (delta=$maxChannelDelta)", maxChannelDelta > 1000)
    }

    @Test
    fun eightD_bitPerfectBypass_reportsCanBypassAndCopiesBitForBit() {
        val service = AudioFxService().apply {
            eightD = EightDParams(enabled = true, rotationSpeedHz = 0.5f, depth = 1.0f)
            bitPerfectBypass = true
        }
        val processor = EightDAudioProcessor(service)
        processor.configure(stereoFormat)
        processor.flush()

        assertTrue("bitPerfectBypass must make canBypass() return true", processor.canBypass())

        val dryBytes = shortsToBytes(makeSineStereoShorts(frames = 2048, amplitude = 24000))
        val outBytes = processBytes(processor, dryBytes)
        assertArrayEquals("bitPerfectBypass must copy PCM bit-for-bit untouched", dryBytes, outBytes)
    }

    @Test
    fun eightD_onFlushAndOnReset_resetSmoothingAndPhaseState() {
        val service = AudioFxService().apply {
            eightD = EightDParams(enabled = true, rotationSpeedHz = 0.5f, depth = 1.0f)
        }
        val processor = EightDAudioProcessor(service)
        processor.configure(stereoFormat)
        processor.flush()

        val dry = makeSineStereoShorts(frames = 4800, amplitude = 20000)
        val dryBytes = shortsToBytes(dry)

        // Advance phase and ramp smoothedEnabled up to 1.0
        val firstRunOut = processBytes(processor, dryBytes)

        // Disable 8D without flushing: smoothedEnabled > 0 so canBypass() stays false for fade-out
        service.eightD = EightDParams(enabled = false)
        assertFalse("Before flush, smoothedEnabled > 0 keeps canBypass() false", processor.canBypass())

        // flush() triggers onFlush(), resetting phase = 0.0 and smoothedEnabled = 0f
        processor.flush()
        assertTrue("After flush with 8D disabled, canBypass() must be true", processor.canBypass())

        // Re-enable 8D and flush again: output must deterministically match the fresh first run
        service.eightD = EightDParams(enabled = true, rotationSpeedHz = 0.5f, depth = 1.0f)
        processor.flush()
        val afterFlushOut = processBytes(processor, dryBytes)
        assertArrayEquals("onFlush() should reset phase and smoothing identically to initial state", firstRunOut, afterFlushOut)

        // Advance again, then reset() -> onReset() clears sampleRate, phase, and smoothing
        processBytes(processor, dryBytes)
        processor.reset()
        assertFalse("reset() must deactivate BaseAudioProcessor", processor.isActive())
        assertTrue("After reset() (sampleRate=0), canBypass() must return true even with 8D enabled", processor.canBypass())

        // Re-configuring after reset() reproduces the exact initial output
        processor.configure(stereoFormat)
        processor.flush()
        val afterResetOut = processBytes(processor, dryBytes)
        assertArrayEquals("onReset() followed by configure/flush should match fresh state", firstRunOut, afterResetOut)
    }

    // -------------------------------------------------------------------------
    // 2. SpatialAudioProcessor
    // -------------------------------------------------------------------------

    @Test
    fun spatial_stageActiveForcesStereoCrossfeedAndSpeakersToStepAside_whileMonoStillFoldsDown() {
        for (mode in listOf(SpatialMode.Crossfeed, SpatialMode.Speakers)) {
            val service = AudioFxService().apply {
                spatial = SpatialParams(enabled = true, mode = mode, mono = false, amount = 1f)
                stage = StageSettings(enabled = true).toParams(speaker = false)
            }
            val processor = SpatialAudioProcessor(service)
            assertEquals(stereoFormat, processor.configure(stereoFormat))
            processor.flush()

            // Stage active + mono = false -> Spatial steps aside completely
            assertTrue("Stage active with mono=false must allow Spatial ($mode) to bypass", processor.canBypass())
            val asymmetricBytes = shortsToBytes(makeAsymmetricStereoShorts(frames = 512, leftVal = 14000, rightVal = -4000))
            val steppedAsideOut = processBytes(processor, asymmetricBytes)
            assertArrayEquals("Spatial ($mode) must pass audio bit-for-bit when Stage is active and mono=false", asymmetricBytes, steppedAsideOut)

            // Stage active + mono = true -> Spatial does NOT bypass, folds L/R down to mono
            service.spatial = SpatialParams(enabled = true, mode = mode, mono = true, amount = 1f)
            processor.flush()
            assertFalse("mono=true must disable bypass even when Stage is active ($mode)", processor.canBypass())

            val monoOut = bytesToShorts(processBytes(processor, asymmetricBytes))
            val expectedMono = (14000 + (-4000)) / 2 // 5000
            for (f in 0 until 512) {
                val l = monoOut[f * 2].toInt()
                val r = monoOut[f * 2 + 1].toInt()
                assertTrue("Mono fold-down left expected ~$expectedMono, got $l", abs(l - expectedMono) <= 2)
                assertTrue("Mono fold-down right expected ~$expectedMono, got $r", abs(r - expectedMono) <= 2)
                assertTrue("Mono fold-down L and R should match ($l vs $r)", abs(l - r) <= 1)
            }

            // bitPerfectBypass = true overrides mono = true as well
            service.bitPerfectBypass = true
            assertTrue("bitPerfectBypass must override mono=true ($mode)", processor.canBypass())
            val bitPerfectOut = processBytes(processor, asymmetricBytes)
            assertArrayEquals("bitPerfectBypass must pass original asymmetric stereo untouched even when mono=true", asymmetricBytes, bitPerfectOut)
        }
    }

    @Test
    fun spatial_bitPerfectBypassBypassesWhenSpatialEnabled() {
        for (mode in listOf(SpatialMode.Crossfeed, SpatialMode.Speakers)) {
            val service = AudioFxService().apply {
                spatial = SpatialParams(enabled = true, mode = mode, amount = 1f, mono = false)
                stage = StageParams.Off
                bitPerfectBypass = false
            }
            val processor = SpatialAudioProcessor(service)
            processor.configure(stereoFormat)
            processor.flush()

            val dryBytes = shortsToBytes(makeAsymmetricStereoShorts(frames = 1024, leftVal = 16000, rightVal = 0))

            // Sanity check: active spatial without bitPerfectBypass alters asymmetric stereo
            assertFalse(processor.canBypass())
            val spatialOut = processBytes(processor, dryBytes)
            assertFalse("Active spatial ($mode) should modify asymmetric stereo when bitPerfectBypass=false", dryBytes.contentEquals(spatialOut))

            // Enable bitPerfectBypass -> bypasses bit-for-bit
            service.bitPerfectBypass = true
            assertTrue("bitPerfectBypass=true must force canBypass()=true for $mode", processor.canBypass())
            val bypassOut = processBytes(processor, dryBytes)
            assertArrayEquals("bitPerfectBypass=true must pass audio bit-for-bit untouched for $mode", dryBytes, bypassOut)
        }
    }

    // -------------------------------------------------------------------------
    // 3. VolumeCurve
    // -------------------------------------------------------------------------

    @Test
    fun volumeCurve_disabledReturnsClampedLinearVolume() {
        val curve = VolumeCurve(enabled = false, exponent = 4f, limit = 0.35f)
        assertEquals(0f, curve.gain(-0.5f), 1e-6f)
        assertEquals(0f, curve.gain(0f), 1e-6f)
        assertEquals(0.25f, curve.gain(0.25f), 1e-6f)
        assertEquals(0.75f, curve.gain(0.75f), 1e-6f)
        assertEquals(1f, curve.gain(1f), 1e-6f)
        assertEquals(1f, curve.gain(1.8f), 1e-6f)
    }

    @Test
    fun volumeCurve_enabledAppliesPowerCurveWithExponentAndLimitClamping() {
        val standard = VolumeCurve(enabled = true, exponent = 2f, limit = 0.8f)
        assertEquals(0f, standard.gain(-0.1f), 1e-6f)
        assertEquals(0.2f, standard.gain(0.5f), 1e-6f)
        assertEquals(0.8f, standard.gain(1f), 1e-6f)
        assertEquals(0.8f, standard.gain(1.5f), 1e-6f)

        // Exponent clamped to [1f, 5f]
        val lowExp = VolumeCurve(enabled = true, exponent = 0.2f, limit = 1f)
        assertEquals(0.5f, lowExp.gain(0.5f), 1e-6f)

        val highExp = VolumeCurve(enabled = true, exponent = 10f, limit = 1f)
        assertEquals(0.5f.pow(5f), highExp.gain(0.5f), 1e-6f)

        // Limit clamped to [0.05f, 1f]
        val lowLimit = VolumeCurve(enabled = true, exponent = 1f, limit = 0.01f)
        assertEquals(0.05f, lowLimit.gain(1f), 1e-6f)

        val highLimit = VolumeCurve(enabled = true, exponent = 1f, limit = 2.5f)
        assertEquals(1f, highLimit.gain(1f), 1e-6f)

        // Both exponent and limit clamped simultaneously
        val clampedBoth = VolumeCurve(enabled = true, exponent = 9f, limit = -1f)
        assertEquals(0.05f * 0.5f.pow(5f), clampedBoth.gain(0.5f), 1e-6f)
    }

    // -------------------------------------------------------------------------
    // 4. StageSettings & StagePresets
    // -------------------------------------------------------------------------

    @Test
    fun stageSettings_boxScalesMonotonicallyFromStudioToHall() {
        val studio = StageSettings(roomSize = 0f).box
        assertEquals(3.5f, studio.width, 1e-3f)
        assertEquals(3.5f * 1.3f, studio.depth, 1e-3f)
        assertEquals(2.6f, studio.height, 1e-3f)

        val hall = StageSettings(roomSize = 1f).box
        assertEquals(22f, hall.width, 1e-3f)
        assertEquals(22f * 1.3f, hall.depth, 1e-3f)
        assertEquals(9.0f, hall.height, 1e-3f)

        val sizes = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { StageSettings(roomSize = it).box }
        for (i in 0 until sizes.lastIndex) {
            assertTrue("Width must increase monotonically", sizes[i + 1].width > sizes[i].width)
            assertTrue("Depth must increase monotonically", sizes[i + 1].depth > sizes[i].depth)
            assertTrue("Height must increase monotonically", sizes[i + 1].height > sizes[i].height)
        }
    }

    @Test
    fun stageSettings_playsOnRespectsEnabledAndSpeakerMode() {
        assertFalse(StageSettings(enabled = true, onSpeakers = StageSpeakers.Off).playsOn(speaker = true))
        assertTrue(StageSettings(enabled = true, onSpeakers = StageSpeakers.Off).playsOn(speaker = false))

        assertTrue(StageSettings(enabled = true, onSpeakers = StageSpeakers.Stereo).playsOn(speaker = true))
        assertTrue(StageSettings(enabled = true, onSpeakers = StageSpeakers.Stereo).playsOn(speaker = false))

        assertTrue(StageSettings(enabled = true, onSpeakers = StageSpeakers.Keep3D).playsOn(speaker = true))
        assertTrue(StageSettings(enabled = true, onSpeakers = StageSpeakers.Keep3D).playsOn(speaker = false))

        for (mode in StageSpeakers.entries) {
            assertFalse(StageSettings(enabled = false, onSpeakers = mode).playsOn(speaker = false))
            assertFalse(StageSettings(enabled = false, onSpeakers = mode).playsOn(speaker = true))
        }
    }

    @Test
    fun stageSettings_toParamsPopulatesNativeFieldsAndDividesMultiCopyGainsEqually() {
        val objects = listOf(
            StageObject(id = 0, source = StageSource.Vocal, x = -0.2f, y = 0.5f, z = 0.4f, levelDb = 0f, width = 0.6f),
            StageObject(id = 1, source = StageSource.Vocal, x = 0.2f, y = 0.5f, z = 0.4f, levelDb = 0f, width = 0.6f),
            StageObject(id = 2, source = StageSource.Vocal, x = 0.0f, y = 0.6f, z = 0.5f, levelDb = 0f, width = 0.6f),
            StageObject(id = 3, source = StageSource.Sub, x = -0.5f, y = 0.1f, z = 0.6f, levelDb = 0f),
            StageObject(id = 4, source = StageSource.Sub, x = 0.5f, y = 0.1f, z = 0.6f, levelDb = 0f),
        )
        val settings = StageSettings(
            enabled = true,
            objects = objects,
            listener = StageListener(x = 0.1f, y = 0.4f, z = -0.2f, yaw = 15f),
            roomSize = 0.5f,
            walls = StageWalls.Concrete,
            roomAmount = 0.65f,
            levelDb = 0f,
            onSpeakers = StageSpeakers.Stereo,
        )

        // Speaker mode -> Enabled = 1, Mode = ModeSpeakers
        val speakerParams = settings.toParams(speaker = true)
        assertTrue(speakerParams.enabled)
        assertEquals(1f, speakerParams.values[StageNative.Enabled], 1e-6f)
        assertEquals(StageNative.ModeSpeakers, speakerParams.values[StageNative.Mode], 1e-6f)

        val expectedBox = settings.box
        assertEquals(expectedBox.width, speakerParams.values[StageNative.RoomWidth], 1e-5f)
        assertEquals(expectedBox.depth, speakerParams.values[StageNative.RoomDepth], 1e-5f)
        assertEquals(expectedBox.height, speakerParams.values[StageNative.RoomHeight], 1e-5f)
        assertEquals(StageWalls.Concrete.absorption, speakerParams.values[StageNative.Absorption], 1e-6f)
        assertEquals(StageWalls.Concrete.damping, speakerParams.values[StageNative.Damping], 1e-6f)
        assertEquals(0.65f, speakerParams.values[StageNative.RoomAmount], 1e-6f)
        assertEquals(0.1f * expectedBox.width / 2f, speakerParams.values[StageNative.ListenerX], 1e-5f)
        assertEquals(0.4f * expectedBox.height, speakerParams.values[StageNative.ListenerY], 1e-5f)
        assertEquals(-0.2f * expectedBox.depth / 2f, speakerParams.values[StageNative.ListenerZ], 1e-5f)
        assertEquals(15f, speakerParams.values[StageNative.ListenerYaw], 1e-6f)
        assertEquals(1f, speakerParams.values[StageNative.Master], 1e-6f)

        // 3 Vocal copies -> each gets 1f / 3f; 4th slot remains 0f
        for (copy in 0 until 3) {
            val slot = StageSource.Vocal.ordinal * StageNative.Copies + copy
            val gainAt = StageNative.Objects + slot * StageNative.ObjectStride + 3
            assertEquals("Vocal copy $copy gain", 1f / 3f, speakerParams.values[gainAt], 1e-5f)
        }
        val unusedVocalGainAt = StageNative.Objects + (StageSource.Vocal.ordinal * StageNative.Copies + 3) * StageNative.ObjectStride + 3
        assertEquals(0f, speakerParams.values[unusedVocalGainAt], 1e-6f)

        // 2 Sub copies -> each gets 0.5f
        for (copy in 0 until 2) {
            val slot = StageSource.Sub.ordinal * StageNative.Copies + copy
            val gainAt = StageNative.Objects + slot * StageNative.ObjectStride + 3
            assertEquals("Sub copy $copy gain", 0.5f, speakerParams.values[gainAt], 1e-5f)
        }

        // Headphones mode -> Mode = ModeHeadphones
        val headphoneParams = settings.toParams(speaker = false)
        assertTrue(headphoneParams.enabled)
        assertEquals(1f, headphoneParams.values[StageNative.Enabled], 1e-6f)
        assertEquals(StageNative.ModeHeadphones, headphoneParams.values[StageNative.Mode], 1e-6f)

        // Speaker with StageSpeakers.Off -> Enabled = 0
        val speakerOffParams = settings.copy(onSpeakers = StageSpeakers.Off).toParams(speaker = true)
        assertFalse(speakerOffParams.enabled)
        assertEquals(0f, speakerOffParams.values[StageNative.Enabled], 1e-6f)
    }

    @Test
    fun stagePresets_applyPreservesUserLevelSpeakersAndOutputKinds() {
        val outputKinds = mapOf("speaker_built_in" to true, "bt_headphones" to false)
        val userSettings = StageSettings(
            enabled = true,
            levelDb = -4.5f,
            onSpeakers = StageSpeakers.Keep3D,
            outputKinds = outputKinds,
        )
        val hallPreset = StagePresets.All.first { it.id == "hall" }

        val applied = StagePresets.apply(userSettings, hallPreset)

        // Preserved user choices
        assertTrue(applied.enabled)
        assertEquals(-4.5f, applied.levelDb, 1e-6f)
        assertEquals(StageSpeakers.Keep3D, applied.onSpeakers)
        assertEquals(outputKinds, applied.outputKinds)

        // Updated preset room fields
        assertEquals(hallPreset.id, applied.presetId)
        assertEquals(hallPreset.objects, applied.objects)
        assertEquals(hallPreset.listener, applied.listener)
        assertEquals(hallPreset.roomSize, applied.roomSize, 1e-6f)
        assertEquals(hallPreset.walls, applied.walls)
        assertEquals(hallPreset.roomAmount, applied.roomAmount, 1e-6f)
    }

    // -------------------------------------------------------------------------
    // 5. FxPreset Serialization
    // -------------------------------------------------------------------------

    @Test
    fun fxPreset_kotlinxJsonRoundTripPreservesAllSettings() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val original = FxPreset(
            id = "preset-studio-custom",
            name = "Late Night Studio",
            reverb = ReverbSettings(
                enabled = true,
                mix = 0.42f,
                roomSize = 0.72f,
                damping = 0.38f,
                wet = 0.65f,
                dry = 0.95f,
                width = 0.9f,
                preDelayMs = 18f,
                lowCutHz = 210f,
                presetId = "hall",
            ),
            eightD = EightDSettings(
                enabled = true,
                rotationSpeedHz = 0.25f,
                depth = 0.92f,
                reverbLevel = 0.55f,
            ),
            loudness = LoudnessSettings(
                enabled = true,
                boostDb = 6.5f,
                compression = 0.45f,
                presetName = "Warm",
            ),
            spatial = SpatialSettings(
                enabled = true,
                isSpeakersMode = true,
                headShadowHz = 850f,
                crossfeedDb = -6.0f,
                speakerAngleDeg = 42f,
                amount = 0.88f,
                mono = false,
                surround = true,
            ),
            playback = PlaybackSettings(
                speed = 1.15f,
                preservePitch = false,
                pitchSemitones = -2.0f,
            ),
            volume = VolumeSettings(
                enabled = true,
                exponent = 2.6f,
                limit = 0.85f,
            ),
            stage = StageSettings(
                enabled = true,
                presetId = "front_row",
                objects = listOf(
                    StageObject(
                        id = 10,
                        source = StageSource.Vocal,
                        x = 0.1f,
                        y = 0.4f,
                        z = 0.5f,
                        levelDb = 1.5f,
                        muted = false,
                        solo = true,
                        width = 0.8f,
                    ),
                    StageObject(
                        id = 11,
                        source = StageSource.Ambience,
                        x = 0f,
                        y = 0.8f,
                        z = -0.6f,
                        levelDb = -2.0f,
                        muted = true,
                        solo = false,
                        width = 1.0f,
                    ),
                ),
                listener = StageListener(x = -0.05f, y = 0.33f, z = -0.25f, yaw = -12f),
                roomSize = 0.64f,
                walls = StageWalls.Concrete,
                roomAmount = 0.52f,
                levelDb = -1.5f,
                onSpeakers = StageSpeakers.Keep3D,
                outputKinds = mapOf("usb_dac" to false),
            ),
        )

        val encoded = json.encodeToString(FxPreset.serializer(), original)
        val decoded = json.decodeFromString(FxPreset.serializer(), encoded)

        assertEquals(original, decoded)
        assertEquals(original.reverb, decoded.reverb)
        assertEquals(original.eightD, decoded.eightD)
        assertEquals(original.loudness, decoded.loudness)
        assertEquals(original.spatial, decoded.spatial)
        assertEquals(original.playback, decoded.playback)
        assertEquals(original.volume, decoded.volume)
        assertEquals(original.stage, decoded.stage)
    }
}
