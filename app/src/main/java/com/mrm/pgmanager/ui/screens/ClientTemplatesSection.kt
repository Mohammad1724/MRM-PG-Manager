package com.mrm.pgmanager.ui.screens
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.pgFieldSurface
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.ClientTemplateType
import com.mrm.pgmanager.data.model.ClientTemplateValidation
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.components.PGBadge
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.SelectionBarOverlay
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.CheckboxGlyph
import com.mrm.pgmanager.ui.dialogs.ChipSelector
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Panel bulk delete rejects the WHOLE batch when it would leave a type
 * with no template (`total_count <= selected_of_type`), and system
 * templates are undeletable. Selection must therefore always leave at
 * least one template of each type unselected.
 */
internal fun clientTemplateDeletable(
    template: ClientTemplate, templates: List<ClientTemplate>
): Boolean = !template.isSystem &&
    templates.count { it.templateType == template.templateType } > 1

/** True when adding [template] to [selectedIds] still leaves one of its type. */
internal fun canSelectClientTemplate(
    template: ClientTemplate, templates: List<ClientTemplate>, selectedIds: Set<Int>
): Boolean {
    if (!clientTemplateDeletable(template, templates)) return false
    if (template.id in selectedIds) return true
    val totalOfType = templates.count { it.templateType == template.templateType }
    val selectedOfType = templates.count {
        it.templateType == template.templateType && it.id in selectedIds
    }
    return selectedOfType + 1 < totalOfType ||
        templates.any {
            it.templateType == template.templateType && it.id !in selectedIds && it.id != template.id
        }
}

/**
 * Select-all over the visible rows, capped so one template per type
 * stays unselected (preferring to keep the default, then a system
 * template, then the first visible one). Returns the new selection and
 * whether anything was held back.
 */
internal fun clientTemplateSelectAll(
    templates: List<ClientTemplate>,
    visible: List<ClientTemplate>,
    selectedIds: Set<Int>
): Pair<Set<Int>, Boolean> {
    var result = selectedIds
    var heldBack = false
    val candidates = visible.filter { clientTemplateDeletable(it, templates) }
    for ((type, ofType) in candidates.groupBy { it.templateType }) {
        val totalOfType = templates.count { it.templateType == type }
        val alreadySelected = templates.count { it.templateType == type && it.id in result }
        // At most total-1 of the type may be selected in total.
        var room = (totalOfType - 1 - alreadySelected).coerceAtLeast(0)
        val ordered = ofType.sortedWith(
            compareBy<ClientTemplate> { it.isDefault }.thenBy { it.id }
        )
        for (template in ordered) {
            if (template.id in result) continue
            if (room > 0) {
                result = result + template.id
                room--
            } else {
                heldBack = true
            }
        }
    }
    return result to heldBack
}

/** Selection trimmed to a panel-acceptable bulk-delete set (stale-list guard). */
internal fun clientTemplateBulkSelection(
    templates: List<ClientTemplate>, selectedIds: Set<Int>
): Set<Int> {
    var result = selectedIds intersect templates
        .filter { clientTemplateDeletable(it, templates) }.map { it.id }.toSet()
    for ((type, ofType) in templates.groupBy { it.templateType }) {
        val selectedOfType = ofType.filter { it.id in result }
        if (selectedOfType.size >= ofType.size && selectedOfType.isNotEmpty()) {
            val keeper = selectedOfType.firstOrNull { it.isDefault } ?: selectedOfType.first()
            result = result - keeper.id
        }
    }
    return result
}

/** نام / نوع / پرچم‌ها («پیش‌فرض · سیستمی» به‌جای دو چیپ سبز و خاکستری). */
private val CT_COLUMNS = listOf(
    InfraColumn(R.string.col_name, 1.25f),
    InfraColumn(R.string.col_type, 0.9f),
    InfraColumn(R.string.col_flags, 0.85f)
)

