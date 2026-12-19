package com.yatha.moneytracker.domain.detection

import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionDuplicateDetectorTest {
    @Test
    fun repeatedDeliveryOfSameNotification_isDefiniteReplay() {
        val first = candidate(key = "same-key", time = 1_000L)
        val replay = candidate(key = "same-key", time = 2_000L)

        assertDecision(
            replay,
            first,
            DuplicateClassification.DEFINITE_DUPLICATE,
            DuplicateReason.SAME_NOTIFICATION_REPLAY,
        )
    }

    @Test
    fun updatedVersionWithSameNotificationKey_isDefiniteUpdate() {
        val pending = candidate(
            key = "update-key",
            text = "Payment of ₹100 to Fresh Mart is pending.",
        )
        val successful = candidate(
            key = "update-key",
            time = 2_000L,
            text = "You paid ₹100 to Fresh Mart.",
        )

        assertDecision(
            successful,
            pending,
            DuplicateClassification.DEFINITE_DUPLICATE,
            DuplicateReason.SAME_NOTIFICATION_UPDATE,
        )
    }

    @Test
    fun sameSourceReferenceAndConsistentDetails_isDefiniteDuplicate() {
        val first = candidate(key = "one", reference = "SAME-REF-100")
        val replay = candidate(key = "two", time = 2_000L, reference = "same ref 100")

        assertDecision(
            replay,
            first,
            DuplicateClassification.DEFINITE_DUPLICATE,
            DuplicateReason.SAME_SOURCE_REFERENCE,
        )
    }

    @Test
    fun sameSourceReferenceWithConflictingAmount_requiresReview() {
        val first = candidate(key = "one", reference = "SAME-REF-100", amount = "100")
        val conflicting = candidate(key = "two", reference = "SAME-REF-100", amount = "200")

        assertDecision(
            conflicting,
            first,
            DuplicateClassification.POSSIBLE_DUPLICATE,
            DuplicateReason.CONFLICTING_SAME_SOURCE_REFERENCE,
        )
    }

    @Test
    fun sameReferenceAcrossDifferentSources_isOnlyPossibleDuplicate() {
        val app = candidate(
            source = PaymentNotificationSource.GOOGLE_PAY,
            key = "app-key",
            reference = "SHARED-UPI-001",
        )
        val otherSource = candidate(
            source = PaymentNotificationSource.PAYTM,
            key = "other-key",
            time = 2_000L,
            reference = "SHARED-UPI-001",
        )

        assertDecision(
            otherSource,
            app,
            DuplicateClassification.POSSIBLE_DUPLICATE,
            DuplicateReason.CROSS_SOURCE_REFERENCE,
        )
    }

    @Test
    fun nearbySameMerchantAmountWithoutReferences_isPossibleNotDefinite() {
        val first = candidate(key = "first", time = 1_000L)
        val second = candidate(key = "second", time = 61_000L)

        assertDecision(
            second,
            first,
            DuplicateClassification.POSSIBLE_DUPLICATE,
            DuplicateReason.NEARBY_MATCHING_DETAILS,
        )
    }

    @Test
    fun twoLegitimateIdenticalPaymentsOutsideWindow_remainDistinct() {
        val first = candidate(key = "first", time = 1_000L)
        val later = candidate(
            key = "later",
            time = 1_000L + TransactionDuplicateDetector.POSSIBLE_DUPLICATE_WINDOW_MILLIS + 1L,
        )

        assertDecision(
            later,
            first,
            DuplicateClassification.DISTINCT,
            DuplicateReason.OUTSIDE_TIME_WINDOW,
        )
    }

    @Test
    fun matchingAmountAlone_isNeverDuplicateEvidence() {
        val freshMart = candidate(key = "first", merchant = "Fresh Mart")
        val otherMerchant = candidate(key = "second", merchant = "Metro Store")

        assertDecision(
            otherMerchant,
            freshMart,
            DuplicateClassification.DISTINCT,
            DuplicateReason.AMOUNT_ONLY_MATCH,
        )
    }

    @Test
    fun differentAmountsAreDistinctEvenWhenMerchantAndTimeMatch() {
        val first = candidate(key = "first", amount = "100")
        val second = candidate(key = "second", amount = "100.01")

        assertDecision(
            second,
            first,
            DuplicateClassification.DISTINCT,
            DuplicateReason.DIFFERENT_DETAILS,
        )
    }

    @Test
    fun possibleDuplicateWindowComparison_isSafeAtLongBoundaries() {
        val minimum = candidate(key = "minimum", time = Long.MIN_VALUE)
        val nearMinimum = candidate(key = "near-minimum", time = Long.MIN_VALUE + 1L)
        val maximum = candidate(key = "maximum", time = Long.MAX_VALUE)

        assertEquals(
            DuplicateClassification.POSSIBLE_DUPLICATE,
            TransactionDuplicateDetector.assess(nearMinimum, minimum).classification,
        )
        assertEquals(
            DuplicateClassification.DISTINCT,
            TransactionDuplicateDetector.assess(maximum, minimum).classification,
        )
    }

    private fun assertDecision(
        incoming: TransactionCandidate,
        existing: TransactionCandidate,
        classification: DuplicateClassification,
        reason: DuplicateReason,
    ) {
        assertEquals(
            DuplicateDecision(classification, reason),
            TransactionDuplicateDetector.assess(incoming, existing),
        )
    }

    private fun candidate(
        source: PaymentNotificationSource = PaymentNotificationSource.GOOGLE_PAY,
        key: String,
        time: Long = 1_000L,
        merchant: String = "Fresh Mart",
        amount: String = "100",
        reference: String? = null,
        text: String? = null,
    ): TransactionCandidate {
        val referenceSuffix = reference?.let { " UPI Ref: $it." }.orEmpty()
        val inputText = text ?: "You paid ₹$amount to $merchant.$referenceSuffix"
        val result = TransactionNotificationParser.parse(
            PaymentNotificationInput(
                sourcePackageName = source.packageName,
                title = null,
                text = inputText,
                expandedText = null,
                notificationReceivedAtMillis = time,
                notificationId = 9,
                notificationKey = key,
            ),
        )
        return (result as NotificationParseResult.Candidate).candidate
    }
}
