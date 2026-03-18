package com.kishan.trackeasy.notifications


import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * A unified DataStore manager that tracks state for ALL notification types. This replaces
 * ReminderManager, GlobalDailyReminderManager, and DailyMotivationManager to maintain a single
 * source of truth for rate-limiting and state tracking.
 */
private val Context.notificationStateStore: DataStore<Preferences> by
        preferencesDataStore("notification_state_prefs")

object NotificationStateTracker {

    // --- Configuration Keys ---
    private val KEY_CONFIG_BUDGET_ENABLED = booleanPreferencesKey("config_budget_enabled")
    private val KEY_CONFIG_GENERAL_ENABLED = booleanPreferencesKey("config_general_enabled")
    private val KEY_CONFIG_QUIET_START = intPreferencesKey("config_quiet_start")
    private val KEY_CONFIG_QUIET_END = intPreferencesKey("config_quiet_end")

    // --- Daily Reminder Keys ---
    private val KEY_LAST_REMINDER_DATE = stringPreferencesKey("last_reminder_date")
    private val KEY_DAILY_REMINDER_COUNT = intPreferencesKey("daily_reminder_count")
    private val KEY_LAST_REMINDER_SENT_MILLIS = longPreferencesKey("last_reminder_sent_millis")

    // --- Motivation Keys ---
    private val KEY_LAST_MOTIVATION_DATE = stringPreferencesKey("last_motivation_date")
    private val KEY_DAILY_MOTIVATION_COUNT = intPreferencesKey("daily_motivation_count")
    private val KEY_LAST_MOTIVATION_SENT_MILLIS = longPreferencesKey("last_motivation_sent_millis")

    // --- User Activity Keys ---
    private val KEY_LAST_USER_ACTIVE_MILLIS = longPreferencesKey("last_user_active_millis")
    private val KEY_LAST_EXPENSE_TIMESTAMP = longPreferencesKey("last_expense_timestamp")
    private val KEY_LAST_ORCHESTRATOR_RUN_MILLIS =
            longPreferencesKey("last_orchestrator_run_millis")

    // --- Constants ---
    private const val MAX_DAILY_REMINDERS = 2 // Reduced to save battery/annoyance
    private const val MAX_DAILY_MOTIVATIONS = 3

    // 4 hour cooldown between any generic reminders to avoid spam
    private const val REMINDER_COOLDOWN_MS = 4L * 60 * 60 * 1000
    // 24 hour threshold for "Welcome Back" messages
    private const val WELCOME_BACK_THRESHOLD_MS = 24L * 60 * 60 * 1000
    private val ZONE_ID: ZoneId = ZoneId.systemDefault()

    // --- Configuration Accessors ---

    fun getBudgetEnabled(context: Context) =
            context.notificationStateStore.data.map { it[KEY_CONFIG_BUDGET_ENABLED] ?: true }
    suspend fun setBudgetEnabled(context: Context, enabled: Boolean) {
        context.notificationStateStore.edit { it[KEY_CONFIG_BUDGET_ENABLED] = enabled }
    }

    fun getGeneralEnabled(context: Context) =
            context.notificationStateStore.data.map { it[KEY_CONFIG_GENERAL_ENABLED] ?: true }
    suspend fun setGeneralEnabled(context: Context, enabled: Boolean) {
        context.notificationStateStore.edit { it[KEY_CONFIG_GENERAL_ENABLED] = enabled }
    }

    fun getQuietStart(context: Context) =
            context.notificationStateStore.data.map { it[KEY_CONFIG_QUIET_START] ?: 22 }
    suspend fun setQuietStart(context: Context, hour: Int) {
        context.notificationStateStore.edit { it[KEY_CONFIG_QUIET_START] = hour }
    }

    fun getQuietEnd(context: Context) =
            context.notificationStateStore.data.map { it[KEY_CONFIG_QUIET_END] ?: 7 }
    suspend fun setQuietEnd(context: Context, hour: Int) {
        context.notificationStateStore.edit { it[KEY_CONFIG_QUIET_END] = hour }
    }

    /** Call when user opens the app to track recency. */
    suspend fun markUserActive(context: Context) {
        context.notificationStateStore.edit { prefs ->
            prefs[KEY_LAST_USER_ACTIVE_MILLIS] = System.currentTimeMillis()
        }
    }

    /** Call when user saves an expense to Firestore. */
    suspend fun markExpenseLogged(context: Context) {
        context.notificationStateStore.edit { prefs ->
            prefs[KEY_LAST_EXPENSE_TIMESTAMP] = System.currentTimeMillis()
        }
    }

    /** Call when the orchestrator runs successfully. */
    suspend fun markOrchestratorRun(context: Context) {
        context.notificationStateStore.edit { prefs ->
            prefs[KEY_LAST_ORCHESTRATOR_RUN_MILLIS] = System.currentTimeMillis()
        }
    }

    /** Checks if the orchestrator has run in the last 24 hours. */
    suspend fun hasOrchestratorRunRecently(context: Context): Boolean {
        val prefs = context.notificationStateStore.data.first()
        val lastRun = prefs[KEY_LAST_ORCHESTRATOR_RUN_MILLIS] ?: 0L
        return (System.currentTimeMillis() - lastRun < 24 * 60 * 60 * 1000)
    }

    /** Checks if an expense was logged today (last 24h). */
    suspend fun wasExpenseLoggedToday(context: Context): Boolean {
        val prefs = context.notificationStateStore.data.first()
        val lastExpense = prefs[KEY_LAST_EXPENSE_TIMESTAMP] ?: 0L
        return (System.currentTimeMillis() - lastExpense < 24 * 60 * 60 * 1000)
    }

