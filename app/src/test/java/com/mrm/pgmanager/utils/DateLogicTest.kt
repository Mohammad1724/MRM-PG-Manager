package com.mrm.pgmanager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * تست‌های منطقِ تاریخ/انقضا.
 *
 * مهم‌ترین رفتاری که اینجا قفل می‌شود: `expireValue` باید **پایانِ روزِ انتخاب‌شده**
 * را بفرستد، نه «اکنون + N روز». پیاده‌سازیِ قبلی برای «امروز» ۲۴ ساعت اضافه می‌کرد
 * که باعث می‌شد اشتراک تا فردا معتبر بماند.
 */
class DateLogicTest {

    private val zone: ZoneId = ZoneId.systemDefault()
    private fun today(): LocalDate = LocalDate.now()
    private fun endOfDay(d: LocalDate): Instant =
        d.atTime(23, 59, 59).atZone(zone).toInstant()

    // ── نامحدود ───────────────────────────────────────────────

    @Test fun `null or blank means unlimited`() {
        assertEquals(0, DateLogic.expireValue(null))
        assertEquals(0, DateLogic.expireValue(""))
        assertEquals(0, DateLogic.expireValue("   "))
    }

    @Test fun `literal zero and null strings mean unlimited`() {
        assertEquals(0, DateLogic.expireValue("0"))
        assertEquals(0, DateLogic.expireValue("null"))
    }

    @Test fun `unparsable date falls back to unlimited instead of sending garbage`() {
        assertEquals(0, DateLogic.expireValue("not-a-date"))
        assertEquals(0, DateLogic.expireValue("2026-13-45"))
    }

    // ── هستهٔ رفعِ باگ ────────────────────────────────────────

    @Test fun `today expires at end of today, not 24h from now`() {
        val sent = DateLogic.expireValue(today().toString()) as String
        assertEquals(endOfDay(today()), Instant.parse(sent))
    }

    @Test fun `today is strictly less than 24 hours away`() {
        val sent = DateLogic.expireValue(today().toString()) as String
        val hours = Duration.between(Instant.now(), Instant.parse(sent)).toHours()
        assertTrue("expected < 24h, was $hours", hours < 24)
    }

    @Test fun `future date keeps its own calendar day after timezone conversion`() {
        val target = today().plusDays(30)
        val sent = DateLogic.expireValue(target.toString()) as String
        val back = Instant.parse(sent).atZone(zone).toLocalDate()
        assertEquals(target, back)
    }

    @Test fun `past date is preserved and reads as expired`() {
        val target = today().minusDays(5)
        val sent = DateLogic.expireValue(target.toString()) as String
        assertEquals(endOfDay(target), Instant.parse(sent))
        assertTrue((DateLogic.remainingDays(sent) ?: 0L) < 0L)
    }

    /** آنچه می‌فرستیم باید دقیقاً همان چیزی باشد که بعداً می‌خوانیم. */
    @Test fun `expireValue round-trips through remainingDays`() {
        listOf(0L, 1L, 7L, 30L, 90L, 365L).forEach { days ->
            val sent = DateLogic.expireValue(today().plusDays(days).toString()) as String
            assertEquals("roundtrip failed for +${days}d", days, DateLogic.remainingDays(sent))
        }
    }

    // ── remainingDays ────────────────────────────────────────

    @Test fun `remainingDays is null for unlimited`() {
        assertNull(DateLogic.remainingDays(null))
        assertNull(DateLogic.remainingDays(""))
        assertNull(DateLogic.remainingDays("0"))
        assertNull(DateLogic.remainingDays("null"))
    }

    @Test fun `remainingDays accepts plain yyyy-MM-dd as well as ISO instant`() {
        val target = today().plusDays(10)
        assertEquals(10L, DateLogic.remainingDays(target.toString()))
    }

    // ── isNearExpiry ─────────────────────────────────────────

    @Test fun `isNearExpiry respects the window`() {
        val inThree = DateLogic.expireValue(today().plusDays(3).toString()) as String
        assertTrue(DateLogic.isNearExpiry(inThree, 7))
        assertTrue(!DateLogic.isNearExpiry(inThree, 1))
    }

