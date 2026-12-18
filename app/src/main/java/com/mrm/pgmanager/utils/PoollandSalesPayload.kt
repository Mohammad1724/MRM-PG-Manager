package com.mrm.pgmanager.utils

import com.mrm.pgmanager.data.model.TemplateOptions
import com.mrm.pgmanager.data.model.UserTemplateItem
import java.util.Base64
import java.util.UUID

/**
 * Wire contract with poolland (the seller's ledger app):
 *
 * `poolland://record-sales?v=1&events=<base64url UTF-8 JSON array>`
 *
 * Each event is
 * `{event_id, kind, username, template_id, template_name, volume_gb,
 * duration_days, expiry_epoch_ms}` with nullable template/volume/duration/
 * expiry. This file is the pure half — payload building, encoding and the
 * trigger decisions — so every rule is unit-testable without a device.
 * [PoollandSalesRecorder] is the Android half (setting, intent, toast).
 *
 * A sale is recorded only for a template-driven panel operation that has
 * fully succeeded: creating a user from a template ([PoollandSaleKind.PURCHASE])
 * or applying a template to existing users ([PoollandSaleKind.RENEWAL],
 * single or bulk, usage reset included). Plain edits, manual creation and
 * failed/partial panel operations never reach this code; the decisions
 * below additionally refuse a reported count below the expected one.
 */
enum class PoollandSaleKind(val wireName: String) {
    PURCHASE("purchase"),
    RENEWAL("renewal")
}

data class PoollandSaleEvent(
    val eventId: String,
    val kind: PoollandSaleKind,
    val username: String,
    val templateId: Int?,
    val templateName: String,
    val volumeGb: Double?,
    val durationDays: Int?,
    val expiryEpochMs: Long?
)

/**
 * Effective values that replace the template's own when a template apply
 * is combined with form edits that override volume/expiry (apply-both).
 * Each `override*` flag distinguishes "the edit set this to null
 * (unlimited / no expiry)" from "no override, use the template".
 */
data class PoollandEventOverrides(
    val volumeBytes: Long? = null,
    val overrideVolume: Boolean = false,
    val durationDays: Int? = null,
    val overrideDuration: Boolean = false,
    val expiryEpochMs: Long? = null,
    val overrideExpiry: Boolean = false
)

/** What a bulk-create run may do about recording its sales. */
enum class PoollandBulkCreateDecision {
    /** Sequential template creation, every user created: record all. */
    RECORD,

    /** Manual (template-less) creation is never a template sale. */
    SKIP_NOT_TEMPLATE,

    /** The setting is off: stay silent, exactly as the admin asked. */
    SKIP_DISABLED,

    /** Nothing was created, so there is no sale to record. */
    SKIP_NONE_CREATED,

    /**
     * Server-random names: the panel response carries only subscription
     * URLs, so the created usernames are unknown. Recording guessed names
     * would book sales against the wrong customers — notify instead.
     */
    NOTIFY_NAMES_UNKNOWN,

    /**
     * Only part of the batch was created and which sequential names
     * succeeded is not reported — notify instead of guessing a subset.
     */
    NOTIFY_PARTIAL
}

object PoollandSalesPayload {

    /** Bytes per "GB" everywhere in this app (GiB), matching the editor. */
    const val BYTES_PER_GB: Long = 1_073_741_824L

    private const val SECONDS_PER_DAY: Long = 86_400L

    /**
     * The gate every recording passes: setting on, panel operation fully
     * successful, and a reported affected count (when the panel reports
     * one) covering everyone expected. A null count means the panel
     * reported none and its successful response is the only evidence —
     * the same contract as the template-apply count check.
     */
    fun shouldRecord(
        enabled: Boolean,
        panelSuccess: Boolean,
        reportedCount: Int?,
        expectedCount: Int
    ): Boolean =
        enabled && panelSuccess && expectedCount > 0 &&
            (reportedCount == null || reportedCount >= expectedCount)

    fun bulkCreateDecision(
        enabled: Boolean,
        useTemplate: Boolean,
        sequential: Boolean,
        created: Int,
        total: Int
    ): PoollandBulkCreateDecision = when {
        !useTemplate -> PoollandBulkCreateDecision.SKIP_NOT_TEMPLATE
        !enabled -> PoollandBulkCreateDecision.SKIP_DISABLED
        created <= 0 || total <= 0 -> PoollandBulkCreateDecision.SKIP_NONE_CREATED
        !sequential -> PoollandBulkCreateDecision.NOTIFY_NAMES_UNKNOWN
        created < total -> PoollandBulkCreateDecision.NOTIFY_PARTIAL
        else -> PoollandBulkCreateDecision.RECORD
    }

