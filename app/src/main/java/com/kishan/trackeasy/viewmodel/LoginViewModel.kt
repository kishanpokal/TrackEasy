package com.kishan.trackeasy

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
    }

    fun loginWithEmailOrUsername(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _uiState.value = LoginUiState.Error("Email/Username and password required")
            return
        }

        _uiState.value = LoginUiState.Loading
        viewModelScope.launch {
            try {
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
                    _uiState.value = LoginUiState.Error("Please verify your email first")
                    return@launch
                }

                val onboardingDone = firestore.collection("users").document(user.uid)
                    .get().await().getBoolean("onboardingDone") ?: false

                _uiState.value = LoginUiState.Success(onboardingDone)
            } catch (e: Exception) {
                _uiState.value = LoginUiState.Error(e.message ?: "Login failed")
            }
        }
    }

    /**
     * Sign in with Google and ensure Firestore user document + mappings exist.
     *
     * @param account GoogleSignInAccount returned by Google sign-in flow
     * @param termsAccepted true if the user accepted Terms & Conditions during sign-in
     */
    fun loginWithGoogle(account: GoogleSignInAccount, termsAccepted: Boolean = false) {
        val credential = GoogleAuthProvider.getCredential(account.idToken, null)
        _uiState.value = LoginUiState.Loading

        viewModelScope.launch {
            try {
                val result = auth.signInWithCredential(credential).await()
                val user = result.user ?: throw Exception("Google user null")
                val uid = user.uid
                val rawEmail = user.email ?: account.email ?: throw Exception("No email")
                val email = rawEmail.trim()
                val emailLower = email.lowercase()

                val userDocRef = firestore.collection("users").document(uid)
                val snapshot = userDocRef.get().await()

                if (!snapshot.exists()) {
                    val baseUsername = email.substringBefore("@").let { if (it.length > 15) it.take(15) else it }
                    val username = "$baseUsername${uid.takeLast(4)}"

                    // Prepare new user data
                    val userData = hashMapOf<String, Any>(
                        "ownerId" to uid,
                        "email" to emailLower,
                        "email_lower" to emailLower,
                        "username" to username,
                        "username_lower" to username.lowercase(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "onboardingDone" to false,
                        "notificationsEnabled" to false,
                        // store terms acceptance (boolean) and timestamp if accepted
                        "termsAccepted" to termsAccepted
                    )

                    if (termsAccepted) {
                        userData["termsAcceptedAt"] = FieldValue.serverTimestamp()
                    }

                    // Create users document (store both email and email_lower)
                    userDocRef.set(userData).await()

                    // Ensure username mapping contains uid + email + email_lower and emails mapping exists
                    firestore.runBatch { batch ->
                        batch.set(
                            firestore.collection("usernames").document(username.lowercase()),
                            mapOf(
                                "uid" to uid,
                                "email" to emailLower,
                                "email_lower" to emailLower
                            )
                        )
                        batch.set(
                            firestore.collection("emails").document(emailLower),
                            mapOf("uid" to uid)
                        )
                    }.await()
                } else {
                    // Existing user doc: ensure username mapping contains email fields
                    val existingUsername = snapshot.getString("username") ?: snapshot.getString("username_lower") ?: ""
                    if (existingUsername.isNotBlank()) {
                        val usernameLower = existingUsername.lowercase()
                        val usernameRef = firestore.collection("usernames").document(usernameLower)
                        val usernameSnap = usernameRef.get().await()
                        val usernameHasEmail = usernameSnap.exists() && (
                                usernameSnap.getString("email") != null ||
                                        usernameSnap.getString("email_lower") != null
                                )
                        if (!usernameHasEmail) {
                            firestore.runBatch { batch ->
                                batch.set(
                                    usernameRef,
                                    mapOf(
                                        "uid" to uid,
                                        "email" to emailLower,
                                        "email_lower" to emailLower
                                    )
                                )
                                batch.set(
                                    firestore.collection("emails").document(emailLower),
                                    mapOf("uid" to uid)
                                )
                            }.await()
                        }
                    }

                    // If caller indicates termsAccepted == true, update user doc (idempotent)
                    if (termsAccepted) {
                        val updates = hashMapOf<String, Any>(
                            "termsAccepted" to true,
                            "termsAcceptedAt" to FieldValue.serverTimestamp()
                        )
                        userDocRef.update(updates as Map<String, Any>).await()
                    }
                }

                val onboardingDone = userDocRef.get().await().getBoolean("onboardingDone") ?: false
                _uiState.value = LoginUiState.Success(onboardingDone)
            } catch (e: Exception) {
                Log.e("LoginVM", "Google login failed", e)
                _uiState.value = LoginUiState.Error("Google login failed: ${e.message ?: "unknown error"}")
            }
        }
    }
}

sealed class LoginUiState {
    object Idle : LoginUiState()
    object Loading : LoginUiState()
    data class Success(val onboardingDone: Boolean) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}
