package com.yatha.moneytracker.contracts

import com.yatha.moneytracker.domain.detection.NotificationParseResult
import com.yatha.moneytracker.domain.detection.PaymentNotificationInput
import com.yatha.moneytracker.domain.detection.TransactionNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GooglePayNotificationContractTest {
    @Test
    fun everySyntheticContractMatchesItsExpectedParserResult() {
        SyntheticGooglePayNotificationContracts.fixtures.forEachIndexed { index, fixture ->
            val actual = TransactionNotificationParser.parse(
                PaymentNotificationInput(
                    sourcePackageName = fixture.applicationPackage,
                    title = fixture.redactedTitle,
                    text = fixture.redactedBody,
                    expandedText = null,
                    notificationReceivedAtMillis = 1_000L + index,
                    notificationId = index,
                    notificationKey = "synthetic-contract-${fixture.id}",
                ),
            )
            when (val expected = fixture.expectedParserResult) {
                is ExpectedParserResult.Candidate -> {
                    assertTrue("${fixture.id}: $actual", actual is NotificationParseResult.Candidate)
                    val candidate = (actual as NotificationParseResult.Candidate).candidate
                    assertEquals(fixture.id, expected.amountPaise, candidate.amountPaise)
                    assertEquals(fixture.id, expected.direction, candidate.direction)
                    assertEquals(fixture.id, expected.status, candidate.status)
                    assertEquals(fixture.id, expected.merchantOrRecipient, candidate.merchantOrCounterparty)
                }
                is ExpectedParserResult.Unrecognized -> assertEquals(
                    fixture.id,
                    NotificationParseResult.Unrecognized(expected.reason),
                    actual,
                )
                is ExpectedParserResult.Ambiguous -> assertEquals(
                    fixture.id,
                    NotificationParseResult.Ambiguous(
                        expected.reason,
                        com.yatha.moneytracker.domain.detection.PaymentNotificationSource.GOOGLE_PAY,
                    ),
                    actual,
                )
            }
        }
    }

    @Test
    fun fixtureMetadataIsCompleteAndExplicitlySynthetic() {
        SyntheticGooglePayNotificationContracts.fixtures.forEach { fixture ->
            assertTrue(fixture.id.isNotBlank())
            assertTrue(fixture.applicationPackage.isNotBlank())
            assertTrue(fixture.locale.isNotBlank())
            assertEquals(FixtureEvidenceKind.SYNTHETIC, fixture.evidenceKind)
            assertTrue(fixture.evidenceSource.contains("NOT_OBSERVED"))
            assertTrue(fixture.knownLimitations.contains("not evidence"))
            if (fixture.expectedParserResult is ExpectedParserResult.Candidate) {
                assertTrue(fixture.expectedAmountPaise != null)
                assertTrue(fixture.expectedDirection != null)
                assertTrue(fixture.expectedStatus != null)
            }
        }
    }

    @Test
    fun verifiedContractsRemainPhysicallySeparateAndEmpty() {
        assertTrue(VerifiedGooglePayNotificationContracts.fixtures.isEmpty())
        assertTrue(
            SyntheticGooglePayNotificationContracts.fixtures.none {
                it.evidenceKind == FixtureEvidenceKind.VERIFIED_REAL_WORLD
            },
        )
    }
}
