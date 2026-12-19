package com.yatha.moneytracker.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.analytics.MonthlySpendingCalculator
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.util.TimeZone

/**
 * Owns the selected analytics month and reacts to every matching Room table change.
 *
 * Month boundaries are calendar epoch days, not instants. The time zone is used only to find
 * today's local date so the current month and its elapsed-day average stay correct.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SpendingAnalyticsViewModel(
    private val repository: ExpenseRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = TimeZone::getDefault,
) : ViewModel() {

    private val selectedPeriod = MutableStateFlow(
        readToday().let { today -> SelectedPeriod(CalendarMonth.from(today), today) },
    )

    val uiState: StateFlow<SpendingAnalyticsUiState> = selectedPeriod.flatMapLatest(::observePeriod)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initialState(),
        )

    /** Current-month analytics for Home, independent of the month selected on Analytics. */
    val currentMonthState: StateFlow<SpendingAnalyticsUiState> = selectedPeriod
        .map { period: SelectedPeriod -> period.today }
        .distinctUntilChanged()
        .flatMapLatest { today: CalendarDate ->
            observePeriod(SelectedPeriod(CalendarMonth.from(today), today))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initialState(),
        )

    private fun observePeriod(period: SelectedPeriod): Flow<SpendingAnalyticsUiState> =
        repository.observeExpensesInRange(
            startEpochDayInclusive = period.month.startEpochDay,
            endEpochDayExclusive = period.month.endEpochDayExclusive,
            currencyCode = Expense.DEFAULT_CURRENCY_CODE,
        ).map { expenses ->
            SpendingAnalyticsContent.Loaded(
                MonthlySpendingCalculator.calculate(
                    month = period.month,
                    today = period.today,
                    expenses = expenses,
                    currencyCode = Expense.DEFAULT_CURRENCY_CODE,
                ),
            ) as SpendingAnalyticsContent
        }.onStart {
            emit(SpendingAnalyticsContent.Loading)
        }.catch {
            emit(SpendingAnalyticsContent.Error)
        }.map { content ->
            SpendingAnalyticsUiState(
                selectedMonth = period.month,
                currentMonth = CalendarMonth.from(period.today),
                content = content,
            )
        }

    fun showPreviousMonth() {
        selectedPeriod.value.let { period ->
            period.month.previousOrNull()?.let { previous ->
                selectedPeriod.value = period.copy(month = previous)
            }
        }
    }

    fun showNextMonth() {
        val period = selectedPeriod.value
        val next = period.month.nextOrNull() ?: return
        if (next <= CalendarMonth.from(period.today)) {
            selectedPeriod.value = period.copy(month = next)
        }
    }

    /**
     * Re-reads the device date on foreground entry. A user viewing the former current month
     * follows the new current month after midnight/month-end; a deliberately selected history
     * month remains selected.
     */
    fun refreshToday() {
        val oldPeriod = selectedPeriod.value
        val oldCurrentMonth = CalendarMonth.from(oldPeriod.today)
        val refreshed = readToday()
        val newCurrentMonth = CalendarMonth.from(refreshed)
        val refreshedSelection = when {
            oldPeriod.month == oldCurrentMonth -> newCurrentMonth
            oldPeriod.month > newCurrentMonth -> newCurrentMonth
            else -> oldPeriod.month
        }
        selectedPeriod.value = SelectedPeriod(refreshedSelection, refreshed)
    }

    private fun readToday(): CalendarDate = CalendarDate.of(clock(), timeZone())

    private fun initialState(): SpendingAnalyticsUiState {
        val period = selectedPeriod.value
        return SpendingAnalyticsUiState(
            selectedMonth = period.month,
            currentMonth = CalendarMonth.from(period.today),
        )
    }

    private data class SelectedPeriod(val month: CalendarMonth, val today: CalendarDate)

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(repository: ExpenseRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { SpendingAnalyticsViewModel(repository) }
        }
    }
}
