package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.PanelAdmin
import com.mrm.pgmanager.data.model.PanelAdminRole
import com.mrm.pgmanager.data.model.PermissionScope
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGBadge
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.primarySurface
import com.mrm.pgmanager.utils.ApiErrorMapper
import com.mrm.pgmanager.utils.formatBytes
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * **«اپراتورها و نقش‌ها»** — دو تبِ خواندنی: فهرستِ ادمین‌های پنل و نقش‌هایشان.
 *
 * ### چرا این صفحه
 * هر دکمه‌ای که در اپ با `AdminAccess.can(...)` پنهان می‌شود، ریشه‌اش در همین
 * جدول است؛ ولی از گوشی هیچ راهی برای دیدنِ آن نبود. نتیجه دو مشکوکِ همیشگی:
 * «چرا دکمهٔ حذف برای من نیست؟» و «این نقش دقیقاً چه می‌تواند بکند؟». حالا
 * هر دو از همین‌جا جواب می‌گیرند، بدونِ باز کردنِ پنلِ وب.
 *
 * ### خواندن و نوشتن
 * فهرست و جزئیات این‌جا دیده می‌شود و ساخت/ویرایش/حذف هم از همین صفحه انجام
 * می‌شود — ویرایشگرها صفحه‌های درختی‌اند ([AdminEditorPage] و [RoleEditorPage])
 * و هر دکمه پشتِ همان مجوزی است که پنل برای همان کار می‌خواهد
 * (`admins:create/update/delete` و `admin_roles:create/update/delete`).
 *
 * ### دسترسی‌ها
 *  • تبِ اپراتورها: `admins.read` (بدونِ آن کارتِ صفحه در «پنلِ من» هم نیست).
 *  • تبِ نقش‌ها: `admin_roles.read` — اگر نباشد تب ساخته نمی‌شود (پنل ۴۰۳ می‌داد).
 */
