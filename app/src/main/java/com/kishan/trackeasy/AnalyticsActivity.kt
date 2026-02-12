package com.kishan.trackeasy

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.toColorInt
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.text.format
import kotlin.text.get

/* ============================================
 * ENUMS & DATA CLASSES
 * ============================================ */

/**
 * Time range filter for analytics data
 */
enum class TimeRange(val displayName: String) {
    WEEKLY("Week"),
    MONTHLY("Month"),
    YEARLY("Year")
}

/**
 * Represents a financial transaction (income or expense)
 */
data class AnalyticsTransaction(
    val id: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    val createdAt: Long = 0L,
    val type: String = "" // "expense" or "income"
)

/**
 * Category-wise spending breakdown
 */
data class CategoryBreakdown(
    val category: String,
    val amount: Double,
    val color: Color
)

/**
 * Insight message for the user
 */
data class Insight(
    val text: String,
    val isPositive: Boolean = false
)

/**
 * Daily transaction summary for calendar view
 */
data class DailyTransactionSummary(
    val date: LocalDate,
    val totalIncome: Double,
    val totalExpense: Double,
    val netAmount: Double,
    val transactionCount: Int
)

/**
 * Complete analytics UI state
 */
data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val balance: Double = 0.0,
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val periodIncome: Double = 0.0,
    val periodExpense: Double = 0.0,
    val periodChangePercent: Double = 0.0,
    val transactions: List<AnalyticsTransaction> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdown> = emptyList(),
    val topCategory: CategoryBreakdown = CategoryBreakdown("", 0.0, Color.Gray),
    val savingsRate: Double = 0.0,
    val streakDays: Int = 0,
    val insights: List<Insight> = emptyList(),
    val monthlyTotals: List<Pair<String, Double>> = emptyList(),
    val monthlyIncomes: List<Pair<String, Double>> = emptyList(),
    val trendSeries: List<Pair<String, Double>> = emptyList(),
    val dailySummaries: Map<LocalDate, DailyTransactionSummary> = emptyMap(),
    val overspendPercent: Double = 0.0,
    val healthScore: Double = 0.0,
    val noSpendDays: Int = 0
)

/* ============================================
 * HELPER FUNCTIONS
 * ============================================ */

/**
 * Safely parse date from Firestore document field
 */
fun safeParseDateFromDoc(raw: Any?): Long {
    return try {
        when (raw) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            is String -> {
                raw.trim().let { s ->
                    s.toLongOrNull() ?: try {
                        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).parse(s)?.time ?: 0L
                    } catch (_: Exception) {
                        0L
                    }
                }
            }
            else -> 0L
        }
    } catch (e: Exception) {
        Log.w("AnalyticsParse", "safeParseDateFromDoc failed: ${e.message}")
        0L
    }
}

/**
 * Format currency with proper locale
 */
fun formatCurrency(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001) {
        String.format(Locale.getDefault(), "%s%,.0f", currency, amount)
    } else {
        String.format(Locale.getDefault(), "%s%,.2f", currency, amount)
    }
}

/**
 * Get predefined category colors
 */
fun getCategoryColor(index: Int): Color {
    val colors = listOf(
        Color(0xFF6366F1), // Indigo
        Color(0xFF8B5CF6), // Purple
        Color(0xFFEC4899), // Pink
        Color(0xFFF59E0B), // Amber
        Color(0xFF10B981), // Emerald
        Color(0xFF3B82F6), // Blue
        Color(0xFFEF4444), // Red
        Color(0xFF14B8A6), // Teal
        Color(0xFFF97316), // Orange
        Color(0xFF06B6D4) // Cyan
    )
    return colors[index % colors.size]
}

/**
 * Calculate month key from timestamp
 */
fun getMonthKey(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    return String.format(
        Locale.getDefault(),
        "%04d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1
    )
}

/**
 * Get month display name
 */
fun getMonthDisplayName(monthKey: String): String {
    return try {
        val parts = monthKey.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
        }
        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
    } catch (e: Exception) {
        monthKey
    }
}

/**
 * Parse period key for sorting
 */
fun parsePeriodKey(key: String): Int {
    return when {
        key.startsWith("W") -> key.filter { it.isDigit() }.toIntOrNull() ?: 0
        key.contains("-") -> key.replace("-", "").toIntOrNull() ?: 0
        else -> key.toIntOrNull() ?: 0
    }
}

/* ============================================
 * ACTIVITY
 * ============================================ */

/**
 * Main Analytics Activity
 * Displays comprehensive financial analytics with charts, insights, and calendar view
 */
class AnalyticsActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode) {
                AnalyticsContentMain(themeViewModel)
            }
        }
    }
}

/* ============================================
 * CONTENT INITIALIZATION
 * ============================================ */

/**
 * Main content wrapper - loads user settings
 */
@Composable
fun AnalyticsContentMain(themeViewModel: ThemeViewModel) {
    var settingsLoaded by remember { mutableStateOf(false) }
    var currency by remember { mutableStateOf("₹") }
    var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
    val context = LocalContext.current

    // Load user settings from Firebase
    LaunchedEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        try {
            if (uid != null) {
                val snap = FirebaseFirestore.getInstance().collection("users")
                    .document(uid).get().await()
                currency = if (snap.getString("currency") == "INR") "₹" else snap.getString("currency") ?: "$"
                val colorHex = snap.getString("walletColor")
                walletColor = if (!colorHex.isNullOrEmpty()) {
                    try {
                        Color(colorHex.toColorInt())
                    } catch (_: Exception) {
                        Color(0xFF4CAF50)
                    }
                } else Color(0xFF4CAF50)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to load settings", Toast.LENGTH_SHORT).show()
        } finally {
            settingsLoaded = true
        }
    }

    // Show content once settings are loaded
    AnalyticsRoot(settingsLoaded, currency, walletColor, themeViewModel) {
        (context as? ComponentActivity)?.finish()
    }
}

/**
 * Root composable - shows loading or main screen
 */
@Composable
fun AnalyticsRoot(
    settingsLoaded: Boolean,
    currency: String,
    walletColor: Color,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    if (settingsLoaded) {
        AnalyticsScreen(currency, walletColor, themeViewModel, onBack)
    } else {
        AnalyticsLoadingScreen(walletColor)
    }
}

/**
 * Loading screen with spinner
 */
