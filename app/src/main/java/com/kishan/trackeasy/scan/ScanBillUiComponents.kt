package com.kishan.trackeasy.scan
import com.kishan.trackeasy.models.Category

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import coil.compose.AsyncImage

@Composable
fun ScanProUpgradeScreen(onBack: () -> Unit, onUpgradeClick: () -> Unit) {
        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
        ) {
                Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Limit Reached",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(80.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                        text = "Scan Limit Reached",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                        text =
                                "You have used your 10 free scans for this month. Upgrade to Pro for unlimited AI-powered receipt scanning.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                        onClick = onUpgradeClick,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors =
                                ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                ),
                        shape = RoundedCornerShape(16.dp)
                ) { Text("Upgrade to Pro", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                Spacer(modifier = Modifier.height(16.dp))
                TextButton(onClick = onBack) {
                        Text(
                                "Go Back",
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                }
        }
}

@Composable
fun ScanLimitBadge(currentScans: Int, maxScans: Int, isPro: Boolean, usingCredits: Boolean = false) {
        if (isPro) {
                Surface(color = Color(0xFFFFD700).copy(alpha = 0.2f), shape = CircleShape) {
                        Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Icon(
                                        imageVector = Icons.Default.AllInclusive,
                                        contentDescription = "Unlimited Scans",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                        "Unlimited Scans",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFFD700)
                                )
                        }
                }
        } else {
                val remaining = maxScans - currentScans
                val color =
                        if (remaining <= 2 && !usingCredits) MaterialTheme.colorScheme.error
                        else if (remaining <= 0 && usingCredits) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                val textStr = if (usingCredits) "$remaining credits left" else "$remaining scans left"
                Surface(color = color.copy(alpha = 0.1f), shape = CircleShape) {
                        Text(
                                text = textStr,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = color,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanTopBar(onBackClick: () -> Unit, onCreditsClick: () -> Unit, scansUsed: Int, maxScans: Int, isPro: Boolean, usingCredits: Boolean = false) {
        CenterAlignedTopAppBar(
                title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Scan Bill", fontWeight = FontWeight.Bold)
                                Text(
                                        "AI-Powered Reader",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                },
                navigationIcon = {
                        IconButton(onClick = onBackClick) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                },
                actions = {
                        Box(modifier = Modifier.clickable { onCreditsClick() }) {
                                ScanLimitBadge(scansUsed, maxScans, isPro, usingCredits)
                        }
                        Spacer(Modifier.width(8.dp))
                },
                colors =
                        TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = Color.Transparent,
                                titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
        )
}

@Composable
fun AnimatedDashedBorderCard(
        modifier: Modifier = Modifier,
        content: @Composable BoxScope.() -> Unit
) {
        val infiniteTransition = rememberInfiniteTransition()
        val phase by
                infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 60f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation = tween(1500, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                )
                )
        val color = MaterialTheme.colorScheme.primary

        Box(modifier = modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.matchParentSize()) {
                        drawRoundRect(
                                color = color.copy(alpha = 0.5f),
                                style =
                                        Stroke(
                                                width = 4.dp.toPx(),
                                                pathEffect =
                                                        PathEffect.dashPathEffect(
                                                                floatArrayOf(30f, 30f),
                                                                phase
                                                        )
                                        ),
                                cornerRadius =
                                        androidx.compose.ui.geometry.CornerRadius(
                                                24.dp.toPx(),
                                                24.dp.toPx()
                                        )
                        )
                }
                content()
        }
}

@Composable
fun ScanLaserAnimation() {
        val infiniteTransition = rememberInfiniteTransition()
        val position by
                infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec =
                                infiniteRepeatable(
                                        animation = tween(2000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Reverse
                                )
                )

        Box(modifier = Modifier.fillMaxSize()) {
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(4.dp)
                                        .align(Alignment.TopCenter)
                                        .offset(
                                                y = (position * 250).dp
                                        ) // Adjust based on container height roughly
                                        .background(
                                                brush =
                                                        Brush.horizontalGradient(
                                                                colors =
                                                                        listOf(
                                                                                Color.Transparent,
                                                                                Color.Cyan,
                                                                                Color.Transparent
                                                                        )
                                                        )
                                        )
                )
        }
}

