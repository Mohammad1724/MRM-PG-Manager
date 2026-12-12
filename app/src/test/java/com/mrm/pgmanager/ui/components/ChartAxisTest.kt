package com.mrm.pgmanager.ui.components

import com.mrm.pgmanager.data.model.TrafficPoint
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartAxisTest {
    private fun points(count: Int) = (0 until count).map {
        TrafficPoint(Instant.parse("2026-12-06T00:00:00Z").plusSeconds(it * 3600L).toString(), it.toLong())
    }

    @Test fun endpoints_and_fractions_match_the_canvas_indices() {
        val ticks = chartAxisTicks(points(24))
        assertEquals(listOf(0, 6, 12, 17, 23), ticks.map { it.index })
        ticks.forEach { assertEquals(it.index / 23f, it.fraction) }
        assertEquals(0f, ticks.first().fraction)
        assertEquals(1f, ticks.last().fraction)
    }

    @Test fun last_label_is_the_last_point_not_an_earlier_sample() {
        val before = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals("23:00", chartAxisLabels(points(24)).last())
        } finally { TimeZone.setDefault(before) }
    }

    @Test fun short_series_have_no_duplicate_indices() {
        for (count in 1..30) {
            val ticks = chartAxisTicks(points(count))
            assertEquals(ticks.size, ticks.map { it.index }.distinct().size)
            assertEquals(count - 1, ticks.last().index)
            assertTrue(ticks.zipWithNext().all { (a, b) -> a.fraction < b.fraction })
        }
    }

    @Test fun narrow_axis_keeps_both_endpoints() {
        assertEquals(listOf(0, 23), chartAxisTicks(points(24), 2).map { it.index })
        assertEquals(listOf(0, 23), chartAxisTicks(points(24), 0).map { it.index })
    }

    @Test fun empty_single_and_invalid_timestamps_are_safe() {
        assertTrue(chartAxisTicks(emptyList()).isEmpty())
        assertEquals(0.5f, chartAxisTicks(points(1)).single().fraction)
        assertEquals("invalid", chartAxisTicks(listOf(TrafficPoint("invalid", 1))).single().label)
    }
}
