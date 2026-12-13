package com.mrm.pgmanager.ui.components

import androidx.compose.animation.core.animateFloatAsState
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import androidx.compose.runtime.State
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.designsystem.animatedCount

// ─────────────────────────────────────────────────────────────
//  نمودارِ حلقه‌ای (donut)
//
//  چرا: کارت‌های آمارِ سیستم فقط عدد نشان می‌دادند و «چقدر پر است» را باید از
//  روی متن حساب می‌کردی. حلقه، نسبت را در یک نگاه می‌رساند و برخلاف نوارِ افقی
//  فضای عرضی نمی‌خورد — دقیقاً همان چیزی که کارت‌های دوستونی لازم داشتند.
// ─────────────────────────────────────────────────────────────

/** یک تکه از حلقه: سهمش از کلِ دایره (۰..۱) و رنگش. */
data class RingSegment(val fraction: Float, val color: Color)

/**
 * رنگِ حلقه برای یک نسبتِ مصرف.
 *
 * در حالتِ عادی **رنگِ تمِ خودِ کاربر** است (طلایی، بنفش، فیروزه‌ای… هرچه انتخاب
 * کرده)، چون این کارت‌ها بخشی از هویتِ بصریِ اپ‌اند نه چراغِ خطر. فقط وقتی منبع
 * واقعاً دارد پر می‌شود از تم فاصله می‌گیرد: بالای ۸۵٪ کهربایی و بالای ۹۵٪ قرمز.
 * آستانه‌ها عمداً بالاتر از باندِ یکدستِ مصرف (۵۰/۸۰/۱۰۰) گرفته شده‌اند؛ آنجا سهمیهٔ
 * خریداری‌شده تمام می‌شود، اینجا فقط بارِ لحظه‌ایِ سرور است.
 */
@Composable
fun meterColor(fraction: Float): Color {
    val t = LocalThemeState.current
    return when {
        fraction < 0.85f -> t.accentPrimary
        fraction < 0.95f -> DsSemantic.Warning
        else -> DsSemantic.Danger
    }
}

/**
 * دو رنگِ هم‌خانواده برای حلقه‌های دوتکه (مثلاً سهمِ دانلود و آپلود): همان رنگِ
 * تم، یکی پررنگ و یکی کم‌رنگ. با این کار نمودار خوانا می‌ماند بدون اینکه رنگِ
 * بیگانه‌ای وارد صفحه شود.
 */
@Composable
fun accentPair(): Pair<Color, Color> {
    val t = LocalThemeState.current
    return t.accentPrimary to t.accentPrimary.copy(alpha = if (t.isDark) 0.42f else 0.34f)
}

/**
 * سهمِ دانلود و آپلود از کلِ ترافیک (۰..۱)، از دیدِ کاربر: دانلود همان
 * downlink نود است که در آمارِ سیستم `outgoing_bandwidth` نام دارد و
 * آپلود همان uplink که `incoming_bandwidth` است؛ فراخوانِ آمارِ سیستم
 * نباید incoming را دانلود جا بزند.
 *
 * وقتی هیچ ترافیکی رد نشده، هر دو سهم **صفر**ند (نه آپلودِ ۱۰۰٪): حلقه فقط
 * شیارِ پس‌زمینه را نشان می‌دهد چون درصدی برای نمایش وجود ندارد. خالص است تا
 * در تستِ JVM بدون چارچوب UI سنجیده شود.
 */
fun trafficShares(download: Long, upload: Long): Pair<Float, Float> {
    val total = download + upload
    if (total <= 0L) return 0f to 0f
    val down = download.toFloat() / total
    return down to (1f - down)
}

/**
 * حلقهٔ چندتکه با یک شیارِ خالی در پس‌زمینه.
 *
 * هر تکه جداگانه انیمیت می‌شود؛ برای همین وقتی داشبورد رفرش می‌شود حلقه
 * «می‌لغزد» به مقدارِ تازه به‌جای اینکه بپرد.
 *
 * @param gapDegrees فاصلهٔ کوچکِ بینِ تکه‌ها — فقط وقتی بیش از یک تکه باشد.
 */
@Composable
fun RingChart(
    segments: List<RingSegment>,
    modifier: Modifier = Modifier,
    diameter: Dp = 50.dp,
    stroke: Dp = 5.dp,
    trackColor: Color = Color.Unspecified,
    startAngle: Float = -90f,
    gapDegrees: Float = 3f,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val t = LocalThemeState.current
    val track = if (trackColor != Color.Unspecified) trackColor
    else if (t.isDark) Color.White.copy(0.10f) else DsNeutral.HairlineSubtle

    // در اولین نمایش، حلقه از صفر تا مقدارش «جارو» می‌شود (فریمِ اول صفر است و
    // بلافاصله به هدف انیمیت می‌شود)؛ رفرش‌های بعدی فقط از مقدارِ قبلی می‌لغزند.
    // Reduce-motion: first frame is already the target, no zero flash.
    var started by remember { mutableStateOf(MotionPrefs.reduceMotion) }
    LaunchedEffect(Unit) { started = true }

    // forEach درون‌خطی است، پس صدا زدنِ animateFloatAsState داخلش مجاز است.
    // State holders, not values: fraction and band colour are read
    // inside the Canvas draw block, so a sweeping ring invalidates
    // only draw — no recomposition per frame. Colour animates too:
    // crossing a usage band (85/95%) blends instead of snapping.
    val animated = ArrayList<Pair<State<Float>, State<Color>>>(segments.size)
    segments.forEach { seg ->
        val f = animateFloatAsState(
            targetValue = if (started) seg.fraction.coerceIn(0f, 1f) else 0f,
            animationSpec = DsAnim.counter(),
            label = "ringSegment"
        )
        val c = animateColorAsState(
            targetValue = seg.color,
            animationSpec = DsAnim.counter(),
            label = "ringSegmentColor"
        )
        animated.add(f to c)
    }

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val topLeft = Offset(w / 2f, w / 2f)
            val arcSize = Size(size.width - w, size.height - w)
            drawArc(
                color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = Stroke(width = w)
            )
            val multi = animated.size > 1
            var angle = startAngle
            animated.forEach { (fractionState, colorState) ->
                val fraction = fractionState.value
                val color = colorState.value
                val raw = fraction.coerceIn(0f, 1f) * 360f
                if (raw > 0.5f) {
                    val gap = if (multi) gapDegrees else 0f
                    val sweep = (raw - gap).coerceAtLeast(1.5f)
                    drawArc(
                        color = color, startAngle = angle, sweepAngle = sweep, useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(width = w, cap = StrokeCap.Round)
                    )
                }
                angle += raw
            }
        }
        content()
    }
}

