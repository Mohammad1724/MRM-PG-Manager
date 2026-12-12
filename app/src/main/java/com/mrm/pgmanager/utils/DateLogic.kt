package com.mrm.pgmanager.utils

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * منطق خالص محاسبات تاریخ/انقضای اشتراک — بدون وابستگی به اندروید تا قابل تست واحد باشد.
 * تمام توابع از «امروز» به وقت دستگاه استفاده می‌کنند (مثل بقیهٔ برنامه).
 */
object DateLogic {

    /**
     * پنجرهٔ «آنلاین» — دقیقاً همان `_ONLINE_USERS_WINDOW = 2 min` پنل (`app/db/crud/user.py`).
     * قبلاً ۵ دقیقه بود و شمارندهٔ آنلاینِ اپ با «کاربران آنلاین» خودِ پنل نمی‌خواند.
     */
    const val ONLINE_WINDOW_MS: Long = 2L * 60L * 1000L

    /**
     * `online_at` پنل → epoch millis. پنل تاریخ‌ها را آگاه از timezone می‌دهد
     * (`2026-09-29T07:20:04Z` یا با offset مثل `+03:30`)؛ رشتهٔ بدونِ timezone را — مطابق
     * قراردادِ خودِ پنل (`fix_datetime_timezone`) — UTC فرض می‌کنیم، نه وقتِ محلیِ گوشی؛
     * وگرنه در ایران (UTC+3:30) هر کاربرِ آنلاینی ۳٫۵ ساعت «پیش» دیده می‌شد.
     * timestamp عددی (ثانیه یا میلی‌ثانیه) هم پذیرفته می‌شود.
     */
    fun parseOnlineAtMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().replace(" ", "T")
        if (s == "null") return null
        runCatching { return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching { return Instant.parse(s).toEpochMilli() }
        runCatching { return java.time.LocalDateTime.parse(s).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
        runCatching { val ts = s.toLong(); return if (ts < 1_000_000_000_000L) ts * 1000 else ts }
        return null
    }

    /** آیا با توجه به `online_at` کاربر در لحظهٔ `nowMillis` آنلاین محسوب می‌شود؟ */
    fun isOnline(onlineAt: String?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val at = parseOnlineAtMillis(onlineAt) ?: return false
        return at > 0L && nowMillis - at < ONLINE_WINDOW_MS
    }

    /**
     * مقدار `expire` که به پنل فرستاده می‌شود.
     * - خالی / "null" / "0" → 0 (نامحدود طبق قرارداد پنل)
     * - در غیر این صورت: **پایانِ همان روزِ انتخاب‌شده** به وقتِ محلیِ دستگاه،
     *   که به UTC تبدیل و به‌صورت ISO-8601 فرستاده می‌شود.
     *
     * نکته: پنل `expire` را به‌صورت datetime آگاه از timezone می‌پذیرد
     * (`AwareDatetime`)، بنابراین ارسالِ لحظهٔ دقیق درست‌تر از «now + N روز» است.
     * با این کار، انتخابِ «امروز» یعنی «تا آخرِ امشب» — نه ۲۴ ساعت از این لحظه.
     */
    /**
     * جابه‌جاییِ تاریخِ انقضا به‌اندازهٔ [days] روز (منفی = کم‌کردن) — فاز ۶.۱.
     *
     * برای «پیش‌نمایشِ خوش‌بینانه» لازم است: کاربر بعد از تأییدِ «+۳۰ روز»
     * باید **همان لحظه** تاریخِ تازه را روی ردیف ببیند، نه بعد از برگشتِ پاسخ.
     *
     * ورودی همان ISO-8601 پنل است (مثل `2026-11-01T20:29:59Z`). اگر مقدار
     * نامعتبر/خالی/`null` باشد، `null` برمی‌گردد — و همین درست است: پنل هم
     * کاربرِ بدونِ تاریخِ انقضا را هدفِ «افزودن روز» نمی‌شمارد.
     */
    fun shiftIsoDays(expire: String?, days: Long): String? {
        val raw = expire?.trim()
        if (raw.isNullOrBlank() || raw == "0" || raw == "null") return null
        val instant = runCatching { Instant.parse(raw) }.getOrNull() ?: return null
        return instant.plus(days, ChronoUnit.DAYS).toString()
    }

    /**
     * ISO-8601 «اکنون + N روز» — برای فیلدِ `expire_date` کلیدِ API.
     *
     * پنل `datetime` می‌خواهد و مقدارِ گذشته را با ۴۲۲ رد می‌کند؛ `Instant.toString`
     * همان `2026-11-25T09:30:00Z` را می‌دهد که `fix_datetime_timezone` پنل می‌پذیرد.
     */
    fun isoFromNow(days: Long): String = Instant.now().plus(days, ChronoUnit.DAYS).toString()

    fun expireValue(date: String?): Any {
        if (date.isNullOrBlank() || date == "null" || date == "0") return 0
        val target = runCatching { LocalDate.parse(date.take(10)) }.getOrNull() ?: return 0
        return endOfDayUtcIso(target)
    }

    /** پایانِ روزِ داده‌شده (23:59:59 محلی) به‌صورت ISO-8601 در UTC. */
    fun endOfDayUtcIso(date: LocalDate): String =
        date.atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant().toString()

    /**
     * تاریخِ انقضا به‌صورت [LocalDate] محلی؛ `null` برای «نامحدود/نامشخص/نامعتبر».
     * هم ISO-8601 کاملِ پنل را می‌پذیرد و هم رشتهٔ سادهٔ `yyyy-MM-dd` را.
     */
    fun expiryDate(expire: String?): LocalDate? {
        if (expire.isNullOrBlank() || expire == "0" || expire == "null") return null
        val raw = expire.trim()
        // زمانِ کامل (Z / offset / naive=UTC / timestamp) → روزِ محلیِ دستگاه.
        // قبلاً فقط `Instant.parse` (یعنی فقط پسوندِ Z) امتحان می‌شد و برای
        // `+03:30` به «۱۰ کاراکترِ اول» می‌افتاد که تاریخِ همان offset بود نه روزِ محلی.
        if (raw.length > 10 || raw.all { it.isDigit() }) {
            parseOnlineAtMillis(raw)?.let { return Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        }
        return runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()
    }

    /**
     * تعداد روزهای باقی‌مانده تا انقضا؛ null برای «نامحدود/نامشخص»، صفر یا منفی برای «منقضی».
     *
     * [today] فقط برای تست تزریق می‌شود؛ در اپ همان تاریخِ امروزِ دستگاه است.
     */
    fun remainingDays(expire: String?, today: LocalDate = LocalDate.now()): Long? {
        val end = expiryDate(expire) ?: return null
        return ChronoUnit.DAYS.between(today, end)
    }

    /** آیا اشتراک در آستانهٔ انقضا (کمتر یا مساوی N روز) قرار دارد؟ کاربرِ نامحدود/نامشخص → false. */
    fun isNearExpiry(expire: String?, nearDays: Int): Boolean {
        val days = remainingDays(expire) ?: return false
        return days in 0..nearDays.toLong()
    }

    /**
     * وضعیتِ زمانِ باقی‌مانده — **بدون متن**.
     *
     * قبلاً همین‌جا رشتهٔ فارسی ساخته می‌شد و در حالتِ انگلیسی هم فارسی
     * نمایش داده می‌شد. حالا این لایه فقط «معنا» را برمی‌گرداند و ترجمه‌اش
     * در لایهٔ UI انجام می‌شود (`daysLeftText` در utils/UiText.kt).
     */
    sealed interface DaysLeft {
        data object Unlimited : DaysLeft
        data object Expired : DaysLeft
        data object Today : DaysLeft
        data class Days(val count: Int) : DaysLeft
    }

    /** A template's exact limit/duration pair, for two-witness inference. */
    data class TemplatePeriodCandidate(val dataLimit: Long?, val expireDurationSeconds: Long?)

    /**
     * مدتِ کلِ دوره به روز، فقط با شاهدِ قابلِ اعتماد — پنل فیلدِ «مدت کل»
     * برای کاربر فعال ندارد و عددِ ساختگی نشان داده نمی‌شود:
     * - on_hold: خودِ [onHoldExpireSeconds] مدتِ کل است (گرد به بالا).
     * - رکوردِ صریحِ دوره‌ای که همین اپ شروع کرده، اگر انقضا/حجمِ زنده
     *   هنوز با رکورد بخواند.
     * - استنتاجِ دو‌شاهدی: قالبِ یکتا با حجمِ دقیقاً برابر و مدتِ کافی،
     *   و شروعِ ضمنی (انقضا − مدتِ قالب) در ±۱ روزِ `edit_at` پنل یا
     *   تاریخِ تمدیدِ محلی.
     *
     * `created_at` به‌تنهایی هرگز شروعِ دوره نیست: برای کاربرِ تمدیدشده
     * عمرِ حساب را به‌جای مدتِ پلن نشان می‌داد (187/212 روزِ ساختگی).
     * اسنپ به مدت‌های رایج هم به‌تنهایی ممنوع است. شاهد نباشد → null و
     * نمایش فقط «N روز» می‌ماند.
     */
    fun totalDurationDays(
        expire: String?,
        editAt: String? = null,
        renewalDate: String? = null,
        onHoldExpireSeconds: Long? = null,
        periodStart: String? = null,
        periodTotalDays: Int? = null,
        periodExpectedExpire: String? = null,
        periodDataLimit: Long? = null,
        dataLimit: Long = 0L,
        templates: List<TemplatePeriodCandidate> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): Int? {
        onHoldExpireSeconds?.takeIf { it > 0L }?.let {
            return ((it + 86_399L) / 86_400L).toInt()
        }
        val end = expiryDate(expire) ?: return null
        val remaining = ChronoUnit.DAYS.between(today, end)

        // Explicit local period record: trusted only while live state matches.
        val recordStart = expiryDate(periodStart)
        val recordTotal = periodTotalDays?.takeIf { it > 0 }
        if (recordStart != null && recordTotal != null &&
            expiryDate(periodExpectedExpire) == end &&
            periodDataLimit == dataLimit &&
            !recordStart.isAfter(today) &&
            kotlin.math.abs(ChronoUnit.DAYS.between(recordStart.plusDays(recordTotal.toLong()), end)) <= 1L &&
            (remaining <= 0L || recordTotal >= remaining)
        ) return recordTotal

        // Two-witness inference from a unique exact-limit template.
        if (dataLimit <= 0L) return null
        val durations = templates.asSequence()
            .filter { it.dataLimit == dataLimit }
            .mapNotNull { it.expireDurationSeconds?.takeIf { seconds -> seconds > 0L } }
            .map { ((it + 86_399L) / 86_400L).toInt() }
            .filter { remaining <= 0L || it >= remaining }
            .distinct()
            .toList()
        if (durations.size != 1) return null
        val total = durations.single()
        val impliedStart = end.minusDays(total.toLong())
        if (impliedStart.isAfter(today)) return null
        val witnesses = listOfNotNull(expiryDate(editAt), expiryDate(renewalDate))
        val corroborated = witnesses.any {
            kotlin.math.abs(ChronoUnit.DAYS.between(it, impliedStart)) <= 1L
        }
        return if (corroborated) total else null
    }

    fun daysLeft(expire: String?): DaysLeft {
        if (expire.isNullOrBlank() || expire == "0" || expire == "null") return DaysLeft.Unlimited
        val days = remainingDays(expire) ?: return DaysLeft.Unlimited
        return when {
            days < 0L -> DaysLeft.Expired
            days == 0L -> DaysLeft.Today
            else -> DaysLeft.Days(days.toInt())
        }
    }
}
