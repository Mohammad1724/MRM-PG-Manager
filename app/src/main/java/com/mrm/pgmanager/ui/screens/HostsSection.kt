package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.mrm.pgmanager.ui.components.PGFilterChip
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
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
    val scope = rememberCoroutineScope()
    val editorModel: HostEditorViewModel = viewModel()
    val editor = editorModel.state
    val editorSnapshot by editor.snapshot.collectAsState()
    val activeEditor = editorSnapshot.active?.takeIf { it.session == session }
    val saveNotice = editorSnapshot.notice?.takeIf { it.session == session }

    val hostsKey = PanelCache.hostsKey(session)
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canRead = com.mrm.pgmanager.data.AdminAccess.can("hosts", "read")
    // Only restore cached data after this session's read permission is verified (cf. Cores).
    var hosts by remember(session) { mutableStateOf(emptyList<PanelHost>()) }
    var loading by remember(session) { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf<String?>(null) }
    var banner by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<PanelHost?>(null) }
    var busyId by remember { mutableStateOf<Int?>(null) }
    var statusFilters by remember(session) { mutableStateOf<Set<String>>(emptySet()) }
    var tagFilters by remember(session) { mutableStateOf<Set<String>>(emptySet()) }
    var securityFilter by remember(session) { mutableStateOf<String?>(null) }
    var disabledFilter by remember(session) { mutableStateOf<Boolean?>(null) }
    var selectedIds by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by remember(session) { mutableStateOf<String?>(null) }
    var bulkBusy by remember(session) { mutableStateOf(false) }
    var refreshing by remember(session) { mutableStateOf(false) }

    val msgCreated = stringResource(R.string.host_created)
    val msgUpdated = stringResource(R.string.host_updated)
    val msgDeleted = stringResource(R.string.host_deleted)
    val msgEnabledFmt = stringResource(R.string.host_enabled_fmt)
    val msgDisabledFmt = stringResource(R.string.host_disabled_fmt)

    suspend fun load() {
        if (hosts.isNotEmpty()) refreshing = true
        if (!canRead) {
            hosts = emptyList()
            loading = false
            loadError = null
            return
        }
        try {
            try {
                hosts = PanelApi.hosts(session)
                loadError = null
                PanelCache.put(hostsKey, hosts)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            }
            // Keep the shared inbound cache warm for the other infrastructure
            // sections. Cache-warming only: its failure must not escape load().
            try {
                PanelCache.put(PanelCache.inboundsKey(session), PanelApi.inboundTags(session))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // The hosts result above already stands.
            }
        } finally {
            loading = false
            refreshing = false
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

    val canCreate = canRead && com.mrm.pgmanager.data.AdminAccess.can("hosts", "create")
    val canUpdate = canRead && com.mrm.pgmanager.data.AdminAccess.can("hosts", "update")
    val canDeleteHosts = canRead && com.mrm.pgmanager.data.AdminAccess.can("hosts", "delete")

    LaunchedEffect(filtered) {
        val visible = filtered.map { it.id }.toSet()
        if (!visible.containsAll(selectedIds)) selectedIds = selectedIds intersect visible
    }
    val hostSlots = InfraSlots(grip = canUpdate, selection = canUpdate || canDeleteHosts)

    // جابه‌جاییِ هاست‌ها با درگ از دستگیرهٔ ردیف (جایگزینِ دیالوگِ ترتیب)؛
    // فقط وقتی جست‌وجو و فیلترها خالی‌اند — قاعدهٔ خودِ پنل.
    val reorderActive = canUpdate && hosts.size > 1 && query.isBlank() && statusFilters.isEmpty() &&
        tagFilters.isEmpty() && securityFilter == null && disabledFilter == null && selectedIds.isEmpty()
    val dragReorder = rememberDragReorder()
    dragReorder.bind(
        indexOfKey = { key -> hosts.indexOfFirst { it.id == key } },
        keyAt = { i -> hosts[i].id },
        count = { hosts.size },
        onMove = { from, to -> hosts = hosts.toMutableList().also { it.add(to, it.removeAt(from)) } },
        onDrop = {
            val ordered = hosts.toList()
            scope.launch {
                try {
                    PanelApi.reorderHosts(session, ordered)
                    toast = context.getString(R.string.host_order_saved)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                } finally {
                    PanelCache.invalidate(hostsKey)
                    load()
                }
            }
        }
    )

    fun runBulk(actionName: String) {
        val permitted = when (actionName) {
            "enable", "disable" -> canUpdate
            else -> canDeleteHosts
        }
        if (bulkBusy || selectedIds.isEmpty() || !permitted) return
        bulkBusy = true
        val ids = selectedIds
        scope.launch {
            try {
                when (actionName) {
                    "enable" -> {
                        val count = PanelApi.setHostsDisabled(session, ids, false)
                        toast = String.format(msgEnabledFmt, count)
                    }
                    "disable" -> {
                        val count = PanelApi.setHostsDisabled(session, ids, true)
                        toast = String.format(msgDisabledFmt, count)
                    }
                    else -> {
                        val count = PanelApi.bulkDeleteHosts(session, ids)
                        toast = context.getString(R.string.host_bulk_deleted_fmt, count)
                    }
                }
                selectedIds = emptySet()
                load()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            }
            bulkBusy = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A phone or large text needs more room per value than a four-column table.
        val readableRows = maxWidth < 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
        InfraScrollableContent(
            listTag = "infra_hosts_list",
            refreshing = refreshing,
            onRefresh = if (canRead) ({ scope.launch { load() } }) else null,
            header = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                    InfraSectionHeader(
                        title = stringResource(R.string.hosts_title),
                        subtitle = stringResource(R.string.hosts_subtitle),
                        count = if (canRead) hosts.size else null,
                        onRefresh = { if (canRead) scope.launch { loading = hosts.isEmpty(); load() } },
                        refreshing = refreshing,
                        onAdd = if (canCreate) ({ editor.open(session, PanelHost(id = 0, remark = "")) }) else null,
                        addLabel = stringResource(R.string.add_host)
                    )
                    if (toast != null) InfraBanner(text = toast.orEmpty(), success = true)
                    banner?.let { InfraBanner(text = it, success = false) { banner = null } }
                    if (canRead && hosts.isNotEmpty()) loadError?.let {
                        InfraBanner(text = it, success = false) { loadError = null }
                    }
                    if (canRead && hosts.isNotEmpty()) {
                        PGSearchBar(
                            query = query, onQueryChange = { query = it },
                            placeholder = stringResource(R.string.search_hosts)
                        )
                    }
                    if (canRead && hosts.isNotEmpty()) {
                        HostFilterRow(
                            statusFilters = statusFilters,
                            onStatusToggle = { value ->
                                statusFilters = if (value in statusFilters) statusFilters - value else statusFilters + value
                            },
                            tagFilters = tagFilters,
                            allTags = allTags,
                            onTagToggle = { value ->
                                tagFilters = if (value in tagFilters) tagFilters - value else tagFilters + value
                            },
                            securityFilter = securityFilter,
                            onSecuritySelect = { securityFilter = if (securityFilter == it) null else it },
                            disabledFilter = disabledFilter,
                            onDisabledSelect = { disabledFilter = if (disabledFilter == it) null else it }
                        )
                    }
                    if (canRead && hosts.isNotEmpty() && filtered.isNotEmpty() && !readableRows) {
                        InfraTableHeader(HOST_COLUMNS, hostSlots)
                    }
                    // آدرس‌های ‎{…}‎ متغیرِ پنل‌اند، نه خرابیِ داده: یک خط توضیح
                    // کافی است تا خام‌دیدنشان سؤال نشود.
                    if (canRead && hosts.any { h -> h.addresses.any { it.contains('{') } }) {
                        Text(
                            stringResource(R.string.hosts_vars_hint),
                            fontSize = DsFont.Small, color = theme.mutedColor
                        )
                    }
                }
            },
            overlay = {
                androidx.compose.animation.AnimatedVisibility(
                    visible = canRead && selectedIds.isNotEmpty(),
                    modifier = Modifier.align(Alignment.TopCenter)
                        .padding(horizontal = DsSpacing.Screen, vertical = 64.dp),
                    enter = androidx.compose.animation.fadeIn() +
                        androidx.compose.animation.slideInVertically { -it / 2 },
                    exit = androidx.compose.animation.fadeOut() +
                        androidx.compose.animation.slideOutVertically { -it / 2 }
                ) {
                    InfraBulkBar(
                        count = selectedIds.size,
                        busy = bulkBusy,
                        allSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds },
                        onSelectAllToggle = {
                            selectedIds = if (filtered.isNotEmpty() && filtered.all { it.id in selectedIds }) {
                                emptySet()
                            } else {
                                filtered.map { it.id }.toSet()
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
                    InfraSkeletonRows(slots = hostSlots)
                }
                !canRead -> item(key = "hosts_permission") {
                    MrmEmptyState(
                        title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.infra_read_permission),
                        subtitle = if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) stringResource(R.string.access_unavailable) else stringResource(R.string.infra_read_permission_hint, "hosts.read"),
                        icon = AppIcon.Lock
                    )
                }
                loading && hosts.isEmpty() -> item(key = "hosts_loading") {
                    InfraSkeletonRows(slots = hostSlots)
                }
                loadError != null && hosts.isEmpty() -> item(key = "hosts_error") {
                    MrmErrorState(onRetry = { scope.launch { loading = true; load() } }, message = loadError)
                }
                hosts.isEmpty() -> item(key = "hosts_empty") {
                    MrmEmptyState(
                        title = stringResource(R.string.no_hosts),
                        subtitle = stringResource(R.string.no_hosts_hint),
                        icon = AppIcon.Link
                    ) {
                        if (canCreate) PGPrimaryButton(
                            stringResource(R.string.add_host),
                            onClick = { editor.open(session, PanelHost(id = 0, remark = "")) },
                            icon = AppIcon.Add
                        )
                    }
                }
                filtered.isEmpty() -> item(key = "hosts_no_results") {
                    MrmEmptyState(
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
                else -> itemsIndexed(filtered, key = { _, host -> host.id }) { index, host ->
                    Box(Modifier.animateItem().listIntro(requireNotNull(intro), index).then(dragReorder.itemModifier(host.id))) {
                        HostRow(
                            host = host,
                            readable = readableRows,
                            busy = busyId == host.id,
                            selected = host.id in selectedIds,
                            onToggleSelect = if (canUpdate || canDeleteHosts) ({
                                selectedIds = if (host.id in selectedIds) selectedIds - host.id else selectedIds + host.id
                            }) else null,
                            onEdit = if (canUpdate) ({ editor.open(session, host) }) else null,
                            onToggle = if (canUpdate) ({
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
                            onDuplicate = if (canCreate && busyId == null) ({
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
                            onDelete = if (canDeleteHosts) ({ deleting = host }) else null,
                            dragHandle = if (reorderActive) {
                                {
                                    ReorderGripHandle(
                                        dragReorder.handleModifier(host.id),
                                        onMoveUp = { dragReorder.moveBy(host.id, -1) },
                                        onMoveDown = { dragReorder.moveBy(host.id, 1) }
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

    activeEditor?.let { current ->
        HostEditorDialog(
            initial = current.initial,
            session = current.session,
            draft = current.draft,
            saving = current.saving,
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
                        editor.failSave(operation.requestId, message)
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
                scope.launch {
                    runCatching { PanelApi.deleteHost(session, target.id) }
                        .onSuccess { toast = msgDeleted; load() }
                        .onFailure { banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
                    deleting = null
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
        val titleRes = if (actionName == "delete") R.string.host_bulk_delete_title else labelRes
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

/** فیلترهای پیشرفتهٔ پنل برای هاست‌ها: چهار گروهِ برچسب‌دار با چیپ‌های
 * جریان‌دار — قبلاً یک ردیفِ اسکرولِ افقی بود و بیشترِ چیپ‌ها پنهان بودند.
 * «Disabled» (وضعیتِ کاربر) و «Disable host» (وضعیتِ خودِ هاست) تکراری
 * نیستند؛ برچسبِ گروه همین تفاوت را روشن می‌کند. */
@Composable
private fun HostFilterRow(
    statusFilters: Set<String>,
    onStatusToggle: (String) -> Unit,
    tagFilters: Set<String>,
    allTags: List<String>,
    onTagToggle: (String) -> Unit,
    securityFilter: String?,
    onSecuritySelect: (String) -> Unit,
    disabledFilter: Boolean?,
    onDisabledSelect: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        HostFilterGroup(stringResource(R.string.host_editor_user_status)) {
            listOf(
                "active" to stringResource(R.string.active),
                "disabled" to stringResource(R.string.disabled),
                "limited" to stringResource(R.string.limited),
                "expired" to stringResource(R.string.expired),
                "on_hold" to stringResource(R.string.on_hold)
            ).forEach { (value, label) ->
                PGFilterChip(label, value in statusFilters) { onStatusToggle(value) }
            }
        }
        HostFilterGroup(stringResource(R.string.host_security)) {
            HostSecurity.ALL.forEach { value ->
                PGFilterChip(securityLabel(value), securityFilter == value) { onSecuritySelect(value) }
            }
        }
        HostFilterGroup(stringResource(R.string.infra_filter_host_state)) {
            PGFilterChip(stringResource(R.string.host_toggle_enable), disabledFilter == false) { onDisabledSelect(false) }
            PGFilterChip(stringResource(R.string.host_toggle_disable), disabledFilter == true) { onDisabledSelect(true) }
        }
        if (allTags.isNotEmpty()) {
            HostFilterGroup(stringResource(R.string.col_inbound)) {
                allTags.forEach { tag ->
                    PGFilterChip(tag, tag in tagFilters) { onTagToggle(tag) }
                }
            }
        }
    }
}

@Composable
private fun HostFilterGroup(label: String, content: @Composable () -> Unit) {
    val theme = LocalThemeState.current
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
        Text(
            label, fontSize = DsFont.Small, fontWeight = FontWeight.SemiBold,
            color = theme.mutedColor
        )
        PGWrapRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalGap = DsSpacing.Sm,
            verticalGap = DsSpacing.Xxs
        ) { content() }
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
                add(InfraInfoLine(stringResource(R.string.col_address), address, "host_readable_address"))
                add(InfraInfoLine(stringResource(R.string.col_inbound), inbound, "host_readable_inbound"))
                add(InfraInfoLine(stringResource(R.string.col_priority), priority, "host_readable_priority"))
                if (statuses != null) add(
                    InfraInfoLine(
                        stringResource(R.string.host_editor_user_status), statuses,
                        "host_readable_status", technical = false
                    )
                )
            },
            dot = if (host.isDisabled) theme.mutedColor else DsSemantic.Success,
            dotDescription = stringResource(
                if (host.isDisabled) R.string.host_disabled_badge else R.string.active
            ),
            muted = host.isDisabled, busy = busy, actions = actions, onEdit = onEdit,
            selected = selected, onToggleSelect = onToggleSelect, dragHandle = dragHandle,
            slots = slots, nameTag = "host_readable_name", rowTag = "host_readable_row"
        )
    } else {
        InfraTableRow(
            columns = HOST_COLUMNS,
            name = host.remark,
            cells = listOf(address, inbound, priority),
            dot = if (host.isDisabled) theme.mutedColor else DsSemantic.Success,
            dotDescription = stringResource(
                if (host.isDisabled) R.string.host_disabled_badge else R.string.active
            ),
            muted = host.isDisabled,
            busy = busy,
            actions = actions,
            onEdit = onEdit,
            selected = selected,
            onToggleSelect = onToggleSelect,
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
    if (onEdit != null) add(InfraRowAction(R.string.qa_edit) { onEdit() })
    if (onToggle != null) add(
        InfraRowAction(if (host.isDisabled) R.string.host_toggle_enable else R.string.host_toggle_disable) { onToggle() }
    )
    // ترتیبِ منوی پنل: ویرایش، فعال/غیرفعال، تکثیر، حذف.
    if (onDuplicate != null) add(InfraRowAction(R.string.host_duplicate) { onDuplicate() })
    if (onDelete != null) add(InfraRowAction(R.string.delete_host, danger = true) { onDelete() })
}

/** برچسبِ فارسی/انگلیسیِ `security` — مقدارِ خامِ پنل نگاشت می‌شود. */
@Composable
private fun securityLabel(value: String): String = when (value) {
    HostSecurity.NONE -> stringResource(R.string.host_security_none)
    HostSecurity.TLS -> stringResource(R.string.host_security_tls)
    else -> stringResource(R.string.host_security_inbound_default)
}
