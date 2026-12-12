package com.mrm.pgmanager.ui.screens
import androidx.compose.ui.unit.dp
import androidx.compose.animation.animateContentSize
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.NodeLogReadResult
import com.mrm.pgmanager.data.api.NodeLogUnexpectedContentException
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.readNodeLogEvents
import com.mrm.pgmanager.data.model.NodeLogFilter
import com.mrm.pgmanager.data.model.NodeLogLine
import com.mrm.pgmanager.data.model.NodeLogLevel
import com.mrm.pgmanager.data.model.NodeLogRetryPolicy
import com.mrm.pgmanager.data.model.NodeLogs
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.TechnicalContainer
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.ChipSelector
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorMapper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

/** وضعیتِ جریانِ لاگ — حالت‌هایی که کاربر باید از هم تشخیص بدهد. */
enum class NodeLogStream {
    /** نودی انتخاب نشده (یا مجوز نیست) — جریانی باز نیست. */
    Idle,

    /** درخواست رفته، هنوز اولین خط نیامده. */
    Connecting,

    /** A transient failure is waiting for a bounded automatic reconnect. */
    Retrying,

    /** حداقل یک خط رسیده و جریان باز است. */
    Streaming,

    /** پنل جریان را بست (نود قطع شد یا سرور بست) — با «ادامه» دوباره باز می‌شود. */
    Ended,

    /** خطای شبکه/اجازه؛ متنش در بنر است. */
    Failed,

    /** Watched node disconnected; selection and received log are kept. */
    Disconnected
}

/**
 * **لاگِ زندهٔ نود** — جریانِ `GET /api/node/{id}/logs` (SSE، مجوزِ `nodes.logs`).
 *
 * ### چرا یک صفحهٔ کامل
 * نصفِ «نود قطع شد»ها در گفتگو با پشتیبانی با یک سؤالِ ساده جواب می‌گیرد: لاگِ
 * خودِ نود چه می‌گوید. تا امروز برای دیدنش باید پشتِ ssh یا تبِ «Logs» پنل
 * می‌نشستی؛ با همین صفحه، ادمینِ فقط-گوشی همان جریانِ زنده را می‌بیند و همان
 * خط‌ها را کپی می‌کند.
 *
 * ### سه تصمیمی که فرق می‌کنند
 *  • The screen's coroutine cancels its own connection on disposal or restart;
 *    the stream reader interrupts a blocked handshake or read and closes its response.
 *  • Transient disconnects use a bounded exponential backoff. Authorization and
 *    invalid-content failures stop immediately; manual reconnect remains available.
 *  • **بافرِ حلقوی، نه بی‌نهایت.** فقط `NodeLogs.MaxLines` خطِ آخر می‌ماند؛ با
 *    نودِ پرحجم (access log) وگرنه چند دقیقه نگاه‌داشتنِ لاگ پروسه را می‌کُشد.
 *  • «محدودۀ خط»ِ جدا (مثلِ `LineCountFilter` پنل) ندارد: همان سقفِ بافر روی
 *    گوشی هم کارِ محدودکردنِ حافظه را می‌کند و هم چیپِ اضافه‌ای به نوارِ فیلتر
 *    اضافه نمی‌کند.
 *
 * منطقِ تجزیه/فیلتر در `NodeLogs` است و تستِ JVM دارد؛ صفحه فقط حالت را نگه
 * می‌دارد و به [NodeLogsContent] می‌دهد تا همان محتوا با دادهٔ ثابت قابلِ آزمون
 * باشد (جریانِ زنده در Robolectric هرگز idle نمی‌شود).
 *
 * @param nodeId نودِ انتخابی از جایی که صفحه باز شده (کارتِ نود در «آمار»);
 *   `null` یعنی «هر نودی که متصل است».
 */
