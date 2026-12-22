package com.yatha.moneytracker.validation

import com.yatha.moneytracker.domain.detection.PaymentSourceRegistry
import com.yatha.moneytracker.domain.detection.SensitiveNotificationContentDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val SAMPLE_SESSION_DURATION_MILLIS = 5 * 60 * 1_000L
internal const val SAMPLE_EVIDENCE_SOURCE = "USER_REVIEWED_DEBUG_DEVICE_SESSION"
internal const val SYNTHETIC_NOTIFICATION_PUBLISHER_PACKAGE =
    "com.yatha.moneytracker.syntheticpublisher"

internal enum class SampleSessionEndReason {
    NONE,
    USER_ENDED,
    EXPIRED,
    LISTENER_STOPPED,
    EXPORTED,
}

internal data class RedactedNotificationSample(
    val id: Long,
    val sourcePackageName: String,
    val applicationVersion: String?,
    val androidApiLevel: Int,
    val localeTag: String,
    val evidenceSource: String = SAMPLE_EVIDENCE_SOURCE,
    val redactedTitle: String?,
    val redactedBody: String?,
    val reviewed: Boolean = false,
)

internal data class SampleCollectionState(
    val active: Boolean = false,
    val selectedPackageName: String? = null,
    val expiresAtElapsedRealtimeMillis: Long? = null,
    val samples: List<RedactedNotificationSample> = emptyList(),
    val rejectedSensitiveCount: Int = 0,
    val rejectedOtherCount: Int = 0,
    val lastEndReason: SampleSessionEndReason = SampleSessionEndReason.NONE,
)

internal data class NotificationSampleInput(
    val sourcePackageName: String,
    val applicationVersion: String?,
    val androidApiLevel: Int,
    val localeTag: String,
    val title: String?,
    val body: String?,
    /** Checked for secrets but never copied into retained sample state. */
    val sensitivityCheckOnlyContent: String? = null,
)

internal enum class SampleCaptureResult {
    CAPTURED,
    SESSION_INACTIVE,
    SOURCE_NOT_SELECTED,
    SENSITIVE_CONTENT_REJECTED,
    EMPTY_CONTENT_REJECTED,
    CAPACITY_REACHED,
}

/**
 * In-memory session core. Raw input exists only in the current call frame; state receives only the
 * redactor output. Ending or expiring a session replaces all state, including selected source and
 * retained samples.
 */
