package com.kishan.trackeasy.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.kishan.trackeasy.data.RecurringRepository
import com.kishan.trackeasy.models.RecurringTransaction
import com.kishan.trackeasy.notifications.AppNotification
import com.kishan.trackeasy.notifications.NotificationDispatcher
import com.kishan.trackeasy.utils.RecurrenceEngine
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Background worker that runs exactly on time to fire a recurring transaction.
 * Also acts as a daily fallback if run globally without specific input.
 *
 * Idempotent: safe to run multiple times.
 * Fault-tolerant and offline-first.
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

        val db = FirebaseFirestore.getInstance()
        val repo = RecurringRepository(uid)

        val specificRecurringId = inputData.getString("recurringId")
        val occurrenceDateTimeStr = inputData.getString("occurrenceDateTime")
        
        Log.d(TAG, "Worker running. specificRecurringId=$specificRecurringId, dateTime=$occurrenceDateTimeStr")

        return try {
            val userCurrency = try {
                val doc = db.collection("users").document(uid).get().await()
                doc.getString("currency") ?: "₹"
            } catch (e: Exception) {
                val doc = db.collection("users").document(uid).get(Source.CACHE).await()
                doc.getString("currency") ?: "₹"
            }

            if (specificRecurringId != null) {
                // Exact processing for a single template
                val templateResult = repo.getRecurring(specificRecurringId)
                if (templateResult.isSuccess) {
                    val template = templateResult.getOrThrow()
                    if (template.status == "active") {
                        val processDate = occurrenceDateTimeStr?.let { LocalDateTime.parse(it).toLocalDate() } ?: LocalDate.now()
                        processTemplate(template, processDate, processDate.toString(), uid, userCurrency, db, repo)
                    }
                }
            } else {
                // Global fallback logic
                val templates = repo.getActiveRecurrings()
                if (templates.isEmpty()) {
                    Log.d(TAG, "No active recurring templates found")
                    return Result.success()
                }

                val nowDateTime = LocalDateTime.now()
                val today = nowDateTime.toLocalDate()

                for (template in templates) {
                    try {
                        // Start scanning from the day after it was last processed, 
                        // or its start date if it has never been processed
                        val lastProcessed = try {
                            template.lastProcessedDate?.let { LocalDate.parse(it) }
                        } catch(_: Exception) { null }

                        var cursor = lastProcessed?.plusDays(1) ?: try {
                            LocalDate.parse(template.recurringStartDate)
                        } catch(_: Exception) { today }

                        var mutableTemplate = template

                        // Catch up loop: process every missed occurrence up to today
                        while (!cursor.isAfter(today)) {
                            if (RecurrenceEngine.hasEnded(mutableTemplate, cursor)) break

                            if (RecurrenceEngine.isOccurrenceDate(mutableTemplate, cursor)) {
                                val time = try { java.time.LocalTime.parse(mutableTemplate.recurringTime) } catch(_: Exception) { java.time.LocalTime.MIDNIGHT }
                                val exactDateTime = LocalDateTime.of(cursor, time)

                                // If this exact date/time has passed, it's overdue!
                                if (!exactDateTime.isAfter(nowDateTime)) {
                                    Log.d(TAG, "Fallback detected overdue transaction for ${mutableTemplate.title} on $cursor")
                                    val success = processTemplate(mutableTemplate, cursor, cursor.toString(), uid, userCurrency, db, repo)
                                    if (success == true) {
                                        // Update mutable template so occurrenceCount is accurate for the next caught-up day in the loop
                                        mutableTemplate = mutableTemplate.copy(
                                            occurrenceCount = mutableTemplate.occurrenceCount + 1,
                                            lastProcessedDate = cursor.toString()
                                        )
                                    } else {
                                        // If process fails or skips, break the catchup loop to retry later
                                        break 
                                    }
                                }
                            }
                            cursor = cursor.plusDays(1)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed fallback processing for '${template.title}': ${e.message}", e)
                    }
                }
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Worker execution failed: ${e.message}", e)
            Result.retry() // Retry if totally failed
        }
    }

    private suspend fun processTemplate(
        template: RecurringTransaction,
        targetDate: LocalDate,
        targetDateStr: String,
        uid: String,
        userCurrency: String,
        db: FirebaseFirestore,
        repo: RecurringRepository
    ): Boolean? {
        // Idempotency: skip if already processed for this day or completely ended
        if (template.lastProcessedDate == targetDateStr) return false
        if (RecurrenceEngine.hasEnded(template, targetDate)) return false

        // For global fallback, ensure it's an occurrence
        if (!RecurrenceEngine.isOccurrenceDate(template, targetDate)) return false

        val currency = template.currency.ifBlank { userCurrency }

        // Fetch wallet balance efficiently (support offline cache)
        val walletRef = db.collection("wallets").document(uid)
        val walletDoc = try {
            walletRef.get().await()
        } catch (e: Exception) {
            walletRef.get(Source.CACHE).await()
        }
        
        val currentBalance = (walletDoc.getLong("balance") ?: walletDoc.getDouble("balance")?.toLong() ?: 0L)

        // For expenses: if insufficient balance, notify the user instead of silently skipping
        if (template.type == "expense" && template.amount > currentBalance) {
            Log.w(TAG, "Low balance for expense '${template.title}': amount ${template.amount} > balance $currentBalance")
            
            val notifMessage = "We tried to log your recurring expense \"${template.title}\" " +
                    "($currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(template.amount)}) " +
                    "but your wallet balance is too low ($currency$currentBalance). " +
                    "Please add funds to your wallet."
            
            NotificationDispatcher.dispatch(
                applicationContext,
                AppNotification.LowBalanceWarning(
                    title = "⚠️ Recurring payment skipped",
                    message = notifMessage
                )
            )

            // Still advance the state so the system moves to the next occurrence
            // and doesn't keep retrying the same missed date forever.
            val newCount = template.occurrenceCount + 1
            val updatedTemplate = template.copy(occurrenceCount = newCount)
            val nextRun = RecurrenceEngine.computeNextRunDate(updatedTemplate, targetDate)
            repo.markProcessed(template.id, targetDate, newCount, nextRun)

            // Re-schedule the next 3 occurrences
            val nextExactList = RecurrenceEngine.nextExactOccurrences(updatedTemplate, LocalDateTime.now(), 3)
            RecurringWorkerScheduler.scheduleExact(applicationContext, template.id, nextExactList)

            return false
        }

        // Write atomically: transaction doc + wallet balance update using FieldValue 
        // to avoid race conditions and write seamlessly even offline.
        val batch = db.batch()

        val dateFormatted = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date())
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

        val collectionName = if (template.type == "income") "incomes" else "expenses"
        val txRef = db.collection("users").document(uid).collection(collectionName).document()
        batch.set(txRef, transactionData)

        // Increment or decrement server balance
        val amountValue: Double = if (template.type == "income") template.amount else -template.amount
        batch.set(walletRef, mapOf("balance" to FieldValue.increment(amountValue)), SetOptions.merge())

        batch.commit().await()

        val newCount = template.occurrenceCount + 1
        val updatedTemplate = template.copy(occurrenceCount = newCount)
        val nextRun = RecurrenceEngine.computeNextRunDate(updatedTemplate, targetDate)
        repo.markProcessed(template.id, targetDate, newCount, nextRun)

        // Re-schedule the next 3 occurrences to maintain the queue
        val nextExactList = RecurrenceEngine.nextExactOccurrences(updatedTemplate, LocalDateTime.now(), 3)
        RecurringWorkerScheduler.scheduleExact(applicationContext, template.id, nextExactList)

        // Fire notification
        val notifTitle = if (template.type == "income") "Income received" else "Expense logged"
        val notifMessage = "$notifTitle: ${template.title} — $currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(template.amount)}"

        NotificationDispatcher.dispatch(
            applicationContext,
            AppNotification.RecurringFired(
                title = notifTitle,
                message = notifMessage,
                isIncome = template.type == "income"
            )
        )

        Log.d(TAG, "Processed recurring ${template.type}: ${template.title} (${template.amount})")
        return true
    }
}
