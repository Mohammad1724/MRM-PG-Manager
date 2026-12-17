package com.mrm.pgmanager.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * این تست‌ها قرارداد با API پنل PasarGuard را قفل می‌کنند.
 * اگر کسی مقدارِ period یا نامِ متریک را عوض کند، پنل 422 برمی‌گرداند —
 * بهتر است همین‌جا شکست بخورد تا سرِ رانتایم.
 */
class StatsModelsTest {

    /** پنل فقط این چهار مقدار را می‌پذیرد (app/models/stats.py → Period). */
    @Test fun `every StatsRange uses a period the panel accepts`() {
        val allowed = setOf("minute", "hour", "day", "month")
        StatsRange.entries.forEach { range ->
            assertTrue("invalid period '${range.period}' on ${range.name}", range.period in allowed)
        }
    }

    @Test fun `startEndIso is a parsable pair in the past`() {
        StatsRange.entries.forEach { range ->
            val (startIso, endIso) = range.startEndIso()
            val start = Instant.parse(startIso)
            val end = Instant.parse(endIso)
            assertTrue("${range.name} start should be in the past", start.isBefore(Instant.now()))
            assertTrue("${range.name} end should be after start", end.isAfter(start))
        }
    }

    /**
     * پنل `validate_dates` را روی ناهماهنگیِ timezoneِ start/end با ۴۰۰ رد
     * می‌کند و اگر end نفرستیم خودش UTC می‌گذارد؛ پس هر بازه باید جفتی با
     * offsetِ یکسان بدهد — در تهران (+03:30) و حتی وقتی بازه از مرزِ DST
     * می‌گذرد (برلین: پایانِ اکتبر +02:00 به +01:00 برمی‌گردد).
     */
    @Test fun `start and end share one offset for every range`() {
        val cases = listOf(
            Instant.parse("2026-12-13T08:17:00Z") to java.time.ZoneId.of("Asia/Tehran"),
            // چند روز بعد از برگشتِ ساعت در برلین؛ شروعِ بازه‌های بلند هنوز +02:00 بود.
            Instant.parse("2026-10-28T11:00:00Z") to java.time.ZoneId.of("Europe/Berlin"),
            // چند روز بعد از جلوکشیدنِ ساعت در برلین (+01:00 به +02:00).
            Instant.parse("2026-04-01T10:00:00Z") to java.time.ZoneId.of("Europe/Berlin")
        )
        cases.forEach { (now, zone) ->
            StatsRange.entries.forEach { range ->
                val (startIso, endIso) = range.startEndIso(now, zone)
                val start = java.time.OffsetDateTime.parse(startIso)
                val end = java.time.OffsetDateTime.parse(endIso)
                assertEquals(
                    "${range.name} in $zone: offsets must match ($startIso / $endIso)",
                    start.offset, end.offset
                )
                assertTrue("${range.name} in $zone: end after start", end.isAfter(start))
                // شروع روی مرزِ سطلِ محلی می‌نشیند، نه وسطِ سطل.
                when (range.period) {
                    "minute" -> assertEquals(0, start.second)
                    "hour" -> assertTrue(start.minute == 0 && start.second == 0)
                    else -> assertTrue(start.toLocalTime() == java.time.LocalTime.MIDNIGHT)
                }
            }
        }
    }

    /** بازهٔ بزرگ‌تر باید شروعِ دورتری داشته باشد. */
    @Test fun `ranges are ordered from shortest to longest`() {
        val starts = StatsRange.entries.map { Instant.parse(it.startEndIso().first) }
        starts.zipWithNext().forEach { (shorter, longer) ->
            assertTrue("ranges out of order", longer.isBefore(shorter))
        }
    }

    /** مطابق `UserCountMetric` در app/models/stats.py */
    @Test fun `CountMetric names match the panel enum`() {
        assertEquals(
            setOf("online", "expired", "limited"),
            CountMetric.entries.map { it.apiName }.toSet()
        )
    }

    @Test fun `labels are present for the UI`() {
        StatsRange.entries.forEach { assertTrue(it.label.isNotBlank()) }
        // CountMetric دیگر متن نگه نمی‌دارد؛ شناسهٔ منبع را نگه می‌دارد تا در
        // هر زبان درست ترجمه شود. اینجا فقط مطمئن می‌شویم شناسه معتبر است.
        CountMetric.entries.forEach { assertTrue(it.labelRes != 0) }
    }
}
