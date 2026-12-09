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

    private fun scroll() = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = true, imeOpen = false, expandRangePx = 200) }

    @Test fun `child leftover grows the sheet live while dragging and settles tall`() {
        val sheet = scroll()
        val up = Offset(0f, -60f)
        sheet.onPostScroll(Offset.Zero, up, input)
        assertEquals(0.3f, sheet.progress, 0.001f)
        assertTrue(sheet.dragging)
        sheet.onPostScroll(Offset.Zero, Offset(0f, -80f), input)
        assertEquals(0.7f, sheet.progress, 0.001f)
        assertFalse(sheet.expanded) // snapping happens at settle
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(1f, sheet.progress, 0.001f)
        assertTrue(sheet.expanded)
        assertFalse(sheet.dragging)
    }

    @Test fun `small upward leftover shrinks back to compact on release`() {
        val sheet = scroll()
        sheet.onPostScroll(Offset.Zero, Offset(0f, -40f), input)
        assertEquals(0.2f, sheet.progress, 0.001f)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(0f, sheet.progress, 0.001f)
        assertFalse(sheet.expanded)
    }

    @Test fun `collapse shrinks an already expanded sheet live while dragging down`() {
        val sheet = scroll()
        sheet.onPostScroll(Offset.Zero, Offset(0f, -400f), input)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(sheet.expanded)
        sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input)
        assertEquals(0.6f, sheet.progress, 0.001f)
        assertTrue(sheet.expanded)
        sheet.onPostScroll(Offset.Zero, Offset(0f, 200f), input)
        assertEquals(0f, sheet.progress, 0.001f)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertFalse(sheet.expanded)
    }

    @Test fun `keyboard and short content never grow the sheet`() {
        val keyboard = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = true, imeOpen = true, expandRangePx = 200) }
        keyboard.onPostScroll(Offset.Zero, Offset(0f, -60f), input)
        assertEquals(0f, keyboard.progress, 0.001f)
        val shortContent = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = false, imeOpen = false, expandRangePx = 200) }
        shortContent.onPostScroll(Offset.Zero, Offset(0f, -60f), input)
        assertEquals(0f, shortContent.progress, 0.001f)
    }

    @Test fun `toward-the-top leftovers never reach Material and consume the fling velocity`() {
        val sheet = scroll()
        val down = Offset(0f, 40f)
        assertEquals(down, sheet.onPostScroll(Offset.Zero, down, input))
        assertEquals(Offset.Zero, sheet.onPostScroll(Offset.Zero, Offset(0f, -60f), input))
        runTest { assertEquals(Velocity.Zero, sheet.onPostFling(Velocity.Zero, Velocity.Zero)) }
    }
}
