package com.kishan.trackeasy.notifications.workers

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.NotificationCenter
import kotlin.random.Random

class RandomNotificationWorker(appContext: Context, params: WorkerParameters) : Worker(appContext, params) {

    override fun doWork(): Result {
        try {
            val nickname = inputData.getString("nickname") ?: "there"
            val messages = listOf(
                "Quick check: how's your spending today?",
                "A tiny reminder to add your recent receipts.",
                "Stay mindful — check your budget for the week."
            )
            val msg = messages[Random.Default.nextInt(messages.size)]
            NotificationCenter.show(
                context = applicationContext,
                title = "Hey $nickname — TrackEasy",
                message = msg,
                channelId = NotificationCenter.CHANNEL_GENERAL,
                groupKey = NotificationCenter.GROUP_TRANSACTIONS,
                priority = NotificationCompat.PRIORITY_DEFAULT
            )
            return Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.retry()
        }
    }
}