package com.mrm.pgmanager

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.mrm.pgmanager.data.SessionExpiry
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.alertLatchAfter
import com.mrm.pgmanager.data.model.alertShouldFire
import com.mrm.pgmanager.data.model.nodeBaselineSignature
import com.mrm.pgmanager.data.model.userBaselineSignature
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.utils.BackupManager
import com.mrm.pgmanager.utils.NotificationHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Stage 3 audit: worker/notification delivery semantics.
 *
 * Node-endpoint failure silencing all alerts, dropped notifications
 * advancing baselines, health re-enable mid-violation, fg/bg duplicate
 * claims, prune deleting fresh/manual files, the single-slot 401
 * signal, lockscreen PII, and SessionStore resurrection races.
 */
class Stage3PureLogicTest {

    @Test fun `health latch clears while disabled so re-enable mid-violation fires`() {
        // Violation starts while disabled: latch stays clear...
        assertFalse(alertLatchAfter(condition = true, enabled = false, latched = true, delivered = null))
        assertFalse(alertShouldFire(condition = true, enabled = false, latched = false))
        // ...so the first enabled evaluation fires and latches on delivery.
        assertTrue(alertShouldFire(condition = true, enabled = true, latched = false))
        assertTrue(alertLatchAfter(condition = true, enabled = true, latched = false, delivered = true))
        // Already latched: no repeat while the violation continues.
        assertFalse(alertShouldFire(condition = true, enabled = true, latched = true))
        // Violation ends: latch releases for the next one.
        assertFalse(alertLatchAfter(condition = false, enabled = true, latched = true, delivered = null))
    }

    @Test fun `dropped health notification does not latch`() {
        assertFalse(alertLatchAfter(condition = true, enabled = true, latched = false, delivered = false))
    }

    @Test fun `user and node baseline signatures are independent domains`() {
        val base = MonitoringSettings()
        // Node toggle/threshold changes must not stale the user baseline
        // (and a failing node endpoint must not silence user alerts).
        assertEquals(
            base.userBaselineSignature(),
            base.copy(notifyNodeOffline = false).userBaselineSignature()
        )
        assertNotEquals(
            base.nodeBaselineSignature(),
            base.copy(notifyNodeOffline = false).nodeBaselineSignature()
        )
        // User threshold changes must not stale the node baseline.
        assertEquals(
            base.nodeBaselineSignature(),
            base.copy(nearLimitPercent = 90, cpuThreshold = 70).nodeBaselineSignature()
        )
        assertNotEquals(
            base.userBaselineSignature(),
            base.copy(nearLimitPercent = 90).userBaselineSignature()
        )
        // Health thresholds carry no baseline signature at all.
        assertEquals(
            base.userBaselineSignature(),
            base.copy(cpuThreshold = 70).userBaselineSignature()
        )
    }

    @Test fun `prune never deletes fresh or manual same-prefix files`() {
        fun entry(name: String, id: String, modified: Long) =
            BackupManager.PruneEntry(name, id, modified)
        val entries = listOf(
            entry("mrm-backup-20260101-000000.mbak", "old1", 100),
            entry("mrm-backup-20260102-000000-000.mbak", "old2", 200),
            entry("mrm-backup-20260103-000000-000.mbak", "fresh", 50), // clock skew: looks oldest
            entry("mrm-backup-manual.mbak", "manual", 10),
            entry("mrm-backup-20260103-000000 (1).mbak", "duplicate", 20),
            entry("other.mbak", "other", 1)
        )
        val selected = BackupManager.pruneSelection(entries, keep = 2, protectDocId = "fresh")
        // 3 auto candidates, keep 2, fresh protected -> next-oldest goes.
        assertEquals(listOf("old1"), selected.map { it.docId })
        // Manual/duplicate files do not count toward keep.
        assertEquals(
            emptyList<BackupManager.PruneEntry>(),
            BackupManager.pruneSelection(entries.drop(1), keep = 2, protectDocId = "fresh")
        )
        // Generated names match the auto pattern (incl. millis suffix).
        assertTrue(BackupManager.AUTO_BACKUP_NAME.matches(BackupManager.generateFileName(0L)))
    }

