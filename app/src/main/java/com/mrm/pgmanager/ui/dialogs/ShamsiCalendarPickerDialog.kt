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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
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

@Composable
fun ShamsiCalendarPickerDialog(initialDateShamsi: String, onDismiss: () -> Unit, onDateSelected: (String) -> Unit) {
    val theme = LocalThemeState.current
    val previousMonthLabel = stringResource(R.string.cal_previous_month)
    val nextMonthLabel = stringResource(R.string.cal_next_month)
    val today = JalaliCalendar.todayJalali()
    val parsed = remember(initialDateShamsi) {
        val p = initialDateShamsi.replace("-", "/").split("/")
        if (p.size == 3) JalaliCalendar.Date(p[0].toIntOrNull() ?: today.year, p[1].toIntOrNull() ?: today.month, p[2].toIntOrNull() ?: today.day) else today
    }
    var y by remember { mutableStateOf(parsed.year) }
    var m by remember { mutableStateOf(parsed.month.coerceIn(1, 12)) }
    var d by remember { mutableStateOf(parsed.day) }
    val daysInMonth = JalaliCalendar.daysInMonth(y, m)
    LaunchedEffect(y, m, daysInMonth) { d = d.coerceIn(1, daysInMonth) }
    AppDialog(onDismissRequest = onDismiss) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
                Box(Modifier.fillMaxWidth().paneTitle(stringResource(R.string.cal_title)).clip(DsRadius.Xxl).background(theme.dialogBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl).padding(DsSpacing.Dialog)) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.cal_title), fontWeight = FontWeight.Bold, color = theme.inkColor)
                        TextButton(onClick = { y = today.year; m = today.month; d = today.day }) { Text(stringResource(R.string.cal_today), color = theme.accentTextColor) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        // Month navigation keeps distinct labels and non-overlapping touch targets.
                        Box(Modifier.size(48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) { if (m > 1) m-- else { m = 12; y-- } }.background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm).semantics { contentDescription = previousMonthLabel }, contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Prev, tint = theme.inkColor, size = 18.dp) }
                        Box(Modifier.weight(1f).clip(DsRadius.Md).background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md).padding(DsSpacing.Md), contentAlignment = Alignment.Center) { Text("${com.mrm.pgmanager.utils.jalaliMonthName(JalaliCalendar.Date(y, m, 1))} ${com.mrm.pgmanager.utils.localizedCount(y, com.mrm.pgmanager.utils.rememberIsFa())}", fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor) }
                        Box(Modifier.size(48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) { if (m < 12) m++ else { m = 1; y++ } }.background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm).semantics { contentDescription = nextMonthLabel }, contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Next, tint = theme.inkColor, size = 18.dp) }
                    }
                    // Weekday header (Saturday first) and the offset of
                    // the 1st: days used to start in column one whatever
                    // weekday the month began on.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                        androidx.compose.ui.res.stringArrayResource(R.array.jalali_weekdays).forEach { weekday ->
                            Text(weekday, fontSize = DsFont.Caption, color = theme.mutedColor,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f))
                        }
                    }
                    val firstOffset = JalaliCalendar.firstDayWeekdayOffset(y, m)
                    LazyVerticalGrid(columns = GridCells.Fixed(7), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs), modifier = Modifier.heightIn(min = 200.dp, max = 320.dp).selectableGroup()) {
                        items(firstOffset) { Box(Modifier.heightIn(min = 48.dp).aspectRatio(1f)) }
                        items((1..daysInMonth).toList()) { day ->
                            val sel = day == d
                            // روز انتخاب‌شده = پرکنندهٔ اصلیِ تم و متنِ روی آن؛ سایر روزها شفاف (هم‌تراز با سگمنت تنظیمات).
                            Box(Modifier.heightIn(min = 48.dp).aspectRatio(1f).clip(DsRadius.Full).primarySurface(theme, sel, DsRadius.Full, idle = Color.Transparent).selectable(selected = sel, role = Role.RadioButton, onClick = { d = day }), contentAlignment = Alignment.Center) {
                                Text(com.mrm.pgmanager.utils.localizedCount(day, com.mrm.pgmanager.utils.rememberIsFa()), color = if (sel) theme.onPrimary else theme.inkColor, fontSize = DsFont.Body, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
                        PGSecondaryButton(stringResource(R.string.cal_cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
                        // بی‌وزن تا «تایید» با آیکونِ تیک جا بماند؛ «انصراف» باقیِ جا را می‌گیرد.
                        PGPrimaryButton(stringResource(R.string.cal_confirm), enabled = d in 1..daysInMonth, onClick = { onDateSelected(JalaliCalendar.Date(y, m, d.coerceIn(1, daysInMonth)).toString()); onDismiss() }, icon = AppIcon.Check)
                    }
                }
            }
        }
    }
}
