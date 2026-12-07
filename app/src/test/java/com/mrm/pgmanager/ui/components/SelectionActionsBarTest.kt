package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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
                        actions = listOf(SelectionAction("Delete records", AppIcon.Delete, Color.Red) { delete++ }))
                }
            }
        }
        rule.onNodeWithContentDescription(str(R.string.cc_select_all))
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp).performClick()
        rule.onNodeWithContentDescription(str(R.string.cc_more)).assertIsDisplayed().performClick()
        rule.onNodeWithText("Delete records").assertIsDisplayed().performClick()
        rule.onNodeWithContentDescription(str(R.string.cd_clear_selection))
            .assertIsDisplayed().assertWidthIsAtLeast(48.dp).performClick()
        rule.runOnIdle { assertEquals(1, all); assertEquals(1, delete); assertEquals(1, clear) }
    }

    @Test fun `busy blocks selection changes and mutations`() {
        rule.setContent {
            Box(Modifier.width(288.dp)) {
                SelectionActionsBar(count = 2, allSelected = true, busy = true,
                    onSelectAll = { error("Must not change busy selection") },
                    onClear = { error("Must not clear busy selection") },
                    actions = listOf(SelectionAction("Delete records", AppIcon.Delete, Color.Red) { error("Must not mutate") }))
            }
        }
        rule.onNodeWithContentDescription(str(R.string.cc_deselect_all)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.cd_clear_selection)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.cc_more)).assertIsNotEnabled()
    }
}
