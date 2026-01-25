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
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.IconButton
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
        Dialog(
            onDismissRequest = { showPopup = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(
                        onClick = { showPopup = false },
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxHeight(0.85f)
                        .clickable(
                            onClick = {},
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Header Section with Gradient
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            walletColor,
                                            walletColor.copy(alpha = 0.85f)
                                        ),
                                        start = Offset(0f, 0f),
                                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                                    )
                                )
                                .padding(24.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Close button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = { showPopup = false },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .background(
                                                Color.White.copy(alpha = 0.2f),
                                                CircleShape
                                            )
                                    ) {
                                        Text(
                                            text = "✕",
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                // Icon with glow effect
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .shadow(
                                            elevation = 12.dp,
                                            shape = RoundedCornerShape(20.dp),
                                            spotColor = Color.White.copy(alpha = 0.3f)
                                        )
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "💳",
                                        fontSize = 36.sp
                                    )
                                }

                                Spacer(Modifier.height(16.dp))

                                Text(
                                    text = "Wallet Details",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )

                                Text(
                                    text = walletName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Scrollable Content Section
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(vertical = 24.dp)
                        ) {
                            // Salary Sources Section
                            if (salaryMap.isNotEmpty()) {
                                item {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF4CAF50).copy(alpha = 0.15f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(text = "💰", fontSize = 14.sp)
                                            }
                                            Text(
                                                text = "Income Sources",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp
                                            )
                                        }

                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            salaryMap.forEach { (source, amount) ->
                                                Card(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = CardDefaults.cardColors(
                                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                                            alpha = 0.4f
                                                        )
                                                    ),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(14.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = source,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 14.sp
                                                        )
                                                        Text(
                                                            text = "$currency $amount",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 15.sp,
                                                            color = Color(0xFF4CAF50)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Financial Overview Cards
                            item {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = "📊", fontSize = 14.sp)
                                        }
                                        Text(
                                            text = "Financial Overview",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }

                                    // Stats Cards Grid
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        // Total Salary Card
                                        FinancialStatCard(
                                            icon = "💵",
                                            label = "Total Salary",
                                            amount = totalSalary,
                                            currency = currency,
                                            color = Color(0xFF4CAF50),
                                            iconBackground = Color(0xFF4CAF50).copy(alpha = 0.15f)
                                        )

                                        // Wallet Balance Card
                                        FinancialStatCard(
                                            icon = "💳",
                                            label = "Wallet Balance",
                                            amount = startingBalance,
                                            currency = currency,
                                            color = MaterialTheme.colorScheme.primary,
                                            iconBackground = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        )

                                        // Total Income Card
                                        FinancialStatCard(
                                            icon = "📈",
                                            label = "Total Income",
                                            amount = income,
                                            currency = currency,
                                            color = Color(0xFF2196F3),
                                            iconBackground = Color(0xFF2196F3).copy(alpha = 0.15f)
                                        )

                                        // Total Expenses Card
                                        FinancialStatCard(
                                            icon = "📉",
                                            label = "Total Expenses",
                                            amount = expense,
                                            currency = currency,
                                            color = Color(0xFFE53935),
                                            iconBackground = Color(0xFFE53935).copy(alpha = 0.15f)
                                        )
                                    }
                                }
                            }

                            // Expense Usage Progress
                            item {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFFFA000).copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = "⚡", fontSize = 14.sp)
                                        }
                                        Text(
                                            text = "Spending Analysis",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }

                                    val spentPercent = if (startingBalance > 0)
                                        (expense / startingBalance).coerceIn(0.0, 1.0) else 0.0

                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                                alpha = 0.4f
                                            )
                                        ),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Wallet Usage",
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp
                                                )
                                                Text(
                                                    text = "${(spentPercent * 100).toInt()}%",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 20.sp,
                                                    color = when {
                                                        spentPercent < 0.5 -> Color(0xFF4CAF50)
                                                        spentPercent < 0.8 -> Color(0xFFFFA000)
                                                        else -> Color(0xFFE53935)
                                                    }
                                                )
                                            }

                                            // Animated Progress Bar
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(12.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(spentPercent.toFloat())
                                                        .fillMaxHeight()
                                                        .clip(RoundedCornerShape(50))
                                                        .background(
                                                            brush = Brush.horizontalGradient(
                                                                colors = when {
                                                                    spentPercent < 0.5 -> listOf(
                                                                        Color(0xFF4CAF50),
                                                                        Color(0xFF66BB6A)
                                                                    )
                                                                    spentPercent < 0.8 -> listOf(
                                                                        Color(0xFFFFA000),
                                                                        Color(0xFFFFB74D)
                                                                    )
                                                                    else -> listOf(
                                                                        Color(0xFFE53935),
                                                                        Color(0xFFEF5350)
                                                                    )
                                                                }
                                                            )
                                                        )
                                                )
                                            }

                                            Text(
                                                text = when {
                                                    spentPercent < 0.5 -> "✓ You're doing great! Keep it up."
                                                    spentPercent < 0.8 -> "⚠ Watch your spending carefully."
                                                    else -> "⚠ High spending alert! Consider budgeting."
                                                },
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Action Button at Bottom
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(24.dp)
                        ) {
                            Button(
                                onClick = {
                                    showPopup = false
                                    val intent = Intent(context, EditOnboardingActivity::class.java).apply {
                                        putExtra("EXTRA_USER_DATA", userData)
                                    }
                                    context.startActivity(intent)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = walletColor
                                ),
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = 4.dp,
                                    pressedElevation = 8.dp
                                )
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = "✏️", fontSize = 18.sp)
                                    Text(
                                        text = "Edit Profile",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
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

    // Sophisticated color calculations for maximum contrast
    val isDarkBackground = walletColor.luminance() < 0.5f

    // Premium text colors with perfect contrast
    val primaryTextColor = if (isDarkBackground) Color.White else Color(0xFF1A1A1A)
    val secondaryTextColor = if (isDarkBackground)
        Color.White.copy(alpha = 0.85f) else Color(0xFF4A4A4A)
    val tertiaryTextColor = if (isDarkBackground)
        Color.White.copy(alpha = 0.65f) else Color(0xFF6B6B6B)

    // Dynamic accent colors that work on any background
    val incomeColor = if (isDarkBackground) Color(0xFF34D399) else Color(0xFF059669)
    val expenseColor = if (isDarkBackground) Color(0xFFF87171) else Color(0xFFDC2626)
    val balanceColor = if (balance >= 0) incomeColor else expenseColor

    // Subtle overlay for depth
    val overlayColor = if (isDarkBackground)
        Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.03f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(28.dp),
                spotColor = walletColor.copy(alpha = 0.4f),
                ambientColor = walletColor.copy(alpha = 0.2f)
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
                            walletColor.copy(alpha = 0.95f),
                            walletColor.copy(alpha = 0.88f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
        ) {
            // Decorative circles for visual interest
            Canvas(modifier = Modifier.matchParentSize()) {
                // Large circle - top right
                drawCircle(
                    color = overlayColor,
                    radius = size.width * 0.4f,
                    center = Offset(size.width * 1.1f, -size.height * 0.2f)
                )
                // Medium circle - bottom left
                drawCircle(
                    color = overlayColor,
                    radius = size.width * 0.3f,
                    center = Offset(-size.width * 0.1f, size.height * 1.1f)
                )
                // Small accent circle - middle right
                drawCircle(
                    color = overlayColor.copy(alpha = overlayColor.alpha * 0.5f),
                    radius = size.width * 0.15f,
                    center = Offset(size.width * 0.85f, size.height * 0.5f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Header: Wallet name with icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = walletName,
                            color = primaryTextColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp
                        )
                        Text(
                            text = "Personal Wallet",
                            color = tertiaryTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp
                        )
                    }

                    // Decorative dot pattern
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = primaryTextColor.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }

                // Main Balance Section
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Available Balance",
                        color = secondaryTextColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp
                    )

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = currency,
                            color = balanceColor.copy(alpha = 0.8f),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Text(
                            text = String.format(Locale.getDefault(), "%,.2f", balance),
                            color = balanceColor,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp,
                            style = MaterialTheme.typography.displaySmall
                        )
                    }

                    // Balance status indicator
                    if (balance < 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(expenseColor, CircleShape)
                            )
                            Text(
                                text = "Negative Balance",
                                color = expenseColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Divider with gradient
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    secondaryTextColor.copy(alpha = 0.3f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Income & Expense Row with modern cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Income Card
                    FinanceInfoCard(
                        modifier = Modifier.weight(1f),
                        label = "Income",
                        amount = income,
                        currency = currency,
                        color = incomeColor,
                        backgroundColor = if (isDarkBackground)
                            Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f),
                        isIncome = true
                    )

                    // Expense Card
                    FinanceInfoCard(
                        modifier = Modifier.weight(1f),
                        label = "Expenses",
                        amount = expense,
                        currency = currency,
                        color = expenseColor,
                        backgroundColor = if (isDarkBackground)
                            Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f),
                        isIncome = false
                    )
                }
            }
        }
    }
}