/**
 * بخشِ «قالب‌های کلاینت» — فهرست، فیلتر بر اساسِ نوع، ساخت، ویرایش و حذف.
 *
 * این با «قالبِ کاربر» (`/api/user_templates`) فرق دارد: آن یکی *الگوی ساختِ
 * کاربر* است (حجم/مدت/گروه)، این یکی *محتوای خروجیِ اشتراک* برای کلاینت‌ها
 * (Clash / Xray / sing-box / user-agent). اشتباه‌گرفتنشان رایج است، پس در متنِ
 * خالی هم توضیح داده شده.
 *
 * دو قاعدهٔ پنل که UI هم رعایتشان می‌کند:
 *  • `template_type` پس از ساخت تغییر نمی‌کند (`ClientTemplateModify` آن را ندارد)؛
 *  • قالبِ سیستمی (`is_system`) حذف نمی‌شود — دکمهٔ حذف برایش نشان داده نمی‌شود.
 */
@Composable
internal fun ClientTemplatesSection(session: Session) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val theme = LocalThemeState.current
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val sectionMemory = memory.bucket("panel-client-templates")
    val scope = sectionMemory.scope

    val key = PanelCache.clientTemplatesKey(session)
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canRead = com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read")
    // Only restore cached data after this session's read permission is verified (cf. Cores).
    var templates by sectionMemory.retain("templates") { mutableStateOf(emptyList<ClientTemplate>()) }
    var loading by sectionMemory.retain("loading") { mutableStateOf(true) }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var typeFilter by sectionMemory.retain("typeFilter") { mutableStateOf("") }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }
    // null = بسته، ClientTemplate با id = 0 = «ساختِ جدید».
    var editing by sectionMemory.retain("editing") { mutableStateOf<ClientTemplate?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<ClientTemplate?>(null) }
    var selectedIds by sectionMemory.retain("selectedIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by sectionMemory.retain("bulkConfirm") { mutableStateOf(false) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var busyId by sectionMemory.retain("busyId") { mutableStateOf<Int?>(null) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }

    val msgCreated = stringResource(R.string.ct_created)
    val msgUpdated = stringResource(R.string.ct_updated)
    val msgDeleted = stringResource(R.string.ct_deleted)

    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    suspend fun load() {
        val request = ++loadRequest
        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read")) {
            templates = emptyList(); loading = false; refreshing = false; loadError = null
            PanelCache.invalidate(key)
            return
        }
        refreshing = true
        try {
            val result = PanelApi.clientTemplates(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read")) {
                templates = result; loadError = null; PanelCache.put(key, result)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest) {
                val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(error)
                if (kind == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN || kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) {
                    templates = emptyList(); PanelCache.invalidate(key)
                }
                loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
            }
        } finally {
            if (request == loadRequest) { loading = false; refreshing = false }
        }
    }

    LaunchedEffect(session, canRead) {
        if (!canRead) {
            load()
        } else {
            val cached = PanelCache.get<List<ClientTemplate>>(key)
            templates = cached ?: emptyList()
            loading = cached == null
            if (cached == null || !PanelCache.isFresh(key)) load()
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2200)
            toast = null
        }
    }

    val filtered = remember(templates, query, typeFilter) {
        val q = query.trim()
        templates.filter { t ->
            (typeFilter.isEmpty() || t.templateType == typeFilter) &&
                (q.isEmpty() || t.name.contains(q, ignoreCase = true) ||
                    t.templateType.contains(q, ignoreCase = true))
        }
    }
    val canCreate = com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "create")
    val canUpdate = canRead && com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "update")
    val canDelete = canRead && com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "delete")

    // Prune against the full list, not the search/type-filtered one.
    // Panel refuses deleting the last template of a type (and system ones).
    fun deletable(template: ClientTemplate): Boolean =
        clientTemplateDeletable(template, templates)
    LaunchedEffect(templates, canDelete) {
        selectedIds = if (canDelete) {
            selectedIds intersect templates.filter { deletable(it) }.map { it.id }.toSet()
        } else emptySet()
    }
    // Templates have no status dot and no drag grip.
    val templateSlots = InfraSlots(selection = canDelete, dot = false)
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val controlsActive = query.isNotBlank() || typeFilter.isNotBlank()
    val showControls = canRead && (templates.isNotEmpty() || controlsActive)
    val initialLoading = loading && templates.isEmpty()
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    RegisterSectionRefresh(
        refreshing = refreshing && templates.isNotEmpty(),
        onRefresh = if (canRead) ({ scope.launch { loading = templates.isEmpty(); load() } }) else null
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val readableRows = maxWidth < 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    InfraScrollableContent(
        listTag = "infra_templates_list",
        refreshing = refreshing && !initialLoading,
        onRefresh = if (canRead) ({ scope.launch { load() } }) else null,
        header = {
            Column(Modifier.fillMaxWidth()) {
                AnimatedInfraBanner(text = toast, success = true, bottomSpacing = DsSpacing.Mid)
                AnimatedInfraBanner(text = banner, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
                AnimatedInfraBanner(text = if (canRead && templates.isNotEmpty()) loadError else null, success = false, bottomSpacing = DsSpacing.Mid) { loadError = null }
                val addTemplate: (() -> Unit)? =
                    if (canCreate && !bulkBusy && busyId == null) ({
                        editing = ClientTemplate(
                            id = 0, name = "", templateType = ClientTemplateType.CLASH, content = ""
                        )
                    }) else null
                if (showControls || addTemplate != null) InfraSearchRow(
                    query = query, onQueryChange = { query = it },
                    placeholder = stringResource(R.string.search_ct),
                    showSearch = showControls,
                    filterActiveCount = if (showControls) {
                        if (typeFilter.isBlank()) 0 else 1
                    } else null,
                    filterTag = "template_filters",
                    onToggleFilters = { filtersExpanded = !filtersExpanded },
                    onAdd = addTemplate,
                    addLabel = stringResource(R.string.ct_create)
                )
                if (showControls) {
                    // فیلترِ نوع؛ «همه» با رشتهٔ خالی نشان داده می‌شود تا state ساده بماند.
                    InventoryFilterPanel(activeCount = if (typeFilter.isBlank()) 0 else 1,
                        onClear = { typeFilter = "" }, tag = "template_filters",
                        expanded = filtersExpanded) {
                    // Single-select type filter: radio semantics in a
                    // selectableGroup, like the host single-select filters.
                    PGWrapRow(
                        modifier = Modifier.fillMaxWidth().selectableGroup(),
                        horizontalGap = DsSpacing.Xs,
                        verticalGap = DsSpacing.Xxs
                    ) {
                        val chips = listOf("" to stringResource(R.string.ct_filter_all)) +
                            ClientTemplateType.ALL.map { it to templateTypeLabel(it) }
                        chips.forEach { (value, label) ->
                            com.mrm.pgmanager.ui.components.PGFilterChip(
                                label = label,
                                selected = typeFilter == value,
                                role = Role.RadioButton,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("infra_template_filter_${value.ifEmpty { "all" }}")
                            ) { typeFilter = value }
                        }
                    }
                    }
                }
                if (canRead && templates.isNotEmpty() && filtered.isNotEmpty() && !readableRows) {
                    InfraTableHeader(CT_COLUMNS, templateSlots)
                }
            }
        },
        overlay = {
            SelectionBarOverlay(visible = canRead && selectedIds.isNotEmpty()) {
                val selectable = filtered.filter { deletable(it) }
                InfraBulkBar(
                    count = selectedIds.size,
                    busy = bulkBusy,
                    // "All" means everything the panel would let us delete:
                    // one template per type always stays unselected.
                    allSelected = selectable.isNotEmpty() &&
                        clientTemplateSelectAll(templates, selectable, selectedIds).first
                            .all { it in selectedIds } &&
                        selectable.any { it.id in selectedIds },
                    onSelectAllToggle = {
                        val visible = selectable.map { it.id }.toSet()
                        if (visible.isNotEmpty() && visible.all { it in selectedIds }) {
                            selectedIds = selectedIds - visible
                        } else {
                            // Never select every template of a type: the
                            // panel would reject the whole bulk delete.
                            val (capped, heldBack) =
                                clientTemplateSelectAll(templates, selectable, selectedIds)
                            selectedIds = capped
                            if (heldBack) banner = context.getString(R.string.ct_last_of_type)
                        }
                    },
                    onClose = { selectedIds = emptySet() },
                    actions = buildList {
                        if (canDelete) add(
                            InfraBulkAction(
                                stringResource(R.string.delete_ct), AppIcon.Delete,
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
                accessState == com.mrm.pgmanager.data.AdminAccessState.Loading -> item(key = "templates_access_loading") {
                InfraSkeletonRows(slots = templateSlots, readable = readableRows, modifier = dsStateItem())
            }
            !canRead -> item(key = "templates_permission") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.infra_read_permission),
                    subtitle = if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) stringResource(R.string.access_unavailable) else stringResource(R.string.infra_read_permission_hint, "client_templates.read"),
                    icon = AppIcon.Lock
                )
            }
            loading && templates.isEmpty() -> item(key = "templates_loading") {
                InfraSkeletonRows(slots = templateSlots, readable = readableRows, modifier = dsStateItem())
            }
            loadError != null && templates.isEmpty() -> item(key = "templates_error") {
                MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { loading = true; load() } }, message = loadError)
            }
            filtered.isEmpty() && controlsActive -> item(key = "templates_no_results") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(R.string.no_results),
                    subtitle = stringResource(R.string.no_results_hint),
                    icon = AppIcon.Search
                ) {
                    PGSecondaryButton(
                        stringResource(R.string.clear_filter),
                        onClick = { query = ""; typeFilter = "" }
                    )
                }
            }
            templates.isEmpty() -> item(key = "templates_empty") {
                MrmEmptyState(modifier = dsStateItem(),
                    title = stringResource(R.string.no_ct),
                    subtitle = stringResource(R.string.no_ct_hint),
                    icon = AppIcon.Template
                ) {
                    if (canCreate && !bulkBusy && busyId == null) PGPrimaryButton(
                        stringResource(R.string.ct_create),
                        onClick = {
                            editing = ClientTemplate(
                                id = 0, name = "", templateType = ClientTemplateType.CLASH, content = ""
                            )
                        },
                        icon = AppIcon.Add
                    )
                }
            }
            else -> itemsIndexed(filtered, key = { _, template -> template.id }) { index, template ->
                Box(dsAnimateItem().listIntro(requireNotNull(intro), index)) {
                    ClientTemplateRow(
                        template = template,
                        busy = busyId == template.id,
                        selected = template.id in selectedIds,
                        onToggleSelect = if (canDelete && deletable(template)) ({
                            selectedIds = when {
                                template.id in selectedIds -> selectedIds - template.id
                                canSelectClientTemplate(template, templates, selectedIds) ->
                                    selectedIds + template.id
                                else -> {
                                    banner = context.getString(R.string.ct_last_of_type)
                                    selectedIds
                                }
                            }
                        }) else null,
                        selectionEnabled = !bulkBusy,
                        onEdit = if (canUpdate && !bulkBusy && busyId == null) ({ editing = template }) else null,
                        // پنل تکثیر را فقط برای قالب غیرسیستمی نشان می‌دهد.
                        onDuplicate = if (canCreate && !template.isSystem && busyId == null && !bulkBusy) ({
                            busyId = template.id
                            scope.launch {
                                if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read") ||
                                    !com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "create")) {
                                    banner = context.getString(R.string.err_forbidden_panel)
                                    busyId = null
                                    return@launch
                                }
                                runCatching {
                                    PanelApi.duplicateClientTemplate(session, template)
                                }.onSuccess {
                                    toast = context.getString(
                                        R.string.ct_duplicate_success, template.name
                                    )
                                    load()
                                }.onFailure {
                                    banner = com.mrm.pgmanager.utils.ApiErrorMapper
                                        .friendly(context, it)
                                }
                                busyId = null
                            }
                        }) else null,
                        onDelete = if (canDelete && deletable(template) && !bulkBusy && busyId == null) ({ deleting = template }) else null,
                        readable = readableRows,
                        slots = templateSlots
                    )
                }
            }
        }
    }
    }

    // Keep mounted on permission loss (like API keys): save rechecks and
    // surfaces forbidden instead of vanishing/resurrecting with its draft.
    editing?.let { target ->
        ClientTemplateEditorDialog(
            initial = target,
            isCreate = target.id == 0,
            onDismiss = { memory.forget("panel-client-template-editor:${target.id}"); editing = null },
            onSave = { name, type, content, isDefault, onResult ->
                scope.launch {
                    val creating = target.id == 0
                    if ((!creating && !com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read")) ||
                        !com.mrm.pgmanager.data.AdminAccess.canFor(
                            session, "client_templates", if (creating) "create" else "update"
                        )) {
                        onResult(context.getString(R.string.err_forbidden_panel), false)
                        return@launch
                    }
                    runCatching {
                        if (creating) PanelApi.createClientTemplate(session, name, type, content, isDefault)
                        else PanelApi.modifyClientTemplateSafely(session, target, name, content, isDefault)
                    }.onSuccess {
                        memory.forget("panel-client-template-editor:${target.id}")
                        editing = null
                        toast = if (creating) msgCreated else msgUpdated
                        load()
                    }.onFailure { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        onResult(
                            if (e is com.mrm.pgmanager.data.api.StaleEditException)
                                context.getString(R.string.stale_edit_conflict)
                            else com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e),
                            com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED)
                    }
                }
            }
        )
    }

    deleting?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.delete_ct),
            message = stringResource(R.string.delete_ct_confirm, target.name),
            confirmLabel = stringResource(R.string.delete_ct),
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                // Double-tap guard: claim the row and close before launching.
                if (busyId != null) return@ConfirmActionDialog
                busyId = target.id
                deleting = null
                scope.launch {
                    if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read") ||
                        !com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "delete")) {
                        banner = context.getString(R.string.err_forbidden_panel)
                        busyId = null
                        return@launch
                    }
                    runCatching { PanelApi.deleteClientTemplate(session, target.id) }
                        .onSuccess { toast = msgDeleted; load() }
                        .onFailure {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                        }
                    busyId = null
                }
            }
        )
    }

    if (bulkConfirm && selectedIds.isNotEmpty()) {
        ConfirmActionDialog(
            title = stringResource(R.string.ct_bulk_title),
            message = stringResource(R.string.ct_bulk_confirm, selectedIds.size) +
                infraBulkPreview(templates.filter { it.id in selectedIds }.map { it.name }),
            confirmLabel = stringResource(R.string.delete_ct),
            danger = true,
            onDismiss = { bulkConfirm = false },
            onConfirm = {
                bulkConfirm = false
                // Re-validate against the current list: a stale selection
                // covering every template of a type would be rejected
                // whole by the panel, deleting nothing.
                val acceptable = clientTemplateBulkSelection(templates, selectedIds)
                if (acceptable.size != selectedIds.size) {
                    selectedIds = acceptable
                    banner = context.getString(R.string.ct_last_of_type)
                } else if (!bulkBusy) {
                    bulkBusy = true
                    val ids = selectedIds
                    scope.launch {
                        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "read") ||
                            !com.mrm.pgmanager.data.AdminAccess.canFor(session, "client_templates", "delete")) {
                            banner = context.getString(R.string.err_forbidden_panel)
                            bulkBusy = false
                            return@launch
                        }
                        runCatching { PanelApi.bulkDeleteClientTemplates(session, ids) }
                            .onSuccess { count ->
                                toast = context.getString(R.string.ct_bulk_deleted_fmt, count)
                                // Partial success: keep selection unless all ids acted.
                                if (count >= ids.size) selectedIds = selectedIds - ids
                                load()
                            }
                            .onFailure { banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
                        bulkBusy = false
                    }
                }
            }
        )
    }
}


