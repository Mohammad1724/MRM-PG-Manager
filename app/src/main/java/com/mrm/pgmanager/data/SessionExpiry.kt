package com.mrm.pgmanager.data

import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Central 401 signal. Every authenticated panel request that gets a 401
 * publishes the exact session that was rejected here, no matter which
 * screen issued it (Manage Panel, groups, templates, settings, workers…).
 * Previously only Dashboard/Statistics/Users handled expiry, so a 401
 * elsewhere left a dead session on screen with generic errors.
 *
 * A queue of uniquely-identified events, not a single slot: the old
 * single [Session] slot lost signals — a second account's 401 overwrote
 * the first, and a fresh 401 for the same credential after re-login
 * could be swallowed by the previous event's consume (equal values).
 * State (not a one-shot event) so a 401 that lands before the shell
 * starts collecting is not lost; MainActivity consumes each event by id
 * after handling it. Expiry still applies only to the active session.
 */
object SessionExpiry {
    data class Event(val id: Long, val session: Session)

    private val nextId = AtomicLong(1L)
    private val _pending = MutableStateFlow<List<Event>>(emptyList())
    val pending: StateFlow<List<Event>> = _pending.asStateFlow()

    fun publish(session: Session) {
        val event = Event(nextId.getAndIncrement(), session)
        // Bounded: a burst of parallel 401s must not grow the queue
        // without limit; the newest events are the ones that matter.
        _pending.update { (it + event).takeLast(MAX_PENDING) }
    }

    fun consume(eventId: Long) {
        _pending.update { list -> list.filterNot { it.id == eventId } }
    }

    private const val MAX_PENDING = 64
}
