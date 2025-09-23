package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore("reminder_state")

object ReminderManager {

    private val LAST_REMINDER_SENT = longPreferencesKey("last_reminder_sent")
    private val LAST_USER_ACTIVE = longPreferencesKey("last_user_active")
    private val DAILY_REMINDERS_SENT = longPreferencesKey("daily_reminders_sent")
    private val LAST_REMINDER_DATE = longPreferencesKey("last_reminder_date")

    private const val MAX_DAILY_REMINDERS = 3
    private const val REMINDER_COOLDOWN_MS = 3 * 60 * 60 * 1000L // 3 hours min gap
    private const val WELCOME_BACK_THRESHOLD_HOURS = 24L

    // Call when user opens the app
    suspend fun onUserReturned(context: Context) {
        context.reminderDataStore.edit { prefs ->
            prefs[LAST_USER_ACTIVE] = System.currentTimeMillis()
            // Reset daily count on new day
            val today = System.currentTimeMillis() / (24 * 60 * 60 * 1000)
            val lastDate = prefs[LAST_REMINDER_DATE] ?: 0
            if (today > lastDate) {
                prefs[DAILY_REMINDERS_SENT] = 0
                prefs[LAST_REMINDER_DATE] = today
            }
        }
    }

    // Check if we should send "Welcome back" reminder
    suspend fun shouldSendWelcomeBack(context: Context): Boolean {
        val prefs = context.reminderDataStore.data.first()
        val now = System.currentTimeMillis()
        val lastActive = prefs[LAST_USER_ACTIVE] ?: 0L
        val lastSent = prefs[LAST_REMINDER_SENT] ?: 0L

        return (now - lastActive > WELCOME_BACK_THRESHOLD_HOURS * 60 * 60 * 1000L) &&
                (now - lastSent > REMINDER_COOLDOWN_MS)
    }

    // Check if we can send a regular reminder
    suspend fun canSendDailyReminder(context: Context): Boolean {
        val prefs = context.reminderDataStore.data.first()
        val now = System.currentTimeMillis()
        val lastSent = prefs[LAST_REMINDER_SENT] ?: 0L
        val sentToday = prefs[DAILY_REMINDERS_SENT] ?: 0

        return sentToday < MAX_DAILY_REMINDERS &&
                now - lastSent > REMINDER_COOLDOWN_MS
    }

    // Mark a reminder as sent
    suspend fun markReminderSent(context: Context) {
        context.reminderDataStore.edit { prefs ->
            prefs[LAST_REMINDER_SENT] = System.currentTimeMillis()
            val currentCount = prefs[DAILY_REMINDERS_SENT] ?: 0
            prefs[DAILY_REMINDERS_SENT] = currentCount + 1

            // Update date
            val today = System.currentTimeMillis() / (24 * 60 * 60 * 1000)
            prefs[LAST_REMINDER_DATE] = today
        }
    }
}