@Composable
fun AnalyticsLoadingScreen(walletColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(56.dp),
                color = walletColor,
                strokeWidth = 4.dp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                "Loading analytics...",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/* ============================================
 * ANALYTICS CALCULATION ENGINE
 * ============================================ */

/**
 * Calculate comprehensive analytics from transactions
 */
fun calculateAnalytics(
    transactions: List<AnalyticsTransaction>,
    currency: String,
    startingBalance: Double,
    timeRange: TimeRange
): AnalyticsUiState {
    if (transactions.isEmpty()) {
        return AnalyticsUiState(
            isLoading = false,
            balance = startingBalance
        )
    }

    // Separate income and expenses
    val incomes = transactions.filter { it.type == "income" }
    val expenses = transactions.filter { it.type == "expense" }
    val totalIncome = incomes.sumOf { it.amount }
    val totalExpense = expenses.sumOf { it.amount }
    val balance = startingBalance + totalIncome - totalExpense

    // Dynamic grouping based on timeRange for trendSeries and overall period totals
    val sdfMonth = SimpleDateFormat("MMM yyyy", Locale.getDefault())
    val sdfYear = SimpleDateFormat("yyyy", Locale.getDefault())
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val periodKey: (Long) -> String = when (timeRange) {
        TimeRange.MONTHLY -> { ts -> getMonthKey(ts) }
        TimeRange.YEARLY -> { ts -> val cal = Calendar.getInstance().apply { timeInMillis = ts }
            sdfYear.format(cal.time) }
        TimeRange.WEEKLY -> { ts -> val cal = Calendar.getInstance().apply { timeInMillis = ts }
            if (cal.get(Calendar.YEAR) == currentYear) {
                val week = cal.get(Calendar.WEEK_OF_YEAR)
                val shortYear = cal.get(Calendar.YEAR) % 100
                "W${week}-'$shortYear"
            } else ""
        }
    }
    val monthlyData = transactions.groupBy { periodKey(it.createdAt) }.filter { it.key.isNotEmpty() }
    val trendSeries = monthlyData.entries.sortedBy { parsePeriodKey(it.key) }.map { (period, txns) ->
        period to txns.filter { it.type == "expense" }.sumOf { it.amount }
    }.takeLast(6) // Limit to last 6 periods for line chart

    // Always use monthly grouping for Income vs Expense chart (last 6 months)
    val monthKeyFunc: (Long) -> String = { ts -> getMonthKey(ts) }
    val monthData = transactions.groupBy { monthKeyFunc(it.createdAt) }
    val monthlyTotals = monthData.entries.sortedBy { parsePeriodKey(it.key) }.map { (period, txns) ->
        period to txns.filter { it.type == "expense" }.sumOf { it.amount }
    }.takeLast(6)
    val monthlyIncomes = monthData.entries.sortedBy { parsePeriodKey(it.key) }.map { (period, txns) ->
        period to txns.filter { it.type == "income" }.sumOf { it.amount }
    }.takeLast(6)

    // Current and previous period for MoM-like change (dynamic)
    val currentPeriodKey = periodKey(System.currentTimeMillis())
    val currentPeriodTransactions = transactions.filter { periodKey(it.createdAt) == currentPeriodKey }
    val periodIncome = currentPeriodTransactions.filter { it.type == "income" }.sumOf { it.amount }
    val periodExpense = currentPeriodTransactions.filter { it.type == "expense" }.sumOf { it.amount }
    val prevPeriodKey = run {
        val cal = Calendar.getInstance()
        when (timeRange) {
            TimeRange.MONTHLY -> cal.add(Calendar.MONTH, -1)
            TimeRange.YEARLY -> cal.add(Calendar.YEAR, -1)
            TimeRange.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, -1)
        }
        periodKey(cal.timeInMillis)
    }
    val prevPeriodExpense = transactions.filter { it.type == "expense" && periodKey(it.createdAt) == prevPeriodKey }.sumOf { it.amount }
    val periodChangePercent = if (prevPeriodExpense > 0) {
        ((periodExpense - prevPeriodExpense) / prevPeriodExpense) * 100
    } else if (periodExpense > 0) {
        100.0
    } else {
        0.0
    }

    // Category breakdown
    val categoryMap = expenses.groupBy { it.category }
    val categoryBreakdown = categoryMap.entries.mapIndexed { index, entry ->
        CategoryBreakdown(
            category = entry.key,
            amount = entry.value.sumOf { it.amount },
            color = getCategoryColor(index)
        )
    }.sortedByDescending { it.amount }
    val topCategory = categoryBreakdown.firstOrNull() ?: CategoryBreakdown("No expenses", 0.0, Color.Gray)

    // Savings rate
    val savingsRate = if (periodIncome > 0) {
        ((periodIncome - periodExpense) / periodIncome) * 100
    } else 0.0

    // Overspend percent
    val avgExpense = monthlyTotals.map { it.second }.average()
    val overspendPercent = if (avgExpense > 0) ((periodExpense - avgExpense) / avgExpense) * 100 else 0.0

    // Financial health score
    val healthScore = (
            (savingsRate * 0.5) +
                    ((100 - periodExpense / (periodIncome + 1) * 100) * 0.3) +
                    ((100 - kotlin.math.abs(periodChangePercent)) * 0.2)
            ).coerceIn(0.0, 100.0)

    // Daily summaries for calendar (calculate early so it's available for no-spend calculation)
    val dailySummaries = calculateDailySummaries(transactions)

    // No spend days (for current period)
    val currentPeriodDates = run {
        val calStart = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
        when (timeRange) {
            TimeRange.MONTHLY -> {
                calStart.set(Calendar.DAY_OF_MONTH, 1)
                val start = calStart.timeInMillis
                calStart.add(Calendar.MONTH, 1)
                calStart.add(Calendar.DAY_OF_MONTH, -1)
                val end = calStart.timeInMillis
                Pair(start, end)
            }
            TimeRange.YEARLY -> {
                calStart.set(Calendar.DAY_OF_YEAR, 1)
                val start = calStart.timeInMillis
                calStart.add(Calendar.YEAR, 1)
                calStart.add(Calendar.DAY_OF_YEAR, -1)
                val end = calStart.timeInMillis
                Pair(start, end)
            }
            TimeRange.WEEKLY -> {
                calStart.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                val start = calStart.timeInMillis
                calStart.add(Calendar.DAY_OF_YEAR, 6)
                val end = calStart.timeInMillis
                Pair(start, end)
            }
        }
    }
    val noSpendDays = dailySummaries.filterKeys { date ->
        val timestamp = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        timestamp >= currentPeriodDates.first && timestamp <= currentPeriodDates.second
    }.count { it.value.totalExpense == 0.0 }

    // Generate insights
    val insights = generateInsights(
        periodIncome,
        periodExpense,
        savingsRate,
        periodChangePercent,
        topCategory,
        overspendPercent,
        topCategory.amount,
        transactions.filter { periodKey(it.createdAt) == prevPeriodKey && it.category == topCategory.category && it.type == "expense" }.sumOf { it.amount },
        noSpendDays
    )


    return AnalyticsUiState(
        isLoading = false,
        balance = balance,
        totalIncome = totalIncome,
        totalExpense = totalExpense,
        periodIncome = periodIncome,
        periodExpense = periodExpense,
        periodChangePercent = periodChangePercent,
        transactions = transactions,
        categoryBreakdown = categoryBreakdown,
        topCategory = topCategory,
        savingsRate = savingsRate.coerceIn(-100.0, 100.0),
        insights = insights,
        monthlyTotals = monthlyTotals,
        monthlyIncomes = monthlyIncomes,
        trendSeries = trendSeries.toList(), // Ensure it's a list
        dailySummaries = dailySummaries,
        overspendPercent = overspendPercent,
        healthScore = healthScore,
        noSpendDays = noSpendDays
    )
}

