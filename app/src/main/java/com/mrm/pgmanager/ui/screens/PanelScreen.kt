package com.mrm.pgmanager.ui.screens
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.heightIn

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.AdminAccessState
import com.mrm.pgmanager.data.PanelSupport
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.SystemStats
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.LocalEmbeddedInShell
import com.mrm.pgmanager.ui.components.LocalPageActive
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.PGScreenHeader
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsTransition
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.formatBytes
import com.mrm.pgmanager.utils.uptimeText

/**
 * Manage Panel hub: status header + grouped section cards, one tap to any
 * section (flattened — Core Configs/Hosts/WireGuard/Client Templates are no
 * longer buried under a Nodes entry). A section has no inner tab bar and no
 * title row of its own: the shell header names it, carries back-to-hub and
 * the section's registered refresh beside the settings gear, and switching
 * sections goes through the hub. Horizontal swipe always belongs to the
 * main menus. Editors/dirty drafts lock navigation exactly as before.
 */
@Composable
fun PanelScreen(
    session: Session?,
    onOpenSettings: () -> Unit,
    entryRequest: String? = null,
    entryRequestNonce: Int = 0,
    onEntryRequestHandled: () -> Unit = {},
    nodeLogsId: Int? = null,
    nodeLogsRequestNonce: Int = 0,
    onExitToDashboard: () -> Unit = {},
    onNavigationLockChange: (Boolean) -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val mainPageActive = LocalPageActive.current

    val sectionIds = if (session == null) emptyList()
        else panelHubSectionIds { resource, action -> AdminAccess.can(resource, action) }
    val accessResolved = AdminAccess.state == AdminAccessState.Ready ||
        AdminAccess.state == AdminAccessState.Unavailable

    var selectedSection by rememberSaveable { mutableStateOf<String?>(null) }
    var infraModal by remember(session) { mutableStateOf(false) }
    var adminsModal by remember(session) { mutableStateOf(false) }
    var apiModal by remember(session) { mutableStateOf(false) }
    var settingsLock by remember(session) { mutableStateOf(false) }
    var settingsBackNonce by remember(session) { mutableStateOf(0) }
    val sectionRefresh = remember { SectionRefreshRegistry() }
    val panelMemory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    var apiCreating by panelMemory.bucket("panel-api-keys").retain("creating") { mutableStateOf(false) }
    val apiEntryPresent = "api_keys" in sectionIds && AdminAccess.can("api_keys", "create")
    // A retained create draft keeps navigation locked even if its permission
    // vanished mid-edit; closing it unlocks and the fallback below then runs.
    val navigationLocked = infraModal || adminsModal || apiModal || settingsLock ||
        (apiCreating && (apiEntryPresent || selectedSection == "api_keys"))
    // Clear a retained create flag only when its section is not mounted;
    // clearing it under the open editor would destroy the draft.
    LaunchedEffect(apiEntryPresent, accessResolved, selectedSection) {
        if (accessResolved && !apiEntryPresent && apiCreating &&
            selectedSection != "api_keys"
        ) apiCreating = false
    }
    // A section whose permission vanished falls back to the hub, but never
    // while navigation is locked (editor/dirty draft): the section stays
    // mounted and the fallback runs as soon as it unlocks.
    LaunchedEffect(sectionIds, accessResolved, navigationLocked) {
        selectedSection = panelHubSectionAfterAccessChange(
            selectedSection, sectionIds, accessResolved, navigationLocked
        )
    }
    // Deep link (Statistics -> Node Log, legacy entry ids) opens the section
    // only once access is resolved and the target is permitted; while locked
    // it is deferred instead of switching away from a draft.
    var lastHandledEntryNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(entryRequestNonce, accessResolved, sectionIds, navigationLocked) {
        if (entryRequestNonce == 0 || entryRequestNonce == lastHandledEntryNonce) {
            return@LaunchedEffect
        }
        val request = entryRequest
        if (request == null) {
            lastHandledEntryNonce = entryRequestNonce
            onEntryRequestHandled()
            return@LaunchedEffect
        }
        val (action, target) = panelHubEntryDecision(
            request, sectionIds, accessResolved, navigationLocked, selectedSection
        )
        when (action) {
            PanelHubEntryAction.Defer -> Unit
            PanelHubEntryAction.Consume -> {
                lastHandledEntryNonce = entryRequestNonce
                onEntryRequestHandled()
            }
            PanelHubEntryAction.Apply -> {
                selectedSection = target
                lastHandledEntryNonce = entryRequestNonce
                onEntryRequestHandled()
            }
        }
    }
    LaunchedEffect(navigationLocked) { onNavigationLockChange(navigationLocked) }
    DisposableEffect(Unit) { onDispose { onNavigationLockChange(false) } }

    // Back returns to the hub; when locked (editor/dirty draft) the section's
    // own back handling owns the press.
    BackHandler(enabled = mainPageActive && selectedSection != null && !navigationLocked) {
        selectedSection = null
    }

    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding()
            .padding(top = DsSpacing.Mid),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // The header travels with the body: it used to swap title/back/
        // refresh instantly while the section slid underneath, so the two
        // halves of the same navigation disagreed. Same targetState and
        // same DsTransition spec as the body AnimatedContent below (the
        // sign is recomputed from the same inputs, so they stay in sync;
        // reduce-motion collapses both to an instant swap).
        val headerIsRtl = androidx.compose.ui.platform.LocalLayoutDirection.current ==
            androidx.compose.ui.unit.LayoutDirection.Rtl
        AnimatedContent(
            targetState = selectedSection,
            transitionSpec = {
                DsTransition.hubSwitch(
                    panelHubSlideSign(headerIsRtl, enteringSection = targetState != null)
                )
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Screen),
            label = "manage_panel_header_switch"
        ) { section ->
            // Back-to-hub chevron merged into this header row; no separate
            // back row under it. Settings keeps its discard confirmation:
            // the chevron asks the section instead of dropping drafts.
            PGScreenHeader(
                title = stringResource(panelSectionTitleRes(section)),
                subtitle = if (section == null) {
                    stringResource(R.string.panel_subtitle)
                } else "",
                compact = true,
                modifier = Modifier.testTag("manage_panel_header"),
                refreshing = sectionRefresh.action?.refreshing == true,
                onRefresh = { sectionRefresh.action?.run?.invoke() },
                showRefresh = section != null && sectionRefresh.action != null,
                refreshEnabled = sectionRefresh.action?.enabled == true,
                onOpenSettings = { if (!navigationLocked) onOpenSettings() },
                settingsEnabled = !navigationLocked,
                settingsLabel = stringResource(R.string.app_settings),
                refreshLabel = stringResource(R.string.refresh),
                onBack = if (section == null) null else ({
                    if (section == "settings") settingsBackNonce++
                    else if (!navigationLocked) selectedSection = null
                }),
                backEnabled = section == "settings" || !navigationLocked,
                backLabel = stringResource(R.string.panel_hub_back)
            )
        }

        if (sectionIds.isEmpty() && !(navigationLocked && selectedSection != null)) {
            Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = DsSpacing.Screen)) {
                // Access loading -> permission crossfade; permission
                // entry is instant. (Sections arriving leave this
                // branch entirely and enter via the hub transition.)
                val loadingDesc = stringResource(R.string.state_loading)
                DsStateCrossfade(
                    state = accessResolved,
                    modifier = Modifier.fillMaxSize(),
                    label = "panelHubAccess",
                    instantWhen = { _, to -> to }
                ) { resolved ->
                    if (resolved) MrmEmptyState(
                        title = stringResource(R.string.err_forbidden_panel),
                        subtitle = stringResource(R.string.common_forbidden_hint),
                        icon = AppIcon.Lock
                    ) else Box(
                        Modifier.fillMaxSize().clearAndSetSemantics {
                            contentDescription = loadingDesc
                            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        MrmBusyIndicator(color = theme.accentIconColor, size = DsComponent.SpinnerLarge)
                    }
                }
            }
            return@Column
        }

        val activeSession = session ?: return@Column
        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current ==
            androidx.compose.ui.unit.LayoutDirection.Rtl
        AnimatedContent(
            targetState = selectedSection,
            // ورود به بخش از سمت «بعدی» می‌آید (در RTL آن سمت چپ است) و
            // برگشت به هاب برعکس؛ اسپک از سیستم حرکت است و در «کاهش
            // انیمیشن» مدت‌ها صفرند — تعویضِ فوری، بدون fade.
            transitionSpec = {
                DsTransition.hubSwitch(
                    panelHubSlideSign(isRtl, enteringSection = targetState != null)
                )
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
                .padding(bottom = DsSpacing.NavClearance),
            label = "panel_hub_section"
        ) { section ->
            CompositionLocalProvider(
                LocalPageActive provides mainPageActive,
                LocalEmbeddedInShell provides true,
                LocalSectionRefresh provides sectionRefresh
            ) {
                when (section) {
                    null -> PanelHub(
                        session = activeSession,
                        sectionIds = sectionIds,
                        onOpen = { id ->
                            if (!navigationLocked) {
                                com.mrm.pgmanager.utils.Haptics.tick(context)
                                selectedSection = id
                            }
                        }
                    )
                    "nodes", "cores", "hosts", "wireguard", "templates" ->
                        key(section) {
                            PanelInfraScreen(
                                session = activeSession,
                                onBack = null,
                                initialTabId = section,
                                onModalOpenChange = { infraModal = it }
                            )
                        }
                    // Settings keeps its own discard confirmation: the
                    // header chevron asks the section (settingsBackNonce),
                    // it does not drop drafts.
                    "settings" -> PanelSettingsScreen(
                        session = activeSession,
                        onBack = { selectedSection = null },
                        onLockChange = { settingsLock = it },
                        backRequestNonce = settingsBackNonce
                    )
                    "api_keys" -> ApiKeysScreen(
                        session = activeSession,
                        onBack = { if (!navigationLocked) selectedSection = null },
                        onModalOpenChange = { apiModal = it }
                    )
                    "admins" -> AdminsRolesScreen(
                        session = activeSession,
                        onBack = { if (!navigationLocked) selectedSection = null },
                        onModalOpenChange = { adminsModal = it }
                    )
                    "logs" -> NodeLogsScreen(
                        session = activeSession,
                        nodeId = nodeLogsId,
                        nodeRequest = nodeLogsRequestNonce,
                        onBack = { if (!navigationLocked) selectedSection = null }
                    )
                }
            }
        }
    }
}

