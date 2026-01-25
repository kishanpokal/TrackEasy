package com.kishan.trackeasy.notifications.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.DailyMotivationManager
import com.kishan.trackeasy.notifications.NotificationCenter
import androidx.core.app.NotificationCompat

class DailyReminderSetupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val messages = listOf(
        "Track your spending today — it takes less than a minute.",
        "A small check today avoids a big surprise tomorrow.",
        "Stay consistent — every expense matters.",
        "Quick reminder to keep your finances on track.",
        "Your financial clarity starts with one tap."
    )

    override suspend fun doWork(): Result {
        if (!DailyMotivationManager.canSend(applicationContext)) {
            return Result.success()
        }

        val message = messages.random()

        NotificationCenter.show(
            context = applicationContext,
            title = "TrackEasy",
            message = message,
            channelId = NotificationCenter.CHANNEL_GENERAL,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )

        DailyMotivationManager.markSent(applicationContext)
        return Result.success()
    }
}
