package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * PasarGuard faithful design tokens — clean, minimal, light, professional.
 * Background: off-white, Surface: white, Border: very subtle gray.
 * Accent: warm golden yellow, used sparingly.
 */

/** Core neutral palette — matched to PasarGuard screenshots. */
object DsNeutral {
    val Black = Color(0xFF000000)
    val Ink = Color(0xFF1A1F2E)           // primary text - very dark gray, not black
    val InkSoft = Color(0xFF2E3440)
    val Muted = Color(0xFF6B7280)         // secondary — medium gray, 4.83 on white ✓ AA
    /**
     * نامِ قدیمی برای خاکستریِ روشن. **دیگر برای متنِ خواندنی استفاده نشود**:
     * روی سفید فقط 2.54 می‌دهد (زیر AA). نقشِ مجازش «عنصرِ غیرفعال» است
     * (فاز ۷.۱) — به همین دلیل نامِ معنادارِ [DisabledText] هم اضافه شده.
     */
    val MutedLight = Color(0xFF9CA3AF)
    /** متنِ عناصرِ غیرفعال — طبق WCAG مشمولِ آستانهٔ کنتراست نیست. */
    val DisabledText = Color(0xFF9CA3AF)
    /** متنِ ثالثیه (زیرنویسِ کارت‌ها/راهنماهای ریز) — 5.98 روی سفید ✓ AA. */
    val Tertiary = Color(0xFF5B6472)
    /**
     * مرزِ کنترلِ فرم (ورودی، دکمهٔ خط‌دار، دراپ‌داون).
     *
     * عدد پیشنهادیِ سند `#8B93A1` بود (3.09 روی سفید) ولی روی **پس‌زمینهٔ
     * صفحه** (`#F8F9FA`) به 2.94 می‌افتاد و AA را رد می‌کرد؛ همان ورودی‌ها
     * هم روی همین پس‌زمینه می‌نشینند. `#858D9B` هر سه سطح را پاس می‌کند:
     * سفید 3.34 · پس‌زمینهٔ صفحه 3.17 · پس‌زمینهٔ فیلد 3.20.
     */
    val ControlBorder = Color(0xFF858D9B)
    /**
     * مرزِ کنترل در تمِ تیره. «سفیدِ ۱۴٪» قبلی روی سطحِ تیره فقط ۱.۵ می‌داد؛
     * این معادلِ ترکیبِ سفیدِ ۳۸٪ روی `SurfaceDark` است (3.59 ✓).
     */
    val ControlBorderDark = Color(0xFF6B7690)
    val MutedOnDark = Color(0xFF9FB0CC)
    val HairlineLight = Color(0xFFDFE3E9) // border — یک پله عمیق‌تر شد تا کارت روی پس‌زمینه مرزِ خوانا داشته باشد
    val HairlineSubtle = Color(0xFFEEF0F3)
    val SurfaceLight = Color(0xFFFFFFFF)  // cards
    val SurfaceMutedLight = Color(0xFFF2F4F7) // inputs, subtle bg — از سفیدِ کارت یک پلهٔ محسوس تیره‌تر تا فیلد روی شیت گم نشود
    val BackgroundLight = Color(0xFFF8F9FA)   // page bg — very light gray
    val BackgroundAlt = Color(0xFFF3F4F6)

    // رنگ‌هایی که پیش‌تر در کامپوننت‌ها هاردکد بودند (پاس UI مرحلهٔ ۱ — مقدارها عیناً حفظ شده‌اند).
    val TileBorderDark = Color(0xFF525F7E)     // بوردرِ کاشی‌ها، تمِ تیره (DialogComponents)
    val TileBorderLight = Color(0xFF9C978C)    // بوردرِ کاشی‌ها، تمِ روشن
    val CheckboxBgDark = Color(0xFF323A52)     // پس‌زمینهٔ چک‌باکسِ انتخاب‌نشده، تمِ تیره
    val CheckboxBorderDark = Color(0xFF8891AC) // بوردرِ چک‌باکسِ انتخاب‌نشده، تمِ تیره
    val CheckboxBorderLight = Color(0xFFB8BBC2) // بوردرِ چک‌باکسِ انتخاب‌نشده، تمِ روشن
    val ChartGridDark = Color(0xFF374151)      // خطوطِ گریدِ نمودارِ مصرف، تمِ تیره

    val SurfaceDark = Color(0xFF141E33)
    val SurfaceSoftDark = Color(0xFF1B2742)
    val SurfaceMutedDark = Color(0xFF232F4E)
    val BackgroundDark = Color(0xFF0A0F1E)
    val AmoledBlack = Color(0xFF000000)
    val InkDark = Color(0xFFF2F3F5)
}

