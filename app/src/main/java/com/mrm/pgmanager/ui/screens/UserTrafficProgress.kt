package com.mrm.pgmanager.ui.screens

import kotlin.math.roundToInt

internal enum class TrafficBand { NO_LIMIT, NORMAL, WARNING, DANGER }

internal data class UserTrafficProgress(val fraction: Float, val roundedPercent: Int, val band: TrafficBand)

internal fun userTrafficProgress(used: Long, limit: Long): UserTrafficProgress {
    if (limit <= 0) return UserTrafficProgress(0f, 0, TrafficBand.NO_LIMIT)
    val ratio = (used.toDouble() / limit).coerceIn(0.0, 1.0)
    // Round the byte threshold up without overflowing or rounding the usage percentage.
    fun threshold(tenths: Int): Long = (limit / 10) * tenths + ((limit % 10) * tenths + 9) / 10
    val band = when {
        used >= threshold(9) -> TrafficBand.DANGER
        used >= threshold(7) -> TrafficBand.WARNING
        else -> TrafficBand.NORMAL
    }
    return UserTrafficProgress(ratio.toFloat(), (ratio * 100).roundToInt(), band)
}

/**
 * Semantic colour bands for the user-details usage card only (user-chosen
 * 50/80/100 thresholds). Deliberately separate from [TrafficBand] (70/90),
 * which still drives the users list and other surfaces.
 */
internal enum class UsageCardBand { GREEN, ORANGE, DEEP_ORANGE, RED, UNLIMITED, ON_HOLD }

/**
 * Band for the details card: expired/limited ([exhausted]) is always red,
 * on-hold (not started yet) is neutral, unlimited has no fill, otherwise
 * 0–<50% green, 50–<80% orange, 80–<100% deep orange, >=100% red.
 * Thresholds compare bytes exactly, so 49.9% stays green and 50% is orange.
 */
internal fun usageCardBand(
    used: Long,
    limit: Long,
    exhausted: Boolean = false,
    onHold: Boolean = false
): UsageCardBand = when {
    exhausted -> UsageCardBand.RED
    onHold -> UsageCardBand.ON_HOLD
    limit <= 0L -> UsageCardBand.UNLIMITED
    used >= limit -> UsageCardBand.RED
    used >= limit - limit / 5 -> UsageCardBand.DEEP_ORANGE
    used >= (limit + 1) / 2 -> UsageCardBand.ORANGE
    else -> UsageCardBand.GREEN
}

/**
 * Sweep angle in degrees of the usage ring's arc for [fraction]:
 * `fraction * 360`, safe for NaN / out-of-range fractions.
 */
internal fun usageRingSweepDegrees(fraction: Float): Float {
    if (fraction.isNaN() || fraction <= 0f) return 0f
    return fraction.coerceAtMost(1f) * 360f
}

/**
 * Y of the wave surface inside the usage ring: the water level sits at
 * `diameter * (1 - fraction)` of the ring's real measured size. Drawn on a
 * Canvas against the actual size — a `fillMaxHeight(fraction)` child inside
 * the wrap-content sheet collapses to zero because the sheet scroll's max
 * height is unbounded.
 */
internal fun usageWaveLevelPx(diameterPx: Float, fraction: Float): Float {
    if (diameterPx.isNaN() || diameterPx <= 0f) return 0f
    if (fraction.isNaN() || fraction <= 0f) return diameterPx
    return diameterPx * (1f - fraction.coerceAtMost(1f))
}
