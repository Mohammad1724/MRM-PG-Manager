package com.mrm.pgmanager.data.model

/** تنظیمات بروزرسانی و هشدارها؛ در EncryptedSharedPreferences ذخیره می‌شود. */
data class MonitoringSettings(
    val autoRefreshEnabled: Boolean = true,
    val refreshIntervalSeconds: Int = 10,
    /** false = فقط Dashboard، true = هنگام بازبودن کل اپ */
    val refreshWhileAppOpen: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val notifyUserActions: Boolean = true,
    val notifyLimited: Boolean = true,
    val notifyExpired: Boolean = true,
    val notifyNearLimit: Boolean = true,
    val nearLimitPercent: Int = 80,
    val notifyNearExpiry: Boolean = true,
    val nearExpiryDays: Int = 1,
    val notifySystemHealth: Boolean = true,
    val cpuThreshold: Int = 85,
    val ramThreshold: Int = 85,
    val diskThreshold: Int = 90,
    val notifyPanelOffline: Boolean = true,
    val notifyNodeOffline: Boolean = true,
    /** هنگام قطع اتصال، آخرین داده‌های دریافت‌شده با برچسب «آفلاین» نمایش داده می‌شود. */
    val offlineCacheEnabled: Boolean = true,
    /** هشدار زمانی که کاربران آنلاین هم‌زمان از حد مجاز عبور کند. */
    val notifyCapacity: Boolean = false,
    val capacityOnlineLimit: Int = 500,
    /** بدهکاران */
    val debtorAutoDisableEnabled: Boolean = false,
    val debtorAutoDisableAfterHours: Int = 24,
    val notifyDebtor: Boolean = true,
    val notifyDebtorOverdue: Boolean = true,
    val debtorCurrency: String = ""
) {
    /**
     * فقط فیلدهایی که نسبت به [base] عوض شده‌اند از [updated] گرفته می‌شوند؛
     * بقیه از نسخهٔ تازهٔ ذخیره‌شده (this) می‌مانند. این جلوی برگشتنِ
     * بی‌صداکردن از روی اعلان را وقتی state درون‌حافظه کهنه است می‌گیرد.
     */
    fun mergeChangesFrom(base: MonitoringSettings, updated: MonitoringSettings): MonitoringSettings = copy(
        autoRefreshEnabled = if (updated.autoRefreshEnabled != base.autoRefreshEnabled) updated.autoRefreshEnabled else autoRefreshEnabled,
        refreshIntervalSeconds = if (updated.refreshIntervalSeconds != base.refreshIntervalSeconds) updated.refreshIntervalSeconds else refreshIntervalSeconds,
        refreshWhileAppOpen = if (updated.refreshWhileAppOpen != base.refreshWhileAppOpen) updated.refreshWhileAppOpen else refreshWhileAppOpen,
        notificationsEnabled = if (updated.notificationsEnabled != base.notificationsEnabled) updated.notificationsEnabled else notificationsEnabled,
        notifyUserActions = if (updated.notifyUserActions != base.notifyUserActions) updated.notifyUserActions else notifyUserActions,
        notifyLimited = if (updated.notifyLimited != base.notifyLimited) updated.notifyLimited else notifyLimited,
        notifyExpired = if (updated.notifyExpired != base.notifyExpired) updated.notifyExpired else notifyExpired,
        notifyNearLimit = if (updated.notifyNearLimit != base.notifyNearLimit) updated.notifyNearLimit else notifyNearLimit,
        nearLimitPercent = if (updated.nearLimitPercent != base.nearLimitPercent) updated.nearLimitPercent else nearLimitPercent,
        notifyNearExpiry = if (updated.notifyNearExpiry != base.notifyNearExpiry) updated.notifyNearExpiry else notifyNearExpiry,
        nearExpiryDays = if (updated.nearExpiryDays != base.nearExpiryDays) updated.nearExpiryDays else nearExpiryDays,
        notifySystemHealth = if (updated.notifySystemHealth != base.notifySystemHealth) updated.notifySystemHealth else notifySystemHealth,
        cpuThreshold = if (updated.cpuThreshold != base.cpuThreshold) updated.cpuThreshold else cpuThreshold,
        ramThreshold = if (updated.ramThreshold != base.ramThreshold) updated.ramThreshold else ramThreshold,
        diskThreshold = if (updated.diskThreshold != base.diskThreshold) updated.diskThreshold else diskThreshold,
        notifyPanelOffline = if (updated.notifyPanelOffline != base.notifyPanelOffline) updated.notifyPanelOffline else notifyPanelOffline,
        notifyNodeOffline = if (updated.notifyNodeOffline != base.notifyNodeOffline) updated.notifyNodeOffline else notifyNodeOffline,
        offlineCacheEnabled = if (updated.offlineCacheEnabled != base.offlineCacheEnabled) updated.offlineCacheEnabled else offlineCacheEnabled,
        notifyCapacity = if (updated.notifyCapacity != base.notifyCapacity) updated.notifyCapacity else notifyCapacity,
        capacityOnlineLimit = if (updated.capacityOnlineLimit != base.capacityOnlineLimit) updated.capacityOnlineLimit else capacityOnlineLimit,
        debtorAutoDisableEnabled = if (updated.debtorAutoDisableEnabled != base.debtorAutoDisableEnabled) updated.debtorAutoDisableEnabled else debtorAutoDisableEnabled,
        debtorAutoDisableAfterHours = if (updated.debtorAutoDisableAfterHours != base.debtorAutoDisableAfterHours) updated.debtorAutoDisableAfterHours else debtorAutoDisableAfterHours,
        notifyDebtor = if (updated.notifyDebtor != base.notifyDebtor) updated.notifyDebtor else notifyDebtor,
        notifyDebtorOverdue = if (updated.notifyDebtorOverdue != base.notifyDebtorOverdue) updated.notifyDebtorOverdue else notifyDebtorOverdue,
        debtorCurrency = if (updated.debtorCurrency != base.debtorCurrency) updated.debtorCurrency else debtorCurrency
    )

    /**
     * بازنشانیِ «پایش و اعلان‌ها» به پیش‌فرض — فقط همان دامنه.
     *
     * قطعِ خودکارِ بدهکار و واحدِ پول در تبِ «پیش‌فرض‌های کاربر» زندگی
     * می‌کنند، نه در تبِ پایش؛ بازنشانیِ پایش نباید بی‌صدا آن‌ها را
     * پاک کند (قبلاً کلِ [MonitoringSettings] پیش‌فرض می‌شد).
     */
    fun resetMonitoringAndNotifications(): MonitoringSettings = MonitoringSettings(
        debtorAutoDisableEnabled = debtorAutoDisableEnabled,
        debtorAutoDisableAfterHours = debtorAutoDisableAfterHours,
        debtorCurrency = debtorCurrency
    )
}

