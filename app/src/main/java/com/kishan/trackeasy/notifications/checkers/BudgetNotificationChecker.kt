package com.kishan.trackeasy.notifications.checkers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.notifications.NotificationEngine
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * BudgetNotificationChecker
 *
 * Production-grade budget notification evaluator.
 *
 * Rules:
 * - Respects user-defined notificationPercentage
 * - Fire-once alerts per month
 * - Randomized post-threshold reminders (rate limited)
 * - No UI or notification building here
 */
class BudgetNotificationChecker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val tag = "BudgetNotificationChecker"

    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Log.d(tag, "No user logged in")
            return Result.success()
        }

        val db = FirebaseFirestore.getInstance()
        val monthKey = currentMonthKey()

        // 🔒 Global notification toggle
        val userSnap = db.collection("users").document(uid).get().await()
        if (userSnap.getBoolean("notificationsEnabled") == false) {
            Log.d(tag, "Notifications disabled by user")
            return Result.success()
        }

        val budgetsSnap = db.collection("users")
            .document(uid)
            .collection("budgets")
            .whereEqualTo("monthKey", monthKey)
            .get()
            .await()

        if (budgetsSnap.isEmpty) return Result.success()

        // Load expenses once
        val expensesSnap = db.collection("users")
            .document(uid)
            .collection("expenses")
            .get()
            .await()

        val spentByCategory = mutableMapOf<String, Double>()

        expensesSnap.documents.forEach { doc ->
            val category = doc.getString("category") ?: return@forEach
            val amount = (doc.get("amount") as? Number)?.toDouble() ?: return@forEach
            val createdAt = doc.getLong("createdAt") ?: return@forEach
            if (!isSameMonth(createdAt)) return@forEach

            spentByCategory[category] =
                (spentByCategory[category] ?: 0.0) + amount
        }

        budgetsSnap.documents.forEach { budgetDoc ->
            try {
                evaluateBudget(
                    budgetId = budgetDoc.id,
                    data = budgetDoc.data ?: emptyMap(),
                    spentByCategory = spentByCategory,
                    monthKey = monthKey
                )
            } catch (e: Exception) {
                Log.e(tag, "Error evaluating budget ${budgetDoc.id}", e)
            }
        }

        return Result.success()
    }

    /* -------------------------------------------------- */

    private fun evaluateBudget(
        budgetId: String,
        data: Map<String, Any>,
        spentByCategory: Map<String, Double>,
        monthKey: String
    ) {
        val name = data["name"] as? String ?: return
        val category = data["category"] as? String ?: return
        val limit = (data["limit"] as? Number)?.toDouble() ?: return
        val threshold = (data["notificationPercentage"] as? Number)?.toInt() ?: 80

        if (limit <= 0) return

        val spent = spentByCategory[category] ?: 0.0
        val percent = ((spent / limit) * 100).toInt()

        // Define milestones for notifications
        val early1 = 50
        val early2 = (threshold - 5).coerceAtLeast(55)
        val mainThreshold = threshold

        // Use SharedPreferences to track notified milestones per budget and month
        val prefs = com.kishan.trackeasy.utils.SecurityPrefs.getPrefs(applicationContext, "budget_notifications")
        val notifiedKeyPrefix = "${budgetId}_$monthKey"

        // Helper to check and set if notified
        fun isNotified(milestone: String): Boolean {
            return prefs.getBoolean("$notifiedKeyPrefix-$milestone", false)
        }

        fun setNotified(milestone: String) {
            prefs.edit().putBoolean("$notifiedKeyPrefix-$milestone", true).apply()
        }

        // Early nudges (fire once when crossing the range start)
        if (percent >= early1 && !isNotified("early1")) {
            NotificationEngine.budgetNearLimit(applicationContext, budgetId, name, early1, monthKey)
            setNotified("early1")
            // Continue to check further milestones
        }

        if (percent >= early2 && !isNotified("early2")) {
            NotificationEngine.budgetNearLimit(applicationContext, budgetId, name, early2, monthKey)
            setNotified("early2")
            // Continue
        }

        // Main threshold warning (fire once when reaching threshold, use nearLimit)
        if (percent >= mainThreshold && percent < 100 && !isNotified("threshold")) {
            NotificationEngine.budgetNearLimit(applicationContext, budgetId, name, percent, monthKey)
            setNotified("threshold")

            // Random post-threshold reminder (30% chance, but only once per threshold cross)
            if (Random.nextInt(100) < 30 && !isNotified("random_reminder")) {
                NotificationEngine.budgetNearLimit(applicationContext, budgetId, name, percent, monthKey)
                setNotified("random_reminder")
            }
            // Continue to check over budget if applicable
        }

        // Over budget (fire once when reaching or exceeding 100)
        if (percent >= 100 && !isNotified("over")) {
            NotificationEngine.budgetLimitReached(applicationContext, budgetId, name, monthKey)
            setNotified("over")
        }
    }

    /* -------------------------------------------------- */

    private fun currentMonthKey(): String {
        val now = LocalDate.now(ZoneId.systemDefault())
        return "%04d-%02d".format(now.year, now.monthValue)
    }

    private fun isSameMonth(millis: Long): Boolean {
        val date = Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        val now = LocalDate.now()
        return date.year == now.year && date.month == now.month
    }
}
