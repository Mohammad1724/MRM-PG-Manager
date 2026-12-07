# In-activity editor navigation (local, unpublished)

This extends the local Nodes/infrastructure presentation changes without reverting the merged Manage Panel shell. No push, PR, merge or release was performed.

## Presentation contract

`EditorPageHost`, installed inside MainActivity's authenticated/unlocked content and keyed to the session, presents editor content in the activity tree. It does not create a Dialog window or a full-height bottom sheet. A page occupies the activity viewport with status/navigation/IME padding; its body scrolls independently from its actions.

The underlying shell and covered parent pages stay composed to preserve owner state, list positions and parent drafts, but are transparent, excluded from accessibility, blocked from focus entry and covered by a full-size pointer-consuming page surface. The Manage Panel title, tab strip and main bottom navigation are therefore not drawn while editing; they are not re-enabled as a workaround. Page-local CompositionLocals (theme, direction, density, form/host-variable context and feedback depth) are carried into the page surface. A top-of-stack Back handler invokes the owner's current guarded callback. Registry entries unregister on disposal; replacing the session or leaving the unlocked branch disposes the host.

This is a lightweight presentation stack, not persistent navigation. Sensitive drafts are not written to Bundles, saved-state handles or disk by this change. Small choices/calendars and destructive/discard confirmations remain transient windows.

## Migrated views

- Admin and Role editor scaffold: root page rather than content below the Manage Panel header/tabs; existing busy/dirty guards reused.
- User editor: activity page with mirrored Back affordance; same retained field state, dirty confirmation, saving and write-unconfirmed gates. Obsolete sheet restoration removed.
- User device management: page, guarded Back/close while forgetting or resetting devices, fixed action area and scrollable device list. Conflicting delete/reset operations are prevented both at controls and in callbacks.
- Host and Node editors: pages rather than draggable sheets, preserving validation, local help/choice dialogs, save-state locks, secure Node content, field errors and measured footers. No drag handles or sheet-dismiss animations.
- Client Template content editor: page with remaining height allocated to its scrolling form.
- Core editor, JSON and Outbound/Rule/Balancer/DNS item frames: same root page presentation. Inbound migrated from sheet to that stack. Item snapshot/restore and dirty confirmation remain; raw JSON now also confirms an abandoned dirty draft.
- API Key creation: multi-field page; guarded dirty/busy Back and existing short quota/reveal/confirmation windows retained.

Legacy `*Dialog`/`*Sheet` function names are retained to avoid unnecessary call-site churn; the migrated functions no longer use those window types.

## User details return path

The details owner remains composed while its sheet is conditionally absent during editing, template selection, notes preview, QR preview or device management. Its ScrollState is hoisted outside those conditionals. Notes editing still routes to the same user editor, not a second notes form; readonly viewers cannot use its edit action.

A successful edit/template application clears the committed editor/template draft, closes that subflow, retains the selected user and details owner, increments a commit version and refreshes user details. A refresh failure after a successful write is reported as such rather than asking the user to repeat the write. Initial/commit refreshes use one keyed effect so a superseded user refresh cannot overwrite a later commit result. Returning from device management refreshes the device preview. Failed/unconfirmed writes retain the editor and its existing retry restrictions.

## Coverage and validation

Added `EditorPageHostTest` with five Compose/Robolectric scenarios:

1. Full-viewport page hides shell semantics and restores the same composed base.
2. Nested Back returns to the parent first without recreating its remembered draft.
3. Back reads updated busy/dirty callbacks without dropping the page.
4. Session replacement disposes sensitive page content.
5. Caller RTL context and a 48dp mirrored Back target survive page presentation.

Existing Host and Core editor Compose tests now mount the activity page host. Host tests replace sheet/drag assertions with no-drag, dirty system Back, busy system Back and page action assertions. Existing short-screen/RTL/large-font/footer assertions remain.

Updated `check-ux-contracts.py`: the former sheet-specific saving assertion now checks page Back routing through the dirty/busy guard; five additional source-wiring checks cover page migration, retained/hidden shell, context/disposal, suspended details/scroll and successful-save return. These 24 assertions are source checks, not behavioral tests.

Local checkpoint:

- 12 static resource/source checks pass (including 24 UX source-wiring assertions).
- 10 Python tooling unit tests pass.
- Kotlin 1.9.24 PSI parses 295 source/test files with zero syntax errors. This is **not** Android type checking or a build.
- `git diff --check` passes.

There is no Android SDK/toolchain available locally. The five new page-host tests and modified Host/Core tests have **not been executed**. No APK, rendered-screen or physical-device acceptance is claimed. The prior 17 added layout tests are also still pending Android CI.

## Required pre-merge acceptance

Run Android compilation/unit tests before publishing the combined patch. On a real phone verify:

- Admin and Role show only their own title/Back/form/actions; no Manage Panel title, tabs or bottom nav. Back without changes returns directly; dirty Back/cancel asks once; canceling discard retains the draft.
- User list → details → editor → cancel/discard/success returns to the same user's details at its prior scroll. Success displays fresh fields. Refresh failure is not mistaken for failed save. Failed/unconfirmed writes retain the form and do not allow blind duplicate writes.
- Details → devices/template/notes/QR never leaves an underlying open sheet; returning restores details. Notes edit uses the user editor. Device deletion/reset cannot be left or overlapped while in flight.
- Host/Node/Client Template/API Key pages have no drag affordance. Test LTR/RTL, large text, long errors and keyboard open on a short viewport: actions stay in bounds and the form scrolls.
- Nested Core item/JSON pages hide the parent; Back closes only the top page. Item discard restores the snapshot; raw JSON discard/cancel retains or drops only the JSON draft as chosen.
- Screen-reader traversal and hardware-keyboard focus do not reach covered shell/page controls. Short pickers/calendars/confirmations remain usable above the current page.
- Account switch, app lock/session expiration and write-in-flight safeguards still work; no previous-account form flashes. Confirm previous Nodes/Hosts/Core/Templates visual fixes, row selection, wide tables and reordering have not regressed.
