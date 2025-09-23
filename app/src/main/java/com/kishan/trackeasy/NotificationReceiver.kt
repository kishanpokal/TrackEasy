package com.kishan.trackeasy.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kishan.trackeasy.notifications.NotificationCenter
import com.kishan.trackeasy.R

class NotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        try {
            val action = intent?.action ?: return
            when (action) {
                "com.kishan.trackeasy.ACTION_SHOW_GENERIC" -> {
                    val title = intent.getStringExtra("title") ?: "TrackEasy"
                    val body = intent.getStringExtra("body") ?: ""
                    NotificationCenter.show(
                        context = context,
                        title = title,
                        message = body,
                        channelId = NotificationCenter.CHANNEL_GENERAL
                    )
                }
                "com.kishan.trackeasy.ACTION_BUDGET_ALERT" -> {
                    val budgetName = intent.getStringExtra("budget_name") ?: "Budget"
                    val percent = intent.getIntExtra("percent", 0)
                    NotificationCenter.show(
                        context = context,
                        title = "Budget alert: $budgetName",
                        message = "You've used $percent% of your budget.",
                        channelId = NotificationCenter.CHANNEL_BUDGET,
                        priority = androidx.core.app.NotificationCompat.PRIORITY_HIGH
                    )
                }
                // Add other actions here (snooze / add expense) as needed
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
