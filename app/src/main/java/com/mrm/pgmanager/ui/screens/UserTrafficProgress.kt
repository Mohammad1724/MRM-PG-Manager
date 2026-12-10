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
