package com.yatha.moneytracker.ui.expense

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.AmountError
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.money.RupeeAmountParser
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarDateFormatter

/**
 * The input fields shared by the add and edit forms: amount, category, description and date,
 * with their validation messages. Buttons are supplied by the caller.
 *
 * @param today Today's date from [ExpenseViewModel.today]. With [existingDate] it sets the latest
 *   date the picker offers ([latestAllowedDate]), the same limit that saving checks.
 * @param onDatePickerOpen Called when the user opens the date picker, before it is shown, so
 *   [today] can be read again ([ExpenseViewModel.refreshToday]).
 * @param existingDate When editing, the expense's current date. The date picker keeps it
 *   selectable even if it is after today in the current time zone.
 */
@Composable
internal fun ExpenseFormFields(
    form: ExpenseFormState,
    today: CalendarDate,
    onAmountChange: (String) -> Unit,
    onCategorySelect: (ExpenseCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onDateSelect: (CalendarDate) -> Unit,
    modifier: Modifier = Modifier,
    onDatePickerOpen: () -> Unit = {},
    existingDate: CalendarDate? = null,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val enabled = !form.isSaving
    val errorColor = MaterialTheme.colorScheme.error

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        val amountError = form.errors.amount?.let { amountErrorText(it) }
        OutlinedTextField(
            value = form.amountText,
            onValueChange = onAmountChange,
            label = { Text(stringResource(R.string.amount_label)) },
            prefix = { Text(stringResource(R.string.amount_prefix)) },
            placeholder = { Text(stringResource(R.string.amount_placeholder)) },
            supportingText = { Text(amountError ?: stringResource(R.string.amount_helper)) },
            isError = amountError != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            singleLine = true,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ExpenseScreenTags.AMOUNT),
        )

        val categoryLabel = stringResource(R.string.category_label)
        Text(categoryLabel, style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .selectableGroup()
                .semantics { contentDescription = categoryLabel }
                .testTag(ExpenseScreenTags.CATEGORY_GROUP),
        ) {
            ExpenseCategory.entries.forEach { category ->
                FilterChip(
                    selected = form.category == category,
                    onClick = { onCategorySelect(category) },
                    label = { Text(stringResource(category.labelRes())) },
                    enabled = enabled,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics { role = Role.RadioButton }
                        .testTag(ExpenseScreenTags.category(category)),
                )
            }
        }
        if (form.errors.categoryMissing) {
            val categoryError = stringResource(R.string.error_category_missing)
            Text(
                text = categoryError,
                color = errorColor,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        error(categoryError)
                    }
                    .testTag(ExpenseScreenTags.CATEGORY_ERROR),
            )
        }

        OutlinedTextField(
            value = form.description,
            onValueChange = onDescriptionChange,
            label = { Text(stringResource(R.string.description_label)) },
            supportingText = {
                Text(
                    if (form.errors.descriptionTooLong) {
                        stringResource(R.string.error_description_too_long, MAX_DESCRIPTION_LENGTH)
                    } else {
                        stringResource(
                            R.string.description_counter,
                            form.description.trim().length,
                            MAX_DESCRIPTION_LENGTH,
                        )
                    },
                )
            },
            isError = form.errors.descriptionTooLong,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            singleLine = false,
            maxLines = 3,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ExpenseScreenTags.DESCRIPTION),
        )

        val dateText = remember(form.date) { CalendarDateFormatter.format(form.date) }
        OutlinedButton(
            onClick = {
                onDatePickerOpen()
                showDatePicker = true
            },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(ExpenseScreenTags.DATE),
        ) {
            Text(stringResource(R.string.date_button, dateText))
        }
        if (form.errors.dateInFuture) {
            val dateError = stringResource(R.string.error_date_in_future)
            Text(
                text = dateError,
                color = errorColor,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        error(dateError)
                    }
                    .testTag(ExpenseScreenTags.DATE_ERROR),
            )
        }
    }

    if (showDatePicker) {
        TransactionDatePickerDialog(
            initialDate = form.date,
            latestDate = latestAllowedDate(today, existingDate),
            onConfirm = {
                onDateSelect(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

/** A full-width button that shows a progress indicator and [busyLabel] while [isBusy]. */
@Composable
internal fun SubmitButton(
    label: String,
    busyLabel: String,
    isBusy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = !isBusy,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
            Spacer(Modifier.width(8.dp))
            Text(busyLabel)
        } else {
            Text(label)
        }
    }
}

/**
 * Material 3's date picker. It works in UTC: each date is 00:00 UTC of that day, in epoch
 * milliseconds. Its values are only ever read as UTC dates ([CalendarDate.ofUtcMillis]), never in
 * the device's time zone, so no time zone can move the chosen date to another day.
 *
 * Dates after [latestDate] cannot be selected. It comes from [latestAllowedDate], like the limit
 * that saving checks, so the picker never offers a date that would be rejected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDatePickerDialog(
    initialDate: CalendarDate,
    latestDate: CalendarDate,
    onConfirm: (CalendarDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectableDates = remember(latestDate) { NotAfter(latestDate) }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.toUtcMidnightMillis(),
        selectableDates = selectableDates,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = pickerState.selectedDateMillis
                    if (selected != null) onConfirm(CalendarDate.ofUtcMillis(selected)) else onDismiss()
                },
            ) { Text(stringResource(R.string.date_picker_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.date_picker_cancel)) }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

/** Allows [latest] and every earlier date. Comparisons use UTC dates only (see above). */
@OptIn(ExperimentalMaterial3Api::class)
internal class NotAfter(private val latest: CalendarDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = CalendarDate.ofUtcMillis(utcTimeMillis) <= latest

    override fun isSelectableYear(year: Int): Boolean = year <= latest.year
}

@Composable
private fun amountErrorText(error: AmountError): String = when (error) {
    AmountError.EMPTY -> stringResource(R.string.error_amount_empty)
    AmountError.MALFORMED -> stringResource(R.string.error_amount_malformed)
    AmountError.NEGATIVE -> stringResource(R.string.error_amount_negative)
    AmountError.ZERO -> stringResource(R.string.error_amount_zero)
    AmountError.TOO_MANY_DECIMAL_PLACES -> stringResource(R.string.error_amount_too_many_decimals)
    AmountError.TOO_LARGE -> stringResource(
        R.string.error_amount_too_large,
        MoneyFormatter.format(RupeeAmountParser.MAX_AMOUNT_PAISE, Expense.DEFAULT_CURRENCY_CODE),
    )
}

/** Display label for a category. Exhaustive, so adding a category forces adding a label. */
@StringRes
fun ExpenseCategory.labelRes(): Int = when (this) {
    ExpenseCategory.FOOD -> R.string.category_food
    ExpenseCategory.GROCERIES -> R.string.category_groceries
    ExpenseCategory.TRANSPORT -> R.string.category_transport
    ExpenseCategory.SHOPPING -> R.string.category_shopping
    ExpenseCategory.EDUCATION -> R.string.category_education
    ExpenseCategory.HEALTH -> R.string.category_health
    ExpenseCategory.ENTERTAINMENT -> R.string.category_entertainment
    ExpenseCategory.UTILITIES -> R.string.category_utilities
    ExpenseCategory.RENT -> R.string.category_rent
    ExpenseCategory.OTHER -> R.string.category_other
}
