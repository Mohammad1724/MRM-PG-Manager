package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabPagerNavigationTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var pager: PagerState
    private lateinit var navigate: (Int) -> Unit
    private var enabled by mutableStateOf(true)

    @After fun resetMotion() { MotionPrefs.reduceMotion = false }

    private fun render(reduceMotion: Boolean = false) {
        MotionPrefs.reduceMotion = reduceMotion
        rule.setContent {
            pager = rememberPagerState { 5 }
            navigate = rememberTabPagerNavigation(pager, enabled)
            Box(Modifier.size(300.dp, 240.dp)) {
                HorizontalPager(state = pager) { page -> Text("Page $page") }
            }
        }
    }

    @Test fun `last rapid tap wins even when returning to starting page`() {
        render()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { navigate(4); navigate(2); navigate(0) }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(0, pager.settledPage) }
    }

    @Test fun `reversing an in flight animation keeps the last destination`() {
        render()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { navigate(4) }
        rule.mainClock.advanceTimeBy(48)
        rule.runOnIdle { navigate(1) }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, pager.settledPage) }
    }

    @Test fun `lock blocks requests and unlock restores navigation`() {
        render(reduceMotion = true)
        rule.runOnIdle { enabled = false }
        rule.waitForIdle()
        rule.runOnIdle { navigate(3) }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(0, pager.settledPage); enabled = true }
        rule.waitForIdle()
        rule.runOnIdle { navigate(3) }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(3, pager.settledPage) }
    }

    @Test fun `lock cancels an unfinished tab animation`() {
        render()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { navigate(4) }
        rule.mainClock.advanceTimeBy(32)
        rule.runOnIdle { enabled = false }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.runOnIdle {
            assertFalse(pager.isScrollInProgress)
            assertEquals(0, pager.settledPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0.001f)
        }
    }

    @Test fun `precomposed inactive tab bars cannot relocate the parent pager`() {
        rule.setContent {
            pager = rememberPagerState(initialPage = 1) { 3 }
            Box(Modifier.size(300.dp, 240.dp)) {
                HorizontalPager(
                    state = pager, userScrollEnabled = false, beyondViewportPageCount = 1
                ) { page ->
                    CompositionLocalProvider(LocalPageActive provides (pager.settledPage == page)) {
                        PGTabBar(
                            labels = listOf("First long tab", "Second long tab", "Last long tab"),
                            selectedIndex = 2, onSelect = {}, singleRow = true
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, pager.settledPage) }
    }

    @Test fun `outer swipes stay disabled throughout panel entry and exit`() {
        val panel = 5
        assertFalse(mainPagerSwipeEnabled(panel, panel, panel))
        assertFalse(mainPagerSwipeEnabled(panel, 4, panel)) // entering by button
        assertFalse(mainPagerSwipeEnabled(4, panel, panel)) // leaving by button
        assertTrue(mainPagerSwipeEnabled(4, 4, panel))
        assertTrue(mainPagerSwipeEnabled(0, 1, panel))
    }
}
