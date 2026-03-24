package com.kishan.trackeasy.profile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class EditProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var userTheme by remember { mutableStateOf("light") }

            // Load theme from Firestore
            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(uid)
                        .get()
                        .addOnSuccessListener { doc ->
                            userTheme = doc.getString("theme") ?: "light"
                        }
                }
            }

            TrackEasyTheme(
                themeMode = when (userTheme ) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT },
                content = {
                    EditProfileScreen()
                },
            )

        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen() {
    val context = LocalContext.current
    val auth = FirebaseAuth.getInstance()
    val uid = auth.currentUser?.uid ?: ""
    val db = FirebaseFirestore.getInstance()
    val coroutineScope = rememberCoroutineScope()

    var username by remember { mutableStateOf("") }
    var originalUsername by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    // Load current user info
    LaunchedEffect(uid) {
        if (uid.isNotEmpty()) {
            try {
                val doc = db.collection("users").document(uid).get().await()
                username = doc.getString("username") ?: ""
                originalUsername = doc.getString("username") ?: ""
                email = doc.getString("email") ?: ""
            } catch (_: Exception) {}
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Edit Profile") },
                navigationIcon = {
                    IconButton(onClick = {
                        context.startActivity(Intent(context, ProfileActivity::class.java))
                        (context as? Activity)?.finish()
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.Top
        ) {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = email,
                onValueChange = {},
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth(),
                enabled = false,
                readOnly = true
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    if (uid.isNotEmpty() && !isSaving) {
                        val trimmed = username.trim()
                        if (trimmed.length < 3) {
                            Toast.makeText(context, "Username must be at least 3 characters", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        isSaving = true
                        coroutineScope.launch {
                            try {
                                val oldLower = originalUsername.trim().lowercase()
                                val newLower = trimmed.lowercase()
                                val userEmail = auth.currentUser?.email ?: email

                                // Atomic batch: update user doc + usernames lookup
                                db.runBatch { batch ->
                                    // Update users/{uid}: username + username_lower
                                    batch.update(
                                        db.collection("users").document(uid),
                                        mapOf(
                                            "username" to trimmed,
                                            "username_lower" to newLower
                                        )
                                    )

                                    // If username actually changed, update lookup table
                                    if (oldLower != newLower) {
                                        // Delete old usernames/ entry
                                        batch.delete(
                                            db.collection("usernames").document(oldLower)
                                        )
                                        // Create new usernames/ entry
                                        batch.set(
                                            db.collection("usernames").document(newLower),
                                            mapOf(
                                                "uid" to uid,
                                                "email" to userEmail,
                                                "email_lower" to userEmail.lowercase()
                                            )
                                        )
                                    }
                                }.await()

                                Toast.makeText(context, "Profile updated", Toast.LENGTH_SHORT).show()
                                context.startActivity(Intent(context, ProfileActivity::class.java))
                                (context as? Activity)?.finish()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isSaving = false
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = !isSaving
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Save Changes", fontSize = 18.sp)
                }
            }
        }
    }
}
