package com.mrm.pgmanager.ui.screens
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.components.PGFAB
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.BulkRoleDeleteException
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.PanelAdmin
import com.mrm.pgmanager.data.model.PanelAdminRole
import com.mrm.pgmanager.data.model.PermissionScope
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGProgressBar
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGBadge
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.SelectionBarOverlay
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import com.mrm.pgmanager.utils.Haptics
import com.mrm.pgmanager.utils.formatBytes
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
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
 * جست‌وجو و عملیاتِ گروهی هم از مرحله ۳د اینجاست: ادمین‌ها حذف/فعال/غیرفعال/
 * بازنشانیِ مصرف (اندپوینتِ bulk پنل)، نقش‌ها حذفِ گروهی (پنل bulk ندارد و
 * حذف‌ها تکی پشتِ سرِ هم می‌روند) — هر اکشن با مجوزِ خودش و تأییدِ پیش‌نمایش‌دار.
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
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val sectionMemory = memory.bucket("panel-admins")
    val scope = sectionMemory.scope

    val canReadAdmins = AdminAccess.canFor(session, "admins", "read")
    val canReadRoles = AdminAccess.canFor(session, "admin_roles", "read")
    val accessState = AdminAccess.state
    // Roles-only access lands on the Roles tab, not the forbidden Admins tab.
    var tab by sectionMemory.retain("tab") {
        mutableStateOf(if (!canReadAdmins && canReadRoles) 1 else 0)
    }

    val adminsCacheKey = PanelCache.adminsKey(session)
    val rolesCacheKey = PanelCache.adminRolesKey(session)

    var admins by sectionMemory.retain("admins") { mutableStateOf(PanelCache.get<List<PanelAdmin>>(adminsCacheKey) ?: emptyList()) }
    var roles by sectionMemory.retain("roles") { mutableStateOf(PanelCache.get<List<PanelAdminRole>>(rolesCacheKey) ?: emptyList()) }
    // Per-tab loading/error: one list served from cache must not make the
    // other tab claim "empty" while it loads, and a failure in one tab is
    // that tab's error only (not a banner plus a full-screen error).
    var adminsLoading by sectionMemory.retain("adminsLoading") {
        mutableStateOf(admins.isEmpty() && !PanelCache.isFresh(adminsCacheKey))
    }
    var rolesLoading by sectionMemory.retain("rolesLoading") {
        mutableStateOf(canReadRoles && roles.isEmpty() && !PanelCache.isFresh(rolesCacheKey))
    }
    var adminsError by sectionMemory.retain("adminsError") { mutableStateOf<String?>(null) }
    var rolesError by sectionMemory.retain("rolesError") { mutableStateOf<String?>(null) }
    var rolesTotal by sectionMemory.retain("rolesTotal") { mutableStateOf(0) }
    var adminsTotal by sectionMemory.retain("adminsTotal") { mutableStateOf(0) }
    // Picker roles via read_simple when full read is missing (admin create).
    var simpleRoles by sectionMemory.retain("simpleRoles") { mutableStateOf(emptyList<PanelAdminRole>()) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    // Section state and editor ids survive recreation in session-bound RAM only.
    // They are discarded on account change, never serialized into saved state.
    var detailRoleId by sectionMemory.retain("detailRoleId") { mutableStateOf<Int?>(null) }
    var detailAdminId by sectionMemory.retain("detailAdminId") { mutableStateOf<Int?>(null) }
    var creatingAdmin by sectionMemory.retain("creatingAdmin") { mutableStateOf(false) }
    var editingAdminId by sectionMemory.retain("editingAdminId") { mutableStateOf<Int?>(null) }
    var creatingRole by sectionMemory.retain("creatingRole") { mutableStateOf(false) }
    var editingRoleId by sectionMemory.retain("editingRoleId") { mutableStateOf<Int?>(null) }
    var notice by sectionMemory.retain("notice") { mutableStateOf<String?>(null) }
    var adminQuery by sectionMemory.retain("adminQuery") { mutableStateOf("") }
    var roleQuery by sectionMemory.retain("roleQuery") { mutableStateOf("") }
    var selectedAdminIds by sectionMemory.retain("selectedAdminIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedRoleIds by sectionMemory.retain("selectedRoleIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var bulkAdminConfirm by sectionMemory.retain("bulkAdminConfirm") { mutableStateOf<String?>(null) }
    var bulkRoleConfirm by sectionMemory.retain("bulkRoleConfirm") { mutableStateOf(false) }

    val canCreateAdmins = AdminAccess.canFor(session, "admins", "create")
    val canUpdateAdmins = canReadAdmins && AdminAccess.canFor(session, "admins", "update")
    val canDeleteAdmins = canReadAdmins && AdminAccess.canFor(session, "admins", "delete")
    val canResetAdmins = canReadAdmins && AdminAccess.canFor(session, "admins", "reset_usage")
    // Role writes are owner-only in the panel (require_owner), whatever
    // admin_roles.create/update/delete a role grants.
    val isOwner = AdminAccess.isOwnerFor(session)
    val canCreateRoles = isOwner && canReadRoles
    val canUpdateRoles = isOwner && canReadRoles
    val canDeleteRoles = isOwner && canReadRoles
    val canReadRolesSimple = AdminAccess.canFor(session, "admin_roles", "read_simple")
    val adminBulkAvailable = canDeleteAdmins || canUpdateAdmins || canResetAdmins

    // مالک و حسابِ خودِ کاربر انتخاب‌پذیر نیستند: حذفِ مالک و غیرفعال‌کردنِ
    // خود را پنل رد می‌کند و کلِ عملیاتِ گروهی می‌خوابید.
    fun adminSelectable(admin: PanelAdmin): Boolean =
        adminBulkAvailable && !admin.isOwner && admin.username != AdminAccess.current?.username

    // نقشِ مالک و نقش‌های داخلی (۱ تا ۳) حذف‌پذیر نیستند.
    fun roleSelectable(role: PanelAdminRole): Boolean =
        canDeleteRoles && !role.isOwner && role.id !in 1..3

    val filteredAdmins = admins.filter { admin ->
        adminQuery.isBlank() || admin.username.contains(adminQuery, ignoreCase = true) ||
            admin.roleName.contains(adminQuery, ignoreCase = true)
    }
    val filteredRoles = roles.filter { role ->
        roleQuery.isBlank() || role.name.contains(roleQuery, ignoreCase = true)
    }

    // انتخاب فقط روی ردیف‌های موجود و انتخاب‌پذیر می‌ماند.
    // Prune against the full lists, not the search-filtered ones: searching
    // must not destroy selections outside the current query.
    LaunchedEffect(admins, canUpdateAdmins, canDeleteAdmins, canResetAdmins) {
        selectedAdminIds = selectedAdminIds intersect
            admins.filter { adminSelectable(it) }.map { it.id }.toSet()
    }
    LaunchedEffect(roles, canDeleteRoles) {
        selectedRoleIds = selectedRoleIds intersect
            roles.filter { roleSelectable(it) }.map { it.id }.toSet()
    }

    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    suspend fun load() {
        val request = ++loadRequest
        refreshing = true
        if (admins.isEmpty()) adminsLoading = true
        if (canReadRoles && roles.isEmpty()) rolesLoading = true
        try {
            coroutineScope {
                val adminsJob = async {
                    if (!AdminAccess.canFor(session, "admins", "read")) {
                        admins = emptyList(); PanelCache.invalidate(adminsCacheKey)
                        return@async
                    }
                    runCatching { PanelApi.adminsPage(session) }
                        .onSuccess {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (request == loadRequest && AdminAccess.canFor(session, "admins", "read")) {
                                admins = it.admins; adminsTotal = it.total
                                PanelCache.put(adminsCacheKey, it.admins); adminsError = null
                            }
                        }.onFailure {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            if (request == loadRequest) {
                                val kind = ApiErrorMapper.kindOf(it)
                                if (kind == ApiErrorKind.FORBIDDEN || kind == ApiErrorKind.UNAUTHORIZED) {
                                    admins = emptyList(); adminsTotal = 0
                                    PanelCache.invalidate(adminsCacheKey)
                                }
                                adminsError = ApiErrorMapper.friendly(context, it)
                            }
                        }
                }
                val rolesJob = async {
                    if (!AdminAccess.canFor(session, "admin_roles", "read")) {
                        roles = emptyList(); PanelCache.invalidate(rolesCacheKey)
                        if (AdminAccess.canFor(session, "admin_roles", "read_simple")) {
                            runCatching { PanelApi.adminRolesSimple(session) }
                                .onSuccess { if (request == loadRequest) simpleRoles = it }
                                .onFailure {
                                    if (it is kotlinx.coroutines.CancellationException) throw it
                                    if (request == loadRequest) rolesError = ApiErrorMapper.friendly(context, it)
                                }
                        }
                        return@async
                    }
                    runCatching { PanelApi.adminRoles(session) }
                        .onSuccess {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (request == loadRequest && AdminAccess.canFor(session, "admin_roles", "read")) {
                                roles = it.roles; rolesTotal = it.total
                                PanelCache.put(rolesCacheKey, it.roles); rolesError = null
                            }
                        }.onFailure {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            if (request == loadRequest) {
                                val kind = ApiErrorMapper.kindOf(it)
                                if (kind == ApiErrorKind.FORBIDDEN || kind == ApiErrorKind.UNAUTHORIZED) {
                                    roles = emptyList(); rolesTotal = 0; PanelCache.invalidate(rolesCacheKey)
                                }
                                rolesError = ApiErrorMapper.friendly(context, it)
                            }
                        }
                }
                adminsJob.await(); rolesJob.await()
            }
        } finally {
            if (request == loadRequest) { adminsLoading = false; rolesLoading = false; refreshing = false }
        }
    }

    LaunchedEffect(session, canReadAdmins, canReadRoles, canReadRolesSimple) {
        if (!canReadAdmins) {
            admins = emptyList(); adminsTotal = 0; selectedAdminIds = emptySet(); detailAdminId = null
            adminsError = null; adminsLoading = false; PanelCache.invalidate(adminsCacheKey)
        }
        if (!canReadRoles) {
            roles = emptyList(); rolesTotal = 0; selectedRoleIds = emptySet(); detailRoleId = null
            rolesError = null; rolesLoading = false; PanelCache.invalidate(rolesCacheKey)
        }
        if ((canReadAdmins && !PanelCache.isFresh(adminsCacheKey)) ||
            (canReadRoles && !PanelCache.isFresh(rolesCacheKey)) ||
            (!canReadRoles && canReadRolesSimple && simpleRoles.isEmpty())) load()
    }

    val editingAdmin = admins.firstOrNull { it.id == editingAdminId }
    val editingRole = roles.firstOrNull { it.id == editingRoleId }
    // Editor snapshots: if read permission is revoked mid-edit the list is
    // cleared, but the editor stays mounted (like API keys) with its draft;
    // saving then surfaces the forbidden error instead of the editor
    // vanishing and resurrecting when permission returns.
    var editingAdminSnapshot by sectionMemory.retain("editingAdminSnapshot") { mutableStateOf<PanelAdmin?>(null) }
    var editingRoleSnapshot by sectionMemory.retain("editingRoleSnapshot") { mutableStateOf<PanelAdminRole?>(null) }
    LaunchedEffect(editingAdmin) { if (editingAdmin != null) editingAdminSnapshot = editingAdmin }
    LaunchedEffect(editingRole) { if (editingRole != null) editingRoleSnapshot = editingRole }
    val editorAdmin = editingAdmin ?: editingAdminSnapshot?.takeIf { it.id == editingAdminId }
    val editorRole = editingRole ?: editingRoleSnapshot?.takeIf { it.id == editingRoleId }
    // شناسهٔ ویرایشِ کهنه فقط وقتی پاک می‌شود که بارگذاریِ موفق نبودنش را ثابت
    // کند (نه هنگامِ قطعِ مجوز/خطا)؛ پیش‌نویسش هم همان‌جا دور ریخته می‌شود.
    LaunchedEffect(admins, adminsLoading, canReadAdmins, adminsError) {
        if (editingAdminId != null && canReadAdmins && !adminsLoading && adminsError == null && editingAdmin == null) {
            memory.forget("panel-admin-editor:$editingAdminId")
            editingAdminId = null; editingAdminSnapshot = null
        }
    }
    LaunchedEffect(roles, rolesLoading, canReadRoles, rolesError) {
        if (editingRoleId != null && canReadRoles && !rolesLoading && rolesError == null && editingRole == null) {
            memory.forget("panel-role-editor:$editingRoleId")
            editingRoleId = null; editingRoleSnapshot = null
        }
    }

    fun runAdminBulk(action: String) {
        val allowed = when (action) {
            "delete" -> canDeleteAdmins
            "reset" -> canResetAdmins
            else -> canUpdateAdmins
        }
        if (bulkBusy || !allowed || selectedAdminIds.isEmpty()) return
        val ids = selectedAdminIds.toList()
        bulkBusy = true
        scope.launch {
            val stillAllowed = AdminAccess.canFor(session, "admins", "read") && when (action) {
                "delete" -> AdminAccess.canFor(session, "admins", "delete")
                "reset" -> AdminAccess.canFor(session, "admins", "reset_usage")
                else -> AdminAccess.canFor(session, "admins", "update")
            }
            if (!stillAllowed) {
                adminsError = context.getString(R.string.err_forbidden_panel)
                bulkBusy = false
                return@launch
            }
            runCatching { PanelApi.bulkAdmins(session, action, ids) }
                .onSuccess { count ->
                    selectedAdminIds = selectedAdminIds - ids.toSet()
                    notice = context.getString(
                        when (action) {
                            "delete" -> R.string.ar_bulk_admins_deleted
                            "enable" -> R.string.ar_bulk_admins_enabled
                            "disable" -> R.string.ar_bulk_admins_disabled
                            else -> R.string.ar_bulk_admins_reset
                        },
                        count
                    )
                    load()
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    // Refresh first, then restore the error: a successful
                    // reload clears adminsError and must not erase it.
                    val message = ApiErrorMapper.friendly(context, it)
                    load()
                    adminsError = message
                }
            bulkBusy = false
        }
    }

    fun runRoleBulkDelete() {
        if (bulkBusy || !canDeleteRoles || selectedRoleIds.isEmpty()) return
        val ids = selectedRoleIds.toList()
        bulkBusy = true
        scope.launch {
            if (!AdminAccess.canFor(session, "admin_roles", "read") ||
                !AdminAccess.isOwnerFor(session)) {
                rolesError = context.getString(R.string.err_forbidden_panel)
                bulkBusy = false
                return@launch
            }
            runCatching { PanelApi.bulkDeleteAdminRoles(session, ids) }
                .onSuccess { count ->
                    selectedRoleIds = selectedRoleIds - ids.toSet()
                    notice = context.getString(R.string.ar_bulk_roles_deleted, count)
                    load()
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    // حذفِ جزئی ممکن است رخ داده باشد؛ فهرست تازه می‌شود تا
                    // ردیفِ حذف‌شده نماند و انتخابِ کهنه پاک شود. پیام (با
                    // شمارِ جزئی) بعد از بازخوانی برگردانده می‌شود تا پاک نشود.
                    val message = if (it is BulkRoleDeleteException && it.deleted > 0) {
                        context.getString(
                            R.string.ar_bulk_roles_partial_fmt, it.deleted, it.total,
                            ApiErrorMapper.friendly(context, it.cause ?: it)
                        )
                    } else ApiErrorMapper.friendly(context, it)
                    load()
                    rolesError = message
                }
            bulkBusy = false
        }
    }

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
    val editorOpen = creatingAdmin || editorAdmin != null || creatingRole || editorRole != null
    val navigateToTab = com.mrm.pgmanager.ui.components.rememberTabPagerNavigation(pagerState, !editorOpen)
    LaunchedEffect(editorOpen) { onModalOpenChange(editorOpen) }
    DisposableEffect(Unit) { onDispose { onModalOpenChange(false) } }

    if (creatingAdmin || editorAdmin != null) {
        AdminEditorPage(
            session = session,
            initial = editorAdmin,
            roles = if (canReadRoles) roles else simpleRoles,
            rolesLoading = rolesLoading,
            rolesError = rolesError,
            canReadRoles = canReadRoles || canReadRolesSimple,
            onBack = { creatingAdmin = false; editingAdminId = null; editingAdminSnapshot = null },
            onSaved = { msg ->
                creatingAdmin = false; editingAdminId = null; editingAdminSnapshot = null; notice = msg
                scope.launch { load() }
            },
            onDeleted = { msg ->
                creatingAdmin = false; editingAdminId = null; editingAdminSnapshot = null; notice = msg
                scope.launch { load() }
            }
        )
    }
    if (creatingRole || editorRole != null) {
        RoleEditorPage(
            session = session,
            initial = editorRole,
            onBack = { creatingRole = false; editingRoleId = null; editingRoleSnapshot = null },
            onSaved = { msg ->
                creatingRole = false; editingRoleId = null; editingRoleSnapshot = null; notice = msg
                scope.launch { load() }
            },
            onDeleted = { msg ->
                creatingRole = false; editingRoleId = null; editingRoleSnapshot = null; notice = msg
                scope.launch { load() }
            }
        )
    }

    RegisterSectionRefresh(
        refreshing = refreshing,
        onRefresh = if (canReadAdmins || canReadRoles) ({ scope.launch { load() } }) else null
    )
    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    Column(Modifier.fillMaxSize().background(theme.backgroundColor)
        .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())) {
        if (!embedded) PGPageHeader(
            title = stringResource(R.string.ar_title), subtitle = stringResource(R.string.ar_subtitle), onBack = onBack,
            compact = true, modifier = Modifier.padding(horizontal = DsSpacing.Screen))
        PGTabBar(labels = tabs.map { stringResource(it) }, selectedIndex = pagerState.currentPage.coerceIn(tabs.indices),
            onSelect = { navigateToTab(it) }, compact = true, singleRow = true,
            pagerFraction = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
            modifier = Modifier.padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Mid))
        androidx.compose.foundation.pager.HorizontalPager(state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f), beyondViewportPageCount = 1,
            userScrollEnabled = false, key = { it }) { page ->
            Box(Modifier.fillMaxSize()) {
                if (page == 0) {
                    val intro = if (filteredAdmins.isNotEmpty()) rememberListIntro() else null
                    InfraScrollableContent(listTag = "panel_admins_list", refreshing = refreshing,
                        onRefresh = { scope.launch { load() } }, header = {
                            Column(Modifier.fillMaxWidth()) {
                                AnimatedInfraBanner(text = notice, success = true, bottomSpacing = DsSpacing.Mid) { notice = null }
                                // The list is complete-or-error now; this
                                // only fires if a stale cache predates the
                                // panel total, so incompleteness is named
                                // with real numbers, never silent.
                                AnimatedInfraBanner(
                                    text = if (canReadAdmins && adminsTotal > admins.size)
                                        stringResource(R.string.ar_admins_cap_fmt, admins.size, adminsTotal) else null,
                                    success = false, bottomSpacing = DsSpacing.Mid
                                )
                                if ((canReadAdmins && admins.isNotEmpty()) || canCreateAdmins) {
                                    InfraSearchRow(
                                        query = adminQuery, onQueryChange = { adminQuery = it },
                                        placeholder = stringResource(R.string.search_cd),
                                        showSearch = canReadAdmins && admins.isNotEmpty(),
                                        onAdd = if (canCreateAdmins) ({ creatingAdmin = true }) else null,
                                        addLabel = stringResource(R.string.ar_add_admin)
                                    )
                                }
                                AnimatedInfraBanner(
                                    text = if ((canReadAdmins && admins.isNotEmpty()) || canCreateAdmins)
                                        adminsError else null,
                                    success = false, topSpacing = DsSpacing.Mid
                                ) { adminsError = null }
                            }
                        }) {
                        when {
                            accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
                                accessState == com.mrm.pgmanager.data.AdminAccessState.Loading ->
                                item("access_loading") { InfraSkeletonRows(modifier = dsStateItem()) }
                            !canReadAdmins -> item("permission") {
                                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.err_forbidden_panel),
                                    subtitle = stringResource(R.string.common_forbidden_hint), icon = AppIcon.Lock) {
                                    if (canCreateAdmins) PGPrimaryButton(stringResource(R.string.ar_add_admin),
                                        onClick = { creatingAdmin = true }, icon = AppIcon.Add)
                                }
                            }
                            adminsLoading && admins.isEmpty() -> item("loading") { InfraSkeletonRows(modifier = dsStateItem()) }
                            adminsError != null && admins.isEmpty() -> item("error") {
                                MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { load() } }, message = adminsError)
                            }
                            admins.isEmpty() -> item("empty") {
                                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.ar_admins_empty),
                                    subtitle = stringResource(R.string.ar_admins_empty_hint), icon = AppIcon.Users) {
                                    if (canCreateAdmins) PGPrimaryButton(stringResource(R.string.ar_add_admin),
                                        onClick = { creatingAdmin = true }, icon = AppIcon.Add)
                                }
                            }
                            filteredAdmins.isEmpty() -> item("no_results") {
                                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results),
                                    subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                                    PGTextButton(stringResource(R.string.clear_search), onClick = { adminQuery = "" })
                                }
                            }
                            else -> itemsIndexed(filteredAdmins, key = { _, a -> a.id }) { index, admin ->
                        Box(dsAnimateItem().listIntro(requireNotNull(intro), index)) {
                            AdminRow(
                                admin = admin,
                                selected = if (adminSelectable(admin)) admin.id in selectedAdminIds else null,
                                onToggleSelected = {
                                    selectedAdminIds = if (admin.id in selectedAdminIds) {
                                        selectedAdminIds - admin.id
                                    } else selectedAdminIds + admin.id
                                },
                                selectionEnabled = !bulkBusy,
                                // بدونِ مجوزِ ویرایش، ضربه مرده نیست: جزئیاتِ فقط‌خواندنی باز می‌شود.
                                onClick = {
                                    if (canUpdateAdmins && !bulkBusy) editingAdminId = admin.id
                                    else detailAdminId = admin.id
                                }
                            )
                        }
                    }
                        }
                    }
                    SelectionBarOverlay(visible = selectedAdminIds.isNotEmpty()) {
                InfraBulkBar(
                    count = selectedAdminIds.size,
                    busy = bulkBusy,
                    allSelected = filteredAdmins.filter { adminSelectable(it) }
                        .let { it.isNotEmpty() && it.all { a -> a.id in selectedAdminIds } },
                    onSelectAllToggle = {
                        val selectable = filteredAdmins.filter { adminSelectable(it) }.map { it.id }.toSet()
                        selectedAdminIds =
                            if (selectable.isNotEmpty() && selectable.all { it in selectedAdminIds }) {
                                selectedAdminIds - selectable
                            } else selectedAdminIds + selectable
                    },
                    onClose = { selectedAdminIds = emptySet() },
                    actions = buildList {
                        if (canUpdateAdmins) add(
                            InfraBulkAction(
                                stringResource(R.string.cc_enable), AppIcon.Check,
                                stringResource(R.string.cc_enable)
                            ) { bulkAdminConfirm = "enable" }
                        )
                        if (canUpdateAdmins) add(
                            InfraBulkAction(
                                stringResource(R.string.cc_disable), AppIcon.Pause,
                                stringResource(R.string.cc_disable)
                            ) { bulkAdminConfirm = "disable" }
                        )
                        if (canResetAdmins) add(
                            InfraBulkAction(
                                stringResource(R.string.cc_reset_data), AppIcon.Reset,
                                stringResource(R.string.cc_reset_data)
                            ) { bulkAdminConfirm = "reset" }
                        )
                        if (canDeleteAdmins) add(
                            InfraBulkAction(
                                stringResource(R.string.cc_delete), AppIcon.Delete,
                                stringResource(R.string.cc_delete), danger = true
                            ) { bulkAdminConfirm = "delete" }
                        )
                    },
                    modifier = Modifier
                )
            }
                } else {
                    val intro = if (filteredRoles.isNotEmpty()) rememberListIntro() else null
                    InfraScrollableContent(listTag = "panel_roles_list", refreshing = refreshing,
                        onRefresh = { scope.launch { load() } }, header = {
                            Column(Modifier.fillMaxWidth()) {
                                AnimatedInfraBanner(text = notice, success = true, bottomSpacing = DsSpacing.Mid) { notice = null }
                                AnimatedInfraBanner(
                                    text = if (canReadRoles && rolesTotal > roles.size)
                                        stringResource(R.string.ar_list_truncated_fmt, roles.size, rolesTotal)
                                        else null,
                                    success = false, bottomSpacing = DsSpacing.Mid
                                )
                                if (roles.isNotEmpty()) {
                                    InfraSearchRow(
                                        query = roleQuery, onQueryChange = { roleQuery = it },
                                        placeholder = stringResource(R.string.search_cd),
                                        onAdd = if (canCreateRoles) ({ creatingRole = true }) else null,
                                        addLabel = stringResource(R.string.ar_add_role)
                                    )
                                }
                                AnimatedInfraBanner(
                                    text = if (roles.isNotEmpty()) rolesError else null,
                                    success = false, topSpacing = DsSpacing.Mid
                                ) { rolesError = null }
                            }
                        }) {
                        when {
                            rolesLoading && roles.isEmpty() -> item("loading") { InfraSkeletonRows(modifier = dsStateItem()) }
                            rolesError != null && roles.isEmpty() -> item("error") {
                                MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { load() } }, message = rolesError)
                            }
                            roles.isEmpty() -> item("empty") {
                                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.ar_roles_empty),
                                    subtitle = stringResource(R.string.ar_roles_empty_hint), icon = AppIcon.Lock) {
                                    if (canCreateRoles) PGPrimaryButton(stringResource(R.string.ar_add_role),
                                        onClick = { creatingRole = true }, icon = AppIcon.Add)
                                }
                            }
                            filteredRoles.isEmpty() -> item("no_results") {
                                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results),
                                    subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                                    PGTextButton(stringResource(R.string.clear_search), onClick = { roleQuery = "" })
                                }
                            }
                            else -> itemsIndexed(filteredRoles, key = { _, r -> r.id }) { index, role ->
                        Box(dsAnimateItem().listIntro(requireNotNull(intro), index)) {
                            RoleRow(
                                role = role,
                                selected = if (roleSelectable(role)) role.id in selectedRoleIds else null,
                                onToggleSelected = {
                                    selectedRoleIds = if (role.id in selectedRoleIds) {
                                        selectedRoleIds - role.id
                                    } else selectedRoleIds + role.id
                                },
                                selectionEnabled = !bulkBusy,
                                onClick = { detailRoleId = role.id }
                            )
                        }
                    }
                        }
                    }
                    SelectionBarOverlay(visible = selectedRoleIds.isNotEmpty()) {
                InfraBulkBar(
                    count = selectedRoleIds.size,
                    busy = bulkBusy,
                    allSelected = filteredRoles.filter { roleSelectable(it) }
                        .let { it.isNotEmpty() && it.all { r -> r.id in selectedRoleIds } },
                    onSelectAllToggle = {
                        val selectable = filteredRoles.filter { roleSelectable(it) }.map { it.id }.toSet()
                        selectedRoleIds =
                            if (selectable.isNotEmpty() && selectable.all { it in selectedRoleIds }) {
                                selectedRoleIds - selectable
                            } else selectedRoleIds + selectable
                    },
                    onClose = { selectedRoleIds = emptySet() },
                    actions = listOf(
                        InfraBulkAction(
                            stringResource(R.string.cc_delete), AppIcon.Delete,
                            stringResource(R.string.cc_delete), danger = true
                        ) { bulkRoleConfirm = true }
                    ),
                    modifier = Modifier
                )
            }
                }
            }
        }
    }

    admins.firstOrNull { it.id == detailAdminId }?.let { admin ->
        AdminDetailsDialog(admin = admin, onDismiss = { detailAdminId = null })
    }

    roles.firstOrNull { it.id == detailRoleId }?.let { role ->
        RoleDetailsDialog(
            role = role,
            onDismiss = { detailRoleId = null },
            onEdit = if (canUpdateRoles && !role.isOwner) ({
                detailRoleId = null
                editingRoleId = role.id
            }) else null
        )
    }

    bulkAdminConfirm?.let { action ->
        val names = admins.filter { it.id in selectedAdminIds }.map { it.username }
        ConfirmActionDialog(
            title = stringResource(
                when (action) {
                    "delete" -> R.string.ar_bulk_delete_admins_title
                    "enable" -> R.string.ar_bulk_enable_admins_title
                    "disable" -> R.string.ar_bulk_disable_admins_title
                    else -> R.string.ar_bulk_reset_admins_title
                }
            ),
            message = stringResource(
                when (action) {
                    "delete" -> R.string.ar_bulk_delete_admins_msg
                    "enable" -> R.string.ar_bulk_enable_admins_msg
                    "disable" -> R.string.ar_bulk_disable_admins_msg
                    else -> R.string.ar_bulk_reset_admins_msg
                },
                names.size
            ) + infraBulkPreview(names),
            confirmLabel = stringResource(
                when (action) {
                    "delete" -> R.string.cc_delete
                    "enable" -> R.string.cc_enable
                    "disable" -> R.string.cc_disable
                    else -> R.string.cc_reset_data
                }
            ),
            danger = action == "delete",
            onDismiss = { bulkAdminConfirm = null },
            onConfirm = {
                bulkAdminConfirm = null
                runAdminBulk(action)
            }
        )
    }

    if (bulkRoleConfirm) {
        val names = roles.filter { it.id in selectedRoleIds }.map { it.name }
        ConfirmActionDialog(
            title = stringResource(R.string.ar_bulk_delete_roles_title),
            message = stringResource(R.string.ar_bulk_delete_roles_msg, names.size) +
                infraBulkPreview(names),
            confirmLabel = stringResource(R.string.cc_delete),
            danger = true,
            onDismiss = { bulkRoleConfirm = false },
            onConfirm = {
                bulkRoleConfirm = false
                runRoleBulkDelete()
            }
        )
    }
}

