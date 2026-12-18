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

    var useWearEngineP2p: Boolean
        get() = prefs.getBoolean(KEY_USE_WEAR_ENGINE, true)
        set(value) = prefs.edit().putBoolean(KEY_USE_WEAR_ENGINE, value).apply()

    var alsoSendNotificationFallback: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATION_FALLBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATION_FALLBACK, value).apply()

    var watchPackageName: String
        get() = prefs.getString(KEY_WATCH_PKG, DEFAULT_WATCH_PACKAGE) ?: DEFAULT_WATCH_PACKAGE
        set(value) = prefs.edit().putString(KEY_WATCH_PKG, value.trim().ifBlank { DEFAULT_WATCH_PACKAGE }).apply()

    var watchFingerprint: String
        get() = prefs.getString(KEY_WATCH_FINGERPRINT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_WATCH_FINGERPRINT, value.replace(":", "").trim()).apply()

    companion object {
        private const val PREFS_NAME = "navwatch_bridge_prefs"
        private const val KEY_BRIDGE_ENABLED = "bridge_enabled"
        private const val KEY_RELAY_MODE = "relay_mode"
        private const val KEY_INTERVAL_SECONDS = "interval_seconds"
        private const val KEY_WAKE_WATCH = "wake_watch_per_alert"
        private const val KEY_INCLUDE_ETA = "include_eta"
        private const val KEY_AUTO_CLEAR = "auto_clear_on_stop"
        private const val KEY_USE_WEAR_ENGINE = "use_wear_engine_p2p"
        private const val KEY_NOTIFICATION_FALLBACK = "also_send_notification_fallback"
        private const val KEY_WATCH_PKG = "watch_package_name"
        private const val KEY_WATCH_FINGERPRINT = "watch_fingerprint"
        const val DEFAULT_WATCH_PACKAGE = "com.navwatch.watch"
    }
}
