package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.ui.components.PGScreenHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Regression coverage for the annotated Manage Panel / Nodes screenshot. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodePresentationTest {
    @get:Rule val rule = createComposeRule()
    private var pixelsPerDp = 1f
    private val gib = 1024L * 1024 * 1024
    private val node = PanelNode(
        id = 1, name = "Example node — نام طولانی برای نود", address = "node-long-address.example.test:443",
        status = "connected", xrayVersion = "26.11.9", nodeVersion = "0.5.7",
        uplink = gib, downlink = 2 * gib, lifetimeUplink = 3 * gib, lifetimeDownlink = 4 * gib
    )
    private fun str(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun render(
        direction: LayoutDirection = LayoutDirection.Ltr,
        scale: Float = 1f,
        content: @Composable () -> Unit
    ) {
        rule.setContent {
            val density = LocalDensity.current
            pixelsPerDp = density.density
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, scale),
                LocalLayoutDirection provides direction
            ) {
                Box(Modifier.size(320.dp, 780.dp)) { content() }
            }
        }
    }

    @Composable private fun Card(onSelect: () -> Unit = {}, onEdit: () -> Unit = {}) {
        InfraReadableRow(
            name = node.name, nameTag = "node_name", rowTag = "node_card",
            lines = listOf(
                InfraInfoLine(str(R.string.node_address), node.address, tag = "address"),
                InfraInfoLine(str(R.string.node_status), str(R.string.node_status_connected), technical = false)
            ),
            selected = false, onToggleSelect = onSelect, onEdit = onEdit,
            dot = Color.Green, dotDescription = str(R.string.node_status_connected),
            slots = InfraSlots(grip = false, selection = true), fullWidthDetails = true,
            footer = { NodeVersionUsageFooter(node) }
        )
    }

    private fun checkReadableCard(direction: LayoutDirection, scale: Float) {
        render(direction, scale) { Card() }
        val card = rule.onNodeWithTag("node_card").fetchSemanticsNode().boundsInRoot
        val label = rule.onNodeWithTag("address_label", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // Details align to the card gutter, not to a reserved grip/checkbox column.
        val inset = if (direction == LayoutDirection.Ltr) label.left - card.left else card.right - label.right
        assertTrue("Details must not have an empty leading controls column", inset / pixelsPerDp in 10f..20f)
        val labels = listOf(R.string.node_ver_core, R.string.node_ver_node, R.string.node_traffic_used,
            R.string.node_lifetime, R.string.upload, R.string.download)
        val bounds = labels.map {
            rule.onNodeWithText(str(it) + ":", useUnmergedTree = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
        }
        bounds.zipWithNext().forEach { (a, b) -> assertTrue("Metric rows must not overlap", a.bottom <= b.top + 1f) }
        listOf("address", "node_name").forEach { tag ->
            val results = mutableListOf<TextLayoutResult>()
            rule.onNodeWithTag(tag, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertTrue(results.isNotEmpty())
            assertFalse("Long node information must wrap, not clip", results.first().hasVisualOverflow)
        }
    }

    @Test fun `narrow LTR node details and traffic are readable without a reserved drag gutter`() =
        checkReadableCard(LayoutDirection.Ltr, 1f)

    @Test fun `RTL node details and traffic wrap at larger font scales`() =
        checkReadableCard(LayoutDirection.Rtl, 1.5f)

    @Test fun `status filters have an explicit all state and core selection is a separate control`() {
        render {
            var statuses by remember { mutableStateOf(emptySet<String>()) }
            NodeFilterRow(
                statusFilters = statuses,
                onToggleStatus = { statuses = if (it in statuses) statuses - it else statuses + it },
                cores = listOf(PanelCore(id = 1, name = "Example Core")), coreFilter = null,
                onCoreFilter = {}, onClearStatus = { statuses = emptySet() }, onClear = { statuses = emptySet() }
            )
        }
        rule.onNodeWithTag("node_filters_toggle").performClick()
        rule.onNodeWithText(str(R.string.node_filter_all_statuses)).assertIsSelected()
        rule.onNodeWithText(str(R.string.node_status_connected)).performClick().assertIsSelected()
        rule.onNodeWithText(str(R.string.node_filter_all_statuses)).performClick().assertIsSelected()
        val statuses = rule.onNodeWithTag("node_status_filters").fetchSemanticsNode().boundsInRoot
        val core = rule.onNodeWithTag("node_core_filter").fetchSemanticsNode().boundsInRoot
        assertTrue("Core picker must not become an orphan status chip", core.top >= statuses.bottom)
    }

    @Test fun `clear filters resets both status and core rather than only the visible group`() {
        render {
            var statuses by remember { mutableStateOf(setOf("connected")) }
            var core by remember { mutableStateOf<Int?>(1) }
            NodeFilterRow(
                statusFilters = statuses, onToggleStatus = {},
                cores = listOf(PanelCore(id = 1, name = "Example Core")), coreFilter = core,
                onCoreFilter = { core = it }, onClearStatus = { statuses = emptySet() },
                onClear = { statuses = emptySet(); core = null }
            )
        }
        rule.onNodeWithText(str(R.string.clear_filter)).performClick()
        rule.onNodeWithTag("node_filters_toggle").performClick()
        rule.onNodeWithText(str(R.string.node_filter_all_statuses)).assertIsSelected()
        rule.onNodeWithText(RuntimeEnvironment.getApplication().getString(
            R.string.node_filter_core_label, str(R.string.node_filter_all_cores)
        )).assertIsDisplayed()
    }

    @Test fun `a missing selected core is not mislabeled as all cores`() {
        render {
            NodeFilterRow(
                statusFilters = emptySet(), onToggleStatus = {}, cores = emptyList(), coreFilter = 42,
                onCoreFilter = {}, onClearStatus = {}, onClear = {}
            )
        }
        val app = RuntimeEnvironment.getApplication()
        rule.onNodeWithTag("node_filters_toggle").performClick()
        val unknown = app.getString(R.string.node_filter_core_unknown, 42)
        rule.onNodeWithText(app.getString(R.string.node_filter_core_label, unknown)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.clear_filter)).assertIsDisplayed()
    }

    @Test fun `compact shell header keeps a settings touch target without a redundant subtitle`() {
        var settingsClicks = 0
        render {
            PGScreenHeader(
                title = "Manage panel", subtitle = "", refreshing = false, onRefresh = {},
                onOpenSettings = { settingsClicks++ }, settingsLabel = "Settings", refreshLabel = "Refresh",
                showRefresh = false, compact = true, modifier = Modifier.testTag("header")
            )
        }
        rule.onNodeWithTag("header").assertHeightIsEqualTo(48.dp)
        rule.onNodeWithContentDescription("Settings").assertWidthIsAtLeast(48.dp).performClick()
        rule.runOnIdle { assertEquals(1, settingsClicks) }
    }

    @Test fun `selecting a node does not trigger its edit action`() {
        var selections = 0
        var edits = 0
        render { Card(onSelect = { selections++ }, onEdit = { edits++ }) }
        rule.onNodeWithContentDescription(str(R.string.cd_select)).performClick()
        rule.runOnIdle { assertEquals(1, selections); assertEquals(0, edits) }
    }
}
