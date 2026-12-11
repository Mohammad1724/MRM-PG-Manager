package com.mrm.pgmanager.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MonitoringSettingsResetTest {

    @Test
    fun `reset keeps debtor auto-disable and currency`() {
        val current = MonitoringSettings(
            autoRefreshEnabled = false,
            refreshIntervalSeconds = 600,
            notificationsEnabled = false,
            notifyLimited = false,
            nearLimitPercent = 55,
            offlineCacheEnabled = false,
            debtorAutoDisableEnabled = true,
            debtorAutoDisableAfterHours = 72,
            notifyDebtor = false,
            debtorCurrency = "IRT"
        )

        val reset = current.resetMonitoringAndNotifications()

        // Other tabs' settings survive untouched.
        assertEquals(true, reset.debtorAutoDisableEnabled)
        assertEquals(72, reset.debtorAutoDisableAfterHours)
        assertEquals("IRT", reset.debtorCurrency)
        // Monitoring/notification fields return to defaults.
        val defaults = MonitoringSettings()
        assertEquals(defaults.autoRefreshEnabled, reset.autoRefreshEnabled)
        assertEquals(defaults.refreshIntervalSeconds, reset.refreshIntervalSeconds)
        assertEquals(defaults.notificationsEnabled, reset.notificationsEnabled)
        assertEquals(defaults.notifyLimited, reset.notifyLimited)
        assertEquals(defaults.nearLimitPercent, reset.nearLimitPercent)
        assertEquals(defaults.offlineCacheEnabled, reset.offlineCacheEnabled)
        assertEquals(defaults.notifyDebtor, reset.notifyDebtor)
    }

    @Test
    fun `merge keeps externally muted field and applies changed field`() {
        val base = MonitoringSettings()
        val stored = base.copy(notifyLimited = false) // muted from notification
        val updated = base.copy(refreshIntervalSeconds = 60)
        val merged = stored.mergeChangesFrom(base, updated)
        assertEquals(false, merged.notifyLimited)
        assertEquals(60, merged.refreshIntervalSeconds)
    }

    @Test
    fun `reset of defaults stays defaults`() {
        assertEquals(MonitoringSettings(), MonitoringSettings().resetMonitoringAndNotifications())
    }
}