@Composable
fun AdminsRolesScreen(
    session: Session,
    onBack: (() -> Unit)?,
    onModalOpenChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()

    val canReadRoles = AdminAccess.can("admin_roles", "read")
    var tab by rememberSaveable { mutableStateOf(0) }

    val adminsCacheKey = PanelCache.adminsKey(session)
    val rolesCacheKey = PanelCache.adminRolesKey(session)

    var admins by remember(session) { mutableStateOf(PanelCache.get<List<PanelAdmin>>(adminsCacheKey) ?: emptyList()) }
    var roles by remember(session) { mutableStateOf(PanelCache.get<List<PanelAdminRole>>(rolesCacheKey) ?: emptyList()) }
    // Per-tab loading/error: one list served from cache must not make the
    // other tab claim "empty" while it loads, and a failure in one tab is
    // that tab's error only (not a banner plus a full-screen error).
    var adminsLoading by remember(session) {
        mutableStateOf(admins.isEmpty() && !PanelCache.isFresh(adminsCacheKey))
    }
    var rolesLoading by remember(session) {
        mutableStateOf(canReadRoles && roles.isEmpty() && !PanelCache.isFresh(rolesCacheKey))
    }
    var adminsError by remember(session) { mutableStateOf<String?>(null) }
    var rolesError by remember(session) { mutableStateOf<String?>(null) }
    var refreshing by remember(session) { mutableStateOf(false) }
    var detail by remember { mutableStateOf<PanelAdminRole?>(null) }
    var creatingAdmin by remember { mutableStateOf(false) }
    var editingAdmin by remember { mutableStateOf<PanelAdmin?>(null) }
    var creatingRole by remember { mutableStateOf(false) }
    var editingRole by remember { mutableStateOf<PanelAdminRole?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    val canCreateAdmins = AdminAccess.can("admins", "create")
    val canUpdateAdmins = AdminAccess.can("admins", "update")
    val canCreateRoles = AdminAccess.can("admin_roles", "create")
    val canUpdateRoles = AdminAccess.can("admin_roles", "update")

    suspend fun load() {
        refreshing = true
        if (admins.isEmpty()) adminsLoading = true
        if (canReadRoles && roles.isEmpty()) rolesLoading = true
        try {
            coroutineScope {
                val adminsJob = async {
                    runCatching { PanelApi.admins(session) }
                        .onSuccess { admins = it; PanelCache.put(adminsCacheKey, it); adminsError = null }
                        .onFailure { adminsError = ApiErrorMapper.friendly(context, it) }
                    adminsLoading = false
                }
                val rolesJob = if (canReadRoles) async {
                    runCatching { PanelApi.adminRoles(session) }
                        .onSuccess { roles = it.roles; PanelCache.put(rolesCacheKey, it.roles); rolesError = null }
                        .onFailure { rolesError = ApiErrorMapper.friendly(context, it) }
                    rolesLoading = false
                } else null
                adminsJob.await()
                rolesJob?.await()
            }
        } finally {
            adminsLoading = false
            rolesLoading = false
            refreshing = false
        }
    }

    LaunchedEffect(session, canReadRoles) { if (!PanelCache.isFresh(adminsCacheKey) || (canReadRoles && !PanelCache.isFresh(rolesCacheKey))) load() }

    val tabs = buildList {
        add(R.string.ar_tab_admins)
        if (canReadRoles) add(R.string.ar_tab_roles)
    }
    // اگر تبِ نقش‌ها نبود ولی `tab` روی ۱ مانده بود (مجوزها دیر رسیدند)،
    // به تبِ موجود برمی‌گردیم تا صفحهٔ خالی نماند.
    if (tab !in tabs.indices) tab = 0

    // دو تب پیجرند: سوایپ + ضربه، مثلِ بقیهٔ بخش‌های Manage Panel.
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = tab.coerceIn(tabs.indices)
    ) { tabs.size }
    LaunchedEffect(pagerState.settledPage) { tab = pagerState.settledPage }

    // ویرایشگرها صفحه‌های درختیِ همین صفحه‌اند؛ تا بازند ناوبریِ شل قفل است
    // تا سوایپ صفحهٔ زیرِ ویرایشگر را جابه‌جا نکند.
    val editorOpen = creatingAdmin || editingAdmin != null || creatingRole || editingRole != null
    LaunchedEffect(editorOpen) { onModalOpenChange(editorOpen) }
    DisposableEffect(Unit) { onDispose { onModalOpenChange(false) } }

    if (creatingAdmin || editingAdmin != null) {
        AdminEditorPage(
            session = session,
            initial = editingAdmin,
            roles = roles,
            rolesLoading = rolesLoading,
            rolesError = rolesError,
            canReadRoles = canReadRoles,
            onBack = { creatingAdmin = false; editingAdmin = null },
            onSaved = { msg ->
                creatingAdmin = false; editingAdmin = null; notice = msg
                scope.launch { load() }
            },
            onDeleted = { msg ->
                creatingAdmin = false; editingAdmin = null; notice = msg
                scope.launch { load() }
            }
        )
        return
    }
    if (creatingRole || editingRole != null) {
        RoleEditorPage(
            session = session,
            initial = editingRole,
            onBack = { creatingRole = false; editingRole = null },
            onSaved = { msg ->
                creatingRole = false; editingRole = null; notice = msg
                scope.launch { load() }
            },
            onDeleted = { msg ->
                creatingRole = false; editingRole = null; notice = msg
                scope.launch { load() }
            }
        )
        return
    }

    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding())
            .padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = if (embedded) DsSpacing.Mid else DsSpacing.Screen, bottom = DsSpacing.Mid
            ),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        PGPageHeader(
            title = stringResource(R.string.ar_title),
            subtitle = stringResource(R.string.ar_subtitle),
            onBack = onBack
        ) {
            if (refreshing) MrmBusyIndicator(color = theme.accentPrimary, size = 16.dp, strokeWidth = 2.dp)
            InfraIconButton(
                icon = AppIcon.Refresh,
                description = stringResource(R.string.refresh),
                tint = theme.mutedColor,
                onClick = { scope.launch { load() } },
                enabled = !refreshing
            )
        }

        PGTabBar(
            labels = tabs.map { stringResource(it) },
            selectedIndex = pagerState.currentPage.coerceIn(tabs.indices),
            onSelect = { index ->
                scope.launch {
                    if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) {
                        pagerState.scrollToPage(index)
                    } else pagerState.animateScrollToPage(index)
                }
            }
        )

        notice?.let { InfraBanner(text = it, success = true) { notice = null } }

        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = 1,
            key = { it }
        ) { page ->
        when {
            page == 0 -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                if (canCreateAdmins) PGPrimaryButton(
                    text = stringResource(R.string.ar_add_admin),
                    onClick = { creatingAdmin = true },
                    icon = AppIcon.UserAdd,
                    modifier = Modifier.fillMaxWidth()
                )
                // Stale list + failed refresh: one closable banner. No list
                // at all: the error state below is the only surface.
                if (admins.isNotEmpty()) adminsError?.let {
                    InfraBanner(text = it, success = false) { adminsError = null }
                }
                if (adminsLoading && admins.isEmpty()) Box(
                    Modifier.fillMaxWidth().heightIn(min = 160.dp),
                    contentAlignment = Alignment.Center
                ) { MrmBusyIndicator(color = theme.accentPrimary, size = 40.dp, strokeWidth = 2.5.dp) }
                else if (adminsError != null && admins.isEmpty()) MrmErrorState(
                    onRetry = { scope.launch { load() } },
                    message = adminsError
                )
                else if (admins.isEmpty()) MrmEmptyState(
                    title = stringResource(R.string.ar_admins_empty),
                    subtitle = stringResource(R.string.ar_admins_empty_hint),
                    icon = AppIcon.Users
                ) else {
                val intro = rememberListIntro()
                LazyColumn(
                    // نوارِ ناوبریِ پایین: این صفحه تمام‌صفحه است و نوارِ تبِ پایین
                    // ندارد، پس خودِ لیست باید insetِ پایین را کم کند — وگرنه آخرین
                    // ردیف زیرِ پیلِ حرکتِ انگشت می‌ماند (گزارشِ همان بریدگیِ پایین).
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .then(if (embedded) Modifier else Modifier.navigationBarsPadding()),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                    contentPadding = PaddingValues(bottom = DsSpacing.Xl)
                ) {
                    itemsIndexed(admins, key = { _, a -> a.id }) { index, admin ->
                        Box(Modifier.listIntro(intro, index)) {
                            AdminRow(
                                admin = admin,
                                onClick = if (canUpdateAdmins) ({ editingAdmin = admin }) else null
                            )
                        }
                    }
                }
                }
            }

            else -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                if (canCreateRoles) PGPrimaryButton(
                    text = stringResource(R.string.ar_add_role),
                    onClick = { creatingRole = true },
                    icon = AppIcon.Add,
                    modifier = Modifier.fillMaxWidth()
                )
                if (roles.isNotEmpty()) rolesError?.let {
                    InfraBanner(text = it, success = false) { rolesError = null }
                }
                if (rolesLoading && roles.isEmpty()) Box(
                    Modifier.fillMaxWidth().heightIn(min = 160.dp),
                    contentAlignment = Alignment.Center
                ) { MrmBusyIndicator(color = theme.accentPrimary, size = 40.dp, strokeWidth = 2.5.dp) }
                else if (rolesError != null && roles.isEmpty()) MrmErrorState(
                    onRetry = { scope.launch { load() } },
                    message = rolesError
                )
                else if (roles.isEmpty()) MrmEmptyState(
                    title = stringResource(R.string.ar_roles_empty),
                    subtitle = stringResource(R.string.ar_roles_empty_hint),
                    icon = AppIcon.Lock
                ) else {
                val intro = rememberListIntro()
                LazyColumn(
                    // نوارِ ناوبریِ پایین: این صفحه تمام‌صفحه است و نوارِ تبِ پایین
                    // ندارد، پس خودِ لیست باید insetِ پایین را کم کند — وگرنه آخرین
                    // ردیف زیرِ پیلِ حرکتِ انگشت می‌ماند (گزارشِ همان بریدگیِ پایین).
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .then(if (embedded) Modifier else Modifier.navigationBarsPadding()),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                    contentPadding = PaddingValues(bottom = DsSpacing.Xl)
                ) {
                    itemsIndexed(roles, key = { _, r -> r.id }) { index, role ->
                        Box(Modifier.listIntro(intro, index)) {
                            RoleRow(role = role, onClick = { detail = role })
                        }
                    }
                }
                }
            }
        }
        }
    }

    detail?.let { role ->
        RoleDetailsDialog(
            role = role,
            onDismiss = { detail = null },
            onEdit = if (canUpdateRoles && !role.isOwner) ({
                detail = null
                editingRole = role
            }) else null
        )
    }
}

