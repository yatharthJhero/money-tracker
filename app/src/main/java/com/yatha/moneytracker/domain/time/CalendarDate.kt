package com.yatha.moneytracker.domain.time

import java.util.TimeZone

/**
 * A calendar date with no time of day and no time zone, such as 28 November 2026.
 *
 * This is used instead of `java.time.LocalDate`, which needs API 26 (the app's minSdk is 24)
 * or core-library desugaring. All conversions are plain integer arithmetic on the proleptic
 * Gregorian calendar, so they give the same result on every device, in every time zone and
 * locale.
 *
 * Conversions:
 * - [toEpochDay] / [ofEpochDay]: days since 1970-01-01. This is how a transaction's date is
 *   stored (`transaction_epoch_day`, docs/DECISIONS.md D-015).
 * - [toUtcMidnightMillis] / [ofUtcMillis]: the format Material 3's DatePicker uses.
 * - [toUtcNoonMillis]: the instant stored beside the date for manual entries.
 * - [of]: the date that contains an instant in a given time zone. Used only for "today",
 *   which is a local idea.
 *
 * @property month 1 = January ... 12 = December (unlike `java.util.Calendar`, which starts at 0).
 * @throws IllegalArgumentException if the year is outside [MIN_YEAR]..[MAX_YEAR], or the day
 *   does not exist in that month (for example 30 February, or 29 February in 2025).
 */
data class CalendarDate(val year: Int, val month: Int, val dayOfMonth: Int) : Comparable<CalendarDate> {

    init {
        require(year in MIN_YEAR..MAX_YEAR) { "year must be $MIN_YEAR..$MAX_YEAR, was $year" }
        require(month in 1..12) { "month must be 1..12, was $month" }
        require(dayOfMonth in 1..lengthOfMonth(year, month)) {
            "dayOfMonth must be 1..${lengthOfMonth(year, month)} for $year-$month, was $dayOfMonth"
        }
    }

    override fun compareTo(other: CalendarDate): Int =
        compareValuesBy(this, other, { it.year }, { it.month }, { it.dayOfMonth })

    /**
     * Days since 1970-01-01 (negative before it). Consecutive dates differ by exactly 1, so
     * sorting by this number is sorting by date.
     */
    fun toEpochDay(): Long {
        // Howard Hinnant's days_from_civil: years start on 1 March, so the leap day is last.
        val y = if (month <= 2) year - 1L else year.toLong()
        val era = Math.floorDiv(y, YEARS_PER_ERA)
        val yearOfEra = y - era * YEARS_PER_ERA
        val monthFromMarch = (month + 9) % 12
        val dayOfYear = (153 * monthFromMarch + 2) / 5 + dayOfMonth - 1
        val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return era * DAYS_PER_ERA + dayOfEra - DAYS_FROM_0000_03_01_TO_1970_01_01
    }

    /** 00:00 UTC at the start of this date, in epoch milliseconds (DatePicker's format). */
    fun toUtcMidnightMillis(): Long = toEpochDay() * MILLIS_PER_DAY

    /** 12:00 UTC on this date, in epoch milliseconds. */
    fun toUtcNoonMillis(): Long = toUtcMidnightMillis() + MILLIS_PER_DAY / 2

    companion object {
        const val MIN_YEAR = 1
        const val MAX_YEAR = 9999
        const val MILLIS_PER_DAY = 86_400_000L

        private const val YEARS_PER_ERA = 400L
        private const val DAYS_PER_ERA = 146_097L
        private const val DAYS_FROM_0000_03_01_TO_1970_01_01 = 719_468L

        /**
         * The date [epochDay] days after 1970-01-01.
         *
         * @throws IllegalArgumentException if the date's year is outside [MIN_YEAR]..[MAX_YEAR].
         */
        fun ofEpochDay(epochDay: Long): CalendarDate {
            // Howard Hinnant's civil_from_days, the inverse of toEpochDay().
            val days = epochDay + DAYS_FROM_0000_03_01_TO_1970_01_01
            val era = Math.floorDiv(days, DAYS_PER_ERA)
            val dayOfEra = days - era * DAYS_PER_ERA
            val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
            val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
            val monthFromMarch = (5 * dayOfYear + 2) / 153
            val day = dayOfYear - (153 * monthFromMarch + 2) / 5 + 1
            val month = if (monthFromMarch < 10) monthFromMarch + 3 else monthFromMarch - 9
            val year = yearOfEra + era * YEARS_PER_ERA + if (month <= 2) 1 else 0
            require(year in MIN_YEAR..MAX_YEAR) { "epoch day $epochDay is outside years $MIN_YEAR..$MAX_YEAR" }
            return CalendarDate(year.toInt(), month.toInt(), day.toInt())
        }

        /**
         * The UTC date that contains [utcMillis]. Any time within the UTC day gives the same
         * date, so DatePicker values are never shifted by the device's time zone.
         */
        fun ofUtcMillis(utcMillis: Long): CalendarDate = ofEpochDay(Math.floorDiv(utcMillis, MILLIS_PER_DAY))

        /**
         * The date on which [instantMillis] falls in [timeZone], including daylight saving.
         * Use this only to find "today"; stored transaction dates never depend on a time zone.
         */
        fun of(instantMillis: Long, timeZone: TimeZone): CalendarDate =
            ofUtcMillis(instantMillis + timeZone.getOffset(instantMillis))

        fun isLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

        /** Number of days in [month] (1..12) of [year]. */
        fun lengthOfMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (isLeapYear(year)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }
}
