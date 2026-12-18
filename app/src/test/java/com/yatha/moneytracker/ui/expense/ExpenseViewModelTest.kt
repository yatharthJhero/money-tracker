package com.yatha.moneytracker.ui.expense

import com.yatha.moneytracker.data.local.ExpenseEntity
import com.yatha.moneytracker.data.local.toDomain
import com.yatha.moneytracker.data.local.toEntity
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.AmountError
import com.yatha.moneytracker.domain.money.RupeeAmountParser
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.testing.FakeExpenseDao
import com.yatha.moneytracker.testing.IST
import com.yatha.moneytracker.testing.UTC
import com.yatha.moneytracker.testing.MainDispatcherRule
import com.yatha.moneytracker.testing.millisAt
import com.yatha.moneytracker.testing.schemaV1StoredMillis
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dao = FakeExpenseDao()

    /** "Now" for the ViewModel's clock: 28 Nov 2026, 10:15 in India. Tests may move it. */
    private var now = millisAt(IST, 2026, 11, 28, 10, 15)
    private val today = CalendarDate(2026, 11, 28)

    private fun createViewModel() = ExpenseViewModel(
        repository = ExpenseRepository(dao),
        clock = { now },
        timeZone = { IST },
    )

    private fun ExpenseViewModel.fillValidForm(
        amount: String = "125.50",
        category: ExpenseCategory = ExpenseCategory.FOOD,
        description: String = "Lunch",
    ) {
        onAmountChange(amount)
        onCategorySelect(category)
        onDescriptionChange(description)
    }

    /** `listState` only loads while someone collects it, like the UI does. */
    private fun TestScope.subscribeToList(viewModel: ExpenseViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.listState.collect {} }
    }

    private fun nov(day: Int) = CalendarDate(2026, 11, day)

    private fun storedEntity(id: Long, day: Int) = ExpenseEntity(
        id = id,
        amountMinor = 1_000L * id,
        currencyCode = "INR",
        category = "FOOD",
        description = "",
        transactionTimestamp = schemaV1StoredMillis(nov(day), IST),
        transactionEpochDay = nov(day).toEpochDay(),
        createdAt = millisAt(IST, 2026, 11, day, 12),
    )

    // --- Initial state and the transaction list ---

    @Test
    fun initialForm_isEmpty_andDefaultsToToday() {
        assertEquals(ExpenseFormState(date = today), createViewModel().formState.value)
    }

    @Test
    fun listState_isLoadingUntilCollected_thenShowsStoredExpensesNewestFirst() = runTest {
        dao.seed(storedEntity(id = 1, day = 26), storedEntity(id = 2, day = 27), storedEntity(id = 3, day = 25))
        val viewModel = createViewModel()

        assertEquals(ExpenseListState.Loading, viewModel.listState.value)
        subscribeToList(viewModel)

        val loaded = viewModel.listState.value as ExpenseListState.Loaded
        assertEquals(listOf(2L, 1L, 3L), loaded.expenses.map { it.id })
    }

    @Test
    fun listState_isEmpty_whenNothingIsStored() = runTest {
        val viewModel = createViewModel()
        subscribeToList(viewModel)

        assertEquals(ExpenseListState.Loaded(emptyList()), viewModel.listState.value)
    }

    @Test
    fun listState_reportsError_whenLoadingFails() = runTest {
        dao.observeFailure = IllegalStateException("Unknown expense category")
        val viewModel = createViewModel()
        subscribeToList(viewModel)

        assertEquals(ExpenseListState.Error, viewModel.listState.value)
    }

    // --- Validation ---

    @Test
    fun savingAnEmptyForm_showsErrors_andSavesNothing() {
        val viewModel = createViewModel()

        viewModel.saveExpense()

        val form = viewModel.formState.value
        assertEquals(ExpenseFormErrors(amount = AmountError.EMPTY, categoryMissing = true), form.errors)
        assertFalse(form.isSaving)
        assertNull(viewModel.message.value)
        assertEquals(0, dao.insertCallCount)
    }

    @Test
    fun invalidAmount_isReported_andTheTypedTextIsKept() {
        val viewModel = createViewModel()
        viewModel.fillValidForm(amount = "12.345")

        viewModel.saveExpense()

        assertEquals(AmountError.TOO_MANY_DECIMAL_PLACES, viewModel.formState.value.errors.amount)
        assertEquals("12.345", viewModel.formState.value.amountText)
        assertEquals(0, dao.insertCallCount)
    }

    @Test
    fun everyKindOfInvalidAmount_isRejected_andNoRecordIsCreated() = runTest {
        val viewModel = createViewModel()
        subscribeToList(viewModel)
        viewModel.fillValidForm()

        mapOf(
            // Negative values
            "-1" to AmountError.NEGATIVE,
            "-0.01" to AmountError.NEGATIVE,
            "-125.50" to AmountError.NEGATIVE,
            // Malformed input
            "abc" to AmountError.MALFORMED,
            "1,000" to AmountError.MALFORMED,
            "1e3" to AmountError.MALFORMED,
            "+5" to AmountError.MALFORMED,
            "₹100" to AmountError.MALFORMED,
            "." to AmountError.MALFORMED,
            "1.2.3" to AmountError.MALFORMED,
            // Zero and blank
            "0" to AmountError.ZERO,
            "0.00" to AmountError.ZERO,
            "   " to AmountError.EMPTY,
            // Excessive decimal places
            "1.005" to AmountError.TOO_MANY_DECIMAL_PLACES,
            "0.001" to AmountError.TOO_MANY_DECIMAL_PLACES,
            // Above the maximum, including values that would overflow a Long
            "1000000000" to AmountError.TOO_LARGE,
            "92233720368547758.08" to AmountError.TOO_LARGE,
            "9".repeat(100) to AmountError.TOO_LARGE,
        ).forEach { (text, expectedError) ->
            viewModel.onAmountChange(text)
            viewModel.saveExpense()

            val form = viewModel.formState.value
            assertEquals("error for \"$text\"", expectedError, form.errors.amount)
            assertEquals("typed text kept for \"$text\"", text, form.amountText)
            assertFalse("not saving after \"$text\"", form.isSaving)
            assertNull("no message after \"$text\"", viewModel.message.value)
        }

        assertEquals("insert calls", 0, dao.insertCallCount)
        assertEquals("stored rows", 0, dao.rowCount)
        assertEquals(ExpenseListState.Loaded(emptyList()), viewModel.listState.value)
    }

    @Test
    fun futureDate_isReported() {
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.onDateSelect(CalendarDate(2026, 11, 29))

        viewModel.saveExpense()

        assertTrue(viewModel.formState.value.errors.dateInFuture)
        assertEquals(0, dao.insertCallCount)
    }

    @Test
    fun tooLongDescription_isReported() {
        val viewModel = createViewModel()
        viewModel.fillValidForm(description = "x".repeat(MAX_DESCRIPTION_LENGTH + 1))

        viewModel.saveExpense()

        assertTrue(viewModel.formState.value.errors.descriptionTooLong)
        assertEquals(0, dao.insertCallCount)
    }

    @Test
    fun editingAField_clearsOnlyThatFieldsError() {
        val viewModel = createViewModel()
        viewModel.saveExpense()

        viewModel.onAmountChange("5")
        assertNull(viewModel.formState.value.errors.amount)
        assertTrue(viewModel.formState.value.errors.categoryMissing)

        viewModel.onCategorySelect(ExpenseCategory.RENT)
        assertFalse(viewModel.formState.value.errors.hasAny)
    }

    // --- Saving ---

    @Test
    fun successfulSave_storesANewExpense_withIdZeroForTheDatabaseToReplace() {
        val viewModel = createViewModel()
        viewModel.fillValidForm(amount = "125.50", category = ExpenseCategory.HEALTH, description = "  Medicine  ")
        viewModel.onDateSelect(CalendarDate(2026, 11, 20))

        viewModel.saveExpense()

        assertEquals(
            ExpenseEntity(
                id = 0L,
                amountMinor = 12_550L,
                currencyCode = "INR",
                category = "HEALTH",
                description = "Medicine",
                transactionTimestamp = millisAt(UTC, 2026, 11, 20, 12), // 12:00 UTC on the chosen date
                createdAt = now,
                transactionEpochDay = nov(20).toEpochDay(),
            ),
            dao.insertArguments.single(),
        )
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun successfulSave_clearsTheForm_andReportsSaved() {
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.onDateSelect(CalendarDate(2026, 11, 20))

        viewModel.saveExpense()

        assertEquals(ExpenseFormState(date = today), viewModel.formState.value)
        assertEquals(ExpenseMessage.EXPENSE_SAVED, viewModel.message.value)
    }

    @Test
    fun successfulSave_appearsInTheTransactionList() = runTest {
        val viewModel = createViewModel()
        subscribeToList(viewModel)
        assertEquals(ExpenseListState.Loaded(emptyList()), viewModel.listState.value)

        viewModel.fillValidForm(amount = "125.50")
        viewModel.saveExpense()

        val expenses = (viewModel.listState.value as ExpenseListState.Loaded).expenses
        assertEquals(1, expenses.size)
        assertEquals(1L, expenses.single().id)
        assertEquals(12_550L, expenses.single().amount)
    }

    @Test
    fun whileSaving_theFormIsBusy_andRepeatedSavesAreIgnored() = runTest {
        val writeFinished = CompletableDeferred<Unit>()
        dao.insertGate = writeFinished
        val viewModel = createViewModel()
        viewModel.fillValidForm()

        viewModel.saveExpense()
        assertTrue(viewModel.formState.value.isSaving)
        viewModel.saveExpense()
        viewModel.saveExpense()
        assertEquals(1, dao.insertCallCount)

        writeFinished.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.formState.value.isSaving)
        assertEquals(ExpenseMessage.EXPENSE_SAVED, viewModel.message.value)
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun failedSave_keepsTheInput_reportsFailure_andAllowsRetry() {
        dao.nextInsertFailure = IllegalStateException("disk full")
        val viewModel = createViewModel()
        viewModel.fillValidForm(amount = "125.50", category = ExpenseCategory.FOOD, description = "Lunch")
        viewModel.onDateSelect(CalendarDate(2026, 11, 20))

        viewModel.saveExpense()

        assertEquals(
            ExpenseFormState(
                amountText = "125.50",
                category = ExpenseCategory.FOOD,
                description = "Lunch",
                date = CalendarDate(2026, 11, 20),
                dateChosen = true,
                isSaving = false,
            ),
            viewModel.formState.value,
        )
        assertEquals(ExpenseMessage.SAVE_FAILED, viewModel.message.value)
        assertEquals(0, dao.rowCount)

        viewModel.onMessageShown()
        viewModel.saveExpense()

        assertEquals(ExpenseMessage.EXPENSE_SAVED, viewModel.message.value)
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun onMessageShown_clearsTheMessage() {
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.saveExpense()

        viewModel.onMessageShown()

        assertNull(viewModel.message.value)
    }

    @Test
    fun afterSavingPastMidnight_theFormDefaultsToTheNewToday() {
        now = millisAt(IST, 2026, 11, 28, 23, 58)
        val viewModel = createViewModel()
        viewModel.fillValidForm()

        now = millisAt(IST, 2026, 11, 29, 0, 5)
        viewModel.saveExpense()

        assertEquals(1, dao.rowCount)
        assertEquals(nov(28).toEpochDay(), dao.insertArguments.single().transactionEpochDay)
        assertEquals(CalendarDate(2026, 11, 29), viewModel.formState.value.date)
    }

    // --- Editing ---

    /**
     * Stores an expense directly in the fake database and returns it as the UI would see it. By
     * default its timestamp is a version-1 value (12:00 IST), as in a migrated row.
     */
    private fun seedExpense(
        id: Long,
        amount: Long = 12_550L,
        category: ExpenseCategory = ExpenseCategory.FOOD,
        description: String = "Lunch",
        date: CalendarDate = nov(20),
        transactionTimestamp: Long = schemaV1StoredMillis(date, IST),
        createdAt: Long = millisAt(IST, 2026, 11, 20, 13, 5),
    ): Expense {
        val entity = ExpenseEntity(
            id = id,
            amountMinor = amount,
            currencyCode = "INR",
            category = category.name,
            description = description,
            transactionTimestamp = transactionTimestamp,
            transactionEpochDay = date.toEpochDay(),
            createdAt = createdAt,
        )
        dao.seed(entity)
        return entity.toDomain()
    }

    private fun ExpenseViewModel.listedIds(): List<Long> =
        (listState.value as ExpenseListState.Loaded).expenses.map { it.id }

    @Test
    fun startEdit_prefillsTheEditForm_andLeavesTheAddFormAlone() {
        val viewModel = createViewModel()
        viewModel.onAmountChange("42") // an unfinished new expense
        val addFormBefore = viewModel.formState.value
        val expense = seedExpense(id = 5, amount = 12_550L, category = ExpenseCategory.HEALTH, description = "Medicine")

        viewModel.startEdit(expense)

        assertEquals(
            EditExpenseState(
                original = expense,
                form = ExpenseFormState(
                    amountText = "125.50",
                    category = ExpenseCategory.HEALTH,
                    description = "Medicine",
                    date = CalendarDate(2026, 11, 20),
                ),
            ),
            viewModel.editState.value,
        )
        assertEquals(addFormBefore, viewModel.formState.value)
    }

    @Test
    fun startEdit_showsWholeRupeesWithoutDecimals() {
        val viewModel = createViewModel()

        viewModel.startEdit(seedExpense(id = 1, amount = 10_000L))

        assertEquals("100", viewModel.editState.value?.form?.amountText)
    }

    @Test
    fun editingWithoutChanges_restoresAndSavesTheExactOriginalAmount() {
        mapOf(
            1L to "0.01",
            10L to "0.10",
            4_950L to "49.50",
            10_000L to "100",
            19_999L to "199.99",
            10_000_000L to "100000",
            10_000_001L to "100000.01",
            RupeeAmountParser.MAX_AMOUNT_PAISE to "999999999.99",
        ).entries.forEachIndexed { index, (paise, expectedText) ->
            val expense = seedExpense(id = index + 1L, amount = paise)
            val viewModel = createViewModel()

            viewModel.startEdit(expense)
            assertEquals("edit text for $paise", expectedText, viewModel.editState.value?.form?.amountText)
            viewModel.saveEdit()

            assertEquals("saved paise for $paise", paise, dao.updateArguments.last().amountMinor)
            assertEquals(expense.toEntity(), dao.updateArguments.last())
            assertEquals(ExpenseMessage.CHANGES_SAVED, viewModel.message.value)
        }
    }

    @Test
    fun startEdit_whileAnotherEditIsOpen_isIgnored() {
        val first = seedExpense(id = 1)
        val second = seedExpense(id = 2)
        val viewModel = createViewModel()
        viewModel.startEdit(first)
        viewModel.onEditAmountChange("7")

        viewModel.startEdit(second)

        assertEquals(first, viewModel.editState.value?.original)
        assertEquals("7", viewModel.editState.value?.form?.amountText)
    }

    @Test
    fun saveEdit_updatesTheSameRecord_keepingIdAndCreatedAt() = runTest {
        val viewModel = createViewModel()
        subscribeToList(viewModel)
        val other = seedExpense(id = 1, amount = 5_000L, description = "Other")
        val expense = seedExpense(id = 2)
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("99.90")
        viewModel.onEditCategorySelect(ExpenseCategory.TRANSPORT)
        viewModel.onEditDescriptionChange("  Auto  ")

        viewModel.saveEdit()

        val expected = expense.copy(amount = 9_990L, category = ExpenseCategory.TRANSPORT, description = "Auto")
        assertEquals(listOf(expected.toEntity()), dao.updateArguments)
        assertEquals("no insert", 0, dao.insertCallCount)
        assertEquals(2, dao.rowCount)
        val listed = (viewModel.listState.value as ExpenseListState.Loaded).expenses
        assertEquals(expected, listed.single { it.id == 2L })
        assertEquals(other, listed.single { it.id == 1L })
        assertNull(viewModel.editState.value)
        assertEquals(ExpenseMessage.CHANGES_SAVED, viewModel.message.value)
    }

    @Test
    fun saveEdit_withTheDateUnchanged_keepsTheDateAndTheOriginalTimestamp() {
        val original = seedExpense(id = 1, date = nov(20), transactionTimestamp = millisAt(IST, 2026, 11, 20, 9, 30))
        val viewModel = createViewModel()
        viewModel.startEdit(original)
        viewModel.onEditAmountChange("1")

        viewModel.saveEdit()

        assertEquals(nov(20).toEpochDay(), dao.updateArguments.single().transactionEpochDay)
        assertEquals(millisAt(IST, 2026, 11, 20, 9, 30), dao.updateArguments.single().transactionTimestamp)
    }

    @Test
    fun saveEdit_withANewDate_storesThatDate_andReordersTheList() = runTest {
        val viewModel = createViewModel()
        subscribeToList(viewModel)
        seedExpense(id = 1, date = nov(26))
        val older = seedExpense(id = 2, date = nov(20))
        seedExpense(id = 3, date = nov(24))
        assertEquals(listOf(1L, 3L, 2L), viewModel.listedIds())

        viewModel.startEdit(older)
        viewModel.onEditDateSelect(CalendarDate(2026, 11, 27))
        viewModel.saveEdit()

        assertEquals(nov(27).toEpochDay(), dao.updateArguments.single().transactionEpochDay)
        assertEquals(nov(27).toUtcNoonMillis(), dao.updateArguments.single().transactionTimestamp)
        assertEquals(listOf(2L, 1L, 3L), viewModel.listedIds())

        // Moving it back to the oldest date moves it to the end again.
        viewModel.startEdit(dao.rows.single { it.id == 2L }.toDomain())
        viewModel.onEditDateSelect(CalendarDate(2026, 11, 1))
        viewModel.saveEdit()

        assertEquals(listOf(1L, 3L, 2L), viewModel.listedIds())
    }

    @Test
    fun saveEdit_withInvalidInput_showsErrors_keepsTheInput_andWritesNothing() {
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("-5")
        viewModel.onEditDescriptionChange("x".repeat(MAX_DESCRIPTION_LENGTH + 1))
        viewModel.onEditDateSelect(CalendarDate(2026, 11, 29))

        viewModel.saveEdit()

        val edit = requireNotNull(viewModel.editState.value)
        assertEquals(
            ExpenseFormErrors(amount = AmountError.NEGATIVE, dateInFuture = true, descriptionTooLong = true),
            edit.form.errors,
        )
        assertEquals("-5", edit.form.amountText)
        assertFalse(edit.form.isSaving)
        assertEquals(0, dao.updateArguments.size)
        assertEquals(expense.toEntity(), dao.rows.single())
        assertNull(viewModel.message.value)
    }

    @Test
    fun saveEdit_rejectsTheSameInvalidAmountsAsTheAddForm() {
        val viewModel = createViewModel()
        viewModel.startEdit(seedExpense(id = 1))

        mapOf(
            "" to AmountError.EMPTY,
            "abc" to AmountError.MALFORMED,
            "0" to AmountError.ZERO,
            "1.005" to AmountError.TOO_MANY_DECIMAL_PLACES,
            "1000000000" to AmountError.TOO_LARGE,
        ).forEach { (text, error) ->
            viewModel.onEditAmountChange(text)
            viewModel.saveEdit()
            assertEquals("amount \"$text\"", error, viewModel.editState.value?.form?.errors?.amount)
        }
        assertEquals(0, dao.updateArguments.size)
    }

    @Test
    fun editFieldChanges_clearOnlyThatFieldsError() {
        val viewModel = createViewModel()
        viewModel.startEdit(seedExpense(id = 1))
        viewModel.onEditAmountChange("")
        viewModel.onEditDateSelect(CalendarDate(2026, 12, 25))
        viewModel.saveEdit()

        viewModel.onEditAmountChange("5")

        assertEquals(ExpenseFormErrors(dateInFuture = true), viewModel.editState.value?.form?.errors)
    }

    @Test
    fun whileSavingAnEdit_repeatedSavesAndCancelAreIgnored() = runTest {
        val writeFinished = CompletableDeferred<Unit>()
        dao.updateGate = writeFinished
        val viewModel = createViewModel()
        viewModel.startEdit(seedExpense(id = 1))
        viewModel.onEditAmountChange("10")

        viewModel.saveEdit()
        assertTrue(requireNotNull(viewModel.editState.value).form.isSaving)
        viewModel.saveEdit()
        viewModel.saveEdit()
        viewModel.cancelEdit()
        assertEquals(1, dao.updateArguments.size)
        assertNotNull("still editing while saving", viewModel.editState.value)

        writeFinished.complete(Unit)
        advanceUntilIdle()

        assertNull(viewModel.editState.value)
        assertEquals(ExpenseMessage.CHANGES_SAVED, viewModel.message.value)
        assertEquals(1_000L, dao.rows.single().amountMinor)
    }

    @Test
    fun failedEdit_keepsTheChanges_reportsFailure_andAllowsRetry() {
        dao.nextUpdateFailure = IllegalStateException("disk full")
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("10")

        viewModel.saveEdit()

        val edit = requireNotNull(viewModel.editState.value)
        assertEquals("10", edit.form.amountText)
        assertFalse(edit.form.isSaving)
        assertEquals(ExpenseMessage.UPDATE_FAILED, viewModel.message.value)
        assertEquals("stored expense unchanged", expense.toEntity(), dao.rows.single())

        viewModel.onMessageShown()
        viewModel.saveEdit()

        assertNull(viewModel.editState.value)
        assertEquals(ExpenseMessage.CHANGES_SAVED, viewModel.message.value)
        assertEquals(1_000L, dao.rows.single().amountMinor)
    }

    @Test
    fun editingAnExpenseThatNoLongerExists_closesTheEditor_reportsNotFound_andInsertsNothing() {
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        dao.removeRow(1) // e.g. deleted elsewhere while the editor was open
        viewModel.onEditAmountChange("10")

        viewModel.saveEdit()

        assertNull(viewModel.editState.value)
        assertEquals(ExpenseMessage.EXPENSE_NOT_FOUND, viewModel.message.value)
        assertEquals(0, dao.insertCallCount)
        assertEquals(0, dao.rowCount)
    }

    @Test
    fun cancelEdit_discardsTheChanges_andKeepsTheUnfinishedAddForm() {
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.fillValidForm(amount = "42", category = ExpenseCategory.RENT, description = "Half done")
        val addForm = viewModel.formState.value

        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("999")
        viewModel.onEditCategorySelect(ExpenseCategory.OTHER)
        viewModel.cancelEdit()

        assertNull(viewModel.editState.value)
        assertEquals(addForm, viewModel.formState.value)
        assertEquals(0, dao.updateArguments.size)
        assertEquals(expense.toEntity(), dao.rows.single())
        assertNull(viewModel.message.value)
    }

    @Test
    fun savingAnEdit_keepsTheUnfinishedAddForm() {
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.onAmountChange("42")
        viewModel.onDescriptionChange("Half done")
        val addForm = viewModel.formState.value

        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("999")
        viewModel.saveEdit()

        assertEquals(ExpenseMessage.CHANGES_SAVED, viewModel.message.value)
        assertEquals(addForm, viewModel.formState.value)
        assertEquals(0, dao.insertCallCount)
    }

    // --- Deleting ---

    @Test
    fun requestDelete_asksForConfirmation_withoutDeleting() {
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()

        viewModel.requestDelete(expense)

        assertEquals(DeleteExpenseState(expense), viewModel.deleteState.value)
        assertEquals(0, dao.deleteArguments.size)
        assertEquals(1, dao.rowCount)
    }

    @Test
    fun cancelDelete_closesTheConfirmation_andKeepsTheExpense() {
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.requestDelete(expense)

        viewModel.cancelDelete()

        assertNull(viewModel.deleteState.value)
        assertEquals(0, dao.deleteArguments.size)
        assertEquals(expense.toEntity(), dao.rows.single())
        assertNull(viewModel.message.value)
    }

    @Test
    fun confirmDelete_removesOnlyTheSelectedExpense_andReportsSuccess() = runTest {
        val viewModel = createViewModel()
        subscribeToList(viewModel)
        val first = seedExpense(id = 1, date = nov(21))
        val second = seedExpense(id = 2, date = nov(22))
        val third = seedExpense(id = 3, date = nov(23))
        viewModel.onAmountChange("42") // unfinished new expense

        viewModel.requestDelete(second)
        viewModel.confirmDelete()

        assertEquals(listOf(2L), dao.deleteArguments)
        assertEquals(listOf(first.toEntity(), third.toEntity()), dao.rows)
        assertEquals(listOf(3L, 1L), viewModel.listedIds())
        assertNull(viewModel.deleteState.value)
        assertEquals(ExpenseMessage.EXPENSE_DELETED, viewModel.message.value)
        assertEquals("42", viewModel.formState.value.amountText)
    }

    @Test
    fun whileDeleting_repeatedConfirmsAndCancelAreIgnored() = runTest {
        val deleteFinished = CompletableDeferred<Unit>()
        dao.deleteGate = deleteFinished
        val expense = seedExpense(id = 1)
        val other = seedExpense(id = 2)
        val viewModel = createViewModel()
        viewModel.requestDelete(expense)

        viewModel.confirmDelete()
        assertEquals(DeleteExpenseState(expense, isDeleting = true), viewModel.deleteState.value)
        viewModel.confirmDelete()
        viewModel.confirmDelete()
        viewModel.cancelDelete()
        viewModel.requestDelete(other)
        assertEquals(listOf(1L), dao.deleteArguments)
        assertEquals(DeleteExpenseState(expense, isDeleting = true), viewModel.deleteState.value)

        deleteFinished.complete(Unit)
        advanceUntilIdle()

        assertNull(viewModel.deleteState.value)
        assertEquals(ExpenseMessage.EXPENSE_DELETED, viewModel.message.value)
        assertEquals(listOf(other.toEntity()), dao.rows)
    }

    @Test
    fun failedDelete_keepsTheExpense_andReportsFailure() {
        dao.nextDeleteFailure = IllegalStateException("disk I/O error")
        val expense = seedExpense(id = 1)
        val viewModel = createViewModel()
        viewModel.requestDelete(expense)

        viewModel.confirmDelete()

        assertNull(viewModel.deleteState.value)
        assertEquals(ExpenseMessage.DELETE_FAILED, viewModel.message.value)
        assertEquals(expense.toEntity(), dao.rows.single())
    }

    @Test
    fun deletingAnExpenseThatNoLongerExists_reportsNotFound() {
        val expense = seedExpense(id = 1)
        val other = seedExpense(id = 2)
        val viewModel = createViewModel()
        viewModel.requestDelete(expense)
        dao.removeRow(1)

        viewModel.confirmDelete()

        assertNull(viewModel.deleteState.value)
        assertEquals(ExpenseMessage.EXPENSE_NOT_FOUND, viewModel.message.value)
        assertEquals(listOf(other.toEntity()), dao.rows)
    }

    // --- Transaction dates and time zones (D-015) ---

    private fun viewModelIn(zone: TimeZone) =
        ExpenseViewModel(repository = ExpenseRepository(dao), clock = { now }, timeZone = { zone })

    private fun zone(id: String): TimeZone = TimeZone.getTimeZone(id)

    @Test
    fun theStoredDate_isTheChosenDate_inEveryTimeZone() {
        // "now" is 28 Nov 04:45 UTC: still 27 Nov in the Americas. 20 Nov is in the past everywhere.
        listOf("Asia/Kolkata", "UTC", "America/Los_Angeles", "America/St_Johns", "Etc/GMT+12", "Pacific/Kiritimati", "Pacific/Chatham")
            .forEachIndexed { index, id ->
                val viewModel = viewModelIn(zone(id))
                viewModel.fillValidForm()
                viewModel.onDateSelect(nov(20))
                viewModel.saveExpense()

                val saved = dao.insertArguments[index]
                assertEquals(id, nov(20).toEpochDay(), saved.transactionEpochDay)
                assertEquals(id, millisAt(UTC, 2026, 11, 20, 12), saved.transactionTimestamp)
            }
    }

    @Test
    fun afterThePhoneChangesTimeZone_theDateIsShownEditedAndSavedUnchanged() = runTest {
        var currentZone = IST
        val viewModel = ExpenseViewModel(ExpenseRepository(dao), clock = { now }, timeZone = { currentZone })
        subscribeToList(viewModel)
        viewModel.fillValidForm()
        viewModel.onDateSelect(nov(28)) // today in India
        viewModel.saveExpense()
        val saved = dao.rows.single()

        // In Los Angeles, Honolulu and UTC-12 it is still 27 Nov; in Kiritimati it is 28 Nov.
        listOf("America/Los_Angeles", "Pacific/Honolulu", "Pacific/Kiritimati", "Etc/GMT+12").forEach { id ->
            currentZone = zone(id)
            val listed = (viewModel.listState.value as ExpenseListState.Loaded).expenses.single()
            assertEquals(id, nov(28), listed.transactionDate)

            viewModel.startEdit(listed)
            assertEquals(id, nov(28), viewModel.editState.value?.form?.date)
            viewModel.onEditDescriptionChange("Lunch, viewed in $id")
            viewModel.saveEdit()

            // The expense's own date stays valid even where today is still the 27th.
            assertEquals(id, ExpenseMessage.CHANGES_SAVED, viewModel.message.value)
            assertEquals(id, saved.transactionEpochDay, dao.rows.single().transactionEpochDay)
            assertEquals(id, saved.transactionTimestamp, dao.rows.single().transactionTimestamp)
            viewModel.onMessageShown()
        }
    }

    @Test
    fun editing_cannotChooseADateAfterTheLaterOfTodayAndTheExpensesOwnDate() {
        val viewModel = viewModelIn(zone("America/Los_Angeles")) // today there: 27 Nov
        viewModel.startEdit(seedExpense(id = 1, date = nov(28)))

        viewModel.onEditDateSelect(nov(29))
        viewModel.saveEdit()

        assertTrue(viewModel.editState.value!!.form.errors.dateInFuture)
        assertTrue(dao.updateArguments.isEmpty())
    }

    @Test
    fun theList_isInCalendarOrder_evenWhenTheTimestampsSayOtherwise() = runTest {
        // Migrated version-1 rows keep their old timestamps. 28 Nov entered at UTC+14 has an
        // earlier timestamp than 27 Nov entered at UTC-11; the list follows the dates.
        val viewModel = createViewModel()
        subscribeToList(viewModel)
        seedExpense(id = 1, date = nov(28), transactionTimestamp = schemaV1StoredMillis(nov(28), zone("Pacific/Kiritimati")))
        seedExpense(id = 2, date = nov(27), transactionTimestamp = schemaV1StoredMillis(nov(27), zone("Pacific/Pago_Pago")))
        seedExpense(id = 3, date = nov(26))
        assertTrue(dao.rows[0].transactionTimestamp < dao.rows[1].transactionTimestamp)

        assertEquals(listOf(1L, 2L, 3L), viewModel.listedIds())
    }

    @Test
    fun expensesSavedInDifferentTimeZones_areListedInCalendarOrder() = runTest {
        val kiritimati = viewModelIn(zone("Pacific/Kiritimati")) // today: 28 Nov
        subscribeToList(kiritimati)
        kiritimati.fillValidForm(description = "28th")
        kiritimati.onDateSelect(nov(28))
        kiritimati.saveExpense()
        val pagoPago = viewModelIn(zone("Pacific/Pago_Pago")) // today: 27 Nov
        pagoPago.fillValidForm(description = "27th")
        pagoPago.onDateSelect(nov(27))
        pagoPago.saveExpense()

        // Inserted second, but dated earlier: listed second.
        assertEquals(
            listOf("28th", "27th"),
            (kiritimati.listState.value as ExpenseListState.Loaded).expenses.map { it.description },
        )
    }

    @Test
    fun monthEnds_yearEnds_andLeapDays_areSavedAndEditedExactly() {
        now = millisAt(IST, 2028, 3, 1, 9, 0)
        val dates = listOf(
            CalendarDate(2027, 12, 31), CalendarDate(2028, 1, 1), CalendarDate(2028, 1, 31),
            CalendarDate(2028, 2, 29), CalendarDate(2028, 3, 1),
        )
        val viewModel = createViewModel()
        dates.forEach { date ->
            viewModel.fillValidForm()
            viewModel.onDateSelect(date)
            viewModel.saveExpense()
        }
        assertEquals(dates.map { it.toEpochDay() }, dao.insertArguments.map { it.transactionEpochDay })
        assertEquals(dates, dao.rows.map { it.toDomain().transactionDate })

        val leapDay = dao.rows.single { it.transactionEpochDay == CalendarDate(2028, 2, 29).toEpochDay() }.toDomain()
        viewModel.startEdit(leapDay)
        assertEquals(CalendarDate(2028, 2, 29), viewModel.editState.value?.form?.date)
        viewModel.onEditDateSelect(CalendarDate(2028, 2, 28))
        viewModel.saveEdit()

        assertEquals(CalendarDate(2028, 2, 28), dao.rows.single { it.id == leapDay.id }.toDomain().transactionDate)
    }

    @Test
    fun today_isTheLocalDate_onDaylightSavingChangeDays() {
        val newYork = zone("America/New_York")
        now = millisAt(newYork, 2026, 3, 8, 0, 30) // clocks go forward at 02:00 that night
        assertEquals(CalendarDate(2026, 3, 8), viewModelIn(newYork).formState.value.date)

        now = millisAt(newYork, 2026, 11, 1, 23, 30) // clocks went back at 02:00 that morning
        val viewModel = viewModelIn(newYork)
        assertEquals(CalendarDate(2026, 11, 1), viewModel.formState.value.date)
        viewModel.fillValidForm()
        viewModel.onDateSelect(CalendarDate(2026, 11, 2))
        viewModel.saveExpense()
        assertTrue(viewModel.formState.value.errors.dateInFuture)

        viewModel.onDateSelect(CalendarDate(2026, 11, 1))
        viewModel.saveExpense()
        assertEquals(CalendarDate(2026, 11, 1).toEpochDay(), dao.insertArguments.single().transactionEpochDay)
    }
}
