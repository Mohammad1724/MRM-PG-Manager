package com.mrm.pgmanager.utils

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * تقویمِ شمسی.
 *
 * نکتهٔ مهم دربارهٔ ارقام: اپ locale پیش‌فرض را روی `fa` می‌گذارد و در اندروید
 * `String.format` بدونِ Locale صریح با `%d` ارقامِ **فارسی** (۰۱۲…) تولید می‌کند.
 * رشته‌های این فایل خوراکِ `LocalDate.parse` و بدنهٔ API هستند، پس همیشه با
 * [Locale.US] ساخته می‌شوند تا ASCII بمانند؛ قبلاً همین باعث می‌شد انتخابِ تاریخ
 * از تقویمِ ویرایشگر در حالتِ فارسی بی‌صدا خالی شود (`parse` روی «۲۰۲۶-۱۱-۰۱»
 * می‌شکست). نمایشِ فارسیِ ارقام کارِ لایهٔ UI است ([localizeDigits]).
 */
object JalaliCalendar {
    data class Date(val year: Int, val month: Int, val day: Int) {
        /** همیشه با ارقامِ لاتین (`1405/08/10`) — قابلِ پارس در هر locale. */
        override fun toString(): String = "%04d/%02d/%02d".format(Locale.US, year, month, day)
        /**
         * نامِ ماه در لایهٔ UI از منابع خوانده می‌شود (`jalali_months`)، چون
         * در انگلیسی باید «Farvardin» نوشته شود نه «فروردین».
         */
        fun monthIndex(): Int = (month - 1).coerceIn(0, 11)
    }
    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Date {
        val gDaysInMonth = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        val jDaysInMonth = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)
        val gy2 = gy - 1600; val gm2 = gm - 1; val gd2 = gd - 1
        var gDayNo = 365 * gy2 + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400
        for (i in 0 until gm2) gDayNo += gDaysInMonth[i]
        if (gm2 > 1 && ((gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0))) gDayNo++
        gDayNo += gd2
        var jDayNo = gDayNo - 79
        val jNp = jDayNo / 12053; jDayNo %= 12053
        var jy = 979 + 33 * jNp + 4 * (jDayNo / 1461)
        jDayNo %= 1461
        if (jDayNo >= 366) { jy += (jDayNo - 1) / 365; jDayNo = (jDayNo - 1) % 365 }
        var i = 0; while (i < 11 && jDayNo >= jDaysInMonth[i]) { jDayNo -= jDaysInMonth[i]; i++ }
        return Date(jy, i + 1, jDayNo + 1)
    }
    /** Uses the same conversion algorithm as the submitted date, including leap-year boundaries. */
    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        in 1..6 -> 31
        in 7..11 -> 30
        12 -> java.time.temporal.ChronoUnit.DAYS.between(
            LocalDate.parse(jalaliToGregorian(year, 12, 1)),
            LocalDate.parse(jalaliToGregorian(year + 1, 1, 1))
        ).toInt()
        else -> throw IllegalArgumentException("Invalid Jalali month")
    }

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): String {
        val safeJm = jm.coerceIn(1, 12)
        val safeJd = jd.coerceIn(1, 31)
        val jy2 = jy - 979; val jm2 = safeJm - 1; val jd2 = safeJd - 1
        val jDaysInMonth = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)
        var jDayNo = 365 * jy2 + (jy2 / 33) * 8 + (jy2 % 33 + 3) / 4
        for (i in 0 until jm2) jDayNo += jDaysInMonth[i]
        jDayNo += jd2
        var gDayNo = jDayNo + 79
        var gy = 1600 + 400 * (gDayNo / 146097); gDayNo %= 146097
        var leap = true
        if (gDayNo >= 36525) {
            gDayNo--; gy += 100 * (gDayNo / 36524); gDayNo %= 36524
            if (gDayNo >= 365) gDayNo++ else leap = false
        }
        gy += 4 * (gDayNo / 1461); gDayNo %= 1461
        if (gDayNo >= 366) { leap = false; gDayNo--; gy += gDayNo / 365; gDayNo %= 365 }
        val gDaysInMonth = intArrayOf(31, if (leap && ((gy % 4 == 0 && gy % 100 != 0) || gy % 400 == 0)) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var i = 0; while (i < 12 && gDayNo >= gDaysInMonth[i]) { gDayNo -= gDaysInMonth[i]; i++ }
        return "%04d-%02d-%02d".format(Locale.US, gy, i + 1, gDayNo + 1)
    }

    /** ارقامِ لاتین → فارسی، فقط وقتی زبانِ برنامه فارسی است؛ وگرنه دست‌نخورده. */
    fun localizeDigits(s: String, locale: Locale = Locale.getDefault()): String =
        if (locale.language == "fa") CardText.toPersianDigits(s) else s

    /**
     * تاریخِ نمایشیِ شمسی از یک تاریخ/زمانِ میلادی — **فقط برای نمایش**.
     *
     * - ورودیِ کاملِ پنل (`2026-11-01T20:29:59Z` یا با offset) اول به روزِ محلیِ
     *   دستگاه تبدیل می‌شود، نه اینکه ۱۰ کاراکترِ اولش بریده شود؛ برای ایران
     *   (UTC+3:30) تاریخ‌های نزدیکِ نیمه‌شب یک روز عقب می‌افتادند.
     * - در حالتِ فارسی ارقام فارسی‌اند (همان چیزی که کاربر تا حالا می‌دید)؛
     *   برای منطق/ذخیره‌سازی از [Date.toString] یا [shamsiToIso] استفاده کنید.
     */
    fun isoToShamsi(iso: String?): String {
        if (iso.isNullOrBlank() || iso == "0" || iso == "null") return ""
        val normalized = normalizePersianDigits(iso).trim()
        if (normalized.isBlank() || normalized == "0" || normalized == "null") return ""
        val local: LocalDate? = if (normalized.length > 10) {
            DateLogic.parseOnlineAtMillis(normalized)?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        } else null
        if (local != null) return localizeDigits(gregorianToJalali(local.year, local.monthValue, local.dayOfMonth).toString())
        val parts = normalized.take(10).split("-")
        if (parts.size != 3) return localizeDigits(normalized.take(10))
        val gy = parts[0].toIntOrNull() ?: return localizeDigits(normalized.take(10))
        val gm = parts[1].toIntOrNull() ?: return localizeDigits(normalized.take(10))
        val gd = parts[2].toIntOrNull() ?: return localizeDigits(normalized.take(10))
        return localizeDigits(gregorianToJalali(gy, gm, gd).toString())
    }
    fun shamsiToIso(shamsi: String): String {
        if (shamsi.isBlank()) return ""
        val normalized = normalizePersianDigits(shamsi).trim()
        if (normalized.isBlank()) return ""
        // اگر ورودی از قبل میلادی است (yyyy-MM-dd) با سال ۱۹۰۰-۲۱۰۰، همان را برگردان
        if (normalized.matches(Regex("\\d{4}-\\d{2}-\\d{2}.*"))) {
            val y = normalized.take(4).toIntOrNull()
            if (y != null && y in 1900..2100) return normalized.take(10)
        }
        if (normalized.matches(Regex("\\d{4}/\\d{2}/\\d{2}"))) {
            val y = normalized.take(4).toIntOrNull()
            if (y != null && y in 1900..2100) return normalized.replace("/", "-").take(10)
        }
        val clean = normalized.replace("-", "/").split("/")
        if (clean.size != 3) return normalized
        val jy = clean[0].toIntOrNull() ?: return normalized
        val jm = clean[1].toIntOrNull() ?: return normalized
        val jd = clean[2].toIntOrNull() ?: return normalized
        // فقط اگر سال در بازه جلالی معتبر باشد تبدیل کن
        return if (jy in 1300..1500 && jm in 1..12 && jd in 1..31) {
            jalaliToGregorian(jy, jm, jd)
        } else if (jy in 1900..2100) {
            "%04d-%02d-%02d".format(Locale.US, jy, jm.coerceIn(1, 12), jd.coerceIn(1, 31))
        } else {
            normalized
        }
    }
    /**
     * تاریخ‌وساعتِ نمایشی از epoch: فارسی = شمسی با ارقام فارسی، انگلیسی =
     * میلادی با ارقام لاتین. (پیش‌نمایش پشتیبان قبلاً همیشه میلادیِ لاتین بود.)
     */
    fun formatEpochDateTime(epochMillis: Long, isFa: Boolean): String {
        val zoned = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
        val time = "%02d:%02d".format(Locale.US, zoned.hour, zoned.minute)
        return if (isFa) {
            val jalali = gregorianToJalali(zoned.year, zoned.monthValue, zoned.dayOfMonth)
            CardText.toPersianDigits("$jalali $time")
        } else {
            "%04d/%02d/%02d %s".format(
                Locale.US, zoned.year, zoned.monthValue, zoned.dayOfMonth, time
            )
        }
    }

    /**
     * Column of the 1st of a Jalali month in a Saturday-first week
     * (0 = Saturday … 6 = Friday), via the Gregorian equivalent.
     */
    fun firstDayWeekdayOffset(year: Int, month: Int): Int {
        val gregorian = LocalDate.parse(jalaliToGregorian(year, month, 1))
        // DayOfWeek: Monday=1 … Sunday=7; Saturday-first shifts by one.
        return (gregorian.dayOfWeek.value + 1) % 7
    }

    fun todayJalali(): Date {
        val today = LocalDate.now()
        return gregorianToJalali(today.year, today.monthValue, today.dayOfMonth)
    }
    fun addDaysToIso(iso: String?, daysToAdd: Int): String {
        val baseDate = if (iso.isNullOrBlank() || iso == "0" || iso == "null") LocalDate.now()
        else runCatching { LocalDate.parse(normalizePersianDigits(iso).take(10)) }.getOrDefault(LocalDate.now())
        return baseDate.plusDays(daysToAdd.toLong()).toString()
    }
}

