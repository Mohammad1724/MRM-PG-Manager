package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.AdminSelf
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.PanelApiKey
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.LocalPageActive
import com.mrm.pgmanager.ui.components.mainPagerSwipeEnabled
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real PanelScreen + real infra tabs, enclosed in a main-pager test harness. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelSwipeNavigationTest {
    @get:Rule val rule = createComposeRule()
    private val session = Session("https://panel.example.test", "test-token", "test-admin")
    private lateinit var outer: PagerState
    private var request by mutableStateOf<String?>(null)
    private var nonce by mutableStateOf(0)
    private var handled = 0

    private fun permissions(infra: Boolean = true) = AdminSelf(
        id = 1, username = session.username,
        permissions = buildMap {
            put("api_keys", mapOf("read" to 3))
            if (infra) {
                for (name in listOf("nodes", "cores", "hosts", "client_templates")) {
                    put(name, mapOf("read" to 3))
                }
            }
        }
    )

    @Before fun setup() {
        MotionPrefs.reduceMotion = true
        AdminAccess.reset()
        runBlocking { AdminAccess.refreshWith(session) { permissions() } }
        PanelCache.clear()
        PanelCache.clock = { 1_000L }
        // No live panel, delayed request, spinner, or periodic refresh is needed.
        PanelCache.put(PanelCache.nodesKey(session), emptyList<PanelNode>())
        PanelCache.put(PanelCache.coresKey(session), emptyList<PanelCore>())
        PanelCache.put(PanelCache.hostsKey(session), emptyList<PanelHost>())
        PanelCache.put(PanelCache.inboundsKey(session), emptyList<String>())
        PanelCache.put(PanelCache.clientTemplatesKey(session), emptyList<ClientTemplate>())
        PanelCache.put(PanelCache.apiKeysKey(session), emptyList<PanelApiKey>())
    }

    @After fun cleanup() {
        AdminAccess.reset()
        PanelCache.clear()
        PanelCache.resetClockForTests()
        MotionPrefs.reduceMotion = false
    }

    private fun render(direction: LayoutDirection = LayoutDirection.Ltr) {
        rule.setContent {
            outer = rememberPagerState(initialPage = 1) { 3 }
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.size(360.dp, 720.dp)) {
                    HorizontalPager(
                        state = outer,
                        userScrollEnabled = mainPagerSwipeEnabled(outer.settledPage, outer.settledPage, 1)
                    ) { page ->
                        if (page == 1) {
                            CompositionLocalProvider(LocalPageActive provides (outer.settledPage == 1)) {
                                PanelScreen(
                                    session = session, onOpenSettings = {},
                                    entryRequest = request, entryRequestNonce = nonce,
                                    onEntryRequestHandled = { handled++; request = null }
                                )
                            }
                        } else Text("Outer page $page")
                    }
                }
            }
        }
    }

    private fun tab(group: String, index: Int) = rule.onNode(
        hasTestTag("pg_tab_visual_$index") and hasAnyAncestor(hasTestTag(group)),
        useUnmergedTree = true
    ).onParent()

    private fun select(group: String, index: Int) {
        tab(group, index).performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.waitForIdle()
    }

    private fun swipe(forward: Boolean, direction: LayoutDirection) {
        rule.onNodeWithTag("panel_entry_pager").performTouchInput {
            if (forward == (direction == LayoutDirection.Ltr)) {
                swipeLeft(startX = width * 0.85f, endX = width * 0.15f, durationMillis = 400)
            } else {
                swipeRight(startX = width * 0.15f, endX = width * 0.85f, durationMillis = 400)
            }
        }
        rule.waitForIdle()
    }

    private fun checkOwnership(direction: LayoutDirection) {
        render(direction)
        // Drag past the first inner tab: neither shell nor main may move.
        swipe(forward = false, direction)
        tab("infra_scrollable_tabs", 0).assertIsSelected()
        tab("panel_entry_tabs", 0).assertIsSelected()
        // Normal forward/reverse gestures still move the innermost pager.
        swipe(forward = true, direction)
        tab("infra_scrollable_tabs", 1).assertIsSelected()
        swipe(forward = false, direction)
        tab("infra_scrollable_tabs", 0).assertIsSelected()
        select("infra_scrollable_tabs", 4)
        swipe(forward = true, direction)
        tab("infra_scrollable_tabs", 4).assertIsSelected()
        tab("panel_entry_tabs", 0).assertIsSelected()
        rule.runOnIdle { assertEquals(1, outer.settledPage) }
        // Shell navigation still works by tab; body swipes on a non-pager
        // entry cannot fall through to the shell/main pagers either.
        select("panel_entry_tabs", 1)
        swipe(forward = false, direction)
        tab("panel_entry_tabs", 1).assertIsSelected()
        rule.runOnIdle { assertEquals(1, outer.settledPage) }
    }

    @Test fun `LTR swipes belong only to innermost tabs including both boundaries`() =
        checkOwnership(LayoutDirection.Ltr)

    @Test fun `RTL swipes belong only to innermost tabs including both boundaries`() =
        checkOwnership(LayoutDirection.Rtl)

    @Test fun `shell tab does not snap back and stays selected after permission reindex`() {
        render()
        select("panel_entry_tabs", 1)
        tab("panel_entry_tabs", 1).assertIsSelected()
        rule.runOnIdle {
            runBlocking { AdminAccess.refreshWith(session, force = true) { permissions(infra = false) } }
        }
        rule.waitForIdle()
        // API keys moved from index 1 to 0, but remain the selected entry.
        tab("panel_entry_tabs", 0).assertIsSelected()
        rule.runOnIdle { assertEquals(1, outer.settledPage) }
    }

    @Test fun `deep link is consumed once and subsequent shell taps remain usable`() {
        render()
        rule.runOnIdle { request = "api_keys"; nonce++ }
        rule.waitForIdle()
        tab("panel_entry_tabs", 1).assertIsSelected()
        rule.runOnIdle { assertEquals(1, handled) }
        select("panel_entry_tabs", 0)
        tab("panel_entry_tabs", 0).assertIsSelected()
        rule.runOnIdle { assertEquals(1, handled) }
    }
}
