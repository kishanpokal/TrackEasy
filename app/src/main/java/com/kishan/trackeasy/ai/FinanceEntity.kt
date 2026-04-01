package com.kishan.trackeasy.ai

data class FinanceEntity(
    val amount: Double?,        // extracted number e.g. 400.0
    val currency: String?,      // ₹ $ € £ or null
    val category: String?,      // matched category name
    val period: String?,        // "today"|"week"|"month"|"year"|"yesterday"
    val transactionType: String?, // "expense"|"income"
    val rawDate: String?,       // "15 jan", "yesterday", "today"
    val note: String?           // anything after "for" or "on" not matched elsewhere
)
