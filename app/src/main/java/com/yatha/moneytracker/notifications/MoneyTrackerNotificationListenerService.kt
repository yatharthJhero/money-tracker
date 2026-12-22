package com.yatha.moneytracker.notifications

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.yatha.moneytracker.domain.detection.PaymentSourceRegistry

/**
 * Minimal Android boundary. It never stores/logs payloads and cannot process today's synthetic-only
 * profiles in production; profile evidence must be upgraded through a separately reviewed change.
 */
class MoneyTrackerNotificationListenerService : NotificationListenerService() {
    private val connectionController = ListenerConnectionController()
    private val workProcessor = NotificationWorkProcessor()
    private val accessStatusReader by lazy { AndroidNotificationAccessStatusReader(this) }
    private val sampleCapture by lazy { buildVariantNotificationSampleCapture(this) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connectionController.onConnected()
        NotificationListenerConnectionMonitor.onConnected()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationListenerConnectionMonitor.onDisconnected()
        val accessGranted = accessStatusReader.readStatus() == NotificationAccessStatus.GRANTED
        val action = connectionController.onDisconnected(accessGranted)
        if (action == ListenerRebindAction.REQUEST_REBIND) {
            runCatching {
                requestRebind(ComponentName(this, MoneyTrackerNotificationListenerService::class.java))
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (!connectionController.acceptsPostedNotifications()) return
        val posted = sbn ?: return
        val packageName = runCatching { posted.packageName }.getOrNull() ?: return

        // The release bridge always returns false. A debug-derived build can additionally admit the
        // clearly labelled synthetic test publisher, but only during an explicit one-source session.
        if (sampleCapture.accepts(packageName)) {
            val snapshot = AndroidNotificationSnapshotMapper.from(posted) ?: return
            sampleCapture.capture(snapshot)
            return
        }

        // Reject unsupported packages before touching title/text. Release uses an inert capture
        // bridge, and current payment profiles are synthetic-only, so production extracts nothing.
        val profile = PaymentSourceRegistry.find(packageName) ?: return
        if (!profile.isProductionReady) return

        val snapshot = AndroidNotificationSnapshotMapper.from(posted) ?: return
        workProcessor.submit(snapshot)
    }

    override fun onDestroy() {
        connectionController.onDestroyed()
        NotificationListenerConnectionMonitor.onDisconnected()
        sampleCapture.close()
        workProcessor.close()
        super.onDestroy()
    }
}

internal object AndroidNotificationSnapshotMapper {
    private const val MAX_TEXT_LENGTH = 2_000
    private const val MAX_KEY_LENGTH = 512

    fun from(posted: StatusBarNotification): PostedNotificationSnapshot? {
        val packageName = runCatching { posted.packageName }.getOrNull() ?: return null
        val notification = runCatching { posted.notification }.getOrNull() ?: return null
        return PostedNotificationSnapshot(
            sourcePackageName = packageName,
            title = notification.safeText(Notification.EXTRA_TITLE),
            text = notification.safeText(Notification.EXTRA_TEXT),
            expandedText = notification.safeText(Notification.EXTRA_BIG_TEXT),
            notificationPostTimeMillis = runCatching { posted.postTime }.getOrDefault(0L),
            notificationId = runCatching { posted.id }.getOrNull(),
            notificationKey = runCatching { posted.key.take(MAX_KEY_LENGTH) }.getOrNull(),
        )
    }

    private fun Notification.safeText(key: String): String? = runCatching {
        extras?.getCharSequence(key)?.toString()?.take(MAX_TEXT_LENGTH)
    }.getOrNull()?.takeIf(String::isNotBlank)
}
