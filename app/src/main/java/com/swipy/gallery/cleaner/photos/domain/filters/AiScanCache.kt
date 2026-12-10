package com.swipy.gallery.cleaner.photos.domain.filters

import android.content.Context
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SmartFilterTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

internal data class CachedScreenshotAnalysis(
    val dateModifiedSeconds: Long,
    val sizeBytes: Long,
    val tag: SmartFilterTag?
)

internal data class CachedPhotoQuality(
    val dateModifiedSeconds: Long,
    val sizeBytes: Long,
    val sharpnessScore: Float,
    val exposureScore: Float,
    val faceQualityScore: Float,
    val hasFaces: Boolean,
    val dHash: Long
)

/**
 * Persists on-device AI Smart Filter analysis results locally in app cache so repeated opens
 * are instantaneous and require zero redundant ML Kit processing.
 */
class AiScanCache(context: Context) {

    private val cacheFile = File(context.cacheDir, CACHE_FILE_NAME)
    private val mutex = Mutex()

    private var loaded = false
    private val screenshotEntries = HashMap<Long, CachedScreenshotAnalysis>()
    private val photoQualityEntries = HashMap<Long, CachedPhotoQuality>()

    internal suspend fun getScreenshotAnalysis(photo: PhotoItem): CachedScreenshotAnalysis? =
        mutex.withLock {
            ensureLoadedLocked()
            val entry = screenshotEntries[photo.id] ?: return@withLock null
            if (entry.dateModifiedSeconds == photo.dateModifiedSeconds &&
                entry.sizeBytes == photo.sizeBytes
            ) {
                entry
            } else {
                null
            }
        }

    internal suspend fun putScreenshotAnalyses(updates: Map<Long, CachedScreenshotAnalysis>) {
        if (updates.isEmpty()) return
        mutex.withLock {
            ensureLoadedLocked()
            screenshotEntries.putAll(updates)
            persistLocked()
        }
    }

    internal suspend fun getPhotoQuality(photo: PhotoItem): CachedPhotoQuality? =
        mutex.withLock {
            ensureLoadedLocked()
            val entry = photoQualityEntries[photo.id] ?: return@withLock null
            if (entry.dateModifiedSeconds == photo.dateModifiedSeconds &&
                entry.sizeBytes == photo.sizeBytes
            ) {
                entry
            } else {
                null
            }
        }

    internal suspend fun putPhotoQualities(updates: Map<Long, CachedPhotoQuality>) {
        if (updates.isEmpty()) return
        mutex.withLock {
            ensureLoadedLocked()
            photoQualityEntries.putAll(updates)
            persistLocked()
        }
    }

    suspend fun clearScreenshotsCache() = mutex.withLock {
        ensureLoadedLocked()
        screenshotEntries.clear()
        persistLocked()
    }

    suspend fun clearBestShotCache() = mutex.withLock {
        ensureLoadedLocked()
        photoQualityEntries.clear()
        persistLocked()
    }

    suspend fun hasCachedScreenshots(): Boolean = mutex.withLock {
        ensureLoadedLocked()
        screenshotEntries.isNotEmpty()
    }

    suspend fun hasCachedBestShots(): Boolean = mutex.withLock {
        ensureLoadedLocked()
        photoQualityEntries.isNotEmpty()
    }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        withContext(Dispatchers.IO) {
            if (!cacheFile.exists()) return@withContext
            try {
                val root = JSONObject(cacheFile.readText())
                val screenshotsObj = root.optJSONObject(KEY_SCREENSHOTS)
                if (screenshotsObj != null) {
                    val keys = screenshotsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val id = key.toLongOrNull() ?: continue
                        val item = screenshotsObj.optJSONObject(key) ?: continue
                        val tagName = item.optString(KEY_TAG, "")
                        val tag = if (tagName.isBlank()) {
                            null
                        } else {
                            runCatching { SmartFilterTag.valueOf(tagName) }.getOrNull()
                        }
                        screenshotEntries[id] = CachedScreenshotAnalysis(
                            dateModifiedSeconds = item.optLong(KEY_MODIFIED, 0L),
                            sizeBytes = item.optLong(KEY_SIZE, 0L),
                            tag = tag
                        )
                    }
                }

                val qualityObj = root.optJSONObject(KEY_BEST_SHOTS)
                if (qualityObj != null) {
                    val keys = qualityObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val id = key.toLongOrNull() ?: continue
                        val item = qualityObj.optJSONObject(key) ?: continue
                        photoQualityEntries[id] = CachedPhotoQuality(
                            dateModifiedSeconds = item.optLong(KEY_MODIFIED, 0L),
                            sizeBytes = item.optLong(KEY_SIZE, 0L),
                            sharpnessScore = item.optDouble(KEY_SHARPNESS, 0.0).toFloat(),
                            exposureScore = item.optDouble(KEY_EXPOSURE, 0.0).toFloat(),
                            faceQualityScore = item.optDouble(KEY_FACE_QUALITY, 0.0).toFloat(),
                            hasFaces = item.optBoolean(KEY_HAS_FACES, false),
                            dHash = item.optLong(KEY_DHASH, 0L)
                        )
                    }
                }
            } catch (_: Exception) {
                screenshotEntries.clear()
                photoQualityEntries.clear()
            }
        }
    }

    private suspend fun persistLocked() {
        withContext(Dispatchers.IO) {
            try {
                val root = JSONObject()

                val screenshotsObj = JSONObject()
                for ((id, entry) in screenshotEntries) {
                    val item = JSONObject().apply {
                        put(KEY_MODIFIED, entry.dateModifiedSeconds)
                        put(KEY_SIZE, entry.sizeBytes)
                        put(KEY_TAG, entry.tag?.name ?: "")
                    }
                    screenshotsObj.put(id.toString(), item)
                }
                root.put(KEY_SCREENSHOTS, screenshotsObj)

                val qualityObj = JSONObject()
                for ((id, entry) in photoQualityEntries) {
                    val item = JSONObject().apply {
                        put(KEY_MODIFIED, entry.dateModifiedSeconds)
                        put(KEY_SIZE, entry.sizeBytes)
                        put(KEY_SHARPNESS, entry.sharpnessScore.toDouble())
                        put(KEY_EXPOSURE, entry.exposureScore.toDouble())
                        put(KEY_FACE_QUALITY, entry.faceQualityScore.toDouble())
                        put(KEY_HAS_FACES, entry.hasFaces)
                        put(KEY_DHASH, entry.dHash)
                    }
                    qualityObj.put(id.toString(), item)
                }
                root.put(KEY_BEST_SHOTS, qualityObj)

                cacheFile.writeText(root.toString())
            } catch (_: Exception) {
                // Non-fatal cache write failure
            }
        }
    }

    companion object {
        private const val CACHE_FILE_NAME = "swipy_ai_scan_cache_v2.json"
        private const val KEY_SCREENSHOTS = "screenshots"
        private const val KEY_BEST_SHOTS = "best_shots"
        private const val KEY_MODIFIED = "m"
        private const val KEY_SIZE = "s"
        private const val KEY_TAG = "t"
        private const val KEY_SHARPNESS = "sh"
        private const val KEY_EXPOSURE = "ex"
        private const val KEY_FACE_QUALITY = "fq"
        private const val KEY_HAS_FACES = "hf"
        private const val KEY_DHASH = "dh"
    }
}
