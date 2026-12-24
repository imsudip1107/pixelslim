package dev.cleancompress

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import dev.cleancompress.internal.CompressionPipeline
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * Clean-room, coroutine-based Android image compression engine.
 *
 * Orchestrates modular components ([ImageDecoder], [ImageResizer], [ImageEncoder], and
 * [MetadataProcessor]) with zero dependencies on proprietary UI or third-party native codecs.
 *
 * Create an instance with [ImageCompressor.create] for standard Android usage, or inject
 * custom implementations through the primary constructor for specialized pipelines or testing.
 */
public class ImageCompressor(
    private val decoder: ImageDecoder,
    private val resizer: ImageResizer = AndroidImageResizer(),
    private val encoder: ImageEncoder = AndroidImageEncoder(),
    private val metadataProcessor: MetadataProcessor,
    private val defaultCacheDir: () -> File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {

    private val pipeline = CompressionPipeline<Bitmap>(
        defaultCacheDir = defaultCacheDir,
        isFormatSupported = encoder::isFormatSupported,
        bitmapWidth = { it.width },
        bitmapHeight = { it.height },
        recycleBitmap = { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        },
        resizeToBounds = resizer::resizeToBounds,
        scaleBitmap = resizer::scale,
        applyOrientation = resizer::applyOrientation,
        encodeToFile = encoder::encodeToFile,
        measureEncodedSize = encoder::measureEncodedSize,
        writeMetadata = metadataProcessor::write,
        supportsNioMove = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
        ioDispatcher = ioDispatcher,
        computationDispatcher = computationDispatcher,
    )

    /**
     * Compresses an image referenced by an Android [Uri] (`content://` or `file://`).
     *
     * Performs safe two-pass decoding with OOM recovery, applies EXIF orientation if enabled,
     * resizes to optional bounds, optionally solves for [CompressionOptions.targetFileSizeBytes],
     * encodes to JPEG/PNG/WebP, updates/strips EXIF metadata, and atomically writes the output.
     *
     * @throws CompressionException on invalid options, unsupported format, decode/encode/resize
     *   failure, exhausted storage, unreachable target size, or strict metadata write failure.
     */
    public suspend fun compress(
        uri: Uri,
        options: CompressionOptions = CompressionOptions(),
    ): CompressionResult {
        return pipeline.execute(options) {
            val sourceInfo = decoder.probe(uri)
            val metadata = if (options.autoOrient || options.exifPolicy != ExifPolicy.STRIP) {
                metadataProcessor.read(uri, sourceInfo.mimeType)
            } else {
                ExifMetadata.EMPTY
            }

            val swapForExif = options.autoOrient && metadata.transform.swapsDimensions
            val decoded = decoder.decode(
                uri = uri,
                sourceInfo = sourceInfo,
                maxWidth = options.maxWidth,
                maxHeight = options.maxHeight,
                maxDecodePixels = options.maxDecodePixels,
                preferredPixelFormat = options.preferredPixelFormat,
                targetFormat = options.format,
                swapDimensionsForExif = swapForExif,
            )

            CompressionPipeline.LoadedInput(
                bitmap = decoded.bitmap,
                originalWidth = decoded.sourceWidth,
                originalHeight = decoded.sourceHeight,
                originalSizeBytes = decoded.sourceSizeBytes,
                displayName = decoded.displayName,
                sampleSizeUsed = decoded.sampleSizeUsed,
                metadata = metadata,
                ownedByPipeline = true,
            )
        }
    }

    /**
     * Compresses an in-memory [Bitmap] using [options].
     *
     * By default, the caller retains ownership of [bitmap] and it is not recycled.
     * Set [CompressionOptions.recycleInputBitmap] to `true` to transfer recycling ownership.
     *
     * @throws CompressionException on recycled input, invalid options, unsupported format,
     *   resize/encode failure, exhausted storage, or unreachable target size.
     */
    public suspend fun compress(
        bitmap: Bitmap,
        options: CompressionOptions = CompressionOptions(),
        sourceMetadata: ExifMetadata = ExifMetadata.EMPTY,
        displayName: String? = null,
    ): CompressionResult {
        if (bitmap.isRecycled) {
            throw CompressionException.ImageDecodeException("Cannot compress a recycled Bitmap.")
        }

        return pipeline.execute(options) {
            CompressionPipeline.LoadedInput(
                bitmap = bitmap,
                originalWidth = bitmap.width,
                originalHeight = bitmap.height,
                originalSizeBytes = null,
                displayName = displayName,
                sampleSizeUsed = 1,
                metadata = sourceMetadata,
                ownedByPipeline = false,
            )
        }
    }

    public companion object {
        /** Default subdirectory inside `context.cacheDir` used by [OutputSpec.DefaultCache]. */
        public const val DEFAULT_CACHE_SUBDIR: String = "compressed_images"

        /**
         * Creates a ready-to-use [ImageCompressor] configured with standard Android API backends.
         */
        public fun create(
            context: Context,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
            computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
        ): ImageCompressor {
            val appContext = context.applicationContext
            return ImageCompressor(
                decoder = AndroidImageDecoder(appContext),
                resizer = AndroidImageResizer(),
                encoder = AndroidImageEncoder(),
                metadataProcessor = AndroidExifMetadataProcessor(appContext),
                defaultCacheDir = { File(appContext.cacheDir, DEFAULT_CACHE_SUBDIR) },
                ioDispatcher = ioDispatcher,
                computationDispatcher = computationDispatcher,
            )
        }
    }
}