@Composable
fun NodeLogsScreen(
    session: Session,
    nodeId: Int? = null,
    // شمارهٔ درخواستِ دیپ‌لینک: هر بار که از آمار باز می‌شود زیاد می‌شود تا
    // انتخابِ همان نود دوباره اعمال شود، حتی اگر صفحه از قبل ساخته شده باشد.
    nodeRequest: Int = 0,
    onBack: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canLogs = AdminAccess.can("nodes", "logs")
    // The stream needs only nodes.logs, but listing nodes needs
    // nodes.read (full) or nodes.read_simple (id/name/status).
    val canListNodes = AdminAccess.can("nodes", "read") || AdminAccess.can("nodes", "read_simple")
    // صفحهٔ همسایهٔ پیجر نباید جریانِ SSE باز کند یا فهرستِ نود بگیرد؛
    // هر دو فقط وقتی این صفحه، صفحهٔ تثبیت‌شدهٔ جاری است شروع می‌شوند.
    val pageActive = com.mrm.pgmanager.ui.components.LocalPageActive.current
    // SSE must not run while the app is backgrounded: ON_STOP cancels the
    // stream effect (closing the connection), ON_START reopens it.
    var appForeground by remember { mutableStateOf(true) }
    val lifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> appForeground = false
                androidx.lifecycle.Lifecycle.Event.ON_START -> appForeground = true
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    var pendingExport by remember(session) { mutableStateOf<String?>(null) }
    var confirmExport by remember(session) { mutableStateOf<List<NodeLogLine>?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val output = context.contentResolver.openOutputStream(uri) ?: error("Unable to open output")
                    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            if (saved) com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.us_file_saved))
            else com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.us_file_save_failed))
        }
    }

    // Do not reuse another account's panel-wide node cache before its access is verified.
    var nodes by remember(session) { mutableStateOf(emptyList<PanelNode>()) }
    var nodesLoading by remember(session) { mutableStateOf(true) }
    var nodesReady by remember(session) { mutableStateOf(false) }
    var nodesError by remember(session) { mutableStateOf<String?>(null) }
    // فقط نودِ متصل لاگ می‌دهد (پنل هم در انتخاب‌گرش بقیه را نمی‌گذارد).
    val connected = remember(nodes) { nodes.filter { it.isConnected } }

    // انتخابِ نود و فیلترها با rememberSaveable می‌مانند (مرحله ۳د)؛
    // دیپ‌لینک (nodeRequest) همچنان انتخابِ ذخیره‌شده را بازنویسی می‌کند.
    var selected by rememberSaveable(session) { mutableStateOf(nodeId) }
    var stream by remember(session) { mutableStateOf(NodeLogStream.Idle) }
    var streamError by remember(session) { mutableStateOf<String?>(null) }

    var lines by remember(session) { mutableStateOf(emptyList<NodeLogLine>()) }
    var pending by remember(session) { mutableStateOf(emptyList<NodeLogLine>()) }
    // شناسهٔ یکتا برای `key = { it.id }` لازم است؛ بافر از سرِ فهرست کم می‌شود،
    // پس هیچ‌وقت به صفر برنمی‌گردد تا کلیدها قاطی نشوند.
    var seq by remember(session) { mutableStateOf(0L) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var levelNames by rememberSaveable { mutableStateOf("") }
    val levels = levelNames.split(",")
        .mapNotNull { name -> NodeLogLevel.entries.firstOrNull { it.name == name } }.toSet()
    var windowKey by rememberSaveable { mutableStateOf("all") }
    val windowMs = NodeLogFilter.msOf(windowKey)
    var showTimestamps by rememberSaveable { mutableStateOf(true) }
    var filterNow by remember { mutableStateOf(System.currentTimeMillis()) }
    var restartToken by remember { mutableStateOf(0) }

    val filter = NodeLogFilter(query = query, levels = levels, windowMs = windowMs)

    var nodesRequest by remember(session) { mutableStateOf(0L) }
    suspend fun loadNodes() {
        val request = ++nodesRequest
        nodesLoading = nodes.isEmpty()
        var succeeded = false
        try {
            val result = if (AdminAccess.can("nodes", "read")) PanelApi.nodesStrict(session)
                else PanelApi.nodesSimple(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == nodesRequest) {
                nodes = result
                nodesError = null
                succeeded = true
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == nodesRequest) {
                val kind = ApiErrorMapper.kindOf(error)
                if (kind == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN ||
                    kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) nodes = emptyList()
                nodesError = ApiErrorMapper.friendly(context, error)
            }
        } finally {
            // لغو (سوایپ به صفحهٔ دیگر وسطِ بارگذاری) نباید فهرستِ خالی را
            // «آماده» علامت بزند و انتخابِ دیپ‌لینک را پاک کند. شکستِ اولین
            // بارگذاری هم همین‌طور: nodesReady فقط با موفقیت true می‌شود تا
            // انتخابِ دیپ‌لینک برای تلاشِ دوباره بماند؛ بازخوانیِ ناموفقِ
            // بعدی فهرستِ آمادهٔ قبلی را از دست نمی‌دهد.
            if (request == nodesRequest &&
                kotlinx.coroutines.currentCoroutineContext().isActive) {
                nodesLoading = false
                if (succeeded) nodesReady = true
            }
        }
    }

    LaunchedEffect(nodeRequest) {
        if (nodeRequest > 0 && nodeId != null) selected = nodeId
    }

    LaunchedEffect(session, canLogs, canListNodes, pageActive) {
        if (!pageActive) return@LaunchedEffect
        if (canLogs && canListNodes) loadNodes() else if (canLogs) {
            // Logs-only role: no list to load; a requested node streams by id.
            nodesLoading = false
            nodesReady = selected != null
        } else {
            nodesRequest++
            nodes = emptyList()
            nodesLoading = false
            nodesReady = false
            nodesError = null
            lines = emptyList()
            pending = emptyList()
            confirmExport = null
            pendingExport = null
            streamError = null
        }
    }

    // Auto-select only when nothing is watched yet. A watched node that
    // disconnects keeps its selection and log (Disconnected state below)
    // instead of jumping to another node and clearing the log.
    LaunchedEffect(connected, nodesReady) {
        if (nodesReady && selected == null) selected = connected.firstOrNull()?.id
    }

    // Rows from a previous node must never appear under an automatically selected fallback.
    LaunchedEffect(session, selected) {
        lines = emptyList()
        pending = emptyList()
        confirmExport = null
    }

    val selectedNodeInfo = nodes.firstOrNull { it.id == selected }
    val selectedConnected = selectedNodeInfo?.isConnected == true
    // Known-disconnected watched node: keep log, show Disconnected.
    // Unknown (no list permission): stream by id, logs permission suffices.
    val selectedDisconnected = nodesReady && selected != null && selectedNodeInfo != null && !selectedConnected
    LaunchedEffect(
        session, selected, restartToken, canLogs, nodesReady, selectedConnected,
        selectedDisconnected, pageActive, appForeground
    ) {
        val node = selected
        if (!pageActive || !appForeground || !canLogs || node == null ||
            (nodesReady && selectedNodeInfo != null && !selectedConnected)) {
            stream = if (selectedDisconnected) NodeLogStream.Disconnected else NodeLogStream.Idle
            return@LaunchedEffect
        }
        if (!nodesReady && canListNodes) {
            stream = NodeLogStream.Idle
            return@LaunchedEffect
        }
        var attempts = 0
        while (true) {
            stream = NodeLogStream.Connecting
            streamError = null
            var connectedAtNanos: Long? = null
            var failure: Exception? = null
            try {
                val connection = PanelApi.openNodeLogs(session, node)
                // A quiet SSE stream is already connected once the server accepts it.
                connectedAtNanos = System.nanoTime()
                stream = NodeLogStream.Streaming
                val result = readNodeLogEvents(connection) { event ->
                    val parsed = NodeLogs.parse(event, seq)
                    seq += parsed.size.toLong()
                    if (parsed.isNotEmpty()) {
                        if (paused) pending = NodeLogs.appendTrim(pending, parsed)
                        else lines = NodeLogs.appendTrim(lines, parsed)
                    }
                }
                if (result == NodeLogReadResult.Closed) return@LaunchedEffect
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                failure = error
            }
            // A stable stream resets the budget; an immediate error event followed by EOF does not.
            val connectedAt = connectedAtNanos
            if (connectedAt != null && System.nanoTime() - connectedAt >= 60_000_000_000L) attempts = 0
            val transient = failure == null ||
                (failure !is NodeLogUnexpectedContentException && ApiErrorMapper.isTransient(ApiErrorMapper.kindOf(failure)))
            if (!transient || attempts >= NodeLogRetryPolicy.MaxAttempts) {
                stream = if (failure == null) NodeLogStream.Ended else NodeLogStream.Failed
                streamError = when (failure) {
                    null -> null
                    is NodeLogUnexpectedContentException -> context.getString(R.string.nl_invalid_stream)
                    else -> ApiErrorMapper.friendly(context, failure)
                }
                return@LaunchedEffect
            }
            attempts++
            stream = NodeLogStream.Retrying
            streamError = failure?.let { ApiErrorMapper.friendly(context, it) }
            delay(NodeLogRetryPolicy.delayMillis(attempts))
        }
    }

    // A quiet or paused stream must still age rows out of an active time window.
    LaunchedEffect(windowMs, appForeground) {
        if (windowMs != null && appForeground) {
            while (true) {
                filterNow = System.currentTimeMillis()
                delay(15_000)
            }
        }
    }
    val visible = remember(lines, query, levels, windowMs, filterNow) {
        NodeLogs.visible(lines, filter, filterNow)
    }

    fun formatLogRows(rows: List<NodeLogLine>): String = rows.joinToString("\n") { row ->
        val stamp = row.timestampText?.takeIf { it.isNotBlank() }
            ?: row.timestampMs?.let { logTimeFormat.format(Date(it)) }
        if (stamp.isNullOrBlank()) row.message else "$stamp ${row.message}"
    }

    NodeLogsContent(
        nodes = (connected + listOfNotNull(selectedNodeInfo?.takeIf { !it.isConnected }) +
            // Logs-only deep link: no list, but the watched id still shows.
            listOfNotNull(selected?.takeIf { selectedNodeInfo == null }
                ?.let { PanelNode(id = it, name = "#$it", status = "connected") }))
            .distinctBy { it.id },
        canListNodes = canListNodes,
        selectedNode = selected,
        stream = stream,
        streamError = streamError,
        nodesLoading = nodesLoading,
        nodesError = nodesError,
        canLogs = canLogs,
        total = lines.size,
        levelCounts = lines.groupingBy { it.level }.eachCount(),
        visible = visible,
        hidden = lines.size - visible.size,
        buffered = pending.size,
        paused = paused,
        filter = filter,
        onBack = onBack,
        onDismissError = { streamError = null },
        onDismissNodesError = { nodesError = null },
        onRefresh = {
            scope.launch {
                if (canLogs) {
                    if (canListNodes) loadNodes()
                    restartToken += 1
                }
            }
        },
        onSelectNode = { id -> selected = id },
        onTogglePause = {
            if (paused) {
                if (pending.isNotEmpty()) lines = NodeLogs.appendTrim(lines, pending)
                pending = emptyList()
            }
            paused = !paused
        },
        onClear = {
            lines = emptyList()
            pending = emptyList()
        },
        onReconnect = { restartToken += 1 },
        onQueryChange = { query = it },
        onToggleLevel = { level ->
            val next = if (level in levels) levels - level else levels + level
            levelNames = next.joinToString(",") { it.name }
        },
        onWindowChange = { key -> windowKey = key },
        onCopy = { rows ->
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(context.getString(R.string.nl_title), formatLogRows(rows)))
            com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.copied))
        },
        onExport = { rows -> confirmExport = rows.toList() },
        showTimestamps = showTimestamps,
        onToggleTimestamps = { showTimestamps = it }
    )
    confirmExport?.let { rows ->
        ConfirmActionDialog(
            title = stringResource(R.string.nl_export), message = stringResource(R.string.nl_export_warning),
            confirmLabel = stringResource(R.string.nl_export), onDismiss = { confirmExport = null },
            onConfirm = {
                pendingExport = formatLogRows(rows)
                confirmExport = null
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                exportLauncher.launch("node-logs-$stamp.txt")
            }
        )
    }
}

