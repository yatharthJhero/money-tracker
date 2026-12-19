package com.yatha.moneytracker.ui.settings

import com.yatha.moneytracker.notifications.NotificationAccessStatus
import com.yatha.moneytracker.notifications.NotificationAccessStatusReader
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationAccessViewModelTest {
    @Test
    fun initialStatusReflectsPermissionDenial() {
        val reader = FakeStatusReader(NotificationAccessStatus.NOT_GRANTED)

        val viewModel = NotificationAccessViewModel(reader)

        assertEquals(NotificationAccessStatus.NOT_GRANTED, viewModel.state.value.status)
    }

    @Test
    fun refreshReflectsGrantAndLaterRevocation() {
        val reader = FakeStatusReader(NotificationAccessStatus.NOT_GRANTED)
        val viewModel = NotificationAccessViewModel(reader)

        reader.status = NotificationAccessStatus.GRANTED
        viewModel.refresh()
        assertEquals(NotificationAccessStatus.GRANTED, viewModel.state.value.status)

        reader.status = NotificationAccessStatus.NOT_GRANTED
        viewModel.refresh()
        assertEquals(NotificationAccessStatus.NOT_GRANTED, viewModel.state.value.status)
    }

    @Test
    fun statusReaderFailureStateIsExposedWithoutGrantingAccess() {
        val viewModel = NotificationAccessViewModel(
            NotificationAccessStatusReader { error("Synthetic status failure") },
        )

        assertEquals(NotificationAccessStatus.UNAVAILABLE, viewModel.state.value.status)
    }

    private class FakeStatusReader(var status: NotificationAccessStatus) :
        NotificationAccessStatusReader {
        override fun readStatus(): NotificationAccessStatus = status
    }
}
