package com.kishan.trackeasy.analytics

import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kishan.trackeasy.viewmodel.AnalyticsTransaction
import com.kishan.trackeasy.viewmodel.CategoryBreakdown
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/* ============================================
 * CUMULATIVE BALANCE AREA CHART
 * ============================================ */

@Composable
fun CumulativeBalanceAreaChart(
        transactions: List<AnalyticsTransaction>,
        periodStart: Long,
        periodEnd: Long,
        startingBalanceForPeriod: Double,
        currency: String,
        walletColor: Color
) {
        val surfaceColor = MaterialTheme.colorScheme.surface
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
        val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant

        if (transactions.isEmpty()) {
                Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                ) {
                        Text(
                                "No data to display",
                                color = onSurfaceVariantColor,
                                style = MaterialTheme.typography.bodyMedium
                        )
                }
                return
        }

        val sortedTxns =
                transactions.filter { it.createdAt in periodStart..periodEnd }.sortedBy {
                        it.createdAt
                }
        val dataPoints = mutableListOf<Pair<Long, Double>>()
        var currentBalance = startingBalanceForPeriod

        dataPoints.add(periodStart to currentBalance)
        sortedTxns.forEach { txn ->
                if (txn.type == "income") currentBalance += txn.amount
                else currentBalance -= txn.amount
                dataPoints.add(txn.createdAt to currentBalance)
        }

        val lastTime = sortedTxns.lastOrNull()?.createdAt ?: periodEnd
        val finalEnd =
                if (periodEnd > System.currentTimeMillis()) System.currentTimeMillis()
                else periodEnd
        if (finalEnd > lastTime) {
                dataPoints.add(finalEnd to currentBalance)
        }

        val minBalance = dataPoints.minOfOrNull { it.second } ?: 0.0
        val maxBalance = dataPoints.maxOfOrNull { it.second } ?: 1.0
        val range = (maxBalance - minBalance).coerceAtLeast(1.0)
        val minY = minBalance - (range * 0.1)
        val maxY = maxBalance + (range * 0.1)
        val valueRange = maxY - minY
        val timeRange = (finalEnd - periodStart).coerceAtLeast(1L)

        val progress = remember { Animatable(0f) }
        LaunchedEffect(dataPoints) {
                progress.snapTo(0f)
                progress.animateTo(1f, animationSpec = tween(1500, easing = LinearOutSlowInEasing))
        }

        var scrubX by remember { mutableStateOf<Float?>(null) }
        var scrubValue by remember { mutableStateOf<Pair<Long, Double>?>(null) }

        Card(
                modifier = Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = surfaceColor)
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                                "Balance Over Time",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSurfaceColor
                        )
                        Spacer(Modifier.height(12.dp))

                        Box(modifier = Modifier.fillMaxWidth()) {
                                Canvas(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .height(220.dp)
                                                        .pointerInput(dataPoints) {
                                                                detectDragGestures(
                                                                        onDragStart = {
                                                                                scrubX = it.x
                                                                        },
                                                                        onDragEnd = {
                                                                                scrubX = null
                                                                                scrubValue = null
                                                                        },
                                                                        onDragCancel = {
                                                                                scrubX = null
                                                                                scrubValue = null
                                                                        }
                                                                ) { change, _ ->
                                                                        scrubX =
                                                                                change.position.x
                                                                                        .coerceIn(
                                                                                                0f,
                                                                                                size.width
                                                                                                        .toFloat()
                                                                                        )
                                                                }
                                                        }
                                                        .pointerInput(dataPoints) {
                                                                detectTapGestures(
                                                                        onPress = {
                                                                                scrubX = it.x
                                                                                tryAwaitRelease()
                                                                                scrubX = null
                                                                                scrubValue = null
                                                                        }
                                                                )
                                                        }
                                ) {
                                        val width = size.width
                                        val height = size.height
                                        if (dataPoints.size < 2) return@Canvas

                                        // Grid lines
                                        val gridColor = outlineVariantColor.copy(alpha = 0.3f)
                                        val lineCount = 4
                                        for (i in 0..lineCount) {
                                                val y = height - (i * height / lineCount)
                                                drawLine(
                                                        color = gridColor,
                                                        start = Offset(0f, y),
                                                        end = Offset(width, y),
                                                        strokeWidth = 1f,
                                                        pathEffect =
                                                                PathEffect.dashPathEffect(
                                                                        floatArrayOf(8f, 8f),
                                                                        0f
                                                                )
                                                )
                                        }

                                        val linePath = Path()
                                        val fillPath = Path()
                                        val points =
                                                dataPoints.map {
                                                        val x =
                                                                ((it.first - periodStart)
                                                                        .toFloat() /
                                                                        timeRange.toFloat()) * width
                                                        val y =
                                                                height -
                                                                        (((it.second - minY) /
                                                                                        valueRange) *
                                                                                        height)
                                                                                .toFloat()
                                                        Offset(x, y)
                                                }

                                        linePath.moveTo(points.first().x, points.first().y)
                                        fillPath.moveTo(points.first().x, points.first().y)

                                        for (i in 0 until points.size - 1) {
                                                val p1 = points[i]
                                                val p2 = points[i + 1]
                                                val midX = (p1.x + p2.x) / 2
                                                linePath.cubicTo(midX, p1.y, midX, p2.y, p2.x, p2.y)
                                                fillPath.cubicTo(midX, p1.y, midX, p2.y, p2.x, p2.y)
                                        }

                                        val measure =
                                                android.graphics.PathMeasure(
                                                        linePath.asAndroidPath(),
                                                        false
                                                )
                                        val animatedPath = Path()
                                        measure.getSegment(
                                                0f,
                                                measure.length * progress.value,
                                                animatedPath.asAndroidPath(),
                                                true
                                        )

                                        fillPath.lineTo(points.last().x, height)
                                        fillPath.lineTo(points.first().x, height)
                                        fillPath.close()

                                        val clipRect = Rect(0f, 0f, width * progress.value, height)
                                        clipPath(Path().apply { addRect(clipRect) }) {
                                                drawPath(
                                                        path = fillPath,
                                                        brush =
                                                                Brush.verticalGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        walletColor
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.4f
                                                                                                ),
                                                                                        Color.Transparent
                                                                                ),
                                                                        startY = 0f,
                                                                        endY = height
                                                                )
                                                )
                                        }

                                        drawPath(
                                                path = animatedPath,
                                                color = walletColor,
                                                style =
                                                        Stroke(
                                                                width = 3.dp.toPx(),
                                                                cap = StrokeCap.Round,
                                                                join = StrokeJoin.Round
                                                        )
                                        )

                                        // Scrub
                                        scrubX?.let { x ->
                                                val ratio = x / width
                                                val timeAtX =
                                                        periodStart + (timeRange * ratio).toLong()
                                                var closestPoint = dataPoints.first()
                                                var minDiff = Long.MAX_VALUE
                                                dataPoints.forEach { pt ->
                                                        val diff = abs(pt.first - timeAtX)
                                                        if (diff < minDiff) {
                                                                minDiff = diff
                                                                closestPoint = pt
                                                        }
                                                }
                                                scrubValue = closestPoint
                                                val pX =
                                                        ((closestPoint.first - periodStart)
                                                                .toFloat() / timeRange.toFloat()) *
                                                                width
                                                val pY =
                                                        height -
                                                                (((closestPoint.second - minY) /
                                                                                valueRange) *
                                                                                height)
                                                                        .toFloat()

                                                drawLine(
                                                        color =
                                                                onSurfaceVariantColor.copy(
                                                                        alpha = 0.4f
                                                                ),
                                                        start = Offset(pX, 0f),
                                                        end = Offset(pX, height),
                                                        strokeWidth = 2f,
                                                        pathEffect =
                                                                PathEffect.dashPathEffect(
                                                                        floatArrayOf(12f, 12f),
                                                                        0f
                                                                )
                                                )
                                                drawCircle(
                                                        color = surfaceColor,
                                                        radius = 8.dp.toPx(),
                                                        center = Offset(pX, pY)
                                                )
                                                drawCircle(
                                                        color = walletColor,
                                                        radius = 5.dp.toPx(),
                                                        center = Offset(pX, pY)
                                                )
                                        }
                                }

                                scrubValue?.let { (time, bal) ->
                                        val sdf =
                                                SimpleDateFormat(
                                                        "dd MMM, HH:mm",
                                                        Locale.getDefault()
                                                )
                                        Column(
                                                modifier =
                                                        Modifier.fillMaxWidth().padding(top = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                                Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = surfaceColor.copy(alpha = 0.95f),
                                                        shadowElevation = 4.dp
                                                ) {
                                                        Column(
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 12.dp,
                                                                                vertical = 8.dp
                                                                        ),
                                                                horizontalAlignment =
                                                                        Alignment.CenterHorizontally
                                                        ) {
                                                                Text(
                                                                        text =
                                                                                formatCurrency(
                                                                                        bal,
                                                                                        currency
                                                                                ),
                                                                        style =
                                                                                MaterialTheme
                                                                                        .typography
                                                                                        .titleMedium,
                                                                        fontWeight =
                                                                                FontWeight.Bold,
                                                                        color = onSurfaceColor
                                                                )
                                                                Text(
                                                                        text =
                                                                                sdf.format(
                                                                                        Date(time)
                                                                                ),
                                                                        style =
                                                                                MaterialTheme
                                                                                        .typography
                                                                                        .bodySmall,
                                                                        color =
                                                                                onSurfaceVariantColor
                                                                )
                                                        }
                                                }
                                        }
                                }
                        }
                }
        }
}

