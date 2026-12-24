package dev.pixelslim.data.model

import androidx.compose.runtime.Immutable

/**
 * Supported output formats presented in the UI.
 * Decoupled from the compression engine module until integration phase.
 */
enum class AppImageFormat(
    val displayName: String,
    val shortLabel: String,
    val extension: String,
    val mimeType: String,
    val isLossy: Boolean,
    val supportsAlpha: Boolean,
    val requiresApi30: Boolean = false,
) {
    JPEG(
        displayName = "JPEG",
        shortLabel = "JPG",
        extension = "jpg",
        mimeType = "image/jpeg",
        isLossy = true,
        supportsAlpha = false,
    ),
    PNG(
        displayName = "PNG (Lossless)",
        shortLabel = "PNG",
        extension = "png",
        mimeType = "image/png",
        isLossy = false,
        supportsAlpha = true,
    ),
    WEBP_LOSSY(
        displayName = "WebP Lossy",
        shortLabel = "WebP",
        extension = "webp",
        mimeType = "image/webp",
        isLossy = true,
        supportsAlpha = true,
    ),
    WEBP_LOSSLESS(
        displayName = "WebP Lossless",
        shortLabel = "WebP L",
        extension = "webp",
        mimeType = "image/webp",
        isLossy = false,
        supportsAlpha = true,
        requiresApi30 = true,
    );

    companion object {
        fun fromNameOrDefault(value: String?, default: AppImageFormat = JPEG): AppImageFormat {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: default
        }
    }
}

/**
 * Controls EXIF handling during compression.
 */
enum class AppExifPolicy(
    val title: String,
    val subtitle: String,
) {
    STRIP_ALL(
        title = "Remove All",
        subtitle = "Best privacy & smallest file",
    ),
    KEEP_CAMERA_ONLY(
        title = "Camera Only",
        subtitle = "Keep optics, strip GPS",
    ),
    PRESERVE_ALL(
        title = "Preserve All",
        subtitle = "Keep camera, date & GPS",
    ),
}

/**
 * Appearance preference.
 */
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

/**
 * Procedural mock artwork variants rendered via Compose Canvas so every screen displays rich,
 * distinct, zero-network visual previews.
 */
enum class SampleArtStyle {
    ALPINE_LAKE,
    CYBER_STREET,
    MONSTERA_MACRO,
    DESERT_ARCHES,
    COASTAL_SUNSET,
    STUDIO_BOKEH,
    MILKY_WAY,
    COFFEE_FLATLAY,
    CITY_SKYLINE,
    AUTUMN_FOREST,
    OCEAN_AERIAL,
    MINIMAL_STAIRS,
}

/**
 * Editable & read-only EXIF metadata attached to a photo.
 */
@Immutable
data class ImageMetadata(
    val title: String = "",
    val artist: String = "",
    val copyright: String = "",
    val dateTaken: String = "",
    val cameraMake: String = "",
    val cameraModel: String = "",
    val userComment: String = "",
    val gpsLocation: String? = null,
    val includeGps: Boolean = false,
    // Read-only optical / capture metadata
    val aperture: String = "f/1.8",
    val shutterSpeed: String = "1/125 s",
    val iso: String = "ISO 100",
    val focalLength: String = "26 mm",
    val colorSpace: String = "sRGB",
    val orientation: String = "Normal (1)",
) {
    val editableTagCount: Int
        get() = listOf(title, artist, copyright, dateTaken, cameraMake, cameraModel, userComment)
            .count { it.isNotBlank() }

    val hasGps: Boolean
        get() = !gpsLocation.isNullOrBlank()
}

/**
 * Source image entry managed in the selection gallery and editor.
 */
@Immutable
data class MediaImage(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val artStyle: SampleArtStyle,
    val capturedTimestampMillis: Long,
    val metadata: ImageMetadata,
    val pickedUriString: String? = null,
) {
    val aspectRatio: Float
        get() = if (height > 0) width.toFloat() / height.toFloat() else 1f

    val formatLabel: String
        get() = when {
            mimeType.contains("png", ignoreCase = true) -> "PNG"
            mimeType.contains("webp", ignoreCase = true) -> "WEBP"
            else -> "JPEG"
        }

    val isLarge: Boolean
        get() = sizeBytes >= 4L * 1024L * 1024L
}

/**
 * User-configurable compression options for a single image or batch run.
 */
@Immutable
data class CompressionConfig(
    val format: AppImageFormat = AppImageFormat.JPEG,
    val quality: Int = 80,
    val outputWidth: Int? = null,
    val outputHeight: Int? = null,
    val lockAspectRatio: Boolean = true,
    val exifPolicy: AppExifPolicy = AppExifPolicy.KEEP_CAMERA_ONLY,
    val autoOrient: Boolean = true,
)

/**
 * Quick one-tap presets displayed on the Home Dashboard.
 */
