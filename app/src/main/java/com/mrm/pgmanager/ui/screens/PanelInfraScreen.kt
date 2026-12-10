package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import com.mrm.pgmanager.data.api.PanelApi
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.LocalEmbeddedInShell
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.LocalPageActive
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import com.mrm.pgmanager.ui.theme.LocalThemeState

/** Server infrastructure, including node management and read-only network inventories.
 * The page header and the section tab bar stay fixed; the sections themselves
 * are pager pages, so they switch by swipe as well as by tapping a tab —
 * the same pattern as app Settings. [onBack] is null inside the Manage
 * Panel shell (no back chevron; the shell is the context).
 */
@Composable
fun PanelInfraScreen(
    session: Session,
    onBack: (() -> Unit)?,
    initialTabId: String = "nodes",
    onModalOpenChange: (Boolean) -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val embedded = LocalEmbeddedInShell.current
    val shellPageActive = LocalPageActive.current
    // ویرایشگرِ کور در ریشهٔ این صفحه رندر می‌شود (نه داخلِ تبِ کورها و نه
    // پنجرهٔ دیالوگ) تا تمام‌صفحه و داخلِ قابِ واقعیِ نمایش باشد؛ مدلِ
    // ویرایشگر همان نمونهٔ activity-scoped ای است که CoresSection بازش می‌کند.
    val editorModel: CoreEditorViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val editor = editorModel.state
    val editorSnapshot by editor.snapshot.collectAsState()
    val nodeModel: NodeEditorViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val nodeSnapshot by nodeModel.state.snapshot.collectAsState()
    val hostModel: HostEditorViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val hostSnapshot by hostModel.state.snapshot.collectAsState()
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val templateMemory = memory.bucket("panel-client-templates")
    val templateTarget by templateMemory.retain("editing") { mutableStateOf<com.mrm.pgmanager.data.model.ClientTemplate?>(null) }
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canReadCores = com.mrm.pgmanager.data.AdminAccess.can("cores", "read")
    val canCreateCore = canReadCores && com.mrm.pgmanager.data.AdminAccess.can("cores", "create")
    val canUpdateCore = canReadCores && com.mrm.pgmanager.data.AdminAccess.can("cores", "update")
    // ایندکسِ تب با rememberSaveable نگه داشته می‌شود تا با چرخشِ صفحه یا
    // بازسازیِ activity (تغییرِ زبان) کاربر به تبِ اول برنگردد؛ پیجر از همان
    // ایندکس شروع می‌کند و صفحهٔ تثبیت‌شده را در آن می‌نویسد.
    var selectedTabId by rememberSaveable(initialTabId) { mutableStateOf(initialTabId) }
    // پرش از جزئیاتِ یک اینباند به ویرایشگرِ کورش: تبِ کورها باز می‌شود و
    // CoresSection به‌محضِ آماده‌شدنِ فهرست، ویرایشگرِ همان کور را باز می‌کند.
    var pendingCoreEditId by remember { mutableStateOf<Int?>(null) }
    var coreScanOpen by remember { mutableStateOf(false) }
    // ترتیبِ تب‌ها عینِ پنلِ وب است: Nodes ← Core Configs ← WireGuard؛
    // دو تبِ اضافهٔ اپ (Hosts و Client Templates) بعد از آن‌ها. تبِ Inbounds
    // حذف شد (۲۰۲۶-۱۱-۳۰، دستورِ کاربر): اینباندها داخلِ خودِ ویرایشگرِ کورن،
    // عینِ پنل.
    val tabs = buildList {
        if (com.mrm.pgmanager.data.AdminAccess.can("nodes", "read")) add("nodes" to R.string.infra_tab_nodes)
        if (canReadCores) {
            add("cores" to R.string.infra_tab_cores)
            add("wireguard" to R.string.infra_tab_wireguard)
        }
        if (com.mrm.pgmanager.data.AdminAccess.can("hosts", "read")) add("hosts" to R.string.infra_tab_hosts)
        if (com.mrm.pgmanager.data.AdminAccess.can("client_templates", "read")) add("templates" to R.string.infra_tab_templates)
    }
    val tabIds = tabs.map { it.first }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = tabIds.indexOf(selectedTabId).coerceAtLeast(0)
    ) { tabs.size }
    LaunchedEffect(tabIds) {
        if (tabIds.isNotEmpty()) {
            val destination = tabIds.indexOf(selectedTabId).coerceAtLeast(0)
            pagerState.scrollToPage(destination)
            selectedTabId = tabIds[destination]
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        tabIds.getOrNull(pagerState.settledPage)?.let { selectedTabId = it }
    }
    LaunchedEffect(pendingCoreEditId, tabIds) {
        val destination = tabIds.indexOf("cores")
        if (pendingCoreEditId != null && destination >= 0 && pagerState.currentPage != destination) {
            if (MotionPrefs.reduceMotion) pagerState.scrollToPage(destination)
            else pagerState.animateScrollToPage(destination)
        }
    }
    // ویرایشگرِ درختیِ کور روی صفحه‌هاست: تا باز است، سوایپ نباید صفحهٔ زیرش
    // را جابه‌جا کند (نه پیجرِ تب‌ها، نه پیجرِ ورودی‌های شل).
    val coreEditorOpen = editorSnapshot.active?.takeIf { it.session == session }
        ?.takeIf { if (it.initial.id == 0) canCreateCore else canUpdateCore } != null
    // Node create mounts without nodes.read (create-only admins), so its
    // lock must not require read. The template editor stays mounted on
    // permission loss, so its lock stays while it is mounted.
    val editorOpen = coreEditorOpen || nodeSnapshot.active?.let {
        it.session == session && if (it.nodeId == null) {
            com.mrm.pgmanager.data.AdminAccess.can("nodes", "create")
        } else {
            com.mrm.pgmanager.data.AdminAccess.can("nodes", "read") &&
                com.mrm.pgmanager.data.AdminAccess.can("nodes", "update")
        }
    } == true || hostSnapshot.active?.let {
        it.session == session && com.mrm.pgmanager.data.AdminAccess.can("hosts", "read") &&
            com.mrm.pgmanager.data.AdminAccess.can("hosts", if (it.initial.id == 0) "create" else "update")
    } == true || templateTarget != null
    val navigateToTab = com.mrm.pgmanager.ui.components.rememberTabPagerNavigation(pagerState, !editorOpen)
    LaunchedEffect(editorOpen) { onModalOpenChange(editorOpen) }
    DisposableEffect(Unit) { onDispose { onModalOpenChange(false) } }

    // Consume system-bar insets once around the fixed header and section viewport.
    // Inside the shell the shell already applied them.
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
    ) {
        if (!embedded) Box(
            Modifier.fillMaxWidth().padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = if (embedded) DsSpacing.Mid else DsSpacing.Md
            )
        ) {
            PGPageHeader(
                title = stringResource(R.string.infra_title),
                subtitle = stringResource(R.string.infra_subtitle),
                onBack = onBack,
                modifier = Modifier.testTag("infra_page_header"),
                compact = true
            )
        }
        if (tabs.isEmpty()) {
            // No readable section: never a blank page. While permissions are
            // unknown the access skeleton stands in; once resolved with no
            // read granted, an explicit permission empty-state replaces it.
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(
                    start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid
                )
            ) {
                if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
                    accessState == com.mrm.pgmanager.data.AdminAccessState.Loading
                ) {
                    Box(Modifier.testTag("infra_access_loading")) { InfraSkeletonRows(readable = true) }
                } else {
                    MrmEmptyState(
                        title = stringResource(
                            if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable)
                                R.string.access_unavailable_title else R.string.infra_read_permission
                        ),
                        subtitle = stringResource(
                            if (accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable)
                                R.string.access_unavailable else R.string.common_forbidden_hint
                        ),
                        icon = AppIcon.Lock
                    )
                }
            }
        } else {
        // نوارِ تب ثابت بالای پیجر می‌نشیند (قبلاً داخلِ اسکرولِ هر بخش بود و
        // با لیست می‌رفت) — مثلِ تنظیماتِ اپ.
        Box(
            Modifier.fillMaxWidth().padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid
            )
        ) {
            PGTabBar(
                labels = tabs.map { stringResource(it.second) },
                selectedIndex = pagerState.currentPage,
                onSelect = { index ->
                    navigateToTab(index)
                },
                modifier = Modifier.testTag("infra_scrollable_tabs"),
                compact = true,
                singleRow = true
            )
        }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = 1,
            userScrollEnabled = false, // swipe belongs to main menus; tabs by tap
            key = { tabIds[it] }
        ) { page ->
            CompositionLocalProvider(
                LocalPageActive provides (shellPageActive && pagerState.settledPage == page)
            ) {
                when (tabIds.getOrNull(page)) {
                    "nodes" -> NodesSection(session)
                    "cores" -> CoresSection(
                        session,
                        pendingEditCoreId = pendingCoreEditId,
                        onPendingEditConsumed = { pendingCoreEditId = null }
                    )
                    "wireguard" -> WireGuardSection(session)
                    "hosts" -> HostsSection(session)
                    "templates" -> ClientTemplatesSection(session)
                }
            }
        }
        }
    }
    editorSnapshot.active?.takeIf { it.session == session }
        ?.takeIf { if (it.initial.id == 0) canCreateCore else canUpdateCore }?.let { current ->
        val target = current.initial
        var tagsLoading by remember(target) { mutableStateOf(true) }
        var availableTags by remember(target) { mutableStateOf<List<String>?>(null) }
        // Tags come from the configuration being edited, so a config edit refreshes the pickers.
        LaunchedEffect(target, current.draft.config, current.draft.type) {
            tagsLoading = true
            availableTags = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.mrm.pgmanager.data.api.coreConfigInboundTags(current.draft.config, current.draft.type.ifBlank { target.type })
            }
            tagsLoading = false
        }
        CoreEditorDialog(
            initial = target,
            draft = current.draft,
            saving = current.saving, blocked = current.blocked,
            error = current.error,
            availableTags = availableTags,
            tagsLoading = tagsLoading,
            onOpenRealityScan = { coreScanOpen = true },
            onDraftChange = { editor.update(current.requestId, it) },
            onDismiss = { editor.dismiss(current.requestId) },
            onSave = save@ {
                val operation = editor.beginSave(current.requestId) ?: return@save
                val appContext = context.applicationContext.createConfigurationContext(context.resources.configuration)
                editorModel.viewModelScope.launch {
                    try {
                        val draft = operation.draft
                        if (operation.initial.id == 0) {
                            PanelApi.createCore(
                                session = operation.session,
                                name = draft.name, type = draft.type.ifBlank { null },
                                configJson = draft.config,
                                excludeInboundTags = draft.exclude.toList(),
                                fallbacksInboundTags = draft.fallbacks.toList()
                            )
                        } else {
                            PanelApi.modifyCore(
                                session = operation.session, core = operation.initial,
                                name = draft.name, type = draft.type.ifBlank { null },
                                excludeInboundTags = draft.exclude.toList(), fallbacksInboundTags = draft.fallbacks.toList(),
                                restartNodes = draft.restartNodes,
                                editedConfig = if (draft.configChanged(operation.initial)) draft.config else null
                            )
                        }
                        editor.finishSave(operation.requestId)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val message = when {
                            e is com.mrm.pgmanager.data.api.CoreEditConflictException -> appContext.getString(R.string.core_edit_conflict)
                            e is com.mrm.pgmanager.data.api.CoreUpdateUnconfirmedException -> appContext.getString(R.string.core_update_unconfirmed)
                            e is IllegalArgumentException ||
                                com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.VALIDATION ->
                                appContext.getString(R.string.core_edit_rejected)
                            else -> com.mrm.pgmanager.utils.ApiErrorMapper.friendly(appContext, e)
                        }
                        editor.failSave(operation.requestId, message,
                            blocked = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED)
                    }
                }
            }
        )
    }
    if (coreScanOpen) {
        RealityScanDialog(session = session, onDismiss = { coreScanOpen = false })
    }

    }
}
