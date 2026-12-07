package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.mrm.pgmanager.ui.components.LocalFormEnabled
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGSegmentedControl
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.primarySurface
import com.mrm.pgmanager.utils.ApiErrorKind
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
    deleting: Boolean = false,
    onSave: () -> Unit,
    error: String?,
    onDismissError: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    // One busy gate for the whole editor: while a save OR a delete is in
    // flight, the footer and every form control (via LocalFormEnabled, the
    // mechanism the other editors use) stop accepting edits that the
    // in-flight request would silently drop or race.
    val busy = saving || deleting
    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
            .imePadding()
            .padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = if (embedded) DsSpacing.Mid else DsSpacing.Screen, bottom = DsSpacing.Mid
            ),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        PGPageHeader(title = title, subtitle = subtitle, onBack = onBack)
        error?.let { InfraBanner(text = it, success = false) { onDismissError() } }
        CompositionLocalProvider(LocalFormEnabled provides !busy) {
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                content = content
            )
        }
        // دکمهٔ ذخیره تمامِ عرضِ باقی‌مانده را می‌گیرد؛ با weight(0.6f) و یک
        // Spacerِ وزنی، فقط ~۳۷٪ عرض به آن می‌رسید و «Save changes» دو خطی
        // می‌شکست.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PGTextButton(text = stringResource(R.string.cancel), onClick = onBack, enabled = !busy)
            PGPrimaryButton(
                text = stringResource(R.string.ue_save),
                onClick = onSave, enabled = !busy, loading = saving,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** ردیفِ چندانتخابی با مربعِ تیک — همان قانونِ انتخابِ بقیهٔ اپ (بدونِ دکمهٔ Select). */
@Composable
private fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, onToggle: () -> Unit) {
    val theme = LocalThemeState.current
    val active = enabled && LocalFormEnabled.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).alpha(if (active) 1f else 0.55f)
            .clickable(enabled = active) { onToggle() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        CheckboxIcon(selected = checked, onToggle = onToggle, modifier = Modifier.size(22.dp))
        MrmText(label, fontSize = DsFont.BodyLg, color = theme.inkColor, modifier = Modifier.weight(1f))
    }
}

/**
 * Single-choice picker row — the same 40dp radio row the unified
 * OptionPickerDialog uses for Filter/Sort/Group (that dialog and its row are
 * private to UsersScreenControls.kt, so the role picker mirrors its exact
 * structure here instead of the old hand-rolled checkbox column).
 */
