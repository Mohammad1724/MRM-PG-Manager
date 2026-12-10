"""Narrow source-wiring checks, not a Kotlin parser or behavior tests.

Keep checks scoped to the owning declaration. Mutation tests document which
missing protections these heuristics can detect. Android tests remain required.
"""
import re


def compact(source):
    return re.sub(r'\s+', '', source)


def user_editor_guard(source):
    text = compact(source)
    return all(token in text for token in (
        'funrequestExit(closeSheet:Boolean){if(saving)returnif(isDirty()){discardClosesSheet=closeSheetdiscardConfirm=true}elsefinishDismiss(closeSheet)}',
        'detailsExit?.requestReturn={currentRequestDismiss()}',
        'saving->false', 'isDirty()->{requestExit(closeSheet=false);false}',
        'requestExit(closeSheet=true)', 'finishDismiss(discardClosesSheet)',
        'onClose=requestDismiss', 'closeEnabled=!saving', 'page=detailsExit!=null',
    ))


def covered_page_guard(source):
    text = compact(source)
    return all(token in text for token in (
        'alpha=if(covered)0felse1f',
        'translationX=if(covered)COVERED_OFFSCREEN_PXelse0f',
        'if(covered)Modifier.semantics{invisibleToUser()}',
        'BackHandler(enabled=covered){registry.back()}',
        'valtop=entries.lastOrNull()?:return',
        'top.back.value.invoke()',
    ))


def inventory_editor_guard(source, declaration):
    # Details dialogs elsewhere in the file are intentionally outside this scope.
    parts = source.split('internal fun ' + declaration + '(', 1)
    if len(parts) != 2:
        return False
    text = compact(parts[1])
    baseline = 'editorMemory.retain("baseline"){draftSnapshot()}'
    live_snapshot = (
        'funrequestDismiss(){if(saving)returnvalsnapshot=draftSnapshot()'
        in compact(re.sub(r"//[^\n]*", "", parts[1]))
    )
    return live_snapshot and all(token in text for token in (
        baseline,
        'funrequestDismiss(){if(saving)return',
        'if(snapshot!=baseline)confirmDiscard=trueelseonDismiss()',
        'EditorPageScaffold(', 'onBack=::requestDismiss',
    )) and 'AppDialog(' not in text


def bulk_selection_guard(users, state):
    text = compact(state)
    return (
        'ui.selectedUserIds=emptySet();ui.pendingBulk' not in compact(users)
        and 'busy=ui.actionBusy||ui.waitingAction' in compact(users)
        and 'funremoveFromSelection(ids:Set<Long>){if(ids.isEmpty())return' in text
        and 'selectedUserIds=selectedUserIds-ids' in text
        and 'selectedRows=selectedRows-ids' in text
        and re.search(
            r'\}\.onSuccess\{if\(store.read\(\)!=session\)return@launch'
            r'removeFromSelection\(selectionToClear\)', text
        ) is not None
    )
