package com.kishan.trackeasy.notifications.workers

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class MonthlyBudgetReminderWorker(context: Context, params: WorkerParameters) :
        Worker(context, params) {

    override fun doWork(): Result {
        // Send the monthly reminder
        NotificationDispatcher.dispatch(
                context = applicationContext,
                notification =
                        AppNotification.BudgetAlert(
                                title = "TrackEasy Budget Reminder",
                                message =
                                        "It's the 1st! Time to set or review your monthly budgets and stay on track.",
                        )
        )

        // Schedule next month's reminder
        scheduleNextMonthlyReminder()

        return Result.success()
    }

    private fun scheduleNextMonthlyReminder() {
        val workManager = WorkManager.getInstance(applicationContext)
        val uniqueName = "monthly_budget_reminder"

        val nextRun = calculateNextFirstAt8AM()
        val delay = nextRun - System.currentTimeMillis()
        if (delay > 0) {
            val nextRequest =
                    OneTimeWorkRequestBuilder<MonthlyBudgetReminderWorker>()
                            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                            .build()
            workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, nextRequest)
        }
    }

    private fun calculateNextFirstAt8AM(): Long {
        val now = LocalDateTime.now()
        val nextFirst =
                if (now.dayOfMonth == 1 && now.hour >= 8) {
                    now.plusMonths(1).withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0)
                } else {
                    now.withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0).let {
                        if (it.isBefore(now)) it.plusMonths(1) else it
                    }
                }
        return nextFirst.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
