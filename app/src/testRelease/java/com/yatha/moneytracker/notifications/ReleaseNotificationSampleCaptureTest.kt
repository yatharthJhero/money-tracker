package com.yatha.moneytracker.notifications

import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import org.junit.Assert.assertFalse
import org.junit.Test

class ReleaseNotificationSampleCaptureTest {
    @Test
    fun releaseBridgeCanNeverAcceptOrRetainNotificationContent() {
        val capture = ReleaseNoOpNotificationSampleCapture

        assertFalse(capture.accepts(PaymentNotificationSource.GOOGLE_PAY.packageName))
        capture.capture(
            PostedNotificationSnapshot(
                sourcePackageName = PaymentNotificationSource.GOOGLE_PAY.packageName,
                title = "must be ignored",
                text = "must be ignored",
                expandedText = null,
                notificationPostTimeMillis = 1L,
                notificationId = 1,
                notificationKey = "must-be-ignored",
            ),
        )
        capture.close()
        assertFalse(capture.accepts(PaymentNotificationSource.GOOGLE_PAY.packageName))
    }
}
