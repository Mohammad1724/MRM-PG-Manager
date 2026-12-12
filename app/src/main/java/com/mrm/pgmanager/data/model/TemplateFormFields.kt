package com.mrm.pgmanager.data.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Numeric template-form fields: exact round-trip + validate-never-strip.
 *
 * The panel stores bytes/seconds; the form shows GB/days. Formatting with a
 * fixed 2-decimal GB (or whole days) silently rewrote values on an untouched
 * save: a ~5 MB limit became 0 and 36 hours became 1 day. So:
 *  - GB text is the *exact* decimal of bytes / 2^30 (that quotient always
 *    terminates), and parsing multiplies back exactly.
 *  - Days text carries 9 fractional digits; parsing rounds to the nearest
 *    second, which recovers every whole second exactly
 *    (max error 86400 * 0.5e-9 s, far below half a second).
 *
 * Parsing never strips characters: the raw text stays in the field and any
 * malformed value ("1..2", ".", "-5", overflow) is a validation error, never
 * silently "unlimited". Empty is the only spelling of unlimited. Persian and
 * Arabic-Indic digits and the Persian decimal separator '٫' are accepted.
 */
internal object TemplateFormFields {
    const val ERR_INVALID_NUMBER = "tpl_invalid_number"
    const val ERR_DATA_RANGE = "tpl_data_range"
    const val ERR_EXPIRE_RANGE = TemplateValidation.ERR_EXPIRE_RANGE
    const val ERR_ON_HOLD_RANGE = "tpl_on_hold_range"

    /** [value] is null for "unlimited" (empty) and also when [error] != null. */
    data class Parsed(val value: Long?, val error: String? = null)

    private val bytesPerGb = BigDecimal.valueOf(1_073_741_824L)
    private val secondsPerDay = BigDecimal.valueOf(86_400L)
    private val decimalPattern = Regex("""\d+(\.\d+)?|\.\d+""")
    private val integerPattern = Regex("""\d+""")

    /** Digits/separator normalisation for parsing only; the field keeps raw text. */
    fun normalizeNumericInput(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(
                when (ch) {
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    '٫' -> '.' // Persian decimal separator
                    '−' -> '-' // minus sign: kept, then rejected as negative
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    /** Exact GB text for [bytes] (100 GB -> "100", 5 MiB -> "0.0048828125"). */
    fun formatDataGb(bytes: Long): String =
        BigDecimal.valueOf(bytes).divide(bytesPerGb).stripTrailingZeros().toPlainString()

    /** Days text for [seconds] (36 h -> "1.5", 1 h -> "0.041666667"). */
    fun formatDays(seconds: Long): String =
        BigDecimal.valueOf(seconds).divide(secondsPerDay, 9, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString()

    fun parseDataGb(raw: String): Parsed {
        val text = normalizeNumericInput(raw).trim()
        if (text.isEmpty()) return Parsed(null)
        if (text.length > 64 || !decimalPattern.matches(text)) return Parsed(null, ERR_INVALID_NUMBER)
        val gb = text.toBigDecimalOrNull() ?: return Parsed(null, ERR_INVALID_NUMBER)
        return try {
            val bytes = gb.multiply(bytesPerGb).setScale(0, RoundingMode.HALF_UP).longValueExact()
            // A positive entry that rounds to zero bytes must not become a
            // zero/unlimited limit behind the admin's back.
            if (gb.signum() > 0 && bytes == 0L) Parsed(null, ERR_INVALID_NUMBER) else Parsed(bytes)
        } catch (_: ArithmeticException) {
            Parsed(null, ERR_DATA_RANGE)
        }
    }

    fun parseDays(raw: String, rangeError: String = ERR_EXPIRE_RANGE): Parsed {
        val text = normalizeNumericInput(raw).trim()
        if (text.isEmpty()) return Parsed(null)
        if (text.length > 64 || !decimalPattern.matches(text)) return Parsed(null, ERR_INVALID_NUMBER)
        val days = text.toBigDecimalOrNull() ?: return Parsed(null, ERR_INVALID_NUMBER)
        return try {
            val seconds = days.multiply(secondsPerDay).setScale(0, RoundingMode.HALF_UP).longValueExact()
            when {
                days.signum() > 0 && seconds == 0L -> Parsed(null, ERR_INVALID_NUMBER)
                seconds > UserTemplateItem.MAX_EXPIRE_SECONDS -> Parsed(null, rangeError)
                else -> Parsed(seconds)
            }
        } catch (_: ArithmeticException) {
            Parsed(null, rangeError)
        }
    }

    fun parseHwid(raw: String): Parsed {
        val text = normalizeNumericInput(raw).trim()
        if (text.isEmpty()) return Parsed(null)
        if (text.length > 64 || !integerPattern.matches(text)) return Parsed(null, ERR_INVALID_NUMBER)
        val value = text.toLongOrNull() ?: return Parsed(null, ERR_INVALID_NUMBER)
        if (value > Int.MAX_VALUE) return Parsed(null, ERR_INVALID_NUMBER)
        return Parsed(value)
    }

    /**
     * Exact duration split for summaries: 36 h -> [(1, DAY), (12, HOUR)],
     * never truncated to whole days. Zero/negative -> empty.
     */
    enum class DurationUnit { DAY, HOUR, MINUTE, SECOND }

    fun durationParts(seconds: Long): List<Pair<Long, DurationUnit>> {
        if (seconds <= 0L) return emptyList()
        val parts = mutableListOf<Pair<Long, DurationUnit>>()
        var rest = seconds
        for ((unitSeconds, unit) in listOf(
            86_400L to DurationUnit.DAY, 3_600L to DurationUnit.HOUR,
            60L to DurationUnit.MINUTE, 1L to DurationUnit.SECOND
        )) {
            val count = rest / unitSeconds
            if (count > 0L) parts += count to unit
            rest %= unitSeconds
        }
        return parts
    }
}
