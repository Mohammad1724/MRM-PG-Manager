package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AdaptiveSheetBodyScrollTest {
    private val input = NestedScrollSource.UserInput

    @Test fun `expansion intent is applied only when the gesture settles`() {
        val scroll = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        scroll.updateLayout(hitsCompactCap = true, imeOpen = false)
        val up = Offset(0f, -40f)
        repeat(2) { scroll.onPreScroll(up, input) }
        assertFalse(scroll.expanded)
        assertFalse(scroll.pendingRise)
        runTest { scroll.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(scroll.expanded)
        assertTrue(scroll.pendingRise)
    }

    @Test fun `a mixed gesture never accumulates expansion intent`() {
        val scroll = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        scroll.updateLayout(hitsCompactCap = true, imeOpen = false)
        repeat(3) { scroll.onPreScroll(Offset(0f, -40f), input) }
        scroll.onPreScroll(Offset(0f, 10f), input)
        runTest { scroll.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(scroll.expanded)
        assertFalse(scroll.pendingRise)
    }

    @Test fun `collapse waits for gesture settle and needs a top remainder first`() {
        val scroll = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        scroll.updateLayout(hitsCompactCap = true, imeOpen = false)
        repeat(2) { scroll.onPreScroll(Offset(0f, -40f), input) }
        runTest { scroll.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(scroll.expanded)
        val topLeftover = Offset(0f, 40f)
        scroll.onPostScroll(Offset.Zero, topLeftover, input)
        assertTrue(scroll.expanded) // not applied mid-gesture
        scroll.onPostScroll(Offset.Zero, topLeftover, input)
        runTest { scroll.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(scroll.expanded)
        assertTrue(scroll.pendingRise)
    }

    @Test fun `keyboard, short content, and mixed downward-up gestures block expansion`() {
        val up = Offset(0f, -60f)
        val shortContent = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        shortContent.updateLayout(hitsCompactCap = false, imeOpen = false)
        repeat(2) { shortContent.onPreScroll(up, input) }
        runTest { shortContent.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(shortContent.expanded)
        val keyboard = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        keyboard.updateLayout(hitsCompactCap = true, imeOpen = true)
        repeat(2) { keyboard.onPreScroll(up, input) }
        runTest { keyboard.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(keyboard.expanded)
        // A gesture with any toward-the-top leftover cannot grow the sheet.
        val mixed = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        mixed.updateLayout(hitsCompactCap = true, imeOpen = false)
        repeat(2) { mixed.onPreScroll(up, input) }
        mixed.onPostScroll(Offset.Zero, Offset(0f, 40f), input)
        runTest { mixed.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(mixed.expanded)
    }

    @Test fun `toward-the-top leftovers are consumed so the sheet never drags closed from the body`() {
        val scroll = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        scroll.updateLayout(hitsCompactCap = true, imeOpen = false)
        val down = Offset(0f, 40f)
        assertEquals(down, scroll.onPostScroll(Offset.Zero, down, input))
        assertEquals(Offset.Zero, scroll.onPostScroll(Offset.Zero, Offset(0f, -40f), input))
        // Fling velocity is consumed too, so the sheet stays put.
        assertEquals(Velocity.Zero + Velocity(0f, 0f), scroll.onPostFling(Velocity.Zero, Velocity(0f, 0f)))
    }
}
