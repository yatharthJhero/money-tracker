package com.yatha.moneytracker.domain.detection

enum class DuplicateClassification {
    DEFINITE_DUPLICATE,
    POSSIBLE_DUPLICATE,
    DISTINCT,
}

enum class DuplicateReason {
    SAME_NOTIFICATION_REPLAY,
    SAME_NOTIFICATION_UPDATE,
    SAME_SOURCE_REFERENCE,
    CONFLICTING_SAME_SOURCE_REFERENCE,
    CROSS_SOURCE_REFERENCE,
    NEARBY_MATCHING_DETAILS,
    AMOUNT_ONLY_MATCH,
    DIFFERENT_DETAILS,
    OUTSIDE_TIME_WINDOW,
}

data class DuplicateDecision(
    val classification: DuplicateClassification,
    val reason: DuplicateReason,
)

/**
 * Pure pairwise duplicate assessment. It never mutates candidates or existing expenses.
 * Definite results require notification identity or a consistent, source-scoped reference.
 */
object TransactionDuplicateDetector {
    const val POSSIBLE_DUPLICATE_WINDOW_MILLIS: Long = 10L * 60L * 1_000L

    fun assess(
        incoming: TransactionCandidate,
        existing: TransactionCandidate,
    ): DuplicateDecision {
        if (incoming.notificationIdentityHash == existing.notificationIdentityHash) {
            val reason = if (incoming.duplicateFingerprint == existing.duplicateFingerprint) {
                DuplicateReason.SAME_NOTIFICATION_REPLAY
            } else {
                DuplicateReason.SAME_NOTIFICATION_UPDATE
            }
            return DuplicateDecision(DuplicateClassification.DEFINITE_DUPLICATE, reason)
        }

        val sameAmountAndCurrency = incoming.amountPaise == existing.amountPaise &&
            incoming.currencyCode == existing.currencyCode
        val sameDirection = incoming.direction == existing.direction
        val incomingReference = incoming.normalizedReference
        val existingReference = existing.normalizedReference
        if (incomingReference != null && incomingReference == existingReference) {
            if (incoming.source == existing.source) {
                return if (sameAmountAndCurrency && sameDirection) {
                    DuplicateDecision(
                        DuplicateClassification.DEFINITE_DUPLICATE,
                        DuplicateReason.SAME_SOURCE_REFERENCE,
                    )
                } else {
                    DuplicateDecision(
                        DuplicateClassification.POSSIBLE_DUPLICATE,
                        DuplicateReason.CONFLICTING_SAME_SOURCE_REFERENCE,
                    )
                }
            }
            if (sameAmountAndCurrency && sameDirection) {
                return DuplicateDecision(
                    DuplicateClassification.POSSIBLE_DUPLICATE,
                    DuplicateReason.CROSS_SOURCE_REFERENCE,
                )
            }
        }

        if (!sameAmountAndCurrency || !sameDirection) {
            return DuplicateDecision(DuplicateClassification.DISTINCT, DuplicateReason.DIFFERENT_DETAILS)
        }

        val incomingMerchant = TransactionNotificationParser.normalizeForMatching(
            incoming.merchantOrCounterparty,
        )
        val existingMerchant = TransactionNotificationParser.normalizeForMatching(
            existing.merchantOrCounterparty,
        )
        val sameKnownMerchant = incomingMerchant.isNotEmpty() && incomingMerchant == existingMerchant
        if (!sameKnownMerchant) {
            return DuplicateDecision(DuplicateClassification.DISTINCT, DuplicateReason.AMOUNT_ONLY_MATCH)
        }

        val isNearby = withinWindow(
            incoming.timestamps.notificationReceivedAtMillis,
            existing.timestamps.notificationReceivedAtMillis,
            POSSIBLE_DUPLICATE_WINDOW_MILLIS,
        )
        return if (isNearby) {
            DuplicateDecision(
                DuplicateClassification.POSSIBLE_DUPLICATE,
                DuplicateReason.NEARBY_MATCHING_DETAILS,
            )
        } else {
            DuplicateDecision(DuplicateClassification.DISTINCT, DuplicateReason.OUTSIDE_TIME_WINDOW)
        }
    }

    private fun withinWindow(first: Long, second: Long, window: Long): Boolean {
        val lower = if (second < Long.MIN_VALUE + window) Long.MIN_VALUE else second - window
        val upper = if (second > Long.MAX_VALUE - window) Long.MAX_VALUE else second + window
        return first in lower..upper
    }
}
