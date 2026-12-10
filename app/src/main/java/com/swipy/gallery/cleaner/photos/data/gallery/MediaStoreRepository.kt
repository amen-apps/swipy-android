package com.swipy.gallery.cleaner.photos.data.gallery

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.model.AlbumBucket
import com.swipy.gallery.cleaner.photos.model.GalleryFilter
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result of attempting to delete a list of photos from MediaStore.
 */
sealed class DeleteExecutionResult {
    data class Success(val deletedCount: Int, val deletedBytes: Long) : DeleteExecutionResult()
    data class RequiresConfirmation(val intentSender: IntentSender) : DeleteExecutionResult()
    data class Error(val message: String) : DeleteExecutionResult()
}

/**
 * Queries device images, albums/buckets, and executes scoped-storage-safe deletions via MediaStore.
 */
class MediaStoreRepository(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    private val imageCollection: Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

    /**
     * Queries all non-empty image albums/buckets on the device, sorted by photo count descending.
     */
    suspend fun getAlbums(): List<AlbumBucket> = withContext(Dispatchers.IO) {
        val buckets = linkedMapOf<String, MutableBucket>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        contentResolver.query(
            imageCollection,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol =
                cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

            val unknownAlbum = context.getString(R.string.unknown_album)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val bucketId = cursor.getString(bucketIdCol) ?: continue
                val bucketName = cursor.getString(bucketNameCol) ?: unknownAlbum
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

                val existing = buckets[bucketId]
                if (existing == null) {
                    buckets[bucketId] = MutableBucket(bucketId, bucketName, 1, uri)
                } else {
                    existing.count++
                }
            }
        }

        buckets.values
            .map { AlbumBucket(it.id, it.name, it.count, it.coverUri) }
            .sortedByDescending { it.photoCount }
    }

    /**
     * Queries photos matching the given [filter] and [sortOrder].
     */
    suspend fun getPhotos(
        filter: GalleryFilter,
        sortOrder: SortOrder
    ): List<PhotoItem> = withContext(Dispatchers.IO) {
        val photos = mutableListOf<PhotoItem>()

        val relativePathColName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.RELATIVE_PATH
        } else {
            MediaStore.Images.Media.DATA
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            relativePathColName,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )

        var selection: String? = null
        var selectionArgs: Array<String>? = null

        when (filter) {
            is GalleryFilter.ScreenshotsOnly,
            is GalleryFilter.AiTempScreenshots -> {
                selection = buildString {
                    append("(")
                    append("LOWER(COALESCE(${MediaStore.Images.Media.BUCKET_DISPLAY_NAME}, '')) LIKE ? OR ")
                    append("LOWER(COALESCE($relativePathColName, '')) LIKE ? OR ")
                    append("LOWER(COALESCE(${MediaStore.Images.Media.DISPLAY_NAME}, '')) LIKE ? OR ")
                    append("LOWER(COALESCE(${MediaStore.Images.Media.BUCKET_DISPLAY_NAME}, '')) LIKE ? OR ")
                    append("LOWER(COALESCE($relativePathColName, '')) LIKE ? OR ")
                    append("LOWER(COALESCE(${MediaStore.Images.Media.DISPLAY_NAME}, '')) LIKE ? OR ")
                    append("COALESCE(${MediaStore.Images.Media.BUCKET_DISPLAY_NAME}, '') LIKE ? OR ")
                    append("COALESCE($relativePathColName, '') LIKE ? OR ")
                    append("COALESCE(${MediaStore.Images.Media.DISPLAY_NAME}, '') LIKE ?")
                    append(")")
                }
                selectionArgs = arrayOf(
                    "%screenshot%", "%screenshot%", "%screenshot%",
                    "%screencapture%", "%screencapture%", "%screen_shot%",
                    "%لقط%", "%لقط%", "%لقط%"
                )
            }
            is GalleryFilter.Album -> {
                selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
                selectionArgs = arrayOf(filter.bucketId)
            }
            is GalleryFilter.AllPhotos,
            is GalleryFilter.DuplicateAndSimilar,
            is GalleryFilter.AiBestShotPicker -> {
                // No SQL filter; load all photos
            }
        }

        val sqlSort = when (sortOrder) {
            SortOrder.DATE_NEWEST -> "${MediaStore.Images.Media.DATE_ADDED} DESC"
            SortOrder.DATE_OLDEST -> "${MediaStore.Images.Media.DATE_ADDED} ASC"
            SortOrder.SIZE_LARGEST -> "${MediaStore.Images.Media.SIZE} DESC"
            SortOrder.SIZE_SMALLEST -> "${MediaStore.Images.Media.SIZE} ASC"
        }

        contentResolver.query(
            imageCollection,
            projection,
            selection,
            selectionArgs,
            sqlSort
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val modCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol =
                cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val pathCol = cursor.getColumnIndexOrThrow(relativePathColName)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

            val unknownAlbum = context.getString(R.string.unknown_album)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val size = cursor.getLong(sizeCol)
                if (size <= 0L) continue

                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                photos.add(
                    PhotoItem(
                        id = id,
                        uri = uri,
                        displayName = cursor.getString(nameCol) ?: "Image_$id",
                        sizeBytes = size,
                        dateAddedSeconds = cursor.getLong(addedCol),
                        dateModifiedSeconds = cursor.getLong(modCol),
                        bucketId = cursor.getString(bucketIdCol) ?: "",
                        bucketName = cursor.getString(bucketNameCol) ?: unknownAlbum,
                        relativePath = cursor.getString(pathCol) ?: "",
                        width = cursor.getInt(widthCol),
                        height = cursor.getInt(heightCol)
                    )
                )
            }
        }

        // If Temporary Screenshots AI query found zero explicit screenshot paths on this device,
        // fall back to general gallery photos so the AI scanner can still inspect & populate a queue.
        if (photos.isEmpty() && filter is GalleryFilter.AiTempScreenshots) {
            android.util.Log.d(
                "MediaStoreRepository",
                "No dedicated screenshots found via MediaStore filter; falling back to all photos for AI scan"
            )
            return@withContext getPhotos(GalleryFilter.AllPhotos, sortOrder)
        }

        android.util.Log.d(
            "MediaStoreRepository",
            "Loaded ${photos.size} photos for filter=$filter, sort=$sortOrder"
        )
        photos
    }

    /**
     * Attempts to delete [photos] via MediaStore.
     */
    suspend fun deletePhotos(photos: List<PhotoItem>): DeleteExecutionResult =
        withContext(Dispatchers.IO) {
            if (photos.isEmpty()) {
                return@withContext DeleteExecutionResult.Success(0, 0L)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return@withContext try {
                    val uris = photos.map { it.uri }
                    val pendingIntent = MediaStore.createDeleteRequest(contentResolver, uris)
                    DeleteExecutionResult.RequiresConfirmation(pendingIntent.intentSender)
                } catch (e: Exception) {
                    DeleteExecutionResult.Error(
                        e.localizedMessage ?: context.getString(R.string.error_create_delete_request)
                    )
                }
            }

            var deletedCount = 0
            var deletedBytes = 0L
            for (photo in photos) {
                try {
                    val rows = contentResolver.delete(photo.uri, null, null)
                    if (rows > 0) {
                        deletedCount++
                        deletedBytes += photo.sizeBytes
                    }
                } catch (e: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        e is RecoverableSecurityException
                    ) {
                        return@withContext DeleteExecutionResult.RequiresConfirmation(
                            e.userAction.actionIntent.intentSender
                        )
                    } else {
                        return@withContext DeleteExecutionResult.Error(
                            e.localizedMessage ?: context.getString(R.string.error_delete_permission_denied)
                        )
                    }
                }
            }

            DeleteExecutionResult.Success(deletedCount, deletedBytes)
        }

    private data class MutableBucket(
        val id: String,
        val name: String,
        var count: Int,
        val coverUri: Uri
    )
}
