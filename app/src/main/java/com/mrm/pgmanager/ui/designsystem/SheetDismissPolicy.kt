package com.mrm.pgmanager.ui.designsystem

/**
 * لنگرهای شیت از اندازه‌گیریِ همان Surface محاسبه می‌شوند، نه از آفستِ متحرک.
 * متریال ۱.۳ با skipPartiallyExpanded=true همین دو لنگر را می‌سازد:
 * Hidden = maxHeight و Expanded = max(0, maxHeight - sheetHeight).
 */
internal class SheetDismissPolicy {
    private var expanded = Float.NaN
    private var hidden = Float.NaN

    fun updateLayout(fullHeight: Int, sheetHeight: Int) {
        if (fullHeight <= 0 || sheetHeight <= 0) {
            expanded = Float.NaN
            hidden = Float.NaN
            return
        }
        hidden = fullHeight.toFloat()
        expanded = (fullHeight - sheetHeight).coerceAtLeast(0).toFloat()
    }

    fun allowsHide(offset: Float?): Boolean {
        if (offset == null || !offset.isFinite() || !expanded.isFinite() || !hidden.isFinite()) {
            // پیش از اندازه‌گیری، بستنِ ژستی تأیید نمی‌شود؛ دکمه‌های صریحِ صفحه
            // همچنان می‌توانند خودِ پنجره را از composition بردارند.
            return false
        }
        val distance = offset - expanded
        val travel = hidden - expanded
        // بستنِ صریح در حالتِ کاملاً باز مجاز است. حتی جابه‌جاییِ مثبتِ کمتر
        // از یک پیکسل، «حالتِ استراحت» نیست؛ flick نباید از این راه دور بزند.
        return distance <= 0f || distance >= travel * DismissFraction
    }

    private companion object {
        // تصمیمِ کاربر (۲۰۲۶-۱۲-۰۶): بستن با درگ از ۲۵٪ ارتفاعِ شیت.
        const val DismissFraction = 0.25f
    }
}
