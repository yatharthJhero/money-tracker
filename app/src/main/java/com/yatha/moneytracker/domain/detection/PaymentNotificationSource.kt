package com.yatha.moneytracker.domain.detection

/**
 * A payment application whose package identity has been checked against its official Google
 * Play listing. This does not mean that the application's notification text format is verified
 * or stable; all patterns in this milestone are synthetic-only.
 */
enum class PaymentNotificationSource(val packageName: String) {
    GOOGLE_PAY("com.google.android.apps.nbu.paisa.user"),
    PHONEPE("com.phonepe.app"),
    PAYTM("net.one97.paytm"),
    CRED("com.dreamplug.androidapp"),
}

enum class NotificationPatternEvidence {
    /** Covered only by fictional test fixtures; not a real-world compatibility claim. */
    SYNTHETIC_FIXTURES_ONLY,

    /** Reserved for a source/version/locale contract backed by reviewed, consented evidence. */
    VERIFIED_REAL_WORLD,
}

data class PaymentSourceProfile(
    val source: PaymentNotificationSource,
    val packageName: String,
    val patternEvidence: NotificationPatternEvidence,
) {
    /** Production notification intake must remain closed until real format evidence exists. */
    val isProductionReady: Boolean
        get() = patternEvidence == NotificationPatternEvidence.VERIFIED_REAL_WORLD
}

/** Conservative package allowlist. Unknown packages, including all bank apps, are rejected. */
object PaymentSourceRegistry {
    private val profilesByPackage = PaymentNotificationSource.entries.associate { source ->
        source.packageName to PaymentSourceProfile(
            source = source,
            packageName = source.packageName,
            patternEvidence = NotificationPatternEvidence.SYNTHETIC_FIXTURES_ONLY,
        )
    }

    fun find(packageName: String): PaymentSourceProfile? = profilesByPackage[packageName]

    fun profiles(): List<PaymentSourceProfile> = profilesByPackage.values.toList()
}