private fun faNum(n: Long): String = n.toString().map { if (it in '0'..'9') ('۰' + (it - '0')) else it }.joinToString("")

/**
 * ماژول‌محور (نه private) تا SessionStore هم بتواند همین منطقِ پارس را برای بازسازیِ isOnline از کش استفاده کند.
 *
 * هم‌راستا با fallbackِ `PanelApi.parseUser`: علاوه‌بر ISO-instant (با Z) و
 * timestamp، حالتِ naive datetime (بدونِ timezone، مثلِ `"2024-01-15 10:30:00"`)
 * را هم با `LocalDateTime` + zoneِ دستگاه پوشش می‌دهد — قبلاً این تابع فقط
 * حالتِ اول و سوم را می‌فهمید و برای naive همیشه null برمی‌گرداند.
 */
internal fun parseOnlineMillis(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    // منطقِ واحد در DateLogic (offset/Z، naive = UTC مطابقِ پنل، timestamp).
    return DateLogic.parseOnlineAtMillis(normalizePersianDigits(raw))
}

/** متنِ «آخرین آنلاین» به فارسی: آنلاین / X دقیقه پیش / X ساعت پیش / X روز پیش / ... */
fun lastSeenText(onlineAt: String?, isOnline: Boolean): String {
    val isFa = java.util.Locale.getDefault().language == "fa"
    if (isOnline) return if (isFa) "آنلاین" else "Online"
    val millis = parseOnlineMillis(onlineAt) ?: return if (isFa) "آخرین آنلاین: نامشخص" else "Last seen: Unknown"
    val diffMin = (System.currentTimeMillis() - millis) / 60000L
    if (diffMin <= 0L) return if (isFa) "آنلاین" else "Online"
    return if (isFa) {
        when {
            diffMin < 1L -> "هم‌اکنون"
            diffMin < 60L -> "${faNum(diffMin)} دقیقه پیش"
            diffMin < 1440L -> "${faNum(diffMin / 60L)} ساعت پیش"
            diffMin < 1440L * 30L -> "${faNum(diffMin / 1440L)} روز پیش"
            diffMin < 1440L * 365L -> "${faNum(diffMin / (1440L * 30L))} ماه پیش"
            else -> "${faNum(diffMin / (1440L * 365L))} سال پیش"
        }
    } else {
        when {
            diffMin < 1L -> "Just now"
            diffMin < 60L -> "$diffMin minutes ago"
            diffMin < 1440L -> "${diffMin / 60L} hours ago"
            diffMin < 1440L * 30L -> "${diffMin / 1440L} days ago"
            diffMin < 1440L * 365L -> "${diffMin / (1440L * 30L)} months ago"
            else -> "${diffMin / (1440L * 365L)} years ago"
        }
    }
}

