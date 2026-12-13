package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.SheetRubberOvershootMaxDp
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.AdminCustomVariableRow
import com.mrm.pgmanager.data.model.AdminEditorFields
import com.mrm.pgmanager.data.model.AdminNotificationToggles
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.PanelAdmin
import com.mrm.pgmanager.data.model.PanelAdminRole
import com.mrm.pgmanager.data.model.PanelCustomVariable
import com.mrm.pgmanager.data.model.PanelRoleLimits
import com.mrm.pgmanager.data.model.PermissionScope
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserEditorFields
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.model.UsernameValidation
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.LocalFormEnabled
import com.mrm.pgmanager.ui.components.LocalPageActive
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGDangerButton
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGSegmentedControl
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.dialogs.CheckboxGlyph
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.OptionPickerDialog
import com.mrm.pgmanager.ui.components.PickerOptionRow
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * ویرایشگرهایِ «اپراتورها و نقش‌ها» — صفحه‌های درختی (نه پنجرهٔ Dialog؛ روی گوشیِ
 * کاربر پنجره‌های تمام‌صفحه بلندتر از نمایشگر رندر می‌شوند).
 *
 * بدنهٔ ذخیره دقیقاً همان فیلدهایی است که این فرم‌ها مدیریت می‌کنند؛ برای نقش،
 * ساخت از JSON خامِ پنل شروع می‌شود تا کلیدهای ناشناخته دست نخورند. رمزِ ادمین
 * فقط داخلِ همین فرم روی گوشی گرفته و مستقیم به پنلِ خودِ کاربر فرستاده می‌شود.
 */

// ─── اسکلتِ مشترکِ صفحهٔ ویرایش ───

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun EditorPageScaffold(
    title: String,
    subtitle: String,
    icon: AppIcon = AppIcon.Edit,
    onBack: () -> Unit,
    saving: Boolean,
    deleting: Boolean = false,
    blocked: Boolean = false,
    saveLabel: String,
    onSave: () -> Unit,
    /** False for an untouched edit form: no empty write to the panel. */
    saveEnabled: Boolean = true,
    // حذف در فوتر است (کپسولِ خطرِ دورخطی)، نه دکمهٔ خنثیِ تمام‌عرضِ تهِ اسکرول.
    deleteLabel: String? = null,
    onDelete: (() -> Unit)? = null,
    error: String?,
    onDismissError: () -> Unit,
    userFormStyle: Boolean = false,
    saveIcon: AppIcon? = null,
    sheetState: com.mrm.pgmanager.ui.designsystem.AppSheetState? = null,
    onSheetDismiss: () -> Unit = onBack,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    // One busy gate for the whole editor: while a save OR a delete is in
    // flight, the footer and every form control (via LocalFormEnabled, the
    // mechanism the other editors use) stop accepting edits that the
    // in-flight request would silently drop or race.
    val busy = saving || deleting
    val footer: @Composable (Modifier, Boolean) -> Unit = { footerModifier, floating ->
        Column(footerModifier.fillMaxWidth()) {
            error?.let { message ->
                // Pinned above the footer and dismissible again: the close
                // target is a full 48dp, the message keeps its scroll cap.
                val closeLabel = stringResource(R.string.cd_close)
                Row(
                    Modifier.fillMaxWidth().padding(end = DsSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InfraEditorError(message, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(DsComponent.MinTouchTarget)
                            .clickable(role = Role.Button) { onDismissError() }
                            .semantics { contentDescription = closeLabel },
                        contentAlignment = Alignment.Center
                    ) {
                        RoundedAppIcon(AppIcon.Close, tint = theme.mutedColor, size = DsComponent.IconSm)
                    }
                }
            }
            if (deleteLabel != null && onDelete != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Xl)) {
                    PGDangerButton(text = deleteLabel, onClick = onDelete,
                        icon = AppIcon.Delete, enabled = !busy && !blocked, loading = deleting)
                }
            }
            InfraEditorFooter(cancelLabel = stringResource(R.string.cancel), saveLabel = saveLabel,
                onCancel = onBack, onSave = onSave, saveEnabled = saveEnabled && !blocked,
                saving = saving, busy = busy, userFormStyle = userFormStyle, saveIcon = saveIcon, floating = floating)
        }
    }
    val formBody: @Composable (Modifier, androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp) -> Unit = { modifier, insideClearance, outsideClearance ->
        val bodyPadding = if (userFormStyle) DsSpacing.Mid else DsSpacing.Lg
        CompositionLocalProvider(LocalFormEnabled provides (!busy && !blocked)) {
            Column(
                modifier.fillMaxWidth().padding(bottom = outsideClearance)
                    .then(if (sheetState != null) Modifier.testTag("editor_sheet_scroll") else Modifier)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (userFormStyle) DsSpacing.Lg else DsSpacing.Xl)
                    .padding(top = bodyPadding, bottom = (if (sheetState == null) bodyPadding else DsSpacing.Xs) + insideClearance),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                content = content
            )
        }
    }
    val form: @Composable () -> Unit = {
        Column(
            // Sheet mode must fill the detent body exactly: wrapping content
            // left the floating footer mid-sheet on short forms (empty
            // detent space below it) and past the visible bottom on long
            // ones. Page mode already filled its page.
            Modifier.fillMaxSize().background(theme.dialogBgColor),
            verticalArrangement = Arrangement.spacedBy(if (userFormStyle) DsSpacing.Xs else DsSpacing.Mid)
        ) {
            InfraEditorHeader(icon = icon, title = title, subtitle = subtitle,
                page = sheetState == null, onClose = onBack, closeEnabled = !busy,
                closeTag = if (sheetState != null) "editor_sheet_close" else null)
            if (sheetState == null) {
                formBody(Modifier.weight(1f), 0.dp, 0.dp)
                footer(Modifier, false)
            } else {
                val density = LocalDensity.current
                val imeInsets = WindowInsets.ime
                val floating by remember(density, imeInsets) {
                    androidx.compose.runtime.derivedStateOf {
                        imeInsets.getBottom(density) == 0
                    }
                }
                var footerHeightPx by remember { mutableStateOf(0) }
                val clearance = with(density) { footerHeightPx.toDp() }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    // Floating clearance plus end-of-form clearance: the last
                    // item must scroll fully clear of the floating footer.
                    formBody(Modifier.fillMaxSize(), if (floating) clearance + SheetRubberOvershootMaxDp else 0.dp, if (floating) 0.dp else clearance)
                    footer(Modifier.align(Alignment.BottomCenter).testTag("editor_sheet_footer").onSizeChanged { footerHeightPx = it.height }, floating)
                }
            }
        }
    }
    if (sheetState == null) {
        com.mrm.pgmanager.ui.components.AppEditorPage(onBack = onBack, key = "scaffold:$title") { form() }
    } else {
        com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet(
            onDismissRequest = onSheetDismiss,
            sheetState = sheetState,
            containerColor = theme.dialogBgColor,
            contentColor = theme.inkColor,
            tonalElevation = 0.dp,
            shape = DsRadius.SheetTop,
            paneTitle = title,
            dragHandle = {
                Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor))
                }
            }
        ) {
            Box(Modifier.fillMaxSize().sheetBottomClearance()) { form() }
        }
    }
}

