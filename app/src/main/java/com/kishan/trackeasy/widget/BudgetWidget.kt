package com.kishan.trackeasy.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.kishan.trackeasy.budget.BudgetActivity

class BudgetWidget : GlanceAppWidget() {

    companion object {
        private val SIZE_2x2 = DpSize(130.dp, 130.dp)
        private val SIZE_3x2 = DpSize(200.dp, 130.dp)
        private val SIZE_4x2 = DpSize(270.dp, 130.dp)
        private val SIZE_4x3 = DpSize(270.dp, 200.dp)
        private val SIZE_5x3 = DpSize(340.dp, 200.dp)
        private val SIZE_5x4 = DpSize(340.dp, 270.dp)
    }

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_2x2, SIZE_3x2, SIZE_4x2, SIZE_4x3, SIZE_5x3, SIZE_5x4)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = WidgetPreferences(context)
        val manager = androidx.glance.appwidget.GlanceAppWidgetManager(context)
        val appWidgetId = try { manager.getAppWidgetId(id) } catch (_: Exception) { -1 }

        provideContent {
            val ctx = LocalContext.current
            val prefsState = currentState<Preferences>()

            val configJson = prefsState[stringPreferencesKey("config")]
            val config = if (configJson != null) {
                try { Gson().fromJson(configJson, WidgetInstanceConfig::class.java) } 
                catch (_: Exception) { WidgetInstanceConfig() }
            } else {
                kotlinx.coroutines.runBlocking {
                    if (appWidgetId != -1) prefs.getInstanceConfig(appWidgetId) else WidgetInstanceConfig()
                }
            }

            val snapshotJson = prefsState[stringPreferencesKey("snapshot")]
            val snapshot = if (snapshotJson != null) {
                try { Gson().fromJson(snapshotJson, WidgetDataRepository.WidgetSnapshot::class.java) }
                catch (_: Exception) { null }
            } else {
                kotlinx.coroutines.runBlocking { prefs.getCachedSnapshot() }
            }

            val isSystemDark = (ctx.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            val baseColors = WidgetTheme.resolve(config.theme, isSystemDark)
            val withAccent = WidgetTheme.withAccent(baseColors, snapshot?.walletColorHex ?: "#FF9800")
            val colors = if (!config.backgroundEnabled) {
                withAccent.copy(background = Color.Transparent, isTransparent = true)
            } else if (config.backgroundAlpha < 1f) {
                withAccent.copy(background = withAccent.background.copy(alpha = config.backgroundAlpha))
            } else withAccent

            BudgetContent(
                snapshot = snapshot,
                colors = colors,
                size = LocalSize.current,
                openBudget = actionStartActivity(Intent(ctx, BudgetActivity::class.java))
            )
        }
    }
}

