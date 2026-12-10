package com.swipy.gallery.cleaner.photos.domain.filters

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

internal data class DecodedImageSample(
    val bitmap: Bitmap,
    val rotationDegrees: Int
)

internal data class ImageVisualMetrics(
    val sharpnessScore: Float,
    val exposureScore: Float,
    val dHash: Long
)

internal object OfflineAiImageUtils {

    /**
     * Suspends until a Google Play Services / ML Kit [Task] completes without blocking threads.
     */
    suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) {
                continuation.resume(result)
            }
        }
        addOnFailureListener { exception ->
            if (continuation.isActive) {
                continuation.resumeWithException(exception)
            }
        }
        addOnCanceledListener {
            continuation.cancel()
        }
    }

    /**
     * Decodes a memory-safe downsampled [Bitmap] whose longest edge is bounded near [maxDimension],
     * together with its EXIF rotation degrees.
     */
    fun decodeSampledBitmap(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDimension: Int,
        preferredConfig: Bitmap.Config = Bitmap.Config.ARGB_8888
    ): DecodedImageSample? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return null

            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            val sampleSize = calculateInSampleSize(
                width = boundsOpts.outWidth,
                height = boundsOpts.outHeight,
                maxDimension = maxDimension
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = preferredConfig
            }
            val bitmap = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotation = readExifRotationDegrees(contentResolver, uri)
            DecodedImageSample(bitmap = bitmap, rotationDegrees = rotation)
        } catch (_: Exception) {
            null
        }
    }

    private fun readExifRotationDegrees(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                when (
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Computes local focus sharpness (Laplacian variance), exposure balance, and 64-bit dHash
     * on a downsampled copy of [bitmap].
     */
    fun computeVisualMetrics(bitmap: Bitmap): ImageVisualMetrics {
        val analysisWidth = 160
        val analysisHeight = 160
        val scaledAnalysis = Bitmap.createScaledBitmap(bitmap, analysisWidth, analysisHeight, true)
        val scaledHash = Bitmap.createScaledBitmap(bitmap, 9, 8, true)

        try {
            val totalPixels = analysisWidth * analysisHeight
            val pixels = IntArray(totalPixels)
            scaledAnalysis.getPixels(pixels, 0, analysisWidth, 0, 0, analysisWidth, analysisHeight)

            val lum = IntArray(totalPixels)
            var sumLum = 0L
            var clippedDark = 0
            var clippedBright = 0

            for (i in pixels.indices) {
                val p = pixels[i]
                val l = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
                lum[i] = l
                sumLum += l
                if (l < 12) clippedDark++
                if (l > 243) clippedBright++
            }

            // Laplacian variance on interior pixels for edge sharpness / focus clarity
            var lapSum = 0.0
            var lapSqSum = 0.0
            var lapCount = 0
            for (y in 1 until analysisHeight - 1) {
                val rowOffset = y * analysisWidth
                for (x in 1 until analysisWidth - 1) {
                    val idx = rowOffset + x
                    val lap = (
                        4 * lum[idx] -
                            lum[idx - 1] -
                            lum[idx + 1] -
                            lum[idx - analysisWidth] -
                            lum[idx + analysisWidth]
                        ).toDouble()
                    lapSum += lap
                    lapSqSum += lap * lap
                    lapCount++
                }
            }

            val lapMean = if (lapCount > 0) lapSum / lapCount else 0.0
            val lapVariance = if (lapCount > 0) {
                ((lapSqSum / lapCount) - (lapMean * lapMean)).coerceAtLeast(0.0)
            } else {
                0.0
            }

            // Exposure balance: ideal midtone mean ~128, well-distributed dynamic range, low clipping
            val meanLum = sumLum.toDouble() / totalPixels
            var lumVarSum = 0.0
            for (l in lum) {
                val diff = l - meanLum
                lumVarSum += diff * diff
            }
            val lumStd = sqrt(lumVarSum / totalPixels)
            val clippedFraction = (clippedDark + clippedBright).toFloat() / totalPixels.toFloat()

            val sharpnessScore = normalizeLaplacianVariance(lapVariance)
            val exposureScore = normalizeExposureBalance(meanLum, lumStd, clippedFraction)
            val dHash = computeDHashFrom9x8(scaledHash)

            return ImageVisualMetrics(
                sharpnessScore = sharpnessScore,
                exposureScore = exposureScore,
                dHash = dHash
            )
        } finally {
            if (scaledAnalysis !== bitmap) scaledAnalysis.recycle()
            if (scaledHash !== bitmap) scaledHash.recycle()
        }
    }

    internal fun normalizeLaplacianVariance(variance: Double): Float {
        if (variance <= 0.0) return 0f
        // Smoothly maps typical 160x160 Laplacian variance (50..2500+) into 0..1
        return (1.0 - exp(-variance / 650.0)).toFloat().coerceIn(0f, 1f)
    }

    internal fun normalizeExposureBalance(
        meanLuminance: Double,
        luminanceStd: Double,
        clippedFraction: Float
    ): Float {
        val centerDistance = abs(meanLuminance - 128.0) / 128.0
        val meanScore = (1.0 - centerDistance * 0.85).coerceIn(0.0, 1.0)
        val contrastScore = (luminanceStd / 64.0).coerceIn(0.0, 1.0)
        val clippingPenalty = (clippedFraction * 1.4f).coerceIn(0f, 0.7f)
        return ((meanScore * 0.65 + contrastScore * 0.35).toFloat() - clippingPenalty).coerceIn(0f, 1f)
    }

    private fun computeDHashFrom9x8(scaled9x8: Bitmap): Long {
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminance(scaled9x8.getPixel(x, y))
                val right = luminance(scaled9x8.getPixel(x + 1, y))
                if (left > right) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    private fun luminance(pixel: Int): Int {
        return (Color.red(pixel) * 299 + Color.green(pixel) * 587 + Color.blue(pixel) * 114) / 1000
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        while (width / inSampleSize > maxDimension * 2 || height / inSampleSize > maxDimension * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }
}
