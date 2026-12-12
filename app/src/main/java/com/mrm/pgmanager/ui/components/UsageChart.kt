package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * نمودار خطیِ مصرف — نسخهٔ مشترک.
 *
 * این کامپوننت از `StatisticsScreen` بیرون کشیده شد تا هم صفحهٔ آمار و هم پنجرهٔ
 * جزئیاتِ کاربر از یک کد استفاده کنند و منطقِ رسم دو جا تکرار نشود.
 *
 * اگر داده‌ای نباشد به‌جای کشیدنِ منحنیِ جعلی، پیامِ «داده‌ای موجود نیست» نشان می‌دهد.
 */
@Composable
fun UsageChart(
    points: List<TrafficPoint>,
    accent: Color,
    themeIsDark: Boolean,
    height: Dp = 110.dp,
    showAxisLabels: Boolean = true,
    showScaleLabels: Boolean = true,
    valueFormatter: (Long) -> String = { it.toString() },
    /**
     * فاز ۵.۴ — حالتِ خالیِ اقدام‌محور: به‌جای «داده‌ای نیست» و رهاکردنِ کاربر،
     * یک اقدامِ پیشنهادی («دریافت دوباره» / «تغییر بازه») نشان می‌دهد.
     */
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val isFa = com.mrm.pgmanager.utils.rememberIsFa()
    val grid = if (themeIsDark) DsNeutral.ChartGridDark else DsNeutral.HairlineLight

    if (points.isEmpty()) {
        Column(
            Modifier.fillMaxWidth().height(height).clip(DsRadius.Sm).background(theme.searchBgColor),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.no_chart_data), fontSize = DsFont.Caption, color = theme.mutedColor)
            if (emptyActionLabel != null && onEmptyAction != null) {
                Text(
                    emptyActionLabel,
                    fontSize = DsFont.Caption,
                    fontWeight = FontWeight.ExtraBold,
                    color = theme.accentTextColor,
                    modifier = Modifier
                        .padding(top = DsSpacing.Sm)
                        .clip(DsRadius.Sm)
                        .clickable(onClick = onEmptyAction)
                        .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)
                )
            }
        }
        return
    }

    val maxValue = remember(points) { chartCeiling(points) }

    // خلاصهٔ متنی برای صفحه‌خوان: Canvas برای TalkBack یک عنصرِ بی‌نام است، پس
    // مقدارها باید صریح اعلام شوند («یک الگو، یک کامپوننت» — همان‌جا که رسم می‌شود).
    val a11ySummary = stringResource(
        R.string.chart_a11y_summary,
        com.mrm.pgmanager.utils.localizedCount(points.size, isFa),
        valueFormatter(points.last().totalTraffic)
    )

    if (showScaleLabels) {
        // سقف بالای نمودار، صفر زیرِ خطِ پایه؛ قبلاً هر دو در یک ردیفِ بالا
        // بودند و صفر کنارِ سقف می‌نشست. جهت فیزیکی است تا با Canvas (شروع از
        // چپ) در فارسی هم جور بماند.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Text(valueFormatter(maxValue), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
        }
    }
    Canvas(
        Modifier.fillMaxWidth().height(height).semantics { contentDescription = a11ySummary }
    ) {
        val w = size.width; val h = size.height
        for (i in 1..4) drawLine(grid, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.7f)
        if (points.size > 1) {
            val path = Path()
            points.forEachIndexed { idx, pt ->
                val x = w * idx / (points.size - 1)
                val y = h - (chartFraction(pt.totalTraffic, maxValue) * h * 0.78f) - h * 0.08f
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val fill = Path().apply { addPath(path); lineTo(w, h); lineTo(0f, h); close() }
            drawPath(fill, accent.copy(0.14f))
            drawPath(path, accent, style = Stroke(width = 1.8f, cap = StrokeCap.Round))
        } else {
            // تک‌نقطه: یک نقطه در مرکز، نه خطِ تمام‌عرض که تداومِ داده را
            // القا کند.
            val only = points.first()
            val y = h - (chartFraction(only.totalTraffic, maxValue) * h * 0.78f) - h * 0.08f
            drawCircle(accent, radius = 4f, center = Offset(w / 2f, y))
        }
    }
    if (showScaleLabels) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Text(valueFormatter(0L), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
        }
    }
    if (showAxisLabels) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val maxTicks = (maxWidth.value / (64f * fontScale)).toInt().coerceIn(2, 5)
            val ticks = remember(points, maxTicks) { chartAxisTicks(points, maxTicks) }
            Layout(content = {
                ticks.forEach {
                    Text(
                        com.mrm.pgmanager.utils.localizedDigits(it.label, isFa),
                        fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1
                    )
                }
            }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
                val labels = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
                val width = constraints.maxWidth
                layout(width, labels.maxOfOrNull { it.height } ?: 0) {
                    labels.forEachIndexed { index, label ->
                        val x = (ticks[index].fraction * width - label.width / 2f).roundToInt()
                            .coerceIn(0, (width - label.width).coerceAtLeast(0))
                        // place (نه placeRelative): ابتدا و انتهای زمان در فارسی هم با Canvas منطبق‌اند.
                        label.place(x, 0)
                    }
                }
            }
        }
    }
}
