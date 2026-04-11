package com.kishan.trackeasy.ocr

import android.graphics.Rect
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Global detection functions for currency, dates, vendor, category,
 * payment method, tax, line items, and receipt metadata.
 */
object GlobalDetectors {

    // ─── TOTAL SIGNAL KEYWORDS (Multi-language) ─────────────────────────────

    val TOTAL_SIGNALS = mapOf(
        "latin" to listOf(
            "total", "grand total", "amount due", "balance due", "net payable",
            "to pay", "payable", "total amount", "total payable", "montant total",
            "gesamtbetrag", "importe total", "totale", "net amount", "paid amount",
            "final amount", "amt pd", "total amt", "netto", "summe", "somme",
            "toplam", "итого", "всего", "razem", "celkem", "net pay",
            "bill amount", "amount payable", "you pay", "payment total"
        ),
        "arabic" to listOf("الإجمالي", "المجموع", "المبلغ المستحق", "صافي المبلغ", "المبلغ الإجمالي"),
        "cjk" to listOf(
            "合計", "総合計", "お支払い合計", "お支払い金額", "請求金額", "ご請求額",
            "합계", "총합계", "결제금액", "지불금액",
            "总计", "应付金额", "總計", "應付金額", "实付", "實付", "合计金额"
        ),
        "devanagari" to listOf(
            "कुल", "कुल राशि", "कुल देय", "कुल देय राशि", "कुल योग",
            "कुल भुगतान", "देय राशि", "भुगतान राशि", "भुगतान", "जमा", "योग",
            "कुल रकम", "शुद्ध राशि", "कुल धनराशि", "कुल रक़म"
        ),
        "thai" to listOf("รวมทั้งสิ้น", "ยอดรวม", "ยอดชำระ", "ยอดเงินรวม", "รวมเงิน")
    )

    // Multi-language priority total labels (strongest signal — final payable amount)
    private val PRIORITY_TOTAL_LABELS = listOf(
        // English
        "grand total", "net payable", "net total", "amount due", "net amount",
        "to pay", "amount payable", "bill amount", "total payable", "you pay",
        "final amount", "payment total", "net pay",
        // Hindi
        "कुल देय राशि", "कुल देय", "कुल भुगतान", "देय राशि", "भुगतान राशि",
        "शुद्ध राशि", "कुल धनराशि",
        // Japanese
        "お支払い合計", "お支払い金額", "請求金額", "ご請求額",
        // Chinese
        "应付金额", "應付金額", "实付", "實付",
        // Korean
        "총합계", "결제금액", "지불금액"
    )

    private val DEPRIORITY_TOTAL_LABELS = listOf(
        "subtotal", "sub total", "sub-total",
        "उपकुल", "उप कुल", "小計", "소계"
    )

    val REJECT_KEYWORDS = listOf(
        "qty", "quantity", "gst", "cgst", "sgst", "igst", "utgst", "tax",
        "discount", "invoice", "bill no", "order no", "rate", "price", "each",
        "change", "cash tendered", "subtotal", "sub total", "vat", "hst",
        "tip", "gratuity", "service charge", "delivery", "hsn", "sac",
        "batch", "mrp", "m.r.p", "incl", "excl", "item", "sl no", "s.no",
        "description", "particular", "no.", "sr no", "sr.", "unit",
        "table", "server", "cashier", "terminal", "receipt", "check",
        "balance", "tendered", "round off", "roundoff", "you saved",
        "saving", "return", "refund", "void", "cancel",
        // Hindi reject keywords
        "मात्रा", "दर", "दूरभाष", "फोन", "रसीद", "चालान", "छूट",
        "उपकुल", "कर", "विवरण", "क्रमांक", "कैशियर"
    )

    // ─── CURRENCY DETECTION ─────────────────────────────────────────────────

    private val CURRENCY_MAP = listOf(
        Triple("₹", "INR", listOf("rs", "rs.", "inr", "rupee", "rupees")),
        Triple("$", "USD", listOf("usd", "us$", "dollar")),
        Triple("€", "EUR", listOf("eur", "euro")),
        Triple("£", "GBP", listOf("gbp", "pound")),
        Triple("¥", "JPY", listOf("jpy", "yen", "cny", "rmb", "yuan")),
        Triple("₩", "KRW", listOf("krw", "won")),
        Triple("฿", "THB", listOf("thb", "baht")),
        Triple("₦", "NGN", listOf("ngn", "naira")),
        Triple("د.إ", "AED", listOf("aed", "dirham")),
        Triple("ر.س", "SAR", listOf("sar", "riyal")),
        Triple("RM", "MYR", listOf("myr", "ringgit")),
        Triple("S$", "SGD", listOf("sgd")),
        Triple("R", "ZAR", listOf("zar", "rand")),
        Triple("Rp", "IDR", listOf("idr", "rupiah")),
        Triple("₫", "VND", listOf("vnd", "dong")),
        Triple("₱", "PHP", listOf("php", "peso")),
        Triple("CHF", "CHF", listOf("chf", "franc")),
        Triple("kr", "SEK", listOf("sek", "nok", "dkk", "krone", "krona")),
        Triple("zł", "PLN", listOf("pln", "zloty")),
        Triple("Ft", "HUF", listOf("huf", "forint")),
        Triple("лв", "BGN", listOf("bgn", "lev")),
        Triple("Kč", "CZK", listOf("czk", "koruna")),
        Triple("R$", "BRL", listOf("brl", "real")),
        Triple("A$", "AUD", listOf("aud")),
        Triple("CA$", "CAD", listOf("cad"))
    )

