package com.kishan.trackeasy.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kishan.trackeasy.ai.model.AiMessage

@Composable
fun ActionResultCardUi(msg: AiMessage.ActionResultCard) {
    val (gradientColors, emoji) = if (msg.success) {
        listOf(Color(0xFF4CAF50), Color(0xFF2E7D32)) to when (msg.actionType) {
            "GOAL_SAVED" -> "\uD83C\uDFAF"
            "BUDGET_SAVED" -> "\uD83D\uDCCA"
            else -> "\u2705"
        }
    } else {
        listOf(Color(0xFFE53935), Color(0xFFC62828)) to "\u274C"
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(gradientColors),
                    RoundedCornerShape(20.dp)
                )
                .padding(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(emoji, fontSize = 36.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    msg.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    msg.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
