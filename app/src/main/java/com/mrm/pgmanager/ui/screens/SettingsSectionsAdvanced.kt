package com.mrm.pgmanager.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UsernamePattern
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGIconButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.SegmentedControl
import com.mrm.pgmanager.ui.dialogs.SettingsActionRow
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.dialogs.SettingsStepper
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

// ─────────────────────────────────────────────────────────────
//  بخش‌های پیشرفتهٔ تنظیمات — فاز ۲
//
//  این‌ها از دیالوگِ تنظیماتِ قدیمی منتقل شده‌اند (که حالا حذف شده). برخلافِ بخش‌های فاز ۱ که
//  فقط حالتِ خودشان را دارند، این چهار بخش به Session، SessionStore و
//  چند ActivityResultLauncher وابسته‌اند؛ برای همین در فایلِ جدا هستند
//  تا SettingsScreen.kt خوانا بماند.
//
//  همهٔ متن‌ها از R.string می‌آیند — دیگر خبری از if (isFa) نیست.
// ─────────────────────────────────────────────────────────────

/** اتصال: سرور فعلی، حساب‌های ذخیره‌شده، و تست اتصال. */
@Composable
internal fun ConnectionSection(
    session: Session?,
    store: SessionStore,
    scope: CoroutineScope,
    onSwitchAccount: (Session) -> Unit,
    onAddAccount: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    if (session == null) {
        SettingsCard(stringResource(R.string.set_conn_panel), AppIcon.Wifi) {
            Text(
                stringResource(R.string.set_conn_login_first),
                fontSize = DsFont.Caption, color = theme.mutedColor
            )
        }
        return
    }

    SettingsCard(stringResource(R.string.set_conn_current), AppIcon.Wifi) {
        // خط‌های فشردهٔ برچسب/مقدار به‌جای شش جعبهٔ روی‌هم: کارتِ «سرورِ فعلی»
        // قبلاً تمامِ صفحه را می‌گرفت و خواندنش اسکنِ چند جعبه بود.
        ConnectionInfoLine(stringResource(R.string.set_conn_url), session.baseUrl, copyable = true)
        ConnectionInfoLine(stringResource(R.string.set_conn_admin), session.username)
        ConnectionInfoLine(stringResource(R.string.set_conn_auth), stringResource(if (session.isApiKey) R.string.set_conn_auth_api_key else R.string.set_conn_auth_password))
        // نسخهٔ پنل از آخرین پاسخِ موفقِ /api/system (کشِ حافظه یا کشِ آفلاین) — بدونِ درخواستِ اضافه.
        // remember بدونِ قیدِ شرطی: فراخوانیِ composable داخلِ شاخهٔ elvis ساختار
        // گروه‌ها را بین recompositionها ناپایدار می‌کرد؛ خوانشِ دیسک یک‌بار و
        // بدونِ شرط انجام می‌شود و کشِ حافظه در هر recompose ارزان بررسی می‌شود.
        val diskPanelVersion = remember(session) {
            store.readStatsCache(session)?.first?.version.orEmpty()
        }
        val panelVersion = com.mrm.pgmanager.data.cache.PanelCache.get<com.mrm.pgmanager.data.model.SystemStats>(com.mrm.pgmanager.data.cache.PanelCache.statsKey(session))?.version
            ?.takeIf { it.isNotBlank() }
            ?: diskPanelVersion
        if (panelVersion.isNotBlank()) ConnectionInfoLine(stringResource(R.string.set_conn_panel_version), "PasarGuard v$panelVersion")
        // دروازهٔ نسخه در یک نگاه: این اپ فقط PasarGuard 5.5.1+ را پشتیبانی می‌کند و
        // قابلیت‌های تازهٔ ۵.۵ روی پنلِ قدیمی پنهان می‌شوند. متن صریح است تا کاربر
        // بداند چرا دکمه‌ای را نمی‌بیند.
        // در LaunchedEffect و نه در خودِ composition: نوشتنِ state وسطِ ترسیم،
        // می‌تواند در بدترین حالت بازترسیمِ حلقه‌ای بسازد.
        androidx.compose.runtime.LaunchedEffect(panelVersion) {
            com.mrm.pgmanager.data.PanelSupport.update(panelVersion)
        }
        val support = com.mrm.pgmanager.data.PanelSupport
        val compatText = when {
            support.isOutdated -> stringResource(R.string.set_conn_panel_compat_old, support.minSupported)
            support.isFullySupported -> stringResource(R.string.set_conn_panel_compat_full, support.fullSupport)
            support.isKnown -> stringResource(R.string.set_conn_panel_compat_ok, support.minSupported)
            else -> stringResource(R.string.set_conn_panel_compat_unknown)
        }
        ConnectionInfoLine(stringResource(R.string.set_conn_panel_compat), compatText, valueMaxLines = 3)
        com.mrm.pgmanager.data.AdminAccess.current?.let { admin ->
            val role = when {
                admin.isOwner -> stringResource(R.string.set_conn_role_owner)
                admin.roleName.isNotBlank() -> admin.roleName
                else -> "—"
            }
            val userScope = when (admin.scope("users", "read")) {
                com.mrm.pgmanager.data.model.PermissionScope.ALL -> stringResource(R.string.set_conn_scope_all)
                com.mrm.pgmanager.data.model.PermissionScope.OWN -> stringResource(R.string.set_conn_scope_own)
                else -> stringResource(R.string.set_conn_scope_none)
            }
            ConnectionInfoLine(stringResource(R.string.set_conn_role), "$role · $userScope")
        }
        SettingsActionRow(
            stringResource(R.string.set_conn_open_browser),
            stringResource(R.string.set_conn_open_desc),
            AppIcon.OpenNew,
            theme.accentPrimary
        ) {
            runCatching {
                context.startActivity(
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(session.baseUrl.trimEnd('/') + "/dashboard/")
                    )
                )
            }
        }
    }

    // حساب‌های ذخیره‌شده: سوئیچ سریع بین چند پنل بدون خروج از حساب فعلی.
    SettingsCard(stringResource(R.string.set_conn_accounts), AppIcon.Users) {
        var accounts by remember { mutableStateOf(store.readAccounts()) }
        if (accounts.isEmpty()) {
            Text(stringResource(R.string.set_conn_no_accounts), fontSize = DsFont.Caption, color = theme.mutedColor)
        } else accounts.forEach { acc ->
            val isActive = acc.baseUrl == session.baseUrl && acc.username == session.username
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Lg)
                    .background(if (isActive) theme.accentPrimary.copy(.10f) else theme.searchBgColor)
                    .border(
                        BorderStroke(1.dp, if (isActive) theme.accentPrimary.copy(.35f) else theme.borderColor),
                        DsRadius.Lg
                    )
                    .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    MrmText(
                        acc.username, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true
                    )
                    // حسابِ فعال همان کارتِ بالای صفحه است؛ تکرارِ آدرسش این‌جا
                    // فقط شلوغی بود. حساب‌های دیگر آدرس می‌خواهند تا از هم
                    // شناخته شوند.
                    if (!isActive) MrmText(
                        acc.baseUrl, fontSize = DsFont.Caption, color = theme.mutedColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true
                    )
                }
                if (isActive) {
                    Box(
                        Modifier.clip(DsRadius.Sm).background(theme.accentPrimary.copy(.20f))
                            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)
                    ) {
                        Text(
                            stringResource(R.string.set_conn_active), fontSize = DsFont.Caption,
                            fontWeight = FontWeight.Bold, color = theme.inkColor
                        )
                    }
                } else {
                    Box(
                        Modifier.heightIn(min = 40.dp).clip(DsRadius.Sm).clickable {
                            store.setActive(acc); accounts = store.readAccounts(); onSwitchAccount(acc)
                        }.background(GlassGreen.copy(.16f)).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)
                    ) {
                        Text(
                            stringResource(R.string.set_conn_connect), fontSize = DsFont.Caption,
                            fontWeight = FontWeight.Bold, color = theme.successTextColor
                        )
                    }
                    Box(
                        Modifier.padding(DsSpacing.Md).size(24.dp).clip(DsRadius.Sm).clickable {
                            store.removeAccount(acc.baseUrl, acc.username); accounts = store.readAccounts()
                        }.background(GlassRed.copy(.12f)),
                        contentAlignment = Alignment.Center
                    ) { RoundedAppIcon(AppIcon.Delete, tint = GlassRed, size = 12.dp) }
                }
            }
        }
        SettingsActionRow(
            stringResource(R.string.set_conn_add),
            stringResource(R.string.set_conn_add_desc),
            AppIcon.UserAdd,
            theme.accentPrimary
        ) { onAddAccount() }
        Text(stringResource(R.string.set_conn_note), fontSize = DsFont.Caption, color = theme.mutedColor)
    }

    SettingsCard(stringResource(R.string.set_conn_test), AppIcon.CheckCircle, accent = GlassGreen) {
        val okTemplate = stringResource(R.string.set_conn_ok)

        Text(stringResource(R.string.set_conn_test_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        PGPrimaryButton(
            text = stringResource(
                if (testing) R.string.set_conn_testing else R.string.set_conn_test_btn
            ),
            enabled = !testing,
            onClick = {
                scope.launch {
                    testing = true
                    val result = runCatching { PanelApi.systemStats(session) }
                    testResult = result.fold(
                        onSuccess = { s ->
                            true to String.format(
                                okTemplate,
                                (s.uptimeSeconds / 86400L).toString(),
                                ((s.uptimeSeconds % 86400L) / 3600L).toString()
                            )
                        },
                        // تستِ اتصال: پیامِ دسته‌بندی‌شده جای «Connection error: <raw>» —
                        // همین‌جا «به پنل دسترسی پیدا نشد…» دقیقاً همان چیزی است که لازم است.
                        onFailure = { e ->
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            false to com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                        }
                    )
                    testing = false
                }
            }
        )
        testResult?.let { (ok, message) ->
            val color = if (ok) theme.successTextColor else GlassRed
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Lg)
                    .background(color.copy(.10f))
                    .border(BorderStroke(1.dp, color.copy(.30f)), DsRadius.Lg)
                    .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Mid),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                RoundedAppIcon(if (ok) AppIcon.CheckCircle else AppIcon.Warning, tint = color, size = 17.dp)
                Text(message, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = color)
            }
        }
    }
}

