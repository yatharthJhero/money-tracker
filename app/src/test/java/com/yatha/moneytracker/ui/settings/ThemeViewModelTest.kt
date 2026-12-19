package com.yatha.moneytracker.ui.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeViewModelTest {

    @Test
    fun selectionIsDelegatedToThePreferenceRepository() {
        val repository = FakeThemePreferences()
        val viewModel = ThemeViewModel(repository)

        viewModel.select(ThemePreference.DARK)

        assertEquals(ThemePreference.DARK, viewModel.preference.value)
        assertEquals(listOf(ThemePreference.DARK), repository.writes)
    }

    private class FakeThemePreferences : ThemePreferenceRepository {
        private val state = MutableStateFlow(ThemePreference.SYSTEM)
        override val preference: StateFlow<ThemePreference> = state
        val writes = mutableListOf<ThemePreference>()

        override fun setPreference(preference: ThemePreference) {
            writes += preference
            state.value = preference
        }
    }
}
