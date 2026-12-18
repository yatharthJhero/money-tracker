package com.yatha.moneytracker.ui.analytics

import com.yatha.moneytracker.domain.analytics.MonthlySpendingSummary
import com.yatha.moneytracker.domain.time.CalendarMonth

data class SpendingAnalyticsUiState(
    val selectedMonth: CalendarMonth,
    val currentMonth: CalendarMonth,
    val content: SpendingAnalyticsContent = SpendingAnalyticsContent.Loading,
) {
    val canNavigatePrevious: Boolean
        get() = selectedMonth.previousOrNull() != null

    val canNavigateNext: Boolean
        get() = selectedMonth < currentMonth
}

sealed interface SpendingAnalyticsContent {
    data object Loading : SpendingAnalyticsContent
    data class Loaded(val summary: MonthlySpendingSummary) : SpendingAnalyticsContent
    data object Error : SpendingAnalyticsContent
}
