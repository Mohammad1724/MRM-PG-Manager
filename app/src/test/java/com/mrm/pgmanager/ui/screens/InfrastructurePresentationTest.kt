package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.ClientTemplateType
import com.mrm.pgmanager.data.model.PanelCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InfrastructurePresentationTest {
    @get:Rule val rule = createComposeRule()
    private var density = 1f
    private var filters by mutableStateOf(HostListFilters())
    private var filtersExpanded by mutableStateOf(false)
    private fun str(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun render(content: @Composable () -> Unit) {
        rule.setContent {
            density = LocalDensity.current.density
            Box(Modifier.size(320.dp, 940.dp)) { content() }
        }
    }

    // The grip slot exists only while drag-reorder is active and sections
    // without a live status reserve no dot slot: no dead leading holes.
    // A readonly row still renders no grip or checkbox node.
    private fun assertNameAligned(rowTag: String, nameTag: String, expectedDp: Float) {
        val row = rule.onNodeWithTag(rowTag).fetchSemanticsNode().boundsInRoot
        val name = rule.onNodeWithTag(nameTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("Name sits after the reserved leading slots",
            expectedDp, (name.left - row.left) / density, 1f)
    }

    @Test fun `readonly core has no dead grip or dot slot without controls`() {
        render {
            CoreRow(PanelCore(id = 1, name = "Example core", type = "xray"),
                busy = false, onEdit = null, onDuplicate = null, onRestart = null, onDelete = null,
                readable = true, slots = InfraSlots(grip = false, selection = true, dot = false))
        }
        // 12 card padding + 30 checkbox slot + 6 gap; no 48dp grip hole and
        // no dot slot for a section without live status.
        assertNameAligned("core_readable_row", "core_readable_name", 48f)
        rule.onNodeWithContentDescription(
            RuntimeEnvironment.getApplication().getString(R.string.cd_select_item, "Example core")
        ).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.cd_drag_reorder)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.col_type), useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription(str(R.string.act_more)).assertDoesNotExist()
    }

    @Test fun `system and default template properties are separate readable fields`() {
        render {
            ClientTemplateRow(
                ClientTemplate(id = 1, name = "Default example", templateType = ClientTemplateType.CLASH,
                    content = "", isDefault = true, isSystem = true),
                onEdit = null, onDelete = null, readable = true,
                slots = InfraSlots(selection = true, dot = false)
            )
        }
        // 12 card padding + 30 checkbox slot + 6 gap; templates reserve no
        // dot slot, and the selection slot stays even though readonly.
        assertNameAligned("template_readable_row", "template_readable_name", 48f)
        rule.onNodeWithText(str(R.string.ct_default_badge), useUnmergedTree = true).assertExists()
        rule.onNodeWithText(str(R.string.ct_system_badge), useUnmergedTree = true).assertExists()
        rule.onAllNodesWithText(str(R.string.infra_value_yes), useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithContentDescription(
            RuntimeEnvironment.getApplication().getString(R.string.cd_select_item, "Default example")
        ).assertDoesNotExist()
    }

    @Test fun `nondefault custom template does not imply system or default status`() {
        render {
            ClientTemplateRow(ClientTemplate(id = 2, name = "Custom example",
                templateType = ClientTemplateType.XRAY, content = ""), onEdit = null, onDelete = null, readable = true)
        }
        rule.onAllNodesWithText(str(R.string.infra_value_no), useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun `collapsed host filters badge the active count and clear from the panel`() {
        filters = HostListFilters(statuses = setOf("active"), inbounds = setOf("example"), security = "tls")
        filtersExpanded = false
        render {
            Column {
                InfraSearchRow(
                    query = "", onQueryChange = {}, placeholder = "Search",
                    filterActiveCount = filters.activeCount, filterTag = "host_filters",
                    onToggleFilters = { filtersExpanded = !filtersExpanded }
                )
                HostFilterRow(filtersExpanded, filters, List(1000) { "inbound-$it" }) { filters = it }
            }
        }
        rule.onNodeWithTag("host_filter_groups").assertDoesNotExist()
        rule.onAllNodesWithTag("host_inbound_option").assertCountEquals(0)
        // The filter icon's description speaks the active count while collapsed.
        rule.onNodeWithContentDescription(
            RuntimeEnvironment.getApplication().getString(R.string.infra_filters_summary, 3)
        ).assertExists()
        rule.onNodeWithTag("host_filters_toggle").performClick()
        rule.onNodeWithTag("host_filters_clear").performClick()
        rule.runOnIdle { assertEquals(HostListFilters(), filters) }
    }

    @Test fun `host user status and host enabled state are independent groups`() {
        render { HostFilterRow(true, filters, emptyList()) { filters = it } }
        rule.onNode(hasText(str(R.string.disabled)) and hasAnyAncestor(
            hasTestTag("host_filter_group_" + str(R.string.host_editor_user_status))
        )).performClick().assertIsSelected()
        rule.runOnIdle {
            assertEquals(setOf("disabled"), filters.statuses)
            assertEquals(null, filters.disabled)
        }
    }

    @Test fun `inbound options are bounded searchable and preserve selection on collapse`() {
        val tags = List(1000) { "inbound-" + it.toString().padStart(4, '0') }
        filtersExpanded = true
        render { HostFilterRow(filtersExpanded, filters, tags) { filters = it } }
        rule.onNodeWithTag("host_inbounds_toggle").performClick()
        rule.onAllNodesWithTag("host_inbound_option").assertCountEquals(6)
        rule.onNodeWithContentDescription(str(R.string.infra_search_inbounds)).performTextReplacement("0999")
        rule.onAllNodesWithTag("host_inbound_option").assertCountEquals(1)
        rule.onNodeWithText("inbound-0999").performClick()
        rule.runOnIdle { filtersExpanded = false }
        rule.onNodeWithTag("host_filter_groups").assertDoesNotExist()
        rule.runOnIdle { assertEquals(setOf("inbound-0999"), filters.inbounds) }
    }

    @Test fun `selected inbound missing from latest options remains removable`() {
        filters = HostListFilters(inbounds = setOf("old-inbound"))
        render { HostFilterRow(true, filters, emptyList()) { filters = it } }
        rule.onNodeWithTag("host_inbounds_toggle").performClick()
        rule.onNodeWithText("old-inbound").performClick()
        rule.runOnIdle { assertTrue(filters.inbounds.isEmpty()) }
    }

    @Test fun `cancelled drag restores the pre-drag order`() {
        val order = mutableListOf(1, 2, 3, 4)
        val move = { from: Int, to: Int -> order.add(to, order.removeAt(from)); Unit }
        // Live drag moved 1 to the end, then the gesture was cancelled.
        move(0, 3)
        assertEquals(listOf(2, 3, 4, 1), order)
        restoreDragOrder(listOf(1, 2, 3, 4), { key -> order.indexOf(key) }, { order.size }, move)
        assertEquals(listOf(1, 2, 3, 4), order)
        // A list that changed size mid-drag is left to the refresh.
        restoreDragOrder(listOf(1, 2), { key -> order.indexOf(key) }, { order.size }, move)
        assertEquals(listOf(1, 2, 3, 4), order)
    }
}
