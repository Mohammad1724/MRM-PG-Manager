package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.NodeEditConflictException
import com.mrm.pgmanager.data.api.NodeWriteUnconfirmedException
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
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
internal fun NodesSection(session: Session, sectionTabs: @Composable () -> Unit) {
    key(session) { NodesSectionContent(session, sectionTabs) }
}

@Composable
private fun NodesSectionContent(session: Session, sectionTabs: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appContext = context.applicationContext.createConfigurationContext(context.resources.configuration)
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()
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
    // کش‌اول، هم‌الگو با بقیهٔ بخش‌های زیرساخت (هاست/کور): اگر کشِ تازه هست
    // همان را نشان بده و شبکه را فقط وقتی صدا بزن که کش کهنه/غایب است.
    var nodes by remember(session) {
        mutableStateOf(PanelCache.get<List<PanelNode>>(PanelCache.nodesKey(session)) ?: emptyList())
    }
    var loading by remember(session) {
        mutableStateOf(PanelCache.get<List<PanelNode>>(PanelCache.nodesKey(session)) == null)
    }
    var loadError by remember(session) { mutableStateOf<String?>(null) }
    var query by remember(session) { mutableStateOf("") }
    var banner by remember(session) { mutableStateOf<String?>(null) }
    var toast by remember(session) { mutableStateOf<String?>(null) }
    var deleting by remember(session) { mutableStateOf<PanelNode?>(null) }
    var syncing by remember(session) { mutableStateOf<PanelNode?>(null) }
    var resetting by remember(session) { mutableStateOf<PanelNode?>(null) }
    var updating by remember(session) { mutableStateOf<PanelNode?>(null) }
    var maintenance by remember(session) { mutableStateOf<Pair<PanelNode, NodeAction>?>(null) }
    var reconnectAllConfirm by remember(session) { mutableStateOf(false) }
    var reconnectAllBusy by remember(session) { mutableStateOf(false) }
    var loadRequest by remember(session) { mutableStateOf(0L) }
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
    var statusFilters by remember(session) { mutableStateOf<Set<String>>(emptySet()) }
    var coreFilter by remember(session) { mutableStateOf<Int?>(null) }
    val cores = PanelCache.get<List<com.mrm.pgmanager.data.model.PanelCore>>(PanelCache.coresKey(session)) ?: emptyList()
    // انتخابِ گروهی و عملیاتِ bulk.
    var selecting by remember(session) { mutableStateOf(false) }
    var selectedIds by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by remember(session) { mutableStateOf<String?>(null) }
    var bulkBusy by remember(session) { mutableStateOf(false) }
    var togglingId by remember(session) { mutableStateOf<Int?>(null) }
    var statsNode by remember(session) { mutableStateOf<PanelNode?>(null) }
    var orderOpen by remember(session) { mutableStateOf(false) }
    // بررسیِ وضعیت از داخلِ فرمِ ویرایش: (requestId, busy, متنِ نتیجه).
    var statusCheck by remember(session) { mutableStateOf<Triple<Long, Boolean, String?>?>(null) }
    val canStats = AdminAccess.can("nodes", "stats")

    suspend fun load() {
        val request = ++loadRequest
        if (!canRead) {
            nodes = emptyList(); loading = false; loadError = null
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
            if (request == loadRequest) loading = false
        }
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
                togglingId = null
                load()
            }
        }
    }

    fun runBulk(actionName: String) {
        val ids = selectedIds.toList()
        if (ids.isEmpty() || bulkBusy) return
        bulkBusy = true
        scope.launch {
            try {
                PanelApi.bulkNodes(session, actionName, ids)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                toast = bulkSuccessMessage
                selecting = false
                selectedIds = emptySet()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = if (error is NodeWriteUnconfirmedException) appContext.getString(R.string.node_action_unconfirmed)
                else ApiErrorMapper.friendly(appContext, error)
            } finally {
                PanelCache.invalidate(PanelCache.nodesKey(session))
                bulkBusy = false
                load()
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
        if (!PanelCache.isFresh(PanelCache.nodesKey(session))) {
            loading = canRead
            load()
        } else {
            loading = false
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

    val filtered = remember(nodes, query, statusFilters, coreFilter) {
        val q = query.trim()
        nodes.filter { node ->
            (q.isEmpty() || node.name.contains(q, true) || node.address.contains(q, true)) &&
                (statusFilters.isEmpty() || node.status in statusFilters) &&
                (coreFilter == null || node.coreConfigId == coreFilter)
        }
    }
    InfraScrollableContent(listTag = "infra_nodes_list", header = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
            sectionTabs()
            InfraSectionHeader(
                title = stringResource(R.string.nodes), subtitle = stringResource(R.string.node_management_hint),
                count = if (canRead) nodes.size else null,
                onRefresh = { if (canRead) scope.launch { loading = nodes.isEmpty(); load() } },
                onAdd = if (canCreate && action == null) ({ state.open(session, null) }) else null,
                addLabel = stringResource(R.string.node_create_title)
            )
            if (canReconnect && nodes.isNotEmpty()) {
                PGSecondaryButton(
                    stringResource(R.string.nodes_reconnect_all),
                    onClick = { reconnectAllConfirm = true },
                    enabled = !reconnectAllBusy && action == null
                )
            }
            if (nodes.isNotEmpty() && !selecting) {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    if (canUpdate && nodes.size > 1 && com.mrm.pgmanager.data.PanelSupport.supportsNodeOrder) {
                        PGSecondaryButton(
                            stringResource(R.string.st_node_order_title),
                            onClick = { orderOpen = true },
                            enabled = action == null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PGSecondaryButton(
                        stringResource(R.string.node_select),
                        onClick = { selecting = true; selectedIds = emptySet() },
                        enabled = action == null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (selecting) {
                NodeBulkBar(
                    count = selectedIds.size,
                    busy = bulkBusy,
                    canUpdate = canUpdate, canDelete = canDelete, canReconnect = canReconnect,
                    onAction = { bulkConfirm = it },
                    onClose = { selecting = false; selectedIds = emptySet() }
                )
            }
            toast?.let { InfraBanner(it, success = true) }
            banner?.let { InfraBanner(it, success = false) { banner = null } }
            if (nodes.isNotEmpty()) loadError?.let { InfraBanner(it, success = false) { loadError = null } }
            if (nodes.isNotEmpty()) PGSearchBar(query, onQueryChange = { query = it }, placeholder = stringResource(R.string.node_search))
            if (nodes.isNotEmpty()) {
                NodeFilterRow(
                    statusFilters = statusFilters,
                    onToggleStatus = { status ->
                        statusFilters = if (status in statusFilters) statusFilters - status else statusFilters + status
                    },
                    cores = cores,
                    coreFilter = coreFilter,
                    onCoreFilter = { coreFilter = it }
                )
            }
            if (filtered.isNotEmpty()) InfraTableHeader(NODE_COLUMNS)
        }
    }) {
        when {
            accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
                accessState == com.mrm.pgmanager.data.AdminAccessState.Loading -> item(key = "node_access_loading") {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    MrmBusyIndicator(color = theme.accentPrimary, size = 40.dp, strokeWidth = 2.5.dp)
                }
            }
            !canRead -> item(key = "node_permission") {
                MrmEmptyState(
                    title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.node_read_permission),
                    subtitle = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable else R.string.node_read_permission_hint),
                    icon = AppIcon.Lock
                )
            }
            loading && nodes.isEmpty() -> item(key = "node_loading") {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    MrmBusyIndicator(color = theme.accentPrimary, size = 40.dp, strokeWidth = 2.5.dp)
                }
            }
            loadError != null && nodes.isEmpty() -> item(key = "node_error") {
                MrmErrorState(onRetry = { scope.launch { loading = true; load() } }, message = loadError)
            }
            nodes.isEmpty() -> item(key = "node_empty") {
                MrmEmptyState(title = stringResource(R.string.node_empty), subtitle = stringResource(R.string.node_empty_hint), icon = AppIcon.Storage)
            }
            filtered.isEmpty() -> item(key = "node_no_results") {
                MrmEmptyState(title = stringResource(R.string.no_results), subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                    PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" })
                }
            }
            else -> itemsIndexed(filtered, key = { _, item -> item.id }) { _, node ->
                val status = when (node.status) {
                    "connected" -> stringResource(R.string.node_status_connected)
                    "connecting" -> stringResource(R.string.node_status_connecting)
                    "disabled" -> stringResource(R.string.disabled)
                    "limited" -> stringResource(R.string.limited)
                    "error" -> stringResource(R.string.node_status_error)
                    else -> node.status.ifBlank { "—" }
                }
                val onEdit: (() -> Unit)? = if (canUpdate && action == null && !selecting) ({ state.open(session, node.id)?.let(::loadEditor) }) else null
                InfraTableRow(
                    columns = NODE_COLUMNS, name = node.name, cells = listOf(node.address.ifBlank { "—" }, status),
                    dot = if (node.isConnected) DsSemantic.Success else if (node.status == "error") DsSemantic.Danger else null,
                    muted = node.isDisabled,
                    busy = action?.nodeId == node.id || togglingId == node.id,
                    footer = { NodeVersionUsageFooter(node) },
                    selected = if (selecting) node.id in selectedIds else null,
                    onToggleSelect = {
                        selectedIds = if (node.id in selectedIds) selectedIds - node.id else selectedIds + node.id
                    },
                    actions = buildList {
                        if (onEdit != null) add(InfraRowAction(R.string.qa_edit) { onEdit() })
                        if (canUpdate && action == null) {
                            add(InfraRowAction(if (node.isDisabled) R.string.node_enable else R.string.node_disable) { toggleNode(node) })
                        }
                        if (canStats && action == null) add(InfraRowAction(R.string.node_stats) { statsNode = node })
                        if (canUpdate && node.isConnected && action == null) add(InfraRowAction(R.string.node_sync_users) { syncing = node })
                        if (canReconnect && action == null) {
                            add(InfraRowAction(R.string.node_reconnect) { startAction(node, NodeAction.RECONNECT) })
                        }
                        if (canUpdate && action == null) {
                            add(InfraRowAction(R.string.node_reset_usage, danger = true) { resetting = node })
                        }
                        if (canUpdateCore && node.isConnected && action == null) {
                            add(InfraRowAction(R.string.node_update_software) { updating = node })
                            add(InfraRowAction(R.string.node_update_core) { maintenance = node to NodeAction.UPDATE_CORE })
                            add(InfraRowAction(R.string.node_update_geofiles) { maintenance = node to NodeAction.UPDATE_GEOFILES })
                        }
                        if (canDelete && action == null) add(InfraRowAction(R.string.node_delete, danger = true) { deleting = node })
                    }, onEdit = onEdit
                )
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
    bulkConfirm?.let { actionName ->
        val labelRes = when (actionName) {
            "delete" -> R.string.node_delete
            "disable" -> R.string.node_disable
            "enable" -> R.string.node_enable
            "reset" -> R.string.node_reset_usage
            "reconnect" -> R.string.node_reconnect
            else -> R.string.node_update_software
        }
        ConfirmActionDialog(
            title = stringResource(labelRes),
            message = stringResource(R.string.node_bulk_confirm, selectedIds.size),
            confirmLabel = stringResource(labelRes), danger = actionName == "delete" || actionName == "reset",
            onDismiss = { bulkConfirm = null },
            onConfirm = { bulkConfirm = null; runBulk(actionName) }
        )
    }
    statsNode?.takeIf { canStats }?.let { target ->
        NodeOnlineStatsDialog(session = session, node = target, onDismiss = { statsNode = null })
    }
    if (orderOpen && canUpdate && nodes.size > 1) {
        com.mrm.pgmanager.ui.dialogs.NodeOrderDialog(
            nodes = nodes,
            onDismiss = { orderOpen = false },
            onSave = { ordered ->
                orderOpen = false
                scope.launch {
                    try {
                        PanelApi.reorderNodes(session, ordered)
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
                    }
                }
            }
        )
    }
}

/** نسخهٔ کور/نود + مصرفِ نود، هم‌محتوای ستون‌های «نسخه» و «مصرف» پنل — در فوترِ کارتِ ردیف. */
@Composable
private fun NodeVersionUsageFooter(node: PanelNode) {
    val theme = LocalThemeState.current
    val used = node.uplink + node.downlink
    val lifetime = node.lifetimeUplink + node.lifetimeDownlink
    val hasVersion = !node.xrayVersion.isNullOrBlank() || !node.nodeVersion.isNullOrBlank()
    val hasUsage = used > 0 || node.dataLimit > 0 || lifetime > 0
    if (!hasVersion && !hasUsage) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (hasVersion) {
            val parts = buildList {
                node.xrayVersion?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.node_ver_core) + " " + it) }
                node.nodeVersion?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.node_ver_node) + " " + it) }
            }
            androidx.compose.material3.Text(
                parts.joinToString("  ·  "),
                fontSize = 10.sp, color = theme.mutedColor,
                style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
            )
        }
        if (hasUsage) {
            if (node.dataLimit > 0) {
                val fraction = (used.toDouble() / node.dataLimit.toDouble()).coerceIn(0.0, 1.0).toFloat()
                val barColor = when {
                    fraction >= 0.9f -> DsSemantic.Danger
                    fraction >= 0.7f -> DsSemantic.Warning
                    else -> DsSemantic.Success
                }
                Box(
                    Modifier.fillMaxWidth().height(4.dp).clip(DsRadius.Full)
                        .background(theme.mutedColor.copy(alpha = 0.18f))
                ) {
                    Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(DsRadius.Full).background(barColor))
                }
            }
            val usageText = buildString {
                append(com.mrm.pgmanager.utils.formatBytes(used))
                if (node.dataLimit > 0) append(" / ").append(com.mrm.pgmanager.utils.formatBytes(node.dataLimit))
                if (lifetime > 0) append("  ·  ").append(stringResource(R.string.node_lifetime)).append(" ")
                    .append(com.mrm.pgmanager.utils.formatBytes(lifetime))
                if (node.uplink > 0 || node.downlink > 0) {
                    append("  ·  ↑ ").append(com.mrm.pgmanager.utils.formatBytes(node.uplink))
                    append("  ↓ ").append(com.mrm.pgmanager.utils.formatBytes(node.downlink))
                }
            }
            androidx.compose.material3.Text(usageText, fontSize = 10.sp, color = theme.mutedColor)
        }
    }
}

