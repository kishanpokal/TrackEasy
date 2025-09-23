package com.kishan.trackeasy

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.kishan.trackeasy.notifications.NotificationCenter
import com.kishan.trackeasy.notifications.ReminderManager
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.settings.NotificationSettingsScreen
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.workers.DailyResetWorker
import com.kishan.trackeasy.notifications.workers.RandomNotificationWorker
import kotlinx.coroutines.launch
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import androidx.compose.material3.Divider as MaterialDivider
import androidx.compose.material3.LinearProgressIndicator as MaterialLinearProgressIndicator

/* ------------------------
   Helpers: parsing and safe reads
   ------------------------ */

/** Safely get createdAt millis from a document (Timestamp or Long/Number). Falls back to current time. */
fun DocumentSnapshot.safeGetCreatedAtMillis(): Long {
    return when (val value = this["createdAt"]) {
        is Timestamp -> value.toDate().time
        is Long -> value
        is Number -> value.toLong()
        else -> System.currentTimeMillis()
    }
}

/** Safely get saved date string from Firestore doc (field "date") */
fun DocumentSnapshot.safeGetSavedDateString(): String {
    return when (val v = this["date"]) {
        is String -> v
        is Timestamp -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(v.toDate())
        else -> ""
    }
}

/** Ultimate safe date parser — handles Timestamp, String or fallback to createdAt */
fun DocumentSnapshot.getDisplayDate(): String {
    return when (val rawDate = this["date"]) {
        is Timestamp -> {
            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(rawDate.toDate())
        }
        is String -> {
            val s = rawDate
            // Try common formats, return formatted "dd MMM yyyy" when possible, else raw string
            val patterns = listOf(
                "dd MMM yyyy",
                "dd MMMM yyyy",
                "dd/MM/yyyy",
                "yyyy-MM-dd",
                "MM/dd/yyyy",
                "dd-MM-yyyy",
                "dd MMM yyyy hh:mm a",
                "dd-MM-yyyy HH:mm:ss"
            )
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.getDefault())
                    sdf.isLenient = false
                    val parsed = sdf.parse(s)
                    if (parsed != null) {
                        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(parsed)
                    }
                } catch (_: Exception) {
                    // try next
                }
            }
            // if nothing parsed, return original string
            s
        }
        else -> {
            // fallback to createdAt if date missing or invalid
            (this["createdAt"] as? Timestamp)?.toDate()?.let {
                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(it)
            } ?: "Unknown Date"
        }
    }
}

/** Parse a variety of common date formats; returns Date or null. */
fun parseDateString(dateStr: String?): Date? {
    if (dateStr.isNullOrBlank()) return null
    val patterns = listOf(
        "dd MMM yyyy",
        "dd MMMM yyyy",
        "dd/MM/yyyy",
        "yyyy-MM-dd",
        "MM/dd/yyyy",
        "dd-MM-yyyy",
        "dd MMM yyyy hh:mm a",
        "dd-MM-yyyy HH:mm:ss"
    )
    for (p in patterns) {
        try {
            val sdf = SimpleDateFormat(p, Locale.getDefault())
            sdf.isLenient = false
            return sdf.parse(dateStr)
        } catch (_: ParseException) {
            // try next
        } catch (_: Exception) {
            // ignore other exceptions
        }
    }
    return null
}

/** Returns saved date millis for a snapshot: prefer parsed `date` string, else fallback to createdAt millis. */
fun DocumentSnapshot.getSavedDateMillisOrCreatedAt(): Long {
    val dateStr = safeGetSavedDateString()
    parseDateString(dateStr)?.let { return it.time }
    return safeGetCreatedAtMillis()
}

/** Check whether saved date (or fallback) equals today's date (local). */
fun DocumentSnapshot.isSavedDateToday(): Boolean {
    val savedMillis = getSavedDateMillisOrCreatedAt()
    val calSaved = Calendar.getInstance().apply { timeInMillis = savedMillis }
    val calNow = Calendar.getInstance()
    return calSaved.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
            calSaved.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR)
}

/* ------------------------
   MainActivity
   ------------------------ */

class MainActivity : ComponentActivity() {

    private var wasBalanceNegative = false

