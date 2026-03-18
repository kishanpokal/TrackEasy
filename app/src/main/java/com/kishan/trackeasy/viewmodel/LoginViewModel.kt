package com.kishan.trackeasy.viewmodel

import com.kishan.trackeasy.data.prefsDataStore

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.firebase.auth.*
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class LoginViewModel(application: Application) : AndroidViewModel(application) {

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val uiState: StateFlow<LoginUiState> = _uiState

    private val _rememberMe = MutableStateFlow(false)
    val rememberMe: StateFlow<Boolean> = _rememberMe

    private val _savedEmail = MutableStateFlow("")
    val savedEmail: StateFlow<String> = _savedEmail

    fun updateUiState(state: LoginUiState) { _uiState.value = state }

    fun toggleRememberMe(checked: Boolean, email: String) {
        _rememberMe.value = checked
        _savedEmail.value = if (checked) email else ""
        // Note: Real production apps should save this to DataStore/SharedPreferences here.
    }

    fun loginWithEmailOrUsername(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _uiState.value = LoginUiState.Error("Please enter your credentials")
            return
        }

        _uiState.value = LoginUiState.Loading
        viewModelScope.launch {
            try {
                // Hybrid logic: determine if identifier is Email or Username
                val email = if (identifier.contains("@")) {
                    identifier.trim()
                } else {
                    val doc = firestore.collection("usernames").document(identifier.lowercase()).get().await()
                    doc.getString("email") ?: run {
                        _uiState.value = LoginUiState.Error("Username not found")
                        return@launch
                    }
                }

                val result = auth.signInWithEmailAndPassword(email, password).await()
                val user = result.user!!

                if (!user.isEmailVerified) {
                    auth.signOut()
                    _uiState.value = LoginUiState.Error("Please verify your email address")
                    return@launch
                }

                val onboardingDone = firestore.collection("users").document(user.uid)
                    .get().await().getBoolean("onboardingDone") ?: false

                _uiState.value = LoginUiState.Success(onboardingDone)
            } catch (e: Exception) {
                val msg = when (e) {
                    is FirebaseAuthInvalidUserException -> "Account not found"
                    is FirebaseAuthInvalidCredentialsException -> "Incorrect password"
                    else -> e.localizedMessage ?: "Login failed"
                }
                _uiState.value = LoginUiState.Error(msg)
            }
        }
    }

    fun loginWithGoogle(account: GoogleSignInAccount, termsAccepted: Boolean = false) {
        val idToken = account.idToken ?: return
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        _uiState.value = LoginUiState.Loading

        viewModelScope.launch {
            try {
                val result = auth.signInWithCredential(credential).await()
                val user = result.user ?: throw Exception("Auth failed")
                val uid = user.uid
                val email = (user.email ?: account.email ?: "").trim().lowercase()

                val userDocRef = firestore.collection("users").document(uid)
                val snapshot = userDocRef.get().await()

                if (!snapshot.exists()) {
                    // New User Setup
                    val baseUsername = email.substringBefore("@").take(15)
                    val username = "$baseUsername${uid.takeLast(4)}"

                    val userData = hashMapOf(
                        "ownerId" to uid,
                        "email" to email,
                        "email_lower" to email,
                        "username" to username,
                        "username_lower" to username.lowercase(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "onboardingDone" to false,
                        "termsAccepted" to termsAccepted
                    )

                    if (termsAccepted) userData["termsAcceptedAt"] = FieldValue.serverTimestamp()

                    userDocRef.set(userData).await()

                    // Atomically set mappings
                    firestore.runBatch { batch ->
                        batch.set(firestore.collection("usernames").document(username.lowercase()), mapOf(
                            "uid" to uid, "email" to email, "email_lower" to email
                        ))
                        batch.set(firestore.collection("emails").document(email), mapOf("uid" to uid))
                    }.await()
                } else {
                    // Existing User Update (Idempotent terms acceptance)
                    if (termsAccepted) {
                        userDocRef.update(mapOf(
                            "termsAccepted" to true,
                            "termsAcceptedAt" to FieldValue.serverTimestamp()
                        )).await()
                    }
                }

                val onboardingDone = userDocRef.get().await().getBoolean("onboardingDone") ?: false
                _uiState.value = LoginUiState.Success(onboardingDone)
            } catch (e: Exception) {
                Log.e("LoginVM", "Google error", e)
                _uiState.value = LoginUiState.Error("Social login failed. Try email/password.")
            }
        }
    }
}

/**
 * UI State for the Login screen.
 */
sealed class LoginUiState {
    object Idle : LoginUiState()
    object Loading : LoginUiState()
    data class Success(val onboardingDone: Boolean) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}