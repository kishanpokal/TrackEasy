package com.kishan.trackeasy.budget

import com.kishan.trackeasy.analytics.AnalyticsActivity
import com.kishan.trackeasy.goals.GoalsActivity
import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.profile.ProfileActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kishan.trackeasy.data.CategoryRepository
import com.kishan.trackeasy.viewmodel.CategoryViewModel
import com.kishan.trackeasy.viewmodel.CategoryViewModelFactory
import com.kishan.trackeasy.models.Category

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.work.*
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await


data class Budget(
        val id: String = "",
        val name: String = "",
        val category: String = "",
        val limit: Double = 0.0,
        val notificationPercentage: Double = 80.0,
        val createdAt: Long = System.currentTimeMillis()
)

// Budget Status Enum
enum class BudgetStatus {
        UNDER_BUDGET, // < 70% spent
        NEAR_LIMIT, // 70-99% spent
        OVER_BUDGET // >= 100% spent
}

/* ---------------- ACTIVITY ---------------- */
class BudgetActivity : ComponentActivity() {
        private val themeViewModel: ThemeViewModel by viewModels()

        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                NotificationDispatcher.initialize(this)
                scheduleMonthlyBudgetReminderIfNeeded()
                themeViewModel.loadThemeFromFirestore()
                setContent {
                        val themeMode by themeViewModel.themeMode.collectAsState()
                        TrackEasyTheme(themeMode = themeMode) { AppContent(themeViewModel) }
                }
        }

        private fun scheduleMonthlyBudgetReminderIfNeeded() {
                val workManager = WorkManager.getInstance(this)
                val uniqueName = "monthly_budget_reminder"

                val existingWork = workManager.getWorkInfosForUniqueWork(uniqueName).get()
                if (existingWork.isNotEmpty() && existingWork.any { !it.state.isFinished }) return

                val nextRun = calculateNextFirstAt8AM()
                val initialDelay = nextRun - System.currentTimeMillis()
                if (initialDelay <= 0) return

                val request =
                        OneTimeWorkRequestBuilder<MonthlyBudgetReminderWorker>()
                                .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
                                .build()

                workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)
        }

        private fun calculateNextFirstAt8AM(): Long {
                val now = LocalDateTime.now()
                val nextFirst =
                        if (now.dayOfMonth == 1 && now.hour >= 8) {
                                now.plusMonths(1)
                                        .withDayOfMonth(1)
                                        .withHour(8)
                                        .withMinute(0)
                                        .withSecond(0)
                        } else {
                                now.withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0).let {
                                        if (it.isBefore(now)) it.plusMonths(1) else it
                                }
                        }
                return nextFirst.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
}

/* ---------------- WORKER CLASS ---------------- */
class MonthlyBudgetReminderWorker(context: Context, params: WorkerParameters) :
        Worker(context, params) {
        override fun doWork(): Result {
                NotificationDispatcher.dispatch(
                        context = applicationContext,
                        notification =
                                AppNotification.DailyReminder(
                                        title = "TrackEasy Budget Reminder",
                                        message =
                                                "It's the 1st! Time to set or review your monthly budgets and stay on track.",
                                )
                )

                val workManager = WorkManager.getInstance(applicationContext)
                val uniqueName = "monthly_budget_reminder"
                val nextRun = calculateNextFirstAt8AM()
                val delay = nextRun - System.currentTimeMillis()
                if (delay > 0) {
                        val nextRequest =
                                OneTimeWorkRequestBuilder<MonthlyBudgetReminderWorker>()
                                        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                                        .build()
                        workManager.enqueueUniqueWork(
                                uniqueName,
                                ExistingWorkPolicy.REPLACE,
                                nextRequest
                        )
                }

                return Result.success()
        }

        private fun calculateNextFirstAt8AM(): Long {
                val now = LocalDateTime.now()
                val nextFirst =
                        if (now.dayOfMonth == 1 && now.hour >= 8) {
                                now.plusMonths(1)
                                        .withDayOfMonth(1)
                                        .withHour(8)
                                        .withMinute(0)
                                        .withSecond(0)
                        } else {
                                now.withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0).let {
                                        if (it.isBefore(now)) it.plusMonths(1) else it
                                }
                        }
                return nextFirst.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
}

/* ---------------- UTILITY FUNCTIONS ---------------- */
private fun currentMonthKey(): String {
        val cal = Calendar.getInstance()
        return String.format(
                Locale.getDefault(),
                "%04d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1
        )
}

private fun formatCurrency1(amount: Double, currency: String): String {
        return if (amount % 1.0 < 0.001) {
                "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmountNoDecimals(amount)}"
        } else {
                "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(amount)}"
        }
}

// Helper function to determine budget status
private fun getBudgetStatus(spent: Double, limit: Double): BudgetStatus {
        if (limit <= 0) return BudgetStatus.UNDER_BUDGET

        val percentage = spent / limit

        return when {
                percentage >= 1.0 -> BudgetStatus.OVER_BUDGET
                percentage >= 0.7 -> BudgetStatus.NEAR_LIMIT
                else -> BudgetStatus.UNDER_BUDGET
        }
}

// Helper function to categorize budgets
private fun categorizeBudgets(
        budgets: List<Budget>,
        spentByCategory: Map<String, Double>
): Map<BudgetStatus, List<Pair<Budget, Double>>> {
        return budgets
                .map { budget ->
                        val spent = spentByCategory[budget.category] ?: 0.0
                        budget to spent
                }
                .groupBy { (budget, spent) -> getBudgetStatus(spent, budget.limit) }
}

private fun budgetParseDateString(dateStr: String?): Date? {
        if (dateStr.isNullOrBlank()) return null
        val patterns =
                listOf(
                        "dd MMM yyyy",
                        "dd MMMM yyyy",
                        "dd/MM/yyyy",
                        "yyyy-MM-dd",
                        "MM/dd/yyyy",
                        "dd-MM-yyyy"
                )
        for (p in patterns) {
                try {
                        val sdf = SimpleDateFormat(p, Locale.getDefault())
                        sdf.isLenient = false
                        return sdf.parse(dateStr)
                } catch (_: Exception) {}
        }
        return null
}

private fun parseCreatedAtMillis(raw: Any?): Long? {
        try {
                return when (raw) {
                        is Timestamp -> raw.toDate().time
                        is Number -> raw.toLong()
                        is String -> {
                                raw.trim().let { s ->
                                        s.toLongOrNull()
                                                ?: try {
                                                        val inst = Instant.parse(s)
                                                        inst.toEpochMilli()
                                                } catch (_: Exception) {
                                                        null
                                                }
                                }
                        }
                        else -> null
                }
        } catch (e: Exception) {
                Log.w("BudgetParse", "parseCreatedAtMillis failed: ${e.message}")
                return null
        }
}

private fun parseAmount(raw: Any?): Double {
        return try {
                when (raw) {
                        is Number -> raw.toDouble()
                        is String -> raw.replace(",", "").toDoubleOrNull() ?: 0.0
                        else -> 0.0
                }
        } catch (e: Exception) {
                Log.w("BudgetParse", "parseAmount failed: ${e.message}")
                0.0
        }
}

private fun checkAndSendBudgetNotification(
        context: Context,
        prefs: SharedPreferences,
        budget: Budget,
        currentPercent: Double,
        currency: String,
        monthKey: String
) {
        if (!hasNotificationPermission(context)) return

        val threshold = budget.notificationPercentage
        val preThreshold = (threshold - 5).coerceAtLeast(50.0)
        val budgetKey = "budget_notified_${budget.id}_$monthKey"

        val lastNotifiedStr = prefs.getString(budgetKey, "")
        val lastNotified = lastNotifiedStr?.toDoubleOrNull() ?: 0.0

        if (currentPercent < lastNotified - 1.0) {
                prefs.edit().putString(budgetKey, "0.0").apply()
                Log.d(
                        "BudgetNotification",
                        "Reset flag for ${budget.name}: current ${currentPercent}% < last ${lastNotified}%"
                )
                return
        }

        if (currentPercent >= threshold && currentPercent > lastNotified + 1.0) {
                NotificationDispatcher.dispatch(
                        context = context,
                        notification =
                                AppNotification.BudgetAlert(
                                        title = "Budget Alert: ${budget.name}",
                                        message =
                                                "You've reached ${threshold.toInt()}% of your ${budget.category} budget (${formatCurrency1(budget.limit, currency)}). Time to review!"
                                )
                )
                prefs.edit().putString(budgetKey, currentPercent.toString()).apply()
                Log.d(
                        "BudgetNotification",
                        "Primary alert sent for ${budget.name}: ${currentPercent}%"
                )
                return
        }

        if (currentPercent >= preThreshold &&
                        currentPercent > lastNotified + 1.0 &&
                        threshold >= 55.0
        ) {
                NotificationDispatcher.dispatch(
                        context = context,
                        notification =
                                AppNotification.BudgetAlert(
                                        title = "Approaching Budget Limit: ${budget.name}",
                                        message =
                                                "You're at ${preThreshold.toInt()}% of your ${budget.category} budget. Heads up—${threshold.toInt()}% alert coming soon!"
                                )
                )
                prefs.edit().putString(budgetKey, currentPercent.toString()).apply()
                Log.d("BudgetNotification", "Pre-alert sent for ${budget.name}: ${currentPercent}%")
        }
}

private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
}

