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
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.unit.sp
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

class SettingsActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
        animationSpec = tween(600, easing = FastOutSlowInEasing)
    )

    var currencyDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var inputDialog by remember { mutableStateOf(false) }
    var emailDialog by remember { mutableStateOf(false) }
    var passwordDialog by remember { mutableStateOf(false) }
    var logoutDialog by remember { mutableStateOf(false) }
    var verifyDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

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
            TopAppBar(
                title = {
                    Column(modifier = Modifier.padding(start = 4.dp)) {
                        Text(
                            "Settings",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp
                            )
                        )
                        Text(
                            "Manage your account & preferences",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.alpha(0.8f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { (context as? Activity)?.finish() },
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            MaterialTheme.colorScheme.background
                        ),
                        startY = 0f,
                        endY = 2000f
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(horizontal = 20.dp)
                    .alpha(animatedFloat),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Spacer(Modifier.height(4.dp))

                // Enhanced Profile Header
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(animationSpec = tween(500)) + slideInVertically(
                        animationSpec = tween(500, easing = FastOutSlowInEasing)
                    )
                ) {
                    EnhancedProfileHeader(username, email)
                }

                Spacer(Modifier.height(8.dp))

                // Account Section
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(animationSpec = tween(500, delayMillis = 100)) + slideInVertically(
                        animationSpec = tween(500, delayMillis = 100, easing = FastOutSlowInEasing)
                    )
                ) {
                    SettingsSection(
                        title = "Account",
                        icon = Icons.Outlined.AccountCircle
                    ) {
                        ModernSettingItem(
                            icon = Icons.Outlined.Person,
                            title = "Username",
                            subtitle = username,
                            onClick = { inputDialog = true }
                        )
                        ModernSettingItem(
                            icon = Icons.Outlined.Email,
                            title = "Email Address",
                            subtitle = email,
                            onClick = { emailDialog = true }
                        )
                        ModernSettingItem(
                            icon = Icons.Outlined.Lock,
                            title = "Password",
                            subtitle = "••••••••",
                            onClick = { passwordDialog = true }
                        )
                        ModernSettingItem(
                            icon = Icons.Outlined.Edit,
                            title = "Edit Wallet & Profile",
                            subtitle = "Customize your financial details",
                            onClick = {
                                if (uid.isBlank()) {
                                    Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                                    return@ModernSettingItem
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
                        )
                    }
                }

                // Preferences Section
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(animationSpec = tween(500, delayMillis = 200)) + slideInVertically(
                        animationSpec = tween(500, delayMillis = 200, easing = FastOutSlowInEasing)
                    )
                ) {
                    SettingsSection(
                        title = "Preferences",
                        icon = Icons.Outlined.Tune
                    ) {
                        ModernSettingItem(
                            icon = Icons.Outlined.Public,
                            title = "Country & Region",
                            subtitle = country,
                            onClick = { currencyDialog = true }
                        )
                        ModernSettingItem(
                            icon = Icons.Outlined.AttachMoney,
                            title = "Currency",
                            subtitle = currency,
                            isClickable = false,
                            onClick = {}
                        )
                        ModernSettingItem(
                            icon = Icons.Outlined.Palette,
                            title = "Appearance",
                            subtitle = if (themeViewModel.themeMode.collectAsState().value == ThemeMode.DARK) "Dark Mode" else "Light Mode",
                            onClick = { themeDialog = true }
                        )
                    }
                }

                // About & Legal Section
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(animationSpec = tween(500, delayMillis = 300)) + slideInVertically(
                        animationSpec = tween(500, delayMillis = 300, easing = FastOutSlowInEasing)
                    )
                ) {
                    SettingsSection(
                        title = "About & Legal",
                        icon = Icons.Outlined.Info
                    ) {
                        ModernSettingItem(
                            icon = Icons.Outlined.PrivacyTip,
                            title = "Privacy Policy",
                            subtitle = "View our privacy terms",
                            onClick = {
                                try {
                                    val intent = Intent(context, PrivacyPolicyActivity::class.java)
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Log.e("Settings", "Failed to open PrivacyPolicyActivity", e)
                                    Toast.makeText(context, "Unable to open Privacy Policy", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        ModernSettingItem(
                            icon = Icons.Outlined.Email,
                            title = "Contact Support",
                            subtitle = "support@trackeasy.com",
                            onClick = {
                                val supportEmail = "support@trackeasy.com"
                                val subject = Uri.encode("TrackEasy Support")
                                val body = Uri.encode("Hi TrackEasy team,\n\nI need help with: \n\n(Please describe your issue)\n\nApp version: \nDevice: ")
                                val mailUri = Uri.parse("mailto:$supportEmail?subject=$subject&body=$body")
                                val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = mailUri
                                }

                                try {
                                    emailIntent.setPackage("com.google.android.gm")
                                    context.startActivity(emailIntent)
                                } catch (e: ActivityNotFoundException) {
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
                        )
                    }
                }

                // Danger Zone
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(animationSpec = tween(500, delayMillis = 400)) + slideInVertically(
                        animationSpec = tween(500, delayMillis = 400, easing = FastOutSlowInEasing)
                    )
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Danger Zone",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.15.sp
                                ),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        LogoutButton { logoutDialog = true }
                    }
                }

                Spacer(Modifier.height(100.dp))
            }
        }
    }

    // Dialogs
    if (inputDialog) {
        var newName by remember { mutableStateOf(username) }
        var usernameAvailable by remember { mutableStateOf(true) }
        var checkingUsername by remember { mutableStateOf(false) }

        ModernDialog(
            onDismissRequest = { if (!isLoading) inputDialog = false },
            icon = Icons.Outlined.Person,
            title = "Change Username",
            subtitle = "Choose a unique username for your account",
            confirmText = "Update",
            onConfirm = {
                if (isLoading || !usernameAvailable || newName.isBlank()) {
                    if (!usernameAvailable) Toast.makeText(context, "Choose an available username", Toast.LENGTH_SHORT).show()
                    return@ModernDialog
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
            },
            isLoading = isLoading
        ) {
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
                        Text("Checking availability...", color = MaterialTheme.colorScheme.primary)
                    } else if (!usernameAvailable) {
                        Text("This username is already taken", color = MaterialTheme.colorScheme.error)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                )
            )
        }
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
        ModernDialog(
            onDismissRequest = { emailDialog = false; resetEmailDialog() },
            icon = Icons.Outlined.Email,
            title = "Change Email Address",
            subtitle = "You'll be logged out after verification is sent",
            confirmText = "Send Verification",
            onConfirm = {
                if (emailLoading || !emailAvailable || newEmail.isBlank() || reauthPassword.isBlank()) {
                    Toast.makeText(context, "Invalid input or email taken", Toast.LENGTH_SHORT).show()
                    return@ModernDialog
                }
                val user = auth.currentUser ?: return@ModernDialog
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
                            "Verification sent to $trimmedEmail. Check your email and login with new address.",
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
            },
            isLoading = emailLoading
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = oldEmailDisplay,
                    onValueChange = {},
                    label = { Text("Current Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = false,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                )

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
                            Text("Checking availability...", color = MaterialTheme.colorScheme.primary)
                        } else if (!emailAvailable) {
                            Text("Email is already in use", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = reauthPassword,
                    onValueChange = { reauthPassword = it },
                    label = { Text("Current Password") },
                    singleLine = true,
                    visualTransformation = if (reauthPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { reauthPasswordVisible = !reauthPasswordVisible }, enabled = !emailLoading) {
                            Icon(
                                if (reauthPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !emailLoading,
                    shape = RoundedCornerShape(12.dp)
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "You will be logged out after verification is sent. Check your new email and login with the new address.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }

    if (verifyDialog) {
        var verifying by remember { mutableStateOf(false) }
        ModernDialog(
            onDismissRequest = { verifyDialog = false },
            icon = Icons.Outlined.MarkEmailRead,
            title = "Verify Current Email",
            subtitle = "Check your inbox for verification link",
            confirmText = null,
            onConfirm = null,
            isLoading = verifying
        ) {
            Text(
                "We've sent a verification link to $email. Please verify before changing your email address.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
        }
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
        ModernDialog(
            onDismissRequest = { if (!isLoading) passwordDialog = false },
            icon = Icons.Outlined.Lock,
            title = "Change Password",
            subtitle = "Ensure your password is strong and secure",
            confirmText = "Update Password",
            onConfirm = {
                if (isLoading) return@ModernDialog
                val user = auth.currentUser
                if (user != null && user.email != null) {
                    val userEmail = user.email!!
                    if (newPass != confirmPass) {
                        Toast.makeText(context, "Passwords do not match", Toast.LENGTH_SHORT).show()
                        return@ModernDialog
                    }
                    if (newPass.length < 8 || !newPass.any { it.isUpperCase() } || !newPass.any { it.isDigit() }) {
                        Toast.makeText(context, "Password must be 8+ chars, include uppercase & number", Toast.LENGTH_LONG).show()
                        return@ModernDialog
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
            },
            isLoading = isLoading
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp)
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
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Confirm New Password") },
                    singleLine = true,
                    visualTransformation = if (confirmPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { confirmPassVisible = !confirmPassVisible }, enabled = !isLoading) {
                            Icon(if (confirmPassVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp)
                )

                TextButton(
                    onClick = {
                        val currentEmail = auth.currentUser?.email
                        if (currentEmail.isNullOrEmpty()) {
                            Toast.makeText(context, "No email found for this account", Toast.LENGTH_SHORT).show()
                        } else {
                            auth.sendPasswordResetEmail(currentEmail)
                                .addOnSuccessListener {
                                    Toast.makeText(context, "Password reset email sent", Toast.LENGTH_LONG).show()
                                }
                                .addOnFailureListener {
                                    Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Forgot Password?", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (currencyDialog) {
        ModernDialog(
            onDismissRequest = { if (!isLoading) currencyDialog = false },
            icon = Icons.Outlined.Public,
            title = "Select Country",
            subtitle = "Your currency will be updated automatically",
            confirmText = null,
            onConfirm = null,
            isLoading = isLoading
        ) {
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
        }
    }

    if (themeDialog) {
        val currentTheme = themeViewModel.themeMode.collectAsState().value
        ModernDialog(
            onDismissRequest = { if (!isLoading) themeDialog = false },
            icon = Icons.Outlined.Palette,
            title = "Choose Theme",
            subtitle = "Select your preferred app appearance",
            confirmText = null,
            onConfirm = null,
            isLoading = isLoading
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ThemeOptionCard(
                    icon = Icons.Default.LightMode,
                    label = "Light",
                    isSelected = currentTheme == ThemeMode.LIGHT,
                    enabled = !isLoading,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (isLoading) return@ThemeOptionCard
                        isLoading = true
                        coroutineScope.launch {
                            try {
                                themeViewModel.setTheme(ThemeMode.LIGHT)
                                val themeUpdate = hashMapOf<String, Any>("theme" to "light")
                                db.collection("users").document(uid).update(themeUpdate).await()
                                Toast.makeText(context, "Light mode enabled", Toast.LENGTH_SHORT).show()
                                themeDialog = false
                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                )

                ThemeOptionCard(
                    icon = Icons.Default.DarkMode,
                    label = "Dark",
                    isSelected = currentTheme == ThemeMode.DARK,
                    enabled = !isLoading,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (isLoading) return@ThemeOptionCard
                        isLoading = true
                        coroutineScope.launch {
                            try {
                                themeViewModel.setTheme(ThemeMode.DARK)
                                val themeUpdate = hashMapOf<String, Any>("theme" to "dark")
                                db.collection("users").document(uid).update(themeUpdate).await()
                                Toast.makeText(context, "Dark mode enabled", Toast.LENGTH_SHORT).show()
                                themeDialog = false
                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                )
            }
        }
    }

    if (logoutDialog) {
        ModernDialog(
            onDismissRequest = { if (!isLoading) logoutDialog = false },
            icon = Icons.AutoMirrored.Filled.Logout,
            title = "Confirm Logout",
            subtitle = "You'll need to sign in again to access your data",
            confirmText = "Logout",
            onConfirm = {
                if (isLoading) return@ModernDialog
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
            isLoading = isLoading
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Your data is safely stored and will be available when you sign back in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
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

// ============ MODERN UI COMPONENTS ============

@Composable
fun EnhancedProfileHeader(username: String, email: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
                        )
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        )
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = username.firstOrNull()?.uppercase() ?: "U",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.width(20.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        username,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Email,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.15.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(4.dp),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernSettingItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isClickable: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = if (isClickable) onClick else { {} },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isClickable) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
        enabled = isClickable,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isClickable) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogoutButton(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "Logout",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun ModernDialog(
    onDismissRequest: () -> Unit,
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    confirmText: String?,
    onConfirm: (() -> Unit)?,
    confirmButtonColor: Color = MaterialTheme.colorScheme.primary,
    isLoading: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(confirmButtonColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = confirmButtonColor,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp
                    ),
                    textAlign = TextAlign.Center
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                content()

                if (isLoading) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = confirmButtonColor,
                            strokeWidth = 3.dp
                        )
                        Text(
                            "Processing...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (confirmText != null && onConfirm != null) {
                Button(
                    onClick = onConfirm,
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = confirmButtonColor,
                        disabledContainerColor = confirmButtonColor.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        confirmText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissRequest,
                enabled = !isLoading,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    "Cancel",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        properties = DialogProperties(
            dismissOnClickOutside = !isLoading,
            usePlatformDefaultWidth = false
        ),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(horizontal = 16.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeOptionCard(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium)
    )

    Card(
        onClick = onClick,
        modifier = modifier.scale(scale),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            else
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        enabled = enabled
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected)
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else
                            MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isSelected)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }

            Text(
                label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface
            )
        }
    }
}