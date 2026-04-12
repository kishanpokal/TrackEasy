package com.kishan.trackeasy.ui.settings

import com.kishan.trackeasy.auth.LoginActivity

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Helper to check if the current user signed in with Google (no password provider). */
private fun isGoogleOnlyUser(): Boolean {
    val user = FirebaseAuth.getInstance().currentUser ?: return false
    return user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } &&
            user.providerData.none { it.providerId == EmailAuthProvider.PROVIDER_ID }
}

@Composable
fun EmailSheetContent(currentEmail: String, onDismiss: () -> Unit) {
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val uid = auth.currentUser?.uid ?: ""
    val coroutineScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val isGoogleUser = remember { isGoogleOnlyUser() }

    var newEmail by remember { mutableStateOf("") }
    var reauthPassword by remember { mutableStateOf("") }
    var reauthPasswordVisible by remember { mutableStateOf(false) }
    var emailAvailable by remember { mutableStateOf(true) }
    var checkingEmail by remember { mutableStateOf(false) }
    var emailLoading by remember { mutableStateOf(false) }
    var showVerifyDialog by remember { mutableStateOf(false) }

    if (showVerifyDialog) {
        AlertDialog(
                onDismissRequest = { showVerifyDialog = false },
                title = { Text("Verify Current Email") },
                text = {
                    Text(
                            "We've sent a verification link to $currentEmail. Please verify before changing your email address."
                    )
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showVerifyDialog = false }) { Text("Close") }
                }
        )
        LaunchedEffect(Unit) {
            auth.currentUser?.sendEmailVerification()
            Toast.makeText(context, "Verification sent to $currentEmail", Toast.LENGTH_SHORT).show()
            repeat(10) {
                delay(3000)
                auth.currentUser?.reload()?.addOnSuccessListener {
                    if (auth.currentUser?.isEmailVerified == true) {
                        showVerifyDialog = false
                        Toast.makeText(
                                        context,
                                        "Verified! You can now change email.",
                                        Toast.LENGTH_SHORT
                                )
                                .show()
                    }
                }
            }
            if (showVerifyDialog)
                    Toast.makeText(context, "Timeout. Try again later.", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
            modifier =
                    Modifier.fillMaxWidth()
                            .padding(
                                    bottom =
                                            WindowInsets.navigationBars
                                                    .asPaddingValues()
                                                    .calculateBottomPadding()
                            )
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
                value = currentEmail,
                onValueChange = {},
                label = { Text("Current Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = false,
                shape = RoundedCornerShape(12.dp),
                colors =
                        OutlinedTextFieldDefaults.colors(
                                disabledBorderColor =
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                disabledTextColor =
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
        )

        OutlinedTextField(
                value = newEmail,
                onValueChange = { newValue ->
                    newEmail = newValue
                    if (newEmail.isNotBlank() &&
                                    newEmail.trim().lowercase(Locale.ROOT) !=
                                            currentEmail.lowercase(Locale.ROOT)
                    ) {
                        checkingEmail = true
                        coroutineScope.launch {
                            try {
                                val trimmed = newEmail.trim()
                                val methods =
                                        auth.fetchSignInMethodsForEmail(trimmed)
                                                .await()
                                                .signInMethods
                                emailAvailable = methods.isNullOrEmpty()
                            } catch (e: Exception) {
                                Log.e("Settings", "Email check failed", e)
                                emailAvailable = false
                            }
                            checkingEmail = false
                        }
                    } else {
                        emailAvailable = true
                    }
                },
                label = { Text("New Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !emailLoading,
                isError = !emailAvailable,
                supportingText = {
                    if (checkingEmail) {
                        Text("Checking availability...", color = MaterialTheme.colorScheme.primary)
                    } else if (!emailAvailable) {
                        Text("Email is already in use", color = MaterialTheme.colorScheme.error)
                    }
                },
                shape = RoundedCornerShape(12.dp)
        )

        // Only show password field for non-Google users
        if (!isGoogleUser) {
            OutlinedTextField(
                    value = reauthPassword,
                    onValueChange = { reauthPassword = it },
                    label = { Text("Current Password") },
                    singleLine = true,
                    visualTransformation =
                            if (reauthPasswordVisible) VisualTransformation.None
                            else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                                onClick = { reauthPasswordVisible = !reauthPasswordVisible },
                                enabled = !emailLoading
                        ) {
                            Icon(
                                    if (reauthPasswordVisible) Icons.Default.Visibility
                                    else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !emailLoading,
                    shape = RoundedCornerShape(12.dp)
            )
        }

        Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                        if (isGoogleUser)
                                "A verification email will be sent to your new address (check spam/junk). You will be logged out and need to sign in again."
                        else
                                "You will be logged out after verification is sent. Check your new email and spam folder, then login with the new address.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !emailLoading
            ) { Text("Cancel", fontSize = 16.sp) }

            Button(
                    onClick = {
                        if (emailLoading || !emailAvailable || newEmail.isBlank()) {
                            Toast.makeText(
                                            context,
                                            "Invalid input or email taken",
                                            Toast.LENGTH_SHORT
                                    )
                                    .show()
                            return@Button
                        }
                        if (!isGoogleUser && reauthPassword.isBlank()) {
                            Toast.makeText(
                                            context,
                                            "Please enter your current password",
                                            Toast.LENGTH_SHORT
                                    )
                                    .show()
                            return@Button
                        }
                        val user = auth.currentUser ?: return@Button
                        val trimmedEmail = newEmail.trim()

                        emailLoading = true
                        coroutineScope.launch {
                            try {
                                if (!isGoogleUser) {
                                    // Email/password user: reauthenticate with password
                                    val credential =
                                            EmailAuthProvider.getCredential(
                                                    user.email ?: currentEmail,
                                                    reauthPassword
                                            )
                                    user.reauthenticate(credential).await()
                                    Log.d("Settings", "Reauth successful")

                                    if (!user.isEmailVerified) {
                                        showVerifyDialog = true
                                        emailLoading = false
                                        return@launch
                                    }
                                }
                                // Google user doesn't need reauthentication for this flow

                                user.verifyBeforeUpdateEmail(trimmedEmail).await()
                                Log.d("Settings", "Verification sent to new email: $trimmedEmail")

                                val pendingEmailUpdate =
                                        hashMapOf<String, Any>("pending_email" to trimmedEmail)
                                db.collection("users")
                                        .document(uid)
                                        .update(pendingEmailUpdate)
                                        .await()
                                Log.d("Settings", "Pending email stored")

                                emailLoading = false

                                Toast.makeText(
                                                context,
                                                "Verification sent to $trimmedEmail. Check your inbox and spam folder, then login with new address.",
                                                Toast.LENGTH_LONG
                                        )
                                        .show()

                                auth.signOut()
                                val intent =
                                        Intent(context, LoginActivity::class.java).apply {
                                            flags =
                                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                                        }
                                context.startActivity(intent)
                                (context as? Activity)?.finish()
                            } catch (e: Exception) {
                                Log.e("Settings", "Email update failed", e)
                                val errorMsg =
                                        when {
                                            e.message?.contains("CREDENTIAL_TOO_OLD_LOGIN_AGAIN") ==
                                                    true ||
                                                    e.message?.contains("incorrect") == true ||
                                                    e.message?.contains("invalid") == true ->
                                                    "Incorrect password. Please try again."
                                            else -> "Failed: ${e.message}"
                                        }
                                Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                                emailLoading = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled =
                            !emailLoading &&
                                    emailAvailable &&
                                    newEmail.isNotBlank() &&
                                    (isGoogleUser || reauthPassword.isNotBlank()),
                    shape = RoundedCornerShape(14.dp)
            ) {
                if (emailLoading) {
                    CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                    )
                } else {
                    Text("Send Verification", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
