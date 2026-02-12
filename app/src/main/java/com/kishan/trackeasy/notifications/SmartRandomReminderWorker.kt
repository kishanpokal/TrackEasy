package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

class SmartRandomReminderWorker(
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

            // 🔕 2️⃣ Quiet hours check (11PM–6AM)
            if (isWithinQuietHours()) {
                return Result.success()
            }

            // 🧠 3️⃣ Smart decision logic
            val reminderType = determineReminderType()

            if (reminderType == ReminderType.SKIP) {
                return Result.success()
            }

            // 🚀 4️⃣ Send notification
            val sent = sendSmartReminder(reminderType)

            // ✅ 5️⃣ Increment only if actually sent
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
    // SMART DECISION ENGINE
    // --------------------------------------------------

    private suspend fun determineReminderType(): ReminderType {

        val hasExpenseToday = hasUserLoggedExpenseToday()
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

            val (title, message) = when (type) {

                ReminderType.EXPENSE_REMINDER -> {
                    "💸 Track Today’s Spending" to
                            getRandomExpenseMessage()
                }

                ReminderType.INACTIVITY_REMINDER -> {
                    "👀 We've Missed You" to
                            "It's been a few days since you tracked expenses. Stay consistent!"
                }

                ReminderType.MOTIVATIONAL -> {
                    "📊 Stay in Control" to
                            getRandomMotivationalMessage()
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
            e.printStackTrace()
            false
        }
    }

    // --------------------------------------------------
    // MESSAGE VARIATION
    // --------------------------------------------------

    private fun getRandomExpenseMessage(): String {
        val messages = listOf(
            "Did you log today’s expenses yet?",
            "Quick reminder to track what you spent today.",
            "Don’t forget to add today’s expenses before the day ends.",
            "Keeping track daily helps you save more."
        )
        return messages.random()
    }

    private fun getRandomMotivationalMessage(): String {
        val messages = listOf(
            "Small tracking habits build strong financial discipline.",
            "Every expense tracked brings clarity.",
            "Your future self will thank you for staying consistent.",
            "Financial awareness starts with daily tracking."
        )
        return messages.random()
    }

    // --------------------------------------------------
    // FIRESTORE / DATA LOGIC (STRUCTURED FOR PRODUCTION)
    // --------------------------------------------------

    /**
     * Replace this with real Firestore logic:
     * - Query today’s expenses from your collection
     * - Return true if count > 0
     */
    private suspend fun hasUserLoggedExpenseToday(): Boolean {
        // TODO: Implement real Firestore query
        // Example structure:
        // val today = LocalDate.now().toString()
        // query expenses where date == today
        // return result.isNotEmpty()

        return false
    }

    /**
     * Replace with real inactivity calculation.
     * Example:
     * - Get latest expense date
     * - Compare with today
     */
    private suspend fun getUserInactivityDays(): Int {
        // TODO: Implement using Firestore
        // Example:
        // val lastExpenseDate = fetchLastExpenseDate()
        // return DAYS.between(lastExpenseDate, today)

        return 0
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
