package com.mrm.pgmanager.ui.theme

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.composed
import androidx.compose.foundation.background
import com.mrm.pgmanager.ui.designsystem.DsBorder
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import kotlin.math.abs
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic

/**
 * رنگ‌های چراغِ اپ. نامِ نمایشی عمداً اینجا نگه داشته نمی‌شود: از منابع
 * (کلیدهای lamp در strings.xml) خوانده می‌شود تا با زبانِ انتخابیِ کاربر هماهنگ بماند،
 * نه با جهتِ چیدمان.
 */
enum class LampColor(
    val primary: Color,
    val light: Color,
    val spotHigh: Color,
    val spotLow: Color
) {
    GOLD(DsAccent.Gold, DsAccent.GoldLight, DsAccent.GoldSpotHigh, DsAccent.GoldSpotLow),
    MAGENTA(Color(0xFFD64D8C), Color(0xFFFFD9E8), Color(0x66D64D8C), Color(0x14D64D8C)),
    TURQUOISE(Color(0xFF16A99A), Color(0xFFC8F3ED), Color(0x6616A99A), Color(0x1416A99A)),
    SKY_BLUE(Color(0xFF3B82F6), Color(0xFFD8E8FF), Color(0x663B82F6), Color(0x143B82F6)),
    VIOLET(Color(0xFF8B5CF6), Color(0xFFE8DEFF), Color(0x668B5CF6), Color(0x148B5CF6)),
    EMERALD(Color(0xFF20A36B), Color(0xFFD1F5E2), Color(0x6620A36B), Color(0x1420A36B))
}

private fun Color.lightened(factor: Float = 0.80f): Color =
    Color(red + (1f - red) * factor, green + (1f - green) * factor, blue + (1f - blue) * factor, alpha)

/** کمی تیره‌تر — برای آیکونِ رنگی روی سطحِ روشنِ حالتِ شب تا شسته‌رفته نشود. */
private fun Color.darkened(factor: Float = 0.18f): Color =
    Color(red * (1f - factor), green * (1f - factor), blue * (1f - factor), alpha)

/** RGB → HSL؛ h بر حسبِ درجه (۰..۳۶۰)، s و l در بازهٔ ۰..۱. */
private fun Color.toHsl(): FloatArray {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val l = (max + min) / 2f
    val d = max - min
    if (d < 1e-4f) return floatArrayOf(0f, 0f, l)
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = 60f * when (max) {
        red -> (green - blue) / d + (if (green < blue) 6f else 0f)
        green -> (blue - red) / d + 2f
        else -> (red - green) / d + 4f
    }
    return floatArrayOf(h, s, l)
}

