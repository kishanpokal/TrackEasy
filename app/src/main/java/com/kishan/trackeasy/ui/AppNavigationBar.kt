package com.kishan.trackeasy.ui.components

import android.app.Activity
import android.content.Intent
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.ComponentActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.AddIncomeActivity
import com.kishan.trackeasy.AddExpenseActivity
import com.kishan.trackeasy.BudgetActivity
import com.kishan.trackeasy.GoalsActivity
import kotlinx.coroutines.tasks.await
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class NavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

data class ExpenseColors(
    val primary: Color = Color(0xFFFF5252),
    val secondary: Color = Color(0xFFFF8A80),
    val background: Color = Color(0xFFFFEBEE)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigationBar(
    selectedItem: String,
    onItemSelected: (String) -> Unit,
    walletColor: Color,
    onAddClick: () -> Unit
) {
    var showPlannerDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var currentRoute by remember { mutableStateOf(selectedItem) }

    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    // Fetch expense colors from Firestore
    var expenseColors by remember { mutableStateOf(ExpenseColors()) }
    LaunchedEffect(Unit) {
        fetchExpenseColors { colors -> expenseColors = colors }
    }

    LaunchedEffect(selectedItem) {
        currentRoute = selectedItem
    }

    DisposableEffect(context) {
        val activity = context as? Activity
        val lifecycleOwner = (activity as? ComponentActivity)
        if (lifecycleOwner == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val inferred = inferRouteFromActivity(activity)
                    if (inferred != null && inferred != currentRoute) {
                        currentRoute = inferred
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    val isDark = isSystemInDarkTheme()
    val surfaceColor = MaterialTheme.colorScheme.surface

    LaunchedEffect(isDark) {
        val activity = context as? Activity ?: return@LaunchedEffect
        activity.window.navigationBarColor = surfaceColor.toArgb()
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        controller.isAppearanceLightNavigationBars = !isDark
    }

    // KEEP YOUR ORIGINAL ICONS!
    val navItems = listOf(
        NavItem("Home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
        NavItem("Analytics", "Analytics", Icons.Filled.BarChart, Icons.Outlined.BarChart),
        NavItem("Planner", "Planner", Icons.Filled.Flag, Icons.Outlined.Flag),
        NavItem("Profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    )

    val isFabRotated = showAddDialog || showExpenseDialog
    val fabRotation by animateFloatAsState(
        targetValue = if (isFabRotated) 45f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "fab_rotation"
    )

    val fabScale by animateFloatAsState(
        targetValue = if (isFabRotated) 0.9f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "fab_scale"
    )

    // Compact container for the navigation bar (safe to use as Scaffold.bottomBar)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 4.dp)
    ) {
        // White curved background bar (like in your image)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(70.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(35.dp),
                    clip = false
                ),
            shape = RoundedCornerShape(35.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left two items
                for (i in 0..1) {
                    val item = navItems[i]
                    NavBarIconOnly(
                        item = item,
                        isSelected = currentRoute == item.route,
                        walletColor = walletColor,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentRoute = item.route
                            onItemSelected(item.route)
                        }
                    )
                }

                // Center space for FAB
                Spacer(modifier = Modifier.width(72.dp))

                // Right two items
                for (i in 2..3) {
                    val item = navItems[i]
                    NavBarIconOnly(
                        item = item,
                        isSelected = currentRoute == item.route,
                        walletColor = walletColor,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (item.route == "Planner") {
                                showPlannerDialog = true
                            } else {
                                currentRoute = item.route
                                onItemSelected(item.route)
                            }
                        }
                    )
                }
            }
        }

        // Centered FAB (like in your image)
        FloatingActionButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (showAddDialog || showExpenseDialog) {
                    showAddDialog = false
                    showExpenseDialog = false
                } else {
                    showAddDialog = true
                }
                onAddClick()
            },
            containerColor = walletColor,
            contentColor = Color.White,
            modifier = Modifier
                .size(64.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-32).dp)
                .scale(fabScale)
                .shadow(16.dp, CircleShape, clip = false)
                .zIndex(2f),
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 12.dp,
                pressedElevation = 16.dp
            )
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add",
                modifier = Modifier
                    .rotate(fabRotation)
                    .size(28.dp),
                tint = Color.White
            )
        }
    }

    // Use Dialogs (Compose) so they don't reflow the bottomBar when shown
    if (showPlannerDialog) {
        Dialog(
            onDismissRequest = { showPlannerDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)               // wider
                    .heightIn(max = 560.dp)            // allow taller content on large screens
                    .wrapContentHeight()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
            ) {
                PlannerDialog(
                    walletColor = walletColor,
                    onDismiss = { showPlannerDialog = false }
                )
            }
        }
    }

    if (showAddDialog) {
        Dialog(
            onDismissRequest = { showAddDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 520.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
            ) {
                AddNewDialog(
                    walletColor = walletColor,
                    expenseColor = expenseColors.primary,
                    onDismiss = { showAddDialog = false },
                    onIncomeClick = {
                        showAddDialog = false
                        context.startActivity(Intent(context, AddIncomeActivity::class.java))
                    },
                    onExpenseClick = {
                        showAddDialog = false
                        showExpenseDialog = true
                    }
                )
            }
        }
    }

    if (showExpenseDialog) {
        Dialog(
            onDismissRequest = { showExpenseDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 560.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
            ) {
                AddExpenseDialog(
                    walletColor = walletColor,
                    expenseColors = expenseColors,
                    onDismiss = { showExpenseDialog = false },
                    onManualClick = {
                        showExpenseDialog = false
                        val intent = Intent(context, AddExpenseActivity::class.java)
                        context.startActivity(intent)
                        if (context is Activity) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                context.overrideActivityTransition(
                                    Activity.OVERRIDE_TRANSITION_OPEN,
                                    0,
                                    0
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                context.overridePendingTransition(0, 0)
                            }
                        }
                    }
                )
            }
        }
    }
}