/** Shell header title: the hub names itself; a section names itself there
 * instead of carrying its own title row. */
internal fun panelSectionTitleRes(section: String?): Int = when (section) {
    "nodes" -> R.string.infra_tab_nodes
    "cores" -> R.string.infra_tab_cores
    "hosts" -> R.string.infra_tab_hosts
    "wireguard" -> R.string.infra_tab_wireguard
    "templates" -> R.string.infra_tab_templates
    "settings" -> R.string.panel_settings_entry_title
    "api_keys" -> R.string.ak_entry_title
    "admins" -> R.string.ar_entry_title
    "logs" -> R.string.nl_entry_title
    else -> R.string.acct_open_panel
}

/**
 * Permission-filtered hub sections in display order. Create-only admins
 * (panel create endpoints need only the create permission) can enter their
 * section and create, even without read.
 */
internal fun panelHubSectionIds(can: (String, String) -> Boolean): List<String> = buildList {
    if (can("nodes", "read") || can("nodes", "create")) add("nodes")
    if (can("cores", "read") || can("cores", "create")) add("cores")
    if (can("cores", "read")) add("wireguard")
    if (can("hosts", "read") || can("hosts", "create")) add("hosts")
    if (can("settings", "read")) add("settings")
    if (can("client_templates", "read") || can("client_templates", "create")) add("templates")
    if (can("api_keys", "read") || can("api_keys", "create")) add("api_keys")
    if (can("admins", "read") || can("admins", "create") || can("admin_roles", "read")) add("admins")
    if (can("nodes", "logs")) add("logs")
}

