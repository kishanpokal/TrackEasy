package com.kishan.trackeasy.notifications

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat

/**
 * Represents a predefined action attached to a notification, such as "Add Expense". It contains the
 * label to display on the button and the intent that will be fired when the user taps on it.
 */
data class NotificationAction(
        val title: String,
        val intent: Intent,
        @DrawableRes val icon: Int = 0
)

/**
 * A robust, typed definition of all notifications within the application. By using a sealed class,
 * we decouple the "what" (the notification payload) from the "how" (how the NotificationManager
 * dispatches it).
 *
 * Each subtype uses a **distinct notification icon** for professional appearance.
 */
sealed class AppNotification {

    abstract val title: String
    abstract val message: String
    abstract val channelId: String
    open val priority: Int = NotificationCompat.PRIORITY_HIGH
    @get:DrawableRes abstract val iconRes: Int

    // An optional destination to pass into the PendingIntent for deep-linking
    open val destination: String? = null
    open val goalId: String? = null

    // Optional Color associated with the notification (e.g., Red for critical alerts)
    open val colorInt: Int? = null

    // A list of optional Quick Actions to display as Action Buttons on the notification
    open val actions: List<NotificationAction> = emptyList()

    /** Daily gentle reminder to log expenses. Uses clock+pencil icon. */
    data class DailyReminder(
            override val title: String,
            override val message: String,
            override val actions: List<NotificationAction> = emptyList()
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_REMINDER
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_reminder
        override val destination = "add_expense"
        override val colorInt: Int = 0xFF4FC3F7.toInt() // Light Blue
    }

    /** Motivational quotes to encourage saving. Uses lightbulb icon. */
    data class Motivation(override val title: String, override val message: String) :
            AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_MOTIVATION
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_motivation
        override val destination = "home"
        override val colorInt: Int = 0xFFFFB74D.toInt() // Amber/Orange
    }

    /** Alerts users when they are nearing or exceeding their budget limit. Uses wallet icon. */
    data class BudgetAlert(
            override val title: String,
            override val message: String,
            override val priority: Int = NotificationCompat.PRIORITY_HIGH,
            override val colorInt: Int? = 0xFFEF5350.toInt() // Red
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_BUDGET
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_budget
        override val destination = "budget"
    }

    /** Alerts users regarding goal progress. Uses target/bullseye icon. */
    data class GoalAlert(
            override val title: String,
            override val message: String,
            override val goalId: String
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_GOAL
        override val priority = NotificationCompat.PRIORITY_HIGH
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_goal
        override val destination = "goals"
        override val colorInt: Int = 0xFF66BB6A.toInt() // Green
    }

    /** Critical generic alerts, for example, wallet going into negative balance. Uses warning icon. */
    data class CriticalAlert(override val title: String, override val message: String) :
            AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_ALERT
        override val priority = NotificationCompat.PRIORITY_HIGH
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_critical
        override val colorInt = android.graphics.Color.RED
        override val destination = "home"
    }

    /** Weekly spending summary. Uses bar chart icon. */
    data class WeeklySummary(
            override val title: String,
            override val message: String
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_GENERAL
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_summary
        override val destination = "analytics"
        override val colorInt: Int = 0xFF7E57C2.toInt() // Deep Purple
    }

    /** Monthly Salary auto-credited. */
    data class SalaryCredit(
            override val title: String,
            override val message: String
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_GENERAL
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_summary
        override val destination = "home"
        override val colorInt: Int = 0xFF4CAF50.toInt() // Green
    }

    /** Recurring transaction auto-fired by RecurringTransactionWorker. */
    data class RecurringFired(
            override val title: String,
            override val message: String,
            val isIncome: Boolean = true
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_GENERAL
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_summary
        override val destination = "home"
        override val colorInt: Int =
                if (isIncome) 0xFF4CAF50.toInt() else 0xFFEF5350.toInt()
    }

    /** Warning when a recurring expense cannot fire due to low wallet balance. */
    data class LowBalanceWarning(
            override val title: String,
            override val message: String
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_ALERT
        override val priority = NotificationCompat.PRIORITY_HIGH
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notif_budget
        override val destination = "home"
        override val colorInt: Int = 0xFFFF9800.toInt() // Orange warning
    }
}
