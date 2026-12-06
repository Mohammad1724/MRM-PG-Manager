package com.mrm.pgmanager.utils

import com.mrm.pgmanager.data.model.Session
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import org.junit.Test

class UxInputAndNotificationTest {
    @Test fun `invalid nonempty days never means unlimited`() {
        listOf("-1", "1.5", "abc", "999999999999", "24856", "30days").forEach { assertFalse(FormDuration.isValidDays(it)) }
    }
    @Test fun `valid days include explicit unlimited and Persian Arabic digits`() {
        listOf("", "0", "30", "24855", "۳۰", "٣٠").forEach { assertTrue(FormDuration.isValidDays(it)) }
    }
    @Test fun `notification account changes with panel or administrator but not token rotation`() {
        val a = Session("https://panel-a", "secret", "admin")
        assertEquals(notificationAccountKey(a), notificationAccountKey(a.copy(token = "rotated")))
        assertFalse(notificationAccountKey(a) == notificationAccountKey(a.copy(baseUrl = "https://panel-b")))
        assertFalse(notificationAccountKey(a) == notificationAccountKey(a.copy(username = "other")))
        assertFalse(notificationAccountKey(a).contains("secret"))
    }
    @Test fun `notification rejects same name on another account and reused name with another id`() {
        val a = Session("https://a", "token", "admin")
        val link = NotificationTarget("users", "same-name", notificationAccountKey(a), 42)
        assertTrue(link.belongsTo(a)); assertFalse(link.belongsTo(a.copy(baseUrl = "https://b")))
        assertTrue(link.matches(42, "same-name")); assertFalse(link.matches(43, "same-name"))
        assertFalse(link.matches(42, "renamed"))
    }
    @Test fun `legacy notifications cannot resolve by username alone`() {
        val link = NotificationTarget("users", "same-name", null, null)
        assertFalse(link.belongsTo(Session("https://a", "token", "admin")))
        assertFalse(link.matches(42, "same-name"))
    }
    @Test fun `calendar clamps day31 to valid shorter month and respects conversion leap year`() {
        assertEquals(30, 31.coerceIn(1, JalaliCalendar.daysInMonth(1405, 7)))
        for (year in 1390..1420) {
            val lastDay = JalaliCalendar.daysInMonth(year, 12)
            assertTrue(lastDay in 29..30)
            val iso = JalaliCalendar.jalaliToGregorian(year, 12, lastDay)
            val date = java.time.LocalDate.parse(iso)
            assertEquals(JalaliCalendar.Date(year, 12, lastDay), JalaliCalendar.gregorianToJalali(date.year, date.monthValue, date.dayOfMonth))
        }
    }
}
