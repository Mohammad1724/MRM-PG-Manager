package com.mrm.pgmanager

import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.data.model.StatsRange
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.data.model.debtorTotalsByCurrency
import com.mrm.pgmanager.ui.components.chartTimeFractions
import com.mrm.pgmanager.ui.screens.NodeLivePresentation
import com.mrm.pgmanager.ui.screens.nodeLivePresentation
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage 5: dashboard/statistics range, direction-adjacent and labelling rules. */
class Stage5DashboardStatsTest {

    private val tehran: ZoneId = ZoneId.of("Asia/Tehran")
    // 2026-12-13 11:47 Tehran.
    private val now: Instant = Instant.parse("2026-12-13T08:17:00Z")

    @Test fun sevenDayRange_startsAtTehranMidnightCoveringFullWeek() {
        val (start, end) = StatsRange.LAST_7D.startEndIso(now, tehran)
        assertEquals("2026-12-06T00:00:00+03:30", start)
        // The paired end carries the same +03:30 offset; sending start alone
        // made the panel default end to UTC and reject every stats request.
        assertEquals("2026-12-13T11:47:00+03:30", end)
        // The aligned start is never short of the labelled duration.
        assertTrue(!Instant.parse(start).isAfter(now.minusSeconds(7 * 86_400L)))
    }

    @Test fun hourlyAndMinuteRanges_alignToLocalBuckets() {
        assertEquals("2026-12-12T11:00:00+03:30", StatsRange.LAST_24H.startEndIso(now, tehran).first)
        assertEquals("2026-12-13T10:47:00+03:30", StatsRange.LAST_1H.startEndIso(now, tehran).first)
        assertEquals("2026-11-13T00:00:00+03:30", StatsRange.LAST_30D.startEndIso(now, tehran).first)
    }

    @Test fun realtimeFailure_neverLabelsNodesUnreachable() {
        assertEquals(
            NodeLivePresentation.RequestFailed,
            nodeLivePresentation("connected", canNodeStats = true, loaded = false, requestFailed = true, hasLive = false)
        )
        assertEquals(
            NodeLivePresentation.Disabled,
            nodeLivePresentation("disabled", canNodeStats = true, loaded = true, requestFailed = false, hasLive = false)
        )
        assertEquals(
            NodeLivePresentation.Disabled,
            nodeLivePresentation("disabled", canNodeStats = true, loaded = false, requestFailed = true, hasLive = true)
        )
        assertEquals(
            NodeLivePresentation.NoPermission,
            nodeLivePresentation("connected", canNodeStats = false, loaded = true, requestFailed = false, hasLive = true)
        )
        assertEquals(
            NodeLivePresentation.Unreachable,
            nodeLivePresentation("connected", canNodeStats = true, loaded = true, requestFailed = false, hasLive = false)
        )
        assertEquals(
            NodeLivePresentation.Live,
            nodeLivePresentation("connected", canNodeStats = true, loaded = true, requestFailed = false, hasLive = true)
        )
    }

    @Test fun debtorTotals_neverMixCurrencies() {
        fun debtor(amount: Long, currency: String) = DebtorInfo(
            username = "u$amount$currency", baseUrl = "https://panel", amount = amount,
            currency = currency, markedAt = 0L
        )
        val totals = debtorTotalsByCurrency(
            listOf(debtor(100, "toman"), debtor(50, "USD"), debtor(25, "toman"), debtor(10, "")),
            fallbackCurrency = "toman"
        )
        assertEquals(listOf("toman" to 135L, "USD" to 50L), totals)
    }

    @Test fun sparseSeries_keepsRealTimeGaps() {
        val points = listOf(
            TrafficPoint("2026-12-06T00:00:00Z", 1),
            TrafficPoint("2026-12-07T00:00:00Z", 2),
            TrafficPoint("2026-12-13T00:00:00Z", 3)
        )
        val fractions = chartTimeFractions(points)
        assertEquals(0f, fractions[0], 0.001f)
        // One day into a seven-day span, not halfway across the chart.
        assertEquals(1f / 7f, fractions[1], 0.001f)
        assertEquals(1f, fractions[2], 0.001f)
    }
}
