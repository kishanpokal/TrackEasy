package com.kishan.trackeasy.analytics

import com.kishan.trackeasy.budget.BudgetActivity
import com.kishan.trackeasy.goals.GoalsActivity
import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.profile.ProfileActivity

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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.components.BannerAd
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.*
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.*
import kotlin.text.format
import kotlin.text.get
import kotlinx.coroutines.tasks.await

/* ============================================
 * HELPER FUNCTIONS
 * ============================================ */

/** Safely parse date from Firestore document field */
fun safeParseDateFromDoc(raw: Any?): Long {
        return try {
                when (raw) {
                        is Timestamp -> raw.toDate().time
                        is Number -> raw.toLong()
                        is String -> {
                                raw.trim().let { s ->
                                        s.toLongOrNull()
                                                ?: try {
                                                        SimpleDateFormat(
                                                                        "dd MMM yyyy",
                                                                        Locale.getDefault()
                                                                )
                                                                .parse(s)
                                                                ?.time
                                                                ?: 0L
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

/** Format currency with proper locale */
fun formatCurrency(amount: Double, currency: String): String {
        return if (amount % 1.0 < 0.001) {
                "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmountNoDecimals(amount)}"
        } else {
                "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(amount)}"
        }
}

/** Get predefined category colors */
fun getCategoryColor(index: Int): Color {
        val colors =
                listOf(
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

/** Calculate month key from timestamp */
fun getMonthKey(timestamp: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        return String.format(
                Locale.getDefault(),
                "%04d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1
        )
}

/** Get month display name */
fun getMonthDisplayName(monthKey: String): String {
        return try {
                val parts = monthKey.split("-")
                val year = parts[0].toInt()
                val month = parts[1].toInt()
                val cal =
                        Calendar.getInstance().apply {
                                set(Calendar.YEAR, year)
                                set(Calendar.MONTH, month - 1)
                        }
                SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
        } catch (e: Exception) {
                monthKey
        }
}

/** Parse period key for sorting */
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
 * Main Analytics Activity Displays comprehensive financial analytics with charts, insights, and
 * calendar view
 */
class AnalyticsActivity : ComponentActivity() {
        private val themeViewModel: ThemeViewModel by viewModels()

        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                // Sync theme from Firestore so it matches MainActivity's theme source
                themeViewModel.loadThemeFromFirestore()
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

/** Main content wrapper - loads user settings */
@Composable
fun AnalyticsContentMain(themeViewModel: ThemeViewModel) {
        var settingsLoaded by remember { mutableStateOf(false) }
        var currency by remember { mutableStateOf("₹") }
        var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
        var userType by remember { mutableStateOf("normal") }
        val context = LocalContext.current

        // Load user settings from Firebase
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
                                userType = snap.getString("userType") ?: "normal"
                        }
                } catch (e: Exception) {
                        Toast.makeText(context, "Failed to load settings", Toast.LENGTH_SHORT)
                                .show()
                } finally {
                        settingsLoaded = true
                }
        }

        // Show content once settings are loaded
        AnalyticsRoot(settingsLoaded, currency, walletColor, userType, themeViewModel) {
                (context as? ComponentActivity)?.finish()
        }
}

/** Root composable - shows loading or main screen */
@Composable
fun AnalyticsRoot(
        settingsLoaded: Boolean,
        currency: String,
        walletColor: Color,
        userType: String,
        themeViewModel: ThemeViewModel,
        onBack: () -> Unit
) {
        if (settingsLoaded) {
                AnalyticsScreen(currency, walletColor, userType, themeViewModel, onBack)
        } else {
                AnalyticsLoadingScreen(walletColor)
        }
}

/** Loading screen with shimmer */
@Composable
fun AnalyticsLoadingScreen(walletColor: Color) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val translateAnim by
                transition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1000f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation =
                                                tween(durationMillis = 1200, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                ),
                        label = "shimmer_translate"
                )

        val shimmerBrush =
                Brush.linearGradient(
                        colors =
                                listOf(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                ),
                        start = Offset(10f, 10f),
                        end = Offset(translateAnim, translateAnim)
                )

        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
                Spacer(Modifier.height(80.dp)) // Top bar space
                // Hero card placeholder
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(shimmerBrush)
                )
                // Tab placeholder
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(shimmerBrush)
                )
                // Chart placeholder
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(260.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(shimmerBrush)
                )
        }
}

/* ============================================
 * ANALYTICS CALCULATION ENGINE
 * ============================================ */

/** Calculate comprehensive analytics from transactions */

/* ============================================
 * MAIN ANALYTICS SCREEN
 * ============================================ */

/**
 * Main analytics screen with scaffold Loads data from Firebase and displays all analytics
 * components
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
        currency: String,
        walletColor: Color,
        userType: String,
        themeViewModel: ThemeViewModel,
        onBack: () -> Unit,
        viewModel: com.kishan.trackeasy.viewmodel.AnalyticsViewModel = viewModel()
) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val uiState by viewModel.uiState.collectAsState()
        val timeRange by viewModel.timeRange.collectAsState()

        var showResetDialog by remember { mutableStateOf(false) }
        var selectedLabel by remember { mutableStateOf<String?>(null) }
        var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
        var selectedBarCategory by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(currency, walletColor) { viewModel.loadData(currency, walletColor) }

        LaunchedEffect(uiState.trendSeries, uiState.monthlyTotals) {
                if (selectedLabel == null &&
                                uiState.trendSeries.isNotEmpty() &&
                                uiState.monthlyTotals.isNotEmpty()
                ) {
                        selectedLabel =
                                uiState.trendSeries.lastOrNull()?.first
                                        ?: uiState.monthlyTotals.lastOrNull()?.first
                }
        }

        val isLoading = uiState.isLoading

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
                                                onClick = { showResetDialog = true },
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
                                                        Icons.Default.Delete,
                                                        contentDescription = "Reset",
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
                                selectedItem = "Analytics",
                                onItemSelected = { route ->
                                        if (route != "Analytics") {
                                                when (route) {
                                                        "Home" ->
                                                                context.startActivity(
                                                                        Intent(
                                                                                context,
                                                                                MainActivity::class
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
                                                        "Goals" ->
                                                                context.startActivity(
                                                                        Intent(
                                                                                context,
                                                                                GoalsActivity::class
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
                                        }
                                },
                                walletColor = walletColor,
                                onAddClick = {}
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
                                LoadingState(walletColor)
                        } else if (uiState.transactions.isEmpty()) {
                                EmptyAnalyticsState(walletColor)
                        } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                        // Main content with scroll
                                        LazyColumn(
                                                modifier = Modifier.weight(1f),
                                                contentPadding =
                                                        PaddingValues(horizontal = 16.dp, vertical = 16.dp),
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
                                                                onRangeSelected = {
                                                                        viewModel.onTimeRangeSelected(it)
                                                                }
                                                        )
                                                }

                                                // AdMob Banner — only for non-pro users (Below Time Range Selector)
                                                if (userType.lowercase() != "pro") {
                                                        item {
                                                                Box(
                                                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                                                        contentAlignment = Alignment.Center
                                                                ) {
                                                                        BannerAd()
                                                                }
                                                        }
                                                }

                                                // Income vs Expense Rings
                                                item {
                                                        IncomeVsExpenseRings(
                                                                income = uiState.periodIncome,
                                                                expense = uiState.periodExpense,
                                                                currency = currency
                                                        )
                                                }

                                                // Line Trend Chart (added from previous code)
                                                item {
                                                        SectionHeader(
                                                                title = "Spending Trend",
                                                                icon = Icons.Default.ShowChart
                                                        )
                                                        LineTrendChart(
                                                                title =
                                                                        when (timeRange) {
                                                                                TimeRange.WEEKLY ->
                                                                                        "Weekly Spending Trend"
                                                                                TimeRange.MONTHLY ->
                                                                                        "Monthly Spending Trend"
                                                                                TimeRange.YEARLY ->
                                                                                        "Yearly Spending Trend"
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

                                                // Day of Week Radar Section
                                                item {
                                                        SectionHeader(
                                                                title = "Day-of-Week Radar",
                                                                icon = Icons.Default.Timeline
                                                        )
                                                }
                                                item {
                                                        DayOfWeekRadarChart(
                                                                transactions =
                                                                        uiState.transactions.filter {
                                                                                it.createdAt in
                                                                                        uiState.currentPeriodDates
                                                                                                .first..uiState.currentPeriodDates
                                                                                                        .second
                                                                        },
                                                                walletColor = walletColor
                                                        )
                                                }

                                                // Selected Month Details
                                                selectedLabel?.let { label ->
                                                        item {
                                                                SelectedMonthDetailsCard(
                                                                        monthKey = label,
                                                                        transactions =
                                                                                uiState.transactions
                                                                                        .filter { txn ->
                                                                                                val keyFunc:
                                                                                                        (
                                                                                                                Long) -> String =
                                                                                                        when (timeRange
                                                                                                        ) {
                                                                                                                TimeRange
                                                                                                                        .MONTHLY ->
                                                                                                                        {
                                                                                                                                ts
                                                                                                                                ->
                                                                                                                                getMonthKey(
                                                                                                                                        ts
                                                                                                                                )
                                                                                                                        }
                                                                                                                TimeRange
                                                                                                                        .YEARLY ->
                                                                                                                        {
                                                                                                                                ts
                                                                                                                                ->
                                                                                                                                val cal =
                                                                                                                                        Calendar.getInstance()
                                                                                                                                                .apply {
                                                                                                                                                        timeInMillis =
                                                                                                                                                                ts
                                                                                                                                                }
                                                                                                                                SimpleDateFormat(
                                                                                                                                                "yyyy",
                                                                                                                                                Locale.getDefault()
                                                                                                                                        )
                                                                                                                                        .format(
                                                                                                                                                cal.time
                                                                                                                                        )
                                                                                                                        }
                                                                                                                TimeRange
                                                                                                                        .WEEKLY ->
                                                                                                                        {
                                                                                                                                ts
                                                                                                                                ->
                                                                                                                                getWeekNumberLabel(
                                                                                                                                        ts
                                                                                                                                )
                                                                                                                        }
                                                                                                        }
                                                                                                keyFunc(
                                                                                                        txn.createdAt
                                                                                                ) == label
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
                                                item {
                                                        HorizontalLeaderboardBarChart(
                                                                categoryBreakdown =
                                                                        uiState.categoryBreakdown,
                                                                totalExpense = uiState.totalExpense,
                                                                currency = currency
                                                        )
                                                }
                                                item { Spacer(modifier = Modifier.height(16.dp)) }
                                        }
                                }
                        }
                }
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

/** Animated stat badge component */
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
                        animationSpec =
                                spring(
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
                                modifier =
                                        Modifier.size(40.dp)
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

/** Progress indicator with animation */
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
                        animationSpec = tween(durationMillis = 1000, easing = EaseOutCubic)
                )
        }
        Box(
                modifier =
                        modifier.fillMaxWidth()
                                .height(height)
                                .clip(RoundedCornerShape(height / 2))
                                .background(backgroundColor)
        ) {
                Box(
                        modifier =
                                Modifier.fillMaxWidth(animatedProgress.value)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(height / 2))
                                        .background(
                                                brush =
                                                        Brush.horizontalGradient(
                                                                colors =
                                                                        listOf(
                                                                                color,
                                                                                color.copy(
                                                                                        alpha = 0.8f
                                                                                )
                                                                        )
                                                        )
                                        )
                )
        }
}

