package com.kishan.trackeasy.viewmodel

import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/* ============================================
 * ENUMS & DATA CLASSES
 * ============================================ */

enum class TimeRange(val displayName: String) {
        WEEKLY("Week"),
        MONTHLY("Month"),
        YEARLY("Year")
}

data class AnalyticsTransaction(
        val id: String = "",
        val category: String = "",
        val amount: Double = 0.0,
        val createdAt: Long = 0L,
        val type: String = "" // "expense" or "income"
)

data class CategoryBreakdown(val category: String, val amount: Double, val color: Color)

data class Insight(val text: String, val isPositive: Boolean = false)

data class DailyTransactionSummary(
        val date: LocalDate,
        val totalIncome: Double,
        val totalExpense: Double,
        val netAmount: Double,
        val transactionCount: Int
)

data class AnalyticsUiState(
        val isLoading: Boolean = true,
        val balance: Double = 0.0,
        val totalIncome: Double = 0.0,
        val totalExpense: Double = 0.0,
        val periodIncome: Double = 0.0,
        val periodExpense: Double = 0.0,
        val periodChangePercent: Double = 0.0,
        val transactions: List<AnalyticsTransaction> = emptyList(),
        val categoryBreakdown: List<CategoryBreakdown> = emptyList(),
        val topCategory: CategoryBreakdown = CategoryBreakdown("", 0.0, Color.Gray),
        val savingsRate: Double = 0.0,
        val streakDays: Int = 0,
        val insights: List<Insight> = emptyList(),
        val monthlyTotals: List<Pair<String, Double>> = emptyList(),
        val monthlyIncomes: List<Pair<String, Double>> = emptyList(),
        val trendSeries: List<Pair<String, Double>> = emptyList(),
        val dailySummaries: Map<LocalDate, DailyTransactionSummary> = emptyMap(),
        val overspendPercent: Double = 0.0,
        val healthScore: Double = 0.0,
        val noSpendDays: Int = 0,
        val currentStreak: Int = 0,
        val currentPeriodDates: Pair<Long, Long> = Pair(0L, 0L),
        val timeRange: TimeRange = TimeRange.MONTHLY,
        val avgDailyExpense: Double = 0.0,
        val incomeExpenseRatio: Double = 0.0,
        val projectedMonthEnd: Double = 0.0
)

class AnalyticsViewModel : ViewModel() {
        private val auth = FirebaseAuth.getInstance()
        private val db = FirebaseFirestore.getInstance()

        private val _uiState = MutableStateFlow(AnalyticsUiState())
        val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

        private val _timeRange = MutableStateFlow(TimeRange.MONTHLY)
        val timeRange: StateFlow<TimeRange> = _timeRange.asStateFlow()

        private var allTransactions: List<AnalyticsTransaction> = emptyList()
        private var startingBalance: Double = 0.0
        private var currency: String = "₹"
        private var walletColor: Color = Color(0xFF4CAF50)

        fun onTimeRangeSelected(range: TimeRange) {
                _timeRange.value = range
                // Trigger recalculation with the new range
                recalculate()
        }

