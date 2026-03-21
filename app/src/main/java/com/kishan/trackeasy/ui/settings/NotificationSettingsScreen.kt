package com.kishan.trackeasy.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kishan.trackeasy.BuildConfig
import com.kishan.trackeasy.notifications.NotificationEngine
import com.kishan.trackeasy.notifications.NotificationStateTracker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(onDone: () -> Unit = {}) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val budgetEnabled by
            NotificationStateTracker.getBudgetEnabled(context).collectAsState(initial = true)
    val generalEnabled by
            NotificationStateTracker.getGeneralEnabled(context).collectAsState(initial = true)
    val quietStart by NotificationStateTracker.getQuietStart(context).collectAsState(initial = 22)
    val quietEnd by NotificationStateTracker.getQuietEnd(context).collectAsState(initial = 7)

    Scaffold(topBar = { TopAppBar(title = { Text("Notification Settings") }) }) { padding ->
        Column(
                Modifier.padding(padding).padding(16.dp).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Budget Alerts", Modifier.weight(1f))
                Switch(
                        budgetEnabled,
                        onCheckedChange = {
                            coroutineScope.launch {
                                NotificationStateTracker.setBudgetEnabled(context, it)
                            }
                        }
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("General Reminders", Modifier.weight(1f))
                Switch(
                        generalEnabled,
                        onCheckedChange = {
                            coroutineScope.launch {
                                NotificationStateTracker.setGeneralEnabled(context, it)
                            }
                        }
                )
            }

            Spacer(Modifier.height(16.dp))
            Text("Quiet Hours (24h)", style = MaterialTheme.typography.titleMedium)
            Text("Start: $quietStart:00")
            Slider(
                    value = quietStart.toFloat(),
                    onValueChange = {
                        coroutineScope.launch {
                            NotificationStateTracker.setQuietStart(context, it.toInt())
                        }
                    },
                    valueRange = 0f..23f,
                    steps = 23
            )

            Text("End: $quietEnd:00")
            Slider(
                    value = quietEnd.toFloat(),
                    onValueChange = {
                        coroutineScope.launch {
                            NotificationStateTracker.setQuietEnd(context, it.toInt())
                        }
                    },
                    valueRange = 0f..23f,
                    steps = 23
            )

            // Debug-only tools — hidden in production builds
            if (BuildConfig.DEBUG) {
                TextButton(
                        onClick = { /* Navigation to Debug Screen */ },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                            "View Notification Health & Debug Info",
                            style = MaterialTheme.typography.labelMedium
                    )
                }

                Spacer(Modifier.height(8.dp))

                Button(
                        onClick = {
                            coroutineScope.launch {
                                NotificationEngine.dailyExpenseReminder(
                                        context,
                                        "test_notification_key"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors =
                                ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary
                                )
                ) { Text("Send Test Notification") }
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
        }
    }
}
