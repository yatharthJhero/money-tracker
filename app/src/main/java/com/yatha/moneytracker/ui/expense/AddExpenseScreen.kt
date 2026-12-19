package com.yatha.moneytracker.ui.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.theme.AppSpacing

/** Dedicated expense-entry surface. Closing it keeps the SavedStateHandle-backed draft. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(
    form: ExpenseFormState,
    today: CalendarDate,
    onAmountChange: (String) -> Unit,
    onCategorySelect: (ExpenseCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onDateSelect: (CalendarDate) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onDatePickerOpen: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.testTag(AppExpenseTags.ADD_SCREEN),
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    TextButton(onClick = onClose, enabled = !form.isSaving) {
                        Text(stringResource(R.string.action_back))
                    }
                },
                title = {
                    Text(
                        stringResource(R.string.add_expense_title),
                        modifier = Modifier.semantics { heading() },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(AppSpacing.large),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.large),
        ) {
            Text(
                text = stringResource(R.string.add_expense_draft_helper),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}

object AppExpenseTags {
    const val ADD_SCREEN = "add_expense_screen"
}
