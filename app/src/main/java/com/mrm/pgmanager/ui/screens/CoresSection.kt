package com.mrm.pgmanager.ui.screens
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.CoreType
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.SelectionBarOverlay
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** نام / نوع / تگ‌ها / ترتیب — همان چهار اطلاعاتی که قبلاً سه چیپِ رنگی بود. */
private val CORE_COLUMNS = listOf(
    InfraColumn(R.string.col_name, 1f),
    InfraColumn(R.string.col_type, 0.66f),
    InfraColumn(R.string.col_tags, 0.52f),
    InfraColumn(R.string.col_sort, 0.4f)
)

/** Minimal Xray starter for a brand-new core; the panel validates it on create. */
private const val CORE_STARTER_CONFIG =
    "{\"log\":{\"loglevel\":\"warning\"},\"inbounds\":[]," +
        "\"outbounds\":[{\"tag\":\"direct\",\"protocol\":\"freedom\"},{\"tag\":\"block\",\"protocol\":\"blackhole\"}]," +
        "\"routing\":{\"rules\":[]}}"

private fun newCoreSeed() = PanelCore(id = 0, name = "", type = CoreType.XRAY, config = CORE_STARTER_CONFIG)

/** Core listing, creation, duplication and full editing (metadata + JSON config). */
@Composable
internal fun CoresSection(
    session: Session,
    pendingEditCoreId: Int? = null,
    onPendingEditConsumed: () -> Unit = {}
) {
    androidx.compose.runtime.key(session) {
        CoresSectionContent(session, pendingEditCoreId, onPendingEditConsumed)
    }
}