// PART 2: Navigation Item Component (ICON ONLY - like in your image)

@Composable
fun NavBarIconOnly(
    item: NavItem,
    isSelected: Boolean,
    walletColor: Color,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.1f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nav_item_scale"
    )

    val iconTint by animateColorAsState(
        targetValue = if (isSelected) walletColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "icon_tint"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        // Background circle for selected item (optional, like in the image)
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = walletColor.copy(alpha = 0.15f),
                        shape = CircleShape
                    )
            )
        }

        Icon(
            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
            contentDescription = item.label,
            tint = iconTint,
            modifier = Modifier
                .size(26.dp)
                .scale(scale)
        )
    }
}

// Keep all your existing dialog components below (they stay the same)

@Composable
fun PlannerDialog(
    walletColor: Color,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Financial Planner",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose your planning tool",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Surface(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDismiss()
                    },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Flag,
                title = "Goals",
                description = "Set and track financial goals",
                backgroundColor = walletColor.copy(alpha = 0.08f),
                iconColor = walletColor,
                gradientColors = listOf(
                    walletColor.copy(alpha = 0.15f),
                    walletColor.copy(alpha = 0.05f)
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDismiss()
                    context.startActivity(Intent(context, GoalsActivity::class.java))
                }
            )
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.AccountBalanceWallet,
                title = "Budget",
                description = "Manage monthly budget",
                backgroundColor = Color(0xFF00BCD4).copy(alpha = 0.08f),
                iconColor = Color(0xFF00BCD4),
                gradientColors = listOf(
                    Color(0xFF00BCD4).copy(alpha = 0.15f),
                    Color(0xFF00BCD4).copy(alpha = 0.05f)
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDismiss()
                    context.startActivity(Intent(context, BudgetActivity::class.java))
                }
            )
        }
    }
}

@Composable
fun AddNewDialog(
    walletColor: Color,
    expenseColor: Color,
    onDismiss: () -> Unit,
    onIncomeClick: () -> Unit,
    onExpenseClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Add Transaction",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Record your financial activity",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Surface(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDismiss()
                    },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.AttachMoney,
                title = "Income",
                description = "Add money received",
                backgroundColor = Color(0xFF4CAF50).copy(alpha = 0.08f),
                iconColor = Color(0xFF4CAF50),
                gradientColors = listOf(
                    Color(0xFF4CAF50).copy(alpha = 0.15f),
                    Color(0xFF4CAF50).copy(alpha = 0.05f)
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onIncomeClick()
                }
            )
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.MoneyOff,
                title = "Expense",
                description = "Add money spent",
                backgroundColor = expenseColor.copy(alpha = 0.08f),
                iconColor = expenseColor,
                gradientColors = listOf(
                    expenseColor.copy(alpha = 0.15f),
                    expenseColor.copy(alpha = 0.05f)
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onExpenseClick()
                }
            )
        }
    }
}

