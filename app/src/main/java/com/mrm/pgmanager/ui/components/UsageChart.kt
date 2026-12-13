package com.mrm.pgmanager.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * One drawable chart shape: absolute point values, the ceiling they
 * scale against, and the axis ticks that label them. Range changes
 * morph between shapes (see [UsageChart]).
 */
private data class ChartShape(
    val values: List<Float>,
    /** Time fraction of each value (sparse series keep real gaps). */
    val xs: List<Float>,
    val ceiling: Float,
    // Exact ceiling for the label: the Float above is for drawing
    // and would lose precision (and overflow Int) on multi-GB series.
    val ceilingLabel: Long,
    val ticks: List<ChartAxisTick>
)

/**
 * نمودار خطیِ مصرف — نسخهٔ مشترک.
 *
 * این کامپوننت از `StatisticsScreen` بیرون کشیده شد تا هم صفحهٔ آمار و هم پنجرهٔ
 * جزئیاتِ کاربر از یک کد استفاده کنند و منطقِ رسم دو جا تکرار نشود.
 *
 * اگر داده‌ای نباشد به‌جای کشیدنِ منحنیِ جعلی، پیامِ «داده‌ای موجود نیست» نشان می‌دهد.
 *
 * Range changes morph instead of jumping: the old and new series are
 * resampled to a common count and lerped in absolute units while the
 * ceiling lerps with them, so switching 24h -> 30d sinks/rises the
 * curve gradually; ceiling and axis labels crossfade on the same
 * progress. Progress is read only in the Canvas draw lambda and in
 * graphicsLayer alpha blocks, so a morph recomposes nothing per
 * frame. Degenerate shapes (single point) crossfade rather than
 * morphing a dot into a line, empty <-> data crossfades with a size
 * transform, and reduce-motion snaps everything instantly. This is
 * the only series chart in the app; RingChart and the user-details
 * ring/wave already animate their fractions on DsAnim.counter.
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
    // Retained exit content must render the last data, not the new
    // empty list the caller just passed.
    var lastData by remember { mutableStateOf(points) }
    LaunchedEffect(points) { if (points.isNotEmpty()) lastData = points }
    val dataPoints = if (points.isNotEmpty()) points else lastData
    // Empty <-> data crossfades (with the height difference animated)
    // instead of swapping in one frame; the retained exit content is
    // the chart that was shown. Zero-duration specs under
    // reduce-motion collapse this to an instant swap.
    AnimatedContent(
        targetState = points.isEmpty(),
        transitionSpec = {
            (fadeIn(DsAnim.enter()) togetherWith fadeOut(DsAnim.exit()))
                .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ -> DsAnim.enter() })
        },
        label = "usageChartEmpty"
    ) { empty ->
        if (empty) {
            EmptyChart(height, emptyActionLabel, onEmptyAction)
        } else {
            UsageChartData(
                dataPoints, accent, themeIsDark, height,
                showAxisLabels, showScaleLabels, valueFormatter
            )
        }
    }
}

@Composable
private fun EmptyChart(
    height: Dp,
    emptyActionLabel: String?,
    onEmptyAction: (() -> Unit)?
) {
    val theme = LocalThemeState.current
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
}

@Composable
private fun UsageChartData(
    points: List<TrafficPoint>,
    accent: Color,
    themeIsDark: Boolean,
    height: Dp,
    showAxisLabels: Boolean,
    showScaleLabels: Boolean,
    valueFormatter: (Long) -> String
) {
    val theme = LocalThemeState.current
    val isFa = com.mrm.pgmanager.utils.rememberIsFa()
    val grid = if (themeIsDark) DsNeutral.ChartGridDark else DsNeutral.HairlineLight

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val maxTicks = (maxWidth.value / (64f * fontScale)).toInt().coerceIn(2, 5)
        val target = remember(points, maxTicks) {
            ChartShape(
                values = points.map { it.totalTraffic.toFloat() },
                xs = chartTimeFractions(points),
                ceiling = chartCeiling(points).toFloat(),
                ceilingLabel = chartCeiling(points),
                ticks = chartAxisTicks(points, maxTicks)
            )
        }

        // Morph state: `from`/`to` change once per data change (one
        // recomposition); `progress` is only read in draw/layer
        // blocks below, never in composition.
        var from by remember { mutableStateOf(target) }
        var to by remember { mutableStateOf(target) }
        val progress = remember { Animatable(1f) }
        LaunchedEffect(target) {
            if (target == to) return@LaunchedEffect
            // A range change mid-morph starts from the shape currently
            // on screen, not from the previous target.
            val p = progress.value
            from = if (p >= 1f || from == to) to else ChartShape(
                values = morphSeries(from.values, from.xs, to.values, to.xs, p),
                xs = morphXs(maxOf(from.values.size, to.values.size)),
                ceiling = morphCeiling(from.ceiling, to.ceiling, p),
                ceilingLabel = to.ceilingLabel,
                ticks = to.ticks
            )
            to = target
            if (MotionPrefs.reduceMotion) {
                progress.snapTo(1f)
            } else {
                progress.snapTo(0f)
                progress.animateTo(1f, DsAnim.enter())
            }
        }

        // خلاصهٔ متنی برای صفحه‌خوان: Canvas برای TalkBack یک عنصرِ بی‌نام است، پس
        // مقدارها باید صریح اعلام شوند («یک الگو، یک کامپوننت» — همان‌جا که رسم می‌شود).
        val a11ySummary = stringResource(
            R.string.chart_a11y_summary,
            com.mrm.pgmanager.utils.localizedCount(points.size, isFa),
            valueFormatter(points.last().totalTraffic)
        )

        // Md spacing matches what callers' spacedBy columns put between
        // the chart's parts when they were direct children.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            if (showScaleLabels) {
                // سقف بالای نمودار، صفر زیرِ خطِ پایه؛ قبلاً هر دو در یک ردیفِ بالا
                // بودند و صفر کنارِ سقف می‌نشست. جهت فیزیکی است تا با Canvas (شروع از
                // چپ) در فارسی هم جور بماند. Old/new ceilings crossfade on the
                // morph progress; the leaving label leaves semantics so
                // TalkBack never reads both.
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        Box {
                            if (from.ceilingLabel != to.ceilingLabel) {
                                Text(
                                    valueFormatter(from.ceilingLabel),
                                    fontSize = DsFont.Caption, color = theme.mutedColor,
                                    modifier = Modifier.clearAndSetSemantics { }
                                        .graphicsLayer { alpha = 1f - progress.value }
                                )
                            }
                            Text(
                                valueFormatter(to.ceilingLabel),
                                fontSize = DsFont.Caption, color = theme.mutedColor,
                                modifier = Modifier.graphicsLayer {
                                    alpha = if (from.ceilingLabel == to.ceilingLabel) 1f else progress.value
                                }
                            )
                        }
                    }
                }
            }
            Canvas(
                Modifier.fillMaxWidth().height(height).semantics { contentDescription = a11ySummary }
            ) {
                val w = size.width; val h = size.height
                for (i in 1..4) drawLine(grid, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.7f)
                val p = progress.value
                when {
                    p >= 1f || from == to -> drawShape(to.values, to.xs, to.ceiling, accent, 1f)
                    from.values.size > 1 && to.values.size > 1 -> drawShape(
                        morphSeries(from.values, from.xs, to.values, to.xs, p),
                        morphXs(maxOf(from.values.size, to.values.size)),
                        morphCeiling(from.ceiling, to.ceiling, p),
                        accent, 1f
                    )
                    // Single-point on either side: crossfade the two
                    // exact shapes; morphing would stretch the dot
                    // into a line that implies continuity.
                    else -> {
                        drawShape(from.values, from.xs, from.ceiling, accent, 1f - p)
                        drawShape(to.values, to.xs, to.ceiling, accent, p)
                    }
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
                // Old/new tick rows stacked and crossfaded on the same
                // progress; the leaving row is out of semantics.
                Box(Modifier.fillMaxWidth()) {
                    if (from.ticks != to.ticks) {
                        AxisTicks(
                            from.ticks, isFa, theme.mutedColor,
                            Modifier.clearAndSetSemantics { }
                                .graphicsLayer { alpha = 1f - progress.value }
                        )
                    }
                    AxisTicks(
                        to.ticks, isFa, theme.mutedColor,
                        Modifier.graphicsLayer {
                            alpha = if (from.ticks == to.ticks) 1f else progress.value
                        }
                    )
                }
            }
        }
    }
}

/** Evenly time-spaced x positions for a morph output series. */
private fun morphXs(count: Int): List<Float> =
    if (count <= 1) List(count) { 0.5f } else List(count) { it.toFloat() / (count - 1) }

