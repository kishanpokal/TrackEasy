package com.kishan.trackeasy.recurring

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.data.RecurringRepository
import com.kishan.trackeasy.models.RecurringTransaction
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.RecurringViewModel
import com.kishan.trackeasy.viewmodel.RecurringViewModelFactory
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

class RecurringListActivity : ComponentActivity() {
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
                SideEffect {
                    @Suppress("DEPRECATION")
                    try {
                        val window = this@RecurringListActivity.window
                        val navColor = if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED)
                            Color(0xFF000000) else Color(0xFFFFFFFF)
                        window.navigationBarColor = android.graphics.Color.argb(
                            255, (navColor.red * 255).toInt(),
                            (navColor.green * 255).toInt(), (navColor.blue * 255).toInt()
                        )
                        WindowInsetsControllerCompat(window, window.decorView)
                            .isAppearanceLightNavigationBars =
                            (navColor.red + navColor.green + navColor.blue) / 3f > 0.7f
                    } catch (_: Exception) {}
                }

                if (!settingsLoaded) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFFF9800))
                    }
                } else if (!userType.equals("pro", ignoreCase = true)) {
                    RecurringProUpsellScreen(
                        title = "My Recurrings",
                        onBack = { finish() }
                    )
                } else {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
                    val repo = remember { RecurringRepository(uid) }
                    val factory = remember { RecurringViewModelFactory(repo, uid) }
                    val viewModel: RecurringViewModel =
                        ViewModelProvider(this@RecurringListActivity, factory)[RecurringViewModel::class.java]

                    val accent = try {
                        Color(android.graphics.Color.parseColor(walletColor))
                    } catch (_: Exception) { Color(0xFFFF9800) }

                    RecurringListContent(
                        viewModel = viewModel,
                        accent = accent,
                        currency = currency,
                        onEdit = { recurringId ->
                            startActivity(
                                Intent(this@RecurringListActivity, AddRecurringActivity::class.java)
                                    .putExtra("RECURRING_ID", recurringId)
                            )
                        },
                        onAdd = {
                            startActivity(Intent(this@RecurringListActivity, AddRecurringActivity::class.java))
                        },
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════
//  List Content
// ═══════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringListContent(
    viewModel: RecurringViewModel,
    accent: Color,
    currency: String,
    onEdit: (String) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit
) {
    val activeList by viewModel.active.collectAsStateWithLifecycle()
    val pausedList by viewModel.paused.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var deleteTarget by remember { mutableStateOf<RecurringTransaction?>(null) }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val maxContentWidth = if (maxWidth > 600.dp) 600.dp else maxWidth

        val context = LocalContext.current
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("My Recurrings", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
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
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = onAdd,
                    containerColor = accent,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Recurring")
                }
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                if (activeList.isEmpty() && pausedList.isEmpty()) {
                    // Empty state
                    Column(
                        Modifier
                            .width(maxContentWidth)
                            .fillMaxHeight()
                            .padding(vertical = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔄", fontSize = 40.sp)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "No Recurring Transactions",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Create your first recurring transaction\nto automate logging.",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier.width(maxContentWidth).fillMaxHeight(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 100.dp)
                    ) {
                        // Active section
                        if (activeList.isNotEmpty()) {
                            item {
                                SectionHeader("Active", activeList.size, accent)
                            }
                            items(activeList, key = { it.id }) { template ->
                                RecurringCard(
                                    template = template,
                                    accent = accent,
                                    currency = currency,
                                    onEdit = { onEdit(template.id) },
                                    onPause = { viewModel.togglePause(context, template) },
                                    onDelete = { deleteTarget = template }
                                )
                            }
                        }

                        // Paused section
                        if (pausedList.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(12.dp))
                                SectionHeader("Paused", pausedList.size, Color(0xFF78909C))
                            }
                            items(pausedList, key = { it.id }) { template ->
                                RecurringCard(
                                    template = template,
                                    accent = Color(0xFF78909C),
                                    currency = currency,
                                    onEdit = { onEdit(template.id) },
                                    onPause = { viewModel.togglePause(context, template) },
                                    onDelete = { deleteTarget = template }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete dialog
    deleteTarget?.let { template ->
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${template.title}'?", fontWeight = FontWeight.Bold) },
            text = { Text("This will stop all future occurrences. Past transactions will remain.") },
            containerColor = MaterialTheme.colorScheme.surface,
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecurring(context, template.id)
                    deleteTarget = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

// ═══════════════════════════════════════════════════════════
//  Card & Subcomponents
// ═══════════════════════════════════════════════════════════

@Composable
private fun SectionHeader(title: String, count: Int, accent: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(accent.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(count.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

@Composable
private fun RecurringCard(
    template: RecurringTransaction,
    accent: Color,
    currency: String,
    onEdit: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit
) {
    val isPaused = template.status == "paused"
    val isIncome = template.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error
    val amountPrefix = if (isIncome) "+" else "−"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onEdit() },
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isPaused) accent.copy(alpha = 0.2f) else accent.copy(alpha = 0.4f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            // Top row: title + amount
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type icon
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (isIncome) "💰" else "💸", fontSize = 20.sp)
                }

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        template.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPaused) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (template.category.isNotBlank()) {
                        Text(
                            template.category,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        )
                    }
                }

                Text(
                    "$amountPrefix$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(template.amount)}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isPaused) amountColor.copy(alpha = 0.5f) else amountColor
                )
            }

            Spacer(Modifier.height(10.dp))

            // Schedule info
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val freqLabel = buildFrequencyLabel(template)
                InfoChip(label = freqLabel, icon = "📅")

                if (template.nextRunDate != null) {
                    val nextDisplay = try {
                        LocalDate.parse(template.nextRunDate)
                            .format(DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault()))
                    } catch (_: Exception) { template.nextRunDate ?: "" }
                    InfoChip(label = "Next: $nextDisplay", icon = "⏭️")
                }

                if (isPaused) {
                    InfoChip(label = "Paused", icon = "⏸️")
                }
            }

            Spacer(Modifier.height(10.dp))

            // Action buttons
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pause/Resume
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.08f))
                ) {
                    Icon(
                        if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = if (isPaused) "Resume" else "Pause",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(Modifier.width(8.dp))

                // Edit
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(Modifier.width(8.dp))

                // Delete
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f))
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoChip(label: String, icon: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(icon, fontSize = 12.sp)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
    }
}

private fun buildFrequencyLabel(template: RecurringTransaction): String {
    val freq = template.recurringFrequency.uppercase()
    val interval = template.recurringInterval
    return when {
        freq == "DAILY" && interval == 1 -> "Daily"
        freq == "DAILY" -> "Every $interval days"
        freq == "WEEKLY" && interval == 1 -> "Weekly"
        freq == "WEEKLY" -> "Every $interval weeks"
        freq == "MONTHLY" && interval == 1 -> "Monthly"
        freq == "MONTHLY" -> "Every $interval months"
        freq == "YEARLY" && interval == 1 -> "Yearly"
        freq == "YEARLY" -> "Every $interval years"
        else -> freq.lowercase().replaceFirstChar { it.uppercase() }
    }
}
