package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.HeaderPlacement
import com.mrm.pgmanager.data.model.PanelCustomVariable
import com.mrm.pgmanager.data.model.PanelGeneralSection
import com.mrm.pgmanager.data.model.PanelHwidSection
import com.mrm.pgmanager.data.model.PanelNotificationSection
import com.mrm.pgmanager.data.model.PanelApplicationEntry
import com.mrm.pgmanager.data.model.PanelKeyValue
import com.mrm.pgmanager.data.model.PanelNotificationEnableSection
import com.mrm.pgmanager.data.model.PanelSubRule
import com.mrm.pgmanager.data.model.PanelTelegramBotSection
import com.mrm.pgmanager.data.model.PanelWebhookEntry
import com.mrm.pgmanager.data.model.PanelWebhookSection
import com.mrm.pgmanager.data.model.PanelRuntimeSettings
import com.mrm.pgmanager.data.model.PanelSettingsErrors
import com.mrm.pgmanager.data.model.PanelSubscriptionSection
import com.mrm.pgmanager.data.model.ShadowsocksMethod
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.dialogs.ChipSelector
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.dialogs.SettingsStepper
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsGlass
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * بدنهٔ چهار تبِ «تنظیماتِ پنل».
 *
 * ### قاعدهٔ مشترکِ هر تب
 *  • یک **پیش‌نویس** (`draft`) از بخشِ سرور نگه داشته می‌شود؛ ذخیره فقط با
 *    «ذخیره» انجام می‌شود و «بازگردانی» پیش‌نویس را به مقدارِ فعلیِ سرور برمی‌گرداند.
 *    این‌طور یک سوئیچِ اشتباهی بی‌درنگ روی سرور نمی‌نشیند.
 *  • اعتبارسنجیِ محلی ([PanelSettingsErrors]) پیش از درخواست اجرا می‌شود؛ ولی
 *    حرفِ آخر با پنل است و ۴۲۲/۴۰۳ با `detail` خودش نشان داده می‌شود.
 *  • بدونِ مجوزِ `settings.update` فیلدها **فقط‌خواندنی** می‌شوند (به‌جای پنهان‌کردن،
 *    تا ادمینِ محدود هم بتواند ببیند سرور چه تنظیمی دارد).
 */

// ── تبِ ۱: عمومی ─────────────────────────────────────────────────────────────

@Composable
internal fun GeneralSettingsTab(
    section: PanelGeneralSection,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelGeneralSection?, Pair<PanelRuntimeSettings, PanelRuntimeSettings>?) -> Unit,
    runtime: PanelRuntimeSettings? = null
) {
    val theme = LocalThemeState.current
    // Only fields owned by this form define its draft identity. Variables are edited elsewhere.
    var draft by remember(section.defaultMethod, section.onHoldTimeoutAction) { mutableStateOf(section) }
    var error by remember { mutableStateOf<String?>(null) }
    val candidate = section.copy(defaultMethod = draft.defaultMethod, onHoldTimeoutAction = draft.onHoldTimeoutAction)
    val generalDirty = candidate.defaultMethod != section.defaultMethod ||
        candidate.onHoldTimeoutAction != section.onHoldTimeoutAction
    // Runtime تهِ همین تب است (مثل پنل ۵٫۶) و حالا با بخشِ عمومی یک فوتر دارد:
    // فقط بخشِ کثیف فرستاده می‌شود، مثل قبل.
    val runtimeDraft = runtime?.let { rememberRuntimeDraft(it) }
    var pendingRuntime by remember { mutableStateOf<PanelRuntimeSettings?>(null) }
    val runtimeInvalid = stringResource(R.string.ps_runtime_invalid)
    LaunchedEffect(draft, runtimeDraft?.draft, runtimeDraft?.fail, runtimeDraft?.recover,
        runtimeDraft?.timeout, runtimeDraft?.backoff) { error = null }

    val title = stringResource(R.string.ps_general_card)
    val methodLabel = stringResource(R.string.ps_default_method)
    val holdLabel = stringResource(R.string.ps_on_hold_action)
    val holdHint = stringResource(R.string.ps_on_hold_hint)
    val holdLabels = listOf(
        stringResource(R.string.ps_on_hold_activate),
        stringResource(R.string.ps_on_hold_disable),
        stringResource(R.string.ps_on_hold_delete)
    )
    val holdValues = listOf("activate", "disable", "delete")

    fun saveAll(runtimeCandidate: PanelRuntimeSettings?) {
        onSave(
            if (generalDirty) candidate else null,
            if (runtime != null && runtimeCandidate != null && runtimeDraft?.dirty == true)
                runtime to runtimeCandidate else null
        )
    }

    TabScaffold {
        SettingsCard(title = title, icon = AppIcon.Tune, collapsible = true,
            collapsedSummary = draft.defaultMethod) {
            InfraFieldLabel(methodLabel)
            ChipSelector(
                values = ShadowsocksMethod.all,
                labels = ShadowsocksMethod.all,
                selected = draft.defaultMethod,
                enabled = canEdit,
                onSelect = { draft = draft.copy(defaultMethod = it) }
            )
            InfraFieldLabel(holdLabel)
            ChipSelector(
                values = holdValues,
                labels = holdLabels,
                selected = draft.onHoldTimeoutAction,
                enabled = canEdit,
                onSelect = { draft = draft.copy(onHoldTimeoutAction = it) }
            )
            Text(holdHint, fontSize = DsFont.Small, color = theme.mutedColor)
        }

        if (runtimeDraft != null) RuntimeSettingsCards(runtimeDraft, canEdit)

        DraftFooter(
            dirty = generalDirty || runtimeDraft?.dirty == true,
            canEdit = canEdit,
            saving = saving,
            error = error,
            tab = "general",
            onSave = {
                val problem = if (generalDirty) candidate.validate() else null
                val runtimeCandidate = if (runtimeDraft?.dirty == true) runtimeDraft.candidate() else null
                error = problem ?: if (runtimeDraft?.dirty == true && runtimeCandidate == null)
                    runtimeInvalid else null
                if (error == null) {
                    if (runtime != null && runtimeCandidate != null &&
                        !runtime.resetUsageCleanChartData && runtimeCandidate.resetUsageCleanChartData
                    ) pendingRuntime = runtimeCandidate else saveAll(runtimeCandidate)
                }
            },
            onRevert = {
                draft = section
                runtimeDraft?.revert()
                error = null
            }
        )
    }
    pendingRuntime?.let { runtimeCandidate ->
        com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
            title = stringResource(R.string.ps_reset_chart),
            message = stringResource(R.string.ps_reset_chart_confirm),
            confirmLabel = stringResource(R.string.ps_save),
            danger = true,
            onDismiss = { pendingRuntime = null },
            onConfirm = { pendingRuntime = null; saveAll(runtimeCandidate) }
        )
    }
}

/**
 * کارتِ متغیرهای سفارشی — در پنل زیرِ Subscriptions است، پس در اپ هم همان‌جاست؛
 * ذخیره‌اش اما از مسیرِ بخشِ عمومی می‌گذرد، چون API پنل آن را همان‌جا می‌پذیرد.
 */
