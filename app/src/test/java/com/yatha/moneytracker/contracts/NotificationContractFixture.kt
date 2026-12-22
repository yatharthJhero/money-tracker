package com.yatha.moneytracker.contracts

import com.yatha.moneytracker.domain.detection.AmbiguousReason
import com.yatha.moneytracker.domain.detection.DetectedTransactionStatus
import com.yatha.moneytracker.domain.detection.TransactionDirection
import com.yatha.moneytracker.domain.detection.UnrecognizedReason

enum class FixtureEvidenceKind {
    SYNTHETIC,
    VERIFIED_REAL_WORLD,
}

sealed interface ExpectedParserResult {
    data class Candidate(
        val amountPaise: Long,
        val direction: TransactionDirection,
        val status: DetectedTransactionStatus,
        val merchantOrRecipient: String?,
    ) : ExpectedParserResult

    data class Unrecognized(val reason: UnrecognizedReason) : ExpectedParserResult

    data class Ambiguous(val reason: AmbiguousReason) : ExpectedParserResult
}

/**
 * Versioned metadata envelope for a source contract. Null version/API means genuinely unknown;
 * these values must never be guessed. Synthetic and verified fixtures live in different objects.
 */
data class NotificationContractFixture(
    val id: String,
    val applicationPackage: String,
    val applicationVersion: String?,
    val androidApiLevel: Int?,
    val locale: String,
    val evidenceKind: FixtureEvidenceKind,
    val evidenceSource: String,
    val redactedTitle: String?,
    val redactedBody: String?,
    val expectedParserResult: ExpectedParserResult,
    val knownLimitations: String,
) {
    val expectedAmountPaise: Long?
        get() = (expectedParserResult as? ExpectedParserResult.Candidate)?.amountPaise

    val expectedDirection: TransactionDirection?
        get() = (expectedParserResult as? ExpectedParserResult.Candidate)?.direction

    val expectedStatus: DetectedTransactionStatus?
        get() = (expectedParserResult as? ExpectedParserResult.Candidate)?.status

    val expectedMerchantOrRecipient: String?
        get() = (expectedParserResult as? ExpectedParserResult.Candidate)?.merchantOrRecipient
}
