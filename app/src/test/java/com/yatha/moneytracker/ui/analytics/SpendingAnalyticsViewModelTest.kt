package com.yatha.moneytracker.ui.analytics

import com.yatha.moneytracker.data.local.ExpenseEntity
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.analytics.MonthlySpendingSummary
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarMonth
import com.yatha.moneytracker.testing.FakeExpenseDao
import com.yatha.moneytracker.testing.IST
import com.yatha.moneytracker.testing.MainDispatcherRule
import com.yatha.moneytracker.testing.millisAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigInteger

@OptIn(ExperimentalCoroutinesApi::class)
class SpendingAnalyticsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dao = FakeExpenseDao()
    private var now = millisAt(IST, 2026, 11, 28, 12)

    private fun viewModel() = SpendingAnalyticsViewModel(
        repository = ExpenseRepository(dao),
        clock = { now },
        timeZone = { IST },
    )

    private fun entity(
        id: Long = 0,
        amount: Long,
        category: ExpenseCategory = ExpenseCategory.FOOD,
        date: CalendarDate = CalendarDate(2026, 11, 28),
        currency: String = "INR",
    ) = ExpenseEntity(
        id = id,
        amountMinor = amount,
        currencyCode = currency,
        category = category.name,
        description = "Test",
        transactionTimestamp = date.toUtcNoonMillis(),
        transactionEpochDay = date.toEpochDay(),
        createdAt = id,
    )

    private fun TestScope.subscribe(viewModel: SpendingAnalyticsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
    }

    private fun TestScope.subscribeCurrentMonth(viewModel: SpendingAnalyticsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.currentMonthState.collect() }
    }

    private fun SpendingAnalyticsViewModel.summary(): MonthlySpendingSummary =
        (uiState.value.content as SpendingAnalyticsContent.Loaded).summary

    @Test
    fun startsOnCurrentMonth_andLoadsAnEmptySummary() = runTest {
        val viewModel = viewModel()
        assertEquals(SpendingAnalyticsContent.Loading, viewModel.uiState.value.content)

        subscribe(viewModel)

        assertEquals(CalendarMonth(2026, 11), viewModel.uiState.value.selectedMonth)
        assertEquals(BigInteger.ZERO, viewModel.summary().totalAmountMinor)
        assertFalse(viewModel.uiState.value.canNavigateNext)
        assertTrue(viewModel.uiState.value.canNavigatePrevious)
    }

    @Test
    fun addEditAndDelete_recalculateTheSelectedMonthReactively() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)

        val id = dao.insert(entity(amount = 10_000L))
        assertEquals(BigInteger.valueOf(10_000L), viewModel.summary().totalAmountMinor)

        dao.update(entity(id = id, amount = 25_050L, category = ExpenseCategory.HEALTH))
        assertEquals(BigInteger.valueOf(25_050L), viewModel.summary().totalAmountMinor)
        assertEquals(ExpenseCategory.HEALTH, viewModel.summary().highestSpendingCategory)

        dao.deleteById(id)
        assertEquals(BigInteger.ZERO, viewModel.summary().totalAmountMinor)
    }

    @Test
    fun movingAnExpenseAcrossTheMonthBoundary_removesItFromTheSummary() = runTest {
        val id = dao.insert(entity(amount = 12_500L))
        val viewModel = viewModel()
        subscribe(viewModel)
        assertEquals(1, viewModel.summary().transactionCount)

        dao.update(
            entity(
                id = id,
                amount = 12_500L,
                date = CalendarDate(2026, 10, 31),
            ),
        )

        assertEquals(0, viewModel.summary().transactionCount)
    }

    @Test
    fun monthNavigation_crossesYearBoundary_andNeverEntersTheFuture() = runTest {
        now = millisAt(IST, 2026, 1, 15, 12)
        dao.seed(entity(id = 1, amount = 100L, date = CalendarDate(2025, 12, 31)))
        val viewModel = viewModel()
        subscribe(viewModel)

        viewModel.showPreviousMonth()
        assertEquals(CalendarMonth(2025, 12), viewModel.uiState.value.selectedMonth)
        assertEquals(BigInteger.valueOf(100L), viewModel.summary().totalAmountMinor)

        viewModel.showNextMonth()
        assertEquals(CalendarMonth(2026, 1), viewModel.uiState.value.selectedMonth)
        assertFalse(viewModel.uiState.value.canNavigateNext)

        viewModel.showNextMonth()
        assertEquals(CalendarMonth(2026, 1), viewModel.uiState.value.selectedMonth)
    }

    @Test
    fun monthRollover_followsCurrentSelection_butPreservesDeliberateHistory() = runTest {
        now = millisAt(IST, 2026, 11, 30, 23, 59)
        val following = viewModel()
        subscribe(following)

        now = millisAt(IST, 2026, 12, 1, 0, 1)
        following.refreshToday()
        assertEquals(CalendarMonth(2026, 12), following.uiState.value.selectedMonth)
        assertEquals(CalendarMonth(2026, 12), following.uiState.value.currentMonth)

        val history = viewModel()
        subscribe(history)
        history.showPreviousMonth()
        assertEquals(CalendarMonth(2026, 11), history.uiState.value.selectedMonth)

        now = millisAt(IST, 2027, 1, 1, 0, 1)
        history.refreshToday()
        assertEquals(CalendarMonth(2026, 11), history.uiState.value.selectedMonth)
        assertEquals(CalendarMonth(2027, 1), history.uiState.value.currentMonth)
    }

    @Test
    fun queryAndCalculator_bothExcludeOtherCurrencies() = runTest {
        dao.seed(
            entity(id = 1, amount = 100L, currency = "INR"),
            entity(id = 2, amount = 999L, currency = "USD"),
        )
        val viewModel = viewModel()
        subscribe(viewModel)

        assertEquals(BigInteger.valueOf(100L), viewModel.summary().totalAmountMinor)
        assertEquals("INR", viewModel.summary().currencyCode)
    }

    @Test
    fun readFailure_isExposedWithoutFinancialDetails() = runTest {
        dao.observeFailure = IllegalStateException("sensitive database detail")
        val viewModel = viewModel()
        subscribe(viewModel)

        assertEquals(SpendingAnalyticsContent.Error, viewModel.uiState.value.content)
    }

    @Test
    fun dashboardCurrentMonth_remainsCurrentWhileAnalyticsViewsHistory_andReactsToWrites() = runTest {
        dao.seed(
            entity(id = 1, amount = 10_000L, date = CalendarDate(2026, 11, 10)),
            entity(id = 2, amount = 90_000L, date = CalendarDate(2026, 10, 10)),
        )
        val viewModel = viewModel()
        subscribe(viewModel)
        subscribeCurrentMonth(viewModel)

        viewModel.showPreviousMonth()
        assertEquals(CalendarMonth(2026, 10), viewModel.uiState.value.selectedMonth)
        val dashboard = viewModel.currentMonthState.value.content as SpendingAnalyticsContent.Loaded
        assertEquals(CalendarMonth(2026, 11), dashboard.summary.month)
        assertEquals(BigInteger.valueOf(10_000L), dashboard.summary.totalAmountMinor)

        dao.insert(entity(amount = 4_950L, date = CalendarDate(2026, 11, 11)))
        val updated = viewModel.currentMonthState.value.content as SpendingAnalyticsContent.Loaded
        assertEquals(BigInteger.valueOf(14_950L), updated.summary.totalAmountMinor)
    }
}