internal class SampleCollectionSession(
    private val elapsedRealtimeMillis: () -> Long,
    private val sessionDurationMillis: Long = SAMPLE_SESSION_DURATION_MILLIS,
    private val maximumSamples: Int = 20,
) {
    private val allowedPackages = PaymentSourceRegistry.profiles().map { it.packageName }.toSet() +
        SYNTHETIC_NOTIFICATION_PUBLISHER_PACKAGE
    private val mutableState = MutableStateFlow(SampleCollectionState())
    val state: StateFlow<SampleCollectionState> = mutableState.asStateFlow()
    private var nextSampleId = 1L

    init {
        require(sessionDurationMillis > 0)
        require(maximumSamples > 0)
    }

    @Synchronized
    fun start(selectedPackageNames: Set<String>): Boolean {
        // One source per session prevents broad collection and keeps evidence attribution clear.
        if (selectedPackageNames.size != 1 || !allowedPackages.containsAll(selectedPackageNames)) {
            return false
        }
        val now = elapsedRealtimeMillis()
        nextSampleId = 1L
        mutableState.value = SampleCollectionState(
            active = true,
            selectedPackageName = selectedPackageNames.single(),
            expiresAtElapsedRealtimeMillis = now + sessionDurationMillis,
        )
        return true
    }

    @Synchronized
    fun accepts(sourcePackageName: String): Boolean {
        expireIfNeeded()
        val current = mutableState.value
        return current.active && current.selectedPackageName == sourcePackageName
    }

    @Synchronized
    fun capture(input: NotificationSampleInput): SampleCaptureResult {
        expireIfNeeded()
        val current = mutableState.value
        if (!current.active) return SampleCaptureResult.SESSION_INACTIVE
        if (input.sourcePackageName != current.selectedPackageName) {
            return SampleCaptureResult.SOURCE_NOT_SELECTED
        }
        if (current.samples.size >= maximumSamples) {
            mutableState.value = current.copy(rejectedOtherCount = current.rejectedOtherCount + 1)
            return SampleCaptureResult.CAPACITY_REACHED
        }

        val rawContent = listOfNotNull(
            input.title,
            input.body,
            input.sensitivityCheckOnlyContent,
        ).joinToString("\n")
        if (rawContent.isBlank()) {
            mutableState.value = current.copy(rejectedOtherCount = current.rejectedOtherCount + 1)
            return SampleCaptureResult.EMPTY_CONTENT_REJECTED
        }
        if (SensitiveNotificationContentDetector.containsSecret(rawContent)) {
            mutableState.value = current.copy(
                rejectedSensitiveCount = current.rejectedSensitiveCount + 1,
            )
            return SampleCaptureResult.SENSITIVE_CONTENT_REJECTED
        }

        val redactedTitle = NotificationSampleRedactor.redact(input.title)
        val redactedBody = NotificationSampleRedactor.redact(input.body)
        if (redactedTitle == null && redactedBody == null) {
            mutableState.value = current.copy(rejectedOtherCount = current.rejectedOtherCount + 1)
            return SampleCaptureResult.EMPTY_CONTENT_REJECTED
        }

        val sample = RedactedNotificationSample(
            id = nextSampleId++,
            sourcePackageName = input.sourcePackageName,
            applicationVersion = input.applicationVersion?.trim()?.take(64)?.takeIf(String::isNotEmpty),
            androidApiLevel = input.androidApiLevel,
            localeTag = input.localeTag.trim().take(35).ifEmpty { "und" },
            redactedTitle = redactedTitle,
            redactedBody = redactedBody,
        )
        mutableState.value = current.copy(samples = current.samples + sample)
        return SampleCaptureResult.CAPTURED
    }

    @Synchronized
    fun updateRedactedText(id: Long, title: String?, body: String?): Boolean {
        expireIfNeeded()
        val current = mutableState.value
        if (!current.active) return false
        val content = listOfNotNull(title, body).joinToString("\n")
        if (content.isBlank() || SensitiveNotificationContentDetector.containsSecret(content)) {
            return false
        }
        val redactedTitle = NotificationSampleRedactor.redact(title)
        val redactedBody = NotificationSampleRedactor.redact(body)
        if (redactedTitle == null && redactedBody == null) return false
        var changed = false
        val updated = current.samples.map { sample ->
            if (sample.id == id) {
                changed = true
                sample.copy(
                    redactedTitle = redactedTitle,
                    redactedBody = redactedBody,
                    reviewed = false,
                )
            } else {
                sample
            }
        }
        if (changed) mutableState.value = current.copy(samples = updated)
        return changed
    }

    @Synchronized
    fun setReviewed(id: Long, reviewed: Boolean): Boolean {
        expireIfNeeded()
        val current = mutableState.value
        if (!current.active) return false
        var changed = false
        val updated = current.samples.map { sample ->
            if (sample.id == id) {
                changed = true
                sample.copy(reviewed = reviewed)
            } else {
                sample
            }
        }
        if (changed) mutableState.value = current.copy(samples = updated)
        return changed
    }

    @Synchronized
    fun reviewedExportJson(): String? {
        expireIfNeeded()
        val current = mutableState.value
        if (!current.active || current.samples.isEmpty() || current.samples.any { !it.reviewed }) {
            return null
        }
        return buildString {
            append("{\n  \"schemaVersion\": 1,\n  \"samples\": [\n")
            current.samples.forEachIndexed { index, sample ->
                append("    {\n")
                appendJsonField("applicationPackage", sample.sourcePackageName, comma = true)
                appendJsonField("applicationVersion", sample.applicationVersion, comma = true)
                append("      \"androidApiLevel\": ${sample.androidApiLevel},\n")
                appendJsonField("locale", sample.localeTag, comma = true)
                appendJsonField("evidenceSource", sample.evidenceSource, comma = true)
                appendJsonField("redactedTitle", sample.redactedTitle, comma = true)
                appendJsonField("redactedBody", sample.redactedBody, comma = true)
                appendJsonField(
                    "knownLimitations",
                    "User-reviewed debug sample; export alone does not establish production verification.",
                    comma = false,
                )
                append("    }")
                if (index != current.samples.lastIndex) append(',')
                append('\n')
            }
            append("  ]\n}\n")
        }
    }

    @Synchronized
    fun refresh() {
        expireIfNeeded()
    }

    @Synchronized
    fun end(reason: SampleSessionEndReason) {
        mutableState.value = SampleCollectionState(lastEndReason = reason)
        nextSampleId = 1L
    }

    private fun expireIfNeeded() {
        val current = mutableState.value
        val expiresAt = current.expiresAtElapsedRealtimeMillis ?: return
        if (current.active && elapsedRealtimeMillis() >= expiresAt) {
            end(SampleSessionEndReason.EXPIRED)
        }
    }

    private fun StringBuilder.appendJsonField(name: String, value: String?, comma: Boolean) {
        append("      \"").append(jsonEscape(name)).append("\": ")
        if (value == null) append("null") else append('"').append(jsonEscape(value)).append('"')
        if (comma) append(',')
        append('\n')
    }

    private fun jsonEscape(value: String): String = buildString {
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (character.code < 0x20) {
                    append("\\u").append(character.code.toString(16).padStart(4, '0'))
                } else {
                    append(character)
                }
            }
        }
    }
}
