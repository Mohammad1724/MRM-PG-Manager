package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.PanelAdmin
import com.mrm.pgmanager.data.model.PanelAdminRole
import com.mrm.pgmanager.data.model.PermissionScope
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserEditorFields
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGSegmentedControl
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.launch
import org.json.JSONArray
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

@Composable
private fun EditorPageScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    saving: Boolean,
    onSave: () -> Unit,
    error: String?,
    onDismissError: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = DsSpacing.Screen, bottom = DsSpacing.Mid
            ),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        PGPageHeader(title = title, subtitle = subtitle, onBack = onBack)
        error?.let { InfraBanner(text = it, success = false) { onDismissError() } }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md),
            content = content
        )
        // دکمهٔ ذخیره تمامِ عرضِ باقی‌مانده را می‌گیرد؛ با weight(0.6f) و یک
        // Spacerِ وزنی، فقط ~۳۷٪ عرض به آن می‌رسید و «Save changes» دو خطی
        // می‌شکست.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PGTextButton(text = stringResource(R.string.cancel), onClick = onBack, enabled = !saving)
            PGPrimaryButton(
                text = stringResource(R.string.ue_save),
                onClick = onSave, enabled = !saving, loading = saving,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** ردیفِ چندانتخابی با مربعِ تیک — همان قانونِ انتخابِ بقیهٔ اپ (بدونِ دکمهٔ Select). */
@Composable
private fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onToggle() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        CheckboxIcon(selected = checked, onToggle = onToggle, modifier = Modifier.size(22.dp))
        MrmText(label, fontSize = DsFont.BodyLg, color = theme.inkColor, modifier = Modifier.weight(1f))
    }
}

// ─── ویرایشگرِ ادمین ───

