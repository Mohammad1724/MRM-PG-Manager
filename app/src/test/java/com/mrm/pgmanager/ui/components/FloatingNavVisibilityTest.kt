package com.mrm.pgmanager.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingNavVisibilityTest {

    // Thresholds in px, as MainActivity converts 56dp / 24dp.
    private fun tracker() = FloatingNavScrollTracker(
        hideThresholdPx = 56f,
        showThresholdPx = 24f
    )

    @Test
    fun `small touches never hide the nav`() {
        val tracker = tracker()
        // A few tiny upward deltas, well under the hide distance.
        repeat(5) { assertTrue(tracker.onScroll(-4f)) }
        assertTrue(tracker.visible)
    }

    @Test
    fun `sustained upward scroll hides after the hide distance`() {
        val tracker = tracker()
        assertTrue(tracker.onScroll(-20f))
        assertTrue(tracker.onScroll(-20f))
        assertFalse(tracker.onScroll(-20f)) // 60 >= 56 accumulated
        assertFalse(tracker.visible)
    }

    @Test
    fun `direction reversal resets accumulated travel`() {
        val tracker = tracker()
        assertTrue(tracker.onScroll(-50f)) // almost hidden
        assertTrue(tracker.onScroll(10f)) // reversal forgets the 50
        assertTrue(tracker.onScroll(-50f)) // starts over, still not hidden
        assertTrue(tracker.visible)
    }

    @Test
    fun `jitter back and forth never hides or flickers`() {
        val tracker = tracker()
        repeat(20) {
            assertTrue(tracker.onScroll(-8f))
            assertTrue(tracker.onScroll(8f))
        }
        assertTrue(tracker.visible)
    }

    @Test
    fun `shorter reverse travel shows the nav again`() {
        val tracker = tracker()
        assertFalse(tracker.onScroll(-80f))
        assertFalse(tracker.onScroll(10f))
        assertFalse(tracker.onScroll(10f))
        assertTrue(tracker.onScroll(10f)) // 30 >= 24 accumulated back
        assertTrue(tracker.visible)
    }

    @Test
    fun `reaching the top forces the nav visible`() {
        val tracker = tracker()
        assertFalse(tracker.onScroll(-80f))
        assertTrue(tracker.onScroll(0f, atTop = true))
        assertTrue(tracker.visible)
    }

    @Test
    fun `force show resets travel so the next small touch does not hide`() {
        val tracker = tracker()
        assertTrue(tracker.onScroll(-50f))
        tracker.forceShow()
        assertTrue(tracker.onScroll(-50f))
        assertTrue(tracker.visible)
    }

    @Test
    fun `droplet stretch is zero at rest and clamps at speed`() {
        assertEquals(0f, dropletStretch(0f, reduceMotion = false), 0.001f)
        assertEquals(0.16f, dropletStretch(2f, reduceMotion = false), 0.001f)
        assertEquals(0.16f, dropletStretch(-2f, reduceMotion = false), 0.001f)
        assertEquals(0.22f, dropletStretch(9f, reduceMotion = false), 0.001f)
        assertEquals(0f, dropletStretch(9f, reduceMotion = true), 0.001f)
    }

    @Test
    fun `droplet squash preserves volume-ish and wobble inverts`() {
        assertEquals(1f, dropletScaleY(0f, 0f, reduceMotion = false), 0.001f)
        val stretched = dropletScaleY(0.22f, 0f, reduceMotion = false)
        assertTrue(stretched < 1f && stretched > 0.8f)
        // Wobble elongation squashes height; contraction raises it.
        assertTrue(
            dropletScaleY(0f, 0.15f, reduceMotion = false) <
                dropletScaleY(0f, -0.15f, reduceMotion = false)
        )
        assertEquals(1.22f, dropletScaleX(0.22f, 0f, reduceMotion = false), 0.001f)
        assertEquals(1f, dropletScaleX(0.22f, 0.2f, reduceMotion = true), 0.001f)
        assertEquals(1f, dropletScaleY(0.22f, 0.2f, reduceMotion = true), 0.001f)
    }

    @Test
    fun `highlight shift follows direction and clamps`() {
        assertEquals(0f, dropletHighlightShift(0f, reduceMotion = false), 0.001f)
        assertTrue(dropletHighlightShift(2f, reduceMotion = false) > 0f)
        assertTrue(dropletHighlightShift(-2f, reduceMotion = false) < 0f)
        assertEquals(0.14f, dropletHighlightShift(20f, reduceMotion = false), 0.001f)
        assertEquals(-0.14f, dropletHighlightShift(-20f, reduceMotion = false), 0.001f)
        assertEquals(0f, dropletHighlightShift(20f, reduceMotion = true), 0.001f)
    }

    @Test
    fun `settle seeds from peak stretch only after travel`() {
        assertEquals(0f, dropletSettleInitial(0f, reduceMotion = false), 0.001f)
        assertEquals(0.09f, dropletSettleInitial(0.20f, reduceMotion = false), 0.001f)
        assertEquals(0.099f, dropletSettleInitial(0.22f, reduceMotion = false), 0.001f)
        assertEquals(0f, dropletSettleInitial(0.22f, reduceMotion = true), 0.001f)
        assertTrue(dropletShouldSettle(2.0f, wasMoving = true))
        assertTrue(dropletShouldSettle(1.99f, wasMoving = true))
        assertFalse(dropletShouldSettle(1.5f, wasMoving = true))
        assertFalse(dropletShouldSettle(2.0f, wasMoving = false))
    }

    @Test
    fun `indicator interpolates between neighbouring chips`() {
        val offsets = mapOf(0 to 10f, 1 to 70f, 2 to 190f)
        val widths = mapOf(0 to 56f, 1 to 116f, 2 to 56f)
        val mid = floatingNavIndicator(0.5f, offsets, widths)
        assertEquals(40f, mid!!.first, 0.001f)
        assertEquals(86f, mid.second, 0.001f)
        val settled = floatingNavIndicator(1f, offsets, widths)
        assertEquals(70f, settled!!.first, 0.001f)
        assertEquals(116f, settled.second, 0.001f)
    }

    @Test
    fun `indicator clamps fraction and tolerates missing chips`() {
        val offsets = mapOf(2 to 100f, 3 to 160f)
        val widths = mapOf(2 to 56f, 3 to 56f)
        // Fraction below the measured range clamps to the first chip.
        assertEquals(100f, floatingNavIndicator(0f, offsets, widths)!!.first, 0.001f)
        assertEquals(160f, floatingNavIndicator(9f, offsets, widths)!!.first, 0.001f)
        // Nothing measured: caller keeps the last position.
        assertEquals(null, floatingNavIndicator(1f, emptyMap(), emptyMap()))
    }

    @Test
    fun `zero deltas change nothing`() {
        val tracker = tracker()
        assertTrue(tracker.onScroll(0f))
        assertFalse(tracker.onScroll(-80f))
        assertFalse(tracker.onScroll(0f))
    }
}
