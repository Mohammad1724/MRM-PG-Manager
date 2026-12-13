package com.mrm.pgmanager.data.model

import java.math.BigDecimal
import java.math.RoundingMode

/** Conversions for user forms; unchanged server values must not be reconstructed from display text. */
internal object UserEditorFields {
    private val bytesPerGiB = BigDecimal.valueOf(1_073_741_824L)
    private val smallLimit = BigDecimal("0.005")
    const val MaxDurationSeconds = 2_147_483_647L

    fun formatDataLimit(bytes: Long): String {
        if (bytes <= 0L) return ""
        val value = BigDecimal.valueOf(bytes).divide(bytesPerGiB, 9, RoundingMode.HALF_UP)
        val display = if (value < smallLimit) value else value.setScale(2, RoundingMode.HALF_UP)
        return display.stripTrailingZeros().toPlainString()
    }

    /** Null means invalid; an empty field explicitly means unlimited. */
    fun parseDataLimit(text: String): Long? {
        val value = com.mrm.pgmanager.utils.normalizeDecimalInput(text).trim()
        if (value.isEmpty()) return 0L
        if (value.length > 64) return null
        val gigabytes = value.toBigDecimalOrNull() ?: return null
        if (gigabytes.signum() < 0) return null
        return try {
            val bytes = gigabytes.multiply(bytesPerGiB).setScale(0, RoundingMode.HALF_UP).longValueExact()
            if (gigabytes.signum() > 0 && bytes == 0L) null else bytes
        } catch (_: ArithmeticException) {
            null
        }
    }

    /**
     * Auto-delete offset: blank inherits the panel default and any
     * negative value disables cleanup (panel semantics, stated in the
     * hint) — but the magnitude is bounded like every other duration
     * so a stray extra digit cannot schedule deletion millennia out.
     */
    fun validAutoDeleteDays(text: String): Boolean =
        text.isBlank() || text.trim().toIntOrNull()
            ?.let { it in -com.mrm.pgmanager.utils.FormDuration.MAX_DAYS..com.mrm.pgmanager.utils.FormDuration.MAX_DAYS } == true

    fun validHwidLimit(text: String): Boolean =
        text.isBlank() || text.trim().toIntOrNull()?.let { it >= 0 } == true

    /** Null is invalid; an empty field means a zero timeout. */
    fun timeoutSeconds(days: String): Long? {
        if (days.isBlank()) return 0L
        val value = days.toLongOrNull() ?: return null
        if (value < 0L || value > MaxDurationSeconds / 86_400L) return null
        return value * 86_400L
    }

    /** How a save with a selected template must proceed. */
    enum class TemplateSaveMode {
        /** No template selected: ordinary save. */
        NORMAL,

        /** Apply the template, then the form's own edits on top. */
        APPLY_BOTH,

        /** Template only; other edits would be discarded, so confirm first. */
        CONFIRM_DISCARD
    }

    /**
     * ویرایشِ کاربرِ موجود می‌تواند هر دو را اعمال کند: اول قالب، بعد
     * ویرایش‌های فرم با بدنهٔ کمینهٔ `modifyUser` (فقط فیلدهای دست‌خورده).
     * ساخت نمی‌تواند: قالب ممکن است نام کاربری را با پیشوند/پسوند عوض کند و
     * `auto_delete_in_days` بعد از ساخت قابل اعمال نیست؛ پس اگر ویرایشِ
     * دیگری هست، دورریختنش باید صریح تأیید شود.
     */
    fun templateSaveMode(
        isCreating: Boolean,
        templateSelected: Boolean,
        hasDiscardedEdits: Boolean,
        canApplyBoth: Boolean
    ): TemplateSaveMode = when {
        !templateSelected -> TemplateSaveMode.NORMAL
        !isCreating && canApplyBoth -> TemplateSaveMode.APPLY_BOTH
        hasDiscardedEdits -> TemplateSaveMode.CONFIRM_DISCARD
        else -> TemplateSaveMode.NORMAL
    }

    /**
     * کلیدِ ویرایش‌هایی که ذخیرهٔ «فقط قالب» دور می‌ریزد — برای نام‌بردنشان
     * در تأیید. یادداشت دور ریخته نمی‌شود (همراه قالب فرستاده می‌شود) و
     * حجم/مدتی که از خودِ قالب آمده‌اند ویرایشِ کاربر نیستند.
     */
    fun discardedTemplateEdits(
        statusChanged: Boolean,
        groupsChanged: Boolean,
        limitManuallyEdited: Boolean,
        daysManuallyEdited: Boolean,
        hwidChanged: Boolean,
        nextPlanChanged: Boolean,
        resetStrategyChanged: Boolean,
        autoDeleteSet: Boolean
    ): List<String> = buildList {
        if (statusChanged) add("status")
        if (groupsChanged) add("groups")
        if (limitManuallyEdited) add("dataLimit")
        if (daysManuallyEdited) add("expiry")
        if (hwidChanged) add("hwid")
        if (nextPlanChanged) add("nextPlan")
        if (resetStrategyChanged) add("resetStrategy")
        if (autoDeleteSet) add("autoDelete")
    }

    /** Keep the exact server duration unless the displayed duration was deliberately edited. */
    fun onHoldSeconds(originalSeconds: Long?, durationEdited: Boolean, days: Int?): Long? {
        if (!durationEdited && originalSeconds != null && originalSeconds in 1L..MaxDurationSeconds) return originalSeconds
        return days?.let { timeoutSeconds(it.toString()) }?.takeIf { it > 0L }
    }
}
