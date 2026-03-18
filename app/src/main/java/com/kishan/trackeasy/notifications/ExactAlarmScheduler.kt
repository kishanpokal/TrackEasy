package com.kishan.trackeasy.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.kishan.trackeasy.receivers.AlarmReceiver
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * ExactAlarmScheduler
 *
 * Uses AlarmManager.setExactAndAllowWhileIdle() for time-critical notifications. This guarantees
 * precise timing even under Doze mode — the same approach used by top-tier apps (Google Pay, CRED,
 * PhonePe, etc.).
 *
 * Alarm Types:
 * - DAILY_8PM_REMINDER → "Did you add today's expense?" at exactly 8:00 PM
 * - MIDNIGHT_ORCHESTRATOR → Resets daily counters and schedules all reminders at 9:00 AM
 * - MOTIVATIONAL_SLOT_1 → Morning motivational notification (9:00 AM)
 * - MOTIVATIONAL_SLOT_2 → Afternoon motivational notification (1:00 PM)
 * - MOTIVATIONAL_SLOT_3 → Evening motivational notification (6:00 PM)
 * - MONTHLY_OCR_RESET → Resets free OCR scans to 0 limits at 9:00 AM on the 1st of month
 * - WEEKLY_SUMMARY → Weekly spending summary every Sunday at 10:00 AM
 * - INACTIVITY_CHECK → Daily inactivity re-engagement check at 11:00 AM
 */
object ExactAlarmScheduler {

    private const val TAG = "ExactAlarmScheduler"

    // Request codes for different alarm types
    const val RC_DAILY_8PM = 8001
    const val RC_MIDNIGHT_ORCHESTRATOR = 8002
    const val RC_MOTIVATIONAL_1 = 8003
    const val RC_MOTIVATIONAL_2 = 8004
    const val RC_MOTIVATIONAL_3 = 8005
    const val RC_MONTHLY_OCR_RESET = 8006
    const val RC_WEEKLY_SUMMARY = 8007
    const val RC_INACTIVITY_CHECK = 8008

    // Action strings for AlarmReceiver
    const val ACTION_DAILY_8PM = "com.kishan.trackeasy.ALARM_DAILY_8PM"
    const val ACTION_MIDNIGHT_ORCHESTRATOR = "com.kishan.trackeasy.ALARM_MIDNIGHT_ORCHESTRATOR"
    const val ACTION_MOTIVATIONAL_1 = "com.kishan.trackeasy.ALARM_MOTIVATIONAL_1"
    const val ACTION_MOTIVATIONAL_2 = "com.kishan.trackeasy.ALARM_MOTIVATIONAL_2"
    const val ACTION_MOTIVATIONAL_3 = "com.kishan.trackeasy.ALARM_MOTIVATIONAL_3"
    const val ACTION_MONTHLY_OCR_RESET = "com.kishan.trackeasy.ALARM_MONTHLY_OCR_RESET"
    const val ACTION_WEEKLY_SUMMARY = "com.kishan.trackeasy.ALARM_WEEKLY_SUMMARY"
    const val ACTION_INACTIVITY_CHECK = "com.kishan.trackeasy.ALARM_INACTIVITY_CHECK"

    /**
     * Schedules ALL daily alarms. Safe to call multiple times — existing alarms are replaced via
     * the same request code.
     */
    fun scheduleAllDailyAlarms(context: Context) {
        Log.d(TAG, "Scheduling all daily alarms...")
        scheduleDailyExpenseReminder(context)
        scheduleMidnightOrchestrator(context)
        scheduleMotivationalAlarms(context)
        scheduleMonthlyOcrReset(context)
        scheduleWeeklySummary(context)
        scheduleInactivityCheck(context)
    }

    /** Schedules the fixed 8:00 PM "Add today's expense" reminder. */
    fun scheduleDailyExpenseReminder(context: Context) {
        val triggerMillis = getNextTriggerMillis(hour = 20, minute = 0)
        scheduleExactAlarm(context, triggerMillis, RC_DAILY_8PM, ACTION_DAILY_8PM)
        Log.d(TAG, "8PM reminder scheduled for: ${millisToReadable(triggerMillis)}")
    }

    /**
     * Schedules the orchestrator at 9:00 AM. This resets daily counters and re-schedules
     * all reminders for the new day.
     */
    fun scheduleMidnightOrchestrator(context: Context) {
        val triggerMillis = getNextTriggerMillis(hour = 9, minute = 0)
        scheduleExactAlarm(
                context,
                triggerMillis,
                RC_MIDNIGHT_ORCHESTRATOR,
                ACTION_MIDNIGHT_ORCHESTRATOR
        )
        Log.d(TAG, "9AM orchestrator scheduled for: ${millisToReadable(triggerMillis)}")
    }

