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
 'stats cache cannot bypass an unloaded realtime resource': '(canNodeStats && !nodeStatsLoaded)' in read('ui/screens/StatisticsScreen.kt'),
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
 'all bulk inventories share the Users overlay placement': all('SelectionBarOverlay(' in read('ui/screens/' + name + '.kt') for name in ['UsersScreen', 'NodesSection', 'HostsSection', 'CoresSection', 'ClientTemplatesSection', 'AdminsRolesScreen', 'ApiKeysScreen']),
 'selection actions preserve minimum targets and narrow-screen overflow': all(token in read('ui/components/SelectionActionsBar.kt') for token in ['heightIn(min = 48.dp)', 'actions.drop(capacity)', 'enabled = !busy', 'liveRegion = LiveRegionMode.Polite']),
 'admin role and key selections prune to the filtered eligible records': all(token in read('ui/screens/AdminsRolesScreen.kt') for token in ['filteredAdmins.filter { adminSelectable(it) }', 'filteredRoles.filter { roleSelectable(it) }']) and 'filtered.map { it.id }.toSet()' in read('ui/screens/ApiKeysScreen.kt'),
 'retained inventories reject out-of-order and revoked loader results': all('request == loadRequest &&' in read('ui/screens/' + name + '.kt') and 'AdminAccess.canFor(session,' in read('ui/screens/' + name + '.kt') for name in ['AdminsRolesScreen', 'HostsSection', 'ClientTemplatesSection']),
 'template and key creation lock the whole form during writes': all('LocalFormEnabled provides (!' in read('ui/screens/' + name + '.kt') and 'writeBlocked' in read('ui/screens/' + name + '.kt') for name in ['ClientTemplatesSection', 'ApiKeysScreen']),
 'root navigation and queued panel requests respect editor locks': 'editorPageOpen' in read('MainActivity.kt') and 'selectedTab == TAB_PANEL && panelNavigationLocked' in read('MainActivity.kt') and 'BackHandler(enabled = mainPageActive && selectedSection != null && !navigationLocked)' in read('ui/screens/PanelScreen.kt'),
 'WireGuard has the inventory refresh gesture and busy state': all(token in read('ui/screens/InfraReadSections.kt') for token in ['refreshing = refreshing', 'onRefresh = if (allowed)', 'liveAllowed']),
 'host and core block duplicate uncertain writes': all('current.saving || current.blocked' in read('ui/screens/' + name + '.kt') for name in ['HostEditorState', 'CoreEditorController']),

 'Groups and Templates keep shared inventory scrolling': all('InfraScrollableContent(' in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'Groups has one permission-gated floating add with scroll clearance': all(token in read('ui/screens/GroupsScreen.kt') for token in ['val showAdd = canRead && canCreate', 'if (showAdd) PGFAB(', 'Modifier.nestedScroll(fabScroll)', 'bottomPadding = if (showAdd) 156.dp']) and read('ui/screens/GroupsScreen.kt').count('editing = GroupDetail(id = 0, name = "")') == 1,
 'Templates has one permission-gated floating add with scroll clearance': all(token in read('ui/screens/TemplatesScreen.kt') for token in ['val showAdd = canRead && canCreate', 'if (showAdd) PGFAB(', 'Modifier.nestedScroll(fabScroll)', 'bottomPadding = if (showAdd) 156.dp']) and read('ui/screens/TemplatesScreen.kt').count('editing = UserTemplateItem(id = 0, name = "")') == 1,
 'group and user-template editors retain drafts and guard dirty Back': all(inventory_editor_guard(read('ui/screens/' + name + '.kt'), declaration) for name, declaration in [('GroupsScreen', 'GroupEditorPage'), ('TemplatesScreen', 'UserTemplateEditorPage')]),
 'user bulk confirmations preserve selection until successful completion': bulk_selection_guard(users, state),
 'quota gates every form field and reports permission loss back to the form': 'LocalFormEnabled provides (!busy && !writeBlocked)' in read('ui/screens/ApiKeyQuotaDialog.kt') and 'onError(context.getString(R.string.err_forbidden_panel), false)' in read('ui/screens/ApiKeysScreen.kt'),
 'long inventory editor footers share one cancel-save layout': all('InfraEditorFooter(' in read('ui/screens/' + name + '.kt') for name in ['AdminEditors', 'NodeEditorDialog', 'CoreEditorDialog', 'HostEditorDialog', 'ClientTemplatesSection', 'ApiKeysScreen']),
 'long editor errors are bounded and accessible': all('InfraEditorError(' in read('ui/screens/' + name + '.kt') for name in ['AdminEditors', 'NodeEditorDialog', 'CoreEditorDialog', 'HostEditorDialog']) and 'heightIn(max = maxHeight)' in read('ui/screens/InfraComponents.kt'),
 'user editor labels use the common form hierarchy': 'com.mrm.pgmanager.ui.screens.InfraFieldLabel(text)' in editor and 'fontSize = 11.5.sp' not in read('ui/dialogs/BulkApplyTemplateDialog.kt'),
 'settings subtitle follows the section rather than always describing appearance': all('SettingsSection.' + section + ' ->' in read('ui/screens/SettingsScreen.kt') for section in ['CONNECTION', 'APPEARANCE', 'MONITORING', 'USERS', 'DATA', 'SECURITY']),
 'group and template feedback uses common inventory banners': all('InfraBanner(it, success = true)' in read('ui/screens/' + name + '.kt') and 'InfraBanner(it, success = false)' in read('ui/screens/' + name + '.kt') and 'Text("×"' not in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'group and template loaders guard generations permissions and cancellation': all('request == loadRequest &&' in read('ui/screens/' + name + '.kt') and 'catch (error: kotlinx.coroutines.CancellationException)' in read('ui/screens/' + name + '.kt') and 'currentCoroutineContext().ensureActive()' in read('ui/screens/' + name + '.kt') for name in ['GroupsScreen', 'TemplatesScreen']),
 'unreadable infrastructure inventories hide header refresh rather than offering a no-op': all('onRefresh = { if (canRead)' not in read('ui/screens/' + name + '.kt') and 'onRefresh = if (canRead)' in read('ui/screens/' + name + '.kt') for name in ['NodesSection', 'HostsSection', 'CoresSection', 'ClientTemplatesSection', 'ApiKeysScreen']),

}
for name, ok in contracts.items():
    print(('PASS' if ok else 'FAIL') + ': ' + name)
assert all(contracts.values()), 'A UX source-wiring contract failed'
print(f'{len(contracts)} source-wiring guards passed; Android integration not tested.')
