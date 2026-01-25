package com.kishan.trackeasy.workers

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.work.*
import com.kishan.trackeasy.notifications.workers.DailyReminderSetupWorker
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Runs every day at ~00:05 AM
 * Purpose:
 * 1. Reset daily counters (if you have any)
 * 2. Trigger the new smart notification system
 * 3. Schedule itself for tomorrow
 */
class DailyResetWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    companion object {
        const val UNIQUE_WORK_NAME = "daily_reset_worker"
        private const val REMINDER_SETUP_WORK_NAME = "daily_reminder_setup"
    }

    @RequiresApi(Build.VERSION_CODES.GINGERBREAD)
    override fun doWork(): Result {
        return try {
            // 1. YOUR EXISTING DAILY LOGIC (keep whatever you already do)
            // Example: reset daily spending limit, clear temp data, etc.
            // resetDailyCounters()
            // clearTemporaryCache()

            // 2. Trigger the SMART NOTIFICATION SYSTEM (3 reminders + welcome back logic)
            val reminderSetupRequest = OneTimeWorkRequestBuilder<DailyReminderSetupWorker>()
                .setInitialDelay(2, TimeUnit.MINUTES) // Run at ~00:07 AM
                .addTag("daily_reminder_setup")
                .build()

            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                REMINDER_SETUP_WORK_NAME,
                ExistingWorkPolicy.REPLACE, // Always refresh today's plan
                reminderSetupRequest
            )

            // 3. Schedule TOMORROW'S DailyResetWorker at 00:05 AM
            val tomorrowAt005 = calculateNextRunTime(hour = 0, minute = 5)
            val delayMs = tomorrowAt005 - System.currentTimeMillis()

            if (delayMs > 0) {
                val nextResetRequest = OneTimeWorkRequestBuilder<DailyResetWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()

                WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    nextResetRequest
                )
            }

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry() // Retry on failure (rare but safe)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun calculateNextRunTime(hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        var nextRun = ZonedDateTime.now(zone)
            .withHour(hour)
            .withMinute(minute)
            .withSecond(0)
            .withNano(0)

        if (!nextRun.isAfter(ZonedDateTime.now(zone))) {
            nextRun = nextRun.plusDays(1)
        }

        return nextRun.toInstant().toEpochMilli()
    }
}