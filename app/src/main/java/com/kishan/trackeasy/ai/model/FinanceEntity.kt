package com.kishan.trackeasy.ai.model

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
data class FinanceEntity(
    val amount: Double?,        // extracted number e.g. 400.0
    val currency: String?,      // â‚¹ $ â‚¬ Â£ or null
    val category: String?,      // matched category name
    val period: String?,        // "today"|"week"|"month"|"year"|"yesterday"
    val transactionType: String?, // "expense"|"income"
    val rawDate: String?,       // "15 jan", "yesterday", "today"
    val note: String?           // anything after "for" or "on" not matched elsewhere
)