/** یک اپراتور: نام، نقش، وضعیت، تعداد کاربر و مصرف. */
@Composable
private fun AdminRow(admin: PanelAdmin, onClick: (() -> Unit)? = null) {
    val theme = LocalThemeState.current
    val statusText = when {
        admin.isDisabled -> stringResource(R.string.ar_status_disabled)
        admin.isLimited -> stringResource(R.string.ar_status_limited)
        else -> stringResource(R.string.ar_status_active)
    }
    val statusColor = when {
        admin.isDisabled -> DsSemantic.Danger
        admin.isLimited -> DsSemantic.Warning
        else -> DsSemantic.Success
    }
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            RoundedAppIcon(
                icon = AppIcon.User,
                tint = if (admin.isOwner) theme.accentPrimary else theme.mutedColor,
                size = 16.dp
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    admin.username, fontSize = DsFont.Body, fontWeight = FontWeight.Bold,
                    color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (admin.roleName.isNotBlank()) MrmText(
                    admin.roleName, fontSize = DsFont.Small, color = theme.mutedColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (admin.isOwner) PGBadge(stringResource(R.string.ar_owner), color = theme.accentPrimary)
            PGBadge(statusText, color = statusColor)
        }
        // آمارِ اپراتور قبلاً یک خطِ ریزِ خاکستری بود و صفحهٔ تک‌اپراتور خالی
        // به نظر می‌رسید؛ حالا دو بلوکِ آماریِ خوانا + نوارِ پیشرفتِ سقف.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            AdminStat(
                value = admin.totalUsers.toString(),
                label = stringResource(R.string.users),
                modifier = Modifier.weight(1f)
            )
            AdminStat(
                value = formatBytes(admin.usedTraffic),
                label = if (admin.dataLimit != null) {
                    stringResource(R.string.ar_stat_traffic_of, formatBytes(requireNotNull(admin.dataLimit)))
                } else stringResource(R.string.usage),
                modifier = Modifier.weight(1f)
            )
        }
        val limit = admin.dataLimit
        if (limit != null && limit > 0) {
            val fraction = (admin.usedTraffic.toDouble() / limit.toDouble()).coerceIn(0.0, 1.0).toFloat()
            Box(
                Modifier.fillMaxWidth().height(5.dp).clip(DsRadius.Full).background(theme.searchBgColor)
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).height(5.dp).clip(DsRadius.Full)
                        .background(if (fraction >= 0.9f) DsSemantic.Danger else theme.accentPrimary)
                )
            }
        }
    }
}

