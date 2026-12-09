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

    private fun scroll() = AdaptiveSheetBodyScroll().apply {
        updateLayout(hitsCompactCap = true, imeOpen = false, expandRangePx = 200)
    }

    @Test fun `first upward drag grows the sheet live and the settle snaps to tall`() {
        val sheet = scroll()
        // The first upward drag is consumed by the sheet itself until it is tall.
        val up = Offset(0f, -60f)
        assertEquals(Offset(0f, -60f), sheet.onPreScroll(up, input))
        assertEquals(0.3f, sheet.progress, 0.001f)
        assertTrue(sheet.dragging)
        assertEquals(Offset(0f, -80f), sheet.onPreScroll(Offset(0f, -80f), input))
        assertEquals(0.7f, sheet.progress, 0.001f)
        assertFalse(sheet.expanded) // snap happens at settle
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, -500f)) }
        assertEquals(1f, sheet.progress, 0.001f)
        assertTrue(sheet.expanded)
    }

    @Test fun `once full height is reached, upward motion reaches the body`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        assertEquals(1f, sheet.progress, 0.001f)
        // At max height nothing is consumed for growth; the body receives the full delta.
        assertEquals(Offset.Zero, sheet.onPreScroll(Offset(0f, -60f), input))
        assertEquals(1f, sheet.progress, 0.001f)
    }

    @Test fun `small upward leftover settles back to compact magnetically`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -40f), input)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(0f, sheet.progress, 0.001f)
        assertFalse(sheet.expanded)
    }

    @Test fun `strong upward fling biases an almost-hidden gesture toward tall`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -20f), input)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, -1500f)) }
        assertEquals(1f, sheet.progress, 0.001f)
        assertTrue(sheet.expanded)
    }

    @Test fun `collapse shrinks an already expanded sheet live while dragging down`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(sheet.expanded)
        sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input)
        assertEquals(0.6f, sheet.progress, 0.001f)
        sheet.onPostScroll(Offset.Zero, Offset(0f, 120f), input)
        assertEquals(0f, sheet.progress, 0.001f)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(sheet.expanded)
    }

    @Test fun `keyboard and short content never grow the sheet`() {
        val keyboard = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = true, imeOpen = true, expandRangePx = 200, maxDragStepPx = 4000) }
        keyboard.onPreScroll(Offset(0f, -60f), input)
        assertEquals(0f, keyboard.progress, 0.001f)
        val shortContent = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = false, imeOpen = false, expandRangePx = 200, maxDragStepPx = 4000) }
        shortContent.onPreScroll(Offset(0f, -60f), input)
        assertEquals(0f, shortContent.progress, 0.001f)
    }

    @Test fun `programmatic scrolls never grow the sheet`() {
        val sheet = scroll()
        assertEquals(Offset.Zero, sheet.onPreScroll(Offset(0f, -800f), NestedScrollSource.SideEffect))
        sheet.onPostScroll(Offset.Zero, Offset(0f, -800f), NestedScrollSource.SideEffect)
        assertEquals(0f, sheet.progress, 0.001f)
        val mid = scroll()
        mid.onPreScroll(Offset(0f, -100f), input) // progress at 0.5
        assertEquals(0.5f, mid.progress, 0.001f)
        runTest { mid.onPostFling(Velocity.Zero, Velocity.Zero) } // magnetic settle at the midpoint
        assertEquals(1f, mid.progress, 0.001f)
        assertTrue(mid.expanded)
        val low = scroll()
        low.onPreScroll(Offset(0f, -80f), input) // progress at 0.4
        runTest { low.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(0f, low.progress, 0.001f)
        assertFalse(low.expanded)
        val down = Offset(0f, 40f)
        assertEquals(down, sheet.onPostScroll(Offset.Zero, down, input))
        runTest { assertEquals(Velocity.Zero, sheet.onPostFling(Velocity.Zero, Velocity(0f, -900f))) }
    }
}
