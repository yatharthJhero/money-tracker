package com.yatha.moneytracker.domain.time

import com.yatha.moneytracker.testing.IST
import com.yatha.moneytracker.testing.UTC
import com.yatha.moneytracker.testing.millisAt
import com.yatha.moneytracker.testing.withDefaultTimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class CalendarDateTest {

    private val dayMillis = CalendarDate.MILLIS_PER_DAY
    private val newYork = TimeZone.getTimeZone("America/New_York")

    /** Zones at the edges of the offset range, with half/quarter hours and daylight saving. */
    private val extremeZones = listOf(
        "Pacific/Kiritimati", "Etc/GMT+12", "Pacific/Chatham", "Pacific/Auckland", "Pacific/Apia",
        "America/Los_Angeles", "America/St_Johns", "Asia/Kolkata", "Asia/Kathmandu", "UTC",
    ).map { TimeZone.getTimeZone(it) }

    // --- Epoch day ---

    @Test
    fun epochDay_knownValues() {
        assertEquals(0L, CalendarDate(1970, 1, 1).toEpochDay())
        assertEquals(-1L, CalendarDate(1969, 12, 31).toEpochDay())
        assertEquals(20_420L, CalendarDate(2025, 11, 28).toEpochDay())
        assertEquals(20_785L, CalendarDate(2026, 11, 28).toEpochDay())
        assertEquals(-25_567L, CalendarDate(1900, 1, 1).toEpochDay())
        assertEquals(-719_162L, CalendarDate(1, 1, 1).toEpochDay())
        assertEquals(2_932_896L, CalendarDate(9999, 12, 31).toEpochDay())
    }

    @Test
    fun epochDay_matchesJavaTime_forEveryDateFromYear1To9999() {
        // java.time is used here only as a reference; the app cannot use it on API 24.
        val first = LocalDate.of(1, 1, 1).toEpochDay()
        val last = LocalDate.of(9999, 12, 31).toEpochDay()
        for (epochDay in first..last) {
            val expected = LocalDate.ofEpochDay(epochDay)
            val date = CalendarDate.ofEpochDay(epochDay)
            if (date.year != expected.year || date.month != expected.monthValue || date.dayOfMonth != expected.dayOfMonth) {
                throw AssertionError("epoch day $epochDay: expected $expected, was $date")
            }
            if (date.toEpochDay() != epochDay) throw AssertionError("$date does not round-trip to $epochDay")
        }
    }

    @Test
    fun consecutiveDates_haveConsecutiveEpochDays_acrossMonthAndYearEnds() {
        listOf(
            CalendarDate(2026, 1, 31) to CalendarDate(2026, 2, 1),
            CalendarDate(2026, 2, 28) to CalendarDate(2026, 3, 1), // not a leap year
            CalendarDate(2028, 2, 28) to CalendarDate(2028, 2, 29), // leap year
            CalendarDate(2028, 2, 29) to CalendarDate(2028, 3, 1),
            CalendarDate(2000, 2, 29) to CalendarDate(2000, 3, 1), // divisible by 400: leap
            CalendarDate(2100, 2, 28) to CalendarDate(2100, 3, 1), // divisible by 100: not leap
            CalendarDate(2026, 4, 30) to CalendarDate(2026, 5, 1),
            CalendarDate(2026, 12, 31) to CalendarDate(2027, 1, 1),
            CalendarDate(1969, 12, 31) to CalendarDate(1970, 1, 1),
        ).forEach { (day, next) ->
            assertEquals("$day -> $next", day.toEpochDay() + 1, next.toEpochDay())
            assertEquals(next, CalendarDate.ofEpochDay(day.toEpochDay() + 1))
        }
    }

    @Test
    fun leapYears_followTheGregorianRules() {
        listOf(2024, 2028, 2000, 1600).forEach { assertTrue("$it", CalendarDate.isLeapYear(it)) }
        listOf(2025, 2026, 1900, 2100).forEach { assertFalse("$it", CalendarDate.isLeapYear(it)) }
        assertEquals(29, CalendarDate.lengthOfMonth(2028, 2))
        assertEquals(28, CalendarDate.lengthOfMonth(2026, 2))
        assertEquals(30, CalendarDate.lengthOfMonth(2026, 11))
        assertEquals(31, CalendarDate.lengthOfMonth(2026, 12))
        assertEquals(366, CalendarDate(2029, 1, 1).toEpochDay() - CalendarDate(2028, 1, 1).toEpochDay())
        assertEquals(365, CalendarDate(2027, 1, 1).toEpochDay() - CalendarDate(2026, 1, 1).toEpochDay())
    }

    @Test
    fun daysThatDoNotExist_areRejected() {
        listOf(
            Triple(2025, 2, 29), Triple(1900, 2, 29), Triple(2100, 2, 29), Triple(2024, 2, 30),
            Triple(2026, 4, 31), Triple(2026, 6, 31), Triple(2026, 9, 31), Triple(2026, 11, 31),
            Triple(2026, 0, 1), Triple(2026, 13, 1), Triple(2026, 1, 0), Triple(2026, 1, 32),
            Triple(0, 1, 1), Triple(10_000, 1, 1),
        ).forEach { (year, month, day) ->
            assertThrows("$year-$month-$day", IllegalArgumentException::class.java) { CalendarDate(year, month, day) }
        }
        CalendarDate(2028, 2, 29) // a real leap day is fine
    }

    @Test
    fun epochDaysOutsideTheSupportedYears_areRejected() {
        val first = CalendarDate(1, 1, 1).toEpochDay()
        val last = CalendarDate(9999, 12, 31).toEpochDay()
        listOf(first - 1, last + 1, Long.MIN_VALUE / 2, Long.MAX_VALUE / 2).forEach {
            assertThrows("$it", IllegalArgumentException::class.java) { CalendarDate.ofEpochDay(it) }
        }
    }

    // --- DatePicker conversions (UTC milliseconds) ---

    @Test
    fun utcMidnightMillis_isTheDatePickerFormat() {
        assertEquals(millisAt(UTC, 2026, 11, 28), CalendarDate(2026, 11, 28).toUtcMidnightMillis())
        assertEquals(millisAt(UTC, 1969, 12, 31), CalendarDate(1969, 12, 31).toUtcMidnightMillis())
        assertEquals(millisAt(UTC, 2026, 11, 28, 12), CalendarDate(2026, 11, 28).toUtcNoonMillis())
    }

    @Test
    fun ofUtcMillis_givesTheSameDate_forEveryTimeWithinTheUtcDay() {
        listOf(CalendarDate(2026, 11, 28), CalendarDate(1969, 12, 31), CalendarDate(1900, 1, 1)).forEach { date ->
            val start = date.toUtcMidnightMillis()
            listOf(start, start + 1, start + dayMillis / 2, start + dayMillis - 1).forEach {
                assertEquals("$date at +${it - start} ms", date, CalendarDate.ofUtcMillis(it))
            }
            assertEquals(CalendarDate.ofEpochDay(date.toEpochDay() + 1), CalendarDate.ofUtcMillis(start + dayMillis))
            assertEquals(CalendarDate.ofEpochDay(date.toEpochDay() - 1), CalendarDate.ofUtcMillis(start - 1))
        }
    }

    @Test
    fun datePickerRoundTrip_isIndependentOfTheDefaultTimeZone() {
        // The picker's range is 1900..2100. Every date must come back unchanged in every zone.
        val first = CalendarDate(1900, 1, 1).toEpochDay()
        val last = CalendarDate(2100, 12, 31).toEpochDay()
        extremeZones.forEach { zone ->
            withDefaultTimeZone(zone) {
                for (epochDay in first..last) {
                    val date = CalendarDate.ofEpochDay(epochDay)
                    val back = CalendarDate.ofUtcMillis(date.toUtcMidnightMillis())
                    if (back != date) throw AssertionError("${zone.id}: $date came back as $back")
                }
            }
        }
    }

    // --- "Today": the local date of an instant ---

    @Test
    fun of_usesTheLocalDate_eitherSideOfLocalMidnight() {
        // 23:59:59 IST on 27 Nov is 18:29:59 UTC; 00:00 IST on 28 Nov is 18:30 UTC.
        assertEquals(CalendarDate(2026, 11, 27), CalendarDate.of(millisAt(UTC, 2026, 11, 27, 18, 29, 59), IST))
        assertEquals(CalendarDate(2026, 11, 28), CalendarDate.of(millisAt(UTC, 2026, 11, 27, 18, 30, 0), IST))
    }

    @Test
    fun sameInstant_canBeDifferentDates_inDifferentZones() {
        val instant = millisAt(UTC, 2026, 11, 27, 20, 0)

        assertEquals(CalendarDate(2026, 11, 28), CalendarDate.of(instant, IST))
        assertEquals(CalendarDate(2026, 11, 27), CalendarDate.of(instant, newYork))
    }

    @Test
    fun of_isCorrect_onDaylightSavingChangeDays() {
        // New York: 8 Mar 2026 02:00 EST -> 03:00 EDT; 1 Nov 2026 02:00 EDT -> 01:00 EST.
        assertEquals(CalendarDate(2026, 3, 8), CalendarDate.of(millisAt(newYork, 2026, 3, 8, 0, 0), newYork))
        assertEquals(CalendarDate(2026, 3, 8), CalendarDate.of(millisAt(UTC, 2026, 3, 8, 6, 59, 59), newYork)) // 01:59:59 EST
        assertEquals(CalendarDate(2026, 3, 8), CalendarDate.of(millisAt(UTC, 2026, 3, 8, 7, 0, 0), newYork)) // 03:00 EDT
        assertEquals(CalendarDate(2026, 3, 9), CalendarDate.of(millisAt(UTC, 2026, 3, 9, 4, 0, 0), newYork)) // 00:00 EDT
        assertEquals(CalendarDate(2026, 11, 1), CalendarDate.of(millisAt(UTC, 2026, 11, 1, 5, 30), newYork)) // 01:30 EDT
        assertEquals(CalendarDate(2026, 11, 1), CalendarDate.of(millisAt(UTC, 2026, 11, 1, 6, 30), newYork)) // 01:30 EST
        assertEquals(CalendarDate(2026, 11, 1), CalendarDate.of(millisAt(UTC, 2026, 11, 2, 4, 59, 59), newYork)) // 23:59:59 EST
        assertEquals(CalendarDate(2026, 11, 2), CalendarDate.of(millisAt(UTC, 2026, 11, 2, 5, 0), newYork))
    }

    @Test
    fun of_agreesWithTheJdkCalendar_inEveryZone_throughout2026() {
        // Reference check, including every daylight-saving change and zones whose clocks skip
        // midnight. Instants every 61 minutes, so different minutes of the hour are covered.
        val start = millisAt(UTC, 2026, 1, 1)
        val end = millisAt(UTC, 2027, 1, 1)
        val step = 61L * 60 * 1000
        TimeZone.getAvailableIDs().filter { it.contains('/') || it == "UTC" }.forEach { id ->
            val zone = TimeZone.getTimeZone(id)
            val reference = GregorianCalendar(zone, Locale.ROOT)
            var instant = start
            while (instant < end) {
                reference.timeInMillis = instant
                val expected = CalendarDate(
                    reference.get(Calendar.YEAR),
                    reference.get(Calendar.MONTH) + 1,
                    reference.get(Calendar.DAY_OF_MONTH),
                )
                val actual = CalendarDate.of(instant, zone)
                if (actual != expected) throw AssertionError("$id at $instant: expected $expected, was $actual")
                instant += step
            }
        }
    }

    // --- Other ---

    @Test
    fun dates_compareChronologically_likeTheirEpochDays() {
        val ordered = listOf(
            CalendarDate(2025, 12, 31),
            CalendarDate(2026, 1, 1),
            CalendarDate(2026, 2, 28),
            CalendarDate(2026, 3, 1),
            CalendarDate(2026, 11, 28),
            CalendarDate(2026, 11, 29),
            CalendarDate(2026, 12, 1),
        )

        assertEquals(ordered, ordered.shuffled(java.util.Random(42)).sorted())
        assertEquals(ordered, ordered.shuffled(java.util.Random(7)).sortedBy { it.toEpochDay() })
    }

    @Test
    fun deviceLocaleWithNonGregorianCalendar_stillGivesGregorianDates() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("th-TH-u-ca-buddhist"))

            assertEquals(CalendarDate(2026, 11, 28), CalendarDate.of(millisAt(UTC, 2026, 11, 28, 6, 30), IST))
            assertEquals(CalendarDate(2026, 11, 28), CalendarDate.ofEpochDay(20_785L))
        } finally {
            Locale.setDefault(original)
        }
    }
}
