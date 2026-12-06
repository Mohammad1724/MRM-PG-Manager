package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.*
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import org.junit.Test

class SettingsSectionUpdateTest {
    private fun settings(general: PanelGeneralSection = PanelGeneralSection()) = PanelSettings(
        general, PanelSubscriptionSection(), PanelHwidSection(), PanelNotificationSection()
    )
    @Test fun `saving variables does not replace the general form baseline or other tabs`() {
        val base = settings()
        val vars = listOf(PanelCustomVariable("EXTRA", "new"))
        val fresh = settings(base.general.copy(customVariables = vars, defaultMethod = "remote-method"))
        val next = base.withSavedSection(fresh, "variables")
        assertEquals(base.general.defaultMethod, next.general.defaultMethod)
        assertEquals(vars, next.general.customVariables)
        assertSame(base.subscription, next.subscription)
        assertSame(base.hwid, next.hwid)
    }
    @Test fun `saving general does not discard the variables form draft baseline`() {
        val vars = listOf(PanelCustomVariable("EXTRA", "old"))
        val base = settings(PanelGeneralSection(customVariables = vars))
        val fresh = settings(base.general.copy(defaultMethod = "new-method", customVariables = emptyList()))
        val next = base.withSavedSection(fresh, "general")
        assertEquals("new-method", next.general.defaultMethod)
        assertSame(vars, next.general.customVariables)
        assertSame(base.notifications, next.notifications)
    }
    @Test fun `saving subscription preserves all other section identities`() {
        val base = settings(); val fresh = settings()
        val next = base.withSavedSection(fresh, "subscription")
        assertSame(fresh.subscription, next.subscription)
        assertSame(base.general, next.general)
        assertSame(base.hwid, next.hwid)
        assertSame(base.notifications, next.notifications)
    }
}
