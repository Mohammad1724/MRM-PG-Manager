package com.mrm.pgmanager.data.storage

import android.content.Context
import android.content.SharedPreferences
import com.mrm.pgmanager.data.model.UiPrefs
import com.mrm.pgmanager.utils.BackupManager
import java.io.ByteArrayOutputStream
import org.json.JSONObject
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

/**
 * «ثبت خودکار فروش در poolland» defaults ON — including installs that
 * predate the setting — persists across store recreation, and travels
 * with backups without older backups flipping it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PoollandAutoRecordSettingTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var store: SessionStore

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("poolland-auto-record-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        store = SessionStore(context)
    }

    @After fun tearDown() {
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
    }

    @Test fun `default is on before anything is saved`() {
        assertTrue(UiPrefs().poollandAutoRecordSales)
        assertTrue(store.readUiPrefs().poollandAutoRecordSales)
    }

    @Test fun `turning it off persists across recreating the store`() {
        store.saveUiPrefs(store.readUiPrefs().copy(poollandAutoRecordSales = false))
        assertFalse(prefs.getBoolean("poolland_auto_record_sales", true))

        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        assertFalse(SessionStore(context).readUiPrefs().poollandAutoRecordSales)
    }

    @Test fun `saving other ui prefs does not reset the toggle`() {
        store.saveUiPrefs(store.readUiPrefs().copy(poollandAutoRecordSales = false))
        store.saveUiPrefs(store.readUiPrefs().copy(hapticsEnabled = false))
        assertFalse(store.readUiPrefs().poollandAutoRecordSales)
        assertFalse(store.readUiPrefs().hapticsEnabled)
    }

    @Test fun `backup carries the toggle and restore applies it`() {
        store.saveUiPrefs(store.readUiPrefs().copy(poollandAutoRecordSales = false))
        val output = ByteArrayOutputStream()
        BackupManager.createBackup(context, output)
        val uiPrefs = JSONObject(output.toString(Charsets.UTF_8.name()))
            .getJSONObject("data").getJSONObject("ui_prefs")
        assertFalse(uiPrefs.getBoolean("poolland_auto_record"))

        store.saveUiPrefs(store.readUiPrefs().copy(poollandAutoRecordSales = true))
        BackupManager.restoreBackup(
            context = context,
            input = output.toByteArray().inputStream(),
            restoreAccounts = false,
            restoreDebtors = false,
            restoreSettings = true
        )
        assertFalse(store.readUiPrefs().poollandAutoRecordSales)
    }

    @Test fun `older backup without the field keeps the current toggle`() {
        store.saveUiPrefs(store.readUiPrefs().copy(poollandAutoRecordSales = false))
        val legacy = """{"_meta":{"v":1},"data":{"ui_prefs":{"haptics":true}}}"""
        BackupManager.restoreBackup(
            context = context,
            input = legacy.byteInputStream(),
            restoreAccounts = false,
            restoreDebtors = false,
            restoreSettings = true
        )
        assertFalse(store.readUiPrefs().poollandAutoRecordSales)
        assertEquals(true, store.readUiPrefs().hapticsEnabled)
    }
}