internal enum class PanelHubEntryAction { Apply, Consume, Defer }

/**
 * Deep-link decision: never land in a forbidden section once access is
 * resolved, wait while access is unresolved, and defer (do not consume)
 * while navigation is locked so a draft is not switched away from.
 */
internal fun panelHubEntryDecision(
    request: String,
    sectionIds: List<String>,
    accessResolved: Boolean,
    navigationLocked: Boolean,
    currentSection: String?
): Pair<PanelHubEntryAction, String?> {
    if (!accessResolved) return PanelHubEntryAction.Defer to null
    val target = panelHubRouteForEntry(request)
    if (target == null || target !in sectionIds) {
        return PanelHubEntryAction.Consume to null
    }
    if (navigationLocked && target != currentSection) {
        return PanelHubEntryAction.Defer to target
    }
    return PanelHubEntryAction.Apply to target
}

/**
 * Permission-loss fallback: return to the hub only when unlocked; while
 * locked the current section (and its draft) stays mounted.
 */
internal fun panelHubSectionAfterAccessChange(
    currentSection: String?,
    sectionIds: List<String>,
    accessResolved: Boolean,
    navigationLocked: Boolean
): String? = if (
    accessResolved && currentSection != null &&
    currentSection !in sectionIds && !navigationLocked
) null else currentSection

internal enum class PanelHubStatus { Online, Unknown }

/** "Panel online" is claimed only from present, fresh cached stats. */
internal fun panelHubStatus(hasStats: Boolean, statsFresh: Boolean): PanelHubStatus =
    if (hasStats && statsFresh) PanelHubStatus.Online else PanelHubStatus.Unknown

