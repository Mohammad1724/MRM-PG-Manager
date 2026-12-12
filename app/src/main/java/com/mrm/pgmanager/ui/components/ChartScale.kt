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
