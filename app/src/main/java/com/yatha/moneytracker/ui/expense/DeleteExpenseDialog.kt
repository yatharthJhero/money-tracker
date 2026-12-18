package com.yatha.moneytracker.ui.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarDateFormatter

/**
 * Asks the user to confirm permanently deleting one expense, showing its amount, category,
 * date and description so they can check it is the right one.
 *
 * While the delete is running, both buttons are disabled and the dialog cannot be dismissed.
 */
@Composable
fun DeleteExpenseDialog(
    state: DeleteExpenseState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val expense = state.expense
    val enabled = !state.isDeleting
    val dateText = remember(expense.transactionDate) { CalendarDateFormatter.format(expense.transactionDate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.delete_dialog_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag(ExpenseScreenTags.DELETE_DETAILS),
            ) {
                Text(
                    text = MoneyFormatter.format(expense.amount, expense.currencyCode),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(expense.category.labelRes()), style = MaterialTheme.typography.bodyLarge)
                Text(dateText, style = MaterialTheme.typography.bodyMedium)
                if (expense.description.isNotBlank()) {
                    Text(
                        text = expense.description,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    text = stringResource(R.string.delete_dialog_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = enabled,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag(ExpenseScreenTags.CONFIRM_DELETE),
            ) {
                Text(stringResource(if (state.isDeleting) R.string.deleting_expense else R.string.delete_expense_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = enabled,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag(ExpenseScreenTags.CANCEL_DELETE),
            ) { Text(stringResource(R.string.action_cancel)) }
        },
        properties = DialogProperties(dismissOnBackPress = enabled, dismissOnClickOutside = enabled),
        modifier = Modifier.testTag(ExpenseScreenTags.DELETE_DIALOG),
    )
}