/* ============================================
 * ANIMATED DONUT CHART
 * ============================================ */

@Composable
fun AnimatedDonutChart(
        categoryBreakdown: List<CategoryBreakdown>,
        totalExpense: Double,
        currency: String,
        modifier: Modifier = Modifier
) {
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
        val surfaceColor = MaterialTheme.colorScheme.surface

        if (categoryBreakdown.isEmpty()) {
                Box(
                        modifier = modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                ) {
                        Text(
                                "No expenses yet",
                                color = onSurfaceVariantColor,
                                style = MaterialTheme.typography.bodyMedium
                        )
                }
                return
        }

        val sweepProgress = remember { Animatable(0f) }
        LaunchedEffect(categoryBreakdown) {
                sweepProgress.snapTo(0f)
                sweepProgress.animateTo(
                        1f,
                        animationSpec = tween(1200, easing = FastOutSlowInEasing)
                )
        }

        Card(
                modifier = modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = surfaceColor)
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                                "Expense Breakdown",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSurfaceColor
                        )
                        Spacer(Modifier.height(16.dp))

                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                // Donut chart
                                Box(
                                        modifier = Modifier.size(160.dp),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Canvas(modifier = Modifier.size(140.dp)) {
                                                val strokeWidth = 28.dp.toPx()
                                                val radius =
                                                        (min(size.width, size.height) -
                                                                strokeWidth) / 2
                                                val topLeft =
                                                        Offset(
                                                                (size.width -
                                                                        2 * radius -
                                                                        strokeWidth) / 2 +
                                                                        strokeWidth / 2,
                                                                (size.height -
                                                                        2 * radius -
                                                                        strokeWidth) / 2 +
                                                                        strokeWidth / 2
                                                        )
                                                val arcSize = Size(2 * radius, 2 * radius)

                                                var startAngle = -90f
                                                categoryBreakdown.forEach { cat ->
                                                        val sweep =
                                                                if (totalExpense > 0)
                                                                        (cat.amount / totalExpense *
                                                                                        360f)
                                                                                .toFloat()
                                                                else 0f
                                                        val animatedSweep =
                                                                sweep * sweepProgress.value
                                                        drawArc(
                                                                color = cat.color,
                                                                startAngle = startAngle,
                                                                sweepAngle = animatedSweep,
                                                                useCenter = false,
                                                                topLeft = topLeft,
                                                                size = arcSize,
                                                                style =
                                                                        Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )
                                                        startAngle += animatedSweep
                                                }
                                        }
                                        // Center text
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                        "Total",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = onSurfaceVariantColor
                                                )
                                                Text(
                                                        formatCurrency(totalExpense, currency),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = onSurfaceColor
                                                )
                                        }
                                }

                                Spacer(Modifier.width(16.dp))

                                // Legend
                                Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                        categoryBreakdown.take(5).forEach { cat ->
                                                val pct =
                                                        if (totalExpense > 0)
                                                                (cat.amount / totalExpense * 100)
                                                                        .toInt()
                                                        else 0
                                                Row(
                                                        verticalAlignment =
                                                                Alignment.CenterVertically
                                                ) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.size(10.dp)
                                                                                .clip(CircleShape)
                                                                                .background(
                                                                                        cat.color
                                                                                )
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(
                                                                cat.category,
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodySmall,
                                                                fontWeight = FontWeight.Medium,
                                                                color = onSurfaceColor,
                                                                modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                                "$pct%",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = onSurfaceVariantColor
                                                        )
                                                }
                                        }
                                }
                        }
                }
        }
}

