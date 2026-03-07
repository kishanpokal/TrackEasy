package com.kishan.trackeasy.notifications

import androidx.core.app.NotificationCompat

/**
 * NotificationType
 *
 * Central enum defining ALL notification types in the app. This prevents magic strings and keeps
 * notification logic consistent.
 *
 * Each type defines:
 * - keyPrefix → used for fire-once logic (SharedPreferences)
 * - channelId → notification channel
 * - defaultPriority → fallback priority
 *
 * ⚠️ Do NOT change keyPrefix values once released to Play Store.
 */
enum class NotificationType(
        val keyPrefix: String,
        val channelId: String,
        val defaultPriority: Int
) {

    /* ===================== GOAL ===================== */

    GOAL_COMPLETED(
            keyPrefix = "goal_completed",
            channelId = NotificationDispatcher.CHANNEL_GOAL,
            defaultPriority = NotificationCompat.PRIORITY_HIGH
    ),
    GOAL_DEADLINE(
            keyPrefix = "goal_deadline",
            channelId = NotificationDispatcher.CHANNEL_GOAL,
            defaultPriority = NotificationCompat.PRIORITY_HIGH
    ),
    GOAL_PROGRESS(
            keyPrefix = "goal_progress",
            channelId = NotificationDispatcher.CHANNEL_GOAL,
            defaultPriority = NotificationCompat.PRIORITY_DEFAULT
    ),
    GOAL_INACTIVITY(
            keyPrefix = "goal_inactive",
            channelId = NotificationDispatcher.CHANNEL_GOAL,
            defaultPriority = NotificationCompat.PRIORITY_DEFAULT
    ),

    /* ===================== BUDGET ===================== */

    BUDGET_NEAR_LIMIT(
            keyPrefix = "budget_near_limit",
            channelId = NotificationDispatcher.CHANNEL_BUDGET,
            defaultPriority = NotificationCompat.PRIORITY_DEFAULT
    ),
    BUDGET_LIMIT_REACHED(
            keyPrefix = "budget_limit_reached",
            channelId = NotificationDispatcher.CHANNEL_BUDGET,
            defaultPriority = NotificationCompat.PRIORITY_HIGH
    ),

    /** Fired once per month to remind user to set budgets. */
    MONTHLY_BUDGET_REMINDER(
            keyPrefix = "budget_monthly_reminder",
            channelId = NotificationDispatcher.CHANNEL_BUDGET,
            defaultPriority = NotificationCompat.PRIORITY_DEFAULT
    ),

    /* ===================== DAILY / SYSTEM ===================== */

    /**
     * Used for:
     * - Fixed 8PM expense reminder
     * - Smart random reminders
     */
    GENERAL(
            keyPrefix = "general",
            channelId = NotificationDispatcher.CHANNEL_GENERAL,
            defaultPriority = NotificationCompat.PRIORITY_DEFAULT
    );

    /**
     * Build a UNIQUE fire-once key.
     *
     * Examples: goal_completed_<goalId> goal_deadline_<goalId>_5
     * budget_near_limit_<budgetId>_2026-01 general_daily_expense_2026-02-12
     */
    fun buildKey(vararg parts: String): String = buildString {
        append(keyPrefix)
        parts.forEach {
            append("_")
            append(it)
        }
    }
}
