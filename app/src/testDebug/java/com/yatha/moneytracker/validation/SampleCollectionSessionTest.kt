package com.yatha.moneytracker.validation

import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleCollectionSessionTest {
    private var now = 1_000L
    private val session = SampleCollectionSession(
        elapsedRealtimeMillis = { now },
        sessionDurationMillis = 5_000L,
        maximumSamples = 2,
    )
    private val googlePay = PaymentNotificationSource.GOOGLE_PAY.packageName

    @Test
    fun collectionIsDisabledUntilExactlyOneAllowlistedSourceIsExplicitlySelected() {
        assertFalse(session.accepts(googlePay))
        assertFalse(session.start(emptySet()))
        assertFalse(session.start(setOf(googlePay, PaymentNotificationSource.PHONEPE.packageName)))
        assertFalse(session.start(setOf("com.example.untrusted")))

        assertTrue(session.start(setOf(googlePay)))
        assertTrue(session.accepts(googlePay))
        assertFalse(session.accepts(PaymentNotificationSource.PHONEPE.packageName))
    }

    @Test
    fun clearlyLabelledSyntheticPublisherCanBeSelectedWithoutImpersonatingPaymentApp() {
        assertTrue(session.start(setOf(SYNTHETIC_NOTIFICATION_PUBLISHER_PACKAGE)))

        assertTrue(session.accepts(SYNTHETIC_NOTIFICATION_PUBLISHER_PACKAGE))
        assertFalse(session.accepts(googlePay))
    }

    @Test
    fun expirationAutomaticallyClearsSelectedSourceAndSamples() {
        session.start(setOf(googlePay))
        assertEquals(SampleCaptureResult.CAPTURED, session.capture(input()))

        now = 6_000L

        assertFalse(session.accepts(googlePay))
        assertFalse(session.state.value.active)
        assertNull(session.state.value.selectedPackageName)
        assertTrue(session.state.value.samples.isEmpty())
        assertEquals(SampleSessionEndReason.EXPIRED, session.state.value.lastEndReason)
    }

    @Test
    fun otpAndAuthenticationMessagesAreRejectedWithoutRetainingText() {
        session.start(setOf(googlePay))

        val result = session.capture(
            input(body = "OTP 123456 is for ₹100. Do not share it."),
        )

        assertEquals(SampleCaptureResult.SENSITIVE_CONTENT_REJECTED, result)
        assertTrue(session.state.value.samples.isEmpty())
        assertEquals(1, session.state.value.rejectedSensitiveCount)
        assertFalse(session.state.value.toString().contains("123456"))
    }

    @Test
    fun secretInNonRetainedCollapsedTextStillRejectsTheWholeNotification() {
        session.start(setOf(googlePay))

        val result = session.capture(
            input(body = "Expanded payment details").copy(
                sensitivityCheckOnlyContent = "Use OTP 654321 to verify payment",
            ),
        )

        assertEquals(SampleCaptureResult.SENSITIVE_CONTENT_REJECTED, result)
        assertTrue(session.state.value.samples.isEmpty())
        assertFalse(session.state.value.toString().contains("654321"))
    }

    @Test
    fun identifiersAreRedactedBeforeAnySampleEntersState() {
        session.start(setOf(googlePay))

        session.capture(
            input(
                title = "Paid to person@okbank",
                body = "Sent to +91 98765 43210 from card XX4321. UPI Ref: 123456789012.",
            ),
        )

        val rendered = session.state.value.samples.single().toString()
        assertTrue(rendered.contains("[REDACTED_IDENTIFIER]"))
        assertTrue(rendered.contains("[REDACTED_PHONE]"))
        assertTrue(rendered.contains("[REDACTED_ACCOUNT]"))
        assertTrue(rendered.contains("[REDACTED_REFERENCE]"))
        assertFalse(rendered.contains("person@okbank"))
        assertFalse(rendered.contains("98765"))
        assertFalse(rendered.contains("4321"))
        assertFalse(rendered.contains("123456789012"))
    }

    @Test
    fun exportRequiresManualReviewAndContainsOnlyRedactedMetadata() {
        session.start(setOf(googlePay))
        session.capture(input(body = "You paid ₹100 to person@okbank."))
        assertNull(session.reviewedExportJson())

        val id = session.state.value.samples.single().id
        assertTrue(session.setReviewed(id, true))
        val json = session.reviewedExportJson()

        assertTrue(json!!.contains("\"applicationPackage\": \"$googlePay\""))
        assertTrue(json.contains("[REDACTED_IDENTIFIER]"))
        assertTrue(json.contains(SAMPLE_EVIDENCE_SOURCE))
        assertFalse(json.contains("person@okbank"))
        assertFalse(json.contains("notificationKey"))
    }

    @Test
    fun editingRunsSafeguardsAgainAndInvalidatesReview() {
        session.start(setOf(googlePay))
        session.capture(input())
        val id = session.state.value.samples.single().id
        session.setReviewed(id, true)

        assertTrue(session.updateRedactedText(id, "Payment", "Paid to another@okbank"))
        assertFalse(session.state.value.samples.single().reviewed)
        assertTrue(session.state.value.samples.single().redactedBody!!.contains("[REDACTED_IDENTIFIER]"))
        assertFalse(session.updateRedactedText(id, "OTP 123456", "Payment"))
        assertFalse(session.state.value.toString().contains("123456"))
    }

    @Test
    fun endClearsAllDataAndCapacityIsBounded() {
        session.start(setOf(googlePay))
        assertEquals(SampleCaptureResult.CAPTURED, session.capture(input(body = "First payment")))
        assertEquals(SampleCaptureResult.CAPTURED, session.capture(input(body = "Second payment")))
        assertEquals(SampleCaptureResult.CAPACITY_REACHED, session.capture(input(body = "Third payment")))
        assertEquals(2, session.state.value.samples.size)

        session.end(SampleSessionEndReason.USER_ENDED)

        assertTrue(session.state.value.samples.isEmpty())
        assertFalse(session.state.value.active)
        assertEquals(SampleSessionEndReason.USER_ENDED, session.state.value.lastEndReason)
    }

    private fun input(
        title: String? = "Payment successful",
        body: String? = "You paid ₹100 to Fictional Cafe.",
    ) = NotificationSampleInput(
        sourcePackageName = googlePay,
        applicationVersion = "999.0-synthetic",
        androidApiLevel = 35,
        localeTag = "en-IN",
        title = title,
        body = body,
    )
}
