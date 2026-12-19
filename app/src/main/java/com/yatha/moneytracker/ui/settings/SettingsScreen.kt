package com.yatha.moneytracker.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.ui.components.AppCard
import com.yatha.moneytracker.ui.components.SectionHeader
import com.yatha.moneytracker.ui.theme.AppSpacing

object SettingsScreenTags {
    const val SCREEN = "settings_screen"
    fun theme(preference: ThemePreference) = "theme_${preference.name}"
}

@Composable
fun SettingsScreen(
    preference: ThemePreference,
    onThemeSelected: (ThemePreference) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(SettingsScreenTags.SCREEN),
        contentPadding = PaddingValues(
            start = AppSpacing.large,
            top = contentPadding.calculateTopPadding() + AppSpacing.large,
            end = AppSpacing.large,
            bottom = contentPadding.calculateBottomPadding() + AppSpacing.xLarge,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.large),
    ) {
        item(key = "settings_title") {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        item(key = "appearance_header") { SectionHeader(stringResource(R.string.settings_appearance)) }
        item(key = "appearance") {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.selectableGroup()) {
                    ThemePreference.entries.forEach { option ->
                        val label = when (option) {
                            ThemePreference.SYSTEM -> stringResource(R.string.theme_system)
                            ThemePreference.LIGHT -> stringResource(R.string.theme_light)
                            ThemePreference.DARK -> stringResource(R.string.theme_dark)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .selectable(
                                    selected = preference == option,
                                    onClick = { onThemeSelected(option) },
                                    role = Role.RadioButton,
                                )
                                .testTag(SettingsScreenTags.theme(option)),
                        ) {
                            RadioButton(
                                selected = preference == option,
                                onClick = null,
                            )
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        item(key = "privacy_header") { SectionHeader(stringResource(R.string.settings_privacy)) }
        item(key = "privacy") {
            AppCard(Modifier.fillMaxWidth()) {
                PrivacyLine(stringResource(R.string.settings_privacy_local))
                PrivacyLine(stringResource(R.string.settings_privacy_no_server))
                PrivacyLine(stringResource(R.string.settings_privacy_no_credentials))
                PrivacyLine(stringResource(R.string.settings_privacy_no_detection))
            }
        }
        item(key = "about_header") { SectionHeader(stringResource(R.string.settings_about)) }
        item(key = "about") {
            AppCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.settings_version, appVersionName(context)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(R.string.settings_purpose), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun PrivacyLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
        Text("•", color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Suppress("DEPRECATION")
private fun appVersionName(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
