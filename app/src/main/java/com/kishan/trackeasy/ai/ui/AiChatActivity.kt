package com.kishan.trackeasy.ai.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.legacy.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.analytics.AnalyticsActivity
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.delay

class AiChatActivity : ComponentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return

                setContent {
                        var themeMode by remember { mutableStateOf("system") }
                        var settingsLoaded by remember { mutableStateOf(false) }
                        var currency by remember { mutableStateOf("\u20B9") }
                        var isPro by remember { mutableStateOf(false) }

                        var showChat by remember { mutableStateOf(false) }
                        val context = LocalContext.current

                        LaunchedEffect(Unit) {
                                // Load theme, currency & userType from Firestore
                                FirebaseFirestore.getInstance()
                                        .collection("users")
                                        .document(uid)
                                        .get()
                                        .addOnSuccessListener { doc ->
                                                themeMode = doc.getString("themeMode") ?: "system"
                                                currency = doc.getString("currencySymbol") ?: "\u20B9"
                                                isPro =
                                                        (doc.getString("userType") ?: "normal")
                                                                .equals("pro", ignoreCase = true)
                                                settingsLoaded = true
                                        }
                                        .addOnFailureListener {
                                                settingsLoaded = true // show with defaults
                                        }
                        }

                        if (!settingsLoaded) {
                                Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                ) { CircularProgressIndicator() }
                        } else {
                                val parsedThemeMode =
                                        when (themeMode) {
                                                "dark" -> ThemeMode.DARK
                                                "amoled" -> ThemeMode.AMOLED
                                                else -> ThemeMode.LIGHT
                                        }
                                TrackEasyTheme(themeMode = parsedThemeMode) {
                                        val nlp = remember { FinanceNlpEngine() }
                                        val dataEngine = remember { FinanceDataEngine(uid) }
                                        val viewModel = remember {
                                                AiChatViewModel(nlp, dataEngine, currency)
                                        }

                                        val chosenTier = remember {
                                                ModelTierSystem.getChosenTier(context, uid)
                                        }
                                        var hasInitialized by remember { mutableStateOf(false) }

                                        LaunchedEffect(chosenTier, isPro) {
                                                android.util.Log.d(
                                                        "AiChatInit",
                                                        "LaunchedEffect: isPro=$isPro, chosenTier=$chosenTier, hasInitialized=$hasInitialized"
                                                )
                                                if (!hasInitialized) {
                                                        if (isPro && chosenTier != null) {
                                                                val spec =
                                                                        ModelTierSystem
                                                                                .getAvailableTiers(
                                                                                        context
                                                                                )
                                                                                .find {
                                                                                        it.tier ==
                                                                                                chosenTier
                                                                                }
                                                                                ?: ModelTierSystem
                                                                                        .RULE_ONLY_SPEC
                                                                val downloaded =
                                                                        ModelTierSystem
                                                                                .isModelDownloaded(
                                                                                        context,
                                                                                        spec
                                                                                )
                                                                android.util.Log.d(
                                                                        "AiChatInit",
                                                                        "Pro+Tier: spec=${spec.tier}, fileName=${spec.fileName}, downloaded=$downloaded"
                                                                )
                                                                if (spec.tier ==
                                                                                ModelTier
                                                                                        .RULE_ONLY ||
                                                                                downloaded
                                                                ) {
                                                                        if (spec.tier !=
                                                                                        ModelTier
                                                                                                .RULE_ONLY
                                                                        ) {
                                                                                android.util.Log.d(
                                                                                        "AiChatInit",
                                                                                        "Calling initializeLlm with ${spec.fileName}"
                                                                                )
                                                                                viewModel
                                                                                        .initializeLlm(
                                                                                                context,
                                                                                                spec.fileName
                                                                                        )
                                                                        }
                                                                        hasInitialized = true
                                                                        showChat = true
                                                                } else {
                                                                        android.util.Log.w(
                                                                                "AiChatInit",
                                                                                "Model NOT downloaded, showing ModelSelectionScreen"
                                                                        )
                                                                }
                                                        } else if (!isPro) {
                                                                android.util.Log.d(
                                                                        "AiChatInit",
                                                                        "Not Pro - going to rule-based mode"
                                                                )
                                                                FirebaseFirestore.getInstance()
                                                                        .collection("users")
                                                                        .document(uid)
                                                                        .update(
                                                                                mapOf(
                                                                                        "aiModelTier" to
                                                                                                "normal"
                                                                                )
                                                                        )
                                                                        .addOnFailureListener {}
                                                                hasInitialized = true
                                                                showChat = true
                                                        } else {
                                                                android.util.Log.d(
                                                                        "AiChatInit",
                                                                        "isPro=true but chosenTier=null, showing ModelSelectionScreen"
                                                                )
                                                                hasInitialized = true
                                                        }
                                                }
                                        }

                                        if (!hasInitialized) {
                                                Box(
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center
                                                ) { CircularProgressIndicator() }
                                        } else if (isPro && !showChat) {
                                                ModelSelectionScreen(
                                                        uid = uid,
                                                        onSetupComplete = { spec ->
                                                                if (spec.tier != ModelTier.RULE_ONLY
                                                                ) {
                                                                        viewModel.initializeLlm(
                                                                                context,
                                                                                spec.fileName
                                                                        )
                                                                }
                                                                hasInitialized = true
                                                                showChat = true
                                                        },
                                                        onBack = { finish() }
                                                )
                                        } else if (showChat || !isPro) {
                                                val unsupportedMsg =
                                                        if (!isPro)
                                                                "On-device AI requires TrackEasy Pro."
                                                        else null
                                                AiChatScreen(
                                                        viewModel = viewModel,
                                                        onBack = { finish() },
                                                        unsupportedReason = unsupportedMsg,
                                                        uid = uid,
                                                        onChangeTier = { showChat = false }
                                                )
                                        }
                                }
                        }
                }
        }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  AI CHAT SCREEN â€” preserved with minor additions
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
        viewModel: AiChatViewModel,
        onBack: () -> Unit,
        unsupportedReason: String? = null,
        uid: String = "",
        onChangeTier: () -> Unit = {}
) {
        val messages by viewModel.messages.collectAsState()
        val isTyping by viewModel.isTyping.collectAsState()
        val pending by viewModel.pendingConfirmation.collectAsState()
        val suggestions by viewModel.suggestions.collectAsState()
        val modelStatus by viewModel.modelStatus.collectAsState()

        val listState = rememberLazyListState()
        var showSettingsSheet by remember { mutableStateOf(false) }

        LaunchedEffect(messages.size, isTyping) {
                if (messages.isNotEmpty()) {
                        listState.animateScrollToItem(messages.size)
                }
        }

        if (showSettingsSheet) {
                AiSettingsSheet(
                        uid = uid,
                        onDismiss = { showSettingsSheet = false },
                        onClearChat = { viewModel.clearChat() },
                        onChangeTier = {
                                showSettingsSheet = false
                                onChangeTier()
                        }
                )
        }

        Scaffold(
                modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                topBar = {
                        Surface(
                                shadowElevation = 4.dp,
                                color = MaterialTheme.colorScheme.surface
                        ) {
                                TopAppBar(
                                        title = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Box(
                                                                modifier = Modifier
                                                                        .size(36.dp)
                                                                        .background(
                                                                                Brush.linearGradient(
                                                                                        listOf(
                                                                                                Color(0xFF6C63FF),
                                                                                                Color(0xFF4ECDC4)
                                                                                        )
                                                                                ),
                                                                                CircleShape
                                                                        ),
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                Text("\uD83E\uDDE0", fontSize = 18.sp)
                                                        }
                                                        Spacer(Modifier.width(10.dp))
                                                        Column {
                                                                Text(
                                                                        "TrackEasy AI",
                                                                        style = MaterialTheme.typography.titleMedium,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = MaterialTheme.colorScheme.onSurface
                                                                )
                                                                val statusText = when (modelStatus) {
                                                                        is ModelStatus.Ready -> "Smart Mode"
                                                                        is ModelStatus.Loading -> "Loading model\u2026"
                                                                        is ModelStatus.Downloading -> "Downloading\u2026"
                                                                        is ModelStatus.Error -> "Basic Mode"
                                                                        is ModelStatus.NotAvailable -> "Basic Mode"
                                                                }
                                                                val statusColor = when (modelStatus) {
                                                                        is ModelStatus.Ready -> Color(0xFF4CAF50)
                                                                        is ModelStatus.Loading -> Color(0xFFFF9800)
                                                                        is ModelStatus.Downloading -> Color(0xFF2196F3)
                                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                                }
                                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                                        Box(
                                                                                modifier = Modifier
                                                                                        .size(6.dp)
                                                                                        .background(statusColor, CircleShape)
                                                                        )
                                                                        Spacer(Modifier.width(4.dp))
                                                                        Text(
                                                                                statusText,
                                                                                style = MaterialTheme.typography.bodySmall,
                                                                                fontSize = 11.sp,
                                                                                color = statusColor
                                                                        )
                                                                }
                                                        }
                                                }
                                        },
                                        navigationIcon = {
                                                IconButton(onClick = onBack) {
                                                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                                                }
                                        },
                                        actions = {
                                                IconButton(onClick = { showSettingsSheet = true }) {
                                                        Icon(
                                                                Icons.Default.Settings,
                                                                contentDescription = "AI Settings",
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                                containerColor = Color.Transparent
                                        )
                                )
                        }
                },
                bottomBar = {
                        if (pending != null) {
                                ConfirmationBar(
                                        onConfirm = { viewModel.confirmAction(pending!!) },
                                        onCancel = { viewModel.cancelAction() }
                                )
                        } else {
                                ChatInputBar(
                                        suggestions = suggestions,
                                        onSend = { viewModel.sendMessage(it) }
                                )
                        }
                }
        ) { padding ->
                if (messages.isEmpty() && !isTyping) {
                        EmptyAiChatState(modifier = Modifier.fillMaxSize().padding(padding))
                } else {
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
                                        MessageBubble(
                                                msg = msg,
                                                onOptionSelected = { viewModel.sendMessage(it) },
                                                onSaveGoal = { viewModel.saveGoalFromPlan(it) }
                                        )
                                }
                                if (isTyping) {
                                        item { TypingBubble() }
                                }
                        }
                }
        }
}

