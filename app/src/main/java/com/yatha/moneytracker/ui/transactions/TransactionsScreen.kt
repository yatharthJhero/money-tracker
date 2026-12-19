package com.yatha.moneytracker.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDateFormatter
import com.yatha.moneytracker.ui.components.AppStatePanel
import com.yatha.moneytracker.ui.components.TransactionCard
import com.yatha.moneytracker.ui.expense.ExpenseListState
import com.yatha.moneytracker.ui.expense.labelRes
import com.yatha.moneytracker.ui.theme.AppSpacing

object TransactionsScreenTags {
    const val SCREEN = "transactions_screen"
    const val SEARCH = "transaction_search"
    const val EMPTY = "transactions_empty_state"
}

@Composable
fun TransactionsScreen(
    list: ExpenseListState,
    onAddExpense: () -> Unit,
    onEdit: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val categoryNames = ExpenseCategory.entries.associateWith { stringResource(it.labelRes()) }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(AppSpacing.medium),
        modifier = modifier
            .fillMaxSize()
            .testTag(TransactionsScreenTags.SCREEN),
        contentPadding = PaddingValues(
            start = AppSpacing.large,
            top = contentPadding.calculateTopPadding() + AppSpacing.large,
            end = AppSpacing.large,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.transactions_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.transactions_search_label)) },
                placeholder = { Text(stringResource(R.string.transactions_search_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TransactionsScreenTags.SEARCH),
            )
        }
        when (list) {
            ExpenseListState.Loading -> item(key = "loading") {
                AppStatePanel(
                    title = stringResource(R.string.transactions_loading),
                    body = stringResource(R.string.home_recent_loading_body),
                )
            }
            ExpenseListState.Error -> item(key = "error") {
                AppStatePanel(
                    title = stringResource(R.string.transactions_error),
                    body = stringResource(R.string.home_recent_error_body),
                )
            }
            is ExpenseListState.Loaded -> {
                val normalized = query.trim()
                val visible = if (normalized.isEmpty()) {
                    list.expenses
                } else {
                    list.expenses.filter { expense ->
                        expense.description.contains(normalized, ignoreCase = true) ||
                            categoryNames.getValue(expense.category).contains(normalized, ignoreCase = true)
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "empty") {
                        AppStatePanel(
                            title = stringResource(
                                if (normalized.isEmpty()) R.string.transactions_empty_title
                                else R.string.transactions_search_empty_title,
                            ),
                            body = stringResource(
                                if (normalized.isEmpty()) R.string.transactions_empty_body
                                else R.string.transactions_search_empty_body,
                            ),
                            actionLabel = if (normalized.isEmpty()) stringResource(R.string.add_expense_title) else null,
                            onAction = if (normalized.isEmpty()) onAddExpense else null,
                            modifier = Modifier.testTag(TransactionsScreenTags.EMPTY),
                        )
                    }
                } else {
                    visible.groupBy(Expense::transactionDate).forEach { (date, expenses) ->
                        item(key = "date_${date.toEpochDay()}") {
                            Text(
                                text = CalendarDateFormatter.format(date),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = AppSpacing.small)
                                    .semantics { heading() },
                            )
                        }
                        items(
                            count = expenses.size,
                            key = { index -> expenses[index].id },
                        ) { index ->
                            val expense = expenses[index]
                            TransactionCard(
                                expense = expense,
                                showDate = false,
                                onEdit = { onEdit(expense) },
                                onDelete = { onDelete(expense) },
                            )
                        }
                    }
                }
            }
        }
    }
}
