package com.kishan.trackeasy.workers

import android.content.Context
import android.util.Log
import androidx.work.*
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.ExactAlarmScheduler
import com.kishan.trackeasy.notifications.NotificationStateTracker
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * DailyResetWorker
 *
 * Runs every day at 00:05 AM (triggered by ExactAlarmScheduler or WorkManager).
 *
 * Responsibilities:
 * 1. Reset daily reminder state
 * 2. Trigger DailyReminderOrchestratorWorker
 * 3. Re-schedule exact alarms for the new day
 * 4. Schedule itself again for tomorrow
 */
class DailyResetWorker(appContext: Context, params: WorkerParameters) :
        CoroutineWorker(appContext, params) {

    companion object {
        const val UNIQUE_WORK_NAME = "daily_reset_worker"
        private const val ORCHESTRATOR_WORK_NAME = "daily_reminder_orchestrator"
        private const val TAG = "DailyResetWorker"
    }

    override suspend fun doWork(): Result {
        return try {
            val context = applicationContext
            Log.d(TAG, "Daily reset started")

            // 1️⃣ Reset Daily Reminder State (max per day counters)
            NotificationStateTracker.forceResetReminders(context)

            // 2️⃣ Trigger NEW Smart Reminder System
            val orchestratorRequest =
                    OneTimeWorkRequestBuilder<DailyReminderOrchestratorWorker>()
                            .setInitialDelay(1, TimeUnit.MINUTES)
                            .addTag("daily_orchestrator")
                            .build()

            WorkManager.getInstance(context)
                    .enqueueUniqueWork(
                            ORCHESTRATOR_WORK_NAME,
                            ExistingWorkPolicy.REPLACE,
                            orchestratorRequest
                    )

            // 3️⃣ Re-schedule exact alarms for the new day
            ExactAlarmScheduler.scheduleAllDailyAlarms(context)

            // 4️⃣ Schedule Tomorrow's DailyResetWorker
            val nextRunTime = calculateNextRunTime(hour = 0, minute = 5)
            val delayMs = nextRunTime - System.currentTimeMillis()

            if (delayMs > 0) {
                val nextResetRequest =
                        OneTimeWorkRequestBuilder<DailyResetWorker>()
                                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                                .addTag("daily_reset")
                                .build()

                WorkManager.getInstance(context)
                        .enqueueUniqueWork(
                                UNIQUE_WORK_NAME,
                                ExistingWorkPolicy.REPLACE,
                                nextResetRequest
                        )
            }

            Log.d(TAG, "Daily reset completed successfully")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Daily reset failed", e)
            Result.retry()
        }
    }

    private fun calculateNextRunTime(hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var nextRun = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }
        return nextRun.toInstant().toEpochMilli()
    }
}
