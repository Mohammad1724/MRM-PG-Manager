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
        // One snapshot: accounts and active must agree even if a
        // logout/switch lands mid-backup.
        val (accountsSnapshot, activeSnapshot) = store.accountsSnapshot()
        json.put("accounts", JSONArray().apply {
            accountsSnapshot.forEach { acc ->
                put(JSONObject()
                    .put("base", acc.baseUrl)
                    .put("token", if (includeTokens) acc.token else "")
                    .put("username", acc.username))
            }
        })
        val active = activeSnapshot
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
            put("custom", CustomColorCodec.encode(t.customColor))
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

        // === ترتیب دستی تمپلت‌ها (محلی؛ پنل endpoint ندارد) ===
        json.put("template_orders", JSONObject().apply {
            store.readAllTemplateOrders().forEach { (key, ids) ->
                put(key, org.json.JSONArray(ids))
            }
        })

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
            put("poolland_auto_record", u.poollandAutoRecordSales)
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
        // Millis suffix: two backups in the same second (manual + auto)
        // used to collide, and the provider's " (1)" duplicate then fell
        // outside the prune pattern while the fresh file could be pruned.
        val sdf = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)
        return FILE_PREFIX + sdf.format(Date(timestamp)) + FILE_EXT
    }

    /** Names this app itself generates (current and pre-millis formats). */
    internal val AUTO_BACKUP_NAME = Regex("^mrm-backup-[0-9]{8}-[0-9]{6}(-[0-9]{3})?[.]mbak$")

    internal data class PruneEntry(val name: String, val docId: String, val lastModified: Long)

    /**
     * Which entries prune may delete. Only app-generated names are
     * candidates: a manual file the user copied into the folder
     * (mrm-backup-manual.mbak, a " (1)" duplicate, ...) is neither
     * counted nor deleted. Oldest by modification time goes first -- a
     * just-copied manual backup with an old name timestamp is fresh,
     * not old. [protectDocId] (the file just created) is never deleted,
     * even if clock skew makes it look oldest; the next-oldest goes
     * instead so the total still lands on [keep].
     */
    internal fun pruneSelection(
        entries: List<PruneEntry>,
        keep: Int,
        protectDocId: String? = null
    ): List<PruneEntry> {
        val candidates = entries.filter { AUTO_BACKUP_NAME.matches(it.name) }
        if (candidates.size <= keep) return emptyList()
        val sorted = candidates.sortedWith(
            compareBy<PruneEntry> { it.lastModified }.thenBy { it.name }
        )
        return sorted
            .filter { it.docId != protectDocId }
            .take(candidates.size - keep)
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

    // ---- Strict field readers -------------------------------------------
    // org.json's opt* coercion silently turns "yes"/123/{} into defaults,
    // which is how invalid records used to be skipped or half-applied
    // while the confirm dialog showed the raw array lengths as counts.
    // A field that is present with the wrong type makes the whole file
    // invalid, before anything is written.

    private fun invalidBackup(): Nothing = throw BackupFileException(BackupFileError.INVALID)

    private fun JSONObject.strictObject(key: String): JSONObject? = when {
        !has(key) || isNull(key) -> null
        get(key) is JSONObject -> getJSONObject(key)
        else -> invalidBackup()
    }

    private fun JSONObject.strictArray(key: String): JSONArray? = when {
        !has(key) || isNull(key) -> null
        get(key) is JSONArray -> getJSONArray(key)
        else -> invalidBackup()
    }

    private fun JSONObject.strictBoolean(key: String, default: Boolean): Boolean = when {
        !has(key) || isNull(key) -> default
        get(key) is Boolean -> getBoolean(key)
        else -> invalidBackup()
    }

    private fun JSONObject.strictInt(key: String, default: Int): Int = when {
        !has(key) || isNull(key) -> default
        get(key) is Number -> {
            val value = (get(key) as Number).toDouble()
            if (value % 1.0 != 0.0 || value < Int.MIN_VALUE || value > Int.MAX_VALUE) invalidBackup()
            value.toInt()
        }
        else -> invalidBackup()
    }

    private fun JSONObject.strictLong(key: String, default: Long): Long = when {
        !has(key) || isNull(key) -> default
        get(key) is Number -> {
            val value = (get(key) as Number).toDouble()
            if (value % 1.0 != 0.0) invalidBackup()
            (get(key) as Number).toLong()
        }
        else -> invalidBackup()
    }

    private fun JSONObject.strictString(key: String, default: String = ""): String = when {
        !has(key) || isNull(key) -> default
        get(key) is String -> getString(key)
        else -> invalidBackup()
    }

    /**
     * A restored panel address must pass the same rule as the login form
     * and must be https: a crafted/edited backup must not point a saved
     * token at a cleartext (or otherwise unparseable) endpoint. Returns
     * the normalized base URL the app itself would have stored.
     */
    private fun validatedPanelBase(raw: String): String {
        if (raw.isBlank() || raw.length > 2048) invalidBackup()
        val parsed = parsePanelAddress(raw)
        if (parsed !is PanelAddressResult.Ok || parsed.address.isHttp) invalidBackup()
        return parsed.address.baseUrl
    }

    /**
     * Every account record, validated. Null when the section is absent;
     * an invalid or duplicate record rejects the whole file instead of
     * being silently dropped (which made the preview count a lie).
     */
    private fun parseAccounts(data: JSONObject): List<com.mrm.pgmanager.data.model.Session>? {
        val array = data.strictArray("accounts") ?: return null
        val accounts = mutableListOf<com.mrm.pgmanager.data.model.Session>()
        val seen = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: invalidBackup()
            val base = validatedPanelBase(entry.strictString("base"))
            val token = entry.strictString("token")
            val username = entry.strictString("username")
            if (token.isBlank() || token.length > 8192 ||
                token.any { it.isWhitespace() || it.isISOControl() } ||
                username.length > 256
            ) invalidBackup()
            val session = com.mrm.pgmanager.data.model.Session(base, token, username)
            if (!seen.add("$base|$username|${session.isApiKey}")) invalidBackup()
            accounts.add(session)
        }
        return accounts
    }

    /** Every debtor record, validated the same way as [parseAccounts]. */
    private fun parseDebtors(
        data: JSONObject
    ): Map<String, com.mrm.pgmanager.data.model.DebtorInfo>? {
        val array = data.strictArray("debtors") ?: return null
        val debtors = mutableMapOf<String, com.mrm.pgmanager.data.model.DebtorInfo>()
        val now = System.currentTimeMillis()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: invalidBackup()
            val username = entry.strictString("username")
            val base = validatedPanelBase(entry.strictString("baseUrl"))
            val amount = entry.strictLong("amount", 0L)
            val markedAt = entry.strictLong("markedAt", 0L)
            val userId = entry.strictLong("userId", 0L)
            val currency = entry.strictString("currency")
            val notes = entry.strictString("notes")
            val ownerAdmin = entry.strictString("ownerAdmin")
            if (username.isBlank() || username.length > 256 ||
                amount < 0L || markedAt < 0L || userId < 0L ||
                currency.length > 16 || notes.length > 2000 || ownerAdmin.length > 256
            ) invalidBackup()
            val debtor = com.mrm.pgmanager.data.model.DebtorInfo(
                username = username,
                baseUrl = base,
                amount = amount,
                currency = currency,
                // A future mark would postpone the overdue warning; the
                // backup cannot prove a future start, so clamp to now.
                markedAt = markedAt.coerceAtMost(now),
                notes = notes,
                autoDisabled = entry.strictBoolean("autoDisabled", false),
                // بک‌آپ شاهدِ وضعیتِ فعلیِ سرور نیست؛ مالکیتِ قطع عمداً بازیابی نمی‌شود.
                userId = userId,
                autoDisabledByApp = false,
                ownerAdmin = ownerAdmin
            )
            val key = "$base|$username"
            if (debtors.put(key, debtor) != null) invalidBackup()
        }
        return debtors
    }

    /** Strictly typed monitoring section; shared by inspect and restore. */
    private fun parseMonitoring(data: JSONObject): com.mrm.pgmanager.data.model.MonitoringSettings? {
        val m = data.strictObject("monitoring") ?: return null
        return com.mrm.pgmanager.data.model.MonitoringSettings(
            autoRefreshEnabled = m.strictBoolean("auto", true),
            refreshIntervalSeconds = m.strictInt("interval", 10).coerceIn(5, 3600),
            refreshWhileAppOpen = m.strictBoolean("always", false),
            notificationsEnabled = m.strictBoolean("notify_enabled", true),
            notifyUserActions = m.strictBoolean("notify_actions", true),
            notifyLimited = m.strictBoolean("notify_limited", true),
            notifyExpired = m.strictBoolean("notify_expired", true),
            notifyNearLimit = m.strictBoolean("notify_near_limit", true),
            nearLimitPercent = m.strictInt("limit_percent", 80).coerceIn(10, 100),
            notifyNearExpiry = m.strictBoolean("notify_near_expiry", true),
            nearExpiryDays = m.strictInt("expiry_days", 1).coerceIn(1, 30),
            notifySystemHealth = m.strictBoolean("notify_system", true),
            cpuThreshold = m.strictInt("cpu", 85).coerceIn(50, 100),
            ramThreshold = m.strictInt("ram", 85).coerceIn(50, 100),
            diskThreshold = m.strictInt("disk", 90).coerceIn(50, 100),
            notifyPanelOffline = m.strictBoolean("notify_panel_offline", true),
            notifyNodeOffline = m.strictBoolean("notify_node_offline", true),
            offlineCacheEnabled = m.strictBoolean("offline_cache", true),
            notifyCapacity = m.strictBoolean("notify_capacity", false),
            capacityOnlineLimit = m.strictInt("capacity_online", 500).coerceIn(10, 10000),
            debtorAutoDisableEnabled = m.strictBoolean("debtor_auto_disable", false),
            debtorAutoDisableAfterHours = m.strictInt("debtor_auto_hours", 24).coerceIn(1, 720),
            notifyDebtor = m.strictBoolean("notify_debtor", true),
            notifyDebtorOverdue = m.strictBoolean("notify_debtor_overdue", true),
            debtorCurrency = m.strictString("debtor_currency").take(16)
        )
    }

    private fun parseBackupInfo(obj: JSONObject, encrypted: Boolean): BackupInfo {
        val meta = obj.strictObject("_meta") ?: invalidBackup()
        val data = obj.strictObject("data") ?: invalidBackup()
        val version = meta.strictInt("v", 0)
        if (version <= 0) invalidBackup()
        if (version > BACKUP_VERSION) throw BackupFileException(BackupFileError.UNSUPPORTED)
        val appLock = data.strictObject("app_lock")
        // Wrong-typed settings must reject at inspect time too, not only
        // after the user confirms the restore.
        parseMonitoring(data)
        return BackupInfo(
            version = version,
            createdAt = meta.strictLong("ts", 0L),
            appVersion = meta.strictString("app"),
            // Counts are the validated record counts restore will apply,
            // not raw array lengths including records it would drop.
            accountsCount = parseAccounts(data)?.size ?: 0,
            debtorsCount = parseDebtors(data)?.size ?: 0,
            encrypted = encrypted,
            appLockEnabled = appLock?.strictBoolean("enabled", false) ?: false,
            appLockTimeoutSecs = (appLock?.strictInt("timeout", 0) ?: 0).coerceIn(0, 3600)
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

        // Parse and validate EVERYTHING into staged writes first; only
        // then commit once. Any invalid section rejects the file with
        // the existing preferences untouched.
        val stages = mutableListOf<(android.content.SharedPreferences.Editor) -> Unit>()
        var restored = 0
        var backupScheduleHours: Int? = null
        var activeAfter: com.mrm.pgmanager.data.model.Session? = store.read()

        if (restoreSettings) {
            var uiPrefsAfter = store.readUiPrefs()
            var uiPrefsDirty = false
            // تم
            data.strictObject("theme")?.let { t ->
                val lampName = t.strictString("lamp", "GOLD")
                val lamp = runCatching {
                    com.mrm.pgmanager.ui.theme.LampColor.valueOf(lampName)
                }.getOrElse { invalidBackup() }
                // Same codec as the preference: standard ARGB now, and
                // the legacy packed value in old backups still recovers.
                // Only the -1 sentinel means "no custom color".
                val customRaw = t.strictLong("custom", CustomColorCodec.NONE)
                val theme = com.mrm.pgmanager.ui.theme.ThemeState(
                    lamp = lamp,
                    customColor = CustomColorCodec.decode(customRaw),
                    isDark = t.strictBoolean("dark", false),
                    followSystem = t.strictBoolean("follow_system", false),
                    amoledDark = t.strictBoolean("amoled", false)
                )
                stages.add { editor -> store.stageTheme(editor, theme) }
                // The original field was relative to the device; v2 is relative to the app default.
                // Backups without either field leave the current preference unchanged.
                val fontPercent = when {
                    t.has("font_scale_percent_v2") && !t.isNull("font_scale_percent_v2") ->
                        t.strictInt("font_scale_percent_v2", uiPrefsAfter.fontScalePercent)
                    t.has("font_scale_percent") && !t.isNull("font_scale_percent") ->
                        AppFontScale.fromLegacyPercent(t.strictInt("font_scale_percent", 100))
                    else -> null
                }
                if (fontPercent != null) {
                    uiPrefsAfter = uiPrefsAfter.copy(fontScalePercent = fontPercent)
                    uiPrefsDirty = true
                }
                restored++
            }
            // قفل برنامه — فقط اگر دستگاه بیومتریک/پین فعال دارد، قفل بازیابی شود
            // (در غیر این صورت کاربر بدون امکان بازکردن قفل گیر نمی‌افتد).
            data.strictObject("app_lock")?.let { a ->
                val enabled = a.strictBoolean("enabled", false)
                val timeout = a.strictInt("timeout", 0).coerceIn(0, 3600)
                if (allowLockChange) {
                    val canAuthenticate = androidx.biometric.BiometricManager.from(context)
                        .canAuthenticate(appLockAuthenticators(android.os.Build.VERSION.SDK_INT)) ==
                        androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
                    val applied = restoredAppLockEnabled(enabled, canAuthenticate)
                    stages.add { editor -> store.stageAppLock(editor, applied, timeout) }
                    restored++
                }
                // else: keep current lock + timeout untouched (and uncounted).
            }
            // حالت نمایش
            if (data.has("view_mode") && !data.isNull("view_mode")) {
                val modeName = data.strictString("view_mode")
                val mode = runCatching {
                    com.mrm.pgmanager.data.model.ViewMode.valueOf(modeName)
                }.getOrElse { invalidBackup() }
                stages.add { editor -> store.stageViewMode(editor, mode) }
                restored++
            }
            data.strictObject("template_orders")?.let { orders ->
                val parsed = mutableMapOf<String, List<Int>>()
                orders.keys().forEach { key ->
                    val arr = orders.optJSONArray(key) ?: invalidBackup()
                    parsed[key] = (0 until arr.length()).map { i ->
                        val value = arr.opt(i)
                        (value as? Number)?.toInt()?.takeIf { it > 0 } ?: invalidBackup()
                    }.distinct()
                }
                if (parsed.isNotEmpty()) {
                    stages.add { editor -> store.stageTemplateOrders(editor, parsed) }
                    restored++
                }
            }
            // الگوی نام
            data.strictObject("username_pattern")?.let { p ->
                val pattern = com.mrm.pgmanager.data.model.UsernamePattern(
                    // Same alphabet the settings field enforces; a restored
                    // prefix must not inject spaces/symbols into usernames.
                    prefix = p.strictString("prefix", "user")
                        .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                        .take(24).ifBlank { "user" },
                    randomDigits = p.strictInt("digits", 4).coerceIn(3, 6),
                    sequentialStart = p.strictInt("start", 1).coerceIn(1, 999998),
                    sequential = p.strictBoolean("sequential", false)
                )
                stages.add { editor -> store.stageUsernamePattern(editor, pattern) }
                restored++
            }
            // پایش — آستانه‌ها به بازه‌های خودِ تنظیمات محدود می‌شوند تا
            // مقدارِ دست‌کاری‌شده هشدار را بی‌صدا خاموش/همیشه‌روشن نکند.
            parseMonitoring(data)?.let { monitoring ->
                stages.add { editor -> store.stageMonitoringSettings(editor, monitoring) }
                restored++
            }
            // زبان (بکاپ‌های قدیمی ندارند؛ در آن صورت دست‌نخورده می‌ماند)
            if (data.has("app_language") && !data.isNull("app_language")) {
                val language = data.strictString("app_language")
                if (language !in setOf("system", "fa", "en")) invalidBackup()
                stages.add { editor -> store.stageAppLanguage(editor, language) }
                restored++
            }
            data.strictObject("ui_prefs")?.let { u ->
                uiPrefsAfter = uiPrefsAfter.copy(
                    hapticsEnabled = u.strictBoolean("haptics", uiPrefsAfter.hapticsEnabled),
                    reduceMotion = u.strictBoolean("reduce_motion", uiPrefsAfter.reduceMotion),
                    secureScreen = u.strictBoolean("secure_screen", uiPrefsAfter.secureScreen),
                    fontScalePercent = if (u.has("font_scale_percent_v2") && !u.isNull("font_scale_percent_v2")) {
                        u.strictInt("font_scale_percent_v2", uiPrefsAfter.fontScalePercent)
                    } else uiPrefsAfter.fontScalePercent,
                    // Older backups have no such field: keep the current
                    // toggle instead of silently flipping it either way.
                    poollandAutoRecordSales = u.strictBoolean(
                        "poolland_auto_record", uiPrefsAfter.poollandAutoRecordSales
                    )
                )
                uiPrefsDirty = true
                restored++
            }
            if (uiPrefsDirty) {
                val merged = uiPrefsAfter
                stages.add { editor -> store.stageUiPrefs(editor, merged) }
            }
            data.strictObject("backup_settings")?.let { b ->
                // پوشه و رمز دستگاه‌محورند و بازیابی نمی‌شوند؛ پوشهٔ فعلی می‌ماند.
                val interval = b.strictInt("interval_hours", store.readBackupIntervalHours())
                    .coerceIn(0, 720)
                val keep = b.strictInt("keep_count", store.readBackupKeepCount())
                    .coerceIn(2, 30)
                // پوشهٔ دستگاه دیگر مجوز ماندگار ندارد؛ فعال فقط اگر مقصد واقعاً آماده است.
                val enabled = b.strictBoolean("enabled", false) &&
                    backupDestinationReady(context, store.readBackupUri())
                stages.add { editor -> store.stageBackupSettings(editor, enabled, interval, keep) }
                backupScheduleHours = if (enabled) interval else 0
                restored++
            }
        }

        if (restoreAccounts) {
            parseAccounts(data)?.let { accounts ->
                // Replace semantics, same as debtors: a present-but-empty
                // accounts section clears saved accounts (the restore
                // confirm shows the counts first).
                stages.add { editor -> store.stageAccounts(editor, accounts) }
                val active = if (accounts.isEmpty()) {
                    null
                } else {
                    val activeBase = data.strictString("active_base")
                        .takeIf { it.isNotBlank() }
                        ?.let { raw ->
                            (parsePanelAddress(raw) as? PanelAddressResult.Ok)?.address?.baseUrl
                        }
                    val activeUser = data.strictString("active_username")
                    val activeApiKey = if (data.has("active_api_key") && !data.isNull("active_api_key")) {
                        data.strictBoolean("active_api_key", false)
                    } else null
                    accounts.firstOrNull {
                        it.baseUrl == activeBase && it.username == activeUser &&
                            (activeApiKey == null || it.isApiKey == activeApiKey)
                    } ?: accounts.first()
                }
                stages.add { editor -> store.stageActive(editor, active) }
                activeAfter = active
                restored += accounts.size
            }
        }

        // Older backups have no owner for these baselines and cannot be attributed safely.
        // New backups restore them only when the exact active credential matches.
        val ownerSession = activeAfter
        if (restoreSettings && ownerSession != null &&
            data.strictString("monitor_state_owner") == offlineCacheOwner(ownerSession)
        ) {
            val notificationStates = parseNotificationStates(data)
            val nodeStates = parseNodeStates(data)
            if (notificationStates != null && nodeStates != null) {
                stages.add { editor ->
                    store.stageMonitoringStates(editor, ownerSession, notificationStates, nodeStates)
                }
            }
        }

        if (restoreDebtors) {
            parseDebtors(data)?.let { debtors ->
                stages.add { editor -> store.stageDebtors(editor, debtors) }
                restored += debtors.size
            }
        }

        val msg = context.getString(R.string.bk_restored, restored)
        stages.add { editor ->
            store.stageLastBackup(editor, System.currentTimeMillis(), true, msg)
        }
        if (!store.applyAtomically { editor -> stages.forEach { it(editor) } }) {
            throw IllegalStateException("Restore could not be written")
        }
        // Scheduling is a side effect outside prefs: only after the
        // commit lands, never for a restore that failed validation.
        backupScheduleHours?.let { hours ->
            com.mrm.pgmanager.work.BackupWorker.schedule(context, hours)
        }
        return restored to msg
    }

    private fun parseNotificationStates(data: JSONObject): Map<Long, String>? {
        if (!data.has("notification_states") || data.isNull("notification_states")) return null
        val values = try {
            JSONObject(data.strictString("notification_states"))
        } catch (e: JSONException) {
            invalidBackup()
        }
        return values.keys().asSequence().associate { key ->
            val id = key.toLongOrNull() ?: invalidBackup()
            val state = values.get(key)
            if (state !is String) invalidBackup()
            id to state
        }
    }

    private fun parseNodeStates(data: JSONObject): Map<Int, Boolean>? {
        if (!data.has("node_states") || data.isNull("node_states")) return null
        val values = try {
            JSONObject(data.strictString("node_states"))
        } catch (e: JSONException) {
            invalidBackup()
        }
        return values.keys().asSequence().associate { key ->
            val id = key.toIntOrNull() ?: invalidBackup()
            val state = values.get(key)
            if (state !is Boolean) invalidBackup()
            id to state
        }
    }

    // ============ Retention: cleanup old backups in URI ============

    fun pruneBackups(
        context: Context,
        dirUri: Uri,
        keep: Int,
        protectDocId: String? = null
    ) {
        val contentResolver = context.contentResolver
        val childUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
            dirUri,
            android.provider.DocumentsContract.getTreeDocumentId(dirUri)
        )
        val files = contentResolver.query(childUri,
            arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED),
            null, null, null)?.use { c ->
            val idIdx = c.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val modifiedIdx = c.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val out = mutableListOf<PruneEntry>()
            while (c.moveToNext()) {
                val name = c.getString(nameIdx) ?: continue
                val docId = c.getString(idIdx) ?: continue
                val modified = if (modifiedIdx >= 0 && !c.isNull(modifiedIdx)) {
                    c.getLong(modifiedIdx)
                } else 0L
                out.add(PruneEntry(name, docId, modified))
            }
            out
        } ?: return

        pruneSelection(files, keep, protectDocId).forEach { entry ->
            val delUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(dirUri, entry.docId)
            runCatching { contentResolver.delete(delUri, null, null) }
        }
    }
}
