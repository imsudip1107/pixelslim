package dev.pixelslim.ui.screens.comparison

import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ReplaceEligibility
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.storage.LegacyDeleteResult
import dev.pixelslim.data.storage.OriginalReplaceHelper
import dev.pixelslim.ui.components.ComparisonMode
import dev.pixelslim.ui.navigation.AppRoutes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ComparisonUiState(
    val record: CompressionRecord? = null,
    val viewMode: ComparisonMode = ComparisonMode.SPLIT,
    val replaceEligibility: ReplaceEligibility = ReplaceEligibility.Checking,
    val autoPromptPending: Boolean = false,
)

@HiltViewModel
class ComparisonViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val compressionRepository: CompressionRepository,
    private val originalReplaceHelper: OriginalReplaceHelper,
) : ViewModel() {

    private val recordId: String = checkNotNull(savedStateHandle.get<String>(AppRoutes.ARG_RECORD_ID))
    private val viewMode = MutableStateFlow(ComparisonMode.SPLIT)
    private val replaceEligibility = MutableStateFlow<ReplaceEligibility>(ReplaceEligibility.Checking)

    init {
        viewModelScope.launch {
            compressionRepository.history
                .map { history -> history.firstOrNull { it.id == recordId } }
                .distinctUntilChanged { old, new ->
                    old?.id == new?.id &&
                        old?.originalReplaced == new?.originalReplaced &&
                        old?.originalUriString == new?.originalUriString &&
                        old?.outputUriString == new?.outputUriString
                }
                .collect { record ->
                    replaceEligibility.value = if (record == null) {
                        ReplaceEligibility.Unavailable("Result unavailable.", isSample = true)
                    } else {
                        originalReplaceHelper.resolveEligibility(record)
                    }
                }
        }
    }

    val uiState: StateFlow<ComparisonUiState> = combine(
        compressionRepository.history,
        viewMode,
        replaceEligibility,
    ) { history, mode, eligibility ->
        val record = history.firstOrNull { it.id == recordId }
        ComparisonUiState(
            record = record,
            viewMode = mode,
            replaceEligibility = eligibility,
            autoPromptPending = record?.shouldAutoPromptReplace == true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ComparisonUiState(record = compressionRepository.getRecord(recordId)),
    )

    fun setViewMode(mode: ComparisonMode) {
        viewMode.value = mode
    }

    fun consumeAutoPrompt() {
        compressionRepository.consumeAutoPromptReplace(recordId)
    }

    fun buildTrashIntentSender(targetUri: Uri): IntentSender? =
        originalReplaceHelper.buildTrashIntentSender(listOf(targetUri))

    suspend fun deleteLegacyOriginal(targetUri: Uri): LegacyDeleteResult =
        originalReplaceHelper.deleteLegacyOriginal(targetUri)

    fun onOriginalReplaced() {
        compressionRepository.markOriginalsReplaced(listOf(recordId))
    }

    suspend fun loadPreviewBitmap(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 1280)
}
