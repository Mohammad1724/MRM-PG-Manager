package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.utils.normalizePersianDigits
import kotlin.math.abs

/** اعتبارسنجیِ مستقل از پاک‌سازیِ حین تایپ؛ ورودی نامعتبر هیچ‌وقت به عددِ اشباع‌شده تبدیل نشود. */
internal fun parseBulkUserAmount(raw: String, kind: String): Double? {
    val text = com.mrm.pgmanager.utils.normalizeDecimalInput(raw).trim()
    if (kind == "days") {
        val days = text.toIntOrNull() ?: return null
        return days.takeIf { it != 0 && it != Int.MIN_VALUE }?.toDouble()
    }
    if (kind != "data" || !Regex("-?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)").matches(text)) return null
    val amount = text.toDoubleOrNull() ?: return null
    val bytes = amount * 1_073_741_824.0
    return amount.takeIf { it.isFinite() && abs(bytes) >= 1.0 && abs(bytes) < Long.MAX_VALUE.toDouble() }
}

/** سرریز یا رسیدن به سقفِ نامعتبر پیش‌نمایشِ جعلی نسازد؛ پاسخ پنل مرجع نهایی است. */
internal fun previewBulkDataLimit(current: Long, amount: Double): Long {
    if (current <= 0L) return current
    return try {
        Math.addExact(current, (amount * 1_073_741_824.0).toLong()).takeIf { it > 0L } ?: current
    } catch (_: ArithmeticException) { current }
}
