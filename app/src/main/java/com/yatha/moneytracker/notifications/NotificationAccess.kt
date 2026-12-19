package com.yatha.moneytracker.notifications

import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

enum class NotificationAccessStatus {
    GRANTED,
    NOT_GRANTED,
    UNAVAILABLE,
}

fun interface NotificationAccessStatusReader {
    fun readStatus(): NotificationAccessStatus
}

class AndroidNotificationAccessStatusReader(context: Context) : NotificationAccessStatusReader {
    private val appContext = context.applicationContext
    private val listenerComponent = ComponentName(
        appContext,
        MoneyTrackerNotificationListenerService::class.java,
    )

    override fun readStatus(): NotificationAccessStatus = runCatching {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val manager = appContext.getSystemService(NotificationManager::class.java)
                ?: return NotificationAccessStatus.UNAVAILABLE
            manager.isNotificationListenerAccessGranted(listenerComponent)
        } else {
            NotificationManagerCompat.getEnabledListenerPackages(appContext)
                .contains(appContext.packageName)
        }
        if (granted) NotificationAccessStatus.GRANTED else NotificationAccessStatus.NOT_GRANTED
    }.getOrDefault(NotificationAccessStatus.UNAVAILABLE)
}

/** Opens only documented notification-listener Settings destinations. */
class NotificationAccessSettingsNavigator(private val context: Context) {
    private val listenerComponent = ComponentName(
        context,
        MoneyTrackerNotificationListenerService::class.java,
    )

    fun open(): Boolean {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        listenerComponent.flattenToString(),
                    ),
                )
            }
            add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        return intents.any { intent ->
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}