/**
 * خطِ فشردهٔ برچسب/مقدار برای کارتِ «سرورِ فعلی» — بدونِ جعبهٔ پس‌زمینه.
 *
 * [SettingsInfoRow] برای فرم‌های تنظیمات خوب است، ولی شش‌تایش روی هم در یک
 * کارت، صفحهٔ «پنلِ من» را به شش جعبهٔ تمام‌عرض تبدیل می‌کرد. این‌جا برچسب و
 * مقدار در یک خط‌اند و کارت نصفِ ارتفاعِ قبل را می‌گیرد.
 */
@Composable
private fun ConnectionInfoLine(
    label: String,
    value: String,
    copyable: Boolean = false,
    valueMaxLines: Int = 1
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Text(
            label, fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Bold,
            modifier = Modifier.width(92.dp)
        )
        MrmText(
            value, fontSize = DsFont.Body, fontWeight = FontWeight.Bold,
            maxLines = valueMaxLines, overflow = TextOverflow.Ellipsis, isTechnical = true,
            modifier = Modifier.weight(1f)
        )
        if (copyable) {
            PGIconButton(
                icon = { RoundedAppIcon(AppIcon.Copy, tint = theme.inkColor, size = 15.dp) },
                onClick = {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
                    com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.copied))
                },
                size = 40.dp
            )
        }
    }
}

