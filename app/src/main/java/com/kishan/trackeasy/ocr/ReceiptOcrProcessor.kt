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
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class TextElement(
    val text: String,
    val boundingBox: Rect?,
    val cornerPoints: Array<Point>?,
    val recognizedLanguage: String?,
    val confidence: Float,
    val script: String = "latin"  // "latin", "cjk", "devanagari", "korean", "arabic", "thai", "unknown"
)

object ReceiptOcrProcessor {

    private const val TAG = "ReceiptOcrProcessor"

    // ─── PUBLIC ENTRY POINT ─────────────────────────────────────────────────

    suspend fun parseReceipt(
        context: Context,
        uri: Uri,
        customCategories: List<String> = emptyList()
    ): ParsedReceipt =
        withContext(Dispatchers.IO) {
            val warnings = mutableListOf<String>()
            val elements: List<TextElement>
            val detectedScript: String

            try {
                // Step 1: Run multi-script OCR with timeout
                val ocrResult = withTimeoutOrNull(20_000L) {
                    runMultiScriptOcr(context, uri)
                }

                if (ocrResult == null || ocrResult.first.isEmpty()) {
                    warnings.add("OCR produced no text. Image may be blurry or empty.")
                    return@withContext ParsedReceipt(
                        overallConfidence = 0f,
                        parsingWarnings = warnings
                    )
                }

                elements = ocrResult.first
                detectedScript = ocrResult.second
            } catch (e: Exception) {
                Log.e(TAG, "OCR failed: ${e.message}", e)
                return@withContext ParsedReceipt(
                    overallConfidence = 0f,
                    parsingWarnings = listOf("OCR failed: ${e.message}")
                )
            }

            // Step 2: Extract all fields using GlobalDetectors
            val fullText = elements.joinToString("\n") { it.text }
            val rawText = fullText
            val imageHeight = elements.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 1000

            val currency = GlobalDetectors.detectCurrency(elements, fullText)
            val amountResult = GlobalDetectors.detectBestAmountWithLayout(elements, detectedScript)
            val date = GlobalDetectors.detectBestDate(elements)
            val time = GlobalDetectors.detectBestTime(elements)
            val vendor = GlobalDetectors.detectVendorName(elements, imageHeight)
            val lineItems = GlobalDetectors.extractLineItems(elements, currency)
            val taxBreakdown = GlobalDetectors.extractTaxBreakdown(elements)
            val paymentMethod = GlobalDetectors.detectPaymentMethod(elements)
            val metadata = GlobalDetectors.extractReceiptMetadata(elements)
            val subtotal = GlobalDetectors.detectSubtotal(elements)
            val discount = GlobalDetectors.detectDiscount(elements)
            val tip = GlobalDetectors.detectTip(elements)
            val categoryMatch = GlobalDetectors.detectBestCategory(vendor, fullText, lineItems, currency, customCategories)

            // Step 3: Compute overall confidence
            val avgConfidence = elements.map { it.confidence }.average().toFloat().let {
                if (it.isNaN()) 0f else it
            }
            var confidenceScore = avgConfidence
            if (amountResult != null) confidenceScore += 0.1f
            if (date != null) confidenceScore += 0.05f
            if (vendor != null) confidenceScore += 0.05f
            if (lineItems.isNotEmpty()) confidenceScore += 0.05f
            confidenceScore = confidenceScore.coerceIn(0f, 1f)

            // Warnings
            if (amountResult == null) warnings.add("Could not detect total amount")
            if (date == null) warnings.add("Could not detect date")
            if (vendor == null) warnings.add("Could not detect vendor name")
            if (elements.size < 5) warnings.add("Very few text elements detected — image may be low quality")

            // Detect language from elements
            val detectedLanguage = elements
                .mapNotNull { it.recognizedLanguage }
                .filter { it.isNotBlank() && it != "und" }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }?.key ?: "en"

