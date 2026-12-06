package com.mrm.pgmanager.utils

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingUserActionTest {
    @Test fun `only one active offline job can claim the pending slot`() {
        val pending = PendingUserAction()
        val first = Job()
        val second = Job()
        assertTrue(pending.tryClaim(first))
        assertFalse(pending.tryClaim(second))
        pending.release(first)
        assertTrue(pending.tryClaim(second))
        first.cancel(); second.cancel()
    }

    @Test fun `late release from an old job cannot clear the new owner`() {
        val pending = PendingUserAction()
        val first = Job()
        val second = Job()
        val third = Job()
        pending.tryClaim(first)
        pending.release(first)
        pending.tryClaim(second)
        pending.release(first)
        assertFalse(pending.tryClaim(third))
        first.cancel(); second.cancel(); third.cancel()
    }

    @Test fun `cancel removes a waiting action before the network returns`() {
        runBlocking {
            val pending = PendingUserAction()
            val claimed = CompletableDeferred<Unit>()
            val online = CompletableDeferred<Unit>()
            var calls = 0
            val job = launch {
                val self = coroutineContext[Job]!!
                assertTrue(pending.tryClaim(self))
                claimed.complete(Unit)
                try { online.await(); calls++ } finally { pending.release(self) }
            }
            claimed.await()
            assertTrue(pending.cancel(job))
            online.complete(Unit)
            job.cancelAndJoin()
            assertEquals(0, calls)
        }
    }

    @Test fun `stale cancel callback cannot cancel an action already sent or a newer waiter`() {
        val pending = PendingUserAction()
        val first = Job()
        val next = Job()
        pending.tryClaim(first)
        pending.release(first)
        assertFalse(pending.cancel(first))
        assertTrue(first.isActive)
        pending.tryClaim(next)
        assertFalse(pending.cancel(first))
        assertTrue(next.isActive)
        first.cancel(); next.cancel()
    }

    @Test fun `a pending cancel callback is bound to its original job`() {
        val pending = PendingUserAction()
        val first = Job()
        val next = Job()
        pending.tryClaim(first)
        val cancel = pending.cancellationCallback()
        pending.release(first)
        pending.tryClaim(next)
        cancel(); cancel()
        assertTrue(first.isActive)
        assertTrue(next.isActive)
        pending.cancellationCallback()()
        assertFalse(next.isActive)
        first.cancel()
    }

    @Test fun `completed waiters do not block another action`() {
        val pending = PendingUserAction()
        val first = Job()
        val next = Job()
        pending.tryClaim(first)
        first.complete()
        assertTrue(pending.tryClaim(next))
        next.cancel()
    }

    @Test fun `retry and undo callback can be consumed only once`() {
        var calls = 0
        val callback = singleUseCallback { calls++ }
        repeat(5) { callback() }
        assertEquals(1, calls)
    }

    @Test fun `each feedback action has its own single use token`() {
        var calls = 0
        val first = singleUseCallback { calls++ }
        val second = singleUseCallback { calls++ }
        first(); second(); first(); second()
        assertEquals(2, calls)
    }
}
