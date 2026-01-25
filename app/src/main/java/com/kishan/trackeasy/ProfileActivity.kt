package com.kishan.trackeasy

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class ExpenseItem(
    val date: String,
    val category: String?,
    val amount: Double,
    val note: String?
)

class ProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        setContent {
            var userTheme by remember { mutableStateOf("light") }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf("#4CAF50") }
            var settingsLoaded by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                try {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (uid != null) {
                        val doc = FirebaseFirestore.getInstance()
                            .document("users/$uid")
                            .get()
                            .await()
                        if (doc.exists()) {
                            currency = doc.getString("currency") ?: "₹"
                            userTheme = doc.getString("theme") ?: "light"
                            walletColor = doc.getString("walletColor") ?: "#4CAF50"
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ProfileActivity", "Settings load failed", e)
                } finally {
                    settingsLoaded = true
                }
            }

            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                        .document("users/$uid")
                        .addSnapshotListener { doc, _ ->
                            if (doc != null && doc.exists()) {
                                userTheme = doc.getString("theme") ?: userTheme
                                currency = doc.getString("currency") ?: currency
                                walletColor = doc.getString("walletColor") ?: walletColor
                            }
                        }
                }
            }

            if (!settingsLoaded) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                TrackEasyTheme(
                    themeMode = if (userTheme == "dark") ThemeMode.DARK else ThemeMode.LIGHT
                ) {
                    ProfileScreen(
                        currency = currency,
                        isDarkMode = userTheme == "dark",
                        walletColor = try {
                            Color(walletColor.toColorInt())
                        } catch (_: Exception) {
                            Color(0xFF4CAF50)
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        } catch (e: Exception) {
            Log.w("ProfileActivity", "Failed to restore system bars: ${e.message}")
        }
    }
}

private fun getExpenseDisplayDate(doc: com.google.firebase.firestore.DocumentSnapshot): String {
    val dateStr = doc.getString("date")
    if (!dateStr.isNullOrBlank()) return dateStr.trim()

    val ts = doc.getTimestamp("createdAt")
    if (ts != null) {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(ts.toDate())
    }

    val raw = doc.get("createdAt")
    return try {
        when (raw) {
            is Number -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(raw.toLong()))
            is String -> raw
            else -> "Unknown Date"
        }
    } catch (_: Exception) {
        "Unknown Date"
    }
}

