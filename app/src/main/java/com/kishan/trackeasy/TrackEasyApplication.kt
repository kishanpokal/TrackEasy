package com.kishan.trackeasy

import android.app.Application
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.kishan.trackeasy.notifications.DailyNotificationWorker
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.NotificationCenter
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * TrackEasyApplication
 *
 * Global app initialization point.
 * This is the ONLY place where background workers are scheduled.
 */
class TrackEasyApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1️⃣ Initialize notification channels
        NotificationCenter.initialize(this)

        // 2️⃣ Schedule Goal/Budget daily orchestration (unchanged)
        DailyNotificationWorker.schedule(this)

        // 3️⃣ Schedule Daily Reminder Orchestrator (NEW SYSTEM)
        scheduleDailyReminderOrchestratorIfNeeded()
    }

    /**
     * Schedules the DailyReminderOrchestratorWorker at 00:05 AM.
     * Replaces old DailyResetWorker.
     */
    private fun scheduleDailyReminderOrchestratorIfNeeded() {
        val workManager = WorkManager.getInstance(this)

        val initialDelay = calculateInitialDelay(0, 5) // 00:05 AM

        val request = OneTimeWorkRequestBuilder<DailyReminderOrchestratorWorker>()
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            DailyReminderOrchestratorWorker::class.java.simpleName,
            ExistingWorkPolicy.KEEP, // Never duplicate
            request
        )
    }

    /**
     * Calculates delay until next target time.
     */
    private fun calculateInitialDelay(hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)

        var nextRun = now
            .withHour(hour)
            .withMinute(minute)
            .withSecond(0)
            .withNano(0)

        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }

        return nextRun.toInstant().toEpochMilli() -
                now.toInstant().toEpochMilli()
    }
}
