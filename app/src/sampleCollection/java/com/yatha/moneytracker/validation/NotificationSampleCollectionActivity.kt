package com.yatha.moneytracker.validation

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import com.yatha.moneytracker.notifications.DebugNotificationSampleLab
import com.yatha.moneytracker.ui.theme.MoneyTrackerTheme
import java.io.IOException
import kotlinx.coroutines.delay

/** Debug-derived launcher activity; it is absent from the release manifest and release bytecode. */
class NotificationSampleCollectionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugNotificationSampleLab.initialize(this)
        setContent {
            MoneyTrackerTheme {
                NotificationSampleCollectionScreen()
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing && DebugNotificationSampleLab.state.value.active) {
            DebugNotificationSampleLab.end(SampleSessionEndReason.USER_ENDED)
        }
        super.onDestroy()
    }
}

@Composable
private fun NotificationSampleCollectionScreen() {
    val context = LocalContext.current
    val state by DebugNotificationSampleLab.state.collectAsStateWithLifecycle()
    var selectedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val reviewedJson = DebugNotificationSampleLab.reviewedExportJson()
            if (reviewedJson == null) {
                statusMessage = "Export cancelled: the session expired or a sample is not reviewed."
            } else {
                val written = runCatching {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw IOException("The selected destination could not be opened.")
                    stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(reviewedJson) }
                }.isSuccess
                if (written) {
                    DebugNotificationSampleLab.end(SampleSessionEndReason.EXPORTED)
                    statusMessage = "Redacted samples exported and cleared from session memory."
                } else {
                    statusMessage = "Export failed. Session data remains available until it expires."
                }
            }
        }
    }

    LaunchedEffect(state.active, state.expiresAtElapsedRealtimeMillis) {
        while (state.active) {
            nowElapsed = SystemClock.elapsedRealtime()
            DebugNotificationSampleLab.refresh()
            delay(1_000)
        }
    }

    Scaffold { paddingValues ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Text(
                text = "Notification sample lab",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Debug-only validation tool. It is disabled until you choose exactly one app and " +
                    "start a five-minute session. Use only on your own device after explicit project approval.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Raw text is never logged or persisted. Authentication messages are rejected; " +
                    "identifiers are redacted before memory retention. You must inspect every sample " +
                    "before choosing an export destination.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!state.active) {
                SourceSelector(selectedPackage = selectedPackage, onSelect = { selectedPackage = it })
                Button(
                    onClick = {
                        val selected = selectedPackage
                        statusMessage = if (selected != null && DebugNotificationSampleLab.start(selected)) {
                            "Five-minute session started for one selected source."
                        } else {
                            "Select one supported payment app first."
                        }
                    },
                    enabled = selectedPackage != null,
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                ) {
                    Text("Start five-minute session")
                }
                if (state.lastEndReason != SampleSessionEndReason.NONE) {
                    Text("Previous session ended: ${state.lastEndReason.displayName()}.")
                }
            } else {
                val remainingSeconds = (
                    ((state.expiresAtElapsedRealtimeMillis ?: nowElapsed) - nowElapsed)
                        .coerceAtLeast(0L) / 1_000L
                    )
                Text(
                    "Active only for ${sourceLabel(state.selectedPackageName)} · " +
                        "expires in ${remainingSeconds / 60}:${(remainingSeconds % 60).toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedButton(
                    onClick = {
                        DebugNotificationSampleLab.end(SampleSessionEndReason.USER_ENDED)
                        statusMessage = "Session ended and all samples were cleared."
                    },
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                ) {
                    Text("End and clear session")
                }
                Text(
                    "Retained: ${state.samples.size}/20 · secret-bearing rejected: " +
                        "${state.rejectedSensitiveCount} · other rejected: ${state.rejectedOtherCount}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (state.samples.isEmpty()) {
                    Text("No redacted samples retained yet.")
                } else {
                    state.samples.forEach { sample ->
                        SampleReviewCard(sample)
                    }
                    Button(
                        onClick = { exportLauncher.launch("money-tracker-redacted-notification-samples.json") },
                        enabled = state.samples.all { it.reviewed },
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        Text("Choose destination and export reviewed samples")
                    }
                    if (state.samples.any { !it.reviewed }) {
                        Text(
                            "Export stays disabled until every sample is manually reviewed.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SourceSelector(selectedPackage: String?, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Select one source", style = MaterialTheme.typography.titleMedium)
        val sourcePackages = listOf(SYNTHETIC_NOTIFICATION_PUBLISHER_PACKAGE) +
            PaymentNotificationSource.entries.map { it.packageName }
        sourcePackages.forEach { packageName ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                RadioButton(
                    selected = selectedPackage == packageName,
                    onClick = { onSelect(packageName) },
                )
                Text(sourceLabel(packageName))
            }
        }
    }
}

@Composable
private fun SampleReviewCard(sample: RedactedNotificationSample) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text("Sample ${sample.id}", style = MaterialTheme.typography.titleMedium)
            Text(
                "${sourceLabel(sample.sourcePackageName)} · app ${sample.applicationVersion ?: "unknown"} · " +
                    "API ${sample.androidApiLevel} · ${sample.localeTag}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(sample.evidenceSource, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            OutlinedTextField(
                value = sample.redactedTitle.orEmpty(),
                onValueChange = { value ->
                    DebugNotificationSampleLab.updateRedactedText(sample.id, value, sample.redactedBody)
                },
                label = { Text("Redacted title") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = sample.redactedBody.orEmpty(),
                onValueChange = { value ->
                    DebugNotificationSampleLab.updateRedactedText(sample.id, sample.redactedTitle, value)
                },
                label = { Text("Redacted body") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = sample.reviewed,
                    onCheckedChange = { DebugNotificationSampleLab.setReviewed(sample.id, it) },
                )
                Text("I inspected this sample and removed personal identifiers")
            }
        }
    }
}

private fun sourceLabel(packageName: String?): String = when (packageName) {
    SYNTHETIC_NOTIFICATION_PUBLISHER_PACKAGE -> "Synthetic Test Publisher (fictional only)"
    PaymentNotificationSource.GOOGLE_PAY.packageName -> "Google Pay"
    PaymentNotificationSource.PHONEPE.packageName -> "PhonePe"
    PaymentNotificationSource.PAYTM.packageName -> "Paytm"
    PaymentNotificationSource.CRED.packageName -> "CRED"
    else -> "Unknown source"
}

private fun SampleSessionEndReason.displayName(): String = when (this) {
    SampleSessionEndReason.NONE -> "not started"
    SampleSessionEndReason.USER_ENDED -> "cleared by user"
    SampleSessionEndReason.EXPIRED -> "expired and cleared"
    SampleSessionEndReason.LISTENER_STOPPED -> "listener stopped; data cleared"
    SampleSessionEndReason.EXPORTED -> "exported and cleared"
}
