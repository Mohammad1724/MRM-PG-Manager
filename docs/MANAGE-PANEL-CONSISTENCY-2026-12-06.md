# Manage Panel consistency implementation

Status: local changes only; no push or merge. This document records implementation intent and validation limits, not device acceptance.

## Shared selection contract

Users remains the reference: a single capsule above the retained list, selected count, All/None toggle, entity actions, overflow, and explicit clear. `SelectionActionsBar` and `SelectionBarOverlay` now own presentation for Users, Nodes, Hosts, Core configs, client templates, admins, roles, and API keys. `BulkActionsBar` and `InfraBulkBar` are permission/domain adapters, not alternative designs.

- Selection is restricted to visible filtered, eligible records. Admin owner/self exclusions and built-in-role exclusions remain intact.
- Every action has a minimum 48dp target. Narrow widths and increased font scale move actions into More.
- Busy infrastructure mutations disable selection changes and action dispatch.
- Destructive operations still use the entity-specific confirmations and previews. Select All does not silently mean all server pages.
- Form multiselects (permissions, groups, tags) remain form controls, not bulk-record mutation toolbars.

## Inventory and editor consistency

- Admins/roles and API keys now use the same scrolling inventory toolbar/search/status/list arrangement as infrastructure. Admin create FABs and API miniature action tiles are replaced by common header creation and row overflow actions.
- Nodes, Hosts, and client-template advanced filters share a collapsible filter container with active count and clear available while collapsed. Underlying filter predicates remain entity-specific.
- Infrastructure tabs use stable resource IDs and omit resources without read permission. Settings/Logs retain their content-specific structure with compact headers; they are not forced into a record inventory.
- Admin inventories stay composed under editor pages instead of returning before the list, preserving list composition/position.
- Admin/role, API creation and client-template editor fields live in session-bound RAM buckets, not Bundle/disk. Dismissal/success forgets the relevant draft; session change clears buckets and cancels their scopes.
- Long editor headers share `InfraEditorHeader`; API and template whole-form save locks include fields outside the central text editor.
- Node/Core/Host and Admin/Role/API-create/template unconfirmed-write gates prevent blind repeated submissions. Leaving and explicitly reopening remains possible; the app does not claim an uncertain write was rolled back.

## Navigation and requests

- The activity editor registry reports open state; bottom navigation and notification/deep-link consumption wait for editor/shell locks.
- Manage Panel entry requests defer while locked. Infrastructure shell locks include Node, Host, Core and Template editors, with live read/write permissions.
- Host, template and Admin/Role loads use request generations, cancellation propagation, session-specific permission checks, and guarded result application. Cache invalidation handles denied responses.
- WireGuard gains common pull/header refresh and a busy state; inactive pages do not fetch just because an adjacent pager page is composed. Revocation clears rows and stale results cannot restore them.

## Regression coverage added/updated

- `SelectionActionsBarTest`: narrow RTL with increased font size, action overflow, select/clear dispatch, and busy gates.
- Host/Core state tests: unconfirmed save blocks edits/duplicate writes but allows dismissal.
- Existing infrastructure/filter presentation cases updated for explicit filter expansion.
- `check-ux-contracts.py`: 33 source-wiring guards, including shared selection, filtered pruning, navigation locks, loader guards, and uncertain-write gates.

## Validation

Executed locally:
- 12 static checks: resources, Kotlin delimiter/import/import-path/call/family/modifier/lambda/Compose API checks, contrast, widget targets, and UX source-wiring checks.
- 10 Python tooling tests.
- Kotlin PSI syntax parse of 298 source/test files: zero syntax errors.
- Bilingual resources: 2649 English / 2649 Persian entries, 2513 code references.
- `git diff --check`.

Not executed: Android compilation/type checking, Robolectric/Compose tests, emulator/device runs, screenshot comparison, or live panel network acceptance. There is no configured Android SDK in this workspace, and the available network hosts do not include Google's Android/Maven distribution endpoints. Syntax and source-wiring checks are not substitutes for these tests. The older SDK-free Users probe has a known unrelated extractor failure and is not counted as passing.

Before merge, run the Android unit-test/build workflow and manually check 320/360dp widths, RTL/LTR, 1.0/1.5/2.0 font scales, light/dark themes, keyboard/footer insets, selection overflow/confirmation flows, permission loss, account changes during requests, editor rotation and notification navigation while a dirty or saving editor is open.
