package com.kishan.trackeasy

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.Timestamp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kishan.trackeasy.data.DataStoreManager
import com.kishan.trackeasy.models.Country
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit
import androidx.work.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Locale

private fun loadCountriesFromAssets(context: Context): List<Country> {
    return try {
        val json = context.assets.open("countries.json").bufferedReader().use { it.readText() }
        val type = object : TypeToken<List<Country>>() {}.type
        Gson().fromJson(json, type)
    } catch (e: Exception) {
        e.printStackTrace()
        emptyList()
    }
}

class MonthlySalaryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.failure()
        val db = FirebaseFirestore.getInstance()
        try {
            val userDoc = db.collection("users").document(uid).get().await()
            val salaryMap = userDoc.get("salary") as? Map<String, String> ?: return Result.failure()
            val totalSalary = salaryMap.values.sumOf { it.toIntOrNull() ?: 0 }
            if (totalSalary <= 0) return Result.success()

            val walletRef = db.collection("wallets").document(uid)
            val walletDoc = walletRef.get().await()
            val currentBalance = (walletDoc.getLong("balance") ?: 0L).toLong()
            val newBalance = currentBalance + totalSalary

            val batch = db.batch()
            batch.set(walletRef, mapOf("balance" to newBalance), SetOptions.merge())
            val txRef = walletRef.collection("transactions").document()
            val transaction = hashMapOf(
                "type" to "income",
                "source" to "Monthly Salary",
                "amount" to totalSalary,
                "date" to Timestamp.now(),
                "note" to "Auto-added on 1st of month"
            )
            batch.set(txRef, transaction)
            batch.commit().await()

            scheduleNextMonthlySalary(applicationContext, uid)
            return Result.success()
        } catch (e: Exception) {
            return Result.failure()
        }
    }
}

private fun scheduleNextMonthlySalary(context: Context, uid: String) {
    val wm = WorkManager.getInstance(context)
    wm.cancelAllWorkByTag("monthly_salary_$uid")

    val calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 5)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, 1)
    }

    val delay = calendar.timeInMillis - System.currentTimeMillis()
    if (delay <= 0) return

    val request = OneTimeWorkRequestBuilder<MonthlySalaryWorker>()
        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
        .addTag("monthly_salary_$uid")
        .build()

    wm.enqueue(request)
}

