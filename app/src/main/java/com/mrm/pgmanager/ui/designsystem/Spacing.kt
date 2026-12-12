package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.unit.dp

/**
 * مقیاسِ فاصله — **قانونِ استفاده (مرحلهٔ ۱ پولیش):**
 * پله‌های اصلیِ چیدمان فقط این‌هایند: ۴/۸/۱۲/۱۶/۲۰/۲۴/۳۲.
 * پله‌های ریز (۲/۶/۱۰) فقط برای فاصله‌های *داخلِ* یک کامپوننت‌اند (بین آیکون و
 * متن، پدینگِ بج…)، نه برای فاصلهٔ بینِ بخش‌ها و کارت‌ها. مقدارِ خامِ `dp`
 * در صفحه‌ها ممنوع است مگر اندازهٔ خودِ یک عنصر (ارتفاع/عرض) باشد.
 */
object DsSpacing {
    val Xxs = 2.dp
    val Xs = 4.dp
    val Sm = 6.dp
    val Md = 8.dp
    val Mid = 10.dp        // بین Md و Lg — دومین مقدار پرتکرارِ فاصله در اپ
    val Lg = 12.dp
    val Xl = 16.dp
    val Xxl = 20.dp
    val Xxxl = 24.dp
    val X4l = 32.dp

    val Screen = 14.dp          // horizontal screen gutter - matches PG compact feel
    val Card = 12.dp            // card internal padding
    val CardGap = 8.dp          // gap between cards
    val SectionGap = 12.dp      // gap between sections
    val Dialog = 18.dp           // ریشهٔ دیالوگ (۵ ریشهٔ ۱۸dp)
    val FieldHorizontal = 12.dp
    // کپسولِ ناوبری: چیپِ ۴۸ + پدینگِ داخلیِ ۶×۲ = ۶۰ ارتفاع، با حاشیهٔ
    // پایینیِ ۱۰ روی محتوا می‌نشیند ⇒ لبهٔ بالاییِ بصری‌اش ۷۰dp بالای لبهٔ
    // پایین است (بدونِ اینستِ نوارِ سیستم؛ پدینگِ بالای کپسول شفاف است و
    // لبه را بالا نمی‌برد). فاصلهٔ محتوای پایانی باید از آن رد شود، یک گپِ
    // خوانا بگذارد و اینستِ نوارِ سیستم را هم جبران کند (کپسول برایش پد
    // می‌گیرد، محتوای صفحه نه)؛ مقدارِ قبلی (۷۰) کارتِ آخر را زیرِ کپسول
    // می‌گذاشت و FAB کاربران (۷۲) داخلِ نوارِ کپسول می‌افتاد.
    val NavCapsuleHeight = 60.dp
    val NavCapsuleBottomMargin = 10.dp
    val NavClearance = 92.dp     // ۷۰ (لبهٔ کپسول) + ۱۲ گپ + ۱۰ سهمِ اینست
    val FabClearance = 92.dp     // لنگرِ FAB بالای کپسول، با همان گپ
}
