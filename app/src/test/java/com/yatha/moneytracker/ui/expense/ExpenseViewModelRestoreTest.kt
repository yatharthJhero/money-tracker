package com.yatha.moneytracker.ui.expense

import androidx.lifecycle.SavedStateHandle
import com.yatha.moneytracker.data.local.ExpenseEntity
import com.yatha.moneytracker.data.local.toDomain
import com.yatha.moneytracker.data.local.toEntity
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.AmountError
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.testing.FakeExpenseDao
import com.yatha.moneytracker.testing.IST
import com.yatha.moneytracker.testing.MainDispatcherRule
import com.yatha.moneytracker.testing.millisAt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Unsaved input after Android stops the app's process in the background (D-018).
 *
 * Process death is simulated the way Android does it: the values in the [SavedStateHandle] at that
 * moment are copied ([afterProcessDeath]), and a new ViewModel is created from the copy. The
 * first ViewModel is simply abandoned, as its process would be.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseViewModelRestoreTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dao = FakeExpenseDao()
    private val handle = SavedStateHandle()

    /** 28 Nov 2026, 10:15 in India. Tests may move it. */
    private var now = millisAt(IST, 2026, 11, 28, 10, 15)
    private val today = nov(28)

    private fun nov(day: Int) = CalendarDate(2026, 11, day)

    private fun createViewModel(savedState: SavedStateHandle = handle) =
        ExpenseViewModel(ExpenseRepository(dao), savedState, clock = { now }, timeZone = { IST })

    /** What Android keeps when it stops the process: a copy of the saved values at that moment. */
    private fun SavedStateHandle.afterProcessDeath() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private fun ExpenseViewModel.fillAddForm(
        amount: String = "125.50",
        category: ExpenseCategory = ExpenseCategory.FOOD,
        description: String = "Lunch",
    ) {
        onAmountChange(amount)
        onCategorySelect(category)
        onDescriptionChange(description)
    }

    private fun seedExpense(
        id: Long,
        amount: Long = 12_550L,
        date: CalendarDate = nov(20),
        transactionTimestamp: Long = millisAt(IST, 2026, 11, 20, 9, 30),
    ): Expense {
        val entity = ExpenseEntity(
            id = id,
            amountMinor = amount,
            currencyCode = "INR",
            category = ExpenseCategory.FOOD.name,
            description = "Lunch",
            transactionTimestamp = transactionTimestamp,
            transactionEpochDay = date.toEpochDay(),
            createdAt = millisAt(IST, 2026, 11, 20, 13, 5),
        )
        dao.seed(entity)
        return entity.toDomain()
    }

    // --- Add form ---

    @Test
    fun theAddForm_isRestored_withAChosenDate() {
        val viewModel = createViewModel()
        viewModel.fillAddForm(amount = "125.50", category = ExpenseCategory.HEALTH, description = "Medicine")
        viewModel.onDateSelect(nov(20))

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(
            ExpenseFormState(
                amountText = "125.50",
                category = ExpenseCategory.HEALTH,
                description = "Medicine",
                date = nov(20),
                dateChosen = true,
            ),
            restored.formState.value,
        )
        assertNull(restored.editState.value)
        assertNull(restored.deleteState.value)
        assertNull(restored.message.value)
        assertEquals("nothing saved by restoring", 0, dao.insertCallCount)
    }

    @Test
    fun aDefaultDate_isNotRestored_theNewTodayIsUsedInstead() {
        val viewModel = createViewModel()
        viewModel.onAmountChange("42")

        now = millisAt(IST, 2026, 11, 29, 8, 0) // the user comes back the next morning
        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(ExpenseFormState(amountText = "42", date = nov(29)), restored.formState.value)
    }

    @Test
    fun aChosenDate_isRestored_evenWhenItWasTodayAndADayHasPassed() {
        val viewModel = createViewModel()
        viewModel.onDateSelect(today) // picked deliberately, although it was also the default

        now = millisAt(IST, 2026, 11, 29, 8, 0)
        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(today, restored.formState.value.date)
        assertTrue(restored.formState.value.dateChosen)
    }

    @Test
    fun validationErrors_areNotRestored_theInputIs() {
        val viewModel = createViewModel()
        viewModel.onAmountChange("-5")
        viewModel.saveExpense()
        assertEquals(ExpenseFormErrors(amount = AmountError.NEGATIVE, categoryMissing = true), viewModel.formState.value.errors)

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(ExpenseFormState(amountText = "-5", date = today), restored.formState.value)
    }

    @Test
    fun afterASuccessfulSave_nothingIsRestored() {
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.onDateSelect(nov(20))
        viewModel.saveExpense()

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(ExpenseFormState(date = today), restored.formState.value)
        assertNull("no repeated success message", restored.message.value)
        assertEquals("saved state is empty", emptySet<String>(), handle.keys())
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun afterAFailedSave_theInputIsRestored_readyToRetry() {
        dao.nextInsertFailure = IllegalStateException("disk full")
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.saveExpense()
        assertEquals(ExpenseMessage.SAVE_FAILED, viewModel.message.value)

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(ExpenseFormState(amountText = "125.50", category = ExpenseCategory.FOOD, description = "Lunch", date = today), restored.formState.value)
        assertTrue("no save was in progress, so nothing to check", dao.existsArguments.isEmpty())
    }

    // --- A save that was running when the process died ---

    @Test
    fun aSaveThatFinishedJustBeforeProcessDeath_isNotSavedTwice() = runTest {
        val writeFinished = CompletableDeferred<Unit>()
        dao.insertGate = writeFinished
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.saveExpense()
        // Android keeps the saved state while the write is still running...
        val saved = handle.afterProcessDeath()
        // ...and the write then commits before the process is stopped.
        writeFinished.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, dao.rowCount)

        val restored = createViewModel(saved)

        assertEquals("the form is cleared, as after any save", ExpenseFormState(date = today), restored.formState.value)
        assertEquals(ExpenseMessage.EXPENSE_SAVED, restored.message.value)
        assertEquals(listOf(dao.insertArguments.single().createdAt), dao.existsArguments)
        restored.saveExpense() // the form is empty now, so this cannot add a second copy
        assertEquals("insert calls", 1, dao.insertCallCount)
        assertEquals("stored rows", 1, dao.rowCount)
    }

    @Test
    fun aSaveThatDidNotFinish_givesTheInputBack_withoutSavingItAgain() {
        dao.insertGate = CompletableDeferred() // never completes: the process died first
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.onDateSelect(nov(20))
        viewModel.saveExpense()

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(
            ExpenseFormState(amountText = "125.50", category = ExpenseCategory.FOOD, description = "Lunch", date = nov(20), dateChosen = true),
            restored.formState.value,
        )
        assertEquals("only the interrupted attempt; nothing replayed", 1, dao.insertCallCount)
        assertEquals(0, dao.rowCount)
        assertNull(restored.message.value)

        // The user decides to save it.
        dao.insertGate = null
        restored.saveExpense()
        assertEquals(ExpenseMessage.EXPENSE_SAVED, restored.message.value)
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun whileTheInterruptedSaveIsChecked_theFormIsBusy_andCannotBeSavedOrChanged() = runTest {
        dao.insertGate = CompletableDeferred()
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.saveExpense()
        val saved = handle.afterProcessDeath()
        dao.insertGate = null
        val checkFinished = CompletableDeferred<Unit>()
        dao.readGate = checkFinished

        val restored = createViewModel(saved)
        assertTrue(restored.formState.value.isSaving)
        restored.saveExpense()
        now = millisAt(IST, 2026, 11, 29, 8, 0)
        restored.refreshToday()

        assertEquals("no second insert", 1, dao.insertCallCount)
        assertEquals(today, restored.formState.value.date)

        checkFinished.complete(Unit)
        advanceUntilIdle()
        assertFalse(restored.formState.value.isSaving)
        assertEquals("125.50", restored.formState.value.amountText)
        assertEquals(0, dao.rowCount)
    }

    @Test
    fun ifTheCheckFails_theInputIsGivenBack() {
        dao.insertGate = CompletableDeferred()
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.saveExpense()
        dao.nextReadFailure = IllegalStateException("disk I/O error")

        val restored = createViewModel(handle.afterProcessDeath())

        assertFalse(restored.formState.value.isSaving)
        assertEquals("125.50", restored.formState.value.amountText)
        assertEquals(1, dao.insertCallCount)
    }

    @Test
    fun anOlderExpense_isNotMistakenForTheInterruptedSave() {
        seedExpense(id = 1) // created on 20 Nov
        dao.insertGate = CompletableDeferred()
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.saveExpense()

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(listOf(now), dao.existsArguments) // the createdAt of the interrupted save
        assertEquals("125.50", restored.formState.value.amountText)
        assertNull(restored.message.value)
    }

    // --- Edit screen ---

    @Test
    fun anOpenEditScreen_isRestored_withItsChanges_andTheUnfinishedAddForm() {
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()
        viewModel.fillAddForm(amount = "42", category = ExpenseCategory.RENT, description = "Half done")
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("99.90")
        viewModel.onEditCategorySelect(ExpenseCategory.TRANSPORT)
        viewModel.onEditDescriptionChange("Auto")
        viewModel.onEditDateSelect(nov(19))
        val addForm = viewModel.formState.value
        val editing = viewModel.editState.value

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals(editing, restored.editState.value)
        assertEquals(addForm, restored.formState.value)
        assertEquals("nothing written by restoring", 0, dao.updateArguments.size)
    }

    @Test
    fun aRestoredEdit_updatesTheSameRecord_keepingIdCreatedAtAndTimestamp() {
        val expense = seedExpense(id = 7, transactionTimestamp = millisAt(IST, 2026, 11, 20, 9, 30))
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("10")

        val saved = handle.afterProcessDeath()
        val restored = createViewModel(saved)
        restored.saveEdit()

        assertEquals(listOf(expense.copy(amount = 1_000L).toEntity()), dao.updateArguments)
        assertEquals(0, dao.insertCallCount)
        assertNull(restored.editState.value)
        assertEquals(ExpenseMessage.CHANGES_SAVED, restored.message.value)
        assertTrue("edit no longer saved", saved.keys().none { it.startsWith("edit_") })
    }

    @Test
    fun aRestoredEdit_whoseExpenseWasDeleted_closes_andReportsNotFound() {
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("10")
        dao.removeRow(expense.id) // e.g. deleted just before the process died

        val saved = handle.afterProcessDeath()
        val restored = createViewModel(saved)

        assertNull(restored.editState.value)
        assertEquals(ExpenseMessage.EXPENSE_NOT_FOUND, restored.message.value)
        assertEquals(0, dao.updateArguments.size)
        assertEquals(0, dao.insertCallCount)
        // It does not come back after another process death either.
        assertNull(createViewModel(saved.afterProcessDeath()).editState.value)
    }

    @Test
    fun aRestoredEdit_usesTheStoredExpenseAsItsOriginal() {
        // The edit was saved just after Android had kept the saved state.
        val expense = seedExpense(id = 7, date = nov(20))
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditDateSelect(nov(19))
        val saved = handle.afterProcessDeath()
        viewModel.saveEdit()
        val stored = dao.rows.single().toDomain()
        assertEquals(nov(19), stored.transactionDate)

        val restored = createViewModel(saved)

        assertEquals(stored, restored.editState.value?.original)
        assertEquals(nov(19), restored.editState.value?.form?.date)
        restored.saveEdit() // saving again writes the same values to the same record
        assertEquals(stored.toEntity(), dao.rows.single())
        assertEquals(0, dao.insertCallCount)
    }

    @Test
    fun ifTheStoredExpenseCannotBeRead_theRestoredEditStaysOpen() {
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("10")
        dao.nextReadFailure = IllegalStateException("disk I/O error")

        val restored = createViewModel(handle.afterProcessDeath())

        assertEquals("10", restored.editState.value?.form?.amountText)
        assertNull(restored.message.value)
    }

    @Test
    fun cancellingOrSavingAnEdit_clearsItsSavedCopy() {
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()

        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("1")
        viewModel.cancelEdit()
        assertNull(createViewModel(handle.afterProcessDeath()).editState.value)

        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("2")
        viewModel.saveEdit()
        assertNull(createViewModel(handle.afterProcessDeath()).editState.value)
        assertTrue(handle.keys().none { it.startsWith("edit_") })
    }

    // --- Delete ---

    @Test
    fun aDeleteConfirmation_isNotRestored() {
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()
        viewModel.requestDelete(expense)

        val restored = createViewModel(handle.afterProcessDeath())

        assertNull(restored.deleteState.value)
        assertEquals(0, dao.deleteArguments.size)
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun aDeleteThatWasRunning_isNotRepeated() {
        dao.deleteGate = CompletableDeferred() // the process dies before it finishes
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()
        viewModel.requestDelete(expense)
        viewModel.confirmDelete()

        val restored = createViewModel(handle.afterProcessDeath())

        assertNull(restored.deleteState.value)
        assertEquals("only the interrupted attempt", listOf(expense.id), dao.deleteArguments)
        assertNull(restored.message.value)
    }

    // --- What is stored ---

    @Test
    fun onlyPlainValuesAreStored_andNothingAboutDeleting() {
        dao.insertGate = CompletableDeferred()
        val expense = seedExpense(id = 7)
        val viewModel = createViewModel()
        viewModel.fillAddForm()
        viewModel.onDateSelect(nov(20))
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("10")
        viewModel.requestDelete(expense)
        viewModel.saveExpense()

        val values = handle.keys().associateWith { handle.get<Any?>(it) }

        assertEquals(ExpenseSavedState.ADD_FORM_KEYS.size + ExpenseSavedState.EDIT_KEYS.size + 1, values.size)
        values.forEach { (key, value) ->
            assertTrue("$key = $value", value == null || value is String || value is Long || value is Boolean)
        }
        assertTrue(values.keys.none { "delete" in it })
    }

    @Test
    fun veryLongPastedText_isStoredShortened_andStaysInvalid() {
        val viewModel = createViewModel()
        val pasted = "x".repeat(50_000)
        viewModel.onAmountChange("9".repeat(50_000))
        viewModel.onDescriptionChange(pasted)
        viewModel.onCategorySelect(ExpenseCategory.OTHER)
        assertEquals("the screen keeps all of it", pasted, viewModel.formState.value.description)

        val restored = createViewModel(handle.afterProcessDeath())
        val form = restored.formState.value
        assertEquals(ExpenseSavedState.MAX_STORED_TEXT_LENGTH, form.description.length)
        assertEquals(ExpenseSavedState.MAX_STORED_TEXT_LENGTH, form.amountText.length)

        restored.saveExpense()
        assertEquals(AmountError.TOO_LARGE, restored.formState.value.errors.amount)
        assertTrue(restored.formState.value.errors.descriptionTooLong)
        assertEquals(0, dao.insertCallCount)
    }

    @Test
    fun unreadableSavedValues_areIgnored() {
        val saved = SavedStateHandle(
            mapOf(
                ExpenseSavedState.ADD_AMOUNT to "42",
                ExpenseSavedState.ADD_CATEGORY to "NOT_A_CATEGORY",
                ExpenseSavedState.ADD_EPOCH_DAY to "not a number",
                ExpenseSavedState.ADD_DATE_CHOSEN to true,
                ExpenseSavedState.EDIT_ID to 5L, // the rest of the edit screen is missing
                ExpenseSavedState.EDIT_AMOUNT to "10",
            ),
        )

        val restored = createViewModel(saved)

        assertEquals(ExpenseFormState(amountText = "42", date = today), restored.formState.value)
        assertNull(restored.editState.value)
        assertTrue("unreadable edit removed", saved.keys().none { it.startsWith("edit_") })
    }
}
