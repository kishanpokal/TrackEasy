package com.kishan.trackeasy.ai.engine

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

data class Transaction(
    val id: String,
    val amount: Double,
    val category: String,
    val currency: String,
    val date: String,
    val note: String,
    val type: String,
    val createdAt: Timestamp?,
    val tsMillis: Long = 0L
)

data class BudgetStatus(
    val category: String,
    val limitAmount: Double,
    val spentAmount: Double,
    val percentUsed: Double,
    val isOver: Boolean
)

data class HealthScore(
    val score: Int,
    val grade: String,
    val savingsScore: Int,
    val budgetScore: Int,
    val consistencyScore: Int,
    val tips: List<String>
)

data class ForecastResult(
    val projectedTotal: Double,
    val confidence: Double,
    val dailyPoints: List<Pair<LocalDate, Double>>
)

data class ComparisonResult(
    val period1Total: Double,
    val period2Total: Double,
    val difference: Double,
    val percentChange: Double,
    val isHigher: Boolean
)

data class TrendResult(
    val points: List<Pair<LocalDate, Double>>,
    val direction: String,
    val percentChange: Double
)

class FinanceDataEngine(private val uid: String) {

    private val db = FirebaseFirestore.getInstance()

    private fun safeParseDateFromDoc(raw: Any?): Long {
        return try {
            when (raw) {
                is Timestamp -> raw.toDate().time
                is Number -> raw.toLong()
                is String -> {
                    raw.trim().let { s ->
                        s.toLongOrNull() ?: try {
                            java.time.Instant.parse(s).toEpochMilli()
                        } catch (_: Exception) {
                            try {
                                java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).parse(s)?.time
                                    ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).parse(s)?.time
                                    ?: java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()).parse(s)?.time
                                    ?: java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).parse(s)?.time
                                    ?: 0L
                            } catch (_: Exception) { 0L }
                        }
                    }
                }
                else -> 0L
            }
        } catch (_: Exception) { 0L }
    }

    fun dateRangeFor(period: String): Pair<LocalDate, LocalDate> {
        val today = LocalDate.now(ZoneId.systemDefault())
        return when (period.trim().lowercase()) {
            "today"                          -> Pair(today, today)
            "yesterday"                      -> Pair(today.minusDays(1), today.minusDays(1))
            "this week", "week"              -> Pair(
                today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            )
            "last week", "previous week",
            "past week"                      -> {
                val lw = today.minusWeeks(1)
                Pair(
                    lw.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                    lw.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
                )
            }
            "this month", "month",
            "current month"                  -> Pair(
                today.withDayOfMonth(1),
                today.with(TemporalAdjusters.lastDayOfMonth())
            )
            "last month", "previous month",
            "past month"                     -> {
                val lm = today.minusMonths(1)
                Pair(lm.withDayOfMonth(1), lm.with(TemporalAdjusters.lastDayOfMonth()))
            }
            "last 30 days", "30 days",
            "past 30 days"                   -> Pair(today.minusDays(30), today)
            "this year", "year",
            "current year"                   -> Pair(
                today.withDayOfYear(1),
                today.with(TemporalAdjusters.lastDayOfYear())
            )
            "last year", "previous year",
            "past year"                      -> {
                val ly = today.minusYears(1)
                Pair(ly.withDayOfYear(1), ly.with(TemporalAdjusters.lastDayOfYear()))
            }
            "all", "all time",
            "ever"                           -> Pair(LocalDate.of(1970, 1, 1), today.plusDays(1))
            else                             -> Pair(
                today.withDayOfMonth(1),
                today.with(TemporalAdjusters.lastDayOfMonth())
            )
        }
    }

    private fun getStartOfDayMillis(date: LocalDate): Long {
        return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun getEndOfDayMillis(date: LocalDate): Long {
        return date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1 // End of current day
    }

    private fun parseExpenseDoc(doc: DocumentSnapshot): Transaction? {
        return try {
            val tsLong = safeParseDateFromDoc(doc.get("createdAt") ?: doc.get("date"))
            val amountRaw = doc.get("amount")
            val amount = when (amountRaw) {
                is Number -> amountRaw.toDouble()
                is String -> amountRaw.replace(",", "").toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            Transaction(
                id = doc.id,
                amount = amount,
                category = doc.getString("category") ?: "Other",
                currency = doc.getString("currency") ?: "₹",
                date = doc.getString("date") ?: "",
                note = doc.getString("note") ?: "",
                type = "expense",
                createdAt = Timestamp(tsLong / 1000, 0),
                tsMillis = tsLong
            )
        } catch (e: Exception) { null }
    }

    private fun parseIncomeDoc(doc: DocumentSnapshot): Transaction? {
        return try {
            val tsLong = safeParseDateFromDoc(doc.get("createdAt") ?: doc.get("date"))
            val amountRaw = doc.get("amount")
            val amount = when (amountRaw) {
                is Number -> amountRaw.toDouble()
                is String -> amountRaw.replace(",", "").toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            Transaction(
                id = doc.id,
                amount = amount,
                category = doc.getString("category") ?: "Salary",
                currency = doc.getString("currency") ?: "₹",
                date = doc.getString("date") ?: "",
                note = doc.getString("note") ?: "",
                type = "income",
                createdAt = Timestamp(tsLong / 1000, 0),
                tsMillis = tsLong
            )
        } catch (e: Exception) { null }
    }

    private suspend fun loadExpensesFallback(from: LocalDate, to: LocalDate): Result<List<Transaction>> {
        return try {
            val startMillis = getStartOfDayMillis(from)
            val endMillis = getEndOfDayMillis(to)

            val snap = db.collection("users").document(uid).collection("expenses").limit(2000).get().await()

            val txns = withContext(Dispatchers.Default) {
                snap.documents.mapNotNull { doc ->
                    val txn = parseExpenseDoc(doc) ?: return@mapNotNull null
                    if (from.year > 1970 && (txn.tsMillis < startMillis || txn.tsMillis > endMillis)) {
                        null
                    } else {
                        txn
                    }
                }
            }
            Result.success(txns)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadExpenses(from: LocalDate, to: LocalDate): Result<List<Transaction>> {
        return try {
            if (from.year <= 1970) return loadExpensesFallback(from, to)

            val startTs = Timestamp(getStartOfDayMillis(from) / 1000, 0)
            val endTs   = Timestamp(getEndOfDayMillis(to)   / 1000, 0)

            val snap = db.collection("users").document(uid).collection("expenses")
                .whereGreaterThanOrEqualTo("createdAt", startTs)
                .whereLessThanOrEqualTo("createdAt", endTs)
                .limit(2000)
                .get().await()

            val txns = withContext(Dispatchers.Default) { snap.documents.mapNotNull { doc -> parseExpenseDoc(doc) } }
            Result.success(txns)
        } catch (e: Exception) {
            // Fallback to full scan if index not yet created
            loadExpensesFallback(from, to)
        }
    }

    private suspend fun loadIncomesFallback(from: LocalDate, to: LocalDate): Result<List<Transaction>> {
        return try {
            val startMillis = getStartOfDayMillis(from)
            val endMillis = getEndOfDayMillis(to)

            val snap = db.collection("users").document(uid).collection("incomes").limit(2000).get().await()

            val txns = withContext(Dispatchers.Default) {
                snap.documents.mapNotNull { doc ->
                    val txn = parseIncomeDoc(doc) ?: return@mapNotNull null
                    if (from.year > 1970 && (txn.tsMillis < startMillis || txn.tsMillis > endMillis)) {
                        null
                    } else {
                        txn
                    }
                }
            }
            Result.success(txns)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadIncomes(from: LocalDate, to: LocalDate): Result<List<Transaction>> {
        return try {
            if (from.year <= 1970) return loadIncomesFallback(from, to)

            val startTs = Timestamp(getStartOfDayMillis(from) / 1000, 0)
            val endTs   = Timestamp(getEndOfDayMillis(to)   / 1000, 0)

            val snap = db.collection("users").document(uid).collection("incomes")
                .whereGreaterThanOrEqualTo("createdAt", startTs)
                .whereLessThanOrEqualTo("createdAt", endTs)
                .limit(2000)
                .get().await()

            val txns = withContext(Dispatchers.Default) { snap.documents.mapNotNull { doc -> parseIncomeDoc(doc) } }
            Result.success(txns)
        } catch (e: Exception) {
            // Fallback to full scan if index not yet created
            loadIncomesFallback(from, to)
        }
    }

    suspend fun loadBudgets(): Result<List<BudgetStatus>> {
        return try {
            val today = LocalDate.now(ZoneId.systemDefault())
            val monthKey = "${today.year}-${String.format(java.util.Locale.getDefault(), "%02d", today.monthValue)}"
            
            val snap = db.collection("users").document(uid).collection("budgets")
                .whereEqualTo("monthKey", monthKey)
                .get().await()
                
            val expensesForMonth = loadExpenses(today.withDayOfMonth(1), today).getOrDefault(emptyList())
            val spentByCategory = expensesForMonth.groupBy { it.category }.mapValues { it.value.sumOf { e -> e.amount } }
            
            val budgets = snap.documents.mapNotNull { doc ->
                if (doc.id.startsWith("overall_")) return@mapNotNull null
                try {
                    val cat = doc.getString("category") ?: return@mapNotNull null
                    val limit = (doc.get("limit") as? Number)?.toDouble() ?: doc.getDouble("limitAmount") ?: 0.0
                    val spent = spentByCategory[cat] ?: 0.0
                    val percent = if (limit > 0) (spent / limit) * 100.0 else 0.0
                    BudgetStatus(cat, limit, spent, percent, spent > limit)
                } catch (e: Exception) { null }
            }
            Result.success(budgets)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun loadGoals(): Result<List<Map<String, Any>>> {
        return try {
            val snap = db.collection("users").document(uid).collection("goals").get().await()
            val goals = snap.documents.map { it.data ?: emptyMap<String, Any>() }
            Result.success(goals)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun loadRecurrings(): Result<List<Map<String, Any>>> {
        return try {
            val snap = db.collection("users").document(uid).collection("recurrings").get().await()
            val items = snap.documents.map { it.data ?: emptyMap<String, Any>() }
            Result.success(items)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getCurrentBalance(): Result<Double> {
        return try {
            val userSnap = db.collection("users").document(uid).get().await()
            val starting = when (val raw = userSnap.get("startingBalance")) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            val totalInc = getTotalIncome("all").getOrDefault(0.0)
            val totalExp = getTotalExpense("all").getOrDefault(0.0)
            Result.success(starting + totalInc - totalExp)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getTotalExpense(period: String): Result<Double> {
        return try {
            val (start, end) = dateRangeFor(period)
            if (start.year <= 1970) {
                val snap = db.collection("users").document(uid).collection("expenses")
                    .aggregate(AggregateField.sum("amount"))
                    .get(AggregateSource.SERVER).await()
                Result.success((snap.get(AggregateField.sum("amount")) as? Number)?.toDouble() ?: 0.0)
            } else {
                val startTs = Timestamp(getStartOfDayMillis(start) / 1000, 0)
                val endTs = Timestamp(getEndOfDayMillis(end) / 1000, 0)
                val snap = db.collection("users").document(uid).collection("expenses")
                    .whereGreaterThanOrEqualTo("createdAt", startTs)
                    .whereLessThanOrEqualTo("createdAt", endTs)
                    .aggregate(AggregateField.sum("amount"))
                    .get(AggregateSource.SERVER).await()
                Result.success((snap.get(AggregateField.sum("amount")) as? Number)?.toDouble() ?: 0.0)
            }
        } catch(e: Exception) {
            // fallback if aggregation fails or indexes missing
            val (start, end) = dateRangeFor(period)
            loadExpenses(start, end).map { list -> list.sumOf { it.amount } }
        }
    }

    suspend fun getTotalIncome(period: String): Result<Double> {
        return try {
            val (start, end) = dateRangeFor(period)
            if (start.year <= 1970) {
                val snap = db.collection("users").document(uid).collection("incomes")
                    .aggregate(AggregateField.sum("amount"))
                    .get(AggregateSource.SERVER).await()
                Result.success((snap.get(AggregateField.sum("amount")) as? Number)?.toDouble() ?: 0.0)
            } else {
                val startTs = Timestamp(getStartOfDayMillis(start) / 1000, 0)
                val endTs = Timestamp(getEndOfDayMillis(end) / 1000, 0)
                val snap = db.collection("users").document(uid).collection("incomes")
                    .whereGreaterThanOrEqualTo("createdAt", startTs)
                    .whereLessThanOrEqualTo("createdAt", endTs)
                    .aggregate(AggregateField.sum("amount"))
                    .get(AggregateSource.SERVER).await()
                Result.success((snap.get(AggregateField.sum("amount")) as? Number)?.toDouble() ?: 0.0)
            }
        } catch(e: Exception) {
            // fallback if aggregation fails or indexes missing
            val (start, end) = dateRangeFor(period)
            loadIncomes(start, end).map { list -> list.sumOf { it.amount } }
        }
    }

    suspend fun getSavings(period: String): Result<Double> {
        val incRes = getTotalIncome(period)
        val expRes = getTotalExpense(period)
        if (incRes.isFailure) return Result.failure(incRes.exceptionOrNull()!!)
        if (expRes.isFailure) return Result.failure(expRes.exceptionOrNull()!!)
        return Result.success(incRes.getOrDefault(0.0) - expRes.getOrDefault(0.0))
    }

    suspend fun getSavingsRate(period: String): Result<Double> {
        val incRes = getTotalIncome(period)
        val expRes = getTotalExpense(period)
        if (incRes.isFailure || expRes.isFailure) return Result.failure(Exception("Failed to load"))
        val inc = incRes.getOrDefault(0.0)
        val exp = expRes.getOrDefault(0.0)
        if (inc <= 0) return Result.success(0.0)
        return Result.success(((inc - exp) / inc) * 100.0)
    }

    suspend fun getCategoryBreakdown(type: String, period: String): Result<Map<String, Double>> {
        val (start, end) = dateRangeFor(period)
        val res = if (type == "expense") loadExpenses(start, end) else loadIncomes(start, end)
        if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
        val map = withContext(Dispatchers.Default) {
            res.getOrDefault(emptyList())
                .groupBy { it.category }
                .mapValues { entry -> entry.value.sumOf { it.amount } }
                .toList()
                .sortedByDescending { it.second }
                .toMap()
        }
        return Result.success(map)
    }

    suspend fun getTopTransactions(type: String, period: String, count: Int): Result<List<Transaction>> {
        val (start, end) = dateRangeFor(period)
        val res = if (type == "expense") loadExpenses(start, end) else loadIncomes(start, end)
        if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
        val sorted = withContext(Dispatchers.Default) {
            res.getOrDefault(emptyList()).sortedByDescending { it.amount }.take(count)
        }
        return Result.success(sorted)
    }

    suspend fun getAverageDailySpend(period: String): Result<Double> {
        val (start, end) = dateRangeFor(period)
        val res = loadExpenses(start, end)
        if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1
        val total = withContext(Dispatchers.Default) { res.getOrDefault(emptyList()).sumOf { it.amount } }
        return Result.success(if (days > 0) total / days else 0.0)
    }

    suspend fun getNoSpendDays(period: String): Result<Int> {
        val (start, end) = dateRangeFor(period)
        val res = loadExpenses(start, end)
        if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
        val txns = res.getOrDefault(emptyList())
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, end).toInt() + 1
        val activeDays = withContext(Dispatchers.Default) {
            txns.mapNotNull { it.createdAt?.seconds?.let { sec -> 
                LocalDate.ofEpochDay(sec / 86400) 
            } }.toSet().size
        }
        return Result.success(maxOf(0, days - activeDays))
    }

    suspend fun getCurrentStreak(): Result<Int> {
        val end = LocalDate.now(ZoneId.systemDefault())
        val start = end.minusDays(365)
        val res = loadExpenses(start, end)
        if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
        
        val activeDays = withContext(Dispatchers.Default) {
            res.getOrDefault(emptyList()).mapNotNull { 
                it.createdAt?.seconds?.let { sec -> LocalDate.ofEpochDay(sec / 86400) } 
            }.toSet()
        }

        var streak = 0
        var curr = end
        while (!activeDays.contains(curr) && streak < 365) {
            streak++
            curr = curr.minusDays(1)
        }
        return Result.success(streak)
    }

    suspend fun getBudgetStatus(): Result<List<BudgetStatus>> {
        return loadBudgets()
    }

    suspend fun getFinancialHealthScore(): Result<HealthScore> {
        val rate = getSavingsRate("month").getOrDefault(0.0)
        val sRatePts = (rate / 30.0 * 40).coerceIn(0.0, 40.0).toInt()
        
        val budgets = loadBudgets().getOrDefault(emptyList())
        val overBudgets = budgets.count { it.isOver }
        val bPts = (30 - (overBudgets * 10)).coerceAtLeast(0)
        
        val streak = getCurrentStreak().getOrDefault(0)
        val cPts = (streak * 5).coerceIn(0, 30)

        val total = sRatePts + bPts + cPts
        val grade = when {
            total >= 85 -> "A"
            total >= 70 -> "B"
            total >= 50 -> "C"
            else -> "D"
        }

        val tips = mutableListOf<String>()
        if (rate < 10) tips.add("Focus on cutting non-essential expenses to boost your savings rate.")
        if (overBudgets > 0) tips.add("You've exceeded $overBudgets budgets. Review and adjust them.")
        if (streak == 0) tips.add("You spent money today. Try for a no-spend day tomorrow!")

        return Result.success(HealthScore(total, grade, sRatePts, bPts, cPts, tips))
    }

    suspend fun forecastNextMonth(): Result<ForecastResult> {
        val today = LocalDate.now(ZoneId.systemDefault())
        val start = today.minusDays(90)
        val res = loadExpenses(start, today)
        if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
        
        val list = res.getOrDefault(emptyList())

        return withContext(Dispatchers.Default) {
            val map = list.groupBy {
                LocalDate.ofEpochDay(it.tsMillis / 86_400_000L)
            }.mapValues { it.value.sumOf { t -> t.amount } }

            val points = mutableListOf<Pair<LocalDate, Double>>()
            var curr = start
            var dayIndex = 0
            var sumX = 0.0
            var sumY = 0.0
            var sumXY = 0.0
            var sumX2 = 0.0
            val n = 91

            while (curr <= today) {
                val y = map[curr] ?: 0.0
                points.add(Pair(curr, y))
                
                sumX += dayIndex
                sumY += y
                sumXY += dayIndex * y
                sumX2 += dayIndex * dayIndex
                
                curr = curr.plusDays(1)
                dayIndex++
            }

            // Linear Regression: y = mx + b
            val denominator = (n * sumX2 - sumX * sumX)
            val m = if (denominator == 0.0) 0.0 else (n * sumXY - sumX * sumY) / denominator
            val b = if (n == 0) 0.0 else (sumY - m * sumX) / n

            // Forecast next 30 days
            var projectedTotal = 0.0
            for (i in 0 until 30) {
                val projY = m * (n + i) + b
                projectedTotal += maxOf(0.0, projY) // avoid negative spending
            }

            val conf = if (points.size >= 7 && m > -100 && m < 100) 0.7 else 0.4
            
            Result.success(ForecastResult(projectedTotal, conf, points))
        }
    }

    suspend fun comparePeriods(p1: String, p2: String): Result<ComparisonResult> {
        val v1 = getTotalExpense(p1).getOrDefault(0.0)
        val v2 = getTotalExpense(p2).getOrDefault(0.0)
        val diff = abs(v1 - v2)
        val pct = if (v2 > 0) (diff / v2) * 100 else 0.0
        return Result.success(ComparisonResult(v1, v2, diff, pct, v1 > v2))
    }

    suspend fun searchTransactions(keyword: String?, minAmount: Double?, maxAmount: Double?, category: String?, period: String): Result<List<Transaction>> {
        val (start, end) = dateRangeFor(period)
        val exp = loadExpenses(start, end).getOrDefault(emptyList())
        val inc = loadIncomes(start, end).getOrDefault(emptyList())
        var all = exp + inc
        
        if (keyword != null) all = all.filter { it.note.contains(keyword, true) || it.category.contains(keyword, true) }
        if (minAmount != null) all = all.filter { it.amount >= minAmount }
        if (maxAmount != null) all = all.filter { it.amount <= maxAmount }
        if (category != null) all = all.filter { it.category.equals(category, true) }
        
        return Result.success(all.sortedByDescending { it.amount })
    }

    suspend fun getSpendingTrend(category: String?, period: String): Result<TrendResult> {
        val (start, end) = dateRangeFor(period)
        val exp = loadExpenses(start, end).getOrDefault(emptyList())
        val filtered = if (category != null) exp.filter { it.category.equals(category, true) } else exp
        
        val byDay = filtered.groupBy {
            LocalDate.ofEpochDay(it.tsMillis / 86_400_000L)
        }.mapValues { it.value.sumOf { t -> t.amount } }
        
        val points = mutableListOf<Pair<LocalDate, Double>>()
        var curr = start
        while (curr <= end) {
            points.add(Pair(curr, byDay[curr] ?: 0.0))
            curr = curr.plusDays(1)
        }

        val firstHalf = points.take(points.size / 2).map { it.second }.average()
        val secondHalf = points.takeLast(points.size / 2).map { it.second }.average()
        val direction = if (secondHalf > firstHalf) "up" else if (secondHalf < firstHalf) "down" else "stable"
        val pct = if (firstHalf > 0) abs(secondHalf - firstHalf) / firstHalf * 100 else 0.0

        return Result.success(TrendResult(points, direction, pct))
    }

    suspend fun addExpenseConfirmed(amount: Double, category: String, note: String, currency: String): Result<Boolean> {
        return try {
            val cal = java.util.Calendar.getInstance()
            val dateStr = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(cal.time)
            val timeStr = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(cal.time)
            
            val doc = hashMapOf(
                "amount" to amount,
                "category" to category,
                "note" to note,
                "currency" to currency,
                "ownerId" to uid,
                "date" to dateStr,
                "time" to timeStr,
                "receiptStoredInCloud" to false,
                "createdAt" to Timestamp.now()
            )
            db.collection("users").document(uid).collection("expenses").add(doc).await()
            Result.success(true)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun addIncomeConfirmed(amount: Double, category: String, note: String, currency: String): Result<Boolean> {
         return try {
            val cal = java.util.Calendar.getInstance()
            val dateStr = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(cal.time)
            val timeStr = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(cal.time)

            val doc = hashMapOf(
                "amount" to amount,
                "category" to category,
                "note" to note,
                "source" to note,
                "currency" to currency,
                "ownerId" to uid,
                "date" to dateStr,
                "time" to timeStr,
                "createdAt" to Timestamp.now()
            )
            db.collection("users").document(uid).collection("incomes").add(doc).await()
            Result.success(true)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun deleteTransactionConfirmed(id: String, type: String): Result<Boolean> {
        val col = if (type == "expense") "expenses" else "incomes"
        return try {
            db.collection("users").document(uid).collection(col).document(id).delete().await()
            Result.success(true)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getMonthlySalaryEstimate(): Result<Double> {
        return try {
            val today = LocalDate.now(ZoneId.systemDefault())
            val start = today.minusMonths(3).withDayOfMonth(1)
            val incomes = loadIncomes(start, today).getOrDefault(emptyList())
            val total = incomes.sumOf { it.amount }
            val months = 3.0
            Result.success(total / months)
        } catch (e: Exception) { Result.failure(e) }
    }
}