@Composable
private fun CustomVariablesCard(
    draft: List<PanelCustomVariable>,
    canEdit: Boolean,
    onDraftChange: (List<PanelCustomVariable>) -> Unit
) {
    val theme = LocalThemeState.current
    val varKey = stringResource(R.string.ps_var_key)
    val varValue = stringResource(R.string.ps_var_value)
    val deleteLabel = stringResource(R.string.ps_var_delete)

    SettingsCard(title = stringResource(R.string.ps_vars_card), icon = AppIcon.ListRows,
        collapsible = true, initiallyExpanded = false, collapsedSummary = "${draft.size}") {
        Text(stringResource(R.string.ps_vars_hint), fontSize = DsFont.Small, color = theme.mutedColor)
        if (draft.isEmpty()) {
            Text(stringResource(R.string.ps_vars_empty), fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        draft.forEachIndexed { index, variable ->
            if (canEdit) VariableRow(
                variable = variable,
                keyLabel = varKey,
                valueLabel = varValue,
                deleteLabel = deleteLabel,
                onChange = { updated ->
                    onDraftChange(draft.toMutableList().also { it[index] = updated })
                },
                onDelete = {
                    onDraftChange(draft.filterIndexed { i, _ -> i != index })
                }
            ) else SettingsInfoRow(
                label = variable.normalizedKey().ifBlank { varKey },
                value = variable.value
            )
        }
        if (canEdit) SettingsAddButton(stringResource(R.string.ps_var_add)) {
            onDraftChange(draft + PanelCustomVariable(""))
        }
    }
}

// ── تبِ ۲: اشتراک ────────────────────────────────────────────────────────────

@Composable
internal fun SubscriptionSettingsTab(
    section: PanelSubscriptionSection,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelSubscriptionSection?, List<PanelCustomVariable>?) -> Unit,
    variables: List<PanelCustomVariable> = emptyList(),
    hasVariables: Boolean = false
) {
    val theme = LocalThemeState.current
    var draft by remember(section) { mutableStateOf(section) }
    var error by remember(section) { mutableStateOf<String?>(null) }
    var clientsLimit by remember(section) { mutableStateOf(section.clientsLimit?.toString().orEmpty()) }
    var varsDraft by remember(variables) { mutableStateOf(variables) }
    // خطای اعتبارسنجی با هر تغییرِ پیش‌نویس پاک می‌شود، نه فقط با ذخیرهٔ بعدی.
    LaunchedEffect(draft, clientsLimit, varsDraft) { error = null }

    val linkTitle = stringResource(R.string.ps_sub_link_card)
    val prefixLabel = stringResource(R.string.ps_url_prefix)
    val prefixHint = stringResource(R.string.ps_url_prefix_hint)
    val intervalLabel = stringResource(R.string.ps_update_interval)
    val profileLabel = stringResource(R.string.ps_profile_title)
    val supportLabel = stringResource(R.string.ps_support_url)
    val announceTitle = stringResource(R.string.ps_announce_card)
    val announceLabel = stringResource(R.string.ps_announce)
    val announceUrlLabel = stringResource(R.string.ps_announce_url)
    val headersTitle = stringResource(R.string.ps_headers_card)
    val placementLabel = stringResource(R.string.ps_header_placement)
    val placementLabels = listOf(
        stringResource(R.string.ps_header_header),
        stringResource(R.string.ps_header_body_start),
        stringResource(R.string.ps_header_body_end)
    )
    val behaviourTitle = stringResource(R.string.ps_behavior_card)
    val allowBrowser = stringResource(R.string.ps_allow_browser)
    val allowBrowserHint = stringResource(R.string.ps_allow_browser_hint)
    val disableTemplate = stringResource(R.string.ps_disable_template)
    val disableTemplateHint = stringResource(R.string.ps_disable_template_hint)
    val randomize = stringResource(R.string.ps_randomize_order)
    val randomizeHint = stringResource(R.string.ps_randomize_order_hint)
    val formatsTitle = stringResource(R.string.ps_formats_card)
    val formatsHint = stringResource(R.string.ps_formats_hint)

    TabScaffold {
        SettingsCard(title = linkTitle, icon = AppIcon.Link, collapsible = true,
            collapsedSummary = draft.urlPrefix) {
            LabeledField(
                label = prefixLabel,
                value = draft.urlPrefix,
                placeholder = "sub",
                enabled = canEdit,
                onChange = { draft = draft.copy(urlPrefix = it) }
            )
            Text(prefixHint, fontSize = DsFont.Small, color = theme.mutedColor)
            if (canEdit) SettingsStepper(
                label = intervalLabel,
                value = draft.updateInterval.coerceIn(1, 168),
                unit = "h",
                range = 1..168,
                onChange = { draft = draft.copy(updateInterval = it) }
            ) else SettingsInfoRow(intervalLabel, draft.updateInterval.toString())
            LabeledField(
                label = profileLabel,
                value = draft.profileTitle,
                enabled = canEdit,
                onChange = { draft = draft.copy(profileTitle = it) }
            )
            LabeledField(
                label = supportLabel,
                value = draft.supportUrl,
                placeholder = "https://t.me/…",
                enabled = canEdit,
                keyboardType = KeyboardType.Uri,
                onChange = { draft = draft.copy(supportUrl = it) }
            )
        }

        SettingsCard(title = announceTitle, icon = AppIcon.Note, collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${draft.announce.length}/128") {
            LabeledField(
                label = announceLabel,
                value = draft.announce,
                enabled = canEdit,
                error = if (error == PanelSettingsErrors.ANNOUNCE_TOO_LONG)
                    stringResource(R.string.settings_err_announce_long) else null,
                onChange = { draft = draft.copy(announce = it) }
            )
            Text("${draft.announce.length}/128", fontSize = DsFont.Small, color = theme.mutedColor)
            LabeledField(
                label = announceUrlLabel,
                value = draft.announceUrl,
                placeholder = "https://…",
                enabled = canEdit,
                keyboardType = KeyboardType.Uri,
                onChange = { draft = draft.copy(announceUrl = it) }
            )
        }

        SettingsCard(title = headersTitle, icon = AppIcon.GridView, collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${draft.responseHeaders.size}") {
            InfraFieldLabel(placementLabel)
            ChipSelector(
                values = HeaderPlacement.all,
                labels = placementLabels,
                selected = draft.headerPlacement,
                enabled = canEdit,
                onSelect = { draft = draft.copy(headerPlacement = it) }
            )
            KeyValueEditor(
                entries = draft.responseHeaders,
                canEdit = canEdit,
                onChange = { draft = draft.copy(responseHeaders = it) }
            )
        }

        SettingsCard(title = behaviourTitle, icon = AppIcon.StatusActive, collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${listOf(draft.allowBrowserConfig, draft.disableSubTemplate, draft.randomizeOrder).count { it }}/3") {
            SettingsSwitchRow(
                title = allowBrowser,
                subtitle = allowBrowserHint,
                checked = draft.allowBrowserConfig,
                enabled = canEdit,
                onChange = { draft = draft.copy(allowBrowserConfig = it) }
            )
            SettingsSwitchRow(
                title = disableTemplate,
                subtitle = disableTemplateHint,
                checked = draft.disableSubTemplate,
                enabled = canEdit,
                onChange = { draft = draft.copy(disableSubTemplate = it) }
            )
            SettingsSwitchRow(
                title = randomize,
                subtitle = randomizeHint,
                checked = draft.randomizeOrder,
                enabled = canEdit,
                onChange = { draft = draft.copy(randomizeOrder = it) }
            )
            if (section.clientsLimit != null) {
                LabeledField(
                    label = stringResource(R.string.ps_clients_limit),
                    value = clientsLimit,
                    enabled = canEdit,
                    keyboardType = KeyboardType.Number,
                    error = if (error == "settings_err_integer")
                        stringResource(R.string.settings_err_integer) else null,
                    onChange = { clientsLimit = it.trim() }
                )
                Text(stringResource(R.string.ps_clients_limit_hint), fontSize = DsFont.Small, color = theme.mutedColor)
            }
        }

        SettingsCard(title = formatsTitle, icon = AppIcon.Template, collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${draft.manualFormats.values.count { it }}/${draft.manualFormats.size}") {
            Text(formatsHint, fontSize = DsFont.Small, color = theme.mutedColor)
            draft.manualFormats.keys.forEach { key ->
                val on = draft.manualFormats[key] ?: true
                FormatToggleRow(
                    name = formatLabel(key),
                    checked = on,
                    enabled = canEdit,
                    onChange = { draft = draft.copy(manualFormats = draft.manualFormats + (key to it)) }
                )
            }
        }

        SettingsCard(title = stringResource(R.string.ps_rules_card), icon = AppIcon.Filter, collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${draft.rules.size}") {
            Text(stringResource(R.string.ps_rules_hint), fontSize = DsFont.Small, color = theme.mutedColor)
            draft.rules.forEachIndexed { index, rule ->
                Text(
                    stringResource(R.string.ps_rule_title, index + 1),
                    fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                )
                LabeledField(
                    label = stringResource(R.string.ps_rule_pattern),
                    value = rule.pattern,
                    placeholder = ".*",
                    enabled = canEdit,
                    onChange = { value ->
                        draft = draft.copy(rules = draft.rules.mapIndexed { i, item ->
                            if (i == index) item.copy(pattern = value) else item
                        })
                    }
                )
                InfraFieldLabel(stringResource(R.string.ps_rule_target))
                ChipSelector(
                    values = PanelSubscriptionSection.RULE_TARGETS,
                    labels = PanelSubscriptionSection.RULE_TARGETS.map { formatLabel(it) },
                    selected = rule.target,
                    enabled = canEdit,
                    onSelect = { target ->
                        draft = draft.copy(rules = draft.rules.mapIndexed { i, item ->
                            if (i == index) item.copy(target = target) else item
                        })
                    }
                )
                KeyValueEditor(
                    entries = rule.headers,
                    canEdit = canEdit,
                    onChange = { headers ->
                        draft = draft.copy(rules = draft.rules.mapIndexed { i, item ->
                            if (i == index) item.copy(headers = headers) else item
                        })
                    }
                )
                if (canEdit) SettingsRemoveButton(stringResource(R.string.ps_rule_remove)) {
                    draft = draft.copy(rules = draft.rules.filterIndexed { i, _ -> i != index })
                }
            }
            if (canEdit) SettingsAddButton(stringResource(R.string.ps_rule_add)) {
                draft = draft.copy(rules = draft.rules + PanelSubRule())
            }
        }

        SettingsCard(title = stringResource(R.string.ps_apps_card), icon = AppIcon.Device, collapsible = true, initiallyExpanded = false,
            collapsedSummary = "${draft.applications.size}") {
            Text(stringResource(R.string.ps_apps_hint), fontSize = DsFont.Small, color = theme.mutedColor)
            draft.applications.forEachIndexed { index, app ->
                fun update(transform: (PanelApplicationEntry) -> PanelApplicationEntry) {
                    draft = draft.copy(applications = draft.applications.mapIndexed { i, item ->
                        if (i == index) transform(item) else item
                    })
                }
                Text(
                    app.name.ifBlank { stringResource(R.string.ps_app_title, index + 1) },
                    fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                )
                LabeledField(
                    label = stringResource(R.string.ps_app_name),
                    value = app.name,
                    enabled = canEdit,
                    onChange = { value -> update { it.copy(name = value) } }
                )
                InfraFieldLabel(stringResource(R.string.ps_app_platform))
                ChipSelector(
                    values = PanelSubscriptionSection.APP_PLATFORMS,
                    labels = PanelSubscriptionSection.APP_PLATFORMS,
                    selected = app.platform,
                    enabled = canEdit,
                    onSelect = { platform -> update { it.copy(platform = platform) } }
                )
                LabeledField(
                    label = stringResource(R.string.ps_app_icon_url),
                    value = app.iconUrl,
                    enabled = canEdit,
                    keyboardType = KeyboardType.Uri,
                    onChange = { value -> update { it.copy(iconUrl = value) } }
                )
                LabeledField(
                    label = stringResource(R.string.ps_app_import_url),
                    value = app.importUrl,
                    placeholder = "app://import/{url}",
                    enabled = canEdit,
                    keyboardType = KeyboardType.Uri,
                    onChange = { value -> update { it.copy(importUrl = value) } }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.ps_app_recommended),
                    checked = app.recommended,
                    enabled = canEdit,
                    onChange = { value -> update { it.copy(recommended = value) } }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.ps_app_hwid_only),
                    checked = app.showWhenHwid,
                    enabled = canEdit,
                    onChange = { value -> update { it.copy(showWhenHwid = value) } }
                )
                if (app.downloadLinksCount > 0) {
                    SettingsInfoRow(
                        label = stringResource(R.string.ps_app_downloads),
                        value = "${app.downloadLinksCount}"
                    )
                }
                if (canEdit) SettingsRemoveButton(stringResource(R.string.ps_app_remove)) {
                    draft = draft.copy(applications = draft.applications.filterIndexed { i, _ -> i != index })
                }
            }
            if (canEdit) SettingsAddButton(stringResource(R.string.ps_app_add)) {
                draft = draft.copy(applications = draft.applications + PanelApplicationEntry())
            }
        }

        if (hasVariables) {
            CustomVariablesCard(
                draft = varsDraft,
                canEdit = canEdit,
                onDraftChange = { varsDraft = it }
            )
        }

        // یک فوتر برای هر دو بخش؛ فقط بخشِ کثیف فرستاده می‌شود.
        DraftFooter(
            dirty = draft != section || clientsLimit != section.clientsLimit?.toString().orEmpty() ||
                varsDraft != variables,
            canEdit = canEdit,
            saving = saving,
            error = error,
            tab = "subscription",
            onSave = {
                val subDirty = draft != section ||
                    clientsLimit != section.clientsLimit?.toString().orEmpty()
                val parsedLimit = clientsLimit.toIntOrNull()
                val candidate = if (section.clientsLimit != null && parsedLimit != null) {
                    draft.copy(clientsLimit = parsedLimit)
                } else draft
                val problem = when {
                    subDirty && section.clientsLimit != null && parsedLimit == null ->
                        "settings_err_integer"
                    subDirty -> candidate.validate()
                    else -> null
                } ?: if (varsDraft != variables) PanelCustomVariable.validateAll(varsDraft) else null
                error = problem
                if (problem == null) onSave(
                    if (subDirty) candidate else null,
                    if (varsDraft != variables) varsDraft else null
                )
            },
            onRevert = {
                draft = section
                clientsLimit = section.clientsLimit?.toString().orEmpty()
                varsDraft = variables
                error = null
            }
        )
    }
}