private fun getMonthAbbreviation(dateString: String): String {
    val formats = arrayOf("dd MMM yyyy", "dd MMMM yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "MMM dd, yyyy")
    for (f in formats) {
        try {
            val date = SimpleDateFormat(f, Locale.getDefault()).parse(dateString)
            if (date != null) {
                return SimpleDateFormat("MMM", Locale.getDefault()).format(date)
            }
        } catch (_: Exception) { }
    }
    val months = listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sept","Oct","Nov","Dec")
    months.forEach { m -> if (dateString.contains(m, ignoreCase = true)) return m }
    return "Unknown"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(currency: String, isDarkMode: Boolean, walletColor: Color) {
    val context = LocalContext.current
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val db = FirebaseFirestore.getInstance()

    var nickname by remember { mutableStateOf("User") }
    var email by remember { mutableStateOf("Not set") }
    var totalSpend by remember { mutableStateOf(0.0) }
    var expenseData by remember { mutableStateOf(listOf<Pair<String, Double>>()) }
    var monthDetails by remember { mutableStateOf<Map<String, List<ExpenseItem>>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(uid) {
        if (uid.isEmpty()) {
            Log.w("Profile", "No signed-in user when loading profile.")
            Toast.makeText(context, "Sign in to view profile", Toast.LENGTH_SHORT).show()
            isLoading = false
            return@LaunchedEffect
        }

        try {
            val userDoc = db.document("users/$uid").get().await()
            nickname = userDoc.getString("nickname") ?: "User"
            email = FirebaseAuth.getInstance().currentUser?.email ?: "Not set"

            val snapshot = db.collection("users").document(uid)
                .collection("expenses")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .await()

            var sum = 0.0
            val monthlyTotals = linkedMapOf<String, Double>()
            val monthlyDetails = mutableMapOf<String, MutableList<ExpenseItem>>()

            for (doc in snapshot.documents) {
                val amount = doc.getDouble("amount") ?: (doc.getLong("amount")?.toDouble() ?: 0.0)
                sum += amount

                val dateStr = getExpenseDisplayDate(doc)
                val monthKey = getMonthAbbreviation(dateStr)

                val category = doc.getString("category")
                val note = doc.getString("note")

                monthlyTotals[monthKey] = (monthlyTotals[monthKey] ?: 0.0) + amount
                monthlyDetails.getOrPut(monthKey) { mutableListOf() }
                    .add(ExpenseItem(dateStr, category, amount, note))
            }

            val sortedData = monthlyTotals.toList()
                .sortedBy { (monthKey, _) ->
                    val datesInMonth = monthlyDetails[monthKey]?.mapNotNull { item ->
                        val formats = arrayOf("dd MMM yyyy", "dd MMMM yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "MMM dd, yyyy")
                        formats.firstNotNullOfOrNull { format ->
                            try { SimpleDateFormat(format, Locale.getDefault()).parse(item.date) } catch (_: Exception) { null }
                        }
                    } ?: emptyList()
                    datesInMonth.minOrNull()?.time ?: Long.MAX_VALUE
                }

            totalSpend = sum
            expenseData = sortedData
            monthDetails = monthlyDetails.mapValues { it.value.sortedByDescending { it.date } }

        } catch (e: Exception) {
            val msg = e.message ?: e.toString()
            Log.e("Profile", "Load failed: $msg", e)
            if (msg.contains("permission", ignoreCase = true) || msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                Toast.makeText(context, "Permission denied while reading expenses — Contact Team", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Error: $msg", Toast.LENGTH_LONG).show()
            }
        } finally {
            isLoading = false
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "My Profile",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { (context as? Activity)?.finish() },
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Default.ArrowBack,
                            "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            "Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        contentWindowInsets = WindowInsets(0.dp)
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background),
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
                        "Loading profile...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Profile Header
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    EnhancedProfileHeader(
                        nickname = nickname,
                        email = email,
                        walletColor = walletColor,
                        isDarkMode = isDarkMode
                    )
                }

                // Stats Cards
                item {
                    EnhancedSpendingStatsCard(
                        totalSpend = totalSpend,
                        currency = currency,
                        isDarkMode = isDarkMode,
                        walletColor = walletColor
                    )
                }

                // Monthly Chart
                if (expenseData.isNotEmpty()) {
                    item {
                        EnhancedMonthlyChartCard(
                            data = expenseData,
                            details = monthDetails,
                            currency = currency,
                            isDarkMode = isDarkMode,
                            walletColor = walletColor
                        )
                    }
                }

                // Logout Button
                item {
                    EnhancedLogoutButton(
                        onLogoutClick = { showLogoutDialog = true }
                    )
                }

                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            icon = {
                Icon(
                    Icons.Default.ExitToApp,
                    contentDescription = null,
                    tint = Color(0xFFE74C3C),
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    "Confirm Logout",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    "Are you sure you want to log out?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        FirebaseAuth.getInstance().signOut()
                        context.startActivity(Intent(context, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                        (context as? Activity)?.finishAffinity()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE74C3C)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Logout", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutDialog = false },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Medium)
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
}

// Part 2: Enhanced Composable Components

@Composable
fun EnhancedProfileHeader(
    nickname: String,
    email: String,
    walletColor: Color,
    isDarkMode: Boolean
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
            // Background decorative circles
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Animated Avatar
                val scale by rememberInfiniteTransition(label = "avatar").animateFloat(
                    initialValue = 1f,
                    targetValue = 1.03f,
                    animationSpec = infiniteRepeatable(
                        tween(2000, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse
                    ), label = "scale"
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(100.dp)
                        .scale(scale)
                        .shadow(
                            elevation = 12.dp,
                            shape = CircleShape,
                            spotColor = walletColor.copy(alpha = 0.4f)
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    walletColor,
                                    walletColor.copy(alpha = 0.8f)
                                )
                            )
                        )
                        .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
                ) {
                    Text(
                        nickname.firstOrNull()?.uppercaseChar().toString(),
                        color = Color.White,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    nickname,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            Icons.Default.Email,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            email,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EnhancedSpendingStatsCard(
    totalSpend: Double,
    currency: String,
    isDarkMode: Boolean,
    walletColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(24.dp),
                spotColor = walletColor.copy(alpha = 0.2f)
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
                            walletColor.copy(alpha = 0.10f),
                            walletColor.copy(alpha = 0.05f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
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
                                "Total Spending",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Lifetime expenses",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    walletColor.copy(alpha = 0.12f),
                                    walletColor.copy(alpha = 0.06f)
                                )
                            )
                        )
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = currency,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = walletColor,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                text = String.format(Locale.getDefault(), "%,.0f", totalSpend),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = walletColor,
                                letterSpacing = (-1).sp
                            )
                        }
                        Text(
                            "All-time total",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EnhancedMonthlyChartCard(
    data: List<Pair<String, Double>>,
    details: Map<String, List<ExpenseItem>>,
    currency: String,
    isDarkMode: Boolean,
    walletColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(24.dp),
                spotColor = Color(0xFF2196F3).copy(alpha = 0.2f)
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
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
                            .background(Color(0xFF2196F3).copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.BarChart,
                            contentDescription = null,
                            tint = Color(0xFF2196F3),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column {
                        Text(
                            "Monthly Breakdown",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "${data.size} ${if (data.size == 1) "month" else "months"} tracked",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            MonthlyExpenseChart(
                data = data,
                details = details,
                currency = currency,
                isDarkMode = isDarkMode,
                walletColor = walletColor
            )
        }
    }
}

@Composable
fun EnhancedLogoutButton(
    onLogoutClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFE74C3C).copy(alpha = 0.08f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Button(
                onClick = onLogoutClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE74C3C)),
                shape = RoundedCornerShape(14.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.ExitToApp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "Logout",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyExpenseChart(
    data: List<Pair<String, Double>>,
    details: Map<String, List<ExpenseItem>>,
    currency: String,
    isDarkMode: Boolean,
    walletColor: Color
) {
    var selectedMonth by remember { mutableStateOf<String?>(null) }
    var selectedIndex by remember { mutableStateOf(-1) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isDarkMode)
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    else
                        Color(0xFFF8FAFC)
                )
                .padding(16.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(data) {
                        detectTapGestures { offset ->
                            val effectiveDataCount = if (data.size == 1) 3 else data.size
                            val barWidth = size.width / (effectiveDataCount * 1.5f)
                            val spacing = barWidth / 2f

                            data.forEachIndexed { index, (month, _) ->
                                val xStart = if (data.size == 1) {
                                    (size.width - barWidth) / 2f
                                } else {
                                    index * (barWidth + spacing) + spacing / 2
                                }
                                val xEnd = xStart + barWidth
                                if (offset.x in xStart..xEnd) {
                                    selectedMonth = month
                                    selectedIndex = index
                                }
                            }
                        }
                    }
            ) {
                val maxVal = (data.maxOfOrNull { it.second } ?: 1.0).toFloat()
                val effectiveDataCount = if (data.size == 1) 3 else data.size
                val barWidth = size.width / (effectiveDataCount * 1.5f)
                val spacing = barWidth / 2f

                // Grid lines
                for (i in 0..4) {
                    val y = size.height * (1 - i / 4f)
                    drawLine(
                        Color.Gray.copy(alpha = if (isDarkMode) 0.15f else 0.10f),
                        Offset(0f, y),
                        Offset(size.width, y),
                        1.dp.toPx()
                    )
                }

                // Bars
                data.forEachIndexed { index, (_, value) ->
                    val barHeight = if (maxVal == 0f) 0f else (value / maxVal * size.height * 0.85f).toFloat()

                    val x = if (data.size == 1) {
                        (size.width - barWidth) / 2f
                    } else {
                        index * (barWidth + spacing) + spacing / 2
                    }

                    val isSelected = index == selectedIndex

                    val brush = if (isSelected)
                        Brush.verticalGradient(
                            listOf(
                                walletColor,
                                walletColor.copy(alpha = 0.7f)
                            )
                        )
                    else
                        Brush.verticalGradient(
                            listOf(
                                walletColor.copy(alpha = 0.7f),
                                walletColor.copy(alpha = 0.5f)
                            )
                        )

                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )

                    // Highlight ring for selected bar
                    if (isSelected) {
                        drawRoundRect(
                            color = walletColor,
                            topLeft = Offset(x - 2.dp.toPx(), size.height - barHeight - 2.dp.toPx()),
                            size = Size(barWidth + 4.dp.toPx(), barHeight + 2.dp.toPx()),
                            cornerRadius = CornerRadius(8.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }
        }

        // Month labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            data.forEach { (month, _) ->
                Text(
                    month,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(40.dp),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        selectedMonth?.let { month ->
            ModalBottomSheet(
                onDismissRequest = {
                    selectedMonth = null
                    selectedIndex = -1
                },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                val expenses = details[month].orEmpty().sortedBy { it.date }
                Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$month Expenses",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${expenses.size} ${if (expenses.size == 1) "transaction" else "transactions"}",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        IconButton(
                            onClick = {
                                selectedMonth = null
                                selectedIndex = -1
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    CircleShape
                                )
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    if (expenses.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("📊", fontSize = 48.sp)
                                Text(
                                    "No expenses for $month",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 400.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(expenses) { item ->
                                EnhancedExpenseDetailCard(
                                    expense = item,
                                    currency = currency,
                                    isDarkMode = isDarkMode
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EnhancedExpenseDetailCard(
    expense: ExpenseItem,
    currency: String,
    isDarkMode: Boolean
) {
    val categoryColor = getCategoryColor6(expense.category ?: "Other")
    val categoryIcon = getCategoryIcon(expense.category ?: "Other")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(categoryColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = categoryIcon, fontSize = 22.sp)
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        expense.category ?: "Other",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!expense.note.isNullOrBlank()) {
                        Text(
                            expense.note,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Text(
                        expense.date,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "-$currency${String.format(Locale.getDefault(), "%,.2f", expense.amount)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFFE53935)
                )
            }
        }
    }
}

fun getCategoryColor6(category: String): Color {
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

fun getCategoryIcon(category: String): String {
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

//fun writePdf(context: android.content.Context, uri: Uri, nickname: String, data: List<Pair<String, Double>>, total: Double, currency: String) {
//    try {
//        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
//            val doc = com.itextpdf.text.Document()
//            com.itextpdf.text.pdf.PdfWriter.getInstance(doc, out)
//            doc.open()
//            val boldFont = com.itextpdf.text.Font(com.itextpdf.text.Font.FontFamily.HELVETICA, 18f, com.itextpdf.text.Font.BOLD)
//            val normalFont = com.itextpdf.text.Font(com.itextpdf.text.Font.FontFamily.HELVETICA, 12f)
//
//            doc.add(com.itextpdf.text.Paragraph("Expense Report for $nickname\n\n", boldFont))
//            doc.add(com.itextpdf.text.Paragraph("Total Spend: $currency${"%,.2f".format(total)}\n\n", normalFont))
//
//            val table = com.itextpdf.text.pdf.PdfPTable(2)
//            table.widthPercentage = 100f
//            table.addCell("Month")
//            table.addCell("Amount")
//
//            data.forEach { (m, a) ->
//                table.addCell(m)
//                table.addCell("$currency${"%,.2f".format(a)}")
//            }
//            doc.add(table)
//            doc.close()
//        }
//        Toast.makeText(context, "PDF saved successfully!", Toast.LENGTH_LONG).show()
//    } catch (e: Exception) {
//        Log.e("PDF_EXPORT", "Failed to save PDF", e)
//        Toast.makeText(context, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
//    }
//}

//fun writeExcel(context: android.content.Context, uri: Uri, nickname: String, data: List<Pair<String, Double>>, total: Double, currency: String) {
//    try {
//        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
//            val workbook = XSSFWorkbook()
//            val sheet = workbook.createSheet("Expenses - $nickname")
//
//            val headerStyle = workbook.createCellStyle()
//            val font = workbook.createFont()
//            font.bold = true
//            headerStyle.setFont(font)
//
//            val header = sheet.createRow(0)
//            header.createCell(0).apply { setCellValue("Month"); cellStyle = headerStyle }
//            header.createCell(1).apply { setCellValue("Amount"); cellStyle = headerStyle }
//
//            data.forEachIndexed { i, (month, amount) ->
//                val row = sheet.createRow(i + 1)
//                row.createCell(0).setCellValue(month)
//                row.createCell(1).setCellValue(amount)
//            }
//
//            val totalRow = sheet.createRow(data.size + 2)
//            totalRow.createCell(0).setCellValue("TOTAL")
//            totalRow.createCell(1).setCellValue(total)
//
//            sheet.autoSizeColumn(0)
//            sheet.autoSizeColumn(1)
//
//            workbook.write(out)
//            workbook.close()
//        }
//        Toast.makeText(context, "Excel saved successfully!", Toast.LENGTH_LONG).show()
//    } catch (e: Exception) {
//        Log.e("EXCEL_EXPORT", "Failed to save Excel", e)
//        Toast.makeText(context, "Excel Error: ${e.message}", Toast.LENGTH_LONG).show()
//    }
//}