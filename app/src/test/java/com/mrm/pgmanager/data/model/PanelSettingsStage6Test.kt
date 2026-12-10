package com.mrm.pgmanager.data.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage-6 sections: notification event filters, telegram bot, system webhook. */
class PanelSettingsStage6Test {

    @Test fun `notification enable defaults to true and round trips edits`() {
        val raw = JSONObject(
            """{"admin":{"create":false,"usage_limit_warning_percentages":[80,95]},"user":{"status_change":false},"future_entity":{"x":true}}"""
        )
        val section = PanelNotificationEnableSection.from(raw)
        assertFalse(section.isEnabled("admin", "create"))
        assertTrue(section.isEnabled("admin", "login"))
        assertFalse(section.isEnabled("user", "status_change"))
        assertTrue(section.isEnabled("node", "connect"))
        assertEquals(listOf(80, 95), section.adminWarningPercentages)

        val edited = section.withEvent("node", "connect", false).toJson()
        assertFalse(edited.getJSONObject("node").getBoolean("connect"))
        assertTrue(edited.getJSONObject("node").getBoolean("create"))
        // Unknown entities survive untouched.
        assertTrue(edited.getJSONObject("future_entity").getBoolean("x"))
        assertEquals(95, edited.getJSONObject("admin").getJSONArray("usage_limit_warning_percentages").getInt(1))
    }

    @Test fun `telegram bot keeps the stored token and secret out of the form`() {
        val raw = JSONObject(
            """{"enable":true,"token":"123456:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA","webhook_url":"https://example.com/hook","webhook_secret":"s3cret","method":"webhook","mini_app_login":false,"for_admins_only":false}"""
        )
        val section = PanelTelegramBotSection.from(raw)!!
        assertTrue(section.tokenStored)
        assertTrue(section.secretStored)
        assertEquals("", section.token)
        assertEquals("", section.webhookSecret)
        // An untouched save writes the section back without the secrets changing.
        val body = section.toJson()
        assertEquals("123456:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", body.getString("token"))
        assertEquals("s3cret", body.getString("webhook_secret"))
        assertNull(section.validate())
        // Clearing the token while enabled is a validation error, like the panel.
        val cleared = section.copy(tokenCleared = true)
        assertEquals(PanelSettingsErrors.TELEGRAM_BOT_NEEDS_TOKEN, cleared.validate())
        assertTrue(cleared.toJson().isNull("token"))
        // Long polling needs only the token.
        val polling = section.copy(method = PanelTelegramBotSection.METHOD_LONG_POLLING, webhookUrl = "", secretCleared = true)
        assertNull(polling.validate())
    }

    @Test fun `webhook entries keep stored secrets by identity and validate enable`() {
        val raw = JSONObject(
            """{"enable":false,"webhooks":[{"url":"https://a.example/hook","secret":"aaa"},{"url":"https://b.example/hook","secret":"bbb"}],"days_left":[1,7],"usage_percent":[90],"timeout":5,"recurrent":30}"""
        )
        val section = PanelWebhookSection.from(raw)!!
        assertEquals(2, section.entries.size)
        assertTrue(section.entries.all { it.secretStored })
        assertEquals("", section.entries[0].secret)

        val body = section.toJson()
        val hooks = body.getJSONArray("webhooks")
        assertEquals("aaa", hooks.getJSONObject(0).getString("secret"))
        assertEquals("bbb", hooks.getJSONObject(1).getString("secret"))

        val replaced = section.copy(
            entries = listOf(section.entries[0].copy(secret = "new-secret"), section.entries[1])
        ).toJson().getJSONArray("webhooks")
        assertEquals("new-secret", replaced.getJSONObject(0).getString("secret"))
        assertEquals("bbb", replaced.getJSONObject(1).getString("secret"))

        // Deleting the first entry must not shift its secret onto the next.
        val afterDelete = section.copy(entries = listOf(section.entries[1]))
            .toJson().getJSONArray("webhooks")
        assertEquals(1, afterDelete.length())
        assertEquals("https://b.example/hook", afterDelete.getJSONObject(0).getString("url"))
        assertEquals("bbb", afterDelete.getJSONObject(0).getString("secret"))

        // Editing a URL keeps that entry's own stored secret.
        val afterUrlEdit = section.copy(
            entries = listOf(section.entries[0].copy(url = "https://a2.example/hook"))
        ).toJson().getJSONArray("webhooks")
        assertEquals("aaa", afterUrlEdit.getJSONObject(0).getString("secret"))

        assertEquals(
            PanelSettingsErrors.WEBHOOK_NEEDS_ENTRY,
            section.copy(enable = true, entries = emptyList()).validate()
        )
        assertNull(section.copy(enable = true).validate())
        assertEquals(PanelSettingsErrors.WEBHOOK_TIMING, section.copy(timeoutSeconds = 0).validate())
    }

    @Test fun `panel settings parses the three new sections`() {
        val raw = JSONObject(
            """{"general":{},"subscription":{},"hwid":{},"notification_settings":{},
               "notification_enable":{"core":{"delete":false}},
               "telegram":{"enable":false},"webhook":{"enable":true,"webhooks":[]}}"""
        )
        val settings = PanelSettings.from(raw)
        assertFalse(settings.notificationEnable.isEnabled("core", "delete"))
        assertTrue(settings.notificationEnable.isEnabled("core", "create"))
        assertTrue(settings.telegramBot != null)
        assertTrue(settings.webhook?.enable == true)
    }
}
