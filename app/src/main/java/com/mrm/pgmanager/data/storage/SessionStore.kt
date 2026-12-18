package com.mrm.pgmanager.data.storage

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.AppFontScale
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.UserPeriodRecord
import com.mrm.pgmanager.data.model.SystemStats
import com.mrm.pgmanager.data.model.UsernamePattern
import com.mrm.pgmanager.data.model.ViewMode
import com.mrm.pgmanager.ui.theme.LampColor
import com.mrm.pgmanager.ui.theme.ThemeState
import com.mrm.pgmanager.utils.CustomColorCodec
import com.mrm.pgmanager.utils.parseOnlineMillis

class SessionStore(context: Context) {
    // androidx.security.crypto از نسخهٔ 1.1 «deprecated» علامت خورده ولی جایگزینِ
    // رسمی‌ای در Jetpack ندارد (پیشنهادِ گوگل: خودت روی Keystore رمزنگاری کن).
    // توکنِ پنل داده‌ای حساس است و نباید در SharedPreferencesِ ساده بنشیند، پس
    // فعلاً همین می‌ماند و فقط هشدارها خاموش می‌شوند تا لاگِ بیلد تمیز بماند.
    // TODO: اگر جایگزینِ پایدار آمد (یا DataStore + رمزنگاریِ دستی) مهاجرت شود.
    internal val prefs: android.content.SharedPreferences = sharedPrefs(context)

