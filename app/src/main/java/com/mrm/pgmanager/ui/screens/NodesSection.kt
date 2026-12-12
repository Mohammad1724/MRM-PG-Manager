package com.mrm.pgmanager.ui.screens
import androidx.compose.ui.Alignment
import com.mrm.pgmanager.ui.components.PGProgressBar
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.NodeEditConflictException
import com.mrm.pgmanager.data.api.NodeWriteUnconfirmedException
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGFilterChip
import com.mrm.pgmanager.ui.components.OptionPickerDialog
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.components.PickerOptionRow
import com.mrm.pgmanager.ui.components.SelectionBarOverlay
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private val NODE_COLUMNS = listOf(
    InfraColumn(R.string.node_name, 1f),
    InfraColumn(R.string.node_address, 1f),
    InfraColumn(R.string.node_status, 0.8f)
)

@Composable
internal fun NodesSection(session: Session) {
    key(session) { NodesSectionContent(session) }
}

@Composable
private fun NodesSectionContent(session: Session) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appContext = context.applicationContext.createConfigurationContext(context.resources.configuration)
    val theme = LocalThemeState.current
    val memory: SessionMemory = viewModel()
    val sectionMemory = memory.bucket("panel-nodes")
    val scope = sectionMemory.scope
    val model: NodeEditorViewModel = viewModel()
    val state = model.state
    val snapshot by state.snapshot.collectAsState()
    val active = snapshot.active?.takeIf { it.session == session }
    val notice = snapshot.notice?.takeIf { it.session == session }
    val action = snapshot.action?.takeIf { it.session == session }
    val actionNotice = snapshot.actionNotice?.takeIf { it.request.session == session }

    val accessState = AdminAccess.state
    val canRead = AdminAccess.can("nodes", "read")
    val canCreate = AdminAccess.can("nodes", "create")
    val canUpdate = AdminAccess.can("nodes", "update")
    val canDelete = AdminAccess.can("nodes", "delete")
    val canReconnect = AdminAccess.can("nodes", "reconnect")
    val canUpdateCore = AdminAccess.can("nodes", "update_core")
    val canReadCores = AdminAccess.can("cores", "read")
    // کش‌اول، هم‌الگو با بقیهٔ بخش‌های زیرساخت (هاست/کور): اگر کشِ تازه هست
    // همان را نشان بده و شبکه را فقط وقتی صدا بزن که کش کهنه/غایب است.
    // Only restore cached data after this session's read permission is verified (cf. Cores).
    var nodes by sectionMemory.retain("nodes") { mutableStateOf(emptyList<PanelNode>()) }
    var loading by sectionMemory.retain("loading") { mutableStateOf(true) }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<PanelNode?>(null) }
    var syncing by sectionMemory.retain("syncing") { mutableStateOf<PanelNode?>(null) }
    var resetting by sectionMemory.retain("resetting") { mutableStateOf<PanelNode?>(null) }
    var updating by sectionMemory.retain("updating") { mutableStateOf<PanelNode?>(null) }
    var maintenance by sectionMemory.retain("maintenance") { mutableStateOf<Pair<PanelNode, NodeAction>?>(null) }
    var reconnectAllConfirm by sectionMemory.retain("reconnectAllConfirm") { mutableStateOf(false) }
    var reconnectAllBusy by sectionMemory.retain("reconnectAllBusy") { mutableStateOf(false) }
    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    val savedMessage = stringResource(R.string.node_saved)
    val createdMessage = stringResource(R.string.node_created)
    val deletedMessage = stringResource(R.string.node_deleted)
    val syncedMessage = stringResource(R.string.node_synced)
    val reconnectedMessage = stringResource(R.string.node_reconnected)
    val resetMessage = stringResource(R.string.node_usage_reset)
    val maintenanceRequestedMessage = stringResource(R.string.node_maintenance_requested)
    val enabledMessage = stringResource(R.string.node_enabled_toast)
    val disabledMessage = stringResource(R.string.node_disabled_toast)
    val bulkSuccessMessage = stringResource(R.string.node_bulk_success)
    // فیلترهای پنل: وضعیت (چندانتخابی) + کور (تک‌انتخابی از کشِ کورها).
    var statusFilters by sectionMemory.retain("statusFilters") { mutableStateOf<Set<String>>(emptySet()) }
    var coreFilter by sectionMemory.retain("coreFilter") { mutableStateOf<Int?>(null) }
    // Observed state, not a one-off cache read during composition: a cold cache
    // used to mean the core filter (and editor core options) never appeared.
    var cores by sectionMemory.retain("cores") { mutableStateOf(emptyList<PanelCore>()) }
    // انتخابِ گروهی و عملیاتِ bulk — مربعِ تیک همیشه کنارِ هر ردیف است.
    var selectedIds by sectionMemory.retain("selectedIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by sectionMemory.retain("bulkConfirm") { mutableStateOf<String?>(null) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var togglingId by sectionMemory.retain("togglingId") { mutableStateOf<Int?>(null) }
    var statsNode by sectionMemory.retain("statsNode") { mutableStateOf<PanelNode?>(null) }
    var reorderSaving by sectionMemory.retain("reorderSaving") { mutableStateOf(false) }
    // بررسیِ وضعیت از داخلِ فرمِ ویرایش: (requestId, busy, متنِ نتیجه).
    var statusCheck by sectionMemory.retain("statusCheck") { mutableStateOf<Triple<Long, Boolean, String?>?>(null) }
    val canStats = AdminAccess.can("nodes", "stats")

    /** Core list for the filter and the editor; failure only hides those options. */
    suspend fun loadCores() {
        if (!canReadCores) {
            cores = emptyList()
            return
        }
        PanelCache.get<List<PanelCore>>(PanelCache.coresKey(session))?.let { cores = it }
        if (PanelCache.isFresh(PanelCache.coresKey(session))) return
        try {
            val result = PanelApi.cores(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            cores = result
            PanelCache.put(PanelCache.coresKey(session), result)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // The nodes list already stands; keep any cached cores.
        }
    }

    suspend fun load() {
        val request = ++loadRequest
        refreshing = true
        if (!canRead) {
            nodes = emptyList(); loading = false; refreshing = false; loadError = null
            loadCores()
            return
        }
        try {
            val result = PanelApi.nodesStrict(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest) {
                nodes = result; loadError = null
                PanelCache.put(PanelCache.nodesKey(session), result)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest) {
                val kind = ApiErrorMapper.kindOf(error)
                if (kind == ApiErrorKind.FORBIDDEN || kind == ApiErrorKind.UNAUTHORIZED) nodes = emptyList()
                loadError = ApiErrorMapper.friendly(context, error)
            }
        } finally {
            if (request == loadRequest) {
                loading = false
                refreshing = false
            }
        }
        loadCores()
    }

    fun toggleNode(target: PanelNode) {
        if (togglingId != null || action != null) return
        togglingId = target.id
        val enable = target.status == "disabled"
        scope.launch {
            try {
                PanelApi.setNodeEnabled(session, target.id, enable)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                toast = if (enable) enabledMessage else disabledMessage
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = if (error is NodeWriteUnconfirmedException) appContext.getString(R.string.node_action_unconfirmed)
                else ApiErrorMapper.friendly(appContext, error)
            } finally {
                PanelCache.invalidate(PanelCache.nodesKey(session))
                load()
                togglingId = null
            }
        }
    }

    fun runBulk(actionName: String) {
        // The row action requires a connected node; bulk update skips disconnected ones.
        val ids = if (actionName == "update") {
            nodes.filter { it.id in selectedIds && it.isConnected }.map { it.id }
        } else selectedIds.toList()
        if (ids.isEmpty() || bulkBusy) return
        bulkBusy = true
        scope.launch {
            try {
                PanelApi.bulkNodes(session, actionName, ids)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                toast = bulkSuccessMessage
                selectedIds = selectedIds - ids.toSet()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = if (error is NodeWriteUnconfirmedException) appContext.getString(R.string.node_action_unconfirmed)
                else ApiErrorMapper.friendly(appContext, error)
            } finally {
                PanelCache.invalidate(PanelCache.nodesKey(session))
                load()
                bulkBusy = false
            }
        }
    }

    fun loadEditor(editor: ActiveNodeEditor) {
        model.viewModelScope.launch {
            try {
                val result = PanelApi.nodeSnapshot(editor.session, requireNotNull(editor.nodeId))
                state.finishLoad(editor.requestId, result)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                state.failLoad(editor.requestId, ApiErrorMapper.friendly(appContext, error))
            }
        }
    }

    fun startAction(target: PanelNode, kind: NodeAction, argument: String? = null) {
        val request = state.beginAction(session, target.id, kind) ?: return
        model.viewModelScope.launch {
            try {
                when (kind) {
                    NodeAction.DELETE -> PanelApi.deleteNode(session, target.id)
                    NodeAction.SYNC -> PanelApi.syncNodeUsers(session, target.id)
                    NodeAction.RECONNECT -> PanelApi.reconnectNode(session, target.id)
                    NodeAction.RESET_USAGE -> PanelApi.resetNodeUsage(session, target.id)
                    NodeAction.UPDATE_NODE -> PanelApi.updateNodeSoftware(session, target.id)
                    NodeAction.UPDATE_CORE -> PanelApi.updateNodeCore(session, target.id, requireNotNull(argument))
                    NodeAction.UPDATE_GEOFILES -> PanelApi.updateNodeGeofiles(session, target.id, requireNotNull(argument))
                }
                state.finishAction(request)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = if (error is NodeWriteUnconfirmedException) appContext.getString(R.string.node_action_unconfirmed)
                else ApiErrorMapper.friendly(appContext, error)
                state.finishAction(request, message)
            } finally {
                // A failed or cancelled write may still have reached the panel.
                PanelCache.invalidate(PanelCache.nodesKey(session))
            }
        }
    }

    LaunchedEffect(session, canRead) {
        state.bind(session)
        if (!canRead) {
            load()
        } else {
            val cached = PanelCache.get<List<PanelNode>>(PanelCache.nodesKey(session))
            nodes = cached ?: emptyList()
            loading = cached == null
            if (cached == null || !PanelCache.isFresh(PanelCache.nodesKey(session))) load() else loadCores()
        }
    }
    LaunchedEffect(notice) {
        notice?.let {
            toast = if (it.created) createdMessage else savedMessage
            load()
            state.consumeNotice(it.requestId)
        }
    }
    LaunchedEffect(actionNotice) {
        actionNotice?.let {
            if (it.error != null) banner = it.error
            else toast = when (it.request.action) {
                NodeAction.DELETE -> deletedMessage
                NodeAction.SYNC -> syncedMessage
                NodeAction.RECONNECT -> reconnectedMessage
                NodeAction.RESET_USAGE -> resetMessage
                NodeAction.UPDATE_NODE, NodeAction.UPDATE_CORE, NodeAction.UPDATE_GEOFILES -> maintenanceRequestedMessage
            }
            load()
            state.consumeActionNotice(it.request.requestId)
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) { kotlinx.coroutines.delay(2200); toast = null }
    }

    // Search matches the status as the user reads it (localized label),
    // not only the panel's raw English status value.
    val statusLabels = mapOf(
        "connected" to stringResource(R.string.node_status_connected),
        "connecting" to stringResource(R.string.node_status_connecting),
        "disabled" to stringResource(R.string.disabled),
        "limited" to stringResource(R.string.limited),
        "error" to stringResource(R.string.node_status_error)
    )
    val filtered = remember(nodes, query, statusFilters, coreFilter, cores, statusLabels) {
        nodes.filter { node ->
            nodeMatchesQuery(
                node, query,
                localizedStatus = statusLabels[node.status] ?: node.status,
                coreName = cores.firstOrNull { it.id == node.coreConfigId }?.name
            ) &&
                (statusFilters.isEmpty() || node.status in statusFilters) &&
                (coreFilter == null || node.coreConfigId == coreFilter)
        }
    }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    // Prune against the full list, not the search/filtered one: searching
    // must not destroy a selection made before the query.
    val selectionCapable = canUpdate || canDelete || canReconnect || canUpdateCore
    LaunchedEffect(nodes, selectionCapable) {
        selectedIds = if (selectionCapable) selectedIds intersect nodes.map { it.id }.toSet()
            else emptySet()
    }
    // جابه‌جاییِ نودها با درگ از دستگیرهٔ ردیف (جایگزینِ دیالوگِ ترتیب)؛
    // فقط وقتی فهرست فیلتر نشده — قاعدهٔ خودِ پنل.
    val reorderActive = canUpdate && nodes.size > 1 && query.isBlank() && statusFilters.isEmpty() &&
        coreFilter == null && com.mrm.pgmanager.data.PanelSupport.supportsNodeOrder && selectedIds.isEmpty() && !bulkBusy
    // No dead 48dp grip hole when drag is inactive (single node, search,
    // filter or selection active): the slot exists only with the grip.
    val nodeSlots = InfraSlots(grip = reorderActive, selection = selectionCapable)
    val dragReorder = rememberDragReorder()
    dragReorder.bind(
        indexOfKey = { key -> nodes.indexOfFirst { it.id == key } },
        keyAt = { i -> nodes[i].id },
        count = { nodes.size },
        onMove = { from, to -> nodes = nodes.toMutableList().also { it.add(to, it.removeAt(from)) } },
        onDrop = {
            val orderedIds = nodes.map { it.id }
            reorderSaving = true
            scope.launch {
                try {
                    PanelApi.reorderNodes(session, orderedIds)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    toast = appContext.getString(R.string.st_node_order_saved)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    banner = ApiErrorMapper.friendly(appContext, error)
                } finally {
                    PanelCache.invalidate(PanelCache.nodesKey(session))
                    load()
                    reorderSaving = false
                }
            }
        },
        locked = reorderSaving
    )
    val controlsActive = query.isNotBlank() || statusFilters.isNotEmpty() || coreFilter != null
    val showControls = canRead && (nodes.isNotEmpty() || controlsActive)
    val initialLoading = loading && nodes.isEmpty()
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    // No title row: shell header names the section and carries refresh;
    // Reconnect All lives in the search row overflow. Registered outside
    // the lazy list so scrolling the header away keeps refresh alive.
    RegisterSectionRefresh(
        refreshing = refreshing && nodes.isNotEmpty(),
        onRefresh = if (canRead) ({ scope.launch { loading = nodes.isEmpty(); load() } }) else null
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val readableRows = maxWidth < 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    InfraScrollableContent(
        listTag = "infra_nodes_list",
        refreshing = refreshing && !initialLoading,
        onRefresh = if (canRead) ({ scope.launch { load() } }) else null,
        header = {
        // No column arrangement: each banner carries its gap inside
        // the animated height, so arrival/departure never steps.
        Column(Modifier.fillMaxWidth()) {
            AnimatedInfraBanner(text = if (canRead) toast else null, success = true, bottomSpacing = DsSpacing.Mid)
            AnimatedInfraBanner(text = if (canRead) banner else null, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
            AnimatedInfraBanner(text = if (canRead && nodes.isNotEmpty()) loadError else null, success = false, bottomSpacing = DsSpacing.Mid) { loadError = null }
            val addNode: (() -> Unit)? =
                if (canCreate && action == null && !bulkBusy) ({ state.open(session, null) }) else null
            if (showControls || addNode != null) InfraSearchRow(
                query = query, onQueryChange = { query = it },
                placeholder = stringResource(R.string.node_search),
                showSearch = showControls,
                filterActiveCount = if (showControls) {
                    statusFilters.size + if (coreFilter == null) 0 else 1
                } else null,
                filterTag = "node_filters",
                onToggleFilters = { filtersExpanded = !filtersExpanded },
                onAdd = addNode,
                addLabel = stringResource(R.string.node_create_title),
                overflowActions = if (canRead && canReconnect && nodes.isNotEmpty()) listOf(
                    InfraRowAction(
                        R.string.nodes_reconnect_all,
                        enabled = !reconnectAllBusy && action == null && !bulkBusy
                    ) { reconnectAllConfirm = true }
                ) else emptyList(),
                overflowBusy = reconnectAllBusy,
                overflowTag = "nodes_section_overflow"
            )
            if (showControls) {
                NodeFilterRow(
                    expanded = filtersExpanded,
                    statusFilters = statusFilters,
                    onToggleStatus = { status ->
                        statusFilters = if (status in statusFilters) statusFilters - status else statusFilters + status
                    },
                    cores = cores,
                    coreFilter = coreFilter,
                    onCoreFilter = { coreFilter = it },
                    onClearStatus = { statusFilters = emptySet() },
                    onClear = { statusFilters = emptySet(); coreFilter = null }
                )
            }
            if (canRead && filtered.isNotEmpty() && !readableRows) InfraTableHeader(NODE_COLUMNS, nodeSlots)
        }
    }, overlay = {
            SelectionBarOverlay(visible = canRead && selectedIds.isNotEmpty()) {
                InfraBulkBar(
                    count = selectedIds.size,
                    busy = bulkBusy,
                    allSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds },
                    onSelectAllToggle = {
                        val visible = filtered.map { it.id }.toSet()
                        selectedIds = if (visible.isNotEmpty() && visible.all { it in selectedIds }) {
                            selectedIds - visible
                        } else {
                            selectedIds + visible
                        }
                    },
                    onClose = { selectedIds = emptySet() },
                    actions = buildList {
                        if (canUpdate) add(InfraBulkAction(stringResource(R.string.node_enable), AppIcon.Check, stringResource(R.string.cc_enable)) { bulkConfirm = "enable" })
                        if (canUpdate) add(InfraBulkAction(stringResource(R.string.node_disable), AppIcon.Pause, stringResource(R.string.cc_disable)) { bulkConfirm = "disable" })
                        if (canReconnect) add(InfraBulkAction(stringResource(R.string.node_reconnect), AppIcon.Refresh, stringResource(R.string.node_reconnect)) { bulkConfirm = "reconnect" })
                        if (canUpdate) add(InfraBulkAction(stringResource(R.string.node_reset_usage), AppIcon.Reset, stringResource(R.string.cc_reset_data)) { bulkConfirm = "reset" })
                        if (canUpdateCore && nodes.any { it.id in selectedIds && it.isConnected }) add(InfraBulkAction(stringResource(R.string.node_update_software), AppIcon.Download, stringResource(R.string.node_update_software)) { bulkConfirm = "update" })
                        if (canDelete) add(InfraBulkAction(stringResource(R.string.node_delete), AppIcon.Delete, stringResource(R.string.cc_delete), danger = true) { bulkConfirm = "delete" })
                    }
                )
            }
        }
    ) {
        when {
            accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
                accessState == com.mrm.pgmanager.data.AdminAccessState.Loading -> item(key = "node_access_loading") {
                InfraSkeletonRows(slots = nodeSlots, readable = readableRows, detailLines = 3, modifier = dsStateItem())
            }
            !canRead -> item(key = "node_permission") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.node_read_permission),
                    subtitle = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable else R.string.node_read_permission_hint),
                    icon = AppIcon.Lock
                )
            }
            loading && nodes.isEmpty() -> item(key = "node_loading") {
                InfraSkeletonRows(slots = nodeSlots, readable = readableRows, detailLines = 3, modifier = dsStateItem())
            }
            loadError != null && nodes.isEmpty() -> item(key = "node_error") {
                MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { loading = true; load() } }, message = loadError)
            }
            filtered.isEmpty() && controlsActive -> item(key = "node_no_results") {
                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results), subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                    PGSecondaryButton(stringResource(R.string.clear_filter), onClick = {
                        query = ""; statusFilters = emptySet(); coreFilter = null
                    })
                }
            }
            nodes.isEmpty() -> item(key = "node_empty") {
                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.node_empty), subtitle = stringResource(R.string.node_empty_hint), icon = AppIcon.Storage) {
                    if (canCreate && action == null && !bulkBusy) PGPrimaryButton(
                        stringResource(R.string.node_create_title),
                        onClick = { state.open(session, null) },
                        icon = AppIcon.Add
                    )
                }
            }
            else -> itemsIndexed(filtered, key = { _, item -> item.id }) { index, node ->
                val status = when (node.status) {
                    "connected" -> stringResource(R.string.node_status_connected)
                    "connecting" -> stringResource(R.string.node_status_connecting)
                    "disabled" -> stringResource(R.string.disabled)
                    "limited" -> stringResource(R.string.limited)
                    "error" -> stringResource(R.string.node_status_error)
                    else -> node.status.ifBlank { "—" }
                }
                val onEdit: (() -> Unit)? = if (canUpdate && action == null && !bulkBusy && togglingId == null) ({ state.open(session, node.id)?.let(::loadEditor) }) else null
                val rowActions = buildList {
                        if (onEdit != null) add(InfraRowAction(R.string.infra_modify) { onEdit() })
                        if (canUpdate && action == null && !bulkBusy) {
                            add(InfraRowAction(if (node.isDisabled) R.string.node_enable else R.string.node_disable) { toggleNode(node) })
                        }
                        if (canStats && action == null && !bulkBusy) add(InfraRowAction(R.string.node_stats) { statsNode = node })
                        if (canUpdate && node.isConnected && action == null && !bulkBusy) add(InfraRowAction(R.string.node_sync_users) { syncing = node })
                        if (canReconnect && action == null && !bulkBusy) {
                            add(InfraRowAction(R.string.node_reconnect) { startAction(node, NodeAction.RECONNECT) })
                        }
                        if (canUpdate && action == null && !bulkBusy) {
                            add(InfraRowAction(R.string.node_reset_usage, danger = true) { resetting = node })
                        }
                        if (canUpdateCore && node.isConnected && action == null && !bulkBusy) {
                            add(InfraRowAction(R.string.node_update_software) { updating = node })
                            add(InfraRowAction(R.string.node_update_core) { maintenance = node to NodeAction.UPDATE_CORE })
                            add(InfraRowAction(R.string.node_update_geofiles) { maintenance = node to NodeAction.UPDATE_GEOFILES })
                        }
                        if (canDelete && action == null && !bulkBusy) add(InfraRowAction(R.string.node_delete, danger = true) { deleting = node })
                    }
                val grip: (@Composable () -> Unit)? = if (reorderActive) {
                    {
                        ReorderGripHandle(
                            dragReorder.handleModifier(node.id),
                            onMoveUp = { dragReorder.moveBy(node.id, -1) },
                            onMoveDown = { dragReorder.moveBy(node.id, 1) },
                            canMoveUp = dragReorder.canMove(node.id, -1),
                            canMoveDown = dragReorder.canMove(node.id, 1),
                            enabled = !reorderSaving
                        )
                    }
                } else null
                val toggleSelect: (() -> Unit)? = if (nodeSlots.selection) ({
                    selectedIds = if (node.id in selectedIds) selectedIds - node.id else selectedIds + node.id
                }) else null
                val dotColor = when (node.status) {
                    "connected" -> DsSemantic.Success
                    "error" -> DsSemantic.Danger
                    "connecting", "limited" -> DsSemantic.Warning
                    else -> theme.mutedColor
                }
                Box(dsAnimateItem().listIntro(requireNotNull(intro), index).then(dragReorder.itemModifier(node.id))) {
                    if (readableRows) {
                        InfraReadableRow(
                            name = node.name,
                            lines = nodeDetailLines(node, includeAddress = true),
                            dot = dotColor, dotDescription = status,
                            muted = node.isDisabled,
                            busy = action?.nodeId == node.id || togglingId == node.id,
                            actions = rowActions, onEdit = onEdit,
                            selected = node.id in selectedIds, onToggleSelect = toggleSelect, selectionEnabled = !bulkBusy,
                            dragHandle = grip, slots = nodeSlots,
                            rowTag = "node_card_${node.id}", fullWidthDetails = true,
                            statusChip = status, statusChipColor = dotColor,
                            detailsGrid = true,
                            footer = { NodeUsageBar(node) }
                        )
                    } else {
                        InfraTableRow(
                            columns = NODE_COLUMNS, name = node.name,
                            cells = listOf(node.address.ifBlank { "—" }, status),
                            dragHandle = grip,
                            dot = dotColor,
                            dotDescription = status,
                            muted = node.isDisabled,
                            busy = action?.nodeId == node.id || togglingId == node.id,
                            footer = { NodeDetailGrid(node, includeAddress = false) },
                            selected = node.id in selectedIds,
                            onToggleSelect = toggleSelect,
                            selectionEnabled = !bulkBusy,
                            actions = rowActions, onEdit = onEdit, slots = nodeSlots
                        )
                    }
                }
            }
        }
    }
    }

    active?.takeIf { if (it.nodeId == null) canCreate else canRead && canUpdate }?.let { editor ->
        NodeEditorDialog(editor = editor, onDraftChange = { state.update(editor.requestId, it) },
            onRetry = { state.beginLoad(editor.requestId)?.let(::loadEditor) },
            coreOptions = cores.map { it.id.toString() to it.name },
            statusCheckBusy = statusCheck?.takeIf { it.first == editor.requestId }?.second == true,
            statusCheckResult = statusCheck?.takeIf { it.first == editor.requestId }?.third,
            onCheckStatus = editor.nodeId?.let { nodeId ->
                {
                    statusCheck = Triple(editor.requestId, true, null)
                    scope.launch {
                        try {
                            val snap = PanelApi.nodeSnapshot(session, nodeId)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val label = when (snap.status) {
                                "connected" -> appContext.getString(R.string.node_status_connected)
                                "connecting" -> appContext.getString(R.string.node_status_connecting)
                                "disabled" -> appContext.getString(R.string.disabled)
                                "limited" -> appContext.getString(R.string.limited)
                                "error" -> appContext.getString(R.string.node_status_error)
                                else -> snap.status.ifBlank { "—" }
                            }
                            val message = nodes.firstOrNull { it.id == nodeId }?.message?.takeIf { it.isNotBlank() }
                            statusCheck = Triple(editor.requestId, false,
                                appContext.getString(R.string.node_status) + ": " + label + (message?.let { " — $it" } ?: ""))
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            statusCheck = Triple(editor.requestId, false, ApiErrorMapper.friendly(appContext, error))
                        }
                    }
                }
            },
            onDismiss = { state.dismiss(editor.requestId) }, onSave = save@ {
                val operation = state.beginSave(editor.requestId) ?: return@save
                model.viewModelScope.launch {
                    try {
                        val draft = requireNotNull(operation.draft)
                        if (operation.nodeId == null) PanelApi.createNode(operation.session, draft)
                        else PanelApi.modifyNode(operation.session, requireNotNull(operation.initial), draft)
                        state.finishSave(operation.requestId)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        val blocked = error is NodeWriteUnconfirmedException || error is NodeEditConflictException
                        val message = when (error) {
                            is NodeWriteUnconfirmedException -> appContext.getString(R.string.node_action_unconfirmed)
                            is NodeEditConflictException -> appContext.getString(R.string.node_edit_conflict)
                            is IllegalArgumentException -> appContext.getString(R.string.node_edit_rejected)
                            else -> ApiErrorMapper.friendly(appContext, error)
                        }
                        state.failSave(operation.requestId, message, blocked)
                    } finally {
                        // Invalidate even if the tab was left or the write's outcome is unknown.
                        PanelCache.invalidate(PanelCache.nodesKey(operation.session))
                    }
                }
            })
    }
    if (reconnectAllConfirm && canReconnect) {
        ConfirmActionDialog(
            title = stringResource(R.string.nodes_reconnect_all),
            message = stringResource(R.string.nodes_reconnect_all_confirm),
            confirmLabel = stringResource(R.string.nodes_reconnect_all),
            onDismiss = { reconnectAllConfirm = false },
            onConfirm = {
                reconnectAllConfirm = false
                if (bulkBusy || reconnectAllBusy) return@ConfirmActionDialog
                reconnectAllBusy = true
                scope.launch {
                    try {
                        PanelApi.reconnectAllNodes(session)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        toast = appContext.getString(R.string.nodes_reconnected_all)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        banner = ApiErrorMapper.friendly(appContext, error)
                    }
                    load()
                    reconnectAllBusy = false
                }
            }
        )
    }
    deleting?.takeIf { canRead && canDelete }?.let { target -> ConfirmActionDialog(
        title = stringResource(R.string.node_delete), message = stringResource(R.string.node_delete_confirm, target.name),
        confirmLabel = stringResource(R.string.node_delete), danger = true,
        onDismiss = { deleting = null }, onConfirm = { deleting = null; startAction(target, NodeAction.DELETE) }
    ) }
    syncing?.takeIf { canRead && canUpdate }?.let { target -> ConfirmActionDialog(
        title = stringResource(R.string.node_sync_users), message = stringResource(R.string.node_sync_confirm, target.name),
        confirmLabel = stringResource(R.string.node_sync_users),
        onDismiss = { syncing = null }, onConfirm = { syncing = null; startAction(target, NodeAction.SYNC) }
    ) }
    resetting?.takeIf { canRead && canUpdate }?.let { target -> ConfirmActionDialog(
        title = stringResource(R.string.node_reset_usage), message = stringResource(R.string.node_reset_usage_confirm, target.name),
        confirmLabel = stringResource(R.string.node_reset_usage), danger = true,
        onDismiss = { resetting = null }, onConfirm = { resetting = null; startAction(target, NodeAction.RESET_USAGE) }
    ) }
    updating?.takeIf { canRead && canUpdateCore }?.let { target -> ConfirmActionDialog(
        title = stringResource(R.string.node_update_software), message = stringResource(R.string.node_update_software_confirm, target.name),
        confirmLabel = stringResource(R.string.node_update_software),
        onDismiss = { updating = null }, onConfirm = { updating = null; startAction(target, NodeAction.UPDATE_NODE) }
    ) }
    maintenance?.takeIf { canRead && canUpdateCore }?.let { (target, kind) -> NodeMaintenanceDialog(
        nodeName = target.name, action = kind, onDismiss = { maintenance = null },
        onConfirm = { argument -> maintenance = null; startAction(target, kind, argument) }
    ) }
    bulkConfirm?.takeIf { actionName ->
        canRead && when (actionName) {
            "delete" -> canDelete
            "reconnect" -> canReconnect
            "update" -> canUpdateCore
            else -> canUpdate
        }
    }?.let { actionName ->
        val labelRes = when (actionName) {
            "delete" -> R.string.node_delete
            "disable" -> R.string.node_disable
            "enable" -> R.string.node_enable
            "reset" -> R.string.node_reset_usage
            "reconnect" -> R.string.node_reconnect
            else -> R.string.node_update_software
        }
        val titleRes = when (actionName) {
            "delete" -> R.string.node_bulk_delete_title
            "disable" -> R.string.node_bulk_disable_title
            "enable" -> R.string.node_bulk_enable_title
            "reset" -> R.string.node_bulk_reset_title
            "reconnect" -> R.string.node_bulk_reconnect_title
            else -> R.string.node_bulk_update_title
        }
        ConfirmActionDialog(
            title = stringResource(titleRes),
            message = (if (actionName == "update") {
                val connected = nodes.count { it.id in selectedIds && it.isConnected }
                stringResource(R.string.node_bulk_update_confirm, connected, selectedIds.size - connected)
            } else stringResource(R.string.node_bulk_confirm, selectedIds.size)) +
                infraBulkPreview(nodes.filter {
                    it.id in selectedIds && (actionName != "update" || it.isConnected)
                }.map { it.name }),
            confirmLabel = stringResource(labelRes), danger = actionName == "delete" || actionName == "reset",
            onDismiss = { bulkConfirm = null },
            onConfirm = { bulkConfirm = null; runBulk(actionName) }
        )
    }
    // Permission loss unmounts the sheet and clears the retained target,
    // so it cannot resurrect when permission returns.
    LaunchedEffect(canRead, canStats) {
        if (!canRead || !canStats) statsNode = null
    }
    statsNode?.takeIf { canRead && canStats }?.let { target ->
        NodeOnlineStatsDialog(session = session, node = target, onDismiss = { statsNode = null })
    }
}

