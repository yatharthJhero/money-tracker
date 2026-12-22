package com.yatha.moneytracker.domain.detection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveNotificationContentDetectorTest {
    @Test
    fun rejectsAuthenticationTermsAndCodeSharingPhrases() {
        listOf(
            "Your mPIN is required",
            "Authentication code 123456",
            "Use 123456 to verify this payment",
            "123456. Do not share with anyone",
        ).forEach { assertTrue(it, SensitiveNotificationContentDetector.containsSecret(it)) }
    }

    @Test
    fun ordinaryTransactionTextIsNotASecret() {
        assertFalse(
            SensitiveNotificationContentDetector.containsSecret(
                "You paid ₹100 to Fictional Cafe.",
            ),
        )
    }
}
