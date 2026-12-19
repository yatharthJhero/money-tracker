package com.yatha.moneytracker.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenerConnectionControllerTest {
    @Test
    fun notificationsAreAcceptedOnlyBetweenConnectedAndDisconnectedCallbacks() {
        val controller = ListenerConnectionController()
        assertFalse(controller.acceptsPostedNotifications())

        controller.onConnected()
        assertTrue(controller.acceptsPostedNotifications())
        assertEquals(ListenerConnectionState.CONNECTED, controller.currentState())

        controller.onDisconnected(accessGranted = true)
        assertFalse(controller.acceptsPostedNotifications())
        assertEquals(ListenerConnectionState.DISCONNECTED, controller.currentState())
    }

    @Test
    fun disconnectionRequestsOneRebindOnlyWhenAccessStillGranted() {
        val granted = ListenerConnectionController().apply { onConnected() }
        val revoked = ListenerConnectionController().apply { onConnected() }

        assertEquals(
            ListenerRebindAction.REQUEST_REBIND,
            granted.onDisconnected(accessGranted = true),
        )
        assertEquals(
            ListenerRebindAction.NONE,
            revoked.onDisconnected(accessGranted = false),
        )
    }

    @Test
    fun destroyedControllerNeverReconnectsOrAcceptsWork() {
        val controller = ListenerConnectionController().apply {
            onConnected()
            onDestroyed()
        }

        controller.onConnected()
        assertEquals(ListenerConnectionState.DESTROYED, controller.currentState())
        assertFalse(controller.acceptsPostedNotifications())
        assertEquals(
            ListenerRebindAction.NONE,
            controller.onDisconnected(accessGranted = true),
        )
    }
}