@Composable
fun AddExpenseDialog(
    walletColor: Color,
    expenseColors: ExpenseColors,
    onDismiss: () -> Unit,
    onManualClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Add Expense",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose input method",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Surface(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDismiss()
                    },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.CameraAlt,
                title = "Scan",
                description = "Capture receipt with camera",
                backgroundColor = walletColor.copy(alpha = 0.08f),
                iconColor = walletColor,
                gradientColors = listOf(
                    walletColor.copy(alpha = 0.15f),
                    walletColor.copy(alpha = 0.05f)
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDismiss()
                    val intent = Intent(context, com.kishan.trackeasy.ScanBillActivity::class.java)
                    context.startActivity(intent)
                    if (context is Activity) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            context.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
                        } else {
                            @Suppress("DEPRECATION")
                            context.overridePendingTransition(0, 0)
                        }
                    }
                }
            )
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Edit,
                title = "Manual",
                description = "Enter details manually",
                backgroundColor = Color(0xFF673AB7).copy(alpha = 0.08f),
                iconColor = Color(0xFF673AB7),
                gradientColors = listOf(
                    Color(0xFF673AB7).copy(alpha = 0.15f),
                    Color(0xFF673AB7).copy(alpha = 0.05f)
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDismiss()
                    onManualClick()
                }
            )
        }
    }
}

@Composable
fun PlannerOptionCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    description: String,
    backgroundColor: Color,
    iconColor: Color,
    gradientColors: List<Color> = listOf(backgroundColor, backgroundColor),
    onClick: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_scale"
    )

    Surface(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                isPressed = true
                onClick()
            },
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    brush = Brush.verticalGradient(
                        colors = gradientColors
                    )
                )
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(
                            color = iconColor.copy(alpha = 0.15f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

// Firestore color helpers
private suspend fun fetchExpenseColors(onColorsLoaded: (ExpenseColors) -> Unit) {
    try {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        val expenseSettingsDoc = db.collection("users")
            .document(userId)
            .collection("settings")
            .document("expenseColors")
            .get()
            .await()

        if (expenseSettingsDoc.exists()) {
            val primaryHex = expenseSettingsDoc.getString("primary") ?: "#FF5252"
            val secondaryHex = expenseSettingsDoc.getString("secondary") ?: "#FF8A80"
            val backgroundHex = expenseSettingsDoc.getString("background") ?: "#FFEBEE"

            onColorsLoaded(
                ExpenseColors(
                    primary = Color(android.graphics.Color.parseColor(primaryHex)),
                    secondary = Color(android.graphics.Color.parseColor(secondaryHex)),
                    background = Color(android.graphics.Color.parseColor(backgroundHex))
                )
            )
        } else {
            val walletDoc = db.collection("users")
                .document(userId)
                .collection("wallets")
                .limit(1)
                .get()
                .await()

            if (!walletDoc.isEmpty) {
                val walletColor = walletDoc.documents[0].getString("color") ?: "#4CAF50"
                val walletColorInt = android.graphics.Color.parseColor(walletColor)
                val expenseColor = generateExpenseColor(walletColorInt)

                onColorsLoaded(
                    ExpenseColors(
                        primary = Color(expenseColor),
                        secondary = Color(expenseColor).copy(alpha = 0.7f),
                        background = Color(expenseColor).copy(alpha = 0.1f)
                    )
                )
            } else {
                onColorsLoaded(ExpenseColors())
            }
        }
    } catch (e: Exception) {
        onColorsLoaded(ExpenseColors())
    }
}

private fun generateExpenseColor(walletColor: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(walletColor, hsv)

    val currentHue = hsv[0]
    val redHue = 0f
    val orangeHue = 30f

    val newHue = when {
        currentHue < 60 -> redHue
        currentHue < 180 -> orangeHue
        else -> redHue
    }

    hsv[0] = newHue
    hsv[1] = minOf(hsv[1] * 1.1f, 1f)
    hsv[2] = minOf(hsv[2] * 0.95f, 1f)

    return android.graphics.Color.HSVToColor(hsv)
}

private fun inferRouteFromActivity(activity: Activity?): String? {
    if (activity == null) return null
    val className = activity::class.simpleName ?: return null
    return when {
        className.contains("MainActivity", ignoreCase = true) -> "Home"
        className.contains("Analytics", ignoreCase = true) -> "Analytics"
        className.contains("Goal", ignoreCase = true) || className.contains("Goals", ignoreCase = true) -> "Planner"
        className.contains("Budget", ignoreCase = true) -> "Planner"
        className.contains("Profile", ignoreCase = true) -> "Profile"
        else -> null
    }
}
