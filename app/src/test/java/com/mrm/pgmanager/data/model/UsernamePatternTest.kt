package com.mrm.pgmanager.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernamePatternTest {
    @Test fun `blank prefix falls back to user in names`() {
        assertEquals("user-001", UsernamePattern(prefix = "", sequential = true).sequentialName(0))
        assertTrue(UsernamePattern(prefix = " ", randomDigits = 4).randomName().matches(Regex("user-\\d{4}")))
    }

    @Test fun `next name honours sequential mode`() {
        assertEquals("shop-007", UsernamePattern(prefix = "shop", sequential = true, sequentialStart = 7).nextName())
        assertTrue(UsernamePattern(prefix = "shop", randomDigits = 3).nextName().matches(Regex("shop-\\d{3}")))
    }
}