/**
 * Generate AI-like insights
 */
fun generateInsights(
    income: Double,
    expense: Double,
    savingsRate: Double,
    momChange: Double,
    topCategory: CategoryBreakdown,
    overspendPercent: Double,
    currentTopAmount: Double,
    prevTopAmount: Double,
    noSpendDays: Int
): List<Insight> {
    val insights = mutableListOf<Insight>()

    // Savings insight
    when {
        savingsRate >= 30 -> insights.add(
            Insight("Excellent! You're saving ${savingsRate.toInt()}% of your income.", true)
        )
        savingsRate >= 20 -> insights.add(
            Insight("Good job! ${savingsRate.toInt()}% savings rate is healthy.", true)
        )
        savingsRate >= 10 -> insights.add(
            Insight("You're saving ${savingsRate.toInt()}%. Try to increase to 20%+.", false)
        )
        savingsRate > 0 -> insights.add(
            Insight("Saving only ${savingsRate.toInt()}%. Consider budgeting better.", false)
        )
        else -> insights.add(
            Insight("Warning: You're spending more than you earn!", false)
        )
    }

    // MoM trend insight
    val safeMomChange = momChange.coerceIn(-300.0, 300.0)
    when {
        safeMomChange < -10 -> insights.add(
            Insight("Great! Spending down ${kotlin.math.abs(safeMomChange).toInt()}% vs last month.", true)
        )
        safeMomChange > 10 -> insights.add(
            Insight("Alert: Spending up ${safeMomChange.toInt()}% vs last month.", false)
        )
    }

    // Top category insight
    if (topCategory.amount > 0) {
        val percentage = if (expense > 0) (topCategory.amount / expense * 100).toInt() else 0
        if (percentage > 40) {
            insights.add(
                Insight("${topCategory.category} takes $percentage% of your budget. Review it!", false)
            )
        }
    }

    // Overspend insight
    if (overspendPercent > 15) {
        insights.add(
            Insight("⚠️ You spent ${overspendPercent.toInt()}% more than your average this period", false)
        )
    }

    // Category trend insight
    val categoryChange = if (prevTopAmount > 0) ((currentTopAmount - prevTopAmount) / prevTopAmount) * 100 else 0.0
    if (categoryChange > 10) {
        insights.add(
            Insight("${topCategory.category} spending increased by ${categoryChange.toInt()}% this period", false)
        )
    } else if (categoryChange < -10) {
        insights.add(
            Insight("${topCategory.category} spending decreased by ${kotlin.math.abs(categoryChange).toInt()}% this period", true)
        )
    }

    // No spend days insight
    if (noSpendDays > 5) {
        insights.add(
            Insight("You had $noSpendDays no-spend days this period 🎉", true)
        )
    }

    return insights
}

/**
 * Calculate daily summaries for calendar
 */