/* ============================================
 * INCOME VS EXPENSE RING COMPARISON
 * ============================================ */

@Composable
fun IncomeVsExpenseRings(
        income: Double,
        expense: Double,
        currency: String,
        modifier: Modifier = Modifier
) {
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
        val surfaceColor = MaterialTheme.colorScheme.surface
        val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant

        val incomeColor = Color(0xFF4CAF50)
        val expenseColor = Color(0xFFFF5252)

        val incomeProgress = remember { Animatable(0f) }
        val expenseProgress = remember { Animatable(0f) }

        LaunchedEffect(income, expense) {
                incomeProgress.snapTo(0f)
                expenseProgress.snapTo(0f)
                incomeProgress.animateTo(
                        1f,
                        animationSpec = tween(1000, easing = FastOutSlowInEasing)
                )
        }
        LaunchedEffect(income, expense) {
                expenseProgress.animateTo(
                        1f,
                        animationSpec = tween(1200, 200, easing = FastOutSlowInEasing)
                )
        }

        val maxValue = maxOf(income, expense, 1.0)

        Card(
                modifier = modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = surfaceColor)
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                                "Income vs Expense",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSurfaceColor
                        )
                        Spacer(Modifier.height(16.dp))

                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                // Income Ring
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                                modifier = Modifier.size(110.dp),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Canvas(modifier = Modifier.size(100.dp)) {
                                                        val strokeWidth = 12.dp.toPx()
                                                        val r =
                                                                (min(size.width, size.height) -
                                                                        strokeWidth) / 2
                                                        val tl =
                                                                Offset(
                                                                        strokeWidth / 2,
                                                                        strokeWidth / 2
                                                                )
                                                        val aSize = Size(2 * r, 2 * r)
                                                        // Background track
                                                        drawArc(
                                                                color = surfaceVariantColor,
                                                                startAngle = -90f,
                                                                sweepAngle = 360f,
                                                                useCenter = false,
                                                                topLeft = tl,
                                                                size = aSize,
                                                                style =
                                                                        Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )
                                                        // Income arc
                                                        val sweep =
                                                                ((income / maxValue) * 360f)
                                                                        .toFloat() *
                                                                        incomeProgress.value
                                                        drawArc(
                                                                color = incomeColor,
                                                                startAngle = -90f,
                                                                sweepAngle = sweep,
                                                                useCenter = false,
                                                                topLeft = tl,
                                                                size = aSize,
                                                                style =
                                                                        Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )
                                                }
                                                Column(
                                                        horizontalAlignment =
                                                                Alignment.CenterHorizontally
                                                ) {
                                                        Text(
                                                                formatCurrency(income, currency),
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = incomeColor,
                                                                textAlign = TextAlign.Center
                                                        )
                                                }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                                "Income",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = onSurfaceVariantColor
                                        )
                                }

                                // Expense Ring
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                                modifier = Modifier.size(110.dp),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Canvas(modifier = Modifier.size(100.dp)) {
                                                        val strokeWidth = 12.dp.toPx()
                                                        val r =
                                                                (min(size.width, size.height) -
                                                                        strokeWidth) / 2
                                                        val tl =
                                                                Offset(
                                                                        strokeWidth / 2,
                                                                        strokeWidth / 2
                                                                )
                                                        val aSize = Size(2 * r, 2 * r)
                                                        drawArc(
                                                                color = surfaceVariantColor,
                                                                startAngle = -90f,
                                                                sweepAngle = 360f,
                                                                useCenter = false,
                                                                topLeft = tl,
                                                                size = aSize,
                                                                style =
                                                                        Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )
                                                        val sweep =
                                                                ((expense / maxValue) * 360f)
                                                                        .toFloat() *
                                                                        expenseProgress.value
                                                        drawArc(
                                                                color = expenseColor,
                                                                startAngle = -90f,
                                                                sweepAngle = sweep,
                                                                useCenter = false,
                                                                topLeft = tl,
                                                                size = aSize,
                                                                style =
                                                                        Stroke(
                                                                                width = strokeWidth,
                                                                                cap =
                                                                                        StrokeCap
                                                                                                .Round
                                                                        )
                                                        )
                                                }
                                                Column(
                                                        horizontalAlignment =
                                                                Alignment.CenterHorizontally
                                                ) {
                                                        Text(
                                                                formatCurrency(expense, currency),
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = expenseColor,
                                                                textAlign = TextAlign.Center
                                                        )
                                                }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                                "Expense",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = onSurfaceVariantColor
                                        )
                                }
                        }
                }
        }
}