@Composable
private fun CoresSectionContent(
    session: Session,
    pendingEditCoreId: Int? = null,
    onPendingEditConsumed: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val theme = LocalThemeState.current
    val memory: SessionMemory = viewModel()
    val sectionMemory = memory.bucket("panel-cores")
    val scope = sectionMemory.scope
    val editorModel: CoreEditorViewModel = viewModel()
    val editor = editorModel.state
    val editorSnapshot by editor.snapshot.collectAsState()
    val saveNotice = editorSnapshot.notice?.takeIf { it.session == session }

    val coresKey = PanelCache.coresKey(session)
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canRead = com.mrm.pgmanager.data.AdminAccess.can("cores", "read")
    var cores by sectionMemory.retain("cores") { mutableStateOf(emptyList<PanelCore>()) }
    var loading by sectionMemory.retain("loading") { mutableStateOf(true) }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<PanelCore?>(null) }
    var restarting by sectionMemory.retain("restarting") { mutableStateOf<PanelCore?>(null) }
    var busyId by sectionMemory.retain("busyId") { mutableStateOf<Int?>(null) }
    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    var selectedIds by sectionMemory.retain("selectedIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by sectionMemory.retain("bulkConfirm") { mutableStateOf(false) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var scanOpen by sectionMemory.retain("scanOpen") { mutableStateOf(false) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    var reorderSaving by sectionMemory.retain("reorderSaving") { mutableStateOf(false) }

    val msgUpdated = stringResource(R.string.core_updated)
    val msgCreated = stringResource(R.string.core_created)
    val msgRestarted = stringResource(R.string.core_restarted)
    val msgDeleted = stringResource(R.string.core_deleted)

    // پرش از تبِ Inbounds: وقتی فهرست آماده شد ویرایشگرِ کورِ خواسته‌شده باز
    // می‌شود و درخواست مصرف می‌شود تا با هر بازترکیب دوباره باز نشود.
    LaunchedEffect(pendingEditCoreId, cores) {
        val targetId = pendingEditCoreId ?: return@LaunchedEffect
        val target = cores.firstOrNull { it.id == targetId } ?: return@LaunchedEffect
        if (com.mrm.pgmanager.data.AdminAccess.can("cores", "update")) editor.open(session, target)
        onPendingEditConsumed()
    }

    suspend fun load() {
        val request = ++loadRequest
        refreshing = true
        if (!canRead) {
            cores = emptyList()
            loading = false
            refreshing = false
            loadError = null
            return
        }
        try {
            val result = PanelApi.cores(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest) {
                cores = result
                loadError = null
                PanelCache.put(coresKey, result)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest) {
                val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e)
                if (kind == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN || kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) {
                    cores = emptyList()
                    PanelCache.invalidate(coresKey)
                }
                loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            }
        } finally {
            if (request == loadRequest) {
                loading = false
                refreshing = false
            }
        }
    }

    LaunchedEffect(session, canRead) {
        editor.bind(session)
        if (!canRead) {
            load()
        } else {
            // Only restore cached data after this session's read permission is verified.
            val cached = PanelCache.get<List<PanelCore>>(coresKey)
            cores = cached ?: emptyList()
            loading = cached == null
            if (cached == null || !PanelCache.isFresh(coresKey)) load()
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

    val filtered = remember(cores, query) {
        val q = query.trim()
        if (q.isEmpty()) cores
        else cores.filter {
            it.name.contains(q, ignoreCase = true) ||
                (it.type?.contains(q, ignoreCase = true) == true) ||
                it.excludeInboundTags.any { tag -> tag.contains(q, ignoreCase = true) } ||
                it.fallbacksInboundTags.any { tag -> tag.contains(q, ignoreCase = true) }
        }
    }

    val canUpdate = canRead && com.mrm.pgmanager.data.AdminAccess.can("cores", "update")
    val canCreate = com.mrm.pgmanager.data.AdminAccess.can("cores", "create")

    // جابه‌جاییِ کورها با درگ از دستگیرهٔ ردیف (جایگزینِ دیالوگِ ترتیب)؛
    // فقط وقتی جست‌وجو خالی است تا ایندکس‌ها با فهرستِ کامل یکی بمانند.
    val reorderActive = canUpdate && cores.size > 1 && query.isBlank() && selectedIds.isEmpty() && !bulkBusy
    val dragReorder = rememberDragReorder()
    dragReorder.bind(
        indexOfKey = { key -> cores.indexOfFirst { it.id == key } },
        keyAt = { i -> cores[i].id },
        count = { cores.size },
        onMove = { from, to -> cores = cores.toMutableList().also { it.add(to, it.removeAt(from)) } },
        onDrop = {
            val orderedIds = cores.map { it.id }
            reorderSaving = true
            scope.launch {
                try {
                    PanelApi.reorderCores(session, orderedIds)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    toast = context.getString(R.string.core_order_saved)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                } finally {
                    PanelCache.invalidate(coresKey)
                    load()
                    reorderSaving = false
                }
            }
        },
        locked = reorderSaving
    )
    val canDelete = canRead && com.mrm.pgmanager.data.AdminAccess.can("cores", "delete")
    // Prune against the full list, not the search-filtered one.
    LaunchedEffect(cores, canDelete) {
        selectedIds = if (canDelete) {
            selectedIds intersect cores.filter { it.id > 1 }.map { it.id }.toSet()
        } else emptySet()
    }
    // Grip slot only while drag is active; cores have no status dot.
    val coreSlots = InfraSlots(grip = reorderActive, selection = canDelete, dot = false)

    val controlsActive = query.isNotBlank()
    val showControls = canRead && (cores.isNotEmpty() || controlsActive)
    val initialLoading = loading && cores.isEmpty()
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    RegisterSectionRefresh(
        refreshing = refreshing && cores.isNotEmpty(),
        onRefresh = if (canRead) ({ scope.launch { loading = cores.isEmpty(); load() } }) else null
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val readableRows = maxWidth < 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    InfraScrollableContent(
        listTag = "infra_cores_list",
        refreshing = refreshing && !initialLoading,
        onRefresh = if (canRead) ({ scope.launch { load() } }) else null,
        header = {
            Column(Modifier.fillMaxWidth()) {
                AnimatedInfraBanner(text = if (canRead) toast else null, success = true, bottomSpacing = DsSpacing.Mid)
                AnimatedInfraBanner(text = if (canRead) banner else null, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
                AnimatedInfraBanner(text = if (canRead && cores.isNotEmpty()) loadError else null, success = false, bottomSpacing = DsSpacing.Mid) { loadError = null }
                val addCore: (() -> Unit)? =
                    if (canCreate && !bulkBusy) ({ editor.openCreate(session, newCoreSeed()) }) else null
                if (showControls || addCore != null) InfraSearchRow(
                    query = query, onQueryChange = { query = it },
                    placeholder = stringResource(R.string.search_cores),
                    showSearch = showControls,
                    onAdd = addCore,
                    addLabel = stringResource(R.string.core_create_title),
                    // Reality Scan: search row overflow, hidden when
                    // there is nothing to scan.
                    overflowActions = if (canRead && cores.isNotEmpty() && loadError == null) listOf(
                        InfraRowAction(
                            R.string.core_reality_scan, enabled = busyId == null
                        ) { scanOpen = true }
                    ) else emptyList(),
                    overflowTag = "cores_section_overflow"
                )
                if (canRead && cores.isNotEmpty() && filtered.isNotEmpty() && !readableRows) {
                    InfraTableHeader(CORE_COLUMNS, coreSlots)
                }
            }
        },
        overlay = {
            SelectionBarOverlay(visible = canRead && selectedIds.isNotEmpty()) {
                val selectable = filtered.filter { it.id > 1 }
                InfraBulkBar(
                    count = selectedIds.size,
                    busy = bulkBusy,
                    allSelected = selectable.isNotEmpty() && selectable.all { it.id in selectedIds },
                    onSelectAllToggle = {
                        val visible = selectable.map { it.id }.toSet()
                        selectedIds = if (visible.isNotEmpty() && visible.all { it in selectedIds }) {
                            selectedIds - visible
                        } else {
                            selectedIds + visible
                        }
                    },
                    onClose = { selectedIds = emptySet() },
                    actions = buildList {
                        if (canDelete) add(
                            InfraBulkAction(
                                stringResource(R.string.delete_core), AppIcon.Delete,
                                stringResource(R.string.cc_delete), danger = true
                            ) { bulkConfirm = true }
                        )
                    }
                )
            }
        }
    ) {
        when {
            accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
                accessState == com.mrm.pgmanager.data.AdminAccessState.Loading -> item(key = "cores_access_loading") {
                InfraSkeletonRows(slots = coreSlots, readable = readableRows, modifier = dsStateItem())
            }
            !canRead -> item(key = "cores_permission") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.core_read_permission),
                    subtitle = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable else R.string.core_read_permission_hint),
                    icon = AppIcon.Lock
                )
            }
            loading && cores.isEmpty() -> item(key = "cores_loading") {
                InfraSkeletonRows(slots = coreSlots, readable = readableRows, modifier = dsStateItem())
            }
            loadError != null && cores.isEmpty() -> item(key = "cores_error") {
                MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { loading = true; load() } }, message = loadError)
            }
            filtered.isEmpty() && controlsActive -> item(key = "cores_no_results") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(R.string.no_results),
                    subtitle = stringResource(R.string.no_results_hint),
                    icon = AppIcon.Search
                ) { PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" }) }
            }
            cores.isEmpty() -> item(key = "cores_empty") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(R.string.no_cores),
                    subtitle = stringResource(R.string.no_cores_hint),
                    icon = AppIcon.Storage
                ) {
                    if (canCreate && !bulkBusy) {
                        PGPrimaryButton(
                            stringResource(R.string.core_create_title),
                            onClick = { editor.openCreate(session, newCoreSeed()) },
                            icon = AppIcon.Add
                        )
                    } else {
                        PGSecondaryButton(stringResource(R.string.refresh), onClick = { scope.launch { loading = true; load() } })
                    }
                }
            }
            else -> itemsIndexed(filtered, key = { _, core -> core.id }) { index, core ->
                Box(dsAnimateItem().listIntro(requireNotNull(intro), index).then(dragReorder.itemModifier(core.id))) {
                    CoreRow(
                        core = core,
                        busy = busyId == core.id,
                        selected = core.id in selectedIds,
                        onToggleSelect = if (canDelete && core.id > 1) ({
                            selectedIds = if (core.id in selectedIds) selectedIds - core.id else selectedIds + core.id
                        }) else null,
                        selectionEnabled = !bulkBusy,
                        onEdit = if (canUpdate && busyId == null && !bulkBusy) ({ editor.open(session, core) }) else null,
                        // Duplicate seeds from a FRESH read, never the list
                        // snapshot: the config carries secrets (Reality
                        // keys, credentials) that may have rotated since
                        // the list loaded. A failed read opens nothing.
                        onDuplicate = if (canCreate && canRead && busyId == null && !bulkBusy) ({
                            busyId = core.id
                            scope.launch {
                                try {
                                    if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "cores", "read") ||
                                        !com.mrm.pgmanager.data.AdminAccess.canFor(session, "cores", "create")) {
                                        banner = context.getString(R.string.err_forbidden_panel)
                                        return@launch
                                    }
                                    val latest = PanelApi.core(session, core.id)
                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                    editor.openCreate(session, latest.copy(
                                        id = 0,
                                        name = context.getString(R.string.core_duplicate_name, latest.name),
                                        sortOrder = 0
                                    ))
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                    banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                                } finally {
                                    busyId = null
                                }
                            }
                        }) else null,
                        onRestart = if (canUpdate && busyId == null && !bulkBusy) ({ restarting = core }) else null,
                        onDelete = if (canDelete && core.id > 1 && busyId == null && !bulkBusy) ({ deleting = core }) else null,
                        dragHandle = if (reorderActive) {
                            {
                                ReorderGripHandle(
                                    dragReorder.handleModifier(core.id),
                                    onMoveUp = { dragReorder.moveBy(core.id, -1) },
                                    onMoveDown = { dragReorder.moveBy(core.id, 1) },
                                    canMoveUp = dragReorder.canMove(core.id, -1),
                                    canMoveDown = dragReorder.canMove(core.id, 1),
                                    enabled = !reorderSaving
                                )
                            }
                        } else null,
                        readable = readableRows,
                        slots = coreSlots
                    )
                }
            }
        }
    }
    }

    restarting?.takeIf { canUpdate }?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.core_restart),
            message = stringResource(R.string.core_restart_confirm, target.name),
            confirmLabel = stringResource(R.string.core_restart),
            onDismiss = { restarting = null },
            onConfirm = {
                busyId = target.id
                restarting = null
                scope.launch {
                    try {
                        PanelApi.restartCore(session, target.id)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        toast = msgRestarted
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    }
                    busyId = null
                }
            }
        )
    }

    deleting?.takeIf { canDelete }?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.delete_core),
            message = stringResource(R.string.delete_core_confirm, target.name),
            confirmLabel = stringResource(R.string.delete_core),
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                busyId = target.id
                deleting = null
                scope.launch {
                    try {
                        // پنل حذفِ تکی را همیشه با ریستارتِ نودهای آن کور انجام می‌دهد.
                        PanelApi.deleteCore(session, target.id, restartNodes = true)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        toast = msgDeleted
                        load()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    }
                    busyId = null
                }
            }
        )
    }

    if (bulkConfirm && canDelete && selectedIds.any { it > 1 }) {
        ConfirmActionDialog(
            title = stringResource(R.string.core_bulk_delete_title),
            message = stringResource(R.string.core_bulk_confirm, selectedIds.count { it > 1 }) +
                infraBulkPreview(cores.filter { it.id in selectedIds }.map { it.name }),
            confirmLabel = stringResource(R.string.delete_core),
            danger = true,
            onDismiss = { bulkConfirm = false },
            onConfirm = {
                bulkConfirm = false
                if (bulkBusy) return@ConfirmActionDialog
                bulkBusy = true
                val ids = selectedIds.filter { it > 1 }
                scope.launch {
                    try {
                        val count = PanelApi.bulkDeleteCores(session, ids)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        toast = context.getString(R.string.core_bulk_deleted_fmt, count)
                        // Partial success: keep selection unless all ids acted.
                        if (count >= ids.size) selectedIds = selectedIds - ids.toSet()
                        load()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    }
                    bulkBusy = false
                }
            }
        )
    }
    if (scanOpen && canRead) {
        RealityScanDialog(session = session, onDismiss = { scanOpen = false })
    }
}



