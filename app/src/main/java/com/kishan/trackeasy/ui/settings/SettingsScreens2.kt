package com.kishan.trackeasy.ui.settings

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Helper to check if the current user signed in with Google (no password provider). */
private fun isGoogleOnlyUser(): Boolean {
        val user = FirebaseAuth.getInstance().currentUser ?: return false
        return user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } &&
                user.providerData.none { it.providerId == EmailAuthProvider.PROVIDER_ID }
}

@Composable
fun PasswordSheetContent(onDismiss: () -> Unit) {
        val auth = FirebaseAuth.getInstance()
        val coroutineScope = rememberCoroutineScope()
        val context = androidx.compose.ui.platform.LocalContext.current
        val isGoogleUser = remember { isGoogleOnlyUser() }

        var oldPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var oldPassVisible by remember { mutableStateOf(false) }
        var newPassVisible by remember { mutableStateOf(false) }
        var confirmPassVisible by remember { mutableStateOf(false) }
        var isLoading by remember { mutableStateOf(false) }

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
                if (isGoogleUser) {
                        Text(
                                "You signed in with Google. Set a password below to also enable email/password login.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                } else {
                        Text(
                                "Ensure your account is using a long, random password to stay secure.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                                value = oldPass,
                                onValueChange = { oldPass = it },
                                label = { Text("Current Password") },
                                singleLine = true,
                                visualTransformation =
                                        if (oldPassVisible) VisualTransformation.None
                                        else PasswordVisualTransformation(),
                                trailingIcon = {
                                        IconButton(
                                                onClick = { oldPassVisible = !oldPassVisible },
                                                enabled = !isLoading
                                        ) {
                                                Icon(
                                                        if (oldPassVisible) Icons.Default.Visibility
                                                        else Icons.Default.VisibilityOff,
                                                        contentDescription = "Toggle visibility"
                                                )
                                        }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isLoading,
                                shape = RoundedCornerShape(12.dp)
                        )
                }

                OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("New Password") },
                        singleLine = true,
                        visualTransformation =
                                if (newPassVisible) VisualTransformation.None
                                else PasswordVisualTransformation(),
                        trailingIcon = {
                                IconButton(
                                        onClick = { newPassVisible = !newPassVisible },
                                        enabled = !isLoading
                                ) {
                                        Icon(
                                                if (newPassVisible) Icons.Default.Visibility
                                                else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle visibility"
                                        )
                                }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Confirm New Password") },
                        singleLine = true,
                        visualTransformation =
                                if (confirmPassVisible) VisualTransformation.None
                                else PasswordVisualTransformation(),
                        trailingIcon = {
                                IconButton(
                                        onClick = { confirmPassVisible = !confirmPassVisible },
                                        enabled = !isLoading
                                ) {
                                        Icon(
                                                if (confirmPassVisible) Icons.Default.Visibility
                                                else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle visibility"
                                        )
                                }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        shape = RoundedCornerShape(12.dp)
                )

                if (!isGoogleUser) {
                        TextButton(
                                onClick = {
                                        val currentEmail = auth.currentUser?.email
                                        if (currentEmail.isNullOrEmpty()) {
                                                Toast.makeText(
                                                                context,
                                                                "No email found for this account",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        } else {
                                                auth.sendPasswordResetEmail(currentEmail)
                                                        .addOnSuccessListener {
                                                                Toast.makeText(
                                                                                context,
                                                                                "Password reset email sent",
                                                                                Toast.LENGTH_LONG
                                                                        )
                                                                        .show()
                                                        }
                                                        .addOnFailureListener {
                                                                Toast.makeText(
                                                                                context,
                                                                                "Failed: ${it.message}",
                                                                                Toast.LENGTH_SHORT
                                                                        )
                                                                        .show()
                                                        }
                                        }
                                },
                                enabled = !isLoading,
                                modifier = Modifier.align(Alignment.End)
                        ) { Text("Forgot Password?", style = MaterialTheme.typography.labelLarge) }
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
                                enabled = !isLoading
                        ) { Text("Cancel", fontSize = 16.sp) }

                        Button(
                                onClick = {
                                        if (isLoading) return@Button
                                        val user = auth.currentUser
                                        if (user != null && user.email != null) {
                                                val userEmail = user.email!!
                                                if (newPass != confirmPass) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Passwords do not match",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                        return@Button
                                                }
                                                if (newPass.length < 8 ||
                                                                !newPass.any { it.isUpperCase() } ||
                                                                !newPass.any { it.isDigit() }
                                                ) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Password must be 8+ chars, include uppercase & number",
                                                                        Toast.LENGTH_LONG
                                                                )
                                                                .show()
                                                        return@Button
                                                }
                                                isLoading = true
                                                coroutineScope.launch {
                                                        try {
                                                                if (isGoogleUser) {
                                                                        // Google user: just set the
                                                                        // password (link
                                                                        // email/password provider)
                                                                        val emailCredential =
                                                                                EmailAuthProvider
                                                                                        .getCredential(
                                                                                                userEmail,
                                                                                                newPass
                                                                                        )
                                                                        user.linkWithCredential(
                                                                                        emailCredential
                                                                                )
                                                                                .await()
                                                                        Log.d(
                                                                                "Settings",
                                                                                "Password set for Google user UID: ${user.uid}"
                                                                        )
                                                                        Toast.makeText(
                                                                                        context,
                                                                                        "Password set successfully! You can now login with email too.",
                                                                                        Toast.LENGTH_LONG
                                                                                )
                                                                                .show()
                                                                } else {
                                                                        // Email user:
                                                                        // reauthenticate with old
                                                                        // password first
                                                                        val credential =
                                                                                EmailAuthProvider
                                                                                        .getCredential(
                                                                                                userEmail,
                                                                                                oldPass
                                                                                        )
                                                                        user.reauthenticate(
                                                                                        credential
                                                                                )
                                                                                .await()
                                                                        user.updatePassword(newPass)
                                                                                .await()
                                                                        Log.d(
                                                                                "Settings",
                                                                                "Password updated for UID: ${user.uid}"
                                                                        )
                                                                        Toast.makeText(
                                                                                        context,
                                                                                        "Password updated successfully",
                                                                                        Toast.LENGTH_SHORT
                                                                                )
                                                                                .show()
                                                                }
                                                                onDismiss()
                                                        } catch (e: Exception) {
                                                                Log.e(
                                                                        "Settings",
                                                                        "Password update failed",
                                                                        e
                                                                )
                                                                val errorMsg =
                                                                        when {
                                                                                e.message?.contains(
                                                                                        "CREDENTIAL_TOO_OLD_LOGIN_AGAIN"
                                                                                ) == true ||
                                                                                        e.message
                                                                                                ?.contains(
                                                                                                        "incorrect"
                                                                                                ) ==
                                                                                                true ||
                                                                                        e.message
                                                                                                ?.contains(
                                                                                                        "invalid"
                                                                                                ) ==
                                                                                                true ||
                                                                                        e.message
                                                                                                ?.contains(
                                                                                                        "expired"
                                                                                                ) ==
                                                                                                true ->
                                                                                        "Incorrect current password. Please try again."
                                                                                e.message?.contains(
                                                                                        "PROVIDER_ALREADY_LINKED"
                                                                                ) == true ->
                                                                                        "You already have a password set. Use 'Forgot Password?' to reset it."
                                                                                else ->
                                                                                        "Failed: ${e.message}"
                                                                        }
                                                                Toast.makeText(
                                                                                context,
                                                                                errorMsg,
                                                                                Toast.LENGTH_SHORT
                                                                        )
                                                                        .show()
                                                        } finally {
                                                                isLoading = false
                                                        }
                                                }
                                        } else {
                                                Toast.makeText(
                                                                context,
                                                                "User session invalid. Please log in again.",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        }
                                },
                                modifier = Modifier.weight(1f).height(52.dp),
                                enabled =
                                        !isLoading &&
                                                newPass.isNotBlank() &&
                                                confirmPass.isNotBlank() &&
                                                (isGoogleUser || oldPass.isNotBlank()),
                                shape = RoundedCornerShape(14.dp)
                        ) {
                                if (isLoading) {
                                        CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                        )
                                } else {
                                        Text(
                                                if (isGoogleUser) "Set Password" else "Update",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                        )
                                }
                        }
                }
        }
}
