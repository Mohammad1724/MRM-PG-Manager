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
        val keyboard = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = true, imeOpen = true, expandRangePx = 200) }
        keyboard.onPreScroll(Offset(0f, -60f), input)
        assertEquals(0f, keyboard.progress, 0.001f)
        val shortContent = AdaptiveSheetBodyScroll().apply { updateLayout(hitsCompactCap = false, imeOpen = false, expandRangePx = 200) }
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
        // At compact the downward remainder hard-stops: unconsumed, no
        // sheet gesture, no dip below the detent (no dismiss travel).
        val down = Offset(0f, 40f)
        assertEquals(Offset.Zero, sheet.onPostScroll(Offset.Zero, down, input))
        assertEquals(0f, sheet.progress, 0.001f)
        assertFalse(sheet.dragging)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(0f, sheet.progress, 0.001f)
        runTest { assertEquals(Velocity.Zero, sheet.onPostFling(Velocity.Zero, Velocity(0f, -900f))) }
    }

    @Test fun `direction reversal regrows within the same gesture`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(sheet.expanded)
        // Drag down: sheet shrinks. Reverse up without lifting (no settle in
        // between): the sheet must grow again, not lock at the shrunk height.
        sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input)
        assertEquals(0.6f, sheet.progress, 0.001f)
        assertEquals(Offset(0f, -40f), sheet.onPreScroll(Offset(0f, -40f), input))
        assertEquals(0.8f, sheet.progress, 0.001f)
        // Shrinking past compact mid-gesture hard-stops at the detent:
        // only the 160px of shrink is consumed, the excess is not, and
        // progress never dips below 0. Reversing regrows from compact.
        assertEquals(
            Offset(0f, 160f),
            sheet.onPostScroll(Offset.Zero, Offset(0f, 200f), input)
        )
        assertEquals(0f, sheet.progress, 0.001f)
        assertEquals(Offset(0f, -100f), sheet.onPreScroll(Offset(0f, -100f), input))
        assertEquals(0.5f, sheet.progress, 0.001f)
    }

    @Test fun `consumption is clamp-aware in both directions`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -20f), input) // progress 0.1, 20px of shrink left
        // Only the 20px to compact is consumed; the excess hard-stops
        // unconsumed and progress never dips below the detent.
        assertEquals(Offset(0f, 20f), sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input))
        assertEquals(0f, sheet.progress, 0.001f)
        // Reversing grows from compact; leftover past tall stays the body's.
        sheet.onPreScroll(Offset(0f, -180f), input)
        assertEquals(0.9f, sheet.progress, 0.001f)
        assertEquals(-20f, sheet.onPostScroll(Offset.Zero, Offset(0f, -80f), input).y, 0.01f)
        assertEquals(1f, sheet.progress, 0.001f)
    }

    @Test fun `leftover at body end hard-stops at tall without bounce`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(1f, sheet.progress, 0.001f)
        // Body exhausted at its end while already tall: the leftover is NOT
        // consumed and progress never exceeds 1, so the window top does not
        // move up and spring back; the body's own edge effect absorbs it.
        // The sheet also stays out of the gesture entirely.
        assertEquals(Offset.Zero, sheet.onPostScroll(Offset.Zero, Offset(0f, -400f), input))
        assertEquals(1f, sheet.progress, 0.001f)
        assertFalse(sheet.dragging)
        // The end fling therefore cannot settle-spring the sheet either.
        var settleCalls = 0
        sheet.onSettle = { _, _, _ -> settleCalls++ }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, -2000f)) }
        assertEquals(0, settleCalls)
        assertEquals(1f, sheet.progress, 0.001f)
        assertTrue(sheet.expanded)
        // Below tall, body-end leftover still grows the sheet — but only
        // up to tall; the excess stays unconsumed.
        val rising = scroll()
        rising.onPreScroll(Offset(0f, -100f), input) // progress 0.5
        assertEquals(
            Offset(0f, -100f),
            rising.onPostScroll(Offset.Zero, Offset(0f, -400f), input)
        )
        assertEquals(1f, rising.progress, 0.001f)
    }

    @Test fun `frame drag up hard-stops at tall`() {
        val sheet = scroll()
        sheet.growFromHandle(400f) // more than the whole expand range
        assertEquals(1f, sheet.progress, 0.001f)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(sheet.expanded)
        // Already tall: further upward frame drag moves nothing and does
        // not even start a sheet gesture.
        sheet.growFromHandle(200f)
        assertEquals(1f, sheet.progress, 0.001f)
        assertFalse(sheet.dragging)
    }

    @Test fun `settle velocity cannot carry the sheet past its detent`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -180f), input) // progress 0.9
        var release = -1f
        var target = -1f
        var velocity = -1f
        sheet.onSettle = { r, t, v -> release = r; target = t; velocity = v }
        // Hard upward fling: raw velocity would be 10 progress/s, enough
        // for the critically-damped spring to overshoot past tall and
        // bounce back. It is clamped to omega * distance (sqrt(480)*0.1).
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, -2000f)) }
        assertEquals(0.9f, release, 0.001f)
        assertEquals(1f, target, 0.001f)
        assertEquals(2.19f, velocity, 0.01f)
        // Released exactly at tall with upward velocity: no initial
        // velocity at all, so the window cannot rise past the detent.
        val tall = scroll()
        repeat(2) { tall.onPreScroll(Offset(0f, -250f), input) }
        tall.onPostScroll(Offset.Zero, Offset(0f, 20f), input) // joins gesture, 0.9
        tall.onPreScroll(Offset(0f, -20f), input) // back to exactly tall
        assertEquals(1f, tall.progress, 0.001f)
        var tallVelocity = -1f
        tall.onSettle = { _, _, v -> tallVelocity = v }
        runTest { tall.onPostFling(Velocity.Zero, Velocity(0f, -2000f)) }
        assertEquals(0f, tallVelocity, 0.001f)
        assertEquals(1f, tall.progress, 0.001f)
    }

    @Test fun `projection chooses the detent the throw lands on`() {
        // Released below the midpoint but thrown upward: lands tall, where
        // nearest-detent would have snapped back to compact.
        val thrownUp = scroll()
        thrownUp.onPreScroll(Offset(0f, -70f), input) // progress 0.35
        runTest { thrownUp.onPostFling(Velocity.Zero, Velocity(0f, -400f)) }
        assertEquals(1f, thrownUp.progress, 0.001f)
        // Released above the midpoint but thrown downward: lands compact.
        val thrownDown = scroll()
        repeat(2) { thrownDown.onPreScroll(Offset(0f, -250f), input) }
        runTest { thrownDown.onPostFling(Velocity.Zero, Velocity.Zero) }
        thrownDown.onPostScroll(Offset.Zero, Offset(0f, 70f), input) // progress 0.65
        runTest { thrownDown.onPostFling(Velocity.Zero, Velocity(0f, 400f)) }
        assertEquals(0f, thrownDown.progress, 0.001f)
        // Slow release still lands on the nearest detent.
        val slow = scroll()
        slow.onPreScroll(Offset(0f, -70f), input) // progress 0.35
        runTest { slow.onPostFling(Velocity.Zero, Velocity(0f, -50f)) }
        assertEquals(0f, slow.progress, 0.001f)
    }

    @Test fun `downward fling without sheet movement never collapses the sheet`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(1f, sheet.progress, 0.001f)
        // Body flung down mid-content: the sheet never joined this gesture.
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, 2000f)) }
        assertEquals(1f, sheet.progress, 0.001f)
        assertTrue(sheet.expanded)
    }

    @Test fun `downward fling near tall lands on the nearest detent, not compact`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        sheet.onPostScroll(Offset.Zero, Offset(0f, 20f), input) // progress 0.9
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, 2000f)) }
        assertEquals(1f, sheet.progress, 0.001f)
        // But a real downward drag plus fling still collapses.
        sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input) // progress 0.6
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, 2000f)) }
        assertEquals(0f, sheet.progress, 0.001f)
    }

    @Test fun `touch that scrolls body to top does not shrink the sheet`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(sheet.expanded)
        // Same touch: body consumes 120px scrolling to its top, then 80px of
        // leftover arrives. The sheet must keep its height; the leftover is
        // reported unconsumed so the body's overscroll can show the top.
        assertEquals(
            Offset.Zero,
            sheet.onPostScroll(Offset(0f, 120f), Offset(0f, 80f), input)
        )
        assertEquals(1f, sheet.progress, 0.001f)
        assertFalse(sheet.dragging)
        // Still the same touch: further leftover still does not shrink.
        assertEquals(
            Offset.Zero,
            sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input)
        )
        assertEquals(1f, sheet.progress, 0.001f)
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, 900f)) }
        assertEquals(1f, sheet.progress, 0.001f)
        // Next touch starts with the body already at its top: shrink works.
        assertEquals(Offset(0f, 80f), sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input))
        assertEquals(0.6f, sheet.progress, 0.001f)
    }

    @Test fun `cancelled scrolled-to-top touch clears the shrink block`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        sheet.onPostScroll(Offset(0f, 120f), Offset(0f, 80f), input)
        assertEquals(1f, sheet.progress, 0.001f)
        // Pointer observer path: gesture cancelled, no post-fling. Idle end
        // clears the block so the next touch can shrink.
        sheet.endGestureIfIdle(sheet.scrollActivityCount())
        assertEquals(Offset(0f, 80f), sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input))
        assertEquals(0.6f, sheet.progress, 0.001f)
    }

    @Test fun `rapid next touch shrinks without waiting for the idle reset`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertTrue(sheet.expanded)
        // Touch 1 scrolls the body to its top: blocked from shrinking, and
        // ends without a post-fling (slow lift / cancelled), so only the
        // delayed idle reset would clear the block.
        sheet.onPostScroll(Offset(0f, 120f), Offset(0f, 80f), input)
        assertEquals(1f, sheet.progress, 0.001f)
        val activityAtUp = sheet.scrollActivityCount()
        // Touch 2 lands immediately, before the 80ms idle reset fires: the
        // pointer observer reports the fresh down, which clears the block
        // even though the pending idle reset will now be skipped as stale.
        sheet.onNewTouchDown()
        assertEquals(Offset(0f, 80f), sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input))
        assertEquals(0.6f, sheet.progress, 0.001f)
        // The stale idle reset must not disturb the new touch either.
        sheet.endGestureIfIdle(activityAtUp)
        assertEquals(0.6f, sheet.progress, 0.001f)
        assertTrue(sheet.dragging)
    }

    @Test fun `idle end never clears a newer touch state`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        val staleActivity = sheet.scrollActivityCount()
        // A new touch scrolls the body to its top after the observer fired.
        sheet.onPostScroll(Offset(0f, 120f), Offset(0f, 80f), input)
        sheet.endGestureIfIdle(staleActivity)
        // The new touch is still blocked from shrinking.
        assertEquals(
            Offset.Zero,
            sheet.onPostScroll(Offset.Zero, Offset(0f, 80f), input)
        )
        assertEquals(1f, sheet.progress, 0.001f)
    }

    @Test fun `cancelled gesture settles instead of freezing mid-detent`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -60f), input) // progress 0.3
        assertTrue(sheet.dragging)
        sheet.settle() // what the pointer observer calls on up/cancel
        assertFalse(sheet.dragging)
        assertEquals(0f, sheet.progress, 0.001f)
    }

    @Test fun `upward drag during settle animation still grows sheet before body`() {
        val sheet = scroll()
        repeat(2) { sheet.onPreScroll(Offset(0f, -250f), input) }
        runTest { sheet.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(1f, sheet.progress, 0.001f) // settle target already tall
        // …but the animated height is still travelling at 60%: an upward
        // drag now must keep growing the window, not scroll the page.
        sheet.expansionValue = { 0.6f }
        // Component-wise with delta: consumed px derive from float progress
        // (0.8f is not exact), so exact Offset equality fails on ~1e-5 px.
        val consumed = sheet.onPreScroll(Offset(0f, -40f), input)
        assertEquals(0f, consumed.x, 0.5f)
        assertEquals(-40f, consumed.y, 0.5f) // full delta grows the sheet
        assertEquals(0.8f, sheet.progress, 0.001f)
        // Leftover beyond tall is the body's, as before.
        val toTall = sheet.onPreScroll(Offset(0f, -100f), input)
        assertEquals(0f, toTall.x, 0.5f)
        assertEquals(-40f, toTall.y, 0.5f) // only the rise to tall is taken
        assertEquals(1f, sheet.progress, 0.001f)
    }

    @Test fun `upward fling expands sheet before body may fling`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -70f), input) // progress 0.35
        // The fling velocity is consumed by the sheet settle; the body
        // receives none of it, so the page cannot scroll mid-expansion.
        runTest {
            assertEquals(
                Velocity(0f, -400f),
                sheet.onPreFling(Velocity(0f, -400f))
            )
        }
        assertEquals(1f, sheet.progress, 0.001f)
        // Once tall, upward flings belong to the body again.
        runTest {
            assertEquals(Velocity.Zero, sheet.onPreFling(Velocity(0f, -400f)))
        }
        // Short content never expands, so its body flings normally.
        val shortContent = AdaptiveSheetBodyScroll().apply {
            updateLayout(hitsCompactCap = false, imeOpen = false, expandRangePx = 200)
        }
        runTest {
            assertEquals(
                Velocity.Zero,
                shortContent.onPreFling(Velocity(0f, -400f))
            )
        }
    }

    @Test fun `growth latch keeps consuming when cap passes content height`() {
        val sheet = scroll()
        sheet.onPreScroll(Offset(0f, -100f), input) // progress 0.5, growing
        // Cap rose past the form's natural height: measured body no longer
        // fills it. The rest of the upward travel must still grow the
        // window first instead of leaking into body scrolling.
        sheet.updateLayout(hitsCompactCap = false, imeOpen = false, expandRangePx = 200)
        assertEquals(Offset(0f, -100f), sheet.onPreScroll(Offset(0f, -100f), input))
        assertEquals(1f, sheet.progress, 0.001f)
    }

    @Test fun `leftover at body top hard-stops at compact without dismiss travel`() {
        val sheet = scroll()
        var settleCalls = 0
        sheet.onSettle = { _, _, _ -> settleCalls++ }
        // Already compact, body at its top, user keeps scrolling down:
        // leftover is NOT consumed, progress stays 0, and the sheet never
        // joins the gesture — so no dismiss animation can appear. Only
        // the top-frame drag may show dismiss travel.
        assertEquals(Offset.Zero, sheet.onPostScroll(Offset.Zero, Offset(0f, 400f), input))
        assertEquals(0f, sheet.progress, 0.001f)
        assertFalse(sheet.dragging)
        // The downward end fling cannot settle-dip it below compact either.
        runTest { sheet.onPostFling(Velocity.Zero, Velocity(0f, 2000f)) }
        assertEquals(0, settleCalls)
        assertEquals(0f, sheet.progress, 0.001f)
        // Shrinking tall -> compact in one touch: excess past compact is
        // unconsumed, and a hard downward fling released exactly at
        // compact settles with zero initial velocity (no dip).
        val shrinking = scroll()
        repeat(2) { shrinking.onPreScroll(Offset(0f, -250f), input) }
        runTest { shrinking.onPostFling(Velocity.Zero, Velocity.Zero) }
        assertEquals(
            Offset(0f, 200f),
            shrinking.onPostScroll(Offset.Zero, Offset(0f, 400f), input)
        )
        assertEquals(0f, shrinking.progress, 0.001f)
        var release = -1f
        var velocity = -1f
        shrinking.onSettle = { r, _, v -> release = r; velocity = v }
        runTest { shrinking.onPostFling(Velocity.Zero, Velocity(0f, 2000f)) }
        assertEquals(0f, release, 0.001f)
        assertEquals(0f, velocity, 0.001f)
        assertEquals(0f, shrinking.progress, 0.001f)
    }
}