/* ============================================
 * HORIZONTAL LEADERBOARD BAR CHART (Charts file version)
 * ============================================ */

@Composable
fun HorizontalLeaderboardBarChart(
        categoryBreakdown: List<CategoryBreakdown>,
        totalExpense: Double,
        currency: String
) {
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
        val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant

        if (categoryBreakdown.isEmpty()) {
                Box(
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        contentAlignment = Alignment.Center
                ) {
                        Text(
                                "No expenses available",
                                color = onSurfaceVariantColor,
                                style = MaterialTheme.typography.bodyMedium
                        )
                }
                return
        }

        val maxAmount = categoryBreakdown.maxOf { it.amount }

        Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
                categoryBreakdown.forEachIndexed { index, cat ->
                        val percentage =
                                if (totalExpense > 0) (cat.amount / totalExpense) * 100 else 0.0
                        val fillRatio =
                                if (maxAmount > 0) (cat.amount / maxAmount).toFloat() else 0f

                        val progress = remember { Animatable(0f) }
                        LaunchedEffect(fillRatio) {
                                progress.snapTo(0f)
                                progress.animateTo(
                                        fillRatio,
                                        animationSpec =
                                                tween(
                                                        1000 + (index * 150),
                                                        easing = LinearOutSlowInEasing
                                                )
                                )
                        }

                        Column {
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                // Ranking badge
                                                val badgeColor =
                                                        when (index) {
                                                                0 -> Color(0xFFFFD700) // Gold
                                                                1 -> Color(0xFFC0C0C0) // Silver
                                                                2 -> Color(0xFFCD7F32) // Bronze
                                                                else ->
                                                                        onSurfaceVariantColor.copy(
                                                                                alpha = 0.5f
                                                                        )
                                                        }
                                                Box(
                                                        modifier =
                                                                Modifier.size(24.dp)
                                                                        .clip(CircleShape)
                                                                        .background(
                                                                                badgeColor.copy(
                                                                                        alpha = 0.2f
                                                                                )
                                                                        ),
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        Text(
                                                                "#${index + 1}",
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = badgeColor
                                                        )
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                        cat.category,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = onSurfaceColor
                                                )
                                        }
                                        Text(
                                                "${formatCurrency(cat.amount, currency)} (${percentage.toInt()}%)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = onSurfaceVariantColor
                                        )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .height(12.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(surfaceVariantColor)
                                ) {
                                        Box(
                                                modifier =
                                                        Modifier.fillMaxWidth(progress.value)
                                                                .height(12.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(
                                                                        Brush.horizontalGradient(
                                                                                colors =
                                                                                        listOf(
                                                                                                cat.color
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.7f
                                                                                                        ),
                                                                                                cat.color
                                                                                        )
                                                                        )
                                                                )
                                        )
                                }
                        }
                }
        }
}

