package com.yatha.moneytracker.notifications

import com.yatha.moneytracker.domain.detection.PaymentNotificationSource
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationWorkProcessorTest {
    @Test
    fun submitDefersParsingToWorkerDispatcherInsteadOfCallerThread() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val results = mutableListOf<NotificationIntakeResult>()
        val processor = NotificationWorkProcessor(
            coordinator = NotificationIntakeCoordinator(NotificationProcessingMode.SYNTHETIC_TEST),
            dispatcher = dispatcher,
            onProcessed = results::add,
        )

        assertTrue(processor.submit(snapshot()))
        assertTrue("Parsing must not run synchronously in the callback", results.isEmpty())

        testScheduler.runCurrent()
        assertEquals(1, results.size)
        processor.close()
    }

    @Test
    fun closeRejectsNewWorkAndCancelsQueuedRawSnapshots() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val results = mutableListOf<NotificationIntakeResult>()
        val processor = NotificationWorkProcessor(
            coordinator = NotificationIntakeCoordinator(NotificationProcessingMode.SYNTHETIC_TEST),
            dispatcher = dispatcher,
            onProcessed = results::add,
        )

        assertTrue(processor.submit(snapshot()))
        processor.close()
        assertFalse(processor.submit(snapshot().copy(notificationKey = "after-close")))
        testScheduler.runCurrent()
        assertTrue(results.isEmpty())
    }

    private fun snapshot() = PostedNotificationSnapshot(
        sourcePackageName = PaymentNotificationSource.GOOGLE_PAY.packageName,
        title = null,
        text = "You paid ₹100 to Fictional Cafe.",
        expandedText = null,
        notificationPostTimeMillis = 1_000L,
        notificationId = 7,
        notificationKey = "worker-key",
    )
}
