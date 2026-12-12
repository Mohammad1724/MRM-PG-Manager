package com.mrm.pgmanager.ui.dialogs

import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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

/** دیالوگ کوچکِ تأییدِ عملیات (مثل ریست حجم/زمان و عملیات گروهی). */
@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String = stringResource(R.string.confirm),
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    /** عملیات مخرب (مثل حذف) → قرمز؛ بقیه → اکسنت برنامه. */
    danger: Boolean = false,
    /**
     * تأییدِ تایپی برای عملیاتِ پرخطرِ برگشت‌ناپذیر (مثلاً حذفِ گروهی).
     * وقتی مقدار داشته باشد، دکمهٔ تأیید تا تایپِ دقیقِ همان واژه غیرفعال است —
     * الگویی که جلوی «تأییدِ رفلکسی و پشیمانی» را می‌گیرد.
     */
    confirmWord: String? = null,
    /** In-flight gate: while true the dialog cannot be dismissed or re-confirmed. */
    busy: Boolean = false
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    var typed by remember(title, message, confirmWord) { mutableStateOf("") }
    var submitted by remember(title, message, confirmWord) { mutableStateOf(false) }
    val submission = remember(title, message, confirmWord) { ConfirmationSubmission() }
    val wordSatisfied = confirmWord == null || typed.trim() == confirmWord
    val confirm: () -> Unit = {
        if (!busy && submission.tryClaim(typed, confirmWord)) {
            submitted = true
            if (danger) Haptics.warn(context) else Haptics.tick(context)
            onConfirm()
        }
    }
    LocalChoiceWindow.current.Show(onDismiss = { if (!busy) onDismiss() }) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Box(Modifier.fillMaxWidth().paneTitle(title).imePadding().verticalScroll(rememberScrollState()).clip(DsRadius.Xxl).background(theme.dialogBgColor).border(BorderStroke(1.dp, theme.borderColor), DsRadius.Xxl).padding(DsSpacing.Xxxl)) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xl)) {
                    Text(title, fontWeight = FontWeight.ExtraBold, fontSize = DsFont.BaseLg, color = theme.inkColor)
                    Text(message, fontSize = 13.5.sp, color = theme.mutedColor, lineHeight = 20.sp)
                    if (confirmWord != null) {
                        val typeHint = stringResource(R.string.us_confirm_type_hint, confirmWord)
                        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            Text(
                                typeHint,
                                fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.mutedColor
                            )
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                                    .background(theme.searchBgColor)
                                    .border(BorderStroke(DsBorder.Hairline, if (wordSatisfied) theme.controlBorderColor else theme.accentPrimary), DsRadius.Md)
                                    .padding(horizontal = DsSpacing.FieldHorizontal),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = typed,
                                    onValueChange = { typed = it },
                                    singleLine = true,
                                    enabled = !submitted,
                                    textStyle = TextStyle(fontSize = DsFont.BodyLg, color = theme.inkColor),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .semantics { contentDescription = typeHint }
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                        PGSecondaryButton(stringResource(R.string.cancel), onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f))
                        // بی‌وزن تا متنِ دکمه بریده نشود؛ «لغو» باقیِ جا را می‌گیرد
                        // (برچسبِ تأیید اینجا پویاست: «حذفِ <نام>» و طولانی‌ترین‌ها را می‌سازد).
                        if (danger) {
                            PGDangerButton(confirmLabel, onClick = confirm, enabled = wordSatisfied && !submitted, loading = busy)
                        } else {
                            PGPrimaryButton(confirmLabel, onClick = confirm, enabled = wordSatisfied && !submitted, loading = busy)
                        }
                    }
                }
            }
        }
    }
}
