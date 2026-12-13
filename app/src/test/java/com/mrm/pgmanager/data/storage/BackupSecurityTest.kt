package com.mrm.pgmanager.data.storage

import android.content.Context
import android.content.SharedPreferences
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.utils.ApiErrorMapper
import com.mrm.pgmanager.utils.BackupFileCodec
import com.mrm.pgmanager.utils.BackupFileCodecTest
import com.mrm.pgmanager.utils.BackupFileError
import com.mrm.pgmanager.utils.BackupFileException
import com.mrm.pgmanager.utils.BackupManager
import com.mrm.pgmanager.utils.ErrorOrigin
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Base64
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupSecurityTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var store: SessionStore

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("backup-security-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        store = SessionStore(context)
        store.save(Session("https://panel.example", "pg_key_existing", "alice"))
        store.saveUiPrefs(store.readUiPrefs().copy(fontScalePercent = 110))
    }

    @After fun tearDown() {
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
    }

    @Test fun `writer inspect and restore agree on the modern encrypted format`() {
        val output = ByteArrayOutputStream()
        val created = BackupManager.createBackup(context, output, "رمز طولانی", "test-version")
        val bytes = output.toByteArray()
        assertTrue(BackupFileCodec.isModern(bytes))
        val inspected = BackupManager.inspect(context, bytes.inputStream(), "رمز طولانی")
        assertEquals(created, inspected)
        store.saveUiPrefs(store.readUiPrefs().copy(fontScalePercent = 150))
        BackupManager.restoreBackup(context, bytes.inputStream(), "رمز طولانی",
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true)
        assertEquals(110, store.readUiPrefs().fontScalePercent)
    }

    @Test fun `old CBC backup with a salt starting with a brace still inspects and restores`() {
        val bytes = Base64.getDecoder().decode(BackupFileCodecTest.LegacyFixture)
        assertTrue(BackupManager.inspect(context, bytes.inputStream(), "legacy-password-قدیمی").encrypted)
        BackupManager.restoreBackup(context, bytes.inputStream(), "legacy-password-قدیمی",
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true)
        assertEquals(130, store.readUiPrefs().fontScalePercent)
    }

    @Test fun `wrong password and tampering do not change any existing preferences`() {
        val bytes = Base64.getDecoder().decode(BackupFileCodecTest.ModernFixture)
        val before = prefs.all.toMap()
        assertThrows(BackupFileException::class.java) {
            BackupManager.restoreBackup(context, bytes.inputStream(), "wrong")
        }
        assertEquals(before, prefs.all)
        bytes[40] = (bytes[40].toInt() xor 1).toByte()
        assertThrows(BackupFileException::class.java) {
            BackupManager.restoreBackup(context, bytes.inputStream(), "modern-password")
        }
        assertEquals(before, prefs.all)
    }

    @Test fun `encrypted backups request a password without mutating preferences`() {
        val bytes = Base64.getDecoder().decode(BackupFileCodecTest.ModernFixture)
        val before = prefs.all.toMap()
        val error = assertThrows(BackupFileException::class.java) {
            BackupManager.inspect(context, bytes.inputStream())
        }
        assertEquals(BackupFileError.PASSWORD_REQUIRED, error.reason)
        assertEquals(before, prefs.all)
    }

    @Test fun `plaintext backup still restores and does not trust an encrypted metadata flag`() {
        val bytes = """{"_meta":{"v":1,"encrypted":true},"data":{"theme":{"font_scale_percent_v2":130}}}""".toByteArray(Charsets.UTF_8)
        assertFalse(BackupManager.inspect(context, bytes.inputStream()).encrypted)
        BackupManager.restoreBackup(context, bytes.inputStream(), restoreAccounts = false,
            restoreDebtors = false, restoreSettings = true)
        assertEquals(130, store.readUiPrefs().fontScalePercent)
    }

    @Test fun `invalid and future schemas fail before any preferences are written`() {
        val before = prefs.all.toMap()
        listOf(
            """{"data":{"theme":{"font_scale_percent_v2":130}}}""",
            """{"_meta":{"v":1}}""",
            """{"_meta":{"v":99},"data":{"theme":{"font_scale_percent_v2":130}}}"""
        ).forEach { json ->
            assertThrows(BackupFileException::class.java) { BackupManager.inspect(context, json.byteInputStream()) }
            assertThrows(BackupFileException::class.java) { BackupManager.restoreBackup(context, json.byteInputStream()) }
            assertEquals(before, prefs.all)
        }
    }

    @Test fun `inspect and restore both stop oversized streams and close them`() {
        val before = prefs.all.toMap()
        listOf(false, true).forEach { restore ->
            var read = 0
            var closed = false
            val input = object : InputStream() {
                override fun read(): Int { read++; return 32 }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    buffer.fill(32, offset, offset + length)
                    read += length
                    return length
                }
                override fun close() { closed = true }
            }
            val error = assertThrows(BackupFileException::class.java) {
                if (restore) BackupManager.restoreBackup(context, input) else BackupManager.inspect(context, input)
            }
            assertEquals(BackupFileError.TOO_LARGE, error.reason)
            assertEquals(BackupFileCodec.MaxFileBytes + 1, read)
            assertTrue(closed)
            assertEquals(before, prefs.all)
        }
    }

    @Test fun `backup failures have actionable localized messages instead of a generic network error`() {
        mapOf(
            BackupFileError.TOO_LARGE to R.string.bk_too_large,
            BackupFileError.AUTHENTICATION to R.string.bk_auth_failed,
            BackupFileError.PASSWORD_REQUIRED to R.string.bk_need_password,
            BackupFileError.UNSUPPORTED to R.string.bk_unsupported,
            BackupFileError.INVALID to R.string.bk_invalid
        ).forEach { (reason, resource) ->
            assertEquals(context.getString(resource),
                ApiErrorMapper.friendly(context, BackupFileException(reason), ErrorOrigin.LOCAL))
        }
    }

    @Test fun `http or invalid account address rejects the whole file before any write`() {
        val before = prefs.all.toMap()
        listOf(
            "http://attacker.example",
            "https://",
            "not a url",
            "ftp://panel.example",
            "https://user@panel.example"
        ).forEach { base ->
            val json = """{"_meta":{"v":1},"data":{"accounts":[{"base":"$base","token":"tok","username":"alice"}]}}"""
            assertThrows(BackupFileException::class.java) {
                BackupManager.inspect(context, json.byteInputStream())
            }
            assertThrows(BackupFileException::class.java) {
                BackupManager.restoreBackup(context, json.byteInputStream())
            }
            assertEquals(before, prefs.all)
        }
    }

    @Test fun `invalid or duplicate records are not silently dropped from the counts`() {
        val before = prefs.all.toMap()
        listOf(
            // blank token
            """{"_meta":{"v":1},"data":{"accounts":[{"base":"https://p.example","token":"","username":"a"}]}}""",
            // duplicate account identity
            """{"_meta":{"v":1},"data":{"accounts":[
                {"base":"https://p.example","token":"t1","username":"a"},
                {"base":"https://p.example","token":"t2","username":"a"}]}}""",
            // negative debtor amount
            """{"_meta":{"v":1},"data":{"debtors":[
                {"username":"u","baseUrl":"https://p.example","amount":-5,"markedAt":1}]}}""",
            // duplicate debtor
            """{"_meta":{"v":1},"data":{"debtors":[
                {"username":"u","baseUrl":"https://p.example","amount":1,"markedAt":1},
                {"username":"u","baseUrl":"https://p.example","amount":2,"markedAt":1}]}}""",
            // wrong-typed field
            """{"_meta":{"v":1},"data":{"monitoring":{"limit_percent":"high"}}}"""
        ).forEach { json ->
            assertThrows(BackupFileException::class.java) {
                BackupManager.inspect(context, json.byteInputStream())
            }
            assertThrows(BackupFileException::class.java) {
                BackupManager.restoreBackup(context, json.byteInputStream())
            }
            assertEquals(before, prefs.all)
        }
    }

    @Test fun `a late invalid section leaves earlier sections unapplied`() {
        val before = prefs.all.toMap()
        // Valid theme first, invalid debtor later: previously the theme
        // (and accounts) landed before the failure was discovered.
        val json = """{"_meta":{"v":1},"data":{
            "theme":{"font_scale_percent_v2":150},
            "accounts":[{"base":"https://other.example","token":"tok","username":"bob"}],
            "debtors":[{"username":"u","baseUrl":"http://attacker.example","amount":1,"markedAt":1}]
        }}"""
        assertThrows(BackupFileException::class.java) {
            BackupManager.restoreBackup(context, json.byteInputStream())
        }
        assertEquals(before, prefs.all)
        assertEquals(110, store.readUiPrefs().fontScalePercent)
        assertEquals("alice", store.read()?.username)
    }

    @Test fun `invalid view mode and language reject instead of counting as restored`() {
        val before = prefs.all.toMap()
        listOf(
            """{"_meta":{"v":1},"data":{"view_mode":"NOPE"}}""",
            """{"_meta":{"v":1},"data":{"app_language":"xx"}}""",
            """{"_meta":{"v":1},"data":{"theme":{"lamp":"NOPE"}}}"""
        ).forEach { json ->
            assertThrows(BackupFileException::class.java) {
                BackupManager.restoreBackup(context, json.byteInputStream())
            }
            assertEquals(before, prefs.all)
        }
    }

    @Test fun `restored thresholds are clamped to the settings ranges`() {
        val json = """{"_meta":{"v":1},"data":{"monitoring":{
            "limit_percent":500,"expiry_days":999,"cpu":1,"ram":1000,"disk":-3,
            "capacity_online":999999,"interval":1,"debtor_auto_hours":99999}}}"""
        BackupManager.restoreBackup(context, json.byteInputStream(),
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true)
        val monitoring = store.readMonitoringSettings()
        assertEquals(100, monitoring.nearLimitPercent)
        assertEquals(30, monitoring.nearExpiryDays)
        assertEquals(50, monitoring.cpuThreshold)
        assertEquals(100, monitoring.ramThreshold)
        assertEquals(50, monitoring.diskThreshold)
        assertEquals(10000, monitoring.capacityOnlineLimit)
        assertEquals(5, monitoring.refreshIntervalSeconds)
        assertEquals(720, monitoring.debtorAutoDisableAfterHours)
    }

    @Test fun `inspect counts equal restored counts and the active address is normalized`() {
        val json = """{"_meta":{"v":1},"data":{
            "accounts":[
                {"base":"HTTPS://Panel.Example/","token":"tok-a","username":"alice"},
                {"base":"https://other.example/panel","token":"pg_key_b","username":"bob"}],
            "active_base":"https://other.example/panel","active_username":"bob","active_api_key":true,
            "debtors":[{"username":"u1","baseUrl":"https://panel.example","amount":10,"markedAt":1}]
        }}"""
        val info = BackupManager.inspect(context, json.byteInputStream())
        assertEquals(2, info.accountsCount)
        assertEquals(1, info.debtorsCount)
        val (restored, _) = BackupManager.restoreBackup(context, json.byteInputStream(),
            restoreAccounts = true, restoreDebtors = true, restoreSettings = false)
        assertEquals(info.accountsCount + info.debtorsCount, restored)
        assertEquals("https://panel.example", store.readAccounts()[0].baseUrl)
        assertEquals("bob", store.read()?.username)
        assertEquals(1, store.readDebtors().size)
    }
}
