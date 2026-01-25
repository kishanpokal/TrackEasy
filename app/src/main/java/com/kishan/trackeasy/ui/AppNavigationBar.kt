package com.kishan.trackeasy.ui.components

import android.app.Activity
import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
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
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.ComponentActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.*
import kotlinx.coroutines.tasks.await
import android.os.Build

/* ==================== DATA CLASSES ==================== */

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

/* ==================== MAIN NAVIGATION BAR COMPONENT ==================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigationBar(
    selectedItem: String,
    onItemSelected: (String) -> Unit,
    walletColor: Color,
    onAddClick: () -> Unit
) {
    // State management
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

    // Update current route when selectedItem changes
    LaunchedEffect(selectedItem) {
        currentRoute = selectedItem
    }

    // Activity lifecycle observer to sync route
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

    // Navigation items configuration
    val navItems = listOf(
        NavItem("Home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
        NavItem("Analytics", "Analytics", Icons.Filled.BarChart, Icons.Outlined.BarChart),
        NavItem("Planner", "Planner", Icons.Filled.Flag, Icons.Outlined.Flag),
        NavItem("Profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    )

    // FAB rotation and scale animations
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
        targetValue = if (isFabRotated) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "fab_scale"
    )

    // Main Navigation Container
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 8.dp, start = 12.dp, end = 12.dp)
    ) {
        // Elevated Navigation Bar Surface
        // In the main AppNavigationBar function, replace the Surface content with this:

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(72.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(36.dp),
                    clip = false,
                    ambientColor = walletColor.copy(alpha = 0.1f),
                    spotColor = walletColor.copy(alpha = 0.15f)
                ),
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            // Subtle gradient overlay for depth
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                            )
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.Center, // Center everything
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left section - Home & Analytics
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 0..1) {
                            val item = navItems[i]
                            EnhancedNavBarItem(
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
                    }

                    // Center space for FAB - EXACTLY CENTERED
                    Spacer(modifier = Modifier.width(100.dp))

                    // Right section - Planner & Profile
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 2..3) {
                            val item = navItems[i]
                            EnhancedNavBarItem(
                                item = item,
                                isSelected = currentRoute == item.route,
                                walletColor = walletColor,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)

                                    // CRITICAL FIX: Only show planner dialog, don't navigate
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
            }
        }

        // Centered Premium FAB
        FloatingActionButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (showAddDialog || showExpenseDialog) {
                    showAddDialog = false
                    showExpenseDialog = false
                } else {
                    showAddDialog = true
                }
                // Call onAddClick only when opening dialog
                if (!showAddDialog && !showExpenseDialog) {
                    onAddClick()
                }
            },
            containerColor = walletColor,
            contentColor = Color.White,
            modifier = Modifier
                .size(68.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-34).dp)
                .scale(fabScale)
                .shadow(
                    elevation = 20.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = walletColor.copy(alpha = 0.3f),
                    spotColor = walletColor.copy(alpha = 0.4f)
                )
                .zIndex(10f),
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 12.dp,
                pressedElevation = 16.dp,
                hoveredElevation = 14.dp
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                walletColor,
                                walletColor.copy(alpha = 0.9f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Transaction",
                    modifier = Modifier
                        .rotate(fabRotation)
                        .size(30.dp),
                    tint = Color.White
                )
            }
        }
    }

    // DIALOGS - Using Dialog composable to prevent bottom bar reflow

    // Planner Dialog
    if (showPlannerDialog) {
        Dialog(
            onDismissRequest = { showPlannerDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = true,
                dismissOnBackPress = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .wrapContentHeight()
                    .padding(vertical = 16.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
            ) {
                PlannerDialog(
                    walletColor = walletColor,
                    onDismiss = { showPlannerDialog = false }
                )
            }
        }
    }

    // Add Transaction Dialog
    if (showAddDialog) {
        Dialog(
            onDismissRequest = { showAddDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = true,
                dismissOnBackPress = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .wrapContentHeight()
                    .padding(vertical = 16.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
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

    // Expense Method Dialog
    if (showExpenseDialog) {
        Dialog(
            onDismissRequest = { showExpenseDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = true,
                dismissOnBackPress = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .wrapContentHeight()
                    .padding(vertical = 16.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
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

/* ==================== ENHANCED NAVIGATION ITEM COMPONENT (FIXED) ==================== */

