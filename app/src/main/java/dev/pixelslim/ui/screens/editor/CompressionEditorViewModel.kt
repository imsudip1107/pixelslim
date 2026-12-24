package dev.pixelslim.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.model.ProcessingState
import dev.pixelslim.data.repository.CompressionMapper
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.repository.SettingsRepository
import dev.pixelslim.data.repository.SizeEstimator
import dev.pixelslim.ui.navigation.AppRoutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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

@Immutable
data class CompressionEditorUiState(
    val image: MediaImage? = null,
    val config: CompressionConfig = CompressionConfig(),
    val widthText: String = "",
    val heightText: String = "",
    val estimatedWidth: Int = 0,
    val estimatedHeight: Int = 0,
    val estimatedBytes: Long = 0L,
    val estimatedSavedPercent: Float = 0f,
    val processingState: ProcessingState = ProcessingState.Idle,
    val appliedPresetName: String? = null,
    val keepOriginals: Boolean = true,
) {
    val isBusy: Boolean
        get() = processingState is ProcessingState.Loading || processingState is ProcessingState.Processing

    val compressionProgress: Float
        get() = (processingState as? ProcessingState.Processing)?.progress ?: 0f
}

@HiltViewModel
class CompressionEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val compressionRepository: CompressionRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val imageId: String = checkNotNull(savedStateHandle.get<String>(AppRoutes.ARG_IMAGE_ID))
    private val presetId: String? = savedStateHandle.get<String>(AppRoutes.ARG_PRESET)?.takeIf { it.isNotBlank() }

    private val initialImage = compressionRepository.getImage(imageId)
    private val initialPreset = compressionRepository.getPreset(presetId)
    private val defaults = settingsRepository.settings.value

    private val initialEdge = if (initialPreset != null) initialPreset.maxLongEdge else defaults.defaultMaxLongEdge
    private val initialDims = initialImage?.let {
        SizeEstimator.fitLongEdge(it.width, it.height, initialEdge)
    } ?: Pair(1920, 1080)

    private val initialConfig = (initialPreset?.config ?: CompressionConfig(
        format = defaults.defaultFormat,
        quality = defaults.defaultQuality,
        exifPolicy = defaults.defaultExifPolicy,
        autoOrient = defaults.autoOrient,
    )).copy(
        outputWidth = initialDims.first,
        outputHeight = initialDims.second,
    )

    private val configState = MutableStateFlow(initialConfig)
    private val widthTextState = MutableStateFlow(initialDims.first.toString())
    private val heightTextState = MutableStateFlow(initialDims.second.toString())
    private val _processingState = MutableStateFlow<ProcessingState>(ProcessingState.Idle)
    val processingState: StateFlow<ProcessingState> = _processingState

    private var compressionJob: Job? = null

    private val _completedRecordId = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val completedRecordId: SharedFlow<String> = _completedRecordId.asSharedFlow()

    val uiState: StateFlow<CompressionEditorUiState> = combine(
        compressionRepository.images,
        configState,
        widthTextState,
        heightTextState,
        _processingState,
        settingsRepository.settings,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val images = values[0] as List<MediaImage>
        val config = values[1] as CompressionConfig
        val wText = values[2] as String
        val hText = values[3] as String
        val procState = values[4] as ProcessingState
        val settings = values[5] as dev.pixelslim.data.model.AppSettings
        val img = images.firstOrNull { it.id == imageId }
        val estimate = img?.let { SizeEstimator.estimate(it, config) }

        CompressionEditorUiState(
            image = img,
            config = config,
            widthText = wText,
            heightText = hText,
            estimatedWidth = estimate?.outputWidth ?: 0,
            estimatedHeight = estimate?.outputHeight ?: 0,
            estimatedBytes = estimate?.estimatedBytes ?: 0L,
            estimatedSavedPercent = estimate?.savedPercent ?: 0f,
            processingState = procState,
            appliedPresetName = initialPreset?.title,
            keepOriginals = settings.keepOriginals,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CompressionEditorUiState(
            image = initialImage,
            config = initialConfig,
            widthText = initialDims.first.toString(),
            heightText = initialDims.second.toString(),
            appliedPresetName = initialPreset?.title,
            keepOriginals = defaults.keepOriginals,
        ),
    )

    fun setFormat(format: AppImageFormat) {
        configState.update { it.copy(format = format) }
    }

    fun setQuality(quality: Int) {
        configState.update { it.copy(quality = quality.coerceIn(0, 100)) }
    }

    fun setExifPolicy(policy: AppExifPolicy) {
        configState.update { it.copy(exifPolicy = policy) }
    }

    fun toggleAspectLock() {
        configState.update { it.copy(lockAspectRatio = !it.lockAspectRatio) }
    }

    fun onWidthTextChanged(raw: String) {
        widthTextState.value = raw
        val img = uiState.value.image ?: return
        val parsed = raw.toIntOrNull()?.takeIf { it > 0 } ?: return
        val clampedW = parsed.coerceAtMost(12_000)

        if (configState.value.lockAspectRatio) {
            val pairedH = SizeEstimator.heightForWidth(img.width, img.height, clampedW)
            heightTextState.value = pairedH.toString()
            configState.update { it.copy(outputWidth = clampedW, outputHeight = pairedH) }
        } else {
            configState.update { it.copy(outputWidth = clampedW) }
        }
    }

    fun onHeightTextChanged(raw: String) {
        heightTextState.value = raw
        val img = uiState.value.image ?: return
        val parsed = raw.toIntOrNull()?.takeIf { it > 0 } ?: return
        val clampedH = parsed.coerceAtMost(12_000)

        if (configState.value.lockAspectRatio) {
            val pairedW = SizeEstimator.widthForHeight(img.width, img.height, clampedH)
            widthTextState.value = pairedW.toString()
            configState.update { it.copy(outputWidth = pairedW, outputHeight = clampedH) }
        } else {
            configState.update { it.copy(outputHeight = clampedH) }
        }
    }

    fun applyEdgePreset(maxLongEdge: Int?) {
        val img = uiState.value.image ?: return
        val (w, h) = SizeEstimator.fitLongEdge(img.width, img.height, maxLongEdge)
        widthTextState.value = w.toString()
        heightTextState.value = h.toString()
        configState.update { it.copy(outputWidth = w, outputHeight = h) }
    }

    suspend fun loadPreviewBitmap(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 1024)

    fun dismissStatus() {
        if (!uiState.value.isBusy) {
            _processingState.value = ProcessingState.Idle
        }
    }

    fun cancelCompression() {
        compressionJob?.cancel()
    }

    fun startCompression() {
        val image = uiState.value.image ?: return
        if (uiState.value.isBusy) return

        compressionJob?.cancel()
        compressionJob = viewModelScope.launch {
            _processingState.value = ProcessingState.Loading("Preparing ${image.fileName}…")
            try {
                val record = compressionRepository.compressSingle(
                    image = image,
                    config = configState.value,
                    outputPrefix = settingsRepository.settings.value.outputPrefix,
                    onProgress = { progress ->
                        _processingState.value = ProcessingState.Processing(
                            progress = progress,
                            currentIndex = 1,
                            totalCount = 1,
                            currentFileName = image.fileName,
                        )
                    },
                )
                _processingState.value = ProcessingState.Success(
                    records = listOf(record),
                    totalOriginalBytes = record.originalSizeBytes,
                    totalCompressedBytes = record.outputSizeBytes,
                    totalSavedBytes = record.spaceSavedBytes,
                    compressionPercent = record.spaceSavedPercent,
                    totalDurationMillis = record.processingTimeMillis,
                    outputLocations = listOfNotNull(record.outputDisplayPath),
                    warnings = record.warnings,
                )
                _completedRecordId.tryEmit(record.id)
            } catch (_: CancellationException) {
                _processingState.value = ProcessingState.Cancelled(completedCount = 0, totalCount = 1)
            } catch (e: Throwable) {
                _processingState.value = ProcessingState.Error(
                    message = CompressionMapper.toUserMessage(e),
                    recoverable = true,
                    causeType = e::class.java.simpleName,
                )
            }
        }
    }

    override fun onCleared() {
        compressionJob?.cancel()
        super.onCleared()
    }
}
