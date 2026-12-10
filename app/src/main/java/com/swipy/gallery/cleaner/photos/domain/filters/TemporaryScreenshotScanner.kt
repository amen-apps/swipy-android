package com.swipy.gallery.cleaner.photos.domain.filters

import android.content.ContentResolver
import android.content.Context
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.swipy.gallery.cleaner.photos.domain.filters.OfflineAiImageUtils.awaitResult
import com.swipy.gallery.cleaner.photos.model.AiScanProgress
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SmartFilterTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 100% offline on-device ML Kit Text Recognition scanner that identifies temporary or
 * expiring screenshots (OTPs, payment/transfer receipts, maps/tracking, shopping lists,
 * or short transient chat captures), ranks matched captures first, and retains remaining
 * candidate screenshots as a populated quick-review queue.
 */
class TemporaryScreenshotScanner(
    context: Context,
    private val cache: AiScanCache
) {

    private val contentResolver: ContentResolver = context.contentResolver

    suspend fun findTemporaryScreenshots(
        screenshots: List<PhotoItem>,
        forceRescan: Boolean = false,
        onProgress: (AiScanProgress) -> Unit = {}
    ): List<PhotoItem> = withContext(Dispatchers.IO) {
        if (screenshots.isEmpty()) {
            Log.d(TAG, "No candidate screenshots/images provided to TemporaryScreenshotScanner")
            onProgress(AiScanProgress(0, 0))
            return@withContext emptyList()
        }

        if (forceRescan) {
            cache.clearScreenshotsCache()
        }

        val total = screenshots.size
        val matchedResults = mutableListOf<PhotoItem>()
        val fallbackCandidates = mutableListOf<PhotoItem>()
        val uncached = mutableListOf<PhotoItem>()

        for (photo in screenshots) {
            ensureActive()
            val cached = cache.getScreenshotAnalysis(photo)
            if (cached != null) {
                val tag = cached.tag
                if (tag != null && tag != SmartFilterTag.TEMP_SCREENSHOT_CANDIDATE) {
                    matchedResults.add(photo.copy(smartTag = tag))
                } else {
                    fallbackCandidates.add(photo.copy(smartTag = SmartFilterTag.TEMP_SCREENSHOT_CANDIDATE))
                }
            } else {
                uncached.add(photo)
            }
        }

        var processed = total - uncached.size
        onProgress(AiScanProgress(processed, total))

        if (uncached.isNotEmpty()) {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val newCacheEntries = HashMap<Long, CachedScreenshotAnalysis>()

            try {
                for (photo in uncached) {
                    ensureActive()
                    val sample = OfflineAiImageUtils.decodeSampledBitmap(
                        contentResolver = contentResolver,
                        uri = photo.uri,
                        maxDimension = 1024
                    )

                    val detectedTag = if (sample != null) {
                        try {
                            val image = InputImage.fromBitmap(sample.bitmap, sample.rotationDegrees)
                            val visionText = recognizer.process(image).awaitResult()
                            classifyTemporaryScreenshotText(
                                rawText = visionText.text,
                                displayName = photo.displayName
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "OCR failed for ${photo.displayName}: ${e.message}")
                            null
                        } finally {
                            sample.bitmap.recycle()
                        }
                    } else {
                        Log.w(TAG, "Bitmap decode returned null for ${photo.displayName}")
                        classifyFilenameHint(photo.displayName)
                    }

                    val resolvedTag = detectedTag ?: SmartFilterTag.TEMP_SCREENSHOT_CANDIDATE
                    newCacheEntries[photo.id] = CachedScreenshotAnalysis(
                        dateModifiedSeconds = photo.dateModifiedSeconds,
                        sizeBytes = photo.sizeBytes,
                        tag = resolvedTag
                    )

                    if (resolvedTag != SmartFilterTag.TEMP_SCREENSHOT_CANDIDATE) {
                        matchedResults.add(photo.copy(smartTag = resolvedTag))
                    } else {
                        fallbackCandidates.add(photo.copy(smartTag = SmartFilterTag.TEMP_SCREENSHOT_CANDIDATE))
                    }

                    processed++
                    if (processed % 3 == 0 || processed == total) {
                        onProgress(AiScanProgress(processed, total))
                    }
                }
            } finally {
                recognizer.close()
                cache.putScreenshotAnalyses(newCacheEntries)
            }
        }

        // Preserve user's selected sort order within each priority tier while putting
        // strong temporary-capture matches at the top of the queue and keeping fallback
        // candidates afterward so the queue is never empty when images exist.
        val orderById = screenshots.withIndex().associate { it.value.id to it.index }
        val sortedMatched = matchedResults.sortedWith(
            compareBy<PhotoItem> { tagPriority(it.smartTag) }
                .thenBy { orderById[it.id] ?: Int.MAX_VALUE }
        )
        val sortedFallbacks = fallbackCandidates.sortedBy { orderById[it.id] ?: Int.MAX_VALUE }
        val combined = sortedMatched + sortedFallbacks

        Log.d(
            TAG,
            "TemporaryScreenshotScanner complete: total=$total, matched=${sortedMatched.size}, fallback=${sortedFallbacks.size}"
        )
        combined
    }

    private fun tagPriority(tag: SmartFilterTag?): Int = when (tag) {
        SmartFilterTag.TEMP_SCREENSHOT_OTP -> 0
        SmartFilterTag.TEMP_SCREENSHOT_RECEIPT -> 1
        SmartFilterTag.TEMP_SCREENSHOT_MAP_TRACKING -> 2
        SmartFilterTag.TEMP_SCREENSHOT_CHAT_NOTE -> 3
        else -> 4
    }

    companion object {
        private const val TAG = "TempScreenshotScanner"

        private val OTP_KEYWORDS = listOf(
            "otp", "verification", "verify", "security code", "passcode",
            "one-time", "one time", "2fa", "auth", "login", "confirm", "code", "pin",
            "do not share", "expires", "valid for", "tfa", "token",
            "رمز", "تحقق", "التحقق", "تفعيل", "كود", "كلمة المرور", "المرور المؤقتة"
        )

        private val RECEIPT_KEYWORDS = listOf(
            "receipt", "invoice", "payment", "transfer", "transaction", "paid", "subtotal",
            "total", "amount", "order", "iban", "swift", "card", "visa",
            "mastercard", "apple pay", "google pay", "paypal", "zaincash", "qi card",
            "reference", "ref #", "ref:", "balance", "bank", "wallet", "bill",
            "إيصال", "ايصال", "فاتورة", "تحويل", "دفع", "تم الدفع", "مبلغ", "رصيد", "حوالة"
        )

        private val MAP_TRACKING_KEYWORDS = listOf(
            "map", "maps", "direction", "directions", "route", "eta", "arrive",
            "turn left", "turn right", "google maps", "waze", "uber", "careem",
            "tracking", "shipment", "courier", "delivered", "delivery", "waybill",
            "boarding", "flight", "gate", "pickup", "drop-off", "dropoff", "location",
            "خريطة", "طريق", "موقع", "شحنة", "تتبع", "توصيل", "الاتجاهات", "وصول"
        )

        private val CHAT_LIST_KEYWORDS = listOf(
            "chat", "screenshot", "shopping", "list", "groceries", "to-do", "todo",
            "checklist", "reminder", "promo", "coupon", "voucher", "discount", "checkout",
            "cart", "typing", "last seen", "online", "whatsapp", "telegram", "snapchat",
            "instagram", "messenger", "unread", "message", "delivered",
            "لقطة", "محادثة", "رسالة", "قائمة", "تذكير", "تسوق", "واتساب", "تيليجرام"
        )

        private val OTP_CODE_REGEX = Regex("""\b\d{4,8}\b""")
        private val CURRENCY_REGEX = Regex(
            """(\$|€|£|usd|eur|sar|aed|iqd|د\.ع|ر\.س)\s*\d+([.,]\d{1,2})?|\d+([.,]\d{1,2})?\s*(\$|usd|eur|sar|aed|iqd|د\.ع|ر\.س)""",
            RegexOption.IGNORE_CASE
        )
        private val TRACKING_CODE_REGEX = Regex("""\b(1Z[A-Z0-9]{8,}|[A-Z]{2}\d{9}[A-Z]{2}|#\d{4,})\b""")
        private val TIME_STAMP_REGEX = Regex("""\b\d{1,2}:\d{2}\s*(am|pm|ص|م)?\b""", RegexOption.IGNORE_CASE)

        /**
         * Normalizes Arabic-Indic digits (`٠١٢٣٤٥٦٧٨٩`) and Eastern Arabic digits (`۰۱۲۳۴۵۶۷۸۹`)
         * to ASCII digits so numeric heuristics match bilingual screenshots accurately.
         */
        internal fun normalizeDigits(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                    in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun classifyFilenameHint(displayName: String): SmartFilterTag? {
            val lower = displayName.lowercase()
            return when {
                lower.contains("otp") || lower.contains("code") -> SmartFilterTag.TEMP_SCREENSHOT_OTP
                lower.contains("receipt") || lower.contains("invoice") -> SmartFilterTag.TEMP_SCREENSHOT_RECEIPT
                lower.contains("map") || lower.contains("track") -> SmartFilterTag.TEMP_SCREENSHOT_MAP_TRACKING
                lower.contains("whatsapp") || lower.contains("telegram") || lower.contains("chat") ->
                    SmartFilterTag.TEMP_SCREENSHOT_CHAT_NOTE
                else -> null
            }
        }

        /**
         * Classifies OCR-extracted screenshot text into a temporary/expiring [SmartFilterTag],
         * or checks filename hints if OCR text is minimal.
         */
        fun classifyTemporaryScreenshotText(
            rawText: String,
            displayName: String = ""
        ): SmartFilterTag? {
            val normalized = normalizeDigits(rawText.trim())
            if (normalized.length < 3) {
                return classifyFilenameHint(displayName)
            }
            val lower = normalized.lowercase()

            // 1. OTP & verification codes (English + Arabic keywords or short numeric codes)
            val hasOtpKeyword = OTP_KEYWORDS.any { lower.contains(it) }
            val hasOtpDigits = OTP_CODE_REGEX.containsMatchIn(normalized)
            if (hasOtpKeyword || (hasOtpDigits && normalized.length <= 320)) {
                return SmartFilterTag.TEMP_SCREENSHOT_OTP
            }

            // 2. Payment / transfer receipts & invoices
            val receiptMatches = RECEIPT_KEYWORDS.count { lower.contains(it) }
            val hasCurrency = CURRENCY_REGEX.containsMatchIn(normalized)
            if (receiptMatches >= 1 && (hasCurrency || receiptMatches >= 2 || hasOtpDigits)) {
                return SmartFilterTag.TEMP_SCREENSHOT_RECEIPT
            }
            if (hasCurrency) {
                return SmartFilterTag.TEMP_SCREENSHOT_RECEIPT
            }

            // 3. Maps, directions, ride-hailing & shipment tracking
            val mapMatches = MAP_TRACKING_KEYWORDS.count { lower.contains(it) }
            val hasTrackingCode = TRACKING_CODE_REGEX.containsMatchIn(normalized)
            if (mapMatches >= 1 || hasTrackingCode) {
                return SmartFilterTag.TEMP_SCREENSHOT_MAP_TRACKING
            }

            // 4. Shopping lists, coupons & short transient chat/status captures
            val chatListMatches = CHAT_LIST_KEYWORDS.count { lower.contains(it) }
            val timeMatchCount = TIME_STAMP_REGEX.findAll(normalized).count()
            if (chatListMatches >= 1 || (timeMatchCount >= 1 && normalized.length <= 900)) {
                return SmartFilterTag.TEMP_SCREENSHOT_CHAT_NOTE
            }

            return classifyFilenameHint(displayName)
        }
    }
}
