package com.kishan.trackeasy.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.kishan.trackeasy.ai.TrendResult
class AiChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return

        setContent {
            var themeMode by remember { mutableStateOf("system") }
            var settingsLoaded by remember { mutableStateOf(false) }
            var currency by remember { mutableStateOf("₹") }

            LaunchedEffect(Unit) {
                FirebaseFirestore.getInstance().collection("users").document(uid).get()
                    .addOnSuccessListener { doc ->
                        themeMode = doc.getString("themeMode") ?: "system"
                        currency = doc.getString("currencySymbol") ?: "₹"
                        settingsLoaded = true
                    }
            }

            if (!settingsLoaded) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val parsedThemeMode = when (themeMode) { 
                    "dark" -> ThemeMode.DARK 
                    "amoled" -> ThemeMode.AMOLED 
                    else -> ThemeMode.LIGHT 
                }
                TrackEasyTheme(themeMode = parsedThemeMode) {
                    val nlp = remember { FinanceNlpEngine() }
                    val dataEngine = remember { FinanceDataEngine(uid) }
                    val viewModel = remember { AiChatViewModel(nlp, dataEngine, currency) }
                    
                    AiChatScreen(viewModel = viewModel, onBack = { finish() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(viewModel: AiChatViewModel, onBack: () -> Unit) {
    val messages by viewModel.messages.collectAsState()
    val isTyping by viewModel.isTyping.collectAsState()
    val pending by viewModel.pendingConfirmation.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isTyping) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TrackEasy AI") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.clearChat() }) {
                        Text("Clear", fontSize = 12.sp)
                    }
                }
            )
        },
        bottomBar = {
            if (pending != null) {
                ConfirmationBar(onConfirm = { viewModel.confirmAction(pending!!) }, onCancel = { viewModel.cancelAction() })
            } else {
                ChatInputBar(
                    suggestions = suggestions,
                    onSend = { viewModel.sendMessage(it) }
                )
            }
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages) { msg ->
                MessageBubble(msg)
            }
            if (isTyping) {
                item {
                    TypingBubble()
                }
            }
        }
    }
}

@Composable
fun MessageBubble(msg: AiMessage) {
    val isUser = msg is AiMessage.UserMessage
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        val bg = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        val textColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        
        Box(
            modifier = Modifier
                .fillMaxWidth(if (msg is AiMessage.UserMessage || msg is AiMessage.TextMessage) 0.85f else 0.95f)
                .background(bg, shape = RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            when (msg) {
                is AiMessage.UserMessage -> Text(msg.text, color = textColor)
                is AiMessage.TextMessage -> Text(msg.text, color = textColor)
                is AiMessage.ErrorMessage -> Text(msg.text, color = MaterialTheme.colorScheme.error)
                is AiMessage.PrivacyNotice -> Text(msg.text, color = textColor, fontSize = 12.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                is AiMessage.BalanceCard -> BalanceCardUi(msg)
                is AiMessage.SummaryCard -> SummaryCardUi(msg)
                is AiMessage.ConfirmationCard -> ConfirmationCardUi(msg)
                is AiMessage.SuccessCard -> Text("✅ ${msg.message}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                is AiMessage.CategoryChart -> CategoryChartUi(msg)
                is AiMessage.TopTransactionsCard -> TopTransactionsCardUi(msg)
                is AiMessage.BudgetStatusCard -> BudgetStatusCardUi(msg)
                is AiMessage.HealthScoreCard -> HealthScoreCardUi(msg)
                is AiMessage.ComparisonCard -> ComparisonCardUi(msg)
                is AiMessage.TrendChart -> TrendChartUi(msg)
                is AiMessage.ForecastCard -> ForecastCardUi(msg)
                else -> Text("Unsupported message format", color = textColor)
            }
        }
    }
}

@Composable
fun TypingBubble() {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Box(modifier = Modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
            .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            AiLogoAnimation(isThinking = true)
        }
    }
}

@Composable
fun ChatInputBar(suggestions: List<String>, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(modifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface)
        .padding(8.dp)) {
        
        // Chip suggestions
        if (text.isEmpty() && suggestions.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp)
            ) {
                items(suggestions) { sugg ->
                    AssistChip(
                        onClick = { onSend(sugg) },
                        label = { Text(sugg) }
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask about your finances...") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 3
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { 
                    if (text.isNotBlank()) {
                        onSend(text)
                        text = ""
                    }
                },
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp))
                    .size(48.dp)
            ) {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
fun ConfirmationBar(onConfirm: () -> Unit, onCancel: () -> Unit) {
    Column(modifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(16.dp)) {
        Text("Waiting for confirmation...", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = onCancel, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text("Cancel")
            }
            Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                Text("Confirm Save")
            }
        }
    }
}

