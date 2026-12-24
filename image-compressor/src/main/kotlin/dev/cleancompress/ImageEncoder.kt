package dev.cleancompress

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import dev.cleancompress.internal.SafeFileWriter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Abstraction for encoding in-memory [Bitmap]s into JPEG, PNG, or WebP byte streams/files.
 */
public interface ImageEncoder {

    /**
     * Checks whether [format] is supported on the runtime Android API level.
     */
    public fun isFormatSupported(format: OutputFormat): Boolean

    /**
     * Encodes [bitmap] directly into [outputFile] using [format] and [quality].
     *
     * @return Number of bytes written to [outputFile].
     */
    public fun encodeToFile(
        bitmap: Bitmap,
        outputFile: File,
        format: OutputFormat,
        quality: Int,
        jpegBackgroundColor: Int,
    ): Long

    /**
     * Encodes [bitmap] into memory and returns the compressed payload size in bytes.
     *
     * Used by the optional target-file-size solver during trial probes.
     */
    public fun measureEncodedSize(
        bitmap: Bitmap,
        format: OutputFormat,
        quality: Int,
        jpegBackgroundColor: Int,
    ): Long

    public companion object {
        /**
         * Returns `true` when [format] can be encoded on Android API level [sdkInt].
         */
        public fun isFormatSupported(format: OutputFormat, sdkInt: Int): Boolean {
            return when (format) {
                OutputFormat.JPEG, OutputFormat.PNG, OutputFormat.WEBP_LOSSY -> true
                OutputFormat.WEBP_LOSSLESS -> sdkInt >= OutputFormat.API_LEVEL_MODERN_WEBP
            }
        }

        /**
         * Returns `true` when an image with alpha must be flattened onto an opaque background
         * before encoding into [format] (JPEG has no alpha channel).
         */
        public fun shouldFlattenAlpha(format: OutputFormat, hasAlpha: Boolean): Boolean {
            return !format.supportsAlpha && hasAlpha
        }

        /**
         * Validates format support and quality range, throwing meaningful [CompressionException]s.
         */
        public fun validateEncodeRequest(format: OutputFormat, quality: Int, sdkInt: Int) {
            if (quality !in CompressionOptions.MIN_QUALITY..CompressionOptions.MAX_QUALITY) {
                throw CompressionException.InvalidOptionsException(
                    "Compression quality must be in 0..100, got $quality."
                )
            }
            if (!isFormatSupported(format, sdkInt)) {
                throw CompressionException.UnsupportedFormatException(
                    "${format.name} encoding requires Android API ${OutputFormat.API_LEVEL_MODERN_WEBP}+ (current API: $sdkInt)."
                )
            }
        }
    }
}

/**
 * Default [ImageEncoder] backed by `android.graphics.Bitmap.compress`.
 *
 * Uses zero native third-party codecs and handles API 30+ `WEBP_LOSSY`/`WEBP_LOSSLESS`
 * selection as well as safe alpha flattening when encoding transparent bitmaps to JPEG.
 */
public class AndroidImageEncoder : ImageEncoder {

    override fun isFormatSupported(format: OutputFormat): Boolean =
        ImageEncoder.isFormatSupported(format, Build.VERSION.SDK_INT)

    override fun encodeToFile(
        bitmap: Bitmap,
        outputFile: File,
        format: OutputFormat,
        quality: Int,
        jpegBackgroundColor: Int,
    ): Long {
        ImageEncoder.validateEncodeRequest(format, quality, Build.VERSION.SDK_INT)
        val compressFormat = resolveCompressFormat(format, Build.VERSION.SDK_INT)

        val flattened = prepareBitmapForFormat(bitmap, format, jpegBackgroundColor)
        try {
            FileOutputStream(outputFile).buffered(16 * 1024).use { stream ->
                val succeeded = flattened.compress(compressFormat, quality, stream)
                if (!succeeded) {
                    throw CompressionException.ImageEncodeException(
                        "Platform encoder returned false for format=${format.name}, quality=$quality."
                    )
                }
                stream.flush()
            }
            return outputFile.length()
        } catch (e: CompressionException) {
            throw e
        } catch (e: IOException) {
            throw SafeFileWriter.mapIoException(
                "Failed while encoding ${format.name} to ${outputFile.absolutePath}",
                e,
            )
        } finally {
            if (flattened !== bitmap && !flattened.isRecycled) {
                flattened.recycle()
            }
        }
    }

    override fun measureEncodedSize(
        bitmap: Bitmap,
        format: OutputFormat,
        quality: Int,
        jpegBackgroundColor: Int,
    ): Long {
        ImageEncoder.validateEncodeRequest(format, quality, Build.VERSION.SDK_INT)
        val compressFormat = resolveCompressFormat(format, Build.VERSION.SDK_INT)

        val flattened = prepareBitmapForFormat(bitmap, format, jpegBackgroundColor)
        try {
            val counting = CountingOutputStream()
            val succeeded = flattened.compress(compressFormat, quality, counting)
            if (!succeeded) {
                throw CompressionException.ImageEncodeException(
                    "Platform encoder returned false during size probe for format=${format.name}, quality=$quality."
                )
            }
            return counting.bytesWritten
        } finally {
            if (flattened !== bitmap && !flattened.isRecycled) {
                flattened.recycle()
            }
        }
    }

    private fun prepareBitmapForFormat(
        bitmap: Bitmap,
        format: OutputFormat,
        jpegBackgroundColor: Int,
    ): Bitmap {
        if (!ImageEncoder.shouldFlattenAlpha(format, bitmap.hasAlpha())) {
            return bitmap
        }

        // Flatten transparent pixels onto the configured solid background so JPEG doesn't turn black.
        val opaque = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(opaque)
        canvas.drawColor(jpegBackgroundColor)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return opaque
    }

    private fun resolveCompressFormat(
        format: OutputFormat,
        sdkInt: Int,
    ): Bitmap.CompressFormat {
        return when (format) {
            OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
            OutputFormat.PNG -> Bitmap.CompressFormat.PNG
            OutputFormat.WEBP_LOSSY -> {
                if (sdkInt >= OutputFormat.API_LEVEL_MODERN_WEBP) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
            OutputFormat.WEBP_LOSSLESS -> {
                if (sdkInt >= OutputFormat.API_LEVEL_MODERN_WEBP) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    throw CompressionException.UnsupportedFormatException(
                        "WEBP_LOSSLESS requires Android API 30+ (current API: $sdkInt)."
                    )
                }
            }
        }
    }

    /**
     * Zero-allocation byte counter avoiding heap spikes from large `ByteArrayOutputStream` buffers
     * during target-file-size binary search probes.
     */
    private class CountingOutputStream : java.io.OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            bytesWritten += len.toLong()
        }
    }
}
