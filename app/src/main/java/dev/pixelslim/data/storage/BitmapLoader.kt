package dev.pixelslim.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Lightweight, memory-bounded [Bitmap] preview decoder used by Compose UI screens
 * (Selection thumbnails, Editor live preview, History, Home, Metadata, and Before/After comparison).
 */
@Singleton
class BitmapLoader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver = context.contentResolver

    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun load(uriString: String?, maxDimension: Int = 1024): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        val safeMax = maxDimension.coerceAtLeast(1)
        val key = "$uriString@$safeMax"
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    decodeWithImageDecoder(uri, safeMax) ?: decodeWithBitmapFactory(uri, safeMax)
                } else {
                    decodeWithBitmapFactory(uri, safeMax)
                } ?: return@withContext null

                if (!decoded.isRecycled) {
                    cache.put(key, decoded)
                }
                decoded
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "OutOfMemoryError loading preview for $uriString", e)
                cache.evictAll()
                null
            } catch (e: IOException) {
                Log.w(TAG, "I/O error loading preview for $uriString", e)
                null
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission error loading preview for $uriString", e)
                null
            } catch (e: RuntimeException) {
                Log.w(TAG, "Unexpected error loading preview for $uriString", e)
                null
            }
        }
    }

    fun clear() {
        cache.evictAll()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(uri: Uri, maxDimension: Int): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val srcW = info.size.width
                val srcH = info.size.height
                if (srcW > 0 && srcH > 0) {
                    val (targetW, targetH) = computeTargetSize(srcW, srcH, maxDimension)
                    decoder.setTargetSize(targetW, targetH)
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "ImageDecoder failed for $uri, falling back to BitmapFactory", e)
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "ImageDecoder runtime error for $uri, falling back to BitmapFactory", e)
            null
        }
    }

    private fun decodeWithBitmapFactory(uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: run {
            Log.w(TAG, "ContentResolver returned null bounds stream for $uri")
            return null
        }
        boundsStream.use { stream ->
            // Note: decodeStream always returns null when inJustDecodeBounds = true; check outWidth/outHeight instead.
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            Log.w(TAG, "Invalid image bounds (${bounds.outWidth}x${bounds.outHeight}) for $uri")
            return null
        }

        var sampleSize = 1
        while (
            bounds.outWidth / (sampleSize * 2) >= maxDimension ||
            bounds.outHeight / (sampleSize * 2) >= maxDimension
        ) {
            sampleSize *= 2
        }

        while (sampleSize <= MAX_SAMPLE_SIZE) {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inScaled = false
            }
            val decodeStream = resolver.openInputStream(uri) ?: run {
                Log.w(TAG, "ContentResolver returned null decode stream for $uri")
                return null
            }
            val decoded = try {
                decodeStream.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "OOM decoding $uri at sampleSize=$sampleSize, retrying", e)
                cache.evictAll()
                sampleSize *= 2
                continue
            }

            if (decoded == null) {
                Log.w(TAG, "BitmapFactory.decodeStream returned null for $uri at sampleSize=$sampleSize")
                return null
            }
            return applyExifOrientation(uri, decoded)
        }

        return null
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            else -> return bitmap
        }

        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            rotated
        }.getOrDefault(bitmap)
    }

    companion object {
        private const val TAG = "BitmapLoader"
        private const val MAX_SAMPLE_SIZE = 32

        internal fun computeTargetSize(width: Int, height: Int, maxDimension: Int): Pair<Int, Int> {
            val longEdge = max(width, height)
            if (longEdge <= maxDimension || longEdge <= 0) return Pair(width.coerceAtLeast(1), height.coerceAtLeast(1))
            val scale = maxDimension.toDouble() / longEdge.toDouble()
            return Pair(
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1),
            )
        }
    }
}
