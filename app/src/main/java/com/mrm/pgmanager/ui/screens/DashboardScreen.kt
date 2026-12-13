package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.animatedFloatValue
import com.mrm.pgmanager.ui.designsystem.animatedBytes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mrm.pgmanager.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.PanelAdmin
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.StatsRange
import com.mrm.pgmanager.data.model.SystemStats
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.nodeBaselineSignature
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.spinWhile
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsPullRefreshIndicator
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.animatedCount
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.NotificationHelper
import kotlinx.coroutines.ensureActive
import com.mrm.pgmanager.utils.NotificationIds
import com.mrm.pgmanager.utils.formatBytes
import com.mrm.pgmanager.utils.formatPercent
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

/**
 * Dashboard body state for the shared crossfade. Content carries the
 * stats snapshot for the leaving layer; the content key is the kind
 * only, so a refresh updating stats in place never replays a
 * whole-dashboard crossfade.
 */
private sealed interface DashboardBodyState {
    data object Loading : DashboardBodyState
    data class Error(val message: String?) : DashboardBodyState
    data class Content(val stats: SystemStats) : DashboardBodyState
    data object None : DashboardBodyState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    session: Session,
    settings: MonitoringSettings,
    onSessionExpired: () -> Unit,
    onOpenSettings: () -> Unit = {},
    /** I2: تپ روی کارت‌های حلقه‌ای معیارهای سیستم به تب آمار می‌رود. */
    onOpenStatistics: () -> Unit = {}
) {
    val settingsLabel = stringResource(R.string.app_settings)
    val refreshLabel = stringResource(R.string.refresh)
    val theme = LocalThemeState.current
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { com.mrm.pgmanager.data.storage.SessionStore(context) }
    // latch هشدارها در SessionStore می‌ماند (همان کلیدهای ورکر: cpu/ram/disk/
    // capacity) نه در remember؛ صفحه با رفتن از تب dispose می‌شود و remember
    // صفر می‌شد، پس هر برگشت به تب همان هشدار را دوباره می‌فرستاد. فلگ‌ها
    // owner-scoped‌اند، پس سوییچ حساب هم هشدار کاذب نمی‌سازد.
    // baseline نود هم از همان حافظهٔ ماندگار می‌آید تا گذارِ دیده‌شده تکرار نشود.
    var lastNodeStates by remember(session) { mutableStateOf(store.readNodeStates(session)) }
    var sessionExpiredNotified by remember(session) { mutableStateOf(false) }
    fun notifySessionExpired() {
        if (!sessionExpiredNotified) { sessionExpiredNotified = true; onSessionExpired() }
    }
    // D4: مهر زمانِ آفلاین هم متعلق به همین حساب است؛ با سوییچ نباید بنر حساب قبلی بماند.
    var offlineAt by remember(session) { mutableStateOf<Long?>(null) }
    var lastWidgetUpdateAt by remember { mutableStateOf(0L) }
    var inForeground by remember { mutableStateOf(true) }
    val lifecycle = (androidx.compose.ui.platform.LocalContext.current as? LifecycleOwner)?.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> inForeground = event == Lifecycle.Event.ON_RESUME }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    val pageActive = rememberUpdatedState(com.mrm.pgmanager.ui.components.LocalPageActive.current)
    // مقدارِ اولیه از حافظهٔ برنامه می‌آید: با برگشتن به این تب، صفحه فوراً با
    // آخرین دادهٔ دیده‌شده ساخته می‌شود به‌جای اینکه خالی بیاید و بعد پر شود.
    val statsKey = PanelCache.statsKey(session)
    var stats by remember(session) { mutableStateOf(PanelCache.get<SystemStats>(statsKey)) }
    var loading by remember(session) { mutableStateOf(PanelCache.get<SystemStats>(statsKey) == null) }
    var manualRefreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var trafficPoints by remember(session) {
        // بازهٔ پیش‌فرضِ اولیه LAST_7D است؛ کشِ همان بازه مقدار اولیه می‌شود.
        mutableStateOf(PanelCache.get<List<TrafficPoint>>(PanelCache.trafficKey(session, StatsRange.LAST_7D.name)) ?: emptyList())
    }
    // بازهٔ نمودارِ مصرف — قبلاً دو «منو»ی تزئینی بود که کلیک هم نمی‌شدند.
    var chartRange by remember { mutableStateOf(StatsRange.LAST_7D) }
    var chartMenuOpen by remember { mutableStateOf(false) }
    // D2: بازه‌ای که همین حالا برایش درخواست ترافیک در پرواز است؛ از دو درخواست
    // یکسانِ هم‌زمان (لود صفحه + افکت تغییر بازه) جلوگیری می‌کند.
    var trafficRangeInFlight by remember(session) { mutableStateOf<StatsRange?>(null) }
    var chartLoading by remember(session) { mutableStateOf(trafficPoints.isEmpty()) }
    var chartError by remember(session) { mutableStateOf<String?>(null) }
    // نگهبانِ نسل: پاسخِ درخواستِ کهنه (رفرشِ هم‌پوشان/تغییر بازه) روی دادهٔ
    // تازه‌تر نمی‌نشیند.
    val loadGuard = remember(session) { GenerationGuard() }
    val trafficGuard = remember(session) { GenerationGuard() }
    // فهرستِ ادمین‌ها: فقط برای حسابی که مجوزِ خواندنش را دارد. اگر پنل ۴۰۳ داد،
    // بخش کلاً پنهان می‌شود به‌جای اینکه خطا نشان بدهیم.
    var admins by remember(session) { mutableStateOf<List<PanelAdmin>?>(null) }
    var debtorTotals by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var debtorCount by remember { mutableStateOf(0) }
    fun refreshDebtors() {
        val all = store.readDebtors().values.filter { it.belongsToAdmin(session.baseUrl, session.username) }
        debtorCount = all.size
        // Never sum mixed currencies under the first one's label.
        debtorTotals = com.mrm.pgmanager.data.model.debtorTotalsByCurrency(all, settings.debtorCurrency)
    }
    LaunchedEffect(Unit) { refreshDebtors() }

    // latch قطع پنل owner-scoped است و فقط با موفقیتِ واقعی آزاد می‌شود؛
    // ریست‌کردنش هنگام ساخته‌شدن صفحه یعنی هشدار تکراری در هر برگشت به تب.

    // D2: تنها مسیر درخواست ترافیک. اگر همان بازه در پرواز است، صدا زدنِ دوباره
    // (از load و از افکت تغییر بازه) ریکوئست تکراری نمی‌سازد. نتیجه فقط وقتی به
    // state می‌نشیند که بازه هنوز همان باشد؛ کش مخصوص همان بازه همیشه نوشته می‌شود.
    fun fetchTraffic(range: StatsRange) {
        if (trafficRangeInFlight == range) return
        trafficRangeInFlight = range
        val token = trafficGuard.next()
        if (range == chartRange) { chartLoading = true; chartError = null }
        scope.launch {
            try {
                runCatching { PanelApi.trafficUsage(session, range) }
                    .onSuccess { pts ->
                        PanelCache.put(PanelCache.trafficKey(session, range.name), pts)
                        if (trafficGuard.isCurrent(token) && range == chartRange) {
                            trafficPoints = pts; chartError = null
                        }
                    }
                    .onFailure { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        if (!trafficGuard.isCurrent(token) || range != chartRange) return@onFailure
                        // خطای نمودار خاموش نمی‌ماند: زیر نمودار با تلاش مجدد.
                        if (PanelApi.isUnauthorized(e)) notifySessionExpired()
                        else chartError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    }
            } finally {
                if (trafficGuard.isCurrent(token)) {
                    trafficRangeInFlight = null
                    if (range == chartRange) chartLoading = false
                }
            }
        }
    }
    fun evaluateHealth(s: SystemStats) {
        // Identical latch semantics to the background worker
        // (alertLatchAfter): disabled clears the latch so re-enabling
        // mid-violation alerts once, a dropped notification does not
        // latch, and the latch is claimed atomically so foreground and
        // worker cannot both post the same violation.
        fun latch(key: String, id: Int, title: String, message: String, kind: String, condition: Boolean, enabled: Boolean) {
            val latched = store.readAlertFlag(session, key)
            var delivered: Boolean? = null
            if (com.mrm.pgmanager.data.model.alertShouldFire(condition, enabled, latched) &&
                store.claimAlertFlag(session, key)
            ) {
                delivered = NotificationHelper.post(context, id, NotificationHelper.CHANNEL_SYSTEM, title, message, targetTab = NotificationHelper.DEST_STATISTICS, kind = kind, targetSession = session)
                if (!delivered) store.saveAlertFlag(session, key, false)
            } else if (com.mrm.pgmanager.data.model.alertShouldFire(condition, enabled, latched)) {
                delivered = true // the worker claimed it first
            }
            val after = com.mrm.pgmanager.data.model.alertLatchAfter(condition, enabled, latched, delivered)
            if (after != store.readAlertFlag(session, key)) store.saveAlertFlag(session, key, after)
        }
        // F1: ظرفیت آنلاین سوییچِ مستقل دارد؛ early-return قبلی روی notifySystemHealth
        // باعث می‌شد با خاموش‌بودن هشدار سلامت، هشدار ظرفیت هم هرگز نرسد.
        val healthEnabled = settings.notificationsEnabled && settings.notifySystemHealth
        if (s.cpuUsage.isFinite()) {
            latch("cpu", NotificationIds.CPU, context.getString(R.string.mw_cpu), context.getString(R.string.mw_cpu_body, "%.1f".format(s.cpuUsage)), "system_health", s.cpuUsage >= settings.cpuThreshold, healthEnabled)
        }
        val ram = com.mrm.pgmanager.utils.roundedPercent(s.memUsed, s.memTotal)
        latch("ram", NotificationIds.RAM, context.getString(R.string.mw_ram), context.getString(R.string.mw_ram_body, ram), "system_health", ram >= settings.ramThreshold, healthEnabled)
        val disk = com.mrm.pgmanager.utils.roundedPercent(s.diskUsed, s.diskTotal)
        latch("disk", NotificationIds.DISK, context.getString(R.string.mw_disk), context.getString(R.string.mw_disk_body, disk), "system_health", disk >= settings.diskThreshold, healthEnabled)
        latch("capacity", NotificationIds.CAPACITY, context.getString(R.string.mw_capacity), context.getString(R.string.mw_capacity_body, s.onlineUsers, settings.capacityOnlineLimit), "capacity", s.onlineUsers >= settings.capacityOnlineLimit, settings.notificationsEnabled && settings.notifyCapacity)
    }
    suspend fun load(silent: Boolean = false) {
        val token = loadGuard.next()
        if (!silent) loading = true
        error = null
        var expired = false
        runCatching { PanelApi.systemStats(session) }.onSuccess {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!loadGuard.isCurrent(token) || store.read() != session) return
            stats = it; store.saveAlertFlag(session, "panel_offline", false); store.saveAlertCount(session, "panel_offline", 0); offlineAt = null
            PanelCache.put(statsKey, it)
            // نسخهٔ پنل برای دروازهٔ قابلیت‌های 5.5 (همین پاسخ، بدونِ درخواستِ اضافه).
            com.mrm.pgmanager.data.PanelSupport.updateFrom(it)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.saveStatsCache(session, it) }
            refreshDebtors()
            if (System.currentTimeMillis() - lastWidgetUpdateAt > 30_000L) { lastWidgetUpdateAt = System.currentTimeMillis(); runCatching { com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(context) } }
            evaluateHealth(it)
        }.onFailure { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (!loadGuard.isCurrent(token) || store.read() != session) return
            if (PanelApi.isUnauthorized(e)) {
                notifySessionExpired()
                expired = true
            } else if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) {
                stats = null
                offlineAt = null
                PanelCache.invalidate(statsKey)
                store.invalidateStatsCache(session)
                error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            } else {
                // Same panel-offline rules as the worker: the phone
                // itself must have validated internet (otherwise it is
                // not the panel's fault), two consecutive failures are
                // required (one transient failure used to notify
                // instantly here), shared strikes/latch, and a dropped
                // notification unlatches so it retries.
                if (settings.notifyPanelOffline) {
                    val online = com.mrm.pgmanager.utils.NetworkStatus.hasValidatedInternet(context)
                    val strikes = if (online) {
                        store.incrementAlertCount(session, "panel_offline")
                    } else {
                        store.saveAlertCount(session, "panel_offline", 0); 0
                    }
                    if (online && strikes >= 2 && !store.readAlertFlag(session, "panel_offline")) {
                        if (settings.notificationsEnabled) {
                            if (store.claimAlertFlag(session, "panel_offline")) {
                                val delivered = NotificationHelper.post(context, NotificationIds.PANEL_OFFLINE, NotificationHelper.CHANNEL_SYSTEM, context.getString(R.string.mw_unreachable), context.getString(R.string.db_error_stats), kind = "panel_offline", targetSession = session)
                                if (!delivered) store.saveAlertFlag(session, "panel_offline", false)
                            }
                        } else {
                            store.saveAlertFlag(session, "panel_offline", true)
                        }
                    }
                }
                val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e)
                val cache = if (settings.offlineCacheEnabled && com.mrm.pgmanager.data.AdminAccess.can("system", "read") &&
                    com.mrm.pgmanager.utils.ApiErrorMapper.isTransient(kind)) store.readStatsCache(session) else null
                if (cache != null) { stats = cache.first; offlineAt = cache.second; error = null }
                else error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            }
        }
        // D6: با نشست منقضی، سه درخواست بعدی قطعاً ۴۰۱ می‌گیرند؛ ادامه نده.
        if (expired) { if (loadGuard.isCurrent(token)) loading = false; return }
        // D2: از مسیر واحدِ واجد گاردِ تکرار می‌رود.
        fetchTraffic(chartRange)
        // D3: فقط ۴۰۳ (نبودِ مجوز) بخش را پنهان می‌کند؛ خطای گذرای شبکه لیستِ قبلی را نگه می‌دارد.
        runCatching { PanelApi.admins(session) }
            .onSuccess { if (loadGuard.isCurrent(token)) admins = it }
            .onFailure { e ->
                if (loadGuard.isCurrent(token) && com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) admins = emptyList()
            }
        // N6-followup: realtime_stats نیازمند nodes.stats است؛ بدون مجوز درخواست ۴۰۳ نزن.
        // Same node-baseline rules as the worker: only fetched when the
        // node alert is on, a stale node signature re-baselines silently
        // (re-enabling must not fire an old transition), transitions are
        // claimed atomically, and a dropped notification keeps the old
        // baseline entry so it retries.
        if (settings.notifyNodeOffline && com.mrm.pgmanager.data.AdminAccess.can("nodes", "stats")) runCatching { PanelApi.nodeOnlineStates(session) }.onSuccess { states ->
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!loadGuard.isCurrent(token) || store.read() != session) return
            val signature = settings.nodeBaselineSignature()
            val baselineStale = store.readMonitoringSignature(session, "nodes") != signature
            val oldNodes = store.readNodeStates(session)
            val advanced = states.toMutableMap()
            if (settings.notificationsEnabled && !baselineStale && oldNodes.isNotEmpty()) states.forEach { (id, online) ->
                val prev = oldNodes[id] ?: return@forEach
                if (prev == online) return@forEach
                if (!store.claimNodeState(session, id, prev, online)) {
                    advanced.remove(id)
                    return@forEach
                }
                // F3: IDهای هش‌محورِ مشترک با ورکر (NotificationIds) — بدون برخورد باندی روی idهای بزرگ.
                val delivered = if (!online) {
                    NotificationHelper.post(context, NotificationIds.nodeOffline(id), NotificationHelper.CHANNEL_SYSTEM, context.getString(R.string.mw_node_offline), context.getString(R.string.mw_node_offline_body, id), targetTab = NotificationHelper.DEST_STATISTICS, kind = "node_offline", targetSession = session)
                } else {
                    NotificationHelper.post(context, NotificationIds.nodeOnline(id), NotificationHelper.CHANNEL_SYSTEM, context.getString(R.string.mw_node_online), context.getString(R.string.mw_node_online_body, id), targetTab = NotificationHelper.DEST_STATISTICS, targetSession = session)
                }
                if (!delivered) {
                    store.revertNodeState(session, id, online, prev)
                    advanced[id] = prev
                }
            }
            lastNodeStates = advanced
            // write-through روی baseline مشترک تا تیک بعدیِ ورکر گذارِ دیده‌شده را دوباره هشدار ندهد.
            store.mergeNodeStates(session, oldNodes, advanced)
            store.saveMonitoringSignature(session, "nodes", signature)
        }
        if (loadGuard.isCurrent(token)) loading = false
    }
    LaunchedEffect(session, settings.autoRefreshEnabled, settings.refreshIntervalSeconds) {
        // اگر داده تازه است، همین حالا درخواست نمی‌دهیم؛ سوایپ نباید با یک
        // ریکوئستِ همزمان سنگین شود. قبلاً حلقه اول load می‌کرد بعد delay، پس
        // هر بار که این تب ساخته می‌شد یک درخواستِ فوری می‌رفت.
        if (!PanelCache.isFresh(statsKey)) load(silent = stats != null)
        if (settings.autoRefreshEnabled) while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            kotlinx.coroutines.delay(settings.refreshIntervalSeconds.coerceIn(5,3600)*1_000L)
            // فقط وقتی این تب جلوی چشم است؛ به‌عنوانِ همسایهٔ ساخته‌شده در Pager
            // نباید هر چند ثانیه چهار درخواست بفرستد (آمار، نمودار، ادمین‌ها، نودها).
            if (inForeground && pageActive.value) load(silent = true)
        }
    }
    // برگشتن به داشبورد بعد از مدتی: اگر داده کهنه است بی‌صدا تازه‌اش کن.
    var wasInactive by remember { mutableStateOf(false) }
    LaunchedEffect(pageActive.value) {
        if (!pageActive.value) { wasInactive = true; return@LaunchedEffect }
        if (!wasInactive) return@LaunchedEffect
        wasInactive = false
        if (stats != null && !PanelCache.isFresh(statsKey)) load(silent = true)
    }
    // عوض‌شدنِ بازه فقط نمودار را تازه می‌کند، نه کلِ صفحه را. اول کشِ همان بازه
    // نشان داده می‌شود تا نمودار بلافاصله خالی نشود، بعد درخواست تازه از مسیرِ
    // واحدِ واجد گاردِ تکرار (D2/D5).
    LaunchedEffect(chartRange) {
        // فقط دادهٔ همان بازه زیر برچسبش می‌نشیند: کشِ همان بازه یا خالی +
        // نشانگر بارگذاری؛ دادهٔ بازهٔ قبلی هرگز زیر برچسب تازه نمی‌ماند.
        trafficPoints = PanelCache.get<List<TrafficPoint>>(PanelCache.trafficKey(session, chartRange.name))
            ?: emptyList()
        chartError = null
        fetchTraffic(chartRange)
    }

    // D8: اسپینر pull-to-refresh حتی با استثنای پیش‌بینی‌نشده هم باید ریست شود.
    fun refreshManually() {
        if (manualRefreshing) return
        manualRefreshing = true
        scope.launch {
            try {
                load()
            } finally {
                manualRefreshing = false
            }
        }
    }

    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(isRefreshing = manualRefreshing, onRefresh = { refreshManually() }, state = pullState, modifier = Modifier.fillMaxSize(),
        indicator = { DsPullRefreshIndicator(isRefreshing = manualRefreshing, state = pullState, modifier = Modifier.align(Alignment.TopCenter), containerColor = theme.cardSurfaceColor, color = theme.accentIconColor) }) {

        Column(Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid, bottom = DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {

            // ── سربرگِ مشترکِ همهٔ صفحه‌ها
            PGScreenHeader(
        compact = true,
                title = stringResource(R.string.dashboard),
                subtitle = stringResource(R.string.dashboard_subtitle),
                refreshing = manualRefreshing,
                onRefresh = { refreshManually() },
                onOpenSettings = onOpenSettings,
                settingsLabel = settingsLabel,
                refreshLabel = refreshLabel
            )

            // Inline error + offline banner arrive/leave animated
            // (DsBannerSlot); retained values render the exit after
            // the state clears, semantics clear while leaving.
            var retainedError by remember { mutableStateOf(error) }
            SideEffect { if (error != null) retainedError = error }
            DsBannerSlot(visible = error != null && stats != null) {
                Text(
                    retainedError.orEmpty(), color = theme.dangerTextColor,
                    fontSize = DsFont.Caption,
                    modifier = if (error == null) Modifier.clearAndSetSemantics {}
                    else Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            var retainedOfflineAt by remember { mutableStateOf(offlineAt) }
            SideEffect { if (offlineAt != null) retainedOfflineAt = offlineAt }
            DsBannerSlot(visible = offlineAt != null) {
                val cachedAt = retainedOfflineAt ?: 0L
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                    modifier = (if (offlineAt == null) Modifier.clearAndSetSemantics {} else Modifier)
                        .fillMaxWidth().clip(DsRadius.Md).background(theme.accentPrimary.copy(alpha = 0.12f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(alpha = 0.24f)), DsRadius.Md).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md)) {
                    RoundedAppIcon(AppIcon.Warning, tint = theme.accentIconColor, size = 12.dp)
                    Text(
                        stringResource(R.string.offline_state, com.mrm.pgmanager.utils.JalaliCalendar.formatEpochDateTime(cachedAt, com.mrm.pgmanager.utils.rememberIsFa())),
                        color = theme.accentTextColor, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }

            // نسخهٔ پنل قدیمی‌تر از حداقلِ پشتیبانی (PasarGuard 5.5.1): یک بنرِ روشن
            // به‌جای قفل‌کردنِ اپ. قابلیت‌های ۵.۵ (پاک‌سازیِ بی‌فعال‌ها، ترتیبِ نودها)
            // همان‌جا با PanelSupport پنهان می‌شوند؛ کارهای روزمره دست‌نخورده می‌مانند.
            if (com.mrm.pgmanager.data.PanelSupport.isOutdated) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                    modifier = Modifier.fillMaxWidth()
                        .clip(DsRadius.Md)
                        .background(GlassAmber.copy(alpha = 0.12f))
                        .border(BorderStroke(DsBorder.Hairline, GlassAmber.copy(alpha = 0.30f)), DsRadius.Md)
                        .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md)
                ) {
                    RoundedAppIcon(AppIcon.Warning, tint = theme.warningTextColor, size = 13.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(
                                R.string.panel_ver_outdated_title,
                                com.mrm.pgmanager.data.PanelSupport.minSupported
                            ),
                            color = theme.warningTextColor, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        Text(
                            stringResource(
                                R.string.panel_ver_outdated_body,
                                com.mrm.pgmanager.data.PanelSupport.minSupported
                            ),
                            color = theme.mutedColor, fontSize = DsFont.Caption, lineHeight = 13.sp
                        )
                    }
                }
            }

            // Skeleton / error / content crossfade as one body state
            // (banners above stay put; they no longer sit between the
            // skeleton and the content). Content -> error is instant:
            // that path is permission loss clearing the stats, and the
            // cached cards must not fade out over the error.
            val currentStats = stats
            val dashboardBodyState: DashboardBodyState = when {
                currentStats != null -> DashboardBodyState.Content(currentStats)
                loading -> DashboardBodyState.Loading
                error != null -> DashboardBodyState.Error(error)
                else -> DashboardBodyState.None
            }
            val loadingDesc = stringResource(R.string.state_loading)
            DsStateCrossfade(
                state = dashboardBodyState,
                label = "dashboardBody",
                instantWhen = { from, to ->
                    from is DashboardBodyState.Content && to is DashboardBodyState.Error
                },
                contentKey = { it::class }
            ) { bodyState ->
                when (bodyState) {
            // I3: به‌جای اسپینر مرکزی، اسکلتی با همان ریختِ صفحه (دو کارت کاربر،
            // یک کارت تمام‌عرض و دو ردیف حلقه) تا چیدمان قبل از داده پرش نکند.
            DashboardBodyState.Loading -> Column(
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = loadingDesc
                        liveRegion = LiveRegionMode.Polite
                    },
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)) {
                    SkeletonCard(Modifier.weight(1f).height(86.dp))
                    SkeletonCard(Modifier.weight(1f).height(86.dp))
                }
                SkeletonCard(Modifier.fillMaxWidth().height(72.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)) {
                    SkeletonCard(Modifier.weight(1f).height(84.dp))
                    SkeletonCard(Modifier.weight(1f).height(84.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)) {
                    SkeletonCard(Modifier.weight(1f).height(84.dp))
                    SkeletonCard(Modifier.weight(1f).height(84.dp))
                }
                SkeletonCard(Modifier.fillMaxWidth().height(64.dp))
            }
                is DashboardBodyState.Error ->
                    MrmErrorState(onRetry = { scope.launch { load() } }, message = bodyState.message)
                is DashboardBodyState.Content -> Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                    val s = bodyState.stats

                // ── کاربران، بالای صفحه (Above the fold)
                //
                // مهم‌ترین عددِ عملیاتیِ اپ «آنلاین» است؛ قبلاً بلوکِ کاربران
                // بعد از چهار کارتِ سیستمی و Uptime می‌نشست و روی گوشی‌های
                // کوتاه زیر اسکرول می‌ماند. حالا اولین چیزی که زیرِ سربرگ
                // می‌آید همین بلوک است؛ بنرِ آفلاین (هشدار) همچنان مقدم بر
                // همهٔ محتواست. فقط جابه‌جایی است — چیدمانِ داخلیِ کارت‌ها و
                // رنگ‌ها دست‌نخورده می‌مانند.
                // ── Users section — mirrors PG Dashboard Users block
                PGSectionHeader(title = stringResource(R.string.users_section))
                // Users / Active Users 2-col
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)) {
                    Column(Modifier.weight(1f).clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                            RoundedAppIcon(AppIcon.Users, tint = theme.accentIconColor, size = 12.dp); Text(stringResource(R.string.db_total_users), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                        }
                        Text(com.mrm.pgmanager.utils.localizedCount(animatedCount(s.totalUsers), isFa), fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.inkColor)
                    }
                    Row(Modifier.weight(1f).clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs), modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                                RoundedAppIcon(AppIcon.CheckCircle, tint = theme.accentIconColor, size = 12.dp); Text(stringResource(R.string.active_users), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                            Text(com.mrm.pgmanager.utils.localizedCount(animatedCount(s.activeUsers), isFa), fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.inkColor)
                        }
                        // این بَج قبلاً عددِ ثابتِ «93.2%» بود و با دادهٔ واقعی جور
                        // درنمی‌آمد؛ حالا از خودِ آمار حساب می‌شود.
                        PGBadge(percentOf(animatedCount(s.activeUsers), animatedCount(s.totalUsers), isFa))
                    }
                }
                // Online Users full width
                Row(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                            RoundedAppIcon(AppIcon.Wifi, tint = DsSemantic.Success, size = 12.dp); Text(stringResource(R.string.online_users), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                        }
                        Text(com.mrm.pgmanager.utils.localizedCount(animatedCount(s.onlineUsers), isFa), fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.inkColor)
                    }
                    // No percent badge: the breakdown below already
                    // shows the online share on the same screen.
                }

                // ── معیارهای سیستم، حالا با نمودارِ حلقه‌ای
                //
                // قبلاً هر کاشی فقط عدد داشت و «چقدر پر شده» را باید ذهنی حساب
                // می‌کردی؛ حلقه همان نسبت را در یک نگاه می‌دهد و رنگش (سبز/کهربایی/
                // قرمز) خودش هشدار است.
                val memFraction = if (s.memTotal > 0) (s.memUsed.toFloat() / s.memTotal) else 0f
                val diskFraction = if (s.diskTotal > 0) (s.diskUsed.toFloat() / s.diskTotal) else 0f
                val cpuFraction = if (s.cpuUsage.isFinite()) (s.cpuUsage / 100f).coerceIn(0f, 1f) else 0f
                val totalTraffic = s.incomingBandwidth + s.outgoingBandwidth
                // ترافیک صفر: هر دو سهم صفر، نه آپلودِ ۱۰۰٪.
                // User perspective, like the node cards: download is
                // downlink = outgoing, upload is uplink = incoming.
                val (downShare, upShare) = trafficShares(s.outgoingBandwidth, s.incomingBandwidth)
                // Unknown denominators keep percent null instead of a
                // fabricated 0% (the ring centre then shows no number).
                val cpuPercent = if (s.cpuUsage.isFinite()) kotlin.math.round(cpuFraction * 100f).toInt() else null
                val memPercent = if (s.memTotal > 0) kotlin.math.round(memFraction * 100f).toInt() else null
                val diskPercent = if (s.diskTotal > 0) kotlin.math.round(diskFraction * 100f).toInt() else null
                val cpuLabel = stringResource(R.string.cpu_usage)
                val ramLabel = stringResource(R.string.ram_usage)
                val diskLabel = stringResource(R.string.disk_usage)
                val trafficLabel = stringResource(R.string.total_traffic)
                val cpuValue = if (s.cpuCores > 0) stringResource(R.string.cpu_cores_fmt, com.mrm.pgmanager.utils.localizedCount(s.cpuCores, isFa)) else "—"
                val ramValue = if (s.memTotal > 0) formatBytes(animatedBytes(s.memUsed)) else "—"
                val diskValue = if (s.diskTotal > 0) formatBytes(animatedBytes(s.diskUsed)) else "—"
                val trafficValue = formatBytes(animatedBytes(totalTraffic))
                val ramSub = if (s.memTotal > 0) stringResource(R.string.of_total_fmt, com.mrm.pgmanager.utils.formatBytesIsolated(s.memTotal)) + "\n" + stringResource(R.string.free_fmt, com.mrm.pgmanager.utils.formatBytesIsolated((s.memTotal - s.memUsed).coerceAtLeast(0L))) else null
                val diskSub = if (s.diskTotal > 0) stringResource(R.string.of_total_fmt, com.mrm.pgmanager.utils.formatBytesIsolated(s.diskTotal)) + "\n" + stringResource(R.string.free_fmt, com.mrm.pgmanager.utils.formatBytesIsolated((s.diskTotal - s.diskUsed).coerceAtLeast(0L))) else null
                val trafficSub = com.mrm.pgmanager.utils.isolateLtr("↓ ${formatBytes(s.outgoingBandwidth)}") + "\n" + com.mrm.pgmanager.utils.isolateLtr("↑ ${formatBytes(s.incomingBandwidth)}")
                // I2: تپ روی هر کارت حلقه‌ای به تب آمار می‌رود. شرحِ TalkBack
                // هر کارت خودش است (برچسب+مقدار+درصد)؛ شرحِ یکسانِ «آمار را
                // باز کن» روی هر چهار کارت آن‌ها را از هم غیرقابل‌تشخیص می‌کرد.
                val openStatsLabel = stringResource(R.string.db_open_statistics)
                fun statsCardModifier(label: String, value: String, percent: Int?, sub: String? = null): Modifier {
                    val description = listOfNotNull(
                        label,
                        percent?.let { com.mrm.pgmanager.utils.localizedPercent(it.toString(), isFa) },
                        value,
                        sub?.replace("\n", ", "),
                        openStatsLabel
                    ).joinToString(", ")
                    return Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(DsRadius.Lg)
                        .clickable(role = Role.Button, onClickLabel = openStatsLabel, onClick = onOpenStatistics)
                        .semantics { contentDescription = description }
                }

                PGRingStatRow(spacing = DsSpacing.CardGap) {
                    PGRingStatCard(
                        label = cpuLabel,
                        // Percent lives in the ring centre only; the value is
                        // the core count (was the same percent twice).
                        value = cpuValue,
                        icon = AppIcon.Gauge,
                        modifier = statsCardModifier(cpuLabel, cpuValue, cpuPercent),
                        fraction = cpuFraction,
                        percent = cpuPercent
                    )
                    PGRingStatCard(
                        label = ramLabel,
                        value = ramValue,
                        icon = AppIcon.Memory,
                        modifier = statsCardModifier(ramLabel, ramValue, memPercent, ramSub),
                        fraction = memFraction,
                        percent = memPercent,
                        sub = ramSub
                    )
                }
                PGRingStatRow(spacing = DsSpacing.CardGap) {
                    PGRingStatCard(
                        label = diskLabel,
                        value = diskValue,
                        icon = AppIcon.Storage,
                        modifier = statsCardModifier(diskLabel, diskValue, diskPercent, diskSub),
                        fraction = diskFraction,
                        percent = diskPercent,
                        sub = diskSub
                    )
                    // ترافیک سقف ندارد، پس حلقه‌اش «نسبتِ پرشدن» نیست؛ سهمِ دانلود
                    // و آپلود را از کلِ ترافیک نشان می‌دهد — با دو سایه از رنگِ تم.
                    val (downColor, upColor) = accentPair()
                    PGRingStatCard(
                        label = trafficLabel,
                        value = trafficValue,
                        icon = AppIcon.Storage,
                        modifier = statsCardModifier(trafficLabel, trafficValue, null, trafficSub),
                        segments = listOf(
                            RingSegment(downShare, downColor),
                            RingSegment(upShare, upColor)
                        ),
                        ringColor = theme.accentPrimary,
                        centerIcon = AppIcon.Storage,
                        sub = trafficSub
                    )
                }
                // Uptime — full width
                Row(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                    Box(Modifier.size(28.dp).clip(DsRadius.Sm).background(theme.accentPrimary.copy(alpha = 0.12f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(alpha = 0.24f)), DsRadius.Sm), contentAlignment = Alignment.Center) {
                        RoundedAppIcon(AppIcon.Timer, tint = theme.accentIconColor, size = 15.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.uptime), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                        // قبلاً اینجا «3 day, 4 hour» دستی ساخته می‌شد و در حالتِ
                        // فارسی هم انگلیسی می‌ماند؛ حالا از همان مسیرِ ترجمه‌شدهٔ
                        // صفحهٔ آمار رد می‌شود.
                        MrmText(com.mrm.pgmanager.utils.uptimeText(s.uptimeSeconds), fontSize = DsFont.Base, fontWeight = FontWeight.Bold)
                    }
                    // نسخهٔ پنل (از GET /api/system) — قبلاً فقط تهِ تنظیمات دیده می‌شد.
                    if (s.version.isNotBlank()) PGBadge("PasarGuard v${s.version}")
                }

                // ── تفکیکِ کاربران و نمودارِ مصرف
                //
                // این بخش قبلاً عنوانِ «Total Admins» داشت در حالی که هیچ دادهٔ
                // ادمینی درش نبود؛ عنوان با محتوا جور نبود. ادمین‌های واقعی حالا
                // بخشِ جداگانهٔ خودشان را دارند (پایین‌تر).
                Text(stringResource(R.string.db_users_and_usage), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)) {
                    // Left: Users breakdown card
                    Column(Modifier.weight(1f).clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        Text(stringResource(R.string.db_user_status), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                        Text(stringResource(R.string.monitor_users), fontSize = DsFont.Caption, color = theme.mutedColor)
                        // رنگِ نقطه قبلاً با مقایسهٔ متنِ انگلیسیِ برچسب انتخاب می‌شد
                        // و در حالتِ فارسی همهٔ نقطه‌ها بی‌رنگ می‌شدند؛ حالا رنگ
                        // کنارِ خودِ ردیف تعریف شده و به زبان کاری ندارد.
                        listOf(
                            UserBreakdownRow(stringResource(R.string.db_total_users), s.totalUsers, Color.Transparent, false),
                            UserBreakdownRow(stringResource(R.string.active_users), s.activeUsers, DsSemantic.Success, true),
                            UserBreakdownRow(stringResource(R.string.online_users), s.onlineUsers, DsSemantic.Success, true),
                            UserBreakdownRow(stringResource(R.string.expired_users), s.expiredUsers, DsSemantic.Warning, true),
                            UserBreakdownRow(stringResource(R.string.limited_users), s.limitedUsers, DsSemantic.Danger, true),
                            UserBreakdownRow(stringResource(R.string.on_hold_users), s.onHoldUsers, DsSemantic.Violet, true),
                            UserBreakdownRow(stringResource(R.string.disabled_users), s.disabledUsers, DsNeutral.Muted, true),
                        ).forEach { row ->
                            val pct = if (row.showPercent && s.totalUsers > 0)
                                com.mrm.pgmanager.utils.localizedPercent(
                                    String.format(java.util.Locale.US, "%.0f", row.count * 100.0 / s.totalUsers), isFa
                                ) else null
                            Row(Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderSubtle), DsRadius.Sm).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                                    if (row.dot != Color.Transparent) Box(Modifier.size(7.dp).clip(DsRadius.Full).background(com.mrm.pgmanager.ui.designsystem.dsAnimateColor(row.dot, "dashboardStatusDot")))
                                    else RoundedAppIcon(AppIcon.Users, tint = theme.mutedColor, size = 12.dp)
                                    Text(row.label, fontSize = DsFont.Caption, color = theme.inkColor, fontWeight = FontWeight.Medium)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                                    if (pct != null) Text(pct, fontSize = DsFont.Caption, color = theme.mutedColor)
                                    Text(com.mrm.pgmanager.utils.localizedCount(animatedCount(row.count), isFa), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor)
                                }
                            }
                        }
                    }
                    // Right: Usage chart card
                    Column(Modifier.weight(1f).clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column { Text(stringResource(R.string.usage), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.inkColor); Text(stringResource(R.string.monitor_traffic_desc), fontSize = DsFont.Caption, color = theme.mutedColor, lineHeight = 12.sp) }
                        }
                        // انتخابگرِ بازه. قبلاً دو کادرِ «7 days ▾» و «Auto ▾» بود
                        // که هیچ‌کدام کلیک نمی‌شدند — شکلِ منوی پنل کپی شده بود
                        // بدونِ رفتارش. حالا واقعاً نمودار را عوض می‌کند.
                        Box {
                            // I1: بدون شرح، TalkBack فقط «▾» می‌خواند؛ حالا نقش و بازهٔ فعلی اعلام می‌شود.
                            val rangeSelectorDescription = stringResource(R.string.chart_range_selector, stringResource(chartRange.labelRes))
                            Row(
                                Modifier.padding(vertical = 8.dp).clip(DsRadius.Xs).clickable(role = Role.Button) { chartMenuOpen = true }.background(theme.searchBgColor)
                                    .border(BorderStroke(0.5.dp, theme.borderColor), DsRadius.Xs)
                                    .pressScale(0.95f)
                                    .semantics { contentDescription = rangeSelectorDescription }
                                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                            ) {
                                Text(stringResource(chartRange.labelRes), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                                RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 14.dp)
                            }
                            AppDropdownMenu(
                                expanded = chartMenuOpen,
                                onDismissRequest = { chartMenuOpen = false }
                            ) {
                                StatsRange.entries.forEach { r ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(stringResource(r.labelRes), fontSize = DsFont.Body) },
                                        onClick = { chartRange = r; chartMenuOpen = false }
                                    )
                                }
                            }
                        }
                        UsageChart(
                            points = trafficPoints,
                            accent = theme.accentPrimary,
                            themeIsDark = theme.isDark,
                            height = 90.dp,
                            showAxisLabels = false,
                            showScaleLabels = false,
                            valueFormatter = ::formatBytes,
                            // فاز ۵.۴: نمودارِ بی‌داده کاربر را رها نمی‌کند.
                            emptyActionLabel = stringResource(R.string.chart_empty_refresh),
                            onEmptyAction = { scope.launch { load(silent = true) } }
                        )
                        // Chart sub-states arrive/leave animated like
                        // banners; retained values render the exit.
                        DsBannerSlot(visible = chartLoading && trafficPoints.isEmpty()) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clearAndSetSemantics {
                                        contentDescription = loadingDesc
                                        liveRegion = LiveRegionMode.Polite
                                    },
                                horizontalArrangement = Arrangement.Center
                            ) {
                                MrmBusyIndicator(color = theme.accentIconColor, size = 18.dp, strokeWidth = 2.dp)
                            }
                        }
                        var retainedChartError by remember { mutableStateOf(chartError) }
                        SideEffect { if (chartError != null) retainedChartError = chartError }
                        DsBannerSlot(visible = chartError != null) {
                            val message = retainedChartError.orEmpty()
                            Column(
                                verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs),
                                modifier = if (chartError == null) Modifier.clearAndSetSemantics {}
                                else Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            ) {
                                Text(message, fontSize = DsFont.Caption, color = theme.dangerTextColor)
                                Text(
                                    stringResource(R.string.retry),
                                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                                    color = theme.accentTextColor,
                                    modifier = Modifier.clip(DsRadius.Sm)
                                        .clickable(role = Role.Button) { fetchTraffic(chartRange) }
                                        .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)
                                )
                            }
                        }
                        // While a range loads (or failed), no trend/period
                        // text under the new label; once loaded empty,
                        // "No trend yet" is the honest state.
                        val trendVisible = trafficPoints.isNotEmpty() || (!chartLoading && chartError == null)
                        val trendSnapshot = if (trendVisible) {
                            trafficPoints.sumOf { it.totalTraffic } to trafficTrendPercent(trafficPoints)
                        } else null
                        var retainedTrend by remember { mutableStateOf(trendSnapshot) }
                        SideEffect { if (trendSnapshot != null) retainedTrend = trendSnapshot }
                        DsBannerSlot(visible = trendVisible) {
                            val (totalPeriod, trend) = retainedTrend ?: (0L to null)
                            // D1: مقایسهٔ سطل اول/آخر حذف شد (سطل آخر ناقص است و
                            // coerceAtLeast(1) درصد پوچ می‌ساخت)؛ میانگین دو نیمه با
                            // تابع خالصِ تست‌پذیر مقایسه می‌شود.
                            val trendingText = when {
                                trend == null -> stringResource(R.string.no_trend)
                                trend >= 0 -> stringResource(R.string.trending_up, com.mrm.pgmanager.utils.localizedCount(trend, isFa))
                                else -> stringResource(R.string.trending_down, com.mrm.pgmanager.utils.localizedCount(-trend, isFa))
                            }
                            val trendingColor = when {
                                trend == null -> theme.mutedColor
                                trend >= 0 -> theme.successTextColor
                                else -> theme.dangerTextColor
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                                Text(trendingText, fontSize = DsFont.Caption, color = trendingColor, fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.usage_during_period, com.mrm.pgmanager.utils.formatBytesIsolated(totalPeriod)) + "\n" + stringResource(R.string.total_traffic_desc), fontSize = DsFont.Caption, color = theme.mutedColor, lineHeight = 12.sp)
                            }
                        }
                    }
                }

                // ── ادمین‌های واقعیِ پنل
                admins?.takeIf { it.isNotEmpty() }?.let { list ->
                    Text(stringResource(R.string.db_admins), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    Column(
                        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                            .padding(DsSpacing.Mid),
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        Text(stringResource(R.string.db_admins_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
                        list.forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor)
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderSubtle), DsRadius.Sm)
                                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                // وضعیت با متن، نه فقط رنگ آیکون؛ و از پرچم‌های
                                // is_disabled/is_limited، نه فقط status که ممکن
                                // است از پرچم‌ها عقب مانده باشد.
                                val adminStatusText = stringResource(
                                    when {
                                        a.isDisabled -> R.string.ar_status_disabled
                                        a.isLimited -> R.string.ar_status_limited
                                        else -> R.string.ar_status_active
                                    }
                                )
                                RoundedAppIcon(
                                    AppIcon.User,
                                    tint = if (!a.isDisabled && !a.isLimited) {
                                        theme.accentIconColor
                                    } else theme.mutedColor,
                                    size = 13.dp
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        MrmText(a.username, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, isTechnical = true)
                                        if (a.isOwner) PGBadge(stringResource(R.string.db_admin_owner))
                                        PGBadge(
                                            adminStatusText,
                                            color = when {
                                                a.isDisabled -> com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger
                                                a.isLimited -> com.mrm.pgmanager.ui.designsystem.DsSemantic.Warning
                                                else -> com.mrm.pgmanager.ui.designsystem.DsSemantic.Success
                                            }
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.db_admin_users, com.mrm.pgmanager.utils.localizedCount(a.totalUsers, isFa)),
                                        fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1
                                    )
                                }
                                MrmText(
                                    if (a.dataLimit != null) "${formatBytes(a.usedTraffic)}/${formatBytes(a.dataLimit)}"
                                    else formatBytes(a.usedTraffic),
                                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, isTechnical = true
                                )
                            }
                        }
                    }
                }

                // Debtor block
                if (debtorCount > 0) {
                    Text(stringResource(R.string.debtors), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)) {
                        PGStatCard(label = stringResource(R.string.db_debtor_count), value = stringResource(R.string.db_debtor_people, com.mrm.pgmanager.utils.localizedCount(debtorCount, isFa)), icon = AppIcon.Warning, modifier = Modifier.weight(1f), accent = com.mrm.pgmanager.ui.theme.GlassRed)
                        PGStatCard(
                            label = stringResource(R.string.db_debt_total),
                            value = debtorTotals.firstOrNull()?.let { "${formatDebtorAmountFull(it.second)} ${it.first}" } ?: "—",
                            valueSub = debtorTotals.drop(1).joinToString(" · ") { "${formatDebtorAmountFull(it.second)} ${it.first}" }.takeIf { it.isNotEmpty() },
                            icon = AppIcon.Money, modifier = Modifier.weight(1f), accent = com.mrm.pgmanager.ui.theme.GlassRed
                        )
                    }
                }

                // Traffic mini chart separated (optional detailed)
                // keep subtle spacing at bottom for nav bar
                Spacer(Modifier.height(DsSpacing.NavClearance))
                }
                DashboardBodyState.None -> Spacer(Modifier.height(0.dp))
                }
            }
        }
    }
}

