package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.*
import com.mrm.pgmanager.utils.NetworkStatus
import java.io.IOException
import kotlinx.coroutines.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SDK-free ONLY. Compiled against exact extracted loader/action methods, with dependency doubles. */
class UsersLoaderProbeTest {
    private fun row(id: Long) = PanelUser(id, "u$id", "active", 0, 100, null, null)
    private suspend fun probe(test: suspend (UsersUiState) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try { NetworkStatus.online = true; test(UsersUiState(scope)) }
        finally { scope.cancel() }
    }
    @Test fun `late first page cannot overwrite a newer search`() = runBlocking {
        probe { ui ->
            val old = CompletableDeferred<UsersPage>()
            PanelApi.page = { q -> if (q.search == "old") withContext(NonCancellable) { old.await() } else UsersPage(listOf(row(2)), 1) }
            ui.query = "old"; ui.loadPage()
            ui.changeScope(); ui.query = "new"; ui.loadPage()
            old.complete(UsersPage(listOf(row(1)), 100)); yield()
            assertEquals(listOf(2L), ui.users.map { it.id }); assertEquals(1, ui.totalMatches)
            assertFalse(ui.loading)
        }
    }
    @Test fun `late pagination cannot append into a newer search`() = runBlocking {
        probe { ui ->
            val oldMore = CompletableDeferred<UsersPage>()
            PanelApi.page = { q -> when { q.search == "new" -> UsersPage(listOf(row(3)), 1)
                q.offset > 0 -> withContext(NonCancellable) { oldMore.await() }
                else -> UsersPage(listOf(row(1)), 2) } }
            ui.loadPage(); ui.loadMore()
            ui.changeScope(); ui.query = "new"; ui.loadPage()
            oldMore.complete(UsersPage(listOf(row(2)), 2)); yield()
            assertEquals(listOf(3L), ui.users.map { it.id }); assertFalse(ui.loadingMore)
            assertTrue(ui.endReached)
        }
    }
    @Test fun `pagination failure preserves rows and retries the same offset and query`() = runBlocking {
        probe { ui ->
            val requests = mutableListOf<UserQuery>(); var fail = true
            PanelApi.page = { q -> requests += q
                if (q.offset > 0 && fail) throw IOException("offline")
                UsersPage(listOf(row(if (q.offset == 0) 1 else 2)), 2) }
            ui.query = "target"; ui.loadPage(); ui.loadMore()
            assertEquals(listOf(1L), ui.users.map { it.id }); assertEquals("offline", ui.pageError)
            assertFalse(ui.endReached); assertFalse(ui.loadingMore)
            fail = false; ui.loadMore()
            assertEquals(requests[1], requests[2]); assertEquals(2, ui.users.size)
            assertEquals(null, ui.pageError); assertTrue(ui.endReached)
        }
    }
    @Test fun `expiry query identity is stable while wall clock advances`() = runBlocking {
        probe { ui ->
            ui.currentFilter = UserFilter.EXPIRING_SOON
            val before = ui.buildQuery(0); delay(1050)
            assertEquals(before, ui.buildQuery(0))
        }
    }
    @Test fun `scope change invalidates selection and obsolete visible rows immediately`() = runBlocking {
        probe { ui ->
            ui.users = listOf(row(1)); ui.selectedUserIds = setOf(1)
            ui.changeScope()
            assertTrue(ui.selectedUserIds.isEmpty()); assertTrue(ui.users.isEmpty()); assertTrue(ui.loading)
        }
    }
    @Test fun `rejected save keeps editor mounted with draft repair feedback`() = runBlocking {
        probe { ui ->
            ui.saveEditor { error("username already exists") }
            assertTrue(ui.createUser); assertFalse(ui.editorSaving)
            assertEquals("username already exists", ui.editorError); assertEquals(0, ui.reloads)
        }
    }
    @Test fun `failed delete action does not remove rows and triggers reconciliation`() = runBlocking {
        probe { ui ->
            ui.users = listOf(row(1))
            ui.runAction { throw IOException("403") }
            assertEquals(listOf(1L), ui.users.map { it.id }); assertEquals(1, ui.reloads)
        }
    }
    @Test fun `persistent pending cancel prevents write on later reconnection`() = runBlocking {
        probe { ui ->
            var writes = 0
            NetworkStatus.online = false; NetworkStatus.signal = CompletableDeferred()
            ui.runAction(notification = "disable" to "u1") { writes++ }
            assertTrue(ui.waitingAction); assertTrue(ui.waitingLabel.contains("u1"))
            ui.cancelWaitingAction()
            NetworkStatus.signal.complete(true); yield()
            assertFalse(ui.waitingAction); assertEquals(0, writes)
        }
    }
    @Test fun `bulk selection remains until a successful write and busy ends on completion`() = runBlocking {
        probe { ui ->
            val finish = CompletableDeferred<Unit>()
            ui.selectedUserIds = setOf(1L, 2L, 3L)
            ui.runAction(selectionToClear = setOf(1L, 2L)) { finish.await() }
            assertTrue(ui.actionBusy)
            assertEquals(setOf(1L, 2L, 3L), ui.selectedUserIds)
            finish.complete(Unit); yield()
            assertFalse(ui.actionBusy)
            assertEquals(setOf(3L), ui.selectedUserIds)
        }
    }
    @Test fun `failed or cancelled bulk write keeps selection and releases busy gate`() = runBlocking {
        probe { ui ->
            ui.selectedUserIds = setOf(1L, 2L)
            ui.runAction(selectionToClear = setOf(1L, 2L)) { throw IOException("failure") }
            assertFalse(ui.actionBusy)
            assertEquals(setOf(1L, 2L), ui.selectedUserIds)
            ui.runAction(selectionToClear = setOf(1L, 2L)) { throw CancellationException("cancelled") }
            assertFalse(ui.actionBusy)
            assertEquals(setOf(1L, 2L), ui.selectedUserIds)
        }
    }
}
