package com.swipy.gallery.cleaner.photos.domain.filters

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SimilarityType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Scans a list of photos on [Dispatchers.IO] to detect:
 * 1. Exact duplicates (matching file size + MD5 content hash).
 * 2. Visually similar / near-duplicate photos (64-bit difference hash / dHash with Hamming distance <= 6).
 */
class DuplicateSimilarityScanner(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    suspend fun findDuplicatesAndSimilar(
        photos: List<PhotoItem>,
        maxHammingDistance: Int = 6
    ): List<PhotoItem> = withContext(Dispatchers.IO) {
        if (photos.size < 2) return@withContext emptyList()

        val result = mutableListOf<PhotoItem>()
        val alreadyAddedIds = HashSet<Long>()

        // 1. Exact duplicates: group by file size first to avoid hashing unique sizes
        val sizeGroups = photos.groupBy { it.sizeBytes }.filterValues { it.size > 1 }
        for ((_, candidates) in sizeGroups) {
            val hashGroups = candidates
                .mapNotNull { photo -> computeMd5(photo)?.let { hash -> hash to photo } }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }

            for ((_, dupes) in hashGroups) {
                dupes.forEach { photo ->
                    if (alreadyAddedIds.add(photo.id)) {
                        result.add(photo.copy(similarityType = SimilarityType.EXACT_DUPLICATE))
                    }
                }
            }
        }

        // 2. Visually similar photos via lightweight 9x8 dHash
        val remaining = photos.filter { it.id !in alreadyAddedIds }
        val hashed = remaining.mapNotNull { photo ->
            computeDHash(photo)?.let { dHash -> photo to dHash }
        }

        val visited = BooleanArray(hashed.size)
        for (i in hashed.indices) {
            if (visited[i]) continue
            val (basePhoto, baseHash) = hashed[i]
            val cluster = mutableListOf(basePhoto)

            for (j in i + 1 until hashed.size) {
                if (visited[j]) continue
                val (otherPhoto, otherHash) = hashed[j]
                if (hammingDistance(baseHash, otherHash) <= maxHammingDistance) {
                    visited[j] = true
                    cluster.add(otherPhoto)
                }
            }

            if (cluster.size > 1) {
                visited[i] = true
                cluster.forEach { photo ->
                    if (alreadyAddedIds.add(photo.id)) {
                        result.add(photo.copy(similarityType = SimilarityType.SIMILAR_PHOTO))
                    }
                }
            }
        }

        result
    }

    private fun computeMd5(photo: PhotoItem): String? {
        return try {
            val digest = MessageDigest.getInstance("MD5")
            contentResolver.openInputStream(photo.uri)?.use { stream ->
                val buffer = ByteArray(8192)
                var read: Int
                while (stream.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun computeDHash(photo: PhotoItem): Long? {
        var decoded: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(photo.uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 64, 64)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            decoded = contentResolver.openInputStream(photo.uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            scaled = Bitmap.createScaledBitmap(decoded, 9, 8, true)
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val left = luminance(scaled.getPixel(x, y))
                    val right = luminance(scaled.getPixel(x + 1, y))
                    if (left > right) {
                        hash = hash or (1L shl bit)
                    }
                    bit++
                }
            }
            hash
        } catch (_: Exception) {
            null
        } finally {
            if (scaled != null && scaled !== decoded) {
                scaled.recycle()
            }
            decoded?.recycle()
        }
    }

    private fun luminance(pixel: Int): Int {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    companion object {
        fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
    }
}