/**
 * بدنهٔ صفحهٔ لاگ، جدا از هر شبکه.
 *
 * چرا پارامترهایش این‌قدرند و چرا کامپوزبلِ جداست: هر چیزی که اینجا دیده
 * می‌شود از پارامتر می‌آید، پس می‌توان با چند خطِ ثابت و بدونِ جریانِ زنده آزمود
 * («هیچ چیپی روشن نیست یعنی همه، نه هیچ»، «پیامِ درست وقتی خط‌ها هست ولی هیچ‌کدام
 * با فیلتر نمی‌خوانند»، «کپی همان چیزی است که نمایش داده می‌شود»). صفحهٔ واقعی
 * فقط حالت را نگه می‌دارد و همین را صدا می‌زند.
 *
 * نوارِ ابزار از مرحله ۳د فشرده است: انتخابِ نود با انتخاب‌گرِ استاندارد،
 * وضعیت و شمارش در یک ردیف، اکشن‌ها قاب‌دار و هم‌وزن با سوییچِ زمان کنارشان —
 * تا خودِ لاگ بیشترِ صفحه را بگیرد، نه پشتهٔ فیلترها.
 */
/** Node-logs body state for the shared crossfade (error snapshot inside). */
private sealed interface NodeLogsBodyState {
    data object NoPermission : NodeLogsBodyState
    data object Loading : NodeLogsBodyState
    data class Error(val message: String?) : NodeLogsBodyState
    data object NeedListPermission : NodeLogsBodyState
    data object NoNode : NodeLogsBodyState
    data object Content : NodeLogsBodyState
}

