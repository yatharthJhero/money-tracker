package com.yatha.moneytracker.notifications

import com.yatha.moneytracker.domain.detection.NotificationParseResult
import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import com.yatha.moneytracker.domain.detection.UnrecognizedReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationIntakeCoordinatorTest {
    @Test
    fun productionModeRejectsEverySyntheticOnlyProfileBeforeParsing() {
        val result = NotificationIntakeCoordinator().process(snapshot())

        assertEquals(NotificationIntakeResult.ProfileNotProductionReady, result)
    }

    @Test
    fun syntheticTestModeMapsSupportedSourceIntoExistingParser() {
        val result = syntheticCoordinator().process(snapshot())

        assertTrue(result is NotificationIntakeResult.Processed)
        val processed = result as NotificationIntakeResult.Processed
        assertEquals(NotificationDeliveryDisposition.NEW, processed.delivery)
        val candidate = (processed.parseResult as NotificationParseResult.Candidate).candidate
        assertEquals(10_000L, candidate.amountPaise)
        assertEquals(PaymentNotificationSource.GOOGLE_PAY, candidate.source)
        assertEquals("Fictional Cafe", candidate.merchantOrCounterparty)
    }

    @Test
    fun unsupportedPackageIsRejected() {
        val result = syntheticCoordinator().process(
            snapshot(sourcePackageName = "com.example.unrelated"),
        )

        assertEquals(NotificationIntakeResult.UnsupportedSource, result)
    }

    @Test
    fun missingNotificationTextIsHandledAsExplicitUnrecognizedResult() {
        val result = syntheticCoordinator().process(
            snapshot(title = null, text = null, expandedText = null),
        ) as NotificationIntakeResult.Processed

        assertEquals(
            NotificationParseResult.Unrecognized(UnrecognizedReason.EMPTY_CONTENT),
            result.parseResult,
        )
    }

    @Test
    fun malformedAmountIsHandledWithoutThrowing() {
        val result = syntheticCoordinator().process(
            snapshot(text = "You paid ₹12,34 to Fictional Cafe."),
        ) as NotificationIntakeResult.Processed

        assertEquals(
            NotificationParseResult.Unrecognized(UnrecognizedReason.INVALID_AMOUNT),
            result.parseResult,
        )
    }

    @Test
    fun otpAndCredentialContentReachesExistingSecretRejectionRule() {
        listOf(
            "OTP 123456 for payment of ₹100.",
            "Use your UPI PIN to complete payment of ₹100.",
            "Password verification for payment of ₹100.",
        ).forEachIndexed { index, text ->
            val result = syntheticCoordinator().process(
                snapshot(text = text, notificationKey = "secret-$index"),
            ) as NotificationIntakeResult.Processed
            assertEquals(
                NotificationParseResult.Unrecognized(
                    UnrecognizedReason.SENSITIVE_AUTHENTICATION_CONTENT,
                ),
                result.parseResult,
            )
        }
    }

    @Test
    fun repeatedDeliveryIsDroppedButSameKeyUpdateIsProcessed() {
        val coordinator = syntheticCoordinator()
        val original = snapshot()

        val first = coordinator.process(original) as NotificationIntakeResult.Processed
        val replay = coordinator.process(original)
        val update = coordinator.process(
            original.copy(text = "You paid ₹200 to Fictional Cafe."),
        ) as NotificationIntakeResult.Processed

        assertEquals(NotificationDeliveryDisposition.NEW, first.delivery)
        assertEquals(NotificationIntakeResult.RepeatedDelivery, replay)
        assertEquals(NotificationDeliveryDisposition.UPDATED, update.delivery)
        assertEquals(
            20_000L,
            (update.parseResult as NotificationParseResult.Candidate).candidate.amountPaise,
        )
    }

    @Test
    fun missingKeyAndIdUseSafeFallbackIdentity() {
        val result = syntheticCoordinator().process(
            snapshot(notificationKey = null, notificationId = null),
        )

        assertTrue(result is NotificationIntakeResult.Processed)
    }

    @Test
    fun snapshotToParserInputPreservesOnlyStructuredFields() {
        val snapshot = snapshot(
            title = "Synthetic title",
            text = "You paid ₹100 to Fictional Cafe.",
            expandedText = "Synthetic expanded text",
            notificationPostTimeMillis = 42L,
            notificationId = 11,
            notificationKey = "synthetic-key",
        )

        val input = snapshot.toParserInput()

        assertEquals(snapshot.sourcePackageName, input.sourcePackageName)
        assertEquals(snapshot.title, input.title)
        assertEquals(snapshot.text, input.text)
        assertEquals(snapshot.expandedText, input.expandedText)
        assertEquals(42L, input.notificationReceivedAtMillis)
        assertEquals(11, input.notificationId)
        assertEquals("synthetic-key", input.notificationKey)
    }

    private fun syntheticCoordinator() = NotificationIntakeCoordinator(
        mode = NotificationProcessingMode.SYNTHETIC_TEST,
    )

    private fun snapshot(
        sourcePackageName: String = PaymentNotificationSource.GOOGLE_PAY.packageName,
        title: String? = "Payment successful",
        text: String? = "You paid ₹100 to Fictional Cafe.",
        expandedText: String? = null,
        notificationPostTimeMillis: Long = 1_000L,
        notificationId: Int? = 7,
        notificationKey: String? = "fictional-key",
    ) = PostedNotificationSnapshot(
        sourcePackageName = sourcePackageName,
        title = title,
        text = text,
        expandedText = expandedText,
        notificationPostTimeMillis = notificationPostTimeMillis,
        notificationId = notificationId,
        notificationKey = notificationKey,
    )
}
