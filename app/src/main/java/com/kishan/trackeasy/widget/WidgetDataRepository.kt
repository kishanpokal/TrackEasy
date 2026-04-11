package com.kishan.trackeasy.widget

import android.content.Context
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class WidgetDataRepository(private val context: Context) {

    data class WidgetSnapshot(
        val balance: Double,
        val currency: String,           // raw code: "INR", "USD", etc.
        val currencySymbol: String,     // display symbol: "₹", "$", etc.
        val walletName: String,
        val todayExpense: Double,
        val todayIncome: Double,
        val monthExpense: Double,
        val monthIncome: Double,
        val topBudgets: List<BudgetItem>,
        val topGoal: GoalItem?,
        val lastUpdated: Long,
        val isLoggedIn: Boolean,
        val walletColorHex: String
    )

    data class BudgetItem(
        val category: String,
        val limitAmount: Double,
        val spentAmount: Double,
        val percentUsed: Double,
        val isOver: Boolean
    )

    data class GoalItem(
        val title: String,
        val targetAmount: Double,
        val currentAmount: Double,
        val progress: Double
    )

    suspend fun fetchSnapshot(): Result<WidgetSnapshot> {
        return try {
            val uid = com.google.firebase.auth.FirebaseAuth.getInstance()
                .currentUser?.uid
                ?: return Result.success(
                    WidgetSnapshot(
                        0.0, "INR", "₹", "Wallet",
                        0.0, 0.0, 0.0, 0.0,
                        emptyList(), null,
                        System.currentTimeMillis(), false, "#FF9800"
                    )
                )

            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()

            // Load user settings
            val userDoc = db.collection("users").document(uid).get().await()
            val currencyRaw = userDoc.getString("currency") ?: "INR"
            val currencySymbol = if (currencyRaw == "INR") "₹" else currencyRaw
            val walletColor = userDoc.getString("walletColor") ?: "#FF9800"
            val walletName = userDoc.getString("walletName") ?: "Wallet"
            val startingBalance = when (val raw = userDoc.get("startingBalance")) {
                is Number -> raw.toDouble()
                is String -> raw.replace(",", "").toDoubleOrNull() ?: 0.0
                else -> 0.0
            }

            // Date ranges
            val today = java.time.LocalDate.now(java.time.ZoneId.systemDefault())
            val todayStart = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val monthStart = today.withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val now = System.currentTimeMillis()

            // Current month key for budget filtering (matching BudgetActivity format)
            val cal = Calendar.getInstance()
            val monthKey = String.format(
                Locale.getDefault(), "%04d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1
            )

            // Load ALL expenses (needed for both balance + budget spent calculation)
            val expSnap = db.collection("users").document(uid).collection("expenses").get().await()
            var todayExp = 0.0
            var monthExp = 0.0
            var totalExp = 0.0
            val spentByCategory = mutableMapOf<String, Double>()

            expSnap.documents.forEach { doc ->
                val amount = safeAmount(doc.get("amount"))
                val category = doc.getString("category") ?: "Other"
                val ts = resolveTimestamp(doc)
                totalExp += amount

                if (ts in monthStart..now) {
                    monthExp += amount
                    // Track per-category spending for current month (used by budgets)
                    spentByCategory[category] = (spentByCategory[category] ?: 0.0) + amount
                }
                if (ts in todayStart..now) todayExp += amount
            }

            // Load incomes
            val incSnap = db.collection("users").document(uid).collection("incomes").get().await()
            var todayInc = 0.0
            var monthInc = 0.0
            var totalInc = 0.0
            incSnap.documents.forEach { doc ->
                val amount = safeAmount(doc.get("amount"))
                val ts = resolveTimestamp(doc)
                totalInc += amount
                if (ts in monthStart..now) monthInc += amount
                if (ts in todayStart..now) todayInc += amount
            }

            val balance = startingBalance + totalInc - totalExp

            // Load budgets — FIXED: filter by monthKey + ownerId, calculate spent from expenses
            val budSnap = db.collection("users").document(uid).collection("budgets")
                .whereEqualTo("ownerId", uid)
                .whereEqualTo("monthKey", monthKey)
                .get().await()

            val budgets = budSnap.documents
                .filter { !it.id.startsWith("overall_") }
                .mapNotNull { doc ->
                    val cat = doc.getString("category") ?: return@mapNotNull null
                    val limit = doc.getDouble("limit") ?: 0.0
                    if (limit <= 0) return@mapNotNull null
                    // Calculate spent from our expense aggregation (not from a stored field)
                    val spent = spentByCategory[cat] ?: 0.0
                    val percentUsed = spent / limit
                    BudgetItem(cat, limit, spent, percentUsed, spent > limit)
                }
                .sortedByDescending { it.percentUsed }
                .take(5)

            // Load top goal
            val goalSnap = db.collection("users").document(uid).collection("goals").get().await()
            val topGoal = goalSnap.documents.mapNotNull { doc ->
                val title = doc.getString("title") ?: return@mapNotNull null
                val target = safeAmount(doc.get("targetAmount"))
                val current = safeAmount(doc.get("currentAmount"))
                if (target <= 0) return@mapNotNull null
                GoalItem(title, target, current, (current / target).coerceIn(0.0, 1.0))
            }.maxByOrNull { it.progress }

            Result.success(
                WidgetSnapshot(
                    balance = balance,
                    currency = currencyRaw,
                    currencySymbol = currencySymbol,
                    walletName = walletName,
                    todayExpense = todayExp,
                    todayIncome = todayInc,
                    monthExpense = monthExp,
                    monthIncome = monthInc,
                    topBudgets = budgets,
                    topGoal = topGoal,
                    lastUpdated = System.currentTimeMillis(),
                    isLoggedIn = true,
                    walletColorHex = walletColor
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Extract timestamp from a doc, trying date string first then createdAt */
    private fun resolveTimestamp(doc: com.google.firebase.firestore.DocumentSnapshot): Long {
        // Try to parse the "date" field (string format used by the app)
        val dateStr = doc.getString("date")
        if (!dateStr.isNullOrBlank()) {
            val patterns = listOf(
                "dd MMM yyyy", "dd MMMM yyyy", "dd/MM/yyyy",
                "yyyy-MM-dd", "MM/dd/yyyy", "dd-MM-yyyy"
            )
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.getDefault()).apply { isLenient = false }
                    sdf.parse(dateStr)?.let { return it.time }
                } catch (_: Exception) { }
            }
        }
        // Fallback to createdAt
        return safeTimestamp(doc.get("createdAt") ?: doc.get("date"))
    }

    private fun safeAmount(raw: Any?): Double = when (raw) {
        is Number -> raw.toDouble()
        is String -> raw.replace(",", "").toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun safeTimestamp(raw: Any?): Long = try {
        when (raw) {
            is com.google.firebase.Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            is String -> {
                raw.toLongOrNull() ?: try {
                    SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                        .parse(raw)?.time ?: 0L
                } catch (_: Exception) { 0L }
            }
            else -> 0L
        }
    } catch (_: Exception) { 0L }
}
