package com.yatha.moneytracker.testing

import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
val UTC: TimeZone = TimeZone.getTimeZone("UTC")

/** Epoch milliseconds of the given wall-clock time in [zone]. [month] is 1-based. */
fun millisAt(
    zone: TimeZone,
    year: Int,
    month: Int,
    day: Int,
    hour: Int = 0,
    minute: Int = 0,
    second: Int = 0,
): Long = GregorianCalendar(zone, Locale.ROOT).apply {
    clear()
    set(year, month - 1, day, hour, minute, second)
}.timeInMillis

/**
 * The value schema version 1 stored in `transaction_date` for a manual entry of [date]: 12:00 on
 * that date in the phone's time zone at the time of saving ([zone]). Kept only to create legacy
 * test data; the app no longer writes such values (docs/DECISIONS.md D-008, D-015).
 */
fun schemaV1StoredMillis(date: com.yatha.moneytracker.domain.time.CalendarDate, zone: TimeZone): Long =
    millisAt(zone, date.year, date.month, date.dayOfMonth, 12)

/** Runs [block] with [zone] as the JVM's default time zone, then restores the previous default. */
fun <T> withDefaultTimeZone(zone: TimeZone, block: () -> T): T {
    val original = TimeZone.getDefault()
    TimeZone.setDefault(zone)
    try {
        return block()
    } finally {
        TimeZone.setDefault(original)
    }
}
