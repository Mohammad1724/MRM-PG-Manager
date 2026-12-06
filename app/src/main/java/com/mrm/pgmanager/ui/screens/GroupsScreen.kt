package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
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
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()

    val groupsKey = PanelCache.groupsKey(session)
    val inboundsKey = PanelCache.inboundsKey(session)
    var groups by remember(session) {
        mutableStateOf(PanelCache.get<List<GroupDetail>>(groupsKey) ?: emptyList())
    }
    var availableInbounds by remember(session) {
        mutableStateOf(PanelCache.get<List<String>>(inboundsKey) ?: emptyList())
    }
    var loading by remember(session) { mutableStateOf(PanelCache.get<List<GroupDetail>>(groupsKey) == null) }
    var refreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf<String?>(null) }
    // نوار خطای غیرمسدودکننده وقتی فهرست روی صفحه است (مثلاً حذفِ ناموفق).
    var banner by remember { mutableStateOf<String?>(null) }
    // پیام‌ها از قبل ترجمه می‌شوند (stringResource فقط داخل @Composable مجاز است).
    val msgCreated = stringResource(R.string.group_created)
    val msgUpdated = stringResource(R.string.group_updated)
    val msgDeleted = stringResource(R.string.group_deleted)
    val msgLoadFailed = stringResource(R.string.load_failed)

    // ویرایشگر: null یعنی بسته. GroupDetail با id=0 یعنی «ساخت جدید».
    var editing by remember { mutableStateOf<GroupDetail?>(null) }
    var deleting by remember { mutableStateOf<GroupDetail?>(null) }

    suspend fun load(silent: Boolean = false) {
        if (!silent) loading = true
        runCatching { PanelApi.groupsDetailed(session) }
            .onSuccess { groups = it; loadError = null; PanelCache.put(groupsKey, it) }
            .onFailure { loadError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
        // تگ‌ها اختیاری‌اند؛ نبودشان صفحه را از کار نمی‌اندازد.
        runCatching { PanelApi.inboundTags(session) }
            .onSuccess { availableInbounds = it; PanelCache.put(inboundsKey, it) }
        loading = false
    }

    LaunchedEffect(session) {
        // دادهٔ تازه = بدون درخواست؛ سوایپ روان می‌ماند.
        if (!PanelCache.isFresh(groupsKey)) load(silent = groups.isNotEmpty())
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

    val canCreate = com.mrm.pgmanager.data.AdminAccess.can("groups", "create")
    val canUpdate = com.mrm.pgmanager.data.AdminAccess.can("groups", "update")
    val canDelete = com.mrm.pgmanager.data.AdminAccess.can("groups", "delete")
    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (canCreate) PGFAB(
                icon = AppIcon.Add,
                contentDescription = addGroupLabel,
                modifier = Modifier.padding(bottom = DsSpacing.FabClearance, end = DsSpacing.Xs)
            ) { editing = GroupDetail(id = 0, name = "") }
        }
    ) { padding ->
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; load(true); refreshing = false } },
            state = pullState,
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    isRefreshing = refreshing, state = pullState,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = theme.cardSurfaceColor, color = theme.accentTextColor
                )
            }
        ) {
            Column(
                Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding()
                    // دکمهٔ همبرگری حذف شده (ناوبری به کپسولِ پایین رفت)، پس دیگر
                    // لازم نیست ۵۶dp بالای صفحه خالی بماند.
                    .padding(start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid, bottom = DsSpacing.Mid),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
            ) {
                PGScreenHeader(
                    title = stringResource(R.string.groups_title),
                    subtitle = stringResource(R.string.groups_subtitle),
                    refreshing = refreshing,
                    onRefresh = { scope.launch { refreshing = true; load(true); refreshing = false } },
                    onOpenSettings = onOpenSettings,
                    settingsLabel = settingsLabel,
                    refreshLabel = refreshLabel,
                    badge = if (groups.isNotEmpty()) ({ PGBadge("${groups.size}") }) else null
                )

                // ── پیام موفقیت
                androidx.compose.animation.AnimatedVisibility(
                    visible = toast != null,
                    enter = DsTransition.bannerEnter,
                    exit = DsTransition.bannerExit
                ) {
                    val msg = toast.orEmpty()
                    Row(
                        Modifier.fillMaxWidth().clip(DsRadius.Md)
                            .background(DsSemantic.Success.copy(0.12f))
                            .border(BorderStroke(DsBorder.Hairline, DsSemantic.Success.copy(0.24f)), DsRadius.Md)
                            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        RoundedAppIcon(AppIcon.CheckCircle, tint = DsSemantic.Success, size = 14.dp)
                        Text(msg, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.successTextColor)
                    }
                }

                // ── نوار خطای غیرمسدودکننده (قابل بستن)
                banner?.let { msg ->
                    Row(
                        Modifier.fillMaxWidth().clip(DsRadius.Md)
                            .background(DsSemantic.Danger.copy(0.12f))
                            .border(BorderStroke(DsBorder.Hairline, DsSemantic.Danger.copy(0.24f)), DsRadius.Md)
                            .padding(horizontal = DsSpacing.Mid),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        RoundedAppIcon(AppIcon.Warning, tint = DsSemantic.Danger, size = 14.dp)
                        Text(
                            msg, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold,
                            color = DsSemantic.Danger, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        Box(
                            Modifier.padding(10.dp).size(20.dp).clip(DsRadius.Xs).clickable { banner = null },
                            contentAlignment = Alignment.Center
                        ) { Text("×", fontSize = DsFont.BodyLg, color = DsSemantic.Danger) }
                    }
                }

                if (groups.isNotEmpty()) loadError?.let { message ->
                    InfraBanner(message, success = false) { loadError = null }
                }

                // ── جست‌وجو (فقط وقتی چیزی برای جست‌وجو هست)
                if (groups.isNotEmpty()) {
                    PGSearchBar(query = query, onQueryChange = { query = it }, placeholder = stringResource(R.string.search_groups))
                }

                when {
                    loading && groups.isEmpty() -> {
                        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            MrmBusyIndicator(color = theme.accentPrimary, size = 40.dp, strokeWidth = 2.5.dp)
                        }
                    }

                    loadError != null && groups.isEmpty() -> {
                        MrmErrorState(
                            onRetry = { scope.launch { load() } },
                            message = loadError
                        )
                    }

                    groups.isEmpty() -> MrmEmptyState(
                        title = stringResource(R.string.no_groups),
                        subtitle = stringResource(R.string.no_groups_hint),
                        icon = AppIcon.Folder
                    ) {
                        if (canCreate) PGPrimaryButton(
                            stringResource(R.string.create_group),
                            onClick = { editing = GroupDetail(id = 0, name = "") },
                            icon = AppIcon.Add
                        )
                    }

                    filtered.isEmpty() -> {
                        // گروه هست ولی جست‌وجو چیزی پیدا نکرد.
                        MrmEmptyState(
                            title = stringResource(R.string.no_results),
                            subtitle = stringResource(R.string.no_results_hint),
                            icon = AppIcon.Search
                        ) {
                            PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" })
                        }
                    }

                    else -> {
                        val listIntro = rememberListIntro()
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            itemsIndexed(filtered, key = { _, g -> g.id }) { index, group ->
                                Box(Modifier.animateItem().listIntro(listIntro, index)) {
                                    GroupRow(
                                        group = group,
                                        onEdit = { editing = group },
                                        canEdit = canUpdate,
                                        onDelete = if (canDelete) ({ deleting = group }) else null
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ── ویرایشگر (ساخت/ویرایش)
    editing?.takeIf { if (it.id == 0) canCreate else canUpdate }?.let { target ->
        GroupEditorDialog(
            initial = target,
            availableInbounds = availableInbounds,
            existingNames = groups.filter { it.id != target.id }.map { it.name },
            onDismiss = { editing = null },
            onSave = { name, tags, disabled, onResult ->
                scope.launch {
                    val isCreate = target.id == 0
                    runCatching {
                        if (isCreate) PanelApi.createGroup(session, name, tags, disabled)
                        else PanelApi.modifyGroup(session, target.id, name, tags, disabled)
                    }.onSuccess {
                        editing = null
                        toast = if (isCreate) msgCreated else msgUpdated
                        load(silent = true)
                    }.onFailure { e ->
                        // دیالوگ باز می‌ماند و خطا داخل خودش نمایش داده می‌شود.
                        onResult(com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e))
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
            onDismiss = { deleting = null },
            onConfirm = {
                scope.launch {
                    runCatching { PanelApi.deleteGroup(session, target.id) }
                        .onSuccess { toast = msgDeleted; load(silent = true) }
                        // فهرست روی صفحه است، پس نوار خطای بالای فهرست را نشان می‌دهیم.
                        .onFailure { banner = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it) }
                    deleting = null
                }
            }
        )
    }
}

/** یک ردیفِ گروه در فهرست. */
@Composable
private fun GroupRow(group: GroupDetail, onEdit: () -> Unit, canEdit: Boolean, onDelete: (() -> Unit)?) {
    val theme = LocalThemeState.current
    val deleteGroupLabel = stringResource(R.string.delete_group_cd)
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .clickable(enabled = canEdit) { onEdit() }
            .heightIn(min = 40.dp)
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
                tint = if (group.isDisabled) theme.mutedColor else theme.accentPrimary,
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

        if (onDelete != null) Box(
            Modifier.padding(4.dp).size(32.dp).clip(DsRadius.Sm).clickable { onDelete() }.background(theme.searchBgColor)
                .semantics { contentDescription = deleteGroupLabel }
                ,
            contentAlignment = Alignment.Center
        ) { RoundedAppIcon(AppIcon.Delete, tint = DsSemantic.Danger, size = 15.dp) }
    }
}

/**
 * دیالوگِ ساخت/ویرایش گروه.
 * `initial.id == 0` یعنی حالتِ ساخت — در این حالت پنل حداقل یک inbound می‌خواهد.
 */
@Composable
private fun GroupEditorDialog(
    initial: GroupDetail,
    availableInbounds: List<String>,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, List<String>, Boolean, (String) -> Unit) -> Unit
) {
    val theme = LocalThemeState.current
    val isCreate = initial.id == 0

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var disabled by remember(initial.id) { mutableStateOf(initial.isDisabled) }
    var selectedTags by remember(initial.id) { mutableStateOf(initial.inboundTags.toSet()) }
    var saving by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    // خطای برگشتی از سرور (مثلاً نام تکراری که پنل رد می‌کند)
    var serverError by remember(initial.id) { mutableStateOf<String?>(null) }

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

    AppDialog(onDismissRequest = { if (!saving) onDismiss() }) {
        androidx.compose.runtime.CompositionLocalProvider(com.mrm.pgmanager.ui.components.LocalFormEnabled provides !saving) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
        ) {
            Text(
                stringResource(if (isCreate) R.string.create_group else R.string.edit_group),
                fontSize = DsFont.BaseLg, fontWeight = FontWeight.Bold, color = theme.inkColor
            )

            // نام گروه
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Text(stringResource(R.string.group_name), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.mutedColor)
                CompactGlassField(
                    value = name,
                    onValueChange = { name = it; touched = true; serverError = null },
                    placeholder = stringResource(R.string.group_name_hint),
                    keyboardType = KeyboardType.Text,
                    leadingAppIcon = AppIcon.Folder
                )
            }

            // انتخاب inbound tags
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.inbound_tags), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.mutedColor)
                    if (selectedTags.isNotEmpty()) PGBadge(stringResource(R.string.selected_count, selectedTags.size))
                }
                if (allTags.isEmpty()) {
                    Text(stringResource(R.string.no_inbounds_available), fontSize = DsFont.Caption, color = theme.mutedColor)
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState())
                            .clip(DsRadius.Md).background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                            .padding(vertical = DsSpacing.Xs)
                    ) {
                        allTags.forEach { tag ->
                            val checked = tag in selectedTags
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = !saving) {
                                        selectedTags = if (checked) selectedTags - tag else selectedTags + tag
                                        touched = true
                                    }
                                    .padding(horizontal = DsSpacing.Mid),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
                            ) {
                                CheckboxIcon(
                                    selected = checked,
                                    onToggle = {
                                        selectedTags = if (checked) selectedTags - tag else selectedTags + tag
                                        touched = true
                                    }
                                )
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
            }

            // غیرفعال‌سازی گروه
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Md)
                    .clickable(enabled = !saving) { disabled = !disabled }
                    .padding(vertical = DsSpacing.Xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
            ) {
                CheckboxIcon(selected = disabled, onToggle = { disabled = !disabled })
                Text(stringResource(R.string.group_is_disabled_label), fontSize = DsFont.Body, color = theme.inkColor)
            }

            errorText?.let {
                Text(it, fontSize = DsFont.Caption, color = DsSemantic.Danger, fontWeight = FontWeight.SemiBold)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGSecondaryButton(stringResource(R.string.cancel), onClick = { if (!saving) onDismiss() }, modifier = Modifier.weight(1f), enabled = !saving)
                PGPrimaryButton(
                    stringResource(R.string.save_changes),
                    onClick = {
                        touched = true
                        if (canSave) {
                            saving = true
                            serverError = null
                            onSave(name.trim(), selectedTags.toList(), disabled) { err ->
                                saving = false
                                serverError = err
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = canSave, loading = saving, icon = null, adorned = false
                )
            }
        }
    }
    }
}
