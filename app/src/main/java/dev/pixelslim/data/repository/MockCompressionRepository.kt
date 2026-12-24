package dev.pixelslim.data.repository

import dev.pixelslim.data.mock.MockDataFixtures
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.CompressionPreset
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ImageMetadata
import dev.pixelslim.data.model.MediaImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.random.Random

/**
 * Mock implementation of [CompressionRepository] providing realistic simulated latencies,
 * progressive updates, editable metadata persistence, and compression history.
 */
@Singleton
class MockCompressionRepository @Inject constructor() : CompressionRepository {

    private val initialImages = MockDataFixtures.createSampleImages()

    private val _images = MutableStateFlow(initialImages)
    override val images: StateFlow<List<MediaImage>> = _images.asStateFlow()

    private val _history = MutableStateFlow(MockDataFixtures.createInitialHistory(initialImages))
    override val history: StateFlow<List<CompressionRecord>> = _history.asStateFlow()

    private val _batchSelectionIds = MutableStateFlow(listOf("img_01", "img_02", "img_03", "img_04"))
    override val batchSelectionIds: StateFlow<List<String>> = _batchSelectionIds.asStateFlow()

    override val presets: List<CompressionPreset> = MockDataFixtures.presets

    override fun getImage(imageId: String): MediaImage? =
        _images.value.firstOrNull { it.id == imageId }

    override fun getRecord(recordId: String): CompressionRecord? =
        _history.value.firstOrNull { it.id == recordId }

    override fun getPreset(presetId: String?): CompressionPreset? =
        if (presetId.isNullOrBlank()) null else presets.firstOrNull { it.id == presetId }

    override fun addPickedImages(newImages: List<MediaImage>) {
        if (newImages.isEmpty()) return
        _images.update { existing ->
            val existingIds = existing.mapTo(HashSet()) { it.id }
            newImages.filter { it.id !in existingIds } + existing
        }
    }

    override fun setBatchSelection(imageIds: List<String>) {
        _batchSelectionIds.value = imageIds.distinct()
    }

    override fun removeFromBatch(imageId: String) {
        _batchSelectionIds.update { list -> list.filterNot { it == imageId } }
    }

    override fun updateMetadata(imageId: String, metadata: ImageMetadata) {
        _images.update { list ->
            list.map { image ->
                if (image.id == imageId) image.copy(metadata = metadata) else image
            }
        }
    }

    override suspend fun compressSingle(
        image: MediaImage,
        config: CompressionConfig,
        outputPrefix: String,
        onProgress: (Float) -> Unit,
    ): CompressionRecord {
        val start = System.currentTimeMillis()
        val steps = 8
        for (i in 1..steps) {
            delay(55L + Random.nextLong(25L))
            onProgress(i.toFloat() / steps.toFloat())
        }

        val estimate = SizeEstimator.estimate(image, config)
        // Slight jitter simulates real encoder entropy differences vs pre-encode estimate.
        val jitter = 0.94 + Random.nextDouble(0.10)
        val actualBytes = max(4_096L, (estimate.estimatedBytes * jitter).toLong())
        val baseName = image.fileName.substringBeforeLast('.')
        val safePrefix = outputPrefix.replace(Regex("""[\\/:*?"<>|%]"""), "_")
        val outputFileName = "$safePrefix$baseName.${config.format.extension}"

        val exifTagsPreserved = when (config.exifPolicy) {
            AppExifPolicy.STRIP_ALL -> 0
            AppExifPolicy.KEEP_CAMERA_ONLY -> 6 + image.metadata.editableTagCount
            AppExifPolicy.PRESERVE_ALL -> 8 + image.metadata.editableTagCount +
                if (image.metadata.hasGps && image.metadata.includeGps) 3 else 0
        }
        val gpsRemoved = image.metadata.hasGps && (
            config.exifPolicy != AppExifPolicy.PRESERVE_ALL || !image.metadata.includeGps
        )

        val elapsed = max(120L, System.currentTimeMillis() - start)
        val record = CompressionRecord(
            id = "rec_${UUID.randomUUID().toString().take(8)}",
            imageId = image.id,
            fileName = image.fileName,
            outputFileName = outputFileName,
            artStyle = image.artStyle,
            originalFormat = image.formatLabel,
            outputFormat = config.format,
            originalWidth = image.width,
            originalHeight = image.height,
            outputWidth = estimate.outputWidth,
            outputHeight = estimate.outputHeight,
            originalSizeBytes = image.sizeBytes,
            outputSizeBytes = actualBytes,
            qualityUsed = config.quality,
            exifPolicy = config.exifPolicy,
            exifTagsPreserved = exifTagsPreserved,
            gpsRemoved = gpsRemoved,
            processingTimeMillis = elapsed,
            completedAtMillis = System.currentTimeMillis(),
            metadataSnapshot = image.metadata,
        )

        _history.update { listOf(record) + it }
        return record
    }

    override fun deleteHistoryRecord(recordId: String) {
        _history.update { list -> list.filterNot { it.id == recordId } }
    }

    override fun markOriginalsReplaced(recordIds: Collection<String>) {
        if (recordIds.isEmpty()) return
        val idSet = recordIds.toSet()
        _history.update { list ->
            list.map { record ->
                if (record.id in idSet) {
                    record.copy(originalReplaced = true, shouldAutoPromptReplace = false)
                } else {
                    record
                }
            }
        }
    }

    override fun consumeAutoPromptReplace(recordId: String) {
        _history.update { list ->
            list.map { record ->
                if (record.id == recordId && record.shouldAutoPromptReplace) {
                    record.copy(shouldAutoPromptReplace = false)
                } else {
                    record
                }
            }
        }
    }

    override fun clearHistory() {
        _history.value = emptyList()
    }
}
