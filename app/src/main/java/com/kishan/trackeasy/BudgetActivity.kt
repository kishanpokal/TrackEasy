package com.kishan.trackeasy

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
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
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.work.*
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.kishan.trackeasy.notifications.NotificationCenter
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import java.text.ParseException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class Category(
    val name: String,
    val icon: ImageVector,
    val color: Color
)

val budgetCategories = listOf(
    Category("Food", Icons.Filled.Restaurant, Color(0xFFEF5350)),
    Category("Transport", Icons.Filled.DirectionsBus, Color(0xFF42A5F5)),
    Category("Shopping", Icons.Filled.ShoppingCart, Color(0xFFFF7043)),
    Category("Entertainment", Icons.Filled.Movie, Color(0xFFAB47BC)),
    Category("Health", Icons.Filled.Favorite, Color(0xFF66BB6A)),
    Category("Education", Icons.Filled.School, Color(0xFFEC407A)),
    Category("Bills", Icons.Filled.Receipt, Color(0xFF29B6F6)),
    Category("Other", Icons.Filled.Category, Color(0xFF9E9E9E))
)

/* ---------------- Data Classes ---------------- */
data class Budget(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val limit: Double = 0.0,
    val notificationPercentage: Double = 80.0,
    val createdAt: Long = System.currentTimeMillis()
)

/* ---------------- Activity ---------------- */
class BudgetActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationCenter.initialize(this) // Ensure channels are created
        scheduleMonthlyBudgetReminderIfNeeded() // Schedule monthly reminder
        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode) {
                AppContent(themeViewModel)
            }
        }
    }

    private fun scheduleMonthlyBudgetReminderIfNeeded() {
        val workManager = WorkManager.getInstance(this)
        val uniqueName = "monthly_budget_reminder"

        // Check if already scheduled
        val existingWork = workManager.getWorkInfosForUniqueWork(uniqueName).get()
        if (existingWork.isNotEmpty() && existingWork.any { !it.state.isFinished }) return

        // Calculate next 1st at 8AM
        val nextRun = calculateNextFirstAt8AM()
        val initialDelay = nextRun - System.currentTimeMillis()
        if (initialDelay <= 0) return // Already passed for this month

        val request = OneTimeWorkRequestBuilder<MonthlyBudgetReminderWorker>()
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)
    }

    private fun calculateNextFirstAt8AM(): Long {
        val now = LocalDateTime.now()
        val nextFirst = if (now.dayOfMonth == 1 && now.hour >= 8) {
            now.plusMonths(1).withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0)
        } else {
            now.withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0)
                .let { if (it.isBefore(now)) it.plusMonths(1) else it }
        }
        return nextFirst.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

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
                val snap = FirebaseFirestore.getInstance().collection("users")
                    .document(uid).get().await()
                currency = snap.getString("currency") ?: "₹"
                val colorHex = snap.getString("walletColor")
                walletColor = if (colorHex?.isNotEmpty() == true) {
                    try {
                        Color(colorHex.toColorInt())
                    } catch (_: Exception) {
                        Color(0xFF4CAF50)
                    }
                } else Color(0xFF4CAF50)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to load settings: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            settingsLoaded = true
        }
    }

    BudgetRoot(
        settingsLoaded = settingsLoaded,
        currency = currency,
        walletColor = walletColor,
        themeViewModel = themeViewModel,
        onBack = { (context as? ComponentActivity)?.finish() }
    )
}