private fun hslColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    val hh = ((h % 360f) + 360f) % 360f
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((hh / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        hh < 60f -> Triple(c, x, 0f)
        hh < 120f -> Triple(x, c, 0f)
        hh < 180f -> Triple(0f, c, x)
        hh < 240f -> Triple(0f, x, c)
        hh < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color((r1 + m).coerceIn(0f, 1f), (g1 + m).coerceIn(0f, 1f), (b1 + m).coerceIn(0f, 1f), alpha)
}

/** ابتدای گرادیانِ سطحِ اصلی: همان فام، کمی تیره‌تر و پُررنگ‌تر. */
private fun Color.gradientStart(): Color {
    val (h, s, l) = toHsl()
    if (s < 0.08f) return darkened(0.10f)
    return hslColor(h, (s + 0.03f).coerceAtMost(1f), (l - 0.06f).coerceAtLeast(0.16f), alpha)
}

/**
 * انتهای گرادیانِ سطحِ اصلی: کمی روشن‌تر و تا ۱۲ درجه چرخیده به‌سمتِ نزدیک‌ترین
 * رنگِ درخشانِ چرخهٔ رنگ (زرد ۶۰°، فیروزه‌ای ۱۸۰°، سرخابی ۳۰۰°). برای خاکستری‌ها
 * فقط روشن‌تر می‌شود.
 */
private fun Color.gradientEnd(): Color {
    val (h, s, l) = toHsl()
    if (s < 0.08f) return lightened(0.18f)
    var shift = 0f
    var best = 361f
    for (target in floatArrayOf(60f, 180f, 300f)) {
        val delta = ((target - h + 540f) % 360f) - 180f
        if (abs(delta) < best) { best = abs(delta); shift = delta }
    }
    shift = shift.coerceIn(-12f, 12f)
    return hslColor(h + shift, s, (l + 0.08f).coerceAtMost(0.78f), alpha)
}

data class ThemeState(
    val lamp: LampColor = LampColor.GOLD,
    val customColor: Color? = null,
    val isDark: Boolean = false,
    val followSystem: Boolean = false,
    val amoledDark: Boolean = false
) {
    val accentPrimary: Color get() = customColor ?: lamp.primary
    val accentLight: Color get() = customColor?.lightened() ?: lamp.light
    val accentSpotHigh: Color get() = customColor?.copy(alpha = 0.34f) ?: lamp.spotHigh
    val accentSpotLow: Color get() = customColor?.copy(alpha = 0.08f) ?: lamp.spotLow

    /**
     * رنگِ محتوا روی اکسنت — **یک قانون برای همه‌جا** (ناوبری، چیپ، دکمه،
     * سگمنت): متنِ کوچکِ ۱۱–۱۲sp روی اکسنت باید AA متن (≥۴٫۵) باشد، نه
     * آستانهٔ ۳:۱ متنِ درشت. قانونِ قبلیِ «سفید از ۳:۱» روی چهار چراغ از
     * شش‌تا زیر AA می‌افتاد (زمردی ۳٫۲۲، سرخابی ۳٫۹۶، آبی ۳٫۶۸، بنفش
     * ۴٫۲۳) در حالی که سگمنت‌ها با قانونِ ۴٫۵ سرمه‌ای می‌گرفتند — ناسازگار.
     * حالا همان [WcagContrast.contentOnAccent] همه‌جا: اول جوهرِ سرمه‌ایِ
     * خنثی، بعد سفید، و وقتی هیچ‌کدام روی اکسنتِ خام AA نیستند (بنفش:
     * سرمه‌ای ۴٫۳۰، سفید ۴٫۲۳) سطحِ قرص/دکمه ([primaryFill]) کمی تیره
     * می‌شود تا سفید AA شود — محتوای مشکی روی بنفش مثل سوراخ دیده می‌شد.
     */
    val onAccent: Color
        get() = Color(
            WcagContrast.contentOnAccent(
                accentPrimary.toArgb(), DsAccent.OnAccentInk.toArgb()
            )
        )

    /**
     * ابتدا/انتهای گرادیانِ سطوحِ اصلی (دکمهٔ اصلی، FAB، تبِ فعال، چیپ‌های انتخاب‌شده).
     * از خودِ رنگِ تم ساخته می‌شوند تا با عوض‌کردنِ تم، دکمه‌ها هم عوض شوند:
     * ابتدا کمی تیره‌تر، انتها کمی روشن‌تر و چرخیده به‌سمتِ نزدیک‌ترین رنگِ «درخشان»
     * (آبی → فیروزه‌ای، طلایی → زرد، بنفش → سرخابی) — همان حسِ شیشه‌ایِ مرجع.
     */
    val primaryStart: Color get() = accentPrimary.gradientStart()
    val primaryEnd: Color get() = accentPrimary.gradientEnd()

    /**
     * رنگِ تختِ سطوحِ پرشده (قرص، دکمه، چیپِ انتخاب‌شده): خودِ اکسنت،
     * مگر وقتی هیچ محتوایی رویش AA نیست — آن‌وقت همان فام کمی تیره‌تر
     * تا متنِ سفید AA شود (بنفش). متن/آیکونِ اکسنت خام می‌ماند.
     */
    val primaryFill: Color
        get() = Color(
            WcagContrast.accentSurfaceForContent(
                accentPrimary.toArgb(), DsAccent.OnAccentInk.toArgb()
            )
        )

    /** A restrained, flat accent shared by selected controls and primary actions. */
    val primaryBrush: Brush get() = Brush.horizontalGradient(listOf(primaryFill, primaryFill))

    /** رنگِ محتوا روی سطوحِ اصلی (زرد → تیره، آبی/سبز → سفید). */
    val onPrimary: Color get() = onAccent

    /**
     * لبهٔ سطحِ اصلی/انتخاب‌شده. قبلاً محتوای ۱۴٪ بود و مرزِ قرصِ طلایی
     * روی سفید عملاً دیده نمی‌شد (پرشدگی ۱٫۵۳)؛ حالا همان رنگِ آیکونِ
     * گاردشده است تا مرزِ انتخاب روی سطحِ مجاور ≥۳:۱ باشد.
     */
    val primaryEdge: Color get() = accentIconColor

    /** رنگِ هالهٔ نورِ دکمهٔ اصلی و FAB. */
    val primaryGlow: Color get() = accentPrimary

    val inkColor: Color get() = if (isDark) DsNeutral.InkDark else DsNeutral.Ink
    val mutedColor: Color get() = if (isDark) DsNeutral.MutedOnDark else DsNeutral.Muted
    /** نامِ قدیمی؛ برای متنِ خواندنی از [tertiaryColor] استفاده کنید (فاز ۷.۱). */
    val mutedLightColor: Color get() = if (isDark) DsNeutral.MutedOnDark else DsNeutral.MutedLight
    /**
     * متنِ ثالثیه (زیرنویس/راهنمای ریز). روشن: `#5B6472` (5.98) · تیره: `MutedOnDark` (7.25).
     * جانشینِ `MutedLight` در نقشِ متن — همان مقداری که در §۳ سند اندازه‌گیری شده بود.
     */
    val tertiaryColor: Color get() = if (isDark) DsNeutral.MutedOnDark else DsNeutral.Tertiary
    /** خاکستریِ «غیرفعال» — عمداً کم‌کنتراست و فقط برای عناصرِ غیرفعال. */
    val disabledTextColor: Color get() = DsNeutral.MutedLight
    /** مرزِ کنترلِ فرم (AA ≥۳:۱ روی سطحِ مجاور). */
    val controlBorderColor: Color get() = if (isDark) DsNeutral.ControlBorderDark else DsNeutral.ControlBorder
    /**
     * بدترین سطحِ متنیِ تم: روشن‌ترینِ تیره‌ها (پس‌زمینهٔ جستجو/فیلد) و
     * تیره‌ترینِ روشن‌ها. رنگِ متنی که روی این سطح AA باشد روی کارت و
     * پس‌زمینهٔ صفحه هم AA است؛ گاردِ قبلی روی پس‌زمینهٔ صفحه بود و روی
     * کارتِ تیره می‌افتاد (سرخابی ۴٫۲۰، بنفش ۳٫۹۳).
     */
    private val worstTextSurface: Color
        get() = if (isDark) DsNeutral.SurfaceMutedDark else DsNeutral.SurfaceMutedLight

    /** متنِ موفقیت/هشدار/خطر — گاردشده روی بدترین سطح، نه رنگِ خامِ آیکون. */
    val successTextColor: Color
        get() = Color(WcagContrast.forTextOn(DsSemantic.Success.toArgb(), worstTextSurface.toArgb()))
    val warningTextColor: Color
        get() = Color(WcagContrast.forTextOn(DsSemantic.Warning.toArgb(), worstTextSurface.toArgb()))
    /**
     * متنِ خطر. قرمزِ خام (`#DC2626`) روی کارتِ تیره فقط ۳٫۴۴ می‌داد و
     * هیچ توکنِ متنی‌ای نداشت؛ این نسخه روی هر سطحی ≥۴٫۵ است.
     */
    val dangerTextColor: Color
        get() = Color(WcagContrast.forTextOn(DsSemantic.Danger.toArgb(), worstTextSurface.toArgb()))
    /**
     * رنگِ **متنیِ** اکسنت کارِ جاری.
     *
     * طلایی (`#FACC15`) روی سفید فقط 1.53 می‌دهد؛ این ویژگی همان فام را
     * گام‌به‌گام تیره می‌کند تا به AA برسد (برای طلایی ≈ `#826803`، 5.3).
     * مزیت نسبت به هاردکد: برای هر ۶ چراغ و **رنگِ سفارشیِ کاربر** هم درست کار می‌کند.
     * برای پرشدگی/انتخاب همچنان [accentPrimary] استفاده می‌شود (متن روی آن).
     */
    val accentTextColor: Color
        get() = Color(
            WcagContrast.forTextOn(accentPrimary.toArgb(), worstTextSurface.toArgb())
        )
    /**
     * آیکونِ اکسنت روی کاشی/کارت — آستانهٔ غیرمتنی (≥۳:۱). رنگِ خام روی
     * کاشیِ روشن می‌افتاد (طلایی ۱٫۴۴، فیروزه‌ای ۲٫۵۴ روی سفید).
     */
    val accentIconColor: Color
        get() = Color(
            WcagContrast.forBorderOn(accentPrimary.toArgb(), worstTextSurface.toArgb())
        )
    val cardBgColor: Color get() = when {
        isDark && amoledDark -> Color(0xFF121214)
        isDark -> DsNeutral.SurfaceSoftDark
        else -> DsNeutral.SurfaceLight
    }
    val cardSurfaceColor: Color get() = when {
        isDark && amoledDark -> Color(0xFF131316)
        isDark -> DsNeutral.SurfaceDark
        else -> DsNeutral.SurfaceLight
    }
    val chromeBgColor: Color get() = when {
        isDark && amoledDark -> Color(0xFF09090B)
        isDark -> Color(0xFF141E33)
        else -> DsNeutral.SurfaceLight
    }
    val borderColor: Color get() = if (isDark) Color.White.copy(0.14f) else DsNeutral.HairlineLight
    val borderSubtle: Color get() = if (isDark) Color.White.copy(0.10f) else DsNeutral.HairlineSubtle
    // kept for backward-compat: old code used Brush border — now maps to flat borderColor
    val cardBorderBrush: androidx.compose.ui.graphics.Brush get() = androidx.compose.ui.graphics.Brush.linearGradient(listOf(borderColor, borderColor))
    val cardBorderColor: Color get() = borderColor
    val backgroundColor: Color get() = when {
        isDark && amoledDark -> Color(0xFF000000)
        isDark -> DsNeutral.BackgroundDark
        else -> DsNeutral.BackgroundLight
    }
    /**
     * پس‌زمینهٔ پشتِ لایهٔ مقیاس‌پذیرِ ریشه (کوچک‌شدنِ صفحه زیر شیت).
     * همیشه رنگِ پس‌زمینهٔ خودِ تم است — نه سیاهِ ثابت: جعبهٔ ریشه روی
     * پس‌زمینهٔ تم می‌نشیند و هر بخشی که پس‌زمینهٔ خودش را نکشد از همین
     * دیده می‌شود، پس سیاهِ ثابت در تمِ روشن شکاف‌های سیاه می‌ساخت.
     */
    val backdropColor: Color get() = backgroundColor
    val searchBgColor: Color get() = when {
        // AMOLED: سطحِ داخلی باید از کارت (0xFF131316) جدا دیده شود؛
        // 0xFF121212 فقط 1.01 نسبت داشت و عملاً یکی بود. این پله 1.12 است
        // و بوردرِ موییِ کنترل‌ها جدایی را کامل می‌کند.
        isDark && amoledDark -> Color(0xFF1E1E22)
        isDark -> DsNeutral.SurfaceMutedDark
        else -> DsNeutral.SurfaceMutedLight
    }
    val dialogBgColor: Color get() = when {
        isDark && amoledDark -> Color(0xFF080808)
        isDark -> Color(0xFF141E33)
        else -> DsNeutral.SurfaceLight
    }
}

val LocalThemeState = compositionLocalOf { ThemeState() }

/**
 * پس‌زمینهٔ یک سطحِ «انتخاب‌شدنی» (چیپِ فیلتر، سگمنت، تبِ فعال، روزِ تقویم…).
 *
 * انتخاب‌شده: گرادیانِ سطحِ اصلی + لبهٔ شیشه‌ایِ سفید — همان زبانِ دکمهٔ اصلی.
 * عادی: رنگِ تختِ [idle] و در صورتِ وجود حاشیهٔ [idleBorder].
 * تابعِ معمولی است (نه Composable) تا وسطِ زنجیرهٔ Modifier بنشیند.
 */
fun Modifier.primarySurface(
    theme: ThemeState,
    selected: Boolean,
    shape: Shape,
    idle: Color,
    idleBorder: Color? = null,
    idleBorderWidth: Dp = DsBorder.Hairline
): Modifier = this.composed {
    // Selection crossfades: idle surface stays underneath and the
    // primary gradient fades over it (alpha read in draw phase),
    // border colour/width glide with it. Reduce-motion specs are
    // zero-duration, so the swap is instant there.
    val selectedAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.quick(),
        label = "primarySurfaceAlpha"
    )
    val borderColor = com.mrm.pgmanager.ui.designsystem.dsAnimateColor(
        if (selected) theme.primaryEdge else idleBorder ?: Color.Transparent,
        "primarySurfaceBorder"
    )
    val borderWidth by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (selected) 1.dp else idleBorderWidth,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.quick(),
        label = "primarySurfaceBorderWidth"
    )
    Modifier
        .background(idle, shape)
        .drawBehind {
            val alpha = selectedAlpha.value
            if (alpha > 0f) {
                drawOutline(
                    outline = shape.createOutline(this.size, layoutDirection, this),
                    brush = theme.primaryBrush,
                    alpha = alpha
                )
            }
        }
        .border(BorderStroke(borderWidth, borderColor), shape)
}

