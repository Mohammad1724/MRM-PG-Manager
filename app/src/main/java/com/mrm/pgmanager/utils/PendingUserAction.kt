package com.mrm.pgmanager.utils

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Job

/** فقط یک عملیاتِ آفلاین در هر صفحه منتظر می‌ماند؛ Retry صفِ موازی نمی‌سازد. */
internal class PendingUserAction {
    private var owner: Job? = null

    @Synchronized
    fun tryClaim(job: Job): Boolean {
        if (owner?.isActive == true) return false
        owner = job
        return true
    }

    @Synchronized
    fun cancel(job: Job): Boolean {
        if (owner !== job || !job.isActive) return false
        owner = null
        job.cancel()
        return true
    }

    @Synchronized
    fun cancellationCallback(): () -> Unit {
        val job = owner
        return singleUseCallback { if (job != null) cancel(job) }
    }

    @Synchronized
    fun release(job: Job) {
        if (owner === job) owner = null
    }
}

/** callbackهای سراسریِ Retry/Undo حتی با چند لمس فقط یک بار مصرف می‌شوند. */
internal fun singleUseCallback(action: () -> Unit): () -> Unit {
    val used = AtomicBoolean(false)
    return { if (used.compareAndSet(false, true)) action() }
}
