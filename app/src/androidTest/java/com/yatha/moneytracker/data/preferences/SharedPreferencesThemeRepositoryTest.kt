package com.yatha.moneytracker.data.preferences

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.ui.settings.ThemePreference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedPreferencesThemeRepositoryTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    @After
    fun clearIsolatedPreference() {
        check(context.packageName == "com.yatha.moneytracker.isolated")
        context.getSharedPreferences("appearance_preferences", 0).edit().clear().commit()
    }

    @Test
    fun themeSelection_persistsAcrossRepositoryRecreation() {
        SharedPreferencesThemeRepository(context).setPreference(ThemePreference.DARK)

        val restored = SharedPreferencesThemeRepository(context)

        assertEquals(ThemePreference.DARK, restored.preference.value)
    }
}
