package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveSheetBodyScrollTest {
    @Test fun `only leftover downward input can shrink an expanded sheet`() {
        val scroll = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        scroll.updateLayout(hitsCompactCap = true, imeOpen = false)
        val up = Offset(0f, -40f)
        val down = Offset(0f, 40f)
        val input = NestedScrollSource.UserInput
        assertEquals(up, scroll.onPreScroll(up, input))
        assertTrue(scroll.expanded)
        assertEquals(Offset.Zero, scroll.onPreScroll(up, input))
        assertEquals(Offset.Zero, scroll.onPostScroll(down, Offset.Zero, input))
        assertTrue(scroll.expanded)
        assertEquals(down, scroll.onPostScroll(Offset.Zero, down, NestedScrollSource.SideEffect))
        assertTrue(scroll.expanded)
        assertEquals(down, scroll.onPostScroll(Offset.Zero, down, input))
        assertFalse(scroll.expanded)
        assertEquals(down, scroll.onPostScroll(Offset.Zero, down, input))
    }

    @Test fun `short content and keyboard do not trigger expansion`() {
        val scroll = AdaptiveSheetBodyScroll(resizeThreshold = 32f)
        val up = Offset(0f, -60f)
        scroll.updateLayout(hitsCompactCap = false, imeOpen = false)
        assertEquals(Offset.Zero, scroll.onPreScroll(up, NestedScrollSource.UserInput))
        scroll.updateLayout(hitsCompactCap = true, imeOpen = true)
        assertEquals(Offset.Zero, scroll.onPreScroll(up, NestedScrollSource.UserInput))
        assertFalse(scroll.expanded)
    }
}
