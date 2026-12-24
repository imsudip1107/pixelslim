package dev.pixelslim.data.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.pixelslim.data.model.ImageMetadata
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.model.SampleArtStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Safely validates Android [Uri] inputs and extracts header dimensions, file size, MIME type,
 * and real EXIF metadata on `Dispatchers.IO` without allocating pixel memory.
 */
@Singleton
class MediaUriInspector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver: ContentResolver = context.contentResolver

    /**
     * Validates [uri], attempts best-effort persistable read permission, and returns a populated
     * [MediaImage]. Throws [IllegalArgumentException] or [IOException] with descriptive messages.
     */
    suspend fun inspect(uri: Uri, fallbackStyleIndex: Int = 0): MediaImage = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()

        val scheme = uri.scheme?.lowercase()
        if (scheme != ContentResolver.SCHEME_CONTENT && scheme != ContentResolver.SCHEME_FILE) {
            throw IllegalArgumentException("Unsupported URI scheme '$scheme'. Only content:// and file:// URIs are supported.")
        }

        // Photo Picker URIs are usually temporary; persistable grant is best-effort and never fatal.
        if (scheme == ContentResolver.SCHEME_CONTENT) {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val (rawName, queriedSize) = queryOpenableMetadata(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        try {
            val stream = resolver.openInputStream(uri)
                ?: throw FileNotFoundException("Unable to open image stream for URI: $uri")
            stream.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
        } catch (e: SecurityException) {
            throw SecurityException("Permission denied reading selected image. Please pick it again.", e)
        } catch (e: IOException) {
            throw IOException("Could not read selected image file: ${e.message ?: "I/O error"}", e)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Selected file is not a valid or supported image.")
        }

        coroutineContext.ensureActive()

        val mimeType = bounds.outMimeType
            ?: runCatching { resolver.getType(uri) }.getOrNull()
            ?: "image/jpeg"

        val (metadata, swapAxes) = readExifSnapshot(uri)
        val displayW = if (swapAxes) bounds.outHeight else bounds.outWidth
        val displayH = if (swapAxes) bounds.outWidth else bounds.outHeight

        val sizeBytes = queriedSize
            ?: resolveFallbackSize(uri)
            ?: 0L

        val safeName = sanitizeDisplayName(
            rawName ?: uri.lastPathSegment?.substringAfterLast('/'),
            mimeType,
        )

        val styles = SampleArtStyle.entries
        MediaImage(
            id = "uri_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            fileName = safeName,
            mimeType = mimeType,
            width = displayW,
            height = displayH,
            sizeBytes = sizeBytes,
            artStyle = styles[fallbackStyleIndex.mod(styles.size)],
            capturedTimestampMillis = System.currentTimeMillis(),
            metadata = metadata,
            pickedUriString = uri.toString(),
        )
    }

    private fun queryOpenableMetadata(uri: Uri): Pair<String?, Long?> {
        if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            val file = uri.path?.let(::File)
            val size = file?.takeIf { it.exists() && it.isFile }?.length()
            return Pair(file?.name, size)
        }

        var name: String? = null
        var size: Long? = null
        runCatching {
            val projection = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            resolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).takeIf { it > 0L }
                    }
                }
            }
        }
        return Pair(name, size)
    }

    private fun resolveFallbackSize(uri: Uri): Long? {
        return runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.takeIf { it > 0L }
            }
        }.getOrNull()
    }

    private fun readExifSnapshot(uri: Uri): Pair<ImageMetadata, Boolean> {
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED,
                )
                val swapsAxes = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    orientation == ExifInterface.ORIENTATION_TRANSVERSE

                val latLong = exif.latLong
                val gpsText = latLong?.let { (lat, lon) ->
                    String.format(java.util.Locale.US, "%.4f°, %.4f°", lat, lon)
                }

                val orientationLabel = when (orientation) {
                    ExifInterface.ORIENTATION_NORMAL -> "Normal (1)"
                    ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90° (6)"
                    ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180° (3)"
                    ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270° (8)"
                    else -> "Auto ($orientation)"
                }

                val fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" } ?: "—"
                val exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { "${it} s" } ?: "—"
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" } ?: "—"
                val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { "$it mm" } ?: "—"

                val meta = ImageMetadata(
                    title = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION).orEmpty(),
                    artist = exif.getAttribute(ExifInterface.TAG_ARTIST).orEmpty(),
                    copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT).orEmpty(),
                    dateTaken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME).orEmpty(),
                    cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty(),
                    cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty(),
                    userComment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT).orEmpty(),
                    gpsLocation = gpsText,
                    includeGps = false,
                    aperture = fNumber,
                    shutterSpeed = exposure,
                    iso = iso,
                    focalLength = focal,
                    colorSpace = exif.getAttribute(ExifInterface.TAG_COLOR_SPACE) ?: "sRGB",
                    orientation = orientationLabel,
                )
                Pair(meta, swapsAxes)
            } ?: Pair(ImageMetadata(), false)
        } catch (_: IOException) {
            Pair(ImageMetadata(), false)
        } catch (_: SecurityException) {
            Pair(ImageMetadata(), false)
        } catch (_: RuntimeException) {
            Pair(ImageMetadata(), false)
        }
    }

    private fun sanitizeDisplayName(raw: String?, mimeType: String): String {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() }
        if (cleaned != null) return cleaned
        val ext = when {
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        return "photo_${System.currentTimeMillis()}.$ext"
    }
}
