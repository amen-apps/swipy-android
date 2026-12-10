package com.swipy.gallery.cleaner.photos.domain.filters

import android.content.ContentResolver
import android.content.Context
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.swipy.gallery.cleaner.photos.domain.filters.OfflineAiImageUtils.awaitResult
import com.swipy.gallery.cleaner.photos.model.AiScanProgress
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SmartFilterTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class BestShotScanResult(
    val bestShotsByCluster: Map<Int, PhotoItem> = emptyMap(),
    val lowerClarityQueue: List<PhotoItem> = emptyList(),
    val clusterCount: Int = 0
)

/**
 * 100% offline Best Shot Picker that groups burst/visually similar photo sequences,
 * scores each candidate locally using Laplacian focus sharpness, exposure balance, and
 * ML Kit Face Detection (eye-open & facial clarity), highlights the sharpest candidate with
 * [SmartFilterTag.BEST_SHOT], and queues the lower-clarity shots for quick swipe cleanup.
 */
class BestShotPickerScanner(
    context: Context,
    private val cache: AiScanCache
) {

    private val contentResolver: ContentResolver = context.contentResolver

    private data class AnalyzedCandidate(
        val photo: PhotoItem,
        val quality: CachedPhotoQuality
    )

    suspend fun analyzeBestShots(
        photos: List<PhotoItem>,
        forceRescan: Boolean = false,
        onProgress: (AiScanProgress) -> Unit = {}
    ): BestShotScanResult = withContext(Dispatchers.IO) {
        // Exclude screenshots so Best Shot Picker focuses on camera & photo bursts
        val nonScreenshots = photos.filterNot {
            it.bucketName.contains("screenshot", ignoreCase = true) ||
                it.relativePath.contains("screenshot", ignoreCase = true)
        }

        if (nonScreenshots.size < 2) {
            onProgress(AiScanProgress(0, 0))
            return@withContext BestShotScanResult()
        }

        if (forceRescan) {
            cache.clearBestShotCache()
        }

        val sortedByTime = nonScreenshots.sortedByDescending { effectiveTimestamp(it) }
        val total = sortedByTime.size
        val analyzedList = ArrayList<AnalyzedCandidate>(total)
        val uncached = mutableListOf<PhotoItem>()

        for (photo in sortedByTime) {
            ensureActive()
            val cached = cache.getPhotoQuality(photo)
            if (cached != null) {
                analyzedList.add(AnalyzedCandidate(photo, cached))
            } else {
                uncached.add(photo)
            }
        }

        var processed = total - uncached.size
        onProgress(AiScanProgress(processed, total))

        if (uncached.isNotEmpty()) {
            val faceOptions = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .build()
            val faceDetector = FaceDetection.getClient(faceOptions)
            val newCacheEntries = HashMap<Long, CachedPhotoQuality>()

            try {
                for (photo in uncached) {
                    ensureActive()
                    val sample = OfflineAiImageUtils.decodeSampledBitmap(
                        contentResolver = contentResolver,
                        uri = photo.uri,
                        maxDimension = 720
                    )

                    val quality = if (sample != null) {
                        try {
                            val visual = OfflineAiImageUtils.computeVisualMetrics(sample.bitmap)
                            val faces = try {
                                val image = InputImage.fromBitmap(sample.bitmap, sample.rotationDegrees)
                                faceDetector.process(image).awaitResult()
                            } catch (_: Exception) {
                                emptyList()
                            }

                            val hasFaces = faces.isNotEmpty()
                            val faceQuality = if (hasFaces) scoreFaces(faces) else 0f

                            CachedPhotoQuality(
                                dateModifiedSeconds = photo.dateModifiedSeconds,
                                sizeBytes = photo.sizeBytes,
                                sharpnessScore = visual.sharpnessScore,
                                exposureScore = visual.exposureScore,
                                faceQualityScore = faceQuality,
                                hasFaces = hasFaces,
                                dHash = visual.dHash
                            )
                        } finally {
                            sample.bitmap.recycle()
                        }
                    } else {
                        CachedPhotoQuality(
                            dateModifiedSeconds = photo.dateModifiedSeconds,
                            sizeBytes = photo.sizeBytes,
                            sharpnessScore = 0f,
                            exposureScore = 0f,
                            faceQualityScore = 0f,
                            hasFaces = false,
                            dHash = 0L
                        )
                    }

                    newCacheEntries[photo.id] = quality
                    analyzedList.add(AnalyzedCandidate(photo, quality))

                    processed++
                    if (processed % 3 == 0 || processed == total) {
                        onProgress(AiScanProgress(processed, total))
                    }
                }
            } finally {
                faceDetector.close()
                cache.putPhotoQualities(newCacheEntries)
            }
        }

        // Re-sort chronologically so burst clustering checks adjacent shots efficiently
        val orderedCandidates = analyzedList.sortedByDescending { effectiveTimestamp(it.photo) }
        val clusters = buildBurstAndSimilarClusters(orderedCandidates)

        val bestShotsByCluster = LinkedHashMap<Int, PhotoItem>()
        val lowerClarityQueue = mutableListOf<PhotoItem>()

        clusters.forEachIndexed { clusterIdx, cluster ->
            val scored = cluster.map { candidate ->
                val score = computeCompositeScore(candidate.quality)
                candidate to score
            }.sortedByDescending { it.second }

            val winnerPair = scored.first()
            val winnerPhoto = winnerPair.first.photo.copy(
                smartTag = SmartFilterTag.BEST_SHOT,
                aiScore = winnerPair.second,
                clusterId = clusterIdx
            )
            bestShotsByCluster[clusterIdx] = winnerPhoto

            for (i in 1 until scored.size) {
                val loserPair = scored[i]
                lowerClarityQueue.add(
                    loserPair.first.photo.copy(
                        smartTag = SmartFilterTag.LOWER_CLARITY_CANDIDATE,
                        aiScore = loserPair.second,
                        clusterId = clusterIdx
                    )
                )
            }
        }

        BestShotScanResult(
            bestShotsByCluster = bestShotsByCluster,
            lowerClarityQueue = lowerClarityQueue,
            clusterCount = clusters.size
        )
    }

    private fun buildBurstAndSimilarClusters(
        ordered: List<AnalyzedCandidate>
    ): List<List<AnalyzedCandidate>> {
        if (ordered.size < 2) return emptyList()
        val visited = BooleanArray(ordered.size)
        val clusters = mutableListOf<List<AnalyzedCandidate>>()

        for (i in ordered.indices) {
            if (visited[i]) continue
            val anchor = ordered[i]
            val anchorTime = effectiveTimestamp(anchor.photo)
            val cluster = mutableListOf(anchor)
            visited[i] = true

            var lastTimeInCluster = anchorTime
            var lastHashInCluster = anchor.quality.dHash

            for (j in i + 1 until ordered.size) {
                if (visited[j]) continue
                val candidate = ordered[j]
                val candidateTime = effectiveTimestamp(candidate.photo)
                val timeDiffFromAnchor = abs(anchorTime - candidateTime)
                val timeDiffFromPrev = abs(lastTimeInCluster - candidateTime)

                // Stop scanning further once outside the 15-minute similarity window
                if (timeDiffFromAnchor > SIMILAR_WINDOW_SECONDS) break

                val hammingFromAnchor = DuplicateSimilarityScanner.hammingDistance(
                    anchor.quality.dHash,
                    candidate.quality.dHash
                )
                val hammingFromPrev = DuplicateSimilarityScanner.hammingDistance(
                    lastHashInCluster,
                    candidate.quality.dHash
                )

                val isBurstTime = timeDiffFromPrev <= BURST_GAP_SECONDS &&
                    (hammingFromPrev <= BURST_MAX_HAMMING || hammingFromAnchor <= BURST_MAX_HAMMING)
                val isVisualSequence = hammingFromAnchor <= SIMILAR_MAX_HAMMING ||
                    hammingFromPrev <= SIMILAR_MAX_HAMMING

                if (isBurstTime || isVisualSequence) {
                    visited[j] = true
                    cluster.add(candidate)
                    lastTimeInCluster = candidateTime
                    lastHashInCluster = candidate.quality.dHash
                }
            }

            if (cluster.size >= 2) {
                clusters.add(cluster)
            }
        }

        return clusters
    }

    private fun scoreFaces(faces: List<Face>): Float {
        if (faces.isEmpty()) return 0f
        var totalScore = 0f
        for (face in faces) {
            val leftEye = face.leftEyeOpenProbability ?: 0.6f
            val rightEye = face.rightEyeOpenProbability ?: 0.6f
            val eyeScore = ((leftEye + rightEye) / 2f).coerceIn(0f, 1f)
            val blinkPenalty = if (leftEye < 0.35f && rightEye < 0.35f) 0.35f else 0f

            val yawPenalty = (abs(face.headEulerAngleY) / 45f).coerceIn(0f, 0.5f)
            val rollPenalty = (abs(face.headEulerAngleZ) / 35f).coerceIn(0f, 0.3f)
            val poseScore = (1f - yawPenalty - rollPenalty).coerceIn(0f, 1f)

            val smileBonus = ((face.smilingProbability ?: 0f) * 0.12f).coerceIn(0f, 0.12f)
            val singleFaceScore = (eyeScore * 0.65f + poseScore * 0.35f + smileBonus - blinkPenalty)
                .coerceIn(0f, 1f)
            totalScore += singleFaceScore
        }
        return (totalScore / faces.size).coerceIn(0f, 1f)
    }

    private fun effectiveTimestamp(photo: PhotoItem): Long {
        return if (photo.dateModifiedSeconds > 0L) photo.dateModifiedSeconds else photo.dateAddedSeconds
    }

    companion object {
        private const val BURST_GAP_SECONDS = 45L
        private const val SIMILAR_WINDOW_SECONDS = 900L // 15 minutes
        private const val BURST_MAX_HAMMING = 14
        private const val SIMILAR_MAX_HAMMING = 8

        /**
         * Combines normalized [sharpnessScore], [exposureScore], and optional [faceQualityScore]
         * into a 1..99 quality score.
         */
        fun computeCompositeScore(
            sharpnessScore: Float,
            exposureScore: Float,
            faceQualityScore: Float,
            hasFaces: Boolean
        ): Float {
            val raw = if (hasFaces) {
                sharpnessScore * 0.42f + exposureScore * 0.18f + faceQualityScore * 0.40f
            } else {
                sharpnessScore * 0.72f + exposureScore * 0.28f
            }
            return (raw * 100f).coerceIn(1f, 99f)
        }

        private fun computeCompositeScore(quality: CachedPhotoQuality): Float {
            return computeCompositeScore(
                sharpnessScore = quality.sharpnessScore,
                exposureScore = quality.exposureScore,
                faceQualityScore = quality.faceQualityScore,
                hasFaces = quality.hasFaces
            )
        }
    }
}