// ── تبِ ۳: دستگاه‌ها (HWID) ──────────────────────────────────────────────────

@Composable
internal fun HwidSettingsTab(
    section: PanelHwidSection,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelHwidSection) -> Unit
) {
    val theme = LocalThemeState.current
    var draft by remember(section) { mutableStateOf(section) }
    // سقف‌ها اختیاری‌اند (null = بی‌حد)؛ برای همین به‌صورت متن نگه داشته می‌شوند
    // تا «خالی» از «صفر» قابلِ تفکیک بماند.
    var fallback by remember(section) { mutableStateOf(section.fallbackLimit?.toString() ?: "") }
    var minLimit by remember(section) { mutableStateOf(section.minLimit?.toString() ?: "") }
    var maxLimit by remember(section) { mutableStateOf(section.maxLimit?.toString() ?: "") }
    var error by remember(section) { mutableStateOf<String?>(null) }

    val title = stringResource(R.string.ps_hwid_card)
    val enabledLabel = stringResource(R.string.ps_hwid_enabled)
    val enabledHint = stringResource(R.string.ps_hwid_enabled_hint)
    val forcedLabel = stringResource(R.string.ps_hwid_forced)
    val forcedHint = stringResource(R.string.ps_hwid_forced_hint)
    val manualLabel = stringResource(R.string.ps_hwid_manual)
    val manualHint = stringResource(R.string.ps_hwid_manual_hint)
    val fallbackLabel = stringResource(R.string.ps_hwid_fallback)
    val minLabel = stringResource(R.string.ps_hwid_min)
    val maxLabel = stringResource(R.string.ps_hwid_max)
    val unlimited = stringResource(R.string.ps_hwid_unlimited)
    val hint = stringResource(R.string.ps_hwid_hint)

    // Persian/Arabic digits parse as numbers; invalid input stays INVALID
    // so saving errors instead of silently clearing the limit to unlimited.
    fun draftNow(): PanelHwidSection = draft.copy(
        fallbackLimit = PanelHwidSection.parseLimit(fallback),
        minLimit = PanelHwidSection.parseLimit(minLimit),
        maxLimit = PanelHwidSection.parseLimit(maxLimit)
    )
    fun limitInvalid(text: String): Boolean =
        PanelHwidSection.parseLimit(text) == PanelHwidSection.INVALID

    LaunchedEffect(draft, fallback, minLimit, maxLimit) { error = null }
    TabScaffold {
        SettingsCard(title = title, icon = AppIcon.Device, collapsible = true,
            collapsedSummary = if (draft.enabled) maxLimit.ifBlank { unlimited } else "—") {
            SettingsSwitchRow(
                title = enabledLabel,
                subtitle = enabledHint,
                checked = draft.enabled,
                enabled = canEdit,
                onChange = { draft = draft.copy(enabled = it) }
            )
            SettingsSwitchRow(
                title = forcedLabel,
                subtitle = forcedHint,
                checked = draft.forced,
                enabled = canEdit && draft.enabled,
                onChange = { draft = draft.copy(forced = it) }
            )
            SettingsSwitchRow(
                title = manualLabel,
                subtitle = manualHint,
                checked = draft.requireHwidForManualSub,
                enabled = canEdit && draft.enabled,
                onChange = { draft = draft.copy(requireHwidForManualSub = it) }
            )
            LabeledField(
                label = fallbackLabel,
                value = fallback,
                placeholder = unlimited,
                enabled = canEdit && draft.enabled,
                keyboardType = KeyboardType.Number,
                error = if (error == "settings_err_hwid_limit" && limitInvalid(fallback))
                    stringResource(R.string.settings_err_hwid_limit) else null,
                onChange = { fallback = it.trim() }
            )
            LabeledField(
                label = minLabel,
                value = minLimit,
                placeholder = unlimited,
                enabled = canEdit && draft.enabled,
                keyboardType = KeyboardType.Number,
                error = if (error == "settings_err_hwid_limit" && limitInvalid(minLimit))
                    stringResource(R.string.settings_err_hwid_limit) else null,
                onChange = { minLimit = it.trim() }
            )
            LabeledField(
                label = maxLabel,
                value = maxLimit,
                placeholder = unlimited,
                enabled = canEdit && draft.enabled,
                keyboardType = KeyboardType.Number,
                error = if (error == "settings_err_hwid_limit" && limitInvalid(maxLimit))
                    stringResource(R.string.settings_err_hwid_limit) else null,
                onChange = { maxLimit = it.trim() }
            )
            Text(hint, fontSize = DsFont.Small, color = theme.mutedColor)
        }

        DraftFooter(
            dirty = draftNow() != section ||
                fallback != section.fallbackLimit?.toString().orEmpty() ||
                minLimit != section.minLimit?.toString().orEmpty() ||
                maxLimit != section.maxLimit?.toString().orEmpty(),
            canEdit = canEdit,
            saving = saving,
            error = error,
            tab = "hwid",
            onSave = {
                val candidate = draftNow()
                // Non-numeric / over-4-digit input must error, never be
                // filtered or truncated into a different limit.
                val problem = if (listOf(fallback, minLimit, maxLimit).any { limitInvalid(it) })
                    "settings_err_hwid_limit" else candidate.validate()
                error = problem
                if (problem == null) onSave(candidate)
            },
            onRevert = {
                draft = section
                fallback = section.fallbackLimit?.toString() ?: ""
                minLimit = section.minLimit?.toString() ?: ""
                maxLimit = section.maxLimit?.toString() ?: ""
                error = null
            }
        )
    }
}

