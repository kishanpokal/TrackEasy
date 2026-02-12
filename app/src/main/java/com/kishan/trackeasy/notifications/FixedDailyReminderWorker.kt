package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.LocalTime

class FixedDailyReminderWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {

            val globalManager = GlobalDailyReminderManager(context)

            // 🔒 1️⃣ Global daily cap check
            if (!globalManager.canSendToday()) {
                return Result.success()
            }

            // 🔕 2️⃣ Quiet hours enforcement (11PM–6AM)
            if (isWithinQuietHours()) {
                return Result.success()
            }

            // 🧠 3️⃣ Optional smart skip:
            // If user already added expense today → don't remind.
            if (hasUserLoggedExpenseToday()) {
                return Result.success()
            }

            // 🚀 4️⃣ Send notification
            val sent = sendFixedReminderNotification()

            // ✅ 5️⃣ Increment global counter only if sent
            if (sent) {
                globalManager.markSent()
            }

            Result.success()

        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    // --------------------------------------------------
    // QUIET HOURS
    // --------------------------------------------------

    private fun isWithinQuietHours(): Boolean {
        val hour = LocalTime.now().hour
        return hour >= 23 || hour < 6
    }

    // --------------------------------------------------
    // SMART EXPENSE CHECK (You can wire this properly)
    // --------------------------------------------------

    private suspend fun hasUserLoggedExpenseToday(): Boolean {
        // 🔥 TODO:
        // Replace this with your real Firestore / local cache check.
        // Example logic:
        //
        // - Query today's expenses
        // - If at least 1 expense exists → return true
        //
        // For now returning false (always remind).
        return false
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
            NotificationEngine.dailyExpenseReminder(
                context = context,
                dateKey = todayKey
            )


            true

        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
