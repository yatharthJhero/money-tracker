package com.yatha.moneytracker.ui.expense

import androidx.lifecycle.SavedStateHandle
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate

/**
 * Keeps unsaved form input in a [SavedStateHandle], so that it survives Android stopping the
 * app's process while it is in the background (docs/DECISIONS.md D-018).
 *
 * Only `String`, `Long`, `Boolean` and `null` values are stored: never an [Expense], a database
 * object or a repository. The values stay on the device; Android keeps them for the app's task
 * and discards them when the task is closed.
 *
 * Stored:
 * - The add form: amount text, category, description, date, and whether the user chose the date.
 * - While an expense is being edited: that expense as it was loaded (so the edit screen can come
 *   back at once), and the edit form's fields.
 * - While a new expense is being saved: the `createdAt` time of that save, so that after process
 *   death the app can check whether the save finished (see [ExpenseViewModel]).
 *
 * Not stored: validation errors, `isSaving`, messages, and the delete confirmation. A
 * destructive confirmation should never reappear by itself.
 */
internal class ExpenseSavedState(private val handle: SavedStateHandle) {

    // --- Add form ---

    fun saveAddForm(form: ExpenseFormState) {
        handle[ADD_AMOUNT] = form.amountText.take(MAX_STORED_TEXT_LENGTH)
        handle[ADD_CATEGORY] = form.category?.name
        handle[ADD_DESCRIPTION] = form.description.take(MAX_STORED_TEXT_LENGTH)
        handle[ADD_EPOCH_DAY] = form.date.toEpochDay()
        handle[ADD_DATE_CHOSEN] = form.dateChosen
    }

    fun clearAddForm() {
        ADD_FORM_KEYS.forEach { handle.remove<Any?>(it) }
    }

    /**
     * The saved add form, or `null` if none was saved. Its date is the saved one only if the user
     * had chosen it; otherwise it is [today], the default for a new expense. Values that cannot be
     * read (for example a category that no longer exists) are left empty instead.
     */
    fun restoreAddForm(today: CalendarDate): ExpenseFormState? {
        if (ADD_FORM_KEYS.none { handle.contains(it) }) return null
        val chosenDate = if (read<Boolean>(ADD_DATE_CHOSEN) == true) read<Long>(ADD_EPOCH_DAY)?.let(::dateOrNull) else null
        return ExpenseFormState(
            amountText = read<String>(ADD_AMOUNT).orEmpty(),
            category = read<String>(ADD_CATEGORY)?.let(::categoryOrNull),
            description = read<String>(ADD_DESCRIPTION).orEmpty(),
            date = chosenDate ?: today,
            dateChosen = chosenDate != null,
        )
    }

    /** `createdAt` of a new expense whose save had started but not finished; `null` if none. */
    var addSaveInProgress: Long?
        get() = read<Long>(ADD_SAVE_CREATED_AT)
        set(value) {
            if (value == null) handle.remove<Any?>(ADD_SAVE_CREATED_AT) else handle[ADD_SAVE_CREATED_AT] = value
        }

    // --- Edit form ---

    fun saveEdit(state: EditExpenseState) {
        val original = state.original
        handle[EDIT_ID] = original.id
        handle[EDIT_ORIGINAL_AMOUNT] = original.amount
        handle[EDIT_ORIGINAL_CURRENCY] = original.currencyCode
        handle[EDIT_ORIGINAL_CATEGORY] = original.category.name
        handle[EDIT_ORIGINAL_DESCRIPTION] = original.description
        handle[EDIT_ORIGINAL_EPOCH_DAY] = original.transactionDate.toEpochDay()
        handle[EDIT_ORIGINAL_TIMESTAMP] = original.transactionTimestamp
        handle[EDIT_ORIGINAL_CREATED_AT] = original.createdAt
        handle[EDIT_AMOUNT] = state.form.amountText.take(MAX_STORED_TEXT_LENGTH)
        handle[EDIT_CATEGORY] = state.form.category?.name
        handle[EDIT_DESCRIPTION] = state.form.description.take(MAX_STORED_TEXT_LENGTH)
        handle[EDIT_EPOCH_DAY] = state.form.date.toEpochDay()
    }

    fun clearEdit() {
        EDIT_KEYS.forEach { handle.remove<Any?>(it) }
    }