/** یک بلوکِ آماریِ اپراتور: عددِ درشت + برچسبِ کوچک زیرش. */
@Composable
private fun AdminStat(value: String, label: String, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
        MrmText(
            value, fontSize = DsFont.Headline, fontWeight = FontWeight.ExtraBold,
            color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true
        )
        Text(label, fontSize = DsFont.Small, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** یک نقش: نام، نشانِ مالک، سقفِ کاربران و شمارِ اکشن‌های مجاز. */
@Composable
private fun RoleRow(role: PanelAdminRole, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .clickable { onClick() }
            .heightIn(min = 56.dp)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Box(
            Modifier.size(30.dp).clip(DsRadius.Md).background(theme.accentPrimary.copy(0.14f)),
            contentAlignment = Alignment.Center
        ) { RoundedAppIcon(AppIcon.Lock, tint = theme.accentPrimary, size = 15.dp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                role.name, fontSize = DsFont.Body, fontWeight = FontWeight.Bold,
                color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(stringResource(R.string.ar_role_actions, role.allowedActionCount))
                    role.maxUsers?.let { append(" · "); append(stringResource(R.string.ar_role_max_users, it)) }
                },
                fontSize = DsFont.Small, color = theme.mutedColor, maxLines = 1
            )
        }
        if (role.isOwner) PGBadge(stringResource(R.string.ar_owner), color = theme.accentPrimary)
        RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = 14.dp)
    }
}

/**
 * جدولِ مجوزهای یک نقش — `resource → action`، با نشانِ دامنه.
 *
 * دامنه (`scope`) مهم است: `users.read` با دامنهٔ ۱ یعنی «فقط کاربرانِ خودش»،
 * و همان اکشن با دامنهٔ ۲ یعنی «همه». نادیده‌گرفتنش باعث می‌شد نقشِ محدود
 * با نقشِ مالک یکی به نظر برسد.
 */
