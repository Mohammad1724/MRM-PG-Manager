package com.mrm.pgmanager.ui.screens
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.theme.LocalThemeState

/** Server infrastructure, including node management and read-only network inventories.
 * One section at a time, chosen from the Manage Panel hub cards: no inner
 * tab bar, switching sections goes back through the hub. [onBack] is null
 * inside the Manage Panel shell (the shell header carries back-to-hub).
 */
/** Panel-infra body state for the shared crossfade. */
private sealed interface PanelInfraBodyState {
    data object AccessLoading : PanelInfraBodyState
    data class Permission(val unavailable: Boolean) : PanelInfraBodyState
    data object Content : PanelInfraBodyState
}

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
    val canCreateCore = com.mrm.pgmanager.data.AdminAccess.can("cores", "create")
    val canUpdateCore = canReadCores && com.mrm.pgmanager.data.AdminAccess.can("cores", "update")
    var pendingCoreEditId by remember { mutableStateOf<Int?>(null) }
    var coreScanOpen by remember { mutableStateOf(false) }
    // Create-only admins mount their section too (create needs no read).
    val readableSectionIds = buildList {
        if (com.mrm.pgmanager.data.AdminAccess.can("nodes", "read") ||
            com.mrm.pgmanager.data.AdminAccess.can("nodes", "create")) add("nodes")
        if (canReadCores || canCreateCore) add("cores")
        if (canReadCores) add("wireguard")
        if (com.mrm.pgmanager.data.AdminAccess.can("hosts", "read") ||
            com.mrm.pgmanager.data.AdminAccess.can("hosts", "create")) add("hosts")
        if (com.mrm.pgmanager.data.AdminAccess.can("client_templates", "read") ||
            com.mrm.pgmanager.data.AdminAccess.can("client_templates", "create")) add("templates")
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
        it.session == session && if (it.initial.id == 0) {
            com.mrm.pgmanager.data.AdminAccess.can("hosts", "create")
        } else {
            com.mrm.pgmanager.data.AdminAccess.can("hosts", "read") &&
                com.mrm.pgmanager.data.AdminAccess.can("hosts", "update")
        }
    } == true || templateTarget != null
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
        val accessUnknown = accessState == com.mrm.pgmanager.data.AdminAccessState.Unknown ||
            accessState == com.mrm.pgmanager.data.AdminAccessState.Loading
        // Create-only node admins mount Nodes without read; an open editor
        // stays mounted on permission loss. Otherwise an unreadable
        // section shows the permission state instead of cached data.
        val sectionMountable = initialTabId in readableSectionIds || editorOpen
        // Access skeleton / permission / section crossfade as one
        // state; entering Permission is instant so a section that
        // lost read access never fades out over it. The unavailable
        // variant snapshots in the state for the leaving layer.
        val infraBodyState: PanelInfraBodyState = when {
            accessUnknown -> PanelInfraBodyState.AccessLoading
            !sectionMountable -> PanelInfraBodyState.Permission(
                accessState == com.mrm.pgmanager.data.AdminAccessState.Unavailable
            )
            else -> PanelInfraBodyState.Content
        }
        DsStateCrossfade(
            state = infraBodyState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            label = "panelInfraBody",
            instantWhen = { _, to -> to is PanelInfraBodyState.Permission },
            contentKey = { it::class }
        ) { bodyState ->
        when (bodyState) {
            // No readable section: never a blank page. While permissions are
            // unknown the access skeleton stands in; once resolved with no
            // read granted, an explicit permission empty-state replaces it.
            PanelInfraBodyState.AccessLoading, is PanelInfraBodyState.Permission -> Box(
                Modifier.fillMaxSize().padding(
                    start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid
                )
            ) {
                if (bodyState is PanelInfraBodyState.AccessLoading) {
                    Box(Modifier.testTag("infra_access_loading")) { InfraSkeletonRows(readable = true) }
                } else if (bodyState is PanelInfraBodyState.Permission) {
                    MrmEmptyState(
                        title = stringResource(
                            if (bodyState.unavailable)
                                R.string.access_unavailable_title else R.string.infra_read_permission
                        ),
                        subtitle = stringResource(
                            if (bodyState.unavailable)
                                R.string.access_unavailable else R.string.common_forbidden_hint
                        ),
                        icon = AppIcon.Lock
                    )
                }
            }
            PanelInfraBodyState.Content -> Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalPageActive provides shellPageActive) {
                when (initialTabId) {
                    "cores" -> CoresSection(
                        session,
                        pendingEditCoreId = pendingCoreEditId,
                        onPendingEditConsumed = { pendingCoreEditId = null }
                    )
                    "wireguard" -> WireGuardSection(session)
                    "hosts" -> HostsSection(session)
                    "templates" -> ClientTemplatesSection(session)
                    else -> NodesSection(session)
                }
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
