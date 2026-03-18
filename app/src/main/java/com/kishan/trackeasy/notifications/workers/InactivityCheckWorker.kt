package com.kishan.trackeasy.notifications.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.notifications.NotificationStateTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * InactivityCheckWorker
 *
 * Fires daily at 11 AM via ExactAlarmScheduler. Checks if the user hasn't opened the app
 * in 2+ days and sends a re-engagement notification to bring them back.
 *
 * This is a key professional-grade feature — apps like Google Pay, CRED, and Mint all use
 * re-engagement notifications to win back inactive users.
 *
 * Uses existing NotificationStateTracker to check inactivity without any network calls.
 */
class InactivityCheckWorker(context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "InactivityCheckWorker"

        // Messages for different inactivity durations
        private val MESSAGES_2_DAYS = listOf(
            "💰 Your expenses are waiting!" to
                "You haven't logged expenses in 2 days. Quick, add them before you forget!",
            "📝 Don't miss a day!" to
                "Tracking expenses daily builds great financial habits. Catch up now!",
            "👋 We noticed you've been away" to
                "Your budget and goals need attention. Take a minute to log your spending."
        )

        private val MESSAGES_5_DAYS = listOf(
            "🔔 It's been a while!" to
                "You haven't used TrackEasy in ${5} days. Your finances need you!",
            "💡 Quick reminder" to
                "People who track daily save 20% more. Come back and keep your streak going!",
            "📊 Your financial picture is incomplete" to
                "Several days of expenses are untracked. A quick catch-up takes just 2 minutes."
        )

        private val MESSAGES_7_PLUS_DAYS = listOf(
            "😟 We miss you!" to
                "It's been over a week since you last tracked. Don't let your hard work go to waste!",
            "🎯 Your goals are waiting" to
                "Your savings goals and budgets need you. Let's get back on track!",
            "💪 Financial fitness check" to
                "Just like exercise, consistency matters. Reopen TrackEasy and log your recent spending."
        )
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Inactivity check triggered")

            val inactivityDays = NotificationStateTracker.getUserInactivityDays(applicationContext)
            Log.d(TAG, "User inactivity: $inactivityDays days")

            // Only send if user has been inactive for 2+ days
            if (inactivityDays < 2) {
                Log.d(TAG, "User active recently, skipping")
                return@withContext Result.success()
            }

            // Check if we should send (cooldown check)
            if (!NotificationStateTracker.shouldSendWelcomeBack(applicationContext)) {
                Log.d(TAG, "Welcome back cooldown active, skipping")
                return@withContext Result.success()
            }

            // Pick message based on inactivity duration
            val (title, message) = when {
                inactivityDays >= 7 -> MESSAGES_7_PLUS_DAYS.random()
                inactivityDays >= 5 -> MESSAGES_5_DAYS.random()
                else -> MESSAGES_2_DAYS.random()
            }

            NotificationDispatcher.dispatch(
                context = applicationContext,
                notification = AppNotification.DailyReminder(
                    title = title,
                    message = message
                )
            )

            // Mark that we sent a reminder (for cooldown)
            NotificationStateTracker.markDailyReminderSent(applicationContext)

            Log.d(TAG, "Inactivity notification sent (inactive ${inactivityDays}d)")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Inactivity check failed", e)
            Result.retry()
        }
    }
}
