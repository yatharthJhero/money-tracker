package com.yatha.moneytracker.domain.analytics

import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger

class MonthlySpendingCalculatorTest {

    private val today = CalendarDate(2026, 11, 28)
    private val november = CalendarMonth(2026, 11)

    private fun expense(
        id: Long,
        amount: Long,
        category: ExpenseCategory,
        date: CalendarDate = today,
        currency: String = "INR",
    ) = Expense(
        id = id,
        amount = amount,
        currencyCode = currency,
        category = category,
        transactionDate = date,
        createdAt = id,
    )

    @Test
    fun calculatesTotalsCountsCategoriesHighestAverageAndPercentages() {
        val summary = MonthlySpendingCalculator.calculate(
            month = november,
            today = today,
            expenses = listOf(
                expense(1, 20_000L, ExpenseCategory.FOOD),
                expense(2, 10_000L, ExpenseCategory.TRANSPORT),
                expense(3, 10_000L, ExpenseCategory.FOOD),
            ),
        )

        assertEquals(BigInteger.valueOf(40_000L), summary.totalAmountMinor)
        assertEquals(3, summary.transactionCount)
        assertEquals(ExpenseCategory.FOOD, summary.highestSpendingCategory)
        assertEquals(BigInteger.valueOf(1_429L), summary.averageDailyAmountMinor)
        assertEquals(28, summary.averagingDayCount)
        assertEquals(AveragingPeriod.ELAPSED_DAYS, summary.averagingPeriod)
        assertEquals(
            listOf(
                CategorySpending(ExpenseCategory.FOOD, BigInteger.valueOf(30_000L), 2, 7_500),
                CategorySpending(ExpenseCategory.TRANSPORT, BigInteger.valueOf(10_000L), 1, 2_500),
            ),
            summary.categories,
        )
    }

    @Test
    fun percentageAndAverage_useHalfUpRounding() {
        val summary = MonthlySpendingCalculator.calculate(
            month = november,
            today = CalendarDate(2026, 11, 2),
            expenses = listOf(
                expense(1, 1L, ExpenseCategory.FOOD, CalendarDate(2026, 11, 1)),
                expense(2, 2L, ExpenseCategory.TRANSPORT, CalendarDate(2026, 11, 2)),
            ),
        )

        assertEquals(BigInteger.valueOf(2L), summary.averageDailyAmountMinor) // 3 / 2 -> 2
        assertEquals(6_667, summary.categories.first { it.category == ExpenseCategory.TRANSPORT }.percentageBasisPoints)
        assertEquals(3_333, summary.categories.first { it.category == ExpenseCategory.FOOD }.percentageBasisPoints)
    }

    @Test
    fun historicalLeapMonth_usesAllCalendarDays() {
        val summary = MonthlySpendingCalculator.calculate(
            month = CalendarMonth(2028, 2),
            today = CalendarDate(2028, 3, 1),
            expenses = listOf(expense(1, 2_900L, ExpenseCategory.OTHER, CalendarDate(2028, 2, 29))),
        )

        assertEquals(29, summary.averagingDayCount)
        assertEquals(AveragingPeriod.FULL_MONTH, summary.averagingPeriod)
        assertEquals(BigInteger.valueOf(100L), summary.averageDailyAmountMinor)
    }

    @Test
    fun emptyMonth_hasExactZeroValues_andNoHighestCategory() {
        val summary = MonthlySpendingCalculator.calculate(november, today, emptyList())

        assertEquals(BigInteger.ZERO, summary.totalAmountMinor)
        assertEquals(BigInteger.ZERO, summary.averageDailyAmountMinor)
        assertEquals(0, summary.transactionCount)
        assertEquals(emptyList<CategorySpending>(), summary.categories)
        assertNull(summary.highestSpendingCategory)
    }

    @Test
    fun onlySelectedMonthAndCurrencyAreIncluded_atYearBoundary() {
        val summary = MonthlySpendingCalculator.calculate(
            month = CalendarMonth(2025, 12),
            today = CalendarDate(2026, 1, 3),
            expenses = listOf(
                expense(1, 100L, ExpenseCategory.FOOD, CalendarDate(2025, 11, 30)),
                expense(2, 200L, ExpenseCategory.FOOD, CalendarDate(2025, 12, 1)),
                expense(3, 300L, ExpenseCategory.FOOD, CalendarDate(2025, 12, 31)),
                expense(4, 400L, ExpenseCategory.FOOD, CalendarDate(2026, 1, 1)),
                expense(5, 500L, ExpenseCategory.FOOD, CalendarDate(2025, 12, 15), "USD"),
            ),
        )

        assertEquals(BigInteger.valueOf(500L), summary.totalAmountMinor)
        assertEquals(2, summary.transactionCount)
    }

    @Test
    fun equalCategoryTotals_useStableEnumOrder() {
        val summary = MonthlySpendingCalculator.calculate(
            november,
            today,
            listOf(
                expense(1, 100L, ExpenseCategory.GROCERIES),
                expense(2, 100L, ExpenseCategory.FOOD),
            ),
        )

        assertEquals(listOf(ExpenseCategory.FOOD, ExpenseCategory.GROCERIES), summary.categories.map { it.category })
        assertEquals(ExpenseCategory.FOOD, summary.highestSpendingCategory)
    }

    @Test
    fun sumBeyondSQLiteLongRange_remainsExact() {
        val summary = MonthlySpendingCalculator.calculate(
            november,
            today,
            listOf(
                expense(1, Long.MAX_VALUE, ExpenseCategory.RENT),
                expense(2, Long.MAX_VALUE, ExpenseCategory.RENT),
                expense(3, 2L, ExpenseCategory.OTHER),
            ),
        )

        val expected = BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TWO).add(BigInteger.TWO)
        assertEquals(expected, summary.totalAmountMinor)
        assertEquals(expected.subtract(BigInteger.TWO), summary.categories.first().totalAmountMinor)
    }

    @Test
    fun futureMonth_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            MonthlySpendingCalculator.calculate(CalendarMonth(2026, 12), today, emptyList())
        }
    }
}
