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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.graphics.toColorInt
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.absoluteValue
import kotlin.math.ceil
import kotlin.math.max

/* ---------------- ENUMS ---------------- */
enum class TimeRange {
    WEEKLY, MONTHLY, YEARLY
}

/* ---------------- DATA CLASSES ---------------- */
data class AnalyticsTransaction(
    val id: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    val createdAt: Long = 0L,
    val type: String = ""
)

data class CategoryBreakdown(
    val category: String,
    val amount: Double,
    val color: Color
)

data class Insight(
    val text: String,
    val isPositive: Boolean = false
)

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val balance: Double = 0.0,
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val monthlyIncome: Double = 0.0,
    val monthlyExpense: Double = 0.0,
    val momChange: Double = 0.0,
    val transactions: List<AnalyticsTransaction> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdown> = emptyList(),
    val topCategory: CategoryBreakdown = CategoryBreakdown("", 0.0, Color.Gray),
    val savingsRate: Double = 0.0,
    val streakDays: Int = 0,
    val insights: List<Insight> = emptyList(),
    val monthlyTotals: List<Pair<String, Double>> = emptyList(),
    val monthlyIncomes: List<Pair<String, Double>> = emptyList(),
    val trendSeries: List<Pair<String, Double>> = emptyList()
)

/* ---------------- ACTIVITY ---------------- */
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

@Composable
fun AnalyticsContentMain(themeViewModel: ThemeViewModel) {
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
                walletColor = if (!colorHex.isNullOrEmpty()) {
                    try { Color(colorHex.toColorInt()) } catch (_: Exception) { Color(0xFF4CAF50) }
                } else Color(0xFF4CAF50)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to load settings", Toast.LENGTH_SHORT).show()
        } finally {
            settingsLoaded = true
        }
    }

    AnalyticsRoot(settingsLoaded, currency, walletColor, themeViewModel) {
        (context as? ComponentActivity)?.finish()
    }
}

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

@Composable
fun AnalyticsLoadingScreen(walletColor: Color) {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = walletColor, strokeWidth = 3.dp)
    }
}

