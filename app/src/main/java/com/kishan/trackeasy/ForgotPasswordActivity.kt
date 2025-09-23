package com.kishan.trackeasy

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class ForgotPasswordActivity : ComponentActivity() {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = android.graphics.Color.BLACK
        window.statusBarColor = android.graphics.Color.TRANSPARENT

        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        setContent {
            TrackEasyTheme(dynamicColor = false) {
                ForgotPasswordScreen(
                    auth = auth,
                    db = db,
                    onBack = {
                        startActivity(Intent(this@ForgotPasswordActivity, LoginActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }
}

fun maskEmail(email: String): String {
    val parts = email.split("@")
    if (parts.size != 2) return email
    val name = parts[0]
    val domain = parts[1]
    val visibleStart = name.take(3)
    val visibleEnd = if (name.length > 6) name.takeLast(3) else ""
    val masked = "*".repeat((name.length - visibleStart.length - visibleEnd.length).coerceAtLeast(0))
    return "$visibleStart$masked$visibleEnd@$domain"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit
) {
    var identifier by remember { mutableStateOf("") }
    var resolvedEmail by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var accountFound by remember { mutableStateOf(false) }
    var sendingReset by remember { mutableStateOf(false) }
    var resetSent by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val colorScheme = MaterialTheme.colorScheme

    // Entrance animation
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, animationSpec = tween(800, easing = FastOutSlowInEasing)) }

    // Sending animation
    val sendingScale = remember { Animatable(1f) }
    val sendingAlpha = remember { Animatable(1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .alpha(alpha.value),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.wallet_logo),
                contentDescription = "Logo",
                modifier = Modifier.size(90.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text("TrackEasy", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Reset Your Password", fontSize = 18.sp, color = colorScheme.onBackground.copy(alpha = 0.8f))
            Spacer(Modifier.height(40.dp))

            OutlinedTextField(
                value = identifier,
                onValueChange = { identifier = it },
                label = { Text("Username or Email") },
                leadingIcon = { Icon(Icons.Default.AccountCircle, null) },
                enabled = !accountFound && !isLoading,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(32.dp))

            if (!accountFound) {
                Button(
                    onClick = {
                        val inputRaw = identifier.trim()
                        if (inputRaw.isBlank()) {
                            Toast.makeText(context, "Enter username or email", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        isLoading = true
                        scope.launch {
                            try {
                                var foundEmail: String? = null
                                val inputLower = inputRaw.lowercase()

                                if (inputRaw.contains("@")) {
                                    // direct email path: normalize + verify exists in Firebase Auth
                                    val cleaned = java.text.Normalizer.normalize(inputRaw.trim(), java.text.Normalizer.Form.NFKC)
                                        .replace("\uFEFF", "")
                                        .replace("\u200B", "")
                                        .replace(Regex("\\s+"), "")
                                        .lowercase()
                                    Log.d("ForgotPass", "User entered email (cleaned): $cleaned")

                                    try {
                                        val methods = auth.fetchSignInMethodsForEmail(cleaned).await().signInMethods
                                        if (!methods.isNullOrEmpty()) {
                                            foundEmail = cleaned
                                            Log.d("ForgotPass", "Email exists in Auth: $foundEmail")
                                        } else {
                                            Log.d("ForgotPass", "Email NOT registered in Auth: $cleaned")
                                            // Fallback: attempt direct send to detect acceptance
                                            try {
                                                auth.sendPasswordResetEmail(cleaned).await()
                                                // If no exception, treat as success
                                                foundEmail = cleaned
                                                Log.d("ForgotPass", "Fallback sendPasswordResetEmail succeeded for $cleaned")
                                                Toast.makeText(context, "Reset link sent to $cleaned", Toast.LENGTH_LONG).show()
                                                // Optionally finish or show success UI
                                            } catch (sendEx: Exception) {
                                                Log.w("ForgotPass", "Fallback sendPasswordResetEmail failed for $cleaned", sendEx)
                                                Toast.makeText(context, "No account found with that email", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    } catch (e: Exception) {
                                        Log.w("ForgotPass", "fetchSignInMethodsForEmail failed for $cleaned", e)
                                        Toast.makeText(context, "Invalid email or lookup failed", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    // username path — ROBUST HANDLING
                                    val usernameLower = inputLower
                                    Log.d("ForgotPass", "User entered username: $usernameLower — reading /usernames/$usernameLower")
                                    try {
                                        val usernameDocRef = db.collection("usernames").document(usernameLower)
                                        val usernameDoc = usernameDocRef.get().await()

                                        if (!usernameDoc.exists()) {
                                            Log.d("ForgotPass", "/usernames/$usernameLower DOES NOT exist")
                                            Toast.makeText(context, "No account found with that username", Toast.LENGTH_LONG).show()
                                        } else {
                                            // helper to normalize possible email strings
                                            fun normalizeEmailCandidate(raw: String?): String? {
                                                if (raw.isNullOrBlank()) return null
                                                val cleaned = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
                                                    .replace("\uFEFF", "") // BOM
                                                    .replace("\u200B", "") // zero-width space
                                                    .trim()
                                                    .lowercase()
                                                return if (cleaned.isBlank()) null else cleaned
                                            }

                                            var emailFromUsernameDoc: String? =
                                                normalizeEmailCandidate(usernameDoc.getString("email"))
                                                    ?: normalizeEmailCandidate(usernameDoc.getString("email_lower"))
                                                    ?: normalizeEmailCandidate(usernameDoc.getString("emailLower"))
                                                    ?: normalizeEmailCandidate(usernameDoc.getString("emailLowerCase"))

                                            // If no email in username doc, try to auto-fix using users/{uid}
                                            if (emailFromUsernameDoc.isNullOrBlank()) {
                                                val uid = usernameDoc.getString("uid")
                                                Log.d("ForgotPass", "username doc email missing, uid='$uid'")
                                                if (!uid.isNullOrBlank()) {
                                                    try {
                                                        val userSnap = db.collection("users").document(uid).get().await()
                                                        if (userSnap.exists()) {
                                                            val emailFix = normalizeEmailCandidate(userSnap.getString("email"))
                                                                ?: normalizeEmailCandidate(userSnap.getString("email_lower"))
                                                            if (!emailFix.isNullOrBlank()) {
                                                                // write back to username doc (merge) so future lookups are fast
                                                                usernameDocRef.set(
                                                                    mapOf("email" to emailFix, "email_lower" to emailFix),
                                                                    SetOptions.merge()
                                                                ).await()
                                                                emailFromUsernameDoc = emailFix
                                                                Log.d("ForgotPass", "Auto-fixed /usernames/$usernameLower -> $emailFix")
                                                            } else {
                                                                Log.w("ForgotPass", "users/$uid has no email/email_lower to fix username mapping")
                                                            }
                                                        } else {
                                                            Log.w("ForgotPass", "users/$uid does not exist for auto-fix")
                                                        }
                                                    } catch (e: Exception) {
                                                        Log.w("ForgotPass", "Auto-fix attempt failed for $usernameLower: ${e.message}")
                                                    }
                                                } else {
                                                    Log.w("ForgotPass", "/usernames/$usernameLower has no uid field for auto-fix")
                                                }
                                            } else {
                                                Log.d("ForgotPass", "Found email in username doc: $emailFromUsernameDoc")
                                            }

                                            if (emailFromUsernameDoc.isNullOrBlank()) {
                                                Log.w("ForgotPass", "/usernames/$usernameLower has no email field after auto-fix attempt")
                                                Toast.makeText(context, "This username has no public email mapping. Try logging in with email.", Toast.LENGTH_LONG).show()
                                            } else {
                                                val candidate = emailFromUsernameDoc.trim().lowercase()
                                                // verify that the email actually exists in Auth
                                                val methods = try { auth.fetchSignInMethodsForEmail(candidate).await().signInMethods } catch (e: Exception) { null }
                                                if (!methods.isNullOrEmpty()) {
                                                    foundEmail = candidate
                                                    Log.d("ForgotPass", "Username->email exists and registered in Auth: $foundEmail")
                                                } else {
                                                    Log.w("ForgotPass", "fetchSignInMethodsForEmail returned empty for $candidate")
                                                    // Final fallback: try sending reset email directly
                                                    try {
                                                        auth.sendPasswordResetEmail(candidate).await()
                                                        Log.d("ForgotPass", "Fallback sendPasswordResetEmail succeeded for $candidate")
                                                        foundEmail = candidate
                                                        Toast.makeText(context, "Reset link sent to $candidate", Toast.LENGTH_LONG).show()
                                                    } catch (sendEx: Exception) {
                                                        Log.w("ForgotPass", "Fallback sendPasswordResetEmail failed for $candidate: ${sendEx.message}")
                                                        Toast.makeText(context, "Account found but email not registered (data mismatch).", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            }
                                        }
                                    } catch (e: Exception) {
                                        Log.e("ForgotPass", "Error reading /usernames/$usernameLower", e)
                                        Toast.makeText(context, "Lookup failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }

                                if (!foundEmail.isNullOrBlank()) {
                                    resolvedEmail = foundEmail
                                    accountFound = true
                                }
                            } catch (e: Exception) {
                                Log.e("ForgotPass", "Lookup flow failed", e)
                                Toast.makeText(context, "Lookup failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isLoading = false
                            }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                    } else {
                        Text("Find Account", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = colorScheme.primaryContainer.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Email, null, tint = colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text("Send reset link to:", fontWeight = FontWeight.Medium)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(maskEmail(resolvedEmail), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(32.dp))

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Button(
                        onClick = {
                            sendingReset = true
                            scope.launch {
                                sendingScale.animateTo(0.95f, tween(100))
                                sendingScale.animateTo(1f, tween(100))

                                try {
                                    auth.sendPasswordResetEmail(resolvedEmail).await()
                                    resetSent = true
                                    sendingAlpha.animateTo(0f, tween(600))
                                    delay(300)
                                    Toast.makeText(context, "Reset link sent to $resolvedEmail", Toast.LENGTH_LONG).show()
                                    delay(1500)
                                    onBack()
                                } catch (e: Exception) {
                                    sendingReset = false
                                    Log.e("ForgotPass", "sendPasswordResetEmail failed", e)
                                    Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !sendingReset && !resetSent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .scale(sendingScale.value)
                            .alpha(sendingAlpha.value),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (sendingReset) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Sending Reset Link...", fontWeight = FontWeight.Medium)
                            }
                        } else {
                            Text("Send Password Reset Email", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (resetSent) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(64.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("Reset Link Sent!", color = Color(0xFF4CAF50), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(40.dp))
            }

            TextButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Back to Login", color = colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
