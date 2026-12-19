package com.yatha.moneytracker.domain.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentSourceRegistryTest {
    @Test
    fun allowlistContainsOnlyIdentityVerifiedPaymentAppPackages() {
        assertEquals(
            setOf(
                "com.google.android.apps.nbu.paisa.user",
                "com.phonepe.app",
                "net.one97.paytm",
                "com.dreamplug.androidapp",
            ),
            PaymentSourceRegistry.profiles().map { it.packageName }.toSet(),
        )
        assertEquals(
            setOf(NotificationPatternEvidence.SYNTHETIC_FIXTURES_ONLY),
            PaymentSourceRegistry.profiles().map { it.patternEvidence }.toSet(),
        )
    }

    @Test
    fun bankAndUnrelatedPackagesAreNotGuessedOrAllowed() {
        assertNull(PaymentSourceRegistry.find("com.example.bank"))
        assertNull(PaymentSourceRegistry.find("com.android.messaging"))
        assertNull(PaymentSourceRegistry.find("com.google.android.gm"))
    }
}
