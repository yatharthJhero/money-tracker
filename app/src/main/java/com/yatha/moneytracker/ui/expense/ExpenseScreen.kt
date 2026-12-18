package com.yatha.moneytracker.ui.expense

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarDateFormatter
import com.yatha.moneytracker.ui.analytics.MonthlySpendingSection
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsUiState
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsViewModel
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import kotlinx.coroutines.launch

/** Test tags for UI tests. */
object ExpenseScreenTags {
    const val AMOUNT = "amount_input"
    const val DESCRIPTION = "description_input"
    const val DATE = "date_button"
    const val CATEGORY_GROUP = "category_group"
    const val CATEGORY_ERROR = "category_error"
    const val DATE_ERROR = "date_error"
    const val SAVE = "save_button"
    const val LIST = "expense_list"
    const val EDIT_SCREEN = "edit_screen"
    const val SAVE_CHANGES = "save_changes_button"
    const val CANCEL_EDIT = "cancel_edit_button"
    const val DELETE_DIALOG = "delete_dialog"
    const val DELETE_DETAILS = "delete_dialog_details"
    const val CONFIRM_DELETE = "confirm_delete_button"
    const val CANCEL_DELETE = "cancel_delete_button"
    fun category(category: ExpenseCategory) = "category_${category.name}"
    fun amount(expenseId: Long) = "expense_amount_$expenseId"
    fun description(expenseId: Long) = "expense_description_$expenseId"
    fun edit(expenseId: Long) = "edit_expense_$expenseId"
    fun delete(expenseId: Long) = "delete_expense_$expenseId"
}

/**
 * Connects expense management and monthly analytics to the UI. Shows the edit screen while an
 * expense is being edited and the main screen otherwise, plus the delete confirmation when one
 * is pending.
 */
@Composable
fun ExpenseRoute(
    viewModel: ExpenseViewModel,
    modifier: Modifier = Modifier,
    analyticsViewModel: SpendingAnalyticsViewModel? = null,
) {
    val form by viewModel.formState.collectAsStateWithLifecycle()
    val list by viewModel.listState.collectAsStateWithLifecycle()
    val editing by viewModel.editState.collectAsStateWithLifecycle()
    val pendingDelete by viewModel.deleteState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val analytics = analyticsViewModel?.uiState?.collectAsStateWithLifecycle()?.value

    // Every time the app comes back to the foreground (also when first shown), read today's date
    // again: the next morning, or after a time-zone change, the add form's default date follows
    // unless the user chose one. Nothing runs at midnight itself (D-019).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshToday()
        analyticsViewModel?.refreshToday()
    }

    // Hoisted here, above both screens, so that the snackbar survives switching screens and
    // the transaction list keeps its scroll position while the edit screen is open.
    val snackbarHostState = remember { SnackbarHostState() }
    val lazyListState = rememberLazyListState()
    MessageSnackbarEffect(message, snackbarHostState, viewModel::onMessageShown)

    val edit = editing
    if (edit != null) {
        // System back acts like Cancel.
        BackHandler(onBack = viewModel::cancelEdit)
        EditExpenseScreen(
            state = edit,
            today = today,
            onAmountChange = viewModel::onEditAmountChange,
            onCategorySelect = viewModel::onEditCategorySelect,
            onDescriptionChange = viewModel::onEditDescriptionChange,
            onDateSelect = viewModel::onEditDateSelect,
            onSave = viewModel::saveEdit,
            onCancel = viewModel::cancelEdit,
            onDatePickerOpen = viewModel::refreshToday,
            snackbarHostState = snackbarHostState,
            modifier = modifier,
        )
    } else {
        ExpenseScreen(
            form = form,
            list = list,
            today = today,
            onAmountChange = viewModel::onAmountChange,
            onCategorySelect = viewModel::onCategorySelect,
            onDescriptionChange = viewModel::onDescriptionChange,
            onDateSelect = viewModel::onDateSelect,
            onSave = viewModel::saveExpense,
            onEdit = viewModel::startEdit,
            onDelete = viewModel::requestDelete,
            onDatePickerOpen = viewModel::refreshToday,
            snackbarHostState = snackbarHostState,
            lazyListState = lazyListState,
            analytics = analytics,
            onPreviousAnalyticsMonth = { analyticsViewModel?.showPreviousMonth() },
            onNextAnalyticsMonth = { analyticsViewModel?.showNextMonth() },
            modifier = modifier,
        )
    }

    pendingDelete?.let { state ->
        DeleteExpenseDialog(
            state = state,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }
}

/** Shows each [message] once in a snackbar, then reports it as shown. */
@Composable
private fun MessageSnackbarEffect(
    message: ExpenseMessage?,
    snackbarHostState: SnackbarHostState,
    onMessageShown: () -> Unit,
) {
    val snackbarScope = rememberCoroutineScope()
    val messageText = message?.let { stringResource(it.textRes()) }
    LaunchedEffect(message) {
        if (messageText != null) {
            // Shown in a separate scope so that clearing the message (which restarts this
            // effect) does not cancel the snackbar that is on screen.
            snackbarScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(messageText)
            }
            onMessageShown()
        }
    }
}