/* ---------------- APP CONTENT & INITIALIZATION ---------------- */
@Composable
fun AppContent(themeViewModel: ThemeViewModel) {
        var settingsLoaded by remember { mutableStateOf(false) }
        var currency by remember { mutableStateOf("₹") }
        var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
        val context = LocalContext.current

        LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                try {
                        if (uid != null) {
                                val snap =
                                        FirebaseFirestore.getInstance()
                                                .collection("users")
                                                .document(uid)
                                                .get()
                                                .await()

                                currency =
                                        if (snap.getString("currency") == "INR") "₹"
                                        else snap.getString("currency") ?: "$"

                                val colorHex = snap.getString("walletColor")
                                walletColor =
                                        if (!colorHex.isNullOrEmpty()) {
                                                try {
                                                        Color(colorHex.toColorInt())
                                                } catch (_: Exception) {
                                                        Color(0xFF4CAF50)
                                                }
                                        } else Color(0xFF4CAF50)
                        }
                } catch (e: Exception) {
                        Toast.makeText(context, "Failed to load settings", Toast.LENGTH_SHORT)
                                .show()
                } finally {
                        settingsLoaded = true
                }
        }

        BudgetRoot(settingsLoaded, currency, walletColor, themeViewModel) {
                (context as? ComponentActivity)?.finish()
        }
}

@Composable
fun BudgetRoot(
        settingsLoaded: Boolean,
        currency: String,
        walletColor: Color,
        themeViewModel: ThemeViewModel,
        onBack: () -> Unit
) {
        if (settingsLoaded) {
                BudgetScreen(currency, walletColor, themeViewModel, onBack)
        } else {
                BudgetLoadingScreen()
        }
}

@Composable
fun BudgetLoadingScreen() {
        Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
        ) {
                CircularProgressIndicator(
                        modifier = Modifier.size(48.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                )
        }
}

