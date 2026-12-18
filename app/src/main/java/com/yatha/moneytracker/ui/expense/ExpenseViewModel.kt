package com.yatha.moneytracker.ui.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

/**
 * State holder for the add-expense form, the transaction list, editing and deleting.
 *
 * The add form, the edit form and the delete confirmation each have their own state, so
 * opening or cancelling an edit never changes what the user has typed into the add form.
 *
 * Transaction dates are [CalendarDate]s and never depend on a time zone. The time zone is
 * used for one thing only: finding today's local date, which is the add form's default and the
 * latest date that can be chosen.
 *
 * **Process death (D-018).** The add form and an open edit screen are copied into
 * [savedStateHandle] after every change and restored from it when Android recreates the
 * ViewModel. Nothing is saved, edited or deleted automatically after a restore, and a delete
 * confirmation is never restored. See [ExpenseSavedState] for exactly what is kept.
 *
 * @param savedStateHandle Where unsaved input is kept across process death. The default, an empty
 *   handle, restores nothing.
 * @param clock Current time in epoch milliseconds; replaceable in tests.
 * @param timeZone The time zone that defines "today"; replaceable in tests.
 */
class ExpenseViewModel(
    private val repository: ExpenseRepository,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = TimeZone::getDefault,
) : ViewModel() {

    private val savedState = ExpenseSavedState(savedStateHandle)
    private val todayState = MutableStateFlow(CalendarDate.of(clock(), timeZone()))
    private val form = MutableStateFlow(restoredAddForm())
    private val edit = MutableStateFlow(savedState.restoreEdit())
    private val pendingDelete = MutableStateFlow<DeleteExpenseState?>(null)
    private val messages = MutableStateFlow<ExpenseMessage?>(null)

    /**
     * The add form. This is a plain `MutableStateFlow` updated synchronously, which keeps text
     * fields responsive while typing.
     */
    val formState: StateFlow<ExpenseFormState> = form.asStateFlow()

    /** The expense being edited, or `null` when the main screen is shown. */
    val editState: StateFlow<EditExpenseState?> = edit.asStateFlow()

    /** The expense waiting for delete confirmation, or `null` when no dialog is shown. */
    val deleteState: StateFlow<DeleteExpenseState?> = pendingDelete.asStateFlow()

    /** Feedback to show once; call [onMessageShown] after showing it. */
    val message: StateFlow<ExpenseMessage?> = messages.asStateFlow()

    /**
     * Today's date as last read by [refreshToday] or by a save. The date picker uses it as its
     * latest selectable date, through [latestAllowedDate], like validation does.
     */
    val today: StateFlow<CalendarDate> = todayState.asStateFlow()

    /** Saved expenses, newest first. Updates automatically whenever the database changes. */
    val listState: StateFlow<ExpenseListState> = repository.observeExpenses()
        .map<List<Expense>, ExpenseListState> { ExpenseListState.Loaded(it) }
        .catch { emit(ExpenseListState.Error) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ExpenseListState.Loading,
        )

    init {
        savedState.addSaveInProgress?.let(::checkInterruptedSave)
        edit.value?.let { checkRestoredEdit(it.original.id) }
    }

    /** Call after the current [message] has been shown to the user. */
    fun onMessageShown() {
        messages.value = null
    }

    /**
     * Reads today's date again from the clock and time zone. [ExpenseRoute] calls this whenever
     * the app returns to the foreground, and the date fields call it when the date picker opens
     * (D-019).
     *
     * If the user has not chosen a date, the add form's date moves to the new today, for example
     * the next morning or after a time-zone change. It is not changed if the user chose a date
     * (even today's), or while a save is running. The edit form is never changed: its date
     * belongs to the expense. Nothing runs at midnight itself, so the date never changes while
     * the user is looking at it.
     */
    fun refreshToday() {
        val newToday = readToday()
        val current = form.value
        if (!current.dateChosen && !current.isSaving && current.date != newToday) {
            updateForm { it.withDate(newToday) }
        }
    }

    // --- Add form ---

    fun onAmountChange(text: String) = updateForm { it.withAmountText(text) }

    fun onCategorySelect(category: ExpenseCategory) = updateForm { it.withCategory(category) }

    fun onDescriptionChange(text: String) = updateForm { it.withDescription(text) }

    /** A date picked by the user. It is kept until the expense is saved (see [refreshToday]). */
    fun onDateSelect(date: CalendarDate) = updateForm { it.withDate(date).copy(dateChosen = true) }

    /**
     * Validates the add form and, if valid, saves a new expense.
     *
     * - Calls made while a save is already running are ignored (no duplicate expenses).
     * - On success the form is reset and [ExpenseMessage.EXPENSE_SAVED] is reported.
     * - On failure everything the user typed is kept and [ExpenseMessage.SAVE_FAILED] is
     *   reported, so they can retry.
     */
    fun saveExpense() {
        val current = form.value
        if (current.isSaving) return

        val valid = when (val result = validateExpenseForm(current, latestAllowedDate(readToday(), null))) {
            is ExpenseFormValidation.Invalid -> {
                updateForm { it.copy(errors = result.errors) }
                return
            }
            is ExpenseFormValidation.Valid -> result
        }

        // Set synchronously, before launching, so a second tap sees isSaving = true.
        updateForm { it.copy(isSaving = true, errors = ExpenseFormErrors()) }
        // Recorded until the save finishes; after process death it identifies this save.
        val createdAt = clock()
        savedState.addSaveInProgress = createdAt

        viewModelScope.launch {
            val outcome = runWrite {
                repository.addExpense(
                    Expense(
                        id = ExpenseRepository.NEW_EXPENSE_ID,
                        amount = valid.amountPaise,
                        currencyCode = Expense.DEFAULT_CURRENCY_CODE,
                        category = valid.category,
                        description = valid.description,
                        transactionDate = valid.date,
                        createdAt = createdAt,
                    ),
                )
                true
            }

            savedState.addSaveInProgress = null
            if (outcome == WriteOutcome.DONE) {
                resetAddForm()
                messages.value = ExpenseMessage.EXPENSE_SAVED
            } else {
                updateForm { it.copy(isSaving = false) }
                messages.value = ExpenseMessage.SAVE_FAILED
            }
        }
    }

    // --- Editing ---

    /**
     * Opens the edit screen with [expense]'s current values. The add form is not changed.
     * Ignored while another edit is open.
     */
    fun startEdit(expense: Expense) {
        if (edit.value != null) return
        setEdit(
            EditExpenseState(
                original = expense,
                form = ExpenseFormState(
                    amountText = MoneyFormatter.formatForInput(expense.amount),
                    category = expense.category,
                    description = expense.description,
                    date = expense.transactionDate,
                ),
            ),
        )
    }

    fun onEditAmountChange(text: String) = updateEditForm { it.withAmountText(text) }

    fun onEditCategorySelect(category: ExpenseCategory) = updateEditForm { it.withCategory(category) }

    fun onEditDescriptionChange(text: String) = updateEditForm { it.withDescription(text) }

    fun onEditDateSelect(date: CalendarDate) = updateEditForm { it.withDate(date) }

    /** Closes the edit screen without saving. Ignored while the changes are being saved. */
    fun cancelEdit() {
        if (edit.value?.form?.isSaving == true) return
        setEdit(null)
    }

    /**
     * Validates the edit form and, if valid, updates the existing expense in place.
     *
     * - The expense keeps its `id` and `createdAt`; no new record is inserted.
     * - If the date was not changed, the original `transactionTimestamp` is kept exactly. A
     *   changed date also sets it to 12:00 UTC on the new date ([Expense.withTransactionDate]).
     * - Calls made while a save is already running are ignored.
     * - Success closes the edit screen and reports [ExpenseMessage.CHANGES_SAVED].
     * - If the expense no longer exists, the edit screen closes and
     *   [ExpenseMessage.EXPENSE_NOT_FOUND] is reported.
     * - On failure the edit screen stays open with the user's changes, and
     *   [ExpenseMessage.UPDATE_FAILED] is reported.
     */
    fun saveEdit() {
        val current = edit.value ?: return
        if (current.form.isSaving) return

        val latestDate = latestAllowedDate(readToday(), current.original.transactionDate)
        val valid = when (val result = validateExpenseForm(current.form, latestDate)) {
            is ExpenseFormValidation.Invalid -> {
                updateEditForm { it.copy(errors = result.errors) }
                return
            }
            is ExpenseFormValidation.Valid -> result
        }

        val updated = current.original
            .copy(amount = valid.amountPaise, category = valid.category, description = valid.description)
            .withTransactionDate(valid.date)

        updateEditForm { it.copy(isSaving = true, errors = ExpenseFormErrors()) }

        viewModelScope.launch {
            when (runWrite { repository.updateExpense(updated) }) {
                WriteOutcome.DONE -> {
                    setEdit(null)
                    messages.value = ExpenseMessage.CHANGES_SAVED
                }
                WriteOutcome.NOT_FOUND -> {
                    setEdit(null)
                    messages.value = ExpenseMessage.EXPENSE_NOT_FOUND
                }
                WriteOutcome.FAILED -> {
                    updateEditForm { it.copy(isSaving = false) }
                    messages.value = ExpenseMessage.UPDATE_FAILED
                }
            }
        }
    }

    // --- Deleting ---

    /** Asks the user to confirm deleting [expense]. Nothing is deleted yet. */
    fun requestDelete(expense: Expense) {
        if (pendingDelete.value?.isDeleting == true) return
        pendingDelete.value = DeleteExpenseState(expense)
    }

    /** Closes the confirmation without deleting. Ignored once the delete is running. */
    fun cancelDelete() {
        if (pendingDelete.value?.isDeleting == true) return
        pendingDelete.value = null
    }

    /**
     * Permanently deletes the expense awaiting confirmation, and only that expense.
     *
     * Repeated calls while the delete is running are ignored. When it finishes, the dialog
     * closes and [ExpenseMessage.EXPENSE_DELETED], [ExpenseMessage.EXPENSE_NOT_FOUND] or
     * [ExpenseMessage.DELETE_FAILED] is reported.
     */
    fun confirmDelete() {
        val current = pendingDelete.value ?: return
        if (current.isDeleting) return
        pendingDelete.value = current.copy(isDeleting = true)

        viewModelScope.launch {
            val outcome = runWrite { repository.deleteExpense(current.expense.id) }
            pendingDelete.value = null
            messages.value = when (outcome) {
                WriteOutcome.DONE -> ExpenseMessage.EXPENSE_DELETED
                WriteOutcome.NOT_FOUND -> ExpenseMessage.EXPENSE_NOT_FOUND
                WriteOutcome.FAILED -> ExpenseMessage.DELETE_FAILED
            }
        }
    }

    // --- Restoring after process death ---

    /**
     * The add form as it was before process death, or an empty one. If a save was running at
     * the time, the form stays busy until [checkInterruptedSave] has looked at the database.
     */
    private fun restoredAddForm(): ExpenseFormState {
        val restored = savedState.restoreAddForm(todayState.value) ?: return emptyForm()
        return restored.copy(isSaving = savedState.addSaveInProgress != null)
    }

    /**
     * The process died while the add form was being saved, so the insert may or may not have
     * been committed. The save is never repeated: the database is only read.
     * - The expense is stored: the form is cleared, as after a normal save, so saving again
     *   cannot create a duplicate.
     * - It is not stored, or the check fails: the input is given back, and the user decides
     *   whether to save it.
     */
    private fun checkInterruptedSave(createdAt: Long) {
        viewModelScope.launch {
            val alreadySaved = try {
                repository.hasExpenseCreatedAt(createdAt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            savedState.addSaveInProgress = null
            if (alreadySaved) {
                resetAddForm()
                messages.value = ExpenseMessage.EXPENSE_SAVED
            } else {
                updateForm { it.copy(isSaving = false) }
            }
        }
    }

    /**
     * An edit screen came back after process death. If its expense has been deleted since, the
     * screen closes with [ExpenseMessage.EXPENSE_NOT_FOUND]. Otherwise the stored expense
     * replaces the saved copy as the original, and the user's changes are kept. If the read
     * fails, the screen stays as it is; saving would report any problem.
     */
    private fun checkRestoredEdit(id: Long) {
        viewModelScope.launch {
            val stored = try {
                repository.getExpense(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            val current = edit.value
            // The user may already have cancelled, or started saving, which reports for itself.
            if (current == null || current.original.id != id || current.form.isSaving) return@launch
            if (stored == null) {
                setEdit(null)
                messages.value = ExpenseMessage.EXPENSE_NOT_FOUND
            } else if (stored != current.original) {
                setEdit(current.copy(original = stored))
            }
        }
    }

    // --- Helpers ---

    /** Changes the add form and copies it to the saved state. */
    private fun updateForm(transform: (ExpenseFormState) -> ExpenseFormState) {
        form.update(transform)
        savedState.saveAddForm(form.value)
    }

    private fun resetAddForm() {
        form.value = emptyForm()
        savedState.clearAddForm()
    }

    /** Opens, replaces or (with `null`) closes the edit screen, and the saved copy with it. */
    private fun setEdit(state: EditExpenseState?) {
        edit.value = state
        if (state == null) savedState.clearEdit() else savedState.saveEdit(state)
    }

    private fun updateEditForm(transform: (ExpenseFormState) -> ExpenseFormState) {
        edit.update { state -> state?.copy(form = transform(state.form)) }
        edit.value?.let(savedState::saveEdit)
    }

    /** Today's date in the device's (or the test's) time zone. Also publishes it as [today]. */
    private fun readToday(): CalendarDate = CalendarDate.of(clock(), timeZone()).also { todayState.value = it }

    private fun emptyForm() = ExpenseFormState(date = readToday())

    private enum class WriteOutcome { DONE, NOT_FOUND, FAILED }

    /**
     * Runs a database write. [write] returns `false` when the target row does not exist.
     * Exceptions are not logged, because log output could expose financial details; the UI
     * tells the user instead.
     */
    private suspend fun runWrite(write: suspend () -> Boolean): WriteOutcome = try {
        if (write()) WriteOutcome.DONE else WriteOutcome.NOT_FOUND
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        WriteOutcome.FAILED
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /**
         * Manual wiring; no dependency-injection framework (see docs/ARCHITECTURE.md). The
         * [SavedStateHandle] comes from the activity's saved instance state.
         */
        fun factory(repository: ExpenseRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExpenseViewModel(repository, createSavedStateHandle()) }
        }
    }
}

// Field changes shared by the add and edit forms. Each clears only that field's error.

private fun ExpenseFormState.withAmountText(text: String) =
    copy(amountText = text, errors = errors.copy(amount = null))

private fun ExpenseFormState.withCategory(category: ExpenseCategory) =
    copy(category = category, errors = errors.copy(categoryMissing = false))

private fun ExpenseFormState.withDescription(text: String) =
    copy(description = text, errors = errors.copy(descriptionTooLong = false))

private fun ExpenseFormState.withDate(date: CalendarDate) =
    copy(date = date, errors = errors.copy(dateInFuture = false))
