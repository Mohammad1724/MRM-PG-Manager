package com.mrm.pgmanager.ui.dialogs

import java.util.concurrent.atomic.AtomicBoolean

/** یک تأیید فقط یک بار مصرف شود، حتی پیش از رسیدنِ فریمِ بعدی و حذف پنجره. */
internal class ConfirmationSubmission {
    private val submitted = AtomicBoolean(false)
    fun tryClaim(typed: String, requiredWord: String?): Boolean =
        (requiredWord == null || typed.trim() == requiredWord) && submitted.compareAndSet(false, true)
}
