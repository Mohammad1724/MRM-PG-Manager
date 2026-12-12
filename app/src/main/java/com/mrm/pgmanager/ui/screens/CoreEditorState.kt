package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.api.canonicalCoreConfig
import com.mrm.pgmanager.data.api.coreTagCanRoundTrip
import com.mrm.pgmanager.data.model.CoreType
import com.mrm.pgmanager.data.model.PanelCore

/** Pretty-print for the editor; unparseable text is shown as-is so nothing is lost. */
internal fun prettyCoreConfig(raw: String): String =
    runCatching { org.json.JSONObject(raw).toString(2) }.getOrDefault(raw)

internal data class CoreEditorDraft(
    val name: String,
    val type: String,
    val exclude: Set<String>,
    val fallbacks: Set<String>,
    val restartNodes: Boolean = false,
    val config: String = ""
) {
    fun configChanged(initial: PanelCore): Boolean =
        canonicalCoreConfig(config) != canonicalCoreConfig(initial.config)

    fun isDirty(initial: PanelCore): Boolean =
        name != initial.name || type.ifBlank { null } != initial.type ||
            exclude != initial.excludeInboundTags.toSet() || fallbacks != initial.fallbacksInboundTags.toSet() ||
            restartNodes || configChanged(initial)

    fun nameError(): CoreNameError? = when {
        name.isBlank() -> CoreNameError.EMPTY
        name.trim().codePointCount(0, name.trim().length) > 256 -> CoreNameError.TOO_LONG
        else -> null
    }

    fun configError(): CoreConfigError? {
        val parsed = runCatching { org.json.JSONObject(config) }.getOrNull()
        return when {
            parsed == null -> CoreConfigError.INVALID
            parsed.length() == 0 -> CoreConfigError.EMPTY
            else -> null
        }
    }

    fun hasUnstorableTags(): Boolean = (exclude + fallbacks).any { !coreTagCanRoundTrip(it) }

    fun wireGuardHasTags(): Boolean = type == CoreType.WG && (exclude.isNotEmpty() || fallbacks.isNotEmpty())

    /**
     * The panel only implements Xray and WireGuard cores (`CORE_CLASSES`);
     * mtproto/singbox exist in the type enum but creating/editing them as
     * Xray is misleading and the panel rejects them on save.
     */
    fun isUnsupportedType(): Boolean = type == CoreType.MTPROTO || type == CoreType.SING_BOX

    /**
     * Duplicate inbound/outbound/balancer tags: Xray requires unique tags
     * and the panel save fails with a generic error, so flag them inline.
     */
    fun duplicateTags(): List<String> {
        if (type == CoreType.WG || isUnsupportedType()) return emptyList()
        val root = runCatching { org.json.JSONObject(config) }.getOrNull() ?: return emptyList()
        val seen = mutableSetOf<String>()
        val duplicates = mutableListOf<String>()
        fun scan(array: org.json.JSONArray?) {
            if (array == null) return
            for (i in 0 until array.length()) {
                val tag = array.optJSONObject(i)?.opt("tag") as? String ?: continue
                if (tag.isBlank()) continue
                if (!seen.add(tag) && tag !in duplicates) duplicates += tag
            }
        }
        scan(root.optJSONArray("inbounds"))
        scan(root.optJSONArray("outbounds"))
        scan(root.optJSONObject("routing")?.optJSONArray("balancers"))
        return duplicates
    }

    fun tagsTooLong(): Boolean = listOf(exclude, fallbacks).any { tags ->
        val value = tags.joinToString(",")
        value.codePointCount(0, value.length) > 2048
    }

    companion object {
        fun from(core: PanelCore) = CoreEditorDraft(
            name = core.name, type = core.type.orEmpty(), exclude = core.excludeInboundTags.toSet(),
            fallbacks = core.fallbacksInboundTags.toSet(), config = prettyCoreConfig(core.config)
        )
    }
}

/** Create (incl. Duplicate) saves unchanged; only edits require dirty. */
internal fun coreSaveEnabled(creating: Boolean, dirty: Boolean, blocked: Boolean): Boolean =
    !blocked && (creating || dirty)

internal enum class CoreNameError { EMPTY, TOO_LONG }

internal enum class CoreConfigError { INVALID, EMPTY }
