package com.mrm.pgmanager.ui.screens

import android.content.Context
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.storage.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Stage 2 (users major defects): optimistic enable status, template
 * selection reconciliation, bulk-amount preview guard, header counts,
 * refresh chunking, picked-expiry honesty and the single-flight gate.
 */
class UsersStage2LogicTest {
    private fun user(
        status: String = "disabled",
        used: Long = 0L,
        limit: Long = 0L,
        expire: String? = null,
        onHoldDuration: Long? = null
    ) = PanelUser(
        id = 7L, username = "alpha", status = status, usedTraffic = used,
        dataLimit = limit, expire = expire, createdAt = null,
        onHoldExpireDuration = onHoldDuration
    )

    @Test fun `enabling an expired user previews expired, not active`() {
        val now = java.time.Instant.parse("2026-12-12T00:00:00Z").toEpochMilli()
        assertEquals(
            "expired",
            optimisticEnabledStatus(user(expire = "2026-12-01T00:00:00Z"), now)
        )
        assertEquals(
            "expired",
            optimisticEnabledStatus(user(expire = "2020-01-01"), now)
        )
    }

    @Test fun `enabling a limited user previews limited, expired wins over limited`() {
        val now = java.time.Instant.parse("2026-12-12T00:00:00Z").toEpochMilli()
        assertEquals(
            "limited",
            optimisticEnabledStatus(user(used = 100L, limit = 100L), now)
        )
        assertEquals(
            "expired",
            optimisticEnabledStatus(
                user(used = 100L, limit = 100L, expire = "2026-12-01T00:00:00Z"), now
            )
        )
    }

    @Test fun `enabling a healthy user previews active, on-hold duration previews on_hold`() {
        val now = java.time.Instant.parse("2026-12-12T00:00:00Z").toEpochMilli()
        assertEquals(
            "active",
            optimisticEnabledStatus(user(used = 10L, limit = 100L, expire = "2027-01-01T00:00:00Z"), now)
        )
        assertEquals("active", optimisticEnabledStatus(user(), now))
        assertEquals(
            "on_hold",
            optimisticEnabledStatus(user(onHoldDuration = 86_400L), now)
        )
    }

    @Test fun `deleted template selection reconciles to first available or none`() {
        val templates = listOf(UserTemplateItem(2, "b"), UserTemplateItem(3, "c"))
        assertEquals(3, reconciledTemplateSelection(3, templates))
        assertEquals(2, reconciledTemplateSelection(99, templates))
        assertEquals(2, reconciledTemplateSelection(null, templates))
        assertNull(reconciledTemplateSelection(99, emptyList()))
        assertNull(reconciledTemplateSelection(null, emptyList()))
    }

    @Test fun `template apply is unusable while loading, failed, empty or stale`() {
        val templates = listOf(UserTemplateItem(2, "b"))
        assertTrue(templateSelectionUsable(2, templates, loading = false, loadFailed = false))
        assertFalse(templateSelectionUsable(2, templates, loading = true, loadFailed = false))
        assertFalse(templateSelectionUsable(2, templates, loading = false, loadFailed = true))
        assertFalse(templateSelectionUsable(99, templates, loading = false, loadFailed = false))
        assertFalse(templateSelectionUsable(null, templates, loading = false, loadFailed = false))
        assertFalse(templateSelectionUsable(2, emptyList(), loading = false, loadFailed = false))
    }

    @Test fun `bulk amount needs a known non-zero preview count`() {
        assertTrue(bulkAmountApplicable(30.0, 5, previewCount = 3, previewLoading = false, busy = false))
        assertFalse(bulkAmountApplicable(30.0, 5, previewCount = 0, previewLoading = false, busy = false))
        assertFalse(bulkAmountApplicable(30.0, 5, previewCount = -1, previewLoading = false, busy = false))
        assertFalse(bulkAmountApplicable(30.0, 5, previewCount = null, previewLoading = false, busy = false))
        assertFalse(bulkAmountApplicable(30.0, 5, previewCount = 3, previewLoading = true, busy = false))
        assertFalse(bulkAmountApplicable(null, 5, previewCount = 3, previewLoading = false, busy = false))
        assertFalse(bulkAmountApplicable(30.0, 0, previewCount = 3, previewLoading = false, busy = false))
        assertFalse(bulkAmountApplicable(30.0, 5, previewCount = 3, previewLoading = false, busy = true))
    }

