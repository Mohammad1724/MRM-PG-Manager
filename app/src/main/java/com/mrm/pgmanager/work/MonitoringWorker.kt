package com.mrm.pgmanager.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.alertLatchAfter
import com.mrm.pgmanager.data.model.alertShouldFire
import com.mrm.pgmanager.data.model.nodeBaselineSignature
import com.mrm.pgmanager.data.model.userBaselineSignature
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.utils.DateLogic
import com.mrm.pgmanager.utils.NetworkStatus
import com.mrm.pgmanager.utils.NotificationHelper
import com.mrm.pgmanager.utils.NotificationIds
import com.mrm.pgmanager.utils.SessionCleanup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.TimeUnit

class MonitoringWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    companion object {
        const val UNIQUE_NAME = "mrm_background_monitoring"

        fun schedule(context: Context) {
            // بدونِ این محدودیت، WorkManager بررسی را حتی وقتی گوشی اینترنت
            // ندارد اجرا می‌کرد؛ درخواست شکست می‌خورد و اعلانِ «اتصال به پنل
            // ناموفق» می‌آمد در حالی که پنل سالم بود.
            val request = PeriodicWorkRequestBuilder<MonitoringWorker>(15, TimeUnit.MINUTES)
                // پنل خوابیده: retry با backoff نمایی از ۱۵ دقیقه، نه کوبیدن شبکه.
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request
                )
            }
        }

        fun cancel(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME) }
        }
    }

    override suspend fun doWork(): Result {
        val store = SessionStore(applicationContext)
        val session = store.read() ?: return Result.success()
        val settings = store.readMonitoringSettings()
        // هیچ مصرف‌کننده‌ای نیست (اعلان خاموش، کش آفلاین خاموش، قطع خودکار
        // بدهکار خاموش، ویجتی هم روی هوم‌اسکرین نیست): درخواست شبکه نزن.
        // با روشن‌شدن هرکدام، baseline کهنه بی‌صدا تازه می‌شود.
        if (!settings.notificationsEnabled && !settings.offlineCacheEnabled &&
            !settings.debtorAutoDisableEnabled &&
            !com.mrm.pgmanager.widget.PanelWidgetProvider.hasWidgets(applicationContext)
        ) return Result.success()
        // Per-domain baseline freshness: if the user-event (or node)
        // configuration changed since that domain's baseline was built
        // (e.g. notifications were off, then enabled), that domain
        // re-baselines silently this run. Domains are independent — a
        // failing node endpoint must not keep the user baseline stale
        // (that silenced every worker alert), and vice versa.
        val userSignature = settings.userBaselineSignature()
        val userBaselineStale = store.readMonitoringSignature(session, "users") != userSignature
        val nodeSignature = settings.nodeBaselineSignature()
        val nodeBaselineStale = store.readMonitoringSignature(session, "nodes") != nodeSignature
        return runCatching {
            val stats = PanelApi.systemStats(session)
            if (store.read() != session) return Result.success()
            // اتصال برقرار شد؛ latch مربوط به آفلاین/انقضای نشست ریست می‌شود.
            store.saveAlertFlag(session, "panel_offline", false)
            store.saveAlertCount(session, "panel_offline", 0)
            // کش آفلاین/ویجت: آخرین وضعیت موفق همیشه به‌روز نگه داشته می‌شود (حتی اگر اعلان‌ها خاموش باشند).
            store.saveStatsCache(session, stats)
            // بروزرسانی ویجت پس از کش جدید
            com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(applicationContext)

            // فهرستِ کاملِ کاربران فقط وقتی دانلود می‌شود که واقعاً لازم باشد:
            //  • اعلان‌های به‌ازای هر کاربر (limited/expired/near-limit/near-expiry) روشن باشند، یا
            //  • کشِ آفلاین روشن باشد (فهرست برای حالتِ بی‌اینترنت).
            // قبلاً هر ۱۵ دقیقه همهٔ کاربران (روی پنل‌های بزرگ چند مگابایت) گرفته می‌شد،
            // حتی وقتی همهٔ این‌ها خاموش بودند و فقط سلامتِ سیستم مهم بود.
            val perUserNotifications = settings.notificationsEnabled &&
                (settings.notifyLimited || settings.notifyExpired || settings.notifyNearLimit || settings.notifyNearExpiry)
            val needUsers = perUserNotifications || settings.offlineCacheEnabled
            // Isolated: a users-endpoint failure (e.g. 403 for a limited
            // admin) skips only user events/cache; node, debtor and
            // health alerts below still run. A 401 is not isolated — it
            // expires the session via the outer handler.
            if (needUsers) {
                val usersResult = runCatching { PanelApi.users(session) }
                usersResult.exceptionOrNull()?.let { e ->
                    if (e is CancellationException || PanelApi.isUnauthorized(e)) throw e
                }
                val users = usersResult.getOrNull()
                if (users != null) {
                    if (store.read() != session) return Result.success()
                    store.saveUsersCache(session, users)
                    val oldStates = store.readNotificationStates(session)
                    val newStates = users.associate { user ->
                        val usage = if (user.dataLimit > 0L) com.mrm.pgmanager.utils.roundedPercent(user.usedTraffic, user.dataLimit) else 0
                        val nearExpiry = DateLogic.isNearExpiry(user.expire, settings.nearExpiryDays)
                        user.id to "${user.status}|$usage|$nearExpiry"
                    }
                    // Baseline advances even with notifications off (only
                    // alerting is gated) — except entries whose alert was
                    // dropped by the OS, which keep their old state so
                    // the alert retries instead of being lost.
                    val advanced = newStates.toMutableMap()
                    if (perUserNotifications && !userBaselineStale &&
                        oldStates.isNotEmpty()) users.forEach { user ->
                        val old = oldStates[user.id] ?: return@forEach
                        val now = newStates[user.id] ?: return@forEach
                        if (old == now) return@forEach
                        val usage = if (user.dataLimit > 0L) com.mrm.pgmanager.utils.roundedPercent(user.usedTraffic, user.dataLimit) else 0
                        val oldUsage = old.split("|").getOrNull(1)?.toIntOrNull() ?: 0
                        val kinds = buildList {
                            if (settings.notifyLimited && user.status == "limited" && !old.startsWith("limited")) add("limited")
                            if (settings.notifyExpired && user.status == "expired" && !old.startsWith("expired")) add("expired")
                            if (settings.notifyNearLimit && usage >= settings.nearLimitPercent && oldUsage < settings.nearLimitPercent) add("near_limit")
                            if (settings.notifyNearExpiry && now.substringAfterLast("|").toBoolean() && !old.substringAfterLast("|").toBoolean()) add("near_expiry")
                        }
                        if (kinds.isEmpty()) return@forEach
                        // Claim the transition so the foreground engine
                        // cannot post the same event concurrently.
                        if (!store.claimNotificationState(session, user.id, old, now)) {
                            advanced.remove(user.id)
                            return@forEach
                        }
                        var delivered = true
                        kinds.forEach { kind ->
                            val (title, body) = when (kind) {
                                "limited" -> applicationContext.getString(R.string.us_n_limited) to
                                    applicationContext.getString(R.string.us_n_limited_body, user.username)
                                "expired" -> applicationContext.getString(R.string.us_n_expired) to
                                    applicationContext.getString(R.string.us_n_expired_body, user.username)
                                "near_limit" -> applicationContext.getString(R.string.us_n_near_limit) to
                                    applicationContext.getString(R.string.us_n_near_limit_body, user.username, usage)
                                else -> applicationContext.getString(R.string.us_n_near_expiry) to
                                    applicationContext.getString(R.string.us_n_near_expiry_body, user.username)
                            }
                            if (!NotificationHelper.post(applicationContext, NotificationIds.userEvent(kind, user.id), NotificationHelper.CHANNEL_EVENTS, title, body, targetUsername = user.username, targetSession = session, targetUserId = user.id, kind = kind)) {
                                delivered = false
                            }
                        }
                        if (!delivered) {
                            store.revertNotificationState(session, user.id, now, old)
                            advanced[user.id] = old
                        }
                    }
                    if (store.read() == session) {
                        store.mergeNotificationStates(session, oldStates, advanced)
                        // Signature advances even when an alert was
                        // dropped: the retained old entry above is what
                        // retries, and a stale signature would suppress
                        // that retry and then absorb the transition.
                        store.saveMonitoringSignature(session, "users", userSignature)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            if (store.read() != session) return Result.success()

            // وضعیت نودها: تغییر آنلاین/آفلاین در پس‌زمینه هم هشدار می‌دهد (baseline ذخیره می‌شود).
            // فقط وقتی هشدارِ نود روشن است؛ وگرنه یک درخواستِ اضافه (و برای ادمینِ بدونِ nodes.stats یک ۴۰۳ بیهوده) است.
            // Isolated like users: a node-endpoint failure re-baselines
            // nothing and silences nothing else; only a 401 escapes.
            if (settings.notifyNodeOffline) {
                val nodesResult = runCatching { PanelApi.nodeOnlineStates(session) }
                nodesResult.exceptionOrNull()?.let { e ->
                    if (e is CancellationException || PanelApi.isUnauthorized(e)) throw e
                }
                val states = nodesResult.getOrNull()
                if (states != null) {
                    if (store.read() != session) return Result.success()
                    val oldNodes = store.readNodeStates(session)
                    val advanced = states.toMutableMap()
                    if (settings.notificationsEnabled && !nodeBaselineStale &&
                        oldNodes.isNotEmpty()) states.forEach { (id, online) ->
                        val prev = oldNodes[id] ?: return@forEach
                        if (prev == online) return@forEach
                        if (!store.claimNodeState(session, id, prev, online)) {
                            advanced.remove(id)
                            return@forEach
                        }
                        val delivered = if (!online) {
                            NotificationHelper.post(applicationContext, NotificationIds.nodeOffline(id), NotificationHelper.CHANNEL_SYSTEM, applicationContext.getString(R.string.mw_node_offline), applicationContext.getString(R.string.mw_node_offline_body, id), targetTab = NotificationHelper.DEST_STATISTICS, kind = "node_offline", targetSession = session)
                        } else {
                            NotificationHelper.post(applicationContext, NotificationIds.nodeOnline(id), NotificationHelper.CHANNEL_SYSTEM, applicationContext.getString(R.string.mw_node_online), applicationContext.getString(R.string.mw_node_online_body, id), targetTab = NotificationHelper.DEST_STATISTICS, targetSession = session)
                        }
                        if (!delivered) {
                            store.revertNodeState(session, id, online, prev)
                            advanced[id] = prev
                        }
                    }
                    if (store.read() == session) {
                        store.mergeNodeStates(session, oldNodes, advanced)
                        store.saveMonitoringSignature(session, "nodes", nodeSignature)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            if (store.read() != session) return Result.success()

            // === بدهکاران: قطع خودکار پس از X ساعت ===
            if (settings.debtorAutoDisableEnabled) {
                val debtors = store.readDebtors().values.filter { it.belongsToAdmin(session.baseUrl, session.username) }
                debtors.forEach { d ->
                    currentCoroutineContext().ensureActive()
                    if (store.read() != session) return Result.success()
                    val pendingKey = "debtor_pending:${d.username}"
                    if (d.autoDisabled) {
                        // An auto-disable whose notification was dropped
                        // (permission/channel off) retries here instead
                        // of being lost with the autoDisabled flag.
                        if (store.readAlertFlag(session, pendingKey) &&
                            !(settings.notificationsEnabled && settings.notifyDebtorOverdue)
                        ) {
                            // Turned off in-app meanwhile: drop the pending
                            // alert instead of firing it on re-enable.
                            store.saveAlertFlag(session, pendingKey, false)
                        } else if (store.readAlertFlag(session, pendingKey)) {
                            val delivered = NotificationHelper.post(applicationContext, NotificationIds.debtorOverdue(d.username), NotificationHelper.CHANNEL_EVENTS, applicationContext.getString(R.string.us_n_auto_disable), applicationContext.getString(R.string.us_n_auto_disable_body, d.username, settings.debtorAutoDisableAfterHours, d.amount.toString(), d.currency), targetUsername = d.username, targetSession = session, targetUserId = d.userId, kind = "debtor_overdue")
                            if (delivered) store.saveAlertFlag(session, pendingKey, false)
                        }
                        return@forEach
                    }
                    if (!d.isOverdue(settings.debtorAutoDisableAfterHours)) return@forEach
                    if (com.mrm.pgmanager.data.api.DebtorActions.disableIfOverdue(
                            session, d, settings.debtorAutoDisableAfterHours, store
                        ) && settings.notificationsEnabled && settings.notifyDebtorOverdue) {
                        val delivered = NotificationHelper.post(applicationContext, NotificationIds.debtorOverdue(d.username), NotificationHelper.CHANNEL_EVENTS, applicationContext.getString(R.string.us_n_auto_disable), applicationContext.getString(R.string.us_n_auto_disable_body, d.username, settings.debtorAutoDisableAfterHours, d.amount.toString(), d.currency), targetUsername = d.username, targetSession = session, targetUserId = d.userId, kind = "debtor_overdue")
                        if (!delivered) store.saveAlertFlag(session, pendingKey, true)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            if (store.read() != session) return Result.success()

            // هشدار سلامت سیستم با latch: تا وقتی شرط برقرار است فقط یک‌بار هشدار می‌دهیم؛
            // با برطرف‌شدن شرط، latch آزاد می‌شود تا هشدار بعدی دوباره صادر شود.
            // F1: ظرفیت آنلاین سوییچِ مستقل است و نباید پشت گیتِ notifySystemHealth زندانی باشد.
            // Same latch semantics as the foreground dashboard
            // (alertLatchAfter): disabled clears the latch so re-enabling
            // mid-violation alerts once; a dropped notification does not
            // latch, so it retries.
            fun healthAlert(key: String, id: Int, title: String, body: String, condition: Boolean, enabled: Boolean) {
                val latched = store.readAlertFlag(session, key)
                var delivered: Boolean? = null
                if (alertShouldFire(condition, enabled, latched) &&
                    store.claimAlertFlag(session, key)
                ) {
                    delivered = NotificationHelper.post(applicationContext, id, NotificationHelper.CHANNEL_SYSTEM, title, body, targetTab = NotificationHelper.DEST_STATISTICS, kind = if (key == "capacity") "capacity" else "system_health", targetSession = session)
                    if (delivered == false) store.saveAlertFlag(session, key, false)
                } else if (alertShouldFire(condition, enabled, latched)) {
                    // The other engine claimed it first.
                    delivered = true
                }
                val after = alertLatchAfter(condition, enabled, latched, delivered)
                if (after != store.readAlertFlag(session, key)) {
                    store.saveAlertFlag(session, key, after)
                }
            }
            val healthEnabled = settings.notificationsEnabled && settings.notifySystemHealth
            val ram = if (stats.memTotal > 0L) com.mrm.pgmanager.utils.roundedPercent(stats.memUsed, stats.memTotal) else 0
            val disk = if (stats.diskTotal > 0L) com.mrm.pgmanager.utils.roundedPercent(stats.diskUsed, stats.diskTotal) else 0
            if (stats.cpuUsage.isFinite()) {
                healthAlert("cpu", NotificationIds.CPU, applicationContext.getString(R.string.mw_cpu), applicationContext.getString(R.string.mw_cpu_body, "%.1f".format(stats.cpuUsage)), stats.cpuUsage >= settings.cpuThreshold, healthEnabled)
            }
            healthAlert("ram", NotificationIds.RAM, applicationContext.getString(R.string.mw_ram), applicationContext.getString(R.string.mw_ram_body, ram), ram >= settings.ramThreshold, healthEnabled)
            healthAlert("disk", NotificationIds.DISK, applicationContext.getString(R.string.mw_disk), applicationContext.getString(R.string.mw_disk_body, disk), disk >= settings.diskThreshold, healthEnabled)
            // هشدار ظرفیت آنلاین: بلوک مستقل با کلید و latch خودش.
            healthAlert("capacity", NotificationIds.CAPACITY, applicationContext.getString(R.string.mw_capacity), applicationContext.getString(R.string.mw_capacity_body, stats.onlineUsers, settings.capacityOnlineLimit), stats.onlineUsers >= settings.capacityOnlineLimit, settings.notificationsEnabled && settings.notifyCapacity)
            Result.success()
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            if (store.read() != session) return Result.success()
            when {
                // توکن منقضی شده: اسپم نمی‌کنیم؛ فقط یک‌بار اطلاع و توقف retry.
                // نشستِ فعال کنار می‌رود (حساب در لیست می‌ماند) تا دفعهٔ بعد که اپ باز شد
                // مستقیم صفحهٔ ورودِ پیش‌پرشده را ببیند و بررسی‌های بعدی بیهوده ۴۰۱ نخورند.
                PanelApi.isUnauthorized(e) -> {
                    // Only the worker that atomically expires this active credential may notify.
                    if (store.expireActive(session)) {
                        SessionCleanup.afterExpiry(applicationContext, store, session)
                        if (settings.notificationsEnabled) {
                            NotificationHelper.post(applicationContext, NotificationIds.SESSION_EXPIRED, NotificationHelper.CHANNEL_SYSTEM, applicationContext.getString(R.string.mw_session), applicationContext.getString(R.string.mw_session_body), kind = "session_expired", targetSession = session)
                        }
                    }
                    Result.success()
                }
                com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN -> {
                    store.invalidateUsersCache(session)
                    store.invalidateStatsCache(session)
                    com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(applicationContext)
                    Result.success()
                }
                else -> {
                    // سه شرط تا وقتی اعلان بدهیم:
                    //  ۱. خودِ گوشی اینترنت داشته باشد — وگرنه تقصیرِ پنل نیست.
                    //  ۲. دو بررسیِ پشتِ‌سرِ هم شکست خورده باشد — یک قطعیِ لحظه‌ای
                    //     (ری‌استارتِ سرور، تایم‌اوتِ گذرا) ارزشِ بیدارکردنِ کاربر را ندارد.
                    //  ۳. latch باز باشد — تا وقتی پنل برنگشته، دوباره اعلان ندهیم.
                    // Same strikes/latch the foreground dashboard shares.
                    val online = NetworkStatus.hasValidatedInternet(applicationContext)
                    val strikes = if (online) {
                        store.incrementAlertCount(session, "panel_offline")
                    } else {
                        store.saveAlertCount(session, "panel_offline", 0)
                        0
                    }
                    if (online && strikes >= 2 && settings.notifyPanelOffline &&
                        !store.readAlertFlag(session, "panel_offline")
                    ) {
                        if (settings.notificationsEnabled) {
                            if (store.claimAlertFlag(session, "panel_offline")) {
                                val host = runCatching { java.net.URI(session.baseUrl).host }.getOrNull()
                                    ?.takeIf { it.isNotBlank() } ?: session.baseUrl
                                val delivered = NotificationHelper.post(
                                    applicationContext, NotificationIds.PANEL_OFFLINE, NotificationHelper.CHANNEL_SYSTEM,
                                    applicationContext.getString(R.string.mw_unreachable),
                                    applicationContext.getString(R.string.mw_unreachable_body, host),
                                    kind = "panel_offline",
                                    targetSession = session
                                )
                                // Dropped: unlatch so the next failure
                                // retries instead of losing the alert.
                                if (!delivered) store.saveAlertFlag(session, "panel_offline", false)
                            }
                        } else {
                            // Latch even when silent (in-app off) so
                            // enabling notifications mid-outage does not
                            // fire an old alert.
                            store.saveAlertFlag(session, "panel_offline", true)
                        }
                    }
                    Result.retry()
                }
            }
        }
    }
}
