package com.kishan.trackeasy.data

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.kishan.trackeasy.models.RecurringTransaction
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/**
 * Repository for recurring transaction templates.
 * Firestore path: users/{uid}/recurrings/{recurringId}
 *
 * All write operations return [Result] — never throw.
 * Read uses Firestore snapshot listener via [callbackFlow] for real-time updates.
 */
class RecurringRepository(private val uid: String) {

    companion object {
        private const val TAG = "RecurringRepository"
    }

    private val db = FirebaseFirestore.getInstance()
    private val collectionRef
        get() = db.collection("users").document(uid).collection("recurrings")

    // ──────────────────────────────────────────────
    //  Real-time Flow
    // ──────────────────────────────────────────────

    /**
     * Real-time Flow of all recurring templates for this user.
     * Filters to active + paused only (excludes "deleted").
     * Sorted by createdAt descending.
     */
    fun getRecurringsFlow(): Flow<List<RecurringTransaction>> = callbackFlow {
        val listener = collectionRef
            .whereIn("status", listOf("active", "paused"))
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Snapshot listener error: ${error.message}", error)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    RecurringTransaction.fromFirestore(doc.id, data)
                }?.sortedByDescending { it.createdAt } ?: emptyList()

                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    /**
     * Fetch a single recurring template by ID directly from Firestore.
     * Useful for edit mode when Flow data might not be ready yet.
     */
    suspend fun getRecurring(id: String): Result<RecurringTransaction> = try {
        val doc = collectionRef.document(id).get().await()
        if (doc.exists()) {
            val data = doc.data
            if (data != null) {
                Result.success(RecurringTransaction.fromFirestore(doc.id, data))
            } else {
                Result.failure(Exception("Document data is null"))
            }
        } else {
            Result.failure(Exception("Document not found"))
        }
    } catch (e: Exception) {
        Log.e(TAG, "getRecurring failed: ${e.message}", e)
        Result.failure(e)
    }

    // ──────────────────────────────────────────────
    //  CRUD Operations
    // ──────────────────────────────────────────────