// ── تبِ ۴: اعلان‌ها ──────────────────────────────────────────────────────────

@Composable
internal fun NotificationsSettingsTab(
    section: PanelNotificationSection,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelNotificationSection?, PanelNotificationEnableSection?) -> Unit,
    enableSection: PanelNotificationEnableSection
) {
    val theme = LocalThemeState.current
    var draft by remember(section) { mutableStateOf(section) }
    var chat by remember(section) { mutableStateOf(section.telegramChatId?.toString() ?: "") }
    var topic by remember(section) { mutableStateOf(section.telegramTopicId?.toString() ?: "") }
    var error by remember(section) { mutableStateOf<String?>(null) }

    val title = stringResource(R.string.ps_notif_card)
    val telegramLabel = stringResource(R.string.ps_notif_telegram)
    val discordLabel = stringResource(R.string.ps_notif_discord)
    val tokenLabel = stringResource(R.string.ps_tg_token)
    val tokenHint = stringResource(R.string.ps_tg_token_hint)
    val chatLabel = stringResource(R.string.ps_tg_chat)
    val topicLabel = stringResource(R.string.ps_tg_topic)
    val webhookLabel = stringResource(R.string.ps_discord_webhook)
    val retriesLabel = stringResource(R.string.ps_retries)
    val channelsHint = stringResource(R.string.ps_notif_channels_hint)

    fun draftNow(): PanelNotificationSection = draft.copy(
        telegramChatId = chat.trim().toLongOrNull(),
        telegramTopicId = topic.trim().toLongOrNull()
    )

    var enableDraft by remember(enableSection) { mutableStateOf(enableSection) }
    var percentages by remember(enableSection) {
        mutableStateOf(enableSection.adminWarningPercentages.joinToString(", "))
    }
    var enableError by remember(enableSection) { mutableStateOf<String?>(null) }

    LaunchedEffect(draft, chat, topic) { error = null }
    LaunchedEffect(enableDraft, percentages) { enableError = null }

    fun draftEnableNow(): PanelNotificationEnableSection = enableDraft.copy(
        // Strict parse; null (invalid entry) falls back to the saved list for
        // dirty-checking only — saving is blocked by the footer validation.
        adminWarningPercentages = parseIntList(percentages, 1..100)
            ?: enableSection.adminWarningPercentages
    )

    TabScaffold {
        SettingsCard(title = title, icon = AppIcon.Bell, collapsible = true,
            collapsedSummary = if (draft.notifyTelegram) telegramLabel else "—") {
            SettingsSwitchRow(
                title = telegramLabel,
                checked = draft.notifyTelegram,
                enabled = canEdit,
                onChange = { draft = draft.copy(notifyTelegram = it) }
            )
            LabeledField(
                label = tokenLabel,
                value = draft.telegramApiToken,
                placeholder = if (draft.tokenStored && !draft.tokenCleared) "********" else "123456789:AA…",
                enabled = canEdit,
                secret = true,
                onChange = { draft = draft.copy(telegramApiToken = it, tokenCleared = false) }
            )
            if (draft.tokenCleared) {
                Text(
                    stringResource(R.string.ps_tg_token_removed_hint),
                    fontSize = DsFont.Small,
                    color = theme.accentTextColor
                )
            } else {
                Text(tokenHint, fontSize = DsFont.Small, color = theme.mutedColor)
                if (canEdit && draft.tokenStored && draft.telegramApiToken.isEmpty()) {
                    SettingsRemoveButton(stringResource(R.string.ps_tg_token_remove)) {
                        draft = draft.copy(tokenCleared = true)
                    }
                }
            }
            LabeledField(
                label = chatLabel,
                value = chat,
                placeholder = "-100…",
                enabled = canEdit,
                // Ascii, not Number: many Number keyboards have no minus key.
                keyboardType = KeyboardType.Ascii,
                error = if (error == "settings_err_chat_topic_id" && chat.isNotBlank() &&
                    chat.trim().toLongOrNull() == null)
                    stringResource(R.string.settings_err_chat_topic_id) else null,
                onChange = { chat = it.trim() }
            )
            LabeledField(
                label = topicLabel,
                value = topic,
                enabled = canEdit,
                keyboardType = KeyboardType.Number,
                error = if (error == "settings_err_chat_topic_id" && topic.isNotBlank() &&
                    topic.trim().toLongOrNull() == null)
                    stringResource(R.string.settings_err_chat_topic_id) else null,
                onChange = { topic = it.trim() }
            )
        }

        SettingsCard(title = discordLabel, icon = AppIcon.Chat, collapsible = true, initiallyExpanded = false,
            collapsedSummary = if (draft.notifyDiscord) discordLabel else "—") {
            SettingsSwitchRow(
                title = discordLabel,
                checked = draft.notifyDiscord,
                enabled = canEdit,
                onChange = { draft = draft.copy(notifyDiscord = it) }
            )
            LabeledField(
                label = webhookLabel,
                value = draft.discordWebhookUrl,
                placeholder = "https://discord.com/api/webhooks/…",
                enabled = canEdit,
                keyboardType = KeyboardType.Uri,
                secret = true,
                onChange = { draft = draft.copy(discordWebhookUrl = it) }
            )
            if (canEdit) SettingsStepper(
                label = retriesLabel,
                value = draft.maxRetries.coerceIn(2, 10),
                unit = "×",
                range = 2..10,
                onChange = { draft = draft.copy(maxRetries = it) }
            ) else SettingsInfoRow(retriesLabel, draft.maxRetries.toString())
            Text(channelsHint, fontSize = DsFont.Small, color = theme.mutedColor)
        }

        SettingsCard(title = stringResource(R.string.ps_notif_filters_card), icon = AppIcon.Filter, collapsible = true, initiallyExpanded = false,
            collapsedSummary = percentages) {
            // Catalog entities first, then any entity/event this build
            // does not know yet — shown with its raw panel name instead
            // of being kept invisibly.
            val notifSections = PanelNotificationEnableSection.ENTITIES.map { (entity, events) ->
                entity to (events + (enableDraft.entities[entity]?.keys.orEmpty() - events.toSet()))
            } + enableDraft.entities.keys
                .filter { it !in PanelNotificationEnableSection.EVENTS }
                .map { entity -> entity to enableDraft.entities.getValue(entity).keys.toList() }
            for ((entity, events) in notifSections) {
                Text(
                    notifEntityLabel(entity), fontSize = DsFont.BodyLg,
                    fontWeight = FontWeight.SemiBold, color = theme.inkColor
                )
                for (event in events) {
                    SettingsSwitchRow(
                        title = notifEventLabel(event),
                        checked = enableDraft.isEnabled(entity, event),
                        enabled = canEdit,
                        onChange = { enableDraft = enableDraft.withEvent(entity, event, it) }
                    )
                }
                if (entity == "admin" && enableDraft.isEnabled("admin", "usage_limit_warning")) {
                    LabeledField(
                        label = stringResource(R.string.ps_notif_warning_percentages),
                        value = percentages,
                        placeholder = "50, 80, 95",
                        enabled = canEdit,
                        // Ascii, not Number: Number keyboards have no comma key.
                        keyboardType = KeyboardType.Ascii,
                        error = if (enableError == "settings_err_warning_percentages")
                            stringResource(R.string.settings_err_warning_percentages) else null,
                        onChange = { percentages = it }
                    )
                }
            }
        }

        // یک فوتر برای کانال‌ها و فیلترها؛ فقط بخشِ کثیف فرستاده می‌شود.
        DraftFooter(
            dirty = draftNow() != section ||
                chat != section.telegramChatId?.toString().orEmpty() ||
                topic != section.telegramTopicId?.toString().orEmpty() ||
                draftEnableNow() != enableSection ||
                percentages != enableSection.adminWarningPercentages.joinToString(", "),
            canEdit = canEdit,
            saving = saving,
            error = error ?: enableError,
            tab = "notifications",
            onSave = {
                val channelsDirty = draftNow() != section ||
                    chat != section.telegramChatId?.toString().orEmpty() ||
                    topic != section.telegramTopicId?.toString().orEmpty()
                val filtersDirty = draftEnableNow() != enableSection ||
                    percentages != enableSection.adminWarningPercentages.joinToString(", ")
                // Garbage must error, not parse to null and clear the saved id.
                // Blank stays the explicit way to clear.
                error = if (!channelsDirty) null else if (
                    (chat.isNotBlank() && chat.trim().toLongOrNull() == null) ||
                    (topic.isNotBlank() && topic.trim().toLongOrNull() == null)
                ) "settings_err_chat_topic_id" else draftNow().validate()
                // Invalid entries must error, not be silently dropped.
                enableError = if (filtersDirty && parseIntList(percentages, 1..100) == null)
                    "settings_err_warning_percentages" else null
                if (error == null && enableError == null) onSave(
                    if (channelsDirty) draftNow() else null,
                    if (filtersDirty) draftEnableNow() else null
                )
            },
            onRevert = {
                draft = section
                chat = section.telegramChatId?.toString() ?: ""
                topic = section.telegramTopicId?.toString() ?: ""
                error = null
                enableDraft = enableSection
                percentages = enableSection.adminWarningPercentages.joinToString(", ")
                enableError = null
            }
        )

    }
}