/* ---------------- BUDGET SCREEN - MAIN UI WITH SECTIONS ---------------- */
@OptIn(
        ExperimentalMaterial3Api::class,
        androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun BudgetScreen(
        currency: String,
        walletColor: Color,
        themeViewModel: ThemeViewModel,
        onBack: () -> Unit
) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        var userType by remember { mutableStateOf("normal") }

        LaunchedEffect(uid) {
                FirebaseFirestore.getInstance().collection("users").document(uid).get().addOnSuccessListener { snap ->
                        userType = snap.getString("userType") ?: "normal"
                }
        }

        val repository = remember { CategoryRepository() }
        val factory = remember(uid, userType) { CategoryViewModelFactory(repository, uid, userType) }
        val categoryViewModel: CategoryViewModel = viewModel(factory = factory)
        val budgetCategories by categoryViewModel.budgetCategories.collectAsStateWithLifecycle(initialValue = emptyList())

        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val db = FirebaseFirestore.getInstance()
        val prefs = com.kishan.trackeasy.utils.SecurityPrefs.getPrefs(context, "budget_notifications")

        // State variables
        var isLoading by remember { mutableStateOf(true) }
        var budgets by remember { mutableStateOf(listOf<Budget>()) }
        var spentByCategory by remember { mutableStateOf(mapOf<String, Double>()) }
        var expenseCountByCategory by remember { mutableStateOf(mapOf<String, Int>()) }
        var overallSpent by remember { mutableStateOf(0.0) }
        var overallLimit by remember { mutableStateOf(0.0) }
        var editBudget by remember { mutableStateOf<Budget?>(null) }
        var showOverallDialog by remember { mutableStateOf(false) }
        var budgetToDelete by remember { mutableStateOf<Budget?>(null) }

        val monthKey = currentMonthKey()
        val expenseListener = remember { mutableStateOf<ListenerRegistration?>(null) }
        val budgetListener = remember { mutableStateOf<ListenerRegistration?>(null) }

        // Categorized budgets
        val categorizedBudgets =
                remember(budgets, spentByCategory) { categorizeBudgets(budgets, spentByCategory) }
        val underBudget = categorizedBudgets[BudgetStatus.UNDER_BUDGET] ?: emptyList()
        val nearLimit = categorizedBudgets[BudgetStatus.NEAR_LIMIT] ?: emptyList()
        val overBudget = categorizedBudgets[BudgetStatus.OVER_BUDGET] ?: emptyList()

        // Firebase listeners
        LaunchedEffect(uid, monthKey) {
                if (uid == null) {
                        isLoading = false
                        Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
                        return@LaunchedEffect
                }
                isLoading = true
                val budgetRef = db.collection("users").document(uid).collection("budgets")

                budgetListener.value =
                        budgetRef
                                .whereEqualTo("ownerId", uid)
                                .whereEqualTo("monthKey", monthKey)
                                .addSnapshotListener { snap, _ ->
                                        val docs =
                                                snap?.documents?.filter { doc ->
                                                        !doc.id.startsWith("overall_")
                                                }
                                                        ?: emptyList()
                                        budgets =
                                                docs
                                                        .mapNotNull { doc: DocumentSnapshot ->
                                                                val createdAtMillis =
                                                                        parseCreatedAtMillis(
                                                                                doc.get("createdAt")
                                                                        )
                                                                                ?: System.currentTimeMillis()
                                                                Budget(
                                                                        id = doc.id,
                                                                        name = doc.getString("name")
                                                                                        ?: "",
                                                                        category =
                                                                                doc.getString(
                                                                                        "category"
                                                                                )
                                                                                        ?: "",
                                                                        limit =
                                                                                doc.getDouble(
                                                                                        "limit"
                                                                                )
                                                                                        ?: 0.0,
                                                                        notificationPercentage =
                                                                                doc.getDouble(
                                                                                        "notificationPercentage"
                                                                                )
                                                                                        ?: 80.0,
                                                                        createdAt = createdAtMillis
                                                                )
                                                        }
                                                        .sortedBy { it.category }

                                        overallLimit = budgets.sumOf { it.limit }
                                        isLoading = false
                                }
        }

        LaunchedEffect(uid, monthKey) {
                if (uid == null) return@LaunchedEffect
                expenseListener.value =
                        db.collection("users")
                                .document(uid)
                                .collection("expenses")
                                .addSnapshotListener { snapshot, e ->
                                        if (e != null) return@addSnapshotListener
                                        val spentMap: MutableMap<String, Double> = mutableMapOf()
                                        val countMap: MutableMap<String, Int> = mutableMapOf()
                                        var total = 0.0

                                        snapshot?.documents?.forEach { doc ->
                                                val dateStr = doc.getString("date")
                                                val parsedDate = budgetParseDateString(dateStr)
                                                val expenseTimeMillis =
                                                        parsedDate?.time
                                                                ?: parseCreatedAtMillis(
                                                                        doc.get("createdAt")
                                                                )
                                                                        ?: return@forEach
                                                val cal =
                                                        Calendar.getInstance().apply {
                                                                timeInMillis = expenseTimeMillis
                                                        }
                                                val key =
                                                        "${cal.get(Calendar.YEAR)}-${String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MONTH) + 1)}"
                                                if (key != monthKey) return@forEach

                                                val cat = doc.getString("category") ?: "Other"
                                                val amt = parseAmount(doc.get("amount"))

                                                spentMap[cat] = (spentMap[cat] ?: 0.0) + amt
                                                countMap[cat] = (countMap[cat] ?: 0) + 1
                                                total += amt
                                        }

                                        spentByCategory = spentMap.toMap()
                                        expenseCountByCategory = countMap.toMap()
                                        overallSpent = total

                                        budgets.forEach { b ->
                                                val spent = spentMap[b.category] ?: 0.0
                                                val percent =
                                                        if (b.limit > 0) (spent / b.limit) * 100
                                                        else 0.0
                                                checkAndSendBudgetNotification(
                                                        context,
                                                        prefs,
                                                        b,
                                                        percent,
                                                        currency,
                                                        monthKey
                                                )
                                        }
                                }
        }

        DisposableEffect(Unit) {
                onDispose {
                        expenseListener.value?.remove()
                        budgetListener.value?.remove()
                }
        }

        Scaffold(
                topBar = {
                        CenterAlignedTopAppBar(
                                title = {
                                        Text(
                                                "Budget Management",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleLarge
                                        )
                                },
                                navigationIcon = {
                                        IconButton(
                                                onClick = onBack,
                                                modifier =
                                                        Modifier.padding(start = 4.dp)
                                                                .size(40.dp)
                                                                .background(
                                                                        MaterialTheme.colorScheme
                                                                                .surfaceVariant
                                                                                .copy(alpha = 0.6f),
                                                                        CircleShape
                                                                )
                                        ) {
                                                Icon(
                                                        Icons.AutoMirrored.Filled.ArrowBack,
                                                        contentDescription = "Back",
                                                        modifier = Modifier.size(20.dp)
                                                )
                                        }
                                },
                                actions = {
                                        IconButton(
                                                onClick = {
                                                        scope.launch {
                                                                try {
                                                                        val budgetRef =
                                                                                db.collection(
                                                                                                "users"
                                                                                        )
                                                                                        .document(
                                                                                                uid
                                                                                        )
                                                                                        .collection(
                                                                                                "budgets"
                                                                                        )
                                                                        budgetRef
                                                                                .whereEqualTo(
                                                                                        "ownerId",
                                                                                        uid
                                                                                )
                                                                                .whereEqualTo(
                                                                                        "monthKey",
                                                                                        monthKey
                                                                                )
                                                                                .get()
                                                                                .await()
                                                                                .documents
                                                                                .forEach {
                                                                                        it.reference
                                                                                                .delete()
                                                                                }
                                                                        budgetRef
                                                                                .document(
                                                                                        "overall_${monthKey}"
                                                                                )
                                                                                .delete()
                                                                                .await()
                                                                        budgets = emptyList()
                                                                        overallLimit = 0.0
                                                                        Toast.makeText(
                                                                                        context,
                                                                                        "All budgets reset",
                                                                                        Toast.LENGTH_SHORT
                                                                                )
                                                                                .show()
                                                                } catch (e: Exception) {
                                                                        Toast.makeText(
                                                                                        context,
                                                                                        "Failed: ${e.message}",
                                                                                        Toast.LENGTH_SHORT
                                                                                )
                                                                                .show()
                                                                }
                                                        }
                                                },
                                                modifier =
                                                        Modifier.padding(end = 4.dp)
                                                                .size(40.dp)
                                                                .background(
                                                                        Color(0xFFFF5252)
                                                                                .copy(
                                                                                        alpha =
                                                                                                0.12f
                                                                                ),
                                                                        CircleShape
                                                                )
                                        ) {
                                                Icon(
                                                        Icons.Filled.RestartAlt,
                                                        contentDescription = "Reset All",
                                                        tint = Color(0xFFFF5252),
                                                        modifier = Modifier.size(20.dp)
                                                )
                                        }
                                },
                                colors =
                                        TopAppBarDefaults.centerAlignedTopAppBarColors(
                                                containerColor = MaterialTheme.colorScheme.surface
                                        )
                        )
                },
                bottomBar = {
                        AppNavigationBar(
                                selectedItem = "Budget",
                                onItemSelected = { route ->
                                        when (route) {
                                                "Home" ->
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        MainActivity::class.java
                                                                )
                                                        )
                                                "Goals" ->
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        GoalsActivity::class.java
                                                                )
                                                        )
                                                "Analytics" ->
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        AnalyticsActivity::class
                                                                                .java
                                                                )
                                                        )
                                                "Profile" ->
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        ProfileActivity::class.java
                                                                )
                                                        )
                                        }
                                },
                                walletColor = walletColor,
                                onAddClick = {
                                        editBudget = Budget(category = budgetCategories[0].name)
                                }
                        )
                }
        ) { padding ->
                Box(
                        modifier =
                                Modifier.fillMaxSize()
                                        .padding(padding)
                                        .background(MaterialTheme.colorScheme.background)
                ) {
                        if (isLoading) {
                                Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                        ) {
                                                CircularProgressIndicator(
                                                        modifier = Modifier.size(48.dp),
                                                        color = walletColor,
                                                        strokeWidth = 3.dp
                                                )
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Text(
                                                        "Loading budgets...",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                        }
                                }
                        } else {
                                LazyColumn(
                                        modifier =
                                                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                        /* ---------------- ADMOB BANNER ---------------- */
                                        if (userType.lowercase() != "pro") {
                                                item {
                                                        com.kishan.trackeasy.ui.components.BannerAd(
                                                                modifier = Modifier.padding(bottom = 8.dp)
                                                        )
                                                }
                                        }

                                        /* ---------------- OVERALL BUDGET CARD ---------------- */
                                        item {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                OverallBudgetCard(
                                                        totalSpent = overallSpent,
                                                        totalLimit = overallLimit,
                                                        budgetsCount = budgets.size,
                                                        currency = currency,
                                                        walletColor = walletColor,
                                                        monthKey = monthKey,
                                                        onViewDetails = { showOverallDialog = true }
                                                )
                                        }

                                        /* ---------------- ADD BUDGET BUTTON CARD ---------------- */
                                        item {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                AddBudgetButtonCard(
                                                        budgetsCount = budgets.size,
                                                        walletColor = walletColor,
                                                        onAddBudget = {
                                                                editBudget =
                                                                        Budget(
                                                                                category =
                                                                                        budgetCategories[
                                                                                                        0]
                                                                                                .name
                                                                        )
                                                        }
                                                )
                                        }

                                        /* ---------------- EMPTY STATE ---------------- */
                                        if (budgets.isEmpty()) {
                                                item {
                                                        EmptyBudgetsState(
                                                                walletColor = walletColor,
                                                                onCreateBudget = {
                                                                        editBudget =
                                                                                Budget(
                                                                                        category =
                                                                                                budgetCategories[
                                                                                                                0]
                                                                                                        .name
                                                                                )
                                                                }
                                                        )
                                                }
                                        } else {
                                                /* ---------------- UNDER BUDGET SECTION ---------------- */
                                                if (underBudget.isNotEmpty()) {
                                                        item {
                                                                BudgetSectionHeader(
                                                                        title = "Under Budget",
                                                                        count = underBudget.size,
                                                                        icon =
                                                                                Icons.Filled
                                                                                        .CheckCircle,
                                                                        color = Color(0xFF4CAF50)
                                                                )
                                                        }

                                                        itemsIndexed(
                                                                underBudget,
                                                                key = { _, (budget, _) ->
                                                                        budget.id
                                                                }
                                                        ) { index, (budget, spent) ->
                                                                val progress =
                                                                        if (budget.limit > 0)
                                                                                (spent /
                                                                                                budget.limit)
                                                                                        .coerceAtMost(
                                                                                                1.0
                                                                                        )
                                                                        else 0.0
                                                                val count =
                                                                        expenseCountByCategory[
                                                                                budget.category]
                                                                                ?: 0

                                                                // Staggered entry animation
                                                                val animVisible = remember {
                                                                        mutableStateOf(false)
                                                                }
                                                                LaunchedEffect(budget.id) {
                                                                        kotlinx.coroutines.delay(
                                                                                index * 80L
                                                                        )
                                                                        animVisible.value = true
                                                                }
                                                                AnimatedVisibility(
                                                                        visible = animVisible.value,
                                                                        enter =
                                                                                fadeIn(tween(400)) +
                                                                                        slideInVertically(
                                                                                                initialOffsetY = {
                                                                                                        it /
                                                                                                                3
                                                                                                },
                                                                                                animationSpec =
                                                                                                        tween(
                                                                                                                400,
                                                                                                                easing =
                                                                                                                        FastOutSlowInEasing
                                                                                                        )
                                                                                        )
                                                                ) {
                                                                        EnhancedBudgetCard(
                                                                                budgetCategories = budgetCategories,
                                                                                budget = budget,
                                                                                spent = spent,
                                                                                progress = progress,
                                                                                currency = currency,
                                                                                walletColor =
                                                                                        walletColor,
                                                                                status =
                                                                                        BudgetStatus
                                                                                                .UNDER_BUDGET,
                                                                                transactionCount =
                                                                                        count,
                                                                                modifier =
                                                                                        Modifier.animateItemPlacement(),
                                                                                onClick = {
                                                                                        editBudget =
                                                                                                budget
                                                                                },
                                                                                onDelete = {
                                                                                        budgetToDelete =
                                                                                                budget
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                }

                                                /* ---------------- NEAR LIMIT SECTION ---------------- */
                                                if (nearLimit.isNotEmpty()) {
                                                        item {
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                )
                                                                BudgetSectionHeader(
                                                                        title = "Near Limit",
                                                                        count = nearLimit.size,
                                                                        icon = Icons.Filled.Warning,
                                                                        color = Color(0xFFFFA726)
                                                                )
                                                        }

                                                        itemsIndexed(
                                                                nearLimit,
                                                                key = { _, (budget, _) ->
                                                                        budget.id
                                                                }
                                                        ) { index, (budget, spent) ->
                                                                val progress =
                                                                        if (budget.limit > 0)
                                                                                (spent /
                                                                                                budget.limit)
                                                                                        .coerceAtMost(
                                                                                                1.0
                                                                                        )
                                                                        else 0.0
                                                                val count =
                                                                        expenseCountByCategory[
                                                                                budget.category]
                                                                                ?: 0

                                                                val animVisible = remember {
                                                                        mutableStateOf(false)
                                                                }
                                                                LaunchedEffect(budget.id) {
                                                                        kotlinx.coroutines.delay(
                                                                                index * 80L
                                                                        )
                                                                        animVisible.value = true
                                                                }
                                                                AnimatedVisibility(
                                                                        visible = animVisible.value,
                                                                        enter =
                                                                                fadeIn(tween(400)) +
                                                                                        slideInVertically(
                                                                                                initialOffsetY = {
                                                                                                        it /
                                                                                                                3
                                                                                                },
                                                                                                animationSpec =
                                                                                                        tween(
                                                                                                                400,
                                                                                                                easing =
                                                                                                                        FastOutSlowInEasing
                                                                                                        )
                                                                                        )
                                                                ) {
                                                                        EnhancedBudgetCard(
                                                                                budgetCategories = budgetCategories,
                                                                                budget = budget,
                                                                                spent = spent,
                                                                                progress = progress,
                                                                                currency = currency,
                                                                                walletColor =
                                                                                        walletColor,
                                                                                status =
                                                                                        BudgetStatus
                                                                                                .NEAR_LIMIT,
                                                                                transactionCount =
                                                                                        count,
                                                                                modifier =
                                                                                        Modifier.animateItemPlacement(),
                                                                                onClick = {
                                                                                        editBudget =
                                                                                                budget
                                                                                },
                                                                                onDelete = {
                                                                                        budgetToDelete =
                                                                                                budget
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                }

                                                /* ---------------- OVER BUDGET SECTION ---------------- */
                                                if (overBudget.isNotEmpty()) {
                                                        item {
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                )
                                                                BudgetSectionHeader(
                                                                        title = "Over Budget",
                                                                        count = overBudget.size,
                                                                        icon = Icons.Filled.Error,
                                                                        color = Color(0xFFFF5252)
                                                                )
                                                        }

                                                        itemsIndexed(
                                                                overBudget,
                                                                key = { _, (budget, _) ->
                                                                        budget.id
                                                                }
                                                        ) { index, (budget, spent) ->
                                                                val progress =
                                                                        if (budget.limit > 0)
                                                                                (spent /
                                                                                                budget.limit)
                                                                                        .coerceAtMost(
                                                                                                1.0
                                                                                        )
                                                                        else 0.0
                                                                val count =
                                                                        expenseCountByCategory[
                                                                                budget.category]
                                                                                ?: 0

                                                                val animVisible = remember {
                                                                        mutableStateOf(false)
                                                                }
                                                                LaunchedEffect(budget.id) {
                                                                        kotlinx.coroutines.delay(
                                                                                index * 80L
                                                                        )
                                                                        animVisible.value = true
                                                                }
                                                                AnimatedVisibility(
                                                                        visible = animVisible.value,
                                                                        enter =
                                                                                fadeIn(tween(400)) +
                                                                                        slideInVertically(
                                                                                                initialOffsetY = {
                                                                                                        it /
                                                                                                                3
                                                                                                },
                                                                                                animationSpec =
                                                                                                        tween(
                                                                                                                400,
                                                                                                                easing =
                                                                                                                        FastOutSlowInEasing
                                                                                                        )
                                                                                        )
                                                                ) {
                                                                        EnhancedBudgetCard(
                                                                                budgetCategories = budgetCategories,
                                                                                budget = budget,
                                                                                spent = spent,
                                                                                progress = progress,
                                                                                currency = currency,
                                                                                walletColor =
                                                                                        walletColor,
                                                                                status =
                                                                                        BudgetStatus
                                                                                                .OVER_BUDGET,
                                                                                transactionCount =
                                                                                        count,
                                                                                modifier =
                                                                                        Modifier.animateItemPlacement(),
                                                                                onClick = {
                                                                                        editBudget =
                                                                                                budget
                                                                                },
                                                                                onDelete = {
                                                                                        budgetToDelete =
                                                                                                budget
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                }
                                        }

                                        item { Spacer(Modifier.height(80.dp)) }
                                }
                        }
                }
        }

        /* ---------------- DIALOGS ---------------- */
        HandleBudgetDialogs(
                                        budgetCategories = budgetCategories,
                editBudget = editBudget,
                budgetToDelete = budgetToDelete,
                showOverallDialog = showOverallDialog,
                currency = currency,
                walletColor = walletColor,
                overallSpent = overallSpent,
                overallLimit = overallLimit,
                onEditBudgetDismiss = { editBudget = null },
                onBudgetToDeleteDismiss = { budgetToDelete = null },
                onOverallDialogDismiss = { showOverallDialog = false },
                onSaveBudget = { updated ->
                        scope.launch {
                                try {
                                        val docRef =
                                                if (updated.id.isEmpty()) {
                                                        db.collection("users")
                                                                .document(uid)
                                                                .collection("budgets")
                                                                .document()
                                                } else {
                                                        db.collection("users")
                                                                .document(uid)
                                                                .collection("budgets")
                                                                .document(updated.id)
                                                }

                                        docRef.set(
                                                        mapOf(
                                                                "name" to updated.name,
                                                                "category" to updated.category,
                                                                "limit" to updated.limit,
                                                                "notificationPercentage" to
                                                                        updated.notificationPercentage,
                                                                "monthKey" to monthKey,
                                                                "ownerId" to uid,
                                                                "createdAt" to
                                                                        (if (updated.id.isEmpty())
                                                                                System.currentTimeMillis()
                                                                        else updated.createdAt)
                                                        )
                                                )
                                                .await()

                                        budgets =
                                                budgets.toMutableList()
                                                        .apply {
                                                                removeAll {
                                                                        it.id == updated.id ||
                                                                                it.category ==
                                                                                        updated.category
                                                                }
                                                                add(updated.copy(id = docRef.id))
                                                        }
                                                        .sortedBy { it.category }

                                        overallLimit = budgets.sumOf { it.limit }
                                        com.kishan.trackeasy.notifications.DailyNotificationWorker
                                                .triggerImmediateChecks(context)
                                        Toast.makeText(context, "Budget saved!", Toast.LENGTH_SHORT)
                                                .show()
                                } catch (e: Exception) {
                                        Toast.makeText(
                                                        context,
                                                        "Error: ${e.message}",
                                                        Toast.LENGTH_SHORT
                                                )
                                                .show()
                                }
                        }
                        editBudget = null
                },
                onDeleteBudget = { budget ->
                        scope.launch {
                                try {
                                        db.collection("users")
                                                .document(uid)
                                                .collection("budgets")
                                                .document(budget.id)
                                                .delete()
                                                .await()
                                        budgets = budgets.filter { it.id != budget.id }
                                        overallLimit = budgets.sumOf { it.limit }
                                        Toast.makeText(
                                                        context,
                                                        "Budget deleted",
                                                        Toast.LENGTH_SHORT
                                                )
                                                .show()
                                } catch (e: Exception) {
                                        Toast.makeText(
                                                        context,
                                                        "Error: ${e.message}",
                                                        Toast.LENGTH_SHORT
                                                )
                                                .show()
                                }
                        }
                        budgetToDelete = null
                }
        )
}

/* ---------------- UI COMPONENTS ---------------- */

@Composable
fun OverallBudgetCard(
        totalSpent: Double,
        totalLimit: Double,
        budgetsCount: Int,
        currency: String,
        walletColor: Color,
        monthKey: String,
        onViewDetails: () -> Unit
) {
        val progress = if (totalLimit > 0) (totalSpent / totalLimit).coerceAtMost(1.0) else 0.0
        val isDark = isSystemInDarkTheme()

        // Animated progress for the circular ring
        val animatedProgress by
                animateFloatAsState(
                        targetValue = progress.toFloat(),
                        animationSpec =
                                spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessLow
                                ),
                        label = "budgetProgressAnim"
                )

        // Glow pulse animation
        val infiniteTransition = rememberInfiniteTransition(label = "budgetGlowPulse")
        val glowAlpha by
                infiniteTransition.animateFloat(
                        initialValue = 0.15f,
                        targetValue = 0.35f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation = tween(2000, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                ),
                        label = "budgetGlowAlpha"
                )

        val progressColor =
                when {
                        progress >= 1.0 -> Color(0xFFFF5252)
                        progress >= 0.7 -> Color(0xFFFFA726)
                        else -> walletColor
                }

        Card(
                modifier =
                        Modifier.fillMaxWidth()
                                .shadow(
                                        elevation = 12.dp,
                                        shape = RoundedCornerShape(24.dp),
                                        spotColor = walletColor.copy(alpha = 0.4f)
                                ),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .background(
                                                brush =
                                                        Brush.verticalGradient(
                                                                colors =
                                                                        listOf(
                                                                                walletColor.copy(
                                                                                        alpha =
                                                                                                if (isDark
                                                                                                )
                                                                                                        0.15f
                                                                                                else
                                                                                                        0.10f
                                                                                ),
                                                                                walletColor.copy(
                                                                                        alpha =
                                                                                                if (isDark
                                                                                                )
                                                                                                        0.08f
                                                                                                else
                                                                                                        0.05f
                                                                                ),
                                                                                walletColor.copy(
                                                                                        alpha =
                                                                                                if (isDark
                                                                                                )
                                                                                                        0.03f
                                                                                                else
                                                                                                        0.02f
                                                                                )
                                                                        )
                                                        )
                                        )
                ) {
                        // Decorative background circles
                        Canvas(modifier = Modifier.matchParentSize()) {
                                drawCircle(
                                        color = walletColor.copy(alpha = 0.06f),
                                        radius = size.width * 0.35f,
                                        center = Offset(size.width * 1.1f, -size.height * 0.1f)
                                )
                                drawCircle(
                                        color = walletColor.copy(alpha = 0.04f),
                                        radius = size.width * 0.25f,
                                        center = Offset(-size.width * 0.05f, size.height * 0.9f)
                                )
                        }

                        Column(modifier = Modifier.padding(20.dp)) {
                                // Header
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                                Box(
                                                        modifier =
                                                                Modifier.size(44.dp)
                                                                        .background(
                                                                                walletColor.copy(
                                                                                        alpha =
                                                                                                0.15f
                                                                                ),
                                                                                CircleShape
                                                                        ),
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        Icon(
                                                                Icons.Filled.AccountBalance,
                                                                contentDescription = null,
                                                                tint = walletColor,
                                                                modifier = Modifier.size(24.dp)
                                                        )
                                                }
                                                Column {
                                                        Text(
                                                                "Overall Budget",
                                                                fontWeight = FontWeight.ExtraBold,
                                                                fontSize = 19.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurface
                                                        )
                                                        Text(
                                                                "$budgetsCount ${if (budgetsCount == 1) "budget" else "budgets"} \u2022 $monthKey",
                                                                fontSize = 13.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                }
                                        }
                                        IconButton(
                                                onClick = onViewDetails,
                                                modifier =
                                                        Modifier.size(36.dp)
                                                                .background(
                                                                        walletColor.copy(
                                                                                alpha = 0.12f
                                                                        ),
                                                                        CircleShape
                                                                )
                                        ) {
                                                Icon(
                                                        Icons.Filled.Visibility,
                                                        contentDescription = "View Details",
                                                        tint = walletColor,
                                                        modifier = Modifier.size(18.dp)
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Circular progress ring + amounts
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        // Circular Progress Ring
                                        Box(
                                                modifier = Modifier.size(130.dp),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Canvas(modifier = Modifier.size(120.dp)) {
                                                        val strokeWidth = 12.dp.toPx()
                                                        val ringSize =
                                                                Size(
                                                                        size.width - strokeWidth,
                                                                        size.height - strokeWidth
                                                                )
                                                        val topLeft =
                                                                Offset(
                                                                        strokeWidth / 2,
                                                                        strokeWidth / 2
                                                                )

                                                        // Track
                                                        drawArc(
                                                                color =
                                                                        if (isDark)
                                                                                Color.White.copy(
                                                                                        alpha =
                                                                                                0.08f
                                                                                )
                                                                        else
                                                                                Color.Black.copy(
                                                                                        alpha =
                                                                                                0.06f
                                                                                ),
                                                                startAngle = -90f,
                                                                sweepAngle = 360f,
                                                                useCenter = false,
                                                                topLeft = topLeft,
                                                                size = ringSize,
                                                                style =
                                                                        Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )

                                                        // Progress arc with glow
                                                        if (animatedProgress > 0f) {
                                                                // Glow effect
                                                                drawArc(
                                                                        color =
                                                                                progressColor.copy(
                                                                                        alpha =
                                                                                                glowAlpha *
                                                                                                        0.5f
                                                                                ),
                                                                        startAngle = -90f,
                                                                        sweepAngle =
                                                                                360f *
                                                                                        animatedProgress,
                                                                        useCenter = false,
                                                                        topLeft = topLeft,
                                                                        size = ringSize,
                                                                        style =
                                                                                Stroke(
                                                                                        width =
                                                                                                strokeWidth +
                                                                                                        6.dp.toPx(),
                                                                                        cap =
                                                                                                StrokeCap
                                                                                                        .Round
                                                                                )
                                                                )
                                                                // Main arc
                                                                drawArc(
                                                                        brush =
                                                                                Brush.sweepGradient(
                                                                                        listOf(
                                                                                                progressColor,
                                                                                                progressColor
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.7f
                                                                                                        ),
                                                                                                progressColor
                                                                                        )
                                                                                ),
                                                                        startAngle = -90f,
                                                                        sweepAngle =
                                                                                360f *
                                                                                        animatedProgress,
                                                                        useCenter = false,
                                                                        topLeft = topLeft,
                                                                        size = ringSize,
                                                                        style =
                                                                                Stroke(
                                                                                        width =
                                                                                                strokeWidth,
                                                                                        cap =
                                                                                                StrokeCap
                                                                                                        .Round
                                                                                )
                                                                )
                                                        }
                                                }
                                                // Center percentage
                                                Column(
                                                        horizontalAlignment =
                                                                Alignment.CenterHorizontally
                                                ) {
                                                        Text(
                                                                "${(animatedProgress * 100).toInt()}%",
                                                                fontSize = 28.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = progressColor,
                                                                letterSpacing = (-1).sp
                                                        )
                                                        Text(
                                                                if (progress >= 1.0) "Over!"
                                                                else "used",
                                                                fontSize = 11.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant,
                                                                fontWeight = FontWeight.Medium
                                                        )
                                                }
                                        }

                                        Spacer(modifier = Modifier.width(16.dp))

                                        // Amount details
                                        Column(modifier = Modifier.weight(1f)) {
                                                // Total Spent
                                                Text(
                                                        "Total Spent",
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                        formatCurrency1(totalSpent, currency),
                                                        fontSize = 22.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color =
                                                                if (totalSpent > totalLimit &&
                                                                                totalLimit > 0
                                                                )
                                                                        Color(0xFFFF5252)
                                                                else walletColor,
                                                        letterSpacing = (-0.5).sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(12.dp))

                                                // Budget Limit
                                                Text(
                                                        "Budget Limit",
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                        formatCurrency1(totalLimit, currency),
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(12.dp))

                                                // Remaining
                                                val remaining =
                                                        (totalLimit - totalSpent).coerceAtLeast(0.0)
                                                Row(
                                                        verticalAlignment =
                                                                Alignment.CenterVertically,
                                                        horizontalArrangement =
                                                                Arrangement.spacedBy(6.dp)
                                                ) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.size(8.dp)
                                                                                .background(
                                                                                        if (totalSpent >
                                                                                                        totalLimit &&
                                                                                                        totalLimit >
                                                                                                                0
                                                                                        )
                                                                                                Color(
                                                                                                        0xFFFF5252
                                                                                                )
                                                                                        else
                                                                                                Color(
                                                                                                        0xFF4CAF50
                                                                                                ),
                                                                                        CircleShape
                                                                                )
                                                        )
                                                        Text(
                                                                "${formatCurrency1(remaining, currency)} left",
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color =
                                                                        if (totalSpent >
                                                                                        totalLimit &&
                                                                                        totalLimit >
                                                                                                0
                                                                        )
                                                                                Color(0xFFFF5252)
                                                                        else Color(0xFF4CAF50),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                        )
                                                }
                                        }
                                }
                        }
                }
        }
}

@Composable
fun AddBudgetButtonCard(budgetsCount: Int, walletColor: Color, onAddBudget: () -> Unit) {
        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
        ) {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Row(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(48.dp)
                                                        .background(
                                                                brush =
                                                                        Brush.radialGradient(
                                                                                colors =
                                                                                        listOf(
                                                                                                walletColor
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.2f
                                                                                                        ),
                                                                                                walletColor
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.1f
                                                                                                        )
                                                                                        )
                                                                        ),
                                                                shape = CircleShape
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                Icons.Filled.AccountBalanceWallet,
                                                contentDescription = null,
                                                tint = walletColor,
                                                modifier = Modifier.size(24.dp)
                                        )
                                }

                                Column {
                                        Text(
                                                "My Budgets",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 17.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                                Box(
                                                        modifier =
                                                                Modifier.size(6.dp)
                                                                        .background(
                                                                                if (budgetsCount ==
                                                                                                0
                                                                                )
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                                else walletColor,
                                                                                CircleShape
                                                                        )
                                                )
                                                Text(
                                                        "$budgetsCount ${if (budgetsCount == 1) "budget" else "budgets"}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                )
                                        }
                                }
                        }

                        Button(
                                onClick = onAddBudget,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = walletColor),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                                Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                        "Add Budget",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                )
                        }
                }
        }
}

