package com.swipy.gallery.cleaner.photos.viewmodel

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.data.gallery.DeleteExecutionResult
import com.swipy.gallery.cleaner.photos.data.gallery.MediaStoreRepository
import com.swipy.gallery.cleaner.photos.data.prefs.AppLanguage
import com.swipy.gallery.cleaner.photos.data.prefs.LanguagePreferences
import com.swipy.gallery.cleaner.photos.data.stats.StatsRepository
import com.swipy.gallery.cleaner.photos.domain.filters.DuplicateSimilarityScanner
import com.swipy.gallery.cleaner.photos.model.AlbumBucket
import com.swipy.gallery.cleaner.photos.model.CumulativeStats
import com.swipy.gallery.cleaner.photos.model.DeletionSessionSummary
import com.swipy.gallery.cleaner.photos.model.GalleryFilter
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SortOrder
import com.swipy.gallery.cleaner.photos.model.SwipeAction
import com.swipy.gallery.cleaner.photos.model.SwipeHistoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GalleryUiState(
    val hasPermission: Boolean = false,
    val isLoading: Boolean = false,
    val isScanningDuplicates: Boolean = false,
    val albums: List<AlbumBucket> = emptyList(),
    val activeFilter: GalleryFilter = GalleryFilter.AllPhotos,
    val activeSortOrder: SortOrder = SortOrder.DATE_NEWEST,
    val queue: List<PhotoItem> = emptyList(),
    val currentIndex: Int = 0,
    val markedForDeletion: List<PhotoItem> = emptyList(),
    val history: List<SwipeHistoryEntry> = emptyList(),
    val pendingDeleteIntentSender: IntentSender? = null,
    val lastSummary: DeletionSessionSummary? = null,
    val errorMessage: String? = null
) {
    val currentPhoto: PhotoItem? get() = queue.getOrNull(currentIndex)
    val nextPhoto: PhotoItem? get() = queue.getOrNull(currentIndex + 1)
    val isBatchComplete: Boolean get() = queue.isNotEmpty() && currentIndex >= queue.size
    val canUndo: Boolean get() = history.isNotEmpty() && currentIndex > 0
}

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val mediaStoreRepo = MediaStoreRepository(application)
    private val duplicateScanner = DuplicateSimilarityScanner(application)
    private val statsRepo = StatsRepository(application)
    private val languagePrefs = LanguagePreferences(application)

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    val cumulativeStats: StateFlow<CumulativeStats> = statsRepo.cumulativeStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CumulativeStats())

    val selectedLanguage: StateFlow<AppLanguage> = languagePrefs.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLanguage.SYSTEM)

    init {
        viewModelScope.launch {
            languagePrefs.syncInitialLocale()
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            languagePrefs.setLanguage(language)
        }
    }

    fun onPermissionGranted() {
        if (_uiState.value.hasPermission) return
        _uiState.update { it.copy(hasPermission = true) }
        loadAlbums()
    }

    fun loadAlbums() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val albums = mediaStoreRepo.getAlbums()
                _uiState.update { it.copy(albums = albums, isLoading = false) }
            } catch (e: Exception) {
                val fallback = getApplication<Application>().getString(R.string.error_load_albums)
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: fallback)
                }
            }
        }
    }

    fun selectFilter(filter: GalleryFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun selectSortOrder(sortOrder: SortOrder) {
        _uiState.update { it.copy(activeSortOrder = sortOrder) }
    }

    fun startSession(onReady: () -> Unit) {
        val filter = _uiState.value.activeFilter
        val sort = _uiState.value.activeSortOrder
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isScanningDuplicates = filter is GalleryFilter.DuplicateAndSimilar,
                    errorMessage = null
                )
            }
            try {
                val rawPhotos = mediaStoreRepo.getPhotos(filter, sort)
                val finalQueue = if (filter is GalleryFilter.DuplicateAndSimilar) {
                    duplicateScanner.findDuplicatesAndSimilar(rawPhotos)
                } else {
                    rawPhotos
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isScanningDuplicates = false,
                        queue = finalQueue,
                        currentIndex = 0,
                        markedForDeletion = emptyList(),
                        history = emptyList()
                    )
                }
                onReady()
            } catch (e: Exception) {
                val fallback = getApplication<Application>().getString(R.string.error_load_photos)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isScanningDuplicates = false,
                        errorMessage = e.localizedMessage ?: fallback
                    )
                }
            }
        }
    }

    /**
     * Physical Swipe LEFT -> mark current photo for deletion.
     */
    fun swipeLeftToDelete() {
        val state = _uiState.value
        val photo = state.currentPhoto ?: return
        _uiState.update {
            it.copy(
                currentIndex = it.currentIndex + 1,
                markedForDeletion = it.markedForDeletion + photo,
                history = it.history + SwipeHistoryEntry(photo, SwipeAction.DELETE)
            )
        }
    }

    /**
     * Physical Swipe RIGHT -> keep current photo.
     */
    fun swipeRightToKeep() {
        val state = _uiState.value
        val photo = state.currentPhoto ?: return
        _uiState.update {
            it.copy(
                currentIndex = it.currentIndex + 1,
                history = it.history + SwipeHistoryEntry(photo, SwipeAction.KEEP)
            )
        }
    }

    /**
     * Reverts the last swiped photo and restores it to the top of the stack.
     */
    fun undoLastSwipe() {
        val state = _uiState.value
        val last = state.history.lastOrNull() ?: return
        if (state.currentIndex <= 0) return

        val updatedMarked = if (last.action == SwipeAction.DELETE) {
            state.markedForDeletion.filterNot { it.id == last.photo.id }
        } else {
            state.markedForDeletion
        }

        _uiState.update {
            it.copy(
                currentIndex = (it.currentIndex - 1).coerceAtLeast(0),
                markedForDeletion = updatedMarked,
                history = it.history.dropLast(1)
            )
        }
    }

    /**
     * Toggles whether a photo is marked for deletion on the Final Review screen.
     */
    fun toggleRescuePhoto(photo: PhotoItem) {
        _uiState.update { state ->
            val exists = state.markedForDeletion.any { it.id == photo.id }
            val updated = if (exists) {
                state.markedForDeletion.filterNot { it.id == photo.id }
            } else {
                state.markedForDeletion + photo
            }
            state.copy(markedForDeletion = updated)
        }
    }

    /**
     * Executes permanent deletion via MediaStore.
     */
    fun executeDeletion(onCompleted: () -> Unit) {
        val targets = _uiState.value.markedForDeletion
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = mediaStoreRepo.deletePhotos(targets)) {
                is DeleteExecutionResult.Success -> {
                    val updatedStats = statsRepo.recordDeletion(result.deletedCount, result.deletedBytes)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            lastSummary = DeletionSessionSummary(
                                deletedCount = result.deletedCount,
                                savedBytes = result.deletedBytes,
                                cumulativeStats = updatedStats
                            ),
                            markedForDeletion = emptyList()
                        )
                    }
                    loadAlbums()
                    onCompleted()
                }
                is DeleteExecutionResult.RequiresConfirmation -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            pendingDeleteIntentSender = result.intentSender
                        )
                    }
                }
                is DeleteExecutionResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun onSystemDeleteConfirmed(onCompleted: () -> Unit) {
        val targets = _uiState.value.markedForDeletion
        val count = targets.size
        val bytes = targets.sumOf { it.sizeBytes }

        viewModelScope.launch {
            val updatedStats = statsRepo.recordDeletion(count, bytes)
            _uiState.update {
                it.copy(
                    pendingDeleteIntentSender = null,
                    lastSummary = DeletionSessionSummary(
                        deletedCount = count,
                        savedBytes = bytes,
                        cumulativeStats = updatedStats
                    ),
                    markedForDeletion = emptyList()
                )
            }
            loadAlbums()
            onCompleted()
        }
    }

    fun onSystemDeleteCancelled() {
        _uiState.update { it.copy(pendingDeleteIntentSender = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
