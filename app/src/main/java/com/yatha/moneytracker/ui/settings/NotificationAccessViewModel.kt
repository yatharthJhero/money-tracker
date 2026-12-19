package com.yatha.moneytracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yatha.moneytracker.notifications.NotificationAccessStatus
import com.yatha.moneytracker.notifications.NotificationAccessStatusReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationAccessUiState(
    val status: NotificationAccessStatus,
)

class NotificationAccessViewModel(
    private val statusReader: NotificationAccessStatusReader,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        NotificationAccessUiState(NotificationAccessStatus.UNAVAILABLE),
    )
    val state: StateFlow<NotificationAccessUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val status = runCatching(statusReader::readStatus)
            .getOrDefault(NotificationAccessStatus.UNAVAILABLE)
        mutableState.value = NotificationAccessUiState(status)
    }

    companion object {
        fun factory(statusReader: NotificationAccessStatusReader): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { NotificationAccessViewModel(statusReader) }
            }
    }
}