@Composable
fun BudgetSectionHeader(title: String, count: Int, icon: ImageVector, color: Color) {
        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.08f))
        ) {
                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                        Box(
                                modifier =
                                        Modifier.size(40.dp)
                                                .background(color.copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = color,
                                        modifier = Modifier.size(22.dp)
                                )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                                Text(
                                        title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                        "$count ${if (count == 1) "budget" else "budgets"}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }

                        Surface(
                                shape = CircleShape,
                                color = color.copy(alpha = 0.15f),
                                modifier = Modifier.size(32.dp)
                        ) {
                                Box(contentAlignment = Alignment.Center) {
                                        Text(
                                                "$count",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = color
                                        )
                                }
                        }
                }
        }
}

@Composable
fun EmptyBudgetsState(walletColor: Color, onCreateBudget: () -> Unit) {
        // Breathing animation
        val infiniteTransition = rememberInfiniteTransition(label = "emptyBudgetBreathing")
        val breathingScale by
                infiniteTransition.animateFloat(
                        initialValue = 0.95f,
                        targetValue = 1.05f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation = tween(2500, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                ),
                        label = "emptyBreathScale"
                )
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                shape = RoundedCornerShape(24.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
        ) {
                Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        Box(
                                modifier =
                                        Modifier.size(100.dp)
                                                .graphicsLayer {
                                                        scaleX = breathingScale
                                                        scaleY = breathingScale
                                                }
                                                .background(
                                                        brush =
                                                                Brush.radialGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        walletColor
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.15f
                                                                                                ),
                                                                                        walletColor
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.05f
                                                                                                ),
                                                                                        Color.Transparent
                                                                                )
                                                                ),
                                                        shape = CircleShape
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        Icons.Filled.AccountBalanceWallet,
                                        contentDescription = null,
                                        modifier = Modifier.size(50.dp),
                                        tint = walletColor
                                )
                        }

                        Text(
                                "No Budgets Yet",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                                "Start tracking your spending by creating your first budget",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                                onClick = onCreateBudget,
                                modifier = Modifier.fillMaxWidth(0.85f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = walletColor)
                        ) {
                                Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Create Your First Budget",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                        }
                }
        }
}

