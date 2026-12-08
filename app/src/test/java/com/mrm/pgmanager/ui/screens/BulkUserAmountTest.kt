package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BulkUserAmountTest {
    @Test fun `signed whole days and localized digits are supported`() {
        assertEquals(30.0, parseBulkUserAmount("۳۰", "days"))
        assertEquals(-7.0, parseBulkUserAmount("-٧", "days"))
        assertEquals(Int.MAX_VALUE.toDouble(), parseBulkUserAmount("2147483647", "days"))
    }

    @Test fun `invalid days do not become saturated integers`() {
        for (text in listOf("", "-", "0", "-0", "1.5", "2147483648", "-2147483648", "9".repeat(400))) {
            assertNull(text, parseBulkUserAmount(text, "days"))
        }
    }

    @Test fun `fractional data supports addition subtraction and one byte`() {
        assertEquals(1.5, parseBulkUserAmount("1.5", "data"))
        assertEquals(-0.5, parseBulkUserAmount("-.5", "data"))
        val oneByte = 1.0 / 1_073_741_824.0
        assertEquals(oneByte, parseBulkUserAmount("0.000000000931322574615478515625", "data"))
    }

    @Test fun `zero malformed nonfinite and unrepresentable data are rejected`() {
        for (text in listOf("", "-", ".", "0", "-0.0", "1.2.3", "NaN", "Infinity", "1e4", "0.0000000001", "8589934592", "-8589934592", "9".repeat(400))) {
            assertNull(text, parseBulkUserAmount(text, "data"))
        }
        assertNull(parseBulkUserAmount("1", "unknown"))
    }

    @Test fun `ordinary preview matches the byte delta and unlimited stays unlimited`() {
        assertEquals(3_221_225_472L, previewBulkDataLimit(2_147_483_648L, 1.0))
        assertEquals(1_073_741_824L, previewBulkDataLimit(2_147_483_648L, -1.0))
        assertEquals(0L, previewBulkDataLimit(0L, 1.0))
    }

    @Test fun `overflow and nonpositive predictions do not fabricate a new limit`() {
        assertEquals(Long.MAX_VALUE, previewBulkDataLimit(Long.MAX_VALUE, 1.0))
        assertEquals(100L, previewBulkDataLimit(100L, -1.0))
    }
}
