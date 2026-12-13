package com.mrm.pgmanager.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.Session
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
class AccountSwitchConfirmTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var store: SessionStore
    private val active = Session("https://a.example", "tok-a", "alice")
    private val other = Session("https://b.example", "tok-b", "bob")

    @Before fun setUp() {
        MotionPrefs.reduceMotion = true
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("account_switch_test", Context.MODE_PRIVATE) }
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("account_switch_test", Context.MODE_PRIVATE).edit().clear().commit()
        store = SessionStore(context)
        store.save(active)
        store.saveAccounts(listOf(active, other))
    }

    @After fun tearDown() {
        SessionStore.resetPrefsForTests()
        MotionPrefs.reduceMotion = false
    }

    @Test fun `tapping connect does not write the active account before confirmation`() {
        var requested: Session? = null
        rule.setContent {
            val scope = rememberCoroutineScope()
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ConnectionSection(
                    session = active,
                    store = store,
                    scope = scope,
                    onSwitchAccount = { requested = it },
                    onAddAccount = {}
                )
            }
        }
        val connectLabel = RuntimeEnvironment.getApplication().getString(R.string.set_conn_connect)
        rule.onNodeWithText(connectLabel).performScrollTo().performClick()
        rule.runOnIdle {
            // The request reached the host (which may still ask to discard
            // an unsaved panel draft), but storage still points at the
            // current account: cancelling the confirm changes nothing.
            assertEquals(other, requested)
            assertEquals(active, store.read())
        }
    }
}
