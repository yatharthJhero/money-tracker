package com.yatha.moneytracker.domain.time

import java.text.DateFormatSymbols
import java.util.Locale

/** Locale-aware month/year text without a time-zone conversion. */
object CalendarMonthFormatter {
    fun format(month: CalendarMonth, locale: Locale = Locale.getDefault()): String {
        val monthName = DateFormatSymbols.getInstance(locale).months[month.month - 1]
        return "$monthName ${month.year}"
    }
}
