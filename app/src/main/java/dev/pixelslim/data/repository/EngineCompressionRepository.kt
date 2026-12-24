package dev.pixelslim.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.cleancompress.ExifMetadata
import dev.cleancompress.ImageCompressor
import dev.pixelslim.data.mock.MockDataFixtures
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.CompressionPreset
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ImageMetadata
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.storage.BitmapLoader
import dev.pixelslim.data.storage.MediaStoreOutputWriter
import dev.pixelslim.data.storage.OriginalReplaceHelper
import dev.pixelslim.data.storage.SampleBitmapRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.max

/**
 * Production [CompressionRepository] backed by the clean-room [ImageCompressor] engine.
 *
 * - Compresses real device `Uri` inputs via `ImageCompressor.compress(uri, options)`.
 * - For built-in demo gallery tiles (without a `content://` URI), renders a real [Bitmap] and
 *   runs `ImageCompressor.compress(bitmap, options)` so every flow executes the real codec.
 * - Applies user-edited EXIF tags before publishing finalized outputs to **`Pictures/PixelSlim`**
 *   via [MediaStoreOutputWriter] (scoped storage safe on API 24–35).
 */
@Singleton
class EngineCompressionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageCompressor: ImageCompressor,
    private val outputWriter: MediaStoreOutputWriter,
    private val bitmapLoader: BitmapLoader,
    private val settingsRepository: SettingsRepository,
) : CompressionRepository {

    private val stagingDir: File
        get() = File(context.cacheDir, STAGING_SUBDIR).also { it.mkdirs() }

    // Start honestly empty: no pre-seeded fake history totals or cartoon samples on first run.
    private val _images = MutableStateFlow<List<MediaImage>>(emptyList())
    override val images: StateFlow<List<MediaImage>> = _images.asStateFlow()

    private val _history = MutableStateFlow<List<CompressionRecord>>(emptyList())
    override val history: StateFlow<List<CompressionRecord>> = _history.asStateFlow()

    private val _batchSelectionIds = MutableStateFlow<List<String>>(emptyList())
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
    ): CompressionRecord = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val startMs = SystemClock.elapsedRealtime()

        val baseName = CompressionMapper.buildOutputBaseName(image.fileName, outputPrefix)
        val options = CompressionMapper.toEngineOptions(
            config = config,
            stagingDir = stagingDir,
            outputBaseName = baseName,
            recycleInputBitmap = false,
        )

        var stagedFile: File? = null
        try {
            onProgress(0.15f)
            coroutineContext.ensureActive()

            val result: dev.cleancompress.CompressionResult
            val effectiveOriginalBytes: Long
            val effectiveOriginalWidth: Int
            val effectiveOriginalHeight: Int

            val pickedUriString = image.pickedUriString
            if (!pickedUriString.isNullOrBlank()) {
                val uri = Uri.parse(pickedUriString)
                onProgress(0.30f)
                result = imageCompressor.compress(uri = uri, options = options)
                effectiveOriginalBytes = result.originalSizeBytes ?: image.sizeBytes
                effectiveOriginalWidth = result.originalWidth
                effectiveOriginalHeight = result.originalHeight
            } else {
                // Built-in sample item: render a real Bitmap on Dispatchers.Default and encode with engine.
                val rendered = withContext(Dispatchers.Default) {
                    SampleBitmapRenderer.render(image.artStyle, image.width, image.height)
                }
                try {
                    effectiveOriginalWidth = rendered.width
                    effectiveOriginalHeight = rendered.height
                    effectiveOriginalBytes = measureBaselineBytes(rendered, image.formatLabel)
                    onProgress(0.35f)
                    coroutineContext.ensureActive()
                    result = imageCompressor.compress(
                        bitmap = rendered,
                        options = options,
                        sourceMetadata = buildExifMetadataSnapshot(image.metadata),
                        displayName = baseName,
                    )
                } finally {
                    if (!rendered.isRecycled) {
                        rendered.recycle()
                    }
                }
            }

            stagedFile = result.outputFile
            onProgress(0.75f)
            coroutineContext.ensureActive()

            // Persist any user edits from the Metadata Editor onto the staged output before publishing.
            val warnings = result.warnings.toMutableList()
            val gpsRemoved = image.metadata.hasGps && (
                config.exifPolicy != AppExifPolicy.PRESERVE_ALL || !image.metadata.includeGps
            )
            val finalTagCount = if (config.exifPolicy != AppExifPolicy.STRIP_ALL) {
                val editedCount = applyEditedMetadata(
                    outputFile = stagedFile,
                    metadata = image.metadata,
                    stripGps = gpsRemoved,
                    onWarning = warnings::add,
                )
                if (editedCount != null) maxOf(editedCount, result.exifTagsCopied) else result.exifTagsCopied
            } else {
                0
            }

            onProgress(0.88f)
            coroutineContext.ensureActive()

            val saved = outputWriter.saveToGallery(
                sourceTempFile = stagedFile,
                desiredBaseName = baseName,
                extension = config.format.extension,
                mimeType = config.format.mimeType,
            )

            onProgress(1f)
            val durationMs = max(1L, SystemClock.elapsedRealtime() - startMs)

            val keepOriginals = settingsRepository.settings.value.keepOriginals
            val autoPromptReplace = OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = keepOriginals,
                originalUriString = image.pickedUriString,
                originalBytes = effectiveOriginalBytes,
                outputBytes = saved.sizeBytes,
            )

            val record = CompressionRecord(
                id = "rec_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                imageId = image.id,
                fileName = image.fileName,
                outputFileName = saved.displayName,
                artStyle = image.artStyle,
                originalFormat = image.formatLabel,
                outputFormat = config.format,
                originalWidth = effectiveOriginalWidth,
                originalHeight = effectiveOriginalHeight,
                outputWidth = result.outputWidth,
                outputHeight = result.outputHeight,
                originalSizeBytes = effectiveOriginalBytes,
                outputSizeBytes = saved.sizeBytes,
                qualityUsed = result.qualityUsed,
                exifPolicy = config.exifPolicy,
                exifTagsPreserved = finalTagCount,
                gpsRemoved = gpsRemoved,
                processingTimeMillis = durationMs,
                completedAtMillis = System.currentTimeMillis(),
                metadataSnapshot = image.metadata,
                originalUriString = image.pickedUriString,
                outputUriString = saved.uri.toString(),
                outputDisplayPath = saved.displayPath,
                warnings = warnings,
                originalReplaced = false,
                shouldAutoPromptReplace = autoPromptReplace,
            )

            _history.update { listOf(record) + it }
            record
        } catch (e: CancellationException) {
            throw e
        } finally {
            // Remove temporary staging file immediately after publishing or on error/cancellation.
            runCatching {
                if (stagedFile != null && stagedFile.exists()) {
                    stagedFile.delete()
                }
            }
        }
    }

    override suspend fun loadPreviewBitmap(uriString: String?, maxDimension: Int): Bitmap? {
        return bitmapLoader.load(uriString, maxDimension)
    }

    override fun getCacheSizeBytes(): Long {
        val stagingBytes = folderSize(File(context.cacheDir, STAGING_SUBDIR))
        val engineCacheBytes = folderSize(File(context.cacheDir, ImageCompressor.DEFAULT_CACHE_SUBDIR))
        return stagingBytes + engineCacheBytes
    }

    override fun clearCache(): Long {
        bitmapLoader.clear()
        val freed = getCacheSizeBytes()
        File(context.cacheDir, STAGING_SUBDIR).deleteRecursively()
        File(context.cacheDir, ImageCompressor.DEFAULT_CACHE_SUBDIR).deleteRecursively()
        return freed
    }

    override suspend fun loadSamplePhotos(): Int = withContext(Dispatchers.Default) {
        val samples = MockDataFixtures.createSampleImages().take(6).map { sample ->
            // Measure real rendered bounds & baseline bytes so Editor estimates match real output.
            val bmp = SampleBitmapRenderer.render(sample.artStyle, sample.width, sample.height)
            try {
                val realBaseline = measureBaselineBytes(bmp, sample.formatLabel)
                sample.copy(
                    width = bmp.width,
                    height = bmp.height,
                    sizeBytes = realBaseline,
                )
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        addPickedImages(samples)
        samples.size
    }

    override fun deleteHistoryRecord(recordId: String) {
        _history.update { list -> list.filterNot { it.id == recordId } }
    }

    override fun restoreHistoryRecord(record: CompressionRecord) {
        _history.update { existing ->
            if (existing.any { it.id == record.id }) existing
            else (listOf(record) + existing).sortedByDescending { it.completedAtMillis }
        }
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

    private fun buildExifMetadataSnapshot(meta: ImageMetadata): ExifMetadata {
        val attrs = LinkedHashMap<String, String>()
        if (meta.title.isNotBlank()) attrs[ExifInterface.TAG_IMAGE_DESCRIPTION] = meta.title
        if (meta.artist.isNotBlank()) attrs[ExifInterface.TAG_ARTIST] = meta.artist
        if (meta.copyright.isNotBlank()) attrs[ExifInterface.TAG_COPYRIGHT] = meta.copyright
        if (meta.dateTaken.isNotBlank()) attrs[ExifInterface.TAG_DATETIME_ORIGINAL] = meta.dateTaken
        if (meta.cameraMake.isNotBlank()) attrs[ExifInterface.TAG_MAKE] = meta.cameraMake
        if (meta.cameraModel.isNotBlank()) attrs[ExifInterface.TAG_MODEL] = meta.cameraModel
        return ExifMetadata(attributes = attrs)
    }

    private fun applyEditedMetadata(
        outputFile: File,
        metadata: ImageMetadata,
        stripGps: Boolean,
        onWarning: (String) -> Unit,
    ): Int? {
        return try {
            val exif = ExifInterface(outputFile.absolutePath)
            var count = 0
            fun setOrClear(tag: String, value: String) {
                if (value.isNotBlank()) {
                    exif.setAttribute(tag, value)
                    count++
                } else {
                    exif.setAttribute(tag, null)
                }
            }
            setOrClear(ExifInterface.TAG_IMAGE_DESCRIPTION, metadata.title)
            setOrClear(ExifInterface.TAG_ARTIST, metadata.artist)
            setOrClear(ExifInterface.TAG_COPYRIGHT, metadata.copyright)
            setOrClear(ExifInterface.TAG_DATETIME_ORIGINAL, metadata.dateTaken)
            setOrClear(ExifInterface.TAG_MAKE, metadata.cameraMake)
            setOrClear(ExifInterface.TAG_MODEL, metadata.cameraModel)
            setOrClear(ExifInterface.TAG_USER_COMMENT, metadata.userComment)

            if (stripGps) {
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, null)
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, null)
            }
            exif.saveAttributes()
            count
        } catch (e: IOException) {
            onWarning("Could not apply edited EXIF tags: ${e.message}")
            null
        } catch (e: UnsupportedOperationException) {
            onWarning("Edited EXIF tags not supported for this container.")
            null
        }
    }

    private fun measureBaselineBytes(bitmap: Bitmap, originalFormatLabel: String): Long {
        val baos = ByteArrayOutputStream()
        val fmt = when (originalFormatLabel.uppercase()) {
            "PNG" -> Bitmap.CompressFormat.PNG
            "WEBP" -> {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.JPEG
        }
        bitmap.compress(fmt, 96, baos)
        return baos.size().toLong().coerceAtLeast(1L)
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private companion object {
        const val STAGING_SUBDIR = "compression_staging"
    }
}