@Composable
private fun BudgetContent(
    snapshot: WidgetDataRepository.WidgetSnapshot?,
    colors: WidgetColors,
    size: DpSize,
    openBudget: androidx.glance.action.Action
) {
    val budgets = snapshot?.topBudgets ?: emptyList()
    val cs = snapshot?.currencySymbol ?: "₹"

    val pad = if (size.width >= 200.dp) 14.dp else 10.dp
    val rootMod = GlanceModifier.fillMaxSize()
        .background(if (colors.isTransparent) ColorProvider(Color.Transparent) else ColorProvider(colors.background))
        .clickable(openBudget).padding(pad)
    val finalMod = if (Build.VERSION.SDK_INT >= 31) rootMod.cornerRadius(16.dp) else rootMod

    Box(modifier = finalMod) {
        if (budgets.isEmpty()) {
            // ── Empty state ──
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("📊", style = TextStyle(fontSize = 24.sp))
                Spacer(GlanceModifier.height(6.dp))
                Text("No budgets set", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 13.sp, fontWeight = FontWeight.Medium))
                Spacer(GlanceModifier.height(2.dp))
                Text("Tap to create one", style = TextStyle(color = ColorProvider(colors.accent), fontSize = 11.sp))
            }
            return@Box
        }

        Column(modifier = GlanceModifier.fillMaxSize()) {
            // ── Header ──
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AccentDot(colors, 8.dp)
                Spacer(GlanceModifier.width(5.dp))
                Text("Budgets", style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 13.sp, fontWeight = FontWeight.Bold))
                Spacer(GlanceModifier.defaultWeight())
                val overCount = budgets.count { it.isOver }
                if (overCount > 0) {
                    val alertBg = GlanceModifier.background(ColorProvider(colors.expenseRed.copy(alpha = 0.15f)))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                    Box(modifier = if (Build.VERSION.SDK_INT >= 31) alertBg.cornerRadius(6.dp) else alertBg) {
                        Text("$overCount over", style = TextStyle(color = ColorProvider(colors.expenseRed), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
            Spacer(GlanceModifier.height(8.dp))

            // ── Budget rows — adaptive count ──
            val maxItems = when {
                size.height >= 260.dp -> 6
                size.height >= 200.dp -> 4
                size.height >= 130.dp -> if (size.width >= 200.dp) 3 else 2
                else -> 2
            }

            budgets.take(maxItems).forEachIndexed { idx, budget ->
                BudgetRow(budget, cs, colors, size)
                if (idx < minOf(budgets.size, maxItems) - 1) Spacer(GlanceModifier.height(6.dp))
            }

            // ── "View all" footer ──
            if (budgets.size > maxItems) {
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    "+ ${budgets.size - maxItems} more budgets",
                    style = TextStyle(color = ColorProvider(colors.accent), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

@Composable
private fun BudgetRow(
    budget: WidgetDataRepository.BudgetItem,
    cs: String,
    colors: WidgetColors,
    size: DpSize
) {
    val progressColor = when {
        budget.percentUsed >= 1.0  -> colors.expenseRed
        budget.percentUsed >= 0.85 -> Color(0xFFFF9800)
        budget.percentUsed >= 0.5  -> Color(0xFFFFC107)
        else                       -> colors.incomeGreen
    }
    val pct = budget.percentUsed.coerceIn(0.0, 1.0).toFloat()

    Column(modifier = GlanceModifier.fillMaxWidth()) {
        // Category + amounts
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Category indicator dot
            val dotColor = when {
                budget.isOver -> colors.expenseRed
                budget.percentUsed >= 0.85 -> Color(0xFFFF9800)
                else -> colors.incomeGreen
            }
            val dotMod = GlanceModifier.size(6.dp).background(ColorProvider(dotColor))
            Box(modifier = if (Build.VERSION.SDK_INT >= 31) dotMod.cornerRadius(3.dp) else dotMod) {}
            Spacer(GlanceModifier.width(5.dp))

            Text(
                budget.category,
                style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )

            // Show full amounts in wide layouts, compact in narrow
            val amountText = if (size.width >= 200.dp) {
                "${WidgetTheme.formatAmount(budget.spentAmount, cs)} / ${WidgetTheme.formatAmount(budget.limitAmount, cs)}"
            } else {
                "${WidgetTheme.formatCompact(budget.spentAmount, cs)}/${WidgetTheme.formatCompact(budget.limitAmount, cs)}"
            }
            Text(
                amountText,
                style = TextStyle(
                    color = ColorProvider(if (budget.isOver) colors.expenseRed else colors.textSecondary),
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
        }
        Spacer(GlanceModifier.height(3.dp))

        // ── Progress bar ──
        val barHeight = 6.dp
        val trackMod = GlanceModifier.fillMaxWidth().height(barHeight).background(ColorProvider(colors.progressTrack))
        Box(modifier = if (Build.VERSION.SDK_INT >= 31) trackMod.cornerRadius(3.dp) else trackMod) {
            // Calculate fill width as percentage of parent
            // We can't use fractional fillMaxWidth in Glance, so we use a fixed width estimation
            val estimatedWidth = size.width - (if (size.width >= 200.dp) 28.dp else 20.dp)
            val fillW = estimatedWidth * (if (pct.isNaN() || pct.isInfinite()) 0f else pct)
            val fillMod = GlanceModifier.fillMaxHeight().width(fillW).background(ColorProvider(progressColor))
            Box(
                modifier = if (Build.VERSION.SDK_INT >= 31) fillMod.cornerRadius(3.dp) else fillMod,
                contentAlignment = Alignment.CenterEnd
            ) {}
        }
    }
}
