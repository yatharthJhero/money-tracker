package com.yatha.moneytracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.preferences.SharedPreferencesThemeRepository
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.notifications.AndroidNotificationAccessStatusReader
import com.yatha.moneytracker.notifications.NotificationAccessSettingsNavigator
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsViewModel
import com.yatha.moneytracker.ui.app.AppNavigationViewModel
import com.yatha.moneytracker.ui.app.MoneyTrackerApp
import com.yatha.moneytracker.ui.expense.ExpenseViewModel
import com.yatha.moneytracker.ui.settings.ThemePreference
import com.yatha.moneytracker.ui.settings.ThemeViewModel
import com.yatha.moneytracker.ui.settings.NotificationAccessViewModel
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme

class MainActivity : ComponentActivity() {

    // Manual dependency wiring: database (process-wide singleton) -> repository -> ViewModel.
    // The ViewModel survives configuration changes such as screen rotation. Unsaved form input
    // also survives process death, through the activity's saved state (D-018).
    private val repository by lazy {
        ExpenseRepository(MoneyTrackerDatabase.getInstance(applicationContext).expenseDao())
    }

    private val expenseViewModel: ExpenseViewModel by viewModels { ExpenseViewModel.factory(repository) }

    private val analyticsViewModel: SpendingAnalyticsViewModel by viewModels {
        SpendingAnalyticsViewModel.factory(repository)
    }

    private val navigationViewModel: AppNavigationViewModel by viewModels {
        AppNavigationViewModel.factory()
    }

    private val themeRepository by lazy { SharedPreferencesThemeRepository(applicationContext) }
    private val themeViewModel: ThemeViewModel by viewModels { ThemeViewModel.factory(themeRepository) }

    private val notificationAccessViewModel: NotificationAccessViewModel by viewModels {
        NotificationAccessViewModel.factory(AndroidNotificationAccessStatusReader(applicationContext))
    }
    private val notificationSettingsNavigator by lazy { NotificationAccessSettingsNavigator(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preference by themeViewModel.preference.collectAsStateWithLifecycle()
            val useDarkTheme = when (preference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
            MoneyTrackerTheme(darkTheme = useDarkTheme) {
                MoneyTrackerApp(
                    expenseViewModel = expenseViewModel,
                    analyticsViewModel = analyticsViewModel,
                    navigationViewModel = navigationViewModel,
                    themeViewModel = themeViewModel,
                    notificationAccessViewModel = notificationAccessViewModel,
                    onOpenNotificationAccessSettings = notificationSettingsNavigator::open,
                )
            }
        }
    }
}
