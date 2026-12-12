package com.mrm.pgmanager.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtorInfoSafetyTest {
    private val base = "https://panel.example"
    private val debt = DebtorInfo("alice", base, 100, markedAt = 0L, userId = 10L)

    @Test fun `identity requires the exact panel username and positive user id`() {
        assertTrue(debt.matchesUser(base, 10L, "alice"))
        assertFalse(debt.matchesUser("https://other.example", 10L, "alice"))
        assertFalse(debt.matchesUser(base, 10L, "bob"))
        assertFalse(debt.matchesUser(base, 20L, "alice"))
    }

    @Test fun `recreated username does not inherit old debt in the display or automation`() {
        assertFalse(debt.canDisplayFor(base, 20L, "alice"))
        assertFalse(debt.matchesUser(base, 20L, "alice"))
        assertFalse(debt.copy(autoDisabled = true, autoDisabledByApp = true).canAutoEnable(base, 20L, "alice"))
    }

    @Test fun `legacy debt without an id remains visible but cannot authorize automatic writes`() {
        val legacy = debt.copy(userId = 0L, autoDisabled = true)
        assertTrue(legacy.canDisplayFor(base, 10L, "alice"))
        assertFalse(legacy.matchesUser(base, 10L, "alice"))
        assertFalse(legacy.canAutoEnable(base, 10L, "alice"))
        assertFalse(legacy.copy(autoDisabledByApp = true).canAutoEnable(base, 0L, "alice"))
    }

    @Test fun `historical auto disabled flag alone is not proof that this app disabled the user`() {
        assertFalse(debt.copy(autoDisabled = true).canAutoEnable(base, 10L, "alice"))
    }

    @Test fun `new ownership proof only enables the exact matching user`() {
        val verified = debt.copy(autoDisabled = true, autoDisabledByApp = true)
        assertTrue(verified.canAutoEnable(base, 10L, "alice"))
        assertFalse(verified.canAutoEnable(base, 11L, "alice"))
        assertFalse(verified.canAutoEnable(base, 10L, "bob"))
        assertFalse(verified.canAutoEnable("https://other.example", 10L, "alice"))
    }

    @Test fun `proof without an automatic disabled flag cannot enable a user`() {
        assertFalse(debt.copy(autoDisabledByApp = true).canAutoEnable(base, 10L, "alice"))
    }

    @Test fun `debtor counts only for the admin who marked it`() {
        val mine = debt.copy(ownerAdmin = "admin-a")
        assertTrue(mine.belongsToAdmin(base, "admin-a"))
        assertFalse(mine.belongsToAdmin(base, "admin-b"))
        assertFalse(mine.belongsToAdmin("https://other.example", "admin-a"))
        // رکورد قدیمی بدون مالک برای مدیر فعلی شمرده می‌شود تا گم نشود.
        assertTrue(debt.belongsToAdmin(base, "admin-b"))
    }

    @Test fun `invalid ids are never treated as a verified or legacy binding`() {
        assertFalse(debt.copy(userId = -1L).matchesUser(base, -1L, "alice"))
        assertFalse(debt.copy(userId = -1L).canDisplayFor(base, 10L, "alice"))
    }
}
