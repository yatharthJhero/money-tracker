package com.yatha.moneytracker.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.analytics.AveragingPeriod
import com.yatha.moneytracker.domain.analytics.CategorySpending
import com.yatha.moneytracker.domain.analytics.MonthlySpendingSummary
import com.yatha.moneytracker.domain.analytics.PercentageFormatter
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarMonthFormatter
import com.yatha.moneytracker.ui.expense.labelRes

object MonthlySpendingTags {
    const val SECTION = "monthly_spending_section"
    const val MONTH = "analytics_month"
    const val PREVIOUS = "analytics_previous_month"
    const val NEXT = "analytics_next_month"
    const val TOTAL = "analytics_total"
    const val EMPTY = "analytics_empty"
    fun category(category: ExpenseCategory) = "analytics_category_${category.name}"
}

/** Reusable monthly INR summary used by the dedicated Analytics destination. */
@Composable
fun MonthlySpendingSection(
    state: SpendingAnalyticsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 32.dp,
) {
    val monthText = CalendarMonthFormatter.format(state.selectedMonth)
    val previousDescription = previousMonthDescription(state)
    val nextDescription = nextMonthDescription(state)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topPadding)
            .testTag(MonthlySpendingTags.SECTION),
    ) {
        Text(
            text = stringResource(R.string.analytics_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = monthText,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .testTag(MonthlySpendingTags.MONTH)
                .semantics { heading() },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(
                onClick = onPreviousMonth,
                enabled = state.canNavigatePrevious,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = previousDescription }
                    .testTag(MonthlySpendingTags.PREVIOUS),
            ) {
                Text(stringResource(R.string.analytics_previous))
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onNextMonth,
                enabled = state.canNavigateNext,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = nextDescription }
                    .testTag(MonthlySpendingTags.NEXT),
            ) {
                Text(stringResource(R.string.analytics_next))
            }
        }
        Text(
            text = stringResource(R.string.analytics_currency_scope),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (val content = state.content) {
            SpendingAnalyticsContent.Loading -> Text(stringResource(R.string.analytics_loading))
            SpendingAnalyticsContent.Error -> Text(
                text = stringResource(R.string.analytics_error),
                color = MaterialTheme.colorScheme.error,
            )
            is SpendingAnalyticsContent.Loaded -> AnalyticsContent(content.summary)
        }
    }
}

@Composable
private fun AnalyticsContent(summary: MonthlySpendingSummary) {
    if (summary.transactionCount == 0) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .padding(vertical = 8.dp)
                .testTag(MonthlySpendingTags.EMPTY),
        ) {
            Text(stringResource(R.string.analytics_empty_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.analytics_empty_body), style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    val total = MoneyFormatter.format(summary.totalAmountMinor, summary.currencyCode)
    val average = MoneyFormatter.format(summary.averageDailyAmountMinor, summary.currencyCode)
    val highest = summary.highestSpendingCategory?.let { stringResource(it.labelRes()) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledValue(
            label = stringResource(R.string.analytics_total),
            value = total,
            modifier = Modifier.testTag(MonthlySpendingTags.TOTAL),
            emphasized = true,
        )
        Text(
            pluralStringResource(
                R.plurals.analytics_transaction_count,
                summary.transactionCount,
                summary.transactionCount,
            ),
        )
        LabeledValue(
            label = when (summary.averagingPeriod) {
                AveragingPeriod.ELAPSED_DAYS -> pluralStringResource(
                    R.plurals.analytics_average_elapsed,
                    summary.averagingDayCount,
                    summary.averagingDayCount,
                )
                AveragingPeriod.FULL_MONTH -> pluralStringResource(
                    R.plurals.analytics_average_full_month,
                    summary.averagingDayCount,
                    summary.averagingDayCount,
                )
            },
            value = average,
        )
        LabeledValue(label = stringResource(R.string.analytics_highest_category), value = highest)
        HorizontalDivider()
        Text(
            text = stringResource(R.string.analytics_breakdown),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        summary.categories.forEach { category ->
            CategoryRow(category, summary.currencyCode)
        }
    }
}

@Composable
private fun LabeledValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = if (emphasized) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            modifier = modifier,
        )
    }
}

@Composable
private fun CategoryRow(category: CategorySpending, currencyCode: String) {
    val categoryText = stringResource(category.category.labelRes())
    val amountText = MoneyFormatter.format(category.totalAmountMinor, currencyCode)
    val percentageText = PercentageFormatter.format(category.percentageBasisPoints)
    val countText = pluralStringResource(
        R.plurals.analytics_transaction_count,
        category.transactionCount,
        category.transactionCount,
    )
    val rowDescription = stringResource(
        R.string.analytics_category_description,
        categoryText,
        amountText,
        percentageText,
        countText,
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = rowDescription }
            .testTag(MonthlySpendingTags.category(category.category)),
    ) {
        Text(categoryText, style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.analytics_category_values, amountText, percentageText, countText),
            style = MaterialTheme.typography.bodyMedium,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            // Float is used only for drawing this already-rounded ratio; money stays BigInteger.
            val visualFraction = category.percentageBasisPoints.coerceAtLeast(1) / 10_000f
            Box(
                modifier = Modifier
                    .fillMaxWidth(visualFraction)
                    .height(10.dp)
                    .background(categoryColor(category.category)),
            )
        }
    }
}

@Composable
private fun categoryColor(category: ExpenseCategory): Color {
    val palette = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        DARK_CATEGORY_COLORS
    } else {
        LIGHT_CATEGORY_COLORS
    }
    return palette[category.ordinal]
}

@Composable
private fun previousMonthDescription(state: SpendingAnalyticsUiState): String =
    state.selectedMonth.previousOrNull()?.let {
        stringResource(R.string.analytics_previous_month_description, CalendarMonthFormatter.format(it))
    } ?: stringResource(R.string.analytics_previous_month_unavailable)

@Composable
private fun nextMonthDescription(state: SpendingAnalyticsUiState): String =
    state.selectedMonth.nextOrNull()?.takeIf { it <= state.currentMonth }?.let {
        stringResource(R.string.analytics_next_month_description, CalendarMonthFormatter.format(it))
    } ?: stringResource(R.string.analytics_next_month_unavailable)

private val LIGHT_CATEGORY_COLORS = listOf(
    Color(0xFF006A6A), Color(0xFF7A5900), Color(0xFF315DA8), Color(0xFF8A3A70), Color(0xFF536600),
    Color(0xFF9B3F2E), Color(0xFF5F52A0), Color(0xFF006B54), Color(0xFF795548), Color(0xFF5D5F66),
)

private val DARK_CATEGORY_COLORS = listOf(
    Color(0xFF4FD8D4), Color(0xFFFFC44F), Color(0xFF9EC1FF), Color(0xFFFFA8D8), Color(0xFFC1DA62),
    Color(0xFFFFB4A5), Color(0xFFC9BEFF), Color(0xFF65DBB5), Color(0xFFD7B9A8), Color(0xFFC4C6CF),
)
