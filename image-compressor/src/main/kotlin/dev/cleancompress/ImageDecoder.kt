package dev.cleancompress

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max

/**
 * Decoded image payload returned by [ImageDecoder] along with source characteristics.
 */
public data class DecodedImage(
    /** Decoded mutable/software bitmap ready for orientation, resizing, and encoding. */
    public val bitmap: Bitmap,
    /** Source image width reported before decoding (excluding EXIF rotation swap). */
    public val sourceWidth: Int,
    /** Source image height reported before decoding (excluding EXIF rotation swap). */
    public val sourceHeight: Int,
    /** Detected source MIME type (e.g., `image/jpeg`), or `null` if unknown. */
    public val sourceMimeType: String?,
    /** Original source file size in bytes when exposed by the provider, or `null`. */
    public val sourceSizeBytes: Long?,
    /** Best-effort display name exposed by `ContentResolver` or file URI, or `null`. */
    public val displayName: String?,
    /** Power-of-two `inSampleSize` used during decoding (`1`, `2`, `4`, ...). */
    public val sampleSizeUsed: Int,
)

/**
 * Header metadata probed from a source [Uri] without allocating pixel memory.
 */
public data class SourceImageInfo(
    /** Unrotated source width in pixels. */
    public val width: Int,
    /** Unrotated source height in pixels. */
    public val height: Int,
    /** MIME type reported by the decoder, or `null`. */
    public val mimeType: String?,
    /** Source byte length if queryable from `ContentResolver` or filesystem, or `null`. */
    public val sizeBytes: Long?,
    /** Original filename if available, or `null`. */
    public val displayName: String?,
)

/**
 * Abstraction for safely probing and decoding image inputs into in-memory [Bitmap]s.
 */
public interface ImageDecoder {

    /**
     * Reads image dimensions, MIME type, size, and filename without decoding pixels.
     */
    public suspend fun probe(uri: Uri): SourceImageInfo

    /**
     * Safely decodes [uri] into a software [Bitmap], applying subsampling to stay within
     * requested bounds and [maxDecodePixels] to prevent `OutOfMemoryError`.
     *
     * @param swapDimensionsForExif When `true`, swaps target bounding box axes to match
     *   a 90°/270° rotated source image before computing `inSampleSize`.
     */
    public suspend fun decode(
        uri: Uri,
        sourceInfo: SourceImageInfo,
        maxWidth: Int?,
        maxHeight: Int?,
        maxDecodePixels: Long,
        preferredPixelFormat: PreferredPixelFormat,
        targetFormat: OutputFormat,
        swapDimensionsForExif: Boolean,
    ): DecodedImage

    public companion object {
        /** Upper retry cap for power-of-two `inSampleSize` during OOM recovery. */
        public const val MAX_SAMPLE_SIZE: Int = 64

        /**
         * Computes a power-of-two `BitmapFactory.Options.inSampleSize` that:
         * 1. Keeps decoded dimensions `>=` requested bounds when possible (for sharp downscaling), and
         * 2. Guarantees `decodedWidth * decodedHeight <= maxPixels` to protect against OOM crashes.
         */
        public fun calculateInSampleSize(
            sourceWidth: Int,
            sourceHeight: Int,
            maxWidth: Int?,
            maxHeight: Int?,
            maxPixels: Long,
            swapDimensionsForExif: Boolean = false,
        ): Int {
            if (sourceWidth <= 0 || sourceHeight <= 0) return 1

            val effectiveW = if (swapDimensionsForExif) sourceHeight else sourceWidth
            val effectiveH = if (swapDimensionsForExif) sourceWidth else sourceHeight

            var sampleSize = 1

            // Step 1: Subsample while halving still satisfies target bounding box.
            if (maxWidth != null || maxHeight != null) {
                while (sampleSize < MAX_SAMPLE_SIZE) {
                    val nextSample = sampleSize * 2
                    val nextW = effectiveW / nextSample
                    val nextH = effectiveH / nextSample

                    val fitsWidth = maxWidth == null || nextW >= maxWidth
                    val fitsHeight = maxHeight == null || nextH >= maxHeight

                    if (nextW > 0 && nextH > 0 && fitsWidth && fitsHeight) {
                        sampleSize = nextSample
                    } else {
                        break
                    }
                }
            }

            // Step 2: Enforce hard pixel ceiling to avoid OOM on gigantic inputs.
            if (maxPixels > 0L) {
                while (sampleSize < MAX_SAMPLE_SIZE) {
                    val sampledW = max(1, ceil(sourceWidth.toDouble() / sampleSize.toDouble()).toInt())
                    val sampledH = max(1, ceil(sourceHeight.toDouble() / sampleSize.toDouble()).toInt())
                    if (sampledW.toLong() * sampledH.toLong() <= maxPixels) {
                        break
                    }
                    sampleSize *= 2
                }
            }

            return sampleSize
        }

        /**
         * Returns the post-orientation display width and height for a given rotation angle.
         */
        public fun resolveEffectiveBounds(
            width: Int,
            height: Int,
            rotationDegrees: Float,
        ): Pair<Int, Int> {
            val normalized = ((rotationDegrees % 360f) + 360f) % 360f
            return if (normalized == 90f || normalized == 270f) {
                Pair(height, width)
            } else {
                Pair(width, height)
            }
        }
    }
}