/* ---------------- ENHANCED BUDGET CARD WITH STATUS ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedBudgetCard(
        budgetCategories: List<Category>,
        budget: Budget,
        spent: Double,
        progress: Double,
        currency: String,
        walletColor: Color,
        status: BudgetStatus,
        transactionCount: Int,
        modifier: Modifier = Modifier,
        onClick: () -> Unit,
        onDelete: () -> Unit
) {
        val category = budgetCategories.find { it.name == budget.category } ?: budgetCategories.firstOrNull() ?: Category(name = budget.category, color = "#9E9E9E", type = "budget")
        var showMenu by remember { mutableStateOf(false) }

        // Animated progress for smooth fill
        val animatedCardProgress by
                animateFloatAsState(
                        targetValue = progress.toFloat().coerceIn(0f, 1f),
                        animationSpec =
                                spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessLow
                                ),
                        label = "budgetCardProgress"
                )

        val (statusColor, statusText, statusIcon) =
                when (status) {
                        BudgetStatus.UNDER_BUDGET ->
                                Triple(Color(0xFF4CAF50), "On Track", Icons.Filled.CheckCircle)
                        BudgetStatus.NEAR_LIMIT ->
                                Triple(Color(0xFFFFA726), "Near Limit", Icons.Filled.Warning)
                        BudgetStatus.OVER_BUDGET ->
                                Triple(Color(0xFFFF5252), "Over Budget", Icons.Filled.Error)
                }

        Card(
                modifier =
                        modifier.fillMaxWidth()
                                .animateContentSize()
                                .shadow(
                                        elevation = 3.dp,
                                        shape = RoundedCornerShape(20.dp),
                                        spotColor = (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray).copy(alpha = 0.2f)
                                ),
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
                Column {
                        Box(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .background(
                                                        brush =
                                                                Brush.horizontalGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.12f
                                                                                                ),
                                                                                        (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.06f
                                                                                                )
                                                                                )
                                                                )
                                                )
                                                .padding(16.dp)
                        ) {
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Box(
                                                modifier =
                                                        Modifier.size(56.dp)
                                                                .shadow(3.dp, CircleShape)
                                                                .background(
                                                                        brush =
                                                                                Brush.radialGradient(
                                                                                        colors =
                                                                                                listOf(
                                                                                                        (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.25f
                                                                                                                ),
                                                                                                        (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.15f
                                                                                                                )
                                                                                                )
                                                                                ),
                                                                        shape = CircleShape
                                                                ),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Text(
                                                        text = budget.category.firstOrNull()?.uppercase() ?: "?",
                                                        fontSize = 24.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                )
                                        }

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                        text = budget.name,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 17.sp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(4.dp))

                                                Text(
                                                        text = budget.category,
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                        }

                                        Box {
                                                IconButton(
                                                        onClick = { showMenu = true },
                                                        modifier = Modifier.size(36.dp)
                                                ) {
                                                        Icon(
                                                                Icons.Filled.MoreVert,
                                                                contentDescription = "More options",
                                                                tint =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                }

                                                DropdownMenu(
                                                        expanded = showMenu,
                                                        onDismissRequest = { showMenu = false }
                                                ) {
                                                        DropdownMenuItem(
                                                                text = { Text("Edit Budget") },
                                                                onClick = {
                                                                        showMenu = false
                                                                        onClick()
                                                                },
                                                                leadingIcon = {
                                                                        Icon(
                                                                                Icons.Filled.Edit,
                                                                                null
                                                                        )
                                                                }
                                                        )
                                                        DropdownMenuItem(
                                                                text = {
                                                                        Text(
                                                                                "Delete",
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .error
                                                                        )
                                                                },
                                                                onClick = {
                                                                        showMenu = false
                                                                        onDelete()
                                                                },
                                                                leadingIcon = {
                                                                        Icon(
                                                                                Icons.Filled.Delete,
                                                                                null,
                                                                                tint =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .error
                                                                        )
                                                                }
                                                        )
                                                }
                                        }
                                }
                        }

                        Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                        Card(
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                colors =
                                                        CardDefaults.cardColors(
                                                                containerColor =
                                                                        (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray).copy(
                                                                                alpha = 0.08f
                                                                        )
                                                        )
                                        ) {
                                                Column(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalArrangement =
                                                                Arrangement.spacedBy(4.dp)
                                                ) {
                                                        Row(
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically,
                                                                horizontalArrangement =
                                                                        Arrangement.spacedBy(4.dp)
                                                        ) {
                                                                Icon(
                                                                        Icons.Filled.Payment,
                                                                        null,
                                                                        tint = (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray),
                                                                        modifier =
                                                                                Modifier.size(14.dp)
                                                                )
                                                                Text(
                                                                        "Spent",
                                                                        fontSize = 11.sp,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant,
                                                                        fontWeight =
                                                                                FontWeight.Medium
                                                                )
                                                        }
                                                        Text(
                                                                formatCurrency1(spent, currency),
                                                                fontSize = 15.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        if (progress > 1.0)
                                                                                Color(0xFFFF5252)
                                                                        else (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                        )
                                                }
                                        }

                                        Card(
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                colors =
                                                        CardDefaults.cardColors(
                                                                containerColor =
                                                                        MaterialTheme.colorScheme
                                                                                .surfaceVariant
                                                                                .copy(alpha = 0.4f)
                                                        )
                                        ) {
                                                Column(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalArrangement =
                                                                Arrangement.spacedBy(4.dp)
                                                ) {
                                                        Row(
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically,
                                                                horizontalArrangement =
                                                                        Arrangement.spacedBy(4.dp)
                                                        ) {
                                                                Icon(
                                                                        Icons.Filled
                                                                                .AccountBalanceWallet,
                                                                        null,
                                                                        tint =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant,
                                                                        modifier =
                                                                                Modifier.size(14.dp)
                                                                )
                                                                Text(
                                                                        "Limit",
                                                                        fontSize = 11.sp,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant,
                                                                        fontWeight =
                                                                                FontWeight.Medium
                                                                )
                                                        }
                                                        Text(
                                                                formatCurrency1(
                                                                        budget.limit,
                                                                        currency
                                                                ),
                                                                fontSize = 15.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                        )
                                                }
                                        }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Text(
                                                        "${(progress * 100).toInt()}% Used",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color =
                                                                if (progress >= 1.0)
                                                                        Color(0xFFFF5252)
                                                                else
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                )

                                                Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = statusColor.copy(alpha = 0.15f)
                                                ) {
                                                        Row(
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 10.dp,
                                                                                vertical = 4.dp
                                                                        ),
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically,
                                                                horizontalArrangement =
                                                                        Arrangement.spacedBy(4.dp)
                                                        ) {
                                                                Icon(
                                                                        statusIcon,
                                                                        null,
                                                                        tint = statusColor,
                                                                        modifier =
                                                                                Modifier.size(14.dp)
                                                                )
                                                                Text(
                                                                        statusText,
                                                                        fontSize = 12.sp,
                                                                        fontWeight =
                                                                                FontWeight.SemiBold,
                                                                        color = statusColor
                                                                )
                                                        }
                                                }
                                        }

                                        val baseColor = category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray

                                        Box(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .height(10.dp)
                                                                .clip(RoundedCornerShape(50))
                                                                .background(
                                                                        MaterialTheme.colorScheme
                                                                                .surfaceVariant
                                                                )
                                        ) {
                                                Box(
                                                        modifier =
                                                                Modifier.fillMaxWidth(
                                                                                animatedCardProgress
                                                                        )
                                                                        .fillMaxHeight()
                                                                        .clip(
                                                                                RoundedCornerShape(
                                                                                        50
                                                                                )
                                                                        )
                                                                        .background(
                                                                                brush =
                                                                                        Brush.horizontalGradient(
                                                                                                colors =
                                                                                                        when (status
                                                                                                        ) {
                                                                                                                BudgetStatus
                                                                                                                        .UNDER_BUDGET ->
                                                                                                                        listOf(
                                                                                                                                baseColor,
                                                                                                                                baseColor.copy(alpha = 0.8f)
                                                                                                                        )
                                                                                                                BudgetStatus
                                                                                                                        .NEAR_LIMIT ->
                                                                                                                        listOf(
                                                                                                                                Color(
                                                                                                                                        0xFFFFA726
                                                                                                                                ),
                                                                                                                                Color(
                                                                                                                                        0xFFFFB74D
                                                                                                                                )
                                                                                                                        )
                                                                                                                BudgetStatus
                                                                                                                        .OVER_BUDGET ->
                                                                                                                        listOf(
                                                                                                                                Color(
                                                                                                                                        0xFFFF5252
                                                                                                                                ),
                                                                                                                                Color(
                                                                                                                                        0xFFFF6B6B
                                                                                                                                )
                                                                                                                        )
                                                                                                        }
                                                                                        )
                                                                        )
                                                )
                                        }
                                }

                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Column {
                                                Text(
                                                        "Remaining",
                                                        fontSize = 11.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                                Text(
                                                        formatCurrency1(
                                                                (budget.limit - spent)
                                                                        .coerceAtLeast(0.0),
                                                                currency
                                                        ),
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color =
                                                                if (budget.limit - spent > 0)
                                                                        walletColor
                                                                else Color(0xFFFF5252),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                        }

                                        Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                                Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                                "Transactions",
                                                                fontSize = 11.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                        Text(
                                                                "$transactionCount txn",
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurface
                                                        )
                                                }

                                                Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                                "Alert At",
                                                                fontSize = 11.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                        Text(
                                                                "${budget.notificationPercentage.toInt()}%",
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFFFF9800)
                                                        )
                                                }
                                        }
                                }
                        }
                }
        }
}

/* ---------------- DIALOG HANDLER ---------------- */
@Composable
fun HandleBudgetDialogs(
        budgetCategories: List<Category>,
        editBudget: Budget?,
        budgetToDelete: Budget?,
        showOverallDialog: Boolean,
        currency: String,
        walletColor: Color,
        overallSpent: Double,
        overallLimit: Double,
        onEditBudgetDismiss: () -> Unit,
        onBudgetToDeleteDismiss: () -> Unit,
        onOverallDialogDismiss: () -> Unit,
        onSaveBudget: (Budget) -> Unit,
        onDeleteBudget: (Budget) -> Unit
) {
        budgetToDelete?.let { budget ->
                AlertDialog(
                        onDismissRequest = onBudgetToDeleteDismiss,
                        icon = {
                                Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(32.dp)
                                )
                        },
                        title = { Text("Delete Budget", fontWeight = FontWeight.Bold) },
                        text = {
                                Text(
                                        "Are you sure you want to delete the budget for '${budget.name}'? This action cannot be undone."
                                )
                        },
                        confirmButton = {
                                Button(
                                        onClick = { onDeleteBudget(budget) },
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme.error
                                                )
                                ) { Text("Delete") }
                        },
                        dismissButton = {
                                TextButton(onClick = onBudgetToDeleteDismiss) { Text("Cancel") }
                        }
                )
        }

        if (showOverallDialog) {
                ViewOverallBudgetDialog(
                        overallSpent,
                        overallLimit,
                        currency,
                        walletColor,
                        onOverallDialogDismiss
                )
        }

        editBudget?.let { budget ->
                EnhancedEditBudgetDialog(
                        budgetCategories = budgetCategories,
                        initial = budget,
                        currency = currency,
                        walletColor = walletColor,
                        onDismiss = onEditBudgetDismiss,
                        onSave = onSaveBudget
                )
        }
}

