package com.kishan.trackeasy.ai.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kishan.trackeasy.ai.model.AiMessage

private val categoryEmojis = mapOf(
    "Food" to "\uD83C\uDF54",
    "Transport" to "\uD83D\uDE97",
    "Shopping" to "\uD83D\uDED2",
    "Entertainment" to "\uD83C\uDFAC",
    "Health" to "\u2764\uFE0F",
    "Education" to "\uD83D\uDCDA",
    "Bills" to "\uD83D\uDCCB",
    "Rent" to "\uD83C\uDFE0",
    "Groceries" to "\uD83E\uDD66",
    "Travel" to "\u2708\uFE0F",
    "Salary" to "\uD83D\uDCB5",
    "Clothing" to "\uD83D\uDC55",
    "Subscriptions" to "\uD83D\uDCF1",
    "Utilities" to "\uD83D\uDCA1",
    "Insurance" to "\uD83D\uDEE1\uFE0F",
    "Fuel" to "\u26FD",
    "Dining" to "\uD83C\uDF7D\uFE0F",
    "Other" to "\uD83D\uDCCC"
)

@Composable
fun CategorySelectCardUi(
    msg: AiMessage.CategorySelectCard,
    onCategorySelected: (String) -> Unit = {}
) {
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("\uD83D\uDCC1", fontSize = 24.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    msg.prompt,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))

            // Category grid (3 columns)
            val rows = msg.categories.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowCats ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowCats.forEach { cat ->
                            val emoji = categoryEmojis[cat] ?: "\uD83D\uDCCC"
                            val isSelected = selectedCategory == cat
                            val bgColor by animateColorAsState(
                                targetValue = if (isSelected) Color(0xFF6C63FF)
                                else MaterialTheme.colorScheme.surface,
                                label = "catBg"
                            )
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) Color.White
                                else MaterialTheme.colorScheme.onSurface,
                                label = "catText"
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
                                        if (selectedCategory == null) {
                                            selectedCategory = cat
                                            onCategorySelected(cat)
                                        }
                                    }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(
                                        horizontal = 8.dp,
                                        vertical = 12.dp
                                    )
                                ) {
                                    Text(emoji, fontSize = 22.sp)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        cat,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = textColor,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        // Fill remaining space if incomplete row
                        val remaining = 3 - rowCats.size
                        repeat(remaining) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Custom input hint
            if (msg.allowCustom && selectedCategory == null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Or type a custom category below \u2328\uFE0F",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
