package com.mrm.pgmanager.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.PanelCleanupSettings
import com.mrm.pgmanager.data.model.PanelRuntimeSettings
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.OptionPickerDialog
import com.mrm.pgmanager.ui.components.PickerOptionRow
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsComponent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.launch
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * تبِ «پاک‌سازی» — هم‌نام و هم‌جای تبِ Cleanup پنل. فرمِ Runtime (مصرف و سلامتِ
 * نود) این‌جا نیست: در پنلِ ۵٫۶ آن‌ها تهِ صفحهٔ General اند و در اپ هم به تبِ
 * عمومی رفته‌اند تا هر تب فقط یک فرم و یک جفت دکمهٔ ذخیره داشته باشد.
 */
@Composable
internal fun CleanupSettingsTab(
    cleanup: PanelCleanupSettings,
    canEdit: Boolean,
    saving: Boolean,
    onSaveCleanup: (PanelCleanupSettings, PanelCleanupSettings) -> Unit,
    session: Session,
    onToolsBusyChange: (Boolean) -> Unit = {}
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.SectionGap)
    ) {
        CleanupSettingsForm(cleanup, canEdit, saving, onSaveCleanup)
        CleanupToolsCard(session, saving, onToolsBusyChange)
        Box(Modifier.heightIn(min = DsSpacing.Xl))
    }
}

@Composable
private fun cleanupTargetLabel(target: String): String = stringResource(
    when (target) {
        "limited" -> R.string.ps_cleanup_target_limited
        "on_hold" -> R.string.ps_cleanup_target_on_hold
        "disabled" -> R.string.ps_cleanup_target_disabled
        "inactive" -> R.string.ps_cleanup_target_inactive
        else -> R.string.ps_cleanup_target_expired
    }
)

/**
 * ابزارهای پاک‌سازیِ پنل: حذفِ کاربران بر اساس وضعیت (با پیش‌نمایش)، ریستِ
 * مصرفِ همه و پاک‌کردنِ جدول‌های مصرفِ نود. هر سه مخرب‌اند و پشتِ تأیید می‌مانند.
 */
