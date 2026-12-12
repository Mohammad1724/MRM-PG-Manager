package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.HostCustomVariable
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGChoiceDialogFrame
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.theme.LocalThemeState

internal data class HostCustomVariablesAccess(
    val state: HostOptions<HostCustomVariable>?,
    val load: () -> Unit
)

internal val LocalHostCustomVariables = staticCompositionLocalOf<HostCustomVariablesAccess?> { null }

/** Short explanations stay inline; variable guides use a bounded, dismissible dialog. */
@Composable
internal fun HostEditorLabel(
    label: String,
    tag: String,
    help: String? = null,
    variables: Boolean = false,
    customVariables: Boolean = false,
    color: Color? = null
) {
    val theme = LocalThemeState.current
    val customAccess = LocalHostCustomVariables.current
    val hasCustom = customVariables && customAccess != null
    if (help == null && !variables && !hasCustom) {
        Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = color ?: theme.inkColor)
        return
    }
    var expanded by rememberSaveable(tag) { mutableStateOf(false) }
    var customExpanded by rememberSaveable(tag) { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.host_editor_expanded else R.string.host_editor_collapsed)
    val customState = stringResource(if (customExpanded) R.string.host_editor_expanded else R.string.host_editor_collapsed)
    val description = stringResource(R.string.host_editor_help_for, label)
    val customDescription = stringResource(R.string.host_editor_custom_variables_for, label)
    LaunchedEffect(customExpanded, customAccess?.state) {
        if (customExpanded && customAccess != null && customAccess.state == null) customAccess.load()
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f, fill = false), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = color ?: theme.inkColor)
            if (help != null || variables) {
                Box(
                    Modifier.size(48.dp).testTag("${tag}_help")
                        .clickable(role = Role.Button) { expanded = !expanded; if (expanded) customExpanded = false }
                        .semantics { contentDescription = description; stateDescription = state },
                    contentAlignment = Alignment.Center
                ) {
                    // کاشیِ بصریِ ۲۸dpی هم‌زبان با دکمهٔ متغیرها — قبلاً آیکونِ لخت و
                    // متنِ «{}» کنار هم شلوغ و ناهماهنگ دیده می‌شدند (بازبینیِ کاربر).
                    Box(
                        Modifier.size(28.dp).background(theme.searchBgColor, DsRadius.Sm)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm),
                        contentAlignment = Alignment.Center
                    ) {
                        RoundedAppIcon(AppIcon.Info, tint = theme.mutedColor, size = 15.dp)
                    }
                }
            }
            if (hasCustom) {
                Box(
                    Modifier.size(48.dp).testTag("${tag}_custom_variables")
                        .clickable(role = Role.Button) { customExpanded = !customExpanded; if (customExpanded) expanded = false }
                        .semantics { contentDescription = customDescription; stateDescription = customState },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(28.dp).background(theme.searchBgColor, DsRadius.Sm)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("{}", style = TextStyle(fontSize = DsFont.Body, textDirection = TextDirection.Ltr), color = theme.mutedColor)
                    }
                }
            }
        }
        if (expanded && variables) {
            HostBuiltInVariablesDialog(label, tag, help, onDismiss = { expanded = false })
        }
        // Retain which panel is leaving: after close both flags are
        // false, and the exit fade must keep showing the panel that
        // was open, not switch to the other one mid-fade.
        val showHelpPanel = expanded && !variables
        val showCustomPanel = customExpanded && hasCustom
        var retainedHelpPanel by remember(tag) { mutableStateOf(true) }
        SideEffect { if (showHelpPanel || showCustomPanel) retainedHelpPanel = showHelpPanel }
        val panelIsHelp = when {
            showHelpPanel -> true
            showCustomPanel -> false
            else -> retainedHelpPanel
        }
        DsAccordionContent(expanded = showHelpPanel || showCustomPanel) {
            Column(
                Modifier.fillMaxWidth().background(theme.searchBgColor, DsRadius.Md)
                    .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md)
                    .padding(12.dp).testTag(if (panelIsHelp) "${tag}_help_content" else "${tag}_custom_content"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (panelIsHelp && help != null) {
                    Text(help, fontSize = DsFont.BodyLg, lineHeight = 20.sp, color = theme.inkColor)
                } else if (customAccess != null) {
                    HostCustomVariablesContent(tag, customAccess)
                }
            }
        }
    }
}