/**
 * ردیفِ کارت‌های حلقه‌ای با **ارتفاعِ یکسان**.
 *
 * چرا لازم است: در یک `Row` هر کارت ارتفاعش را از محتوای خودش می‌گیرد؛ کارتی که
 * `sub` دوخطی دارد بلندتر از همسایهٔ یک‌خطی‌اش می‌شود و ردیف «شکسته» دیده می‌شود
 * (گزارشِ کاربر: کارتِ RAM از کارتِ CPU بلندتر بود و «1.27 GB free» ته کارت می‌افتاد).
 *
 * راه‌حل: `height(IntrinsicSize.Min)` روی ردیف + `Modifier.weight(1f).fillMaxHeight()`
 * روی هر کارت. یعنی هر دو به قدِ *بلندترین محتوا* می‌رسند — نه بیشتر.
 * `IntrinsicSize` را عمداً همین‌جا گذاشتیم تا هر صفحه‌ای که این ردیف را می‌سازد
 * مجبور نباشد جزئیاتِ چیدمان را تکرار کند.
 */
@Composable
fun PGRingStatRow(
    modifier: Modifier = Modifier,
    spacing: Dp = DsSpacing.CardGap,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        content = content
    )
}

/**
 * کارتِ آمار با حلقه — جایگزینِ [PGStatCard] برای معیارهایی که «نسبت» دارند.
 *
 * ارتفاع ثابت نیست (`heightIn`) تا با بزرگ‌کردنِ فونتِ سیستم، متن از کارت
 * بیرون نزند؛ همان اشکالی که در کاشی‌های قدیمی دیده می‌شد.
 *
 * @param percent عددِ وسطِ حلقه. اگر null باشد، به‌جایش [centerIcon] می‌نشیند.
 * @param segments اگر داده شود، حلقه چندتکه می‌شود (مثلاً سهمِ دانلود و آپلود).
 */
@Composable
fun PGRingStatCard(
    label: String,
    value: String,
    icon: AppIcon,
    modifier: Modifier = Modifier,
    fraction: Float = 0f,
    percent: Int? = null,
    segments: List<RingSegment>? = null,
    ringColor: Color = Color.Unspecified,
    centerIcon: AppIcon? = null,
    sub: String? = null,
    minHeight: Dp = 84.dp,
    ringSize: Dp = 44.dp,
    trailing: @Composable (() -> Unit)? = null
) {
    val t = LocalThemeState.current
    val resolvedTarget = if (ringColor != Color.Unspecified) ringColor else meterColor(fraction)
    val resolved by animateColorAsState(
        targetValue = resolvedTarget,
        animationSpec = DsAnim.counter(),
        label = "ringStatColor"
    )
    val segs = segments ?: listOf(RingSegment(fraction, resolved))
    val shownPercent = if (percent != null) animatedCount(percent) else null
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"

    Row(
        modifier
            .heightIn(min = minHeight)
            .clip(DsRadius.Lg)
            .background(t.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, t.borderColor), DsRadius.Lg)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        // Sm (نه Mid): در کاشیِ نیم‌عرضِ ۳۶۰dp هر dp برای متن لازم است ('970.87 MB' بریده می‌شد).
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RingChart(segments = segs, diameter = ringSize, stroke = 5.dp) {
            when {
                shownPercent != null -> Text(
                    com.mrm.pgmanager.utils.localizedPercent(shownPercent.toString(), isFa),
                    fontSize = DsFont.Caption,
                    fontWeight = FontWeight.ExtraBold,
                    color = t.inkColor,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                )
                centerIcon != null -> RoundedAppIcon(centerIcon, tint = resolved, size = 17.dp)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                RoundedAppIcon(icon, tint = resolved, size = 12.dp)
                Text(
                    label,
                    fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Medium,
                    color = t.mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (trailing != null) trailing()
            }
            TechnicalContainer {
                Text(
                    value,
                    fontSize = DsFont.Base,
                    fontWeight = FontWeight.Bold,
                    color = t.inkColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ring_value")
                )
            }
            if (sub != null) {
                // دو خط مجاز (با '\n')؛ minHeight=84dp جا را نگه می‌دارد تا کاشی‌های هم‌ردیف هم‌قد بمانند.
                Text(
                    sub, fontSize = DsFont.Caption, color = t.tertiaryColor, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("ring_sub"),
                    // Direction from content: Persian sub-lines read RTL
                    // while direction-isolated byte values keep LTR order.
                    style = TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Content)
                )
            }
        }
    }
}
