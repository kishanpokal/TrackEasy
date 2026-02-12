package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.coroutineScope
import java.time.*
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class DailyReminderOrchestratorWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {

        private const val UNIQUE_NAME = "daily_reminder_orchestrator"
        private const val FIXED_REMINDER_UNIQUE = "fixed_8pm_reminder"
        private const val RANDOM_REMINDER_PREFIX = "smart_random_reminder_"

        fun schedule(context: Context) {
            val delay = calculateInitialDelayTo00_05()

            val request = OneTimeWorkRequestBuilder<DailyReminderOrchestratorWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .addTag(UNIQUE_NAME)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        private fun calculateInitialDelayTo00_05(): Long {
            val now = LocalDateTime.now()
            val nextRun = now.withHour(0).withMinute(5).withSecond(0)

            val target = if (now.isBefore(nextRun)) {
                nextRun
            } else {
                nextRun.plusDays(1)
            }

            return Duration.between(now, target).toMillis()
        }
    }

    override suspend fun doWork(): Result = coroutineScope {
        try {
            val manager = GlobalDailyReminderManager(context)

            // 🔁 Force reset daily counter
            manager.forceReset()

            // 📌 Schedule fixed 8PM reminder
            scheduleFixedReminder()

            // 🎲 Schedule two smart random reminders
            scheduleRandomReminders()

            // 🔄 Schedule next day's orchestrator
            schedule(context)

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    // --------------------------------------------------
    // FIXED 8PM REMINDER
    // --------------------------------------------------

    private fun scheduleFixedReminder() {
        val now = LocalDateTime.now()
        val target = now.withHour(20).withMinute(0).withSecond(0)

        val finalTarget = if (now.isBefore(target)) {
            target
        } else {
            target.plusDays(1)
        }

        val delay = Duration.between(now, finalTarget).toMillis()

        val request = OneTimeWorkRequestBuilder<FixedDailyReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag(FIXED_REMINDER_UNIQUE)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            FIXED_REMINDER_UNIQUE,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    // --------------------------------------------------
    // RANDOM SMART REMINDERS
    // --------------------------------------------------

    private fun scheduleRandomReminders() {
        val times = generateSmartRandomTimes()

        times.forEachIndexed { index, dateTime ->
            val delay = Duration.between(LocalDateTime.now(), dateTime).toMillis()

            val request = OneTimeWorkRequestBuilder<SmartRandomReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .addTag("$RANDOM_REMINDER_PREFIX$index")
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "$RANDOM_REMINDER_PREFIX$index",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    /**
     * Generates 2 random times between:
     * 6:00 AM - 11:00 PM
     * Avoids 8:00 PM
     * Ensures minimum 3 hour gap between them
     */
    private fun generateSmartRandomTimes(): List<LocalDateTime> {
        val today = LocalDate.now()
        val startHour = 6
        val endHour = 23
        val fixedHour = 20

        val randomTimes = mutableListOf<LocalDateTime>()

        while (randomTimes.size < 2) {
            val randomHour = Random.nextInt(startHour, endHour)
            val randomMinute = Random.nextInt(0, 60)

            if (randomHour == fixedHour) continue

            val candidate = today.atTime(randomHour, randomMinute)

            // Skip past times
            if (candidate.isBefore(LocalDateTime.now())) continue

            // Ensure 3 hour gap
            val isValid = randomTimes.none {
                Duration.between(it, candidate).abs().toHours() < 3
            }

            if (isValid) {
                randomTimes.add(candidate)
            }
        }

        return randomTimes.sorted()
    }
}
