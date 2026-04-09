package com.kishan.trackeasy.goals

import com.kishan.trackeasy.analytics.AnalyticsActivity
import com.kishan.trackeasy.budget.BudgetActivity
import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.profile.ProfileActivity

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kishan.trackeasy.data.CategoryRepository
import com.kishan.trackeasy.viewmodel.CategoryViewModel
import com.kishan.trackeasy.viewmodel.CategoryViewModelFactory
import com.kishan.trackeasy.models.Category
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.core.graphics.toColorInt
import androidx.work.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.DailyNotificationWorker
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.ui.components.AppNavigationBar
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await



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

// Goal Status Enum
enum class GoalStatus {
        ACTIVE, // On track - not complete and not overdue
        OVERDUE, // Past deadline but not complete
        COMPLETE // Target amount reached
}

/* ---------------- ACTIVITY ---------------- */
class GoalsActivity : ComponentActivity() {
        private val themeViewModel: ThemeViewModel by viewModels()

        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)

                themeViewModel.loadThemeFromFirestore()
                setContent {
                        val themeMode by themeViewModel.themeMode.collectAsState()
                        TrackEasyTheme(themeMode = themeMode) { AppContentMain(themeViewModel) }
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

                val data =
                        workDataOf(
                                "goalId" to goalId,
                                "goalName" to goalName,
                                "daysBefore" to daysBefore.toInt()
                        )

                val request =
                        OneTimeWorkRequestBuilder<GoalReminderWorker>()
                                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                                .setInputData(data)
                                .addTag("goal_$goalId")
                                .addTag(
                                        "goal_owner_${FirebaseAuth.getInstance().currentUser?.uid ?: "unknown"}"
                                )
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

                        val title =
                                when (daysBefore) {
                                        0 -> "Today: \"$goalName\" target"
                                        1 -> "1 day left for \"$goalName\""
                                        else -> "$daysBefore days left for \"$goalName\""
                                }

                        val message =
                                when (daysBefore) {
                                        0 ->
                                                "Target date for \"$goalName\" is today. Tap to add contribution or extend the target."
                                        else ->
                                                "$daysBefore days left for \"$goalName\" — don't forget to add to your savings."
                                }

                        NotificationDispatcher.dispatch(
                                context = applicationContext,
                                notification =
                                        AppNotification.GoalAlert(
                                                title = title,
                                                message = message,
                                                goalId = goalId
                                        )
                        )

                        Result.success()
                } catch (e: Exception) {
                        android.util.Log.e("GoalReminderWorker", "Error sending Goal Alert", e)
                        Result.retry()
                }
        }
}

/* ---------------- UTILITY FUNCTIONS ---------------- */
private fun formatCurrency2(amount: Double, currency: String): String {
        return if (amount % 1.0 < 0.001) {
                "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmountNoDecimals(amount)}"
        } else {
                "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(amount)}"
        }
}

// Helper function to determine goal status - FIX FOR UI BUG
private fun getGoalStatus(goal: Goal): GoalStatus {
        val progress =
                if (goal.targetAmount > 0) {
                        goal.currentAmount / goal.targetAmount
                } else 0.0

        // First check if complete (this takes priority over date)
        if (progress >= 1.0) {
                return GoalStatus.COMPLETE
        }

        // Then check if overdue
        val isOverdue = goal.targetDate > 0 && goal.targetDate < System.currentTimeMillis()
        if (isOverdue) {
                return GoalStatus.OVERDUE
        }

        // Otherwise it's active
        return GoalStatus.ACTIVE
}

// Helper function to categorize goals
private fun categorizeGoals(goals: List<Goal>): Map<GoalStatus, List<Goal>> {
        return goals.groupBy { getGoalStatus(it) }
}

