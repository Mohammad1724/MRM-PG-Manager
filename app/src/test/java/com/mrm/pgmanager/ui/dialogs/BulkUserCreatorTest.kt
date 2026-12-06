package com.mrm.pgmanager.ui.dialogs

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkUserCreatorTest {
    @Test fun `applied batch with lost response never falls back to individual creation`() {
        runBlocking {
            var serverCreated = 0
            var oneCalls = 0
            val errors = mutableListOf<Throwable>()
            val confirmed = runUserCreation(3,
                createBatch = { serverCreated += 3; throw IOException("response lost") },
                createOne = { oneCalls++; serverCreated++ }, canContinue = { true },
                stopAfterError = { true }, onProgress = { _, _, error -> error?.let(errors::add) })
            assertEquals(3, serverCreated)
            assertEquals(0, oneCalls)
            assertEquals(0, confirmed)
            assertEquals(1, errors.size)
        }
    }

    @Test fun `any rejected or malformed batch stops without a second write path`() {
        runBlocking {
            var oneCalls = 0
            var batchCalls = 0
            runUserCreation(3, createBatch = { batchCalls++; error("401 or malformed response") },
                createOne = { oneCalls++ }, canContinue = { true }, stopAfterError = { false }, onProgress = { _, _, _ -> })
            assertEquals(1, batchCalls)
            assertEquals(0, oneCalls)
        }
    }

    @Test fun `successful batch reports only the confirmed result`() {
        runBlocking {
            val progress = mutableListOf<Pair<Int, Int>>()
            val created = runUserCreation(3, createBatch = { 2 }, createOne = { error("no fallback") },
                canContinue = { true }, stopAfterError = { true },
                onProgress = { attempted, confirmed, _ -> progress += attempted to confirmed })
            assertEquals(2, created)
            assertEquals(listOf(3 to 2), progress)
        }
    }

    @Test fun `batch cancellation is propagated and never converted into fallback`() {
        runBlocking {
            var callbacks = 0
            var cancelled = false
            try {
                runUserCreation(3, createBatch = { throw CancellationException("stop") },
                    createOne = { error("no fallback") }, canContinue = { true }, stopAfterError = { false },
                    onProgress = { _, _, _ -> callbacks++ })
            } catch (_: CancellationException) { cancelled = true }
            assertTrue(cancelled)
            assertEquals(0, callbacks)
        }
    }

    @Test fun `manual creation stops at the first uncertain write`() {
        runBlocking {
            val attempted = mutableListOf<Int>()
            val created = runUserCreation(5, createBatch = null, createOne = { index ->
                attempted += index
                if (index == 1) throw IOException("possibly applied")
            }, canContinue = { true }, stopAfterError = { it is IOException }, onProgress = { _, _, _ -> })
            assertEquals(listOf(0, 1), attempted)
            assertEquals(1, created)
        }
    }

    @Test fun `known per user validation failure does not repeat or stop other manual users`() {
        runBlocking {
            val attempted = mutableListOf<Int>()
            val created = runUserCreation(3, createBatch = null, createOne = { index ->
                attempted += index
                if (index == 1) error("422 invalid")
            }, canContinue = { true }, stopAfterError = { it is IOException }, onProgress = { _, _, _ -> })
            assertEquals(listOf(0, 1, 2), attempted)
            assertEquals(2, created)
        }
    }

    @Test fun `changed account stops the remaining manual requests`() {
        runBlocking {
            var current = true
            var calls = 0
            runUserCreation(3, createBatch = null, createOne = { calls++; current = false },
                canContinue = { current }, stopAfterError = { true }, onProgress = { _, _, _ -> })
            assertEquals(1, calls)
            runUserCreation(3, createBatch = { error("old account must not send") },
                createOne = { error("old account must not send") }, canContinue = { false },
                stopAfterError = { true }, onProgress = { _, _, _ -> })
        }
    }

    @Test fun `cancelling an in flight manual creation starts no more requests`() {
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val blocked = CompletableDeferred<Unit>()
            var calls = 0
            val job = launch {
                runUserCreation(3, createBatch = null, createOne = {
                    calls++; started.complete(Unit); blocked.await()
                }, canContinue = { true }, stopAfterError = { false }, onProgress = { _, _, _ -> })
            }
            started.await()
            job.cancelAndJoin()
            assertEquals(1, calls)
        }
    }
}