/** Trend indicator component */
@Composable
fun TrendIndicator(percentage: Double, isPositive: Boolean, modifier: Modifier = Modifier) {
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
                                text =
                                        "${if (isPositive) "+" else ""}${String.format("%.1f", percentage)}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = color
                        )
                }
        }
}

/** Info card component for tips and suggestions */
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
                                modifier =
                                        Modifier.size(40.dp)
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
fun EnhancedEmptyAnalyticsState(walletColor: Color, onCreateTransaction: () -> Unit) {
        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
        val scale by
                infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.1f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation = tween(1000, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                ),
                        label = "pulse_scale"
                )

        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                        // Animated icon
                        Box(
                                modifier =
                                        Modifier.size(140.dp)
                                                .clip(CircleShape)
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
                                                                )
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = Icons.Default.Analytics,
                                        contentDescription = null,
                                        modifier = Modifier.size((70 * scale).dp),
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
                                        text =
                                                "Start tracking your finances to see powerful insights and analytics",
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
                                modifier = Modifier.fillMaxWidth(0.8f).height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = walletColor)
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
fun SectionHeader(title: String, icon: ImageVector, modifier: Modifier = Modifier) {
        Row(
                modifier = modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
                Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                )
                Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                )
        }
}

@Composable
fun InsightsSection(insights: List<com.kishan.trackeasy.viewmodel.Insight>, walletColor: Color) {
        var isVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { isVisible = true }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = "Smart Insights", icon = Icons.Default.Lightbulb)
                insights.forEachIndexed { index, insight ->
                        androidx.compose.animation.AnimatedVisibility(
                                visible = isVisible,
                                enter =
                                        androidx.compose.animation.slideInVertically(
                                                initialOffsetY = { it },
                                                animationSpec =
                                                        tween(
                                                                durationMillis = 500,
                                                                delayMillis = index * 100,
                                                                easing = FastOutSlowInEasing
                                                        )
                                        ) +
                                                androidx.compose.animation.fadeIn(
                                                        tween(500, delayMillis = index * 100)
                                                )
                        ) {
                                InfoCard(
                                        title =
                                                if (insight.isPositive) "Positive Trend"
                                                else "Spending Alert",
                                        message = insight.text,
                                        icon =
                                                if (insight.isPositive) Icons.Default.CheckCircle
                                                else Icons.Default.Warning,
                                        color =
                                                if (insight.isPositive) Color(0xFF4CAF50)
                                                else Color(0xFFFF5252)
                                )
                        }
                }
        }
}

