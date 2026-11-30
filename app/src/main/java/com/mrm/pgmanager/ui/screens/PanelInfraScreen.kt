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
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/** Server infrastructure, including node management and read-only network inventories.
 * The page header stays fixed while section tabs and content scroll together.
 */
@Composable
fun PanelInfraScreen(session: Session, onBack: () -> Unit) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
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
    LaunchedEffect(editorSnapshot.active) {
        if (editorSnapshot.active == null) pendingInboundTag = null
    }
    // ایندکسِ تب با rememberSaveable نگه داشته می‌شود تا با چرخشِ صفحه یا
    // بازسازیِ activity (تغییرِ زبان) کاربر به تبِ اول برنگردد.
    var tab by rememberSaveable { mutableStateOf(0) }
    // پرش از جزئیاتِ یک اینباند به ویرایشگرِ کورش: تبِ کورها باز می‌شود و
    // CoresSection به‌محضِ آماده‌شدنِ فهرست، ویرایشگرِ همان کور را باز می‌کند.
    var pendingCoreEditId by remember { mutableStateOf<Int?>(null) }
    // پرشِ عمیق از تبِ Inbounds: ویرایشگرِ کور با صفحهٔ ویرایشِ همان اینباند
    // باز می‌شود (عینِ پنل)، نه فهرستِ کورها.
    var pendingInboundTag by remember { mutableStateOf<String?>(null) }
    var coreScanOpen by remember { mutableStateOf(false) }
    // ترتیبِ تب‌ها عینِ پنلِ وب است: Nodes ← Core Configs ← WireGuard؛
    // سه تبِ اضافهٔ اپ (Hosts ،Inbounds ،Client Templates) بعد از آن‌ها.
    val tabs = listOf(
        R.string.infra_tab_nodes,
        R.string.infra_tab_cores,
        R.string.infra_tab_wireguard,
        R.string.infra_tab_hosts,
        R.string.infra_tab_inbounds,
        R.string.infra_tab_templates
    )

    // Tabs and section controls share the section's scroll viewport; the page header does not.
    val sectionTabs: @Composable () -> Unit = {
        PGTabBar(
            labels = tabs.map { stringResource(it) },
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.testTag("infra_scrollable_tabs"),
            compact = true,
            scrollWithParent = true,
            singleRow = true
        )
    }

    // Consume system-bar insets once around the fixed header and section viewport.
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Md)) {
            PGPageHeader(
                title = stringResource(R.string.infra_title),
                subtitle = stringResource(R.string.infra_subtitle),
                onBack = onBack,
                modifier = Modifier.testTag("infra_page_header"),
                compact = true
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            // جابه‌جاییِ تب‌ها با حرکتِ خودِ سیستم (محو + سُرِ کوتاه در جهتِ تبِ
            // تازه) — پیش‌تر تعویض آنی و خشک بود (مرحلهٔ ۴). در چیدمانِ راست‌به‌چپ
            // جهت برعکس می‌شود تا حرکت با جای واقعیِ تب‌ها بخواند.
            val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current ==
                androidx.compose.ui.unit.LayoutDirection.Rtl
            androidx.compose.animation.AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val forward = (targetState > initialState) != isRtl
                    com.mrm.pgmanager.ui.designsystem.DsTransition.tabSwitch<Int>(forward)(this)
                },
                label = "infra_tabs"
            ) { currentTab ->
                when (currentTab) {
                    0 -> NodesSection(session, sectionTabs)
                    1 -> CoresSection(
                        session, sectionTabs,
                        pendingEditCoreId = pendingCoreEditId,
                        onPendingEditConsumed = { pendingCoreEditId = null }
                    )
                    2 -> WireGuardSection(session, sectionTabs)
                    3 -> HostsSection(session, sectionTabs)
                    4 -> InboundsSection(session, sectionTabs, onOpenCore = { coreId, tag ->
                        pendingCoreEditId = coreId
                        pendingInboundTag = tag
                        tab = 1
                    })
                    5 -> ClientTemplatesSection(session, sectionTabs)
                    else -> NodesSection(session, sectionTabs)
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
            initialInboundTag = pendingInboundTag,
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
