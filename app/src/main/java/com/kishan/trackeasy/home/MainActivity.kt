package com.kishan.trackeasy.home

import com.kishan.trackeasy.analytics.AnalyticsActivity
import com.kishan.trackeasy.auth.LoginActivity
import com.kishan.trackeasy.budget.BudgetActivity
import com.kishan.trackeasy.expense.AddExpenseActivity
import com.kishan.trackeasy.expense.TransactionsActivity
import com.kishan.trackeasy.goals.GoalsActivity
import com.kishan.trackeasy.onboarding.EditOnboardingActivity
import com.kishan.trackeasy.profile.ProfileActivity

// import com.kishan.trackeasy.BuildConfig // Added Import
import android.Manifest
import android.app.Activity
import android.content.Context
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kishan.trackeasy.BuildConfig
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.components.PremiumDialogContainer
import com.kishan.trackeasy.ui.components.PlannerOptionCard
import com.kishan.trackeasy.ui.components.BannerAd
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.launch

/* ------------------------ Helpers: Parsing, Formatting & Safe Reads ------------------------ */

/** Formats extremely large numbers into a compact, readable string (e.g., 1.5M, 10B) */
fun formatAmount(amount: Double): String {
        val absVal = kotlin.math.abs(amount)
        return if (absVal >= 10_00_000) {
                com.kishan.trackeasy.utils.CurrencyUtils.formatCompactAmount(amount)
        } else {
                com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(amount)
        }
}

fun DocumentSnapshot.safeGetCreatedAtMillis(): Long {
        return when (val value = this["createdAt"]) {
                is Timestamp -> value.toDate().time
                is Long -> value
                is Number -> value.toLong()
                else -> System.currentTimeMillis()
        }
}

fun DocumentSnapshot.safeGetSavedDateString(): String {
        return when (val v = this["date"]) {
                is String -> v
                is Timestamp ->
                        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(v.toDate())
                else -> ""
        }
}

fun DocumentSnapshot.getDisplayDate(): String {
        return when (val rawDate = this["date"]) {
                is Timestamp ->
                        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                .format(rawDate.toDate())
                is String -> {
                        val patterns =
                                listOf(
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
                                        val sdf =
                                                SimpleDateFormat(p, Locale.getDefault()).apply {
                                                        isLenient = false
                                                }
                                        sdf.parse(rawDate)?.let {
                                                return SimpleDateFormat(
                                                                "dd MMM yyyy",
                                                                Locale.getDefault()
                                                        )
                                                        .format(it)
                                        }
                                } catch (e: Exception) {
                                        // Ignored parsing exceptions
                                }
                        }
                        rawDate
                }
                else ->
                        (this["createdAt"] as? Timestamp)?.toDate()?.let {
                                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(it)
                        }
                                ?: "Unknown Date"
        }
}

fun parseDateString(dateStr: String?): Date? {
        if (dateStr.isNullOrBlank()) return null
        val patterns =
                listOf(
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
                        val sdf =
                                SimpleDateFormat(p, Locale.getDefault()).apply { isLenient = false }
                        return sdf.parse(dateStr)
                } catch (e: ParseException) {
                        // Ignored parsing exceptions
                } catch (e: Exception) {
                        // Ignored exceptions
                }
        }
        return null
}

/* ------------------------ MainActivity ------------------------ */