    // Permission launcher for POST_NOTIFICATIONS (Android 13+)
    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                Log.d("MainActivity", "Notification permission granted")
                scheduleRandomNotifications()
            } else {
                Log.w("MainActivity", "Notification permission denied")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent translucent navbar showing on cold start:
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Set an opaque default nav-bar color BEFORE setContent to avoid blur/translucency at startup
        try {
            val nightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val defaultNavColor = if (nightMode) android.graphics.Color.BLACK else android.graphics.Color.WHITE

            // Clear any translucent flags
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)

            // Apply opaque nav bar color immediately
            window.navigationBarColor = defaultNavColor

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // set divider color if available
                window.navigationBarDividerColor = defaultNavColor
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    window.isNavigationBarContrastEnforced = true
                } catch (_: Exception) { /* ignore OEM issues */ }
            }
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightNavigationBars = !nightMode
        } catch (ex: Exception) {
            Log.w("MainActivity", "Failed to apply initial navBar default: ${ex.message}")
        }

        NotificationCenter.initialize(this)

        setContent {
            var userData by remember { mutableStateOf<UserData?>(null) }
            var isLoading by remember { mutableStateOf(true) }
            var totalExpenses by remember { mutableStateOf(0.0) }
            var transactions by remember { mutableStateOf<List<Expense>>(emptyList()) }
            var totalIncomes by remember { mutableStateOf(0.0) }
            var showSettings by remember { mutableStateOf(false) }

            val uid = FirebaseAuth.getInstance().currentUser?.uid
            val db = Firebase.firestore
            val scope = rememberCoroutineScope()

            // Mark user as active when app opens
            LaunchedEffect(Unit) {
                ReminderManager.onUserReturned(this@MainActivity)
            }

            // ListenerRegistration holders
            val userListener = remember { mutableStateOf<ListenerRegistration?>(null) }
            val expenseListener = remember { mutableStateOf<ListenerRegistration?>(null) }
            val incomeListener = remember { mutableStateOf<ListenerRegistration?>(null) }

            DisposableEffect(uid) {
                if (uid == null) {
                    isLoading = false
                    onDispose { }
                } else {
                    isLoading = true

                    // USER PROFILE
                    try {
                        userListener.value = db.document("users/$uid")
                            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, e ->
                                if (e != null) {
                                    Log.e("MainActivity", "User data error: ${e.message}", e)
                                    isLoading = false
                                    return@addSnapshotListener
                                }

                                if (snap != null && snap.exists()) {
                                    val salaryMapRaw = snap.get("salary") as? Map<String, Any> ?: emptyMap()
                                    val salaryMap = salaryMapRaw.mapValues { it.value.toString() }
                                    val totalSalary = salaryMap.values.sumOf { it.toDoubleOrNull() ?: 0.0 }

                                    userData = UserData(
                                        nickname = snap.getString("nickname") ?: "User",
                                        tagline = snap.getString("tagline") ?: "Every Expense Under Control",
                                        walletName = snap.getString("walletName") ?: "Wallet",
                                        walletColor = snap.getString("walletColor") ?: "#4CAF50",
                                        salary = salaryMap,
                                        totalSalary = totalSalary.toString(),
                                        startingBalance = snap.getString("startingBalance") ?: "0",
                                        currency = snap.getString("currency") ?: "INR",
                                        theme = snap.getString("theme") ?: "light",
                                        country = snap.getString("country") ?: "",
                                        phone = snap.getString("phone") ?: "",
                                        notificationsEnabled = snap.getBoolean("notificationsEnabled") ?: true
                                    )
                                }
                                isLoading = false
                            }
                    } catch (ex: Exception) {
                        Log.e("MainActivity", "Failed to add user listener: ${ex.message}", ex)
                        isLoading = false
                    }

                    // EXPENSES: listen, compute totals & sort by saved date descending (prefer 'date' field from Firestore)
                    try {
                        // IMPORTANT: Query by 'date' field so Firestore returns latest by the stored date.
                        // If your 'date' field is a Timestamp, ordering will be perfect. If it's a String,
                        // Firestore will order lexicographically; we still re-sort client-side robustly below.
                        expenseListener.value = db.collection("users/$uid/expenses")
                            .orderBy("date", Query.Direction.DESCENDING)
                            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, e ->
                                if (e != null) {
                                    Log.e("MainActivity", "Expense error: ${e.message}", e)
                                    return@addSnapshotListener
                                }

                                val all = snapshot?.documents?.mapNotNull { doc ->
                                    try {
                                        val amount = doc.getDouble("amount") ?: doc.getLong("amount")?.toDouble() ?: 0.0
                                        val note = doc.getString("note") ?: ""
                                        val category = doc.getString("category") ?: "Other"
                                        val createdAtMillis = doc.safeGetCreatedAtMillis()
                                        val displayDate = doc.getDisplayDate()

                                        Expense(
                                            amount = amount,
                                            category = category,
                                            note = note,
                                            date = displayDate,
                                            createdAtMillis = createdAtMillis
                                        )
                                    } catch (ex: Exception) {
                                        Log.w("MainActivity", "Failed to parse expense: ${doc.id}", ex)
                                        null
                                    }
                                } ?: emptyList()

                                // totalExpenses = sum of amounts from all loaded docs
                                totalExpenses = all.sumOf { it.amount }

                                // Sort by parsed display date descending; if parse fails for display string, fallback to createdAt
                                // This ensures correct ordering regardless of Firestore field type or missing values.
                                val sorted = all.sortedByDescending { exp ->
                                    parseDateString(exp.date)?.time ?: exp.createdAtMillis
                                }

                                // Show only the latest N transactions (recommended N = 5)
                                val latestCount = 5 // change to 6 if you prefer
                                transactions = sorted.take(latestCount)
                            }
                    } catch (ex: Exception) {
                        Log.e("MainActivity", "Failed to add expense listener: ${ex.message}", ex)
                    }

                    // INCOMES
                    try {
                        incomeListener.value = db.collection("users/$uid/incomes")
                            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, e ->
                                if (e != null) {
                                    Log.e("MainActivity", "Income error: ${e.message}", e)
                                    return@addSnapshotListener
                                }
                                totalIncomes = snapshot?.documents?.sumOf { doc ->
                                    doc.getDouble("amount") ?: doc.getLong("amount")?.toDouble() ?: 0.0
                                } ?: 0.0
                            }
                    } catch (ex: Exception) {
                        Log.e("MainActivity", "Failed to add income listener: ${ex.message}", ex)
                    }

                    onDispose {
                        try { userListener.value?.remove(); userListener.value = null } catch (_: Exception) {}
                        try { expenseListener.value?.remove(); expenseListener.value = null } catch (_: Exception) {}
                        try { incomeListener.value?.remove(); incomeListener.value = null } catch (_: Exception) {}
                    }
                }
            } // end DisposableEffect(uid)

            val startingBalance = userData?.startingBalance?.toDoubleOrNull() ?: 0.0
            val currentBalance = startingBalance + totalIncomes - totalExpenses
            val isNegative = currentBalance < 0

            // Negative Balance Alert (Only once!)
            LaunchedEffect(isNegative) {
                if (isNegative && !wasBalanceNegative) {
                    scope.launch {
                        NotificationCenter.show(
                            context = this@MainActivity,
                            title = "Negative Balance Alert!",
                            message = "Your wallet is now ₹${String.format(Locale.getDefault(), "%.0f", -currentBalance)} in the red!",
                            channelId = NotificationCenter.CHANNEL_ALERT,
                            priority = androidx.core.app.NotificationCompat.PRIORITY_HIGH,
                            color = 0xFFE53935.toInt(),
                            autoCancel = false
                        )
                    }
                    wasBalanceNegative = true
                } else if (!isNegative) {
                    wasBalanceNegative = false
                }
            }

            val themeMode = if (userData?.theme == "dark") ThemeMode.DARK else ThemeMode.LIGHT
            val currencySymbol = if (userData?.currency == "INR") "₹" else userData?.currency.orEmpty()

            TrackEasyTheme(themeMode = themeMode) {
                if (isLoading) {
                    TrackEasyLoadingScreen()
                } else if (userData == null || uid == null) {
                    ErrorScreen()
                } else {
                    // Update nav bar in Compose after userData loads.
                    // NOTE: Use app theme for system nav bar (dark/light) — do NOT use wallet color here.
                    SideEffect {
                        try {
                            val window = this@MainActivity.window
                            val opaqueNavColor = if (themeMode == ThemeMode.DARK) Color(0xFF000000) else Color(0xFFFFFFFF)

                            window.navigationBarColor = android.graphics.Color.argb(
                                255,
                                (opaqueNavColor.red * 255).toInt(),
                                (opaqueNavColor.green * 255).toInt(),
                                (opaqueNavColor.blue * 255).toInt()
                            )

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                try {
                                    window.navigationBarDividerColor = android.graphics.Color.argb(
                                        255,
                                        (opaqueNavColor.red * 255).toInt(),
                                        (opaqueNavColor.green * 255).toInt(),
                                        (opaqueNavColor.blue * 255).toInt()
                                    )
                                } catch (_: Exception) {}
                            }

                            val lightIcons = (opaqueNavColor.red + opaqueNavColor.green + opaqueNavColor.blue) / 3f > 0.7f
                            val controller = WindowInsetsControllerCompat(window, window.decorView)
                            controller.isAppearanceLightNavigationBars = lightIcons

                            // Ensure no translucent flags remain
                            try { window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION) } catch (_: Exception) {}
                        } catch (ex: Exception) {
                            Log.w("MainActivity", "Failed to apply navBar theme: ${ex.message}")
                        }
                    }

                    HomeScreen(
                        nickname = userData!!.nickname,
                        tagline = userData!!.tagline,
                        walletName = userData!!.walletName,
                        walletColor = try { Color(userData!!.walletColor.toColorInt()) } catch (_: Exception) { Color(0xFF4CAF50) },
                        income = totalIncomes,
                        expense = totalExpenses,
                        startingBalance = startingBalance,
                        currency = currencySymbol,
                        transactions = transactions,
                        salaryMap = userData!!.salary,
                        totalSalary = userData!!.totalSalary.toDoubleOrNull() ?: 0.0,
                        userData = userData!!
                    )
                }
            }

            if (showSettings) {
                Box(Modifier.fillMaxSize().background(Color(0x80000000))) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().wrapContentHeight().align(Alignment.Center),
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 8.dp
                    ) {
                        NotificationSettingsScreen(onDone = { showSettings = false })
                    }
                }
            }
        } // end setContent

        // Request notification permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            scheduleRandomNotifications()
        }
    } // end onCreate

    private fun scheduleRandomNotifications() {
        Log.d("MainActivity", "Scheduling 5 random notifications")
        val workManager = WorkManager.getInstance(this)
        val todayKey = java.text.SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(System.currentTimeMillis())

        // cancel previous day's jobs (explicit names)
        for (i in 0 until 5) {
            workManager.cancelUniqueWork("random_notification_${todayKey}_$i")
        }

        val endOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val maxDelay = (endOfDay - System.currentTimeMillis()).coerceAtLeast(0L)

        repeat(5) { index ->
            val randomDelay = if (maxDelay > 0) kotlin.random.Random.nextLong(0, maxDelay) else 0L
            val workRequest = OneTimeWorkRequestBuilder<RandomNotificationWorker>()
                .setInitialDelay(randomDelay, TimeUnit.MILLISECONDS)
                .addTag("random_notification_$index")
                .build()
            workManager.enqueueUniqueWork(
                "random_notification_${todayKey}_$index",
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
        }
        scheduleDailyReset()
    }

    private fun scheduleDailyReset() {
        Log.d("MainActivity", "Scheduling daily reset")
        val workManager = WorkManager.getInstance(this)
        val nextMidnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val delay = (nextMidnight.timeInMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val resetWorkRequest = OneTimeWorkRequestBuilder<DailyResetWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag("daily_reset")
            .build()
        workManager.enqueueUniqueWork("daily_reset", ExistingWorkPolicy.REPLACE, resetWorkRequest)
    }
}

/* ---------------------------- DATA MODELS ---------------------------- */

data class UserData(
    val nickname: String,
    val tagline: String,
    val walletName: String,
    val walletColor: String,
    val salary: Map<String, String>,
    val totalSalary: String,
    val startingBalance: String,
    val currency: String,
    val theme: String,
    val country: String,
    val phone: String,
    val notificationsEnabled: Boolean
) : java.io.Serializable

data class Expense(
    val amount: Double,
    val category: String,
    val note: String,
    val date: String, // formatted string for display
    val createdAtMillis: Long // for sorting fallback
)

/* ---------------------------- UI SCREENS ---------------------------- */

@Composable
fun TrackEasyLoadingScreen() {
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun ErrorScreen() {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Failed to load user data")
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            FirebaseAuth.getInstance().signOut()
            context.startActivity(Intent(context, LoginActivity::class.java))
            (context as? Activity)?.finish()
        }) { Text("Go to Login") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    nickname: String,
    tagline: String,
    walletName: String,
    walletColor: Color,
    income: Double,
    expense: Double,
    startingBalance: Double,
    currency: String,
    transactions: List<Expense>,
    salaryMap: Map<String, String>,
    totalSalary: Double,
    userData: UserData
) {
    val context = LocalContext.current
    var selectedItem by remember { mutableStateOf("Home") }
    var showPopup by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                modifier = Modifier.height(56.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        Icon(Icons.Outlined.Receipt, contentDescription = null, tint = walletColor, modifier = Modifier.size(24.dp))
//                        Spacer(Modifier.width(8.dp))
                        Text("Home", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            AppNavigationBar(
                selectedItem = selectedItem,
                onItemSelected = { item ->
                    selectedItem = item
                    when (item) {
                        "Analytics" -> context.startActivity(Intent(context, AnalyticsActivity::class.java))
                        "Budget" -> context.startActivity(Intent(context, BudgetActivity::class.java))
                        "Profile" -> context.startActivity(Intent(context, ProfileActivity::class.java))
                        "Planner" -> { }
                        else -> { }
                    }
                },
                walletColor = walletColor,
                onAddClick = { }
            )
        },
        contentWindowInsets = WindowInsets(0.dp)
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Hi, $nickname", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(tagline, color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }
            }
            item {
                WalletCard(
                    walletName = walletName,
                    walletColor = walletColor,
                    income = income,
                    expense = expense,
                    currency = currency,
                    startingBalance = startingBalance,
                    onWalletClick = { showPopup = true }
                )
            }
            item {
                TransactionsSection(transactions, currency) {
                    context.startActivity(Intent(context, TransactionsActivity::class.java))
                }
            }
        }
    }

    // Wallet Popup
    if (showPopup) {
        AlertDialog(
            onDismissRequest = { showPopup = false },
            confirmButton = {
                TextButton(onClick = { showPopup = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            },
            title = null,
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Filled.Notifications, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Wallet Details", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Salary Sources:", fontWeight = FontWeight.SemiBold)
                        salaryMap.forEach { (source, amount) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(source, fontWeight = FontWeight.Medium)
                                Text("$amount $currency", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    MaterialDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
                    Spacer(Modifier.height(16.dp))
                    InfoRow("Total Salary", "$currency${String.format(Locale.getDefault(), "%.0f", totalSalary)}", Color(0xFF4CAF50))
                    InfoRow("Wallet Balance", "$currency${String.format(Locale.getDefault(), "%.0f", startingBalance)}", MaterialTheme.colorScheme.primary)
                    InfoRow("Total Expenses", "$currency${String.format(Locale.getDefault(), "%.0f", expense)}", Color(0xFFE53935))
                    Spacer(Modifier.height(20.dp))
                    val spentPercent = if (startingBalance > 0) (expense / startingBalance).coerceIn(0.0, 1.0) else 0.0
                    Text("Expenses Usage", fontWeight = FontWeight.SemiBold)
                    MaterialLinearProgressIndicator(
                        progress = spentPercent.toFloat(),
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = when {
                            spentPercent < 0.5 -> Color(0xFF4CAF50)
                            spentPercent < 0.8 -> Color(0xFFFFA000)
                            else -> Color(0xFFE53935)
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("${(spentPercent * 100).toInt()}% of Wallet-Balance spent", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            showPopup = false
                            val intent = Intent(context, EditOnboardingActivity::class.java).apply {
                                putExtra("EXTRA_USER_DATA", userData)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Edit Profile", fontSize = 16.sp)
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        )
    }

    if (showSettings) {
        Box(Modifier.fillMaxSize().background(Color(0x80000000))) {
            Surface(
                modifier = Modifier.fillMaxWidth().wrapContentHeight().align(Alignment.Center),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 8.dp
            ) {
                NotificationSettingsScreen(onDone = { showSettings = false })
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = FontWeight.Medium)
        Text(value, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
fun WalletCard(
    walletName: String,
    walletColor: Color,
    income: Double,
    expense: Double,
    currency: String,
    startingBalance: Double,
    onWalletClick: () -> Unit
) {
    val balance = startingBalance + income - expense

    // Determine if the wallet background is dark or light
    val isDarkBackground = walletColor.luminance() < 0.5f

    // Choose high-contrast text colors that work on any background
    val primaryTextColor = if (isDarkBackground) Color.White else Color(0xFF1C1C1E)
    val secondaryTextColor = if (isDarkBackground) Color.White.copy(alpha = 0.75f) else Color(0xFF3C3C43).copy(alpha = 0.7f)

    // Universal colors for income/expense that work on ANY wallet color
    // Using white with opacity for dark backgrounds, and solid colors for light backgrounds
    val incomeColor = if (isDarkBackground) {
        Color(0xFF4ADE80) // Bright green for dark backgrounds
    } else {
        Color(0xFF16A34A) // Deep green for light backgrounds
    }

    val expenseColor = if (isDarkBackground) {
        Color(0xFFE53935) // Bright red/pink for dark backgrounds
    } else {
        Color(0xFFDC2626) // Deep red for light backgrounds
    }

    // Balance color based on positive/negative
    val balanceColor = if (balance >= 0) incomeColor else expenseColor

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(24.dp),
                spotColor = walletColor.copy(alpha = 0.3f)
            )
            .clickable(onClick = onWalletClick),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            walletColor,
                            walletColor.copy(alpha = 0.9f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(20.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Wallet Name
                Text(
                    text = walletName,
                    color = primaryTextColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.15.sp
                )

                // Balance with enhanced styling
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Total Balance",
                        color = secondaryTextColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "$currency${String.format(Locale.getDefault(), "%,.2f", balance)}",
                        color = balanceColor,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        style = MaterialTheme.typography.displaySmall
                    )
                }

                // Income and Expense Row with better contrast
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    // Income Column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Income Icon
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = incomeColor,
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = "Income",
                                color = secondaryTextColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "$currency${String.format(Locale.getDefault(), "%,.2f", income)}",
                            color = incomeColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        )
                    }

                    // Expense Column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Expense Icon
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = expenseColor,
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = "Expenses",
                                color = secondaryTextColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "$currency${String.format(Locale.getDefault(), "%,.2f", expense)}",
                            color = expenseColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        )
                    }
                }
            }
        }
    }
}

// Extension function to calculate luminance (if not already available)
fun Color.luminance(): Float {
    val red = this.red
    val green = this.green
    val blue = this.blue
    return 0.299f * red + 0.587f * green + 0.114f * blue
}

@Composable
fun TransactionsSection(
    transactions: List<Expense>,
    currency: String,
    onSeeAllClick: () -> Unit
) {
    val dateFormat = remember {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    }

    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Ensure title and See All stay on a single aligned row — title uses weight so it truncates nicely if needed.
            Text(
                text = "Recent Transactions",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onSeeAllClick) {
                Text("See All")
            }
        }
        if (transactions.isEmpty()) {
            Text(
                text = "No recent transactions",
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            transactions.forEach { tx ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = tx.category,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (tx.note.isNotBlank()) {
                                val displayNote = if (tx.note.length > 25) {
                                    tx.note.take(25) + "..."
                                } else {
                                    tx.note
                                }
                                Text(
                                    text = displayNote,
                                    fontSize = 12.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val parsedDate: Date? = parseDateString(tx.date)
                            val displayDate: String = if (parsedDate != null) {
                                dateFormat.format(parsedDate)
                            } else if (tx.date.isNotBlank()) {
                                tx.date
                            } else {
                                dateFormat.format(Date(tx.createdAtMillis))
                            }
                            Text(
                                text = displayDate,
                                fontSize = 11.sp,
                                color = Color.Gray.copy(alpha = 0.7f)
                            )
                        }
                        Text(
                            text = "-$currency${String.format(Locale.getDefault(), "%.0f", tx.amount)}",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE53935)
                        )
                    }
                }
            }
        }
    }
}
