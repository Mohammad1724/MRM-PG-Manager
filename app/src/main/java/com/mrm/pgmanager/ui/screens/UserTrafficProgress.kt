package com.mrm.pgmanager.ui.screens

import kotlin.math.roundToInt

/**
 * The single semantic usage band used by every usage surface (users list in
 * all view modes, user details, and quota bars): 0–<50% green, 50–<80%
 * orange, 80–<100% deep orange, >=100% (or expired/limited) red, on-hold
 * violet, unlimited neutral/green with no percentage.
 */
internal enum class UsageBand { GREEN, ORANGE, DEEP_ORANGE, RED, UNLIMITED, ON_HOLD, DISABLED }

internal data class UserTrafficProgress(val fraction: Float, val roundedPercent: Int, val band: UsageBand)

/**
 * Usage progress with the unified [UsageBand]. Thresholds compare bytes
 * exactly (rounded up), so 49.9% stays green and exactly 50% is orange,
 * regardless of how the rounded percentage label reads.
 */
internal fun userTrafficProgress(
    used: Long,
    limit: Long,
    exhausted: Boolean = false,
    onHold: Boolean = false,
    disabled: Boolean = false
): UserTrafficProgress {
    // Unlimited has no usage fraction; expired/limited/disabled still get a
    // full ring/bar so the state is visible instead of an empty neutral track.
    val ratio = when {
        limit <= 0L && (exhausted || disabled) -> 1.0
        limit <= 0L -> 0.0
        else -> (used.toDouble() / limit).coerceIn(0.0, 1.0)
    }
    val band = when {
        exhausted -> UsageBand.RED
        disabled -> UsageBand.DISABLED
        onHold -> UsageBand.ON_HOLD
        limit <= 0L -> UsageBand.UNLIMITED
        used >= limit -> UsageBand.RED
        used >= limit - limit / 5 -> UsageBand.DEEP_ORANGE
        used >= (limit + 1) / 2 -> UsageBand.ORANGE
        else -> UsageBand.GREEN
    }
    return UserTrafficProgress(ratio.toFloat(), (ratio * 100).roundToInt(), band)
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

/**
 * Advances the ring wave's sine phase by [elapsedSeconds] at
 * [speedRadPerSec], wrapped to one full cycle. Negative/NaN elapsed
 * (clock hiccup, first frame) leaves the phase unchanged so the wave
 * never jumps backwards.
 */
internal fun usageWavePhaseAfter(current: Float, elapsedSeconds: Float, speedRadPerSec: Float): Float {
    if (elapsedSeconds.isNaN() || elapsedSeconds <= 0f || speedRadPerSec.isNaN()) return current
    val cycle = 2f * Math.PI.toFloat()
    val advanced = current + elapsedSeconds * speedRadPerSec
    return ((advanced % cycle) + cycle) % cycle
}