/* ---------------- Main UI ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    currency: String,
    walletColor: Color,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = FirebaseAuth.getInstance()
    val uid = auth.currentUser?.uid
    val db = FirebaseFirestore.getInstance()
    val prefs = context.getSharedPreferences("budget_notifications", Context.MODE_PRIVATE)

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

    /* ---------- Real-time budget listener (FIXED PATH) ----------
       NOTE: exclude any doc that is an overall_... doc so it doesn't become a category budget.
       Also compute overallLimit as the sum of category budget limits (no separate overall doc).
    ---------- */
    LaunchedEffect(uid, monthKey) {
        if (uid == null) {
            isLoading = false
            Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }
        isLoading = true
        val budgetRef = db.collection("users").document(uid)
            .collection("budgets")

        budgetListener.value = budgetRef
            .whereEqualTo("ownerId", uid)
            .whereEqualTo("monthKey", monthKey)
            .addSnapshotListener { snap, _ ->
                // Filter out any special overall_* documents (they were used before and caused empty budgets)
                val docs = snap?.documents?.filter { doc -> !doc.id.startsWith("overall_") } ?: emptyList()
                budgets = docs.mapNotNull { doc: DocumentSnapshot ->
                    val createdAtMillis = parseCreatedAtMillis(doc.get("createdAt")) ?: System.currentTimeMillis()

                    Budget(
                        id = doc.id,
                        name = doc.getString("name") ?: "",
                        category = doc.getString("category") ?: "",
                        limit = doc.getDouble("limit") ?: 0.0,
                        notificationPercentage = doc.getDouble("notificationPercentage") ?: 80.0,
                        createdAt = createdAtMillis
                    )
                }.sortedBy { it.category }

                // compute overallLimit as sum of category budgets (like Goals page)
                overallLimit = budgets.sumOf { it.limit }

                isLoading = false
            }
    }

    /* ---------- Real-time expense listener with current-month filtering and flexible parsing ----------
       Now includes smart notification checks with last notified tracking.
    ---------- */
    LaunchedEffect(uid, monthKey) {
        if (uid == null) return@LaunchedEffect
        expenseListener.value = db.collection("users").document(uid)
            .collection("expenses")
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    return@addSnapshotListener
                }
                val spentMap: MutableMap<String, Double> = mutableMapOf()
                val countMap: MutableMap<String, Int> = mutableMapOf()
                var total = 0.0

                snapshot?.documents?.forEach { doc ->
                    val dateStr = doc.getString("date")
                    val parsedDate = budgetParseDateString(dateStr)
                    val expenseTimeMillis = parsedDate?.time ?: parseCreatedAtMillis(doc.get("createdAt")) ?: return@forEach
                    val cal = Calendar.getInstance().apply { timeInMillis = expenseTimeMillis }
                    val key = "${cal.get(Calendar.YEAR)}-${String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MONTH) + 1)}"
                    if (key != monthKey) return@forEach // only current month

                    val cat = doc.getString("category") ?: "Other"
                    val amt = parseAmount(doc.get("amount"))

                    spentMap[cat] = (spentMap[cat] ?: 0.0) + amt
                    countMap[cat] = (countMap[cat] ?: 0) + 1
                    total += amt
                }

                spentByCategory = spentMap.toMap()
                expenseCountByCategory = countMap.toMap()
                overallSpent = total

                // Check notifications for each budget with anti-spam tracking
                budgets.forEach { b ->
                    val spent = spentMap[b.category] ?: 0.0
                    val percent = if (b.limit > 0) (spent / b.limit) * 100 else 0.0
                    checkAndSendBudgetNotification(context, prefs, b, percent, currency, monthKey)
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
                    IconButton(onClick = { onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = uid != null,
                        onClick = {
                            scope.launch {
                                try {
                                    // Delete budgets for current month
                                    val budgetRef = db.collection("users").document(uid!!)
                                        .collection("budgets")

                                    budgetRef.whereEqualTo("ownerId", uid)
                                        .whereEqualTo("monthKey", monthKey)
                                        .get().await().documents.forEach { it.reference.delete() }

                                    // remove any leftover overall_* doc if present (safety)
                                    budgetRef.document("overall_${monthKey}").delete().await()

                                    budgets = emptyList()
                                    overallLimit = 0.0
                                    Toast.makeText(context, "All budgets reset", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset All Budgets", tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            AppNavigationBar(
                selectedItem = "Budget",
                onItemSelected = { route ->
                    when (route) {
                        "Home" -> context.startActivity(Intent(context, MainActivity::class.java))
                        "Goals" -> context.startActivity(Intent(context, GoalsActivity::class.java))
                        "Analytics" -> context.startActivity(Intent(context, AnalyticsActivity::class.java))
                        "Profile" -> context.startActivity(Intent(context, ProfileActivity::class.java))
                    }
                },
                walletColor = walletColor,
                onAddClick = { editBudget = Budget(category = budgetCategories[0].name) }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        val progress = if (overallLimit > 0) (overallSpent / overallLimit).coerceAtMost(1.0) else 0.0
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(8.dp, RoundedCornerShape(20.dp)),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                walletColor.copy(alpha = 0.15f),
                                                walletColor.copy(alpha = 0.05f)
                                            )
                                        )
                                    )
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column {
                                            Text(
                                                "Overall Budget",
                                                fontWeight = FontWeight.ExtraBold,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                monthKey,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        // show view-only dialog (no creation of a category budget)
                                        IconButton(
                                            onClick = { showOverallDialog = true },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .background(
                                                    walletColor.copy(alpha = 0.1f),
                                                    CircleShape
                                                )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Edit,
                                                contentDescription = "View Overall",
                                                modifier = Modifier.size(20.dp),
                                                tint = walletColor
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(20.dp))

                                    // Progress Section
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .padding(16.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "Spent",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                formatCurrency(overallSpent, currency),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (overallSpent > overallLimit)
                                                    MaterialTheme.colorScheme.error
                                                else
                                                    MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        LinearProgressIndicator(
                                            progress = progress.toFloat(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            color = when {
                                                progress <= 0.7 -> walletColor
                                                progress < 1.0 -> Color(0xFFFFA726)
                                                else -> MaterialTheme.colorScheme.error
                                            },
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(
                                                    "Budget",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    formatCurrency(overallLimit, currency),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    "Remaining",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    formatCurrency((overallLimit - overallSpent).coerceAtLeast(0.0), currency),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (overallLimit - overallSpent > 0)
                                                        walletColor
                                                    else
                                                        MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Category Budgets",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    "${budgets.size} active budgets",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = { editBudget = Budget(category = budgetCategories[0].name) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }

                    if (budgets.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Filled.AccountBalanceWallet,
                                        contentDescription = null,
                                        modifier = Modifier.size(48.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        "No category budgets yet",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        "Tap the + button to create your first budget",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(budgets) { budget ->
                            val spent = spentByCategory[budget.category] ?: 0.0
                            val count = expenseCountByCategory[budget.category] ?: 0
                            val prog = if (budget.limit > 0) (spent / budget.limit).coerceAtMost(1.0) else if (spent > 0) 1.0 else 0.0
                            EnhancedBudgetCard(
                                budget = budget,
                                spent = spent,
                                progress = prog,
                                currency = currency,
                                walletColor = walletColor,
                                transactionCount = count,
                                onClick = { editBudget = budget },
                                onDelete = { budgetToDelete = budget }
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }
    }

    // Delete confirmation dialog
    budgetToDelete?.let { budget ->
        AlertDialog(
            onDismissRequest = { budgetToDelete = null },
            title = { Text("Delete Budget") },
            text = { Text("Are you sure you want to delete the budget for ${budget.name}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (uid != null) {
                            scope.launch {
                                try {
                                    db.collection("users").document(uid)
                                        .collection("budgets")
                                        .document(budget.id)
                                        .delete().await()
                                    budgets = budgets.filter { it.id != budget.id }
                                    // recompute overallLimit
                                    overallLimit = budgets.sumOf { it.limit }
                                    Toast.makeText(context, "Budget deleted", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        budgetToDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { budgetToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Show-only overall dialog (computed) — no saving to budgets collection
    if (showOverallDialog) {
        ViewOverallBudgetDialog(
            currentSpent = overallSpent,
            totalLimit = overallLimit,
            currency = currency,
            walletColor = walletColor,
            onDismiss = { showOverallDialog = false }
        )
    }

    editBudget?.let { budget ->
        EnhancedEditBudgetDialog(
            initial = budget,
            currency = currency,
            walletColor = walletColor,
            onDismiss = { editBudget = null },
            onSave = { updated ->
                if (uid != null) {
                    scope.launch {
                        try {
                            val docRef = if (updated.id.isEmpty()) {
                                db.collection("users").document(uid)
                                    .collection("budgets")
                                    .document()
                            } else {
                                db.collection("users").document(uid)
                                    .collection("budgets")
                                    .document(updated.id)
                            }

                            docRef.set(
                                mapOf(
                                    "name" to updated.name,
                                    "category" to updated.category,
                                    "limit" to updated.limit,
                                    "notificationPercentage" to updated.notificationPercentage,
                                    "monthKey" to monthKey,
                                    "ownerId" to uid,
                                    "createdAt" to (if (updated.id.isEmpty()) System.currentTimeMillis() else updated.createdAt)
                                )
                            ).await()

                            budgets = budgets.toMutableList().apply {
                                removeAll { it.id == updated.id || it.category == updated.category }
                                add(updated.copy(id = docRef.id))
                            }.sortedBy { it.category }

                            // recompute overallLimit after change
                            overallLimit = budgets.sumOf { it.limit }

                            Toast.makeText(context, "Category budget saved", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                editBudget = null
            }
        )
    }
}

/* ---------------- View-Only Overall Budget Dialog ---------------- */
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
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.AccountBalance,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).background(walletColor.copy(alpha = 0.1f), CircleShape).padding(10.dp),
                    tint = walletColor
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text("Overall Budget", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Computed from all category budgets", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Spacer(modifier = Modifier.height(24.dp))

                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatCurrency(currentSpent, currency), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = walletColor)
                    Text("/ ${formatCurrency(totalLimit, currency)}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.height(16.dp))

                LinearProgressIndicator(
                    progress = progress.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
                    color = when {
                        progress <= 0.7 -> walletColor
                        progress < 1.0 -> Color(0xFFFFA726)
                        else -> MaterialTheme.colorScheme.error
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text("${(progress * 100).toInt()}% used", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = walletColor)

                Spacer(modifier = Modifier.height(24.dp))

                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}

/* ---------------- Enhanced Budget Card ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedBudgetCard(
    budget: Budget,
    spent: Double,
    progress: Double,
    currency: String,
    walletColor: Color,
    transactionCount: Int = 0,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val category = budgetCategories.find { it.name == budget.category } ?: budgetCategories[0]
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    category.color.copy(alpha = 0.2f),
                                    category.color.copy(alpha = 0.05f)
                                )
                            ),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = category.color,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = budget.name,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = budget.category,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            onClick = {
                                showMenu = false
                                onClick()
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                onDelete()
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        )
                    }
                }
            }

            // Progress Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Spent",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatCurrency(spent, currency),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (progress > 1.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "Limit",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatCurrency(budget.limit, currency),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LinearProgressIndicator(
                    progress = progress.toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = when {
                        progress <= 0.7 -> category.color
                        progress < 1.0 -> Color(0xFFFFA726)
                        else -> MaterialTheme.colorScheme.error
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${(progress * 100).toInt()}% used",
                        fontSize = 12.sp,
                        color = when {
                            progress <= 0.7 -> MaterialTheme.colorScheme.onSurfaceVariant
                            progress < 1.0 -> Color(0xFFFFA726)
                            else -> MaterialTheme.colorScheme.error
                        },
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // transaction count display (current month)
                        Icon(
                            Icons.Filled.List,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "$transactionCount tx",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Alert at ${budget.notificationPercentage.toInt()}%",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/* ---------------- Enhanced Overall Budget Dialog (old editable version removed) ---------------- */

/* ---------------- Enhanced Edit Budget Dialog ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedEditBudgetDialog(
    initial: Budget,
    currency: String,
    walletColor: Color,
    onDismiss: () -> Unit,
    onSave: (Budget) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var name by remember { mutableStateOf(initial.name) }
    var amount by remember { mutableStateOf(if (initial.limit > 0) initial.limit.toString() else "") }
    var notificationPercentage by remember { mutableStateOf(initial.notificationPercentage.toInt().toString()) }
    var category by remember { mutableStateOf(initial.category) }

    var showPicker by remember { mutableStateOf(false) }

    val nameRequester = remember { FocusRequester() }
    val amountRequester = remember { FocusRequester() }
    val notifRequester = remember { FocusRequester() }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (initial.id.isEmpty()) "Create Budget" else "Edit Budget",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50).replace(Regex("[^a-zA-Z0-9\\s]"), "") },
                    label = { Text("Budget Name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameRequester),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = name.isBlank(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    ),
                    supportingText = { Text("Max 50 characters, letters/numbers/spaces only") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { amountRequester.requestFocus() })
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        if (it.matches(Regex("""^\d{0,7}(\.\d{0,2})?$"""))) amount = it
                    },
                    label = { Text("Budget Limit") },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountRequester),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = amount.isBlank() || (amount.toDoubleOrNull() ?: 0.0) <= 0,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    ),
                    supportingText = { Text("Max: 9,999,999.99") },
                    keyboardActions = KeyboardActions(onNext = { notifRequester.requestFocus() })
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = notificationPercentage,
                    onValueChange = {
                        if (it.isEmpty() || it.toIntOrNull() in 0..100) notificationPercentage = it
                    },
                    label = { Text("Alert Threshold") },
                    suffix = { Text("%") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(notifRequester),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = notificationPercentage.toIntOrNull() !in 0..90,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    ),
                    supportingText = { Text("0–90% (Get notified when spending reaches this percentage)") },
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                )

                Spacer(modifier = Modifier.height(16.dp))

                EnhancedCategorySection(
                    selectedCategory = category,
                    walletColor = walletColor,
                    onCategoryClick = { showPicker = true }
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = {
                            val lim = amount.toDoubleOrNull() ?: 0.0
                            val notifPercent = notificationPercentage.toDoubleOrNull() ?: 80.0
                            if (name.isNotBlank() && lim > 0 && lim <= 9999999.99 && notifPercent in 0.0..100.0) {
                                onSave(initial.copy(
                                    name = name,
                                    category = category,
                                    limit = lim,
                                    notificationPercentage = notifPercent
                                ))
                            } else {
                                Toast.makeText(context, "Please fill all fields correctly (check limits)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = walletColor),
                        enabled = name.isNotBlank() && amount.isNotBlank() && notificationPercentage.isNotBlank()
                    ) {
                        Text("Save")
                    }
                }
            }
        }
        if (showPicker) {
            EnhancedCategoryPickerDialog(
                selectedCategory = category,
                walletColor = walletColor,
                onCategorySelected = { newCat ->
                    category = newCat
                    showPicker = false
                },
                onDismiss = { showPicker = false }
            )
        }
    }
}

@Composable
fun EnhancedCategorySection(
    selectedCategory: String,
    walletColor: Color,
    onCategoryClick: () -> Unit
) {
    val cat = budgetCategories.find { it.name == selectedCategory } ?: budgetCategories[0]

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCategoryClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(cat.color.copy(alpha = 0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        cat.icon,
                        contentDescription = null,
                        tint = cat.color,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        "Category",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        cat.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/* ---------------- Enhanced Category Picker ---------------- */
@Composable
fun EnhancedCategoryPickerDialog(
    selectedCategory: String,
    walletColor: Color,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Choose Category",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "Select a category for your budget",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                budgetCategories.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row.forEach { category ->
                            val isSelected = category.name == selectedCategory
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected)
                                            category.color.copy(alpha = 0.1f)
                                        else
                                            Color.Transparent
                                    )
                                    .clickable { onCategorySelected(category.name) }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .background(
                                            category.color.copy(alpha = if (isSelected) 0.2f else 0.12f),
                                            CircleShape
                                        )
                                        .then(if (isSelected) Modifier.scale(1.15f) else Modifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        category.icon,
                                        contentDescription = null,
                                        tint = category.color,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    category.name,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) category.color else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        repeat(3 - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close")
                }
            }
        }
    }
}

/* ---------------- Loading Screen ---------------- */
@Composable
fun BudgetLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(48.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 3.dp
        )
    }
}

/* ---------------- Utility Functions ---------------- */
private fun currentMonthKey(): String {
    val cal = Calendar.getInstance()
    return String.format(Locale.getDefault(), "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
}

private fun formatCurrency(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001) String.format(Locale.getDefault(), "%s%,.0f", currency, amount)
    else String.format(Locale.getDefault(), "%s%,.2f", currency, amount)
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
    val preThreshold = (threshold - 5).coerceAtLeast(50.0) // e.g., for 60% -> 55%; min 50% to avoid too early
    val budgetKey = "budget_notified_${budget.id}_$monthKey"

    val lastNotifiedStr = prefs.getString(budgetKey, "")
    val lastNotified = lastNotifiedStr?.toDoubleOrNull() ?: 0.0

    // Reset flag if current % dropped below last notified (allows re-notification after edits/deletes)
    if (currentPercent < lastNotified - 1.0) { // Hysteresis: 1% buffer to avoid spam on minor drops
        prefs.edit().putString(budgetKey, "0.0").apply()
        Log.d("BudgetNotification", "Reset flag for ${budget.name}: current ${currentPercent}% < last ${lastNotified}%")
        return // Exit early after reset; next check will handle
    }

    // Check primary threshold: Notify if crossed up with hysteresis
    if (currentPercent >= threshold && currentPercent > lastNotified + 1.0) {
        NotificationCenter.show(
            context = context,
            title = "Budget Alert: ${budget.name}",
            message = "You've reached ${threshold.toInt()}% of your ${budget.category} budget (${formatCurrency(budget.limit, currency)}). Time to review!",
            channelId = NotificationCenter.CHANNEL_BUDGET,
            priority = NotificationCompat.PRIORITY_HIGH
        )
        prefs.edit().putString(budgetKey, currentPercent.toString()).apply()
        Log.d("BudgetNotification", "Primary alert sent for ${budget.name}: ${currentPercent}%")
        return
    }

    // Check pre-threshold if applicable and not yet notified (or crossed up after drop)
    if (currentPercent >= preThreshold && currentPercent > lastNotified + 1.0 && threshold >= 55.0) {
        NotificationCenter.show(
            context = context,
            title = "Approaching Budget Limit: ${budget.name}",
            message = "You're at ${preThreshold.toInt()}% of your ${budget.category} budget. Heads up—${threshold.toInt()}% alert coming soon!",
            channelId = NotificationCenter.CHANNEL_BUDGET,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
        prefs.edit().putString(budgetKey, currentPercent.toString()).apply()
        Log.d("BudgetNotification", "Pre-alert sent for ${budget.name}: ${currentPercent}%")
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
}

/* ---------------- Monthly Budget Reminder Worker ---------------- */
// Add this new Worker class to a separate file: MonthlyBudgetReminderWorker.kt
// But for completeness, here's the code snippet to add:

class MonthlyBudgetReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {
    override fun doWork(): Result {
        NotificationCenter.show(
            context = applicationContext,
            title = "TrackEasy Budget Reminder",
            message = "It's the 1st! Time to set or review your monthly budgets and stay on track.",
            channelId = NotificationCenter.CHANNEL_GENERAL,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )

        // Schedule next month's reminder
        val workManager = WorkManager.getInstance(applicationContext)
        val uniqueName = "monthly_budget_reminder"
        val nextRun = calculateNextFirstAt8AM() // Reuse the function from BudgetActivity
        val delay = nextRun - System.currentTimeMillis()
        if (delay > 0) {
            val nextRequest = OneTimeWorkRequestBuilder<MonthlyBudgetReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, nextRequest)
        }

        return Result.success()
    }

    private fun calculateNextFirstAt8AM(): Long {
        val now = LocalDateTime.now()
        val nextFirst = if (now.dayOfMonth == 1 && now.hour >= 8) {
            now.plusMonths(1).withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0)
        } else {
            now.withDayOfMonth(1).withHour(8).withMinute(0).withSecond(0)
                .let { if (it.isBefore(now)) it.plusMonths(1) else it }
        }
        return nextFirst.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

/* ------------------------------------------------------------
   NEW DATE PARSER FOR BUDGET PAGE (NO CONFLICT)
------------------------------------------------------------ */
fun budgetParseDateString(dateStr: String?): Date? {
    if (dateStr.isNullOrBlank()) return null
    val patterns = listOf(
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

/**
 * Parse createdAt field stored as:
 * - Timestamp -> converts to millis
 * - Number (Long / Double) -> treated as millis
 * - String -> either millis string or ISO instant string
 */
private fun parseCreatedAtMillis(raw: Any?): Long? {
    try {
        return when (raw) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            is String -> {
                raw.trim().let { s ->
                    s.toLongOrNull() ?: try {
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

/**
 * Parse amount that might be stored as Double, Long, String (e.g. "500" or "500.00")
 */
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

@Composable
fun BudgetRoot(
    settingsLoaded: Boolean,
    currency: String,
    walletColor: Color,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    if (settingsLoaded) {
        BudgetScreen(
            currency = currency,
            walletColor = walletColor,
            themeViewModel = themeViewModel,
            onBack = onBack
        )
    } else {
        BudgetLoadingScreen()
    }
}