package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.domain.NavigationParser
import com.example.domain.SignalSource

/**
 * Lightweight background NotificationListenerService targeting Google Maps
 * (`com.google.android.apps.maps`) to extract real-time turn-by-turn updates
 * with zero Google Maps SDK or paid API dependencies.
 */
class MapsNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        NavigationBridgeRepository.init(applicationContext)
        NavigationBridgeRepository.setListenerBound(true)
        com.example.ble.BleLink.autoReconnectIfSaved()
        inspectActiveMapsNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NavigationBridgeRepository.setListenerBound(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.packageName != GOOGLE_MAPS_PACKAGE) return
        NavigationBridgeRepository.init(applicationContext)
        processMapsNotification(notification)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.packageName != GOOGLE_MAPS_PACKAGE) return
        // Check if another active Maps navigation notification still exists before returning to standby
        val stillNavigating = runCatching { activeNotifications }
            .getOrNull()
            ?.any { active ->
                active.packageName == GOOGLE_MAPS_PACKAGE &&
                    active.key != notification.key &&
                    extractParsedNavigation(active) != null
            } == true

        if (!stillNavigating) {
            NavigationBridgeRepository.clearLiveNavigationIfActive()
        }
    }

    private fun inspectActiveMapsNotifications() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        for (sbn in active) {
            if (sbn.packageName == GOOGLE_MAPS_PACKAGE) {
                if (processMapsNotification(sbn)) return
            }
        }
    }

    private fun processMapsNotification(sbn: StatusBarNotification): Boolean {
        val parsed = extractParsedNavigation(sbn) ?: return false
        NavigationBridgeRepository.publishLiveNavigation(parsed)
        return true
    }

    private fun extractParsedNavigation(sbn: StatusBarNotification) =
        sbn.notification?.extras?.let { extras ->
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

            NavigationParser.parse(
                title = title,
                text = text,
                subText = subText,
                bigText = bigText,
                source = SignalSource.LIVE_MAPS
            )
        }

    companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
    }
}
