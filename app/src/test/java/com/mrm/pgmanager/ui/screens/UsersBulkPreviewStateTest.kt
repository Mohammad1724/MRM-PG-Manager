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
class UsersBulkPreviewStateTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var store: SessionStore
    private val session = Session("https://panel.example.test", "old-token", "admin")
    private val other = Session("https://other.example.test", "other-token", "admin")

    @Before fun setUp() {
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("bulk_preview_safety", Context.MODE_PRIVATE) }
        context.getSharedPreferences("bulk_preview_safety", Context.MODE_PRIVATE).edit().clear().commit()
        store = SessionStore(context)
        store.save(session)
        PanelCache.clear()
    }

    @After fun tearDown() {
        PanelCache.clear()
        SessionStore.resetPrefsForTests()
    }

    @Test fun `late canceled preview cannot overwrite the newer count`() {
        runTest {
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            val old = CompletableDeferred<Int>()
            val fresh = CompletableDeferred<Int>()
            state.loadBulkPreview("days", setOf(1L)) { _, _, _ ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { old.await() }
            }
            runCurrent()
            state.loadBulkPreview("data", setOf(2L)) { _, _, _ -> fresh.await() }
            runCurrent()
            old.complete(99)
            runCurrent()
            assertTrue(state.bulkPreviewLoading)
            assertNull(state.bulkPreviewCount)
            fresh.complete(2)
            runCurrent()
            assertEquals(2, state.bulkPreviewCount)
            assertFalse(state.bulkPreviewLoading)
        }
    }

    @Test fun `dismissed preview cannot repopulate the closed form`() {
        runTest {
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            val release = CompletableDeferred<Int>()
            state.loadBulkPreview("days", setOf(1L)) { _, _, _ ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { release.await() }
            }
            runCurrent()
            state.cancelBulkPreview()
            release.complete(8)
            runCurrent()
            assertNull(state.bulkPreviewCount)
            assertFalse(state.bulkPreviewLoading)
        }
    }

    @Test fun `account switch suppresses both preview errors and results`() {
        runTest {
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            val release = CompletableDeferred<Int>()
            state.loadBulkPreview("days", setOf(1L)) { _, _, _ -> release.await() }
            runCurrent()
            store.save(other)
            release.completeExceptionally(IllegalStateException("old account"))
            runCurrent()
            assertNull(state.bulkPreviewCount)
            assertFalse(state.bulkPreviewLoading)
        }
    }

    @Test fun `empty selection never calls preview loader`() {
        runTest {
            var calls = 0
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            state.loadBulkPreview("days", emptySet()) { _, _, _ -> calls++; 0 }
            runCurrent()
            assertEquals(0, calls)
            assertNull(state.bulkPreviewCount)
            assertFalse(state.bulkPreviewLoading)
        }
    }

    @Test fun `switch before dispatcher starts does not send old account request`() {
        runTest {
            var calls = 0
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            state.loadBulkPreview("days", setOf(1L)) { _, _, _ -> calls++; 1 }
            store.save(other)
            runCurrent()
            assertEquals(0, calls)
            assertNull(state.bulkPreviewCount)
            assertFalse(state.bulkPreviewLoading)
        }
    }

    @Test fun `current preview failure is unknown rather than zero`() {
        runTest {
            val state = UsersUiState(this, context, session, store, MonitoringSettings(), {})
            state.loadBulkPreview("days", setOf(1L)) { _, _, _ -> throw IllegalStateException("offline") }
            runCurrent()
            assertEquals(-1, state.bulkPreviewCount)
            assertFalse(state.bulkPreviewLoading)
        }
    }
}
