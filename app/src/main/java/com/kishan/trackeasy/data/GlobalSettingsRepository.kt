package com.kishan.trackeasy.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Immutable state holding global user settings from Firestore.
 */
data class AppUserSettings(
    val themeString: String = "light",
    val walletColor: String = "#FF9800",
    val userType: String = "normal",
    val currency: String = "₹",
    val isLoaded: Boolean = false
)

/**
 * Singleton repository replacing localized UI-layer Firestore SnapshotListeners.
 * Ensures that the 'users' document is only listened to once at the app level, 
 * avoiding duplicate network calls across activities upon recomposition.
 */
object GlobalSettingsRepository {
    private val _settings = MutableStateFlow(AppUserSettings())
    val settings: StateFlow<AppUserSettings> = _settings.asStateFlow()

    private var isListening = false

    fun startListening() {
        if (isListening) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            isListening = true
            FirebaseFirestore.getInstance().collection("users").document(uid)
                .addSnapshotListener { snap, e ->
                    if (e != null) {
                        _settings.update { it.copy(isLoaded = true) }
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        _settings.update {
                            it.copy(
                                themeString = snap.getString("theme") ?: "light",
                                walletColor = snap.getString("walletColor") ?: "#FF9800",
                                userType = snap.getString("userType") ?: "normal",
                                currency = snap.getString("currency") ?: "₹",
                                isLoaded = true
                            )
                        }
                    } else {
                        _settings.update { it.copy(isLoaded = true) }
                    }
                }
        } else {
            _settings.update { it.copy(isLoaded = true) }
        }
    }
}
