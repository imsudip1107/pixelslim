package dev.cleancompress

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Physical pixel transform derived from an EXIF `Orientation` tag value (1..8).
 */
public data class OrientationTransform(
    /** Clockwise rotation in degrees (`0`, `90`, `180`, or `270`). */
    public val rotationDegrees: Float = 0f,
    /** Whether to mirror horizontally before rotation. */
    public val flipHorizontal: Boolean = false,
    /** Whether to mirror vertically before rotation. */
    public val flipVertical: Boolean = false,
) {
    /** `true` when no rotation or flip is needed. */
    public val isIdentity: Boolean
        get() = rotationDegrees == 0f && !flipHorizontal && !flipVertical

    /** `true` when width and height axes swap after applying this transform. */
    public val swapsDimensions: Boolean
        get() = rotationDegrees == 90f || rotationDegrees == 270f

    public companion object {
        /** No-op identity orientation transform. */
        public val IDENTITY: OrientationTransform = OrientationTransform()
    }
}

/**
 * Extracted EXIF orientation and allowlisted tag snapshot from a source image.
 */
public data class ExifMetadata(
    /** Raw EXIF orientation value (`1..8`, or `0` if undefined). */
    public val orientation: Int = ORIENTATION_UNDEFINED,
    /** Derived pixel rotation/flip transform for [orientation]. */
    public val transform: OrientationTransform = OrientationTransform.IDENTITY,
    /** Key-value EXIF attributes read from the source image. */
    public val attributes: Map<String, String> = emptyMap(),
) {
    public companion object {
        /** Standard EXIF undefined orientation constant. */
        public const val ORIENTATION_UNDEFINED: Int = 0

        /** Standard EXIF normal orientation constant. */
        public const val ORIENTATION_NORMAL: Int = 1

        /** Empty metadata snapshot used when source has no EXIF or cannot expose tags. */
        public val EMPTY: ExifMetadata = ExifMetadata()
    }
}

/**
 * Abstraction for reading, filtering, and writing EXIF metadata on compressed images.
 */
public interface MetadataProcessor {

    /**
     * Reads EXIF orientation and allowlisted metadata attributes from [uri].
     */
    public fun read(uri: Uri, sourceMimeType: String?): ExifMetadata

    /**
     * Applies [policy] to [metadata] and writes allowed tags plus updated dimensions/orientation
     * to [outputFile].
     *
     * @return Number of source EXIF attributes copied (excluding overridden structural tags).
     */
    public fun write(
        outputFile: File,
        outputFormat: OutputFormat,
        metadata: ExifMetadata,
        policy: ExifPolicy,
        autoOrient: Boolean,
        outputWidth: Int,
        outputHeight: Int,
    ): Int

