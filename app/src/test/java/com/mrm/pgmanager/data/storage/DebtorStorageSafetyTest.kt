package com.mrm.pgmanager.data.storage

import android.content.Context
import android.content.SharedPreferences
import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.utils.BackupManager
import java.io.ByteArrayOutputStream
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
class DebtorStorageSafetyTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var store: SessionStore
    private val session = Session("https://panel.example", "token-a", "admin")
    private val debt = DebtorInfo("alice", session.baseUrl, 100, markedAt = 0L, userId = 10L)

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("debtor-storage-safety", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        store = SessionStore(context)
        store.save(session)
        store.setDebtor(debt)
    }

    @After fun tearDown() { SessionStore.resetPrefsForTests() }

    @Test fun `old auto disabled records default to no ownership proof`() {
        prefs.edit().putString("debtors", """[{"username":"alice","baseUrl":"https://panel.example","amount":100,"markedAt":0,"userId":10,"autoDisabled":true}]""").commit()
        val old = store.getDebtor(debt.baseUrl, debt.username)!!
        assertTrue(old.autoDisabled)
        assertFalse(old.autoDisabledByApp)
        assertFalse(old.canAutoEnable(session.baseUrl, 10L, "alice"))
    }

    @Test fun `verified ownership proof persists when the store is recreated`() {
        assertTrue(store.markDebtorAutoDisabled(session, debt))
        val restored = SessionStore(context).getDebtor(debt.baseUrl, debt.username)!!
        assertTrue(restored.autoDisabledByApp)
        assertTrue(restored.canAutoEnable(session.baseUrl, 10L, "alice"))
    }

    @Test fun `late response cannot recreate a cleared debt`() {
        store.removeDebtor(debt.baseUrl, debt.username)
        assertFalse(store.markDebtorAutoDisabled(session, debt))
        assertEquals(null, store.getDebtor(debt.baseUrl, debt.username))
    }

    @Test fun `late response cannot overwrite a newer edited debt`() {
        val edited = debt.copy(amount = 500)
        store.setDebtor(edited)
        assertFalse(store.markDebtorAutoDisabled(session, debt))
        assertEquals(edited, store.getDebtor(debt.baseUrl, debt.username))
    }

    @Test fun `clearing stale dialog data cannot delete a newer edited debt`() {
        val edited = debt.copy(notes = "new")
        store.setDebtor(edited)
        assertFalse(store.removeDebtorIfUnchanged(debt))
        assertEquals(edited, store.getDebtor(debt.baseUrl, debt.username))
        assertTrue(store.removeDebtorIfUnchanged(edited))
    }

    @Test fun `session switch prevents a late ownership update`() {
        store.setActive(session.copy(token = "token-b", username = "other"))
        assertFalse(store.markDebtorAutoDisabled(session, debt))
        assertEquals(debt, store.getDebtor(debt.baseUrl, debt.username))
    }

    @Test fun `legacy unbound debt cannot receive ownership proof`() {
        val legacy = debt.copy(userId = 0L)
        store.setDebtor(legacy)
        assertFalse(store.markDebtorAutoDisabled(session, legacy))
    }

    @Test fun `restoring a backup does not authorize automatic reactivation from stale ownership`() {
        store.markDebtorAutoDisabled(session, debt)
        val output = ByteArrayOutputStream()
        BackupManager.createBackup(context, output)
        store.removeDebtor(debt.baseUrl, debt.username)
        BackupManager.restoreBackup(context, output.toByteArray().inputStream(), restoreAccounts = false,
            restoreDebtors = true, restoreSettings = false, restoreInvoice = false)
        val restored = store.getDebtor(debt.baseUrl, debt.username)!!
        assertEquals(10L, restored.userId)
        assertTrue(restored.autoDisabled)
        assertFalse(restored.autoDisabledByApp)
    }
}