/** یک ردیفِ قالب: نام، نوع، و بج‌های پیش‌فرض/سیستمی. */
@Composable
internal fun ClientTemplateRow(
    template: ClientTemplate,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDuplicate: (() -> Unit)? = null,
    busy: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    selectionEnabled: Boolean = true,
    readable: Boolean = false,
    slots: InfraSlots? = null
) {
    val flags = listOfNotNull(
        if (template.isDefault) stringResource(R.string.ct_default_badge) else null,
        if (template.isSystem) stringResource(R.string.ct_system_badge) else null
    )
    val rowActions = buildList {
        if (onEdit != null) add(InfraRowAction(R.string.infra_modify) { onEdit() })
        if (onDuplicate != null) add(InfraRowAction(R.string.ct_duplicate) { onDuplicate() })
        if (onDelete != null) add(InfraRowAction(R.string.delete_ct, danger = true) { onDelete() })
    }
    if (readable) {
        InfraReadableRow(
            name = template.name,
            lines = listOf(
                InfraInfoLine(
                    stringResource(R.string.col_type), templateTypeLabel(template.templateType),
                    technical = false
                ),
                InfraInfoLine(
                    stringResource(R.string.ct_default_badge),
                    stringResource(if (template.isDefault) R.string.infra_value_yes else R.string.infra_value_no),
                    technical = false
                ),
                InfraInfoLine(
                    stringResource(R.string.ct_system_badge),
                    stringResource(if (template.isSystem) R.string.infra_value_yes else R.string.infra_value_no),
                    technical = false
                )
            ),
            busy = busy, actions = rowActions, onEdit = onEdit,
            selected = selected, onToggleSelect = onToggleSelect, selectionEnabled = selectionEnabled, slots = slots,
            fullWidthDetails = true, detailsGrid = true,
            rowTag = "template_readable_row", nameTag = "template_readable_name"
        )
        return
    }
    InfraTableRow(
        columns = CT_COLUMNS,
        name = template.name,
        cells = listOf(
            templateTypeLabel(template.templateType),
            flags.joinToString(" · ").ifEmpty { "—" }
        ),
        dot = null,
        busy = busy,
        actions = rowActions,
        onEdit = onEdit,
        selected = selected,
        onToggleSelect = onToggleSelect,
        selectionEnabled = selectionEnabled,
        slots = slots
    )
}

