package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.*
import com.kishan.trackeasy.notifications.checkers.BudgetNotificationChecker
import com.kishan.trackeasy.notifications.checkers.GoalNotificationChecker
import java.util.concurrent.TimeUnit

/**
 * DailyNotificationWorker
 *
 * Single DAILY orchestration point for data-driven notifications. It ENQUEUES Goal and Budget
 * checker workers that need Firestore access.
 *
 * Scheduled as a periodic worker (24h) with network constraint since checkers read from Firestore.
 */
class DailyNotificationWorker(context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

        override suspend fun doWork(): Result {
                return try {
                        val workManager = WorkManager.getInstance(applicationContext)

                        // 🔔 Goal notifications (deadline, progress, inactivity, completion)
                        workManager.enqueue(
                                OneTimeWorkRequestBuilder<GoalNotificationChecker>()
                                        .addTag("goal_checker")
                                        .build()
                        )

                        // 🔔 Budget notifications (near limit, exceeded)
                        workManager.enqueue(
                                OneTimeWorkRequestBuilder<BudgetNotificationChecker>()
                                        .addTag("budget_checker")
                                        .build()
                        )

                        Result.success()
                } catch (e: Exception) {
                        Result.retry()
                }
        }

        companion object {

                private const val UNIQUE_WORK_NAME = "daily_notification_worker"

                /**
                 * Call once (app start / boot). Safe to call multiple times — uses KEEP policy.
                 *
                 * NO battery constraint — notifications must always fire. Network constraint
                 * because checkers need Firestore.
                 */
                fun schedule(context: Context) {
                        val constraints =
                                Constraints.Builder()
                                        // Network constraint removed to allow offline scheduling via cached data
                                        .build()

                        val request =
                                PeriodicWorkRequestBuilder<DailyNotificationWorker>(
                                                24,
                                                TimeUnit.HOURS
                                        )
                                        .setConstraints(constraints)
                                        .addTag("daily_notification_checker")
                                        .build()

                        WorkManager.getInstance(context)
                                .enqueueUniquePeriodicWork(
                                        UNIQUE_WORK_NAME,
                                        ExistingPeriodicWorkPolicy.KEEP,
                                        request
                                )
                }

                /**
                 * Call immediately after an expense or contribution is saved to guarantee instant
                 * notification Delivery without waiting for the 24h periodic worker.
                 */
                fun triggerImmediateChecks(context: Context) {
                        val workManager = WorkManager.getInstance(context)
                        workManager.enqueue(
                                OneTimeWorkRequestBuilder<GoalNotificationChecker>()
                                        .addTag("immediate_goal_checker")
                                        .build()
                        )
                        workManager.enqueue(
                                OneTimeWorkRequestBuilder<BudgetNotificationChecker>()
                                        .addTag("immediate_budget_checker")
                                        .build()
                        )
                }
        }
}
