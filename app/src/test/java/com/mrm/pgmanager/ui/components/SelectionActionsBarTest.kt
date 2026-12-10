package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SelectionActionsBarTest {
    @get:Rule val rule = createComposeRule()
    private fun str(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun fourActions(delete: () -> Unit = {}) = listOf(
        SelectionAction("Enable records", AppIcon.Check, Color.Green, caption = "Enable") {},
        SelectionAction("Disable records", AppIcon.User, Color.Gray, caption = "Disable") {},
        SelectionAction("Reset records", AppIcon.Reset, Color.Blue, caption = "Reset") {},
        SelectionAction("Delete records", AppIcon.Delete, Color.Red, caption = "Delete", onClick = delete)
    )

    @Test fun `real taps on selection actions are not consumed by capsule chrome`() {
        val taps = mutableListOf<String>()
        rule.setContent {
            Box(Modifier.width(344.dp).padding(top = 16.dp)) {
                SelectionActionsBar(count = 1, allSelected = false,
                    onSelectAll = { taps += "all" }, onClear = { taps += "clear" },
                    actions = fourActions { taps += "delete" })
            }
        }
        listOf(str(R.string.cc_select_shown), "Delete records", str(R.string.cd_clear_selection)).forEach { label ->
            rule.onNodeWithContentDescription(label).performTouchInput { click() }
        }
        rule.runOnIdle { assertEquals(listOf("all", "delete", "clear"), taps) }
    }

    @Test fun `360dp phone keeps four actions inline`() {
        rule.setContent {
            // 360dp screen minus the overlay's 8dp side padding.
            Box(Modifier.width(344.dp)) {
                SelectionActionsBar(count = 3, allSelected = false,
                    onSelectAll = {}, onClear = {}, actions = fourActions(),
                    menuActions = listOf(SelectionAction("Export records", AppIcon.Download, Color.Blue) {}))
            }
        }
        listOf("Enable", "Disable", "Reset", "Delete").forEach {
            rule.onNodeWithText(it).assertIsDisplayed()
        }
        rule.onNodeWithContentDescription(str(R.string.cc_more)).assertIsDisplayed()
        // Every column is a full 48dp target at 360dp: All, the four inline
        // actions, More and Clear (7 x 48 + 2 x 4 padding = 344).
        rule.onNodeWithContentDescription(str(R.string.cc_select_shown))
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Delete records")
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        rule.onNodeWithContentDescription(str(R.string.cd_clear_selection))
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        // Short All caption, captioned Clear, localized count label badge.
        rule.onNodeWithText(str(R.string.all)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.cd_clear_selection)).assertIsDisplayed()
        rule.onNodeWithContentDescription(
            RuntimeEnvironment.getApplication().getString(R.string.selected_count, 3)
        ).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w480dp-h800dp")
    fun `large font on a wide window keeps four actions inline`() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                Box(Modifier.width(464.dp)) {
                    SelectionActionsBar(count = 3, allSelected = false,
                        onSelectAll = {}, onClear = {}, actions = fourActions(),
                        menuActions = listOf(SelectionAction("Export records", AppIcon.Download, Color.Blue) {}))
                }
            }
        }
        rule.onNodeWithText("Delete").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.cc_more)).assertIsDisplayed()
    }

    @Test fun `narrow RTL large text keeps selection controls and overflows actions`() {
        var all = 0
        var clear = 0
        var delete = 0
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, 1.5f),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                Box(Modifier.width(288.dp)) {
                    SelectionActionsBar(count = 3, allSelected = false,
                        onSelectAll = { all++ }, onClear = { clear++ },
                        actions = fourActions { delete++ })
                }
            }
        }
        rule.onNodeWithContentDescription(str(R.string.cc_select_shown))
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp).performClick()
        rule.onNodeWithContentDescription(str(R.string.cc_more)).assertIsDisplayed().performClick()
        rule.onNodeWithText("Delete records").assertIsDisplayed().performClick()
        rule.onNodeWithContentDescription(str(R.string.cd_clear_selection))
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp).performClick()
        rule.runOnIdle { assertEquals(1, all); assertEquals(1, delete); assertEquals(1, clear) }
    }

    @Test fun `busy blocks mutations but not selection changes`() {
        var all = 0
        var clear = 0
        rule.setContent {
            // Top padding for the count badge, which floats 12dp above the
            // capsule (the production overlay gives it 64dp); flush against
            // the window top the busy spinner would sit mostly off-window.
            Box(Modifier.width(288.dp).padding(top = 16.dp)) {
                SelectionActionsBar(count = 2, allSelected = true, busy = true,
                    onSelectAll = { all++ },
                    onClear = { clear++ },
                    actions = fourActions { error("Must not mutate") })
            }
        }
        // Mutating actions and More are gated, with a visible spinner...
        rule.onNodeWithTag("selection_busy").assertIsDisplayed()
        rule.onNodeWithContentDescription("Enable records").assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.cc_more)).assertIsNotEnabled()
        // ...but All/None and Clear stay live so an offline-queued action
        // cannot freeze the selection.
        rule.onNodeWithContentDescription(str(R.string.cc_unselect_shown))
            .assertIsEnabled().performClick()
        rule.onNodeWithContentDescription(str(R.string.cd_clear_selection))
            .assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(1, all); assertEquals(1, clear) }
    }
}
