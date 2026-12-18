package com.yatha.moneytracker.domain.time

/**
 * A calendar month with no time zone. Month ranges use epoch days, matching transaction storage.
 */
data class CalendarMonth(val year: Int, val month: Int) : Comparable<CalendarMonth> {

    init {
        require(year in CalendarDate.MIN_YEAR..CalendarDate.MAX_YEAR) {
            "year must be ${CalendarDate.MIN_YEAR}..${CalendarDate.MAX_YEAR}, was $year"
        }
        require(month in 1..12) { "month must be 1..12, was $month" }
    }

    val daysInMonth: Int
        get() = CalendarDate.lengthOfMonth(year, month)

    val startEpochDay: Long
        get() = CalendarDate(year, month, 1).toEpochDay()

    /** Exclusive upper bound for a Room date-range query. */
    val endEpochDayExclusive: Long
        get() = startEpochDay + daysInMonth

    override fun compareTo(other: CalendarMonth): Int =
        compareValuesBy(this, other, { it.year }, { it.month })

    fun previousOrNull(): CalendarMonth? = when {
        month > 1 -> CalendarMonth(year, month - 1)
        year > CalendarDate.MIN_YEAR -> CalendarMonth(year - 1, 12)
        else -> null
    }

    fun nextOrNull(): CalendarMonth? = when {
        month < 12 -> CalendarMonth(year, month + 1)
        year < CalendarDate.MAX_YEAR -> CalendarMonth(year + 1, 1)
        else -> null
    }

    fun contains(date: CalendarDate): Boolean = date.year == year && date.month == month

    companion object {
        fun from(date: CalendarDate): CalendarMonth = CalendarMonth(date.year, date.month)
    }
}
