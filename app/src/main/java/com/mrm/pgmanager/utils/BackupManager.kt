package com.mrm.pgmanager.utils

import com.mrm.pgmanager.R

import android.content.Context
import android.net.Uri
import com.mrm.pgmanager.data.model.AppFontScale
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.data.storage.offlineCacheOwner
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * مدیریت پشتیبان‌گیری و بازیابی تنظیمات.
 * خروجیِ رمزدار: AES-256-GCM با PBKDF2؛ خواندنِ CBC قدیمی و JSON خام حفظ شده است.
 */
object BackupManager {

    const val BACKUP_VERSION = 1
    const val FILE_PREFIX = "mrm-backup-"
    const val FILE_EXT = ".mbak"

    data class BackupInfo(
        val version: Int,
        val createdAt: Long,
        val appVersion: String,
        val accountsCount: Int,
        val debtorsCount: Int,
        val encrypted: Boolean,
        /** App-lock state inside the backup, so the UI can require auth before changing it. */
        val appLockEnabled: Boolean = false,
        val appLockTimeoutSecs: Int = 0
    )

    /**
     * Authenticators the lock prompt can actually use on [sdkInt]. On
     * API 28-29 BIOMETRIC_STRONG|DEVICE_CREDENTIAL is unsupported (the
     * prompt throws / falls back to biometric-only), so a PIN-only device
     * must not get a restored lock it can never open.
     */
    internal fun appLockAuthenticators(sdkInt: Int): Int =
        if (sdkInt in 28..29) androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
        else androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** Restored lock may only turn on if this device can actually unlock it. */
    internal fun restoredAppLockEnabled(requested: Boolean, canAuthenticate: Boolean): Boolean =
        requested && canAuthenticate

    // ============ Build payload ============