/** Semantic status — soft, desaturated to match PG. */
object DsSemantic {
    val Success = Color(0xFF16A34A)        // green for active/traffic — آیکون/گرافیک
    /** سبزِ **متن** روی سطحِ روشن — 5.02 روی سفید ✓ AA (نگه‌داشتنِ ۱۶A۳۴A برای آیکون). */
    val SuccessText = Color(0xFF15803D)
    val SuccessBg = Color(0xFFDCFCE7)
    val SuccessBorder = Color(0xFFBBF7D0)
    val Warning = Color(0xFFD97706)        // کهرباییِ آیکون/گرافیک
    /** کهرباییِ **متن** روی سطحِ روشن — 5.02 روی سفید ✓ AA. */
    val WarningText = Color(0xFFB45309)
    val WarningBg = Color(0xFFFEF3C7)
    val Danger = Color(0xFFDC2626)
    val DangerBg = Color(0xFFFEE2E2)
    val Info = Color(0xFF2563EB)
    val DangerSoft = Color(0xFF7A7886)
    val Violet = Color(0xFF7C3AED)
    val Disabled = Color(0xFF8A8A8A)        // وضعیتِ غیرفعال (خاکستریِ روشن/تیره)
    val WarningBorder = Color(0xFFFDE68A)    // حاشیهٔ روی WarningBg
    val OnWarning = Color(0xFF92400E)        // متن/آیکون روی WarningBg
    val DangerBorder = Color(0xFFFECACA)     // حاشیهٔ روی DangerBg
    val OnSuccess = Color(0xFF166534)        // متن روی SuccessBg
}

/** Brand accent — PasarGuard golden yellow. */
object DsAccent {
    val Gold = Color(0xFFFACC15)          // primary button, selected states
    val GoldDeep = Color(0xFFEAB308)      // pressed
    val GoldLight = Color(0xFFFEF9C3)     // light tint bg
    val GoldSoft = Color(0xFFFEF08A)
    val GoldSpotHigh = Color(0x33FACC15)
    val GoldSpotLow = Color(0x0FFACC15)
    val OnAccent = Color(0xFF1A1A1A)
    /** متنِ گرمِ تیره روی اکسنت‌های روشن (زرد/طلایی) — همان قهوه‌ایِ سوخته‌ای که قبلاً هاردکد بود. */
    val OnAccentWarm = Color(0xFF422006)
    val IconBg = Color(0xFFFFFBEB)        // faint yellow icon container bg
}

/**
 * پالتِ پیش‌نمایشِ چاپیِ فاکتور — عمداً جدا از تمِ اپ است (شبیه‌سازیِ برگهٔ چاپی،
 * همیشه روشن)، ولی از پاسِ UI مرحلهٔ ۴ دیگر هاردکدِ پراکنده نیست و همین‌جا
 * کنارِ بقیهٔ توکن‌ها زندگی می‌کند. مقدارها عیناً همان‌های قبلی‌اند.
 */
object DsInvoice {
    val Paper = Color(0xFFFFFFFF)
    val Border = Color(0xFFE8E8EC)
    val RowBg = Color(0xFFF8F8FA)
    val BrandBg = Color(0xFFFFF8E1)
    val Brand = Color(0xFFF4C928)
    val BrandDeep = Color(0xFFD4A800)
    val Ink = Color(0xFF202124)
    val Muted = Color(0xFF74757B)
    val Danger = Color(0xFFC93B3B)
    val Success = Color(0xFF1A8C5B)
    val Faint = Color(0xFFA09C94)
    /** پس‌زمینهٔ ردیف‌های فرمِ فاکتور در تمِ تیره (در تمِ روشن [RowBg]). */
    val DarkRowTint: Color = Color.White.copy(alpha = 0.04f)
    /** اندازهٔ نشانِ برندِ فروشنده روی برگه — بیرون از مقیاسِ تایپوگرافیِ اپ، مخصوصِ چاپ. */
    val BrandMark = 26.sp
}

/** آلفاهای معناییِ کامپوننت‌های شیشه‌ای (فقط ثابت‌هایی که واقعاً استفاده می‌شوند). */
object DsGlass {
    const val RippleContentAlpha = 0.22f
    const val DisabledAlpha = 0.50f

    // دکمهٔ شیشه‌ای: پرکننده و لبهٔ «سکه»ی آیکون، شفافیتِ فلش.
    const val CoinFillAlpha = 0.22f
    const val CoinEdgeAlpha = 0.60f
    const val ChevronAlpha = 0.75f
}

/** Elevation — extremely subtle, barely there. */
object DsElevation {
    data class Shadow(val ambient: Float, val spot: Float)
    val Flat = Shadow(0f, 0f)
    val Low = Shadow(0.5f, 1f)
    val Medium = Shadow(1f, 3f)
    val High = Shadow(2f, 6f)
}

/** Border widths — thin & precise. */
object DsBorder {
    val Hairline = 0.7.dp
    val Thin = 1.dp
    val Default = 1.dp
    val Focus = 1.2.dp
}

