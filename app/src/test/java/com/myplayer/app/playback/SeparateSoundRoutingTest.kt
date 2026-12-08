package com.myplayer.app.playback

import android.media.AudioDeviceInfo
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import com.myplayer.app.playback.usb.UsbDirectAudioSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer

@UnstableApi
class SeparateSoundRoutingTest {

    @Test
    fun multiOutputScenario_fromId_resolvesAllKnownIdsAndFallsBackToDefaultSystem() {
        assertEquals(
            MultiOutputScenario.DEFAULT_SYSTEM,
            MultiOutputScenario.fromId("default_system")
        )
        assertEquals(
            MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE,
            MultiOutputScenario.fromId("myplayer_bt_reels_phone")
        )
        assertEquals(
            MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS,
            MultiOutputScenario.fromId("myplayer_speaker_reels_earbuds")
        )
        assertEquals(
            MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS,
            MultiOutputScenario.fromId("dual_speaker_and_earbuds")
        )
        assertEquals(
            MultiOutputScenario.DEFAULT_SYSTEM,
            MultiOutputScenario.fromId("unknown_scenario_id")
        )
        assertEquals(
            MultiOutputScenario.DEFAULT_SYSTEM,
            MultiOutputScenario.fromId(null)
        )
    }

    @Test
    fun audioOutputRouterState_defaultsMatchStandardRouting() {
        val state = AudioOutputRouterState()

        assertEquals(MultiOutputScenario.DEFAULT_SYSTEM, state.activeScenario)
        assertFalse(state.ignoreAudioFocus)
        assertFalse(state.autoSyncExternalStream)
        assertEquals(1.0f, state.independentAppVolume, 0.0f)
        assertFalse(state.isTrueDualSplitActive)
    }

    @Test
    fun usbDirectAudioSink_setPreferredDeviceNull_forwardsToDelegate() {
        val delegate = FakeRecordingAudioSink()
        val controller = allocateControllerWithoutAndroidContext()
        val sink = UsbDirectAudioSink(delegate = delegate, controller = controller)

        sink.setPreferredDevice(null)

        assertEquals(1, delegate.lastPreferredDeviceCalls)
        assertNull(delegate.lastPreferredDevice)
    }

    private fun allocateControllerWithoutAndroidContext(): BitPerfectUsbController {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = theUnsafeField.get(null)
        val allocateInstance = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateInstance.invoke(unsafe, BitPerfectUsbController::class.java) as BitPerfectUsbController
    }

    private class FakeRecordingAudioSink : AudioSink {
        var lastPreferredDeviceCalls: Int = 0
        var lastPreferredDevice: AudioDeviceInfo? = null

        override fun setListener(listener: AudioSink.Listener) = Unit

        override fun supportsFormat(format: Format): Boolean = false

        override fun getFormatSupport(format: Format): Int = AudioSink.SINK_FORMAT_UNSUPPORTED

        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = AudioSink.CURRENT_POSITION_NOT_SET

        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) = Unit

        override fun play() = Unit

        override fun handleDiscontinuity() = Unit

        override fun handleBuffer(
            buffer: ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ): Boolean = true

        override fun playToEndOfStream() = Unit

        override fun isEnded(): Boolean = false

        override fun hasPendingData(): Boolean = false

        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = Unit

        override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT

        override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) = Unit

        override fun getSkipSilenceEnabled(): Boolean = false

        override fun setAudioAttributes(audioAttributes: AudioAttributes) = Unit

        override fun getAudioAttributes(): AudioAttributes? = null

        override fun setAudioSessionId(audioSessionId: Int) = Unit

        override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) = Unit

        override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) {
            lastPreferredDeviceCalls++
            lastPreferredDevice = audioDeviceInfo
        }

        override fun enableTunnelingV21() = Unit

        override fun disableTunneling() = Unit

        override fun setVolume(volume: Float) = Unit

        override fun pause() = Unit

        override fun flush() = Unit

        override fun reset() = Unit
    }
}
