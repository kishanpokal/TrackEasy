package com.kishan.trackeasy.ui.settings

import com.kishan.trackeasy.data.prefsDataStore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kishan.trackeasy.notifications.NotificationStateTracker
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationDebugScreen(onBack: () -> Unit) {
        val context = LocalContext.current
        val lastRunMillis by
                NotificationStateTracker.getLastOrchestratorRunMillis(context)
                        .collectAsState(initial = 0L)
        val lastExpenseMillis by
                NotificationStateTracker.getLastExpenseTimestamp(context)
                        .collectAsState(initial = 0L)
        var inQuietHours by remember { mutableStateOf(false) }

        val formatter =
                remember(ZoneId.systemDefault()) {
                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                                .withZone(ZoneId.systemDefault())
                }

        val lastRun =
                remember(lastRunMillis) {
                        if (lastRunMillis > 0) formatter.format(Instant.ofEpochMilli(lastRunMillis))
                        else "Never"
                }
        val lastExpense =
                remember(lastExpenseMillis) {
                        if (lastExpenseMillis > 0)
                                formatter.format(Instant.ofEpochMilli(lastExpenseMillis))
                        else "Never"
                }

        LaunchedEffect(Unit) { inQuietHours = NotificationStateTracker.isInQuietHours(context) }

        Scaffold(
                topBar = {
                        TopAppBar(
                                title = { Text("Notification Debug") },
                                navigationIcon = {
                                        IconButton(onClick = onBack) {
                                                Icon(
                                                        Icons.AutoMirrored.Filled.ArrowBack,
                                                        contentDescription = "Back"
                                                )
                                        }
                                }
                        )
                }
        ) { padding ->
                Column(
                        modifier =
                                Modifier.padding(padding)
                                        .padding(16.dp)
                                        .verticalScroll(rememberScrollState())
                                        .fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        DebugCard(
                                "System Health",
                                listOf(
                                        "Last Orchestrator Run" to lastRun,
                                        "In Quiet Hours" to if (inQuietHours) "Yes 🌙" else "No ☀️"
                                )
                        )

                        DebugCard(
                                "User Activity (Cached)",
                                listOf("Last Expense Logged" to lastExpense)
                        )

                        DebugCard(
                                "Active Channels",
                                listOf(
                                        "Reminders" to "trackeasy_reminder_v2",
                                        "Motivation" to "trackeasy_motivation_v2",
                                        "Budget" to "trackeasy_budget_v2"
                                )
                        )

                        Text(
                                "Note: These values are stored locally in DataStore and are used by workers to skip redundant notifications.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                }
        }
}

@Composable
private fun DebugCard(title: String, items: List<Pair<String, String>>) {
        Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                                title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        items.forEach { (label, value) ->
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                        Text(label, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                                value,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight =
                                                        androidx.compose.ui.text.font.FontWeight
                                                                .Bold
                                        )
                                }
                                if (items.last() != (label to value)) {
                                        HorizontalDivider(
                                                modifier = Modifier.padding(vertical = 4.dp),
                                                color =
                                                        MaterialTheme.colorScheme.onSurface.copy(
                                                                alpha = 0.08f
                                                        )
                                        )
                                }
                        }
                }
        }
}