fun calculateDailySummaries(
    transactions: List<AnalyticsTransaction>
): Map<LocalDate, DailyTransactionSummary> {
    return transactions.groupBy { txn ->
        Instant.ofEpochMilli(txn.createdAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    }.mapValues { (date, txns) ->
        val income = txns.filter { it.type == "income" }.sumOf { it.amount }
        val expense = txns.filter { it.type == "expense" }.sumOf { it.amount }
        DailyTransactionSummary(
            date = date,
            totalIncome = income,
            totalExpense = expense,
            netAmount = income - expense,
            transactionCount = txns.size
        )
    }
}

/* ============================================
 * MAIN ANALYTICS SCREEN
 * ============================================ */

/**
 * Main analytics screen with scaffold
 * Loads data from Firebase and displays all analytics components
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    currency: String,
    walletColor: Color,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val db = FirebaseFirestore.getInstance()

    // State management
    var isLoading by remember { mutableStateOf(true) }
    var uiState by remember { mutableStateOf(AnalyticsUiState()) }
    var showResetDialog by remember { mutableStateOf(false) }
    var startingBalance by remember { mutableStateOf(0.0) }
    var selectedLabel by remember { mutableStateOf<String?>(null) }
    var timeRange by remember { mutableStateOf(TimeRange.MONTHLY) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var selectedBarCategory by remember { mutableStateOf<String?>(null) }
    var baseCalculated by remember { mutableStateOf<AnalyticsUiState?>(null) }

    // Load analytics data from Firebase
    LaunchedEffect(uid) {
        isLoading = true
        try {
            // Get starting balance
            val userSnap = db.collection("users").document(uid).get().await()
            startingBalance = when (val raw = userSnap.get("startingBalance")) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull() ?: 0.0
                else -> 0.0
            }

            // Fetch expenses
            val expensesSnap = db.collection("users").document(uid)
                .collection("expenses")
                .whereEqualTo("ownerId", uid)
                .get().await()

            // Fetch incomes
            val incomesSnap = db.collection("users").document(uid)
                .collection("incomes")
                .whereEqualTo("ownerId", uid)
                .get().await()

            // Parse expenses
            val expenses = expensesSnap.documents.mapNotNull { doc ->
                try {
                    val amt = when (val raw = doc.get("amount")) {
                        is Number -> raw.toDouble()
                        is String -> raw.toDoubleOrNull() ?: 0.0
                        else -> 0.0
                    }
                    val createdAt = safeParseDateFromDoc(doc.get("date"))
                    AnalyticsTransaction(
                        id = doc.id,
                        category = doc.getString("category") ?: "Other",
                        amount = amt,
                        createdAt = createdAt,
                        type = "expense"
                    )
                } catch (e: Exception) {
                    Log.e("Analytics", "Expense parse error: ${e.message}")
                    null
                }
            }

            // Parse incomes
            val incomes = incomesSnap.documents.mapNotNull { doc ->
                try {
                    val amt = when (val raw = doc.get("amount")) {
                        is Number -> raw.toDouble()
                        is String -> raw.toDoubleOrNull() ?: 0.0
                        else -> 0.0
                    }
                    val createdAt = safeParseDateFromDoc(doc.get("date"))
                    AnalyticsTransaction(
                        id = doc.id,
                        category = doc.getString("category") ?: "Salary",
                        amount = amt,
                        createdAt = createdAt,
                        type = "income"
                    )
                } catch (e: Exception) {
                    Log.e("Analytics", "Income parse error: ${e.message}")
                    null
                }
            }

            // Combine and filter transactions
            val allTransactions = (expenses + incomes)
                .filter { it.amount > 0 && it.createdAt > 0L }
                .sortedBy { it.createdAt }

            // Calculate analytics
            val fullState = calculateAnalytics(allTransactions, currency, startingBalance, timeRange)
            baseCalculated = fullState
            uiState = fullState
            selectedLabel = uiState.trendSeries.lastOrNull()?.first ?: uiState.monthlyTotals.lastOrNull()?.first
        } catch (e: Exception) {
            Log.e("Analytics", "Failed to load analytics", e)
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            isLoading = false
        }
    }

    // Recalculate when time range changes
    LaunchedEffect(timeRange) {
        baseCalculated?.let { base ->
            uiState = calculateAnalytics(
                base.transactions,
                currency,
                startingBalance,
                timeRange
            )
            selectedLabel = uiState.trendSeries.lastOrNull()?.first ?: uiState.monthlyTotals.lastOrNull()?.first
        }
    }

    // Main scaffold with top bar and bottom navigation
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "Financial Analytics",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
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
                        onClick = { showResetDialog = true },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp)
                            .background(
                                Color(0xFFFF5252).copy(alpha = 0.12f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Reset",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            AppNavigationBar(
                selectedItem = "Analytics",
                onItemSelected = { route ->
                    if (route != "Analytics") {
                        when (route) {
                            "Home" -> context.startActivity(Intent(context, MainActivity::class.java))
                            "Budget" -> context.startActivity(Intent(context, BudgetActivity::class.java))
                            "Goals" -> context.startActivity(Intent(context, GoalsActivity::class.java))
                            "Profile" -> context.startActivity(Intent(context, ProfileActivity::class.java))
                        }
                    }
                },
                walletColor = walletColor,
                onAddClick = { }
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
                LoadingState(walletColor)
            } else if (uiState.transactions.isEmpty()) {
                EmptyAnalyticsState(walletColor)
            } else {
                // Main content with scroll
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Overall Financial Summary Card
                    item {
                        OverallFinancialCard(
                            balance = uiState.balance,
                            totalIncome = uiState.totalIncome,
                            totalExpense = uiState.totalExpense,
                            monthlyIncome = uiState.periodIncome,
                            monthlyExpense = uiState.periodExpense,
                            savingsRate = uiState.savingsRate,
                            currency = currency,
                            walletColor = walletColor,
                            healthScore = uiState.healthScore
                        )
                    }

                    // Time Range Selector
                    item {
                        TimeRangeSelector(
                            selectedRange = timeRange,
                            onRangeSelected = { timeRange = it }
                        )
                    }

                    // Line Trend Chart (added from previous code)
                    item {
                        SectionHeader(
                            title = "Spending Trend",
                            icon = Icons.Default.ShowChart
                        )
                        LineTrendChart(
                            title = when (timeRange) {
                                TimeRange.WEEKLY -> "Weekly Spending Trend"
                                TimeRange.MONTHLY -> "Monthly Spending Trend"
                                TimeRange.YEARLY -> "Yearly Spending Trend"
                            },
                            series = uiState.trendSeries,
                            currency = currency,
                            walletColor = walletColor
                        )
                    }

                    // Insights Section if (uiState.insights.isNotEmpty())
                    item {
                        InsightsSection(
                            insights = uiState.insights,
                            walletColor = walletColor
                        )
                    }

                    // Income vs Expense Trend Chart
                    item {
                        IncomeVsExpenseTrendChart(
                            monthlyTotals = uiState.monthlyTotals,
                            monthlyIncomes = uiState.monthlyIncomes,
                            currency = currency,
                            walletColor = walletColor,
                            selectedLabel = selectedLabel,
                            onBarClick = { label ->
                                selectedLabel = if (selectedLabel == label) null else label
                            }
                        )
                    }

                    // Selected Month Details (when bar is clicked)
                    selectedLabel?.let { label ->
                        item {
                            SelectedMonthDetailsCard(
                                monthKey = label,
                                transactions = uiState.transactions.filter { getMonthKey(it.createdAt) == label },
                                currency = currency,
                                walletColor = walletColor
                            )
                        }
                    }

                    // Category Analysis Section
                    item {
                        SectionHeader(
                            title = "Category Analysis",
                            icon = Icons.Default.PieChart
                        )
                    }

                    // Category Pie Chart
                    item {
                        CategoryPieChart(
                            categoryBreakdown = uiState.categoryBreakdown,
                            totalExpense = uiState.totalExpense,
                            currency = currency
                        )
                    }

                    // Calendar Section
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        SectionHeader(
                            title = "Transaction Calendar",
                            icon = Icons.Default.CalendarMonth
                        )
                    }

                    // Transaction Calendar
                    item {
                        TransactionCalendar(
                            dailySummaries = uiState.dailySummaries,
                            onDateClick = { selectedDate = it }
                        )
                    }

                    // Bottom spacing
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }

        // Reset confirmation dialog
        if (showResetDialog) {
            AlertDialog(
                onDismissRequest = { showResetDialog = false },
                title = { Text("Reset Analytics Data", fontWeight = FontWeight.Bold) },
                text = { Text("This will permanently delete all your transaction data. This action cannot be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                try {
                                    // Delete all expenses
                                    val expenses = db.collection("users").document(uid)
                                        .collection("expenses")
                                        .whereEqualTo("ownerId", uid).get().await()
                                    expenses.documents.forEach { it.reference.delete() }

                                    // Delete all incomes
                                    val incomes = db.collection("users").document(uid)
                                        .collection("incomes")
                                        .whereEqualTo("ownerId", uid).get().await()
                                    incomes.documents.forEach { it.reference.delete() }

                                    uiState = AnalyticsUiState(isLoading = false)
                                    Toast.makeText(context, "All data deleted", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Reset failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    showResetDialog = false
                                }
                            }
                        }
                    ) {
                        Text("Delete All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Date detail dialog for calendar
        selectedDate?.let { date ->
            DateDetailDialog(
                date = date,
                summary = uiState.dailySummaries[date],
                currency = currency,
                walletColor = walletColor,
                onDismiss = { selectedDate = null }
            )
        }
    }
}

/* ============================================
 * LOADING & EMPTY STATES
 * ============================================ */

/**
 * Loading state with animated spinner
 */
@Composable
fun LoadingState(walletColor: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = walletColor,
                modifier = Modifier.size(56.dp),
                strokeWidth = 4.dp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                "Analyzing your finances...",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Empty state when no transactions exist
 */
@Composable
fun EmptyAnalyticsState(walletColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(walletColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Analytics,
                    contentDescription = null,
                    modifier = Modifier.size(60.dp),
                    tint = walletColor.copy(alpha = 0.5f)
                )
            }
            Text(
                text = "No Data Available",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Start adding income and expenses to see your financial analytics here",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
        }
    }
}

/* ============================================
 * UI HELPER COMPONENTS
 * ============================================ */

/**
 * Section header with icon
 */
@Composable
fun SectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Time range selector chips
 */
