package com.mrm.pgmanager.ui.screens
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.HostSecurity
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.SelectionBarOverlay
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * سه ستونِ پنل + اولویت. سرتیتر و هر ردیف همین لیست را می‌گیرند، پس لبهٔ
 * چپِ ستون‌ها در همهٔ سطرها یکی است (کارتِ قبلی جهتِ هر متن را خودش می‌گذاشت).
 */
private val HOST_COLUMNS = listOf(
    InfraColumn(R.string.col_name, 1f),
    InfraColumn(R.string.col_address, 0.78f),
    InfraColumn(R.string.col_inbound, 0.72f),
    InfraColumn(R.string.col_priority, 0.30f)
)

/** Host list and actions. The editor performs a guarded full-body update. */
@Composable
internal fun HostsSection(session: Session) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val theme = LocalThemeState.current
    val memory: SessionMemory = viewModel()
    val sectionMemory = memory.bucket("panel-hosts")
    val scope = sectionMemory.scope
    val editorModel: HostEditorViewModel = viewModel()
    val editor = editorModel.state
    val editorSnapshot by editor.snapshot.collectAsState()
    val activeEditor = editorSnapshot.active?.takeIf { it.session == session }
    val saveNotice = editorSnapshot.notice?.takeIf { it.session == session }

    val hostsKey = PanelCache.hostsKey(session)
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canRead = com.mrm.pgmanager.data.AdminAccess.can("hosts", "read")
    // Only restore cached data after this session's read permission is verified (cf. Cores).
    var hosts by sectionMemory.retain("hosts") { mutableStateOf(emptyList<PanelHost>()) }
    var loading by sectionMemory.retain("loading") { mutableStateOf(true) }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<PanelHost?>(null) }
    var busyId by sectionMemory.retain("busyId") { mutableStateOf<Int?>(null) }
    var statusFilters by sectionMemory.retain("statusFilters") { mutableStateOf<Set<String>>(emptySet()) }
    var tagFilters by sectionMemory.retain("tagFilters") { mutableStateOf<Set<String>>(emptySet()) }
    var securityFilter by sectionMemory.retain("securityFilter") { mutableStateOf<String?>(null) }
    var disabledFilter by sectionMemory.retain("disabledFilter") { mutableStateOf<Boolean?>(null) }
    var selectedIds by sectionMemory.retain("selectedIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by sectionMemory.retain("bulkConfirm") { mutableStateOf<String?>(null) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    var reorderSaving by sectionMemory.retain("reorderSaving") { mutableStateOf(false) }

    val msgCreated = stringResource(R.string.host_created)
    val msgUpdated = stringResource(R.string.host_updated)
    val msgDeleted = stringResource(R.string.host_deleted)
    val msgEnabledFmt = stringResource(R.string.host_enabled_fmt)
    val msgDisabledFmt = stringResource(R.string.host_disabled_fmt)

    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    suspend fun load() {
        val request = ++loadRequest
        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "hosts", "read")) {
            hosts = emptyList(); loading = false; refreshing = false; loadError = null
            PanelCache.invalidate(hostsKey)
            return
        }
        refreshing = true
        try {
            try {
                val result = PanelApi.hosts(session)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "hosts", "read")) {
                    hosts = result; loadError = null; PanelCache.put(hostsKey, result)
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (request == loadRequest) {
                    val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(error)
                    if (kind == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN || kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) {
                        hosts = emptyList(); PanelCache.invalidate(hostsKey)
                    }
                    loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
                }
            }
            // Keep the shared inbound cache warm for the other infrastructure
            // sections even when the hosts request itself failed; warming never
            // replaces the inventory result or its error above.
            if (request == loadRequest) runCatching { PanelApi.inboundTags(session) }
                .onSuccess { if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "hosts", "read")) PanelCache.put(PanelCache.inboundsKey(session), it) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        } finally {
            if (request == loadRequest) { loading = false; refreshing = false }
        }
    }

    LaunchedEffect(session, canRead) {
        editor.bind(session)
        if (!canRead) {
            load()
        } else {
            val cached = PanelCache.get<List<PanelHost>>(hostsKey)
            hosts = cached ?: emptyList()
            loading = cached == null
            if (cached == null || !PanelCache.isFresh(hostsKey)) load()
        }
    }

    LaunchedEffect(saveNotice) {
        saveNotice?.let {
            toast = if (it.created) msgCreated else msgUpdated
            load()
            editor.consumeNotice(it.requestId)
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2200)
            toast = null
        }
    }

    val filtered = remember(hosts, query, statusFilters, tagFilters, securityFilter, disabledFilter) {
        val q = query.trim()
        hosts.filter { h ->
            (q.isEmpty() || h.remark.contains(q, ignoreCase = true) ||
                h.addresses.any { it.contains(q, ignoreCase = true) } ||
                h.inboundTag?.contains(q, ignoreCase = true) == true ||
                h.security.contains(q, ignoreCase = true) ||
                h.status.any { it.contains(q, ignoreCase = true) }) &&
                (statusFilters.isEmpty() || h.status.any { it in statusFilters }) &&
                (tagFilters.isEmpty() || h.inboundTag in tagFilters) &&
                (securityFilter == null || h.security == securityFilter) &&
                (disabledFilter == null || h.isDisabled == disabledFilter)
        }
    }

    val allTags = remember(hosts) { hosts.mapNotNull { it.inboundTag }.filter { it.isNotBlank() }.distinct().sorted() }

    val canCreate = com.mrm.pgmanager.data.AdminAccess.can("hosts", "create")
    val canUpdate = canRead && com.mrm.pgmanager.data.AdminAccess.can("hosts", "update")
    val canDeleteHosts = canUpdate

    // Prune against the full list, not the search/filtered one.
    LaunchedEffect(hosts, canUpdate, canDeleteHosts) {
        selectedIds = if (canUpdate || canDeleteHosts) {
            selectedIds intersect hosts.map { it.id }.toSet()
        } else emptySet()
    }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    // جابه‌جاییِ هاست‌ها با درگ از دستگیرهٔ ردیف (جایگزینِ دیالوگِ ترتیب)؛
    // فقط وقتی جست‌وجو و فیلترها خالی‌اند — قاعدهٔ خودِ پنل.
    val reorderActive = canUpdate && hosts.size > 1 && query.isBlank() && statusFilters.isEmpty() &&
        tagFilters.isEmpty() && securityFilter == null && disabledFilter == null && selectedIds.isEmpty() && !bulkBusy
    // Grip slot only while drag is active; no dead 48dp hole otherwise.
    val hostSlots = InfraSlots(grip = reorderActive, selection = canUpdate || canDeleteHosts)
    val dragReorder = rememberDragReorder()
    dragReorder.bind(
        indexOfKey = { key -> hosts.indexOfFirst { it.id == key } },
        keyAt = { i -> hosts[i].id },
        count = { hosts.size },
        onMove = { from, to -> hosts = hosts.toMutableList().also { it.add(to, it.removeAt(from)) } },
        onDrop = {
            val ordered = hosts.toList()
            reorderSaving = true
            scope.launch {
                try {
                    PanelApi.reorderHosts(session, ordered)
                    toast = context.getString(R.string.host_order_saved)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A host added/removed on the panel mid-reorder aborts
                    // the save (its priority would interleave); say so and
                    // show the refreshed list instead of a generic error.
                    banner = if (e is com.mrm.pgmanager.data.api.StaleEditException) {
                        context.getString(R.string.host_order_stale)
                    } else {
                        com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    }
                } finally {
                    PanelCache.invalidate(hostsKey)
                    load()
                    reorderSaving = false
                }
            }
        },
        locked = reorderSaving
    )

    fun runBulk(actionName: String) {
        val permitted = when (actionName) {
            "enable", "disable" -> canUpdate
            else -> canDeleteHosts
        }
        if (bulkBusy || selectedIds.isEmpty() || !permitted) return
        bulkBusy = true
        var lastBulkCount = 0
        val ids = selectedIds
        scope.launch {
            try {
                when (actionName) {
                    "enable" -> {
                        lastBulkCount = PanelApi.setHostsDisabled(session, ids, false)
                        toast = String.format(msgEnabledFmt, lastBulkCount)
                    }
                    "disable" -> {
                        lastBulkCount = PanelApi.setHostsDisabled(session, ids, true)
                        toast = String.format(msgDisabledFmt, lastBulkCount)
                    }
                    else -> {
                        lastBulkCount = PanelApi.bulkDeleteHosts(session, ids)
                        toast = context.getString(R.string.host_bulk_deleted_fmt, lastBulkCount)
                    }
                }
                // Partial success: the count is known but not which ids acted,
                // so keep the selection unless every id is accounted for.
                if (lastBulkCount >= ids.size) selectedIds = selectedIds - ids
                load()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            }
            bulkBusy = false
        }
    }

    val controlsActive = query.isNotBlank() || statusFilters.isNotEmpty() || tagFilters.isNotEmpty() ||
        securityFilter != null || disabledFilter != null
    val showControls = canRead && (hosts.isNotEmpty() || controlsActive)
    val initialLoading = loading && hosts.isEmpty()
    RegisterSectionRefresh(
        refreshing = refreshing && hosts.isNotEmpty(),
        onRefresh = if (canRead) ({ scope.launch { loading = hosts.isEmpty(); load() } }) else null
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A phone or large text needs more room per value than a four-column table.
        val readableRows = maxWidth < 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
        InfraScrollableContent(
            listTag = "infra_hosts_list",
            refreshing = refreshing && !initialLoading,
            onRefresh = if (canRead) ({ scope.launch { load() } }) else null,
            header = {
                Column(Modifier.fillMaxWidth()) {
                    AnimatedInfraBanner(text = if (canRead) toast else null, success = true, bottomSpacing = DsSpacing.Mid)
                    AnimatedInfraBanner(text = if (canRead) banner else null, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
                    AnimatedInfraBanner(text = if (canRead && hosts.isNotEmpty()) loadError else null, success = false, bottomSpacing = DsSpacing.Mid) { loadError = null }
                    val addHost: (() -> Unit)? =
                        if (canCreate && !bulkBusy) ({ editor.open(session, PanelHost(id = 0, remark = "")) }) else null
                    if (showControls || addHost != null) InfraSearchRow(
                        query = query, onQueryChange = { query = it },
                        placeholder = stringResource(R.string.search_hosts),
                        showSearch = showControls,
                        filterActiveCount = if (showControls) {
                            HostListFilters(statusFilters, tagFilters, securityFilter, disabledFilter).activeCount
                        } else null,
                        filterTag = "host_filters",
                        onToggleFilters = { filtersExpanded = !filtersExpanded },
                        onAdd = addHost,
                        addLabel = stringResource(R.string.add_host)
                    )
                    if (showControls) {
                        key(session) {
                            HostFilterRow(
                                expanded = filtersExpanded,
                                filters = HostListFilters(statusFilters, tagFilters, securityFilter, disabledFilter),
                                allTags = allTags,
                                onChange = { next ->
                                    statusFilters = next.statuses; tagFilters = next.inbounds
                                    securityFilter = next.security; disabledFilter = next.disabled
                                }
                            )
                        }
                    }
                    if (canRead && hosts.isNotEmpty() && filtered.isNotEmpty() && !readableRows) {
                        InfraTableHeader(HOST_COLUMNS, hostSlots)
                    }
                    // آدرس‌های ‎{…}‎ متغیرِ پنل‌اند، نه خرابیِ داده: یک خط توضیح
                    // کافی است تا خام‌دیدنشان سؤال نشود.
                    if (canRead && hosts.any { h -> h.addresses.any { it.contains('{') } }) {
                        Text(
                            stringResource(R.string.hosts_vars_hint),
                            fontSize = DsFont.Body, color = theme.mutedColor
                        )
                    }
                }
            },
            overlay = {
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
                            if (canUpdate) add(InfraBulkAction(stringResource(R.string.host_toggle_enable), AppIcon.Check, stringResource(R.string.cc_enable)) { bulkConfirm = "enable" })
                            if (canUpdate) add(InfraBulkAction(stringResource(R.string.host_toggle_disable), AppIcon.Pause, stringResource(R.string.cc_disable)) { bulkConfirm = "disable" })
                            if (canDeleteHosts) add(InfraBulkAction(stringResource(R.string.delete_host), AppIcon.Delete, stringResource(R.string.cc_delete), danger = true) { bulkConfirm = "delete" })
                        }
                    )
                }
            }
        ) {
            when {
                accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
                    accessState == com.mrm.pgmanager.data.AdminAccessState.Loading -> item(key = "hosts_access_loading") {
                    InfraSkeletonRows(slots = hostSlots, readable = readableRows, modifier = dsStateItem())
                }
                !canRead -> item(key = "hosts_permission") {
                    MrmEmptyState(modifier = dsStateItem(),
                        title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.infra_read_permission),
                        subtitle = if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) stringResource(R.string.access_unavailable) else stringResource(R.string.infra_read_permission_hint, "hosts.read"),
                        icon = AppIcon.Lock
                    )
                }
                loading && hosts.isEmpty() -> item(key = "hosts_loading") {
                    InfraSkeletonRows(slots = hostSlots, readable = readableRows, modifier = dsStateItem())
                }
                loadError != null && hosts.isEmpty() -> item(key = "hosts_error") {
                    MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { loading = true; load() } }, message = loadError)
                }
                filtered.isEmpty() && controlsActive -> item(key = "hosts_no_results") {
                    MrmEmptyState(modifier = dsStateItem(),
                        title = stringResource(R.string.no_results),
                        subtitle = stringResource(R.string.no_results_hint),
                        icon = AppIcon.Search
                    ) {
                        PGSecondaryButton(stringResource(R.string.clear_filter), onClick = {
                            query = ""; statusFilters = emptySet(); tagFilters = emptySet()
                            securityFilter = null; disabledFilter = null
                        })
                    }
                }
                hosts.isEmpty() -> item(key = "hosts_empty") {
                    MrmEmptyState(modifier = dsStateItem(),
                        title = stringResource(R.string.no_hosts),
                        subtitle = stringResource(R.string.no_hosts_hint),
                        icon = AppIcon.Link
                    ) {
                        if (canCreate && !bulkBusy) PGPrimaryButton(
                            stringResource(R.string.add_host),
                            onClick = { editor.open(session, PanelHost(id = 0, remark = "")) },
                            icon = AppIcon.Add
                        )
                    }
                }
                else -> itemsIndexed(filtered, key = { _, host -> host.id }) { index, host ->
                    Box(dsAnimateItem().listIntro(requireNotNull(intro), index).then(dragReorder.itemModifier(host.id))) {
                        HostRow(
                            host = host,
                            readable = readableRows,
                            busy = busyId == host.id,
                            selected = host.id in selectedIds,
                            onToggleSelect = if (canUpdate || canDeleteHosts) ({
                                selectedIds = if (host.id in selectedIds) selectedIds - host.id else selectedIds + host.id
                            }) else null,
                            selectionEnabled = !bulkBusy,
                            onEdit = if (canUpdate && !bulkBusy && busyId == null) ({ editor.open(session, host) }) else null,
                            onToggle = if (canUpdate && !bulkBusy && busyId == null) ({
                                busyId = host.id
                                scope.launch {
                                    runCatching {
                                        PanelApi.setHostsDisabled(session, setOf(host.id), !host.isDisabled)
                                    }.onSuccess { count ->
                                        toast = if (host.isDisabled) String.format(msgEnabledFmt, count)
                                        else String.format(msgDisabledFmt, count)
                                        load()
                                    }.onFailure {
                                        banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                                    }
                                    busyId = null
                                }
                            }) else null,
                            onDuplicate = if (canCreate && busyId == null && !bulkBusy) ({
                                busyId = host.id
                                scope.launch {
                                    runCatching {
                                        PanelApi.duplicateHost(
                                            session, host,
                                            hosts.maxOfOrNull { it.priority ?: 0 } ?: 0
                                        )
                                    }.onSuccess {
                                        toast = context.getString(
                                            R.string.host_duplicate_success, host.remark
                                        )
                                        load()
                                    }.onFailure {
                                        banner = com.mrm.pgmanager.utils.ApiErrorMapper
                                            .friendly(context, it)
                                    }
                                    busyId = null
                                }
                            }) else null,
                            onDelete = if (canDeleteHosts && !bulkBusy && busyId == null) ({ deleting = host }) else null,
                            dragHandle = if (reorderActive) {
                                {
                                    ReorderGripHandle(
                                        dragReorder.handleModifier(host.id),
                                        onMoveUp = { dragReorder.moveBy(host.id, -1) },
                                        onMoveDown = { dragReorder.moveBy(host.id, 1) },
                                        canMoveUp = dragReorder.canMove(host.id, -1),
                                        canMoveDown = dragReorder.canMove(host.id, 1),
                                        enabled = !reorderSaving
                                    )
                                }
                            } else null,
                            slots = hostSlots
                        )
                    }
                }
            }
        }
    }

    activeEditor?.takeIf {
        if (it.initial.id == 0) com.mrm.pgmanager.data.AdminAccess.can("hosts", "create")
        else canRead && com.mrm.pgmanager.data.AdminAccess.can("hosts", "update")
    }?.let { current ->
        HostEditorDialog(
            initial = current.initial,
            session = current.session,
            draft = current.draft,
            saving = current.saving, blocked = current.blocked,
            error = current.error,
            onDraftChange = { editor.update(current.requestId, it) },
            onDismiss = { editor.dismiss(current.requestId) },
            onSave = save@ {
                val operation = editor.beginSave(current.requestId) ?: return@save
                val appContext = context.applicationContext.createConfigurationContext(context.resources.configuration)
                editorModel.viewModelScope.launch {
                    val target = operation.initial
                    val draft = operation.draft
                    try {
                        val changes = draft.changes(target)
                        if (target.id == 0) {
                            PanelApi.createHostWithChanges(
                                session = operation.session,
                                remark = draft.remark,
                                addresses = draft.addresses,
                                inboundTag = draft.inboundTag,
                                port = draft.port,
                                security = draft.security,
                                changes = changes
                            )
                        } else {
                            if (changes.isEmpty()) {
                                editor.failSave(operation.requestId, appContext.getString(R.string.host_editor_no_changes))
                                return@launch
                            }
                            PanelApi.modifyHostSafely(operation.session, target, changes)
                        }
                        editor.finishSave(operation.requestId)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val message = if (e is com.mrm.pgmanager.data.api.HostEditConflictException) {
                            appContext.getString(R.string.host_editor_conflict)
                        } else {
                            com.mrm.pgmanager.utils.ApiErrorMapper.friendly(appContext, e)
                        }
                        editor.failSave(operation.requestId, message,
                            blocked = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED)
                    }
                }
            }
        )
    }

    deleting?.takeIf { canDeleteHosts }?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.delete_host),
            message = stringResource(R.string.delete_host_confirm, target.remark),
            confirmLabel = stringResource(R.string.delete_host),
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                // Claim the row and close before launching, like Cores/
                // Templates: cancel/dismiss can no longer race the delete.
                if (busyId != null) return@ConfirmActionDialog
                busyId = target.id
                deleting = null
                scope.launch {
                    try {
                        PanelApi.deleteHost(session, target.id)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        toast = msgDeleted; load()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    } finally {
                        busyId = null
                    }
                }
            }
        )
    }

    bulkConfirm?.takeIf { selectedIds.isNotEmpty() && if (it == "delete") canDeleteHosts else canUpdate }?.let { actionName ->
        val labelRes = when (actionName) {
            "enable" -> R.string.host_toggle_enable
            "disable" -> R.string.host_toggle_disable
            else -> R.string.delete_host
        }
        val titleRes = when (actionName) {
            "enable" -> R.string.host_bulk_enable_title
            "disable" -> R.string.host_bulk_disable_title
            else -> R.string.host_bulk_delete_title
        }
        ConfirmActionDialog(
            title = stringResource(titleRes),
            message = stringResource(R.string.host_bulk_confirm, selectedIds.size) +
                infraBulkPreview(hosts.filter { it.id in selectedIds }.map { it.remark }),
            confirmLabel = stringResource(labelRes),
            danger = actionName == "delete",
            onDismiss = { bulkConfirm = null },
            onConfirm = { bulkConfirm = null; runBulk(actionName) }
        )
    }
}

