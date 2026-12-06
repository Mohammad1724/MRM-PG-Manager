package com.mrm.pgmanager.data.api

import android.content.Context
import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.storage.SessionStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DebtorActionsTest {
    private lateinit var server: MockWebServer
    private lateinit var store: SessionStore
    private lateinit var session: Session
    private lateinit var debt: DebtorInfo
    @Volatile private var userId = 10L
    @Volatile private var username = "alice"
    @Volatile private var status = "active"
    @Volatile private var readDelay = 0L
    @Volatile private var writeDelay = 0L
    @Volatile private var writeCode = 200

    @Before fun setUp() {
        val context = RuntimeEnvironment.getApplication<android.app.Application>()
        val prefs = context.getSharedPreferences("debtor-actions-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        store = SessionStore(context)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = if (request.method == "GET") {
                MockResponse().setBody("""{"id":$userId,"username":"$username","status":"$status","used_traffic":0,"data_limit":1024}""")
                    .setHeadersDelay(readDelay, TimeUnit.MILLISECONDS)
            } else {
                MockResponse().setResponseCode(writeCode).setBody("{}")
                    .setHeadersDelay(writeDelay, TimeUnit.MILLISECONDS)
            }
        }
        server.start()
        session = Session(server.url("/").toString().trimEnd('/'), "token-a", "admin")
        store.save(session)
        debt = DebtorInfo("alice", session.baseUrl, 100, markedAt = 0L, userId = 10L)
        store.setDebtor(debt)
        PanelApi.allowCleartextLoopbackForTests = true
    }

    @After fun tearDown() {
        PanelApi.allowCleartextLoopbackForTests = false
        SessionStore.resetPrefsForTests()
        server.shutdown()
    }

    @Test fun `legacy debt without identity sends no request`() {
        runBlocking {
            val legacy = debt.copy(userId = 0L)
            store.setDebtor(legacy)
            assertFalse(DebtorActions.disableIfOverdue(session, legacy, 24, store))
            assertFalse(DebtorActions.enableAfterClear(session, legacy.copy(autoDisabled = true), store))
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun `already manually disabled user is never marked as automatically disabled`() {
        runBlocking {
            status = "disabled"
            assertFalse(DebtorActions.disableIfOverdue(session, debt, 24, store))
            assertEquals(debt, store.getDebtor(debt.baseUrl, debt.username))
            assertEquals(1, server.requestCount)
            assertEquals("GET", server.takeRequest().method)
        }
    }

    @Test fun `recreated username with different id cannot be disabled or marked`() {
        runBlocking {
            userId = 20L
            assertFalse(DebtorActions.disableIfOverdue(session, debt, 24, store))
            assertEquals(1, server.requestCount)
            assertEquals("/api/user/by-id/10", server.takeRequest().path)
            assertEquals(debt, store.getDebtor(debt.baseUrl, debt.username))
        }
    }

    @Test fun `renamed identity is not assumed to be the old debtor`() {
        runBlocking {
            username = "bob"
            assertFalse(DebtorActions.disableIfOverdue(session, debt, 24, store))
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun `successful verified disable records proof and clear can enable the same user`() {
        runBlocking {
            assertTrue(DebtorActions.disableIfOverdue(session, debt, 24, store))
            val stored = store.getDebtor(debt.baseUrl, debt.username)!!
            assertTrue(stored.autoDisabled)
            assertTrue(stored.autoDisabledByApp)
            assertEquals("GET", server.takeRequest().method)
            val disable = server.takeRequest()
            assertEquals("/api/user/by-id/10/disabled", disable.path)
            assertTrue(disable.body.readUtf8().contains("\"disabled\":true"))
            assertTrue(store.removeDebtorIfUnchanged(stored))
            status = "disabled"
            assertTrue(DebtorActions.enableAfterClear(session, stored, store))
            assertEquals("GET", server.takeRequest().method)
            val enable = server.takeRequest()
            assertEquals("PUT", enable.method)
            assertTrue(enable.body.readUtf8().contains("\"disabled\":false"))
        }
    }

    @Test fun `old auto disabled flag cannot enable a user after clearing debt`() {
        runBlocking {
            store.removeDebtor(debt.baseUrl, debt.username)
            assertFalse(DebtorActions.enableAfterClear(session, debt.copy(autoDisabled = true), store))
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun `account switch during user read prevents disable`() {
        runBlocking {
            readDelay = 500
            val result = async(Dispatchers.IO) { DebtorActions.disableIfOverdue(session, debt, 24, store) }
            assertEquals("GET", server.takeRequest(3, TimeUnit.SECONDS)?.method)
            store.setActive(session.copy(token = "token-b", username = "other"))
            assertFalse(withTimeout(3_000) { result.await() })
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun `clearing debt during user read prevents disable`() {
        runBlocking {
            readDelay = 500
            val result = async(Dispatchers.IO) { DebtorActions.disableIfOverdue(session, debt, 24, store) }
            assertEquals("GET", server.takeRequest(3, TimeUnit.SECONDS)?.method)
            store.removeDebtor(debt.baseUrl, debt.username)
            assertFalse(withTimeout(3_000) { result.await() })
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun `late disable response never recreates a cleared debt`() {
        runBlocking {
            writeDelay = 500
            val result = async(Dispatchers.IO) { DebtorActions.disableIfOverdue(session, debt, 24, store) }
            assertEquals("GET", server.takeRequest(3, TimeUnit.SECONDS)?.method)
            assertEquals("PUT", server.takeRequest(3, TimeUnit.SECONDS)?.method)
            store.removeDebtor(debt.baseUrl, debt.username)
            assertFalse(withTimeout(3_000) { result.await() })
            assertEquals(null, store.getDebtor(debt.baseUrl, debt.username))
        }
    }

    @Test fun `uncertain disable response does not claim ownership or replay the write`() {
        runBlocking {
            writeCode = 503
            val error = runCatching { DebtorActions.disableIfOverdue(session, debt, 24, store) }.exceptionOrNull()
            assertTrue(error is PanelWriteUnconfirmedException)
            assertEquals(debt, store.getDebtor(debt.baseUrl, debt.username))
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun `new debt registered after clear prevents reactivation`() {
        runBlocking {
            val cleared = debt.copy(autoDisabled = true, autoDisabledByApp = true)
            store.setDebtor(debt.copy(amount = 200))
            assertFalse(DebtorActions.enableAfterClear(session, cleared, store))
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun `replacement user returned during reactivation is not enabled`() {
        runBlocking {
            store.removeDebtor(debt.baseUrl, debt.username)
            userId = 20L
            status = "disabled"
            assertFalse(DebtorActions.enableAfterClear(session, debt.copy(autoDisabled = true, autoDisabledByApp = true), store))
            assertEquals(1, server.requestCount)
        }
    }
}
