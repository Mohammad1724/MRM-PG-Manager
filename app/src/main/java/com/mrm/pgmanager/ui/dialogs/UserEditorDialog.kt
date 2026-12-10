package com.mrm.pgmanager.ui.dialogs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.*
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.*
import com.mrm.pgmanager.ui.theme.*
import com.mrm.pgmanager.utils.*
import java.time.LocalDate
import kotlinx.coroutines.launch

/* ──────────────────────────────────────────────────────────────────────────
 *  ویرایش کاربر — نسخه فشرده داشبوردی v0.8.2
 *  هم‌زبان با جزئیات جدید:
 *  - هدر 28dp مربع گرد، بدون گرادینت
 *  - کارت‌ها Md (نه Xl)، پدینگ 8dp
 *  - فیلدها 32dp ارتفاع، فونت 12sp
 *  - چیپ‌ها کوچک 26dp
 *  - فاصله‌ها 8dp
 * ────────────────────────────────────────────────────────────────────────── */

/** One modal surface can host either the details or the editor. */
internal class UserEditorSheetExit {
    var requestReturn: (() -> Unit)? = null
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun UserSheet(
    state: AppSheetState,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    AppModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor,
        tonalElevation = 0.dp, shape = DsRadius.SheetTop,
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm),
                contentAlignment = Alignment.Center) {
                Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor))
            }
        },
        content = content
    )
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun UserEditorDialog(
    initial: PanelUser?,
    onDismiss: () -> Unit,
    onSave: (UserEditorValues, String) -> Unit,
    onSaveWithTemplate: ((username: String, templateId: Int, note: String) -> Unit)? = null,
    onApplyTemplateToUser: ((templateId: Int, note: String) -> Unit)? = null,
    onRevoked: ((PanelUser) -> Unit)? = null,
    session: Session? = null,
    saving: Boolean = false,
    saveBlocked: Boolean = false,
    saveError: String? = null,
    detailsExit: UserEditorSheetExit? = null,
    onCloseSheet: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val memory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val draftKey = "editor:${initial?.id ?: "new"}"
    val drafts = memory.bucket(draftKey)
    val dismissDraft: () -> Unit = { memory.forget(draftKey); onDismiss() }
    val store = drafts.retain("store") { SessionStore(context) }
    val isCreating = initial == null
    // Create only: keyboard ready on the username field once the sheet settles.
    val usernameFocus = rememberSheetAutoFocus(isCreating)

    var username by drafts.retain("username") { mutableStateOf(initial?.username ?: "") }
    val usernameErrorKey = if (initial == null) UsernameValidation.validate(username) else null
    var limitGb by drafts.retain("limitGb") { mutableStateOf(UserEditorFields.formatDataLimit(initial?.dataLimit ?: 0L)) }
    var limitDirty by drafts.retain("limitDirty") { mutableStateOf(false) }
    var templateLimitBytes by drafts.retain("templateLimitBytes") { mutableStateOf<Long?>(null) }
    var templateDurationSeconds by drafts.retain("templateDurationSeconds") { mutableStateOf<Long?>(null) }
    var days by drafts.retain("days") {
        mutableStateOf(
            initial?.onHoldDays?.toString()
                ?: initial?.let { user -> DateLogic.remainingDays(user.expire)?.coerceAtLeast(0L)?.toString() }
                ?: ""
        )
    }
    // تا وقتی ادمین به زمان دست نزده، `expire` فرستاده نمی‌شود (نگاه کنید به UserEditorValues.keepExpire).
    var daysDirty by drafts.retain("daysDirty") { mutableStateOf(false) }
    var durationEdited by drafts.retain("durationEdited") { mutableStateOf(false) }
    var note by drafts.retain("note") { mutableStateOf(initial?.note ?: "") }
    var noteDirty by drafts.retain("noteDirty") { mutableStateOf(false) }
    var hwid by drafts.retain("hwid") { mutableStateOf(initial?.hwidLimit?.toString() ?: "") }
    var hwidDirty by drafts.retain("hwidDirty") { mutableStateOf(false) }
    var groupIds by drafts.retain("groupIds") { mutableStateOf(initial?.groupIds ?: emptyList()) }
    val initialGroupIds = initial?.groupIds ?: emptyList()
    var nextPlanTemplate by drafts.retain("nextPlanTemplate") { mutableStateOf(initial?.nextPlan?.templateId) }
    var nextPlanCarry by drafts.retain("nextPlanCarry") { mutableStateOf(initial?.nextPlan?.addRemainingTraffic ?: false) }
    // اگر ادمین به «پلنِ بعدی» دست نزند، همان پلنِ فعلیِ کاربر (حتی نوعِ بدونِ قالب با حجم/مدتِ دستی) عیناً برمی‌گردد.
    var nextPlanDirty by drafts.retain("nextPlanDirty") { mutableStateOf(false) }
    var nextPlanMenu by drafts.retain("nextPlanMenu") { mutableStateOf(false) }
    val customPlanPreserved = !nextPlanDirty && initial?.nextPlan?.let {
        it.templateId == null && (it.dataLimit != null || it.expireSeconds != null || it.addRemainingTraffic)
    } == true
    // از مقادیرِ فعلیِ کاربر پیش‌پر می‌شوند؛ قبلاً همیشه no_reset/خالی بودند و ذخیرهٔ هر
    // ویرایشی راهبردِ ریستِ کاربر را بی‌صدا به no_reset برمی‌گرداند.
    val initialResetStrategy = initial?.dataLimitResetStrategy?.takeIf { it in TemplateOptions.RESET_STRATEGIES } ?: TemplateOptions.RESET_NO_RESET
    var resetStrategy by drafts.retain("resetStrategy") { mutableStateOf(initialResetStrategy) }
    var autoDeleteDays by drafts.retain("autoDeleteDays") { mutableStateOf(initial?.autoDeleteDays?.toString() ?: "") }
    var groups by drafts.retain("groups") { mutableStateOf<List<Group>>(emptyList()) }
    var templates by drafts.retain("templates") { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    // وضعیتِ انتخاب‌شده در ویرایشگر: active / on_hold / disabled (پنل فقط همین سه تا را می‌پذیرد).
    val initialEditorStatus = when (initial?.status) { "disabled" -> "disabled"; "on_hold" -> "on_hold"; else -> "active" }
    var editorStatus by drafts.retain("editorStatus") { mutableStateOf(initialEditorStatus) }
    var statusMenuExpanded by drafts.retain("statusMenuExpanded") { mutableStateOf(false) }
    val isOnHold = editorStatus == "on_hold"
    // مهلت فعال‌سازی (on_hold_timeout) به روز؛ فقط اگر کاربر دست بزند فرستاده می‌شود.
    var onHoldTimeoutDays by drafts.retain("onHoldTimeoutDays") { mutableStateOf(initial?.onHoldTimeout?.let { DateLogic.remainingDays(it)?.coerceAtLeast(0L)?.toString() } ?: "") }
    var onHoldTimeoutDirty by drafts.retain("onHoldTimeoutDirty") { mutableStateOf(false) }
    var selectedTemplate by drafts.retain("selectedTemplate") { mutableStateOf<Int?>(null) }
    var showCalendar by drafts.retain("showCalendar") { mutableStateOf(false) }
    var activeTab by drafts.retain("activeTab") { mutableStateOf(0) }
    var groupSearchQuery by drafts.retain("groupSearchQuery") { mutableStateOf("") }
    // بخشِ پیشرفته با «داده» باز می‌شود نه با حالتِ ساخت/ویرایش: اگر هرکدام از
    // فیلدهای پیشرفته مقدارِ ناپیش‌فرض دارد باز شروع می‌شود، وگرنه بسته — در هر دو حالت یک قانون.
    var advancedOpen by drafts.retain("advancedOpen") {
        mutableStateOf(
            initial?.hwidLimit != null || initial?.autoDeleteDays != null ||
                initialResetStrategy != TemplateOptions.RESET_NO_RESET
        )
    }

    val randomLabel = stringResource(R.string.ue_random)
    val pickDateLabel = stringResource(R.string.ue_pick_date)
    val closeLabel = stringResource(R.string.ud_close)
    val revokedMsg = stringResource(R.string.ud_revoked)
    val subFailedMsg = stringResource(R.string.ud_sub_failed)

    LaunchedEffect(session) {
        if (session != null) {
            groups = runCatching { PanelApi.groups(session) }.getOrDefault(emptyList())
            templates = runCatching { PanelApi.userTemplates(session) }.getOrDefault(emptyList())
        }
    }

    // رفتارِ پایانِ مهلتِ on_hold — از PasarGuard v5.5 پنل خودش تصمیم می‌گیرد کاربر را
    // فعال/غیرفعال/حذف کند (`on_hold_timeout_action` در تنظیماتِ عمومی). متنِ راهنما
    // باید همان را بگوید، وگرنه ادمین فکر می‌کند همیشه «فعال» می‌شود.
    var onHoldAction by remember(session) { mutableStateOf<String?>(null) }
    LaunchedEffect(session) {
        if (session != null && com.mrm.pgmanager.data.PanelSupport.supportsOnHoldAction &&
            com.mrm.pgmanager.data.AdminAccess.can("settings", "read_general")
        ) {
            // ۴۰۳ برای نقشِ بدونِ مجوز طبیعی است؛ در آن حالت متنِ عمومی می‌ماند.
            onHoldAction = runCatching { PanelApi.generalSettings(session).onHoldTimeoutAction }.getOrNull()
        }
    }

    val filteredGroups = remember(groups, groupSearchQuery) {
        if (groupSearchQuery.isBlank()) groups else groups.filter { it.name.contains(groupSearchQuery, ignoreCase = true) }
    }
    val durationSeconds = templateDurationSeconds ?: UserEditorFields.onHoldSeconds(
        initial?.takeIf { it.status == "on_hold" }?.onHoldExpireDuration,
        durationEdited, normalizePersianDigits(days).toIntOrNull()
    )
    val timeoutSeconds = UserEditorFields.timeoutSeconds(normalizePersianDigits(onHoldTimeoutDays))
    val unsupportedTimeoutClear = isOnHold && onHoldTimeoutDirty && initial?.onHoldTimeout != null && timeoutSeconds == 0L
    val unsupportedHoldActivation = editorStatus == "active" &&
        (initial?.status == "on_hold" || (initial?.status == "disabled" && initial.onHoldExpireDuration != null))

    // محافظِ تغییراتِ ذخیره‌نشده — مثلِ ویرایشگرِ کور: فرمِ کثیف با برگشت یا لغو
    // بی‌هشدار دور ریخته نمی‌شود. کثیفی از همان پرچم‌های dirty فیلدها + مقایسه با
    // مقادیرِ اولیه حساب می‌شود.
    val scope = rememberCoroutineScope()
    var discardConfirm by drafts.retain("discardConfirm") { mutableStateOf(false) }
    var discardClosesSheet by drafts.retain("discardClosesSheet") { mutableStateOf(false) }
    var revokeConfirm by remember { mutableStateOf(false) }
    fun isDirty() = limitDirty || daysDirty || durationEdited || noteDirty || hwidDirty || nextPlanDirty || onHoldTimeoutDirty ||
        username != (initial?.username ?: "") || groupIds != initialGroupIds ||
        selectedTemplate != null || editorStatus != initialEditorStatus ||
        resetStrategy != initialResetStrategy || autoDeleteDays != (initial?.autoDeleteDays?.toString() ?: "")
    fun finishDismiss(closeSheet: Boolean) {
        if (closeSheet && onCloseSheet != null) {
            memory.forget(draftKey)
            onCloseSheet()
        } else dismissDraft()
    }
    fun requestExit(closeSheet: Boolean) {
        if (saving) return
        if (isDirty()) {
            discardClosesSheet = closeSheet
            discardConfirm = true
        } else finishDismiss(closeSheet)
    }
    val requestDismiss: () -> Unit = { requestExit(closeSheet = false) }
    val currentRequestDismiss by rememberUpdatedState(requestDismiss)
    DisposableEffect(detailsExit) {
        detailsExit?.requestReturn = { currentRequestDismiss() }
        onDispose { detailsExit?.requestReturn = null }
    }
    val form: @Composable () -> Unit = {
        CompositionLocalProvider(com.mrm.pgmanager.ui.components.LocalFormEnabled provides !saving) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Column(
                // Fill the detent body exactly (same anchoring rule as
                // EditorPageScaffold): wrapping content floated the footer
                // mid-sheet on short forms and past the bottom on long ones.
                Modifier.fillMaxSize().sheetBottomClearance()
                    .padding(bottom = DsSpacing.Md)
            ) {
                com.mrm.pgmanager.ui.screens.InfraEditorHeader(
                    icon = if (isCreating) AppIcon.UserAdd else AppIcon.Edit,
                    title = stringResource(if (isCreating) R.string.ue_create_title else R.string.ue_edit_title),
                    subtitle = stringResource(if (isCreating) R.string.ue_create_sub else R.string.ue_edit_sub),
                    onClose = requestDismiss,
                    closeEnabled = !saving,
                    page = detailsExit != null,
                    onCloseSheet = if (onCloseSheet != null) ({ requestExit(closeSheet = true) }) else null
                )
                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))

                val density = androidx.compose.ui.platform.LocalDensity.current
                var footerHeightPx by remember { mutableIntStateOf(0) }
                val footerHeight = with(density) { footerHeightPx.toDp() }
                // With the keyboard open, keep the focused field in an unobstructed viewport.
                val overlayActions = WindowInsets.ime.getBottom(density) == 0
                Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.fillMaxSize().padding(bottom = if (overlayActions) 0.dp else footerHeight)
                        .testTag("user_editor_scroll").verticalScroll(rememberScrollState())
                        .padding(horizontal = DsSpacing.Lg)
                        .padding(top = DsSpacing.Mid, bottom = DsSpacing.Mid + if (overlayActions) footerHeight + SheetRubberOvershootMaxDp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    // هویت
                    EditorSection(stringResource(R.string.ue_identity)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            Column(Modifier.weight(0.60f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                FieldLabel(stringResource(R.string.ue_username))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                    if (isCreating) {
                                        UserFormTextField(value = username, onValueChange = { username = it.trim() }, placeholder = stringResource(R.string.ue_username_hint), modifier = Modifier.weight(1f).focusRequester(usernameFocus))
                                        Box(
                                            Modifier.size(48.dp).clip(DsRadius.Md).clickable(enabled = !saving) { username = store.readUsernamePattern().randomName() }.background(theme.searchBgColor)
                                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                                                .semantics { contentDescription = randomLabel }.pressScale(0.92f)
                                                ,
                                            contentAlignment = Alignment.Center
                                        ) { RoundedAppIcon(AppIcon.Random, tint = theme.mutedColor, size = 14.dp) }
                                    } else {
                                        Row(
                                            Modifier.weight(1f).heightIn(min = 48.dp).clip(DsRadius.Md).background(theme.searchBgColor)
                                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md).padding(horizontal = DsSpacing.Mid),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                                        ) {
                                            RoundedAppIcon(AppIcon.Lock, tint = theme.mutedColor, size = 11.dp)
                                            MrmText(initial?.username.orEmpty(), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                                        }
                                    }
                                }
                                if (isCreating) saveError?.let { Text(it, color = GlassRed, fontSize = DsFont.Caption) }
                                // بازخوردِ فوریِ قواعدِ پنل (۳..۱۲۸، حروف/رقم و - _ @ .، بدونِ کاراکترهای خاصِ پشتِ‌سرِ‌هم) — به‌جای ۴۲۲ بعد از ذخیره.
                                if (isCreating && username.isNotEmpty()) usernameErrorKey?.let { key ->
                                    Text(
                                        when (key) {
                                            UsernameValidation.ERR_LENGTH -> stringResource(R.string.ue_username_err_length)
                                            UsernameValidation.ERR_CHARS -> stringResource(R.string.ue_username_err_chars)
                                            else -> stringResource(R.string.ue_username_err_consecutive)
                                        },
                                        fontSize = DsFont.Caption, color = GlassRed, fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Column(Modifier.weight(0.40f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                FieldLabel(stringResource(R.string.ue_status))
                                val statusColor = when (editorStatus) { "active" -> GlassGreen; "on_hold" -> DsSemantic.Violet; else -> GlassRed }
                                val statusLabel = when (editorStatus) { "active" -> R.string.active; "on_hold" -> R.string.on_hold; else -> R.string.disabled }
                                Box {
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                                            .clickable(enabled = !saving, role = Role.Button) { statusMenuExpanded = true }.testTag("user_editor_status")
                                            .background(statusColor.copy(0.10f))
                                            .border(BorderStroke(DsBorder.Hairline, statusColor.copy(0.25f)), DsRadius.Md).pressScale(0.96f)
                                            .padding(horizontal = DsSpacing.Md),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                                    ) {
                                        Box(Modifier.size(5.dp).clip(DsRadius.Full).background(statusColor))
                                        Text(stringResource(statusLabel), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = statusColor, modifier = Modifier.weight(1f), maxLines = 1)
                                        RoundedAppIcon(AppIcon.ChevronDown, tint = statusColor, size = 11.dp)
                                    }
                                }
                            }
                        }
                        if (unsupportedHoldActivation) {
                            Text(stringResource(R.string.ue_on_hold_activation_unavailable), fontSize = DsFont.Caption, color = GlassRed)
                        }
                    }

                    // یادداشت — بیرون از «پیشرفته» تا موقعِ ساختِ کاربرِ تازه هم بدونِ
                    // بازکردنِ هیچ بخشی دمِ دست باشد (شکایتِ کاربر ۲۰۲۶-۱۲-۰۶).
                    EditorSection(stringResource(R.string.ue_note)) {
                        UserFormTextField(value = note, onValueChange = { note = it.take(500); noteDirty = true }, placeholder = stringResource(R.string.ue_note_hint), singleLine = false, modifier = Modifier.heightIn(min = 52.dp))
                    }

                    // پلن
                    EditorSection(stringResource(R.string.ue_plan)) {
                        val limitField: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier, verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(R.string.ue_data_limit))
                            UserFormTextField(
                                value = limitGb,
                                onValueChange = { raw -> limitGb = normalizePersianDigits(raw); limitDirty = true; templateLimitBytes = null },
                                placeholder = stringResource(R.string.ue_data_limit_hint),
                                keyboardType = KeyboardType.Decimal, leading = AppIcon.Storage
                            )
                            if ((isCreating || limitDirty) && templateLimitBytes == null &&
                                UserEditorFields.parseDataLimit(normalizePersianDigits(limitGb)) == null) {
                                Text(stringResource(R.string.ue_data_limit_invalid), fontSize = DsFont.Caption, color = GlassRed)
                            }
                        }
                        }
                        val expiryField: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier, verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(if (isOnHold) R.string.ue_on_hold_duration else R.string.ue_expiry))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                UserFormTextField(
                                    value = days, onValueChange = { raw -> val normalized = normalizePersianDigits(raw); days = normalized; daysDirty = true; durationEdited = true; templateDurationSeconds = null },
                                    placeholder = stringResource(R.string.ue_expiry_hint), keyboardType = KeyboardType.Number, leading = AppIcon.Timer, modifier = Modifier.weight(1f)
                                )
                                // تقویم فقط برای تاریخِ انقضای مطلق معنا دارد؛ on_hold مدت نسبی است.
                                if (!isOnHold) Box(
                                    Modifier.size(48.dp).clip(DsRadius.Md).clickable(enabled = !saving) { showCalendar = true }.background(theme.searchBgColor)
                                        .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                                        .semantics { contentDescription = pickDateLabel }.pressScale(0.92f),
                                    contentAlignment = Alignment.Center
                                ) { RoundedAppIcon(AppIcon.Calendar, tint = theme.mutedColor, size = 14.dp) }
                            }
                        }
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                            if (maxWidth >= 480.dp && fontScale <= 1.2f) {
                                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                    limitField(Modifier.weight(1f))
                                    expiryField(Modifier.weight(1f))
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                    limitField(Modifier.fillMaxWidth())
                                    expiryField(Modifier.fillMaxWidth())
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            if (!isOnHold) SettingsSwitchRow(
                                title = stringResource(R.string.us_filter_no_expire),
                                checked = days.isBlank() || normalizePersianDigits(days).toIntOrNull() == 0,
                                enabled = !saving
                            ) { unlimited ->
                                days = if (unlimited) "" else "30"
                                daysDirty = true; durationEdited = true; templateDurationSeconds = null
                            }
                            if ((isCreating || daysDirty) && !isOnHold && (days.isBlank() || normalizePersianDigits(days).toIntOrNull() == 0)) {
                                Text(stringResource(R.string.ux_unlimited_days), fontSize = DsFont.Caption, color = theme.mutedColor)
                            }
                            if (isOnHold) {
                                val validDuration = durationSeconds != null && durationSeconds in 1L..UserEditorFields.MaxDurationSeconds
                                Text(
                                    stringResource(if (validDuration) R.string.ue_on_hold_hint else R.string.ue_on_hold_days_required),
                                    fontSize = DsFont.Caption, color = if (validDuration) theme.mutedColor else GlassRed, fontWeight = FontWeight.Medium
                                )
                            }
                            // Preset actions wrap while retaining a full touch target.
                            PGWrapRow(modifier = Modifier.fillMaxWidth(), horizontalGap = DsSpacing.Xs, verticalGap = DsSpacing.Xs) {
                                listOf(7, 30, 60, 90, 180, 365).forEach { value ->
                                    Box(
                                        Modifier.heightIn(min = 48.dp).clip(DsRadius.Md).clickable(enabled = !saving) { val cur = normalizePersianDigits(days).toIntOrNull() ?: 0; days = (cur + value).toString(); daysDirty = true; durationEdited = true; templateDurationSeconds = null }.pressScale(0.93f).padding(vertical = DsSpacing.Sm)
                                            .background(theme.searchBgColor, DsRadius.Md).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                                            
                                            .padding(horizontal = DsSpacing.Mid), contentAlignment = Alignment.Center
                                    ) { Text(stringResource(R.string.ue_add_days, value), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.mutedColor) }
                                }
                            }
                        }
                        if (isOnHold) Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(R.string.ue_on_hold_timeout))
                            UserFormTextField(
                                value = onHoldTimeoutDays,
                                onValueChange = { raw -> onHoldTimeoutDays = normalizePersianDigits(raw); onHoldTimeoutDirty = true },
                                placeholder = stringResource(R.string.ue_expiry_hint), keyboardType = KeyboardType.Number, leading = AppIcon.Calendar
                            )
                            Text(stringResource(R.string.ue_on_hold_timeout_hint), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                            if (unsupportedTimeoutClear) {
                                Text(stringResource(R.string.ue_on_hold_timeout_clear_unavailable), fontSize = DsFont.Caption, color = GlassRed)
                            } else if (onHoldTimeoutDirty && timeoutSeconds == null) {
                                Text(stringResource(R.string.ue_on_hold_timeout_invalid), fontSize = DsFont.Caption, color = GlassRed)
                            }
                            // اقدامِ پنل پس از پایانِ مهلت (v5.5) — فقط وقتی خوانده شده باشد.
                            onHoldAction?.let { action ->
                                val actionText = when (action) {
                                    com.mrm.pgmanager.data.model.OnHoldAction.DISABLE -> stringResource(R.string.ue_on_hold_action_disable)
                                    com.mrm.pgmanager.data.model.OnHoldAction.DELETE -> stringResource(R.string.ue_on_hold_action_delete)
                                    else -> stringResource(R.string.ue_on_hold_action_activate)
                                }
                                Text(
                                    stringResource(R.string.ue_on_hold_action_fmt, actionText),
                                    fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // دسترسی
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                        EditorSectionLabel(stringResource(R.string.ue_access))
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(horizontal = DsSpacing.Sm, vertical = DsSpacing.Xs),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                                    .clip(DsRadius.Full).background(theme.searchBgColor)
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full).padding(horizontal = DsSpacing.Xxs),
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                            ) {
                                listOf(stringResource(R.string.ue_groups) to AppIcon.Users, stringResource(R.string.ue_templates) to AppIcon.Template).forEachIndexed { index, (label, icon) ->
                                    val sel = activeTab == index
                                    Row(
                                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).clip(DsRadius.Full)
                                            .clickable(enabled = !saving) { activeTab = index }.pressScale(0.96f)
                                            .padding(vertical = DsSpacing.Xxs)
                                            .background(if (sel) theme.accentPrimary else Color.Transparent, DsRadius.Full),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                                    ) {
                                        RoundedAppIcon(icon, tint = if (sel) theme.onPrimary else theme.mutedColor, size = 12.dp)
                                        Spacer(Modifier.width(DsSpacing.Sm))
                                        Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = if (sel) theme.onPrimary else theme.mutedColor)
                                        if (index == 0 && groupIds.isNotEmpty()) {
                                            Spacer(Modifier.width(DsSpacing.Sm))
                                            Box(Modifier.defaultMinSize(minWidth = 14.dp, minHeight = 14.dp).clip(DsRadius.Full).background(if (sel) theme.onPrimary else theme.inkColor).padding(horizontal = DsSpacing.Xs), contentAlignment = Alignment.Center) {
                                                Text("${groupIds.size}", fontSize = DsFont.Caption, fontWeight = FontWeight.ExtraBold, color = if (sel) theme.accentPrimary else theme.cardSurfaceColor, style = TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)))
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedContent(targetState = activeTab, transitionSpec = DsTransition.tabSwitch<Int>(activeTab == 1), label = "editorAccessTab") { tab ->
                                if (tab == 0) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                                        UserFormTextField(value = groupSearchQuery, onValueChange = { groupSearchQuery = it }, placeholder = stringResource(R.string.ue_search_groups), leading = AppIcon.Search, compact = true)
                                        if (filteredGroups.isEmpty()) EmptyHint(stringResource(R.string.ue_no_groups))
                                        else filteredGroups.forEach { g ->
                                            val picked = groupIds.contains(g.id)
                                            PickerRow(icon = AppIcon.Folder, label = g.name, selected = picked, onClick = { groupIds = if (picked) groupIds - g.id else groupIds + g.id }) {
                                                CheckboxIcon(selected = picked, onToggle = { groupIds = if (picked) groupIds - g.id else groupIds + g.id })
                                            }
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                                        if (templates.isEmpty()) EmptyHint(stringResource(R.string.ue_no_templates))
                                        else templates.forEach { t ->
                                            val picked = selectedTemplate == t.id
                                            val pickTemplate: () -> Unit = {
                                                selectedTemplate = t.id
                                                t.dataLimit?.let { limitGb = UserEditorFields.formatDataLimit(it); templateLimitBytes = it; limitDirty = true }
                                                t.expireDuration?.let {
                                                    days = if (it > 0L) ((it - 1L) / 86_400L + 1L).toString() else "0"
                                                    templateDurationSeconds = it
                                                    daysDirty = true
                                                    durationEdited = true
                                                }
                                            }
                                            PickerRow(icon = AppIcon.Template, label = t.name, selected = picked, onClick = pickTemplate) {
                                                CheckboxIcon(selected = picked, onToggle = pickTemplate)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (templates.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            EditorSectionLabel(stringResource(R.string.ue_next_plan))
                            Column(
                                Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
                                verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                            ) {
                                Text(stringResource(R.string.ue_next_plan_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
                                Box {
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).pgFieldSurface(theme)
                                            .clickable(enabled = !saving, role = Role.Button) { nextPlanMenu = true }.testTag("user_editor_next_plan")
                                            .pressScale(0.98f)
                                            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                                    ) {
                                        RoundedAppIcon(AppIcon.Template, tint = theme.mutedColor, size = 12.dp)
                                        val planLabel = when {
                                            nextPlanTemplate != null -> templates.firstOrNull { it.id == nextPlanTemplate }?.name
                                                ?: stringResource(R.string.host_editor_template_unknown, nextPlanTemplate!!)
                                            customPlanPreserved -> stringResource(R.string.ue_next_plan_custom)
                                            else -> stringResource(R.string.ue_next_plan_none)
                                        }
                                        Text(planLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = if (nextPlanTemplate != null || customPlanPreserved) theme.inkColor else theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 12.dp)
                                    }
                                }
                                if (nextPlanTemplate != null) {
                                    Row(Modifier.fillMaxWidth().clip(DsRadius.Md).pressScale(0.99f).clickable(enabled = !saving) { nextPlanCarry = !nextPlanCarry; nextPlanDirty = true }.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        CheckboxIcon(selected = nextPlanCarry, onToggle = { nextPlanCarry = !nextPlanCarry; nextPlanDirty = true })
                                        Text(stringResource(R.string.ue_next_plan_carry), fontSize = DsFont.Caption, color = theme.inkColor, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(horizontal = DsSpacing.Xs),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable(enabled = !saving) { advancedOpen = !advancedOpen }.pressScale(0.985f).padding(horizontal = DsSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                RoundedAppIcon(AppIcon.Tune, tint = theme.mutedColor, size = 13.dp)
                                Text(stringResource(R.string.ue_advanced), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                val rot by animateFloatAsState(targetValue = if (advancedOpen) 180f else 0f, animationSpec = DsAnim.normal(), label = "advChevron")
                                RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 12.dp, modifier = Modifier.graphicsLayer { rotationZ = rot })
                            }
                            androidx.compose.animation.AnimatedVisibility(visible = advancedOpen, enter = DsTransition.expandEnter, exit = DsTransition.expandExit) {
                                Column(Modifier.fillMaxWidth().padding(start = DsSpacing.Xs, end = DsSpacing.Xs, bottom = DsSpacing.Xs), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_hwid))
                                        UserFormTextField(value = hwid, onValueChange = { raw -> hwid = normalizePersianDigits(raw); hwidDirty = true }, placeholder = stringResource(R.string.ue_hwid_hint), keyboardType = KeyboardType.Number, leading = AppIcon.Device)
                                        Text(stringResource(R.string.ue_hwid_help), fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
                                        if (!UserEditorFields.validHwidLimit(normalizePersianDigits(hwid))) {
                                            Text(stringResource(R.string.ue_hwid_invalid), fontSize = DsFont.Caption, color = GlassRed)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_reset_strategy))
                                        ChipSelector(values = TemplateOptions.RESET_STRATEGIES, labels = listOf(stringResource(R.string.tpl_reset_no_reset), stringResource(R.string.tpl_reset_day), stringResource(R.string.tpl_reset_week), stringResource(R.string.tpl_reset_month), stringResource(R.string.tpl_reset_year)), selected = resetStrategy, compact = true, onSelect = { resetStrategy = it })
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_auto_delete))
                                        UserFormTextField(value = autoDeleteDays, onValueChange = { raw -> autoDeleteDays = normalizePersianDigits(raw) },
                                            placeholder = stringResource(R.string.ue_auto_delete_default), keyboardType = KeyboardType.Number,
                                            leading = AppIcon.Delete, enabled = isCreating)
                                        Text(stringResource(if (isCreating) R.string.ue_auto_delete_hint else R.string.ue_auto_delete_edit_unavailable),
                                            fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
                                        if (isCreating && autoDeleteDays.isNotBlank() && autoDeleteDays.toIntOrNull() == null) {
                                            Text(stringResource(R.string.ue_auto_delete_invalid), fontSize = DsFont.Caption, color = GlassRed)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // بازنشانیِ اشتراک — مثلِ مودالِ ویرایشِ خودِ پنل، همین‌جا در صفحهٔ
                    // ویرایش (نسخهٔ تکی‌اش قبلاً کدِ مرده‌ای در شیتِ جزئیات بود).
                    if (!isCreating && session != null && com.mrm.pgmanager.data.AdminAccess.can("users", "revoke_sub")) {
                        val revokeFill = GlassRed.copy(0.06f)
                        val revokeText = Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.forTextOn(
                            GlassRed.toArgb(), revokeFill.compositeOver(theme.dialogBgColor).toArgb()
                        ))
                        Row(
                            Modifier.fillMaxWidth().clip(DsRadius.Md).clickable { revokeConfirm = true }.background(revokeFill).border(BorderStroke(DsBorder.Hairline, GlassRed.copy(0.15f)), DsRadius.Md)
                                .pressScale(0.98f).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Mid),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            RoundedAppIcon(AppIcon.Reset, tint = GlassRed, size = 14.dp)
                            Text(stringResource(R.string.ud_revoke), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = revokeText, modifier = Modifier.weight(1f))
                            Text("›", fontSize = DsFont.Base, color = theme.mutedColor)
                        }
                    }
                }

                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .onSizeChanged { footerHeightPx = it.height }
                        .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                ) {
                    saveError?.let { FloatingEditorMessage(it, GlassRed) }
                    if ((isCreating || daysDirty) && !com.mrm.pgmanager.utils.FormDuration.isValidDays(days)) {
                        FloatingEditorMessage(stringResource(R.string.ux_invalid_days), GlassRed)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    PGSecondaryButton(
                        text = stringResource(R.string.ue_cancel), onClick = requestDismiss,
                        modifier = Modifier.weight(0.35f).then(
                            if (overlayActions) Modifier.background(theme.dialogBgColor, DsRadius.Full) else Modifier
                        ),
                        enabled = !saving
                    )
                    PGPrimaryButton(
                        text = stringResource(if (isCreating) R.string.ue_create else R.string.ue_save), modifier = Modifier.weight(0.65f),
                        icon = if (isCreating) AppIcon.UserAdd else AppIcon.Check, adorned = false,
                        loading = saving,
                        enabled = !saving && !saveBlocked && ((!isCreating && !daysDirty) || com.mrm.pgmanager.utils.FormDuration.isValidDays(days)) && !(isCreating && usernameErrorKey != null) && !unsupportedHoldActivation &&
                            (!isOnHold || (durationSeconds != null && durationSeconds in 1L..UserEditorFields.MaxDurationSeconds &&
                                (!onHoldTimeoutDirty || timeoutSeconds != null) && !unsupportedTimeoutClear)) &&
                            ((!isCreating && !limitDirty) || templateLimitBytes != null ||
                                UserEditorFields.parseDataLimit(normalizePersianDigits(limitGb)) != null) &&
                            UserEditorFields.validHwidLimit(normalizePersianDigits(hwid)) &&
                            (!isCreating || autoDeleteDays.isBlank() || autoDeleteDays.toIntOrNull() != null),
                        onClick = {
                            val normalizedDays = normalizePersianDigits(days)
                            val normalizedLimit = normalizePersianDigits(limitGb)
                            val normalizedHwid = normalizePersianDigits(hwid)
                            val normalizedAutoDelete = normalizePersianDigits(autoDeleteDays)
                            val daysValue = normalizedDays.toIntOrNull()?.takeIf { it >= 0 }
                            // کاربرِ on_hold (چه بماند چه غیرفعال شود) expire ندارد؛ فیلدِ روز برایش «مدت» است نه تاریخ.
                            val keepsOnHoldDuration = isOnHold || (initial?.status == "on_hold" && editorStatus == "disabled")
                            val expire = if (keepsOnHoldDuration) "" else daysValue?.takeIf { it > 0 }?.let { LocalDate.now().plusDays(it.toLong()).toString() } ?: ""
                            // ویرایشِ بدونِ دست‌زدن به زمان → expire فرستاده نمی‌شود (کاربرِ منقضی دوباره زنده نمی‌شود).
                            val transitioningFromHold = initial?.status == "on_hold" && editorStatus == "active"
                            val keepExpire = !isCreating && (
                                (initial?.status == "on_hold" && editorStatus == "disabled") ||
                                    (!daysDirty && !transitioningFromHold)
                                )
                            val parsedHwid = normalizedHwid.toIntOrNull()
                            val hwidValue = if (isCreating || (hwidDirty && parsedHwid != initial?.hwidLimit)) parsedHwid else null
                            val clearHwidLimit = !isCreating && hwidDirty && normalizedHwid.isBlank() && initial?.hwidLimit != null
                            // `status` فقط برای رفتن به on_hold یا بیرون‌آمدن از آن فرستاده می‌شود؛ غیرفعال‌کردن از مسیر /disabled می‌رود.
                            val statusToSend = when {
                                isOnHold && (isCreating || initial?.status != "on_hold" || durationEdited) -> "on_hold"
                                transitioningFromHold -> "active"
                                !isCreating && editorStatus == "disabled" && initial?.status != "disabled" -> "disabled"
                                !isCreating && editorStatus == "active" && initial?.status == "disabled" -> "active"
                                else -> null
                            }
                            val onHoldSeconds = if (statusToSend == "on_hold") durationSeconds else null
                            val editedTimeoutSeconds = if (isOnHold && onHoldTimeoutDirty && timeoutSeconds != 0L) timeoutSeconds else null
                            // Panel 5.5.1 ignores auto-delete changes on user updates; allow it only on creation.
                            val resetToSend = if (isCreating || resetStrategy != initialResetStrategy) resetStrategy else null
                            val autoDeleteToSend = if (isCreating) normalizedAutoDelete.toIntOrNull() else null
                            val planToSend = if (isCreating || nextPlanDirty) NextPlan(templateId = nextPlanTemplate, addRemainingTraffic = nextPlanCarry) else null
                            val values = UserEditorValues(
                                username, normalizedLimit.toDoubleOrNull() ?: 0.0, note, hwidValue, groupIds,
                                resetStrategy = resetToSend, autoDeleteDays = autoDeleteToSend, keepExpire = keepExpire,
                                nextPlan = planToSend, status = statusToSend, onHoldExpireSeconds = onHoldSeconds,
                                onHoldTimeoutSeconds = editedTimeoutSeconds,
                                dataLimitBytes = templateLimitBytes ?: UserEditorFields.parseDataLimit(normalizedLimit),
                                keepDataLimit = !isCreating && !limitDirty,
                                clearHwidLimit = clearHwidLimit,
                                keepNote = !isCreating && !noteDirty,
                                keepGroupIds = !isCreating && groupIds.toSet() == initial?.groupIds?.toSet()
                            )
                            if (activeTab == 1 && selectedTemplate != null && isCreating && onSaveWithTemplate != null) onSaveWithTemplate(username, selectedTemplate!!, note)
                            else if (activeTab == 1 && selectedTemplate != null && !isCreating && onApplyTemplateToUser != null) onApplyTemplateToUser(selectedTemplate!!, note)
                            else onSave(values, expire)
                        }
                    )
                    }
                }
                }
            }
        }
    }

    }

    if (detailsExit != null) {
        form()
    } else {
        val sheetState = rememberAppSheetState {
            when {
                saving -> false
                isDirty() -> { requestExit(closeSheet = false); false }
                else -> true
            }
        }
        UserSheet(state = sheetState, onDismiss = dismissDraft) { form() }
    }

    if (revokeConfirm && session != null && initial != null) ConfirmActionDialog(title = stringResource(R.string.ud_revoke_title), message = stringResource(R.string.ud_revoke_msg), onDismiss = { revokeConfirm = false }, onConfirm = { revokeConfirm = false; scope.launch { runCatching { PanelApi.revokeSubscription(session, initial) }.onSuccess { updated -> com.mrm.pgmanager.ui.feedback.AppFeedback.success(revokedMsg); onRevoked?.invoke(updated); dismissDraft() }.onFailure { com.mrm.pgmanager.ui.feedback.AppFeedback.error(subFailedMsg) } } })
    if (discardConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.ue_discard_title),
            message = stringResource(R.string.ue_discard_msg),
            confirmLabel = stringResource(R.string.ue_discard_confirm),
            danger = true,
            onDismiss = { discardConfirm = false },
            onConfirm = { discardConfirm = false; finishDismiss(discardClosesSheet) }
        )
    }
    if (statusMenuExpanded) {
        val statusChoices = listOf(
            PGChoiceOption("active", stringResource(R.string.active)),
            PGChoiceOption("on_hold", stringResource(R.string.on_hold))
        ) + if (isCreating) emptyList() else listOf(PGChoiceOption("disabled", stringResource(R.string.disabled)))
        PGSingleChoiceDialog(
            title = stringResource(R.string.ue_status),
            searchLabel = stringResource(R.string.search_cd),
            choices = statusChoices,
            selected = editorStatus,
            onDismiss = { statusMenuExpanded = false },
            onSelect = {
                editorStatus = it
                statusMenuExpanded = false
            },
            tag = "user_editor_status_dialog"
        )
    }
    if (nextPlanMenu) {
        val customValue = "__current_custom_plan__"
        val unknownId = nextPlanTemplate?.takeIf { id -> templates.none { it.id == id } }
        val currentChoice = when {
            customPlanPreserved -> listOf(PGChoiceOption(customValue, stringResource(R.string.ue_next_plan_custom)))
            unknownId != null -> listOf(PGChoiceOption(unknownId.toString(), stringResource(R.string.host_editor_template_unknown, unknownId)))
            else -> emptyList()
        }
        PGSingleChoiceDialog(
            title = stringResource(R.string.ue_next_plan),
            searchLabel = stringResource(R.string.search_cd),
            choices = listOf(PGChoiceOption("", stringResource(R.string.ue_next_plan_none))) +
                currentChoice + templates.map { PGChoiceOption(it.id.toString(), it.name) },
            selected = if (customPlanPreserved) customValue else nextPlanTemplate?.toString().orEmpty(),
            onDismiss = { nextPlanMenu = false },
            onSelect = {
                if (it != customValue && it != unknownId?.toString()) {
                    nextPlanTemplate = it.toIntOrNull()
                    nextPlanDirty = true
                }
                nextPlanMenu = false
            },
            tag = "user_editor_next_plan_dialog"
        )
    }
    if (showCalendar) {
        ShamsiCalendarPickerDialog(initialDateShamsi = JalaliCalendar.todayJalali().toString(), onDismiss = { showCalendar = false }) { shamsi ->
            days = runCatching { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(JalaliCalendar.shamsiToIso(shamsi).take(10))).coerceAtLeast(0L).toString() }.getOrDefault("")
            daysDirty = true
            durationEdited = true
            templateDurationSeconds = null
        }
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(text, fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = LocalThemeState.current.inkColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
}

