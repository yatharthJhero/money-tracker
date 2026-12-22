package com.yatha.moneytracker.notifications

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NotificationListenerConnectionStatus {
    DISCONNECTED,
    CONNECTED,
}

/** Process-local runtime signal only; it stores no notification content and resets on process death. */
object NotificationListenerConnectionMonitor {
    private val mutableStatus = MutableStateFlow(NotificationListenerConnectionStatus.DISCONNECTED)
    val status: StateFlow<NotificationListenerConnectionStatus> = mutableStatus.asStateFlow()

    internal fun onConnected() {
        mutableStatus.value = NotificationListenerConnectionStatus.CONNECTED
    }

    internal fun onDisconnected() {
        mutableStatus.value = NotificationListenerConnectionStatus.DISCONNECTED
    }
}

internal enum class ListenerConnectionState {
    DISCONNECTED,
    CONNECTED,
    DESTROYED,
}

internal enum class ListenerRebindAction {
    NONE,
    REQUEST_REBIND,
}

/** Pure lifecycle state machine used by the Android service and JVM tests. */
internal class ListenerConnectionController {
    private var state: ListenerConnectionState = ListenerConnectionState.DISCONNECTED

    @Synchronized
    fun onConnected() {
        if (state != ListenerConnectionState.DESTROYED) {
            state = ListenerConnectionState.CONNECTED
        }
    }

    @Synchronized
    fun onDisconnected(accessGranted: Boolean): ListenerRebindAction {
        if (state == ListenerConnectionState.DESTROYED) return ListenerRebindAction.NONE
        state = ListenerConnectionState.DISCONNECTED
        return if (accessGranted) ListenerRebindAction.REQUEST_REBIND else ListenerRebindAction.NONE
    }

    @Synchronized
    fun onDestroyed() {
        state = ListenerConnectionState.DESTROYED
    }

    @Synchronized
    fun acceptsPostedNotifications(): Boolean = state == ListenerConnectionState.CONNECTED

    @Synchronized
    fun currentState(): ListenerConnectionState = state
}
