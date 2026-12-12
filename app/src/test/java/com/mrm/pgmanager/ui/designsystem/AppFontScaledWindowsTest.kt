package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.ThemeState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.data.model.AppFontScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class AppFontScaledWindowsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `shared compact height leaves room above the sheet without shrinking the keyboard viewport again`() {
        assertEquals(520, appSheetBodyHeightCap(800, imeOpen = false))
        assertEquals(260, appSheetBodyHeightCap(400, imeOpen = false))
        assertEquals(380, appSheetBodyHeightCap(400, imeOpen = false, expanded = true))
        assertEquals(400, appSheetBodyHeightCap(400, imeOpen = true))
    }

    @Test fun `backdrop depth maps presence and expansion to background scale`() {
        // Absent sheet: background untouched.
        assertEquals(0f, appSheetBackdropDepth(0f, 0f), 0.0001f)
        assertEquals(1f, appSheetBackdropScale(0f), 0.0001f)
        // Compact sheet present: most of the push-back already applied.
        assertEquals(0.75f, appSheetBackdropDepth(1f, 0f), 0.0001f)
        assertEquals(0.97f, appSheetBackdropScale(0.75f), 0.0001f)
        // Tall sheet present: full depth, 0.96 scale.
        assertEquals(1f, appSheetBackdropDepth(1f, 1f), 0.0001f)
        assertEquals(0.96f, appSheetBackdropScale(1f), 0.0001f)
        // Mid-entry scales proportionally; out-of-range inputs clamp.
        assertEquals(0.375f, appSheetBackdropDepth(0.5f, 0f), 0.0001f)
        assertEquals(1f, appSheetBackdropDepth(2f, 2f), 0.0001f)
        assertEquals(0.96f, appSheetBackdropScale(2f), 0.0001f)
        // Stacked sheets compose by max and recover on removal.
        val first = Any()
        val second = Any()
        SheetBackdrop.update(first, 0.75f)
        SheetBackdrop.update(second, 0.4f)
        assertEquals(0.75f, SheetBackdrop.depth, 0.0001f)
        SheetBackdrop.remove(first)
        assertEquals(0.4f, SheetBackdrop.depth, 0.0001f)
        SheetBackdrop.remove(second)
        assertEquals(0f, SheetBackdrop.depth, 0.0001f)
    }

    @Test fun `stack depth pushes only the underlying sheet back`() {
        val lower = Any()
        val upper = Any()
        SheetBackdrop.update(lower, 0.75f)
        // Top sheet: nothing above it, no push-back.
        assertEquals(0f, SheetBackdrop.depthAbove(lower), 0.0001f)
        SheetBackdrop.update(upper, 0.75f)
        // Lower sheet reacts to the covering sheet; upper stays normal.
        assertEquals(0.75f, SheetBackdrop.depthAbove(lower), 0.0001f)
        assertEquals(0f, SheetBackdrop.depthAbove(upper), 0.0001f)
        // Covering sheet leaving restores the lower sheet.
        SheetBackdrop.update(upper, 0.2f)
        assertEquals(0.2f, SheetBackdrop.depthAbove(lower), 0.0001f)
        SheetBackdrop.remove(upper)
        assertEquals(0f, SheetBackdrop.depthAbove(lower), 0.0001f)
        SheetBackdrop.remove(lower)
        // Unknown token (not yet published) reads as on top.
        assertEquals(0f, SheetBackdrop.depthAbove(Any()), 0.0001f)
        // Scale/dim mapping, clamped.
        assertEquals(1f, appSheetStackScale(0f), 0.0001f)
        assertEquals(0.97f, appSheetStackScale(1f), 0.0001f)
        assertEquals(0.97f, appSheetStackScale(2f), 0.0001f)
        assertEquals(0f, appSheetStackDimAlpha(0f), 0.0001f)
        assertEquals(0.18f, appSheetStackDimAlpha(1f), 0.0001f)
    }

    @Test fun `keyboard show auto-expands once and cap grows with ime inset`() {
        // Closed -> open after entry with focus inside (create autofocus,
        // tapping a field) while compact: expand.
        assertTrue(
            appSheetShouldExpandOnIme(
                false, true, 0f, dragging = false, hiding = false,
                focusInsideSheet = true
            )
        )
        // Keyboard already open at entry (search behind the sheet): the
        // first emission is the baseline, never a transition.
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                null, true, 0f, dragging = false, hiding = false,
                focusInsideSheet = false
            )
        )
        // Keyboard opens while focus is outside the sheet: no expand.
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                false, true, 0f, dragging = false, hiding = false,
                focusInsideSheet = false
            )
        )
        // Already open (same show): no re-expand after a user shrink.
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                true, true, 0f, dragging = false, hiding = false,
                focusInsideSheet = true
            )
        )
        // Closing, already tall, dragging, or hiding: never expand.
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                true, false, 0f, dragging = false, hiding = false,
                focusInsideSheet = true
            )
        )
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                false, true, 1f, dragging = false, hiding = false,
                focusInsideSheet = true
            )
        )
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                false, true, 0f, dragging = true, hiding = false,
                focusInsideSheet = true
            )
        )
        assertEquals(
            false,
            appSheetShouldExpandOnIme(
                false, true, 0f, dragging = false, hiding = true,
                focusInsideSheet = true
            )
        )
        // Cap: detents without keyboard.
        assertEquals(520, appSheetBodyHeightCapPx(800, 0f, 0, imeFromSheetFocus = false))
        assertEquals(760, appSheetBodyHeightCapPx(800, 1f, 0, imeFromSheetFocus = false))
        // Search keyboard behind the sheet: compact stays compact even
        // with a full IME inset present.
        assertEquals(520, appSheetBodyHeightCapPx(800, 0f, 400, imeFromSheetFocus = false))
        // In-sheet keyboard rising: cap grows with the inset, capped at
        // available.
        assertEquals(620, appSheetBodyHeightCapPx(800, 0f, 100, imeFromSheetFocus = true))
        assertEquals(800, appSheetBodyHeightCapPx(800, 0f, 400, imeFromSheetFocus = true))
        // Auto-expanded detent wins over a small inset.
        assertEquals(760, appSheetBodyHeightCapPx(800, 1f, 100, imeFromSheetFocus = true))
    }

    @Test fun `handle tap toggles to the opposite detent`() {
        assertEquals(1f, appSheetToggleTarget(0f), 0.0001f)
        assertEquals(1f, appSheetToggleTarget(0.49f), 0.0001f)
        assertEquals(0f, appSheetToggleTarget(0.5f), 0.0001f)
        assertEquals(0f, appSheetToggleTarget(1f), 0.0001f)
    }

    @Test fun `talkback handle actions follow the detent`() {
        assertEquals(
            listOf(
                AppSheetAccessibilityAction.Expand,
                AppSheetAccessibilityAction.Dismiss
            ),
            appSheetAccessibilityActions(isTall = false, hasHandle = true)
        )
        assertEquals(
            listOf(
                AppSheetAccessibilityAction.Collapse,
                AppSheetAccessibilityAction.Dismiss
            ),
            appSheetAccessibilityActions(isTall = true, hasHandle = true)
        )
        // Handle-less sheets have no drag-dismiss; no actions either.
        assertEquals(
            emptyList<AppSheetAccessibilityAction>(),
            appSheetAccessibilityActions(isTall = false, hasHandle = false)
        )
    }

    @Test fun `programmatic close asks the guard exactly once and never while leaving`() {
        var asks = 0
        val veto = { asks++; false }
        // Guarded close: asked once, veto holds.
        assertFalse(appSheetShouldStartClose(hiding = false, force = false, confirm = veto))
        assertEquals(1, asks)
        // Already leaving: a second tap must not re-ask (it would
        // re-open the discard dialog over the exit).
        assertFalse(appSheetShouldStartClose(hiding = true, force = false, confirm = veto))
        assertEquals(1, asks)
        // Decision already made (discard confirmed / saved): forced
        // close never re-asks the dirty guard.
        assertTrue(appSheetShouldStartClose(hiding = false, force = true, confirm = veto))
        assertEquals(1, asks)
        assertFalse(appSheetShouldStartClose(hiding = true, force = true, confirm = veto))
        assertEquals(1, asks)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `sheet state routes request and forced closes to the registered handler`() {
        val state = AppSheetState(SheetDismissPolicy()) { true }
        // Not composed: nothing starts, caller fallback decides.
        assertFalse(state.requestClose())
        assertFalse(state.closeNow())
        val calls = mutableListOf<Boolean>()
        state.closeHandler = { force, _ -> calls += force; true }
        assertTrue(state.requestClose())
        assertTrue(state.closeNow())
        assertEquals(listOf(false, true), calls)
    }

    @Test fun `available height excludes status bar top gap and gesture inset`() {
        // ~851dp phone (px values here are dp-equivalent): tall detent is
        // 95% of what remains after both system bars, so the last row
        // clears the gesture bar instead of running under it.
        assertEquals(851 - 28 - 16 - 20, appSheetAvailableHeight(851, 851, 28, 20, 16))
        assertEquals(851 - 28 - 16, appSheetAvailableHeight(851, 851, 28, 0, 16))
        assertEquals(1, appSheetAvailableHeight(40, 851, 28, 20, 16))
        // Window taller than the display (user's Samsung, ~883 vs 851):
        // detents must derive from the display, or the body and its
        // bottom-anchored footer land past the visible bottom.
        assertEquals(851 - 28 - 16 - 20, appSheetAvailableHeight(883, 851, 28, 20, 16))
        // Split-screen: window shorter than the display wins.
        assertEquals(500 - 28 - 16 - 20, appSheetAvailableHeight(500, 851, 28, 20, 16))
        // Unknown display height: fall back to the window height.
        assertEquals(883 - 28 - 16 - 20, appSheetAvailableHeight(883, 0, 28, 20, 16))
        // Body caps from the display-derived available fit the capped
        // root (851) with handle room to spare in both detents.
        val available = appSheetAvailableHeight(883, 851, 28, 20, 16)
        assertTrue(appSheetBodyHeightCap(available, imeOpen = false) < 851)
        assertTrue(appSheetBodyHeightCap(available, imeOpen = false, expanded = true) < 851)
    }

    @Test fun `sheet root height never exceeds the physical display`() {
        // Dialog window taller than the display (user's Samsung): capped,
        // so the bottom-pinned sheet and its footer stay on-screen.
        assertEquals(851, appSheetRootHeightPx(883, 851))
        // Window shorter than the display (split-screen): untouched.
        assertEquals(500, appSheetRootHeightPx(500, 851))
        // Unknown display height: fall back to the window height.
        assertEquals(883, appSheetRootHeightPx(883, 0))
    }

    @Test fun `measured overflow correction lands root bottom on display bottom`() {
        // Root correctly sized (851) but placed a status bar too low:
        // measured bottom 879 on an 851 display -> shift up 28.
        assertEquals(28, appSheetOverflowCorrectionPx(0, 879, 851))
        // After shifting, measured bottom includes the correction:
        // settled, no oscillation.
        assertEquals(28, appSheetOverflowCorrectionPx(28, 851, 851))
        // Partial first measurement accumulates to the full shift.
        assertEquals(28, appSheetOverflowCorrectionPx(10, 869, 851))
        // Overcorrected (rotation to a taller display): relaxes back.
        assertEquals(0, appSheetOverflowCorrectionPx(28, 823, 851))
        // Split-screen top window: root ends above display bottom,
        // never pushed down.
        assertEquals(0, appSheetOverflowCorrectionPx(0, 425, 851))
        // 1px deadband: sub-pixel rounding does not churn state.
        assertEquals(28, appSheetOverflowCorrectionPx(28, 852, 851))
        // Unknown display bottom: keep current correction.
        assertEquals(28, appSheetOverflowCorrectionPx(28, 879, 0))
    }

    @Test fun `sheet bottom clearance floors at gesture bar height`() {
        // Dialog window reports no navigation inset (user's Samsung):
        // the floor keeps the footer off the gesture bar.
        assertEquals(20.dp, appSheetBottomClearance(0.dp))
        // Correctly reported inset wins, not stacked with the floor.
        assertEquals(28.dp, appSheetBottomClearance(28.dp))
        // Keyboard open: IME inset wins, no floor added on top.
        assertEquals(300.dp, appSheetBottomClearance(0.dp, 300.dp))
        assertEquals(300.dp, appSheetBottomClearance(28.dp, 300.dp))
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `short sheet content still opens at the compact detent height`() {
        rule.setContent {
            AppModalBottomSheet(onDismissRequest = {}, sheetState = rememberAppSheetState(),
                containerColor = Color.White, contentColor = Color.Black, tonalElevation = 0.dp,
                shape = RectangleShape, dragHandle = null) {
                Box(Modifier.fillMaxWidth().fillMaxHeight().testTag("short_sheet_body"))
            }
        }
        // 800dp window, 16dp top gap, no system-bar insets under
        // Robolectric: available 784, compact detent 65% = 509. The body
        // must measure the detent, not wrap the (empty) content — the
        // template editor opened visibly smaller than groups/users.
        val height = rule.onNodeWithTag("short_sheet_body")
            .fetchSemanticsNode().boundsInRoot.height
        assertTrue("body height $height should be the compact detent ~509",
            height in 505f..515f)
    }

    @Test fun `dialog and nested popup inherit the current density without multiplying it again`() {
        var percent by mutableIntStateOf(AppFontScale.DEFAULT_PERCENT)
        val deviceDensity = Density(density = 2f, fontScale = 1.25f)
        var root: Density? = null
        var dialog: Density? = null
        var popup: Density? = null
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides deviceDensity) {
                ProvideAppFontScale(percent) {
                    val rootDensity = LocalDensity.current
                    SideEffect { root = rootDensity }
                    AppDialog(onDismissRequest = {}) {
                        val dialogDensity = LocalDensity.current
                        SideEffect { dialog = dialogDensity }
                        Box {
                            Text("Anchor")
                            AppDropdownMenu(expanded = true, onDismissRequest = {}) {
                                val popupDensity = LocalDensity.current
                                SideEffect { popup = popupDensity }
                                Text("Menu item")
                            }
                        }
                    }
                }
            }
        }
        rule.runOnIdle {
            assertEquals(2f, root!!.density, 0.001f)
            assertEquals(1f, root!!.fontScale, 0.001f)
            assertSame(root, dialog)
            assertSame(root, popup)
            percent = 180
        }
        rule.runOnIdle {
            assertEquals(2f, root!!.density, 0.001f)
            assertEquals(1.8f, root!!.fontScale, 0.001f)
            assertSame(root, dialog)
            assertSame(root, popup)
            percent = 80
        }
        rule.runOnIdle {
            assertEquals(0.8f, root!!.fontScale, 0.001f)
            assertSame(root, dialog)
            assertSame(root, popup)
            percent = AppFontScale.SYSTEM_PERCENT
        }
        rule.runOnIdle {
            assertSame(deviceDensity, root)
            assertSame(root, dialog)
            assertSame(root, popup)
            percent = AppFontScale.DEFAULT_PERCENT
        }
        rule.runOnIdle {
            assertEquals(1f, root!!.fontScale, 0.001f)
            assertSame(root, dialog)
            assertSame(root, popup)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `modal windows follow app theme for status bar icons`() {
        var dark by mutableStateOf(true)
        var sheetOpen by mutableStateOf(true)
        var modalWindow: android.view.Window? = null
        rule.setContent {
            CompositionLocalProvider(LocalThemeState provides ThemeState(isDark = dark)) {
                val captureWindow: @androidx.compose.runtime.Composable () -> Unit = {
                    val view = LocalView.current
                    SideEffect { modalWindow = findDialogWindow(view) }
                    Text("Modal content")
                }
                if (sheetOpen) {
                    AppModalBottomSheet(onDismissRequest = {}, sheetState = rememberAppSheetState(),
                        containerColor = Color.White, contentColor = Color.Black, tonalElevation = 0.dp,
                        shape = RectangleShape, dragHandle = null) { captureWindow() }
                } else {
                    AppDialog(onDismissRequest = {}) { captureWindow() }
                }
            }
        }
        fun assertDarkIcons(expected: Boolean) {
            val window = checkNotNull(modalWindow)
            assertEquals(expected, WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
        }
        rule.runOnIdle { assertDarkIcons(false); dark = false }
        rule.runOnIdle { assertDarkIcons(true); sheetOpen = false }
        rule.runOnIdle { assertDarkIcons(true); dark = true }
        rule.runOnIdle { assertDarkIcons(false) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `sheet window is pinned to the display so the footer cannot run past the bottom`() {
        var modalWindow: android.view.Window? = null
        rule.setContent {
            AppModalBottomSheet(onDismissRequest = {}, sheetState = rememberAppSheetState(),
                containerColor = Color.White, contentColor = Color.Black, tonalElevation = 0.dp,
                shape = RectangleShape, dragHandle = null) {
                val view = LocalView.current
                SideEffect { modalWindow = findDialogWindow(view) }
                Text("Sheet content")
            }
        }
        rule.runOnIdle {
            val attrs = checkNotNull(modalWindow).attributes
            // Robolectric's window manager resolves MATCH_PARENT to the
            // display size in pixels in the attributes (360x800 under this
            // class's w360dp-h800dp qualifiers), so accept either form.
            // Gravity TOP (Compose's Dialog defaults to CENTER) and the
            // flags below are what prove the pin itself applied.
            assertTrue(
                attrs.width == android.view.WindowManager.LayoutParams.MATCH_PARENT ||
                    attrs.width == 360
            )
            assertTrue(
                attrs.height == android.view.WindowManager.LayoutParams.MATCH_PARENT ||
                    attrs.height == 800
            )
            assertEquals(
                android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL,
                attrs.gravity
            )
            assertEquals(
                0,
                attrs.flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            )
            assertEquals(
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                attrs.flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `bottom sheet content and handle inherit density as the size changes`() {
        var percent by mutableIntStateOf(AppFontScale.DEFAULT_PERCENT)
        val deviceDensity = Density(density = 2f, fontScale = 1.25f)
        var root: Density? = null
        var sheet: Density? = null
        var handle: Density? = null
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides deviceDensity) {
                ProvideAppFontScale(percent) {
                    val rootDensity = LocalDensity.current
                    SideEffect { root = rootDensity }
                    val state = rememberAppSheetState()
                    AppModalBottomSheet(
                        onDismissRequest = {},
                        sheetState = state,
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        tonalElevation = 0.dp,
                        shape = RectangleShape,
                        dragHandle = {
                            val handleDensity = LocalDensity.current
                            SideEffect { handle = handleDensity }
                            Text("Handle")
                        }
                    ) {
                        val sheetDensity = LocalDensity.current
                        SideEffect { sheet = sheetDensity }
                        Text("Sheet content")
                    }
                }
            }
        }
        rule.runOnIdle {
            assertEquals(2f, root!!.density, 0.001f)
            assertEquals(1f, root!!.fontScale, 0.001f)
            assertSame(root, sheet)
            assertSame(root, handle)
            percent = 180
        }
        rule.runOnIdle {
            assertEquals(2f, root!!.density, 0.001f)
            assertEquals(1.8f, root!!.fontScale, 0.001f)
            assertSame(root, sheet)
            assertSame(root, handle)
            percent = AppFontScale.SYSTEM_PERCENT
        }
        rule.runOnIdle {
            assertSame(deviceDensity, root)
            assertSame(root, sheet)
            assertSame(root, handle)
            percent = AppFontScale.DEFAULT_PERCENT
        }
        rule.runOnIdle {
            assertEquals(1f, root!!.fontScale, 0.001f)
            assertSame(root, sheet)
            assertSame(root, handle)
        }
    }
}
