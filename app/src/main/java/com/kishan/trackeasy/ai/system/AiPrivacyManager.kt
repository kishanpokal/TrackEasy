package com.kishan.trackeasy.ai.system

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.round

/**
 * Enforces ALL privacy rules before any data reaches the LLM.
 *
 * Guarantees:
 *   â€¢ ownerId, uid, note, receipt URLs are NEVER included
 *   â€¢ Exact amounts â†’ rounded to nearest 50
 *   â€¢ Exact dates â†’ relative labels ("today", "3 days ago", "2 weeks ago")
 *   â€¢ Max 20 transactions passed to LLM context
 *   â€¢ isSafePrompt() rejects UIDs, emails, phone-like numbers
 */
object AiPrivacyManager {

    // â”€â”€ Anonymize a list of transactions â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun anonymizeTransactions(transactions: List<Transaction>): List<Map<String, Any>> {
        val today = LocalDate.now()
        return transactions.take(20).map { t ->
            val epochDay = t.tsMillis / 86_400_000L
            val txDate = try {
                LocalDate.ofEpochDay(epochDay)
            } catch (_: Exception) {
                today
            }
            val daysDiff = ChronoUnit.DAYS.between(txDate, today)
            val relativeDate = when {
                daysDiff == 0L  -> "today"
                daysDiff == 1L  -> "yesterday"
                daysDiff <= 7L  -> "$daysDiff days ago"
                daysDiff <= 30L -> "${daysDiff / 7} weeks ago"
                else            -> "${daysDiff / 30} months ago"
            }
            mapOf(
                "type"     to t.type,
                "category" to t.category,
                "amount"   to roundToNearest50(t.amount),
                "date"     to relativeDate
                // NOTE: ownerId, note, currency, id are intentionally EXCLUDED
            )
        }
    }

    // â”€â”€ Build safe summary string for LLM prompt â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun buildAnonymizedSummary(
        totalExpense: Double,
        totalIncome: Double,
        topCategories: Map<String, Double>,
        period: String,
        currency: String
    ): String {
        val expenseRounded = roundToNearest50(totalExpense)
        val incomeRounded  = roundToNearest50(totalIncome)
        val topCats = topCategories.entries.take(3).joinToString(", ") {
            "${it.key}: ~${currency}${roundToNearest50(it.value).toInt()}"
        }
        return "Period: $period. Currency: $currency. Total spend: ~${currency}${expenseRounded.toInt()}. " +
            "Total income: ~${currency}${incomeRounded.toInt()}. Top categories: $topCats."
    }

    // â”€â”€ Rich anonymized summary for LLM-first mode â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun buildRichAnonymizedSummary(
        totalExpense: Double,
        totalIncome: Double,
        topCategories: Map<String, Double>,
        period: String,
        budgetStatus: List<BudgetStatus> = emptyList(),
        savingsRate: Double = 0.0,
        transactionCount: Int = 0,
        currency: String = "₹"
    ): String {
        val expenseRounded = roundToNearest50(totalExpense)
        val incomeRounded = roundToNearest50(totalIncome)
        val savingsRounded = (Math.round(savingsRate / 5.0) * 5).toInt()
        val topCats = topCategories.entries.take(3).joinToString(", ") {
            val pct = if (totalExpense > 0) ((it.value / totalExpense) * 100).toInt() else 0
            "${it.key} (~$pct%)"
        }
        val overBudgetCount = budgetStatus.count { it.isOver }
        return buildString {
            append("Period: $period. ")
            append("Spending: ~${currency}${expenseRounded.toInt()}. Income: ~${currency}${incomeRounded.toInt()}. ")
            append("Always respond using the currency symbol: $currency. ")
            append("Savings rate: ~$savingsRounded%. ")
            append("Top categories: $topCats. ")
            append("Transactions: ~$transactionCount. ")
            if (overBudgetCount > 0) append("Over budget in $overBudgetCount categories. ")
        }
    }

    // â”€â”€ On-Device Exact Summary (for local Gemma) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun buildOnDeviceSummary(
        totalExpense: Double,
        totalIncome: Double,
        allCategories: Map<String, Double>,
        period: String,
        budgetStatus: List<BudgetStatus> = emptyList(),
        savingsRate: Double = 0.0,
        transactionCount: Int = 0,
        currency: String = "₹"
    ): String {
        // No rounding, exact values for standard on-device inference
        val cats = allCategories.entries.joinToString(", ") {
            "${it.key}: ${currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(it.value)}"
        }
        val overBudgetCount = budgetStatus.count { it.isOver }
        return buildString {
            append("Period: $period. ")
            append("Total Spending: ${currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(totalExpense)}. ")
            append("Total Income: ${currency}${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(totalIncome)}. ")
            append("Savings rate: ${String.format(java.util.Locale.US, "%.1f", savingsRate)}%. ")
            append("Category Breakdown: $cats. ")
            append("Transactions Logged: $transactionCount. ")
            if (overBudgetCount > 0) append("User is over budget in $overBudgetCount categories. ")
        }
    }

    // â”€â”€ Validate prompt for sensitive patterns â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun isSafePrompt(prompt: String): Boolean {
        val sensitivePatterns = listOf(
            Regex("uid[:\\s]+[a-zA-Z0-9]{10,}"),       // Firebase UIDs
            Regex("\\b\\d{10}\\b"),                     // explicit 10-digit phone number limit
            Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"), // email addresses
        )
        return sensitivePatterns.none { it.containsMatchIn(prompt) }
    }

    // â”€â”€ Round to nearest 50 â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    internal fun roundToNearest50(amount: Double): Double {
        return round(amount / 50.0) * 50.0
    }
}