@Composable
private fun RolePickerOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(DsRadius.Sm)
            .primarySurface(theme, selected, DsRadius.Sm, idle = theme.searchBgColor, idleBorder = theme.borderColor)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = DsSpacing.FieldHorizontal),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MrmText(
                label, fontSize = DsFont.Body,
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold
                else androidx.compose.ui.text.font.FontWeight.Medium,
                color = if (selected) theme.onPrimary else theme.inkColor,
                maxLines = 1, modifier = Modifier.weight(1f)
            )
            if (selected) {
                RoundedAppIcon(AppIcon.Check, tint = theme.onPrimary, size = 14.dp, modifier = Modifier.padding(start = DsSpacing.Sm))
            }
        }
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
    val busy = saving || deleting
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
    androidx.activity.compose.BackHandler(
        enabled = com.mrm.pgmanager.ui.components.LocalPageActive.current,
        onBack = guardedBack
    )

    val canDelete = !isCreate && initial?.isOwner != true &&
        initial?.username != AdminAccess.current?.username &&
        AdminAccess.can("admins", "delete")

    // Explicit reason when no role can be picked, instead of a generic
    // "required" failure on save.
    fun rolesUnavailableMessage(): String = when {
        !canReadRoles -> context.getString(R.string.ar_roles_no_permission)
        rolesLoading -> context.getString(R.string.host_editor_loading_options)
        rolesError != null -> rolesError
        else -> context.getString(R.string.ar_roles_empty_hint)
    }

    fun save() {
        val invalid = if (isCreate) {
            username.isBlank() || password.length < 12 || roleId == null
        } else {
            (password.isNotBlank() && password.length < 12) || roleId == null
        }
        if (invalid) {
            error = if (roleId == null) rolesUnavailableMessage()
            else context.getString(R.string.ar_admin_required)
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
        deleting = deleting,
        onSave = ::save,
        error = error,
        onDismissError = { error = null }
    ) {
        SettingsCard(title = stringResource(R.string.ar_section_account), icon = AppIcon.Users) {
            if (isCreate) {
                HostEditorTextField(
                    label = stringResource(R.string.ar_admin_username),
                    value = username, onChange = { username = it }, enabled = !busy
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
                    enabled = !busy,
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
                value = roles.firstOrNull { it.id == roleId }?.name
                    ?: initial?.roleName.orEmpty(),
                enabled = !busy && !isOwnerTarget, tag = "",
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
                subtitle = stringResource(if (active) R.string.ar_status_active else R.string.ar_status_disabled),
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
                value = dataLimitText, onChange = { dataLimitText = it },
                enabled = !busy, hint = stringResource(R.string.ar_admin_data_limit_hint),
                keyboardType = KeyboardType.Decimal
            )
        }
        SettingsCard(title = stringResource(R.string.ar_section_profile), icon = AppIcon.Link) {
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_telegram_id),
                value = telegramText, onChange = { telegramText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_discord),
                value = discord, onChange = { discord = it }, enabled = !busy, technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_profile_title),
                value = profileTitle, onChange = { profileTitle = it }, enabled = !busy
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_support_url),
                value = supportUrl, onChange = { supportUrl = it }, enabled = !busy, technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_sub_domain),
                value = subDomain, onChange = { subDomain = it }, enabled = !busy, technical = true
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_admin_note),
                value = note, onChange = { note = it }, enabled = !busy, singleLine = false
            )
        }
        if (canDelete) {
            PGSecondaryButton(
                text = stringResource(R.string.ar_admin_delete),
                onClick = { confirmDelete = true },
                icon = AppIcon.Delete, enabled = !busy, loading = deleting,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (rolePickerOpen) {
        // Unified single-choice picker (same frame/rows as Filter/Sort/Group):
        // scrollable, radio rows — the old checkbox Column overflowed with
        // many roles and dead-ended when the list was empty.
        AppDialog(onDismissRequest = { rolePickerOpen = false }) {
            val theme = LocalThemeState.current
            Column(
                Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.cardSurfaceColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                    .padding(DsSpacing.Lg).verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
            ) {
                MrmText(
                    stringResource(R.string.ar_admin_role),
                    fontSize = DsFont.Base, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = theme.inkColor, modifier = Modifier.padding(bottom = DsSpacing.Xs)
                )
                if (roles.isEmpty()) {
                    MrmText(
                        rolesUnavailableMessage(),
                        fontSize = DsFont.Body, color = theme.mutedColor
                    )
                } else roles.forEach { role ->
                    RolePickerOptionRow(
                        label = role.name,
                        selected = role.id == roleId,
                        onClick = { roleId = role.id; rolePickerOpen = false }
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
    // Load failures used to be swallowed, so "no permission", "load failed"
    // and "genuinely none" all looked like an empty list and existing
    // selections were invisible. Each list now carries its own state;
    // templateIds/groupIds are never touched by a failed load, so saving
    // still preserves the prior selections.
    var templatesLoading by remember { mutableStateOf(true) }
    var templatesError by remember { mutableStateOf<String?>(null) }
    var templatesNoPermission by remember { mutableStateOf(false) }
    var groupsLoading by remember { mutableStateOf(true) }
    var groupsError by remember { mutableStateOf<String?>(null) }
    var groupsNoPermission by remember { mutableStateOf(false) }

    suspend fun loadTemplates() {
        templatesLoading = true
        runCatching { PanelApi.userTemplates(session) }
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

    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val busy = saving || deleting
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
    androidx.activity.compose.BackHandler(
        enabled = com.mrm.pgmanager.ui.components.LocalPageActive.current,
        onBack = guardedBack
    )

    // The panel payload carries no built-in flag (AdminRoleResponse is
    // id/is_owner/...); built-ins are ids 1..3 in both the backend
    // (AdminRole.is_builtin) and the dashboard (BUILT_IN_ROLE_IDS), and
    // deleting one is a panel 403 — so no Delete button for them.
    val isBuiltIn = initial != null && initial.id in 1..3
    val canDelete = !isCreate && !isBuiltIn && AdminAccess.can("admin_roles", "delete")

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
        deleting = deleting,
        onSave = ::save,
        error = error,
        onDismissError = { error = null }
    ) {
        SettingsCard(title = stringResource(R.string.ar_role_name), icon = AppIcon.Lock) {
            HostEditorTextField(
                label = stringResource(R.string.ar_role_name),
                value = name, onChange = { name = it }, enabled = !busy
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

        SettingsCard(title = stringResource(R.string.ar_role_limits), icon = AppIcon.Gauge) {
            MrmText(
                stringResource(R.string.ar_role_limits_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_max_users),
                value = maxUsersText, onChange = { maxUsersText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_min),
                value = dlMinText, onChange = { dlMinText = it },
                enabled = !busy, keyboardType = KeyboardType.Decimal
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_dl_max),
                value = dlMaxText, onChange = { dlMaxText = it },
                enabled = !busy, keyboardType = KeyboardType.Decimal
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_min),
                value = expMinText, onChange = { expMinText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_exp_max),
                value = expMaxText, onChange = { expMaxText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_min),
                value = hwidMinText, onChange = { hwidMinText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hwid_max),
                value = hwidMaxText, onChange = { hwidMaxText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_min),
                value = holdMinText, onChange = { holdMinText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
            HostEditorTextField(
                label = stringResource(R.string.ar_role_limit_hold_max),
                value = holdMaxText, onChange = { holdMaxText = it },
                enabled = !busy, keyboardType = KeyboardType.Number
            )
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

        SettingsCard(title = stringResource(R.string.ar_role_access), icon = AppIcon.Template) {
            SettingsSwitchRow(
                title = stringResource(R.string.ar_role_require_template),
                subtitle = stringResource(R.string.ar_role_require_template_hint),
                checked = requireTemplate, enabled = !busy, onChange = { requireTemplate = it }
            )
            MrmText(
                stringResource(R.string.ar_role_allowed_templates),
                fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
            )
            MrmText(
                stringResource(R.string.ar_role_access_hint),
                fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
            )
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
                    checked = t.id in templateIds,
                    enabled = !busy,
                    onToggle = { templateIds = if (t.id in templateIds) templateIds - t.id else templateIds + t.id }
                )
            }
            // Selections whose rows are not loaded (load failed, or the
            // template was deleted) stay visible and removable.
            (templateIds - templates.map { it.id }.toSet()).sorted().forEach { id ->
                CheckRow(
                    label = "#$id",
                    checked = true,
                    enabled = !busy,
                    onToggle = { templateIds = templateIds - id }
                )
            }
            MrmText(
                stringResource(R.string.ar_role_allowed_groups),
                fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor
            )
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
                    checked = g.id in groupIds,
                    enabled = !busy,
                    onToggle = { groupIds = if (g.id in groupIds) groupIds - g.id else groupIds + g.id }
                )
            }
            (groupIds - groups.map { it.id }.toSet()).sorted().forEach { id ->
                CheckRow(
                    label = "#$id",
                    checked = true,
                    enabled = !busy,
                    onToggle = { groupIds = groupIds - id }
                )
            }
        }

        SettingsCard(title = stringResource(R.string.ar_role_hwid), icon = AppIcon.Device) {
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
                    value = hwidFallbackText, onChange = { hwidFallbackText = it },
                    enabled = !busy, keyboardType = KeyboardType.Number
                )
                HostEditorTextField(
                    label = stringResource(R.string.ar_hwid_min),
                    value = hwidLimMinText, onChange = { hwidLimMinText = it },
                    enabled = !busy, keyboardType = KeyboardType.Number
                )
                HostEditorTextField(
                    label = stringResource(R.string.ar_hwid_max),
                    value = hwidLimMaxText, onChange = { hwidLimMaxText = it },
                    enabled = !busy, keyboardType = KeyboardType.Number
                )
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

        if (canDelete) {
            PGSecondaryButton(
                text = stringResource(R.string.ar_role_delete),
                onClick = { confirmDelete = true },
                icon = AppIcon.Delete, enabled = !busy, loading = deleting,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (isBuiltIn) {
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
