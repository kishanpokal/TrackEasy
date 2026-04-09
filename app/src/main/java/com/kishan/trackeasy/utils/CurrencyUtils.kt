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
}