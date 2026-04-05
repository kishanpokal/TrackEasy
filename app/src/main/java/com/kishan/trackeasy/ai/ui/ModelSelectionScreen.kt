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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectionScreen(
    uid: String,
    onSetupComplete: (ModelSpec) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    val availableTiers = remember { ModelTierSystem.getAvailableTiers(context) }
    val recommendedTier = remember { ModelTierSystem.getRecommendedTier(context) }
    
    var selectedTier by remember { mutableStateOf(recommendedTier) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadFailed by remember { mutableStateOf(false) }
    var downloadManager by remember { mutableStateOf<ModelDownloadManager?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Model Selection") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (!isDownloading) {
                Box(modifier = Modifier.size(100.dp)) { AiLogoAnimation(isThinking = false) }
                Spacer(Modifier.height(24.dp))
                
                Text("Select AI Tier", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Choose how TrackEasy processes your finances.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                
                availableTiers.forEach { spec ->
                    val isSelected = selectedTier.tier == spec.tier
                    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    val bgColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha=0.3f) else MaterialTheme.colorScheme.surfaceVariant
                    
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .border(2.dp, borderColor, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedTier = spec },
                        colors = CardDefaults.cardColors(containerColor = bgColor)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        when (spec.tier) {
                                            ModelTier.PRIMARY -> Icons.Outlined.SmartToy
                                            ModelTier.FALLBACK -> Icons.Outlined.FlashOn
                                            else -> Icons.Outlined.Speed
                                        }, 
                                        null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(spec.displayName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                }
                                if (spec.tier == recommendedTier.tier) {
                                    Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(12.dp)) {
                                        Text("Recommended", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal=6.dp, vertical=2.dp), fontWeight=FontWeight.Bold)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (spec.sizeMB > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text("Size: ${spec.sizeMB} MB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
                
                Spacer(Modifier.height(24.dp))
                
    var downloadErrorMsg by remember { mutableStateOf("") }

                Button(
                    onClick = {
                        if (selectedTier.tier == ModelTier.RULE_ONLY || ModelTierSystem.isModelDownloaded(context, selectedTier)) {
                            ModelTierSystem.saveChosenTier(context, uid, selectedTier.tier)
                            onSetupComplete(selectedTier)
                        } else {
                            isDownloading = true
                            downloadFailed = false
                            downloadErrorMsg = ""
                            val mgr = ModelDownloadManager(context, uid)
                            downloadManager = mgr
                            scope.launch(Dispatchers.IO) {
                                val res = mgr.download(selectedTier) { pct, _, _ -> downloadProgress = pct }
                                withContext(Dispatchers.Main) {
                                    isDownloading = false
                                    if (res.isSuccess) {
                                        ModelTierSystem.saveChosenTier(context, uid, selectedTier.tier)
                                        onSetupComplete(selectedTier)
                                    } else {
                                        downloadFailed = true
                                        downloadErrorMsg = res.exceptionOrNull()?.message ?: "Unknown error"
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    val actionText = if (selectedTier.tier == ModelTier.RULE_ONLY || ModelTierSystem.isModelDownloaded(context, selectedTier)) "Continue" else "Download & Continue"
                    Text(actionText, fontWeight = FontWeight.Bold)
                }
                
                if (downloadFailed) {
                    Spacer(Modifier.height(8.dp))
                    Text(downloadErrorMsg.ifEmpty { "Download failed" }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.size(120.dp)) { AiLogoAnimation(isThinking = true) }
                    Spacer(Modifier.height(24.dp))
                    Text("Downloading AI Model", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(24.dp))
                    LinearProgressIndicator(progress = downloadProgress / 100f, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                    Spacer(Modifier.height(8.dp))
                    Text("$downloadProgress%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(24.dp))
                    OutlinedButton(onClick = { 
                        downloadManager?.cancelDownload()
                        isDownloading = false
                    }) {
                        Text("Cancel Download")
                    }
                }
            }
        }
    }
}

