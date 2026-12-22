package com.yatha.moneytracker.ui.expense

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.MainActivity
import com.yatha.moneytracker.R
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.app.AppNavigationTags
import com.yatha.moneytracker.ui.app.AppDestination
import com.yatha.moneytracker.ui.analytics.AnalyticsScreenTags
import com.yatha.moneytracker.ui.home.HomeScreenTags
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

/**
 * Unsaved input survives the app's process being stopped (D-018), through the real
 * [MainActivity] and its ViewModel factory.
 *
 * Process death is simulated by discarding the activity's ViewModels and then recreating the
 * activity: the new ViewModel can then only get its state from the activity's saved instance
 * state, as after a real process kill. (A real kill is a manual check: docs/MANUAL_TESTING.md.)
 *
 * This opens the isolated test app's own database (D-014). The only row written is created and
 * deleted by the test itself.
 */
@RunWith(AndroidJUnit4::class)
class ProcessDeathRestorationTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val composeRule = createAndroidComposeRule<MainActivity>()

    /** Refuse to start MainActivity, and so open its database, outside the isolated app. */
    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(
            object : ExternalResource() {
                override fun before() = assertEquals("com.yatha.moneytracker.isolated", context.packageName)
            },
        )
        .around(composeRule)

    // Lazy, so the database is only opened after the guard above has passed.
    private val repository by lazy { ExpenseRepository(MoneyTrackerDatabase.getInstance(context).expenseDao()) }
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val today = CalendarDate.of(System.currentTimeMillis(), TimeZone.getDefault())
    private var seededId: Long? = null

    @After
    fun deleteTheTestExpense() {
        seededId?.let { runBlocking { repository.deleteExpense(it) } }
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun simulateProcessDeath(whileStopped: () -> Unit = {}) {
        val scenario = composeRule.activityRule.scenario
        scenario.onActivity { it.viewModelStore.clear() }
        whileStopped()
        scenario.recreate()
        composeRule.waitForIdle()
    }

    private fun seedExpense(): Expense {
        val expense = Expense(
            id = ExpenseRepository.NEW_EXPENSE_ID,
            amount = 98_765L,
            category = ExpenseCategory.UTILITIES,
            description = "Process death test",
            transactionDate = CalendarDate.ofEpochDay(today.toEpochDay() - 3),
            createdAt = 1L,
        )
        val id = runBlocking { repository.addExpense(expense) }
        seededId = id
        return expense.copy(id = id)
    }

    private fun hasFieldText(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(value))

    /** A field of the dedicated add screen's scrollable form. */
    private fun assertAddFieldText(tag: String, value: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().assert(hasFieldText(value))
    }

    private fun assertEditFieldText(tag: String, value: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().assert(hasFieldText(value))
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(timeoutMillis = 15_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun expectedDateText(date: CalendarDate): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
            .apply { timeZone = utc }
            .format(Date(date.toUtcMidnightMillis()))

    private fun dayCellLabel(date: CalendarDate): String {
        val locale = context.resources.configuration.locales[0]
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMMEEEEd")
        return SimpleDateFormat(pattern, locale).apply { timeZone = utc }.format(Date(date.toUtcMidnightMillis()))
    }

    @Test
    fun theUnfinishedAddForm_withAChosenDate_comesBack() {
        val firstOfMonth = CalendarDate(today.year, today.month, 1)
        composeRule.onNodeWithTag(AppNavigationTags.ADD_EXPENSE).performClick()
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performTextInput("4321.5")
        composeRule.onNodeWithTag(ExpenseScreenTags.category(ExpenseCategory.TRANSPORT)).performScrollTo().performClick()
        composeRule.onNodeWithTag(ExpenseScreenTags.DESCRIPTION).performScrollTo().performTextInput("Auto to station")
        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo().performClick()
        composeRule.onNode(hasText(dayCellLabel(firstOfMonth), substring = true)).performClick()
        composeRule.onNodeWithText(text(R.string.date_picker_confirm)).performClick()

        simulateProcessDeath()

        assertAddFieldText(ExpenseScreenTags.AMOUNT, "4321.5")
        assertAddFieldText(ExpenseScreenTags.DESCRIPTION, "Auto to station")
        composeRule.onNodeWithTag(ExpenseScreenTags.category(ExpenseCategory.TRANSPORT)).performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag(ExpenseScreenTags.DATE).performScrollTo()
            .assert(hasText(expectedDateText(firstOfMonth), substring = true))
    }

    @Test
    fun theSelectedPrimaryDestination_comesBackAfterActivityRecreation() {
        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.ANALYTICS)).performClick()
        composeRule.onNodeWithTag(AnalyticsScreenTags.SCREEN).assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(AnalyticsScreenTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.ANALYTICS)).assertIsSelected()
    }

    @Test
    fun anOpenEditScreen_comesBackWithItsChanges_andCancelLeavesTheExpenseUnchanged() {
        val expense = seedExpense()
        composeRule.onNodeWithTag(AppNavigationTags.ADD_EXPENSE).performClick()
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performTextInput("42")
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).performScrollToNode(hasTestTag(ExpenseScreenTags.edit(expense.id)))
        composeRule.onNodeWithTag(ExpenseScreenTags.edit(expense.id))
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForTag(ExpenseScreenTags.EDIT_SCREEN)
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performTextClearance()
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performTextInput("1.5")

        simulateProcessDeath()

        waitForTag(ExpenseScreenTags.EDIT_SCREEN)
        assertEditFieldText(ExpenseScreenTags.AMOUNT, "1.5")
        assertEditFieldText(ExpenseScreenTags.DESCRIPTION, "Process death test")
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_EDIT).performScrollTo().performClick()
        waitForTag(HomeScreenTags.SCREEN)
        composeRule.onNodeWithTag(AppNavigationTags.ADD_EXPENSE).performClick()
        assertAddFieldText(ExpenseScreenTags.AMOUNT, "42")
        assertEquals(expense, runBlocking { repository.getExpense(expense.id) })
    }

    @Test
    fun aRestoredEditScreen_whoseExpenseWasDeleted_closesWithAMessage() {
        val expense = seedExpense()
        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).performScrollToNode(hasTestTag(ExpenseScreenTags.edit(expense.id)))
        composeRule.onNodeWithTag(ExpenseScreenTags.edit(expense.id))
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForTag(ExpenseScreenTags.EDIT_SCREEN)
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performTextInput("0")

        simulateProcessDeath(whileStopped = { runBlocking { repository.deleteExpense(expense.id) } })

        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText(text(R.string.message_not_found)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, composeRule.onAllNodesWithTag(ExpenseScreenTags.EDIT_SCREEN).fetchSemanticsNodes().size)
        assertEquals(null, runBlocking { repository.getExpense(expense.id) })
    }
}