    /** Checks if we should send a "Welcome back" reminder due to inactivity. */
    suspend fun shouldSendWelcomeBack(context: Context): Boolean {
        val prefs = context.notificationStateStore.data.first()
        val now = System.currentTimeMillis()
        val lastActive = prefs[KEY_LAST_USER_ACTIVE_MILLIS] ?: now
        val lastReminderMillis = prefs[KEY_LAST_REMINDER_SENT_MILLIS] ?: 0L

        // If user hasn't opened app in 24 hours AND we haven't reminded them recently
        return (now - lastActive > WELCOME_BACK_THRESHOLD_MS) &&
                (now - lastReminderMillis > REMINDER_COOLDOWN_MS)
    }

    /** Checks if we can send a general daily reminder based on daily limits and cooldowns. */
    suspend fun canSendDailyReminder(context: Context): Boolean {
        resetRemindersIfNewDay(context)
        val prefs = context.notificationStateStore.data.first()
        val count = prefs[KEY_DAILY_REMINDER_COUNT] ?: 0
        val lastSent = prefs[KEY_LAST_REMINDER_SENT_MILLIS] ?: 0L
        val now = System.currentTimeMillis()
        val generalEnabled = prefs[KEY_CONFIG_GENERAL_ENABLED] ?: true

        if (!generalEnabled) return false
        if (isInQuietHours(prefs)) return false

        return count < MAX_DAILY_REMINDERS && (now - lastSent > REMINDER_COOLDOWN_MS)
    }

    /** Returns how many days the user has been inactive. */
    suspend fun getUserInactivityDays(context: Context): Int {
        val prefs = context.notificationStateStore.data.first()
        val lastActive = prefs[KEY_LAST_USER_ACTIVE_MILLIS] ?: System.currentTimeMillis()
        val diffMs = System.currentTimeMillis() - lastActive
        return (diffMs / (1000 * 60 * 60 * 24)).toInt()
    }

    fun getLastOrchestratorRunMillis(context: Context) =
            context.notificationStateStore.data.map { it[KEY_LAST_ORCHESTRATOR_RUN_MILLIS] ?: 0L }

    fun getLastExpenseTimestamp(context: Context) =
            context.notificationStateStore.data.map { it[KEY_LAST_EXPENSE_TIMESTAMP] ?: 0L }

    /** Marks a general daily reminder as successfully sent. */
    suspend fun markDailyReminderSent(context: Context) {
        context.notificationStateStore.edit { prefs ->
            val count = prefs[KEY_DAILY_REMINDER_COUNT] ?: 0
            prefs[KEY_DAILY_REMINDER_COUNT] = count + 1
            prefs[KEY_LAST_REMINDER_SENT_MILLIS] = System.currentTimeMillis()
            prefs[KEY_LAST_REMINDER_DATE] = today()
        }
    }

    /** Checks if we can send a motivational message based on daily limits. */
    suspend fun canSendMotivation(context: Context): Boolean {
        resetMotivationsIfNewDay(context)
        val prefs = context.notificationStateStore.data.first()

        val count = prefs[KEY_DAILY_MOTIVATION_COUNT] ?: 0
        return count < MAX_DAILY_MOTIVATIONS
    }

    /** Marks a motivational message as successfully sent. */
    suspend fun markMotivationSent(context: Context) {
        context.notificationStateStore.edit { prefs ->
            val count = prefs[KEY_DAILY_MOTIVATION_COUNT] ?: 0
            prefs[KEY_DAILY_MOTIVATION_COUNT] = count + 1
            prefs[KEY_LAST_MOTIVATION_SENT_MILLIS] = System.currentTimeMillis()
            prefs[KEY_LAST_MOTIVATION_DATE] = today()
        }
    }

    /** Force resets daily tracking for reminders (called gracefully at midnight). */
    suspend fun forceResetReminders(context: Context) {
        context.notificationStateStore.edit { prefs ->
            prefs[KEY_LAST_REMINDER_DATE] = today()
            prefs[KEY_DAILY_REMINDER_COUNT] = 0
        }
    }

    // --- Helper Functions ---

    private suspend fun resetRemindersIfNewDay(context: Context) {
        val today = today()
        context.notificationStateStore.edit { prefs ->
            val lastResetDate = prefs[KEY_LAST_REMINDER_DATE]
            if (lastResetDate != today) {
                prefs[KEY_LAST_REMINDER_DATE] = today
                prefs[KEY_DAILY_REMINDER_COUNT] = 0
            }
        }
    }

    private suspend fun resetMotivationsIfNewDay(context: Context) {
        val today = today()
        context.notificationStateStore.edit { prefs ->
            val lastResetDate = prefs[KEY_LAST_MOTIVATION_DATE]
            if (lastResetDate != today) {
                prefs[KEY_LAST_MOTIVATION_DATE] = today
                prefs[KEY_DAILY_MOTIVATION_COUNT] = 0
            }
        }
    }

    suspend fun isInQuietHours(context: Context): Boolean {
        val prefs = context.notificationStateStore.data.first()
        return isInQuietHours(prefs)
    }

    private fun today(): String {
        return LocalDate.now(ZONE_ID).toString()
    }

    private fun isInQuietHours(prefs: Preferences): Boolean {
        val quietStart = prefs[KEY_CONFIG_QUIET_START] ?: 22
        val quietEnd = prefs[KEY_CONFIG_QUIET_END] ?: 7
        val currentHour = java.time.LocalTime.now(ZONE_ID).hour

        return if (quietStart <= quietEnd) {
            currentHour in quietStart until quietEnd
        } else {
            currentHour >= quietStart || currentHour < quietEnd
        }
    }
}
