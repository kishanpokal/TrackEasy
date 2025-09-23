package com.kishan.trackeasy

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.content.Context
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.kishan.trackeasy.models.Country
import com.kishan.trackeasy.ui.CountryDropdown
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import com.kishan.trackeasy.utils.loadCountriesFromAssets
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.Serializable
import java.util.Locale

// Simple UserData class for passing to EditOnboardingActivity
// Remove if you already have one defined elsewhere

class SettingsActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // FULL IMMERSIVE MODE: Hide status bar + navigation bar (swipe to reveal)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(
                themeMode = themeMode,
                content = {
                    SettingsScreen(themeViewModel = themeViewModel)
                },
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        } catch (e: Exception) {
            Log.w("SettingsActivity", "Failed to restore system bars", e)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(themeViewModel: ThemeViewModel) {
    val context = LocalContext.current
    val auth = FirebaseAuth.getInstance()
    val uid = auth.currentUser?.uid ?: ""
    val db = FirebaseFirestore.getInstance()
    val coroutineScope = rememberCoroutineScope()

    var username by remember { mutableStateOf("User") }
    var email by remember { mutableStateOf(auth.currentUser?.email ?: "Not set") }
    var country by remember { mutableStateOf("Not set") }
    var currency by remember { mutableStateOf("INR") }
    val countries = remember { loadCountriesFromAssets(context) }
    var selectedCountry by remember { mutableStateOf<Country?>(null) }

    var isVisible by remember { mutableStateOf(false) }
    val animatedFloat by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(500)
    )

    var currencyDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var inputDialog by remember { mutableStateOf(false) }
    var emailDialog by remember { mutableStateOf(false) }
    var passwordDialog by remember { mutableStateOf(false) }
    var logoutDialog by remember { mutableStateOf(false) }
    var verifyDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    // Load user info
    LaunchedEffect(uid) {
        if (uid.isNotEmpty()) {
            try {
                val doc = db.collection("users").document(uid).get().await()
                val docEmail = doc.getString("email") ?: auth.currentUser?.email ?: "Not set"
                val pending = doc.getString("pending_email")
                val currentEmail = auth.currentUser?.email ?: ""
                username = doc.getString("username") ?: "User"
                country = doc.getString("country") ?: "Not set"
                currency = doc.getString("currency") ?: "INR"
                email = docEmail

                // Check for pending email finalization
                if (!pending.isNullOrEmpty() && pending == currentEmail && currentEmail != docEmail) {
                    handleEmailFinalization(auth.currentUser!!, currentEmail, docEmail, context)
                    val updatedDoc = db.collection("users").document(uid).get().await()
                    email = updatedDoc.getString("email") ?: currentEmail
                    Toast.makeText(context, "Email updated to $currentEmail. Welcome back!", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Log.e("Settings", "Failed to load user data", e)
                Toast.makeText(context, "Failed to load settings: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        delay(100)
        isVisible = true
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Settings", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text("Manage your account", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { (context as? Activity)?.finish() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null,
                            tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.95f)
                        )
                    )
                )
                .padding(bottom = padding.calculateBottomPadding() + 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(horizontal = 16.dp)
                    .alpha(animatedFloat),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(Modifier.height(8.dp))

                ProfileHeaderCard(username, email,
                    modifier = Modifier.scale(animatedFloat).animateContentSize())

                SectionHeader("Account Settings", Icons.Outlined.AccountCircle)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EnhancedSettingCard(Icons.Outlined.Person, "Username", username) { inputDialog = true }
                    EnhancedSettingCard(Icons.Outlined.Email, "Email Address", email) { emailDialog = true }
                    EnhancedSettingCard(Icons.Outlined.Lock, "Password", "••••••••") { passwordDialog = true }

                    // Edit Wallet & Profile — Opens EditOnboardingActivity with full user data
                    EnhancedSettingCard(
                        icon = Icons.Outlined.Info,
                        label = "Edit Wallet & Profile",
                        value = "Open Edit Onboarding"
                    ) {
                        if (uid.isBlank()) {
                            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                            return@EnhancedSettingCard
                        }

                        isLoading = true
                        coroutineScope.launch {
                            try {
                                val snap = db.collection("users").document(uid).get().await()
                                val doc = snap.data ?: emptyMap<String, Any>()

                                val nickname = doc["nickname"] as? String ?: ""
                                val tagline = doc["tagline"] as? String ?: ""
                                val walletName = doc["walletName"] as? String ?: ""
                                val walletColor = doc["walletColor"] as? String ?: "#FFFFFF"
                                val totalSalary = doc["totalSalary"]?.toString() ?: "0"
                                val startingBalance = doc["startingBalance"]?.toString() ?: "0"
                                val currency = doc["currency"] as? String ?: ""
                                val theme = doc["theme"] as? String ?: "light"
                                val country = doc["country"] as? String ?: ""
                                val phone = doc["phone"] as? String ?: ""
                                val notificationsEnabled = doc["notificationsEnabled"] as? Boolean ?: true

                                val salaryRaw = doc["salary"]
                                val salaryMap: Map<String, String> = when (salaryRaw) {
                                    is Map<*, *> -> salaryRaw.mapNotNull { e ->
                                        val k = e.key?.toString()
                                        val v = e.value?.toString() ?: ""
                                        if (k != null) k to v else null
                                    }.toMap()
                                    else -> emptyMap()
                                }

                                val userData = UserData(
                                    nickname = nickname,
                                    tagline = tagline,
                                    walletName = walletName,
                                    walletColor = walletColor,
                                    salary = salaryMap,
                                    totalSalary = totalSalary,
                                    startingBalance = startingBalance,
                                    currency = currency,
                                    theme = theme,
                                    country = country,
                                    phone = phone,
                                    notificationsEnabled = notificationsEnabled
                                )

                                val intent = Intent(context, EditOnboardingActivity::class.java).apply {
                                    putExtra("EXTRA_USER_DATA", userData)
                                }
                                context.startActivity(intent)

                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                }

                SectionHeader("Preferences", Icons.Outlined.Settings)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EnhancedSettingCard(Icons.Outlined.Flag, "Country", country) { currencyDialog = true }

                    // <-- ADDED: Recurring Transactions button (opens RecurrEditActivity) -->
//                    EnhancedSettingCard(
//                        icon = Icons.Default.Repeat,
//                        label = "Recurring Transactions",
//                        value = "Manage recurring income/expense"
//                    ) {
//                        try {
//                            val intent = Intent(context, AddRecurringActivity::class.java)
//                            context.startActivity(intent)
//                        } catch (e: Exception) {
//                            Log.e("Settings", "Failed to open RecurrEditActivity", e)
//                            Toast.makeText(context, "Unable to open Recurring Transactions", Toast.LENGTH_SHORT).show()
//                        }
//                    }

                    EnhancedSettingCard(Icons.Outlined.AttachMoney, "Currency", currency, isClickable = false) {}
                    EnhancedSettingCard(Icons.Outlined.Palette,
                        "Theme",
                        if (themeViewModel.themeMode.collectAsState().value == ThemeMode.DARK) "Dark" else "Light"
                    ) { themeDialog = true }
                }

                // ======= Added About & Legal section (opens PrivacyPolicyActivity & Contact us) =======
                SectionHeader("About & Legal", Icons.Outlined.Info)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EnhancedSettingCard(
                        icon = Icons.Outlined.Gavel,
                        label = "Privacy & Policy",
                        value = "View"
                    ) {
                        // open the PrivacyPolicyActivity (assumes it's in same package)
                        try {
                            val intent = Intent(context, PrivacyPolicyActivity::class.java)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Log.e("Settings", "Failed to open PrivacyPolicyActivity", e)
                            Toast.makeText(context, "Unable to open Privacy Policy", Toast.LENGTH_SHORT).show()
                        }
                    }

                    EnhancedSettingCard(
                        icon = Icons.Outlined.MailOutline,
                        label = "Contact Us",
                        value = "support@trackeasy.com"
                    ) {
                        // try to open Gmail with pre-filled message, otherwise fall back to chooser
                        val supportEmail = "support@trackeasy.com"
                        val subject = Uri.encode("TrackEasy Support")
                        val body = Uri.encode("Hi TrackEasy team,\n\nI need help with: \n\n(Please describe your issue)\n\nApp version: \nDevice: ")
                        val mailUri = Uri.parse("mailto:$supportEmail?subject=$subject&body=$body")
                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                            data = mailUri
                        }

                        // prefer Gmail if available
                        try {
                            emailIntent.setPackage("com.google.android.gm")
                            context.startActivity(emailIntent)
                        } catch (e: ActivityNotFoundException) {
                            // Gmail not installed — open chooser
                            try {
                                val chooser = Intent.createChooser(Intent(Intent.ACTION_SENDTO).apply { data = mailUri }, "Send email")
                                context.startActivity(chooser)
                            } catch (ex: Exception) {
                                Log.e("Settings", "Failed to open email client", ex)
                                Toast.makeText(context, "No email app available", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Log.e("Settings", "Failed to open email client", e)
                            Toast.makeText(context, "Unable to open email client", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                SectionHeader("Danger Zone", Icons.Outlined.Warning, MaterialTheme.colorScheme.error)
                LogoutCard { logoutDialog = true }

                Spacer(Modifier.height(80.dp))
            }
        }
    }

    // Username update dialog
    if (inputDialog) {
        var newName by remember { mutableStateOf(username) }
        var usernameAvailable by remember { mutableStateOf(true) }
        var checkingUsername by remember { mutableStateOf(false) }
        EnhancedAlertDialog(
            onDismissRequest = { if (!isLoading) inputDialog = false },
            dismissOnClickOutside = false,
            icon = Icons.Outlined.Person,
            title = "Change Username",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newValue ->
                            newName = newValue
                            if (newName.isNotBlank() && newName != username) {
                                checkingUsername = true
                                db.collection("usernames").document(newName.lowercase(Locale.ROOT)).get()
                                    .addOnSuccessListener { doc ->
                                        usernameAvailable = !doc.exists()
                                        checkingUsername = false
                                    }
                                    .addOnFailureListener {
                                        checkingUsername = false
                                    }
                            } else {
                                usernameAvailable = true
                            }
                        },
                        label = { Text("New Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        isError = !usernameAvailable,
                        supportingText = {
                            if (checkingUsername) {
                                Text("Checking...", color = MaterialTheme.colorScheme.primary)
                            } else if (!usernameAvailable) {
                                Text("Username taken", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    )
                    if (isLoading) {
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Updating your username...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            onConfirm = {
                if (isLoading || !usernameAvailable || newName.isBlank()) {
                    if (!usernameAvailable) Toast.makeText(context, "Choose an available username", Toast.LENGTH_SHORT).show()
                    return@EnhancedAlertDialog
                }
                isLoading = true
                coroutineScope.launch {
                    auth.currentUser?.let { user ->
                        try {
                            val oldLower = username.lowercase(Locale.ROOT)
                            val newLower = newName.trim().lowercase(Locale.ROOT)

                            val userUpdates = hashMapOf<String, Any>(
                                "username" to newName.trim(),
                                "username_lower" to newLower
                            )

                            db.collection("users").document(user.uid)
                                .update(userUpdates)
                                .await()

                            username = newName.trim()

                            db.runTransaction { transaction ->
                                val oldDocRef = db.collection("usernames").document(oldLower)
                                val newDocRef = db.collection("usernames").document(newLower)
                                transaction.delete(oldDocRef)
                                transaction.set(newDocRef, mapOf("uid" to user.uid))
                            }.await()

                            Log.d("Settings", "Username updated everywhere: $newName")
                            Toast.makeText(context, "Username updated successfully", Toast.LENGTH_SHORT).show()
                            inputDialog = false
                        } catch (e: Exception) {
                            Log.e("Settings", "Username update failed", e)
                            Toast.makeText(context, "Update failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            isLoading = false
                        }
                    }
                }
            }
        )
    }

    var newEmail by remember { mutableStateOf("") }
    var oldEmailDisplay by remember { mutableStateOf(email) }
    var reauthPassword by remember { mutableStateOf("") }
    var reauthPasswordVisible by remember { mutableStateOf(false) }
    var emailAvailable by remember { mutableStateOf(true) }
    var checkingEmail by remember { mutableStateOf(false) }
    var emailLoading by remember { mutableStateOf(false) }

    fun resetEmailDialog() {
        newEmail = ""
        reauthPassword = ""
        reauthPasswordVisible = false
        emailAvailable = true
        checkingEmail = false
        emailLoading = false
        oldEmailDisplay = email
    }

    if (emailDialog) {
        EnhancedAlertDialog(
            onDismissRequest = { emailDialog = false; resetEmailDialog() },
            dismissOnClickOutside = false,
            icon = Icons.Outlined.Email,
            title = "Change Email",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedTextField(
                        value = oldEmailDisplay,
                        onValueChange = {},
                        label = { Text("Old Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = false,
                        supportingText = { Text("Current email (cannot edit)", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = { newValue ->
                            newEmail = newValue
                            if (newEmail.isNotBlank() && newEmail.trim().lowercase(Locale.ROOT) != email.lowercase(Locale.ROOT)) {
                                checkingEmail = true
                                coroutineScope.launch {
                                    try {
                                        val trimmed = newEmail.trim()
                                        val methods = auth.fetchSignInMethodsForEmail(trimmed).await().signInMethods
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
                                Text("Checking...", color = MaterialTheme.colorScheme.primary)
                            } else if (!emailAvailable) {
                                Text("Email taken or invalid", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reauthPassword,
                        onValueChange = { reauthPassword = it },
                        label = { Text("Current Password (for verification)") },
                        singleLine = true,
                        visualTransformation = if (reauthPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { reauthPasswordVisible = !reauthPasswordVisible }, enabled = !emailLoading) {
                                Icon(if (reauthPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !emailLoading
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "IMPORTANT: You will be LOGGED OUT immediately after confirming. Check your new email, verify it, then login with NEW EMAIL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Verification link will be sent to new email address",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                    if (emailLoading) {
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Sending verification & logging out...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            onConfirm = {
                if (emailLoading || !emailAvailable || newEmail.isBlank() || reauthPassword.isBlank()) {
                    Toast.makeText(context, "Invalid input or email taken", Toast.LENGTH_SHORT).show()
                    return@EnhancedAlertDialog
                }
                val user = auth.currentUser ?: return@EnhancedAlertDialog
                val trimmedEmail = newEmail.trim()
                val credential = EmailAuthProvider.getCredential(user.email!!, reauthPassword)

                emailLoading = true
                coroutineScope.launch {
                    try {
                        user.reauthenticate(credential).await()
                        Log.d("Settings", "Reauth successful")

                        if (!user.isEmailVerified) {
                            verifyDialog = true
                            emailLoading = false
                            return@launch
                        }

                        user.verifyBeforeUpdateEmail(trimmedEmail).await()
                        Log.d("Settings", "Verification sent to new email: $trimmedEmail")

                        val pendingEmailUpdate = hashMapOf<String, Any>(
                            "pending_email" to trimmedEmail
                        )
                        db.collection("users").document(uid).update(pendingEmailUpdate).await()
                        Log.d("Settings", "Pending email stored")

                        emailDialog = false
                        resetEmailDialog()
                        emailLoading = false

                        Toast.makeText(
                            context,
                            "Verification sent to $trimmedEmail\n\n**YOU ARE NOW LOGGED OUT**\n\n1. Check your NEW email\n2. Click verification link\n3. Login with NEW EMAIL",
                            Toast.LENGTH_LONG
                        ).show()

                        auth.signOut()
                        val intent = Intent(context, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        context.startActivity(intent)
                        (context as? Activity)?.finish()

                    } catch (e: Exception) {
                        Log.e("Settings", "Email update failed", e)
                        Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        emailLoading = false
                    }
                }
            }
        )
    }

    if (verifyDialog) {
        var verifying by remember { mutableStateOf(false) }
        EnhancedAlertDialog(
            onDismissRequest = { verifyDialog = false },
            dismissOnClickOutside = false,
            icon = Icons.Outlined.Email,
            title = "Verify Current Email First",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "We've sent a verification link to $email.\nPlease verify before changing.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    if (verifying) {
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text("Checking status...")
                    }
                }
            },
            onConfirm = null,
            showConfirmButton = false
        )
        LaunchedEffect(Unit) {
            verifying = true
            auth.currentUser?.sendEmailVerification()
            Toast.makeText(context, "Verification sent to $email", Toast.LENGTH_SHORT).show()
            repeat(10) {
                delay(3000)
                auth.currentUser?.reload()?.addOnSuccessListener {
                    if (auth.currentUser?.isEmailVerified == true) {
                        verifyDialog = false
                        Toast.makeText(context, "Verified! You can now change email.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            verifying = false
            if (verifyDialog) Toast.makeText(context, "Timeout. Try again later.", Toast.LENGTH_SHORT).show()
        }
    }

    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var oldPassVisible by remember { mutableStateOf(false) }
    var newPassVisible by remember { mutableStateOf(false) }
    var confirmPassVisible by remember { mutableStateOf(false) }

    if (passwordDialog) {
        EnhancedAlertDialog(
            onDismissRequest = { if (!isLoading) passwordDialog = false },
            dismissOnClickOutside = false,
            icon = Icons.Outlined.Lock,
            title = "Change Password",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedTextField(
                        value = oldPass,
                        onValueChange = { oldPass = it },
                        label = { Text("Current Password") },
                        singleLine = true,
                        visualTransformation = if (oldPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { oldPassVisible = !oldPassVisible }, enabled = !isLoading) {
                                Icon(if (oldPassVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("New Password") },
                        singleLine = true,
                        visualTransformation = if (newPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { newPassVisible = !newPassVisible }, enabled = !isLoading) {
                                Icon(if (newPassVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Confirm Password") },
                        singleLine = true,
                        visualTransformation = if (confirmPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { confirmPassVisible = !confirmPassVisible }, enabled = !isLoading) {
                                Icon(if (confirmPassVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            val currentEmail = auth.currentUser?.email
                            if (currentEmail.isNullOrEmpty()) {
                                Toast.makeText(context, "No email found for this account", Toast.LENGTH_SHORT).show()
                            } else {
                                auth.sendPasswordResetEmail(currentEmail)
                                    .addOnSuccessListener {
                                        Toast.makeText(context, "Password reset email sent to $currentEmail", Toast.LENGTH_LONG).show()
                                    }
                                    .addOnFailureListener {
                                        Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        },
                        enabled = !isLoading
                    ) {
                        Text(
                            "Forgot Password?",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (isLoading) {
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Updating your password...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            onConfirm = {
                if (isLoading) return@EnhancedAlertDialog
                val user = auth.currentUser
                if (user != null && user.email != null) {
                    val userEmail = user.email!!
                    if (newPass != confirmPass) {
                        Toast.makeText(context, "Passwords do not match", Toast.LENGTH_SHORT).show()
                        return@EnhancedAlertDialog
                    }
                    if (newPass.length < 8 || !newPass.any { it.isUpperCase() } || !newPass.any { it.isDigit() }) {
                        Toast.makeText(context, "Password must be 8+ chars, include uppercase & number", Toast.LENGTH_LONG).show()
                        return@EnhancedAlertDialog
                    }
                    isLoading = true
                    coroutineScope.launch {
                        try {
                            val credential = EmailAuthProvider.getCredential(userEmail, oldPass)
                            user.reauthenticate(credential).await()
                            user.updatePassword(newPass).await()
                            Log.d("Settings", "Password updated for UID: ${user.uid}")
                            Toast.makeText(context, "Password updated successfully", Toast.LENGTH_SHORT).show()
                            oldPass = ""
                            newPass = ""
                            confirmPass = ""
                            passwordDialog = false
                        } catch (e: Exception) {
                            Log.e("Settings", "Password update failed", e)
                            val errorMsg = when {
                                e.message?.contains("incorrect") == true || e.message?.contains("invalid") == true || e.message?.contains("expired") == true ->
                                    "Incorrect current password. Please try again."
                                else -> "Failed: ${e.message}"
                            }
                            Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                        } finally {
                            isLoading = false
                        }
                    }
                } else {
                    Toast.makeText(context, "User session invalid. Please log in again.", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (currencyDialog) {
        EnhancedAlertDialog(
            onDismissRequest = { if (!isLoading) currencyDialog = false },
            dismissOnClickOutside = false,
            icon = Icons.Outlined.Flag,
            title = "Select Country",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountryDropdown(
                        label = "Choose Country",
                        countries = countries,
                        selected = selectedCountry,
                        onSelect = { countryObj ->
                            if (isLoading) return@CountryDropdown
                            selectedCountry = countryObj
                            country = countryObj.name
                            currency = countryObj.currency
                            isLoading = true
                            coroutineScope.launch {
                                auth.currentUser?.let { user ->
                                    try {
                                        val countryUpdates = hashMapOf<String, Any>(
                                            "country" to countryObj.name,
                                            "currency" to countryObj.currency
                                        )

                                        db.collection("users").document(user.uid)
                                            .update(countryUpdates)
                                            .await()

                                        Log.d("Settings", "Country/currency updated: ${countryObj.name} / ${countryObj.currency}")
                                        Toast.makeText(context, "Country updated successfully", Toast.LENGTH_SHORT).show()
                                        currencyDialog = false
                                    } catch (e: Exception) {
                                        Log.e("Settings", "Country update failed", e)
                                        Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isLoading) {
                        Spacer(modifier = Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Updating country...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            onConfirm = null,
            showConfirmButton = false
        )
    }

    if (themeDialog) {
        val currentTheme = themeViewModel.themeMode.collectAsState().value
        EnhancedAlertDialog(
            onDismissRequest = { if (!isLoading) themeDialog = false },
            dismissOnClickOutside = false,
            icon = Icons.Outlined.Palette,
            title = "Choose Theme",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isLoading) return@IconButton
                                isLoading = true
                                coroutineScope.launch {
                                    try {
                                        themeViewModel.setTheme(ThemeMode.LIGHT)
                                        val themeUpdate = hashMapOf<String, Any>("theme" to "light")
                                        db.collection("users").document(uid).update(themeUpdate).await()
                                        Log.d("Settings", "Theme updated to light")
                                        Toast.makeText(context, "Theme updated to Light", Toast.LENGTH_SHORT).show()
                                        themeDialog = false
                                    } catch (e: Exception) {
                                        Log.e("Settings", "Theme update failed", e)
                                        Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            },
                            enabled = !isLoading
                        ) {
                            Icon(
                                Icons.Default.WbSunny,
                                null,
                                tint = if (currentTheme == ThemeMode.LIGHT) MaterialTheme.colorScheme.primary else Color.Gray,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (isLoading) return@IconButton
                                isLoading = true
                                coroutineScope.launch {
                                    try {
                                        themeViewModel.setTheme(ThemeMode.DARK)
                                        val themeUpdate = hashMapOf<String, Any>("theme" to "dark")
                                        db.collection("users").document(uid).update(themeUpdate).await()
                                        Log.d("Settings", "Theme updated to dark")
                                        Toast.makeText(context, "Theme updated to Dark", Toast.LENGTH_SHORT).show()
                                        themeDialog = false
                                    } catch (e: Exception) {
                                        Log.e("Settings", "Theme update failed", e)
                                        Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            },
                            enabled = !isLoading
                        ) {
                            Icon(
                                Icons.Default.DarkMode,
                                null,
                                tint = if (currentTheme == ThemeMode.DARK) MaterialTheme.colorScheme.primary else Color.Gray,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    if (isLoading) {
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Updating your theme...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            onConfirm = null,
            showConfirmButton = false
        )
    }

    if (logoutDialog) {
        EnhancedAlertDialog(
            onDismissRequest = { if (!isLoading) logoutDialog = false },
            dismissOnClickOutside = false,
            icon = Icons.AutoMirrored.Filled.Logout,
            title = "Confirm Logout",
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Are you sure you want to log out? You'll need to sign in again to access your data.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    if (isLoading) {
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.error,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Logging out...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            onConfirm = {
                if (isLoading) return@EnhancedAlertDialog
                isLoading = true
                coroutineScope.launch {
                    FirebaseAuth.getInstance().signOut()
                    val intent = Intent(context, LoginActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    context.startActivity(intent)
                    if (context is Activity) context.finish()
                    isLoading = false
                }
            },
            confirmButtonColor = MaterialTheme.colorScheme.error,
            confirmButtonText = "Logout"
        )
    }
}

private suspend fun handleEmailFinalization(
    user: FirebaseUser,
    newEmailStr: String,
    oldEmailStr: String,
    context: android.content.Context
) {
    val db = FirebaseFirestore.getInstance()
    val uid = user.uid
    val newLower = newEmailStr.lowercase(Locale.ROOT)
    val oldLower = oldEmailStr.lowercase(Locale.ROOT)

    try {
        val emailUpdates = hashMapOf<String, Any>(
            "email" to newEmailStr,
            "email_lower" to newLower,
            "old_email" to oldEmailStr,
            "pending_email" to FieldValue.delete()
        )

        db.collection("users").document(uid)
            .update(emailUpdates)
            .await()

        db.runTransaction { transaction ->
            transaction.delete(db.collection("emails").document(oldLower))
            transaction.set(db.collection("emails").document(newLower), mapOf("uid" to uid))
        }.await()

        Log.d("Settings", "Email finalized in Firestore: $newEmailStr (old: $oldEmailStr)")
    } catch (e: Exception) {
        Log.e("Settings", "Finalization failed", e)
        Toast.makeText(context, "Sync failed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ProfileHeaderCard(username: String, email: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = username.firstOrNull()?.uppercase() ?: "U",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(username, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedSettingCard(
    icon: ImageVector,
    label: String,
    value: String,
    isClickable: Boolean = true,
    onClick: () -> Unit = {}
) {
    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isClickable) {
                Icon(
                    Icons.Default.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        }
    }

    if (isClickable) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
        ) {
            cardContent()
        }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
        ) {
            cardContent()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogoutCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text("Logout from Account", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun SectionHeader(title: String, icon: ImageVector, color: Color = MaterialTheme.colorScheme.primary) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun EnhancedAlertDialog(
    onDismissRequest: () -> Unit,
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit,
    onConfirm: (() -> Unit)?,
    confirmButtonColor: Color = MaterialTheme.colorScheme.primary,
    confirmButtonText: String = "Confirm",
    showConfirmButton: Boolean = true,
    dismissOnClickOutside: Boolean = true
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Box(
                modifier = Modifier.size(46.dp).clip(CircleShape).background(confirmButtonColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = confirmButtonColor, modifier = Modifier.size(26.dp))
            }
        },
        title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) },
        text = content,
        confirmButton = {
            if (showConfirmButton && onConfirm != null) {
                Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = confirmButtonColor),
                    shape = RoundedCornerShape(12.dp)) {
                    Text(confirmButtonText)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismissRequest, shape = RoundedCornerShape(12.dp)) { Text("Cancel") } },
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        properties = DialogProperties(dismissOnClickOutside = dismissOnClickOutside)
    )
}