@Composable
fun LoadingState(walletColor: Color) {
        AnalyticsLoadingScreen(walletColor)
}

@Composable
fun EmptyAnalyticsState(walletColor: Color) {
        EnhancedEmptyAnalyticsState(walletColor, onCreateTransaction = {})
}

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
        // Number animations
        val animBalance by
                animateFloatAsState(
                        targetValue = balance.toFloat(),
                        animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                        label = "animBalance"
                )

        // Health score ring animation
        val healthScoreAnim = remember { Animatable(0f) }
        LaunchedEffect(healthScore) {
                healthScoreAnim.animateTo(
                        targetValue = (healthScore / 100).coerceIn(0.0, 1.0).toFloat(),
                        animationSpec =
                                spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessLow
                                )
                )
        }

        Card(
                modifier = Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp)
        ) {
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .background(
                                                Brush.linearGradient(
                                                        colors =
                                                                listOf(
                                                                        MaterialTheme.colorScheme
                                                                                .surface,
                                                                        MaterialTheme.colorScheme
                                                                                .surfaceVariant
                                                                                .copy(alpha = 0.4f)
                                                                )
                                                )
                                        )
                ) {
                        Column(modifier = Modifier.padding(24.dp)) {
                                // Top section: Balance and Health Score Ring
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                        "Total Balance",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                                Text(
                                                        formatCurrency(
                                                                animBalance.toDouble(),
                                                                currency
                                                        ),
                                                        style =
                                                                MaterialTheme.typography
                                                                        .headlineLarge,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(top = 4.dp)
                                                )
                                        }

                                        // Health Score Animated Ring
                                        Box(
                                                modifier = Modifier.size(72.dp),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                val scoreColor = getStatusColor(healthScore)
                                                val trackColor =
                                                        MaterialTheme.colorScheme.outlineVariant
                                                                .copy(alpha = 0.3f)

                                                Canvas(modifier = Modifier.fillMaxSize()) {
                                                        val strokeWidth = 8.dp.toPx()
                                                        val topLeft =
                                                                Offset(
                                                                        strokeWidth / 2,
                                                                        strokeWidth / 2
                                                                )
                                                        val size =
                                                                Size(
                                                                        size.width - strokeWidth,
                                                                        size.height - strokeWidth
                                                                )

                                                        // Background track
                                                        drawArc(
                                                                color = trackColor,
                                                                startAngle = 0f,
                                                                sweepAngle = 360f,
                                                                useCenter = false,
                                                                topLeft = topLeft,
                                                                size = size,
                                                                style =
                                                                        androidx.compose.ui.graphics
                                                                                .drawscope.Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )

                                                        // Animated score arc
                                                        drawArc(
                                                                color = scoreColor,
                                                                startAngle = -90f,
                                                                sweepAngle =
                                                                        360f *
                                                                                healthScoreAnim
                                                                                        .value,
                                                                useCenter = false,
                                                                topLeft = topLeft,
                                                                size = size,
                                                                style =
                                                                        androidx.compose.ui.graphics
                                                                                .drawscope.Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )
                                                }

                                                Column(
                                                        horizontalAlignment =
                                                                Alignment.CenterHorizontally
                                                ) {
                                                        Text(
                                                                "${healthScore.toInt()}",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .titleMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = scoreColor
                                                        )
                                                        Text(
                                                                "Score",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .labelSmall,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant,
                                                                fontSize = 9.sp
                                                        )
                                                }
                                        }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                // Income/Expense Pills
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                        FinancialStatItem(
                                                label = "Income",
                                                value = formatCurrency(totalIncome, currency),
                                                icon = Icons.Default.TrendingUp,
                                                color = Color(0xFF4CAF50),
                                                modifier = Modifier.weight(1f)
                                        )
                                        FinancialStatItem(
                                                label = "Expense",
                                                value = formatCurrency(totalExpense, currency),
                                                icon = Icons.Default.TrendingDown,
                                                color = Color(0xFFFF5252),
                                                modifier = Modifier.weight(1f)
                                        )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Savings Rate Badge
                                Row(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(walletColor.copy(alpha = 0.1f))
                                                        .padding(
                                                                horizontal = 16.dp,
                                                                vertical = 10.dp
                                                        ),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                        imageVector = Icons.Default.Savings,
                                                        contentDescription = null,
                                                        tint = walletColor,
                                                        modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                        "Savings Rate",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = walletColor,
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                        }
                                        Text(
                                                "${savingsRate.toInt()}%",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = walletColor
                                        )
                                }
                        }
                }
        }
}

