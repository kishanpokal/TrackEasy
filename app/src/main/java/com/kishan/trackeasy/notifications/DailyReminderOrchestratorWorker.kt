package com.kishan.trackeasy.notifications

import android.content.Context
import android.util.Log
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * DailyReminderOrchestratorWorker
 *
 * Runs once daily (triggered by ExactAlarmScheduler at 00:05 AM or by WorkManager periodic). Resets
 * daily counters and schedules the fixed 8PM reminder + random smart reminders.
 *
 * The exact alarm is the PRIMARY trigger; WorkManager periodic is the FALLBACK.
 */
class DailyReminderOrchestratorWorker(private val context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "DailyOrchestrator"
        private const val FIXED_REMINDER_UNIQUE = "fixed_8pm_reminder"
        private const val RANDOM_REMINDER_PREFIX = "smart_random_reminder_"

        fun schedule(context: Context) {
            val orchestratorRequest =
                    PeriodicWorkRequestBuilder<DailyReminderOrchestratorWorker>(24, TimeUnit.HOURS)
                            .addTag("daily_reminder_orchestrator")
                            .build()

            WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(
                            "daily_reminder_orchestrator",
                            ExistingPeriodicWorkPolicy.KEEP,
                            orchestratorRequest
                    )
        }
    }

    override suspend fun doWork(): Result =
            withContext(Dispatchers.IO) {
                try {
                    // 🔁 Force reset daily counter
                    NotificationStateTracker.forceResetReminders(context)

                    // ✅ Track this run for health checks
                    NotificationStateTracker.markOrchestratorRun(context)
                    Log.d(TAG, "Orchestrator started...")

                    // 📌 Schedule fixed 8PM reminder (WorkManager fallback)
                    scheduleFixedReminder()

                    // 🎲 Schedule smart random reminders
                    scheduleRandomReminders()

                    // 🔔 Re-ensure exact alarms are set for today
                    ExactAlarmScheduler.scheduleAllDailyAlarms(context)

                    Result.success()
                } catch (e: Exception) {
                    Log.e(TAG, "Orchestration failed", e)
                    Result.retry()
                }
            }

    // --------------------------------------------------
    // FIXED 8PM REMINDER (WorkManager fallback for exact alarm)
    // --------------------------------------------------

    private fun scheduleFixedReminder() {
        val now = LocalDateTime.now()
        val target = now.withHour(20).withMinute(0).withSecond(0)

        val finalTarget = if (now.isBefore(target)) target else target.plusDays(1)
        val delay = Duration.between(now, finalTarget).toMillis()

        if (delay <= 0) return

        val request =
                OneTimeWorkRequestBuilder<FixedDailyReminderWorker>()
                        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                        .addTag(FIXED_REMINDER_UNIQUE)
                        .build()

        WorkManager.getInstance(context)
                .enqueueUniqueWork(FIXED_REMINDER_UNIQUE, ExistingWorkPolicy.REPLACE, request)

        Log.d(TAG, "8PM reminder scheduled with ${delay / 60000}min delay")
    }

    // --------------------------------------------------
    // RANDOM SMART REMINDERS
    // --------------------------------------------------

    private fun scheduleRandomReminders() {
        val times = generateSmartRandomTimes()

        times.forEachIndexed { index, dateTime ->
            val delay = Duration.between(LocalDateTime.now(), dateTime).toMillis()
            if (delay <= 0) return@forEachIndexed

            val request =
                    OneTimeWorkRequestBuilder<SmartRandomReminderWorker>()
                            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                            .addTag("$RANDOM_REMINDER_PREFIX$index")
                            .build()

            WorkManager.getInstance(context)
                    .enqueueUniqueWork(
                            "$RANDOM_REMINDER_PREFIX$index",
                            ExistingWorkPolicy.REPLACE,
                            request
                    )
        }

        Log.d(TAG, "Scheduled ${times.size} random reminders")
    }

    /**
     * Generates up to 2 random times between 6:00 AM - 11:00 PM.
     * - Avoids 8PM (reserved for fixed reminder)
     * - Ensures minimum 3 hour gap between times
     * - Has max iteration guard to prevent infinite loop when called late in the day
     */
    private fun generateSmartRandomTimes(): List<LocalDateTime> {
        val today = LocalDate.now()
        val startHour = 6
        val endHour = 23
        val fixedHour = 20
        val maxIterations = 50 // Prevent infinite loop

        val randomTimes = mutableListOf<LocalDateTime>()
        var iterations = 0

        while (randomTimes.size < 2 && iterations < maxIterations) {
            iterations++
            val randomHour = Random.nextInt(startHour, endHour)
            val randomMinute = Random.nextInt(0, 60)

            // Skip the fixed 8PM hour slot
            if (randomHour == fixedHour) continue

            val candidate = today.atTime(randomHour, randomMinute)

            // Skip past times (with 5 min buffer)
            if (candidate.isBefore(LocalDateTime.now().plusMinutes(5))) continue

            // Ensure 3 hour gap from existing times
            val isValid = randomTimes.none { Duration.between(it, candidate).abs().toHours() < 3 }

            if (isValid) {
                randomTimes.add(candidate)
            }
        }

        if (iterations >= maxIterations) {
            Log.w(TAG, "Hit max iterations generating random times (generated ${randomTimes.size})")
        }

        return randomTimes.sorted()
    }
}
