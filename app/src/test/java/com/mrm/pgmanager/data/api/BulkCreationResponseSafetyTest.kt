package com.mrm.pgmanager.data.api

import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BulkCreationResponseSafetyTest {
    private lateinit var server: MockWebServer
    private lateinit var session: Session

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        session = Session(server.url("/").toString().trimEnd('/'), "token", "admin")
        PanelApi.allowCleartextLoopbackForTests = true
    }

    @After fun tearDown() {
        PanelApi.allowCleartextLoopbackForTests = false
        server.shutdown()
    }

    @Test fun `missing malformed or impossible successful response is an unconfirmed write`() {
        runBlocking {
            listOf("", "not-json", "{}", "{\"created\":-1}", "{\"created\":4}").forEach { body ->
                server.enqueue(MockResponse().setBody(body))
                val before = server.requestCount
                val error = runCatching { PanelApi.bulkCreateUsersFromTemplate(session, 1, 3, false) }.exceptionOrNull()
                assertTrue("Response $body must not be reported as zero confirmed users", error is PanelWriteUnconfirmedException)
                assertEquals(before + 1, server.requestCount)
            }
        }
    }

    @Test fun `known zero and subscription url fallback remain valid confirmed counts`() {
        runBlocking {
            server.enqueue(MockResponse().setBody("{\"created\":0}"))
            assertEquals(0, PanelApi.bulkCreateUsersFromTemplate(session, 1, 3, false).created)
            server.enqueue(MockResponse().setBody("{\"subscription_urls\":[\"/sub/a\",\"/sub/b\"]}"))
            assertEquals(2, PanelApi.bulkCreateUsersFromTemplate(session, 1, 3, false).created)
        }
    }
}