// ── تبِ رباتِ تلگرام ─────────────────────────────────────────────────────────

@Composable
internal fun TelegramBotSettingsTab(
    section: PanelTelegramBotSection,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelTelegramBotSection) -> Unit
) {
    val theme = LocalThemeState.current
    var draft by remember(section) { mutableStateOf(section) }
    var error by remember(section) { mutableStateOf<String?>(null) }
    val webhookMethod = draft.method != PanelTelegramBotSection.METHOD_LONG_POLLING
    LaunchedEffect(draft) { error = null }

    TabScaffold {
        SettingsCard(title = stringResource(R.string.ps_tgbot_card), icon = AppIcon.Send,
            collapsible = true, collapsedSummary = if (draft.enable) draft.method else "—") {
            SettingsSwitchRow(
                title = stringResource(R.string.ps_tgbot_enable),
                checked = draft.enable,
                enabled = canEdit,
                onChange = { draft = draft.copy(enable = it) }
            )
            LabeledField(
                label = stringResource(R.string.ps_tg_token),
                value = draft.token,
                placeholder = if (draft.tokenStored && !draft.tokenCleared) "********" else "123456789:AA…",
                enabled = canEdit,
                secret = true,
                onChange = { draft = draft.copy(token = it, tokenCleared = false) }
            )
            if (draft.tokenCleared) {
                Text(stringResource(R.string.ps_tg_token_removed_hint), fontSize = DsFont.Small, color = theme.accentTextColor)
            } else if (canEdit && draft.tokenStored && draft.token.isEmpty()) {
                SettingsRemoveButton(stringResource(R.string.ps_tg_token_remove)) {
                    draft = draft.copy(tokenCleared = true)
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.ps_tgbot_long_polling),
                subtitle = stringResource(R.string.ps_tgbot_long_polling_hint),
                checked = !webhookMethod,
                enabled = canEdit,
                onChange = {
                    draft = draft.copy(
                        method = if (it) PanelTelegramBotSection.METHOD_LONG_POLLING
                        else PanelTelegramBotSection.METHOD_WEBHOOK
                    )
                }
            )
            if (webhookMethod) {
                LabeledField(
                    label = stringResource(R.string.ps_tgbot_webhook_url),
                    value = draft.webhookUrl,
                    placeholder = "https://…",
                    enabled = canEdit,
                    keyboardType = KeyboardType.Uri,
                    onChange = { draft = draft.copy(webhookUrl = it) }
                )
                LabeledField(
                    label = stringResource(R.string.ps_tgbot_webhook_secret),
                    value = draft.webhookSecret,
                    placeholder = if (draft.secretStored && !draft.secretCleared) "********" else "",
                    enabled = canEdit,
                    secret = true,
                    onChange = { draft = draft.copy(webhookSecret = it, secretCleared = false) }
                )
                if (draft.secretCleared) {
                    Text(stringResource(R.string.ps_tg_token_removed_hint), fontSize = DsFont.Small, color = theme.accentTextColor)
                } else if (canEdit && draft.secretStored && draft.webhookSecret.isEmpty()) {
                    SettingsRemoveButton(stringResource(R.string.ps_secret_remove)) {
                        draft = draft.copy(secretCleared = true)
                    }
                }
            }
            LabeledField(
                label = stringResource(R.string.ps_proxy_url),
                value = draft.proxyUrl,
                placeholder = "socks5://…",
                enabled = canEdit,
                keyboardType = KeyboardType.Uri,
                onChange = { draft = draft.copy(proxyUrl = it) }
            )
        }

        SettingsCard(title = stringResource(R.string.ps_tgbot_miniapp_card), icon = AppIcon.Device,
            collapsible = true, initiallyExpanded = false,
            collapsedSummary = if (draft.miniAppLogin) draft.miniAppWebUrl else "—") {
            SettingsSwitchRow(
                title = stringResource(R.string.ps_tgbot_miniapp_login),
                checked = draft.miniAppLogin,
                enabled = canEdit,
                onChange = { draft = draft.copy(miniAppLogin = it) }
            )
            LabeledField(
                label = stringResource(R.string.ps_tgbot_miniapp_url),
                value = draft.miniAppWebUrl,
                placeholder = "https://…",
                enabled = canEdit,
                keyboardType = KeyboardType.Uri,
                onChange = { draft = draft.copy(miniAppWebUrl = it) }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.ps_tgbot_admins_only),
                checked = draft.forAdminsOnly,
                enabled = canEdit,
                onChange = { draft = draft.copy(forAdminsOnly = it) }
            )
        }

        DraftFooter(
            dirty = draft != section,
            canEdit = canEdit,
            saving = saving,
            error = error,
            tab = "telegram",
            onSave = {
                val problem = draft.validate()
                error = problem
                if (problem == null) onSave(draft)
            },
            onRevert = { draft = section; error = null }
        )
    }
}

