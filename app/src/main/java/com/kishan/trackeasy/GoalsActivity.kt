package com.kishan.trackeasy

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.imePadding
import androidx.core.graphics.toColorInt
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import android.os.Bundle
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.work.*
import java.util.concurrent.TimeUnit
import com.kishan.trackeasy.notifications.NotificationCenter
import androidx.core.app.NotificationCompat

/* ---------------- DATA CLASSES ---------------- */
data class GoalCategory(val name: String, val icon: ImageVector, val color: Color)

val goalCategories = listOf(
    GoalCategory("Vacation", Icons.Filled.Flight, Color(0xFF42A5F5)),
    GoalCategory("Gadgets", Icons.Filled.PhoneAndroid, Color(0xFFFF7043)),
    GoalCategory("Emergency", Icons.Filled.Security, Color(0xFF66BB6A)),
    GoalCategory("Education", Icons.Filled.School, Color(0xFFEC407A)),
    GoalCategory("Health", Icons.Filled.Favorite, Color(0xFFE91E63)),
    GoalCategory("Vehicle", Icons.Filled.DirectionsCar, Color(0xFF29B6F6)),
    GoalCategory("Home", Icons.Filled.Home, Color(0xFFAB47BC)),
    GoalCategory("Debt", Icons.Filled.MoneyOff, Color(0xFFFFEB3B)),
    GoalCategory("Investment", Icons.Filled.TrendingUp, Color(0xFF4CAF50)),
    GoalCategory("Custom", Icons.Filled.Category, Color(0xFF9E9E9E))
)

data class Goal(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val targetAmount: Double = 0.0,
    val currentAmount: Double = 0.0,
    val targetDate: Long = 0L,
    val priority: String = "Medium",
    val createdAt: Long = System.currentTimeMillis(),
    val achievedAt: Long? = null
)

/* ---------------- ACTIVITY ---------------- */
class GoalsActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            NotificationCenter.initialize(this)
        } catch (_: Exception) { }

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode) {
                AppContentMain(themeViewModel)
            }
        }
    }
}

