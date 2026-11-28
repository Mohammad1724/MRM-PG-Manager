package com.mrm.pgmanager.data.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Stage-7: subscription response headers, client rules and applications. */
class PanelSubscriptionStage7Test {

    private fun section(): PanelSubscriptionSection {
        val raw = JSONObject(
            """
            {"url_prefix":"sub","update_interval":6,"support_url":"https://t.me/help",
             "profile_title":"Sub","response_headers":{"X-A":"1","X-B":"2"},
             "rules":[{"pattern":"^Happ","target":"xray","response_headers":{"X-R":"9"}}],
             "applications":[{"name":"Happ","platform":"android","icon_url":"","import_url":"happ://{url}",
               "recommended":true,"show_when_hwid_enabled":false,
               "description":{"en":"d"},"download_links":[{"name":"Store","url":"https://x","language":"en"}]}],
             "manual_sub_request":{"links":true}}
            """.trimIndent()
        )
        return PanelSubscriptionSection.from(raw)
    }

    @Test fun `headers rules and applications parse and round trip`() {
        val section = section()
        assertEquals(2, section.responseHeaders.size)
        assertEquals(1, section.rulesCount)
        assertEquals("xray", section.rules[0].target)
        assertEquals(1, section.applicationsCount)
        assertEquals(1, section.applications[0].downloadLinksCount)

        val body = section.toJson()
        assertEquals("2", body.getJSONObject("response_headers").getString("X-B"))
        val rule = body.getJSONArray("rules").getJSONObject(0)
        assertEquals("^Happ", rule.getString("pattern"))
        assertEquals("9", rule.getJSONObject("response_headers").getString("X-R"))
        val app = body.getJSONArray("applications").getJSONObject(0)
        // Untouched nested content survives an edit round trip.
        assertEquals("d", app.getJSONObject("description").getString("en"))
        assertEquals(1, app.getJSONArray("download_links").length())
        assertNull(section.validate())
    }

    @Test fun `edits write through and validation mirrors the panel`() {
        val section = section()
        val edited = section.copy(
            responseHeaders = listOf(PanelKeyValue("X-New", "v")),
            rules = listOf(PanelSubRule(pattern = ".*", target = "block")),
            applications = section.applications.map { it.copy(name = "Happ2", recommended = false) }
        )
        val body = edited.toJson()
        assertEquals("v", body.getJSONObject("response_headers").getString("X-New"))
        assertEquals("block", body.getJSONArray("rules").getJSONObject(0).getString("target"))
        val app = body.getJSONArray("applications").getJSONObject(0)
        assertEquals("Happ2", app.getString("name"))
        assertEquals(false, app.getBoolean("recommended"))
        // Download links survive even when scalar fields change.
        assertEquals(1, app.getJSONArray("download_links").length())

        assertEquals(
            PanelSettingsErrors.SUB_RULE_PATTERN,
            section.copy(rules = listOf(PanelSubRule(pattern = " "))).validate()
        )
        assertEquals(
            PanelSettingsErrors.SUB_APP_IMPORT_URL,
            section.copy(
                applications = section.applications.map { it.copy(importUrl = "happ://add") }
            ).validate()
        )
        assertEquals(
            PanelSettingsErrors.SUB_APP_NAME,
            section.copy(applications = listOf(PanelApplicationEntry(name = ""))).validate()
        )
    }
}