// ── تبِ وبهوکِ سیستمی ────────────────────────────────────────────────────────

/**
 * Strict comma-separated int list: blank text is an empty list; any entry that
 * is blank, non-numeric or outside [range] makes the whole input invalid
 * (null) so the caller can surface an error instead of silently dropping it.
 */
private fun parseIntList(text: String, range: IntRange): List<Int>? {
    if (text.isBlank()) return emptyList()
    val values = text.split(',').map { it.trim().toIntOrNull() ?: return null }
    if (values.any { it !in range }) return null
    return values.distinct().sorted()
}

@Composable
internal fun WebhookSettingsTab(
    section: PanelWebhookSection,
    canEdit: Boolean,
    saving: Boolean,
    onSave: (PanelWebhookSection) -> Unit
) {
    val theme = LocalThemeState.current
    var draft by remember(section) { mutableStateOf(section) }
    var days by remember(section) { mutableStateOf(section.daysLeft.joinToString(", ")) }
    var percents by remember(section) { mutableStateOf(section.usagePercent.joinToString(", ")) }
    var timeout by remember(section) { mutableStateOf(section.timeoutSeconds.toString()) }
    var recurrent by remember(section) { mutableStateOf(section.recurrentSeconds.toString()) }
    var error by remember(section) { mutableStateOf<String?>(null) }

    fun draftNow(): PanelWebhookSection = draft.copy(
        // Strict parse; null falls back to the saved list for dirty-checking
        // only — saving is blocked by the footer validation below.
        daysLeft = parseIntList(days, 0..3650) ?: section.daysLeft,
        usagePercent = parseIntList(percents, 1..100) ?: section.usagePercent,
        timeoutSeconds = timeout.trim().toIntOrNull() ?: 0,
        recurrentSeconds = recurrent.trim().toIntOrNull() ?: 0
    )

    LaunchedEffect(draft, days, percents, timeout, recurrent) { error = null }
    TabScaffold {
        SettingsCard(title = stringResource(R.string.ps_webhook_card), icon = AppIcon.Webhook,
            collapsible = true, collapsedSummary = "${draft.entries.size}") {
            SettingsSwitchRow(
                title = stringResource(R.string.ps_webhook_enable),
                checked = draft.enable,
                // خودِ سوییچِ فعال‌سازی همیشه در دسترس است؛ فقط فیلدهای زیرِ آن
                // با خاموش بودنِ وب‌هوک قفل می‌شوند — وگرنه روشن‌کردنِ دوباره
                // ناممکن می‌شد.
                enabled = canEdit,
                onChange = { draft = draft.copy(enable = it) }
            )
            draft.entries.forEachIndexed { index, entry ->
                Text(
                    stringResource(R.string.ps_webhook_entry, index + 1),
                    fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                )
                LabeledField(
                    label = stringResource(R.string.ps_webhook_entry_url),
                    value = entry.url,
                    placeholder = "https://…",
                    enabled = canEdit && draft.enable,
                    keyboardType = KeyboardType.Uri,
                    onChange = { value ->
                        draft = draft.copy(entries = draft.entries.mapIndexed { i, e ->
                            if (i == index) e.copy(url = value) else e
                        })
                    }
                )
                LabeledField(
                    label = stringResource(R.string.ps_webhook_entry_secret),
                    value = entry.secret,
                    placeholder = if (entry.secretStored) "********" else "",
                    enabled = canEdit && draft.enable,
                    secret = true,
                    onChange = { value ->
                        draft = draft.copy(entries = draft.entries.mapIndexed { i, e ->
                            if (i == index) e.copy(secret = value) else e
                        })
                    }
                )
                if (canEdit && draft.enable) {
                    SettingsRemoveButton(stringResource(R.string.ps_webhook_entry_remove)) {
                        draft = draft.copy(entries = draft.entries.filterIndexed { i, _ -> i != index })
                    }
                }
            }
            if (canEdit && draft.enable) {
                SettingsAddButton(stringResource(R.string.ps_webhook_entry_add)) {
                    draft = draft.copy(entries = draft.entries + PanelWebhookEntry())
                }
            }
            LabeledField(
                label = stringResource(R.string.ps_webhook_days_left),
                value = days,
                placeholder = "1, 3, 7",
                enabled = canEdit && draft.enable,
                // Ascii, not Number: Number keyboards have no comma key.
                keyboardType = KeyboardType.Ascii,
                error = if (error == "settings_err_webhook_days")
                    stringResource(R.string.settings_err_webhook_days) else null,
                onChange = { days = it }
            )
            LabeledField(
                label = stringResource(R.string.ps_webhook_usage_percent),
                value = percents,
                placeholder = "80, 95",
                enabled = canEdit && draft.enable,
                keyboardType = KeyboardType.Ascii,
                error = if (error == "settings_err_webhook_percent")
                    stringResource(R.string.settings_err_webhook_percent) else null,
                onChange = { percents = it }
            )
            LabeledField(
                label = stringResource(R.string.ps_webhook_timeout),
                value = timeout,
                enabled = canEdit && draft.enable,
                keyboardType = KeyboardType.Number,
                error = if (error == "settings_err_webhook_timing_digits" && timeout.isNotBlank() &&
                    !timeout.all(Char::isDigit))
                    stringResource(R.string.settings_err_webhook_timing_digits) else null,
                onChange = { timeout = it.trim() }
            )
            LabeledField(
                label = stringResource(R.string.ps_webhook_recurrent),
                value = recurrent,
                enabled = canEdit && draft.enable,
                keyboardType = KeyboardType.Number,
                error = if (error == "settings_err_webhook_timing_digits" && recurrent.isNotBlank() &&
                    !recurrent.all(Char::isDigit))
                    stringResource(R.string.settings_err_webhook_timing_digits) else null,
                onChange = { recurrent = it.trim() }
            )
            LabeledField(
                label = stringResource(R.string.ps_proxy_url),
                value = draft.proxyUrl,
                placeholder = "socks5://…",
                enabled = canEdit && draft.enable,
                keyboardType = KeyboardType.Uri,
                onChange = { draft = draft.copy(proxyUrl = it) }
            )
        }

        DraftFooter(
            dirty = draftNow() != section ||
                days != section.daysLeft.joinToString(", ") ||
                percents != section.usagePercent.joinToString(", ") ||
                timeout != section.timeoutSeconds.toString() ||
                recurrent != section.recurrentSeconds.toString(),
            canEdit = canEdit,
            saving = saving,
            error = error,
            tab = "webhook",
            onSave = {
                val candidate = draftNow()
                // Invalid entries must error, not be silently dropped,
                // filtered or truncated into different values.
                val problem = when {
                    parseIntList(days, 0..3650) == null -> "settings_err_webhook_days"
                    parseIntList(percents, 1..100) == null -> "settings_err_webhook_percent"
                    (timeout.isNotBlank() && (timeout.length > 5 || !timeout.all(Char::isDigit))) ||
                        (recurrent.isNotBlank() && (recurrent.length > 6 || !recurrent.all(Char::isDigit))) ->
                        "settings_err_webhook_timing_digits"
                    else -> candidate.validate()
                }
                error = problem
                if (problem == null) onSave(candidate)
            },
            onRevert = {
                draft = section
                days = section.daysLeft.joinToString(", ")
                percents = section.usagePercent.joinToString(", ")
                timeout = section.timeoutSeconds.toString()
                recurrent = section.recurrentSeconds.toString()
                error = null
            }
        )
    }
}