private data class UserBreakdownRow(
    val label: String,
    val count: Int,
    val dot: Color,
    val showPercent: Boolean
)

/** درصدِ یک بخش از کل، با یک رقمِ اعشار — «۸۹.۰%». اگر کل صفر باشد، «—». */
private fun percentOf(part: Int, total: Int, isFa: Boolean): String =
    if (total <= 0) "—"
    else com.mrm.pgmanager.utils.localizedPercent(
        String.format(java.util.Locale.US, "%.1f", part * 100.0 / total), isFa
    )

/**
 * درصدِ روندِ مصرف بین دو نیمهٔ سری زمانی (D1).
 *
 * مثبت یعنی نیمهٔ دوم به‌طور میانگین پرمصرف‌تر است. null یعنی روند معناداری
 * وجود ندارد: داده کمتر از ۴ نقطه، یا میانگین نیمهٔ اول صفر (محاسبهٔ درصد بی‌معنا).
 *
 * چرا مقایسهٔ سطل اول/آخر غلط بود: نقاط، مصرفِ هر بازه‌اند (نه تجمعی) و سطلِ آخر
 * معمولاً بازهٔ در حال تجمیع و ناقص است؛ ضمناً با سطل اول صفر، تقسیم بر عددِ
 * اجباریِ ۱ درصدِ نجومی می‌ساخت. میانگین دو نیمه در برابر نویز تک‌سطل مقاوم است.
 */
internal fun trafficTrendPercent(points: List<TrafficPoint>): Int? {
    if (points.size < 4) return null
    // Both edge buckets can be partial (the range starts/ends
    // mid-bucket); with enough points they are excluded, and the two
    // halves are equal-sized so neither average is weighted more.
    val interior = if (points.size >= 6) points.drop(1).dropLast(1) else points.dropLast(1)
    val half = interior.size / 2
    if (half < 1) return null
    val buckets = interior.take(half * 2).map { it.totalTraffic }
    val mid = half
    val olderAvg = buckets.take(mid).average()
    if (olderAvg <= 0.0) return null
    val newerAvg = buckets.drop(mid).average()
    return ((newerAvg - olderAvg) / olderAvg * 100.0).roundToInt()
}

private fun formatDebtorAmountFull(amount: Long): String = when {
    amount == 0L -> "0"
    amount >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.2fB", amount / 1_000_000_000.0).trimEnd('0').trimEnd('.')
    amount >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", amount / 1_000_000.0).trimEnd('0').trimEnd('.')
    amount >= 1000L -> "%,d".format(java.util.Locale.US, amount)
    else -> amount.toString()
}
