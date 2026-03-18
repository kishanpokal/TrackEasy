package com.kishan.trackeasy.auth

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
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

        // Edge-to-edge + Dark system bars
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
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
    val keyboardController = LocalSoftwareKeyboardController.current
    val colorScheme = MaterialTheme.colorScheme

    // Entrance Animations State
    var startAnimations by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(100)
        startAnimations = true
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        val maxWidth = maxWidth
        val isTablet = maxWidth > 600.dp

        // Subtle animated background shapes
        ForgotPassAnimatedBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isTablet) Arrangement.Center else Arrangement.Top
        ) {
            // Adaptive Container
            val containerModifier = if (isTablet) {
                Modifier
                    .width(480.dp)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(colorScheme.surface.copy(alpha = 0.95f))
                    .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                    .padding(32.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 48.dp)
            }

            AnimatedContent(
                targetState = resetSent,
                transitionSpec = {
                    fadeIn(animationSpec = tween(600)) togetherWith fadeOut(animationSpec = tween(300))
                }, label = "Reset State Transition",
                modifier = containerModifier
            ) { isSent ->
                if (isSent) {
                    // --- SUCCESS SCREEN ---
                    ResetSuccessContent(email = resolvedEmail, onBack = onBack)
                } else {
                    // --- RECOVERY FORM ---
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {

                        // 1. Header Section
                        ForgotPassStaggeredEntry(visible = startAnimations, delay = 100) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(
                                    modifier = Modifier.size(72.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    color = colorScheme.primaryContainer
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LockReset,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier
                                            .padding(16.dp)
                                            .fillMaxSize()
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = "Reset Password",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface // EXPLICIT COLOR FIX FOR DARK THEME
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (accountFound) "Account found! We'll send a recovery link." else "Enter your username or email to recover your account.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }

                        Spacer(Modifier.height(40.dp))

                        // 2. Input / Found Card Section
                        ForgotPassStaggeredEntry(visible = startAnimations, delay = 200) {
                            AnimatedContent(
                                targetState = accountFound,
                                transitionSpec = {
                                    (slideInHorizontally { width -> width } + fadeIn()).togetherWith(slideOutHorizontally { width -> -width } + fadeOut())
                                }, label = "Account Found Transition"
                            ) { found ->
                                if (!found) {
                                    OutlinedTextField(
                                        value = identifier,
                                        onValueChange = { identifier = it },
                                        label = { Text("Username or Email") },
                                        leadingIcon = { Icon(Icons.Default.AccountCircle, null, tint = colorScheme.primary) },
                                        enabled = !isLoading,
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = {
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                        }),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = colorScheme.primaryContainer.copy(alpha = 0.4f)),
                                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.2f))
                                    ) {
                                        Column(modifier = Modifier.padding(20.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colorScheme.primary.copy(alpha = 0.2f),
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(Icons.Default.Email, null, tint = colorScheme.primary, modifier = Modifier.padding(8.dp))
                                                }
                                                Spacer(Modifier.width(16.dp))
                                                Column {
                                                    Text("Send reset link to:", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                                                    Text(maskEmail(resolvedEmail), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(32.dp))

                        // 3. Action Buttons Section
                        ForgotPassStaggeredEntry(visible = startAnimations, delay = 300) {
                            if (!accountFound) {
                                Button(
                                    onClick = {
                                        val inputRaw = identifier.trim()
                                        if (inputRaw.isBlank()) {
                                            Toast.makeText(context, "Enter username or email", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        keyboardController?.hide()
                                        isLoading = true

                                        // --- PRESERVED ROBUST FIREBASE LOOKUP LOGIC ---
                                        scope.launch {
                                            try {
                                                var foundEmail: String? = null
                                                val inputLower = inputRaw.lowercase()

                                                if (inputRaw.contains("@")) {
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
                                                            try {
                                                                auth.sendPasswordResetEmail(cleaned).await()
                                                                foundEmail = cleaned
                                                                Log.d("ForgotPass", "Fallback sendPasswordResetEmail succeeded for $cleaned")
                                                                Toast.makeText(context, "Reset link sent to $cleaned", Toast.LENGTH_LONG).show()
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
                                                    val usernameLower = inputLower
                                                    Log.d("ForgotPass", "User entered username: $usernameLower — reading /usernames/$usernameLower")
                                                    try {
                                                        val usernameDocRef = db.collection("usernames").document(usernameLower)
                                                        val usernameDoc = usernameDocRef.get().await()

                                                        if (!usernameDoc.exists()) {
                                                            Log.d("ForgotPass", "/usernames/$usernameLower DOES NOT exist")
                                                            Toast.makeText(context, "No account found with that username", Toast.LENGTH_LONG).show()
                                                        } else {
                                                            fun normalizeEmailCandidate(raw: String?): String? {
                                                                if (raw.isNullOrBlank()) return null
                                                                val cleaned = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
                                                                    .replace("\uFEFF", "")
                                                                    .replace("\u200B", "")
                                                                    .trim()
                                                                    .lowercase()
                                                                return if (cleaned.isBlank()) null else cleaned
                                                            }

                                                            var emailFromUsernameDoc: String? =
                                                                normalizeEmailCandidate(usernameDoc.getString("email"))
                                                                    ?: normalizeEmailCandidate(usernameDoc.getString("email_lower"))
                                                                    ?: normalizeEmailCandidate(usernameDoc.getString("emailLower"))
                                                                    ?: normalizeEmailCandidate(usernameDoc.getString("emailLowerCase"))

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
                                                                val methods = try { auth.fetchSignInMethodsForEmail(candidate).await().signInMethods } catch (e: Exception) { null }
                                                                if (!methods.isNullOrEmpty()) {
                                                                    foundEmail = candidate
                                                                    Log.d("ForgotPass", "Username->email exists and registered in Auth: $foundEmail")
                                                                } else {
                                                                    Log.w("ForgotPass", "fetchSignInMethodsForEmail returned empty for $candidate")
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
                                        // --- END PRESERVED FIREBASE LOGIC ---
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier.fillMaxWidth().height(56.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(color = colorScheme.onPrimary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Find Account", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colorScheme.onPrimary)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        sendingReset = true
                                        scope.launch {
                                            try {
                                                auth.sendPasswordResetEmail(resolvedEmail).await()
                                                resetSent = true
                                            } catch (e: Exception) {
                                                sendingReset = false
                                                Log.e("ForgotPass", "sendPasswordResetEmail failed", e)
                                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !sendingReset,
                                    modifier = Modifier.fillMaxWidth().height(56.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    if (sendingReset) {
                                        CircularProgressIndicator(color = colorScheme.onPrimary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Text("Sending...", fontWeight = FontWeight.Medium, color = colorScheme.onPrimary)
                                    } else {
                                        Text("Send Reset Email", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colorScheme.onPrimary)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))

                        // 4. Footer Section
                        ForgotPassStaggeredEntry(visible = startAnimations, delay = 400) {
                            TextButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Back to Login", color = colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResetSuccessContent(email: String, onBack: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition()
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(250.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = 0.1f))
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val checkScale = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                checkScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 200f)
                )
            }

            Icon(
                imageVector = Icons.Default.MarkEmailRead,
                contentDescription = "Success",
                tint = Color(0xFF4CAF50),
                modifier = Modifier
                    .size(100.dp)
                    .scale(checkScale.value)
            )

            Spacer(modifier = Modifier.height(32.dp))

            var textVisible by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(400)
                textVisible = true
            }

            AnimatedVisibility(
                visible = textVisible,
                enter = fadeIn(tween(800)) + slideInVertically(tween(600))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Reset Link Sent!",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface // EXPLICIT COLOR FIX
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Check your inbox to recover",
                        fontSize = 14.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = maskEmail(email),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface // EXPLICIT COLOR FIX
                    )

                    Spacer(Modifier.height(48.dp))

                    Button(
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(0.8f).height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Return to Login", fontWeight = FontWeight.Bold, color = colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ForgotPassStaggeredEntry(
    visible: Boolean,
    delay: Int,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { 40 },
            animationSpec = tween(durationMillis = 600, delayMillis = delay, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 600, delayMillis = delay))
    ) {
        content()
    }
}

@Composable
private fun ForgotPassAnimatedBackground() {
    val infiniteTransition = rememberInfiniteTransition()
    val color1 by infiniteTransition.animateColor(
        initialValue = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
        targetValue = MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f),
        animationSpec = infiniteRepeatable(tween(5500), RepeatMode.Reverse)
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(listOf(color1, Color.Transparent)),
            radius = size.maxDimension * 0.7f,
            center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.1f) // Placed top-center
        )
    }
}