@Composable
private fun CleanupToolsCard(
    session: Session,
    saving: Boolean,
    onBusyChange: (Boolean) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()
    // Session-bound gates: another account's permissions never authorize
    // these destructive tools for this session.
    val canDeleteUsers = AdminAccess.canFor(session, "users", "delete")
    val canResetUsage = AdminAccess.canFor(session, "users", "reset_usage")
    val canClearUsage = AdminAccess.canFor(session, "nodes", "delete")

    var target by remember(session) { mutableStateOf("expired") }
    var picker by remember(session) { mutableStateOf(false) }
    // پیش‌نمایشِ منجمد: حذف فقط شناسه‌های همین پیش‌نمایش را می‌زند.
    var preview by remember(session) { mutableStateOf<com.mrm.pgmanager.data.model.CleanupPreview?>(null) }
    // پنل برای هدفِ inactive مهلتِ expired_before را الزامی می‌خواهد؛
    // تعداد روز را کاربر می‌گوید (پیش‌فرض ۳۰، مثل دیالوگِ صفحهٔ کاربران).
    var inactiveDays by remember(session) { mutableStateOf("30") }
    var busy by remember(session) { mutableStateOf(false) }
    var notice by remember(session) { mutableStateOf<String?>(null) }
    var failure by remember(session) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(session) { mutableStateOf(false) }
    var confirmReset by remember(session) { mutableStateOf(false) }
    var clearTable by remember(session) { mutableStateOf<String?>(null) }

    // Busy cleanup tools lock shell navigation (like a settings save):
    // leaving mid-delete/reset must not strand the operation unseen.
    LaunchedEffect(busy) { onBusyChange(busy) }
    DisposableEffect(Unit) { onDispose { onBusyChange(false) } }
    // Permission revocation clears retained confirms/picker/preview.
    LaunchedEffect(canDeleteUsers, canResetUsage, canClearUsage) {
        if (!canDeleteUsers) { confirmDelete = false; picker = false; preview = null }
        if (!canResetUsage) confirmReset = false
        if (!canClearUsage) clearTable = null
    }
    if (!canDeleteUsers && !canResetUsage && !canClearUsage) return

    fun run(allowed: () -> Boolean, action: suspend () -> String) {
        if (busy || saving || !allowed()) return
        busy = true
        scope.launch {
            try {
                // Re-check at execution time, not only when the button drew.
                if (!allowed()) {
                    failure = context.getString(R.string.err_forbidden_panel)
                } else {
                    notice = action()
                    failure = null
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                busy = false
                throw error
            } catch (error: Exception) {
                val partial = error as? com.mrm.pgmanager.data.api.CleanupDeleteException
                failure = if (partial != null) {
                    context.getString(
                        R.string.us_cleanup_partial,
                        partial.deleted, partial.total,
                        partial.cause?.let { ApiErrorMapper.friendly(context, it) } ?: ""
                    )
                } else ApiErrorMapper.friendly(context, error)
            }
            busy = false
        }
    }

    // پیامِ موفقیت خودش می‌رود (و با × هم بسته می‌شود) تا کارتِ ابزارها
    // زیرِ بنرِ کهنه نماند.
    LaunchedEffect(notice) {
        if (notice != null) { kotlinx.coroutines.delay(4000); notice = null }
    }
    val locale = LocalConfiguration.current.locales[0]
    val nameSeparator = if (locale.language == "fa") "، " else ", "
    SettingsCard(title = stringResource(R.string.ps_cleanup_tools), icon = AppIcon.Delete,
        collapsible = true, collapsedSummary = cleanupTargetLabel(target)) {
        AnimatedInfraBanner(text = notice, success = true) { notice = null }
        AnimatedInfraBanner(text = failure, success = false) { failure = null }
        if (canDeleteUsers) {
            HostEditorPickerField(
                label = stringResource(R.string.ps_cleanup_delete_label),
                value = cleanupTargetLabel(target),
                enabled = !busy && !saving,
                tag = "cleanup_target",
                expanded = picker,
                onClick = { picker = true }
            )
            if (target == PanelApi.CLEANUP_INACTIVE) {
                HostEditorTextField(
                    label = stringResource(R.string.us_cleanup_inactive_days),
                    value = inactiveDays,
                    onChange = {
                        inactiveDays = com.mrm.pgmanager.utils.normalizePersianDigits(it)
                            .filter(Char::isDigit)
                        preview = null
                    },
                    enabled = !busy && !saving, keyboardType = KeyboardType.Number
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                verticalAlignment = Alignment.CenterVertically) {
                PGTextButton(
                    text = stringResource(R.string.ps_cleanup_preview),
                    enabled = !busy && !saving &&
                        (target != PanelApi.CLEANUP_INACTIVE ||
                            (inactiveDays.toIntOrNull() ?: 0) > 0),
                    modifier = Modifier.weight(0.35f),
                    onClick = {
                        preview = null
                        run({ AdminAccess.canFor(session, "users", "delete") }) {
                            val cutoff = if (target == PanelApi.CLEANUP_INACTIVE) {
                                java.time.Instant.now()
                                    .minus(
                                        (inactiveDays.toIntOrNull() ?: 30).toLong(),
                                        java.time.temporal.ChronoUnit.DAYS
                                    ).toString()
                            } else null
                            val frozen = PanelApi.cleanupPreview(session, target, cutoff)
                            preview = frozen
                            context.getString(R.string.ps_cleanup_preview_result, frozen.names.size)
                        }
                    }
                )
                OutlinedDangerPill(
                    text = stringResource(R.string.ps_cleanup_delete),
                    enabled = !busy && !saving && preview?.names?.isNotEmpty() == true,
                    modifier = Modifier.weight(0.65f),
                    onClick = { confirmDelete = true }
                )
            }
            preview?.names?.takeIf { it.isNotEmpty() }?.let { names ->
                Text(
                    names.take(12).joinToString(nameSeparator) +
                        if (names.size > 12) {
                            stringResource(R.string.us_bulk_preview_more, names.size - 12)
                        } else "",
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
            }
        }
        if (canResetUsage) {
            OutlinedDangerPill(
                text = stringResource(R.string.ps_cleanup_reset_all),
                enabled = !busy && !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = { confirmReset = true }
            )
        }
        if (canClearUsage) {
            OutlinedDangerPill(
                text = stringResource(R.string.ps_cleanup_clear_user_usage),
                enabled = !busy && !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = { clearTable = "node_user_usages" }
            )
            OutlinedDangerPill(
                text = stringResource(R.string.ps_cleanup_clear_node_usage),
                enabled = !busy && !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = { clearTable = "node_usages" }
            )
        }
        Text(stringResource(R.string.ps_cleanup_tools_hint), fontSize = DsFont.Small, color = theme.mutedColor)
    }

    if (picker) {
        // پنج گزینه جست‌وجو نمی‌خواهد — همان انتخابگرِ مشترکِ اپ.
        OptionPickerDialog(
            title = stringResource(R.string.ps_cleanup_delete_label),
            onDismiss = { picker = false }
        ) {
            PanelApi.CLEANUP_TARGETS.forEach { option ->
                PickerOptionRow(
                    label = cleanupTargetLabel(option),
                    selected = option == target
                ) { target = option; preview = null; picker = false }
            }
        }
    }
    if (confirmDelete) {
        val frozen = preview
        ConfirmActionDialog(
            title = stringResource(R.string.ps_cleanup_delete),
            message = stringResource(
                R.string.ps_cleanup_delete_confirm,
                frozen?.names?.size ?: 0, cleanupTargetLabel(target)
            ) + (frozen?.names?.takeIf { it.isNotEmpty() }?.let { names ->
                "\n\n" + names.take(12).joinToString(nameSeparator) +
                    if (names.size > 12) {
                        stringResource(R.string.us_bulk_preview_more, names.size - 12)
                    } else ""
            } ?: ""),
            confirmLabel = stringResource(R.string.ps_cleanup_delete),
            danger = true,
            confirmWord = stringResource(R.string.us_confirm_delete_word),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                if (frozen != null) {
                    run({ AdminAccess.canFor(session, "users", "delete") }) {
                        try {
                            val removed = PanelApi.deleteFrozenCleanup(session, frozen)
                            preview = null
                            context.getString(R.string.ps_cleanup_deleted_result, removed)
                        } catch (error: Exception) {
                            // Partial or failed: the frozen preview no
                            // longer matches the panel; force a re-preview.
                            preview = null
                            throw error
                        }
                    }
                }
            }
        )
    }
    if (confirmReset) {
        ConfirmActionDialog(
            title = stringResource(R.string.ps_cleanup_reset_all),
            message = stringResource(R.string.ps_cleanup_reset_confirm),
            confirmLabel = stringResource(R.string.ps_cleanup_reset_all),
            danger = true,
            onDismiss = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                run({ AdminAccess.canFor(session, "users", "reset_usage") }) {
                    PanelApi.resetAllUsersUsage(session)
                    context.getString(R.string.ps_cleanup_reset_done)
                }
            }
        )
    }
    clearTable?.let { table ->
        ConfirmActionDialog(
            title = stringResource(R.string.ps_cleanup_clear_title),
            message = stringResource(R.string.ps_cleanup_clear_confirm),
            confirmLabel = stringResource(R.string.ps_cleanup_clear_title),
            danger = true,
            onDismiss = { clearTable = null },
            onConfirm = {
                clearTable = null
                run({ AdminAccess.canFor(session, "nodes", "delete") }) {
                    PanelApi.clearUsageData(session, table)
                    context.getString(R.string.ps_cleanup_cleared_done)
                }
            }
        )
    }
}

/**
 * پیش‌نویسِ Runtime — نگه‌دارندهٔ وضعیت تا فوترِ تبِ عمومی (یک فوتر برای
 * هر دو بخش) بتواند کثیف‌بودن/اعتبارسنجی/بازگردانیِ آن را کنارِ بخشِ
 * عمومی بسنجد؛ کارت‌ها فقط نمایش‌اند ([RuntimeSettingsCards]).
 */
internal class RuntimeSettingsDraft(val base: PanelRuntimeSettings) {
    var draft by mutableStateOf(base)
    var fail by mutableStateOf(base.failThreshold.toString())
    var recover by mutableStateOf(base.recoverThreshold.toString())
    var timeout by mutableStateOf(base.probeTimeout.toString())
    var backoff by mutableStateOf(base.maxBackoff.toString())
    val dirty: Boolean get() = draft != base || fail != base.failThreshold.toString() ||
        recover != base.recoverThreshold.toString() || timeout != base.probeTimeout.toString() ||
        backoff != base.maxBackoff.toString()
    fun revert() {
        draft = base
        fail = base.failThreshold.toString(); recover = base.recoverThreshold.toString()
        timeout = base.probeTimeout.toString(); backoff = base.maxBackoff.toString()
    }
    /** نامزدِ ذخیره، یا null اگر عددها کامل/معتبر نیستند. */
    fun candidate(): PanelRuntimeSettings? {
        val f = fail.toIntOrNull(); val r = recover.toIntOrNull()
        val ti = timeout.toIntOrNull(); val b = backoff.toIntOrNull()
        if (f == null || r == null || ti == null || b == null) return null
        return draft.copy(failThreshold = f, recoverThreshold = r, probeTimeout = ti, maxBackoff = b)
            .takeIf { it.isValid() }
    }
}

@Composable
internal fun rememberRuntimeDraft(base: PanelRuntimeSettings): RuntimeSettingsDraft =
    remember(base) { RuntimeSettingsDraft(base) }

@Composable
internal fun RuntimeSettingsCards(state: RuntimeSettingsDraft, canEdit: Boolean) {
    val theme = LocalThemeState.current
    val draft = state.draft
    val usageOn = listOf(
        draft.recordNodeUsage, draft.recordNodeStats,
        draft.recordOutboundUsage, draft.resetUsageCleanChartData
    ).count { it }
    SettingsCard(title = stringResource(R.string.ps_runtime_usage), icon = AppIcon.Gauge,
        collapsible = true, collapsedSummary = "$usageOn/4") {
        SettingsSwitchRow(stringResource(R.string.ps_record_node_usage), checked = draft.recordNodeUsage, enabled = canEdit,
            onChange = { state.draft = draft.copy(recordNodeUsage = it) })
        SettingsSwitchRow(stringResource(R.string.ps_record_node_stats), subtitle = stringResource(R.string.ps_postgres_only),
            checked = draft.recordNodeStats, enabled = canEdit, onChange = { state.draft = draft.copy(recordNodeStats = it) })
        SettingsSwitchRow(stringResource(R.string.ps_record_outbound), subtitle = stringResource(R.string.ps_record_outbound_hint),
            checked = draft.recordOutboundUsage, enabled = canEdit, onChange = { state.draft = draft.copy(recordOutboundUsage = it) })
        SettingsSwitchRow(stringResource(R.string.ps_reset_chart), subtitle = stringResource(R.string.ps_reset_chart_hint),
            checked = draft.resetUsageCleanChartData, enabled = canEdit, onChange = { state.draft = draft.copy(resetUsageCleanChartData = it) })
    }
    SettingsCard(title = stringResource(R.string.ps_node_health), icon = AppIcon.Heart,
        collapsible = true, initiallyExpanded = false,
        collapsedSummary = "${state.fail}/${state.recover}") {
        AdvancedNumberField(stringResource(R.string.ps_health_fail), state.fail, canEdit) { state.fail = it }
        AdvancedNumberField(stringResource(R.string.ps_health_recover), state.recover, canEdit) { state.recover = it }
        AdvancedNumberField(stringResource(R.string.ps_health_timeout), state.timeout, canEdit) { state.timeout = it }
        AdvancedNumberField(stringResource(R.string.ps_health_backoff), state.backoff, canEdit) { state.backoff = it }
        Text(stringResource(R.string.ps_health_hint), fontSize = DsFont.Small, color = theme.mutedColor)
        SettingsSwitchRow(stringResource(R.string.ps_stop_nodes), checked = draft.stopNodesOnShutdown, enabled = canEdit,
            onChange = { state.draft = draft.copy(stopNodesOnShutdown = it) })
    }
}

@Composable
private fun CleanupSettingsForm(
    base: PanelCleanupSettings,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelCleanupSettings, PanelCleanupSettings) -> Unit
) {
    var draft by remember(base) { mutableStateOf(base) }
    var expired by remember(base) { mutableStateOf(base.expiredUsersRetentionDays?.toString().orEmpty()) }
    var history by remember(base) { mutableStateOf(base.usageHistoryRetentionDays?.toString().orEmpty()) }
    var nodeStats by remember(base) { mutableStateOf(base.nodeStatsRetentionDays?.toString().orEmpty()) }
    var hourly by remember(base) { mutableStateOf(base.usageRollupHourlyAfterDays?.toString().orEmpty()) }
    var halfDay by remember(base) { mutableStateOf(base.usageRollupHalfDayAfterDays?.toString().orEmpty()) }
    var daily by remember(base) { mutableStateOf(base.usageRollupDailyAfterDays?.toString().orEmpty()) }
    var error by remember(base) { mutableStateOf(false) }
    var pending by remember(base) { mutableStateOf<PanelCleanupSettings?>(null) }
    val fields = listOf(expired, history, nodeStats, hourly, halfDay, daily)
    val initial = listOf(base.expiredUsersRetentionDays, base.usageHistoryRetentionDays, base.nodeStatsRetentionDays,
        base.usageRollupHourlyAfterDays, base.usageRollupHalfDayAfterDays, base.usageRollupDailyAfterDays)
        .map { it?.toString().orEmpty() }
    val dirty = draft != base || fields != initial
    val theme = LocalThemeState.current

    LaunchedEffect(draft, fields) { error = false }
    SettingsCard(title = stringResource(R.string.ps_cleanup_title), icon = AppIcon.Storage,
        collapsible = true,
        collapsedSummary = expired.ifBlank { stringResource(R.string.ps_field_keep_forever) }) {
        Text(stringResource(R.string.ps_cleanup_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
        AdvancedNumberField(stringResource(R.string.ps_cleanup_expired), expired, canEdit, stringResource(R.string.ps_field_keep_forever)) { expired = it; error = false }
        SettingsSwitchRow(stringResource(R.string.ps_cleanup_limited), checked = draft.includeLimitedUsers, enabled = canEdit,
            onChange = { draft = draft.copy(includeLimitedUsers = it) })
        AdvancedNumberField(stringResource(R.string.ps_cleanup_history), history, canEdit, stringResource(R.string.ps_field_keep_forever)) { history = it; error = false }
        AdvancedNumberField(stringResource(R.string.ps_cleanup_nodes), nodeStats, canEdit, stringResource(R.string.ps_field_keep_forever)) { nodeStats = it; error = false }
        Text(stringResource(R.string.ps_rollup_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
        AdvancedNumberField(stringResource(R.string.ps_rollup_hourly), hourly, canEdit, stringResource(R.string.ps_field_keep_forever)) { hourly = it; error = false }
        AdvancedNumberField(stringResource(R.string.ps_rollup_half_day), halfDay, canEdit, stringResource(R.string.ps_field_keep_forever)) { halfDay = it; error = false }
        AdvancedNumberField(stringResource(R.string.ps_rollup_daily), daily, canEdit, stringResource(R.string.ps_field_keep_forever)) { daily = it; error = false }
    }
    AdvancedFooter(dirty, canEdit, saving, error, R.string.ps_cleanup_invalid, tab = "cleanup",
        onRevert = {
            draft = base; expired = initial[0]; history = initial[1]; nodeStats = initial[2]
            hourly = initial[3]; halfDay = initial[4]; daily = initial[5]; error = false
        },
        onSave = {
            if (fields.any { it.isNotBlank() && it.toIntOrNull() == null }) error = true
            else {
                val candidate = draft.copy(
                    expiredUsersRetentionDays = expired.toIntOrNull(), usageHistoryRetentionDays = history.toIntOrNull(),
                    nodeStatsRetentionDays = nodeStats.toIntOrNull(), usageRollupHourlyAfterDays = hourly.toIntOrNull(),
                    usageRollupHalfDayAfterDays = halfDay.toIntOrNull(), usageRollupDailyAfterDays = daily.toIntOrNull()
                )
                error = !candidate.isValid()
                if (!error) pending = candidate
            }
        })
    pending?.let { candidate ->
        ConfirmActionDialog(
            title = stringResource(R.string.ps_cleanup_confirm_title),
            message = stringResource(R.string.ps_cleanup_confirm),
            confirmLabel = stringResource(R.string.ps_save),
            danger = true,
            onDismiss = { pending = null },
            onConfirm = { pending = null; onSave(base, candidate) }
        )
    }
}

@Composable
private fun AdvancedNumberField(
    label: String,
    value: String,
    enabled: Boolean,
    placeholder: String = "",
    onChange: (String) -> Unit
) {
    if (!enabled) SettingsInfoRow(label, value.ifBlank { "—" })
    else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        InfraFieldLabel(label)
        CompactGlassField(value = value, onValueChange = { onChange(it.trim()) }, placeholder = placeholder, keyboardType = KeyboardType.Number)
    }
}

@Composable
private fun AdvancedFooter(
    dirty: Boolean,
    canEdit: Boolean,
    saving: Boolean,
    error: Boolean,
    errorRes: Int,
    tab: String? = null,
    onRevert: () -> Unit,
    onSave: () -> Unit
) {
    // Callers pass canEdit=false while saving; the footer must stay with a
    // loading save button, not vanish or flash the read-only note.
    val editable = canEdit || saving
    TrackSettingsDraft(dirty && editable, tab)
    val theme = LocalThemeState.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        AnimatedInfraBanner(text = if (error) stringResource(errorRes) else null, success = false)
        if (!editable) Text(stringResource(R.string.ps_readonly), fontSize = DsFont.Small, color = theme.mutedColor)
        if (editable) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically) {
            PGTextButton(text = stringResource(R.string.ps_revert), onClick = onRevert,
                enabled = dirty && !saving, modifier = Modifier.weight(0.35f))
            PGPrimaryButton(text = stringResource(R.string.ps_save), onClick = onSave,
                enabled = dirty && !saving, loading = saving, modifier = Modifier.weight(0.65f))
        }
    }
}

/** کپسولِ خطرِ دورخط‌دار — ابزارهای پاک‌سازی مخرب‌اند ولی نباید مثل CTA پُر دیده شوند. */
@Composable
private fun OutlinedDangerPill(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val color = if (enabled) theme.dangerTextColor else theme.mutedColor.copy(alpha = 0.5f)
    Box(
        modifier.heightIn(min = DsComponent.ButtonCompact).clip(DsRadius.Full)
            .border(BorderStroke(DsBorder.Hairline, color.copy(alpha = 0.55f)), DsRadius.Full)
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = DsSpacing.Xl),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}
