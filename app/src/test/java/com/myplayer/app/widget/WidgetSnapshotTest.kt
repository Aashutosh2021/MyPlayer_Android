package com.myplayer.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSnapshotTest {

    @Test
    fun `formatTime and progressThousandths match miniplayer display`() {
        assertEquals("0:00", MyPlayerWidgetSnapshot.formatTime(0L))
        assertEquals("0:59", MyPlayerWidgetSnapshot.formatTime(59_000L))
        assertEquals("3:22", MyPlayerWidgetSnapshot.formatTime(202_000L))

        assertEquals(0, MyPlayerWidgetSnapshot.progressThousandths(50_000L, 0L))
        assertEquals(500, MyPlayerWidgetSnapshot.progressThousandths(100_000L, 200_000L))
        assertEquals(1000, MyPlayerWidgetSnapshot.progressThousandths(250_000L, 200_000L))
    }
}
