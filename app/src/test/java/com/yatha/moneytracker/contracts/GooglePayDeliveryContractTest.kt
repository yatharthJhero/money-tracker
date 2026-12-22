package com.yatha.moneytracker.contracts

import com.yatha.moneytracker.domain.detection.DuplicateClassification
import com.yatha.moneytracker.domain.detection.DuplicateReason
import com.yatha.moneytracker.domain.detection.NotificationParseResult
import com.yatha.moneytracker.domain.detection.PaymentNotificationInput
import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import com.yatha.moneytracker.domain.detection.TransactionDuplicateDetector
import com.yatha.moneytracker.domain.detection.TransactionNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Test

class GooglePayDeliveryContractTest {
    @Test
    fun identicalPaymentsWithDifferentIdentitiesAreNotCollapsedAsOneDelivery() {
        val first = candidate(key = "payment-one", time = 1_000L)
        val second = candidate(key = "payment-two", time = 2_000L)

        assertEquals(
            DuplicateClassification.POSSIBLE_DUPLICATE,
            TransactionDuplicateDetector.assess(second, first).classification,
        )
        assertEquals(
            DuplicateReason.NEARBY_MATCHING_DETAILS,
            TransactionDuplicateDetector.assess(second, first).reason,
        )
    }

    @Test
    fun sameNotificationIdentityWithChangedContentIsAnUpdate() {
        val pending = candidate("updated-key", 1_000L, "Payment of ₹100 to Fictional Cafe is pending.")
        val successful = candidate("updated-key", 2_000L, "You paid ₹100 to Fictional Cafe.")

        assertEquals(
            DuplicateClassification.DEFINITE_DUPLICATE,
            TransactionDuplicateDetector.assess(successful, pending).classification,
        )
        assertEquals(
            DuplicateReason.SAME_NOTIFICATION_UPDATE,
            TransactionDuplicateDetector.assess(successful, pending).reason,
        )
    }

    private fun candidate(
        key: String,
        time: Long,
        body: String = "You paid ₹100 to Fictional Cafe.",
    ) = (
        TransactionNotificationParser.parse(
            PaymentNotificationInput(
                sourcePackageName = PaymentNotificationSource.GOOGLE_PAY.packageName,
                title = null,
                text = body,
                expandedText = null,
                notificationReceivedAtMillis = time,
                notificationId = 1,
                notificationKey = key,
            ),
        ) as NotificationParseResult.Candidate
        ).candidate
}