/* ============================================
 * DAY OF WEEK RADAR CHART (ENHANCED)
 * ============================================ */

@Composable
fun DayOfWeekRadarChart(transactions: List<AnalyticsTransaction>, walletColor: Color) {
        val daysOfWeek = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
        val outlineColor = MaterialTheme.colorScheme.outlineVariant
        val surfaceColor = MaterialTheme.colorScheme.surface
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface

        val expenses = transactions.filter { it.type == "expense" }
        val dayTotals = FloatArray(7) { 0f }

        expenses.forEach { txn ->
                val localDate =
                        Instant.ofEpochMilli(txn.createdAt)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                val dayIndex = localDate.dayOfWeek.value - 1
                dayTotals[dayIndex] += txn.amount.toFloat()
        }

        val maxTotal = dayTotals.maxOrNull() ?: 1f
        val safeMax = if (maxTotal <= 0f) 1f else maxTotal

        val progress = remember { Animatable(0f) }
        LaunchedEffect(dayTotals.toList()) {
                progress.snapTo(0f)
                progress.animateTo(1f, animationSpec = tween(1200, easing = LinearOutSlowInEasing))
        }

        // Use theme-aware label colors
        val labelColorArgb = onSurfaceVariantColor.toArgb()
        val gridLineColor = outlineColor.copy(alpha = 0.4f)
        val axisLineColor = outlineColor.copy(alpha = 0.6f)

        Card(
                modifier = Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = surfaceColor)
        ) {
                Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                                "Spending by Day",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSurfaceColor
                        )
                        Spacer(Modifier.height(8.dp))

                        Box(
                                modifier = Modifier.fillMaxWidth().height(280.dp),
                                contentAlignment = Alignment.Center
                        ) {
                                Canvas(modifier = Modifier.size(240.dp)) {
                                        val center = Offset(size.width / 2, size.height / 2)
                                        val radius = size.width / 2 - 24.dp.toPx()

                                        // Concentric polygons (web)
                                        val webLines = 4
                                        for (level in 1..webLines) {
                                                val levelRadius =
                                                        radius * (level.toFloat() / webLines)
                                                val path = Path()
                                                for (i in 0 until 7) {
                                                        val angle = (PI * 2 / 7) * i - (PI / 2)
                                                        val x =
                                                                center.x +
                                                                        cos(angle).toFloat() *
                                                                                levelRadius
                                                        val y =
                                                                center.y +
                                                                        sin(angle).toFloat() *
                                                                                levelRadius
                                                        if (i == 0) path.moveTo(x, y)
                                                        else path.lineTo(x, y)
                                                }
                                                path.close()
                                                drawPath(
                                                        path = path,
                                                        color = gridLineColor,
                                                        style =
                                                                Stroke(
                                                                        width = 1f,
                                                                        pathEffect =
                                                                                PathEffect
                                                                                        .dashPathEffect(
                                                                                                floatArrayOf(
                                                                                                        5f,
                                                                                                        5f
                                                                                                )
                                                                                        )
                                                                )
                                                )
                                        }

                                        // Axes
                                        val textPaint =
                                                android.graphics.Paint().apply {
                                                        color = labelColorArgb
                                                        textSize = 13.sp.toPx()
                                                        textAlign =
                                                                android.graphics.Paint.Align.CENTER
                                                        typeface = Typeface.DEFAULT_BOLD
                                                        isAntiAlias = true
                                                }

                                        for (i in 0 until 7) {
                                                val angle = (PI * 2 / 7) * i - (PI / 2)
                                                val endX = center.x + cos(angle).toFloat() * radius
                                                val endY = center.y + sin(angle).toFloat() * radius

                                                drawLine(
                                                        color = axisLineColor,
                                                        start = center,
                                                        end = Offset(endX, endY),
                                                        strokeWidth = 1f
                                                )

                                                val labelX =
                                                        center.x +
                                                                cos(angle).toFloat() *
                                                                        (radius + 18.dp.toPx())
                                                val labelY =
                                                        center.y +
                                                                sin(angle).toFloat() *
                                                                        (radius + 18.dp.toPx()) +
                                                                5f
                                                drawContext.canvas.nativeCanvas.drawText(
                                                        daysOfWeek[i],
                                                        labelX,
                                                        labelY,
                                                        textPaint
                                                )
                                        }

                                        // Data polygon with gradient fill
                                        val dataPath = Path()
                                        val dataPointsList = mutableListOf<Offset>()

                                        for (i in 0 until 7) {
                                                val valueRatio =
                                                        (dayTotals[i] / safeMax) * progress.value
                                                val itemRadius = radius * valueRatio
                                                val angle = (PI * 2 / 7) * i - (PI / 2)
                                                val x = center.x + cos(angle).toFloat() * itemRadius
                                                val y = center.y + sin(angle).toFloat() * itemRadius

                                                dataPointsList.add(Offset(x, y))
                                                if (i == 0) dataPath.moveTo(x, y)
                                                else dataPath.lineTo(x, y)
                                        }
                                        dataPath.close()

                                        // Gradient fill
                                        drawPath(
                                                path = dataPath,
                                                brush =
                                                        Brush.radialGradient(
                                                                colors =
                                                                        listOf(
                                                                                walletColor.copy(
                                                                                        alpha = 0.5f
                                                                                ),
                                                                                walletColor.copy(
                                                                                        alpha =
                                                                                                0.15f
                                                                                )
                                                                        ),
                                                                center = center,
                                                                radius = radius
                                                        )
                                        )

                                        // Outline
                                        drawPath(
                                                path = dataPath,
                                                color = walletColor,
                                                style =
                                                        Stroke(
                                                                width = 2.5.dp.toPx(),
                                                                join = StrokeJoin.Round
                                                        )
                                        )

                                        // Points with glow
                                        for (p in dataPointsList) {
                                                drawCircle(
                                                        color = walletColor.copy(alpha = 0.3f),
                                                        radius = 6.dp.toPx(),
                                                        center = p
                                                )
                                                drawCircle(
                                                        color = surfaceColor,
                                                        radius = 4.dp.toPx(),
                                                        center = p
                                                )
                                                drawCircle(
                                                        color = walletColor,
                                                        radius = 3.dp.toPx(),
                                                        center = p
                                                )
                                        }
                                }
                        }
                }
        }
}
