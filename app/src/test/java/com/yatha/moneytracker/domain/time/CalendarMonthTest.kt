package com.yatha.moneytracker.domain.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CalendarMonthTest {

    @Test
    fun ranges_areStartInclusiveEndExclusive_andAdjacent() {
        val january = CalendarMonth(2026, 1)
        val february = CalendarMonth(2026, 2)

        assertEquals(CalendarDate(2026, 1, 1).toEpochDay(), january.startEpochDay)
        assertEquals(CalendarDate(2026, 2, 1).toEpochDay(), january.endEpochDayExclusive)
        assertEquals(january.endEpochDayExclusive, february.startEpochDay)
        assertTrue(january.contains(CalendarDate(2026, 1, 31)))
        assertFalse(january.contains(CalendarDate(2026, 2, 1)))
    }

    @Test
    fun leapYears_andCenturyRules_haveTheCorrectLength() {
        assertEquals(29, CalendarMonth(2028, 2).daysInMonth)
        assertEquals(28, CalendarMonth(2100, 2).daysInMonth)
        assertEquals(29, CalendarMonth(2000, 2).daysInMonth)
    }

    @Test
    fun navigation_crossesYearBoundaries() {
        assertEquals(CalendarMonth(2025, 12), CalendarMonth(2026, 1).previousOrNull())
        assertEquals(CalendarMonth(2027, 1), CalendarMonth(2026, 12).nextOrNull())
        assertNull(CalendarMonth(CalendarDate.MIN_YEAR, 1).previousOrNull())
        assertNull(CalendarMonth(CalendarDate.MAX_YEAR, 12).nextOrNull())
    }

    @Test
    fun ordering_isChronological() {
        assertTrue(CalendarMonth(2025, 12) < CalendarMonth(2026, 1))
        assertTrue(CalendarMonth(2026, 1) < CalendarMonth(2026, 2))
    }

    @Test
    fun formatter_usesTheRequestedLocale_andNoTimeZone() {
        assertEquals("February 2028", CalendarMonthFormatter.format(CalendarMonth(2028, 2), Locale.US))
        assertEquals("février 2028", CalendarMonthFormatter.format(CalendarMonth(2028, 2), Locale.FRANCE))
    }
}
