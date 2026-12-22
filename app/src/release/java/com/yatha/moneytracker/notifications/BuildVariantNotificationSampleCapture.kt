package com.yatha.moneytracker.notifications

import android.content.Context

/** Release has no sample-lab implementation; this bridge performs no work and retains no data. */
internal object BuildVariantNotificationSampleCapture {
    fun create(@Suppress("UNUSED_PARAMETER") context: Context): NotificationSampleCapture =
        ReleaseNoOpNotificationSampleCapture
}

internal object ReleaseNoOpNotificationSampleCapture : NotificationSampleCapture {
    override fun accepts(sourcePackageName: String): Boolean = false

    override fun capture(snapshot: PostedNotificationSnapshot) = Unit

    override fun close() = Unit
}
