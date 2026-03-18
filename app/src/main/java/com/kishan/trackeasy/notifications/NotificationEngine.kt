package com.kishan.trackeasy.notifications

import android.content.Context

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

    fun goalCompleted(context: Context, goalId: String, goalName: String) {
        fireOnce(context, NotificationType.GOAL_COMPLETED.buildKey(goalId)) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.GoalAlert(
                                    title = "Goal Completed 🎉",
                                    message = "You’ve completed \"$goalName\". Great work!",
                                    goalId = goalId
                            )
            )
        }
    }

    fun goalDeadlineReminder(context: Context, goalId: String, goalName: String, daysLeft: Int) {
        fireOnce(context, NotificationType.GOAL_DEADLINE.buildKey(goalId, daysLeft.toString())) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.GoalAlert(
                                    title =
                                            if (daysLeft == 0) "Goal Deadline Today"
                                            else "Goal Deadline Approaching",
                                    message =
                                            if (daysLeft == 0)
                                                    "Today is the deadline for \"$goalName\"."
                                            else "$daysLeft days left to reach \"$goalName\".",
                                    goalId = goalId
                            )
            )
        }
    }

    fun goalProgress(context: Context, goalId: String, goalName: String, percent: Int) {
        fireOnce(context, NotificationType.GOAL_PROGRESS.buildKey(goalId, percent.toString())) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.GoalAlert(
                                    title = "Goal Progress",
                                    message = "$percent% completed for \"$goalName\". Keep going!",
                                    goalId = goalId
                            )
            )
        }
    }

    fun goalInactivity(context: Context, goalId: String, goalName: String, inactiveDays: Int) {
        fireOnce(context, NotificationType.GOAL_INACTIVITY.buildKey(goalId)) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.GoalAlert(
                                    title = "Goal Inactive",
                                    message =
                                            "No contribution to \"$goalName\" for $inactiveDays days.",
                                    goalId = goalId
                            )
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
        fireOnce(context, NotificationType.BUDGET_NEAR_LIMIT.buildKey(budgetId, monthKey)) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.BudgetAlert(
                                    title = "Budget Alert",
                                    message = "\"$budgetName\" has reached $percent% of its limit."
                            )
            )
        }
    }

    fun budgetLimitReached(
            context: Context,
            budgetId: String,
            budgetName: String,
            monthKey: String
    ) {
        fireOnce(context, NotificationType.BUDGET_LIMIT_REACHED.buildKey(budgetId, monthKey)) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.BudgetAlert(
                                    title = "Budget Limit Reached 🚨",
                                    message = "\"$budgetName\" has exceeded its budget limit."
                            )
            )
        }
    }

    /* ==========================================================
    DAILY REMINDERS (NEW SYSTEM)
    ========================================================== */

    /** Fixed 8PM daily expense reminder. Fire-once per calendar day. */
    fun dailyExpenseReminder(context: Context, dateKey: String) {
        fireOnce(context, NotificationType.GENERAL.buildKey("daily_expense_$dateKey")) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.DailyReminder(
                                    title = "📌 Daily Expense Reminder",
                                    message = "Did you add today’s expense?"
                            )
            )
        }
    }

    /** Smart random reminder. Fire-once per specific generated time slot. */
    fun smartRandomReminder(context: Context, uniqueKey: String, title: String, message: String) {
        fireOnce(context, NotificationType.GENERAL.buildKey("smart_random_$uniqueKey")) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification = AppNotification.DailyReminder(title = title, message = message)
            )
        }
    }

    fun monthlyBudgetReminder(context: Context, monthKey: String) {
        fireOnce(context, NotificationType.MONTHLY_BUDGET_REMINDER.buildKey(monthKey)) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.BudgetAlert(
                                    title = "New Month, New Budget",
                                    message = "Review and set your budgets for this month."
                            )
            )
        }
    }

    /* ==========================================================
    WEEKLY SUMMARY
    ========================================================== */

    /** Weekly spending summary. Fire-once per week key (date string). */
    fun weeklySummary(context: Context, weekKey: String, title: String, message: String) {
        fireOnce(context, NotificationType.GENERAL.buildKey("weekly_summary_$weekKey")) {
            NotificationDispatcher.dispatch(
                    context = context,
                    notification =
                            AppNotification.WeeklySummary(
                                    title = title,
                                    message = message
                            )
            )
        }
    }

    /* ==========================================================
    INTERNAL FIRE-ONCE GUARANTEE
    ========================================================== */

    private fun fireOnce(context: Context, key: String, action: () -> Unit) {
        val prefs = com.kishan.trackeasy.utils.SecurityPrefs.getPrefs(context, PREFS_NAME)
        if (prefs.getBoolean(key, false)) return
        action()
        prefs.edit().putBoolean(key, true).apply()
    }
}
