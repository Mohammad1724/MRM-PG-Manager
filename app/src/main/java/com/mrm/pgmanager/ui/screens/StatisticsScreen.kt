package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.components.PGProgressBar
import com.mrm.pgmanager.ui.designsystem.animatedFloatValue
import com.mrm.pgmanager.ui.designsystem.animatedBytes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mrm.pgmanager.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.NodeWriteUnconfirmedException
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.model.CountMetric
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.NodeUsage
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.StatsRange
import com.mrm.pgmanager.data.model.SystemStats
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.spinWhile
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsPullRefreshIndicator
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.formatBytes
import com.mrm.pgmanager.utils.ApiErrorMapper
import com.mrm.pgmanager.utils.PanelVersion
import com.mrm.pgmanager.utils.formatPercent
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Statistics system-card state for the shared crossfade; the sections
 * below it do not depend on /api/system and stay outside. Content
 * carries the stats snapshot, keyed by kind only so refreshes update
 * in place without replaying a crossfade.
 */
private sealed interface StatisticsBodyState {
    data object Loading : StatisticsBodyState
    data class Error(val message: String?) : StatisticsBodyState
    data class Content(val stats: SystemStats) : StatisticsBodyState
    data object None : StatisticsBodyState
}

/** Traffic/count chart area state; points snapshot in Content, kind-keyed. */
private sealed interface StatsChartState {
    data object Loading : StatsChartState
    data class Error(val message: String) : StatsChartState
    data class Content(val points: List<TrafficPoint>, val error: String?) : StatsChartState
}