@Composable
private fun EditorSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalThemeState.current
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        EditorSectionLabel(title)
        Column(Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Md), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md), content = content)
    }
}

@Composable
private fun FieldLabel(text: String) {
    com.mrm.pgmanager.ui.screens.InfraFieldLabel(text)
}

@Composable
private fun EmptyHint(text: String) {
    val theme = LocalThemeState.current
    Box(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor).padding(vertical = DsSpacing.Mid), contentAlignment = Alignment.Center) { Text(text, fontSize = DsFont.Caption, color = theme.mutedColor) }
}

@Composable
private fun PickerRow(icon: AppIcon, label: String, selected: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable(onClick = onClick).padding(vertical = DsSpacing.Xs).background(if (selected) theme.inkColor.copy(0.06f) else theme.searchBgColor, DsRadius.Md)
            .border(BorderStroke(DsBorder.Hairline, if (selected) theme.inkColor.copy(0.15f) else theme.borderColor), DsRadius.Md).pressScale(0.98f).padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        RoundedAppIcon(icon, tint = if (selected) theme.inkColor else theme.mutedColor, size = 13.dp)
        Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun UserFormTextField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, keyboardType: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, leading: AppIcon? = null, enabled: Boolean = true, compact: Boolean = false) {
    PGFormInput(
        value = value, onValueChange = onValueChange, label = placeholder, placeholder = placeholder,
        modifier = modifier, enabled = enabled, singleLine = singleLine, keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        leading = leading, compact = compact, textStyle = TextStyle(fontSize = DsFont.Body, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
    )
}

@Composable
private fun FloatingEditorMessage(message: String, color: Color) {
    val theme = LocalThemeState.current
    Text(message, color = color, fontSize = DsFont.Caption,
        modifier = Modifier.clip(DsRadius.Md).background(theme.dialogBgColor).padding(DsSpacing.Md))
}
