package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.NodeDraft
import com.mrm.pgmanager.data.api.NodeDraftError
import com.mrm.pgmanager.data.api.NodeProxyEdit
import com.mrm.pgmanager.data.api.NodeStatusEdit
import com.mrm.pgmanager.data.api.validationError
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGCloseButton
import com.mrm.pgmanager.ui.components.PGFilterChip
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.SecureContent
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.ui.theme.LiquidGlassTheme
import com.mrm.pgmanager.ui.theme.LocalThemeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NodeEditorDialog(
    editor: ActiveNodeEditor,
    onDraftChange: (NodeDraft) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    coreOptions: List<Pair<String, String>> = emptyList(),
    onCheckStatus: (() -> Unit)? = null,
    statusCheckBusy: Boolean = false,
    statusCheckResult: String? = null
) {
    val theme = LocalThemeState.current
    val title = stringResource(if (editor.nodeId == null) R.string.node_create_title else R.string.node_edit_title)
    val draft = editor.draft
    val dirty = draft != null && draft != (editor.initial?.let(NodeDraft::from) ?: NodeDraft())
    var discard by rememberSaveable(editor.requestId) { mutableStateOf(false) }
    var attempted by rememberSaveable(editor.requestId) { mutableStateOf(false) }
    var picker by rememberSaveable(editor.requestId) { mutableStateOf<String?>(null) }
    val currentDirty by rememberUpdatedState(dirty)
    val currentSaving by rememberUpdatedState(editor.saving)
    val currentDismiss by rememberUpdatedState(onDismiss)

    fun requestDismiss() {
        if (currentSaving) return
        if (currentDirty) {
            discard = true
        } else currentDismiss()
    }

    val validation = if (attempted && draft != null) draft.validationError(editor.nodeId == null, editor.initial) else null
    // خطای اعتبارسنجی زیرِ خودِ فیلد می‌نشیند و بخشش خودکار باز می‌شود؛ خلاصهٔ
    // فوتر هم هست تا اگر فیلد بیرون از دید بود، دلیلِ ذخیره‌نشدن گم نشود.
    val validationSummary = validation?.let {
        stringResource(R.string.node_invalid_field_fmt, stringResource(nodeErrorLabelRes(it)))
    }
    val displayedError = editor.error ?: validationSummary

    com.mrm.pgmanager.ui.components.AppEditorPage(onBack = ::requestDismiss, key = "node-editor") {
        SecureContent {
            LiquidGlassTheme(themeState = theme, drawBackground = false) {
                BoxWithConstraints(
                    Modifier.fillMaxSize().background(theme.dialogBgColor)
                        .paneTitle(title).testTag("node_editor_window")
                ) {
                    var footerHeightPx by remember { mutableIntStateOf(0) }
                    val footerHeight = with(LocalDensity.current) { footerHeightPx.toDp() }
                    Column(Modifier.fillMaxSize()) {
                        InfraEditorHeader(icon = AppIcon.Server, title = title, subtitle = stringResource(if (editor.nodeId == null) R.string.node_create_sub else R.string.node_edit_sub),
                            page = true, onClose = ::requestDismiss, closeEnabled = !editor.saving,
                            closeTag = "node_editor_close", modifier = Modifier.testTag("node_editor_header"))
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                .testTag("node_editor_scroll").padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Loading / retry / fields crossfade; the
                            // fields branch reads the live draft (never
                            // a snapshot) and renders nothing once it
                            // clears, so no stale form fades out.
                            val nodeEditorBodyState = when {
                                editor.loading -> 0
                                draft == null -> 1
                                else -> 2
                            }
                            val loadingDesc = stringResource(R.string.state_loading)
                            DsStateCrossfade(
                                state = nodeEditorBodyState,
                                label = "nodeEditorBody"
                            ) { bodyState ->
                            when (bodyState) {
                                0 -> Box(
                                    Modifier.fillMaxWidth().heightIn(min = 120.dp)
                                        .clearAndSetSemantics {
                                            contentDescription = loadingDesc
                                            liveRegion = LiveRegionMode.Polite
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    MrmBusyIndicator(color = theme.accentIconColor, size = 32.dp, strokeWidth = 2.dp)
                                }
                                1 -> PGSecondaryButton(stringResource(R.string.retry), onClick = onRetry)
                                else -> if (draft != null) NodeEditorFields(
                                    draft = draft, initial = editor.initial, enabled = !editor.saving && !editor.blocked,
                                    picker = picker, onPickerChange = { picker = it }, onDraftChange = onDraftChange,
                                    coreOptions = coreOptions, onCheckStatus = onCheckStatus,
                                    statusCheckBusy = statusCheckBusy, statusCheckResult = statusCheckResult,
                                    error = validation
                                )
                            }
                            }
                        }
                        Spacer(Modifier.height(footerHeight))
                    }
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(theme.dialogBgColor)
                            .onSizeChanged { footerHeightPx = it.height }.testTag("node_editor_footer")
                    ) {
                        displayedError?.let {
                            InfraEditorError(it, modifier = Modifier.testTag("node_editor_error"))
                        }
                        InfraEditorFooter(
                            cancelLabel = stringResource(R.string.cancel), saveLabel = stringResource(if (editor.nodeId == null) R.string.node_create_title else R.string.save_changes),
                            onCancel = ::requestDismiss, onSave = { attempted = true
                if (draft?.validationError(editor.nodeId == null, editor.initial) == null && draft != null) onSave() },
                            saveEnabled = draft != null && !editor.loading && !editor.blocked && (dirty || editor.nodeId == null), saving = editor.saving,
                            cancelTag = "node_editor_cancel", saveTag = "node_editor_save"
                        )
                    }
                }
            }
        }
    }
    if (discard) ConfirmActionDialog(
        title = stringResource(R.string.host_editor_discard_title),
        message = stringResource(R.string.node_discard_message),
        confirmLabel = stringResource(R.string.host_editor_discard), danger = true,
        onDismiss = { discard = false }, onConfirm = { discard = false; onDismiss() }
    )
}