val GlassGreen = DsSemantic.Success
val GlassAmber = DsSemantic.Warning
val GlassRed = DsSemantic.Danger
val GlassViolet = DsSemantic.Violet
val GlassShape = DsRadius.Lg
val PremiumCardShape = DsRadius.Lg

/**
 * همهٔ نقش‌های Material3 از توکن‌های خودِ تم پر می‌شوند. قبلاً فقط هشت نقش
 * داده می‌شد و بقیه (secondaryContainer، surfaceVariant، errorContainer،
 * outline و…) پیش‌فرضِ بنفشِ Material می‌ماندند و از کامپوننت‌های آماده
 * (چیپ، منو، اسنک‌بار، دیالوگ) نشت می‌کردند.
 *
 * هر جفتِ (نقش، onنقش) باید AA متن باشد و خودِ نقش هم وقتی پیش‌زمینهٔ
 * کامپوننتِ آماده است (متنِ TextButton، نشانگرِ پیشرفت، اسلایدر) روی
 * سطح خوانا باشد: `primary` خامِ طلایی روی سفید ۱٫۵۳ بود و جفتِ بنفش
 * (سفید روی بنفشِ خام ۴٫۲۳، سفید روی بنفشِ روشن در تمِ تیره ~۱٫۳) زیر
 * AA می‌افتاد. پس primary همان [accentTextColor] گاردشده است و محتوای
 * رویش سفید (روشن) / سرمه‌ای (تیره) — هر دو به‌خاطرِ گاردِ accentText
 * روی بدترین سطح، روی خودش هم ≥۴٫۵ می‌دهند. secondary هم همان رنگِ
 * گاردشده است تا هم جفتش و هم نقشِ پیش‌زمینه‌اش معتبر بماند.
 */
