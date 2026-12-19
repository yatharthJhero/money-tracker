package com.yatha.moneytracker.ui.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yatha.moneytracker.R
import com.yatha.moneytracker.ui.analytics.AnalyticsScreen
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsViewModel
import com.yatha.moneytracker.ui.components.DestinationGlyph
import com.yatha.moneytracker.ui.expense.AddExpenseScreen
import com.yatha.moneytracker.ui.expense.DeleteExpenseDialog
import com.yatha.moneytracker.ui.expense.EditExpenseScreen
import com.yatha.moneytracker.ui.expense.ExpenseMessage
import com.yatha.moneytracker.ui.expense.ExpenseViewModel
import com.yatha.moneytracker.ui.expense.textRes
import com.yatha.moneytracker.ui.home.HomeScreen
import com.yatha.moneytracker.ui.settings.SettingsScreen
import com.yatha.moneytracker.ui.settings.ThemeViewModel
import com.yatha.moneytracker.ui.settings.NotificationAccessViewModel
import com.yatha.moneytracker.ui.transactions.TransactionsScreen
import kotlinx.coroutines.launch

object AppNavigationTags {
    const val BOTTOM_BAR = "primary_bottom_navigation"
    const val ADD_EXPENSE = "primary_add_expense"
    fun destination(destination: AppDestination) = "nav_${destination.name}"
}

/** Root UI: one shared set of ViewModels, bounded primary navigation, and editor overlays. */
@Composable
fun MoneyTrackerApp(
    expenseViewModel: ExpenseViewModel,
    analyticsViewModel: SpendingAnalyticsViewModel,
    navigationViewModel: AppNavigationViewModel,
    themeViewModel: ThemeViewModel,
    notificationAccessViewModel: NotificationAccessViewModel,
    onOpenNotificationAccessSettings: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val form by expenseViewModel.formState.collectAsStateWithLifecycle()
    val list by expenseViewModel.listState.collectAsStateWithLifecycle()
    val editing by expenseViewModel.editState.collectAsStateWithLifecycle()
    val pendingDelete by expenseViewModel.deleteState.collectAsStateWithLifecycle()
    val message by expenseViewModel.message.collectAsStateWithLifecycle()
    val today by expenseViewModel.today.collectAsStateWithLifecycle()
    val selectedAnalytics by analyticsViewModel.uiState.collectAsStateWithLifecycle()
    val currentAnalytics by analyticsViewModel.currentMonthState.collectAsStateWithLifecycle()
    val navigation by navigationViewModel.state.collectAsStateWithLifecycle()
    val themePreference by themeViewModel.preference.collectAsStateWithLifecycle()
    val notificationAccess by notificationAccessViewModel.state.collectAsStateWithLifecycle()
    val useCompactFab = LocalDensity.current.fontScale >= 1.5f

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        expenseViewModel.refreshToday()
        analyticsViewModel.refreshToday()
        notificationAccessViewModel.refresh()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    AppMessageEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onExpenseSaved = navigationViewModel::closeAddExpense,
        onShown = expenseViewModel::onMessageShown,
    )

    val edit = editing
    when {
        edit != null -> {
            BackHandler(onBack = expenseViewModel::cancelEdit)
            EditExpenseScreen(
                state = edit,
                today = today,
                onAmountChange = expenseViewModel::onEditAmountChange,
                onCategorySelect = expenseViewModel::onEditCategorySelect,
                onDescriptionChange = expenseViewModel::onEditDescriptionChange,
                onDateSelect = expenseViewModel::onEditDateSelect,
                onSave = expenseViewModel::saveEdit,
                onCancel = expenseViewModel::cancelEdit,
                onDatePickerOpen = expenseViewModel::refreshToday,
                snackbarHostState = snackbarHostState,
                modifier = modifier,
            )
        }
        navigation.isAddingExpense -> {
            BackHandler(onBack = navigationViewModel::closeAddExpense)
            AddExpenseScreen(
                form = form,
                today = today,
                onAmountChange = expenseViewModel::onAmountChange,
                onCategorySelect = expenseViewModel::onCategorySelect,
                onDescriptionChange = expenseViewModel::onDescriptionChange,
                onDateSelect = expenseViewModel::onDateSelect,
                onSave = expenseViewModel::saveExpense,
                onClose = navigationViewModel::closeAddExpense,
                onDatePickerOpen = expenseViewModel::refreshToday,
                snackbarHostState = snackbarHostState,
                modifier = modifier,
            )
        }
        else -> {
            BackHandler(enabled = navigation.destination != AppDestination.HOME) {
                navigationViewModel.returnHome()
            }
            Scaffold(
                modifier = modifier,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    PrimaryNavigationBar(
                        selected = navigation.destination,
                        onSelect = navigationViewModel::select,
                    )
                },
                floatingActionButton = {
                    if (navigation.destination != AppDestination.SETTINGS) {
                        val addDescription = stringResource(R.string.add_expense_title)
                        if (useCompactFab) {
                            FloatingActionButton(
                                onClick = navigationViewModel::openAddExpense,
                                modifier = Modifier
                                    .semantics { contentDescription = addDescription }
                                    .testTag(AppNavigationTags.ADD_EXPENSE),
                            ) { PlusGlyph() }
                        } else {
                            ExtendedFloatingActionButton(
                                onClick = navigationViewModel::openAddExpense,
                                icon = { PlusGlyph() },
                                text = { Text(stringResource(R.string.add_expense_short)) },
                                modifier = Modifier.testTag(AppNavigationTags.ADD_EXPENSE),
                            )
                        }
                    }
                },
            ) { contentPadding ->
                when (navigation.destination) {
                    AppDestination.HOME -> HomeScreen(
                        analytics = currentAnalytics,
                        expenses = list,
                        onAddExpense = navigationViewModel::openAddExpense,
                        onViewAnalytics = { navigationViewModel.select(AppDestination.ANALYTICS) },
                        onViewAll = { navigationViewModel.select(AppDestination.TRANSACTIONS) },
                        onEdit = expenseViewModel::startEdit,
                        onDelete = expenseViewModel::requestDelete,
                        contentPadding = contentPadding,
                    )
                    AppDestination.TRANSACTIONS -> TransactionsScreen(
                        list = list,
                        onAddExpense = navigationViewModel::openAddExpense,
                        onEdit = expenseViewModel::startEdit,
                        onDelete = expenseViewModel::requestDelete,
                        contentPadding = contentPadding,
                    )
                    AppDestination.ANALYTICS -> AnalyticsScreen(
                        state = selectedAnalytics,
                        onPreviousMonth = analyticsViewModel::showPreviousMonth,
                        onNextMonth = analyticsViewModel::showNextMonth,
                        contentPadding = contentPadding,
                    )
                    AppDestination.SETTINGS -> SettingsScreen(
                        preference = themePreference,
                        onThemeSelected = themeViewModel::select,
                        notificationAccess = notificationAccess,
                        onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                        contentPadding = contentPadding,
                    )
                }
            }
        }
    }

    pendingDelete?.let { state ->
        DeleteExpenseDialog(
            state = state,
            onConfirm = expenseViewModel::confirmDelete,
            onDismiss = expenseViewModel::cancelDelete,
        )
    }
}