        fun loadData(currencyParam: String, walletColorParam: Color) {
                currency = currencyParam
                walletColor = walletColorParam

                val uid = auth.currentUser?.uid ?: return

                viewModelScope.launch {
                        _uiState.value = _uiState.value.copy(isLoading = true)
                        try {
                                // Get starting balance
                                val userSnap = db.collection("users").document(uid).get().await()
                                startingBalance =
                                        when (val raw = userSnap.get("startingBalance")) {
                                                is Number -> raw.toDouble()
                                                is String -> raw.toDoubleOrNull() ?: 0.0
                                                else -> 0.0
                                        }

                                // Fetch expenses
                                val expensesSnap =
                                        db.collection("users")
                                                .document(uid)
                                                .collection("expenses")
                                                .whereEqualTo("ownerId", uid)
                                                .get()
                                                .await()

                                // Fetch incomes
                                val incomesSnap =
                                        db.collection("users")
                                                .document(uid)
                                                .collection("incomes")
                                                .whereEqualTo("ownerId", uid)
                                                .get()
                                                .await()

                                // Parse expenses
                                val expenses =
                                        expensesSnap.documents.mapNotNull { doc ->
                                                try {
                                                        val amt =
                                                                when (val raw = doc.get("amount")) {
                                                                        is Number -> raw.toDouble()
                                                                        is String ->
                                                                                raw.toDoubleOrNull()
                                                                                        ?: 0.0
                                                                        else -> 0.0
                                                                }
                                                        val createdAt =
                                                                safeParseDateFromDoc(
                                                                        doc.get("date")
                                                                )
                                                        AnalyticsTransaction(
                                                                id = doc.id,
                                                                category = doc.getString("category")
                                                                                ?: "Other",
                                                                amount = amt,
                                                                createdAt = createdAt,
                                                                type = "expense"
                                                        )
                                                } catch (e: Exception) {
                                                        null
                                                }
                                        }

                                // Parse incomes
                                val incomes =
                                        incomesSnap.documents.mapNotNull { doc ->
                                                try {
                                                        val amt =
                                                                when (val raw = doc.get("amount")) {
                                                                        is Number -> raw.toDouble()
                                                                        is String ->
                                                                                raw.toDoubleOrNull()
                                                                                        ?: 0.0
                                                                        else -> 0.0
                                                                }
                                                        val createdAt =
                                                                safeParseDateFromDoc(
                                                                        doc.get("date")
                                                                )
                                                        AnalyticsTransaction(
                                                                id = doc.id,
                                                                category = doc.getString("category")
                                                                                ?: "Salary",
                                                                amount = amt,
                                                                createdAt = createdAt,
                                                                type = "income"
                                                        )
                                                } catch (e: Exception) {
                                                        null
                                                }
                                        }

                                allTransactions =
                                        (expenses + incomes)
                                                .filter { it.amount > 0 && it.createdAt > 0L }
                                                .sortedBy { it.createdAt }

                                recalculate()
                        } catch (e: Exception) {
                                Log.e("AnalyticsViewModel", "Failed to load analytics", e)
                                _uiState.value = _uiState.value.copy(isLoading = false)
                        }
                }
        }

        fun setTimeRange(newRange: TimeRange) {
                if (_timeRange.value != newRange) {
                        _timeRange.value = newRange
                        recalculate()
                }
        }

        private fun recalculate() {
                _uiState.value =
                        calculateAnalytics(
                                allTransactions,
                                currency,
                                startingBalance,
                                _timeRange.value
                        )
        }

        /* ============================================
         * HELPER LOGIC (Moved from Activity)
         * ============================================ */

        private fun safeParseDateFromDoc(raw: Any?): Long {
                return try {
                        when (raw) {
                                is Timestamp -> raw.toDate().time
                                is Number -> raw.toLong()
                                is String -> {
                                        raw.trim().let { s ->
                                                s.toLongOrNull()
                                                        ?: try {
                                                                SimpleDateFormat(
                                                                                "dd MMM yyyy",
                                                                                Locale.getDefault()
                                                                        )
                                                                        .parse(s)
                                                                        ?.time
                                                                        ?: 0L
                                                        } catch (_: Exception) {
                                                                0L
                                                        }
                                        }
                                }
                                else -> 0L
                        }
                } catch (e: Exception) {
                        0L
                }
        }

        private fun getCategoryColor(index: Int): Color {
                val colors =
                        listOf(
                                Color(0xFF6366F1), // Indigo
                                Color(0xFF8B5CF6), // Purple
                                Color(0xFFEC4899), // Pink
                                Color(0xFFF59E0B), // Amber
                                Color(0xFF10B981), // Emerald
                                Color(0xFF3B82F6), // Blue
                                Color(0xFFEF4444), // Red
                                Color(0xFF14B8A6), // Teal
                                Color(0xFFF97316), // Orange
                                Color(0xFF06B6D4) // Cyan
                        )
                return colors[index % colors.size]
        }