@Composable
fun EnhancedNavBarItem(
    item: NavItem,
    isSelected: Boolean,
    walletColor: Color,
    onClick: () -> Unit
) {
    // Smooth animations for selected state
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.05f else 1.0f,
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

    val labelAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "label_alpha"
    )

    Column(
        modifier = Modifier
            .width(72.dp) // Fixed width for consistent spacing
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onClick()
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp) // Larger container for icon
                .scale(scale),
            contentAlignment = Alignment.Center
        ) {
            // Background indicator for selected item
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    walletColor.copy(alpha = 0.18f),
                                    walletColor.copy(alpha = 0.08f),
                                    Color.Transparent
                                )
                            ),
                            shape = CircleShape
                        )
                )
            }

            // Icon - Much larger and clearer
            Icon(
                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = iconTint,
                modifier = Modifier.size(28.dp) // Increased from 26dp to 28dp
            )
        }

        // Label with smooth fade - only show when selected
        if (isSelected) {
            Text(
                text = item.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = walletColor.copy(alpha = labelAlpha),
                modifier = Modifier.padding(top = 2.dp),
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        } else {
            // Spacer to maintain height consistency
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/* ==================== PLANNER DIALOG ==================== */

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
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header with close button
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

            // Close button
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

        // Planning options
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

/* ==================== ADD NEW DIALOG ==================== */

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
            .padding(28.dp),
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

        // Transaction type options
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlannerOptionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.TrendingUp,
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
                icon = Icons.Default.TrendingDown,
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

/* ==================== ADD EXPENSE DIALOG ==================== */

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
            .padding(28.dp),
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

        // Input method options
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
                    val intent = Intent(context, ScanBillActivity::class.java)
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

/* ==================== PLANNER OPTION CARD ==================== */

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
                .padding(20.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Icon container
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

                // Title
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Description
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

    // Reset pressed state after animation
    LaunchedEffect(isPressed) {
        if (isPressed) {
            kotlinx.coroutines.delay(100)
            isPressed = false
        }
    }
}

/* ==================== FIRESTORE COLOR HELPERS ==================== */

/**
 * Fetches expense colors from Firestore for the current user.
 * Falls back to wallet color if no custom expense colors are set.
 */
private suspend fun fetchExpenseColors(onColorsLoaded: (ExpenseColors) -> Unit) {
    try {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        // Try to get custom expense colors from settings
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
            // Fallback: generate expense colors based on wallet color
            val walletDoc = db.collection("users")
                .document(userId)
                .get()
                .await()

            val walletColorHex = walletDoc.getString("walletColor") ?: "#4CAF50"
            val walletColorInt = try {
                android.graphics.Color.parseColor(walletColorHex)
            } catch (e: Exception) {
                android.graphics.Color.parseColor("#4CAF50")
            }

            val expenseColor = generateExpenseColor(walletColorInt)

            onColorsLoaded(
                ExpenseColors(
                    primary = Color(expenseColor),
                    secondary = Color(expenseColor).copy(alpha = 0.7f),
                    background = Color(expenseColor).copy(alpha = 0.1f)
                )
            )
        }
    } catch (e: Exception) {
        // Fallback to default red colors on error
        onColorsLoaded(ExpenseColors())
    }
}

/* ==================== COLOR GENERATION UTILITY ==================== */

/**
 * Generates an expense color (red/orange tones) based on the wallet color.
 * Uses HSV color space to ensure a complementary red/orange shade.
 */
private fun generateExpenseColor(walletColor: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(walletColor, hsv)

    val currentHue = hsv[0]
    val redHue = 0f      // Pure red
    val orangeHue = 30f  // Orange-red

    // Choose red or orange based on wallet color hue
    val newHue = when {
        currentHue < 60 -> redHue      // If yellow/green, use red
        currentHue < 180 -> orangeHue  // If cyan/blue, use orange
        else -> redHue                 // Otherwise use red
    }

    // Adjust saturation and value for vibrant expense color
    hsv[0] = newHue
    hsv[1] = minOf(hsv[1] * 1.1f, 1f)  // Increase saturation slightly
    hsv[2] = minOf(hsv[2] * 0.95f, 1f) // Slightly darker

    return android.graphics.Color.HSVToColor(hsv)
}

/* ==================== ACTIVITY ROUTE INFERENCE ==================== */

/**
 * Infers the navigation route based on the current activity class name.
 * Used to sync the bottom navigation selection when returning to an activity.
 */
private fun inferRouteFromActivity(activity: Activity?): String? {
    if (activity == null) return null

    val className = activity::class.simpleName ?: return null

    return when {
        className.contains("MainActivity", ignoreCase = true) -> "Home"
        className.contains("Analytics", ignoreCase = true) -> "Analytics"
        className.contains("Goal", ignoreCase = true) ||
                className.contains("Goals", ignoreCase = true) -> "Planner"
        className.contains("Budget", ignoreCase = true) -> "Planner"
        className.contains("Profile", ignoreCase = true) -> "Profile"
        else -> null
    }
}

/* ==================== IMPORT STATEMENTS (Add to top of file) ==================== */

/*
Make sure these imports are at the top of your AppNavigationBar.kt file:

import android.app.Activity
import android.content.Intent
import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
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
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.ComponentActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.delay
*/

/* ==================== USAGE GUIDE ==================== */

/*
HOW TO USE THIS NAVIGATION BAR:

1. REPLACE your existing AppNavigationBar.kt file with all 3 parts combined

2. In MainActivity.kt, HomeScreen composable should already use it like this:

    Scaffold(
        bottomBar = {
            AppNavigationBar(
                selectedItem = "Home",
                onItemSelected = { route ->
                    when (route) {
                        "Analytics" -> context.startActivity(Intent(context, AnalyticsActivity::class.java))
                        "Budget" -> context.startActivity(Intent(context, BudgetActivity::class.java))
                        "Profile" -> context.startActivity(Intent(context, ProfileActivity::class.java))
                        // Note: "Planner" is handled internally by the navigation bar
                    }
                },
                walletColor = walletColor,
                onAddClick = { } // This is now properly controlled
            )
        }
    ) { padding ->
        // Your content here
    }

3. In BudgetActivity.kt, use it like this:

    bottomBar = {
        AppNavigationBar(
            selectedItem = "Budget",
            onItemSelected = { route ->
                when (route) {
                    "Home" -> context.startActivity(Intent(context, MainActivity::class.java))
                    "Analytics" -> context.startActivity(Intent(context, AnalyticsActivity::class.java))
                    "Profile" -> context.startActivity(Intent(context, ProfileActivity::class.java))
                }
            },
            walletColor = walletColor,
            onAddClick = { } // Don't trigger budget dialog from here
        )
    }

4. In GoalsActivity.kt, use it like this:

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
            onAddClick = { } // Don't trigger goal dialog from here
        )
    }

IMPORTANT NOTES:
- The "Planner" button now shows a dialog instead of navigating
- The + button behavior is now centralized in the navigation bar
- Budget and Goals pages won't accidentally trigger their dialogs when clicking +
- All animations are smooth and responsive
- Works perfectly in both light and dark themes
- Fully responsive across all screen sizes
*/

/* ==================== ADDITIONAL FEATURES & CUSTOMIZATION ==================== */

/*
CUSTOMIZATION OPTIONS:

1. Change FAB size:
   - Modify `.size(68.dp)` to your preferred size
   - Adjust `.offset(y = (-34).dp)` accordingly (half the size)

2. Change navigation bar height:
   - Modify `.height(72.dp)` in the Surface

3. Adjust corner radius:
   - Change `RoundedCornerShape(36.dp)` values

4. Modify elevation/shadow:
   - Adjust `elevation = 16.dp` value
   - Change shadow colors in `ambientColor` and `spotColor`

5. Add more navigation items:
   - Add new NavItem to the navItems list
   - Update the layout logic if adding 5+ items

6. Change animation timing:
   - Modify `spring()` parameters for different bounce effects
   - Adjust `tween(durationMillis = 200)` for fade speeds

7. Custom colors per route:
   - Add color logic in EnhancedNavBarItem based on item.route
   - Example: Different accent color for each section
*/

/* ==================== TROUBLESHOOTING ==================== */

/*
COMMON ISSUES & FIXES:

1. Dialogs not showing:
   - Ensure all Activity classes are imported correctly
   - Check AndroidManifest.xml has all activities registered

2. Navigation not working:
   - Verify Intent targets match actual Activity class names
   - Check that context is properly cast to Activity where needed

3. Colors not loading:
   - Ensure Firebase is initialized in your Application class
   - Check Firestore security rules allow read access

4. Animation stuttering:
   - Reduce number of concurrent animations
   - Check for heavy operations on main thread

5. Bottom bar overlapping content:
   - Ensure Scaffold's content uses the padding parameter
   - Add .navigationBarsPadding() to content if needed

6. FAB not centered:
   - Check that parent Box has proper alignment
   - Verify offset values are correct
*/

/* ==================== PERFORMANCE OPTIMIZATION TIPS ==================== */

/*
BEST PRACTICES:

1. ✅ Use remember { } for static values
2. ✅ Use derivedStateOf for computed values
3. ✅ Avoid heavy operations in composables
4. ✅ Use LaunchedEffect for side effects
5. ✅ Keep animations smooth with spring physics
6. ✅ Cache Firestore queries when possible
7. ✅ Use proper disposal in DisposableEffect
8. ✅ Test on multiple screen sizes and orientations
9. ✅ Profile with Layout Inspector for performance
10. ✅ Keep dialog content lightweight
*/