class OnboardingActivity : ComponentActivity() {
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = android.graphics.Color.BLACK
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode, dynamicColor = false) {
                OnboardingScreen(auth, firestore, themeViewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun OnboardingScreen(
    auth: FirebaseAuth,
    firestore: FirebaseFirestore,
    themeViewModel: ThemeViewModel
) {
    var step by remember { mutableIntStateOf(1) }
    var isFinished by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope() // <- added to launch coroutines for recurrence creation

    var selectedCountry by remember { mutableStateOf<Country?>(null) }
    var phone by remember { mutableStateOf("") }
    val incomeSources = remember { mutableStateListOf<Triple<Int, String, String>>() }
    val sourceOptions = listOf("Job", "Freelancing", "Business", "Investment", "Other")
    var nextIncomeId by remember { mutableIntStateOf(0) }

    var walletName by remember { mutableStateOf("My Wallet") }
    var walletColor by remember(colorScheme) { mutableStateOf(colorScheme.primary) }
    var startingBalance by remember { mutableStateOf("") }

    var isDarkMode by remember { mutableStateOf(false) }
    var nickname by remember { mutableStateOf("") }
    val tagline = "Every Expense Under Control"
    val notificationsEnabled = true // Always enabled, no UI

    val countries = remember { loadCountriesFromAssets(context) }
    val totalSalary = incomeSources.sumOf { it.third.toIntOrNull() ?: 0 }

    // -- Updated LazyColumn: added top margin (contentPadding.top) and centered content vertically --
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        // Put the form in the vertical center of the available space
        verticalArrangement = Arrangement.Center,
        // Add top margin and keep other paddings
        contentPadding = PaddingValues(start = 20.dp, top = 36.dp, end = 20.dp, bottom = 20.dp)
    ) {
        item {
            AnimatedContent(
                targetState = isFinished,
                transitionSpec = {
                    fadeIn(tween(600)) togetherWith fadeOut(tween(300))
                }, label = "Onboarding Flow"
            ) { finished ->
                if (finished) {
                    val infiniteTransition = rememberInfiniteTransition()
                    val pulseScale by infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.18f,
                        animationSpec = infiniteRepeatable(
                            tween(1600, easing = FastOutSlowInEasing),
                            RepeatMode.Reverse
                        ), label = "pulse"
                    )

                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(340.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(colorScheme.primary.copy(alpha = 0.15f))
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val checkScale = remember { Animatable(0f) }
                            LaunchedEffect(Unit) {
                                checkScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 200f))
                            }

                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Success",
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(140.dp).scale(checkScale.value)
                            )

                            Spacer(Modifier.height(40.dp))

                            var textVisible by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) { delay(300); textVisible = true }

                            AnimatedVisibility(visible = textVisible, enter = fadeIn() + slideInVertically()) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Welcome, $nickname!", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                                    Spacer(Modifier.height(12.dp))
                                    Text("Your wallet is ready!", fontSize = 18.sp, color = colorScheme.onBackground.copy(0.85f))
                                }
                            }
                        }

                        LaunchedEffect(Unit) {
                            delay(3000)
                            context.startActivity(Intent(context, MainActivity::class.java))
                            (context as? ComponentActivity)?.finish()
                        }
                    }
                } else {
                    // The Card (form) will be centered vertically because the LazyColumn uses Arrangement.Center
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp), // small vertical spacing around the card
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = colorScheme.surface),
                        elevation = CardDefaults.cardElevation(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Header
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                            listOf(colorScheme.primary.copy(0.12f), Color.Transparent)
                                        )
                                    )
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(painter = painterResource(R.drawable.wallet_logo), "Logo", Modifier.size(84.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("TrackEasy", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                                Text(
                                    text = when (step) {
                                        1 -> "Setup Your Profile"
                                        2 -> "Configure Your Wallet"
                                        3 -> "Personalize Settings"
                                        4 -> "Final Touch"
                                        else -> ""
                                    },
                                    fontSize = 15.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }

                            // Main Content
                            Column(modifier = Modifier.padding(24.dp)) {
                                when (step) {
                                    1 -> {
                                        CountryDropdown(
                                            label = "Select Country",
                                            countries = countries,
                                            selected = selectedCountry,
                                            onSelect = {
                                                selectedCountry = it; phone = ""
                                            }
                                        )
                                        Spacer(Modifier.height(16.dp))

                                        OutlinedTextField(
                                            value = phone,
                                            onValueChange = {
                                                val limit = selectedCountry?.phoneLength ?: 15
                                                if (it.all(Char::isDigit) && it.length <= limit) phone = it
                                            },
                                            label = { Text("Phone Number") },
                                            leadingIcon = { Text(selectedCountry?.code ?: "+00", color = colorScheme.onSurfaceVariant) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        Spacer(Modifier.height(16.dp))

                                        OutlinedTextField(
                                            value = selectedCountry?.currency ?: "",
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Currency") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                disabledBorderColor = colorScheme.outline,
                                                disabledTextColor = colorScheme.onSurface
                                            )
                                        )

                                        Spacer(Modifier.height(24.dp))

                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(16.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(16.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("Income Sources", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                                    Text("Total: ${selectedCountry?.currency ?: ""} $totalSalary", fontWeight = FontWeight.Bold, color = colorScheme.primary)
                                                }
                                                Spacer(Modifier.height(12.dp))

                                                incomeSources.forEachIndexed { index, (id, src, amt) ->
                                                    key(id) {
                                                        IncomeSourceItem(
                                                            id = id,
                                                            source = src,
                                                            amount = amt,
                                                            sourceOptions = sourceOptions,
                                                            currency = selectedCountry?.currency ?: "₹",
                                                            onSourceChange = { incomeSources[index] = Triple(id, it, amt) },
                                                            onAmountChange = { if (it.all(Char::isDigit)) incomeSources[index] = Triple(id, src, it) },
                                                            onDelete = { incomeSources.removeAt(index) }
                                                        )
                                                        if (index < incomeSources.size - 1) Spacer(Modifier.height(12.dp))
                                                    }
                                                }

                                                if (incomeSources.isEmpty()) {
                                                    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                                                        Text("No income sources added", color = colorScheme.onSurfaceVariant)
                                                    }
                                                }

                                                Spacer(Modifier.height(12.dp))
                                                OutlinedButton(onClick = { incomeSources.add(Triple(nextIncomeId++, "Job", "")) }, modifier = Modifier.fillMaxWidth()) {
                                                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Add Income Source")
                                                }
                                            }
                                        }

                                        Spacer(Modifier.height(32.dp))
                                        Button(
                                            onClick = {
                                                if (selectedCountry == null || phone.isBlank() || totalSalary <= 0) {
                                                    Toast.makeText(context, "Please fill all fields and add at least one income source", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    startingBalance = totalSalary.toString()
                                                    step = 2
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(56.dp),
                                            shape = RoundedCornerShape(16.dp)
                                        ) { Text("Continue") }
                                    }

                                    2 -> {
                                        // Wallet Step (unchanged)
                                        OutlinedTextField(
                                            value = walletName,
                                            onValueChange = { if (it.length <= 20) walletName = it },
                                            label = { Text("Wallet Name") },
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        Spacer(Modifier.height(20.dp))
                                        Text("Choose Wallet Color", fontWeight = FontWeight.Medium)
                                        Spacer(Modifier.height(12.dp))
                                        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                            listOf(colorScheme.primary, Color(0xFF2196F3), Color(0xFF5C35AB), Color(0xFFFFC0CB), Color(0xFFB3E5FC)).forEach { color ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                        .border(
                                                            width = if (walletColor == color) 4.dp else 0.dp,
                                                            color = if (walletColor == color) Color.White else Color.Transparent,
                                                            shape = CircleShape
                                                        )
                                                        .clickable { walletColor = color }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(20.dp))
                                        OutlinedTextField(
                                            value = startingBalance,
                                            onValueChange = { if (it.all(Char::isDigit)) startingBalance = it },
                                            label = { Text("Starting Balance") },
                                            leadingIcon = { Text(selectedCountry?.currency ?: "₹", color = colorScheme.onSurfaceVariant) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            supportingText = { Text("Max: ${selectedCountry?.currency ?: ""} $totalSalary") }
                                        )
                                        Spacer(Modifier.height(32.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            OutlinedButton(onClick = { step = 1 }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Back") }
                                            Button(onClick = {
                                                val balance = startingBalance.toIntOrNull() ?: 0
                                                if (walletName.isBlank() || startingBalance.isBlank()) {
                                                    Toast.makeText(context, "Fill all fields", Toast.LENGTH_SHORT).show()
                                                } else if (balance > totalSalary) {
                                                    Toast.makeText(context, "Cannot exceed salary", Toast.LENGTH_SHORT).show()
                                                } else step = 3
                                            }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Continue") }
                                        }
                                    }

                                    3 -> {
                                        Text("Personalize Your Experience", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                        Spacer(Modifier.height(24.dp))

                                        Card(colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(0.5f)), shape = RoundedCornerShape(16.dp)) {
                                            Column(Modifier.padding(16.dp)) {
                                                Text("Theme Preference", fontSize = 14.sp, color = colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.height(12.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    FilterChip(
                                                        selected = !isDarkMode,
                                                        onClick = {
                                                            isDarkMode = false
                                                            themeViewModel.setTheme(ThemeMode.LIGHT)
                                                        },
                                                        label = { Text("Light") },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    FilterChip(
                                                        selected = isDarkMode,
                                                        onClick = {
                                                            isDarkMode = true
                                                            themeViewModel.setTheme(ThemeMode.DARK)
                                                        },
                                                        label = { Text("Dark") },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(Modifier.height(40.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            OutlinedButton(onClick = { step = 2 }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Back") }
                                            Button(onClick = { step = 4 }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Continue") }
                                        }
                                    }

                                    4 -> {
                                        Text("Almost There!", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                        Spacer(Modifier.height(24.dp))

                                        OutlinedTextField(
                                            value = nickname,
                                            onValueChange = { if (it.length <= 15) nickname = it },
                                            label = { Text("Your Nickname") },
                                            placeholder = { Text("How should we call you?") },
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        Spacer(Modifier.height(16.dp))

                                        OutlinedTextField(
                                            value = tagline,
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Our Promise") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                disabledBorderColor = colorScheme.outline,
                                                disabledTextColor = colorScheme.onSurface
                                            )
                                        )

                                        Spacer(Modifier.height(32.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            OutlinedButton(onClick = { step = 3 }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Back") }
                                            Button(
                                                onClick = {
                                                    if (nickname.isBlank()) {
                                                        Toast.makeText(context, "Please enter a nickname", Toast.LENGTH_SHORT).show()
                                                        return@Button
                                                    }

                                                    val uid = auth.currentUser?.uid ?: run {
                                                        Toast.makeText(context, "User not authenticated", Toast.LENGTH_SHORT).show()
                                                        return@Button
                                                    }

                                                    val salaryMap = incomeSources.associate { (_, source, amount) -> source to amount }

                                                    val userMap = hashMapOf<String, Any>(
                                                        "country" to (selectedCountry?.name ?: ""),
                                                        "phone" to "${selectedCountry?.code ?: ""} $phone",
                                                        "currency" to (selectedCountry?.currency ?: ""),
                                                        "salary" to salaryMap,
                                                        "walletName" to walletName,
                                                        "walletColor" to String.format("#%06X", 0xFFFFFF and walletColor.toArgb()),
                                                        "startingBalance" to startingBalance,
                                                        "theme" to if (isDarkMode) "dark" else "light",
                                                        "nickname" to nickname,
                                                        "tagline" to tagline,
                                                        "onboardingDone" to true,
                                                        "notificationsEnabled" to notificationsEnabled
                                                    )

                                                    firestore.collection("users").document(uid).set(userMap, SetOptions.merge())
                                                        .addOnSuccessListener {
                                                            (context as? ComponentActivity)?.lifecycleScope?.launch {
                                                                val ds = DataStoreManager(context)
                                                                ds.saveOnboardingDone(true)
                                                                ds.saveNotificationsEnabled(true)
                                                            }
                                                            scheduleNextMonthlySalary(context, uid)

                                                            // --------------------------
                                                            // Create a Recurring Template for the total salary
                                                            // Fields prefixed with 'recurrOnboard' to avoid naming collisions
                                                            // --------------------------
                                                            scope.launch {
                                                                try {
                                                                    val cal = Calendar.getInstance().apply {
                                                                        add(Calendar.MONTH, 1)
                                                                        set(Calendar.DAY_OF_MONTH, 1)
                                                                    }
                                                                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                                                                    val startDateIso = sdf.format(cal.time) // e.g. 2026-01-01

                                                                    val recurrTemplate = hashMapOf<String, Any>(
                                                                        "recurrOnboard_ownerId" to uid,
                                                                        "recurrOnboard_title" to "Monthly Salary (Auto)",
                                                                        "recurrOnboard_amount" to totalSalary,
                                                                        "recurrOnboard_currency" to (selectedCountry?.currency ?: "INR"),
                                                                        "recurrOnboard_category" to "Income",
                                                                        "recurrOnboard_startDate" to startDateIso,
                                                                        "recurrOnboard_timeOfDay" to "00:05",
                                                                        "recurrOnboard_timezone" to "Asia/Kolkata",
                                                                        "recurrOnboard_rule" to mapOf(
                                                                            "freq" to "MONTHLY",
                                                                            "interval" to 1
                                                                        ),
                                                                        "recurrOnboard_status" to "active",
                                                                        "recurrOnboard_createdAt" to Timestamp.now()
                                                                    )

                                                                    // store under user's subcollection so they can edit later in RecurrEdit page
                                                                    firestore.collection("users")
                                                                        .document(uid)
                                                                        .collection("recurrences")
                                                                        .add(recurrTemplate)
                                                                        .await()
                                                                } catch (e: Exception) {
                                                                    // don't fail onboarding if recurrence creation fails; log for debugging
                                                                    e.printStackTrace()
                                                                }
                                                            }

                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                                                    != PackageManager.PERMISSION_GRANTED
                                                                ) {
                                                                    ActivityCompat.requestPermissions(
                                                                        context as ComponentActivity,
                                                                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                                                        1001
                                                                    )
                                                                }
                                                            }

                                                            isFinished = true
                                                        }
                                                        .addOnFailureListener {
                                                            Toast.makeText(context, "Failed to save: ${it.message}", Toast.LENGTH_SHORT).show()
                                                        }
                                                },
                                                modifier = Modifier.weight(1f).height(56.dp),
                                                shape = RoundedCornerShape(16.dp)
                                            ) {
                                                Text("Get Started")
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(32.dp))
                                StepIndicator(currentStep = step)
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryDropdown(
    label: String,
    countries: List<Country>,
    selected: Country?,
    onSelect: (Country) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {

        OutlinedTextField(
            value = selected?.name ?: "",
            onValueChange = { },
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = modifier
                .menuAnchor()
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            countries.forEach { country ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(country.name)
                            Text(
                                "${country.code} • ${country.currency}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        onSelect(country)  // ← send the entire Country object back
                        expanded = false
                    }
                )
            }
        }
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeSourceItem(
    id: Int,
    source: String,
    amount: String,
    sourceOptions: List<String>,
    currency: String,
    onSourceChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedOption by remember(source) { mutableStateOf(if (source in sourceOptions) source else "Other") }
    var customSource by remember { mutableStateOf(if (source !in sourceOptions) source else "") }

    LaunchedEffect(source) {
        if (source !in sourceOptions) {
            customSource = source
            selectedOption = "Other"
        } else selectedOption = source
    }

    val colorScheme = MaterialTheme.colorScheme

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = colorScheme.surface)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = if (selectedOption == "Other") customSource else selectedOption,
                        onValueChange = {
                            if (selectedOption == "Other") {
                                val l = if (it.length <= 15) it else it.take(15)
                                customSource = l
                                onSourceChange(l)
                            }
                        },
                        readOnly = selectedOption != "Other",
                        label = { Text("Source") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        sourceOptions.forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = {
                                selectedOption = option
                                if (option != "Other") onSourceChange(option) else customSource = ""
                                expanded = false
                            })
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, null, tint = colorScheme.error.copy(alpha = 0.7f))
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = amount,
                onValueChange = onAmountChange,
                label = { Text("Amount") },
                leadingIcon = { Text(currency) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
fun StepIndicator(currentStep: Int) {
    val colorScheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
        (1..4).forEach { step ->
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape)
                    .background(if (step <= currentStep) colorScheme.primary else colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (step < currentStep) {
                    Icon(painterResource(id = R.drawable.ic_menu_tick), null, tint = Color.White, modifier = Modifier.size(18.dp))
                } else {
                    Text(
                        step.toString(),
                        color = if (step == currentStep) Color.White else colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (step != 4) {
                Box(Modifier.height(2.dp).width(48.dp).background(if (step < currentStep) colorScheme.primary else colorScheme.surfaceVariant))
            }
        }
    }
}