@Composable
fun TimeRangeSelector(
    selectedRange: TimeRange,
    onRangeSelected: (TimeRange) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TimeRange.entries.forEach { range ->
                val isSelected = range == selectedRange
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable { onRangeSelected(range) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Text(
                            text = range.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/* ============================================
 * OVERALL FINANCIAL SUMMARY CARD
 * ============================================ */

@Composable
fun OverallFinancialCard(
    balance: Double,
    totalIncome: Double,
    totalExpense: Double,
    monthlyIncome: Double,
    monthlyExpense: Double,
    savingsRate: Double,
    currency: String,
    walletColor: Color,
    healthScore: Double
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(24.dp),
                spotColor = walletColor.copy(alpha = 0.3f)
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            walletColor.copy(alpha = 0.12f),
                            walletColor.copy(alpha = 0.06f),
                            walletColor.copy(alpha = 0.02f)
                        )
                    )
                )
        ) {
            // Decorative circles
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = walletColor.copy(alpha = 0.06f),
                    radius = size.width * 0.3f,
                    center = Offset(size.width * 1.1f, -size.height * 0.15f)
                )
                drawCircle(
                    color = walletColor.copy(alpha = 0.04f),
                    radius = size.width * 0.2f,
                    center = Offset(-size.width * 0.05f, size.height * 0.85f)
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
                            modifier = Modifier
                                .size(44.dp)
                                .background(walletColor.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = walletColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                "Total Balance",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Current month overview",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))

                // Balance Display
                Text(
                    formatCurrency(balance, currency),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = walletColor,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(20.dp))

                // Income and Expense Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Income Card
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF4CAF50).copy(alpha = 0.1f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Income",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                formatCurrency(monthlyIncome, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF4CAF50),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Expense Card
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFF5252).copy(alpha = 0.1f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = null,
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Expense",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                formatCurrency(monthlyExpense, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF5252),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))

                // Savings Rate
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Savings Rate",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${savingsRate.toInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                savingsRate >= 30 -> Color(0xFF4CAF50)
                                savingsRate >= 10 -> Color(0xFFFFA726)
                                else -> Color(0xFFFF5252)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((savingsRate / 100f).coerceIn(0.0, 1.0).toFloat())
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = when {
                                            savingsRate >= 30 -> listOf(Color(0xFF4CAF50), Color(0xFF66BB6A))
                                            savingsRate >= 10 -> listOf(Color(0xFFFFA726), Color(0xFFFFB74D))
                                            else -> listOf(Color(0xFFFF5252), Color(0xFFFF6B6B))
                                        }
                                    )
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))

                // Financial Health Score
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Financial Health",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${healthScore.toInt()}/100",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                healthScore >= 80 -> Color(0xFF4CAF50)
                                healthScore >= 60 -> Color(0xFFFFA726)
                                else -> Color(0xFFFF5252)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((healthScore / 100f).toFloat())
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = when {
                                            healthScore >= 80 -> listOf(Color(0xFF4CAF50), Color(0xFF66BB6A))
                                            healthScore >= 60 -> listOf(Color(0xFFFFA726), Color(0xFFFFB74D))
                                            else -> listOf(Color(0xFFFF5252), Color(0xFFFF6B6B))
                                        }
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

/* ============================================
 * INSIGHTS SECTION
 * ============================================ */

