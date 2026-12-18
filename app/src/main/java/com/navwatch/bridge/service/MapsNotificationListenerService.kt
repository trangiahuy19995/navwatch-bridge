package com.navwatch.bridge.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.navwatch.bridge.data.BridgePreferences
import com.navwatch.bridge.data.NavigationStateBus
import com.navwatch.bridge.parser.MapsNavigationParser
import com.navwatch.bridge.relay.WatchNotificationDispatcher
import com.navwatch.bridge.relay.WatchRelayFilter

class MapsNotificationListenerService : NotificationListenerService() {

    private lateinit var prefs: BridgePreferences
    private lateinit var dispatcher: WatchNotificationDispatcher
    private val filter = WatchRelayFilter()

    override fun onCreate() {
        super.onCreate()
        prefs = BridgePreferences(applicationContext)
        dispatcher = WatchNotificationDispatcher(applicationContext)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Inspect already-active Google Maps navigation if user started navigating before opening app
        runCatching {
            activeNotifications?.forEach { sbn ->
                if (MapsNavigationParser.isGoogleMapsNavigation(sbn)) {
                    handleNotification(sbn)
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!MapsNavigationParser.isGoogleMapsNavigation(sbn)) return
        handleNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != MapsNavigationParser.GOOGLE_MAPS_PACKAGE) return

        val stillNavigating = runCatching {
            activeNotifications?.any { MapsNavigationParser.isGoogleMapsNavigation(it) } == true
        }.getOrDefault(false)

        if (!stillNavigating) {
            filter.reset()
            NavigationStateBus.onNavigationStopped()
            if (prefs.autoClearOnStop) {
                dispatcher.clearActiveNotifications()
            }
        }
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val instruction = MapsNavigationParser.parse(applicationContext, sbn) ?: return
        NavigationStateBus.onNavigationUpdate(instruction)

        if (!prefs.isBridgeEnabled) return

        val decision = filter.evaluate(
            current = instruction,
            mode = prefs.relayMode,
            intervalSeconds = prefs.intervalSeconds
        )

        if (decision.shouldNotify) {
            val dispatched = dispatcher.dispatch(
                instruction = instruction,
                includeEta = prefs.includeEta,
                wakeWatchPerAlert = prefs.wakeWatchPerAlert
            )
            if (dispatched != null) {
                NavigationStateBus.appendLog(
                    title = dispatched.first,
                    body = dispatched.second,
                    reason = decision.reason
                )
            }
        }
    }
}
