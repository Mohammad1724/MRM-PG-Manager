package com.mrm.pgmanager.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mrm.pgmanager.ui.designsystem.DsFont
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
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
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.mrm.pgmanager.ui.dialogs.SegmentedControl
import com.mrm.pgmanager.ui.dialogs.SettingsActionRow
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsInfoRow
import com.mrm.pgmanager.ui.dialogs.SettingsStepper
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var testing by remember(session) { mutableStateOf(false) }
    var testResult by remember(session) { mutableStateOf<Pair<Boolean, String>?>(null) }

    if (session == null) {
        SettingsCard(stringResource(R.string.set_conn_panel), AppIcon.Wifi) {
            Text(
                stringResource(R.string.set_conn_login_first),
                fontSize = DsFont.Caption, color = theme.mutedColor
            )
        }
        return
    }

    SettingsCard(stringResource(R.string.set_conn_current), AppIcon.Server) {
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
        var accounts by remember(session) { mutableStateOf(store.readAccounts()) }
        var pendingDeleteAccount by remember { mutableStateOf<Session?>(null) }
        if (accounts.isEmpty()) {
            Text(stringResource(R.string.set_conn_no_accounts), fontSize = DsFont.Caption, color = theme.mutedColor)
        } else accounts.forEach { acc ->
            val isActive = acc.sameAccountAs(session)
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Md)
                    .background(if (isActive) theme.accentPrimary.copy(.10f) else theme.searchBgColor)
                    .border(
                        BorderStroke(1.dp, if (isActive) theme.accentPrimary.copy(.35f) else theme.borderColor),
                        DsRadius.Md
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
                    // Same name saved with both credential kinds: label which
                    // is which, or the two rows are indistinguishable.
                    if (accounts.any { it.baseUrl == acc.baseUrl && it.username == acc.username && it.isApiKey != acc.isApiKey }) {
                        Text(
                            stringResource(if (acc.isApiKey) R.string.login_mode_api_key else R.string.login_mode_password),
                            fontSize = DsFont.Caption, color = theme.mutedColor
                        )
                    }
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
                        Modifier.heightIn(min = 48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) {
                            // No store write here: onSwitchAccount may first
                            // ask to discard an unsaved panel draft, and
                            // cancelling that must leave the active account
                            // untouched. The confirmed switch writes it.
                            onSwitchAccount(acc)
                        }.background(theme.accentPrimary.copy(.16f)).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)
                    ) {
                        Text(
                            stringResource(R.string.set_conn_connect), fontSize = DsFont.Caption,
                            fontWeight = FontWeight.Bold, color = theme.accentTextColor
                        )
                    }
                    // فاصلهٔ اضافه از «اتصال» تا حذف با لمس اشتباه کنارش فعال نشود؛
                    // خود حذف هم اول تأیید می‌خواهد.
                    Spacer(Modifier.width(DsSpacing.Sm))
                    val deleteAccountLabel = stringResource(R.string.set_conn_delete_account)
                    Box(
                        Modifier.size(48.dp).clip(DsRadius.Sm)
                            .semantics {
                                role = Role.Button
                                contentDescription = deleteAccountLabel
                            }
                            .clickable(role = Role.Button) { pendingDeleteAccount = acc }
                            .background(GlassRed.copy(.12f)),
                        contentAlignment = Alignment.Center
                    ) { RoundedAppIcon(AppIcon.Delete, tint = theme.dangerTextColor, size = 18.dp) }
                }
            }
        }
        SettingsActionRow(
            stringResource(R.string.set_conn_add),
            stringResource(R.string.set_conn_add_desc),
            AppIcon.UserAdd,
            theme.accentPrimary
        ) { onAddAccount() }
        pendingDeleteAccount?.let { acc ->
            ConfirmActionDialog(
                title = stringResource(R.string.set_conn_delete_account),
                message = stringResource(R.string.set_conn_delete_account_msg, acc.username, acc.baseUrl),
                confirmLabel = stringResource(R.string.set_conn_delete_account),
                danger = true,
                onDismiss = { pendingDeleteAccount = null },
                onConfirm = {
                    pendingDeleteAccount = null
                    if (store.removeAccount(acc)) {
                        // Its cache/notifications must not outlive the account.
                        com.mrm.pgmanager.utils.SessionCleanup.afterAccountDeleted(context, store, acc)
                    }
                    accounts = store.readAccounts()
                }
            )
        }
    }

    SettingsCard(stringResource(R.string.set_conn_test), AppIcon.CheckCircle) {
        val okTemplate = stringResource(R.string.set_conn_ok)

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
            val color = if (ok) theme.successTextColor else theme.dangerTextColor
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Md)
                    .background(color.copy(.10f))
                    .border(BorderStroke(1.dp, color.copy(.30f)), DsRadius.Md)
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
                size = 48.dp,
                contentDescription = stringResource(R.string.a11y_copy_value, label)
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
    uiPrefs: com.mrm.pgmanager.data.model.UiPrefs = com.mrm.pgmanager.data.model.UiPrefs(),
    onUiPrefsChange: (com.mrm.pgmanager.data.model.UiPrefs) -> Unit = {},
    onBulkCreate: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var pattern by remember { mutableStateOf(store.readUsernamePattern()) }
    fun savePattern(p: UsernamePattern) { pattern = p; store.saveUsernamePattern(p) }

    var exportBusyFormat by remember { mutableStateOf<String?>(null) }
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
        if (uri == null || payload == null) { exportBusyFormat = null; return }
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
            withContext(Dispatchers.Main) {
                exportBusyFormat = null
                toast(if (ok) savedMsg else errorMsg, success = ok)
            }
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
        if (session == null || exportBusyFormat != null) return
        scope.launch {
            exportBusyFormat = format
            val list = runCatching { PanelApi.users(session, loadSub = format == "json") }.getOrNull()
            if (list == null) {
                exportBusyFormat = null
                toast(failedMsg, success = false); return@launch
            }
            // The JSON warning promises subscription URLs; if the panel
            // returned none for some users, refuse instead of writing
            // a file full of empty links.
            if (format == "json") {
                val missing = com.mrm.pgmanager.utils.usersMissingSubscriptionUrl(list)
                if (missing.isNotEmpty()) {
                    exportBusyFormat = null
                    toast(
                        context.getString(R.string.us_export_sub_missing, missing.size),
                        success = false
                    )
                    return@launch
                }
            }
            exportList = listOf(format to list)
            launcher("mrm-users-${exportTimestamp()}.$format")
        }
    }

    SettingsCard(stringResource(R.string.set_usr_pattern), AppIcon.User) {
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
            fieldHeight = 38.dp,
            forceLtrText = true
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
        val sampleDigits = remember(pattern.randomDigits) { pattern.randomName().substringAfterLast('-') }
        val sampleName = if (pattern.sequential) pattern.sequentialName(0) else "${pattern.effectivePrefix}-$sampleDigits"
        Text(
            stringResource(
                R.string.set_usr_sample,
                sampleName
            ),
            fontSize = DsFont.Caption, color = theme.accentTextColor, fontWeight = FontWeight.Bold
        )
    }

    SettingsCard(stringResource(R.string.set_usr_debtor_cut), AppIcon.Money, accent = GlassAmber) {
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
        val debtorCount = remember(store, session?.baseUrl, session?.username) {
            val current = session
            if (current == null) 0
            else store.readDebtors().values.count { it.belongsToAdmin(current.baseUrl, current.username) }
        }
        if (debtorCount > 0) {
            Text(
                stringResource(R.string.set_usr_debtor_count, debtorCount.toString()),
                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.warningTextColor
            )
        }
    }

    SettingsCard(stringResource(R.string.set_poolland_title), AppIcon.Money, accent = GlassAmber) {
        SettingsSwitchRow(
            stringResource(R.string.set_poolland_auto_record),
            stringResource(R.string.set_poolland_auto_record_desc),
            uiPrefs.poollandAutoRecordSales
        ) { onUiPrefsChange(uiPrefs.copy(poollandAutoRecordSales = it)) }
    }

    run {
        SettingsActionRow(
            stringResource(R.string.set_usr_bulk_action),
            stringResource(R.string.set_usr_bulk_desc),
            AppIcon.Users,
            theme.accentPrimary
        ) { onBulkCreate() }
    }

    SettingsCard(stringResource(R.string.set_usr_export), AppIcon.Download, accent = theme.accentPrimary) {
        Text(stringResource(R.string.set_usr_export_json_warning), fontSize = DsFont.Caption, color = theme.dangerTextColor, fontWeight = FontWeight.Bold)
        SettingsActionRow(
            stringResource(if (exportBusyFormat == "csv") R.string.set_usr_preparing else R.string.set_usr_export_csv),
            stringResource(R.string.set_usr_export_csv_desc),
            AppIcon.Download,
            theme.accentPrimary,
            enabled = session != null && exportBusyFormat == null
        ) { startExport("csv") { name -> csvLauncher.launch(name) } }
        SettingsActionRow(
            stringResource(if (exportBusyFormat == "json") R.string.set_usr_preparing else R.string.set_usr_export_json),
            stringResource(R.string.set_usr_export_json_desc),
            AppIcon.Download,
            theme.accentPrimary,
            enabled = session != null && exportBusyFormat == null
        ) { startExport("json") { name -> jsonLauncher.launch(name) } }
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
    onRequestRestore: (android.net.Uri) -> Unit,
    /**
     * Authentication gate for changing/removing the backup password.
     * Null = real biometric/device-credential prompt (see
     * [authenticateBackupPasswordChange]); tests inject a fake.
     */
    onAuthenticatePasswordChange: ((onSuccess: () -> Unit) -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current

    var backupEnabled by remember { mutableStateOf(store.readBackupEnabled()) }
    var backupInterval by remember { mutableStateOf(store.readBackupIntervalHours()) }
    var backupKeep by remember { mutableStateOf(store.readBackupKeepCount()) }
    // Only whether a password is saved — never its value. The field used
    // to be prefilled with the saved password, so anyone holding the
    // unlocked phone could reveal it with the eye toggle, no auth.
    var hasSavedBackupPassword by remember { mutableStateOf(store.readBackupPassword().isNotBlank()) }
    var backupPassword by remember { mutableStateOf("") }
    var backupPasswordConfirm by remember { mutableStateOf("") }
    var showBackupPassword by remember { mutableStateOf(false) }
    var showClearFolderConfirm by remember { mutableStateOf(false) }
    var backupFolderUri by remember { mutableStateOf(store.readBackupUri()) }
    var backupFolderName by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    // Plain (unencrypted) backups contain panel tokens: creating one,
    // enabling automatic plain backups, or stripping the password
    // while automatic backup is on all need an explicit confirm --
    // the passive warning text in the encryption card was too easy
    // to miss at the moment the file is written.
    var pendingPlainAction by remember { mutableStateOf<String?>(null) }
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

    fun performBackup(manual: Boolean, confirmedPlain: Boolean = false) {
        if (backupBusy) return
        // A typed-but-unsaved password must not silently fall back to the
        // old (or no) password: the file would not be encrypted with what
        // the field shows. Save it first (auth + confirm), then back up.
        if (backupPassword.isNotBlank()) {
            com.mrm.pgmanager.ui.feedback.AppFeedback.info(
                context.getString(R.string.set_bk_password_unsaved)
            )
            return
        }
        val targetUri = backupFolderUri
        if (targetUri.isNullOrBlank()) {
            com.mrm.pgmanager.ui.feedback.AppFeedback.info(pickFirstMsg)
            return
        }
        if (!confirmedPlain && store.readBackupPassword().isBlank()) {
            pendingPlainAction = "manual"
            return
        }
        backupBusy = true
        // Snapshot what this backup uses; settings changed while it runs are
        // already persisted by their own handlers and must not be reverted
        // by completion writing back values captured earlier.
        val passwordSnapshot = store.readBackupPassword()
        val keepSnapshot = backupKeep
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
                    com.mrm.pgmanager.utils.BackupManager.createBackup(context, out, passwordSnapshot, appVersion)
                }
                com.mrm.pgmanager.utils.BackupManager.pruneBackups(
                    context, dirUri, keepSnapshot,
                    protectDocId = runCatching {
                        android.provider.DocumentsContract.getDocumentId(docUri)
                    }.getOrNull()
                )
                // No settings re-save / reschedule here: enabled/interval/
                // keep/password persist at change time (password only via
                // its explicit Save), so completion cannot revert a change
                // made while the backup was running.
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
        val pickLabel = stringResource(R.string.set_bk_pick_folder)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                .clickable(role = Role.Button) { pickBackupDir.launch(null) }
                .padding(horizontal = DsSpacing.FieldHorizontal),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                RoundedAppIcon(AppIcon.Folder, tint = theme.accentTextColor, size = 17.dp)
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
                Modifier.padding(vertical = DsSpacing.Xs).fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) {
                        showClearFolderConfirm = true
                    }
                    .background(GlassRed.copy(0.08f))
                    .border(BorderStroke(0.8.dp, GlassRed.copy(0.20f)), DsRadius.Sm)
                    .padding(horizontal = DsSpacing.Mid),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.set_bk_clear_folder), fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Bold, color = theme.dangerTextColor
                )
            }
        }
        if (showClearFolderConfirm) {
            ConfirmActionDialog(
                title = stringResource(R.string.set_bk_clear_folder),
                message = stringResource(R.string.set_bk_clear_folder_msg),
                confirmLabel = stringResource(R.string.set_bk_clear_folder),
                danger = true,
                onDismiss = { showClearFolderConfirm = false },
                onConfirm = {
                    showClearFolderConfirm = false
                    store.saveBackupUri(null)
                    backupFolderUri = null
                    backupEnabled = false
                    store.saveBackupEnabled(false)
                    com.mrm.pgmanager.work.BackupWorker.cancel(context)
                }
            )
        }
    }

    SettingsCard(stringResource(R.string.set_bk_auto), AppIcon.Backup, accent = theme.accentPrimary) {
        Text(stringResource(if (com.mrm.pgmanager.utils.backupDestinationReady(context, backupFolderUri)) R.string.ux_backup_ready else R.string.ux_backup_not_ready), fontSize = DsFont.Caption, color = theme.mutedColor)
        Text(backupLastMsg.ifBlank { stringResource(R.string.ux_backup_never) }, fontSize = DsFont.Caption, color = theme.mutedColor)
        SettingsSwitchRow(stringResource(R.string.set_bk_auto_switch), null, backupEnabled) { v ->
            if (v && !com.mrm.pgmanager.utils.backupDestinationReady(context, backupFolderUri)) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.info(pickFirstMsg)
                pickBackupDir.launch(null)
                return@SettingsSwitchRow
            }
            if (v && !hasSavedBackupPassword) {
                pendingPlainAction = "auto"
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
                selectedIndex = values.indexOf(backupInterval),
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
                selectedIndex = keepValues.indexOf(backupKeep)
            ) { i ->
                backupKeep = keepValues[i]
                store.saveBackupKeepCount(backupKeep)
            }
        }
    }

    SettingsCard(stringResource(R.string.set_bk_encryption), AppIcon.Lock) {
        Text(stringResource(R.string.set_bk_enc_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Box(Modifier.weight(1f)) {
                CompactGlassField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it },
                    placeholder = stringResource(R.string.set_bk_password),
                    leadingAppIcon = AppIcon.Lock,
                    keyboardType = if (showBackupPassword) KeyboardType.Text else KeyboardType.Password,
                    forceLtrText = true
                )
            }
            PGIconButton(
                icon = { com.mrm.pgmanager.ui.components.PasswordEyeIcon(visible = showBackupPassword) },
                onClick = { showBackupPassword = !showBackupPassword },
                size = 48.dp,
                contentDescription = stringResource(
                    if (showBackupPassword) R.string.cc_hide_password else R.string.cc_show_password
                )
            )
        }
        // Confirm field for a new/changed password: a typo here would make
        // every future backup unrestorable, discovered only at restore time.
        if (backupPassword.isNotBlank()) {
            CompactGlassField(
                value = backupPasswordConfirm,
                onValueChange = { backupPasswordConfirm = it },
                placeholder = stringResource(R.string.set_bk_password_confirm),
                leadingAppIcon = AppIcon.Lock,
                keyboardType = if (showBackupPassword) KeyboardType.Text else KeyboardType.Password,
                forceLtrText = true
            )
            if (backupPasswordConfirm != backupPassword) {
                Text(
                    stringResource(R.string.set_bk_password_mismatch),
                    fontSize = DsFont.Caption, color = theme.dangerTextColor, fontWeight = FontWeight.Bold
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    when {
                        backupPassword.isNotBlank() -> R.string.set_bk_password_unsaved
                        hasSavedBackupPassword -> R.string.set_bk_enc_active
                        else -> R.string.set_bk_enc_inactive
                    }
                ),
                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                color = if (hasSavedBackupPassword && backupPassword.isBlank())
                    theme.successTextColor else theme.dangerTextColor,
                modifier = Modifier.weight(1f)
            )
            // Changing or removing the password requires authentication,
            // same as the app lock: an unlocked phone in someone else's
            // hand must not re-encrypt future backups to a known password
            // (or strip encryption so tokens land in a plain file).
            if (hasSavedBackupPassword && backupPassword.isBlank()) {
                com.mrm.pgmanager.ui.components.PGTextButton(
                    text = stringResource(R.string.set_bk_password_remove),
                    onClick = {
                        authenticateBackupPasswordChange(context, onAuthenticatePasswordChange) {
                            if (backupEnabled) {
                                // Future automatic backups would be plain.
                                pendingPlainAction = "remove_password"
                            } else {
                                store.saveBackupPassword("")
                                hasSavedBackupPassword = false
                                backupPasswordConfirm = ""
                                showBackupPassword = false
                            }
                        }
                    }
                )
            }
            com.mrm.pgmanager.ui.components.PGTextButton(
                text = stringResource(R.string.set_bk_password_save),
                onClick = {
                    val newPassword = backupPassword
                    authenticateBackupPasswordChange(context, onAuthenticatePasswordChange) {
                        store.saveBackupPassword(newPassword)
                        hasSavedBackupPassword = newPassword.isNotBlank()
                        backupPassword = ""
                        backupPasswordConfirm = ""
                        showBackupPassword = false
                    }
                },
                enabled = backupPassword.isNotBlank() && backupPasswordConfirm == backupPassword
            )
        }
        // بکاپ بدون رمز شامل توکن‌های ورود به پنل‌هاست؛ هشدار صریح بده.
        if (!hasSavedBackupPassword) {
            Text(
                stringResource(R.string.set_bk_warn_plain), fontSize = DsFont.Caption,
                color = theme.dangerTextColor, fontWeight = FontWeight.Bold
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
                enabled = !backupBusy,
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

    pendingPlainAction?.let { action ->
        ConfirmActionDialog(
            title = stringResource(R.string.set_bk_plain_confirm_title),
            message = stringResource(R.string.set_bk_plain_confirm_msg),
            confirmLabel = stringResource(R.string.set_bk_plain_confirm_action),
            danger = true,
            onDismiss = { pendingPlainAction = null },
            onConfirm = {
                pendingPlainAction = null
                when (action) {
                    "manual" -> performBackup(manual = true, confirmedPlain = true)
                    "auto" -> {
                        backupEnabled = true
                        store.saveBackupEnabled(true)
                        com.mrm.pgmanager.work.BackupWorker.schedule(context, backupInterval)
                    }
                    "remove_password" -> {
                        store.saveBackupPassword("")
                        hasSavedBackupPassword = false
                        backupPasswordConfirm = ""
                        showBackupPassword = false
                    }
                }
            }
        )
    }
}

/**
 * Gate for backup-password change/removal. When the device has an
 * enrolled biometric/device credential, require it (same prompt family
 * as the app lock); a device with no credential at all has nothing to
 * authenticate with, so the change proceeds rather than locking the
 * user out of encryption forever. Cancellation/failure = no change.
 */
private fun authenticateBackupPasswordChange(
    context: android.content.Context,
    injected: ((onSuccess: () -> Unit) -> Unit)?,
    onSuccess: () -> Unit
) {
    if (injected != null) {
        injected(onSuccess)
        return
    }
    val canAuthenticate = androidx.biometric.BiometricManager.from(context)
        .canAuthenticate(
            com.mrm.pgmanager.utils.BackupManager.appLockAuthenticators(
                android.os.Build.VERSION.SDK_INT
            )
        ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    val activity = context as? androidx.fragment.app.FragmentActivity
    when {
        !canAuthenticate -> onSuccess()
        activity != null -> com.mrm.pgmanager.authenticateBiometric(
            activity = activity,
            title = context.getString(R.string.bio_backup_password_title),
            subtitle = context.getString(R.string.bio_backup_password_subtitle),
            onSuccess = onSuccess,
            onError = {
                com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                    context.getString(R.string.bio_backup_password_failed)
                )
            }
        )
        else -> com.mrm.pgmanager.ui.feedback.AppFeedback.error(
            context.getString(R.string.bio_backup_password_failed)
        )
    }
}
