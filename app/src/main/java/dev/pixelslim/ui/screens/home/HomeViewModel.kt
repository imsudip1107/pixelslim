package dev.pixelslim.ui.screens.home

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.CompressionPreset
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ThemeMode
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class HomeUiState(
    val totalBytesSaved: Long = 0L,
    val totalOriginalBytes: Long = 0L,
    val totalCompressedCount: Int = 0,
    val averageReductionPercent: Float = 0f,
    val presets: List<CompressionPreset> = emptyList(),
    val recentRecords: List<CompressionRecord> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val compressionRepository: CompressionRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        compressionRepository.history,
        settingsRepository.settings,
    ) { history, settings ->
        val totalOriginal = history.sumOf { it.originalSizeBytes }
        val totalSaved = history.sumOf { it.spaceSavedBytes }
        val avgPercent = if (totalOriginal > 0L) {
            (totalSaved.toFloat() / totalOriginal.toFloat()) * 100f
        } else {
            0f
        }

        HomeUiState(
            totalBytesSaved = totalSaved,
            totalOriginalBytes = totalOriginal,
            totalCompressedCount = history.size,
            averageReductionPercent = avgPercent,
            presets = compressionRepository.presets,
            recentRecords = history.take(4),
            themeMode = settings.themeMode,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(presets = compressionRepository.presets),
    )

    suspend fun loadThumbnail(uriString: String?): Bitmap? =
        compressionRepository.loadPreviewBitmap(uriString, maxDimension = 200)

    fun cycleThemeMode() {
        val next = when (uiState.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        settingsRepository.setThemeMode(next)
    }
}
