package com.kishan.trackeasy

import android.app.Application
import com.kishan.trackeasy.notifications.NotificationCenter
import com.kishan.trackeasy.workers.DailyResetWorker
import androidx.work.*
import java.util.concurrent.TimeUnit

class TrackEasyApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1. Initialize notification channels
        NotificationCenter.initialize(this)

        // 2. Kickstart the daily reset chain (only runs once per install/update)
        scheduleFirstDailyResetIfNeeded()
    }

    fun scheduleFirstDailyResetIfNeeded() {
        val workManager = WorkManager.getInstance(this)

        // If already scheduled → do nothing
        val existing = workManager.getWorkInfosForUniqueWork(DailyResetWorker.UNIQUE_WORK_NAME)
            .get()
            .takeIf { !it.isNullOrEmpty() }

        if (existing != null) return

        // Calculate delay until next 00:05 AM
        val now = System.currentTimeMillis()
        val nextRun = calculateNextRunTime(0, 5)
        val initialDelay = (nextRun - now).coerceAtLeast(0L)

        val firstResetRequest = OneTimeWorkRequestBuilder<DailyResetWorker>()
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            DailyResetWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,  // Don't duplicate
            firstResetRequest
        )
    }

    private fun calculateNextRunTime(hour: Int, minute: Int): Long {
        val zone = java.time.ZoneId.systemDefault()
        var next = java.time.ZonedDateTime.now(zone)
            .withHour(hour)
            .withMinute(minute)
            .withSecond(0)
            .withNano(0)

        if (!next.isAfter(java.time.ZonedDateTime.now(zone))) {
            next = next.plusDays(1)
        }
        return next.toInstant().toEpochMilli()
    }
}