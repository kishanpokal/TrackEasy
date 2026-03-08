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

    /** Daily gentle reminder to log expenses. */
    data class DailyReminder(
            override val title: String,
            override val message: String,
            override val actions: List<NotificationAction> = emptyList()
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_REMINDER
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notification
        override val destination = "add_expense"
    }

    /** Motivational quotes to encourage saving. */
    data class Motivation(override val title: String, override val message: String) :
            AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_MOTIVATION
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notification
        override val destination = "home"
    }

    /** Alerts users when they are nearing or exceeding their budget limit. */
    data class BudgetAlert(
            override val title: String,
            override val message: String,
            override val priority: Int = NotificationCompat.PRIORITY_HIGH,
            override val colorInt: Int? = android.graphics.Color.RED
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_BUDGET
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notification
        override val destination = "budget"
    }

    /** Alerts users regarding goal progress. */
    data class GoalAlert(
            override val title: String,
            override val message: String,
            override val goalId: String
    ) : AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_GOAL
        override val priority = NotificationCompat.PRIORITY_HIGH
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notification
        override val destination = "goals"
    }

    /** Critical generic alerts, for example, wallet going into negative balance. */
    data class CriticalAlert(override val title: String, override val message: String) :
            AppNotification() {
        override val channelId = NotificationDispatcher.CHANNEL_ALERT
        override val priority = NotificationCompat.PRIORITY_HIGH
        override val iconRes = com.kishan.trackeasy.R.drawable.ic_notification
        override val colorInt = android.graphics.Color.RED
        override val destination = "home"
    }
}
