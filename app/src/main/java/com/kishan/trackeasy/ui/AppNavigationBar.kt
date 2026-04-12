package com.kishan.trackeasy.ui.components

import com.kishan.trackeasy.budget.BudgetActivity
import com.kishan.trackeasy.expense.AddExpenseActivity
import com.kishan.trackeasy.goals.GoalsActivity
import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.income.AddIncomeActivity
import com.kishan.trackeasy.recurring.RecurringActivity
import com.kishan.trackeasy.scan.ScanBillActivity

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.graphics.BlurMaskFilter
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import com.kishan.trackeasy.ui.components.debouncedClickable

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

/* ==================== LIQUID GLASS NAV BAR ==================== */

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

    // CRITICAL FIX: Base dark/light mode on the actual app theme, not the system setting!
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f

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
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val navItems = listOf(
        NavItem("Home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
        NavItem("Analytics", "Analytics", Icons.Filled.BarChart, Icons.Outlined.BarChart),
        NavItem("Planner", "Planner", Icons.Filled.Flag, Icons.Outlined.Flag),
        NavItem("Profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    )

    val isFabActive = showAddDialog || showExpenseDialog
    val fabRotation by animateFloatAsState(
        targetValue = if (isFabActive) 45f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "fab_rotation"
    )
    val fabScale by animateFloatAsState(
        targetValue = if (isFabActive) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "fab_scale"
    )
    val fabElevation by animateDpAsState(
        targetValue = if (isFabActive) 6.dp else 20.dp,
        animationSpec = tween(300),
        label = "fab_elevation"
    )

    // -- Theme-aware Liquid Glass tokens --------------------------------------
    val glassBg     = if (isDarkTheme) Color(0xF00D0D0D) else Color(0xFBFFFFFF)  // Bright white in light mode
    val glassStroke = if (isDarkTheme) Color(0x2EFFFFFF) else Color(0x40000000)  // Darker border in light mode for contrast
    val glassShine  = if (isDarkTheme) Color(0x12FFFFFF) else Color(0x80FFFFFF)  // Stronger shine in light mode
    val glassBottom = if (isDarkTheme) Color(0x0AFFFFFF) else Color(0x08000000)

    // Clean shadow for light mode instead of a muddy colored shadow
    val shadowColor  = if (isDarkTheme) Color(0xFF000000) else Color(0xFF999999)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // -- Glow halo behind pill ------------------------------------------
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(68.dp)
                .coloredShadow(
                    color = shadowColor.copy(alpha = if (isDarkTheme) 0.25f else 0.15f),
                    borderRadius = 34.dp,
                    blurRadius = 28.dp,
                    offsetY = 6.dp
                )
        )

        // -- Glass Pill ----------------------------------------------------
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(glassBg)
                // Top shine stripe
                .background(
                    Brush.verticalGradient(
                        0.0f to glassShine,
                        0.45f to Color.Transparent
                    )
                )
                // Bottom depth strip
                .background(
                    Brush.verticalGradient(
                        0.65f to Color.Transparent,
                        1.0f to glassBottom
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0f to glassStroke,
                        1f to glassStroke.copy(alpha = 0.05f)
                    ),
                    shape = RoundedCornerShape(34.dp)
                )
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left nav items
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    navItems.subList(0, 2).forEach { item ->
                        GlassNavItem(
                            item = item,
                            isSelected = currentRoute == item.route,
                            walletColor = walletColor,
                            isDarkTheme = isDarkTheme,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentRoute = item.route
                                onItemSelected(item.route)
                            }
                        )
                    }
                }

                // FAB cutout space
                Spacer(modifier = Modifier.width(76.dp))

                // Right nav items
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    navItems.subList(2, 4).forEach { item ->
                        GlassNavItem(
                            item = item,
                            isSelected = currentRoute == item.route,
                            walletColor = walletColor,
                            isDarkTheme = isDarkTheme,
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
        }

        // -- Floating Action Button ----------------------------------------
        Box(
            modifier = Modifier
                .size(62.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-20).dp)
                .scale(fabScale)
                .zIndex(10f)
                .coloredShadow(
                    color = walletColor.copy(alpha = 0.55f),
                    borderRadius = 31.dp,
                    blurRadius = fabElevation + 8.dp,
                    offsetY = 4.dp
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            lighten(walletColor, 0.15f),
                            walletColor,
                            darken(walletColor, 0.08f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                    )
                )
                // Shine overlay
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.25f),
                        0.45f to Color.Transparent
                    )
                )
                .debouncedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (showAddDialog || showExpenseDialog) {
                        showAddDialog = false; showExpenseDialog = false
                    } else {
                        showAddDialog = true
                    }
                },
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

    // -- Dialogs --------------------------------------------------------------
    val dialogProps = DialogProperties(
        usePlatformDefaultWidth = false,
        dismissOnClickOutside = false,
        dismissOnBackPress = true
    )

    if (showPlannerDialog) {
        Dialog(onDismissRequest = { showPlannerDialog = false }, properties = dialogProps) {
            PremiumDialogContainer(
                title = "Financial Planner",
                subtitle = "Choose your planning tool",
                walletColor = walletColor,
                isDarkTheme = isDarkTheme,
                onDismiss = { showPlannerDialog = false }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlannerOptionCard(
                        modifier = Modifier.weight(1f), icon = Icons.Default.Flag,
                        title = "Goals", description = "Set & track financial goals",
                        backgroundColor = walletColor,
                        isDarkTheme = isDarkTheme,
                        onClick = { showPlannerDialog = false; context.startActivity(Intent(context, GoalsActivity::class.java)) }
                    )
                    PlannerOptionCard(
                        modifier = Modifier.weight(1f), icon = Icons.Default.AccountBalanceWallet,
                        title = "Budget", description = "Manage spending limits",
                        backgroundColor = Color(0xFF00BCD4),
                        isDarkTheme = isDarkTheme,
                        onClick = { showPlannerDialog = false; context.startActivity(Intent(context, BudgetActivity::class.java)) }
                    )
                }
                Spacer(Modifier.height(14.dp))
                PlannerOptionCard(
                    modifier = Modifier.fillMaxWidth(), icon = Icons.Default.Autorenew,
                    title = "Recurring", description = "Automate repeating income & expenses",
                    backgroundColor = Color(0xFFFF9800),
                    isDarkTheme = isDarkTheme,
                    onClick = { showPlannerDialog = false; context.startActivity(Intent(context, RecurringActivity::class.java)) }
                )
            }
        }
    }

    if (showAddDialog) {
        Dialog(onDismissRequest = { showAddDialog = false }, properties = dialogProps) {
            PremiumDialogContainer(
                title = "Add Transaction",
                subtitle = "Record your financial activity",
                walletColor = walletColor,
                isDarkTheme = isDarkTheme,
                onDismiss = { showAddDialog = false }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlannerOptionCard(
                        modifier = Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.TrendingUp,
                        title = "Income", description = "Add money in",
                        backgroundColor = Color(0xFF4CAF50),
                        isDarkTheme = isDarkTheme,
                        onClick = { showAddDialog = false; context.startActivity(Intent(context, AddIncomeActivity::class.java)) }
                    )
                    PlannerOptionCard(
                        modifier = Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.TrendingDown,
                        title = "Expense", description = "Add money out",
                        backgroundColor = expenseColors.primary,
                        isDarkTheme = isDarkTheme,
                        onClick = { showAddDialog = false; showExpenseDialog = true }
                    )
                }
            }
        }
    }

    if (showExpenseDialog) {
        Dialog(onDismissRequest = { showExpenseDialog = false }, properties = dialogProps) {
            PremiumDialogContainer(
                title = "Add Expense",
                subtitle = "Choose input method",
                walletColor = walletColor,
                isDarkTheme = isDarkTheme,
                onDismiss = { showExpenseDialog = false }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlannerOptionCard(
                        modifier = Modifier.weight(1f), icon = Icons.Default.CameraAlt,
                        title = "Scan", description = "Capture receipt",
                        backgroundColor = walletColor,
                        isDarkTheme = isDarkTheme,
                        onClick = { showExpenseDialog = false; context.startActivity(Intent(context, ScanBillActivity::class.java)) }
                    )
                    PlannerOptionCard(
                        modifier = Modifier.weight(1f), icon = Icons.Default.Edit,
                        title = "Manual", description = "Enter details",
                        backgroundColor = Color(0xFF673AB7),
                        isDarkTheme = isDarkTheme,
                        onClick = { showExpenseDialog = false; context.startActivity(Intent(context, AddExpenseActivity::class.java)) }
                    )
                }
            }
        }
    }
}