@Composable
private fun notifEntityLabel(entity: String): String = when (entity) {
        "admin" -> stringResource(R.string.ps_entity_admin)
        "admin_role" -> stringResource(R.string.ps_entity_admin_role)
        "core" -> stringResource(R.string.ps_entity_core)
        "group" -> stringResource(R.string.ps_entity_group)
        "host" -> stringResource(R.string.ps_entity_host)
        "node" -> stringResource(R.string.ps_entity_node)
        "user" -> stringResource(R.string.ps_entity_user)
        "user_template" -> stringResource(R.string.ps_entity_user_template)
        else -> entity
    }

@Composable
private fun notifEventLabel(event: String): String = when (event) {
        "create" -> stringResource(R.string.ps_event_create)
        "modify" -> stringResource(R.string.ps_event_modify)
        "delete" -> stringResource(R.string.ps_event_delete)
        "reset_usage" -> stringResource(R.string.ps_event_reset_usage)
        "login" -> stringResource(R.string.ps_event_login)
        "usage_limit_warning" -> stringResource(R.string.ps_event_usage_warning)
        "modify_hosts" -> stringResource(R.string.ps_event_modify_hosts)
        "connect" -> stringResource(R.string.ps_event_connect)
        "recovered" -> stringResource(R.string.ps_event_recovered)
        "error" -> stringResource(R.string.ps_event_error)
        "limited" -> stringResource(R.string.ps_event_limited)
        "status_change" -> stringResource(R.string.ps_event_status_change)
        "reset_data_usage" -> stringResource(R.string.ps_event_reset_data_usage)
        "data_reset_by_next" -> stringResource(R.string.ps_event_data_reset_next)
        "subscription_revoked" -> stringResource(R.string.ps_event_sub_revoked)
        else -> event
    }

// ── اجزای مشترک ──────────────────────────────────────────────────────────────

/** ستونِ اسکرول‌شو با فاصلهٔ استاندارد؛ هر تب فقط محتوایش را می‌دهد. */
@Composable
private fun TabScaffold(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.SectionGap)
    ) {
        content()
        Box(Modifier.heightIn(min = DsSpacing.Xl))
    }
}

/** برچسب + فیلدِ متنی؛ در حالتِ فقط‌خواندنی همان مقدار به‌صورت ردیفِ اطلاعات.
 *  [secret] پیش‌فرض ماسک‌شده است و دکمهٔ نمایش/پنهان دارد (الگوی فرمِ نود)؛
 *  در حالتِ فقط‌خواندنی هم مقدارِ راز ماسک دیده می‌شود، نه متنِ خام.
 *  [error] برچسب را قرمز و متنِ خطا را زیرِ همان فیلد نشان می‌دهد. */
@Composable
private fun LabeledField(
    label: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    error: String? = null
) {
    val theme = LocalThemeState.current
    if (!enabled) {
        SettingsInfoRow(
            label = label,
            value = when {
                value.isBlank() -> "—"
                secret -> "••••••••"
                else -> value
            }
        )
        return
    }
    var revealed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        InfraFieldLabel(label, color = if (error != null) theme.dangerTextColor else null)
        CompactGlassField(
            value = value,
            onValueChange = onChange,
            placeholder = placeholder,
            keyboardType = if (secret && !revealed) KeyboardType.Password else keyboardType
        )
        if (secret) {
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f))
                PGTextButton(
                    stringResource(if (revealed) R.string.common_hide else R.string.common_show),
                    onClick = { revealed = !revealed }
                )
            }
        }
        AnimatedInfraFieldError(error)
    }
}

/** دکمهٔ «افزودن» دورخط‌دار با آیکون + — جای متنِ کلیک‌خورِ بی‌قاب (~۲۰dp). */
@Composable
private fun SettingsAddButton(text: String, onClick: () -> Unit) {
    PGSecondaryButton(
        text = text,
        icon = AppIcon.Add,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    )
}

/** دکمهٔ متنیِ خطر برای «حذف/برداشتن» با کادرِ لمسیِ واقعی (۴۸dp). */
@Composable
private fun SettingsRemoveButton(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        PGTextButton(text = text, onClick = onClick, danger = true)
    }
}

/** یک ردیفِ متغیرِ سفارشی: کلید + مقدار + حذف. */
@Composable
private fun VariableRow(
    variable: PanelCustomVariable,
    keyLabel: String,
    valueLabel: String,
    deleteLabel: String,
    onChange: (PanelCustomVariable) -> Unit,
    onDelete: () -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        CompactGlassField(
            value = variable.key,
            onValueChange = { onChange(variable.copy(key = it)) },
            placeholder = keyLabel,
            keyboardType = KeyboardType.Ascii,
            modifier = Modifier.weight(1f)
        )
        CompactGlassField(
            value = variable.value,
            onValueChange = { onChange(variable.copy(value = it)) },
            placeholder = valueLabel,
            keyboardType = KeyboardType.Text,
            modifier = Modifier.weight(1.3f)
        )
        InfraIconButton(
            icon = AppIcon.Delete,
            description = deleteLabel,
            tint = theme.dangerTextColor,
            onClick = onDelete
        )
    }
}

/** چیپِ روشن/خاموشِ یک فرمتِ اشتراک (چندانتخابی، نه تک‌انتخابی)؛ در حالتِ فقط‌خواندنی کم‌نور و بی‌کلیک. */
@Composable
private fun FormatToggleRow(
    name: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    val theme = LocalThemeState.current
    val stateText = stringResource(if (checked) R.string.a11y_switch_on else R.string.a11y_switch_off)
    Row(
        Modifier.fillMaxWidth().heightIn(min = DsComponent.MinTouchTarget)
            .alpha(if (enabled) 1f else DsGlass.DisabledAlpha)
            .clip(DsRadius.Sm)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) { onChange(it) }
            .background(dsAnimateColor(if (checked) theme.accentPrimary.copy(DsGlass.CoinFillAlpha) else theme.searchBgColor, "panelCoinBackground"))
            .border(
                BorderStroke(
                    DsBorder.Hairline,
                    dsAnimateColor(if (checked) theme.accentPrimary.copy(DsGlass.CoinEdgeAlpha) else theme.borderColor, "panelCoinBorder")
                ),
                DsRadius.Sm
            )
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md)
            .semantics { if (enabled) stateDescription = stateText },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Text(
            name,
            Modifier.weight(1f),
            fontSize = DsFont.Caption,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            color = dsAnimateColor(if (checked) theme.accentTextColor else theme.mutedColor, "panelCoinContent")
        )
        if (checked) RoundedAppIcon(
            AppIcon.Check,
            tint = theme.accentIconColor,
            size = DsComponent.IconXs
        )
    }
}