    /**
     * The saved edit screen, or `null` if none was saved or it cannot be read. An unreadable one
     * is cleared, so the main screen is shown instead.
     */
    fun restoreEdit(): EditExpenseState? {
        if (!handle.contains(EDIT_ID)) return null
        val restored = readEdit()
        if (restored == null) clearEdit()
        return restored
    }

    private fun readEdit(): EditExpenseState? {
        val original = Expense(
            id = read<Long>(EDIT_ID) ?: return null,
            amount = read<Long>(EDIT_ORIGINAL_AMOUNT)?.takeIf { it > 0 } ?: return null,
            currencyCode = read<String>(EDIT_ORIGINAL_CURRENCY) ?: return null,
            category = read<String>(EDIT_ORIGINAL_CATEGORY)?.let(::categoryOrNull) ?: return null,
            description = read<String>(EDIT_ORIGINAL_DESCRIPTION) ?: return null,
            transactionDate = read<Long>(EDIT_ORIGINAL_EPOCH_DAY)?.let(::dateOrNull) ?: return null,
            transactionTimestamp = read<Long>(EDIT_ORIGINAL_TIMESTAMP) ?: return null,
            createdAt = read<Long>(EDIT_ORIGINAL_CREATED_AT) ?: return null,
        )
        return EditExpenseState(
            original = original,
            form = ExpenseFormState(
                amountText = read<String>(EDIT_AMOUNT).orEmpty(),
                category = read<String>(EDIT_CATEGORY)?.let(::categoryOrNull),
                description = read<String>(EDIT_DESCRIPTION).orEmpty(),
                date = read<Long>(EDIT_EPOCH_DAY)?.let(::dateOrNull) ?: return null,
            ),
        )
    }

    /** Reads [key] only if it holds a [T]; anything else counts as missing. */
    private inline fun <reified T> read(key: String): T? = handle.get<Any?>(key) as? T

    private fun dateOrNull(epochDay: Long): CalendarDate? =
        try {
            CalendarDate.ofEpochDay(epochDay)
        } catch (e: IllegalArgumentException) {
            null
        }

    private fun categoryOrNull(name: String): ExpenseCategory? = ExpenseCategory.entries.firstOrNull { it.name == name }

    internal companion object {
        /**
         * Longer text is stored cut to this length. Valid input is far shorter (an amount has at
         * most 14 characters, a description 200), and the limit keeps pasted text from making the
         * saved state larger than Android allows, which would crash the app when it is stopped.
         */
        const val MAX_STORED_TEXT_LENGTH = 1_000

        const val ADD_AMOUNT = "add_amount"
        const val ADD_CATEGORY = "add_category"
        const val ADD_DESCRIPTION = "add_description"
        const val ADD_EPOCH_DAY = "add_epoch_day"
        const val ADD_DATE_CHOSEN = "add_date_chosen"
        const val ADD_SAVE_CREATED_AT = "add_save_created_at"

        const val EDIT_ID = "edit_id"
        const val EDIT_ORIGINAL_AMOUNT = "edit_original_amount"
        const val EDIT_ORIGINAL_CURRENCY = "edit_original_currency"
        const val EDIT_ORIGINAL_CATEGORY = "edit_original_category"
        const val EDIT_ORIGINAL_DESCRIPTION = "edit_original_description"
        const val EDIT_ORIGINAL_EPOCH_DAY = "edit_original_epoch_day"
        const val EDIT_ORIGINAL_TIMESTAMP = "edit_original_timestamp"
        const val EDIT_ORIGINAL_CREATED_AT = "edit_original_created_at"
        const val EDIT_AMOUNT = "edit_amount"
        const val EDIT_CATEGORY = "edit_category"
        const val EDIT_DESCRIPTION = "edit_description"
        const val EDIT_EPOCH_DAY = "edit_epoch_day"

        val ADD_FORM_KEYS = listOf(ADD_AMOUNT, ADD_CATEGORY, ADD_DESCRIPTION, ADD_EPOCH_DAY, ADD_DATE_CHOSEN)

        val EDIT_KEYS = listOf(
            EDIT_ID, EDIT_ORIGINAL_AMOUNT, EDIT_ORIGINAL_CURRENCY, EDIT_ORIGINAL_CATEGORY,
            EDIT_ORIGINAL_DESCRIPTION, EDIT_ORIGINAL_EPOCH_DAY, EDIT_ORIGINAL_TIMESTAMP,
            EDIT_ORIGINAL_CREATED_AT, EDIT_AMOUNT, EDIT_CATEGORY, EDIT_DESCRIPTION, EDIT_EPOCH_DAY,
        )
    }
}
