package com.yatha.moneytracker.ui.expense

import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.AmountError
import com.yatha.moneytracker.domain.time.CalendarDate

/**
 * The fields of an expense form. Used both for adding a new expense and for editing an
 * existing one (see [EditExpenseState]). Owned by [ExpenseViewModel].
 *
 * @property amountText Exactly what the user typed; parsed only when saving.
 * @property category `null` until the user picks one. Picking is required.
 * @property date The transaction date; defaults to today for a new expense.
 * @property dateChosen Add form only: `true` once the user picked a date in the date picker, even
 *   if they picked today. While it is `false` the date is only a default, and it moves to the new
 *   today when the app returns to the foreground on a later day (D-019). Always `false` on the
 *   edit form, whose date belongs to the expense.
 * @property isSaving `true` while a save is in progress. Inputs and buttons are disabled.
 */
data class ExpenseFormState(
    val amountText: String = "",
    val category: ExpenseCategory? = null,
    val description: String = "",
    val date: CalendarDate,
    val dateChosen: Boolean = false,
    val errors: ExpenseFormErrors = ExpenseFormErrors(),
    val isSaving: Boolean = false,
)

/** Validation problems in the form; all `null`/`false` means no errors are shown. */
data class ExpenseFormErrors(
    val amount: AmountError? = null,
    val categoryMissing: Boolean = false,
    val dateInFuture: Boolean = false,
    val descriptionTooLong: Boolean = false,
) {
    val hasAny: Boolean
        get() = amount != null || categoryMissing || dateInFuture || descriptionTooLong
}

/**
 * An existing expense being edited. While this is non-null the edit screen is shown instead
 * of the main screen; the add form keeps its own, separate state.
 *
 * @property original The expense as it was when editing started. Its `id` and `createdAt` are
 *   kept when the changes are saved.
 * @property form The editable fields, validated with the same rules as the add form.
 */
data class EditExpenseState(
    val original: Expense,
    val form: ExpenseFormState,
)

/**
 * An expense the user asked to delete; the confirmation dialog is shown while this is non-null.
 *
 * @property isDeleting `true` once the user confirmed and the delete is running. The dialog's
 *   buttons are disabled so the request cannot be sent twice.
 */
data class DeleteExpenseState(
    val expense: Expense,
    val isDeleting: Boolean = false,
)

/** One-off feedback to show (in a snackbar), then clear via [ExpenseViewModel.onMessageShown]. */
enum class ExpenseMessage {
    EXPENSE_SAVED,
    SAVE_FAILED,
    CHANGES_SAVED,
    UPDATE_FAILED,
    EXPENSE_DELETED,
    DELETE_FAILED,

    /** Editing or deleting found no stored expense with that id (e.g. it was already deleted). */
    EXPENSE_NOT_FOUND,
}

/** The transaction list below the form. */
sealed interface ExpenseListState {
    data object Loading : ExpenseListState

    /** Newest transaction first, as ordered by the repository. */
    data class Loaded(val expenses: List<Expense>) : ExpenseListState

    data object Error : ExpenseListState
}
