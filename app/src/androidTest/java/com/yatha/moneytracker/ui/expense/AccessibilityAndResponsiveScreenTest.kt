package com.yatha.moneytracker.ui.expense

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.money.RupeeAmountParser
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Regression coverage for Part E2's large-font, narrow-layout and accessibility work. */
@RunWith(AndroidJUnit4::class)
class AccessibilityAndResponsiveScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = CalendarDate(2026, 11, 28)
    private val longDescription = "Long merchant description with useful payment context. "
        .repeat(5)
        .take(MAX_DESCRIPTION_LENGTH)
    private val largestExpense = Expense(
        id = 91,
        amount = RupeeAmountParser.MAX_AMOUNT_PAISE,
        category = ExpenseCategory.ENTERTAINMENT,
        description = longDescription,
        transactionDate = today,
        createdAt = 0,
    )

    @Test
    fun transactionRow_supportsNarrowLayout_at100PercentFontScale() = assertResponsiveRow(1f)

    @Test
    fun transactionRow_supportsNarrowLayout_at150PercentFontScale() = assertResponsiveRow(1.5f)

    @Test
    fun transactionRow_supportsNarrowLayout_at200PercentFontScale() = assertResponsiveRow(2f)

    @Test
    fun form_exposesHeadingsRadioGroupLiveErrorsAndTouchTargets() {
        val categoryError = context.getString(R.string.error_category_missing)
        val dateError = context.getString(R.string.error_date_in_future)
        composeRule.setContent {
            MoneyTrackerTheme {
                ExpenseScreen(
                    form = ExpenseFormState(
                        amountText = "10",
                        category = ExpenseCategory.FOOD,
                        date = today,
                        errors = ExpenseFormErrors(categoryMissing = true, dateInFuture = true),
                    ),
                    list = ExpenseListState.Loaded(emptyList()),
                    today = today,
                    onAmountChange = {},
                    onCategorySelect = {},
                    onDescriptionChange = {},
                    onDateSelect = {},
                    onSave = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.add_expense_title))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))

        composeRule.onNodeWithTag(ExpenseScreenTags.CATEGORY_GROUP)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.SelectableGroup, Unit))
            .assertContentDescriptionEquals(context.getString(R.string.category_label))

        composeRule.onNodeWithTag(ExpenseScreenTags.category(ExpenseCategory.FOOD))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertIsSelected()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag(ExpenseScreenTags.CATEGORY_ERROR)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, categoryError))

        composeRule.onNodeWithTag(ExpenseScreenTags.DATE_ERROR).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, dateError))

        composeRule.onNodeWithTag(ExpenseScreenTags.DATE)
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag(ExpenseScreenTags.LIST)
            .performScrollToNode(hasText(context.getString(R.string.transactions_title)))
        composeRule.onNodeWithText(context.getString(R.string.transactions_title))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
    }

    @Test
    fun deleteDialog_keepsHeadingScrollableDetailsAndActions_at200PercentFontScale() {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 2f),
            ) {
                MoneyTrackerTheme {
                    DeleteExpenseDialog(
                        state = DeleteExpenseState(largestExpense),
                        onConfirm = {},
                        onDismiss = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.delete_dialog_title))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithTag(ExpenseScreenTags.DELETE_DETAILS)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        composeRule.onNodeWithText(context.getString(R.string.delete_dialog_warning))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag(ExpenseScreenTags.CONFIRM_DELETE)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_DELETE)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun editScreen_exposesAHeadingAndAccessibleActions_at200PercentFontScale() {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 2f),
            ) {
                MoneyTrackerTheme {
                    EditExpenseScreen(
                        state = EditExpenseState(
                            original = largestExpense,
                            form = ExpenseFormState(
                                amountText = "9999999999.99",
                                category = largestExpense.category,
                                description = longDescription,
                                date = today,
                            ),
                        ),
                        today = today,
                        onAmountChange = {},
                        onCategorySelect = {},
                        onDescriptionChange = {},
                        onDateSelect = {},
                        onSave = {},
                        onCancel = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.edit_expense_title))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithTag(ExpenseScreenTags.CANCEL_EDIT).performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag(ExpenseScreenTags.SAVE_CHANGES)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    private fun assertResponsiveRow(fontScale: Float) {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = fontScale),
            ) {
                MoneyTrackerTheme {
                    ExpenseScreen(
                        form = ExpenseFormState(date = today),
                        list = ExpenseListState.Loaded(listOf(largestExpense)),
                        today = today,
                        onAmountChange = {},
                        onCategorySelect = {},
                        onDescriptionChange = {},
                        onDateSelect = {},
                        onSave = {},
                        onEdit = {},
                        onDelete = {},
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight(),
                    )
                }
            }
        }

        val amountText = MoneyFormatter.format(largestExpense.amount, largestExpense.currencyCode)
        composeRule.onNodeWithTag(ExpenseScreenTags.LIST)
            .performScrollToNode(hasText(amountText))
        val amountNode = composeRule.onNodeWithTag(
            ExpenseScreenTags.amount(largestExpense.id),
            useUnmergedTree = true,
        )
            .assertTextEquals(amountText)
            .assertIsDisplayed()

        // Material titleMedium has a 24sp line height. This generous 36sp bound fails if the
        // maximum amount ever regresses to two lines while allowing normal font padding.
        val maximumSingleLineHeightPx = 36f * fontScale * context.resources.displayMetrics.density
        val actualHeightPx = amountNode.fetchSemanticsNode().boundsInRoot.height
        assertTrue(
            "Amount wrapped at ${fontScale}x: height $actualHeightPx > $maximumSingleLineHeightPx px",
            actualHeightPx <= maximumSingleLineHeightPx,
        )

        composeRule.onNodeWithTag(ExpenseScreenTags.LIST)
            .performScrollToNode(hasText(longDescription))
        composeRule.onNodeWithTag(
            ExpenseScreenTags.description(largestExpense.id),
            useUnmergedTree = true,
        )
            .assertTextEquals(longDescription)
            .assertIsDisplayed()
    }
}
