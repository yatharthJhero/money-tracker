package com.yatha.moneytracker.ui.settings

import kotlinx.coroutines.flow.StateFlow

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

interface ThemePreferenceRepository {
    val preference: StateFlow<ThemePreference>
    fun setPreference(preference: ThemePreference)
}