/**
 * Node search match: name, address, core name, the raw panel status and
 * its localized label (a Persian user searching «متصل» must find connected
 * nodes, not only someone typing "connected").
 */
internal fun nodeMatchesQuery(
    node: PanelNode, query: String, localizedStatus: String, coreName: String?
): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return node.name.contains(q, true) || node.address.contains(q, true) ||
        node.status.contains(q, true) || localizedStatus.contains(q, true) ||
        coreName?.contains(q, true) == true
}

/** Lifetime is shown only when it says something Traffic used does not. */
internal fun nodeShowLifetime(used: Long, lifetime: Long): Boolean =
    lifetime > 0 && lifetime != used

/**
 * Node card detail cells for the 2-column grid, in pair order:
 * Node Address | Traffic used, Core | Node versions, Upload | Download,
 * then Lifetime only when it differs from Traffic used. No Status cell —
 * the chip beside the name already carries it.
 */
@Composable
internal fun nodeDetailLines(node: PanelNode, includeAddress: Boolean): List<InfraInfoLine> {
    val used = node.uplink + node.downlink
    val lifetime = node.lifetimeUplink + node.lifetimeDownlink
    val hasUsage = used > 0 || node.dataLimit > 0 || lifetime > 0
    val hasVersions = !node.xrayVersion.isNullOrBlank() || !node.nodeVersion.isNullOrBlank()
    return buildList {
        if (includeAddress) add(InfraInfoLine(
            stringResource(R.string.node_address), node.address.ifBlank { "—" },
            tag = "node_address_${node.id}"
        ))
        if (hasUsage) {
            val usedText = com.mrm.pgmanager.utils.formatBytes(used) +
                if (node.dataLimit > 0) " / " + com.mrm.pgmanager.utils.formatBytes(node.dataLimit) else ""
            add(InfraInfoLine(stringResource(R.string.node_traffic_used), usedText))
        }
        if (hasVersions) {
            add(InfraInfoLine(
                stringResource(R.string.node_ver_core),
                node.xrayVersion?.takeIf { it.isNotBlank() } ?: "—"
            ))
            add(InfraInfoLine(
                stringResource(R.string.node_ver_node),
                node.nodeVersion?.takeIf { it.isNotBlank() } ?: "—"
            ))
        }
        if (hasUsage) {
            add(InfraInfoLine(
                stringResource(R.string.upload),
                com.mrm.pgmanager.utils.formatBytes(node.uplink)
            ))
            add(InfraInfoLine(
                stringResource(R.string.download),
                com.mrm.pgmanager.utils.formatBytes(node.downlink)
            ))
            if (nodeShowLifetime(used, lifetime)) add(InfraInfoLine(
                stringResource(R.string.node_lifetime),
                com.mrm.pgmanager.utils.formatBytes(lifetime)
            ))
        }
    }
}

