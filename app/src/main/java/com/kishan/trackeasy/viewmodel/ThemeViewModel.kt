package com.kishan.trackeasy.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.data.DataStoreManager
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    private val dataStoreManager = DataStoreManager(application)
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    init {
        // Observe saved theme from DataStore
        viewModelScope.launch {
            dataStoreManager.themeMode.collect { mode -> _themeMode.value = mode }
        }
    }

    /**
     * Called when user selects theme (from Settings or Onboarding). Updates Firestore + DataStore
     * so all devices + local app are in sync.
     */
    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch {
            // Save locally
            dataStoreManager.saveThemeMode(mode)

            // Save to Firestore if logged in
            auth.currentUser?.uid?.let { uid ->
                db.collection("users").document(uid).update("theme", mode.name.lowercase())
            }
        }
    }

    /** Fetch theme from Firestore after login and update DataStore */
    fun loadThemeFromFirestore() {
        viewModelScope.launch {
            val uid = auth.currentUser?.uid ?: return@launch
            try {
                val snapshot = db.collection("users").document(uid).get().await()
                val themeString = snapshot.getString("theme") ?: "system"
                val mode =
                        when (themeString.lowercase()) {
                            "light" -> ThemeMode.LIGHT
                            "dark" -> ThemeMode.DARK
                            "amoled" -> ThemeMode.AMOLED
                            else -> ThemeMode.SYSTEM
                        }
                dataStoreManager.saveThemeMode(mode) // updates _themeMode automatically
            } catch (e: Exception) {
                android.util.Log.e("ThemeViewModel", "Error fetching from Firestore", e)
            }
        }
    }

    /** Reset to system theme on logout */
    fun resetTheme() {
        viewModelScope.launch { dataStoreManager.saveThemeMode(ThemeMode.SYSTEM) }
    }
}
