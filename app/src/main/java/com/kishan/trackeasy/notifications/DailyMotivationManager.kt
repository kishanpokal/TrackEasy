package com.kishan.trackeasy.notifications

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.util.Calendar

private val Context.motivationDataStore by preferencesDataStore("daily_motivation_state")

object DailyMotivationManager {

    private val LAST_SENT_TIME = longPreferencesKey("last_sent_time")
    private val SENT_TODAY_COUNT = intPreferencesKey("sent_today_count")
    private val LAST_SENT_DAY = intPreferencesKey("last_sent_day")

    private const val MAX_PER_DAY = 1
    private const val MIN_GAP_HOURS = 12

    suspend fun canSend(context: Context): Boolean {
        val prefs = context.motivationDataStore.data.first()
        val now = System.currentTimeMillis()

        val lastSent = prefs[LAST_SENT_TIME] ?: 0L
        val sentToday = prefs[SENT_TODAY_COUNT] ?: 0
        val lastDay = prefs[LAST_SENT_DAY] ?: -1

        val today = currentDay()

        // Reset daily counter
        if (today != lastDay) {
            context.motivationDataStore.edit {
                it[SENT_TODAY_COUNT] = 0
                it[LAST_SENT_DAY] = today
            }
            return true
        }

        val hoursSinceLast = (now - lastSent) / (60 * 60 * 1000)

        return sentToday < MAX_PER_DAY && hoursSinceLast >= MIN_GAP_HOURS
    }

    suspend fun markSent(context: Context) {
        context.motivationDataStore.edit {
            it[LAST_SENT_TIME] = System.currentTimeMillis()
            it[SENT_TODAY_COUNT] = (it[SENT_TODAY_COUNT] ?: 0) + 1
            it[LAST_SENT_DAY] = currentDay()
        }
    }

    private fun currentDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }
}
