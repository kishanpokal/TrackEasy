package com.kishan.trackeasy.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_prefs")

class DataStoreManager(private val context: Context) {

    companion object {
        private val THEME_KEY = stringPreferencesKey("theme")
        private val ONBOARDING_KEY = booleanPreferencesKey("onboardingDone")
        private val NOTIFICATION_KEY = booleanPreferencesKey("notificationsEnabled") // ✅ NEW
    }

    // --- Existing flows ---
    val theme: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[THEME_KEY]
    }

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[ONBOARDING_KEY] ?: false
    }

    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->   // ✅ NEW
        prefs[NOTIFICATION_KEY] ?: true  // default ON
    }

    suspend fun saveTheme(theme: String) {
        context.dataStore.edit { prefs ->
            prefs[THEME_KEY] = theme
        }
    }

    suspend fun saveOnboardingDone(done: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[ONBOARDING_KEY] = done
        }
    }

    suspend fun saveNotificationsEnabled(enabled: Boolean) {   // ✅ NEW
        context.dataStore.edit { prefs ->
            prefs[NOTIFICATION_KEY] = enabled
        }
    }

    // --- Enum-based ThemeMode support ---
    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val savedTheme = prefs[THEME_KEY]?.uppercase()
        when (savedTheme) {
            ThemeMode.LIGHT.name -> ThemeMode.LIGHT
            ThemeMode.DARK.name -> ThemeMode.DARK
            ThemeMode.SYSTEM.name -> ThemeMode.SYSTEM
            ThemeMode.AMOLED.name -> ThemeMode.AMOLED
            else -> ThemeMode.SYSTEM
        }
    }

    suspend fun saveThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[THEME_KEY] = themeMode.name
        }
    }
}
