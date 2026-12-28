package com.myplayer.app.data.preferences

import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class StudioRuntimeBridgeTest {

    private var savedBottomPadding = 0.dp
    private var savedSnapshot = StudioSettingsSnapshot()

    @After
    fun tearDown() {
        StudioRuntimeBridge.bottomBarPadding = savedBottomPadding
        StudioRuntimeBridge.snapshot = savedSnapshot
    }

    @Test
    fun playerDesigns_excludeRingDesign() {
        val names = StudioPlayerDesign.entries.map { it.name }
        assertFalse("RING design must be removed", names.contains("RING"))
        assertEquals(6, StudioPlayerDesign.entries.size)
    }

    @Test
    fun resolveCustomColorArgb_respectsDynamicThemeAndZeroSentinel() {
        assertNull(
            StudioRuntimeBridge.resolveCustomColorArgb(
                StudioSettingsSnapshot(dynamicTheme = true, selectedThemeColorArgb = 0xFF8B5CF6.toInt())
            )
        )
        assertNull(
            StudioRuntimeBridge.resolveCustomColorArgb(
                StudioSettingsSnapshot(dynamicTheme = false, selectedThemeColorArgb = 0)
            )
        )
        assertEquals(
            0xFF38BDF8.toInt(),
            StudioRuntimeBridge.resolveCustomColorArgb(
                StudioSettingsSnapshot(dynamicTheme = false, selectedThemeColorArgb = 0xFF38BDF8.toInt())
            )
        )
    }

    @Test
    fun resolveDefaultTabRoute_mapsAllTabsCorrectly() {
        assertEquals("home", StudioRuntimeBridge.resolveDefaultTabRoute(StudioDefaultTab.HOME))
        assertEquals("search", StudioRuntimeBridge.resolveDefaultTabRoute(StudioDefaultTab.SEARCH))
        assertEquals("library", StudioRuntimeBridge.resolveDefaultTabRoute(StudioDefaultTab.LIBRARY))
    }

    @Test
    fun resolveSafeBottomPadding_clearsFloatingBottomNavBar() {
        StudioRuntimeBridge.bottomBarPadding = 160.dp
        assertEquals(184.dp, StudioRuntimeBridge.resolveSafeBottomPadding(systemNavInset = 24.dp, extra = 24.dp))

        StudioRuntimeBridge.bottomBarPadding = 0.dp
        assertEquals(48.dp, StudioRuntimeBridge.resolveSafeBottomPadding(systemNavInset = 24.dp, extra = 24.dp))
    }
}