/** Log-lines area state; filtered counts snapshot inside. */
private sealed interface NodeLogLinesState {
    data object Waiting : NodeLogLinesState
    data object Empty : NodeLogLinesState
    data class Filtered(val hidden: Int, val total: Int) : NodeLogLinesState
    data object Content : NodeLogLinesState
}

@Composable
internal fun NodeLogsContent(
    nodes: List<PanelNode>,
    canListNodes: Boolean = true,
    selectedNode: Int?,
    stream: NodeLogStream,
    streamError: String?,
    nodesLoading: Boolean,
    nodesError: String?,
    canLogs: Boolean,
    total: Int,
    levelCounts: Map<NodeLogLevel, Int> = emptyMap(),
    visible: List<NodeLogLine>,
    hidden: Int,
    buffered: Int,
    paused: Boolean,
    filter: NodeLogFilter,
    onBack: (() -> Unit)?,
    onDismissError: () -> Unit,
    onDismissNodesError: () -> Unit = {},
    onRefresh: () -> Unit,
    onSelectNode: (Int) -> Unit,
    onTogglePause: () -> Unit,
    onClear: () -> Unit,
    onReconnect: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleLevel: (NodeLogLevel) -> Unit,
    onWindowChange: (String) -> Unit,
    onCopy: (List<NodeLogLine>) -> Unit,
    onExport: (List<NodeLogLine>) -> Unit = {},
    showTimestamps: Boolean = true,
    onToggleTimestamps: (Boolean) -> Unit = {}
) {
    val theme = LocalThemeState.current
    var nodePickerOpen by remember { mutableStateOf(false) }

    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
            .imePadding().padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = if (embedded) DsSpacing.Mid else DsSpacing.Screen, bottom = DsSpacing.Mid
            ),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // Embedded: no title row; shell header names the section and
        // carries refresh. Without nodes.logs refresh could only no-op,
        // so it stays hidden. Standalone keeps the page header.
        if (embedded) {
            RegisterSectionRefresh(
                refreshing = false,
                onRefresh = if (canLogs) onRefresh else null
            )
        } else {
            PGPageHeader(
                title = stringResource(R.string.nl_title),
                subtitle = stringResource(R.string.nl_subtitle),
                onBack = onBack,
                compact = true
            ) {
                if (canLogs) InfraIconButton(
                    icon = AppIcon.Refresh,
                    description = stringResource(R.string.refresh),
                    tint = theme.mutedColor,
                    onClick = onRefresh
                )
            }
        }

        // A failed stream reports its error once, in the status row below
        // (next to Reconnect); the banner is for transient/retrying errors.
        AnimatedInfraBanner(
            text = if (stream != NodeLogStream.Failed) streamError else null, success = false
        ) { onDismissError() }
        AnimatedInfraBanner(
            text = if (nodes.isNotEmpty()) nodesError else null, success = false
        ) { onDismissNodesError() }

        // Permission / loading / error / empty / content crossfade as
        // one body state; entering a permission state is instant so
        // log content never fades out over it.
        val nodeLogsBodyState: NodeLogsBodyState = when {
            !canLogs -> NodeLogsBodyState.NoPermission
            nodes.isEmpty() && nodesLoading -> NodeLogsBodyState.Loading
            nodes.isEmpty() && nodesError != null -> NodeLogsBodyState.Error(nodesError)
            nodes.isEmpty() && !canListNodes && selectedNode == null ->
                NodeLogsBodyState.NeedListPermission
            nodes.isEmpty() -> NodeLogsBodyState.NoNode
            else -> NodeLogsBodyState.Content
        }
        val loadingDesc = stringResource(R.string.state_loading)
        DsStateCrossfade(
            state = nodeLogsBodyState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            label = "nodeLogsBody",
            instantWhen = { _, to ->
                to is NodeLogsBodyState.NoPermission ||
                    to is NodeLogsBodyState.NeedListPermission
            },
            contentKey = { it::class }
        ) { bodyState ->
        when (bodyState) {
            // نقشِ بدونِ `nodes.logs`: درخواست ۴۰۳ می‌گرفت و پیامِ پنل برای
            // کاربرِ گوشی خوانا نیست؛ اینجا صریح گفته می‌شود.
            NodeLogsBodyState.NoPermission -> MrmEmptyState(
                title = stringResource(R.string.nl_need_permission),
                subtitle = stringResource(R.string.nl_need_permission_hint),
                icon = AppIcon.Lock
            )

            NodeLogsBodyState.Loading -> Box(
                Modifier.fillMaxWidth().heightIn(min = DsComponent.LoadingBoxMin)
                    .clearAndSetSemantics {
                        contentDescription = loadingDesc
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    },
                contentAlignment = Alignment.Center
            ) { MrmBusyIndicator(color = theme.accentIconColor, size = DsComponent.SpinnerLarge, strokeWidth = DsBorder.SpinnerStroke) }

            is NodeLogsBodyState.Error -> MrmErrorState(onRetry = onRefresh, message = bodyState.message)

            NodeLogsBodyState.NeedListPermission -> MrmEmptyState(
                title = stringResource(R.string.nl_need_list_permission),
                subtitle = stringResource(R.string.nl_need_list_permission_hint),
                icon = AppIcon.Lock
            )

            NodeLogsBodyState.NoNode -> MrmEmptyState(
                title = stringResource(R.string.nl_no_node),
                subtitle = stringResource(R.string.nl_no_node_hint),
                icon = AppIcon.Wifi
            ) {
                PGSecondaryButton(
                    text = stringResource(R.string.refresh),
                    onClick = onRefresh
                )
            }

            NodeLogsBodyState.Content -> {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                ) {
                    // ── انتخابِ نود: فیلدِ انتخاب‌گرِ استاندارد، نه ردیفِ چیپ
                    val selectedName = nodes.firstOrNull { it.id == selectedNode }?.name.orEmpty()
                    val selectNodeLabel = stringResource(R.string.nl_select_node)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = DsComponent.Field)
                            .clip(DsRadius.Md).background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                            .clickable(role = Role.Button) { nodePickerOpen = true }
                            .semantics { contentDescription = "$selectNodeLabel: $selectedName" }
                            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                    ) {
                        RoundedAppIcon(AppIcon.Server, tint = theme.mutedColor, size = DsComponent.IconSm)
                        Text(
                            selectedName, fontSize = DsFont.Base, color = theme.inkColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = DsComponent.IconMd)
                    }

                    // ── وضعیتِ جریان + شمارشِ خط‌ها در یک ردیف
                    val statusLine = when (stream) {
                        NodeLogStream.Connecting -> stringResource(R.string.nl_connecting)
                        NodeLogStream.Retrying -> stringResource(R.string.nl_retrying)
                        NodeLogStream.Streaming -> stringResource(R.string.nl_streaming)
                        NodeLogStream.Ended -> stringResource(R.string.nl_ended)
                        NodeLogStream.Failed -> streamError ?: stringResource(R.string.nl_failed)
                        NodeLogStream.Idle -> stringResource(R.string.nl_idle)
                        NodeLogStream.Disconnected -> stringResource(R.string.nl_node_disconnected)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        if (stream == NodeLogStream.Connecting || stream == NodeLogStream.Retrying) {
                            MrmBusyIndicator(color = theme.accentIconColor, size = DsComponent.IconXs, strokeWidth = DsBorder.SpinnerStroke)
                        } else {
                            Box(
                                Modifier.size(DsComponent.DotStatus).clip(DsRadius.Full).background(
                                    when (stream) {
                                        NodeLogStream.Streaming -> DsSemantic.Success
                                        NodeLogStream.Failed -> DsSemantic.Danger
                                        else -> theme.mutedColor
                                    }
                                )
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                statusLine, fontSize = DsFont.Small, color = theme.mutedColor,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            if (paused) Text(
                                if (buffered > 0) stringResource(R.string.nl_paused_buffered, buffered.toString())
                                else stringResource(R.string.nl_paused),
                                fontSize = DsFont.Small, color = theme.warningTextColor
                            )
                        }
                        if (total > 0) Text(
                            stringResource(R.string.nl_lines_count, visible.size),
                            fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold,
                            color = theme.inkColor, maxLines = 1
                        )
                        if (stream == NodeLogStream.Ended || stream == NodeLogStream.Failed ||
                            stream == NodeLogStream.Retrying || stream == NodeLogStream.Disconnected) {
                            val reconnectLabel = stringResource(R.string.nl_reconnect)
                            Text(
                                reconnectLabel, fontSize = DsFont.Caption,
                                fontWeight = FontWeight.Bold, color = theme.accentTextColor,
                                // Visible label is the accessible name; no
                                // redundant contentDescription on top of it.
                                modifier = Modifier.clip(DsRadius.Sm)
                                    .clickable(role = Role.Button) { onReconnect() }
                                    .heightIn(min = DsComponent.MinTouchTarget)
                                    .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Xs)
                            )
                        }
                    }

                    PGSearchBar(
                        query = filter.query,
                        onQueryChange = onQueryChange,
                        placeholder = stringResource(R.string.nl_search)
                    )

                    // ── اکشن‌ها: ردیفِ قاب‌دارِ هم‌وزن + سوییچِ زمان کنارشان.
                    // لیبلِ متنیِ قابل‌مشاهده دارند؛ آیکونِ تنها حدس‌زدنی بود.
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        NodeLogActionButton(
                            icon = if (paused) AppIcon.Play else AppIcon.Pause,
                            label = stringResource(if (paused) R.string.nl_resume else R.string.nl_pause),
                            tint = theme.accentTextColor,
                            onClick = onTogglePause,
                            modifier = Modifier.weight(1f)
                        )
                        NodeLogActionButton(
                            icon = AppIcon.Copy,
                            label = stringResource(R.string.nl_copy_short),
                            description = stringResource(R.string.nl_copy),
                            tint = theme.mutedColor,
                            onClick = { onCopy(visible) },
                            enabled = visible.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        )
                        NodeLogActionButton(
                            icon = AppIcon.Download,
                            label = stringResource(R.string.nl_export_short),
                            description = stringResource(R.string.nl_export),
                            tint = theme.mutedColor,
                            onClick = { onExport(visible) },
                            enabled = visible.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        )
                        NodeLogActionButton(
                            icon = AppIcon.Delete,
                            label = stringResource(R.string.nl_clear),
                            tint = theme.mutedColor,
                            onClick = onClear,
                            enabled = total + buffered > 0,
                            modifier = Modifier.weight(1f)
                        )
                        // سوییچِ «زمان» عینِ پنل: ساعتِ خط‌ها دیده شود یا نه.
                        val timestampsLabel = stringResource(R.string.nl_timestamps)
                        val timestampsState = stringResource(
                            if (showTimestamps) R.string.a11y_switch_on else R.string.a11y_switch_off
                        )
                        Row(
                            Modifier.weight(1.3f).heightIn(min = DsComponent.MinTouchTarget)
                                .clip(DsRadius.Md).background(theme.searchBgColor)
                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                                .toggleable(
                                    value = showTimestamps, role = Role.Switch,
                                    onValueChange = onToggleTimestamps
                                )
                                .semantics {
                                    contentDescription = timestampsLabel
                                    stateDescription = timestampsState
                                }
                                .padding(horizontal = DsSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                        ) {
                            RoundedAppIcon(AppIcon.Timer, tint = theme.mutedColor, size = DsComponent.IconSm)
                            com.mrm.pgmanager.ui.dialogs.PGSwitch(checked = showTimestamps)
                        }
                    }

                    // ── چیپ‌های شدت (چندانتخابی) و بازهٔ زمانی (تک‌انتخابی، مثلِ پنل)
                    val levelLabels = listOf(
                        NodeLogLevel.Error to stringResource(R.string.nl_level_error),
                        NodeLogLevel.Warning to stringResource(R.string.nl_level_warning),
                        NodeLogLevel.Info to stringResource(R.string.nl_level_info),
                        NodeLogLevel.Debug to stringResource(R.string.nl_level_debug)
                    )
                    PGWrapRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalGap = DsSpacing.Sm,
                        verticalGap = DsSpacing.Xxs
                    ) {
                        levelLabels.forEach { (level, label) ->
                            NodeLogFilterChip(
                                label = levelCounts[level]?.let { "$label ($it)" } ?: label,
                                selected = level in filter.levels,
                                accent = logColor(level),
                                onClick = { onToggleLevel(level) }
                            )
                        }
                    }
                    ChipSelector(
                        values = NodeLogFilter.windows.map { it.first },
                        labels = listOf(
                            stringResource(R.string.nl_time_all),
                            stringResource(R.string.nl_time_1m),
                            stringResource(R.string.nl_time_5m),
                            stringResource(R.string.nl_time_15m),
                            stringResource(R.string.nl_time_30m),
                            stringResource(R.string.nl_time_1h),
                            stringResource(R.string.nl_time_2h)
                        ),
                        selected = NodeLogFilter.keyOf(filter.windowMs),
                        onSelect = onWindowChange
                    )

                    // ── خط‌ها: بیشترِ صفحه مالِ خودِ لاگ است
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        var follow by remember { mutableStateOf(true) }
                        val listState = rememberLazyListState()
                        LaunchedEffect(listState) {
                            snapshotFlow { listState.isScrollInProgress to logAtBottom(listState) }
                                .collect { (dragging, atBottom) ->
                                    if (atBottom) follow = true else if (dragging) follow = false
                                }
                        }
                        LaunchedEffect(visible.size, visible.lastOrNull()?.id, follow) {
                            if (follow && visible.isNotEmpty()) listState.scrollToItem(visible.lastIndex)
                        }
                        TechnicalContainer(modifier = Modifier.fillMaxSize()) {
                            // Waiting / empty / filtered-empty / lines
                            // crossfade; filtered counts are snapshotted
                            // in the state for the leaving layer.
                            val linesState: NodeLogLinesState = when {
                                visible.isNotEmpty() -> NodeLogLinesState.Content
                                total == 0 && (stream == NodeLogStream.Connecting ||
                                    stream == NodeLogStream.Retrying) -> NodeLogLinesState.Waiting
                                total == 0 -> NodeLogLinesState.Empty
                                else -> NodeLogLinesState.Filtered(hidden, total)
                            }
                            DsStateCrossfade(
                                state = linesState,
                                modifier = Modifier.fillMaxSize(),
                                label = "nodeLogLines",
                                contentKey = { it::class }
                            ) { currentLines ->
                            when (currentLines) {
                                NodeLogLinesState.Waiting, NodeLogLinesState.Empty,
                                is NodeLogLinesState.Filtered -> Box(
                                    Modifier.fillMaxSize().padding(DsSpacing.Mid),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (currentLines) {
                                        NodeLogLinesState.Waiting -> MrmEmptyState(
                                            title = stringResource(R.string.nl_waiting),
                                            subtitle = stringResource(R.string.nl_waiting_hint),
                                            icon = AppIcon.Terminal
                                        )
                                        NodeLogLinesState.Empty -> MrmEmptyState(
                                            title = stringResource(R.string.nl_empty),
                                            subtitle = stringResource(R.string.nl_empty_hint),
                                            icon = AppIcon.Terminal
                                        )
                                        is NodeLogLinesState.Filtered -> MrmEmptyState(
                                            title = stringResource(R.string.nl_filtered_empty),
                                            subtitle = stringResource(
                                                R.string.nl_filtered_count,
                                                currentLines.hidden.toString(),
                                                currentLines.total.toString()
                                            ),
                                            icon = AppIcon.Search
                                        )
                                        // Unreachable: Content renders in
                                        // the outer branch; present so the
                                        // sealed when stays exhaustive.
                                        NodeLogLinesState.Content -> Unit
                                    }
                                }

                                NodeLogLinesState.Content -> Box(Modifier.fillMaxSize()) {
                                    val intro = rememberListIntro()
                                    var expandedId by remember { mutableStateOf<Long?>(null) }
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs),
                                        contentPadding = PaddingValues(bottom = DsSpacing.Xl)
                                    ) {
                                        itemsIndexed(visible, key = { _, line -> line.id }) { index, line ->
                                            Box(dsAnimateItem().listIntro(intro, index)) {
                                                NodeLogRow(
                                                    line = line,
                                                    expanded = expandedId == line.id,
                                                    showTimestamp = showTimestamps,
                                                    onClick = {
                                                        expandedId = if (expandedId == line.id) null else line.id
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (!follow) Box(
                                        Modifier.align(Alignment.BottomCenter).padding(DsSpacing.Mid)
                                            .clip(DsRadius.Full).background(theme.cardSurfaceColor)
                                            .border(
                                                BorderStroke(DsBorder.Hairline, theme.borderColor),
                                                DsRadius.Full
                                            )
                                            .clickable(role = Role.Button) { follow = true }
                                            .heightIn(min = DsComponent.MinTouchTarget)
                                            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                                        ) {
                                            RoundedAppIcon(AppIcon.ChevronDown, tint = theme.accentTextColor, size = DsComponent.IconXs)
                                            Text(
                                                stringResource(R.string.nl_jump), fontSize = DsFont.Caption,
                                                fontWeight = FontWeight.Bold, color = theme.accentTextColor
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (nodePickerOpen) {
        com.mrm.pgmanager.ui.components.OptionPickerDialog(
            title = stringResource(R.string.nl_select_node),
            onDismiss = { nodePickerOpen = false }
        ) {
            nodes.forEach { node ->
                com.mrm.pgmanager.ui.components.PickerOptionRow(
                    label = node.name,
                    selected = node.id == selectedNode,
                    onClick = { onSelectNode(node.id); nodePickerOpen = false }
                )
            }
        }
    }
}

/** A log entry shows its severity in text as well as color and can be expanded. */
@Composable
private fun NodeLogRow(line: NodeLogLine, expanded: Boolean, onClick: () -> Unit, showTimestamp: Boolean = true) {
    val theme = LocalThemeState.current
    // نود ساعتِ UTC می‌نویسد؛ روی صفحه باید ساعتِ محلیِ گوشی دیده شود، پس اول
    // epoch فرمت می‌شود و متنِ خام فقط وقتی می‌آید که تاریخ parse نشده باشد.
    // (خروجیِ کپی/دانلود عمداً متنِ خام را نگه می‌دارد تا فایلِ لاگ اصل بماند.)
    val stamp = line.timestampMs?.let { logTimeFormat.format(Date(it)) }
        ?: line.timestampText?.takeIf { it.isNotBlank() }
    val levelLabel = stringResource(when (line.level) {
        NodeLogLevel.Error -> R.string.nl_row_error
        NodeLogLevel.Warning -> R.string.nl_row_warning
        NodeLogLevel.Info -> R.string.nl_row_info
        NodeLogLevel.Debug -> R.string.nl_row_debug
    })
    val expansionLabel = stringResource(if (expanded) R.string.nl_line_expanded else R.string.nl_line_collapsed)
    Column(
        Modifier.fillMaxWidth().heightIn(min = DsComponent.MinTouchTarget).clip(DsRadius.Sm).background(theme.searchBgColor)
            // Expanding a log line animates the row height instead of
            // jumping the list; reduce-motion spec is zero-duration.
            .animateContentSize(com.mrm.pgmanager.ui.designsystem.DsAnim.normal())
            .semantics { stateDescription = expansionLabel }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Box(Modifier.size(DsComponent.DotStatus).clip(DsRadius.Full).background(logColor(line.level)))
            Text(levelLabel, fontSize = DsFont.Caption, color = theme.inkColor, fontWeight = FontWeight.SemiBold)
            // سوییچِ «زمان» خاموش باشد، ساعت اصلاً رندر نمی‌شود (رفتارِ پنل)؛
            // روشن باشد، خطِ بی‌مهرِ زمانی هم جایِ ساعت را خالی نمی‌گذارد تا
            // سرخطِ همهٔ ردیف‌ها یک شکل بماند و خطِ اول «یتیم» به نظر نرسد.
            if (showTimestamp) Text(
                stamp?.takeIf { it.isNotBlank() } ?: "—", fontSize = DsFont.Caption, color = theme.mutedColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            ) else Box(Modifier.weight(1f))
            RoundedAppIcon(
                AppIcon.ChevronDown,
                tint = theme.mutedColor, size = DsComponent.IconXs,
                modifier = Modifier.dsChevronRotation(expanded)
            )
        }
        MrmText(
            line.message,
            fontSize = DsFont.Body,
            color = theme.inkColor,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = if (expanded) TextOverflow.Visible else TextOverflow.Ellipsis,
            isTechnical = true
        )
    }
}

/**
 * ساعتِ خط‌های لاگ. عمداً یک نمونهٔ ثابتِ سطح‌فایل است: `SimpleDateFormat`
 * نخ‌امن نیست، ولی اینجا فقط از ترکیب‌بندی (نخِ اصلی) خوانده می‌شود.
 */
private val logTimeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

/** رنگِ شدت — همان چهار رنگِ پنل، برای نشانگرِ گرافیکی (متن، ink می‌ماند). */
@Composable
private fun logColor(level: NodeLogLevel): Color = when (level) {
    NodeLogLevel.Error -> DsSemantic.Danger
    NodeLogLevel.Warning -> DsSemantic.Warning
    NodeLogLevel.Info -> DsSemantic.Info
    NodeLogLevel.Debug -> LocalThemeState.current.mutedColor
}

/** آیا پایینِ فهرست دیده می‌شود؟ (باید خودکار دنبال کند) */
private fun logAtBottom(state: LazyListState): Boolean {
    val info = state.layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return true
    return last.index >= info.totalItemsCount - 1
}

/** دکمهٔ اکشنِ لاگ در ردیفِ قاب‌دارِ هم‌وزن — آیکون و لیبلِ خوانا، بدونِ حدس. */
@Composable
private fun NodeLogActionButton(
    icon: AppIcon,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    description: String = label,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val alpha = if (enabled) 1f else 0.4f
    Column(
        modifier.heightIn(min = DsComponent.MinTouchTarget)
            .clip(DsRadius.Md).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = DsSpacing.Xs, vertical = DsSpacing.Xs)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
    ) {
        RoundedAppIcon(icon, tint = tint.copy(alpha = alpha), size = DsComponent.IconMd)
        Text(
            label, fontSize = DsFont.Caption,
            color = (if (tint == theme.accentTextColor) theme.accentTextColor else theme.mutedColor).copy(alpha = alpha),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NodeLogFilterChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    // Check slot always reserved (alpha only) and weight fixed, so
    // toggling a filter never widens the chip or pushes neighbours.
    val checkAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.quick(), label = "nodeLogCheck"
    )
    Box(
        Modifier.heightIn(min = DsComponent.MinTouchTarget).clip(DsRadius.Sm)
            .background(dsAnimateColor(if (selected) accent.copy(0.16f) else theme.searchBgColor, "nodeLogChipBackground"))
            .border(
                BorderStroke(DsBorder.Hairline, dsAnimateColor(if (selected) accent.copy(0.45f) else theme.borderColor, "nodeLogChipBorder")),
                DsRadius.Sm
            )
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            RoundedAppIcon(
                AppIcon.Check, tint = theme.inkColor, size = DsComponent.IconXs,
                modifier = Modifier.graphicsLayer { alpha = checkAlpha }
            )
            Text(
                label, fontSize = DsFont.Body,
                fontWeight = FontWeight.SemiBold,
                color = dsAnimateColor(if (selected) theme.inkColor else theme.mutedColor, "nodeLogChipContent"),
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