/** برچسبِ نوعِ قالب؛ نوعِ ناشناخته همان مقدارِ خامِ پنل نمایش داده می‌شود. */
@Composable
private fun templateTypeLabel(type: String): String = when (type) {
    ClientTemplateType.CLASH -> stringResource(R.string.ct_type_clash)
    ClientTemplateType.XRAY -> stringResource(R.string.ct_type_xray)
    ClientTemplateType.SING_BOX -> stringResource(R.string.ct_type_singbox)
    ClientTemplateType.USER_AGENT -> stringResource(R.string.ct_type_user_agent)
    ClientTemplateType.GRPC_USER_AGENT -> stringResource(R.string.ct_type_grpc_user_agent)
    else -> type
}

/**
 * دیالوگِ ساخت/ویرایشِ قالب.
 *
 * محتوا می‌تواند هزاران کاراکتر باشد (کلِ فایلِ YAML/JSON)، پس:
 *  • یک ناحیهٔ اسکرول‌شونده با فونتِ monospace (چندخطی) به‌جای فیلدِ تک‌خطی؛
 *  • شمارندهٔ کاراکتر برای اینکه کاربر بفهمد محتوا کامل آمده یا نه؛
 *  • نوع فقط در حالتِ ساخت قابلِ انتخاب است (قاعدهٔ پنل).
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ClientTemplateEditorDialog(
    initial: ClientTemplate,
    isCreate: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: String,
        content: String,
        isDefault: Boolean,
        onResult: (String, Boolean) -> Unit
    ) -> Unit
) {
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val editorMemory = memory.bucket("panel-client-template-editor:${initial.id}")
    val theme = LocalThemeState.current
    var name by editorMemory.retain("name") { mutableStateOf(initial.name) }
    var type by editorMemory.retain("type") { mutableStateOf(initial.templateType) }
    // در حالتِ ساخت، پنل برای هر نوع یک محتوای پیش‌فرضِ آماده می‌گذارد؛ اپ هم
    // با همان متن‌ها شروع می‌کند و با عوض‌شدنِ نوع، محتوا هم عوض می‌شود.
    val initialContent = if (isCreate && initial.content.isBlank()) {
        com.mrm.pgmanager.data.model.ClientTemplateDefaults.contentFor(initial.templateType)
    } else initial.content
    var content by editorMemory.retain("content") { mutableStateOf(initialContent) }
    var isDefault by editorMemory.retain("isDefault") { mutableStateOf(initial.isDefault) }
    var writeBlocked by editorMemory.retain("writeBlocked") { mutableStateOf(false) }
    var saving by editorMemory.retain("saving") { mutableStateOf(false) }
    var touched by editorMemory.retain("touched") { mutableStateOf(false) }
    var serverError by editorMemory.retain("serverError") { mutableStateOf<String?>(null) }
    val contentInteraction = remember { MutableInteractionSource() }
    val contentFocused by contentInteraction.collectIsFocusedAsState()
    val contentLabel = stringResource(R.string.ct_content)

    val errorKey = ClientTemplateValidation.validate(name, content)
        ?: ClientTemplateValidation.validateContent(type, content)
    val errName = stringResource(R.string.err_ct_name)
    val errNameLong = stringResource(R.string.err_ct_name_long)
    val errContent = stringResource(R.string.err_ct_content)
    val errContentJson = stringResource(R.string.ct_invalid_json)
    val errContentUa = stringResource(R.string.ct_invalid_ua)
    val errorText = when {
        serverError != null -> serverError
        !touched -> null
        errorKey == ClientTemplateValidation.ERR_NAME -> errName
        errorKey == ClientTemplateValidation.ERR_NAME_LONG -> errNameLong
        errorKey == ClientTemplateValidation.ERR_CONTENT -> errContent
        errorKey == ClientTemplateValidation.ERR_CONTENT_JSON -> errContentJson
        errorKey == ClientTemplateValidation.ERR_CONTENT_UA -> errContentUa
        else -> null
    }
    val nameError = when {
        !touched -> null
        errorKey == ClientTemplateValidation.ERR_NAME -> errName
        errorKey == ClientTemplateValidation.ERR_NAME_LONG -> errNameLong
        else -> null
    }
    val contentError = when {
        !touched -> null
        errorKey == ClientTemplateValidation.ERR_CONTENT -> errContent
        errorKey == ClientTemplateValidation.ERR_CONTENT_JSON -> errContentJson
        errorKey == ClientTemplateValidation.ERR_CONTENT_UA -> errContentUa
        else -> null
    }
    val canSave = errorKey == null && !saving && !writeBlocked
    val charCount = stringResource(R.string.ct_chars_fmt, content.length)
    val dirty = name != initial.name || type != initial.templateType ||
        content != initialContent || isDefault != initial.isDefault
    var discardConfirmation by editorMemory.retain("discardConfirmation") { mutableStateOf(false) }
    fun requestDismiss() {
        if (saving) return
        if (dirty) discardConfirmation = true else onDismiss()
    }

    com.mrm.pgmanager.ui.components.AppEditorPage(onBack = ::requestDismiss, key = "client-template") {
        androidx.compose.runtime.CompositionLocalProvider(
            com.mrm.pgmanager.ui.components.LocalFormEnabled provides (!saving && !writeBlocked)
        ) {
        Column(
            Modifier.fillMaxSize()
                .padding(bottom = DsSpacing.Md)
        ) {
            InfraEditorHeader(
                page = true,
                icon = AppIcon.Template,
                title = stringResource(if (isCreate) R.string.ct_create else R.string.ct_edit),
                subtitle = stringResource(R.string.ct_subtitle),
                onClose = { requestDismiss() },
                closeEnabled = !saving
            )
            Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                    InfraFieldLabel(
                        stringResource(R.string.ct_name),
                        color = if (nameError != null) theme.dangerTextColor else null
                    )
                    CompactGlassField(
                        value = name,
                        onValueChange = { name = it; touched = true; serverError = null },
                        placeholder = stringResource(R.string.ct_name_hint),
                        keyboardType = KeyboardType.Text,
                        leadingAppIcon = AppIcon.Template
                    )
                    // نامِ خالی بی‌صدا ذخیره را قفل نمی‌کند: راهنما همیشه زیر فیلد است
                    // و پس از تلاش برای ذخیره به خطای قرمزِ همان فیلد تبدیل می‌شود.
                    when {
                        nameError != null -> AnimatedInfraFieldError(nameError)
                        name.isBlank() -> Text(
                            errName, fontSize = DsFont.Caption, color = theme.mutedColor
                        )
                    }
                }

                if (isCreate) {
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                        InfraFieldLabel(stringResource(R.string.ct_type))
                        ChipSelector(
                            values = ClientTemplateType.ALL,
                            labels = ClientTemplateType.ALL.map { templateTypeLabel(it) },
                            selected = type,
                            onSelect = {
                                // Only swap in the new type's default when the content is
                                // still untouched/default; never overwrite typed content.
                                val untouched = content.isBlank() ||
                                    content == com.mrm.pgmanager.data.model.ClientTemplateDefaults.contentFor(type)
                                type = it
                                if (untouched) {
                                    content = com.mrm.pgmanager.data.model.ClientTemplateDefaults.contentFor(it)
                                }
                                serverError = null
                            }
                        )
                    }
                } else {
                    // نوع پس از ساخت تغییر نمی‌کند؛ به‌جای چیپِ غیرفعال، متنِ ثابت + دلیل.
                    Row(
                        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        PGBadge(templateTypeLabel(type), theme.accentPrimary)
                        Text(
                            stringResource(R.string.ct_type_locked),
                            fontSize = DsFont.Small, color = theme.mutedColor
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        InfraFieldLabel(
                            stringResource(R.string.ct_content),
                            color = if (contentError != null) theme.dangerTextColor else null
                        )
                        Text(charCount, fontSize = DsFont.Small, color = theme.mutedColor)
                    }
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 220.dp)
                            .pgFieldSurface(theme, contentFocused)
                            .padding(DsSpacing.Mid)
                    ) {
                        // بدونِ verticalScrollِ دستی: فیلدِ متنی داخلِ قابِ محدود خودش
                        // اسکرول می‌شود؛ اسکرولِ تو در تو با اسکرولِ شیت می‌جنگید.
                        androidx.compose.foundation.text.BasicTextField(
                            value = content,
                            onValueChange = { content = it; touched = true; serverError = null },
                            textStyle = TextStyle(
                                color = theme.inkColor, fontSize = DsFont.Caption,
                                fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr
                            ),
                            interactionSource = contentInteraction,
                            cursorBrush = SolidColor(theme.inkColor),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 220.dp)
                                .semantics { contentDescription = contentLabel },
                            enabled = !saving && !writeBlocked
                        )
                        if (content.isEmpty()) Text(
                            stringResource(R.string.ct_content_hint),
                            fontSize = DsFont.Caption, color = theme.tertiaryColor
                        )
                    }
                    AnimatedInfraFieldError(contentError)
                }

                // Single 48dp toggleable target (glyph + label), gated by
                // busy/write-blocked like every other control in the form.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                        .toggleable(
                            value = isDefault,
                            // Panel: default cannot be unset directly.
                            enabled = !saving && !writeBlocked && !initial.isDefault,
                            role = Role.Checkbox
                        ) { isDefault = it },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                ) {
                    CheckboxGlyph(selected = isDefault)
                    Text(
                        stringResource(R.string.ct_default), fontSize = DsFont.Body, color = theme.inkColor
                    )
                }
                if (initial.isDefault) Text(
                    stringResource(R.string.ct_default_unset_hint),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
            }
            // خلاصهٔ فوتر می‌ماند (خطای سرور/اعتبارسنجی)؛ جزئیات کنار خودِ فیلد است.
            errorText?.let {
                Text(
                    it, fontSize = DsFont.Caption, color = theme.dangerTextColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Xs)
                )
            }
            InfraEditorFooter(
                cancelLabel = stringResource(R.string.cancel),
                saveLabel = stringResource(R.string.save_changes),
                onCancel = { requestDismiss() },
                onSave = {
                    touched = true
                    if (canSave) {
                        saving = true
                        serverError = null
                        // مثلِ پنل: JSON موقعِ ذخیره مرتب (pretty) می‌شود.
                        onSave(
                            name.trim(), type,
                            ClientTemplateValidation.normalizeContent(type, content),
                            isDefault
                        ) { err, blocked ->
                            writeBlocked = blocked
                            saving = false
                            serverError = err
                        }
                    }
                },
                // ذخیره با نامِ خالی هم قابلِ لمس است تا خطای فیلد دیده شود؛
                // ولی فرمِ ویرایشِ دست‌نخورده ذخیرهٔ خالی نمی‌فرستد.
                saveEnabled = !saving && !writeBlocked && (isCreate || dirty),
                saving = saving
            )
        }
    }
    }
    if (discardConfirmation) {
        ConfirmActionDialog(
            title = stringResource(R.string.ue_discard_title),
            message = stringResource(R.string.ue_discard_msg),
            confirmLabel = stringResource(R.string.ue_discard_confirm),
            danger = true,
            onDismiss = { discardConfirmation = false },
            onConfirm = { discardConfirmation = false; if (!saving) onDismiss() }
        )
    }
}
