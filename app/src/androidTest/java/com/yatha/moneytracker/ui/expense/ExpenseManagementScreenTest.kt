package com.yatha.moneytracker.ui.expense

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.room.Room
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.R
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.domain.time.CalendarDateFormatter
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.TimeZone

/**
 * Editing and deleting expenses. Most tests drive the real screen, ViewModel and an in-memory
 * Room database, so they never touch real user data.
 */
@RunWith(AndroidJUnit4::class)
class ExpenseManagementScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val zone: TimeZone = TimeZone.getDefault()
    private val today = CalendarDate.of(System.currentTimeMillis(), zone)

    private lateinit var database: MoneyTrackerDatabase
    private lateinit var repository: ExpenseRepository

    @Before
    fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(context, MoneyTrackerDatabase::class.java).build()
        repository = ExpenseRepository(database.expenseDao())
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun daysAgo(days: Int): CalendarDate = CalendarDate.ofEpochDay(today.toEpochDay() - days)

    private fun seed(amount: Long, category: ExpenseCategory, description: String, daysAgo: Int): Expense {
        val expense = Expense(
            id = ExpenseRepository.NEW_EXPENSE_ID,
            amount = amount,
            category = category,
            description = description,
            transactionDate = daysAgo(daysAgo),
            createdAt = daysAgo(daysAgo).toUtcNoonMillis() + 60_000L,
        )
        return expense.copy(id = runBlocking { repository.addExpense(expense) })
    }

    private fun storedExpenses(): List<Expense> = runBlocking { repository.observeExpenses().first() }

    private fun showApp(): ExpenseViewModel {
        val viewModel = ExpenseViewModel(repository)
        composeRule.setContent { MoneyTrackerTheme { ExpenseRoute(viewModel) } }
        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.listState.value is ExpenseListState.Loaded }
        return viewModel
    }

    private fun clickInList(tag: String) {
        composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasTestTag(tag))
        composeRule.onNodeWithTag(tag).performClick()
    }

    private fun replaceText(tag: String, value: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performTextClearance()
        composeRule.onNodeWithTag(tag).performTextInput(value)
    }

    private fun assertFieldText(tag: String, value: String) {
        composeRule.onNodeWithTag(tag)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(value)))
    }

    private fun waitForText(value: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun isShown(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    // --- Row actions ---

    @Test
    fun rowActions_tellScreenReadersWhichExpenseTheyActOn() {
        val lunch = seed(12_550L, ExpenseCategory.FOOD, "Lunch", daysAgo = 1)
        showApp()
        val date = CalendarDateFormatter.format(lunch.transactionDate)

        composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasTestTag(ExpenseScreenTags.edit(lunch.id)))
        composeRule.onNodeWithContentDescription(
            text(R.string.edit_expense_action_description, "₹125.50", text(R.string.category_food), date),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            text(R.string.delete_expense_action_description, "₹125.50", text(R.string.category_food), date),
        ).assertIsDisplayed()
    }

    @Test
    fun wholeRupeeAmounts_areShownWithoutDecimals_everywhere() {
        val rent = seed(10_000_000L, ExpenseCategory.RENT, "Deposit", daysAgo = 1) // ₹1,00,000
        val viewModel = showApp()
        val date = CalendarDateFormatter.format(rent.transactionDate)
        val category = text(R.string.category_rent)

        // Transaction row and screen-reader labels.
        composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasText("₹1,00,000"))
        composeRule.onNodeWithText("₹1,00,000").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("₹1,00,000.00").fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription(text(R.string.edit_expense_action_description, "₹1,00,000", category, date))
            .assertExists()
        composeRule.onNodeWithContentDescription(text(R.string.delete_expense_action_description, "₹1,00,000", category, date))
            .assertExists()

        // Delete confirmation dialog.
        clickInList(ExpenseScreenTags.delete(rent.id))
        val inDialog = hasAnyAncestor(hasTestTag(ExpenseScreenTags.DELETE_DIALOG))
        composeRule.onNode(hasText("₹1,00,000") and inDialog).assertIsDisplayed()
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_DELETE).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { !isShown(ExpenseScreenTags.DELETE_DIALOG) }

        // Edit field: plain digits the parser accepts, and saving unchanged keeps the exact paise.
        clickInList(ExpenseScreenTags.edit(rent.id))
        assertFieldText(ExpenseScreenTags.AMOUNT, "100000")
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.editState.value == null }
        assertEquals(listOf(rent), storedExpenses())
    }

    // --- Editing ---

    @Test
    fun editingAnExpense_updatesTheSameRecordInPlace() {
        val lunch = seed(12_550L, ExpenseCategory.FOOD, "Lunch", daysAgo = 1)
        val bus = seed(4_000L, ExpenseCategory.TRANSPORT, "Bus", daysAgo = 2)
        val viewModel = showApp()

        clickInList(ExpenseScreenTags.edit(lunch.id))

        // The edit form is filled in with the stored values.
        composeRule.onNodeWithTag(ExpenseScreenTags.EDIT_SCREEN).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.edit_expense_title)).assertIsDisplayed()
        assertFieldText(ExpenseScreenTags.AMOUNT, "125.50")
        assertFieldText(ExpenseScreenTags.DESCRIPTION, "Lunch")

        replaceText(ExpenseScreenTags.AMOUNT, "150")
        replaceText(ExpenseScreenTags.DESCRIPTION, "Dinner")
        composeRule.onNodeWithTag(ExpenseScreenTags.category(ExpenseCategory.ENTERTAINMENT)).performScrollTo().performClick()
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.editState.value == null }
        waitForText(text(R.string.message_changes_saved))

        // Same id and createdAt, new values, no extra row; the other expense is untouched.
        val expected = lunch.copy(amount = 15_000L, category = ExpenseCategory.ENTERTAINMENT, description = "Dinner")
        assertEquals(listOf(expected, bus), storedExpenses())

        composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasText("₹150"))
        composeRule.onNodeWithText("Dinner").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("₹125.50").fetchSemanticsNodes().size)
    }

    @Test
    fun changingTheDate_movesTheExpenseToItsNewPositionInTheList() {
        val recent = seed(1_000L, ExpenseCategory.FOOD, "Recent", daysAgo = 1)
        val older = seed(2_000L, ExpenseCategory.FOOD, "Older", daysAgo = 3)
        val viewModel = showApp()
        assertEquals(listOf(recent.id, older.id), storedExpenses().map { it.id })

        clickInList(ExpenseScreenTags.edit(older.id))
        // The date picker itself is Material 3's; here the chosen date is set directly.
        composeRule.runOnIdle { viewModel.onEditDateSelect(today) }
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.editState.value == null }

        val stored = storedExpenses()
        assertEquals(listOf(older.id, recent.id), stored.map { it.id })
        assertEquals(today, stored.first().transactionDate)
        assertEquals(today.toUtcNoonMillis(), stored.first().transactionTimestamp)
        assertEquals(older.createdAt, stored.first().createdAt)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            (viewModel.listState.value as ExpenseListState.Loaded).expenses.map { it.id } == listOf(older.id, recent.id)
        }
    }

    @Test
    fun invalidChanges_areRejected_andTheStoredExpenseIsUnchanged() {
        val lunch = seed(12_550L, ExpenseCategory.FOOD, "Lunch", daysAgo = 1)
        showApp()
        clickInList(ExpenseScreenTags.edit(lunch.id))

        replaceText(ExpenseScreenTags.AMOUNT, "1.005")
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).performScrollTo().performClick()

        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performScrollTo()
        composeRule.onNodeWithText(text(R.string.error_amount_too_many_decimals)).assertIsDisplayed()
        composeRule.onNodeWithTag(ExpenseScreenTags.EDIT_SCREEN).assertIsDisplayed()
        assertEquals(listOf(lunch), storedExpenses())
    }

    @Test
    fun cancellingAnEdit_keepsTheUnfinishedNewExpense_andChangesNothing() {
        val lunch = seed(12_550L, ExpenseCategory.FOOD, "Lunch", daysAgo = 1)
        showApp()
        replaceText(ExpenseScreenTags.AMOUNT, "42")
        replaceText(ExpenseScreenTags.DESCRIPTION, "Half done")

        clickInList(ExpenseScreenTags.edit(lunch.id))
        replaceText(ExpenseScreenTags.AMOUNT, "999")
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_EDIT).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { !isShown(ExpenseScreenTags.EDIT_SCREEN) }
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performScrollTo()
        assertFieldText(ExpenseScreenTags.AMOUNT, "42")
        assertFieldText(ExpenseScreenTags.DESCRIPTION, "Half done")
        assertEquals(listOf(lunch), storedExpenses())
    }

    @Test
    fun systemBack_cancelsAnEdit() {
        val lunch = seed(12_550L, ExpenseCategory.FOOD, "Lunch", daysAgo = 1)
        val viewModel = showApp()
        clickInList(ExpenseScreenTags.edit(lunch.id))
        composeRule.onNodeWithTag(ExpenseScreenTags.EDIT_SCREEN).assertIsDisplayed()

        Espresso.closeSoftKeyboard()
        Espresso.pressBack()

        composeRule.waitUntil(timeoutMillis = 5_000) { !isShown(ExpenseScreenTags.EDIT_SCREEN) }
        assertEquals(null, viewModel.editState.value)
        assertEquals(listOf(lunch), storedExpenses())
    }

    @Test
    fun whileSavingChanges_theEditButtonsAreDisabled() {
        var clicks = 0
        val expense = Expense(
            id = 1,
            amount = 1_000L,
            category = ExpenseCategory.FOOD,
            transactionDate = today,
            createdAt = 0L,
        )
        composeRule.setContent {
            MoneyTrackerTheme {
                EditExpenseScreen(
                    state = EditExpenseState(
                        original = expense,
                        form = ExpenseFormState(amountText = "10", category = ExpenseCategory.FOOD, date = today, isSaving = true),
                    ),
                    today = today,
                    onAmountChange = {},
                    onCategorySelect = {},
                    onDescriptionChange = {},
                    onDateSelect = {},
                    onSave = { clicks++ },
                    onCancel = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_EDIT).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES).performClick()
        assertEquals(0, clicks)
    }

    // --- Deleting ---

    @Test
    fun deleting_asksForConfirmation_showingTheDetails_andRemovesOnlyThatExpense() {
        val lunch = seed(12_550L, ExpenseCategory.FOOD, "Lunch", daysAgo = 1)
        val bus = seed(4_000L, ExpenseCategory.TRANSPORT, "Bus", daysAgo = 2)
        val viewModel = showApp()

        // Cancel first: nothing is deleted.
        clickInList(ExpenseScreenTags.delete(lunch.id))
        val inDialog = hasAnyAncestor(hasTestTag(ExpenseScreenTags.DELETE_DIALOG))
        composeRule.onNode(hasText(text(R.string.delete_dialog_title)) and inDialog).assertIsDisplayed()
        composeRule.onNode(hasText("₹125.50") and inDialog).assertIsDisplayed()
        composeRule.onNode(hasText(text(R.string.category_food)) and inDialog).assertIsDisplayed()
        composeRule.onNode(hasText(CalendarDateFormatter.format(lunch.transactionDate)) and inDialog).assertIsDisplayed()
        composeRule.onNode(hasText("Lunch") and inDialog).assertIsDisplayed()
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_DELETE).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { !isShown(ExpenseScreenTags.DELETE_DIALOG) }
        assertEquals(listOf(lunch, bus), storedExpenses())

        // Then confirm.
        clickInList(ExpenseScreenTags.delete(lunch.id))
        composeRule.onNodeWithTag(ExpenseScreenTags.CONFIRM_DELETE).performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.deleteState.value == null }
        waitForText(text(R.string.message_deleted))
        assertEquals(listOf(bus), storedExpenses())
        composeRule.waitUntil(timeoutMillis = 5_000) {
            (viewModel.listState.value as ExpenseListState.Loaded).expenses == listOf(bus)
        }
        composeRule.onNodeWithTag(ExpenseScreenTags.LIST).performScrollToNode(hasText("₹40"))
        assertEquals(0, composeRule.onAllNodesWithText("₹125.50").fetchSemanticsNodes().size)
    }

    @Test
    fun whileDeleting_theDialogButtonsAreDisabled() {
        var clicks = 0
        val expense = Expense(
            id = 1,
            amount = 1_000L,
            category = ExpenseCategory.FOOD,
            transactionDate = today,
            createdAt = 0L,
        )
        composeRule.setContent {
            MoneyTrackerTheme {
                DeleteExpenseDialog(
                    state = DeleteExpenseState(expense, isDeleting = true),
                    onConfirm = { clicks++ },
                    onDismiss = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithText(text(R.string.deleting_expense)).assertIsDisplayed()
        composeRule.onNodeWithTag(ExpenseScreenTags.CONFIRM_DELETE).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_DELETE).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExpenseScreenTags.CONFIRM_DELETE).performClick()
        assertEquals(0, clicks)
    }
}
