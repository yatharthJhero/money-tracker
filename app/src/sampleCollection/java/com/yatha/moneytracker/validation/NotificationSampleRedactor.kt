package com.yatha.moneytracker.validation

/** Deterministic first-pass redaction. Every retained sample still requires manual review. */
internal object NotificationSampleRedactor {
    private val upiOrEmailIdentifier = Regex(
        """(?i)(?<![A-Z0-9._%+-])[A-Z0-9._%+-]{2,}@[A-Z][A-Z0-9.-]{1,}(?![A-Z0-9.-])""",
    )
    private val phoneNumber = Regex(
        """(?<!\d)(?:(?:\+?91)[ -]?)?[6-9]\d{4}[ -]?\d{5}(?!\d)""",
    )
    private val explicitReference = Regex(
        """(?i)\b(?:UPI\s+(?:ref|reference)|UTR|transaction\s+id|txn\s+id|reference|ref)\s*[:#-]?\s*[A-Z0-9][A-Z0-9 _/-]{5,47}(?=\s*(?:[.!;,]|$))""",
    )
    private val accountOrCard = Regex(
        """(?i)\b(?:a/?c|account|acct|card)\s*(?:(?:no|number|ending|end(?:ing)?\s+in)\s*)?[:#-]?\s*(?:[X*]{2,}[ -]*)?[0-9X*][0-9X* -]{2,18}""",
    )
    private val labelledPersonalIdentifier = Regex(
        """(?i)\b(?:PAN|IFSC|customer\s+id|user\s+id|beneficiary\s+id|Aadhaar)\s*[:#-]?\s*[A-Z0-9][A-Z0-9 -]{5,24}""",
    )
    private val maskedNumber = Regex("""(?i)(?:[X*]{2,}[ -]*)+[0-9]{2,4}""")
    private val longNumber = Regex("""(?<!\d)[0-9]{9,18}(?!\d)""")
    private val webAddress = Regex("""(?i)\bhttps?://\S+|\bwww\.\S+""")

    fun redact(value: String?): String? {
        val original = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return original
            .replace(webAddress, "[REDACTED_URL]")
            .replace(upiOrEmailIdentifier, "[REDACTED_IDENTIFIER]")
            .replace(phoneNumber, "[REDACTED_PHONE]")
            .replace(explicitReference, "Reference: [REDACTED_REFERENCE]")
            .replace(accountOrCard, "Account/card: [REDACTED_ACCOUNT]")
            .replace(labelledPersonalIdentifier, "Identifier: [REDACTED_IDENTIFIER]")
            .replace(maskedNumber, "[REDACTED_ACCOUNT]")
            .replace(longNumber, "[REDACTED_NUMBER]")
            .replace(Regex("""[ \t]+"""), " ")
            .trim()
            .takeIf(String::isNotEmpty)
    }
}
