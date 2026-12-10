package com.mrm.pgmanager.ui.components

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
    fun `zero deltas change nothing`() {
        val tracker = tracker()
        assertTrue(tracker.onScroll(0f))
        assertFalse(tracker.onScroll(-80f))
        assertFalse(tracker.onScroll(0f))
    }
}