/** Draws one series shape: polyline + fill, or a centred dot for a
 *  single point (a full-width line would imply continuity). */
private fun DrawScope.drawShape(
    values: List<Float>,
    xs: List<Float>,
    ceiling: Float,
    accent: Color,
    alpha: Float
) {
    if (values.isEmpty() || alpha <= 0f) return
    val w = size.width; val h = size.height
    fun yOf(value: Float) = h - (chartFractionOf(value, ceiling) * h * 0.78f) - h * 0.08f
    if (values.size > 1) {
        val path = Path()
        values.forEachIndexed { idx, value ->
            val x = w * (xs.getOrNull(idx) ?: (idx.toFloat() / (values.size - 1)))
            val y = yOf(value)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val fill = Path().apply { addPath(path); lineTo(w * xs.last(), h); lineTo(w * xs.first(), h); close() }
        drawPath(fill, accent.copy(alpha = 0.14f * alpha))
        drawPath(path, accent.copy(alpha = alpha), style = Stroke(width = 1.8f, cap = StrokeCap.Round))
    } else {
        drawCircle(
            accent.copy(alpha = alpha), radius = 4f,
            center = Offset(w / 2f, yOf(values.first()))
        )
    }
}

@Composable
private fun AxisTicks(
    ticks: List<ChartAxisTick>,
    isFa: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Layout(content = {
        ticks.forEach {
            Text(
                com.mrm.pgmanager.utils.localizedDigits(it.label, isFa),
                fontSize = DsFont.Caption, color = color, maxLines = 1
            )
        }
    }, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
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
