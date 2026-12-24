package dev.pixelslim.ui.screens.batch

import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.BatchItemStatus
import dev.pixelslim.data.model.BatchQueueItem
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ProcessingState
import dev.pixelslim.data.model.ReplaceEligibility
import dev.pixelslim.data.repository.CompressionMapper
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.repository.SettingsRepository
import dev.pixelslim.data.repository.SizeEstimator
import dev.pixelslim.data.storage.LegacyDeleteResult
import dev.pixelslim.data.storage.OriginalReplaceHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.max

@Immutable
data class BatchReplaceSummary(
    val eligibleTargets: List<Pair<String, Uri>> = emptyList(),
    val skippedUnavailableCount: Int = 0,
    val replacedCount: Int = 0,
    val usesSystemTrash: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
) {
    val eligibleCount: Int get() = eligibleTargets.size
}

@Immutable
data class BatchCompressionUiState(
    val items: List<BatchQueueItem> = emptyList(),
    val format: AppImageFormat = AppImageFormat.JPEG,
    val quality: Int = 80,
    val maxLongEdge: Int? = 1920,
    val exifPolicy: AppExifPolicy = AppExifPolicy.KEEP_CAMERA_ONLY,
    val processingState: ProcessingState = ProcessingState.Idle,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val totalOriginalBytes: Long = 0L,
    val totalEstimatedOrActualBytes: Long = 0L,
    val totalDurationMillis: Long = 0L,
    val overallProgress: Float = 0f,
    val allFinished: Boolean = false,
    val replaceSummary: BatchReplaceSummary = BatchReplaceSummary(),
    val autoPromptReplacePending: Boolean = false,
) {
    val isRunning: Boolean
        get() = processingState is ProcessingState.Loading || processingState is ProcessingState.Processing

    val isPaused: Boolean
        get() = processingState is ProcessingState.Cancelled
}