@Composable
fun EmptyAiChatState(modifier: Modifier = Modifier) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
                Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                ) {
                        Box(
                                modifier = Modifier
                                        .size(80.dp)
                                        .background(
                                                Brush.linearGradient(
                                                        listOf(
                                                                Color(0xFF6C63FF).copy(alpha = 0.15f),
                                                                Color(0xFF4ECDC4).copy(alpha = 0.15f)
                                                        )
                                                ),
                                                CircleShape
                                        ),
                                contentAlignment = Alignment.Center
                        ) {
                                Text("\uD83E\uDDE0", fontSize = 36.sp)
                        }
                        Spacer(Modifier.height(20.dp))
                        Text(
                                "Hi! I'm your AI assistant",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                                "Ask me about your finances, add transactions,\nor get insights about your spending.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(24.dp))
                        val examples = listOf(
                                "\uD83D\uDCCA" to "Monthly report",
                                "\uD83D\uDCB0" to "Add 500 for food",
                                "\uD83C\uDFAF" to "I want to buy a bike",
                                "\uD83D\uDCCA" to "Create a budget",
                                "\uD83E\uDDE0" to "Full AI report"
                        )
                        examples.forEach { (emoji, text) ->
                                Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                        Row(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Text(emoji, fontSize = 18.sp)
                                                Spacer(Modifier.width(12.dp))
                                                Text(
                                                        "\"$text\"",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                        }
                                }
                        }
                }
        }
}