/* ---------------- GOAL SCREEN - MAIN UI WITH SECTIONS ---------------- */
@OptIn(
        ExperimentalMaterial3Api::class,
        androidx.compose.foundation.ExperimentalFoundationApi::class
)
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
        var userType by remember { mutableStateOf("normal") }

        val goalsRef = db.collection("users").document(uid).collection("goals")
        val contributionsRef = db.collection("users").document(uid).collection("contributions")

        // Categorized goals
        val categorizedGoals = remember(goals) { categorizeGoals(goals) }
        val activeGoals = categorizedGoals[GoalStatus.ACTIVE] ?: emptyList()
        val overdueGoals = categorizedGoals[GoalStatus.OVERDUE] ?: emptyList()
        val completedGoals = categorizedGoals[GoalStatus.COMPLETE] ?: emptyList()

        LaunchedEffect(uid) {
                if (uid != null) {
                        db.collection("users").document(uid).addSnapshotListener { snap, _ ->
                                if (snap != null && snap.exists()) {
                                        userType = snap.getString("userType") ?: "normal"
                                }
                        }
                }
        }

        val repository = remember { CategoryRepository() }
        val factory = remember(uid, userType) { CategoryViewModelFactory(repository, uid, userType) }
        val categoryViewModel: CategoryViewModel = viewModel(factory = factory)
        val goalCategories by categoryViewModel.goalCategories.collectAsStateWithLifecycle(initialValue = emptyList())

        // Firebase listeners
        LaunchedEffect(uid) {
                goalsRef.whereEqualTo("ownerId", uid).addSnapshotListener { snap, e ->
                        if (e != null) {
                                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT)
                                        .show()
                                isLoading = false
                                return@addSnapshotListener
                        }

                        val list =
                                snap?.documents
                                        ?.mapNotNull { doc ->
                                                Goal(
                                                        id = doc.id,
                                                        name = doc.getString("name") ?: "",
                                                        category = doc.getString("category")
                                                                        ?: "Custom",
                                                        targetAmount = doc.getDouble("targetAmount")
                                                                        ?: 0.0,
                                                        currentAmount = 0.0,
                                                        targetDate = doc.getLong("targetDate")
                                                                        ?: 0L,
                                                        priority = doc.getString("priority")
                                                                        ?: "Medium",
                                                        createdAt = doc.getLong("createdAt")
                                                                        ?: System.currentTimeMillis()
                                                )
                                        }
                                        ?.sortedByDescending { it.createdAt }
                                        ?: emptyList()

                        goals = list
                        totalTarget = list.sumOf { it.targetAmount }
                        isLoading = false
                }

                contributionsRef.whereEqualTo("ownerId", uid).addSnapshotListener { snap, _ ->
                        val sumMap = mutableMapOf<String, Double>()

                        snap?.documents?.forEach { doc ->
                                val goalId = doc.getString("goalId") ?: return@forEach
                                val amt = doc.getDouble("amount") ?: 0.0
                                sumMap[goalId] = (sumMap[goalId] ?: 0.0) + amt
                        }

                        goals = goals.map { it.copy(currentAmount = sumMap[it.id] ?: 0.0) }
                        // Cap each goal's contribution at its target so over-saved amounts don't
                        // inflate overall progress
                        totalSaved = goals.sumOf { minOf(it.currentAmount, it.targetAmount) }
                }
        }

        Scaffold(
                topBar = {
                        CenterAlignedTopAppBar(
                                title = {
                                        Text(
                                                "Goal Tracker",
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
                                                                        goalsRef.whereEqualTo(
                                                                                        "ownerId",
                                                                                        uid
                                                                                )
                                                                                .get()
                                                                                .await()
                                                                                .documents
                                                                                .forEach {
                                                                                        it.reference
                                                                                                .delete()
                                                                                }
                                                                        contributionsRef
                                                                                .whereEqualTo(
                                                                                        "ownerId",
                                                                                        uid
                                                                                )
                                                                                .get()
                                                                                .await()
                                                                                .documents
                                                                                .forEach {
                                                                                        it.reference
                                                                                                .delete()
                                                                                }
                                                                        WorkManager.getInstance(
                                                                                        context
                                                                                )
                                                                                .cancelAllWorkByTag(
                                                                                        "goal_owner_$uid"
                                                                                )
                                                                        Toast.makeText(
                                                                                        context,
                                                                                        "All goals cleared",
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
                                selectedItem = "Goals",
                                onItemSelected = { route ->
                                        when (route) {
                                                "Home" ->
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        MainActivity::class.java
                                                                )
                                                        )
                                                "Budget" ->
                                                        context.startActivity(
                                                                Intent(
                                                                        context,
                                                                        BudgetActivity::class.java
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
                                onAddClick = { editGoal = Goal(category = "Vacation") }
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
                                                        "Loading goals...",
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

                                        /* ---------------- OVERALL PROGRESS CARD ---------------- */
                                        item {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                OverallProgressCard(
                                                        totalSaved = totalSaved,
                                                        totalTarget = totalTarget,
                                                        goalsCount = goals.size,
                                                        currency = currency,
                                                        walletColor = walletColor,
                                                        onViewDetails = { showOverallDialog = true }
                                                )
                                        }

                                        /* ---------------- ADD GOAL BUTTON CARD ---------------- */
                                        item {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                AddGoalButtonCard(
                                                        goalsCount = goals.size,
                                                        walletColor = walletColor,
                                                        onAddGoal = {
                                                                editGoal =
                                                                        Goal(category = "Vacation")
                                                        }
                                                )
                                        }

                                        /* ---------------- EMPTY STATE ---------------- */
                                        if (goals.isEmpty()) {
                                                item {
                                                        EmptyGoalsState(
                                                                walletColor = walletColor,
                                                                onCreateGoal = {
                                                                        editGoal =
                                                                                Goal(
                                                                                        category =
                                                                                                "Vacation"
                                                                                )
                                                                }
                                                        )
                                                }
                                        } else {
                                                /* ---------------- ACTIVE GOALS SECTION ---------------- */
                                                if (activeGoals.isNotEmpty()) {
                                                        item {
                                                                GoalSectionHeader(
                                                                        title = "Active Goals",
                                                                        count = activeGoals.size,
                                                                        icon =
                                                                                Icons.AutoMirrored
                                                                                        .Filled
                                                                                        .TrendingUp,
                                                                        color = walletColor
                                                                )
                                                        }

                                                        itemsIndexed(
                                                                activeGoals,
                                                                key = { _, it -> it.id }
                                                        ) { index, goal ->
                                                                val progress =
                                                                        if (goal.targetAmount > 0) {
                                                                                (goal.currentAmount /
                                                                                                goal.targetAmount)
                                                                                        .coerceAtMost(
                                                                                                1.0
                                                                                        )
                                                                        } else 0.0

                                                                // Staggered entry animation
                                                                val animVisible = remember {
                                                                        mutableStateOf(false)
                                                                }
                                                                LaunchedEffect(goal.id) {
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
                                                                        EnhancedGoalCard(
                                                                                goalCategories = goalCategories,
                                                                                goal = goal,
                                                                                progress = progress,
                                                                                currency = currency,
                                                                                walletColor =
                                                                                        walletColor,
                                                                                status =
                                                                                        GoalStatus
                                                                                                .ACTIVE,
                                                                                modifier =
                                                                                        Modifier.animateItemPlacement(),
                                                                                onClick = {
                                                                                        editGoal =
                                                                                                goal
                                                                                },
                                                                                onDelete = {
                                                                                        goalToDelete =
                                                                                                goal
                                                                                },
                                                                                onAddContribution = {
                                                                                        selectedGoalForContribution =
                                                                                                goal
                                                                                        showAddContribution =
                                                                                                true
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                }

                                                /* ---------------- OVERDUE GOALS SECTION ---------------- */
                                                if (overdueGoals.isNotEmpty()) {
                                                        item {
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                )
                                                                GoalSectionHeader(
                                                                        title = "Overdue Goals",
                                                                        count = overdueGoals.size,
                                                                        icon = Icons.Filled.Warning,
                                                                        color = Color(0xFFFF9800)
                                                                )
                                                        }

                                                        itemsIndexed(
                                                                overdueGoals,
                                                                key = { _, it -> it.id }
                                                        ) { index, goal ->
                                                                val progress =
                                                                        if (goal.targetAmount > 0) {
                                                                                (goal.currentAmount /
                                                                                                goal.targetAmount)
                                                                                        .coerceAtMost(
                                                                                                1.0
                                                                                        )
                                                                        } else 0.0

                                                                val animVisible = remember {
                                                                        mutableStateOf(false)
                                                                }
                                                                LaunchedEffect(goal.id) {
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
                                                                        EnhancedGoalCard(
                                                                                goalCategories = goalCategories,
                                                                                goal = goal,
                                                                                progress = progress,
                                                                                currency = currency,
                                                                                walletColor =
                                                                                        walletColor,
                                                                                status =
                                                                                        GoalStatus
                                                                                                .OVERDUE,
                                                                                modifier =
                                                                                        Modifier.animateItemPlacement(),
                                                                                onClick = {
                                                                                        editGoal =
                                                                                                goal
                                                                                },
                                                                                onDelete = {
                                                                                        goalToDelete =
                                                                                                goal
                                                                                },
                                                                                onAddContribution = {
                                                                                        selectedGoalForContribution =
                                                                                                goal
                                                                                        showAddContribution =
                                                                                                true
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                }

                                                /* ---------------- COMPLETED GOALS SECTION ---------------- */
                                                if (completedGoals.isNotEmpty()) {
                                                        item {
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                )
                                                                GoalSectionHeader(
                                                                        title = "Completed Goals",
                                                                        count = completedGoals.size,
                                                                        icon =
                                                                                Icons.Filled
                                                                                        .CheckCircle,
                                                                        color = Color(0xFF4CAF50)
                                                                )
                                                        }

                                                        itemsIndexed(
                                                                completedGoals,
                                                                key = { _, it -> it.id }
                                                        ) { index, goal ->
                                                                val progress =
                                                                        if (goal.targetAmount > 0) {
                                                                                (goal.currentAmount /
                                                                                                goal.targetAmount)
                                                                                        .coerceAtMost(
                                                                                                1.0
                                                                                        )
                                                                        } else 0.0

                                                                val animVisible = remember {
                                                                        mutableStateOf(false)
                                                                }
                                                                LaunchedEffect(goal.id) {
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
                                                                        EnhancedGoalCard(
                                                                                goalCategories = goalCategories,
                                                                                goal = goal,
                                                                                progress = progress,
                                                                                currency = currency,
                                                                                walletColor =
                                                                                        walletColor,
                                                                                status =
                                                                                        GoalStatus
                                                                                                .COMPLETE,
                                                                                modifier =
                                                                                        Modifier.animateItemPlacement(),
                                                                                onClick = {
                                                                                        editGoal =
                                                                                                goal
                                                                                },
                                                                                onDelete = {
                                                                                        goalToDelete =
                                                                                                goal
                                                                                },
                                                                                onAddContribution = {
                                                                                        selectedGoalForContribution =
                                                                                                goal
                                                                                        showAddContribution =
                                                                                                true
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
        HandleDialogs(
                goalCategories = goalCategories,
                editGoal = editGoal,
                goalToDelete = goalToDelete,
                showOverallDialog = showOverallDialog,
                showAddContribution = showAddContribution,
                selectedGoalForContribution = selectedGoalForContribution,
                showCategoryPicker = showCategoryPicker,
                currency = currency,
                walletColor = walletColor,
                totalSaved = totalSaved,
                totalTarget = totalTarget,
                onEditGoalDismiss = {
                        editGoal = null
                        showCategoryPicker = false
                },
                onGoalToDeleteDismiss = { goalToDelete = null },
                onOverallDialogDismiss = { showOverallDialog = false },
                onAddContributionDismiss = {
                        showAddContribution = false
                        selectedGoalForContribution = null
                },
                onCategoryPickerDismiss = { showCategoryPicker = false },
                onCategoryClick = { showCategoryPicker = true },
                onCategorySelected = { cat ->
                        editGoal = editGoal?.copy(category = cat)
                        showCategoryPicker = false
                },
                onSaveGoal = { updated ->
                        scope.launch {
                                try {
                                        val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                                        if (currentUid == null) {
                                                Toast.makeText(
                                                                context,
                                                                "Not signed in",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                                return@launch
                                        }

                                        val data =
                                                hashMapOf(
                                                        "name" to updated.name,
                                                        "category" to updated.category,
                                                        "targetAmount" to updated.targetAmount,
                                                        "targetDate" to updated.targetDate,
                                                        "priority" to updated.priority,
                                                        "ownerId" to currentUid,
                                                        "createdAt" to
                                                                (if (updated.id.isEmpty())
                                                                        System.currentTimeMillis()
                                                                else updated.createdAt)
                                                )

                                        val ref =
                                                if (updated.id.isEmpty()) {
                                                        goalsRef.document()
                                                } else {
                                                        goalsRef.document(updated.id)
                                                }

                                        ref.set(data).await()

                                        if (updated.id.isEmpty() && updated.currentAmount > 0) {
                                                val contributionData =
                                                        hashMapOf(
                                                                "goalId" to ref.id,
                                                                "amount" to updated.currentAmount,
                                                                "date" to
                                                                        System.currentTimeMillis(),
                                                                "note" to "Initial savings",
                                                                "ownerId" to currentUid
                                                        )
                                                contributionsRef.add(contributionData).await()
                                        }

                                        scheduleGoalDeadlineReminders(
                                                context.applicationContext,
                                                ref.id,
                                                updated.name,
                                                updated.targetDate
                                        )
                                        DailyNotificationWorker.triggerImmediateChecks(context)
                                        Toast.makeText(context, "Goal saved!", Toast.LENGTH_SHORT)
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
                        editGoal = null
                        showCategoryPicker = false
                },
                onDeleteGoal = { goal ->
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
                                                Toast.makeText(
                                                                context,
                                                                "Goal deleted",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        } else {
                                                Toast.makeText(
                                                                context,
                                                                "Not authorized",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        }
                                } catch (e: Exception) {
                                        Toast.makeText(
                                                        context,
                                                        "Failed: ${e.message}",
                                                        Toast.LENGTH_SHORT
                                                )
                                                .show()
                                }
                        }
                        goalToDelete = null
                },
                onSaveContribution = { amount ->
                        scope.launch {
                                try {
                                        val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                                        if (currentUid == null) {
                                                Toast.makeText(
                                                                context,
                                                                "Not signed in",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                                return@launch
                                        }

                                        val goalDoc =
                                                goalsRef.document(selectedGoalForContribution!!.id)
                                                        .get()
                                                        .await()
                                        if (!goalDoc.exists() ||
                                                        goalDoc.getString("ownerId") != currentUid
                                        ) {
                                                Toast.makeText(
                                                                context,
                                                                "Goal not found",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                                return@launch
                                        }

                                        val contributionData =
                                                hashMapOf(
                                                        "goalId" to
                                                                selectedGoalForContribution!!.id,
                                                        "amount" to amount,
                                                        "date" to System.currentTimeMillis(),
                                                        "note" to "Added manually",
                                                        "ownerId" to currentUid
                                                )
                                        contributionsRef.add(contributionData).await()
                                        DailyNotificationWorker.triggerImmediateChecks(context)
                                        Toast.makeText(
                                                        context,
                                                        "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(amount)} added!",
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
                                showAddContribution = false
                                selectedGoalForContribution = null
                        }
                }
        )
}

/* ---------------- UI COMPONENTS ---------------- */

@Composable
fun OverallProgressCard(
        totalSaved: Double,
        totalTarget: Double,
        goalsCount: Int,
        currency: String,
        walletColor: Color,
        onViewDetails: () -> Unit
) {
        val progress = if (totalTarget > 0) (totalSaved / totalTarget).coerceAtMost(1.0) else 0.0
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
                        label = "progressAnim"
                )

        // Glow pulse animation
        val infiniteTransition = rememberInfiniteTransition(label = "glowPulse")
        val glowAlpha by
                infiniteTransition.animateFloat(
                        initialValue = 0.15f,
                        targetValue = 0.35f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation = tween(2000, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                ),
                        label = "glowAlpha"
                )

        val progressColor =
                when {
                        progress >= 1.0 -> Color(0xFF4CAF50)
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
                                                                Icons.AutoMirrored.Filled
                                                                        .TrendingUp,
                                                                contentDescription = null,
                                                                tint = walletColor,
                                                                modifier = Modifier.size(24.dp)
                                                        )
                                                }
                                                Column {
                                                        Text(
                                                                "Overall Progress",
                                                                fontWeight = FontWeight.ExtraBold,
                                                                fontSize = 19.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurface
                                                        )
                                                        Text(
                                                                "$goalsCount ${if (goalsCount == 1) "goal" else "goals"}",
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
                                                                if (progress >= 1.0) "Done!"
                                                                else "saved",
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
                                                // Total Saved
                                                Text(
                                                        "Total Saved",
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                        formatCurrency2(totalSaved, currency),
                                                        fontSize = 22.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = walletColor,
                                                        letterSpacing = (-0.5).sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(12.dp))

                                                // Target
                                                Text(
                                                        "Target",
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                        formatCurrency2(totalTarget, currency),
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(12.dp))

                                                // Remaining
                                                val remaining =
                                                        (totalTarget - totalSaved).coerceAtLeast(
                                                                0.0
                                                        )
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
                                                                                        if (remaining >
                                                                                                        0
                                                                                        )
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .error
                                                                                        else
                                                                                                Color(
                                                                                                        0xFF4CAF50
                                                                                                ),
                                                                                        CircleShape
                                                                                )
                                                        )
                                                        Text(
                                                                "${formatCurrency2(remaining, currency)} left",
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color =
                                                                        if (remaining > 0)
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .error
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
fun AddGoalButtonCard(goalsCount: Int, walletColor: Color, onAddGoal: () -> Unit) {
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
                                                Icons.Filled.Flag,
                                                contentDescription = null,
                                                tint = walletColor,
                                                modifier = Modifier.size(24.dp)
                                        )
                                }

                                Column {
                                        Text(
                                                "My Goals",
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
                                                                                if (goalsCount == 0)
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                                else walletColor,
                                                                                CircleShape
                                                                        )
                                                )
                                                Text(
                                                        "$goalsCount ${if (goalsCount == 1) "goal" else "goals"}",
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
                                onClick = onAddGoal,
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
                                Text("Add Goal", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                }
        }
}

@Composable
fun GoalSectionHeader(title: String, count: Int, icon: ImageVector, color: Color) {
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
                                        "$count ${if (count == 1) "goal" else "goals"}",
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
fun EmptyGoalsState(walletColor: Color, onCreateGoal: () -> Unit) {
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
                                        Icons.Filled.Flag,
                                        contentDescription = null,
                                        modifier = Modifier.size(50.dp),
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

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                                onClick = onCreateGoal,
                                modifier = Modifier.fillMaxWidth(0.75f).height(48.dp),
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
                                        "Create Your First Goal",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                        }
                }
        }
}

/* ---------------- ENHANCED GOAL CARD WITH STATUS ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedGoalCard(
        goalCategories: List<Category>,
        goal: Goal,
        progress: Double,
        currency: String,
        walletColor: Color,
        status: GoalStatus,
        modifier: Modifier = Modifier,
        onClick: () -> Unit,
        onDelete: () -> Unit,
        onAddContribution: () -> Unit
) {
        val category = goalCategories.find { it.name == goal.category } ?: goalCategories.firstOrNull() ?: Category(name = goal.category, color = "#9E9E9E", type = "goal")
        var showMenu by remember { mutableStateOf(false) }

        val baseColor = try {
            android.graphics.Color.parseColor(category.color).let { Color(it) }
        } catch (e: Exception) { Color.Gray }

        // Calculate days left
        val cal = Calendar.getInstance().apply { timeInMillis = goal.targetDate }
        val today = Calendar.getInstance()
        val daysLeft =
                if (goal.targetDate > 0) {
                        ((cal.timeInMillis - today.timeInMillis) / (24 * 60 * 60 * 1000)).toInt()
                } else Int.MAX_VALUE

        // Status badge color and text
        val (statusColor, statusText, statusIcon) =
                when (status) {
                        GoalStatus.COMPLETE ->
                                Triple(Color(0xFF4CAF50), "Completed", Icons.Filled.CheckCircle)
                        GoalStatus.OVERDUE ->
                                Triple(Color(0xFFFF5252), "Overdue", Icons.Filled.Warning)
                        GoalStatus.ACTIVE ->
                                Triple(
                                        baseColor,
                                        "On Track",
                                        Icons.AutoMirrored.Filled.TrendingUp
                                )
                }

        // Animated progress bar fill
        val animatedProgressFill by
                animateFloatAsState(
                        targetValue = progress.toFloat().coerceIn(0f, 1f),
                        animationSpec =
                                spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessLow
                                ),
                        label = "goalProgressFill"
                )

        // Subtle shadow pulse for active goals
        val cardElevation =
                if (status == GoalStatus.ACTIVE) {
                        val infiniteTransition = rememberInfiniteTransition(label = "activePulse")
                        val pulse by
                                infiniteTransition.animateFloat(
                                        initialValue = 2f,
                                        targetValue = 6f,
                                        animationSpec =
                                                infiniteRepeatable(
                                                        animation =
                                                                tween(
                                                                        2500,
                                                                        easing = FastOutSlowInEasing
                                                                ),
                                                        repeatMode = RepeatMode.Reverse
                                                ),
                                        label = "shadowPulse"
                                )
                        pulse.dp
                } else 3.dp

        Card(
                modifier =
                        modifier.fillMaxWidth()
                                .animateContentSize()
                                .shadow(
                                        elevation = cardElevation,
                                        shape = RoundedCornerShape(20.dp),
                                        spotColor = baseColor.copy(alpha = 0.2f)
                                ),
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
                Column {
                        // Header Section
                        Box(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .background(
                                                        brush =
                                                                Brush.horizontalGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        baseColor
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.12f
                                                                                                ),
                                                                                        baseColor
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
                                                                                                        baseColor
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.25f
                                                                                                                ),
                                                                                                        baseColor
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
                                                        text = category.name.firstOrNull()?.uppercase() ?: "?",
                                                        fontSize = 20.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = baseColor
                                                )
                                        }

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                        text = goal.name,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 17.sp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(4.dp))

                                                Row(
                                                        verticalAlignment =
                                                                Alignment.CenterVertically,
                                                        horizontalArrangement =
                                                                Arrangement.spacedBy(8.dp)
                                                ) {
                                                        Text(
                                                                text = goal.category,
                                                                fontSize = 12.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                        )

                                                        Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color =
                                                                        when (goal.priority) {
                                                                                "High" ->
                                                                                        Color(
                                                                                                        0xFFFF5252
                                                                                                )
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.15f
                                                                                                )
                                                                                "Medium" ->
                                                                                        Color(
                                                                                                        0xFFFFA726
                                                                                                )
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.15f
                                                                                                )
                                                                                else ->
                                                                                        Color(
                                                                                                        0xFF66BB6A
                                                                                                )
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.15f
                                                                                                )
                                                                        }
                                                        ) {
                                                                Text(
                                                                        text = goal.priority,
                                                                        fontSize = 10.sp,
                                                                        fontWeight =
                                                                                FontWeight.Bold,
                                                                        color =
                                                                                when (goal.priority
                                                                                ) {
                                                                                        "High" ->
                                                                                                Color(
                                                                                                        0xFFFF5252
                                                                                                )
                                                                                        "Medium" ->
                                                                                                Color(
                                                                                                        0xFFFFA726
                                                                                                )
                                                                                        else ->
                                                                                                Color(
                                                                                                        0xFF66BB6A
                                                                                                )
                                                                                },
                                                                        modifier =
                                                                                Modifier.padding(
                                                                                        horizontal =
                                                                                                8.dp,
                                                                                        vertical =
                                                                                                3.dp
                                                                                )
                                                                )
                                                        }
                                                }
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
                                                                text = { Text("Edit Goal") },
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
                                                                text = { Text("Add Money") },
                                                                onClick = {
                                                                        showMenu = false
                                                                        onAddContribution()
                                                                },
                                                                leadingIcon = {
                                                                        Icon(
                                                                                Icons.Filled.Add,
                                                                                null,
                                                                                tint =
                                                                                        Color(
                                                                                                0xFF4CAF50
                                                                                        )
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

                        // Progress Section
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
                                                                        baseColor.copy(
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
                                                                        Icons.Filled
                                                                                .AccountBalanceWallet,
                                                                        null,
                                                                        tint = baseColor,
                                                                        modifier =
                                                                                Modifier.size(14.dp)
                                                                )
                                                                Text(
                                                                        "Saved",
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
                                                                formatCurrency2(
                                                                        goal.currentAmount,
                                                                        currency
                                                                ),
                                                                fontSize = 15.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = baseColor,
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
                                                                        Icons.Filled.Flag,
                                                                        null,
                                                                        tint =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant,
                                                                        modifier =
                                                                                Modifier.size(14.dp)
                                                                )
                                                                Text(
                                                                        "Target",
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
                                                                formatCurrency2(
                                                                        goal.targetAmount,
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
                                                        "${(progress * 100).toInt()}% Complete",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color =
                                                                if (progress >= 1.0)
                                                                        Color(0xFF4CAF50)
                                                                else
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                )

                                                // Status Badge - FIXED: Shows correct status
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
                                                                                animatedProgressFill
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
                                                                                                                GoalStatus
                                                                                                                        .COMPLETE ->
                                                                                                                        listOf(
                                                                                                                                Color(
                                                                                                                                        0xFF4CAF50
                                                                                                                                ),
                                                                                                                                Color(
                                                                                                                                        0xFF66BB6A
                                                                                                                                )
                                                                                                                        )
                                                                                                                GoalStatus
                                                                                                                        .OVERDUE ->
                                                                                                                        listOf(
                                                                                                                                Color(
                                                                                                                                        0xFFFF5252
                                                                                                                                ),
                                                                                                                                Color(
                                                                                                                                        0xFFFF6B6B
                                                                                                                                )
                                                                                                                        )
                                                                                                                GoalStatus
                                                                                                                        .ACTIVE ->
                                                                                                                        listOf(
                                                                                                                                baseColor,
                                                                                                                                baseColor
                                                                                                                                        .copy(
                                                                                                                                                alpha =
                                                                                                                                                        0.8f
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
                                                        formatCurrency2(
                                                                (goal.targetAmount -
                                                                                goal.currentAmount)
                                                                        .coerceAtLeast(0.0),
                                                                currency
                                                        ),
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color =
                                                                if (progress >= 1.0)
                                                                        Color(0xFF4CAF50)
                                                                else
                                                                        MaterialTheme.colorScheme
                                                                                .error,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                        }

                                        if (status != GoalStatus.COMPLETE &&
                                                        daysLeft != Int.MAX_VALUE
                                        ) {
                                                Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                                "Days Left",
                                                                fontSize = 11.sp,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                        Text(
                                                                if (daysLeft > 0) "$daysLeft days"
                                                                else "Expired",
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        when {
                                                                                daysLeft > 7 ->
                                                                                        Color(
                                                                                                0xFF4CAF50
                                                                                        )
                                                                                daysLeft > 0 ->
                                                                                        Color(
                                                                                                0xFFFFA726
                                                                                        )
                                                                                else ->
                                                                                        Color(
                                                                                                0xFFFF5252
                                                                                        )
                                                                        }
                                                        )
                                                }
                                        }
                                }
                        }
                }
        }
}

@Composable
fun HandleDialogs(
        goalCategories: List<Category>,
        editGoal: Goal?,
        goalToDelete: Goal?,
        showOverallDialog: Boolean,
        showAddContribution: Boolean,
        selectedGoalForContribution: Goal?,
        showCategoryPicker: Boolean,
        currency: String,
        walletColor: Color,
        totalSaved: Double,
        totalTarget: Double,
        onEditGoalDismiss: () -> Unit,
        onGoalToDeleteDismiss: () -> Unit,
        onOverallDialogDismiss: () -> Unit,
        onAddContributionDismiss: () -> Unit,
        onCategoryPickerDismiss: () -> Unit,
        onCategoryClick: () -> Unit,
        onCategorySelected: (String) -> Unit,
        onSaveGoal: (Goal) -> Unit,
        onDeleteGoal: (Goal) -> Unit,
        onSaveContribution: (Double) -> Unit
) {
        goalToDelete?.let { goal ->
                AlertDialog(
                        onDismissRequest = onGoalToDeleteDismiss,
                        icon = {
                                Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(32.dp)
                                )
                        },
                        title = { Text("Delete Goal", fontWeight = FontWeight.Bold) },
                        text = {
                                Text(
                                        "Are you sure you want to delete '${goal.name}'? This action cannot be undone."
                                )
                        },
                        confirmButton = {
                                Button(
                                        onClick = { onDeleteGoal(goal) },
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme.error
                                                )
                                ) { Text("Delete") }
                        },
                        dismissButton = {
                                TextButton(onClick = onGoalToDeleteDismiss) { Text("Cancel") }
                        }
                )
        }

        if (showOverallDialog) {
                EditOverallGoalDialog(
                        totalSaved,
                        totalTarget,
                        currency,
                        walletColor,
                        onOverallDialogDismiss
                )
        }

        editGoal?.let { goal ->
                EnhancedEditGoalDialog(
                        goalCategories = goalCategories,
                        initial = goal,
                        currency = currency,
                        walletColor = walletColor,
                        onDismiss = onEditGoalDismiss,
                        onSave = onSaveGoal,
                        onCategoryClick = onCategoryClick,
                        showCategoryPicker = showCategoryPicker,
                        onCategorySelected = onCategorySelected,
                        onCategoryDismiss = onCategoryPickerDismiss
                )
        }

        if (showAddContribution && selectedGoalForContribution != null) {
                AddContributionDialog(
                        goal = selectedGoalForContribution,
                        currency = currency,
                        onDismiss = onAddContributionDismiss,
                        onSave = onSaveContribution
                )
        }
}

/* ---------------- IMPROVED DIALOGS ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedEditGoalDialog(
        goalCategories: List<Category>,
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
        var targetAmount by
                remember(initial.id) {
                        mutableStateOf(
                                if (initial.targetAmount > 0) initial.targetAmount.toString()
                                else ""
                        )
                }
        var currentAmount by
                remember(initial.id) {
                        mutableStateOf(
                                if (initial.currentAmount > 0) initial.currentAmount.toString()
                                else ""
                        )
                }
        var targetDate by
                remember(initial.id) {
                        mutableStateOf(
                                if (initial.targetDate > System.currentTimeMillis())
                                        initial.targetDate
                                else System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L
                        )
                }
        var priority by remember(initial.id) { mutableStateOf(initial.priority) }

        val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        val calendar = Calendar.getInstance().apply { timeInMillis = targetDate }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                                        .imePadding()
                ) {
                        // Header with icon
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
                                                if (initial.id.isEmpty()) "Create Goal"
                                                else "Edit Goal",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                                "Set your savings target",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }
                        }

                        Spacer(Modifier.height(20.dp))

                        OutlinedTextField(
                                value = name,
                                onValueChange = { name = it.take(50) },
                                label = { Text("Goal Name") },
                                placeholder = { Text("e.g., Dream Vacation") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                isError = name.isBlank(),
                                supportingText =
                                        if (name.isBlank()) {
                                                { Text("Goal name is required") }
                                        } else null,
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
                                value = targetAmount,
                                onValueChange = {
                                        if (it.matches(Regex("""^\d*\.?\d{0,2}$""")))
                                                targetAmount = it
                                },
                                label = { Text("Target Amount") },
                                prefix = { Text(currency) },
                                keyboardOptions =
                                        KeyboardOptions(
                                                keyboardType = KeyboardType.Decimal,
                                                imeAction = ImeAction.Next
                                        ),
                                singleLine = true,
                                isError =
                                        targetAmount.isNotBlank() &&
                                                (targetAmount.toDoubleOrNull()?.let { it <= 0 }
                                                        ?: true),
                                supportingText =
                                        if (targetAmount.isNotBlank() &&
                                                        (targetAmount.toDoubleOrNull()?.let {
                                                                it <= 0
                                                        } == true)
                                        ) {
                                                { Text("Enter valid amount > 0") }
                                        } else null,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = walletColor,
                                                focusedLabelColor = walletColor
                                        )
                        )

                        Spacer(Modifier.height(12.dp))

                        if (initial.id.isEmpty()) {
                                OutlinedTextField(
                                        value = currentAmount,
                                        onValueChange = {
                                                if (it.matches(Regex("""^\d*\.?\d{0,2}$""")))
                                                        currentAmount = it
                                        },
                                        label = { Text("Current Saved (Optional)") },
                                        prefix = { Text(currency) },
                                        keyboardOptions =
                                                KeyboardOptions(
                                                        keyboardType = KeyboardType.Decimal,
                                                        imeAction = ImeAction.Next
                                                ),
                                        singleLine = true,
                                        isError =
                                                currentAmount.isNotBlank() &&
                                                        currentAmount.toDoubleOrNull()?.let {
                                                                it >
                                                                        (targetAmount
                                                                                .toDoubleOrNull()
                                                                                ?: 0.0)
                                                        }
                                                                ?: false,
                                        supportingText =
                                                if (currentAmount.isNotBlank() &&
                                                                currentAmount.toDoubleOrNull()
                                                                        ?.let {
                                                                                it >
                                                                                        (targetAmount
                                                                                                .toDoubleOrNull()
                                                                                                ?: 0.0)
                                                                        } == true
                                                ) {
                                                        { Text("Cannot exceed target") }
                                                } else null,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors =
                                                OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = walletColor,
                                                        focusedLabelColor = walletColor
                                                )
                                )
                                Spacer(Modifier.height(12.dp))
                        }

                        OutlinedTextField(
                                value = dateFormat.format(Date(targetDate)),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Target Date") },
                                trailingIcon = {
                                        IconButton(
                                                onClick = {
                                                        DatePickerDialog(
                                                                        context,
                                                                        { _, y, m, d ->
                                                                                calendar.set(
                                                                                        y,
                                                                                        m,
                                                                                        d
                                                                                )
                                                                                if (calendar.timeInMillis >
                                                                                                System.currentTimeMillis()
                                                                                ) {
                                                                                        targetDate =
                                                                                                calendar.timeInMillis
                                                                                } else {
                                                                                        Toast.makeText(
                                                                                                        context,
                                                                                                        "Select future date",
                                                                                                        Toast.LENGTH_SHORT
                                                                                                )
                                                                                                .show()
                                                                                }
                                                                        },
                                                                        calendar.get(Calendar.YEAR),
                                                                        calendar.get(
                                                                                Calendar.MONTH
                                                                        ),
                                                                        calendar.get(
                                                                                Calendar.DAY_OF_MONTH
                                                                        )
                                                                )
                                                                .apply {
                                                                        datePicker.minDate =
                                                                                System.currentTimeMillis() +
                                                                                        24 *
                                                                                                60 *
                                                                                                60 *
                                                                                                1000
                                                                }
                                                                .show()
                                                }
                                        ) { Icon(Icons.Filled.DateRange, "Date") }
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
                                goalCategories.find { it.name == initial.category }
                                        ?: goalCategories.firstOrNull() ?: Category(name = initial.category, color = "#9E9E9E", type = "goal")

                        val baseColor = try {
                            android.graphics.Color.parseColor(selectedCat.color).let { Color(it) }
                        } catch (e: Exception) { Color.Gray }
                        Card(
                                modifier = Modifier.fillMaxWidth().clickable { onCategoryClick() },
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        CardDefaults.cardColors(
                                                containerColor =
                                                        baseColor.copy(alpha = 0.08f)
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
                                                                                baseColor
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.15f
                                                                                        ),
                                                                                CircleShape
                                                                        ),
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        Text(
                                                                text = selectedCat.name.firstOrNull()?.uppercase() ?: "?",
                                                                fontSize = 18.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = baseColor
                                                        )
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
                                                                selectedCat.name,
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

                        Spacer(Modifier.height(12.dp))

                        var expandedPriority by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                                expanded = expandedPriority,
                                onExpandedChange = { expandedPriority = !expandedPriority }
                        ) {
                                OutlinedTextField(
                                        value = priority,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Priority") },
                                        trailingIcon = {
                                                ExposedDropdownMenuDefaults.TrailingIcon(
                                                        expanded = expandedPriority
                                                )
                                        },
                                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors =
                                                OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = walletColor,
                                                        focusedLabelColor = walletColor
                                                )
                                )
                                ExposedDropdownMenu(
                                        expanded = expandedPriority,
                                        onDismissRequest = { expandedPriority = false }
                                ) {
                                        listOf("Low", "Medium", "High").forEach { option ->
                                                DropdownMenuItem(
                                                        text = { Text(option) },
                                                        onClick = {
                                                                priority = option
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
                                ) { Text("Cancel") }
                                Button(
                                        onClick = {
                                                val target = targetAmount.toDoubleOrNull() ?: 0.0
                                                val current = currentAmount.toDoubleOrNull() ?: 0.0
                                                if (name.isBlank()) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Enter goal name",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else if (target <= 0) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Enter valid target",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else if (current > target) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Current cannot exceed target",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else {
                                                        onSave(
                                                                initial.copy(
                                                                        name = name,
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
                                        enabled =
                                                name.isNotBlank() &&
                                                        targetAmount.toDoubleOrNull()?.let {
                                                                it > 0
                                                        } == true,
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor = walletColor
                                                )
                                ) { Text("Save") }
                        }
                }
        }

        if (showCategoryPicker) {
                CategoryPickerDialog(
                        goalCategories = goalCategories,
                        selectedCategory = initial.category,
                        walletColor = walletColor,
                        onCategorySelected,
                        onCategoryDismiss
                )
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContributionDialog(
        goal: Goal,
        currency: String,
        onDismiss: () -> Unit,
        onSave: (Double) -> Unit
) {
        val context = LocalContext.current
        var amount by remember { mutableStateOf("") }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                        Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(48.dp)
                                                        .background(
                                                                Color(0xFF4CAF50)
                                                                        .copy(alpha = 0.12f),
                                                                CircleShape
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                Icons.Filled.Add,
                                                contentDescription = null,
                                                tint = Color(0xFF4CAF50),
                                                modifier = Modifier.size(24.dp)
                                        )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                                "Add Money",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                                goal.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                        )
                                }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        OutlinedTextField(
                                value = amount,
                                onValueChange = {
                                        if (it.matches(Regex("""^\d{0,8}(\.\d{0,2})?$""")))
                                                amount = it
                                },
                                label = { Text("Amount") },
                                placeholder = { Text("0.00") },
                                prefix = { Text(currency) },
                                keyboardOptions =
                                        KeyboardOptions(
                                                keyboardType = KeyboardType.Decimal,
                                                imeAction = ImeAction.Done
                                        ),
                                keyboardActions =
                                        KeyboardActions(
                                                onDone = {
                                                        val amt = amount.toDoubleOrNull() ?: 0.0
                                                        if (amt > 0) onSave(amt)
                                                }
                                        ),
                                modifier = Modifier.fillMaxWidth().imePadding(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                isError =
                                        amount.isNotBlank() &&
                                                (amount.toDoubleOrNull() ?: 0.0) <= 0,
                                supportingText =
                                        if (amount.isNotBlank() &&
                                                        (amount.toDoubleOrNull() ?: 0.0) <= 0
                                        ) {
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
                                ) { Text("Cancel") }
                                Button(
                                        onClick = {
                                                val amt = amount.toDoubleOrNull() ?: 0.0
                                                if (amt > 0) {
                                                        onSave(amt)
                                                } else {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Enter valid amount",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        enabled =
                                                amount.isNotBlank() &&
                                                        (amount.toDoubleOrNull() ?: 0.0) > 0,
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFF4CAF50)
                                                )
                                ) {
                                        Text(
                                                if (amount.isNotBlank()) "Add $currency$amount"
                                                else "Add"
                                        )
                                }
                        }
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerDialog(
        goalCategories: List<Category>,
        selectedCategory: String,
        walletColor: Color,
        onCategorySelected: (String) -> Unit,
        onDismiss: () -> Unit
) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                        Row(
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
                                                Icons.Filled.Category,
                                                contentDescription = null,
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

                        LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.heightIn(max = 400.dp)
                        ) {
                                items(goalCategories.chunked(3)) { row ->
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                                row.forEach { category ->
                                                        val isSelected =
                                                                category.name == selectedCategory
                                                        val baseColor = try {
                                                            android.graphics.Color.parseColor(category.color).let { Color(it) }
                                                        } catch (e: Exception) { Color.Gray }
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
                                                                                                baseColor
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
                                                                                                        baseColor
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
                                                                                Text(
                                                                                        text = category.name.firstOrNull()?.uppercase() ?: "?",
                                                                                        fontSize = 20.sp,
                                                                                        fontWeight = FontWeight.Bold,
                                                                                        color = baseColor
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
                                                                                                baseColor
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
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                        ) { Text("Close") }
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditOverallGoalDialog(
        currentSaved: Double,
        totalTarget: Double,
        currency: String,
        walletColor: Color,
        onDismiss: () -> Unit
) {
        val progress = if (totalTarget > 0) (currentSaved / totalTarget).coerceAtMost(1.0) else 0.0
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 28.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                ) {
                        Box(
                                modifier =
                                        Modifier.size(64.dp)
                                                .background(
                                                        walletColor.copy(alpha = 0.12f),
                                                        CircleShape
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        Icons.Filled.Flag,
                                        contentDescription = null,
                                        tint = walletColor,
                                        modifier = Modifier.size(32.dp)
                                )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                                "Overall Progress",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                        )
                        Text(
                                "Your total savings across all goals",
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
                                        formatCurrency2(currentSaved, currency),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = walletColor
                                )
                                Text(
                                        "/ ${formatCurrency2(totalTarget, currency)}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        LinearProgressIndicator(
                                progress = progress.toFloat(),
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                color =
                                        when {
                                                progress >= 1.0 -> Color(0xFF4CAF50)
                                                progress >= 0.7 -> Color(0xFFFFA726)
                                                else -> walletColor
                                        },
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                                "${(progress * 100).toInt()}% complete",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = walletColor
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = walletColor)
                        ) { Text("Close") }
                }
        }
}
