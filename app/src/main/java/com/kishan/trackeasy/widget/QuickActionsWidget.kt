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
import androidx.glance.action.Action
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
import com.kishan.trackeasy.expense.AddExpenseActivity
import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.income.AddIncomeActivity

class QuickActionsWidget : GlanceAppWidget() {

    companion object {
        private val SIZE_1x1 = DpSize(57.dp, 57.dp)
        private val SIZE_2x1 = DpSize(130.dp, 57.dp)
        private val SIZE_2x2 = DpSize(130.dp, 130.dp)
        private val SIZE_3x2 = DpSize(200.dp, 130.dp)
        private val SIZE_4x2 = DpSize(270.dp, 130.dp)
        private val SIZE_4x3 = DpSize(270.dp, 200.dp)
    }

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_1x1, SIZE_2x1, SIZE_2x2, SIZE_3x2, SIZE_4x2, SIZE_4x3)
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

            QuickContent(
                snapshot = snapshot,
                colors = colors,
                size = LocalSize.current,
                addExpense = actionStartActivity(Intent(ctx, AddExpenseActivity::class.java)),
                addIncome = actionStartActivity(Intent(ctx, AddIncomeActivity::class.java)),
                openApp = actionStartActivity(Intent(ctx, MainActivity::class.java))
            )
        }
    }
}

