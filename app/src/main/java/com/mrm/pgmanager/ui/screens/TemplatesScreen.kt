package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.rememberFabScrollVisibility
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.TemplateFormFields
import com.mrm.pgmanager.data.model.TemplateOptions
import com.mrm.pgmanager.data.model.TemplateValidation
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.model.inStoredTemplateOrder
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.spinWhile
import com.mrm.pgmanager.ui.designsystem.DsTransition
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.dialogs.CheckboxGlyph
import com.mrm.pgmanager.ui.dialogs.ChipSelector
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.designsystem.rememberSheetAutoFocus
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive

/**
 * Group choices need `groups.read_simple` (simple list) or `groups.read`
 * (full list); the panel grants neither from the other, and the default
 * reseller role has only read_simple.
 */
private fun canReadGroupChoices(session: Session): Boolean =
    com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read_simple") ||
        com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")

/** Exact duration text for summaries: 36 h -> "1 days 12 hours", never "1 days". */
@Composable
private fun templateDurationText(seconds: Long): String {
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    val labels = mapOf(
        TemplateFormFields.DurationUnit.DAY to stringResource(R.string.tpl_days),
        TemplateFormFields.DurationUnit.HOUR to stringResource(R.string.tpl_hours),
        TemplateFormFields.DurationUnit.MINUTE to stringResource(R.string.tpl_minutes),
        TemplateFormFields.DurationUnit.SECOND to stringResource(R.string.tpl_seconds)
    )
    return TemplateFormFields.durationParts(seconds).joinToString(" ") { (count, unit) ->
        "${com.mrm.pgmanager.utils.localizedCount(count.toInt(), isFa)} ${labels[unit]}"
    }
}

