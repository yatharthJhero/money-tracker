package com.yatha.moneytracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yatha.moneytracker.notifications.NotificationAccessStatus
import com.yatha.moneytracker.notifications.NotificationAccessStatusReader
import com.yatha.moneytracker.notifications.NotificationListenerConnectionMonitor
import com.yatha.moneytracker.notifications.NotificationListenerConnectionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class NotificationAccessUiState(
    val status: NotificationAccessStatus,
    val connectionStatus: NotificationListenerConnectionStatus,
)

class NotificationAccessViewModel(
    private val statusReader: NotificationAccessStatusReader,
    connectionStatus: StateFlow<NotificationListenerConnectionStatus> =
        NotificationListenerConnectionMonitor.status,
) : ViewModel() {
    private val accessStatus = MutableStateFlow(readAccessStatus())
    val state: StateFlow<NotificationAccessUiState> = combine(
        accessStatus,
        connectionStatus,
    ) { access, connection ->
        NotificationAccessUiState(access, connection)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = NotificationAccessUiState(accessStatus.value, connectionStatus.value),
    )

    fun refresh() {
        accessStatus.value = readAccessStatus()
    }

    private fun readAccessStatus(): NotificationAccessStatus =
        runCatching(statusReader::readStatus).getOrDefault(NotificationAccessStatus.UNAVAILABLE)

    companion object {
        fun factory(statusReader: NotificationAccessStatusReader): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { NotificationAccessViewModel(statusReader) }
            }
    }
}