// ═══════════════════════════════════════════════════════════════════════════
//  EXISTING COMPOSABLES
// ═══════════════════════════════════════════════════════════════════════════

@Composable
fun MessageBubble(
        msg: AiMessage,
        onOptionSelected: (String) -> Unit = {},
        onSaveGoal: (AiMessage.GoalPlanCard) -> Unit = {}
) {
        val isUser = msg is AiMessage.UserMessage
        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
        ) {
                val bg =
                        if (isUser) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                val textColor =
                        if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant

                Box(
                        modifier =
                                Modifier.fillMaxWidth(
                                                if (msg is AiMessage.UserMessage ||
                                                                msg is AiMessage.TextMessage
                                                )
                                                        0.85f
                                                else 0.95f
                                        )
                                        .background(bg, shape = RoundedCornerShape(16.dp))
                                        .padding(16.dp)
                ) {
                        when (msg) {
                                is AiMessage.UserMessage -> Text(msg.text, color = textColor)
                                is AiMessage.TextMessage -> Text(msg.text, color = textColor)
                                is AiMessage.ErrorMessage ->
                                        Text(msg.text, color = MaterialTheme.colorScheme.error)
                                is AiMessage.PrivacyNotice ->
                                        Text(
                                                msg.text,
                                                color = textColor,
                                                fontSize = 12.sp,
                                                fontStyle =
                                                        androidx.compose.ui.text.font.FontStyle
                                                                .Italic
                                        )
                                is AiMessage.BalanceCard -> BalanceCardUi(msg)
                                is AiMessage.SummaryCard -> SummaryCardUi(msg)
                                is AiMessage.ConfirmationCard -> ConfirmationCardUi(msg)
                                is AiMessage.SuccessCard ->
                                        Text(
                                                "✅ ${msg.message}",
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                        )
                                is AiMessage.CategoryChart -> CategoryChartUi(msg)
                                is AiMessage.TopTransactionsCard -> TopTransactionsCardUi(msg)
                                is AiMessage.BudgetStatusCard -> BudgetStatusCardUi(msg)
                                is AiMessage.HealthScoreCard -> HealthScoreCardUi(msg)
                                is AiMessage.ComparisonCard -> ComparisonCardUi(msg)
                                is AiMessage.TrendChart -> TrendChartUi(msg)
                                is AiMessage.ForecastCard -> ForecastCardUi(msg)
                                is AiMessage.BudgetPlanCard -> BudgetPlanCardUi(msg)
                                is AiMessage.GoalPlanCard -> GoalPlanCardUi(msg, onSaveGoal)
                                is AiMessage.QuestionCard -> QuestionCardUi(msg, onOptionSelected)
                                is AiMessage.CategorySelectCard -> CategorySelectCardUi(msg, onOptionSelected)
                                is AiMessage.ActionResultCard -> ActionResultCardUi(msg)
                                else -> Text("Unsupported message format", color = textColor)
                        }
                }
        }
}

