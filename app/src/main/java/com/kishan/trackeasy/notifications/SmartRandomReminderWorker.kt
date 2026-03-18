package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.LocalDateTime
import java.time.LocalTime

class SmartRandomReminderWorker(private val context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {

            if (!NotificationStateTracker.canSendDailyReminder(context)) {
                return Result.success()
            }

            // 🧠 3️⃣ Smart decision logic
            val reminderType = determineReminderType()

            if (reminderType == ReminderType.SKIP) {
                return Result.success()
            }

            val sent = sendSmartReminder(reminderType)

            if (sent) {
                NotificationStateTracker.markDailyReminderSent(context)
            }

            Result.success()
        } catch (e: Exception) {
            android.util.Log.e("SmartRandomReminderWorker", "Error in doWork", e)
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
    // SMART DECISION ENGINE
    // --------------------------------------------------

    private suspend fun determineReminderType(): ReminderType {
        val hasExpenseToday = NotificationStateTracker.wasExpenseLoggedToday(context)
        val inactiveDays = getUserInactivityDays()

        return when {
            !hasExpenseToday -> ReminderType.EXPENSE_REMINDER
            inactiveDays >= 3 -> ReminderType.INACTIVITY_REMINDER
            else -> ReminderType.MOTIVATIONAL
        }
    }

    // --------------------------------------------------
    // MESSAGE SENDER
    // --------------------------------------------------

    private suspend fun sendSmartReminder(type: ReminderType): Boolean {
        return try {

            val (title, message) =
                    when (type) {
                        ReminderType.EXPENSE_REMINDER -> {
                            "💸 Track Today’s Spending" to getRandomExpenseMessage()
                        }
                        ReminderType.INACTIVITY_REMINDER -> {
                            "👀 We've Missed You" to
                                    "It's been a few days since you tracked expenses. Stay consistent!"
                        }
                        ReminderType.MOTIVATIONAL -> {
                            "📊 Stay in Control" to getRandomMotivationalMessage()
                        }
                        ReminderType.SKIP -> return false
                    }

            val uniqueKey = java.time.LocalDateTime.now().toString()

            NotificationEngine.smartRandomReminder(
                    context = context,
                    uniqueKey = uniqueKey,
                    title = title,
                    message = message
            )

            true
        } catch (e: Exception) {
            android.util.Log.e("SmartRandomReminderWorker", "Error sending smart reminder", e)
            false
        }
    }

    // --------------------------------------------------
    // MESSAGE VARIATION
    // --------------------------------------------------

    private fun getRandomExpenseMessage(): String {
        val messages =
                listOf(
                        "Did you log today’s expenses yet?",
                        "Quick reminder to track what you spent today.",
                        "Don’t forget to add today’s expenses before the day ends.",
                        "Keeping track daily helps you save more.",
                        "Track today's spending and stay in control.",
                        "Small tracking habits build strong financial discipline.",
                        "A minute of tracking saves hours of financial stress.",
                        "Consistency is key to a healthy budget!"
                )
        return messages.random()
    }

    private fun getRandomMotivationalMessage(): String {
        val messages =
                listOf(
                        "Small tracking habits build strong financial discipline.",
                        "Every expense tracked brings clarity.",
                        "Your future self will thank you for staying consistent.",
                        "Financial awareness starts with daily tracking.",
                        "Small savings today build big wealth tomorrow.",
                        "You're doing great managing your budget!",
                        "Financial awareness is the first step to wealth.",
                        "Master your money, master your life.",
                        "Your budget is a roadmap to your dreams."
                )
        return messages.random()
    }

    private suspend fun getUserInactivityDays(): Int {
        return NotificationStateTracker.getUserInactivityDays(context)
    }

    // --------------------------------------------------
    // INTERNAL ENUM
    // --------------------------------------------------

    private enum class ReminderType {
        EXPENSE_REMINDER,
        INACTIVITY_REMINDER,
        MOTIVATIONAL,
        SKIP
    }
}
