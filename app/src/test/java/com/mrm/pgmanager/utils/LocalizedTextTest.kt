package com.mrm.pgmanager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizedTextTest {

    @Test fun `byte values are direction isolated for Persian sentences`() {
        val isolated = formatBytesIsolated(7_750_000_000L)
        assertTrue(isolated.startsWith("\u2066"))
        assertTrue(isolated.endsWith("\u2069"))
        assertTrue(isolated.contains("GB"))
        // Latin digits stay inside the technical unit.
        assertTrue(isolated.any { it in '0'..'9' })
    }

    @Test fun `counts and percent use Persian digits only in Persian`() {
        assertEquals("۵۹", localizedCount(59, isFa = true))
        assertEquals("59", localizedCount(59, isFa = false))
        assertEquals("۹۱٫۵٪", localizedPercent("91.5", isFa = true))
        assertEquals("91.5%", localizedPercent("91.5", isFa = false))
        assertEquals("۱۳٪", localizedPercent("13", isFa = true))
    }
}