@Composable
fun TypingBubble() {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Box(
                        modifier =
                                Modifier.size(48.dp)
                                        .background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(24.dp)
                                        )
                                        .padding(12.dp),
                        contentAlignment = Alignment.Center
                ) { AiLogoAnimation(isThinking = true) }
        }
}

@Composable
fun ChatInputBar(suggestions: List<String>, onSend: (String) -> Unit) {
        var text by remember { mutableStateOf("") }
        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(8.dp)
        ) {

                // Chip suggestions
                if (text.isEmpty() && suggestions.isNotEmpty()) {
                        androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding =
                                        PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp)
                        ) {
                                items(suggestions) { sugg ->
                                        AssistChip(
                                                onClick = { onSend(sugg) },
                                                label = { Text(sugg) }
                                        )
                                }
                        }
                }

                Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                ) {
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
                                modifier =
                                        Modifier.background(
                                                        MaterialTheme.colorScheme.primary,
                                                        RoundedCornerShape(24.dp)
                                                )
                                                .size(48.dp)
                        ) {
                                Icon(
                                        Icons.Default.Send,
                                        contentDescription = "Send",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                )
                        }
                }
        }
}

@Composable
fun ConfirmationBar(onConfirm: () -> Unit, onCancel: () -> Unit) {
        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(16.dp)
        ) {
                Text(
                        "Waiting for confirmation...",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(
                                onClick = onCancel,
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error
                                        )
                        ) { Text("Cancel") }
                        Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                                Text("Confirm Save")
                        }
                }
        }
}

// Rich Material 3 UI Cards

@Composable
fun BalanceCardUi(msg: AiMessage.BalanceCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.AccountBalanceWallet,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Current Balance",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                                "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.balance)}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                        )
                }
        }
}

@Composable
fun SummaryCardUi(msg: AiMessage.SummaryCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.Assessment,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "${msg.period.replaceFirstChar { it.uppercase() }} Summary",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                                Column {
                                        Text(
                                                "Income",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                                "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.totalIncome)}",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF4CAF50)
                                        )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                                "Expense",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                                "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.totalExpense)}",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error
                                        )
                                }
                        }
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Text(
                                        "Net Savings",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                        "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.savings)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color =
                                                if (msg.savings >= 0) Color(0xFF4CAF50)
                                                else MaterialTheme.colorScheme.error
                                )
                        }
                }
        }
}

