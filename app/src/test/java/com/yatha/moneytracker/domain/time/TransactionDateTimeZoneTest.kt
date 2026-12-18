package com.yatha.moneytracker.domain.time

import com.yatha.moneytracker.testing.schemaV1StoredMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Legacy transaction dates (schema version 1, D-008) and the rule that converts them to epoch
 * days in `MIGRATION_1_2` (D-015).
 *
 * In version 1 the chosen date was stored only as an instant: 12:00 on that date in the
 * phone's time zone at the time of saving. The zone was not stored. These tests show what can
 * and cannot be recovered from that value alone. Findings: docs/TRANSACTION_DATES.md.
 *
 * They use the JVM's time-zone database; Android ships its own copy, which can differ in recent
 * rule changes but not in the arithmetic shown here.
 */
class TransactionDateTimeZoneTest {

    private val dayMillis = CalendarDate.MILLIS_PER_DAY
    private val hourMillis = 60L * 60 * 1000

    /**
     * Every region zone ("Asia/Kolkata", "Etc/GMT+12", …) plus UTC. Legacy three-letter IDs
     * such as "HST" are skipped: they are deprecated aliases of region zones.
     */
    private val allZones: List<TimeZone> = TimeZone.getAvailableIDs()
        .filter { it.contains('/') || it == "UTC" }
        .map { TimeZone.getTimeZone(it) }

    private val days2026: List<CalendarDate> =
        (CalendarDate(2026, 1, 1).toEpochDay()..CalendarDate(2026, 12, 31).toEpochDay()).map { CalendarDate.ofEpochDay(it) }

    /** The migration's conversion: the UTC date of the stored instant (`floorDiv`). */
    private fun migrated(storedMillis: Long): CalendarDate = CalendarDate.ofUtcMillis(storedMillis)

    private fun storedIn(zone: String, date: CalendarDate) = schemaV1StoredMillis(date, TimeZone.getTimeZone(zone))

    /** What version 1 showed: the date of the stored instant in the phone's current zone. */
    private fun shownByVersion1In(zone: String, storedMillis: Long) = CalendarDate.of(storedMillis, TimeZone.getTimeZone(zone))

    private fun utcTimeOfDay(storedMillis: Long) = Math.floorMod(storedMillis, dayMillis)

    /** UTC 22:00–23:59, or exactly 00:00: the only stored values two different dates can share. */
    private fun inUncertainWindow(storedMillis: Long) =
        utcTimeOfDay(storedMillis) >= 22 * hourMillis || utcTimeOfDay(storedMillis) == 0L

    // --- How version 1 behaved ---

    @Test
    fun version1Noon_survivedEveryDaylightSavingChange_whenTheZoneStayedTheSame() {
        val failures = mutableListOf<String>()
        allZones.forEach { zone ->
            days2026.forEach { date ->
                if (CalendarDate.of(schemaV1StoredMillis(date, zone), zone) != date) failures += "${zone.id} $date"
            }
        }
        assertEquals("zone-days in 2026 where local noon does not round-trip", emptyList<String>(), failures)
    }

    @Test
    fun midnight_wouldNotHaveBeenSafe_someZonesSkipIt() {
        // Why D-008 chose noon: in some zones the clocks jump forward at 00:00, so that day has
        // no midnight at all.
        var daysWithoutMidnight = 0
        allZones.forEach { zone ->
            days2026.forEach { date ->
                val calendar = GregorianCalendar(zone, Locale.ROOT).apply {
                    clear()
                    set(date.year, date.month - 1, date.dayOfMonth, 0, 0, 0)
                }
                calendar.timeInMillis // force the lenient calendar to resolve the fields
                if (calendar.get(Calendar.HOUR_OF_DAY) != 0) daysWithoutMidnight++
            }
        }
        assertTrue("expected some zone-days without a midnight, found $daysWithoutMidnight", daysWithoutMidnight > 0)
    }

    @Test
    fun calendarDaysThatAZoneSkipped_couldNotBeStoredByVersion1() {
        // In rare historical cases a whole date was skipped when a territory moved across the
        // date line, so there is no noon on that date in that zone.
        mapOf(
            "Pacific/Apia" to CalendarDate(2011, 12, 30), // Samoa jumped from 29 to 31 December 2011
            "Pacific/Kwajalein" to CalendarDate(1993, 8, 21), // Marshall Islands, August 1993
        ).forEach { (zone, skipped) ->
            assertNotEquals("$zone $skipped", skipped, shownByVersion1In(zone, storedIn(zone, skipped)))
        }
    }