@Composable
fun ScanReceiptSection(
        imageUri: Uri?,
        isProcessing: Boolean,
        onCameraClick: () -> Unit,
        onGalleryClick: () -> Unit,
        onImageClick: () -> Unit = {}
) {
        AnimatedDashedBorderCard(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                if (imageUri != null) {
                        AsyncImage(
                                model = imageUri,
                                contentDescription = "Scanned Receipt",
                                contentScale = ContentScale.Crop,
                                modifier =
                                        Modifier.fillMaxSize()
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .alpha(if (isProcessing) 0.6f else 1f)
                                                .clickable(enabled = !isProcessing) { onImageClick() }
                        )
                        if (isProcessing) {
                                ScanLaserAnimation()
                        }
                } else {
                        Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                        ) {
                                Icon(
                                        imageVector = Icons.Default.DocumentScanner,
                                        contentDescription = null,
                                        modifier = Modifier.size(64.dp),
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Button(
                                                onClick = onCameraClick,
                                                colors =
                                                        ButtonDefaults.buttonColors(
                                                                containerColor =
                                                                        MaterialTheme.colorScheme
                                                                                .secondaryContainer
                                                        ),
                                                shape = RoundedCornerShape(16.dp)
                                        ) {
                                                Icon(
                                                        Icons.Default.CameraAlt,
                                                        contentDescription = null,
                                                        tint =
                                                                MaterialTheme.colorScheme
                                                                        .onSecondaryContainer
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                        "Camera",
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSecondaryContainer
                                                )
                                        }
                                        Button(
                                                onClick = onGalleryClick,
                                                colors =
                                                        ButtonDefaults.buttonColors(
                                                                containerColor =
                                                                        MaterialTheme.colorScheme
                                                                                .secondaryContainer
                                                        ),
                                                shape = RoundedCornerShape(16.dp)
                                        ) {
                                                Icon(
                                                        Icons.Default.Image,
                                                        contentDescription = null,
                                                        tint =
                                                                MaterialTheme.colorScheme
                                                                        .onSecondaryContainer
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                        "Gallery",
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSecondaryContainer
                                                )
                                        }
                                }
                        }
                }
        }
}

// ─── FULLSCREEN IMAGE VIEWER ─────────────────────────────────────────────

@Composable
fun FullscreenImageViewer(
    imageUri: Uri,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUri,
                contentDescription = "Receipt Full View",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            )
            // Close button
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.5f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            // Hint text at bottom
            Text(
                "Tap anywhere to close",
                color = Color.White.copy(alpha = 0.5f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
            )
        }
    }
}