internal fun ThemeState.materialColorScheme(): ColorScheme {
    val container = if (isDark) searchBgColor else accentLight
    val onContainer = Color(WcagContrast.forTextOn(accentPrimary.toArgb(), container.toArgb()))
    val errorContainer = if (isDark) Color(0xFF3B1113) else DsSemantic.DangerBg
    val onErrorContainer = Color(
        WcagContrast.forTextOn(DsSemantic.Danger.toArgb(), errorContainer.toArgb())
    )
    // inversePrimary روی inverseSurface (= inkColor) می‌نشیند، نه روی سطحِ
    // خودِ تم؛ گارد باید روی همان سطح باشد (در تمِ تیره accentText روشن
    // روی ink روشن می‌افتاد).
    val inversePrimary = Color(WcagContrast.forTextOn(accentPrimary.toArgb(), inkColor.toArgb()))
    val onPrimaryRole = if (isDark) DsAccent.OnAccentInk else DsNeutral.SurfaceLight
    return if (isDark) {
        darkColorScheme(
            primary = accentTextColor,
            onPrimary = onPrimaryRole,
            primaryContainer = container,
            onPrimaryContainer = onContainer,
            inversePrimary = inversePrimary,
            secondary = accentTextColor,
            onSecondary = onPrimaryRole,
            secondaryContainer = container,
            onSecondaryContainer = onContainer,
            tertiary = mutedColor,
            onTertiary = cardSurfaceColor,
            tertiaryContainer = searchBgColor,
            onTertiaryContainer = inkColor,
            background = backgroundColor,
            onBackground = inkColor,
            surface = dialogBgColor,
            onSurface = inkColor,
            surfaceVariant = searchBgColor,
            onSurfaceVariant = mutedColor,
            surfaceTint = accentTextColor,
            inverseSurface = inkColor,
            inverseOnSurface = backgroundColor,
            error = dangerTextColor,
            onError = Color(0xFF1A0505),
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = controlBorderColor,
            outlineVariant = borderColor,
            scrim = DsNeutral.Black,
            surfaceBright = cardBgColor,
            surfaceDim = backgroundColor,
            surfaceContainer = cardSurfaceColor,
            surfaceContainerHigh = cardBgColor,
            surfaceContainerHighest = searchBgColor,
            surfaceContainerLow = dialogBgColor,
            surfaceContainerLowest = backgroundColor
        )
    } else {
        lightColorScheme(
            primary = accentTextColor,
            onPrimary = onPrimaryRole,
            primaryContainer = container,
            onPrimaryContainer = onContainer,
            inversePrimary = inversePrimary,
            secondary = accentTextColor,
            onSecondary = onPrimaryRole,
            secondaryContainer = container,
            onSecondaryContainer = onContainer,
            tertiary = mutedColor,
            onTertiary = DsNeutral.SurfaceLight,
            tertiaryContainer = searchBgColor,
            onTertiaryContainer = inkColor,
            background = backgroundColor,
            onBackground = inkColor,
            surface = cardSurfaceColor,
            onSurface = inkColor,
            surfaceVariant = searchBgColor,
            onSurfaceVariant = mutedColor,
            surfaceTint = accentTextColor,
            inverseSurface = inkColor,
            inverseOnSurface = backgroundColor,
            error = dangerTextColor,
            onError = DsNeutral.SurfaceLight,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = controlBorderColor,
            outlineVariant = borderColor,
            scrim = DsNeutral.Black,
            surfaceBright = cardSurfaceColor,
            surfaceDim = backgroundColor,
            surfaceContainer = cardSurfaceColor,
            surfaceContainerHigh = searchBgColor,
            surfaceContainerHighest = searchBgColor,
            surfaceContainerLow = backgroundColor,
            surfaceContainerLowest = cardSurfaceColor
        )
    }
}

