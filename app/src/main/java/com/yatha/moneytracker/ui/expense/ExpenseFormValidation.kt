package com.yatha.moneytracker.ui.expense

import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.AmountParseResult
import com.yatha.moneytracker.domain.money.RupeeAmountParser
import com.yatha.moneytracker.domain.time.CalendarDate

/** Longest description accepted (after trimming surrounding whitespace). */
const val MAX_DESCRIPTION_LENGTH = 200

/** Result of [validateExpenseForm]. */
sealed interface ExpenseFormValidation {
    /** All fields are valid; values are ready to build an `Expense`. */
    data class Valid(
        val amountPaise: Long,
        val category: ExpenseCategory,
        val description: String,
        val date: CalendarDate,
    ) : ExpenseFormValidation

    data class Invalid(val errors: ExpenseFormErrors) : ExpenseFormValidation
}

/**
 * The latest date a form may hold: [today], or, when editing, the later of today and the
 * expense's own date ([existingDate]).
 *
 * Both the date picker and [ExpenseViewModel]'s validation use this, so the picker never offers a
 * date that saving would reject. The existing date stays allowed so that an expense dated today
 * can still be edited after the phone moves to a time zone where today is the day before.
 */
fun latestAllowedDate(today: CalendarDate, existingDate: CalendarDate?): CalendarDate =
    if (existingDate != null && existingDate > today) existingDate else today

/**
 * Checks every field of [form] at once, so the user sees all problems together.
 *
 * Rules:
 * - Amount: see [RupeeAmountParser].
 * - Category: required.
 * - Description: optional; trimmed; at most [MAX_DESCRIPTION_LENGTH] characters.
 * - Date: [latestDate] or earlier; see [latestAllowedDate].
 */
fun validateExpenseForm(form: ExpenseFormState, latestDate: CalendarDate): ExpenseFormValidation {
    val amountResult = RupeeAmountParser.parse(form.amountText)
    val description = form.description.trim()

    val errors = ExpenseFormErrors(
        amount = (amountResult as? AmountParseResult.Invalid)?.error,
        categoryMissing = form.category == null,
        dateInFuture = form.date > latestDate,
        descriptionTooLong = description.length > MAX_DESCRIPTION_LENGTH,
    )
    if (errors.hasAny) return ExpenseFormValidation.Invalid(errors)

    return ExpenseFormValidation.Valid(
        amountPaise = (amountResult as AmountParseResult.Valid).paise,
        category = requireNotNull(form.category),
        description = description,
        date = form.date,
    )
}
