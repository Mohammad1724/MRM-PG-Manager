package com.mrm.pgmanager.ui.screens

import android.content.Context
import com.mrm.pgmanager.data.api.PanelWriteUnconfirmedException
import com.mrm.pgmanager.data.api.SessionExpiredException
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.storage.SessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class UsersEditorSessionSafetyTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var store: SessionStore
    private val session = Session("https://panel.example.test", "old-token", "admin")
    private val other = Session("https://other.example.test", "other-token", "admin")

    @Before fun setUp() {
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("editor_session_safety", Context.MODE_PRIVATE) }
        context.getSharedPreferences("editor_session_safety", Context.MODE_PRIVATE).edit().clear().commit()
        store = SessionStore(context)
        store.save(session)
        PanelCache.clear()
    }

    @After fun tearDown() {
        PanelCache.clear()
        SessionStore.resetPrefsForTests()
    }

    @Test fun `old account unauthorized response cannot expire the new account`() {
        runTest {
            var expired = 0
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), { expired++ })
            val release = CompletableDeferred<Unit>()
            state.saveEditor { release.await(); throw SessionExpiredException() }
            runCurrent()
            assertTrue(state.editorSaving)
            store.save(other)
            release.complete(Unit)
            runCurrent()
            assertEquals(0, expired)
            assertEquals(other, store.read())
            assertNull(state.editorError)
            assertFalse(state.editorSaving)
        }
    }

    @Test fun `old account uncertain failure does not poison retained editor`() {
        runTest {
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            val release = CompletableDeferred<Unit>()
            state.saveEditor { release.await(); throw PanelWriteUnconfirmedException() }
            runCurrent()
            store.save(other)
            release.complete(Unit)
            runCurrent()
            assertFalse(state.editorWriteUnconfirmed)
            assertNull(state.editorError)
            assertFalse(state.editorSaving)
        }
    }

    @Test fun `current account uncertain write retains draft and blocks duplicate saves`() {
        runTest {
            var writes = 0
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            val user = PanelUser(7L, "alpha", "active", 0L, 0L, null, null)
            state.selectedUser = user
            state.createUser = true
            val release = CompletableDeferred<Unit>()
            state.saveEditor { writes++; release.await(); throw PanelWriteUnconfirmedException() }
            state.saveEditor { writes++ }
            runCurrent()
            assertEquals(1, writes)
            release.complete(Unit)
            runCurrent()
            assertTrue(state.editorWriteUnconfirmed)
            assertNotNull(state.editorError)
            assertEquals(user, state.selectedUser)
            assertTrue(state.createUser)
            assertFalse(state.editorSaving)
            state.saveEditor { writes++ }
            runCurrent()
            assertEquals(1, writes)
        }
    }

    @Test fun `late success for old account cannot commit or close its editor`() {
        runTest {
            var commits = 0
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            state.onEditorCommitted = { commits++ }
            state.createUser = true
            val release = CompletableDeferred<Unit>()
            state.saveEditor { release.await() }
            runCurrent()
            store.save(other)
            release.complete(Unit)
            runCurrent()
            assertEquals(0, commits)
            assertTrue(state.createUser)
            assertEquals(0L, state.editorCommitVersion)
            assertFalse(state.editorSaving)
        }
    }

    @Test fun `current account unauthorized response still requests reauthentication`() {
        runTest {
            var expired = 0
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), { expired++ })
            state.saveEditor { throw SessionExpiredException() }
            runCurrent()
            assertEquals(1, expired)
            assertNotNull(state.editorError)
            assertFalse(state.editorSaving)
        }
    }
}
