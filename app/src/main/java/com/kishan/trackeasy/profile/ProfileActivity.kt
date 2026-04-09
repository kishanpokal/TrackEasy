package com.kishan.trackeasy.profile

import com.kishan.trackeasy.auth.LoginActivity

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await

class ProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
                        val doc =
                            FirebaseFirestore.getInstance().document("users/$uid").get().await()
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
                    FirebaseFirestore.getInstance().document("users/$uid").addSnapshotListener {
                            doc,
                            _ ->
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
                    themeMode = when (userTheme ) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }
                ) {
                    ProfileScreen(
                        currency = currency,
                        isDarkMode = userTheme == "dark",
                        walletColor =
                            try {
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

/* ═══════════════════════════════════════════
 * HELPER FUNCTIONS
 * ═══════════════════════════════════════════ */

fun getCategoryColor6(category: String): Color =
    when (category.lowercase()) {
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

fun getCategoryIcon(category: String): String =
    when (category.lowercase()) {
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

/* ═══════════════════════════════════════════
 * SHIMMER LOADING
 * ═══════════════════════════════════════════ */

@Composable
fun ShimmerBox(modifier: Modifier, walletColor: Color) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by
    transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "shimmer"
    )
    Box(
        modifier =
            modifier.clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors =
                            listOf(
                                walletColor.copy(alpha = 0.06f),
                                walletColor.copy(alpha = 0.15f),
                                walletColor.copy(alpha = 0.06f)
                            ),
                        start = Offset(translateAnim - 200f, 0f),
                        end = Offset(translateAnim + 200f, 0f)
                    )
                )
    )
}

@Composable
fun ProfileShimmerLoading(walletColor: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        // Header shimmer
        ShimmerBox(Modifier.fillMaxWidth().height(200.dp), walletColor)
        // Chart shimmer (replacing other stats)
        ShimmerBox(Modifier.fillMaxWidth().height(280.dp), walletColor)
    }
}

/* ═══════════════════════════════════════════
 * STAGGERED ANIMATION WRAPPER
 * ═══════════════════════════════════════════ */

@Composable
fun StaggeredAnimatedItem(index: Int, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 80L + 100L)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(tween(400)) +
                    slideInVertically(
                        initialOffsetY = { it / 4 },
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    )
    ) { content() }
}