/**
 * صفحهٔ مدیریت تمپلت‌های کاربر — فهرست، ساخت، ویرایش و حذف.
 *
 * چرا این صفحه لازم بود: اپ از قبل تمپلت‌ها را در پنج جا **مصرف** می‌کرد
 * (ساخت کاربر، ویرایش، جزئیات، ساخت گروهی، اعمال گروهی) ولی هیچ راهی برای
 * ساخت یا ویرایششان نداشت؛ کاربر مجبور بود به پنل وب برود.
 *
 * واحدها: پنل حجم را بایت و مدت را ثانیه می‌گیرد، ولی فرم گیگابایت و روز
 * می‌گیرد چون کاربر این‌طور فکر می‌کند. تبدیل فقط در همین فایل انجام می‌شود.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(session: Session, onOpenSettings: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settingsLabel = stringResource(R.string.app_settings)
    val refreshLabel = stringResource(R.string.refresh)
    val addTemplateLabel = stringResource(R.string.add_template)
    val theme = LocalThemeState.current
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val sectionMemory = memory.bucket("inventory-templates")
    val scope = sectionMemory.scope
    val canRead = com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read")

    val templatesKey = PanelCache.templatesKey(session)
    val templateGroupsKey = PanelCache.templateGroupsKey(session)
    var templates by sectionMemory.retain("templates") {
        mutableStateOf(PanelCache.get<List<UserTemplateItem>>(templatesKey) ?: emptyList())
    }
    var availableGroups by sectionMemory.retain("availableGroups") {
        mutableStateOf(PanelCache.get<List<Group>>(templateGroupsKey) ?: emptyList())
    }
    var loading by sectionMemory.retain("loading") {
        mutableStateOf(PanelCache.get<List<UserTemplateItem>>(templatesKey) == null)
    }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }

    val msgCreated = stringResource(R.string.template_created)
    val msgUpdated = stringResource(R.string.template_updated)
    val msgDeleted = stringResource(R.string.template_deleted)
    val msgLoadFailed = stringResource(R.string.load_failed)

    // ویرایشگر: null یعنی بسته. id=0 یعنی «ساخت جدید».
    var editing by sectionMemory.retain("editing") { mutableStateOf<UserTemplateItem?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<UserTemplateItem?>(null) }
    var deleteBusyId by sectionMemory.retain("deleteBusyId") { mutableStateOf<Int?>(null) }
    var selectedIds by sectionMemory.retain("selectedIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var bulkConfirm by sectionMemory.retain("bulkConfirm") { mutableStateOf<String?>(null) }
    var actionBusyId by sectionMemory.retain("actionBusyId") { mutableStateOf<Int?>(null) }
    var detail by sectionMemory.retain("detail") { mutableStateOf<UserTemplateItem?>(null) }
    // Optional group choices: failure is stored for the editor (where it is
    // relevant), never bannered permanently over the list.
    var groupsError by sectionMemory.retain("groupsError") { mutableStateOf<String?>(null) }
    // True only after a successful group-choices fetch: distinguishes
    // "selected group was deleted" from "choices never loaded".
    var groupsLoaded by sectionMemory.retain("groupsLoaded") { mutableStateOf(false) }

    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    suspend fun load(silent: Boolean = false) {
        val request = ++loadRequest
        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read")) {
            // Create-only role: no list, but group choices are still needed
            // to create (the panel requires at least one group), so load
            // them instead of leaving the create form a dead end.
            templates = emptyList()
            loading = false; loadError = null
            PanelCache.invalidate(templatesKey)
            if (canReadGroupChoices(session)) {
                refreshing = true
                try {
                    val choices = PanelApi.groups(session)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (request == loadRequest && canReadGroupChoices(session)) {
                        availableGroups = choices; groupsError = null; groupsLoaded = true
                        PanelCache.put(templateGroupsKey, choices)
                    }
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (request == loadRequest) {
                        groupsError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
                    }
                } finally {
                    if (request == loadRequest) refreshing = false
                }
            } else {
                availableGroups = emptyList(); groupsLoaded = false
                groupsError = context.getString(R.string.ar_groups_no_permission)
                refreshing = false
            }
            return
        }
        if (!silent && templates.isEmpty()) loading = true
        refreshing = true
        try {
            val result = PanelApi.userTemplates(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read")) {
                templates = result.inStoredTemplateOrder(SessionStore(context).readTemplateOrder(session)); loadError = null; PanelCache.put(templatesKey, templates)
            }
            if (canReadGroupChoices(session)) {
                try {
                    val choices = PanelApi.groups(session)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (request == loadRequest && canReadGroupChoices(session)) {
                        availableGroups = choices; groupsError = null; groupsLoaded = true; PanelCache.put(templateGroupsKey, choices)
                    }
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (request == loadRequest) {
                        groupsError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
                    }
                }
            } else {
                availableGroups = emptyList(); groupsLoaded = false
                groupsError = context.getString(R.string.ar_groups_no_permission)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read")) {
                val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(error)
                if (kind == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN || kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) {
                    templates = emptyList(); PanelCache.invalidate(templatesKey)
                }
                loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
            }
        } finally {
            if (request == loadRequest) { loading = false; refreshing = false }
        }
    }

    val canReadGroups = canReadGroupChoices(session)
    LaunchedEffect(session, canRead, canReadGroups) {
        if (!canRead) detail = null
        if (!canRead || !PanelCache.isFresh(templatesKey) ||
            (canReadGroups && groupsError != null)) load(silent = templates.isNotEmpty())
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2200)
            toast = null
        }
    }

    val filtered = remember(templates, query) {
        val q = query.trim()
        if (q.isEmpty()) templates
        else templates.filter { it.name.contains(q, ignoreCase = true) }
    }

    val canCreate = com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "create")
    val canUpdate = com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "update")
    val canDelete = com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "delete")
    // Selection exists only for a bulk action the role may run
    // (delete→templates.delete, enable/disable→templates.update).
    val canSelect = canRead && (canDelete || canUpdate)
    LaunchedEffect(templates, canSelect) {
        selectedIds = if (canSelect) selectedIds intersect templates.map { it.id }.toSet() else emptySet()
    }
    // Drag reorder (panel has no template-order endpoint, so the
    // order is stored locally per panel+account and the apply
    // popup follows it). Grip only on the unfiltered list.
    val reorderActive = canRead && templates.size > 1 && query.isBlank() &&
        selectedIds.isEmpty() && !bulkBusy && actionBusyId == null && deleteBusyId == null
    val dragReorder = rememberDragReorder()
    dragReorder.bind(
        indexOfKey = { key -> templates.indexOfFirst { it.id == key } },
        keyAt = { i -> templates[i].id },
        count = { templates.size },
        onMove = { from, to -> templates = templates.toMutableList().also { it.add(to, it.removeAt(from)) } },
        onDrop = {
            val orderedIds = templates.map { it.id }
            SessionStore(context).saveTemplateOrder(session, orderedIds)
            PanelCache.put(templatesKey, templates)
        }
    )
    val selectedTemplates = templates.filter { it.id in selectedIds }
    val enableEligible = selectedTemplates.filter { it.isDisabled == true }
    val disableEligible = selectedTemplates.filter { it.isDisabled != true }

    fun runBulk(action: String) {
        val eligible = when (action) {
            "enable" -> enableEligible
            "disable" -> disableEligible
            else -> selectedTemplates
        }
        val permitted = if (action == "delete") canDelete else canUpdate
        if (bulkBusy || eligible.isEmpty() || !permitted) return
        val ids = eligible.map { it.id }
        bulkBusy = true
        scope.launch {
            try {
                val stillAllowed = com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read") &&
                    com.mrm.pgmanager.data.AdminAccess.canFor(
                        session, "templates", if (action == "delete") "delete" else "update"
                    )
                if (!stillAllowed) {
                    banner = context.getString(R.string.err_forbidden_panel)
                    return@launch
                }
                val count = PanelApi.bulkUserTemplates(session, action, ids)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                toast = context.getString(
                    when (action) {
                        "enable" -> R.string.tpl_bulk_enabled_fmt
                        "disable" -> R.string.tpl_bulk_disabled_fmt
                        else -> R.string.tpl_bulk_deleted_fmt
                    }, count
                )
                if (count >= ids.size) selectedIds = selectedIds - ids.toSet()
                load(silent = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                load(silent = true)
            } finally {
                bulkBusy = false
            }
        }
    }

    // Row toggle via the panel bulk endpoint with one id: only
    // is_disabled changes server-side. Count 0 = already that state.
    fun toggleTemplate(template: UserTemplateItem) {
        if (actionBusyId != null || bulkBusy || !canUpdate) return
        actionBusyId = template.id
        val action = if (template.isDisabled == true) "enable" else "disable"
        scope.launch {
            try {
                if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read") ||
                    !com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "update")) {
                    banner = context.getString(R.string.err_forbidden_panel)
                    return@launch
                }
                val count = PanelApi.bulkUserTemplates(session, action, listOf(template.id))
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (count > 0) {
                    toast = context.getString(
                        if (action == "enable") R.string.tpl_enabled_msg else R.string.tpl_disabled_msg,
                        template.name
                    )
                } else {
                    banner = context.getString(
                        if (action == "enable") R.string.tpl_already_enabled else R.string.tpl_already_disabled,
                        template.name
                    )
                }
                load(silent = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            } finally {
                actionBusyId = null
            }
        }
    }

    fun duplicateTemplate(template: UserTemplateItem) {
        if (actionBusyId != null || bulkBusy || !canCreate) return
        if (template.groupIds.isEmpty()) {
            banner = context.getString(R.string.tpl_duplicate_no_groups)
            return
        }
        actionBusyId = template.id
        scope.launch {
            try {
                if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read") ||
                    !com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "create")) {
                    banner = context.getString(R.string.err_forbidden_panel)
                    return@launch
                }
                val copyName = PanelApi.duplicateUserTemplate(session, template, templates.map { it.name })
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                toast = context.getString(R.string.tpl_duplicate_success, copyName)
                load(silent = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = context.getString(R.string.tpl_duplicate_no_groups)
            } catch (e: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            } finally {
                actionBusyId = null
            }
        }
    }
    val showAdd = canCreate
    val fabVisibility = rememberFabScrollVisibility()
    val fabScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                fabVisibility.onScrollDelta(consumed.y + available.y.coerceAtLeast(0f))
                return Offset.Zero
            }
        }
    }
    val templateCount = when {
        !canRead || (loading && templates.isEmpty()) -> null
        query.isNotBlank() -> filtered.size
        else -> templates.size
    }
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    Column(Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding()) {
        PGScreenHeader(title = stringResource(R.string.templates_title), subtitle = stringResource(R.string.templates_subtitle), compact = true,
            refreshing = refreshing, onRefresh = { if (!refreshing) scope.launch { load(true) } }, showRefresh = canRead,
            onOpenSettings = onOpenSettings, settingsLabel = settingsLabel, refreshLabel = refreshLabel,
            badge = templateCount?.let { count -> { PGBadge(com.mrm.pgmanager.utils.localizedCount(count, com.mrm.pgmanager.utils.rememberIsFa()), prominent = true) } },
            modifier = Modifier.padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Mid))
        InfraScrollableContent(listTag = "templates_inventory_list", refreshing = refreshing,
            modifier = Modifier.nestedScroll(fabScroll),
            bottomPadding = if (showAdd) 156.dp else DsSpacing.Xl,
            onRefresh = if (canRead) ({ scope.launch { load(true) } }) else null,
            overlay = {
                PGFAB(
                    icon = AppIcon.Add, contentDescription = addTemplateLabel,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 96.dp, end = DsSpacing.Mid),
                    visible = fabVisibility.visible && showAdd && selectedIds.isEmpty(), compact = true
                ) { editing = UserTemplateItem(id = 0, name = "") }
                SelectionBarOverlay(visible = canSelect && selectedIds.isNotEmpty()) {
                    InfraBulkBar(
                        count = selectedIds.size,
                        busy = bulkBusy,
                        allSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds },
                        onSelectAllToggle = {
                            val visible = filtered.map { it.id }.toSet()
                            selectedIds = if (visible.isNotEmpty() && visible.all { it in selectedIds }) {
                                selectedIds - visible
                            } else selectedIds + visible
                        },
                        onClose = { selectedIds = emptySet() },
                        actions = buildList {
                            if (canUpdate && enableEligible.isNotEmpty()) add(
                                InfraBulkAction(
                                    stringResource(R.string.cc_enable), AppIcon.Check,
                                    stringResource(R.string.cc_enable)
                                ) { bulkConfirm = "enable" }
                            )
                            if (canUpdate && disableEligible.isNotEmpty()) add(
                                InfraBulkAction(
                                    stringResource(R.string.cc_disable), AppIcon.Pause,
                                    stringResource(R.string.cc_disable)
                                ) { bulkConfirm = "disable" }
                            )
                            if (canDelete) add(
                                InfraBulkAction(
                                    stringResource(R.string.cc_delete), AppIcon.Delete,
                                    stringResource(R.string.cc_delete), danger = true
                                ) { bulkConfirm = "delete" }
                            )
                        }
                    )
                }
            },
            header = {
                Column {
                    AnimatedInfraBanner(text = toast, success = true, bottomSpacing = DsSpacing.Mid)
                    AnimatedInfraBanner(text = banner, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
                    AnimatedInfraBanner(text = if (canRead && templates.isNotEmpty()) loadError else null, success = false, bottomSpacing = DsSpacing.Mid) { loadError = null }
                    if (canRead && templates.isNotEmpty()) {
                        PGSearchBar(query, onQueryChange = { query = it }, placeholder = stringResource(R.string.search_templates))
                    }
                }
            }) {
            when {
                !canRead -> item("permission") { MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.err_forbidden_panel),
                    subtitle = stringResource(if (canCreate) R.string.tpl_create_only_hint else R.string.common_forbidden_hint), icon = AppIcon.Lock) {
                    if (canCreate) PGPrimaryButton(
                        stringResource(R.string.create_template),
                        onClick = { editing = UserTemplateItem(id = 0, name = "") },
                        icon = AppIcon.Add
                    )
                } }
                loading && templates.isEmpty() -> item("loading") { InfraSkeletonRows(modifier = dsStateItem()) }
                loadError != null && templates.isEmpty() -> item("error") {
                    MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { load() } }, message = loadError)
                }
                templates.isEmpty() -> item("empty") { MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_templates),
                    subtitle = stringResource(R.string.no_templates_hint), icon = AppIcon.Template) }
                filtered.isEmpty() -> item("no_results") { MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results),
                    subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                    PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" })
                } }
                else -> itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                    Box(dsAnimateItem().listIntro(requireNotNull(intro), index).then(dragReorder.itemModifier(item.id))) {
                        TemplateRow(template = item, groups = availableGroups,
                            onEdit = { if (deleteBusyId == null && actionBusyId == null && !bulkBusy) { if (canUpdate) editing = item else detail = item } },
                            canEdit = canUpdate, busy = deleteBusyId == item.id || actionBusyId == item.id,
                            selected = if (canSelect) item.id in selectedIds else null,
                            selectionEnabled = !bulkBusy && actionBusyId == null && deleteBusyId == null,
                            onToggleSelect = {
                                selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                            },
                            onToggle = if (canUpdate && actionBusyId == null && !bulkBusy) ({ toggleTemplate(item) }) else null,
                            onDuplicate = if (canCreate && actionBusyId == null && !bulkBusy) ({ duplicateTemplate(item) }) else null,
                            onDelete = if (canDelete && deleteBusyId == null && !bulkBusy) ({ deleting = item }) else null,
                            dragHandle = if (reorderActive) ({
                                ReorderGripHandle(
                                    dragReorder.handleModifier(item.id),
                                    onMoveUp = { dragReorder.moveBy(item.id, -1) },
                                    onMoveDown = { dragReorder.moveBy(item.id, 1) },
                                    canMoveUp = dragReorder.canMove(item.id, -1),
                                    canMoveDown = dragReorder.canMove(item.id, 1)
                                )
                            }) else null)
                    }
                }
            }
        }
    }

    // ── ویرایشگر (ساخت/ویرایش)
    // Keep mounted on permission loss (like API keys): save rechecks and
    // surfaces forbidden instead of vanishing/resurrecting with its draft.
    editing?.let { target ->
        UserTemplateEditorPage(
            initialSeed = target,
            availableGroups = availableGroups,
            groupsError = groupsError,
            groupsKnown = groupsLoaded,
            onRetryGroups = { scope.launch { load(silent = true) } },
            onDismiss = { memory.forget("user-template-editor:${target.id}"); editing = null },
            onSave = { draft, onResult ->
                scope.launch {
                    val isCreate = target.id == 0
                    if ((!isCreate && !com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read")) ||
                        !com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", if (isCreate) "create" else "update")) {
                        onResult(context.getString(R.string.err_forbidden_panel), false)
                        return@launch
                    }
                    runCatching {
                        if (isCreate) PanelApi.createUserTemplate(session, draft)
                        else PanelApi.modifyUserTemplateSafely(session, target, draft)
                    }.onSuccess {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        // Null error = saved: the editor plays its exit
                        // and onDismiss removes it (forgetting the draft).
                        onResult(null, false)
                        toast = if (isCreate) msgCreated else msgUpdated
                        load(silent = true)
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

    // ── تأیید حذف
    deleting?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.delete_template),
            message = stringResource(R.string.delete_template_confirm, target.name),
            confirmLabel = stringResource(R.string.delete_template),
            danger = true,
            busy = deleteBusyId == target.id,
            onDismiss = { if (deleteBusyId == null) deleting = null },
            onConfirm = {
                if (deleteBusyId != null) return@ConfirmActionDialog
                deleteBusyId = target.id
                scope.launch {
                    try {
                        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read") ||
                            !com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "delete")) {
                            banner = context.getString(R.string.err_forbidden_panel)
                            return@launch
                        }
                        runCatching { PanelApi.deleteUserTemplate(session, target.id) }
                            .onSuccess { toast = msgDeleted; load(silent = true) }
                            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
                    } finally {
                        // Keep the row gated until the delete settles: no double
                        // delete and no edit-after-delete while it is in flight.
                        deleteBusyId = null
                        if (deleting?.id == target.id) deleting = null
                    }
                }
            }
        )
    }

    bulkConfirm?.let { action ->
        val eligible = when (action) {
            "enable" -> enableEligible
            "disable" -> disableEligible
            else -> selectedTemplates
        }
        if (eligible.isNotEmpty()) ConfirmActionDialog(
            title = stringResource(
                when (action) {
                    "enable" -> R.string.tpl_bulk_enable_title
                    "disable" -> R.string.tpl_bulk_disable_title
                    else -> R.string.tpl_bulk_delete_title
                }
            ),
            message = stringResource(
                when (action) {
                    "enable" -> R.string.tpl_bulk_enable_confirm
                    "disable" -> R.string.tpl_bulk_disable_confirm
                    else -> R.string.tpl_bulk_delete_confirm
                }, eligible.size
            ) + infraBulkPreview(eligible.map { it.name }),
            confirmLabel = stringResource(
                when (action) {
                    "enable" -> R.string.cc_enable
                    "disable" -> R.string.cc_disable
                    else -> R.string.cc_delete
                }
            ),
            danger = action == "delete",
            busy = bulkBusy,
            onDismiss = { if (!bulkBusy) bulkConfirm = null },
            onConfirm = {
                bulkConfirm = null
                runBulk(action)
            }
        )
    }

    detail?.let { target ->
        TemplateDetailsDialog(template = target, groups = availableGroups, onDismiss = { detail = null })
    }
}

/** Read-only template details for roles without templates.update. */
@Composable
private fun TemplateDetailsDialog(template: UserTemplateItem, groups: List<Group>, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    val unlimited = stringResource(R.string.tpl_unlimited)
    AppDialog(onDismissRequest = onDismiss, paneTitle = template.name) {
        Column(
            Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(template.name, fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold,
                color = theme.inkColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            SettingsInfoRow(
                stringResource(R.string.tpl_data_limit),
                template.dataLimit?.takeIf { it > 0 }
                    ?.let { com.mrm.pgmanager.utils.formatBytesIsolated(it) } ?: unlimited
            )
            SettingsInfoRow(
                stringResource(R.string.tpl_expire_duration),
                template.expireDuration?.takeIf { it > 0 }
                    ?.let { templateDurationText(it) }
                    ?: unlimited
            )
            if (template.groupIds.isNotEmpty()) {
                SettingsInfoRow(
                    stringResource(R.string.tpl_groups),
                    template.groupIds.joinToString(", ") { id ->
                        groups.firstOrNull { it.id == id }?.name ?: "#$id"
                    }
                )
            }
            if (template.isDisabled == true) {
                SettingsInfoRow(
                    stringResource(R.string.tpl_disabled),
                    stringResource(R.string.infra_value_yes)
                )
            }
            SettingsInfoRow(
                stringResource(R.string.tpl_initial_status),
                stringResource(
                    if (template.status == TemplateOptions.STATUS_ON_HOLD) R.string.tpl_status_on_hold
                    else R.string.tpl_status_active
                )
            )
            PGSecondaryButton(text = stringResource(R.string.cd_close),
                onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** یک ردیفِ تمپلت در فهرست — خلاصهٔ حجم، مدت و گروه‌ها. */
@Composable
private fun TemplateRow(
    template: UserTemplateItem,
    groups: List<Group>,
    onEdit: () -> Unit,
    canEdit: Boolean,
    busy: Boolean = false,
    selected: Boolean? = null,
    selectionEnabled: Boolean = true,
    onToggleSelect: () -> Unit = {},
    onToggle: (() -> Unit)? = null,
    onDuplicate: (() -> Unit)? = null,
    onDelete: (() -> Unit)?,
    dragHandle: (@Composable () -> Unit)? = null
) {
    val selectLabel = stringResource(R.string.tpl_select_cd_fmt, template.name)
    val disabledLabel = stringResource(R.string.tpl_disabled)
    val onHoldLabel = stringResource(R.string.tpl_status_on_hold)
    val theme = LocalThemeState.current
    val unlimited = stringResource(R.string.tpl_unlimited)
    // GB/TB stay Latin and LTR-isolated; small limits show as MB/KB, never 0.
    val dataText = template.dataLimit?.takeIf { it > 0 }
        ?.let { com.mrm.pgmanager.utils.formatBytesIsolated(it) } ?: unlimited
    val durationText = template.expireDuration?.takeIf { it > 0 }?.let { templateDurationText(it) }
    val summary = remember(template, groups, unlimited, dataText, durationText) {
        val parts = mutableListOf(dataText)
        durationText?.let { parts += it }
        val names = template.groupIds.mapNotNull { id -> groups.firstOrNull { it.id == id }?.name }
        if (names.isNotEmpty()) parts += names.joinToString(" · ") { com.mrm.pgmanager.utils.isolateLtr(it) }
        parts.joinToString(" • ")
    }

    val rowDescription = listOfNotNull(
        template.name,
        if (template.isDisabled == true) disabledLabel else null,
        if (template.status == TemplateOptions.STATUS_ON_HOLD) onHoldLabel else null,
        summary
    ).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            // TalkBack: the row action is labelled with name/status/summary;
            // the delete action inside keeps its own labelled stop.
            .clickable(enabled = !busy, onClickLabel = rowDescription, role = Role.Button) { onEdit() }
            .heightIn(min = 48.dp)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // Checkbox square beside the item, tapped to select (no Select mode).
        if (selected != null) Box(
            Modifier.size(48.dp).clip(DsRadius.Sm)
                .toggleable(
                    value = selected, enabled = selectionEnabled && !busy, role = Role.Checkbox,
                    onValueChange = { onToggleSelect() }
                )
                .semantics { contentDescription = selectLabel },
            contentAlignment = Alignment.Center
        ) { CheckboxGlyph(selected = selected) }
        dragHandle?.invoke()
        Box(
            Modifier.size(36.dp).clip(DsRadius.Md).background(theme.accentPrimary.copy(0.14f)),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(AppIcon.Template, tint = theme.accentIconColor, size = 17.dp)
        }

        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = rowDescription },
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Text(
                    template.name, fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold,
                    color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (template.isDisabled == true) {
                    PGBadge(stringResource(R.string.tpl_disabled), DsSemantic.DangerSoft)
                }
                if (template.status == TemplateOptions.STATUS_ON_HOLD) {
                    PGBadge(stringResource(R.string.tpl_status_on_hold))
                }
            }
            Text(
                summary, fontSize = DsFont.Caption, color = theme.mutedColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }

        val rowActions = buildList {
            if (onToggle != null) add(
                InfraRowAction(
                    if (template.isDisabled == true) R.string.cc_enable else R.string.cc_disable
                ) { onToggle() }
            )
            if (onDuplicate != null) add(InfraRowAction(R.string.tpl_duplicate) { onDuplicate() })
            if (onDelete != null) add(InfraRowAction(R.string.cc_delete, danger = true) { onDelete() })
        }
        if (rowActions.isNotEmpty() || busy) {
            InfraRowActions(busy = busy, actions = rowActions)
        } else if (!canEdit) {
            RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = 15.dp)
        }
    }
}

/**
 * انتخابگرِ تک‌گزینه‌ای به‌شکلِ chip.
 * برای ۲ تا ۵ گزینه از dropdown بهتر است: همهٔ گزینه‌ها دیده می‌شوند و
 * یک ضربه کافی است. [labels] هم‌اندازهٔ [values] است.
 */


/**
 * صفحهٔ ساخت/ویرایش تمپلت.
 * `initial.id == 0` یعنی ساخت — در این حالت پنل حداقل یک گروه می‌خواهد.
 *
 * فرم به دو بخش تقسیم شده: فیلدهای پرکاربرد همیشه دیده می‌شوند و بقیه پشتِ
 * «تنظیمات پیشرفته» جمع شده‌اند تا فرم در نگاهِ اول ترسناک نباشد.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserTemplateEditorPage(
    initialSeed: UserTemplateItem,
    availableGroups: List<Group>,
    groupsError: String? = null,
    groupsKnown: Boolean = false,
    onRetryGroups: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (UserTemplateItem, (String?, Boolean) -> Unit) -> Unit
) {
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val editorMemory = memory.bucket("user-template-editor:${initialSeed.id}")
    val initial = editorMemory.retain("initial") { initialSeed }
    val theme = LocalThemeState.current
    val isCreate = initial.id == 0
    // Create only: keyboard ready on the name field once the sheet settles.
    val nameFocus = rememberSheetAutoFocus(isCreate)

    var name by editorMemory.retain("name") { mutableStateOf(initial.name) }
    // حجم و مدت در فرم گیگابایت/روز هستند؛ خالی یعنی نامحدود.
    // Exact text (see TemplateFormFields): an untouched save must round-trip
    // small limits and sub-day durations instead of rounding them away.
    var dataGb by editorMemory.retain("dataGb") {
        mutableStateOf(initial.dataLimit?.let { TemplateFormFields.formatDataGb(it) } ?: "")
    }
    var days by editorMemory.retain("days") {
        mutableStateOf(initial.expireDuration?.takeIf { it > 0 }?.let { TemplateFormFields.formatDays(it) } ?: "")
    }
    var hwid by editorMemory.retain("hwid") { mutableStateOf(initial.hwidLimit?.toString() ?: "") }
    // Selected groups missing from a successfully loaded list were deleted
    // on the panel: keeping them would save group_ids the panel silently
    // drops (possibly leaving zero groups). Exclude + warn instead. When
    // choices never loaded (no permission), keep them untouched.
    val staleGroupIds = if (groupsKnown) {
        initial.groupIds.filter { id -> availableGroups.none { it.id == id } }
    } else emptyList()
    var selectedGroups by editorMemory.retain("selectedGroups") {
        mutableStateOf(initial.groupIds.toSet() - staleGroupIds.toSet())
    }
    var manualGroupId by editorMemory.retain("manualGroupId") { mutableStateOf("") }
    var prefix by editorMemory.retain("prefix") { mutableStateOf(initial.usernamePrefix.orEmpty()) }
    var suffix by editorMemory.retain("suffix") { mutableStateOf(initial.usernameSuffix.orEmpty()) }
    var status by editorMemory.retain("status") { mutableStateOf(initial.status ?: TemplateOptions.STATUS_ACTIVE) }
    var resetStrategy by editorMemory.retain("resetStrategy") { mutableStateOf(initial.dataLimitResetStrategy) }
    var onHoldDays by editorMemory.retain("onHoldDays") {
        mutableStateOf(initial.onHoldTimeout?.takeIf { it > 0 }?.let { TemplateFormFields.formatDays(it) } ?: "")
    }
    var resetUsages by editorMemory.retain("resetUsages") { mutableStateOf(initial.resetUsages ?: false) }
    var isDisabled by editorMemory.retain("isDisabled") { mutableStateOf(initial.isDisabled ?: false) }
    var ssMethod by editorMemory.retain("ssMethod") { mutableStateOf(initial.ssMethod) }
    var showAdvanced by editorMemory.retain("showAdvanced") { mutableStateOf(false) }

    var saving by editorMemory.retain("saving") { mutableStateOf(false) }
    var touched by editorMemory.retain("touched") { mutableStateOf(false) }
    var serverError by editorMemory.retain("serverError") { mutableStateOf<String?>(null) }

    // Validate-never-strip: raw text stays in the fields; malformed numbers
    // ("1..2", ".", overflow) are errors, never silently unlimited. Persian
    // digits and '٫' parse. Empty is the only spelling of unlimited.
    val parsedData = TemplateFormFields.parseDataGb(dataGb)
    val parsedExpire = TemplateFormFields.parseDays(days)
    val parsedOnHold = TemplateFormFields.parseDays(onHoldDays, TemplateFormFields.ERR_ON_HOLD_RANGE)
    val parsedHwid = TemplateFormFields.parseHwid(hwid)
    val dataBytes = parsedData.value
    val expireSeconds = parsedExpire.value
    val onHoldSeconds = parsedOnHold.value

    val errorKey = parsedData.error ?: parsedExpire.error
        ?: (if (status == TemplateOptions.STATUS_ON_HOLD) parsedOnHold.error else null)
        ?: parsedHwid.error
        ?: TemplateValidation.validateAll(
            name = name,
            groupIds = selectedGroups.toList(),
            prefix = prefix,
            suffix = suffix,
            dataLimit = dataBytes,
            expireSeconds = expireSeconds,
            // Edit too: the panel cannot clear all groups (see templateBody).
            requireGroup = true,
            status = status
        )

    val errNameEmpty = stringResource(R.string.tpl_name_empty)
    val errNameLong = stringResource(R.string.tpl_name_long)
    val errNoGroup = stringResource(R.string.tpl_no_group)
    val errAffixLong = stringResource(R.string.tpl_affix_long)
    val errAffixChars = stringResource(R.string.tpl_affix_chars)
    val errAffixConsecutive = stringResource(R.string.tpl_affix_consecutive)
    val errExpireRange = stringResource(R.string.tpl_expire_range)
    val errDataNegative = stringResource(R.string.tpl_data_negative)
    val errInvalidNumber = stringResource(R.string.tpl_invalid_number)
    val errDataRange = stringResource(R.string.tpl_data_range)
    val errOnHoldRange = stringResource(R.string.tpl_on_hold_range)
    val errOnHoldNoDuration = stringResource(R.string.tpl_on_hold_no_duration)

    val errorText = when {
        serverError != null -> serverError
        !touched -> null
        errorKey == TemplateValidation.ERR_NAME_EMPTY -> errNameEmpty
        errorKey == TemplateValidation.ERR_NAME_LONG -> errNameLong
        errorKey == TemplateValidation.ERR_NO_GROUP -> errNoGroup
        errorKey == TemplateValidation.ERR_AFFIX_LONG -> errAffixLong
        errorKey == TemplateValidation.ERR_AFFIX_CHARS -> errAffixChars
        errorKey == TemplateValidation.ERR_AFFIX_CONSECUTIVE -> errAffixConsecutive
        errorKey == TemplateValidation.ERR_EXPIRE_RANGE -> errExpireRange
        errorKey == TemplateValidation.ERR_DATA_NEGATIVE -> errDataNegative
        errorKey == TemplateFormFields.ERR_INVALID_NUMBER -> errInvalidNumber
        errorKey == TemplateFormFields.ERR_DATA_RANGE -> errDataRange
        errorKey == TemplateFormFields.ERR_ON_HOLD_RANGE -> errOnHoldRange
        errorKey == TemplateValidation.ERR_ON_HOLD_NO_DURATION -> errOnHoldNoDuration
        else -> null
    }
    val canSave = errorKey == null && !saving

    val expandedLabel = stringResource(R.string.a11y_expanded)
    val collapsedLabel = stringResource(R.string.a11y_collapsed)
    val statusLabels = listOf(
        stringResource(R.string.tpl_status_active),
        stringResource(R.string.tpl_status_on_hold)
    )
    val resetLabels = listOf(
        stringResource(R.string.tpl_reset_no_reset),
        stringResource(R.string.tpl_reset_day),
        stringResource(R.string.tpl_reset_week),
        stringResource(R.string.tpl_reset_month),
        stringResource(R.string.tpl_reset_year)
    )

    var writeBlocked by editorMemory.retain("writeBlocked") { mutableStateOf(false) }
    fun draftSnapshot() = listOf(name, dataGb, days, hwid, selectedGroups, prefix, suffix, status, resetStrategy, onHoldDays, resetUsages, isDisabled, ssMethod)
    val baseline = editorMemory.retain("baseline") { draftSnapshot() }
    var confirmDiscard by editorMemory.retain("confirmDiscard") { mutableStateOf(false) }
    val sheetState = com.mrm.pgmanager.ui.designsystem.rememberAppSheetState {
        when {
            saving -> false
            draftSnapshot() != baseline -> {
                confirmDiscard = true
                false
            }
            else -> true
        }
    }
    fun requestDismiss() {
        // Guard asked exactly once by requestClose (see group editor).
        sheetState.requestClose()
    }
    EditorPageScaffold(
        title = stringResource(if (isCreate) R.string.create_template else R.string.edit_template),
        subtitle = "", icon = AppIcon.Template, onBack = ::requestDismiss,
        saving = saving, blocked = writeBlocked,
        saveLabel = stringResource(if (isCreate) R.string.create_template else R.string.save_changes),
        saveEnabled = isCreate || draftSnapshot() != baseline,
        onSave = {
            touched = true
            if (canSave && !writeBlocked) {
                saving = true
                serverError = null
                val draft = UserTemplateItem(
                    id = initial.id, name = name.trim(),
                    dataLimit = dataBytes?.takeIf { it > 0 },
                    expireDuration = expireSeconds?.takeIf { it > 0 },
                    hwidLimit = parsedHwid.value?.toInt(),
                    usernamePrefix = prefix.trim().takeIf { it.isNotEmpty() },
                    usernameSuffix = suffix.trim().takeIf { it.isNotEmpty() },
                    groupIds = selectedGroups.toList(), status = status,
                    dataLimitResetStrategy = resetStrategy,
                    onHoldTimeout = if (status == TemplateOptions.STATUS_ON_HOLD)
                        onHoldSeconds?.takeIf { it > 0 } else null,
                    resetUsages = resetUsages, isDisabled = isDisabled, ssMethod = ssMethod
                )
                onSave(draft) { message, blocked ->
                    saving = false; writeBlocked = blocked
                    if (message == null) sheetState.closeNow() else serverError = message
                }
            }
        },
        error = errorText, onDismissError = { serverError = null; touched = false },
        userFormStyle = true, saveIcon = if (isCreate) AppIcon.Add else AppIcon.Check,
        sheetState = sheetState, onSheetDismiss = onDismiss
    ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
            ) {
                // ── نام
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    InfraFieldLabel(stringResource(R.string.template_name))
                    CompactGlassField(
                        value = name,
                        onValueChange = { name = it; touched = true; serverError = null },
                        placeholder = stringResource(R.string.template_name_hint),
                        keyboardType = KeyboardType.Text,
                        leadingAppIcon = AppIcon.Template,
                        focusRequester = nameFocus
                    )
                }

                // ── حجم و مدت، کنار هم
                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        InfraFieldLabel(stringResource(R.string.tpl_data_limit) + " (" + stringResource(R.string.tpl_gb) + ")")
                        CompactGlassField(
                            value = dataGb,
                            onValueChange = { raw -> dataGb = raw; touched = true; serverError = null },
                            keyboardType = KeyboardType.Decimal,
                            placeholder = stringResource(R.string.tpl_unlimited)
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        InfraFieldLabel(stringResource(R.string.tpl_expire_duration) + " (" + stringResource(R.string.tpl_days) + ")")
                        CompactGlassField(
                            value = days,
                            onValueChange = { raw -> days = raw; touched = true; serverError = null },
                            keyboardType = KeyboardType.Decimal,
                            placeholder = stringResource(R.string.tpl_unlimited)
                        )
                    }
                }

                // ── گروه‌ها
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InfraFieldLabel(stringResource(R.string.tpl_groups))
                        if (selectedGroups.isNotEmpty()) {
                            PGBadge(stringResource(R.string.selected_count, com.mrm.pgmanager.utils.localizedCount(selectedGroups.size, com.mrm.pgmanager.utils.rememberIsFa())))
                        }
                    }
                    // Selected groups that are not in the loaded list (no
                    // groups.read, load failed, or deleted) stay visible
                    // and removable instead of silently riding along.
                    if (staleGroupIds.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.tpl_stale_groups,
                                staleGroupIds.joinToString(", ") { "#$it" }
                            ),
                            fontSize = DsFont.Caption, color = theme.dangerTextColor
                        )
                    }
                    val invisibleSelected = (selectedGroups - availableGroups.map { it.id }.toSet()).sorted()
                    if (availableGroups.isEmpty() && invisibleSelected.isEmpty()) {
                        Text(
                            groupsError ?: stringResource(R.string.tpl_no_groups_available),
                            fontSize = DsFont.Caption, color = theme.mutedColor
                        )
                        if (groupsError != null && onRetryGroups != null) {
                            PGSecondaryButton(stringResource(R.string.retry), onClick = onRetryGroups)
                        }
                    } else {
                        if (groupsError != null) {
                            Text(groupsError, fontSize = DsFont.Caption, color = theme.mutedColor)
                            if (onRetryGroups != null) {
                                PGSecondaryButton(stringResource(R.string.retry), onClick = onRetryGroups)
                            }
                        }
                        availableGroups.forEach { group ->
                            TemplateGroupChoice(group.name, group.id in selectedGroups, !saving && !writeBlocked) { checked ->
                                selectedGroups = if (checked) selectedGroups + group.id else selectedGroups - group.id
                                touched = true
                            }
                        }
                        invisibleSelected.forEach { id ->
                            TemplateGroupChoice("#$id", true, !saving && !writeBlocked) {
                                selectedGroups = selectedGroups - id
                                touched = true
                            }
                        }
                    }
                    // No readable group choices (create-only role without
                    // groups.read_simple): manual ID entry keeps creation
                    // possible; the panel validates the ID on save.
                    if (groupsError != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.weight(1f)) {
                                CompactGlassField(
                                    value = manualGroupId,
                                    onValueChange = { manualGroupId = it; touched = true },
                                    placeholder = stringResource(R.string.tpl_manual_group_id),
                                    keyboardType = KeyboardType.Number
                                )
                            }
                            PGSecondaryButton(stringResource(R.string.manual_add), onClick = {
                                manualGroupId.trim().toIntOrNull()?.takeIf { it > 0 }?.let { id ->
                                    selectedGroups = selectedGroups + id
                                    manualGroupId = ""
                                    touched = true
                                }
                            })
                        }
                    }
                }

                // ── تنظیمات پیشرفته (جمع‌شونده)
                Row(
                    Modifier.fillMaxWidth().clip(DsRadius.Md)
                        .semantics(mergeDescendants = true) {
                            stateDescription = if (showAdvanced) expandedLabel else collapsedLabel
                        }
                        // Viewable while write-blocked: expanding is read-only.
                        .clickable(enabled = !saving, role = Role.Button) { showAdvanced = !showAdvanced }
                        .heightIn(min = 48.dp)
                        .padding(vertical = DsSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    RoundedAppIcon(
                        AppIcon.ChevronDown,
                        tint = theme.mutedColor, size = 14.dp,
                        modifier = Modifier.dsChevronRotation(showAdvanced)
                    )
                    Text(
                        stringResource(R.string.tpl_advanced), fontSize = DsFont.Caption,
                        fontWeight = FontWeight.SemiBold, color = theme.mutedColor
                    )
                }

                DsAccordionContent(expanded = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                    // وضعیت اولیه
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        InfraFieldLabel(stringResource(R.string.tpl_initial_status))
                        ChipSelector(
                            values = TemplateOptions.STATUSES,
                            labels = statusLabels,
                            selected = status,
                            compact = true,
                            onSelect = { status = it; touched = true }
                        )
                    }

                    // مهلت فعال‌سازی — فقط در حالتِ on_hold معنی دارد
                    if (status == TemplateOptions.STATUS_ON_HOLD) {
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            InfraFieldLabel(
                                stringResource(R.string.tpl_on_hold_timeout) +
                                    " (" + stringResource(R.string.tpl_days) + ")"
                            )
                            CompactGlassField(
                                value = onHoldDays,
                                onValueChange = { raw -> onHoldDays = raw; touched = true; serverError = null },
                                keyboardType = KeyboardType.Decimal,
                                placeholder = stringResource(R.string.tpl_unlimited)
                            )
                        }
                    }

                    // دورهٔ ریست حجم
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        InfraFieldLabel(stringResource(R.string.tpl_reset_strategy))
                        ChipSelector(
                            values = TemplateOptions.RESET_STRATEGIES,
                            labels = resetLabels,
                            selected = resetStrategy,
                            compact = true,
                            onSelect = { resetStrategy = it; touched = true }
                        )
                    }

                    // سقف دستگاه
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        InfraFieldLabel(
                            stringResource(R.string.tpl_hwid_limit) +
                                " (" + stringResource(R.string.tpl_devices) + ")"
                        )
                        CompactGlassField(
                            value = hwid,
                            onValueChange = { raw -> hwid = raw; touched = true; serverError = null },
                            keyboardType = KeyboardType.Number,
                            placeholder = stringResource(R.string.tpl_unlimited)
                        )
                    }

                    // پیشوند و پسوندِ نام کاربری
                    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            InfraFieldLabel(stringResource(R.string.tpl_username_prefix))
                            CompactGlassField(
                                value = prefix,
                                onValueChange = { prefix = it; touched = true; serverError = null },
                                placeholder = "—",
                                keyboardType = KeyboardType.Text
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            InfraFieldLabel(stringResource(R.string.tpl_username_suffix))
                            CompactGlassField(
                                value = suffix,
                                onValueChange = { suffix = it; touched = true; serverError = null },
                                placeholder = "—",
                                keyboardType = KeyboardType.Text
                            )
                        }
                    }

                    // روش رمزنگاری Shadowsocks
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        InfraFieldLabel(stringResource(R.string.tpl_ss_method))
                        ChipSelector(
                            values = TemplateOptions.SS_METHODS,
                            labels = TemplateOptions.SS_METHODS,
                            selected = ssMethod,
                            compact = true,
                            onSelect = { ssMethod = if (ssMethod == it) null else it; touched = true }
                        )
                    }

                    // سوییچ‌ها
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                            .semantics(mergeDescendants = true) {}
                            .toggleable(
                                value = resetUsages, enabled = !saving && !writeBlocked,
                                role = Role.Checkbox
                            ) { resetUsages = it },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                    ) {
                        CheckboxGlyph(selected = resetUsages)
                        Text(stringResource(R.string.tpl_reset_usages), fontSize = DsFont.Body, color = theme.inkColor)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                            .semantics(mergeDescendants = true) {}
                            .toggleable(
                                value = isDisabled, enabled = !saving && !writeBlocked,
                                role = Role.Checkbox
                            ) { isDisabled = it },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                    ) {
                        CheckboxGlyph(selected = isDisabled)
                        Text(stringResource(R.string.tpl_is_disabled), fontSize = DsFont.Body, color = theme.inkColor)
                    }
                }
                }
            }
    }
    if (confirmDiscard) ConfirmActionDialog(
        title = stringResource(R.string.host_editor_discard_title),
        message = stringResource(R.string.ui_discard_changes_message),
        confirmLabel = stringResource(R.string.host_editor_discard), danger = true,
        onDismiss = { confirmDiscard = false },
        onConfirm = { if (!saving) { confirmDiscard = false; sheetState.closeNow() } }
    )
}

@Composable
private fun TemplateGroupChoice(label: String, checked: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
            .semantics(mergeDescendants = true) {}
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
            .padding(vertical = DsSpacing.Xs)
            .background(dsAnimateColor(if (checked) theme.inkColor.copy(0.06f) else theme.searchBgColor, "templateChoiceBackground"), DsRadius.Md)
            .border(BorderStroke(DsBorder.Hairline,
                dsAnimateColor(if (checked) theme.inkColor.copy(0.15f) else theme.borderColor, "templateChoiceBorder")), DsRadius.Md)
            .padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        CheckboxGlyph(selected = checked)
        Text(label, fontSize = DsFont.Body, color = if (checked) theme.inkColor else theme.mutedColor,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