/* ---------------- APP CONTENT & INITIALIZATION ---------------- */
@Composable
fun AppContentMain(themeViewModel: ThemeViewModel) {
    var settingsLoaded by remember { mutableStateOf(false) }
    var currency by remember { mutableStateOf("₹") }
    var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        try {
            if (uid != null) {
                val snap = FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .get()
                    .await()

                currency = if (snap.getString("currency") == "INR") "₹"
                else snap.getString("currency") ?: "$"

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

    GoalRoot(settingsLoaded, currency, walletColor, themeViewModel) {
        (context as? ComponentActivity)?.finish()
    }
}

@Composable
fun GoalRoot(
    settingsLoaded: Boolean,
    currency: String,
    walletColor: Color,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    if (settingsLoaded) {
        GoalScreen(currency, walletColor, themeViewModel, onBack)
    } else {
        GoalLoadingScreen()
    }
}

@Composable
fun GoalLoadingScreen() {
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

/* ---------------- NOTIFICATION HELPERS & SCHEDULING ---------------- */
private fun scheduleGoalDeadlineReminders(
    context: Context,
    goalId: String,
    goalName: String,
    targetDate: Long
) {
    if (targetDate <= System.currentTimeMillis()) return

    val daysBeforeList = listOf(7L, 3L, 1L, 0L)
    val workManager = WorkManager.getInstance(context)
    workManager.cancelAllWorkByTag("goal_$goalId")

    val now = System.currentTimeMillis()
    val msPerDay = 24 * 60 * 60 * 1000L

    for (daysBefore in daysBeforeList) {
        val notifyAt = targetDate - daysBefore * msPerDay
        val delay = notifyAt - now
        if (delay <= 0) continue

        val data = workDataOf(
            "goalId" to goalId,
            "goalName" to goalName,
            "daysBefore" to daysBefore.toInt()
        )

        val request = OneTimeWorkRequestBuilder<GoalReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag("goal_$goalId")
            .addTag("goal_owner_${FirebaseAuth.getInstance().currentUser?.uid ?: "unknown"}")
            .build()

        val uniqueName = "goal_deadline_${goalId}_$daysBefore"
        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)
    }
}

/* ---------------- WORKER CLASS ---------------- */
class GoalReminderWorker(appContext: Context, params: WorkerParameters) :
    Worker(appContext, params) {

    override fun doWork(): Result {
        return try {
            val goalId = inputData.getString("goalId") ?: return Result.failure()
            val goalName = inputData.getString("goalName") ?: "Goal"
            val daysBefore = inputData.getInt("daysBefore", 0)

            val title = when (daysBefore) {
                0 -> "Today: \"$goalName\" target"
                1 -> "1 day left for \"$goalName\""
                else -> "$daysBefore days left for \"$goalName\""
            }

            val message = when (daysBefore) {
                0 -> "Target date for \"$goalName\" is today. Tap to add contribution or extend the target."
                else -> "$daysBefore days left for \"$goalName\" — don't forget to add to your savings."
            }

            NotificationCenter.show(
                context = applicationContext,
                title = title,
                message = message,
                channelId = NotificationCenter.CHANNEL_GENERAL,
                priority = NotificationCompat.PRIORITY_DEFAULT
            )

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }
}

/* ---------------- UTILITY FUNCTIONS ---------------- */
private fun formatCurrency(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001) {
        String.format(Locale.getDefault(), "%s%,.0f", currency, amount)
    } else {
        String.format(Locale.getDefault(), "%s%,.2f", currency, amount)
    }
}

/* ---------------- GOAL SCREEN - MAIN UI WITH RESPONSIVE LAYOUT ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalScreen(
    currency: String,
    walletColor: Color,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val db = FirebaseFirestore.getInstance()

    // State variables
    var isLoading by remember { mutableStateOf(true) }
    var goals by remember { mutableStateOf(listOf<Goal>()) }
    var totalSaved by remember { mutableStateOf(0.0) }
    var totalTarget by remember { mutableStateOf(0.0) }
    var editGoal by remember { mutableStateOf<Goal?>(null) }
    var goalToDelete by remember { mutableStateOf<Goal?>(null) }
    var showOverallDialog by remember { mutableStateOf(false) }
    var showAddContribution by remember { mutableStateOf(false) }
    var selectedGoalForContribution by remember { mutableStateOf<Goal?>(null) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val goalsRef = db.collection("users").document(uid).collection("goals")
    val contributionsRef = db.collection("users").document(uid).collection("contributions")
    var latestContributionForGoal by remember { mutableStateOf(mapOf<String, Long>()) }

    // Firebase listeners
    LaunchedEffect(uid) {
        goalsRef
            .whereEqualTo("ownerId", uid)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    isLoading = false
                    return@addSnapshotListener
                }

                val list = snap?.documents?.mapNotNull { doc ->
                    Goal(
                        id = doc.id,
                        name = doc.getString("name") ?: "",
                        category = doc.getString("category") ?: "Custom",
                        targetAmount = doc.getDouble("targetAmount") ?: 0.0,
                        currentAmount = 0.0,
                        targetDate = doc.getLong("targetDate") ?: 0L,
                        priority = doc.getString("priority") ?: "Medium",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                    )
                }?.sortedByDescending { it.createdAt } ?: emptyList()

                goals = list
                totalTarget = list.sumOf { it.targetAmount }
                isLoading = false
            }

        contributionsRef
            .whereEqualTo("ownerId", uid)
            .addSnapshotListener { snap, _ ->
                val sumMap = mutableMapOf<String, Double>()
                val latestMap = mutableMapOf<String, Long>()

                snap?.documents?.forEach { doc ->
                    val goalId = doc.getString("goalId") ?: return@forEach
                    val amt = doc.getDouble("amount") ?: 0.0
                    val date = doc.getLong("date")
                        ?: (doc.get("createdAt") as? Long ?: System.currentTimeMillis())

                    sumMap[goalId] = (sumMap[goalId] ?: 0.0) + amt
                    latestMap[goalId] = maxOf(latestMap[goalId] ?: 0L, date)
                }

                goals = goals.map { it.copy(currentAmount = sumMap[it.id] ?: 0.0) }
                totalSaved = goals.sumOf { it.currentAmount }
                latestContributionForGoal = latestMap.toMap()
            }
    }

    Scaffold(
        topBar = {
            /* ---------------- ENHANCED TOP APP BAR ---------------- */
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Goal Tracker",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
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
                        onClick = {
                            scope.launch {
                                try {
                                    goalsRef.whereEqualTo("ownerId", uid).get().await()
                                        .documents.forEach { it.reference.delete() }
                                    contributionsRef.whereEqualTo("ownerId", uid).get().await()
                                        .documents.forEach { it.reference.delete() }
                                    WorkManager.getInstance(context)
                                        .cancelAllWorkByTag("goal_owner_$uid")
                                    Toast.makeText(context, "All goals cleared", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp)
                            .background(
                                Color(0xFFFF5252).copy(alpha = 0.12f),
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
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            AppNavigationBar(
                selectedItem = "Goals",
                onItemSelected = { route ->
                    when (route) {
                        "Home" -> context.startActivity(Intent(context, MainActivity::class.java))
                        "Budget" -> context.startActivity(Intent(context, BudgetActivity::class.java))
                        "Analytics" -> context.startActivity(Intent(context, AnalyticsActivity::class.java))
                        "Profile" -> context.startActivity(Intent(context, ProfileActivity::class.java))
                    }
                },
                walletColor = walletColor,
                onAddClick = { editGoal = Goal(category = "Vacation") }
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
                            "Loading goals...",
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
                    /* ---------------- ENHANCED OVERALL PROGRESS CARD ---------------- */
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        val progress = if (totalTarget > 0) {
                            (totalSaved / totalTarget).coerceAtMost(1.0)
                        } else 0.0

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 12.dp,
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
                                                walletColor.copy(alpha = 0.15f),
                                                walletColor.copy(alpha = 0.08f),
                                                walletColor.copy(alpha = 0.03f)
                                            )
                                        )
                                    )
                            ) {
                                // Decorative circles
                                Canvas(modifier = Modifier.matchParentSize()) {
                                    drawCircle(
                                        color = walletColor.copy(alpha = 0.08f),
                                        radius = size.width * 0.35f,
                                        center = Offset(size.width * 1.15f, -size.height * 0.2f)
                                    )
                                    drawCircle(
                                        color = walletColor.copy(alpha = 0.06f),
                                        radius = size.width * 0.25f,
                                        center = Offset(-size.width * 0.1f, size.height * 0.9f)
                                    )
                                }

                                Column(modifier = Modifier.padding(24.dp)) {
                                    // Header
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .background(
                                                            walletColor.copy(alpha = 0.15f),
                                                            CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Filled.TrendingUp,
                                                        contentDescription = null,
                                                        tint = walletColor,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }

                                                Column {
                                                    Text(
                                                        "Overall Progress",
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 20.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        "${goals.size} active ${if (goals.size == 1) "goal" else "goals"}",
                                                        fontSize = 13.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }

                                        IconButton(
                                            onClick = { showOverallDialog = true },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(
                                                    walletColor.copy(alpha = 0.12f),
                                                    CircleShape
                                                )
                                        ) {
                                            Icon(
                                                Icons.Filled.Visibility,
                                                contentDescription = "View Details",
                                                tint = walletColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(24.dp))

                                    // Amount Display - Responsive sizing
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f, fill = false),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "Total Saved",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                formatCurrency(totalSaved, currency),
                                                fontSize = 28.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = walletColor,
                                                letterSpacing = (-1).sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "Target",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                formatCurrency(totalTarget, currency),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(20.dp))

                                    // Progress Section
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                                            )
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "Progress",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                "${(progress * 100).toInt()}%",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    progress >= 1.0 -> Color(0xFF4CAF50)
                                                    progress >= 0.7 -> Color(0xFFFFA726)
                                                    else -> walletColor
                                                }
                                            )
                                        }

                                        // Enhanced Progress Bar
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(progress.toFloat().coerceIn(0f, 1f))
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        brush = Brush.horizontalGradient(
                                                            colors = when {
                                                                progress >= 1.0 -> listOf(
                                                                    Color(0xFF4CAF50),
                                                                    Color(0xFF66BB6A)
                                                                )
                                                                progress >= 0.7 -> listOf(
                                                                    Color(0xFFFFA726),
                                                                    Color(0xFFFFB74D)
                                                                )
                                                                else -> listOf(
                                                                    walletColor,
                                                                    walletColor.copy(alpha = 0.8f)
                                                                )
                                                            }
                                                        )
                                                    )
                                            )
                                        }

                                        // Stats Row - Responsive layout
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "Remaining",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    formatCurrency(
                                                        (totalTarget - totalSaved).coerceAtLeast(0.0),
                                                        currency
                                                    ),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (totalTarget - totalSaved > 0)
                                                        MaterialTheme.colorScheme.error
                                                    else
                                                        Color(0xFF4CAF50),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                horizontalAlignment = Alignment.End
                                            ) {
                                                Text(
                                                    "Achievement",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (progress >= 1.0) {
                                                        Icon(
                                                            Icons.Filled.CheckCircle,
                                                            contentDescription = null,
                                                            tint = Color(0xFF4CAF50),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                    Text(
                                                        if (progress >= 1.0) "Complete!" else "In Progress",
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (progress >= 1.0)
                                                            Color(0xFF4CAF50)
                                                        else
                                                            walletColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    /* ---------------- GOALS HEADER CARD ---------------- */
                    item {
                        Spacer(modifier = Modifier.height(16.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Icon
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        walletColor.copy(alpha = 0.2f),
                                                        walletColor.copy(alpha = 0.1f)
                                                    )
                                                ),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Flag,
                                            contentDescription = null,
                                            tint = walletColor,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            "My Goals",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(
                                                        if (goals.isEmpty())
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        else
                                                            walletColor,
                                                        CircleShape
                                                    )
                                            )
                                            Text(
                                                "${goals.size} ${if (goals.size == 1) "goal" else "goals"} in progress",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Add Goal Button - Responsive
                                Button(
                                    onClick = { editGoal = Goal(category = "Vacation") },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = walletColor
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier.wrapContentWidth()
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Add Goal",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }

                    /* ---------------- EMPTY STATE OR GOALS LIST ---------------- */
                    if (goals.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 40.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    // Animated Icon
                                    Box(
                                        modifier = Modifier
                                            .size(96.dp)
                                            .background(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        walletColor.copy(alpha = 0.15f),
                                                        walletColor.copy(alpha = 0.05f),
                                                        Color.Transparent
                                                    )
                                                ),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Flag,
                                            contentDescription = null,
                                            modifier = Modifier.size(48.dp),
                                            tint = walletColor
                                        )
                                    }

                                    Text(
                                        "No Goals Yet",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Text(
                                        "Start your savings journey by creating your first financial goal",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 20.sp
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Button(
                                        onClick = { editGoal = Goal(category = "Vacation") },
                                        modifier = Modifier
                                            .fillMaxWidth(0.8f)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = walletColor
                                        )
                                    ) {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Create Your First Goal",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(goals) { goal ->
                            val prog = if (goal.targetAmount > 0) {
                                (goal.currentAmount / goal.targetAmount).coerceAtMost(1.0)
                            } else 0.0

                            EnhancedGoalCard(
                                goal = goal,
                                progress = prog,
                                currency = currency,
                                walletColor = walletColor,
                                onClick = { editGoal = goal },
                                onDelete = { goalToDelete = goal },
                                onAddContribution = {
                                    selectedGoalForContribution = goal
                                    showAddContribution = true
                                }
                            )
                        }
                    }

                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    /* ---------------- DIALOGS ---------------- */

    // Delete Goal Dialog
    goalToDelete?.let { goal ->
        AlertDialog(
            onDismissRequest = { goalToDelete = null },
            title = { Text("Delete Goal") },
            text = { Text("Delete '${goal.name}' permanently?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                val docSnap = goalsRef.document(goal.id).get().await()
                                val owner = docSnap.getString("ownerId")
                                if (owner == uid) {
                                    goalsRef.document(goal.id).delete().await()
                                    contributionsRef
                                        .whereEqualTo("goalId", goal.id)
                                        .whereEqualTo("ownerId", uid)
                                        .get()
                                        .await()
                                        .documents
                                        .forEach { it.reference.delete() }

                                    WorkManager.getInstance(context)
                                        .cancelAllWorkByTag("goal_${goal.id}")

                                    Toast.makeText(context, "Goal deleted", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Not authorized", Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                        goalToDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { goalToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Overall Progress Dialog
    if (showOverallDialog) {
        EditOverallGoalDialog(totalSaved, totalTarget, currency, walletColor) {
            showOverallDialog = false
        }
    }

    // Edit/Create Goal Dialog
    editGoal?.let { goal ->
        EnhancedEditGoalDialog(
            initial = goal,
            currency = currency,
            walletColor = walletColor,
            onDismiss = {
                editGoal = null
                showCategoryPicker = false
            },
            onSave = { updated ->
                scope.launch {
                    try {
                        val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                        if (currentUid == null) {
                            Toast.makeText(context, "Not signed in", Toast.LENGTH_SHORT).show()
                            return@launch
                        }

                        val data = hashMapOf(
                            "name" to updated.name,
                            "category" to updated.category,
                            "targetAmount" to updated.targetAmount,
                            "targetDate" to updated.targetDate,
                            "priority" to updated.priority,
                            "ownerId" to currentUid,
                            "createdAt" to (if (updated.id.isEmpty())
                                System.currentTimeMillis()
                            else
                                updated.createdAt)
                        )

                        val goalsCollection = db.collection("users")
                            .document(currentUid)
                            .collection("goals")

                        val ref = if (updated.id.isEmpty()) {
                            goalsCollection.document()
                        } else {
                            goalsCollection.document(updated.id)
                        }

                        ref.set(data).await()

                        // Add initial contribution if creating new goal
                        if (updated.id.isEmpty() && updated.currentAmount > 0) {
                            val contributionData = hashMapOf(
                                "goalId" to ref.id,
                                "amount" to updated.currentAmount,
                                "date" to System.currentTimeMillis(),
                                "note" to "Initial savings",
                                "ownerId" to currentUid
                            )

                            db.collection("users")
                                .document(currentUid)
                                .collection("contributions")
                                .add(contributionData)
                                .await()
                        }

                        // Schedule deadline reminders
                        scheduleGoalDeadlineReminders(
                            context.applicationContext,
                            ref.id,
                            updated.name,
                            updated.targetDate
                        )

                        Toast.makeText(context, "Goal saved!", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
                editGoal = null
                showCategoryPicker = false
            },
            onCategoryClick = { showCategoryPicker = true },
            showCategoryPicker = showCategoryPicker,
            onCategorySelected = { selectedCat ->
                editGoal = editGoal?.copy(category = selectedCat)
                showCategoryPicker = false
            },
            onCategoryDismiss = { showCategoryPicker = false }
        )
    }

    // Add Contribution Dialog
    if (showAddContribution && selectedGoalForContribution != null) {
        AddContributionDialog(
            goal = selectedGoalForContribution!!,
            currency = currency,
            onDismiss = {
                showAddContribution = false
                selectedGoalForContribution = null
            },
            onSave = { amount ->
                scope.launch {
                    try {
                        val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                        if (currentUid == null) {
                            Toast.makeText(context, "Not signed in", Toast.LENGTH_SHORT).show()
                            showAddContribution = false
                            selectedGoalForContribution = null
                            return@launch
                        }

                        // Verify goal exists
                        val goalDoc = db.collection("users")
                            .document(currentUid)
                            .collection("goals")
                            .document(selectedGoalForContribution!!.id)
                            .get()
                            .await()

                        if (!goalDoc.exists() || goalDoc.getString("ownerId") != currentUid) {
                            Toast.makeText(context, "Goal not found or access denied", Toast.LENGTH_SHORT).show()
                            showAddContribution = false
                            selectedGoalForContribution = null
                            return@launch
                        }

                        // Add contribution
                        val contributionData = hashMapOf(
                            "goalId" to selectedGoalForContribution!!.id,
                            "amount" to amount,
                            "date" to System.currentTimeMillis(),
                            "note" to "Added manually",
                            "ownerId" to currentUid
                        )

                        db.collection("users")
                            .document(currentUid)
                            .collection("contributions")
                            .add(contributionData)
                            .await()

                        Toast.makeText(
                            context,
                            "$currency${String.format("%.2f", amount)} added!",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                    showAddContribution = false
                    selectedGoalForContribution = null
                }
            }
        )
    }
}

/* ---------------- ENHANCED GOAL CARD - RESPONSIVE DESIGN ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedGoalCard(
    goal: Goal,
    progress: Double,
    currency: String,
    walletColor: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onAddContribution: () -> Unit
) {
    val category = goalCategories.find { it.name == goal.category } ?: goalCategories[0]
    var showMenu by remember { mutableStateOf(false) }

    // Calculate days left
    val cal = Calendar.getInstance().apply { timeInMillis = goal.targetDate }
    val today = Calendar.getInstance()
    val daysLeft = if (goal.targetDate > 0) {
        ((cal.timeInMillis - today.timeInMillis) / (24 * 60 * 60 * 1000)).toInt()
    } else {
        Int.MAX_VALUE
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .shadow(
                elevation = 4.dp,
                shape = RoundedCornerShape(20.dp),
                spotColor = category.color.copy(alpha = 0.2f)
            ),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Section with gradient
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                category.color.copy(alpha = 0.12f),
                                category.color.copy(alpha = 0.06f)
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Category Icon
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(4.dp, CircleShape)
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        category.color.copy(alpha = 0.25f),
                                        category.color.copy(alpha = 0.15f)
                                    )
                                ),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = category.icon,
                            contentDescription = null,
                            tint = category.color,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Goal Info - Responsive
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = goal.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = goal.category,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Priority Badge
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = when (goal.priority) {
                                    "High" -> Color(0xFFFF5252).copy(alpha = 0.15f)
                                    "Medium" -> Color(0xFFFFA726).copy(alpha = 0.15f)
                                    else -> Color(0xFF66BB6A).copy(alpha = 0.15f)
                                }
                            ) {
                                Text(
                                    text = goal.priority,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (goal.priority) {
                                        "High" -> Color(0xFFFF5252)
                                        "Medium" -> Color(0xFFFFA726)
                                        else -> Color(0xFF66BB6A)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Menu Button
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(36.dp)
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
                                text = { Text("Edit Goal") },
                                onClick = { showMenu = false; onClick() },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Add Money") },
                                onClick = { showMenu = false; onAddContribution() },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = Color(0xFF4CAF50)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                onClick = { showMenu = false; onDelete() },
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
            }

            /* ---------------- GOAL CARD PROGRESS SECTION (Continuation from Part 3) ---------------- */

            // Progress Section with modern design - Responsive
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Amount Cards Row - Responsive
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Saved Amount Card
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = category.color.copy(alpha = 0.08f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = category.color,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "Saved",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                formatCurrency(goal.currentAmount, currency),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = category.color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Target Amount Card
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Flag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "Target",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                formatCurrency(goal.targetAmount, currency),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Enhanced Progress Bar
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${(progress * 100).toInt()}% Complete",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                progress >= 1.0 -> Color(0xFF4CAF50)
                                progress >= 0.7 -> Color(0xFFFFA726)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )

                        // Days Left Badge - Responsive
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (daysLeft > 7) {
                                category.color.copy(alpha = 0.12f)
                            } else if (daysLeft > 0) {
                                Color(0xFFFFA726).copy(alpha = 0.15f)
                            } else {
                                Color(0xFFFF5252).copy(alpha = 0.15f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = if (daysLeft > 7) {
                                        category.color
                                    } else if (daysLeft > 0) {
                                        Color(0xFFFFA726)
                                    } else {
                                        Color(0xFFFF5252)
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    if (daysLeft > 0) "$daysLeft days left" else "Overdue",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (daysLeft > 7) {
                                        category.color
                                    } else if (daysLeft > 0) {
                                        Color(0xFFFFA726)
                                    } else {
                                        Color(0xFFFF5252)
                                    }
                                )
                            }
                        }
                    }

                    // Progress bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.toFloat().coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = when {
                                            progress >= 1.0 -> listOf(
                                                Color(0xFF4CAF50),
                                                Color(0xFF66BB6A)
                                            )
                                            progress >= 0.7 -> listOf(
                                                category.color,
                                                category.color.copy(alpha = 0.8f)
                                            )
                                            else -> listOf(
                                                category.color.copy(alpha = 0.7f),
                                                category.color.copy(alpha = 0.5f)
                                            )
                                        }
                                    )
                                )
                        )
                    }
                }

                // Remaining Amount
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Remaining",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        formatCurrency(
                            (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0),
                            currency
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (progress >= 1.0) {
                            Color(0xFF4CAF50)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/* ---------------- DIALOG COMPONENTS - ALL RESPONSIVE ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedEditGoalDialog(
    initial: Goal,
    currency: String,
    walletColor: Color,
    onDismiss: () -> Unit,
    onSave: (Goal) -> Unit,
    onCategoryClick: () -> Unit,
    showCategoryPicker: Boolean,
    onCategorySelected: (String) -> Unit,
    onCategoryDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var targetAmount by remember(initial.id) {
        mutableStateOf(if (initial.targetAmount > 0) initial.targetAmount.toString() else "")
    }
    var currentAmount by remember(initial.id) {
        mutableStateOf(if (initial.currentAmount > 0) initial.currentAmount.toString() else "")
    }
    var targetDate by remember(initial.id) {
        mutableStateOf(
            if (initial.targetDate > System.currentTimeMillis())
                initial.targetDate
            else
                System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L
        )
    }
    var priority by remember(initial.id) { mutableStateOf(initial.priority) }

    val nameRequester = remember { FocusRequester() }
    val targetRequester = remember { FocusRequester() }
    val currentRequester = remember { FocusRequester() }
    val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    val calendar = Calendar.getInstance().apply { timeInMillis = targetDate }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (initial.id.isEmpty()) "Create Goal" else "Edit Goal",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(20.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    label = { Text("Goal Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { targetRequester.requestFocus() }),
                    isError = name.isBlank(),
                    supportingText = if (name.isBlank()) {
                        { Text("Goal name is required") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameRequester),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    )
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = targetAmount,
                    onValueChange = { if (it.matches(Regex("""^\d*\.?\d{0,2}$"""))) targetAmount = it },
                    label = { Text("Target Amount") },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { currentRequester.requestFocus() }),
                    singleLine = true,
                    isError = targetAmount.isNotBlank() && (targetAmount.toDoubleOrNull()?.let { it <= 0 } ?: true),
                    supportingText = if (targetAmount.isNotBlank() && (targetAmount.toDoubleOrNull()?.let { it <= 0 } == true)) {
                        { Text("Enter valid amount > 0") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(targetRequester),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    )
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = currentAmount,
                    onValueChange = { if (it.matches(Regex("""^\d*\.?\d{0,2}$"""))) currentAmount = it },
                    label = { Text("Current Saved (optional)") },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus() }),
                    singleLine = true,
                    isError = currentAmount.isNotBlank() && currentAmount.toDoubleOrNull()?.let {
                        it > (targetAmount.toDoubleOrNull() ?: 0.0)
                    } ?: false,
                    supportingText = if (currentAmount.isNotBlank() && currentAmount.toDoubleOrNull()?.let {
                            it > (targetAmount.toDoubleOrNull() ?: 0.0)
                        } == true) {
                        { Text("Cannot exceed target amount") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(currentRequester),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    )
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = if (targetDate > 0) dateFormat.format(Date(targetDate)) else "Select future date",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Date") },
                    trailingIcon = {
                        IconButton(onClick = {
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    calendar.set(y, m, d)
                                    if (calendar.timeInMillis > System.currentTimeMillis()) {
                                        targetDate = calendar.timeInMillis
                                    } else {
                                        Toast.makeText(context, "Please select a future date", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            ).apply {
                                datePicker.minDate = System.currentTimeMillis() + 24 * 60 * 60 * 1000
                            }.show()
                        }) {
                            Icon(Icons.Filled.DateRange, "Date")
                        }
                    },
                    isError = targetDate <= System.currentTimeMillis(),
                    supportingText = if (targetDate <= System.currentTimeMillis()) {
                        { Text("Must be a future date") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = walletColor,
                        focusedLabelColor = walletColor
                    )
                )
                Spacer(Modifier.height(12.dp))

                val selectedCat = goalCategories.find { it.name == initial.category } ?: goalCategories[0]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCategoryClick() },
                    shape = RoundedCornerShape(12.dp)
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
                                    .background(selectedCat.color.copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    selectedCat.icon,
                                    contentDescription = null,
                                    tint = selectedCat.color,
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
                                    selectedCat.name,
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
                Spacer(Modifier.height(12.dp))

                var expandedPriority by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = expandedPriority,
                    onExpandedChange = { expandedPriority = !expandedPriority }
                ) {
                    OutlinedTextField(
                        value = priority,
                        onValueChange = { },
                        readOnly = true,
                        label = { Text("Priority") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedPriority)
                        },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = walletColor,
                            focusedLabelColor = walletColor
                        )
                    )
                    ExposedDropdownMenu(
                        expanded = expandedPriority,
                        onDismissRequest = { expandedPriority = false }
                    ) {
                        listOf("Low", "Medium", "High").forEach { selectionOption ->
                            DropdownMenuItem(
                                text = { Text(selectionOption) },
                                onClick = {
                                    priority = selectionOption
                                    expandedPriority = false
                                }
                            )
                        }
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
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val target = targetAmount.toDoubleOrNull() ?: 0.0
                            val current = currentAmount.toDoubleOrNull() ?: 0.0
                            if (name.isBlank()) {
                                Toast.makeText(context, "Enter goal name", Toast.LENGTH_SHORT).show()
                            } else if (target <= 0) {
                                Toast.makeText(context, "Enter valid target amount", Toast.LENGTH_SHORT).show()
                            } else if (current > target) {
                                Toast.makeText(context, "Current saved cannot exceed target", Toast.LENGTH_SHORT).show()
                            } else if (targetDate <= System.currentTimeMillis()) {
                                Toast.makeText(context, "Select a future date", Toast.LENGTH_SHORT).show()
                            } else {
                                onSave(
                                    initial.copy(
                                        name = name,
                                        category = initial.category,
                                        targetAmount = target,
                                        currentAmount = current,
                                        targetDate = targetDate,
                                        priority = priority
                                    )
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = name.isNotBlank() &&
                                targetAmount.toDoubleOrNull()?.let { it > 0 } == true &&
                                targetDate > System.currentTimeMillis() &&
                                (currentAmount.toDoubleOrNull() ?: 0.0) <= (targetAmount.toDoubleOrNull() ?: 0.0),
                        colors = ButtonDefaults.buttonColors(containerColor = walletColor)
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }

    if (showCategoryPicker) {
        CategoryPickerDialog(
            selectedCategory = initial.category,
            walletColor = walletColor,
            onCategorySelected = onCategorySelected,
            onDismiss = onCategoryDismiss
        )
    }
}

@Composable
fun AddContributionDialog(
    goal: Goal,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var amount by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(0.9f)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    "Add Money to ${goal.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = { if (it.matches(Regex("""^\d{0,8}(\.\d{0,2})?$"""))) amount = it },
                    label = { Text("Amount") },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            val amt = amount.toDoubleOrNull() ?: 0.0
                            if (amt > 0) onSave(amt)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = amount.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) <= 0,
                    supportingText = if (amount.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) <= 0) {
                        { Text("Amount must be greater than 0") }
                    } else null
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
                            val amt = amount.toDoubleOrNull() ?: 0.0
                            if (amt > 0) {
                                onSave(amt)
                            } else {
                                Toast.makeText(context, "Enter valid amount > 0", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = amount.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0
                    ) {
                        Text(
                            if (amount.isNotBlank()) "Add $currency$amount" else "Add",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryPickerDialog(
    selectedCategory: String,
    walletColor: Color,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f),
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
                Spacer(modifier = Modifier.height(24.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.heightIn(max = 400.dp)
                ) {
                    items(goalCategories.chunked(3)) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { category ->
                                val isSelected = category.name == selectedCategory
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onCategorySelected(category.name) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected)
                                            category.color.copy(alpha = 0.1f)
                                        else
                                            MaterialTheme.colorScheme.surface
                                    ),
                                    elevation = CardDefaults.cardElevation(
                                        defaultElevation = if (isSelected) 4.dp else 1.dp
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .background(
                                                    category.color.copy(
                                                        alpha = if (isSelected) 0.2f else 0.12f
                                                    ),
                                                    CircleShape
                                                )
                                                .then(if (isSelected) Modifier.scale(1.1f) else Modifier),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                category.icon,
                                                contentDescription = null,
                                                tint = category.color,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            category.name,
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected)
                                                category.color
                                            else
                                                MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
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

@Composable
fun EditOverallGoalDialog(
    currentSaved: Double,
    totalTarget: Double,
    currency: String,
    walletColor: Color,
    onDismiss: () -> Unit
) {
    val progress = if (totalTarget > 0) (currentSaved / totalTarget).coerceAtMost(1.0) else 0.0

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(0.9f)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.Flag,
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .background(walletColor.copy(alpha = 0.1f), CircleShape)
                        .padding(10.dp),
                    tint = walletColor
                )
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    "Overall Progress",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Your savings across all goals",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        formatCurrency(currentSaved, currency),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = walletColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "/ ${formatCurrency(totalTarget, currency)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))

                LinearProgressIndicator(
                    progress = progress.toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = when {
                        progress >= 1.0 -> Color(0xFF4CAF50)
                        progress >= 0.7 -> Color(0xFFFFA726)
                        else -> walletColor
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    "${(progress * 100).toInt()}% complete",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = walletColor
                )
                Spacer(modifier = Modifier.height(24.dp))

                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}