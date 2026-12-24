package dev.pixelslim.ui.screens.metadata

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.ImageMetadata
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.repository.SettingsRepository
import dev.pixelslim.ui.navigation.AppRoutes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@Immutable
data class MetadataEditorUiState(
    val image: MediaImage? = null,
    val draft: ImageMetadata = ImageMetadata(),
    val policy: AppExifPolicy = AppExifPolicy.KEEP_CAMERA_ONLY,
    val hasUnsavedChanges: Boolean = false,
)

@HiltViewModel
class MetadataEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val compressionRepository: CompressionRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val imageId: String = checkNotNull(savedStateHandle.get<String>(AppRoutes.ARG_IMAGE_ID))
    private val initialImage = compressionRepository.getImage(imageId)

    private val _uiState = MutableStateFlow(
        MetadataEditorUiState(
            image = initialImage,
            draft = initialImage?.metadata ?: ImageMetadata(),
            policy = settingsRepository.settings.value.defaultExifPolicy,
        )
    )
    val uiState: StateFlow<MetadataEditorUiState> = _uiState.asStateFlow()

    suspend fun loadThumbnail(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 256)

    fun setPolicy(policy: AppExifPolicy) {
        _uiState.update { state ->
            val updatedDraft = when (policy) {
                AppExifPolicy.STRIP_ALL -> state.draft.copy(includeGps = false)
                AppExifPolicy.KEEP_CAMERA_ONLY -> state.draft.copy(includeGps = false)
                AppExifPolicy.PRESERVE_ALL -> state.draft.copy(includeGps = state.draft.hasGps)
            }
            state.copy(policy = policy, draft = updatedDraft, hasUnsavedChanges = true)
        }
    }

    fun updateDraft(transform: (ImageMetadata) -> ImageMetadata) {
        _uiState.update { state ->
            state.copy(draft = transform(state.draft), hasUnsavedChanges = true)
        }
    }

    fun stripGpsLocation() {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(gpsLocation = null, includeGps = false),
                hasUnsavedChanges = true,
            )
        }
    }

    fun resetChanges() {
        val original = _uiState.value.image?.metadata ?: return
        _uiState.update { it.copy(draft = original, hasUnsavedChanges = false) }
    }

    fun saveMetadata() {
        val image = _uiState.value.image ?: return
        compressionRepository.updateMetadata(image.id, _uiState.value.draft)
        _uiState.update {
            it.copy(
                image = image.copy(metadata = it.draft),
                hasUnsavedChanges = false,
            )
        }
    }
}
