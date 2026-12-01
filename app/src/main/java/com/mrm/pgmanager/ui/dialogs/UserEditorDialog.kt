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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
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

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun UserEditorDialog(
    initial: PanelUser?,
    onDismiss: () -> Unit,
    onSave: (UserEditorValues, String) -> Unit,
    onSaveWithTemplate: ((username: String, templateId: Int, note: String) -> Unit)? = null,
    onApplyTemplateToUser: ((templateId: Int, note: String) -> Unit)? = null,
    session: Session? = null
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val store = remember { SessionStore(context) }
    val isCreating = initial == null

    var username by remember { mutableStateOf(initial?.username ?: "") }
    val usernameErrorKey = if (initial == null) UsernameValidation.validate(username) else null
    var limitGb by remember { mutableStateOf(UserEditorFields.formatDataLimit(initial?.dataLimit ?: 0L)) }
    var limitDirty by remember { mutableStateOf(false) }
    var templateLimitBytes by remember { mutableStateOf<Long?>(null) }
    var templateDurationSeconds by remember { mutableStateOf<Long?>(null) }
    var days by remember {
        mutableStateOf(
            initial?.onHoldDays?.toString()
                ?: initial?.let { user -> DateLogic.remainingDays(user.expire)?.coerceAtLeast(0L)?.toString() }
                ?: ""
        )
    }
    // تا وقتی ادمین به زمان دست نزده، `expire` فرستاده نمی‌شود (نگاه کنید به UserEditorValues.keepExpire).
    var daysDirty by remember { mutableStateOf(false) }
    var durationEdited by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var noteDirty by remember { mutableStateOf(false) }
    var hwid by remember { mutableStateOf(initial?.hwidLimit?.toString() ?: "") }
    var hwidDirty by remember { mutableStateOf(false) }
    var groupIds by remember { mutableStateOf(initial?.groupIds ?: emptyList()) }
    val initialGroupIds = initial?.groupIds ?: emptyList()
    var nextPlanTemplate by remember { mutableStateOf(initial?.nextPlan?.templateId) }
    var nextPlanCarry by remember { mutableStateOf(initial?.nextPlan?.addRemainingTraffic ?: false) }
    // اگر ادمین به «پلنِ بعدی» دست نزند، همان پلنِ فعلیِ کاربر (حتی نوعِ بدونِ قالب با حجم/مدتِ دستی) عیناً برمی‌گردد.
    var nextPlanDirty by remember { mutableStateOf(false) }
    var nextPlanMenu by remember { mutableStateOf(false) }
    val customPlanPreserved = !nextPlanDirty && initial?.nextPlan?.let {
        it.templateId == null && (it.dataLimit != null || it.expireSeconds != null || it.addRemainingTraffic)
    } == true
    // از مقادیرِ فعلیِ کاربر پیش‌پر می‌شوند؛ قبلاً همیشه no_reset/خالی بودند و ذخیرهٔ هر
    // ویرایشی راهبردِ ریستِ کاربر را بی‌صدا به no_reset برمی‌گرداند.
    val initialResetStrategy = initial?.dataLimitResetStrategy?.takeIf { it in TemplateOptions.RESET_STRATEGIES } ?: TemplateOptions.RESET_NO_RESET
    var resetStrategy by remember { mutableStateOf(initialResetStrategy) }
    var autoDeleteDays by remember { mutableStateOf(initial?.autoDeleteDays?.toString() ?: "") }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var templates by remember { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    // وضعیتِ انتخاب‌شده در ویرایشگر: active / on_hold / disabled (پنل فقط همین سه تا را می‌پذیرد).
    val initialEditorStatus = when (initial?.status) { "disabled" -> "disabled"; "on_hold" -> "on_hold"; else -> "active" }
    var editorStatus by remember { mutableStateOf(initialEditorStatus) }
    var statusMenuExpanded by remember { mutableStateOf(false) }
    val isOnHold = editorStatus == "on_hold"
    // مهلت فعال‌سازی (on_hold_timeout) به روز؛ فقط اگر کاربر دست بزند فرستاده می‌شود.
    var onHoldTimeoutDays by remember { mutableStateOf(initial?.onHoldTimeout?.let { DateLogic.remainingDays(it)?.coerceAtLeast(0L)?.toString() } ?: "") }
    var onHoldTimeoutDirty by remember { mutableStateOf(false) }
    var selectedTemplate by remember { mutableStateOf<Int?>(null) }
    var showCalendar by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) }
    var groupSearchQuery by remember { mutableStateOf("") }
    var advancedOpen by remember { mutableStateOf(!isCreating) }

    val randomLabel = stringResource(R.string.ue_random)
    val pickDateLabel = stringResource(R.string.ue_pick_date)
    val closeLabel = stringResource(R.string.ud_close)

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

    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // محافظِ تغییراتِ ذخیره‌نشده — مثلِ ویرایشگرِ کور: فرمِ کثیف با سوایپ یا × یا لغو
    // بی‌هشدار دور ریخته نمی‌شود. کثیفی از همان پرچم‌های dirty فیلدها + مقایسه با
    // مقادیرِ اولیه حساب می‌شود.
    val scope = rememberCoroutineScope()
    var discardConfirm by remember { mutableStateOf(false) }
    val isDirty = limitDirty || daysDirty || durationEdited || noteDirty || hwidDirty || nextPlanDirty || onHoldTimeoutDirty ||
        username != (initial?.username ?: "") || groupIds != initialGroupIds ||
        selectedTemplate != null || editorStatus != initialEditorStatus ||
        resetStrategy != initialResetStrategy || autoDeleteDays != (initial?.autoDeleteDays?.toString() ?: "")
    val requestDismiss: () -> Unit = { if (isDirty) discardConfirm = true else onDismiss() }
    AppModalBottomSheet(
        onDismissRequest = requestDismiss, sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor, tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } }
    ) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 720.dp)
                    .navigationBarsPadding().imePadding().padding(bottom = DsSpacing.Md)
            ) {
                // هدر جدید 28dp
                Row(
                    Modifier.fillMaxWidth().background(theme.cardSurfaceColor).padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    Box(
                        Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        RoundedAppIcon(if (isCreating) AppIcon.UserAdd else AppIcon.Edit, tint = theme.mutedColor, size = 14.dp)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(stringResource(if (isCreating) R.string.ue_create_title else R.string.ue_edit_title), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(if (isCreating) R.string.ue_create_sub else R.string.ue_edit_sub), fontSize = 11.sp, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = requestDismiss).background(theme.searchBgColor)
                            .semantics { contentDescription = closeLabel }.pressScale(0.9f),
                        contentAlignment = Alignment.Center
                    ) { Text("×", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = theme.mutedColor) }
                }
                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = DsSpacing.Lg).padding(top = DsSpacing.Mid, bottom = DsSpacing.Mid),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    // هویت
                    EditorSection(stringResource(R.string.ue_identity)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            Column(Modifier.weight(0.60f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                FieldLabel(stringResource(R.string.ue_username))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                    if (isCreating) {
                                        UserFormTextField(value = username, onValueChange = { username = it.trim() }, placeholder = stringResource(R.string.ue_username_hint), modifier = Modifier.weight(1f))
                                        Box(
                                            Modifier.size(48.dp).clip(DsRadius.Md).clickable { username = store.readUsernamePattern().randomName() }.background(theme.searchBgColor)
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
                                            MrmText(initial?.username.orEmpty(), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                                        }
                                    }
                                }
                                // بازخوردِ فوریِ قواعدِ پنل (۳..۱۲۸، حروف/رقم و - _ @ .، بدونِ کاراکترهای خاصِ پشتِ‌سرِ‌هم) — به‌جای ۴۲۲ بعد از ذخیره.
                                if (isCreating && username.isNotEmpty()) usernameErrorKey?.let { key ->
                                    Text(
                                        when (key) {
                                            UsernameValidation.ERR_LENGTH -> stringResource(R.string.ue_username_err_length)
                                            UsernameValidation.ERR_CHARS -> stringResource(R.string.ue_username_err_chars)
                                            else -> stringResource(R.string.ue_username_err_consecutive)
                                        },
                                        fontSize = 11.sp, color = GlassRed, fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Column(Modifier.weight(0.40f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                FieldLabel(stringResource(R.string.ue_status))
                                val statusColor = when (editorStatus) { "active" -> GlassGreen; "on_hold" -> DsSemantic.Violet; else -> GlassRed }
                                val statusLabel = when (editorStatus) { "active" -> R.string.active; "on_hold" -> R.string.on_hold; else -> R.string.disabled }
                                Box {
                                    Row(
                                        Modifier.padding(vertical = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                                            .clickable(role = Role.Button) { statusMenuExpanded = true }.testTag("user_editor_status")
                                            .background(statusColor.copy(0.10f))
                                            .border(BorderStroke(DsBorder.Hairline, statusColor.copy(0.25f)), DsRadius.Md).pressScale(0.96f)
                                            .padding(horizontal = DsSpacing.Md),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                                    ) {
                                        Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(statusColor))
                                        Text(stringResource(statusLabel), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor, modifier = Modifier.weight(1f), maxLines = 1)
                                        RoundedAppIcon(AppIcon.ChevronDown, tint = statusColor, size = 11.dp)
                                    }
                                }
                            }
                        }
                        if (unsupportedHoldActivation) {
                            Text(stringResource(R.string.ue_on_hold_activation_unavailable), fontSize = 11.sp, color = GlassRed)
                        }
                    }

                    // پلن
                    EditorSection(stringResource(R.string.ue_plan)) {
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(R.string.ue_data_limit))
                            UserFormTextField(
                                value = limitGb,
                                onValueChange = { raw -> limitGb = normalizePersianDigits(raw); limitDirty = true; templateLimitBytes = null },
                                placeholder = stringResource(R.string.ue_data_limit_hint),
                                keyboardType = KeyboardType.Decimal, leading = AppIcon.Storage
                            )
                            if ((isCreating || limitDirty) && templateLimitBytes == null &&
                                UserEditorFields.parseDataLimit(normalizePersianDigits(limitGb)) == null) {
                                Text(stringResource(R.string.ue_data_limit_invalid), fontSize = 11.sp, color = GlassRed)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(if (isOnHold) R.string.ue_on_hold_duration else R.string.ue_expiry))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                UserFormTextField(
                                    value = days, onValueChange = { raw -> val normalized = normalizePersianDigits(raw); days = normalized.filter { c -> c.isDigit() }; daysDirty = true; durationEdited = true; templateDurationSeconds = null },
                                    placeholder = stringResource(R.string.ue_expiry_hint), keyboardType = KeyboardType.Number, leading = AppIcon.Timer, modifier = Modifier.weight(1f)
                                )
                                // تقویم فقط برای تاریخِ انقضای مطلق معنا دارد؛ on_hold مدت نسبی است.
                                if (!isOnHold) Box(
                                    Modifier.size(48.dp).clip(DsRadius.Md).clickable { showCalendar = true }.background(theme.searchBgColor)
                                        .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                                        .semantics { contentDescription = pickDateLabel }.pressScale(0.92f),
                                    contentAlignment = Alignment.Center
                                ) { RoundedAppIcon(AppIcon.Calendar, tint = theme.mutedColor, size = 14.dp) }
                            }
                            if (isOnHold) {
                                val validDuration = durationSeconds != null && durationSeconds in 1L..UserEditorFields.MaxDurationSeconds
                                Text(
                                    stringResource(if (validDuration) R.string.ue_on_hold_hint else R.string.ue_on_hold_days_required),
                                    fontSize = 11.sp, color = if (validDuration) theme.mutedColor else GlassRed, fontWeight = FontWeight.Medium
                                )
                            }
                            // Preset actions wrap while retaining a full touch target.
                            PGWrapRow(modifier = Modifier.fillMaxWidth(), horizontalGap = DsSpacing.Xs, verticalGap = DsSpacing.Xs) {
                                listOf(7, 30, 60, 90, 180, 365).forEach { value ->
                                    Box(
                                        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(DsRadius.Full).clickable { val cur = normalizePersianDigits(days).toIntOrNull() ?: 0; days = (cur + value).toString(); daysDirty = true; durationEdited = true; templateDurationSeconds = null }.background(theme.searchBgColor)
                                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full).pressScale(0.93f)
                                            
                                            .padding(horizontal = DsSpacing.Mid), contentAlignment = Alignment.Center
                                    ) { Text(stringResource(R.string.ue_add_days, value), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.mutedColor) }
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
                            Text(stringResource(R.string.ue_on_hold_timeout_hint), fontSize = 11.sp, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                            if (unsupportedTimeoutClear) {
                                Text(stringResource(R.string.ue_on_hold_timeout_clear_unavailable), fontSize = 11.sp, color = GlassRed)
                            } else if (onHoldTimeoutDirty && timeoutSeconds == null) {
                                Text(stringResource(R.string.ue_on_hold_timeout_invalid), fontSize = 11.sp, color = GlassRed)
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
                                    fontSize = 11.sp, color = theme.mutedColor, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // دسترسی
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        EditorSectionLabel(stringResource(R.string.ue_access))
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().height(44.dp).clip(DsRadius.Full).background(theme.searchBgColor)
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full).padding(DsSpacing.Xxs),
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                            ) {
                                listOf(stringResource(R.string.ue_groups) to AppIcon.Users, stringResource(R.string.ue_templates) to AppIcon.Template).forEachIndexed { index, (label, icon) ->
                                    val sel = activeTab == index
                                    Row(
                                        Modifier.weight(1f).fillMaxHeight().clip(DsRadius.Full).background(if (sel) theme.inkColor else Color.Transparent)
                                            .pressScale(0.96f).clickable { activeTab = index; if (index == 0) selectedTemplate = null },
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                                    ) {
                                        RoundedAppIcon(icon, tint = if (sel) theme.cardSurfaceColor else theme.mutedColor, size = 12.dp)
                                        Spacer(Modifier.width(DsSpacing.Sm))
                                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) theme.cardSurfaceColor else theme.mutedColor)
                                        if (index == 0 && groupIds.isNotEmpty()) {
                                            Spacer(Modifier.width(DsSpacing.Sm))
                                            Box(Modifier.defaultMinSize(minWidth = 14.dp, minHeight = 14.dp).clip(RoundedCornerShape(50)).background(if (sel) theme.cardSurfaceColor else theme.inkColor).padding(horizontal = DsSpacing.Xs), contentAlignment = Alignment.Center) {
                                                Text("${groupIds.size}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (sel) theme.inkColor else theme.cardSurfaceColor, style = TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)))
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedContent(targetState = activeTab, transitionSpec = DsTransition.tabSwitch<Int>(activeTab == 1), label = "editorAccessTab") { tab ->
                                if (tab == 0) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        UserFormTextField(value = groupSearchQuery, onValueChange = { groupSearchQuery = it }, placeholder = stringResource(R.string.ue_search_groups), leading = AppIcon.Search)
                                        if (filteredGroups.isEmpty()) EmptyHint(stringResource(R.string.ue_no_groups))
                                        else filteredGroups.forEach { g ->
                                            val picked = groupIds.contains(g.id)
                                            PickerRow(icon = AppIcon.Folder, label = g.name, selected = picked, onClick = { groupIds = if (picked) groupIds - g.id else groupIds + g.id }) {
                                                CheckboxIcon(selected = picked, onToggle = { groupIds = if (picked) groupIds - g.id else groupIds + g.id })
                                            }
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        if (templates.isEmpty()) EmptyHint(stringResource(R.string.ue_no_templates))
                                        else templates.forEach { t ->
                                            val picked = selectedTemplate == t.id
                                            PickerRow(icon = AppIcon.Template, label = t.name, selected = picked, onClick = {
                                                selectedTemplate = t.id
                                                t.dataLimit?.let { limitGb = UserEditorFields.formatDataLimit(it); templateLimitBytes = it; limitDirty = true }
                                                t.expireDuration?.let {
                                                    days = if (it > 0L) ((it - 1L) / 86_400L + 1L).toString() else "0"
                                                    templateDurationSeconds = it
                                                    daysDirty = true
                                                    durationEdited = true
                                                }
                                            }) {
                                                androidx.compose.animation.AnimatedVisibility(visible = picked, enter = androidx.compose.animation.scaleIn(DsAnim.bouncy()) + androidx.compose.animation.fadeIn(DsAnim.fast()), exit = androidx.compose.animation.scaleOut(DsAnim.exit()) + androidx.compose.animation.fadeOut(DsAnim.exit())) {
                                                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(50)).background(theme.inkColor), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Check, tint = theme.cardSurfaceColor, size = 10.dp) }
                                                }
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
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Md),
                                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                            ) {
                                Text(stringResource(R.string.ue_next_plan_desc), fontSize = 11.sp, color = theme.mutedColor)
                                Box {
                                    Row(
                                        Modifier.padding(vertical = 4.dp).fillMaxWidth().heightIn(min = 48.dp).pgFieldSurface(theme)
                                            .clickable(role = Role.Button) { nextPlanMenu = true }.testTag("user_editor_next_plan")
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
                                        Text(planLabel, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (nextPlanTemplate != null || customPlanPreserved) theme.inkColor else theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("▾", fontSize = 11.sp, color = theme.mutedColor)
                                    }
                                }
                                if (nextPlanTemplate != null) {
                                    Row(Modifier.fillMaxWidth().clip(DsRadius.Md).pressScale(0.99f).clickable { nextPlanCarry = !nextPlanCarry; nextPlanDirty = true }.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        CheckboxIcon(selected = nextPlanCarry, onToggle = { nextPlanCarry = !nextPlanCarry; nextPlanDirty = true })
                                        Text(stringResource(R.string.ue_next_plan_carry), fontSize = 11.sp, color = theme.inkColor, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        EditorSectionLabel(stringResource(R.string.ue_advanced))
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Xs),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            Row(
                                Modifier.padding(vertical = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable { advancedOpen = !advancedOpen }.pressScale(0.985f).padding(horizontal = DsSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                RoundedAppIcon(AppIcon.Tune, tint = theme.mutedColor, size = 13.dp)
                                Text(stringResource(R.string.ue_advanced), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                val rot by animateFloatAsState(targetValue = if (advancedOpen) 180f else 0f, animationSpec = DsAnim.normal(), label = "advChevron")
                                RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 12.dp, modifier = Modifier.graphicsLayer { rotationZ = rot })
                            }
                            androidx.compose.animation.AnimatedVisibility(visible = advancedOpen, enter = DsTransition.expandEnter, exit = DsTransition.expandExit) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Xs, vertical = DsSpacing.Xxs), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_hwid))
                                        UserFormTextField(value = hwid, onValueChange = { raw -> hwid = normalizePersianDigits(raw); hwidDirty = true }, placeholder = stringResource(R.string.ue_hwid_hint), keyboardType = KeyboardType.Number, leading = AppIcon.Device)
                                        Text(stringResource(R.string.ue_hwid_help), fontSize = 11.sp, color = theme.mutedColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
                                        if (!UserEditorFields.validHwidLimit(normalizePersianDigits(hwid))) {
                                            Text(stringResource(R.string.ue_hwid_invalid), fontSize = 11.sp, color = GlassRed)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_reset_strategy))
                                        ChipSelector(values = TemplateOptions.RESET_STRATEGIES, labels = listOf(stringResource(R.string.tpl_reset_no_reset), stringResource(R.string.tpl_reset_day), stringResource(R.string.tpl_reset_week), stringResource(R.string.tpl_reset_month), stringResource(R.string.tpl_reset_year)), selected = resetStrategy, onSelect = { resetStrategy = it })
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_auto_delete))
                                        UserFormTextField(value = autoDeleteDays, onValueChange = { raw -> autoDeleteDays = normalizePersianDigits(raw) },
                                            placeholder = stringResource(R.string.ue_auto_delete_default), keyboardType = KeyboardType.Number,
                                            leading = AppIcon.Delete, enabled = isCreating)
                                        Text(stringResource(if (isCreating) R.string.ue_auto_delete_hint else R.string.ue_auto_delete_edit_unavailable),
                                            fontSize = 11.sp, color = theme.mutedColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
                                        if (isCreating && autoDeleteDays.isNotBlank() && autoDeleteDays.toIntOrNull() == null) {
                                            Text(stringResource(R.string.ue_auto_delete_invalid), fontSize = 11.sp, color = GlassRed)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_note))
                                        UserFormTextField(value = note, onValueChange = { note = it.take(500); noteDirty = true }, placeholder = stringResource(R.string.ue_note_hint), singleLine = false, modifier = Modifier.heightIn(min = 52.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
                Row(Modifier.fillMaxWidth().background(theme.cardSurfaceColor).padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    PGSecondaryButton(text = stringResource(R.string.ue_cancel), onClick = requestDismiss, modifier = Modifier.weight(0.35f))
                    PGPrimaryButton(
                        text = stringResource(if (isCreating) R.string.ue_create else R.string.ue_save), modifier = Modifier.weight(0.65f),
                        icon = if (isCreating) AppIcon.UserAdd else AppIcon.Check, adorned = false,
                        enabled = !(isCreating && usernameErrorKey != null) && !unsupportedHoldActivation &&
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
                            val expire = if (keepsOnHoldDuration) "" else daysValue?.let { LocalDate.now().plusDays(it.toLong()).toString() } ?: ""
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

    if (discardConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.ue_discard_title),
            message = stringResource(R.string.ue_discard_msg),
            confirmLabel = stringResource(R.string.ue_discard_confirm),
            danger = true,
            onDismiss = { discardConfirm = false; scope.launch { sheetState.show() } },
            onConfirm = { discardConfirm = false; onDismiss() }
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
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LocalThemeState.current.mutedColor.copy(0.7f), letterSpacing = 0.3.sp, modifier = Modifier.padding(start = DsSpacing.Xxs))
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
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LocalThemeState.current.mutedColor.copy(0.8f))
}

@Composable
private fun EmptyHint(text: String) {
    val theme = LocalThemeState.current
    Box(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor).padding(vertical = DsSpacing.Mid), contentAlignment = Alignment.Center) { Text(text, fontSize = 11.sp, color = theme.mutedColor) }
}

@Composable
private fun PickerRow(icon: AppIcon, label: String, selected: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable(onClick = onClick).background(if (selected) theme.inkColor.copy(0.06f) else theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, if (selected) theme.inkColor.copy(0.15f) else theme.borderColor), DsRadius.Md).pressScale(0.98f).padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        RoundedAppIcon(icon, tint = if (selected) theme.inkColor else theme.mutedColor, size = 13.dp)
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun UserFormTextField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, keyboardType: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, leading: AppIcon? = null, enabled: Boolean = true) {
    PGFormInput(
        value = value, onValueChange = onValueChange, label = placeholder, placeholder = placeholder,
        modifier = modifier, enabled = enabled, singleLine = singleLine, keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        leading = leading, textStyle = TextStyle(fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
    )
}