class MainActivity : ComponentActivity() {
        private var wasBalanceNegative = false
        private val permissionLauncher =
                registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                        if (granted) Log.d("MainActivity", "Notification permission granted")
                        else Log.w("MainActivity", "Notification permission denied")
                }

        @Suppress("DEPRECATION")
        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                try {
                        val nightMode =
                                (resources.configuration.uiMode and
                                        Configuration.UI_MODE_NIGHT_MASK) ==
                                        Configuration.UI_MODE_NIGHT_YES
                        val defaultNavColor =
                                if (nightMode) android.graphics.Color.BLACK
                                else android.graphics.Color.WHITE
                        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
                        window.navigationBarColor = defaultNavColor
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                                window.navigationBarDividerColor = defaultNavColor
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                                try {
                                        window.isNavigationBarContrastEnforced = true
                                } catch (e: Exception) {
                                        android.util.Log.e(
                                                "MainActivity",
                                                "Error setting enforced contrast",
                                                e
                                        )
                                }
                        val controller = WindowInsetsControllerCompat(window, window.decorView)
                        controller.isAppearanceLightNavigationBars = !nightMode
                } catch (ex: Exception) {
                        Log.w(
                                "MainActivity",
                                "Failed to apply initial navBar default: ${ex.message}"
                        )
                }
                NotificationDispatcher.initialize(this)

                // 🔔 Android 13+ Notification Permission Request
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        if (ContextCompat.checkSelfPermission(
                                        this,
                                        Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                        ) {
                                ActivityCompat.requestPermissions(
                                        this,
                                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                        101
                                )
                        }
                }

                // ⏰ Android 12+ Exact Alarm Permission (for precise daily reminders)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val alarmManager =
                                getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                        if (!alarmManager.canScheduleExactAlarms()) {
                                android.app.AlertDialog.Builder(this)
                                        .setTitle("Enable Alarms & Reminders")
                                        .setMessage(
                                                "To ensure you receive daily expense reminders and goal updates on time, TrackEasy needs the 'Alarms & Reminders' permission. Please enable it in Settings."
                                        )
                                        .setPositiveButton("Open Settings") { _, _ ->
                                                try {
                                                        val intent =
                                                                Intent().apply {
                                                                        action =
                                                                                android.provider
                                                                                        .Settings
                                                                                        .ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                                                                        data =
                                                                                android.net.Uri
                                                                                        .fromParts(
                                                                                                "package",
                                                                                                packageName,
                                                                                                null
                                                                                        )
                                                                }
                                                        startActivity(intent)
                                                } catch (e: Exception) {
                                                        Log.e(
                                                                "MainActivity",
                                                                "Failed to open exact alarm settings",
                                                                e
                                                        )
                                                }
                                        }
                                        .setNegativeButton("Not Now", null)
                                        .show()
                        }
                }

                // 🚀 Track user activity for smart reminders
                kotlinx.coroutines.MainScope().launch {
                        com.kishan.trackeasy.notifications.NotificationStateTracker.markUserActive(
                                this@MainActivity
                        )
                }

                val destination = intent?.getStringExtra("destination")
                val goalIdFromNotification = intent?.getStringExtra("goalId")
                when (destination) {
                        "goals" -> {
                                startActivity(
                                        Intent(this, GoalsActivity::class.java).apply {
                                                goalIdFromNotification?.let {
                                                        putExtra("goalId", it)
                                                }
                                        }
                                )
                                finish()
                                return
                        }
                        "budget" -> {
                                startActivity(Intent(this, BudgetActivity::class.java))
                                finish()
                                return
                        }
                        "add_expense" -> {
                                startActivity(Intent(this, AddExpenseActivity::class.java))
                                finish()
                                return
                        }
                        "analytics" -> {
                                startActivity(Intent(this, AnalyticsActivity::class.java))
                                finish()
                                return
                        }
                // "home" → just load normally (no redirect needed)
                }
                setContent {
                        var userData by remember { mutableStateOf<UserData?>(null) }
                        var isLoading by remember { mutableStateOf(true) }
                        var totalExpenses by remember { mutableDoubleStateOf(0.0) }
                        var transactions by remember { mutableStateOf<List<Expense>>(emptyList()) }
                        var totalIncomes by remember { mutableDoubleStateOf(0.0) }
                        val uid = FirebaseAuth.getInstance().currentUser?.uid
                        val db = Firebase.firestore
                        val scope = rememberCoroutineScope()
                        val userListener = remember { mutableStateOf<ListenerRegistration?>(null) }
                        val expenseListener = remember {
                                mutableStateOf<ListenerRegistration?>(null)
                        }
                        val incomeListener = remember {
                                mutableStateOf<ListenerRegistration?>(null)
                        }
                        DisposableEffect(uid) {
                                if (uid == null) {
                                        isLoading = false
                                        onDispose {}
                                } else {
                                        isLoading = true
                                        try {
                                                userListener.value =
                                                        db.document("users/$uid")
                                                                .addSnapshotListener(
                                                                        MetadataChanges.INCLUDE
                                                                ) { snap, e ->
                                                                        if (e != null) {
                                                                                isLoading = false
                                                                                return@addSnapshotListener
                                                                        }
                                                                        if (snap != null &&
                                                                                        snap.exists()
                                                                        ) {
                                                                                @Suppress(
                                                                                        "UNCHECKED_CAST"
                                                                                )
                                                                                val salaryMapRaw =
                                                                                        snap.get(
                                                                                                "salary"
                                                                                        ) as?
                                                                                                Map<
                                                                                                        String,
                                                                                                        Any>
                                                                                                ?: emptyMap()
                                                                                val salaryMap =
                                                                                        salaryMapRaw
                                                                                                .mapValues {
                                                                                                        it.value
                                                                                                                .toString()
                                                                                                }
                                                                                val totalSalary =
                                                                                        salaryMap
                                                                                                .values
                                                                                                .sumOf {
                                                                                                        it.toDoubleOrNull()
                                                                                                                ?: 0.0
                                                                                                }
                                                                                userData =
                                                                                        UserData(
                                                                                                nickname =
                                                                                                        snap.getString(
                                                                                                                "nickname"
                                                                                                        )
                                                                                                                ?: "User",
                                                                                                tagline =
                                                                                                        snap.getString(
                                                                                                                "tagline"
                                                                                                        )
                                                                                                                ?: "Every Expense Under Control",
                                                                                                walletName =
                                                                                                        snap.getString(
                                                                                                                "walletName"
                                                                                                        )
                                                                                                                ?: "Wallet",
                                                                                                walletColor =
                                                                                                        snap.getString(
                                                                                                                "walletColor"
                                                                                                        )
                                                                                                                ?: "#4CAF50",
                                                                                                salary =
                                                                                                        salaryMap,
                                                                                                totalSalary =
                                                                                                        totalSalary
                                                                                                                .toString(),
                                                                                                startingBalance =
                                                                                                        snap.getString(
                                                                                                                "startingBalance"
                                                                                                        )
                                                                                                                ?: "0",
                                                                                                currency =
                                                                                                        snap.getString(
                                                                                                                "currency"
                                                                                                        )
                                                                                                                ?: "INR",
                                                                                                theme =
                                                                                                        snap.getString(
                                                                                                                "theme"
                                                                                                        )
                                                                                                                ?: "light",
                                                                                                country =
                                                                                                        snap.getString(
                                                                                                                "country"
                                                                                                        )
                                                                                                                ?: "",
                                                                                                phone =
                                                                                                        snap.getString(
                                                                                                                "phone"
                                                                                                        )
                                                                                                                ?: "",
                                                                                                notificationsEnabled =
                                                                                                        snap.getBoolean(
                                                                                                                "notificationsEnabled"
                                                                                                        )
                                                                                                                ?: true,
                                                                                                salaryDay =
                                                                                                        (snap.getLong(
                                                                                                                        "salaryDay"
                                                                                                                )
                                                                                                                ?.toInt())
                                                                                                                ?: 8,
                                                                                                userType =
                                                                                                        snap.getString(
                                                                                                                "userType"
                                                                                                        )
                                                                                                                ?: "normal"
                                                                                        )
                                                                        }
                                                                        isLoading = false
                                                                }
                                        } catch (e: Exception) {
                                                android.util.Log.e(
                                                        "MainActivity",
                                                        "Error fetching user data",
                                                        e
                                                )
                                                isLoading = false
                                        }
                                        try {
                                                expenseListener.value =
                                                        db.collection("users/$uid/expenses")
                                                                .orderBy(
                                                                        "date",
                                                                        Query.Direction.DESCENDING
                                                                )
                                                                .addSnapshotListener(
                                                                        MetadataChanges.INCLUDE
                                                                ) { snapshot, e ->
                                                                        if (e != null)
                                                                                return@addSnapshotListener
                                                                        val all =
                                                                                snapshot?.documents
                                                                                        ?.mapNotNull {
                                                                                                doc
                                                                                                ->
                                                                                                try {
                                                                                                        Expense(
                                                                                                                amount =
                                                                                                                        doc.getDouble(
                                                                                                                                "amount"
                                                                                                                        )
                                                                                                                                ?: doc.getLong(
                                                                                                                                                "amount"
                                                                                                                                        )
                                                                                                                                        ?.toDouble()
                                                                                                                                        ?: 0.0,
                                                                                                                category =
                                                                                                                        doc.getString(
                                                                                                                                "category"
                                                                                                                        )
                                                                                                                                ?: "Other",
                                                                                                                note =
                                                                                                                        doc.getString(
                                                                                                                                "note"
                                                                                                                        )
                                                                                                                                ?: "",
                                                                                                                date =
                                                                                                                        doc.getDisplayDate(),
                                                                                                                createdAtMillis =
                                                                                                                        doc.safeGetCreatedAtMillis()
                                                                                                        )
                                                                                                } catch (
                                                                                                        e:
                                                                                                                Exception) {
                                                                                                        null
                                                                                                }
                                                                                        }
                                                                                        ?: emptyList()
                                                                        totalExpenses =
                                                                                all.sumOf {
                                                                                        it.amount
                                                                                }
                                                                        val sorted =
                                                                                all
                                                                                        .sortedByDescending {
                                                                                                exp
                                                                                                ->
                                                                                                parseDateString(
                                                                                                                exp.date
                                                                                                        )
                                                                                                        ?.time
                                                                                                        ?: exp.createdAtMillis
                                                                                        }
                                                                        transactions =
                                                                                sorted.take(5)
                                                                }
                                        } catch (e: Exception) {
                                                android.util.Log.e(
                                                        "MainActivity",
                                                        "Error fetching user expenses",
                                                        e
                                                )
                                        }
                                        try {
                                                incomeListener.value =
                                                        db.collection("users/$uid/incomes")
                                                                .addSnapshotListener(
                                                                        MetadataChanges.INCLUDE
                                                                ) { snapshot, e ->
                                                                        if (e != null)
                                                                                return@addSnapshotListener
                                                                        totalIncomes =
                                                                                snapshot?.documents
                                                                                        ?.sumOf {
                                                                                                doc
                                                                                                ->
                                                                                                doc.getDouble(
                                                                                                        "amount"
                                                                                                )
                                                                                                        ?: doc.getLong(
                                                                                                                        "amount"
                                                                                                                )
                                                                                                                ?.toDouble()
                                                                                                                ?: 0.0
                                                                                        }
                                                                                        ?: 0.0
                                                                }
                                        } catch (e: Exception) {
                                                android.util.Log.e(
                                                        "MainActivity",
                                                        "Error fetching user incomes",
                                                        e
                                                )
                                        }
                                        onDispose {
                                                userListener.value?.remove()
                                                expenseListener.value?.remove()
                                                incomeListener.value?.remove()
                                        }
                                }
                        }
                        val startingBalance = userData?.startingBalance?.toDoubleOrNull() ?: 0.0
                        val currentBalance = startingBalance + totalIncomes - totalExpenses
                        val isNegative = currentBalance < 0
                        LaunchedEffect(isNegative) {
                                if (isNegative && !wasBalanceNegative) {
                                        scope.launch {
                                                NotificationDispatcher.dispatch(
                                                        context = this@MainActivity,
                                                        notification =
                                                                AppNotification.CriticalAlert(
                                                                        title =
                                                                                "Negative Balance Alert!",
                                                                        message =
                                                                                "Your wallet is now ${userData?.currency ?: "₹"}${formatAmount(-currentBalance)} in the red!"
                                                                )
                                                )
                                        }
                                        wasBalanceNegative = true
                                } else if (!isNegative) {
                                        wasBalanceNegative = false
                                }
                        }
                        val themeMode =
                                when (userData?.theme ) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }
                        val currencySymbol =
                                if (userData?.currency == "INR") "₹"
                                else userData?.currency.orEmpty()
                        TrackEasyTheme(themeMode = themeMode) {
                            if (isLoading) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                                com.kishan.trackeasy.ui.components.BalanceCardSkeleton()
                                                repeat(5) {
                                                        com.kishan.trackeasy.ui.components.TransactionItemSkeleton()
                                                }
                                        }
                                } else if (userData == null || uid == null) {
                                        ErrorScreen()
                                } else {
                                        SideEffect {
                                                @Suppress("DEPRECATION")
                                                try {
                                                        val window = this@MainActivity.window
                                                        val opaqueNavColor =
                                                                if (themeMode == ThemeMode.DARK)
                                                                        Color(0xFF000000)
                                                                else Color(0xFFFFFFFF)
                                                        window.navigationBarColor =
                                                                android.graphics.Color.argb(
                                                                        255,
                                                                        (opaqueNavColor.red * 255)
                                                                                .toInt(),
                                                                        (opaqueNavColor.green * 255)
                                                                                .toInt(),
                                                                        (opaqueNavColor.blue * 255)
                                                                                .toInt()
                                                                )
                                                        val lightIcons =
                                                                (opaqueNavColor.red +
                                                                        opaqueNavColor.green +
                                                                        opaqueNavColor.blue) / 3f >
                                                                        0.7f
                                                        val controller =
                                                                WindowInsetsControllerCompat(
                                                                        window,
                                                                        window.decorView
                                                                )
                                                        controller.isAppearanceLightNavigationBars =
                                                                lightIcons
                                                } catch (e: Exception) {
                                                        android.util.Log.e(
                                                                "MainActivity",
                                                                "Error setting navigation bar appearance",
                                                                e
                                                        )
                                                }
                                        }
                                        HomeScreen(
                                                nickname = userData!!.nickname,
                                                tagline = userData!!.tagline,
                                                walletName = userData!!.walletName,
                                                walletColor =
                                                        try {
                                                                Color(
                                                                        userData!!.walletColor
                                                                                .toColorInt()
                                                                )
                                                        } catch (e: Exception) {
                                                                Color(0xFF4CAF50)
                                                        },
                                                income = totalIncomes,
                                                expense = totalExpenses,
                                                startingBalance = startingBalance,
                                                currency = currencySymbol,
                                                transactions = transactions,
                                                salaryMap = userData!!.salary,
                                                totalSalary =
                                                        userData!!.totalSalary.toDoubleOrNull()
                                                                ?: 0.0,
                                                userData = userData!!
                                        )
                                }
                        }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                        this,
                                        Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
        }
        
        override fun onResume() {
                super.onResume()
                com.kishan.trackeasy.widget.WidgetScheduler.scheduleOneTimeUpdate(this)
        }

        override fun onNewIntent(intent: Intent) {
                super.onNewIntent(intent)
                setIntent(intent)
                val destination = intent.getStringExtra("destination")
                val goalId = intent.getStringExtra("goalId")
                when (destination) {
                        "goals" -> {
                                startActivity(
                                        Intent(this, GoalsActivity::class.java).apply {
                                                goalId?.let { putExtra("goalId", it) }
                                        }
                                )
                                finish()
                        }
                        "budget" -> {
                                startActivity(Intent(this, BudgetActivity::class.java))
                                finish()
                        }
                        "add_expense" -> {
                                startActivity(Intent(this, AddExpenseActivity::class.java))
                                finish()
                        }
                        "analytics" -> {
                                startActivity(Intent(this, AnalyticsActivity::class.java))
                                finish()
                        }
                // "home" → already on main, no redirect needed
                }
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
        val notificationsEnabled: Boolean,
        val salaryDay: Int = 8,
        val userType: String = "normal"
) : java.io.Serializable

