package com.kishan.trackeasy.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.kishan.trackeasy.data.DataStoreManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class SplashState {
    object Loading : SplashState()
    object NavigateLogin : SplashState()
    object NavigateOnboarding : SplashState()
    object NavigateNotifications : SplashState()
    object NavigateHome : SplashState()
    object NoInternet : SplashState()  // New state for offline
}

class SplashViewModel(
    app: Application,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val dataStore: DataStoreManager
) : AndroidViewModel(app) {

    private val TAG = "SplashCheck"
    private val context: Context = getApplication<Application>()  // For connectivity check

    private val _state = kotlinx.coroutines.flow.MutableStateFlow<SplashState>(SplashState.Loading)
    val state: kotlinx.coroutines.flow.StateFlow<SplashState> = _state

    init {
        checkUserFlow()
    }

    private fun log(msg: String) = Log.d(TAG, msg)

    // Changed to public for retryFlow access
    fun setState(s: SplashState) {
        log(" -> State = ${s::class.simpleName}")
        _state.value = s
    }

    // New: Check for active internet connection
    private suspend fun hasInternet(): Boolean {
        return with(context) {
            val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = connectivityManager.activeNetwork ?: return@with false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return@with false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    private fun checkUserFlow() {
        viewModelScope.launch {
            try {
                log("Starting splash check")

                // 1) Apply theme immediately (offline-safe)
                val savedTheme = try { dataStore.theme.first() } catch (e: Exception) { "system" }
                log("Saved theme = $savedTheme")
                applyTheme(savedTheme)

                // 2) Auth & Local DataStore checks
                val user = auth.currentUser
                log("Auth.currentUser = ${user?.uid ?: "null"} (emailVerified=${user?.isEmailVerified})")
                
                val localOnboardingDone = try { dataStore.onboardingDone.first() } catch (e: Exception) {
                    log("Failed reading DataStore onboardingDone: ${e.message}")
                    false
                }
                log("Local onboardingDone = $localOnboardingDone")

                // 3) Fast-path: Offline safe entry
                if (user != null && user.isEmailVerified == true && localOnboardingDone) {
                    log("Local says authenticated and onboarding done -> navigate Home")
                    setState(SplashState.NavigateHome)
                    return@launch
                }

                // 4) If not authenticated or verified, we need Login
                if (user == null || user.isEmailVerified == false) {
                    log("User null or email not verified -> navigate to Login")
                    setState(SplashState.NavigateLogin)
                    return@launch
                }
                
                // 5) At this point, user is logged in, but local onboarding is false. 
                // We must check Firestore. This requires internet.
                if (!hasInternet()) {
                    log("No internet connection for remote fallback -> show NoInternet state")
                    setState(SplashState.NoInternet)
                    return@launch
                }

                // 4) Slow path: remote check (with safe create if missing) - internet already confirmed
                val userDoc = safeGetOrCreateUserDocument(user.uid)
                val remoteOnboardingDone = userDoc.getBoolean("onboardingDone") ?: false
                log("Remote onboardingDone = $remoteOnboardingDone (users/${user.uid})")

                if (remoteOnboardingDone) {
                    // persist local for future fast path
                    try {
                        dataStore.saveOnboardingDone(true)
                        log("Saved onboardingDone=true to DataStore")
                    } catch (e: Exception) {
                        log("Failed to save onboardingDone to DataStore: ${e.message}")
                    }
                    setState(SplashState.NavigateHome)
                } else {
                    log("Onboarding not done -> navigate to Onboarding")
                    setState(SplashState.NavigateOnboarding)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error during splash flow: ${e.message}", e)
                // safest fallback is onboarding so user sets things up
                setState(SplashState.NavigateOnboarding)
            }
        }
    }

    /**
     * Create user doc if missing (ownerId + default fields). Returns current snapshot.
     * If Firestore write just happened and remote data is inconsistent, we try a second read once.
     */
    private suspend fun safeGetOrCreateUserDocument(uid: String): com.google.firebase.firestore.DocumentSnapshot {
        val docRef = firestore.collection("users").document(uid)
        var snapshot = docRef.get().await()
        if (!snapshot.exists()) {
            log("users/$uid missing → creating default document")
            docRef.set(
                hashMapOf(
                    "ownerId" to uid,
                    "onboardingDone" to false,
                    "notificationsEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // re-read once after create
            snapshot = docRef.get().await()
            log("Created users/$uid and re-read snapshot.exists=${snapshot.exists()}")
        } else {
            log("users/$uid exists")
        }
        return snapshot
    }

    // Called from Activity after permission result
    fun onNotificationPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            // Optional: Quick internet check before remote write
            if (!hasInternet()) {
                log("No internet for notifications save -> skipping remote write")
            } else {
                val user = auth.currentUser ?: run {
                    log("onNotificationPermissionResult: no auth user; navigating Home anyway")
                    setState(SplashState.NavigateHome)
                    return@launch
                }
                try {
                    firestore.collection("users").document(user.uid)
                        .set(mapOf("notificationsEnabled" to granted), SetOptions.merge())
                        .await()
                    log("Saved notificationsEnabled=$granted for users/${user.uid}")
                } catch (e: Exception) {
                    log("Failed saving notificationsEnabled: ${e.message}")
                }
            }
            setState(SplashState.NavigateHome)
        }
    }

    // New: Public method for retry – reset to Loading, then re-check
    fun retryFlow() {
        log("Retrying flow (user-initiated)")
        setState(SplashState.Loading)
        checkUserFlow()
    }

    private fun applyTheme(theme: String?) {
        when (theme) {
            "dark", "amoled" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            "light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }
}