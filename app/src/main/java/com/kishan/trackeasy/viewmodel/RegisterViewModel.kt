package com.kishan.trackeasy.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class RegisterUiState {
    object Idle : RegisterUiState()
    object Loading : RegisterUiState()
    object Success : RegisterUiState()
    data class Error(val message: String) : RegisterUiState()
}

class RegisterViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val _uiState = MutableStateFlow<RegisterUiState>(RegisterUiState.Idle)
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun resetUiState() {
        _uiState.value = RegisterUiState.Idle
    }

    /**
     * Register user with email/password and optionally record terms acceptance.
     *
     * @param username chosen username
     * @param email user email
     * @param password password
     * @param confirmPassword confirm password
     * @param termsAccepted whether the user accepted Terms & Conditions at registration
     */
    fun registerUser(
        username: String,
        email: String,
        password: String,
        confirmPassword: String,
        termsAccepted: Boolean = false
    ) {
        val trimmedUsername = username.trim()
        val trimmedEmail = email.trim().lowercase()

        if (trimmedUsername.isBlank() || trimmedEmail.isBlank()) {
            _uiState.value = RegisterUiState.Error("All fields are required")
            return
        }
        if (password != confirmPassword) {
            _uiState.value = RegisterUiState.Error("Passwords do not match")
            return
        }
        if (password.length < 6) {
            _uiState.value = RegisterUiState.Error("Password must be at least 6 characters")
            return
        }

        _uiState.value = RegisterUiState.Loading

        viewModelScope.launch {
            try {
                // 1. Create Auth user
                val result = auth.createUserWithEmailAndPassword(trimmedEmail, password).await()
                val user = result.user ?: throw Exception("User creation failed")
                val uid = user.uid

                // 2. Prepare user data
                val userData = hashMapOf(
                    "ownerId" to uid,
                    "username" to trimmedUsername,
                    "username_lower" to trimmedUsername.lowercase(),
                    "email" to trimmedEmail,
                    "email_lower" to trimmedEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "onboardingDone" to false,
                    "notificationsEnabled" to false,
                    "termsAccepted" to termsAccepted
                )

                if (termsAccepted) {
                    userData["termsAcceptedAt"] = FieldValue.serverTimestamp()
                }

                // 3. Atomic batch write: user + username mapping + email mapping
                db.runBatch { batch ->

                    // USERS collection (private)
                    batch.set(db.collection("users").document(uid), userData)

                    // USERNAMES collection (public for lookup)
                    batch.set(
                        db.collection("usernames").document(trimmedUsername.lowercase()),
                        mapOf(
                            "uid" to uid,
                            "email" to trimmedEmail,
                            "email_lower" to trimmedEmail
                        )
                    )

                    // EMAILS collection (public mapping)
                    batch.set(
                        db.collection("emails").document(trimmedEmail),
                        mapOf("uid" to uid)
                    )
                }.await()

                // 4. Send verification email
                user.sendEmailVerification().await()

                // 5. Sign out to force verified login only
                auth.signOut()

                _uiState.value = RegisterUiState.Success

            } catch (e: Exception) {
                Log.e("RegisterVM", "Registration failed", e)

                // Clean up orphaned Auth user if creation failed mid-way
                try { auth.currentUser?.delete()?.await() } catch (_: Exception) {}

                _uiState.value = RegisterUiState.Error(
                    when {
                        e.message?.contains("email-already-in-use") == true ->
                            "This email is already registered"
                        e.message?.contains("weak-password") == true ->
                            "Password is too weak"
                        else -> e.message ?: "Registration failed. Please try again."
                    }
                )
            }
        }
    }
}
