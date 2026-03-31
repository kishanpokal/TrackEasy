package com.kishan.trackeasy.notifications

import com.kishan.trackeasy.home.MainActivity

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kishan.trackeasy.R
import kotlin.random.Random

/**
 * Low-level notification dispatcher responsible for creating system channels and firing
 * notifications built from the [AppNotification] sealed class.
 *
 * Features:
 * - Notification grouping by type (budget alerts together, goal alerts together, etc.)
 * - Quiet hours enforcement
 * - Permission checking
 * - Rich notification styling with BigTextStyle
 * - Large icon (app logo) for professional appearance
 * - Per-type accent colors
 * - Branded sub-text ("TrackEasy")
 */
object NotificationDispatcher {

        const val CHANNEL_GENERAL = "trackeasy_general_v2"
        const val CHANNEL_REMINDER = "trackeasy_reminder_v2"
        const val CHANNEL_MOTIVATION = "trackeasy_motivation_v2"
        const val CHANNEL_GOAL = "trackeasy_goal_v2"
        const val CHANNEL_BUDGET = "trackeasy_budget_v2"
        const val CHANNEL_ALERT = "trackeasy_critical_alert_v2"

        // Notification group keys for grouping related notifications
        private const val GROUP_BUDGET = "com.kishan.trackeasy.BUDGET_GROUP"
        private const val GROUP_GOAL = "com.kishan.trackeasy.GOAL_GROUP"
        private const val GROUP_REMINDER = "com.kishan.trackeasy.REMINDER_GROUP"
        private const val GROUP_MOTIVATION = "com.kishan.trackeasy.MOTIVATION_GROUP"

        // Summary notification IDs (fixed per group)
        private const val SUMMARY_ID_BUDGET = 90001
        private const val SUMMARY_ID_GOAL = 90002

