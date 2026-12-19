package com.yatha.moneytracker.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.analytics.CategorySpending
import com.yatha.moneytracker.domain.analytics.PercentageFormatter
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarMonthFormatter
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsContent
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsUiState
import com.yatha.moneytracker.ui.components.AppCard
import com.yatha.moneytracker.ui.components.AppStatePanel
import com.yatha.moneytracker.ui.components.CategoryIcon
import com.yatha.moneytracker.ui.components.SectionHeader
import com.yatha.moneytracker.ui.components.TransactionCard
import com.yatha.moneytracker.ui.expense.ExpenseListState
import com.yatha.moneytracker.ui.expense.labelRes
import com.yatha.moneytracker.ui.theme.AppSpacing

object HomeScreenTags {
    const val SCREEN = "home_screen"
    const val TOTAL = "home_month_total"
    const val VIEW_ANALYTICS = "home_view_analytics"
    const val VIEW_ALL = "home_view_all_transactions"
}

@Composable
fun HomeScreen(
    analytics: SpendingAnalyticsUiState,
    expenses: ExpenseListState,
    onAddExpense: () -> Unit,
    onViewAnalytics: () -> Unit,
    onViewAll: () -> Unit,
    onEdit: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(HomeScreenTags.SCREEN),
        contentPadding = PaddingValues(
            start = AppSpacing.large,
            top = contentPadding.calculateTopPadding() + AppSpacing.large,
            end = AppSpacing.large,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.large),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xSmall)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = CalendarMonthFormatter.format(analytics.currentMonth),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when (val content = analytics.content) {
            SpendingAnalyticsContent.Loading -> item(key = "summary_loading") {
                AppStatePanel(
                    title = stringResource(R.string.home_preparing_summary),
                    body = stringResource(R.string.analytics_loading),
                )
            }
            SpendingAnalyticsContent.Error -> item(key = "summary_error") {
                AppStatePanel(
                    title = stringResource(R.string.home_summary_unavailable),
                    body = stringResource(R.string.analytics_error),
                )
            }
            is SpendingAnalyticsContent.Loaded -> {
                item(key = "summary") { MonthlyOverview(content.summary, onAddExpense) }
                item(key = "category_header") {
                    SectionHeader(
                        title = stringResource(R.string.home_top_categories),
                        actionLabel = stringResource(R.string.home_view_analytics),
                        onAction = onViewAnalytics,
                        modifier = Modifier.testTag(HomeScreenTags.VIEW_ANALYTICS),
                    )
                }
                if (content.summary.categories.isEmpty()) {
                    item(key = "category_empty") {
                        AppStatePanel(
                            title = stringResource(R.string.home_no_category_data),
                            body = stringResource(R.string.home_no_category_data_body),
                        )
                    }
                } else {
                    item(key = "categories") {
                        AppCard(Modifier.fillMaxWidth()) {
                            content.summary.categories.take(3).forEach { category ->
                                DashboardCategoryRow(category, content.summary.currencyCode)
                            }
                        }
                    }
                }
            }
        }

        item(key = "recent_header") {
            SectionHeader(
                title = stringResource(R.string.home_recent_transactions),
                actionLabel = stringResource(R.string.home_view_all),
                onAction = onViewAll,
                modifier = Modifier.testTag(HomeScreenTags.VIEW_ALL),
            )
        }
        when (expenses) {
            ExpenseListState.Loading -> item(key = "recent_loading") {
                AppStatePanel(
                    title = stringResource(R.string.transactions_loading),
                    body = stringResource(R.string.home_recent_loading_body),
                )
            }
            ExpenseListState.Error -> item(key = "recent_error") {
                AppStatePanel(
                    title = stringResource(R.string.transactions_error),
                    body = stringResource(R.string.home_recent_error_body),
                )
            }
            is ExpenseListState.Loaded -> if (expenses.expenses.isEmpty()) {
                item(key = "recent_empty") {
                    AppStatePanel(
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(R.string.home_empty_body),
                    )
                }
            } else {
                items(expenses.expenses.take(5), key = { "recent_${it.id}" }) { expense ->
                    TransactionCard(
                        expense = expense,
                        onEdit = { onEdit(expense) },
                        onDelete = { onDelete(expense) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyOverview(
    summary: com.yatha.moneytracker.domain.analytics.MonthlySpendingSummary,
    onAddExpense: () -> Unit,
) {
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(AppSpacing.medium),
            modifier = Modifier.padding(AppSpacing.xLarge),
        ) {
            Text(
                text = stringResource(R.string.home_monthly_spending),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = MoneyFormatter.format(summary.totalAmountMinor, summary.currencyCode),
                style = MaterialTheme.typography.displaySmall,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 36.sp),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag(HomeScreenTags.TOTAL),
            )
            Text(
                text = pluralStringResource(
                    R.plurals.analytics_transaction_count,
                    summary.transactionCount,
                    summary.transactionCount,
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = stringResource(
                    R.string.home_daily_average,
                    MoneyFormatter.format(summary.averageDailyAmountMinor, summary.currencyCode),
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            androidx.compose.material3.Button(
                onClick = onAddExpense,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) { Text(stringResource(R.string.add_expense_title)) }
        }
    }
}

@Composable
private fun DashboardCategoryRow(category: CategorySpending, currencyCode: String) {
    val name = stringResource(category.category.labelRes())
    val amount = MoneyFormatter.format(category.totalAmountMinor, currencyCode)
    val percentage = PercentageFormatter.format(category.percentageBasisPoints)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.small), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.medium)) {
            CategoryIcon(category.category)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "$amount · $percentage",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(category.percentageBasisPoints.coerceAtLeast(1) / 10_000f)
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall),
            )
        }
    }
}