/**
 * علامت اسلاید بخش‌ها: ورود به بخش در LTR از راست (+۱) و در RTL از چپ
 * (−۱)؛ بازگشت به هاب برعکس آن. بدون این، در فارسی جهت حرکت وارونه بود.
 */
internal fun panelHubSlideSign(isRtl: Boolean, enteringSection: Boolean): Int =
    if (enteringSection != isRtl) 1 else -1

/** Legacy entry ids (deep links) map onto hub sections. */
internal fun panelHubRouteForEntry(entry: String): String? = when (entry) {
    "infra" -> "nodes"
    "settings", "api_keys", "admins", "logs",
    "nodes", "cores", "hosts", "wireguard", "templates" -> entry
    else -> null
}

private data class HubCard(
    val id: String, val icon: AppIcon, val titleRes: Int, val subtitleRes: Int,
    val count: Int?
)

@Composable
private fun PanelHub(session: Session, sectionIds: List<String>, onOpen: (String) -> Unit) {
    val theme = LocalThemeState.current
    val isFa = com.mrm.pgmanager.utils.rememberIsFa()
    // Counts/status from already-cached data only; no new calls or polling.
    val stats = remember(session, sectionIds) {
        PanelCache.get<SystemStats>(PanelCache.statsKey(session))
    }
    val statsFresh = remember(session, sectionIds) {
        PanelCache.isFresh(PanelCache.statsKey(session))
    }
    val status = panelHubStatus(stats != null, statsFresh)
    val freshStats = stats?.takeIf { status == PanelHubStatus.Online }
    // Counts only from a fresh cache: a stale count presented as the
    // current total is worse than no count.
    fun cachedCount(key: String): Int? =
        if (PanelCache.isFresh(key)) (PanelCache.get<List<*>>(key))?.size else null
    val cards = remember(session, sectionIds) {
        val all = listOf(
            HubCard("nodes", AppIcon.Server, R.string.infra_tab_nodes,
                R.string.panel_hub_nodes_sub, cachedCount(PanelCache.nodesKey(session))),
            HubCard("cores", AppIcon.Settings, R.string.infra_tab_cores,
                R.string.cores_subtitle, cachedCount(PanelCache.coresKey(session))),
            HubCard("hosts", AppIcon.Folder, R.string.infra_tab_hosts,
                R.string.hosts_subtitle, cachedCount(PanelCache.hostsKey(session))),
            HubCard("wireguard", AppIcon.Lock, R.string.infra_tab_wireguard,
                R.string.panel_hub_wireguard_sub, null),
            HubCard("settings", AppIcon.Tune, R.string.panel_settings_entry_title,
                R.string.panel_hub_settings_sub, null),
            HubCard("templates", AppIcon.Template, R.string.infra_tab_templates,
                R.string.panel_hub_templates_sub,
                cachedCount(PanelCache.clientTemplatesKey(session))),
            HubCard("api_keys", AppIcon.Key, R.string.ak_entry_title,
                R.string.panel_hub_api_sub, cachedCount(PanelCache.apiKeysKey(session))),
            HubCard("admins", AppIcon.Users, R.string.ar_entry_title,
                R.string.panel_hub_admins_sub,
                // Admins count only — substituting the roles count when
                // admins are unreadable silently changed what the number
                // meant.
                if (AdminAccess.can("admins", "read")) {
                    cachedCount(PanelCache.adminsKey(session))
                } else null),
            HubCard("logs", AppIcon.Terminal, R.string.nl_entry_title,
                R.string.panel_hub_logs_sub, null)
        )
        all.filter { it.id in sectionIds }
    }
    val infra = cards.filter { it.id in setOf("nodes", "cores", "hosts", "wireguard") }
    val panel = cards.filter { it.id !in setOf("nodes", "cores", "hosts", "wireguard") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DsSpacing.Screen)
            .testTag("panel_hub"),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        // Status header from cached dashboard stats; omitted pieces degrade
        // gracefully when nothing is cached yet.
        Column(
            Modifier.fillMaxWidth().clip(DsRadius.Xl).background(theme.cardSurfaceColor)
                .border(DsBorder.Hairline, theme.borderColor, DsRadius.Xl)
                .padding(DsSpacing.Card)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(9.dp).clip(CircleShape)
                        .background(
                            if (status == PanelHubStatus.Online) DsSemantic.Success
                            else theme.mutedColor
                        )
                )
                Spacer(Modifier.size(DsSpacing.Md))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            if (status == PanelHubStatus.Online) R.string.panel_hub_online
                            else R.string.panel_hub_status_unknown
                        ),
                        fontSize = DsFont.Base, fontWeight = FontWeight.Bold, color = theme.inkColor
                    )
                    val version = PanelSupport.label.takeIf { PanelSupport.isKnown }
                    val detail = listOfNotNull(
                        version?.let { "PasarGuard $it" },
                        freshStats?.takeIf { it.uptimeSeconds > 0 }
                            ?.let { "${stringResource(R.string.uptime)} ${uptimeText(it.uptimeSeconds)}" }
                    ).joinToString(" · ")
                    if (detail.isNotBlank()) Text(
                        detail, fontSize = DsFont.Caption, color = theme.mutedColor
                    )
                }
                if (freshStats != null) Column(horizontalAlignment = Alignment.End) {
                    Text(
                        com.mrm.pgmanager.utils.localizedCount(freshStats.onlineUsers, isFa),
                        fontSize = DsFont.Title,
                        fontWeight = FontWeight.Bold, color = theme.inkColor
                    )
                    Text(
                        stringResource(R.string.online_users),
                        fontSize = DsFont.Caption, color = theme.mutedColor
                    )
                }
            }
            if (freshStats != null) {
                Spacer(Modifier.height(DsSpacing.Mid))
                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    val nodesCount = cards.firstOrNull { it.id == "nodes" }?.count
                    if (nodesCount != null) HubMiniStat(
                        "${stringResource(R.string.nodes)} " +
                            com.mrm.pgmanager.utils.localizedCount(nodesCount, isFa),
                        Modifier.weight(1f)
                    )
                    HubMiniStat(
                        "${stringResource(R.string.users)} " +
                            com.mrm.pgmanager.utils.localizedCount(freshStats.totalUsers, isFa),
                        Modifier.weight(1f)
                    )
                    HubMiniStat(
                        com.mrm.pgmanager.utils.formatBytesIsolated(
                            freshStats.incomingBandwidth + freshStats.outgoingBandwidth
                        ),
                        Modifier.weight(1f)
                    )
                }
            }
        }

        if (infra.isNotEmpty()) {
            HubGroupTitle(R.string.panel_hub_infrastructure)
            infra.forEach { HubSectionCard(it) { onOpen(it.id) } }
        }
        if (panel.isNotEmpty()) {
            HubGroupTitle(R.string.panel_hub_panel_access)
            panel.forEach { HubSectionCard(it) { onOpen(it.id) } }
        }
        Spacer(Modifier.height(DsSpacing.Md))
    }
}

