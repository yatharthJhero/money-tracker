package com.yatha.moneytracker.data.preferences

import android.content.Context
import androidx.core.content.edit
import com.yatha.moneytracker.ui.settings.ThemePreference
import com.yatha.moneytracker.ui.settings.ThemePreferenceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small app-private preference store; no new persistence dependency is needed for one value. */
class SharedPreferencesThemeRepository(context: Context) : ThemePreferenceRepository {

    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(readPreference())

    override val preference: StateFlow<ThemePreference> = state.asStateFlow()

    override fun setPreference(preference: ThemePreference) {
        if (state.value == preference) return
        preferences.edit { putString(KEY_THEME, preference.name) }
        state.value = preference
    }

    private fun readPreference(): ThemePreference =
        preferences.getString(KEY_THEME, null)
            ?.let { stored -> ThemePreference.entries.firstOrNull { it.name == stored } }
            ?: ThemePreference.SYSTEM

    private companion object {
        const val PREFERENCES_NAME = "appearance_preferences"
        const val KEY_THEME = "theme"
    }
}
