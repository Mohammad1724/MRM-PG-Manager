package com.mrm.pgmanager.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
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
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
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
/**
 * Everything the user confirmed, frozen at confirm time. The old flow
 * read the checkbox/password state inside the IO coroutine after the
 * biometric prompt, and re-opened the URI at restore time -- inputs
 * (or the file itself) changed during the prompt were restored instead
 * of what was previewed and confirmed.
 */
private data class RestoreSnapshot(
    val password: String,
    val accounts: Boolean,
    val debtors: Boolean,
    val settings: Boolean,
    val preview: BackupManager.BackupInfo?
)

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
    var restoring by remember { mutableStateOf(false) }
    // True while the biometric prompt for a lock change is up: inputs
    // are frozen so what was confirmed is what gets restored.
    var authenticating by remember { mutableStateOf(false) }
    var restoredDone by remember { mutableStateOf(false) }
    var confirmOpen by remember { mutableStateOf(false) }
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
        restoredDone = false
        confirmOpen = false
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

    val lockChangeFailedMsg = stringResource(R.string.bio_lock_change_failed)
    val bioLockTitle = stringResource(R.string.bio_lock_title)
    val bioLockSubtitle = stringResource(R.string.bio_lock_subtitle)
    val fileChangedMsg = stringResource(R.string.set_rs_file_changed)

    fun doRestore(snapshot: RestoreSnapshot, allowLockChange: Boolean) {
        restoring = true
        scope.launch(Dispatchers.IO) {
            runCatching {
                // Read the file once: inspect and restore consume the
                // same bytes, and the inspected identity must match the
                // preview the user confirmed.
                val bytes = context.contentResolver.openInputStream(uri)?.use { ins ->
                    com.mrm.pgmanager.utils.BackupFileCodec.readBounded(ins)
                } ?: throw Exception(cantOpen)
                val info = BackupManager.inspect(
                    context, java.io.ByteArrayInputStream(bytes), snapshot.password
                )
                if (snapshot.preview != null && info != snapshot.preview) {
                    throw Exception(fileChangedMsg)
                }
                BackupManager.restoreBackup(
                    context, java.io.ByteArrayInputStream(bytes), snapshot.password,
                    restoreAccounts = snapshot.accounts,
                    restoreDebtors = snapshot.debtors,
                    restoreSettings = snapshot.settings,
                    allowLockChange = allowLockChange
                )
            }.onSuccess { (_, msg) ->
                withContext(Dispatchers.Main) {
                    resultIsError = false
                    result = String.format(doneTemplate, msg)
                    preview = null
                    restoring = false
                    // Disarm: a second tap must not restore again over
                    // whatever changed since the first restore.
                    restoredDone = true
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
    }

    fun startRestore() {
        if (restoring || restoredDone || authenticating) return
        val snapshot = RestoreSnapshot(
            password = passwordInput,
            accounts = restoreAccounts,
            debtors = restoreDebtors,
            settings = restoreSettings,
            preview = preview
        )
        val info = snapshot.preview
        val store = com.mrm.pgmanager.data.storage.SessionStore(context)
        val lockChanges = snapshot.settings && info != null &&
            (info.appLockEnabled != store.readAppLock() ||
                (info.appLockEnabled && info.appLockTimeoutSecs != store.readAppLockTimeoutSecs()))
        if (!lockChanges) {
            // Unknown lock state (encrypted, not previewed): keep current
            // lock. Known-and-unchanged: applying it is a no-op.
            doRestore(snapshot, allowLockChange = snapshot.settings && info != null)
            return
        }
        // The backup would change the app lock: require authentication,
        // same as toggling it in Settings. Safe fallback: if the backup
        // enables a lock this device cannot open, restore proceeds and
        // BackupManager keeps the lock off instead of trapping the user.
        val canAuthenticate = androidx.biometric.BiometricManager.from(context)
            .canAuthenticate(BackupManager.appLockAuthenticators(android.os.Build.VERSION.SDK_INT)) ==
            androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
        val activity = context as? androidx.fragment.app.FragmentActivity
        when {
            info!!.appLockEnabled && !canAuthenticate ->
                doRestore(snapshot, allowLockChange = true)
            activity != null -> {
                authenticating = true
                com.mrm.pgmanager.authenticateBiometric(
                    activity = activity,
                    title = bioLockTitle,
                    subtitle = bioLockSubtitle,
                    onSuccess = {
                        authenticating = false
                        doRestore(snapshot, allowLockChange = true)
                    },
                    onError = {
                        authenticating = false
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(lockChangeFailedMsg)
                    }
                )
            }
            else -> com.mrm.pgmanager.ui.feedback.AppFeedback.error(lockChangeFailedMsg)
        }
    }

    // Busy veto lives in the guard, asked exactly once before the exit;
    // onDismissRequest is pure caller removal (a veto there left an
    // invisible, still-composed sheet behind).
    val sheetState = rememberAppSheetState { !restoring && !authenticating }
    AppModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor, tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } }
    ) {
        Box(
            // verticalScroll روی ریشه: کشیدن از بدنهٔ شیت از پلِ اسکرولِ
            // تودرتوی موتور می‌گذرد و شیت را می‌بندد؛ بدون آن فقط
            // دستگیره درگ می‌شد.
            Modifier.fillMaxWidth().paneTitle(stringResource(R.string.set_rs_title))
                .sheetBottomClearance().verticalScroll(rememberScrollState())
                .padding(DsSpacing.Dialog)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                Text(
                    stringResource(R.string.set_rs_title), fontSize = DsFont.Headline,
                    fontWeight = FontWeight.ExtraBold, color = theme.inkColor
                )

                val info = preview
                if (info != null) {
                    val isFa = com.mrm.pgmanager.utils.rememberIsFa()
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
                            stringResource(
                                R.string.set_rs_created,
                                com.mrm.pgmanager.utils.JalaliCalendar.formatEpochDateTime(info.createdAt, isFa)
                            ),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        Text(
                            stringResource(R.string.set_rs_appver, info.appVersion.ifBlank { "-" }),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        Text(
                            stringResource(R.string.set_rs_accounts_n, com.mrm.pgmanager.utils.localizedCount(info.accountsCount, isFa)),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
                        Text(
                            stringResource(R.string.set_rs_debtors_n, com.mrm.pgmanager.utils.localizedCount(info.debtorsCount, isFa)),
                            fontSize = DsFont.Caption, color = theme.inkColor
                        )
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
                        onValueChange = { if (!restoring && !authenticating) passwordInput = it },
                        placeholder = stringResource(R.string.set_rs_password),
                        leadingAppIcon = AppIcon.Lock,
                        keyboardType = KeyboardType.Password
                    )
                }

                Text(
                    stringResource(R.string.set_rs_choose), fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Bold, color = theme.inkColor
                )
                Text(
                    stringResource(R.string.set_rs_skipped_note), fontSize = DsFont.Caption,
                    color = theme.mutedColor
                )
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    RestoreCheckRow(stringResource(R.string.set_rs_accounts), restoreAccounts, enabled = !restoredDone && !restoring && !authenticating) { restoreAccounts = it }
                    RestoreCheckRow(stringResource(R.string.set_rs_debtors), restoreDebtors, enabled = !restoredDone && !restoring && !authenticating) { restoreDebtors = it }
                    RestoreCheckRow(stringResource(R.string.set_rs_settings), restoreSettings, enabled = !restoredDone && !restoring && !authenticating) { restoreSettings = it }
                }

                result?.let {
                    Text(it, fontSize = DsFont.Caption, color = if (resultIsError) theme.dangerTextColor else theme.successTextColor, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (!restoring) {
                            PGSecondaryButton(
                                stringResource(R.string.set_rs_cancel),
                                onClick = { sheetState.requestClose() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(DsRadius.Xxl)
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
                            enabled = !restoring && !authenticating && !restoredDone && !inspecting && !inspectionFailed,
                            loading = restoring,
                            icon = AppIcon.Restore,
                            onClick = {
                                if (!restoreAccounts && !restoreDebtors && !restoreSettings) {
                                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(pickOneMsg)
                                    return@PGPrimaryButton
                                }
                                confirmOpen = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (confirmOpen) {
                    val info = preview
                    com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
                        title = stringResource(R.string.set_rs_confirm_title),
                        message = if (info != null) stringResource(
                            R.string.set_rs_confirm_msg,
                            com.mrm.pgmanager.utils.localizedCount(info.accountsCount, com.mrm.pgmanager.utils.rememberIsFa()),
                            com.mrm.pgmanager.utils.localizedCount(info.debtorsCount, com.mrm.pgmanager.utils.rememberIsFa())
                        ) else stringResource(R.string.set_rs_confirm_msg_unknown),
                        confirmLabel = stringResource(R.string.set_rs_restore),
                        danger = true,
                        onDismiss = { confirmOpen = false },
                        onConfirm = {
                            confirmOpen = false
                            startRestore()
                        }
                    )
                }
            }
        }
    }
}

/** ردیفِ تیک‌دار برای انتخابِ بخش‌های بازیابی. */
@Composable
private fun RestoreCheckRow(label: String, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox) { onCheckedChange(it) }
            .padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        CheckboxIcon(selected = checked, onToggle = { if (enabled) onCheckedChange(!checked) }, itemName = label)
        Text(label, fontSize = DsFont.Caption, color = theme.inkColor, fontWeight = FontWeight.Bold)
    }
}
