package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.BackupManager
import com.mrm.pgmanager.utils.BackupFileException
import com.mrm.pgmanager.utils.BackupFileError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * دیالوگ بازیابی پشتیبان.
 *
 * از دیالوگِ تنظیماتِ قدیمی (که حذف شد) جدا شد تا هم در صفحهٔ تنظیمات و هم در صفحهٔ ورود
 * (پیش از لاگین) قابل استفاده باشد. فایل قبلاً توسط BackupSection انتخاب
 * شده و اینجا فقط بازرسی و بازیابی می‌شود.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun RestoreBackupDialog(
    uri: android.net.Uri,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
    /**
     * پس از بازیابیِ موفق صدا زده می‌شود تا stateهای درون‌حافظه‌ایِ میزبان
     * (تم/تنظیمات/قفل/…) بلافاصله از روی prefs تازه شوند و کاربر مجبور به
     * ری‌استارتِ دستیِ اپ نباشد.
     */
    onRestored: () -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current

    var preview by remember { mutableStateOf<BackupManager.BackupInfo?>(null) }
    var needsPassword by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }
    var restoreAccounts by remember { mutableStateOf(true) }
    var restoreDebtors by remember { mutableStateOf(true) }
    var restoreSettings by remember { mutableStateOf(true) }
    var restoreInvoice by remember { mutableStateOf(true) }
    var restoring by remember { mutableStateOf(false) }
    var inspecting by remember(uri) { mutableStateOf(true) }
    var inspectionFailed by remember(uri) { mutableStateOf(false) }
    var resultIsError by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    val pickOneMsg = stringResource(R.string.set_rs_pick_one)
    val okToast = stringResource(R.string.set_rs_ok_toast)
    val doneTemplate = stringResource(R.string.set_rs_done)
    val errorTemplate = stringResource(R.string.set_bk_error)
    val cantOpen = stringResource(R.string.set_bk_cant_open)

    // خواندن و رمزگشایی روی IO؛ هر خطا به‌معنیِ «نیاز به رمز» نیست.
    LaunchedEffect(uri) {
        preview = null
        result = null
        needsPassword = false
        passwordInput = ""
        inspecting = true
        inspectionFailed = false
        try {
            preview = withContext(Dispatchers.IO) {
                val ins = context.contentResolver.openInputStream(uri) ?: throw Exception(cantOpen)
                ins.use { BackupManager.inspect(context, it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            needsPassword = e is BackupFileException && e.reason == BackupFileError.PASSWORD_REQUIRED
            inspectionFailed = !needsPassword
            if (inspectionFailed) {
                resultIsError = true
                result = String.format(errorTemplate, com.mrm.pgmanager.utils.ApiErrorMapper.friendly(
                    context, e, com.mrm.pgmanager.utils.ErrorOrigin.LOCAL
                ))
            }
        } finally {
            inspecting = false
        }
    }

    val sheetState = rememberAppSheetState()
    AppModalBottomSheet(
        onDismissRequest = { if (!restoring) onDismiss() }, sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor, tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } }
    ) {
        Box(
            // verticalScroll روی ریشه: کشیدن از بدنهٔ شیت از پلِ اسکرولِ
            // تودرتوی موتور می‌گذرد و شیت را می‌بندد؛ بدون آن فقط
            // دستگیره درگ می‌شد.
            Modifier.fillMaxWidth().paneTitle(stringResource(R.string.set_rs_title))
                .navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
                .padding(DsSpacing.Dialog)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                Text(
                    stringResource(R.string.set_rs_title), fontSize = DsFont.Headline,
                    fontWeight = FontWeight.ExtraBold, color = theme.inkColor
                )

                val info = preview
                if (info != null) {
                    val sdf = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US)
                    Column(
                        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                            .padding(DsSpacing.Mid),
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                    ) {
                        Text(
                            stringResource(R.string.set_rs_file_info), fontSize = DsFont.Caption,
                            fontWeight = FontWeight.Bold, color = theme.mutedColor
                        )
                        Text(
                            stringResource(R.string.set_rs_created, sdf.format(java.util.Date(info.createdAt))),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        Text(
                            stringResource(R.string.set_rs_appver, info.appVersion.ifBlank { "-" }),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        Text(
                            stringResource(R.string.set_rs_accounts_n, info.accountsCount.toString()),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        Text(
                            stringResource(R.string.set_rs_debtors_n, info.debtorsCount.toString()),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        if (info.sellerName.isNotBlank()) {
                            Text(
                                stringResource(R.string.set_rs_seller, info.sellerName),
                                fontSize = DsFont.Caption, color = theme.inkColor
                            )
                        }
                        if (info.hasLogo) {
                            Text(stringResource(R.string.set_rs_has_logo), fontSize = DsFont.Caption, color = theme.inkColor)
                        }
                        if (info.encrypted) {
                            Text(
                                stringResource(R.string.set_rs_encrypted), fontSize = DsFont.Caption,
                                color = theme.successTextColor, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Text(stringResource(R.string.set_rs_selected), fontSize = DsFont.Caption, color = theme.mutedColor)
                }

                if (needsPassword) {
                    CompactGlassField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        placeholder = stringResource(R.string.set_rs_password),
                        leadingAppIcon = AppIcon.Lock,
                        keyboardType = KeyboardType.Password
                    )
                }

                Text(
                    stringResource(R.string.set_rs_choose), fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Bold, color = theme.inkColor
                )
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    RestoreCheckRow(stringResource(R.string.set_rs_accounts), restoreAccounts) { restoreAccounts = it }
                    RestoreCheckRow(stringResource(R.string.set_rs_debtors), restoreDebtors) { restoreDebtors = it }
                    RestoreCheckRow(stringResource(R.string.set_rs_settings), restoreSettings) { restoreSettings = it }
                    RestoreCheckRow(stringResource(R.string.set_rs_invoice), restoreInvoice) { restoreInvoice = it }
                }

                result?.let {
                    Text(it, fontSize = DsFont.Caption, color = if (resultIsError) com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger else theme.successTextColor, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (!restoring) {
                            PGSecondaryButton(
                                stringResource(R.string.set_rs_cancel),
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Box(
                                Modifier.fillMaxWidth().height(52.dp).clip(DsRadius.Xxl)
                                    .background(theme.searchBgColor.copy(0.5f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    stringResource(R.string.set_rs_cancel),
                                    color = theme.mutedColor.copy(0.5f),
                                    fontWeight = FontWeight.Bold, fontSize = DsFont.Base
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        PGPrimaryButton(
                            text = stringResource(R.string.set_rs_restore),
                            enabled = !restoring && !inspecting && !inspectionFailed,
                            loading = restoring,
                            icon = AppIcon.Restore,
                            onClick = {
                                if (!restoreAccounts && !restoreDebtors && !restoreSettings && !restoreInvoice) {
                                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(pickOneMsg)
                                    return@PGPrimaryButton
                                }
                                restoring = true
                                scope.launch(Dispatchers.IO) {
                                    runCatching {
                                        context.contentResolver.openInputStream(uri)?.use { ins ->
                                            BackupManager.restoreBackup(
                                                context, ins, passwordInput,
                                                restoreAccounts = restoreAccounts,
                                                restoreDebtors = restoreDebtors,
                                                restoreSettings = restoreSettings,
                                                restoreInvoice = restoreInvoice
                                            )
                                        } ?: throw Exception(cantOpen)
                                    }.onSuccess { (_, msg) ->
                                        withContext(Dispatchers.Main) {
                                            resultIsError = false
                                            result = String.format(doneTemplate, msg)
                                            preview = null
                                            restoring = false
                                            com.mrm.pgmanager.ui.feedback.AppFeedback.success(okToast)
                                            onRestored()
                                        }
                                    }.onFailure { e ->
                                        if (e is CancellationException) throw e
                                        withContext(Dispatchers.Main) {
                                            resultIsError = true
                                            result = String.format(errorTemplate, com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e, com.mrm.pgmanager.utils.ErrorOrigin.LOCAL))
                                            restoring = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/** ردیفِ تیک‌دار برای انتخابِ بخش‌های بازیابی. */
@Composable
private fun RestoreCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        CheckboxIcon(selected = checked, onToggle = { onCheckedChange(!checked) })
        Text(label, fontSize = DsFont.Caption, color = theme.inkColor, fontWeight = FontWeight.Bold)
    }
}
