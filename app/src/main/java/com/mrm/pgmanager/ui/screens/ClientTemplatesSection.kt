package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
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
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.dialogs.ChipSelector
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()

    val key = PanelCache.clientTemplatesKey(session)
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canRead = com.mrm.pgmanager.data.AdminAccess.can("client_templates", "read")
    // Only restore cached data after this session's read permission is verified (cf. Cores).
    var templates by remember(session) { mutableStateOf(emptyList<ClientTemplate>()) }
    var loading by remember(session) { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf<String?>(null) }
    var banner by remember { mutableStateOf<String?>(null) }
    // null = بسته، ClientTemplate با id = 0 = «ساختِ جدید».
    var editing by remember { mutableStateOf<ClientTemplate?>(null) }
    var deleting by remember { mutableStateOf<ClientTemplate?>(null) }
    var selectedIds by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkConfirm by remember(session) { mutableStateOf(false) }
    var bulkBusy by remember(session) { mutableStateOf(false) }
    var busyId by remember(session) { mutableStateOf<Int?>(null) }
    var refreshing by remember(session) { mutableStateOf(false) }

    val msgCreated = stringResource(R.string.ct_created)
    val msgUpdated = stringResource(R.string.ct_updated)
    val msgDeleted = stringResource(R.string.ct_deleted)

    suspend fun load() {
        if (templates.isNotEmpty()) refreshing = true
        if (!canRead) {
            templates = emptyList()
            loading = false
            loadError = null
            return
        }
        try {
            val result = PanelApi.clientTemplates(session)
            templates = result; loadError = null; PanelCache.put(key, result)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
        }
        loading = false
        refreshing = false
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
    val canCreate = canRead && com.mrm.pgmanager.data.AdminAccess.can("client_templates", "create")
    val canUpdate = canRead && com.mrm.pgmanager.data.AdminAccess.can("client_templates", "update")
    val canDelete = canRead && com.mrm.pgmanager.data.AdminAccess.can("client_templates", "delete")

    LaunchedEffect(filtered) {
        val visible = filtered.filter { !it.isSystem }.map { it.id }.toSet()
        if (!visible.containsAll(selectedIds)) selectedIds = selectedIds intersect visible
    }
    val templateSlots = InfraSlots(selection = canDelete)
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val readableRows = maxWidth < 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    InfraScrollableContent(
        listTag = "infra_templates_list",
        refreshing = refreshing,
        onRefresh = if (canRead) ({ scope.launch { load() } }) else null,
        header = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                InfraSectionHeader(
                    title = stringResource(R.string.ct_title),
                    subtitle = stringResource(R.string.ct_subtitle),
                    count = if (canRead) templates.size else null,
                    onRefresh = { if (canRead) scope.launch { loading = templates.isEmpty(); load() } },
                    refreshing = refreshing,
                    onAdd = if (canCreate) ({
                        editing = ClientTemplate(
                            id = 0, name = "", templateType = ClientTemplateType.CLASH, content = ""
                        )
                    }) else null,
                    addLabel = stringResource(R.string.ct_create)
                )
                if (toast != null) InfraBanner(text = toast.orEmpty(), success = true)
                banner?.let { InfraBanner(text = it, success = false) { banner = null } }
                if (canRead && templates.isNotEmpty()) loadError?.let {
                    InfraBanner(text = it, success = false) { loadError = null }
                }
                if (canRead && templates.isNotEmpty()) {
                    PGSearchBar(
                        query = query, onQueryChange = { query = it },
                        placeholder = stringResource(R.string.search_ct)
                    )
                    // فیلترِ نوع؛ «همه» با رشتهٔ خالی نشان داده می‌شود تا state ساده بماند.
                    // هفت چیپ در ۳۶۰dp جا نمی‌شوند؛ با Row+horizontalScroll چیپِ آخر نصفه
                    // بریده می‌شد و هیچ سرنخی نبود که چیزِ بیشتری هست — همان ایرادی که برای
                    // برچسب‌هایِ هاست گزارش شد، پس اینجا هم PGWrapRow می‌شود.
                    PGWrapRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalGap = DsSpacing.Xs,
                        verticalGap = DsSpacing.Xxs
                    ) {
                        val chips = listOf("" to stringResource(R.string.ct_filter_all)) +
                            ClientTemplateType.ALL.map { it to templateTypeLabel(it) }
                        chips.forEach { (value, label) ->
                            com.mrm.pgmanager.ui.components.PGFilterChip(
                                label = label,
                                selected = typeFilter == value,
                                modifier = Modifier.testTag("infra_template_filter_${value.ifEmpty { "all" }}")
                            ) { typeFilter = value }
                        }
                    }
                }
                if (canRead && templates.isNotEmpty() && filtered.isNotEmpty() && !readableRows) {
                    InfraTableHeader(CT_COLUMNS, templateSlots)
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
                val selectable = filtered.filter { !it.isSystem }
                InfraBulkBar(
                    count = selectedIds.size,
                    busy = bulkBusy,
                    allSelected = selectable.isNotEmpty() && selectable.all { it.id in selectedIds },
                    onSelectAllToggle = {
                        selectedIds = if (selectable.isNotEmpty() && selectable.all { it.id in selectedIds }) {
                            emptySet()
                        } else {
                            selectable.map { it.id }.toSet()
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
                InfraSkeletonRows(slots = templateSlots)
            }
            !canRead -> item(key = "templates_permission") {
                MrmEmptyState(
                    title = stringResource(if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) R.string.access_unavailable_title else R.string.infra_read_permission),
                    subtitle = if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable) stringResource(R.string.access_unavailable) else stringResource(R.string.infra_read_permission_hint, "client_templates.read"),
                    icon = AppIcon.Lock
                )
            }
            loading && templates.isEmpty() -> item(key = "templates_loading") {
                InfraSkeletonRows(slots = templateSlots)
            }
            loadError != null && templates.isEmpty() -> item(key = "templates_error") {
                MrmErrorState(onRetry = { scope.launch { loading = true; load() } }, message = loadError)
            }
            templates.isEmpty() -> item(key = "templates_empty") {
                MrmEmptyState(
                    title = stringResource(R.string.no_ct),
                    subtitle = stringResource(R.string.no_ct_hint),
                    icon = AppIcon.Template
                ) {
                    if (canCreate) PGPrimaryButton(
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
            filtered.isEmpty() -> item(key = "templates_no_results") {
                MrmEmptyState(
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
            else -> itemsIndexed(filtered, key = { _, template -> template.id }) { index, template ->
                Box(Modifier.animateItem().listIntro(requireNotNull(intro), index)) {
                    ClientTemplateRow(
                        template = template,
                        busy = busyId == template.id,
                        selected = template.id in selectedIds,
                        onToggleSelect = if (canDelete && !template.isSystem) ({
                            selectedIds = if (template.id in selectedIds) selectedIds - template.id else selectedIds + template.id
                        }) else null,
                        onEdit = if (canUpdate) ({ editing = template }) else null,
                        // پنل تکثیر را فقط برای قالب غیرسیستمی نشان می‌دهد.
                        onDuplicate = if (canCreate && !template.isSystem && busyId == null) ({
                            busyId = template.id
                            scope.launch {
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
                        onDelete = if (canDelete && !template.isSystem) ({ deleting = template }) else null,
                        readable = readableRows,
                        slots = templateSlots
                    )
                }
            }
        }
    }
    }

    editing?.let { target ->
        ClientTemplateEditorDialog(
            initial = target,
            isCreate = target.id == 0,
            onDismiss = { editing = null },
            onSave = { name, type, content, isDefault, onResult ->
                scope.launch {
                    val creating = target.id == 0
                    runCatching {
                        if (creating) PanelApi.createClientTemplate(session, name, type, content, isDefault)
                        else PanelApi.modifyClientTemplate(session, target.id, name, content, isDefault)
                    }.onSuccess {
                        editing = null
                        toast = if (creating) msgCreated else msgUpdated
                        load()
                    }.onFailure { e ->
                        onResult(com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e))
                    }
                }
            }
        )
    }

    deleting?.takeIf { canDelete }?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.delete_ct),
            message = stringResource(R.string.delete_ct_confirm, target.name),
            confirmLabel = stringResource(R.string.delete_ct),
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                scope.launch {
                    runCatching { PanelApi.deleteClientTemplate(session, target.id) }
                        .onSuccess { toast = msgDeleted; load() }
                        .onFailure { banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
                    deleting = null
                }
            }
        )
    }

    if (bulkConfirm && canDelete && selectedIds.isNotEmpty()) {
        ConfirmActionDialog(
            title = stringResource(R.string.ct_bulk_title),
            message = stringResource(R.string.ct_bulk_confirm, selectedIds.size) +
                infraBulkPreview(templates.filter { it.id in selectedIds }.map { it.name }),
            confirmLabel = stringResource(R.string.delete_ct),
            danger = true,
            onDismiss = { bulkConfirm = false },
            onConfirm = {
                bulkConfirm = false
                if (!bulkBusy) {
                    bulkBusy = true
                    val ids = selectedIds
                    scope.launch {
                        runCatching { PanelApi.bulkDeleteClientTemplates(session, ids) }
                            .onSuccess { count ->
                                toast = context.getString(R.string.ct_bulk_deleted_fmt, count)
                                selectedIds = emptySet()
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
private fun ClientTemplateRow(
    template: ClientTemplate,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDuplicate: (() -> Unit)? = null,
    busy: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    readable: Boolean = false,
    slots: InfraSlots? = null
) {
    val flags = listOfNotNull(
        if (template.isDefault) stringResource(R.string.ct_default_badge) else null,
        if (template.isSystem) stringResource(R.string.ct_system_badge) else null
    )
    val rowActions = buildList {
        if (onEdit != null) add(InfraRowAction(R.string.qa_edit) { onEdit() })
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
                    stringResource(R.string.col_flags),
                    flags.joinToString(" · ").ifEmpty { "—" }, technical = false
                )
            ),
            busy = busy, actions = rowActions, onEdit = onEdit,
            selected = selected, onToggleSelect = onToggleSelect, slots = slots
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
        onResult: (String) -> Unit
    ) -> Unit
) {
    val theme = LocalThemeState.current
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var type by remember(initial.id) { mutableStateOf(initial.templateType) }
    // در حالتِ ساخت، پنل برای هر نوع یک محتوای پیش‌فرضِ آماده می‌گذارد؛ اپ هم
    // با همان متن‌ها شروع می‌کند و با عوض‌شدنِ نوع، محتوا هم عوض می‌شود.
    val initialContent = if (isCreate && initial.content.isBlank()) {
        com.mrm.pgmanager.data.model.ClientTemplateDefaults.contentFor(initial.templateType)
    } else initial.content
    var content by remember(initial.id) { mutableStateOf(initialContent) }
    var isDefault by remember(initial.id) { mutableStateOf(initial.isDefault) }
    var saving by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var serverError by remember(initial.id) { mutableStateOf<String?>(null) }
    val contentInteraction = remember { MutableInteractionSource() }
    val contentFocused by contentInteraction.collectIsFocusedAsState()
    val contentLabel = stringResource(R.string.ct_content)

    val errorKey = ClientTemplateValidation.validate(name, content)
        ?: ClientTemplateValidation.validateContent(type, content)
    val errName = stringResource(R.string.err_ct_name)
    val errNameLong = stringResource(R.string.err_ct_name_long)
    val errContent = stringResource(R.string.err_ct_content)
    val errContentJson = stringResource(R.string.ct_invalid_json)
    val errorText = when {
        serverError != null -> serverError
        !touched -> null
        errorKey == ClientTemplateValidation.ERR_NAME -> errName
        errorKey == ClientTemplateValidation.ERR_NAME_LONG -> errNameLong
        errorKey == ClientTemplateValidation.ERR_CONTENT -> errContent
        errorKey == ClientTemplateValidation.ERR_CONTENT_JSON -> errContentJson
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
        else -> null
    }
    val canSave = errorKey == null && !saving
    val charCount = stringResource(R.string.ct_chars_fmt, content.length)
    val dirty = name != initial.name || type != initial.templateType ||
        content != initialContent || isDefault != initial.isDefault
    var discardConfirmation by remember(initial.id) { mutableStateOf(false) }
    fun requestDismiss() {
        if (saving) return
        if (dirty) discardConfirmation = true else onDismiss()
    }
    val sheetState = rememberAppSheetState { target ->
        target != androidx.compose.material3.SheetValue.Hidden || (!saving && !dirty)
            .also { if (!it && !saving) discardConfirmation = true }
    }

    AppModalBottomSheet(
        onDismissRequest = { requestDismiss() },
        sheetState = sheetState,
        containerColor = theme.dialogBgColor,
        contentColor = theme.inkColor,
        tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = {
            Box(
                Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(width = 36.dp, height = 4.dp)
                        .clip(DsRadius.Full).background(theme.borderColor)
                )
            }
        }
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 800.dp)
                .imePadding()
                .padding(bottom = DsSpacing.Md)
        ) {
            InfraEditorHeader(
                icon = AppIcon.Template,
                title = stringResource(if (isCreate) R.string.ct_create else R.string.ct_edit),
                subtitle = stringResource(R.string.ct_subtitle),
                onClose = { requestDismiss() },
                closeEnabled = !saving
            )
            Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                    InfraFieldLabel(
                        stringResource(R.string.ct_name),
                        color = if (nameError != null) DsSemantic.Danger else null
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
                        nameError != null -> InfraFieldError(nameError)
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
                            color = if (contentError != null) DsSemantic.Danger else null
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
                            enabled = !saving
                        )
                        if (content.isEmpty()) Text(
                            stringResource(R.string.ct_content_hint),
                            fontSize = DsFont.Caption, color = theme.tertiaryColor
                        )
                    }
                    contentError?.let { InfraFieldError(it) }
                }

                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                        .clickable(enabled = !saving) { isDefault = !isDefault },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                ) {
                    CheckboxIcon(selected = isDefault, onToggle = { if (!saving) isDefault = !isDefault })
                    Text(
                        stringResource(R.string.ct_default), fontSize = DsFont.Body, color = theme.inkColor
                    )
                }
            }
            // خلاصهٔ فوتر می‌ماند (خطای سرور/اعتبارسنجی)؛ جزئیات کنار خودِ فیلد است.
            errorText?.let {
                Text(
                    it, fontSize = DsFont.Caption, color = DsSemantic.Danger,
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
                        ) { err ->
                            saving = false
                            serverError = err
                        }
                    }
                },
                // ذخیره با نامِ خالی هم قابلِ لمس است تا خطای فیلد دیده شود.
                saveEnabled = !saving,
                saving = saving
            )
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
