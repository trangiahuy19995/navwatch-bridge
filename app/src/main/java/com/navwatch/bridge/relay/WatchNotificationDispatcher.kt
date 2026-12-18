package com.navwatch.bridge.relay

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.navwatch.bridge.R
import com.navwatch.bridge.model.ManeuverDirection
import com.navwatch.bridge.model.NavigationInstruction
import com.navwatch.bridge.ui.MainActivity

/**
 * Dispatches non-ongoing visual alert notifications optimized for Huawei Health's
 * forwarding onto the Huawei Watch Fit 4 Pro screen.
 */
class WatchNotificationDispatcher(private val context: Context) {

    private val notificationManager = NotificationManagerCompat.from(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastNotificationId: Int? = null
    private var toggleSlot = false
    private var pendingPostRunnable: Runnable? = null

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
                vibrationPattern = longArrayOf(0, 220, 90, 220)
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
        val isUrgent = instruction.distanceMeters != null &&
            instruction.distanceMeters <= 60 &&
            instruction.direction != ManeuverDirection.STRAIGHT &&
            instruction.direction != ManeuverDirection.UNKNOWN

        val largeIcon = runCatching {
            TurnArrowBitmapFactory.create(instruction.direction, isUrgent)
        }.getOrNull()

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_watch)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(!wakeWatchPerAlert)
        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon)
        }
        val notification = builder.build()

        pendingPostRunnable?.let { mainHandler.removeCallbacks(it) }

        val prevId = lastNotificationId
        if (wakeWatchPerAlert && prevId != null) {
            // Cancel old alert first and wait 300ms before posting a fresh notification ID
            // so Huawei Health recognizes it as a brand-new pop-up alert instead of a silent update.
            notificationManager.cancel(prevId)
            toggleSlot = !toggleSlot
            val nextId = if (toggleSlot) BASE_NOTIFICATION_ID else ALT_NOTIFICATION_ID
            val runnable = Runnable {
                if (hasPostPermission()) {
                    notificationManager.notify(nextId, notification)
                    lastNotificationId = nextId
                }
            }
            pendingPostRunnable = runnable
            mainHandler.postDelayed(runnable, REPOST_DELAY_MS)
        } else {
            val targetId = BASE_NOTIFICATION_ID
            notificationManager.notify(targetId, notification)
            lastNotificationId = targetId
        }

        return title to body
    }

    fun clearActiveNotifications() {
        pendingPostRunnable?.let { mainHandler.removeCallbacks(it) }
        notificationManager.cancel(BASE_NOTIFICATION_ID)
        notificationManager.cancel(ALT_NOTIFICATION_ID)
        lastNotificationId = null
    }

    companion object {
        const val CHANNEL_ID = "nav_watch_alerts_v2"
        private const val BASE_NOTIFICATION_ID = 4101
        private const val ALT_NOTIFICATION_ID = 4102
        private const val REPOST_DELAY_MS = 300L
    }
}
