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
        val SCAN_CREDITS = intPreferencesKey("scan_credits")
        val ADS_WATCHED_TODAY = intPreferencesKey("ads_watched_today")
        val LAST_AD_WATCH_DATE = stringPreferencesKey("last_ad_watch_date")
        val INTERSTITIALS_WATCHED_TODAY = intPreferencesKey("interstitials_watched_today")
        val LAST_INTERSTITIAL_WATCH_DATE = stringPreferencesKey("last_interstitial_watch_date")
    }

    val rememberMeFlow = context.prefsDataStore.data.map { it[REMEMBER_ME] ?: false }
    val savedEmailFlow = context.prefsDataStore.data.map { it[SAVED_EMAIL] ?: "" }
    val themeFlow = context.prefsDataStore.data.map { it[THEME] ?: "light" }
    val currencyFlow = context.prefsDataStore.data.map { it[CURRENCY] ?: "₹" }
    val walletColorFlow = context.prefsDataStore.data.map { it[WALLET_COLOR] ?: "#4CAF50" }
    val scanCreditsFlow = context.prefsDataStore.data.map { it[SCAN_CREDITS] ?: 0 }
    val adsWatchedTodayFlow = context.prefsDataStore.data.map { it[ADS_WATCHED_TODAY] ?: 0 }
    val lastAdWatchDateFlow = context.prefsDataStore.data.map { it[LAST_AD_WATCH_DATE] ?: "" }

    suspend fun setScanCredits(value: Int) {
        context.prefsDataStore.edit { it[SCAN_CREDITS] = value }
    }

    suspend fun setAdsWatchedToday(value: Int) {
        context.prefsDataStore.edit { it[ADS_WATCHED_TODAY] = value }
    }

    suspend fun setLastAdWatchDate(value: String) {
        context.prefsDataStore.edit { it[LAST_AD_WATCH_DATE] = value }
    }

    suspend fun setRememberMe(value: Boolean) {
        context.prefsDataStore.edit { it[REMEMBER_ME] = value }
    }

    suspend fun setEmail(email: String) {
        context.prefsDataStore.edit { it[SAVED_EMAIL] = email }
    }

    suspend fun setTheme(value: String) {
        context.prefsDataStore.edit { it[THEME] = value }
    }

    val interstitialsWatchedTodayFlow = context.prefsDataStore.data.map { it[INTERSTITIALS_WATCHED_TODAY] ?: 0 }
    val lastInterstitialWatchDateFlow = context.prefsDataStore.data.map { it[LAST_INTERSTITIAL_WATCH_DATE] ?: "" }

    suspend fun setInterstitialsWatchedToday(value: Int) {
        context.prefsDataStore.edit { it[INTERSTITIALS_WATCHED_TODAY] = value }
    }

    suspend fun setLastInterstitialWatchDate(value: String) {
        context.prefsDataStore.edit { it[LAST_INTERSTITIAL_WATCH_DATE] = value }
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