package com.mrm.pgmanager.utils

import com.mrm.pgmanager.data.model.UserTemplateItem
import java.util.Base64
import java.util.UUID
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The poolland wire contract and the decisions guarding it: a sale is
 * recorded only after a fully successful template operation, bulk is one
 * payload with every user, and unknown data stays null instead of being
 * dressed up as unlimited/zero.
 */
class PoollandSalesPayloadTest {

    private val now = 1_700_000_000_000L

    private fun template(
        id: Int = 7,
        name: String = "Gold 50",
        dataLimit: Long? = 50L * PoollandSalesPayload.BYTES_PER_GB,
        expireDuration: Long? = 30L * 86_400L,
        status: String? = "active",
        prefix: String? = null,
        suffix: String? = null,
        detailsKnown: Boolean = true
    ) = UserTemplateItem(
        id = id,
        name = name,
        dataLimit = dataLimit,
        expireDuration = expireDuration,
        usernamePrefix = prefix,
        usernameSuffix = suffix,
        status = status,
        detailsKnown = detailsKnown
    )

    private fun decode(uri: String): JSONArray {
        assertTrue(uri.startsWith("poolland://record-sales?v=1&events="))
        val encoded = uri.substringAfter("events=")
        // Base64url without padding: no '+', '/' or '=' may appear, so the
        // value survives as a single query parameter untouched.
        assertFalse(encoded.contains('+'))
        assertFalse(encoded.contains('/'))
        assertFalse(encoded.contains('='))
        return JSONArray(String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8))
    }

    @Test fun `renewal event carries template volume duration and computed expiry`() {
        val events = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"), template(), now
        )
        val event = events.single()
        assertEquals(PoollandSaleKind.RENEWAL, event.kind)
        assertEquals("ali", event.username)
        assertEquals(7, event.templateId)
        assertEquals("Gold 50", event.templateName)
        assertEquals(50.0, event.volumeGb!!, 0.0)
        assertEquals(30, event.durationDays)
        assertEquals(now + 30L * 86_400L * 1_000L, event.expiryEpochMs)
        // A real UUID, as the contract promises.
        UUID.fromString(event.eventId)
    }

    @Test fun `bulk is one payload with a distinct event id per user`() {
        val names = listOf("ali", "reza", "sara")
        val events = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, names, template(), now
        )
        assertEquals(names, events.map { it.username })
        assertEquals(names.size, events.map { it.eventId }.toSet().size)

        val decoded = decode(PoollandSalesPayload.uri(events))
        assertEquals(3, decoded.length())
        for (i in 0 until decoded.length()) {
            val obj = decoded.getJSONObject(i)
            assertEquals("renewal", obj.getString("kind"))
            assertEquals(names[i], obj.getString("username"))
            assertEquals(7, obj.getInt("template_id"))
            assertEquals("Gold 50", obj.getString("template_name"))
            assertEquals(50.0, obj.getDouble("volume_gb"), 0.0)
            assertEquals(30, obj.getInt("duration_days"))
            assertEquals(now + 30L * 86_400L * 1_000L, obj.getLong("expiry_epoch_ms"))
            UUID.fromString(obj.getString("event_id"))
        }
    }

    @Test fun `event ids differ across operations for the same user`() {
        val first = PoollandSalesPayload.events(PoollandSaleKind.RENEWAL, listOf("ali"), template(), now)
        val second = PoollandSalesPayload.events(PoollandSaleKind.RENEWAL, listOf("ali"), template(), now)
        assertTrue(first.single().eventId != second.single().eventId)
    }

    @Test fun `purchase kind and template affixes form the created username`() {
        val tpl = template(prefix = "g-", suffix = "-vip")
        assertEquals("g-ali-vip", PoollandSalesPayload.createdUsername("ali", tpl))
        val events = PoollandSalesPayload.events(
            PoollandSaleKind.PURCHASE,
            listOf(PoollandSalesPayload.createdUsername("ali", tpl)),
            tpl, now
        )
        assertEquals("purchase", decode(PoollandSalesPayload.uri(events))
            .getJSONObject(0).getString("kind"))
        assertEquals("g-ali-vip", events.single().username)
    }

    @Test fun `on-hold template records duration without expiry`() {
        val event = PoollandSalesPayload.events(
            PoollandSaleKind.PURCHASE, listOf("ali"),
            template(status = "on_hold"), now
        ).single()
        assertEquals(30, event.durationDays)
        assertNull(event.expiryEpochMs)
    }

    @Test fun `unset template status applies as active`() {
        val event = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"), template(status = null), now
        ).single()
        assertEquals(now + 30L * 86_400L * 1_000L, event.expiryEpochMs)
    }

    @Test fun `unlimited volume and duration stay null`() {
        val event = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"),
            template(dataLimit = null, expireDuration = null), now
        ).single()
        assertNull(event.volumeGb)
        assertNull(event.durationDays)
        assertNull(event.expiryEpochMs)
        val obj = decode(PoollandSalesPayload.uri(listOf(event))).getJSONObject(0)
        assertTrue(obj.isNull("volume_gb"))
        assertTrue(obj.isNull("duration_days"))
        assertTrue(obj.isNull("expiry_epoch_ms"))
    }

    @Test fun `zero bytes and zero duration are unlimited not zero-sized`() {
        val event = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"),
            template(dataLimit = 0L, expireDuration = 0L), now
        ).single()
        assertNull(event.volumeGb)
        assertNull(event.durationDays)
        assertNull(event.expiryEpochMs)
    }

    @Test fun `fractional volume and sub-day duration keep exact values`() {
        val event = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"),
            template(
                dataLimit = PoollandSalesPayload.BYTES_PER_GB * 3 / 2,
                expireDuration = 36L * 3_600L
            ),
            now
        ).single()
        assertEquals(1.5, event.volumeGb!!, 0.0)
        // 36 hours is a 2-day plan; expiry keeps the exact 36 hours.
        assertEquals(2, event.durationDays)
        assertEquals(now + 36L * 3_600L * 1_000L, event.expiryEpochMs)
    }

    @Test fun `read-simple template sends unknowns as null and no affixes`() {
        val simple = template(
            dataLimit = null, expireDuration = null, status = null,
            prefix = null, suffix = null, detailsKnown = false
        )
        assertEquals("ali", PoollandSalesPayload.createdUsername("ali", simple))
        val event = PoollandSalesPayload.events(
            PoollandSaleKind.PURCHASE, listOf("ali"), simple, now
        ).single()
        assertEquals(7, event.templateId)
        assertEquals("Gold 50", event.templateName)
        assertNull(event.volumeGb)
        assertNull(event.durationDays)
        assertNull(event.expiryEpochMs)
    }

    @Test fun `persian names and json metacharacters survive encoding`() {
        val tpl = template(name = "طلایی \"ویژه\" \\ ۵۰")
        val events = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"), tpl, now
        )
        val obj = decode(PoollandSalesPayload.uri(events)).getJSONObject(0)
        assertEquals("طلایی \"ویژه\" \\ ۵۰", obj.getString("template_name"))
    }

    @Test fun `duplicate and blank usernames collapse to one event each`() {
        val events = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali", "ali", "", "  ", "reza"),
            template(), now
        )
        assertEquals(listOf("ali", "reza"), events.map { it.username })
        assertTrue(
            PoollandSalesPayload.events(
                PoollandSaleKind.RENEWAL, emptyList(), template(), now
            ).isEmpty()
        )
    }

    @Test fun `edit overrides replace template values including explicit nulls`() {
        val overridden = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"), template(), now,
            overrides = PoollandEventOverrides(
                volumeBytes = 10L * PoollandSalesPayload.BYTES_PER_GB,
                overrideVolume = true,
                durationDays = 7,
                overrideDuration = true,
                expiryEpochMs = now + 7L * 86_400L * 1_000L,
                overrideExpiry = true
            )
        ).single()
        assertEquals(10.0, overridden.volumeGb!!, 0.0)
        assertEquals(7, overridden.durationDays)
        assertEquals(now + 7L * 86_400L * 1_000L, overridden.expiryEpochMs)

        val cleared = PoollandSalesPayload.events(
            PoollandSaleKind.RENEWAL, listOf("ali"), template(), now,
            overrides = PoollandEventOverrides(
                overrideVolume = true, overrideDuration = true, overrideExpiry = true
            )
        ).single()
        assertNull(cleared.volumeGb)
        assertNull(cleared.durationDays)
        assertNull(cleared.expiryEpochMs)
    }

    @Test fun `shouldRecord requires setting success and full count`() {
        assertTrue(PoollandSalesPayload.shouldRecord(true, true, 5, 5))
        assertTrue(PoollandSalesPayload.shouldRecord(true, true, null, 5))
        assertTrue(PoollandSalesPayload.shouldRecord(true, true, 6, 5))
        // Setting off, panel failure and count mismatch never record.
        assertFalse(PoollandSalesPayload.shouldRecord(false, true, 5, 5))
        assertFalse(PoollandSalesPayload.shouldRecord(true, false, 5, 5))
        assertFalse(PoollandSalesPayload.shouldRecord(true, true, 3, 5))
        assertFalse(PoollandSalesPayload.shouldRecord(true, true, 0, 1))
        assertFalse(PoollandSalesPayload.shouldRecord(true, true, null, 0))
    }

    @Test fun `bulk create decision covers template random partial and disabled`() {
        fun decision(
            enabled: Boolean = true,
            useTemplate: Boolean = true,
            sequential: Boolean = true,
            created: Int = 10,
            total: Int = 10
        ) = PoollandSalesPayload.bulkCreateDecision(
            enabled, useTemplate, sequential, created, total
        )

        assertEquals(PoollandBulkCreateDecision.RECORD, decision())
        // Manual creation is not a template sale, however complete.
        assertEquals(
            PoollandBulkCreateDecision.SKIP_NOT_TEMPLATE,
            decision(useTemplate = false)
        )
        assertEquals(
            PoollandBulkCreateDecision.SKIP_DISABLED,
            decision(enabled = false)
        )
        assertEquals(
            PoollandBulkCreateDecision.SKIP_NONE_CREATED,
            decision(created = 0)
        )
        // Server-random names are unknown even when all were created.
        assertEquals(
            PoollandBulkCreateDecision.NOTIFY_NAMES_UNKNOWN,
            decision(sequential = false)
        )
        // A partial sequential batch does not say which names succeeded.
        assertEquals(
            PoollandBulkCreateDecision.NOTIFY_PARTIAL,
            decision(created = 7)
        )
    }
}