    private fun buildPayload(store: SessionStore, includeTokens: Boolean = true): JSONObject {
        val prefs = store.prefs  // needs expose for full dump
        val allPrefs = prefs.all
        val json = JSONObject()

        // === حساب‌ها (پنل‌های متصل) ===
        json.put("accounts", JSONArray().apply {
            store.readAccounts().forEach { acc ->
                put(JSONObject()
                    .put("base", acc.baseUrl)
                    .put("token", if (includeTokens) acc.token else "")
                    .put("username", acc.username))
            }
        })
        val active = store.read()
        if (active != null) {
            json.put("active_base", active.baseUrl)
            json.put("active_username", active.username)
            json.put("active_api_key", active.isApiKey)
        }

        // === تم ===
        json.put("theme", JSONObject().apply {
            val t = store.readTheme()
            put("lamp", t.lamp.name)
            put("dark", t.isDark)
            put("follow_system", t.followSystem)
            put("amoled", t.amoledDark)
            put("custom", t.customColor?.value?.toLong() ?: -1L)
            val fontScale = store.readUiPrefs().fontScalePercent
            put("font_scale_percent", AppFontScale.toLegacyPercent(fontScale))
            put("font_scale_percent_v2", fontScale)
        })

        // === قفل برنامه ===
        json.put("app_lock", JSONObject().apply {
            put("enabled", store.readAppLock())
            put("timeout", store.readAppLockTimeoutSecs())
        })

        // === حالت نمایش ===
        json.put("view_mode", store.readViewMode().name)

        // === الگوی نام ===
        json.put("username_pattern", JSONObject().apply {
            val p = store.readUsernamePattern()
            put("prefix", p.prefix)
            put("digits", p.randomDigits)
            put("start", p.sequentialStart)
            put("sequential", p.sequential)
        })

        // === زبان و ترجیحات رابط ===
        json.put("app_language", store.readAppLanguage())
        json.put("ui_prefs", JSONObject().apply {
            val u = store.readUiPrefs()
            put("haptics", u.hapticsEnabled)
            put("reduce_motion", u.reduceMotion)
            put("secure_screen", u.secureScreen)
            put("font_scale_percent_v2", u.fontScalePercent)
        })

        // === تنظیمات خود پشتیبان (بدون رمز: رمز داخل فایل plain نباید باشد) ===
        json.put("backup_settings", JSONObject().apply {
            put("enabled", store.readBackupEnabled())
            put("interval_hours", store.readBackupIntervalHours())
            put("keep_count", store.readBackupKeepCount())
        })

        // === تنظیمات پایش ===
        json.put("monitoring", JSONObject().apply {
            val m = store.readMonitoringSettings()
            put("auto", m.autoRefreshEnabled)
            put("interval", m.refreshIntervalSeconds)
            put("always", m.refreshWhileAppOpen)
            put("notify_enabled", m.notificationsEnabled)
            put("notify_actions", m.notifyUserActions)
            put("notify_limited", m.notifyLimited)
            put("notify_expired", m.notifyExpired)
            put("notify_near_limit", m.notifyNearLimit)
            put("limit_percent", m.nearLimitPercent)
            put("notify_near_expiry", m.notifyNearExpiry)
            put("expiry_days", m.nearExpiryDays)
            put("notify_system", m.notifySystemHealth)
            put("cpu", m.cpuThreshold)
            put("ram", m.ramThreshold)
            put("disk", m.diskThreshold)
            put("notify_panel_offline", m.notifyPanelOffline)
            put("notify_node_offline", m.notifyNodeOffline)
            put("offline_cache", m.offlineCacheEnabled)
            put("notify_capacity", m.notifyCapacity)
            put("capacity_online", m.capacityOnlineLimit)
            put("debtor_auto_disable", m.debtorAutoDisableEnabled)
            put("debtor_auto_hours", m.debtorAutoDisableAfterHours)
            put("notify_debtor", m.notifyDebtor)
            put("notify_debtor_overdue", m.notifyDebtorOverdue)
            put("debtor_currency", m.debtorCurrency)
        })

        // === بدهکاران ===
        json.put("debtors", JSONArray().apply {
            store.readDebtors().values.forEach { d ->
                put(JSONObject()
                    .put("username", d.username)
                    .put("baseUrl", d.baseUrl)
                    .put("amount", d.amount)
                    .put("currency", d.currency)
                    .put("markedAt", d.markedAt)
                    .put("notes", d.notes)
                    .put("autoDisabled", d.autoDisabled)
                    .put("userId", d.userId)
                    .put("ownerAdmin", d.ownerAdmin))
            }
        })

        // Preserve the existing backup fields, using only the active account's baseline.
        val notificationStates = active?.let { session ->
            JSONObject(store.readNotificationStates(session).mapKeys { it.key.toString() }).toString()
        } ?: (allPrefs["notification_user_states"] as? String ?: "{}")
        val nodeStates = active?.let { session ->
            JSONObject(store.readNodeStates(session).mapKeys { it.key.toString() }).toString()
        } ?: (allPrefs["node_states"] as? String ?: "{}")
        json.put("notification_states", notificationStates)
        json.put("node_states", nodeStates)
        if (active != null) json.put("monitor_state_owner", offlineCacheOwner(active))

        return json
    }

    // ============ Create backup ============

    fun generateFileName(timestamp: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        return FILE_PREFIX + sdf.format(Date(timestamp)) + FILE_EXT
    }