    public companion object {
        // Explicit string constants keep pure-JVM tests free from AndroidX stub initialization.
        public const val TAG_ORIENTATION: String = "Orientation"
        public const val TAG_IMAGE_WIDTH: String = "ImageWidth"
        public const val TAG_IMAGE_LENGTH: String = "ImageLength"
        public const val TAG_PIXEL_X_DIMENSION: String = "PixelXDimension"
        public const val TAG_PIXEL_Y_DIMENSION: String = "PixelYDimension"

        /** MIME types commonly carrying EXIF data. */
        public val EXIF_READ_MIME_TYPES: Set<String> = setOf(
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "image/png",
            "image/heic",
            "image/heif",
            "image/dng",
            "image/tiff",
        )

        /** Standard non-location EXIF tags safe to preserve after re-encoding. */
        public val NON_LOCATION_TAGS: Set<String> = setOf(
            // Date / Time
            "DateTime",
            "DateTimeOriginal",
            "DateTimeDigitized",
            "OffsetTime",
            "OffsetTimeOriginal",
            "OffsetTimeDigitized",
            "SubSecTime",
            "SubSecTimeOriginal",
            "SubSecTimeDigitized",
            // Camera / Lens / Author
            "Make",
            "Model",
            "Software",
            "Artist",
            "Copyright",
            "ImageDescription",
            "CameraOwnerName",
            "BodySerialNumber",
            "LensMake",
            "LensModel",
            "LensSpecification",
            "ImageUniqueID",
            // Exposure / Optics / Capture Settings
            "ExposureTime",
            "FNumber",
            "ExposureProgram",
            "SpectralSensitivity",
            "PhotographicSensitivity",
            "SensitivityType",
            "StandardOutputSensitivity",
            "RecommendedExposureIndex",
            "ISOSpeed",
            "ISOSpeedLatitudeyyy",
            "ISOSpeedLatitudezzz",
            "ShutterSpeedValue",
            "ApertureValue",
            "BrightnessValue",
            "ExposureBiasValue",
            "MaxApertureValue",
            "SubjectDistance",
            "MeteringMode",
            "LightSource",
            "Flash",
            "SubjectArea",
            "FocalLength",
            "FlashEnergy",
            "FocalPlaneXResolution",
            "FocalPlaneYResolution",
            "FocalPlaneResolutionUnit",
            "SubjectLocation",
            "ExposureIndex",
            "SensingMethod",
            "CustomRendered",
            "ExposureMode",
            "WhiteBalance",
            "DigitalZoomRatio",
            "FocalLengthIn35mmFilm",
            "SceneCaptureType",
            "GainControl",
            "Contrast",
            "Saturation",
            "Sharpness",
            "SubjectDistanceRange",
            // Resolution
            "XResolution",
            "YResolution",
            "ResolutionUnit",
        )

        /** GPS/location EXIF tags copied only under [ExifPolicy.PRESERVE]. */
        public val GPS_TAGS: Set<String> = setOf(
            "GPSVersionID",
            "GPSLatitudeRef",
            "GPSLatitude",
            "GPSLongitudeRef",
            "GPSLongitude",
            "GPSAltitudeRef",
            "GPSAltitude",
            "GPSTimeStamp",
            "GPSSatellites",
            "GPSStatus",
            "GPSMeasureMode",
            "GPSDOP",
            "GPSSpeedRef",
            "GPSSpeed",
            "GPSTrackRef",
            "GPSTrack",
            "GPSImgDirectionRef",
            "GPSImgDirection",
            "GPSMapDatum",
            "GPSDestLatitudeRef",
            "GPSDestLatitude",
            "GPSDestLongitudeRef",
            "GPSDestLongitude",
            "GPSDestBearingRef",
            "GPSDestBearing",
            "GPSDestDistanceRef",
            "GPSDestDistance",
            "GPSProcessingMethod",
            "GPSAreaInformation",
            "GPSDateStamp",
            "GPSDifferential",
            "GPSHPositioningError",
        )

        /** Combined allowlist of all copyable EXIF tags. */
        public val ALL_PRESERVED_TAGS: Set<String> = NON_LOCATION_TAGS + GPS_TAGS

        /**
         * Maps an EXIF `Orientation` constant (`1..8`) to an [OrientationTransform].
         */
        public fun resolveOrientationTransform(orientation: Int): OrientationTransform {
            return when (orientation) {
                2 -> OrientationTransform(flipHorizontal = true)              // FLIP_HORIZONTAL
                3 -> OrientationTransform(rotationDegrees = 180f)             // ROTATE_180
                4 -> OrientationTransform(flipVertical = true)                // FLIP_VERTICAL
                5 -> OrientationTransform(rotationDegrees = 90f, flipHorizontal = true)  // TRANSPOSE
                6 -> OrientationTransform(rotationDegrees = 90f)              // ROTATE_90
                7 -> OrientationTransform(rotationDegrees = 270f, flipHorizontal = true) // TRANSVERSE
                8 -> OrientationTransform(rotationDegrees = 270f)             // ROTATE_270
                else -> OrientationTransform.IDENTITY                         // NORMAL / UNDEFINED
            }
        }

        /**
         * Filters [sourceAttributes] according to [policy] while stripping obsolete structural tags.
         */
        public fun filterTags(
            sourceAttributes: Map<String, String>,
            policy: ExifPolicy,
        ): Map<String, String> {
            return when (policy) {
                ExifPolicy.STRIP -> emptyMap()
                ExifPolicy.PRESERVE_NON_LOCATION ->
                    sourceAttributes.filterKeys { it in NON_LOCATION_TAGS }
                ExifPolicy.PRESERVE ->
                    sourceAttributes.filterKeys { it in ALL_PRESERVED_TAGS }
            }
        }

        /**
         * Returns `true` if [mimeType] is expected to carry readable EXIF data.
         */
        public fun isExifSupportedMimeType(mimeType: String?): Boolean {
            if (mimeType.isNullOrBlank()) return true
            return mimeType.lowercase(Locale.ROOT).trim() in EXIF_READ_MIME_TYPES
        }
    }
}