@Composable
private fun HostCustomVariablesContent(tag: String, access: HostCustomVariablesAccess) {
    val theme = LocalThemeState.current
    val clipboard = LocalClipboardManager.current
    var copied by rememberSaveable(tag) { mutableStateOf<String?>(null) }
    Text(stringResource(R.string.host_editor_custom_variables_title), fontWeight = FontWeight.SemiBold, fontSize = DsFont.BodyLg, color = theme.inkColor)
    when (val state = access.state) {
        null, HostOptions.Loading -> Text(stringResource(R.string.host_editor_loading_options), fontSize = DsFont.Body, color = theme.inkColor)
        is HostOptions.Failed -> {
            Text(stringResource(R.string.host_editor_custom_variables_failed, state.message), fontSize = DsFont.Body, color = theme.inkColor)
            PGSecondaryButton(stringResource(R.string.retry), onClick = access.load, modifier = Modifier.testTag("${tag}_custom_retry"))
        }
        is HostOptions.Ready -> {
            if (state.values.isEmpty()) Text(stringResource(R.string.host_editor_custom_variables_empty), fontSize = DsFont.Body, color = theme.inkColor)
            val emptyValue = stringResource(R.string.host_editor_custom_empty_value)
            state.values.forEach { variable ->
                val token = "{${variable.key}}"
                val value = variable.value.ifEmpty { emptyValue }
                val description = stringResource(R.string.host_editor_copy_variable, token, value)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { clipboard.setText(AnnotatedString(token)); copied = token }
                        .semantics { contentDescription = description }.testTag("${tag}_custom_${variable.key}")
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(token, style = TextStyle(fontSize = DsFont.Body, textDirection = TextDirection.Ltr), fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    Text(value, Modifier.weight(1f), fontSize = DsFont.Body, lineHeight = 18.sp, color = theme.inkColor)
                }
            }
        }
    }
    copied?.let {
        Text(stringResource(R.string.host_editor_variable_copied, it),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("${tag}_custom_copied"),
            fontSize = DsFont.Body, color = theme.inkColor)
    }
}

@Composable
private fun HostBuiltInVariablesDialog(label: String, tag: String, help: String?, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    val clipboard = LocalClipboardManager.current
    var query by rememberSaveable(tag) { mutableStateOf("") }
    var copied by rememberSaveable(tag) { mutableStateOf<String?>(null) }
    val variables = listOf(
        HostVariableOption("USERNAME", stringResource(R.string.host_variable_username)),
        HostVariableOption("DATA_USAGE", stringResource(R.string.host_variable_data_usage)),
        HostVariableOption("USAGE_PERCENTAGE", stringResource(R.string.host_variable_usage_percentage)),
        HostVariableOption("DATA_LEFT", stringResource(R.string.host_variable_data_left)),
        HostVariableOption("DATA_LIMIT", stringResource(R.string.host_variable_data_limit)),
        HostVariableOption("DAYS_LEFT", stringResource(R.string.host_variable_days_left)),
        HostVariableOption("EXPIRE_DATE", stringResource(R.string.host_variable_expire_date)),
        HostVariableOption("JALALI_EXPIRE_DATE", stringResource(R.string.host_variable_jalali_expire_date)),
        HostVariableOption("TIME_LEFT", stringResource(R.string.host_variable_time_left)),
        HostVariableOption("STATUS_EMOJI", stringResource(R.string.host_variable_status_emoji)),
        HostVariableOption("PROTOCOL", stringResource(R.string.host_variable_protocol)),
        HostVariableOption("TRANSPORT", stringResource(R.string.host_variable_transport)),
        HostVariableOption("ADMIN_USERNAME", stringResource(R.string.host_variable_admin_username))
    )
    val filtered = filterHostVariables(variables, query)
    PGChoiceDialogFrame(
        title = stringResource(R.string.host_editor_variables_title, label),
        searchLabel = stringResource(R.string.host_editor_variables_search),
        query = query,
        onQueryChange = { query = it },
        onDismiss = onDismiss,
        tag = "${tag}_help_content",
        headerAction = {
            HostEditorSmallIconButton(
                icon = AppIcon.Close, label = stringResource(R.string.cd_close), enabled = true,
                tag = "${tag}_variables_close", onClick = onDismiss
            )
        }
    ) {
        if (help != null) Text(help, fontSize = DsFont.Body, lineHeight = 18.sp, color = theme.inkColor)
        Text(
            stringResource(R.string.host_editor_variables_compact_hint),
            fontSize = DsFont.Body, lineHeight = 16.sp, color = theme.inkColor
        )
        DsStateCrossfade(
            state = filtered.isEmpty(),
            modifier = Modifier.weight(1f, fill = false),
            label = "hostVariablesEmpty"
        ) { empty ->
        if (empty) {
            Text(
                stringResource(R.string.no_results),
                fontSize = DsFont.BodyLg, color = theme.inkColor,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val twoColumns = useTwoHostVariableColumns(maxWidth.value, LocalDensity.current.fontScale)
                val columns = hostVariableColumns(filtered, twoColumns)
                Row(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("${tag}_variables_list"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    columns.forEach { column ->
                        Column(Modifier.weight(1f)) {
                            column.forEach { variable ->
                                val description = stringResource(
                                    R.string.host_editor_copy_variable, variable.token, variable.description
                                )
                                Column(
                                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .clickable(role = Role.Button) {
                                            clipboard.setText(AnnotatedString(variable.token))
                                            copied = variable.token
                                        }
                                        .semantics { contentDescription = description }
                                        .testTag("${tag}_variable_${variable.key}")
                                        .padding(horizontal = 2.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        variable.token,
                                        style = TextStyle(fontSize = DsFont.Body, lineHeight = 16.sp, textDirection = TextDirection.Ltr),
                                        fontWeight = FontWeight.SemiBold, color = theme.inkColor
                                    )
                                    Text(variable.description, fontSize = DsFont.Body, lineHeight = 16.sp, color = theme.inkColor)
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        copied?.let {
            Text(stringResource(R.string.host_editor_variable_copied, it),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("${tag}_variable_copied"),
                fontSize = DsFont.Body, color = theme.inkColor)
        }
    }
}