@Composable
fun LiquidGlassTheme(
    themeState: ThemeState,
    drawBackground: Boolean = true,
    content: @Composable () -> Unit
) {
    val colors = themeState.materialColorScheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                // رنگِ نوارها دیگر اینجا ست نمی‌شود؛ شفافیت را `enableEdgeToEdge()`
                // در MainActivity می‌دهد. اینجا فقط روشن/تیره بودنِ آیکون‌های
                // نوار را با تمِ خودِ اپ (نه تمِ سیستم) هماهنگ می‌کنیم.
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !themeState.isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !themeState.isDark
            }
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val store = androidx.compose.runtime.remember { com.mrm.pgmanager.data.storage.SessionStore(context) }
    val savedLang = store.readAppLanguage()
    val systemLocale = android.os.Build.VERSION.SDK_INT.let {
        if (it >= 24) context.resources.configuration.locales.get(0)
        else @Suppress("DEPRECATION") context.resources.configuration.locale
    } ?: java.util.Locale.getDefault()
    val isRtl = com.mrm.pgmanager.utils.LocaleHelper.isRtl(savedLang, systemLocale)
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    // Accent (lamp/custom colour) change blends instead of snapping:
    // while the animated accent differs from the target, provide a
    // copy carrying it; at rest the exact original state is provided
    // again, so derived lamp colours are never permanently altered.
    // Dark/light palette itself is boolean-derived and stays instant
    // (a whole-UI snapshot crossfade would fight sheets/dialogs).
    val animatedAccent by androidx.compose.animation.animateColorAsState(
        targetValue = themeState.accentPrimary,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.normal(),
        label = "themeAccent"
    )
    val providedTheme = if (animatedAccent == themeState.accentPrimary) themeState
        else themeState.copy(customColor = animatedAccent)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalThemeState provides providedTheme,
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(colorScheme = colors) {
            if (drawBackground) {
                Box(modifier = Modifier.fillMaxSize().background(themeState.backgroundColor)) {
                    content()
                }
            } else {
                Box(modifier = Modifier, contentAlignment = Alignment.Center) {
                    content()
                }
            }
        }
    }
}