@Composable
fun ConfirmationCardUi(msg: AiMessage.ConfirmationCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.CheckCircleOutline,
                                        null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Ready to save ${msg.request.type.replace("_", " ").lowercase()}:",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                                Text(
                                        "Amount",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color =
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                        alpha = 0.8f
                                                )
                                )
                                Text(
                                        "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.request.amount ?: 0.0)}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                                Text(
                                        "Category",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color =
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                        alpha = 0.8f
                                                )
                                )
                                Text(
                                        "${msg.request.category}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                        }
                        if (!msg.request.note.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                        Text(
                                                "Note",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color =
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                                .copy(alpha = 0.8f)
                                        )
                                        Text(
                                                "${msg.request.note}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                }
                        }
                }
        }
}

@Composable
fun TopTransactionsCardUi(msg: AiMessage.TopTransactionsCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.List,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Top Transactions",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(12.dp))
                        msg.transactions.forEachIndexed { index, txn ->
                                Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                        Text(
                                                "${index + 1}. ${txn.category}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                                "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(txn.amount)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                }
                        }
                }
        }
}

@Composable
fun BudgetStatusCardUi(msg: AiMessage.BudgetStatusCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.TrackChanges,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Budget Status",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(12.dp))
                        msg.budgets.forEach { budget ->
                                val remaining = budget.limitAmount - budget.spentAmount
                                val isOver = remaining < 0
                                Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                ) {
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                                Text(
                                                        budget.category,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                        if (isOver)
                                                                "Over by ${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(-remaining)}"
                                                        else
                                                                "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(remaining)} left",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color =
                                                                if (isOver)
                                                                        MaterialTheme.colorScheme
                                                                                .error
                                                                else Color(0xFF4CAF50)
                                                )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        val progress =
                                                (budget.spentAmount / budget.limitAmount)
                                                        .coerceIn(0.0, 1.0)
                                                        .toFloat()
                                        LinearProgressIndicator(
                                                progress = progress,
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .height(6.dp)
                                                                .clip(RoundedCornerShape(3.dp)),
                                                color =
                                                        if (isOver || progress > 0.9f)
                                                                MaterialTheme.colorScheme.error
                                                        else MaterialTheme.colorScheme.primary,
                                                trackColor =
                                                        MaterialTheme.colorScheme.onSurface.copy(
                                                                alpha = 0.1f
                                                        )
                                        )
                                }
                        }
                }
        }
}

@Composable
fun HealthScoreCardUi(msg: AiMessage.HealthScoreCard) {
        val gradeColor =
                when (msg.score.grade) {
                        "A", "A+", "A-" -> Color(0xFF4CAF50)
                        "B", "B+", "B-" -> Color(0xFF8BC34A)
                        "C", "C+", "C-" -> Color(0xFFFFC107)
                        "D", "D+", "D-" -> Color(0xFFFF9800)
                        else -> MaterialTheme.colorScheme.error
                }
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.FavoriteBorder,
                                        null,
                                        tint = gradeColor,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Financial Health",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                        msg.score.grade,
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = gradeColor
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Score: ${msg.score.score}/100",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                )
                        }
                        if (msg.score.tips.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(Modifier.height(12.dp))
                                msg.score.tips.forEach { tip ->
                                        Row(
                                                modifier = Modifier.padding(bottom = 4.dp),
                                                verticalAlignment = Alignment.Top
                                        ) {
                                                Icon(
                                                        Icons.Outlined.Lightbulb,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier =
                                                                Modifier.size(16.dp)
                                                                        .padding(top = 2.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                        tip,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                )
                                        }
                                }
                        }
                }
        }
}

@Composable
fun ComparisonCardUi(msg: AiMessage.ComparisonCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.CompareArrows,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Period Comparison",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(12.dp))
                        val dir = if (msg.result.isHigher) "More" else "Less"
                        val dirColor =
                                if (msg.result.isHigher) MaterialTheme.colorScheme.error
                                else Color(0xFF4CAF50)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                        "You spent",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                        "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.result.difference)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = dirColor
                                )
                        }
                        Text(
                                "$dir than the previous period.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                        )
                }
        }
}