/**
 * کارتِ بخشِ فرمِ نود — هم‌زبان با کارت‌های بخشِ شیتِ جزئیات و ویرایشگرِ اینباند:
 * سطحِ کارت با بوردرِ مویی، کاشیِ آیکونِ رنگی، و باز/بسته‌شدن با ضربه روی هدر.
 * وضعیتِ بازبودن با کلیدِ عنوان نگه داشته می‌شود تا چرخش/بازسازی آن را نریزد.
 */
@Composable
private fun NodeSection(
    icon: AppIcon,
    title: String,
    initiallyOpen: Boolean = true,
    hasError: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    var open by rememberSaveable("node_section_$title") { mutableStateOf(initiallyOpen) }
    // خطای اعتبارسنجیِ داخلِ بخش، بخش را خودش باز می‌کند (عینِ HostEditorSection)
    // تا فیلدِ خطادار پشتِ بخشِ بسته پنهان نماند.
    LaunchedEffect(hasError) { if (hasError) open = true }
    val expandLabel = stringResource(R.string.cd_expand)
    val collapseLabel = stringResource(R.string.cd_collapse)
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.cardBorderColor), DsRadius.Lg)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button) { open = !open }
                .semantics(mergeDescendants = true) {
                    contentDescription = "$title, " + if (open) collapseLabel else expandLabel
                }
                .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Box(
                Modifier.size(30.dp).clip(DsRadius.Sm)
                    .background(theme.accentPrimary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(icon, tint = theme.accentIconColor, size = 16.dp)
            }
            Text(title, fontSize = DsFont.Base, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
            Spacer(Modifier.weight(1f))
            RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 18.dp, modifier = Modifier.dsChevronRotation(open))
        }
        DsAccordionContent(expanded = open) {
        Column {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Lg)
                    .height(DsBorder.Hairline).background(theme.cardBorderColor)
            )
            Column(
                Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
        }
    }
}

/** برچسبِ فیلدِ هر خطای اعتبارسنجی — برای خلاصهٔ فوتر. */
private fun nodeErrorLabelRes(error: NodeDraftError): Int = when (error) {
    NodeDraftError.NAME -> R.string.node_name
    NodeDraftError.ADDRESS -> R.string.node_address
    NodeDraftError.PORT -> R.string.node_port
    NodeDraftError.API_PORT -> R.string.node_api_port
    NodeDraftError.COEFFICIENT -> R.string.node_coefficient
    NodeDraftError.CONNECTION -> R.string.node_connection
    NodeDraftError.CERTIFICATE -> R.string.node_certificate
    NodeDraftError.KEEP_ALIVE -> R.string.node_keep_alive
    NodeDraftError.CORE -> R.string.node_core_id
    NodeDraftError.API_KEY -> R.string.node_api_key
    NodeDraftError.DATA_LIMIT -> R.string.node_data_limit
    NodeDraftError.RESET_STRATEGY -> R.string.node_reset_strategy
    NodeDraftError.RESET_TIME -> R.string.node_reset_time
    NodeDraftError.DEFAULT_TIMEOUT -> R.string.node_default_timeout
    NodeDraftError.INTERNAL_TIMEOUT -> R.string.node_internal_timeout
    NodeDraftError.PROXY -> R.string.node_proxy
}

