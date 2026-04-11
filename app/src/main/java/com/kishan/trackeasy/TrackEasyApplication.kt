package com.kishan.trackeasy

import android.app.Application
import android.util.Log
import androidx.work.*
import com.kishan.trackeasy.notifications.DailyNotificationWorker
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.ExactAlarmScheduler
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.notifications.NotificationStateTracker
import com.kishan.trackeasy.notifications.SafetyNotificationWorker
import com.kishan.trackeasy.workers.RecurringWorkerScheduler
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * TrackEasyApplication
 *
 * Global app initialization point. This is the ONLY place where background workers and alarms are
 * scheduled on fresh app start.
 *
 * Implements [Configuration.Provider] for proper WorkManager initialization. Since the manifest
 * disables the default WorkManagerInitializer, we must provide the configuration ourselves. This
 * guarantees workers run reliably in the background even without the app being open.
 *
 * After device reboot, BootReceiver handles re-scheduling.
 */
class TrackEasyApplication : Application(), Configuration.Provider {

    /**
     * WorkManager configuration with default log level.
     * This is called automatically by WorkManager when it needs to initialize.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()

        // 0️⃣ Initialize Google Mobile Ads SDK
        com.google.android.gms.ads.MobileAds.initialize(this) {}

        // 1️⃣ Initialize notification channels immediately
        NotificationDispatcher.initialize(this)
        
        // 1.5️⃣ Initialize global settings repository (avoids duplicate Firestore calls in UI)
        com.kishan.trackeasy.data.GlobalSettingsRepository.startListening()

        // 2️⃣ Schedule EXACT alarms (8PM reminder, midnight orchestrator, 3 motivational)
        ExactAlarmScheduler.scheduleAllDailyAlarms(this)

        // 3️⃣ Schedule periodic WorkManager workers as fallback/safety nets
        scheduleDailyNotificationWorker() // Goal & Budget checks (daily)
        DailyReminderOrchestratorWorker.schedule(this) // Orchestrator (daily)
        SafetyNotificationWorker.schedule(this) // Safety fallback (6h)

        // 3.5️⃣ Schedule recurring transactions daily fallback + immediate catch-up
        val currentUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        RecurringWorkerScheduler.schedule(this, currentUid)

        // Web widgets worker
        com.kishan.trackeasy.widget.WidgetScheduler.schedule(this)

        // 3.6️⃣ Lazy Loading: On every app launch, run an immediate catch-up worker
        //        to process any missed recurring transactions (phone was off, Doze, etc.)
        if (currentUid != null) {
            RecurringWorkerScheduler.scheduleCatchUp(this, currentUid)
            Log.d("TrackEasyApp", "Recurring catch-up worker triggered (uid=$currentUid)")
        } else {
            Log.w("TrackEasyApp", "No authenticated user — skipping recurring catch-up")
        }

        // 4️⃣ Track user activity & check orchestrator health
        MainScope().launch {
            NotificationStateTracker.markUserActive(this@TrackEasyApplication)

            // If orchestrator hasn't run recently, trigger one-time run immediately
            if (!NotificationStateTracker.hasOrchestratorRunRecently(this@TrackEasyApplication)) {
                Log.w("TrackEasyApp", "Orchestrator hasn't run recently — triggering safety run")
                val oneTimeTrigger =
                        OneTimeWorkRequestBuilder<DailyReminderOrchestratorWorker>()
                                .addTag("safety_trigger")
                                .build()
                WorkManager.getInstance(this@TrackEasyApplication).enqueue(oneTimeTrigger)
            }
        }

        // 5️⃣ Clean up old notification fire-once keys (older than 60 days)
        cleanupOldNotificationKeys()

        Log.d("TrackEasyApp", "Notification system fully initialized")
    }

    /**
     * Schedules the DailyNotificationWorker that triggers Goal and Budget checkers. Uses KEEP
     * policy so it won't restart if already running.
     */
    private fun scheduleDailyNotificationWorker() {
        val constraints =
                Constraints.Builder()
                        // Evaluates against Firestore cache if offline
                        .build()

        val request =
                PeriodicWorkRequestBuilder<DailyNotificationWorker>(
                                24,
                                java.util.concurrent.TimeUnit.HOURS
                        )
                        .setConstraints(constraints)
                        .addTag("daily_notification_checker")
                        .build()

        WorkManager.getInstance(this)
                .enqueueUniquePeriodicWork(
                        "daily_notification_worker",
                        ExistingPeriodicWorkPolicy.KEEP,
                        request
                )
    }

    /**
     * Cleans up SharedPreferences fire-once keys older than 60 days to prevent unbounded growth.
     */
    private fun cleanupOldNotificationKeys() {
        try {
            val prefs = com.kishan.trackeasy.utils.SecurityPrefs.getPrefs(this, "notification_state")
            val allKeys = prefs.all.keys.toList()
            val cutoff = System.currentTimeMillis() - (60L * 24 * 60 * 60 * 1000) // 60 days

            // Budget notification keys are date-stamped, clean old ones
            val budgetPrefs = com.kishan.trackeasy.utils.SecurityPrefs.getPrefs(this, "budget_notifications")
            val budgetEditor = budgetPrefs.edit()
            var budgetCleaned = 0
            budgetPrefs.all.keys.forEach { key ->
                // Keys contain month like "budgetId_2026-01"
                val monthMatch = Regex("\\d{4}-\\d{2}").find(key)
                if (monthMatch != null) {
                    try {
                        val keyMonth = java.time.YearMonth.parse(monthMatch.value)
                        val twoMonthsAgo = java.time.YearMonth.now().minusMonths(2)
                        if (keyMonth.isBefore(twoMonthsAgo)) {
                            budgetEditor.remove(key)
                            budgetCleaned++
                        }
                    } catch (_: Exception) {}
                }
            }
            if (budgetCleaned > 0) {
                budgetEditor.apply()
                Log.d("TrackEasyApp", "Cleaned $budgetCleaned old budget notification keys")
            }
        } catch (e: Exception) {
            Log.e("TrackEasyApp", "Error cleaning up notification keys", e)
        }
    }
}
