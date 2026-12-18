package com.yatha.moneytracker.domain.model

import com.yatha.moneytracker.domain.time.CalendarDate

/**
 * A single expense recorded by the user.
 *
 * Money is stored as an integer count of minor currency units (paise for INR)
 * so that no floating-point arithmetic is ever applied to amounts.
 *
 * @property id Unique identifier of the expense.
 * @property amount Amount in minor currency units, e.g. 12_550 = ₹125.50. Must be greater than zero.
 * @property currencyCode ISO 4217 currency code. Defaults to "INR".
 * @property category Category the expense belongs to.
 * @property description Optional free-text note. Defaults to an empty string.
 * @property transactionDate The calendar date of the expense. This is what the app shows, edits
 *   and sorts by; it does not depend on any time zone (docs/DECISIONS.md D-015).
 * @property transactionTimestamp An instant on or near [transactionDate], in epoch milliseconds.
 *   Manual entries use 12:00 UTC on the date (the default). Expenses saved before database
 *   version 2 keep the value they were saved with (12:00 in the phone's time zone at the time).
 *   Change the date with [withTransactionDate] so the two stay consistent.
 * @property createdAt When the expense was recorded in the app, in epoch milliseconds.
 */
data class Expense(
    val id: Long,
    val amount: Long,
    val currencyCode: String = DEFAULT_CURRENCY_CODE,
    val category: ExpenseCategory,
    val description: String = "",
    val transactionDate: CalendarDate,
    val transactionTimestamp: Long = transactionDate.toUtcNoonMillis(),
    val createdAt: Long,
) {
    init {
        require(amount > 0) { "Expense amount must be greater than zero, but was $amount" }
    }

    /**
     * Returns a copy dated [date]. An unchanged date keeps [transactionTimestamp] exactly; a new
     * date also sets it to 12:00 UTC on that date.
     */
    fun withTransactionDate(date: CalendarDate): Expense =
        if (date == transactionDate) this else copy(transactionDate = date, transactionTimestamp = date.toUtcNoonMillis())

    companion object {
        const val DEFAULT_CURRENCY_CODE = "INR"
    }
}
