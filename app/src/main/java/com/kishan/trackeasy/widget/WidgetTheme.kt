package com.kishan.trackeasy.widget

import androidx.compose.ui.graphics.Color
import com.kishan.trackeasy.utils.CurrencyUtils

data class WidgetColors(
    val background: Color,
    val backgroundSecondary: Color,
    val backgroundTranslucent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val incomeGreen: Color,
    val expenseRed: Color,
    val progressTrack: Color,
    val border: Color,
    val isTransparent: Boolean
)

object WidgetTheme {

    // ── LIGHT ──
    val Light = WidgetColors(
        background          = Color(0xFFFFFFFF),
        backgroundSecondary = Color(0xFFF5F5F5),
        backgroundTranslucent = Color(0xCCFFFFFF),
        textPrimary         = Color(0xFF1C1B1F),
        textSecondary       = Color(0xFF49454F),
        textMuted           = Color(0xFF79747E),
        accent              = Color(0xFFFF9800),
        incomeGreen         = Color(0xFF2E7D32),
        expenseRed          = Color(0xFFC62828),
        progressTrack       = Color(0xFFE0E0E0),
        border              = Color(0xFFE0E0E0),
        isTransparent       = false
    )

    // ── DARK ──
    val Dark = WidgetColors(
        background          = Color(0xFF1C1B1F),
        backgroundSecondary = Color(0xFF2B2930),
        backgroundTranslucent = Color(0xCC1C1B1F),
        textPrimary         = Color(0xFFE6E1E5),
        textSecondary       = Color(0xFFCAC4D0),
        textMuted           = Color(0xFF938F99),
        accent              = Color(0xFFFF9800),
        incomeGreen         = Color(0xFF81C784),
        expenseRed          = Color(0xFFEF9A9A),
        progressTrack       = Color(0xFF49454F),
        border              = Color(0xFF49454F),
        isTransparent       = false
    )

    // ── AMOLED ──
    val Amoled = WidgetColors(
        background          = Color(0xFF000000),
        backgroundSecondary = Color(0xFF0D0D0D),
        backgroundTranslucent = Color(0xCC000000),
        textPrimary         = Color(0xFFFFFFFF),
        textSecondary       = Color(0xFFCAC4D0),
        textMuted           = Color(0xFF938F99),
        accent              = Color(0xFFFF9800),
        incomeGreen         = Color(0xFF81C784),
        expenseRed          = Color(0xFFEF9A9A),
        progressTrack       = Color(0xFF1A1A1A),
        border              = Color(0xFF1A1A1A),
        isTransparent       = false
    )

    // ── TRANSPARENT ──
    val Transparent = WidgetColors(
        background          = Color.Transparent,
        backgroundSecondary = Color(0x33000000),
        backgroundTranslucent = Color(0x66000000),
        textPrimary         = Color(0xFFFFFFFF),
        textSecondary       = Color(0xCCFFFFFF),
        textMuted           = Color(0x99FFFFFF),
        accent              = Color(0xFFFF9800),
        incomeGreen         = Color(0xFF81C784),
        expenseRed          = Color(0xFFEF9A9A),
        progressTrack       = Color(0x33FFFFFF),
        border              = Color(0x33FFFFFF),
        isTransparent       = true
    )

    fun resolve(themeName: String, isSystemDark: Boolean): WidgetColors = when (themeName) {
        "light"       -> Light
        "dark"        -> Dark
        "amoled"      -> Amoled
        "transparent" -> Transparent
        "system"      -> if (isSystemDark) Dark else Light
        else          -> if (isSystemDark) Dark else Light
    }

    fun withAccent(colors: WidgetColors, walletColorHex: String): WidgetColors {
        return try {
            val color = android.graphics.Color.parseColor(walletColorHex)
            colors.copy(accent = Color(color))
        } catch (_: Exception) {
            colors.copy(accent = Color(0xFFFF9800))
        }
    }

    /** Apply custom background alpha for per-instance configuration */
    fun withBackgroundAlpha(colors: WidgetColors, alpha: Float): WidgetColors {
        return colors.copy(
            background = colors.background.copy(alpha = alpha),
            backgroundSecondary = colors.backgroundSecondary.copy(alpha = (alpha * 0.8f).coerceIn(0f, 1f))
        )
    }

    // ── Full-precision formatting using Indian locale (matches app) ──
    fun formatAmount(amount: Double, currencySymbol: String): String {
        return "$currencySymbol${CurrencyUtils.formatAmount(amount)}"
    }

    /** Compact format for tight spaces in small widget cells */
    fun formatCompact(amount: Double, currencySymbol: String): String {
        val abs = kotlin.math.abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            abs >= 1_00_00_000 -> "$sign$currencySymbol${String.format("%.1f", abs / 1_00_00_000)}Cr"
            abs >= 1_00_000    -> "$sign$currencySymbol${String.format("%.1f", abs / 1_00_000)}L"
            abs >= 1_000       -> "$sign$currencySymbol${String.format("%.1f", abs / 1_000)}K"
            else               -> "$sign$currencySymbol${String.format("%.0f", abs)}"
        }
    }

    fun formatTime(millis: Long): String {
        if (millis == 0L) return "—"
        val diff = System.currentTimeMillis() - millis
        return when {
            diff < 60_000       -> "just now"
            diff < 3_600_000    -> "${diff / 60_000}m ago"
            diff < 86_400_000   -> "${diff / 3_600_000}h ago"
            else                -> "1d+ ago"
        }
    }
}
