package com.yatha.moneytracker.ui.analytics

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.analytics.AveragingPeriod
import com.yatha.moneytracker.domain.analytics.CategorySpending
import com.yatha.moneytracker.domain.analytics.MonthlySpendingSummary
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarMonth
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigInteger

@RunWith(AndroidJUnit4::class)
class MonthlySpendingSectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val currentMonth = CalendarMonth(2026, 11)
    private val loaded = SpendingAnalyticsUiState(
        selectedMonth = currentMonth,
        currentMonth = currentMonth,
        content = SpendingAnalyticsContent.Loaded(
            MonthlySpendingSummary(
                month = currentMonth,
                currencyCode = "INR",
                totalAmountMinor = BigInteger.valueOf(40_000L),
                transactionCount = 3,
                averageDailyAmountMinor = BigInteger.valueOf(1_429L),
                averagingDayCount = 28,
                averagingPeriod = AveragingPeriod.ELAPSED_DAYS,
                categories = listOf(
                    CategorySpending(ExpenseCategory.FOOD, BigInteger.valueOf(30_000L), 2, 7_500),
                    CategorySpending(ExpenseCategory.TRANSPORT, BigInteger.valueOf(10_000L), 1, 2_500),
                ),
            ),
        ),
    )

    @Test
    fun loadedSummary_showsExactMetricsAccessibleCategories_andSafeNavigation() {
        var previousCalls = 0
        var nextCalls = 0
        composeRule.setContent {
            MoneyTrackerTheme {
                LazyColumn {
                    item {
                        MonthlySpendingSection(
                            state = loaded,
                            onPreviousMonth = { previousCalls++ },
                            onNextMonth = { nextCalls++ },
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.analytics_title))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithTag(MonthlySpendingTags.MONTH)
            .assertTextEquals("November 2026")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithTag(MonthlySpendingTags.TOTAL).performScrollTo()
            .assertTextEquals("₹400")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(MonthlySpendingTags.category(ExpenseCategory.FOOD)).performScrollTo()
            .assertContentDescriptionEquals("Food: ₹300, 75%, 2 transactions")
            .assertIsDisplayed()

        composeRule.onNodeWithTag(MonthlySpendingTags.PREVIOUS).performClick()
        composeRule.onNodeWithTag(MonthlySpendingTags.NEXT).assertIsNotEnabled()
        composeRule.runOnIdle {
            assertEquals(1, previousCalls)
            assertEquals(0, nextCalls)
        }
    }

    @Test
    fun emptyMonth_hasClearMessage() {
        val state = loaded.copy(
            content = SpendingAnalyticsContent.Loaded(
                (loaded.content as SpendingAnalyticsContent.Loaded).summary.copy(
                    totalAmountMinor = BigInteger.ZERO,
                    transactionCount = 0,
                    averageDailyAmountMinor = BigInteger.ZERO,
                    categories = emptyList(),
                ),
            ),
        )
        composeRule.setContent {
            MoneyTrackerTheme {
                MonthlySpendingSection(state, onPreviousMonth = {}, onNextMonth = {})
            }
        }

        composeRule.onNodeWithTag(MonthlySpendingTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.analytics_empty_title)).assertIsDisplayed()
    }

    @Test
    fun narrowLayoutAt200PercentText_keepsNavigationAndMetricsReachable_inDarkTheme() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                MoneyTrackerTheme(darkTheme = true) {
                    LazyColumn(
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight(),
                    ) {
                        item {
                            MonthlySpendingSection(loaded, onPreviousMonth = {}, onNextMonth = {})
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag(MonthlySpendingTags.PREVIOUS)
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
        composeRule.onNodeWithTag(MonthlySpendingTags.NEXT)
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
        composeRule.onNodeWithTag(MonthlySpendingTags.TOTAL).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(MonthlySpendingTags.category(ExpenseCategory.TRANSPORT))
            .performScrollTo()
            .assertIsDisplayed()
    }
}
