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
import com.kishan.trackeasy.home.MainActivity

class BalanceWidget : GlanceAppWidget() {

    companion object {
        // Responsive breakpoints — widget adapts fluidly to any size
        private val SIZE_1x1 = DpSize(57.dp, 57.dp)
        private val SIZE_2x1 = DpSize(130.dp, 57.dp)
        private val SIZE_2x2 = DpSize(130.dp, 130.dp)
        private val SIZE_3x2 = DpSize(200.dp, 130.dp)
        private val SIZE_4x2 = DpSize(270.dp, 130.dp)
        private val SIZE_4x3 = DpSize(270.dp, 200.dp)
        private val SIZE_5x3 = DpSize(340.dp, 200.dp)
    }

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_1x1, SIZE_2x1, SIZE_2x2, SIZE_3x2, SIZE_4x2, SIZE_4x3, SIZE_5x3)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = WidgetPreferences(context)
        val manager = androidx.glance.appwidget.GlanceAppWidgetManager(context)
        val appWidgetId = try { manager.getAppWidgetId(id) } catch (_: Exception) { -1 }

        provideContent {
            val ctx = LocalContext.current
            val prefsState = currentState<Preferences>()

            // Read config from widget state, fallback to DataStore
            val configJson = prefsState[stringPreferencesKey("config")]
            val config = if (configJson != null) {
                try { Gson().fromJson(configJson, WidgetInstanceConfig::class.java) } 
                catch (_: Exception) { WidgetInstanceConfig() }
            } else {
                // Fallback: first-time placement, read from shared DataStore
                kotlinx.coroutines.runBlocking {
                    if (appWidgetId != -1) prefs.getInstanceConfig(appWidgetId) else WidgetInstanceConfig()
                }
            }

            // Read snapshot from widget state, fallback to cached DataStore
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
            // Apply per-instance transparency
            val colors = if (!config.backgroundEnabled) {
                withAccent.copy(background = Color.Transparent, isTransparent = true)
            } else if (config.backgroundAlpha < 1f) {
                withAccent.copy(background = withAccent.background.copy(alpha = config.backgroundAlpha))
            } else withAccent

            BalanceContent(
                snapshot = snapshot,
                colors = colors,
                size = LocalSize.current,
                openApp = actionStartActivity(Intent(ctx, MainActivity::class.java))
            )
        }
    }
}