    fun createBackup(
        context: Context,
        out: OutputStream,
        password: String = "",
        appVersion: String = ""
    ): BackupInfo {
        val store = SessionStore(context)
        val isEncrypted = password.isNotBlank()
        // همیشه توکن‌ها را شامل می‌کنیم تا بازیابی حساب‌ها کار کند؛
        // هشدار امنیتی برای بکاپ بدون رمز در UI نمایش داده می‌شود.
        val payload = buildPayload(store, includeTokens = true)
        val meta = JSONObject().apply {
            put("v", BACKUP_VERSION)
            put("ts", System.currentTimeMillis())
            put("app", appVersion)
            put("encrypted", isEncrypted)
            if (isEncrypted) put("enc", "AES-256-GCM/PBKDF2-SHA256")
        }
        val container = JSONObject().apply {
            put("_meta", meta)
            put("data", payload)
        }
        val raw = container.toString(2).toByteArray(Charsets.UTF_8)
        val outBytes = if (isEncrypted) BackupFileCodec.encrypt(raw, password) else {
            BackupFileCodec.checkSize(raw.size)
            raw
        }
        out.use { it.write(outBytes) }

        store.saveLastBackupAt(meta.getLong("ts"))
        store.saveLastBackupSuccess(true)
        store.saveLastBackupMessage(context.getString(R.string.bk_ok))

        return BackupInfo(
            version = meta.getInt("v"),
            createdAt = meta.getLong("ts"),
            appVersion = meta.optString("app", ""),
            accountsCount = payload.optJSONArray("accounts")?.length() ?: 0,
            debtorsCount = payload.optJSONArray("debtors")?.length() ?: 0,
            encrypted = password.isNotBlank(),
            appLockEnabled = payload.optJSONObject("app_lock")?.optBoolean("enabled", false) ?: false,
            appLockTimeoutSecs = payload.optJSONObject("app_lock")?.optInt("timeout", 0) ?: 0
        )
    }

    // ============ Inspect/restore ============

    fun inspect(context: Context, input: InputStream, password: String = ""): BackupInfo {
        val decoded = readContainer(input, password)
        return parseBackupInfo(decoded.container, decoded.encrypted)
    }

    private data class DecodedBackup(val container: JSONObject, val encrypted: Boolean)

    /** بازرسی و بازیابی دقیقاً یک مسیرِ محدود و احرازشده را طی می‌کنند. */
    private fun readContainer(input: InputStream, password: String): DecodedBackup {
        val bytes = input.use { BackupFileCodec.readBounded(it) }
        if (!BackupFileCodec.isModern(bytes)) {
            // CBC قدیمی magic ندارد؛ ابتدا JSON معتبر را می‌پذیریم، نه صرفاً
            // شروع‌شدن با «{» که ممکن است اولین بایتِ salt تصادفی هم باشد.
            val plain = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (_: JSONException) { null }
            if (plain != null) return DecodedBackup(plain, encrypted = false)
        }
        val raw = BackupFileCodec.decrypt(bytes, password)
        val container = try { JSONObject(String(raw, Charsets.UTF_8)) } catch (e: JSONException) {
            throw BackupFileException(BackupFileError.INVALID, e)
        }
        return DecodedBackup(container, encrypted = true)
    }

    private fun parseBackupInfo(obj: JSONObject, encrypted: Boolean): BackupInfo {
        val meta = obj.optJSONObject("_meta") ?: throw BackupFileException(BackupFileError.INVALID)
        val data = obj.optJSONObject("data") ?: throw BackupFileException(BackupFileError.INVALID)
        val version = meta.optInt("v", 0)
        if (version <= 0) throw BackupFileException(BackupFileError.INVALID)
        if (version > BACKUP_VERSION) throw BackupFileException(BackupFileError.UNSUPPORTED)
        return BackupInfo(
            version = version,
            createdAt = meta.optLong("ts", 0L),
            appVersion = meta.optString("app", ""),
            accountsCount = data.optJSONArray("accounts")?.length() ?: 0,
            debtorsCount = data.optJSONArray("debtors")?.length() ?: 0,
            encrypted = encrypted,
            appLockEnabled = data.optJSONObject("app_lock")?.optBoolean("enabled", false) ?: false,
            appLockTimeoutSecs = data.optJSONObject("app_lock")?.optInt("timeout", 0) ?: 0
        )
    }

