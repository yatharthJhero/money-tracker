package com.yatha.moneytracker.ui.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme

/**
 * Full-screen form for changing an existing expense. Holds no business logic of its own.
 *
 * Shown by [ExpenseRoute] in place of the main screen while [ExpenseViewModel.editState] is
 * set; system Back is handled there and behaves like Cancel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExpenseScreen(
    state: EditExpenseState,
    today: CalendarDate,
    onAmountChange: (String) -> Unit,
    onCategorySelect: (ExpenseCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onDateSelect: (CalendarDate) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onDatePickerOpen: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val form = state.form
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.edit_expense_title),
                        modifier = Modifier.semantics { heading() },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag(ExpenseScreenTags.EDIT_SCREEN),
        ) {
            ExpenseFormFields(
                form = form,
                today = today,
                onAmountChange = onAmountChange,
                onCategorySelect = onCategorySelect,
                onDescriptionChange = onDescriptionChange,
                onDateSelect = onDateSelect,
                onDatePickerOpen = onDatePickerOpen,
                existingDate = state.original.transactionDate,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !form.isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(ExpenseScreenTags.CANCEL_EDIT),
                ) { Text(stringResource(R.string.action_cancel)) }
                SubmitButton(
                    label = stringResource(R.string.save_changes),
                    busyLabel = stringResource(R.string.saving_expense),
                    isBusy = form.isSaving,
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(ExpenseScreenTags.SAVE_CHANGES),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EditExpenseScreenPreview() {
    val date = CalendarDate(2026, 11, 28)
    val expense = Expense(
        id = 1,
        amount = 12_550,
        category = ExpenseCategory.FOOD,
        description = "Lunch",
        transactionDate = date,
        createdAt = 0,
    )
    MoneyTrackerTheme {
        EditExpenseScreen(
            state = EditExpenseState(
                original = expense,
                form = ExpenseFormState(
                    amountText = "125.50",
                    category = ExpenseCategory.FOOD,
                    description = "Lunch",
                    date = date,
                ),
            ),
            today = date,
            onAmountChange = {},
            onCategorySelect = {},
            onDescriptionChange = {},
            onDateSelect = {},
            onSave = {},
            onCancel = {},
        )
    }
}