/** یک ردیفِ کور: نام، نوع، ترتیب و تعدادِ تگ‌های استثنا/فالبک. */
@Composable
internal fun CoreRow(
    core: PanelCore,
    busy: Boolean,
    onEdit: (() -> Unit)?,
    onDuplicate: (() -> Unit)?,
    onRestart: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    selected: Boolean? = null,
    onToggleSelect: (() -> Unit)? = null,
    selectionEnabled: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = null,
    readable: Boolean = false,
    slots: InfraSlots? = null
) {
    val tagCount = core.excludeInboundTags.size + core.fallbacksInboundTags.size
    val rowActions = buildList {
        if (onEdit != null) add(InfraRowAction(R.string.infra_modify) { onEdit() })
        if (onDuplicate != null) add(InfraRowAction(R.string.core_duplicate) { onDuplicate() })
        if (onRestart != null) add(InfraRowAction(R.string.core_restart) { onRestart() })
        if (onDelete != null) add(InfraRowAction(R.string.delete_core, danger = true) { onDelete() })
    }
    if (readable) {
        InfraReadableRow(
            name = core.name,
            lines = buildList {
                add(InfraInfoLine(stringResource(R.string.col_type), coreTypeLabel(core.type), technical = false))
                if (tagCount > 0) add(InfraInfoLine(
                    stringResource(R.string.col_tags),
                    stringResource(R.string.core_tags_fmt, tagCount),
                    technical = false
                ))
                if (core.sortOrder > 0) add(InfraInfoLine(
                    stringResource(R.string.col_sort), core.sortOrder.toString()
                ))
            },
            busy = busy, actions = rowActions, onEdit = onEdit,
            selected = selected, onToggleSelect = onToggleSelect, selectionEnabled = selectionEnabled,
            dragHandle = dragHandle, slots = slots,
            fullWidthDetails = true, detailsGrid = true,
            rowTag = "core_readable_row", nameTag = "core_readable_name",
            // Core configs have no live connection status. Never imply one.
            dot = null
        )
        return
    }
    InfraTableRow(
        dragHandle = dragHandle,
        columns = CORE_COLUMNS,
        name = core.name,
        cells = listOf(
            coreTypeLabel(core.type),
            if (tagCount > 0) stringResource(R.string.core_tags_fmt, tagCount) else "—",
            if (core.sortOrder > 0) core.sortOrder.toString() else "—"
        ),
        // کور وضعیتِ فعال/غیرفعال ندارد، پس نقطه‌ای نیست — ولی خانه‌اش رزرو
        // می‌ماند تا ستونِ نامِ سه جدول هم‌عرض بماند.
        dot = null,
        busy = busy,
        selected = selected,
        onToggleSelect = onToggleSelect,
        selectionEnabled = selectionEnabled,
        actions = rowActions,
        onEdit = onEdit,
        slots = slots
    )
}

/** Known types are localized; null is the panel default and unknown types remain visible. */
@Composable
internal fun coreTypeLabel(type: String?): String = when (type) {
    CoreType.XRAY -> stringResource(R.string.core_type_xray)
    CoreType.WG -> stringResource(R.string.core_type_wg)
    CoreType.MTPROTO -> stringResource(R.string.core_type_mtproto)
    CoreType.SING_BOX -> stringResource(R.string.core_type_singbox)
    null, "" -> stringResource(R.string.core_type_unknown)
    else -> type
}