@Composable
fun FinanceInfoCard(
    modifier: Modifier = Modifier,
    label: String,
    amount: Double,
    currency: String,
    color: Color,
    backgroundColor: Color,
    isIncome: Boolean
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .padding(14.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Icon indicator
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncome) "↑" else "↓",
                        color = color,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = label,
                    color = color.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = currency,
                    color = color.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
                Text(
                    text = String.format(Locale.getDefault(), "%,.0f", amount),
                    color = color,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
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
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val todayFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val today = remember { todayFormat.format(Date()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Section Header with improved design
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Recent Transactions",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${transactions.size} transactions",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }

            TextButton(
                onClick = onSeeAllClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    text = "See All",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }

        if (transactions.isEmpty()) {
            // Enhanced Empty State
            EmptyTransactionState()
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                transactions.forEach { tx ->
                    EnhancedTransactionCard(
                        transaction = tx,
                        currency = currency,
                        isToday = tx.date == today,
                        dateFormat = dateFormat
                    )
                }
            }
        }
    }
}

@Composable
fun EnhancedTransactionCard(
    transaction: Expense,
    currency: String,
    isToday: Boolean,
    dateFormat: SimpleDateFormat
) {
    val categoryColor = getCategoryColor(transaction.category)
    val categoryIcon = getCategoryIcon2(transaction.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp,
            pressedElevation = 2.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left side: Icon + Details
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Category Icon with colored background
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(categoryColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = categoryIcon,
                        fontSize = 22.sp
                    )
                }

                // Transaction Details
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = transaction.category,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        // "Today" badge
                        if (isToday) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Today",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    }

                    // Note (if available)
                    if (transaction.note.isNotBlank()) {
                        Text(
                            text = if (transaction.note.length > 30) {
                                transaction.note.take(30) + "..."
                            } else {
                                transaction.note
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Normal
                        )
                    }

                    // Date
                    val parsedDate = parseDateString(transaction.date)
                    val displayDate = if (parsedDate != null) {
                        dateFormat.format(parsedDate)
                    } else if (transaction.date.isNotBlank()) {
                        transaction.date
                    } else {
                        dateFormat.format(Date(transaction.createdAtMillis))
                    }

                    Text(
                        text = displayDate,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Right side: Amount
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "-$currency${String.format(Locale.getDefault(), "%,.0f", transaction.amount)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFFE53935),
                    letterSpacing = (-0.3).sp
                )

                // Percentage or additional info (optional)
                Text(
                    text = "Expense",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFE53935).copy(alpha = 0.6f),
                    letterSpacing = 0.3.sp
                )
            }
        }
    }
}