    /**
     * Add a new recurring template. Returns the new document ID on success.
     */
    suspend fun addRecurring(template: RecurringTransaction): Result<String> = try {
        val docRef = collectionRef.document()
        val docId = docRef.id
        val data = template.copy(
            id = docId,
            ownerId = uid,
            userId = uid,
            isRecurring = true,
            recurringType = template.type,
            status = "active"
        ).toFirestoreMap().toMutableMap().apply {
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        docRef.set(data).await()
        Log.d(TAG, "Added recurring: $docId")
        Result.success(docId)
    } catch (e: Exception) {
        Log.e(TAG, "addRecurring failed: ${e.message}", e)
        Result.failure(e)
    }

    /**
     * Update an existing recurring template.
     */
    suspend fun updateRecurring(template: RecurringTransaction): Result<Unit> = try {
        val data = template.copy(
            recurringType = template.type
        ).toFirestoreMap().toMutableMap().apply {
            put("updatedAt", FieldValue.serverTimestamp())
        }

        collectionRef.document(template.id).set(data, SetOptions.merge()).await()
        Log.d(TAG, "Updated recurring: ${template.id}")
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e(TAG, "updateRecurring failed: ${e.message}", e)
        Result.failure(e)
    }

    /**
     * Soft delete — sets status = "deleted". Does NOT physically delete the document.
     */
    suspend fun deleteRecurring(id: String): Result<Unit> = try {
        collectionRef.document(id).update(
            mapOf(
                "status" to "deleted",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Log.d(TAG, "Soft-deleted recurring: $id")
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e(TAG, "deleteRecurring failed: ${e.message}", e)
        Result.failure(e)
    }

    /**
     * Toggle pause/resume for a recurring template.
     * active → paused (with pausedAt timestamp)
     * paused → active (clears pausedAt)
     */
    suspend fun togglePause(id: String, currentStatus: String): Result<Unit> = try {
        val newStatus = if (currentStatus == "active") "paused" else "active"
        val updates = mutableMapOf<String, Any?>(
            "status" to newStatus,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (newStatus == "paused") {
            updates["pausedAt"] = Timestamp.now()
        } else {
            updates["pausedAt"] = FieldValue.delete()
        }

        collectionRef.document(id).update(updates).await()
        Log.d(TAG, "Toggled recurring $id: $currentStatus → $newStatus")
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e(TAG, "togglePause failed: ${e.message}", e)
        Result.failure(e)
    }

    /**
     * Called by RecurringTransactionWorker after firing a transaction.
     * Updates lastProcessedDate, occurrenceCount, and pre-computed nextRunDate.
     */
    suspend fun markProcessed(
        id: String,
        processedDate: LocalDate,
        newOccurrenceCount: Long,
        nextRunDate: LocalDate?
    ): Result<Unit> = try {
        val updates = mapOf(
            "lastProcessedDate" to processedDate.toString(),
            "occurrenceCount" to newOccurrenceCount,
            "nextRunDate" to nextRunDate?.toString(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        collectionRef.document(id).update(updates).await()
        Log.d(TAG, "Marked processed: $id, count=$newOccurrenceCount, next=$nextRunDate")
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e(TAG, "markProcessed failed: ${e.message}", e)
        Result.failure(e)
    }

    // ──────────────────────────────────────────────
    //  One-shot fetch (for worker)
    // ──────────────────────────────────────────────

    /**
     * Fetches all active (non-paused, non-deleted) recurring templates.
     * Used by RecurringTransactionWorker for batch processing.
     */
    suspend fun getActiveRecurrings(): List<RecurringTransaction> = try {
        val snapshot = collectionRef
            .whereEqualTo("status", "active")
            .get()
            .await()

        snapshot.documents.mapNotNull { doc ->
            val data = doc.data ?: return@mapNotNull null
            RecurringTransaction.fromFirestore(doc.id, data)
        }
    } catch (e: Exception) {
        Log.e(TAG, "getActiveRecurrings failed: ${e.message}", e)
        emptyList()
    }

    // ──────────────────────────────────────────────
    //  Onboarding Salary Migration
    // ──────────────────────────────────────────────

    /**
     * Migrates onboarding salary recurrences from the old `recurrences` collection
     * (which uses `recurrOnboard_*` prefixed fields) into the standard `recurrings` collection.
     *
     * This is idempotent — already-migrated docs are skipped (using `source = "onboarding_migrated"` marker).
     * Should be called once when the recurring list screen loads.
     */
    suspend fun migrateOnboardingRecurrences() {
        try {
            val oldCollection = db.collection("users").document(uid).collection("recurrences")
            val oldDocs = oldCollection.get().await()

            if (oldDocs.isEmpty) return

            // Load already-migrated docs once (single-field query, no composite index needed)
            val alreadyMigrated = collectionRef
                .whereEqualTo("source", "onboarding_migrated")
                .get()
                .await()
                .documents
                .mapNotNull { it.getString("title") }
                .toSet()

            for (doc in oldDocs.documents) {
                val data = doc.data ?: continue

                val title = data["recurrOnboard_title"] as? String ?: continue
                val amount = when (val rawAmount = data["recurrOnboard_amount"]) {
                    is Double -> rawAmount
                    is Long -> rawAmount.toDouble()
                    is String -> rawAmount.toDoubleOrNull() ?: continue
                    else -> continue
                }
                if (amount <= 0) continue

                // Skip if already migrated (check by title)
                if (title in alreadyMigrated) {
                    Log.d(TAG, "Onboarding recurring '$title' already migrated, skipping")
                    continue
                }

                val currency = data["recurrOnboard_currency"] as? String ?: "₹"
                val category = data["recurrOnboard_category"] as? String ?: "Income"
                val startDate = data["recurrOnboard_startDate"] as? String ?: continue
                val time = data["recurrOnboard_timeOfDay"] as? String ?: "08:00"
                val timezone = data["recurrOnboard_timezone"] as? String ?: "Asia/Kolkata"
                val status = data["recurrOnboard_status"] as? String ?: "active"

                @Suppress("UNCHECKED_CAST")
                val ruleMap = data["recurrOnboard_rule"] as? Map<String, Any>
                val freq = (ruleMap?.get("freq") as? String ?: "MONTHLY").uppercase()
                val interval = when (val raw = ruleMap?.get("interval")) {
                    is Long -> raw.toInt()
                    is Int -> raw
                    else -> 1
                }

                // Create proper recurring template
                val newDocRef = collectionRef.document()
                val template = RecurringTransaction(
                    id = newDocRef.id,
                    ownerId = uid,
                    userId = uid,
                    type = "income",
                    title = title,
                    amount = amount,
                    currency = currency,
                    category = category,
                    isRecurring = true,
                    recurringType = "income",
                    recurringStartDate = startDate,
                    recurringTime = time,
                    recurringFrequency = freq,
                    recurringInterval = interval,
                    recurringMonthDays = try {
                        listOf(java.time.LocalDate.parse(startDate).dayOfMonth)
                    } catch (_: Exception) { emptyList() },
                    recurringEndType = "never",
                    timezone = timezone,
                    status = if (status == "active") "active" else "paused"
                )

                val firestoreData = template.toFirestoreMap().toMutableMap().apply {
                    put("createdAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                    put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                    put("source", "onboarding_migrated")  // migration marker
                }

                newDocRef.set(firestoreData).await()
                Log.d(TAG, "Migrated onboarding recurring: '$title' → ${newDocRef.id}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "migrateOnboardingRecurrences failed: ${e.message}", e)
        }
    }
}