/* ==================== GLASS NAV ITEM ==================== */

@Composable
fun GlassNavItem(
    item: NavItem,
    isSelected: Boolean,
    walletColor: Color,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val itemScale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "nav_scale"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isSelected) walletColor else
            if (isDarkTheme) Color(0xFF8A8A8A) else Color(0xFF9E9E9E),
        animationSpec = tween(250, easing = EaseInOutCubic),
        label = "icon_tint"
    )
    val pillBg = walletColor.copy(alpha = if (isDarkTheme) 0.18f else 0.12f)

    Column(
        modifier = Modifier
            .width(60.dp)
            .clip(RoundedCornerShape(18.dp))
            .debouncedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Pill indicator + icon
        Box(
            modifier = Modifier
                .size(44.dp)
                .scale(itemScale),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            color = pillBg,
                            shape = RoundedCornerShape(14.dp)
                        )
                )
            }

            Icon(
                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }

        AnimatedVisibility(
            visible = isSelected,
            enter = scaleIn(spring(0.4f, Spring.StiffnessMediumLow)) + fadeIn(tween(200)),
            exit = scaleOut(tween(150)) + fadeOut(tween(150))
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .size(4.dp)
                    .background(walletColor, CircleShape)
            )
        }
        if (!isSelected) Spacer(Modifier.height(7.dp))
    }
}