        @Volatile private var isInitialized = false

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
                                                "General Notifications",
                                                NotificationManager.IMPORTANCE_HIGH
                                )
                                .apply {
                                        description = "General tips, weekly summaries, and status updates"
                                        enableVibration(true)
                                },
                                NotificationChannel(
                                                CHANNEL_REMINDER,
                                                "Daily Expense Reminders",
                                                NotificationManager.IMPORTANCE_HIGH
                                )
                                .apply {
                                        description = "Reminders to log your daily spending"
                                        enableVibration(true)
                                        vibrationPattern = longArrayOf(0, 200, 100, 200)
                                },
                                NotificationChannel(
                                                CHANNEL_MOTIVATION,
                                                "Daily Motivation",
                                                NotificationManager.IMPORTANCE_HIGH
                                )
                                .apply {
                                        description =
                                                "Daily quotes and financial encouragement"
                                        enableVibration(true)
                                },
                                NotificationChannel(
                                                CHANNEL_GOAL,
                                                "Goals Progress",
                                                NotificationManager.IMPORTANCE_HIGH
                                )
                                .apply {
                                        description = "Updates on your savings goals"
                                        enableVibration(true)
                                },
                                NotificationChannel(
                                                CHANNEL_BUDGET,
                                                "Budget Alerts",
                                                NotificationManager.IMPORTANCE_HIGH
                                )
                                .apply {
                                        description =
                                                "Warnings when you approach your budget limits"
                                        enableVibration(true)
                                        vibrationPattern = longArrayOf(0, 300, 200, 300)
                                },
                                NotificationChannel(
                                                CHANNEL_ALERT,
                                                "Critical Alerts",
                                                NotificationManager.IMPORTANCE_HIGH
                                )
                                .apply {
                                        description =
                                                "Important alerts like negative wallet balance"
                                        enableVibration(true)
                                        vibrationPattern = longArrayOf(0, 500, 200, 500)
                                }
                        )
                )
        }

        private fun hasPermission(context: Context): Boolean {
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                } else true
        }

        @SuppressLint("MissingPermission")
        fun dispatch(context: Context, notification: AppNotification, force: Boolean = false) {
                if (!hasPermission(context)) return

                // Critical alerts always bypass quiet hours. Test notifications (force=true) also
                // bypass.
                if (notification !is AppNotification.CriticalAlert && !force) {
                        val isQuiet =
                                kotlinx.coroutines.runBlocking {
                                        NotificationStateTracker.isInQuietHours(context)
                                }
                        if (isQuiet) return
                }

                initialize(context)

                val notificationId = Random.nextInt(10000, 89999)

                // 1. Core Intent (Tapping the notification itself → deep-link)
                val intent =
                        Intent(context, MainActivity::class.java).apply {
                                flags =
                                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP

                                notification.destination?.let { putExtra("destination", it) }
                                notification.goalId?.let { putExtra("goalId", it) }
                        }

                val pendingIntent =
                        PendingIntent.getActivity(
                                context,
                                notificationId,
                                intent,
                                PendingIntent.FLAG_UPDATE_CURRENT or
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                                                PendingIntent.FLAG_IMMUTABLE
                                        else 0
                        )

                // 2. Get notification group key
                val groupKey = getGroupKey(notification)

                // 3. Large icon — app logo for professional look
                val largeIcon = try {
                        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
                } catch (_: Exception) { null }

                // 4. Build Notification with enhanced styling
                val builder =
                        NotificationCompat.Builder(context, notification.channelId)
                                .setSmallIcon(notification.iconRes)
                                .setContentTitle(notification.title)
                                .setContentText(notification.message)
                                .setStyle(
                                        NotificationCompat.BigTextStyle()
                                                .bigText(notification.message)
                                )
                                .setContentIntent(pendingIntent)
                                .setAutoCancel(true)
                                .setPriority(notification.priority)
                                .setDefaults(NotificationCompat.DEFAULT_ALL)
                                .setCategory(getCategory(notification))
                                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                                .setSubText("TrackEasy") // Branded sub-text

                // 5. Large icon
                if (largeIcon != null) {
                        builder.setLargeIcon(largeIcon)
                }

                // 6. Group key for notification grouping
                if (groupKey != null) {
                        builder.setGroup(groupKey)
                }

                // 7. Accent color (per notification type)
                notification.colorInt?.let { builder.setColor(it) }

                // 8. Action buttons
                notification.actions.forEachIndexed { index, action ->
                        val actionPendingIntent =
                                PendingIntent.getActivity(
                                        context,
                                        notificationId + index + 1,
                                        action.intent,
                                        PendingIntent.FLAG_UPDATE_CURRENT or
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                                                        PendingIntent.FLAG_IMMUTABLE
                                                else 0
                                )
                        builder.addAction(action.icon, action.title, actionPendingIntent)
                }

                // 9. Fire the notification
                val notificationManager = NotificationManagerCompat.from(context)
                notificationManager.notify(notificationId, builder.build())

                // 10. Post group summary if applicable (for 2+ notifications of same type)
                if (groupKey != null) {
                        postGroupSummary(context, notificationManager, notification, groupKey)
                }
        }

        /** Returns a group key based on notification type for grouping related notifications. */
        private fun getGroupKey(notification: AppNotification): String? {
                return when (notification) {
                        is AppNotification.BudgetAlert -> GROUP_BUDGET
                        is AppNotification.GoalAlert -> GROUP_GOAL
                        is AppNotification.DailyReminder -> GROUP_REMINDER
                        is AppNotification.Motivation -> GROUP_MOTIVATION
                        is AppNotification.CriticalAlert ->
                                null // Critical alerts are always standalone
                        is AppNotification.WeeklySummary ->
                                null // Weekly summaries are standalone
                        is AppNotification.SalaryCredit ->
                                null // Salary credits are singular events
                        is AppNotification.RecurringFired ->
                                null // Recurring fires are standalone
                        is AppNotification.LowBalanceWarning ->
                                null // Low balance warnings are standalone
                }
        }

        /** Returns the notification category for Android system optimization. */
        private fun getCategory(notification: AppNotification): String {
                return when (notification) {
                        is AppNotification.CriticalAlert -> NotificationCompat.CATEGORY_ALARM
                        is AppNotification.BudgetAlert -> NotificationCompat.CATEGORY_STATUS
                        is AppNotification.GoalAlert -> NotificationCompat.CATEGORY_PROGRESS
                        is AppNotification.DailyReminder -> NotificationCompat.CATEGORY_REMINDER
                        is AppNotification.Motivation -> NotificationCompat.CATEGORY_RECOMMENDATION
                        is AppNotification.WeeklySummary -> NotificationCompat.CATEGORY_STATUS
                        is AppNotification.SalaryCredit -> NotificationCompat.CATEGORY_EVENT
                        is AppNotification.RecurringFired -> NotificationCompat.CATEGORY_EVENT
                        is AppNotification.LowBalanceWarning -> NotificationCompat.CATEGORY_STATUS
                }
        }

        /**
         * Posts a group summary notification for grouping. Only shown when there are 2+
         * notifications of the same type.
         */
        @SuppressLint("MissingPermission")
        private fun postGroupSummary(
                context: Context,
                notificationManager: NotificationManagerCompat,
                notification: AppNotification,
                groupKey: String
        ) {
                val (summaryId, summaryTitle) =
                        when (groupKey) {
                                GROUP_BUDGET -> SUMMARY_ID_BUDGET to "Budget Alerts"
                                GROUP_GOAL -> SUMMARY_ID_GOAL to "Goal Updates"
                                else -> return // No summary for reminder/motivation groups
                        }

                val summaryBuilder =
                        NotificationCompat.Builder(context, notification.channelId)
                                .setSmallIcon(notification.iconRes)
                                .setContentTitle(summaryTitle)
                                .setContentText("You have multiple $summaryTitle")
                                .setGroup(groupKey)
                                .setGroupSummary(true)
                                .setAutoCancel(true)
                                .setPriority(notification.priority)
                                .setSubText("TrackEasy")

                notificationManager.notify(summaryId, summaryBuilder.build())
        }
}