@Composable
fun ForecastCardUi(msg: AiMessage.ForecastCard) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                        Icons.Outlined.Insights,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        "Expense Forecast",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Text(
                                        "Projected Spend",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                        "${msg.currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(msg.result.projectedTotal)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Text(
                                        "AI Confidence",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                        "${(msg.result.confidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                }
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
                        targetValue = animProgress,
                        animationSpec = tween(1200, easing = FastOutSlowInEasing),
                        label = "donut"
                )
        LaunchedEffect(Unit) { animProgress = 1f }

        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 16.dp)
                ) {
                        Box(
                                Modifier.size(36.dp)
                                        .background(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                CircleShape
                                        ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        Icons.Default.PieChart,
                                        null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column {
                                Text(
                                        "Category Breakdown",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                        msg.period.replaceFirstChar { it.uppercase() },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                }

                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Canvas(Modifier.size(140.dp)) {
                                val strokeW = 28.dp.toPx()
                                var startAngle = -90f
                                categories.forEachIndexed { i, (_, amount) ->
                                        val sweep =
                                                if (totalSpend > 0)
                                                        (amount.toFloat() / totalSpend.toFloat() *
                                                                360f *
                                                                animatedProgress)
                                                else 0f
                                        drawArc(
                                                color = colors[i % colors.size],
                                                startAngle = startAngle,
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                style =
                                                        androidx.compose.ui.graphics.drawscope
                                                                .Stroke(
                                                                        width = strokeW,
                                                                        cap = StrokeCap.Butt
                                                                ),
                                                topLeft =
                                                        androidx.compose.ui.geometry.Offset(
                                                                strokeW / 2,
                                                                strokeW / 2
                                                        ),
                                                size =
                                                        androidx.compose.ui.geometry.Size(
                                                                size.width - strokeW,
                                                                size.height - strokeW
                                                        )
                                        )
                                        startAngle += sweep
                                }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                        "Total",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                        "${msg.currency}${String.format("%.0f", totalSpend)}",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                )
                        }
                }

                Spacer(Modifier.height(16.dp))

                categories.forEachIndexed { i, (cat, amount) ->
                        val pct = if (totalSpend > 0) (amount / totalSpend * 100) else 0.0
                        Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                                Modifier.size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(colors[i % colors.size])
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                                cat,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Medium
                                        )
                                }
                                Row {
                                        Text(
                                                "${msg.currency}${String.format("%.0f", amount)}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                                "${String.format("%.0f", pct)}%",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.width(36.dp),
                                                textAlign = TextAlign.End
                                        )
                                }
                        }
                }
        }
}

