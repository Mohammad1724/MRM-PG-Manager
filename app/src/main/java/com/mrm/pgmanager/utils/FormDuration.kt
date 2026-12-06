package com.mrm.pgmanager.utils

/** Blank is an explicit unlimited plan. Invalid nonblank text must never become unlimited. */
internal object FormDuration {
    const val MAX_DAYS = 24_855
    fun isValidDays(text: String): Boolean = text.isBlank() ||
        normalizePersianDigits(text).toIntOrNull()?.let { it in 0..MAX_DAYS } == true
}
