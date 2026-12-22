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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.notifications.NotificationAccessStatus
import com.yatha.moneytracker.notifications.NotificationListenerConnectionStatus
import com.yatha.moneytracker.ui.components.AppCard
import com.yatha.moneytracker.ui.components.SectionHeader
import com.yatha.moneytracker.ui.theme.AppSpacing

object SettingsScreenTags {
    const val SCREEN = "settings_screen"
    const val NOTIFICATION_ACCESS_CARD = "notification_access_card"
    const val NOTIFICATION_ACCESS_STATUS = "notification_access_status"
    const val NOTIFICATION_LISTENER_STATUS = "notification_listener_status"
    const val NOTIFICATION_ACCESS_ACTION = "notification_access_action"
    const val NOTIFICATION_DISCLOSURE = "notification_access_disclosure"
    const val NOTIFICATION_DISCLOSURE_AGREE = "notification_access_disclosure_agree"
    const val NOTIFICATION_DISCLOSURE_CANCEL = "notification_access_disclosure_cancel"
    fun theme(preference: ThemePreference) = "theme_${preference.name}"
}

@Composable
fun SettingsScreen(
    preference: ThemePreference,
    onThemeSelected: (ThemePreference) -> Unit,
    notificationAccess: NotificationAccessUiState,
    onOpenNotificationAccessSettings: () -> Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showNotificationDisclosure by rememberSaveable { mutableStateOf(false) }
    var settingsUnavailable by rememberSaveable { mutableStateOf(false) }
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
        item(key = "notification_access_header") {
            SectionHeader(stringResource(R.string.settings_notification_access))
        }
        item(key = "notification_access") {
            AppCard(
                Modifier
                    .fillMaxWidth()
                    .testTag(SettingsScreenTags.NOTIFICATION_ACCESS_CARD),
            ) {
                Text(
                    text = stringResource(R.string.notification_access_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                val statusText = when (notificationAccess.status) {
                    NotificationAccessStatus.GRANTED -> stringResource(R.string.notification_access_enabled)
                    NotificationAccessStatus.NOT_GRANTED -> stringResource(R.string.notification_access_not_enabled)
                    NotificationAccessStatus.UNAVAILABLE -> stringResource(R.string.notification_access_status_unavailable)
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (notificationAccess.status == NotificationAccessStatus.GRANTED) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag(SettingsScreenTags.NOTIFICATION_ACCESS_STATUS),
                )
                val listenerConnected = notificationAccess.status == NotificationAccessStatus.GRANTED &&
                    notificationAccess.connectionStatus == NotificationListenerConnectionStatus.CONNECTED
                Text(
                    text = stringResource(
                        if (listenerConnected) {
                            R.string.notification_listener_connected
                        } else {
                            R.string.notification_listener_disconnected
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag(SettingsScreenTags.NOTIFICATION_LISTENER_STATUS),
                )
                Text(
                    text = stringResource(R.string.notification_access_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.notification_access_synthetic_boundary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.notification_access_instructions),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (settingsUnavailable) {
                    Text(
                        text = stringResource(R.string.notification_access_settings_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = {
                        settingsUnavailable = false
                        if (notificationAccess.status == NotificationAccessStatus.GRANTED) {
                            settingsUnavailable = !onOpenNotificationAccessSettings()
                        } else {
                            showNotificationDisclosure = true
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(SettingsScreenTags.NOTIFICATION_ACCESS_ACTION),
                ) {
                    Text(
                        if (notificationAccess.status == NotificationAccessStatus.GRANTED) {
                            stringResource(R.string.notification_access_manage)
                        } else {
                            stringResource(R.string.notification_access_review)
                        },
                    )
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

    if (showNotificationDisclosure) {
        AlertDialog(
            onDismissRequest = { showNotificationDisclosure = false },
            title = { Text(stringResource(R.string.notification_disclosure_title)) },
            text = {
                Text(
                    text = stringResource(R.string.notification_disclosure_body),
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotificationDisclosure = false
                        settingsUnavailable = !onOpenNotificationAccessSettings()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(SettingsScreenTags.NOTIFICATION_DISCLOSURE_AGREE),
                ) {
                    Text(stringResource(R.string.notification_disclosure_agree))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNotificationDisclosure = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(SettingsScreenTags.NOTIFICATION_DISCLOSURE_CANCEL),
                ) {
                    Text(stringResource(R.string.notification_disclosure_cancel))
                }
            },
            modifier = Modifier.testTag(SettingsScreenTags.NOTIFICATION_DISCLOSURE),
        )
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