/** متنِ خطای زیرِ فیلد: همان قالبِ پیامِ کلیِ قبلی، با برچسبِ خودِ فیلد. */
@Composable
private fun nodeFieldErrorText(error: NodeDraftError?, target: NodeDraftError, labelRes: Int): String? =
    if (error == target) stringResource(R.string.node_invalid_field_fmt, stringResource(labelRes)) else null

@Composable
internal fun NodeEditorFields(
    draft: NodeDraft,
    initial: com.mrm.pgmanager.data.api.NodeSnapshot?,
    enabled: Boolean,
    picker: String?,
    onPickerChange: (String?) -> Unit,
    onDraftChange: (NodeDraft) -> Unit,
    coreOptions: List<Pair<String, String>> = emptyList(),
    onCheckStatus: (() -> Unit)? = null,
    statusCheckBusy: Boolean = false,
    statusCheckResult: String? = null,
    error: NodeDraftError? = null
) {
    val theme = LocalThemeState.current
    val existing = initial != null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NodeSection(AppIcon.Server, stringResource(R.string.node_sec_basic),
            hasError = error in setOf(NodeDraftError.NAME, NodeDraftError.ADDRESS, NodeDraftError.PORT, NodeDraftError.API_PORT)) {
            NodeField(R.string.node_name, draft.name, { onDraftChange(draft.copy(name = it)) }, enabled, "node_editor_name", technical = false,
                hasError = error == NodeDraftError.NAME, errorText = nodeFieldErrorText(error, NodeDraftError.NAME, R.string.node_name))
            NodeField(R.string.node_address, draft.address, { onDraftChange(draft.copy(address = it)) }, enabled, "node_editor_address", technical = true,
                hasError = error == NodeDraftError.ADDRESS, errorText = nodeFieldErrorText(error, NodeDraftError.ADDRESS, R.string.node_address))
            // پورت و پورتِ API کنارِ هم — دو فیلدِ عددیِ کوتاه نباید دو ردیفِ کامل بگیرند.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NodeField(R.string.node_port, draft.port, { onDraftChange(draft.copy(port = it)) }, enabled, "node_editor_port", KeyboardType.Number, modifier = Modifier.weight(1f),
                    hasError = error == NodeDraftError.PORT, errorText = nodeFieldErrorText(error, NodeDraftError.PORT, R.string.node_port))
                NodeField(R.string.node_api_port, draft.apiPort, { onDraftChange(draft.copy(apiPort = it)) }, enabled, "node_editor_api_port", KeyboardType.Number, modifier = Modifier.weight(1f),
                    hasError = error == NodeDraftError.API_PORT, errorText = nodeFieldErrorText(error, NodeDraftError.API_PORT, R.string.node_api_port))
            }
        }
        NodeSection(AppIcon.Link, stringResource(R.string.node_sec_connection),
            hasError = error in setOf(NodeDraftError.CORE, NodeDraftError.CONNECTION, NodeDraftError.CERTIFICATE, NodeDraftError.API_KEY)) {
            if (coreOptions.isNotEmpty()) {
                // پنل کور را از فهرست انتخاب می‌کند، نه با تایپِ عدد — همان فهرست، از کشِ کورها.
                val coreChoices = (listOf("" to "—") + coreOptions +
                    listOf(draft.coreId to draft.coreId).filter { it.first.isNotBlank() && coreOptions.none { o -> o.first == it.first } })
                    .distinctBy { it.first }
                NodeEditorChoice(R.string.node_core_id, "core", draft.coreId, coreChoices, enabled, picker, onPickerChange,
                    hasError = error == NodeDraftError.CORE, errorText = nodeFieldErrorText(error, NodeDraftError.CORE, R.string.node_core_id)) {
                    onDraftChange(draft.copy(coreId = it))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NodeField(R.string.node_core_id, draft.coreId, { onDraftChange(draft.copy(coreId = it)) }, enabled, "node_editor_core", KeyboardType.Number,
                        hasError = error == NodeDraftError.CORE, errorText = nodeFieldErrorText(error, NodeDraftError.CORE, R.string.node_core_id))
                    Text(stringResource(R.string.node_core_id_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
                }
            }
            NodeEditorChoice(R.string.node_connection, "connection", draft.connectionType,
                (listOf("grpc" to "gRPC", "rest" to "REST") + listOf(draft.connectionType to draft.connectionType)).distinctBy { it.first },
                enabled, picker, onPickerChange,
                hasError = error == NodeDraftError.CONNECTION, errorText = nodeFieldErrorText(error, NodeDraftError.CONNECTION, R.string.node_connection)) { onDraftChange(draft.copy(connectionType = it)) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NodeField(R.string.node_certificate, draft.certificate, { onDraftChange(draft.copy(certificate = it)) }, enabled,
                    "node_editor_certificate", singleLine = false, technical = true,
                    hasError = error == NodeDraftError.CERTIFICATE, errorText = nodeFieldErrorText(error, NodeDraftError.CERTIFICATE, R.string.node_certificate),
                    mono = true)
                Text(stringResource(R.string.node_certificate_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
            NodeField(R.string.node_api_key, draft.apiKey, { onDraftChange(draft.copy(apiKey = it)) }, enabled,
                "node_editor_api_key", KeyboardType.Password, secret = true,
                hasError = error == NodeDraftError.API_KEY, errorText = nodeFieldErrorText(error, NodeDraftError.API_KEY, R.string.node_api_key))
            // دکمهٔ «ساخت کلید» پنل: یک UUID تازه در فیلد می‌نشیند (جایگزینِ مقدارِ قبلی).
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                PGTextButton(
                    stringResource(R.string.node_generate_api_key),
                    onClick = { onDraftChange(draft.copy(apiKey = java.util.UUID.randomUUID().toString())) },
                    enabled = enabled
                )
            }
            Text(stringResource(if (existing) R.string.node_secret_keep_hint else R.string.node_secret_create_hint),
                fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        NodeSection(AppIcon.Gauge, stringResource(R.string.node_sec_limits),
            hasError = error in setOf(NodeDraftError.COEFFICIENT, NodeDraftError.KEEP_ALIVE, NodeDraftError.DATA_LIMIT,
                NodeDraftError.RESET_STRATEGY, NodeDraftError.RESET_TIME, NodeDraftError.DEFAULT_TIMEOUT, NodeDraftError.INTERNAL_TIMEOUT)) {
            NodeField(R.string.node_coefficient, draft.coefficient, { onDraftChange(draft.copy(coefficient = it)) }, enabled, "node_editor_coefficient", KeyboardType.Decimal,
                hasError = error == NodeDraftError.COEFFICIENT, errorText = nodeFieldErrorText(error, NodeDraftError.COEFFICIENT, R.string.node_coefficient))
            NodeKeepAliveField(draft = draft, enabled = enabled, onDraftChange = onDraftChange,
                hasError = error == NodeDraftError.KEEP_ALIVE, errorText = nodeFieldErrorText(error, NodeDraftError.KEEP_ALIVE, R.string.node_keep_alive))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NodeField(R.string.node_data_limit, draft.dataLimit, { onDraftChange(draft.copy(dataLimit = it)) }, enabled, "node_editor_data_limit", KeyboardType.Number,
                    hasError = error == NodeDraftError.DATA_LIMIT, errorText = nodeFieldErrorText(error, NodeDraftError.DATA_LIMIT, R.string.node_data_limit))
                Text(stringResource(R.string.node_data_limit_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
            val resetChoices = listOf(
                "no_reset" to stringResource(R.string.node_reset_none), "day" to stringResource(R.string.node_reset_day),
                "week" to stringResource(R.string.node_reset_week), "month" to stringResource(R.string.node_reset_month),
                "year" to stringResource(R.string.node_reset_year), draft.resetStrategy to draft.resetStrategy
            ).distinctBy { it.first }
            NodeEditorChoice(R.string.node_reset_strategy, "reset", draft.resetStrategy, resetChoices, enabled, picker, onPickerChange,
                hasError = error == NodeDraftError.RESET_STRATEGY, errorText = nodeFieldErrorText(error, NodeDraftError.RESET_STRATEGY, R.string.node_reset_strategy)) {
                onDraftChange(draft.copy(resetStrategy = it))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NodeField(R.string.node_reset_time, draft.resetTime, { onDraftChange(draft.copy(resetTime = it)) }, enabled,
                    "node_editor_reset_time", KeyboardType.Text, technical = true,
                    hasError = error == NodeDraftError.RESET_TIME, errorText = nodeFieldErrorText(error, NodeDraftError.RESET_TIME, R.string.node_reset_time))
                Text(stringResource(R.string.node_reset_time_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
            NodeField(R.string.node_default_timeout, draft.defaultTimeout, { onDraftChange(draft.copy(defaultTimeout = it)) }, enabled,
                "node_editor_default_timeout", KeyboardType.Number,
                hasError = error == NodeDraftError.DEFAULT_TIMEOUT, errorText = nodeFieldErrorText(error, NodeDraftError.DEFAULT_TIMEOUT, R.string.node_default_timeout))
            NodeField(R.string.node_internal_timeout, draft.internalTimeout, { onDraftChange(draft.copy(internalTimeout = it)) }, enabled,
                "node_editor_internal_timeout", KeyboardType.Number,
                hasError = error == NodeDraftError.INTERNAL_TIMEOUT, errorText = nodeFieldErrorText(error, NodeDraftError.INTERNAL_TIMEOUT, R.string.node_internal_timeout))
        }
        val showProxyField = !existing || draft.proxyEdit == NodeProxyEdit.REPLACE
        if (existing || showProxyField) {
            NodeSection(AppIcon.Settings, stringResource(R.string.ue_advanced), initiallyOpen = false,
                hasError = error == NodeDraftError.PROXY) {
                if (existing) {
                    val proxyChoices = listOf(
                        NodeProxyEdit.KEEP.name to stringResource(R.string.node_keep_existing),
                        NodeProxyEdit.REPLACE.name to stringResource(R.string.node_replace),
                        NodeProxyEdit.CLEAR.name to stringResource(R.string.node_remove_value)
                    )
                    NodeEditorChoice(R.string.node_proxy_action, "proxy", draft.proxyEdit.name, proxyChoices, enabled, picker, onPickerChange) {
                        onDraftChange(draft.copy(proxyEdit = NodeProxyEdit.valueOf(it), proxy = ""))
                    }
                }
                if (showProxyField) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        NodeField(R.string.node_proxy, draft.proxy, { onDraftChange(draft.copy(proxy = it)) }, enabled,
                            "node_editor_proxy", KeyboardType.Password, secret = true,
                            hasError = error == NodeDraftError.PROXY, errorText = nodeFieldErrorText(error, NodeDraftError.PROXY, R.string.node_proxy))
                        Text(stringResource(R.string.node_proxy_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                }
                if (existing) {
                    val statusChoices = listOf(
                        NodeStatusEdit.KEEP.name to stringResource(R.string.node_keep_existing),
                        NodeStatusEdit.ENABLE.name to stringResource(R.string.node_enable),
                        NodeStatusEdit.DISABLE.name to stringResource(R.string.node_disable)
                    )
                    NodeEditorChoice(R.string.node_status_action, "status", draft.statusEdit.name, statusChoices, enabled, picker, onPickerChange) {
                        onDraftChange(draft.copy(statusEdit = NodeStatusEdit.valueOf(it)))
                    }
                }
                if (existing && onCheckStatus != null) {
                    // «بررسی وضعیت» پنل: وضعیتِ زندهٔ نود را دوباره از پنل می‌خواند و همین‌جا نشان می‌دهد.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        Spacer(Modifier.weight(1f))
                        if (statusCheckBusy) {
                            MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
                        }
                        PGTextButton(
                            stringResource(R.string.node_check_status),
                            onClick = onCheckStatus,
                            enabled = enabled && !statusCheckBusy
                        )
                    }
                    statusCheckResult?.let {
                        Text(it, fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                }
            }
        }
    }
}

/**
 * Keep Alive مثلِ پنل: مقدار + واحد (ثانیه/دقیقه/ساعت)؛ در درفت همیشه ثانیه
 * نگه داشته می‌شود تا اعتبارسنجی و ذخیره دست نخورد. هنگامِ ویرایش با واحدِ
 * بزرگ‌تر، باقی‌ماندهٔ ثانیه‌ها (seconds % unit) حفظ می‌شود تا سوییچِ واحد و
 * ویرایش، ثانیه‌های خرد را بی‌صدا نیندازد.
 */
@Composable
private fun NodeKeepAliveField(
    draft: NodeDraft,
    enabled: Boolean,
    onDraftChange: (NodeDraft) -> Unit,
    hasError: Boolean = false,
    errorText: String? = null
) {
    var unit by remember { mutableStateOf(1L) }
    val seconds = draft.keepAlive.toLongOrNull() ?: 0L
    val display = if (unit == 1L) draft.keepAlive else (seconds / unit).toString()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NodeField(R.string.node_keep_alive, display, { text ->
            val parsed = text.toLongOrNull()
            onDraftChange(draft.copy(keepAlive = if (parsed == null) text else (parsed * unit + seconds % unit).toString()))
        }, enabled, "node_editor_keep_alive", KeyboardType.Number, hasError = hasError, errorText = errorText)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                1L to R.string.node_unit_seconds,
                60L to R.string.node_unit_minutes,
                3600L to R.string.node_unit_hours
            ).forEach { (factor, labelRes) ->
                PGFilterChip(
                    label = stringResource(labelRes),
                    selected = unit == factor,
                    onClick = { if (enabled) unit = factor }
                )
            }
        }
    }
}

@Composable
private fun NodeField(
    labelRes: Int,
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    tag: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    technical: Boolean = true,
    secret: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
    hasError: Boolean = false,
    errorText: String? = null,
    mono: Boolean = false
) {
    val theme = LocalThemeState.current
    val label = stringResource(labelRes)
    val dangerColor = Color(WcagContrast.forTextOn(DsSemantic.Danger.toArgb(), theme.dialogBgColor.toArgb()))
    // فیلدهای راز پیش‌فرض ماسک‌شده‌اند؛ کاربر می‌تواند موقتاً مقدار را ببیند.
    var revealed by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (hasError) {
            // همان متن و سبکِ HostEditorLabel، فقط با رنگِ خطر — لیبلِ خطادار باید
            // از دور دیده شود؛ HostEditorLabel پارامترِ رنگ ندارد.
            Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = dangerColor)
        } else {
            HostEditorLabel(label, tag)
        }
        PGFormInput(value = value, onValueChange = onChange, label = label, placeholder = "", enabled = enabled,
            singleLine = singleLine, keyboardOptions = KeyboardOptions(keyboardType = keyboardType,
                autoCorrect = false, imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
            textStyle = if (mono) TextStyle(fontSize = DsFont.Body, lineHeight = 20.sp, fontFamily = FontFamily.Monospace,
                textDirection = if (technical) TextDirection.Ltr else TextDirection.Content)
            else TextStyle(fontSize = DsFont.Base, lineHeight = 20.sp,
                textDirection = if (technical) TextDirection.Ltr else TextDirection.Content),
            maxLines = if (mono) 10 else if (singleLine) 1 else 5,
            visualTransformation = if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.testTag(tag))
        if (secret) {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                PGTextButton(
                    stringResource(if (revealed) R.string.common_hide else R.string.common_show),
                    onClick = { revealed = !revealed },
                    enabled = enabled
                )
            }
        }
        if (hasError && errorText != null) {
            Text(errorText, fontSize = DsFont.Caption, color = dangerColor)
        }
    }
}

@Composable
private fun NodeEditorChoice(
    labelRes: Int,
    key: String,
    selected: String,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    picker: String?,
    onPickerChange: (String?) -> Unit,
    hasError: Boolean = false,
    errorText: String? = null,
    onSelect: (String) -> Unit
) {
    val theme = LocalThemeState.current
    val label = stringResource(labelRes)
    val dangerColor = Color(WcagContrast.forTextOn(DsSemantic.Danger.toArgb(), theme.dialogBgColor.toArgb()))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HostEditorPickerField(label = label, value = options.firstOrNull { it.first == selected }?.second ?: selected,
            enabled = enabled, tag = "node_editor_$key", expanded = picker == key,
            labelColor = if (hasError) dangerColor else null) { onPickerChange(key) }
        if (hasError && errorText != null) {
            Text(errorText, fontSize = DsFont.Caption, color = dangerColor)
        }
    }
    if (picker == key && enabled) HostEditorOptionsDialog(
        title = label, searchLabel = stringResource(R.string.search),
        choices = options.map { HostEditorChoice(it.first, it.second) }, selected = selected,
        onDismiss = { onPickerChange(null) }, onSelect = { onSelect(it); onPickerChange(null) }
    )
}