/* ═══════════════════════════════════════════
 * MAIN PROFILE SCREEN
 * ═══════════════════════════════════════════ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(currency: String, isDarkMode: Boolean, walletColor: Color) {
    val context = LocalContext.current
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val db = FirebaseFirestore.getInstance()

    var nickname by remember { mutableStateOf("User") }
    var email by remember { mutableStateOf("Not set") }
    var joinDate by remember { mutableStateOf("") }
    var totalSpend by remember { mutableStateOf(0.0) }
    var categoryTotals by remember { mutableStateOf(listOf<Pair<String, Double>>()) }
    var isLoading by remember { mutableStateOf(true) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    // Load data
    LaunchedEffect(uid) {
        if (uid.isEmpty()) {
            Toast.makeText(context, "Sign in to view profile", Toast.LENGTH_SHORT).show()
            isLoading = false
            return@LaunchedEffect
        }
        try {
            val userDoc = db.document("users/$uid").get().await()
            nickname = userDoc.getString("nickname") ?: "User"
            email = FirebaseAuth.getInstance().currentUser?.email ?: "Not set"
            val createdAt = userDoc.getTimestamp("createdAt")
            joinDate =
                if (createdAt != null)
                    SimpleDateFormat("MMM yyyy", Locale.getDefault())
                        .format(createdAt.toDate())
                else ""

            // Load expenses solely for category breakdown
            val expSnap =
                db.collection("users")
                    .document(uid)
                    .collection("expenses")
                    .get()
                    .await()

            var sum = 0.0
            val catMap = mutableMapOf<String, Double>()

            for (doc in expSnap.documents) {
                val amount = doc.getDouble("amount") ?: (doc.getLong("amount")?.toDouble() ?: 0.0)
                sum += amount
                val category = doc.getString("category") ?: "Other"
                catMap[category] = (catMap[category] ?: 0.0) + amount
            }

            totalSpend = sum
            categoryTotals = catMap.toList().sortedByDescending { it.second }

        } catch (e: Exception) {
            Log.e("Profile", "Load failed: ${e.message}", e)
            Toast.makeText(context, "Error loading profile", Toast.LENGTH_SHORT).show()
        } finally {
            isLoading = false
        }
    }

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
                        modifier =
                            Modifier.padding(start = 4.dp)
                                .size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant
                                        .copy(alpha = 0.6f),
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
                        onClick = {
                            context.startActivity(
                                Intent(context, SettingsActivity::class.java)
                            )
                        },
                        modifier =
                            Modifier.padding(end = 4.dp)
                                .size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant
                                        .copy(alpha = 0.6f),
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
                colors =
                    TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
            )
        },
        contentWindowInsets = WindowInsets(0.dp)
    ) { padding ->
        if (isLoading) {
            Box(
                Modifier.fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
            ) { ProfileShimmerLoading(walletColor) }
        } else {
            LazyColumn(
                modifier =
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Profile Header
                item {
                    StaggeredAnimatedItem(0) {
                        PremiumProfileHeader(nickname, email, joinDate, walletColor, isDarkMode)
                    }
                }

                // Category Breakdown
                if (categoryTotals.isNotEmpty()) {
                    item {
                        StaggeredAnimatedItem(1) {
                            CategoryBreakdownCard(
                                categoryTotals,
                                totalSpend,
                                currency,
                                walletColor,
                                isDarkMode
                            )
                        }
                    }
                }

                // Empty state
                if (categoryTotals.isEmpty() && !isLoading) {
                    item { StaggeredAnimatedItem(1) { EmptyProfileState(walletColor) } }
                }

                // Logout
                item {
                    StaggeredAnimatedItem(2) { PremiumLogoutButton { showLogoutDialog = true } }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    // Logout Dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            icon = {
                Icon(
                    Icons.Default.ExitToApp,
                    null,
                    tint = Color(0xFFE74C3C),
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Confirm Logout", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Are you sure you want to log out?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        FirebaseAuth.getInstance().signOut()
                        context.startActivity(
                            Intent(context, LoginActivity::class.java).apply {
                                flags =
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                            }
                        )
                        (context as? Activity)?.finishAffinity()
                    },
                    colors =
                        ButtonDefaults.buttonColors(containerColor = Color(0xFFE74C3C)),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Logout", color = Color.White, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutDialog = false },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Cancel", fontWeight = FontWeight.Medium) }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
}

/* ═══════════════════════════════════════════
 * PREMIUM PROFILE HEADER
 * ═══════════════════════════════════════════ */

