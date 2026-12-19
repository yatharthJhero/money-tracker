package com.yatha.moneytracker.domain.detection

import com.yatha.moneytracker.domain.money.AmountParseResult
import com.yatha.moneytracker.domain.money.RupeeAmountParser
import java.security.MessageDigest
import java.util.Locale

/**
 * Deterministic, Android-independent parser for synthetic INR payment-notification patterns.
 *
 * It performs no I/O, logging, persistence, network access or automatic expense creation.
 */
object TransactionNotificationParser {
    private const val CURRENCY_CODE = "INR"
    private const val MAX_MERCHANT_LENGTH = 64

    private val currencyMarker = Regex("""(?i)(?:₹|\bINR\b|\bRs\.?)""")
    private val amountToken = Regex(
        """(?i)(?:₹|\bINR\b|\bRs\.?)\s*([+-]?[0-9][0-9,]*(?:\.[0-9]*)?)(?![0-9A-Za-z.,/+-])""",
    )
    private val indianGroupedWhole = Regex("""(?:[0-9]{1,3}|[0-9]{1,2}(?:,[0-9]{2})*),[0-9]{3}""")

    private val sensitiveContent = Regex(
        """(?i)\b(?:otp|one[ -]?time password|upi pin|password|passcode|cvv|verification code|login code)\b""",
    )
    private val promotionContent = Regex(
        """(?i)\b(?:cashback|cash back|reward(?:s|ed)?|offer|coupon|scratch card|win|won)\b""",
    )
    private val balanceContent = Regex(
        """(?i)\b(?:available balance|avl\.? bal(?:ance)?|account balance|current balance|closing balance)\b""",
    )

    private val failedStatus = Regex("""(?i)\b(?:failed|declined|unsuccessful|could not|couldn't)\b""")
    private val pendingStatus = Regex("""(?i)\b(?:pending|processing|in progress|awaiting)\b""")
    private val refundStatus = Regex("""(?i)\b(?:refund|refunded)\b""")
    private val reversalStatus = Regex("""(?i)\b(?:reversal|reversed)\b""")
    private val successfulStatus = Regex(
        """(?i)\b(?:paid|sent|debited|credited|received|successful|successfully|completed)\b""",
    )

    private val outgoingDirection = Regex(
        """(?i)\b(?:paid|sent|debited|spent|transferred)\b|\b(?:payment|transfer)\s+(?:of\s+[^.]+?\s+)?to\b""",
    )
    private val incomingDirection = Regex("""(?i)\b(?:received|credited|refund|refunded|reversal|reversed)\b""")

    private val referencePattern = Regex(
        """(?i)\b(?:UPI\s+(?:ref|reference)|UTR|transaction\s+id|txn\s+id|reference|ref)\s*[:#-]?\s*([A-Z0-9][A-Z0-9 -]{5,47})(?=\s*(?:[.!;,]|$))""",
    )

    private val amountExpression =
        """(?:₹|\bINR\b|\bRs\.?)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?"""
    private val merchantPatterns = listOf(
        Regex(
            """(?i)\b(?:paid|sent|transferred)\s+$amountExpression\s+(?:successfully\s+)?to\s+(.+?)(?=\s+(?:successfully|on|via|using|upi\s+(?:ref|reference)|utr|transaction\s+id|txn\s+id|ref(?:erence)?)\b|[.!;]|$)""",
        ),
        Regex(
            """(?i)$amountExpression\s+(?:was\s+)?(?:paid|sent|transferred)\s+to\s+(.+?)(?=\s+(?:successfully|on|via|using|upi\s+(?:ref|reference)|utr|transaction\s+id|txn\s+id|ref(?:erence)?)\b|[.!;]|$)""",
        ),
        Regex(
            """(?i)\b(?:received)\s+$amountExpression\s+from\s+(.+?)(?=\s+(?:successfully|on|via|using|upi\s+(?:ref|reference)|utr|transaction\s+id|txn\s+id|ref(?:erence)?)\b|[.!;]|$)""",
        ),
    )

