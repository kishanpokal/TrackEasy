package com.kishan.trackeasy.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.kishan.trackeasy.notifications.DailyNotificationWorker
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.ExactAlarmScheduler
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.notifications.SafetyNotificationWorker
import com.kishan.trackeasy.workers.RecurringWorkerScheduler

/**
 * BootReceiver
 *
 * Re-schedules ALL notification workers, exact alarms, AND recurring transaction
 * workers after:
 * - Device reboot
 * - App update
 * - Quick boot (some OEMs)
 *
 * This is critical because:
 *   - AlarmManager alarms are lost on reboot.
 *   - WorkManager OneTimeWorkRequests with setInitialDelay are also lost on reboot.
 *   - The user may have missed recurring transactions while the phone was off.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "RecurringBoot"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        if (action in
                        listOf(
                                Intent.ACTION_BOOT_COMPLETED,
                                Intent.ACTION_MY_PACKAGE_REPLACED,
                                "android.intent.action.QUICKBOOT_POWERON"
                        )
        ) {
            Log.d(TAG, "┌─── BootReceiver triggered ───")
            Log.d(TAG, "│ Action: $action")

            // 1️⃣ Re-initialize notification channels
            NotificationDispatcher.initialize(context)
            Log.d(TAG, "│ ✓ Notification channels initialized")

            // 2️⃣ Re-schedule exact alarms (lost on reboot)
            ExactAlarmScheduler.scheduleAllDailyAlarms(context)
            Log.d(TAG, "│ ✓ Exact alarms re-scheduled")

            // 3️⃣ Re-schedule all periodic WorkManager workers
            DailyReminderOrchestratorWorker.schedule(context)
            SafetyNotificationWorker.schedule(context)
            DailyNotificationWorker.schedule(context)
            Log.d(TAG, "│ ✓ Notification workers re-scheduled")

            // 4️⃣ Re-schedule recurring transaction daily fallback worker
            val uid = FirebaseAuth.getInstance().currentUser?.uid
            RecurringWorkerScheduler.schedule(context, uid)
            Log.d(TAG, "│ ✓ Recurring daily fallback worker re-scheduled")

            // 5️⃣ Trigger an immediate catch-up for any missed recurring transactions
            //    The device may have been off for days — this processes all overdue occurrences.
            RecurringWorkerScheduler.scheduleCatchUp(context, uid)
            Log.d(TAG, "│ ✓ Recurring catch-up worker enqueued")

            Log.d(TAG, "└─── BootReceiver complete ───")
        }
    }
}