    @Test fun `unlimited users are never near expiry`() {
        assertTrue(!DateLogic.isNearExpiry(null, 7))
        assertTrue(!DateLogic.isNearExpiry("0", 30))
    }

    // ── daysLeftText ─────────────────────────────────────────

    @Test fun `daysLeft covers unlimited, expired and today`() {
        // روی نوعِ ساخت‌یافته assert می‌کنیم نه رشته: متنِ نمایشی در لایهٔ UI
        // ترجمه می‌شود و تغییرِ واژه نباید تست را بشکند.
        assertEquals(DateLogic.DaysLeft.Unlimited, DateLogic.daysLeft(null))
        assertEquals(DateLogic.DaysLeft.Unlimited, DateLogic.daysLeft("0"))
        assertEquals(DateLogic.DaysLeft.Today, DateLogic.daysLeft(DateLogic.expireValue(today().toString()) as String))
        assertEquals(DateLogic.DaysLeft.Expired, DateLogic.daysLeft(DateLogic.expireValue(today().minusDays(2).toString()) as String))
    }

    // ── online_at / پنجرهٔ آنلاین ─────────────────────────────

    @Test fun `online window equals the panel's two minutes`() {
        assertEquals(120_000L, DateLogic.ONLINE_WINDOW_MS)
    }

    @Test fun `parseOnlineAtMillis understands Z, offsets, naive-as-UTC and timestamps`() {
        val expected = Instant.parse("2026-09-29T07:20:04Z").toEpochMilli()
        assertEquals(expected, DateLogic.parseOnlineAtMillis("2026-09-29T07:20:04Z"))
        assertEquals(expected, DateLogic.parseOnlineAtMillis("2026-09-29T07:20:04.000Z"))
        assertEquals(expected, DateLogic.parseOnlineAtMillis("2026-09-29T07:20:04+00:00"))
        // offset تهران: همان لحظه، نوشته‌شده به وقتِ محلی
        assertEquals(expected, DateLogic.parseOnlineAtMillis("2026-09-29T10:50:04+03:30"))
        // بدونِ timezone = UTC (قراردادِ پنل)، مستقل از timezone گوشی
        assertEquals(expected, DateLogic.parseOnlineAtMillis("2026-09-29T07:20:04"))
        assertEquals(expected, DateLogic.parseOnlineAtMillis("2026-09-29 07:20:04"))
        // timestamp ثانیه و میلی‌ثانیه
        assertEquals(expected, DateLogic.parseOnlineAtMillis((expected / 1000).toString()))
        assertEquals(expected, DateLogic.parseOnlineAtMillis(expected.toString()))
        assertNull(DateLogic.parseOnlineAtMillis(null))
        assertNull(DateLogic.parseOnlineAtMillis(""))
        assertNull(DateLogic.parseOnlineAtMillis("null"))
        assertNull(DateLogic.parseOnlineAtMillis("garbage"))
    }

    @Test fun `isOnline is true inside the window and false right after it`() {
        val now = Instant.parse("2026-09-29T07:22:00Z").toEpochMilli()
        assertTrue(DateLogic.isOnline("2026-09-29T07:20:01Z", now))   // ۱:۵۹ پیش
        assertFalse(DateLogic.isOnline("2026-09-29T07:20:00Z", now))  // دقیقاً ۲ دقیقه → آفلاین
        assertFalse(DateLogic.isOnline("2026-09-29T07:00:00Z", now))
        assertFalse(DateLogic.isOnline(null, now))
    }

    // ── expiryDate: همهٔ قالب‌های پنل → روزِ محلی ────────────────