/** ردیفِ چندانتخابی با مربعِ تیک — همان قانونِ انتخابِ بقیهٔ اپ (بدونِ دکمهٔ Select). */
@Composable
private fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, onToggle: () -> Unit) {
    val theme = LocalThemeState.current
    val active = enabled && LocalFormEnabled.current
    // One 48dp toggleable target for the whole row (glyph + label): the
    // label is tappable and TalkBack sees a single checkbox, not a nested
    // checkbox inside a dead row.
    Row(
        Modifier.fillMaxWidth().heightIn(min = DsComponent.MinTouchTarget)
            .toggleable(value = checked, enabled = active, role = Role.Checkbox) { onToggle() }
            .alpha(if (active) 1f else 0.55f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        CheckboxGlyph(selected = checked)
        MrmText(label, fontSize = DsFont.BodyLg, color = theme.inkColor, modifier = Modifier.weight(1f))
    }
}

// ─── ویرایشگرِ ادمین ───

@Composable
fun AdminEditorPage(
    session: Session,
    initial: PanelAdmin?,
    roles: List<PanelAdminRole>,
    // Why [roles] may be empty (fix: the picker used to dead-end silently):
    // still loading, the load failed, or admin_roles.read is missing.
    rolesLoading: Boolean = false,
    rolesError: String? = null,
    canReadRoles: Boolean = true,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: (String) -> Unit
) {
    val context = LocalContext.current
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val draftKey = "panel-admin-editor:${initial?.id ?: "new"}"
    val editorMemory = memory.bucket(draftKey)
    val scope = editorMemory.scope
    val closeEditor: () -> Unit = { memory.forget(draftKey); onBack() }
    val reportSaved: (String) -> Unit = { message -> memory.forget(draftKey); onSaved(message) }
    val reportDeleted: (String) -> Unit = { message -> memory.forget(draftKey); onDeleted(message) }
    val isCreate = initial == null

    var username by editorMemory.retain("username") { mutableStateOf(initial?.username.orEmpty()) }
    // Secrets are never retained in SessionMemory: plain remember dies with
    // the composition, and leaving the section clears them explicitly.
    var password by remember { mutableStateOf("") }
    var passwordConfirm by remember { mutableStateOf("") }
    val pageActive = LocalPageActive.current
    LaunchedEffect(pageActive) {
        if (!pageActive) { password = ""; passwordConfirm = "" }
    }
    var roleId by editorMemory.retain("roleId") { mutableStateOf(initial?.roleId ?: roles.firstOrNull()?.id) }
    var active by editorMemory.retain("active") { mutableStateOf(initial?.isDisabled != true) }
    var dataLimitText by editorMemory.retain("dataLimitText") {
        mutableStateOf(initial?.dataLimit?.let { UserEditorFields.formatDataLimit(it) }.orEmpty())
    }
    var telegramText by editorMemory.retain("telegramText") { mutableStateOf(initial?.telegramId?.toString().orEmpty()) }
    var discord by editorMemory.retain("discord") { mutableStateOf(initial?.discordWebhook.orEmpty()) }
    var profileTitle by editorMemory.retain("profileTitle") { mutableStateOf(initial?.profileTitle.orEmpty()) }
    var supportUrl by editorMemory.retain("supportUrl") { mutableStateOf(initial?.supportUrl.orEmpty()) }
    var subDomain by editorMemory.retain("subDomain") { mutableStateOf(initial?.subDomain.orEmpty()) }
    var subTemplate by editorMemory.retain("subTemplate") { mutableStateOf(initial?.subTemplate.orEmpty()) }
    var note by editorMemory.retain("note") { mutableStateOf(initial?.note.orEmpty()) }
    // ردیف‌های متغیر سفارشی با آیتم خامِ پنل، تا کلید ناشناختهٔ داخل آیتم بماند.
    var customVarRows by editorMemory.retain("customVarRows") {
        val rawItems = initial?.rawJson?.let {
            runCatching {
                JSONObject(it).optJSONArray("custom_variables")?.let { arr ->
                    List(arr.length()) { i -> arr.optJSONObject(i)?.toString() }
                }
            }.getOrNull()
        }
        mutableStateOf(
            initial?.customVariables.orEmpty().mapIndexed { index, variable ->
                AdminCustomVariableRow(
                    key = variable.key,
                    value = variable.value,
                    rawJson = rawItems?.getOrNull(index)
                )
            }
        )
    }
    var notifToggles by editorMemory.retain("notifToggles") {
        mutableStateOf(initial?.notificationEnable ?: AdminNotificationToggles())
    }
    // بازنویسی‌های دسترسی: همان تبدیل‌های ویرایشگر نقش (GB برای حجم، روز برای زمان).
    val ov = initial?.permissionOverrides
    fun ovDaysOf(seconds: Long?): String =
        if (seconds == null) "" else Math.round(seconds / 86400.0).toString()
    fun ovGbOf(bytes: Long?): String =
        if (bytes == null) "" else UserEditorFields.formatDataLimit(bytes)
    var ovMaxUsersText by editorMemory.retain("ovMaxUsersText") { mutableStateOf(ov?.maxUsers?.toString().orEmpty()) }
    var ovDlMinText by editorMemory.retain("ovDlMinText") { mutableStateOf(ovGbOf(ov?.dataLimitMin)) }
    var ovDlMaxText by editorMemory.retain("ovDlMaxText") { mutableStateOf(ovGbOf(ov?.dataLimitMax)) }
    var ovExpMinText by editorMemory.retain("ovExpMinText") { mutableStateOf(ovDaysOf(ov?.expireMin)) }
    var ovExpMaxText by editorMemory.retain("ovExpMaxText") { mutableStateOf(ovDaysOf(ov?.expireMax)) }
    var ovHwidMinText by editorMemory.retain("ovHwidMinText") { mutableStateOf(ov?.minHwidPerUser?.toString().orEmpty()) }
    var ovHwidMaxText by editorMemory.retain("ovHwidMaxText") { mutableStateOf(ov?.maxHwidPerUser?.toString().orEmpty()) }
    var ovHoldMinText by editorMemory.retain("ovHoldMinText") { mutableStateOf(ovDaysOf(ov?.onHoldTimeoutMin)) }
    var ovHoldMaxText by editorMemory.retain("ovHoldMaxText") { mutableStateOf(ovDaysOf(ov?.onHoldTimeoutMax)) }

    var rolePickerOpen by editorMemory.retain("rolePickerOpen") { mutableStateOf(false) }
    var writeBlocked by editorMemory.retain("writeBlocked") { mutableStateOf(false) }
    var saving by editorMemory.retain("saving") { mutableStateOf(false) }
    var deleting by editorMemory.retain("deleting") { mutableStateOf(false) }
    val busy = saving || deleting
    var error by editorMemory.retain("error") { mutableStateOf<String?>(null) }
    var confirmDelete by editorMemory.retain("confirmDelete") { mutableStateOf(false) }
    var confirmDiscard by editorMemory.retain("confirmDiscard") { mutableStateOf(false) }
    // اعتبارسنجیِ هر فیلد جدا (مرحله ۳د): کلیدِ فیلدهای نامعتبر، تا برچسبِ
    // همان فیلد قرمز و خطایش زیرش بیاید — نه یک بنرِ کلیِ بالای فرم.
    var fieldErrors by editorMemory.retain("fieldErrors") { mutableStateOf(emptySet<String>()) }

    // List equality, not a joined string: "a|b"+"c" must not collide with
    // "a"+"b|c" and hide a real edit from the dirty check.
    val snapshot = listOf<Any?>(
        username, password, passwordConfirm, roleId, active, dataLimitText, telegramText,
        discord, profileTitle, supportUrl, subDomain, subTemplate, note,
        customVarRows, notifToggles,
        ovMaxUsersText, ovDlMinText, ovDlMaxText, ovExpMinText, ovExpMaxText,
        ovHwidMinText, ovHwidMaxText, ovHoldMinText, ovHoldMaxText
    )
    val initialSnapshot = editorMemory.retain("initialSnapshot") { snapshot }
    val dirty = snapshot != initialSnapshot
    val guardedBack: () -> Unit = {
        if (!saving && !deleting) { if (dirty) confirmDiscard = true else closeEditor() }
    }

    val canDelete = !isCreate && initial?.isOwner != true &&
        initial?.username != AdminAccess.current?.username &&
        AdminAccess.canFor(session, "admins", "delete")

    // Explicit reason when no role can be picked, instead of a generic
    // "required" failure on save.
    fun rolesUnavailableMessage(): String = when {
        !canReadRoles -> context.getString(R.string.ar_roles_no_permission)
        rolesLoading -> context.getString(R.string.host_editor_loading_options)
        rolesError != null -> rolesError
        else -> context.getString(R.string.ar_roles_empty_hint)
    }

    fun save() {
        if (busy || writeBlocked) return
        if (!AdminAccess.canFor(session, "admins", if (isCreate) "create" else "update")) {
            error = context.getString(R.string.err_forbidden_panel)
            return
        }
        // بازنویسی‌های دسترسی: خالی = ارث‌بری از نقش؛ وگرنه عدد نامنفی درست
        // (همان قواعد ویرایشگر نقش؛ منفی همان‌جا رد می‌شود).
        val ovErrors = mutableSetOf<String>()
        fun ovOptInt(text: String, key: String): Int? {
            val t = text.trim()
            if (t.isEmpty()) return null
            val v = t.toIntOrNull()
            if (v == null || v < 0) ovErrors += key
            return v
        }
        fun ovOptLong(text: String, days: Boolean, key: String): Long? {
            val t = text.trim()
            if (t.isEmpty()) return null
            return if (days) {
                val d = t.toLongOrNull()
                if (d == null || d < 0L) {
                    ovErrors += key
                    null
                } else d * 86_400L
            } else {
                val b = UserEditorFields.parseDataLimit(t)
                if (b == null) ovErrors += key
                b
            }
        }
        val overrides = PanelRoleLimits(
            maxUsers = ovOptInt(ovMaxUsersText, "ovMaxUsers"),
            dataLimitMin = ovOptLong(ovDlMinText, days = false, key = "ovDlMin"),
            dataLimitMax = ovOptLong(ovDlMaxText, days = false, key = "ovDlMax"),
            expireMin = ovOptLong(ovExpMinText, days = true, key = "ovExpMin"),
            expireMax = ovOptLong(ovExpMaxText, days = true, key = "ovExpMax"),
            minHwidPerUser = ovOptInt(ovHwidMinText, "ovHwidMin"),
            maxHwidPerUser = ovOptInt(ovHwidMaxText, "ovHwidMax"),
            onHoldTimeoutMin = ovOptLong(ovHoldMinText, days = true, key = "ovHoldMin"),
            onHoldTimeoutMax = ovOptLong(ovHoldMaxText, days = true, key = "ovHoldMax")
        )
        val errors = buildSet {
            if (isCreate && UsernameValidation.validate(username) != null) add("username")
            // URL/domain fields were sent unchecked; validate only values
            // the admin actually changed so a legacy stored value cannot
            // block an unrelated edit.
            fun changedUrl(value: String, initialValue: String?): Boolean {
                val v = value.trim()
                return v != initialValue.orEmpty().trim() && v.isNotEmpty() &&
                    !Regex("^https?://[^\\s/]+\\.[^\\s]+$", RegexOption.IGNORE_CASE).matches(v)
            }
            if (changedUrl(discord, initial?.discordWebhook)) add("discord")
            if (changedUrl(supportUrl, initial?.supportUrl)) add("supportUrl")
            val domain = subDomain.trim()
            if (domain != initial?.subDomain.orEmpty().trim() && domain.isNotEmpty() &&
                !Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?)+$").matches(domain)
            ) add("subDomain")
            if ((isCreate || password.isNotBlank()) && password.length < 12) add("password")
            if (AdminEditorFields.passwordConfirmRequired(isCreate, password) &&
                !AdminEditorFields.passwordConfirmMatches(password, passwordConfirm)
            ) add("passwordConfirm")
            if (AdminEditorFields.customVariablesError(customVarRows) != null) {
                add("customVariables")
            }
            addAll(ovErrors)
            if (roleId == null) add("role")
            // عددِ منفی همان‌جا رد می‌شود (کفِ صفر)، نه با رفت‌وبرگشتِ پنل.
            if (dataLimitText.isNotBlank() && UserEditorFields.parseDataLimit(dataLimitText.trim()) == null) {
                add("dataLimit")
            }
            val tg = telegramText.trim()
            if (tg.isNotEmpty() && (tg.toLongOrNull() == null || (tg.toLongOrNull() ?: 0L) < 0L)) {
                add("telegram")
            }
            // پنل راهی برای پاک‌کردنِ شناسهٔ تلگرام ندارد (null نادیده گرفته
            // می‌شود)؛ خالی‌کردنش باید همین‌جا با پیامِ روشن رد شود.
            if (AdminEditorFields.telegramClearBlocked(initial?.telegramId, tg)) {
                add("telegramClear")
            }
        }
        fieldErrors = errors
        if (errors.isNotEmpty()) return
        val body = JSONObject()
        if (isCreate) {
            body.put("username", username.trim())
            body.put("password", password)
        } else if (password.isNotBlank()) {
            body.put("password", password)
        }
        body.put("role_id", roleId)
        // وضعیت فقط هنگامِ جابه‌جاییِ واقعی فرستاده می‌شود تا ادمینِ limited
        // با هر ذخیره‌ای بی‌صدا active نشود (AdminEditorFields.statusPayload).
        AdminEditorFields.statusPayload(isCreate, initial?.status, active)
            ?.let { body.put("status", it) }
        val dlText = dataLimitText.trim()
        val initialDlText = initial?.dataLimit?.let { UserEditorFields.formatDataLimit(it) }.orEmpty()
        val dlBytes = if (dlText.isEmpty()) 0L else UserEditorFields.parseDataLimit(dlText)
        if (dlBytes == null) {
            fieldErrors = setOf("dataLimit")
            return
        }
        // خالی‌کردنِ سقف با 0 پاک می‌شود (null را پنل نادیده می‌گیرد) و
        // سقفِ دست‌نخورده اصلاً فرستاده نمی‌شود.
        AdminEditorFields.dataLimitPayload(isCreate, dlText != initialDlText, dlBytes)
            ?.let { body.put("data_limit", it) }
        val tgText = telegramText.trim()
        if (tgText.isNotEmpty()) {
            val tg = tgText.toLongOrNull()
            if (tg == null || tg < 0L) {
                fieldErrors = setOf("telegram")
                return
            }
            body.put("telegram_id", tg)
        }
        // رشتهٔ خالی یعنی پاک‌کردن؛ null را پنل در ویرایش نادیده می‌گیرد و
        // مقدارِ قبلی می‌ماند (همان قراردادِ sub_template).
        fun putStr(key: String, value: String) {
            body.put(key, value.trim())
        }
        putStr("discord_webhook", discord)
        putStr("profile_title", profileTitle)
        putStr("support_url", supportUrl)
        putStr("sub_domain", subDomain)
        putStr("note", note)
        // چهار فیلد مرحله ۴؛ قراردادشان (رشتهٔ خالی برای پاک‌کردن مسیر قالب،
        // آبجکت کامل اعلان/بازنویسی، حفظ کلید ناشناخته) در AdminEditorFields است.
        AdminEditorFields.applyExtras(
            body = body,
            subTemplate = subTemplate,
            customVariables = customVarRows,
            notifications = notifToggles,
            permissionOverrides = overrides,
            initialRawJson = initial?.rawJson
        )

        saving = true
        scope.launch {
            runCatching {
                if (isCreate) PanelApi.createAdmin(session, body)
                else PanelApi.modifyAdminSafely(session, initial!!, body)
            }.onSuccess {
                reportSaved(
                    context.getString(
                        if (isCreate) R.string.ar_admin_created else R.string.ar_admin_updated,
                        username.trim()
                    )
                )
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                writeBlocked = ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                saving = false
                error = if (it is com.mrm.pgmanager.data.api.StaleEditException)
                    context.getString(R.string.stale_edit_conflict)
                else ApiErrorMapper.friendly(context, it)
            }
        }
    }

    EditorPageScaffold(
        title = stringResource(if (isCreate) R.string.ar_add_admin else R.string.ar_edit_admin),
        subtitle = stringResource(R.string.ar_subtitle),
        onBack = guardedBack,
        saving = saving,
        deleting = deleting, blocked = writeBlocked,
        // ساخت با همان عبارتِ ساختِ موجود، نه «Save changes».
        saveLabel = stringResource(if (isCreate) R.string.ar_add_admin else R.string.ue_save),
        onSave = ::save, saveEnabled = isCreate || dirty,
        deleteLabel = if (canDelete) stringResource(R.string.ar_admin_delete) else null,
        onDelete = if (canDelete) ({ confirmDelete = true }) else null,
        error = error,
        onDismissError = { error = null }
    ) {
        SettingsCard(title = stringResource(R.string.ar_section_account), icon = AppIcon.Users) {
            if (isCreate) {
                HostEditorTextField(
                    label = stringResource(R.string.ar_admin_username),
                    value = username,
                    onChange = { username = it; fieldErrors = fieldErrors - "username" },
                    enabled = !busy,
                    error = if ("username" in fieldErrors) stringResource(if (username.isBlank()) R.string.ar_username_required else R.string.ar_username_invalid) else null
                )
            } else {
                HostEditorTextField(
                    label = stringResource(R.string.ar_admin_username),
                    value = username, onChange = {}, enabled = false
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                // برچسب با همان صدای بقیهٔ برچسب‌های فرم؛ راهنما ثابت زیرِ
                // فیلد است (نه placeholder که با تایپ ناپدید شود).
                InfraFieldLabel(
                    stringResource(if (isCreate) R.string.ar_admin_password else R.string.ar_admin_password_new),
                    color = if ("password" in fieldErrors) LocalThemeState.current.dangerTextColor else null
                )
                PGFormInput(
                    value = password,
                    onValueChange = { password = it; fieldErrors = fieldErrors - "password" },
                    label = stringResource(R.string.ar_admin_password),
                    placeholder = "",
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                AnimatedInfraFieldError(
                    if ("password" in fieldErrors)
                        stringResource(R.string.ar_password_too_short) else null
                )
                MrmText(
                    stringResource(R.string.ar_admin_password_hint),
                    fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                InfraFieldLabel(
                    stringResource(R.string.ar_admin_password_confirm),
                    color = if ("passwordConfirm" in fieldErrors) LocalThemeState.current.dangerTextColor else null
                )
                PGFormInput(
                    value = passwordConfirm,
                    onValueChange = {
                        passwordConfirm = it
                        fieldErrors = fieldErrors - "passwordConfirm"
                    },
                    label = stringResource(R.string.ar_admin_password_confirm),
                    placeholder = "",
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                AnimatedInfraFieldError(
                    if ("passwordConfirm" in fieldErrors)
                        stringResource(R.string.ar_password_mismatch) else null
                )
            }
            // قفل‌های سمتِ پنل (app/operation/admin.py): نقشِ ادمینِ مالک عوض
            // نمی‌شود و نمی‌شود حسابِ خودت را غیرفعال کرد — پنل هر دو را ۴۰۳
            // می‌کند، پس در فرم هم قفل‌اند تا خطا اصلاً پیش نیاید.
            val isOwnerTarget = initial?.isOwner == true
            val isSelf = initial?.username == AdminAccess.current?.username
            HostEditorPickerField(
                label = stringResource(R.string.ar_admin_role),
                value = roles.firstOrNull { it.id == roleId }?.name
                    ?: initial?.roleName.orEmpty(),
                enabled = !busy && !writeBlocked && !isOwnerTarget, tag = "",
                error = if ("role" in fieldErrors) rolesUnavailableMessage() else null,
                onClick = { rolePickerOpen = true }
            )
            if (roles.isEmpty()) {
                MrmText(
                    rolesUnavailableMessage(),
                    fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
                )
            }
            if (isOwnerTarget) {
                MrmText(
                    stringResource(R.string.ar_owner_role_locked),
                    fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
                )
            }
            SettingsSwitchRow(
                title = stringResource(R.string.ar_admin_status),
                // ادمینِ limited کلیدِ روشن دارد ولی وضعیتش «محدود» است؛ تا
                // وقتی کلید جابه‌جا نشده ذخیره هم همان را نگه می‌دارد.
                subtitle = stringResource(
                    when {
                        !active -> R.string.ar_status_disabled
                        initial?.isLimited == true -> R.string.ar_status_limited
                        else -> R.string.ar_status_active
                    }
                ),
                checked = active, enabled = !busy && !isSelf, onChange = { active = it }
            )
            if (isSelf) {
                MrmText(
                    stringResource(R.string.ar_self_status_locked),
                    fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
                )
            }
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_data_limit),
                value = dataLimitText,
                onChange = { dataLimitText = it; fieldErrors = fieldErrors - "dataLimit" },
                enabled = !busy, hint = stringResource(R.string.ar_admin_data_limit_hint),
                keyboardType = KeyboardType.Decimal,
                error = if ("dataLimit" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
        }
        // بخشِ بلندِ پروفایل بسته شروع می‌شود؛ خطای عددیِ داخلش آن را باز می‌کند.
        key(fieldErrors.any { it.startsWith("telegram") }) {
        SettingsCard(
            title = stringResource(R.string.ar_section_profile), icon = AppIcon.Link,
            collapsible = true, initiallyExpanded = fieldErrors.any { it.startsWith("telegram") },
            collapsedSummary = telegramText.ifBlank { null }
        ) {
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_telegram_id),
                value = telegramText,
                onChange = { telegramText = it; fieldErrors = fieldErrors - "telegram" - "telegramClear" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = when {
                    "telegramClear" in fieldErrors -> stringResource(R.string.ar_telegram_clear_unavailable)
                    "telegram" in fieldErrors -> stringResource(R.string.ar_invalid_number)
                    else -> null
                }
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_discord),
                value = discord, onChange = { discord = it; fieldErrors = fieldErrors - "discord" }, enabled = !busy, technical = true,
                error = if ("discord" in fieldErrors) stringResource(R.string.ar_url_invalid) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_profile_title),
                value = profileTitle, onChange = { profileTitle = it }, enabled = !busy
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_support_url),
                value = supportUrl, onChange = { supportUrl = it; fieldErrors = fieldErrors - "supportUrl" }, enabled = !busy, technical = true,
                error = if ("supportUrl" in fieldErrors) stringResource(R.string.ar_url_invalid) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_sub_domain),
                value = subDomain, onChange = { subDomain = it; fieldErrors = fieldErrors - "subDomain" }, enabled = !busy, technical = true,
                error = if ("subDomain" in fieldErrors) stringResource(R.string.ar_domain_invalid) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_sub_template),
                value = subTemplate, onChange = { subTemplate = it }, enabled = !busy,
                technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_note),
                value = note, onChange = { note = it }, enabled = !busy, singleLine = false
            )
        }
        }
        // متغیرهای سفارشی ادمین؛ خطای هر کلید زیر همان فیلد می‌آید (تکراری/درونی/قالب).
        key("customVariables" in fieldErrors) {
        SettingsCard(
            title = stringResource(R.string.ar_custom_variables_title), icon = AppIcon.ListRows,
            collapsible = true,
            initiallyExpanded = "customVariables" in fieldErrors,
            collapsedSummary = customVarRows.count { it.key.isNotBlank() }.toString()
        ) {
            MrmText(
                stringResource(R.string.ar_custom_variables_desc),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            if (customVarRows.isEmpty()) {
                MrmText(
                    stringResource(R.string.ar_custom_variables_empty),
                    fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
                )
            }
            customVarRows.forEachIndexed { index, row ->
                val normalized = row.normalizedKey()
                val rowError = when {
                    normalized.isEmpty() -> null
                    customVarRows.count { it.normalizedKey() == normalized } > 1 ->
                        stringResource(R.string.ar_custom_var_duplicate)
                    normalized in PanelCustomVariable.BUILTIN_KEYS ->
                        stringResource(R.string.ar_custom_var_builtin)
                    AdminEditorFields.customVariablesError(listOf(row)) != null ->
                        stringResource(R.string.settings_err_var_key)
                    else -> null
                }
                HostEditorTextField(
                    label = stringResource(R.string.ps_var_key),
                    value = row.key,
                    onChange = { value ->
                        customVarRows = customVarRows.toMutableList().also {
                            it[index] = row.copy(key = value)
                        }
                        fieldErrors = fieldErrors - "customVariables"
                    },
                    enabled = !busy, technical = true, error = rowError
                )
                HostEditorTextField(
                    label = stringResource(R.string.ps_var_value),
                    value = row.value,
                    onChange = { value ->
                        customVarRows = customVarRows.toMutableList().also {
                            it[index] = row.copy(value = value)
                        }
                    },
                    enabled = !busy, technical = true
                )
                Row(Modifier.fillMaxWidth()) {
                    PGTextButton(
                        text = stringResource(R.string.ps_var_delete),
                        onClick = {
                            customVarRows = customVarRows.filterIndexed { i, _ -> i != index }
                            fieldErrors = fieldErrors - "customVariables"
                        },
                        enabled = !busy && !writeBlocked, danger = true
                    )
                }
            }
            PGSecondaryButton(
                text = stringResource(R.string.ar_custom_var_add),
                icon = AppIcon.Add,
                onClick = {
                    // کلید بعدی مثل داشبورد: CUSTOM_<n> یکتا.
                    var n = customVarRows.size + 1
                    while (customVarRows.any { it.normalizedKey() == "CUSTOM_$n" }) n++
                    customVarRows = customVarRows + AdminCustomVariableRow(key = "CUSTOM_$n")
                },
                enabled = !busy && !writeBlocked,
                modifier = Modifier.fillMaxWidth()
            )
        }
        }
        // اعلان‌های کاربر این ادمین؛ خلاصهٔ کارت شمار روشن‌هاست (مثل پنل: n/7).
        SettingsCard(
            title = stringResource(R.string.ar_notifications_title), icon = AppIcon.Bell,
            collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${notifToggles.enabledCount}/7"
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notifications_toggle_all),
                checked = notifToggles.enabledCount == 7,
                enabled = !busy,
                onChange = { all ->
                    notifToggles = AdminNotificationToggles(
                        create = all, modify = all, delete = all, statusChange = all,
                        resetDataUsage = all, dataResetByNext = all,
                        subscriptionRevoked = all
                    )
                }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_create),
                checked = notifToggles.create, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(create = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_modify),
                checked = notifToggles.modify, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(modify = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_delete),
                checked = notifToggles.delete, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(delete = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_status_change),
                checked = notifToggles.statusChange, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(statusChange = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_reset_data_usage),
                checked = notifToggles.resetDataUsage, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(resetDataUsage = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_data_reset_by_next),
                checked = notifToggles.dataResetByNext, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(dataResetByNext = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_notif_subscription_revoked),
                checked = notifToggles.subscriptionRevoked, enabled = !busy,
                onChange = { notifToggles = notifToggles.copy(subscriptionRevoked = it) }
            )
        }
        // بازنویسی‌های دسترسی؛ برچسب‌ها همان برچسب‌های سقف نقش‌اند.
        key(fieldErrors.any { it.startsWith("ov") }) {
        SettingsCard(
            title = stringResource(R.string.ar_permission_overrides), icon = AppIcon.Tune,
            collapsible = true,
            initiallyExpanded = fieldErrors.any { it.startsWith("ov") },
            collapsedSummary = listOf(
                ovMaxUsersText, ovDlMinText, ovDlMaxText, ovExpMinText, ovExpMaxText,
                ovHwidMinText, ovHwidMaxText, ovHoldMinText, ovHoldMaxText
            ).count { it.isNotBlank() }.toString()
        ) {
            MrmText(
                stringResource(R.string.ar_permission_overrides_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_max_users),
                value = ovMaxUsersText,
                onChange = { ovMaxUsersText = it; fieldErrors = fieldErrors - "ovMaxUsers" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovMaxUsers" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_min),
                value = ovDlMinText,
                onChange = { ovDlMinText = it; fieldErrors = fieldErrors - "ovDlMin" },
                enabled = !busy, keyboardType = KeyboardType.Decimal,
                hint = stringResource(R.string.ar_admin_data_limit_hint),
                error = if ("ovDlMin" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_max),
                value = ovDlMaxText,
                onChange = { ovDlMaxText = it; fieldErrors = fieldErrors - "ovDlMax" },
                enabled = !busy, keyboardType = KeyboardType.Decimal,
                hint = stringResource(R.string.ar_admin_data_limit_hint),
                error = if ("ovDlMax" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_min),
                value = ovExpMinText,
                onChange = { ovExpMinText = it; fieldErrors = fieldErrors - "ovExpMin" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovExpMin" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_max),
                value = ovExpMaxText,
                onChange = { ovExpMaxText = it; fieldErrors = fieldErrors - "ovExpMax" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovExpMax" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_min),
                value = ovHwidMinText,
                onChange = { ovHwidMinText = it; fieldErrors = fieldErrors - "ovHwidMin" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovHwidMin" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_max),
                value = ovHwidMaxText,
                onChange = { ovHwidMaxText = it; fieldErrors = fieldErrors - "ovHwidMax" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovHwidMax" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_min),
                value = ovHoldMinText,
                onChange = { ovHoldMinText = it; fieldErrors = fieldErrors - "ovHoldMin" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovHoldMin" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_max),
                value = ovHoldMaxText,
                onChange = { ovHoldMaxText = it; fieldErrors = fieldErrors - "ovHoldMax" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("ovHoldMax" in fieldErrors) {
                    stringResource(R.string.ar_invalid_number)
                } else null
            )
        }
        }
    }

    if (rolePickerOpen) {
        // Shared single-choice picker (same frame/rows as Filter/Sort/Group):
        // scrollable, radio rows — the old checkbox Column overflowed with
        // many roles and dead-ended when the list was empty. The empty-state
        // reason (no permission / loading / error / none) rides the shared
        // dialog's emptyState slot; Cancel stays in content so it shows in
        // both states, exactly as the mirrored frame did.
        OptionPickerDialog(
            title = stringResource(R.string.ar_admin_role),
            onDismiss = { rolePickerOpen = false },
            emptyState = {
                if (roles.isEmpty()) {
                    MrmText(
                        rolesUnavailableMessage(),
                        fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
                    )
                }
            }
        ) {
            roles.forEach { role ->
                PickerOptionRow(
                    label = role.name,
                    selected = role.id == roleId,
                    onClick = { roleId = role.id; fieldErrors = fieldErrors - "role"; rolePickerOpen = false }
                )
            }
            PGTextButton(
                text = stringResource(R.string.cancel),
                onClick = { rolePickerOpen = false }
            )
        }
    }

    if (confirmDelete && initial != null) {
        ConfirmActionDialog(
            title = stringResource(R.string.ar_admin_delete),
            message = stringResource(R.string.ar_admin_delete_msg, initial.username),
            confirmLabel = stringResource(R.string.ar_admin_delete),
            danger = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                if (!AdminAccess.canFor(session, "admins", "delete")) {
                    error = context.getString(R.string.err_forbidden_panel)
                    return@ConfirmActionDialog
                }
                deleting = true
                scope.launch {
                    runCatching { PanelApi.deleteAdmin(session, initial.username) }
                        .onSuccess { reportDeleted(context.getString(R.string.ar_admin_deleted, initial.username)) }
                        .onFailure {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            writeBlocked = ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                            deleting = false
                            error = if (it is com.mrm.pgmanager.data.api.StaleEditException)
                    context.getString(R.string.stale_edit_conflict)
                else ApiErrorMapper.friendly(context, it)
                        }
                }
            }
        )
    }

    if (confirmDiscard) {
        ConfirmActionDialog(
            title = stringResource(R.string.ue_discard_title),
            message = stringResource(R.string.ue_discard_msg),
            confirmLabel = stringResource(R.string.ue_discard_confirm),
            danger = true,
            onDismiss = { confirmDiscard = false },
            onConfirm = { if (!busy) { confirmDiscard = false; closeEditor() } }
        )
    }
}

// ─── ماتریسِ مجوزها (عینِ ساختارِ ویرایشگرِ نقشِ داشبوردِ پنل) ───

private data class PermAction(val resource: String, val action: String, val scoped: Boolean)

private data class PermGroup(val labelRes: Int, val actions: List<PermAction>)

private val PERMISSION_GROUPS: List<PermGroup> = listOf(
    PermGroup(
        R.string.ar_group_users, listOf(
            PermAction("users", "read", true),
            PermAction("users", "read_simple", true),
            PermAction("users", "create", false),
            PermAction("users", "update", true),
            PermAction("users", "delete", true),
            PermAction("users", "reset_usage", true),
            PermAction("users", "revoke_sub", true),
            PermAction("users", "set_owner", true),
            PermAction("users", "activate_next_plan", true)
        )
    ),
    PermGroup(
        R.string.ar_group_admins, listOf(
            PermAction("admins", "read", false),
            PermAction("admins", "read_simple", false),
            PermAction("admins", "create", false),
            PermAction("admins", "update", false),
            PermAction("admins", "delete", false),
            PermAction("admins", "reset_usage", false),
            PermAction("admins", "passkeys", false)
        )
    ),
    PermGroup(
        R.string.ar_group_roles, listOf(
            PermAction("admin_roles", "read", false),
            PermAction("admin_roles", "read_simple", false),
            PermAction("admin_roles", "create", false),
            PermAction("admin_roles", "update", false),
            PermAction("admin_roles", "delete", false)
        )
    ),
    PermGroup(
        R.string.ar_group_api_keys, listOf(
            PermAction("api_keys", "read", true),
            PermAction("api_keys", "read_simple", true),
            PermAction("api_keys", "create", false),
            PermAction("api_keys", "update", true),
            PermAction("api_keys", "delete", true)
        )
    ),
    PermGroup(
        R.string.ar_group_nodes, listOf(
            PermAction("nodes", "read", false),
            PermAction("nodes", "read_simple", false),
            PermAction("nodes", "create", false),
            PermAction("nodes", "update", false),
            PermAction("nodes", "delete", false),
            PermAction("nodes", "reconnect", false),
            PermAction("nodes", "update_core", false),
            PermAction("nodes", "stats", false),
            PermAction("nodes", "logs", false)
        )
    ),
    PermGroup(
        R.string.ar_group_core_hosts, listOf(
            PermAction("cores", "read", false),
            PermAction("cores", "read_simple", false),
            PermAction("cores", "create", false),
            PermAction("cores", "update", false),
            PermAction("cores", "delete", false),
            PermAction("hosts", "read", false),
            PermAction("hosts", "create", false),
            PermAction("hosts", "update", false)
        )
    ),
    PermGroup(
        R.string.ar_group_groups_templates, listOf(
            PermAction("groups", "read", false),
            PermAction("groups", "read_simple", false),
            PermAction("groups", "create", false),
            PermAction("groups", "update", false),
            PermAction("groups", "delete", false),
            PermAction("templates", "read", false),
            PermAction("templates", "read_simple", false),
            PermAction("templates", "create", false),
            PermAction("templates", "update", false),
            PermAction("templates", "delete", false),
            PermAction("client_templates", "read", false),
            PermAction("client_templates", "read_simple", false),
            PermAction("client_templates", "create", false),
            PermAction("client_templates", "update", false),
            PermAction("client_templates", "delete", false)
        )
    ),
    PermGroup(
        R.string.ar_group_settings, listOf(
            PermAction("settings", "read", false),
            PermAction("settings", "read_general", false),
            PermAction("settings", "update", false),
            PermAction("system", "read", false),
            PermAction("hwids", "read", false),
            PermAction("hwids", "delete", false)
        )
    )
)

/**
 * Loading / no-permission / load-error-with-retry / genuinely-empty notice
 * for the role editor's template and group lists — the four states used to
 * be indistinguishable (all rendered as "no rows").
 */
@Composable
private fun AccessListNotice(
    loading: Boolean,
    noPermissionText: String?,
    error: String?,
    emptyText: String?,
    retryEnabled: Boolean,
    onRetry: () -> Unit
) {
    val theme = LocalThemeState.current
    when {
        loading -> MrmText(
            stringResource(R.string.host_editor_loading_options),
            fontSize = DsFont.Small, color = theme.mutedColor
        )
        noPermissionText != null -> MrmText(
            noPermissionText, fontSize = DsFont.Small, color = theme.mutedColor
        )
        error != null -> Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            MrmText(
                error, fontSize = DsFont.Small, color = theme.mutedColor,
                modifier = Modifier.weight(1f)
            )
            PGTextButton(
                text = stringResource(R.string.retry),
                onClick = onRetry, enabled = retryEnabled
            )
        }
        emptyText != null -> MrmText(
            emptyText, fontSize = DsFont.Small, color = theme.mutedColor
        )
    }
}

// ─── ویرایشگرِ نقش ───

@Composable
fun RoleEditorPage(
    session: Session,
    initial: PanelAdminRole?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: (String) -> Unit
) {
    val context = LocalContext.current
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val draftKey = "panel-role-editor:${initial?.id ?: "new"}"
    val editorMemory = memory.bucket(draftKey)
    val scope = editorMemory.scope
    val closeEditor: () -> Unit = { memory.forget(draftKey); onBack() }
    val reportSaved: (String) -> Unit = { message -> memory.forget(draftKey); onSaved(message) }
    val reportDeleted: (String) -> Unit = { message -> memory.forget(draftKey); onDeleted(message) }
    val isCreate = initial == null
    val lim = initial?.limits
    fun daysOf(seconds: Long?): String =
        if (seconds == null) "" else Math.round(seconds / 86400.0).toString()
    fun gbOf(bytes: Long?): String =
        if (bytes == null) "" else UserEditorFields.formatDataLimit(bytes)

    var name by editorMemory.retain("name") { mutableStateOf(initial?.name.orEmpty()) }
    var maxUsersText by editorMemory.retain("maxUsersText") { mutableStateOf(lim?.maxUsers?.toString().orEmpty()) }
    var dlMinText by editorMemory.retain("dlMinText") { mutableStateOf(gbOf(lim?.dataLimitMin)) }
    var dlMaxText by editorMemory.retain("dlMaxText") { mutableStateOf(gbOf(lim?.dataLimitMax)) }
    var expMinText by editorMemory.retain("expMinText") { mutableStateOf(daysOf(lim?.expireMin)) }
    var expMaxText by editorMemory.retain("expMaxText") { mutableStateOf(daysOf(lim?.expireMax)) }
    var hwidMinText by editorMemory.retain("hwidMinText") { mutableStateOf(lim?.minHwidPerUser?.toString().orEmpty()) }
    var hwidMaxText by editorMemory.retain("hwidMaxText") { mutableStateOf(lim?.maxHwidPerUser?.toString().orEmpty()) }
    var holdMinText by editorMemory.retain("holdMinText") { mutableStateOf(daysOf(lim?.onHoldTimeoutMin)) }
    var holdMaxText by editorMemory.retain("holdMaxText") { mutableStateOf(daysOf(lim?.onHoldTimeoutMax)) }
    var featReset by editorMemory.retain("featReset") { mutableStateOf(initial?.features?.canUseResetStrategy ?: true) }
    var featNext by editorMemory.retain("featNext") { mutableStateOf(initial?.features?.canUseNextPlan ?: true) }
    var requireTemplate by editorMemory.retain("requireTemplate") { mutableStateOf(initial?.access?.requireTemplate ?: false) }
    // null = همه مجاز، مجموعهٔ خالی = هیچ‌کدام مجاز نیست؛ این دو در پنل یکی
    // نیستند و نباید در فرم یکی شوند (AdminEditorFields.accessIdsJson).
    var templateIds by editorMemory.retain("templateIds") { mutableStateOf(initial?.access?.allowedTemplateIds?.toSet()) }
    var groupIds by editorMemory.retain("groupIds") { mutableStateOf(initial?.access?.allowedGroupIds?.toSet()) }
    var hwidMode by editorMemory.retain("hwidMode") { mutableStateOf(initial?.hwid?.mode ?: "use_global") }
    var hwidEnabled by editorMemory.retain("hwidEnabled") { mutableStateOf(initial?.hwid?.enabled ?: true) }
    var hwidForced by editorMemory.retain("hwidForced") { mutableStateOf(initial?.hwid?.forced ?: false) }
    var hwidRequireManual by editorMemory.retain("hwidRequireManual") { mutableStateOf(initial?.hwid?.requireHwidForManualSub ?: false) }
    var hwidFallbackText by editorMemory.retain("hwidFallbackText") { mutableStateOf(initial?.hwid?.fallbackLimit?.toString().orEmpty()) }
    var hwidLimMinText by editorMemory.retain("hwidLimMinText") { mutableStateOf(initial?.hwid?.minLimit?.toString().orEmpty()) }
    var hwidLimMaxText by editorMemory.retain("hwidLimMaxText") { mutableStateOf(initial?.hwid?.maxLimit?.toString().orEmpty()) }
    var disabledWhenLimited by editorMemory.retain("disabledWhenLimited") { mutableStateOf(initial?.disabledWhenLimited ?: false) }
    var disconnectLimited by editorMemory.retain("disconnectLimited") { mutableStateOf(initial?.disconnectUsersWhenLimited ?: true) }
    var disconnectDisabled by editorMemory.retain("disconnectDisabled") { mutableStateOf(initial?.disconnectUsersWhenDisabled ?: true) }
    var perms by editorMemory.retain("perms") { mutableStateOf(initial?.permissions ?: emptyMap()) }

    var templates by editorMemory.retain("templates") { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var groups by editorMemory.retain("groups") { mutableStateOf<List<Group>>(emptyList()) }
    // Load failures used to be swallowed, so "no permission", "load failed"
    // and "genuinely none" all looked like an empty list and existing
    // selections were invisible. Each list now carries its own state;
    // templateIds/groupIds are never touched by a failed load, so saving
    // still preserves the prior selections.
    var templatesLoading by editorMemory.retain("templatesLoading") { mutableStateOf(true) }
    var templatesError by editorMemory.retain("templatesError") { mutableStateOf<String?>(null) }
    var templatesNoPermission by editorMemory.retain("templatesNoPermission") { mutableStateOf(false) }
    var groupsLoading by editorMemory.retain("groupsLoading") { mutableStateOf(true) }
    var groupsError by editorMemory.retain("groupsError") { mutableStateOf<String?>(null) }
    var groupsNoPermission by editorMemory.retain("groupsNoPermission") { mutableStateOf(false) }

    suspend fun loadTemplates() {
        templatesLoading = true
        runCatching { PanelApi.userTemplatesForPicker(session) }
            .onSuccess { templates = it; templatesError = null; templatesNoPermission = false }
            .onFailure {
                templatesNoPermission = ApiErrorMapper.kindOf(it) == ApiErrorKind.FORBIDDEN
                templatesError = ApiErrorMapper.friendly(context, it)
            }
        templatesLoading = false
    }
    suspend fun loadGroups() {
        groupsLoading = true
        runCatching { PanelApi.groups(session) }
            .onSuccess { groups = it; groupsError = null; groupsNoPermission = false }
            .onFailure {
                groupsNoPermission = ApiErrorMapper.kindOf(it) == ApiErrorKind.FORBIDDEN
                groupsError = ApiErrorMapper.friendly(context, it)
            }
        groupsLoading = false
    }
    LaunchedEffect(session) {
        launch { loadTemplates() }
        launch { loadGroups() }
    }

    var writeBlocked by editorMemory.retain("writeBlocked") { mutableStateOf(false) }
    var saving by editorMemory.retain("saving") { mutableStateOf(false) }
    var deleting by editorMemory.retain("deleting") { mutableStateOf(false) }
    val busy = saving || deleting
    var error by editorMemory.retain("error") { mutableStateOf<String?>(null) }
    var confirmDelete by editorMemory.retain("confirmDelete") { mutableStateOf(false) }
    var confirmDiscard by editorMemory.retain("confirmDiscard") { mutableStateOf(false) }
    var fieldErrors by editorMemory.retain("fieldErrors") { mutableStateOf(emptySet<String>()) }

    // List equality, not a joined string (see AdminEditorPage).
    val snapshot = listOf<Any?>(
        name, maxUsersText, dlMinText, dlMaxText, expMinText, expMaxText, hwidMinText, hwidMaxText,
        holdMinText, holdMaxText, featReset, featNext, requireTemplate, templateIds, groupIds,
        hwidMode, hwidEnabled, hwidForced, hwidRequireManual, hwidFallbackText, hwidLimMinText,
        hwidLimMaxText, disabledWhenLimited, disconnectLimited, disconnectDisabled, perms
    )
    val initialSnapshot = editorMemory.retain("initialSnapshot") { snapshot }
    val dirty = snapshot != initialSnapshot
    val guardedBack: () -> Unit = {
        if (!saving && !deleting) { if (dirty) confirmDiscard = true else closeEditor() }
    }

    // The panel payload carries no built-in flag (AdminRoleResponse is
    // id/is_owner/...); built-ins are ids 1..3 in both the backend
    // (AdminRole.is_builtin) and the dashboard (BUILT_IN_ROLE_IDS), and
    // deleting one is a panel 403 — so no Delete button for them.
    val isBuiltIn = initial != null && initial.id in 1..3
    val canDelete = !isCreate && !isBuiltIn && AdminAccess.isOwnerFor(session)

    fun setPerm(resource: String, action: String, value: Int) {
        perms = perms.toMutableMap().apply {
            val inner = (this[resource] ?: emptyMap()).toMutableMap()
            if (value == PermissionScope.NONE) inner.remove(action) else inner[action] = value
            if (inner.isEmpty()) remove(resource) else this[resource] = inner
        }
    }

    fun save() {
        if (busy || writeBlocked) return
        if (!AdminAccess.isOwnerFor(session)) {
            error = context.getString(R.string.err_forbidden_panel)
            return
        }
        // اعتبارسنجیِ هر فیلد جدا: خالی = «بدونِ سقف»، وگرنه عددِ نامنفیِ
        // درست (کفِ صفر؛ منفی همان‌جا رد می‌شود، نه با رفت‌وبرگشتِ پنل).
        val errors = mutableSetOf<String>()
        if (name.isBlank()) errors += "name"
        fun optInt(text: String, key: String): Int? {
            val t = text.trim()
            if (t.isEmpty()) return null
            val v = t.toIntOrNull()
            if (v == null || v < 0) errors += key
            return v
        }
        fun optGbSeconds(text: String, days: Boolean, key: String): Long? {
            val t = text.trim()
            if (t.isEmpty()) return null
            return if (days) {
                val d = t.toLongOrNull()
                if (d == null || d < 0L) {
                    errors += key
                    null
                } else d * 86_400L
            } else {
                val b = UserEditorFields.parseDataLimit(t)
                if (b == null) errors += key
                b
            }
        }
        val vMaxUsers = optInt(maxUsersText, "maxUsers")
        val vDlMin = optGbSeconds(dlMinText, days = false, key = "dlMin")
        val vDlMax = optGbSeconds(dlMaxText, days = false, key = "dlMax")
        val vExpMin = optGbSeconds(expMinText, days = true, key = "expMin")
        val vExpMax = optGbSeconds(expMaxText, days = true, key = "expMax")
        val vHwidMin = optInt(hwidMinText, "hwidMin")
        val vHwidMax = optInt(hwidMaxText, "hwidMax")
        val vHoldMin = optGbSeconds(holdMinText, days = true, key = "holdMin")
        val vHoldMax = optGbSeconds(holdMaxText, days = true, key = "holdMax")
        val vFallback = optInt(hwidFallbackText, "hwidFallback")
        val vHwLimMin = optInt(hwidLimMinText, "hwidLimMin")
        val vHwLimMax = optInt(hwidLimMaxText, "hwidLimMax")
        fieldErrors = errors
        if (errors.isNotEmpty()) return

        val root = runCatching { JSONObject(initial?.rawJson ?: "{}") }.getOrDefault(JSONObject())
        if (isCreate) {
            root.remove("id")
            root.remove("is_owner")
            root.remove("created_at")
        }
        root.put("name", name.trim())

        fun putOpt(o: JSONObject, key: String, v: Long?) {
            if (v == null) o.put(key, JSONObject.NULL) else o.put(key, v)
        }
        fun putOptI(o: JSONObject, key: String, v: Int?) {
            if (v == null) o.put(key, JSONObject.NULL) else o.put(key, v)
        }
        val limits = JSONObject()
        putOptI(limits, "max_users", vMaxUsers)
        putOpt(limits, "data_limit_min", vDlMin)
        putOpt(limits, "data_limit_max", vDlMax)
        putOpt(limits, "expire_min", vExpMin)
        putOpt(limits, "expire_max", vExpMax)
        putOptI(limits, "min_hwid_per_user", vHwidMin)
        putOptI(limits, "max_hwid_per_user", vHwidMax)
        putOpt(limits, "on_hold_timeout_min", vHoldMin)
        putOpt(limits, "on_hold_timeout_max", vHoldMax)
        root.put("limits", limits)

        root.put(
            "features", JSONObject()
                .put("can_use_reset_strategy", featReset)
                .put("can_use_next_plan", featNext)
        )
        val access = JSONObject()
            .put("require_template", requireTemplate)
            .put("allowed_template_ids", AdminEditorFields.accessIdsJson(templateIds))
            .put("allowed_group_ids", AdminEditorFields.accessIdsJson(groupIds))
        root.put("access", access)

        // Start from the role's existing hwid object so keys this form does
        // not manage (newer panel fields) round-trip untouched; an unknown
        // mode value likewise stays as-is unless the user picks a segment.
        val hwid = (root.optJSONObject("hwid") ?: JSONObject()).put("mode", hwidMode)
            .put("enabled", hwidEnabled)
            .put("forced", hwidForced)
            .put("require_hwid_for_manual_sub", hwidRequireManual)
        putOptI(hwid, "fallback_limit", vFallback)
        putOptI(hwid, "min_limit", vHwLimMin)
        putOptI(hwid, "max_limit", vHwLimMax)
        root.put("hwid", hwid)

        root.put("disabled_when_limited", disabledWhenLimited)
        root.put("disconnect_users_when_limited", disconnectLimited)
        root.put("disconnect_users_when_disabled", disconnectDisabled)

        val permsJson = root.optJSONObject("permissions") ?: JSONObject()
        PERMISSION_GROUPS.forEach { group ->
            group.actions.forEach { pa ->
                val state = perms[pa.resource]?.get(pa.action) ?: PermissionScope.NONE
                val resObj = permsJson.optJSONObject(pa.resource) ?: JSONObject().also {
                    permsJson.put(pa.resource, it)
                }
                when {
                    state == PermissionScope.NONE -> resObj.remove(pa.action)
                    pa.scoped && state == PermissionScope.OWN ->
                        resObj.put(pa.action, JSONObject().put("scope", PermissionScope.OWN))
                    else -> resObj.put(pa.action, true)
                }
            }
        }
        root.put("permissions", permsJson)

        saving = true
        scope.launch {
            runCatching {
                if (isCreate) PanelApi.createAdminRole(session, root)
                else PanelApi.modifyAdminRoleSafely(session, initial!!, root)
            }.onSuccess {
                reportSaved(
                    context.getString(
                        if (isCreate) R.string.ar_role_created else R.string.ar_role_updated,
                        name.trim()
                    )
                )
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                writeBlocked = ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                saving = false
                error = if (it is com.mrm.pgmanager.data.api.StaleEditException)
                    context.getString(R.string.stale_edit_conflict)
                else ApiErrorMapper.friendly(context, it)
            }
        }
    }

    EditorPageScaffold(
        title = stringResource(if (isCreate) R.string.ar_add_role else R.string.ar_edit_role),
        subtitle = stringResource(R.string.ar_subtitle),
        onBack = guardedBack,
        saving = saving,
        deleting = deleting, blocked = writeBlocked,
        saveLabel = stringResource(if (isCreate) R.string.ar_add_role else R.string.ue_save),
        onSave = ::save, saveEnabled = isCreate || dirty,
        deleteLabel = if (canDelete) stringResource(R.string.ar_role_delete) else null,
        onDelete = if (canDelete) ({ confirmDelete = true }) else null,
        error = error,
        onDismissError = { error = null }
    ) {
        // عنوانِ کارت «حساب» است تا «Name»ی کارت و برچسبِ فیلد دوبار نیاید؛
        // آیکونش هم از قفلِ مجوزها جداست.
        SettingsCard(title = stringResource(R.string.ar_section_account), icon = AppIcon.Edit) {
            HostEditorTextField(
                label = stringResource(R.string.ar_role_name),
                value = name,
                onChange = { name = it; fieldErrors = fieldErrors - "name" },
                enabled = !busy,
                error = if ("name" in fieldErrors) stringResource(R.string.ar_role_name_required) else null
            )
        }

        // کارتِ بلندِ مجوزها تاشو و بسته شروع می‌شود؛ خلاصه‌اش شمارِ مجوزهای فعال است.
        SettingsCard(
            title = stringResource(R.string.ar_role_permissions), icon = AppIcon.Lock,
            collapsible = true, initiallyExpanded = false,
            collapsedSummary = stringResource(
                R.string.ar_role_actions,
                perms.values.sumOf { it.size }
            )
        ) {
            MrmText(
                stringResource(R.string.ar_perm_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            PERMISSION_GROUPS.forEach { group ->
                MrmText(
                    stringResource(group.labelRes),
                    fontSize = DsFont.BodyLg, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = LocalThemeState.current.inkColor
                )
                // عینِ پنل: پیشوندِ منبع فقط وقتی می‌آید که در گروه، یک اکشن
                // برای چند منبع تکرار شده باشد؛ وگرنه عنوانِ گروه کافی است.
                val showResourcePrefix = group.actions.any { a ->
                    group.actions.any { b -> b !== a && b.action == a.action && b.resource != a.resource }
                }
                group.actions.forEach { pa ->
                    val state = perms[pa.resource]?.get(pa.action) ?: PermissionScope.NONE
                    val actionLabel = actionLabelText(context, pa.resource, pa.action)
                    val title = if (showResourcePrefix) {
                        resourceLabelText(context, pa.resource) + " - " + actionLabel
                    } else actionLabel
                    if (pa.scoped) {
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            MrmText(title, fontSize = DsFont.Body, color = LocalThemeState.current.inkColor)
                            PGSegmentedControl(
                                labels = listOf(
                                    stringResource(R.string.ar_scope_none),
                                    stringResource(R.string.ar_scope_own),
                                    stringResource(R.string.ar_scope_all)
                                ),
                                selectedIndex = state,
                                enabled = !busy,
                                onSelect = { setPerm(pa.resource, pa.action, it) }
                            )
                        }
                    } else {
                        SettingsSwitchRow(
                            title = title,
                            checked = state > PermissionScope.NONE,
                            enabled = !busy,
                            onChange = { on ->
                                setPerm(
                                    pa.resource, pa.action,
                                    if (on) PermissionScope.ALL else PermissionScope.NONE
                                )
                            }
                        )
                    }
                }
            }
        }

        key(fieldErrors.any { it in LIMIT_KEYS }) {
        SettingsCard(
            title = stringResource(R.string.ar_role_limits), icon = AppIcon.Gauge,
            collapsible = true,
            initiallyExpanded = fieldErrors.any { it in LIMIT_KEYS },
            collapsedSummary = maxUsersText.toIntOrNull()?.let { stringResource(R.string.ar_role_max_users, it) }
        ) {
            MrmText(
                stringResource(R.string.ar_role_limits_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_max_users),
                value = maxUsersText, onChange = { maxUsersText = it; fieldErrors = fieldErrors - "maxUsers" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("maxUsers" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_min),
                value = dlMinText, onChange = { dlMinText = it; fieldErrors = fieldErrors - "dlMin" },
                enabled = !busy, keyboardType = KeyboardType.Decimal,
                error = if ("dlMin" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_max),
                value = dlMaxText, onChange = { dlMaxText = it; fieldErrors = fieldErrors - "dlMax" },
                enabled = !busy, keyboardType = KeyboardType.Decimal,
                error = if ("dlMax" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_min),
                value = expMinText, onChange = { expMinText = it; fieldErrors = fieldErrors - "expMin" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("expMin" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_max),
                value = expMaxText, onChange = { expMaxText = it; fieldErrors = fieldErrors - "expMax" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("expMax" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_min),
                value = hwidMinText, onChange = { hwidMinText = it; fieldErrors = fieldErrors - "hwidMin" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("hwidMin" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_max),
                value = hwidMaxText, onChange = { hwidMaxText = it; fieldErrors = fieldErrors - "hwidMax" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("hwidMax" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_min),
                value = holdMinText, onChange = { holdMinText = it; fieldErrors = fieldErrors - "holdMin" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("holdMin" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_max),
                value = holdMaxText, onChange = { holdMaxText = it; fieldErrors = fieldErrors - "holdMax" },
                enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("holdMax" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
            )
        }
        }

        SettingsCard(title = stringResource(R.string.ar_role_features), icon = AppIcon.Tune) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_feat_reset),
                subtitle = stringResource(R.string.ar_role_feat_reset_hint),
                checked = featReset, enabled = !busy, onChange = { featReset = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_feat_next),
                subtitle = stringResource(R.string.ar_role_feat_next_hint),
                checked = featNext, enabled = !busy, onChange = { featNext = it }
            )
        }

        SettingsCard(
            title = stringResource(R.string.ar_role_access), icon = AppIcon.Template,
            collapsible = true, initiallyExpanded = false,
            collapsedSummary = if (requireTemplate) stringResource(R.string.ar_role_require_template)
            else null
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_require_template),
                subtitle = stringResource(R.string.ar_role_require_template_hint),
                checked = requireTemplate, enabled = !busy, onChange = { requireTemplate = it }
            )
            // کلیدِ «محدودکردن» همان تمایزِ پنل است: خاموش = همه مجاز
            // (null)، روشن = فقط تیک‌خورده‌ها (خالی یعنی هیچ‌کدام).
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_allowed_templates),
                subtitle = stringResource(R.string.ar_role_access_hint),
                checked = templateIds != null, enabled = !busy,
                onChange = { restrict -> templateIds = if (restrict) templateIds ?: emptySet() else null }
            )
            if (templateIds != null) {
                AccessListNotice(
                    loading = templatesLoading,
                    noPermissionText = if (templatesNoPermission) stringResource(R.string.ar_templates_no_permission) else null,
                    error = templatesError,
                    emptyText = if (!templatesLoading && templatesError == null && templates.isEmpty())
                        stringResource(R.string.ue_no_templates) else null,
                    retryEnabled = !busy,
                    onRetry = { scope.launch { loadTemplates() } }
                )
                templates.forEach { t ->
                    CheckRow(
                        label = t.name,
                        checked = t.id in templateIds.orEmpty(),
                        enabled = !busy,
                        onToggle = {
                            val current = templateIds.orEmpty()
                            templateIds = if (t.id in current) current - t.id else current + t.id
                        }
                    )
                }
                // Selections whose rows are not loaded (load failed, or the
                // template was deleted) stay visible and removable.
                (templateIds.orEmpty() - templates.map { it.id }.toSet()).sorted().forEach { id ->
                    CheckRow(
                        label = "#$id",
                        checked = true,
                        enabled = !busy,
                        onToggle = { templateIds = templateIds.orEmpty() - id }
                    )
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_allowed_groups),
                subtitle = stringResource(R.string.ar_role_access_hint),
                checked = groupIds != null, enabled = !busy,
                onChange = { restrict -> groupIds = if (restrict) groupIds ?: emptySet() else null }
            )
            if (groupIds != null) {
                AccessListNotice(
                    loading = groupsLoading,
                    noPermissionText = if (groupsNoPermission) stringResource(R.string.ar_groups_no_permission) else null,
                    error = groupsError,
                    emptyText = if (!groupsLoading && groupsError == null && groups.isEmpty())
                        stringResource(R.string.ue_no_groups) else null,
                    retryEnabled = !busy,
                    onRetry = { scope.launch { loadGroups() } }
                )
                groups.forEach { g ->
                    CheckRow(
                        label = g.name,
                        checked = g.id in groupIds.orEmpty(),
                        enabled = !busy,
                        onToggle = {
                            val current = groupIds.orEmpty()
                            groupIds = if (g.id in current) current - g.id else current + g.id
                        }
                    )
                }
                (groupIds.orEmpty() - groups.map { it.id }.toSet()).sorted().forEach { id ->
                    CheckRow(
                        label = "#$id",
                        checked = true,
                        enabled = !busy,
                        onToggle = { groupIds = groupIds.orEmpty() - id }
                    )
                }
            }
        }

        key(fieldErrors.any { it in HWID_KEYS }) {
        SettingsCard(
            title = stringResource(R.string.ar_role_hwid), icon = AppIcon.Device,
            collapsible = true,
            initiallyExpanded = fieldErrors.any { it in HWID_KEYS },
            collapsedSummary = stringResource(
                when (hwidMode) {
                    "disabled" -> R.string.ar_hwid_disabled
                    "override" -> R.string.ar_hwid_override
                    else -> R.string.ar_hwid_use_global
                }
            )
        ) {
            MrmText(
                stringResource(R.string.ar_role_hwid_mode),
                fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
            )
            // Panel 5.6 HWIDMode: disabled / use_global / override, with the
            // panel's own labels. Detailed fields show only in Override
            // (panel behaviour); their state is kept, so switching back
            // restores them. An unknown mode selects no segment and is
            // preserved on save unless the user picks one.
            PGSegmentedControl(
                labels = listOf(
                    stringResource(R.string.ar_hwid_disabled),
                    stringResource(R.string.ar_hwid_use_global),
                    stringResource(R.string.ar_hwid_override)
                ),
                selectedIndex = when (hwidMode) {
                    "disabled" -> 0
                    "use_global" -> 1
                    "override" -> 2
                    else -> -1
                },
                enabled = !busy,
                onSelect = { hwidMode = listOf("disabled", "use_global", "override")[it] }
            )
            if (hwidMode == "override") {
                SettingsSwitchRow(
                    title = stringResource(R.string.ar_hwid_enabled),
                    checked = hwidEnabled, enabled = !busy, onChange = { hwidEnabled = it }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.ar_hwid_forced),
                    checked = hwidForced, enabled = !busy, onChange = { hwidForced = it }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.ar_hwid_require_manual),
                    checked = hwidRequireManual, enabled = !busy, onChange = { hwidRequireManual = it }
                )
                HostEditorTextField(
                    label = stringResource(R.string.ar_hwid_fallback),
                    value = hwidFallbackText, onChange = { hwidFallbackText = it; fieldErrors = fieldErrors - "hwidFallback" },
                    enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("hwidFallback" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
                )
                HostEditorTextField(
                    label = stringResource(R.string.ar_hwid_min),
                    value = hwidLimMinText, onChange = { hwidLimMinText = it; fieldErrors = fieldErrors - "hwidLimMin" },
                    enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("hwidLimMin" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
                )
                HostEditorTextField(
                    label = stringResource(R.string.ar_hwid_max),
                    value = hwidLimMaxText, onChange = { hwidLimMaxText = it; fieldErrors = fieldErrors - "hwidLimMax" },
                    enabled = !busy, keyboardType = KeyboardType.Number,
                error = if ("hwidLimMax" in fieldErrors) stringResource(R.string.ar_invalid_number) else null
                )
            }
        }
        }

        SettingsCard(title = stringResource(R.string.ar_role_behavior), icon = AppIcon.Settings) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_disabled_when_limited),
                checked = disabledWhenLimited, enabled = !busy, onChange = { disabledWhenLimited = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_disconnect_limited),
                checked = disconnectLimited, enabled = !busy, onChange = { disconnectLimited = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_disconnect_disabled),
                checked = disconnectDisabled, enabled = !busy, onChange = { disconnectDisabled = it }
            )
        }

        if (isBuiltIn) {
            MrmText(
                stringResource(R.string.ar_role_protected_hint),
                fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
            )
        }
    }

    if (confirmDelete && initial != null) {
        ConfirmActionDialog(
            title = stringResource(R.string.ar_role_delete),
            message = stringResource(R.string.ar_role_delete_msg, initial.name),
            confirmLabel = stringResource(R.string.ar_role_delete),
            danger = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                if (!AdminAccess.isOwnerFor(session)) {
                    error = context.getString(R.string.err_forbidden_panel)
                    return@ConfirmActionDialog
                }
                deleting = true
                scope.launch {
                    runCatching { PanelApi.deleteAdminRole(session, initial.id) }
                        .onSuccess { reportDeleted(context.getString(R.string.ar_role_deleted, initial.name)) }
                        .onFailure {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            writeBlocked = ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                            deleting = false
                            error = if (it is com.mrm.pgmanager.data.api.StaleEditException)
                    context.getString(R.string.stale_edit_conflict)
                else ApiErrorMapper.friendly(context, it)
                        }
                }
            }
        )
    }

    if (confirmDiscard) {
        ConfirmActionDialog(
            title = stringResource(R.string.ue_discard_title),
            message = stringResource(R.string.ue_discard_msg),
            confirmLabel = stringResource(R.string.ue_discard_confirm),
            danger = true,
            onDismiss = { confirmDiscard = false },
            onConfirm = { if (!busy) { confirmDiscard = false; closeEditor() } }
        )
    }
}

/** کلیدهای فیلدهای عددیِ کارتِ محدودیت‌ها — برای بازکردنِ کارت هنگامِ خطا. */
private val LIMIT_KEYS = setOf(
    "maxUsers", "dlMin", "dlMax", "expMin", "expMax",
    "hwidMin", "hwidMax", "holdMin", "holdMax"
)

/** کلیدهای فیلدهای عددیِ کارتِ HWID. */
private val HWID_KEYS = setOf("hwidFallback", "hwidLimMin", "hwidLimMax")
