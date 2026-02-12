package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

private val Context.globalReminderDataStore by preferencesDataStore(
    name = "global_daily_reminder_prefs"
)

class GlobalDailyReminderManager(
    private val context: Context
) {

    companion object {
        private val KEY_LAST_RESET_DATE = stringPreferencesKey("last_reset_date")
        private val KEY_DAILY_COUNT = intPreferencesKey("daily_count")

        private const val MAX_DAILY_REMINDERS = 3
        private val ZONE_ID: ZoneId = ZoneId.systemDefault()
    }

    /**
     * Checks whether we can send another reminder today.
     * Automatically resets if date has changed.
     */
    suspend fun canSendToday(): Boolean {
        resetIfNewDay()

        val prefs = context.globalReminderDataStore.data.first()
        val count = prefs[KEY_DAILY_COUNT] ?: 0
        return count < MAX_DAILY_REMINDERS
    }

    /**
     * Must be called ONLY after a notification is successfully shown.
     * Increments the daily counter safely.
     */
    suspend fun markSent() {
        context.globalReminderDataStore.edit { prefs ->
            val currentCount = prefs[KEY_DAILY_COUNT] ?: 0
            prefs[KEY_DAILY_COUNT] = currentCount + 1
        }
    }

    /**
     * Returns current daily count (useful for debugging/logging).
     */
    suspend fun getTodayCount(): Int {
        resetIfNewDay()
        val prefs = context.globalReminderDataStore.data.first()
        return prefs[KEY_DAILY_COUNT] ?: 0
    }

    /**
     * Force reset (used by orchestrator at midnight).
     */
    suspend fun forceReset() {
        context.globalReminderDataStore.edit { prefs ->
            prefs[KEY_LAST_RESET_DATE] = today()
            prefs[KEY_DAILY_COUNT] = 0
        }
    }

    /**
     * Ensures automatic reset when date changes.
     * This protects against:
     * - App killed
     * - Device reboot
     * - Worker delays
     */
    private suspend fun resetIfNewDay() {
        context.globalReminderDataStore.edit { prefs ->
            val lastReset = prefs[KEY_LAST_RESET_DATE]
            val today = today()

            if (lastReset == null || lastReset != today) {
                prefs[KEY_LAST_RESET_DATE] = today
                prefs[KEY_DAILY_COUNT] = 0
            }
        }
    }

    private fun today(): String {
        return LocalDate.now(ZONE_ID).toString()
    }
}