    @Test fun `header count never poses the downloaded page as the total`() {
        assertEquals(500, headerCountValue(500, localValue = 60, localComplete = false))
        assertNull(headerCountValue(null, localValue = 60, localComplete = false))
        assertEquals(60, headerCountValue(null, localValue = 60, localComplete = true))
        assertEquals(0, headerCountValue(null, localValue = 0, localComplete = true))
    }

    @Test fun `silent refresh chunks cover the whole loaded tail beyond 600`() {
        assertEquals(listOf(0), usersRefreshOffsets(60))
        assertEquals(listOf(0), usersRefreshOffsets(600))
        assertEquals(listOf(0, 600), usersRefreshOffsets(601))
        assertEquals(listOf(0, 600, 1200), usersRefreshOffsets(1500))
        assertEquals(listOf(0), usersRefreshOffsets(0))
    }

    @Test fun `picked expiry past and today are explicit, not unlimited`() {
        val today = LocalDate.of(2026, 12, 12)
        assertTrue(pickedExpireIsPast("2026-12-11", today))
        assertFalse(pickedExpireIsPast("2026-12-12", today))
        assertFalse(pickedExpireIsPast("2027-01-01", today))
        assertFalse(pickedExpireIsPast(null, today))
        assertTrue(pickedExpireIsToday("2026-12-12", today))
        assertFalse(pickedExpireIsToday("2026-12-11", today))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsersActionGateTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var store: SessionStore
    private val session = Session("https://panel.example.test", "token", "admin")

    @Before fun setUp() {
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("stage2_gate", Context.MODE_PRIVATE) }
        context.getSharedPreferences("stage2_gate", Context.MODE_PRIVATE).edit().clear().commit()
        store = SessionStore(context)
        store.save(session)
        PanelCache.clear()
    }

    @After fun tearDown() {
        PanelCache.clear()
        SessionStore.resetPrefsForTests()
    }

    @Test fun `second mutating action is refused and rolled back while one runs`() {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        try {
            val state = UsersUiState(scope, context, session, store, MonitoringSettings(), {})
            var secondRan = false
            var secondRolledBack = false
            // First action stays in flight (blocked on the latch, or in
            // the offline wait under Robolectric): it occupies the gate.
            val latch = kotlinx.coroutines.CompletableDeferred<Unit>()
            state.runAction { latch.await() }
            assertTrue(state.actionBusy)
            state.runAction(rollback = { secondRolledBack = true }) { secondRan = true; Unit }
            assertFalse(secondRan)
            assertTrue(secondRolledBack)
            // A bulk action is refused the same way.
            var bulkRan = false
            state.runAction(bulk = true) { bulkRan = true; Unit }
            assertFalse(bulkRan)
        } finally {
            scope.cancel()
        }
    }

    @Test fun `device count setter updates row badge and selection snapshot`() {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        try {
            val state = UsersUiState(scope, context, session, store, MonitoringSettings(), {})
            val row = PanelUser(7L, "alpha", "active", 0L, 0L, null, null, hwidCount = 3)
            state.users = listOf(row)
            state.addToSelection(listOf(row))
            state.setKnownHwidCount(7L, 2)
            assertEquals(2, state.users.single().hwidCount)
            assertEquals(2, state.selectedUsers().single().hwidCount)
            // The render-path memory must not resurrect the old count.
            val refreshed = state.withKnownHwidCounts(listOf(row.copy(hwidCount = null)))
            assertEquals(2, refreshed.single().hwidCount)
            state.setKnownHwidCount(7L, 0)
            assertEquals(0, state.users.single().hwidCount)
        } finally {
            scope.cancel()
        }
    }
}
