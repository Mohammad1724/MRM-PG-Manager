#!/usr/bin/env python3
"""Small source-wiring guards. These are NOT behavior/Android tests."""
from pathlib import Path
import re
from ux_source_guards import (user_editor_guard, covered_page_guard,
                              inventory_editor_guard, bulk_selection_guard)
root = Path(__file__).resolve().parents[1] / 'app/src/main/java/com/mrm/pgmanager'
read = lambda p: (root / p).read_text()
users = read('ui/screens/UsersScreen.kt')
state = read('ui/screens/UsersUiState.kt')
dialogs = read('ui/screens/UsersScreenDialogs.kt')
editor = read('ui/dialogs/UserEditorDialog.kt')
pages = read('ui/components/EditorPageHost.kt')
details = read('ui/dialogs/UserDetailsDialog.kt')
bulk = read('ui/dialogs/BulkCreateUsersDialog.kt')
settings = read('ui/screens/PanelSettingsScreen.kt')
advanced = read('ui/screens/SettingsSectionsAdvanced.kt')
contracts = {
 'bulk status changes do not advertise an unsafe inverse Undo': all('undo = null' in line for line in users.splitlines() if 'onDisable = { val ids' in line or 'onEnable = { val ids' in line),
 'delete callbacks never optimistically remove rows': 'ui.removeRows(' not in users + dialogs,
 'filter changes immediately invalidate scope': all('ui.changeScope()' in line for line in users.splitlines() if re.search(r'on(Query|Filter|Sort|GroupFilter|OwnerFilter)Change =', line)),
 'all three pagination layouts show an explicit Retry footer': users.count('if (ui.pageError != null)') == 3 and users.count('onClick = { ui.loadMore() }') == 3,
 'pending wait has a persistent cancel and target description': 'if (ui.waitingAction)' in users and 'ui.cancelWaitingAction()' in users and 'ui.waitingLabel' in users,
 'create and edit use a saving state and retain the form on failure': dialogs.count('ui.saveEditor {') >= 4 and 'saving = ui.editorSaving' in dialogs and 'editorSaving = ui.editorSaving' in dialogs,
 'user editor sheet routes Back through the saving and dirty guard': user_editor_guard(editor),
 'unconfirmed editor writes cannot be blindly retried': 'editorSaving || editorWriteUnconfirmed' in state and '!saveBlocked' in editor,
 'server random names have no fake client preview controls': 'if (!useTemplate || pattern.sequential)' in bulk and 'ux_server_random_names' in bulk,
 'both duration forms validate and offer visible unlimited control': all('FormDuration.isValidDays(days)' in text and 'R.string.us_filter_no_expire' in text for text in [editor, bulk]),
 'both free-text note fields explicitly request a text keyboard': 'AppIcon.Note, keyboardType = KeyboardType.Text' in bulk and 'KeyboardType.Text' in read('ui/dialogs/BulkApplyTemplateDialog.kt'),
 'apply-template is a centred popup: compact badge rows, no inner scroll box, pinned footer': all(token in read('ui/dialogs/BulkApplyTemplateDialog.kt') for token in ['AppDialog(', 'height(48.dp)', 't.detailsKnown', 'formatBytes(it)', 'compact = true', 'DsAccordionContent(expanded = noteExpanded)', 'onClick = dismiss']) and all(token not in read('ui/dialogs/BulkApplyTemplateDialog.kt') for token in ['heightIn(max = 168.dp)', 'bt_overwrite_warning', 'AppModalBottomSheet(']),
 'filter picker is a uniform compact grid and active chip is a compact pill': 'filters.chunked(2)' in read('ui/screens/UsersScreenControls.kt') and 'listOf(expiry)' not in read('ui/screens/UsersScreenControls.kt') and 'Modifier.height(38.dp)' in read('ui/screens/UsersScreenControls.kt') and 'Modifier.height(48.dp)' in read('ui/components/OptionPickerDialog.kt'),
 'templates drag reorder stored locally and popup follows it': all(token in read('ui/screens/TemplatesScreen.kt') for token in ['rememberDragReorder()', 'ReorderGripHandle(', 'query.isBlank()', 'saveTemplateOrder(session, orderedIds)']) and 'inStoredTemplateOrder(store.readTemplateOrder(active))' in read('ui/dialogs/BulkApplyTemplateDialog.kt'),
 'stats cache cannot bypass an unloaded realtime resource': '(canNodeStats && !nodeStatsLoaded)' in read('ui/screens/StatisticsScreen.kt'),
 'statistics auto-refreshes with freshness and clears revoked caches': all(token in read('ui/screens/StatisticsScreen.kt') for token in ['settings.autoRefreshEnabled', 'lastUpdatedAt', 'ApiErrorKind.FORBIDDEN', 'invalidatePrefix(PanelCache.statsNodeUsageKey(session))', 'st_node_filter_no_stats']),
 'system download is outgoing like node downlink': 'trafficShares(s.outgoingBandwidth, s.incomingBandwidth)' in read('ui/screens/StatisticsScreen.kt') and 'trafficShares(s.outgoingBandwidth, s.incomingBandwidth)' in read('ui/screens/DashboardScreen.kt'),
 'notification routing is account-scoped for every destination': 'pending.kind != "session_expired" && !pending.belongsTo(session!!)' in read('MainActivity.kt') and 'targetSession = session' in [line for line in read('ui/screens/UsersUiState.kt').splitlines() if 'userAction' in line][0],
 'debtor totals stay per currency': 'debtorTotalsByCurrency' in read('ui/screens/DashboardScreen.kt'),
 'calendar confirmation is bounded to the displayed month': 'd.coerceIn(1, daysInMonth)' in read('ui/dialogs/ShamsiCalendarPickerDialog.kt'),
 'settings save replaces only the submitted section and locks editing': 'withSavedSection(fresh, section)' in settings and 'LocalFormEnabled provides !saving' in settings and 'if (saving ||' in settings,
 'retention selector preserves lower supported choices': 'keepValues.indexOf(backupKeep)' in advanced and '?: 2' not in advanced,
 'automatic backup needs durable destination access and fails visibly otherwise': 'backupDestinationReady(context, backupFolderUri)' in advanced and 'R.string.ux_backup_not_ready' in read('work/BackupWorker.kt'),
 'all user notification producers include non-secret account identity and user id': all('targetSession = session' in line and 'targetUserId =' in line for p in root.rglob('*.kt') if p.name != 'NotificationHelper.kt' for line in p.read_text().splitlines() if 'targetUsername =' in line),
 'notification consumer resolves immutable id instead of username search': 'PanelApi.user(session, PanelUser(link.userId' in users and 'link.belongsTo(session)' in users,
 'long editors are activity pages rather than sheet or dialog windows': all('AppEditorPage(' in read(path) and 'AppModalBottomSheet(' not in read(path) and 'AppDialog(' not in read(path) for path in ['ui/dialogs/UserDevicesDialog.kt', 'ui/screens/HostEditorDialog.kt', 'ui/screens/NodeEditorDialog.kt', 'ui/screens/ClientTemplatesSection.kt', 'ui/screens/CoreVisualEditor.kt']),
 'covered shell stays composed but is not drawn or accessible': covered_page_guard(pages),
 'page registration cleans up and inherits caller locals': 'CompositionLocalProvider(entry.context.value)' in pages and 'onDispose { registry.entries.remove(entry) }' in pages,
 'user details suspend during subflows and retain scroll position': '!suspended && !templatePickerOpen && !notesSheetOpen && !qrOpen' in details and 'verticalScroll(detailsScrollState)' in details,
 'user details and edit share one sheet': all(token in details for token in ['UserSheet(state = sheetState', 'if (editOpen)', 'detailsExit = editorExit']) and 'AppEditorPage(' not in read('ui/dialogs/UserEditorDialog.kt'),
 'successful user edit returns to refreshed details without dropping selection': 'editorCommitVersion++' in state and 'createUser = false; selectedUser = null' not in state and 'LaunchedEffect(user.id, session, refreshKey)' in details and 'R.string.editor_saved_refresh_failed' in details,
 'retained drafts do not use Bundle or disk persistence': all(token not in read('ui/screens/SessionMemory.kt') for token in ['SavedStateHandle(', 'Bundle(', 'File(', 'SharedPreferences(']),
 'Users and infrastructure use the same selection capsule': all('SelectionActionsBar(' in read(path) for path in ['ui/components/CommonComponents.kt', 'ui/screens/InfraComponents.kt']),
 'all bulk inventories share the Users overlay placement': all('SelectionBarOverlay(' in read('ui/screens/' + name + '.kt') for name in ['UsersScreen', 'NodesSection', 'HostsSection', 'CoresSection', 'ClientTemplatesSection', 'AdminsRolesScreen', 'ApiKeysScreen', 'GroupsScreen', 'TemplatesScreen']),
 'groups and templates bulk duplicate toggle follow panel endpoints': all(token in read('data/api/PanelApi.kt') for token in ['/api/groups/bulk/$action', '/api/user_templates/bulk/$action', 'duplicateGroup(', 'duplicateUserTemplate(']) and all('InfraBulkBar(' in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'client template bulk delete never covers a whole type': all(token in read('ui/screens/ClientTemplatesSection.kt') for token in ['clientTemplateSelectAll(', 'canSelectClientTemplate(', 'clientTemplateBulkSelection(', 'R.string.ct_last_of_type']),
 'api key inheritance is disclosed before creation and in the list': all(token in read('ui/screens/ApiKeysScreen.kt') for token in ['R.string.ak_inherit_warning', 'R.string.ak_full_access', 'R.string.ak_reveal_inherit_warning']) and '"inherit_permissions", true' in read('data/api/PanelApi.kt'),
 'core duplicate seeds from a fresh read not the list snapshot': 'PanelApi.core(session, core.id)' in read('ui/screens/CoresSection.kt'),
 'panel settings partial save is reported with saved sections': 'R.string.ps_partial_saved_fmt' in settings and 'savedSections +=' in settings,
 'selection actions preserve minimum targets and narrow-screen overflow': all(token in read('ui/components/SelectionActionsBar.kt') for token in ['heightIn(min = 48.dp)', 'actions.drop(capacity)', 'enabled = !busy', 'liveRegion = LiveRegionMode.Polite']),
 'admin role and key selections prune to the filtered eligible records': all(token in read('ui/screens/AdminsRolesScreen.kt') for token in ['filteredAdmins.filter { adminSelectable(it) }', 'filteredRoles.filter { roleSelectable(it) }']) and 'filtered.map { it.id }.toSet()' in read('ui/screens/ApiKeysScreen.kt'),
 'retained inventories reject out-of-order and revoked loader results': all('request == loadRequest &&' in read('ui/screens/' + name + '.kt') and 'AdminAccess.canFor(session,' in read('ui/screens/' + name + '.kt') for name in ['AdminsRolesScreen', 'HostsSection', 'ClientTemplatesSection']),
 'template and key creation lock the whole form during writes': all('LocalFormEnabled provides (!' in read('ui/screens/' + name + '.kt') and 'writeBlocked' in read('ui/screens/' + name + '.kt') for name in ['ClientTemplatesSection', 'ApiKeysScreen']),
 'root navigation and queued panel requests respect editor locks': 'editorPageOpen' in read('MainActivity.kt') and 'selectedTab == TAB_PANEL && panelNavigationLocked' in read('MainActivity.kt') and 'BackHandler(enabled = mainPageActive && selectedSection != null && !navigationLocked)' in read('ui/screens/PanelScreen.kt'),
 'WireGuard has the inventory refresh gesture and busy state': all(token in read('ui/screens/InfraReadSections.kt') for token in ['refreshing = refreshing', 'onRefresh = if (allowed)', 'liveAllowed']),
 'every inventory list animates item placement and entrance uniformly': all(
     'dsAnimateItem().listIntro(' in read(path) for path in [
         'ui/screens/UsersScreen.kt', 'ui/screens/NodesSection.kt',
         'ui/screens/HostsSection.kt', 'ui/screens/CoresSection.kt',
         'ui/screens/ClientTemplatesSection.kt', 'ui/screens/GroupsScreen.kt',
         'ui/screens/TemplatesScreen.kt', 'ui/screens/AdminsRolesScreen.kt',
         'ui/screens/ApiKeysScreen.kt', 'ui/screens/NodeLogsScreen.kt',
         'ui/screens/InfraReadSections.kt', 'ui/dialogs/UserDevicesDialog.kt'])
     and read('ui/screens/AdminsRolesScreen.kt').count('dsAnimateItem().listIntro(') == 2
     and 'key = { _, item -> itemKey(item) }' in read('ui/screens/InfraReadSections.kt'),
 'host and core block duplicate uncertain writes': all('current.saving || current.blocked' in read('ui/screens/' + name + '.kt') for name in ['HostEditorState', 'CoreEditorController']),

 'Groups and Templates keep shared inventory scrolling': all('InfraScrollableContent(' in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'Groups has one permission-gated floating add with scroll clearance': all(token in read('ui/screens/GroupsScreen.kt') for token in ['val showAdd = canCreate', 'visible = fabVisibility.visible && showAdd', 'Modifier.nestedScroll(fabScroll)', 'bottomPadding = if (showAdd) 156.dp', 'R.string.group_create_only_hint']) and read('ui/screens/GroupsScreen.kt').count('editing = GroupDetail(id = 0, name = "")') == 2,
 'Templates has one permission-gated floating add with scroll clearance': all(token in read('ui/screens/TemplatesScreen.kt') for token in ['val showAdd = canCreate', 'visible = fabVisibility.visible && showAdd', 'Modifier.nestedScroll(fabScroll)', 'bottomPadding = if (showAdd) 156.dp', 'R.string.tpl_create_only_hint']) and read('ui/screens/TemplatesScreen.kt').count('editing = UserTemplateItem(id = 0, name = "")') == 2,
 'group and user-template editors retain drafts and guard dirty Back': all(inventory_editor_guard(read('ui/screens/' + name + '.kt'), declaration) for name, declaration in [('GroupsScreen', 'GroupEditorPage'), ('TemplatesScreen', 'UserTemplateEditorPage')]),
 'user bulk confirmations preserve selection until successful completion': bulk_selection_guard(users, state),
 'quota gates every form field and reports permission loss back to the form': 'LocalFormEnabled provides (!busy && !writeBlocked)' in read('ui/screens/ApiKeyQuotaDialog.kt') and 'onError(context.getString(R.string.err_forbidden_panel), false)' in read('ui/screens/ApiKeysScreen.kt'),
 'long inventory editor footers share one cancel-save layout': all('InfraEditorFooter(' in read('ui/screens/' + name + '.kt') for name in ['AdminEditors', 'NodeEditorDialog', 'CoreEditorDialog', 'HostEditorDialog', 'ClientTemplatesSection', 'ApiKeysScreen']),
 'long editor errors are bounded and accessible': all('InfraEditorError(' in read('ui/screens/' + name + '.kt') for name in ['AdminEditors', 'NodeEditorDialog', 'CoreEditorDialog', 'HostEditorDialog']) and 'heightIn(max = maxHeight)' in read('ui/screens/InfraComponents.kt'),
 'user editor labels use the common form hierarchy': 'com.mrm.pgmanager.ui.screens.InfraFieldLabel(text)' in editor and 'fontSize = 11.5.sp' not in read('ui/dialogs/BulkApplyTemplateDialog.kt'),
 'settings subtitle follows the section rather than always describing appearance': all('SettingsSection.' + section + ' ->' in read('ui/screens/SettingsScreen.kt') for section in ['CONNECTION', 'APPEARANCE', 'MONITORING', 'USERS', 'DATA', 'SECURITY']),
 'group and template feedback uses common inventory banners': all('AnimatedInfraBanner(text = toast, success = true' in read('ui/screens/' + name + '.kt') and 'AnimatedInfraBanner(text = banner, success = false' in read('ui/screens/' + name + '.kt') and 'Text("×"' not in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'group and template loaders guard generations permissions and cancellation': all('request == loadRequest &&' in read('ui/screens/' + name + '.kt') and 'catch (error: kotlinx.coroutines.CancellationException)' in read('ui/screens/' + name + '.kt') and 'currentCoroutineContext().ensureActive()' in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'unreadable infrastructure inventories hide header refresh rather than offering a no-op': all('onRefresh = { if (canRead)' not in read('ui/screens/' + name + '.kt') and 'onRefresh = if (canRead)' in read('ui/screens/' + name + '.kt') for name in ['NodesSection', 'HostsSection', 'CoresSection', 'ClientTemplatesSection', 'ApiKeysScreen']),

 'tabs segments and view mode share the sliding pill': all(
     'rememberSlidingPill(' in read(path) and 'containerModifier(' in read(path)
     and 'itemModifier(' in read(path)
     for path in ['ui/components/PasarGuardComponents.kt',
                  'ui/dialogs/DialogComponents.kt',
                  'ui/screens/UsersScreenControls.kt'])
     and 'primarySurface' not in read('ui/components/PasarGuardComponents.kt')
     and 'primarySurface' not in read('ui/dialogs/DialogComponents.kt'),
 'pager-backed tab bars feed the pill the pager fraction': all(
     'pagerFraction = { pagerState.currentPage + pagerState.currentPageOffsetFraction }' in read(path)
     for path in ['ui/screens/SettingsScreen.kt', 'ui/screens/PanelSettingsScreen.kt',
                  'ui/screens/AdminsRolesScreen.kt']),
 'selection chips animate colour without changing width': all(
     'dsAnimateColor(' in read(path)
     for path in ['ui/components/PasarGuardComponents.kt', 'ui/dialogs/DialogComponents.kt',
                  'ui/screens/UsersScreenControls.kt', 'ui/screens/StatisticsScreen.kt',
                  'ui/screens/NodeLogsScreen.kt'])
     and 'fontWeight = if (selected)' not in read('ui/components/PasarGuardComponents.kt')
     and 'fontWeight = if (active' not in read('ui/dialogs/DialogComponents.kt'),
 'state crossfade is shared and leaving layers are blocked': all(
     token in read('ui/designsystem/Motion.kt') for token in [
         'fun <S> DsStateCrossfade(',
         'dsLeavingBlock(contentKey(current) != contentKey(state))',
         'fun LazyItemScope.dsStateItem()'])
     and all('DsStateCrossfade(' in read(path) for path in [
         'ui/screens/DashboardScreen.kt', 'ui/screens/StatisticsScreen.kt',
         'ui/screens/UsersScreen.kt', 'ui/screens/NodeLogsScreen.kt',
         'ui/screens/PanelSettingsScreen.kt', 'ui/screens/PanelInfraScreen.kt',
         'ui/screens/OutboundUsageCard.kt', 'ui/dialogs/UserDevicesDialog.kt'])
     and all('dsStateItem()' in read(path) for path in [
         'ui/screens/GroupsScreen.kt', 'ui/screens/TemplatesScreen.kt',
         'ui/screens/NodesSection.kt', 'ui/screens/HostsSection.kt',
         'ui/screens/CoresSection.kt', 'ui/screens/ClientTemplatesSection.kt',
         'ui/screens/AdminsRolesScreen.kt', 'ui/screens/ApiKeysScreen.kt',
         'ui/screens/InfraReadSections.kt']),
 'permission and content-to-error state swaps are instant': all(
     'instantWhen' in read(path) for path in [
         'ui/screens/DashboardScreen.kt', 'ui/screens/StatisticsScreen.kt',
         'ui/screens/NodeLogsScreen.kt', 'ui/screens/PanelSettingsScreen.kt',
         'ui/screens/PanelInfraScreen.kt', 'ui/screens/PanelScreen.kt']),
 'accordions rotate one chevron and share expand content': all(
     token in read('ui/designsystem/Motion.kt') for token in [
         'fun Modifier.dsChevronRotation(expanded: Boolean)',
         'fun DsAccordionContent(',
         'dsLeavingBlock(!expanded)'])
     and all('dsChevronRotation(' in read(path) for path in [
         'ui/dialogs/DialogComponents.kt', 'ui/dialogs/UserDetailsDialog.kt',
         'ui/screens/HostEditorControls.kt', 'ui/screens/CoreVisualEditor.kt',
         'ui/screens/NodeEditorDialog.kt', 'ui/screens/NodeLogsScreen.kt',
         'ui/screens/TemplatesScreen.kt', 'ui/screens/SettingsScreen.kt'])
     and all('ChevronUp else' not in read(path) for path in [
         'ui/dialogs/DialogComponents.kt', 'ui/dialogs/UserDetailsDialog.kt',
         'ui/screens/HostEditorControls.kt', 'ui/screens/CoreVisualEditor.kt',
         'ui/screens/NodeEditorDialog.kt', 'ui/screens/NodeLogsScreen.kt',
         'ui/screens/TemplatesScreen.kt']),
 'fab spring semantics selection and scroll accumulator': all(
     token in read('ui/components/CommonComponents.kt') for token in [
         'Animatable(0f)', 'DsAnim.bouncy()', 'dsLeavingBlock(!visible)'])
     and 'class FabScrollVisibility' in read('ui/designsystem/Motion.kt')
     and 'visible = fabVisibility.visible && ui.selectedUserIds.isEmpty()' in read('ui/screens/UsersScreen.kt')
     and all('rememberFabScrollVisibility()' in read(path) for path in [
         'ui/screens/UsersScreen.kt', 'ui/screens/GroupsScreen.kt',
         'ui/screens/TemplatesScreen.kt']),
 'branch transitions never fade account content out': all(
     token in read('MainActivity.kt') for token in [
         'DsBranchEnter(branchKey)',
         'isAppLockEnabled && !isUnlocked',
         'notificationAccountRequest',
         'logoutConfirm'])
     and 'fun DsBranchEnter(' in read('ui/designsystem/Motion.kt'),
 'core editor tabs and snackbar replacement animate': all(
     token in read('ui/screens/CoreEditorDialog.kt') for token in [
         'AnimatedContent(', 'label = "coreEditorTabs"',
         'dsLeavingBlock(tab != coreTabState)'])
     and all(token in read('ui/components/FeedbackStates.kt') for token in [
         'label = "snackbarReplacement"',
         'dsLeavingBlock(!announce || sequence != current?.first)']),
 'counters and colours animate on dashboard and statistics': all(
     # CPU percent animates inside the ring (animatedCount); the card
     # value is the core count, so no animatedFloatValue percent remains.
     'animatedBytes(' in read(path) and ('percent = cpuPercent' in read(path) or 'percent = if (s.cpuUsage.isFinite()) kotlin.math.round(cpuFraction' in read(path))
     for path in ['ui/screens/DashboardScreen.kt', 'ui/screens/StatisticsScreen.kt'])
     and 'fun animatedBytes(' in read('ui/designsystem/Motion.kt')
     and 'rememberCounterStarted()' in read('ui/designsystem/Motion.kt'),
 'settings layer blocks covered pager and nav touch and TalkBack': all(
     token in read('MainActivity.kt') for token in [
         'translationX = if (showDashboardSettings) 100_000f else 0f',
         'if (showDashboardSettings) Modifier.semantics { invisibleToUser() }'])
     and read('MainActivity.kt').count('if (showDashboardSettings) Modifier.semantics { invisibleToUser() }') == 2,
 'primary button has button role and named loading state': all(
     token in read('ui/components/CommonComponents.kt') for token in [
         'enabled = active, role = Role.Button, onClick = onClick',
         'stateDescription = loadingLabel',
         'R.string.state_loading']),
 'snackbar semantics wait for enter and block on exit': all(
     token in read('ui/components/FeedbackStates.kt') for token in [
         'transition.currentState == EnterExitState.Visible',
         'dsLeavingBlock(!announce || sequence != current?.first)']),
 'selected fills and raw semantic text use guarded colours': all(
     token not in read(path) for path, token in [
         ('ui/dialogs/DialogComponents.kt', 'if (checked) theme.accentPrimary'),
         ('ui/dialogs/DialogComponents.kt', 'if (selected) theme.accentPrimary'),
         ('ui/screens/HostListFilters.kt', 'if (selected) theme.accentPrimary'),
         ('ui/screens/StatisticsScreen.kt', 'if (selected) theme.accentPrimary'),
         ('ui/screens/UsersScreenControls.kt', 'if (selected) theme.accentPrimary'),
         ('ui/screens/InfraComponents.kt', 'color = if (enabled) theme.accentPrimary'),
         ('ui/screens/CoreVisualEditor.kt', 'color = com.mrm.pgmanager.ui.designsystem.DsSemantic.Warning'),
         ('ui/screens/PanelAdvancedSettings.kt', 'if (enabled) DsSemantic.Danger')])
     and 'primary = accentTextColor' in read('ui/theme/Theme.kt')
     and 'secondary = accentTextColor' in read('ui/theme/Theme.kt'),
 'usage chart morphs range changes in the draw phase': all(
     token in read('ui/components/UsageChart.kt') for token in [
         'morphSeries(from.values, from.xs, to.values, to.xs, p)',
         'morphCeiling(from.ceiling, to.ceiling, p)',
         'alpha = 1f - progress.value',
         'MotionPrefs.reduceMotion'])
     and 'resampleSeries' in read('ui/components/ChartScale.kt'),
}
contracts.update({
 'stage8 bulk success uses panel count, never selection size': all(token in read('data/api/PanelApi.kt') for token in ['executeBulkCount', '"affected_users"']) and 'bulkResultMessage' in users,
 'stage8 sub links copy with sensitive flag': all('copySensitiveText(' in read(path) for path in ['ui/dialogs/SubscriptionQrDialog.kt', 'ui/screens/UsersListItems.kt', 'ui/dialogs/UserDetailsDialog.kt']),
 'stage8 statistics load in parallel and freshness needs all sections': all(token in read('ui/screens/StatisticsScreen.kt') for token in ['coroutineScope {', 'sectionFailures == 0', 'retain("trafficRange")']),
 'stage8 users scroll retained across tabs': all(token in users for token in ['retain("gridState")', 'retain("compactListState")']),
 'stage8 keyboard focus visible on shared buttons': read('ui/components/CommonComponents.kt').count('collectIsFocusedAsState()') == 3,
 'stage8 jalali picker has weekday header and offset': all(token in read('ui/dialogs/ShamsiCalendarPickerDialog.kt') for token in ['R.array.jalali_weekdays', 'firstDayWeekdayOffset']),
 'stage8 hub counts fresh-only and never roles-as-admins': all(token in read('ui/screens/PanelScreen.kt') for token in ['PanelCache.isFresh(key)', 'Admins count only']),
})
for name, ok in contracts.items():
    print(('PASS' if ok else 'FAIL') + ': ' + name)
assert all(contracts.values()), 'A UX source-wiring contract failed'
print(f'{len(contracts)} source-wiring guards passed; Android integration not tested.')