@Composable
fun InsightsSection(
    insights: List<Insight>,
    walletColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFFB74D),
                                    Color(0xFFFFA726)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    "Insights",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            insights.forEach { insight ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (insight.isPositive) Color(0xFF4CAF50).copy(alpha = 0.1f) else Color(0xFFFF9800).copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (insight.isPositive) Icons.Default.CheckCircle else Icons.Default.Info,
                            contentDescription = null,
                            tint = if (insight.isPositive) Color(0xFF4CAF50) else Color(0xFFFF9800),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            insight.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/* ============================================
 * INCOME VS EXPENSE TREND CHART
 * ============================================ */

@Composable
fun IncomeVsExpenseTrendChart(
    monthlyTotals: List<Pair<String, Double>>,
    monthlyIncomes: List<Pair<String, Double>>,
    currency: String,
    walletColor: Color,
    selectedLabel: String?,
    onBarClick: (String) -> Unit
) {
    val rememberedMonthlyTotals = remember(monthlyTotals) { monthlyTotals }
    val rememberedMonthlyIncomes = remember(monthlyIncomes) { monthlyIncomes }

    val displayData = rememberedMonthlyTotals
    val displayIncomes = rememberedMonthlyIncomes
    if (displayData.isEmpty()) return
    val maxValue = maxOf(
        displayData.maxOfOrNull { it.second } ?: 0.0,
        displayIncomes.maxOfOrNull { it.second } ?: 0.0
    ).coerceAtLeast(1.0)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF3B82F6),
                                    Color(0xFF2563EB)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.BarChart,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Income vs Expense Trend",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Last 6 months",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            // Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(color = Color(0xFF4CAF50), label = "Income")
                Spacer(modifier = Modifier.width(24.dp))
                LegendItem(color = Color(0xFFFF5252), label = "Expense")
            }
            Spacer(modifier = Modifier.height(20.dp))

            // Bar Chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                displayData.forEachIndexed { index, (monthKey, expense) ->
                    val income = displayIncomes.getOrNull(index)?.second ?: 0.0
                    val isSelected = monthKey == selectedLabel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        // Income and Expense bars side by side
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            // Income bar
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight((income / maxValue).toFloat())
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFF4CAF50),
                                                Color(0xFF66BB6A)
                                            )
                                        )
                                    )
                                    .clickable { onBarClick(monthKey) }
                                    .then(
                                        if (isSelected) Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                                        ) else Modifier
                                    )
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            // Expense bar
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight((expense / maxValue).toFloat())
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFFFF5252),
                                                Color(0xFFFF6B6B)
                                            )
                                        )
                                    )
                                    .clickable { onBarClick(monthKey) }
                                    .then(
                                        if (isSelected) Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                                        ) else Modifier
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        // Month label (generalized for display)
                        Text(
                            getMonthDisplayName(monthKey).split(" ")[0].take(3),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Tap instruction
            Text(
                "Tap on bars to see details",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ============================================
 * SELECTED MONTH DETAILS CARD
 * ============================================ */

@Composable
fun SelectedMonthDetailsCard(
    monthKey: String,
    transactions: List<AnalyticsTransaction>,
    currency: String,
    walletColor: Color
) {
    // Generalized to SelectedPeriodDetailsCard, but since bars are monthly, keep name
    val income = transactions.filter { it.type == "income" }.sumOf { it.amount }
    val expense = transactions.filter { it.type == "expense" }.sumOf { it.amount }
    val net = income - expense
    val displayLabel = when {
        monthKey.startsWith("W") -> monthKey // Week format
        monthKey.length == 4 -> monthKey // Year
        else -> getMonthDisplayName(monthKey) // Month
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Period Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        displayLabel,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${transactions.size} transactions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (net >= 0) Color(0xFF4CAF50).copy(alpha = 0.2f) else Color(0xFFFF5252).copy(alpha = 0.2f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (net >= 0) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                            contentDescription = null,
                            tint = if (net >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            formatCurrency(kotlin.math.abs(net), currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (net >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Stats Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Income",
                    value = formatCurrency(income, currency),
                    icon = Icons.Default.ArrowUpward,
                    color = Color(0xFF4CAF50)
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Expense",
                    value = formatCurrency(expense, currency),
                    icon = Icons.Default.ArrowDownward,
                    color = Color(0xFFFF5252)
                )
            }

            // Categories breakdown
            val categoryExpenses = transactions
                .filter { it.type == "expense" }
                .groupBy { it.category }
                .map { (cat, txns) -> cat to txns.sumOf { it.amount } }
                .sortedByDescending { it.second }
                .take(3)
            if (categoryExpenses.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Top Categories",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    categoryExpenses.forEach { (category, amount) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(walletColor)
                                )
                                Text(
                                    category,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                formatCurrency(amount, currency),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.1f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/* ============================================
 * CATEGORY PIE CHART
 * ============================================ */

@Composable
fun CategoryPieChart(
    categoryBreakdown: List<CategoryBreakdown>,
    totalExpense: Double,
    currency: String
) {
    if (categoryBreakdown.isEmpty()) return
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val surfaceColor2 = MaterialTheme.colorScheme.surface
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Spacer(modifier = Modifier.height(20.dp))

            // Pie Chart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    var startAngle = -90f
                    val centerX = size.width / 2
                    val centerY = size.height / 2
                    val radius = size.minDimension / 2.6f

                    // Draw shadow
                    categoryBreakdown.forEach { category ->
                        val sweep = ((category.amount / totalExpense) * 360f).toFloat()
                        drawArc(
                            color = category.color.copy(alpha = 0.3f),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(
                                centerX - radius + 4.dp.toPx(),
                                centerY - radius + 4.dp.toPx()
                            ),
                            size = Size(radius * 2, radius * 2)
                        )
                        startAngle += sweep
                    }

                    // Draw main pie
                    startAngle = -90f
                    categoryBreakdown.forEach { category ->
                        val sweep = ((category.amount / totalExpense) * 360f).toFloat()
                        drawArc(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    category.color,
                                    category.color.copy(alpha = 0.8f)
                                ),
                                center = Offset(centerX, centerY),
                                radius = radius
                            ),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(centerX - radius, centerY - radius),
                            size = Size(radius * 2, radius * 2)
                        )
                        startAngle += sweep
                    }

                    // Center hole
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(surfaceColor, surfaceColor2)
                        ),
                        radius = radius * 0.55f,
                        center = Offset(centerX, centerY)
                    )
                }

                // Center text
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        formatCurrency(totalExpense, currency),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Total Spent",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // Category List
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                categoryBreakdown.forEach { category ->
                    val percentage = ((category.amount / totalExpense) * 100).toInt()
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = category.color.copy(alpha = 0.08f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    category.color,
                                                    category.color.copy(alpha = 0.8f)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$percentage%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        category.category,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        formatCurrency(category.amount, currency),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Progress bar
                            Box(
                                modifier = Modifier
                                    .width(60.dp)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(percentage / 100f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    category.color,
                                                    category.color.copy(alpha = 0.7f)
                                                )
                                            )
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ============================================
 * TRANSACTION CALENDAR
 * ============================================ */

@Composable
fun TransactionCalendar(
    dailySummaries: Map<LocalDate, DailyTransactionSummary>,
    onDateClick: (LocalDate) -> Unit
) {
    var monthOffset by remember { mutableStateOf(0) }
    val currentMonth = remember(monthOffset) { YearMonth.now().plusMonths(monthOffset.toLong()) }
    val firstDayOfMonth = currentMonth.atDay(1)
    val daysInMonth = currentMonth.lengthOfMonth()
    // Adjust for Monday start (0 = Monday, 6 = Sunday)
    val firstDayOfWeek = (firstDayOfMonth.dayOfWeek.value - 1) % 7
    val title = currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    val today = LocalDate.now()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Month Navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { monthOffset-- },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Previous Month",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = { monthOffset++ },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        Icons.Default.ArrowForward,
                        contentDescription = "Next Month",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            // Week Day Headers (Mon - Sun)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { day ->
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Calendar Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier.height(280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Empty cells for first week
                items(firstDayOfWeek) {
                    Box(modifier = Modifier.size(40.dp))
                }

                // Days of month
                items(daysInMonth) { index ->
                    val date = firstDayOfMonth.plusDays(index.toLong())
                    val summary = dailySummaries[date]
                    val hasData = summary != null
                    val isToday = date == today
                    val (bgColor, borderColor, textColor) = when {
                        !hasData && isToday -> Triple(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary
                        )
                        !hasData -> Triple(
                            Color.Transparent,
                            Color.Transparent,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        summary.netAmount > 0 -> Triple(
                            Color(0xFF4CAF50).copy(alpha = 0.15f),
                            Color(0xFF4CAF50),
                            Color(0xFF2E7D32)
                        )
                        summary.netAmount < 0 -> Triple(
                            Color(0xFFFF5252).copy(alpha = 0.15f),
                            Color(0xFFFF5252),
                            Color(0xFFC62828)
                        )
                        else -> Triple(
                            Color(0xFF0CFDCD).copy(alpha = 0.15f),
                            Color(0xFF0CFDCD),
                            Color(0xFF0CFDCD)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bgColor)
                            .clickable(enabled = hasData) { onDateClick(date) }
                            .border(
                                width = if (hasData || isToday) 2.dp else 0.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (hasData || isToday) FontWeight.Bold else FontWeight.Normal,
                                color = textColor,
                                fontSize = 14.sp
                            )
                            // Small indicator dot for transactions
                            if (hasData) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(borderColor)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            // Enhanced Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                CalendarLegendItem(
                    color = Color(0xFF4CAF50),
                    label = "Profit"
                )
                CalendarLegendItem(
                    color = Color(0xFFFF5252),
                    label = "Loss"
                )
                CalendarLegendItem(
                    color = Color(0xFF0CFDCD),
                    label = "Even"
                )
            }
        }
    }
}

@Composable
private fun CalendarLegendItem(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color.copy(alpha = 0.3f))
                .border(
                    width = 2.dp,
                    color = color,
                    shape = RoundedCornerShape(4.dp)
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ============================================
 * DATE DETAIL DIALOG
 * ============================================ */

@Composable
fun DateDetailDialog(
    date: LocalDate,
    summary: DailyTransactionSummary?,
    currency: String,
    walletColor: Color,
    onDismiss: () -> Unit
) {
    if (summary == null) {
        onDismiss()
        return
    }
    val dateFormatter = DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy")
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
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
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(walletColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = walletColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                date.format(dateFormatter),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${summary.transactionCount} ${if (summary.transactionCount == 1) "transaction" else "transactions"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )

                // Stats Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Income Card
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF4CAF50).copy(alpha = 0.1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                formatCurrency(summary.totalIncome, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF4CAF50)
                            )
                            Text(
                                "Income",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Expense Card
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFF5252).copy(alpha = 0.1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowDownward,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                formatCurrency(summary.totalExpense, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF5252)
                            )
                            Text(
                                "Expense",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Net Amount Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = if (summary.netAmount >= 0) Color(0xFF4CAF50).copy(alpha = 0.1f) else Color(0xFFFF5252).copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (summary.netAmount >= 0) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                contentDescription = null,
                                tint = if (summary.netAmount >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                "Net ${if (summary.netAmount >= 0) "Profit" else "Loss"}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            formatCurrency(kotlin.math.abs(summary.netAmount), currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.netAmount >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252)
                        )
                    }
                }

                // Close Button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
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

/* ============================================
 * ANALYTICS CONTENT WITH CONTROLS
 * ============================================ */

/**
 * Analytics content wrapper with time range controls
 * This was referenced in Part 2 but not fully implemented
 */
@Composable
fun AnalyticsContentWithControls(
    state: AnalyticsUiState,
    currency: String,
    walletColor: Color,
    timeRange: TimeRange,
    onTimeRangeChange: (TimeRange) -> Unit,
    selectedLabel: String?,
    onSelectLabel: (String?) -> Unit,
    onDateClick: (LocalDate) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Overall Financial Summary Card
        item {
            OverallFinancialCard(
                balance = state.balance,
                totalIncome = state.totalIncome,
                totalExpense = state.totalExpense,
                monthlyIncome = state.periodIncome,
                monthlyExpense = state.periodExpense,
                savingsRate = state.savingsRate,
                currency = currency,
                walletColor = walletColor,
                healthScore = state.healthScore
            )
        }

        // Time Range Selector
        item {
            TimeRangeSelector(
                selectedRange = timeRange,
                onRangeSelected = onTimeRangeChange
            )
        }

        // Insights Section if (state.insights.isNotEmpty())
        item {
            InsightsSection(
                insights = state.insights,
                walletColor = walletColor
            )
        }

        // Income vs Expense Trend Chart
        item {
            IncomeVsExpenseTrendChart(
                monthlyTotals = state.monthlyTotals,
                monthlyIncomes = state.monthlyIncomes,
                currency = currency,
                walletColor = walletColor,
                selectedLabel = selectedLabel,
                onBarClick = onSelectLabel
            )
        }

        // In the LazyColumn, update the Selected... call to use dynamic filter
        selectedLabel?.let { label ->
            item {
                SelectedMonthDetailsCard(
                    monthKey = label,
                    transactions = state.transactions.filter { txn: AnalyticsTransaction ->
                        val keyFunc: (Long) -> String = when (timeRange) {
                            TimeRange.MONTHLY -> { ts: Long -> getMonthKey(ts) }
                            TimeRange.YEARLY -> { ts: Long ->
                                val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                SimpleDateFormat("yyyy", Locale.getDefault()).format(cal.time)
                            }
                            TimeRange.WEEKLY -> { ts: Long -> getWeekNumberLabel(ts) }
                        }
                        keyFunc(txn.createdAt) == label
                    },
                    currency = currency,
                    walletColor = walletColor
                )
            }
        }

        // Category Analysis Section
        item {
            SectionHeader(
                title = "Category Analysis",
                icon = Icons.Default.PieChart
            )
        }

        // Category Pie Chart
        item {
            CategoryPieChart(
                categoryBreakdown = state.categoryBreakdown,
                totalExpense = state.totalExpense,
                currency = currency
            )
        }

        // Calendar Section
        item {
            Spacer(modifier = Modifier.height(8.dp))
            SectionHeader(
                title = "Transaction Calendar",
                icon = Icons.Default.CalendarMonth
            )
        }

        // Transaction Calendar
        item {
            TransactionCalendar(
                dailySummaries = state.dailySummaries,
                onDateClick = onDateClick
            )
        }

        // Bottom spacing
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

fun getWeekNumberLabel(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    return if (cal.get(Calendar.YEAR) == currentYear) {
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        val shortYear = cal.get(Calendar.YEAR) % 100
        "W${week}-'$shortYear"
    } else {
        "" // matches the periodKey behavior used elsewhere
    }
}

/* ============================================
 * ADDITIONAL UTILITY COMPONENTS
 * ============================================ */

/**
 * Animated stat badge component
 */
@Composable
fun AnimatedStatBadge(
    label: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
            }
        }
    }
}

/**
 * Progress indicator with animation
 */
@Composable
fun AnimatedProgressBar(
    progress: Float,
    color: Color,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    height: androidx.compose.ui.unit.Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val animatedProgress = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        animatedProgress.animateTo(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = tween(
                durationMillis = 1000,
                easing = EaseOutCubic
            )
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(backgroundColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress.value)
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            color,
                            color.copy(alpha = 0.8f)
                        )
                    )
                )
        )
    }
}