    /**
     * The username the panel actually creates from a template: its
     * prefix/suffix wrap the entered/generated name. With a `read_simple`
     * template ([UserTemplateItem.detailsKnown] false) the affixes are
     * unknown, so the entered name is the best available value; the
     * recorder first tries to fetch the full template to close that gap.
     */
    fun createdUsername(entered: String, template: UserTemplateItem): String =
        if (template.detailsKnown) {
            template.usernamePrefix.orEmpty() + entered + template.usernameSuffix.orEmpty()
        } else {
            entered
        }

    /**
     * One event per distinct username, each with its own fresh event id
     * (unique per operation and per user, so poolland can deduplicate a
     * re-delivered intent without collapsing distinct sales).
     *
     * Volume/duration come from the loaded template object. A
     * `read_simple` template's null limit/duration means "unknown", not
     * "unlimited", but the contract has no third spelling, so null is
     * sent after the recorder's best-effort full-template fetch failed.
     * Expiry is [completedAtEpochMs] + the template duration only when
     * the template starts active; an on-hold template's clock starts at
     * first connection, so its expiry stays null while duration remains.
     * A null template status is the panel's unset spelling and applies
     * as active.
     */
    fun events(
        kind: PoollandSaleKind,
        usernames: List<String>,
        template: UserTemplateItem,
        completedAtEpochMs: Long,
        overrides: PoollandEventOverrides = PoollandEventOverrides(),
        idFactory: () -> String = { UUID.randomUUID().toString() }
    ): List<PoollandSaleEvent> {
        val names = usernames.filter { it.isNotBlank() }.distinct()
        if (names.isEmpty()) return emptyList()

        val volumeGb = when {
            overrides.overrideVolume -> bytesToGb(overrides.volumeBytes)
            !template.detailsKnown -> null
            else -> bytesToGb(template.dataLimit)
        }
        val durationSeconds = template.expireDuration?.takeIf { it > 0L }
        val durationDays = when {
            overrides.overrideDuration -> overrides.durationDays?.takeIf { it > 0 }
            !template.detailsKnown || durationSeconds == null -> null
            // Ceil, like the local period record: a 36-hour template is
            // a 2-day plan, never a 1-day (or 0-day) one. The exact
            // expiry below keeps the true duration regardless.
            else -> ((durationSeconds + SECONDS_PER_DAY - 1L) / SECONDS_PER_DAY).toInt()
        }
        val expiryEpochMs = when {
            overrides.overrideExpiry -> overrides.expiryEpochMs
            !template.detailsKnown || durationSeconds == null -> null
            template.status == TemplateOptions.STATUS_ON_HOLD -> null
            else -> completedAtEpochMs + durationSeconds * 1_000L
        }

        return names.map { username ->
            PoollandSaleEvent(
                eventId = idFactory(),
                kind = kind,
                username = username,
                templateId = template.id.takeIf { it > 0 },
                templateName = template.name,
                volumeGb = volumeGb,
                durationDays = durationDays,
                expiryEpochMs = expiryEpochMs
            )
        }
    }

    /** Exact GiB value; null/zero/negative bytes mean unlimited/unknown. */
    fun bytesToGb(bytes: Long?): Double? =
        bytes?.takeIf { it > 0L }?.let { it.toDouble() / BYTES_PER_GB.toDouble() }

    /** The JSON array exactly as it rides inside the base64url payload. */
    fun json(events: List<PoollandSaleEvent>): String = buildString {
        append('[')
        events.forEachIndexed { index, event ->
            if (index > 0) append(',')
            append('{')
            append("\"event_id\":").append(jsonString(event.eventId))
            append(",\"kind\":").append(jsonString(event.kind.wireName))
            append(",\"username\":").append(jsonString(event.username))
            append(",\"template_id\":").append(event.templateId?.toString() ?: "null")
            append(",\"template_name\":").append(jsonString(event.templateName))
            append(",\"volume_gb\":").append(event.volumeGb?.let(::jsonNumber) ?: "null")
            append(",\"duration_days\":").append(event.durationDays?.toString() ?: "null")
            append(",\"expiry_epoch_ms\":").append(event.expiryEpochMs?.toString() ?: "null")
            append('}')
        }
        append(']')
    }

    /** Base64url without padding, over the UTF-8 JSON bytes. */
    fun encodeEvents(events: List<PoollandSaleEvent>): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(json(events).toByteArray(Charsets.UTF_8))

    fun uri(events: List<PoollandSaleEvent>): String =
        "poolland://record-sales?v=1&events=${encodeEvents(events)}"

    private fun jsonNumber(value: Double): String {
        // Bytes are finite, so this is always a finite double; keep the
        // plain spelling (50.0, 1.5) instead of any locale formatting.
        check(value.isFinite()) { "volume_gb must be finite" }
        return value.toString()
    }

    private fun jsonString(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }
}
