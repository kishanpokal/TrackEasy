package com.kishan.trackeasy.ui.settings

import com.kishan.trackeasy.auth.LoginActivity

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun DeleteAccountSheetContent(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val uid = auth.currentUser?.uid ?: ""
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var confirmText by remember { mutableStateOf("") }

    Column(
            modifier =
                    Modifier.fillMaxWidth()
                            .padding(
                                    bottom =
                                            WindowInsets.navigationBars
                                                    .asPaddingValues()
                                                    .calculateBottomPadding()
                            )
                            .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Warning icon
        Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
        ) {
            Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                        modifier =
                                Modifier.size(64.dp)
                                        .clip(CircleShape)
                                        .background(
                                                MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                                        ),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(
                            Icons.Outlined.DeleteForever,
                            contentDescription = "Delete account warning",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                        "Delete your account?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                )

                Text(
                        "This action is permanent and cannot be undone. All your data including expenses, budgets, goals, and settings will be permanently deleted.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                )
            }
        }

        // Warning info card
        Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
        ) {
            Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                        Icons.Outlined.Warning,
                        contentDescription = "Warning",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                        "Type \"DELETE\" below to confirm account deletion.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Confirmation text field
        OutlinedTextField(
                value = confirmText,
                onValueChange = { confirmText = it },
                label = { Text("Type DELETE to confirm") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading,
                isError = confirmText.isNotBlank() && confirmText.uppercase() != "DELETE",
                shape = RoundedCornerShape(12.dp)
        )

        // Buttons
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
                        if (isLoading || uid.isBlank()) return@Button
                        isLoading = true
                        coroutineScope.launch {
                            try {
                                // 1. Get username for cleanup
                                val userDoc = db.collection("users").document(uid).get().await()
                                val username = userDoc.getString("username_lower") ?: ""
                                val userEmail =
                                        userDoc.getString("email_lower")
                                                ?: userDoc.getString("email")?.lowercase() ?: ""

                                // 2. Delete user data from Firestore in batch
                                db
                                        .runBatch { batch ->
                                            // Delete user document
                                            batch.delete(db.collection("users").document(uid))

                                            // Delete username mapping
                                            if (username.isNotBlank()) {
                                                batch.delete(
                                                        db.collection("usernames")
                                                                .document(username)
                                                )
                                            }

                                            // Delete email mapping
                                            if (userEmail.isNotBlank()) {
                                                batch.delete(
                                                        db.collection("emails").document(userEmail)
                                                )
                                            }
                                        }
                                        .await()

                                // 3. Delete subcollections (transactions, budgets, goals)
                                deleteSubcollection(db, "users/$uid/transactions")
                                deleteSubcollection(db, "users/$uid/budgets")
                                deleteSubcollection(db, "users/$uid/goals")
                                deleteSubcollection(db, "users/$uid/recurring")

                                // 4. Delete Firebase Auth user
                                auth.currentUser?.delete()?.await()

                                Log.d("Settings", "Account deleted for UID: $uid")

                                Toast.makeText(
                                                context,
                                                "Account deleted successfully",
                                                Toast.LENGTH_LONG
                                        )
                                        .show()

                                // 5. Navigate to login
                                val intent =
                                        Intent(context, LoginActivity::class.java).apply {
                                            flags =
                                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                                        }
                                context.startActivity(intent)
                                (context as? Activity)?.finish()
                            } catch (e: Exception) {
                                Log.e("Settings", "Account deletion failed", e)
                                val errorMsg =
                                        when {
                                            e.message?.contains("CREDENTIAL_TOO_OLD") == true ||
                                                    e.message?.contains("requires-recent-login") ==
                                                            true ->
                                                    "Please log out and log back in, then try again."
                                            else -> "Failed: ${e.message}"
                                        }
                                Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                                isLoading = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled = !isLoading && confirmText.uppercase() == "DELETE",
                    shape = RoundedCornerShape(14.dp),
                    colors =
                            ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                            )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onError,
                            strokeWidth = 2.dp
                    )
                } else {
                    Text("Delete Account", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Helper to delete all documents in a Firestore subcollection. */
private suspend fun deleteSubcollection(db: FirebaseFirestore, path: String) {
    try {
        val docs = db.collection(path).get().await()
        for (doc in docs) {
            doc.reference.delete().await()
        }
    } catch (e: Exception) {
        Log.w("Settings", "Failed to delete subcollection $path: ${e.message}")
    }
}
