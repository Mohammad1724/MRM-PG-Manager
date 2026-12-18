package com.mrm.pgmanager.ui.dialogs

import androidx.compose.animation.AnimatedContent
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.ui.semantics.liveRegion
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
import com.mrm.pgmanager.ui.designsystem.dsLeavingBlock
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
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
import com.mrm.pgmanager.ui.screens.pickedExpireIsPast
import com.mrm.pgmanager.ui.screens.pickedExpireIsToday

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
    paneTitle: String? = null,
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
        paneTitle = paneTitle,
        content = content
    )
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun UserEditorDialog(
    initial: PanelUser?,
    onDismiss: () -> Unit,
    onSave: (UserEditorValues, String) -> Unit,
    // The whole loaded template, not just its id: after a successful
    // creation the sale recorded in poolland needs its name/volume/
    // duration/affixes, which an id alone cannot supply.
    onSaveWithTemplate: ((username: String, template: UserTemplateItem, note: String) -> Unit)? = null,
    onApplyTemplateToUser: ((template: UserTemplateItem, note: String, resetUsage: Boolean) -> Unit)? = null,
    // ویرایش + قالبِ انتخاب‌شده: اول قالب اعمال می‌شود، بعد ویرایش‌های فرم
    // رویش می‌نشینند تا هیچ‌کدام بی‌صدا دور ریخته نشود.
    onSaveTemplateAndEdits: ((values: UserEditorValues, expire: String, template: UserTemplateItem, resetUsage: Boolean) -> Unit)? = null,
    onRevoked: ((PanelUser) -> Unit)? = null,
    session: Session? = null,
    saving: Boolean = false,
    saveBlocked: Boolean = false,
    saveError: String? = null,
    detailsExit: UserEditorSheetExit? = null,
    onCloseSheet: (() -> Unit)? = null,
    // Bumped by the owner when a save commits; a create sheet plays
    // its exit on the bump instead of being removed in one frame.
    saveCommittedVersion: Long = 0L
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
    // Distinct from "no groups": a failed/forbidden load keeps prior choices
    // and existing groupIds, and offers retry where groups are picked.
    var groupsLoading by drafts.retain("groupsLoading") { mutableStateOf(true) }
    var groupsError by drafts.retain("groupsError") { mutableStateOf<String?>(null) }
    var templates by drafts.retain("templates") { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var templatesLoading by drafts.retain("templatesLoading") { mutableStateOf(true) }
    var templatesFailed by drafts.retain("templatesFailed") { mutableStateOf(false) }
    /**
     * Explicit calendar-picked expiry date (ISO yyyy-MM-dd). Kept apart
     * from the relative [days] field because 0/blank days means
     * "unlimited" there: picking today or a past date must mean
     * expires-today/expired, never silently unlimited.
     */
    var pickedExpireIso by drafts.retain("pickedExpireIso") { mutableStateOf<String?>(null) }
    // وضعیتِ انتخاب‌شده در ویرایشگر: active / on_hold / disabled (پنل فقط همین سه تا را می‌پذیرد).
    val initialEditorStatus = when (initial?.status) { "disabled" -> "disabled"; "on_hold" -> "on_hold"; else -> "active" }
    var editorStatus by drafts.retain("editorStatus") { mutableStateOf(initialEditorStatus) }
    var statusMenuExpanded by drafts.retain("statusMenuExpanded") { mutableStateOf(false) }
    val isOnHold = editorStatus == "on_hold"
    // مهلت فعال‌سازی (on_hold_timeout) به روز؛ فقط اگر کاربر دست بزند فرستاده می‌شود.
    var onHoldTimeoutDays by drafts.retain("onHoldTimeoutDays") { mutableStateOf(initial?.onHoldTimeout?.let { DateLogic.remainingDays(it)?.coerceAtLeast(0L)?.toString() } ?: "") }
    var onHoldTimeoutDirty by drafts.retain("onHoldTimeoutDirty") { mutableStateOf(false) }
    var selectedTemplate by drafts.retain("selectedTemplate") { mutableStateOf<Int?>(null) }
    // Applying a template to an existing user is a renewal: used
    // traffic resets unless the admin turns this off. Creating from
    // a template has no usage to reset and never shows the toggle.
    var templateResetUsage by drafts.retain("templateResetUsage") { mutableStateOf(true) }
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

    suspend fun loadGroups() {
        val current = session ?: run { groupsLoading = false; return }
        groupsLoading = true
        try {
            groups = PanelApi.groups(current)
            groupsError = null
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            groupsError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
        } finally {
            groupsLoading = false
        }
    }

    // Values the form started with, for undoing template-sourced fields
    // when the pick is switched away or dropped. A field the admin typed
    // by hand has templateLimitBytes/templateDurationSeconds == null and
    // is never reset by template switching.
    val initialDaysValue = initial?.onHoldDays?.toString()
        ?: initial?.let { user -> DateLogic.remainingDays(user.expire)?.coerceAtLeast(0L)?.toString() }
        ?: ""
    fun resetTemplateSourcedLimit() {
        if (templateLimitBytes == null) return
        limitGb = UserEditorFields.formatDataLimit(initial?.dataLimit ?: 0L)
        templateLimitBytes = null
        limitDirty = false
    }
    fun resetTemplateSourcedDays() {
        if (templateDurationSeconds == null) return
        days = initialDaysValue
        templateDurationSeconds = null
        daysDirty = false
        durationEdited = false
        pickedExpireIso = null
    }

    suspend fun loadTemplates() {
        val current = session ?: run { templatesLoading = false; return }
        templatesLoading = true; templatesFailed = false
        val templateResult = runCatching { PanelApi.userTemplatesForPicker(current) }
        // Disabled templates cannot create/renew users (panel rejects).
        templates = templateResult.getOrDefault(emptyList()).filter { it.isDisabled != true }
        templatesFailed = templateResult.isFailure
        templatesLoading = false
        // A retained pick naming a deleted (or unverifiable) template
        // is dropped, not applied — and its sourced limit/duration go
        // with it instead of lingering as if typed by hand.
        if (selectedTemplate != null && templates.none { it.id == selectedTemplate }) {
            selectedTemplate = null
            resetTemplateSourcedLimit()
            resetTemplateSourcedDays()
        }
    }

    LaunchedEffect(session) {
        if (session == null) { templatesLoading = false; groupsLoading = false }
        if (session != null) {
            loadGroups()
            loadTemplates()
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
    // 0 is a full template's explicit "no expiry", not an on-hold duration.
    val durationSeconds = templateDurationSeconds?.takeIf { it > 0L } ?: UserEditorFields.onHoldSeconds(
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
    // Revoke is a write like Save: while it runs the form (and Save)
    // locks, and it cannot start while a save is in flight or its
    // result is unconfirmed — the two writes must never race.
    var revokeBusy by remember { mutableStateOf(false) }
    var revokeUnconfirmed by remember { mutableStateOf(false) }
    fun isDirty() = limitDirty || daysDirty || durationEdited || noteDirty || hwidDirty || nextPlanDirty || onHoldTimeoutDirty ||
        username != (initial?.username ?: "") || groupIds != initialGroupIds ||
        selectedTemplate != null || editorStatus != initialEditorStatus ||
        resetStrategy != initialResetStrategy || autoDeleteDays != (initial?.autoDeleteDays?.toString() ?: "")
    // ویرایش‌هایی که ذخیرهٔ «فقط قالب» دور می‌ریخت؛ حجم/مدتِ آمده از خودِ
    // قالب (templateLimitBytes/templateDurationSeconds) ویرایشِ کاربر نیستند
    // و با دست‌کاریِ دستی خالی می‌شوند.
    fun discardedEdits() = UserEditorFields.discardedTemplateEdits(
        statusChanged = editorStatus != initialEditorStatus,
        groupsChanged = if (isCreating) groupIds.isNotEmpty() else groupIds.toSet() != initialGroupIds.toSet(),
        limitManuallyEdited = limitDirty && templateLimitBytes == null,
        daysManuallyEdited = daysDirty && templateDurationSeconds == null,
        hwidChanged = if (isCreating) hwid.isNotBlank() else hwidDirty,
        nextPlanChanged = nextPlanDirty,
        resetStrategyChanged = resetStrategy != initialResetStrategy,
        autoDeleteSet = isCreating && autoDeleteDays.isNotBlank()
    )
    fun effectiveTemplateResetUsage(): Boolean =
        templateResetUsage && com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage")
    fun templateSaveMode() = UserEditorFields.templateSaveMode(
        isCreating = isCreating,
        templateSelected = activeTab == 1 && selectedTemplate != null,
        hasDiscardedEdits = discardedEdits().isNotEmpty(),
        canApplyBoth = onSaveTemplateAndEdits != null
    )
    var templateDiscardConfirm by drafts.retain("templateDiscardConfirm") { mutableStateOf(false) }
    // Standalone sheet state, hoisted so in-content closes (X, discard
    // confirm, save commit) can play the exit. In details mode the
    // details sheet owns the window and this state stays unused.
    val sheetState = rememberAppSheetState {
        when {
            saving || revokeBusy -> false
            // Same as requestExit(false) on a dirty draft (saving is
            // already handled above): ask, never close silently.
            isDirty() -> { discardClosesSheet = false; discardConfirm = true; false }
            else -> true
        }
    }
    fun finishDismiss(closeSheet: Boolean) {
        when {
            closeSheet && onCloseSheet != null -> {
                memory.forget(draftKey)
                onCloseSheet()
            }
            // Return to details inside the same sheet: the
            // details<->edit slide is the animation, no sheet exit.
            detailsExit != null -> dismissDraft()
            // Decision already made (clean, discard confirmed, saved):
            // exit animation, then onDismissRequest (dismissDraft)
            // forgets the draft and removes the sheet. Fallback keeps
            // removal working if the sheet never composed.
            else -> if (!sheetState.closeNow()) dismissDraft()
        }
    }
    val committedAtOpen = remember { saveCommittedVersion }
    LaunchedEffect(saveCommittedVersion) {
        if (isCreating && saveCommittedVersion != committedAtOpen) {
            finishDismiss(closeSheet = false)
        }
    }
    fun requestExit(closeSheet: Boolean) {
        if (saving || revokeBusy) return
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
        CompositionLocalProvider(com.mrm.pgmanager.ui.components.LocalFormEnabled provides (!saving && !revokeBusy)) {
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
                    closeEnabled = !saving && !revokeBusy,
                    page = detailsExit != null,
                    onCloseSheet = if (onCloseSheet != null) ({ requestExit(closeSheet = true) }) else null
                )
                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))

                val density = androidx.compose.ui.platform.LocalDensity.current
                var footerHeightPx by remember { mutableIntStateOf(0) }
                val footerHeight = with(density) { footerHeightPx.toDp() }
                // With the keyboard open, keep the focused field in an unobstructed viewport.
                // Boolean through derivedStateOf: flips once per
                // keyboard open/close, no recomposition per IME frame.
                val imeInsets = WindowInsets.ime
                val overlayActions by remember(density, imeInsets) {
                    androidx.compose.runtime.derivedStateOf {
                        imeInsets.getBottom(density) == 0
                    }
                }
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
                                        UserFormTextField(value = username, onValueChange = { username = it.trim() }, placeholder = stringResource(R.string.ue_username_hint), label = stringResource(R.string.ue_username), modifier = Modifier.weight(1f).focusRequester(usernameFocus))
                                        Box(
                                            Modifier.size(48.dp).clip(DsRadius.Md).clickable(enabled = !saving, role = Role.Button) { username = store.readUsernamePattern().nextName() }.background(theme.searchBgColor)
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
                                if (isCreating) saveError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }
                                // بازخوردِ فوریِ قواعدِ پنل (۳..۱۲۸، حروف/رقم و - _ @ .، بدونِ کاراکترهای خاصِ پشتِ‌سرِ‌هم) — به‌جای ۴۲۲ بعد از ذخیره.
                                if (isCreating && username.isNotEmpty()) usernameErrorKey?.let { key ->
                                    Text(
                                        when (key) {
                                            UsernameValidation.ERR_LENGTH -> stringResource(R.string.ue_username_err_length)
                                            UsernameValidation.ERR_CHARS -> stringResource(R.string.ue_username_err_chars)
                                            else -> stringResource(R.string.ue_username_err_consecutive)
                                        },
                                        fontSize = DsFont.Caption, color = theme.dangerTextColor, fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Column(Modifier.weight(0.40f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                FieldLabel(stringResource(R.string.ue_status))
                                val statusColor = when (editorStatus) { "active" -> GlassGreen; "on_hold" -> DsSemantic.Violet; else -> GlassRed }
                                val statusLabel = when (editorStatus) { "active" -> R.string.active; "on_hold" -> R.string.on_hold; else -> R.string.disabled }
                                val statusTextColor = Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.forTextOn(statusColor.toArgb(), statusColor.copy(0.10f).compositeOver(theme.dialogBgColor).toArgb()))
                                Box {
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                                            .clickable(enabled = !saving, role = Role.Button) { statusMenuExpanded = true }.testTag("user_editor_status")
                                            .background(dsAnimateColor(statusColor.copy(0.10f), "userStatusBackground"))
                                            .border(BorderStroke(DsBorder.Hairline, dsAnimateColor(statusColor.copy(0.25f), "userStatusBorder")), DsRadius.Md).pressScale(0.96f)
                                            .padding(horizontal = DsSpacing.Md),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                                    ) {
                                        Box(Modifier.size(5.dp).clip(DsRadius.Full).background(dsAnimateColor(statusColor, "userStatusDot")))
                                        Text(stringResource(statusLabel), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = statusTextColor, modifier = Modifier.weight(1f), maxLines = 1)
                                        RoundedAppIcon(AppIcon.ChevronDown, tint = statusTextColor, size = 11.dp, modifier = Modifier.dsChevronRotation(statusMenuExpanded))
                                    }
                                }
                            }
                        }
                        if (unsupportedHoldActivation) {
                            Text(stringResource(R.string.ue_on_hold_activation_unavailable), fontSize = DsFont.Caption, color = theme.dangerTextColor)
                        }
                    }

                    // یادداشت — بیرون از «پیشرفته» تا موقعِ ساختِ کاربرِ تازه هم بدونِ
                    // بازکردنِ هیچ بخشی دمِ دست باشد (شکایتِ کاربر ۲۰۲۶-۱۲-۰۶).
                    EditorSection(stringResource(R.string.ue_note)) {
                        UserFormTextField(value = note, onValueChange = { note = it.take(500); noteDirty = true }, placeholder = stringResource(R.string.ue_note_hint), label = stringResource(R.string.ue_note), singleLine = false, modifier = Modifier.heightIn(min = 52.dp))
                    }

                    // پلن
                    EditorSection(stringResource(R.string.ue_plan)) {
                        val limitField: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier, verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(R.string.ue_data_limit))
                            UserFormTextField(
                                value = limitGb,
                                onValueChange = { raw -> limitGb = normalizePersianDigits(raw); limitDirty = true; templateLimitBytes = null },
                                placeholder = stringResource(R.string.ue_data_limit_hint), label = stringResource(R.string.ue_data_limit),
                                keyboardType = KeyboardType.Decimal, leading = AppIcon.Storage
                            )
                            if ((isCreating || limitDirty) && templateLimitBytes == null &&
                                UserEditorFields.parseDataLimit(normalizePersianDigits(limitGb)) == null) {
                                Text(stringResource(R.string.ue_data_limit_invalid), fontSize = DsFont.Caption, color = theme.dangerTextColor)
                            }
                        }
                        }
                        val expiryField: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier, verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            FieldLabel(stringResource(if (isOnHold) R.string.ue_on_hold_duration else R.string.ue_expiry))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                UserFormTextField(
                                    value = days, onValueChange = { raw -> val normalized = normalizePersianDigits(raw); days = normalized; daysDirty = true; durationEdited = true; templateDurationSeconds = null; pickedExpireIso = null },
                                    placeholder = stringResource(R.string.ue_expiry_hint), label = stringResource(if (isOnHold) R.string.ue_on_hold_duration else R.string.ue_expiry), keyboardType = KeyboardType.Number, leading = AppIcon.Timer, modifier = Modifier.weight(1f)
                                )
                                // تقویم فقط برای تاریخِ انقضای مطلق معنا دارد؛ on_hold مدت نسبی است.
                                if (!isOnHold) Box(
                                    Modifier.size(48.dp).clip(DsRadius.Md).clickable(enabled = !saving, role = Role.Button) { showCalendar = true }.background(theme.searchBgColor)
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
                                daysDirty = true; durationEdited = true; templateDurationSeconds = null; pickedExpireIso = null
                            }
                            if ((isCreating || daysDirty) && !isOnHold && pickedExpireIso == null && (days.isBlank() || normalizePersianDigits(days).toIntOrNull() == 0)) {
                                Text(stringResource(R.string.ux_unlimited_days), fontSize = DsFont.Caption, color = theme.mutedColor)
                            }
                            if (!isOnHold && pickedExpireIsPast(pickedExpireIso)) {
                                Text(stringResource(R.string.ue_expire_past_warning), fontSize = DsFont.Caption, color = theme.dangerTextColor, fontWeight = FontWeight.Medium)
                            } else if (!isOnHold && pickedExpireIsToday(pickedExpireIso)) {
                                Text(stringResource(R.string.ue_expire_today_warning), fontSize = DsFont.Caption, color = theme.warningTextColor, fontWeight = FontWeight.Medium)
                            }
                            if (isOnHold) {
                                val validDuration = durationSeconds != null && durationSeconds in 1L..UserEditorFields.MaxDurationSeconds
                                Text(
                                    stringResource(if (validDuration) R.string.ue_on_hold_hint else R.string.ue_on_hold_days_required),
                                    fontSize = DsFont.Caption, color = if (validDuration) theme.mutedColor else theme.dangerTextColor, fontWeight = FontWeight.Medium
                                )
                            }
                            // Preset actions wrap while retaining a full touch target.
                            PGWrapRow(modifier = Modifier.fillMaxWidth(), horizontalGap = DsSpacing.Xs, verticalGap = DsSpacing.Xs) {
                                listOf(7, 30, 60, 90, 180, 365).forEach { value ->
                                    Box(
                                        Modifier.heightIn(min = 48.dp).clip(DsRadius.Md).clickable(enabled = !saving, role = Role.Button) { val cur = normalizePersianDigits(days).toIntOrNull() ?: 0; days = (cur + value).toString(); daysDirty = true; durationEdited = true; templateDurationSeconds = null; pickedExpireIso = null }.pressScale(0.93f).padding(vertical = DsSpacing.Sm)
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
                                placeholder = stringResource(R.string.ue_expiry_hint), label = stringResource(R.string.ue_on_hold_timeout), keyboardType = KeyboardType.Number, leading = AppIcon.Calendar
                            )
                            Text(stringResource(R.string.ue_on_hold_timeout_hint), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                            if (unsupportedTimeoutClear) {
                                Text(stringResource(R.string.ue_on_hold_timeout_clear_unavailable), fontSize = DsFont.Caption, color = theme.dangerTextColor)
                            } else if (onHoldTimeoutDirty && timeoutSeconds == null) {
                                Text(stringResource(R.string.ue_on_hold_timeout_invalid), fontSize = DsFont.Caption, color = theme.dangerTextColor)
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
                                            .clickable(enabled = !saving, role = Role.Button) { activeTab = index }.pressScale(0.96f)
                                            .padding(vertical = DsSpacing.Xxs)
                                            .background(if (sel) theme.primaryFill else Color.Transparent, DsRadius.Full),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                                    ) {
                                        RoundedAppIcon(icon, tint = if (sel) theme.onPrimary else theme.mutedColor, size = 12.dp)
                                        Spacer(Modifier.width(DsSpacing.Sm))
                                        Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = if (sel) theme.onPrimary else theme.mutedColor)
                                        if (index == 0 && groupIds.isNotEmpty()) {
                                            Spacer(Modifier.width(DsSpacing.Sm))
                                            Box(Modifier.defaultMinSize(minWidth = 14.dp, minHeight = 14.dp).clip(DsRadius.Full).background(if (sel) theme.onPrimary else theme.inkColor).padding(horizontal = DsSpacing.Xs), contentAlignment = Alignment.Center) {
                                                Text("${groupIds.size}", fontSize = DsFont.Caption, fontWeight = FontWeight.ExtraBold, color = if (sel) theme.primaryFill else theme.cardSurfaceColor, style = TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)))
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedContent(targetState = activeTab, transitionSpec = DsTransition.tabSwitch<Int>(activeTab == 1), label = "editorAccessTab") { tab ->
                                if (tab == 0) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                                        UserFormTextField(value = groupSearchQuery, onValueChange = { groupSearchQuery = it }, placeholder = stringResource(R.string.ue_search_groups), leading = AppIcon.Search, compact = true)
                                        AnimatedEmptyHint(
                                            visible = groupsLoading && groups.isEmpty() && groupIds.isEmpty(),
                                            text = stringResource(R.string.bt_loading)
                                        )
                                        run {
                                            var retainedGroupsError by remember { mutableStateOf(groupsError) }
                                            SideEffect { if (groupsError != null) retainedGroupsError = groupsError }
                                            DsBannerSlot(visible = groupsError != null) {
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs),
                                                    modifier = Modifier.dsLeavingBlock(groupsError == null)
                                                ) {
                                                    EmptyHint(retainedGroupsError ?: stringResource(R.string.groups_load_failed))
                                                    PGSecondaryButton(stringResource(R.string.retry),
                                                        onClick = { scope.launch { loadGroups() } })
                                                }
                                            }
                                            AnimatedEmptyHint(
                                                visible = groupsError == null && groupsLoading &&
                                                    groups.isEmpty() && groupIds.isNotEmpty(),
                                                text = stringResource(R.string.bt_loading)
                                            )
                                            AnimatedEmptyHint(
                                                visible = filteredGroups.isEmpty() &&
                                                    groupIds.all { id -> groups.any { it.id == id } } &&
                                                    groupsError == null && !groupsLoading,
                                                text = stringResource(R.string.ue_no_groups)
                                            )
                                            filteredGroups.forEach { g ->
                                                val picked = groupIds.contains(g.id)
                                                PickerRow(icon = AppIcon.Folder, label = g.name, selected = picked, onClick = { groupIds = if (picked) groupIds - g.id else groupIds + g.id }) {
                                                    CheckboxIcon(selected = picked, onToggle = { groupIds = if (picked) groupIds - g.id else groupIds + g.id }, itemName = g.name)
                                                }
                                            }
                                            // Selected groups missing from the loaded list
                                            // (load failed / no permission / deleted) stay
                                            // visible and removable, never silently kept.
                                            groupIds.filter { id -> groups.none { it.id == id } }.forEach { id ->
                                                PickerRow(icon = AppIcon.Folder, label = "#$id", selected = true,
                                                    onClick = { groupIds = groupIds - id }) {
                                                    CheckboxIcon(selected = true, onToggle = { groupIds = groupIds - id })
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                                        AnimatedEmptyHint(
                                            visible = templatesLoading || templatesFailed || templates.isEmpty(),
                                            text = stringResource(
                                                when {
                                                    templatesLoading -> R.string.bt_loading
                                                    templatesFailed -> R.string.bt_load_failed
                                                    else -> R.string.ue_no_templates
                                                }
                                            )
                                        )
                                        if (!templatesLoading && !templatesFailed) templates.forEach { t ->
                                            val picked = selectedTemplate == t.id
                                            val pickTemplate: () -> Unit = {
                                                if (picked) {
                                                    // Tapping the picked template
                                                    // again unpicks it; fields it
                                                    // sourced return to the
                                                    // starting values.
                                                    selectedTemplate = null
                                                    resetTemplateSourcedLimit()
                                                    resetTemplateSourcedDays()
                                                } else {
                                                    selectedTemplate = t.id
                                                    pickedExpireIso = null
                                                    // Switching templates must
                                                    // not retain the previous
                                                    // template's volume/duration.
                                                    // A full template's null is
                                                    // explicit unlimited/no-expiry
                                                    // (0); a simple entry's null
                                                    // is unknown, so sourced
                                                    // fields reset instead of
                                                    // posing as this template's.
                                                    if (t.detailsKnown) {
                                                        limitGb = UserEditorFields.formatDataLimit(t.dataLimit ?: 0L)
                                                        templateLimitBytes = t.dataLimit ?: 0L
                                                        limitDirty = true
                                                        days = t.expireDuration?.let {
                                                            ((it - 1L) / 86_400L + 1L).toString()
                                                        } ?: "0"
                                                        templateDurationSeconds = t.expireDuration ?: 0L
                                                        daysDirty = true
                                                        durationEdited = true
                                                    } else {
                                                        resetTemplateSourcedLimit()
                                                        resetTemplateSourcedDays()
                                                    }
                                                }
                                            }
                                            PickerRow(icon = AppIcon.Template, label = t.name, selected = picked, onClick = pickTemplate) {
                                                CheckboxIcon(selected = picked, onToggle = pickTemplate, itemName = t.name)
                                            }
                                        }
                                        // Overwrite disclosure for the picked
                                        // template, before Save is pressed.
                                        templates.firstOrNull { it.id == selectedTemplate }?.let { pickedTemplate ->
                                            Text(
                                                stringResource(R.string.ue_template_overwrite_warning, pickedTemplate.name),
                                                fontSize = DsFont.Caption,
                                                color = theme.warningTextColor,
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (!isCreating) TemplateResetUsageOption(
                                                template = pickedTemplate,
                                                resetUsage = templateResetUsage,
                                                onResetUsageChange = { templateResetUsage = it },
                                                enabled = !saving
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    run {
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            EditorSectionLabel(stringResource(R.string.ue_next_plan))
                            Column(
                                Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
                                verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                            ) {
                                Text(stringResource(R.string.ue_next_plan_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
                                when {
                                    templatesLoading -> Text(
                                        stringResource(R.string.bt_loading),
                                        fontSize = DsFont.Caption, color = theme.mutedColor
                                    )
                                    templatesFailed -> Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        Text(
                                            stringResource(R.string.ue_next_plan_templates_unavailable),
                                            fontSize = DsFont.Caption, color = theme.dangerTextColor
                                        )
                                        PGSecondaryButton(
                                            stringResource(R.string.retry),
                                            onClick = { scope.launch { loadTemplates() } },
                                            enabled = !saving
                                        )
                                    }
                                    templates.isEmpty() -> Text(
                                        stringResource(R.string.ue_next_plan_no_templates),
                                        fontSize = DsFont.Caption, color = theme.mutedColor
                                    )
                                }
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
                                        RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 12.dp, modifier = Modifier.dsChevronRotation(nextPlanMenu))
                                    }
                                }
                                if (nextPlanTemplate != null) {
                                    Row(Modifier.fillMaxWidth().clip(DsRadius.Md).pressScale(0.99f).clickable(enabled = !saving, role = Role.Button) { nextPlanCarry = !nextPlanCarry; nextPlanDirty = true }.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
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
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable(enabled = !saving, role = Role.Button) { advancedOpen = !advancedOpen }.pressScale(0.985f).padding(horizontal = DsSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                RoundedAppIcon(AppIcon.Tune, tint = theme.mutedColor, size = 13.dp)
                                Text(stringResource(R.string.ue_advanced), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 12.dp, modifier = Modifier.dsChevronRotation(advancedOpen))
                            }
                            DsAccordionContent(expanded = advancedOpen) {
                                Column(Modifier.fillMaxWidth().padding(start = DsSpacing.Xs, end = DsSpacing.Xs, bottom = DsSpacing.Xs), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_hwid))
                                        UserFormTextField(value = hwid, onValueChange = { raw -> hwid = normalizePersianDigits(raw); hwidDirty = true }, placeholder = stringResource(R.string.ue_hwid_hint), label = stringResource(R.string.ue_hwid), keyboardType = KeyboardType.Number, leading = AppIcon.Device)
                                        Text(stringResource(R.string.ue_hwid_help), fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
                                        if (!UserEditorFields.validHwidLimit(normalizePersianDigits(hwid))) {
                                            Text(stringResource(R.string.ue_hwid_invalid), fontSize = DsFont.Caption, color = theme.dangerTextColor)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_reset_strategy))
                                        ChipSelector(values = TemplateOptions.RESET_STRATEGIES, labels = listOf(stringResource(R.string.tpl_reset_no_reset), stringResource(R.string.tpl_reset_day), stringResource(R.string.tpl_reset_week), stringResource(R.string.tpl_reset_month), stringResource(R.string.tpl_reset_year)), selected = resetStrategy, compact = true, onSelect = { resetStrategy = it })
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                        FieldLabel(stringResource(R.string.ue_auto_delete))
                                        UserFormTextField(value = autoDeleteDays, onValueChange = { raw -> autoDeleteDays = normalizePersianDigits(raw) },
                                            placeholder = stringResource(R.string.ue_auto_delete_default), label = stringResource(R.string.ue_auto_delete), keyboardType = KeyboardType.Number,
                                            leading = AppIcon.Delete, enabled = isCreating)
                                        Text(stringResource(if (isCreating) R.string.ue_auto_delete_hint else R.string.ue_auto_delete_edit_unavailable),
                                            fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.padding(start = DsSpacing.Xxs))
                                        if (isCreating && !UserEditorFields.validAutoDeleteDays(autoDeleteDays)) {
                                            Text(stringResource(R.string.ue_auto_delete_invalid), fontSize = DsFont.Caption, color = theme.dangerTextColor)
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
                            Modifier.fillMaxWidth().clip(DsRadius.Md).clickable(enabled = !saving && !revokeBusy && !saveBlocked && !revokeUnconfirmed, role = Role.Button) { revokeConfirm = true }.background(revokeFill).border(BorderStroke(DsBorder.Hairline, GlassRed.copy(0.15f)), DsRadius.Md)
                                .pressScale(0.98f).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Mid),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            RoundedAppIcon(AppIcon.Reset, tint = theme.dangerTextColor, size = 14.dp)
                            Text(stringResource(R.string.ud_revoke), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = revokeText, modifier = Modifier.weight(1f))
                            RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = 16.dp)
                        }
                        if (revokeUnconfirmed) Text(
                            stringResource(R.string.err_write_unconfirmed),
                            color = theme.dangerTextColor,
                            fontSize = DsFont.Caption
                        )
                    }
                }

                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .onSizeChanged { footerHeightPx = it.height }
                        .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                ) {
                    saveError?.let { FloatingEditorMessage(it, theme.dangerTextColor) }
                    if ((isCreating || daysDirty) && !com.mrm.pgmanager.utils.FormDuration.isValidDays(days)) {
                        FloatingEditorMessage(stringResource(R.string.ux_invalid_days), theme.dangerTextColor)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    PGSecondaryButton(
                        text = stringResource(R.string.ue_cancel), onClick = requestDismiss,
                        modifier = Modifier.weight(0.35f).then(
                            if (overlayActions) Modifier.background(theme.dialogBgColor, DsRadius.Full) else Modifier
                        ),
                        enabled = !saving && !revokeBusy
                    )
                    PGPrimaryButton(
                        // برچسبِ جدا وقتی قالب انتخاب شده تا معلوم باشد ذخیره
                        // دقیقاً چه می‌کند (ساخت از قالب / قالب + ویرایش‌ها).
                        text = stringResource(
                            when {
                                activeTab == 1 && selectedTemplate != null && isCreating ->
                                    R.string.ue_create_from_template
                                activeTab == 1 && selectedTemplate != null ->
                                    R.string.ue_apply_template_save
                                isCreating -> R.string.ue_create
                                else -> R.string.ue_save
                            }
                        ), modifier = Modifier.weight(0.65f),
                        icon = if (isCreating) AppIcon.UserAdd else AppIcon.Check, adorned = false,
                        loading = saving,
                        enabled = !saving && !revokeBusy && !saveBlocked && ((!isCreating && !daysDirty) || pickedExpireIso != null || com.mrm.pgmanager.utils.FormDuration.isValidDays(days)) && !(isCreating && usernameErrorKey != null) && !unsupportedHoldActivation &&
                            (!isOnHold || (durationSeconds != null && durationSeconds in 1L..UserEditorFields.MaxDurationSeconds &&
                                (!onHoldTimeoutDirty || timeoutSeconds != null) && !unsupportedTimeoutClear)) &&
                            ((!isCreating && !limitDirty) || templateLimitBytes != null ||
                                UserEditorFields.parseDataLimit(normalizePersianDigits(limitGb)) != null) &&
                            UserEditorFields.validHwidLimit(normalizePersianDigits(hwid)) &&
                            (!isCreating || UserEditorFields.validAutoDeleteDays(autoDeleteDays)),
                        onClick = {
                            val normalizedDays = normalizePersianDigits(days)
                            val normalizedLimit = normalizePersianDigits(limitGb)
                            val normalizedHwid = normalizePersianDigits(hwid)
                            val normalizedAutoDelete = normalizePersianDigits(autoDeleteDays)
                            val daysValue = normalizedDays.toIntOrNull()?.takeIf { it >= 0 }
                            // کاربرِ on_hold (چه بماند چه غیرفعال شود) expire ندارد؛ فیلدِ روز برایش «مدت» است نه تاریخ.
                            val keepsOnHoldDuration = isOnHold || (initial?.status == "on_hold" && editorStatus == "disabled")
                            val expire = when {
                                keepsOnHoldDuration -> ""
                                // Explicit picked date wins, including past
                                // dates (expired) and today (end of today).
                                pickedExpireIso != null -> pickedExpireIso!!
                                else -> daysValue?.takeIf { it > 0 }?.let { LocalDate.now().plusDays(it.toLong()).toString() } ?: ""
                            }
                            // ویرایشِ بدونِ دست‌زدن به زمان → expire فرستاده نمی‌شود (کاربرِ منقضی دوباره زنده نمی‌شود).
                            val transitioningFromHold = initial?.status == "on_hold" && editorStatus == "active"
                            val keepExpire = !isCreating && (
                                (initial?.status == "on_hold" && editorStatus == "disabled") ||
                                    (!daysDirty && !transitioningFromHold)
                                )
                            val parsedHwid = normalizedHwid.trim().toIntOrNull()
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
                            val autoDeleteToSend = if (isCreating) normalizedAutoDelete.trim().toIntOrNull() else null
                            val planToSend = if (isCreating || nextPlanDirty) NextPlan(templateId = nextPlanTemplate, addRemainingTraffic = nextPlanCarry) else null
                            val mode = templateSaveMode()
                            val applyBoth = mode == UserEditorFields.TemplateSaveMode.APPLY_BOTH
                            val values = UserEditorValues(
                                username, normalizedLimit.toDoubleOrNull() ?: 0.0, note, hwidValue, groupIds,
                                resetStrategy = resetToSend, autoDeleteDays = autoDeleteToSend,
                                // در اعمالِ هر دو، حجم/مدتِ خودِ قالب دوباره
                                // فرستاده نمی‌شوند (قالب همان‌ها را نشانده)؛
                                // فقط ویرایشِ دستیِ بعد از انتخاب قالب می‌رود.
                                keepExpire = keepExpire || (applyBoth && templateDurationSeconds != null),
                                nextPlan = planToSend, status = statusToSend, onHoldExpireSeconds = onHoldSeconds,
                                onHoldTimeoutSeconds = editedTimeoutSeconds,
                                dataLimitBytes = templateLimitBytes ?: UserEditorFields.parseDataLimit(normalizedLimit),
                                keepDataLimit = (!isCreating && !limitDirty) ||
                                    (applyBoth && templateLimitBytes != null),
                                clearHwidLimit = clearHwidLimit,
                                keepNote = !isCreating && !noteDirty,
                                keepGroupIds = !isCreating && groupIds.toSet() == initial?.groupIds?.toSet()
                            )
                            when (mode) {
                                UserEditorFields.TemplateSaveMode.APPLY_BOTH ->
                                    onSaveTemplateAndEdits!!(
                                        values, expire,
                                        templates.first { it.id == selectedTemplate },
                                        effectiveTemplateResetUsage()
                                    )
                                UserEditorFields.TemplateSaveMode.CONFIRM_DISCARD ->
                                    templateDiscardConfirm = true
                                UserEditorFields.TemplateSaveMode.NORMAL ->
                                    if (activeTab == 1 && selectedTemplate != null && isCreating && onSaveWithTemplate != null) {
                                        onSaveWithTemplate(
                                            username,
                                            templates.first { it.id == selectedTemplate },
                                            note
                                        )
                                    } else if (activeTab == 1 && selectedTemplate != null && !isCreating && onApplyTemplateToUser != null) {
                                        onApplyTemplateToUser(
                                            templates.first { it.id == selectedTemplate },
                                            note,
                                            effectiveTemplateResetUsage()
                                        )
                                    } else onSave(values, expire)
                            }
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
        UserSheet(state = sheetState, onDismiss = dismissDraft, paneTitle = stringResource(if (isCreating) R.string.ue_create_title else R.string.ue_edit_title)) { form() }
    }

    if (revokeConfirm && session != null && initial != null) ConfirmActionDialog(
        title = stringResource(R.string.ud_revoke_title),
        // Revoking closes the editor; unsaved edits are discarded, and
        // that must be said before confirming, not discovered after.
        message = stringResource(R.string.ud_revoke_msg) + "\n\n" + initial.username +
            if (isDirty()) "\n\n" + stringResource(R.string.ue_revoke_discard_msg) else "",
        danger = true,
        busy = revokeBusy,
        onDismiss = { if (!revokeBusy) revokeConfirm = false },
        onConfirm = {
            if (!saving && !revokeBusy && !saveBlocked && !revokeUnconfirmed) {
                revokeBusy = true
                scope.launch {
                    try {
                        val updated = PanelApi.revokeSubscription(session, initial)
                        com.mrm.pgmanager.ui.feedback.AppFeedback.success(revokedMsg)
                        onRevoked?.invoke(updated)
                        revokeConfirm = false
                        finishDismiss(closeSheet = false)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        revokeConfirm = false
                        // An unconfirmed revoke may already have rotated
                        // the link; block a blind second revoke.
                        revokeUnconfirmed =
                            com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) ==
                                com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                            com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                        )
                    } finally {
                        revokeBusy = false
                    }
                }
            } else {
                revokeConfirm = false
            }
        }
    )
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
    if (templateDiscardConfirm && selectedTemplate != null) {
        val discardedLabels = discardedEdits().map { key ->
            stringResource(
                when (key) {
                    "status" -> R.string.ue_status
                    "groups" -> R.string.ue_groups
                    "dataLimit" -> R.string.ue_data_limit
                    "expiry" -> R.string.ue_expiry
                    "hwid" -> R.string.ue_hwid
                    "nextPlan" -> R.string.ue_next_plan
                    "resetStrategy" -> R.string.ue_reset_strategy
                    else -> R.string.ue_auto_delete
                }
            )
        }
        ConfirmActionDialog(
            title = stringResource(R.string.ue_template_discard_title),
            message = stringResource(
                R.string.ue_template_discard_msg,
                discardedLabels.joinToString("، ")
            ),
            confirmLabel = stringResource(R.string.ue_template_only_confirm),
            danger = true,
            onDismiss = { templateDiscardConfirm = false },
            onConfirm = {
                templateDiscardConfirm = false
                if (isCreating) onSaveWithTemplate?.invoke(
                    username,
                    templates.first { it.id == selectedTemplate },
                    note
                )
                else onApplyTemplateToUser?.invoke(
                    templates.first { it.id == selectedTemplate },
                    note,
                    effectiveTemplateResetUsage()
                )
            }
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
        // Start from the date actually in effect (picked, else the user's
        // current expiry, else today+days), not always today.
        val calendarStartIso = pickedExpireIso
            ?: initial?.expire?.takeIf { DateLogic.expiryDate(it) != null }?.let { DateLogic.expiryDate(it).toString() }
            ?: normalizePersianDigits(days).toLongOrNull()?.takeIf { it > 0L }
                ?.let { LocalDate.now().plusDays(it).toString() }
        ShamsiCalendarPickerDialog(
            initialDateShamsi = calendarStartIso?.let { JalaliCalendar.isoToShamsi(it) }
                ?.takeIf { it.isNotBlank() } ?: JalaliCalendar.todayJalali().toString(),
            onDismiss = { showCalendar = false }
        ) { shamsi ->
            val iso = JalaliCalendar.shamsiToIso(shamsi).take(10)
            val parsed = runCatching { LocalDate.parse(iso) }.getOrNull()
            if (parsed != null) {
                pickedExpireIso = iso
                // Signed on purpose: a past date shows negative days and
                // the past-date warning, instead of collapsing to
                // 0 = unlimited.
                days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), parsed).toString()
            }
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
    Box(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
            .padding(vertical = DsSpacing.Mid)
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = DsFont.Caption, color = theme.mutedColor) }
}

/**
 * [EmptyHint] with an animated arrival/departure for loading / error /
 * empty states inside the editor tabs; the leaving text is retained
 * and blocked from semantics while it shrinks away.
 */
@Composable
private fun AnimatedEmptyHint(visible: Boolean, text: String) {
    var retained by remember { mutableStateOf(text) }
    SideEffect { if (visible) retained = text }
    DsBannerSlot(visible = visible) {
        Box(Modifier.dsLeavingBlock(!visible)) { EmptyHint(retained) }
    }
}

@Composable
private fun PickerRow(icon: AppIcon, label: String, selected: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable(onClick = onClick).padding(vertical = DsSpacing.Xs).background(dsAnimateColor(if (selected) theme.inkColor.copy(0.06f) else theme.searchBgColor, "userEditorChoiceBackground"), DsRadius.Md)
            .border(BorderStroke(DsBorder.Hairline, dsAnimateColor(if (selected) theme.inkColor.copy(0.15f) else theme.borderColor, "userEditorChoiceBorder")), DsRadius.Md).pressScale(0.98f).padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        RoundedAppIcon(icon, tint = dsAnimateColor(if (selected) theme.inkColor else theme.mutedColor, "userEditorChoiceIcon"), size = 13.dp)
        Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun UserFormTextField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, keyboardType: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, leading: AppIcon? = null, enabled: Boolean = true, compact: Boolean = false, label: String = placeholder) {
    PGFormInput(
        value = value, onValueChange = onValueChange, label = label, placeholder = placeholder,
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
