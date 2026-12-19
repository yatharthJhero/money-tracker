package com.yatha.moneytracker.ui.app

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppDestination {
    HOME,
    TRANSACTIONS,
    ANALYTICS,
    SETTINGS,
}

data class AppNavigationState(
    val destination: AppDestination = AppDestination.HOME,
    val isAddingExpense: Boolean = false,
)

/**
 * A bounded state navigator for four peer destinations and one add-expense overlay.
 * There is no growing back stack: Back closes Add, then returns a primary destination to Home.
 */
class AppNavigationViewModel(private val savedStateHandle: SavedStateHandle = SavedStateHandle()) : ViewModel() {

    private val mutableState = MutableStateFlow(
        AppNavigationState(
            destination = savedStateHandle.get<String>(KEY_DESTINATION)
                ?.let { stored -> AppDestination.entries.firstOrNull { it.name == stored } }
                ?: AppDestination.HOME,
            isAddingExpense = savedStateHandle[KEY_ADD_OPEN] ?: false,
        ),
    )
    val state: StateFlow<AppNavigationState> = mutableState.asStateFlow()

    fun select(destination: AppDestination) {
        update(mutableState.value.copy(destination = destination, isAddingExpense = false))
    }

    fun openAddExpense() = update(mutableState.value.copy(isAddingExpense = true))

    fun closeAddExpense() = update(mutableState.value.copy(isAddingExpense = false))

    fun returnHome() = select(AppDestination.HOME)

    private fun update(value: AppNavigationState) {
        mutableState.value = value
        savedStateHandle[KEY_DESTINATION] = value.destination.name
        savedStateHandle[KEY_ADD_OPEN] = value.isAddingExpense
    }

    companion object {
        private const val KEY_DESTINATION = "app_destination"
        private const val KEY_ADD_OPEN = "add_expense_open"

        fun factory(): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppNavigationViewModel(createSavedStateHandle()) }
        }
    }
}