/**
 * Default [ImageDecoder] built on standard Android `BitmapFactory` and `ContentResolver`.
 *
 * Uses two-pass decoding (`inJustDecodeBounds = true`, then fresh stream decode), disables
 * density scaling, converts wide-gamut inputs to sRGB on API 26+, and retries with a larger
 * `inSampleSize` if an `OutOfMemoryError` occurs.
 */
public class AndroidImageDecoder(
    context: Context,
) : ImageDecoder {

    private val contentResolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun probe(uri: Uri): SourceImageInfo {
        currentCoroutineContext().ensureActive()

        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }

        try {
            openStream(uri).use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        } catch (e: IOException) {
            throw CompressionException.ImageDecodeException(
                "Failed to open image stream for bounds probe: $uri",
                e,
            )
        } catch (e: SecurityException) {
            throw CompressionException.ImageDecodeException(
                "Permission denied while reading image URI: $uri",
                e,
            )
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw CompressionException.ImageDecodeException(
                "Source URI does not contain a readable image (dimensions ${bounds.outWidth}x${bounds.outHeight}): $uri"
            )
        }

        val (displayName, sizeBytes) = queryFileMetadata(uri)
        val mimeType = bounds.outMimeType ?: runCatching { contentResolver.getType(uri) }.getOrNull()

        return SourceImageInfo(
            width = bounds.outWidth,
            height = bounds.outHeight,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            displayName = displayName,
        )
    }

    override suspend fun decode(
        uri: Uri,
        sourceInfo: SourceImageInfo,
        maxWidth: Int?,
        maxHeight: Int?,
        maxDecodePixels: Long,
        preferredPixelFormat: PreferredPixelFormat,
        targetFormat: OutputFormat,
        swapDimensionsForExif: Boolean,
    ): DecodedImage {
        var sampleSize = ImageDecoder.calculateInSampleSize(
            sourceWidth = sourceInfo.width,
            sourceHeight = sourceInfo.height,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            maxPixels = maxDecodePixels,
            swapDimensionsForExif = swapDimensionsForExif,
        )

        val resolvedConfig = resolveBitmapConfig(
            preferred = preferredPixelFormat,
            targetFormat = targetFormat,
            sourceMimeType = sourceInfo.mimeType,
        )

        var lastOom: OutOfMemoryError? = null

        while (sampleSize <= ImageDecoder.MAX_SAMPLE_SIZE) {
            currentCoroutineContext().ensureActive()

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = sampleSize
                inScaled = false
                inPreferredConfig = resolvedConfig
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // Normalize wide-gamut (e.g., Display P3) inputs to sRGB for consistent encoding.
                    inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                }
            }

            try {
                val bitmap = openStream(uri).use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                } ?: throw CompressionException.ImageDecodeException(
                    "BitmapFactory failed to decode image from URI: $uri"
                )

                return DecodedImage(
                    bitmap = bitmap,
                    sourceWidth = sourceInfo.width,
                    sourceHeight = sourceInfo.height,
                    sourceMimeType = sourceInfo.mimeType,
                    sourceSizeBytes = sourceInfo.sizeBytes,
                    displayName = sourceInfo.displayName,
                    sampleSizeUsed = sampleSize,
                )
            } catch (e: OutOfMemoryError) {
                lastOom = e
                sampleSize *= 2
            } catch (e: IOException) {
                throw CompressionException.ImageDecodeException(
                    "I/O error while decoding image URI: $uri",
                    e,
                )
            } catch (e: SecurityException) {
                throw CompressionException.ImageDecodeException(
                    "Permission denied while decoding image URI: $uri",
                    e,
                )
            }
        }

        throw CompressionException.ImageDecodeException(
            "Insufficient memory to decode image (${sourceInfo.width}x${sourceInfo.height}) even at sampleSize=${ImageDecoder.MAX_SAMPLE_SIZE}.",
            lastOom,
        )
    }

    private fun openStream(uri: Uri) =
        contentResolver.openInputStream(uri)
            ?: throw CompressionException.ImageDecodeException("ContentResolver returned null stream for URI: $uri")

    private fun resolveBitmapConfig(
        preferred: PreferredPixelFormat,
        targetFormat: OutputFormat,
        sourceMimeType: String?,
    ): Bitmap.Config {
        return when (preferred) {
            PreferredPixelFormat.ARGB_8888 -> Bitmap.Config.ARGB_8888
            PreferredPixelFormat.RGB_565 -> Bitmap.Config.RGB_565
            PreferredPixelFormat.AUTO -> {
                val isOpaqueJpeg = sourceMimeType.equals("image/jpeg", ignoreCase = true) ||
                    sourceMimeType.equals("image/jpg", ignoreCase = true)
                if (!targetFormat.supportsAlpha && isOpaqueJpeg) {
                    Bitmap.Config.RGB_565
                } else {
                    Bitmap.Config.ARGB_8888
                }
            }
        }
    }

    private fun queryFileMetadata(uri: Uri): Pair<String?, Long?> {
        if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            val file = uri.path?.let(::File)
            val size = file?.takeIf { it.exists() && it.isFile }?.length()
            return Pair(file?.name, size)
        }

        var displayName: String? = null
        var sizeBytes: Long? = null

        try {
            val projection = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).takeIf { it >= 0L }
                    }
                }
            }
        } catch (_: SecurityException) {
            // Best-effort metadata query; decoding will report any real permission failure.
        } catch (_: IllegalArgumentException) {
            // Some custom ContentProviders throw on OpenableColumns projections.
        }

        return Pair(displayName ?: uri.lastPathSegment, sizeBytes)
    }
}
