package com.yatha.moneytracker.notifications

import com.yatha.moneytracker.domain.detection.NotificationParseResult
import com.yatha.moneytracker.domain.detection.PaymentNotificationInput
import com.yatha.moneytracker.domain.detection.PaymentSourceRegistry
import com.yatha.moneytracker.domain.detection.TransactionNotificationParser
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Minimal copy of notification fields; it is never persisted or logged. */
internal data class PostedNotificationSnapshot(
    val sourcePackageName: String,
    val title: String?,
    val text: String?,
    val expandedText: String?,
    val notificationPostTimeMillis: Long,
    val notificationId: Int?,
    val notificationKey: String?,
) {
    fun toParserInput(): PaymentNotificationInput = PaymentNotificationInput(
        sourcePackageName = sourcePackageName,
        title = title,
        text = text,
        expandedText = expandedText,
        notificationReceivedAtMillis = notificationPostTimeMillis,
        notificationId = notificationId,
        notificationKey = notificationKey,
    )
}

/** Synthetic mode is only for fictional tests; the Android service always uses production. */
internal enum class NotificationProcessingMode {
    PRODUCTION,
    SYNTHETIC_TEST,
}

internal enum class NotificationDeliveryDisposition {
    NEW,
    UPDATED,
}

internal sealed interface NotificationIntakeResult {
    data object UnsupportedSource : NotificationIntakeResult
    data object ProfileNotProductionReady : NotificationIntakeResult
    data object RepeatedDelivery : NotificationIntakeResult

    data class Processed(
        val parseResult: NotificationParseResult,
        val delivery: NotificationDeliveryDisposition,
    ) : NotificationIntakeResult
}

/**
 * Bounded, in-memory delivery idempotency. Only hashes are retained; a changed notification with the
 * same key is an update and is processed again. Process death deliberately clears this best-effort
 * cache; persistent idempotency belongs to the separately approved future Room milestone.
 */
internal class InMemoryNotificationDeliveryTracker(
    private val maximumEntries: Int = DEFAULT_MAXIMUM_ENTRIES,
) {
    private val fingerprintsByIdentity = object : LinkedHashMap<String, String>(maximumEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > maximumEntries
    }

    init {
        require(maximumEntries > 0)
    }

    @Synchronized
    fun observe(snapshot: PostedNotificationSnapshot): DeliveryObservation {
        val identityHash = notificationIdentityHash(snapshot)
        val contentHash = notificationContentHash(snapshot)
        val previous = fingerprintsByIdentity.put(identityHash, contentHash)
        return when {
            previous == null -> DeliveryObservation.NEW
            previous == contentHash -> DeliveryObservation.REPEATED
            else -> DeliveryObservation.UPDATED
        }
    }

    enum class DeliveryObservation {
        NEW,
        REPEATED,
        UPDATED,
    }

    private fun notificationIdentityHash(snapshot: PostedNotificationSnapshot): String {
        val identity = snapshot.notificationKey?.takeIf(String::isNotBlank)?.let { "key|$it" }
            ?: "fallback|${snapshot.notificationId ?: "none"}|${snapshot.notificationPostTimeMillis}"
        return sha256("listener-identity-v1|${snapshot.sourcePackageName}|$identity")
    }

    private fun notificationContentHash(snapshot: PostedNotificationSnapshot): String = sha256(
        listOf(
            "listener-content-v1",
            snapshot.sourcePackageName,
            snapshot.title.orEmpty(),
            snapshot.text.orEmpty(),
            snapshot.expandedText.orEmpty(),
        ).joinToString("|"),
    )

    companion object {
        const val DEFAULT_MAXIMUM_ENTRIES = 256
    }
}

/** Production gate + replay handling + delegation to the existing pure Kotlin parser. */
internal class NotificationIntakeCoordinator(
    private val mode: NotificationProcessingMode = NotificationProcessingMode.PRODUCTION,
    private val deliveryTracker: InMemoryNotificationDeliveryTracker = InMemoryNotificationDeliveryTracker(),
) {
    @Synchronized
    fun process(snapshot: PostedNotificationSnapshot): NotificationIntakeResult {
        val profile = PaymentSourceRegistry.find(snapshot.sourcePackageName)
            ?: return NotificationIntakeResult.UnsupportedSource
        if (!profile.isProductionReady && mode != NotificationProcessingMode.SYNTHETIC_TEST) {
            return NotificationIntakeResult.ProfileNotProductionReady
        }

        val delivery = when (deliveryTracker.observe(snapshot)) {
            InMemoryNotificationDeliveryTracker.DeliveryObservation.REPEATED -> {
                return NotificationIntakeResult.RepeatedDelivery
            }
            InMemoryNotificationDeliveryTracker.DeliveryObservation.NEW -> {
                NotificationDeliveryDisposition.NEW
            }
            InMemoryNotificationDeliveryTracker.DeliveryObservation.UPDATED -> {
                NotificationDeliveryDisposition.UPDATED
            }
        }
        return NotificationIntakeResult.Processed(
            parseResult = TransactionNotificationParser.parse(snapshot.toParserInput()),
            delivery = delivery,
        )
    }
}

/** Service-owned asynchronous worker. Closing it cancels all pending raw snapshots immediately. */
internal class NotificationWorkProcessor(
    coordinator: NotificationIntakeCoordinator = NotificationIntakeCoordinator(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
    private val onProcessed: (NotificationIntakeResult) -> Unit = {},
) {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + dispatcher)
    private val intakeCoordinator = coordinator
    private val snapshots = Channel<PostedNotificationSnapshot>(
        capacity = MAXIMUM_QUEUED_SNAPSHOTS,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        scope.launch {
            while (processNextSnapshot()) Unit
        }
    }

    fun submit(snapshot: PostedNotificationSnapshot): Boolean {
        if (!job.isActive) return false
        return snapshots.trySend(snapshot).isSuccess
    }

    fun close() {
        snapshots.close()
        scope.cancel()
    }

    /** Keeps each raw snapshot inside one short call frame, released before waiting for more work. */
    private suspend fun processNextSnapshot(): Boolean {
        val snapshot = snapshots.receiveCatching().getOrNull() ?: return false
        onProcessed(intakeCoordinator.process(snapshot))
        return true
    }

    companion object {
        /** Bounds how many transient raw snapshots can wait in memory during a burst. */
        const val MAXIMUM_QUEUED_SNAPSHOTS = 32
    }
}

private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .joinToString("") { byte -> "%02x".format(Locale.ROOT, byte.toInt() and 0xff) }
