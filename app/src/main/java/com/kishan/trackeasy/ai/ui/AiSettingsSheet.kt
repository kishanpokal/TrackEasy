package com.kishan.trackeasy.ai.ui

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsSheet(
    uid: String,
    onDismiss: () -> Unit,
    onClearChat: () -> Unit,
    onChangeTier: () -> Unit
) {
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val currentTier = remember { ModelTierSystem.getChosenTier(context, uid) ?: ModelTier.RULE_ONLY }
    val specs = remember { ModelTierSystem.getAvailableTiers(context) }
    val activeSpec = specs.find { it.tier == currentTier } ?: ModelTierSystem.RULE_ONLY_SPEC

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete AI Model?") },
            text = { Text("This will remove the downloaded model from your device. You can re-download it later.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        ModelTierSystem.deleteModel(context, activeSpec)
                        ModelTierSystem.saveChosenTier(context, uid, ModelTier.RULE_ONLY)
                        onDismiss()
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("AI Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))

            Text("Current AI Tier", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(activeSpec.displayName, fontWeight = FontWeight.Medium)
                    if (activeSpec.tier != ModelTier.RULE_ONLY) {
                        Text("Model: ${activeSpec.sizeMB} MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("Instant, cloud-free analytics", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = onChangeTier) {
                    Text("Change", color = MaterialTheme.colorScheme.primary)
                }
            }

            if (activeSpec.tier != ModelTier.RULE_ONLY && ModelTierSystem.isModelDownloaded(context, activeSpec)) {
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Storage", fontWeight = FontWeight.Medium)
                    TextButton(onClick = { showDeleteConfirm = true }) {
                        Text("Delete Model", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            TextButton(
                onClick = {
                    onClearChat()
                    onDismiss()
                }
            ) {
                Icon(Icons.Outlined.DeleteSweep, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clear chat history")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

