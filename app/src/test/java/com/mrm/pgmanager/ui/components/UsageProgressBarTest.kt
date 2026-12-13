package com.mrm.pgmanager.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fill-in contract for usage bars: first appearance of a row animates
 * from zero, scroll recycling / recomposition of the same identity
 * does not replay, and reduce motion is instant without consuming
 * the first-appearance claim. The intro decision is per appearance:
 * turning reduce motion off while a row stays composed does not
 * fill in place; the fill happens on its next appearance.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsageProgressBarTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        MotionPrefs.reduceMotion = false
        UsageProgressIntroRegistry.clearForTest()
        rule.mainClock.autoAdvance = false
    }

    @After fun tearDown() {
        MotionPrefs.reduceMotion = false
        UsageProgressIntroRegistry.clearForTest()
    }

    @Test fun `intro claim is granted once per identity`() {
        assertTrue(UsageProgressIntroRegistry.claim("user:1:a"))
        assertFalse(UsageProgressIntroRegistry.claim("user:1:a"))
        assertTrue(UsageProgressIntroRegistry.claim("user:2:b"))
    }

    @Test fun `first appearance fills from zero and recycling does not replay`() {
        var show by mutableStateOf(true)
        var observed = -1f
        rule.setContent {
            if (show) {
                val animated = rememberAnimatedUsageFraction(0.62f, "user:7:test")
                val current = animated.value
                SideEffect { observed = current }
            }
        }
        rule.runOnIdle { }
        assertEquals(0f, observed, 0.001f)

        rule.mainClock.advanceTimeBy(350)
        rule.runOnIdle { }
        assertTrue("mid-fill should be between 0 and target, was $observed", observed > 0f && observed < 0.62f)

        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle { }
        assertEquals(0.62f, observed, 0.001f)

        // Scroll away and back: same identity starts at the value.
        rule.runOnIdle { show = false }
        rule.mainClock.advanceTimeByFrame()
        rule.runOnIdle { observed = -1f }
        rule.runOnIdle { show = true }
        rule.mainClock.advanceTimeByFrame()
        assertEquals(0.62f, observed, 0.001f)
    }

    @Test fun `reduce motion is instant and keeps the claim for later`() {
        MotionPrefs.reduceMotion = true
        var show by mutableStateOf(true)
        var observed = -1f
        rule.setContent {
            if (show) {
                val animated = rememberAnimatedUsageFraction(0.5f, "user:9:test")
                val current = animated.value
                SideEffect { observed = current }
            }
        }
        rule.runOnIdle { }
        assertEquals(0.5f, observed, 0.001f)
        assertFalse(
            "reduce motion must not consume the intro claim",
            UsageProgressIntroRegistry.isClaimed("user:9:test")
        )

        // Turning reduce motion off later still gets the fill-in.
        // State writes must go through runOnIdle so the snapshot
        // apply and recomposition are ordered before the frame
        // advance; writing from the test thread directly leaves
        // the toggles pending while the paused clock advances,
        // so the row never actually leaves composition.
        rule.runOnIdle {
            MotionPrefs.reduceMotion = false
            show = false
        }
        // Paused clock: force real disposal before re-entry, otherwise
        // the retained composition keeps its per-appearance decision.
        rule.mainClock.autoAdvance = true
        rule.runOnIdle { }
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { observed = -1f }
        rule.runOnIdle { show = true }
        rule.mainClock.advanceTimeByFrame()
        rule.runOnIdle { }
        assertTrue(
            "later fill should start from zero, was $observed",
            observed >= 0f && observed < 0.05f
        )
        assertTrue(
            "later fill must consume the intro claim",
            UsageProgressIntroRegistry.isClaimed("user:9:test")
        )

        rule.mainClock.advanceTimeBy(850)
        rule.runOnIdle { }
        assertEquals(0.5f, observed, 0.001f)
    }

    @Test fun `turning reduce motion off in place fills on next appearance`() {
        // Documented semantics: the intro decision is made once per
        // appearance. A row composed under reduce motion stays at
        // its value when reduce motion is turned off in place (no
        // disposal, no re-entry), keeps its claim, and fills from
        // zero on its next appearance.
        MotionPrefs.reduceMotion = true
        var show by mutableStateOf(true)
        var observed = -1f
        rule.setContent {
            if (show) {
                val animated = rememberAnimatedUsageFraction(0.5f, "user:11:test")
                val current = animated.value
                SideEffect { observed = current }
            }
        }
        rule.runOnIdle { }
        assertEquals(0.5f, observed, 0.001f)
        assertFalse(UsageProgressIntroRegistry.isClaimed("user:11:test"))

        rule.runOnIdle { MotionPrefs.reduceMotion = false }
        rule.mainClock.advanceTimeBy(850)
        rule.runOnIdle { }
        assertEquals(
            "in-place toggle must not fill, was $observed",
            0.5f, observed, 0.001f
        )
        assertFalse(
            "in-place toggle must not consume the claim",
            UsageProgressIntroRegistry.isClaimed("user:11:test")
        )

        // Next appearance (disposal + re-entry) gets the fill-in.
        rule.runOnIdle { show = false }
        rule.mainClock.autoAdvance = true
        rule.runOnIdle { }
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { observed = -1f }
        rule.runOnIdle { show = true }
        rule.mainClock.advanceTimeByFrame()
        rule.runOnIdle { }
        assertTrue(
            "next-appearance fill should start from zero, was $observed",
            observed >= 0f && observed < 0.05f
        )
        assertTrue(UsageProgressIntroRegistry.isClaimed("user:11:test"))

        rule.mainClock.advanceTimeBy(850)
        rule.runOnIdle { }
        assertEquals(0.5f, observed, 0.001f)
    }
}