    @Test fun `session expiry queue does not lose or swallow 401 signals`() {
        val first = Session("https://a.example", "jwt-a", "alice")
        val second = Session("https://b.example", "jwt-b", "bob")
        // Other tests may have published 401s into the shared queue.
        SessionExpiry.pending.value.forEach { SessionExpiry.consume(it.id) }
        SessionExpiry.publish(first)
        SessionExpiry.publish(second)
        // Neither overwrites the other.
        val queued = SessionExpiry.pending.value
        assertEquals(listOf(first, second), queued.map { it.session })
        // Consuming the first event cannot swallow a later event for the
        // same credential (re-login + fresh 401).
        SessionExpiry.consume(queued[0].id)
        SessionExpiry.publish(first)
        val after = SessionExpiry.pending.value
        assertEquals(listOf(second, first), after.map { it.session })
        after.forEach { SessionExpiry.consume(it.id) }
        assertTrue(SessionExpiry.pending.value.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Stage3StoreAndNotificationTest {
    private lateinit var context: Context
    private lateinit var store: SessionStore
    private val session = Session("https://panel.example", "token-a", "alice")
    private val other = Session("https://panel.example", "token-b", "bob")

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("stage3-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        store = SessionStore(context)
        store.save(session)
        org.robolectric.Shadows.shadowOf(context as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.Shadows.shadowOf(
            context.getSystemService(NotificationManager::class.java)
        ).setNotificationsEnabled(true)
    }

    @After fun tearDown() = SessionStore.resetPrefsForTests()

    @Test fun `alert latch claim has exactly one winner`() {
        assertTrue(store.claimAlertFlag(session, "cpu"))
        assertFalse(store.claimAlertFlag(session, "cpu"))
        // Released after a dropped delivery: claimable again.
        store.saveAlertFlag(session, "cpu", false)
        assertTrue(store.claimAlertFlag(session, "cpu"))
    }

    @Test fun `user transition claim blocks the other engine and reverts on drop`() {
        store.saveNotificationStates(session, mapOf(1L to "active|10|false"))
        assertTrue(store.claimNotificationState(session, 1L, "active|10|false", "limited|100|false"))
        // Foreground/worker second claim on the same transition loses.
        assertFalse(store.claimNotificationState(session, 1L, "active|10|false", "limited|100|false"))
        // Dropped delivery reverts to the old state for retry.
        store.revertNotificationState(session, 1L, "limited|100|false", "active|10|false")
        assertEquals(mapOf(1L to "active|10|false"), store.readNotificationStates(session))
    }

    @Test fun `baseline merge does not clobber a transition advanced meanwhile`() {
        val old = mapOf(1L to "active|10|false", 2L to "active|20|false")
        store.saveNotificationStates(session, old)
        // Other engine advanced user 1; this engine's refresh must keep it.
        store.saveNotificationStates(session, old + (1L to "limited|100|false"))
        store.mergeNotificationStates(
            session, old,
            mapOf(1L to "active|11|false", 2L to "active|21|false")
        )
        assertEquals(
            mapOf(1L to "limited|100|false", 2L to "active|21|false"),
            store.readNotificationStates(session)
        )
    }

    @Test fun `domain signatures persist independently`() {
        store.saveMonitoringSignature(session, "users", "u1")
        assertEquals("u1", store.readMonitoringSignature(session, "users"))
        assertEquals(null, store.readMonitoringSignature(session, "nodes"))
        store.saveMonitoringSignature(session, "nodes", "n1")
        assertEquals("u1", store.readMonitoringSignature(session, "users"))
        assertEquals("n1", store.readMonitoringSignature(session, "nodes"))
    }

    @Test fun `removeAccount cannot remove the active account or resurrect deleted`() {
        store.save(other)
        store.setActive(session)
        assertFalse(store.removeAccount(session))
        assertEquals(session, store.read())
        assertTrue(store.removeAccount(other))
        assertEquals(listOf(session), store.readAccounts())
        // Expired marker for a deleted account goes with it.
        store.save(other)
        store.setActive(other)
        assertTrue(store.expireActive(other))
        store.setActive(session)
        assertTrue(store.removeAccount(other))
        assertEquals(null, store.readExpiredAccount())
    }

    @Test fun `logout returns removed session and clears only its account`() {
        store.save(other)
        store.setActive(session)
        val removed = store.clear()
        assertEquals(session, removed)
        assertEquals(listOf(other), store.readAccounts())
        assertEquals(null, store.read())
    }

    @Test fun `notification post reports channel-off drop and hides lockscreen PII`() {
        val manager = context.getSystemService(NotificationManager::class.java)
        NotificationHelper.ensureChannels(context)
        // User disabled the events channel in Android settings.
        manager.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_EVENTS, "events",
                NotificationManager.IMPORTANCE_NONE
            )
        )
        assertFalse(NotificationHelper.canPost(context, NotificationHelper.CHANNEL_EVENTS))
        assertFalse(
            NotificationHelper.post(
                context, 4242, NotificationHelper.CHANNEL_EVENTS,
                "Limited", "user alice is limited",
                targetUsername = "alice", targetSession = session, targetUserId = 1L
            )
        )

        // System channel still posts, private on the lockscreen with a
        // generic public version (no username/host in either).
        assertTrue(
            NotificationHelper.post(
                context, 4243, NotificationHelper.CHANNEL_SYSTEM,
                "Panel unreachable", "panel.example did not respond",
                targetSession = session
            )
        )
        val posted = manager.activeNotifications.single { it.id == 4243 }
        assertEquals(Notification.VISIBILITY_PRIVATE, posted.notification.visibility)
        val publicVersion = posted.notification.publicVersion
        assertTrue(publicVersion != null)
        val publicText = publicVersion!!.extras
            .getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertFalse(publicText.contains("panel.example"))
        // Account key rides in extras so expiry/delete can cancel it.
        NotificationHelper.cancelForAccount(context, session)
        assertTrue(manager.activeNotifications.none { it.id == 4243 })
    }
}
