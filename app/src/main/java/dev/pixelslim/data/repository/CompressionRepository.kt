package dev.pixelslim.data.repository

import android.graphics.Bitmap
import dev.pixelslim.data.model.AppSettings
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.CompressionPreset
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ImageMetadata
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.model.ThemeMode
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for image catalog, selection state, metadata editing, history, and compression execution.
 */
interface CompressionRepository {
    val images: StateFlow<List<MediaImage>>
    val history: StateFlow<List<CompressionRecord>>
    val batchSelectionIds: StateFlow<List<String>>
    val presets: List<CompressionPreset>

    fun getImage(imageId: String): MediaImage?
    fun getRecord(recordId: String): CompressionRecord?
    fun getPreset(presetId: String?): CompressionPreset?

    fun addPickedImages(newImages: List<MediaImage>)
    fun setBatchSelection(imageIds: List<String>)
    fun removeFromBatch(imageId: String)

    fun updateMetadata(imageId: String, metadata: ImageMetadata)

    suspend fun compressSingle(
        image: MediaImage,
        config: CompressionConfig,
        outputPrefix: String = "slim_",
        onProgress: (Float) -> Unit = {},
    ): CompressionRecord

    suspend fun loadPreviewBitmap(uriString: String?, maxDimension: Int = 1024): Bitmap? = null
    fun getCacheSizeBytes(): Long = 0L
    fun clearCache(): Long = 0L

    suspend fun loadSamplePhotos(): Int = 0

    fun deleteHistoryRecord(recordId: String)
    fun restoreHistoryRecord(record: CompressionRecord) {}
    fun markOriginalsReplaced(recordIds: Collection<String>) {}
    fun consumeAutoPromptReplace(recordId: String) {}
    fun clearHistory()
}

/**
 * Contract for reactive user preferences.
 */
interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    fun setThemeMode(mode: ThemeMode)
    fun setDynamicColor(enabled: Boolean)
    fun setDefaultFormat(format: AppImageFormat)
    fun setDefaultQuality(quality: Int)
    fun setDefaultMaxLongEdge(maxEdge: Int?)
    fun setDefaultExifPolicy(policy: AppExifPolicy)
    fun setAutoOrient(enabled: Boolean)
    fun setKeepOriginals(enabled: Boolean)
    fun setOutputPrefix(prefix: String)
    fun clearMockCache()
}
