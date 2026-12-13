package com.mrm.pgmanager

import com.mrm.pgmanager.data.SessionExpiry
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.notificationBaselineSignature
import com.mrm.pgmanager.ui.dialogs.stepperRepeatMultiplier
import com.mrm.pgmanager.ui.designsystem.appLockMustRelock
import com.mrm.pgmanager.ui.designsystem.appWindowSecure
import com.mrm.pgmanager.utils.BackupManager
import com.mrm.pgmanager.utils.NotificationPermission
import com.mrm.pgmanager.utils.notificationAccountKey
import com.mrm.pgmanager.utils.usersToJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLockStage6Test {

    // ── First notification-permission request shows the system dialog ──
    @Test fun `first permission request can ask even without rationale`() {
        assertTrue(NotificationPermission.canAskAgain(33, requestedBefore = false, rationale = false))
        assertTrue(NotificationPermission.canAskAgain(35, requestedBefore = false, rationale = false))
    }

    @Test fun `permanent denial goes to settings, soft denial can ask again`() {
        assertFalse(NotificationPermission.canAskAgain(33, requestedBefore = true, rationale = false))
        assertTrue(NotificationPermission.canAskAgain(33, requestedBefore = true, rationale = true))
        assertFalse(NotificationPermission.canAskAgain(32, requestedBefore = false, rationale = true))
    }

    // ── Stepper long-press ramp ──
    @Test fun `stepper first repeat is one step, font never jumps 100 to 180`() {
        // Font: range 60..140 (span 80), step 5.
        assertEquals(1, stepperRepeatMultiplier(0, rangeSpan = 80, step = 5))
        assertEquals(1, stepperRepeatMultiplier(1, rangeSpan = 80, step = 5))
        // Capped at a tenth of the range: delta never exceeds 8 -> x1 at step 5.
        for (i in 0..30) {
            assertTrue(stepperRepeatMultiplier(i, 80, 5) * 5 <= 8)
        }
    }

    @Test fun `stepper ramp grows for huge ranges but stays bounded`() {
        assertEquals(1, stepperRepeatMultiplier(0, rangeSpan = 999_000, step = 1))
        assertTrue(stepperRepeatMultiplier(10, 999_000, 1) > stepperRepeatMultiplier(2, 999_000, 1))
        for (i in 0..40) {
            assertTrue(stepperRepeatMultiplier(i, 999_000, 1) <= 99_900)
        }
        // Small range, step 1 (e.g. digits 3..6): never more than one step.
        for (i in 0..20) assertEquals(1, stepperRepeatMultiplier(i, rangeSpan = 3, step = 1))
    }

    // ── Same-name password vs API-key accounts are distinct ──
    @Test fun `password and api key accounts with same name differ`() {
        val password = Session("https://p.example", "jwt-token", "admin")
        val apiKey = Session("https://p.example", "pg_key_secret", "admin")
        assertFalse(password.sameAccountAs(apiKey))
        assertFalse(apiKey.sameAccountAs(password))
        assertTrue(password.sameAccountAs(password.copy(token = "jwt-rotated")))
        assertTrue(apiKey.sameAccountAs(apiKey.copy(token = "pg_key_rotated")))
        assertNotEquals(notificationAccountKey(password), notificationAccountKey(apiKey))
        assertEquals(
            notificationAccountKey(password),
            notificationAccountKey(password.copy(token = "jwt-rotated"))
        )
    }

    // ── Restore lock safety ──
    @Test fun `api 28-29 lock authenticators are biometric only`() {
        val strong = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
        val device = androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        assertEquals(strong, BackupManager.appLockAuthenticators(28))
        assertEquals(strong, BackupManager.appLockAuthenticators(29))
        assertEquals(strong or device, BackupManager.appLockAuthenticators(30))
        assertEquals(strong or device, BackupManager.appLockAuthenticators(35))
    }

    @Test fun `restored lock never enables on a device that cannot unlock it`() {
        assertTrue(BackupManager.restoredAppLockEnabled(requested = true, canAuthenticate = true))
        assertFalse(BackupManager.restoredAppLockEnabled(requested = true, canAuthenticate = false))
        assertFalse(BackupManager.restoredAppLockEnabled(requested = false, canAuthenticate = true))
    }

    // ── Notification baseline signature ──
    @Test fun `baseline signature changes with notification configuration`() {
        val base = MonitoringSettings()
        assertEquals(base.notificationBaselineSignature(), MonitoringSettings().notificationBaselineSignature())
        assertNotEquals(
            base.notificationBaselineSignature(),
            base.copy(notificationsEnabled = false).notificationBaselineSignature()
        )
        assertNotEquals(
            base.notificationBaselineSignature(),
            base.copy(notifyLimited = false).notificationBaselineSignature()
        )
        assertNotEquals(
            base.notificationBaselineSignature(),
            base.copy(nearLimitPercent = 90).notificationBaselineSignature()
        )
        assertNotEquals(
            base.notificationBaselineSignature(),
            base.copy(cpuThreshold = 70).notificationBaselineSignature()
        )
        // Unrelated settings do not invalidate the baseline.
        assertEquals(
            base.notificationBaselineSignature(),
            base.copy(refreshIntervalSeconds = 30, debtorCurrency = "USD")
                .notificationBaselineSignature()
        )
    }

    // ── Central 401 signal ──
    @Test fun `session expiry publishes the rejected session`() = runBlocking {
        val session = Session("https://p.example", "jwt", "admin")
        SessionExpiry.publish(session)
        val events = withTimeout(2_000) { SessionExpiry.pending.first { it.isNotEmpty() } }
        assertEquals(session, events.last().session)
        events.forEach { SessionExpiry.consume(it.id) }
        assertEquals(emptyList<SessionExpiry.Event>(), SessionExpiry.pending.value)
    }

    // ── JSON export carries subscription links (its warning says so) ──
    @Test fun `json export includes subscription url`() {
        val user = PanelUser(
            id = 1, username = "ali", status = "active", usedTraffic = 0,
            dataLimit = 0, expire = null, createdAt = null,
            subUrl = "https://p.example/sub/abc"
        )
        val json = usersToJson(listOf(user))
        assertTrue(json.contains("\"subscription_url\": \"https://p.example/sub/abc\""))
    }
}

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class SettingsLockStage6StoreTest {
    private lateinit var store: com.mrm.pgmanager.data.storage.SessionStore
    private val password = Session("https://p.example", "jwt-token", "admin")
    private val apiKey = Session("https://p.example", "pg_key_secret", "admin")

    @org.junit.Before fun setUp() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("stage6-test", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        com.mrm.pgmanager.data.storage.SessionStore.resetPrefsForTests()
        com.mrm.pgmanager.data.storage.SessionStore.prefsFactory = { prefs }
        store = com.mrm.pgmanager.data.storage.SessionStore(context)
    }

    @org.junit.After fun tearDown() {
        com.mrm.pgmanager.data.storage.SessionStore.resetPrefsForTests()
    }

    @Test fun `same name password and api key accounts coexist`() {
        store.save(password)
        store.save(apiKey)
        assertEquals(2, store.readAccounts().size)
        assertEquals(apiKey, store.read())
        // Re-login with password rotates only the password account.
        val rotated = password.copy(token = "jwt-new")
        store.save(rotated)
        assertEquals(2, store.readAccounts().size)
        assertTrue(store.readAccounts().contains(apiKey))
        assertTrue(store.readAccounts().contains(rotated))
    }

    @Test fun `logout removes only the active credential kind`() {
        store.save(password)
        store.save(apiKey)
        store.clear()
        assertEquals(listOf(password), store.readAccounts())
        assertEquals(null, store.read())
    }

    @Test fun `expired marker remembers credential kind`() {
        store.save(password)
        store.save(apiKey)
        assertTrue(store.expireActive(apiKey))
        assertEquals(apiKey, store.readExpiredAccount())
        assertEquals(2, store.readAccounts().size)
    }

    @Test fun `remove account removes only its kind`() {
        store.save(password)
        store.save(apiKey)
        store.removeAccount(password)
        assertEquals(listOf(apiKey), store.readAccounts())
    }

    // ── App lock: process death / Recents ──
    @Test fun `relock check treats a fresh process as expired`() {
        // lastStoppedAt = 0 is the post-process-death state: the saved
        // instance state must not resurrect an unlocked session.
        assertTrue(appLockMustRelock(timeoutSecs = 3600, lastStoppedAt = 0L, now = 10_000L))
        assertTrue(appLockMustRelock(timeoutSecs = 0, lastStoppedAt = 9_000L, now = 10_000L))
        assertFalse(appLockMustRelock(timeoutSecs = 60, lastStoppedAt = 9_000L, now = 10_000L))
        assertTrue(appLockMustRelock(timeoutSecs = 60, lastStoppedAt = 1_000L, now = 100_000L))
    }

    @Test fun `recents snapshot is covered while locked or backgrounded`() {
        // Lock on + locked: covered even with the global switch off.
        assertTrue(appWindowSecure(false, 0, appLockEnabled = true, unlocked = false, obscured = false))
        // Lock on + unlocked + backgrounded (Recents): covered.
        assertTrue(appWindowSecure(false, 0, appLockEnabled = true, unlocked = true, obscured = true))
        // Lock on + unlocked + foreground: screenshots still allowed.
        assertFalse(appWindowSecure(false, 0, appLockEnabled = true, unlocked = true, obscured = false))
        // No lock: only the global switch / visible secrets cover.
        assertFalse(appWindowSecure(false, 0, appLockEnabled = false, unlocked = false, obscured = true))
        assertTrue(appWindowSecure(true, 0, appLockEnabled = false, unlocked = true, obscured = false))
        assertTrue(appWindowSecure(false, 1, appLockEnabled = false, unlocked = true, obscured = false))
    }
}
