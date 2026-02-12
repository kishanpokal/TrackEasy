package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.*
import com.kishan.trackeasy.notifications.checkers.BudgetNotificationChecker
import com.kishan.trackeasy.notifications.checkers.GoalNotificationChecker
import java.util.concurrent.TimeUnit

/**
 * DailyNotificationWorker
 *
 * Single DAILY orchestration point.
 * It ENQUEUES checker workers.
 */
class DailyNotificationWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {

            val workManager = WorkManager.getInstance(applicationContext)

            // 🔔 Goal notifications
            workManager.enqueue(
                OneTimeWorkRequestBuilder<GoalNotificationChecker>().build()
            )

            // 🔔 Budget notifications
            workManager.enqueue(
                OneTimeWorkRequestBuilder<BudgetNotificationChecker>().build()
            )

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {

        private const val UNIQUE_WORK_NAME = "daily_notification_worker"

        /**
         * Call once (app start / login).
         * Safe to call multiple times.
         */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request =
                PeriodicWorkRequestBuilder<DailyNotificationWorker>(
                    1, TimeUnit.DAYS
                )
                    .setConstraints(constraints)
                    .build()

            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
        }
    }
}
