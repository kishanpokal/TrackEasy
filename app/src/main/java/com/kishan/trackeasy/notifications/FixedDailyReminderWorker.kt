package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class FixedDailyReminderWorker(private val context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {

            if (!NotificationStateTracker.canSendDailyReminder(context)) {
                return Result.success()
            }

            // 🧠 3️⃣ Optional smart skip:
            // If user already added expense today → don't remind.
            if (NotificationStateTracker.wasExpenseLoggedToday(context)) {
                return Result.success()
            }

            // 🚀 4️⃣ Send notification
            val sent = sendFixedReminderNotification()

            if (sent) {
                NotificationStateTracker.markDailyReminderSent(context)
            }

            Result.success()
        } catch (e: Exception) {
            android.util.Log.e("FixedDailyReminderWorker", "Error in doWork", e)
            Result.retry()
        }
    }

    // --------------------------------------------------
    // NOTIFICATION SENDING
    // --------------------------------------------------

    private suspend fun sendFixedReminderNotification(): Boolean {
        return try {

            // 🔔 IMPORTANT:
            // Replace this with your NotificationEngine call.
            //
            // Example:
            //
            // NotificationEngine.sendDailyExpenseReminder(context)
            //
            // Make sure NotificationEngine does NOT increment global counter.
            // Only this worker should do it after success.

            val todayKey = java.time.LocalDate.now().toString()
            NotificationEngine.dailyExpenseReminder(context = context, dateKey = todayKey)

            true
        } catch (e: Exception) {
            android.util.Log.e("FixedDailyReminderWorker", "Error sending notification", e)
            false
        }
    }
}