/* ==================== PREMIUM DIALOG CONTAINER ==================== */

@Composable
fun PremiumDialogContainer(
    title: String,
    subtitle: String,
    walletColor: Color,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val haptics = LocalHapticFeedback.current

    val cardBg     = if (isDarkTheme) Color(0xFF161616) else Color(0xFFFFFFFF)
    val cardStroke = if (isDarkTheme) Color(0x22FFFFFF) else Color(0x1A000000)
    val shineColor = if (isDarkTheme) Color(0x0EFFFFFF) else Color(0x30FFFFFF)

    Box(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .wrapContentHeight()
            .coloredShadow(
                color = if (isDarkTheme) walletColor.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.15f),
                borderRadius = 32.dp,
                blurRadius = 30.dp,
                offsetY = 8.dp
            )
            .clip(RoundedCornerShape(32.dp))
            .background(cardBg)
            .background(Brush.verticalGradient(0f to shineColor, 0.4f to Color.Transparent))
            .border(1.dp, Brush.verticalGradient(0f to cardStroke, 1f to cardStroke.copy(alpha = 0.1f)), RoundedCornerShape(32.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .height(3.dp)
                            .background(walletColor, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDarkTheme) Color.White else Color(0xFF1A1A1A)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDarkTheme) Color(0xFF909090) else Color(0xFF6E6E6E)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDarkTheme) Color(0xFF2A2A2A) else Color(0xFFF0F0F0)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        modifier = Modifier.size(16.dp),
                        tint = if (isDarkTheme) Color(0xFFAAAAAA) else Color(0xFF666666)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.3f to (if (isDarkTheme) Color(0xFF2E2E2E) else Color(0xFFE0E0E0)),
                            0.7f to (if (isDarkTheme) Color(0xFF2E2E2E) else Color(0xFFE0E0E0)),
                            1f to Color.Transparent
                        )
                    )
            )
            Spacer(Modifier.height(20.dp))

            content()
        }
    }
}

/* ==================== PREMIUM OPTION CARD ==================== */

@Composable
fun PlannerOptionCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    description: String,
    backgroundColor: Color,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "card_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (isDarkTheme) backgroundColor.copy(alpha = 0.10f)
                else backgroundColor.copy(alpha = 0.07f)
            )
            .border(
                1.dp,
                if (isDarkTheme) backgroundColor.copy(alpha = 0.22f) else backgroundColor.copy(alpha = 0.18f),
                RoundedCornerShape(22.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                isPressed = true
                onClick()
            }
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(backgroundColor.copy(alpha = 0.22f), backgroundColor.copy(alpha = 0.08f))
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    tint = backgroundColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isDarkTheme) Color.White else Color(0xFF1A1A1A),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = if (isDarkTheme) Color(0xFF8A8A8A) else Color(0xFF6E6E6E),
                textAlign = TextAlign.Center,
                lineHeight = 15.sp
            )
        }
    }

    LaunchedEffect(isPressed) {
        if (isPressed) { delay(120); isPressed = false }
    }
}

