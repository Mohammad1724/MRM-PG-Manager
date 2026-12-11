package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The accent pill is draw-only (no semantics), so its physical geometry
 * is reported through the onPillGeometry seam and compared against the
 * active chip's real bounds. Regression: LazyListItemInfo.offset is
 * logical (from the start edge), and drawing it as a physical x mirrored
 * the pill onto the wrong chip in Persian/RTL.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FloatingNavRtlTest {
    @get:Rule val rule = createComposeRule()

    private fun assertPillOnActiveChip(direction: LayoutDirection, selectedTab: Int) {
        var pillX = Float.NaN
        var pillWidth = Float.NaN
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.width(360.dp)) {
                    MrmFloatingNav(
                        selectedTab = selectedTab,
                        visible = true,
                        onSelect = {},
                        onPillGeometry = { x, width -> pillX = x; pillWidth = width }
                    )
                }
            }
        }
        rule.waitForIdle()
        // Geometry is reported from layout callbacks; give them a bounded
        // window to land before asserting (assertion itself unchanged).
        rule.waitUntil(5_000) { pillWidth > 0f }
        rule.onNodeWithTag("nav_capsule").assertIsDisplayed()
        val capsule = rule.onNodeWithTag("nav_capsule").fetchSemanticsNode().boundsInRoot
        val chip = rule.onNodeWithTag("nav_chip_$selectedTab").fetchSemanticsNode().boundsInRoot
        assertTrue("pill geometry was reported", pillWidth > 0f)
        // Pill x is relative to the capsule; compare centres in root space.
        assertEquals(
            chip.center.x,
            capsule.left + pillX + pillWidth / 2f,
            1.5f
        )
        assertEquals(chip.width, pillWidth, 1.5f)
    }

    @Test fun `pill sits on the active chip in RTL`() {
        assertPillOnActiveChip(LayoutDirection.Rtl, TAB_USERS)
    }

    @Test fun `pill sits on the active chip in LTR`() {
        assertPillOnActiveChip(LayoutDirection.Ltr, TAB_USERS)
    }
}
