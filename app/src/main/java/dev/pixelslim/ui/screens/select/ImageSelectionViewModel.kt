package dev.pixelslim.ui.screens.select

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.storage.MediaUriInspector
import dev.pixelslim.ui.navigation.AppRoutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class GalleryFilter(val label: String) {
    ALL("All"),
    LARGE("Large (>4 MB)"),
    JPEG("JPEG"),
    PNG("PNG"),
    WEBP("WebP"),
    WITH_GPS("Has GPS"),
}

@Immutable
data class ImageSelectionUiState(
    val isBatchMode: Boolean = false,
    val activePresetId: String? = null,
    val activePresetTitle: String? = null,
    val activeFilter: GalleryFilter = GalleryFilter.ALL,
    val visibleImages: List<MediaImage> = emptyList(),
    val selectedIds: List<String> = emptyList(),
    val selectedTotalBytes: Long = 0L,
    val isImportingUris: Boolean = false,
)

@HiltViewModel
class ImageSelectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val compressionRepository: CompressionRepository,
    private val mediaUriInspector: MediaUriInspector,
) : ViewModel() {

    private val initialBatchMode = savedStateHandle.get<String>(AppRoutes.ARG_MODE) == AppRoutes.MODE_BATCH
    private val presetId: String? = savedStateHandle.get<String>(AppRoutes.ARG_PRESET)?.takeIf { it.isNotBlank() }

    private val isBatchMode = MutableStateFlow(initialBatchMode)
    private val activeFilter = MutableStateFlow(GalleryFilter.ALL)
    private val isImportingUris = MutableStateFlow(false)
    private val selectedIds = MutableStateFlow(
        if (initialBatchMode) compressionRepository.batchSelectionIds.value else emptyList()
    )

    private val _errorMessages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val errorMessages: SharedFlow<String> = _errorMessages.asSharedFlow()

    val uiState: StateFlow<ImageSelectionUiState> = combine(
        compressionRepository.images,
        isBatchMode,
        activeFilter,
        selectedIds,
        isImportingUris,
    ) { allImages, batch, filter, selected, importing ->
        val filtered = when (filter) {
            GalleryFilter.ALL -> allImages
            GalleryFilter.LARGE -> allImages.filter { it.isLarge }
            GalleryFilter.JPEG -> allImages.filter { it.formatLabel == "JPEG" }
            GalleryFilter.PNG -> allImages.filter { it.formatLabel == "PNG" }
            GalleryFilter.WEBP -> allImages.filter { it.formatLabel == "WEBP" }
            GalleryFilter.WITH_GPS -> allImages.filter { it.metadata.hasGps }
        }
        val validSelected = selected.filter { id -> allImages.any { it.id == id } }
        val totalBytes = allImages.filter { it.id in validSelected }.sumOf { it.sizeBytes }

        ImageSelectionUiState(
            isBatchMode = batch,
            activePresetId = presetId,
            activePresetTitle = compressionRepository.getPreset(presetId)?.title,
            activeFilter = filter,
            visibleImages = filtered,
            selectedIds = validSelected,
            selectedTotalBytes = totalBytes,
            isImportingUris = importing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ImageSelectionUiState(isBatchMode = initialBatchMode, activePresetId = presetId),
    )

    fun setBatchMode(batch: Boolean) {
        isBatchMode.value = batch
        if (!batch && selectedIds.value.size > 1) {
            selectedIds.value = listOf(selectedIds.value.first())
        }
    }

    fun setFilter(filter: GalleryFilter) {
        activeFilter.value = filter
    }

    fun toggleImageSelection(imageId: String) {
        selectedIds.update { current ->
            if (!isBatchMode.value) {
                if (current == listOf(imageId)) emptyList() else listOf(imageId)
            } else {
                if (imageId in current) current.filterNot { it == imageId } else current + imageId
            }
        }
    }

    fun selectAllVisible() {
        if (!isBatchMode.value) return
        selectedIds.value = uiState.value.visibleImages.map { it.id }
    }

    fun clearSelection() {
        selectedIds.value = emptyList()
    }

    fun commitBatchSelection() {
        compressionRepository.setBatchSelection(uiState.value.selectedIds)
    }

    suspend fun loadThumbnail(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 320)

    /**
     * Loads opt-in sample photos with real rendered bounds and measured baseline sizes so
     * users without local photos can still test the full engine honestly.
     */
    fun loadSamplePhotos() {
        if (isImportingUris.value) return
        viewModelScope.launch {
            isImportingUris.value = true
            try {
                compressionRepository.loadSamplePhotos()
            } finally {
                isImportingUris.value = false
            }
        }
    }

    /**
     * Safely validates and imports real device photo [Uri]s on `Dispatchers.IO`,
     * extracting actual dimensions, file size, MIME type, and EXIF metadata.
     */
    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return

        viewModelScope.launch {
            isImportingUris.value = true
            val imported = mutableListOf<MediaImage>()
            var failureCount = 0
            var lastError: String? = null

            try {
                uris.forEachIndexed { index, uri ->
                    try {
                        val image = mediaUriInspector.inspect(uri, fallbackStyleIndex = index + 3)
                        imported += image
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        failureCount++
                        lastError = e.message
                    }
                }

                if (imported.isNotEmpty()) {
                    compressionRepository.addPickedImages(imported)
                    selectedIds.update { existing ->
                        if (isBatchMode.value) {
                            (imported.map { it.id } + existing).distinct()
                        } else {
                            listOf(imported.first().id)
                        }
                    }
                }

                if (failureCount > 0) {
                    val msg = if (failureCount == 1 && !lastError.isNullOrBlank()) {
                        lastError
                    } else {
                        "Skipped $failureCount unreadable image(s)."
                    }
                    _errorMessages.tryEmit(msg)
                }
            } finally {
                isImportingUris.value = false
            }
        }
    }
}
