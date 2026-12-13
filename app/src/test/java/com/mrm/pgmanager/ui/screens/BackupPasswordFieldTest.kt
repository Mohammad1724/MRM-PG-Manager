package com.mrm.pgmanager.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class BackupPasswordFieldTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var store: SessionStore

    @Before fun setUp() {
        MotionPrefs.reduceMotion = true
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("backup_password_field_test", Context.MODE_PRIVATE) }
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("backup_password_field_test", Context.MODE_PRIVATE).edit().clear().commit()
        store = SessionStore(context)
    }

    @After fun tearDown() {
        SessionStore.resetPrefsForTests()
        MotionPrefs.reduceMotion = false
    }

    @Test fun `long backup password is masked and stored only on explicit save`() {
        val password = "a".repeat(70) + "-suffix"
        var pendingAuth: (() -> Unit)? = null
        rule.setContent {
            val scope = rememberCoroutineScope()
            Column(Modifier.verticalScroll(rememberScrollState())) {
                BackupSection(
                    store = store, scope = scope, appVersion = "test", onRequestRestore = {},
                    onAuthenticatePasswordChange = { pendingAuth = it }
                )
            }
        }
        val label = RuntimeEnvironment.getApplication().getString(R.string.set_bk_password)
        val field = rule.onNodeWithContentDescription(label).performScrollTo()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        field.performTextInput(password)
        val displayed = field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        // تایپ به‌تنهایی ذخیره نمی‌کند؛ ذخیره صریح است.
        rule.runOnIdle {
            assertEquals("", store.readBackupPassword())
            assertEquals("•".repeat(password.length), displayed)
        }
        val saveLabel = RuntimeEnvironment.getApplication().getString(R.string.set_bk_password_save)
        // ذخیره بدون تأییدِ همسان ممکن نیست (مرحله ۶): دکمه غیرفعال است و
        // راهنمای عدم‌تطابق دیده می‌شود تا کاربر بداند چرا.
        val mismatch = RuntimeEnvironment.getApplication().getString(R.string.set_bk_password_mismatch)
        rule.onNodeWithText(mismatch).performScrollTo().assertExists()
        // clickable semantics merge the label into the button node itself
        // (role + disabled live there), so assert on the text node directly;
        // onParent() would climb to the scroll container.
        rule.onNodeWithText(saveLabel).performScrollTo().assertIsNotEnabled()
        rule.runOnIdle { assertEquals("", store.readBackupPassword()) }
        val confirmLabel = RuntimeEnvironment.getApplication().getString(R.string.set_bk_password_confirm)
        rule.onNodeWithContentDescription(confirmLabel).performScrollTo().performTextInput(password)
        rule.onNodeWithText(saveLabel).performScrollTo().assertIsEnabled()
        rule.onNodeWithText(saveLabel).performClick()
        // Save is gated on authentication: nothing is stored until the
        // prompt succeeds.
        rule.runOnIdle {
            assertEquals("", store.readBackupPassword())
            pendingAuth?.invoke()
        }
        rule.runOnIdle { assertEquals(password, store.readBackupPassword()) }
        // The field clears after saving: the stored password is never
        // shown back, and removing it is gated the same way.
        val cleared = rule.onNodeWithContentDescription(label).performScrollTo()
            .fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals("", cleared)
        val removeLabel = RuntimeEnvironment.getApplication().getString(R.string.set_bk_password_remove)
        rule.onNodeWithText(removeLabel).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(password, store.readBackupPassword()) }
        rule.runOnIdle { pendingAuth?.invoke() }
        rule.runOnIdle { assertEquals("", store.readBackupPassword()) }
    }

    @Test fun `saved backup password is never prefilled into the field`() {
        store.saveBackupPassword("already-saved-secret")
        rule.setContent {
            val scope = rememberCoroutineScope()
            Column(Modifier.verticalScroll(rememberScrollState())) {
                BackupSection(
                    store = store, scope = scope, appVersion = "test", onRequestRestore = {},
                    onAuthenticatePasswordChange = { }
                )
            }
        }
        val label = RuntimeEnvironment.getApplication().getString(R.string.set_bk_password)
        val displayed = rule.onNodeWithContentDescription(label).performScrollTo()
            .fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals("", displayed)
    }
}
