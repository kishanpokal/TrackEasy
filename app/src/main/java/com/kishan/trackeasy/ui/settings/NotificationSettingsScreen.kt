package com.kishan.trackeasy.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kishan.trackeasy.notifications.NotificationCenter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(onDone: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("notification_prefs", Context.MODE_PRIVATE) }

    var budgetEnabled by remember { mutableStateOf(prefs.getBoolean("chan_budget", true)) }
    var generalEnabled by remember { mutableStateOf(prefs.getBoolean("chan_general", true)) }
    var quietStart by remember { mutableStateOf(prefs.getInt("quiet_start", 22)) }
    var quietEnd by remember { mutableStateOf(prefs.getInt("quiet_end", 7)) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Notification Settings") })
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Budget Alerts", Modifier.weight(1f))
                Switch(budgetEnabled, onCheckedChange = {
                    budgetEnabled = it
                    prefs.edit().putBoolean("chan_budget", it).apply()
                })
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("General Reminders", Modifier.weight(1f))
                Switch(generalEnabled, onCheckedChange = {
                    generalEnabled = it
                    prefs.edit().putBoolean("chan_general", it).apply()
                })
            }

            Spacer(Modifier.height(16.dp))
            Text("Quiet Hours (24h)", style = MaterialTheme.typography.titleMedium)
            Text("Start: $quietStart:00")
            Slider(value = quietStart.toFloat(), onValueChange = {
                quietStart = it.toInt()
                prefs.edit().putInt("quiet_start", quietStart).apply()
            }, valueRange = 0f..23f, steps = 23)

            Text("End: $quietEnd:00")
            Slider(value = quietEnd.toFloat(), onValueChange = {
                quietEnd = it.toInt()
                prefs.edit().putInt("quiet_end", quietEnd).apply()
            }, valueRange = 0f..23f, steps = 23)

            Spacer(Modifier.height(20.dp))
            Button(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                Text("Done")
            }
        }
    }
}
