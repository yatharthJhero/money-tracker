package com.yatha.moneytracker.ui.settings

import com.yatha.moneytracker.notifications.NotificationAccessStatus
import com.yatha.moneytracker.notifications.NotificationAccessStatusReader
import com.yatha.moneytracker.notifications.NotificationListenerConnectionStatus
import com.yatha.moneytracker.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationAccessViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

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

    @Test
    fun listenerConnectionUpdatesIndependentlyFromAccessGrant() = runTest {
        val connection = MutableStateFlow(NotificationListenerConnectionStatus.DISCONNECTED)
        val viewModel = NotificationAccessViewModel(
            FakeStatusReader(NotificationAccessStatus.GRANTED),
            connection,
        )

        assertEquals(NotificationListenerConnectionStatus.DISCONNECTED, viewModel.state.value.connectionStatus)
        connection.value = NotificationListenerConnectionStatus.CONNECTED
        advanceUntilIdle()

        assertEquals(NotificationListenerConnectionStatus.CONNECTED, viewModel.state.value.connectionStatus)
        assertEquals(NotificationAccessStatus.GRANTED, viewModel.state.value.status)
    }

    private class FakeStatusReader(var status: NotificationAccessStatus) :
        NotificationAccessStatusReader {
        override fun readStatus(): NotificationAccessStatus = status
    }
}