@Immutable
data class CompressionPreset(
    val id: String,
    val title: String,
    val description: String,
    val badge: String,
    val config: CompressionConfig,
    val maxLongEdge: Int?,
)

/**
 * Result produced by a completed compression job (mocked initially).
 */
@Immutable
data class CompressionRecord(
    val id: String,
    val imageId: String,
    val fileName: String,
    val outputFileName: String,
    val artStyle: SampleArtStyle,
    val originalFormat: String,
    val outputFormat: AppImageFormat,
    val originalWidth: Int,
    val originalHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val originalSizeBytes: Long,
    val outputSizeBytes: Long,
    val qualityUsed: Int,
    val exifPolicy: AppExifPolicy,
    val exifTagsPreserved: Int,
    val gpsRemoved: Boolean,
    val processingTimeMillis: Long,
    val completedAtMillis: Long,
    val metadataSnapshot: ImageMetadata,
    val originalUriString: String? = null,
    val outputUriString: String? = null,
    val outputDisplayPath: String? = null,
    val warnings: List<String> = emptyList(),
    val originalReplaced: Boolean = false,
    val shouldAutoPromptReplace: Boolean = false,
) {
    val spaceSavedBytes: Long
        get() = (originalSizeBytes - outputSizeBytes).coerceAtLeast(0L)

    val spaceSavedPercent: Float
        get() = if (originalSizeBytes > 0L) {
            ((originalSizeBytes - outputSizeBytes).toFloat() / originalSizeBytes.toFloat()) * 100f
        } else {
            0f
        }

    val compressionRatio: Float
        get() = if (originalSizeBytes > 0L) {
            outputSizeBytes.toFloat() / originalSizeBytes.toFloat()
        } else {
            1f
        }
}

/**
 * Eligibility of a completed [CompressionRecord]'s original photo for Trash/Delete replacement.
 */
sealed interface ReplaceEligibility {
    /** Loading/checking original URI and verified compressed output on background dispatcher. */
    data object Checking : ReplaceEligibility

    /** Original can be moved to Gallery Trash (API 30+) or deleted after confirmation (API 24–29). */
    data class Eligible(
        val targetUri: android.net.Uri,
        val usesSystemTrash: Boolean,
        val isOutputSmaller: Boolean,
    ) : ReplaceEligibility

    /** Original cannot be replaced (already replaced, sample, cloud-only, or unverified output). */
    data class Unavailable(
        val reason: String,
        val isSample: Boolean = false,
        val isAlreadyReplaced: Boolean = false,
    ) : ReplaceEligibility
}

/**
 * Explicit lifecycle state exposed by ViewModels for single and batch compression workflows.
 */
sealed interface ProcessingState {
    /** No compression task is active. */
    data object Idle : ProcessingState

    /** Preparing URIs, checking permissions, or decoding input headers/bitmaps. */
    data class Loading(
        val message: String = "Preparing image…",
    ) : ProcessingState

    /** Actively compressing one or more images on background dispatchers. */
    data class Processing(
        val progress: Float = 0f,
        val currentIndex: Int = 1,
        val totalCount: Int = 1,
        val currentFileName: String? = null,
    ) : ProcessingState

    /** Compression completed with real engine statistics and saved destination paths. */
    data class Success(
        val records: List<CompressionRecord>,
        val totalOriginalBytes: Long,
        val totalCompressedBytes: Long,
        val totalSavedBytes: Long,
        val compressionPercent: Float,
        val totalDurationMillis: Long,
        val outputLocations: List<String>,
        val warnings: List<String> = emptyList(),
    ) : ProcessingState

    /** Recoverable error surfaced with a user-facing message. */
    data class Error(
        val message: String,
        val recoverable: Boolean = true,
        val causeType: String? = null,
    ) : ProcessingState

    /** Operation was cancelled cooperatively before completing all items. */
    data class Cancelled(
        val completedCount: Int = 0,
        val totalCount: Int = 1,
    ) : ProcessingState
}

/**
 * Status of an individual item in the Batch Compression queue.
 */
enum class BatchItemStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    SKIPPED,
}

/**
 * One item tracked inside the Batch Compression screen.
 */
@Immutable
data class BatchQueueItem(
    val image: MediaImage,
    val status: BatchItemStatus = BatchItemStatus.QUEUED,
    val progress: Float = 0f,
    val estimatedOutputBytes: Long = 0L,
    val resultRecord: CompressionRecord? = null,
    val errorMessage: String? = null,
)

/**
 * Persistent application preferences.
 */
@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val defaultFormat: AppImageFormat = AppImageFormat.JPEG,
    val defaultQuality: Int = 80,
    val defaultMaxLongEdge: Int? = 1920,
    val defaultExifPolicy: AppExifPolicy = AppExifPolicy.KEEP_CAMERA_ONLY,
    val autoOrient: Boolean = true,
    val keepOriginals: Boolean = true,
    val outputPrefix: String = "slim_",
    val cacheSizeBytes: Long = 0L,
)
