package com.kishan.trackeasy.workers

import android.content.Context
import androidx.work.*
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.GlobalDailyReminderManager
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * DailyResetWorker
 *
 * Runs every day at 00:05 AM.
 *
 * Responsibilities:
 * 1. Reset daily reminder state
 * 2. Trigger DailyReminderOrchestratorWorker (new smart system)
 * 3. Schedule itself again for tomorrow
 *
 * This is the ONLY daily reset entry point.
 */
class DailyResetWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val UNIQUE_WORK_NAME = "daily_reset_worker"
        private const val ORCHESTRATOR_WORK_NAME = "daily_reminder_orchestrator"
    }

    override suspend fun doWork(): Result {
        return try {
            val context = applicationContext

            // ------------------------------------------------------------
            // 1️⃣ Reset Daily Reminder State (max 3 per day, counters etc.)
            // ------------------------------------------------------------
            // Use the suspend API to force reset at midnight
            GlobalDailyReminderManager(context).forceReset()

            // ------------------------------------------------------------
            // 2️⃣ Trigger NEW Smart Reminder System
            // ------------------------------------------------------------
            val orchestratorRequest =
                OneTimeWorkRequestBuilder<DailyReminderOrchestratorWorker>()
                    .setInitialDelay(1, TimeUnit.MINUTES) // small buffer after midnight
                    .addTag("daily_orchestrator")
                    .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                ORCHESTRATOR_WORK_NAME,
                ExistingWorkPolicy.REPLACE, // always regenerate today's schedule
                orchestratorRequest
            )

            // ------------------------------------------------------------
            // 3️⃣ Schedule Tomorrow's DailyResetWorker
            // ------------------------------------------------------------
            val nextRunTime = calculateNextRunTime(hour = 0, minute = 5)
            val delayMs = nextRunTime - System.currentTimeMillis()

            if (delayMs > 0) {
                val nextResetRequest =
                    OneTimeWorkRequestBuilder<DailyResetWorker>()
                        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                        .build()

                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    nextResetRequest
                )
            }

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry() // rare fallback safety
        }
    }

    /**
     * Calculates next run at given hour/minute (timezone safe).
     */
    private fun calculateNextRunTime(hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)

        var nextRun = now
            .withHour(hour)
            .withMinute(minute)
            .withSecond(0)
            .withNano(0)

        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }

        return nextRun.toInstant().toEpochMilli()
    }
}