/**
 * Identity of the notification configuration a monitoring baseline was
 * built under. When it changes (notifications/toggles/thresholds turned
 * on or adjusted), the stored baseline is stale: the next run must
 * re-baseline silently instead of alerting on transitions that happened
 * while notifications were off (old alert) or missing ones whose
 * threshold moved.
 */
fun MonitoringSettings.notificationBaselineSignature(): String = listOf(
    notificationsEnabled, notifyLimited, notifyExpired, notifyNearLimit,
    nearLimitPercent, notifyNearExpiry, nearExpiryDays, notifySystemHealth,
    cpuThreshold, ramThreshold, diskThreshold, notifyPanelOffline,
    notifyNodeOffline, notifyCapacity, capacityOnlineLimit
).joinToString("|")

/**
 * Per-domain baseline signatures. A single shared signature meant one
 * failing endpoint (nodes, for an admin without nodes.stats) kept the
 * whole baseline "stale" forever and silenced every other alert —
 * user events, health, panel-offline. Each domain now re-baselines
 * only itself; health/capacity/panel-offline are latch-based current
 * states and carry no baseline signature at all.
 */
fun MonitoringSettings.userBaselineSignature(): String = listOf(
    notificationsEnabled, notifyLimited, notifyExpired, notifyNearLimit,
    nearLimitPercent, notifyNearExpiry, nearExpiryDays
).joinToString("|")

fun MonitoringSettings.nodeBaselineSignature(): String = listOf(
    notificationsEnabled, notifyNodeOffline
).joinToString("|")

/**
 * Health/capacity latch after one evaluation, shared by the foreground
 * dashboard and the background worker so the two engines cannot drift.
 *
 * Disabled (globally or per-toggle) clears the latch: re-enabling
 * mid-violation must alert once for the *current* violation instead of
 * finding the latch already set by a silent run. Enabled + violating +
 * unlatched fires; the latch only sticks when the notification was
 * actually delivered ([delivered] true) — an OS-level drop (permission
 * or channel off) leaves it clear so the next evaluation retries.
 */
fun alertLatchAfter(condition: Boolean, enabled: Boolean, latched: Boolean, delivered: Boolean?): Boolean =
    when {
        !enabled || !condition -> false
        latched -> true
        else -> delivered == true
    }

/** Whether this evaluation should attempt to post a health/capacity alert. */
fun alertShouldFire(condition: Boolean, enabled: Boolean, latched: Boolean): Boolean =
    enabled && condition && !latched