@Composable
fun ScanOcrResultsCard(
        amount: String,
        date: String,
        time: String,
        category: String,
        vendor: String,
        currency: String,
        onAmountChange: (String) -> Unit,
        onVendorChange: (String) -> Unit,
        onDateClick: () -> Unit,
        onTimeClick: () -> Unit,
        onCategoryClick: () -> Unit,
        enabled: Boolean = true
) {
        Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
        ) {
                Column(modifier = Modifier.padding(24.dp)) {
                        Text(
                                "✅ Extracted Details",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Text(
                                "⚠️ This is not perfect, double check the details.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(bottom = 16.dp)
                        )

                        // Amount
                        OutlinedTextField(
                                value = amount,
                                onValueChange = onAmountChange,
                                label = { Text("Total Amount") },
                                leadingIcon = {
                                        Text(
                                                currency,
                                                modifier =
                                                        Modifier.padding(start = 16.dp, end = 8.dp),
                                                fontWeight = FontWeight.Bold
                                        )
                                },
                                keyboardOptions =
                                        KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                enabled = enabled,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Vendor & Category
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                OutlinedTextField(
                                        value = vendor,
                                        onValueChange = onVendorChange,
                                        label = { Text("Vendor") },
                                        readOnly = false,
                                        enabled = enabled,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(16.dp)
                                )

                                Surface(
                                        onClick = { if (enabled) onCategoryClick() },
                                        modifier =
                                                Modifier.weight(1f)
                                                        .height(56.dp)
                                                        .align(Alignment.CenterVertically),
                                        shape = RoundedCornerShape(16.dp),
                                        color =
                                                MaterialTheme.colorScheme.secondaryContainer.copy(
                                                        alpha = if (enabled) 1f else 0.5f
                                                )
                                ) {
                                        Row(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                                Text(
                                                        category,
                                                        fontWeight = FontWeight.Medium,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSecondaryContainer
                                                )
                                                Icon(
                                                        Icons.Default.ArrowDropDown,
                                                        contentDescription = null,
                                                        tint =
                                                                MaterialTheme.colorScheme
                                                                        .onSecondaryContainer
                                                )
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Date & Time
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                Box(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                                value = date,
                                                onValueChange = {},
                                                label = { Text("Date") },
                                                singleLine = true,
                                                readOnly = true,
                                                enabled = enabled,
                                                trailingIcon = {
                                                        Icon(
                                                                Icons.Default.DateRange,
                                                                contentDescription = null
                                                        )
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                colors =
                                                        OutlinedTextFieldDefaults.colors(
                                                                disabledTextColor =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurface,
                                                                disabledLabelColor =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                        )
                                        Box(
                                                modifier =
                                                        Modifier.matchParentSize()
                                                                .background(Color.Transparent)
                                                                .clickable {
                                                                        if (enabled) onDateClick()
                                                                }
                                        )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                                value = time,
                                                onValueChange = {},
                                                label = { Text("Time") },
                                                singleLine = true,
                                                readOnly = true,
                                                enabled = enabled,
                                                trailingIcon = {
                                                        Icon(
                                                                Icons.Default.AccessTime,
                                                                contentDescription = null
                                                        )
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                colors =
                                                        OutlinedTextFieldDefaults.colors(
                                                                disabledTextColor =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurface,
                                                                disabledLabelColor =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                        )
                                        Box(
                                                modifier =
                                                        Modifier.matchParentSize()
                                                                .background(Color.Transparent)
                                                                .clickable {
                                                                        if (enabled) onTimeClick()
                                                                }
                                        )
                                }
                        }
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCategoryBottomSheet(
        show: Boolean,
        categories: List<Category>,
        onDismiss: () -> Unit,
        onSelect: (String) -> Unit
) {
        if (show) {
                ModalBottomSheet(
                        onDismissRequest = onDismiss,
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        containerColor = MaterialTheme.colorScheme.surface
                ) {
                        Column(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 16.dp)
                        ) {
                                Text(
                                        "Choose Category",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(24.dp))

                                categories.chunked(4).forEach { row ->
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                                row.forEach { category ->
                                                        Column(
                                                                modifier =
                                                                        Modifier.weight(1f)
                                                                                .clickable {
                                                                                        onSelect(
                                                                                                category.name
                                                                                        )
                                                                                }
                                                                                .padding(
                                                                                        vertical =
                                                                                                8.dp
                                                                                ),
                                                                horizontalAlignment =
                                                                        Alignment.CenterHorizontally
                                                        ) {
                                                                Box(
                                                                        modifier =
                                                                                Modifier.size(60.dp)
                                                                                        .background(
                                                                                                Color(android.graphics.Color.parseColor(category.color))
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.15f
                                                                                                        ),
                                                                                                RoundedCornerShape(
                                                                                                        18.dp
                                                                                                )
                                                                                        ),
                                                                        contentAlignment =
                                                                                Alignment.Center
                                                                ) {
                                                                        Box(
                                                                                modifier = Modifier.size(16.dp).background(Color(android.graphics.Color.parseColor(category.color)), CircleShape)
                                                                        )
                                                                }
                                                                Spacer(Modifier.height(8.dp))
                                                                Text(
                                                                        category.name,
                                                                        fontSize = 12.sp,
                                                                        fontWeight =
                                                                                FontWeight.Normal,
                                                                        textAlign =
                                                                                TextAlign.Center,
                                                                        maxLines = 1,
                                                                        overflow =
                                                                                androidx.compose.ui
                                                                                        .text.style
                                                                                        .TextOverflow
                                                                                        .Ellipsis
                                                                )
                                                        }
                                                }
                                                // Add invisible spacers if row is not full to
                                                // maintain alignment
                                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                        Spacer(Modifier.height(16.dp))
                                }
                                Spacer(Modifier.height(32.dp))
                        }
                }
        }
}

@Composable
fun ScanSaveButton(onClick: () -> Unit, isSaving: Boolean, enabled: Boolean) {
        Button(
                onClick = onClick,
                enabled = enabled && !isSaving,
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                        ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                        )
        ) {
                Crossfade(targetState = isSaving, label = "SaveButtonState") { saving ->
                        if (saving) {
                                CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                )
                        } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                                "Save Expense",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold
                                        )
                                }
                        }
                }
        }
}

