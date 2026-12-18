package com.mrm.pgmanager.ui.screens

import android.content.Context
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.animation.core.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.pgFieldSurface
import com.mrm.pgmanager.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.roundToInt
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserFilter
import com.mrm.pgmanager.data.model.ViewMode
import com.mrm.pgmanager.data.model.UserEditorValues
import com.mrm.pgmanager.data.model.UserSort
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.model.UserPeriodRecord
import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.dialogs.*
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.GlassShape
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.ThemeState
import com.mrm.pgmanager.utils.DateLogic
import com.mrm.pgmanager.utils.JalaliCalendar
import com.mrm.pgmanager.utils.lastSeenText
import com.mrm.pgmanager.utils.lastSeenShort
import com.mrm.pgmanager.utils.formatBytes
import com.mrm.pgmanager.utils.NotificationHelper
import com.mrm.pgmanager.utils.PoollandEventOverrides
import com.mrm.pgmanager.utils.PoollandSaleKind
import com.mrm.pgmanager.utils.PoollandSalesRecorder
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.temporal.ChronoUnit

import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.DsElevation
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsTileRadius


/* ──────────────────────────────────────────────────────────────────────────
 *  دیالوگ‌های صفحهٔ کاربران — فاز ۱.۳ نقشه راه UX (تفکیک `UsersScreen.kt`).
 *
 *  stateها و منطق در `UsersUiState`؛ اینجا فقطِ ترکیبِ پنجره‌ها/ورقه‌ها مانده.
 *  رفتار عیناً همانِ قبلِ تفکیک است.
 * ────────────────────────────────────────────────────────────────────────── */

@Composable
fun DebtorEditDialog(
    user: PanelUser,
    existing: DebtorInfo?,
    currency: String = stringResource(R.string.us_currency),
    onDismiss: () -> Unit,
    onSave: (amount: Long, notes: String) -> Unit,
    onClear: () -> Unit
) {
    AppDialog(onDismissRequest = onDismiss, paneTitle = stringResource(if (existing != null) R.string.us_debt_edit_title else R.string.us_debt_add_title, user.username)) {
        DebtorEditContent(user, existing, currency, onDismiss, onSave, onClear)
    }
}

@Composable
internal fun DebtorEditContent(
    user: PanelUser,
    existing: DebtorInfo?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (amount: Long, notes: String) -> Unit,
    onClear: () -> Unit
) {
    val theme = LocalThemeState.current
    var amountText by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    val amountInteraction = remember { MutableInteractionSource() }
    val notesInteraction = remember { MutableInteractionSource() }
    val amountFocused by amountInteraction.collectIsFocusedAsState()
    val notesFocused by notesInteraction.collectIsFocusedAsState()
    val amountLabel = stringResource(R.string.us_debt_amount_hint)
    val notesLabel = stringResource(R.string.us_debt_note_hint)
    val amountLong = com.mrm.pgmanager.utils.normalizePersianDigits(amountText).filter { it.isDigit() }.toLongOrNull() ?: 0L
    Box(Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.dialogBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl).padding(DsSpacing.Dialog)) {
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
            Text(if (existing != null) stringResource(R.string.us_debt_edit_title, user.username) else stringResource(R.string.us_debt_add_title, user.username), fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
            if (existing != null) {
                Text(stringResource(R.string.us_debt_marked_at, java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(existing.markedAt))), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
            if (existing != null && existing.userId == 0L) {
                Text(stringResource(R.string.us_debt_legacy_identity), fontSize = DsFont.Caption, color = theme.warningTextColor)
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).pgFieldSurface(theme, amountFocused).padding(horizontal = DsSpacing.FieldHorizontal, vertical = DsSpacing.Xs), contentAlignment = Alignment.CenterStart) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
                    Text(currency, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.mutedColor)
                    androidx.compose.foundation.text.BasicTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val n = com.mrm.pgmanager.utils.normalizePersianDigits(raw)
                            amountText = n.filter { c -> c.isDigit() }
                        },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        interactionSource = amountInteraction,
                        cursorBrush = SolidColor(theme.inkColor),
                        textStyle = TextStyle(color = theme.inkColor, fontSize = DsFont.BaseLg, fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr),
                        modifier = Modifier.weight(1f).semantics { contentDescription = amountLabel },
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (amountText.isEmpty()) Text(amountLabel, color = theme.tertiaryColor, fontSize = DsFont.Body)
                                inner()
                            }
                        }
                    )
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 120.dp).pgFieldSurface(theme, notesFocused).padding(horizontal = DsSpacing.FieldHorizontal, vertical = DsSpacing.Xs), contentAlignment = Alignment.CenterStart) {
                androidx.compose.foundation.text.BasicTextField(
                    value = notes,
                    onValueChange = { notes = it.take(200) },
                    singleLine = false,
                    interactionSource = notesInteraction,
                    cursorBrush = SolidColor(theme.inkColor),
                    textStyle = TextStyle(color = theme.inkColor, fontSize = DsFont.Body),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = notesLabel },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (notes.isEmpty()) Text(notesLabel, color = theme.tertiaryColor, fontSize = DsFont.Caption)
                            inner()
                        }
                    }
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGSecondaryButton(stringResource(R.string.us_cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
                if (existing != null) {
                    PGPrimaryButton(stringResource(R.string.us_debt_settle), onClick = { onClear() }, modifier = Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(1f))
                }
            }
            PGPrimaryButton(
                text = if (existing != null) stringResource(R.string.us_debt_save) else stringResource(R.string.us_debt_mark),
                enabled = amountLong > 0L,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSave(amountLong, notes) }
            )
        }
    }
}

/**
 * دیالوگِ «پاک‌سازیِ کاربرانِ بی‌فعال» — **PasarGuard v5.5**.
 *
 * چرا تعداد روز می‌پرسیم: پنل برای `target=inactive` فیلترِ `expired_before` را
 * **الزامی** کرده است (آخرین فعالیت قبل از این لحظه). ادمین به‌جای تاریخِ خام،
 * «چند روز بی‌فعالیتی» می‌گوید و همین‌جا به ISO-8601 تبدیل می‌شود؛ همان مقداری که
 * فهرست با آن گرفته شده در state نگه داشته می‌شود تا تأییدِ حذف دقیقاً همان مجموعه
 * را هدف بگیرد.
 */