/** کاربران: الگوی نام، قطع خودکار بدهکار، ساخت گروهی، خروجی CSV/JSON. */
@Composable
internal fun UsersSettingsSection(
    session: Session?,
    store: SessionStore,
    scope: CoroutineScope,
    monitoringSettings: MonitoringSettings,
    onMonitoringChange: (MonitoringSettings) -> Unit,
    onBulkCreate: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var pattern by remember { mutableStateOf(store.readUsernamePattern()) }
    fun savePattern(p: UsernamePattern) { pattern = p; store.saveUsernamePattern(p) }

    var exportBusy by remember { mutableStateOf(false) }
    var exportList by remember { mutableStateOf<List<Pair<String, List<com.mrm.pgmanager.data.model.PanelUser>>>?>(null) }
    val savedMsg = stringResource(R.string.set_usr_export_saved)
    val errorMsg = stringResource(R.string.set_usr_export_error)
    val failedMsg = stringResource(R.string.set_usr_export_failed)

    fun toast(msg: String, success: Boolean = true) {
        com.mrm.pgmanager.ui.feedback.AppFeedback.show(
            msg,
            if (success) com.mrm.pgmanager.ui.feedback.FeedbackTone.Success
            else com.mrm.pgmanager.ui.feedback.FeedbackTone.Error
        )
    }

    fun writeExport(uri: android.net.Uri?, payload: Pair<String, List<com.mrm.pgmanager.data.model.PanelUser>>?) {
        if (uri == null || payload == null) return
        scope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val out = context.contentResolver.openOutputStream(uri) ?: error("no stream")
                out.use {
                    it.write(
                        if (payload.first == "json")
                            com.mrm.pgmanager.utils.usersToJson(payload.second).toByteArray(Charsets.UTF_8)
                        else
                            com.mrm.pgmanager.utils.usersToCsv(payload.second).toByteArray(Charsets.UTF_8)
                    )
                }
            }.isSuccess
            withContext(Dispatchers.Main) { toast(if (ok) savedMsg else errorMsg, success = ok) }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val payload = exportList?.firstOrNull { it.first == "csv" }; exportList = null; writeExport(uri, payload)
    }
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = exportList?.firstOrNull { it.first == "json" }; exportList = null; writeExport(uri, payload)
    }

    fun exportTimestamp() =
        java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())

    fun startExport(format: String, launcher: (String) -> Unit) {
        if (session == null || exportBusy) return
        scope.launch {
            exportBusy = true
            val list = runCatching { PanelApi.users(session) }.getOrNull()
            exportBusy = false
            if (list == null) { toast(failedMsg, success = false); return@launch }
            exportList = listOf(format to list)
            launcher("mrm-users-${exportTimestamp()}.$format")
        }
    }

    SettingsCard(stringResource(R.string.set_usr_pattern), AppIcon.User) {
        Text(stringResource(R.string.set_usr_pattern_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(
                stringResource(R.string.set_usr_mode), fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold, color = theme.inkColor
            )
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.set_usr_random),
                    stringResource(R.string.set_usr_sequential)
                ),
                selectedIndex = if (pattern.sequential) 1 else 0
            ) { savePattern(pattern.copy(sequential = it == 1)) }
        }
        CompactGlassField(
            pattern.prefix,
            { v ->
                savePattern(
                    pattern.copy(
                        prefix = v.filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.take(24)
                    )
                )
            },
            stringResource(R.string.set_usr_prefix),
            leadingAppIcon = AppIcon.Edit,
            keyboardType = KeyboardType.Ascii,
            fieldHeight = 38.dp
        )
        if (pattern.sequential) {
            SettingsStepper(
                stringResource(R.string.set_usr_start_from),
                pattern.sequentialStart,
                stringResource(R.string.set_usr_unit_number),
                1..999000
            ) { savePattern(pattern.copy(sequentialStart = it)) }
        } else {
            SettingsStepper(
                stringResource(R.string.set_usr_digits),
                pattern.randomDigits,
                stringResource(R.string.set_usr_unit_digit),
                3..6
            ) { savePattern(pattern.copy(randomDigits = it)) }
        }
        Text(
            stringResource(
                R.string.set_usr_sample,
                if (pattern.sequential) pattern.sequentialName(0) else pattern.randomName()
            ),
            fontSize = DsFont.Caption, color = theme.accentTextColor, fontWeight = FontWeight.Bold
        )
    }

    SettingsCard(stringResource(R.string.set_usr_debtor_cut), AppIcon.Warning, accent = GlassRed) {
        Text(stringResource(R.string.set_usr_debtor_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        SettingsSwitchRow(
            stringResource(R.string.set_usr_debtor_switch),
            stringResource(R.string.set_usr_debtor_switch_desc),
            monitoringSettings.debtorAutoDisableEnabled
        ) { onMonitoringChange(monitoringSettings.copy(debtorAutoDisableEnabled = it)) }
        SettingsStepper(
            stringResource(R.string.set_usr_debtor_delay),
            monitoringSettings.debtorAutoDisableAfterHours,
            stringResource(R.string.set_usr_unit_hours),
            1..720,
            step = 1,
            enabled = monitoringSettings.debtorAutoDisableEnabled
        ) { onMonitoringChange(monitoringSettings.copy(debtorAutoDisableAfterHours = it)) }
        if (monitoringSettings.debtorAutoDisableEnabled) {
            Text(stringResource(R.string.set_usr_debtor_example), fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        // نمایش تعداد بدهکاران فعلی این پنل — readDebtors هر بار JSON پارس می‌کند،
        // پس داخل remember می‌ماند تا با هر recomposition (تپ استپر/تایپ) تکرار نشود.
        val debtorCount = remember(store, session?.baseUrl) {
            store.readDebtors().values.count { it.baseUrl == session?.baseUrl }
        }
        if (debtorCount > 0) {
            Text(
                stringResource(R.string.set_usr_debtor_count, debtorCount.toString()),
                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = GlassRed
            )
        }
    }

    SettingsCard(stringResource(R.string.set_usr_bulk), AppIcon.Users, accent = GlassGreen) {
        SettingsActionRow(
            stringResource(R.string.set_usr_bulk_action),
            stringResource(R.string.set_usr_bulk_desc),
            AppIcon.Users,
            GlassGreen
        ) { onBulkCreate() }
    }

    SettingsCard(stringResource(R.string.set_usr_export), AppIcon.Download, accent = theme.accentPrimary) {
        Text(stringResource(R.string.set_usr_export_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        SettingsActionRow(
            stringResource(if (exportBusy) R.string.set_usr_preparing else R.string.set_usr_export_csv),
            stringResource(R.string.set_usr_export_csv_desc),
            AppIcon.Download,
            GlassGreen
        ) { startExport("csv") { name -> csvLauncher.launch(name) } }
        SettingsActionRow(
            stringResource(if (exportBusy) R.string.set_usr_preparing else R.string.set_usr_export_json),
            stringResource(R.string.set_usr_export_json_desc),
            AppIcon.Download,
            theme.accentPrimary
        ) { startExport("json") { name -> jsonLauncher.launch(name) } }
    }
}

/** فاکتور: لوگو و نام فروشنده. */
@Composable
internal fun InvoiceSection(store: SessionStore, scope: CoroutineScope) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var invoiceLogoPath by remember { mutableStateOf(store.readInvoiceLogoPath()) }
    var invoiceLogoBitmap by remember(invoiceLogoPath) { mutableStateOf<Bitmap?>(null) }
    var invoiceSeller by remember { mutableStateOf(store.readInvoiceSeller()) }

    val logoPreview = stringResource(R.string.set_inv_logo_preview)
    val removedMsg = stringResource(R.string.set_inv_logo_removed)
    val savedMsg = stringResource(R.string.set_inv_logo_saved)
    val errorTemplate = stringResource(R.string.set_inv_logo_error)

    LaunchedEffect(invoiceLogoPath) {
        invoiceLogoBitmap = if (!invoiceLogoPath.isNullOrBlank()) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(invoiceLogoPath, opts)
            }.getOrNull()
        } else null
    }

    val invoiceLogoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                val logoFile = File(context.filesDir, "invoice_logo.png")
                runCatching {
                    val size = 400
                    // عبورِ اول فقط ابعاد را می‌خواند (بدون بارگذاری پیکسل‌ها)؛
                    // عکسِ دوربین می‌تواند ده‌ها مگابایت حافظه بگیرد و کرش OOM بدهد.
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(it)?.use { probe ->
                        BitmapFactory.decodeStream(probe, null, bounds)
                    }
                    val sample = com.mrm.pgmanager.utils.BitmapUtils.calculateInSampleSize(
                        bounds.outWidth, bounds.outHeight, size, size
                    )
                    // جریانِ اول مصرف شده، پس از URI دوباره باز می‌کنیم.
                    val original = context.contentResolver.openInputStream(it)?.use { input ->
                        BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    } ?: error("logo decode failed")
                    val scaled = Bitmap.createScaledBitmap(original, size, size, true)
                    FileOutputStream(logoFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
                    }
                    if (original !== scaled) original.recycle()
                    scaled.recycle()
                }.onSuccess {
                    withContext(Dispatchers.Main) {
                        store.saveInvoiceLogoPath(logoFile.absolutePath)
                        invoiceLogoPath = logoFile.absolutePath
                        com.mrm.pgmanager.ui.feedback.AppFeedback.success(savedMsg)
                    }
                }.onFailure { e ->
                    withContext(Dispatchers.Main) {
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                            String.format(errorTemplate, com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e, com.mrm.pgmanager.utils.ErrorOrigin.LOCAL)),
                            detail = com.mrm.pgmanager.utils.ApiErrorMapper.technical(e)
                        )
                    }
                }
            }
        }
    }

    SettingsCard(stringResource(R.string.set_inv_logo), AppIcon.Image, accent = theme.accentPrimary) {
        Text(stringResource(R.string.set_inv_logo_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        Box(
            Modifier.fillMaxWidth().clip(DsRadius.Xl)
                .background(if (theme.isDark) Color.White.copy(0.06f) else DsNeutral.BackgroundLight)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xl)
                .padding(DsSpacing.Xl),
            contentAlignment = Alignment.Center
        ) {
            val bmp = invoiceLogoBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = logoPreview,
                    modifier = Modifier.size(96.dp).clip(DsRadius.Xl),
                    contentScale = ContentScale.Fit
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    RoundedAppIcon(AppIcon.Image, tint = theme.mutedColor, size = 32.dp)
                    Text(stringResource(R.string.set_inv_no_logo), fontSize = DsFont.Caption, color = theme.mutedColor)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            PGPrimaryButton(
                text = stringResource(
                    if (invoiceLogoPath != null) R.string.set_inv_change_logo
                    else R.string.set_inv_pick_logo
                ),
                onClick = { invoiceLogoLauncher.launch("image/*") },
                modifier = Modifier.weight(1f),
                icon = AppIcon.Upload,
                compact = false
            )
            if (invoiceLogoPath != null) {
                Box(
                    Modifier.height(42.dp).width(42.dp).clip(DsRadius.Lg)
                        .background(GlassRed.copy(0.10f))
                        .border(BorderStroke(1.dp, GlassRed.copy(0.30f)), DsRadius.Lg)
                        .clickable {
                            store.clearInvoiceLogo()
                            invoiceLogoPath = null
                            com.mrm.pgmanager.ui.feedback.AppFeedback.success(removedMsg)
                        },
                    contentAlignment = Alignment.Center
                ) { RoundedAppIcon(AppIcon.Delete, tint = GlassRed, size = 18.dp) }
            }
        }
        Text(stringResource(R.string.set_inv_logo_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
    }

    SettingsCard(stringResource(R.string.set_inv_seller), AppIcon.Receipt) {
        Text(stringResource(R.string.set_inv_seller_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        CompactGlassField(
            value = invoiceSeller,
            onValueChange = { v ->
                invoiceSeller = v.take(40)
                store.saveInvoiceSeller(v)
            },
            placeholder = stringResource(R.string.set_inv_seller_hint),
            leadingAppIcon = AppIcon.Receipt,
            keyboardType = KeyboardType.Text
        )
    }
}

/**
 * پشتیبان‌گیری: پوشه، زمان‌بندی خودکار، رمزگذاری و عملیات دستی.
 *
 * `onRequestRestore` فایل انتخاب‌شده را به بالا پاس می‌دهد تا دیالوگِ
 * بازیابی در سطحِ صفحه باز شود (نه داخلِ محتوای اسکرول‌شونده).
 */
@Composable
internal fun BackupSection(
    store: SessionStore,
    scope: CoroutineScope,
    appVersion: String,
    onRequestRestore: (android.net.Uri) -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current

    var backupEnabled by remember { mutableStateOf(store.readBackupEnabled()) }
    var backupInterval by remember { mutableStateOf(store.readBackupIntervalHours()) }
    var backupKeep by remember { mutableStateOf(store.readBackupKeepCount()) }
    var backupPassword by remember { mutableStateOf(store.readBackupPassword()) }
    var backupFolderUri by remember { mutableStateOf(store.readBackupUri()) }
    var backupFolderName by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupLastMsg by remember { mutableStateOf(store.readLastBackupMessage()) }

    val pickFirstMsg = stringResource(R.string.set_bk_pick_first)
    val manualOkMsg = stringResource(R.string.set_bk_manual_ok)
    val autoOkMsg = stringResource(R.string.set_bk_auto_ok)
    val savedMsg = stringResource(R.string.set_bk_saved)
    val errorTemplate = stringResource(R.string.set_bk_error)
    val errorToastTemplate = stringResource(R.string.set_bk_error_toast)
    val cantCreate = stringResource(R.string.set_bk_cant_create)

    LaunchedEffect(backupFolderUri) {
        if (backupEnabled && !com.mrm.pgmanager.utils.backupDestinationReady(context, backupFolderUri)) {
            backupEnabled = false; store.saveBackupEnabled(false)
            com.mrm.pgmanager.work.BackupWorker.cancel(context)
            backupLastMsg = pickFirstMsg
        }
        backupFolderName = if (backupFolderUri != null) {
            val uri = android.net.Uri.parse(backupFolderUri)
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null, null, null
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
        } else null
    }

    val pickBackupDir = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: android.net.Uri? ->
        uri?.let {
            val takeFlags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            // بعضی providerها مجوزِ ماندگار نمی‌دهند و SecurityException پرتاب می‌کنند؛
            // بدون این محافظ کلِ اپ می‌بست، در حالی‌که پوشه بدون مجوز ماندگار هم
            // تا ری‌استارتِ بعدی قابلِ استفاده است.
            val granted = runCatching {
                context.contentResolver.takePersistableUriPermission(it, takeFlags)
            }.isSuccess
            store.saveBackupUri(it.toString())
            backupFolderUri = it.toString()
            if (!granted) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                    String.format(errorTemplate, context.getString(R.string.set_bk_cant_create))
                )
            }
        }
    }

    val pickRestoreFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? -> uri?.let { onRequestRestore(it) } }

    fun performBackup(manual: Boolean) {
        if (backupBusy) return
        val targetUri = backupFolderUri
        if (targetUri.isNullOrBlank()) {
            com.mrm.pgmanager.ui.feedback.AppFeedback.info(pickFirstMsg)
            return
        }
        backupBusy = true
        scope.launch(Dispatchers.IO) {
            // اگر نوشتن وسط کار شکست بخورد، سندِ خالی/ناقص در پوشه نماند.
            var createdDocUri: android.net.Uri? = null
            runCatching {
                val dirUri = android.net.Uri.parse(targetUri)
                val cr = context.contentResolver
                val name = com.mrm.pgmanager.utils.BackupManager.generateFileName()
                val docUri = android.provider.DocumentsContract.createDocument(
                    cr,
                    android.provider.DocumentsContract.buildDocumentUriUsingTree(
                        dirUri, android.provider.DocumentsContract.getTreeDocumentId(dirUri)
                    ),
                    "application/octet-stream",
                    name
                ) ?: throw Exception(cantCreate)
                createdDocUri = docUri
                // اگر جریان خروجی null شود نباید «موفق» گزارش شود: وگرنه یک سند
                // ۰ بایتی باقی می‌ماند و کاربر خیال می‌کند پشتیبان گرفته شده است.
                val os = cr.openOutputStream(docUri) ?: throw Exception(cantCreate)
                os.use { out ->
                    com.mrm.pgmanager.utils.BackupManager.createBackup(context, out, backupPassword, appVersion)
                }
                com.mrm.pgmanager.utils.BackupManager.pruneBackups(context, dirUri, backupKeep)
                store.saveBackupEnabled(backupEnabled)
                store.saveBackupIntervalHours(backupInterval)
                store.saveBackupKeepCount(backupKeep)
                store.saveBackupPassword(backupPassword)
                com.mrm.pgmanager.work.BackupWorker.schedule(
                    context, if (backupEnabled) backupInterval else 0
                )
            }.onSuccess {
                backupLastMsg = if (manual) manualOkMsg else autoOkMsg
                store.saveLastBackupAt(System.currentTimeMillis())
                store.saveLastBackupSuccess(true)
                store.saveLastBackupMessage(backupLastMsg)
                withContext(Dispatchers.Main) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.success(savedMsg)
                }
            }.onFailure { e ->
                // سندِ ساخته‌شده را پاک کن تا فایلِ ناقص/صفر بایتی در پوشه نماند.
                createdDocUri?.let { uri -> runCatching { context.contentResolver.delete(uri, null, null) } }
                backupLastMsg = String.format(errorTemplate, com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e, com.mrm.pgmanager.utils.ErrorOrigin.LOCAL))
                store.saveLastBackupSuccess(false)
                store.saveLastBackupMessage(backupLastMsg)
                withContext(Dispatchers.Main) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        String.format(errorToastTemplate, com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e, com.mrm.pgmanager.utils.ErrorOrigin.LOCAL)),
                        detail = com.mrm.pgmanager.utils.ApiErrorMapper.technical(e)
                    )
                }
            }
            withContext(Dispatchers.Main) { backupBusy = false }
        }
    }

    SettingsCard(stringResource(R.string.set_bk_folder), AppIcon.Folder) {
        Text(stringResource(R.string.set_bk_folder_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        val pickLabel = stringResource(R.string.set_bk_pick_folder)
        Box(
            Modifier.fillMaxWidth().height(44.dp).clip(DsRadius.Lg)
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                .clickable { pickBackupDir.launch(null) }
                .padding(horizontal = DsSpacing.FieldHorizontal),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                RoundedAppIcon(AppIcon.Folder, tint = theme.accentPrimary, size = 17.dp)
                Text(
                    backupFolderName ?: pickLabel,
                    fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Bold,
                    color = if (backupFolderName != null) theme.inkColor else theme.mutedColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (backupFolderUri != null) {
            Box(
                Modifier.padding(vertical = DsSpacing.Xs).fillMaxWidth().height(32.dp).clip(DsRadius.Sm).clickable {
                        store.saveBackupUri(null)
                        backupFolderUri = null
                        backupEnabled = false
                        store.saveBackupEnabled(false)
                        com.mrm.pgmanager.work.BackupWorker.cancel(context)
                    }
                    .background(GlassRed.copy(0.08f))
                    .border(BorderStroke(0.8.dp, GlassRed.copy(0.20f)), DsRadius.Sm)
                    .padding(horizontal = DsSpacing.Mid),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.set_bk_clear_folder), fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Bold, color = GlassRed
                )
            }
        }
    }

    SettingsCard(stringResource(R.string.set_bk_auto), AppIcon.Backup, accent = theme.accentPrimary) {
        Text(stringResource(R.string.set_bk_auto_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        Text(stringResource(if (com.mrm.pgmanager.utils.backupDestinationReady(context, backupFolderUri)) R.string.ux_backup_ready else R.string.ux_backup_not_ready), color = theme.mutedColor)
        Text(backupLastMsg.ifBlank { stringResource(R.string.ux_backup_never) }, color = theme.mutedColor)
        SettingsSwitchRow(stringResource(R.string.set_bk_auto_switch), null, backupEnabled) { v ->
            if (v && !com.mrm.pgmanager.utils.backupDestinationReady(context, backupFolderUri)) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.info(pickFirstMsg)
                pickBackupDir.launch(null)
                return@SettingsSwitchRow
            }
            backupEnabled = v
            store.saveBackupEnabled(v)
            com.mrm.pgmanager.work.BackupWorker.schedule(context, if (v) backupInterval else 0)
        }
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(
                stringResource(R.string.set_bk_interval), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                color = if (backupEnabled) theme.inkColor else theme.mutedColor
            )
            val values = listOf(6, 12, 24, 72, 168)
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.set_bk_int_6h),
                    stringResource(R.string.set_bk_int_12h),
                    stringResource(R.string.set_bk_int_daily),
                    stringResource(R.string.set_bk_int_3d),
                    stringResource(R.string.set_bk_int_weekly)
                ),
                selectedIndex = if (backupEnabled) values.indexOf(backupInterval).coerceAtLeast(0) else 0,
                enabled = backupEnabled
            ) { i ->
                backupInterval = values[i]
                store.saveBackupIntervalHours(backupInterval)
                com.mrm.pgmanager.work.BackupWorker.schedule(context, backupInterval)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(
                stringResource(R.string.set_bk_keep), fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold, color = theme.inkColor
            )
            val keepValues = listOf(3, 5, 7, 14, 30)
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.set_bk_keep_3),
                    stringResource(R.string.set_bk_keep_5),
                    stringResource(R.string.set_bk_keep_7),
                    stringResource(R.string.set_bk_keep_14),
                    stringResource(R.string.set_bk_keep_30)
                ),
                selectedIndex = keepValues.indexOf(backupKeep).takeIf { it >= 0 } ?: 2
            ) { i ->
                backupKeep = keepValues[i]
                store.saveBackupKeepCount(backupKeep)
            }
            Text(stringResource(R.string.set_bk_keep_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        }
    }

    SettingsCard(stringResource(R.string.set_bk_encryption), AppIcon.Lock, accent = GlassGreen) {
        Text(stringResource(R.string.set_bk_enc_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        CompactGlassField(
            value = backupPassword,
            onValueChange = { value -> backupPassword = value; store.saveBackupPassword(value) },
            placeholder = stringResource(R.string.set_bk_password),
            leadingAppIcon = AppIcon.Lock,
            keyboardType = KeyboardType.Password
        )
        // بکاپ بدون رمز شامل توکن‌های ورود به پنل‌هاست؛ هشدار صریح بده.
        if (backupPassword.isBlank()) {
            Text(
                stringResource(R.string.set_bk_warn_plain), fontSize = DsFont.Caption,
                color = GlassRed, fontWeight = FontWeight.Bold
            )
        }
    }

    SettingsCard(stringResource(R.string.set_bk_ops), AppIcon.Settings) {
        if (backupLastMsg.isNotBlank()) {
            Text(backupLastMsg, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
            PGPrimaryButton(
                text = stringResource(R.string.set_bk_manual),
                onClick = { performBackup(manual = true) },
                modifier = Modifier.weight(1f),
                enabled = !backupBusy,
                loading = backupBusy,
                icon = AppIcon.Backup,
                compact = false
            )
            PGSecondaryButton(
                text = stringResource(R.string.set_bk_restore_file),
                onClick = { pickRestoreFile.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f),
                icon = AppIcon.Restore,
                compact = false
            )
        }
        val lastAt = store.readLastBackupAt()
        if (lastAt > 0L) {
            val sdf = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US)
            Text(
                stringResource(R.string.ux_backup_last_success, sdf.format(java.util.Date(lastAt))),
                fontSize = DsFont.Caption, color = theme.mutedColor
            )
        }
    }
}
