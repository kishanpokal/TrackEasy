package com.kishan.trackeasy.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.prefsDataStore by preferencesDataStore("track_easy_prefs")

data class UserSettings(
    val preferredTheme: String?,
    val preferredCurrency: String?,
    val preferredWalletColor: String?
)

class UserPreferences(private val context: Context) {

    companion object {
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val SAVED_EMAIL = stringPreferencesKey("saved_email")
        val THEME = stringPreferencesKey("theme")
        val CURRENCY = stringPreferencesKey("currency")
        val WALLET_COLOR = stringPreferencesKey("wallet_color")
    }

    val rememberMeFlow = context.prefsDataStore.data.map { it[REMEMBER_ME] ?: false }
    val savedEmailFlow = context.prefsDataStore.data.map { it[SAVED_EMAIL] ?: "" }
    val themeFlow = context.prefsDataStore.data.map { it[THEME] ?: "light" }
    val currencyFlow = context.prefsDataStore.data.map { it[CURRENCY] ?: "₹" }
    val walletColorFlow = context.prefsDataStore.data.map { it[WALLET_COLOR] ?: "#4CAF50" }

    suspend fun setRememberMe(value: Boolean) {
        context.prefsDataStore.edit { it[REMEMBER_ME] = value }
    }

    suspend fun setEmail(email: String) {
        context.prefsDataStore.edit { it[SAVED_EMAIL] = email }
    }

    suspend fun setTheme(value: String) {
        context.prefsDataStore.edit { it[THEME] = value }
    }

    suspend fun setCurrency(value: String) {
        context.prefsDataStore.edit { it[CURRENCY] = value }
    }

    suspend fun setWalletColor(value: String) {
        context.prefsDataStore.edit { it[WALLET_COLOR] = value }
    }

    suspend fun getUserSettings(): UserSettings {
        val data = context.prefsDataStore.data.first()
        return UserSettings(
            preferredTheme = data[THEME],
            preferredCurrency = data[CURRENCY],
            preferredWalletColor = data[WALLET_COLOR]
        )
    }
}