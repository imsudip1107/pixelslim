package dev.pixelslim.data.repository

import dev.cleancompress.CompressionException
import dev.cleancompress.CompressionOptions
import dev.cleancompress.ExifPolicy
import dev.cleancompress.OutputFormat
import dev.cleancompress.OutputSpec
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.CompressionConfig
import java.io.File

/**
 * Pure-Kotlin mapper bridging `:app` UI models and the `:image-compressor` engine API.
 *
 * Keeping this mapping isolated makes it trivially unit-testable on the JVM without Android stubs.
 */
object CompressionMapper {

    fun toEngineFormat(format: AppImageFormat): OutputFormat = when (format) {
        AppImageFormat.JPEG -> OutputFormat.JPEG
        AppImageFormat.PNG -> OutputFormat.PNG
        AppImageFormat.WEBP_LOSSY -> OutputFormat.WEBP_LOSSY
        AppImageFormat.WEBP_LOSSLESS -> OutputFormat.WEBP_LOSSLESS
    }

    fun toEngineExifPolicy(policy: AppExifPolicy): ExifPolicy = when (policy) {
        AppExifPolicy.STRIP_ALL -> ExifPolicy.STRIP
        AppExifPolicy.KEEP_CAMERA_ONLY -> ExifPolicy.PRESERVE_NON_LOCATION
        AppExifPolicy.PRESERVE_ALL -> ExifPolicy.PRESERVE
    }

    fun toEngineOptions(
        config: CompressionConfig,
        stagingDir: File,
        outputBaseName: String,
        recycleInputBitmap: Boolean = false,
    ): CompressionOptions {
        return CompressionOptions(
            format = toEngineFormat(config.format),
            quality = config.quality.coerceIn(
                CompressionOptions.MIN_QUALITY,
                CompressionOptions.MAX_QUALITY,
            ),
            maxWidth = config.outputWidth?.takeIf { it > 0 },
            maxHeight = config.outputHeight?.takeIf { it > 0 },
            allowUpscale = false,
            autoOrient = config.autoOrient,
            exifPolicy = toEngineExifPolicy(config.exifPolicy),
            progressiveDownscale = true,
            recycleInputBitmap = recycleInputBitmap,
            output = OutputSpec.ToDirectory(
                directory = stagingDir,
                baseName = outputBaseName,
                overwrite = false,
            ),
        )
    }

    fun sanitizePrefix(prefix: String): String {
        return prefix
            .replace(Regex("""[\\/:*?"<>|%\u0000-\u001F]"""), "_")
            .trim()
    }

    fun buildOutputBaseName(originalFileName: String, outputPrefix: String): String {
        val stem = originalFileName.substringBeforeLast('.').ifBlank { "photo" }
        val cleanPrefix = sanitizePrefix(outputPrefix)
        return "$cleanPrefix$stem"
    }

    /**
     * Converts engine and platform exceptions into concise, actionable user-facing messages.
     */
    fun toUserMessage(error: Throwable): String {
        return when (error) {
            is CompressionException.InsufficientStorageException ->
                "Not enough free storage space to save the compressed image."
            is CompressionException.UnsupportedFormatException ->
                error.message ?: "Selected output format is not supported on this Android version."
            is CompressionException.InvalidOptionsException ->
                error.message ?: "Invalid compression options. Check quality and dimensions."
            is CompressionException.ImageDecodeException ->
                "Could not decode the selected image. It may be corrupted or unsupported."
            is CompressionException.ImageResizeException ->
                "Insufficient memory to resize this image. Try smaller output dimensions."
            is CompressionException.ImageEncodeException ->
                "Failed to encode image with the selected format and quality."
            is CompressionException.MetadataException ->
                error.message ?: "Failed to update EXIF metadata on the output image."
            is CompressionException.OutputWriteException ->
                error.message ?: "Failed to write output file to storage."
            is CompressionException.TargetSizeUnreachableException ->
                error.message ?: "Could not reach the requested target file size."
            is SecurityException ->
                error.message ?: "Storage permission is required to read or save this image."
            else ->
                error.message?.takeIf { it.isNotBlank() } ?: "Compression failed unexpectedly."
        }
    }
}
