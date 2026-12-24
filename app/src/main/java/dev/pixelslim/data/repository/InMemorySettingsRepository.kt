package dev.pixelslim.data.repository

import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.AppSettings
import dev.pixelslim.data.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory reactive [SettingsRepository] (ready to swap for DataStore in production).
 */
@Singleton
class InMemorySettingsRepository @Inject constructor() : SettingsRepository {

    private val _settings = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    override fun setThemeMode(mode: ThemeMode) {
        _settings.update { it.copy(themeMode = mode) }
    }

    override fun setDynamicColor(enabled: Boolean) {
        _settings.update { it.copy(dynamicColor = enabled) }
    }

    override fun setDefaultFormat(format: AppImageFormat) {
        _settings.update { it.copy(defaultFormat = format) }
    }

    override fun setDefaultQuality(quality: Int) {
        _settings.update { it.copy(defaultQuality = quality.coerceIn(0, 100)) }
    }

    override fun setDefaultMaxLongEdge(maxEdge: Int?) {
        _settings.update { it.copy(defaultMaxLongEdge = maxEdge) }
    }

    override fun setDefaultExifPolicy(policy: AppExifPolicy) {
        _settings.update { it.copy(defaultExifPolicy = policy) }
    }

    override fun setAutoOrient(enabled: Boolean) {
        _settings.update { it.copy(autoOrient = enabled) }
    }

    override fun setKeepOriginals(enabled: Boolean) {
        _settings.update { it.copy(keepOriginals = enabled) }
    }

    override fun setOutputPrefix(prefix: String) {
        _settings.update { it.copy(outputPrefix = prefix) }
    }

    override fun clearMockCache() {
        _settings.update { it.copy(cacheSizeBytes = 0L) }
    }
}
