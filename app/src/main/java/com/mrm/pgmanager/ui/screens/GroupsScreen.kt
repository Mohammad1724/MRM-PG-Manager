package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.rememberFabScrollVisibility
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.GroupDetail
import com.mrm.pgmanager.data.model.GroupValidation
import com.mrm.pgmanager.data.model.Session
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
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.designsystem.rememberSheetAutoFocus
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive

/**
 * صفحهٔ مدیریت گروه‌ها — فهرست، ساخت، ویرایش و حذف.
 *
 * پنل نامِ گروه را ۳..۶۴ کاراکتر می‌پذیرد و برای ساخت حداقل یک inbound tag لازم دارد؛
 * اعتبارسنجی در GroupValidation (لایهٔ مدل) انجام می‌شود تا قابلِ تست باشد.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(session: Session, onOpenSettings: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settingsLabel = stringResource(R.string.app_settings)
    val refreshLabel = stringResource(R.string.refresh)
    val addGroupLabel = stringResource(R.string.add_group)
    val theme = LocalThemeState.current
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val sectionMemory = memory.bucket("inventory-groups")
    val scope = sectionMemory.scope
    val canRead = com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")

    val groupsKey = PanelCache.groupsKey(session)
    val inboundsKey = PanelCache.inboundsKey(session)
    var groups by sectionMemory.retain("groups") {
        mutableStateOf(PanelCache.get<List<GroupDetail>>(groupsKey) ?: emptyList())
    }
    var availableInbounds by sectionMemory.retain("availableInbounds") {
        mutableStateOf(PanelCache.get<List<String>>(inboundsKey) ?: emptyList())
    }
    var loading by sectionMemory.retain("loading") { mutableStateOf(PanelCache.get<List<GroupDetail>>(groupsKey) == null) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    // نوار خطای غیرمسدودکننده وقتی فهرست روی صفحه است (مثلاً حذفِ ناموفق).
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }
    // پیام‌ها از قبل ترجمه می‌شوند (stringResource فقط داخل @Composable مجاز است).
    val msgCreated = stringResource(R.string.group_created)
    val msgUpdated = stringResource(R.string.group_updated)
    val msgDeleted = stringResource(R.string.group_deleted)
    val msgLoadFailed = stringResource(R.string.load_failed)

    // ویرایشگر: null یعنی بسته. GroupDetail با id=0 یعنی «ساخت جدید».
    var editing by sectionMemory.retain("editing") { mutableStateOf<GroupDetail?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<GroupDetail?>(null) }
    var deleteBusyId by sectionMemory.retain("deleteBusyId") { mutableStateOf<Int?>(null) }
    var detail by sectionMemory.retain("detail") { mutableStateOf<GroupDetail?>(null) }
    // Optional inbound choices: failure is stored for the editor (where it
    // is relevant), never bannered permanently over the list.
    var inboundError by sectionMemory.retain("inboundError") { mutableStateOf<String?>(null) }

    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    suspend fun load(silent: Boolean = false) {
        val request = ++loadRequest
        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")) {
            groups = emptyList(); availableInbounds = emptyList()
            loading = false; refreshing = false; loadError = null
            PanelCache.invalidate(groupsKey)
            return
        }
        if (!silent && groups.isEmpty()) loading = true
        refreshing = true
        try {
            val result = PanelApi.groupsDetailed(session)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")) {
                groups = result; loadError = null; PanelCache.put(groupsKey, result)
            }
            if (com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")) {
                try {
                    val choices = PanelApi.inboundTagsStrict(session)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")) {
                        availableInbounds = choices; inboundError = null; PanelCache.put(inboundsKey, choices)
                    }
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // Silent-optional like the Hosts baseline: no list banner
                    // (a role without inbounds read would see it forever);
                    // the editor shows the reason where tags are picked.
                    if (request == loadRequest) {
                        inboundError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
                    }
                }
            } else availableInbounds = emptyList()
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request == loadRequest && com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")) {
                val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(error)
                if (kind == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN || kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) {
                    groups = emptyList(); PanelCache.invalidate(groupsKey)
                }
                loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
            }
        } finally {
            if (request == loadRequest) { loading = false; refreshing = false }
        }
    }

    LaunchedEffect(session, canRead) {
        if (!canRead) detail = null
        if (!canRead || !PanelCache.isFresh(groupsKey)) load(silent = groups.isNotEmpty())
    }

    // پیام موفقیت پس از ۲ ثانیه محو می‌شود.
    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2200)
            toast = null
        }
    }

    val filtered = remember(groups, query) {
        val q = query.trim()
        if (q.isEmpty()) groups
        else groups.filter { g ->
            g.name.contains(q, ignoreCase = true) ||
                g.inboundTags.any { it.contains(q, ignoreCase = true) }
        }
    }

    val canCreate = com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "create")
    val canUpdate = com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "update")
    val canDelete = com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "delete")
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
    val groupCount = when {
        !canRead || (loading && groups.isEmpty()) -> null
        query.isNotBlank() -> filtered.size
        else -> groups.size
    }
    // ورودِ پلکانی فقط وقتی داده رسیده باشد ساخته می‌شود (مثلِ نود/هاست)؛
    // ساختِ بی‌قید در شروعِ صفحه یعنی پنجرهٔ ۹۰۰ms در بارگذاریِ شبکه تمام شود.
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    Column(Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding()) {
        PGScreenHeader(title = stringResource(R.string.groups_title), subtitle = stringResource(R.string.groups_subtitle), compact = true,
            refreshing = refreshing, onRefresh = { if (!refreshing) scope.launch { load(true) } }, showRefresh = canRead,
            onOpenSettings = onOpenSettings, settingsLabel = settingsLabel, refreshLabel = refreshLabel,
            badge = groupCount?.let { count -> { PGBadge(com.mrm.pgmanager.utils.localizedCount(count, com.mrm.pgmanager.utils.rememberIsFa()), prominent = true) } },
            modifier = Modifier.padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Mid))
        InfraScrollableContent(listTag = "groups_inventory_list", refreshing = refreshing,
            modifier = Modifier.nestedScroll(fabScroll),
            bottomPadding = if (showAdd) 156.dp else DsSpacing.Xl,
            onRefresh = if (canRead) ({ scope.launch { load(true) } }) else null,
            overlay = {
                PGFAB(
                    icon = AppIcon.Add, contentDescription = addGroupLabel,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 96.dp, end = DsSpacing.Mid),
                    visible = fabVisibility.visible && showAdd, compact = true
                ) { editing = GroupDetail(id = 0, name = "") }
            },
            header = {
                Column {
                    AnimatedInfraBanner(text = toast, success = true, bottomSpacing = DsSpacing.Mid)
                    AnimatedInfraBanner(text = banner, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
                    AnimatedInfraBanner(text = if (canRead && groups.isNotEmpty()) loadError else null, success = false, bottomSpacing = DsSpacing.Mid) { loadError = null }
                    if (canRead && groups.isNotEmpty()) {
                        PGSearchBar(query, onQueryChange = { query = it }, placeholder = stringResource(R.string.search_groups))
                    }
                }
            }) {
            when {
                !canRead -> item("permission") { MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.err_forbidden_panel),
                    subtitle = stringResource(R.string.common_forbidden_hint), icon = AppIcon.Lock) }
                loading && groups.isEmpty() -> item("loading") { InfraSkeletonRows(modifier = dsStateItem()) }
                loadError != null && groups.isEmpty() -> item("error") {
                    MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { load() } }, message = loadError)
                }
                groups.isEmpty() -> item("empty") { MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_groups),
                    subtitle = stringResource(R.string.no_groups_hint), icon = AppIcon.Folder) }
                filtered.isEmpty() -> item("no_results") { MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results),
                    subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                    PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" })
                } }
                else -> itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                    Box(dsAnimateItem().listIntro(requireNotNull(intro), index)) {
                        GroupRow(group = item,
                            onEdit = { if (deleteBusyId == null) { if (canUpdate) editing = item else detail = item } },
                            canEdit = canUpdate, busy = deleteBusyId == item.id,
                            onDelete = if (canDelete && deleteBusyId == null) ({ deleting = item }) else null)
                    }
                }
            }
        }
    }

    // ── ویرایشگر (ساخت/ویرایش)
    // Keep mounted on permission loss (like API keys): save rechecks and
    // surfaces forbidden instead of vanishing/resurrecting with its draft.
    editing?.let { target ->
        GroupEditorPage(
            initialSeed = target,
            availableInbounds = availableInbounds,
            inboundError = inboundError,
            existingNames = groups.filter { it.id != target.id }.map { it.name },
            onDismiss = { memory.forget("group-editor:${target.id}"); editing = null },
            onSave = { name, tags, disabled, onResult ->
                scope.launch {
                    val isCreate = target.id == 0
                    if ((!isCreate && !com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read")) ||
                        !com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", if (isCreate) "create" else "update")) {
                        onResult(context.getString(R.string.err_forbidden_panel), false)
                        return@launch
                    }
                    runCatching {
                        if (isCreate) PanelApi.createGroup(session, name, tags, disabled)
                        else PanelApi.modifyGroupSafely(session, target, name, tags, disabled)
                    }.onSuccess {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        // Null error = saved: the editor plays its exit
                        // and onDismiss removes it (forgetting the draft).
                        onResult(null, false)
                        toast = if (isCreate) msgCreated else msgUpdated
                        load(silent = true)
                    }.onFailure { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        // Keep the page and its draft visible for repair.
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
        val warning = if (target.totalUsers > 0)
            stringResource(R.string.delete_group_warning, target.totalUsers) else ""
        ConfirmActionDialog(
            title = stringResource(R.string.delete_group),
            message = stringResource(R.string.delete_group_confirm, target.name) +
                (if (warning.isNotEmpty()) "\n\n$warning" else ""),
            confirmLabel = stringResource(R.string.delete_group),
            danger = true,
            busy = deleteBusyId == target.id,
            onDismiss = { if (deleteBusyId == null) deleting = null },
            onConfirm = {
                if (deleteBusyId != null) return@ConfirmActionDialog
                deleteBusyId = target.id
                scope.launch {
                    try {
                        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "read") ||
                            !com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "delete")) {
                            banner = context.getString(R.string.err_forbidden_panel)
                            return@launch
                        }
                        runCatching { PanelApi.deleteGroup(session, target.id) }
                            .onSuccess { toast = msgDeleted; load(silent = true) }
                            // فهرست روی صفحه است، پس نوار خطای بالای فهرست را نشان می‌دهیم.
                            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
                    } finally {
                        // No double delete / edit-after-delete while in flight.
                        deleteBusyId = null
                        if (deleting?.id == target.id) deleting = null
                    }
                }
            }
        )
    }

    detail?.let { target ->
        GroupDetailsDialog(group = target, onDismiss = { detail = null })
    }
}

/** Read-only group details for roles without groups.update. */
@Composable
private fun GroupDetailsDialog(group: GroupDetail, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    AppDialog(onDismissRequest = onDismiss, paneTitle = group.name) {
        Column(
            Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(group.name, fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold,
                color = theme.inkColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            SettingsInfoRow(stringResource(R.string.ar_total_users),
                group.totalUsers.toString())
            if (group.inboundTags.isNotEmpty()) {
                SettingsInfoRow(stringResource(R.string.inbound_tags),
                    group.inboundTags.joinToString(", "))
            }
            if (group.isDisabled) {
                SettingsInfoRow(stringResource(R.string.group_disabled),
                    stringResource(R.string.infra_value_yes))
            }
            PGSecondaryButton(text = stringResource(R.string.cd_close),
                onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** یک ردیفِ گروه در فهرست. */
@Composable
private fun GroupRow(group: GroupDetail, onEdit: () -> Unit, canEdit: Boolean, busy: Boolean = false, onDelete: (() -> Unit)?) {
    val theme = LocalThemeState.current
    val deleteGroupLabel = stringResource(R.string.delete_group_cd)
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .clickable(enabled = !busy, role = Role.Button) { onEdit() }
            .heightIn(min = 48.dp)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // آیکون گروه با رنگِ وضعیت
        Box(
            Modifier.size(36.dp).clip(DsRadius.Md)
                .background(if (group.isDisabled) theme.searchBgColor else theme.accentPrimary.copy(0.14f)),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(
                AppIcon.Folder,
                tint = if (group.isDisabled) theme.mutedColor else theme.accentIconColor,
                size = 17.dp
            )
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Text(
                    group.name, fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold,
                    color = if (group.isDisabled) theme.mutedColor else theme.inkColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (group.isDisabled) PGBadge(stringResource(R.string.group_disabled), DsSemantic.DangerSoft)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Text(
                    stringResource(R.string.group_users_count, group.totalUsers),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
                if (group.inboundTags.isNotEmpty()) {
                    Text("•", fontSize = DsFont.Caption, color = theme.mutedColor)
                    Text(
                        group.inboundTags.joinToString(", "),
                        fontSize = DsFont.Caption, color = theme.mutedColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (busy) MrmBusyIndicator(color = theme.accentIconColor, size = 15.dp, strokeWidth = 2.dp)
        else if (!canEdit) RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = 15.dp)
        if (onDelete != null) Box(
            Modifier.size(48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) { onDelete() }
                .semantics { contentDescription = deleteGroupLabel },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(28.dp).clip(DsRadius.Sm).background(theme.searchBgColor),
                contentAlignment = Alignment.Center) {
                RoundedAppIcon(AppIcon.Delete, tint = metaTextOn(DsSemantic.Danger,
                    theme.searchBgColor.compositeOver(theme.cardSurfaceColor).compositeOver(theme.backgroundColor)), size = 15.dp)
            }
        }
    }
}

/**
 * صفحهٔ ساخت/ویرایش گروه.
 * `initial.id == 0` یعنی حالتِ ساخت — در این حالت پنل حداقل یک inbound می‌خواهد.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupEditorPage(
    initialSeed: GroupDetail,
    availableInbounds: List<String>,
    existingNames: List<String>,
    inboundError: String? = null,
    onDismiss: () -> Unit,
    onSave: (String, List<String>, Boolean, (String?, Boolean) -> Unit) -> Unit
) {
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val editorMemory = memory.bucket("group-editor:${initialSeed.id}")
    val initial = editorMemory.retain("initial") { initialSeed }
    val theme = LocalThemeState.current
    val isCreate = initial.id == 0
    // Create only: keyboard ready on the name field once the sheet settles.
    val nameFocus = rememberSheetAutoFocus(isCreate)

    var name by editorMemory.retain("name") { mutableStateOf(initial.name) }
    var disabled by editorMemory.retain("disabled") { mutableStateOf(initial.isDisabled) }
    var selectedTags by editorMemory.retain("selectedTags") { mutableStateOf(initial.inboundTags.toSet()) }
    var saving by editorMemory.retain("saving") { mutableStateOf(false) }
    var touched by editorMemory.retain("touched") { mutableStateOf(false) }
    // خطای برگشتی از سرور (مثلاً نام تکراری که پنل رد می‌کند)
    var serverError by editorMemory.retain("serverError") { mutableStateOf<String?>(null) }

    // اگر گروه تگی دارد که دیگر روی پنل نیست، باز هم نشانش می‌دهیم تا سهواً حذف نشود.
    val allTags = remember(availableInbounds, initial.inboundTags) {
        (availableInbounds + initial.inboundTags).distinct()
    }

    val errorKey = GroupValidation.validate(name, selectedTags.toList(), isCreate)
    val duplicate = name.trim().isNotEmpty() &&
        existingNames.any { it.equals(name.trim(), ignoreCase = true) }
    val nameShort = stringResource(R.string.err_name_short)
    val nameLong = stringResource(R.string.err_name_long)
    val noInbound = stringResource(R.string.err_no_inbound)
    val nameTaken = stringResource(R.string.err_name_taken)
    val errorText = when {
        serverError != null -> serverError
        !touched -> null
        errorKey == GroupValidation.ERR_NAME_SHORT -> nameShort
        errorKey == GroupValidation.ERR_NAME_LONG -> nameLong
        errorKey == GroupValidation.ERR_NO_INBOUND -> noInbound
        duplicate -> nameTaken
        else -> null
    }
    val canSave = errorKey == null && !duplicate && !saving

    var writeBlocked by editorMemory.retain("writeBlocked") { mutableStateOf(false) }
    fun draftSnapshot() = listOf(name, disabled, selectedTags)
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
        // Guard (saving / dirty -> discard dialog) is asked exactly
        // once by requestClose; a clean close plays the exit, then
        // onSheetDismiss removes the editor.
        sheetState.requestClose()
    }
    EditorPageScaffold(
        title = stringResource(if (isCreate) R.string.create_group else R.string.edit_group),
        subtitle = "", icon = AppIcon.Folder, onBack = ::requestDismiss,
        saving = saving, blocked = writeBlocked,
        saveLabel = stringResource(if (isCreate) R.string.create_group else R.string.save_changes),
        onSave = { if (!saving && !writeBlocked) {
                        touched = true
                        if (canSave) {
                            saving = true
                            serverError = null
                            onSave(name.trim(), selectedTags.toList(), disabled) { err, blocked ->
                                writeBlocked = blocked
                                saving = false
                                if (err == null) sheetState.closeNow() else serverError = err
                            }
                        }

        } },
        error = errorText, onDismissError = { serverError = null; touched = false },
        userFormStyle = true,
        saveIcon = if (isCreate) AppIcon.Add else AppIcon.Check,
        sheetState = sheetState, onSheetDismiss = onDismiss
    ) {
            // نام گروه
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                InfraFieldLabel(stringResource(R.string.group_name))
                CompactGlassField(
                    value = name,
                    onValueChange = { name = it; touched = true; serverError = null },
                    placeholder = stringResource(R.string.group_name_hint),
                    keyboardType = KeyboardType.Text,
                    leadingAppIcon = AppIcon.Folder,
                    focusRequester = nameFocus
                )
            }

            // انتخاب inbound tags
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    InfraFieldLabel(stringResource(R.string.inbound_tags))
                    if (selectedTags.isNotEmpty()) PGBadge(stringResource(R.string.selected_count, com.mrm.pgmanager.utils.localizedCount(selectedTags.size, com.mrm.pgmanager.utils.rememberIsFa())))
                }
                if (allTags.isEmpty()) {
                    // Relevant here (unlike the list): say why no tags can be
                    // picked instead of claiming the panel has none.
                    Text(inboundError ?: stringResource(R.string.no_inbounds_available),
                        fontSize = DsFont.Caption, color = theme.mutedColor)
                } else {
                    if (inboundError != null) {
                        Text(inboundError, fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                    allTags.forEach { tag ->
                        val checked = tag in selectedTags
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                                .toggleable(
                                    value = checked, enabled = !saving && !writeBlocked,
                                    role = Role.Checkbox
                                ) {
                                    selectedTags = if (it) selectedTags + tag else selectedTags - tag
                                    touched = true
                                }
                                .padding(vertical = DsSpacing.Xs)
                                .background(dsAnimateColor(if (checked) theme.inkColor.copy(0.06f) else theme.searchBgColor, "groupChoiceBackground"), DsRadius.Md)
                                .border(BorderStroke(DsBorder.Hairline,
                                    dsAnimateColor(if (checked) theme.inkColor.copy(0.15f) else theme.borderColor, "groupChoiceBorder")), DsRadius.Md)
                                .padding(horizontal = DsSpacing.Mid),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                        ) {
                            CheckboxGlyph(selected = checked)
                            Text(
                                tag, fontSize = DsFont.Body,
                                color = if (checked) theme.inkColor else theme.mutedColor,
                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // غیرفعال‌سازی گروه
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                    .toggleable(
                        value = disabled, enabled = !saving && !writeBlocked,
                        role = Role.Checkbox
                    ) { disabled = it },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
            ) {
                CheckboxGlyph(selected = disabled)
                Text(stringResource(R.string.group_is_disabled_label), fontSize = DsFont.Body, color = theme.inkColor)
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
