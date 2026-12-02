package com.mrm.pgmanager.ui.dialogs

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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SessionStore(context) }
    var pattern by remember { mutableStateOf(store.readUsernamePattern()) }
    var count by remember { mutableStateOf(10) }
    var useTemplate by remember { mutableStateOf(true) }
    var templates by remember { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var templatesLoading by remember { mutableStateOf(true) }
    var selectedTemplate by remember { mutableStateOf<Int?>(null) }
    var limitGb by remember { mutableStateOf("50") }
    var days by remember { mutableStateOf("30") }
    var note by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var successCount by remember { mutableStateOf(0) }
    val errors = remember { mutableStateListOf<String>() }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        templatesLoading = true
        templates = runCatching { PanelApi.userTemplates(session) }.getOrDefault(emptyList())
        if (templates.isEmpty()) useTemplate = false
        if (selectedTemplate == null) selectedTemplate = templates.firstOrNull()?.id
        templatesLoading = false
    }

    val canStart = !templatesLoading && (!useTemplate || selectedTemplate != null) &&
        (useTemplate || com.mrm.pgmanager.utils.normalizePersianDigits(limitGb).toDoubleOrNull() != null) && pattern.prefix.isNotBlank()

    fun friendlyError(e: Throwable?): String = when {
        e?.message?.contains("409") == true -> context.getString(R.string.bc_err_duplicate)
        e?.message?.contains("422") == true -> context.getString(R.string.bc_err_invalid)
        com.mrm.pgmanager.data.api.PanelApi.isUnauthorized(e) -> context.getString(R.string.bc_err_session)
        else -> e?.message?.take(60) ?: context.getString(R.string.bc_err_unknown)
    }

    fun start() {
        if (running || !canStart) return
        store.saveUsernamePattern(pattern)
        running = true; done = false; progress = 0; successCount = 0; errors.clear()
        job = scope.launch {
            val normalizedDays = com.mrm.pgmanager.utils.normalizePersianDigits(days)
            val normalizedLimit = com.mrm.pgmanager.utils.normalizePersianDigits(limitGb)
            val isoExpire = if (!useTemplate) normalizedDays.toIntOrNull()?.takeIf { it > 0 }?.let { LocalDate.now().plusDays(it.toLong()).toString() } ?: "" else ""

            // مسیرِ سریع: اگر از تمپلت می‌سازیم، پنل خودش می‌تواند دسته‌ای بسازد
            // (یک درخواست به‌جای N درخواست). در صورتِ خطا به حلقهٔ تکی برمی‌گردیم.
            if (useTemplate && selectedTemplate != null) {
                val bulk = runCatching {
                    PanelApi.bulkCreateUsersFromTemplate(
                        session = session,
                        templateId = selectedTemplate!!,
                        count = count,
                        sequential = pattern.sequential,
                        username = if (pattern.sequential) pattern.prefix else null,
                        startNumber = if (pattern.sequential) pattern.sequentialStart else null,
                        note = note
                    )
                }
                if (bulk.isSuccess) {
                    val res = bulk.getOrThrow()
                    successCount = res.created
                    progress = count
                    if (pattern.sequential && successCount > 0) {
                        store.saveUsernamePattern(pattern.copy(sequentialStart = pattern.sequentialStart + successCount))
                    }
                    running = false; done = true
                    return@launch
                }
                // شکست خورد → ادامه با روشِ تکی تا کاربر بدونِ نتیجه نماند.
            }

            // در حالت ترتیبی، شمارش از «شروع شمارش» فعلی با گام قابل‌پیگیری پیش می‌رود.
            for (i in 0 until count) {
                if (!isActive) break
                val name = if (pattern.sequential) pattern.sequentialName(i) else pattern.randomName()
                val result = runCatching {
                    if (useTemplate) PanelApi.createUserFromTemplate(session, name, selectedTemplate ?: -1, note)
                    else PanelApi.createUser(session, name, normalizedLimit.toDoubleOrNull() ?: 0.0, isoExpire, note, null, emptyList())
                }
                result.onSuccess { successCount++ }.onFailure { errors += "$name: ${friendlyError(it)}" }
                progress = i + 1
                if (i + 1 < count) delay(150)
            }
            // در حالت ترتیبی، شمارنده جلو می‌رود تا دفعهٔ بعد نام‌های تکراری تولید نشود.
            if (pattern.sequential && successCount > 0) {
                store.saveUsernamePattern(pattern.copy(sequentialStart = pattern.sequentialStart + successCount))
            }
            running = false; done = true
        }
    }

    AppDialog(onDismissRequest = { if (!running) onDismiss() }) {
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
                        CompactGlassField(
                            pattern.prefix,
                            { v -> pattern = pattern.copy(prefix = v.filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.take(24)) },
                            stringResource(R.string.bc_prefix),
                            leadingAppIcon = AppIcon.Edit, keyboardType = KeyboardType.Ascii, fieldHeight = 38.dp
                        )
                        if (pattern.sequential) SettingsStepper(stringResource(R.string.bc_start_from), pattern.sequentialStart, stringResource(R.string.bc_number), 1..999000) { pattern = pattern.copy(sequentialStart = it) }
                        else SettingsStepper(stringResource(R.string.bc_digits), pattern.randomDigits, stringResource(R.string.bc_digit), 3..6) { pattern = pattern.copy(randomDigits = it) }
                        Text(stringResource(R.string.bc_examples, if (pattern.sequential) "${pattern.sequentialName(0)} · ${pattern.sequentialName(1)}" else "${pattern.randomName()} · ${pattern.randomName()}"), fontSize = DsFont.Caption, color = theme.accentTextColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    // کارت مشخصات
                    SettingsCard(stringResource(R.string.bc_plan), AppIcon.Template) {
                        SegmentedControl(
                            options = listOf(stringResource(R.string.bc_from_template), stringResource(R.string.bc_manual)),
                            selectedIndex = if (useTemplate) 0 else 1,
                            enabled = templates.isNotEmpty() || !useTemplate
                        ) { useTemplate = it == 0 }
                        if (templatesLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                MrmBusyIndicator(color = theme.accentPrimary, size = 13.dp, strokeWidth = 2.dp)
                                Text(stringResource(R.string.bc_loading_templates), fontSize = DsFont.Caption, color = theme.mutedColor)
                            }
                        } else if (useTemplate && templates.isEmpty()) {
                            Text(stringResource(R.string.bc_no_templates), fontSize = DsFont.Caption, color = GlassRed)
                        }
                        if (useTemplate && templates.isNotEmpty()) {
                            // نامِ تمپلیت‌ها معمولاً فارسیِ کش‌دار است و تعدادشان هم
                            // ثابت نیست؛ همان دلیلی که چیپ‌ها را از اسکرولِ افقی درآوردیم.
                            PGWrapRow(modifier = Modifier.fillMaxWidth(), horizontalGap = DsSpacing.Sm, verticalGap = 0.dp) {
                                templates.forEach { t ->
                                    val picked = selectedTemplate == t.id
                                    Box(Modifier.padding(vertical = 5.dp).height(30.dp).clip(DsRadius.Sm).clickable { selectedTemplate = t.id }.primarySurface(theme, picked, DsRadius.Sm, idle = theme.searchBgColor, idleBorder = theme.borderColor).padding(horizontal = DsSpacing.Mid), contentAlignment = Alignment.Center) {
                                        Text(t.name, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = if (picked) theme.onPrimary else theme.inkColor, maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (!useTemplate) {
                            Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                CompactGlassField(limitGb, { raw ->
                                    val n = com.mrm.pgmanager.utils.normalizePersianDigits(raw)
                                    limitGb = n.filter { c -> c.isDigit() || c == '.' }
                                }, stringResource(R.string.bc_data_gb), Modifier.weight(1f), KeyboardType.Decimal, fieldHeight = 38.dp)
                                CompactGlassField(days, { raw ->
                                    val n = com.mrm.pgmanager.utils.normalizePersianDigits(raw)
                                    days = n.filter(Char::isDigit)
                                }, stringResource(R.string.bc_duration_days), Modifier.weight(1f), KeyboardType.Number, fieldHeight = 38.dp)
                            }
                        }
                    }
                    // تعداد + یادداشت
                    SettingsCard(stringResource(R.string.bc_count_and_note), AppIcon.Tune) {
                        SettingsStepper(stringResource(R.string.bc_count), count, stringResource(R.string.bc_number), 1..100) { count = it }
                        CompactGlassField(note, { note = it.take(200) }, stringResource(R.string.bc_note_hint), leadingAppIcon = AppIcon.Note, fieldHeight = 38.dp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        PGSecondaryButton(stringResource(R.string.bc_cancel), onClick = onDismiss, modifier = Modifier.weight(.38f))
                        PGPrimaryButton(if (canStart) stringResource(R.string.bc_create_n, count) else stringResource(R.string.bc_incomplete), enabled = canStart, modifier = Modifier.weight(.62f), onClick = { start() }, icon = AppIcon.UserAdd)
                    }
                } else {
                    // نمای پیشرفت / نتیجه
                    SettingsCard(if (done) stringResource(R.string.bc_result) else stringResource(R.string.bc_creating), AppIcon.Users, accent = if (done) GlassGreen else theme.accentPrimary) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                            if (!done) MrmBusyIndicator(color = theme.accentPrimary, size = 16.dp, strokeWidth = 2.dp)
                            Text(stringResource(R.string.bc_progress, progress, count), fontSize = DsFont.Body, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)).background(theme.searchBgColor)) {
                            Box(Modifier.fillMaxWidth(if (count > 0) progress.toFloat() / count else 0f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (errors.isEmpty()) GlassGreen else GlassAmber))
                        }
                        if (done) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                                RoundedAppIcon(AppIcon.CheckCircle, tint = GlassGreen, size = 16.dp)
                                Text(stringResource(R.string.bc_created_n, successCount), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = theme.successTextColor)
                            }
                            if (errors.isNotEmpty()) {
                                Text(stringResource(R.string.bc_errors_n, errors.size), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = GlassRed)
                                Column(Modifier.fillMaxWidth().heightIn(max = 150.dp).clip(DsRadius.Md).background(GlassRed.copy(.06f)).border(BorderStroke(DsBorder.Hairline, GlassRed.copy(.20f)), DsRadius.Md).padding(DsSpacing.Md).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                    errors.forEach { com.mrm.pgmanager.ui.components.MrmText(it, fontSize = DsFont.Caption, isTechnical = true) }
                                }
                            }
                        }
                    }
                    if (!done) {
                        PGDangerButton(stringResource(R.string.bc_stop), onClick = { job?.cancel(); running = false; done = true }, modifier = Modifier.fillMaxWidth())
                    } else {
                        PGPrimaryButton(stringResource(R.string.bc_close), onClick = { onFinished(successCount); onDismiss() }, modifier = Modifier.fillMaxWidth(), icon = null)
                    }
                }
            }
        }
    }
}