    @Test
    fun version1_showedADifferentDate_afterMovingTwelveOrMoreHoursAway() {
        val date = CalendarDate(2026, 11, 28)
        // (zone where the expense was entered, zone the phone is in later) -> date version 1 showed
        val cases = listOf(
            Triple("Asia/Kolkata", "Europe/London", date), // -5:30 h
            Triple("Asia/Kolkata", "America/New_York", date), // -10:30 h
            Triple("Asia/Kolkata", "Pacific/Kiritimati", date), // +8:30 h
            Triple("Asia/Kolkata", "America/Los_Angeles", CalendarDate(2026, 11, 27)), // -13:30 h
            Triple("Asia/Kolkata", "Pacific/Honolulu", CalendarDate(2026, 11, 27)), // -15:30 h
            Triple("America/Los_Angeles", "Asia/Kolkata", CalendarDate(2026, 11, 29)), // +13:30 h
            Triple("Pacific/Auckland", "Pacific/Honolulu", CalendarDate(2026, 11, 27)), // -23 h (NZ summer time)
            Triple("Pacific/Kiritimati", "Etc/GMT+12", CalendarDate(2026, 11, 27)), // -26 h, the extreme
        )
        cases.forEach { (entered, viewed, expectedShown) ->
            assertEquals("entered in $entered, viewed in $viewed", expectedShown, shownByVersion1In(viewed, storedIn(entered, date)))
        }
    }

    @Test
    fun version1Ordering_couldDisagreeWithCalendarOrder_acrossZones() {
        // ORDER BY transaction_date could put a later calendar date before an earlier one.
        val later = storedIn("Pacific/Kiritimati", CalendarDate(2026, 11, 28)) // +14
        val earlier = storedIn("Pacific/Pago_Pago", CalendarDate(2026, 11, 27)) // -11
        assertTrue("28 Nov (+14) is stored as an earlier instant than 27 Nov (-11)", later < earlier)
    }

    // --- The migration's conversion: what it gets right ---

    @Test
    fun conversion_isExact_forEveryEntryMadeAtAnOffsetAboveMinus12UpToPlus12() {
        val recoveredWrongly = mutableSetOf<String>()
        days2026.forEach { date ->
            allZones.forEach { zone ->
                val stored = schemaV1StoredMillis(date, zone)
                val offset = zone.getOffset(stored).toLong()
                val exact = migrated(stored) == date
                val offsetInExactRange = offset > -12 * hourMillis && offset <= 12 * hourMillis
                assertEquals("${zone.id} $date offset ${offset / 60_000} min", offsetInExactRange, exact)
                if (!exact) recoveredWrongly += zone.id
            }
        }
        assertTrue("Asia/Kolkata" !in recoveredWrongly)
        assertTrue("UTC" !in recoveredWrongly)
        assertTrue("America/Los_Angeles" !in recoveredWrongly)
    }

    @Test
    fun indianEntries_areNeverInTheUncertainWindow() {
        // 12:00 IST is 06:30 UTC on the same date, every day of the year (India has no DST).
        days2026.forEach { date ->
            val stored = storedIn("Asia/Kolkata", date)
            assertEquals(6 * hourMillis + 30 * 60_000, utcTimeOfDay(stored))
            assertEquals(date, migrated(stored))
        }
    }

    @Test
    fun outsideTheUncertainWindow_everyStoredValueBelongsToExactlyOneDate_andConvertsToIt() {
        // Offsets range from -12:00 to +14:00 (26 h), so noon in some zone can fall anywhere in a
        // 26-hour span. Only the 2 hours where that span overlaps itself can be shared.
        val datesByStoredValue = storedValuesOf2026()
        datesByStoredValue.filterKeys { !inUncertainWindow(it) }.forEach { (stored, dates) ->
            assertEquals("value $stored", 1, dates.size)
            assertEquals("value $stored", dates.single(), migrated(stored))
        }
    }

    // --- What it cannot do: the uncertain window ---

