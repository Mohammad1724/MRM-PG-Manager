package com.mrm.pgmanager.ui.dialogs

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/**
 * ساختِ batch فقط یک بار اجرا می‌شود؛ حتی نتیجهٔ نامعلوم هرگز به ساختِ تکی
 * fallback نمی‌کند. مسیرِ تکی صرفاً برای فرمِ دستی است، نه تکرارِ batch شکست‌خورده.
 */
internal suspend fun runUserCreation(
    count: Int,
    createBatch: (suspend () -> Int)?,
    createOne: suspend (Int) -> Unit,
    canContinue: () -> Boolean,
    stopAfterError: (Throwable) -> Boolean,
    onProgress: (attempted: Int, created: Int, error: Throwable?) -> Unit
): Int {
    require(count > 0)
    currentCoroutineContext().ensureActive()
    if (!canContinue()) return 0
    if (createBatch != null) {
        val created = try {
            createBatch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onProgress(0, 0, e)
            return 0
        }
        onProgress(count, created, null)
        return created
    }
    var created = 0
    for (index in 0 until count) {
        currentCoroutineContext().ensureActive()
        if (!canContinue()) break
        val error = try {
            createOne(index)
            created++
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e
        }
        onProgress(index + 1, created, error)
        if (error != null && stopAfterError(error)) break
        if (index + 1 < count) delay(150)
    }
    return created
}
