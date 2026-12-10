package com.mrm.pgmanager.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.Color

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
    fun `pill is the solid accent in both themes`() {
        // The app's own default: pill = chosen accent, no tint scheme,
        // no theme inversion.
        assertEquals(Color(0xFF2F6FED), navPillColor(Color(0xFF2F6FED)))
        assertEquals(Color(0xFFFACC15), navPillColor(Color(0xFFFACC15)))
    }

    @Test
    fun `pill content is white except on very light accents`() {
        // Saturated accents (blue, purple) keep white content, the
        // theme onPrimary rule (white at >= 3:1).
        assertEquals(Color.White, navPillContentColor(Color(0xFF2F6FED)))
        assertEquals(Color.White, navPillContentColor(Color(0xFF7C3AED)))
        // Gold is too light for white: warm dark content instead,
        // clearly darker than the pill.
        val goldContent = navPillContentColor(Color(0xFFFACC15))
        assertTrue(goldContent != Color.White)
        assertTrue(
            0.2126f * goldContent.red + 0.7152f * goldContent.green +
                0.0722f * goldContent.blue < 0.2f
        )
    }

    @Test
    fun `chip activation follows the pager fraction`() {
        assertEquals(1f, navChipActivation(2f, tab = 2), 0.001f)
        assertEquals(0.5f, navChipActivation(2.5f, tab = 2), 0.001f)
        assertEquals(0.5f, navChipActivation(2.5f, tab = 3), 0.001f)
        assertEquals(0f, navChipActivation(2f, tab = 3), 0.001f)
        assertEquals(0f, navChipActivation(0f, tab = 5), 0.001f)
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
