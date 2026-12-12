package com.mrm.pgmanager.data

import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central 401 signal. Every authenticated panel request that gets a 401
 * publishes the exact session that was rejected here, no matter which
 * screen issued it (Manage Panel, groups, templates, settings, workers…).
 * Previously only Dashboard/Statistics/Users handled expiry, so a 401
 * elsewhere left a dead session on screen with generic errors.
 *
 * State (not a one-shot event) so a 401 that lands before the shell starts
 * collecting is not lost; MainActivity consumes it after handling, so a
 * later re-login with the same credential is not expired by a stale signal.
 * It expires the session only if it is still the active one.
 */
object SessionExpiry {
    private val _pending = MutableStateFlow<Session?>(null)
    val pending: StateFlow<Session?> = _pending.asStateFlow()

    fun publish(session: Session) {
        _pending.value = session
    }

    fun consume(session: Session) {
        if (_pending.value == session) _pending.value = null
    }
}