@Composable
private fun HubMiniStat(text: String, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    Box(
        modifier.clip(DsRadius.Md).background(theme.backgroundColor)
            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Md),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1)
    }
}

@Composable
private fun HubGroupTitle(titleRes: Int) {
    val theme = LocalThemeState.current
    Text(
        stringResource(titleRes), fontSize = DsFont.Caption,
        fontWeight = FontWeight.Bold, color = theme.mutedColor,
        modifier = Modifier.padding(top = DsSpacing.Md, start = DsSpacing.Xs)
            .semantics { heading() }
    )
}

@Composable
private fun HubSectionCard(card: HubCard, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val isFa = com.mrm.pgmanager.utils.rememberIsFa()
    val title = stringResource(card.titleRes)
    val subtitle = stringResource(card.subtitleRes)
    val countText = card.count?.let {
        stringResource(R.string.panel_hub_count_fmt, com.mrm.pgmanager.utils.localizedCount(it, isFa))
    }
    val description = listOfNotNull(title, subtitle, countText).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Xl).background(theme.cardSurfaceColor)
            .border(DsBorder.Hairline, theme.borderColor, DsRadius.Xl)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(DsSpacing.Card)
            .testTag("panel_hub_card_${card.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Box(
            Modifier.size(40.dp).clip(DsRadius.Md)
                .background(theme.accentPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(card.icon, tint = theme.accentTextColor, size = 20.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = DsFont.Base,
                fontWeight = FontWeight.Bold, color = theme.inkColor
            )
            Text(
                subtitle, fontSize = DsFont.Caption,
                color = theme.mutedColor, maxLines = 1
            )
        }
        if (card.count != null) Box(
            Modifier.clip(DsRadius.Full).background(theme.backgroundColor)
                .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Xxs)
        ) {
            Text(
                com.mrm.pgmanager.utils.localizedCount(card.count, isFa),
                fontSize = DsFont.Caption, color = theme.mutedColor
            )
        }
        // AutoMirrored Next chevron; decorative (card label carries meaning).
        RoundedAppIcon(AppIcon.Next, contentDescription = null,
            tint = theme.mutedColor, size = 20.dp)
    }
}
