package dev.pixelslim.data.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Metadata describing a finalized output written to a user-accessible gallery folder.
 */
data class SavedMediaOutput(
    val uri: Uri,
    val displayName: String,
    val displayPath: String,
    val sizeBytes: Long,
)

/**
 * Publishes compressed output files safely into user-accessible **`Pictures/PixelSlim`**:
 *
 * - **API 29+ (Scoped Storage):** Inserts a pending `MediaStore` record (`IS_PENDING = 1`),
 *   streams the file, and clears `IS_PENDING = 0` atomically. On error or cancellation, deletes
 *   the pending row so corrupted files never appear in the user's Gallery.
 * - **API 24–28 (Legacy storage):** Writes directly to `Pictures/PixelSlim` (requiring
 *   `WRITE_EXTERNAL_STORAGE`) and indexes the file via `MediaScannerConnection`.
 */
@Singleton
class MediaStoreOutputWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver: ContentResolver = context.contentResolver

    suspend fun saveToGallery(
        sourceTempFile: File,
        desiredBaseName: String,
        extension: String,
        mimeType: String,
    ): SavedMediaOutput = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()

        if (!sourceTempFile.exists() || sourceTempFile.length() <= 0L) {
            throw IOException("Compressed temporary file is missing or empty.")
        }

        val cleanBase = sanitizeBaseName(desiredBaseName)
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.ROOT)
        val displayName = "$cleanBase.$cleanExt"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(sourceTempFile, displayName, mimeType)
        } else {
            saveLegacyExternal(sourceTempFile, cleanBase, cleanExt)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun saveWithMediaStore(
        sourceTempFile: File,
        displayName: String,
        mimeType: String,
    ): SavedMediaOutput {
        val relativePath = "${Environment.DIRECTORY_PICTURES}/$OUTPUT_FOLDER_NAME"
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val insertedUri = resolver.insert(collection, values)
            ?: throw IOException("MediaStore failed to allocate an output URI in $relativePath.")

        try {
            coroutineContext.ensureActive()
            val outStream = resolver.openOutputStream(insertedUri, "w")
                ?: throw IOException("MediaStore returned null OutputStream for $insertedUri.")

            outStream.use { output ->
                FileInputStream(sourceTempFile).use { input ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                    output.flush()
                }
            }

            coroutineContext.ensureActive()
            val finalizeValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(insertedUri, finalizeValues, null, null)

            // Read back resolved display name (MediaStore may append " (1)" on collisions).
            val finalName = queryDisplayName(insertedUri) ?: displayName
            return SavedMediaOutput(
                uri = insertedUri,
                displayName = finalName,
                displayPath = "$relativePath/$finalName",
                sizeBytes = sourceTempFile.length(),
            )
        } catch (e: CancellationException) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw e
        } catch (e: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw IOException("Failed to publish compressed image to $relativePath: ${e.message}", e)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun saveLegacyExternal(
        sourceTempFile: File,
        cleanBase: String,
        cleanExt: String,
    ): SavedMediaOutput {
        if (!StoragePermissionHelper.hasWriteAccess(context)) {
            throw SecurityException("Storage permission is required to save images to Pictures/$OUTPUT_FOLDER_NAME on Android 9 and below.")
        }

        val picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val targetDir = File(picturesRoot, OUTPUT_FOLDER_NAME)
        if (!targetDir.exists() && !targetDir.mkdirs() && !targetDir.isDirectory) {
            throw IOException("Could not create output folder: ${targetDir.absolutePath}")
        }

        val destination = resolveUniqueLegacyFile(targetDir, cleanBase, cleanExt)
        try {
            FileInputStream(sourceTempFile).use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                    output.fd.sync()
                }
            }
            coroutineContext.ensureActive()
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destination.absolutePath),
                null,
                null,
            )
            return SavedMediaOutput(
                uri = Uri.fromFile(destination),
                displayName = destination.name,
                displayPath = "${Environment.DIRECTORY_PICTURES}/$OUTPUT_FOLDER_NAME/${destination.name}",
                sizeBytes = destination.length(),
            )
        } catch (e: CancellationException) {
            runCatching { if (destination.exists()) destination.delete() }
            throw e
        } catch (e: Throwable) {
            runCatching { if (destination.exists()) destination.delete() }
            throw IOException("Failed to write compressed image to ${destination.absolutePath}: ${e.message}", e)
        }
    }

    private fun resolveUniqueLegacyFile(directory: File, baseName: String, ext: String): File {
        val initial = File(directory, "$baseName.$ext")
        if (!initial.exists()) return initial
        for (i in 1..10_000) {
            val candidate = File(directory, "${baseName}_$i.$ext")
            if (!candidate.exists()) return candidate
        }
        return File(directory, "${baseName}_${System.currentTimeMillis()}.$ext")
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(MediaStore.Images.Media.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun sanitizeBaseName(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|%\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), "_")
            .replace(Regex("""_+"""), "_")
            .trim('.', '_', ' ')
            .take(80)
        return cleaned.ifEmpty { "compressed_${System.currentTimeMillis()}" }
    }

    companion object {
        const val OUTPUT_FOLDER_NAME: String = "PixelSlim"
        const val DISPLAY_FOLDER_PATH: String = "Pictures/$OUTPUT_FOLDER_NAME"
    }
}
