package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.PanelCleanupSettings
import com.mrm.pgmanager.data.model.PanelRuntimeSettings
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGDangerButton
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGSingleChoiceDialog
import com.mrm.pgmanager.ui.designsystem.DsFont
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
    session: Session
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.SectionGap)
    ) {
        CleanupSettingsForm(cleanup, canEdit, saving, onSaveCleanup)
        CleanupToolsCard(session)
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
private fun CleanupToolsCard(session: Session) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()
    val canDeleteUsers = AdminAccess.can("users", "delete")
    val canResetUsage = AdminAccess.can("users", "reset_usage")
    val canClearUsage = AdminAccess.can("nodes", "delete")
    if (!canDeleteUsers && !canResetUsage && !canClearUsage) return

    var target by remember(session) { mutableStateOf("expired") }
    var picker by remember(session) { mutableStateOf(false) }
    var preview by remember(session) { mutableStateOf<List<String>?>(null) }
    var busy by remember(session) { mutableStateOf(false) }
    var notice by remember(session) { mutableStateOf<String?>(null) }
    var failure by remember(session) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(session) { mutableStateOf(false) }
    var confirmReset by remember(session) { mutableStateOf(false) }
    var clearTable by remember(session) { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> String) {
        busy = true
        scope.launch {
            try {
                notice = action()
                failure = null
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                failure = ApiErrorMapper.friendly(context, error)
            }
            busy = false
        }
    }

    SettingsCard(title = stringResource(R.string.ps_cleanup_tools), icon = AppIcon.Storage) {
        notice?.let { InfraBanner(text = it, success = true) }
        failure?.let { InfraBanner(text = it, success = false) { failure = null } }
        if (canDeleteUsers) {
            HostEditorPickerField(
                label = stringResource(R.string.ps_cleanup_delete_label),
                value = cleanupTargetLabel(target),
                enabled = !busy,
                tag = "cleanup_target",
                expanded = picker,
                onClick = { picker = true }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGSecondaryButton(
                    text = stringResource(R.string.ps_cleanup_preview),
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        preview = null
                        run {
                            val names = PanelApi.expiredUsernames(session, target)
                            preview = names
                            context.getString(R.string.ps_cleanup_preview_result, names.size)
                        }
                    }
                )
                PGDangerButton(
                    text = stringResource(R.string.ps_cleanup_delete),
                    enabled = !busy && !preview.isNullOrEmpty(),
                    modifier = Modifier.weight(1f),
                    onClick = { confirmDelete = true }
                )
            }
            preview?.takeIf { it.isNotEmpty() }?.let { names ->
                Text(
                    names.take(5).joinToString("، ") + if (names.size > 5) " …" else "",
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
            }
        }
        if (canResetUsage) {
            PGDangerButton(
                text = stringResource(R.string.ps_cleanup_reset_all),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = { confirmReset = true }
            )
        }
        if (canClearUsage) {
            PGDangerButton(
                text = stringResource(R.string.ps_cleanup_clear_user_usage),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = { clearTable = "node_user_usages" }
            )
            PGDangerButton(
                text = stringResource(R.string.ps_cleanup_clear_node_usage),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = { clearTable = "node_usages" }
            )
        }
        Text(stringResource(R.string.ps_cleanup_tools_hint), fontSize = DsFont.Small, color = theme.mutedColor)
    }

    if (picker) {
        PGSingleChoiceDialog(
            title = stringResource(R.string.ps_cleanup_delete_label),
            searchLabel = stringResource(R.string.ps_cleanup_delete_label),
            choices = PanelApi.CLEANUP_TARGETS.map {
                com.mrm.pgmanager.ui.components.PGChoiceOption(it, cleanupTargetLabel(it))
            },
            selected = target,
            onDismiss = { picker = false },
            onSelect = { target = it; preview = null; picker = false },
            tag = "cleanup_target_picker"
        )
    }
    if (confirmDelete) {
        ConfirmActionDialog(
            title = stringResource(R.string.ps_cleanup_delete),
            message = stringResource(R.string.ps_cleanup_delete_confirm, preview?.size ?: 0, cleanupTargetLabel(target)),
            confirmLabel = stringResource(R.string.ps_cleanup_delete),
            danger = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                run {
                    val removed = PanelApi.deleteExpiredUsers(session, target)
                    preview = null
                    context.getString(R.string.ps_cleanup_deleted_result, removed)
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
                run {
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
                run {
                    PanelApi.clearUsageData(session, table)
                    context.getString(R.string.ps_cleanup_cleared_done)
                }
            }
        )
    }
}

@Composable
internal fun RuntimeSettingsForm(
    base: PanelRuntimeSettings,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelRuntimeSettings, PanelRuntimeSettings) -> Unit
) {
    var draft by remember(base) { mutableStateOf(base) }
    var fail by remember(base) { mutableStateOf(base.failThreshold.toString()) }
    var recover by remember(base) { mutableStateOf(base.recoverThreshold.toString()) }
    var timeout by remember(base) { mutableStateOf(base.probeTimeout.toString()) }
    var backoff by remember(base) { mutableStateOf(base.maxBackoff.toString()) }
    var error by remember(base) { mutableStateOf(false) }
    var pending by remember(base) { mutableStateOf<PanelRuntimeSettings?>(null) }
    val dirty = draft != base || fail != base.failThreshold.toString() ||
        recover != base.recoverThreshold.toString() || timeout != base.probeTimeout.toString() ||
        backoff != base.maxBackoff.toString()
    val theme = LocalThemeState.current

    SettingsCard(title = stringResource(R.string.ps_runtime_usage), icon = AppIcon.Gauge) {
        SettingsSwitchRow(stringResource(R.string.ps_record_node_usage), checked = draft.recordNodeUsage, enabled = canEdit,
            onChange = { draft = draft.copy(recordNodeUsage = it) })
        SettingsSwitchRow(stringResource(R.string.ps_record_node_stats), subtitle = stringResource(R.string.ps_postgres_only),
            checked = draft.recordNodeStats, enabled = canEdit, onChange = { draft = draft.copy(recordNodeStats = it) })
        SettingsSwitchRow(stringResource(R.string.ps_record_outbound), subtitle = stringResource(R.string.ps_record_outbound_hint),
            checked = draft.recordOutboundUsage, enabled = canEdit, onChange = { draft = draft.copy(recordOutboundUsage = it) })
        SettingsSwitchRow(stringResource(R.string.ps_reset_chart), subtitle = stringResource(R.string.ps_reset_chart_hint),
            checked = draft.resetUsageCleanChartData, enabled = canEdit, onChange = { draft = draft.copy(resetUsageCleanChartData = it) })
    }
    SettingsCard(title = stringResource(R.string.ps_node_health), icon = AppIcon.Tune) {
        AdvancedNumberField(stringResource(R.string.ps_health_fail), fail, canEdit) { fail = it; error = false }
        AdvancedNumberField(stringResource(R.string.ps_health_recover), recover, canEdit) { recover = it; error = false }
        AdvancedNumberField(stringResource(R.string.ps_health_timeout), timeout, canEdit) { timeout = it; error = false }
        AdvancedNumberField(stringResource(R.string.ps_health_backoff), backoff, canEdit) { backoff = it; error = false }
        Text(stringResource(R.string.ps_health_hint), fontSize = DsFont.Small, color = theme.mutedColor)
        SettingsSwitchRow(stringResource(R.string.ps_stop_nodes), checked = draft.stopNodesOnShutdown, enabled = canEdit,
            onChange = { draft = draft.copy(stopNodesOnShutdown = it) })
    }
    AdvancedFooter(dirty, canEdit, saving, error, R.string.ps_runtime_invalid,
        onRevert = {
            draft = base
            fail = base.failThreshold.toString(); recover = base.recoverThreshold.toString()
            timeout = base.probeTimeout.toString(); backoff = base.maxBackoff.toString(); error = false
        },
        onSave = {
            val f = fail.toIntOrNull(); val r = recover.toIntOrNull()
            val t = timeout.toIntOrNull(); val b = backoff.toIntOrNull()
            if (f == null || r == null || t == null || b == null) error = true
            else {
                val candidate = draft.copy(failThreshold = f, recoverThreshold = r, probeTimeout = t, maxBackoff = b)
                error = !candidate.isValid()
                if (!error && !base.resetUsageCleanChartData && candidate.resetUsageCleanChartData) pending = candidate
                else if (!error) onSave(base, candidate)
            }
        })
    pending?.let { candidate ->
        ConfirmActionDialog(
            title = stringResource(R.string.ps_reset_chart),
            message = stringResource(R.string.ps_reset_chart_confirm),
            confirmLabel = stringResource(R.string.ps_save),
            danger = true,
            onDismiss = { pending = null },
            onConfirm = { pending = null; onSave(base, candidate) }
        )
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

    SettingsCard(title = stringResource(R.string.ps_cleanup_title), icon = AppIcon.Storage) {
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
    AdvancedFooter(dirty, canEdit, saving, error, R.string.ps_cleanup_invalid,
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
    onRevert: () -> Unit,
    onSave: () -> Unit
) {
    TrackSettingsDraft(dirty && canEdit)
    val theme = LocalThemeState.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        if (error) InfraBanner(text = stringResource(errorRes), success = false)
        if (!canEdit) Text(stringResource(R.string.ps_readonly), fontSize = DsFont.Small, color = theme.mutedColor)
        if (canEdit) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            PGSecondaryButton(text = stringResource(R.string.ps_revert), onClick = onRevert,
                enabled = dirty && !saving, modifier = Modifier.weight(1f))
            PGPrimaryButton(text = stringResource(R.string.ps_save), onClick = onSave,
                enabled = dirty && !saving, loading = saving, modifier = Modifier.weight(1f))
        }
    }
}