@Composable
fun PremiumProfileHeader(
    nickname: String,
    email: String,
    joinDate: String,
    walletColor: Color,
    isDarkMode: Boolean
) {
    Card(
        modifier =
            Modifier.fillMaxWidth()
                .shadow(
                    12.dp,
                    RoundedCornerShape(28.dp),
                    spotColor = walletColor.copy(alpha = 0.3f)
                ),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            Modifier.fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            walletColor.copy(alpha = 0.15f),
                            walletColor.copy(alpha = 0.05f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            // Decorative circles
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    walletColor.copy(alpha = 0.07f),
                    size.width * 0.35f,
                    Offset(size.width * 1.1f, -size.height * 0.1f)
                )
                drawCircle(
                    walletColor.copy(alpha = 0.05f),
                    size.width * 0.25f,
                    Offset(-size.width * 0.05f, size.height * 0.9f)
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Animated avatar with pulsing ring
                val infiniteTransition = rememberInfiniteTransition(label = "avatar")
                val scale by
                infiniteTransition.animateFloat(
                    1f,
                    1.04f,
                    infiniteRepeatable(
                        tween(2500, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse
                    ),
                    label = "s"
                )
                val ringRotation by
                infiniteTransition.animateFloat(
                    0f,
                    360f,
                    infiniteRepeatable(tween(8000, easing = LinearEasing)),
                    label = "r"
                )
                val ringAlpha by
                infiniteTransition.animateFloat(
                    0.4f,
                    0.8f,
                    infiniteRepeatable(tween(2000), RepeatMode.Reverse),
                    label = "a"
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(110.dp).scale(scale)
                ) {
                    // Animated ring
                    Canvas(Modifier.size(110.dp)) {
                        rotate(ringRotation) {
                            drawArc(
                                brush =
                                    Brush.sweepGradient(
                                        listOf(
                                            walletColor.copy(alpha = ringAlpha),
                                            Color.Transparent,
                                            walletColor.copy(
                                                alpha = ringAlpha * 0.5f
                                            )
                                        )
                                    ),
                                startAngle = 0f,
                                sweepAngle = 280f,
                                useCenter = false,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                                size = Size(size.width, size.height)
                            )
                        }
                    }
                    // Avatar
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier.size(90.dp)
                                .shadow(
                                    8.dp,
                                    CircleShape,
                                    spotColor = walletColor.copy(alpha = 0.4f)
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            walletColor,
                                            walletColor.copy(alpha = 0.75f)
                                        )
                                    )
                                )
                                .border(
                                    3.dp,
                                    MaterialTheme.colorScheme.surface,
                                    CircleShape
                                )
                    ) {
                        Text(
                            nickname.firstOrNull()?.uppercaseChar().toString(),
                            color = Color.White,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    nickname,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))

                // Email chip
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Email,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            email,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Join date
                if (joinDate.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Member since $joinDate",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/* ═══════════════════════════════════════════
 * CATEGORY BREAKDOWN CARD
 * ═══════════════════════════════════════════ */

@Composable
fun CategoryBreakdownCard(
    categories: List<Pair<String, Double>>,
    totalSpend: Double,
    currency: String,
    walletColor: Color,
    isDarkMode: Boolean
) {
    val colors =
        listOf(
            Color(0xFFFF6B6B),
            Color(0xFF4ECDC4),
            Color(0xFFFFBE0B),
            Color(0xFF9B59B6),
            Color(0xFF3498DB),
            Color(0xFF2ECC71),
            Color(0xFFE67E22),
            Color(0xFF16A085)
        )
    var animProgress by remember { mutableStateOf(0f) }
    val animatedProgress by
    animateFloatAsState(
        animProgress,
        tween(1200, easing = FastOutSlowInEasing),
        label = "donut"
    )
    LaunchedEffect(Unit) { animProgress = 1f }

    Card(
        modifier = Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(40.dp)
                        .background(Color(0xFF9B59B6).copy(alpha = 0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PieChart,
                        null,
                        tint = Color(0xFF9B59B6),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        "Category Breakdown",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${categories.size} categories",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // Donut chart
            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(140.dp)) {
                    val strokeW = 28.dp.toPx()
                    var startAngle = -90f
                    categories.forEachIndexed { i, (_, amount) ->
                        val sweep = (amount / totalSpend * 360f * animatedProgress).toFloat()
                        drawArc(
                            color = colors[i % colors.size],
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                            topLeft = Offset(strokeW / 2, strokeW / 2),
                            size = Size(size.width - strokeW, size.height - strokeW)
                        )
                        startAngle += sweep
                    }
                }
                // Center text
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        currency,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        com.kishan.trackeasy.utils.CurrencyUtils.formatAmountNoDecimals(totalSpend),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            // Legend
            categories.take(6).forEachIndexed { i, (cat, amount) ->
                val pct = if (totalSpend > 0) (amount / totalSpend * 100) else 0.0
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier.size(10.dp)
                                .clip(CircleShape)
                                .background(colors[i % colors.size])
                        )
                        Text(
                            getCategoryIcon(cat) + " " + cat,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmountNoDecimals(amount)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "${String.format(Locale.getDefault(), "%.0f", pct)}%",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/* ═══════════════════════════════════════════
 * EMPTY STATE
 * ═══════════════════════════════════════════ */

@Composable
fun EmptyProfileState(walletColor: Color) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val infiniteTransition = rememberInfiniteTransition(label = "empty")
            val bounce by
            infiniteTransition.animateFloat(
                0f,
                10f,
                infiniteRepeatable(tween(1500), RepeatMode.Reverse),
                label = "b"
            )
            Text("📊", fontSize = 64.sp, modifier = Modifier.offset(y = bounce.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                "No expenses yet",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Start tracking your expenses to see\nbeautiful charts and insights here!",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
        }
    }
}

/* ═══════════════════════════════════════════
 * LOGOUT BUTTON
 * ═══════════════════════════════════════════ */

@Composable
fun PremiumLogoutButton(onLogoutClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE74C3C).copy(alpha = 0.06f))
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.Center) {
            Button(
                onClick = onLogoutClick,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE74C3C)),
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.ExitToApp,
                        null,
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