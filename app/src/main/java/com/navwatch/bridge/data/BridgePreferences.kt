package com.navwatch.bridge.data

import android.content.Context
import com.navwatch.bridge.model.RelayMode

class BridgePreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isBridgeEnabled: Boolean
        get() = prefs.getBoolean(KEY_BRIDGE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_BRIDGE_ENABLED, value).apply()

    var relayMode: RelayMode
        get() {
            val raw = prefs.getString(KEY_RELAY_MODE, RelayMode.SMART_MILESTONES.name)
            return runCatching { RelayMode.valueOf(raw ?: RelayMode.SMART_MILESTONES.name) }
                .getOrDefault(RelayMode.SMART_MILESTONES)
        }
        set(value) = prefs.edit().putString(KEY_RELAY_MODE, value.name).apply()

    var intervalSeconds: Int
        get() = prefs.getInt(KEY_INTERVAL_SECONDS, 8).coerceIn(3, 30)
        set(value) = prefs.edit().putInt(KEY_INTERVAL_SECONDS, value.coerceIn(3, 30)).apply()

    var wakeWatchPerAlert: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WATCH, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WATCH, value).apply()

    var includeEta: Boolean
        get() = prefs.getBoolean(KEY_INCLUDE_ETA, true)
        set(value) = prefs.edit().putBoolean(KEY_INCLUDE_ETA, value).apply()

    var autoClearOnStop: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CLEAR, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CLEAR, value).apply()

    companion object {
        private const val PREFS_NAME = "navwatch_bridge_prefs"
        private const val KEY_BRIDGE_ENABLED = "bridge_enabled"
        private const val KEY_RELAY_MODE = "relay_mode"
        private const val KEY_INTERVAL_SECONDS = "interval_seconds"
        private const val KEY_WAKE_WATCH = "wake_watch_per_alert"
        private const val KEY_INCLUDE_ETA = "include_eta"
        private const val KEY_AUTO_CLEAR = "auto_clear_on_stop"
    }
}