/** Wide-table footer: the same detail grid (address/status are columns). */
@Composable
internal fun NodeDetailGrid(node: PanelNode, includeAddress: Boolean) {
    val lines = nodeDetailLines(node, includeAddress)
    if (lines.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        InfraInfoGrid(lines)
        NodeUsageBar(node)
    }
}

/** Data-limit usage bar; nothing when the node has no limit. */
@Composable
internal fun NodeUsageBar(node: PanelNode) {
    val theme = LocalThemeState.current
    if (node.dataLimit <= 0) return
    val used = node.uplink + node.downlink
    val progress = userTrafficProgress(used, node.dataLimit)
    val fraction = progress.fraction
    val barColor = progress.band.colorOn(theme.cardSurfaceColor)
    PGProgressBar(
        progress = fraction,
        modifier = Modifier.fillMaxWidth(),
        track = theme.mutedColor.copy(alpha = 0.18f),
        fill = barColor,
        introKey = "node:${node.id}:${node.name}",
        introFill = if (progress.band == UsageBand.GREEN) null
            else UsageBand.GREEN.colorOn(theme.cardSurfaceColor)
    )
}

/** فیلترهای پنل: چیپ‌های وضعیت (چندانتخابی) + انتخابِ کور. */
@Composable
internal fun NodeFilterRow(
    expanded: Boolean,
    statusFilters: Set<String>,
    onToggleStatus: (String) -> Unit,
    cores: List<com.mrm.pgmanager.data.model.PanelCore>,
    coreFilter: Int?,
    onCoreFilter: (Int?) -> Unit,
    onClearStatus: () -> Unit,
    onClear: () -> Unit
) {
    val statuses = listOf(
        "connected" to R.string.node_status_connected,
        "connecting" to R.string.node_status_connecting,
        "error" to R.string.node_status_error,
        "disabled" to R.string.disabled,
        "limited" to R.string.limited
    )
    val theme = LocalThemeState.current
    InventoryFilterPanel(activeCount = statusFilters.size + if (coreFilter == null) 0 else 1,
        onClear = onClear, tag = "node_filters", expanded = expanded) {
    Column(Modifier.fillMaxWidth().testTag("node_filters"), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        Text(stringResource(R.string.node_status), fontSize = DsFont.Body,
            fontWeight = FontWeight.SemiBold, color = theme.inkColor)
        PGWrapRow(
            modifier = Modifier.fillMaxWidth().testTag("node_status_filters"),
            horizontalGap = DsSpacing.Sm, verticalGap = DsSpacing.Xs
        ) {
            PGFilterChip(
                label = stringResource(R.string.node_filter_all_statuses),
                selected = statusFilters.isEmpty(), onClick = onClearStatus,
                modifier = Modifier.heightIn(min = 48.dp)
            )
            statuses.forEach { (value, labelRes) ->
                PGFilterChip(
                    label = stringResource(labelRes), selected = value in statusFilters,
                    onClick = { onToggleStatus(value) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
        if (cores.isNotEmpty() || coreFilter != null) {
            var pickerOpen by remember { mutableStateOf(false) }
            val coreName = if (coreFilter == null) stringResource(R.string.node_filter_all_cores)
                else cores.firstOrNull { it.id == coreFilter }?.name
                    ?: stringResource(R.string.node_filter_core_unknown, coreFilter)
            PGSecondaryButton(
                text = stringResource(R.string.node_filter_core_label, coreName),
                icon = AppIcon.Tune, onClick = { pickerOpen = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("node_core_filter")
            )
            if (pickerOpen) {
                OptionPickerDialog(
                    title = stringResource(R.string.node_filter_all_cores),
                    onDismiss = { pickerOpen = false }
                ) {
                    PickerOptionRow(label = stringResource(R.string.node_filter_all_cores), selected = coreFilter == null) {
                        pickerOpen = false; onCoreFilter(null)
                    }
                    cores.forEach { core ->
                        PickerOptionRow(label = core.name, selected = coreFilter == core.id) {
                            pickerOpen = false; onCoreFilter(core.id)
                        }
                    }
                }
            }
        }
    }
}
}
