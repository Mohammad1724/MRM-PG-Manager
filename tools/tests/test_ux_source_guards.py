"""Mutation checks for source heuristics; these do NOT execute Android behavior."""
import sys
import unittest
from pathlib import Path

TOOLS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS))
from ux_source_guards import (user_editor_guard, covered_page_guard,
                              inventory_editor_guard, bulk_selection_guard)

ROOT = TOOLS.parent / 'app/src/main/java/com/mrm/pgmanager'
read = lambda path: (ROOT / path).read_text()


class UXSourceGuardTests(unittest.TestCase):
    def assert_mutations_rejected(self, check, source, mutations):
        self.assertTrue(check(source), 'Current source must satisfy the guard')
        for old, new in mutations:
            with self.subTest(removed=old):
                self.assertIn(old, source, 'Mutation must modify real source')
                self.assertFalse(check(source.replace(old, new, 1)))

    def test_user_editor_detects_missing_busy_dirty_or_back_wiring(self):
        source = read('ui/dialogs/UserEditorDialog.kt')
        self.assert_mutations_rejected(user_editor_guard, source, [
            ('if (!saving) { if (isDirty)', 'if (true) { if (isDirty)'),
            ('if (isDirty) discardConfirm = true', 'if (false) discardConfirm = true'),
            ('AppEditorPage(onBack = requestDismiss', 'AppEditorPage(onBack = dismissDraft'),
            ('onClose = requestDismiss', 'onClose = dismissDraft'),
        ])
        self.assertTrue(user_editor_guard(source.replace(', key = "user-editor"', '')))
        self.assertTrue(user_editor_guard(source.replace('onBack = requestDismiss', 'onBack =\n requestDismiss')))

    def test_host_detects_visible_accessible_or_unguarded_covered_layer(self):
        source = read('ui/components/EditorPageHost.kt')
        self.assert_mutations_rejected(covered_page_guard, source, [
            ('alpha = if (covered) 0f else 1f', 'alpha = 1f'),
            ('translationX = if (covered) COVERED_OFFSCREEN_PX else 0f', 'translationX = 0f'),
            ('if (covered) Modifier.semantics { invisibleToUser() }', 'if (covered) Modifier'),
            ('BackHandler(enabled = covered) { registry.back() }', 'BackHandler(enabled = covered) {}'),
            ('top.back.value.invoke()', 'Unit'),
        ])

    def test_inventory_editor_checks_only_editor_not_details_dialog(self):
        for name, declaration in [('GroupsScreen', 'GroupEditorPage'),
                                  ('TemplatesScreen', 'UserTemplateEditorPage')]:
            with self.subTest(screen=name):
                source = read('ui/screens/' + name + '.kt')
                check = lambda text: inventory_editor_guard(text, declaration)
                self.assert_mutations_rejected(check, source, [
                    ('if (saving) return', 'if (false) return'),
                    ('if (snapshot != baseline) confirmDiscard = true', 'if (false) confirmDiscard = true'),
                    ('onBack = ::requestDismiss', 'onBack = onDismiss'),
                    ('editorMemory.retain("baseline")', 'editorMemory.retain("changed")'),
                ])
                self.assertTrue(check('AppDialog(onDismissRequest = onDismiss) {}\n' + source))
                self.assertFalse(check(source + '\nAppDialog(onDismissRequest = onDismiss) {}'))

    def test_bulk_selection_requires_success_account_guard_and_both_snapshots(self):
        users = read('ui/screens/UsersScreen.kt')
        state = read('ui/screens/UsersUiState.kt')
        check = lambda text: bulk_selection_guard(users, text)
        self.assert_mutations_rejected(check, state, [
            ('removeFromSelection(selectionToClear)', 'clearSelection()'),
            ('selectedUserIds = selectedUserIds - ids', 'selectedUserIds = emptySet()'),
            ('selectedRows = selectedRows - ids', 'selectedRows = emptyMap()'),
            ('}.onSuccess {\n                if (store.read() != session) return@launch\n                removeFromSelection(selectionToClear)',
             '}.onFailure { removeFromSelection(selectionToClear)'),
        ])
        self.assertFalse(bulk_selection_guard(users.replace('busy = ui.actionBusy || ui.waitingAction', 'busy = false'), state))


if __name__ == '__main__':
    unittest.main()