/** Add-expense form above the transaction list. Holds no business logic of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseScreen(
    form: ExpenseFormState,
    list: ExpenseListState,
    today: CalendarDate,
    onAmountChange: (String) -> Unit,
    onCategorySelect: (ExpenseCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onDateSelect: (CalendarDate) -> Unit,
    onSave: () -> Unit,
    onEdit: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    modifier: Modifier = Modifier,
    onDatePickerOpen: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    lazyListState: LazyListState = rememberLazyListState(),
    analytics: SpendingAnalyticsUiState? = null,
    onPreviousAnalyticsMonth: () -> Unit = {},
    onNextAnalyticsMonth: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.app_name),
                        modifier = Modifier.semantics { heading() },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .testTag(ExpenseScreenTags.LIST),
            contentPadding = PaddingValues(16.dp),
        ) {
            item(key = "form") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.add_expense_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    ExpenseFormFields(
                        form = form,
                        today = today,
                        onAmountChange = onAmountChange,
                        onCategorySelect = onCategorySelect,
                        onDescriptionChange = onDescriptionChange,
                        onDateSelect = onDateSelect,
                        onDatePickerOpen = onDatePickerOpen,
                    )
                    SubmitButton(
                        label = stringResource(R.string.save_expense),
                        busyLabel = stringResource(R.string.saving_expense),
                        isBusy = form.isSaving,
                        onClick = onSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(ExpenseScreenTags.SAVE),
                    )
                }
            }
            analytics?.let { state ->
                item(key = "monthly_analytics") {
                    MonthlySpendingSection(
                        state = state,
                        onPreviousMonth = onPreviousAnalyticsMonth,
                        onNextMonth = onNextAnalyticsMonth,
                    )
                }
            }
            item(key = "transactions_title") {
                Text(
                    text = stringResource(R.string.transactions_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(top = 32.dp, bottom = 8.dp)
                        .semantics { heading() },
                )
            }
            when (list) {
                ExpenseListState.Loading -> item(key = "loading") {
                    Text(stringResource(R.string.transactions_loading))
                }
                ExpenseListState.Error -> item(key = "error") {
                    Text(
                        text = stringResource(R.string.transactions_error),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                is ExpenseListState.Loaded -> if (list.expenses.isEmpty()) {
                    item(key = "empty") { EmptyTransactions() }
                } else {
                    items(items = list.expenses, key = { it.id }) { expense ->
                        ExpenseRow(
                            expense = expense,
                            onEdit = { onEdit(expense) },
                            onDelete = { onDelete(expense) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenseRow(expense: Expense, onEdit: () -> Unit, onDelete: () -> Unit) {
    val dateText = remember(expense.transactionDate) { CalendarDateFormatter.format(expense.transactionDate) }
    val amountText = MoneyFormatter.format(expense.amount, expense.currencyCode)
    val categoryText = stringResource(expense.category.labelRes())
    // Screen readers announce which transaction each button acts on, not just "Edit".
    val editLabel = stringResource(R.string.edit_expense_action_description, amountText, categoryText, dateText)
    val deleteLabel = stringResource(R.string.delete_expense_action_description, amountText, categoryText, dateText)

    Column {
        ListItem(
            // Date and category may wrap together above the amount. Keeping the trailing slot
            // empty gives even the largest allowed amount the full row width at large font sizes.
            overlineContent = { Text(stringResource(R.string.transaction_metadata, categoryText, dateText)) },
            headlineContent = {
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag(ExpenseScreenTags.amount(expense.id)),
                )
            },
            supportingContent = if (expense.description.isNotBlank()) {
                {
                    Text(
                        expense.description,
                        modifier = Modifier.testTag(ExpenseScreenTags.description(expense.id)),
                    )
                }
            } else {
                null
            },
        )
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp),
        ) {
            TextButton(
                onClick = onEdit,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = editLabel }
                    .testTag(ExpenseScreenTags.edit(expense.id)),
            ) { Text(stringResource(R.string.edit_expense_action)) }
            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = deleteLabel }
                    .testTag(ExpenseScreenTags.delete(expense.id)),
            ) { Text(stringResource(R.string.delete_expense_action)) }
        }
        HorizontalDivider()
    }
}

@Composable
private fun EmptyTransactions() {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(vertical = 16.dp),
    ) {
        Text(stringResource(R.string.transactions_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.transactions_empty_body), style = MaterialTheme.typography.bodyMedium)
    }
}

@StringRes
private fun ExpenseMessage.textRes(): Int = when (this) {
    ExpenseMessage.EXPENSE_SAVED -> R.string.message_saved
    ExpenseMessage.SAVE_FAILED -> R.string.message_save_failed
    ExpenseMessage.CHANGES_SAVED -> R.string.message_changes_saved
    ExpenseMessage.UPDATE_FAILED -> R.string.message_update_failed
    ExpenseMessage.EXPENSE_DELETED -> R.string.message_deleted
    ExpenseMessage.DELETE_FAILED -> R.string.message_delete_failed
    ExpenseMessage.EXPENSE_NOT_FOUND -> R.string.message_not_found
}

@Preview(showBackground = true)
@Composable
private fun ExpenseScreenPreview() {
    val today = CalendarDate(2026, 11, 28)
    MoneyTrackerTheme {
        ExpenseScreen(
            form = ExpenseFormState(amountText = "125.50", category = ExpenseCategory.FOOD, date = today),
            list = ExpenseListState.Loaded(
                listOf(
                    Expense(
                        id = 1,
                        amount = 12_550,
                        category = ExpenseCategory.FOOD,
                        description = "Lunch",
                        transactionDate = today,
                        createdAt = 0,
                    ),
                ),
            ),
            today = today,
            onAmountChange = {},
            onCategorySelect = {},
            onDescriptionChange = {},
            onDateSelect = {},
            onSave = {},
            onEdit = {},
            onDelete = {},
        )
    }
}
