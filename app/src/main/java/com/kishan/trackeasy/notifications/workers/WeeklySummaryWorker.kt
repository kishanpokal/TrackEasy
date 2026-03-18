package com.kishan.trackeasy.notifications.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.notifications.NotificationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WeeklySummaryWorker
 *
 * Fires every Sunday at 10 AM via ExactAlarmScheduler. Sends a notification encouraging
 * the user to review their weekly spending. This works in the background without
 * requiring the user to open the app.
 *
 * Uses fire-once guarantee via NotificationEngine to prevent duplicate notifications.
 */
class WeeklySummaryWorker(context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "WeeklySummaryWorker"

        // Rotating weekly summary messages for variety
        private val WEEKLY_MESSAGES = listOf(
            "📊 Your weekly spending report is ready!" to
                "See how you managed your finances this week. Open TrackEasy to review.",
            "📈 Week in Review" to
                "Your weekly financial snapshot is available. Check your spending patterns!",
            "🏆 Weekly Progress" to
                "Another week of tracking! See how your budgets and goals performed.",
            "💰 Weekly Finance Check" to
                "Your spending summary for the week is ready. Time to review and plan ahead!",
            "📋 7-Day Financial Recap" to
                "See where your money went this week and plan smarter for the next one."
        )
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Weekly summary notification triggered")

            val weekKey = java.time.LocalDate.now().toString()
            val (title, message) = WEEKLY_MESSAGES.random()

            NotificationEngine.weeklySummary(
                context = applicationContext,
                weekKey = weekKey,
                title = title,
                message = message
            )

            Log.d(TAG, "Weekly summary notification sent")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send weekly summary", e)
            Result.retry()
        }
    }
}