@Composable
fun TrendChartUi(msg: AiMessage.TrendChart) {
        val result = msg.result
        val allPoints = result.points.sortedBy { it.first }
        val hasAnySpending = allPoints.any { it.second > 0.0 }

        if (allPoints.isEmpty() || !hasAnySpending) {
                Text("No spending data to show for this period.", fontSize = 14.sp)
                return
        }

        val maxAmount = allPoints.maxOfOrNull { it.second }?.toFloat() ?: 1f
        val baseColor = MaterialTheme.colorScheme.primary
        val surfaceColor = MaterialTheme.colorScheme.surface
        val lineStroke = 6f

        var animProgress by remember { mutableStateOf(0f) }
        val animatedProgress by
                animateFloatAsState(
                        targetValue = animProgress,
                        animationSpec = tween(1500, easing = LinearOutSlowInEasing),
                        label = "trend"
                )
        LaunchedEffect(Unit) { animProgress = 1f }

        val context = LocalContext.current
        Column(modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clickable {
                context.startActivity(Intent(context, AnalyticsActivity::class.java))
            }
        ) {
                Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 16.dp)
                ) {
                        Box(
                                Modifier.size(36.dp)
                                        .background(
                                                MaterialTheme.colorScheme.secondaryContainer,
                                                CircleShape
                                        ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        Icons.Default.TrendingUp,
                                        null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column {
                                Text(
                                        msg.label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                )
                                val dirColor =
                                        if (msg.result.direction.equals("increasing", true) ||
                                                        msg.result.direction == "up"
                                        )
                                                MaterialTheme.colorScheme.error
                                        else Color(0xFF4CAF50)

                                val directionText =
                                        when (result.direction) {
                                                "up" ->
                                                        "📈 Spending is UP ${result.percentChange.toInt()}% compared to earlier in this period"
                                                "down" ->
                                                        "📉 Spending is DOWN ${result.percentChange.toInt()}% — great progress!"
                                                else -> "➡️ Spending is stable this period"
                                        }

                                Text(
                                        directionText,
                                        color = dirColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                )
                        }
                }

                Box(modifier = Modifier.fillMaxWidth().height(160.dp).padding(horizontal = 4.dp)) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                val width = size.width
                                val height = size.height
                                if (allPoints.size < 2) {
                                        if (allPoints.isNotEmpty()) {
                                                val y =
                                                        height -
                                                                ((allPoints[0].second.toFloat() /
                                                                                maxAmount) * height)
                                                                        .coerceIn(0f, height)
                                                drawCircle(
                                                        color = surfaceColor,
                                                        radius = 6f,
                                                        center =
                                                                androidx.compose.ui.geometry.Offset(
                                                                        width / 2f,
                                                                        y
                                                                )
                                                )
                                                drawCircle(
                                                        color = baseColor,
                                                        radius = 4f,
                                                        center =
                                                                androidx.compose.ui.geometry.Offset(
                                                                        width / 2f,
                                                                        y
                                                                )
                                                )
                                        }
                                        return@Canvas
                                }

                                val stepX = width / (allPoints.size - 1)

                                val fillPath = Path()
                                val linePath = Path()

                                allPoints.forEachIndexed { index, pair ->
                                        val x = index * stepX
                                        val y =
                                                height -
                                                        ((pair.second.toFloat() / maxAmount) *
                                                                        height)
                                                                .coerceIn(0f, height)

                                        if (index == 0) {
                                                linePath.moveTo(x, y)
                                                fillPath.moveTo(x, y)
                                        } else {
                                                val prevX = (index - 1) * stepX
                                                val prevY =
                                                        height -
                                                                ((allPoints[index - 1].second
                                                                                .toFloat() /
                                                                                maxAmount) * height)
                                                                        .coerceIn(0f, height)
                                                val midX = (prevX + x) / 2
                                                linePath.cubicTo(midX, prevY, midX, y, x, y)
                                                fillPath.cubicTo(midX, prevY, midX, y, x, y)
                                        }
                                }

                                val measure =
                                        android.graphics.PathMeasure(
                                                linePath.asAndroidPath(),
                                                false
                                        )
                                val animatedPath = Path()
                                measure.getSegment(
                                        0f,
                                        measure.length * animatedProgress,
                                        animatedPath.asAndroidPath(),
                                        true
                                )

                                fillPath.lineTo(width, height)
                                fillPath.lineTo(0f, height)
                                fillPath.close()

                                clipPath(
                                        Path().apply {
                                                addRect(
                                                        androidx.compose.ui.geometry.Rect(
                                                                0f,
                                                                0f,
                                                                width * animatedProgress,
                                                                height
                                                        )
                                                )
                                        }
                                ) {
                                        drawPath(
                                                path = fillPath,
                                                brush =
                                                        Brush.verticalGradient(
                                                                listOf(
                                                                        baseColor.copy(
                                                                                alpha = 0.4f
                                                                        ),
                                                                        Color.Transparent
                                                                ),
                                                                startY = 0f,
                                                                endY = height
                                                        )
                                        )
                                }

                                drawPath(
                                        path = animatedPath,
                                        color = baseColor,
                                        style =
                                                androidx.compose.ui.graphics.drawscope.Stroke(
                                                        width = lineStroke,
                                                        cap = StrokeCap.Round,
                                                        join = StrokeJoin.Round
                                                )
                                )

                                if (animatedProgress == 1f) {
                                        allPoints.forEachIndexed { index, pair ->
                                                val x = index * stepX
                                                val y =
                                                        height -
                                                                ((pair.second.toFloat() /
                                                                                maxAmount) * height)
                                                                        .coerceIn(0f, height)
                                                drawCircle(
                                                        color = surfaceColor,
                                                        radius = 6f,
                                                        center =
                                                                androidx.compose.ui.geometry.Offset(
                                                                        x,
                                                                        y
                                                                )
                                                )
                                                drawCircle(
                                                        color = baseColor,
                                                        radius = 4f,
                                                        center =
                                                                androidx.compose.ui.geometry.Offset(
                                                                        x,
                                                                        y
                                                                )
                                                )
                                        }
                                }
                        }
                }
        }
}