@Composable
private fun QuickContent(
    snapshot: WidgetDataRepository.WidgetSnapshot?,
    colors: WidgetColors,
    size: DpSize,
    addExpense: Action,
    addIncome: Action,
    openApp: Action
) {
    val cs = snapshot?.currencySymbol ?: "₹"
    val balance = snapshot?.balance ?: 0.0

    val pad = when {
        size.width < 100.dp -> 4.dp
        size.width < 200.dp -> 8.dp
        else -> 14.dp
    }
    val rootMod = GlanceModifier.fillMaxSize()
        .background(if (colors.isTransparent) ColorProvider(Color.Transparent) else ColorProvider(colors.background))
        .padding(pad)
    val finalMod = if (Build.VERSION.SDK_INT >= 31) rootMod.cornerRadius(16.dp) else rootMod

    Box(modifier = finalMod) {
        when {
            // ── 1×1: App-icon-sized "Add Expense" shortcut ──
            size.width < 100.dp && size.height < 100.dp -> {
                Box(
                    modifier = GlanceModifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val btnMod = GlanceModifier.size(46.dp)
                        .background(ColorProvider(colors.accent))
                        .clickable(addExpense)
                    Box(
                        modifier = if (Build.VERSION.SDK_INT >= 31) btnMod.cornerRadius(23.dp) else btnMod,
                        contentAlignment = Alignment.Center
                    ) {
                        Text("₹", style = TextStyle(color = ColorProvider(Color.White), fontSize = 22.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }

            // ── 2×1: Two action buttons side by side ──
            size.height < 100.dp -> {
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Add Expense circular button
                    val expMod = GlanceModifier.size(42.dp).background(ColorProvider(colors.expenseRed)).clickable(addExpense)
                    Box(
                        modifier = if (Build.VERSION.SDK_INT >= 31) expMod.cornerRadius(21.dp) else expMod,
                        contentAlignment = Alignment.Center
                    ) {
                        Text("−", style = TextStyle(color = ColorProvider(Color.White), fontSize = 22.sp, fontWeight = FontWeight.Bold))
                    }

                    Spacer(GlanceModifier.width(6.dp))

                    // Balance in middle
                    Column(modifier = GlanceModifier.defaultWeight().clickable(openApp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(WidgetTheme.formatCompact(balance, cs),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    }

                    Spacer(GlanceModifier.width(6.dp))

                    // Add Income circular button
                    val incMod = GlanceModifier.size(42.dp).background(ColorProvider(colors.incomeGreen)).clickable(addIncome)
                    Box(
                        modifier = if (Build.VERSION.SDK_INT >= 31) incMod.cornerRadius(21.dp) else incMod,
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", style = TextStyle(color = ColorProvider(Color.White), fontSize = 22.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }

            // ── 2×2: Compact — balance + stacked buttons ──
            size.width < 190.dp -> {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    // Header
                    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openApp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentDot(colors, 6.dp)
                            Spacer(GlanceModifier.width(4.dp))
                            Text("Quick Add", style = TextStyle(color = ColorProvider(colors.accent), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                        }
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            WidgetTheme.formatCompact(balance, cs),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                    Spacer(GlanceModifier.defaultWeight())

                    // Compact stacked action buttons
                    SmallActionButton("− Expense", colors.expenseRed, addExpense, GlanceModifier.fillMaxWidth())
                    Spacer(GlanceModifier.height(4.dp))
                    SmallActionButton("+ Income", colors.incomeGreen, addIncome, GlanceModifier.fillMaxWidth())
                }
            }

            // ── 3×2: Medium — balance left, stacked buttons right ──
            size.width < 260.dp && size.height < 180.dp -> {
                Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // Left: Balance
                    Column(
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openApp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentDot(colors, 8.dp)
                            Spacer(GlanceModifier.width(5.dp))
                            Text("Quick Add", style = TextStyle(color = ColorProvider(colors.accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text("Balance", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 10.sp))
                        Text(
                            WidgetTheme.formatCompact(balance, cs),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }

                    // Divider
                    Box(modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(ColorProvider(colors.border))) {}
                    Spacer(GlanceModifier.width(10.dp))

                    // Right: Stacked buttons
                    Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        ActionButton("− Expense", colors.expenseRed, addExpense, GlanceModifier.width(100.dp))
                        Spacer(GlanceModifier.height(8.dp))
                        ActionButton("+ Income", colors.incomeGreen, addIncome, GlanceModifier.width(100.dp))
                    }
                }
            }

            // ── 4×2+: Wide — full balance + today stats + stacked buttons ──
            size.height < 180.dp -> {
                Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // Left: Balance + stats
                    Column(
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openApp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentDot(colors, 8.dp)
                            Spacer(GlanceModifier.width(5.dp))
                            Text("Quick Add", style = TextStyle(color = ColorProvider(colors.accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text("Balance", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 10.sp))
                        Text(
                            WidgetTheme.formatAmount(balance, cs),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 22.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Row {
                            Text("↑${WidgetTheme.formatCompact(snapshot?.todayIncome ?: 0.0, cs)}",
                                style = TextStyle(color = ColorProvider(colors.incomeGreen), fontSize = 10.sp), maxLines = 1)
                            Spacer(GlanceModifier.width(6.dp))
                            Text("↓${WidgetTheme.formatCompact(snapshot?.todayExpense ?: 0.0, cs)}",
                                style = TextStyle(color = ColorProvider(colors.expenseRed), fontSize = 10.sp), maxLines = 1)
                        }
                    }

                    // Divider
                    Box(modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(ColorProvider(colors.border))) {}
                    Spacer(GlanceModifier.width(12.dp))

                    // Right: Stacked buttons
                    Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        ActionButton("− Add Expense", colors.expenseRed, addExpense, GlanceModifier.width(120.dp))
                        Spacer(GlanceModifier.height(8.dp))
                        ActionButton("+ Add Income", colors.incomeGreen, addIncome, GlanceModifier.width(120.dp))
                    }
                }
            }

            // ── 4×3+: Tall — full dashboard with stacked buttons ──
            else -> {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    // Header
                    Row(modifier = GlanceModifier.fillMaxWidth().clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                        AccentDot(colors, 10.dp)
                        Spacer(GlanceModifier.width(6.dp))
                        Text("Quick Add", style = TextStyle(color = ColorProvider(colors.accent), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        Spacer(GlanceModifier.defaultWeight())
                        Text(WidgetTheme.formatTime(snapshot?.lastUpdated ?: 0L),
                            style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 9.sp))
                    }
                    Spacer(GlanceModifier.height(6.dp))

                    // Balance
                    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openApp)) {
                        Text("Balance", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 10.sp))
                        Text(
                            WidgetTheme.formatAmount(balance, cs),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 26.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Row {
                            MiniStat("Today In", WidgetTheme.formatCompact(snapshot?.todayIncome ?: 0.0, cs), colors.incomeGreen, colors, GlanceModifier.defaultWeight())
                            MiniStat("Today Out", WidgetTheme.formatCompact(snapshot?.todayExpense ?: 0.0, cs), colors.expenseRed, colors, GlanceModifier.defaultWeight())
                        }
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    // Divider
                    Divider(colors)
                    Spacer(GlanceModifier.height(10.dp))

                    // Stacked action buttons
                    ActionButton("−  Add Expense", colors.expenseRed, addExpense, GlanceModifier.fillMaxWidth())
                    Spacer(GlanceModifier.height(6.dp))
                    ActionButton("+  Add Income", colors.incomeGreen, addIncome, GlanceModifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Styled action button — normal size for wide layouts */
@Composable
private fun ActionButton(label: String, bgColor: Color, action: Action, modifier: GlanceModifier) {
    val btnMod = modifier
        .background(ColorProvider(bgColor))
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .clickable(action)
    Box(
        modifier = if (Build.VERSION.SDK_INT >= 31) btnMod.cornerRadius(12.dp) else btnMod,
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** Compact action button — smaller padding for 2x2 widgets */
@Composable
private fun SmallActionButton(label: String, bgColor: Color, action: Action, modifier: GlanceModifier) {
    val btnMod = modifier
        .background(ColorProvider(bgColor))
        .padding(horizontal = 8.dp, vertical = 6.dp)
        .clickable(action)
    Box(
        modifier = if (Build.VERSION.SDK_INT >= 31) btnMod.cornerRadius(10.dp) else btnMod,
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}
