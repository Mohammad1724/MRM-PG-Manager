package com.mrm.pgmanager.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.GroupDetail
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.EditorPageHost
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Before fun setUp() {
        // The discard confirmation wraps LiquidGlassTheme, which builds a
        // SessionStore; Robolectric has no AndroidKeyStore, so seed plain
        // SharedPreferences like the other editor tests (Host/Core).
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("inventory_editor_consistency_test", Context.MODE_PRIVATE) }
    }

    @After fun tearDown() {
        SessionStore.resetPrefsForTests()
    }

    @Test fun `group dirty Back asks before closing and cancel preserves the draft`() {
        var closed = false
        rule.setContent {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(),
                    onDismiss = { closed = true }, onSave = { _, _, _, _ -> error("Unexpected save") })
            }
        }
        rule.onNodeWithText("Original group").performTextReplacement("Changed group")
        rule.onNodeWithContentDescription(str(R.string.cd_back)).performClick()
        // Diagnostic: on failure report (in <900 chars, the annotation cap) whether
        // the editor took the clean path (closed without asking), whether the text
        // replacement actually landed, and where the dialog nodes are.
        fun probe(label: String, find: () -> SemanticsNodeInteraction): String =
            runCatching { find().fetchSemanticsNode() }.fold(
                onSuccess = { "$label@${it.boundsInRoot}" },
                onFailure = { "$label=MISSING" }
            )
        val message = rule.onNodeWithText(str(R.string.ui_discard_changes_message))
        val shown = runCatching { message.assertIsDisplayed() }
        if (shown.isFailure) {
            val diag = "closed=$closed rm=${MotionPrefs.reduceMotion} | " +
                probe("msg") { rule.onNodeWithText(str(R.string.ui_discard_changes_message)) } + " " +
                probe("title") { rule.onNodeWithText(str(R.string.host_editor_discard_title)) } + " " +
                probe("orig") { rule.onNodeWithText("Original group") } + " " +
                probe("changed") { rule.onNodeWithText("Changed group") } + " " +
                probe("root") { rule.onRoot() }
            throw AssertionError(diag, shown.exceptionOrNull())
        }
        rule.onAllNodesWithText(str(R.string.cancel)).onLast().performClick()
        rule.onNodeWithText("Changed group").assertIsDisplayed()
        rule.runOnIdle { assertFalse(closed) }
    }

    @Test fun `group save locks fields and a failure retains the edited values`() {
        var result: ((String, Boolean) -> Unit)? = null
        rule.setContent {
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

    @Test fun `long user template keeps Save visible in a short viewport and submits all fields`() {
        var saved: UserTemplateItem? = null
        rule.setContent {
            Box(Modifier.size(320.dp, 480.dp)) {
                EditorPageHost {
                    UserTemplateEditorPage(initialSeed = UserTemplateItem(id = 4, name = "Original template", groupIds = listOf(5)),
                        availableGroups = listOf(Group(id = 5, name = "Group")), onDismiss = {},
                        onSave = { draft, _ -> saved = draft })
                }
            }
        }
        rule.onNodeWithText("Original template").performTextReplacement("Changed template")
        rule.onNodeWithText(str(R.string.save_changes)).assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals("Changed template", saved?.name)
            assertEquals(listOf(5), saved?.groupIds)
        }
    }

    @Test fun `unconfirmed group save blocks a second submission but leaves Back available`() {
        var calls = 0
        rule.setContent {
            EditorPageHost {
                GroupEditorPage(initialSeed = GroupDetail(id = 4, name = "Original group", inboundTags = listOf("tag")),
                    availableInbounds = listOf("tag"), existingNames = emptyList(), onDismiss = {},
                    onSave = { _, _, _, callback -> calls++; callback("Unconfirmed", true) })
            }
        }
        rule.onNodeWithText(str(R.string.save_changes)).performClick()
        rule.onNodeWithText(str(R.string.save_changes)).assertIsNotEnabled()
        rule.onNodeWithText("Original group").assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.cd_back)).assertIsDisplayed()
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