data class Expense(
        val amount: Double,
        val category: String,
        val note: String,
        val date: String,
        val createdAtMillis: Long
)

/* ---------------------------- UI SCREENS ---------------------------- */

@Composable
fun TrackEasyLoadingScreen() {
        Column(
                modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 80.dp)
        ) {
                com.kishan.trackeasy.ui.components.BalanceCardSkeleton()
                Spacer(Modifier.height(16.dp))
                repeat(5) {
                        com.kishan.trackeasy.ui.components.TransactionItemSkeleton()
                }
        }
}

@Composable
fun ErrorScreen() {
        val context = LocalContext.current
        Column(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                Text("Failed to load user data")
                Spacer(Modifier.height(8.dp))
                Button(
                        onClick = {
                                FirebaseAuth.getInstance().signOut()
                                context.startActivity(Intent(context, LoginActivity::class.java))
                                (context as? Activity)?.finish()
                        }
                ) { Text("Go to Login") }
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
        var showProDialog by remember { mutableStateOf(false) }
        // UI Layout Configuration based on Screen width (Responsive Design)
        BoxWithConstraints(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        ) {
                // Detects if the device is a tablet or fold open
                val isWideScreen = this.maxWidth > 600.dp
                val maxContentWidth = if (isWideScreen) 600.dp else this.maxWidth
                Scaffold(
                        topBar = {
                                CenterAlignedTopAppBar(
                                        modifier = Modifier.height(56.dp),
                                        title = {
                                                Text(
                                                        "Home",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 20.sp
                                                )
                                        },
                                        colors =
                                                TopAppBarDefaults.centerAlignedTopAppBarColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme.surface,
                                                        titleContentColor =
                                                                MaterialTheme.colorScheme.onSurface
                                                ),
                                        actions = { }
                                )
                        },
                        bottomBar = {
                                AppNavigationBar(
                                        selectedItem = selectedItem,
                                        onItemSelected = { item ->
                                                selectedItem = item
                                                when (item) {
                                                        "Analytics" ->
                                                                context.startActivity(
                                                                        Intent(
                                                                                context,
                                                                                AnalyticsActivity::class
                                                                                        .java
                                                                        )
                                                                )
                                                        "Budget" ->
                                                                context.startActivity(
                                                                        Intent(
                                                                                context,
                                                                                BudgetActivity::class
                                                                                        .java
                                                                        )
                                                                )
                                                        "Profile" ->
                                                                context.startActivity(
                                                                        Intent(
                                                                                context,
                                                                                ProfileActivity::class
                                                                                        .java
                                                                        )
                                                                )
                                                }
                                        },
                                        walletColor = walletColor,
                                        onAddClick = {}
                                )
                        },
                        contentWindowInsets = WindowInsets(0.dp)
                ) { padding ->
                        // Parent container to center content on wide screens
                        Box(
                                modifier = Modifier.fillMaxSize().padding(padding),
                                contentAlignment = Alignment.TopCenter
                        ) {
                                LazyColumn(
                                        modifier = Modifier.width(maxContentWidth).fillMaxHeight()
                                ) {
                                        item {
                                                Column(
                                                        Modifier.padding(
                                                                horizontal = 16.dp,
                                                                vertical = 8.dp
                                                        )
                                                ) {
                                                        Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                        Text(
                                                                                "Hi, $nickname",
                                                                                fontSize = 20.sp,
                                                                                fontWeight = FontWeight.Bold,
                                                                                maxLines = 1,
                                                                                overflow = TextOverflow.Ellipsis
                                                                        )
                                                                        Text(
                                                                                tagline,
                                                                                color = Color.Gray,
                                                                                fontSize = 14.sp,
                                                                                maxLines = 1,
                                                                                overflow = TextOverflow.Ellipsis
                                                                        )
                                                                }
                                                                IconButton(
                                                                        onClick = {
                                                                                if (userData.userType == "pro") {
                                                                                        context.startActivity(Intent(context, com.kishan.trackeasy.ai.ui.AiChatActivity::class.java))
                                                                                } else {
                                                                                        showProDialog = true
                                                                                }
                                                                        },
                                                                        modifier = Modifier.size(48.dp)
                                                                ) {
                                                                        com.kishan.trackeasy.ai.ui.AiLogoAnimation(
                                                                                modifier = Modifier.size(38.dp),
                                                                                isThinking = false
                                                                        )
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
                                        if (userData.userType.lowercase() != "pro") {
                                                item {
                                                        Box(
                                                                modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                                                        .clip(RoundedCornerShape(12.dp))
                                                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                BannerAd(modifier = Modifier.padding(4.dp))
                                                        }
                                                }
                                        }
                                        item {
                                                TransactionsSection(transactions, currency) {
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        TransactionsActivity::class
                                                                                .java
                                                                )
                                                        )
                                                }
                                        }
                                        // --- DEBUG PANEL ---
                                        // ------------------
                                }
                        }
                }
                // Wallet Popup - Handled Responsively
                if (showPopup) {
                        Dialog(
                                onDismissRequest = { showPopup = false },
                                properties =
                                        DialogProperties(
                                                usePlatformDefaultWidth = false,
                                                dismissOnBackPress = true,
                                                dismissOnClickOutside = true
                                        )
                        ) {
                                Box(
                                        modifier =
                                                Modifier.fillMaxSize()
                                                        .background(Color.Black.copy(alpha = 0.6f))
                                                        .clickable(
                                                                onClick = { showPopup = false },
                                                                indication = null,
                                                                interactionSource =
                                                                        remember {
                                                                                MutableInteractionSource()
                                                                        }
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Card(
                                                modifier =
                                                        Modifier.fillMaxWidth(
                                                                        if (isWideScreen) 0.6f
                                                                        else 0.92f
                                                                ) // Prevents popup from stretching
                                                                // // on tablets
                                                                .fillMaxHeight(0.85f)
                                                                .clickable(
                                                                        onClick = {},
                                                                        indication = null,
                                                                        interactionSource =
                                                                                remember {
                                                                                        MutableInteractionSource()
                                                                                }
                                                                ),
                                                shape = RoundedCornerShape(28.dp),
                                                colors =
                                                        CardDefaults.cardColors(
                                                                containerColor =
                                                                        MaterialTheme.colorScheme
                                                                                .surface
                                                        ),
                                                elevation =
                                                        CardDefaults.cardElevation(
                                                                defaultElevation = 24.dp
                                                        )
                                        ) {
                                                Column(modifier = Modifier.fillMaxSize()) {
                                                        // Header Section with Gradient
                                                        Box(
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .background(
                                                                                        brush =
                                                                                                Brush.linearGradient(
                                                                                                        colors =
                                                                                                                listOf(
                                                                                                                        walletColor,
                                                                                                                        walletColor
                                                                                                                                .copy(
                                                                                                                                        alpha =
                                                                                                                                                0.85f
                                                                                                                                )
                                                                                                                ),
                                                                                                        start =
                                                                                                                Offset(
                                                                                                                        0f,
                                                                                                                        0f
                                                                                                                ),
                                                                                                        end =
                                                                                                                Offset(
                                                                                                                        Float.POSITIVE_INFINITY,
                                                                                                                        Float.POSITIVE_INFINITY
                                                                                                                )
                                                                                                )
                                                                                )
                                                                                .padding(24.dp)
                                                        ) {
                                                                Column(
                                                                        horizontalAlignment =
                                                                                Alignment
                                                                                        .CenterHorizontally,
                                                                        modifier =
                                                                                Modifier.fillMaxWidth()
                                                                ) {
                                                                        Row(
                                                                                modifier =
                                                                                        Modifier.fillMaxWidth(),
                                                                                horizontalArrangement =
                                                                                        Arrangement
                                                                                                .End
                                                                        ) {
                                                                                IconButton(
                                                                                        onClick = {
                                                                                                showPopup =
                                                                                                        false
                                                                                        },
                                                                                        modifier =
                                                                                                Modifier.size(
                                                                                                                32.dp
                                                                                                        )
                                                                                                        .background(
                                                                                                                Color.White
                                                                                                                        .copy(
                                                                                                                                alpha =
                                                                                                                                        0.2f
                                                                                                                        ),
                                                                                                                CircleShape
                                                                                                        )
                                                                                ) {
                                                                                        Text(
                                                                                                text =
                                                                                                        "✕",
                                                                                                color =
                                                                                                        Color.White,
                                                                                                fontSize =
                                                                                                        18.sp,
                                                                                                fontWeight =
                                                                                                        FontWeight
                                                                                                                .Bold
                                                                                        )
                                                                                }
                                                                        }
                                                                        Spacer(
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                        )
                                                                        Box(
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                        72.dp
                                                                                                )
                                                                                                .shadow(
                                                                                                        elevation =
                                                                                                                12.dp,
                                                                                                        shape =
                                                                                                                RoundedCornerShape(
                                                                                                                        20.dp
                                                                                                                ),
                                                                                                        spotColor =
                                                                                                                Color.White
                                                                                                                        .copy(
                                                                                                                                alpha =
                                                                                                                                        0.3f
                                                                                                                        )
                                                                                                )
                                                                                                .clip(
                                                                                                        RoundedCornerShape(
                                                                                                                20.dp
                                                                                                        )
                                                                                                )
                                                                                                .background(
                                                                                                        Color.White
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.2f
                                                                                                                )
                                                                                                ),
                                                                                contentAlignment =
                                                                                        Alignment
                                                                                                .Center
                                                                        ) {
                                                                                Text(
                                                                                        text = "💳",
                                                                                        fontSize =
                                                                                                36.sp
                                                                                )
                                                                        }
                                                                        Spacer(
                                                                                Modifier.height(
                                                                                        16.dp
                                                                                )
                                                                        )
                                                                        Text(
                                                                                text =
                                                                                        "Wallet Details",
                                                                                style =
                                                                                        MaterialTheme
                                                                                                .typography
                                                                                                .headlineSmall,
                                                                                fontWeight =
                                                                                        FontWeight
                                                                                                .Bold,
                                                                                color = Color.White
                                                                        )
                                                                        Text(
                                                                                text = walletName,
                                                                                style =
                                                                                        MaterialTheme
                                                                                                .typography
                                                                                                .bodyMedium,
                                                                                color =
                                                                                        Color.White
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.85f
                                                                                                ),
                                                                                fontWeight =
                                                                                        FontWeight
                                                                                                .Medium,
                                                                                maxLines = 1,
                                                                                overflow =
                                                                                        TextOverflow
                                                                                                .Ellipsis
                                                                        )
                                                                }
                                                        }
                                                        // Scrollable Content
                                                        LazyColumn(
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .weight(1f)
                                                                                .padding(
                                                                                        horizontal =
                                                                                                24.dp
                                                                                ),
                                                                verticalArrangement =
                                                                        Arrangement.spacedBy(20.dp),
                                                                contentPadding =
                                                                        PaddingValues(
                                                                                vertical = 24.dp
                                                                        )
                                                        ) {
                                                                if (salaryMap.isNotEmpty()) {
                                                                        item {
                                                                                Column(
                                                                                        verticalArrangement =
                                                                                                Arrangement
                                                                                                        .spacedBy(
                                                                                                                12.dp
                                                                                                        )
                                                                                ) {
                                                                                        Row(
                                                                                                verticalAlignment =
                                                                                                        Alignment
                                                                                                                .CenterVertically,
                                                                                                horizontalArrangement =
                                                                                                        Arrangement
                                                                                                                .spacedBy(
                                                                                                                        8.dp
                                                                                                                )
                                                                                        ) {
                                                                                                Box(
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                                28.dp
                                                                                                                        )
                                                                                                                        .clip(
                                                                                                                                CircleShape
                                                                                                                        )
                                                                                                                        .background(
                                                                                                                                Color(
                                                                                                                                                0xFF4CAF50
                                                                                                                                        )
                                                                                                                                        .copy(
                                                                                                                                                alpha =
                                                                                                                                                        0.15f
                                                                                                                                        )
                                                                                                                        ),
                                                                                                        contentAlignment =
                                                                                                                Alignment
                                                                                                                        .Center
                                                                                                ) {
                                                                                                        Text(
                                                                                                                "💰",
                                                                                                                fontSize =
                                                                                                                        14.sp
                                                                                                        )
                                                                                                }
                                                                                                Text(
                                                                                                        text =
                                                                                                                "Income Sources",
                                                                                                        fontWeight =
                                                                                                                FontWeight
                                                                                                                        .Bold,
                                                                                                        fontSize =
                                                                                                                16.sp
                                                                                                )
                                                                                        }
                                                                                        Column(
                                                                                                verticalArrangement =
                                                                                                        Arrangement
                                                                                                                .spacedBy(
                                                                                                                        10.dp
                                                                                                                )
                                                                                        ) {
                                                                                                salaryMap
                                                                                                        .forEach {
                                                                                                                (
                                                                                                                        source,
                                                                                                                        amount)
                                                                                                                ->
                                                                                                                Card(
                                                                                                                        modifier =
                                                                                                                                Modifier.fillMaxWidth(),
                                                                                                                        colors =
                                                                                                                                CardDefaults
                                                                                                                                        .cardColors(
                                                                                                                                                containerColor =
                                                                                                                                                        MaterialTheme
                                                                                                                                                                .colorScheme
                                                                                                                                                                .surfaceVariant
                                                                                                                                                                .copy(
                                                                                                                                                                        alpha =
                                                                                                                                                                                0.4f
                                                                                                                                                                )
                                                                                                                                        ),
                                                                                                                        shape =
                                                                                                                                RoundedCornerShape(
                                                                                                                                        12.dp
                                                                                                                                )
                                                                                                                ) {
                                                                                                                        Row(
                                                                                                                                modifier =
                                                                                                                                        Modifier.fillMaxWidth()
                                                                                                                                                .padding(
                                                                                                                                                        14.dp
                                                                                                                                                ),
                                                                                                                                horizontalArrangement =
                                                                                                                                        Arrangement
                                                                                                                                                .SpaceBetween,
                                                                                                                                verticalAlignment =
                                                                                                                                        Alignment
                                                                                                                                                .CenterVertically
                                                                                                                        ) {
                                                                                                                                Text(
                                                                                                                                        text =
                                                                                                                                                source,
                                                                                                                                        fontWeight =
                                                                                                                                                FontWeight
                                                                                                                                                        .Medium,
                                                                                                                                        fontSize =
                                                                                                                                                14.sp,
                                                                                                                                        modifier =
                                                                                                                                                Modifier.weight(
                                                                                                                                                        1f
                                                                                                                                                ),
                                                                                                                                        maxLines =
                                                                                                                                                1,
                                                                                                                                        overflow =
                                                                                                                                                TextOverflow
                                                                                                                                                        .Ellipsis
                                                                                                                                )
                                                                                                                                val formattedAmount =
                                                                                                                                        amount.toDoubleOrNull()
                                                                                                                                                ?.let {
                                                                                                                                                        formatAmount(
                                                                                                                                                                it
                                                                                                                                                        )
                                                                                                                                                }
                                                                                                                                                ?: amount
                                                                                                                                Text(
                                                                                                                                        text =
                                                                                                                                                "$currency $formattedAmount",
                                                                                                                                        fontWeight =
                                                                                                                                                FontWeight
                                                                                                                                                        .Bold,
                                                                                                                                        fontSize =
                                                                                                                                                15.sp,
                                                                                                                                        color =
                                                                                                                                                Color(
                                                                                                                                                        0xFF4CAF50
                                                                                                                                                ),
                                                                                                                                        maxLines =
                                                                                                                                                1
                                                                                                                                )
                                                                                                                        }
                                                                                                                }
                                                                                                        }
                                                                                        }
                                                                                }
                                                                        }
                                                                }
                                                                item {
                                                                        Column(
                                                                                verticalArrangement =
                                                                                        Arrangement
                                                                                                .spacedBy(
                                                                                                        12.dp
                                                                                                )
                                                                        ) {
                                                                                Row(
                                                                                        verticalAlignment =
                                                                                                Alignment
                                                                                                        .CenterVertically,
                                                                                        horizontalArrangement =
                                                                                                Arrangement
                                                                                                        .spacedBy(
                                                                                                                8.dp
                                                                                                        )
                                                                                ) {
                                                                                        Box(
                                                                                                modifier =
                                                                                                        Modifier.size(
                                                                                                                        28.dp
                                                                                                                )
                                                                                                                .clip(
                                                                                                                        CircleShape
                                                                                                                )
                                                                                                                .background(
                                                                                                                        MaterialTheme
                                                                                                                                .colorScheme
                                                                                                                                .primary
                                                                                                                                .copy(
                                                                                                                                        alpha =
                                                                                                                                                0.15f
                                                                                                                                )
                                                                                                                ),
                                                                                                contentAlignment =
                                                                                                        Alignment
                                                                                                                .Center
                                                                                        ) {
                                                                                                Text(
                                                                                                        "📊",
                                                                                                        fontSize =
                                                                                                                14.sp
                                                                                                )
                                                                                        }
                                                                                        Text(
                                                                                                text =
                                                                                                        "Financial Overview",
                                                                                                fontWeight =
                                                                                                        FontWeight
                                                                                                                .Bold,
                                                                                                fontSize =
                                                                                                        16.sp
                                                                                        )
                                                                                }
                                                                                Column(
                                                                                        verticalArrangement =
                                                                                                Arrangement
                                                                                                        .spacedBy(
                                                                                                                10.dp
                                                                                                        )
                                                                                ) {
                                                                                        FinancialStatCard(
                                                                                                icon =
                                                                                                        "💵",
                                                                                                label =
                                                                                                        "Total Salary",
                                                                                                amount =
                                                                                                        totalSalary,
                                                                                                currency =
                                                                                                        currency,
                                                                                                color =
                                                                                                        Color(
                                                                                                                0xFF4CAF50
                                                                                                        ),
                                                                                                iconBackground =
                                                                                                        Color(
                                                                                                                        0xFF4CAF50
                                                                                                                )
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.15f
                                                                                                                )
                                                                                        )
                                                                                        FinancialStatCard(
                                                                                                icon =
                                                                                                        "💳",
                                                                                                label =
                                                                                                        "Wallet Balance",
                                                                                                amount =
                                                                                                        startingBalance,
                                                                                                currency =
                                                                                                        currency,
                                                                                                color =
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .primary,
                                                                                                iconBackground =
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .primary
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.15f
                                                                                                                )
                                                                                        )
                                                                                        FinancialStatCard(
                                                                                                icon =
                                                                                                        "📈",
                                                                                                label =
                                                                                                        "Total Income",
                                                                                                amount =
                                                                                                        income,
                                                                                                currency =
                                                                                                        currency,
                                                                                                color =
                                                                                                        Color(
                                                                                                                0xFF2196F3
                                                                                                        ),
                                                                                                iconBackground =
                                                                                                        Color(
                                                                                                                        0xFF2196F3
                                                                                                                )
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.15f
                                                                                                                )
                                                                                        )
                                                                                        FinancialStatCard(
                                                                                                icon =
                                                                                                        "📉",
                                                                                                label =
                                                                                                        "Total Expenses",
                                                                                                amount =
                                                                                                        expense,
                                                                                                currency =
                                                                                                        currency,
                                                                                                color =
                                                                                                        Color(
                                                                                                                0xFFE53935
                                                                                                        ),
                                                                                                iconBackground =
                                                                                                        Color(
                                                                                                                        0xFFE53935
                                                                                                                )
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.15f
                                                                                                                )
                                                                                        )
                                                                                }
                                                                        }
                                                                }
                                                        }
                                                        Box(
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .background(
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .surface
                                                                                )
                                                                                .padding(24.dp)
                                                        ) {
                                                                Button(
                                                                        onClick = {
                                                                                showPopup = false
                                                                                context.startActivity(
                                                                                        Intent(
                                                                                                        context,
                                                                                                        EditOnboardingActivity::class
                                                                                                                .java
                                                                                                )
                                                                                                .apply {
                                                                                                        putExtra(
                                                                                                                "EXTRA_USER_DATA",
                                                                                                                userData
                                                                                                        )
                                                                                                }
                                                                                )
                                                                        },
                                                                        modifier =
                                                                                Modifier.fillMaxWidth()
                                                                                        .height(
                                                                                                54.dp
                                                                                        ),
                                                                        shape =
                                                                                RoundedCornerShape(
                                                                                        16.dp
                                                                                ),
                                                                        colors =
                                                                                ButtonDefaults
                                                                                        .buttonColors(
                                                                                                containerColor =
                                                                                                        walletColor
                                                                                        )
                                                                ) {
                                                                        Row(
                                                                                horizontalArrangement =
                                                                                        Arrangement
                                                                                                .spacedBy(
                                                                                                        8.dp
                                                                                                ),
                                                                                verticalAlignment =
                                                                                        Alignment
                                                                                                .CenterVertically
                                                                        ) {
                                                                                Text(
                                                                                        text = "✏️",
                                                                                        fontSize =
                                                                                                18.sp
                                                                                )
                                                                                Text(
                                                                                        text =
                                                                                                "Edit Profile",
                                                                                        fontSize =
                                                                                                16.sp,
                                                                                        fontWeight =
                                                                                                FontWeight
                                                                                                        .Bold
                                                                                )
                                                                        }
                                                                }
                                                        }
                                                }
                                        }
                                }
                                
                        }
                }
                
                if (showProDialog) {
                        androidx.compose.ui.window.Dialog(
                                onDismissRequest = { showProDialog = false },
                                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                                PremiumDialogContainer(
                                        title = "TrackEasy AI",
                                        subtitle = "Pro Feature",
                                        walletColor = walletColor,
                                        isDarkTheme = false,
                                        onDismiss = { showProDialog = false }
                                ) {
                                        PlannerOptionCard(
                                                modifier = Modifier.fillMaxWidth(),
                                                icon = Icons.Default.Star,
                                                title = "Upgrade to Pro",
                                                description = "Get full access to your personal AI Financial Assistant.",
                                                backgroundColor = walletColor,
                                                isDarkTheme = false,
                                                onClick = { showProDialog = false }
                                        )
                                }
                        }
                }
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

        // Determine contrast based on the background color's luminance
        val isDarkBackground = walletColor.luminance() < 0.5f

        // High contrast text colors for maximum readability
        val primaryTextColor = if (isDarkBackground) Color.White else Color(0xFF1A1A1A)
        val secondaryTextColor =
                if (isDarkBackground) Color.White.copy(alpha = 0.85f) else Color(0xFF4A4A4A)
        val tertiaryTextColor =
                if (isDarkBackground) Color.White.copy(alpha = 0.65f) else Color(0xFF6B6B6B)

        // Tweak the red/green so they look good as accent colors
        val incomeIconColor =
                if (isDarkBackground) Color(0xFF6EE7B7)
                else Color(0xFF059669) // Brighter on dark, deeper on light
        val expenseIconColor = if (isDarkBackground) Color(0xFFFCA5A5) else Color(0xFFDC2626)

        val overlayColor =
                if (isDarkBackground) Color.White.copy(alpha = 0.05f)
                else Color.Black.copy(alpha = 0.03f)

        Card(
                modifier =
                        Modifier.fillMaxWidth()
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
                        modifier =
                                Modifier.background(
                                        brush =
                                                Brush.linearGradient(
                                                        colors =
                                                                listOf(
                                                                        walletColor,
                                                                        walletColor.copy(
                                                                                alpha = 0.95f
                                                                        ),
                                                                        walletColor.copy(
                                                                                alpha = 0.88f
                                                                        )
                                                                ),
                                                        start = Offset(0f, 0f),
                                                        end =
                                                                Offset(
                                                                        Float.POSITIVE_INFINITY,
                                                                        Float.POSITIVE_INFINITY
                                                                )
                                                ),
                                        shape = RoundedCornerShape(28.dp)
                                )
                ) {
                        // Background decorations...
                        Canvas(modifier = Modifier.matchParentSize()) {
                                drawCircle(
                                        color = overlayColor,
                                        radius = size.width * 0.4f,
                                        center = Offset(size.width * 1.1f, -size.height * 0.2f)
                                )
                                drawCircle(
                                        color = overlayColor,
                                        radius = size.width * 0.3f,
                                        center = Offset(-size.width * 0.1f, size.height * 1.1f)
                                )
                                drawCircle(
                                        color =
                                                overlayColor.copy(
                                                        alpha = overlayColor.alpha * 0.5f
                                                ),
                                        radius = size.width * 0.15f,
                                        center = Offset(size.width * 0.85f, size.height * 0.5f)
                                )
                        }

                        Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                                // Header Row
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Column(
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier.weight(1f)
                                        ) {
                                                Text(
                                                        text = walletName,
                                                        color = primaryTextColor,
                                                        fontSize = 22.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                        text = "Personal Wallet",
                                                        color = tertiaryTextColor,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                repeat(3) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.size(8.dp)
                                                                                .background(
                                                                                        color =
                                                                                                primaryTextColor
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.3f
                                                                                                        ),
                                                                                        shape =
                                                                                                CircleShape
                                                                                )
                                                        )
                                                }
                                        }
                                }

                                // Balance Section
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                                text = "Available Balance",
                                                color = secondaryTextColor,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                        )
                                        Row(
                                                verticalAlignment = Alignment.Bottom,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                                Text(
                                                        text = currency,
                                                        color = primaryTextColor.copy(alpha = 0.8f),
                                                        fontSize = 24.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(bottom = 4.dp)
                                                )
                                                Text(
                                                        text = formatAmount(balance),
                                                        color = primaryTextColor, // Always use high
                                                        // contrast for
                                                        // the main
                                                        // balance
                                                        fontSize = 38.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style =
                                                                MaterialTheme.typography
                                                                        .displaySmall
                                                )
                                        }
                                }

                                // Divider
                                Box(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .height(1.dp)
                                                        .background(
                                                                Brush.horizontalGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        Color.Transparent,
                                                                                        secondaryTextColor
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.3f
                                                                                                ),
                                                                                        Color.Transparent
                                                                                )
                                                                )
                                                        )
                                )

                                // Income/Expense Row
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                        FinanceInfoCard(
                                                modifier = Modifier.weight(1f),
                                                label = "Income",
                                                amount = income,
                                                currency = currency,
                                                textColor =
                                                        primaryTextColor, // Pass the high contrast
                                                // text color
                                                iconColor =
                                                        incomeIconColor, // Pass the accent color
                                                backgroundColor =
                                                        if (isDarkBackground)
                                                                Color.White.copy(alpha = 0.08f)
                                                        else Color.Black.copy(alpha = 0.04f),
                                                isIncome = true
                                        )
                                        FinanceInfoCard(
                                                modifier = Modifier.weight(1f),
                                                label = "Expenses",
                                                amount = expense,
                                                currency = currency,
                                                textColor = primaryTextColor,
                                                iconColor = expenseIconColor,
                                                backgroundColor =
                                                        if (isDarkBackground)
                                                                Color.White.copy(alpha = 0.08f)
                                                        else Color.Black.copy(alpha = 0.04f),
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
        textColor: Color, // New parameter for text
        iconColor: Color, // New parameter for the red/green arrow
        backgroundColor: Color,
        isIncome: Boolean
) {
        Box(
                modifier =
                        modifier.clip(RoundedCornerShape(16.dp))
                                .background(backgroundColor)
                                .padding(14.dp)
        ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                                // The Red/Green is only applied here to the Icon box
                                Box(
                                        modifier =
                                                Modifier.size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(iconColor.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Text(
                                                text = if (isIncome) "↑" else "↓",
                                                color = iconColor,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                        )
                                }
                                Text(
                                        text = label,
                                        color = textColor.copy(alpha = 0.9f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                        Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                                Text(
                                        text = currency,
                                        color = textColor.copy(alpha = 0.7f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                )
                                Text(
                                        text = formatAmount(amount),
                                        color = textColor, // Numbers use high-contrast text color
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                }
        }
}

@Composable
fun TransactionsSection(transactions: List<Expense>, currency: String, onSeeAllClick: () -> Unit) {
        val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
        val todayFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
        val today = remember { todayFormat.format(Date()) }
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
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
                                        color =
                                                MaterialTheme.colorScheme.onBackground.copy(
                                                        alpha = 0.6f
                                                )
                                )
                        }
                        TextButton(onClick = onSeeAllClick, shape = RoundedCornerShape(12.dp)) {
                                Text(
                                        text = "See All",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                )
                        }
                }
                if (transactions.isEmpty()) {
                        EmptyTransactionState()
                } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        Card(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
        ) {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        // Left column (Icon + Text) wrapped in weight so it constraints against //
                        // amount text
                        Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(48.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(
                                                                getCategoryColor(
                                                                                transaction.category
                                                                        )
                                                                        .copy(alpha = 0.12f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Text(
                                                text = getCategoryIcon2(transaction.category),
                                                fontSize = 22.sp
                                        )
                                }
                                Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth()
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
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isToday) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.clip(
                                                                                        RoundedCornerShape(
                                                                                                6.dp
                                                                                        )
                                                                                )
                                                                                .background(
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.12f
                                                                                                )
                                                                                )
                                                                                .padding(
                                                                                        horizontal =
                                                                                                6.dp,
                                                                                        vertical =
                                                                                                2.dp
                                                                                )
                                                        ) {
                                                                Text(
                                                                        text = "Today",
                                                                        fontSize = 9.sp,
                                                                        fontWeight =
                                                                                FontWeight.Bold,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .primary
                                                                )
                                                        }
                                                }
                                        }
                                        if (transaction.note.isNotBlank()) {
                                                Text(
                                                        text = transaction.note,
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme.onSurface
                                                                        .copy(alpha = 0.6f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                        }
                                        val parsedDate = parseDateString(transaction.date)
                                        val displayDate =
                                                parsedDate?.let { dateFormat.format(it) }
                                                        ?: transaction.date.ifBlank {
                                                                dateFormat.format(
                                                                        Date(
                                                                                transaction
                                                                                        .createdAtMillis
                                                                        )
                                                                )
                                                        }

                                        Text(
                                                text = displayDate,
                                                fontSize = 11.sp,
                                                color =
                                                        MaterialTheme.colorScheme.onSurface.copy(
                                                                alpha = 0.45f
                                                        )
                                        )
                                }
                        }
                        Spacer(Modifier.width(8.dp))
                        // Right side (Amount Text) strictly constrained layout
                        Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.widthIn(max = 100.dp)
                        ) {
                                Text(
                                        text = "-$currency${formatAmount(transaction.amount)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color(0xFFE53935),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                        text = "Expense",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFFE53935).copy(alpha = 0.6f)
                                )
                        }
                }
        }
}

@Composable
fun EmptyTransactionState() {
        Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                Box(
                        modifier =
                                Modifier.size(80.dp)
                                        .clip(CircleShape)
                                        .background(
                                                MaterialTheme.colorScheme.primary.copy(
                                                        alpha = 0.08f
                                                )
                                        ),
                        contentAlignment = Alignment.Center
                ) { Text(text = "📊", fontSize = 40.sp) }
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
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
        }
}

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
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                shape = RoundedCornerShape(12.dp)
        ) {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(iconBackground),
                                        contentAlignment = Alignment.Center
                                ) { Text(text = icon, fontSize = 18.sp) }
                                Text(
                                        text = label,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                                text = "$currency${formatAmount(amount)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 120.dp)
                        )
                }
        }
}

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
