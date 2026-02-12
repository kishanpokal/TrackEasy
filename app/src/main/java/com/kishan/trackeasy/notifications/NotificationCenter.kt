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

/**
 * NotificationCenter
 *
 * LOW-LEVEL notification dispatcher.
 * Only NotificationEngine is allowed to call this.
 */
object NotificationCenter {

    /* ---------------- Channels ---------------- */

    const val CHANNEL_GENERAL = "trackeasy_general"
    const val CHANNEL_GOAL = "trackeasy_goal"
    const val CHANNEL_BUDGET = "trackeasy_budget"
    const val CHANNEL_ALERT = "trackeasy_critical_alert"

    private const val SUMMARY_ID = 9999

    @Volatile
    private var isInitialized = false

    /* ---------------- Initialization ---------------- */

    fun initialize(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            createAllChannels(context.applicationContext)
            isInitialized = true
        }
    }

    private fun createAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        nm.createNotificationChannels(
            listOf(
                NotificationChannel(
                    CHANNEL_GENERAL,
                    "Daily Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ),
                NotificationChannel(
                    CHANNEL_GOAL,
                    "Goals",
                    NotificationManager.IMPORTANCE_HIGH
                ),
                NotificationChannel(
                    CHANNEL_BUDGET,
                    "Budget Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ),
                NotificationChannel(
                    CHANNEL_ALERT,
                    "Critical Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        )
    }

    /* ---------------- Permission ---------------- */

    private fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    /* ---------------- Core Show ---------------- */

    @SuppressLint("MissingPermission")
    fun show(
        context: Context,
        title: String,
        message: String,
        channelId: String,
        destination: String? = null, // "goals" | "budget"
        goalId: String? = null,
        @DrawableRes icon: Int = R.drawable.ic_notification,
        priority: Int = NotificationCompat.PRIORITY_DEFAULT,
        color: Int? = null
    ) {
        if (!hasPermission(context)) return
        if (channelId != CHANNEL_ALERT && isInQuietHours(context)) return

        initialize(context)

        val notificationId = Random.nextInt(10000, 99999)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP

            when (destination) {
                "goals" -> {
                    putExtra("destination", "goals")
                    goalId?.let { putExtra("goalId", it) }
                }
                "budget" -> {
                    putExtra("destination", "budget")
                }
                "home" -> {
                    putExtra("destination", "home")
                }
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                        PendingIntent.FLAG_IMMUTABLE
                    else 0
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(priority)

        color?.let { builder.setColor(it) }

        if (channelId == CHANNEL_ALERT) {
            builder.setColor(Color.RED)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
        }

        NotificationManagerCompat.from(context)
            .notify(notificationId, builder.build())
    }

    /* ---------------- Quiet Hours ---------------- */

    private fun isInQuietHours(context: Context): Boolean {
        val prefs = prefs(context)

        // 🔥 Updated defaults to 11PM – 6AM
        val startHour = prefs.getInt("quiet_start_hour", 23)
        val endHour = prefs.getInt("quiet_end_hour", 6)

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
