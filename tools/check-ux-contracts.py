#!/usr/bin/env python3
"""Small source-wiring guards. These are NOT behavior/Android tests."""
from pathlib import Path
import re
root = Path(__file__).resolve().parents[1] / 'app/src/main/java/com/mrm/pgmanager'
read = lambda p: (root / p).read_text()
users = read('ui/screens/UsersScreen.kt')
state = read('ui/screens/UsersUiState.kt')
dialogs = read('ui/screens/UsersScreenDialogs.kt')
editor = read('ui/dialogs/UserEditorDialog.kt')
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
 'editor prevents dismissal while saving': 'SheetValue.Hidden || !saving' in editor and 'if (!saving)' in editor,
 'unconfirmed editor writes cannot be blindly retried': 'editorSaving || editorWriteUnconfirmed' in state and '!saveBlocked' in editor,
 'server random names have no fake client preview controls': 'if (!useTemplate || pattern.sequential)' in bulk and 'ux_server_random_names' in bulk,
 'both duration forms validate and offer visible unlimited control': all('FormDuration.isValidDays(days)' in text and 'R.string.us_filter_no_expire' in text for text in [editor, bulk]),
 'both free-text note fields explicitly request a text keyboard': 'AppIcon.Note, keyboardType = KeyboardType.Text' in bulk and 'KeyboardType.Text' in read('ui/dialogs/BulkApplyTemplateDialog.kt'),
 'stats cache cannot bypass an unloaded realtime resource': '(canNodeStats && !nodeStatsLoaded)' in read('ui/screens/StatisticsScreen.kt'),
 'calendar confirmation is bounded to the displayed month': 'd.coerceIn(1, daysInMonth)' in read('ui/dialogs/ShamsiCalendarPickerDialog.kt'),
 'settings save replaces only the submitted section and locks editing': 'withSavedSection(fresh, section)' in settings and 'LocalFormEnabled provides !saving' in settings and 'if (saving ||' in settings,
 'retention selector preserves lower supported choices': 'keepValues.indexOf(backupKeep).takeIf { it >= 0 } ?: 2' in advanced,
 'automatic backup needs durable destination access and fails visibly otherwise': 'backupDestinationReady(context, backupFolderUri)' in advanced and 'R.string.ux_backup_not_ready' in read('work/BackupWorker.kt'),
 'all user notification producers include non-secret account identity and user id': all('targetSession = session' in line and 'targetUserId =' in line for p in root.rglob('*.kt') if p.name != 'NotificationHelper.kt' for line in p.read_text().splitlines() if 'targetUsername =' in line),
 'notification consumer resolves immutable id instead of username search': 'PanelApi.user(session, PanelUser(link.userId' in users and 'link.belongsTo(session)' in users,
 'retained drafts do not use Bundle or disk persistence': all(token not in read('ui/screens/SessionMemory.kt') for token in ['SavedStateHandle(', 'Bundle(', 'File(', 'SharedPreferences(']),
}
for name, ok in contracts.items():
    print(('PASS' if ok else 'FAIL') + ': ' + name)
assert all(contracts.values()), 'A UX source-wiring contract failed'
print(f'{len(contracts)} source-wiring guards passed; Android integration not tested.')