/** یک اپراتور: کاشیِ آیکون، نام، نقش، وضعیت، تعداد کاربر و مصرف — همان آناتومیِ ردیفِ نقش. */
@Composable
private fun AdminRow(
    admin: PanelAdmin,
    selected: Boolean? = null,
    onToggleSelected: () -> Unit = {},
    selectionEnabled: Boolean = true,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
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
            .pressScale()
            .clickable(role = Role.Button) { Haptics.tick(context); onClick() }
            .padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            if (selected != null) CheckboxIcon(selected = selected, onToggle = onToggleSelected, enabled = selectionEnabled, itemName = admin.username)
            Box(
                Modifier.size(DsComponent.TileMd).clip(DsRadius.Md)
                    .background(theme.accentPrimary.copy(0.14f)),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(
                    icon = AppIcon.User,
                    tint = if (admin.isOwner) theme.accentIconColor else theme.mutedColor,
                    size = DsComponent.IconSm
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                Text(
                    admin.username, fontSize = DsFont.Base, fontWeight = FontWeight.Bold,
                    color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (admin.roleName.isNotBlank()) MrmText(
                    admin.roleName, fontSize = DsFont.BodyLg, color = theme.mutedColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (admin.isOwner) PGBadge(stringResource(R.string.ar_owner), color = theme.accentPrimary)
            PGBadge(statusText, color = statusColor)
            RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = DsComponent.IconXs)
        }
        // آمارِ اپراتور قبلاً یک خطِ ریزِ خاکستری بود و صفحهٔ تک‌اپراتور خالی
        // به نظر می‌رسید؛ حالا دو بلوکِ آماریِ خوانا + نوارِ پیشرفتِ سقف.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            AdminStat(
                value = com.mrm.pgmanager.utils.localizedCount(
                    admin.totalUsers, com.mrm.pgmanager.utils.rememberIsFa()
                ),
                label = stringResource(R.string.ar_total_users),
                modifier = Modifier.weight(1f)
            )
            AdminStat(
                value = formatBytes(admin.usedTraffic),
                label = if (admin.dataLimit != null) {
                    stringResource(R.string.ar_stat_traffic_of, com.mrm.pgmanager.utils.formatBytesIsolated(requireNotNull(admin.dataLimit)))
                } else stringResource(R.string.usage),
                modifier = Modifier.weight(1f)
            )
        }
        val limit = admin.dataLimit
        if (limit != null && limit > 0) {
            val progress = userTrafficProgress(admin.usedTraffic, limit)
            PGProgressBar(
                progress = progress.fraction,
                modifier = Modifier.fillMaxWidth(),
                height = DsComponent.ProgressBarHeight,
                fill = progress.band.colorOn(theme.cardSurfaceColor),
                introKey = "admin:${admin.id}:${admin.username}",
                introFill = if (progress.band == UsageBand.GREEN) null
                    else UsageBand.GREEN.colorOn(theme.cardSurfaceColor)
            )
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
        Text(label, fontSize = DsFont.Body, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** جزئیاتِ فقط‌خواندنیِ اپراتور — برای وقتی مجوزِ ویرایش نیست و ضربه نباید مرده باشد. */
@Composable
private fun AdminDetailsDialog(admin: PanelAdmin, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    val statusText = when {
        admin.isDisabled -> stringResource(R.string.ar_status_disabled)
        admin.isLimited -> stringResource(R.string.ar_status_limited)
        else -> stringResource(R.string.ar_status_active)
    }
    AppDialog(onDismissRequest = onDismiss, paneTitle = admin.username) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(DsRadius.Xxl)
                .background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(
                admin.username, fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold,
                color = theme.inkColor, maxLines = 2
            )
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                if (admin.roleName.isNotBlank()) {
                    SettingsInfoRow(stringResource(R.string.ar_admin_role), admin.roleName)
                }
                SettingsInfoRow(stringResource(R.string.ar_admin_status), statusText)
                SettingsInfoRow(stringResource(R.string.ar_total_users), admin.totalUsers.toString())
                SettingsInfoRow(stringResource(R.string.usage), formatBytes(admin.usedTraffic))
                SettingsInfoRow(
                    stringResource(R.string.ar_admin_data_limit),
                    admin.dataLimit?.let { formatBytes(it) } ?: stringResource(R.string.unlimited)
                )
                admin.telegramId?.let {
                    SettingsInfoRow(stringResource(R.string.ar_admin_telegram_id), it.toString())
                }
                if (admin.profileTitle.isNotBlank()) {
                    SettingsInfoRow(stringResource(R.string.ar_admin_profile_title), admin.profileTitle)
                }
                if (admin.supportUrl.isNotBlank()) {
                    SettingsInfoRow(stringResource(R.string.ar_admin_support_url), admin.supportUrl)
                }
                if (admin.subDomain.isNotBlank()) {
                    SettingsInfoRow(stringResource(R.string.ar_admin_sub_domain), admin.subDomain)
                }
                if (admin.note.isNotBlank()) {
                    SettingsInfoRow(stringResource(R.string.ar_admin_note), admin.note)
                }
            }
            PGSecondaryButton(
                text = stringResource(R.string.cd_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** یک نقش: کاشیِ آیکون، نام، نشانِ مالک، سقفِ کاربران و شمارِ اکشن‌های مجاز. */
@Composable
private fun RoleRow(
    role: PanelAdminRole,
    selected: Boolean? = null,
    onToggleSelected: () -> Unit = {},
    selectionEnabled: Boolean = true,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .pressScale()
            .clickable(role = Role.Button) { Haptics.tick(context); onClick() }
            .heightIn(min = DsComponent.MinTouchTarget)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        if (selected != null) CheckboxIcon(selected = selected, onToggle = onToggleSelected, enabled = selectionEnabled, itemName = role.name)
        Box(
            Modifier.size(DsComponent.TileMd).clip(DsRadius.Md).background(theme.accentPrimary.copy(0.14f)),
            contentAlignment = Alignment.Center
        ) { RoundedAppIcon(AppIcon.Lock, tint = theme.accentIconColor, size = DsComponent.IconSm) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
            Text(
                role.name, fontSize = DsFont.Base, fontWeight = FontWeight.Bold,
                color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(stringResource(R.string.ar_role_actions, role.allowedActionCount))
                    role.maxUsers?.let { append(" · "); append(stringResource(R.string.ar_role_max_users, it)) }
                },
                fontSize = DsFont.Body, color = theme.mutedColor, maxLines = 1
            )
        }
        if (role.isOwner) PGBadge(stringResource(R.string.ar_owner), color = theme.accentPrimary)
        RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = DsComponent.IconXs)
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
    val resources = remember(role) { role.permissions.keys.sortedBy { resourceLabelOrder(it) } }

    AppDialog(onDismissRequest = onDismiss, paneTitle = role.name) {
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
                fontSize = DsFont.Body, color = theme.mutedColor
            )
            if (resources.isEmpty()) Text(
                stringResource(R.string.ar_role_no_perms),
                fontSize = DsFont.Caption, color = theme.mutedColor
            ) else LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                contentPadding = PaddingValues(vertical = DsSpacing.Xxs)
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
                                    text = actionLabelText(context, resource, action) +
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

/** برچسبِ اختصاصیِ پنل برای (منبع، اکشن)؛ نبودنش یعنی برچسبِ عمومیِ همان اکشن. */
internal fun actionLabelText(context: android.content.Context, resource: String, action: String): String {
    val specific = when (resource to action) {
        "users" to "reset_usage" -> R.string.ar_act_users_reset_usage
        "users" to "set_owner" -> R.string.ar_act_users_set_owner
        "admins" to "reset_usage" -> R.string.ar_act_admins_reset_usage
        "nodes" to "logs" -> R.string.ar_act_nodes_logs
        "nodes" to "reconnect" -> R.string.ar_act_nodes_reconnect
        "nodes" to "stats" -> R.string.ar_act_nodes_stats
        "nodes" to "update_core" -> R.string.ar_act_nodes_update_core
        "settings" to "read" -> R.string.ar_act_settings_read
        "settings" to "read_general" -> R.string.ar_act_settings_read_general
        "settings" to "update" -> R.string.ar_act_settings_update
        "system" to "read" -> R.string.ar_act_system_read
        "system" to "update" -> R.string.ar_act_system_update
        "hwids" to "read" -> R.string.ar_act_hwids_read
        "hwids" to "update" -> R.string.ar_act_hwids_update
        else -> null
    }
    return specific?.let { context.getString(it) } ?: actionLabelText(context, action)
}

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
