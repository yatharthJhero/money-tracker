package com.yatha.moneytracker.domain.time

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Formats a [CalendarDate] for display. */
object CalendarDateFormatter {

    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

    /**
     * Medium date in [locale], e.g. "28 Nov 2026".
     *
     * The date's UTC midnight is formatted in UTC, so the device's time zone can never move the
     * text to another day.
     */
    fun format(date: CalendarDate, locale: Locale = Locale.getDefault()): String {
        val format = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
        format.timeZone = UTC
        return format.format(Date(date.toUtcMidnightMillis()))
    }
}