    @Test fun `expiryDate converts full timestamps to the local date of the device`() {
        val z = "2026-10-01T20:29:59Z"
        assertEquals(Instant.parse(z).atZone(zone).toLocalDate(), DateLogic.expiryDate(z))
        // offset غیر از Z — قبلاً به «۱۰ کاراکترِ اول» می‌افتاد که روزِ همان offset بود.
        val off = "2026-10-01T23:30:00+03:30"
        assertEquals(java.time.OffsetDateTime.parse(off).toInstant().atZone(zone).toLocalDate(), DateLogic.expiryDate(off))
        // naive = UTC (قراردادِ پنل)
        assertEquals(Instant.parse("2026-10-01T20:29:59Z").atZone(zone).toLocalDate(), DateLogic.expiryDate("2026-10-01 20:29:59"))
        // timestamp عددی (ثانیه)
        assertEquals(Instant.ofEpochSecond(1_767_225_599L).atZone(zone).toLocalDate(), DateLogic.expiryDate("1767225599"))
    }

    @Test fun `expiryDate keeps plain dates and rejects garbage`() {
        assertEquals(LocalDate.of(2026, 11, 1), DateLogic.expiryDate("2026-11-01"))
        assertNull(DateLogic.expiryDate("0"))
        assertNull(DateLogic.expiryDate("null"))
        assertNull(DateLogic.expiryDate("not-a-date"))
    }

    // ── جابه‌جاییِ ISO برای پیش‌نمایشِ خوش‌بینانه (فاز ۶.۱) ────────────────

    @Test fun `shiftIsoDays moves an iso instant forward and backward`() {
        val base = "2026-11-01T20:29:59Z"

        assertEquals("2026-12-01T20:29:59Z", DateLogic.shiftIsoDays(base, 30))
        assertEquals("2026-10-02T20:29:59Z", DateLogic.shiftIsoDays(base, -30))
        assertEquals(base, DateLogic.shiftIsoDays(base, 0))
    }

    @Test fun `shiftIsoDays keeps the exact inverse property used by undo`() {
        // همین ویژگی است که «بازگرداندن» را برای کاربر باورپذیر می‌کند:
        // پیش‌نمایشِ +N و سپس −N باید به همان لحظه برگردد.
        val base = "2027-03-15T19:00:00Z"
        val shifted = DateLogic.shiftIsoDays(base, 7)!!
        assertEquals(base, DateLogic.shiftIsoDays(shifted, -7))
    }

    @Test fun `shiftIsoDays returns null when the user has no expiry`() {
        // کاربرِ بدونِ تاریخِ انقضا هدفِ «افزودن روز» نیست (همان قاعدهٔ پنل)؛
        // null یعنی «این ردیف را وصله نکن» و درست است که پیش‌نمایش هم عوض نشود.
        assertNull(DateLogic.shiftIsoDays(null, 30))
        assertNull(DateLogic.shiftIsoDays("", 30))
        assertNull(DateLogic.shiftIsoDays("null", 30))
        assertNull(DateLogic.shiftIsoDays("0", 30))
        assertNull(DateLogic.shiftIsoDays("not-a-date", 30))
    }

    // ── مدتِ کلِ دوره برای «24 / 30 days» — فقط با سند، نه سنِ حساب ──

    private fun candidate(limit: Long, days: Long) =
        DateLogic.TemplatePeriodCandidate(limit, days * 86_400L)

    @Test fun `created_at alone is never the period start`() {
        val today = LocalDate.of(2026, 12, 12)
        // The 187/212-day lie: old account renewed outside the app.
        assertNull(DateLogic.totalDurationDays("2027-01-05", today = today))
        assertNull(DateLogic.totalDurationDays("2027-01-05", renewalDate = "2026-12-06", today = today))
        assertNull(DateLogic.totalDurationDays("2027-01-05", editAt = "2026-12-06T10:00:00Z", today = today))
    }

