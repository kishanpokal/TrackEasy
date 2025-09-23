package com.kishan.trackeasy.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kishan.trackeasy.MainActivity
import com.kishan.trackeasy.R
import java.time.LocalTime
import kotlin.random.Random

object NotificationCenter {

    // Notification Channels
    const val CHANNEL_GENERAL = "trackeasy_general"           // Daily reminders, motivational
    const val CHANNEL_BUDGET = "trackeasy_budget"             // Budget warnings
    const val CHANNEL_ALERT = "trackeasy_critical_alert"      // NEGATIVE BALANCE, urgent only
    const val GROUP_TRANSACTIONS = "trackeasy_group_transactions"
    private const val SUMMARY_ID = 9999

    private var isInitialized = false

    fun initialize(context: Context) {
        if (isInitialized) return
        createAllChannels(context)
        isInitialized = true
    }

    private fun createAllChannels(context: Context) {
        // If your minSdk >= 26 this check is technically unnecessary but harmless
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            // General Reminders
            NotificationChannel(
                CHANNEL_GENERAL,
                "Daily Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Motivational reminders to track your expenses"
                setShowBadge(true)
                enableLights(true)
                lightColor = Color.CYAN
            },

            // Budget Alerts
            NotificationChannel(
                CHANNEL_BUDGET,
                "Budget Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Warnings when you're close to budget limits"
                enableVibration(true)
                setSound(null, null)
                setShowBadge(true)
            },

            // Critical: Negative Balance
            NotificationChannel(
                CHANNEL_ALERT,
                "Critical Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent alerts when your balance goes negative"
                enableVibration(true)
                enableLights(true)
                lightColor = Color.RED
                setBypassDnd(false) // Respects Do Not Disturb (user can override in settings)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
        )

        nm.createNotificationChannels(channels)
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Show a notification
     * @param autoCancel dismiss on tap? (default: true)
     * @param color accent color (used on Android 5.0+)
     * @param priority override channel priority if needed
     */
    @SuppressLint("MissingPermission")
    fun show(
        context: Context,
        title: String,
        message: String,
        channelId: String = CHANNEL_GENERAL,
        groupKey: String? = null,
        @DrawableRes icon: Int = R.drawable.ic_notification,
        priority: Int = NotificationCompat.PRIORITY_DEFAULT,
        color: Int? = null,                     // <-- changed from Long to Int?
        autoCancel: Boolean = true,
        vibrate: Boolean? = null
    ) {
        if (!hasPermission(context)) return
        // Critical alerts bypass quiet hours
        if (channelId != CHANNEL_ALERT && isInQuietHours(context)) return

        initialize(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntentFlags =
            PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                        PendingIntent.FLAG_IMMUTABLE
                    else 0

        val pendingIntent =
            PendingIntent.getActivity(context, 0, intent, pendingIntentFlags)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(autoCancel)
            .setPriority(priority)
            .setDefaults(NotificationCompat.DEFAULT_ALL)

        color?.let { builder.color = it }
        groupKey?.let { builder.setGroup(it) }
        vibrate?.let {
            if (it) {
                builder.setVibrate(longArrayOf(0, 300, 200, 300))
            } else {
                builder.setVibrate(longArrayOf(0))
            }
        }

        // Special styling for critical alerts
        if (channelId == CHANNEL_ALERT) {
            builder.setColor(Color.RED)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setLights(Color.RED, 500, 500)
        }

        NotificationManagerCompat.from(context)
            .notify(Random.nextInt(10000, 99999), builder.build())
    }

    /** Show grouped summary (e.g., "5 new transactions") */
    @SuppressLint("MissingPermission")
    fun showSummary(context: Context, lines: List<String>, totalCount: Int) {
        if (lines.isEmpty()) return
        if (!hasPermission(context)) return

        val inboxStyle = NotificationCompat.InboxStyle()
        lines.take(7).forEach { inboxStyle.addLine(it) }
        if (totalCount > 7) inboxStyle.setSummaryText("+$totalCount more")

        val summary = NotificationCompat.Builder(context, CHANNEL_GENERAL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("TrackEasy")
            .setContentText("$totalCount new updates")
            .setStyle(inboxStyle)
            .setGroup(GROUP_TRANSACTIONS)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(SUMMARY_ID, summary)
    }

    /** Quiet hours: 10 PM – 7 AM by default (user can change in settings) */
    private fun isInQuietHours(context: Context): Boolean {
        val prefs = prefs(context)
        val startHour = prefs.getInt("quiet_start_hour", 22)
        val endHour = prefs.getInt("quiet_end_hour", 7)

        val now = LocalTime.now()
        val start = LocalTime.of(startHour, 0)
        val end = LocalTime.of(endHour, 0)

        return if (start.isBefore(end)) {
            now in start..end
        } else {
            now >= start || now < end
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(
            "trackeasy_notification_prefs",
            Context.MODE_PRIVATE
        )
}
