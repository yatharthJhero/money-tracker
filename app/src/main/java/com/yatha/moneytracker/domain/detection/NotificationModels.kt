package com.yatha.moneytracker.domain.detection

import com.yatha.moneytracker.domain.money.RupeeAmountParser
import com.yatha.moneytracker.domain.time.CalendarDate

/**
 * Ephemeral structured input for the pure Kotlin parser.
 *
 * Callers must not persist or log the raw text fields. Parser output contains only the minimum
 * normalized transaction fields needed for review and duplicate assessment.
 */
data class PaymentNotificationInput(
    val sourcePackageName: String,
    val title: String?,
    val text: String?,
    val expandedText: String?,
    val notificationReceivedAtMillis: Long,
    val notificationId: Int? = null,
    val notificationKey: String? = null,
)

enum class TransactionDirection {
    OUTGOING,
    INCOMING,
}

enum class DetectedTransactionStatus {
    SUCCESSFUL,
    FAILED,
    PENDING,
    REFUNDED,
    REVERSED,
}

enum class ClassificationConfidence {
    HIGH,
    MEDIUM,
}

enum class CandidateReviewStatus {
    NEEDS_REVIEW,
    POSSIBLE_DUPLICATE,
    CONFIRMED,
    DISMISSED,
}

/** Whether a classified notification could eventually become an expense after explicit review. */
enum class ExpenseEligibility {
    POTENTIAL_EXPENSE,
    UNSETTLED,
    NOT_AN_EXPENSE,
}

/**
 * Times have deliberately different meanings. Receipt time is never presented as the actual
 * transaction time. The parser leaves actual time/date null unless future verified input supplies
 * them explicitly. Expense analytics obtains its calendar date only during confirmation.
 */
data class CandidateTimestamps(
    val notificationReceivedAtMillis: Long,
    val transactionOccurredAtMillis: Long? = null,
    val transactionDate: CalendarDate? = null,
)

/** Normalized, privacy-minimized candidate. Raw notification content is never retained here. */
data class TransactionCandidate(
    val candidateId: String,
    val source: PaymentNotificationSource,
    val amountPaise: Long,
    val currencyCode: String,
    val merchantOrCounterparty: String?,
    val direction: TransactionDirection,
    val status: DetectedTransactionStatus,
    val normalizedReference: String?,
    val notificationIdentityHash: String,
    val duplicateFingerprint: String,
    val timestamps: CandidateTimestamps,
    val confidence: ClassificationConfidence,
    val reviewStatus: CandidateReviewStatus = CandidateReviewStatus.NEEDS_REVIEW,
) {
    val expenseEligibility: ExpenseEligibility
        get() = when {
            status == DetectedTransactionStatus.SUCCESSFUL &&
                direction == TransactionDirection.OUTGOING -> ExpenseEligibility.POTENTIAL_EXPENSE
            status == DetectedTransactionStatus.FAILED ||
                status == DetectedTransactionStatus.PENDING -> ExpenseEligibility.UNSETTLED
            else -> ExpenseEligibility.NOT_AN_EXPENSE
        }

    init {
        require(amountPaise in 1..RupeeAmountParser.MAX_AMOUNT_PAISE)
        require(currencyCode == "INR")
        require(candidateId.isNotBlank())
        require(notificationIdentityHash.isNotBlank())
        require(duplicateFingerprint.isNotBlank())
        require(merchantOrCounterparty == null || merchantOrCounterparty.isNotBlank())
        require(
            normalizedReference == null ||
                normalizedReference.matches(Regex("""[A-Z0-9]{6,48}""")),
        )
    }
}

enum class UnrecognizedReason {
    UNSUPPORTED_SOURCE,
    EMPTY_CONTENT,
    SENSITIVE_AUTHENTICATION_CONTENT,
    CASHBACK_REWARD_OR_PROMOTION,
    BALANCE_OR_ACCOUNT_SUMMARY,
    MISSING_AMOUNT,
    INVALID_AMOUNT,
}

enum class AmbiguousReason {
    MULTIPLE_AMOUNTS,
    CONFLICTING_STATUS,
    MISSING_OR_AMBIGUOUS_STATUS,
    CONFLICTING_DIRECTION,
    MISSING_OR_AMBIGUOUS_DIRECTION,
    MULTIPLE_REFERENCES,
}

sealed interface NotificationParseResult {
    data class Candidate(val candidate: TransactionCandidate) : NotificationParseResult

    data class Unrecognized(
        val reason: UnrecognizedReason,
    ) : NotificationParseResult

    data class Ambiguous(
        val reason: AmbiguousReason,
        val source: PaymentNotificationSource,
    ) : NotificationParseResult
}
