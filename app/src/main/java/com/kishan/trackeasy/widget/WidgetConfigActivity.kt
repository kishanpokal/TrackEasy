package com.kishan.trackeasy.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import com.google.gson.Gson
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

enum class WidgetType(val displayName: String) {
    BALANCE("Balance Widget"),
    BUDGET("Budget Widget"),
    QUICK_ACTIONS("Quick Actions Widget")
}

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val widgetType = detectWidgetType(appWidgetId)

        // Load existing config to pre-fill fields
        val scope = MainScope()
        scope.launch {
            val prefs = WidgetPreferences(this@WidgetConfigActivity)
            val existingConfig = prefs.getInstanceConfig(appWidgetId)

            runOnUiThread {
                setContent {
                    val isDark = (resources.configuration.uiMode and
                            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                            android.content.res.Configuration.UI_MODE_NIGHT_YES
                    TrackEasyTheme(themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        WidgetSettingsScreen(
                            widgetType = widgetType,
                            initialConfig = existingConfig,
                            onSave = { config -> applyAndFinish(config, widgetType) },
                            onCancel = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun detectWidgetType(widgetId: Int): WidgetType {
        val awm = AppWidgetManager.getInstance(this)
        val info = awm.getAppWidgetInfo(widgetId)
        return when (info?.provider?.className) {
            BalanceWidgetReceiver::class.java.name -> WidgetType.BALANCE
            BudgetWidgetReceiver::class.java.name -> WidgetType.BUDGET
            QuickActionsWidgetReceiver::class.java.name -> WidgetType.QUICK_ACTIONS
            else -> {
                val balIds = awm.getAppWidgetIds(ComponentName(this, BalanceWidgetReceiver::class.java))
                val budIds = awm.getAppWidgetIds(ComponentName(this, BudgetWidgetReceiver::class.java))
                when {
                    widgetId in balIds.toSet() -> WidgetType.BALANCE
                    widgetId in budIds.toSet() -> WidgetType.BUDGET
                    else -> WidgetType.QUICK_ACTIONS
                }
            }
        }
    }

    private fun applyAndFinish(config: WidgetInstanceConfig, widgetType: WidgetType) {
        val appCtx = applicationContext
        val scope = MainScope()
        scope.launch {
            val prefs = WidgetPreferences(appCtx)
            prefs.saveInstanceConfig(appWidgetId, config)

            val classKey = when (widgetType) {
                WidgetType.BALANCE -> WidgetPreferenceKeys.BALANCE_WIDGET_THEME
                WidgetType.BUDGET -> WidgetPreferenceKeys.BUDGET_WIDGET_THEME
                WidgetType.QUICK_ACTIONS -> WidgetPreferenceKeys.QUICK_WIDGET_THEME
            }
            prefs.setWidgetTheme(classKey, config.theme)

            // Direct instant update — pass via updateAppWidgetState
            try {
                val manager = GlanceAppWidgetManager(appCtx)
                val glanceId = manager.getGlanceIdBy(appWidgetId)
                
                val configJson = Gson().toJson(config)
                val snap = try { prefs.getCachedSnapshot() } catch (e: Exception) { null }
                val snapJson = if (snap != null) Gson().toJson(snap) else null

                updateAppWidgetState(appCtx, glanceId) { state ->
                    state[stringPreferencesKey("config")] = configJson
                    if (snapJson != null) {
                        state[stringPreferencesKey("snapshot")] = snapJson
                    }
                }

                when (widgetType) {
                    WidgetType.BALANCE -> BalanceWidget().update(appCtx, glanceId)
                    WidgetType.BUDGET -> BudgetWidget().update(appCtx, glanceId)
                    WidgetType.QUICK_ACTIONS -> QuickActionsWidget().update(appCtx, glanceId)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // Also kick off a background data refresh
            try { WidgetScheduler.scheduleOneTimeUpdate(appCtx) } catch (_: Exception) { }

            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultValue)
            finish()
        }
    }
}

// ═══════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetSettingsScreen(
    widgetType: WidgetType,
    initialConfig: WidgetInstanceConfig,
    onSave: (WidgetInstanceConfig) -> Unit,
    onCancel: () -> Unit
) {
    // Pre-fill with saved values
    var selectedTheme by remember { mutableStateOf(initialConfig.theme) }
    var bgEnabled by remember { mutableStateOf(initialConfig.backgroundEnabled) }
    var transparencyPct by remember { mutableFloatStateOf(((1f - initialConfig.backgroundAlpha) * 100f).coerceIn(0f, 100f)) }
    var cornerRadius by remember { mutableIntStateOf(initialConfig.cornerRadiusDp) }

    val accentColor = Color(0xFFFF9800)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(widgetType.displayName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Customize appearance", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel") }
                },
                actions = {
                    TextButton(onClick = {
                        onSave(WidgetInstanceConfig(
                            theme = selectedTheme,
                            backgroundEnabled = bgEnabled,
                            backgroundAlpha = (1f - transparencyPct / 100f).coerceIn(0f, 1f),
                            cornerRadiusDp = cornerRadius
                        ))
                    }) {
                        Text("Apply", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // ═══════════════════════════════════════════
            // LIVE PREVIEW
            // ═══════════════════════════════════════════
            SettingsSection(title = "Preview") {
                WidgetPreviewCard(
                    widgetType = widgetType,
                    selectedTheme = selectedTheme,
                    bgEnabled = bgEnabled,
                    bgAlpha = (1f - transparencyPct / 100f).coerceIn(0f, 1f),
                    cornerRadius = cornerRadius,
                    accentColor = accentColor
                )
            }

            // ═══════════════════════════════════════════
            // THEME
            // ═══════════════════════════════════════════
            SettingsSection(title = "Theme") {
                val themes = listOf(
                    ThemeOption("system", "System", Icons.Default.PhoneAndroid, MaterialTheme.colorScheme.surface),
                    ThemeOption("light", "Light", Icons.Default.LightMode, Color.White),
                    ThemeOption("dark", "Dark", Icons.Default.DarkMode, Color(0xFF1C1B1F)),
                    ThemeOption("amoled", "AMOLED", Icons.Default.DarkMode, Color.Black),
                    ThemeOption("transparent", "Glass", Icons.Default.Visibility, Color(0x66FFFFFF))
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    themes.forEach { opt ->
                        ThemeChip(opt, selectedTheme == opt.key, accentColor) { selectedTheme = opt.key }
                    }
                }
            }

            // ═══════════════════════════════════════════
            // BACKGROUND
            // ═══════════════════════════════════════════
            SettingsSection(title = "Background") {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Background", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("Show widget background", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = bgEnabled, onCheckedChange = { bgEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = accentColor))
                }
                if (bgEnabled) {
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Transparency", style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("${transparencyPct.toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold, color = accentColor)
                    }
                    Spacer(Modifier.height(4.dp))
                    Slider(
                        value = transparencyPct,
                        onValueChange = { transparencyPct = it },
                        valueRange = 0f..100f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Solid", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Transparent", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // ═══════════════════════════════════════════
            // SHAPE
            // ═══════════════════════════════════════════
            SettingsSection(title = "Corner Radius") {
                val options = listOf(0 to "None", 8 to "Small", 16 to "Medium", 24 to "Large", 32 to "Round")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    options.forEach { (r, l) ->
                        CornerChip(r, l, cornerRadius == r, accentColor) { cornerRadius = r }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════════
//        WIDGET-TYPE-SPECIFIC PREVIEW
// ═══════════════════════════════════════════════════════════════
@Composable
private fun WidgetPreviewCard(
    widgetType: WidgetType, selectedTheme: String, bgEnabled: Boolean,
    bgAlpha: Float, cornerRadius: Int, accentColor: Color
) {
    val previewBg = when (selectedTheme) {
        "light" -> Color.White; "dark" -> Color(0xFF1C1B1F)
        "amoled" -> Color.Black; "transparent" -> Color(0xFF2B2930)
        else -> Color(0xFFF5F5F5)
    }
    val textColor = if (selectedTheme in listOf("dark", "amoled", "transparent")) Color.White else Color(0xFF1C1B1F)
    val mutedColor = if (selectedTheme in listOf("dark", "amoled", "transparent")) Color(0xFF938F99) else Color(0xFF79747E)
    val greenColor = if (selectedTheme in listOf("dark", "amoled", "transparent")) Color(0xFF81C784) else Color(0xFF2E7D32)
    val redColor = if (selectedTheme in listOf("dark", "amoled", "transparent")) Color(0xFFEF9A9A) else Color(0xFFC62828)
    val trackColor = if (selectedTheme in listOf("dark", "amoled", "transparent")) Color(0xFF49454F) else Color(0xFFE0E0E0)

    // Outer wallpaper sim
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(
                if (selectedTheme == "transparent") Color(0xFF4A6FA5).copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                RoundedCornerShape((cornerRadius + 4).dp)
            ).padding(8.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(cornerRadius.dp))
                .background(
                    if (selectedTheme == "transparent") Color(0x44000000).copy(alpha = bgAlpha * 0.5f)
                    else previewBg.copy(alpha = if (bgEnabled) bgAlpha else 0f)
                )
                .border(0.5.dp,
                    if (selectedTheme == "transparent") Color.White.copy(alpha = 0.1f) else Color.Transparent,
                    RoundedCornerShape(cornerRadius.dp))
                .padding(14.dp)
        ) {
            when (widgetType) {
                WidgetType.BALANCE -> BalancePreview(textColor, mutedColor, greenColor, redColor, accentColor)
                WidgetType.BUDGET -> BudgetPreview(textColor, mutedColor, greenColor, redColor, accentColor, trackColor)
                WidgetType.QUICK_ACTIONS -> QuickActionsPreview(textColor, mutedColor, greenColor, redColor, accentColor)
            }
        }
    }
}

@Composable
private fun BalancePreview(text: Color, muted: Color, green: Color, red: Color, accent: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(accent, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text("Wallet", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("just now", color = muted, fontSize = 9.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text("Balance", color = muted, fontSize = 10.sp)
        Spacer(Modifier.height(2.dp))
        Text("₹1,99,866.48", color = text, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(muted.copy(alpha = 0.3f)))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { Text("Today In", color = muted, fontSize = 9.sp); Text("↑₹5,000", color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Column(Modifier.weight(1f)) { Text("Today Out", color = muted, fontSize = 9.sp); Text("↓₹2,400", color = red, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun BudgetPreview(text: Color, muted: Color, green: Color, red: Color, accent: Color, track: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(accent, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text("Budgets", color = text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(Modifier.background(red.copy(alpha = 0.15f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                Text("1 over", color = red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        BudgetPreviewRow("Food", 0.72f, "₹7,200 / ₹10,000", green, text, muted, track)
        Spacer(Modifier.height(8.dp))
        BudgetPreviewRow("Shopping", 1f, "₹11,500 / ₹10,000", red, text, muted, track)
        Spacer(Modifier.height(8.dp))
        BudgetPreviewRow("Transport", 0.35f, "₹1,750 / ₹5,000", green, text, muted, track)
    }
}

@Composable
private fun BudgetPreviewRow(cat: String, pct: Float, amounts: String, bar: Color, text: Color, muted: Color, track: Color) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(bar, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(cat, color = text, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(amounts, color = if (pct >= 1f) bar else muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).background(track, RoundedCornerShape(3.dp))) {
            Box(Modifier.fillMaxWidth(pct.coerceIn(0f, 1f)).height(5.dp).background(bar, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun QuickActionsPreview(text: Color, muted: Color, green: Color, red: Color, accent: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(accent, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text("Quick Add", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Text("Balance", color = muted, fontSize = 10.sp)
        Text("₹1,99,866", color = text, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Row { Text("↑₹5,000", color = green, fontSize = 10.sp); Spacer(Modifier.width(8.dp)); Text("↓₹2,400", color = red, fontSize = 10.sp) }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().background(red, RoundedCornerShape(10.dp)).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text("− Add Expense", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().background(green, RoundedCornerShape(10.dp)).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text("+ Add Income", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ═══════════════════════════════════════════════════════════════
//        UI COMPONENTS
// ═══════════════════════════════════════════════════════════════
data class ThemeOption(val key: String, val label: String, val icon: ImageVector, val color: Color)

@Composable
private fun ThemeChip(opt: ThemeOption, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) accent.copy(alpha = 0.15f) else Color.Transparent, tween(200), label = "c")
    val border by animateColorAsState(if (selected) accent else MaterialTheme.colorScheme.outlineVariant, tween(200), label = "b")
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .background(bg, RoundedCornerShape(12.dp)).border(1.5.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp)) {
        Box(Modifier.size(28.dp).background(opt.color, CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Default.Check, null,
                tint = if (opt.key in listOf("dark", "amoled")) Color.White else Color(0xFF1C1B1F), modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(opt.label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CornerChip(radius: Int, label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) accent.copy(alpha = 0.15f) else Color.Transparent, tween(200), label = "cr")
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 8.dp)) {
        Box(Modifier.size(32.dp).background(if (selected) accent.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(radius.dp))
            .border(1.5.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(radius.dp)))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color(0xFFFF9800), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
