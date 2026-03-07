package com.kishan.trackeasy.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kishan.trackeasy.notifications.DailyNotificationWorker
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.ExactAlarmScheduler
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.notifications.SafetyNotificationWorker

/**
 * BootReceiver
 *
 * Re-schedules ALL notification workers and exact alarms after:
 * - Device reboot
 * - App update
 * - Quick boot (some OEMs)
 *
 * This is critical because AlarmManager alarms are lost on reboot.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        if (action in
                        listOf(
                                Intent.ACTION_BOOT_COMPLETED,
                                Intent.ACTION_MY_PACKAGE_REPLACED,
                                "android.intent.action.QUICKBOOT_POWERON"
                        )
        ) {
            Log.d("BootReceiver", "Reboot/update detected — re-scheduling all notification systems")

            // 1️⃣ Re-initialize notification channels
            NotificationDispatcher.initialize(context)

            // 2️⃣ Re-schedule exact alarms (lost on reboot)
            ExactAlarmScheduler.scheduleAllDailyAlarms(context)

            // 3️⃣ Re-schedule all periodic WorkManager workers
            DailyReminderOrchestratorWorker.schedule(context)
            SafetyNotificationWorker.schedule(context)
            DailyNotificationWorker.schedule(context)

            Log.d("BootReceiver", "All notification systems re-scheduled successfully")
        }
    }
}