@Composable
fun AdminEditorPage(
    session: Session,
    initial: PanelAdmin?,
    roles: List<PanelAdminRole>,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isCreate = initial == null

    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var roleId by remember { mutableStateOf(initial?.roleId ?: roles.firstOrNull()?.id) }
    var active by remember { mutableStateOf(initial?.isDisabled != true) }
    var dataLimitText by remember {
        mutableStateOf(initial?.dataLimit?.let { UserEditorFields.formatDataLimit(it) }.orEmpty())
    }
    var telegramText by remember { mutableStateOf(initial?.telegramId?.toString().orEmpty()) }
    var discord by remember { mutableStateOf(initial?.discordWebhook.orEmpty()) }
    var profileTitle by remember { mutableStateOf(initial?.profileTitle.orEmpty()) }
    var supportUrl by remember { mutableStateOf(initial?.supportUrl.orEmpty()) }
    var subDomain by remember { mutableStateOf(initial?.subDomain.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }

    var rolePickerOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val snapshot = listOf(
        username, password, roleId, active, dataLimitText, telegramText,
        discord, profileTitle, supportUrl, subDomain, note
    ).joinToString("|")
    val initialSnapshot = remember { snapshot }
    val dirty = snapshot != initialSnapshot
    val guardedBack: () -> Unit = {
        if (!saving && !deleting) { if (dirty) confirmDiscard = true else onBack() }
    }
    androidx.activity.compose.BackHandler(onBack = guardedBack)

    val canDelete = !isCreate && initial?.isOwner != true &&
        initial?.username != AdminAccess.current?.username &&
        AdminAccess.can("admins", "delete")

    fun save() {
        val invalid = if (isCreate) {
            username.isBlank() || password.length < 12 || roleId == null
        } else {
            (password.isNotBlank() && password.length < 12) || roleId == null
        }
        if (invalid) {
            error = context.getString(R.string.ar_admin_required)
            return
        }
        val body = JSONObject()
        if (isCreate) {
            body.put("username", username.trim())
            body.put("password", password)
        } else if (password.isNotBlank()) {
            body.put("password", password)
        }
        body.put("role_id", roleId)
        body.put("status", if (active) "active" else "disabled")
        val dlText = dataLimitText.trim()
        if (dlText.isEmpty()) {
            body.put("data_limit", JSONObject.NULL)
        } else {
            val bytes = UserEditorFields.parseDataLimit(dlText)
            if (bytes == null) {
                error = context.getString(R.string.ar_invalid_number)
                return
            }
            body.put("data_limit", if (bytes == 0L) JSONObject.NULL else bytes)
        }
        val tgText = telegramText.trim()
        if (tgText.isEmpty()) {
            body.put("telegram_id", JSONObject.NULL)
        } else {
            val tg = tgText.toLongOrNull()
            if (tg == null) {
                error = context.getString(R.string.ar_invalid_number)
                return
            }
            body.put("telegram_id", tg)
        }
        fun putStr(key: String, value: String) {
            if (value.isBlank()) {
                if (!isCreate) body.put(key, JSONObject.NULL)
            } else body.put(key, value.trim())
        }
        putStr("discord_webhook", discord)
        putStr("profile_title", profileTitle)
        putStr("support_url", supportUrl)
        putStr("sub_domain", subDomain)
        putStr("note", note)

        saving = true
        scope.launch {
            runCatching {
                if (isCreate) PanelApi.createAdmin(session, body)
                else PanelApi.modifyAdmin(session, initial!!.username, body)
            }.onSuccess {
                onSaved(
                    context.getString(
                        if (isCreate) R.string.ar_admin_created else R.string.ar_admin_updated,
                        username.trim()
                    )
                )
            }.onFailure {
                saving = false
                error = ApiErrorMapper.friendly(context, it)
            }
        }
    }

    EditorPageScaffold(
        title = stringResource(if (isCreate) R.string.ar_add_admin else R.string.ar_edit_admin),
        subtitle = stringResource(R.string.ar_subtitle),
        onBack = guardedBack,
        saving = saving,
        onSave = ::save,
        error = error,
        onDismissError = { error = null }
    ) {
        SettingsCard(title = stringResource(R.string.ar_section_account), icon = AppIcon.Users) {
            if (isCreate) {
                HostEditorTextField(
                    label = stringResource(R.string.ar_admin_username),
                    value = username, onChange = { username = it }, enabled = !saving
                )
            } else {
                HostEditorTextField(
                    label = stringResource(R.string.ar_admin_username),
                    value = username, onChange = {}, enabled = false
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MrmText(
                    stringResource(if (isCreate) R.string.ar_admin_password else R.string.ar_admin_password_new),
                    fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
                )
                PGFormInput(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.ar_admin_password),
                    placeholder = stringResource(R.string.ar_admin_password_hint),
                    enabled = !saving,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
            }
            // قفل‌های سمتِ پنل (app/operation/admin.py): نقشِ ادمینِ مالک عوض
            // نمی‌شود و نمی‌شود حسابِ خودت را غیرفعال کرد — پنل هر دو را ۴۰۳
            // می‌کند، پس در فرم هم قفل‌اند تا خطا اصلاً پیش نیاید.
            val isOwnerTarget = initial?.isOwner == true
            val isSelf = initial?.username == AdminAccess.current?.username
            HostEditorPickerField(
                label = stringResource(R.string.ar_admin_role),
                value = roles.firstOrNull { it.id == roleId }?.name.orEmpty(),
                enabled = !saving && !isOwnerTarget, tag = "",
                onClick = { rolePickerOpen = true }
            )
            if (isOwnerTarget) {
                MrmText(
                    stringResource(R.string.ar_owner_role_locked),
                    fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
                )
            }
            SettingsSwitchRow(
                title = stringResource(R.string.ar_admin_status),
                subtitle = stringResource(if (active) R.string.ar_status_active else R.string.ar_status_disabled),
                checked = active, enabled = !saving && !isSelf, onChange = { active = it }
            )
            if (isSelf) {
                MrmText(
                    stringResource(R.string.ar_self_status_locked),
                    fontSize = DsFont.Small, color = LocalThemeState.current.mutedColor
                )
            }
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_data_limit),
                value = dataLimitText, onChange = { dataLimitText = it },
                enabled = !saving, hint = stringResource(R.string.ar_admin_data_limit_hint),
                keyboardType = KeyboardType.Decimal
            )
        }
        SettingsCard(title = stringResource(R.string.ar_section_profile), icon = AppIcon.Link) {
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_telegram_id),
                value = telegramText, onChange = { telegramText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_discord),
                value = discord, onChange = { discord = it }, enabled = !saving, technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_profile_title),
                value = profileTitle, onChange = { profileTitle = it }, enabled = !saving
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_support_url),
                value = supportUrl, onChange = { supportUrl = it }, enabled = !saving, technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_sub_domain),
                value = subDomain, onChange = { subDomain = it }, enabled = !saving, technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_note),
                value = note, onChange = { note = it }, enabled = !saving, singleLine = false
            )
        }
        if (canDelete) {
            PGSecondaryButton(
                text = stringResource(R.string.ar_admin_delete),
                onClick = { confirmDelete = true },
                icon = AppIcon.Delete, enabled = !saving && !deleting,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (rolePickerOpen) {
        AppDialog(onDismissRequest = { rolePickerOpen = false }) {
            val theme = LocalThemeState.current
            Column(
                Modifier.fillMaxWidth()
                    .background(theme.dialogBgColor, com.mrm.pgmanager.ui.designsystem.DsRadius.Xxl)
                    .padding(DsSpacing.Xl),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                MrmText(
                    stringResource(R.string.ar_admin_role),
                    fontSize = DsFont.Base, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = theme.inkColor
                )
                roles.forEach { role ->
                    CheckRow(
                        label = role.name,
                        checked = role.id == roleId,
                        onToggle = { roleId = role.id; rolePickerOpen = false }
                    )
                }
                PGTextButton(
                    text = stringResource(R.string.cancel),
                    onClick = { rolePickerOpen = false }
                )
            }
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
                deleting = true
                scope.launch {
                    runCatching { PanelApi.deleteAdmin(session, initial.username) }
                        .onSuccess { onDeleted(context.getString(R.string.ar_admin_deleted, initial.username)) }
                        .onFailure {
                            deleting = false
                            error = ApiErrorMapper.friendly(context, it)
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
            onConfirm = { confirmDiscard = false; onBack() }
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
    val scope = rememberCoroutineScope()
    val isCreate = initial == null
    val lim = initial?.limits
    fun daysOf(seconds: Long?): String =
        if (seconds == null) "" else Math.round(seconds / 86400.0).toString()
    fun gbOf(bytes: Long?): String =
        if (bytes == null) "" else UserEditorFields.formatDataLimit(bytes)

    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var maxUsersText by remember { mutableStateOf(lim?.maxUsers?.toString().orEmpty()) }
    var dlMinText by remember { mutableStateOf(gbOf(lim?.dataLimitMin)) }
    var dlMaxText by remember { mutableStateOf(gbOf(lim?.dataLimitMax)) }
    var expMinText by remember { mutableStateOf(daysOf(lim?.expireMin)) }
    var expMaxText by remember { mutableStateOf(daysOf(lim?.expireMax)) }
    var hwidMinText by remember { mutableStateOf(lim?.minHwidPerUser?.toString().orEmpty()) }
    var hwidMaxText by remember { mutableStateOf(lim?.maxHwidPerUser?.toString().orEmpty()) }
    var holdMinText by remember { mutableStateOf(daysOf(lim?.onHoldTimeoutMin)) }
    var holdMaxText by remember { mutableStateOf(daysOf(lim?.onHoldTimeoutMax)) }
    var featReset by remember { mutableStateOf(initial?.features?.canUseResetStrategy ?: true) }
    var featNext by remember { mutableStateOf(initial?.features?.canUseNextPlan ?: true) }
    var requireTemplate by remember { mutableStateOf(initial?.access?.requireTemplate ?: false) }
    var templateIds by remember { mutableStateOf(initial?.access?.allowedTemplateIds?.toSet() ?: emptySet()) }
    var groupIds by remember { mutableStateOf(initial?.access?.allowedGroupIds?.toSet() ?: emptySet()) }
    var hwidMode by remember { mutableStateOf(initial?.hwid?.mode ?: "use_global") }
    var hwidEnabled by remember { mutableStateOf(initial?.hwid?.enabled ?: true) }
    var hwidForced by remember { mutableStateOf(initial?.hwid?.forced ?: false) }
    var hwidRequireManual by remember { mutableStateOf(initial?.hwid?.requireHwidForManualSub ?: false) }
    var hwidFallbackText by remember { mutableStateOf(initial?.hwid?.fallbackLimit?.toString().orEmpty()) }
    var hwidLimMinText by remember { mutableStateOf(initial?.hwid?.minLimit?.toString().orEmpty()) }
    var hwidLimMaxText by remember { mutableStateOf(initial?.hwid?.maxLimit?.toString().orEmpty()) }
    var disabledWhenLimited by remember { mutableStateOf(initial?.disabledWhenLimited ?: false) }
    var disconnectLimited by remember { mutableStateOf(initial?.disconnectUsersWhenLimited ?: true) }
    var disconnectDisabled by remember { mutableStateOf(initial?.disconnectUsersWhenDisabled ?: true) }
    var perms by remember { mutableStateOf(initial?.permissions ?: emptyMap()) }

    var templates by remember { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    LaunchedEffect(session) {
        runCatching { PanelApi.userTemplates(session) }.onSuccess { templates = it }
        runCatching { PanelApi.groups(session) }.onSuccess { groups = it }
    }

    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val snapshot = listOf(
        name, maxUsersText, dlMinText, dlMaxText, expMinText, expMaxText, hwidMinText, hwidMaxText,
        holdMinText, holdMaxText, featReset, featNext, requireTemplate, templateIds, groupIds,
        hwidMode, hwidEnabled, hwidForced, hwidRequireManual, hwidFallbackText, hwidLimMinText,
        hwidLimMaxText, disabledWhenLimited, disconnectLimited, disconnectDisabled, perms
    ).joinToString("|")
    val initialSnapshot = remember { snapshot }
    val dirty = snapshot != initialSnapshot
    val guardedBack: () -> Unit = {
        if (!saving && !deleting) { if (dirty) confirmDiscard = true else onBack() }
    }
    androidx.activity.compose.BackHandler(onBack = guardedBack)

    val canDelete = !isCreate && initial?.isOwner != true && AdminAccess.can("admin_roles", "delete")

    fun setPerm(resource: String, action: String, value: Int) {
        perms = perms.toMutableMap().apply {
            val inner = (this[resource] ?: emptyMap()).toMutableMap()
            if (value == PermissionScope.NONE) inner.remove(action) else inner[action] = value
            if (inner.isEmpty()) remove(resource) else this[resource] = inner
        }
    }

    fun save() {
        if (name.isBlank()) {
            error = context.getString(R.string.ar_role_name_required)
            return
        }
        // اعتبارسنجیِ عددها: خالی = «بدونِ سقف»، وگرنه باید عددِ درست باشد.
        var numbersOk = true
        fun optInt(text: String): Int? {
            val t = text.trim()
            if (t.isEmpty()) return null
            val v = t.toIntOrNull()
            if (v == null) numbersOk = false
            return v
        }
        fun optGbSeconds(text: String, days: Boolean): Long? {
            val t = text.trim()
            if (t.isEmpty()) return null
            return if (days) {
                val d = t.toLongOrNull()
                if (d == null) {
                    numbersOk = false
                    null
                } else d * 86_400L
            } else {
                val b = UserEditorFields.parseDataLimit(t)
                if (b == null) numbersOk = false
                b
            }
        }
        val vMaxUsers = optInt(maxUsersText)
        val vDlMin = optGbSeconds(dlMinText, days = false)
        val vDlMax = optGbSeconds(dlMaxText, days = false)
        val vExpMin = optGbSeconds(expMinText, days = true)
        val vExpMax = optGbSeconds(expMaxText, days = true)
        val vHwidMin = optInt(hwidMinText)
        val vHwidMax = optInt(hwidMaxText)
        val vHoldMin = optGbSeconds(holdMinText, days = true)
        val vHoldMax = optGbSeconds(holdMaxText, days = true)
        val vFallback = optInt(hwidFallbackText)
        val vHwLimMin = optInt(hwidLimMinText)
        val vHwLimMax = optInt(hwidLimMaxText)
        if (!numbersOk) {
            error = context.getString(R.string.ar_invalid_number)
            return
        }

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
            .put(
                "allowed_template_ids",
                if (templateIds.isEmpty()) JSONObject.NULL else JSONArray(templateIds.sorted())
            )
            .put(
                "allowed_group_ids",
                if (groupIds.isEmpty()) JSONObject.NULL else JSONArray(groupIds.sorted())
            )
        root.put("access", access)

        val hwid = JSONObject().put("mode", hwidMode)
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
                else PanelApi.modifyAdminRole(session, initial!!.id, root)
            }.onSuccess {
                onSaved(
                    context.getString(
                        if (isCreate) R.string.ar_role_created else R.string.ar_role_updated,
                        name.trim()
                    )
                )
            }.onFailure {
                saving = false
                error = ApiErrorMapper.friendly(context, it)
            }
        }
    }

    EditorPageScaffold(
        title = stringResource(if (isCreate) R.string.ar_add_role else R.string.ar_edit_role),
        subtitle = stringResource(R.string.ar_subtitle),
        onBack = guardedBack,
        saving = saving,
        onSave = ::save,
        error = error,
        onDismissError = { error = null }
    ) {
        SettingsCard(title = stringResource(R.string.ar_role_name), icon = AppIcon.Lock) {
            HostEditorTextField(
                label = stringResource(R.string.ar_role_name),
                value = name, onChange = { name = it }, enabled = !saving
            )
        }

        SettingsCard(title = stringResource(R.string.ar_role_permissions), icon = AppIcon.Lock) {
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
                group.actions.forEach { pa ->
                    val state = perms[pa.resource]?.get(pa.action) ?: PermissionScope.NONE
                    val title = resourceLabelText(context, pa.resource) + " · " + actionLabelText(context, pa.action)
                    if (pa.scoped) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MrmText(title, fontSize = DsFont.Body, color = LocalThemeState.current.inkColor)
                            PGSegmentedControl(
                                labels = listOf(
                                    stringResource(R.string.ar_scope_none),
                                    stringResource(R.string.ar_scope_own),
                                    stringResource(R.string.ar_scope_all)
                                ),
                                selectedIndex = state,
                                onSelect = { setPerm(pa.resource, pa.action, it) }
                            )
                        }
                    } else {
                        SettingsSwitchRow(
                            title = title,
                            checked = state > PermissionScope.NONE,
                            enabled = !saving,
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

        SettingsCard(title = stringResource(R.string.ar_role_limits), icon = AppIcon.Gauge) {
            MrmText(
                stringResource(R.string.ar_role_limits_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_max_users),
                value = maxUsersText, onChange = { maxUsersText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_min),
                value = dlMinText, onChange = { dlMinText = it },
                enabled = !saving, keyboardType = KeyboardType.Decimal
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_max),
                value = dlMaxText, onChange = { dlMaxText = it },
                enabled = !saving, keyboardType = KeyboardType.Decimal
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_min),
                value = expMinText, onChange = { expMinText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_max),
                value = expMaxText, onChange = { expMaxText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_min),
                value = hwidMinText, onChange = { hwidMinText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_max),
                value = hwidMaxText, onChange = { hwidMaxText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_min),
                value = holdMinText, onChange = { holdMinText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_max),
                value = holdMaxText, onChange = { holdMaxText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
        }

        SettingsCard(title = stringResource(R.string.ar_role_features), icon = AppIcon.Tune) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_feat_reset),
                subtitle = stringResource(R.string.ar_role_feat_reset_hint),
                checked = featReset, enabled = !saving, onChange = { featReset = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_feat_next),
                subtitle = stringResource(R.string.ar_role_feat_next_hint),
                checked = featNext, enabled = !saving, onChange = { featNext = it }
            )
        }

        SettingsCard(title = stringResource(R.string.ar_role_access), icon = AppIcon.Template) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_require_template),
                subtitle = stringResource(R.string.ar_role_require_template_hint),
                checked = requireTemplate, enabled = !saving, onChange = { requireTemplate = it }
            )
            MrmText(
                stringResource(R.string.ar_role_allowed_templates),
                fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
            )
            MrmText(
                stringResource(R.string.ar_role_access_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            templates.forEach { t ->
                CheckRow(
                    label = t.name,
                    checked = t.id in templateIds,
                    onToggle = { templateIds = if (t.id in templateIds) templateIds - t.id else templateIds + t.id }
                )
            }
            MrmText(
                stringResource(R.string.ar_role_allowed_groups),
                fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
            )
            groups.forEach { g ->
                CheckRow(
                    label = g.name,
                    checked = g.id in groupIds,
                    onToggle = { groupIds = if (g.id in groupIds) groupIds - g.id else groupIds + g.id }
                )
            }
        }

        SettingsCard(title = stringResource(R.string.ar_role_hwid), icon = AppIcon.Device) {
            MrmText(
                stringResource(R.string.ar_role_hwid_mode),
                fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
            )
            PGSegmentedControl(
                labels = listOf(
                    stringResource(R.string.ar_hwid_use_global),
                    stringResource(R.string.ar_hwid_force_on),
                    stringResource(R.string.ar_hwid_force_off)
                ),
                selectedIndex = when (hwidMode) {
                    "force_on" -> 1
                    "force_off" -> 2
                    else -> 0
                },
                onSelect = { hwidMode = listOf("use_global", "force_on", "force_off")[it] }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_hwid_enabled),
                checked = hwidEnabled, enabled = !saving, onChange = { hwidEnabled = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_hwid_forced),
                checked = hwidForced, enabled = !saving, onChange = { hwidForced = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_hwid_require_manual),
                checked = hwidRequireManual, enabled = !saving, onChange = { hwidRequireManual = it }
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_hwid_fallback),
                value = hwidFallbackText, onChange = { hwidFallbackText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_hwid_min),
                value = hwidLimMinText, onChange = { hwidLimMinText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_hwid_max),
                value = hwidLimMaxText, onChange = { hwidLimMaxText = it },
                enabled = !saving, keyboardType = KeyboardType.Number
            )
        }

        SettingsCard(title = stringResource(R.string.ar_role_behavior), icon = AppIcon.Settings) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_disabled_when_limited),
                checked = disabledWhenLimited, enabled = !saving, onChange = { disabledWhenLimited = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_disconnect_limited),
                checked = disconnectLimited, enabled = !saving, onChange = { disconnectLimited = it }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_disconnect_disabled),
                checked = disconnectDisabled, enabled = !saving, onChange = { disconnectDisabled = it }
            )
        }

        if (canDelete) {
            PGSecondaryButton(
                text = stringResource(R.string.ar_role_delete),
                onClick = { confirmDelete = true },
                icon = AppIcon.Delete, enabled = !saving && !deleting,
                modifier = Modifier.fillMaxWidth()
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
                deleting = true
                scope.launch {
                    runCatching { PanelApi.deleteAdminRole(session, initial.id) }
                        .onSuccess { onDeleted(context.getString(R.string.ar_role_deleted, initial.name)) }
                        .onFailure {
                            deleting = false
                            error = ApiErrorMapper.friendly(context, it)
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
            onConfirm = { confirmDiscard = false; onBack() }
        )
    }
}
