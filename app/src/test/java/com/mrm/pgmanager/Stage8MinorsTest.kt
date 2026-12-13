package com.mrm.pgmanager

import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.isValidNodeAddress
import com.mrm.pgmanager.data.model.PanelKeyValue
import com.mrm.pgmanager.data.model.PanelNotificationEnableSection
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.data.model.UserEditorFields
import com.mrm.pgmanager.ui.screens.parseBulkUserAmount
import com.mrm.pgmanager.ui.screens.trafficTrendPercent
import com.mrm.pgmanager.utils.JalaliCalendar
import com.mrm.pgmanager.utils.normalizeDecimalInput
import com.mrm.pgmanager.utils.roundedPercent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage 8 minors: percents, trends, inputs, validation, raw types. */
class Stage8MinorsTest {

    @Test fun `percents round instead of truncating`() {
        assertEquals(67, roundedPercent(2, 3))
        assertEquals(33, roundedPercent(1, 3))
        assertEquals(100, roundedPercent(999, 1000))
        assertEquals(0, roundedPercent(5, 0))
    }

    @Test fun `trend ignores both partial edge buckets with equal halves`() {
        fun pts(vararg v: Long) = v.mapIndexed { i, x ->
            TrafficPoint("2026-10-${(10 + i).toString().padStart(2, '0')}T00:00:00Z", x)
        }
        // Edge buckets 1 and 1 are partial; core [100,100,200,200] -> +100%.
        assertEquals(100, trafficTrendPercent(pts(1, 100, 100, 200, 200, 1)))
        // Flat core stays flat whatever the edges hold.
        assertEquals(0, trafficTrendPercent(pts(999, 100, 100, 100, 100, 1)))
    }

    @Test fun `comma and Persian decimal separators parse as decimals`() {
        assertEquals("1.5", normalizeDecimalInput("1,5"))
        assertEquals("1.5", normalizeDecimalInput("۱٫۵"))
        assertEquals(1.5, parseBulkUserAmount("1,5", "data")!!, 0.0)
        assertEquals(null, parseBulkUserAmount("1,5,5", "data"))
    }

    @Test fun `auto-delete days keep panel negative meaning within a cap`() {
        assertTrue(UserEditorFields.validAutoDeleteDays(""))
        assertTrue(UserEditorFields.validAutoDeleteDays(" -1 "))
        assertTrue(UserEditorFields.validAutoDeleteDays("30"))
        assertFalse(UserEditorFields.validAutoDeleteDays("99999999"))
        assertFalse(UserEditorFields.validAutoDeleteDays("-99999999"))
        assertFalse(UserEditorFields.validAutoDeleteDays("abc"))
    }

    @Test fun `search wildcards are escaped literally`() {
        assertEquals("a\\%b\\_c\\\\d", PanelApi.escapeSearchWildcards("a%b_c\\d"))
        assertEquals("plain", PanelApi.escapeSearchWildcards("plain"))
    }

    @Test fun `node address accepts hosts and IPs, rejects URLs and ports`() {
        assertTrue(isValidNodeAddress("node1.example.com"))
        assertTrue(isValidNodeAddress("192.168.1.10"))
        assertTrue(isValidNodeAddress("2001:db8::1"))
        assertFalse(isValidNodeAddress("https://node1.example.com"))
        assertFalse(isValidNodeAddress("node1.example.com:62050"))
        assertFalse(isValidNodeAddress("999.1.1.1"))
        assertFalse(isValidNodeAddress("bad host"))
        assertFalse(isValidNodeAddress("user@host"))
    }

    @Test fun `jalali month weekday offset is Saturday-first`() {
        // 1405-01-01 == 2026-03-21, a Saturday -> column 0.
        assertEquals(0, JalaliCalendar.firstDayWeekdayOffset(1405, 1))
        // 1404-01-01 == 2025-03-21, a Friday -> column 6.
        assertEquals(6, JalaliCalendar.firstDayWeekdayOffset(1404, 1))
    }

    @Test fun `non-string header values keep their JSON type`() {
        val number = PanelKeyValue("X-Num", "42", rawJson = "42")
        assertEquals(42, number.jsonValue())
        val flag = PanelKeyValue("X-Flag", "true", rawJson = "true")
        assertEquals(true, flag.jsonValue())
        val edited = number.copy(value = "43", rawJson = null)
        assertEquals("43", edited.jsonValue())
    }

    @Test fun `unknown notification entities and events stay toggleable`() {
        val raw = JSONObject(
            """{"user":{"create":false,"brand_new_event":false},
                "future_entity":{"ping":false}}"""
        )
        val section = PanelNotificationEnableSection.from(raw)
        assertFalse(section.isEnabled("user", "brand_new_event"))
        assertFalse(section.isEnabled("future_entity", "ping"))
        val toggled = section.withEvent("future_entity", "ping", true)
        assertTrue(toggled.isEnabled("future_entity", "ping"))
        val written = toggled.toJson()
        assertTrue(written.getJSONObject("future_entity").getBoolean("ping"))
        assertFalse(written.getJSONObject("user").getBoolean("brand_new_event"))
    }
}
