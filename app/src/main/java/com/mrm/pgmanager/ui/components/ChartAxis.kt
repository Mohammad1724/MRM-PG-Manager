package com.mrm.pgmanager.ui.components

import com.mrm.pgmanager.data.model.TrafficPoint
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** مختصاتِ فیزیکیِ tick با همان اندیسِ نقطه در Canvas؛ مستقل از جهتِ زبان. */
internal data class ChartAxisTick(val index: Int, val fraction: Float, val label: String)

internal fun chartAxisTicks(points: List<TrafficPoint>, maxTicks: Int = 5): List<ChartAxisTick> {
    if (points.isEmpty()) return emptyList()
    val count = points.size.coerceAtMost(maxTicks.coerceAtLeast(2))
    val span = runCatching {
        Duration.between(Instant.parse(points.first().timestamp), Instant.parse(points.last().timestamp)).toHours()
    }.getOrDefault(24L)
    val formatter = DateTimeFormatter.ofPattern(if (span <= 48L) "HH:mm" else "MM/dd", Locale.US)
        .withZone(ZoneId.systemDefault())
    return (0 until count).map { tick ->
        val index = if (count == 1) 0 else (tick.toDouble() * points.lastIndex / (count - 1)).roundToInt()
        val point = points[index]
        ChartAxisTick(index, if (points.size == 1) 0.5f else index.toFloat() / points.lastIndex,
            runCatching { formatter.format(Instant.parse(point.timestamp)) }.getOrDefault(point.timestamp.take(10)))
    }
}

fun chartAxisLabels(points: List<TrafficPoint>): List<String> = chartAxisTicks(points).map { it.label }