/* ==================== UTILS & HELPERS ==================== */

fun Modifier.coloredShadow(
    color: Color,
    borderRadius: Dp = 0.dp,
    blurRadius: Dp = 20.dp,
    offsetY: Dp = 0.dp,
    offsetX: Dp = 0.dp,
    spread: Dp = 0.dp
): Modifier = this.drawBehind {
    this.drawIntoCanvas {
        val paint = Paint()
        val frameworkPaint = paint.asFrameworkPaint()
        val spreadPixel = spread.toPx()
        val leftPixel = (0f - spreadPixel) + offsetX.toPx()
        val topPixel = (0f - spreadPixel) + offsetY.toPx()
        val rightPixel = (this.size.width + spreadPixel)
        val bottomPixel = (this.size.height + spreadPixel)

        if (blurRadius != 0.dp) {
            frameworkPaint.maskFilter = BlurMaskFilter(blurRadius.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        frameworkPaint.color = color.toArgb()
        it.drawRoundRect(
            left = leftPixel,
            top = topPixel,
            right = rightPixel,
            bottom = bottomPixel,
            radiusX = borderRadius.toPx(),
            radiusY = borderRadius.toPx(),
            paint = paint
        )
    }
}

fun lighten(color: Color, factor: Float): Color {
    return Color(
        red = (color.red + (1f - color.red) * factor).coerceIn(0f, 1f),
        green = (color.green + (1f - color.green) * factor).coerceIn(0f, 1f),
        blue = (color.blue + (1f - color.blue) * factor).coerceIn(0f, 1f),
        alpha = color.alpha
    )
}

fun darken(color: Color, factor: Float): Color {
    return Color(
        red = (color.red * (1f - factor)).coerceIn(0f, 1f),
        green = (color.green * (1f - factor)).coerceIn(0f, 1f),
        blue = (color.blue * (1f - factor)).coerceIn(0f, 1f),
        alpha = color.alpha
    )
}

private suspend fun fetchExpenseColors(onColorsLoaded: (ExpenseColors) -> Unit) {
    try {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()
        val doc = db.collection("users").document(userId)
            .collection("settings").document("expenseColors").get().await()

        if (doc.exists()) {
            val p = doc.getString("primary") ?: "#FF5252"
            val s = doc.getString("secondary") ?: "#FF8A80"
            val b = doc.getString("background") ?: "#FFEBEE"
            onColorsLoaded(ExpenseColors(
                Color(android.graphics.Color.parseColor(p)),
                Color(android.graphics.Color.parseColor(s)),
                Color(android.graphics.Color.parseColor(b))
            ))
        } else {
            val walletDoc = db.collection("users").document(userId).get().await()
            val hex = walletDoc.getString("walletColor") ?: "#4CAF50"
            val int = try { android.graphics.Color.parseColor(hex) } catch (e: Exception) { android.graphics.Color.parseColor("#4CAF50") }
            val exp = generateExpenseColor(int)
            onColorsLoaded(ExpenseColors(Color(exp), Color(exp).copy(alpha = 0.7f), Color(exp).copy(alpha = 0.1f)))
        }
    } catch (e: Exception) {
        onColorsLoaded(ExpenseColors())
    }
}

private fun generateExpenseColor(walletColor: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(walletColor, hsv)
    val h = hsv[0]
    hsv[0] = when { h < 60 -> 0f; h < 180 -> 30f; else -> 0f }
    hsv[1] = minOf(hsv[1] * 1.1f, 1f)
    hsv[2] = minOf(hsv[2] * 0.95f, 1f)
    return android.graphics.Color.HSVToColor(hsv)
}

private fun inferRouteFromActivity(activity: Activity?): String? {
    if (activity == null) return null
    val name = activity::class.simpleName ?: return null
    return when {
        name.contains("MainActivity", true) -> "Home"
        name.contains("Analytics", true) -> "Analytics"
        name.contains("Goal", true) || name.contains("Budget", true) -> "Planner"
        name.contains("Profile", true) -> "Profile"
        else -> null
    }
}
