package com.mrm.pgmanager

import com.mrm.pgmanager.data.api.CleanupDeleteException
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.CleanupPreview
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.dialogs.detailsActionsEnabled
import com.mrm.pgmanager.utils.mergeExportSubscriptionUrls
import com.mrm.pgmanager.utils.usersMissingSubscriptionUrl
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Stage 4 (users): export links, details freshness, cleanup partials. */
class Stage4UsersTest {

    private lateinit var server: MockWebServer
    private lateinit var session: Session

    @Before fun setUp() {
        PanelApi.allowCleartextLoopbackForTests = true
        server = MockWebServer().apply { start() }
        session = Session(server.url("/").toString().trimEnd('/'), "tok", "admin")
    }

    @After fun tearDown() {
        server.shutdown()
        PanelApi.allowCleartextLoopbackForTests = false
    }

    private fun user(id: Long, sub: String = "") = PanelUser(
        id = id, username = "u$id", status = "active", usedTraffic = 0L,
        dataLimit = 0L, expire = null, createdAt = null, subUrl = sub
    )

    @Test fun `json export merge requires a link for every chosen user`() {
        val chosen = listOf(user(1), user(2))
        val fetched = listOf(
            user(2, "https://panel.test/sub/two"),
            user(1, "https://panel.test/sub/one")
        )
        val merged = mergeExportSubscriptionUrls(chosen, fetched)
        // Chosen order is kept, links come from the fetch.
        assertEquals(listOf(1L, 2L), merged?.map { it.id })
        assertEquals("https://panel.test/sub/one", merged?.first()?.subUrl)

        // A missing user or a blank link refuses the whole export
        // instead of writing empty subscription_url values.
        assertNull(mergeExportSubscriptionUrls(chosen, listOf(user(1, "https://x"))))
        assertNull(
            mergeExportSubscriptionUrls(
                chosen,
                listOf(user(1, "https://x"), user(2, ""))
            )
        )
        assertEquals(listOf(3L), usersMissingSubscriptionUrl(fetched + user(3)).map { it.id })
        assertTrue(usersMissingSubscriptionUrl(fetched).isEmpty())
    }

    @Test fun `details actions wait for a successful refresh`() {
        fun enabled(
            stale: Boolean = false,
            busy: Boolean = false,
            nextPlanBusy: Boolean = false,
            inFlight: Boolean = false,
            refreshedForKey: Long? = 3L,
            refreshKey: Long = 3L
        ) = detailsActionsEnabled(
            stale, busy, nextPlanBusy, inFlight,
            hasSession = true, refreshedForKey = refreshedForKey, refreshKey = refreshKey
        )
        assertTrue(enabled())
        // Before the first refresh lands, list data is unproven.
        assertFalse(enabled(inFlight = true, refreshedForKey = null))
        assertFalse(enabled(refreshedForKey = null))
        // An editor commit bumps the key; actions pause until re-proven.
        assertFalse(enabled(refreshKey = 4L))
        assertFalse(enabled(stale = true))
        assertFalse(enabled(busy = true))
        assertFalse(enabled(nextPlanBusy = true))
    }

    @Test fun `cleanup partial failure reports the deleted count`() {
        // 501 frozen ids = two chunks; the second chunk fails.
        server.enqueue(MockResponse().setBody("""{"count":500}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"detail":"boom"}"""))
        val preview = CleanupPreview(
            names = (1..501).map { "u$it" },
            ids = (1L..501L).toList()
        )
        val error = runCatching {
            runBlocking { PanelApi.deleteFrozenCleanup(session, preview) }
        }.exceptionOrNull()
        val partial = error as? CleanupDeleteException
        assertEquals(500, partial?.deleted)
        assertEquals(501, partial?.total)
    }

    @Test fun `cleanup count mismatch is partial, never full success`() {
        server.enqueue(MockResponse().setBody("""{"count":1}"""))
        val preview = CleanupPreview(names = listOf("a", "b"), ids = listOf(1L, 2L))
        val error = runCatching {
            runBlocking { PanelApi.deleteFrozenCleanup(session, preview) }
        }.exceptionOrNull()
        val partial = error as? CleanupDeleteException
        assertEquals(1, partial?.deleted)
        assertEquals(2, partial?.total)
    }

    @Test fun `cleanup exact count succeeds`() {
        server.enqueue(MockResponse().setBody("""{"count":2}"""))
        val preview = CleanupPreview(names = listOf("a", "b"), ids = listOf(1L, 2L))
        assertEquals(2, runBlocking { PanelApi.deleteFrozenCleanup(session, preview) })
    }
}