/* ---------------- MAIN SCREEN ---------------- */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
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

    var isLoading by remember { mutableStateOf(true) }
    var uiState by remember { mutableStateOf(AnalyticsUiState()) }
    var showResetDialog by remember { mutableStateOf(false) }
    var startingBalance by remember { mutableStateOf(0.0) }
    var selectedLabel by remember { mutableStateOf<String?>(null) }
    var timeRange by remember { mutableStateOf(TimeRange.MONTHLY) }

    LaunchedEffect(uid) {
        isLoading = true
        try {
            val userSnap = db.collection("users").document(uid).get().await()
            startingBalance = when (val raw = userSnap.get("startingBalance")) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull() ?: 0.0
                else -> 0.0
            }

            val expensesSnap = db.collection("users").document(uid)
                .collection("expenses")
                .whereEqualTo("ownerId", uid)
                .get().await()

            val incomesSnap = db.collection("users").document(uid)
                .collection("incomes")
                .whereEqualTo("ownerId", uid)
                .get().await()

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

            val allTransactions = (expenses + incomes)
                .filter { it.amount > 0 && it.createdAt > 0L }
                .sortedBy { it.createdAt }

            uiState = calculateAnalytics(allTransactions, currency, startingBalance, timeRange)
            selectedLabel = uiState.trendSeries.lastOrNull()?.first ?: uiState.monthlyTotals.lastOrNull()?.first
        } catch (e: Exception) {
            Log.e("Analytics", "Failed to load analytics", e)
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(timeRange) {
        if (uiState.transactions.isNotEmpty()) {
            uiState = calculateAnalytics(uiState.transactions, currency, startingBalance, timeRange)
            selectedLabel = uiState.trendSeries.lastOrNull()?.first ?: uiState.monthlyTotals.lastOrNull()?.first
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Financial Analytics", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { showResetDialog = true }) {
                        Icon(Icons.Default.Delete, "Reset", tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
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
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            if (isLoading) {
                LoadingState(walletColor)
            } else {
                AnimatedContent(targetState = uiState, transitionSpec = { fadeIn() with fadeOut() }) { state ->
                    AnalyticsContentWithControls(
                        state = state,
                        currency = currency,
                        walletColor = walletColor,
                        timeRange = timeRange,
                        onTimeRangeChange = { timeRange = it },
                        selectedLabel = selectedLabel,
                        onSelectLabel = { selectedLabel = it }
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Analytics Data", fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently delete all your transaction data.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val expenses = db.collection("users").document(uid).collection("expenses")
                                .whereEqualTo("ownerId", uid).get().await()
                            expenses.documents.forEach { it.reference.delete() }

                            val incomes = db.collection("users").document(uid).collection("incomes")
                                .whereEqualTo("ownerId", uid).get().await()
                            incomes.documents.forEach { it.reference.delete() }

                            uiState = AnalyticsUiState()
                            Toast.makeText(context, "Data reset", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Reset failed", Toast.LENGTH_SHORT).show()
                        } finally {
                            showResetDialog = false
                        }
                    }
                }) {
                    Text("Delete All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun LoadingState(walletColor: Color) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            CircularProgressIndicator(color = walletColor, modifier = Modifier.size(56.dp), strokeWidth = 4.dp)
            Spacer(modifier = Modifier.height(20.dp))
            Text("Analyzing your finances...", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun AnalyticsContentWithControls(
    state: AnalyticsUiState,
    currency: String,
    walletColor: Color,
    timeRange: TimeRange,
    onTimeRangeChange: (TimeRange) -> Unit,
    selectedLabel: String?,
    onSelectLabel: (String?) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item { HeroBalanceCard(state, currency, walletColor) }

        item { KeyMetricsGrid(state, currency, walletColor) }

        item {
            TimeRangeSelector(timeRange = timeRange, onSelect = onTimeRangeChange, walletColor = walletColor)
        }

        item { SectionHeader("Spending Trend", Icons.Default.ShowChart) }

        item {
            LineTrendChart(
                title = when (timeRange) {
                    TimeRange.WEEKLY -> "Weekly Spending Trend"
                    TimeRange.MONTHLY -> "Monthly Spending Trend"
                    TimeRange.YEARLY -> "Yearly Spending Trend"
                },
                series = state.trendSeries,
                currency = currency,
                walletColor = walletColor
            )
        }

        item { SectionHeader("Period Performance", Icons.Default.TrendingUp) }

        item {
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            EnhancedPeriodBarChart(
                data = if (state.monthlyTotals.isNotEmpty()) state.monthlyTotals else state.trendSeries,
                currency = currency,
                walletColor = walletColor,
                isDarkMode = isDark,
                selectedLabel = selectedLabel,
                onSelect = onSelectLabel
            )
        }

        item { ComparisonCard(state, currency, walletColor) }

        item { SectionHeader("Category Analysis", Icons.Default.PieChart) }

        item {
            DynamicCategoryBreakdown(
                analyticsState = state,
                selectedLabel = selectedLabel,
                timeRange = timeRange,
                currency = currency,
                walletColor = walletColor
            )
        }

        item { SectionHeader("Insights & Predictions", Icons.Default.Lightbulb) }

        item { InsightsGrid(state, currency, walletColor) }

        item { DynamicInsights(state = state, selectedLabel = selectedLabel, timeRange = timeRange, currency = currency, walletColor = walletColor) }

        item { DetailedSpendingList(state, currency, walletColor) }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

/* ---------------- UI COMPONENTS ---------------- */

@Composable
fun TimeRangeSelector(timeRange: TimeRange, onSelect: (TimeRange) -> Unit, walletColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        val options = listOf(TimeRange.WEEKLY to "Weekly", TimeRange.MONTHLY to "Monthly", TimeRange.YEARLY to "Yearly")
        options.forEach { (range, label) ->
            val selected = range == timeRange
            Button(
                onClick = { onSelect(range) },
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .height(36.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) walletColor else MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(label, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun LineTrendChart(
    title: String,
    series: List<Pair<String, Double>>,
    currency: String,
    walletColor: Color
) {
    Column {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                // increased height so X labels have room
                .height(260.dp)
                .shadow(8.dp, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // Removed the top-right money label as requested
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))

                // compute theme dependent color OUTSIDE Canvas (fixes colorScheme error)
                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val labelColorInt = if (isDark) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY

                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (series.isEmpty()) return@Canvas

                        val values = series.map { it.second }
                        val maxVal = (values.maxOrNull() ?: 1.0).toFloat()
                        val minVal = 0f
                        val range = maxOf(maxVal - minVal, 1f)

                        val paddingLeft = 40f  // More space for Y labels
                        val paddingRight = 8f
                        // increased bottom padding so rotated labels are fully visible
                        val paddingTop = 8f
                        val paddingBottom = 70f  // <- increased

                        val availWidth = size.width - paddingLeft - paddingRight
                        val stepX = if (series.size > 1) availWidth / (series.size - 1) else availWidth / 2

                        val points = series.mapIndexed { idx, pair ->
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
                            series.size <= 8 -> 1
                            series.size <= 16 -> 2
                            series.size <= 32 -> 4
                            else -> 8
                        }

                        series.forEachIndexed { index, (label, _) ->
                            if (index % labelStep == 0 || index == series.size - 1) {
                                val x = paddingLeft + index * stepX
                                drawContext.canvas.nativeCanvas.apply {
                                    save()
                                    // rotate around the label point; place text below chart area in the extra padding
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


@Composable
fun EnhancedPeriodBarChart(
    data: List<Pair<String, Double>>,
    currency: String,
    walletColor: Color,
    isDarkMode: Boolean,
    selectedLabel: String?,
    onSelect: (String?) -> Unit
) {
    var selectedIndex by remember { mutableStateOf(-1) }

    LaunchedEffect(selectedLabel, data) {
        selectedIndex = data.indexOfFirst { it.first == selectedLabel }
    }

    // compute label color OUTSIDE Canvas (safe)
    val labelColorInt = if (isDarkMode) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY

    Column {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                // increased height so X labels are fully visible
                .height(300.dp)
                .shadow(8.dp, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                if (data.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No data available", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(data) {
                                detectTapGestures { offset ->
                                    // we can detect taps using the canvas size available at touch time
                                    val barWidth = size.width / (data.size * 1.5f)
                                    val spacing = barWidth / 2f
                                    data.forEachIndexed { index, (month, _) ->
                                        val x = index * (barWidth + spacing) + spacing / 2
                                        val barRectStartX = x
                                        val barRectEndX = x + barWidth
                                        if (offset.x in barRectStartX..barRectEndX) {
                                            onSelect(month)
                                        }
                                    }
                                }
                            }
                    ) {
                        // Extra bottom padding so rotated labels fit inside the canvas
                        val extraBottomPadding = 60f

                        val maxVal = (data.maxOfOrNull { it.second } ?: 1.0).toFloat().coerceAtLeast(1f)
                        val niceMax = when {
                            maxVal <= 5000f -> ceil(maxVal / 1000f) * 1000f
                            maxVal <= 50000f -> ceil(maxVal / 10000f) * 10000f
                            else -> ceil(maxVal / 50000f) * 50000f
                        }

                        val fullWidth = size.width
                        val fullHeight = size.height
                        val chartHeight = (fullHeight - extraBottomPadding).coerceAtLeast(1f)

                        val barWidth = fullWidth / (data.size * 1.5f)
                        val spacing = barWidth / 2f

                        // Y grid (draw only across chartHeight)
                        for (i in 0..4) {
                            val y = (chartHeight) * (1 - i / 4f)
                            drawLine(
                                color = Color.Gray.copy(alpha = if (isDarkMode) 0.18f else 0.12f),
                                start = Offset(0f, y),
                                end = Offset(fullWidth, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // Bars (confined to chartHeight)
                        data.forEachIndexed { index, (_, value) ->
                            val normalized = if (niceMax == 0f) 0f else (value / niceMax).toFloat().coerceAtMost(1f)
                            val barHeight = (normalized * chartHeight)
                            val x = index * (barWidth + spacing) + spacing / 2

                            val isSelected = index == selectedIndex
                            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                            val brush = if (isSelected) {
                                Brush.verticalGradient(listOf(walletColor, walletColor.copy(alpha = 0.7f)))
                            } else {
                                Brush.verticalGradient(listOf(walletColor.copy(alpha = 0.8f), walletColor.copy(alpha = 0.4f)))
                            }

                            drawRoundRect(
                                brush = brush,
                                topLeft = Offset(x, chartHeight - barHeight),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )

                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.03f),
                                topLeft = Offset(x, chartHeight - barHeight),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner,
                                style = Stroke(width = 0.5.dp.toPx())
                            )

                            // NOTE: removed the on-top money label (as requested)
                        }

                        // Smart rotated X labels — drawn inside the extra bottom padding area
                        val labelStep = when {
                            data.size <= 8 -> 1
                            data.size <= 16 -> 2
                            data.size <= 32 -> 4
                            else -> 6
                        }

                        val labelY = chartHeight + (extraBottomPadding * 0.55f) // center-ish in bottom padding
                        data.forEachIndexed { index, (label, _) ->
                            if (index % labelStep == 0 || index == data.size - 1) {
                                val x = index * (barWidth + spacing) + spacing / 2 + barWidth / 2
                                drawContext.canvas.nativeCanvas.apply {
                                    save()
                                    rotate(-45f, x, labelY)
                                    val paint = android.graphics.Paint().apply {
                                        color = labelColorInt
                                        textSize = 28f
                                        textAlign = android.graphics.Paint.Align.CENTER
                                        isAntiAlias = true
                                    }
                                    drawText(label, x, labelY, paint)
                                    restore()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected label card (unchanged)
        if (selectedLabel != null) {
            val selectedAmount = data.find { it.first == selectedLabel }?.second ?: 0.0
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = walletColor.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "$selectedLabel Selected",
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        formatCurrency(selectedAmount, currency),
                        fontWeight = FontWeight.Bold,
                        color = walletColor,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}


@Composable
fun ComparisonCard(state: AnalyticsUiState, currency: String, walletColor: Color) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                "Income vs Expenses",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(16.dp))

            ComparisonChart(
                incomes = state.monthlyIncomes,
                expenses = state.monthlyTotals,
                currency = currency,
                walletColor = walletColor
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendItem("Income", Color(0xFF66BB6A))
                LegendItem("Expense", Color(0xFFEF5350))
            }
        }
    }
}

@Composable
fun ComparisonChart(
    incomes: List<Pair<String, Double>>,
    expenses: List<Pair<String, Double>>,
    currency: String,
    walletColor: Color
) {
    // stable union of labels (expenses first)
    val incomeMap = incomes.toMap()
    val expenseMap = expenses.toMap()
    val labelsSet = LinkedHashSet<String>().apply {
        expenseMap.keys.forEach { add(it) }
        incomeMap.keys.forEach { add(it) }
    }
    val labels = labelsSet.toList()

    val incomeValues = labels.map { incomeMap[it] ?: 0.0 }
    val expenseValues = labels.map { expenseMap[it] ?: 0.0 }

    val maxVal = maxOf((incomeValues + expenseValues).maxOrNull() ?: 1.0, 1.0)
    val niceMax = when {
        maxVal <= 10000.0 -> ceil(maxVal / 2000.0) * 2000.0
        maxVal <= 100000.0 -> ceil(maxVal / 10000.0) * 10000.0
        else -> ceil(maxVal / 50000.0) * 50000.0
    }.toFloat().coerceAtLeast(1f)

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val labelColorInt = if (isDark) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY
    val labelTextSize = 18f

    var selectedIndex by remember { mutableStateOf(-1) }
    val selectedLabel = if (selectedIndex in labels.indices) labels[selectedIndex] else null

    Column {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp) // slightly taller for rotated labels
                .shadow(8.dp, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                if (labels.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No data available", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(labels, incomeValues, expenseValues) {
                                detectTapGestures { offset ->
                                    val fullWidth = size.width
                                    val paddingLeft = 40f
                                    val paddingRight = 20f
                                    val paddingBottom = 80f
                                    val availableWidth = fullWidth - paddingLeft - paddingRight
                                    val groupWidth = if (labels.isNotEmpty()) availableWidth / labels.size else availableWidth
                                    val barWidth = groupWidth * 0.35f
                                    val spacing = groupWidth * 0.1f
                                    val startX = paddingLeft + (availableWidth - (groupWidth * labels.size)) / 2f

                                    labels.forEachIndexed { idx, _ ->
                                        val groupX = startX + idx * groupWidth
                                        val barStart = groupX + spacing
                                        val barEnd = groupX + spacing + barWidth * 2f + 8f
                                        if (offset.x in barStart..barEnd) selectedIndex = idx
                                    }
                                }
                            }
                    ) {
                        val fullWidth = size.width
                        val fullHeight = size.height
                        val paddingLeft = 40f
                        val paddingRight = 20f
                        val paddingBottom = 80f
                        val availableWidth = fullWidth - paddingLeft - paddingRight
                        val groupWidth = if (labels.isNotEmpty()) availableWidth / labels.size else availableWidth
                        val barWidth = groupWidth * 0.35f
                        val gap = groupWidth * 0.1f
                        val chartHeight = fullHeight - paddingBottom

                        // Y grid
                        for (i in 0..4) {
                            val y = chartHeight * (1f - i / 4f)
                            drawLine(
                                color = Color.LightGray.copy(alpha = 0.10f),
                                start = Offset(paddingLeft, y),
                                end = Offset(fullWidth, y),
                                strokeWidth = 1f
                            )
                        }

                        val minVisiblePx = (12f).coerceAtLeast(chartHeight * 0.02f)

                        var currentX = paddingLeft + (availableWidth - (groupWidth * labels.size)) / 2f
                        for (i in labels.indices) {
                            val inc = incomeValues[i].toFloat()
                            val exp = expenseValues[i].toFloat()
                            val ratioInc = (inc / niceMax).coerceAtMost(1f)
                            val ratioExp = (exp / niceMax).coerceAtMost(1f)
                            val incHeight = (chartHeight * ratioInc).coerceAtLeast(0f)
                            val expHeight = (chartHeight * ratioExp).coerceAtLeast(0f)
                            val incBarHeight = if (inc > 0 && incHeight < minVisiblePx) minVisiblePx else incHeight
                            val expBarHeight = if (exp > 0 && expHeight < minVisiblePx) minVisiblePx else expHeight

                            val incTop = chartHeight - incBarHeight
                            val expTop = chartHeight - expBarHeight

                            val leftBarX = currentX + gap
                            val rightBarX = currentX + gap + barWidth + 8f

                            val isSelected = i == selectedIndex
                            val incBrush = if (isSelected) Brush.verticalGradient(listOf(Color(0xFF66BB6A), Color(0xFF66BB6A).copy(alpha = 0.7f)))
                            else Brush.verticalGradient(listOf(Color(0xFF66BB6A), Color(0xFF66BB6A).copy(alpha = 0.6f)))
                            val expBrush = if (isSelected) Brush.verticalGradient(listOf(Color(0xFFEF5350), Color(0xFFEF5350).copy(alpha = 0.7f)))
                            else Brush.verticalGradient(listOf(Color(0xFFEF5350), Color(0xFFEF5350).copy(alpha = 0.6f)))

                            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                            drawRoundRect(brush = incBrush, topLeft = Offset(leftBarX, incTop), size = Size(barWidth, incBarHeight), cornerRadius = corner)
                            drawRoundRect(brush = expBrush, topLeft = Offset(rightBarX, expTop), size = Size(barWidth, expBarHeight), cornerRadius = corner)

                            currentX += groupWidth
                        }

                        // Labels
                        val labelStep = when {
                            labels.size <= 8 -> 1
                            labels.size <= 16 -> 2
                            labels.size <= 32 -> 4
                            else -> 6
                        }
                        val labelY = chartHeight + (paddingBottom * 0.55f)
                        var labelStartX = paddingLeft + (availableWidth - (groupWidth * labels.size)) / 2f
                        labels.forEachIndexed { idx, label ->
                            if (idx % labelStep == 0 || idx == labels.lastIndex || idx == 0) {
                                val x = labelStartX + idx * groupWidth + groupWidth / 2f
                                drawContext.canvas.nativeCanvas.apply {
                                    save()
                                    rotate(-45f, x, labelY)
                                    val paint = android.graphics.Paint().apply {
                                        color = labelColorInt
                                        textSize = labelTextSize
                                        textAlign = android.graphics.Paint.Align.CENTER
                                        isAntiAlias = true
                                    }
                                    drawText(label, x, labelY, paint)
                                    restore()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Polished selected detail card (clean layout)
        if (selectedLabel != null) {
            Spacer(modifier = Modifier.height(8.dp))
            val selIncome = incomeMap[selectedLabel] ?: 0.0
            val selExpense = expenseMap[selectedLabel] ?: 0.0
            ComparisonSelectedDetail(
                periodLabel = selectedLabel,
                income = selIncome,
                expense = selExpense,
                currency = currency,
                walletColor = walletColor,
                onClear = { selectedIndex = -1 }
            )
        }
    }
}

@Composable
fun ComparisonSelectedDetail(
    periodLabel: String,
    income: Double,
    expense: Double,
    currency: String,
    walletColor: Color,
    modifier: Modifier = Modifier,
    onClear: () -> Unit = {}
) {
    val net = income - expense
    val netColor = if (net >= 0.0) Color(0xFF66BB6A) else Color(0xFFEF5350)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left column: title + income/expense rows
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$periodLabel Selected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    // small clear button
                    IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear selection",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Income row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF66BB6A).copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Income",
                            tint = Color(0xFF66BB6A),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = "Income",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatCurrency(income, currency),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF66BB6A)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Expense row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFEF5350).copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Expense",
                            tint = Color(0xFFEF5350),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = "Expense",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatCurrency(expense, currency),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF5350)
                        )
                    }
                }
            }

            // Right column: Net badge
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(start = 12.dp)
            ) {
                Text(
                    text = "Net",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = netColor.copy(alpha = 0.12f),
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // net sign
                        Icon(
                            imageVector = if (net >= 0.0) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                            contentDescription = null,
                            tint = netColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatCurrency(net, currency),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = netColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ModernCategoryBreakdown(state: AnalyticsUiState, currency: String, walletColor: Color) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Category Breakdown",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "This period's expenses",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.topCategory.category.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = state.topCategory.color.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = state.topCategory.color,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Top",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = state.topCategory.color
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (state.categoryBreakdown.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.PieChart,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "No spending data yet",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                ModernPieChart(
                    categories = state.categoryBreakdown,
                    totalExpense = state.monthlyExpense,
                    currency = currency
                )
            }
        }
    }
}

@Composable
fun ModernPieChart(
    categories: List<CategoryBreakdown>,
    totalExpense: Double,
    currency: String
) {
    val total = totalExpense.coerceAtLeast(categories.sumOf { it.amount })

    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(180.dp)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val backgroundColor = MaterialTheme.colorScheme.background
            val onBackgroundColor = MaterialTheme.colorScheme.onBackground

            Canvas(modifier = Modifier.fillMaxSize()) {
                var startAngle = -90f
                for (cat in categories) {
                    val sweep = (cat.amount / total * 360f).toFloat()
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(cat.color, cat.color.copy(alpha = 0.7f)),
                            center = center
                        ),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = true
                    )
                    startAngle += sweep
                }

                drawCircle(
                    color = backgroundColor,
                    radius = size.minDimension * 0.35f,
                    center = center
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatCurrency(totalExpense, currency),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = onBackgroundColor
                )
                Text(
                    text = "Total",
                    fontSize = 11.sp,
                    color = onBackgroundColor
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            categories.take(5).forEach { cat ->
                CategoryLegendItem(cat, total, currency)
            }

            if (categories.size > 5) {
                Text(
                    "+${categories.size - 5} more",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun CategoryLegendItem(category: CategoryBreakdown, total: Double, currency: String) {
    val percentage = if (total > 0) (category.amount / total * 100).toInt() else 0

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(category.color)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                category.category,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "$percentage%",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            formatCurrency(category.amount, currency),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = category.color
        )
    }
}

@Composable
fun InsightsGrid(state: AnalyticsUiState, currency: String, walletColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PredictionInsightCard(state, currency, walletColor)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MomInsightCard(state, Modifier.weight(1f))
            SavingsInsightCard(state, Modifier.weight(1f))
        }
    }
}

@Composable
fun PredictionInsightCard(state: AnalyticsUiState, currency: String, walletColor: Color) {
    val lastExpenses = state.monthlyTotals.map { it.second }
    val projection = if (lastExpenses.size >= 3) {
        val recentAvg = lastExpenses.takeLast(3).average()
        val trendChanges = if (lastExpenses.size >= 4) {
            (1 until lastExpenses.size).map { i ->
                val prev = lastExpenses[i - 1].coerceAtLeast(1.0)
                (lastExpenses[i] - prev) / prev
            }.average()
        } else 0.0
        val trendFactor = 1 + trendChanges.coerceIn(-0.1, 0.1)
        (recentAvg * trendFactor).coerceAtLeast(0.0)
    } else if (lastExpenses.isNotEmpty()) {
        lastExpenses.average() * 1.05
    } else 0.0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = walletColor.copy(alpha = 0.08f)
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = walletColor.copy(alpha = 0.15f),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.AutoGraph,
                        contentDescription = null,
                        tint = walletColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Next Month Forecast",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    formatCurrency(projection, currency),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                    color = walletColor
                )
                Text(
                    "Based on 3-month trend",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun MomInsightCard(state: AnalyticsUiState, modifier: Modifier = Modifier) {
    val isPositive = state.momChange < 0
    val color = if (isPositive) Color(0xFF66BB6A) else Color(0xFFEF5350)
    val icon = if (isPositive) Icons.Default.TrendingDown else Icons.Default.TrendingUp

    Card(
        modifier = modifier.shadow(6.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Surface(
                shape = CircleShape,
                color = color.copy(alpha = 0.12f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                "Month over Month",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )

            Text(
                if (state.momChange >= 0) "↑ ${String.format(Locale.getDefault(), "%.1f", state.momChange)}%"
                else "↓ ${String.format(Locale.getDefault(), "%.1f", -state.momChange)}%",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                color = color
            )

            Text(
                if (isPositive) "Great job!" else "Watch spending",
                fontSize = 11.sp,
                color = color
            )
        }
    }
}

@Composable
fun SavingsInsightCard(state: AnalyticsUiState, modifier: Modifier = Modifier) {
    val color = when {
        state.savingsRate >= 20 -> Color(0xFF4CAF50)
        state.savingsRate >= 10 -> Color(0xFFFF9800)
        else -> Color(0xFFEF5350)
    }

    Card(
        modifier = modifier.shadow(6.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Surface(
                shape = CircleShape,
                color = color.copy(alpha = 0.12f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Savings,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                "Savings Rate",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )

            Text(
                "${String.format(Locale.getDefault(), "%.1f", state.savingsRate)}%",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                color = color
            )

            Text(
                when {
                    state.savingsRate >= 20 -> "Excellent!"
                    state.savingsRate >= 10 -> "Good progress"
                    else -> "Room to improve"
                },
                fontSize = 11.sp,
                color = color
            )
        }
    }
}

@Composable
fun DetailedSpendingList(state: AnalyticsUiState, currency: String, walletColor: Color) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                "Detailed Breakdown",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (state.categoryBreakdown.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No spending data available",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.categoryBreakdown.forEach { breakdown ->
                        DetailedSpendingItem(breakdown, state.monthlyExpense, currency)
                    }
                }
            }
        }
    }
}

@Composable
fun DetailedSpendingItem(breakdown: CategoryBreakdown, totalExpense: Double, currency: String) {
    val progress = if (totalExpense > 0) (breakdown.amount / totalExpense).coerceAtMost(1.0) else 0.0
    val animatedProgress by animateFloatAsState(
        targetValue = progress.toFloat(),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = breakdown.color.copy(alpha = 0.15f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Category,
                            contentDescription = null,
                            tint = breakdown.color,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        breakdown.category,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Text(
                        "${(progress * 100).toInt()}% of total",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    formatCurrency(breakdown.amount, currency),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = breakdown.color
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(breakdown.color, breakdown.color.copy(alpha = 0.7f))
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun DynamicCategoryBreakdown(
    analyticsState: AnalyticsUiState,
    selectedLabel: String?,
    timeRange: TimeRange,
    currency: String,
    walletColor: Color
) {
    if (selectedLabel == null) {
        ModernCategoryBreakdown(analyticsState, currency, walletColor)
        return
    }

    val transactions = analyticsState.transactions.filter { tx ->
        val date = Date(tx.createdAt)
        val minDate = if (analyticsState.transactions.isNotEmpty()) Date(analyticsState.transactions.minOf { it.createdAt }) else date
        when (timeRange) {
            TimeRange.MONTHLY -> {
                val month = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(date)
                month.equals(selectedLabel, true) && tx.type == "expense"
            }
            TimeRange.YEARLY -> {
                val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(date)
                year.equals(selectedLabel, true) && tx.type == "expense"
            }
            TimeRange.WEEKLY -> {
                val weekLabel = getWeekNumberLabel(date)
                weekLabel.equals(selectedLabel, true) && tx.type == "expense"
            }
        }
    }

    val groups = transactions.groupBy { it.category }.mapValues { it.value.sumOf { tx -> tx.amount } }
    val categoryColors = listOf(
        Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFFFA726),
        Color(0xFFAB47BC), Color(0xFFEC407A), Color(0xFFFF7043)
    )

    val breakdown = groups.entries.mapIndexed { index, entry ->
        CategoryBreakdown(entry.key, entry.value, categoryColors[index % categoryColors.size])
    }.sortedByDescending { it.amount }

    val topCategory = breakdown.firstOrNull() ?: CategoryBreakdown("", 0.0, Color.Gray)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Category Breakdown", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("For $selectedLabel", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (topCategory.category.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = topCategory.color.copy(alpha = 0.12f)) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = topCategory.color, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Top", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = topCategory.color)
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            if (breakdown.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.PieChart, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                        Spacer(Modifier.height(12.dp))
                        Text("No spending data for $selectedLabel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                ModernPieChart(breakdown, breakdown.sumOf { it.amount }, currency)
            }
        }
    }
}

@Composable
fun DynamicInsights(
    state: AnalyticsUiState,
    selectedLabel: String?,
    timeRange: TimeRange,
    currency: String,
    walletColor: Color
) {
    val insights = remember(state, selectedLabel, timeRange) {
        computeSmartInsights(state, selectedLabel, timeRange, currency)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        insights.forEach { insight ->
            Card(modifier = Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(12.dp)), shape = RoundedCornerShape(12.dp)) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = if (insight.isPositive) Color(0xFF66BB6A).copy(alpha = 0.12f) else Color(0xFFEF5350).copy(alpha = 0.12f), modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(if (insight.isPositive) Icons.Default.TrendingDown else Icons.Default.Warning, contentDescription = null, tint = if (insight.isPositive) Color(0xFF66BB6A) else Color(0xFFEF5350), modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(insight.text, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun HeroBalanceCard(state: AnalyticsUiState, currency: String, walletColor: Color) {
    // Use shortened formatting for very large numbers and adapt font sizes for readability
    val balanceDisplay = if (kotlin.math.abs(state.balance) >= 10_000) formatCurrencyShort(state.balance, currency) else formatCurrency(state.balance, currency)
    val incomeDisplay = if (kotlin.math.abs(state.totalIncome) >= 10_000) formatCurrencyShort(state.totalIncome, currency) else formatCurrency(state.totalIncome, currency)
    val expenseDisplay = if (kotlin.math.abs(state.totalExpense) >= 10_000) formatCurrencyShort(state.totalExpense, currency) else formatCurrency(state.totalExpense, currency)

    // pick headline size based on magnitude to avoid overflow
    val headlineSize = if (kotlin.math.abs(state.balance) >= 1_000_000) 20.sp
    else if (kotlin.math.abs(state.balance) >= 100_000) 26.sp
    else 34.sp

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            walletColor.copy(alpha = 0.15f),
                            walletColor.copy(alpha = 0.05f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Current Balance",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        // make the balance text wrap to two lines and adapt size
                        Text(
                            balanceDisplay,
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = headlineSize),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            softWrap = true
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Surface(
                        shape = CircleShape,
                        color = walletColor.copy(alpha = 0.15f),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = walletColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Use a smaller text size for totals if they are long and allow wrapping
                    BalanceSummaryItem(
                        "Total Income",
                        incomeDisplay,
                        Color(0xFF4CAF50),
                        Icons.Default.TrendingUp
                    )

                    BalanceSummaryItem(
                        "Total Expense",
                        expenseDisplay,
                        MaterialTheme.colorScheme.error,
                        Icons.Default.TrendingDown
                    )
                }
            }
        }
    }
}

@Composable
fun BalanceSummaryItem(label: String, value: String, color: Color, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = CircleShape,
            color = color.copy(alpha = 0.12f),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
            Text(
                value,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = color
            )
        }
    }
}

@Composable
fun KeyMetricsGrid(state: AnalyticsUiState, currency: String, walletColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MetricCard(
            title = "This Period",
            value = formatCurrency(state.monthlyExpense, currency),
            subtitle = "Expenses",
            icon = Icons.Default.CalendarMonth,
            color = Color(0xFFEF5350),
            modifier = Modifier.weight(1f)
        )

        MetricCard(
            title = "Savings Rate",
            value = "${String.format(Locale.getDefault(), "%.1f", state.savingsRate)}%",
            subtitle = "of income",
            icon = Icons.Default.Savings,
            color = Color(0xFF66BB6A),
            modifier = Modifier.weight(1f)
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MetricCard(
            title = "Categories",
            value = state.categoryBreakdown.size.toString(),
            subtitle = "tracked",
            icon = Icons.Default.Category,
            color = Color(0xFF42A5F5),
            modifier = Modifier.weight(1f)
        )

        MetricCard(
            title = "Streak",
            value = "${state.streakDays}d",
            subtitle = "tracking",
            icon = Icons.Default.LocalFireDepartment,
            color = Color(0xFFFF7043),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.shadow(6.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = CircleShape,
                    color = color.copy(alpha = 0.12f),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                value,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                color = color
            )

            Text(
                subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

/* ---------------- CALCULATIONS ---------------- */

private fun calculateStreakDays(transactions: List<AnalyticsTransaction>): Int {
    // collect distinct dates (yyyy-MM-dd) when an expense occurred
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val expenseDateSet = transactions
        .asSequence()
        .filter { it.type == "expense" }
        .map {
            val cal = Calendar.getInstance().apply { timeInMillis = it.createdAt }
            sdf.format(cal.time)
        }
        .toSet()

    if (expenseDateSet.isEmpty()) return 0

    // start from today; if there's no expense today, streak is broken -> 0
    val todayCal = Calendar.getInstance()
    val todayStr = sdf.format(todayCal.time)
    if (!expenseDateSet.contains(todayStr)) return 0

    // count consecutive days backward including today
    var streak = 0
    val cal = Calendar.getInstance() // will be mutated downwards
    while (true) {
        val dayStr = sdf.format(cal.time)
        if (expenseDateSet.contains(dayStr)) {
            streak++
            cal.add(Calendar.DAY_OF_MONTH, -1)
        } else {
            break
        }
    }

    return streak
}


private fun getWeekNumberLabel(date: Date): String {
    val cal = Calendar.getInstance().apply {
        time = date
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
    }

    val week = cal.get(Calendar.WEEK_OF_YEAR)
    val shortYear = cal.get(Calendar.YEAR) % 100

    return "W${week}-'$shortYear"
}

private fun parsePeriodKeyToTime(key: String, timeRange: TimeRange, minDate: Date): Long {
    return when (timeRange) {
        TimeRange.MONTHLY -> {
            try {
                SimpleDateFormat("MMM yyyy", Locale.getDefault()).parse(key)?.time ?: 0L
            } catch (_: Exception) { 0L }
        }

        TimeRange.YEARLY -> {
            try {
                SimpleDateFormat("yyyy", Locale.getDefault()).parse(key)?.time ?: 0L
            } catch (_: Exception) { 0L }
        }

        TimeRange.WEEKLY -> {
            val parts = key.removePrefix("W").split("-")
            val week = parts[0].toIntOrNull() ?: 1
            val yearStr = parts.getOrNull(1)?.trim('\'') ?: ""
            val year = yearStr.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: Calendar.getInstance().get(Calendar.YEAR)

            val cal = Calendar.getInstance()
            cal.clear()
            cal.firstDayOfWeek = Calendar.MONDAY
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.WEEK_OF_YEAR, week)
            cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            cal.timeInMillis
        }
    }
}

private fun safeParseDateFromDoc(raw: Any?): Long {
    if (raw == null) return 0L

    if (raw is String) {
        val formats = listOf(
            "yyyy-MM-dd",
            "dd MMM yyyy",
            "MMM dd yyyy",
            "dd-MM-yyyy",
            "yyyy/MM/dd"
        )
        for (f in formats) {
            try {
                val sdf = SimpleDateFormat(f, Locale.getDefault())
                return sdf.parse(raw)?.time ?: 0L
            } catch (_: Exception) {}
        }

        raw.toLongOrNull()?.let {
            return if (it < 100000000000L) it * 1000L else it
        }
    }

    if (raw is Number) {
        val v = raw.toLong()
        return if (v < 100000000000L) v * 1000L else v
    }

    try {
        if (raw::class.qualifiedName?.contains("com.google.firebase.Timestamp") == true) {
            val toDate = raw::class.java.getMethod("toDate")
            val date = toDate.invoke(raw) as? Date
            if (date != null) return date.time
        }
    } catch (_: Exception) {}

    return 0L
}

private fun calculateAnalytics(
    transactions: List<AnalyticsTransaction>,
    currency: String,
    startingBalance: Double,
    timeRange: TimeRange = TimeRange.MONTHLY
): AnalyticsUiState {
    if (transactions.isEmpty()) return AnalyticsUiState(isLoading = false)

    val expenses = transactions.filter { it.type == "expense" }
    val incomes = transactions.filter { it.type == "income" }

    val monthlyExpenseMap = mutableMapOf<String, Double>()
    val monthlyIncomeMap = mutableMapOf<String, Double>()
    val trendSeriesMap = mutableMapOf<String, Double>()

    val minDate = if (transactions.isNotEmpty()) Date(transactions.minOf { it.createdAt }) else Date()
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)

    val sdfMonth = SimpleDateFormat("MMM yyyy", Locale.getDefault())
    val sdfYear = SimpleDateFormat("yyyy", Locale.getDefault())

    val allPeriods = mutableSetOf<String>()
    transactions.forEach { tx ->
        val date = Date(tx.createdAt)
        when (timeRange) {
            TimeRange.MONTHLY -> allPeriods.add(sdfMonth.format(date))
            TimeRange.WEEKLY -> {
                if (Calendar.getInstance().apply { time = date }.get(Calendar.YEAR) == currentYear) {
                    allPeriods.add(getWeekNumberLabel(date))
                }
            }
            TimeRange.YEARLY -> allPeriods.add(sdfYear.format(date))
        }
    }

    allPeriods.forEach { period ->
        monthlyExpenseMap[period] = 0.0
        monthlyIncomeMap[period] = 0.0
        trendSeriesMap[period] = 0.0
    }

    when (timeRange) {
        TimeRange.MONTHLY -> {
            for (t in expenses) {
                val key = sdfMonth.format(Date(t.createdAt))
                if (allPeriods.contains(key)) {
                    trendSeriesMap[key] = (trendSeriesMap[key] ?: 0.0) + t.amount
                    monthlyExpenseMap[key] = (monthlyExpenseMap[key] ?: 0.0) + t.amount
                }
            }
            for (t in incomes) {
                val key = sdfMonth.format(Date(t.createdAt))
                if (allPeriods.contains(key)) {
                    monthlyIncomeMap[key] = (monthlyIncomeMap[key] ?: 0.0) + t.amount
                }
            }
        }
        TimeRange.WEEKLY -> {
            for (t in expenses) {
                val d = Date(t.createdAt)
                val year = Calendar.getInstance().apply { time = d }.get(Calendar.YEAR)
                if (year == currentYear) {
                    val key = getWeekNumberLabel(d)
                    trendSeriesMap[key] = (trendSeriesMap[key] ?: 0.0) + t.amount
                    monthlyExpenseMap[key] = (monthlyExpenseMap[key] ?: 0.0) + t.amount
                }
            }
            for (t in incomes) {
                val d = Date(t.createdAt)
                val year = Calendar.getInstance().apply { time = d }.get(Calendar.YEAR)
                if (year == currentYear) {
                    val key = getWeekNumberLabel(d)
                    monthlyIncomeMap[key] = (monthlyIncomeMap[key] ?: 0.0) + t.amount
                }
            }
        }
        TimeRange.YEARLY -> {
            for (t in expenses) {
                val key = sdfYear.format(Date(t.createdAt))
                if (allPeriods.contains(key)) {
                    trendSeriesMap[key] = (trendSeriesMap[key] ?: 0.0) + t.amount
                    monthlyExpenseMap[key] = (monthlyExpenseMap[key] ?: 0.0) + t.amount
                }
            }
            for (t in incomes) {
                val key = sdfYear.format(Date(t.createdAt))
                if (allPeriods.contains(key)) {
                    monthlyIncomeMap[key] = (monthlyIncomeMap[key] ?: 0.0) + t.amount
                }
            }
        }
    }

    val sortedTrend = trendSeriesMap.toList().sortedBy {
        parsePeriodKeyToTime(it.first, timeRange, minDate)
    }

    val totalExpense = expenses.sumOf { it.amount }
    val totalIncome = incomes.sumOf { it.amount }
    val balance = startingBalance + totalIncome - totalExpense
    val monthlyExpense = monthlyExpenseMap.values.sum()
    val monthlyIncome = monthlyIncomeMap.values.sum()

    val momChange = if (sortedTrend.size >= 2) {
        val last = sortedTrend.last().second
        val prev = sortedTrend[sortedTrend.size - 2].second
        if (prev != 0.0) ((last - prev) / prev) * 100 else 0.0
    } else 0.0

    val savingsRate = if (totalIncome > 0) ((totalIncome - totalExpense) / totalIncome) * 100 else 0.0

    val categoryBreakdown = expenses.groupBy { it.category }
        .mapValues { it.value.sumOf { t -> t.amount } }
        .toList()
        .sortedByDescending { it.second }
        .mapIndexed { index, entry ->
            CategoryBreakdown(entry.first, entry.second, listOf(
                Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFFFA726),
                Color(0xFFAB47BC), Color(0xFFEC407A), Color(0xFFFF7043)
            )[index % 6])
        }

    val topCategory = categoryBreakdown.firstOrNull() ?: CategoryBreakdown("", 0.0, Color.Gray)

    val insights = mutableListOf<Insight>()
    if (totalIncome > 0) {
        insights.add(
            Insight(
                "Savings rate ${String.format("%.1f", savingsRate)}%. ${
                    if (savingsRate >= 20) "Excellent saving habit!" else "Try to save more next period."
                }"
            )
        )
    }
    if (sortedTrend.size >= 2) {
        val last = sortedTrend.last().second
        val prev = sortedTrend[sortedTrend.size - 2].second
        if (prev != 0.0) {
            val change = ((last - prev) / prev) * 100
            val changeWord = if (change >= 0) "increased" else "decreased"
            insights.add(
                Insight("Your ${timeRange.name.lowercase()} spending $changeWord by ${String.format("%.1f", kotlin.math.abs(change))}% vs previous.")
            )
        }
    }
    if (categoryBreakdown.isNotEmpty()) {
        val top = categoryBreakdown.first()
        insights.add(Insight("Top category: ${top.category} (${currency}${String.format("%,.0f", top.amount)})"))
    }
    if (transactions.isNotEmpty()) {
        val avg = transactions.sumOf { it.amount } / transactions.size
        insights.add(Insight("Average transaction: ${currency}${String.format("%.2f", avg)}"))
    }

    return AnalyticsUiState(
        isLoading = false,
        balance = balance,
        totalIncome = totalIncome,
        totalExpense = totalExpense,
        monthlyIncome = monthlyIncome,
        monthlyExpense = monthlyExpense,
        momChange = momChange,
        transactions = transactions,
        categoryBreakdown = categoryBreakdown,
        topCategory = topCategory,
        savingsRate = savingsRate,
        streakDays = calculateStreakDays(transactions),
        insights = insights,
        monthlyTotals = monthlyExpenseMap.toList().sortedBy {
            parsePeriodKeyToTime(it.first, timeRange, minDate)
        },
        monthlyIncomes = monthlyIncomeMap.toList().sortedBy {
            parsePeriodKeyToTime(it.first, timeRange, minDate)
        },
        trendSeries = sortedTrend
    )
}

private fun computeSmartInsights(
    state: AnalyticsUiState,
    selectedLabel: String?,
    timeRange: TimeRange,
    currency: String
): List<Insight> {
    val insights = mutableListOf<Insight>()

    if (selectedLabel == null) {
        insights.addAll(state.insights)
        return insights
    }

    val transactions = state.transactions.filter { tx ->
        val date = Date(tx.createdAt)
        when (timeRange) {
            TimeRange.MONTHLY -> {
                val month = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(date)
                month.equals(selectedLabel, true) && tx.type == "expense"
            }
            TimeRange.YEARLY -> {
                val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(date)
                year.equals(selectedLabel, true) && tx.type == "expense"
            }
            TimeRange.WEEKLY -> {
                val weekLabel = getWeekNumberLabel(date)
                weekLabel.equals(selectedLabel, true) && tx.type == "expense"
            }
        }
    }

    val totalSpend = transactions.sumOf { it.amount }
    insights.add(Insight("Spent ${currency}${String.format("%.2f", totalSpend)} in $selectedLabel"))

    val categoryGroups = transactions.groupBy { it.category }.mapValues { it.value.sumOf { tx -> tx.amount } }
    val topCategory = categoryGroups.maxByOrNull { it.value }
    if (topCategory != null) {
        val percentage = if (totalSpend > 0) (topCategory.value / totalSpend * 100).toInt() else 0
        insights.add(Insight("${topCategory.key} was your top category at $percentage%"))
    }

    val currentIdx = state.trendSeries.indexOfFirst { it.first == selectedLabel }
    if (currentIdx > 0) {
        val prevSpend = state.trendSeries[currentIdx - 1].second
        val currentSpend = state.trendSeries[currentIdx].second
        val change = if (prevSpend > 0) ((currentSpend - prevSpend) / prevSpend * 100) else 0.0
        insights.add(
            Insight(
                "Spending ${if (change >= 0) "up" else "down"} ${String.format("%.1f", change.absoluteValue)}% vs previous period",
                change < 0
            )
        )
    }

    return insights
}

/* ---------------- UTILITY ---------------- */

private fun formatCurrency(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001)
        String.format(Locale.getDefault(), "%s%.0f", currency, amount)
    else
        String.format(Locale.getDefault(), "%s%.2f", currency, amount)
}

private fun formatCurrencyShort(amount: Double, currency: String): String {
    return when {
        amount >= 1_000_000 -> "${currency}%.1fL".format(amount / 100_000)
        amount >= 100_000 -> "${currency}%.0fK".format(amount / 1_000)
        amount >= 10_000 -> "${currency}%.1fK".format(amount / 1_000)
        else -> formatCurrency(amount, currency)
    }
}