@Composable
private fun PrimaryNavigationBar(
    selected: AppDestination,
    onSelect: (AppDestination) -> Unit,
) {
    NavigationBar(modifier = Modifier.testTag(AppNavigationTags.BOTTOM_BAR)) {
        AppDestination.entries.forEach { destination ->
            val label = when (destination) {
                AppDestination.HOME -> stringResource(R.string.nav_home)
                AppDestination.TRANSACTIONS -> stringResource(R.string.nav_transactions)
                AppDestination.ANALYTICS -> stringResource(R.string.nav_analytics)
                AppDestination.SETTINGS -> stringResource(R.string.nav_settings)
            }
            NavigationBarItem(
                selected = selected == destination,
                onClick = { onSelect(destination) },
                icon = { DestinationGlyph(destination) },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 12.sp),
                    )
                },
                alwaysShowLabel = true,
                modifier = Modifier.testTag(AppNavigationTags.destination(destination)),
            )
        }
    }
}

@Composable
private fun PlusGlyph() {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(Modifier.size(24.dp)) {
        val stroke = 2.4.dp.toPx()
        drawLine(color, center.copy(x = size.width * 0.2f), center.copy(x = size.width * 0.8f), stroke, StrokeCap.Round)
        drawLine(color, center.copy(y = size.height * 0.2f), center.copy(y = size.height * 0.8f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun AppMessageEffect(
    message: ExpenseMessage?,
    snackbarHostState: SnackbarHostState,
    onExpenseSaved: () -> Unit,
    onShown: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val text = message?.let { stringResource(it.textRes()) }
    LaunchedEffect(message) {
        if (text != null) {
            if (message == ExpenseMessage.EXPENSE_SAVED) onExpenseSaved()
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(text)
            }
            onShown()
        }
    }
}