    fun restoreBackup(
        context: Context,
        input: InputStream,
        password: String = "",
        restoreAccounts: Boolean = true,
        restoreDebtors: Boolean = true,
        restoreSettings: Boolean = true,
        /**
         * True only after the user authenticated for a lock change (or the
         * lock state is unchanged). Without it the current lock/timeout are
         * kept: restoring a file must never silently weaken or enable the
         * app lock.
         */
        allowLockChange: Boolean = false
    ): Pair<Int, String> {
        val decoded = readContainer(input, password)
        val container = decoded.container
        // تمامِ احراز اصالت و اعتبارسنجیِ نسخه/ساختار پیش از اولین نوشتن در prefs.
        parseBackupInfo(container, decoded.encrypted)
        val data = container.getJSONObject("data")
        val store = SessionStore(context)
        var restored = 0

        if (restoreSettings) {
            // تم
            data.optJSONObject("theme")?.let { t ->
                val lamp = runCatching {
                    com.mrm.pgmanager.ui.theme.LampColor.valueOf(t.optString("lamp", "GOLD"))
                }.getOrDefault(com.mrm.pgmanager.ui.theme.LampColor.GOLD)
                val custom = t.optLong("custom", -1L).takeIf { it >= 0L }?.let { androidx.compose.ui.graphics.Color(it) }
                store.saveTheme(com.mrm.pgmanager.ui.theme.ThemeState(
                    lamp = lamp,
                    customColor = custom,
                    isDark = t.optBoolean("dark", false),
                    followSystem = t.optBoolean("follow_system", false),
                    amoledDark = t.optBoolean("amoled", false)
                ))
                // The original field was relative to the device; v2 is relative to the app default.
                // Backups without either field leave the current preference unchanged.
                val current = store.readUiPrefs()
                val fontPercent = when {
                    t.has("font_scale_percent_v2") && !t.isNull("font_scale_percent_v2") ->
                        t.optInt("font_scale_percent_v2", current.fontScalePercent)
                    t.has("font_scale_percent") && !t.isNull("font_scale_percent") -> {
                        val legacy = t.optInt("font_scale_percent", Int.MIN_VALUE)
                        if (legacy == Int.MIN_VALUE) current.fontScalePercent
                        else AppFontScale.fromLegacyPercent(legacy)
                    }
                    else -> null
                }
                if (fontPercent != null) store.saveUiPrefs(current.copy(fontScalePercent = fontPercent))
                restored++
            }
            // قفل برنامه — فقط اگر دستگاه بیومتریک/پین فعال دارد، قفل بازیابی شود
            // (در غیر این صورت کاربر بدون امکان بازکردن قفل گیر نمی‌افتد).
            data.optJSONObject("app_lock")?.let { a ->
                if (allowLockChange) {
                    val canAuthenticate = androidx.biometric.BiometricManager.from(context)
                        .canAuthenticate(appLockAuthenticators(android.os.Build.VERSION.SDK_INT)) ==
                        androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
                    store.saveAppLock(restoredAppLockEnabled(a.optBoolean("enabled", false), canAuthenticate))
                    store.saveAppLockTimeoutSecs(a.optInt("timeout", 0))
                    restored++
                }
                // else: keep current lock + timeout untouched.
            }
            // حالت نمایش
            data.optString("view_mode", "").takeIf { it.isNotBlank() }?.let { vm ->
                runCatching { store.saveViewMode(com.mrm.pgmanager.data.model.ViewMode.valueOf(vm)) }
                restored++
            }
            // الگوی نام
            data.optJSONObject("username_pattern")?.let { p ->
                store.saveUsernamePattern(com.mrm.pgmanager.data.model.UsernamePattern(
                    prefix = p.optString("prefix", "user"),
                    randomDigits = p.optInt("digits", 4).coerceIn(3, 6),
                    sequentialStart = p.optInt("start", 1).coerceIn(1, 999998),
                    sequential = p.optBoolean("sequential", false)
                ))
                restored++
            }
            // پایش
            data.optJSONObject("monitoring")?.let { m ->
                store.saveMonitoringSettings(com.mrm.pgmanager.data.model.MonitoringSettings(
                    autoRefreshEnabled = m.optBoolean("auto", true),
                    refreshIntervalSeconds = m.optInt("interval", 10).coerceIn(5, 3600),
                    refreshWhileAppOpen = m.optBoolean("always", false),
                    notificationsEnabled = m.optBoolean("notify_enabled", true),
                    notifyUserActions = m.optBoolean("notify_actions", true),
                    notifyLimited = m.optBoolean("notify_limited", true),
                    notifyExpired = m.optBoolean("notify_expired", true),
                    notifyNearLimit = m.optBoolean("notify_near_limit", true),
                    nearLimitPercent = m.optInt("limit_percent", 80),
                    notifyNearExpiry = m.optBoolean("notify_near_expiry", true),
                    nearExpiryDays = m.optInt("expiry_days", 1),
                    notifySystemHealth = m.optBoolean("notify_system", true),
                    cpuThreshold = m.optInt("cpu", 85),
                    ramThreshold = m.optInt("ram", 85),
                    diskThreshold = m.optInt("disk", 90),
                    notifyPanelOffline = m.optBoolean("notify_panel_offline", true),
                    notifyNodeOffline = m.optBoolean("notify_node_offline", true),
                    offlineCacheEnabled = m.optBoolean("offline_cache", true),
                    notifyCapacity = m.optBoolean("notify_capacity", false),
                    capacityOnlineLimit = m.optInt("capacity_online", 500),
                    debtorAutoDisableEnabled = m.optBoolean("debtor_auto_disable", false),
                    debtorAutoDisableAfterHours = m.optInt("debtor_auto_hours", 24).coerceIn(1, 720),
                    notifyDebtor = m.optBoolean("notify_debtor", true),
                    notifyDebtorOverdue = m.optBoolean("notify_debtor_overdue", true),
                    debtorCurrency = m.optString("debtor_currency", "")
                ))
                restored++
            }
            // زبان (بکاپ‌های قدیمی ندارند؛ در آن صورت دست‌نخورده می‌ماند)
            data.optString("app_language", "").takeIf { it in setOf("system", "fa", "en") }?.let {
                store.saveAppLanguage(it)
                restored++
            }
            data.optJSONObject("ui_prefs")?.let { u ->
                val current = store.readUiPrefs()
                store.saveUiPrefs(current.copy(
                    hapticsEnabled = u.optBoolean("haptics", current.hapticsEnabled),
                    reduceMotion = u.optBoolean("reduce_motion", current.reduceMotion),
                    secureScreen = u.optBoolean("secure_screen", current.secureScreen),
                    fontScalePercent = if (u.has("font_scale_percent_v2")) u.optInt("font_scale_percent_v2", current.fontScalePercent) else current.fontScalePercent
                ))
                restored++
            }
            data.optJSONObject("backup_settings")?.let { b ->
                // پوشه و رمز دستگاه‌محورند و بازیابی نمی‌شوند؛ پوشهٔ فعلی می‌ماند.
                val folder = store.readBackupUri()
                store.saveBackupIntervalHours(b.optInt("interval_hours", store.readBackupIntervalHours()))
                store.saveBackupKeepCount(b.optInt("keep_count", store.readBackupKeepCount()))
                // پوشهٔ دستگاه دیگر مجوز ماندگار ندارد؛ فعال فقط اگر مقصد واقعاً آماده است.
                val enabled = b.optBoolean("enabled", false) && backupDestinationReady(context, folder)
                store.saveBackupEnabled(enabled)
                com.mrm.pgmanager.work.BackupWorker.schedule(
                    context, if (enabled) store.readBackupIntervalHours() else 0
                )
                restored++
            }
        }

        if (restoreAccounts) {
            val accArr = data.optJSONArray("accounts")
            if (accArr != null) {
                val accs = mutableListOf<com.mrm.pgmanager.data.model.Session>()
                for (i in 0 until accArr.length()) {
                    val o = accArr.optJSONObject(i) ?: continue
                    val base = o.optString("base"); val tok = o.optString("token")
                    if (base.isBlank() || tok.isBlank()) continue
                    accs.add(com.mrm.pgmanager.data.model.Session(base, tok, o.optString("username")))
                }
                // Replace semantics, same as debtors: a present-but-empty
                // accounts section clears saved accounts (the restore
                // confirm shows the counts first). Previously empty wiped
                // debtors but silently kept accounts.
                store.saveAccounts(accs)
                if (accs.isNotEmpty()) {
                    val activeBase = data.optString("active_base", "")
                    val activeUser = data.optString("active_username", "")
                    val activeApiKey = if (data.has("active_api_key")) data.optBoolean("active_api_key") else null
                    val toActivate = accs.firstOrNull {
                        it.baseUrl == activeBase && it.username == activeUser &&
                            (activeApiKey == null || it.isApiKey == activeApiKey)
                    } ?: accs.first()
                    store.setActive(toActivate)
                    restored += accs.size
                } else {
                    store.clearActiveOnly()
                }
            }
        }

        // Older backups have no owner for these baselines and cannot be attributed safely.
        // New backups restore them only when the exact active credential matches.
        val activeSession = store.read()
        if (restoreSettings && activeSession != null &&
            data.optString("monitor_state_owner", "") == offlineCacheOwner(activeSession)) {
            val notificationStates = runCatching {
                val values = JSONObject(data.getString("notification_states"))
                values.keys().asSequence().associate { it.toLong() to values.getString(it) }
            }.getOrNull()
            val nodeStates = runCatching {
                val values = JSONObject(data.getString("node_states"))
                values.keys().asSequence().associate { it.toInt() to values.getBoolean(it) }
            }.getOrNull()
            if (notificationStates != null && nodeStates != null) {
                store.saveNotificationStates(activeSession, notificationStates)
                store.saveNodeStates(activeSession, nodeStates)
            }
        }

        if (restoreDebtors) {
            val dArr = data.optJSONArray("debtors")
            if (dArr != null) {
                val map = mutableMapOf<String, com.mrm.pgmanager.data.model.DebtorInfo>()
                for (i in 0 until dArr.length()) {
                    val o = dArr.optJSONObject(i) ?: continue
                    val username = o.optString("username"); val base = o.optString("baseUrl")
                    if (username.isBlank() || base.isBlank()) continue
                    val d = com.mrm.pgmanager.data.model.DebtorInfo(
                        username = username, baseUrl = base,
                        amount = o.optLong("amount", 0L),
                        currency = o.optString("currency", "").ifBlank { "" },
                        markedAt = o.optLong("markedAt", System.currentTimeMillis()),
                        notes = o.optString("notes", ""),
                        autoDisabled = o.optBoolean("autoDisabled", false),
                        // بک‌آپ شاهدِ وضعیتِ فعلیِ سرور نیست؛ مالکیتِ قطع عمداً بازیابی نمی‌شود.
                        userId = o.optLong("userId", 0L),
                        autoDisabledByApp = false,
                        ownerAdmin = o.optString("ownerAdmin", "")
                    )
                    map[store.debtorKey(base, username)] = d
                }
                store.saveDebtors(map)
                restored += map.size
            }
        }

        val msg = context.getString(R.string.bk_restored, restored)
        store.saveLastBackupAt(System.currentTimeMillis())
        store.saveLastBackupSuccess(true)
        store.saveLastBackupMessage(msg)
        return restored to msg
    }

    // ============ Retention: cleanup old backups in URI ============

    fun pruneBackups(context: Context, dirUri: Uri, keep: Int) {
        val contentResolver = context.contentResolver
        val childUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
            dirUri,
            android.provider.DocumentsContract.getTreeDocumentId(dirUri)
        )
        data class Entry(val name: String, val docId: String)
        val files = contentResolver.query(childUri,
            arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null)?.use { c ->
            val idIdx = c.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val out = mutableListOf<Entry>()
            while (c.moveToNext()) {
                val name = c.getString(nameIdx) ?: continue
                val docId = c.getString(idIdx) ?: continue
                if (name.startsWith(FILE_PREFIX) && name.endsWith(FILE_EXT)) out.add(Entry(name, docId))
            }
            out
        } ?: return

        if (files.size <= keep) return
        files.sortBy { it.name }
        val toRemove = files.take(files.size - keep)
        toRemove.forEach { (_, docId) ->
            val delUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(dirUri, docId)
            runCatching { contentResolver.delete(delUri, null, null) }
        }
    }
}
