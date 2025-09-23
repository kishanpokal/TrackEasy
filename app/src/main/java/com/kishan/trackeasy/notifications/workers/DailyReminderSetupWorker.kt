package com.kishan.trackeasy.notifications.workers

import android.content.Context
import androidx.work.*
import com.kishan.trackeasy.notifications.NotificationCenter
import com.kishan.trackeasy.notifications.ReminderManager
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class DailyReminderSetupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME = "daily_reminder_setup"
        private const val TAG_REMINDER = "motivational_reminder"

        private val MESSAGES = listOf(
            "Your future self will thank you for tracking today",
            "Small expenses add up — stay on top of them!",
            "One quick log keeps your budget crystal clear",
            "You're doing great — just 30 seconds to stay in control",
            "Financial peace is just one tap away",
            "Every rupee tracked is a rupee saved",
            "Consistency is the key — you've got this!",
            "Check in quick — how’s your spending today?",
            "Hey! Ready to stay in control of your money today?"
        )
    }

    override suspend fun doWork(): Result {
        // 1. Cancel any old pending reminders
        WorkManager.getInstance(applicationContext).cancelAllWorkByTag(TAG_REMINDER)

        // 2. Send "Welcome back" if user was away
        if (ReminderManager.shouldSendWelcomeBack(applicationContext)) {
            sendWelcomeBackReminder()
            ReminderManager.markReminderSent(applicationContext)
        }

        // 3. Schedule exactly 3 reminders for today
        scheduleThreeDailyReminders()

        return Result.success()
    }

    private suspend fun sendWelcomeBackReminder() {
        val nickname = getNickname() // Optional: personalize
        val title = "Welcome back${if (nickname.isNotBlank()) ", $nickname" else ""}!"
        val message = "We've missed you! Ready to take control of your money again?"

        NotificationCenter.show(
            context = applicationContext,
            title = title,
            message = message,
            channelId = NotificationCenter.CHANNEL_GENERAL,
            priority = androidx.core.app.NotificationCompat.PRIORITY_DEFAULT
        )
    }

    private fun scheduleThreeDailyReminders() {
        val now = System.currentTimeMillis()
        val todayStart = now - (now % (24 * 60 * 60 * 1000)) // Midnight today
        val today9AM = todayStart + TimeUnit.HOURS.toMillis(9)
        val today9PM = todayStart + TimeUnit.HOURS.toMillis(21)

        val availableWindowStart = if (now < today9AM) today9AM else now + TimeUnit.HOURS.toMillis(1)
        val windowEnd = today9PM

        if (availableWindowStart >= windowEnd) return // Too late today

        val delays = mutableListOf<Long>()
        repeat(3) {
            val randomTime = availableWindowStart + Random.nextLong(0, windowEnd - availableWindowStart)
            val delay = randomTime - now
            if (delay > 0) delays.add(delay)
        }

        delays.shuffled().take(3).forEach { delayMs ->
            val message = MESSAGES.random()
            val title = "Hey${if (getNickname().isNotBlank()) " ${getNickname()}" else ""}"

            val data = workDataOf(
                "title" to title,
                "message" to message
            )

            val request = OneTimeWorkRequestBuilder<MotivationalReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .addTag(TAG_REMINDER)
                .build()

            WorkManager.getInstance(applicationContext).enqueue(request)
        }
    }

    private fun getNickname(): String {
        // TODO: Replace with real nickname from DataStore or Firestore
        // Example: return UserPreferences(applicationContext).nicknameFlow.first() ?: ""
        return ""
    }
}