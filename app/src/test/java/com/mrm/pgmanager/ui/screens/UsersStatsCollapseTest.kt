package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsersStatsCollapseTest {

    @Test fun `collapse progress drives height and alpha together`() {
        assertEquals(0f, usersStatsCollapseProgress(0f, 200f), 0.001f)
        assertEquals(0.5f, usersStatsCollapseProgress(100f, 200f), 0.001f)
        assertEquals(1f, usersStatsCollapseProgress(200f, 200f), 0.001f)
        // Overscroll clamps; unknown height never collapses.
        assertEquals(1f, usersStatsCollapseProgress(400f, 200f), 0.001f)
        assertEquals(0f, usersStatsCollapseProgress(100f, 0f), 0.001f)
    }

    @Test fun `header resets only for a fresh list at its top`() {
        // Language recreate / view-mode switch: list at top, no gesture.
        assertTrue(shouldResetUsersHeader(listAtTop = true, scrollInProgress = false))
        // Mid-gesture collapse consumes pre-scroll at the top by design.
        assertFalse(shouldResetUsersHeader(listAtTop = true, scrollInProgress = true))
        // Scrolled list keeps its collapsed header.
        assertFalse(shouldResetUsersHeader(listAtTop = false, scrollInProgress = false))
        assertFalse(shouldResetUsersHeader(listAtTop = false, scrollInProgress = true))
    }
}
