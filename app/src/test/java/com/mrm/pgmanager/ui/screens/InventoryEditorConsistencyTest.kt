package com.mrm.pgmanager.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.mrm.pgmanager.ui.components.LocalChoiceWindow
import com.mrm.pgmanager.ui.components.TestChoiceWindow
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.GroupDetail
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.EditorPageHost
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Actual forms and page host; callbacks are controlled, with no live panel. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InventoryEditorConsistencyTest {
    @get:Rule val rule = createComposeRule()
    private fun str(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private val confirmationWindow = TestChoiceWindow()

    private fun render(content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalChoiceWindow provides confirmationWindow) {
                Box(Modifier.size(360.dp, 800.dp)) {
                    content()
                    confirmationWindow.Overlay()
                }
            }
        }
    }


    /**
     * The discard confirmation is composed in the activity root via
     * TestChoiceWindow.Overlay while the editor lives in the sheet's Dialog
     * window. Opening it is therefore a cross-window composition + layout:
     * a single waitForIdle after the Close click can return before the
     * overlay node is placed (absent, or present with zero bounds), which
     * is exactly how both discard tests failed. Poll until the message is
     * actually laid out, then assert displayed as before — no weaker check.
     */
    private fun awaitDiscardMessage(): androidx.compose.ui.test.SemanticsNodeInteraction {
        val messageText = str(R.string.ui_discard_changes_message)
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText(messageText).fetchSemanticsNodes()
                .any { it.boundsInRoot.height > 0f && it.boundsInRoot.width > 0f }
        }
        return rule.onNodeWithText(messageText).assertIsDisplayed()
    }

    @Before fun setUp() {
        MotionPrefs.reduceMotion = true
        // The discard confirmation wraps LiquidGlassTheme, which builds a
        // SessionStore; Robolectric has no AndroidKeyStore, so seed plain
        // SharedPreferences like the other editor tests (Host/Core).
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("inventory_editor_consistency_test", Context.MODE_PRIVATE) }
    }

    @After fun tearDown() {
        MotionPrefs.reduceMotion = false
        SessionStore.resetPrefsForTests()
    }


    private fun bodyUpSwipe(body: androidx.compose.ui.test.SemanticsNodeInteraction) {
        body.performTouchInput {
            swipe(Offset(center.x, height * 0.80f),
                  Offset(center.x, height * 0.20f),
                  durationMillis = 240)
        }
    }

    private fun bodyDownSwipe(body: androidx.compose.ui.test.SemanticsNodeInteraction, fraction: Float = 0.75f) {
        body.performTouchInput {
            swipe(Offset(center.x, height * 0.20f),
                  Offset(center.x, height * fraction),
                  durationMillis = 240)
        }
    }

    @Test fun `group dirty Close asks before closing and cancel preserves the draft`() {
        var closed = false
        render {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(),
                    onDismiss = { closed = true }, onSave = { _, _, _, _ -> error("Unexpected save") })
            }
        }
        rule.onNodeWithText("Original group").performTextReplacement("Changed group")
        rule.onNodeWithTag("editor_sheet_close").performClick()
        val message = try {
            awaitDiscardMessage()
        } catch (failure: AssertionError) {
            throw AssertionError("Discard confirmation missing; closed=$closed; tree=" +
                rule.onRoot(useUnmergedTree = true).printToString(), failure)
        }
        assertTrue("Discard message must have nonzero rendered bounds",
            message.fetchSemanticsNode().boundsInRoot.height > 0f)
        rule.onAllNodesWithText(str(R.string.cancel)).onLast().performClick()
        rule.onNodeWithText("Changed group").assertIsDisplayed()
        rule.runOnIdle { assertFalse(closed) }
    }

    @Test fun `long group form scrolls to the disable control while save stays visible`() {
        render {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("Tag 1")),
                    availableInbounds = (1..24).map { "Tag $it" }, existingNames = emptyList(),
                    onDismiss = {}, onSave = { _, _, _, _ -> error("Unexpected save") })
            }
        }
        val save = rule.onNodeWithText(str(R.string.save_changes)).assertIsDisplayed()
        val body = rule.onNodeWithTag("editor_sheet_scroll")
        repeat(8) { bodyUpSwipe(body) }
        rule.waitForIdle()
        val disable = rule.onNodeWithText(str(R.string.group_is_disabled_label)).assertIsDisplayed()
        val footer = rule.onNodeWithTag("editor_sheet_footer").fetchSemanticsNode().boundsInRoot
        assertTrue(disable.fetchSemanticsNode().boundsInRoot.bottom <= footer.top)
        // Long form: footer anchored inside the sheet body, never past
        // the visible bottom of the 800dp viewport.
        assertTrue("footer bottom ${footer.bottom} past viewport", footer.bottom <= 800f)
        disable.performTouchInput { click() }.assertIsOn()
        save.assertIsDisplayed()
    }

    @Test fun `short group form footer anchors to the sheet bottom not the content bottom`() {
        render {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(),
                    onDismiss = {}, onSave = { _, _, _, _ -> error("Unexpected save") })
            }
        }
        rule.onNodeWithText(str(R.string.save_changes)).assertIsDisplayed()
        val footer = rule.onNodeWithTag("editor_sheet_footer").fetchSemanticsNode().boundsInRoot
        // Compact detent body is min-height sized; the scaffold fills it,
        // so the footer sits at the sheet bottom (800dp viewport, no
        // system-bar insets under Robolectric), not mid-sheet with empty
        // detent space below it.
        assertTrue("footer bottom ${footer.bottom} not at sheet bottom", footer.bottom > 750f)
        assertTrue("footer bottom ${footer.bottom} past viewport", footer.bottom <= 800f)
    }

    @Test fun `group save locks fields and a failure retains the edited values`() {
        var result: ((String?, Boolean) -> Unit)? = null
        render {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(), onDismiss = {},
                    onSave = { name, _, _, callback -> assertEquals("Changed group", name); result = callback })
            }
        }
        rule.onNodeWithText("Original group").performTextReplacement("Changed group")
        rule.onNodeWithText(str(R.string.save_changes)).performClick()
        rule.onNodeWithText("Changed group").assertIsNotEnabled()
        rule.runOnIdle { requireNotNull(result).invoke("Controlled failure", false) }
        rule.onNodeWithText("Controlled failure").assertIsDisplayed()
        rule.onNodeWithText("Changed group").assertIsDisplayed()
    }

    @Test fun `long user template keeps Save visible in a short viewport and can remove a missing group before saving`() {
        var saved: UserTemplateItem? = null
        render {
            Box(Modifier.size(320.dp, 480.dp)) {
                EditorPageHost {
                    UserTemplateEditorPage(initialSeed = UserTemplateItem(id = 4, name = "Original template", groupIds = listOf(5, 999)),
                        availableGroups = (5..20).map { Group(id = it, name = "Group $it") }, onDismiss = {},
                        onSave = { draft, _ -> saved = draft })
                }
            }
        }
        rule.onNodeWithText("Original template").performTextReplacement("Changed template")
        val bodyTemplate = rule.onNodeWithTag("editor_sheet_scroll")
        repeat(8) { bodyUpSwipe(bodyTemplate) }
        rule.waitForIdle()
        val missingGroup = rule.onNodeWithText("#999").assertIsDisplayed()
        missingGroup.performTouchInput { click() }
        rule.onNodeWithText(str(R.string.save_changes)).assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals("Changed template", saved?.name)
            assertEquals(listOf(5), saved?.groupIds)
        }
    }

    @Test fun `create template sheet asks before discarding and keeps the draft after cancel`() {
        var closed = false
        render {
            EditorPageHost {
                UserTemplateEditorPage(initialSeed = UserTemplateItem(id = 0, name = ""),
                    availableGroups = listOf(Group(id = 5, name = "Group")), onDismiss = { closed = true },
                    onSave = { _, _ -> error("Unexpected save") })
            }
        }
        rule.onNodeWithText(str(R.string.template_name_hint)).performTextReplacement("New template")
        rule.onNodeWithTag("editor_sheet_close").performClick()
        awaitDiscardMessage()
        rule.onAllNodesWithText(str(R.string.cancel)).onLast().performClick()
        rule.onNodeWithText("New template").assertIsDisplayed()
        rule.runOnIdle { assertFalse(closed) }
    }

    @Test fun `two quick downward swipes in group body scroll without dismissing`() {
        var dismissed = ""
        render {
            GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("Tag 1")),
                availableInbounds = (1..24).map { "Tag $it" }, existingNames = emptyList(),
                onDismiss = { dismissed = dismissStack() }, onSave = { _, _, _, _ -> error("Unexpected save") })
        }
        assertQuickDownSwipesStayInEditor("Original group") { dismissed }
    }

    @Test fun `two quick downward swipes in template body scroll without dismissing`() {
        var dismissed = ""
        render {
            UserTemplateEditorPage(initialSeed = UserTemplateItem(id = 4, name = "Original template", groupIds = listOf(5)),
                availableGroups = (5..24).map { Group(id = it, name = "Group $it") },
                onDismiss = { dismissed = dismissStack() }, onSave = { _, _ -> error("Unexpected save") })
        }
        assertQuickDownSwipesStayInEditor("Original template") { dismissed }
    }

    @Test fun `group sheet grows before scrolling and shrinks only after returning to the top`() {
        render {
            GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("Tag 1")),
                availableInbounds = (1..24).map { "Tag $it" }, existingNames = emptyList(),
                onDismiss = { error("Body scroll dismissed the group sheet") }, onSave = { _, _, _, _ -> error("Unexpected save") })
        }
        val close = rule.onNodeWithTag("editor_sheet_close").assertIsDisplayed()
        val body = rule.onNodeWithTag("editor_sheet_scroll")
        val compactTop = close.fetchSemanticsNode().boundsInRoot.top
        // The approved order: the first upward finger swipe lifts the sheet live under the finger.
        bodyUpSwipe(body)
        rule.waitForIdle()
        val expandedTop = close.fetchSemanticsNode().boundsInRoot.top
        assertTrue("The upward drag should grow the sheet", expandedTop < compactTop)
        // More upward swipes scroll the body toward its end; the sheet stays tall.
        repeat(6) { bodyUpSwipe(body) }
        rule.waitForIdle()
        val afterScrollTop = close.fetchSemanticsNode().boundsInRoot.top
        // Scrolling back from the middle neither moves the sheet nor dismisses it.
        repeat(2) { bodyDownSwipe(body) }
        rule.waitForIdle()
        assertEquals(afterScrollTop, close.fetchSemanticsNode().boundsInRoot.top)
        // Scroll all the way back to the top; downward swipes there collapse the sheet.
        repeat(12) { bodyDownSwipe(body) }
        rule.waitForIdle()
        repeat(6) { bodyDownSwipe(body) }
        rule.waitForIdle()
        assertEquals(compactTop, close.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top)
    }

    private fun dismissStack(): String = Throwable().stackTrace
        .take(18).joinToString(" | ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }

    private fun assertQuickDownSwipesStayInEditor(name: String, dismissed: () -> String) {
        val close = rule.onNodeWithTag("editor_sheet_close").assertIsDisplayed()
        val originalBounds = close.fetchSemanticsNode().boundsInRoot
        val body = rule.onNodeWithTag("editor_sheet_scroll")
        body.performTouchInput {
            val from = Offset(center.x, height * 0.15f)
            val to = Offset(center.x, height * 0.82f)
            swipe(from, to, durationMillis = 95)
            advanceEventTime(25)
            swipe(from, to, durationMillis = 95)
        }
        rule.runOnIdle { assertTrue("dismissed via: ${dismissed()}", dismissed().isEmpty()) }
        assertEquals(originalBounds, close.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        rule.onNodeWithText(name).assertIsDisplayed()
    }

    @Test fun `unconfirmed group save blocks a second submission but leaves Back available`() {
        var calls = 0
        render {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(), onDismiss = {},
                    onSave = { _, _, _, callback -> calls++; callback("Unconfirmed", true) })
            }
        }
        rule.onNodeWithText("Original group").performTextReplacement("Changed group")
        rule.onNodeWithText(str(R.string.save_changes)).performClick()
        rule.onNodeWithText(str(R.string.save_changes)).assertIsNotEnabled()
        rule.onNodeWithText("Changed group").assertIsNotEnabled()
        rule.onNodeWithTag("editor_sheet_close").assertIsDisplayed()
        rule.runOnIdle { assertEquals(1, calls) }
    }
    @Test fun `group draft survives composition recreation in session RAM`() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(), onDismiss = {},
                    onSave = { _, _, _, _ -> error("Unexpected save") })
            }
        }
        rule.onNodeWithText("Original group").performTextReplacement("Retained group")
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Retained group").assertIsDisplayed()
    }
}