    companion object {
        private const val FONT_SCALE_KEY = "ui_font_scale_percent_v2"
        private const val LEGACY_FONT_SCALE_KEY = "ui_font_scale_percent"
        private val debtorLock = Any()
        private val offlineCacheLock = Any()
        // Session transitions from the UI, widget and workers share this process-wide lock.
        private val sessionLock = Any()

        // کلیدهای نشانه‌های one-time (فاز ۲.۵ — کشف‌پذیری)
        const val HINT_LONG_PRESS = "hint_long_press"
        const val HINT_MULTI_SELECT = "hint_multi_select"
        @Volatile private var cachedPrefs: android.content.SharedPreferences? = null

        /**
         * یک نمونهٔ مشترک برای کلِ پروسه.
         *
         * ساختنِ `EncryptedSharedPreferences` ارزان نیست: هر بار به Keystore سر
         * می‌زند و کلیدهای Tink را باز می‌کند (ده‌ها تا صدها میلی‌ثانیه روی
         * گوشی‌های معمولی). این کلاس در هر صفحه و دیالوگ با `remember { SessionStore(context) }`
         * ساخته می‌شود، و در شروعِ سرد سه‌چهار بار پشتِ‌سرِهم روی نخِ اصلی (attachBaseContext،
         * MRMApp، تم، صفحهٔ اول). حالا هزینه فقط یک‌بار پرداخت می‌شود؛
         * `SharedPreferences` خودش thread-safe است و اشتراکش مشکلی ندارد.
         */
        /**
         * کارخانهٔ SharedPreferences. در تولید: نسخهٔ رمزنگاری‌شده با Keystore.
         *
         * چرا قلاب دارد: Robolectric (تست‌های JVM) `AndroidKeyStore` ندارد، پس هر
         * تستی که صفحه‌ای را رندر کند روی `SessionStore(...)` با
         * `KeyStoreException: AndroidKeyStore not found` می‌شکست — بدونِ اینکه
         * خودِ تست غلط باشد. تست‌ها این را به یک SharedPreferencesِ ساده می‌دهند
         * و منطقِ صفحه همان‌طور که هست سنجیده می‌شود. مقدارِ پیش‌فرض دست‌نخورده و
         * رمزنگاری‌شده است.
         */
        @Volatile
        internal var prefsFactory: (Context) -> android.content.SharedPreferences = ::encryptedPrefs

        /** پایانِ تست: کارخانه و نمونهٔ کش‌شده به حالتِ تولید برمی‌گردند. */
        internal fun resetPrefsForTests() {
            cachedPrefs = null
            prefsFactory = ::encryptedPrefs
        }

        private fun encryptedPrefs(context: Context): android.content.SharedPreferences {
            val appContext = context.applicationContext ?: context
            return EncryptedSharedPreferences.create(
                appContext,
                "mrm_pg_manager",
                MasterKey.Builder(appContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }

        private fun sharedPrefs(context: Context): android.content.SharedPreferences {
            cachedPrefs?.let { return it }
            synchronized(this) {
                cachedPrefs?.let { return it }
                val appContext = context.applicationContext ?: context
                val created = prefsFactory(appContext)
                cachedPrefs = created
                return created
            }
        }
    }

    // مهاجرت خودکار: اگر نشستِ قدیمیِ تک‌حسابه وجود دارد ولی لیست حساب‌ها خالی است، آن را به لیست منتقل می‌کنیم.
    init {
        synchronized(sessionLock) {
            if (readAccountsLocked().isEmpty()) {
                val base = prefs.getString("base", null)
                val token = prefs.getString("token", null)
                if (!base.isNullOrBlank() && !token.isNullOrBlank()) {
                    val editor = prefs.edit()
                    stageAccounts(
                        editor,
                        listOf(Session(base, token, prefs.getString("username", "") ?: ""))
                    )
                    editor.commit()
                }
            }
        }
    }

    fun read(): Session? = synchronized(sessionLock) {
        val base = prefs.getString("base", null) ?: return@synchronized null
        val token = prefs.getString("token", null) ?: return@synchronized null
        Session(base, token, prefs.getString("username", "") ?: "")
    }

    /**
     * ورود جدید: حساب در لیست ذخیره/به‌روز می‌شود و به‌عنوان حساب فعال تنظیم می‌گردد.
     *
     * One locked editor + commit: the old read-modify-write across three
     * apply() calls could interleave with a logout/delete on another
     * thread and resurrect the removed account (or lose the new one),
     * and an apply() not yet flushed could resurrect it after process
     * death.
     */
    fun save(value: Session) = synchronized(sessionLock) {
        val others = readAccountsLocked().filterNot { it.sameAccountAs(value) }
        val editor = prefs.edit()
        stageAccounts(editor, others + value)
        stageActive(editor, value)
        // ورودِ موفق = نشانهٔ «نشست منقضی شده» دیگر معنایی ندارد.
        editor.remove("expired_base").remove("expired_username").remove("expired_api_key")
        editor.commit()
        Unit
    }

    /**
     * انقضای نشست (۴۰۱ از پنل): برخلافِ [clear]، حساب از لیستِ چندحسابی حذف *نمی‌شود*؛
     * فقط نشستِ فعال کنار می‌رود و نشانه‌ای می‌ماند تا صفحهٔ ورود آدرس و نامِ کاربری را
     * پیش‌پر کند. توکنِ JWT پنل پیش‌فرض ۲۴ ساعته است، پس این اتفاق روزانه می‌افتد و
     * نباید هر بار حساب را از دست بدهیم.
     */
    /** Expire only the session that actually received the 401, atomically with account switches. */
    fun expireActive(expected: Session): Boolean = synchronized(sessionLock) {
        val active = read()
        if (active != expected) return@synchronized false
        prefs.edit()
            .putString("expired_base", expected.baseUrl)
            .putString("expired_username", expected.username)
            .putBoolean("expired_api_key", expected.isApiKey)
            .remove("base").remove("token").remove("username")
            .commit()
        true
    }

    /** حسابی که آخرین بار نشستش منقضی شد (برای پیش‌پرکردنِ صفحهٔ ورود). */
    fun readExpiredAccount(): Session? = synchronized(sessionLock) {
        val base = prefs.getString("expired_base", null) ?: return@synchronized null
        val username = prefs.getString("expired_username", "") ?: ""
        val apiKey = prefs.getBoolean("expired_api_key", false)
        readAccountsLocked().firstOrNull {
            it.baseUrl == base && it.username == username && it.isApiKey == apiKey
        } ?: Session(base, if (apiKey) Session.API_KEY_PREFIX else "", username)
    }

    fun clearExpiredMarker() = synchronized(sessionLock) {
        prefs.edit().remove("expired_base").remove("expired_username")
            .remove("expired_api_key").commit()
        Unit
    }

    /** کلیدهای نشستِ فعال را بدون تغییر لیست حساب‌ها به حسابِ انتخاب‌شده سوئیچ می‌کند. */
    fun setActive(value: Session) = synchronized(sessionLock) {
        prefs.edit()
            .putString("base", value.baseUrl)
            .putString("token", value.token)
            .putString("username", value.username)
            .commit()
        Unit
    }

    /**
     * خروج کامل: نشستِ فعال و حسابِ متناظر از لیست حذف می‌شود (حساب‌های دیگر
     * باقی می‌مانند). Returns the removed session so the caller can clear
     * its cache/widget/notifications/jobs. One locked commit — a racing
     * save/removeAccount can no longer resurrect the logged-out account.
     */
    fun clear(): Session? = synchronized(sessionLock) {
        val active = read()
        val editor = prefs.edit()
        if (active != null) {
            stageAccounts(editor, readAccountsLocked().filterNot { it.sameAccountAs(active) })
        }
        editor.remove("base").remove("token").remove("username")
        editor.remove("expired_base").remove("expired_username").remove("expired_api_key")
        editor.commit()
        active
    }

    // === حساب‌های چندگانه (چند پنل هم‌زمان) ===
    fun readAccounts(): List<Session> = synchronized(sessionLock) { readAccountsLocked() }

    /** Caller must hold [sessionLock]. */
    private fun readAccountsLocked(): List<Session> = runCatching {
        val arr = org.json.JSONArray(prefs.getString("accounts", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val base = o.optString("base"); val token = o.optString("token")
            if (base.isBlank() || token.isBlank()) null else Session(base, token, o.optString("username"))
        }
    }.getOrDefault(emptyList())

    /** Consistent (accounts, active) pair for backup payloads. */
    fun accountsSnapshot(): Pair<List<Session>, Session?> = synchronized(sessionLock) {
        readAccountsLocked() to read()
    }

    fun saveAccounts(list: List<Session>) = synchronized(sessionLock) {
        val editor = prefs.edit()
        stageAccounts(editor, list)
        editor.commit()
        Unit
    }

    /**
     * حذف یک حساب از لیست. Atomic under the session lock: the old
     * unlocked read-modify-write raced login/logout and could resurrect
     * a deleted account (or drop a just-saved one). The active account
     * is never removed here (logout is [clear]); an expired marker
     * pointing at the deleted account goes with it. Returns true when
     * the account was present and removed.
     */
    fun removeAccount(account: Session): Boolean = synchronized(sessionLock) {
        val active = read()
        if (active != null && active.sameAccountAs(account)) return@synchronized false
        val accounts = readAccountsLocked()
        val remaining = accounts.filterNot { it.sameAccountAs(account) }
        if (remaining.size == accounts.size) return@synchronized false
        val editor = prefs.edit()
        stageAccounts(editor, remaining)
        val expiredBase = prefs.getString("expired_base", null)
        val expiredUser = prefs.getString("expired_username", null)
        val expiredApiKey = prefs.getBoolean("expired_api_key", false)
        if (expiredBase == account.baseUrl && expiredUser == account.username &&
            expiredApiKey == account.isApiKey
        ) {
            editor.remove("expired_base").remove("expired_username").remove("expired_api_key")
        }
        editor.commit()
        true
    }

    /** Drop only the active-session keys (restore replaced accounts with an empty list). */
    fun clearActiveOnly() = synchronized(sessionLock) {
        prefs.edit().remove("base").remove("token").remove("username")
            .remove("expired_base").remove("expired_username").remove("expired_api_key")
            .commit()
        Unit
    }

    /**
     * Restore writes every section through ONE editor and commits it:
     * either the whole restore lands or none of it does. The previous
     * section-by-section apply() sequence left a half-restored mix
     * (new theme/accounts, old debtors) when a later section threw or
     * the process died mid-restore. Callers stage with the internal
     * stage* methods below; commit() (not apply()) so a disk failure is
     * reported instead of silently keeping the old values in memory.
     */
    internal fun applyAtomically(stage: (android.content.SharedPreferences.Editor) -> Unit): Boolean =
        synchronized(sessionLock) {
            synchronized(debtorLock) {
                val editor = prefs.edit()
                stage(editor)
                editor.commit()
            }
        }

    internal fun stageAccounts(editor: android.content.SharedPreferences.Editor, list: List<Session>) {
        val arr = org.json.JSONArray()
        list.forEach { arr.put(org.json.JSONObject().put("base", it.baseUrl).put("token", it.token).put("username", it.username)) }
        editor.putString("accounts", arr.toString())
    }

    internal fun stageActive(editor: android.content.SharedPreferences.Editor, value: Session?) {
        if (value == null) {
            editor.remove("base").remove("token").remove("username")
            editor.remove("expired_base").remove("expired_username").remove("expired_api_key")
        } else {
            editor.putString("base", value.baseUrl)
                .putString("token", value.token)
                .putString("username", value.username)
        }
    }

    internal fun stageDebtors(
        editor: android.content.SharedPreferences.Editor,
        map: Map<String, com.mrm.pgmanager.data.model.DebtorInfo>
    ) {
        val arr = org.json.JSONArray()
        map.values.forEach { d ->
            arr.put(org.json.JSONObject().apply {
                put("username", d.username)
                put("baseUrl", d.baseUrl)
                put("amount", d.amount)
                put("currency", d.currency)
                put("markedAt", d.markedAt)
                put("notes", d.notes)
                put("autoDisabled", d.autoDisabled)
                put("userId", d.userId)
                put("autoDisabledByApp", d.autoDisabledByApp)
                put("ownerAdmin", d.ownerAdmin)
            })
        }
        editor.putString("debtors", arr.toString())
    }

    /**
     * Monitoring baselines for [session], staged. Mirrors
     * [updateMonitoringState]: a different previous owner loses the
     * flag/count/signature baselines that belonged to it.
     */
    internal fun stageMonitoringStates(
        editor: android.content.SharedPreferences.Editor,
        session: Session,
        notificationStates: Map<Long, String>,
        nodeStates: Map<Int, Boolean>
    ) {
        val owner = offlineCacheOwner(session)
        if (prefs.getString("monitor_owner_v2", null) != owner) {
            listOf("monitor_flags_v2", "monitor_counts_v2", "monitor_sig_v2", "monitor_sig_users_v2", "monitor_sig_nodes_v2").forEach(editor::remove)
            editor.putString("monitor_owner_v2", owner)
        }
        editor.putString(
            "monitor_users_v2",
            org.json.JSONObject(notificationStates.mapKeys { it.key.toString() }).toString()
        )
        editor.putString(
            "monitor_nodes_v2",
            org.json.JSONObject(nodeStates.mapKeys { it.key.toString() }).toString()
        )
    }

    // === تم ===
    fun readTheme(): ThemeState {
        val lampName = prefs.getString("theme_lamp", LampColor.GOLD.name) ?: LampColor.GOLD.name
        val isDark = prefs.getBoolean("theme_dark", false)
        val followSystem = prefs.getBoolean("theme_follow_system", false)
        val amoled = prefs.getBoolean("theme_amoled", false)
        // CustomColorCodec also recovers the legacy packed value older
        // builds wrote here, so an existing custom accent survives.
        val custom = CustomColorCodec.decode(prefs.getLong("theme_custom", CustomColorCodec.NONE))
        val lamp = runCatching { LampColor.valueOf(lampName) }.getOrDefault(LampColor.GOLD)
        return ThemeState(lamp = lamp, customColor = custom, isDark = isDark, followSystem = followSystem, amoledDark = amoled)
    }

    internal fun stageTheme(editor: android.content.SharedPreferences.Editor, themeState: ThemeState) {
        editor.putString("theme_lamp", themeState.lamp.name)
            .putBoolean("theme_dark", themeState.isDark)
            .putBoolean("theme_follow_system", themeState.followSystem)
            .putBoolean("theme_amoled", themeState.amoledDark)
            .putLong("theme_custom", CustomColorCodec.encode(themeState.customColor))
    }

    fun saveTheme(themeState: ThemeState) {
        val editor = prefs.edit(); stageTheme(editor, themeState); editor.apply()
    }

    // === قفل برنامه ===
    fun readAppLock(): Boolean = prefs.getBoolean("app_lock_enabled", false)

    internal fun stageAppLock(editor: android.content.SharedPreferences.Editor, enabled: Boolean, timeoutSecs: Int) {
        editor.putBoolean("app_lock_enabled", enabled)
            .putInt("app_lock_timeout", timeoutSecs.coerceIn(0, 3600))
    }

    fun saveAppLock(enabled: Boolean) = prefs.edit().putBoolean("app_lock_enabled", enabled).apply()

    /** مهلت قفل خودکار بر حسب ثانیه؛ 0 یعنی بلافاصله پس از خروج از برنامه. */
    fun readAppLockTimeoutSecs(): Int = prefs.getInt("app_lock_timeout", 0).coerceIn(0, 3600)

    /**
     * آیا توضیحِ درون‌برنامه‌ایِ مجوزِ اعلان **یک‌بار** نشان داده شده؟ (فاز ۸.۳)
     *
     * بدونِ این فلگ، هر بار باز شدنِ اپ (و هر بار ورود) دیالوگِ توضیح تکرار می‌شد
     * و همان چیزی می‌شد که می‌خواستیم از آن فرار کنیم: اذیتِ کاربر.
     */
    fun readNotifPrompted(): Boolean = prefs.getBoolean("notif_prompt_shown", false)

    fun saveNotifPrompted(value: Boolean) = prefs.edit().putBoolean("notif_prompt_shown", value).apply()

    /**
     * Whether the system notification-permission dialog was ever requested.
     * shouldShowRequestPermissionRationale is false both before the first
     * request and after a permanent denial; without this flag the first
     * request was mistaken for a permanent denial and the user was sent
     * straight to Android settings.
     */
    fun readNotifPermRequested(): Boolean = prefs.getBoolean("notif_perm_requested", false)

    fun saveNotifPermRequested(value: Boolean) =
        prefs.edit().putBoolean("notif_perm_requested", value).apply()

    fun saveAppLockTimeoutSecs(value: Int) = prefs.edit().putInt("app_lock_timeout", value.coerceIn(0, 3600)).apply()

    // === نشانه‌های one-time (فاز ۲.۵ — کشف‌پذیری) ===
    /** آیا نشانهٔ one-time با این کلید قبلاً نمایش داده شده است؟ */
    fun hintShown(key: String): Boolean = prefs.getBoolean(key, false)

    /** ثبتِ نمایشِ نشانه تا هرگز دوباره تکرار نشود. */
    fun markHintShown(key: String) = prefs.edit().putBoolean(key, true).apply()

    // === حالت نمایش فهرست کاربران ===
    fun readViewMode(): ViewMode = runCatching { ViewMode.valueOf(prefs.getString("view_mode", ViewMode.MICRO_LIST.name) ?: ViewMode.MICRO_LIST.name) }.getOrDefault(ViewMode.MICRO_LIST)

    internal fun stageViewMode(editor: android.content.SharedPreferences.Editor, mode: ViewMode) {
        editor.putString("view_mode", mode.name)
    }

    fun saveViewMode(mode: ViewMode) = prefs.edit().putString("view_mode", mode.name).apply()

    // === زبان برنامه ===
    fun readAppLanguage(): String = prefs.getString("app_language", "system") ?: "system"

    internal fun stageAppLanguage(editor: android.content.SharedPreferences.Editor, value: String) {
        val v = when (value) { "fa", "en", "system" -> value else -> "system" }
        editor.putString("app_language", v)
    }

    fun saveAppLanguage(value: String) {
        val editor = prefs.edit(); stageAppLanguage(editor, value); editor.apply()
    }

    // === الگوی نام کاربری ===
    fun readUsernamePattern() = UsernamePattern(
        prefix = prefs.getString("uname_prefix", "user")?.ifBlank { "user" } ?: "user",
        randomDigits = prefs.getInt("uname_digits", 4).coerceIn(3, 6),
        sequentialStart = prefs.getInt("uname_start", 1).coerceIn(1, 999998),
        sequential = prefs.getBoolean("uname_sequential", false)
    )

    internal fun stageUsernamePattern(editor: android.content.SharedPreferences.Editor, p: UsernamePattern) {
        editor.putString("uname_prefix", p.prefix.ifBlank { "user" })
            .putInt("uname_digits", p.randomDigits.coerceIn(3, 6))
            .putInt("uname_start", p.sequentialStart.coerceIn(1, 999998))
            .putBoolean("uname_sequential", p.sequential)
    }

    fun saveUsernamePattern(p: UsernamePattern) {
        val editor = prefs.edit(); stageUsernamePattern(editor, p); editor.apply()
    }

    /** پس از ساخت موفق تکی، شمارنده ترتیبی فقط اگر نام دقیقاً نام بعدی الگو بود جلو می‌رود. */
    fun advanceSequentialIfMatches(username: String) {
        val p = readUsernamePattern()
        if (p.sequential && username == p.sequentialName(0)) {
            saveUsernamePattern(p.copy(sequentialStart = p.sequentialStart + 1))
        }
    }

    fun readMonitoringSettings() = MonitoringSettings(
        autoRefreshEnabled = prefs.getBoolean("monitor_auto", true),
        refreshIntervalSeconds = prefs.getInt("monitor_interval", 10).coerceIn(5, 3600),
        refreshWhileAppOpen = prefs.getBoolean("monitor_always", false),
        notificationsEnabled = prefs.getBoolean("notify_enabled", true),
        notifyUserActions = prefs.getBoolean("notify_actions", true),
        notifyLimited = prefs.getBoolean("notify_limited", true),
        notifyExpired = prefs.getBoolean("notify_expired", true),
        notifyNearLimit = prefs.getBoolean("notify_near_limit", true),
        nearLimitPercent = prefs.getInt("notify_limit_percent", 80).coerceIn(10, 100),
        notifyNearExpiry = prefs.getBoolean("notify_near_expiry", true),
        nearExpiryDays = prefs.getInt("notify_expiry_days", 1).coerceIn(1, 30),
        notifySystemHealth = prefs.getBoolean("notify_system", true),
        cpuThreshold = prefs.getInt("notify_cpu", 85).coerceIn(50, 100), ramThreshold = prefs.getInt("notify_ram", 85).coerceIn(50, 100), diskThreshold = prefs.getInt("notify_disk", 90).coerceIn(50, 100),
        notifyPanelOffline = prefs.getBoolean("notify_panel_offline", true),
        notifyNodeOffline = prefs.getBoolean("notify_node_offline", true),
        offlineCacheEnabled = prefs.getBoolean("offline_cache", true),
        notifyCapacity = prefs.getBoolean("notify_capacity", false),
        capacityOnlineLimit = prefs.getInt("capacity_online", 500).coerceIn(10, 10000),
        debtorAutoDisableEnabled = prefs.getBoolean("debtor_auto_disable", false),
        debtorAutoDisableAfterHours = prefs.getInt("debtor_auto_hours", 24).coerceIn(1, 720),
        notifyDebtor = prefs.getBoolean("notify_debtor", true),
        notifyDebtorOverdue = prefs.getBoolean("notify_debtor_overdue", true),
        debtorCurrency = prefs.getString("debtor_currency", "") ?: ""
    )

    internal fun stageMonitoringSettings(editor: android.content.SharedPreferences.Editor, v: MonitoringSettings) {
        // Thresholds are clamped to the ranges the settings steppers can
        // produce: a restored (or corrupted) value outside them would
        // silently disable a warning (percent > 100) or fire it always.
        editor.putBoolean("monitor_auto", v.autoRefreshEnabled).putInt("monitor_interval", v.refreshIntervalSeconds.coerceIn(5, 3600)).putBoolean("monitor_always", v.refreshWhileAppOpen)
            .putBoolean("notify_enabled", v.notificationsEnabled).putBoolean("notify_actions", v.notifyUserActions).putBoolean("notify_limited", v.notifyLimited).putBoolean("notify_expired", v.notifyExpired)
            .putBoolean("notify_near_limit", v.notifyNearLimit).putInt("notify_limit_percent", v.nearLimitPercent.coerceIn(10, 100)).putBoolean("notify_near_expiry", v.notifyNearExpiry).putInt("notify_expiry_days", v.nearExpiryDays.coerceIn(1, 30))
            .putBoolean("notify_system", v.notifySystemHealth).putInt("notify_cpu", v.cpuThreshold.coerceIn(50, 100)).putInt("notify_ram", v.ramThreshold.coerceIn(50, 100)).putInt("notify_disk", v.diskThreshold.coerceIn(50, 100)).putBoolean("notify_panel_offline", v.notifyPanelOffline).putBoolean("notify_node_offline", v.notifyNodeOffline)
            .putBoolean("offline_cache", v.offlineCacheEnabled).putBoolean("notify_capacity", v.notifyCapacity).putInt("capacity_online", v.capacityOnlineLimit.coerceIn(10, 10000))
            .putBoolean("debtor_auto_disable", v.debtorAutoDisableEnabled).putInt("debtor_auto_hours", v.debtorAutoDisableAfterHours.coerceIn(1,720))
            .putBoolean("notify_debtor", v.notifyDebtor).putBoolean("notify_debtor_overdue", v.notifyDebtorOverdue)
            .putString("debtor_currency", v.debtorCurrency.take(16))
    }

    fun saveMonitoringSettings(v: MonitoringSettings) = synchronized(sessionLock) {
        val editor = prefs.edit(); stageMonitoringSettings(editor, v); editor.apply()
        Unit
    }

    /**
     * Atomic read-modify-write for monitoring settings: the mute action
     * on a notification and a settings-screen save racing each other
     * used to resurrect the muted toggle (or drop the screen's change).
     */
    fun updateMonitoringSettings(
        transform: (MonitoringSettings) -> MonitoringSettings
    ): MonitoringSettings = synchronized(sessionLock) {
        val updated = transform(readMonitoringSettings())
        val editor = prefs.edit(); stageMonitoringSettings(editor, updated); editor.apply()
        updated
    }

    /** Only the current credential may read or update the monitoring baseline. */
    private fun monitoringJson(session: Session, key: String): org.json.JSONObject = synchronized(sessionLock) {
        if (read() != session || prefs.getString("monitor_owner_v2", null) != offlineCacheOwner(session)) {
            return@synchronized org.json.JSONObject()
        }
        runCatching { org.json.JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
    }

    private inline fun updateMonitoringState(
        session: Session,
        update: (android.content.SharedPreferences.Editor, Boolean) -> Unit
    ) = synchronized(sessionLock) {
        if (read() != session) return@synchronized
        val owner = offlineCacheOwner(session)
        val sameOwner = prefs.getString("monitor_owner_v2", null) == owner
        val editor = prefs.edit()
        if (!sameOwner) {
            // Old global values have no reliable owner: retain them but do not reuse them.
            listOf("monitor_users_v2", "monitor_nodes_v2", "monitor_flags_v2", "monitor_counts_v2", "monitor_sig_v2", "monitor_sig_users_v2", "monitor_sig_nodes_v2").forEach(editor::remove)
            editor.putString("monitor_owner_v2", owner)
        }
        update(editor, sameOwner)
        editor.apply()
    }

    fun readNotificationStates(session: Session): Map<Long, String> = runCatching {
        val obj = monitoringJson(session, "monitor_users_v2")
        obj.keys().asSequence().associate { it.toLong() to obj.getString(it) }
    }.getOrDefault(emptyMap())

    fun saveNotificationStates(session: Session, states: Map<Long, String>) = updateMonitoringState(session) { editor, _ ->
        editor.putString("monitor_users_v2", org.json.JSONObject(states.mapKeys { it.key.toString() }).toString())
    }

    fun readAlertFlag(session: Session, key: String): Boolean = monitoringJson(session, "monitor_flags_v2").optBoolean(key, false)
    fun saveAlertFlag(session: Session, key: String, value: Boolean) = updateMonitoringState(session) { editor, sameOwner ->
        val flags = if (sameOwner) monitoringJson(session, "monitor_flags_v2") else org.json.JSONObject()
        editor.putString("monitor_flags_v2", flags.put(key, value).toString())
    }

    fun readAlertCount(session: Session, key: String): Int = monitoringJson(session, "monitor_counts_v2").optInt(key, 0)
    fun saveAlertCount(session: Session, key: String, value: Int) = updateMonitoringState(session) { editor, sameOwner ->
        val counts = if (sameOwner) monitoringJson(session, "monitor_counts_v2") else org.json.JSONObject()
        editor.putString("monitor_counts_v2", counts.put(key, value).toString())
    }

    /** Notification-config signature the stored baseline was built under (null = none/stale). */
    fun readMonitoringSignature(session: Session): String? = synchronized(sessionLock) {
        if (read() != session || prefs.getString("monitor_owner_v2", null) != offlineCacheOwner(session)) {
            return@synchronized null
        }
        prefs.getString("monitor_sig_v2", null)
    }

    fun saveMonitoringSignature(session: Session, signature: String) =
        updateMonitoringState(session) { editor, _ ->
            editor.putString("monitor_sig_v2", signature)
        }

    fun readNodeStates(session: Session): Map<Int, Boolean> = runCatching {
        val obj = monitoringJson(session, "monitor_nodes_v2")
        obj.keys().asSequence().associate { it.toInt() to obj.getBoolean(it) }
    }.getOrDefault(emptyMap())

    fun saveNodeStates(session: Session, states: Map<Int, Boolean>) = updateMonitoringState(session) { editor, _ ->
        editor.putString("monitor_nodes_v2", org.json.JSONObject(states.mapKeys { it.key.toString() }).toString())
    }

    /**
     * Per-domain baseline signature ("users" / "nodes"). One shared
     * signature let a permanently failing node endpoint keep every
     * domain stale and silence all worker alerts.
     */
    fun readMonitoringSignature(session: Session, domain: String): String? =
        synchronized(sessionLock) {
            if (read() != session ||
                prefs.getString("monitor_owner_v2", null) != offlineCacheOwner(session)
            ) {
                return@synchronized null
            }
            prefs.getString("monitor_sig_${domain}_v2", null)
        }

    fun saveMonitoringSignature(session: Session, domain: String, signature: String) =
        updateMonitoringState(session) { editor, _ ->
            editor.putString("monitor_sig_${domain}_v2", signature)
        }

    /**
     * Atomically claim an alert latch: true only for the caller that
     * flips it false->true. Foreground and worker evaluating the same
     * violation concurrently used to both post; now one wins and the
     * loser stays silent. Release it again if delivery was dropped.
     */
    fun claimAlertFlag(session: Session, key: String): Boolean = synchronized(sessionLock) {
        if (read() != session) return@synchronized false
        if (readAlertFlag(session, key)) return@synchronized false
        saveAlertFlag(session, key, true)
        true
    }

    /** Atomic strike counter for panel-offline (shared fg/bg). */
    fun incrementAlertCount(session: Session, key: String): Int = synchronized(sessionLock) {
        val next = readAlertCount(session, key) + 1
        saveAlertCount(session, key, next)
        next
    }

    /**
     * Atomically claim one user's baseline transition old->new before
     * posting, so the other engine cannot post the same transition.
     * Revert with [revertNotificationState] when delivery was dropped.
     */
    fun claimNotificationState(session: Session, userId: Long, old: String, new: String): Boolean =
        synchronized(sessionLock) {
            // A worker finishing after logout/expiry must not claim (and
            // then post) for a session that is no longer active.
            if (read() != session) return@synchronized false
            val current = readNotificationStates(session)
            if (current[userId] != old) return@synchronized false
            saveNotificationStates(session, current + (userId to new))
            true
        }

    fun revertNotificationState(session: Session, userId: Long, claimed: String, old: String) =
        synchronized(sessionLock) {
            val current = readNotificationStates(session)
            if (current[userId] == claimed) {
                saveNotificationStates(session, current + (userId to old))
            }
            Unit
        }

    fun claimNodeState(session: Session, nodeId: Int, old: Boolean, new: Boolean): Boolean =
        synchronized(sessionLock) {
            if (read() != session) return@synchronized false
            val current = readNodeStates(session)
            if (current[nodeId] != old) return@synchronized false
            saveNodeStates(session, current + (nodeId to new))
            true
        }

    fun revertNodeState(session: Session, nodeId: Int, claimed: Boolean, old: Boolean) =
        synchronized(sessionLock) {
            val current = readNodeStates(session)
            if (current[nodeId] == claimed) {
                saveNodeStates(session, current + (nodeId to old))
            }
            Unit
        }

    /**
     * Write the refreshed user baseline without clobbering a transition
     * the other engine claimed/advanced meanwhile: entries whose stored
     * value is neither [old] nor [new] were moved by someone else and
     * are kept; vanished users are dropped only if untouched.
     */
    fun mergeNotificationStates(
        session: Session,
        old: Map<Long, String>,
        new: Map<Long, String>
    ) = synchronized(sessionLock) {
        if (read() != session) return@synchronized
        val current = readNotificationStates(session)
        val merged = current.toMutableMap()
        for ((id, newState) in new) {
            val stored = current[id]
            if (stored == null || stored == old[id] || stored == newState) {
                merged[id] = newState
            }
        }
        for (id in old.keys - new.keys) {
            if (current[id] == old[id]) merged.remove(id)
        }
        saveNotificationStates(session, merged)
        Unit
    }

    fun mergeNodeStates(
        session: Session,
        old: Map<Int, Boolean>,
        new: Map<Int, Boolean>
    ) = synchronized(sessionLock) {
        if (read() != session) return@synchronized
        val current = readNodeStates(session)
        val merged = current.toMutableMap()
        for ((id, newState) in new) {
            val stored = current[id]
            if (stored == null || stored == old[id] || stored == newState) {
                merged[id] = newState
            }
        }
        for (id in old.keys - new.keys) {
            if (current[id] == old[id]) merged.remove(id)
        }
        saveNodeStates(session, merged)
        Unit
    }

    /**
     * تاریخ آخرین تمدید هر کاربر، به‌صورت ISO (yyyy-MM-dd).
     *
     * پنل فیلد «تاریخ تمدید» ندارد و created_at با تمدید عوض نمی‌شود؛ پس هنگام
     * تمدید از داخل اپ همین‌جا ثبتش می‌کنیم تا شروعِ دوره‌ی جدید معلوم باشد
     * نه روز ساخت حساب. کلید با baseUrl ترکیب می‌شود تا idهای تکراریِ
     * پنل‌های مختلف با هم قاطی نشوند. داده‌ی گذراست و در پشتیبان سریالایز نمی‌شود.
     */
    fun readRenewalDate(baseUrl: String, userId: Long): String? = runCatching {
        val obj = org.json.JSONObject(prefs.getString("renewal_dates", "{}") ?: "{}")
        obj.optString("$baseUrl|$userId").takeIf { it.isNotBlank() }
    }.getOrNull()

    /** همهٔ تاریخ‌های تمدیدِ یک پنل یک‌جا، برای فهرستِ کاربران (بدون پارسِ JSON به‌ازای هر ردیف). */
    fun readRenewalDates(baseUrl: String): Map<Long, String> = runCatching {
        val obj = org.json.JSONObject(prefs.getString("renewal_dates", "{}") ?: "{}")
        val prefix = "$baseUrl|"
        buildMap {
            obj.keys().forEach { key ->
                if (key.startsWith(prefix)) {
                    val id = key.removePrefix(prefix).toLongOrNull()
                    val date = obj.optString(key).takeIf { it.isNotBlank() }
                    if (id != null && date != null) put(id, date)
                }
            }
        }
    }.getOrDefault(emptyMap())

    fun saveRenewalDate(baseUrl: String, userId: Long, isoDate: String) =
        synchronized(sessionLock) {
            val obj = org.json.JSONObject(prefs.getString("renewal_dates", "{}") ?: "{}")
            obj.put("$baseUrl|$userId", isoDate)
            prefs.edit().putString("renewal_dates", obj.toString()).apply()
            Unit
        }

    /**
     * Explicit period records for periods this app started. Unlike a bare
     * renewal date, a record carries the total and the expected live state,
     * so a later outside-app change invalidates it instead of producing a
     * fabricated denominator.
     */
    fun readPeriodRecord(baseUrl: String, userId: Long): UserPeriodRecord? = runCatching {
        val obj = org.json.JSONObject(prefs.getString("period_records", "{}") ?: "{}")
        parsePeriodRecord(obj.optJSONObject("$baseUrl|$userId"))
    }.getOrNull()

    fun readPeriodRecords(baseUrl: String): Map<Long, UserPeriodRecord> = runCatching {
        val obj = org.json.JSONObject(prefs.getString("period_records", "{}") ?: "{}")
        val prefix = "$baseUrl|"
        buildMap {
            obj.keys().forEach { key ->
                if (key.startsWith(prefix)) {
                    val id = key.removePrefix(prefix).toLongOrNull()
                    val record = parsePeriodRecord(obj.optJSONObject(key))
                    if (id != null && record != null) put(id, record)
                }
            }
        }
    }.getOrDefault(emptyMap())

    private fun parsePeriodRecord(obj: org.json.JSONObject?): UserPeriodRecord? {
        if (obj == null) return null
        val start = obj.optString("start").takeIf { it.isNotBlank() } ?: return null
        val totalDays = obj.optInt("total_days").takeIf { it > 0 } ?: return null
        val expectedExpire = obj.optString("expected_expire").takeIf { it.isNotBlank() } ?: return null
        if (!obj.has("data_limit")) return null
        return UserPeriodRecord(start, totalDays, expectedExpire, obj.optLong("data_limit"))
    }

    fun savePeriodRecord(baseUrl: String, userId: Long, record: UserPeriodRecord) =
        synchronized(sessionLock) {
        val obj = org.json.JSONObject(prefs.getString("period_records", "{}") ?: "{}")
        obj.put("$baseUrl|$userId", org.json.JSONObject().apply {
            put("start", record.start)
            put("total_days", record.totalDays)
            put("expected_expire", record.expectedExpire)
            put("data_limit", record.dataLimit)
        })
        prefs.edit().putString("period_records", obj.toString()).apply()
        saveRenewalDate(baseUrl, userId, record.start)
        Unit
        }

    fun clearPeriodRecord(baseUrl: String, userId: Long) = synchronized(sessionLock) {
        val obj = org.json.JSONObject(prefs.getString("period_records", "{}") ?: "{}")
        obj.remove("$baseUrl|$userId")
        prefs.edit().putString("period_records", obj.toString()).apply()
        Unit
    }

    // === کش آفلاین: آخرین داده‌های موفق دریافتی (کل لیستِ لودشده، بدون محدودیت ۴۰۰تایی) ===
    fun saveUsersCache(session: Session, users: List<PanelUser>) {
        if (!readMonitoringSettings().offlineCacheEnabled) return
        val arr = org.json.JSONArray()
        users.forEach { u ->
            arr.put(org.json.JSONObject().apply {
                put("id", u.id); put("username", u.username); put("status", u.status)
                put("used_traffic", u.usedTraffic); put("data_limit", u.dataLimit)
                put("expire", u.expire ?: ""); put("created_at", u.createdAt ?: ""); put("edit_at", u.editAt ?: "")
                put("sub_url", u.subUrl); put("online_at", u.onlineAt ?: ""); put("note", u.note ?: "")
                if (u.hwidLimit != null) put("hwid_limit", u.hwidLimit)
                // تعدادِ دستگاه هم باید در کش بماند؛ نبودنش بجِ دستگاهِ
                // ردیف‌ها را بعد از هر نمایشِ کش پاک می‌کرد.
                if (u.hwidCount != null) put("hwid_count", u.hwidCount)
                if (u.onHoldExpireDuration != null) put("on_hold_expire_duration", u.onHoldExpireDuration)
                if (u.onHoldTimeout != null) put("on_hold_timeout", u.onHoldTimeout)
                if (u.dataLimitResetStrategy != null) put("data_limit_reset_strategy", u.dataLimitResetStrategy)
                if (u.autoDeleteDays != null) put("auto_delete_in_days", u.autoDeleteDays)
                put("group_ids", org.json.JSONArray(u.groupIds)); put("group_names", org.json.JSONArray(u.groupNames))
            })
        }
        synchronized(sessionLock) {
            // An old request may finish after another account becomes active.
            if (read() != session) return
            synchronized(offlineCacheLock) {
                prefs.edit().putString("users_cache", arr.toString())
                    .putLong("users_cache_ts", System.currentTimeMillis())
                    .putString("users_cache_owner", offlineCacheOwner(session)).apply()
            }
        }
    }

    /** Invalidate only the specified credential's offline data after access is denied. */
    fun invalidateUsersCache(session: Session) = synchronized(offlineCacheLock) {
        if (prefs.getString("users_cache_owner", null) == offlineCacheOwner(session)) {
            prefs.edit().remove("users_cache").remove("users_cache_ts").remove("users_cache_owner").apply()
        }
    }

    /** Age of the current credential's cache, without parsing the list. */
    fun usersCacheAgeMs(session: Session): Long? = synchronized(offlineCacheLock) {
        if (prefs.getString("users_cache_owner", null) != offlineCacheOwner(session)) return@synchronized null
        val ts = prefs.getLong("users_cache_ts", 0L)
        if (ts <= 0L || !prefs.contains("users_cache")) return@synchronized null
        (System.currentTimeMillis() - ts).coerceAtLeast(0L)
    }

    /**
     * زوج (لیست کاربران، زمان کش)؛ null یعنی کش در دسترس نیست.
     *
     * `isOnline` از روی `onlineAt` بازسازی می‌شود (همان آستانهٔ ۲ دقیقه‌ایِ پنل که
     * `PanelApi.parseUser` هنگام واکشیِ زنده استفاده می‌کند)، نه اینکه همیشه
     * false باشد — قبلاً با هر بازیابیِ کش، نشانگرِ آنلاینِ همهٔ کاربران خاموش
     * می‌شد حتی اگر لحظهٔ ذخیرهٔ کش واقعاً آنلاین بوده باشند.
     */
    fun readUsersCache(session: Session): Pair<List<PanelUser>, Long>? {
        val (raw, ts) = synchronized(offlineCacheLock) {
            if (prefs.getString("users_cache_owner", null) != offlineCacheOwner(session)) return null
            val value = prefs.getString("users_cache", null) ?: return null
            val timestamp = prefs.getLong("users_cache_ts", 0L)
            if (timestamp <= 0L) return null
            value to timestamp
        }
        val list = runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val onlineAt = o.optString("online_at").ifBlank { null }
                // زمانِ مبنا برای «تازگی» خودِ لحظهٔ ذخیرهٔ کش است (ts)، نه اکنون؛
                // وگرنه با گذشتِ ۲ دقیقه از ذخیرهٔ کش، حتی کاربرانی که *در لحظهٔ کش* آنلاین بودند هم آفلاین نشان داده می‌شدند.
                val onlineMs = onlineAt?.let { parseOnlineMillis(it) }
                val wasOnline = onlineMs != null && onlineMs > 0L && (ts - onlineMs) < com.mrm.pgmanager.utils.DateLogic.ONLINE_WINDOW_MS
                PanelUser(
                    id = o.optLong("id"), username = o.optString("username"), status = o.optString("status"),
                    usedTraffic = o.optLong("used_traffic"), dataLimit = o.optLong("data_limit"),
                    expire = o.optString("expire").ifBlank { null }, createdAt = o.optString("created_at").ifBlank { null },
                    editAt = o.optString("edit_at").ifBlank { null },
                    subUrl = o.optString("sub_url"), onlineAt = onlineAt, isOnline = wasOnline,
                    note = o.optString("note").ifBlank { null }, hwidLimit = if (o.has("hwid_limit") && !o.isNull("hwid_limit")) o.optInt("hwid_limit").takeIf { it >= 0 } else null,
                    hwidCount = if (o.has("hwid_count") && !o.isNull("hwid_count")) o.optInt("hwid_count").takeIf { it >= 0 } else null,
                    groupIds = o.optJSONArray("group_ids")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList(),
                    groupNames = o.optJSONArray("group_names")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                    onHoldExpireDuration = if (o.has("on_hold_expire_duration") && !o.isNull("on_hold_expire_duration")) o.optLong("on_hold_expire_duration").takeIf { it > 0L } else null,
                    onHoldTimeout = o.optString("on_hold_timeout").ifBlank { null },
                    dataLimitResetStrategy = o.optString("data_limit_reset_strategy").ifBlank { null },
                    autoDeleteDays = if (o.has("auto_delete_in_days") && !o.isNull("auto_delete_in_days")) o.optInt("auto_delete_in_days") else null
                )
            }
        }.getOrDefault(emptyList())
        return if (list.isEmpty()) null else list to ts
    }

    fun saveStatsCache(session: Session, s: SystemStats) {
        if (!readMonitoringSettings().offlineCacheEnabled) return
        val raw = org.json.JSONObject().apply {
            put("uptime_seconds", s.uptimeSeconds); put("mem_total", s.memTotal); put("mem_used", s.memUsed)
            put("disk_total", s.diskTotal); put("disk_used", s.diskUsed); put("cpu_cores", s.cpuCores)
            put("cpu_usage", if (s.cpuUsage.isFinite()) s.cpuUsage.toDouble() else org.json.JSONObject.NULL)
            put("total_users", s.totalUsers); put("online_users", s.onlineUsers); put("active_users", s.activeUsers)
            put("expired_users", s.expiredUsers); put("limited_users", s.limitedUsers); put("disabled_users", s.disabledUsers); put("on_hold_users", s.onHoldUsers)
            put("incoming_bandwidth", s.incomingBandwidth); put("outgoing_bandwidth", s.outgoingBandwidth)
            put("version", s.version)
        }.toString()
        synchronized(sessionLock) {
            if (read() != session) return
            synchronized(offlineCacheLock) {
                prefs.edit().putString("stats_cache", raw)
                    .putLong("stats_cache_ts", System.currentTimeMillis())
                    .putString("stats_cache_owner", offlineCacheOwner(session)).apply()
            }
        }
    }

    fun invalidateStatsCache(session: Session) = synchronized(offlineCacheLock) {
        if (prefs.getString("stats_cache_owner", null) == offlineCacheOwner(session)) {
            prefs.edit().remove("stats_cache").remove("stats_cache_ts").remove("stats_cache_owner").apply()
        }
    }

    /** پاک‌کردن هر دو کش آفلاین (کاربران + آمار) — هنگام خاموش‌کردن کش آفلاین. */
    fun clearOfflineCaches() = synchronized(offlineCacheLock) {
        prefs.edit()
            .remove("users_cache").remove("users_cache_ts").remove("users_cache_owner")
            .remove("stats_cache").remove("stats_cache_ts").remove("stats_cache_owner")
            .apply()
    }

    fun readStatsCache(session: Session): Pair<SystemStats, Long>? {
        val (raw, ts) = synchronized(offlineCacheLock) {
            if (prefs.getString("stats_cache_owner", null) != offlineCacheOwner(session)) return null
            val value = prefs.getString("stats_cache", null) ?: return null
            val timestamp = prefs.getLong("stats_cache_ts", 0L)
            if (timestamp <= 0L) return null
            value to timestamp
        }
        return runCatching {
            val o = org.json.JSONObject(raw)
            SystemStats(
                uptimeSeconds = o.optLong("uptime_seconds"), memTotal = o.optLong("mem_total"), memUsed = o.optLong("mem_used"),
                diskTotal = o.optLong("disk_total"), diskUsed = o.optLong("disk_used"), cpuCores = o.optInt("cpu_cores"), cpuUsage = o.optDouble("cpu_usage").toFloat(),
                totalUsers = o.optInt("total_users"), onlineUsers = o.optInt("online_users"), activeUsers = o.optInt("active_users"),
                expiredUsers = o.optInt("expired_users"), limitedUsers = o.optInt("limited_users"), disabledUsers = o.optInt("disabled_users"), onHoldUsers = o.optInt("on_hold_users"),
                incomingBandwidth = o.optLong("incoming_bandwidth"), outgoingBandwidth = o.optLong("outgoing_bandwidth"),
                version = o.optString("version")
            ) to ts
        }.getOrNull()
    }

    // === بدهکاران ===
    fun debtorKey(baseUrl: String, username: String): String = "$baseUrl|$username"

    fun readDebtors(): Map<String, com.mrm.pgmanager.data.model.DebtorInfo> = runCatching {
        val raw = prefs.getString("debtors", "[]") ?: "[]"
        val arr = org.json.JSONArray(raw)
        val map = mutableMapOf<String, com.mrm.pgmanager.data.model.DebtorInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val username = o.optString("username"); if (username.isBlank()) continue
            val baseUrl = o.optString("baseUrl").ifBlank { o.optString("base_url") }
            if (baseUrl.isBlank()) continue
            val info = com.mrm.pgmanager.data.model.DebtorInfo(
                username = username,
                baseUrl = baseUrl,
                amount = o.optLong("amount", 0L),
                currency = o.optString("currency", "").ifBlank { "" },
                markedAt = o.optLong("markedAt", o.optLong("marked_at", System.currentTimeMillis())),
                notes = o.optString("notes", o.optString("note", "")),
                autoDisabled = o.optBoolean("autoDisabled", o.optBoolean("auto_disabled", false)),
                userId = o.optLong("userId", o.optLong("user_id", 0L)),
                autoDisabledByApp = o.optBoolean("autoDisabledByApp", false),
                ownerAdmin = o.optString("ownerAdmin", "")
            )
            map[debtorKey(baseUrl, username)] = info
        }
        map
    }.getOrDefault(emptyMap())

    fun saveDebtors(map: Map<String, com.mrm.pgmanager.data.model.DebtorInfo>) = synchronized(debtorLock) {
        val editor = prefs.edit(); stageDebtors(editor, map); editor.apply()
    }

    fun getDebtor(baseUrl: String, username: String): com.mrm.pgmanager.data.model.DebtorInfo? {
        return readDebtors()[debtorKey(baseUrl, username)]
    }

    fun setDebtor(info: com.mrm.pgmanager.data.model.DebtorInfo) = synchronized(debtorLock) {
        val map = readDebtors().toMutableMap()
        map[debtorKey(info.baseUrl, info.username)] = info
        saveDebtors(map)
    }

    fun removeDebtor(baseUrl: String, username: String) = synchronized(debtorLock) {
        val map = readDebtors().toMutableMap()
        map.remove(debtorKey(baseUrl, username))
        saveDebtors(map)
    }

    /** پاسخِ دیررسِ قطع نباید بدهیِ تسویه‌شده/ویرایش‌شده را دوباره بسازد. */
    fun markDebtorAutoDisabled(session: Session, expected: com.mrm.pgmanager.data.model.DebtorInfo): Boolean =
        synchronized(sessionLock) {
            if (read() != session || expected.baseUrl != session.baseUrl || expected.userId <= 0L) return@synchronized false
            synchronized(debtorLock) {
                if (getDebtor(expected.baseUrl, expected.username) != expected) false
                else {
                    setDebtor(expected.copy(autoDisabled = true, autoDisabledByApp = true))
                    true
                }
            }
        }

    fun removeDebtorIfUnchanged(expected: com.mrm.pgmanager.data.model.DebtorInfo): Boolean = synchronized(debtorLock) {
        if (getDebtor(expected.baseUrl, expected.username) != expected) false
        else { removeDebtor(expected.baseUrl, expected.username); true }
    }

    fun readDebtorsForBase(baseUrl: String): List<com.mrm.pgmanager.data.model.DebtorInfo> {
        return readDebtors().values.filter { it.baseUrl == baseUrl }
    }

    // === ترجیحاتِ دسترس‌پذیری/حریم خصوصی (فاز ۷) ===
    // Keep old saved sizes on upgrade; never reinterpret an already-written v2 value.
    private fun readFontScalePercent(): Int = when {
        prefs.contains(FONT_SCALE_KEY) ->
            AppFontScale.normalize(prefs.getInt(FONT_SCALE_KEY, AppFontScale.DEFAULT_PERCENT))
        prefs.contains(LEGACY_FONT_SCALE_KEY) ->
            AppFontScale.fromLegacyPercent(prefs.getInt(LEGACY_FONT_SCALE_KEY, 100))
        else -> AppFontScale.DEFAULT_PERCENT
    }

    fun readUiPrefs() = com.mrm.pgmanager.data.model.UiPrefs(
        hapticsEnabled = prefs.getBoolean("ui_haptics", true),
        reduceMotion = prefs.getBoolean("ui_reduce_motion", false),
        secureScreen = prefs.getBoolean("ui_secure_screen", false),
        fontScalePercent = readFontScalePercent(),
        // Default ON: installs from before this setting record sales
        // until the admin turns the toggle off.
        poollandAutoRecordSales = prefs.getBoolean("poolland_auto_record_sales", true)
    )
    internal fun stageUiPrefs(editor: android.content.SharedPreferences.Editor, p: com.mrm.pgmanager.data.model.UiPrefs) {
        editor.putBoolean("ui_haptics", p.hapticsEnabled)
            .putBoolean("ui_reduce_motion", p.reduceMotion)
            .putBoolean("ui_secure_screen", p.secureScreen)
            .putBoolean("poolland_auto_record_sales", p.poollandAutoRecordSales)
            .putInt(FONT_SCALE_KEY, AppFontScale.normalize(p.fontScalePercent))
            .putInt(LEGACY_FONT_SCALE_KEY, AppFontScale.toLegacyPercent(p.fontScalePercent))
    }

    fun saveUiPrefs(p: com.mrm.pgmanager.data.model.UiPrefs) {
        val editor = prefs.edit(); stageUiPrefs(editor, p); editor.apply()
    }

    // === تنظیمات پشتیبان‌گیری ===
    fun readBackupUri(): String? = prefs.getString("backup_uri", null)
    fun saveBackupUri(uri: String?) = prefs.edit().putString("backup_uri", uri).apply()
    fun readBackupEnabled(): Boolean = prefs.getBoolean("backup_enabled", false)
    fun saveBackupEnabled(v: Boolean) = prefs.edit().putBoolean("backup_enabled", v).apply()
    /** بازه پشتیبان‌گیری خودکار بر حسب ساعت (0=فقط دستی، ۶/۱۲/۲۴/۷۲ ساعت) */
    fun readBackupIntervalHours(): Int = prefs.getInt("backup_interval_hours", 24).coerceIn(0, 720)
    fun saveBackupIntervalHours(h: Int) = prefs.edit().putInt("backup_interval_hours", h.coerceIn(0, 720)).apply()
    fun readBackupPassword(): String = prefs.getString("backup_password", "") ?: ""
    fun saveBackupPassword(p: String) = prefs.edit().putString("backup_password", p).apply()
    fun readBackupKeepCount(): Int = prefs.getInt("backup_keep_count", 7).coerceIn(2, 30)
    fun saveBackupKeepCount(n: Int) = prefs.edit().putInt("backup_keep_count", n.coerceIn(2, 30)).apply()
    fun readLastBackupAt(): Long = prefs.getLong("backup_last_at", 0L)
    fun saveLastBackupAt(ts: Long) = prefs.edit().putLong("backup_last_at", ts).apply()
    fun readLastBackupSuccess(): Boolean = prefs.getBoolean("backup_last_ok", true)
    fun saveLastBackupSuccess(ok: Boolean) = prefs.edit().putBoolean("backup_last_ok", ok).apply()
    fun readLastBackupMessage(): String = prefs.getString("backup_last_msg", "") ?: ""
    fun saveLastBackupMessage(m: String) = prefs.edit().putString("backup_last_msg", m).apply()

    internal fun stageBackupSettings(
        editor: android.content.SharedPreferences.Editor,
        enabled: Boolean,
        intervalHours: Int,
        keepCount: Int
    ) {
        editor.putBoolean("backup_enabled", enabled)
            .putInt("backup_interval_hours", intervalHours.coerceIn(0, 720))
            .putInt("backup_keep_count", keepCount.coerceIn(2, 30))
    }

    internal fun stageLastBackup(
        editor: android.content.SharedPreferences.Editor,
        at: Long,
        success: Boolean,
        message: String
    ) {
        editor.putLong("backup_last_at", at)
            .putBoolean("backup_last_ok", success)
            .putString("backup_last_msg", message)
    }

    // ── ترتیبِ دستیِ تمپلت‌ها ─────────────────────────────────────
    // The panel has no template-order endpoint (nodes/cores/hosts do),
    // so the admin's drag order is stored locally, keyed by panel +
    // username (not the token, so a token rotation keeps the order
    // and a backup restore on the same account finds it again).
    private fun templateOrderKey(session: Session): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        for (part in listOf(session.baseUrl, session.username)) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            digest.update(java.nio.ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            digest.update(bytes)
        }
        return "template_order_" + digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun readTemplateOrder(session: Session): List<Int> =
        prefs.getString(templateOrderKey(session), null)
            ?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.distinct()
            ?: emptyList()

    fun saveTemplateOrder(session: Session, ids: List<Int>) {
        prefs.edit().putString(templateOrderKey(session), ids.distinct().joinToString(",")).apply()
    }

    /** All stored template orders, for backup export. */
    fun readAllTemplateOrders(): Map<String, List<Int>> =
        prefs.all.entries
            .filter { it.key.startsWith("template_order_") && it.value is String }
            .associate { (key, value) ->
                key to (value as String).split(',').mapNotNull { it.trim().toIntOrNull() }.distinct()
            }
            .filterValues { it.isNotEmpty() }

    internal fun stageTemplateOrders(
        editor: android.content.SharedPreferences.Editor,
        orders: Map<String, List<Int>>
    ) {
        orders.forEach { (key, ids) ->
            if (key.startsWith("template_order_") && ids.isNotEmpty()) {
                editor.putString(key, ids.distinct().joinToString(","))
            }
        }
    }
}
