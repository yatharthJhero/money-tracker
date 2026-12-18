package com.yatha.moneytracker.ui.expense

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.R
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

/**
 * Transaction dates on screen when the phone's time zone changes (D-015).
 *
 * Only this test process's default time zone is changed (`TimeZone.setDefault`), and it is
 * restored afterwards. The emulator's own time-zone setting is never touched. Data lives in an
 * in-memory database.
 */
@RunWith(AndroidJUnit4::class)
class TransactionDateScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val originalZone: TimeZone = TimeZone.getDefault()
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private lateinit var database: MoneyTrackerDatabase
    private lateinit var repository: ExpenseRepository

    /** Changing this recreates the screen, as after a time-zone change. */
    private var zoneKey by mutableStateOf("")

    @Before
    fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(context, MoneyTrackerDatabase::class.java).build()
        repository = ExpenseRepository(database.expenseDao())
    }

    @After
    fun restoreTimeZoneAndCloseDatabase() {
        TimeZone.setDefault(originalZone)
        database.close()
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun seed(amount: Long, date: CalendarDate): Expense {
        val expense = Expense(id = 0, amount = amount, category = ExpenseCategory.FOOD, transactionDate = date, createdAt = 0L)
        return expense.copy(id = runBlocking { repository.addExpense(expense) })
    }

    private fun showApp(): ExpenseViewModel {
        val viewModel = ExpenseViewModel(repository)
        composeRule.setContent { MoneyTrackerTheme { key(zoneKey) { ExpenseRoute(viewModel) } } }
        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.listState.value is ExpenseListState.Loaded }
        return viewModel
    }

    private fun switchTimeZone(id: String) {
        TimeZone.setDefault(TimeZone.getTimeZone(id))
        composeRule.runOnIdle { zoneKey = id }
        composeRule.waitForIdle()
    }

    /**
     * The expected date text, worked out independently of the app's formatter: a medium date of
     * the date's UTC midnight, formatted in UTC.
     */
    private fun expectedDateText(date: CalendarDate): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
            .apply { timeZone = utc }
            .format(Date(date.toUtcMidnightMillis()))

    private fun editLabel(expense: Expense) = text(
        R.string.edit_expense_action_description,
        MoneyFormatter.format(expense.amount, expense.currencyCode),
        text(R.string.category_food),
        expectedDateText(expense.transactionDate),
    )

    /** How Material 3's date picker labels a day cell, e.g. "Sunday, November 1, 2026". */
    private fun dayCellLabel(date: CalendarDate): String {
        val locale = context.resources.configuration.locales[0]
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMMEEEEd")
        return SimpleDateFormat(pattern, locale).apply { timeZone = utc }.format(Date(date.toUtcMidnightMillis()))
    }

    @Test
    fun expenseDates_areShownTheSame_inEveryTimeZone() {
        val expenses = listOf(
            seed(101L, CalendarDate(2026, 3, 8)), // US daylight-saving change day
            seed(202L, CalendarDate(2026, 1, 1)),
            seed(303L, CalendarDate(2025, 12, 31)),
            seed(404L, CalendarDate(2024, 2, 29)),
        )
        showApp()

        listOf("Asia/Kolkata", "Pacific/Kiritimati", "Etc/GMT+12", "America/Los_Angeles", "Pacific/Chatham").forEach { zone ->
            switchTimeZone(zone)
            expenses.forEach { expense ->
                composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasTestTag(ExpenseScreenTags.edit(expense.id)))
                // The row's screen-reader label contains its amount and the date it shows.
                assertEquals(
                    "$zone, ${expense.transactionDate}",
                    1,
                    composeRule.onAllNodesWithContentDescription(editLabel(expense)).fetchSemanticsNodes().size,
                )
            }
        }
    }

    @Test
    fun datePicker_givesTheTappedCalendarDay_inExtremeTimeZones() {
        val viewModel = showApp()

        listOf("Pacific/Kiritimati", "Etc/GMT+12", "America/Los_Angeles", "Asia/Kolkata").forEach { zone ->
            switchTimeZone(zone)
            val today = CalendarDate.of(System.currentTimeMillis(), TimeZone.getTimeZone(zone))
            composeRule.runOnIdle { viewModel.onDateSelect(today) }
            val firstOfMonth = CalendarDate(today.year, today.month, 1)

            composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo().performClick()
            composeRule.onNode(hasText(dayCellLabel(firstOfMonth), substring = true)).performClick()
            composeRule.onNodeWithText(text(R.string.date_picker_confirm)).performClick()

            composeRule.runOnIdle { assertEquals(zone, firstOfMonth, viewModel.formState.value.date) }
            composeRule.onNodeWithTag(ExpenseScreenTags.DATE)
                .assert(hasText(expectedDateText(firstOfMonth), substring = true))
        }
    }

    @Test
    fun afterMovingWest_anExpenseFromToday_canStillBeEditedThroughTheDatePicker() {
        // Saved for "today" in Kiritimati (UTC+14). In UTC-12 that date is still in the future.
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        val kiritimatiToday = CalendarDate.of(System.currentTimeMillis(), TimeZone.getDefault())
        val expense = seed(12_550L, kiritimatiToday)
        TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT+12"))
        val viewModel = showApp()

        composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasTestTag(ExpenseScreenTags.edit(expense.id)))
        composeRule.onNodeWithTag(ExpenseScreenTags.edit(expense.id)).performClick()
        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo()
            .assert(hasText(expectedDateText(kiritimatiToday), substring = true))
        // Open the picker and confirm without changing anything.
        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performClick()
        composeRule.onNodeWithText(text(R.string.date_picker_confirm)).performClick()
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.editState.value == null }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text(R.string.message_changes_saved)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(expense, runBlocking { repository.observeExpenses().first() }.single())
    }
}
