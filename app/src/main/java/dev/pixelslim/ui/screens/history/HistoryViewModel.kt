package dev.pixelslim.ui.screens.history

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.ui.components.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class HistoryFormatFilter(val label: String) {
    ALL("All"),
    JPEG("JPEG"),
    PNG("PNG"),
    WEBP("WebP"),
}

@Immutable
data class HistoryUiState(
    val searchQuery: String = "",
    val formatFilter: HistoryFormatFilter = HistoryFormatFilter.ALL,
    val groupedRecords: Map<String, List<CompressionRecord>> = emptyMap(),
    val totalCount: Int = 0,
    val totalBytesSaved: Long = 0L,
    val averageReductionPercent: Float = 0f,
    val hasAnyRecords: Boolean = false,
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val compressionRepository: CompressionRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val formatFilter = MutableStateFlow(HistoryFormatFilter.ALL)

    val uiState: StateFlow<HistoryUiState> = combine(
        compressionRepository.history,
        searchQuery,
        formatFilter,
    ) { allRecords, query, filter ->
        val filtered = allRecords.filter { rec ->
            val matchesQuery = query.isBlank() ||
                rec.fileName.contains(query, ignoreCase = true) ||
                rec.outputFileName.contains(query, ignoreCase = true)
            val matchesFormat = when (filter) {
                HistoryFormatFilter.ALL -> true
                HistoryFormatFilter.JPEG -> rec.outputFormat == AppImageFormat.JPEG
                HistoryFormatFilter.PNG -> rec.outputFormat == AppImageFormat.PNG
                HistoryFormatFilter.WEBP ->
                    rec.outputFormat == AppImageFormat.WEBP_LOSSY ||
                        rec.outputFormat == AppImageFormat.WEBP_LOSSLESS
            }
            matchesQuery && matchesFormat
        }.sortedByDescending { it.completedAtMillis }

        val grouped = filtered.groupBy { Formatters.formatRelativeDayGroup(it.completedAtMillis) }
        val totalOrig = filtered.sumOf { it.originalSizeBytes }
        val totalSaved = filtered.sumOf { it.spaceSavedBytes }
        val avgPct = if (totalOrig > 0L) (totalSaved.toFloat() / totalOrig.toFloat()) * 100f else 0f

        HistoryUiState(
            searchQuery = query,
            formatFilter = filter,
            groupedRecords = grouped,
            totalCount = filtered.size,
            totalBytesSaved = totalSaved,
            averageReductionPercent = avgPct,
            hasAnyRecords = allRecords.isNotEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(),
    )

    suspend fun loadThumbnail(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 200)

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setFormatFilter(filter: HistoryFormatFilter) {
        formatFilter.value = filter
    }

    fun deleteRecord(recordId: String): CompressionRecord? {
        val removed = compressionRepository.getRecord(recordId)
        compressionRepository.deleteHistoryRecord(recordId)
        return removed
    }

    fun restoreRecord(record: CompressionRecord) {
        compressionRepository.restoreHistoryRecord(record)
    }

    fun clearAllHistory() {
        compressionRepository.clearHistory()
    }
}