@Composable
private fun InactiveCleanupDialog(ui: UsersUiState, session: Session) {
    val context = ui.context
    val theme = LocalThemeState.current
    val scope = ui.scope
    var days by remember { mutableStateOf("30") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val daysLabel = stringResource(R.string.us_cleanup_inactive_days)
    val invalidMsg = stringResource(R.string.us_cleanup_inactive_invalid)
    AppDialog(onDismissRequest = { if (!loading) ui.inactiveCleanupOpen = false }, paneTitle = stringResource(R.string.us_cleanup_inactive_title)) {
        Column(
            Modifier.fillMaxWidth().imePadding().clip(DsRadius.Xxl).background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
        ) {
            Text(
                stringResource(R.string.us_cleanup_inactive_title),
                fontSize = DsFont.Headline, fontWeight = FontWeight.ExtraBold, color = theme.inkColor
            )
            Text(stringResource(R.string.us_cleanup_inactive_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
            Text(daysLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.mutedColor)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).pgFieldSurface(theme, focused)
                    .padding(horizontal = DsSpacing.FieldHorizontal, vertical = DsSpacing.Xs),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = days,
                    onValueChange = { raw ->
                        // ارقامِ فارسی هم پذیرفته می‌شوند (کیبوردِ پیش‌فرضِ فارسی).
                        days = com.mrm.pgmanager.utils.normalizePersianDigits(raw).filter(Char::isDigit)
                        error = null
                    },
                    interactionSource = interaction,
                    cursorBrush = SolidColor(theme.inkColor),
                    textStyle = TextStyle(color = theme.inkColor, fontSize = DsFont.Base, fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = daysLabel },
                    enabled = !loading
                )
            }
            error?.let { Text(it, fontSize = DsFont.Caption, color = theme.dangerTextColor, fontWeight = FontWeight.Medium) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                PGSecondaryButton(
                    stringResource(R.string.re_cancel),
                    onClick = { if (!loading) ui.inactiveCleanupOpen = false },
                    modifier = Modifier.weight(1f)
                )
                PGPrimaryButton(
                    text = if (loading) stringResource(R.string.refresh) else stringResource(R.string.us_cleanup_inactive_apply),
                    icon = AppIcon.Search,
                    enabled = !loading,
                    onClick = {
                        val n = days.toIntOrNull()?.takeIf { it > 0 }
                        if (n == null) { error = invalidMsg; return@PGPrimaryButton }
                        loading = true
                        error = null
                        scope.launch {
                            val cutoff = java.time.Instant.now()
                                .minus(n.toLong(), java.time.temporal.ChronoUnit.DAYS)
                                .toString()
                            runCatching { PanelApi.cleanupPreview(session, PanelApi.CLEANUP_INACTIVE, cutoff) }
                                .onSuccess { preview ->
                                    loading = false
                                    ui.inactiveCleanupOpen = false
                                    if (preview.names.isEmpty()) {
                                        com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_cleanup_none))
                                    } else {
                                        ui.cleanupTarget = PanelApi.CLEANUP_INACTIVE
                                        ui.cleanupInactiveDays = n
                                        ui.cleanupPreview = preview
                                    }
                                }
                                .onFailure {
                                    loading = false
                                    error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                                }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** دیالوگ‌های/ورقه‌های صفحهٔ کاربران؛ state از [UsersUiState] می‌آید. */
/** Bulk-group picker state for the shared crossfade. */
private sealed interface BulkGroupPickerState {
    data object Loading : BulkGroupPickerState
    data class Error(val message: String?) : BulkGroupPickerState
    data class Empty(val noGroups: Boolean) : BulkGroupPickerState
    data object Content : BulkGroupPickerState
}

@Composable
internal fun UsersScreenDialogs(
    ui: UsersUiState,
    session: Session,
    templates: List<UserTemplateItem> = emptyList(),
    monitoringSettings: com.mrm.pgmanager.data.model.MonitoringSettings,
    defaultCurrency: String,
    themeState: ThemeState,
    onBeginExport: (String) -> Unit
) {
    val context = ui.context
    val store = ui.store
    val scope = ui.scope

    /**
     * Apply a template, then reset usage ourselves when the admin
     * asked for it and the template does not already reset
     * (`reset_usages != true`, unknown included). Both panel counts
     * are validated against the selection: a short count throws
     * [com.mrm.pgmanager.utils.TemplateApplyCountException] before
     * any local period record or success is recorded, instead of
     * silently renewing only part of the selection. The bulk reset
     * endpoint serves the single-user paths too (a one-id set).
     */
    suspend fun applyTemplateWithUsageReset(
        userIds: Set<Long>,
        template: UserTemplateItem,
        note: String,
        resetUsage: Boolean
    ) {
        val applied = PanelApi.bulkApplyTemplate(session, userIds, template.id, note)
        if (!templateApplyCountAccepted(applied, userIds.size)) {
            throw com.mrm.pgmanager.utils.TemplateApplyCountException(
                reportedCount = applied ?: 0,
                selectedCount = userIds.size,
                usageReset = false
            )
        }
        if (templateApplyNeedsExtraUsageReset(template.resetUsages, resetUsage)) {
            val reset = PanelApi.bulkResetUsersUsage(session, userIds)
            if (!templateApplyCountAccepted(reset, userIds.size)) {
                throw com.mrm.pgmanager.utils.TemplateApplyCountException(
                    reportedCount = reset ?: 0,
                    selectedCount = userIds.size,
                    usageReset = true
                )
            }
        }
    }

    fun saveTemplatePeriod(userIds: Collection<Long>, template: UserTemplateItem?) {
        val seconds = template?.expireDuration?.takeIf { it > 0L } ?: return
        val start = LocalDate.now()
        val totalDays = ((seconds + 86_399L) / 86_400L).toInt()
        val record = UserPeriodRecord(
            start = start.toString(),
            totalDays = totalDays,
            expectedExpire = java.time.Instant.now().plusSeconds(seconds).toString(),
            dataLimit = template.dataLimit ?: 0L
        )
        userIds.forEach { store.savePeriodRecord(session.baseUrl, it, record) }
    }

    /**
     * Record a completed template apply as a poolland renewal sale.
     * Callers invoke this only after [applyTemplateWithUsageReset] (and,
     * for apply+edits, the follow-up modify) has fully succeeded — a
     * failed apply, a short panel count or a failed usage reset throws
     * before this point and records nothing. Delivery failure never
     * undoes or repeats the panel operation; see [PoollandSalesRecorder].
     * One call carries every username, so bulk renewals are one intent.
     */
    suspend fun recordTemplateRenewal(
        usernames: List<String>,
        template: UserTemplateItem,
        overrides: PoollandEventOverrides = PoollandEventOverrides()
    ) {
        PoollandSalesRecorder.recordAfterPanelSuccess(
            context = context,
            store = store,
            session = session,
            kind = PoollandSaleKind.RENEWAL,
            usernames = usernames,
            template = template,
            overrides = overrides
        )
    }

    fun saveResetPeriod(user: PanelUser, days: Int, expectedExpire: String) {
        if (days <= 0) return
        store.savePeriodRecord(
            session.baseUrl, user.id,
            UserPeriodRecord(LocalDate.now().toString(), days, expectedExpire, user.dataLimit)
        )
    }

    fun editorFinalLimit(user: PanelUser, values: UserEditorValues): Long =
        values.dataLimitBytes ?: if (values.keepDataLimit) user.dataLimit
        else (values.value * 1073741824.0).roundToInt().toLong().coerceAtLeast(0L)

    /** Editor renewal record only when expiry actually moved forward. */
    fun saveEditorPeriod(user: PanelUser, values: UserEditorValues, iso: String?) {
        val newDate = DateLogic.expiryDate(iso) ?: return
        val oldDate = DateLogic.expiryDate(user.expire)
        if (oldDate != null && !newDate.isAfter(oldDate)) {
            store.clearPeriodRecord(session.baseUrl, user.id)
            return
        }
        val totalDays = ChronoUnit.DAYS.between(LocalDate.now(), newDate).toInt()
        if (totalDays <= 0) {
            store.clearPeriodRecord(session.baseUrl, user.id)
            return
        }
        store.savePeriodRecord(
            session.baseUrl, user.id,
            UserPeriodRecord(LocalDate.now().toString(), totalDays, iso!!, editorFinalLimit(user, values))
        )
    }

    /**
     * Effective sale values for apply-template-plus-edits: an edit that
     * actually sends a limit/expiry replaces the template's value in the
     * recorded sale, an untouched field keeps the template's. Going
     * on-hold records its duration with no expiry, like an on-hold
     * template. Only fields the modify call really sent override —
     * `keepDataLimit`/`keepExpire` are exactly that signal.
     */
    fun applyBothSaleOverrides(
        user: PanelUser,
        values: UserEditorValues,
        iso: String?
    ): PoollandEventOverrides {
        val onHoldSeconds = values.onHoldExpireSeconds?.takeIf {
            values.status == "on_hold" && it > 0L
        }
        val expiryDate = if (onHoldSeconds == null && !values.keepExpire) {
            iso?.takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        } else {
            null
        }
        return PoollandEventOverrides(
            volumeBytes = if (!values.keepDataLimit) editorFinalLimit(user, values) else null,
            overrideVolume = !values.keepDataLimit,
            durationDays = when {
                onHoldSeconds != null -> ((onHoldSeconds + 86_399L) / 86_400L).toInt()
                !values.keepExpire -> expiryDate?.let {
                    ChronoUnit.DAYS.between(LocalDate.now(), it).toInt().takeIf { days -> days > 0 }
                }
                else -> null
            },
            overrideDuration = onHoldSeconds != null || !values.keepExpire,
            expiryEpochMs = expiryDate
                ?.atStartOfDay(java.time.ZoneId.systemDefault())
                ?.toInstant()?.toEpochMilli(),
            overrideExpiry = onHoldSeconds != null || !values.keepExpire
        )
    }

    ui.quickTemplateUser?.let { u ->
        LaunchedEffect(u) {
            ui.quickTemplatesLoading = true; ui.quickTemplatesFailed = false
            var list: List<UserTemplateItem>? = null
            for (i in 1..3) {
                val r = runCatching { PanelApi.userTemplatesForPicker(session) }
                if (r.isSuccess) { list = r.getOrNull(); break }
                kotlinx.coroutines.delay(400L)
            }
            list?.let { ui.quickTemplates = it } ?: run { ui.quickTemplatesFailed = true }
            ui.quickTemplatesLoading = false
        }
        com.mrm.pgmanager.ui.dialogs.BulkApplyTemplateDialog(
            templates = ui.quickTemplates,
            selectedCount = 1,
            onDismiss = { ui.quickTemplateUser = null },
            onApply = { template, note, resetUsage ->
                // Panel: apply-template is users.update, rechecked at apply time.
                if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "users", "update")) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.err_forbidden_panel))
                    return@BulkApplyTemplateDialog
                }
                if (ui.actionBusy) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_action_busy))
                    return@BulkApplyTemplateDialog
                }
                val id = u.id
                ui.quickTemplateUser = null
                ui.runAction {
                        applyTemplateWithUsageReset(setOf(id), template, note, resetUsage)
                        saveTemplatePeriod(setOf(id), template)
                        recordTemplateRenewal(listOf(u.username), template)
                    }
            },
            isLoading = ui.quickTemplatesLoading,
            loadFailed = ui.quickTemplatesFailed
        )
    }

    ui.bulkAmountKind?.let { kind ->
        val ids = remember(kind) { ui.selectedUserIds.toSet() }
        val targetUsers = remember(kind) { ui.selectedUsers() }
        val parsedAmount = parseBulkUserAmount(ui.bulkAmountText, kind)
        val theme = LocalThemeState.current
        // پیش‌نمایشِ dry-run پنل: «چند نفر واقعاً تغییر می‌کنند؟»
        // کاربرِ بدونِ تاریخِ انقضا در «افزودن روز» و کاربرِ بی‌سقف در «افزودن حجم»
        // هدفِ معتبر نیستند؛ عددِ واقعی جلوی اشتباهِ ادمین را می‌گیرد.
        DisposableEffect(kind, ids) {
            ui.loadBulkPreview(kind, ids)
            onDispose { ui.cancelBulkPreview() }
        }
        AppDialog(onDismissRequest = { ui.bulkAmountKind = null }, paneTitle = stringResource(if (kind == "days") R.string.us_bulk_days else R.string.us_bulk_data)) {
            Column(
                Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                    .clip(DsRadius.Xxl).background(theme.dialogBgColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                    .padding(DsSpacing.Dialog),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
            ) {
                Text(
                    stringResource(if (kind == "days") R.string.us_bulk_days else R.string.us_bulk_data),
                    fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold, color = theme.inkColor
                )
                Text(
                    stringResource(R.string.us_bulk_group_title, ids.size) + " · " +
                        stringResource(if (kind == "days") R.string.us_bulk_amount_days else R.string.us_bulk_amount_gb),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
                Text(
                    bulkNamesPreviewText(context, targetUsers).trim(),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
                val preview = ui.bulkPreviewCount
                when {
                    ui.bulkPreviewLoading -> Text(
                        stringResource(R.string.us_preview_checking),
                        fontSize = DsFont.Caption, color = theme.mutedColor
                    )
                    preview != null && preview >= 0 -> Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                        Text(
                            stringResource(R.string.us_preview_affected, preview, ids.size),
                            fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                        )
                        // فقط وقتی تفاوت هست توضیح بده — وگرنه فیلدِ بی‌مصرف می‌شود.
                        if (preview < ids.size) Text(
                            stringResource(if (kind == "days") R.string.us_preview_note_expire else R.string.us_preview_note_data),
                            fontSize = DsFont.Caption, color = theme.mutedColor
                        )
                    }
                    preview != null -> Text(
                        stringResource(R.string.us_preview_unavailable),
                        fontSize = DsFont.Caption, color = theme.mutedColor
                    )
                }
                // فیلدِ عددیِ اختصاصی (نه نوارِ جست‌وجو): بدونِ آیکون ذره‌بین و
                // هینتِ «جست‌وجو». کیبورد متنی می‌ماند تا منفیِ ابتدایی (کم‌کردن)
                // و نقطهٔ اعشارِ حجم قابلِ تایپ باشند. ورودیِ نامعتبر حذف نمی‌شود؛
                // خطای درجا مانع تبدیلِ بی‌صدای مثلاً 1.5 روز به 15 روز می‌شود.
                com.mrm.pgmanager.ui.dialogs.CompactGlassField(
                    value = ui.bulkAmountText,
                    onValueChange = { text ->
                        ui.bulkAmountText = UsersUiState.sanitizeBulkAmount(text, kind)
                    },
                    placeholder = stringResource(
                        if (kind == "days") R.string.us_bulk_amount_days else R.string.us_bulk_amount_gb
                    ),
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Text
                )
                if (ui.bulkAmountText.isNotBlank() && parsedAmount == null) InfraEditorError(
                    message = stringResource(if (kind == "days") R.string.us_bulk_invalid_days else R.string.us_bulk_invalid_data)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    PGSecondaryButton(stringResource(R.string.us_cancel), onClick = { ui.bulkAmountKind = null }, modifier = Modifier.weight(1f))
                    PGPrimaryButton(
                        text = stringResource(R.string.us_bulk_apply),
                        // Guard: never apply against a zero or unknown
                        // affected count (preview still loading / failed).
                        enabled = bulkAmountApplicable(
                            parsedAmount, ids.size, ui.bulkPreviewCount,
                            ui.bulkPreviewLoading, ui.actionBusy || ui.waitingAction
                        ),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val amount = parseBulkUserAmount(ui.bulkAmountText, kind) ?: return@PGPrimaryButton
                            if (!bulkAmountApplicable(
                                    amount, ids.size, ui.bulkPreviewCount,
                                    ui.bulkPreviewLoading, ui.actionBusy || ui.waitingAction
                                )
                            ) return@PGPrimaryButton
                            ui.bulkAmountKind = null
                            // معکوسِ عدد لزوماً معکوسِ نتیجهٔ پنل نیست؛ Undo پیشنهاد نمی‌شود.
                            // پیش‌نمایش فقط برای تاریخ/سقف موجود است؛ در سرریز یا
                            // سقف نامعتبر حدس نمی‌زنیم و پاسخ پنل را انتظار می‌کشیم.
                            ui.runOptimistic(
                                ids = ids, bulk = true,
                                undo = null,
                                patch = { row ->
                                    if (kind == "days") {
                                        com.mrm.pgmanager.utils.DateLogic.shiftIsoDays(row.expire, amount.toLong())
                                            ?.let { row.copy(expire = it) } ?: row
                                    } else {
                                        row.copy(dataLimit = previewBulkDataLimit(row.dataLimit, amount))
                                    }
                                }
                            ) {
                                if (kind == "days") PanelApi.bulkAddDays(session, ids, amount.toInt())
                                else PanelApi.bulkAddData(session, ids, amount)
                            }
                        }
                    )
                }
            }
        }
    }

    if (ui.bulkRevokeConfirm) {
        val ids = remember { ui.selectedUserIds.toSet() }
        val targetUsers = remember { ui.selectedUsers() }
        ConfirmActionDialog(
            title = stringResource(R.string.us_bulk_revoke_title, ids.size),
            message = stringResource(R.string.us_bulk_revoke_msg) +
                bulkNamesPreviewText(context, targetUsers),
            onDismiss = { ui.bulkRevokeConfirm = false },
            onConfirm = {
                ui.bulkRevokeConfirm = false
                ui.runAction(selectionToClear = ids, bulk = true) { PanelApi.bulkRevokeSubs(session, ids) }
            }
        )
    }

    if (ui.inactiveCleanupOpen) InactiveCleanupDialog(ui, session)

    ui.cleanupPreview?.let { preview ->
        // مجموعه در پیش‌نمایش منجمد شده؛ حذف دقیقاً همان شناسه‌ها را می‌زند.
        val names = preview.names
        val inactiveDays = ui.cleanupInactiveDays
        val isInactive = ui.cleanupTarget == PanelApi.CLEANUP_INACTIVE
        val clear = {
            ui.cleanupPreview = null
            ui.cleanupTarget = "expired"
            ui.cleanupInactiveDays = 0
        }
        ConfirmActionDialog(
            title = if (isInactive) stringResource(R.string.us_cleanup_inactive_confirm_title, names.size)
                    else stringResource(R.string.us_cleanup_title, names.size),
            message = (if (isInactive) stringResource(R.string.us_cleanup_inactive_confirm_msg, inactiveDays)
                       else stringResource(R.string.us_cleanup_msg)) + "\n" +
                stringResource(R.string.us_cleanup_scope_all) + "\n\n" +
                names.take(12).joinToString("، ") +
                if (names.size > 12) stringResource(R.string.us_bulk_preview_more, names.size - 12) else "",
            confirmLabel = stringResource(R.string.us_delete),
            danger = true,
            // Mass irreversible delete of the whole panel's matches:
            // typed confirmation, like bulk delete — not a reflex tap.
            confirmWord = stringResource(R.string.us_confirm_delete_word),
            onDismiss = { clear() },
            onConfirm = {
                val count = names.size
                clear()
                // successMessage فقط بعد از پاسخ موفقِ سرور نشان داده می‌شود؛ قبلاً
                // اسنکِ «حذف شد» بلافاصله (و در خطا، قبل از پیام خطا) دیده می‌شد.
                ui.runAction(
                    successMessage = context.getString(R.string.us_cleanup_done, count),
                    bulk = true,
                    onFailure = { error ->
                        val partial = error as? com.mrm.pgmanager.data.api.CleanupDeleteException
                        if (partial != null) {
                            com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                                context.getString(
                                    R.string.us_cleanup_partial,
                                    partial.deleted, partial.total,
                                    partial.cause?.let {
                                        com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                                    } ?: ""
                                )
                            )
                            true
                        } else false
                    }
                ) {
                    PanelApi.deleteFrozenCleanup(session, preview)
                }
            }
        )
    }

    if (ui.bulkGroupPicker) {
        // Frozen at open: targets and direction never drift under the picker.
        val ids = remember { ui.selectedUserIds.toSet() }
        val targetUsers = remember { ui.selectedUsers() }
        val add = remember { ui.bulkGroupAdd }
        var groupQuery by remember { mutableStateOf("") }
        var pickedGroupId by remember { mutableStateOf<Int?>(null) }
        val theme = LocalThemeState.current
        val visibleGroups = remember(ui.groupOptions, groupQuery) {
            val q = groupQuery.trim()
            if (q.isEmpty()) ui.groupOptions
            else ui.groupOptions.filter { it.name.contains(q, ignoreCase = true) }
        }
        val pickedGroup = ui.groupOptions.firstOrNull { it.id == pickedGroupId }
        AppDialog(onDismissRequest = { ui.bulkGroupPicker = false }, paneTitle = stringResource(if (add) R.string.us_bulk_group_add else R.string.us_bulk_group_remove)) {
            Column(
                Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.cardSurfaceColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                    .padding(DsSpacing.Xl),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                Text(
                    stringResource(if (add) R.string.us_bulk_group_add else R.string.us_bulk_group_remove),
                    fontSize = DsFont.Base, fontWeight = FontWeight.Bold, color = theme.inkColor
                )
                Text(
                    stringResource(R.string.us_bulk_group_title, ids.size) + " · " + stringResource(R.string.us_bulk_group_pick),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
                Text(
                    bulkNamesPreviewText(context, targetUsers).trim(),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
                PGSearchBar(groupQuery, onQueryChange = { groupQuery = it },
                    placeholder = stringResource(R.string.ue_search_groups))
                val bulkGroupState: BulkGroupPickerState = when {
                    ui.groupOptionsLoading && ui.groupOptions.isEmpty() ->
                        BulkGroupPickerState.Loading
                    ui.groupOptionsError != null && ui.groupOptions.isEmpty() ->
                        BulkGroupPickerState.Error(ui.groupOptionsError)
                    visibleGroups.isEmpty() ->
                        BulkGroupPickerState.Empty(ui.groupOptions.isEmpty())
                    else -> BulkGroupPickerState.Content
                }
                DsStateCrossfade(
                    state = bulkGroupState,
                    label = "bulkGroupPicker",
                    contentKey = { it::class }
                ) { pickerState ->
                when (pickerState) {
                    BulkGroupPickerState.Loading -> Text(
                        stringResource(R.string.bt_loading),
                        fontSize = DsFont.Caption, color = theme.mutedColor,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    is BulkGroupPickerState.Error -> Column(
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        // Load failure / no permission is not "no groups".
                        Text(pickerState.message ?: stringResource(R.string.groups_load_failed),
                            fontSize = DsFont.Caption, color = theme.dangerTextColor,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        PGSecondaryButton(stringResource(R.string.retry),
                            onClick = { ui.loadGroupOptions() })
                    }
                    is BulkGroupPickerState.Empty -> Text(
                        stringResource(if (pickerState.noGroups) R.string.ue_no_groups else R.string.no_results),
                        fontSize = DsFont.Caption, color = theme.mutedColor,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    BulkGroupPickerState.Content -> Column(
                        Modifier.fillMaxWidth().heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        visibleGroups.forEach { g ->
                            val picked = pickedGroupId == g.id
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Sm)
                                    .background(if (picked) theme.inkColor.copy(0.06f) else theme.searchBgColor)
                                    .border(BorderStroke(DsBorder.Hairline,
                                        if (picked) theme.inkColor.copy(0.15f) else theme.borderColor), DsRadius.Sm)
                                    .pressScale(0.98f)
                                    // One tap only selects; applying needs the
                                    // explicit Apply + confirmation below.
                                    .clickable(role = Role.Button) { pickedGroupId = g.id }
                                    .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                    CheckboxGlyph(selected = picked)
                                    RoundedAppIcon(AppIcon.Folder, tint = theme.accentIconColor, size = 14.dp)
                                    Text(g.name, fontSize = DsFont.Body, fontWeight = FontWeight.Medium, color = theme.inkColor)
                                }
                            }
                        }
                    }
                }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    PGSecondaryButton(stringResource(R.string.us_cancel),
                        onClick = { ui.bulkGroupPicker = false }, modifier = Modifier.weight(1f))
                    PGPrimaryButton(
                        text = stringResource(R.string.us_bulk_apply),
                        enabled = pickedGroup != null && !ui.actionBusy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val group = pickedGroup ?: return@PGPrimaryButton
                            // Recheck at apply time: panel needs groups.update.
                            if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "groups", "update")) {
                                com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                                    context.getString(R.string.err_forbidden_panel))
                                return@PGPrimaryButton
                            }
                            ui.bulkGroupPicker = false
                            ui.pendingBulk = PendingBulk(
                                title = context.getString(
                                    if (add) R.string.us_bulk_group_add else R.string.us_bulk_group_remove),
                                message = context.getString(R.string.us_bulk_group_title, ids.size) +
                                    " · " + group.name + bulkNamesPreviewText(context, targetUsers),
                                confirmLabel = context.getString(R.string.us_bulk_apply),
                                action = {
                                    ui.runAction(
                                        selectionToClear = ids, bulk = true,
                                        resultMessage = { result ->
                                            val count = result as? Int
                                            context.getString(R.string.action_done) to
                                                if (count != null) context.getString(
                                                    if (add) R.string.us_bulk_group_added else R.string.us_bulk_group_removed,
                                                    count
                                                ) else context.getString(R.string.action_done)
                                        }
                                    ) { PanelApi.bulkGroupMembership(session, setOf(group.id), ids, add) }
                                }
                            )
                        }
                    )
                }
            }
        }
    }

    if (ui.showBulkTemplateDialog) {
        val ids = remember { ui.selectedUserIds.toSet() }
        val targetUsers = remember { ui.selectedUsers() }
        var templates by remember { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
        var templatesLoading by remember { mutableStateOf(true) }
        var templatesFailed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            templatesLoading = true; templatesFailed = false
            var list: List<UserTemplateItem>? = null
            for (i in 1..3) {
                val r = runCatching { PanelApi.userTemplatesForPicker(session) }
                if (r.isSuccess) { list = r.getOrNull(); break }
                kotlinx.coroutines.delay(400L)
            }
            list?.let { templates = it } ?: run { templatesFailed = true }
            templatesLoading = false
        }
        com.mrm.pgmanager.ui.dialogs.BulkApplyTemplateDialog(
            templates = templates,
            selectedCount = ids.size,
            onDismiss = { ui.showBulkTemplateDialog = false },
            onApply = { template, note, resetUsage ->
                if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "users", "update")) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.err_forbidden_panel))
                    return@BulkApplyTemplateDialog
                }
                ui.showBulkTemplateDialog = false
                val templateName = template.name
                ui.pendingBulk = PendingBulk(
                    title = context.getString(R.string.cc_apply_template),
                    // The confirm names the template and what it
                    // overwrites — count + user names alone hid both.
                    message = context.getString(R.string.us_bulk_group_title, ids.size) +
                        "\n" + context.getString(R.string.bt_overwrite_warning, templateName) +
                        // The confirm restates the usage-reset outcome
                        // chosen in the dialog, unknown included.
                        "\n" + context.getString(
                            when (templateApplyUsageResetOutcome(template.resetUsages, resetUsage)) {
                                TemplateUsageResetOutcome.RESETS -> R.string.bt_reset_will
                                TemplateUsageResetOutcome.KEEPS -> R.string.bt_reset_wont
                                TemplateUsageResetOutcome.UNKNOWN -> R.string.bt_reset_usage_status_unknown
                            }
                        ) +
                        bulkNamesPreviewText(context, targetUsers),
                    confirmLabel = context.getString(R.string.us_bulk_apply),
                    action = {
                        ui.runAction(selectionToClear = ids, bulk = true) {
                            applyTemplateWithUsageReset(ids, template, note, resetUsage)
                            saveTemplatePeriod(ids, template)
                            // One intent with every renewed user — but only
                            // when the frozen selection snapshot still names
                            // exactly the ids the panel just renewed.
                            if (targetUsers.map { it.id }.toSet() == ids) {
                                recordTemplateRenewal(targetUsers.map { it.username }, template)
                            } else {
                                PoollandSalesRecorder.notifyNotRecorded(
                                    context, store, R.string.poolland_record_incomplete_names
                                )
                            }
                        }
                    }
                )
            },
            isLoading = templatesLoading,
            loadFailed = templatesFailed
        )
    }

    ui.pendingBulk?.let { p ->
        ConfirmActionDialog(
            title = p.title,
            message = p.message,
            confirmLabel = p.confirmLabel,
            danger = p.danger,
            confirmWord = p.confirmWord,
            onDismiss = { ui.pendingBulk = null },
            onConfirm = {
                if (ui.actionBusy) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_action_busy))
                } else {
                    p.action(); ui.pendingBulk = null
                }
            }
        )
    }

    ui.quickActionUser?.let { u ->
        val isDebtor = ui.debtorFor(u) != null
        QuickActionSheet(
            user = u,
            busy = ui.actionBusy,
            onDismiss = { ui.quickActionUser = null },
            onUseTemplate = { ui.quickTemplateUser = u },
            onToggle = {
                // فاز ۶.۱ — ردیف همین لحظه عوض می‌شود؛ برچسبِ وضعیتِ ورقه هم که از
                // همان آبجکت می‌خواند بلافاصله به‌روز می‌شود (قبلش کاربر یک سکوتِ
                // کوتاه می‌دید تا وقتی اسنکِ موفقیت برسد).
                val nowDisabled = u.status != "disabled"
                ui.runOptimistic(
                    ids = setOf(u.id),
                    notification = context.getString(R.string.us_n_status) to context.getString(R.string.us_n_status_body, u.username),
                    // معکوسِ وضعیت: اگر از disabled درآوردیم، برگشتش غیرفعال‌کردن است.
                    undo = { PanelApi.setDisabled(session, u, !nowDisabled) },
                    patch = { row -> row.copy(status = if (nowDisabled) "disabled" else optimisticEnabledStatus(row)) }
                ) { PanelApi.setDisabled(session, u, nowDisabled) }
            },
            onCopySub = { ui.copySubWithFetch(u) },
            onQr = { ui.qrWithFetch(u) },
            onEdit = { ui.selectedUser = u },
            onResetUsage = {
                // همان سطحِ ایمنیِ شیتِ جزئیات: ریستِ مصرف از هر ورودی اول تأیید می‌خواهد.
                ui.quickActionUser = null
                ui.pendingBulk = PendingBulk(
                    title = context.getString(R.string.ud_reset_data_title),
                    message = context.getString(R.string.ud_reset_data_msg),
                    confirmLabel = context.getString(R.string.us_confirm),
                    action = {
                        ui.runOptimistic(
                            ids = setOf(u.id),
                            notification = context.getString(R.string.us_n_reset_usage) to context.getString(R.string.us_n_reset_usage_body, u.username),
                            // نکته: `lifetimeUsedTraffic` عمداً دست‌نخورده می‌ماند — ریستِ مصرف
                            // تاریخِ مصرفِ کل را پاک نمی‌کند و ردیف هم نباید دروغ بگوید.
                            patch = { row -> row.copy(usedTraffic = 0L) }
                        ) { PanelApi.resetUsage(session, u) }
                    }
                )
            },
            onResetExpiry = { ui.resetExpiryTarget = u },
            onRevoke = {
                // همان سطحِ ایمنیِ ریستِ مصرف: بازنشانی اشتراک اول تأیید می‌خواهد.
                ui.quickActionUser = null
                ui.pendingBulk = PendingBulk(
                    title = context.getString(R.string.ud_revoke_title),
                    message = context.getString(R.string.ud_revoke_msg),
                    confirmLabel = context.getString(R.string.us_confirm),
                    action = {
                        ui.runAction { PanelApi.revokeSubscription(session, u) }
                    }
                )
            },
            onDelete = { ui.deleteUser = u },
            onDebtor = { ui.debtorDialogUser = u },
            isDebtor = isDebtor,
            // RBAC — اکشن‌های مخرب بدونِ مجوز پنهان می‌شوند (پنل ۴۰۳ می‌داد).
            canResetUsage = com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage"),
            canToggle = com.mrm.pgmanager.data.AdminAccess.can("users", "update"),
            canEdit = com.mrm.pgmanager.data.AdminAccess.can("users", "update"),
            canDelete = com.mrm.pgmanager.data.AdminAccess.can("users", "delete"),
            canRevoke = com.mrm.pgmanager.data.AdminAccess.can("users", "revoke_sub"),
            // «مدیریتِ دستگاه‌ها» فقط با مجوزِ hwids.read (بدونِ آن پنل ۴۰۳ می‌داد).
            onDevices = if (com.mrm.pgmanager.data.AdminAccess.can("hwids", "read")) {
                { ui.quickActionUser = null; ui.devicesUser = u }
            } else null
        )
    }

    ui.selectedUser?.let { user ->
        val dInfo = ui.debtorFor(user)
        UserDetailsDialog(
            user = user, suspended = ui.devicesUser != null, refreshKey = ui.editorCommitVersion,
            templates = templates, periodRecord = store.readPeriodRecord(session.baseUrl, user.id),
            editorSaving = ui.editorSaving, editorError = ui.editorError, editorSaveBlocked = ui.editorWriteUnconfirmed,
            actionsBusy = ui.actionBusy,
            // Pure removal: the sheet guard already vetoed busy/editing.
            onDismiss = { ui.editorError = null; ui.editorWriteUnconfirmed = false; ui.selectedUser = null },
            onSave = { limitGb, expireShamsi ->
                ui.saveEditor {
                    val iso = if (limitGb.keepExpire) null else JalaliCalendar.shamsiToIso(expireShamsi)
                    PanelApi.modifyUser(
                        session, user, limitGb.value, iso,
                        if (limitGb.keepNote) null else limitGb.note, limitGb.hwidLimit,
                        if (limitGb.keepGroupIds) null else limitGb.groupIds,
                        limitGb.nextPlan, limitGb.resetStrategy, limitGb.autoDeleteDays, limitGb.status,
                        limitGb.onHoldExpireSeconds, limitGb.onHoldTimeoutSeconds,
                        dataLimitBytes = limitGb.dataLimitBytes, keepDataLimit = limitGb.keepDataLimit,
                        clearHwidLimit = limitGb.clearHwidLimit
                    )
                    if (iso != null) saveEditorPeriod(user, limitGb, iso)
                }
            },
            onToggle = { fresh ->
                ui.selectedUser = null
                // همان الگوی اکشنِ سریع + پیش‌نمایشِ فوری (فاز ۶.۱).
                val nowDisabled = fresh.status != "disabled"
                ui.runOptimistic(
                    ids = setOf(fresh.id),
                    notification = context.getString(R.string.us_n_status) to context.getString(R.string.us_n_status_body, fresh.username),
                    undo = { PanelApi.setDisabled(session, fresh, !nowDisabled) },
                    patch = { row -> row.copy(status = if (nowDisabled) "disabled" else optimisticEnabledStatus(row)) }
                ) { PanelApi.setDisabled(session, fresh, nowDisabled) }
            },
            onDelete = { ui.deleteUser = user; ui.selectedUser = null },
            onResetUsage = {
                ui.selectedUser = null; ui.runOptimistic(
                    ids = setOf(user.id),
                    notification = context.getString(R.string.us_n_reset_usage) to context.getString(R.string.us_n_reset_usage_body, user.username),
                    patch = { row -> row.copy(usedTraffic = 0L) }
                ) { PanelApi.resetUsage(session, user) }
            },
            onResetExpiry = { days ->
                ui.selectedUser = null; ui.runAction(notification = context.getString(R.string.us_n_reset_time) to context.getString(R.string.us_n_reset_time_body, user.username, days)) {
                    val renewedOn = LocalDate.now()
                    val newExpire = renewedOn.plusDays(days.toLong()).toString()
                    PanelApi.modifyUser(session, user, user.dataLimit.toDouble() / 1073741824.0, newExpire, keepDataLimit = true)
                    saveResetPeriod(user, days, newExpire)
                }
            },
            onApplyTemplate = { template, note, resetUsage ->
                ui.saveEditor {
                    applyTemplateWithUsageReset(setOf(user.id), template, note, resetUsage)
                    saveTemplatePeriod(setOf(user.id), template)
                    recordTemplateRenewal(listOf(user.username), template)
                }
            },
            onActivateNextPlan = { target, onResult -> ui.activateNextPlan(target, onResult) },
            // قالب + ویرایش‌های فرم: اول قالب، بعد بدنهٔ کمینهٔ ویرایش‌ها
            // رویش می‌نشیند؛ هیچ‌کدام بی‌صدا دور ریخته نمی‌شود. اگر دومی
            // خطا بدهد، خطا در فرم می‌ماند و قالب اعمال‌شده پنهان نمی‌شود.
            onSaveTemplateAndEdits = { values, expireShamsi, template, resetUsage ->
                ui.saveEditor {
                    applyTemplateWithUsageReset(setOf(user.id), template, values.note, resetUsage)
                    val appliedTemplate = template
                    // ویرایشِ دیگری نیست؟ بدنهٔ خالی به پنل نمی‌رود.
                    val hasEdits = values.status != null || !values.keepExpire ||
                        !values.keepDataLimit || !values.keepNote || !values.keepGroupIds ||
                        values.hwidLimit != null || values.clearHwidLimit ||
                        values.nextPlan != null || values.resetStrategy != null ||
                        values.onHoldTimeoutSeconds != null
                    if (!hasEdits) {
                        saveTemplatePeriod(setOf(user.id), appliedTemplate)
                        recordTemplateRenewal(listOf(user.username), appliedTemplate)
                        return@saveEditor
                    }
                    val iso = if (values.keepExpire) null else JalaliCalendar.shamsiToIso(expireShamsi)
                    PanelApi.modifyUser(
                        session, user, values.value, iso,
                        if (values.keepNote) null else values.note, values.hwidLimit,
                        if (values.keepGroupIds) null else values.groupIds,
                        values.nextPlan, values.resetStrategy, values.autoDeleteDays, values.status,
                        values.onHoldExpireSeconds, values.onHoldTimeoutSeconds,
                        dataLimitBytes = values.dataLimitBytes, keepDataLimit = values.keepDataLimit,
                        clearHwidLimit = values.clearHwidLimit
                    )
                    when {
                        iso != null -> saveEditorPeriod(user, values, iso)
                        else -> {
                            // Template period, with any limit-only edit folded in.
                            val seconds = appliedTemplate.expireDuration?.takeIf { it > 0L }
                            if (seconds != null) {
                                store.savePeriodRecord(
                                    session.baseUrl, user.id,
                                    UserPeriodRecord(
                                        LocalDate.now().toString(),
                                        ((seconds + 86_399L) / 86_400L).toInt(),
                                        java.time.Instant.now().plusSeconds(seconds).toString(),
                                        editorFinalLimit(user, values)
                                    )
                                )
                            }
                        }
                    }
                    // Only now — template, reset and edits all on the
                    // panel — is the sale recorded. A failed modify
                    // records nothing, so retrying the save (which
                    // re-applies the template) cannot double-book it.
                    recordTemplateRenewal(
                        listOf(user.username), appliedTemplate,
                        applyBothSaleOverrides(user, values, iso)
                    )
                }
            },
            session = session,
            debtorInfo = dInfo,
            onMarkDebtor = { ui.selectedUser = null; ui.debtorDialogUser = user },
            onClearDebt = { ui.clearDebt(user, dInfo) },
            // دادهٔ تازهٔ ورقه به ردیفِ پشتش هم می‌رسد (فاز ۶.۲: وصلهٔ ردیف، نه رفرشِ کلِ لیست).
            onRefreshed = { fresh ->
                ui.patchRows(setOf(fresh.id)) { fresh }
                if (ui.selectedUser?.id == fresh.id) ui.selectedUser = fresh
            },
            canResetUsage = com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage"),
            canToggle = com.mrm.pgmanager.data.AdminAccess.can("users", "update"),
            canEdit = com.mrm.pgmanager.data.AdminAccess.can("users", "update"),
            canDelete = com.mrm.pgmanager.data.AdminAccess.can("users", "delete"),
            // مدیریتِ کاملِ دستگاه‌ها (همه‌ی فهرست، نه دو ردیفِ اول) — دیالوگِ جدا.
            onManageDevices = if (com.mrm.pgmanager.data.AdminAccess.can("hwids", "read")) {
                { ui.devicesUser = user }
            } else null
        )
    }
    if (ui.createMenuOpen) {
        AppDialog(onDismissRequest = { ui.createMenuOpen = false }, paneTitle = stringResource(R.string.us_create_title)) {
            Column(Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(themeState.dialogBgColor).border(BorderStroke(DsBorder.Hairline, themeState.borderColor), DsRadius.Xxl).padding(DsSpacing.Xl), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                Text(stringResource(R.string.us_create_title), fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold, color = themeState.inkColor)
                SettingsActionRow(stringResource(R.string.us_create_single), stringResource(R.string.us_create_single_desc), AppIcon.UserAdd, themeState.accentPrimary) { ui.createMenuOpen = false; ui.createUser = true }
                SettingsActionRow(stringResource(R.string.us_create_bulk), stringResource(R.string.us_create_bulk_desc), AppIcon.Users, GlassGreen) { ui.createMenuOpen = false; ui.bulkCreateOpen = true }
                PGSecondaryButton(stringResource(R.string.us_cancel), onClick = { ui.createMenuOpen = false }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    if (ui.bulkCreateOpen) {
        BulkCreateUsersDialog(session = session, onDismiss = { ui.bulkCreateOpen = false }, onFinished = { _ -> ui.bulkCreateOpen = false; ui.load(resetHeader = false, silent = true) })
    }
    if (ui.exportChooserOpen) {
        AppDialog(onDismissRequest = { ui.exportChooserOpen = false }, paneTitle = stringResource(R.string.us_export_title, ui.selectedUserIds.size)) {
            Column(Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(themeState.dialogBgColor).border(BorderStroke(DsBorder.Hairline, themeState.borderColor), DsRadius.Xxl).padding(DsSpacing.Xl), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                Text(stringResource(R.string.us_export_title, ui.selectedUserIds.size), fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold, color = themeState.inkColor)
                Text(stringResource(R.string.us_export_desc), fontSize = DsFont.Caption, color = themeState.mutedColor)
                Text(stringResource(R.string.set_usr_export_json_warning), fontSize = DsFont.Caption, color = themeState.dangerTextColor, fontWeight = FontWeight.Bold)
                SettingsActionRow(stringResource(R.string.us_export_csv), stringResource(R.string.us_export_csv_desc), AppIcon.Download, GlassGreen) { ui.exportChooserOpen = false; onBeginExport("csv") }
                SettingsActionRow(stringResource(R.string.us_export_json), stringResource(R.string.us_export_json_desc), AppIcon.Download, themeState.accentPrimary) { ui.exportChooserOpen = false; onBeginExport("json") }
                PGSecondaryButton(stringResource(R.string.us_cancel), onClick = { ui.exportChooserOpen = false }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    if (ui.createUser) UserEditorDialog(initial = null, onDismiss = { ui.editorError = null; ui.editorWriteUnconfirmed = false; ui.createUser = false }, saveCommittedVersion = ui.editorCommitVersion, onSave = { limitGb, expireShamsi ->
        ui.saveEditor {
            val iso = JalaliCalendar.shamsiToIso(expireShamsi)
            PanelApi.createUser(
                session, limitGb.username, limitGb.value, iso, limitGb.note, limitGb.hwidLimit, limitGb.groupIds,
                limitGb.nextPlan, limitGb.resetStrategy, limitGb.autoDeleteDays, limitGb.status,
                limitGb.onHoldExpireSeconds, limitGb.onHoldTimeoutSeconds, dataLimitBytes = limitGb.dataLimitBytes
            ).also { store.advanceSequentialIfMatches(limitGb.username) }
        }
    }, onSaveWithTemplate = { username, template, note ->
        // Creation from a template is a purchase; the manual onSave
        // creation above deliberately records nothing.
        ui.saveEditor {
            PanelApi.createUserFromTemplate(session, username, template.id, note)
                .also { store.advanceSequentialIfMatches(username) }
            PoollandSalesRecorder.recordAfterPanelSuccess(
                context = context,
                store = store,
                session = session,
                kind = PoollandSaleKind.PURCHASE,
                usernames = listOf(username),
                template = template,
                applyTemplateAffixes = true
            )
        }
    }, session = session, saving = ui.editorSaving, saveError = ui.editorError, saveBlocked = ui.editorWriteUnconfirmed)
    ui.deleteUser?.let { user ->
        ConfirmActionDialog(
            title = stringResource(R.string.us_delete_user_title, user.username),
            message = stringResource(R.string.us_delete_user_msg),
            confirmLabel = stringResource(R.string.us_delete),
            danger = true,
            onDismiss = { ui.deleteUser = null },
            onConfirm = {
                if (ui.actionBusy) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_action_busy))
                } else {
                    // Delete only changes the visible list after a confirmed server read.
                    ui.runAction(notification = context.getString(R.string.us_n_deleted) to context.getString(R.string.us_n_deleted_body, user.username)) { PanelApi.deleteUser(session, user); ui.removeDebtorsFor(listOf(user)) }
                    ui.deleteUser = null
                }
            }
        )
    }
    // مدیریتِ دستگاه‌ها (HWID) — عمداً بعد از ورقهٔ جزئیات رندر می‌شود تا رویش
    // بنشیند؛ بستنش کاربر را به همان ورقه برمی‌گرداند.
    ui.devicesUser?.let { target ->
        UserDevicesDialog(
            session = session,
            user = target,
            onDismiss = { ui.devicesUser = null },
            // Badge on the row behind must move now, not on some later refresh.
            onChanged = { remaining -> ui.setKnownHwidCount(target.id, remaining) }
        )
    }
    ui.qrUser?.let { user ->
        SubscriptionQrDialog(user = user, onDismiss = { ui.qrUser = null })
    }
    ui.debtorDialogUser?.let { u ->
        val existing = ui.debtorFor(u)
        DebtorEditDialog(
            user = u,
            existing = existing,
            currency = monitoringSettings.debtorCurrency.ifBlank { defaultCurrency },
            onDismiss = { ui.debtorDialogUser = null },
            onSave = { amount, notes ->
                val info = DebtorInfo(
                    username = u.username,
                    baseUrl = session.baseUrl,
                    amount = amount,
                    currency = monitoringSettings.debtorCurrency.ifBlank { defaultCurrency },
                    markedAt = existing?.markedAt ?: System.currentTimeMillis(),
                    notes = notes,
                    autoDisabled = existing?.takeIf { it.matchesUser(session.baseUrl, u.id, u.username) }?.autoDisabled ?: false,
                    userId = u.id,
                    autoDisabledByApp = existing?.takeIf { it.matchesUser(session.baseUrl, u.id, u.username) }?.autoDisabledByApp ?: false,
                    ownerAdmin = session.username
                )
                store.setDebtor(info)
                ui.reloadDebtors()
                ui.debtorDialogUser = null
                val isNewDebtor = existing == null
                com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(if (isNewDebtor) R.string.us_debt_added else R.string.us_debt_updated))
                // اعلانِ «ثبت بدهکار» فقط برای ثبتِ جدید و وقتی کلیدش روشن است
                // (ویرایشِ بدهی اعلان ندارد). متنِ راهنمای تنظیمات همین وعده را می‌دهد.
                if (isNewDebtor && monitoringSettings.notificationsEnabled && monitoringSettings.notifyDebtor) {
                    NotificationHelper.post(
                        context,
                        com.mrm.pgmanager.utils.NotificationIds.debtorRegistered(info.username),
                        NotificationHelper.CHANNEL_EVENTS,
                        context.getString(R.string.us_n_debtor),
                        context.getString(R.string.us_n_debtor_body, info.username, info.amount.toString(), info.currency),
                        targetUsername = info.username, targetSession = session, targetUserId = info.userId,
                        kind = "debtor_registered"
                    )
                }
                if (monitoringSettings.debtorAutoDisableEnabled) {
                    val over = info.isOverdue(monitoringSettings.debtorAutoDisableAfterHours)
                    if (over && u.status != "disabled") {
                        scope.launch {
                            runCatching {
                                com.mrm.pgmanager.data.api.DebtorActions.disableIfOverdue(
                                    session, info, monitoringSettings.debtorAutoDisableAfterHours, store
                                )
                            }.onSuccess { disabled ->
                                if (disabled) {
                                    ui.reloadDebtors()
                                    ui.patchRows(setOf(u.id)) { it.copy(status = "disabled") }
                                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_debt_auto_disabled))
                                }
                            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        }
                    }
                }
            },
            onClear = {
                if (ui.clearDebt(u, existing)) ui.debtorDialogUser = null
            }
        )
    }
    ui.resetExpiryTarget?.let { u ->
        ResetExpiryDurationDialog(
            onDismiss = { ui.resetExpiryTarget = null },
            onConfirm = { days ->
                val targetUser = u; ui.resetExpiryTarget = null
                ui.runAction(notification = context.getString(R.string.us_n_reset_time) to context.getString(R.string.us_n_reset_time_body, targetUser.username, days)) {
                    val renewedOn = LocalDate.now()
                    val newExpire = renewedOn.plusDays(days.toLong()).toString()
                    PanelApi.modifyUser(session, targetUser, targetUser.dataLimit.toDouble() / 1073741824.0, newExpire, keepDataLimit = true)
                    saveResetPeriod(targetUser, days, newExpire)
                }
            }
        )
    }
}