    fun parse(input: PaymentNotificationInput): NotificationParseResult {
        val profile = PaymentSourceRegistry.find(input.sourcePackageName)
            ?: return NotificationParseResult.Unrecognized(UnrecognizedReason.UNSUPPORTED_SOURCE)

        val content = listOfNotNull(input.title, input.text, input.expandedText)
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .joinToString(". ")
        if (content.isBlank()) {
            return NotificationParseResult.Unrecognized(UnrecognizedReason.EMPTY_CONTENT)
        }
        if (sensitiveContent.containsMatchIn(content)) {
            return NotificationParseResult.Unrecognized(UnrecognizedReason.SENSITIVE_AUTHENTICATION_CONTENT)
        }
        if (promotionContent.containsMatchIn(content)) {
            return NotificationParseResult.Unrecognized(UnrecognizedReason.CASHBACK_REWARD_OR_PROMOTION)
        }
        if (balanceContent.containsMatchIn(content)) {
            return NotificationParseResult.Unrecognized(UnrecognizedReason.BALANCE_OR_ACCOUNT_SUMMARY)
        }

        val amountMatches = amountToken.findAll(content).toList()
        if (amountMatches.isEmpty()) {
            val reason = if (currencyMarker.containsMatchIn(content)) {
                UnrecognizedReason.INVALID_AMOUNT
            } else {
                UnrecognizedReason.MISSING_AMOUNT
            }
            return NotificationParseResult.Unrecognized(reason)
        }

        val parsedAmounts = amountMatches.map { match -> parseAmount(match.groupValues[1]) }
        if (parsedAmounts.any { it == null }) {
            return NotificationParseResult.Unrecognized(UnrecognizedReason.INVALID_AMOUNT)
        }
        val distinctAmounts = parsedAmounts.filterNotNull().distinct()
        if (distinctAmounts.size != 1) {
            return NotificationParseResult.Ambiguous(AmbiguousReason.MULTIPLE_AMOUNTS, profile.source)
        }

        val status = classifyStatus(content)
            ?: return NotificationParseResult.Ambiguous(statusAmbiguity(content), profile.source)
        val direction = classifyDirection(content, status)
            ?: return NotificationParseResult.Ambiguous(directionAmbiguity(content), profile.source)

        val references = referencePattern.findAll(content)
            .map { normalizeReference(it.groupValues[1]) }
            .filter { it.length >= 6 }
            .distinct()
            .toList()
        if (references.size > 1) {
            return NotificationParseResult.Ambiguous(AmbiguousReason.MULTIPLE_REFERENCES, profile.source)
        }
        val reference = references.singleOrNull()
        val merchant = extractMerchant(content)
        val amountPaise = distinctAmounts.single()
        val notificationIdentityHash = notificationIdentityHash(input)
        val duplicateFingerprint = sha256(
            listOf(
                "fingerprint-v1",
                profile.source.name,
                amountPaise.toString(),
                CURRENCY_CODE,
                normalizeForMatching(merchant),
                direction.name,
                status.name,
                reference.orEmpty(),
            ).joinToString("|"),
        )

        return NotificationParseResult.Candidate(
            TransactionCandidate(
                candidateId = "candidate_$notificationIdentityHash",
                source = profile.source,
                amountPaise = amountPaise,
                currencyCode = CURRENCY_CODE,
                merchantOrCounterparty = merchant,
                direction = direction,
                status = status,
                normalizedReference = reference,
                notificationIdentityHash = notificationIdentityHash,
                duplicateFingerprint = duplicateFingerprint,
                timestamps = CandidateTimestamps(
                    notificationReceivedAtMillis = input.notificationReceivedAtMillis,
                ),
                confidence = if (merchant != null || reference != null) {
                    ClassificationConfidence.HIGH
                } else {
                    ClassificationConfidence.MEDIUM
                },
            ),
        )
    }

