package com.myplayer.app.ui.screens.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistReorderTest {

    @Test
    fun moveItem_movesUpAndDownAndGuardsBounds() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), PlaylistReorderMath.moveItem(list, 0, 1))
        assertEquals(listOf("a", "d", "b", "c"), PlaylistReorderMath.moveItem(list, 3, 1))
        assertEquals(list, PlaylistReorderMath.moveItem(list, 2, 2))
        assertEquals(list, PlaylistReorderMath.moveItem(list, -1, 1))
        assertEquals(list, PlaylistReorderMath.moveItem(list, 0, 99))
    }

    @Test
    fun findSwapTargetIndex_usesNeighborMidpointsIncludingVariableHeights() {
        // Items at 0..80, 92..192 (MixIt taller item), 204..284
        val tops = mapOf(0 to 0f, 1 to 92f, 2 to 204f)
        val sizes = mapOf(0 to 80f, 1 to 100f, 2 to 80f)

        // Dragging item 1 upward: midpoint of item 0 is 40
        assertNull(
            PlaylistReorderMath.findSwapTargetIndex(45f, 1, 3, tops::get, sizes::get)
        )
        assertEquals(
            0,
            PlaylistReorderMath.findSwapTargetIndex(39f, 1, 3, tops::get, sizes::get)
        )

        // Dragging item 0 downward past taller item 1: midpoint of item 1 is 142
        assertNull(
            PlaylistReorderMath.findSwapTargetIndex(140f, 0, 3, tops::get, sizes::get)
        )
        assertEquals(
            1,
            PlaylistReorderMath.findSwapTargetIndex(143f, 0, 3, tops::get, sizes::get)
        )

        // Dragging past bottom when already at last index
        assertNull(
            PlaylistReorderMath.findSwapTargetIndex(500f, 2, 3, tops::get, sizes::get)
        )
    }

    @Test
    fun computeAutoScrollDeltaPx_scrollsUpAndDownOnlyInEdgeZonesAndRespectsBounds() {
        val start = 0f
        val end = 1000f
        val edge = 100f
        val minSpeed = 200f
        val maxSpeed = 800f
        val dt = 0.016f

        // Middle deadzone -> no scroll
        assertEquals(
            0f,
            PlaylistReorderMath.computeAutoScrollDeltaPx(500f, start, end, edge, minSpeed, maxSpeed, dt, true, true),
            0.001f
        )

        // Near top edge -> negative scroll (scrolls upward)
        val upSlow = PlaylistReorderMath.computeAutoScrollDeltaPx(80f, start, end, edge, minSpeed, maxSpeed, dt, true, true)
        val upFast = PlaylistReorderMath.computeAutoScrollDeltaPx(0f, start, end, edge, minSpeed, maxSpeed, dt, true, true)
        assertTrue(upSlow < 0f && upFast < upSlow)

        // At top boundary -> zero
        assertEquals(
            0f,
            PlaylistReorderMath.computeAutoScrollDeltaPx(0f, start, end, edge, minSpeed, maxSpeed, dt, false, true),
            0.001f
        )

        // Near bottom edge -> positive scroll (scrolls downward)
        val downSlow = PlaylistReorderMath.computeAutoScrollDeltaPx(920f, start, end, edge, minSpeed, maxSpeed, dt, true, true)
        val downFast = PlaylistReorderMath.computeAutoScrollDeltaPx(1050f, start, end, edge, minSpeed, maxSpeed, dt, true, true)
        assertTrue(downSlow > 0f && downFast > downSlow)
        // Clamped at maxSpeed * dt even when dragged past viewport end
        assertEquals(maxSpeed * dt, downFast, 0.01f)

        // At bottom boundary -> zero
        assertEquals(
            0f,
            PlaylistReorderMath.computeAutoScrollDeltaPx(1000f, start, end, edge, minSpeed, maxSpeed, dt, true, false),
            0.001f
        )

        // Dropped frame dt clamped to 0.05s max
        val clamped = PlaylistReorderMath.computeAutoScrollDeltaPx(0f, start, end, edge, minSpeed, maxSpeed, 2.0f, true, true)
        assertEquals(-maxSpeed * 0.05f, clamped, 0.01f)
    }
}
