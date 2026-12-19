package com.yatha.moneytracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.StateFlow

class ThemeViewModel(private val repository: ThemePreferenceRepository) : ViewModel() {
    val preference: StateFlow<ThemePreference> = repository.preference

    fun select(preference: ThemePreference) = repository.setPreference(preference)

    companion object {
        fun factory(repository: ThemePreferenceRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ThemeViewModel(repository) }
        }
    }
}
