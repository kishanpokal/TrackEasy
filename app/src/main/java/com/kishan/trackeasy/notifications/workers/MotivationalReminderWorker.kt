package com.kishan.trackeasy.notifications.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.notifications.NotificationStateTracker

/**
 * MotivationalReminderWorker
 *
 * Sends a motivational notification. Respects daily limit (3 per day). Triggered by AlarmReceiver
 * at 9AM, 1PM, and 6PM via exact alarms, or as a fallback by SmartRandomReminderWorker.
 */
class MotivationalReminderWorker(context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Check if we can still send motivational notifications today
        if (!NotificationStateTracker.canSendMotivation(applicationContext)) {
            return Result.success() // Daily limit reached
        }

        val title = inputData.getString("title") ?: "💡 TrackEasy"
        val message = inputData.getString("message") ?: "Stay on top of your finances!"

        NotificationDispatcher.dispatch(
                context = applicationContext,
                notification =
                        AppNotification.Motivation(
                                title = title,
                                message = message,
                        )
        )

        NotificationStateTracker.markMotivationSent(applicationContext)
        return Result.success()
    }
}
