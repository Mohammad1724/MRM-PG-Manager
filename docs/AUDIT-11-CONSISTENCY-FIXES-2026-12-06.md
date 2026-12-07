# Audit-11 consistency fixes — 6 December 2026

Status: local changes only; **no push or merge**. This document records what was changed and the validation boundary. It is not device acceptance.

## Corrected findings

1. **Groups / User Templates inventory, creation and page editors**
   - `GroupsScreen` and `TemplatesScreen` now use the same retained inventory scaffold as comparable inventories: compact outer `PGScreenHeader`, common `InfraScrollableContent`, common `InfraSectionHeader`, permission-aware search and status states.
   - Creation and editing are module-internal pages (`GroupEditorPage`, `UserTemplateEditorPage`) mounted through `EditorPageHost` and the shared `EditorPageScaffold`.
   - Editor drafts live in session-bound RAM buckets. A dirty Back asks for discard confirmation; saving locks the form; failure keeps the page and draft visible for repair.
   - Success forgets the matching editor draft and refreshes silently.

2. **Users bulk confirmations and busy lock**
   - Selection is no longer cleared before an operation starts. `runAction(selectionToClear = ...)` subtracts only affected ids after a confirmed successful operation.
   - `actionsInFlight` / `actionBusy` gate row selection and the selection capsule during writes.
   - Cancelled confirmations, failed writes and cancellations preserve the selection and release the busy gate.

3. **API quota whole-form save lock and permission-loss callbacks**
   - `ApiKeyQuotaDialog` uses `LocalFormEnabled provides (!busy && !writeBlocked)` around every form field and switch.
   - The save callback is `(String, Boolean)` so permission loss and uncertain writes are reported to the form instead of closing silently.
   - Successful quota saves close the editor even when read permission has been revoked; failed update permission reports back to the form.

4. **Unified editor footers**
   - `InfraEditorFooter` (Cancel 0.35 / primary 0.65) is now used by Admin/Role, Node, Core, Host, Client Template, API-key create and API-key quota editors.
   - Delete actions, when present, sit above the footer without changing Cancel/Save weights.

5. **Unified form labels and font tokens**
   - `InfraFieldLabel` is the common label component across Groups, Templates, API keys and client-template forms.
   - Field labels use the application font tokens rather than isolated caption-sized text.

6. **Sub-48dp interactive controls**
   - Identified direct touch targets were raised to at least 48dp: close controls, note/device/plan rows, calendar day cells, settings toggles, statistics rows, segment tabs, filter/active-filter chips, group/template list rows, outline buttons, dropdown menu items, bulk-action chips, user-editor access tabs and snackbar action/dismiss controls.
   - Existing shared controls already enforce the 48dp floor where applicable.
   - Only non-interactive 36dp visual tiles that remain inside a larger clickable row were intentionally left unchanged; the touchable parent is at least 48dp.

7. **Compact headers, tabs and Settings subtitle**
   - Compact `PGScreenHeader` usage is consistent across Manage Panel inventories.
   - App Settings subtitle follows the active `SettingsSection`: connection, appearance, monitoring, users, data or security.
   - Bilingual section-hint strings were added for the five sections that did not yet have a section-specific hint.

8. **Groups / Templates header and search scroll pattern**
   - Groups and Templates use the same scroll viewport, sticky section header, refresh, count and search placement as comparable inventories.
   - Analytical pages were not forced into record lists; their content-specific structure remains unchanged.

9. **Shared feedback banners and errors**
   - Groups and Templates use `InfraBanner` for success and non-blocking failure.
   - Long editor errors use bounded `InfraEditorError` with a polite live region; Host keeps its own maximum error height while using the same component.

10. **Safe Groups / Templates asynchronous loading**
   - Both loaders use request generations (`loadRequest`), propagate cancellation, call `ensureActive()`, and re-check live permissions before applying results.
   - Revoked or out-of-order results cannot overwrite newer lists; denied loads clear stale rows and cache entries.

11. **Unauthorized Refresh**
   - Header refresh is permission-gated. When read permission is absent, refresh is not offered as a no-op; the inventory shows the permission/empty state instead.

## Files of note

- `ui/screens/GroupsScreen.kt`, `ui/screens/TemplatesScreen.kt`: retained inventory and page-editor migration.
- `ui/screens/AdminEditors.kt`: shared `EditorPageScaffold`.
- `ui/screens/InfraComponents.kt`: shared scroll viewport, section header, banners, footer, label, bounded error.
- `ui/components/EditorPageHost.kt`: retained activity-tree editor host.
- `ui/screens/UsersScreen.kt`, `UsersScreenDialogs.kt`, `UsersUiState.kt`: selection retention and shared busy lock.
- `ui/screens/ApiKeyQuotaDialog.kt`, `ApiKeysScreen.kt`: quota lock and callback contract.
- `ui/components/SelectionActionsBar.kt`: shared Users-style selection capsule.
- `ui/screens/SettingsScreen.kt` and `values{,-fa}/strings.xml`: section-correct Settings subtitle and hints.
- Touch-target standardization: `ui/components/PasarGuardComponents.kt`, `ui/components/CommonComponents.kt`, `ui/components/FeedbackStates.kt`, `ui/dialogs/NodeOrderDialog.kt`, `ui/dialogs/UserEditorDialog.kt`, `ui/screens/CoreVisualEditor.kt`, `ui/screens/UsersScreenControls.kt`, `ui/screens/{GroupsScreen,TemplatesScreen}.kt`.

## Validation executed locally

- 12 static checks: resources, Kotlin delimiter/import/import-path/call/family/modifier/lambda/Compose API checks, contrast, widget targets, and UX source-wiring contracts.
- 10 Python tooling tests.
- Kotlin PSI syntax parse of 299 source/test files: zero syntax errors.
- 42 SDK-free regression assertions/scenarios.
- `git diff --check`.

## Validation not executed

Android compilation/type checking, Robolectric/Compose test execution, emulator/device runs, screenshot comparison and live panel network acceptance were not run. This workspace has no configured Android SDK, and the available network hosts do not include Android/Maven distribution endpoints. Static and SDK-free checks are not substitutes for Android tests or manual device acceptance.

Before merge, run the Android unit-test/build workflow and manually check narrow/short windows, RTL/LTR, font scales, light/dark themes, keyboard and footer insets, selection/confirmation flows, permission loss during requests, editor rotation and notification navigation while a dirty or saving editor is open.