    private fun parseAmount(token: String): Long? {
        if (token.startsWith('+') || token.startsWith('-')) return null
        val wholePart = token.substringBefore('.')
        if (wholePart.contains(',') && !indianGroupedWhole.matches(wholePart)) return null
        return when (val result = RupeeAmountParser.parse(token.replace(",", ""))) {
            is AmountParseResult.Valid -> result.paise
            is AmountParseResult.Invalid -> null
        }
    }

    private fun classifyStatus(content: String): DetectedTransactionStatus? {
        val specialStatuses = buildList {
            if (refundStatus.containsMatchIn(content)) add(DetectedTransactionStatus.REFUNDED)
            if (reversalStatus.containsMatchIn(content)) add(DetectedTransactionStatus.REVERSED)
        }
        if (specialStatuses.size == 1) return specialStatuses.single()
        if (specialStatuses.size > 1) return null

        val ordinaryStatuses = buildList {
            if (failedStatus.containsMatchIn(content)) add(DetectedTransactionStatus.FAILED)
            if (pendingStatus.containsMatchIn(content)) add(DetectedTransactionStatus.PENDING)
            if (successfulStatus.containsMatchIn(content)) add(DetectedTransactionStatus.SUCCESSFUL)
        }
        return ordinaryStatuses.distinct().singleOrNull()
    }

    private fun statusAmbiguity(content: String): AmbiguousReason {
        val markerCount = listOf(failedStatus, pendingStatus, refundStatus, reversalStatus, successfulStatus)
            .count { it.containsMatchIn(content) }
        return if (markerCount > 1) {
            AmbiguousReason.CONFLICTING_STATUS
        } else {
            AmbiguousReason.MISSING_OR_AMBIGUOUS_STATUS
        }
    }

    private fun classifyDirection(
        content: String,
        status: DetectedTransactionStatus,
    ): TransactionDirection? {
        if (status == DetectedTransactionStatus.REFUNDED || status == DetectedTransactionStatus.REVERSED) {
            return TransactionDirection.INCOMING
        }
        val directions = buildList {
            if (outgoingDirection.containsMatchIn(content)) add(TransactionDirection.OUTGOING)
            if (incomingDirection.containsMatchIn(content)) add(TransactionDirection.INCOMING)
        }
        return directions.distinct().singleOrNull()
    }

    private fun directionAmbiguity(content: String): AmbiguousReason {
        val markerCount = listOf(outgoingDirection, incomingDirection).count { it.containsMatchIn(content) }
        return if (markerCount > 1) {
            AmbiguousReason.CONFLICTING_DIRECTION
        } else {
            AmbiguousReason.MISSING_OR_AMBIGUOUS_DIRECTION
        }
    }

    private fun extractMerchant(content: String): String? {
        val raw = merchantPatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(content)?.groupValues?.get(1)
        } ?: return null
        val cleaned = raw
            .trim()
            .trim(',', ':', '-', ' ')
            .replace(Regex("""\s+"""), " ")
            .take(MAX_MERCHANT_LENGTH)
            .trim()
        return cleaned.takeIf { it.length >= 2 && it.any(Char::isLetterOrDigit) }
    }

    private fun normalizeReference(raw: String): String = raw
        .uppercase(Locale.ROOT)
        .filter(Char::isLetterOrDigit)

    internal fun normalizeForMatching(value: String?): String = value
        ?.lowercase(Locale.ROOT)
        ?.filter(Char::isLetterOrDigit)
        .orEmpty()

    private fun notificationIdentityHash(input: PaymentNotificationInput): String {
        val identity = if (!input.notificationKey.isNullOrBlank()) {
            "key|${input.notificationKey}"
        } else {
            "fallback|${input.notificationId?.toString() ?: "none"}|${input.notificationReceivedAtMillis}"
        }
        return sha256("notification-v1|${input.sourcePackageName}|$identity")
    }

    internal fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(Locale.ROOT, byte.toInt() and 0xff) }
}
