package com.kishan.trackeasy.models

import com.google.firebase.Timestamp

/**
 * Data class representing a recurring transaction template stored in Firestore at:
 *   users/{uid}/recurrings/{recurringId}
 *
 * All existing Firestore fields are preserved. New fields added for worker processing:
 *   lastProcessedDate, occurrenceCount, nextRunDate, pausedAt, updatedAt
 */
data class RecurringTransaction(
    val id: String = "",
    val ownerId: String = "",
    val userId: String = "",
    val type: String = "expense",               // "expense" | "income"
    val title: String = "",
    val amount: Double = 0.0,
    val currency: String = "₹",
    val category: String = "",
    val note: String = "",
    val isRecurring: Boolean = true,
    val recurringType: String = "expense",       // mirrors `type`
    val recurringStartDate: String = "",         // ISO "yyyy-MM-dd"
    val recurringTime: String = "08:00",         // "HH:mm"
    val recurringFrequency: String = "MONTHLY",  // DAILY | WEEKLY | MONTHLY | YEARLY
    val recurringInterval: Int = 1,
    val recurringWeekdays: List<Int> = emptyList(),   // 1=Mon .. 7=Sun
    val recurringMonthDays: List<Int> = emptyList(),  // day-of-month list
    val recurringEndType: String = "never",      // never | after | onDate
    val recurringEndCount: Int? = null,
    val recurringEndDate: String? = null,        // ISO date
    val timezone: String = "Asia/Kolkata",
    val status: String = "active",               // active | paused | deleted
    // ── Worker-tracking fields ──
    val lastProcessedDate: String? = null,       // ISO "yyyy-MM-dd"
    val occurrenceCount: Long = 0L,
    val nextRunDate: String? = null,             // ISO "yyyy-MM-dd"
    val pausedAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    companion object {
        /**
         * Safe deserialization from Firestore document data.
         * Never crashes on missing or wrongly-typed fields — uses defaults.
         */
        fun fromFirestore(id: String, data: Map<String, Any?>): RecurringTransaction {
            return RecurringTransaction(
                id = id,
                ownerId = data["ownerId"] as? String ?: "",
                userId = data["userId"] as? String ?: data["ownerId"] as? String ?: "",
                type = data["type"] as? String ?: "expense",
                title = data["title"] as? String ?: "",
                amount = toDouble(data["amount"]),
                currency = data["currency"] as? String ?: "₹",
                category = data["category"] as? String ?: "",
                note = data["note"] as? String ?: "",
                isRecurring = data["isRecurring"] as? Boolean ?: true,
                recurringType = data["recurringType"] as? String
                    ?: data["type"] as? String ?: "expense",
                recurringStartDate = data["recurringStartDate"] as? String ?: "",
                recurringTime = data["recurringTime"] as? String ?: "08:00",
                recurringFrequency = (data["recurringFrequency"] as? String ?: "MONTHLY")
                    .uppercase(),
                recurringInterval = toInt(data["recurringInterval"], 1),
                recurringWeekdays = toIntList(data["recurringWeekdays"]),
                recurringMonthDays = toIntList(data["recurringMonthDays"]),
                recurringEndType = data["recurringEndType"] as? String ?: "never",
                recurringEndCount = toIntOrNull(data["recurringEndCount"]),
                recurringEndDate = data["recurringEndDate"] as? String,
                timezone = data["timezone"] as? String ?: "Asia/Kolkata",
                status = data["status"] as? String ?: "active",
                lastProcessedDate = data["lastProcessedDate"] as? String,
                occurrenceCount = toLong(data["occurrenceCount"]),
                nextRunDate = data["nextRunDate"] as? String,
                pausedAt = data["pausedAt"] as? Timestamp,
                createdAt = data["createdAt"] as? Timestamp,
                updatedAt = data["updatedAt"] as? Timestamp
            )
        }

        // ── Safe numeric conversions ──

        private fun toDouble(value: Any?): Double = when (value) {
            is Double -> value
            is Long -> value.toDouble()
            is Int -> value.toDouble()
            is Float -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }

        private fun toInt(value: Any?, default: Int = 0): Int = when (value) {
            is Int -> value
            is Long -> value.toInt()
            is Double -> value.toInt()
            is String -> value.toIntOrNull() ?: default
            else -> default
        }

        private fun toIntOrNull(value: Any?): Int? = when (value) {
            is Int -> value
            is Long -> value.toInt()
            is Double -> value.toInt()
            is String -> value.toIntOrNull()
            null -> null
            else -> null
        }

        private fun toLong(value: Any?): Long = when (value) {
            is Long -> value
            is Int -> value.toLong()
            is Double -> value.toLong()
            is String -> value.toLongOrNull() ?: 0L
            else -> 0L
        }

        @Suppress("UNCHECKED_CAST")
        private fun toIntList(value: Any?): List<Int> {
            if (value == null) return emptyList()
            return try {
                (value as? List<*>)?.mapNotNull { item ->
                    when (item) {
                        is Number -> item.toInt()
                        is String -> item.toIntOrNull()
                        else -> null
                    }
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    /**
     * Converts this data class into a Firestore-compatible map for saving.
     * Does NOT include serverTimestamp fields (caller should add those).
     */
    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "ownerId" to ownerId,
        "userId" to userId,
        "type" to type,
        "title" to title,
        "amount" to amount,
        "currency" to currency,
        "category" to category,
        "note" to note,
        "isRecurring" to isRecurring,
        "recurringType" to recurringType,
        "recurringStartDate" to recurringStartDate,
        "recurringTime" to recurringTime,
        "recurringFrequency" to recurringFrequency,
        "recurringInterval" to recurringInterval,
        "recurringWeekdays" to recurringWeekdays,
        "recurringMonthDays" to recurringMonthDays,
        "recurringEndType" to recurringEndType,
        "recurringEndCount" to recurringEndCount,
        "recurringEndDate" to recurringEndDate,
        "timezone" to timezone,
        "status" to status,
        "lastProcessedDate" to lastProcessedDate,
        "occurrenceCount" to occurrenceCount,
        "nextRunDate" to nextRunDate,
        "pausedAt" to pausedAt
    ).filterValues { it != null }
}
