# Manage Panel: horizontal navigation ownership

Base reviewed: `main` at `83401bd4f48174c287c7223c023c18c7253c56c3` (PR #14).

## Intended interaction

- A body swipe changes only the innermost available tab pager (infrastructure, panel settings, admins/roles).
- Reaching either end of those tabs does **not** move to another Manage Panel entry or main-app page.
- Manage Panel entries are selected using their own tab bar. Main-app destinations use the bottom navigation while in Manage Panel. Swiping the tab-bar row still scrolls that row to reveal more tab buttons.
- Entries without an inner pager (API keys/logs) do not change sections on a body swipe.
- Outside Manage Panel, existing main-page swipe navigation remains available.
- Dirty panel settings, saves in progress and open inline editors retain their existing navigation protections. Swiping between settings sections is still permitted when dirty, but not while saving.

## Changes

1. Disable touch scrolling on the Manage Panel shell pager, retaining its tab-button animation and stable entry keys.
2. Disable main-pager user scrolling when the requested or settled main destination is Manage Panel. Using `settledPage`, rather than `currentPage`, avoids disabling a gesture halfway through an incoming main-page swipe. Swiping is re-enabled only after a button-driven exit settles.
3. Replace the competing shell selection/restore effects with one keyed by available entry IDs, resolved permissions and deep-link nonce. It restores the stable entry ID and then only observes idle selections; settling a page no longer triggers an imperative scroll back. Interruptible deep-link motion runs in a child job so a user tap cannot cancel the subsequent selection observer.
4. Use one pending navigation job per tab pager. A newer tap cancels the previous destination, including a return to the starting page. Acquiring a navigation lock cancels motion and snaps back to the last settled page, avoiding a half-visible form. Root tab requests also always honour their latest destination, even when it currently matches `currentPage` during an animation.
5. Prevent inactive, precomposed tab bars from requesting `bringIntoView`. Those requests can otherwise relocate ancestor pagers even when user scrolling is disabled. Gate both the single-row and wrapped tab-bar variants on `LocalPageActive`.
6. Add the missing `kotlinx.coroutines.flow.collect` import in the existing node-log follow-scroll observer. This was a pre-existing static-validation failure on the reviewed main tree.

Shared modal-sheet geometry, dismissal thresholds, write retry policy and draft storage are not changed.

## Regression tests added (not yet executed on Android)

`TabPagerNavigationTest` (6 scenarios): rapid taps returning to the start; reversal during animation; lock/unlock; cancellation and full-page alignment on lock; inactive tab bars not relocating their parent; main-pager entry/exit swipe policy.

`PanelSwipeNavigationTest` (4 scenarios): real shell + infrastructure body gestures in LTR and RTL, including both ends and an entry without inner tabs; stable entry selection after permission-based reindexing; consume-once deep links followed by normal tab navigation. The shell is enclosed in a lightweight outer-pager harness using the production swipe policy. Caches are seeded; no live panel is used.

## Validation actually performed

- All 12 resource/source/UX wiring gates passed, including 19 UX wiring assertions.
- 10 existing Python tooling unit tests passed.
- Kotlin 1.9.24 PSI parsed 290 production/test files with zero syntax errors. This is **not** Android type checking.
- `git diff --check` passed.
- The older SDK-free `tools/run-ux-regressions.py` cannot currently compile its extracted loader probe: its generated `UsersProbe` omits `preserveHwidCounts`. Reproduced the identical failure from an untouched archive of `origin/main`; not introduced by these navigation changes. The unrelated probe was not modified.

No Android SDK/dependency environment is available locally. No claim is made that the new Robolectric/Compose tests, Android compilation or APK build passed. Run the Android CI suite before merging and test touch behaviour on a real device before release.

## Device acceptance before release

- Persian RTL and English LTR: ordinary, fast and reversed drags; extra drags at both ends.
- Scroll a long tab-bar row without changing the content selection accidentally.
- Rapidly tap different shell/inner tabs, including returning to the starting tab mid-animation.
- Edit panel settings, move among its internal sections, save/discard, and confirm outer navigation unlocks as before. Do not lose drafts.
- Open/close core/admin editors; confirm no background page moves and controls work again after closing.
- Open a node-log deep link repeatedly and after manual navigation.
- Switch accounts and change permissions; confirm no previous-account editor/data is shown.
- Enter and leave Manage Panel using bottom navigation; confirm main-page swipes still work outside it.

No remote branch push, PR merge or release was performed for this fix.
