package com.swipy.gallery.cleaner.photos.model

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.swipy.gallery.cleaner.photos.R

/**
 * Classification badge for duplicate or visually similar images.
 */
enum class SimilarityType {
    EXACT_DUPLICATE,
    SIMILAR_PHOTO
}

/**
 * Represents a single image item queried from Android MediaStore.
 */
data class PhotoItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val dateModifiedSeconds: Long,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String,
    val width: Int = 0,
    val height: Int = 0,
    val similarityType: SimilarityType? = null
)

/**
 * Represents a device album/folder bucket with its cover photo and item count.
 */
data class AlbumBucket(
    val bucketId: String,
    val name: String,
    val photoCount: Int,
    val coverUri: Uri?
)

/**
 * Supported gallery filter modes on the Home screen.
 */
sealed class GalleryFilter {
    data object AllPhotos : GalleryFilter()
    data object ScreenshotsOnly : GalleryFilter()
    data object DuplicateAndSimilar : GalleryFilter()
    data class Album(val bucketId: String, val albumName: String) : GalleryFilter()
}

@Composable
fun GalleryFilter.localizedLabel(): String = when (this) {
    is GalleryFilter.AllPhotos -> stringResource(R.string.filter_all_photos)
    is GalleryFilter.ScreenshotsOnly -> stringResource(R.string.filter_screenshots_short)
    is GalleryFilter.DuplicateAndSimilar -> stringResource(R.string.filter_duplicates_similar)
    is GalleryFilter.Album -> albumName
}

/**
 * Supported sort orders for gallery queries and swipe queues.
 */
enum class SortOrder {
    DATE_NEWEST,
    DATE_OLDEST,
    SIZE_LARGEST,
    SIZE_SMALLEST
}

@Composable
fun SortOrder.localizedLabel(): String = when (this) {
    SortOrder.DATE_NEWEST -> stringResource(R.string.sort_date_newest)
    SortOrder.DATE_OLDEST -> stringResource(R.string.sort_date_oldest)
    SortOrder.SIZE_LARGEST -> stringResource(R.string.sort_size_largest)
    SortOrder.SIZE_SMALLEST -> stringResource(R.string.sort_size_smallest)
}

/**
 * Swipe decision recorded for a photo during a review session.
 */
enum class SwipeAction {
    KEEP,
    DELETE
}

/**
 * Tracks a single swipe action in history so Undo can restore it cleanly.
 */
data class SwipeHistoryEntry(
    val photo: PhotoItem,
    val action: SwipeAction
)

/**
 * Cumulative lifetime statistics persisted locally via DataStore.
 */
data class CumulativeStats(
    val totalPhotosDeleted: Long = 0L,
    val totalBytesSaved: Long = 0L
)

/**
 * Summary of a completed deletion batch.
 */
data class DeletionSessionSummary(
    val deletedCount: Int,
    val savedBytes: Long,
    val cumulativeStats: CumulativeStats
)
