package com.mrm.pgmanager.data.model

/**
 * Debt totals grouped by currency. Amounts in different currencies must
 * never be summed under one label; blank legacy currencies fall back to
 * [fallbackCurrency]. Largest total first, currency name breaks ties.
 */
internal fun debtorTotalsByCurrency(
    debtors: Collection<DebtorInfo>,
    fallbackCurrency: String
): List<Pair<String, Long>> =
    debtors.groupBy { it.currency.ifBlank { fallbackCurrency } }
        .map { (currency, rows) -> currency to rows.sumOf { it.amount } }
        .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })

data class DebtorInfo(
    val username: String,
    val baseUrl: String,
    val amount: Long,
    val currency: String = "",
    val markedAt: Long,
    val notes: String = "",
    val autoDisabled: Boolean = false,
    val userId: Long = 0L,
    /** فقط پس از موفقیتِ قطعِ همین شناسه در نسخهٔ جدید ثبت می‌شود؛ فلگ قدیمی کافی نیست. */
    val autoDisabledByApp: Boolean = false,
    /**
     * مدیری که این بدهکار را ثبت کرده (نام کاربری نشست). شمارش بدهکاران فقط
     * برای همان مدیر است؛ روی یک پنل با چند حساب، بدهکاران مدیر دیگر نباید
     * در شمارش این مدیر بیایند. رکورد قدیمیِ بدون مالک (خالی) برای مدیر
     * فعلی شمرده می‌شود تا دادهٔ موجود گم نشود و با اولین ویرایش مالک می‌گیرد.
     */
    val ownerAdmin: String = ""
) {
    fun belongsToAdmin(panelBaseUrl: String, adminUsername: String): Boolean =
        baseUrl == panelBaseUrl && (ownerAdmin.isBlank() || ownerAdmin == adminUsername)

    fun matchesUser(panelBaseUrl: String, id: Long, name: String): Boolean =
        baseUrl == panelBaseUrl && userId > 0L && id == userId && username == name

    /** رکوردِ قدیمی برای نمایش/اصلاح باقی می‌ماند، نه برای قطع/وصلِ خودکار. */
    fun canDisplayFor(panelBaseUrl: String, id: Long, name: String): Boolean =
        baseUrl == panelBaseUrl && username == name && (userId == 0L || matchesUser(panelBaseUrl, id, name))

    fun canAutoEnable(panelBaseUrl: String, id: Long, name: String): Boolean =
        autoDisabled && autoDisabledByApp && matchesUser(panelBaseUrl, id, name)

    fun isOverdue(afterHours: Int): Boolean {
        if (afterHours <= 0) return false
        val deadline = markedAt + afterHours * 3600_000L
        return System.currentTimeMillis() > deadline
    }
    fun overdueHours(afterHours: Int): Int {
        if (!isOverdue(afterHours)) return 0
        val diff = System.currentTimeMillis() - (markedAt + afterHours * 3600_000L)
        return (diff / 3600_000L).toInt()
    }
}

