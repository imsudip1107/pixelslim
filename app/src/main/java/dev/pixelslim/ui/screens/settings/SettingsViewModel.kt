package dev.pixelslim.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.AppSettings
import dev.pixelslim.data.model.ThemeMode
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val compressionRepository: CompressionRepository,
) : ViewModel() {

    private val cacheBytes = MutableStateFlow(compressionRepository.getCacheSizeBytes())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        cacheBytes,
    ) { settings, actualCacheBytes ->
        SettingsUiState(settings = settings.copy(cacheSizeBytes = actualCacheBytes))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(
            settings = settingsRepository.settings.value.copy(cacheSizeBytes = cacheBytes.value),
        ),
    )

    fun setThemeMode(mode: ThemeMode) = settingsRepository.setThemeMode(mode)
    fun setDynamicColor(enabled: Boolean) = settingsRepository.setDynamicColor(enabled)
    fun setDefaultFormat(format: AppImageFormat) = settingsRepository.setDefaultFormat(format)
    fun setDefaultQuality(quality: Int) = settingsRepository.setDefaultQuality(quality)
    fun setDefaultMaxLongEdge(edge: Int?) = settingsRepository.setDefaultMaxLongEdge(edge)
    fun setDefaultExifPolicy(policy: AppExifPolicy) = settingsRepository.setDefaultExifPolicy(policy)
    fun setAutoOrient(enabled: Boolean) = settingsRepository.setAutoOrient(enabled)
    fun setKeepOriginals(enabled: Boolean) = settingsRepository.setKeepOriginals(enabled)
    fun setOutputPrefix(prefix: String) = settingsRepository.setOutputPrefix(prefix)

    fun clearCache(): Long {
        val freed = compressionRepository.clearCache()
        settingsRepository.resetCacheSize()
        cacheBytes.value = compressionRepository.getCacheSizeBytes()
        return freed
    }
}