/**
 * Default [MetadataProcessor] backed by `androidx.exifinterface:exifinterface`.
 *
 * Writes metadata onto a local temporary file path before atomic commit, avoiding seekability
 * issues encountered with some `ContentProvider` `FileDescriptor` implementations.
 */
public class AndroidExifMetadataProcessor(
    context: Context,
) : MetadataProcessor {

    private val contentResolver: ContentResolver = context.applicationContext.contentResolver

    override fun read(uri: Uri, sourceMimeType: String?): ExifMetadata {
        if (!MetadataProcessor.isExifSupportedMimeType(sourceMimeType)) {
            return ExifMetadata.EMPTY
        }

        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED,
                )
                val attributes = LinkedHashMap<String, String>()
                for (tag in MetadataProcessor.ALL_PRESERVED_TAGS) {
                    val value = exif.getAttribute(tag)
                    if (!value.isNullOrEmpty()) {
                        attributes[tag] = value
                    }
                }
                ExifMetadata(
                    orientation = orientation,
                    transform = MetadataProcessor.resolveOrientationTransform(orientation),
                    attributes = attributes,
                )
            } ?: ExifMetadata.EMPTY
        } catch (_: IOException) {
            ExifMetadata.EMPTY
        } catch (_: SecurityException) {
            ExifMetadata.EMPTY
        } catch (_: RuntimeException) {
            // Some OEM containers report malformed APP1/IFD headers that ExifInterface rejects.
            ExifMetadata.EMPTY
        }
    }

    override fun write(
        outputFile: File,
        outputFormat: OutputFormat,
        metadata: ExifMetadata,
        policy: ExifPolicy,
        autoOrient: Boolean,
        outputWidth: Int,
        outputHeight: Int,
    ): Int {
        if (!outputFormat.supportsExif) return 0

        val filtered = MetadataProcessor.filterTags(metadata.attributes, policy)

        // When stripping EXIF, we only touch the file if we need to reset an un-normalized orientation.
        // Because Bitmap.compress emits a fresh stream with no EXIF segment, returning early keeps output minimal.
        if (policy == ExifPolicy.STRIP) {
            return 0
        }

        // Skip disk rewrite when no source attributes survived filtering and orientation wasn't adjusted.
        if (filtered.isEmpty() && (!autoOrient || metadata.transform.isIdentity)) {
            return 0
        }

        return try {
            val exif = ExifInterface(outputFile.absolutePath)
            for ((tag, value) in filtered) {
                exif.setAttribute(tag, value)
            }

            // Always synchronize orientation and pixel dimension tags with the actual output bitmap.
            if (autoOrient) {
                exif.setAttribute(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL.toString(),
                )
            } else if (metadata.orientation in 1..8) {
                exif.setAttribute(
                    ExifInterface.TAG_ORIENTATION,
                    metadata.orientation.toString(),
                )
            }

            exif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, outputWidth.toString())
            exif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, outputHeight.toString())
            exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, outputWidth.toString())
            exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, outputHeight.toString())

            // Single flush: ExifInterface rewrites the container once.
            exif.saveAttributes()
            filtered.size
        } catch (e: IOException) {
            throw CompressionException.MetadataException(
                "Failed to write EXIF metadata to ${outputFile.absolutePath}: ${e.message}",
                e,
            )
        } catch (e: UnsupportedOperationException) {
            throw CompressionException.MetadataException(
                "EXIF writing is unsupported for ${outputFormat.name}: ${e.message}",
                e,
            )
        }
    }
}