// ─── CONFIDENCE INDICATOR ──────────────────────────────────────────────────

@Composable
fun ConfidenceIndicator(
    confidence: Float,
    modifier: Modifier = Modifier
) {
    val color = when {
        confidence >= 0.8f -> Color(0xFF4CAF50)  // Green
        confidence >= 0.5f -> Color(0xFFFFC107)  // Yellow
        else -> Color(0xFFF44336)                // Red
    }
    val label = when {
        confidence >= 0.8f -> "High Confidence"
        confidence >= 0.5f -> "Medium Confidence"
        else -> "Low Confidence"
    }
    val animatedProgress by animateFloatAsState(
        targetValue = confidence.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = EaseOutCubic),
        label = "confidence"
    )

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
                Text("${(confidence * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}

// ─── LINE ITEMS SECTION ────────────────────────────────────────────────────

@Composable
fun LineItemsSection(
    lineItems: List<com.kishan.trackeasy.ocr.LineItem>,
    currencySymbol: String = "₹",
    modifier: Modifier = Modifier
) {
    if (lineItems.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Line Items (${lineItems.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(8.dp))

                lineItems.forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            if (item.quantity != null) {
                                Text(
                                    "Qty: ${item.quantity.toInt()} × $currencySymbol${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(item.unitPrice ?: 0.0)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            "$currencySymbol${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(item.totalPrice)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (index < lineItems.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f), modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }
    }
}

// ─── TAX BREAKDOWN SECTION ─────────────────────────────────────────────────

@Composable
fun TaxBreakdownSection(
    taxes: List<com.kishan.trackeasy.ocr.TaxBreakdown>,
    currencySymbol: String = "₹",
    modifier: Modifier = Modifier
) {
    if (taxes.isEmpty()) return

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tax Breakdown", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(8.dp))

            taxes.forEach { tax ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${tax.label}${if (tax.rate != null) " @ ${tax.rate}%" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "$currencySymbol${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(tax.amount)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Total Tax", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "$currencySymbol${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(taxes.sumOf { it.amount })}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

// ─── PAYMENT METHOD BADGE ──────────────────────────────────────────────────

@Composable
fun PaymentMethodBadge(
    paymentMethod: com.kishan.trackeasy.ocr.PaymentMethod?,
    modifier: Modifier = Modifier
) {
    if (paymentMethod == null) return

    val icon = when (paymentMethod.type) {
        "UPI" -> Icons.Default.PhoneAndroid
        "Card" -> Icons.Default.CreditCard
        "Cash" -> Icons.Default.Payments
        "Wallet" -> Icons.Default.AccountBalanceWallet
        else -> Icons.Default.Payment
    }

    val label = buildString {
        append(paymentMethod.type)
        if (!paymentMethod.provider.isNullOrEmpty()) append(" • ${paymentMethod.provider}")
        if (!paymentMethod.last4.isNullOrEmpty()) append(" ••••${paymentMethod.last4}")
    }

    Card(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Medium)
        }
    }
}