    /**
     * Schedules 3 motivational notifications at fixed times:
     * - 9:00 AM (Morning boost)
     * - 1:00 PM (Afternoon check-in)
     * - 6:00 PM (Evening encouragement)
     */
    fun scheduleMotivationalAlarms(context: Context) {
        val slot1 = getNextTriggerMillis(hour = 9, minute = 0)
        val slot2 = getNextTriggerMillis(hour = 13, minute = 0)
        val slot3 = getNextTriggerMillis(hour = 18, minute = 0)

        scheduleExactAlarm(context, slot1, RC_MOTIVATIONAL_1, ACTION_MOTIVATIONAL_1)
        scheduleExactAlarm(context, slot2, RC_MOTIVATIONAL_2, ACTION_MOTIVATIONAL_2)
        scheduleExactAlarm(context, slot3, RC_MOTIVATIONAL_3, ACTION_MOTIVATIONAL_3)

        Log.d(TAG, "Motivational alarms scheduled: 9AM, 1PM, 6PM")
    }

    /** Schedules the monthly OCR reset alarm for the 1st of every month at 9 AM. */
    fun scheduleMonthlyOcrReset(context: Context) {
        val triggerMillis = getNextMonthlyTriggerMillis(day = 1, hour = 9, minute = 0)
        scheduleExactAlarm(context, triggerMillis, RC_MONTHLY_OCR_RESET, ACTION_MONTHLY_OCR_RESET)
        Log.d(TAG, "Monthly OCR reset scheduled for: ${millisToReadable(triggerMillis)}")
    }

    /** Schedules the weekly summary notification for every Sunday at 10:00 AM. */
    fun scheduleWeeklySummary(context: Context) {
        val triggerMillis = getNextWeeklyTriggerMillis(dayOfWeek = DayOfWeek.SUNDAY, hour = 10, minute = 0)
        scheduleExactAlarm(context, triggerMillis, RC_WEEKLY_SUMMARY, ACTION_WEEKLY_SUMMARY)
        Log.d(TAG, "Weekly summary scheduled for: ${millisToReadable(triggerMillis)}")
    }

    /** Schedules the daily inactivity check at 11:00 AM. */
    fun scheduleInactivityCheck(context: Context) {
        val triggerMillis = getNextTriggerMillis(hour = 11, minute = 0)
        scheduleExactAlarm(context, triggerMillis, RC_INACTIVITY_CHECK, ACTION_INACTIVITY_CHECK)
        Log.d(TAG, "Inactivity check scheduled for: ${millisToReadable(triggerMillis)}")
    }

    /** Cancels all scheduled alarms. Call on logout or when notifications are disabled. */
    fun cancelAllAlarms(context: Context) {
        val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(
                        RC_DAILY_8PM,
                        RC_MIDNIGHT_ORCHESTRATOR,
                        RC_MOTIVATIONAL_1,
                        RC_MOTIVATIONAL_2,
                        RC_MOTIVATIONAL_3,
                        RC_MONTHLY_OCR_RESET,
                        RC_WEEKLY_SUMMARY,
                        RC_INACTIVITY_CHECK
                )
                .forEach { requestCode ->
                    val pi = createPendingIntent(context, requestCode, "cancel")
                    alarmManager.cancel(pi)
                }
        Log.d(TAG, "All alarms cancelled.")
    }

    // ─────────────────────────── Internal ───────────────────────────

    private fun scheduleExactAlarm(
            context: Context,
            triggerMillis: Long,
            requestCode: Int,
            action: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (alarmManager == null) {
            Log.e(TAG, "AlarmManager not available")
            return
        }

        val pendingIntent = createPendingIntent(context, requestCode, action)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            !alarmManager.canScheduleExactAlarms()
            ) {
                // Fallback: use inexact alarm if exact alarm permission not granted
                Log.w(
                        TAG,
                        "Exact alarm permission not granted, using inexact alarm for RC=$requestCode"
                )
                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pendingIntent
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException scheduling exact alarm, using inexact", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    private fun createPendingIntent(
            context: Context,
            requestCode: Int,
            action: String
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply { this.action = action }
        val flags =
                PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                                PendingIntent.FLAG_IMMUTABLE
                        else 0

        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    /**
     * Calculates the next trigger time in millis for a given hour:minute. If the time has already
     * passed today, it schedules for tomorrow.
     */
    private fun getNextTriggerMillis(hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var target = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)

        if (now.isAfter(target)) {
            target = target.plusDays(1)
        }

        return target.toInstant().toEpochMilli()
    }

    /**
     * Calculates the next trigger time in millis for a specific day of the month and hour:minute.
     * If the time has already passed this month, it schedules for next month.
     */
    private fun getNextMonthlyTriggerMillis(day: Int, hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var target =
                now.withDayOfMonth(day).withHour(hour).withMinute(minute).withSecond(0).withNano(0)

        if (now.isAfter(target)) {
            target = target.plusMonths(1)
        }

        return target.toInstant().toEpochMilli()
    }

    /**
     * Calculates the next trigger time for a specific day of the week at a given hour:minute.
     * If the time has already passed this week, it schedules for next week.
     */
    private fun getNextWeeklyTriggerMillis(dayOfWeek: DayOfWeek, hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var target = now.with(TemporalAdjusters.nextOrSame(dayOfWeek))
                .withHour(hour).withMinute(minute).withSecond(0).withNano(0)

        if (now.isAfter(target)) {
            target = target.plusWeeks(1)
        }

        return target.toInstant().toEpochMilli()
    }

    private fun millisToReadable(millis: Long): String {
        return java.time.Instant.ofEpochMilli(millis)
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime()
                .toString()
    }
}