/* ---------------- IMPROVED DIALOGS ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedEditBudgetDialog(
        budgetCategories: List<Category>,
        initial: Budget,
        currency: String,
        walletColor: Color,
        onDismiss: () -> Unit,
        onSave: (Budget) -> Unit
) {
        val context = LocalContext.current
        val focusManager = LocalFocusManager.current

        var name by remember(initial.id) { mutableStateOf(initial.name) }
        var amount by
                remember(initial.id) {
                        mutableStateOf(if (initial.limit > 0) initial.limit.toString() else "")
                }
        var notificationPercentage by
                remember(initial.id) {
                        mutableStateOf(initial.notificationPercentage.toInt().toString())
                }
        var category by remember(initial.id) { mutableStateOf(initial.category) }
        var showPicker by remember { mutableStateOf(false) }

        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scrollState = rememberScrollState()
        val hasChanges = remember(name, amount, notificationPercentage, category) {
                name != initial.name || 
                amount != (if (initial.limit > 0) initial.limit.toString() else "") || 
                notificationPercentage != initial.notificationPercentage.toInt().toString() || 
                category != initial.category
        }

        BackHandler(enabled = true) {
                if (hasChanges) {
                        Toast.makeText(context, "Clear changes or save to exit", Toast.LENGTH_SHORT).show()
                } else {
                        onDismiss()
                }
        }
        ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .verticalScroll(scrollState)
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                                        .navigationBarsPadding()
                                        .imePadding()
                ) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(48.dp)
                                                        .background(
                                                                walletColor.copy(alpha = 0.12f),
                                                                CircleShape
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                if (initial.id.isEmpty()) Icons.Filled.Add
                                                else Icons.Filled.Edit,
                                                contentDescription = null,
                                                tint = walletColor,
                                                modifier = Modifier.size(24.dp)
                                        )
                                }

                                Column {
                                        Text(
                                                if (initial.id.isEmpty()) "Create Budget"
                                                else "Edit Budget",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                                "Set your spending limit",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }
                        }

                        Spacer(Modifier.height(20.dp))

                        OutlinedTextField(
                                value = name,
                                onValueChange = { name = it.take(30) },
                                label = { Text("Budget Name") },
                                placeholder = { Text("e.g., Food Budget") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                isError = name.isBlank(),
                                supportingText =
                                        if (name.isBlank()) {
                                                { Text("Budget name is required") }
                                        } else {
                                                { Text("Max 30 characters") }
                                        },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = walletColor,
                                                focusedLabelColor = walletColor
                                        )
                        )

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                                value = amount,
                                onValueChange = {
                                        if (it.matches(Regex("""^\d{0,7}(\.\d{0,2})?$""")))
                                                amount = it
                                },
                                label = { Text("Budget Limit") },
                                placeholder = { Text("0.00") },
                                prefix = { Text(currency) },
                                keyboardOptions =
                                        KeyboardOptions(
                                                keyboardType = KeyboardType.Decimal,
                                                imeAction = ImeAction.Next
                                        ),
                                singleLine = true,
                                isError =
                                        amount.isBlank() ||
                                                (amount.toDoubleOrNull()?.let {
                                                        it <= 0 || it > 9999999.99
                                                }
                                                        ?: true),
                                supportingText =
                                        if (amount.isNotBlank() &&
                                                        (amount.toDoubleOrNull()?.let {
                                                                it <= 0 || it > 9999999.99
                                                        } == true)
                                        ) {
                                                { Text("Enter amount between 0 and 9,999,999.99") }
                                        } else {
                                                { Text("Maximum: 9,999,999.99") }
                                        },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = walletColor,
                                                focusedLabelColor = walletColor
                                        )
                        )

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                                value = notificationPercentage,
                                onValueChange = {
                                        // Allow empty string or valid numbers (let user
                                        // type freely)
                                        if (it.isEmpty() || it.all { char -> char.isDigit() }) {
                                                notificationPercentage = it
                                        }
                                },
                                label = { Text("Alert Threshold") },
                                placeholder = { Text("80") },
                                suffix = { Text("%") },
                                keyboardOptions =
                                        KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done
                                        ),
                                keyboardActions =
                                        KeyboardActions(onDone = { focusManager.clearFocus() }),
                                singleLine = true,
                                isError =
                                        notificationPercentage.isNotEmpty() &&
                                                (notificationPercentage.toIntOrNull() == null ||
                                                        notificationPercentage.toIntOrNull() !in
                                                                50..90),
                                supportingText =
                                        if (notificationPercentage.isNotEmpty() &&
                                                        (notificationPercentage.toIntOrNull() ==
                                                                null ||
                                                                notificationPercentage
                                                                        .toIntOrNull() !in 50..90)
                                        ) {
                                                { Text("Enter value between 50% and 90%") }
                                        } else {
                                                {
                                                        Text(
                                                                "Get notified when spending reaches this %"
                                                        )
                                                }
                                        },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = walletColor,
                                                focusedLabelColor = walletColor
                                        )
                        )

                        Spacer(Modifier.height(12.dp))

                        val selectedCat =
                                budgetCategories.find { it.name == category } ?: budgetCategories.firstOrNull()
                        Card(
                                modifier = Modifier.fillMaxWidth().clickable { showPicker = true },
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        CardDefaults.cardColors(
                                                containerColor =
                                                        (selectedCat?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray).copy(alpha = 0.08f)
                                        )
                        ) {
                                Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                        Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                                Box(
                                                        modifier =
                                                                Modifier.size(44.dp)
                                                                        .background(
                                                                                (selectedCat?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.15f
                                                                                        ),
                                                                                CircleShape
                                                                        ),
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        Box(modifier = Modifier.size(16.dp).background(selectedCat?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray, CircleShape))
                                                }
                                                Column {
                                                        Text(
                                                                "Category",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodySmall,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                        Text(
                                                                (selectedCat?.name ?: "Select"),
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodyLarge,
                                                                fontWeight = FontWeight.SemiBold
                                                        )
                                                }
                                        }
                                        Icon(
                                                Icons.Filled.ChevronRight,
                                                null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }
                        }

                        Spacer(Modifier.height(24.dp))

                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                OutlinedButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                ) { Text("Cancel") }
                                Button(
                                        onClick = {
                                                val lim = amount.toDoubleOrNull() ?: 0.0
                                                val notifPercent =
                                                        notificationPercentage.toDoubleOrNull()
                                                                ?: 80.0
                                                if (name.isBlank()) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Enter budget name",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else if (lim <= 0 || lim > 9999999.99) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Enter valid amount (0-9,999,999.99)",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else if (notifPercent !in 50.0..90.0) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Alert threshold must be 50-90%",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else {
                                                        onSave(
                                                                initial.copy(
                                                                        name = name,
                                                                        category = category,
                                                                        limit = lim,
                                                                        notificationPercentage =
                                                                                notifPercent
                                                                )
                                                        )
                                                }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        enabled =
                                                name.isNotBlank() &&
                                                        amount.isNotBlank() &&
                                                        notificationPercentage.isNotBlank(),
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor = walletColor
                                                )
                                ) { Text("Save") }
                        }
                }

                if (showPicker) {
                        EnhancedCategoryPickerDialog(
                                                        budgetCategories,
                                                        category,
                                walletColor,
                                { cat ->
                                        category = cat
                                        showPicker = false
                                }
                        ) { showPicker = false }
                }
        }
}

@Composable
fun EnhancedCategoryPickerDialog(
        budgetCategories: List<Category>,
        selectedCategory: String,
        walletColor: Color,
        onCategorySelected: (String) -> Unit,
        onDismiss: () -> Unit
) {
        Dialog(onDismissRequest = onDismiss) {
                Card(
                        modifier = Modifier.fillMaxWidth(0.95f),
                        shape = RoundedCornerShape(28.dp),
                        colors =
                                CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                )
                ) {
                        Column(modifier = Modifier.padding(24.dp)) {
                                Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                        Box(
                                                modifier =
                                                        Modifier.size(48.dp)
                                                                .background(
                                                                        walletColor.copy(
                                                                                alpha = 0.12f
                                                                        ),
                                                                        CircleShape
                                                                ),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Icon(
                                                        Icons.Filled.Category,
                                                        null,
                                                        tint = walletColor,
                                                        modifier = Modifier.size(24.dp)
                                                )
                                        }
                                        Text(
                                                "Choose Category",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold
                                        )
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                budgetCategories.chunked(3).forEach { row ->
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                                row.forEach { category ->
                                                        val isSelected =
                                                                category.name == selectedCategory
                                                        Card(
                                                                modifier =
                                                                        Modifier.weight(1f)
                                                                                .clickable {
                                                                                        onCategorySelected(
                                                                                                category.name
                                                                                        )
                                                                                },
                                                                shape = RoundedCornerShape(14.dp),
                                                                colors =
                                                                        CardDefaults.cardColors(
                                                                                containerColor =
                                                                                        if (isSelected
                                                                                        )
                                                                                                (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.12f
                                                                                                        )
                                                                                        else
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .surfaceVariant
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.3f
                                                                                                        )
                                                                        ),
                                                                elevation =
                                                                        CardDefaults.cardElevation(
                                                                                defaultElevation =
                                                                                        if (isSelected
                                                                                        )
                                                                                                4.dp
                                                                                        else 0.dp
                                                                        )
                                                        ) {
                                                                Column(
                                                                        modifier =
                                                                                Modifier.padding(
                                                                                        12.dp
                                                                                ),
                                                                        horizontalAlignment =
                                                                                Alignment
                                                                                        .CenterHorizontally
                                                                ) {
                                                                        Box(
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                        52.dp
                                                                                                )
                                                                                                .background(
                                                                                                        (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                if (isSelected
                                                                                                                                )
                                                                                                                                        0.2f
                                                                                                                                else
                                                                                                                                        0.12f
                                                                                                                ),
                                                                                                        CircleShape
                                                                                                )
                                                                                                .then(
                                                                                                        if (isSelected
                                                                                                        )
                                                                                                                Modifier.scale(
                                                                                                                        1.08f
                                                                                                                )
                                                                                                        else
                                                                                                                Modifier
                                                                                                ),
                                                                                contentAlignment =
                                                                                        Alignment
                                                                                                .Center
                                                                        ) {
                                                                                Box(
                            modifier = Modifier.size(16.dp)
                                     .background((category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray), CircleShape)
                        )
                                                                        }
                                                                        Spacer(
                                                                                modifier =
                                                                                        Modifier.height(
                                                                                                6.dp
                                                                                        )
                                                                        )
                                                                        Text(
                                                                                category.name,
                                                                                textAlign =
                                                                                        TextAlign
                                                                                                .Center,
                                                                                style =
                                                                                        MaterialTheme
                                                                                                .typography
                                                                                                .bodySmall,
                                                                                fontWeight =
                                                                                        if (isSelected
                                                                                        )
                                                                                                FontWeight
                                                                                                        .Bold
                                                                                        else
                                                                                                FontWeight
                                                                                                        .Normal,
                                                                                color =
                                                                                        if (isSelected
                                                                                        )
                                                                                                (category?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: Color.Gray)
                                                                                        else
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .onSurface,
                                                                                maxLines = 1,
                                                                                overflow =
                                                                                        TextOverflow
                                                                                                .Ellipsis,
                                                                                fontSize = 11.sp
                                                                        )
                                                                }
                                                        }
                                                }
                                                repeat(3 - row.size) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                }

                                TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                ) { Text("Close") }
                        }
                }
        }
}

@Composable
fun ViewOverallBudgetDialog(
        currentSpent: Double,
        totalLimit: Double,
        currency: String,
        walletColor: Color,
        onDismiss: () -> Unit
) {
        val progress = if (totalLimit > 0) (currentSpent / totalLimit).coerceAtMost(1.0) else 0.0

        Dialog(onDismissRequest = onDismiss) {
                Card(
                        shape = RoundedCornerShape(24.dp),
                        colors =
                                CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                ),
                        modifier = Modifier.fillMaxWidth(0.9f)
                ) {
                        Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                                // Header Icon & Title
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                        Box(
                                                modifier =
                                                        Modifier.size(56.dp)
                                                                .background(
                                                                        walletColor.copy(
                                                                                alpha = 0.15f
                                                                        ),
                                                                        CircleShape
                                                                ),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Icon(
                                                        Icons.Filled.AccountBalance,
                                                        contentDescription = null,
                                                        tint = walletColor,
                                                        modifier = Modifier.size(28.dp)
                                                )
                                        }

                                        Column {
                                                Text(
                                                        "Overall Budget",
                                                        style = MaterialTheme.typography.titleLarge,
                                                        fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                        "All category budgets combined",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                // Spent Amount
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                                "Spent",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                                formatCurrency1(currentSpent, currency),
                                                style = MaterialTheme.typography.displaySmall,
                                                fontWeight = FontWeight.Bold,
                                                color =
                                                        if (currentSpent > totalLimit)
                                                                MaterialTheme.colorScheme.error
                                                        else walletColor
                                        )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Divider
                                Box(
                                        modifier =
                                                Modifier.width(40.dp)
                                                        .height(2.dp)
                                                        .background(
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant.copy(
                                                                        alpha = 0.3f
                                                                ),
                                                                RoundedCornerShape(50)
                                                        )
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                // Budget Limit
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                                "Budget",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                                formatCurrency1(totalLimit, currency),
                                                style = MaterialTheme.typography.headlineMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                // Progress Section
                                Column(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .background(
                                                                MaterialTheme.colorScheme
                                                                        .surfaceVariant.copy(
                                                                        alpha = 0.4f
                                                                ),
                                                                RoundedCornerShape(16.dp)
                                                        )
                                                        .padding(16.dp)
                                ) {
                                        // Progress Label & Percentage
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Text(
                                                        "Progress",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                        "${(progress * 100).toInt()}%",
                                                        style =
                                                                MaterialTheme.typography
                                                                        .titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color =
                                                                when {
                                                                        progress >= 1.0 ->
                                                                                Color(0xFFFF5252)
                                                                        progress >= 0.7 ->
                                                                                Color(0xFFFFA726)
                                                                        else -> walletColor
                                                                }
                                                )
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        // Progress Bar
                                        Box(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .height(10.dp)
                                                                .clip(RoundedCornerShape(50))
                                                                .background(
                                                                        MaterialTheme.colorScheme
                                                                                .surfaceVariant
                                                                )
                                        ) {
                                                Box(
                                                        modifier =
                                                                Modifier.fillMaxWidth(
                                                                                progress.toFloat()
                                                                                        .coerceIn(
                                                                                                0f,
                                                                                                1f
                                                                                        )
                                                                        )
                                                                        .fillMaxHeight()
                                                                        .clip(
                                                                                RoundedCornerShape(
                                                                                        50
                                                                                )
                                                                        )
                                                                        .background(
                                                                                when {
                                                                                        progress >=
                                                                                                1.0 ->
                                                                                                Color(
                                                                                                        0xFFFF5252
                                                                                                )
                                                                                        progress >=
                                                                                                0.7 ->
                                                                                                Color(
                                                                                                        0xFFFFA726
                                                                                                )
                                                                                        else ->
                                                                                                walletColor
                                                                                }
                                                                        )
                                                )
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))

                                        // Remaining & Status
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                                Column {
                                                        Text(
                                                                "Remaining",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodySmall,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        Text(
                                                                formatCurrency1(
                                                                        (totalLimit - currentSpent)
                                                                                .coerceAtLeast(0.0),
                                                                        currency
                                                                ),
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .titleMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        if (totalLimit -
                                                                                        currentSpent >
                                                                                        0
                                                                        )
                                                                                walletColor
                                                                        else Color(0xFFFF5252)
                                                        )
                                                }

                                                Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                                "Status",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodySmall,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        Text(
                                                                when {
                                                                        progress >= 1.0 ->
                                                                                "Over Limit"
                                                                        progress >= 0.7 ->
                                                                                "Near Limit"
                                                                        else -> "On Track"
                                                                },
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .titleMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        when {
                                                                                progress >= 1.0 ->
                                                                                        Color(
                                                                                                0xFFFF5252
                                                                                        )
                                                                                progress >= 0.7 ->
                                                                                        Color(
                                                                                                0xFFFFA726
                                                                                        )
                                                                                else ->
                                                                                        Color(
                                                                                                0xFF4CAF50
                                                                                        )
                                                                        }
                                                        )
                                                }
                                        }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                // Close Button
                                Button(
                                        onClick = onDismiss,
                                        modifier = Modifier.fillMaxWidth().height(50.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor = walletColor
                                                )
                                ) {
                                        Text(
                                                "Close",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                        )
                                }
                        }
                }
        }
}
