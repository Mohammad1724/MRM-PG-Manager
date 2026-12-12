package com.mrm.pgmanager.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemplateFormFieldsTest {

    @Test fun `data limit round-trips exactly including small values`() {
        for (bytes in listOf(1L, 1024L, 5L * 1024 * 1024, 1_500_000L,
            1_073_741_824L, 100L * 1_073_741_824L, 123_456_789_012L, 0L)) {
            val text = TemplateFormFields.formatDataGb(bytes)
            assertEquals("bytes=$bytes text=$text", bytes, TemplateFormFields.parseDataGb(text).value)
            assertNull(TemplateFormFields.parseDataGb(text).error)
        }
        // The reported defect: ~5 MB used to display/save as 0.
        assertEquals("0.0048828125", TemplateFormFields.formatDataGb(5L * 1024 * 1024))
    }

    @Test fun `duration round-trips exactly including sub-day values`() {
        for (seconds in listOf(1L, 90L, 3600L, 36L * 3600L, 86_400L,
            30L * 86_400L, 123_456L, UserTemplateItem.MAX_EXPIRE_SECONDS)) {
            val text = TemplateFormFields.formatDays(seconds)
            assertEquals("seconds=$seconds text=$text", seconds, TemplateFormFields.parseDays(text).value)
        }
        // The reported defect: 36 hours used to become 1 day.
        assertEquals("1.5", TemplateFormFields.formatDays(36L * 3600L))
    }

    @Test fun `invalid numbers are errors never unlimited`() {
        for (bad in listOf("1..2", ".", "1.", "-5", "1,5", "abc", "1e3", "+5", "۵..۲")) {
            assertEquals(bad, TemplateFormFields.ERR_INVALID_NUMBER,
                TemplateFormFields.parseDataGb(bad).error)
            assertEquals(bad, TemplateFormFields.ERR_INVALID_NUMBER,
                TemplateFormFields.parseDays(bad).error)
        }
        assertEquals(TemplateFormFields.ERR_INVALID_NUMBER, TemplateFormFields.parseHwid("1.5").error)
        assertEquals(TemplateFormFields.ERR_INVALID_NUMBER, TemplateFormFields.parseHwid("-1").error)
        assertEquals(TemplateFormFields.ERR_INVALID_NUMBER,
            TemplateFormFields.parseHwid("99999999999999999999").error)
        // Positive but rounds to zero: error, not zero/unlimited.
        assertEquals(TemplateFormFields.ERR_INVALID_NUMBER, TemplateFormFields.parseDataGb("0.0000000001").error)
        assertEquals(TemplateFormFields.ERR_INVALID_NUMBER, TemplateFormFields.parseDays("0.000001").error)
    }

    @Test fun `empty is unlimited and persian digits parse`() {
        assertNull(TemplateFormFields.parseDataGb("  ").value)
        assertNull(TemplateFormFields.parseDataGb("").error)
        assertNull(TemplateFormFields.parseDays("").value)
        assertNull(TemplateFormFields.parseHwid("").value)
        assertEquals(1_610_612_736L, TemplateFormFields.parseDataGb("۱٫۵").value)
        assertEquals(129_600L, TemplateFormFields.parseDays("۱٫۵").value)
        assertEquals(3L, TemplateFormFields.parseHwid("٣").value)
    }

    @Test fun `out of range is a range error not truncation`() {
        assertEquals(TemplateFormFields.ERR_EXPIRE_RANGE,
            TemplateFormFields.parseDays("999999999").error)
        assertEquals(TemplateFormFields.ERR_ON_HOLD_RANGE,
            TemplateFormFields.parseDays("999999999", TemplateFormFields.ERR_ON_HOLD_RANGE).error)
        assertEquals(TemplateFormFields.ERR_DATA_RANGE,
            TemplateFormFields.parseDataGb("99999999999999999999").error)
    }

    @Test fun `duration parts are exact`() {
        assertEquals(
            listOf(1L to TemplateFormFields.DurationUnit.DAY, 12L to TemplateFormFields.DurationUnit.HOUR),
            TemplateFormFields.durationParts(36L * 3600L)
        )
        assertEquals(
            listOf(1L to TemplateFormFields.DurationUnit.MINUTE, 30L to TemplateFormFields.DurationUnit.SECOND),
            TemplateFormFields.durationParts(90L)
        )
        assertEquals(emptyList<Pair<Long, TemplateFormFields.DurationUnit>>(),
            TemplateFormFields.durationParts(0L))
    }
}
