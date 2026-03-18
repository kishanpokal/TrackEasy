package com.kishan.trackeasy.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.kishan.trackeasy.notifications.DailyReminderOrchestratorWorker
import com.kishan.trackeasy.notifications.ExactAlarmScheduler
import com.kishan.trackeasy.notifications.FixedDailyReminderWorker
import com.kishan.trackeasy.notifications.workers.InactivityCheckWorker
import com.kishan.trackeasy.notifications.workers.MotivationalReminderWorker
import com.kishan.trackeasy.notifications.workers.WeeklySummaryWorker
import com.kishan.trackeasy.workers.OcrResetWorker

/**
 * AlarmReceiver
 *
 * Receives exact alarms from ExactAlarmScheduler and dispatches the appropriate WorkManager
 * one-time work. After handling, it re-schedules the same alarm for the next trigger (since setExact
 * alarms are non-repeating).
 *
 * Uses goAsync() to extend the BroadcastReceiver execution window for reliable WorkManager enqueue.
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AlarmReceiver"

        // Motivational messages pool — 3 categories for 3 daily slots
        private val MORNING_MESSAGES =
                listOf(
                        "🌅 Good morning! Start your day with smart spending." to
                                "Review yesterday's expenses and plan for today.",
                        "☀️ Rise & Shine!" to
                                "A new day means new opportunities to save. Check your budget!",
                        "🌄 Morning Check-in" to
                                "Track your morning coffee and commute expenses to stay on top.",
                        "💡 Smart Start" to
                                "People who track expenses save 20% more on average. Let's go!",
                        "🎯 Daily Goal" to "Set a spending limit for today and stick to it!",
                        "📊 Fresh Day, Fresh Numbers" to
                                "Your wallet resets every morning. Make today count!",
                        "🧠 Money Mindset" to
                                "Think before you spend — do you need it or just want it?",
                        "💪 Financial Fitness" to
                                "Just like exercise, tracking money daily builds strength!"
                )

        private val AFTERNOON_MESSAGES =
                listOf(
                        "📝 Midday Check" to "Have you tracked your lunch and afternoon expenses?",
                        "💰 Savings Tip" to
                                "Every small expense adds up. Log them before you forget!",
                        "🎯 Halfway There" to
                                "You're halfway through the day. How's your spending looking?",
                        "📊 Quick Update" to
                                "Take 30 seconds to log any expenses from this morning.",
                        "💡 Did You Know?" to
                                "Tracking expenses right after spending makes budgeting 3x easier.",
                        "🔍 Expense Check" to "Any impulse purchases today? Log them and reflect!",
                        "⏰ Reminder" to "Don't let expenses pile up — track them as they happen.",
                        "📱 Quick Log" to "It only takes 10 seconds to add an expense. Do it now!"
                )

        private val EVENING_MESSAGES =
                listOf(
                        "🌆 Evening Wrap-up" to "Review today's spending before winding down.",
                        "📊 Day in Review" to "How did your spending compare to your daily goal?",
                        "💸 Almost Done!" to
                                "Log your dinner and evening expenses before the day ends.",
                        "🎉 Great Job!" to
                                "Another day of tracking! Your future self will thank you.",
                        "🌙 End of Day" to "Did you stay within your budget today? Let's check!",
                        "✨ Evening Insight" to
                                "Your consistent tracking is building real financial awareness.",
                        "📈 Progress Update" to "Check how close you are to your savings goals!",
                        "🏆 Daily Win" to
                                "Every expense tracked is a step toward financial freedom."
                )
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.d(TAG, "Alarm received: $action")

        // Use goAsync() for longer execution window in BroadcastReceiver
        val pendingResult = goAsync()

        try {
            when (action) {
                ExactAlarmScheduler.ACTION_DAILY_8PM -> {
                    // Fire the 8PM expense reminder worker
                    val work =
                            OneTimeWorkRequestBuilder<FixedDailyReminderWorker>()
                                    .addTag("alarm_8pm_trigger")
                                    .build()
                    WorkManager.getInstance(context).enqueue(work)

                    // Re-schedule for tomorrow
                    ExactAlarmScheduler.scheduleDailyExpenseReminder(context)
                }
                ExactAlarmScheduler.ACTION_MIDNIGHT_ORCHESTRATOR -> {
                    // Fire the orchestrator for daily reset + scheduling
                    val work =
                            OneTimeWorkRequestBuilder<DailyReminderOrchestratorWorker>()
                                    .addTag("alarm_midnight_trigger")
                                    .build()
                    WorkManager.getInstance(context).enqueue(work)

                    // Re-schedule all alarms for the new day (including motivational)
                    ExactAlarmScheduler.scheduleAllDailyAlarms(context)
                }
                ExactAlarmScheduler.ACTION_MOTIVATIONAL_1 -> {
                    sendMotivation(context, MORNING_MESSAGES)
                    // Re-schedule all motivational alarms for next day
                    ExactAlarmScheduler.scheduleMotivationalAlarms(context)
                }
                ExactAlarmScheduler.ACTION_MOTIVATIONAL_2 -> {
                    sendMotivation(context, AFTERNOON_MESSAGES)
                    // Re-schedule this specific slot for next day
                    ExactAlarmScheduler.scheduleMotivationalAlarms(context)
                }
                ExactAlarmScheduler.ACTION_MOTIVATIONAL_3 -> {
                    sendMotivation(context, EVENING_MESSAGES)
                    // Re-schedule this specific slot for next day
                    ExactAlarmScheduler.scheduleMotivationalAlarms(context)
                }
                ExactAlarmScheduler.ACTION_MONTHLY_OCR_RESET -> {
                    val work =
                            OneTimeWorkRequestBuilder<OcrResetWorker>()
                                    .addTag("alarm_monthly_ocr_reset")
                                    .build()
                    WorkManager.getInstance(context).enqueue(work)

                    // Re-schedule for next month
                    ExactAlarmScheduler.scheduleMonthlyOcrReset(context)
                }
                ExactAlarmScheduler.ACTION_WEEKLY_SUMMARY -> {
                    val work =
                            OneTimeWorkRequestBuilder<WeeklySummaryWorker>()
                                    .addTag("alarm_weekly_summary")
                                    .build()
                    WorkManager.getInstance(context).enqueue(work)

                    // Re-schedule for next Sunday
                    ExactAlarmScheduler.scheduleWeeklySummary(context)
                }
                ExactAlarmScheduler.ACTION_INACTIVITY_CHECK -> {
                    val work =
                            OneTimeWorkRequestBuilder<InactivityCheckWorker>()
                                    .addTag("alarm_inactivity_check")
                                    .build()
                    WorkManager.getInstance(context).enqueue(work)

                    // Re-schedule for tomorrow
                    ExactAlarmScheduler.scheduleInactivityCheck(context)
                }
            }
        } finally {
            // Release the goAsync() wakelock
            pendingResult.finish()
        }
    }

    private fun sendMotivation(context: Context, messages: List<Pair<String, String>>) {
        val (title, message) = messages.random()
        val work =
                OneTimeWorkRequestBuilder<MotivationalReminderWorker>()
                        .setInputData(workDataOf("title" to title, "message" to message))
                        .addTag("alarm_motivational_trigger")
                        .build()
        WorkManager.getInstance(context).enqueue(work)
    }
}
