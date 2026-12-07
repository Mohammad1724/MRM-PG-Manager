# Manage Panel / Nodes presentation fixes

Base: merged `main` at `9f9d466a0f8c84fffd67bd71ec1bbf9533fd3517`.
Scope: the user's annotated Manage Panel / Nodes screenshot; presentation and filter clarity, not navigation or API behaviour.

## Screenshot findings addressed

| Area | Change |
| --- | --- |
| Oversized Manage Panel header | Opt-in compact, unboxed header; omit the repeated section-list subtitle. Settings keeps its 48dp touch target with a quieter icon surface. Other screen headers retain their default appearance. |
| Repeated Nodes heading | Hide the infrastructure page header only when embedded in the Manage Panel shell. Preserve the standalone header/back action. |
| Misnamed infrastructure entry | Rename it to Infrastructure / زیرساخت; correct the standalone subtitle to list Nodes, Core Configs, WireGuard, Hosts and Client Templates. |
| Disconnected section controls | Replace the repeated Nodes title/count badge and generic hint with a compact total; anchor refresh/create at the trailing edge. Reconnect All is an explicit full-width secondary action, retaining its confirmation and busy state. |
| Ambiguous status filters | Add an explicit selected All statuses state, 48dp filter targets and selected semantics. Keep status options together in a wrapping status-only group. |
| Orphan All cores chip | Give the core picker a separate full-width labeled control. Clear filters resets both groups. A selected core missing from the latest list is identified by ID rather than falsely displayed as All cores. |
| Empty leading space in node card | Mobile node cards no longer reserve a 48dp reorder slot when the grip is inactive. Metadata aligns to the full card gutter instead of the leading controls column. Active drag handles, selection, menus and permission gates are preserved. |
| Tiny, compressed metadata | Mobile node names use 14sp; detail values 13sp and labels 12sp, with wrapping line heights. The opt-in layout keeps other infrastructure cards on their existing defaults. |
| Ambiguous traffic line | Separate labeled version, used traffic, lifetime, upload and download rows replace the compressed icon-only summary. Keep technical values LTR inside either layout direction; preserve the limit/progress calculation. |

The colored status dot and text status are retained as complementary signals; status is not communicated by color alone. No filtering/API write logic, cache ownership, sheet geometry, draft retention or swipe-ownership code was changed.

## Regression coverage added

`NodePresentationTest` adds 7 scenarios: narrow LTR details; RTL with 1.5x font scaling; status All/individual selection with separate core control; clearing both filter groups; missing selected-core labeling; compact header/settings hit target; selection not triggering edit.

`PanelInfraScrollTest` adds 2 scenarios on the real screen: embedded mode omits only the duplicate header; a single node's metadata starts at the card gutter instead of a reserved reorder column. Existing standalone header/scroll tests remain in place.

## Validation

- Twelve resource/source/UX checks passed, including the 19 existing UX wiring guards.
- Ten existing Python tooling tests passed.
- Kotlin 1.9.24 PSI: 291 production/test files, zero syntax errors (not Android type checking).
- `git diff --check` passed.

The 9 new Robolectric/Compose scenarios have **not** been executed locally: this environment has no Android SDK. No APK build, rendered before/after screenshot or real-device verification is claimed. Run the full Android CI suite, including the existing swipe regression tests, before merging; check the rendered layout on a device in Persian/English and with enlarged fonts before release.

Changes are local; no push, PR merge or release was performed for this layout task.