// Minimal Card UIs for completion
@Composable
fun BalanceCardUi(msg: AiMessage.BalanceCard) {
    Column {
        Text("Current Balance", fontSize = 14.sp)
        Text("${msg.currency}${msg.balance}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}
@Composable
fun SummaryCardUi(msg: AiMessage.SummaryCard) {
    Column {
        Text("${msg.period.replaceFirstChar { it.uppercase() }} Summary", fontWeight = FontWeight.Bold)
        Text("Income: ${msg.currency}${msg.totalIncome}", color = Color(0xFF4CAF50))
        Text("Expense: ${msg.currency}${msg.totalExpense}", color = MaterialTheme.colorScheme.error)
        Text("Net: ${msg.currency}${msg.savings}", fontWeight = FontWeight.Bold)
    }
}
@Composable
fun ConfirmationCardUi(msg: AiMessage.ConfirmationCard) {
    Column {
        Text("Ready to save ${msg.request.type.replace("_", " ").lowercase()}:", fontWeight = FontWeight.Bold)
        Text("Amount: ${msg.currency}${msg.request.amount}")
        Text("Category: ${msg.request.category}")
        if (!msg.request.note.isNullOrBlank()) Text("Note: ${msg.request.note}")
    }
}
@Composable
fun TopTransactionsCardUi(msg: AiMessage.TopTransactionsCard) {
    Column {
        Text("Top Transactions", fontWeight = FontWeight.Bold)
        msg.transactions.forEach {
            Text("${it.category}: ${msg.currency}${it.amount}", fontSize = 14.sp)
        }
    }
}
@Composable
fun BudgetStatusCardUi(msg: AiMessage.BudgetStatusCard) {
    Column {
        Text("Budget Status", fontWeight = FontWeight.Bold)
        msg.budgets.forEach {
            Text("${it.category}: ${msg.currency}${it.spentAmount} / ${msg.currency}${it.limitAmount}", 
                color = if (it.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable
fun HealthScoreCardUi(msg: AiMessage.HealthScoreCard) {
    Column {
        Text("Financial Health: ${msg.score.grade}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Score: ${msg.score.score}/100")
        msg.score.tips.forEach {
            Text("💡 $it", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
@Composable
fun ComparisonCardUi(msg: AiMessage.ComparisonCard) {
    Column {
        Text("Comparison to Last Period", fontWeight = FontWeight.Bold)
        val dir = if (msg.result.isHigher) "More" else "Less"
        Text("You spent ${msg.currency}${msg.result.difference} ($dir) than last period.")
    }
}
@Composable
fun ForecastCardUi(msg: AiMessage.ForecastCard) {
    Column {
        Text("Forecast", fontWeight = FontWeight.Bold)
        Text("Projected Spend: ${msg.currency}${String.format("%.2f", msg.result.projectedTotal)}")
        Text("Confidence: ${(msg.result.confidence * 100).toInt()}%")
    }
}

@Composable
fun CategoryChartUi(msg: AiMessage.CategoryChart) {
    if (msg.data.isEmpty()) {
        Text("No data to chart", fontSize = 14.sp)
        return
    }
    
    val totalSpend = msg.data.values.sum()
    val categories = msg.data.toList().sortedByDescending { it.second }.take(8)
    
    val colors = listOf(
        Color(0xFFFF6B6B), Color(0xFF4ECDC4), Color(0xFFFFBE0B),
        Color(0xFF9B59B6), Color(0xFF3498DB), Color(0xFF2ECC71),
        Color(0xFFE67E22), Color(0xFF16A085)
    )
    
    var animProgress by remember { mutableStateOf(0f) }
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = animProgress,
        animationSpec = androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "donut"
    )
    LaunchedEffect(Unit) { animProgress = 1f }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
            Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PieChart, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Category Breakdown", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(msg.period.replaceFirstChar { it.uppercase() }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(140.dp)) {
                val strokeW = 28.dp.toPx()
                var startAngle = -90f
                categories.forEachIndexed { i, (_, amount) ->
                    val sweep = if (totalSpend > 0) (amount.toFloat() / totalSpend.toFloat() * 360f * animatedProgress) else 0f
                    drawArc(
                        color = colors[i % colors.size],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW, cap = StrokeCap.Butt),
                        topLeft = androidx.compose.ui.geometry.Offset(strokeW / 2, strokeW / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - strokeW, size.height - strokeW)
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${msg.currency}${String.format("%.0f", totalSpend)}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        Spacer(Modifier.height(16.dp))
        
        categories.forEachIndexed { i, (cat, amount) ->
            val pct = if (totalSpend > 0) (amount / totalSpend * 100) else 0.0
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colors[i % colors.size]))
                    Spacer(Modifier.width(8.dp))
                    Text(cat, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                }
                Row {
                    Text("${msg.currency}${String.format("%.0f", amount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text("${String.format("%.0f", pct)}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

@Composable
fun TrendChartUi(msg: AiMessage.TrendChart) {
    val result = msg.result
    val activePoints = result.points.filter { it.second > 0.0 }.sortedBy { it.first }

    if (activePoints.isEmpty()) {
        Text("No spending data to show for this period.", fontSize = 14.sp)
        return
    }
    
    val maxAmount = activePoints.maxOfOrNull { it.second }?.toFloat() ?: 1f
    val baseColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val lineStroke = 6f
    
    var animProgress by remember { mutableStateOf(0f) }
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = animProgress,
        animationSpec = androidx.compose.animation.core.tween(1500, easing = androidx.compose.animation.core.LinearOutSlowInEasing),
        label = "trend"
    )
    LaunchedEffect(Unit) { animProgress = 1f }
    
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
            Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.TrendingUp, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(msg.label, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                val dirColor = if (msg.result.direction.equals("increasing", true) || msg.result.direction == "up") MaterialTheme.colorScheme.error else Color(0xFF4CAF50)
                
                val directionText = when(result.direction) {
                    "up" -> "📈 Spending is UP ${result.percentChange.toInt()}% compared to earlier in this period"
                    "down" -> "📉 Spending is DOWN ${result.percentChange.toInt()}% — great progress!"
                    else -> "➡️ Spending is stable this period"
                }

                Text(directionText, color = dirColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        
        Box(modifier = Modifier.fillMaxWidth().height(160.dp).padding(horizontal = 4.dp)) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                if (activePoints.size < 2) {
                    if (activePoints.isNotEmpty()) {
                        val y = height - ((activePoints[0].second.toFloat() / maxAmount) * height).coerceIn(0f, height)
                        drawCircle(color = surfaceColor, radius = 6f, center = androidx.compose.ui.geometry.Offset(width/2f, y))
                        drawCircle(color = baseColor, radius = 4f, center = androidx.compose.ui.geometry.Offset(width/2f, y))
                    }
                    return@Canvas
                }
                
                val stepX = width / (activePoints.size - 1)
                
                val fillPath = Path()
                val linePath = Path()
                
                activePoints.forEachIndexed { index, pair ->
                    val x = index * stepX
                    val y = height - ((pair.second.toFloat() / maxAmount) * height).coerceIn(0f, height)
                    
                    if (index == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, y)
                    } else {
                        val prevX = (index - 1) * stepX
                        val prevY = height - ((activePoints[index - 1].second.toFloat() / maxAmount) * height).coerceIn(0f, height)
                        val midX = (prevX + x) / 2
                        linePath.cubicTo(midX, prevY, midX, y, x, y)
                        fillPath.cubicTo(midX, prevY, midX, y, x, y)
                    }
                }
                
                val measure = android.graphics.PathMeasure(linePath.asAndroidPath(), false)
                val animatedPath = Path()
                measure.getSegment(0f, measure.length * animatedProgress, animatedPath.asAndroidPath(), true)
                
                fillPath.lineTo(width, height)
                fillPath.lineTo(0f, height)
                fillPath.close()

                clipPath(Path().apply { addRect(androidx.compose.ui.geometry.Rect(0f, 0f, width * animatedProgress, height)) }) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(listOf(baseColor.copy(alpha=0.4f), Color.Transparent), startY = 0f, endY = height)
                    )
                }

                drawPath(path = animatedPath, color = baseColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = lineStroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                
                if (animatedProgress == 1f) {
                    activePoints.forEachIndexed { index, pair ->
                        val x = index * stepX
                        val y = height - ((pair.second.toFloat() / maxAmount) * height).coerceIn(0f, height)
                        drawCircle(color = surfaceColor, radius = 6f, center = androidx.compose.ui.geometry.Offset(x, y))
                        drawCircle(color = baseColor, radius = 4f, center = androidx.compose.ui.geometry.Offset(x, y))
                    }
                }
            }
        }
    }
}
