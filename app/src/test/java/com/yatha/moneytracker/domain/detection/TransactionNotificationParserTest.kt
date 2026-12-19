package com.yatha.moneytracker.domain.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionNotificationParserTest {
    private val packageName = PaymentNotificationSource.GOOGLE_PAY.packageName

    @Test
    fun syntheticSuccessfulWholeRupeePayment_isPotentialExpenseNeedingReview() {
        val candidate = parseCandidate(
            text = "You paid ₹100 to Fresh Mart. UPI Ref: SYNTH100001.",
        )

        assertEquals(10_000L, candidate.amountPaise)
        assertEquals("INR", candidate.currencyCode)
        assertEquals("Fresh Mart", candidate.merchantOrCounterparty)
        assertEquals(TransactionDirection.OUTGOING, candidate.direction)
        assertEquals(DetectedTransactionStatus.SUCCESSFUL, candidate.status)
        assertEquals("SYNTH100001", candidate.normalizedReference)
        assertEquals(ExpenseEligibility.POTENTIAL_EXPENSE, candidate.expenseEligibility)
        assertEquals(CandidateReviewStatus.NEEDS_REVIEW, candidate.reviewStatus)
        assertEquals(ClassificationConfidence.HIGH, candidate.confidence)
    }

    @Test
    fun syntheticDecimalPayment_isConvertedExactlyToPaise() {
        val candidate = parseCandidate(text = "Sent Rs. 49.50 to Corner Cafe successfully.")

        assertEquals(4_950L, candidate.amountPaise)
        assertEquals("Corner Cafe", candidate.merchantOrCounterparty)
    }

    @Test
    fun indianGrouping_isAcceptedExactly() {
        assertEquals(
            125_075L,
            parseCandidate(text = "You paid INR 1,250.75 to Book House.").amountPaise,
        )
        assertEquals(
            12_345_678L,
            parseCandidate(text = "You paid ₹1,23,456.78 to Equipment Works.").amountPaise,
        )
    }

    @Test
    fun expandedText_canSupplyTheTransactionDetails() {
        val candidate = parseCandidate(
            title = "Payment successful",
            text = "Tap to view details",
            expandedText = "You paid ₹275 to Green Grocer. Txn ID: TEST-275000.",
        )

        assertEquals(27_500L, candidate.amountPaise)
        assertEquals("Green Grocer", candidate.merchantOrCounterparty)
        assertEquals("TEST275000", candidate.normalizedReference)
    }

    @Test
    fun syntheticPatternsRouteThroughEveryIdentityVerifiedPackage() {
        PaymentNotificationSource.entries.forEach { source ->
            val candidate = parseCandidate(
                sourcePackageName = source.packageName,
                text = "You paid ₹100 to Synthetic Shop.",
            )
            assertEquals(source, candidate.source)
        }
    }

    @Test
    fun failedAndPendingPayments_areClassifiedButNeverEligibleExpenses() {
        val failed = parseCandidate(text = "Payment of ₹100 to Fresh Mart failed.")
        val pending = parseCandidate(text = "Payment of ₹100 to Fresh Mart is pending.")

        assertEquals(DetectedTransactionStatus.FAILED, failed.status)
        assertEquals(ExpenseEligibility.UNSETTLED, failed.expenseEligibility)
        assertEquals(DetectedTransactionStatus.PENDING, pending.status)
        assertEquals(ExpenseEligibility.UNSETTLED, pending.expenseEligibility)
    }

    @Test
    fun incomingPayment_isNotAnExpense() {
        val candidate = parseCandidate(text = "You received ₹900 from Asha Rao. Ref: CREDIT9001.")

        assertEquals(TransactionDirection.INCOMING, candidate.direction)
        assertEquals(DetectedTransactionStatus.SUCCESSFUL, candidate.status)
        assertEquals("Asha Rao", candidate.merchantOrCounterparty)
        assertEquals(ExpenseEligibility.NOT_AN_EXPENSE, candidate.expenseEligibility)
    }

    @Test
    fun refundsAndReversals_areNotNewExpenses() {
        val refund = parseCandidate(text = "Refund of ₹49.50 was successful.")
        val reversal = parseCandidate(text = "Payment of ₹100 was reversed.")

        assertEquals(DetectedTransactionStatus.REFUNDED, refund.status)
        assertEquals(TransactionDirection.INCOMING, refund.direction)
        assertEquals(ExpenseEligibility.NOT_AN_EXPENSE, refund.expenseEligibility)
        assertEquals(DetectedTransactionStatus.REVERSED, reversal.status)
        assertEquals(TransactionDirection.INCOMING, reversal.direction)
        assertEquals(ExpenseEligibility.NOT_AN_EXPENSE, reversal.expenseEligibility)
    }

    @Test
    fun cashbackRewardsAndPromotions_areRejected() {
        listOf(
            "You earned ₹5 cashback on your last payment.",
            "Reward of ₹10 unlocked. Scratch card available.",
            "Special offer: win ₹100 today.",
        ).forEach { text ->
            assertEquals(
                NotificationParseResult.Unrecognized(
                    UnrecognizedReason.CASHBACK_REWARD_OR_PROMOTION,
                ),
                parse(text = text),
            )
        }
    }

    @Test
    fun availableBalanceNotification_isRejectedInsteadOfSelectingAValue() {
        val result = parse(text = "₹100 debited. Available balance is ₹8,500.50.")

        assertEquals(
            NotificationParseResult.Unrecognized(UnrecognizedReason.BALANCE_OR_ACCOUNT_SUMMARY),
            result,
        )
    }

    @Test
    fun twoDifferentMonetaryValues_areAmbiguous() {
        assertEquals(
            NotificationParseResult.Ambiguous(
                AmbiguousReason.MULTIPLE_AMOUNTS,
                PaymentNotificationSource.GOOGLE_PAY,
            ),
            parse(text = "You paid ₹100 to Fresh Mart and a ₹2 fee was charged."),
        )
    }

    @Test
    fun repeatedSameValueAcrossNotificationFields_isNotMultipleAmounts() {
        val candidate = parseCandidate(
            title = "₹100 paid successfully",
            text = "You paid ₹100 to Fresh Mart.",
        )

        assertEquals(10_000L, candidate.amountPaise)
    }

    @Test
    fun missingAmount_isExplicitlyUnrecognized() {
        assertEquals(
            NotificationParseResult.Unrecognized(UnrecognizedReason.MISSING_AMOUNT),
            parse(text = "Payment to Fresh Mart was successful."),
        )
    }

    @Test
    fun missingOrConflictingStatus_isExplicitlyAmbiguous() {
        assertAmbiguous(
            "Payment of ₹100 to Fresh Mart.",
            AmbiguousReason.MISSING_OR_AMBIGUOUS_STATUS,
        )
        assertAmbiguous(
            "Payment of ₹100 to Fresh Mart failed but was later successful.",
            AmbiguousReason.CONFLICTING_STATUS,
        )
    }

    @Test
    fun conflictingDirection_isExplicitlyAmbiguous() {
        assertAmbiguous(
            "You paid and received ₹100 from Fresh Mart successfully.",
            AmbiguousReason.CONFLICTING_DIRECTION,
        )
    }

    @Test
    fun unsupportedSource_isRejectedBeforeClassification() {
        assertEquals(
            NotificationParseResult.Unrecognized(UnrecognizedReason.UNSUPPORTED_SOURCE),
            parse(sourcePackageName = "com.example.unknown.bank", text = "You paid ₹100 to Shop."),
        )
    }

    @Test
    fun authenticationSecretsCauseImmediateRejection() {
        listOf(
            "OTP 123456 for payment of ₹100. Do not share it.",
            "Use UPI PIN to complete payment of ₹100.",
            "CVV 123 was requested for ₹100 payment.",
            "Your login code is 123456 for a ₹100 payment.",
        ).forEach { text ->
            assertEquals(
                NotificationParseResult.Unrecognized(
                    UnrecognizedReason.SENSITIVE_AUTHENTICATION_CONTENT,
                ),
                parse(text = text),
            )
        }
    }

    @Test
    fun malformedNegativeZeroAndOverflowingAmounts_areRejected() {
        listOf(
            "You paid ₹12,34 to Fresh Mart.",
            "You paid ₹1,2,50.75 to Fresh Mart.",
            "You paid ₹100.123 to Fresh Mart.",
            "You paid ₹100/- to Fresh Mart.",
            "You paid ₹-100 to Fresh Mart.",
            "You paid ₹0 to Fresh Mart.",
            "You paid ₹1,00,00,00,000 to Fresh Mart.",
        ).forEach { text ->
            assertEquals(
                "input: $text",
                NotificationParseResult.Unrecognized(UnrecognizedReason.INVALID_AMOUNT),
                parse(text = text),
            )
        }
    }

    @Test
    fun absentMerchantAndReference_areNotFabricated() {
        val candidate = parseCandidate(text = "₹100 was debited successfully.")

        assertNull(candidate.merchantOrCounterparty)
        assertNull(candidate.normalizedReference)
        assertEquals(ClassificationConfidence.MEDIUM, candidate.confidence)
    }

    @Test
    fun multipleReferences_areAmbiguous() {
        assertAmbiguous(
            "You paid ₹100 to Fresh Mart. UPI Ref: SYNTH100001. UTR: SYNTH100002.",
            AmbiguousReason.MULTIPLE_REFERENCES,
        )
    }

    @Test
    fun outputDoesNotRetainRawNotificationOrNotificationKey() {
        val raw = "You paid ₹100 to Privacy Shop using card ending 4321."
        val key = "private-notification-key"
        val result = parse(text = raw, notificationKey = key)

        val rendered = result.toString()
        assertFalse(rendered.contains(raw))
        assertFalse(rendered.contains(key))
        assertFalse(rendered.contains("4321"))
        assertTrue(rendered.contains("Privacy Shop"))
    }

    @Test
    fun receiptTimeIsNotInventedAsTransactionTimeOrAnalyticsDate() {
        val candidate = parseCandidate(
            text = "You paid ₹100 to Fresh Mart.",
            notificationReceivedAtMillis = 1_700_000_000_000L,
        )

        assertEquals(1_700_000_000_000L, candidate.timestamps.notificationReceivedAtMillis)
        assertNull(candidate.timestamps.transactionOccurredAtMillis)
        assertNull(candidate.timestamps.transactionDate)
    }

    private fun assertAmbiguous(text: String, reason: AmbiguousReason) {
        assertEquals(
            NotificationParseResult.Ambiguous(reason, PaymentNotificationSource.GOOGLE_PAY),
            parse(text = text),
        )
    }

    private fun parseCandidate(
        sourcePackageName: String = packageName,
        title: String? = null,
        text: String? = null,
        expandedText: String? = null,
        notificationReceivedAtMillis: Long = 1_000L,
        notificationId: Int? = 7,
        notificationKey: String? = "synthetic-key",
    ): TransactionCandidate {
        val result = parse(
            sourcePackageName = sourcePackageName,
            title = title,
            text = text,
            expandedText = expandedText,
            notificationReceivedAtMillis = notificationReceivedAtMillis,
            notificationId = notificationId,
            notificationKey = notificationKey,
        )
        assertTrue("Expected candidate, got $result", result is NotificationParseResult.Candidate)
        return (result as NotificationParseResult.Candidate).candidate
    }

    private fun parse(
        sourcePackageName: String = packageName,
        title: String? = null,
        text: String? = null,
        expandedText: String? = null,
        notificationReceivedAtMillis: Long = 1_000L,
        notificationId: Int? = 7,
        notificationKey: String? = "synthetic-key",
    ): NotificationParseResult = TransactionNotificationParser.parse(
        PaymentNotificationInput(
            sourcePackageName = sourcePackageName,
            title = title,
            text = text,
            expandedText = expandedText,
            notificationReceivedAtMillis = notificationReceivedAtMillis,
            notificationId = notificationId,
            notificationKey = notificationKey,
        ),
    )
}
