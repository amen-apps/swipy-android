package com.swipy.gallery.cleaner.photos.data.stats

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.swipy.gallery.cleaner.photos.model.CumulativeStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.statsDataStore: DataStore<Preferences> by preferencesDataStore(name = "sawp_stats")

/**
 * Persists cumulative gallery cleanup statistics locally using Jetpack DataStore.
 */
class StatsRepository(private val context: Context) {

    private object Keys {
        val TOTAL_PHOTOS_DELETED = longPreferencesKey("total_photos_deleted")
        val TOTAL_BYTES_SAVED = longPreferencesKey("total_bytes_saved")
    }

    val cumulativeStats: Flow<CumulativeStats> = context.statsDataStore.data.map { prefs ->
        CumulativeStats(
            totalPhotosDeleted = prefs[Keys.TOTAL_PHOTOS_DELETED] ?: 0L,
            totalBytesSaved = prefs[Keys.TOTAL_BYTES_SAVED] ?: 0L
        )
    }

    suspend fun recordDeletion(deletedCount: Int, savedBytes: Long): CumulativeStats {
        var updated = CumulativeStats()
        context.statsDataStore.edit { prefs ->
            val currentCount = prefs[Keys.TOTAL_PHOTOS_DELETED] ?: 0L
            val currentBytes = prefs[Keys.TOTAL_BYTES_SAVED] ?: 0L
            val newCount = currentCount + deletedCount
            val newBytes = currentBytes + savedBytes
            prefs[Keys.TOTAL_PHOTOS_DELETED] = newCount
            prefs[Keys.TOTAL_BYTES_SAVED] = newBytes
            updated = CumulativeStats(
                totalPhotosDeleted = newCount,
                totalBytesSaved = newBytes
            )
        }
        return updated
    }
}
