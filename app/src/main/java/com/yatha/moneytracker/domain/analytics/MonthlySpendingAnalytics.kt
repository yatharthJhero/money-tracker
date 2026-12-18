package com.yatha.moneytracker.domain.analytics

import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarMonth
import java.math.BigInteger

enum class AveragingPeriod {
    ELAPSED_DAYS,
    FULL_MONTH,
}

data class CategorySpending(
    val category: ExpenseCategory,
    val totalAmountMinor: BigInteger,
    val transactionCount: Int,
    /** Hundredths of one percent: 12.34% is 1,234 basis points. */
    val percentageBasisPoints: Int,
)

data class MonthlySpendingSummary(
    val month: CalendarMonth,
    val currencyCode: String,
    val totalAmountMinor: BigInteger,
    val transactionCount: Int,
    val averageDailyAmountMinor: BigInteger,
    val averagingDayCount: Int,
    val averagingPeriod: AveragingPeriod,
    /** Positive categories only, sorted by amount descending and then enum order. */
    val categories: List<CategorySpending>,
) {
    val highestSpendingCategory: ExpenseCategory?
        get() = categories.firstOrNull()?.category
}

/** Exact monthly aggregation. No SQLite SUM or floating-point money arithmetic is used. */
object MonthlySpendingCalculator {

    private val ONE_HUNDRED_PERCENT_BASIS_POINTS = BigInteger.valueOf(10_000L)

    fun calculate(
        month: CalendarMonth,
        today: CalendarDate,
        expenses: List<Expense>,
        currencyCode: String = Expense.DEFAULT_CURRENCY_CODE,
    ): MonthlySpendingSummary {
        require(currencyCode.isNotBlank()) { "currencyCode must not be blank" }
        val currentMonth = CalendarMonth.from(today)
        require(month <= currentMonth) { "Cannot calculate a future month: $month after $currentMonth" }

        val included = expenses.filter { expense ->
            expense.currencyCode == currencyCode && month.contains(expense.transactionDate)
        }
        val grouped = included.groupBy(Expense::category)
        val total = included.fold(BigInteger.ZERO) { sum, expense ->
            sum.add(BigInteger.valueOf(expense.amount))
        }

        val categories = grouped.map { (category, categoryExpenses) ->
            val categoryTotal = categoryExpenses.fold(BigInteger.ZERO) { sum, expense ->
                sum.add(BigInteger.valueOf(expense.amount))
            }
            CategorySpending(
                category = category,
                totalAmountMinor = categoryTotal,
                transactionCount = categoryExpenses.size,
                percentageBasisPoints = percentageBasisPoints(categoryTotal, total),
            )
        }.sortedWith(
            compareByDescending<CategorySpending> { it.totalAmountMinor }
                .thenBy { it.category.ordinal },
        )

        val isCurrentMonth = month == currentMonth
        val dayCount = if (isCurrentMonth) today.dayOfMonth else month.daysInMonth
        return MonthlySpendingSummary(
            month = month,
            currencyCode = currencyCode,
            totalAmountMinor = total,
            transactionCount = included.size,
            averageDailyAmountMinor = divideHalfUp(total, BigInteger.valueOf(dayCount.toLong())),
            averagingDayCount = dayCount,
            averagingPeriod = if (isCurrentMonth) AveragingPeriod.ELAPSED_DAYS else AveragingPeriod.FULL_MONTH,
            categories = categories,
        )
    }

    private fun percentageBasisPoints(part: BigInteger, total: BigInteger): Int {
        if (total.signum() == 0) return 0
        return divideHalfUp(part.multiply(ONE_HUNDRED_PERCENT_BASIS_POINTS), total).intValueExact()
    }

    /** Positive-integer division rounded to the nearest integer; exact halves round upward. */
    private fun divideHalfUp(value: BigInteger, divisor: BigInteger): BigInteger {
        require(value.signum() >= 0) { "value must not be negative" }
        require(divisor.signum() > 0) { "divisor must be positive" }
        val (quotient, remainder) = value.divideAndRemainder(divisor)
        return if (remainder.shiftLeft(1) >= divisor) quotient.add(BigInteger.ONE) else quotient
    }
}
