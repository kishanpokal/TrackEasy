package com.kishan.trackeasy.utils

object CurrencyUtils {
    private val indianLocale = java.util.Locale("en", "IN")
    
    fun formatAmount(amount: Double): String {
        val formatter = java.text.NumberFormat.getNumberInstance(indianLocale)
        formatter.minimumFractionDigits = 2
        formatter.maximumFractionDigits = 2
        return formatter.format(amount)
    }

    fun formatAmountNoDecimals(amount: Double): String {
        val formatter = java.text.NumberFormat.getNumberInstance(indianLocale)
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = 0
        return formatter.format(amount)
    }

    fun formatCompactAmount(amount: Double, currency: String = ""): String {
        val absVal = kotlin.math.abs(amount)
        val prefix = if (amount < 0) "-" else ""
        val result = when {
            absVal >= 1_00_00_000 -> String.format(java.util.Locale.getDefault(), "%.2fCr", absVal / 1_00_00_000)
            absVal >= 1_00_000 -> String.format(java.util.Locale.getDefault(), "%.2fL", absVal / 1_00_000)
            else -> formatAmount(absVal)
        }
        return "$prefix$currency$result"
    }
}