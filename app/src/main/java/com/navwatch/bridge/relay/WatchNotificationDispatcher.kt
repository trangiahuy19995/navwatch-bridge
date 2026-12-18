package com.navwatch.bridge.relay

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.navwatch.bridge.R
import com.navwatch.bridge.model.NavigationInstruction
import com.navwatch.bridge.ui.MainActivity

/**
 * Dispatches non-ongoing alert notifications optimized for Huawei Health's
 * notification forwarding onto the Huawei Watch Fit 4 Pro screen.
 */
class WatchNotificationDispatcher(private val context: Context) {

    private val notificationManager = NotificationManagerCompat.from(context)
    private var lastNotificationId: Int? = null
    private var toggleSlot = false

    init {
        ensureChannel()
    }

    fun ensureChannel() {
        val sysManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (sysManager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 90, 180)
                setShowBadge(false)
            }
            sysManager.createNotificationChannel(channel)
        }
    }

    fun hasPostPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun dispatch(
        instruction: NavigationInstruction,
        includeEta: Boolean,
        wakeWatchPerAlert: Boolean
    ): Pair<String, String>? {
        if (!hasPostPermission()) return null

        val title = instruction.formatWatchTitle()
        val body = instruction.formatWatchBody(includeEta)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val targetId = if (wakeWatchPerAlert) {
            lastNotificationId?.let { notificationManager.cancel(it) }
            toggleSlot = !toggleSlot
            if (toggleSlot) BASE_NOTIFICATION_ID else ALT_NOTIFICATION_ID
        } else {
            BASE_NOTIFICATION_ID
        }

        // Note: Intentionally NOT marked ongoing and NOT setOnlyAlertOnce(true),
        // because Huawei Health ignores ongoing notifications and only wakes the
        // Watch Fit 4 Pro screen for fresh standard alert notifications.
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_watch)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(!wakeWatchPerAlert)
            .build()

        notificationManager.notify(targetId, notification)
        lastNotificationId = targetId

        return title to body
    }

    fun clearActiveNotifications() {
        notificationManager.cancel(BASE_NOTIFICATION_ID)
        notificationManager.cancel(ALT_NOTIFICATION_ID)
        lastNotificationId = null
    }

    companion object {
        const val CHANNEL_ID = "nav_watch_alerts_v1"
        private const val BASE_NOTIFICATION_ID = 4101
        private const val ALT_NOTIFICATION_ID = 4102
    }
}
