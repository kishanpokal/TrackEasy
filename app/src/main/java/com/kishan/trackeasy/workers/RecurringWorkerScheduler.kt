package com.kishan.trackeasy.workers

import android.content.Context
import android.util.Log
import androidx.work.*
import java.util.concurrent.TimeUnit

/**
 * Schedules and cancels the daily [RecurringTransactionWorker].
 *
 * Uses a PeriodicWorkRequest running every 24 hours with:
 * - ExistingPeriodicWorkPolicy.KEEP (won't re-schedule if already running)
 * - NetworkType.CONNECTED constraint (needs Firestore access)
 * - Tag: "recurring_transactions_daily"
 */
object RecurringWorkerScheduler {

    private const val TAG = "RecurringScheduler"
    private const val UNIQUE_WORK_NAME = "recurring_transactions_daily"

    /**
     * Schedules the RecurringTransactionWorker to run every 24 hours.
     * Uses KEEP policy so calling this multiple times is safe — it won't
     * reset an already-scheduled worker.
     */
    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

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

        Log.d(TAG, "Recurring transaction worker scheduled (24h periodic, KEEP policy)")
    }

    /**
     * Cancels the scheduled RecurringTransactionWorker.
     */
    fun cancel(context: Context) {
        WorkManager.getInstance(context)
            .cancelUniqueWork(UNIQUE_WORK_NAME)
        Log.d(TAG, "Recurring transaction worker cancelled")
    }
}
