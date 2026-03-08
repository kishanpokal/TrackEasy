package com.kishan.trackeasy.notifications

import android.content.Context
import android.util.Log
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A safety fallback worker that runs every 6 hours. It checks if the main notification system is
 * healthy — if the orchestrator hasn't run in 24 hours, it triggers a one-time recovery run and
 * re-schedules exact alarms.
 *
 * NO constraints — safety worker must always run regardless of battery/network.
 */
class SafetyNotificationWorker(context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

        override suspend fun doWork(): Result =
                withContext(Dispatchers.IO) {
                        try {
                                Log.d("SafetyWorker", "Checking notification system health...")

                                val hasRunRecently =
                                        NotificationStateTracker.hasOrchestratorRunRecently(
                                                applicationContext
                                        )

                                if (!hasRunRecently) {
                                        Log.w(
                                                "SafetyWorker",
                                                "Orchestrator hasn't run recently. Triggering safety restart..."
                                        )

                                        // Trigger orchestrator without network constraint
                                        val oneTimeTrigger =
                                                OneTimeWorkRequestBuilder<
                                                                DailyReminderOrchestratorWorker>()
                                                        .addTag("safety_recovery")
                                                        .build()

                                        WorkManager.getInstance(applicationContext)
                                                .enqueue(oneTimeTrigger)

                                        // Re-schedule exact alarms in case they were lost
                                        ExactAlarmScheduler.scheduleAllDailyAlarms(
                                                applicationContext
                                        )
                                } else {
                                        Log.d("SafetyWorker", "Notification system is healthy.")
                                }

                                Result.success()
                        } catch (e: Exception) {
                                Log.e("SafetyWorker", "Failed to verify notification health", e)
                                Result.retry()
                        }
                }

        companion object {
                fun schedule(context: Context) {
                        // NO constraints — safety must always run
                        val safetyRequest =
                                PeriodicWorkRequestBuilder<SafetyNotificationWorker>(
                                                6,
                                                java.util.concurrent.TimeUnit.HOURS
                                        )
                                        .addTag("safety_worker")
                                        .build()

                        WorkManager.getInstance(context)
                                .enqueueUniquePeriodicWork(
                                        "notification_safety_fallback",
                                        ExistingPeriodicWorkPolicy.KEEP,
                                        safetyRequest
                                )
                }
        }
}