    fun detectCurrency(@Suppress("UNUSED_PARAMETER") elements: List<TextElement>, fullText: String): CurrencyInfo {
        val text = fullText.lowercase()
        // Check for symbol in raw text first
        for ((symbol, code, keywords) in CURRENCY_MAP) {
            if (fullText.contains(symbol)) return CurrencyInfo(code, symbol)
            if (keywords.any { text.contains(it) }) return CurrencyInfo(code, symbol)
        }
        // Default based on locale
        val locale = Locale.getDefault()
        val curr = try { java.util.Currency.getInstance(locale) } catch (_: Exception) { null }
        return CurrencyInfo(
            code = curr?.currencyCode ?: "USD",
            symbol = curr?.symbol ?: "$",
            locale = locale
        )
    }

    // ─── AMOUNT DETECTION (Global + Spatial) ────────────────────────────────

    private val AMOUNT_REGEX = Regex(
        """(?:[₹$€£¥₩₦฿₫₱]|Rs\.?|Rp\.?|RM|S\$|R\$|A\$|CA\$|kr|zł|Ft|Kč|CHF)?\s*(\d{1,3}(?:[, ]\d{2,3})*(?:[.,]\d{1,2})|\d{1,7}(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    data class AmountCandidate(val value: Double, val score: Double, val text: String)

    fun detectBestAmountWithLayout(
        elements: List<TextElement>,
        @Suppress("UNUSED_PARAMETER") detectedScript: String = "latin"
    ): Pair<String, Double>? {
        if (elements.isEmpty()) return null

        val candidates = mutableListOf<AmountCandidate>()
        val maxBottom = elements.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: return null
        val maxRight = elements.mapNotNull { it.boundingBox?.right }.maxOrNull() ?: 1
        val avgLineHeight = elements.mapNotNull { it.boundingBox?.height() }.average().let {
            if (it.isNaN()) 40.0 else it
        }

        for (el in elements) {
            val text = el.text.lowercase()
            val box = el.boundingBox ?: continue
            val digitCount = text.count { it.isDigit() }
            if (digitCount <= 1) continue

            // Reject elements with too many digits (phone, GSTIN, transaction IDs)
            val allSignals = TOTAL_SIGNALS.values.flatten()
            val hasTotalKeyword = allSignals.any { text.contains(it) }
            if (digitCount > 12 && !hasTotalKeyword) continue

            // Check if line contains reject keywords (but still allow if it ALSO has total keywords)
            val hasReject = REJECT_KEYWORDS.any { text.contains(it) }
            if (hasReject && !hasTotalKeyword) continue

            val matches = AMOUNT_REGEX.findAll(el.text)
            for (match in matches) {
                val raw = match.groupValues[1]
                    .replace(" ", "")
                    .let { normalizeAmount(it) }
                val value = raw.toDoubleOrNull() ?: continue
                if (value < 1.0 || value > 10_000_000) continue

                var score = 0.0
                score += el.confidence * 100

                // CRITICAL: Check ALL scripts' total keywords (not just detected script)
                // This ensures Hindi "कुल देय राशि" works even with detectedScript="latin"
                for ((_, signals) in TOTAL_SIGNALS) {
                    if (signals.any { text.contains(it) }) {
                        score += 2000.0
                        break // Only add once
                    }
                }

                // Priority total labels ("grand total", "net payable", "कुल देय राशि", etc.)
                if (PRIORITY_TOTAL_LABELS.any { text.contains(it) }) {
                    score += 1500.0
                }

                // Penalize subtotal/उपकुल lines
                if (DEPRIORITY_TOTAL_LABELS.any { text.contains(it) }) {
                    score -= 1000.0
                }

                // Bottom-zone boost (grand total typically in bottom 35%)
                val positionRatio = box.bottom.toDouble() / maxBottom
                if (positionRatio >= 0.65) score += 700.0
                else if (positionRatio >= 0.50) score += 300.0
                else score -= 500.0  // Penalize amounts in top half

                // Larger font = likely total
                if (box.height() > avgLineHeight * 1.3) score += 400.0

                // Right-aligned amounts
                if (box.right >= maxRight * 0.70) score += 300.0

                // Penalize tiny amounts (often qty/tax lines)
                if (value < 10.0) score -= 800.0
                if (value < 5.0) score -= 1000.0

                // Decimal point bonus
                if (raw.contains(".")) score += 150.0

                // Penalize if line has reject keywords (even if it passed initial filter)
                if (hasReject) score -= 600.0

                candidates.add(AmountCandidate(value, score, el.text))

                // Fix: ML Kit often misreads ₹ symbol as digit "7"
                // e.g. "₹ 2,520.00" → "72,520.00" → value 72520
                // If amount starts with "7", element has no actual ₹/Rs, and has total keyword or a space after 7,
                // also add corrected candidate without the leading "7"
                val hasRupeeSymbol = el.text.contains("₹") || el.text.lowercase().let {
                    it.contains("rs.") || it.contains("rs ") || it.startsWith("rs")
                }
                val startsWith7Space = el.text.trimStart().matches(Regex("^7\\s+\\d.*"))
                if (raw.startsWith("7") && raw.length > 2 && !hasRupeeSymbol && (hasTotalKeyword || startsWith7Space)) {
                    val correctedRaw = raw.substring(1).trimStart('0').ifEmpty { "0" }
                    val correctedValue = correctedRaw.toDoubleOrNull()
                    if (correctedValue != null && correctedValue >= 1.0) {
                        // Give corrected amount a bonus since it's the likely real value
                        candidates.add(AmountCandidate(correctedValue, score + 400.0, "₹-corrected: $correctedRaw"))
                    }
                }
            }
        }

        // Pass 2: Standalone label → find adjacent value (with priority scoring)
        for (el in elements) {
            val textLower = el.text.lowercase()
            val allSignals = TOTAL_SIGNALS.values.flatten()
            if (!allSignals.any { textLower.contains(it) }) continue

            // Determine score based on keyword specificity
            val adjacencyScore = when {
                PRIORITY_TOTAL_LABELS.any { textLower.contains(it) } -> 5000.0
                DEPRIORITY_TOTAL_LABELS.any { textLower.contains(it) } -> 1500.0
                else -> 3000.0  // generic "total"
            }

            val adj = findAdjacentValue(el, elements, false)
            if (adj != null) {
                val match = AMOUNT_REGEX.find(adj)
                if (match != null) {
                    val adjRaw = normalizeAmount(match.groupValues[1].replace(" ", ""))
                    val v = adjRaw.toDoubleOrNull()
                    if (v != null && v > 0) {
                        candidates.add(AmountCandidate(v, adjacencyScore, adj))
                        // ₹→7 correction for adjacent value
                        val hasSpaceAfter7Adj = adj.trimStart().matches(Regex("^7\\s+\\d.*"))
                        if (adjRaw.startsWith("7") && adjRaw.length > 2 &&
                            !adj.contains("₹") && !adj.lowercase().contains("rs") && hasSpaceAfter7Adj) {
                            val cv = adjRaw.substring(1).trimStart('0').ifEmpty { "0" }.toDoubleOrNull()
                            if (cv != null && cv >= 1.0) {
                                candidates.add(AmountCandidate(cv, adjacencyScore + 300.0, "₹-adj-fix: $adj"))
                            }
                        }
                    }
                }
            }

            // Also check if the amount is embedded in the same text element
            val inlineMatch = AMOUNT_REGEX.findAll(el.text)
            for (m in inlineMatch) {
                val raw = m.groupValues[1].replace(" ", "").let { normalizeAmount(it) }
                val v = raw.toDoubleOrNull() ?: continue
                if (v >= 1.0) {
                    candidates.add(AmountCandidate(v, adjacencyScore + 500.0, el.text))
                    // ₹→7 correction for inline value
                    val hasRupee = el.text.contains("₹") || el.text.lowercase().let {
                        it.contains("rs.") || it.contains("rs ") || it.startsWith("rs")
                    }
                    val hasSpaceAfter7Inline = el.text.trimStart().matches(Regex("^7\\s+\\d.*"))
                    if (raw.startsWith("7") && raw.length > 2 && !hasRupee && hasSpaceAfter7Inline) {
                        val cv = raw.substring(1).trimStart('0').ifEmpty { "0" }.toDoubleOrNull()
                        if (cv != null && cv >= 1.0) {
                            candidates.add(AmountCandidate(cv, adjacencyScore + 800.0, "₹-inline-fix: ${el.text}"))
                        }
                    }
                }
            }
        }

        if (candidates.isEmpty()) return null
        val best = candidates.maxWithOrNull(compareBy<AmountCandidate> { it.score }.thenBy { it.value })
            ?: return null
        return Pair(com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(best.value), best.score)
    }

    /** Normalize comma/dot ambiguity: 1.234,56 → 1234.56; 1,234.56 → 1234.56; 1,00,000.00 → 100000.00 */
    private fun normalizeAmount(raw: String): String {
        val asciiRaw = raw.map { if (it.isDigit()) Character.getNumericValue(it).toString() else it.toString() }.joinToString("")
        val dotCount = asciiRaw.count { it == '.' }
        val commaCount = asciiRaw.count { it == ',' }
        return when {
            dotCount == 1 && commaCount == 0 -> asciiRaw // 1234.56
            commaCount == 1 && dotCount == 0 -> {
                // Could be 1,234 (thousands) or 1,50 (decimal)
                val afterComma = asciiRaw.substringAfter(",")
                if (afterComma.length <= 2) asciiRaw.replace(",", ".") else asciiRaw.replace(",", "")
            }
            commaCount >= 1 && dotCount == 1 -> asciiRaw.replace(",", "") // 1,234.56 or 1,00,000.00
            dotCount >= 1 && commaCount == 1 -> asciiRaw.replace(".", "").replace(",", ".") // 1.234,56
            commaCount > 1 -> asciiRaw.replace(",", "") // 1,00,000
            dotCount > 1 -> asciiRaw.replace(".", "") // edge case
            else -> asciiRaw
        }
    }

    // ─── DATE DETECTION (Global) ────────────────────────────────────────────

    private val DATE_KEYWORDS = listOf(
        "date", "dated", "invoice date", "bill date", "receipt date", "txn date",
        "transaction date", "order date", "purchase date", "fecha", "datum", "tarikh",
        "tanggal", "日付", "날짜", "تاريخ", "दिनांक", "วันที่"
    )

    private val DATE_PATTERNS = listOf(
        Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b"""),
        Regex("""\b\d{4}[/-]\d{1,2}[/-]\d{1,2}\b"""),
        Regex("""\b\d{1,2}\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\.?\s+\d{2,4}\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\.?\s+\d{1,2},?\s+\d{2,4}\b""", RegexOption.IGNORE_CASE),
        Regex("""\b\d{1,2}\.\d{1,2}\.\d{2,4}\b"""),
        Regex("""\b\d{4}年\d{1,2}月\d{1,2}日\b"""),
        Regex("""\b\d{4}-\d{2}-\d{2}T\d{2}:\d{2}"""),
    )

    private val MONTH_ALIASES = mapOf(
        // English
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
        // French
        "janv" to 1, "févr" to 2, "mars" to 3, "avr" to 4, "mai" to 5, "juin" to 6,
        "juil" to 7, "août" to 8, "sept" to 9, "déc" to 12,
        // German
        "mär" to 3, "märz" to 3, "mai" to 5, "juni" to 6, "juli" to 7, "okt" to 10, "dez" to 12,
        // Spanish
        "ene" to 1, "abr" to 4, "ago" to 8, "dic" to 12,
        // Dutch
        "mrt" to 3, "mei" to 5,
        // Italian
        "gen" to 1, "mag" to 5, "giu" to 6, "lug" to 7, "ago" to 8, "set" to 9, "ott" to 10,
        // Full month names
        "january" to 1, "february" to 2, "march" to 3, "april" to 4, "june" to 6,
        "july" to 7, "august" to 8, "september" to 9, "october" to 10, "november" to 11, "december" to 12,
        "enero" to 1, "febrero" to 2, "marzo" to 3, "abril" to 4, "mayo" to 5, "junio" to 6,
        "julio" to 7, "agosto" to 8, "septiembre" to 9, "octubre" to 10, "noviembre" to 11, "diciembre" to 12,
        "janvier" to 1, "février" to 2, "avril" to 4, "juillet" to 7, "septembre" to 9,
        "octobre" to 10, "novembre" to 11, "décembre" to 12,
    )

    // Order matters! dd/MM first (Indian/EU default), MM/dd last (US)
    private val DATE_FORMATS = listOf(
        "dd/MM/yyyy", "d/M/yyyy", "dd-MM-yyyy", "d-M-yyyy",
        "dd MMM yyyy", "d MMM yyyy", "dd MMMM yyyy",
        "dd-MMM-yyyy", "dd-MMM-yy",
        "dd.MM.yyyy", "d.M.yyyy",
        "dd/MM/yy", "dd-MM-yy", "d/M/yy",
        "yyyy-MM-dd", "yyyy/MM/dd",
        "MMM dd, yyyy", "MMM d, yyyy", "MMM dd yyyy", "MMM d yyyy",
        "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd'T'HH:mm:ss",
        "MM/dd/yyyy", "M/d/yyyy", "M/d/yy"  // US format last
    )

    fun detectBestDate(elements: List<TextElement>): String? {
        // 1. Adjacent to date labels
        for (el in elements) {
            if (DATE_KEYWORDS.any { el.text.lowercase().contains(it) }) {
                val adjacent = findAdjacentValue(el, elements, isDate = true)
                if (adjacent != null && isReasonableDate(adjacent)) return adjacent
            }
        }
        // 2. Scan full text
        val fullText = elements.joinToString(" ") { it.text }
        for (pattern in DATE_PATTERNS) {
            for (match in pattern.findAll(fullText)) {
                val parsed = tryParseToStandardDate(match.value)
                if (parsed != null && isReasonableDate(parsed)) return parsed
            }
        }
        return null
    }

    fun tryParseToStandardDate(raw: String): String? {
        val cleaned = raw.replace(Regex("[,]"), " ").replace("T", " ").trim()

        // Handle Japanese date: 2023年3月15日
        val jpMatch = Regex("""(\d{4})年(\d{1,2})月(\d{1,2})日""").find(cleaned)
        if (jpMatch != null) {
            val (y, m, d) = jpMatch.destructured
            return try {
                val cal = Calendar.getInstance().apply { set(y.toInt(), m.toInt() - 1, d.toInt()) }
                SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(cal.time)
            } catch (_: Exception) { null }
        }

        for (fmt in DATE_FORMATS) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH).apply { isLenient = false }
                val dt = sdf.parse(cleaned) ?: continue
                val cal = Calendar.getInstance().apply { time = dt }
                val year = cal.get(Calendar.YEAR)
                val month = cal.get(Calendar.MONTH) + 1
                val day = cal.get(Calendar.DAY_OF_MONTH)
                // Validate: year between 2020-2030, month 1-12, day 1-31
                if (year < 2020 || year > 2030) continue
                if (month < 1 || month > 12) continue
                if (day < 1 || day > 31) continue
                return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(dt)
            } catch (_: Exception) {}
        }
        return null
    }

    fun isReasonableDate(dateStr: String): Boolean {
        return try {
            val format = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val date = format.parse(dateStr) ?: return false
            val twoYearsAgo = Calendar.getInstance().apply { add(Calendar.YEAR, -2) }.time
            val oneMonthFuture = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }.time
            date.after(twoYearsAgo) && date.before(oneMonthFuture)
        } catch (_: Exception) { false }
    }

    // ─── TIME DETECTION ─────────────────────────────────────────────────────

    private val TIME_PATTERNS = listOf(
        Regex("""\b(0?[1-9]|1[0-2]):([0-5]\d)\s*(AM|PM|a\.m\.|p\.m\.)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?\b"""),
        Regex("""\b([01]?\d|2[0-3])[.:]([0-5]\d)\s*(AM|PM)?\b""", RegexOption.IGNORE_CASE)
    )

    // Hindi time period markers
    private val HINDI_PM_MARKERS = listOf("दोपहर", "शाम", "अपराह्न", "सायं", "अपराह्न")
    private val HINDI_AM_MARKERS = listOf("सुबह", "प्रातः", "भोर")
    private val HINDI_NIGHT_MARKERS = listOf("रात", "रात्रि")

    fun detectBestTime(elements: List<TextElement>): String? {
        val fullText = elements.joinToString(" ") { it.text }

        // Check for Hindi time context (दोपहर 3:15 बजे = afternoon 3:15)
        val hindiPeriod = when {
            HINDI_PM_MARKERS.any { fullText.contains(it) } -> "PM"
            HINDI_AM_MARKERS.any { fullText.contains(it) } -> "AM"
            HINDI_NIGHT_MARKERS.any { fullText.contains(it) } -> "PM" // रात = night
            else -> null
        }

        for (pattern in TIME_PATTERNS) {
            val match = pattern.find(fullText) ?: continue
            val parsed = tryParseToStandardTime(match.value, hindiPeriod)
            if (parsed != null) return parsed
        }
        return null
    }

    fun tryParseToStandardTime(raw: String, hindiPeriod: String? = null): String? {
        var normalized = raw.replace(".", ":").lowercase()
            .replace("am", " am").replace("pm", " pm")
            .replace(Regex("\\s+"), " ").trim()

        // If Hindi context says PM/AM but the raw time has no AM/PM, inject it
        if (hindiPeriod != null && !normalized.contains("am") && !normalized.contains("pm")) {
            normalized = "$normalized ${hindiPeriod.lowercase()}"
        }

        val formats = listOf("hh:mm a", "h:mm a", "HH:mm", "H:mm", "HH:mm:ss", "hh:mm:ss a")
        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH).apply { isLenient = true }
                val dt = sdf.parse(normalized) ?: continue
                return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(dt)
            } catch (_: Exception) {}
        }
        return null
    }

    // ─── VENDOR DETECTION (Multi-signal) ────────────────────────────────────

    private val VENDOR_REJECT = listOf(
        "invoice", "receipt", "tax invoice", "gst", "bill", "cash memo", "total",
        "welcome", "thank you", "duplicate", "original", "copy", "powered by",
        "have a nice day", "terms", "conditions", "fssai", "tin no", "pan no", "gstin"
    )

    fun detectVendorName(elements: List<TextElement>, imageHeight: Int): String? {
        if (elements.isEmpty()) return null
        val topQuarter = imageHeight * 0.25
        val topThird = imageHeight * 0.33
        val avgHeight = elements.mapNotNull { it.boundingBox?.height() }.average().let {
            if (it.isNaN()) 30.0 else it
        }

        data class VendorCandidate(val text: String, val score: Double)
        val candidates = mutableListOf<VendorCandidate>()

        for (el in elements) {
            val box = el.boundingBox ?: continue
            val text = el.text.trim()
            if (text.length < 2) continue
            if (text.matches(Regex("""[\d\W]+"""))) continue // pure numbers/symbols
            if (text.matches(Regex("""\+?\d[\d\s\-()]{6,}"""))) continue // phone numbers
            if (VENDOR_REJECT.any { text.lowercase().contains(it) }) continue
            if (text.matches(Regex("""(www\.|https?://).*"""))) continue // URLs
            if (box.top > topThird) continue // Only top third

            var score = 0.0

            // Signal 1: Largest font in top 25%
            if (box.top < topQuarter && box.height() > avgHeight * 1.3) score += 1000.0

            // Signal 2: Bold/uppercase-dominant
            val upperRatio = text.count { it.isUpperCase() }.toDouble() / text.length.coerceAtLeast(1)
            if (upperRatio > 0.6 && text.length > 3) score += 400.0

            // Signal 3: Higher in the receipt = better
            score += (1.0 - (box.top.toDouble() / imageHeight)) * 500.0

            // Signal 4: Font size boost
            score += box.height() * 5.0

            // Signal 5: Confidence
            score += el.confidence * 200.0

            // Signal 6: Domain/brand pattern nearby → line above is vendor
            if (text.contains("www.") || text.contains(".com") || text.contains(".in") || text.contains(".co")) {
                // This IS a URL, the vendor is probably the line above — skip this line
                continue
            }

            candidates.add(VendorCandidate(text, score))
        }

        if (candidates.isEmpty()) return null
        val sorted = candidates.sortedByDescending { it.score }
        val first = sorted[0].text
        val second = sorted.getOrNull(1)

        // Combine top 2 lines if they're visually adjacent
        if (second != null) {
            val firstEl = elements.firstOrNull { it.text.trim() == first }
            val secondEl = elements.firstOrNull { it.text.trim() == second.text }
            if (firstEl?.boundingBox != null && secondEl?.boundingBox != null) {
                val gap = abs(secondEl.boundingBox.top - firstEl.boundingBox.bottom)
                if (gap < avgHeight * 0.8 && secondEl.boundingBox.top < topQuarter) {
                    return "$first ${second.text}".take(100)
                }
            }
        }
        return first.take(100)
    }

    // ─── CATEGORY ENGINE (Global + Fuzzy) ───────────────────────────────────

    // Only strong, unambiguous keywords. Removed generic words like "bar","tea","food","plan","books" etc.
    // Keys MUST match the app's actual category names from CategoryDefaults:
    // Food, Transport, Shopping, Health, Entertainment, Utilities, Other
    private val CATEGORY_MAP = mapOf(
        "Food" to listOf(
            // Groceries
            "grocery", "supermarket", "hypermarket", "whole foods", "trader joe", "tesco",
            "carrefour", "bigbasket", "dmart", "jiomart", "reliance fresh",
            "more megastore", "star bazaar", "spar", "aldi", "lidl", "costco", "kroger",
            "walmart supercenter", "woolworths", "coles", "fairprice", "cold storage",
            "किराना", "kirana", "राशन", "किराने", "सब्जी", "सब्ज़ी",
            // Restaurants & food delivery
            "restaurant", "cafe ", "coffee shop", "diner", "bistro", "eatery",
            "zomato", "swiggy", "mcdonalds", "mcdonald", "kfc", "starbucks", "dominos",
            "domino's", "subway", "pizza hut", "burger king", "wendy", "chipotle", "nando",
            "papa johns", "taco bell", "dunkin", "jollibee", "chick-fil-a", "popeyes",
            "dining", "bakery", "biryani", "dhaba", "food court", "cuisine",
            "ubereats", "doordash", "grubhub", "deliveroo",
            "भोजनालय", "रेस्टोरेंट", "ढाबा"
        ),
        "Transport" to listOf(
            // Rides & transit
            "uber ride", "ola cab", "lyft", "grab", "gojek", "taxi", "cab service",
            "metro card", "railway", "irctc", "airline", "indigo", "airasia", "flight",
            "rapido", "makemytrip", "cleartrip",
            // Fuel & auto
            "petrol pump", "diesel", "fuel station", "gasoline", "shell petrol",
            "gas station", "indian oil", "bharat petroleum", "hp petroleum",
            "auto repair", "car wash", "service center",
            "पेट्रोल", "डीज़ल",
            // Travel & hotels
            "hotel", "airbnb", "booking.com", "agoda", "hotels.com", "hostel", "resort",
            "motel", "oyo rooms", "marriott", "hilton", "hyatt",
            "goibibo", "yatra", "redbus"
        ),
        "Shopping" to listOf(
            "amazon", "flipkart", "mall", "shopping", "walmart", "clothing store",
            "myntra", "ajio", "nykaa", "shopee", "lazada", "aliexpress", "ebay",
            "etsy", "zara", "h&m", "uniqlo", "ikea", "max fashion",
            "westside", "pantaloons", "brand factory",
            "store", "स्टोर", "दुकान", "शॉपिंग", "खरीदारी",
            "general store", "provision store", "department store",
            "gadget", "accessories", "स्टेशनरी",
            // Electronics
            "apple store", "samsung store", "laptop", "best buy",
            "vijay sales", "croma", "reliance digital", "mediamarkt",
            "electronics", "electronic", "headphone", "speaker", "mobile",
            "computer", "tablet", "इलेक्ट्रॉनिक्स", "techzone"
        ),
        "Health" to listOf(
            "hospital", "clinic", "doctor", "medical", "healthcare", "diagnostic",
            "lab test", "gym membership", "apollo", "fortis",
            "अस्पताल", "चिकित्सालय", "डॉक्टर",
            // Pharmacy
            "pharmacy", "chemist", "medicine", "medplus",
            "netmeds", "pharmeasy", "1mg", "healthkart",
            "दवाई", "दवा", "फार्मेसी", "मेडिकल"
        ),
        "Entertainment" to listOf(
            "movie ticket", "cinema", "pvr", "inox", "netflix", "spotify",
            "concert", "theatre", "bookmyshow", "amusement park"
        ),
        "Utilities" to listOf(
            "electricity bill", "water bill", "recharge", "broadband",
            "gas bill", "airtel", "jio recharge", "bsnl", "vodafone",
            "bescom", "act fibernet", "tata sky",
            "बिजली", "पानी बिल", "रिचार्ज",
            // Education
            "school fees", "college", "university", "tuition", "stationery",
            "udemy", "coursera", "byjus", "unacademy",
            "स्कूल", "विद्यालय", "ट्यूशन"
        )
    )

    // Fallback mapping: if OCR detects a category not in the app, map it to the closest app category
    private val OCR_TO_APP_CATEGORY = mapOf(
        "Groceries" to "Food",
        "Restaurants" to "Food",
        "Fuel & Auto" to "Transport",
        "Travel" to "Transport",
        "Electronics" to "Shopping",
        "Bills" to "Utilities",
        "Pharmacy" to "Health",
        "Education" to "Utilities"
    )

    /** Simple Levenshtein distance */
    fun levenshtein(a: String, b: String): Int {
        val m = a.length; val n = b.length
        if (m == 0) return n; if (n == 0) return m
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) for (j in 1..n) {
            dp[i][j] = if (a[i - 1] == b[j - 1]) dp[i - 1][j - 1]
            else 1 + minOf(dp[i - 1][j], dp[i][j - 1], dp[i - 1][j - 1])
        }
        return dp[m][n]
    }

    fun detectBestCategory(
        vendor: String?,
        fullText: String,
        @Suppress("UNUSED_PARAMETER") lineItems: List<LineItem> = emptyList(),
        @Suppress("UNUSED_PARAMETER") currency: CurrencyInfo? = null,
        customCategories: List<String> = emptyList()
    ): CategoryMatch {
        val vendorLower = vendor?.lowercase()?.trim() ?: ""
        val fullTextLower = fullText.lowercase()

        var best = "Other"
        var bestSub = ""
        var maxScore = 0.0

        // Build combined category map: built-in + user custom categories
        val allCategories = CATEGORY_MAP.toMutableMap()
        for (customCat in customCategories) {
            if (!allCategories.containsKey(customCat)) {
                // For custom categories, use the category name itself as keyword
                val keywords = customCat.lowercase().split(" ", "-", "_", "&").filter { it.length >= 2 }
                allCategories[customCat] = keywords
            }
        }

        for ((cat, keywords) in allCategories) {
            var score = 0.0
            for (kw in keywords) {
                // Vendor name match (strongest signal)
                if (vendorLower.contains(kw)) score += 60.0
                // Fuzzy vendor match (Levenshtein ≤ 2 for words ≥ 6 chars)
                else if (kw.length >= 6 && vendorLower.length >= 4) {
                    val words = vendorLower.split(" ", "-", "_")
                    if (words.any { it.length >= 4 && levenshtein(it, kw) <= 2 }) score += 35.0
                }
                // Full text match — low weight, needs multiple hits to trigger
                if (fullTextLower.contains(kw)) score += 12.0
            }
            if (score > maxScore) {
                maxScore = score
                best = cat
            }
        }
        // Require minimum confidence threshold
        if (maxScore < 30.0) {
            best = "Other"
            maxScore = 0.0
        }

        // Ensure the category exists in the app — apply fallback mapping if needed
        val appCategories = listOf("Food", "Transport", "Shopping", "Health", "Entertainment", "Utilities", "Other") + customCategories
        if (best !in appCategories) {
            best = OCR_TO_APP_CATEGORY[best] ?: "Other"
        }

        return CategoryMatch(best, bestSub, maxScore)
    }

    // ─── PAYMENT METHOD DETECTION ───────────────────────────────────────────

    private val CARD_PATTERNS = listOf(
        Regex("""(VISA|MASTERCARD|MASTER\s*CARD|AMEX|AMERICAN\s*EXPRESS|RUPAY|DINERS|DISCOVER|JCB|UNIONPAY)""", RegexOption.IGNORE_CASE),
        Regex("""(?:card|ending|xxxx|\*{4})\s*(?:in\s+)?(\d{4})""", RegexOption.IGNORE_CASE),
        Regex("""\b\d{4}\s*\*{4,8}\s*\d{4}\b"""),
    )

    fun detectPaymentMethod(elements: List<TextElement>): PaymentMethod? {
        val fullText = elements.joinToString(" ") { it.text }
        val textLower = fullText.lowercase()

        // UPI
        val upiKeywords = listOf("upi", "phonepe", "gpay", "google pay", "paytm", "bhim", "upi id", "vpa")
        if (upiKeywords.any { textLower.contains(it) }) {
            val provider = when {
                textLower.contains("phonepe") -> "PhonePe"
                textLower.contains("gpay") || textLower.contains("google pay") -> "GPay"
                textLower.contains("paytm") -> "Paytm"
                textLower.contains("bhim") -> "BHIM"
                else -> "UPI"
            }
            return PaymentMethod("UPI", provider = provider)
        }

        // Card
        for (pattern in CARD_PATTERNS) {
            val match = pattern.find(fullText) ?: continue
            val cardType = when {
                textLower.contains("visa") -> "Visa"
                textLower.contains("mastercard") || textLower.contains("master card") -> "Mastercard"
                textLower.contains("amex") || textLower.contains("american express") -> "AMEX"
                textLower.contains("rupay") -> "RuPay"
                else -> "Card"
            }
            val last4 = Regex("""\d{4}""").findAll(match.value).lastOrNull()?.value
            return PaymentMethod("Card", last4 = last4, provider = cardType)
        }

        // Wallet
        val walletKeywords = mapOf(
            "paytm wallet" to "Paytm", "amazon pay" to "Amazon Pay", "mobikwik" to "MobiKwik",
            "freecharge" to "FreeCharge", "apple pay" to "Apple Pay", "samsung pay" to "Samsung Pay",
            "wechat pay" to "WeChat Pay", "alipay" to "AliPay"
        )
        for ((kw, provider) in walletKeywords) {
            if (textLower.contains(kw)) return PaymentMethod("Wallet", provider = provider)
        }

        // PayPal
        if (textLower.contains("paypal")) return PaymentMethod("Wallet", provider = "PayPal")

        // Cash
        val cashKeywords = listOf("cash", "tender", "cash paid", "cash received", "change due")
        if (cashKeywords.any { textLower.contains(it) }) return PaymentMethod("Cash")

        return null
    }

    // ─── TAX BREAKDOWN (DISABLED) ────────────────────────────────────────────

    fun extractTaxBreakdown(@Suppress("UNUSED_PARAMETER") elements: List<TextElement>): List<TaxBreakdown> {
        // Disabled per user request — tax calculation was inaccurate
        return emptyList()
    }

    // ─── LINE ITEM EXTRACTION ───────────────────────────────────────────────

    private val HEADER_KEYWORDS = listOf(
        "item", "description", "product", "particular", "qty", "quantity",
        "price", "amount", "rate", "unit", "sl", "sr", "no.", "s.no"
    )
    private val FOOTER_KEYWORDS = listOf(
        "subtotal", "sub total", "total", "grand total", "net", "amount due",
        "thank you", "thanks", "cashier", "change", "vat", "gst", "tax"
    )
    // Lines containing these are NOT individual items — skip them
    private val LINE_ITEM_REJECT = listOf(
        "total", "subtotal", "sub total", "grand total", "net amount", "amount due",
        "cgst", "sgst", "igst", "gst", "vat", "tax", "discount", "savings",
        "qty", "quantity", "rupees", "rupee", "rs.", "rs ", "inr",
        "cashier", "server", "table", "terminal", "invoice", "bill no",
        "receipt", "order no", "date", "time", "thank you", "thanks",
        "change", "tendered", "cash", "card", "upi", "round off",
        "fssai", "gstin", "tin", "pan", "cin", "www.", ".com",
        "phone", "tel", "mobile", "address", "you saved"
    )

    fun extractLineItems(elements: List<TextElement>, @Suppress("UNUSED_PARAMETER") currency: CurrencyInfo?): List<LineItem> {
        if (elements.size < 6) return emptyList()
        val items = mutableListOf<LineItem>()

        // Identify header and footer zones
        var headerEnd = -1
        var footerStart = elements.size

        for ((i, el) in elements.withIndex()) {
            val lower = el.text.lowercase()
            if (headerEnd < 0 && HEADER_KEYWORDS.count { lower.contains(it) } >= 2) {
                headerEnd = i
            }
        }
        for (i in elements.indices.reversed()) {
            val lower = elements[i].text.lowercase()
            if (FOOTER_KEYWORDS.any { lower.contains(it) }) {
                footerStart = i
                break
            }
        }

        if (headerEnd < 0) headerEnd = 0
        val itemZone = elements.subList(
            (headerEnd + 1).coerceAtMost(elements.size),
            footerStart.coerceAtMost(elements.size)
        )

        for (el in itemZone) {
            el.boundingBox ?: continue
            val text = el.text.trim()
            val textLower = text.lowercase()
            if (text.length < 4) continue  // Too short to be a real item

            // REJECT lines that are clearly not items
            if (LINE_ITEM_REJECT.any { textLower.contains(it) }) continue

            // Reject lines that are mostly digits (phone numbers, invoice numbers)
            val digitRatio = text.count { it.isDigit() }.toDouble() / text.length
            if (digitRatio > 0.7) continue

            // Try to extract a price from the right portion of the line
            val priceMatch = Regex("""(\d{1,3}(?:[,.]\d{2,3})*(?:[.,]\d{1,2}))\s*$""").find(text)
            val price = priceMatch?.let { normalizeAmount(it.groupValues[1]).toDoubleOrNull() }
            if (price == null || price < 1.0) continue  // Min price ₹1

            // Description is everything before the price
            var desc = text.substring(0, (priceMatch.range.first).coerceAtLeast(0)).trim()

            // Remove leading numbers/serial numbers like "1." or "01"
            desc = desc.replace(Regex("""^\d{1,3}[.)\s]+"""), "").trim()

            if (desc.length < 3) continue  // Description too short
            if (desc.matches(Regex("""[\d\s.,]+"""))) continue  // Only numbers

            // Must contain at least one letter
            if (!desc.any { it.isLetter() }) continue

            items.add(LineItem(
                description = desc.take(100),
                quantity = null,
                unitPrice = null,
                totalPrice = price
            ))
        }
        return items
    }

    // ─── RECEIPT METADATA EXTRACTION ────────────────────────────────────────

    fun extractReceiptMetadata(elements: List<TextElement>): ReceiptMetadata {
        val fullText = elements.joinToString("\n") { it.text }

        fun findPattern(pattern: Regex): String? =
            pattern.find(fullText)?.groupValues?.getOrNull(1)?.trim()

        val invoiceNumber = findPattern(Regex("""(?:Invoice|Inv|Bill)\s*(?:No|#|Number)?[:\s.\-]*([A-Za-z0-9\-/]{3,25})""", RegexOption.IGNORE_CASE))
        val receiptId = findPattern(Regex("""(?:Receipt|Rcpt)\s*(?:No|#|ID)?[:\s.\-]*([A-Za-z0-9\-/]{3,25})""", RegexOption.IGNORE_CASE))
        val orderNumber = findPattern(Regex("""(?:Order|Ord)\s*(?:No|#|ID)?[:\s.\-]*([A-Za-z0-9\-/]{3,25})""", RegexOption.IGNORE_CASE))
        val gstin = findPattern(Regex("""(?:GSTIN|GST\s*No|GST\s*IN)[:\s.\-]*(\d{2}[A-Z]{5}\d{4}[A-Z]\d[A-Z\d]{2})""", RegexOption.IGNORE_CASE))
        val vat = findPattern(Regex("""(?:VAT|TVA|USt)\s*(?:No|Nr|ID)?[:\s.\-]*([A-Z]{2}\d{8,12})""", RegexOption.IGNORE_CASE))
        val pan = findPattern(Regex("""(?:PAN)[:\s.\-]*([A-Z]{5}\d{4}[A-Z])""", RegexOption.IGNORE_CASE))
        val table = findPattern(Regex("""(?:Table|Tbl)\s*(?:No)?[:\s.\-#]*(\d{1,4})""", RegexOption.IGNORE_CASE))
        val server = findPattern(Regex("""(?:Server|Waiter|Staff)[:\s.\-]*([A-Za-z\s]{2,30})""", RegexOption.IGNORE_CASE))
        val cashier = findPattern(Regex("""(?:Cashier|Biller|Operator)[:\s.\-]*([A-Za-z\s]{2,30})""", RegexOption.IGNORE_CASE))
        val storeId = findPattern(Regex("""(?:Store|Branch|Outlet)\s*(?:ID|No|#)?[:\s.\-]*([A-Za-z0-9\-]{2,20})""", RegexOption.IGNORE_CASE))
        val terminalId = findPattern(Regex("""(?:Terminal|POS|TID)[:\s.\-]*([A-Za-z0-9]{3,20})""", RegexOption.IGNORE_CASE))

        return ReceiptMetadata(
            invoiceNumber = invoiceNumber,
            receiptId = receiptId,
            orderNumber = orderNumber,
            gstinNumber = gstin,
            vatNumber = vat,
            panNumber = pan,
            tableNumber = table,
            serverName = server,
            cashierName = cashier,
            storeId = storeId,
            terminalId = terminalId
        )
    }

    // ─── SUBTOTAL / DISCOUNT / TIP DETECTION ────────────────────────────────

    fun detectSubtotal(elements: List<TextElement>): Double? =
        findValueNearKeyword(elements, listOf("subtotal", "sub total", "sub-total"))

    fun detectDiscount(elements: List<TextElement>): Double? =
        findValueNearKeyword(elements, listOf("discount", "savings", "off", "coupon", "promo"))

    fun detectTip(elements: List<TextElement>): Double? =
        findValueNearKeyword(elements, listOf("tip", "gratuity", "service charge"))

    private fun findValueNearKeyword(elements: List<TextElement>, keywords: List<String>): Double? {
        for (el in elements) {
            val lower = el.text.lowercase()
            if (keywords.any { lower.contains(it) }) {
                val match = AMOUNT_REGEX.find(el.text)
                if (match != null) {
                    return normalizeAmount(match.groupValues[1].replace(" ", "")).toDoubleOrNull()
                }
                val adj = findAdjacentValue(el, elements, false)
                if (adj != null) {
                    val adjMatch = AMOUNT_REGEX.find(adj)
                    if (adjMatch != null) {
                        return normalizeAmount(adjMatch.groupValues[1].replace(" ", "")).toDoubleOrNull()
                    }
                }
            }
        }
        return null
    }

    // ─── HELPERS ────────────────────────────────────────────────────────────

    private fun getNearbyElements(center: TextElement, all: List<TextElement>, radiusPx: Int): List<TextElement> {
        val cbox = center.boundingBox ?: return emptyList()
        return all.filter { e ->
            val b = e.boundingBox ?: return@filter false
            abs(b.centerX() - cbox.centerX()) <= radiusPx &&
                abs(b.centerY() - cbox.centerY()) <= radiusPx &&
                e != center
        }
    }

    fun findAdjacentValue(labelEl: TextElement, elements: List<TextElement>, isDate: Boolean): String? {
        val labelBox = labelEl.boundingBox ?: return null
        val candidates = getNearbyElements(labelEl, elements, 500)

        // Priority 1: Same row, to the right of the label
        val sameRowRight = candidates.filter {
            val box = it.boundingBox ?: return@filter false
            val verticalOverlap = box.top < labelBox.bottom && box.bottom > labelBox.top
            verticalOverlap && box.left > labelBox.centerX()
        }.sortedBy { it.boundingBox?.left ?: Int.MAX_VALUE }

        for (cand in sameRowRight) {
            val parsed = if (isDate) tryParseToStandardDate(cand.text) else cand.text
            if (parsed != null && (isDate || cand.text.any { it.isDigit() })) return parsed
        }

        // Priority 2: Below the label (next line)
        val below = candidates.filter {
            val box = it.boundingBox ?: return@filter false
            box.top >= labelBox.bottom - 20 &&
                box.top <= labelBox.bottom + 100 &&
                box.left >= labelBox.left - 150
        }.sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }

        for (cand in below) {
            val parsed = if (isDate) tryParseToStandardDate(cand.text) else cand.text
            if (parsed != null && (isDate || cand.text.any { it.isDigit() })) return parsed
        }

        return null
    }
}
