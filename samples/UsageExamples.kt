package dev.cleancompress.samples

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import dev.cleancompress.CompressionException
import dev.cleancompress.CompressionOptions
import dev.cleancompress.CompressionResult
import dev.cleancompress.ExifPolicy
import dev.cleancompress.ImageCompressor
import dev.cleancompress.ImageEncoder
import dev.cleancompress.OutputFormat
import dev.cleancompress.OutputSpec
import dev.cleancompress.PreferredPixelFormat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

/**
 * Copy-paste ready usage examples for `dev.cleancompress`.
 */
object UsageExamples {

    /** 1. Basic JPEG compression from a content/file URI with privacy-first EXIF stripping. */
    suspend fun basicJpegCompression(context: Context, imageUri: Uri): CompressionResult {
        val compressor = ImageCompressor.create(context)
        return compressor.compress(
            uri = imageUri,
            options = CompressionOptions(
                format = OutputFormat.JPEG,
                quality = 80,
                maxWidth = 1920,
                maxHeight = 1920,
                exifPolicy = ExifPolicy.STRIP,
            ),
        )
    }

    /** 2. Preserve camera/exposure EXIF tags while stripping sensitive GPS location data. */
    suspend fun preserveCameraExifWithoutLocation(
        context: Context,
        imageUri: Uri,
        outputDir: File,
    ): CompressionResult {
        val compressor = ImageCompressor.create(context)
        return compressor.compress(
            uri = imageUri,
            options = CompressionOptions(
                format = OutputFormat.JPEG,
                quality = 85,
                maxWidth = 2048,
                maxHeight = 2048,
                autoOrient = true,
                exifPolicy = ExifPolicy.PRESERVE_NON_LOCATION,
                output = OutputSpec.ToDirectory(
                    directory = outputDir,
                    baseName = "share_ready",
                    overwrite = false,
                ),
            ),
        )
    }

    /** 3. API-aware WebP encoding (lossless on API 30+, lossy WebP fallback on API 23–29). */
    suspend fun apiAwareWebpCompression(context: Context, imageUri: Uri): CompressionResult {
        val format = if (ImageEncoder.isFormatSupported(OutputFormat.WEBP_LOSSLESS, Build.VERSION.SDK_INT)) {
            OutputFormat.WEBP_LOSSLESS
        } else {
            OutputFormat.WEBP_LOSSY
        }

        val compressor = ImageCompressor.create(context)
        return compressor.compress(
            uri = imageUri,
            options = CompressionOptions(
                format = format,
                quality = 82,
                maxWidth = 1600,
                maxHeight = 1600,
            ),
        )
    }

    /** 4. Target file-size compression (e.g., <= 200 KB for upload forms). */
    suspend fun compressUnderByteBudget(
        context: Context,
        imageUri: Uri,
        destinationFile: File,
    ): Result<CompressionResult> {
        val compressor = ImageCompressor.create(context)
        return try {
            val result = compressor.compress(
                uri = imageUri,
                options = CompressionOptions(
                    format = OutputFormat.JPEG,
                    quality = 90,
                    maxWidth = 2400,
                    maxHeight = 2400,
                    targetFileSizeBytes = 200_000L,
                    targetSizeToleranceRatio = 0.15,
                    output = OutputSpec.ToFile(destinationFile, overwrite = true),
                ),
            )
            Result.success(result)
        } catch (e: CompressionException.TargetSizeUnreachableException) {
            Result.failure(e)
        } catch (e: CompressionException.InsufficientStorageException) {
            Result.failure(e)
        } catch (e: CompressionException) {
            Result.failure(e)
        }
    }

    /** 5. Compress an in-memory Bitmap without modifying or recycling the caller's Bitmap. */
    suspend fun compressInMemoryBitmap(
        context: Context,
        bitmap: Bitmap,
        outputFile: File,
    ): CompressionResult {
        val compressor = ImageCompressor.create(context)
        return compressor.compress(
            bitmap = bitmap,
            options = CompressionOptions(
                format = OutputFormat.PNG,
                maxWidth = 1024,
                maxHeight = 1024,
                preferredPixelFormat = PreferredPixelFormat.ARGB_8888,
                recycleInputBitmap = false,
                output = OutputSpec.ToFile(outputFile),
            ),
            displayName = "exported_sticker",
        )
    }

    /** 6. Bounded-concurrency batch compression to prevent peak heap spikes. */
    suspend fun compressBatchSafely(
        context: Context,
        uris: List<Uri>,
        maxConcurrent: Int = 2,
    ): List<Result<CompressionResult>> = coroutineScope {
        val compressor = ImageCompressor.create(context)
        val semaphore = Semaphore(maxConcurrent)

        uris.map { uri ->
            async {
                semaphore.withPermit {
                    runCatching {
                        compressor.compress(
                            uri = uri,
                            options = CompressionOptions(
                                format = OutputFormat.JPEG,
                                quality = 78,
                                maxWidth = 1600,
                                maxHeight = 1600,
                            ),
                        )
                    }
                }
            }
        }.awaitAll()
    }
}
