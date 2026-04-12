package com.kishan.trackeasy.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Animated shimmer skeleton for list items
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp
) {
    val shimmerColors = listOf(
        MaterialTheme.colorScheme.surfaceVariant,
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        MaterialTheme.colorScheme.surfaceVariant,
    )
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )
    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 200f, translateAnim - 200f),
        end = Offset(translateAnim, translateAnim)
    )
    Box(modifier = modifier.clip(RoundedCornerShape(cornerRadius)).background(brush))
}

// Transaction list item skeleton
@Composable
fun TransactionItemSkeleton() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkeletonBox(modifier = Modifier.size(44.dp), cornerRadius = 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            SkeletonBox(modifier = Modifier.fillMaxWidth(0.6f).height(14.dp))
            Spacer(Modifier.height(6.dp))
            SkeletonBox(modifier = Modifier.fillMaxWidth(0.4f).height(11.dp))
        }
        SkeletonBox(modifier = Modifier.width(60.dp).height(16.dp))
    }
}

// Balance card skeleton
@Composable
fun BalanceCardSkeleton() {
    Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            SkeletonBox(modifier = Modifier.width(80.dp).height(12.dp))
            Spacer(Modifier.height(8.dp))
            SkeletonBox(modifier = Modifier.width(160.dp).height(32.dp))
            Spacer(Modifier.height(16.dp))
            Row {
                SkeletonBox(modifier = Modifier.weight(1f).height(40.dp))
                Spacer(Modifier.width(12.dp))
                SkeletonBox(modifier = Modifier.weight(1f).height(40.dp))
            }
        }
    }
}

// Budget card skeleton
@Composable
fun BudgetCardSkeleton() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(modifier = Modifier.size(40.dp), cornerRadius = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.5f).height(14.dp))
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.35f).height(11.dp))
                }
                SkeletonBox(modifier = Modifier.width(70.dp).height(16.dp))
            }
            Spacer(Modifier.height(12.dp))
            SkeletonBox(modifier = Modifier.fillMaxWidth().height(8.dp), cornerRadius = 4.dp)
            Spacer(Modifier.height(8.dp))
            Row {
                SkeletonBox(modifier = Modifier.width(80.dp).height(11.dp))
                Spacer(Modifier.weight(1f))
                SkeletonBox(modifier = Modifier.width(50.dp).height(11.dp))
            }
        }
    }
}

// Goal card skeleton
@Composable
fun GoalCardSkeleton() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(modifier = Modifier.size(48.dp), cornerRadius = 24.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(16.dp))
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.4f).height(12.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            SkeletonBox(modifier = Modifier.fillMaxWidth().height(10.dp), cornerRadius = 5.dp)
            Spacer(Modifier.height(10.dp))
            Row {
                SkeletonBox(modifier = Modifier.width(90.dp).height(12.dp))
                Spacer(Modifier.weight(1f))
                SkeletonBox(modifier = Modifier.width(60.dp).height(12.dp))
            }
        }
    }
}

// Summary card skeleton for overview sections
@Composable
fun SummaryCardSkeleton() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SkeletonBox(modifier = Modifier.size(80.dp), cornerRadius = 40.dp)
            Spacer(Modifier.height(16.dp))
            SkeletonBox(modifier = Modifier.width(120.dp).height(14.dp))
            Spacer(Modifier.height(8.dp))
            SkeletonBox(modifier = Modifier.width(180.dp).height(28.dp))
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SkeletonBox(modifier = Modifier.width(80.dp).height(40.dp), cornerRadius = 12.dp)
                SkeletonBox(modifier = Modifier.width(80.dp).height(40.dp), cornerRadius = 12.dp)
                SkeletonBox(modifier = Modifier.width(80.dp).height(40.dp), cornerRadius = 12.dp)
            }
        }
    }
}

// Settings item skeleton
@Composable
fun SettingsItemSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkeletonBox(modifier = Modifier.size(40.dp), cornerRadius = 20.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            SkeletonBox(modifier = Modifier.fillMaxWidth(0.5f).height(14.dp))
            Spacer(Modifier.height(4.dp))
            SkeletonBox(modifier = Modifier.fillMaxWidth(0.7f).height(11.dp))
        }
    }
}
