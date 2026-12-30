package com.oqba26.monthlypaymentapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import saman.zamani.persiandate.PersianDate
import java.util.Date

class ShamsiUtilsTest {

    @Test
    fun shamsiDateTimeToEpochMillis_roundTripsCorrectly() {
        val millis = shamsiDateTimeToEpochMillis(
            year = 1405,
            month = 10,
            day = 8,
            hour = 8,
            minute = 43,
            second = 0
        )
        val parsed = PersianDate(Date(millis))
        assertEquals(1405, parsed.shYear)
        assertEquals(10, parsed.shMonth)
        assertEquals(8, parsed.shDay)
        assertEquals(8, parsed.hour)
        assertEquals(43, parsed.minute)
    }

    @Test
    fun shamsiDateTimeToEpochMillis_clampsInvalidDayAndTime() {
        // Esfand 1405 is non-leap (29 days)
        val maxDay = getShamsiMonthLength(1405, 12)
        val millis = shamsiDateTimeToEpochMillis(
            year = 1405,
            month = 12,
            day = 31,
            hour = 25,
            minute = 75
        )
        val parsed = PersianDate(Date(millis))
        assertEquals(1405, parsed.shYear)
        assertEquals(12, parsed.shMonth)
        assertEquals(maxDay, parsed.shDay)
        assertEquals(23, parsed.hour)
        assertEquals(59, parsed.minute)
    }

    @Test
    fun replaceDateTimeInDescription_updatesPersianAndAsciiDates() {
        val newTs = shamsiDateTimeToEpochMillis(1405, 10, 8, 8, 43)
        val persianDesc = "پرداخت برای آذر در تاریخ ۱۴۰۵/۱۰/۰۸، ساعت ۰۹:۰۰ ثبت شد."
        val updatedPersian = replaceDateTimeInDescription(persianDesc, newTs)
        assertTrue(updatedPersian.contains("۱۴۰۵/۱۰/۰۸"))
        assertTrue(updatedPersian.contains("۰۸:۴۳"))
        assertEquals("پرداخت برای آذر در تاریخ ۱۴۰۵/۱۰/۰۸، ساعت ۰۸:۴۳ ثبت شد.", updatedPersian)

        val asciiDesc = "پرداخت برای ماه جاری در تاریخ 1405/10/08, ساعت 09:00 ثبت شد."
        val updatedAscii = replaceDateTimeInDescription(asciiDesc, newTs)
        assertEquals("پرداخت برای ماه جاری در تاریخ ۱۴۰۵/۱۰/۰۸، ساعت ۰۸:۴۳ ثبت شد.", updatedAscii)
    }

    @Test
    fun replaceDateTimeInDescription_leavesCustomDescriptionUntouched() {
        val newTs = shamsiDateTimeToEpochMillis(1405, 10, 8, 8, 43)
        val custom = "پرداخت نقدی با هماهنگی"
        assertEquals(custom, replaceDateTimeInDescription(custom, newTs))
        assertEquals("", replaceDateTimeInDescription("", newTs))
    }
}
