package com.navwatch.bridge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.navwatch.bridge.data.BridgePreferences
import com.navwatch.bridge.data.NavigationStateBus
import com.navwatch.bridge.parser.MapsNavigationParser
import com.navwatch.bridge.relay.WatchNotificationDispatcher
import com.navwatch.bridge.relay.WatchRelayFilter
import com.navwatch.bridge.relay.WearEngineRelayManager

class MapsNotificationListenerService : NotificationListenerService() {

    private lateinit var prefs: BridgePreferences
    private lateinit var dispatcher: WatchNotificationDispatcher
    private lateinit var wearEngine: WearEngineRelayManager
    private val filter = WatchRelayFilter()

    private val refreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_SCAN_ACTIVE_MAPS) {
                scanActiveNotifications(manualTrigger = true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = BridgePreferences(applicationContext)
        dispatcher = WatchNotificationDispatcher(applicationContext)
        wearEngine = WearEngineRelayManager(applicationContext)

        val intentFilter = IntentFilter(ACTION_SCAN_ACTIVE_MAPS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(refreshReceiver, intentFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(refreshReceiver, intentFilter)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(refreshReceiver) }
        NavigationStateBus.onServiceConnectionChanged(false)
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NavigationStateBus.onServiceConnectionChanged(true)
        NavigationStateBus.onDiagnostic("Dịch vụ đọc thông báo đã kết nối.")
        scanActiveNotifications(manualTrigger = false)
    }

    override fun onListenerDisconnected() {
        NavigationStateBus.onServiceConnectionChanged(false)
        NavigationStateBus.onDiagnostic("Dịch vụ đọc thông báo bị ngắt kết nối.")
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!MapsNavigationParser.isSupportedMapsPackage(sbn.packageName)) return
        handleNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!MapsNavigationParser.isSupportedMapsPackage(sbn.packageName)) return

        val stillNavigating = runCatching {
            activeNotifications?.any { MapsNavigationParser.parse(applicationContext, it) != null } == true
        }.getOrDefault(false)

        if (!stillNavigating) {
            filter.reset()
            NavigationStateBus.onNavigationStopped()
            NavigationStateBus.onDiagnostic("Google Maps đã dừng dẫn đường.")
            wearEngine.sendStopSignal()
            if (prefs.autoClearOnStop) {
                dispatcher.clearActiveNotifications()
            }
        }
    }

    private fun scanActiveNotifications(manualTrigger: Boolean) {
        val currentActive = runCatching { activeNotifications }.getOrNull()
        if (currentActive == null) {
            NavigationStateBus.onDiagnostic("Không đọc được activeNotifications (service chưa bind).")
            return
        }

        val mapsNotifications = currentActive.filter { MapsNavigationParser.isSupportedMapsPackage(it.packageName) }
        if (mapsNotifications.isEmpty()) {
            if (manualTrigger) {
                NavigationStateBus.onDiagnostic(
                    "Đang thấy ${currentActive.size} thông báo nhưng KHÔNG có Google Maps. Hãy bấm 'Bắt đầu' (Start) dẫn đường trên Google Maps và đảm bảo đã bật Thông báo cho Google Maps."
                )
            }
            return
        }

        var parsedAny = false
        for (sbn in mapsNotifications) {
            if (handleNotification(sbn)) {
                parsedAny = true
            }
        }
        if (!parsedAny && manualTrigger) {
            val desc = MapsNavigationParser.describeForDiagnostics(applicationContext, mapsNotifications.first())
            NavigationStateBus.onDiagnostic("Thấy thông báo Maps nhưng chưa nhận diện được chỉ đường: $desc")
        }
    }

    private fun handleNotification(sbn: StatusBarNotification): Boolean {
        val desc = MapsNavigationParser.describeForDiagnostics(applicationContext, sbn)
        val instruction = MapsNavigationParser.parse(applicationContext, sbn)
        if (instruction == null) {
            NavigationStateBus.onDiagnostic("Bỏ qua thông báo Maps không phải dẫn đường: $desc")
            return false
        }

        NavigationStateBus.onDiagnostic("Đã đọc Google Maps: ${instruction.formatWatchTitle()} | ${instruction.primaryText}")
        NavigationStateBus.onNavigationUpdate(instruction)

        if (!prefs.isBridgeEnabled) return true

        val decision = filter.evaluate(
            current = instruction,
            mode = prefs.relayMode,
            intervalSeconds = prefs.intervalSeconds
        )

        if (decision.shouldNotify) {
            if (prefs.useWearEngineP2p) {
                wearEngine.sendInstruction(
                    instruction = instruction,
                    includeEta = prefs.includeEta,
                    vibrate = prefs.wakeWatchPerAlert
                ) { p2pSuccess, statusMsg ->
                    if (p2pSuccess) {
                        NavigationStateBus.appendLog(
                            title = instruction.formatWatchTitle(),
                            body = instruction.formatWatchBody(prefs.includeEta),
                            reason = "${decision.reason} • $statusMsg"
                        )
                    } else if (prefs.alsoSendNotificationFallback) {
                        dispatchFallbackNotification(instruction, decision.reason)
                    }
                }
            }

            if (!prefs.useWearEngineP2p) {
                dispatchFallbackNotification(instruction, decision.reason)
            }
        }
        return true
    }

    private fun dispatchFallbackNotification(instruction: com.navwatch.bridge.model.NavigationInstruction, reason: String) {
        val dispatched = dispatcher.dispatch(
            instruction = instruction,
            includeEta = prefs.includeEta,
            wakeWatchPerAlert = prefs.wakeWatchPerAlert
        )
        if (dispatched != null) {
            NavigationStateBus.appendLog(
                title = dispatched.first,
                body = dispatched.second,
                reason = reason
            )
        }
    }

    companion object {
        const val ACTION_SCAN_ACTIVE_MAPS = "com.navwatch.bridge.ACTION_SCAN_ACTIVE_MAPS"
    }
}
