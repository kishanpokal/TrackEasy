package com.kishan.trackeasy.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kishan.trackeasy.ai.model.AiMessage

@Composable
fun GoalPlanCardUi(
    msg: AiMessage.GoalPlanCard,
    onSaveGoal: (AiMessage.GoalPlanCard) -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Header with gradient accent
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF6C63FF), Color(0xFF4ECDC4))
                            ),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("\uD83C\uDFAF", fontSize = 20.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Goal Plan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        msg.goalName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Target Amount
            GoalDetailRow(
                icon = "\uD83D\uDCB0",
                label = "Target Amount",
                value = "${msg.currency}${String.format(java.util.Locale.getDefault(), "%,.0f", msg.targetAmount)}"
            )

            Spacer(Modifier.height(12.dp))

            // Monthly Saving
            GoalDetailRow(
                icon = "\uD83D\uDCCA",
                label = "Monthly Saving",
                value = "${msg.currency}${String.format(java.util.Locale.getDefault(), "%,.0f", msg.monthlySaving)}/mo"
            )

            Spacer(Modifier.height(12.dp))

            // Timeline
            GoalDetailRow(
                icon = "\u23F0",
                label = "Timeline",
                value = "${msg.monthsToGoal} months"
            )

            Spacer(Modifier.height(12.dp))

            // Target Date
            val dateFormat = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
            GoalDetailRow(
                icon = "\uD83D\uDCC5",
                label = "Target Date",
                value = dateFormat.format(java.util.Date(msg.targetDate))
            )

            Spacer(Modifier.height(12.dp))

            // Priority
            val priorityColor = when (msg.priority.lowercase()) {
                "high" -> Color(0xFFE53935)
                "medium" -> Color(0xFFFF9800)
                else -> Color(0xFF4CAF50)
            }
            val priorityEmoji = when (msg.priority.lowercase()) {
                "high" -> "\uD83D\uDD34"
                "medium" -> "\uD83D\uDFE1"
                else -> "\uD83D\uDFE2"
            }
            GoalDetailRow(
                icon = priorityEmoji,
                label = "Priority",
                value = msg.priority,
                valueColor = priorityColor
            )

            Spacer(Modifier.height(16.dp))

            // Progress visualization (starting at 0%)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Progress",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${msg.currency}0 / ${msg.currency}${String.format(java.util.Locale.getDefault(), "%,.0f", msg.targetAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.02f) // 0% start
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF6C63FF), Color(0xFF4ECDC4))
                                )
                            )
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))

            // Save Button
            Button(
                onClick = { onSaveGoal(msg) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF6C63FF)
                )
            ) {
                Text(
                    "\uD83D\uDCBE  Save to Goals",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun GoalDetailRow(
    icon: String,
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 18.sp)
            Spacer(Modifier.width(10.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
