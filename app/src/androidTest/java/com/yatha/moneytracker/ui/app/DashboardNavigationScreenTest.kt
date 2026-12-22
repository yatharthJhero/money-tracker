package com.yatha.moneytracker.ui.app

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarDate
import com.yatha.moneytracker.ui.analytics.MonthlySpendingTags
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsViewModel
import com.yatha.moneytracker.ui.expense.AppExpenseTags
import com.yatha.moneytracker.ui.expense.ExpenseScreenTags
import com.yatha.moneytracker.ui.expense.ExpenseViewModel
import com.yatha.moneytracker.ui.home.HomeScreenTags
import com.yatha.moneytracker.ui.settings.SettingsScreenTags
import com.yatha.moneytracker.ui.settings.ThemePreference
import com.yatha.moneytracker.ui.settings.ThemePreferenceRepository
import com.yatha.moneytracker.ui.settings.ThemeViewModel
import com.yatha.moneytracker.ui.settings.NotificationAccessViewModel
import com.yatha.moneytracker.notifications.NotificationAccessStatus
import com.yatha.moneytracker.notifications.NotificationAccessStatusReader
import com.yatha.moneytracker.ui.theme.DarkBackground
import com.yatha.moneytracker.ui.theme.LightBackground
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import com.yatha.moneytracker.ui.transactions.TransactionsScreenTags
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.TimeZone
import java.util.GregorianCalendar
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class DashboardNavigationScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val zone = TimeZone.getTimeZone("Asia/Kolkata")
    private val today = CalendarDate(2026, 12, 18)
    private val now = GregorianCalendar(zone).apply {
        clear()
        set(2026, 11, 18, 12, 0, 0)
    }.timeInMillis
    private lateinit var database: MoneyTrackerDatabase
    private lateinit var repository: ExpenseRepository
    private lateinit var expenseViewModel: ExpenseViewModel
    private lateinit var analyticsViewModel: SpendingAnalyticsViewModel
    private lateinit var navigationViewModel: AppNavigationViewModel
    private lateinit var themeRepository: FakeThemeRepository
    private lateinit var themeViewModel: ThemeViewModel
    private lateinit var notificationAccessReader: FakeNotificationAccessReader
    private lateinit var notificationAccessViewModel: NotificationAccessViewModel
    private var notificationSettingsOpenCount = 0
    private val observedBackground = AtomicReference(Color.Unspecified)

    @Before
    fun createDependencies() {
        database = Room.inMemoryDatabaseBuilder(context, MoneyTrackerDatabase::class.java).build()
        repository = ExpenseRepository(database.expenseDao())
        expenseViewModel = ExpenseViewModel(repository, SavedStateHandle(), clock = { now }, timeZone = { zone })
        analyticsViewModel = SpendingAnalyticsViewModel(repository, clock = { now }, timeZone = { zone })
        navigationViewModel = AppNavigationViewModel()
        themeRepository = FakeThemeRepository()
        themeViewModel = ThemeViewModel(themeRepository)
        notificationAccessReader = FakeNotificationAccessReader()
        notificationAccessViewModel = NotificationAccessViewModel(notificationAccessReader)
        notificationSettingsOpenCount = 0
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun showApp(fontScale: Float? = null, width: Dp? = null) {
        composeRule.setContent {
            val content: @Composable () -> Unit = {
                val preference by themeViewModel.preference.collectAsStateWithLifecycle()
                val dark = when (preference) {
                    ThemePreference.SYSTEM -> isSystemInDarkTheme()
                    ThemePreference.LIGHT -> false
                    ThemePreference.DARK -> true
                }
                MoneyTrackerTheme(darkTheme = dark) {
                    val background = MaterialTheme.colorScheme.background
                    SideEffect { observedBackground.set(background) }
                    Box(Modifier.fillMaxSize()) {
                        MoneyTrackerApp(
                            expenseViewModel = expenseViewModel,
                            analyticsViewModel = analyticsViewModel,
                            navigationViewModel = navigationViewModel,
                            themeViewModel = themeViewModel,
                            notificationAccessViewModel = notificationAccessViewModel,
                            onOpenNotificationAccessSettings = {
                                notificationSettingsOpenCount += 1
                                true
                            },
                            modifier = if (width == null) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier.width(width).fillMaxHeight()
                            },
                        )
                    }
                }
            }
            if (fontScale == null) {
                content()
            } else {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale),
                ) {
                    content()
                }
            }
        }
    }

    private fun addExpense(
        amount: Long,
        description: String,
        category: ExpenseCategory = ExpenseCategory.FOOD,
        date: CalendarDate = today,
    ): Expense {
        val unsaved = Expense(
            id = ExpenseRepository.NEW_EXPENSE_ID,
            amount = amount,
            category = category,
            description = description,
            transactionDate = date,
            createdAt = amount + description.length,
        )
        val id = runBlocking { repository.addExpense(unsaved) }
        return unsaved.copy(id = id)
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTagText(tag: String, text: String) {
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithTag(tag).assertTextContains(text)
            }.isSuccess
        }
    }

    @Test
    fun primaryNavigation_hasFourDestinations_andBackReturnsToHome() {
        showApp()
        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).assertIsDisplayed()

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.TRANSACTIONS)).performClick()
        composeRule.onNodeWithTag(TransactionsScreenTags.SCREEN).assertIsDisplayed()

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.ANALYTICS)).performClick()
        composeRule.onNodeWithTag(com.yatha.moneytracker.ui.analytics.AnalyticsScreenTags.SCREEN).assertIsDisplayed()

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.SETTINGS)).performClick()
        composeRule.onNodeWithTag(SettingsScreenTags.SCREEN).assertIsDisplayed()
        pressBack()

        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.HOME)).assertIsSelected()
    }

    @Test
    fun addExpenseFab_opensDedicatedScreen_andBackPreservesTheDraft() {
        showApp()
        composeRule.onNodeWithTag(AppNavigationTags.ADD_EXPENSE).performClick()
        composeRule.onNodeWithTag(AppExpenseTags.ADD_SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).performTextInput("42.50")

        // The first system Back dismisses the software keyboard, matching normal Android UX.
        pressBack()
        composeRule.onNodeWithTag(AppExpenseTags.ADD_SCREEN).assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(AppNavigationTags.ADD_EXPENSE).performClick()

        composeRule.onNodeWithTag(ExpenseScreenTags.AMOUNT).assertTextContains("42.50")
    }

    @Test
    fun dashboardAndAnalytics_match_andDashboardReactsToAddEditAndDelete() {
        val first = addExpense(10_000L, "Lunch")
        showApp()
        waitForText("₹100")
        composeRule.onNodeWithTag(HomeScreenTags.TOTAL).assertTextContains("₹100")

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.ANALYTICS)).performClick()
        composeRule.onNodeWithTag(MonthlySpendingTags.TOTAL).assertTextContains("₹100")
        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.HOME)).performClick()

        val second = addExpense(4_950L, "Auto", ExpenseCategory.TRANSPORT)
        waitForText("₹149.50")
        composeRule.onNodeWithTag(HomeScreenTags.TOTAL).assertTextContains("₹149.50")

        runBlocking { repository.updateExpense(first.copy(amount = 20_000L)) }
        waitForText("₹249.50")
        runBlocking { repository.deleteExpense(second.id) }
        waitForTagText(HomeScreenTags.TOTAL, "₹200")
        composeRule.onNodeWithTag(HomeScreenTags.TOTAL).assertTextContains("₹200")
    }

    @Test
    fun recentTransactions_useNewestOrder_andViewAllOpensTransactions() {
        (1..6).forEach { index ->
            addExpense(
                amount = index * 100L,
                description = "Recent $index",
                date = CalendarDate.ofEpochDay(today.toEpochDay() - (6 - index)),
            )
        }
        showApp()

        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).performScrollToNode(hasText("Recent 6"))
        composeRule.onNodeWithText("Recent 6").assertIsDisplayed()
        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).performScrollToNode(hasText("Recent 2"))
        composeRule.onNodeWithText("Recent 2").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Recent 1").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag(HomeScreenTags.SCREEN).performScrollToNode(hasText("View all"))
        composeRule.onNodeWithText("View all")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(TransactionsScreenTags.SCREEN).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(TransactionsScreenTags.SCREEN).assertIsDisplayed()
    }

    @Test
    fun transactionsSearch_matchesDescriptionOrCategory_andSettingsChangesTheme() {
        addExpense(1_000L, "Pharmacy", ExpenseCategory.HEALTH)
        addExpense(2_000L, "Dinner", ExpenseCategory.FOOD)
        showApp()

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.TRANSACTIONS)).performClick()
        composeRule.onNodeWithTag(TransactionsScreenTags.SEARCH).performTextInput("health")
        composeRule.onNodeWithText("Pharmacy").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Dinner").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.SETTINGS)).performClick()
        composeRule.onNodeWithTag(SettingsScreenTags.theme(ThemePreference.DARK)).performClick()
        composeRule.onNodeWithTag(SettingsScreenTags.theme(ThemePreference.DARK)).assertIsSelected()
        assertEquals(ThemePreference.DARK, themeRepository.preference.value)
    }

    @Test
    fun explicitLightAndDarkPreferences_applyTheirColorSchemes() {
        showApp()
        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.SETTINGS)).performClick()

        composeRule.onNodeWithTag(SettingsScreenTags.theme(ThemePreference.LIGHT)).performClick()
        composeRule.waitForIdle()
        assertEquals(LightBackground, observedBackground.get())

        composeRule.onNodeWithTag(SettingsScreenTags.theme(ThemePreference.DARK)).performClick()
        composeRule.waitForIdle()
        assertEquals(DarkBackground, observedBackground.get())
    }

    @Test
    fun notificationAccessRequiresDisclosureAndAffirmativeAction() {
        showApp(fontScale = 2f, width = 320.dp)
        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.SETTINGS)).performClick()
        composeRule.onNodeWithTag(SettingsScreenTags.SCREEN).performScrollToNode(
            hasTestTag(SettingsScreenTags.NOTIFICATION_ACCESS_STATUS),
        )
        composeRule.onNodeWithTag(SettingsScreenTags.NOTIFICATION_ACCESS_STATUS)
            .assertIsDisplayed()
            .assertTextContains("Not enabled", substring = true)

        composeRule.onNodeWithTag(SettingsScreenTags.SCREEN).performScrollToNode(
            hasText("Privacy"),
        )
        composeRule.onNodeWithTag(SettingsScreenTags.NOTIFICATION_ACCESS_ACTION)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        // Compose on API 24 exposes the separate dialog root but not its child semantics to this
        // test process. Verify the disclosure is present and that Back cancels without opening
        // Settings; the affirmative Android 7 path is covered by the emulator lifecycle check.
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.N) {
            composeRule.onNodeWithTag(SettingsScreenTags.NOTIFICATION_DISCLOSURE).fetchSemanticsNode()
            pressBack()
            composeRule.waitForIdle()
            assertEquals(0, notificationSettingsOpenCount)
            return
        }

        composeRule.onNodeWithText("Agree and open settings").assertHasClickAction()
        composeRule.onNodeWithText("Not now").assertHasClickAction().performClick()
        composeRule.waitForIdle()
        assertEquals(0, notificationSettingsOpenCount)

        composeRule.onNodeWithTag(SettingsScreenTags.NOTIFICATION_ACCESS_ACTION).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Agree and open settings").performClick()
        composeRule.waitForIdle()
        assertEquals(1, notificationSettingsOpenCount)
    }

    @Test
    fun narrowLayoutAt200PercentText_keepsDashboardAndPrimaryNavigationAccessible() {
        addExpense(99_999_999_999L, "Maximum supported expense", ExpenseCategory.EDUCATION)
        showApp(fontScale = 2f, width = 320.dp)
        waitForText(MoneyFormatter.format(99_999_999_999L, Expense.DEFAULT_CURRENCY_CODE))

        composeRule.onNodeWithText(context.getString(com.yatha.moneytracker.R.string.app_name))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithTag(HomeScreenTags.TOTAL).assertIsDisplayed()

        AppDestination.entries.forEach { destination ->
            composeRule.onNodeWithTag(AppNavigationTags.destination(destination))
                .assertHasClickAction()
                .assertHeightIsAtLeast(48.dp)
        }

        composeRule.onNodeWithTag(AppNavigationTags.destination(AppDestination.TRANSACTIONS)).performClick()
        composeRule.onNodeWithTag(TransactionsScreenTags.SCREEN).performScrollToNode(hasText("Maximum supported expense"))
        composeRule.onNodeWithText("Maximum supported expense").assertIsDisplayed()
    }

    private class FakeThemeRepository : ThemePreferenceRepository {
        private val state = MutableStateFlow(ThemePreference.LIGHT)
        override val preference: StateFlow<ThemePreference> = state
        override fun setPreference(preference: ThemePreference) {
            state.value = preference
        }
    }

    private class FakeNotificationAccessReader(
        var status: NotificationAccessStatus = NotificationAccessStatus.NOT_GRANTED,
    ) : NotificationAccessStatusReader {
        override fun readStatus(): NotificationAccessStatus = status
    }
}
