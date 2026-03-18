package com.kishan.trackeasy.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher

class NotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        try {
            val action = intent?.action ?: return
            when (action) {
                "com.kishan.trackeasy.ACTION_SHOW_GENERIC" -> {
                    val title = intent.getStringExtra("title") ?: "TrackEasy"
                    val body = intent.getStringExtra("body") ?: ""

                    NotificationDispatcher.dispatch(
                            context,
                            AppNotification.DailyReminder(title = title, message = body)
                    )
                }
                "com.kishan.trackeasy.ACTION_BUDGET_ALERT" -> {
                    val budgetName = intent.getStringExtra("budget_name") ?: "Budget"
                    val percent = intent.getIntExtra("percent", 0)

                    NotificationDispatcher.dispatch(
                            context,
                            AppNotification.BudgetAlert(
                                    title = "Budget alert: $budgetName",
                                    message = "You've used $percent% of your budget.",
                            )
                    )
                }
            // Add other actions here (snooze / add expense) as needed
            }
        } catch (e: Exception) {
            android.util.Log.e("NotificationReceiver", "Error receiving broadcast", e)
        }
    }
}
