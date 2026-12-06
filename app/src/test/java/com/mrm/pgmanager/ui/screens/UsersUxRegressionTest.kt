package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.*
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import org.junit.Test

class UsersUxRegressionTest {
    private fun row(id: Long, group: Int, owner: String) = PanelUser(
        id, "user$id", "active", 95, 100, null, null,
        groupIds = listOf(group), ownerAdmin = owner
    )
    @Test fun `stale first page and stale pagination share the same invalidation gate`() {
        val gate = UsersRequestGate()
        val oldPage = gate.next()
        val oldMore = gate.next()
        val newSearch = gate.next()
        assertFalse(gate.accepts(oldPage)); assertFalse(gate.accepts(oldMore))
        assertTrue(gate.accepts(newSearch))
    }
    @Test fun `local near limit intersects group and owner`() {
        val users = listOf(row(1, 7, "alice"), row(2, 8, "alice"), row(3, 7, "bob"))
        val result = UsersUiState.processUsers(users, "", UserFilter.NEAR_LIMIT, UserSort.NAME,
            90, emptyMap(), false, groupFilterId = 7, ownerFilter = "alice")
        assertEquals(listOf(1L), result.map { it.id })
    }
    @Test fun `debtor intersects group and excludes other owners`() {
        val users = listOf(row(1, 7, "alice"), row(2, 8, "alice"), row(3, 7, "bob"))
        val debt = users.associate { it.username to DebtorInfo(it.username, "panel", 5, markedAt = 0, userId = it.id) }
        val result = UsersUiState.processUsers(users, "", UserFilter.DEBTOR, UserSort.NAME,
            90, debt, false, groupFilterId = 7, ownerFilter = "alice")
        assertEquals(listOf(1L), result.map { it.id })
    }
    @Test fun `local query is combined with group instead of widening results`() {
        val users = listOf(row(1, 7, "alice"), row(2, 8, "alice"))
        assertTrue(UsersUiState.processUsers(users, "user2", UserFilter.NEAR_LIMIT, UserSort.NAME,
            90, emptyMap(), false, groupFilterId = 7).isEmpty())
    }
}
