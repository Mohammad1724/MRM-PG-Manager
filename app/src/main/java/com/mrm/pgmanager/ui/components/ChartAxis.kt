package com.mrm.pgmanager.ui.components

import com.mrm.pgmanager.data.model.TrafficPoint
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** مختصاتِ فیزیکیِ tick با همان اندیسِ نقطه در Canvas؛ مستقل از جهتِ زبان. */
internal data class ChartAxisTick(val index: Int, val fraction: Float, val label: String)

/**
 * X position of every point as a fraction of the series' time span.
 *
 * Sparse series (missing buckets) must keep their real time gaps: spacing
 * by index stretches a lone point after a long silence across half the
 * chart and compresses dense stretches. Unparsable timestamps fall back
 * to index spacing for the whole series, and a single instant (or one
 * point) centres at 0.5.
 */
internal fun chartTimeFractions(points: List<TrafficPoint>): List<Float> {
    if (points.isEmpty()) return emptyList()
    if (points.size == 1) return listOf(0.5f)
    val instants = points.map { runCatching { Instant.parse(it.timestamp) }.getOrNull() }
    if (instants.any { it == null }) {
        return points.indices.map { it.toFloat() / points.lastIndex }
    }
    val times = instants.filterNotNull()
    val start = times.min()
    val spanMs = Duration.between(start, times.max()).toMillis()
    if (spanMs <= 0L) return List(points.size) { 0.5f }
    return times.map { (Duration.between(start, it).toMillis().toFloat() / spanMs).coerceIn(0f, 1f) }
}

internal fun chartAxisTicks(points: List<TrafficPoint>, maxTicks: Int = 5): List<ChartAxisTick> {
    if (points.isEmpty()) return emptyList()
    val fractions = chartTimeFractions(points)
    val count = points.size.coerceAtMost(maxTicks.coerceAtLeast(2))
    val span = runCatching {
        Duration.between(Instant.parse(points.first().timestamp), Instant.parse(points.last().timestamp)).toHours()
    }.getOrDefault(24L)
    val formatter = DateTimeFormatter.ofPattern(if (span <= 48L) "HH:mm" else "MM/dd", Locale.US)
        .withZone(ZoneId.systemDefault())
    // Ticks are spread evenly in time, each snapped to the nearest real
    // point, so a sparse stretch does not collect labels it has no data for.
    val indices = (0 until count).map { tick ->
        val target = if (count == 1) 0f else tick.toFloat() / (count - 1)
        fractions.indices.minWithOrNull(
            compareBy<Int> { abs(fractions[it] - target) }.thenByDescending { it }
        ) ?: 0
    }.distinct()
    return indices.map { index ->
        val point = points[index]
        ChartAxisTick(index, fractions[index],
            runCatching { formatter.format(Instant.parse(point.timestamp)) }.getOrDefault(point.timestamp.take(10)))
    }
}

fun chartAxisLabels(points: List<TrafficPoint>): List<String> = chartAxisTicks(points).map { it.label }
