package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.semantics.Role
import com.mrm.pgmanager.ui.components.DsStateTextSlot
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.dialogs.paneTitle
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.primarySurface
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.screens.reconciledTemplateSelection
import com.mrm.pgmanager.ui.screens.templateSelectionUsable
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * ساخت گروهی کاربر: ۱ تا ۱۰۰ کاربر هم‌زمان با الگوی نام، از تمپلت یا با حجم/زمان دستی.
 * پیشرفت زنده نمایش داده می‌شود و خطاها (مثل نام تکراری) متوقف‌کنندهٔ بقیه نیستند.
 */
@Composable
fun BulkCreateUsersDialog(
    session: Session,
    onDismiss: () -> Unit,
    onFinished: (created: Int) -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current.applicationContext
    val memory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val drafts = memory.bucket("bulk-create")
    val scope = drafts.scope
    val store = drafts.retain("store") { SessionStore(context) }
    var pattern by drafts.retain("pattern") { mutableStateOf(store.readUsernamePattern()) }
    var count by drafts.retain("count") { mutableStateOf(10) }
    var useTemplate by drafts.retain("useTemplate") { mutableStateOf(true) }
    var templates by drafts.retain("templates") { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var templatesLoading by drafts.retain("templatesLoading") { mutableStateOf(true) }
    var templatesFailed by drafts.retain("templatesFailed") { mutableStateOf(false) }
    var selectedTemplate by drafts.retain("selectedTemplate") { mutableStateOf<Int?>(null) }
    var limitGb by drafts.retain("limitGb") { mutableStateOf("50") }
    var days by drafts.retain("days") { mutableStateOf("30") }
    var note by drafts.retain("note") { mutableStateOf("") }
    var running by drafts.retain("running") { mutableStateOf(false) }
    var done by drafts.retain("done") { mutableStateOf(false) }
    var progress by drafts.retain("progress") { mutableStateOf(0) }
    var successCount by drafts.retain("successCount") { mutableStateOf(0) }
    val errors = drafts.retain("errors") { mutableStateListOf<String>() }
    var job by drafts.retain("job") { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        if (running || done) return@LaunchedEffect
        templatesLoading = true
        templatesFailed = false
        // A load error is not "no templates": keep them distinct so the
        // admin knows template creation is unavailable, not empty.
        val result = runCatching { PanelApi.userTemplates(session) }
        templates = result.getOrDefault(emptyList())
        templatesFailed = result.isFailure
        if (templates.isEmpty()) useTemplate = false
        // Retained selection may name a deleted template; reconcile it
        // against the fresh list instead of starting with a stale id.
        selectedTemplate = reconciledTemplateSelection(selectedTemplate, templates)
        templatesLoading = false
    }

    val canStart = !templatesLoading &&
        (!useTemplate || templateSelectionUsable(selectedTemplate, templates, templatesLoading, templatesFailed)) &&
        (useTemplate || (com.mrm.pgmanager.data.model.UserEditorFields.parseDataLimit(com.mrm.pgmanager.utils.normalizePersianDigits(limitGb)) != null &&
            com.mrm.pgmanager.utils.FormDuration.isValidDays(days)))

    fun friendlyError(e: Throwable?): String = when {
        e?.message?.contains("409") == true -> context.getString(R.string.bc_err_duplicate)
        e?.message?.contains("422") == true -> context.getString(R.string.bc_err_invalid)
        com.mrm.pgmanager.data.api.PanelApi.isUnauthorized(e) -> context.getString(R.string.bc_err_session)
        e is java.io.IOException -> context.getString(R.string.bc_result_unconfirmed)
        else -> com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
    }

    fun start() {
        if (running || !canStart) return
        store.saveUsernamePattern(pattern)
        running = true; done = false; progress = 0; successCount = 0; errors.clear()
        job = scope.launch {
            val normalizedDays = com.mrm.pgmanager.utils.normalizePersianDigits(days)
            val normalizedLimit = com.mrm.pgmanager.utils.normalizePersianDigits(limitGb)
            val isoExpire = if (!useTemplate) normalizedDays.toIntOrNull()?.takeIf { it > 0 }?.let { LocalDate.now().plusDays(it.toLong()).toString() } ?: "" else ""

            val names = List(count) { index ->
                if (pattern.sequential) pattern.sequentialName(index) else pattern.randomName()
            }
            try {
                successCount = runUserCreation(
                    count = count,
                    createBatch = if (useTemplate && selectedTemplate != null) {
                        suspend {
                            PanelApi.bulkCreateUsersFromTemplate(
                                session = session, templateId = selectedTemplate!!, count = count,
                                sequential = pattern.sequential,
                                username = if (pattern.sequential) pattern.effectivePrefix else null,
                                startNumber = if (pattern.sequential) pattern.sequentialStart else null,
                                note = note
                            ).created
                        }
                    } else null,
                    createOne = { index ->
                        PanelApi.createUser(session, names[index], normalizedLimit.toDoubleOrNull() ?: 0.0,
                            isoExpire, note, null, emptyList())
                    },
                    canContinue = { store.read() == session },
                    stopAfterError = { it is java.io.IOException || PanelApi.isUnauthorized(it) },
                    onProgress = { attempted, created, error ->
                        progress = attempted
                        successCount = created
                        if (error != null) errors += friendlyError(error)
                    }
                )
                if (pattern.sequential && progress > 0 && store.read() == session) {
                    // نام‌های تلاش‌شده هم رزرو می‌شوند تا خطای میانی شمارنده را عقب نبرد.
                    store.saveUsernamePattern(pattern.copy(sequentialStart = pattern.sequentialStart + progress))
                }
            } finally {
                running = false
                done = true
            }
        }
    }

    fun finish() {
        if (done) onFinished(successCount)
        memory.forget("bulk-create")
        onDismiss()
    }

    AppDialog(onDismissRequest = { if (!running) finish() }) {
        Box(
            Modifier.fillMaxWidth().paneTitle(stringResource(R.string.bc_title)).imePadding().heightIn(max = 640.dp).clip(DsRadius.Xxl)
                .background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl)
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                // هدر
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                    Box(Modifier.size(38.dp).clip(DsRadius.Lg).background(GlassGreen.copy(.16f)).border(BorderStroke(DsBorder.Hairline, GlassGreen.copy(.32f)), DsRadius.Lg), contentAlignment = Alignment.Center) {
                        RoundedAppIcon(AppIcon.Users, tint = theme.inkColor, size = 19.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.bc_title), fontSize = DsFont.Headline, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
                        Text(stringResource(R.string.bc_subtitle), fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                }

                if (!running && !done) {
                    // کارت نام‌گذاری
                    SettingsCard(stringResource(R.string.bc_naming), AppIcon.User) {
                        SegmentedControl(options = listOf(stringResource(R.string.bc_random), stringResource(R.string.bc_sequential)), selectedIndex = if (pattern.sequential) 1 else 0) { pattern = pattern.copy(sequential = it == 1) }
                        if (useTemplate && !pattern.sequential) Text(stringResource(R.string.ux_server_random_names), color = theme.mutedColor)
                        if (!useTemplate || pattern.sequential) {
                        CompactGlassField(
                            pattern.prefix,
                            { v -> pattern = pattern.copy(prefix = v.filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.take(24)) },
                            stringResource(R.string.bc_prefix),
                            leadingAppIcon = AppIcon.Edit, keyboardType = KeyboardType.Ascii, fieldHeight = 38.dp
                        )
                        if (pattern.sequential) SettingsStepper(stringResource(R.string.bc_start_from), pattern.sequentialStart, stringResource(R.string.bc_number), 1..999000) { pattern = pattern.copy(sequentialStart = it) }
                        else SettingsStepper(stringResource(R.string.bc_digits), pattern.randomDigits, stringResource(R.string.bc_digit), 3..6) { pattern = pattern.copy(randomDigits = it) }
                        val exampleDigits = remember(pattern.randomDigits) { pattern.randomName().substringAfterLast('-') to pattern.randomName().substringAfterLast('-') }
                        val examples = if (pattern.sequential) "${pattern.sequentialName(0)} · ${pattern.sequentialName(1)}" else "${pattern.effectivePrefix}-${exampleDigits.first} · ${pattern.effectivePrefix}-${exampleDigits.second}"
                        Text(stringResource(R.string.bc_examples, examples), fontSize = DsFont.Caption, color = theme.accentTextColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    }
                    // کارت مشخصات
                    SettingsCard(stringResource(R.string.bc_plan), AppIcon.Template) {
                        SegmentedControl(
                            options = listOf(stringResource(R.string.bc_from_template), stringResource(R.string.bc_manual)),
                            selectedIndex = if (useTemplate) 0 else 1,
                            enabled = templates.isNotEmpty() || !useTemplate
                        ) { useTemplate = it == 0 }
                        DsStateTextSlot(
                            visible = templatesLoading || templatesFailed ||
                                (useTemplate && templates.isEmpty()),
                            text = stringResource(
                                when {
                                    templatesLoading -> R.string.bc_loading_templates
                                    templatesFailed -> R.string.bc_templates_load_failed
                                    else -> R.string.bc_no_templates
                                }
                            ),
                            color = if (templatesLoading) theme.mutedColor else theme.dangerTextColor,
                            fontSize = DsFont.Caption
                        )
                        DsStateCrossfade(
                            state = useTemplate && templates.isNotEmpty(),
                            label = "bulkCreateTemplateChips"
                        ) { showChips ->
                        if (showChips) {
                            // نامِ تمپلیت‌ها معمولاً فارسیِ کش‌دار است و تعدادشان هم
                            // ثابت نیست؛ همان دلیلی که چیپ‌ها را از اسکرولِ افقی درآوردیم.
                            PGWrapRow(modifier = Modifier.fillMaxWidth(), horizontalGap = DsSpacing.Sm, verticalGap = 0.dp) {
                                templates.forEach { t ->
                                    val picked = selectedTemplate == t.id
                                    Box(Modifier.padding(vertical = 5.dp).heightIn(min = 48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) { selectedTemplate = t.id }.primarySurface(theme, picked, DsRadius.Sm, idle = theme.searchBgColor, idleBorder = theme.borderColor).padding(horizontal = DsSpacing.Mid), contentAlignment = Alignment.Center) {
                                        Text(t.name, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = if (picked) theme.onPrimary else theme.inkColor, maxLines = 1)
                                    }
                                }
                            }
                        }
                        }
                        if (!useTemplate) {
                            SettingsSwitchRow(stringResource(R.string.us_filter_no_expire), checked = days.isBlank() || com.mrm.pgmanager.utils.normalizePersianDigits(days).toIntOrNull() == 0) { unlimited -> days = if (unlimited) "" else "30" }
                            Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                CompactGlassField(limitGb, { raw ->
                                    val n = com.mrm.pgmanager.utils.normalizePersianDigits(raw)
                                    limitGb = n.filter { c -> c.isDigit() || c == '.' }
                                }, stringResource(R.string.bc_data_gb), Modifier.weight(1f), KeyboardType.Decimal, fieldHeight = 38.dp)
                                CompactGlassField(days, { raw ->
                                    val n = com.mrm.pgmanager.utils.normalizePersianDigits(raw)
                                    days = n
                                }, stringResource(R.string.bc_duration_days), Modifier.weight(1f), KeyboardType.Number, fieldHeight = 38.dp)
                            }
                        }
                    }
                    if (!useTemplate && !com.mrm.pgmanager.utils.FormDuration.isValidDays(days)) Text(stringResource(R.string.ux_invalid_days), color = theme.dangerTextColor)
                    if (!useTemplate && days.isBlank()) Text(stringResource(R.string.ux_unlimited_days), color = theme.mutedColor)
                    // تعداد + یادداشت
                    SettingsCard(stringResource(R.string.bc_count_and_note), AppIcon.Tune) {
                        SettingsStepper(stringResource(R.string.bc_count), count, stringResource(R.string.bc_number), 1..100) { count = it }
                        CompactGlassField(note, { note = it.take(200) }, stringResource(R.string.bc_note_hint), label = stringResource(R.string.ue_note), leadingAppIcon = AppIcon.Note, keyboardType = KeyboardType.Text, fieldHeight = 38.dp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        PGSecondaryButton(stringResource(R.string.bc_cancel), onClick = { finish() }, modifier = Modifier.weight(.38f))
                        PGPrimaryButton(if (canStart) stringResource(R.string.bc_create_n, count) else stringResource(R.string.bc_incomplete), enabled = canStart, modifier = Modifier.weight(.62f), onClick = { start() }, icon = AppIcon.UserAdd)
                    }
                } else {
                    // نمای پیشرفت / نتیجه
                    SettingsCard(if (done) stringResource(R.string.bc_result) else stringResource(R.string.bc_creating), AppIcon.Users, accent = if (done) GlassGreen else theme.accentPrimary) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                            if (!done) MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
                            Text(stringResource(R.string.bc_progress, progress, count), fontSize = DsFont.Body, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)).background(theme.searchBgColor)) {
                            Box(Modifier.fillMaxWidth(if (count > 0) progress.toFloat() / count else 0f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (errors.isEmpty()) GlassGreen else GlassAmber))
                        }
                        if (done) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                RoundedAppIcon(AppIcon.CheckCircle, tint = theme.successTextColor, size = 16.dp)
                                Text(stringResource(if (errors.isEmpty()) R.string.bc_created_n else R.string.bc_confirmed_created_n, successCount), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = theme.successTextColor)
                            }
                            if (errors.isNotEmpty()) {
                                Text(stringResource(R.string.bc_errors_n, errors.size), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.dangerTextColor)
                                Column(Modifier.fillMaxWidth().heightIn(max = 150.dp).clip(DsRadius.Md).background(GlassRed.copy(.06f)).border(BorderStroke(DsBorder.Hairline, GlassRed.copy(.20f)), DsRadius.Md).padding(DsSpacing.Md).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                    errors.forEach { com.mrm.pgmanager.ui.components.MrmText(it, fontSize = DsFont.Caption, isTechnical = true) }
                                }
                            }
                        }
                    }
                    if (!done) {
                        PGDangerButton(stringResource(R.string.bc_stop), onClick = { job?.cancel(); errors += context.getString(R.string.bc_result_unconfirmed); running = false; done = true }, modifier = Modifier.fillMaxWidth())
                    } else {
                        PGPrimaryButton(stringResource(R.string.bc_close), onClick = { finish() }, modifier = Modifier.fillMaxWidth(), icon = null)
                    }
                }
            }
        }
    }
}
