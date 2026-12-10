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
    fun `dark pill is near-white with a subtle accent tint`() {
        val accent = Color(0xFF2F6FED)
        val pill = navPillColor(accent, isDark = true)
        // Near-white with a whisper of accent. Compose colour lerp works
        // in a different colour space and quantises channels, so assert
        // ranges and tint direction, never exact lerped channels.
        assertTrue(pill.red > 0.85f && pill.green > 0.85f && pill.blue > 0.85f)
        assertTrue(0.2126f * pill.red + 0.7152f * pill.green + 0.0722f * pill.blue > 0.85f)
        // Tinted toward the blue accent: blue stays highest, red is
        // pulled down from white the most.
        assertTrue(pill.blue >= pill.green && pill.green >= pill.red)
        assertTrue(pill.red < 0.95f)
        // A different accent only whispers: pills stay close to white.
        val yellowPill = navPillColor(Color(0xFFFACC15), isDark = true)
        assertTrue(yellowPill.red > 0.95f && yellowPill.blue > 0.85f)
    }

    @Test
    fun `light pill is deep navy with a subtle accent tint`() {
        val accent = Color(0xFF2F6FED)
        val pill = navPillColor(accent, isDark = false)
        val navy = Color(0xFF0D1526)
        // Deep navy, still dark enough for white content. Ranges and
        // tint direction only — exact lerped channels are not stable
        // across Compose colour-space conversion and quantisation.
        assertTrue(pill.red < 0.35f && pill.green < 0.35f && pill.blue < 0.35f)
        assertTrue(0.2126f * pill.red + 0.7152f * pill.green + 0.0722f * pill.blue < 0.2f)
        // Moved from navy toward the blue accent, without reaching it.
        assertTrue(pill.red > navy.red && pill.green > navy.green && pill.blue > navy.blue)
        assertTrue(pill.red < accent.red && pill.green < accent.green && pill.blue < accent.blue)
        assertTrue(pill.blue > pill.green && pill.green > pill.red)
    }

    @Test
    fun `pill content colour inverts with theme`() {
        assertEquals(Color(0xFF0D1526), navPillContentColor(isDark = true))
        assertEquals(Color.White, navPillContentColor(isDark = false))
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
    fun `chip tint crossfades between muted and pill content`() {
        val muted = Color(0xFF9FB0CC)
        val content = Color(0xFF0D1526)
        assertEquals(muted, navChipTint(muted, content, 0f))
        assertEquals(content, navChipTint(muted, content, 1f))
        val mid = navChipTint(muted, content, 0.5f)
        // Colour-space lerp + channel quantisation shifts the midpoint
        // a few 1/255 steps from the naive channel average.
        assertEquals((muted.red + content.red) / 2f, mid.red, 0.03f)
        // Out-of-range activation clamps instead of overshooting.
        assertEquals(content, navChipTint(muted, content, 2f))
        assertEquals(muted, navChipTint(muted, content, -1f))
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
