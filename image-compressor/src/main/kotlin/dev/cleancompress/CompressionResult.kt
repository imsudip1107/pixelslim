package dev.cleancompress

import java.io.File

/**
 * Immutable summary returned upon successful image compression.
 */
public data class CompressionResult(
    /** Final output file safely written to disk. */
    public val outputFile: File,
    /** Encoded output format actually written. */
    public val format: OutputFormat,
    /** MIME type matching [format]. */
    public val mimeType: String,
    /** Width of the source image before orientation swap and resizing (in pixels). */
    public val originalWidth: Int,
    /** Height of the source image before orientation swap and resizing (in pixels). */
    public val originalHeight: Int,
    /** Final encoded image width in pixels. */
    public val outputWidth: Int,
    /** Final encoded image height in pixels. */
    public val outputHeight: Int,
    /**
     * Source file size in bytes when known (e.g., from `ContentResolver` or `File`),
     * or `null` when compressing an in-memory `Bitmap` without a backing file.
     */
    public val originalSizeBytes: Long?,
    /** Final size of [outputFile] on disk in bytes. */
    public val outputSizeBytes: Long,
    /** Effective quality parameter passed to the encoder (`0..100`). */
    public val qualityUsed: Int,
    /** Subsampling factor applied during decode (`1`, `2`, `4`, ...). */
    public val decodeSampleSize: Int,
    /** Final scale factor applied during target-size solving or `1.0` when direct. */
    public val scaleApplied: Double,
    /** Number of EXIF tags copied to the output file (excluding overridden structural tags). */
    public val exifTagsCopied: Int,
    /** Non-fatal informational warnings (e.g., PNG ignoring quality, best-effort EXIF skip). */
    public val warnings: List<String> = emptyList(),
) {
    /** Bytes saved compared to [originalSizeBytes], or `null` if unknown. Negative if larger. */
    public val spaceSavedBytes: Long?
        get() = originalSizeBytes?.let { it - outputSizeBytes }

    /**
     * Percentage of size saved (`0.0..100.0`, negative if output grew),
     * or `null` if [originalSizeBytes] is `null` or `<= 0`.
     */
    public val spaceSavedPercent: Double?
        get() = originalSizeBytes
            ?.takeIf { it > 0L }
            ?.let { ((it - outputSizeBytes).toDouble() / it.toDouble()) * 100.0 }

    /** Ratio of [outputSizeBytes] to [originalSizeBytes], or `null` if unknown or zero. */
    public val compressionRatio: Double?
        get() = originalSizeBytes
            ?.takeIf { it > 0L }
            ?.let { outputSizeBytes.toDouble() / it.toDouble() }
}

/**
 * Base exception hierarchy for all recoverable failures in the compression engine.
 *
 * Consumers can catch [CompressionException] broadly or branch exhaustively on subclasses.
 */
public sealed class CompressionException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    /** Thrown when [CompressionOptions] contains invalid or contradictory arguments. */
    public class InvalidOptionsException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when the requested [OutputFormat] is unsupported on the current Android API level. */
    public class UnsupportedFormatException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when the input `Uri` or `Bitmap` cannot be opened, parsed, or safely decoded. */
    public class ImageDecodeException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when orienting or resizing a bitmap fails (including out-of-memory errors). */
    public class ImageResizeException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when the platform encoder fails to compress the bitmap into the target format. */
    public class ImageEncodeException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when reading or writing EXIF metadata fails in strict mode. */
    public class MetadataException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when creating, writing, or atomically moving the output file fails. */
    public class OutputWriteException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when output writing fails due to exhausted device storage (`ENOSPC`). */
    public class InsufficientStorageException(
        message: String,
        cause: Throwable? = null,
    ) : CompressionException(message, cause)

    /** Thrown when [CompressionOptions.targetFileSizeBytes] cannot be achieved within bounds. */
    public class TargetSizeUnreachableException(
        public val targetBytes: Long,
        public val smallestAchievedBytes: Long?,
        message: String = buildString {
            append("Could not compress image to fit within ")
            append(targetBytes)
            append(" bytes")
            if (smallestAchievedBytes != null) {
                append(" (smallest achieved: ")
                append(smallestAchievedBytes)
                append(" bytes)")
            }
            append('.')
        },
    ) : CompressionException(message)
}
