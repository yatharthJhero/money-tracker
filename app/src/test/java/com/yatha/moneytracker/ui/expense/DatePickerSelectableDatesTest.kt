package com.yatha.moneytracker.ui.expense

import androidx.compose.material3.ExperimentalMaterial3Api
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.testing.withDefaultTimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** The date picker's "not after today" rule ([NotAfter]) works on UTC dates only. */
@OptIn(ExperimentalMaterial3Api::class)
class DatePickerSelectableDatesTest {

    private val latest = CalendarDate(2026, 11, 28)
    private val rule = NotAfter(latest)
    private val dayMillis = CalendarDate.MILLIS_PER_DAY

    private fun checkRule() {
        val start = latest.toUtcMidnightMillis()
        assertTrue(rule.isSelectableDate(start))
        assertTrue(rule.isSelectableDate(start + dayMillis - 1))
        assertFalse(rule.isSelectableDate(start + dayMillis))
        assertTrue(rule.isSelectableDate(start - dayMillis))
        assertTrue(rule.isSelectableDate(CalendarDate(1900, 1, 1).toUtcMidnightMillis()))
        assertTrue(rule.isSelectableYear(2026))
        assertFalse(rule.isSelectableYear(2027))
    }

    @Test
    fun allowsTheLatestDateAndEarlier() = checkRule()

    @Test
    fun theDeviceTimeZone_doesNotMoveTheBoundary() {
        listOf("Pacific/Kiritimati", "Etc/GMT+12", "America/Los_Angeles", "Asia/Kolkata", "Pacific/Chatham").forEach {
            withDefaultTimeZone(TimeZone.getTimeZone(it)) { checkRule() }
        }
    }

    @Test
    fun latestAllowedDate_isToday_orALaterExistingDate() {
        val today = CalendarDate(2026, 11, 28)
        assertEquals(today, latestAllowedDate(today, existingDate = null))
        assertEquals(today, latestAllowedDate(today, existingDate = CalendarDate(2026, 11, 20)))
        assertEquals(today, latestAllowedDate(today, existingDate = today))
        assertEquals(CalendarDate(2026, 11, 29), latestAllowedDate(today, existingDate = CalendarDate(2026, 11, 29)))
        assertEquals(CalendarDate(2027, 1, 1), latestAllowedDate(CalendarDate(2026, 12, 31), CalendarDate(2027, 1, 1)))
    }

    @Test
    fun leapDayAndYearEnd_boundaries() {
        val leap = NotAfter(CalendarDate(2028, 2, 29))
        assertTrue(leap.isSelectableDate(CalendarDate(2028, 2, 29).toUtcMidnightMillis()))
        assertFalse(leap.isSelectableDate(CalendarDate(2028, 3, 1).toUtcMidnightMillis()))

        val yearEnd = NotAfter(CalendarDate(2026, 12, 31))
        assertTrue(yearEnd.isSelectableDate(CalendarDate(2026, 12, 31).toUtcMidnightMillis()))
        assertFalse(yearEnd.isSelectableDate(CalendarDate(2027, 1, 1).toUtcMidnightMillis()))
        assertFalse(yearEnd.isSelectableYear(2027))
    }
}
