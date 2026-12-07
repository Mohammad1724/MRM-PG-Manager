# Infrastructure presentation follow-up: hosts, cores, client templates

Continues the unpushed Nodes/layout work in `MANAGE-PANEL-NODES-LAYOUT-2026-12-06.md`. Base remains merged main `9f9d466a`. All earlier local changes are retained.

## Changes

- All four inventory toolbars now share the compact total / trailing refresh-create arrangement. Generic subtitles repeating the selected tab are omitted. The common count string is named `infra_inventory_count` rather than tied to Nodes.
- Mobile Hosts, Core Configs and Client Templates use the same readable full-width detail mode introduced for Nodes: 14sp names, 13sp values, 12sp labels, wrapping lines. Leading controls render only when they actually exist; no empty grip, selection, or status-dot columns. Wide table geometry remains unchanged.
- Read-only/system template cards do not reserve checkbox space when no selection callback exists. Default and System are independent labeled Yes/No properties, not a compressed combined flag string. System-template delete permissions and all existing action callbacks are unchanged.
- Reality Scan is a full-width secondary section-tool button before core search, with a minimum 48dp target. Its availability, permission/busy gates and scan dialog are unchanged.
- The current CoreRow already did not supply a live-status dot. This is explicitly retained: no fabricated green/connected state is introduced. A symbol stored inside a user's core name is not stripped or reinterpreted.
- Host advanced filters start collapsed. Their active count and reset action remain visible while collapsed; collapsing does not clear or alter filters.
- Expanded filters keep user status, TLS/security and host enabled-state in separate named groups. Each group has an explicit Any option. Selecting disabled users does not select disabled hosts, and vice versa.
- Inbound selection opens separately inside the filter panel, with search, six initial matches and explicit incremental Show more. Selected inbound names missing from the current options are still available for removal. No horizontal filter scroller was introduced, avoiding another nested horizontal gesture surface.
- Host filter choices still use the original parent fields and unchanged local matching predicate. Only expansion booleans are saveable; inbound search is RAM-only. The component is keyed by session so account changes reset its UI state.
- The panel-variable address explanation is shorter and raised to readable body text; variable substitution semantics are unchanged.

No API contract, blind-retry behavior, modal/sheet dismissal policy, draft storage or swipe-ownership logic was changed. Existing drag callbacks, selection controls and action/permission guards remain wired.

## Regression coverage

Added `InfrastructurePresentationTest` (7 scenarios): no phantom core columns; separate default/system fields; false template flags; collapsed active filters and clear; separate user/host status; bounded/searchable inbound choices with selection retained on collapse; removable missing inbound.

Added one real-screen test to `PanelInfraScrollTest` for Reality Scan's 48dp action and position before search. Together with the previous Nodes work, there are 17 newly added Compose/Robolectric scenarios pending Android CI.

Updated the existing representative host-card compactness bound from 120dp to 144dp to account explicitly for the requested larger detail typography. Added a 13sp value-font assertion; retained existing full-text/no-overflow, baseline alignment, narrow/RTL/200%-font, menu hit-target and edit-action assertions. This is an intentional presentation contract change, not a claim of a successful runtime run.

## Validation checkpoint

- All 12 static resource/source/UX checks passed, including the 19 existing UX wiring guards.
- 10 existing Python tooling unit tests passed.
- Kotlin 1.9.24 PSI: 293 source/test files parsed, zero syntax errors; not Android type checking.
- `git diff --check` passed.

The local environment has no Android SDK. The new/existing Compose tests, Android build, actual rendered screenshots and physical-device touch/layout acceptance have **not** been run here. Run full Android CI before the eventual combined merge. Inspect English/Persian, large fonts, active drag/select states, readonly/system items and long host/template names on-device.

Per user instruction, no push, PR merge or release was performed. These changes remain local together with the Nodes fixes while further findings are collected.