/** نامِ نمایشیِ یک فرمتِ `SubFormatEnable` (نام‌های فنی، بدونِ ترجمه). */
/** ویرایشگرِ سادهٔ کلید/مقدار — هدرهای پاسخِ اشتراک و هر قانون. */
@Composable
private fun KeyValueEditor(
    entries: List<PanelKeyValue>,
    canEdit: Boolean,
    onChange: (List<PanelKeyValue>) -> Unit
) {
    val theme = LocalThemeState.current
    entries.forEachIndexed { index, entry ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                LabeledField(
                    label = stringResource(R.string.ps_kv_key),
                    value = entry.key,
                    placeholder = "X-Header",
                    enabled = canEdit,
                    onChange = { value ->
                        onChange(entries.mapIndexed { i, item ->
                            if (i == index) item.copy(key = value) else item
                        })
                    }
                )
            }
            Box(Modifier.weight(1f)) {
                LabeledField(
                    label = stringResource(R.string.ps_kv_value),
                    value = entry.value,
                    enabled = canEdit,
                    onChange = { value ->
                        onChange(entries.mapIndexed { i, item ->
                            if (i == index) item.copy(value = value, rawJson = null) else item
                        })
                    }
                )
            }
            if (canEdit) InfraIconButton(
                icon = AppIcon.Delete,
                description = stringResource(R.string.ps_kv_remove),
                tint = theme.dangerTextColor,
                onClick = { onChange(entries.filterIndexed { i, _ -> i != index }) }
            )
        }
    }
    if (canEdit) SettingsAddButton(stringResource(R.string.ps_kv_add)) {
        onChange(entries + PanelKeyValue())
    }
}

private fun formatLabel(key: String): String = when (key) {
    "links" -> "links"
    "links_base64" -> "links (base64)"
    "xray" -> "xray"
    "wireguard" -> "wireguard"
    "sing_box" -> "sing-box"
    "clash" -> "clash"
    "clash_meta" -> "clash-meta"
    "outline" -> "outline"
    else -> key
}

/**
 * پابرگِ «ذخیره/بازگردانی» + پیامِ اعتبارسنجی.
 *
 * دکمه‌ها فقط وقتی فعال‌اند که چیزی عوض شده باشد؛ این‌طور یک PUTِ بی‌مورد که
 * سرویس‌های پنل را ری‌استارت می‌کند (`reset_services`) فرستاده نمی‌شود.
 */
@Composable
private fun DraftFooter(
    dirty: Boolean,
    canEdit: Boolean,
    saving: Boolean,
    error: String?,
    tab: String? = null,
    // `error` کدِ خطاست (نه متن) تا نگاشت به رشته فقط در فازِ ترکیب انجام شود؛
    // `stringResource` را نمی‌شود داخلِ لامبدای onSave صدا زد.
    onSave: () -> Unit,
    onRevert: () -> Unit
) {
    // Callers pass canEdit=false while saving; keep the footer (with its
    // loading save button) instead of vanishing / flashing read-only.
    val editable = canEdit || saving
    TrackSettingsDraft(dirty && editable, tab)
    val theme = LocalThemeState.current
    val saveLabel = stringResource(R.string.ps_save)
    val revertLabel = stringResource(R.string.ps_revert)
    val readOnly = stringResource(R.string.ps_readonly)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        if (!editable) Text(readOnly, fontSize = DsFont.Small, color = theme.mutedColor)
        AnimatedInfraBanner(text = error?.let { settingsErrorText(it) }, success = false)
        if (editable) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PGTextButton(
                text = revertLabel,
                onClick = onRevert,
                enabled = dirty && !saving,
                modifier = Modifier.weight(0.35f)
            )
            PGPrimaryButton(
                text = saveLabel,
                onClick = onSave,
                enabled = dirty && !saving,
                loading = saving,
                modifier = Modifier.weight(0.65f)
            )
        }
    }
}

/** کدِ خطای مدل → متنِ کاربر. */
@Composable
private fun settingsErrorText(code: String): String = when (code) {
    PanelSettingsErrors.VAR_KEY -> stringResource(R.string.settings_err_var_key)
    PanelSettingsErrors.VAR_DUP -> stringResource(R.string.settings_err_var_dup)
    PanelSettingsErrors.VAR_BUILTIN -> stringResource(R.string.settings_err_var_builtin)
    PanelSettingsErrors.TELEGRAM_TOKEN -> stringResource(R.string.settings_err_telegram_token)
    PanelSettingsErrors.TELEGRAM_NEEDS_TOKEN -> stringResource(R.string.settings_err_telegram_token_required)
    PanelSettingsErrors.TELEGRAM_NEEDS_CHAT -> stringResource(R.string.settings_err_telegram_chat_required)
    PanelSettingsErrors.DISCORD_NEEDS_URL -> stringResource(R.string.settings_err_discord_required)
    PanelSettingsErrors.ANNOUNCE_TOO_LONG -> stringResource(R.string.settings_err_announce_long)
    PanelSettingsErrors.URL_INVALID -> stringResource(R.string.settings_err_url)
    PanelSettingsErrors.LIMITS_ORDER -> stringResource(R.string.settings_err_limits)
    PanelSettingsErrors.RETRIES_RANGE -> stringResource(R.string.settings_err_retries)
    PanelSettingsErrors.TELEGRAM_BOT_NEEDS_TOKEN -> stringResource(R.string.settings_err_telegram_bot_token_required)
    PanelSettingsErrors.TELEGRAM_BOT_NEEDS_WEBHOOK -> stringResource(R.string.settings_err_telegram_bot_webhook_required)
    PanelSettingsErrors.WEBHOOK_NEEDS_ENTRY -> stringResource(R.string.settings_err_webhook_entry_required)
    PanelSettingsErrors.WEBHOOK_NEEDS_URL -> stringResource(R.string.settings_err_webhook_url_required)
    PanelSettingsErrors.WEBHOOK_TIMING -> stringResource(R.string.settings_err_webhook_timing)
    PanelSettingsErrors.SUB_RULE_PATTERN -> stringResource(R.string.settings_err_sub_rule_pattern)
    PanelSettingsErrors.HEADER_EMPTY -> stringResource(R.string.settings_err_header_empty)
    PanelSettingsErrors.HEADER_DUP -> stringResource(R.string.settings_err_header_dup)
    PanelSettingsErrors.SUB_APP_NAME -> stringResource(R.string.settings_err_sub_app_name)
    PanelSettingsErrors.SUB_APP_IMPORT_URL -> stringResource(R.string.settings_err_sub_app_import_url)
    "settings_err_integer" -> stringResource(R.string.settings_err_integer)
    "settings_err_hwid_limit" -> stringResource(R.string.settings_err_hwid_limit)
    "settings_err_chat_topic_id" -> stringResource(R.string.settings_err_chat_topic_id)
    "settings_err_warning_percentages" -> stringResource(R.string.settings_err_warning_percentages)
    "settings_err_webhook_days" -> stringResource(R.string.settings_err_webhook_days)
    "settings_err_webhook_percent" -> stringResource(R.string.settings_err_webhook_percent)
    "settings_err_webhook_timing_digits" -> stringResource(R.string.settings_err_webhook_timing_digits)
    else -> code
}
