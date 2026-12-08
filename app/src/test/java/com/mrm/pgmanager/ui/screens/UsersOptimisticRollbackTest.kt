package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.PanelUser
import org.junit.Assert.assertEquals
import org.junit.Test

class UsersOptimisticRollbackTest {
    private val original = PanelUser(7L, "alpha", "active", 50L, 100L, null, null)
    private val pending = original.copy(status = "disabled")
    private val before = mapOf(original.id to original)
    private val preview = mapOf(pending.id to pending)

    @Test fun `failure restores unchanged optimistic preview`() {
        assertEquals(listOf(original), rollbackUserRows(listOf(pending), before, preview))
    }

    @Test fun `filtering away the target never resurrects it on failure`() {
        assertEquals(emptyList<PanelUser>(), rollbackUserRows(emptyList(), before, preview))
    }

    @Test fun `another scope retains its membership and order`() {
        val other = original.copy(id = 8L, username = "beta")
        assertEquals(listOf(other), rollbackUserRows(listOf(other), before, preview))
    }

    @Test fun `new server response is never replaced by old snapshot`() {
        val fresh = pending.copy(usedTraffic = 75L, note = "fresh")
        assertEquals(listOf(fresh), rollbackUserRows(listOf(fresh), before, preview))
    }

    @Test fun `overlapping action changes survive earlier failure`() {
        val later = pending.copy(dataLimit = 200L)
        assertEquals(listOf(later), rollbackUserRows(listOf(later), before, preview))
    }

    @Test fun `rollback keeps unrelated rows and their order`() {
        val other = original.copy(id = 8L)
        assertEquals(listOf(other, original), rollbackUserRows(listOf(other, pending), before, preview))
    }

    @Test fun `missing original snapshot does not remove a row`() {
        assertEquals(listOf(pending), rollbackUserRows(listOf(pending), emptyMap(), preview))
    }
}
