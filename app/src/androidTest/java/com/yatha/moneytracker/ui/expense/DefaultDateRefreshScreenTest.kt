package com.yatha.moneytracker.ui.expense

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.R
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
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
 * The add form's default date follows "today" when the app returns to the foreground, and the
 * date picker's limit comes from the ViewModel's clock, not the phone's (D-019).
 *
 * The ViewModel gets a fake clock set to June 2025, so the results do not depend on the real
 * date. The phone's clock, date and time zone settings are never changed.
 */
@RunWith(AndroidJUnit4::class)
class DefaultDateRefreshScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val june15 = CalendarDate(2025, 6, 15)

    /** The ViewModel's clock: 12:00 UTC on [june15] unless a test moves it. */
    private var now = june15.toUtcNoonMillis()

    private lateinit var database: MoneyTrackerDatabase

    @Before
    fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(context, MoneyTrackerDatabase::class.java).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun june(day: Int) = CalendarDate(2025, 6, day)

    private fun showApp(): ExpenseViewModel {
        val viewModel = ExpenseViewModel(ExpenseRepository(database.expenseDao()), clock = { now }, timeZone = { utc })
        composeRule.setContent { MoneyTrackerTheme { ExpenseRoute(viewModel) } }
        composeRule.waitForIdle()
        return viewModel
    }

    /** Sends the app to the background and brings it back, as pressing Home and returning does. */
    private fun leaveAndReturn() {
        val scenario = composeRule.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    private fun expectedDateText(date: CalendarDate): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
            .apply { timeZone = utc }
            .format(Date(date.toUtcMidnightMillis()))

    private fun assertDateShown(date: CalendarDate) {
        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo()
            .assert(hasText(expectedDateText(date), substring = true))
    }

    /** How Material 3's date picker labels a day cell, e.g. "Sunday, June 15, 2025". */
    private fun dayCell(date: CalendarDate) = composeRule.onNode(
        hasText(
            SimpleDateFormat(
                android.text.format.DateFormat.getBestDateTimePattern(context.resources.configuration.locales[0], "yMMMMEEEEd"),
                context.resources.configuration.locales[0],
            ).apply { timeZone = utc }.format(Date(date.toUtcMidnightMillis())),
            substring = true,
        ),
    )

    @Test
    fun afterReturningTheNextDay_theDefaultDateIsTheNewToday_butAChosenDateIsKept() {
        val viewModel = showApp()
        assertDateShown(june15)

        now = june(16).toUtcNoonMillis()
        assertDateShown(june15) // nothing changes while the app is in the foreground
        leaveAndReturn()
        assertDateShown(june(16))

        composeRule.runOnIdle { viewModel.onDateSelect(june(10)) }
        now = june(18).toUtcNoonMillis()
        leaveAndReturn()
        assertDateShown(june(10))
        composeRule.runOnIdle { assertEquals(june(18), viewModel.today.value) }
    }

    @Test
    fun thePicker_offersDaysUpToTheViewModelsToday_notThePhonesDate() {
        showApp()

        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo().performClick()
        dayCell(june(14)).assertIsEnabled()
        dayCell(june15).assertIsEnabled()
        dayCell(june(16)).assertIsNotEnabled() // in the past by the phone's clock, but after "today"
        composeRule.onNodeWithText(text(R.string.date_picker_cancel)).performClick()

        // Midnight passes while the app stays open. Opening the picker reads today again, and the
        // default date (not chosen by the user) moves with it.
        now = june(16).toUtcNoonMillis()
        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo().performClick()
        dayCell(june(16)).assertIsEnabled()
        dayCell(june(17)).assertIsNotEnabled()
        composeRule.onNodeWithText(text(R.string.date_picker_confirm)).performClick()
        assertDateShown(june(16))
    }
}