/** فیلترهای پنل: چیپ‌های وضعیت (چندانتخابی) + انتخابِ کور. */
@Composable
private fun NodeFilterRow(
    statusFilters: Set<String>,
    onToggleStatus: (String) -> Unit,
    cores: List<com.mrm.pgmanager.data.model.PanelCore>,
    coreFilter: Int?,
    onCoreFilter: (Int?) -> Unit
) {
    val statuses = listOf(
        "connected" to R.string.node_status_connected,
        "connecting" to R.string.node_status_connecting,
        "error" to R.string.node_status_error,
        "disabled" to R.string.disabled,
        "limited" to R.string.limited
    )
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        statuses.forEach { (value, labelRes) ->
            NodeFilterChip(
                label = stringResource(labelRes),
                selected = value in statusFilters,
                onClick = { onToggleStatus(value) }
            )
        }
        if (cores.isNotEmpty()) {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                NodeFilterChip(
                    label = coreFilter?.let { id -> cores.firstOrNull { it.id == id }?.name } ?: stringResource(R.string.node_filter_all_cores),
                    selected = coreFilter != null,
                    onClick = { menuOpen = true }
                )
                com.mrm.pgmanager.ui.designsystem.AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { androidx.compose.material3.Text(stringResource(R.string.node_filter_all_cores), fontSize = 12.sp) },
                        onClick = { menuOpen = false; onCoreFilter(null) }
                    )
                    cores.forEach { core ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { androidx.compose.material3.Text(core.name, fontSize = 12.sp) },
                            onClick = { menuOpen = false; onCoreFilter(core.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        Modifier.clip(DsRadius.Full)
            .background(if (selected) theme.accentPrimary else theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, if (selected) theme.accentPrimary else theme.borderColor), DsRadius.Full)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        androidx.compose.material3.Text(
            label, fontSize = 11.sp,
            color = if (selected) theme.onAccent else theme.mutedColor
        )
    }
}

/** نوارِ عملیاتِ گروهی وقتی حالتِ انتخاب فعال است. */
@Composable
private fun NodeBulkBar(
    count: Int,
    busy: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canReconnect: Boolean,
    onAction: (String) -> Unit,
    onClose: () -> Unit
) {
    val theme = LocalThemeState.current
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            androidx.compose.material3.Text(
                stringResource(R.string.node_selected_fmt, count),
                fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = theme.inkColor, modifier = Modifier.weight(1f)
            )
            InfraIconButton(icon = AppIcon.Close, description = stringResource(R.string.cd_close), tint = theme.inkColor, onClick = onClose)
        }
        if (count > 0) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                if (canUpdate) NodeFilterChip(stringResource(R.string.node_enable), selected = false) { if (!busy) onAction("enable") }
                if (canUpdate) NodeFilterChip(stringResource(R.string.node_disable), selected = false) { if (!busy) onAction("disable") }
                if (canReconnect) NodeFilterChip(stringResource(R.string.node_reconnect), selected = false) { if (!busy) onAction("reconnect") }
                if (canUpdate) NodeFilterChip(stringResource(R.string.node_reset_usage), selected = false) { if (!busy) onAction("reset") }
                if (canUpdate) NodeFilterChip(stringResource(R.string.node_update_software), selected = false) { if (!busy) onAction("update") }
                if (canDelete) NodeFilterChip(stringResource(R.string.node_delete), selected = false) { if (!busy) onAction("delete") }
            }
        }
    }
}