@HiltViewModel
class BatchCompressionViewModel @Inject constructor(
    private val compressionRepository: CompressionRepository,
    private val settingsRepository: SettingsRepository,
    private val originalReplaceHelper: OriginalReplaceHelper,
) : ViewModel() {

    private val defaults = settingsRepository.settings.value
    private var batchJob: Job? = null

    private val _uiState = MutableStateFlow(
        BatchCompressionUiState(
            format = defaults.defaultFormat,
            quality = defaults.defaultQuality,
            maxLongEdge = defaults.defaultMaxLongEdge,
            exifPolicy = defaults.defaultExifPolicy,
        )
    )
    val uiState: StateFlow<BatchCompressionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                compressionRepository.images,
                compressionRepository.batchSelectionIds,
            ) { allImages, selectedIds ->
                val byId = allImages.associateBy { it.id }
                selectedIds.mapNotNull { byId[it] }
            }.collect { selectedImages ->
                _uiState.update { current ->
                    val existingMap = current.items.associateBy { it.image.id }
                    val updatedItems = selectedImages.map { img ->
                        val prev = existingMap[img.id]
                        val cfg = buildConfigFor(img.width, img.height, current)
                        val est = SizeEstimator.estimate(img, cfg).estimatedBytes
                        prev?.copy(image = img, estimatedOutputBytes = est)
                            ?: BatchQueueItem(image = img, estimatedOutputBytes = est)
                    }
                    recalculate(current.copy(items = updatedItems))
                }
            }
        }
    }

    fun setFormat(format: AppImageFormat) {
        updateSettingsAndEstimates { it.copy(format = format) }
    }

    fun setQuality(quality: Int) {
        updateSettingsAndEstimates { it.copy(quality = quality.coerceIn(0, 100)) }
    }

    fun setMaxLongEdge(edge: Int?) {
        updateSettingsAndEstimates { it.copy(maxLongEdge = edge) }
    }

    fun setExifPolicy(policy: AppExifPolicy) {
        updateSettingsAndEstimates { it.copy(exifPolicy = policy) }
    }

    fun removeItem(imageId: String) {
        if (_uiState.value.isRunning) return
        compressionRepository.removeFromBatch(imageId)
    }

    suspend fun loadThumbnail(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 200)

    fun startBatch() {
        if (_uiState.value.isRunning) return
        if (_uiState.value.items.isEmpty()) return

        batchJob?.cancel()
        _uiState.update { state ->
            val resetItems = state.items.map { item ->
                if (item.status == BatchItemStatus.COMPLETED) item
                else item.copy(status = BatchItemStatus.QUEUED, progress = 0f, errorMessage = null)
            }
            recalculate(
                state.copy(
                    items = resetItems,
                    processingState = ProcessingState.Loading("Preparing ${resetItems.size} image(s)…"),
                )
            )
        }

        batchJob = viewModelScope.launch {
            val batchStartMs = SystemClock.elapsedRealtime()
            val pendingIds = _uiState.value.items
                .filter { it.status != BatchItemStatus.COMPLETED }
                .map { it.image.id }
            val totalQueue = _uiState.value.items.size
            val completedRecords = mutableListOf<CompressionRecord>()
            var lastErrorMessage: String? = null

            try {
                pendingIds.forEachIndexed { queueOffset, id ->
                    coroutineContext.ensureActive()
                    val currentState = _uiState.value
                    val item = currentState.items.firstOrNull { it.image.id == id } ?: return@forEachIndexed
                    val displayIndex = currentState.completedCount + 1

                    updateItem(id) { it.copy(status = BatchItemStatus.PROCESSING, progress = 0.05f, errorMessage = null) }
                    _uiState.update {
                        it.copy(
                            processingState = ProcessingState.Processing(
                                progress = it.overallProgress,
                                currentIndex = displayIndex.coerceAtMost(totalQueue),
                                totalCount = totalQueue,
                                currentFileName = item.image.fileName,
                            )
                        )
                    }

                    val config = buildConfigFor(item.image.width, item.image.height, currentState)
                    try {
                        val record = compressionRepository.compressSingle(
                            image = item.image,
                            config = config,
                            outputPrefix = settingsRepository.settings.value.outputPrefix,
                            onProgress = { progress ->
                                updateItem(id) { it.copy(progress = progress) }
                                _uiState.update { st ->
                                    st.copy(
                                        processingState = ProcessingState.Processing(
                                            progress = st.overallProgress,
                                            currentIndex = displayIndex.coerceAtMost(totalQueue),
                                            totalCount = totalQueue,
                                            currentFileName = item.image.fileName,
                                        )
                                    )
                                }
                            },
                        )
                        completedRecords += record
                        updateItem(id) {
                            it.copy(
                                status = BatchItemStatus.COMPLETED,
                                progress = 1f,
                                resultRecord = record,
                                errorMessage = null,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // Per-item error isolation: keep processing the rest of the batch!
                        val message = CompressionMapper.toUserMessage(e)
                        lastErrorMessage = message
                        updateItem(id) {
                            it.copy(
                                status = BatchItemStatus.FAILED,
                                progress = 0f,
                                errorMessage = message,
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { state ->
                    val updated = state.items.map { item ->
                        if (item.status == BatchItemStatus.PROCESSING) {
                            item.copy(status = BatchItemStatus.QUEUED, progress = 0f)
                        } else {
                            item
                        }
                    }
                    val doneCount = updated.count { it.status == BatchItemStatus.COMPLETED }
                    recalculate(
                        state.copy(
                            items = updated,
                            processingState = ProcessingState.Cancelled(
                                completedCount = doneCount,
                                totalCount = updated.size,
                            ),
                        )
                    )
                }
                return@launch
            }

            val totalElapsedMs = max(1L, SystemClock.elapsedRealtime() - batchStartMs)
            val capturedError = lastErrorMessage
            val completedAll = _uiState.value.items.mapNotNull { it.resultRecord }
            val replaceSummary = computeBatchReplaceSummary(completedAll)
            val shouldAutoPrompt = !settingsRepository.settings.value.keepOriginals && replaceSummary.eligibleCount > 0

            _uiState.update { state ->
                val allDoneRecords = state.items.mapNotNull { it.resultRecord }
                val totalOrig = allDoneRecords.sumOf { it.originalSizeBytes }
                val totalOut = allDoneRecords.sumOf { it.outputSizeBytes }
                val totalSaved = (totalOrig - totalOut).coerceAtLeast(0L)
                val pct = if (totalOrig > 0L) (totalSaved.toFloat() / totalOrig.toFloat()) * 100f else 0f

                val finalState = if (allDoneRecords.isEmpty() && capturedError != null) {
                    ProcessingState.Error(
                        message = capturedError,
                        recoverable = true,
                    )
                } else {
                    ProcessingState.Success(
                        records = allDoneRecords,
                        totalOriginalBytes = totalOrig,
                        totalCompressedBytes = totalOut,
                        totalSavedBytes = totalSaved,
                        compressionPercent = pct,
                        totalDurationMillis = totalElapsedMs,
                        outputLocations = allDoneRecords.mapNotNull { it.outputDisplayPath }.distinct(),
                        warnings = if (state.failedCount > 0) {
                            listOf("${state.failedCount} item(s) failed — tap Retry on failed rows.")
                        } else {
                            emptyList()
                        },
                    )
                }
                recalculate(
                    state.copy(
                        processingState = finalState,
                        totalDurationMillis = totalElapsedMs,
                        replaceSummary = replaceSummary,
                        autoPromptReplacePending = shouldAutoPrompt,
                    )
                )
            }
        }
    }

    fun consumeAutoPromptReplace() {
        _uiState.update { it.copy(autoPromptReplacePending = false) }
    }

    fun buildBatchTrashIntentSender(targets: List<Pair<String, Uri>>): IntentSender? =
        originalReplaceHelper.buildTrashIntentSender(targets.map { it.second })

    suspend fun deleteLegacyBatchOriginals(targets: List<Pair<String, Uri>>): Pair<List<String>, String?> {
        val deletedIds = mutableListOf<String>()
        var firstError: String? = null
        targets.forEach { (recordId, uri) ->
            when (val result = originalReplaceHelper.deleteLegacyOriginal(uri)) {
                LegacyDeleteResult.Deleted -> deletedIds += recordId
                is LegacyDeleteResult.NeedsConsent -> {
                    if (firstError == null) {
                        firstError = "Android 10 requires per-photo confirmation. Open each photo in Before & After to delete it."
                    }
                }
                is LegacyDeleteResult.Failed -> {
                    if (firstError == null) firstError = result.message
                }
            }
        }
        return Pair(deletedIds, firstError)
    }

    fun onOriginalsReplaced(recordIds: List<String>) {
        if (recordIds.isEmpty()) return
        compressionRepository.markOriginalsReplaced(recordIds)
        val idSet = recordIds.toSet()
        _uiState.update { state ->
            val remaining = state.replaceSummary.eligibleTargets.filterNot { it.first in idSet }
            val updatedItems = state.items.map { item ->
                val rec = item.resultRecord
                if (rec != null && rec.id in idSet) {
                    item.copy(resultRecord = rec.copy(originalReplaced = true, shouldAutoPromptReplace = false))
                } else {
                    item
                }
            }
            state.copy(
                items = updatedItems,
                replaceSummary = state.replaceSummary.copy(
                    eligibleTargets = remaining,
                    replacedCount = state.replaceSummary.replacedCount + recordIds.size,
                ),
            )
        }
    }

    private suspend fun computeBatchReplaceSummary(records: List<CompressionRecord>): BatchReplaceSummary {
        val eligible = mutableListOf<Pair<String, Uri>>()
        var skippedUnavailable = 0
        var replaced = 0
        records.forEach { rec ->
            when (val el = originalReplaceHelper.resolveEligibility(rec)) {
                is ReplaceEligibility.Eligible -> {
                    if (el.isOutputSmaller) {
                        eligible += Pair(rec.id, el.targetUri)
                    } else {
                        skippedUnavailable++
                    }
                }
                is ReplaceEligibility.Unavailable -> {
                    if (el.isAlreadyReplaced) {
                        replaced++
                    } else if (!el.isSample) {
                        skippedUnavailable++
                    }
                }
                ReplaceEligibility.Checking -> Unit
            }
        }
        return BatchReplaceSummary(
            eligibleTargets = eligible,
            skippedUnavailableCount = skippedUnavailable,
            replacedCount = replaced,
            usesSystemTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
        )
    }

    fun pauseOrCancelBatch() {
        batchJob?.cancel()
    }

    fun retryItem(imageId: String) {
        if (_uiState.value.isRunning) return
        updateItem(imageId) { it.copy(status = BatchItemStatus.QUEUED, progress = 0f, errorMessage = null) }
        startBatch()
    }

    fun resetStatuses() {
        if (_uiState.value.isRunning) return
        _uiState.update { state ->
            val reset = state.items.map {
                it.copy(status = BatchItemStatus.QUEUED, progress = 0f, resultRecord = null, errorMessage = null)
            }
            recalculate(
                state.copy(
                    items = reset,
                    processingState = ProcessingState.Idle,
                    totalDurationMillis = 0L,
                    replaceSummary = BatchReplaceSummary(),
                    autoPromptReplacePending = false,
                )
            )
        }
    }

    private fun updateSettingsAndEstimates(transform: (BatchCompressionUiState) -> BatchCompressionUiState) {
        _uiState.update { current ->
            val next = transform(current)
            val reEstimated = next.items.map { item ->
                val cfg = buildConfigFor(item.image.width, item.image.height, next)
                item.copy(estimatedOutputBytes = SizeEstimator.estimate(item.image, cfg).estimatedBytes)
            }
            recalculate(next.copy(items = reEstimated))
        }
    }

    private fun updateItem(imageId: String, transform: (BatchQueueItem) -> BatchQueueItem) {
        _uiState.update { state ->
            val updated = state.items.map { if (it.image.id == imageId) transform(it) else it }
            recalculate(state.copy(items = updated))
        }
    }

    private fun buildConfigFor(srcW: Int, srcH: Int, state: BatchCompressionUiState): CompressionConfig {
        val (w, h) = SizeEstimator.fitLongEdge(srcW, srcH, state.maxLongEdge)
        return CompressionConfig(
            format = state.format,
            quality = state.quality,
            outputWidth = w,
            outputHeight = h,
            exifPolicy = state.exifPolicy,
            autoOrient = settingsRepository.settings.value.autoOrient,
        )
    }

    private fun recalculate(state: BatchCompressionUiState): BatchCompressionUiState {
        val completed = state.items.count { it.status == BatchItemStatus.COMPLETED }
        val failed = state.items.count { it.status == BatchItemStatus.FAILED }
        val totalOriginal = state.items.sumOf { item ->
            item.resultRecord?.originalSizeBytes ?: item.image.sizeBytes
        }
        val totalOut = state.items.sumOf { item ->
            item.resultRecord?.outputSizeBytes ?: item.estimatedOutputBytes
        }
        val overallProgress = if (state.items.isEmpty()) {
            0f
        } else {
            state.items.sumOf { item ->
                when (item.status) {
                    BatchItemStatus.COMPLETED -> 1.0
                    BatchItemStatus.PROCESSING -> item.progress.toDouble()
                    else -> 0.0
                }
            }.toFloat() / state.items.size.toFloat()
        }
        val finished = state.items.isNotEmpty() && !state.isRunning &&
            state.items.all { it.status == BatchItemStatus.COMPLETED || it.status == BatchItemStatus.SKIPPED }

        return state.copy(
            completedCount = completed,
            failedCount = failed,
            totalOriginalBytes = totalOriginal,
            totalEstimatedOrActualBytes = totalOut,
            overallProgress = overallProgress,
            allFinished = finished,
        )
    }

    override fun onCleared() {
        batchJob?.cancel()
        super.onCleared()
    }
}
