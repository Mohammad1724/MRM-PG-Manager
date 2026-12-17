package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.utils.DateLogic
import java.time.LocalDate

/**
 * Pure decision logic for the users screen's major-defect fixes, kept out of
 * the composables so each rule is unit-testable without a device.
 */

/**
 * Status the panel itself resolves for an enabled user
 * (`_resolve_enabled_user_status` in the panel): an already-expired or
 * already-limited user does NOT become "active" when enabled, and a user
 * with a pending on-hold duration goes back to on_hold. The optimistic
 * preview must say the same, or the row flashes Active for a dead user
 * until the silent refresh corrects it.
 */
internal fun optimisticEnabledStatus(user: PanelUser, nowMillis: Long = System.currentTimeMillis()): String {
    val expireMillis = DateLogic.parseOnlineAtMillis(user.expire)
    val expired = when {
        expireMillis != null -> expireMillis <= nowMillis
        else -> (DateLogic.remainingDays(user.expire) ?: 0L) < 0L
    }
    if (expired) return "expired"
    if (user.dataLimit > 0L && user.usedTraffic >= user.dataLimit) return "limited"
    if (user.onHoldExpireDuration != null) return "on_hold"
    return "active"
}

/**
 * A retained template selection is only valid while that template still
 * exists in the freshly loaded list. A deleted template (or a selection
 * made before the list arrived, when it was still empty) reconciles to
 * the first available template, or to nothing when there are none.
 */
internal fun reconciledTemplateSelection(
    selectedId: Int?,
    templates: List<UserTemplateItem>
): Int? =
    if (selectedId != null && templates.any { it.id == selectedId }) selectedId
    else templates.firstOrNull()?.id

/** Apply/Create-from-template is only offered for a template that exists now. */
internal fun templateSelectionUsable(
    selectedId: Int?,
    templates: List<UserTemplateItem>,
    loading: Boolean,
    loadFailed: Boolean
): Boolean =
    !loading && !loadFailed && selectedId != null && templates.any { it.id == selectedId }

/**
 * What happens to used traffic when a template is applied. The panel
 * resets usage only when the template's own `reset_usages` is true;
 * expiry/limit reset either way, so a renewal template with
 * `reset_usages=false` silently kept the old usage. The apply UI
 * therefore offers its own reset toggle (default on) and must state
 * the outcome honestly: [UNKNOWN] when the panel did not report
 * `reset_usages` (e.g. a `read_simple` picker entry) and the admin
 * did not ask for the extra reset.
 */
internal enum class TemplateUsageResetOutcome { RESETS, KEEPS, UNKNOWN }

internal fun templateApplyUsageResetOutcome(
    templateResetUsages: Boolean?,
    resetUsageRequested: Boolean
): TemplateUsageResetOutcome = when {
    templateResetUsages == true || resetUsageRequested ->
        TemplateUsageResetOutcome.RESETS
    templateResetUsages == false -> TemplateUsageResetOutcome.KEEPS
    else -> TemplateUsageResetOutcome.UNKNOWN
}

/**
 * True when the app must reset usage itself after a successful apply:
 * the admin asked for it and the template does not already reset
 * (unknown counts as not resetting — a duplicate reset of an
 * already-zero usage is harmless, a skipped one is the defect).
 */
internal fun templateApplyNeedsExtraUsageReset(
    templateResetUsages: Boolean?,
    resetUsageRequested: Boolean
): Boolean = resetUsageRequested && templateResetUsages != true

/**
 * The panel's bulk endpoints report how many users they actually
 * touched. A reported count below the selection (including zero)
 * means the apply/reset did not cover everyone picked, so the caller
 * must surface an error instead of recording a completed renewal.
 * A null count means the panel reported none; the successful HTTP
 * response is then the only evidence and is accepted, matching
 * `executeBulkCount`'s contract.
 */
internal fun templateApplyCountAccepted(reportedCount: Int?, selectedCount: Int): Boolean =
    selectedCount > 0 && (reportedCount == null || reportedCount >= selectedCount)

/**
 * Bulk amount (add days / add data) may only run against a known, non-zero
 * affected count from the panel's dry-run preview. Zero means nobody would
 * change; unknown (-1), still-loading or not-yet-loaded means we cannot
 * honestly tell the admin who is affected, so Apply stays disabled.
 */
internal fun bulkAmountApplicable(
    parsedAmount: Double?,
    targetCount: Int,
    previewCount: Int?,
    previewLoading: Boolean,
    busy: Boolean
): Boolean =
    parsedAmount != null && targetCount > 0 && !previewLoading &&
        previewCount != null && previewCount > 0 && !busy

/**
 * Header counts come from the panel's stats. When stats failed (or have not
 * arrived), the downloaded page is NOT the total: fall back to the local
 * count only when the local list is known to be the complete, unfiltered
 * user list; otherwise the count is unknown and renders as a dash.
 */
internal fun headerCountValue(panelValue: Int?, localValue: Int, localComplete: Boolean): Int? =
    panelValue ?: if (localComplete) localValue else null

/**
 * Offsets a silent refresh must fetch to cover every row already loaded.
 * The old single request capped at 600 rows and silently dropped the tail
 * of a longer list; chunking keeps the whole loaded window.
 */
internal fun usersRefreshOffsets(loadedCount: Int, chunkSize: Int = PAGE_SIZE * 10): List<Int> {
    val target = maxOf(loadedCount, PAGE_SIZE)
    return (0 until target step chunkSize).toList()
}

/** A calendar-picked expiry on/before today is an explicit expired/today date, never "unlimited". */
internal fun pickedExpireIsPast(isoDate: String?, today: LocalDate = LocalDate.now()): Boolean {
    val date = isoDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return false
    return date.isBefore(today)
}

internal fun pickedExpireIsToday(isoDate: String?, today: LocalDate = LocalDate.now()): Boolean {
    val date = isoDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return false
    return date == today
}