    @Test
    fun differentDatesEnteredInDifferentZones_canProduceIdenticalStoredValues() {
        // The stored value alone cannot say which of these was meant.
        val pairs = listOf(
            // NZ summer time (+13), 28 Nov  vs  American Samoa (-11), 27 Nov  -> 27 Nov 23:00 UTC
            ("Pacific/Auckland" to CalendarDate(2026, 11, 28)) to ("Pacific/Pago_Pago" to CalendarDate(2026, 11, 27)),
            // Kiribati Line Islands (+14), 28 Nov  vs  Hawaii (-10), 27 Nov  -> 27 Nov 22:00 UTC
            ("Pacific/Kiritimati" to CalendarDate(2026, 11, 28)) to ("Pacific/Honolulu" to CalendarDate(2026, 11, 27)),
            // Tonga (+13), 28 Nov  vs  Niue (-11), 27 Nov
            ("Pacific/Tongatapu" to CalendarDate(2026, 11, 28)) to ("Pacific/Niue" to CalendarDate(2026, 11, 27)),
            // Fiji (+12), 28 Nov  vs  UTC-12, 27 Nov  -> 28 Nov 00:00 UTC
            ("Pacific/Fiji" to CalendarDate(2026, 11, 28)) to ("Etc/GMT+12" to CalendarDate(2026, 11, 27)),
        )
        pairs.forEach { (east, west) ->
            val eastStored = storedIn(east.first, east.second)
            val westStored = storedIn(west.first, west.second)
            assertEquals("${east.first} vs ${west.first}", eastStored, westStored)
            assertTrue(inUncertainWindow(eastStored))
            // One conversion result for two different original dates: one of them must be wrong.
            assertNotEquals(east.second, west.second)
        }
    }

    @Test
    fun theConversion_givesTheEarlierCandidate_soEntriesAbovePlus12AreOneDayEarly() {
        val nzSummer = storedIn("Pacific/Auckland", CalendarDate(2026, 11, 28))
        val samoa = storedIn("Pacific/Apia", CalendarDate(2026, 11, 28))
        val kiritimati = storedIn("Pacific/Kiritimati", CalendarDate(2026, 11, 28))
        val chatham = storedIn("Pacific/Chatham", CalendarDate(2026, 11, 28)) // +13:45 in summer

        listOf(nzSummer, samoa, kiritimati, chatham).forEach {
            assertEquals(CalendarDate(2026, 11, 27), migrated(it))
        }
        // The western candidates sharing those values are converted correctly.
        assertEquals(CalendarDate(2026, 11, 27), migrated(storedIn("Pacific/Pago_Pago", CalendarDate(2026, 11, 27))))
        assertEquals(CalendarDate(2026, 11, 27), migrated(storedIn("Pacific/Honolulu", CalendarDate(2026, 11, 27))))
        // At exactly 00:00 UTC the conversion favours +12:00 (inhabited) over -12:00 (uninhabited).
        assertEquals(CalendarDate(2026, 11, 28), migrated(storedIn("Pacific/Fiji", CalendarDate(2026, 11, 28))))
    }

    @Test
    fun theUncertainWindow_alsoContainsRowsTheConversionGetsRight_soItCannotFlagWrongRows() {
        // Being in the window means "possibly wrong", not "wrong": in 2026, Hawaii (-10) and
        // American Samoa (-11) entries are in the window and convert exactly.
        val shared = storedValuesOf2026().filterValues { it.size > 1 }

        assertTrue("window values shared by two dates in 2026", shared.isNotEmpty())
        shared.forEach { (stored, dates) ->
            assertTrue("value $stored", inUncertainWindow(stored))
            // Never more than two candidates, always consecutive days; the conversion picks one.
            assertEquals("value $stored", 2, dates.size)
            assertEquals(1L, dates.max().toEpochDay() - dates.min().toEpochDay())
            assertTrue(migrated(stored) in dates)
        }
        assertTrue(inUncertainWindow(storedIn("Pacific/Honolulu", CalendarDate(2026, 11, 27))))
        assertEquals(CalendarDate(2026, 11, 27), migrated(storedIn("Pacific/Honolulu", CalendarDate(2026, 11, 27))))
    }

    @Test
    fun createdAt_cannotSettleIt_becauseEditsChangeTheDateWithoutChangingCreatedAt() {
        // An idea that does not work: "the transaction date cannot be after the day the row was
        // created". Version 1 allowed editing an expense to a later date (up to the day of the
        // edit) and kept created_at, so a row's date can legitimately be after created_at.
        val createdAt = storedIn("Asia/Kolkata", CalendarDate(2026, 11, 1))
        val editedLaterTo = storedIn("Asia/Kolkata", CalendarDate(2026, 11, 28))
        assertTrue(migrated(editedLaterTo) > migrated(createdAt))
    }

    /** Every value version 1 could have stored for a 2026 date, with the dates that produce it. */
    private fun storedValuesOf2026(): Map<Long, Set<CalendarDate>> {
        val result = HashMap<Long, MutableSet<CalendarDate>>()
        allZones.forEach { zone ->
            days2026.forEach { date -> result.getOrPut(schemaV1StoredMillis(date, zone)) { mutableSetOf() } += date }
        }
        return result
    }
}
