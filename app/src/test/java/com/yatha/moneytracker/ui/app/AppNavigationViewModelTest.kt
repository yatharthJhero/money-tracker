package com.yatha.moneytracker.ui.app

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigationViewModelTest {

    @Test
    fun homeIsDefault_andSelectingDestinationsNeverBuildsAStack() {
        val viewModel = AppNavigationViewModel()
        assertEquals(AppDestination.HOME, viewModel.state.value.destination)

        viewModel.select(AppDestination.TRANSACTIONS)
        viewModel.select(AppDestination.ANALYTICS)
        viewModel.select(AppDestination.ANALYTICS)

        assertEquals(AppNavigationState(AppDestination.ANALYTICS), viewModel.state.value)
        viewModel.returnHome()
        assertEquals(AppNavigationState(), viewModel.state.value)
    }

    @Test
    fun addExpenseIsAnOverlay_andPrimarySelectionClosesIt() {
        val viewModel = AppNavigationViewModel()
        viewModel.openAddExpense()
        assertTrue(viewModel.state.value.isAddingExpense)

        viewModel.select(AppDestination.TRANSACTIONS)
        assertEquals(AppDestination.TRANSACTIONS, viewModel.state.value.destination)
        assertFalse(viewModel.state.value.isAddingExpense)
    }

    @Test
    fun destinationAndAddOverlay_restoreAfterProcessRecreation() {
        val firstHandle = SavedStateHandle()
        val first = AppNavigationViewModel(firstHandle)
        first.select(AppDestination.SETTINGS)
        first.openAddExpense()

        val restoredValues: Map<String, Any?> = firstHandle.keys().associateWith { key ->
            firstHandle.get<Any?>(key)
        }
        val restored = AppNavigationViewModel(SavedStateHandle(restoredValues))

        assertEquals(AppDestination.SETTINGS, restored.state.value.destination)
        assertTrue(restored.state.value.isAddingExpense)
    }
}
