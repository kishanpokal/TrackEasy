package com.kishan.trackeasy.ai.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kishan.trackeasy.ai.model.AiMessage

@Composable
fun QuestionCardUi(
    msg: AiMessage.QuestionCard,
    onOptionSelected: (String) -> Unit = {}
) {
    var selectedOption by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Question with emoji
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(msg.emoji, fontSize = 24.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    msg.questionText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Option chips
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Show options in rows of 2-3
                val rows = msg.options.chunked(if (msg.options.size <= 3) msg.options.size else 2)
                rows.forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowOptions.forEach { option ->
                            val isSelected = selectedOption == option
                            val bgColor by animateColorAsState(
                                targetValue = if (isSelected) Color(0xFF6C63FF)
                                else MaterialTheme.colorScheme.surface,
                                label = "optionBg"
                            )
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) Color.White
                                else MaterialTheme.colorScheme.onSurface,
                                label = "optionText"
                            )

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = bgColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (!isSelected) Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(12.dp)
                                        ) else Modifier
                                    )
                                    .clickable {
                                        if (selectedOption == null) {
                                            selectedOption = option
                                            onOptionSelected(option)
                                        }
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(
                                        horizontal = 12.dp,
                                        vertical = 12.dp
                                    )
                                ) {
                                    Text(
                                        option,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = textColor,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                        // Fill remaining space if odd number
                        if (rowOptions.size < 2 && msg.options.size > 3) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Custom input hint
            if (msg.allowCustom && selectedOption == null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Or type your own answer below \u2328\uFE0F",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