@Composable
fun EmptyTransactionState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Empty state icon
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "📊",
                fontSize = 40.sp
            )
        }

        Text(
            text = "No Transactions Yet",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = "Start tracking your expenses\nto see them here",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 18.sp
        )
    }
}

// Helper function for category colors
fun getCategoryColor(category: String): Color {
    return when (category.lowercase()) {
        "food", "dining" -> Color(0xFFFF6B6B)
        "transport", "travel" -> Color(0xFF4ECDC4)
        "shopping" -> Color(0xFFFFBE0B)
        "entertainment" -> Color(0xFF9B59B6)
        "health", "medical" -> Color(0xFF3498DB)
        "education" -> Color(0xFF2ECC71)
        "bills", "utilities" -> Color(0xFFE67E22)
        "groceries" -> Color(0xFF16A085)
        "sports", "fitness" -> Color(0xFFF39C12)
        "personal" -> Color(0xFFE91E63)
        else -> Color(0xFF95A5A6)
    }
}

// Helper function for category icons
fun getCategoryIcon2(category: String): String {
    return when (category.lowercase()) {
        "food", "dining" -> "🍔"
        "transport", "travel" -> "🚗"
        "shopping" -> "🛍️"
        "entertainment" -> "🎬"
        "health", "medical" -> "⚕️"
        "education" -> "📚"
        "bills", "utilities" -> "💡"
        "groceries" -> "🛒"
        "sports", "fitness" -> "⚽"
        "personal" -> "👤"
        "savings" -> "💰"
        "investment" -> "📈"
        else -> "📝"
    }
}

// Helper Composable for Financial Stat Cards
@Composable
fun FinancialStatCard(
    icon: String,
    label: String,
    amount: Double,
    currency: String,
    color: Color,
    iconBackground: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = icon, fontSize = 18.sp)
                }
                Text(
                    text = label,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
            }
            Text(
                text = "$currency${String.format(Locale.getDefault(), "%,.0f", amount)}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = color
            )
        }
    }
}