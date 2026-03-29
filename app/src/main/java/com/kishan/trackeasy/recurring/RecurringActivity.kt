package com.kishan.trackeasy.recurring

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme

class RecurringActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var themeString by remember { mutableStateOf("light") }
            var walletColor by remember { mutableStateOf("#FF9800") }
            var userType by remember { mutableStateOf("normal") }
            var currency by remember { mutableStateOf("₹") }

            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                        .collection("users").document(uid)
                        .addSnapshotListener { snap, e ->
                            if (e != null) { settingsLoaded = true; return@addSnapshotListener }
                            if (snap != null && snap.exists()) {
                                themeString = snap.getString("theme") ?: "light"
                                walletColor = snap.getString("walletColor") ?: "#FF9800"
                                userType = snap.getString("userType") ?: "normal"
                                currency = snap.getString("currency") ?: "₹"
                            }
                            settingsLoaded = true
                        }
                } else {
                    settingsLoaded = true
                }
            }

            val themeMode = when (themeString.lowercase()) {
                "dark" -> ThemeMode.DARK
                "amoled" -> ThemeMode.AMOLED
                else -> ThemeMode.LIGHT
            }

            TrackEasyTheme(themeMode = themeMode) {
                // System bar coloring
                SideEffect {
                    @Suppress("DEPRECATION")
                    try {
                        val window = this@RecurringActivity.window
                        val navColor = if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED)
                            Color(0xFF000000) else Color(0xFFFFFFFF)
                        window.navigationBarColor = android.graphics.Color.argb(
                            255,
                            (navColor.red * 255).toInt(),
                            (navColor.green * 255).toInt(),
                            (navColor.blue * 255).toInt()
                        )
                        val lightIcons = (navColor.red + navColor.green + navColor.blue) / 3f > 0.7f
                        WindowInsetsControllerCompat(window, window.decorView)
                            .isAppearanceLightNavigationBars = lightIcons
                    } catch (_: Exception) {}
                }

                if (!settingsLoaded) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFFF9800))
                    }
                } else if (!userType.equals("pro", ignoreCase = true)) {
                    RecurringProUpsellScreen(
                        title = "Recurring Transactions",
                        onBack = { finish() }
                    )
                } else {
                    val accent = try {
                        Color(android.graphics.Color.parseColor(walletColor))
                    } catch (_: Exception) { Color(0xFFFF9800) }

                    RecurringHubContent(
                        accent = accent,
                        onAdd = {
                            startActivity(Intent(this@RecurringActivity, AddRecurringActivity::class.java))
                        },
                        onView = {
                            startActivity(Intent(this@RecurringActivity, RecurringListActivity::class.java))
                        },
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════
//  Hub Content
// ═══════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringHubContent(
    accent: Color,
    onAdd: () -> Unit,
    onView: () -> Unit,
    onBack: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val maxContentWidth = if (maxWidth > 600.dp) 600.dp else maxWidth

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            "Recurring Transactions",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier
                        .width(maxContentWidth)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    // Header illustration
                    Box(
                        Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(accent.copy(alpha = 0.2f), accent.copy(alpha = 0.05f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔄", fontSize = 48.sp)
                    }

                    Text(
                        "Automate Your Finances",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        "Set up recurring income or expenses once,\nand they'll be logged automatically for you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Add Recurring card
                    HubActionCard(
                        icon = Icons.Default.Add,
                        title = "Create Recurring",
                        subtitle = "Set up a new recurring income or expense",
                        accent = accent,
                        onClick = onAdd
                    )

                    // View Recurrings card
                    HubActionCard(
                        icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                        title = "My Recurrings",
                        subtitle = "View, edit, or pause your recurring templates",
                        accent = accent,
                        onClick = onView
                    )
                }
            }
        }
    }
}

@Composable
private fun HubActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    // Subtle scale animation on press
    val interactionScale = remember { Animatable(1f) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .scale(interactionScale.value)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    modifier = Modifier.size(28.dp),
                    tint = accent
                )
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    lineHeight = 18.sp
                )
            }

            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .scale(scaleX = -1f, scaleY = 1f), // Flip to make right arrow
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════
//  Pro Upsell (reusable across all 3 recurring screens)
// ═══════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringProUpsellScreen(title: String, onBack: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val maxContentWidth = if (maxWidth > 600.dp) 600.dp else maxWidth

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text(title, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    Modifier
                        .width(maxContentWidth)
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(28.dp)),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFFFF9800).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔄", fontSize = 36.sp)
                        }

                        Spacer(Modifier.height(24.dp))

                        Text(
                            "Pro Feature",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "Upgrade to TrackEasy Pro to automate your recurring transactions — income and expenses, logged on schedule, every single time.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp
                        )

                        Spacer(Modifier.height(32.dp))

                        Button(
                            onClick = { /* Pro upgrade intent */ },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFF9800),
                                contentColor = Color.White
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                        ) {
                            Text("Upgrade to Pro", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
