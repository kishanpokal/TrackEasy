package com.kishan.trackeasy.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.kishan.trackeasy.data.RecurringRepository
import com.kishan.trackeasy.models.RecurringTransaction
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.utils.RecurrenceEngine
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/**
 * Background worker that runs daily and fires due recurring transactions.
 *
 * Follows the same pattern as [com.kishan.trackeasy.onboarding.MonthlySalaryWorker]:
 * - Reads active templates from Firestore
 * - Checks if today is an occurrence date using [RecurrenceEngine]
 * - Writes income/expense via Firestore batch (atomic)
 * - Updates wallet balance
 * - Fires a notification via [NotificationDispatcher]
 *
 * Idempotent: safe to run multiple times per day (skips already-processed templates).
 * Fault-tolerant: individual template failures don't fail the entire worker.
 */
class RecurringTransactionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "RecurringTxWorker"
    }

    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Log.w(TAG, "No authenticated user — skipping")
            return Result.failure()
        }

        val today = LocalDate.now()
        val todayStr = today.toString()
        val db = FirebaseFirestore.getInstance()
        val repo = RecurringRepository(uid)

        Log.d(TAG, "Starting recurring transaction check for $todayStr")

        return try {
            val templates = repo.getActiveRecurrings()
            if (templates.isEmpty()) {
                Log.d(TAG, "No active recurring templates found")
                return Result.success()
            }

            // Load user doc once for currency and wallet info
            val userDoc = db.collection("users").document(uid).get().await()
            val userCurrency = userDoc.getString("currency") ?: "₹"

            var processedCount = 0
            var skippedCount = 0

            for (template in templates) {
                try {
                    processTemplate(template, today, todayStr, uid, userCurrency, db, repo)
                        ?.let { fired ->
                            if (fired) processedCount++ else skippedCount++
                        }
                } catch (e: Exception) {
                    // Individual template failure — log and continue
                    Log.e(TAG, "Failed to process template '${template.title}' (${template.id}): ${e.message}", e)
                }
            }

            Log.d(TAG, "Completed: processed=$processedCount, skipped=$skippedCount")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Total Firestore connectivity failure: ${e.message}", e)
            Result.retry()
        }
    }

    /**
     * Processes a single recurring template.
     * Returns true if a transaction was fired, false if skipped, null on error.
     */
    private suspend fun processTemplate(
        template: RecurringTransaction,
        today: LocalDate,
        todayStr: String,
        uid: String,
        userCurrency: String,
        db: FirebaseFirestore,
        repo: RecurringRepository
    ): Boolean? {
        // Skip if already processed today (idempotency guard)
        if (template.lastProcessedDate == todayStr) {
            return false
        }

        // Skip if template has ended
        if (RecurrenceEngine.hasEnded(template, today)) {
            return false
        }

        // Check if today is a valid occurrence date
        if (!RecurrenceEngine.isOccurrenceDate(template, today)) {
            return false
        }

        // Determine currency to use (template's own or user default)
        val currency = template.currency.ifBlank { userCurrency }

        // Fetch current wallet balance
        val walletRef = db.collection("wallets").document(uid)
        val walletDoc = walletRef.get().await()
        val currentBalance = (walletDoc.getLong("balance") ?: walletDoc.getDouble("balance")?.toLong() ?: 0L)

        // For expenses: skip if insufficient balance
        if (template.type == "expense" && template.amount > currentBalance) {
            Log.w(TAG, "Skipping expense '${template.title}': amount ${template.amount} > balance $currentBalance")
            return false
        }

        // Compute new balance
        val newBalance = if (template.type == "income") {
            currentBalance + template.amount.toLong()
        } else {
            currentBalance - template.amount.toLong()
        }

        // Prepare the transaction document
        val dateFormatted = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
            .format(java.util.Date())

        val transactionData = hashMapOf<String, Any>(
            "ownerId" to uid,
            "amount" to template.amount,
            "currency" to currency,
            "category" to template.category,
            "source" to template.title,
            "title" to template.title,
            "note" to "Auto-generated from recurring: ${template.title}",
            "date" to dateFormatted,
            "createdAt" to Timestamp.now(),
            "isRecurring" to true,
            "recurringId" to template.id
        )

        // Write atomically: transaction doc + wallet balance update
        val batch = db.batch()

        val collectionName = if (template.type == "income") "incomes" else "expenses"
        val txRef = db.collection("users").document(uid)
            .collection(collectionName).document()
        batch.set(txRef, transactionData)

        batch.set(walletRef, mapOf("balance" to newBalance), SetOptions.merge())

        batch.commit().await()

        // Mark processed in the recurring template
        val newCount = template.occurrenceCount + 1
        val updatedTemplate = template.copy(occurrenceCount = newCount)
        val nextRun = RecurrenceEngine.computeNextRunDate(updatedTemplate, today)
        repo.markProcessed(template.id, today, newCount, nextRun)

        // Fire notification
        val notifTitle = if (template.type == "income") "Income received" else "Expense logged"
        val notifMessage = "$notifTitle: ${template.title} — $currency${String.format(java.util.Locale.getDefault(), "%.2f", template.amount)}"

        NotificationDispatcher.dispatch(
            applicationContext,
            AppNotification.RecurringFired(
                title = notifTitle,
                message = notifMessage,
                isIncome = template.type == "income"
            )
        )

        Log.d(TAG, "Fired ${template.type}: '${template.title}' amount=${template.amount}, newBalance=$newBalance")
        return true
    }
}