@Composable
private fun BalanceContent(
    snapshot: WidgetDataRepository.WidgetSnapshot?,
    colors: WidgetColors,
    size: DpSize,
    openApp: androidx.glance.action.Action
) {
    val cs = snapshot?.currencySymbol ?: "₹"
    val balance = snapshot?.balance ?: 0.0
    val todayExp = snapshot?.todayExpense ?: 0.0
    val todayInc = snapshot?.todayIncome ?: 0.0
    val monthExp = snapshot?.monthExpense ?: 0.0
    val monthInc = snapshot?.monthIncome ?: 0.0
    val walletName = snapshot?.walletName ?: "Wallet"
    val lastUpd = snapshot?.lastUpdated ?: 0L

    // Responsive balance format: use compact for narrow, full for wide
    fun responsiveBalance(widthThreshold: androidx.compose.ui.unit.Dp = 200.dp): String {
        return if (size.width >= widthThreshold) WidgetTheme.formatAmount(balance, cs)
        else WidgetTheme.formatCompact(balance, cs)
    }

    val pad = if (size.width >= 200.dp) 14.dp else if (size.width >= 100.dp) 10.dp else 6.dp
    val rootMod = GlanceModifier.fillMaxSize()
        .background(if (colors.isTransparent) ColorProvider(Color.Transparent) else ColorProvider(colors.background))
        .clickable(openApp).padding(pad)
    val finalMod = if (Build.VERSION.SDK_INT >= 31) rootMod.cornerRadius(16.dp) else rootMod

    Box(modifier = finalMod) {
        when {
            // ── 1×1: Balance only ──
            size.width < 100.dp && size.height < 100.dp -> {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Accent dot
                    AccentDot(colors, 6.dp)
                    Spacer(GlanceModifier.height(3.dp))
                    Text(
                        WidgetTheme.formatCompact(balance, cs),
                        style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        "↓${WidgetTheme.formatCompact(todayExp, cs)}",
                        style = TextStyle(color = ColorProvider(colors.expenseRed), fontSize = 9.sp),
                        maxLines = 1
                    )
                }
            }

            // ── 2×1: Compact row ──
            size.height < 100.dp -> {
                Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // Accent bar
                    val barMod = GlanceModifier.width(3.dp).fillMaxHeight().background(ColorProvider(colors.accent))
                    Box(modifier = if (Build.VERSION.SDK_INT >= 31) barMod.cornerRadius(2.dp) else barMod) {}
                    Spacer(GlanceModifier.width(8.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            responsiveBalance(180.dp),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Row {
                            Text("↑${WidgetTheme.formatCompact(todayInc, cs)}",
                                style = TextStyle(color = ColorProvider(colors.incomeGreen), fontSize = 10.sp), maxLines = 1)
                            Spacer(GlanceModifier.width(6.dp))
                            Text("↓${WidgetTheme.formatCompact(todayExp, cs)}",
                                style = TextStyle(color = ColorProvider(colors.expenseRed), fontSize = 10.sp), maxLines = 1)
                        }
                    }
                    Text(WidgetTheme.formatTime(lastUpd),
                        style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 8.sp), maxLines = 1)
                }
            }

            // ── 2×2: Wallet card ──
            size.width < 190.dp -> {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    // Header
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AccentDot(colors, 8.dp)
                        Spacer(GlanceModifier.width(5.dp))
                        Text(walletName, style = TextStyle(color = ColorProvider(colors.accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                        Spacer(GlanceModifier.defaultWeight())
                        Text(WidgetTheme.formatTime(lastUpd), style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 8.sp))
                    }
                    Spacer(GlanceModifier.height(6.dp))

                    // Balance
                    Text("Balance", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 10.sp))
                    Text(
                        responsiveBalance(200.dp),
                        style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.defaultWeight())

                    // Divider
                    Divider(colors)
                    Spacer(GlanceModifier.height(6.dp))

                    // Today row
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        MiniStat("Today In", WidgetTheme.formatCompact(todayInc, cs), colors.incomeGreen, colors, GlanceModifier.defaultWeight())
                        MiniStat("Today Out", WidgetTheme.formatCompact(todayExp, cs), colors.expenseRed, colors, GlanceModifier.defaultWeight())
                    }
                }
            }

            // ── 3×2 / 4×2: Wide split ──
            size.height < 180.dp -> {
                Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // Left: balance
                    Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentDot(colors, 8.dp)
                            Spacer(GlanceModifier.width(5.dp))
                            Text(walletName, style = TextStyle(color = ColorProvider(colors.accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            responsiveBalance(240.dp),
                            style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(2.dp))
                        Text(WidgetTheme.formatTime(lastUpd), style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 8.sp))
                    }

                    // Vertical divider
                    Box(modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(ColorProvider(colors.border))) {}
                    Spacer(GlanceModifier.width(12.dp))

                    // Right: 2×2 stat grid
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            MiniStat("↑ Today", WidgetTheme.formatCompact(todayInc, cs), colors.incomeGreen, colors, GlanceModifier.defaultWeight())
                            MiniStat("↓ Today", WidgetTheme.formatCompact(todayExp, cs), colors.expenseRed, colors, GlanceModifier.defaultWeight())
                        }
                        Spacer(GlanceModifier.height(6.dp))
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            MiniStat("Month In", WidgetTheme.formatCompact(monthInc, cs), colors.incomeGreen, colors, GlanceModifier.defaultWeight())
                            MiniStat("Month Out", WidgetTheme.formatCompact(monthExp, cs), colors.expenseRed, colors, GlanceModifier.defaultWeight())
                        }
                    }
                }
            }

            // ── 4×3+ / 5×3: Full dashboard ──
            else -> {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    // Header bar
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AccentDot(colors, 10.dp)
                        Spacer(GlanceModifier.width(6.dp))
                        Text("TrackEasy", style = TextStyle(color = ColorProvider(colors.accent), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        Spacer(GlanceModifier.width(4.dp))
                        Text("• $walletName", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 10.sp))
                        Spacer(GlanceModifier.defaultWeight())
                        Text(WidgetTheme.formatTime(lastUpd), style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 9.sp))
                    }
                    Spacer(GlanceModifier.height(8.dp))

                    // Big balance
                    Text("Wallet Balance", style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 10.sp))
                    Text(
                        WidgetTheme.formatAmount(balance, cs),
                        style = TextStyle(color = ColorProvider(colors.textPrimary), fontSize = 30.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(10.dp))

                    // Divider
                    Divider(colors)
                    Spacer(GlanceModifier.height(10.dp))

                    // 4-cell grid
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        MiniStat("Today In", WidgetTheme.formatCompact(todayInc, cs), colors.incomeGreen, colors, GlanceModifier.defaultWeight())
                        MiniStat("Today Out", WidgetTheme.formatCompact(todayExp, cs), colors.expenseRed, colors, GlanceModifier.defaultWeight())
                        MiniStat("Month In", WidgetTheme.formatCompact(monthInc, cs), colors.incomeGreen, colors, GlanceModifier.defaultWeight())
                        MiniStat("Month Out", WidgetTheme.formatCompact(monthExp, cs), colors.expenseRed, colors, GlanceModifier.defaultWeight())
                    }
                    Spacer(GlanceModifier.defaultWeight())

                    // Net savings bar
                    val netSavings = monthInc - monthExp
                    val savingsColor = if (netSavings >= 0) colors.incomeGreen else colors.expenseRed
                    val netBgMod = GlanceModifier.fillMaxWidth()
                        .background(ColorProvider(colors.backgroundSecondary))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                    Row(
                        modifier = if (Build.VERSION.SDK_INT >= 31) netBgMod.cornerRadius(10.dp) else netBgMod,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Net this month", style = TextStyle(color = ColorProvider(colors.textSecondary), fontSize = 11.sp))
                        Spacer(GlanceModifier.defaultWeight())
                        Text(
                            "${if (netSavings >= 0) "+" else ""}${WidgetTheme.formatAmount(netSavings, cs)}",
                            style = TextStyle(color = ColorProvider(savingsColor), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

// ── Shared composable helpers ──

@Composable
fun AccentDot(colors: WidgetColors, sizeDp: androidx.compose.ui.unit.Dp) {
    val mod = GlanceModifier.size(sizeDp).background(ColorProvider(colors.accent))
    Box(modifier = if (Build.VERSION.SDK_INT >= 31) mod.cornerRadius(sizeDp / 2) else mod) {}
}

@Composable
fun Divider(colors: WidgetColors) {
    Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(ColorProvider(colors.border))) {}
}

@Composable
fun MiniStat(label: String, value: String, valueColor: Color, colors: WidgetColors, modifier: GlanceModifier) {
    Column(modifier = modifier.padding(3.dp)) {
        Text(label, style = TextStyle(color = ColorProvider(colors.textMuted), fontSize = 9.sp))
        Spacer(GlanceModifier.height(1.dp))
        Text(value, style = TextStyle(color = ColorProvider(valueColor), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}
