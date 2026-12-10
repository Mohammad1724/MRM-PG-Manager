package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** ورودی نامعتبر باید قابل اصلاح بماند، نه اینکه بی‌صدا به مقدار دیگری تبدیل شود. */
class UsersBulkAmountTest {
    @Test fun `plain and localized digits normalize without changing the amount`() {
        assertEquals("30", UsersUiState.sanitizeBulkAmount("۳۰", "days"))
        assertEquals("125", UsersUiState.sanitizeBulkAmount("١٢٥", "data"))
        assertEquals("-1.5", UsersUiState.sanitizeBulkAmount("-1.5", "data"))
    }

    @Test fun `decimal days are not silently multiplied by ten`() {
        val text = UsersUiState.sanitizeBulkAmount("1.5", "days")
        assertEquals("1.5", text)
        assertNull(parseBulkUserAmount(text, "days"))
    }

    @Test fun `misplaced signs are not silently removed`() {
        for (raw in listOf("1-2", "--5", "1+2")) {
            val text = UsersUiState.sanitizeBulkAmount(raw, "days")
            assertEquals(raw, text)
            assertNull(parseBulkUserAmount(text, "days"))
        }
    }

    @Test fun `pasted units and malformed data stay editable and invalid`() {
        for (raw in listOf("10 gb", "1.2.3", "1e4", "-2.5x")) {
            val text = UsersUiState.sanitizeBulkAmount(raw, "data")
            assertEquals(raw, text)
            assertNull(parseBulkUserAmount(text, "data"))
        }
    }

    @Test fun `empty and intermediate input are retained`() {
        for (raw in listOf("", "-", ".", "-.")) {
            assertEquals(raw, UsersUiState.sanitizeBulkAmount(raw, "data"))
        }
    }
}
