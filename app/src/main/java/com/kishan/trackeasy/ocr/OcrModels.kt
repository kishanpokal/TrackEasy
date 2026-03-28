package com.kishan.trackeasy.ocr

import java.util.Locale

/**
 * Unified data models for the globally intelligent receipt parsing engine.
 */

// ─── Currency ───────────────────────────────────────────────────────────────────

data class CurrencyInfo(
    val code: String,       // ISO 4217: "INR", "USD", "EUR", etc.
    val symbol: String,     // "₹", "$", "€", etc.
    val locale: Locale = Locale.getDefault()
)

// ─── Line Items ─────────────────────────────────────────────────────────────────

data class LineItem(
    val description: String,
    val quantity: Double? = null,
    val unitPrice: Double? = null,
    val totalPrice: Double,
    val taxRate: Double? = null,
    val discount: Double? = null
)

// ─── Tax ────────────────────────────────────────────────────────────────────────

data class TaxBreakdown(
    val label: String,      // "GST", "CGST", "SGST", "VAT", "HST", "SST", "TVA", "MwSt"
    val rate: Double?,      // 18.0 for 18%
    val amount: Double
)

// ─── Payment ────────────────────────────────────────────────────────────────────

data class PaymentMethod(
    val type: String,       // "Cash", "Card", "UPI", "NetBanking", "Wallet", "BNPL", "Crypto"
    val last4: String? = null,   // Card last 4 digits
    val provider: String? = null // "Visa", "Mastercard", "PhonePe", "GPay", "PayPal"
)

// ─── Receipt Metadata ───────────────────────────────────────────────────────────

data class ReceiptMetadata(
    val invoiceNumber: String? = null,
    val receiptId: String? = null,
    val orderNumber: String? = null,
    val gstinNumber: String? = null,    // India GST
    val vatNumber: String? = null,      // Europe VAT
    val panNumber: String? = null,      // India PAN
    val tableNumber: String? = null,    // Restaurant table
    val serverName: String? = null,     // Restaurant server
    val cashierName: String? = null,
    val storeId: String? = null,
    val terminalId: String? = null
)

// ─── Category ───────────────────────────────────────────────────────────────────

data class CategoryMatch(
    val category: String,
    val subCategory: String = "",
    val confidence: Double = 0.0
)

// ─── Unified Parsed Receipt ─────────────────────────────────────────────────────

data class ParsedReceipt(
    // Core
    val vendor: String? = null,
    val amount: Double? = null,
    val currency: CurrencyInfo? = null,
    val date: String? = null,
    val time: String? = null,
    val category: String? = null,
    val subCategory: String? = null,

    // Detail
    val lineItems: List<LineItem> = emptyList(),
    val taxBreakdown: List<TaxBreakdown> = emptyList(),
    val subtotal: Double? = null,
    val discount: Double? = null,
    val tip: Double? = null,
    val paymentMethod: PaymentMethod? = null,

    // Metadata
    val metadata: ReceiptMetadata = ReceiptMetadata(),

    // Quality
    val overallConfidence: Float = 0f,      // 0.0–1.0
    val detectedScript: String = "latin",
    val detectedLanguage: String = "en",
    val parsingWarnings: List<String> = emptyList(),

    // Raw
    val rawText: String = ""
)