/**
 * Trend indicator component
 */
@Composable
fun TrendIndicator(
    percentage: Double,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (isPositive) Color(0xFF4CAF50) else Color(0xFFFF5252)
    val icon = if (isPositive) Icons.Default.TrendingUp else Icons.Default.TrendingDown
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.15f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "${if (isPositive) "+" else ""}${String.format("%.1f", percentage)}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

/**
 * Info card component for tips and suggestions
 */
@Composable
fun InfoCard(
    title: String,
    message: String,
    icon: ImageVector = Icons.Default.Info,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

/* ============================================
 * ENHANCED EMPTY STATE WITH SUGGESTIONS
 * ============================================ */

@Composable
fun EnhancedEmptyAnalyticsState(
    walletColor: Color,
    onCreateTransaction: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Animated icon
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                walletColor.copy(alpha = 0.15f),
                                walletColor.copy(alpha = 0.05f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Analytics,
                    contentDescription = null,
                    modifier = Modifier.size(70.dp),
                    tint = walletColor.copy(alpha = 0.6f)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "No Analytics Yet",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Start tracking your finances to see powerful insights and analytics",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp
                )
            }

            // Feature highlights
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureHighlight(
                    icon = Icons.Default.TrendingUp,
                    title = "Track Trends",
                    description = "Monitor income and expenses over time"
                )
                FeatureHighlight(
                    icon = Icons.Default.PieChart,
                    title = "Category Breakdown",
                    description = "See where your money goes"
                )
                FeatureHighlight(
                    icon = Icons.Default.Lightbulb,
                    title = "Smart Insights",
                    description = "Get personalized financial tips"
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onCreateTransaction,
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = walletColor
                )
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Add First Transaction",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun FeatureHighlight(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/* ============================================
 * PERFORMANCE OPTIMIZATIONS
 * ============================================ */

/**
 * Remember calculated values to avoid recomposition
 */
@Composable
fun rememberAnalyticsCalculations(
    transactions: List<AnalyticsTransaction>,
    startingBalance: Double
): AnalyticsCalculations {
    return remember(transactions, startingBalance) {
        val income = transactions.filter { it.type == "income" }.sumOf { it.amount }
        val expense = transactions.filter { it.type == "expense" }.sumOf { it.amount }
        AnalyticsCalculations(
            totalIncome = income,
            totalExpense = expense,
            balance = startingBalance + income - expense,
            netSavings = income - expense
        )
    }
}

data class AnalyticsCalculations(
    val totalIncome: Double,
    val totalExpense: Double,
    val balance: Double,
    val netSavings: Double
)

/* ============================================
 * THEME-AWARE COLOR UTILITIES
 * ============================================ */

/**
 * Get appropriate color based on value (positive/negative)
 */
@Composable
fun getValueColor(value: Double): Color {
    return when {
        value > 0 -> Color(0xFF4CAF50)
        value < 0 -> Color(0xFFFF5252)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * Get status color based on percentage
 */
@Composable
fun getStatusColor(percentage: Double, threshold: Double = 75.0): Color {
    return when {
        percentage >= threshold -> Color(0xFF4CAF50)
        percentage >= threshold * 0.7 -> Color(0xFFFFA726)
        else -> Color(0xFFFF5252)
    }
}

/* ============================================
 * ADDITIONAL CHART TYPES (OPTIONAL)
 * ============================================ */

/**
 * Simple line chart for trends (alternative to bar chart)
 */
@Composable
fun SimpleTrendLineChart(
    data: List<Pair<String, Double>>,
    color: Color,
    modifier: Modifier = Modifier
) {
    if (data.isEmpty()) return
    val maxValue = data.maxOf { it.second }.coerceAtLeast(1.0)
    Canvas(modifier = modifier.fillMaxWidth().height(150.dp)) {
        val width = size.width
        val height = size.height
        val spacing = width / (data.size - 1).coerceAtLeast(1)
        val points = data.mapIndexed { index, (_, value) ->
            Offset(
                x = index * spacing,
                y = height - (value / maxValue * height * 0.9f).toFloat()
            )
        }

        // Draw line
        if (points.size > 1) {
            for (i in 0 until points.size - 1) {
                drawLine(
                    color = color,
                    start = points[i],
                    end = points[i + 1],
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Draw points
        points.forEach { point ->
            drawCircle(color = color, radius = 6.dp.toPx(), center = point)
            drawCircle(color = Color.White, radius = 3.dp.toPx(), center = point)
        }
    }
}

/* ============================================
 * ANALYTICS EXPORT UTILITY (BONUS)
 * ============================================ */

/**
 * Format analytics data for export/sharing
 */
fun formatAnalyticsReport(
    state: AnalyticsUiState,
    currency: String
): String {
    return buildString {
        appendLine("═══════════════════════════════")
        appendLine(" FINANCIAL ANALYTICS REPORT")
        appendLine("═══════════════════════════════")
        appendLine()
        appendLine("SUMMARY")
        appendLine("Current Balance: ${formatCurrency(state.balance, currency)}")
        appendLine("Total Income: ${formatCurrency(state.totalIncome, currency)}")
        appendLine("Total Expense: ${formatCurrency(state.totalExpense, currency)}")
        appendLine("Savings Rate: ${state.savingsRate.toInt()}%")
        appendLine()
        appendLine("CURRENT MONTH")
        appendLine("Income: ${formatCurrency(state.periodIncome, currency)}")
        appendLine("Expense: ${formatCurrency(state.periodExpense, currency)}")
        appendLine()
        appendLine("TOP CATEGORIES")
        state.categoryBreakdown.take(5).forEach { category ->
            val percentage = if (state.totalExpense > 0) (category.amount / state.totalExpense * 100).toInt() else 0
            appendLine("${category.category}: ${formatCurrency(category.amount, currency)} ($percentage%)")
        }
        appendLine()
        appendLine("INSIGHTS")
        state.insights.forEach { insight ->
            appendLine("• ${insight.text}")
        }
        appendLine()
        appendLine("═══════════════════════════════")
        appendLine("Generated on ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())}")
    }
}

/* ============================================
 * MISSING IMPORT FOR JAVA TIME
 * ============================================ */

// import java.time.Instant

/* ============================================
 * END OF ANALYTICS ACTIVITY
 * ============================================ */

/* ============================================
 * LINE TREND CHART FROM PREVIOUS CODE
 * ============================================ */

@Composable
fun LineTrendChart(
    title: String,
    series: List<Pair<String, Double>>,
    currency: String,
    walletColor: Color
) {
    val rememberedSeries = remember(series) { series }

    Column {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .shadow(8.dp, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))

                // compute theme dependent color OUTSIDE Canvas (fixes colorScheme error)
                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val labelColorInt = if (isDark) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY

                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (rememberedSeries.isEmpty()) return@Canvas
                        val values = rememberedSeries.map { it.second }
                        val maxVal = (values.maxOrNull() ?: 1.0).toFloat()
                        val minVal = 0f
                        val range = maxOf(maxVal - minVal, 1f)
                        val paddingLeft = 40f // More space for Y labels
                        val paddingRight = 8f
                        val paddingTop = 8f
                        val paddingBottom = 70f // <- increased
                        val availWidth = size.width - paddingLeft - paddingRight
                        val stepX = if (rememberedSeries.size > 1) availWidth / (rememberedSeries.size - 1) else availWidth / 2
                        val points = rememberedSeries.mapIndexed { idx, pair ->
                            val x = paddingLeft + idx * stepX
                            val normalized = ((pair.second - minVal) / range).toFloat()
                            val y = paddingTop + (size.height - paddingTop - paddingBottom) * (1f - normalized)
                            Offset(x, y)
                        }

                        // Y grid lines
                        for (i in 0..4) {
                            val y = paddingTop + (size.height - paddingTop - paddingBottom) * (i / 4f)
                            drawLine(
                                color = Color.LightGray.copy(alpha = 0.12f),
                                start = Offset(paddingLeft, y),
                                end = Offset(size.width - paddingRight, y)
                            )
                        }

                        // Area fill
                        val path = androidx.compose.ui.graphics.Path().apply {
                            if (points.isNotEmpty()) {
                                moveTo(points.first().x, size.height - paddingBottom)
                                points.forEach { lineTo(it.x, it.y) }
                                lineTo(points.last().x, size.height - paddingBottom)
                                close()
                            }
                        }
                        drawPath(path, walletColor.copy(alpha = 0.12f))

                        // Line
                        for (i in 0 until points.size - 1) {
                            drawLine(
                                color = walletColor,
                                start = points[i],
                                end = points[i + 1],
                                strokeWidth = 3f
                            )
                        }

                        // Points
                        points.forEach { p ->
                            drawCircle(color = walletColor, radius = 4f, center = p)
                        }

                        // Smart X labels with rotation and skipping
                        val labelStep = when {
                            rememberedSeries.size <= 8 -> 1
                            rememberedSeries.size <= 16 -> 2
                            rememberedSeries.size <= 32 -> 4
                            else -> 8
                        }
                        rememberedSeries.forEachIndexed { index, (label, _) ->
                            if (index % labelStep == 0 || index == rememberedSeries.size - 1) {
                                val x = paddingLeft + index * stepX
                                drawContext.canvas.nativeCanvas.apply {
                                    save() // rotate around the label point; place text below chart area in the extra padding
                                    rotate(-45f, x, size.height - paddingBottom + 20f)
                                    val paint = android.graphics.Paint().apply {
                                        color = labelColorInt
                                        textSize = 28f
                                        textAlign = android.graphics.Paint.Align.CENTER
                                        isAntiAlias = true
                                    }
                                    drawText(label, x, size.height - paddingBottom + 20f, paint)
                                    restore()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}