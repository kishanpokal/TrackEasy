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
 *
 * Also provides:
 *  - A daily periodic fallback worker that catches up on any missed occurrences.
 *  - An on-demand catch-up worker (for app launch and boot recovery).
 */
object RecurringWorkerScheduler {

    private const val TAG = "RecurringScheduler"
    private const val UNIQUE_PERIODIC_NAME = "recurring_transactions_daily"
    private const val UNIQUE_CATCHUP_NAME = "recurring_catchup_immediate"

    // ──────────────────────────────────────────────
    //  Exact Occurrence Scheduling
    // ──────────────────────────────────────────────

    /**
     * Schedules exact OneTimeWorkerRequests for the given precise occurrences.
     *
     * Uses a dateTime-based unique name to avoid collisions:
     *   recurring_{templateId}_{dateTime-hash}
     *
     * @param uid The authenticated user's UID, passed into inputData so the worker
     *            has auth context even when FirebaseAuth.currentUser is null (background).
     */
    fun scheduleExact(
        context: Context,
        templateId: String,
        occurrenceDateTimes: List<LocalDateTime>,
        uid: String? = null
    ) {
        val workManager = WorkManager.getInstance(context)
        val now = LocalDateTime.now()

        Log.d(TAG, "┌─── scheduleExact() for template=$templateId ───")
        Log.d(TAG, "│ Occurrences to schedule: ${occurrenceDateTimes.size}")
        Log.d(TAG, "│ UID provided: ${uid != null}")

        if (occurrenceDateTimes.isEmpty()) {
            Log.w(TAG, "│ No occurrences to schedule — skipping")
            Log.d(TAG, "└─────────────────────────────────────────────")
            return
        }

        for (dateTime in occurrenceDateTimes) {
            // Use a dateTime-derived hash so each occurrence gets a truly unique name
            val dateTimeKey = dateTime.toString().replace(":", "").replace("-", "").replace("T", "_")
            val uniqueName = "recurring_${templateId}_at_$dateTimeKey"

            val delayMillis = if (dateTime.isAfter(now)) {
                ChronoUnit.MILLIS.between(now, dateTime)
            } else {
                0L // Run immediately if it's already past due
            }

            val inputBuilder = Data.Builder()
                .putString("recurringId", templateId)
                .putString("occurrenceDateTime", dateTime.toString())
            if (!uid.isNullOrBlank()) {
                inputBuilder.putString("uid", uid)
            }

            // No network constraint — it caches offline if no internet.
            val request = OneTimeWorkRequestBuilder<RecurringTransactionWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(inputBuilder.build())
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
                ExistingWorkPolicy.REPLACE,
                request
            )
            Log.d(TAG, "│ ✓ Scheduled: $uniqueName → $dateTime (delay: ${delayMillis}ms / ${delayMillis / 1000}s)")
        }

        Log.d(TAG, "└─── scheduleExact() complete ───────────────")
    }

    // ──────────────────────────────────────────────
    //  Cancel Exact Workers
    // ──────────────────────────────────────────────

    /**
     * Cancels all scheduled exact workers for a given template.
     */
    fun cancelExact(context: Context, templateId: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag(templateId)
        Log.d(TAG, "✗ Cancelled all exact workers for template: $templateId")
    }

    // ──────────────────────────────────────────────
    //  Daily Periodic Fallback Worker
    // ──────────────────────────────────────────────

    /**
     * Schedules a daily periodic fallback worker that catches up on missed occurrences.
     * Runs every 24 hours. Uses KEEP policy so it won't restart if already scheduled.
     */
    fun schedule(context: Context, uid: String? = null) {
        val inputBuilder = Data.Builder()
        if (!uid.isNullOrBlank()) {
            inputBuilder.putString("uid", uid)
        }
        // Mark as a global fallback worker (no specific recurringId)
        inputBuilder.putBoolean("isFallback", true)

        val request = PeriodicWorkRequestBuilder<RecurringTransactionWorker>(
            24, TimeUnit.HOURS
        )
            .setInputData(inputBuilder.build())
            .addTag(UNIQUE_PERIODIC_NAME)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15_000L,
                TimeUnit.MILLISECONDS
            )
            .build()

        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )

        Log.d(TAG, "✓ Recurring daily fallback worker scheduled (24h periodic)")
    }

    // ──────────────────────────────────────────────
    //  Immediate Catch-Up Worker
    // ──────────────────────────────────────────────

    /**
     * Enqueues a ONE-TIME worker that runs immediately to catch up on missed
     * recurring transactions. Called:
     *   - On every app launch (lazy loading)
     *   - After device reboot (BootReceiver)
     *
     * Uses REPLACE policy so only one catch-up can be active at a time.
     */
    fun scheduleCatchUp(context: Context, uid: String? = null) {
        val inputBuilder = Data.Builder()
            .putBoolean("isCatchUp", true)
        if (!uid.isNullOrBlank()) {
            inputBuilder.putString("uid", uid)
        }

        val request = OneTimeWorkRequestBuilder<RecurringTransactionWorker>()
            .setInputData(inputBuilder.build())
            .addTag("recurring_catchup")
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15_000L,
                TimeUnit.MILLISECONDS
            )
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork(
                UNIQUE_CATCHUP_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )

        Log.d(TAG, "✓ Immediate catch-up worker enqueued (one-time)")
    }

    // ──────────────────────────────────────────────
    //  Cancel All
    // ──────────────────────────────────────────────

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_PERIODIC_NAME)
        Log.d(TAG, "✗ Cancelled periodic fallback worker")
    }
}
