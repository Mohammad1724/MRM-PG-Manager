package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.semantics.Role
import android.content.Context
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.*
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.*
import com.mrm.pgmanager.ui.theme.*
import com.mrm.pgmanager.utils.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.LocalDate

/** منوی اکشنِ سریع (long-press روی کارت): تمدید سریع + عملیات‌های پرتکرار بدون دیالوگِ کامل. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun QuickActionSheet(
    user: PanelUser,
    onDismiss: () -> Unit,
    onUseTemplate: () -> Unit,
    onToggle: () -> Unit,
    onCopySub: () -> Unit,
    onQr: () -> Unit,
    onEdit: () -> Unit,
    onResetUsage: () -> Unit,
    onResetExpiry: () -> Unit,
    onDelete: () -> Unit,
    onDebtor: (() -> Unit)? = null,
    isDebtor: Boolean = false,
    /**
     * RBAC — اکشن‌های مخربِ ردیف برای ادمینِ بدونِ مجوز پنهان می‌شوند. نامعلوم‌بودنِ
     * مجوز = مجاز (همان قرارِ [com.mrm.pgmanager.data.AdminAccess]).
     */
    canResetUsage: Boolean = true,
    canToggle: Boolean = true,
    canEdit: Boolean = true,
    canDelete: Boolean = true,
    /** «بازنشانی اشتراک» — فقط با مجوزِ `users.revoke_sub` پاس داده می‌شود. */
    onRevoke: (() -> Unit)? = null,
    canRevoke: Boolean = true,
    /** «مدیریتِ دستگاه‌ها» — فقط با مجوزِ `hwids.read` پاس داده می‌شود. */
    onDevices: (() -> Unit)? = null,
    /** Another user action is running; mutating rows pause (copy/QR/devices stay). */
    busy: Boolean = false
) {
    val theme = LocalThemeState.current
    val sheetState = rememberAppSheetState()
    AppModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor, tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } }
    ) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Box(Modifier.fillMaxWidth().paneTitle(user.username).sheetBottomClearance().padding(DsSpacing.Xxl)) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xl)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // آواتارِ حرفِ اول — همان زبانِ هدرِ شیتِ جزئیات، در ۳۶dp؛
                        // آنلاین‌بودن با ته‌رنگِ سبزِ کاشی و نقطهٔ گوشهٔ پایین دیده می‌شود.
                        Box(Modifier.size(36.dp)) {
                            Box(
                                Modifier.fillMaxSize().clip(DsRadius.Md)
                                    .background(if (user.isOnline) GlassGreen.copy(.14f) else theme.searchBgColor)
                                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(user.username.take(1).uppercase(), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = theme.mutedColor)
                            }
                            if (user.isOnline) Box(Modifier.align(Alignment.BottomEnd).size(10.dp).clip(DsRadius.Full).background(GlassGreen).border(1.5.dp, theme.dialogBgColor, DsRadius.Full))
                        }
                        Spacer(Modifier.width(DsSpacing.Lg))
                        Column(Modifier.weight(1f)) { 
                            MrmText(user.username, fontWeight = FontWeight.ExtraBold, fontSize = DsFont.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                            MrmText(lastSeenText(user.onlineAt, user.isOnline), fontSize = DsFont.Caption, color = if (user.isOnline) theme.successTextColor else theme.mutedColor)
                        }
                        run {
                            val (c, label) = when (user.status) {
                                "active" -> GlassGreen to stringResource(R.string.active)
                                "expired" -> GlassRed to stringResource(R.string.expired)
                                "limited" -> GlassAmber to stringResource(R.string.limited)
                                "disabled" -> DsSemantic.Disabled to stringResource(R.string.disabled)
                                "on_hold" -> DsSemantic.Violet to stringResource(R.string.on_hold)
                                else -> theme.mutedColor to user.status
                            }
                            val chipBg = c.copy(.14f).compositeOver(theme.dialogBgColor)
                            val chipText = Color(WcagContrast.forTextOn(c.toArgb(), chipBg.toArgb()))
                            Box(Modifier.clip(DsRadius.Md).background(c.copy(.14f)).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm)) { Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = chipText) }
                        }
                        Spacer(Modifier.width(DsSpacing.Sm))
                        PGCloseButton(onClick = { sheetState.requestClose() })
                    }
                    
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                            if (canEdit) QuickActionRow(AppIcon.Template, stringResource(R.string.qa_template), theme.inkColor, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onUseTemplate() } }
                            if (canEdit) QuickActionRow(AppIcon.Edit, stringResource(R.string.qa_edit), theme.accentPrimary, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onEdit() } }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                            if (canResetUsage) QuickActionRow(AppIcon.Reset, stringResource(R.string.qa_reset_data), theme.inkColor, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onResetUsage() } }
                            if (canEdit) QuickActionRow(AppIcon.Calendar, stringResource(R.string.qa_reset_time), theme.inkColor, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onResetExpiry() } }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                            QuickActionRow(AppIcon.Copy, stringResource(R.string.qa_copy_link), theme.inkColor, Modifier.weight(1f)) { sheetState.requestClose { onCopySub() } }
                            QuickActionRow(AppIcon.Qr, stringResource(R.string.qa_show_qr), theme.inkColor, Modifier.weight(1f)) { sheetState.requestClose { onQr() } }
                        }
                        // دستگاه‌ها (HWID): دیدنِ همه و حذفِ یکی — کاربرِ عوض‌کرده‌گوشی
                        // وقتی سقف پر است همین‌جا آزاد می‌شود.
                        if (onDevices != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                                QuickActionRow(AppIcon.Device, stringResource(R.string.qa_devices), theme.inkColor, Modifier.fillMaxWidth()) { sheetState.requestClose { onDevices() } }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                            // جایِ کاشیِ فاکتورِ حذف‌شده حالا کاشیِ «بازنشانی اشتراک»
                            // می‌نشیند؛ بدونِ مجوز/هندلر، فاصله‌گذار می‌ماند تا کاشیِ
                            // بدهکار دقیقاً همان اندازه و جایِ قبلی‌اش را نگه دارد.
                            if (canRevoke && onRevoke != null) {
                                QuickActionRow(AppIcon.Reset, stringResource(R.string.ud_revoke), GlassAmber, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onRevoke() } }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            QuickActionRow(if (isDebtor) AppIcon.CheckCircle else AppIcon.Warning, stringResource(if (isDebtor) R.string.qa_settle_debt else R.string.qa_debtor), GlassRed, Modifier.weight(1f), enabled = !busy) {
                                if (onDebtor != null) { sheetState.requestClose { onDebtor() } } else { sheetState.requestClose() }
                            }
                        }
                        if (canToggle || canDelete) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                                if (canToggle) QuickActionRow(if (user.status == "disabled") AppIcon.CheckCircle else AppIcon.StatusDisabled, stringResource(if (user.status == "disabled") R.string.qa_enable else R.string.qa_disable), if (user.status == "disabled") GlassGreen else GlassAmber, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onToggle() } }
                                if (canDelete) QuickActionRow(AppIcon.Delete, stringResource(R.string.qa_delete), GlassRed, Modifier.weight(1f), enabled = !busy) { sheetState.requestClose { onDelete() } }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun QuickActionRow(icon: AppIcon, label: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val background = color.copy(alpha = 0.10f).compositeOver(theme.dialogBgColor)
    val content = Color(WcagContrast.forTextOn(color.toArgb(), background.toArgb()))
    Box(
        modifier.heightIn(min = 48.dp).clip(DsRadius.Md)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .background(background).border(BorderStroke(1.dp, content.copy(alpha = 0.26f)), DsRadius.Md)
            .padding(horizontal = DsSpacing.Sm, vertical = DsSpacing.Sm),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            RoundedAppIcon(icon, tint = content, size = 16.dp)
            Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
