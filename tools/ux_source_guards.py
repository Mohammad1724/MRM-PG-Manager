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
        'funrequestExit(closeSheet:Boolean){if(saving||revokeBusy)returnif(isDirty()){discardClosesSheet=closeSheetdiscardConfirm=true}elsefinishDismiss(closeSheet)}',
        'detailsExit?.requestReturn={currentRequestDismiss()}',
        'saving||revokeBusy->false', 'isDirty()->{discardClosesSheet=false;discardConfirm=true;false}',
        'sheetState.closeNow()',
        'requestExit(closeSheet=true)', 'finishDismiss(discardClosesSheet)',
        'onClose=requestDismiss', 'closeEnabled=!saving&&!revokeBusy', 'page=detailsExit!=null',
    ))


def covered_page_guard(source):
    text = compact(source)
    return all(token in text for token in (
        'alpha=if(covered)0felse1f',
        'translationX=if(covered)COVERED_OFFSCREEN_PXelse0f',
        'if(covered)Modifier.semantics{invisibleToUser()}',
        'PredictiveBackHandler(enabled=covered){events->',
        'registry.back()',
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
    # Animated close wiring: the sheet guard reads the live draft at
    # tap time (saving veto, dirty -> discard dialog), X/Cancel route
    # through requestClose so the guard is asked exactly once, and
    # onSheetDismiss is pure caller removal after the exit. Discard
    # confirm and save success close via closeNow (no guard re-ask).
    return all(token in text for token in (
        baseline,
        'saving->false',
        'draftSnapshot()!=baseline->{confirmDiscard=true',
        'funrequestDismiss(){', 'sheetState.requestClose()',
        'EditorPageScaffold(', 'onBack=::requestDismiss',
        'onSheetDismiss=onDismiss',
    )) and text.count('sheetState.closeNow()') >= 2 and 'AppDialog(' not in text


def bulk_selection_guard(users, state):
    text = compact(state)
    return (
        'ui.selectedUserIds=emptySet();ui.pendingBulk' not in compact(users)
        and 'busy=ui.actionBusy||ui.waitingAction' in compact(users)
        and 'funremoveFromSelection(ids:Set<Long>){if(ids.isEmpty())return' in text
        and 'selectedUserIds=selectedUserIds-ids' in text
        and 'selectedRows=selectedRows-ids' in text
        and re.search(
            r'\}\.onSuccess\{result->if\(store.read\(\)!=session\)return@launch'
            r'valresultNotification=resultMessage\?\.invoke\(result\)'
            r'removeFromSelection\(selectionToClear\)', text
        ) is not None
    )
