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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Background worker that fires recurring transactions.
 *
 * Two modes of operation:
 *   1. **Exact mode**: Invoked with a specific `recurringId` + `occurrenceDateTime`
 *      to fire a single known occurrence.
 *   2. **Fallback / catch-up mode**: Invoked without a specific ID. Scans ALL active
 *      templates and generates any overdue transactions (multi-day catch-up).
 *
 * Auth strategy:
 *   - Prefers `uid` from inputData (reliable in background).
 *   - Falls back to FirebaseAuth.currentUser (works when app is in foreground).
 *   - Fails gracefully if neither is available.
 *
 * Idempotent: safe to run multiple times for the same date — skips already-processed dates.
 * Fault-tolerant and offline-first via Firestore cache.
 */
class RecurringTransactionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "RecurringTxWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "╔══════════════════════════════════════════")
        Log.d(TAG, "║ RecurringTransactionWorker STARTED")
        Log.d(TAG, "║ Run attempt: $runAttemptCount")
        Log.d(TAG, "╠══════════════════════════════════════════")

        // ── Resolve user UID ──
        val inputUid = inputData.getString("uid")
        val authUid = FirebaseAuth.getInstance().currentUser?.uid
        val uid = inputUid ?: authUid

        Log.d(TAG, "║ inputData UID: ${inputUid ?: "(null)"}")
        Log.d(TAG, "║ FirebaseAuth UID: ${authUid ?: "(null)"}")
        Log.d(TAG, "║ Resolved UID: ${uid ?: "(null)"}")

        if (uid.isNullOrBlank()) {
            Log.w(TAG, "║ ✗ No authenticated user — cannot process. FAILING.")
            Log.d(TAG, "╚══════════════════════════════════════════")
            return Result.failure()
        }

        val db = FirebaseFirestore.getInstance()
        val repo = RecurringRepository(uid)

        val specificRecurringId = inputData.getString("recurringId")
        val occurrenceDateTimeStr = inputData.getString("occurrenceDateTime")
        val isCatchUp = inputData.getBoolean("isCatchUp", false)
        val isFallback = inputData.getBoolean("isFallback", false)

        Log.d(TAG, "║ Mode: ${when {
            specificRecurringId != null -> "EXACT (id=$specificRecurringId, dt=$occurrenceDateTimeStr)"
            isCatchUp -> "CATCH-UP (immediate)"
            isFallback -> "FALLBACK (periodic 24h)"
            else -> "UNKNOWN"
        }}")

        return try {
            // ── Fetch user currency ──
            val userCurrency = try {
                val doc = db.collection("users").document(uid).get().await()
                doc.getString("currency") ?: "₹"
            } catch (e: Exception) {
                Log.w(TAG, "║ Network fetch for currency failed, trying cache: ${e.message}")
                try {
                    val doc = db.collection("users").document(uid).get(Source.CACHE).await()
                    doc.getString("currency") ?: "₹"
                } catch (e2: Exception) {
                    Log.w(TAG, "║ Cache fetch also failed, using default ₹")
                    "₹"
                }
            }
            Log.d(TAG, "║ User currency: $userCurrency")

            if (specificRecurringId != null) {
                // ── EXACT MODE: process a single template ──
                processExactMode(specificRecurringId, occurrenceDateTimeStr, uid, userCurrency, db, repo)
            } else {
                // ── FALLBACK / CATCH-UP MODE: scan all active templates ──
                processFallbackMode(uid, userCurrency, db, repo)
            }

            Log.d(TAG, "║ ✓ Worker completed successfully")
            Log.d(TAG, "╚══════════════════════════════════════════")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "║ ✗ Worker execution FAILED: ${e.message}", e)
            Log.d(TAG, "╚══════════════════════════════════════════")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    // ──────────────────────────────────────────────
    //  EXACT MODE
    // ──────────────────────────────────────────────

    private suspend fun processExactMode(
        recurringId: String,
        occurrenceDateTimeStr: String?,
        uid: String,
        userCurrency: String,
        db: FirebaseFirestore,
        repo: RecurringRepository
    ) {
        Log.d(TAG, "║ ── Exact mode for template: $recurringId")

        val templateResult = repo.getRecurring(recurringId)
        if (templateResult.isFailure) {
            Log.e(TAG, "║ ✗ Failed to fetch template: ${templateResult.exceptionOrNull()?.message}")
            return
        }

        val template = templateResult.getOrThrow()
        Log.d(TAG, "║ Template: '${template.title}' | status=${template.status} | type=${template.type}")
        Log.d(TAG, "║ Amount: ${template.amount} | freq=${template.recurringFrequency}")
        Log.d(TAG, "║ Last processed: ${template.lastProcessedDate ?: "(never)"}")
        Log.d(TAG, "║ Occurrence count: ${template.occurrenceCount}")

        if (template.status != "active") {
            Log.w(TAG, "║ ✗ Template is not active (status=${template.status}) — skipping")
            return
        }

        val processDate = occurrenceDateTimeStr?.let {
            try { LocalDateTime.parse(it).toLocalDate() } catch (_: Exception) { null }
        } ?: LocalDate.now()

        Log.d(TAG, "║ Processing for date: $processDate")

        val success = processTemplate(template, processDate, processDate.toString(), uid, userCurrency, db, repo)
        Log.d(TAG, "║ Process result: ${if (success == true) "✓ SUCCESS" else if (success == false) "⊘ SKIPPED" else "✗ FAILED"}")
    }

    // ──────────────────────────────────────────────
    //  FALLBACK / CATCH-UP MODE
    // ──────────────────────────────────────────────

    private suspend fun processFallbackMode(
        uid: String,
        userCurrency: String,
        db: FirebaseFirestore,
        repo: RecurringRepository
    ) {
        val templates = repo.getActiveRecurrings()
        Log.d(TAG, "║ ── Fallback mode: found ${templates.size} active templates")

        if (templates.isEmpty()) {
            Log.d(TAG, "║ No active recurring templates — nothing to process")
            return
        }

        val nowDateTime = LocalDateTime.now()
        val today = nowDateTime.toLocalDate()
        Log.d(TAG, "║ Today: $today | Now: $nowDateTime")

        for (template in templates) {
            try {
                Log.d(TAG, "║ ┌─ Processing: '${template.title}' (${template.id})")
                Log.d(TAG, "║ │ type=${template.type} amount=${template.amount} freq=${template.recurringFrequency}")
                Log.d(TAG, "║ │ startDate=${template.recurringStartDate} time=${template.recurringTime}")
                Log.d(TAG, "║ │ lastProcessed=${template.lastProcessedDate ?: "(never)"} count=${template.occurrenceCount}")

                // Start scanning from the day after it was last processed,
                // or its start date if it has never been processed
                val lastProcessed = try {
                    template.lastProcessedDate?.let { LocalDate.parse(it) }
                } catch (_: Exception) { null }

                var cursor = lastProcessed?.plusDays(1) ?: try {
                    LocalDate.parse(template.recurringStartDate)
                } catch (_: Exception) { today }

                Log.d(TAG, "║ │ Scanning from: $cursor to $today")

                var mutableTemplate = template
                var processedCount = 0

                // Catch up loop: process every missed occurrence up to today
                while (!cursor.isAfter(today)) {
                    if (RecurrenceEngine.hasEnded(mutableTemplate, cursor)) {
                        Log.d(TAG, "║ │ Template has ended as of $cursor — stopping")
                        break
                    }

                    if (RecurrenceEngine.isOccurrenceDate(mutableTemplate, cursor)) {
                        val time = try {
                            java.time.LocalTime.parse(mutableTemplate.recurringTime)
                        } catch (_: Exception) {
                            java.time.LocalTime.MIDNIGHT
                        }
                        val exactDateTime = LocalDateTime.of(cursor, time)

                        // If this exact date/time has passed, it's overdue
                        if (!exactDateTime.isAfter(nowDateTime)) {
                            Log.d(TAG, "║ │ ⏰ Overdue occurrence found: $cursor at $time")

                            val success = processTemplate(
                                mutableTemplate, cursor, cursor.toString(),
                                uid, userCurrency, db, repo
                            )

                            if (success == true) {
                                processedCount++
                                // Update mutable template so occurrenceCount is accurate
                                mutableTemplate = mutableTemplate.copy(
                                    occurrenceCount = mutableTemplate.occurrenceCount + 1,
                                    lastProcessedDate = cursor.toString()
                                )
                                Log.d(TAG, "║ │ ✓ Processed (total caught up: $processedCount)")
                            } else {
                                Log.w(TAG, "║ │ ⊘ Skipped or failed — breaking catch-up loop")
                                break
                            }
                        } else {
                            Log.d(TAG, "║ │ ⏳ Occurrence at $cursor $time is in the future — skipping")
                        }
                    }
                    cursor = cursor.plusDays(1)
                }

                // Re-schedule next occurrences for this template
                val nextExactList = RecurrenceEngine.nextExactOccurrences(mutableTemplate, nowDateTime, 3)
                if (nextExactList.isNotEmpty()) {
                    RecurringWorkerScheduler.scheduleExact(applicationContext, template.id, nextExactList, uid)
                    Log.d(TAG, "║ │ Re-scheduled ${nextExactList.size} future exact workers")
                }

                Log.d(TAG, "║ └─ Done: '${template.title}' (processed $processedCount occurrences)")
            } catch (e: Exception) {
                Log.e(TAG, "║ └─ ✗ FAILED for '${template.title}': ${e.message}", e)
            }
        }
    }

    // ──────────────────────────────────────────────
    //  Process Single Occurrence
    // ──────────────────────────────────────────────

    /**
     * Processes a single occurrence of a recurring template.
     *
     * Returns:
     *   true  — transaction was created successfully
     *   false — skipped (idempotent duplicate, ended, or low balance)
     *   null  — error
     */
    private suspend fun processTemplate(
        template: RecurringTransaction,
        targetDate: LocalDate,
        targetDateStr: String,
        uid: String,
        userCurrency: String,
        db: FirebaseFirestore,
        repo: RecurringRepository
    ): Boolean? {
        // Idempotency: skip if already processed for this day
        if (template.lastProcessedDate == targetDateStr) {
            Log.d(TAG, "║   │ Idempotency check: already processed on $targetDateStr — skipping")
            return false
        }

        // Check if the template has ended
        if (RecurrenceEngine.hasEnded(template, targetDate)) {
            Log.d(TAG, "║   │ Template has ended — skipping")
            return false
        }

        // Verify it's actually an occurrence date
        if (!RecurrenceEngine.isOccurrenceDate(template, targetDate)) {
            Log.d(TAG, "║   │ $targetDate is not an occurrence date — skipping")
            return false
        }

        val currency = template.currency.ifBlank { userCurrency }

        // Fetch wallet balance (support offline cache)
        val walletRef = db.collection("wallets").document(uid)
        val walletDoc = try {
            walletRef.get().await()
        } catch (e: Exception) {
            Log.w(TAG, "║   │ Wallet fetch failed, trying cache: ${e.message}")
            walletRef.get(Source.CACHE).await()
        }

        val currentBalance = walletDoc.getDouble("balance") ?: walletDoc.getLong("balance")?.toDouble() ?: 0.0
        Log.d(TAG, "║   │ Wallet balance: $currentBalance")

        // For expenses: if insufficient balance, notify the user
        if (template.type == "expense" && template.amount > currentBalance) {
            Log.w(TAG, "║   │ ⚠ Low balance! amount=${template.amount} > balance=$currentBalance")

            val notifMessage = "We tried to log your recurring expense \"${template.title}\" " +
                    "($currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(template.amount)}) " +
                    "but your wallet balance is too low ($currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(currentBalance)}). " +
                    "Please add funds to your wallet."

            NotificationDispatcher.dispatch(
                applicationContext,
                AppNotification.LowBalanceWarning(
                    title = "⚠️ Recurring payment skipped",
                    message = notifMessage
                )
            )

            // Advance the state so the system moves to the next occurrence
            val newCount = template.occurrenceCount + 1
            val updatedTemplate = template.copy(occurrenceCount = newCount)
            val nextRun = RecurrenceEngine.computeNextRunDate(updatedTemplate, targetDate)
            repo.markProcessed(template.id, targetDate, newCount, nextRun)

            // Re-schedule future occurrences
            val nextExactList = RecurrenceEngine.nextExactOccurrences(updatedTemplate, LocalDateTime.now(), 3)
            RecurringWorkerScheduler.scheduleExact(applicationContext, template.id, nextExactList, uid)

            Log.d(TAG, "║   │ Advanced state despite low balance. Next run: $nextRun")
            return false
        }

        // ── Write atomically: transaction doc + wallet balance update ──
        val batch = db.batch()

        // Use the ACTUAL occurrence date, not today
        val dateFormatted = targetDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))

        // Convert occurrence date to a Timestamp for Firestore ordering
        val occurrenceTimestamp = try {
            val time = try {
                java.time.LocalTime.parse(template.recurringTime)
            } catch (_: Exception) {
                java.time.LocalTime.of(8, 0)
            }
            val zonedDateTime = LocalDateTime.of(targetDate, time)
                .atZone(ZoneId.of(template.timezone.ifBlank { "Asia/Kolkata" }))
            Timestamp(java.util.Date.from(zonedDateTime.toInstant()))
        } catch (_: Exception) {
            Timestamp.now()
        }

        val transactionData = hashMapOf<String, Any>(
            "ownerId" to uid,
            "amount" to template.amount,
            "currency" to currency,
            "category" to template.category,
            "source" to template.title,
            "title" to template.title,
            "note" to "Auto-generated from recurring: ${template.title}",
            "date" to dateFormatted,
            "createdAt" to occurrenceTimestamp,
            "isRecurring" to true,
            "recurringId" to template.id
        )

        val collectionName = if (template.type == "income") "incomes" else "expenses"
        val txRef = db.collection("users").document(uid).collection(collectionName).document()
        batch.set(txRef, transactionData)

        // Use FieldValue.increment to avoid race conditions and work offline
        val amountValue: Double = if (template.type == "income") template.amount else -template.amount
        batch.set(walletRef, mapOf("balance" to FieldValue.increment(amountValue)), SetOptions.merge())

        batch.commit().await()

        Log.d(TAG, "║   │ ✓ Transaction created: ${txRef.id}")
        Log.d(TAG, "║   │   collection=$collectionName date=$dateFormatted amount=${template.amount}")

        // Update template tracking state
        val newCount = template.occurrenceCount + 1
        val updatedTemplate = template.copy(occurrenceCount = newCount)
        val nextRun = RecurrenceEngine.computeNextRunDate(updatedTemplate, targetDate)
        repo.markProcessed(template.id, targetDate, newCount, nextRun)

        Log.d(TAG, "║   │ Marked processed: count=$newCount, next=$nextRun")

        // Re-schedule the next 3 occurrences to maintain the queue
        val nextExactList = RecurrenceEngine.nextExactOccurrences(updatedTemplate, LocalDateTime.now(), 3)
        RecurringWorkerScheduler.scheduleExact(applicationContext, template.id, nextExactList, uid)

        Log.d(TAG, "║   │ Re-scheduled ${nextExactList.size} future workers")

        // Fire notification
        val notifTitle = if (template.type == "income") "💰 Income received" else "💸 Expense logged"
        val notifMessage = "$notifTitle: ${template.title} — $currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(template.amount)}"

        NotificationDispatcher.dispatch(
            applicationContext,
            AppNotification.RecurringFired(
                title = notifTitle,
                message = notifMessage,
                isIncome = template.type == "income"
            )
        )

        Log.d(TAG, "║   │ ✓ Notification dispatched")
        return true
    }
}
