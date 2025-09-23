package com.kishan.trackeasy.notifications.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.NotificationCenter
import com.kishan.trackeasy.notifications.ReminderManager

class MotivationalReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!ReminderManager.canSendDailyReminder(applicationContext)) {
            return Result.success() // Skip if limit reached (safety)
        }

        val title = inputData.getString("title") ?: "TrackEasy"
        val message = inputData.getString("message") ?: "Stay on top of your finances!"

        NotificationCenter.show(
            context = applicationContext,
            title = title,
            message = message,
            channelId = NotificationCenter.CHANNEL_GENERAL,
            priority = androidx.core.app.NotificationCompat.PRIORITY_DEFAULT
        )

        ReminderManager.markReminderSent(applicationContext)
        return Result.success()
    }
}