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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Hub redesign: swipe moves main menus; sections open from hub cards, no inner tab bar. */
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
                        userScrollEnabled = mainPagerSwipeEnabled(navigationLocked = false)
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

    @Test fun `hub cards flatten infra sections and open directly`() {
        render()
        rule.onNodeWithTag("panel_hub").assertIsDisplayed()
        rule.onNodeWithTag("panel_hub_card_hosts").performClick()
        rule.waitForIdle()
        // Hosts opens in one tap from the hub; no inner tab bar, and the
        // shell header names the section instead of a title row.
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("Hosts").assertIsDisplayed()
    }

    @Test fun `back from section returns to hub`() {
        render()
        rule.onNodeWithTag("panel_hub_card_nodes").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Back to Manage Panel").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("panel_hub").assertIsDisplayed()
    }

    @Test fun `swipe on hub moves main pager`() {
        render()
        rule.onNodeWithTag("panel_hub").performTouchInput {
            swipeLeft(startX = width * 0.85f, endX = width * 0.15f, durationMillis = 400)
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(2, outer.settledPage) }
    }

    @Test fun `section has no tab bar and header carries refresh`() {
        render()
        rule.onNodeWithTag("panel_hub_card_nodes").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        // Refresh lives in the shell header beside the settings gear.
        rule.onNodeWithContentDescription("Refresh").assertIsDisplayed()
        rule.onNodeWithText("Nodes").assertIsDisplayed()
        rule.runOnIdle { assertEquals(1, outer.settledPage) }
        // Back to the hub is how sections switch now.
        rule.onNodeWithContentDescription("Back to Manage Panel").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("panel_hub").assertIsDisplayed()
        rule.onNodeWithContentDescription("Refresh").assertDoesNotExist()
    }

    @Test fun `deep link opens section once`() {
        render()
        rule.runOnIdle { request = "api_keys"; nonce++ }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, handled) }
        rule.onNodeWithTag("panel_hub").assertDoesNotExist()
    }

    @Test fun `hub sections are permission filtered`() {
        val all = panelHubSectionIds { _, _ -> true }
        assertEquals(
            listOf("nodes", "cores", "wireguard", "hosts", "settings",
                "templates", "api_keys", "admins", "logs"), all
        )
        val none = panelHubSectionIds { _, _ -> false }
        assertTrue(none.isEmpty())
        val logsOnly = panelHubSectionIds { resource, action ->
            resource == "nodes" && action == "logs"
        }
        assertEquals(listOf("logs"), logsOnly)
        assertEquals("logs", panelHubRouteForEntry("logs"))
        assertEquals("nodes", panelHubRouteForEntry("infra"))
        assertEquals(null, panelHubRouteForEntry("bogus"))
    }

    @Test fun `roles only permission shows admins hub section`() {
        val rolesOnly = panelHubSectionIds { resource, action ->
            resource == "admin_roles" && action == "read"
        }
        assertEquals(listOf("admins"), rolesOnly)
        val adminsOnly = panelHubSectionIds { resource, action ->
            resource == "admins" && action == "read"
        }
        assertEquals(listOf("admins"), adminsOnly)
    }

    @Test fun `deep link guard respects permission resolution and lock`() {
        val ids = listOf("nodes", "logs")
        // Forbidden target once access is resolved: consumed, never applied.
        assertEquals(
            PanelHubEntryAction.Consume to null,
            panelHubEntryDecision("admins", ids, true, false, null)
        )
        // Unresolved access: deferred, not landed blindly.
        assertEquals(
            PanelHubEntryAction.Defer to null,
            panelHubEntryDecision("logs", ids, false, false, null)
        )
        // Locked (draft/editor): deferred instead of switching away.
        assertEquals(
            PanelHubEntryAction.Defer to "logs",
            panelHubEntryDecision("logs", ids, true, true, "nodes")
        )
        // Permitted and unlocked: applied.
        assertEquals(
            PanelHubEntryAction.Apply to "logs",
            panelHubEntryDecision("logs", ids, true, false, null)
        )
        assertEquals(
            PanelHubEntryAction.Consume to null,
            panelHubEntryDecision("bogus", ids, true, false, null)
        )
    }

    @Test fun `permission loss fallback waits while navigation locked`() {
        val ids = listOf("nodes")
        // Locked: section stays mounted so its draft survives.
        assertEquals(
            "settings",
            panelHubSectionAfterAccessChange("settings", ids, true, true)
        )
        // Unlocked: falls back to the hub.
        assertEquals(
            null,
            panelHubSectionAfterAccessChange("settings", ids, true, false)
        )
        // Unresolved or still permitted: unchanged.
        assertEquals(
            "settings",
            panelHubSectionAfterAccessChange("settings", ids, false, false)
        )
        assertEquals(
            "nodes",
            panelHubSectionAfterAccessChange("nodes", ids, true, false)
        )
    }

    @Test fun `hub status online only with fresh stats`() {
        assertEquals(PanelHubStatus.Online, panelHubStatus(true, true))
        assertEquals(PanelHubStatus.Unknown, panelHubStatus(true, false))
        assertEquals(PanelHubStatus.Unknown, panelHubStatus(false, true))
        assertEquals(PanelHubStatus.Unknown, panelHubStatus(false, false))
    }

    @Test fun `header back chevron works from non infra section`() {
        render()
        rule.onNodeWithTag("panel_hub_card_api_keys").performClick()
        rule.waitForIdle()
        // Chevron merged into the Manage panel header row; no back row text.
        rule.onNodeWithText("Back to Manage Panel").assertDoesNotExist()
        rule.onNodeWithContentDescription("Back to Manage Panel").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("panel_hub").assertIsDisplayed()
    }

    @Test fun `hub status is neutral without cached stats`() {
        render()
        rule.onNodeWithText("Panel status").assertIsDisplayed()
        rule.onNodeWithText("Panel online").assertDoesNotExist()
        assertFalse(PanelCache.isFresh(PanelCache.statsKey(session)))
    }
}