@Composable
private fun RoleDetailsDialog(
    role: PanelAdminRole,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    // `context.getString` عمدی است: داخلِ `forEach`/`itemsIndexed` نمی‌شود
    // `stringResource` صدا زد (آن لامبداها @Composable نیستند).
    val context = LocalContext.current
    val resources = remember(role.id) { role.permissions.keys.sortedBy { resourceLabelOrder(it) } }

    AppDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(DsRadius.Xxl)
                .background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(
                role.name, fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold,
                color = theme.inkColor, maxLines = 2
            )
            if (role.isOwner) Text(
                stringResource(R.string.ar_owner_hint),
                fontSize = DsFont.Small, color = theme.mutedColor
            )
            if (resources.isEmpty()) Text(
                stringResource(R.string.ar_role_no_perms),
                fontSize = DsFont.Caption, color = theme.mutedColor
            ) else LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                itemsIndexed(resources, key = { _, r -> r }) { _, resource ->
                    val actions = role.permissions[resource].orEmpty()
                    Column(
                        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
                            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                    ) {
                        Text(
                            resourceLabelText(context, resource),
                            fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor
                        )
                        PGWrapRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalGap = DsSpacing.Xs,
                            verticalGap = DsSpacing.Xs
                        ) {
                            actions.keys.sortedBy { actionLabelOrder(it) }.forEach { action ->
                                val own = actions[action] == PermissionScope.OWN
                                PGBadge(
                                    text = actionLabelText(context, action) +
                                        if (own) " · " + context.getString(R.string.ar_scope_own) else "",
                                    color = if (own) DsSemantic.Warning else theme.accentPrimary
                                )
                            }
                        }
                    }
                }
            }
            if (onEdit != null) PGSecondaryButton(
                text = stringResource(R.string.ar_edit),
                onClick = onEdit,
                icon = AppIcon.Edit,
                modifier = Modifier.fillMaxWidth()
            )
            PGSecondaryButton(
                text = stringResource(R.string.cd_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ── برچسب‌های فارسیِ منابع و اکشن‌ها ─────────────────────────────────────
//
// کلیدهای خامِ API («client_templates»، «read_simple») برای ادمین بی‌معناست و
// ترجمه‌شان هم در replace‌ها نمی‌گنجد؛ پس یک نگاشتِ صریح داریم و هر کلیدِ
// ناشناخته (نسخهٔ تازه‌ترِ پنل) به همان نامِ خام برمی‌گردد — بدونِ کرش.

internal fun resourceLabelRes(resource: String): Int? = when (resource) {
    "users" -> R.string.ar_res_users
    "admins" -> R.string.ar_res_admins
    "nodes" -> R.string.ar_res_nodes
    "groups" -> R.string.ar_res_groups
    "hosts" -> R.string.ar_res_hosts
    "templates" -> R.string.ar_res_templates
    "client_templates" -> R.string.ar_res_client_templates
    "cores" -> R.string.ar_res_cores
    "settings" -> R.string.ar_res_settings
    "system" -> R.string.ar_res_system
    "hwids" -> R.string.ar_res_hwids
    "admin_roles" -> R.string.ar_res_admin_roles
    "api_keys" -> R.string.ar_res_api_keys
    // کلیدِ ناشناخته (پنلِ تازه‌تر) به همان نامِ خام نشان داده می‌شود.
    else -> null
}

internal fun resourceLabelText(context: android.content.Context, resource: String): String =
    resourceLabelRes(resource)?.let { context.getString(it) } ?: resource

internal fun actionLabelText(context: android.content.Context, action: String): String =
    actionLabelRes(action)?.let { context.getString(it) } ?: action

internal fun resourceLabelOrder(resource: String): Int {
    val known = listOf(
        "users", "admins", "admin_roles", "groups", "hosts", "nodes", "cores",
        "templates", "client_templates", "hwids", "api_keys", "settings", "system"
    )
    return known.indexOf(resource).let { if (it < 0) known.size else it }
}

internal fun actionLabelRes(action: String): Int? = when (action) {
    "create" -> R.string.ar_act_create
    "read" -> R.string.ar_act_read
    "read_simple" -> R.string.ar_act_read_simple
    "read_general" -> R.string.ar_act_read_general
    "update" -> R.string.ar_act_update
    "delete" -> R.string.ar_act_delete
    "reset_usage" -> R.string.ar_act_reset_usage
    "revoke_sub" -> R.string.ar_act_revoke_sub
    "set_owner" -> R.string.ar_act_set_owner
    "activate_next_plan" -> R.string.ar_act_activate_next_plan
    "passkeys" -> R.string.ar_act_passkeys
    "reconnect" -> R.string.ar_act_reconnect
    "update_core" -> R.string.ar_act_update_core
    "logs" -> R.string.ar_act_logs
    "stats" -> R.string.ar_act_stats
    else -> null
}

internal fun actionLabelOrder(action: String): Int {
    val known = listOf("create", "read", "read_simple", "read_general", "update", "delete")
    return known.indexOf(action).let { if (it < 0) known.size else it }
}
