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

/** Number of thin ticks in the user-details usage card (each tick = 2.5%). */
internal const val USAGE_TICK_COUNT = 40

/**
 * Filled ticks for [fraction]: round(fraction * 40), at least one tick for any
 * positive usage so a barely-used account never looks untouched, and safe
 * for NaN / out-of-range fractions.
 */
internal fun usageTickCount(fraction: Float): Int {
    if (fraction.isNaN() || fraction <= 0f) return 0
    return (fraction.coerceAtMost(1f) * USAGE_TICK_COUNT).roundToInt().coerceIn(1, USAGE_TICK_COUNT)
}

/**
 * Height in px of the usage card's liquid fill region: [fraction] of the
 * card's real measured height. Drawn with `drawBehind` against the card's
 * actual size — a `fillMaxHeight(fraction)` child inside the wrap-content
 * card collapses to zero because the card sits in a vertical scroll whose
 * max height is unbounded, so only the surface line at the bottom edge
 * ever showed on the phone.
 */
internal fun usageFillHeightPx(cardHeightPx: Float, fraction: Float): Float {
    if (cardHeightPx.isNaN() || cardHeightPx <= 0f || fraction.isNaN() || fraction <= 0f) return 0f
    return cardHeightPx * fraction.coerceAtMost(1f)
}

/** Y of the fill surface line: `cardHeight * (1 - fraction)`. */
internal fun usageFillTopPx(cardHeightPx: Float, fraction: Float): Float {
    if (cardHeightPx.isNaN() || cardHeightPx <= 0f) return 0f
    return cardHeightPx - usageFillHeightPx(cardHeightPx, fraction)
}
