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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.LocalEmbeddedInShell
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
    onModalOpenChange: (Boolean) -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val embedded = LocalEmbeddedInShell.current
    val shellPageActive = LocalPageActive.current
    // ویرایشگرِ کور در ریشهٔ این صفحه رندر می‌شود (نه داخلِ تبِ کورها و نه
    // پنجرهٔ دیالوگ) تا تمام‌صفحه و داخلِ قابِ واقعیِ نمایش باشد؛ مدلِ
    // ویرایشگر همان نمونهٔ activity-scoped ای است که CoresSection بازش می‌کند.
    val editorModel: CoreEditorViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val editor = editorModel.state
    val editorSnapshot by editor.snapshot.collectAsState()
    val accessState = com.mrm.pgmanager.data.AdminAccess.state
    val canReadCores = com.mrm.pgmanager.data.AdminAccess.can("cores", "read")
    val canCreateCore = canReadCores && com.mrm.pgmanager.data.AdminAccess.can("cores", "create")
    val canUpdateCore = canReadCores && com.mrm.pgmanager.data.AdminAccess.can("cores", "update")
    // ایندکسِ تب با rememberSaveable نگه داشته می‌شود تا با چرخشِ صفحه یا
    // بازسازیِ activity (تغییرِ زبان) کاربر به تبِ اول برنگردد؛ پیجر از همان
    // ایندکس شروع می‌کند و صفحهٔ تثبیت‌شده را در آن می‌نویسد.
    var tab by rememberSaveable { mutableStateOf(0) }
    // پرش از جزئیاتِ یک اینباند به ویرایشگرِ کورش: تبِ کورها باز می‌شود و
    // CoresSection به‌محضِ آماده‌شدنِ فهرست، ویرایشگرِ همان کور را باز می‌کند.
    var pendingCoreEditId by remember { mutableStateOf<Int?>(null) }
    var coreScanOpen by remember { mutableStateOf(false) }
    // ترتیبِ تب‌ها عینِ پنلِ وب است: Nodes ← Core Configs ← WireGuard؛
    // دو تبِ اضافهٔ اپ (Hosts و Client Templates) بعد از آن‌ها. تبِ Inbounds
    // حذف شد (۲۰۲۶-۱۱-۳۰، دستورِ کاربر): اینباندها داخلِ خودِ ویرایشگرِ کورن،
    // عینِ پنل.
    val tabs = listOf(
        R.string.infra_tab_nodes,
        R.string.infra_tab_cores,
        R.string.infra_tab_wireguard,
        R.string.infra_tab_hosts,
        R.string.infra_tab_templates
    )
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = tab.coerceIn(tabs.indices)
    ) { tabs.size }
    LaunchedEffect(pagerState.settledPage) { tab = pagerState.settledPage }
    // دیپ‌لینکِ ویرایشِ کور: پیجر به صفحهٔ Core Configs می‌لغزد.
    LaunchedEffect(pendingCoreEditId) {
        if (pendingCoreEditId != null && pagerState.currentPage != 1) {
            if (MotionPrefs.reduceMotion) pagerState.scrollToPage(1)
            else pagerState.animateScrollToPage(1)
        }
    }
    // ویرایشگرِ درختیِ کور روی صفحه‌هاست: تا باز است، سوایپ نباید صفحهٔ زیرش
    // را جابه‌جا کند (نه پیجرِ تب‌ها، نه پیجرِ ورودی‌های شل).
    val editorOpen = editorSnapshot.active?.takeIf { it.session == session }
        ?.takeIf { if (it.initial.id == 0) canCreateCore else canUpdateCore } != null
    LaunchedEffect(editorOpen) { onModalOpenChange(editorOpen) }
    DisposableEffect(Unit) { onDispose { onModalOpenChange(false) } }

    // Consume system-bar insets once around the fixed header and section viewport.
    // Inside the shell the shell already applied them.
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
    ) {
        Box(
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
        // نوارِ تب ثابت بالای پیجر می‌نشیند (قبلاً داخلِ اسکرولِ هر بخش بود و
        // با لیست می‌رفت) — مثلِ تنظیماتِ اپ.
        Box(
            Modifier.fillMaxWidth().padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid
            )
        ) {
            PGTabBar(
                labels = tabs.map { stringResource(it) },
                selectedIndex = pagerState.currentPage,
                onSelect = { index ->
                    if (!editorOpen) scope.launch {
                        if (MotionPrefs.reduceMotion) pagerState.scrollToPage(index)
                        else pagerState.animateScrollToPage(index)
                    }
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
            userScrollEnabled = !editorOpen,
            key = { it }
        ) { page ->
            CompositionLocalProvider(
                LocalPageActive provides (shellPageActive && pagerState.settledPage == page)
            ) {
                when (page) {
                    0 -> NodesSection(session)
                    1 -> CoresSection(
                        session,
                        pendingEditCoreId = pendingCoreEditId,
                        onPendingEditConsumed = { pendingCoreEditId = null }
                    )
                    2 -> WireGuardSection(session)
                    3 -> HostsSection(session)
                    else -> ClientTemplatesSection(session)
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
            saving = current.saving,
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
                        editor.failSave(operation.requestId, message)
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
