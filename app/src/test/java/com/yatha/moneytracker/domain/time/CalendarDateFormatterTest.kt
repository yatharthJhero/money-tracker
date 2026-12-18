package com.yatha.moneytracker.domain.time

import com.yatha.moneytracker.testing.IST
import com.yatha.moneytracker.testing.schemaV1StoredMillis
import com.yatha.moneytracker.testing.withDefaultTimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class CalendarDateFormatterTest {

    private val us = Locale.US

    private val zones = listOf(
        "Pacific/Kiritimati", "Etc/GMT+12", "Pacific/Chatham", "America/Los_Angeles", "Asia/Kolkata", "UTC",
    ).map { TimeZone.getTimeZone(it) }

    @Test
    fun formatsAMediumDateInTheGivenLocale() {
        assertEquals("Nov 28, 2026", CalendarDateFormatter.format(CalendarDate(2026, 11, 28), us))
    }

    @Test
    fun monthEnds_yearEnds_andLeapDays_areShownAsThemselves() {
        assertEquals("Jan 31, 2026", CalendarDateFormatter.format(CalendarDate(2026, 1, 31), us))
        assertEquals("Feb 28, 2026", CalendarDateFormatter.format(CalendarDate(2026, 2, 28), us))
        assertEquals("Feb 29, 2028", CalendarDateFormatter.format(CalendarDate(2028, 2, 29), us))
        assertEquals("Dec 31, 2026", CalendarDateFormatter.format(CalendarDate(2026, 12, 31), us))
        assertEquals("Jan 1, 2027", CalendarDateFormatter.format(CalendarDate(2027, 1, 1), us))
        assertEquals("Dec 31, 1969", CalendarDateFormatter.format(CalendarDate(1969, 12, 31), us))
        assertEquals("Jan 1, 1900", CalendarDateFormatter.format(CalendarDate(1900, 1, 1), us))
    }

    @Test
    fun theDeviceTimeZone_neverChangesTheShownDate() {
        val dates = listOf(
            CalendarDate(2026, 11, 28), CalendarDate(2026, 12, 31), CalendarDate(2027, 1, 1),
            CalendarDate(2028, 2, 29), CalendarDate(2026, 3, 8), CalendarDate(2026, 11, 1), // US DST change days
        )
        val expected = dates.map { CalendarDateFormatter.format(it, us) }
        zones.forEach { zone ->
            withDefaultTimeZone(zone) {
                assertEquals(zone.id, expected, dates.map { CalendarDateFormatter.format(it, us) })
            }
        }
    }

    @Test
    fun formattingTheOldInstantInTheDeviceZone_wouldHaveShownTheWrongDay() {
        // Why the date is no longer formatted from the stored instant: 28 Nov entered in India,
        // formatted in Los Angeles' zone, read 27 Nov.
        val date = CalendarDate(2026, 11, 28)
        val legacyInstant = schemaV1StoredMillis(date, IST)
        val oldWay = DateFormat.getDateInstance(DateFormat.MEDIUM, us).apply {
            timeZone = TimeZone.getTimeZone("America/Los_Angeles")
        }.format(Date(legacyInstant))

        assertEquals("Nov 27, 2026", oldWay)
        assertNotEquals(oldWay, CalendarDateFormatter.format(date, us))
    }
}