    @Test fun `explicit period record is trusted only while it matches`() {
        val today = LocalDate.of(2026, 12, 12)
        assertEquals(30, DateLogic.totalDurationDays(
            "2027-01-05", periodStart = "2026-12-06", periodTotalDays = 30,
            periodExpectedExpire = "2027-01-05", periodDataLimit = 100L, dataLimit = 100L, today = today
        ))
        // Expiry moved on (renewed elsewhere) → stale record ignored.
        assertNull(DateLogic.totalDurationDays(
            "2027-02-04", periodStart = "2026-12-06", periodTotalDays = 30,
            periodExpectedExpire = "2027-01-05", periodDataLimit = 100L, dataLimit = 100L, today = today
        ))
        // Limit edited → record no longer describes this plan.
        assertNull(DateLogic.totalDurationDays(
            "2027-01-05", periodStart = "2026-12-06", periodTotalDays = 30,
            periodExpectedExpire = "2027-01-05", periodDataLimit = 100L, dataLimit = 200L, today = today
        ))
        // Start in the future → not trusted.
        assertNull(DateLogic.totalDurationDays(
            "2027-01-05", periodStart = "2026-12-20", periodTotalDays = 30,
            periodExpectedExpire = "2027-01-05", periodDataLimit = 100L, dataLimit = 100L, today = today
        ))
    }

    @Test fun `inference needs unique exact template and a witness`() {
        val today = LocalDate.of(2026, 12, 12)
        val templates = listOf(candidate(100L, 30), candidate(200L, 60))
        // Unique exact-limit template + edit_at at implied start.
        assertEquals(30, DateLogic.totalDurationDays(
            "2027-01-05", editAt = "2026-12-06T10:00:00Z", dataLimit = 100L,
            templates = templates, today = today
        ))
        // Renewal record as witness instead of edit_at.
        assertEquals(30, DateLogic.totalDurationDays(
            "2027-01-05", renewalDate = "2026-12-07", dataLimit = 100L,
            templates = templates, today = today
        ))
        // No witness near implied start (note edit weeks later) → omitted.
        assertNull(DateLogic.totalDurationDays(
            "2027-01-05", editAt = "2026-12-11T10:00:00Z", dataLimit = 100L,
            templates = templates, today = today
        ))
        // Ambiguous: two durations share the exact limit → omitted.
        assertNull(DateLogic.totalDurationDays(
            "2027-01-05", editAt = "2026-12-06T10:00:00Z", dataLimit = 100L,
            templates = listOf(candidate(100L, 30), candidate(100L, 60)), today = today
        ))
        // Duration shorter than days left cannot be this period.
        assertNull(DateLogic.totalDurationDays(
            "2027-01-05", editAt = "2026-12-06T10:00:00Z", dataLimit = 100L,
            templates = listOf(candidate(100L, 10)), today = today
        ))
        // No exact limit match → no snap-to-common-duration guessing.
        assertNull(DateLogic.totalDurationDays(
            "2027-01-05", editAt = "2026-12-06T10:00:00Z", dataLimit = 123L,
            templates = templates, today = today
        ))
    }

    @Test fun `totalDurationDays on hold is the duration itself`() {
        assertEquals(30, DateLogic.totalDurationDays(null, onHoldExpireSeconds = 30L * 86_400L))
        assertEquals(2, DateLogic.totalDurationDays(null, onHoldExpireSeconds = 36L * 3_600L))
    }

    @Test fun `totalDurationDays unknown expiry is null`() {
        val today = LocalDate.of(2026, 12, 12)
        assertNull(DateLogic.totalDurationDays(null, today = today))
        assertNull(DateLogic.totalDurationDays("0", today = today))
        assertNull(DateLogic.totalDurationDays("garbage", editAt = "also-garbage", today = today))
    }

    @Test fun `expired user keeps known total from record or inference`() {
        val today = LocalDate.of(2026, 12, 12)
        assertEquals(30, DateLogic.totalDurationDays(
            "2026-12-05", periodStart = "2026-11-05", periodTotalDays = 30,
            periodExpectedExpire = "2026-12-05", periodDataLimit = 100L, dataLimit = 100L, today = today
        ))
        assertEquals(30, DateLogic.totalDurationDays(
            "2026-12-05", editAt = "2026-11-05T10:00:00Z", dataLimit = 100L,
            templates = listOf(candidate(100L, 30)), today = today
        ))
    }
}