/** Node-usage card state; usage snapshot in Content, kind-keyed. */
private sealed interface NodeUsageState {
    data object Hidden : NodeUsageState
    data object Loading : NodeUsageState
    data class Error(val message: String) : NodeUsageState
    data class Content(val usage: List<NodeUsage>, val error: String?) : NodeUsageState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    session: Session,
    settings: MonitoringSettings = MonitoringSettings(),
    onSessionExpired: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenNodeLogs: (Int) -> Unit = {}
) {
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    var sessionExpiredNotified by remember(session) { mutableStateOf(false) }
    fun notifySessionExpired() {
        if (!sessionExpiredNotified) { sessionExpiredNotified = true; onSessionExpired() }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val settingsLabel = stringResource(R.string.app_settings)
    val refreshLabel = stringResource(R.string.refresh)
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()
    // مثلِ داشبورد: صفحه با آخرین دادهٔ حافظه ساخته می‌شود تا سوایپ خالی نباشد.
    // فیلترهای واقعی (قبلاً رشتهٔ ثابت و بی‌اثر بودند)
    // Filters and scroll survive tab switches (pager disposes the page):
    // retained in SessionMemory like the users screen state.
    val retainedStats = androidx.lifecycle.viewmodel.compose.viewModel<SessionMemory>()
        .bucket("statistics")
    var selectedNode by retainedStats.retain("selectedNode") { mutableStateOf<PanelNode?>(null) }
    var nodeMenuOpen by remember { mutableStateOf(false) }
    var trafficRange by retainedStats.retain("trafficRange") { mutableStateOf(StatsRange.LAST_24H) }
    var countRange by retainedStats.retain("countRange") { mutableStateOf(StatsRange.LAST_24H) }
    var countMetric by retainedStats.retain("countMetric") { mutableStateOf(CountMetric.ONLINE) }
    val statsScrollState = retainedStats.retain("scroll") {
        androidx.compose.foundation.ScrollState(0)
    }
    var metricMenuOpen by remember { mutableStateOf(false) }
    val statsKey = PanelCache.statsKey(session)
    val trafficKey = PanelCache.statsTrafficQueryKey(session, trafficRange.name, selectedNode?.id)
    val countKey = PanelCache.statsCountQueryKey(session, countRange.name, countMetric.name)
    val nodesKey = PanelCache.nodesKey(session)
    var stats by remember(session) { mutableStateOf(PanelCache.get<SystemStats>(statsKey)) }
    var trafficPoints by remember(session, trafficKey) {
        mutableStateOf(PanelCache.get<List<TrafficPoint>>(trafficKey) ?: emptyList())
    }
    var countResult by remember(session, countKey) {
        mutableStateOf(PanelCache.get<com.mrm.pgmanager.data.model.UserCountMetricResult>(countKey))
    }
    var nodes by remember(session) {
        mutableStateOf(PanelCache.get<List<PanelNode>>(nodesKey) ?: emptyList())
    }
    // ترافیکِ گزارش‌شده توسطِ خودِ نودها (`/api/node/usage`) — null یعنی هنوز نیامده یا نقش اجازه ندارد.
    val nodeUsageKey = PanelCache.statsNodeUsageQueryKey(session, trafficRange.name, selectedNode?.id)
    var nodeUsage by remember(session, nodeUsageKey) { mutableStateOf(PanelCache.get<List<NodeUsage>>(nodeUsageKey)) }
    val canNodeStats = AdminAccess.canFor(session, "nodes", "stats")
    // آمارِ زندهٔ نودها. تا امروز فقط برای اعلانِ «نود آفلاین شد» گرفته می‌شد و
    // هیچ‌جا روی صفحه دیده نمی‌شد.
    var nodeStats by remember(session) { mutableStateOf<Map<Int, com.mrm.pgmanager.data.model.NodeRealtime>>(emptyMap()) }
    // اولین پاسخِ realtime هنوز نیامده: تا آن موقع به‌جای برچسبِ خطا، اسپینر خنثی.
    var nodeStatsLoaded by remember(session) { mutableStateOf(false) }
    // شکستِ خودِ درخواست realtime جدا از «نود در پاسخ نبود» است؛ وگرنه هر
    // نودی (حتی غیرفعال) «آمار زنده ندارد» می‌گرفت.
    var nodeStatsError by remember(session) { mutableStateOf<String?>(null) }
    // تازگیِ دادهٔ روی صفحه: از سنِ کشِ اولیه یا آخرین واکشیِ موفقِ سیستم.
    var lastUpdatedAt by remember(session) {
        val oldestAge = listOf(statsKey, trafficKey, countKey, nodesKey)
            .mapNotNull { PanelCache.ageMs(it) }.maxOrNull()
        mutableStateOf(oldestAge?.let { System.currentTimeMillis() - it })
    }
    // خطای واکشی فهرست نودها (جدا از خطای system stats) تا خطای گذرا «نودی وجود ندارد» نگوییم.
    var nodesError by remember(session) { mutableStateOf<String?>(null) }
    var reconnecting by remember { mutableStateOf<Int?>(null) }
    // ترتیبِ نودها (PasarGuard v5.5: `PUT /api/nodes/order`).
    var orderDialogOpen by remember { mutableStateOf(false) }
    var loading by remember(session) { mutableStateOf(PanelCache.get<SystemStats>(statsKey) == null) }
    // خطای بارگذاریِ اولیه — قبلاً کاملاً بلعیده می‌شد و صفحهٔ خالی بی‌توضیح می‌ماند.
    var loadError by remember(session) { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    // وضعیتِ هر بخش جدا: تغییر فیلتر نباید صفر/خالیِ گمراه‌کننده نشان دهد و
    // خطای یک بخش نباید بقیه را پنهان کند.
    var trafficLoading by remember(session) { mutableStateOf(false) }
    var trafficError by remember(session, trafficKey) { mutableStateOf<String?>(null) }
    var countLoading by remember(session) { mutableStateOf(false) }
    var countError by remember(session, countKey) { mutableStateOf<String?>(null) }
    var nodeUsageLoading by remember(session) { mutableStateOf(false) }
    var nodeUsageError by remember(session, nodeUsageKey) { mutableStateOf<String?>(null) }

    var outboundState by remember(session, trafficRange, selectedNode?.id, canNodeStats) {
        mutableStateOf<OutboundLoadState>(OutboundLoadState.Loading)
    }
    var outboundRequest by remember(session) { mutableStateOf(0L) }

    suspend fun loadOutbound() {
        if (!AdminAccess.canFor(session, "nodes", "stats")) return
        val request = ++outboundRequest
        if (PanelVersion.isAtLeast(stats?.version, "5.6.0") == false) {
            outboundState = OutboundLoadState.Unsupported
            return
        }
        runCatching { PanelApi.outboundUsage(session, trafficRange, selectedNode?.id) }
            .onSuccess {
                currentCoroutineContext().ensureActive()
                if (request == outboundRequest && AdminAccess.canFor(session, "nodes", "stats")) {
                    outboundState = OutboundLoadState.Ready(it)
                }
            }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                currentCoroutineContext().ensureActive()
                if (PanelApi.isUnauthorized(it)) { notifySessionExpired(); return@onFailure }
                if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it) ==
                    com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) {
                    // Permission revoked mid-session: drop cached node
                    // usage too, not just this card.
                    PanelCache.invalidatePrefix(PanelCache.statsNodeUsageKey(session))
                    nodeUsage = null; nodeStats = emptyMap(); nodeStatsLoaded = false
                }
                if (request == outboundRequest && AdminAccess.canFor(session, "nodes", "stats")) {
                    outboundState = if (ApiErrorMapper.httpCodeOf(it) == 404) OutboundLoadState.Unsupported
                    else OutboundLoadState.Failed(ApiErrorMapper.friendly(context, it))
                }
            }
    }

    LaunchedEffect(session, trafficRange, selectedNode?.id, canNodeStats) {
        outboundRequest++
        loadOutbound()
    }

    var loadRequest by remember(session) { mutableStateOf(0L) }
    var resourceError by remember(session, trafficKey, countKey) { mutableStateOf<String?>(null) }
    suspend fun load(silent: Boolean = false) {
        val request = ++loadRequest
        val requestedTraffic = trafficRange
        val requestedNode = selectedNode?.id
        val requestedCount = countRange
        val requestedMetric = countMetric
        val requestedTrafficKey = trafficKey
        val requestedCountKey = countKey
        val requestedUsageKey = nodeUsageKey
        fun isCurrent() = request == loadRequest && requestedTraffic == trafficRange &&
            requestedNode == selectedNode?.id && requestedCount == countRange && requestedMetric == countMetric
        var expired = false
        var sectionFailures = 0
        suspend fun <T> receive(
            call: suspend () -> T,
            onError: (String) -> Unit = { resourceError = it },
            onForbidden: () -> Unit = {},
            accept: (T) -> Unit
        ) {
            if (expired) return
            try {
                val result = call()
                currentCoroutineContext().ensureActive()
                if (isCurrent()) accept(result) else sectionFailures++
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                // نشستِ مرده: کاربر روی صفحهٔ بی‌جان نماند؛ مثل داشبورد به
                // ورود دوباره برگردد و بقیهٔ درخواست‌ها هم قطع شوند.
                if (PanelApi.isUnauthorized(e)) { expired = true; sectionFailures++; notifySessionExpired(); return }
                sectionFailures++
                if (isCurrent()) {
                    // 403 = permission revoked: cached data for that
                    // resource must go, not linger under an error banner.
                    if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) ==
                        com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) onForbidden()
                    onError(ApiErrorMapper.friendly(context, e))
                }
            }
        }
        if (!silent) loading = true
        resourceError = null
        trafficLoading = true; trafficError = null
        countLoading = true; countError = null
        if (canNodeStats) { nodeUsageLoading = true; nodeUsageError = null }
        try {
            // Sections load in parallel: sequentially awaiting six
            // requests made the page as slow as their sum. Each section
            // still fails independently; state writes stay on Main.
            kotlinx.coroutines.coroutineScope {
                launch {
                    receive({ PanelApi.systemStats(session) }, onError = { loadError = it },
                        onForbidden = { stats = null; PanelCache.invalidate(statsKey) }) {
                        stats = it; loadError = null; PanelCache.put(statsKey, it)
                        com.mrm.pgmanager.data.PanelSupport.updateFrom(it)
                    }
                }
                launch {
                    receive({ PanelApi.trafficUsage(session, requestedTraffic, requestedNode) },
                        onError = { trafficError = it },
                        onForbidden = {
                            trafficPoints = emptyList()
                            PanelCache.invalidatePrefix(PanelCache.statsTrafficKey(session))
                        }) {
                        trafficPoints = it; PanelCache.put(requestedTrafficKey, it)
                    }
                }
                launch {
                    receive({ PanelApi.userCountMetric(session, requestedMetric, requestedCount) },
                        onError = { countError = it },
                        onForbidden = {
                            countResult = null
                            PanelCache.invalidatePrefix(PanelCache.statsCountKey(session))
                        }) {
                        countResult = it; PanelCache.put(requestedCountKey, it)
                    }
                }
                launch {
                    try {
                        if (!expired) {
                            val fresh = PanelApi.nodesStrict(session)
                            currentCoroutineContext().ensureActive()
                            if (isCurrent()) {
                                nodes = fresh; nodesError = null; PanelCache.put(nodesKey, fresh)
                            } else sectionFailures++
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) {
                        sectionFailures++
                        if (PanelApi.isUnauthorized(e)) { expired = true; notifySessionExpired() }
                        else if (isCurrent()) {
                            if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) ==
                                com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) {
                                nodes = emptyList(); selectedNode = null
                                PanelCache.invalidate(nodesKey)
                            }
                            nodesError = ApiErrorMapper.friendly(context, e)
                        }
                    }
                }
                if (canNodeStats) {
                    launch {
                        receive({ PanelApi.nodeRealtimeStats(session) },
                            onError = { nodeStatsError = it },
                            onForbidden = {
                                nodeStats = emptyMap(); nodeStatsLoaded = false
                                PanelCache.invalidatePrefix(PanelCache.statsNodeUsageKey(session))
                            }) {
                            nodeStats = it; nodeStatsError = null; nodeStatsLoaded = true
                        }
                    }
                    launch {
                        receive({ PanelApi.nodeUsage(session, requestedTraffic, requestedNode) },
                            onError = { nodeUsageError = it },
                            onForbidden = {
                                nodeUsage = null
                                PanelCache.invalidatePrefix(PanelCache.statsNodeUsageKey(session))
                            }) {
                            nodeUsage = it; PanelCache.put(requestedUsageKey, it)
                        }
                    }
                }
            }
            // The freshness label covers the whole page: it only moves
            // when every section refreshed, never while stale sections
            // sit under a fresh timestamp.
            if (sectionFailures == 0 && isCurrent()) {
                lastUpdatedAt = System.currentTimeMillis()
            }
        } finally {
            if (request == loadRequest) {
                loading = false; trafficLoading = false; countLoading = false; nodeUsageLoading = false
            }
        }
    }
    // تازه‌بودنِ آمارِ داشبورد جایِ وجود و تازگیِ منابعِ مستقلِ این صفحه را نمی‌گیرد.
    LaunchedEffect(session, trafficKey, countKey, canNodeStats) {
        val keys = listOf(statsKey, trafficKey, countKey, nodesKey) +
            if (canNodeStats) listOf(nodeUsageKey) else emptyList()
        if (keys.any { !PanelCache.isFresh(it) } || (canNodeStats && !nodeStatsLoaded)) load(silent = stats != null)
        else { trafficLoading = false; countLoading = false; nodeUsageLoading = false }
    }
    // لغوِ مجوزِ nodes.stats در میانهٔ نشست: آمارِ زنده و ترافیکِ نودِ
    // کش‌شده نباید روی صفحه بماند.
    LaunchedEffect(canNodeStats) {
        if (!canNodeStats) {
            nodeStats = emptyMap(); nodeStatsLoaded = false; nodeStatsError = null
            nodeUsage = null
            PanelCache.invalidatePrefix(PanelCache.statsNodeUsageKey(session))
        }
    }
    // نودِ حذف‌شده انتخاب را به «همه» برمی‌گرداند و نامِ تازه جای برچسبِ
    // قدیمی می‌نشیند.
    LaunchedEffect(nodes) {
        val repaired = repairSelectedNode(selectedNode, nodes)
        if (repaired != selectedNode) selectedNode = repaired
    }
    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try { load(true); loadOutbound() } finally { refreshing = false }
        }
    }
    // آمار هم مثل داشبورد با همان تنظیمِ به‌روزرسانیِ خودکار تازه می‌شود؛
    // قبلاً صفحه تا وقتی باز بود دادهٔ لحظهٔ ورود را «زنده» نشان می‌داد.
    val pageActive = rememberUpdatedState(com.mrm.pgmanager.ui.components.LocalPageActive.current)
    var inForeground by remember { mutableStateOf(true) }
    val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            inForeground = event == androidx.lifecycle.Lifecycle.Event.ON_RESUME
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(session, settings.autoRefreshEnabled, settings.refreshIntervalSeconds) {
        if (settings.autoRefreshEnabled) while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            kotlinx.coroutines.delay(settings.refreshIntervalSeconds.coerceIn(5, 3600) * 1_000L)
            if (inForeground && pageActive.value && !refreshing) {
                load(silent = true); loadOutbound()
            }
        }
    }
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refresh() }, state = pullState,
        indicator = { DsPullRefreshIndicator(isRefreshing = refreshing, state = pullState, modifier = Modifier.align(Alignment.TopCenter), containerColor = theme.cardSurfaceColor, color = theme.accentTextColor) }) {

        Column(Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding().verticalScroll(statsScrollState).padding(start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid, bottom = DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {

            PGScreenHeader(
        compact = true,
                title = stringResource(R.string.statistics),
                subtitle = stringResource(R.string.statistics_subtitle),
                refreshing = refreshing,
                onRefresh = { refresh() },
                onOpenSettings = onOpenSettings,
                settingsLabel = settingsLabel,
                refreshLabel = refreshLabel
            )

            // Freshness is explicit: cached/auto-refresh-off data must not
            // read as live.
            lastUpdatedAt?.let { updatedAt ->
                Text(
                    stringResource(
                        R.string.wg_updated,
                        com.mrm.pgmanager.utils.localizedDigits(
                            java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                                .format(java.util.Date(updatedAt)), isFa
                        )
                    ),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
            }
            AnimatedInfraBanner(text = resourceError, success = false) { resourceError = null }
            AnimatedInfraBanner(text = if (stats != null) loadError else null, success = false) { loadError = null }

            // ── Nodes selector
            Column(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Xs), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.nodes), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor); Text(stringResource(R.string.nodes_desc), fontSize = DsFont.Caption, color = theme.mutedColor) }
                    Box(Modifier.weight(1f, fill = false)) {
                        PGDropdown(value = selectedNode?.name ?: stringResource(R.string.all_nodes), onClick = { nodeMenuOpen = true })
                        AppDropdownMenu(expanded = nodeMenuOpen, onDismissRequest = { nodeMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.all_nodes)) },
                                onClick = { selectedNode = null; nodeMenuOpen = false }
                            )
                            nodes.forEach { n ->
                                DropdownMenuItem(text = { Text(n.name) }, onClick = { selectedNode = n; nodeMenuOpen = false })
                            }
                        }
                    }
                }
                // Without nodes.stats the filter only scopes traffic usage;
                // live/node/outbound stats are absent, and the selector
                // must say so instead of implying detailed node stats.
                if (!canNodeStats) {
                    Text(
                        stringResource(R.string.st_node_filter_no_stats),
                        fontSize = DsFont.Caption, color = theme.mutedColor, lineHeight = 13.sp
                    )
                }
            }

            // Skeleton / error / system card crossfade as one state.
            // Content -> error is instant (permission loss clearing
            // the stats must not fade cached cards over the error).
            val currentStats = stats
            val statisticsBodyState: StatisticsBodyState = when {
                currentStats != null -> StatisticsBodyState.Content(currentStats)
                loading -> StatisticsBodyState.Loading
                loadError != null -> StatisticsBodyState.Error(loadError)
                else -> StatisticsBodyState.None
            }
            val loadingDesc = stringResource(R.string.state_loading)
            DsStateCrossfade(
                state = statisticsBodyState,
                label = "statisticsBody",
                instantWhen = { from, to ->
                    from is StatisticsBodyState.Content && to is StatisticsBodyState.Error
                },
                contentKey = { it::class }
            ) { bodyState ->
                when (bodyState) {
                StatisticsBodyState.Loading -> Column(
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = loadingDesc
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    },
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                ) {
                // اسکلت هم‌شکلِ کارت‌های واقعی (همان مؤلفه‌ی صفحه‌ی کاربران/داشبورد) تا
                // جای فرم‌ها رزرو شود و پرشِ چیدمان هنگام رسیدن داده رخ ندهد.
                    SkeletonCard()
                    SkeletonCard()
                    SkeletonCard()
                }
                is StatisticsBodyState.Error ->
                    MrmErrorState(onRetry = { scope.launch { load() } }, message = bodyState.message)

                is StatisticsBodyState.Content -> Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                    val s = bodyState.stats

                // نسبت‌های سیستم — یک‌بار حساب می‌شوند و به حلقه‌ها می‌روند.
                val memFraction = if (s.memTotal > 0) (s.memUsed.toFloat() / s.memTotal) else 0f
                val diskFraction = if (s.diskTotal > 0) (s.diskUsed.toFloat() / s.diskTotal) else 0f
                val cpuFraction = if (s.cpuUsage.isFinite()) (s.cpuUsage / 100f).coerceIn(0f, 1f) else 0f
                val totalTraffic = s.incomingBandwidth + s.outgoingBandwidth
                // ترافیک صفر: هر دو سهم صفر (نه آپلودِ ۱۰۰٪) — حلقه فقط شیار پس‌زمینه را نشان می‌دهد.
                // User perspective like node downlink/uplink: download =
                // outgoing, upload = incoming (was reversed vs node cards).
                val (downShare, upShare) = trafficShares(s.outgoingBandwidth, s.incomingBandwidth)
                val (downColor, upColor) = accentPair()

                // ── System
                Column(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                        RoundedAppIcon(AppIcon.Gauge, tint = theme.accentIconColor, size = 14.dp); Text(stringResource(R.string.system), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.st_global_scope), fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                    PGRingStatRow(spacing = DsSpacing.Md) {
                        PGRingStatCard(
                            label = stringResource(R.string.cpu_usage),
                            // Percent lives in the ring centre only; the value is
                            // the core count (was the same percent twice).
                            value = if (s.cpuCores > 0) stringResource(R.string.cpu_cores_fmt, com.mrm.pgmanager.utils.localizedCount(s.cpuCores, isFa)) else "—",
                            icon = AppIcon.Gauge,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            fraction = cpuFraction,
                            percent = if (s.cpuUsage.isFinite()) kotlin.math.round(cpuFraction * 100f).toInt() else null
                        )
                        PGRingStatCard(
                            label = stringResource(R.string.ram_usage),
                            value = if (s.memTotal > 0) formatBytes(animatedBytes(s.memUsed)) else "—",
                            icon = AppIcon.Memory,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            fraction = memFraction,
                            percent = if (s.memTotal > 0) kotlin.math.round(memFraction * 100f).toInt() else null,
                            sub = if (s.memTotal > 0) stringResource(R.string.of_total_fmt, com.mrm.pgmanager.utils.formatBytesIsolated(s.memTotal)) + "\n" + stringResource(R.string.free_fmt, com.mrm.pgmanager.utils.formatBytesIsolated((s.memTotal - s.memUsed).coerceAtLeast(0L))) else null
                        )
                    }
                    PGRingStatRow(spacing = DsSpacing.Md) {
                        PGRingStatCard(
                            label = stringResource(R.string.disk_usage),
                            value = if (s.diskTotal > 0) formatBytes(animatedBytes(s.diskUsed)) else "—",
                            icon = AppIcon.Storage,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            fraction = diskFraction,
                            percent = if (s.diskTotal > 0) kotlin.math.round(diskFraction * 100f).toInt() else null,
                            sub = if (s.diskTotal > 0) stringResource(R.string.of_total_fmt, com.mrm.pgmanager.utils.formatBytesIsolated(s.diskTotal)) + "\n" + stringResource(R.string.free_fmt, com.mrm.pgmanager.utils.formatBytesIsolated((s.diskTotal - s.diskUsed).coerceAtLeast(0L))) else null
                        )
                        // حلقهٔ ترافیک سقف ندارد؛ سهمِ دانلود/آپلود را با دو سایه از
                        // رنگِ تم نشان می‌دهد.
                        PGRingStatCard(
                            label = stringResource(R.string.total_traffic),
                            value = formatBytes(animatedBytes(totalTraffic)),
                            icon = AppIcon.Storage,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            segments = listOf(
                                RingSegment(downShare, downColor),
                                RingSegment(upShare, upColor)
                            ),
                            ringColor = theme.accentPrimary,
                            centerIcon = AppIcon.Storage,
                            sub = com.mrm.pgmanager.utils.isolateLtr("↓ ${formatBytes(s.outgoingBandwidth)}") + "\n" + com.mrm.pgmanager.utils.isolateLtr("↑ ${formatBytes(s.incomingBandwidth)}")
                        )
                    }
                    // دانلود/آپلود — حلقه سهمِ هرکدام از کلِ ترافیک را می‌گوید.
                    PGRingStatRow(spacing = DsSpacing.Md) {
                        PGRingStatCard(
                            label = stringResource(R.string.download),
                            value = formatBytes(animatedBytes(s.outgoingBandwidth)),
                            icon = AppIcon.Download,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            fraction = downShare,
                            percent = if (totalTraffic > 0) kotlin.math.round(downShare * 100f).toInt() else null,
                            ringColor = downColor,
                            minHeight = 76.dp,
                            ringSize = 44.dp
                        )
                        PGRingStatCard(
                            label = stringResource(R.string.upload),
                            value = formatBytes(animatedBytes(s.incomingBandwidth)),
                            icon = AppIcon.Upload,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            fraction = upShare,
                            percent = if (totalTraffic > 0) kotlin.math.round(upShare * 100f).toInt() else null,
                            ringColor = upColor,
                            minHeight = 76.dp,
                            ringSize = 44.dp
                        )
                    }
                    Row(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderSubtle), DsRadius.Md).padding(DsSpacing.Mid), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        Box(Modifier.size(22.dp).clip(DsRadius.Sm).background(theme.accentPrimary.copy(alpha = 0.12f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(alpha = 0.24f)), DsRadius.Sm), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Timer, tint = theme.accentIconColor, size = 12.dp) }
                        Column { Text(stringResource(R.string.uptime), fontSize = DsFont.Caption, color = theme.mutedColor); MrmText(com.mrm.pgmanager.utils.uptimeText(s.uptimeSeconds), fontSize = DsFont.Body, fontWeight = FontWeight.Bold) }
                    }
                }
                }
                StatisticsBodyState.None -> Spacer(Modifier.height(0.dp))
                }
            }
            // بخش‌های زیر به /api/system وابسته نیستند؛ خطای آن نباید آمارِ
            // سالمِ ترافیک/تعداد/نودها را پنهان کند.
            if (stats != null || !loading) {
                // ── سلامتِ نودها
                //
                // انتخابگرِ نود از قبل بود ولی هیچ‌جا معلوم نمی‌شد نودی که انتخاب
                // کرده‌ای اصلاً بالا هست یا نه. حالا وضعیت، مصرفِ لحظه‌ای و سرعتِ
                // هر نود دیده می‌شود و اگر خطا داشته باشد می‌شود دوباره وصلش کرد.
                Column(
                    Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                        .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                        .padding(DsSpacing.Card),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoundedAppIcon(AppIcon.Storage, tint = theme.accentIconColor, size = 14.dp)
                        Text(
                            stringResource(R.string.st_nodes_health), fontSize = DsFont.Body,
                            fontWeight = FontWeight.SemiBold, color = theme.inkColor,
                            modifier = Modifier.weight(1f)
                        )
                        Text(stringResource(R.string.all_nodes), fontSize = DsFont.Caption, color = theme.mutedColor)
                        // ترتیبِ نودها: قابلیتِ PasarGuard v5.5 و نیازمندِ مجوزِ nodes.update.
                        if (nodes.size >= 2 && AdminAccess.can("nodes", "update") &&
                            com.mrm.pgmanager.data.PanelSupport.supportsNodeOrder
                        ) {
                            com.mrm.pgmanager.ui.dialogs.NodeOrderEntry(onClick = { orderDialogOpen = true })
                        }
                    }
                    if (orderDialogOpen) {
                        com.mrm.pgmanager.ui.dialogs.NodeOrderDialog(
                            nodes = nodes,
                            onDismiss = { orderDialogOpen = false },
                            onSave = { ordered ->
                                orderDialogOpen = false
                                scope.launch {
                                    runCatching { PanelApi.reorderNodes(session, ordered) }
                                        .onSuccess {
                                            com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.st_node_order_saved))
                                            load(true)
                                        }
                                        .onFailure {
                                            if (PanelApi.isUnauthorized(it)) { notifySessionExpired(); return@onFailure }
                                            com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                                                com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it),
                                                detail = com.mrm.pgmanager.utils.ApiErrorMapper.technical(it)
                                            )
                                        }
                                }
                            }
                        )
                    }
                    // N7: فهرست خالیِ خطازده با «نودی وجود ندارد» فرق دارد.
                    var retainedNodesEmpty by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
                    val nodesEmptyText = if (nodes.isEmpty()) {
                        (nodesError ?: stringResource(R.string.st_node_none)) to (nodesError != null)
                    } else null
                    SideEffect { if (nodesEmptyText != null) retainedNodesEmpty = nodesEmptyText }
                    DsBannerSlot(visible = nodes.isEmpty()) {
                        val (emptyText, emptyIsError) = retainedNodesEmpty ?: ("" to false)
                        Text(
                            emptyText,
                            fontSize = DsFont.Caption,
                            color = if (emptyIsError) theme.dangerTextColor else theme.mutedColor,
                            modifier = if (nodes.isEmpty()) {
                                Modifier.semantics {
                                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                }
                            } else Modifier.clearAndSetSemantics {}
                        )
                    }
                    // A failed realtime request is one error with retry —
                    // not every node labelled unreachable.
                    if (canNodeStats && nodeStatsError != null) {
                        SectionErrorRow(nodeStatsError!!) { scope.launch { load(silent = true) } }
                    }
                    val nodeActionSurface = theme.cardSurfaceColor
                    val nodeActionText = Color(WcagContrast.forTextOn(theme.accentPrimary.toArgb(), nodeActionSurface.toArgb()))
                    nodes.forEach { n ->
                        val live = nodeStats[n.id]
                        val statusColor = when (n.status) {
                            "connected" -> DsSemantic.Success
                            "connecting" -> theme.accentPrimary
                            "error" -> DsSemantic.Danger
                            "limited" -> DsSemantic.Warning
                            else -> theme.mutedColor
                        }
                        val statusText = when (n.status) {
                            "connected" -> stringResource(R.string.st_node_connected)
                            "connecting" -> stringResource(R.string.st_node_connecting)
                            "error" -> stringResource(R.string.st_node_error)
                            "limited" -> stringResource(R.string.st_node_limited)
                            "disabled" -> stringResource(R.string.st_node_disabled)
                            else -> n.status
                        }
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor)
                                .border(BorderStroke(DsBorder.Hairline, theme.borderSubtle), DsRadius.Sm)
                                .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Xs),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                Box(Modifier.size(7.dp).clip(DsRadius.Full).background(dsAnimateColor(statusColor, "nodeStatusDot")))
                                MrmText(n.name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                                Text(statusText, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = Color(WcagContrast.forTextOn(statusColor.toArgb(), theme.searchBgColor.toArgb())), maxLines = 1)
                                // N1: پنل برای reconnect مجوز nodes.reconnect می‌خواهد؛ دکمه فقط برای نقشِ مجاز.
                                val canReconnect = AdminAccess.can("nodes", "reconnect")
                                if ((n.status == "error" || n.status == "connecting") && canReconnect) {
                                    Box(
                                        // گیت busy: تا وقتی یک reconnect در جریان است،
                                        // هیچ دکمهٔ reconnect دیگری (همین گره یا گرهٔ
                                        // دیگر) دوباره شلیک نمی‌شود.
                                        Modifier.heightIn(min = 48.dp).clip(DsRadius.Sm)
                                            .clickable(enabled = reconnecting == null, role = Role.Button) {
                                                if (reconnecting != null) return@clickable
                                                reconnecting = n.id
                                                scope.launch {
                                                    // خطا خاموش نمی‌ماند: پیام انسانی + reload فقط در موفقیت.
                                                    runCatching { PanelApi.reconnectNode(session, n.id) }
                                                        .onSuccess { load(true) }
                                                        .onFailure {
                                                            if (it is kotlinx.coroutines.CancellationException) throw it
                                                            if (PanelApi.isUnauthorized(it)) { notifySessionExpired(); return@onFailure }
                                                            if (it is NodeWriteUnconfirmedException) PanelCache.invalidate(nodesKey)
                                                            com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                                                                if (it is NodeWriteUnconfirmedException) context.getString(R.string.node_action_unconfirmed)
                                                                else com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it),
                                                                detail = com.mrm.pgmanager.utils.ApiErrorMapper.technical(it)
                                                            )
                                                        }
                                                    reconnecting = null
                                                }
                                            }
                                            .pressScale(0.94f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        StatsNodeActionLabel(
                                            surface = nodeActionSurface, border = theme.borderColor,
                                            label = stringResource(if (reconnecting == n.id) R.string.st_node_reconnecting else R.string.st_node_reconnect),
                                            color = nodeActionText
                                        )
                                    }
                                }
                                // لاگِ زنده فقط از نودِ متصل معنا دارد (پنل هم در
                                // انتخاب‌گرِ لاگش بقیه را نمی‌گذارد).
                                if (n.isConnected && AdminAccess.can("nodes", "logs")) {
                                    Box(
                                        Modifier.heightIn(min = 48.dp).clip(DsRadius.Sm)
                                            .clickable(role = Role.Button) { onOpenNodeLogs(n.id) }
                                            .pressScale(0.94f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        StatsNodeActionLabel(
                                            surface = nodeActionSurface, border = theme.borderColor,
                                            label = stringResource(R.string.nl_open),
                                            color = nodeActionText
                                        )
                                    }
                                }
                            }
                            val livePresentation = nodeLivePresentation(
                                status = n.status,
                                canNodeStats = canNodeStats,
                                loaded = nodeStatsLoaded,
                                requestFailed = nodeStatsError != null,
                                hasLive = live != null
                            )
                            if (livePresentation == NodeLivePresentation.Live && live != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                                    Text(
                                        "CPU ${com.mrm.pgmanager.utils.localizedPercent(formatPercent(live.cpuUsage), isFa)}", fontSize = DsFont.Caption,
                                        color = theme.mutedColor, maxLines = 1
                                    )
                                    Text(
                                        com.mrm.pgmanager.utils.isolateLtr("RAM ${formatBytes(live.memUsed)}/${formatBytes(live.memTotal)}"),
                                        fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1
                                    )
                                }
                                MrmText(
                                    // ↓ download = outgoing, ↑ upload = incoming.
                                    stringResource(R.string.st_node_speed, com.mrm.pgmanager.utils.formatBytesIsolated(live.outgoingSpeed), com.mrm.pgmanager.utils.formatBytesIsolated(live.incomingSpeed)),
                                    fontSize = DsFont.Caption, color = theme.tertiaryColor, maxLines = 1, isTechnical = true
                                )
                            } else when (livePresentation) {
                                // Disabled / no-permission / request-failed:
                                // only the node's own message, never an
                                // "unreachable" label those states don't imply.
                                NodeLivePresentation.Disabled,
                                NodeLivePresentation.NoPermission,
                                NodeLivePresentation.RequestFailed -> n.message?.let {
                                    Text(it.take(90), fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 2)
                                }
                                // اولین پاسخ realtime هنوز در راه است؛ اسپینر خنثی به‌جای برچسب خطا.
                                NodeLivePresentation.Loading ->
                                    MrmBusyIndicator(color = theme.mutedColor, size = 14.dp, strokeWidth = 1.6.dp)
                                // پاسخ آمد ولی این نودِ فعال در نقشه نبود: واقعاً آمار زنده ندارد.
                                else -> Text(
                                    n.message?.take(90) ?: stringResource(R.string.st_node_unreachable),
                                    fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 2
                                )
                            }
                        }
                    }
                }

                // ── Traffic Usage
                Column(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    Text(stringResource(R.string.traffic_usage), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    Text(
                        selectedNode?.let { stringResource(R.string.traffic_usage_desc_node, it.name) }
                            ?: stringResource(R.string.traffic_usage_desc),
                        fontSize = DsFont.Caption, color = theme.mutedColor
                    )
                    // چیپ‌ها به هم می‌چسبیدند و در عرضِ باریک (یا فونتِ بزرگ) آخری
                    // نصفه بریده می‌شد؛ حالا خط می‌شکنند.
                    PGWrapRow(modifier = Modifier.fillMaxWidth().selectableGroup(), horizontalGap = DsSpacing.Xs, verticalGap = DsSpacing.Xxs) {
                        StatsRange.entries.forEach { range ->
                            StatsRangeChip(stringResource(range.labelRes), selected = range == trafficRange) { trafficRange = range }
                        }
                    }
                    Text(stringResource(R.string.usage_in_range), fontSize = DsFont.Caption, color = theme.mutedColor)
                    val periodTotal = remember(trafficPoints) { trafficPoints.sumOf { it.totalTraffic } }
                    val trafficPending = trafficLoading && trafficPoints.isEmpty()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        RoundedAppIcon(AppIcon.Gauge, tint = theme.mutedColor, size = 12.dp); Spacer(Modifier.width(DsSpacing.Sm))
                        // هنگام بارگذاریِ فیلتر تازه، «۰» دروغ است: — + نشانگر.
                        if (trafficPending) MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
                        else MrmText(if (trafficError != null && trafficPoints.isEmpty()) "—" else formatBytes(periodTotal), isTechnical = true, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold)
                    }
                    val trafficChartState: StatsChartState = when {
                        trafficPending -> StatsChartState.Loading
                        trafficError != null && trafficPoints.isEmpty() ->
                            StatsChartState.Error(trafficError!!)
                        else -> StatsChartState.Content(trafficPoints, trafficError)
                    }
                    DsStateCrossfade(
                        state = trafficChartState,
                        label = "statsTrafficChart",
                        contentKey = { it::class }
                    ) { chartState ->
                        when (chartState) {
                            StatsChartState.Loading -> Row(
                                Modifier.fillMaxWidth().clearAndSetSemantics {
                                    contentDescription = loadingDesc
                                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                },
                                horizontalArrangement = Arrangement.Center
                            ) {
                                MrmBusyIndicator(color = theme.accentIconColor, size = 20.dp, strokeWidth = 2.dp)
                            }
                            is StatsChartState.Error ->
                                SectionErrorRow(chartState.message) { scope.launch { load(silent = true) } }
                            is StatsChartState.Content -> Column(
                                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                UsageChart(points = chartState.points, accent = theme.accentPrimary, themeIsDark = theme.isDark, emptyActionLabel = stringResource(R.string.chart_empty_refresh), onEmptyAction = { scope.launch { load(silent = true) } }, valueFormatter = ::formatBytes)
                                var retainedTrafficError by remember { mutableStateOf(chartState.error) }
                                SideEffect { if (chartState.error != null) retainedTrafficError = chartState.error }
                                DsBannerSlot(visible = chartState.error != null) {
                                    SectionErrorRow(retainedTrafficError.orEmpty()) { scope.launch { load(silent = true) } }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Box(Modifier.clip(DsRadius.Xs).background(theme.accentPrimary.copy(alpha = 0.12f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(alpha = 0.24f)), DsRadius.Xs).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)) {
                            Text(selectedNode?.name ?: stringResource(R.string.all_nodes), fontSize = DsFont.Caption, color = theme.accentTextColor, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // ── Node Traffic (uplink/downlink reported by the nodes themselves)
                val nodeUsageList = nodeUsage
                val nodeUsageState: NodeUsageState = when {
                    canNodeStats && nodeUsageList != null ->
                        NodeUsageState.Content(nodeUsageList, nodeUsageError)
                    canNodeStats && nodeUsageLoading -> NodeUsageState.Loading
                    canNodeStats && nodeUsageError != null ->
                        NodeUsageState.Error(nodeUsageError!!)
                    else -> NodeUsageState.Hidden
                }
                DsStateCrossfade(
                    state = nodeUsageState,
                    label = "statsNodeUsage",
                    instantWhen = { _, to -> to is NodeUsageState.Hidden },
                    contentKey = { it::class }
                ) { usageState ->
                    when (usageState) {
                        NodeUsageState.Hidden -> Spacer(Modifier.height(0.dp))
                        is NodeUsageState.Content -> Column(
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                        ) {
                            NodeTrafficCard(
                                usage = usageState.usage,
                                nodes = nodes,
                                range = trafficRange,
                                scopeLabel = selectedNode?.name ?: stringResource(R.string.all_nodes),
                                onRefresh = { scope.launch { load(silent = true) } }
                            )
                            var retainedNodeUsageError by remember { mutableStateOf(usageState.error) }
                            SideEffect { if (usageState.error != null) retainedNodeUsageError = usageState.error }
                            DsBannerSlot(visible = usageState.error != null) {
                                SectionErrorRow(retainedNodeUsageError.orEmpty()) { scope.launch { load(silent = true) } }
                            }
                        }
                        else -> Column(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                            Text(stringResource(R.string.st_node_traffic), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                            if (usageState is NodeUsageState.Loading) {
                                Box(Modifier.clearAndSetSemantics {
                                    contentDescription = loadingDesc
                                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                }) {
                                    MrmBusyIndicator(color = theme.accentIconColor, size = 18.dp, strokeWidth = 2.dp)
                                }
                            } else if (usageState is NodeUsageState.Error) {
                                SectionErrorRow(usageState.message) { scope.launch { load(silent = true) } }
                            }
                        }
                    }
                }

                if (canNodeStats) {
                    OutboundUsageCard(outboundState, trafficRange,
                        selectedNode?.name ?: stringResource(R.string.all_nodes),
                        onRefresh = { scope.launch { loadOutbound() } })
                }

                // ── User Count
                Column(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    Text(stringResource(R.string.user_count), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    Text(stringResource(R.string.user_count_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
                    Text(stringResource(R.string.status_history_note), fontSize = DsFont.Caption, color = theme.mutedColor, lineHeight = 12.sp)
                    PGWrapRow(modifier = Modifier.fillMaxWidth().selectableGroup(), horizontalGap = DsSpacing.Xs, verticalGap = DsSpacing.Xxs) {
                        StatsRange.entries.forEach { range ->
                            StatsRangeChip(stringResource(range.labelRes), selected = range == countRange) { countRange = range }
                        }
                        Box {
                            PGDropdown(value = stringResource(countMetric.labelRes), onClick = { metricMenuOpen = true })
                            AppDropdownMenu(expanded = metricMenuOpen, onDismissRequest = { metricMenuOpen = false }) {
                                CountMetric.entries.forEach { m ->
                                    DropdownMenuItem(text = { Text(stringResource(m.labelRes)) }, onClick = { countMetric = m; metricMenuOpen = false })
                                }
                            }
                        }
                        // Spacerِ انتهایی برای فاصله‌یِ «چیپ‌ها ← منوی معیار» در Rowِ
                        // قبلی بود؛ PGWrapRow خودش افستِ خط‌ها را می‌شمارد، پس اینجا
                        // فقط جایِ یک چیپِ خالی را می‌گرفت.
                    }
                    // این کارت فیلتر نود ندارد (API شمارش سراسری است)؛ دامنه‌اش
                    // صریح برچسب می‌خورد تا با بخش‌های نودمحور اشتباه نشود.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.count_during_period), fontSize = DsFont.Caption, color = theme.mutedColor)
                        Text(stringResource(R.string.all_nodes), fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                    val countPoints = countResult?.points ?: emptyList()
                    val countPending = countLoading && countResult == null
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs), verticalAlignment = Alignment.CenterVertically) {
                            RoundedAppIcon(AppIcon.Wifi, tint = theme.mutedColor, size = 12.dp)
                            // عدد رسمی count_during_period پنل، نه قلهٔ سری؛ اگر
                            // پنل نفرستاده یا هنوز در راه است «—»، نه صفر/قله.
                            if (countPending) MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
                            else Text(
                                countResult?.countDuringPeriod?.let { com.mrm.pgmanager.utils.localizedCount(it, isFa) } ?: "—",
                                fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                            )
                        }
                    }
                    val countChartState: StatsChartState = when {
                        countPending -> StatsChartState.Loading
                        countError != null && countResult == null ->
                            StatsChartState.Error(countError!!)
                        else -> StatsChartState.Content(countPoints, countError)
                    }
                    DsStateCrossfade(
                        state = countChartState,
                        label = "statsCountChart",
                        contentKey = { it::class }
                    ) { chartState ->
                        when (chartState) {
                            StatsChartState.Loading -> Row(
                                Modifier.fillMaxWidth().clearAndSetSemantics {
                                    contentDescription = loadingDesc
                                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                },
                                horizontalArrangement = Arrangement.Center
                            ) {
                                MrmBusyIndicator(color = theme.accentIconColor, size = 20.dp, strokeWidth = 2.dp)
                            }
                            is StatsChartState.Error ->
                                SectionErrorRow(chartState.message) { scope.launch { load(silent = true) } }
                            is StatsChartState.Content -> Column(
                                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                UsageChart(points = chartState.points, accent = DsSemantic.Warning, themeIsDark = theme.isDark, emptyActionLabel = stringResource(R.string.chart_empty_refresh), onEmptyAction = { scope.launch { load(silent = true) } }, valueFormatter = { com.mrm.pgmanager.utils.localizedCount(it, isFa) })
                                var retainedCountError by remember { mutableStateOf(chartState.error) }
                                SideEffect { if (chartState.error != null) retainedCountError = chartState.error }
                                DsBannerSlot(visible = chartState.error != null) {
                                    SectionErrorRow(retainedCountError.orEmpty()) { scope.launch { load(silent = true) } }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(DsSpacing.NavClearance))
                }
            }
        }
    }
}

/**
 * کارتِ «ترافیک نودها»: نمودارِ جمعِ up+down در بازهٔ انتخابیِ همان کارتِ ترافیک،
 * و زیرش سهمِ هر نود با تفکیکِ دانلود/آپلود. بازه و نود از فیلترهای بالای صفحه می‌آیند.
 */
@Composable
private fun NodeTrafficCard(
    usage: List<NodeUsage>,
    nodes: List<PanelNode>,
    range: StatsRange,
    scopeLabel: String,
    /** اکشنِ «دریافت دوباره» برای حالتِ خالی — از والد می‌آید چون `scope`/`load` آن‌جاست. */
    onRefresh: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    val merged = remember(usage) { NodeUsage.merge(usage) }
    val totalUp = remember(usage) { usage.sumOf { it.uplink } }
    val totalDown = remember(usage) { usage.sumOf { it.downlink } }
    val grandTotal = totalUp + totalDown
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
            RoundedAppIcon(AppIcon.Gauge, tint = theme.accentIconColor, size = 14.dp)
            Text(stringResource(R.string.st_node_traffic), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor, modifier = Modifier.weight(1f))
            Text("${stringResource(range.labelRes)} · $scopeLabel", fontSize = DsFont.Caption, color = theme.accentTextColor, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Text(stringResource(R.string.st_node_traffic_desc), fontSize = DsFont.Caption, color = theme.mutedColor, lineHeight = 13.sp)
        DsStateCrossfade(
            state = usage.isEmpty() || grandTotal == 0L,
            label = "nodeTrafficEmpty"
        ) { empty ->
        if (empty) {
            Text(
                stringResource(R.string.st_node_traffic_empty),
                fontSize = DsFont.Caption, color = theme.mutedColor,
                modifier = Modifier.semantics {
                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                }
            )
        } else Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Screen, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                MrmText(stringResource(R.string.st_node_traffic_down, com.mrm.pgmanager.utils.formatBytesIsolated(totalDown)), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.successTextColor)
                MrmText(stringResource(R.string.st_node_traffic_up, com.mrm.pgmanager.utils.formatBytesIsolated(totalUp)), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.accentTextColor)
                MrmText(formatBytes(grandTotal), isTechnical = true, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold)
            }
            UsageChart(points = merged, accent = DsSemantic.Success, themeIsDark = theme.isDark, emptyActionLabel = if (onRefresh != null) stringResource(R.string.chart_empty_refresh) else null, onEmptyAction = onRefresh, valueFormatter = ::formatBytes)
            // سهمِ هر نود — پرمصرف‌ترین اول (PanelApi از قبل مرتب کرده).
            usage.filter { it.total > 0L }.forEach { n ->
                val name = nodes.firstOrNull { it.id == n.nodeId }?.name ?: stringResource(R.string.st_node_unknown, n.nodeId)
                val share = (n.total.toDouble() / grandTotal).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MrmText(name, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                        MrmText(
                            "↓ ${formatBytes(n.downlink)}  ↑ ${formatBytes(n.uplink)}  ·  ${com.mrm.pgmanager.utils.localizedPercent(formatPercent(share * 100f), isFa)}",
                            isTechnical = true, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1
                        )
                    }
                    PGProgressBar(
                        progress = share,
                        modifier = Modifier.fillMaxWidth(),
                        track = if (theme.isDark) Color.White.copy(0.10f) else DsNeutral.BackgroundAlt,
                        fill = DsSemantic.Success,
                        introKey = "stats-node:${n.nodeId}"
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun StatsNodeActionLabel(label: String, surface: Color, border: Color, color: Color) {
    Box(
        Modifier.heightIn(min = 32.dp).clip(DsRadius.Sm).background(surface)
            .border(BorderStroke(DsBorder.Hairline, border), DsRadius.Sm)
            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

@Composable
private fun StatsRangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val shape = DsRadius.Sm
    // چیپِ بازه ۴۰dp است؛ با ۴۸dp + پدینگ، برچسبِ کوچکِ «24h» مثلِ سنگ‌قبر
    // دیده می‌شد.
    // هدفِ لمسی ۴۸dp، کپسولِ دیده‌شده حداقل ۳۲dp.
    Box(
        Modifier.heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.heightIn(min = 32.dp).clip(shape)
                .background(dsAnimateColor(if (selected) theme.primaryFill else theme.searchBgColor, "statsRangeBackground"))
                .border(BorderStroke(if (selected) 1.dp else DsBorder.Hairline, dsAnimateColor(if (selected) theme.primaryEdge else theme.borderColor, "statsRangeBorder")), shape)
                .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Xs),
            contentAlignment = Alignment.Center
        ) {
            // Always SemiBold: selection must not widen the chip.
            Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                color = dsAnimateColor(if (selected) theme.onPrimary else theme.mutedColor, "statsRangeContent"))
        }
    }
}

@Composable private fun PGDropdown(value: String, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        Modifier.heightIn(min = 48.dp).clip(DsRadius.Sm).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.heightIn(min = 32.dp).background(theme.searchBgColor, DsRadius.Sm)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
                .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            Text(value, modifier = Modifier.weight(1f, fill = false), fontSize = DsFont.Caption,
                color = theme.inkColor, fontWeight = FontWeight.Medium)
            RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 14.dp)
        }
    }
}

/** خطای یک بخش + تلاش مجدد همان بخش؛ بقیهٔ صفحه سر جایش می‌ماند. */
@Composable
private fun SectionErrorRow(message: String, onRetry: () -> Unit) {
    val theme = LocalThemeState.current
    Column(
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs),
        // Arrival by crossfade/banner-slot must reach TalkBack.
        modifier = Modifier.semantics {
            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
        }
    ) {
        Text(message, fontSize = DsFont.Caption, color = theme.dangerTextColor)
        Text(
            stringResource(R.string.retry),
            fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
            color = theme.accentTextColor,
            modifier = Modifier.clip(DsRadius.Sm)
                .clickable(onClick = onRetry)
                .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)
        )
    }
}