/**
 * فرمتِ کوتاهِ «آخرین آنلاین»:
 * انگلیسی: Online / 4m / 4h / 4d / 4w / 3mo / 1y
 * فارسی: آنلاین / ۴ دقیقه / ۴ ساعت / ۴ روز / ۴ هفته / ۳ ماه / ۱ سال
 * (قبلاً در حالتِ فارسی هم پسوندِ لاتین و ارقامِ لاتین برمی‌گشت — BUG_AUDIT #14)
 */
fun lastSeenShort(onlineAt: String?, isOnline: Boolean): String {
    val isFa = java.util.Locale.getDefault().language == "fa"
    if (isOnline) return if (isFa) "آنلاین" else "Online"
    val millis = parseOnlineMillis(onlineAt) ?: return ""
    val diffMin = (System.currentTimeMillis() - millis) / 60000L
    if (diffMin <= 0L) return if (isFa) "آنلاین" else "Online"
    val value: Long
    val unit: String
    when {
        diffMin < 60L -> { value = diffMin; unit = if (isFa) "دقیقه" else "m" }
        diffMin < 1440L -> { value = diffMin / 60L; unit = if (isFa) "ساعت" else "h" }
        diffMin < 10080L -> { value = diffMin / 1440L; unit = if (isFa) "روز" else "d" }
        diffMin < 43200L -> { value = diffMin / 10080L; unit = if (isFa) "هفته" else "w" }
        diffMin < 525600L -> { value = diffMin / 43200L; unit = if (isFa) "ماه" else "mo" }
        else -> { value = diffMin / 525600L; unit = if (isFa) "سال" else "y" }
    }
    // فارسی با فاصله و ارقامِ فارسی؛ لاتین چسبیده به واحد مثلِ قبل (4m).
    return if (isFa) "${faNum(value)} $unit" else "$value$unit"
}
