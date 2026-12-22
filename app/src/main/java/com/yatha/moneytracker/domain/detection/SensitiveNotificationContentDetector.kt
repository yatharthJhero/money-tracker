package com.yatha.moneytracker.domain.detection

/**
 * Conservative, Android-independent rejection gate for authentication and secret-bearing text.
 * A match is rejected before the sample lab redacts or retains any notification fields.
 */
object SensitiveNotificationContentDetector {
    private val authenticationTerms = Regex(
        """(?i)\b(?:otp|one[ -]?time password|upi[ -]?pin|m[ -]?pin|pin|password|passcode|cvv|verification code|login code|security code|authentication code|auth code|authori[sz]ation code)\b""",
    )
    private val actionWithNumericSecret = Regex(
        """(?i)\b(?:use|enter|share|type)\s+[0-9]{4,8}\b.{0,48}\b(?:verify|authori[sz]e|authenticate|login|payment|transaction)\b""",
    )
    private val doNotShareNumericSecret = Regex(
        """(?i)\b[0-9]{4,8}\b.{0,48}\b(?:do not share|don't share|never share)\b""",
    )

    fun containsSecret(content: String): Boolean =
        authenticationTerms.containsMatchIn(content) ||
            actionWithNumericSecret.containsMatchIn(content) ||
            doNotShareNumericSecret.containsMatchIn(content)
}
