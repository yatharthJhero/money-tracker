package com.yatha.moneytracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.yatha.moneytracker.data.local.MoneyTrackerDatabase
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.ui.analytics.SpendingAnalyticsViewModel
import com.yatha.moneytracker.ui.expense.ExpenseRoute
import com.yatha.moneytracker.ui.expense.ExpenseViewModel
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MoneyTrackerTheme {
                ExpenseRoute(
                    viewModel = expenseViewModel,
                    analyticsViewModel = analyticsViewModel,
                )
            }
        }
    }
}