            ParsedReceipt(
                vendor = vendor,
                amount = amountResult?.first?.replace(",", "")?.toDoubleOrNull(),
                currency = currency,
                date = date,
                time = time,
                category = categoryMatch.category,
                subCategory = categoryMatch.subCategory,
                lineItems = lineItems,
                taxBreakdown = taxBreakdown,
                subtotal = subtotal,
                discount = discount,
                tip = tip,
                paymentMethod = paymentMethod,
                metadata = metadata,
                overallConfidence = confidenceScore,
                detectedScript = detectedScript,
                detectedLanguage = detectedLanguage,
                parsingWarnings = warnings,
                rawText = rawText
            )
        }

    // ─── MULTI-SCRIPT OCR PIPELINE ──────────────────────────────────────────

    private suspend fun runMultiScriptOcr(context: Context, uri: Uri): Pair<List<TextElement>, String> =
        coroutineScope {
            val bmp = loadBitmapFromUriSafely(context, uri) ?: return@coroutineScope Pair(emptyList(), "latin")
            val processed = try { preprocessBitmapForOCR(bmp) } catch (e: Exception) {
                Log.w(TAG, "Preprocessing failed: ${e.message}"); bmp
            }

            val image = InputImage.fromBitmap(processed, 0)

            // Step 1: Default to Devanagari recognizer as primary (supports English + Hindi + Rupee symbol natively)
            val primaryRecognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            val primaryElements = runRecognizer(primaryRecognizer, image, "devanagari")

            // Step 2: Analyze script distribution
            val dominantScript = detectDominantScript(primaryElements, processed)

            val finalElements = if (dominantScript != "latin" && dominantScript != "devanagari" && primaryElements.size > 2) {
                // Step 3: Run specialized recognizer for non-Latin/non-Devanagari
                val specializedRecognizer = getRecognizerForScript(dominantScript)
                if (specializedRecognizer != null) {
                    val specializedElements = runRecognizer(specializedRecognizer, image, dominantScript)
                    mergeResults(primaryElements, specializedElements)
                } else {
                    primaryElements
                }
            } else {
                primaryElements
            }

            // Cleanup
            if (processed != bmp) processed.recycle()
            bmp.recycle()

            Pair(finalElements, dominantScript)
        }

    private suspend fun runRecognizer(
        recognizer: TextRecognizer,
        image: InputImage,
        scriptTag: String
    ): List<TextElement> {
        return try {
            val result = recognizer.process(image).await()
            val elements = mutableListOf<TextElement>()
            for (block in result.textBlocks) {
                for (line in block.lines) {
                    val conf = line.elements.mapNotNull { it.confidence }.average().toFloat()
                    elements.add(TextElement(
                        text = line.text,
                        boundingBox = line.boundingBox,
                        cornerPoints = line.cornerPoints,
                        recognizedLanguage = line.recognizedLanguage,
                        confidence = if (conf.isNaN()) 0.5f else conf,
                        script = scriptTag
                    ))
                }
            }
            Log.d(TAG, "[$scriptTag] Found ${elements.size} elements")
            elements
        } catch (e: Exception) {
            Log.e(TAG, "[$scriptTag] Recognizer failed: ${e.message}", e)
            emptyList()
        }
    }

    private fun getRecognizerForScript(script: String): TextRecognizer? = when (script) {
        "cjk_chinese" -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        "cjk_japanese" -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        "korean" -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        "devanagari" -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        else -> null
    }

    /** Detect which script family dominates the recognized text */
    private fun detectDominantScript(elements: List<TextElement>, @Suppress("UNUSED_PARAMETER") bmp: Bitmap): String {
        val allText = elements.joinToString("") { it.text }
        if (allText.isEmpty()) return "latin"

        var cjkCount = 0; var devanagariCount = 0; var arabicCount = 0
        var thaiCount = 0; var koreanCount = 0; var latinCount = 0

        for (ch in allText) {
            when {
                ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF -> cjkCount++
                ch.code in 0x3040..0x309F || ch.code in 0x30A0..0x30FF -> cjkCount++ // Hiragana/Katakana
                ch.code in 0x0900..0x097F -> devanagariCount++
                ch.code in 0x0600..0x06FF || ch.code in 0x0750..0x077F -> arabicCount++
                ch.code in 0x0E00..0x0E7F -> thaiCount++
                ch.code in 0xAC00..0xD7AF || ch.code in 0x1100..0x11FF -> koreanCount++
                ch.isLetter() -> latinCount++
            }
        }

        val total = (cjkCount + devanagariCount + arabicCount + thaiCount + koreanCount + latinCount)
            .coerceAtLeast(1)

        // Need >15% non-Latin to trigger specialized recognizer
        val threshold = total * 0.15

        return when {
            koreanCount > threshold -> "korean"
            cjkCount > threshold -> {
                // Differentiate Chinese vs Japanese by presence of kana
                val kanaCount = allText.count { it.code in 0x3040..0x309F || it.code in 0x30A0..0x30FF }
                if (kanaCount > cjkCount * 0.1) "cjk_japanese" else "cjk_chinese"
            }
            devanagariCount > threshold -> "devanagari"
            arabicCount > threshold -> "arabic"
            thaiCount > threshold -> "thai"
            else -> "latin"
        }
    }

    /** Merge Latin + specialized results, de-duplicating by bounding box overlap */
    private fun mergeResults(
        primary: List<TextElement>,
        secondary: List<TextElement>
    ): List<TextElement> {
        val merged = primary.toMutableList()
        for (sec in secondary) {
            val secBox = sec.boundingBox ?: continue
            val overlap = primary.any { prim ->
                val primBox = prim.boundingBox ?: return@any false
                boxOverlapRatio(primBox, secBox) > 0.5
            }
            if (!overlap) {
                merged.add(sec)
            } else {
                // Replace primary with secondary if secondary has higher confidence
                val matchIdx = merged.indexOfFirst { prim ->
                    val primBox = prim.boundingBox ?: return@indexOfFirst false
                    boxOverlapRatio(primBox, secBox) > 0.5
                }
                if (matchIdx >= 0 && sec.confidence > merged[matchIdx].confidence) {
                    merged[matchIdx] = sec
                }
            }
        }
        return merged.sortedBy { it.boundingBox?.top ?: 0 }
    }

    private fun boxOverlapRatio(a: Rect, b: Rect): Float {
        val overlapLeft = maxOf(a.left, b.left)
        val overlapTop = maxOf(a.top, b.top)
        val overlapRight = minOf(a.right, b.right)
        val overlapBottom = minOf(a.bottom, b.bottom)
        if (overlapRight <= overlapLeft || overlapBottom <= overlapTop) return 0f
        val overlapArea = (overlapRight - overlapLeft).toLong() * (overlapBottom - overlapTop)
        val areaA = a.width().toLong() * a.height()
        val areaB = b.width().toLong() * b.height()
        val minArea = minOf(areaA, areaB).coerceAtLeast(1)
        return overlapArea.toFloat() / minArea
    }

    // ─── IMAGE PREPROCESSING ────────────────────────────────────────────────

    private fun preprocessBitmapForOCR(original: Bitmap): Bitmap {
        var bmp = original

        // 1. Downscale if too large (memory safety)
        if (bmp.width > 2400 || bmp.height > 2400) {
            val scale = 2400f / maxOf(bmp.width, bmp.height)
            val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
            if (scaled != bmp) bmp = scaled
        }

        // 2. Upscale if too small (improve OCR on small images)
        if (bmp.width < 800 && bmp.height < 800) {
            val scale = 2f
            val upscaled = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
            if (upscaled != bmp) bmp = upscaled
        }

        // 3. Contrast enhancement using ColorMatrix (lightweight CLAHE alternative)
        val enhanced = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(enhanced)
        val paint = Paint()

        // Boost contrast: scale=1.3, translate=-40 shifts midtones
        val contrastMatrix = ColorMatrix(floatArrayOf(
            1.3f, 0f,   0f,   0f, -40f,
            0f,   1.3f, 0f,   0f, -40f,
            0f,   0f,   1.3f, 0f, -40f,
            0f,   0f,   0f,   1f,  0f
        ))

        // Also slightly increase saturation to make text pop
        val satMatrix = ColorMatrix()
        satMatrix.setSaturation(0.2f) // Reduce saturation (makes text clearer)

        contrastMatrix.preConcat(satMatrix)
        paint.colorFilter = ColorMatrixColorFilter(contrastMatrix)
        canvas.drawBitmap(bmp, 0f, 0f, paint)

        return enhanced
    }

    // ─── BITMAP LOADING ─────────────────────────────────────────────────────

    suspend fun loadBitmapFromUriSafely(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }

                val maxDim = 2400
                val sample = calculateInSampleSize(options, maxDim, maxDim)
                val options2 = BitmapFactory.Options().apply {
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
                            val orientation = exif.getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                            val rotate = when (orientation) {
                                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                                else -> 0
                            }
                            if (rotate != 0) {
                                val matrix = Matrix().apply { postRotate(rotate.toFloat()) }
                                val rotated = Bitmap.createBitmap(
                                    unrotatedBmp, 0, 0,
                                    unrotatedBmp.width, unrotatedBmp.height,
                                    matrix, true
                                )
                                unrotatedBmp.recycle()
                                return@withContext rotated
                            }
                        }
                    } catch (ex: Exception) {
                        Log.w(TAG, "Rotation failed: ${ex.message}")
                    }
                }
                return@withContext bmp
            } catch (e: Exception) {
                Log.e(TAG, "Error loading bitmap from URI", e)
                return@withContext null
            }
        }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    // ─── BACKWARD COMPATIBILITY (keep old public API working) ───────────────

    suspend fun runTextRecognitionWithLayout(context: Context, uri: Uri): List<TextElement> {
        val result = runMultiScriptOcr(context, uri)
        return result.first
    }

    fun detectBestAmountWithLayout(elements: List<TextElement>): Pair<String, Double>? =
        GlobalDetectors.detectBestAmountWithLayout(elements)

    fun detectBestDate(elements: List<TextElement>): String? =
        GlobalDetectors.detectBestDate(elements)

    fun detectBestTime(elements: List<TextElement>): String? =
        GlobalDetectors.detectBestTime(elements)

    fun detectVendorName(elements: List<TextElement>): String? {
        val imageHeight = elements.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 1000
        return GlobalDetectors.detectVendorName(elements, imageHeight)
    }

    fun detectBestCategory(vendor: String?, fullText: String, customCategories: List<String> = emptyList()): String =
        GlobalDetectors.detectBestCategory(vendor, fullText, customCategories = customCategories).category

    fun tryParseToStandardDate(raw: String): String? =
        GlobalDetectors.tryParseToStandardDate(raw)

    fun tryParseToStandardTime(raw: String): String? =
        GlobalDetectors.tryParseToStandardTime(raw)

    fun isReasonableDate(dateStr: String): Boolean =
        GlobalDetectors.isReasonableDate(dateStr)
}
