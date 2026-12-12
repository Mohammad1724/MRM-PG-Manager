package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pill interpolation over measured physical rects (RTL order included). */
class SlidingPillTest {

    // RTL physical layout: index 0 sits at the right, index 1 to its left.
    private val rtlRects = mapOf(
        0 to Rect(left = 200f, top = 4f, right = 300f, bottom = 44f),
        1 to Rect(left = 120f, top = 4f, right = 196f, bottom = 44f),
        2 to Rect(left = 4f, top = 52f, right = 116f, bottom = 92f)
    )

    @Test fun `settled fraction lands exactly on the measured item`() {
        assertEquals(rtlRects[0], slidingPillRect(0f, rtlRects))
        assertEquals(rtlRects[1], slidingPillRect(1f, rtlRects))
    }

    @Test fun `mid-travel fraction interpolates position and size`() {
        val rect = slidingPillRect(0.5f, rtlRects)!!
        assertEquals(160f, rect.left, 0.001f)
        assertEquals(248f, rect.right, 0.001f)
        assertEquals(4f, rect.top, 0.001f)
    }

    @Test fun `wrapped row interpolates vertically too`() {
        val rect = slidingPillRect(1.5f, rtlRects)!!
        assertEquals(28f, rect.top, 0.001f)
        assertEquals(68f, rect.bottom, 0.001f)
    }

    @Test fun `fraction clamps to measured items and empty is null`() {
        assertEquals(rtlRects[2], slidingPillRect(9f, rtlRects))
        assertEquals(rtlRects[0], slidingPillRect(-3f, rtlRects))
        assertNull(slidingPillRect(0f, emptyMap()))
    }

    @Test fun `unmeasured neighbour falls back to the measured one`() {
        val sparse = mapOf(1 to rtlRects.getValue(1))
        assertEquals(rtlRects[1], slidingPillRect(0.25f, sparse))
    }
}
