package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.core.app.NotificationCompat

/**
 * NotificationEngine
 *
 * Central authority that fires ALL notifications.
 *
 * RULES:
 * - UI, Workers, Checkers MUST NOT call NotificationCenter directly
 * - Fire-once guarantee per logical event
 * - Navigation handled centrally
 *
 * THIS FILE IS STABLE.
 */
object NotificationEngine {

    private const val PREFS_NAME = "notification_state"

    /* ==========================================================
       GOAL NOTIFICATIONS
       ========================================================== */

    fun goalCompleted(
        context: Context,
        goalId: String,
        goalName: String
    ) {
        fireOnce(
            context,
            NotificationType.GOAL_COMPLETED.buildKey(goalId)
        ) {
            NotificationCenter.show(
                context = context,
                title = "Goal Completed 🎉",
                message = "You’ve completed \"$goalName\". Great work!",
                channelId = NotificationType.GOAL_COMPLETED.channelId,
                priority = NotificationCompat.PRIORITY_HIGH,
                destination = "goals",
                goalId = goalId
            )
        }
    }

    fun goalDeadlineReminder(
        context: Context,
        goalId: String,
        goalName: String,
        daysLeft: Int
    ) {
        fireOnce(
            context,
            NotificationType.GOAL_DEADLINE.buildKey(goalId, daysLeft.toString())
        ) {
            NotificationCenter.show(
                context = context,
                title = if (daysLeft == 0)
                    "Goal Deadline Today"
                else
                    "Goal Deadline Approaching",
                message = if (daysLeft == 0)
                    "Today is the deadline for \"$goalName\"."
                else
                    "$daysLeft days left to reach \"$goalName\".",
                channelId = NotificationType.GOAL_DEADLINE.channelId,
                destination = "goals",
                goalId = goalId
            )
        }
    }

    fun goalProgress(
        context: Context,
        goalId: String,
        goalName: String,
        percent: Int
    ) {
        fireOnce(
            context,
            NotificationType.GOAL_PROGRESS.buildKey(goalId, percent.toString())
        ) {
            NotificationCenter.show(
                context = context,
                title = "Goal Progress",
                message = "$percent% completed for \"$goalName\". Keep going!",
                channelId = NotificationType.GOAL_PROGRESS.channelId,
                destination = "goals",
                goalId = goalId
            )
        }
    }

    fun goalInactivity(
        context: Context,
        goalId: String,
        goalName: String,
        inactiveDays: Int
    ) {
        fireOnce(
            context,
            NotificationType.GOAL_INACTIVITY.buildKey(goalId)
        ) {
            NotificationCenter.show(
                context = context,
                title = "Goal Inactive",
                message = "No contribution to \"$goalName\" for $inactiveDays days.",
                channelId = NotificationType.GOAL_INACTIVITY.channelId,
                destination = "goals",
                goalId = goalId
            )
        }
    }

    /* ==========================================================
       BUDGET NOTIFICATIONS
       ========================================================== */

    fun budgetNearLimit(
        context: Context,
        budgetId: String,
        budgetName: String,
        percent: Int,
        monthKey: String
    ) {
        fireOnce(
            context,
            NotificationType.BUDGET_NEAR_LIMIT.buildKey(budgetId, monthKey)
        ) {
            NotificationCenter.show(
                context = context,
                title = "Budget Alert",
                message = "\"$budgetName\" has reached $percent% of its limit.",
                channelId = NotificationType.BUDGET_NEAR_LIMIT.channelId,
                destination = "budget"
            )
        }
    }

    fun budgetLimitReached(
        context: Context,
        budgetId: String,
        budgetName: String,
        monthKey: String
    ) {
        fireOnce(
            context,
            NotificationType.BUDGET_LIMIT_REACHED.buildKey(budgetId, monthKey)
        ) {
            NotificationCenter.show(
                context = context,
                title = "Budget Limit Reached 🚨",
                message = "\"$budgetName\" has exceeded its budget limit.",
                channelId = NotificationType.BUDGET_LIMIT_REACHED.channelId,
                priority = NotificationCompat.PRIORITY_HIGH,
                destination = "budget"
            )
        }
    }

    /* ==========================================================
   DAILY REMINDERS (NEW SYSTEM)
   ========================================================== */

    /**
     * Fixed 8PM daily expense reminder.
     * Fire-once per calendar day.
     */
    fun dailyExpenseReminder(
        context: Context,
        dateKey: String
    ) {
        fireOnce(
            context,
            NotificationType.GENERAL.buildKey("daily_expense_$dateKey")
        ) {
            NotificationCenter.show(
                context = context,
                title = "📌 Daily Expense Reminder",
                message = "Did you add today’s expense?",
                channelId = NotificationType.GENERAL.channelId,
                destination = "home"
            )
        }
    }

    /**
     * Smart random reminder.
     * Fire-once per specific generated time slot.
     */
    fun smartRandomReminder(
        context: Context,
        uniqueKey: String,
        title: String,
        message: String
    ) {
        fireOnce(
            context,
            NotificationType.GENERAL.buildKey("smart_random_$uniqueKey")
        ) {
            NotificationCenter.show(
                context = context,
                title = title,
                message = message,
                channelId = NotificationType.GENERAL.channelId,
                destination = "home"
            )
        }
    }


    fun monthlyBudgetReminder(
        context: Context,
        monthKey: String
    ) {
        fireOnce(
            context,
            NotificationType.MONTHLY_BUDGET_REMINDER.buildKey(monthKey)
        ) {
            NotificationCenter.show(
                context = context,
                title = "New Month, New Budget",
                message = "Review and set your budgets for this month.",
                channelId = NotificationType.MONTHLY_BUDGET_REMINDER.channelId,
                destination = "budget"
            )
        }
    }

    /* ==========================================================
       INTERNAL FIRE-ONCE GUARANTEE
       ========================================================== */

    private fun fireOnce(
        context: Context,
        key: String,
        action: () -> Unit
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(key, false)) return
        action()
        prefs.edit().putBoolean(key, true).apply()
    }
}
