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
import org.junit.Assert.assertTrue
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
    fun separateSound_featureFlagIsDisabledWithNoActiveRoutingOverride() {
        assertFalse(AudioOutputRouterManager.MULTI_OUTPUT_ENABLED)
        assertFalse(AudioOutputRouterManager.isSplitOutputPinActive)
        assertFalse(AudioOutputRouterManager.isSplitBluetoothPinActive)
        assertEquals(1.0f, AudioOutputRouterManager.currentIndependentVolumeMultiplier, 0.0f)
    }

    @Test
    fun accentOption_legacyNeonGreenMigratesToPureEditorialAndIsRemoved() {
        assertFalse(com.myplayer.app.ui.myplayer.MyPlayerAccentOption.entries.any { it.name == "NEON_GREEN" })
        assertEquals(
            com.myplayer.app.ui.myplayer.MyPlayerAccentOption.PURE_EDITORIAL,
            com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.resolveOrMigrateAccent("NEON_GREEN")
        )
        assertEquals(
            com.myplayer.app.ui.myplayer.MyPlayerAccentOption.PURE_EDITORIAL,
            com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.resolveOrMigrateAccent(null)
        )
    }

    @Test
    fun downloadWorker_extractQueryContentLengthAndMime_skipsRedundantProbe() {
        val ytUrl = "https://rr3---sn-gwpa-qxal.googlevideo.com/videoplayback?expire=1700000000&mime=audio%2Fwebm&clen=4829104&gir=yes"
        assertEquals(4829104L, com.myplayer.app.data.download.DownloadWorker.extractQueryContentLength(ytUrl))
        assertTrue(com.myplayer.app.data.download.DownloadWorker.hasQueryMimeHint(ytUrl))

        val plainUrl = "https://example.com/audio.mp3"
        assertEquals(-1L, com.myplayer.app.data.download.DownloadWorker.extractQueryContentLength(plainUrl))
        assertFalse(com.myplayer.app.data.download.DownloadWorker.hasQueryMimeHint(plainUrl))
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

    @Test
    fun systemRouteOption_explicitSelectionMatchesWithoutDependingOnOsActiveFlag() {
        val router = allocateRouterWithoutAndroidContext()
        val routes = listOf(
            SystemRouteOption(
                routeId = "bt:AA:BB:CC:DD:EE:FF",
                name = "JBL Flip 6",
                category = OutputDeviceCategory.BLUETOOTH_A2DP,
                address = "AA:BB:CC:DD:EE:FF",
                isSystemActiveRoute = true
            ),
            SystemRouteOption(
                routeId = "BUILTIN_SPEAKER",
                name = "Phone Built-in Speaker",
                category = OutputDeviceCategory.PHONE_SPEAKER,
                isSystemActiveRoute = false
            )
        )

        val matchedIdx = router.findMatchingOtherAppsRouteIndex(
            routes = routes,
            desiredRouteId = "BUILTIN_SPEAKER",
            desiredCategory = OutputDeviceCategory.PHONE_SPEAKER,
            desiredName = "Phone Built-in Speaker"
        )
        assertEquals(1, matchedIdx)

        val fallbackByNameIdx = router.findMatchingOtherAppsRouteIndex(
            routes = routes,
            desiredRouteId = "sink_99",
            desiredCategory = OutputDeviceCategory.BLUETOOTH_A2DP,
            desiredName = "JBL Flip 6"
        )
        assertEquals(0, fallbackByNameIdx)
    }

    @Test
    fun areSamePhysicalOutput_doesNotFalseMatchDifferentBluetoothDevices() {
        val router = allocateRouterWithoutAndroidContext()
        val speaker = ConnectedAudioOutputDevice(
            id = 10,
            productName = "JBL Flip 6 (Bluetooth A2DP)",
            type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            typeLabel = "Bluetooth A2DP",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "11:22:33:44:55:66"
        )
        val earbudsRoute = SystemRouteOption(
            routeId = "bt:AA:BB:CC:DD:EE:FF",
            name = "Bluetooth A2DP",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "AA:BB:CC:DD:EE:FF"
        )
        assertFalse(router.areSamePhysicalOutput(speaker, earbudsRoute))
    }

    @Test
    fun deriveScenarioForSelections_preservesDefaultWhenMyPlayerUnpinned() {
        val router = allocateRouterWithoutAndroidContext()
        assertEquals(
            MultiOutputScenario.DEFAULT_SYSTEM,
            router.deriveScenarioForSelections(
                myPlayerCategory = null,
                otherAppsCategory = OutputDeviceCategory.PHONE_SPEAKER
            )
        )
        assertEquals(
            MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE,
            router.deriveScenarioForSelections(
                myPlayerCategory = OutputDeviceCategory.BLUETOOTH_A2DP,
                otherAppsCategory = OutputDeviceCategory.PHONE_SPEAKER
            )
        )
        assertEquals(
            MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS,
            router.deriveScenarioForSelections(
                myPlayerCategory = OutputDeviceCategory.PHONE_SPEAKER,
                otherAppsCategory = OutputDeviceCategory.BLUETOOTH_A2DP
            )
        )
    }

    @Test
    fun systemTransferLimiter_enforcesCooldownAndTripsAntiZigZagBreaker() {
        val limiter = AudioOutputRouterManager.SystemTransferLimiter(
            cooldownMs = 1800L,
            windowMs = 12_000L,
            maxAttemptsInWindow = 3
        )
        val routeId = "BUILTIN_SPEAKER"

        assertTrue(limiter.shouldAllowTransfer(routeId, nowMs = 1000L, userInitiated = false))
        assertFalse(limiter.shouldAllowTransfer(routeId, nowMs = 1500L, userInitiated = false))
        assertTrue(limiter.shouldAllowTransfer(routeId, nowMs = 3000L, userInitiated = false))
        assertTrue(limiter.shouldAllowTransfer(routeId, nowMs = 5000L, userInitiated = false))
        assertFalse(limiter.shouldAllowTransfer(routeId, nowMs = 7000L, userInitiated = false))
        assertEquals(routeId, limiter.blockedRouteId)

        assertTrue(limiter.shouldAllowTransfer(routeId, nowMs = 7100L, userInitiated = true))
        assertNull(limiter.blockedRouteId)
    }

    @Test
    fun findMatchingOtherAppsRouteIndex_categoryFallbackNeverCollidesWithPinnedSpeaker() {
        val router = allocateRouterWithoutAndroidContext()
        val routes = listOf(
            SystemRouteOption(
                routeId = "bt:11:22:33:44:55:66",
                name = "BT Speaker",
                category = OutputDeviceCategory.BLUETOOTH_A2DP,
                address = "11:22:33:44:55:66"
            ),
            SystemRouteOption(
                routeId = "BUILTIN_SPEAKER",
                name = "Phone Speaker",
                category = OutputDeviceCategory.PHONE_SPEAKER
            )
        )
        val pinnedBtSpeaker = ConnectedAudioOutputDevice(
            id = 10,
            productName = "BT Speaker",
            type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            typeLabel = "Bluetooth A2DP",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "11:22:33:44:55:66"
        )

        val matchedIdx = router.findMatchingOtherAppsRouteIndex(
            routes = routes,
            desiredRouteId = null,
            desiredCategory = OutputDeviceCategory.BLUETOOTH_A2DP,
            desiredName = "",
            excludeDeviceForCategoryFallback = pinnedBtSpeaker
        )
        assertEquals(1, matchedIdx)
    }

    @Test
    fun areSystemRoutesEquivalent_treatsDefaultRouteAndBuiltinSpeakerAsSamePhysicalPhoneOutput() {
        val router = allocateRouterWithoutAndroidContext()
        val routeA = SystemRouteOption(
            routeId = "DEFAULT_ROUTE",
            name = "Phone Speaker",
            category = OutputDeviceCategory.PHONE_SPEAKER
        )
        val routeB = SystemRouteOption(
            routeId = "com.android.server.media/.SystemMediaRoute2Provider:ROUTE_ID_BUILTIN_SPEAKER",
            name = "Phone Built-in Speaker",
            category = OutputDeviceCategory.PHONE_SPEAKER
        )
        assertTrue(router.areSystemRoutesEquivalent(routeA, routeB))

        val btRouteA = SystemRouteOption(
            routeId = "bt_a2dp:AA:BB:CC:11:22:33",
            name = "BT Speaker",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "AA:BB:CC:11:22:33"
        )
        val btRouteB = SystemRouteOption(
            routeId = "com.android.bluetooth/.a2dp:AA:BB:CC:11:22:33",
            name = "BT Speaker",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "AA:BB:CC:11:22:33"
        )
        assertTrue(router.areSystemRoutesEquivalent(btRouteA, btRouteB))

        val btEarbuds = SystemRouteOption(
            routeId = "bt_a2dp:DD:EE:FF:44:55:66",
            name = "BT Earbuds",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "DD:EE:FF:44:55:66"
        )
        assertFalse(router.areSystemRoutesEquivalent(btRouteA, btEarbuds))
    }

    @Test
    fun resolveSwappedPair_swapsBidirectionalBtPhoneAndDualBudsCleanly() {
        val router = allocateRouterWithoutAndroidContext()
        val btSpeakerDev = ConnectedAudioOutputDevice(
            id = 10,
            productName = "BT Speaker",
            type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            typeLabel = "Bluetooth A2DP",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "11:22:33:44:55:66"
        )
        val phoneDev = ConnectedAudioOutputDevice(
            id = 1,
            productName = "Phone Speaker",
            type = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            typeLabel = "Phone Speaker",
            category = OutputDeviceCategory.PHONE_SPEAKER
        )
        val btSpeakerRoute = SystemRouteOption(
            routeId = "bt:11:22:33:44:55:66",
            name = "BT Speaker",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "11:22:33:44:55:66"
        )
        val phoneRoute = SystemRouteOption(
            routeId = "BUILTIN_SPEAKER",
            name = "Phone Speaker",
            category = OutputDeviceCategory.PHONE_SPEAKER
        )

        val btPhoneDevices = listOf(btSpeakerDev, phoneDev)
        val btPhoneRoutes = listOf(btSpeakerRoute, phoneRoute)

        val swappedToPhone = router.resolveSwappedPair(
            devices = btPhoneDevices,
            routes = btPhoneRoutes,
            currentMyPlayerDev = btSpeakerDev,
            currentOtherRoute = phoneRoute
        )
        assertEquals(phoneDev, swappedToPhone?.first)
        assertEquals(btSpeakerRoute, swappedToPhone?.second)

        val swappedBackToBt = router.resolveSwappedPair(
            devices = btPhoneDevices,
            routes = btPhoneRoutes,
            currentMyPlayerDev = phoneDev,
            currentOtherRoute = btSpeakerRoute
        )
        assertEquals(btSpeakerDev, swappedBackToBt?.first)
        assertEquals(phoneRoute, swappedBackToBt?.second)

        val btEarbudsDev = ConnectedAudioOutputDevice(
            id = 20,
            productName = "BT Earbuds",
            type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            typeLabel = "Bluetooth A2DP",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "AA:BB:CC:DD:EE:FF"
        )
        val btEarbudsRoute = SystemRouteOption(
            routeId = "bt:AA:BB:CC:DD:EE:FF",
            name = "BT Earbuds",
            category = OutputDeviceCategory.BLUETOOTH_A2DP,
            address = "AA:BB:CC:DD:EE:FF"
        )
        val dualDevices = listOf(btSpeakerDev, btEarbudsDev)
        val dualRoutes = listOf(btSpeakerRoute, btEarbudsRoute)

        val swappedToEarbuds = router.resolveSwappedPair(
            devices = dualDevices,
            routes = dualRoutes,
            currentMyPlayerDev = btSpeakerDev,
            currentOtherRoute = btEarbudsRoute
        )
        assertEquals(btEarbudsDev, swappedToEarbuds?.first)
        assertEquals(btSpeakerRoute, swappedToEarbuds?.second)

        val swappedBackToSpeaker = router.resolveSwappedPair(
            devices = dualDevices,
            routes = dualRoutes,
            currentMyPlayerDev = btEarbudsDev,
            currentOtherRoute = btSpeakerRoute
        )
        assertEquals(btSpeakerDev, swappedBackToSpeaker?.first)
        assertEquals(btEarbudsRoute, swappedBackToSpeaker?.second)
    }

    @Test
    fun systemTransferLimiter_defaultConfigBlocksSubSecondZigZagAndAllowsExplicitUserTap() {
        val limiter = AudioOutputRouterManager.SystemTransferLimiter()
        val routeId = "BUILTIN_SPEAKER"

        assertTrue(limiter.shouldAllowTransfer(routeId, nowMs = 1000L, userInitiated = false))
        assertFalse(limiter.shouldAllowTransfer(routeId, nowMs = 1500L, userInitiated = false))
        assertFalse(limiter.shouldAllowTransfer(routeId, nowMs = 8000L, userInitiated = false))
        assertEquals(routeId, limiter.blockedRouteId)

        assertTrue(limiter.shouldAllowTransfer(routeId, nowMs = 8200L, userInitiated = true))
        assertNull(limiter.blockedRouteId)
    }

    @Test
    fun isDestructiveLegacyDeviceRoute_distinguishesSamsungLegacyDeviceRouteFromModernBuiltinSpeaker() {
        val router = allocateRouterWithoutAndroidContext()

        assertTrue(
            router.isDestructiveLegacyDeviceRoute(
                "com.android.server.media/.SystemMediaRoute2Provider:DEVICE_ROUTE",
                sdkInt = 34
            )
        )
        assertTrue(
            router.isDestructiveLegacyDeviceRoute(
                "com.android.server.media/.SystemMediaRoute2Provider:DEVICE_ROUTE",
                sdkInt = 36
            )
        )
        assertFalse(
            router.isDestructiveLegacyDeviceRoute(
                "com.android.server.media/.SystemMediaRoute2Provider:ROUTE_ID_BUILTIN_SPEAKER",
                sdkInt = 36
            )
        )
    }

    private fun allocateRouterWithoutAndroidContext(): AudioOutputRouterManager {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = theUnsafeField.get(null)
        val allocateInstance = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateInstance.invoke(unsafe, AudioOutputRouterManager::class.java) as AudioOutputRouterManager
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
