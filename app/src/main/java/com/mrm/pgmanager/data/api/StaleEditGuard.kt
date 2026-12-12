package com.mrm.pgmanager.data.api

import org.json.JSONArray
import org.json.JSONObject

/** The server copy changed under an open editor; saving would revert it. */
internal class StaleEditException(val fields: List<String>) :
    IllegalStateException("Changed on the server: ${fields.joinToString()}")

/**
 * Three-way merge for whole-body PUT editors (admin/role/group/template):
 * the panel has no version precondition, so before saving we refetch and
 * merge only the fields the user actually changed onto the fresh copy.
 * A field changed on both sides to different values is a conflict and the
 * save is blocked instead of silently reverting the concurrent edit.
 * This is conflict detection, not an atomic compare-and-swap.
 */
internal object StaleEditGuard {

    private object Missing

    /** Canonical form: sorted keys, numbers normalised (1 == 1.0). */
    fun canonical(value: Any?): String = when (value) {
        null, Missing, JSONObject.NULL -> "null"
        is JSONObject -> value.keys().asSequence().sorted()
            .joinToString(",", "{", "}") { key -> "${JSONObject.quote(key)}:${canonical(value.opt(key))}" }
        is JSONArray -> (0 until value.length())
            .joinToString(",", "[", "]") { canonical(value.opt(it)) }
        is Number -> {
            val d = value.toDouble()
            if (d == d.toLong().toDouble()) d.toLong().toString() else d.toString()
        }
        is String -> JSONObject.quote(value)
        else -> value.toString()
    }

    fun equivalent(a: Any?, b: Any?): Boolean = canonical(a) == canonical(b)

    /**
     * Fields (top-level keys of [keys], or all keys present in either copy)
     * whose value differs between the editor snapshot and the fresh copy.
     */
    fun changedFields(initial: JSONObject, latest: JSONObject, keys: Collection<String>? = null): List<String> {
        val all = keys ?: (initial.keys().asSequence() + latest.keys().asSequence()).toSet()
        return all.filter { key ->
            !equivalent(
                if (initial.has(key)) initial.opt(key) else Missing,
                if (latest.has(key)) latest.opt(key) else Missing
            )
        }
    }

    /** Block the save when any of [keys] changed on the server since [initial]. */
    fun requireUnchanged(initial: JSONObject, latest: JSONObject, keys: Collection<String>) {
        val changed = changedFields(initial, latest, keys)
        if (changed.isNotEmpty()) throw StaleEditException(changed)
    }

    /**
     * Merge [requested] (built from the stale snapshot) onto [latest]:
     * keys the user changed relative to [initial] win, untouched keys keep
     * the fresh server value, keys changed on both sides conflict.
     * Keys only in [requested] (e.g. a new password) always pass through.
     */
    fun merge(initial: JSONObject, latest: JSONObject, requested: JSONObject): JSONObject {
        // Only requested keys are sent; an untouched key takes the fresh
        // server value instead of the stale snapshot value in [requested].
        val out = JSONObject()
        val conflicts = mutableListOf<String>()
        // A key present in the snapshot but dropped from the request is an
        // implicit clear: if the server changed it meanwhile, conflict.
        val keys = (requested.keys().asSequence() + initial.keys().asSequence()).toSet()
        for (key in keys) {
            if (!requested.has(key)) {
                val initialValue = initial.opt(key)
                val latestValue = if (latest.has(key)) latest.opt(key) else Missing
                if (!equivalent(initialValue, latestValue)) conflicts += key
                continue
            }
            val initialValue = if (initial.has(key)) initial.opt(key) else Missing
            val latestValue = if (latest.has(key)) latest.opt(key) else Missing
            val requestedValue = requested.opt(key)
            val userChanged = !equivalent(initialValue, requestedValue)
            val serverChanged = !equivalent(initialValue, latestValue)
            when {
                !userChanged -> if (latestValue !== Missing) out.put(key, latestValue)
                serverChanged && !equivalent(requestedValue, latestValue) -> conflicts += key
                else -> out.put(key, requestedValue)
            }
        }
        if (conflicts.isNotEmpty()) throw StaleEditException(conflicts)
        return out
    }
}
