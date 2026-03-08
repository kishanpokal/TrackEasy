package com.kishan.trackeasy.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class TextElement(
        val text: String,
        val boundingBox: Rect?,
        val cornerPoints: Array<Point>?,
        val recognizedLanguage: String?,
        val confidence: Float
)

object ReceiptOcrProcessor {

    suspend fun loadBitmapFromUriSafely(context: Context, uri: Uri): Bitmap? =
            withContext(Dispatchers.IO) {
                try {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    }

                    // Set max dimension for processing without memory exhaustion
                    val maxDim = 2400
                    val sample = calculateInSampleSize(options, maxDim, maxDim)
                    val options2 =
                            BitmapFactory.Options().apply {
                                inSampleSize = sample
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                            }
                    var bmp: Bitmap? = null
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        bmp = BitmapFactory.decodeStream(stream, null, options2)
                    }

                    bmp?.let { unrotatedBmp ->
                        try {
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                val exif = ExifInterface(stream)
                                val orientation =
                                        exif.getAttributeInt(
                                                ExifInterface.TAG_ORIENTATION,
                                                ExifInterface.ORIENTATION_NORMAL
                                        )
                                val rotate =
                                        when (orientation) {
                                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                                            else -> 0
                                        }
                                if (rotate != 0) {
                                    val matrix = Matrix().apply { postRotate(rotate.toFloat()) }
                                    val rotated =
                                            Bitmap.createBitmap(
                                                    unrotatedBmp,
                                                    0,
                                                    0,
                                                    unrotatedBmp.width,
                                                    unrotatedBmp.height,
                                                    matrix,
                                                    true
                                            )
                                    unrotatedBmp.recycle()
                                    return@withContext rotated
                                }
                            }
                        } catch (ex: Exception) {
                            Log.w("ReceiptOcrProcessor", "Rotation failed: ${ex.message}")
                        }
                    }
                    return@withContext bmp
                } catch (e: Exception) {
                    Log.e("ReceiptOcrProcessor", "Error loading bitmap from URI", e)
                    return@withContext null
                }
            }

    private fun calculateInSampleSize(
            options: BitmapFactory.Options,
            reqWidth: Int,
            reqHeight: Int
    ): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight &&
                    (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    suspend fun runTextRecognitionWithLayout(context: Context, uri: Uri): List<TextElement> =
            withContext(Dispatchers.IO) {
                val bmp = loadBitmapFromUriSafely(context, uri) ?: return@withContext emptyList()

                // Apply advanced pre-processing: Grayscale + High Contrast for better text clarity
                val processed =
                        try {
                            preprocessBitmapForOCR(bmp)
                        } catch (e: Exception) {
                            Log.w("ReceiptOcrProcessor", "Preprocessing failed: ${e.message}")
                            bmp
                        }

                val image = InputImage.fromBitmap(processed, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                return@withContext try {
                    val result = recognizer.process(image).await()
                    val elements = mutableListOf<TextElement>()

                    // Using lines as elements for better horizontal context
                    for (block in result.textBlocks) {
                        for (line in block.lines) {
                            val conf =
                                    line.elements.mapNotNull { it.confidence }.average().toFloat()
                            val finalConf = if (conf.isNaN()) 0.5f else conf

                            elements.add(
                                    TextElement(
                                            text = line.text,
                                            boundingBox = line.boundingBox,
                                            cornerPoints = line.cornerPoints,
                                            recognizedLanguage = line.recognizedLanguage,
                                            confidence = finalConf
                                    )
                            )
                        }
                    }
                    Log.d("ReceiptOcrProcessor", "Found ${elements.size} text elements")
                    elements
                } catch (e: Exception) {
                    Log.e("ReceiptOcrProcessor", "ML Kit extraction failed: ${e.message}", e)
                    emptyList()
                } finally {
                    if (processed != bmp) processed.recycle()
                    bmp.recycle()
                }
            }

    private fun preprocessBitmapForOCR(original: Bitmap): Bitmap {
        var bmp = original
        if (bmp.width > 2200) {
            val ratio = 2200f / bmp.width
            val scaled = Bitmap.createScaledBitmap(bmp, 2200, (bmp.height * ratio).toInt(), true)
            if (scaled != bmp) {
                bmp.recycle()
                bmp = scaled
            }
        }

        // Convert to grayscale
        val gray = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvasGray = Canvas(gray)
        val paintGray =
                Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                }
        canvasGray.drawBitmap(bmp, 0f, 0f, paintGray)

        // Apply high contrast curve to binarize text
        val enhanced = Bitmap.createBitmap(gray.width, gray.height, Bitmap.Config.ARGB_8888)
        val canvasEnhanced = Canvas(enhanced)
        val contrastMatrix =
                ColorMatrix(
                        floatArrayOf(
                                1.5f,
                                0f,
                                0f,
                                0f,
                                -30f,
                                0f,
                                1.5f,
                                0f,
                                0f,
                                -30f,
                                0f,
                                0f,
                                1.5f,
                                0f,
                                -30f,
                                0f,
                                0f,
                                0f,
                                1f,
                                0f
                        )
                )
        val paintEnhanced = Paint().apply { colorFilter = ColorMatrixColorFilter(contrastMatrix) }
        canvasEnhanced.drawBitmap(gray, 0f, 0f, paintEnhanced)

        gray.recycle()
        return enhanced
    }

    private fun getNearbyElements(
            center: TextElement,
            all: List<TextElement>,
            radiusPx: Int
    ): List<TextElement> {
        val cbox = center.boundingBox ?: return emptyList()
        val cx = cbox.centerX()
        val cy = cbox.centerY()
        return all.filter { e ->
            val b = e.boundingBox ?: return@filter false
            kotlin.math.abs(b.centerX() - cx) <= radiusPx &&
                    kotlin.math.abs(b.centerY() - cy) <= radiusPx &&
                    e != center
        }
    }

    private fun findAdjacentValue(
            labelEl: TextElement,
            elements: List<TextElement>,
            isDate: Boolean = false
    ): String? {
        val candidates = getNearbyElements(labelEl, elements, 300)

        // Prefer elements on the same line or slightly below
        val belowCand =
                candidates.firstOrNull {
                    val box = it.boundingBox
                    box != null &&
                            box.top >= labelEl.boundingBox!!.top - 40 &&
                            box.top <= labelEl.boundingBox!!.bottom + 80 &&
                            box.left >= labelEl.boundingBox!!.left - 100
                }

        if (belowCand != null) {
            val parsed = if (isDate) tryParseToStandardDate(belowCand.text) else belowCand.text
            if (parsed != null) return parsed
        }
        return null
    }

    fun detectBestAmountWithLayout(elements: List<TextElement>): Pair<String, Double>? {
        if (elements.isEmpty()) return null

        val FINAL_TOTAL_KEYWORDS =
                listOf(
                        "total",
                        "grand total",
                        "net payable",
                        "amount due",
                        "amount payable",
                        "balance due",
                        "to pay",
                        "paid amount",
                        "final amount",
                        "amt pd",
                        "net amount",
                        "total amt"
                )
        val REJECT_KEYWORDS =
                listOf(
                        "qty",
                        "quantity",
                        "gst",
                        "cgst",
                        "sgst",
                        "igst",
                        "tax",
                        "discount",
                        "invoice",
                        "bill no",
                        "order no",
                        "rate",
                        "price",
                        "each",
                        "change",
                        "cash tendered",
                        "subtotal"
                )

        // Regex to capture standard decimal amounts and Indian formatted amounts (e.g. 1,00,000.00)
        val amountRegex =
                Regex(
                        """(?:₹|rs\.?|inr|\$|€|£|aed|sar|sgd)?\s*([0-9]{1,3}(?:[, ][0-9]{2,3})*(?:\.[0-9]{2,3})?)""",
                        RegexOption.IGNORE_CASE
                )

        data class Candidate(val value: Double, val score: Double, val text: String)
        val candidates = mutableListOf<Candidate>()

        val maxBottom = elements.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: return null
        val bottomZone = maxBottom * 0.55 // The lower half of the receipt

        for (el in elements) {
            val text = el.text.lowercase()
            val box = el.boundingBox ?: continue

            // Skip rows indicating subtotals or individual item taxes
            if (REJECT_KEYWORDS.any { text.contains(it) }) continue
            if (text.count { it.isDigit() } <= 1) continue

            val matches = amountRegex.findAll(el.text)
            for (match in matches) {
                val raw = match.groupValues[1].replace(",", "").replace(" ", "")
                val value = raw.toDoubleOrNull() ?: continue

                // Typical receipt bounds
                if (value < 0.5 || value > 5_000_000) continue

                var score = 0.0
                score += el.confidence * 200

                // Massive boost for amounts at the bottom of the bill
                if (box.bottom >= bottomZone) score += 800 else score -= 100

                // Penalize very small amounts which are often taxes (e.g., 5.02)
                if (value < 10.0) score -= 500

                // Larger font size is a strong indicator of the "Grand Total"
                score += box.height() * 3

                // Word context boosts
                FINAL_TOTAL_KEYWORDS.forEach { if (text.contains(it)) score += 1000 }
                if (raw.contains(".")) score += 200

                candidates.add(Candidate(value = value, score = score, text = el.text))
            }
        }

        // Pass 2: Search for adjacent value when a label is standalone on a line
        for (el in elements) {
            if (FINAL_TOTAL_KEYWORDS.any { el.text.lowercase().contains(it) }) {
                val adj = findAdjacentValue(el, elements, false)
                if (adj != null) {
                    val match = amountRegex.find(adj)
                    if (match != null) {
                        val v =
                                match.groupValues[1]
                                        .replace(",", "")
                                        .replace(" ", "")
                                        .toDoubleOrNull()
                        if (v != null && v > 0) {
                            candidates.add(Candidate(value = v, score = 2500.0, text = adj))
                        }
                    }
                }
            }
        }

        if (candidates.isEmpty()) return null
        // Pick the top candidate based on score, but if scores are close, prefer the larger amount
        val best =
                candidates.maxWithOrNull(compareBy<Candidate> { it.score }.thenBy { it.value })
                        ?: return null
        val formatted = String.format(Locale.getDefault(), "%.2f", best.value)
        return Pair(formatted, best.score)
    }

    fun detectBestDate(elements: List<TextElement>): String? {
        val dateKeywords =
                listOf("date", "dated", "invoice date", "bill date", "receipt date", "txn date")

        // Comprehensive Date Patterns
        val datePatterns =
                listOf(
                        Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b"""), // 12-05-2023 or 12/05/23
                        Regex("""\b\d{4}[/-]\d{1,2}[/-]\d{1,2}\b"""), // 2023-05-12
                        Regex(
                                """\b\d{1,2}\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{2,4}\b""",
                                RegexOption.IGNORE_CASE
                        ),
                        Regex("""\b\d{1,2}\.\d{1,2}\.\d{2,4}\b""") // 12.05.2023
                )

        // 1. Look adjacent to explicit Date labels
        for (el in elements) {
            if (dateKeywords.any { el.text.lowercase().contains(it) }) {
                val adjacent = findAdjacentValue(el, elements, isDate = true)
                if (adjacent != null && isReasonableDate(adjacent)) return adjacent
            }
        }

        // 2. Scan the full text combined as a fallback
        val fullText = elements.joinToString(" ") { it.text }
        for (pattern in datePatterns) {
            val matches = pattern.findAll(fullText)
            for (match in matches) {
                val parsed = tryParseToStandardDate(match.value)
                if (parsed != null && isReasonableDate(parsed)) return parsed
            }
        }
        return null
    }

    fun detectBestTime(elements: List<TextElement>): String? {
        val timePatterns =
                listOf(
                        Regex(
                                """\b(0?[1-9]|1[0-2]):([0-5]\d)\s*(AM|PM|a\.m\.|p\.m\.)\b""",
                                RegexOption.IGNORE_CASE
                        ),
                        Regex("""\b([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?\b"""),
                        Regex(
                                """\b([01]?\d|2[0-3])[.:]([0-5]\d)\s*(AM|PM)?\b""",
                                RegexOption.IGNORE_CASE
                        )
                )

        val fullText = elements.joinToString(" ") { it.text }
        for (pattern in timePatterns) {
            val match = pattern.find(fullText) ?: continue
            val parsed = tryParseToStandardTime(match.value)
            if (parsed != null) return parsed
        }
        return null
    }

    fun detectVendorName(elements: List<TextElement>): String? {
        val rejectWords =
                listOf(
                        "invoice",
                        "receipt",
                        "tax",
                        "gst",
                        "bill",
                        "cash",
                        "total",
                        "welcome",
                        "store",
                        "duplicate",
                        "original"
                )

        val topCandidates =
                elements
                        .filter {
                            it.confidence >= 0.5f &&
                                    it.boundingBox != null &&
                                    it.boundingBox.top < 850 && // Vendor is usually at the very top
                                    it.text.length >= 3 &&
                                    !it.text.matches(
                                            Regex("""[\d\W]+""")
                                    ) && // Exclude purely non-alphanumeric/numeric strings like
                                    // Phone Numbers
                                    rejectWords.none { r -> it.text.lowercase().contains(r) }
                        }
                        .sortedBy { it.boundingBox!!.top }

        if (topCandidates.isEmpty()) return null

        val first = topCandidates.first().text.trim()
        val second = topCandidates.getOrNull(1)?.text?.trim()

        // If the second line is very close to the first, combine them for a full vendor name
        return if (second != null &&
                        topCandidates[1].boundingBox!!.top <
                                topCandidates[0].boundingBox!!.bottom + 80
        ) {
            "$first $second".take(100)
        } else {
            first.take(100)
        }
    }

    fun detectBestCategory(vendor: String?, fullText: String): String {
        val textLower = fullText.lowercase() + " " + (vendor?.lowercase() ?: "")

        // Extended Category matching tailored for top global and Indian apps/services
        val categoryMap =
                mapOf(
                        "Food" to
                                listOf(
                                        "restaurant",
                                        "cafe",
                                        "pizza",
                                        "burger",
                                        "zomato",
                                        "swiggy",
                                        "mcdonalds",
                                        "kfc",
                                        "starbucks",
                                        "dominos",
                                        "subway",
                                        "grocery",
                                        "supermarket",
                                        "blinkit",
                                        "zepto",
                                        "instacart",
                                        "food",
                                        "dining",
                                        "bakery",
                                        "kitchen",
                                        "biryani"
                                ),
                        "Transport" to
                                listOf(
                                        "uber",
                                        "ola",
                                        "taxi",
                                        "bus",
                                        "metro",
                                        "fuel",
                                        "petrol",
                                        "diesel",
                                        "fastag",
                                        "flight",
                                        "parking",
                                        "toll",
                                        "irctc",
                                        "railway",
                                        "airline",
                                        "indigo",
                                        "airasia",
                                        "make my trip",
                                        "mmt",
                                        "makemytrip",
                                        "rapido"
                                ),
                        "Shopping" to
                                listOf(
                                        "amazon",
                                        "flipkart",
                                        "mall",
                                        "store",
                                        "shopping",
                                        "dmart",
                                        "reliance",
                                        "walmart",
                                        "target",
                                        "clothing",
                                        "electronics",
                                        "myntra",
                                        "ajio",
                                        "nykaa",
                                        "croma",
                                        "shopee",
                                        "lifestyle",
                                        "max fashion"
                                ),
                        "Entertainment" to
                                listOf(
                                        "movie",
                                        "cinema",
                                        "pvr",
                                        "inox",
                                        "netflix",
                                        "spotify",
                                        "ticket",
                                        "concert",
                                        "theatre",
                                        "gaming",
                                        "prime",
                                        "hotstar",
                                        "bookmyshow",
                                        "amusement",
                                        "park"
                                ),
                        "Bills" to
                                listOf(
                                        "electricity",
                                        "water",
                                        "recharge",
                                        "internet",
                                        "utility",
                                        "phone",
                                        "mobile",
                                        "broadband",
                                        "gas",
                                        "rent",
                                        "subscription",
                                        "airtel",
                                        "jio",
                                        "vi",
                                        "bsnl",
                                        "bescom",
                                        "act fibernet",
                                        "tata sky"
                                ),
                        "Health" to
                                listOf(
                                        "hospital",
                                        "clinic",
                                        "pharmacy",
                                        "medicine",
                                        "doctor",
                                        "medical",
                                        "healthcare",
                                        "insurance",
                                        "gym",
                                        "fitness",
                                        "apollo",
                                        "netmeds",
                                        "pharmeasy",
                                        "1mg",
                                        "healthkart"
                                ),
                        "Education" to
                                listOf(
                                        "school",
                                        "college",
                                        "fees",
                                        "course",
                                        "tuition",
                                        "books",
                                        "stationery",
                                        "education",
                                        "udemy",
                                        "coursera",
                                        "byjus",
                                        "unacademy",
                                        "upgrad"
                                )
                )

        var best = "Other"
        var maxScore = 0.0

        for ((cat, keywords) in categoryMap) {
            var score = 0.0
            for (kw in keywords) {
                if (vendor != null && vendor.lowercase().contains(kw))
                        score += 60.0 // Strong boost if present in Vendor Name
                if (textLower.contains(kw)) score += 15.0
            }
            if (score > maxScore) {
                maxScore = score
                best = cat
            }
        }
        return if (maxScore > 0) best else "Other"
    }

    fun tryParseToStandardDate(raw: String): String? {
        val cleaned = raw.replace(Regex("[,]"), " ").trim()
        val formats =
                listOf(
                        "dd/MM/yyyy",
                        "d/M/yyyy",
                        "dd-MM-yyyy",
                        "d-M-yyyy",
                        "dd MMM yyyy",
                        "d MMM yyyy",
                        "yyyy-MM-dd",
                        "yyyy/MM/dd",
                        "dd MMMM yyyy",
                        "dd.MM.yyyy",
                        "MM/dd/yyyy",
                        "MMM dd yyyy",
                        "dd/MM/yy",
                        "dd-MM-yy",
                        "dd-MMM-yyyy",
                        "dd-MMM-yy",
                        "MMM d yyyy"
                )
        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH).apply { isLenient = false }
                val dt = sdf.parse(cleaned) ?: continue
                return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(dt)
            } catch (_: Exception) {}
        }
        return null
    }

    fun tryParseToStandardTime(raw: String): String? {
        val normalized =
                raw.replace(".", ":")
                        .toLowerCase()
                        .replace("am", " am")
                        .replace("pm", " pm")
                        .replace(Regex("\\s+"), " ")
                        .trim()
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

    fun isReasonableDate(dateStr: String): Boolean {
        try {
            val format = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val date = format.parse(dateStr) ?: return false
            val calNow = Calendar.getInstance()
            val twoYearsAgo = Calendar.getInstance().apply { add(Calendar.YEAR, -2) }.time
            val oneMonthFuture = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }.time
            return date.after(twoYearsAgo) && date.before(oneMonthFuture)
        } catch (e: Exception) {
            return false
        }
    }
}
