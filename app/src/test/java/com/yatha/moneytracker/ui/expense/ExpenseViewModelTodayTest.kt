package com.yatha.moneytracker.ui.expense

import androidx.compose.material3.ExperimentalMaterial3Api
import com.yatha.moneytracker.data.local.ExpenseEntity
import com.yatha.moneytracker.data.local.toDomain
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

/**
 * The add form's default date and "today" after midnight and time-zone changes (D-019).
 * [ExpenseViewModel.refreshToday] stands in for the app returning to the foreground.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalMaterial3Api::class)
class ExpenseViewModelTodayTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dao = FakeExpenseDao()

    /** Late on 28 Nov 2026 in India. Tests move it. */
    private var now = millisAt(IST, 2026, 11, 28, 23, 58)
    private var zone: TimeZone = IST

    private fun nov(day: Int) = CalendarDate(2026, 11, day)

    private fun tz(id: String): TimeZone = TimeZone.getTimeZone(id)

    private fun createViewModel() = ExpenseViewModel(ExpenseRepository(dao), clock = { now }, timeZone = { zone })

    private fun ExpenseViewModel.fillValidForm() {
        onAmountChange("125.50")
        onCategorySelect(ExpenseCategory.FOOD)
        onDescriptionChange("Dinner")
    }

    private fun seedExpense(id: Long, date: CalendarDate): Expense {
        val entity = ExpenseEntity(
            id = id,
            amountMinor = 12_550L,
            currencyCode = "INR",
            category = ExpenseCategory.FOOD.name,
            description = "Lunch",
            transactionTimestamp = date.toUtcNoonMillis(),
            transactionEpochDay = date.toEpochDay(),
            createdAt = 0L,
        )
        dao.seed(entity)
        return entity.toDomain()
    }

    // --- Midnight ---

    @Test
    fun beforeMidnight_aRefreshChangesNothing() {
        val viewModel = createViewModel()
        viewModel.onAmountChange("42")
        val before = viewModel.formState.value

        now = millisAt(IST, 2026, 11, 28, 23, 59, 59)
        viewModel.refreshToday()

        assertEquals(before, viewModel.formState.value)
        assertEquals(nov(28), viewModel.today.value)
    }

    @Test
    fun atMidnight_theDefaultDateMovesToTheNewToday_andTheInputIsKept() {
        val viewModel = createViewModel()
        viewModel.fillValidForm()

        now = millisAt(IST, 2026, 11, 29, 0, 0, 0)
        viewModel.refreshToday()

        assertEquals(
            ExpenseFormState(amountText = "125.50", category = ExpenseCategory.FOOD, description = "Dinner", date = nov(29)),
            viewModel.formState.value,
        )
        assertEquals(nov(29), viewModel.today.value)
    }

    @Test
    fun withoutARefresh_theDateNeverChangesByItself() {
        // No timer: while the user is looking at the form, the date stays as shown.
        val viewModel = createViewModel()
        now = millisAt(IST, 2026, 11, 29, 0, 5)

        assertEquals(nov(28), viewModel.formState.value.date)
        assertEquals(nov(28), viewModel.today.value)
    }

    @Test
    fun aChosenPastDate_isKeptAfterMidnight() {
        val viewModel = createViewModel()
        viewModel.onDateSelect(nov(25))

        now = millisAt(IST, 2026, 11, 29, 8, 0)
        viewModel.refreshToday()

        assertEquals(nov(25), viewModel.formState.value.date)
        assertTrue(viewModel.formState.value.dateChosen)
    }

    @Test
    fun choosingTodayDeliberately_isAlsoKept_andSaved() {
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.onDateSelect(nov(28)) // the same day as the default, but picked by the user

        now = millisAt(IST, 2026, 11, 29, 0, 5)
        viewModel.refreshToday()
        viewModel.saveExpense()

        assertEquals(nov(28).toEpochDay(), dao.insertArguments.single().transactionEpochDay)
    }

    @Test
    fun afterASave_theChosenFlagIsCleared_soTheNextDefaultFollowsTodayAgain() {
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.onDateSelect(nov(25))
        viewModel.saveExpense()
        assertFalse(viewModel.formState.value.dateChosen)

        now = millisAt(IST, 2026, 11, 29, 8, 0)
        viewModel.refreshToday()

        assertEquals(nov(29), viewModel.formState.value.date)
    }

    @Test
    fun whileSaving_theFormIsNotChanged_andTheResetUsesTheNewToday() = runTest {
        val writeFinished = CompletableDeferred<Unit>()
        dao.insertGate = writeFinished
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.saveExpense()

        now = millisAt(IST, 2026, 11, 29, 0, 1)
        viewModel.refreshToday()
        assertEquals(nov(28), viewModel.formState.value.date)
        assertTrue(viewModel.formState.value.isSaving)

        writeFinished.complete(Unit)
        advanceUntilIdle()

        assertEquals("saved with the date shown", nov(28).toEpochDay(), dao.insertArguments.single().transactionEpochDay)
        assertEquals(ExpenseFormState(date = nov(29)), viewModel.formState.value)
    }

    @Test
    fun theEditForm_isNeverChanged() {
        val expense = seedExpense(id = 1, date = nov(28))
        val viewModel = createViewModel()
        viewModel.startEdit(expense)
        viewModel.onEditAmountChange("10")
        val editing = viewModel.editState.value

        now = millisAt(IST, 2026, 11, 29, 8, 0)
        viewModel.refreshToday()
        zone = tz("Pacific/Kiritimati")
        viewModel.refreshToday()

        assertEquals(editing, viewModel.editState.value)
    }

    @Test
    fun acrossADaylightSavingChange_theNewLocalDateIsUsed() {
        val newYork = tz("America/New_York")
        zone = newYork
        now = millisAt(newYork, 2026, 3, 7, 23, 30)
        val viewModel = createViewModel()
        assertEquals(CalendarDate(2026, 3, 7), viewModel.formState.value.date)

        now = millisAt(newYork, 2026, 3, 8, 3, 30) // clocks went forward at 02:00
        viewModel.refreshToday()
        assertEquals(CalendarDate(2026, 3, 8), viewModel.formState.value.date)

        now = millisAt(newYork, 2026, 11, 1, 23, 30) // clocks went back at 02:00 that morning
        viewModel.refreshToday()
        assertEquals(CalendarDate(2026, 11, 1), viewModel.formState.value.date)
    }

    // --- Time-zone changes ---

    @Test
    fun movingWest_movesTheDefaultDateBack_andItCanBeSaved() {
        now = millisAt(IST, 2026, 11, 28, 10, 15) // 27 Nov, 20:45 in Los Angeles
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        assertEquals(nov(28), viewModel.formState.value.date)

        zone = tz("America/Los_Angeles")
        viewModel.refreshToday()
        assertEquals(nov(27), viewModel.formState.value.date)
        assertEquals(nov(27), viewModel.today.value)

        viewModel.saveExpense()
        assertEquals(nov(27).toEpochDay(), dao.insertArguments.single().transactionEpochDay)
    }

    @Test
    fun movingEast_movesTheDefaultDateForward() {
        now = millisAt(IST, 2026, 11, 28, 10, 15)
        zone = tz("America/Los_Angeles")
        val viewModel = createViewModel()
        assertEquals(nov(27), viewModel.formState.value.date)

        zone = IST
        viewModel.refreshToday()

        assertEquals(nov(28), viewModel.formState.value.date)
    }

    @Test
    fun movingWest_keepsAChosenDate_whichSavingThenReportsAsInTheFuture() {
        now = millisAt(IST, 2026, 11, 28, 10, 15)
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        viewModel.onDateSelect(nov(28))

        zone = tz("America/Los_Angeles")
        viewModel.refreshToday()
        viewModel.saveExpense()

        assertEquals(nov(28), viewModel.formState.value.date)
        assertTrue(viewModel.formState.value.errors.dateInFuture)
        assertTrue(dao.insertArguments.isEmpty())
    }

    @Test
    fun aDefaultDateRejectedAfterAZoneChange_isCorrectedByTheNextRefresh_andItsErrorCleared() {
        now = millisAt(IST, 2026, 11, 28, 10, 15)
        val viewModel = createViewModel()
        viewModel.fillValidForm()
        zone = tz("America/Los_Angeles")

        viewModel.saveExpense() // before any refresh: the default 28 Nov is tomorrow there
        assertTrue(viewModel.formState.value.errors.dateInFuture)

        viewModel.refreshToday()
        assertEquals(nov(27), viewModel.formState.value.date)
        assertFalse(viewModel.formState.value.errors.dateInFuture)

        viewModel.saveExpense()
        assertEquals(nov(27).toEpochDay(), dao.insertArguments.single().transactionEpochDay)
    }

    // --- The date picker and validation agree ---

    /** Whether saving the add form with [date] passes the date check. */
    private fun ExpenseViewModel.addFormAccepts(date: CalendarDate): Boolean {
        fillValidForm()
        onDateSelect(date)
        saveExpense()
        return !formState.value.errors.dateInFuture
    }

    /** Whether saving an edit of [expense] with [date] passes the date check. */
    private fun ExpenseViewModel.editAccepts(expense: Expense, date: CalendarDate): Boolean {
        startEdit(expense)
        onEditDateSelect(date)
        saveEdit()
        val rejected = editState.value?.form?.errors?.dateInFuture == true
        cancelEdit()
        return !rejected
    }

    @Test
    fun thePickersLatestDate_isExactlyTheLatestDateSavingAccepts_inEveryZone() {
        listOf("Asia/Kolkata", "America/Los_Angeles", "Pacific/Kiritimati", "Etc/GMT+12", "Pacific/Chatham").forEach { id ->
            listOf(millisAt(IST, 2026, 11, 28, 0, 0), millisAt(IST, 2026, 11, 28, 23, 59), millisAt(IST, 2026, 12, 31, 23, 0)).forEach { instant ->
                zone = tz(id)
                now = instant
                val viewModel = createViewModel()
                viewModel.refreshToday()
                val today = viewModel.today.value
                val picker = NotAfter(latestAllowedDate(viewModel.today.value, null))

                (-2L..2L).map { CalendarDate.ofEpochDay(today.toEpochDay() + it) }.forEach { date ->
                    assertEquals(
                        "$id at $instant, add form, $date",
                        picker.isSelectableDate(date.toUtcMidnightMillis()),
                        viewModel.addFormAccepts(date),
                    )
                }

                // Editing an expense dated the day after today in this zone (entered further east).
                val tomorrow = CalendarDate.ofEpochDay(today.toEpochDay() + 1)
                val expense = seedExpense(id = 1_000L + dao.rowCount, date = tomorrow)
                val editPicker = NotAfter(latestAllowedDate(viewModel.today.value, expense.transactionDate))
                (-1L..3L).map { CalendarDate.ofEpochDay(today.toEpochDay() + it) }.forEach { date ->
                    assertEquals(
                        "$id at $instant, edit form, $date",
                        editPicker.isSelectableDate(date.toUtcMidnightMillis()),
                        viewModel.editAccepts(expense, date),
                    )
                }
            }
        }
    }

    @Test
    fun aSaveAttempt_alsoUpdatesToday_soThePickerFollows() {
        val viewModel = createViewModel()
        now = millisAt(IST, 2026, 11, 29, 0, 5)

        viewModel.saveExpense() // invalid (empty), but it reads today

        assertEquals(nov(29), viewModel.today.value)
        assertEquals("the shown default is not changed by saving", nov(28), viewModel.formState.value.date)
    }
}
