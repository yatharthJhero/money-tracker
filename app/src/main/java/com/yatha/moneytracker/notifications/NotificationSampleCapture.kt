package com.yatha.moneytracker.notifications

import android.content.Context

/**
 * Build-variant seam for the optional debug validation lab.
 *
 * The release implementation is an inert no-op. Functional capture, review and export code is
 * compiled only into debug-derived variants.
 */
internal interface NotificationSampleCapture {
    fun accepts(sourcePackageName: String): Boolean

    fun capture(snapshot: PostedNotificationSnapshot)

    fun close()
}

internal fun buildVariantNotificationSampleCapture(context: Context): NotificationSampleCapture =
    BuildVariantNotificationSampleCapture.create(context)
