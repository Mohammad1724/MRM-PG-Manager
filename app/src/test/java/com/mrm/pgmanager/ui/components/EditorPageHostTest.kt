package com.mrm.pgmanager.ui.components

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class EditorPageHostTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var back: OnBackPressedDispatcher
    private val hidden = SemanticsMatcher.keyIsDefined(SemanticsProperties.InvisibleToUser)

    private fun render(content: @Composable () -> Unit) {
        rule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            Box(Modifier.fillMaxSize().testTag("activity")) { content() }
        }
    }

    @Test fun `page replaces visible shell and back restores same composed list`() {
        var editing by mutableStateOf(false)
        var baseCompositions = 0
        render {
            EditorPageHost {
                remember { baseCompositions++; Any() }
                Text("Manage Panel - tabs - list", Modifier.testTag("shell"))
                if (editing) AppEditorPage(onBack = { editing = false }) {
                    Text("Edit Admin", Modifier.testTag("editor"))
                }
            }
        }
        rule.runOnIdle { editing = true }
        rule.onNodeWithTag("shell").assert(hasAnyAncestor(hidden))
        rule.onNodeWithTag("editor").assertIsDisplayed()
        val activity = rule.onNodeWithTag("activity").fetchSemanticsNode().boundsInRoot
        val page = rule.onNodeWithTag("editor_page_surface").fetchSemanticsNode().boundsInRoot
        assertEquals(activity, page)
        rule.runOnIdle { back.onBackPressed() }
        rule.onNodeWithTag("editor").assertDoesNotExist()
        rule.onNodeWithTag("shell").assertIsDisplayed()
        rule.runOnIdle { assertEquals(1, baseCompositions) }
    }

    @Test fun `nested page back preserves parent draft and restores parent first`() {
        var parent by mutableStateOf(true)
        var child by mutableStateOf(false)
        var draft by mutableStateOf("before")
        render {
            EditorPageHost {
                if (parent) AppEditorPage(onBack = { parent = false }) {
                    val initialDraft = remember { draft }
                    Text("Parent $initialDraft", Modifier.testTag("parent"))
                    if (child) AppEditorPage(onBack = { child = false }) {
                        Text("Child", Modifier.testTag("child"))
                    }
                }
            }
        }
        rule.onNodeWithTag("parent").assertIsDisplayed()
        rule.runOnIdle { child = true; draft = "changed externally" }
        rule.onNodeWithTag("parent").assert(hasAnyAncestor(hidden))
        rule.onNodeWithTag("child").assertIsDisplayed()
        rule.runOnIdle { back.onBackPressed() }
        rule.onNodeWithText("Parent before").assertIsDisplayed()
        rule.runOnIdle { assertTrue(parent); assertFalse(child); back.onBackPressed() }
        rule.onNodeWithTag("parent").assertDoesNotExist()
    }

    @Test fun `back uses latest busy and dirty guards without losing page`() {
        var open by mutableStateOf(true)
        var busy by mutableStateOf(false)
        var dirty by mutableStateOf(false)
        var discard by mutableStateOf(false)
        render {
            EditorPageHost {
                if (open) AppEditorPage(onBack = {
                    if (!busy) { if (dirty) discard = true else open = false }
                }) { Text("Draft", Modifier.testTag("draft")) }
            }
        }
        rule.runOnIdle { busy = true; dirty = true }
        rule.runOnIdle { back.onBackPressed(); assertFalse(discard); assertTrue(open) }
        rule.runOnIdle { busy = false }
        rule.runOnIdle { back.onBackPressed(); assertTrue(discard); assertTrue(open) }
        rule.onNodeWithTag("draft").assertIsDisplayed()
        rule.runOnIdle { dirty = false }
        rule.runOnIdle { back.onBackPressed() }
        rule.onNodeWithTag("draft").assertDoesNotExist()
    }

    @Test fun `session replacement disposes pages and does not expose old content`() {
        var session by mutableStateOf(1)
        var editing by mutableStateOf(true)
        render {
            key(session) {
                EditorPageHost {
                    Text("Account $session", Modifier.testTag("account"))
                    if (editing) AppEditorPage(onBack = { editing = false }) { Text("Sensitive draft") }
                }
            }
        }
        rule.onNodeWithText("Sensitive draft").assertIsDisplayed()
        rule.runOnIdle { session = 2; editing = false }
        rule.onNodeWithText("Sensitive draft").assertDoesNotExist()
        rule.onNodeWithText("Account 2").assertIsDisplayed()
        rule.onNodeWithTag("editor_page_surface").assertDoesNotExist()
    }

    @Test fun `page retains caller locals and back has a 48dp target`() {
        var open by mutableStateOf(true)
        val marker = androidx.compose.runtime.staticCompositionLocalOf { "default" }
        var inherited: String? = null
        render {
            EditorPageHost {
                CompositionLocalProvider(marker provides "caller") {
                    if (open) AppEditorPage(onBack = { open = false }) {
                        inherited = marker.current
                        PGBackButton(onClick = { open = false }, modifier = Modifier.testTag("back"))
                    }
                }
            }
        }
        rule.onNodeWithTag("back").assertIsDisplayed().assertHeightIsEqualTo(48.dp)
            .assertWidthIsEqualTo(48.dp).performClick()
        rule.runOnIdle { assertEquals("caller", inherited); assertFalse(open) }
        rule.onNodeWithTag("editor_page_surface").assertDoesNotExist()
    }

    @Test fun `one back tap closes editor and covered base clickable does not steal it`() {
        var open by mutableStateOf(true)
        var baseClicks = 0
        render {
            EditorPageHost {
                // Clickable in the covered base tree overlapping the editor's
                // back-button position (pager pages/tab bars sit there in
                // production). It must not consume the editor's tap.
                Box(Modifier.size(160.dp).testTag("base_button").clickable { baseClicks++ })
                if (open) AppEditorPage(onBack = { open = false }) {
                    PGBackButton(onClick = { open = false }, modifier = Modifier.testTag("back"))
                }
            }
        }
        rule.onNodeWithTag("back").performClick()
        rule.runOnIdle { assertFalse(open); assertEquals(0, baseClicks) }
        rule.onNodeWithTag("editor_page_surface").assertDoesNotExist()
    }

    @Test fun `one back tap on nested editor closes only the child`() {
        var parent by mutableStateOf(true)
        var child by mutableStateOf(true)
        render {
            EditorPageHost {
                if (parent) AppEditorPage(onBack = { parent = false }) {
                    PGBackButton(onClick = { parent = false }, modifier = Modifier.testTag("parent_back"))
                    Text("Parent", Modifier.testTag("parent"))
                    if (child) AppEditorPage(onBack = { child = false }) {
                        PGBackButton(onClick = { child = false }, modifier = Modifier.testTag("child_back"))
                        Text("Child", Modifier.testTag("child"))
                    }
                }
            }
        }
        rule.onNodeWithTag("child_back").performClick()
        rule.runOnIdle { assertFalse(child); assertTrue(parent) }
        rule.onNodeWithTag("parent").assertIsDisplayed()
        rule.onNodeWithTag("parent_back").performClick()
        rule.runOnIdle { assertFalse(parent) }
    }

    @Test fun `one back tap on dirty editor opens discard dialog`() {
        var open by mutableStateOf(true)
        var discard by mutableStateOf(false)
        render {
            EditorPageHost {
                Box(Modifier.size(160.dp).clickable { })
                if (open) AppEditorPage(onBack = { discard = true }) {
                    PGBackButton(onClick = { discard = true }, modifier = Modifier.testTag("back"))
                    if (discard) Text("Discard changes?", Modifier.testTag("discard_dialog"))
                }
            }
        }
        rule.onNodeWithTag("back").performClick()
        rule.runOnIdle { assertTrue(discard); assertTrue(open) }
        rule.onNodeWithTag("discard_dialog").assertIsDisplayed()
    }

    @Test fun `duplicate registration of same editor never stacks and one touch closes it`() {
        var open by mutableStateOf(true)
        var baseClicks = 0
        render {
            EditorPageHost {
                Box(Modifier.size(160.dp).testTag("base_button").clickable { baseClicks++ })
                if (open) {
                    // Same editor composed twice (pager slots / duplicate
                    // call sites): the second registration must replace
                    // the first, not stack an identical page under it.
                    AppEditorPage(onBack = { open = false }, key = "host-editor") {
                        PGBackButton(onClick = { open = false }, modifier = Modifier.testTag("back_copy"))
                        Text("Copy", Modifier.testTag("copy"))
                    }
                    AppEditorPage(onBack = { open = false }, key = "host-editor") {
                        PGBackButton(onClick = { open = false }, modifier = Modifier.testTag("back"))
                        Text("Editor", Modifier.testTag("editor"))
                    }
                }
            }
        }
        rule.onNodeWithTag("editor").assertIsDisplayed()
        rule.onNodeWithTag("copy").assertDoesNotExist()
        // Real touch dispatch, not semantics performClick: hit testing and
        // pointer passes are exactly what failed on device.
        rule.onNodeWithTag("back").performTouchInput { click(center) }
        rule.runOnIdle { assertFalse(open); assertEquals(0, baseClicks) }
        rule.onNodeWithTag("editor_page_surface").assertDoesNotExist()
    }

    @Test fun `one real touch on nested distinct editors closes only the child`() {
        var parent by mutableStateOf(true)
        var child by mutableStateOf(true)
        render {
            EditorPageHost {
                Box(Modifier.size(160.dp).clickable { })
                if (parent) AppEditorPage(onBack = { parent = false }, key = "core-editor") {
                    PGBackButton(onClick = { parent = false }, modifier = Modifier.testTag("parent_back"))
                    Text("Parent", Modifier.testTag("parent"))
                    if (child) AppEditorPage(onBack = { child = false }, key = "core-inbound") {
                        PGBackButton(onClick = { child = false }, modifier = Modifier.testTag("child_back"))
                        Text("Child", Modifier.testTag("child"))
                    }
                }
            }
        }
        rule.onNodeWithTag("child_back").performTouchInput { click(center) }
        rule.runOnIdle { assertFalse(child); assertTrue(parent) }
        rule.onNodeWithTag("parent").assertIsDisplayed()
        rule.onNodeWithTag("parent_back").performTouchInput { click(center) }
        rule.runOnIdle { assertFalse(parent) }
        rule.onNodeWithTag("editor_page_surface").assertDoesNotExist()
    }

    @Test fun `one real touch on dirty editor opens discard dialog once`() {
        var open by mutableStateOf(true)
        var discardCount = 0
        var discard by mutableStateOf(false)
        render {
            EditorPageHost {
                Box(Modifier.size(160.dp).clickable { })
                if (open) AppEditorPage(
                    onBack = { discardCount++; discard = true },
                    key = "host-editor"
                ) {
                    PGBackButton(
                        onClick = { discardCount++; discard = true },
                        modifier = Modifier.testTag("back")
                    )
                    if (discard) Text("Discard changes?", Modifier.testTag("discard_dialog"))
                }
            }
        }
        rule.onNodeWithTag("back").performTouchInput { click(center) }
        rule.runOnIdle {
            assertEquals(1, discardCount)
            assertTrue(discard)
            assertTrue(open)
        }
        rule.onNodeWithTag("discard_dialog").assertIsDisplayed()
    }

    @Test fun `editor enter slide sign follows layout direction`() {
        // Forward side: LTR enters from the right, RTL from the left —
        // same contract as the Manage Panel hub switch.
        assertEquals(1, editorPageSlideSign(isRtl = false))
        assertEquals(-1, editorPageSlideSign(isRtl = true))
    }

    @Test fun `predictive back transform clamps and honours reduce motion`() {
        assertEquals(1f, editorPredictiveScale(0f, reduceMotion = false), 0.001f)
        assertEquals(0.92f, editorPredictiveScale(1f, reduceMotion = false), 0.001f)
        assertEquals(0.92f, editorPredictiveScale(2f, reduceMotion = false), 0.001f)
        assertEquals(0.06f, editorPredictiveTranslationFraction(1f, reduceMotion = false), 0.001f)
        assertEquals(0f, editorPredictiveTranslationFraction(-1f, reduceMotion = false), 0.001f)
        // Reduce-motion: the page does not move under the gesture at all.
        assertEquals(1f, editorPredictiveScale(1f, reduceMotion = true), 0.001f)
        assertEquals(0f, editorPredictiveTranslationFraction(1f, reduceMotion = true), 0.001f)
    }
}
