package com.yatha.moneytracker.contracts

import com.yatha.moneytracker.domain.detection.AmbiguousReason
import com.yatha.moneytracker.domain.detection.DetectedTransactionStatus
import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import com.yatha.moneytracker.domain.detection.TransactionDirection
import com.yatha.moneytracker.domain.detection.UnrecognizedReason

object SyntheticGooglePayNotificationContracts {
    private const val packageName = "com.google.android.apps.nbu.paisa.user"
    private const val evidence = "FICTIONAL_TEST_FIXTURE_NOT_OBSERVED_ON_A_DEVICE"
    private const val limitation =
        "Synthetic English wording only; it is not evidence of a Google Pay Android notification format."

    val fixtures = listOf(
        fixture(
            id = "outgoing-success",
            title = "Payment successful",
            body = "You paid ₹100 to Fictional Cafe. UPI Ref: SYNTH100001.",
            expected = ExpectedParserResult.Candidate(
                10_000L,
                TransactionDirection.OUTGOING,
                DetectedTransactionStatus.SUCCESSFUL,
                "Fictional Cafe",
            ),
        ),
        fixture(
            id = "incoming-success",
            title = "Money received",
            body = "You received ₹49.50 from Fictional Friend. Ref: SYNTH495001.",
            expected = ExpectedParserResult.Candidate(
                4_950L,
                TransactionDirection.INCOMING,
                DetectedTransactionStatus.SUCCESSFUL,
                "Fictional Friend",
            ),
        ),
        fixture(
            id = "outgoing-failed",
            title = "Payment failed",
            body = "Payment of ₹100 to Fictional Cafe failed.",
            expected = ExpectedParserResult.Candidate(
                10_000L,
                TransactionDirection.OUTGOING,
                DetectedTransactionStatus.FAILED,
                null,
            ),
        ),
        fixture(
            id = "outgoing-pending",
            title = "Payment pending",
            body = "Payment of ₹100 to Fictional Cafe is pending.",
            expected = ExpectedParserResult.Candidate(
                10_000L,
                TransactionDirection.OUTGOING,
                DetectedTransactionStatus.PENDING,
                null,
            ),
        ),
        fixture(
            id = "refund",
            title = "Refund processed",
            body = "Refund of ₹49.50 was successful.",
            expected = ExpectedParserResult.Candidate(
                4_950L,
                TransactionDirection.INCOMING,
                DetectedTransactionStatus.REFUNDED,
                null,
            ),
        ),
        fixture(
            id = "reversal",
            title = "Payment reversed",
            body = "Payment of ₹100 was reversed.",
            expected = ExpectedParserResult.Candidate(
                10_000L,
                TransactionDirection.INCOMING,
                DetectedTransactionStatus.REVERSED,
                null,
            ),
        ),
        fixture(
            id = "promotion",
            title = "Reward unlocked",
            body = "You earned ₹5 cashback and a scratch card.",
            expected = ExpectedParserResult.Unrecognized(
                UnrecognizedReason.CASHBACK_REWARD_OR_PROMOTION,
            ),
        ),
        fixture(
            id = "balance-summary",
            title = "Account update",
            body = "₹100 debited. Available balance is ₹8,500.50.",
            expected = ExpectedParserResult.Unrecognized(
                UnrecognizedReason.BALANCE_OR_ACCOUNT_SUMMARY,
            ),
        ),
        fixture(
            id = "payment-request",
            title = "Payment request",
            body = "Fictional Shop requested ₹100 from you.",
            expected = ExpectedParserResult.Ambiguous(
                AmbiguousReason.MISSING_OR_AMBIGUOUS_STATUS,
            ),
        ),
        fixture(
            id = "authentication-otp",
            title = "Verification code",
            body = "OTP 123456 is for a payment of ₹100. Do not share it.",
            expected = ExpectedParserResult.Unrecognized(
                UnrecognizedReason.SENSITIVE_AUTHENTICATION_CONTENT,
            ),
        ),
        fixture(
            id = "malformed-amount",
            title = "Payment update",
            body = "You paid ₹12,34 to Fictional Cafe.",
            expected = ExpectedParserResult.Unrecognized(UnrecognizedReason.INVALID_AMOUNT),
        ),
        fixture(
            id = "unsupported-ambiguous",
            title = "Transfer update",
            body = "₹100 transfer notification.",
            expected = ExpectedParserResult.Ambiguous(
                AmbiguousReason.MISSING_OR_AMBIGUOUS_STATUS,
            ),
        ),
    )

    private fun fixture(
        id: String,
        title: String?,
        body: String?,
        expected: ExpectedParserResult,
    ) = NotificationContractFixture(
        id = id,
        applicationPackage = packageName,
        applicationVersion = null,
        androidApiLevel = null,
        locale = "en-IN",
        evidenceKind = FixtureEvidenceKind.SYNTHETIC,
        evidenceSource = evidence,
        redactedTitle = title,
        redactedBody = body,
        expectedParserResult = expected,
        knownLimitations = limitation,
    )
}

/** Empty by design until owner-approved, redacted device evidence has completed review. */
object VerifiedGooglePayNotificationContracts {
    val fixtures: List<NotificationContractFixture> = emptyList()
}