        private fun getMonthKey(timestamp: Long): String {
                val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
                return String.format(
                        Locale.getDefault(),
                        "%04d-%02d",
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH) + 1
                )
        }

        private fun parsePeriodKey(key: String): Int {
                return when {
                        key.startsWith("W") -> key.filter { it.isDigit() }.toIntOrNull() ?: 0
                        key.contains("-") -> key.replace("-", "").toIntOrNull() ?: 0
                        else -> key.toIntOrNull() ?: 0
                }
        }

        private fun calculateAnalytics(
                transactions: List<AnalyticsTransaction>,
                currency: String,
                startingBalance: Double,
                timeRange: TimeRange
        ): AnalyticsUiState {
                if (transactions.isEmpty()) {
                        return AnalyticsUiState(isLoading = false, balance = startingBalance)
                }

                val incomes = transactions.filter { it.type == "income" }
                val expenses = transactions.filter { it.type == "expense" }
                val totalIncome = incomes.sumOf { it.amount }
                val totalExpense = expenses.sumOf { it.amount }
                val balance = startingBalance + totalIncome - totalExpense

                // Dynamic grouping
                val sdfYear = SimpleDateFormat("yyyy", Locale.getDefault())
                val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                val periodKey: (Long) -> String =
                        when (timeRange) {
                                TimeRange.MONTHLY -> { ts -> getMonthKey(ts) }
                                TimeRange.YEARLY -> { ts ->
                                                val cal =
                                                        Calendar.getInstance().apply {
                                                                timeInMillis = ts
                                                        }
                                                sdfYear.format(cal.time)
                                        }
                                TimeRange.WEEKLY -> { ts ->
                                                val cal =
                                                        Calendar.getInstance().apply {
                                                                timeInMillis = ts
                                                        }
                                                if (cal.get(Calendar.YEAR) == currentYear) {
                                                        val week = cal.get(Calendar.WEEK_OF_YEAR)
                                                        val shortYear = cal.get(Calendar.YEAR) % 100
                                                        "W${week}-'$shortYear"
                                                } else ""
                                        }
                        }

                val monthlyData =
                        transactions.groupBy { periodKey(it.createdAt) }.filter {
                                it.key.isNotEmpty()
                        }
                val trendSeries =
                        monthlyData
                                .entries
                                .sortedBy { parsePeriodKey(it.key) }
                                .map { (period, txns) ->
                                        period to
                                                txns.filter { it.type == "expense" }.sumOf {
                                                        it.amount
                                                }
                                }
                                .takeLast(6)

                val monthData = transactions.groupBy { getMonthKey(it.createdAt) }
                val monthlyTotals =
                        monthData
                                .entries
                                .sortedBy { parsePeriodKey(it.key) }
                                .map { (period, txns) ->
                                        period to
                                                txns.filter { it.type == "expense" }.sumOf {
                                                        it.amount
                                                }
                                }
                                .takeLast(6)
                val monthlyIncomes =
                        monthData
                                .entries
                                .sortedBy { parsePeriodKey(it.key) }
                                .map { (period, txns) ->
                                        period to
                                                txns.filter { it.type == "income" }.sumOf {
                                                        it.amount
                                                }
                                }
                                .takeLast(6)

                val currentPeriodKey = periodKey(System.currentTimeMillis())
                val currentPeriodTransactions =
                        transactions.filter { periodKey(it.createdAt) == currentPeriodKey }
                val periodIncome =
                        currentPeriodTransactions.filter { it.type == "income" }.sumOf { it.amount }
                val periodExpense =
                        currentPeriodTransactions.filter { it.type == "expense" }.sumOf {
                                it.amount
                        }
                val prevPeriodKey = run {
                        val cal = Calendar.getInstance()
                        when (timeRange) {
                                TimeRange.MONTHLY -> cal.add(Calendar.MONTH, -1)
                                TimeRange.YEARLY -> cal.add(Calendar.YEAR, -1)
                                TimeRange.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, -1)
                        }
                        periodKey(cal.timeInMillis)
                }
                val prevPeriodExpense =
                        transactions
                                .filter {
                                        it.type == "expense" &&
                                                periodKey(it.createdAt) == prevPeriodKey
                                }
                                .sumOf { it.amount }
                val periodChangePercent =
                        if (prevPeriodExpense > 0) {
                                ((periodExpense - prevPeriodExpense) / prevPeriodExpense) * 100
                        } else if (periodExpense > 0) {
                                100.0
                        } else {
                                0.0
                        }

                val categoryMap = expenses.groupBy { it.category }
                val categoryBreakdown =
                        categoryMap.entries
                                .mapIndexed { index, entry ->
                                        CategoryBreakdown(
                                                category = entry.key,
                                                amount = entry.value.sumOf { it.amount },
                                                color = getCategoryColor(index)
                                        )
                                }
                                .sortedByDescending { it.amount }
                val topCategory =
                        categoryBreakdown.firstOrNull()
                                ?: CategoryBreakdown("No expenses", 0.0, Color.Gray)

                val savingsRate =
                        if (periodIncome > 0) {
                                ((periodIncome - periodExpense) / periodIncome) * 100
                        } else 0.0

                val avgExpense = monthlyTotals.map { it.second }.average()
                val overspendPercent =
                        if (avgExpense > 0 && !avgExpense.isNaN())
                                ((periodExpense - avgExpense) / avgExpense) * 100
                        else 0.0

                val healthScore =
                        ((savingsRate * 0.5) +
                                        ((100 - periodExpense / (periodIncome + 1) * 100) * 0.3) +
                                        ((100 - Math.abs(periodChangePercent)) * 0.2))
                                .coerceIn(0.0, 100.0)
                val dailySummaries = calculateDailySummaries(transactions)
                val currentStreak = calculateCurrentStreak(dailySummaries)

                val currentPeriodDates = run {
                        val calStart =
                                Calendar.getInstance().apply {
                                        timeInMillis = System.currentTimeMillis()
                                }
                        when (timeRange) {
                                TimeRange.MONTHLY -> {
                                        calStart.set(Calendar.DAY_OF_MONTH, 1)
                                        val start = calStart.timeInMillis
                                        calStart.add(Calendar.MONTH, 1)
                                        calStart.add(Calendar.DAY_OF_MONTH, -1)
                                        val end = calStart.timeInMillis
                                        Pair(start, end)
                                }
                                TimeRange.YEARLY -> {
                                        calStart.set(Calendar.DAY_OF_YEAR, 1)
                                        val start = calStart.timeInMillis
                                        calStart.add(Calendar.YEAR, 1)
                                        calStart.add(Calendar.DAY_OF_YEAR, -1)
                                        val end = calStart.timeInMillis
                                        Pair(start, end)
                                }
                                TimeRange.WEEKLY -> {
                                        calStart.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                                        val start = calStart.timeInMillis
                                        calStart.add(Calendar.DAY_OF_YEAR, 6)
                                        val end = calStart.timeInMillis
                                        Pair(start, end)
                                }
                        }
                }
                val noSpendDays =
                        dailySummaries
                                .filterKeys { date ->
                                        val timestamp =
                                                date.atStartOfDay(ZoneId.systemDefault())
                                                        .toInstant()
                                                        .toEpochMilli()
                                        timestamp in
                                                currentPeriodDates.first..currentPeriodDates.second
                                }
                                .count { it.value.totalExpense == 0.0 }

                val insights =
                        generateInsights(
                                periodIncome,
                                periodExpense,
                                savingsRate,
                                periodChangePercent,
                                topCategory,
                                overspendPercent,
                                topCategory.amount,
                                transactions
                                        .filter {
                                                periodKey(it.createdAt) == prevPeriodKey &&
                                                        it.category == topCategory.category &&
                                                        it.type == "expense"
                                        }
                                        .sumOf { it.amount },
                                noSpendDays,
                                currentStreak,
                                timeRange
                        )

                // Calculate new enhanced fields
                val today = LocalDate.now(ZoneId.systemDefault())
                val dayOfMonth = today.dayOfMonth.coerceAtLeast(1)
                val avgDailyExpense = if (dayOfMonth > 0) periodExpense / dayOfMonth else 0.0
                val incomeExpenseRatio = if (periodIncome > 0) periodExpense / periodIncome else 0.0
                val daysInMonth = java.time.YearMonth.from(today).lengthOfMonth()
                val projectedMonthEnd = if (dayOfMonth > 0) avgDailyExpense * daysInMonth else 0.0

                return AnalyticsUiState(
                        isLoading = false,
                        balance = balance,
                        totalIncome = totalIncome,
                        totalExpense = totalExpense,
                        periodIncome = periodIncome,
                        periodExpense = periodExpense,
                        periodChangePercent = periodChangePercent,
                        transactions = transactions,
                        categoryBreakdown = categoryBreakdown,
                        topCategory = topCategory,
                        savingsRate = savingsRate.coerceIn(-100.0, 100.0),
                        insights = insights,
                        monthlyTotals = monthlyTotals,
                        monthlyIncomes = monthlyIncomes,
                        trendSeries = trendSeries,
                        dailySummaries = dailySummaries,
                        overspendPercent = overspendPercent,
                        healthScore = healthScore,
                        noSpendDays = noSpendDays,
                        currentStreak = currentStreak,
                        currentPeriodDates = currentPeriodDates,
                        timeRange = timeRange,
                        avgDailyExpense = avgDailyExpense,
                        incomeExpenseRatio = incomeExpenseRatio,
                        projectedMonthEnd = projectedMonthEnd
                )
        }

        private fun generateInsights(
                income: Double,
                expense: Double,
                savingsRate: Double,
                momChange: Double,
                topCategory: CategoryBreakdown,
                overspendPercent: Double,
                currentTopAmount: Double,
                prevTopAmount: Double,
                noSpendDays: Int,
                currentStreak: Int,
                timeRange: TimeRange
        ): List<Insight> {
                val insights = mutableListOf<Insight>()
                when {
                        savingsRate >= 30 ->
                                insights.add(
                                        Insight(
                                                "Excellent! You're saving ${savingsRate.toInt()}% of your income.",
                                                true
                                        )
                                )
                        savingsRate >= 20 ->
                                insights.add(
                                        Insight(
                                                "Good job! ${savingsRate.toInt()}% savings rate is healthy.",
                                                true
                                        )
                                )
                        savingsRate >= 10 ->
                                insights.add(
                                        Insight(
                                                "You're saving ${savingsRate.toInt()}%. Try to increase to 20%+.",
                                                false
                                        )
                                )
                        savingsRate > 0 ->
                                insights.add(
                                        Insight(
                                                "Saving only ${savingsRate.toInt()}%. Consider budgeting better.",
                                                false
                                        )
                                )
                        else ->
                                insights.add(
                                        Insight(
                                                "Warning: You're spending more than you earn!",
                                                false
                                        )
                                )
                }

                val safeMomChange = momChange.coerceIn(-300.0, 300.0)
                when {
                        safeMomChange < -10 ->
                                insights.add(
                                        Insight(
                                                "Great! Spending down ${Math.abs(safeMomChange).toInt()}% vs last month.",
                                                true
                                        )
                                )
                        safeMomChange > 10 ->
                                insights.add(
                                        Insight(
                                                "Alert: Spending up ${safeMomChange.toInt()}% vs last month.",
                                                false
                                        )
                                )
                }

                if (topCategory.amount > 0) {
                        val percentage =
                                if (expense > 0) (topCategory.amount / expense * 100).toInt() else 0
                        if (percentage > 40)
                                insights.add(
                                        Insight(
                                                "${topCategory.category} takes $percentage% of your budget. Review it!",
                                                false
                                        )
                                )
                }

                if (overspendPercent > 15) {
                        insights.add(
                                Insight(
                                        "⚠️ You spent ${overspendPercent.toInt()}% more than your average this period",
                                        false
                                )
                        )
                }

                val categoryChange =
                        if (prevTopAmount > 0)
                                ((currentTopAmount - prevTopAmount) / prevTopAmount) * 100
                        else 0.0
                if (categoryChange > 10) {
                        insights.add(
                                Insight(
                                        "${topCategory.category} spending increased by ${categoryChange.toInt()}% this period",
                                        false
                                )
                        )
                } else if (categoryChange < -10) {
                        insights.add(
                                Insight(
                                        "${topCategory.category} spending decreased by ${Math.abs(categoryChange).toInt()}% this period",
                                        true
                                )
                        )
                }

                if (noSpendDays > 5) {
                        insights.add(
                                Insight("You had $noSpendDays no-spend days this period 🎉", true)
                        )
                }
                if (currentStreak >= 3) {
                        insights.add(
                                Insight("🔥 You are on a $currentStreak-day no-spend streak!", true)
                        )
                }

                if (timeRange == TimeRange.MONTHLY) {
                        val today = LocalDate.now(ZoneId.systemDefault())
                        val daysInMonth = java.time.YearMonth.from(today).lengthOfMonth()
                        val currentDay = today.dayOfMonth
                        if (currentDay in 1 until daysInMonth) {
                                val avgDailySpend = expense / currentDay
                                val projectedSpend =
                                        expense + avgDailySpend * (daysInMonth - currentDay)
                                if (income > 0 && projectedSpend > income) {
                                        insights.add(
                                                Insight(
                                                        "🚨 Projected spend (₹${projectedSpend.toInt()}) exceeds income! Slow down.",
                                                        false
                                                )
                                        )
                                } else if (expense > 0) {
                                        insights.add(
                                                Insight(
                                                        "💡 Projected spend for this month: ₹${projectedSpend.toInt()}",
                                                        true
                                                )
                                        )
                                }
                        }
                }

                return insights
        }

        private fun calculateDailySummaries(
                transactions: List<AnalyticsTransaction>
        ): Map<LocalDate, DailyTransactionSummary> {
                return transactions
                        .groupBy { txn ->
                                Instant.ofEpochMilli(txn.createdAt)
                                        .atZone(ZoneId.systemDefault())
                                        .toLocalDate()
                        }
                        .mapValues { (date, txns) ->
                                val income = txns.filter { it.type == "income" }.sumOf { it.amount }
                                val expense =
                                        txns.filter { it.type == "expense" }.sumOf { it.amount }
                                DailyTransactionSummary(
                                        date = date,
                                        totalIncome = income,
                                        totalExpense = expense,
                                        netAmount = income - expense,
                                        transactionCount = txns.size
                                )
                        }
        }

        private fun calculateCurrentStreak(
                dailySummaries: Map<LocalDate, DailyTransactionSummary>
        ): Int {
                var streak = 0
                val today = LocalDate.now(ZoneId.systemDefault())

                var d = today
                while (true) {
                        val summary = dailySummaries[d]
                        if (summary == null || summary.totalExpense == 0.0) {
                                streak++
                        } else {
                                break
                        }
                        d = d.minusDays(1)
                        if (streak > 365) break // Safety
                }
                return if ((dailySummaries[today]?.totalExpense ?: 0.0) > 0.0) 0 else streak
        }
}