@Composable
fun FinancialStatItem(
        label: String,
        value: String,
        icon: ImageVector,
        color: Color,
        modifier: Modifier
) {
        Surface(
                modifier = modifier,
                shape = RoundedCornerShape(16.dp),
                color = color.copy(alpha = 0.08f)
        ) {
                Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                        Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(16.dp)
                        )
                        Column {
                                Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = color
                                )
                        }
                }
        }
}

@Composable
fun SelectedMonthDetailsCard(
        monthKey: String,
        transactions: List<com.kishan.trackeasy.viewmodel.AnalyticsTransaction>,
        currency: String,
        walletColor: Color
) {
        Card(
                modifier = Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
                Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                                "Details for ${getMonthDisplayName(monthKey)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        val totalInc =
                                transactions.filter { it.type == "income" }.sumOf { it.amount }
                        val totalExp =
                                transactions.filter { it.type == "expense" }.sumOf { it.amount }
                        val netInfo = totalInc - totalExp

                        // Animated horizontal bar comparison
                        val total = (totalInc + totalExp).coerceAtLeast(1.0)
                        val incRatio = (totalInc / total).toFloat()

                        val animIncRatio by
                                animateFloatAsState(
                                        targetValue = incRatio,
                                        animationSpec = tween(1000, easing = FastOutSlowInEasing),
                                        label = "animIncRatio"
                                )

                        Row(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(6.dp)),
                                horizontalArrangement = Arrangement.Start
                        ) {
                                Box(
                                        modifier =
                                                Modifier.fillMaxWidth(animIncRatio)
                                                        .fillMaxHeight()
                                                        .background(Color(0xFF4CAF50))
                                )
                                Box(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .fillMaxHeight()
                                                        .background(Color(0xFFFF5252))
                                )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                                Column {
                                        Text(
                                                "Income",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                                formatCurrency(totalInc, currency),
                                                color = Color(0xFF4CAF50),
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleMedium
                                        )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        val color =
                                                if (netInfo >= 0) Color(0xFF4CAF50)
                                                else Color(0xFFFF5252)
                                        Box(
                                                modifier =
                                                        Modifier.background(
                                                                        color.copy(alpha = 0.1f),
                                                                        RoundedCornerShape(12.dp)
                                                                )
                                                                .padding(
                                                                        horizontal = 12.dp,
                                                                        vertical = 6.dp
                                                                )
                                        ) {
                                                Text(
                                                        text =
                                                                (if (netInfo >= 0) "+" else "") +
                                                                        formatCurrency(
                                                                                netInfo,
                                                                                currency
                                                                        ),
                                                        color = color,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.labelMedium
                                                )
                                        }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                                "Expense",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                                formatCurrency(totalExp, currency),
                                                color = Color(0xFFFF5252),
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleMedium
                                        )
                                }
                        }
                }
        }
}

