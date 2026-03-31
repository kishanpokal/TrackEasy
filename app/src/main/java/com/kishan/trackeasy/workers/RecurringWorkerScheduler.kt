package com.kishan.trackeasy.workers

import android.content.Context
import android.util.Log
import androidx.work.*
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * Schedules and cancels [RecurringTransactionWorker].
 *
 * It uses precise OneTimeWorkRequests for exact moments of occurrences,
 * keeping the next 3 occurrences queued for maximum reliability.
 */
object RecurringWorkerScheduler {

    private const val TAG = "RecurringScheduler"
    private const val UNIQUE_WORK_NAME = "recurring_transactions_daily"

    /**
     * Schedules exact OneTimeWorkerRequests for the given precise occurrences.
     */
    fun scheduleExact(
        context: Context,
        templateId: String,
        occurrenceDateTimes: List<LocalDateTime>
    ) {
        val workManager = WorkManager.getInstance(context)
        val now = LocalDateTime.now()

        for (i in occurrenceDateTimes.indices) {
            val dateTime = occurrenceDateTimes[i]
            val uniqueName = "recurring_${templateId}_occ_$i"
            
            val delayMillis = if (dateTime.isAfter(now)) {
                ChronoUnit.MILLIS.between(now, dateTime)
            } else {
                0L // Run immediately if it's already past due
            }

            val inputData = workDataOf(
                "recurringId" to templateId,
                "occurrenceDateTime" to dateTime.toString()
            )

            // No network constraint! It caches offline if no internet.
            val constraints = Constraints.Builder().build()

            val request = OneTimeWorkRequestBuilder<RecurringTransactionWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setInputData(inputData)
                .addTag(templateId)
                .addTag("recurring_exact")
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15_000L,
                    TimeUnit.MILLISECONDS
                )
                .build()

            workManager.enqueueUniqueWork(
                uniqueName,
                ExistingWorkPolicy.REPLACE, // Update if altered
                request
            )
            Log.d(TAG, "Scheduled exact worker $uniqueName for $dateTime (delay: $delayMillis ms)")
        }
    }

    /**
     * Cancels all scheduled exact workers for a given template.
     */
    fun cancelExact(context: Context, templateId: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag(templateId)
        Log.d(TAG, "Cancelled exact workers for template: $templateId")
    }

    /**
     * Optional global fallback. Kept for migration or safety catch-all.
     */
    fun schedule(context: Context) {
        val constraints = Constraints.Builder().build() // Removed network constraint

        val request = PeriodicWorkRequestBuilder<RecurringTransactionWorker>(
            24, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .addTag(UNIQUE_WORK_NAME)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15_000L,
                TimeUnit.MILLISECONDS
            )
            .build()

        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )

        Log.d(TAG, "Recurring global fallback worker scheduled")
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
