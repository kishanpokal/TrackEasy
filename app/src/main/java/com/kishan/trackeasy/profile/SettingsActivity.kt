package com.kishan.trackeasy.profile


import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.settings.*
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.utils.loadCountriesFromAssets
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// Full screens that slide horizontally
enum class SettingsDest {
    Main,
    Country
}

// Quick actions that slide up as bottom sheets
enum class SettingsSheet {
    None,
    Theme,
    Logout,
    Username,
    Password,
    Email,
    DeleteAccount
}

class SettingsActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode) {
                SettingsScreen(themeViewModel = themeViewModel)
            }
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

    var currentScreen by remember { mutableStateOf(SettingsDest.Main) }
    var activeSheet by remember { mutableStateOf(SettingsSheet.None) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(uid) {
        if (uid.isNotEmpty()) {
            try {
                val doc = db.collection("users").document(uid).get().await()
                username = doc.getString("username") ?: "User"
                country = doc.getString("country") ?: "Not set"
                currency = doc.getString("currency") ?: "INR"
                email = doc.getString("email") ?: auth.currentUser?.email ?: "Not set"
            } catch (e: Exception) {}
        }
    }

    Scaffold(
            topBar = {
                TopAppBar(
                        title = {
                            Text(
                                    text =
                                            if (currentScreen == SettingsDest.Main) "Settings"
                                            else currentScreen.name,
                                    style =
                                            MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = (-0.5).sp
                                            )
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                    onClick = {
                                        if (currentScreen == SettingsDest.Main) {
                                            (context as? Activity)?.finish()
                                        } else {
                                            currentScreen = SettingsDest.Main
                                        }
                                    }
                            ) {
                                Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back"
                                )
                            }
                        },
                        colors =
                                TopAppBarDefaults.topAppBarColors(
                                        containerColor = Color.Transparent
                                )
                )
            },
            containerColor = MaterialTheme.colorScheme.background
    ) { padding ->

        // Smooth iOS-style slide animations for forms
        AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    if (targetState != SettingsDest.Main) {
                        slideInHorizontally(tween(300)) { it } + fadeIn() togetherWith
                                slideOutHorizontally(tween(300)) { -it } + fadeOut()
                    } else {
                        slideInHorizontally(tween(300)) { -it } + fadeIn() togetherWith
                                slideOutHorizontally(tween(300)) { it } + fadeOut()
                    }
                },
                label = "Screen Transition"
        ) { targetScreen ->
            Box(modifier = Modifier.padding(padding)) {
                when (targetScreen) {
                    SettingsDest.Main ->
                            MainSettingsScreen(
                                    username = username,
                                    email = email,
                                    country = country,
                                    currency = currency,
                                    themeViewModel = themeViewModel,
                                    onNavigateScreen = { currentScreen = it },
                                    onNavigateSheet = { activeSheet = it },
                                    uid = uid,
                                    context = context,
                                    coroutineScope = coroutineScope,
                                    db = db
                            )
                    SettingsDest.Country ->
                            CountryScreen(
                                    currentCountry = country,
                                    countries = countries,
                                    onBack = { currentScreen = SettingsDest.Main },
                                    onCountrySelected = { selected ->
                                        country = selected.name
                                        currency = selected.currency
                                        if (uid.isNotEmpty()) {
                                            db.collection("users")
                                                    .document(uid)
                                                    .update(
                                                            mapOf(
                                                                    "country" to selected.name,
                                                                    "currency" to selected.currency
                                                            )
                                                    )
                                                    .addOnFailureListener { e ->
                                                        Toast.makeText(
                                                                        context,
                                                                        "Failed to upgrade country: ${e.message}",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                    }
                                        }
                                    }
                            )
                }
            }
        }

        // Bottom Sheets for quick actions
        if (activeSheet != SettingsSheet.None) {
            ModalBottomSheet(
                    onDismissRequest = { activeSheet = SettingsSheet.None },
                    sheetState = sheetState,
                    containerColor = MaterialTheme.colorScheme.surface,
            ) {
                val dismissSheet: () -> Unit = {
                    coroutineScope.launch { sheetState.hide() }.invokeOnCompletion {
                        activeSheet = SettingsSheet.None
                    }
                }
                when (activeSheet) {
                    SettingsSheet.Theme -> {
                        BottomSheetHeader("Choose Appearance")
                        ThemeScreen(themeViewModel = themeViewModel, onBack = dismissSheet)
                    }
                    SettingsSheet.Logout -> {
                        BottomSheetHeader("Confirm Sign Out")
                        LogoutScreen(onBack = dismissSheet)
                    }
                    SettingsSheet.Username -> {
                        BottomSheetHeader("Update Username")
                        UsernameSheetContent(
                                currentUsername = username,
                                onDismiss = dismissSheet,
                                onUsernameUpdated = { newName ->
                                    username = newName
                                    dismissSheet()
                                }
                        )
                    }
                    SettingsSheet.Password -> {
                        BottomSheetHeader("Change Password")
                        PasswordSheetContent(onDismiss = dismissSheet)
                    }
                    SettingsSheet.Email -> {
                        BottomSheetHeader("Change Email")
                        EmailSheetContent(currentEmail = email, onDismiss = dismissSheet)
                    }
                    SettingsSheet.DeleteAccount -> {
                        BottomSheetHeader("Delete Account")
                        DeleteAccountSheetContent(onDismiss = dismissSheet)
                    }
                    else -> {}
                }
            }
        }
    }
}