@Composable
fun FeatureHighlight(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        title: String,
        description: String
) {
        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                Box(
                        modifier =
                                Modifier.size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                                MaterialTheme.colorScheme.primaryContainer.copy(
                                                        alpha = 0.5f
                                                )
                                        ),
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

/** Remember calculated values to avoid recomposition */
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

/** Get appropriate color based on value (positive/negative) */
@Composable
fun getValueColor(value: Double): Color {
        return when {
                value > 0 -> Color(0xFF4CAF50)
                value < 0 -> Color(0xFFFF5252)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
}

/** Get status color based on percentage */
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

/** Simple line chart for trends (alternative to bar chart) */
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
                val points =
                        data.mapIndexed { index, (_, value) ->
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

/** Format analytics data for export/sharing */
fun formatAnalyticsReport(state: AnalyticsUiState, currency: String): String {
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
                        val percentage =
                                if (state.totalExpense > 0)
                                        (category.amount / state.totalExpense * 100).toInt()
                                else 0
                        appendLine(
                                "${category.category}: ${formatCurrency(category.amount, currency)} ($percentage%)"
                        )
                }
                appendLine()
                appendLine("INSIGHTS")
                state.insights.forEach { insight -> appendLine("• ${insight.text}") }
                appendLine()
                appendLine("═══════════════════════════════")
                appendLine(
                        "Generated on ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())}"
                )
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
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(260.dp)
                                        .shadow(8.dp, RoundedCornerShape(16.dp)),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                )
                ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                        Text(
                                                text = title,
                                                fontWeight = FontWeight.Bold,
                                                color =
                                                        MaterialTheme.colorScheme
                                                                .onSurface // Fixes title text
                                        )
                                }
                                Spacer(Modifier.height(8.dp))

                                // CLEANER THEME FIX: Directly convert Compose Material colors to
                                // native Canvas
                                // colors
                                val labelColorInt =
                                        MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
                                val gridColorInt =
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)

                                Box(modifier = Modifier.fillMaxSize()) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                                if (rememberedSeries.isEmpty()) return@Canvas
                                                val values = rememberedSeries.map { it.second }
                                                val maxVal = (values.maxOrNull() ?: 1.0).toFloat()
                                                val minVal = 0f
                                                val range = maxOf(maxVal - minVal, 1f)
                                                val paddingLeft = 40f
                                                val paddingRight = 8f
                                                val paddingTop = 8f
                                                val paddingBottom = 70f
                                                val availWidth =
                                                        size.width - paddingLeft - paddingRight
                                                val stepX =
                                                        if (rememberedSeries.size > 1)
                                                                availWidth /
                                                                        (rememberedSeries.size - 1)
                                                        else availWidth / 2

                                                val points =
                                                        rememberedSeries.mapIndexed { idx, pair ->
                                                                val x = paddingLeft + idx * stepX
                                                                val normalized =
                                                                        ((pair.second - minVal) /
                                                                                        range)
                                                                                .toFloat()
                                                                val y =
                                                                        paddingTop +
                                                                                (size.height -
                                                                                        paddingTop -
                                                                                        paddingBottom) *
                                                                                        (1f -
                                                                                                normalized)
                                                                Offset(x, y)
                                                        }

                                                // Y grid lines
                                                for (i in 0..4) {
                                                        val y =
                                                                paddingTop +
                                                                        (size.height -
                                                                                paddingTop -
                                                                                paddingBottom) *
                                                                                (i / 4f)
                                                        drawLine(
                                                                color = gridColorInt,
                                                                start = Offset(paddingLeft, y),
                                                                end =
                                                                        Offset(
                                                                                size.width -
                                                                                        paddingRight,
                                                                                y
                                                                        )
                                                        )
                                                }

                                                // Area fill
                                                val path =
                                                        androidx.compose.ui.graphics.Path().apply {
                                                                if (points.isNotEmpty()) {
                                                                        moveTo(
                                                                                points.first().x,
                                                                                size.height -
                                                                                        paddingBottom
                                                                        )
                                                                        points.forEach {
                                                                                lineTo(it.x, it.y)
                                                                        }
                                                                        lineTo(
                                                                                points.last().x,
                                                                                size.height -
                                                                                        paddingBottom
                                                                        )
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
                                                        drawCircle(
                                                                color = walletColor,
                                                                radius = 4f,
                                                                center = p
                                                        )
                                                }

                                                // Smart X labels
                                                val labelStep =
                                                        when {
                                                                rememberedSeries.size <= 8 -> 1
                                                                rememberedSeries.size <= 16 -> 2
                                                                rememberedSeries.size <= 32 -> 4
                                                                else -> 8
                                                        }

                                                rememberedSeries.forEachIndexed { index, (label, _)
                                                        ->
                                                        if (index % labelStep == 0 ||
                                                                        index ==
                                                                                rememberedSeries
                                                                                        .size - 1
                                                        ) {
                                                                val x = paddingLeft + index * stepX
                                                                drawContext.canvas.nativeCanvas
                                                                        .apply {
                                                                                save()
                                                                                rotate(
                                                                                        -45f,
                                                                                        x,
                                                                                        size.height -
                                                                                                paddingBottom +
                                                                                                20f
                                                                                )
                                                                                val paint =
                                                                                        android.graphics
                                                                                                .Paint()
                                                                                                .apply {
                                                                                                        color =
                                                                                                                labelColorInt // Applied here natively
                                                                                                        textSize =
                                                                                                                28f
                                                                                                        textAlign =
                                                                                                                android.graphics
                                                                                                                        .Paint
                                                                                                                        .Align
                                                                                                                        .CENTER
                                                                                                        isAntiAlias =
                                                                                                                true
                                                                                                }
                                                                                drawText(
                                                                                        label,
                                                                                        x,
                                                                                        size.height -
                                                                                                paddingBottom +
                                                                                                20f,
                                                                                        paint
                                                                                )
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

@Composable
fun TimeRangeSelector(
        selectedRange: com.kishan.trackeasy.viewmodel.TimeRange,
        onRangeSelected: (com.kishan.trackeasy.viewmodel.TimeRange) -> Unit
) {
        Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ) {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                ) {
                        com.kishan.trackeasy.viewmodel.TimeRange.values().forEach { range ->
                                val isSelected = selectedRange == range

                                // Color animation
                                val bgColor by
                                        animateColorAsState(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else Color.Transparent,
                                                animationSpec = tween(300),
                                                label = "bgColor"
                                        )
                                val textColor by
                                        animateColorAsState(
                                                if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                animationSpec = tween(300),
                                                label = "textColor"
                                        )

                                Box(
                                        modifier =
                                                Modifier.weight(1f)
                                                        .clip(RoundedCornerShape(20.dp))
                                                        .background(bgColor)
                                                        .padding(vertical = 10.dp)
                                                        .pointerInput(range) {
                                                                detectTapGestures(
                                                                        onTap = {
                                                                                onRangeSelected(
                                                                                        range
                                                                                )
                                                                        }
                                                                )
                                                        },
                                        contentAlignment = Alignment.Center
                                ) {
                                        Text(
                                                text = range.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight =
                                                        if (isSelected) FontWeight.Bold
                                                        else FontWeight.Medium,
                                                color = textColor
                                        )
                                }
                        }
                }
        }
}