/** A host keeps the same actions in both the wide table and narrow list. */
@Composable
internal fun HostRow(
    host: PanelHost,
    readable: Boolean,
    busy: Boolean,
    onEdit: (() -> Unit)?,
    onToggle: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDuplicate: (() -> Unit)? = null,
    selected: Boolean? = null,
    onToggleSelect: (() -> Unit)? = null,
    selectionEnabled: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = null,
    slots: InfraSlots? = null
) {
    val theme = LocalThemeState.current
    val explicitSecurity = when (host.security) {
        HostSecurity.NONE, HostSecurity.TLS -> securityLabel(host.security)
        else -> ""
    }
    val tag = host.inboundTag?.takeIf { it.isNotBlank() }
    val address = buildString {
        append(host.addresses.joinToString(", "))
        host.port?.let { append(":").append(it) }
    }.ifBlank { "—" }
    val inbound = when {
        tag != null && explicitSecurity.isNotEmpty() -> "$tag · $explicitSecurity"
        tag != null -> tag
        else -> explicitSecurity.ifEmpty { "—" }
    }
    val priority = host.priority?.toString() ?: "—"
    // وضعیت‌های کاربریِ این هاست — قبلاً در فهرست هیچ‌جا رندر نمی‌شدند و فیلدِ
    // status نیمه‌کاره می‌ماند؛ حالا مثلِ بقیهٔ فیلدها خطِ برچسب‌دار خودش را دارد.
    val statusLabels = mapOf(
        "active" to stringResource(R.string.active),
        "disabled" to stringResource(R.string.disabled),
        "limited" to stringResource(R.string.limited),
        "expired" to stringResource(R.string.expired),
        "on_hold" to stringResource(R.string.on_hold)
    )
    val statuses = host.status.distinct().joinToString("، ") { statusLabels[it] ?: it }
        .takeIf { host.status.isNotEmpty() }
    val actions = hostRowActions(host, onEdit, onToggle, onDelete, onDuplicate)
    if (readable) {
        InfraReadableRow(
            name = host.remark,
            lines = buildList {
                if (address != "—") add(InfraInfoLine(stringResource(R.string.col_address), address, "host_readable_address"))
                if (inbound != "—") add(InfraInfoLine(stringResource(R.string.col_inbound), inbound, "host_readable_inbound"))
                if (priority != "—") add(InfraInfoLine(stringResource(R.string.col_priority), priority, "host_readable_priority"))
                if (statuses != null) add(
                    InfraInfoLine(
                        stringResource(R.string.host_editor_user_status), statuses,
                        "host_readable_status", technical = false
                    )
                )
            },
            dot = if (host.isDisabled) theme.mutedColor else DsSemantic.Success,
            // The dot means host enabled/disabled, not the user-status
            // "active" shown in the status line below.
            dotDescription = stringResource(
                if (host.isDisabled) R.string.host_disabled_badge else R.string.host_enabled_badge
            ),
            muted = host.isDisabled, busy = busy, actions = actions, onEdit = onEdit,
            selected = selected, onToggleSelect = onToggleSelect, selectionEnabled = selectionEnabled, dragHandle = dragHandle,
            slots = slots, nameTag = "host_readable_name", rowTag = "host_readable_row",
            fullWidthDetails = true, detailsGrid = true
        )
    } else {
        InfraTableRow(
            columns = HOST_COLUMNS,
            name = host.remark,
            cells = listOf(address, inbound, priority),
            dot = if (host.isDisabled) theme.mutedColor else DsSemantic.Success,
            // The dot means host enabled/disabled, not the user-status
            // "active" shown in the status line below.
            dotDescription = stringResource(
                if (host.isDisabled) R.string.host_disabled_badge else R.string.host_enabled_badge
            ),
            muted = host.isDisabled,
            busy = busy,
            actions = actions,
            onEdit = onEdit,
            selected = selected,
            onToggleSelect = onToggleSelect,
            selectionEnabled = selectionEnabled,
            dragHandle = dragHandle,
            slots = slots
        )
    }
}

internal fun hostRowActions(
    host: PanelHost,
    onEdit: (() -> Unit)?,
    onToggle: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDuplicate: (() -> Unit)? = null
): List<InfraRowAction> = buildList {
    if (onEdit != null) add(InfraRowAction(R.string.infra_modify) { onEdit() })
    if (onToggle != null) add(
        InfraRowAction(if (host.isDisabled) R.string.host_toggle_enable else R.string.host_toggle_disable) { onToggle() }
    )
    // ترتیبِ منوی پنل: ویرایش، فعال/غیرفعال، تکثیر، حذف.
    if (onDuplicate != null) add(InfraRowAction(R.string.host_duplicate) { onDuplicate() })
    if (onDelete != null) add(InfraRowAction(R.string.delete_host, danger = true) { onDelete() })
}

/** برچسبِ فارسی/انگلیسیِ `security` — مقدارِ خامِ پنل نگاشت می‌شود. */
@Composable
internal fun securityLabel(value: String): String = when (value) {
    HostSecurity.NONE -> stringResource(R.string.host_security_none)
    HostSecurity.TLS -> stringResource(R.string.host_security_tls)
    else -> stringResource(R.string.host_security_inbound_default)
}
