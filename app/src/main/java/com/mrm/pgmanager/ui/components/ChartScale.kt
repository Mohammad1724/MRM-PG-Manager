package com.mrm.pgmanager.ui.components

import com.mrm.pgmanager.data.model.TrafficPoint

/**
 * سقفِ مقیاسِ نمودار: بیشینهٔ واقعیِ سری. سریِ تمام‌صفر سقفش صفر است، نه
 * «۱» اجباری — وگرنه برچسبِ بالای نمودار «1 B» می‌شود و صفرِ واقعی را
 * پنهان می‌کند.
 */
internal fun chartCeiling(points: List<TrafficPoint>): Long =
    points.maxOfOrNull { it.totalTraffic }?.coerceAtLeast(0L) ?: 0L

/** کسرِ ارتفاعِ یک نقطه از سقف؛ با سقفِ صفر همه‌چیز روی خطِ پایه می‌نشیند. */
internal fun chartFraction(value: Long, ceiling: Long): Float =
    if (ceiling <= 0L) 0f else (value.toFloat() / ceiling).coerceIn(0f, 1f)

/**
 * Resamples a series to [count] evenly spaced values by linear
 * interpolation over its x span, for range-change morphing: a 24h
 * series (24 points) and a 30d series (30 points) have no point-to-
 * point correspondence, so both are resampled to a common count and
 * lerped. A single point resamples to a constant (its own height);
 * callers crossfade degenerate shapes instead of drawing that as a
 * line. Endpoints are preserved exactly.
 */
internal fun resampleSeries(values: List<Float>, count: Int): List<Float> =
    resampleSeries(values, values.indices.map {
        if (values.size == 1) 0.5f else it.toFloat() / values.lastIndex
    }, count)

/**
 * Resamples by time position: [xs] are each point's fraction of the
 * series span (see chartTimeFractions), so a sparse stretch interpolates
 * across its real gap instead of being compressed by index spacing.
 */
internal fun resampleSeries(values: List<Float>, xs: List<Float>, count: Int): List<Float> {
    if (values.isEmpty() || count <= 0) return emptyList()
    if (values.size == 1) return List(count) { values[0] }
    if (count == 1) return listOf(values.first())
    return List(count) { i ->
        val x = i.toFloat() / (count - 1)
        when {
            x <= xs.first() -> values.first()
            x >= xs.last() -> values.last()
            else -> {
                val hi = xs.indexOfFirst { it >= x }.coerceAtLeast(1)
                val lo = hi - 1
                val span = xs[hi] - xs[lo]
                val f = if (span <= 0f) 0f else (x - xs[lo]) / span
                values[lo] + (values[hi] - values[lo]) * f
            }
        }
    }
}

/** Point values of the morph at [progress] between two series. */
internal fun morphSeries(from: List<Float>, to: List<Float>, progress: Float): List<Float> =
    morphSeries(
        from, from.indices.map { if (from.size == 1) 0.5f else it.toFloat() / from.lastIndex },
        to, to.indices.map { if (to.size == 1) 0.5f else it.toFloat() / to.lastIndex },
        progress
    )

/** Morph between two time-positioned series; output is evenly spaced in time. */
internal fun morphSeries(
    from: List<Float>, fromXs: List<Float>,
    to: List<Float>, toXs: List<Float>,
    progress: Float
): List<Float> {
    val count = maxOf(from.size, to.size)
    if (count == 0) return emptyList()
    val p = progress.coerceIn(0f, 1f)
    val a = resampleSeries(from, fromXs, count)
    val b = resampleSeries(to, toXs, count)
    return List(count) { i -> a[i] + (b[i] - a[i]) * p }
}

/** Ceiling of the morph at [progress]; lerped in absolute units so
 *  the curve sinks/rises gradually instead of rescaling in one frame. */
internal fun morphCeiling(from: Float, to: Float, progress: Float): Float =
    from + (to - from) * progress.coerceIn(0f, 1f)

/** Height fraction of an absolute [value] under a (possibly
 *  mid-morph) [ceiling]; zero ceiling sits on the baseline. */
internal fun chartFractionOf(value: Float, ceiling: Float): Float =
    if (ceiling <= 0f) 0f else (value / ceiling).coerceIn(0f, 1f)
