package com.mrm.pgmanager.data.api

import com.mrm.pgmanager.data.model.PanelCore

/** The panel stores tag sets as comma-separated strings and drops empty entries. */
internal fun coreTagCanRoundTrip(tag: String): Boolean = tag.isNotEmpty() && ',' !in tag

/** Canonical form (object keys sorted recursively) so two configs compare by content, not formatting. */
internal fun canonicalCoreConfig(json: String): String? = runCatching {
    canonicalJsonValue(org.json.JSONObject(json)).toString()
}.getOrNull()

private fun canonicalJsonValue(value: Any?): Any? = when (value) {
    is org.json.JSONObject -> {
        val sorted = org.json.JSONObject()
        value.keys().asSequence().sorted().forEach { key -> sorted.put(key, canonicalJsonValue(value.opt(key))) }
        sorted
    }
    is org.json.JSONArray -> {
        val copy = org.json.JSONArray()
        for (index in 0 until value.length()) copy.put(canonicalJsonValue(value.opt(index)))
        copy
    }
    else -> value
}

/** Section sizes of a core config for the editor summary; null when the JSON is not an object. */
internal data class CoreConfigCounts(val inbounds: Int, val outbounds: Int, val routingRules: Int)

internal fun coreConfigCounts(configJson: String): CoreConfigCounts? = runCatching {
    val root = org.json.JSONObject(configJson)
    CoreConfigCounts(
        inbounds = root.optJSONArray("inbounds")?.length() ?: 0,
        outbounds = root.optJSONArray("outbounds")?.length() ?: 0,
        routingRules = root.optJSONObject("routing")?.optJSONArray("rules")?.length() ?: 0
    )
}.getOrNull()

/** The core API accepts the whole configuration even when only a label is edited. */
internal data class CoreEditValues(
    val name: String,
    val type: String?,
    val excludeInboundTags: List<String>,
    val fallbacksInboundTags: List<String>
)

/** A request may have reached the server, but its result could not be confirmed. */
internal class CoreUpdateUnconfirmedException : IllegalStateException("Core update could not be confirmed")

/** Contains field names only, never configuration values. */
internal class CoreEditConflictException(val fields: List<String>) :
    IllegalStateException("The core changed on the server: ${fields.joinToString()}")

/**
 * Merge only deliberate edits into a fresh server snapshot. The panel has no version
 * precondition, so another writer can still change the core between GET and PUT.
 */
internal object CoreEditMerge {
    fun merge(initial: PanelCore, latest: PanelCore, edit: CoreEditValues): CoreEditValues {
        require(initial.id > 0 && initial.id == latest.id) { "Invalid core snapshot" }
        val conflicts = mutableListOf<String>()

        fun <T> choose(field: String, before: T, now: T, requested: T): T {
            if (requested == before) return now
            if (now != before && requested != now) conflicts += field
            return requested
        }

        val requestedName = if (edit.name == initial.name) initial.name else edit.name.trim()
        val name = choose("name", initial.name, latest.name, requestedName)
        val type = choose("type", initial.type, latest.type, edit.type)
        val exclude = choose(
            "exclude_inbound_tags", initial.excludeInboundTags.toSet(),
            latest.excludeInboundTags.toSet(), edit.excludeInboundTags.toSet()
        )
        val fallbacks = choose(
            "fallbacks_inbound_tags", initial.fallbacksInboundTags.toSet(),
            latest.fallbacksInboundTags.toSet(), edit.fallbacksInboundTags.toSet()
        )
        if (conflicts.isNotEmpty()) throw CoreEditConflictException(conflicts)
        return CoreEditValues(name, type, exclude.toList(), fallbacks.toList())
    }
}
