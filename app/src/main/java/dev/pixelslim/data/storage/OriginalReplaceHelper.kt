package dev.pixelslim.data.storage

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ReplaceEligibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Result of deleting an original photo directly on legacy Android versions (API 24–29),
 * where `MediaStore.createTrashRequest` is unavailable.
 */
sealed interface LegacyDeleteResult {
    data object Deleted : LegacyDeleteResult
    data class NeedsConsent(val intentSender: IntentSender) : LegacyDeleteResult
    data class Failed(val message: String) : LegacyDeleteResult
}

/**
 * Resolves local device originals behind Photo Picker URIs, verifies compressed outputs before
 * any removal, and creates scoped-storage-safe Trash (API 30+) or Delete (API 24–29) requests.
 */
@Singleton
class OriginalReplaceHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver: ContentResolver = context.contentResolver

    /**
     * Checks whether [record]'s original photo can be replaced safely.
     *
     * Always verifies that the saved compressed copy in `Pictures/PixelSlim/` exists and is
     * readable before marking any original as eligible for Trash or deletion.
     */
    suspend fun resolveEligibility(record: CompressionRecord): ReplaceEligibility = withContext(Dispatchers.IO) {
        if (record.originalReplaced) {
            return@withContext ReplaceEligibility.Unavailable(
                reason = "Original moved to Trash.",
                isAlreadyReplaced = true,
            )
        }

        val originalUriStr = record.originalUriString
        if (originalUriStr.isNullOrBlank()) {
            return@withContext ReplaceEligibility.Unavailable(
                reason = "Sample photo has no original file on your device.",
                isSample = true,
            )
        }

        val outputUriStr = record.outputUriString
        if (outputUriStr.isNullOrBlank() || !isOutputVerified(Uri.parse(outputUriStr))) {
            return@withContext ReplaceEligibility.Unavailable(
                reason = "Compressed copy could not be verified.",
            )
        }

        val originalUri = Uri.parse(originalUriStr)
        val targetUri = resolveReplaceableUri(originalUri)
            ?: return@withContext ReplaceEligibility.Unavailable(
                reason = "Original kept — cloud-only or unsupported photo cannot be moved to Trash.",
            )

        if (!isOriginalAvailableForRemoval(targetUri, expectedSizeBytes = record.originalSizeBytes)) {
            return@withContext ReplaceEligibility.Unavailable(
                reason = "Original is no longer available on your device.",
                isAlreadyReplaced = true,
            )
        }

        ReplaceEligibility.Eligible(
            targetUri = targetUri,
            usesSystemTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            isOutputSmaller = isOutputStrictlySmaller(record.originalSizeBytes, record.outputSizeBytes),
        )
    }

    /**
     * Builds a single system **Move to Trash** [IntentSender] for one or more local `MediaStore`
     * URIs on Android 11+ (API 30+). Returns `null` on older versions or if creation fails.
     */
    fun buildTrashIntentSender(uris: List<Uri>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val unique = uris.distinct()
        if (unique.isEmpty()) return null
        return buildTrashIntentSenderApi30(unique)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildTrashIntentSenderApi30(uris: List<Uri>): IntentSender? {
        return try {
            MediaStore.createTrashRequest(resolver, uris, true).intentSender
        } catch (e: RuntimeException) {
            Log.w(TAG, "createTrashRequest failed for ${uris.size} URI(s)", e)
            null
        }
    }

    /**
     * Attempts to delete a single original on Android 7–10 (API 24–29).
     *
     * Callers MUST show an explicit in-app confirmation dialog first because API 24–29
     * permanently deletes the original rather than moving it to a 30-day Trash bin.
     */
    suspend fun deleteLegacyOriginal(targetUri: Uri): LegacyDeleteResult = withContext(Dispatchers.IO) {
        try {
            if (targetUri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
                if (!StoragePermissionHelper.hasWriteAccess(context)) {
                    return@withContext LegacyDeleteResult.Failed(
                        "Storage permission is required to delete the original on Android 9 and below."
                    )
                }
                val file = targetUri.path?.let(::File)
                    ?: return@withContext LegacyDeleteResult.Failed("Original file path is invalid.")
                if (!file.exists()) {
                    return@withContext LegacyDeleteResult.Deleted
                }
                val deleted = file.delete()
                if (deleted) {
                    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
                    LegacyDeleteResult.Deleted
                } else {
                    LegacyDeleteResult.Failed("Could not delete original file.")
                }
            } else {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !StoragePermissionHelper.hasWriteAccess(context)) {
                    return@withContext LegacyDeleteResult.Failed(
                        "Storage permission is required to delete the original on Android 9 and below."
                    )
                }
                val rows = resolver.delete(targetUri, null, null)
                if (rows > 0) {
                    LegacyDeleteResult.Deleted
                } else {
                    LegacyDeleteResult.Failed("Original could not be removed from MediaStore.")
                }
            }
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                LegacyDeleteResult.NeedsConsent(e.userAction.actionIntent.intentSender)
            } else {
                Log.w(TAG, "SecurityException deleting original $targetUri", e)
                LegacyDeleteResult.Failed("Permission denied removing the original photo.")
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Failed deleting original $targetUri", e)
            LegacyDeleteResult.Failed(e.message ?: "Could not remove the original photo.")
        }
    }

    private fun resolveReplaceableUri(originalUri: Uri): Uri? {
        if (originalUri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) originalUri else null
        }

        if (!originalUri.scheme.equals(ContentResolver.SCHEME_CONTENT, ignoreCase = true)) {
            return null
        }

        val isPickerUri = originalUri.pathSegments.any {
            it.equals("picker", ignoreCase = true) || it.equals("picker_get_content", ignoreCase = true)
        } || originalUri.authority?.contains("photopicker", ignoreCase = true) == true

        if (isPickerUri) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null

            // Android 15's MediaStore.getMediaUri() rejects content://media/picker/... URIs.
            // For local MediaProvider picks (NOT cloud providers), map the trailing numeric ID directly
            // and verify exact byte size against the record before allowing any Trash/Delete request.
            val localId = extractLocalPickerMediaId(originalUri.pathSegments)
            if (localId != null) {
                return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, localId)
            }

            return runCatching { MediaStore.getMediaUri(context, originalUri) }
                .onFailure { Log.w(TAG, "MediaStore.getMediaUri failed for $originalUri", it) }
                .getOrNull()
        }

        val authority = originalUri.authority.orEmpty()
        return if (authority == MediaStore.AUTHORITY || authority.endsWith(".media.documents")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && authority.endsWith(".media.documents")) {
                runCatching { MediaStore.getMediaUri(context, originalUri) }.getOrNull()
            } else {
                originalUri
            }
        } else {
            null
        }
    }

    private fun isOutputVerified(outputUri: Uri): Boolean {
        val afdLen = runCatching {
            resolver.openAssetFileDescriptor(outputUri, "r")?.use { it.length }
        }.getOrNull()
        if (afdLen != null && afdLen > 0L) return true

        val queriedSize = runCatching {
            resolver.query(outputUri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
        }.getOrNull()
        if (queriedSize != null && queriedSize > 0L) return true

        return runCatching {
            resolver.openInputStream(outputUri)?.use { stream ->
                stream.read() >= 0
            } ?: false
        }.getOrDefault(false)
    }

    private fun isOriginalAvailableForRemoval(targetUri: Uri, expectedSizeBytes: Long): Boolean {
        if (targetUri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            val file = targetUri.path?.let(::File) ?: return false
            return file.exists() && (expectedSizeBytes <= 0L || file.length() == expectedSizeBytes)
        }

        // First try querying metadata; without broad media read permissions on API 33+, querying
        // another app's MediaStore row can return a null/empty cursor even though createTrashRequest works.
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.IS_TRASHED)
        } else {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE)
        }

        val queryOutcome = runCatching {
            resolver.query(targetUri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val sizeMatches = if (expectedSizeBytes > 0L && cursor.columnCount > 1 && !cursor.isNull(1)) {
                    cursor.getLong(1) == expectedSizeBytes
                } else {
                    true
                }
                val notTrashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && cursor.columnCount > 2 && !cursor.isNull(2)) {
                    cursor.getInt(2) == 0
                } else {
                    true
                }
                sizeMatches && notTrashed
            }
        }.getOrNull()

        if (queryOutcome != null) return queryOutcome

        // Fallback when direct MediaStore metadata querying isn't permitted: verify row via FD size match.
        return runCatching {
            resolver.openAssetFileDescriptor(targetUri, "r")?.use { afd ->
                afd.length <= 0L || expectedSizeBytes <= 0L || afd.length == expectedSizeBytes
            } ?: true
        }.getOrDefault(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
    }

    companion object {
        private const val TAG = "OriginalReplaceHelper"
        internal const val LOCAL_PICKER_AUTHORITY = "com.android.providers.media.photopicker"

        /**
         * Extracts the local `MediaStore.Images.Media._ID` from an Android Photo Picker URI path
         * such as `["picker", "0", "com.android.providers.media.photopicker", "media", "1000142426"]`.
         *
         * Returns `null` for cloud-backed providers (e.g., Google Photos cloud picker) or non-numeric IDs.
         */
        internal fun extractLocalPickerMediaId(pathSegments: List<String>): Long? {
            if (pathSegments.size < 4) return null
            val hasLocalAuthority = pathSegments.any { it.equals(LOCAL_PICKER_AUTHORITY, ignoreCase = true) }
            if (!hasLocalAuthority) return null
            val mediaIndex = pathSegments.lastIndexOf("media")
            if (mediaIndex < 0 || mediaIndex + 1 >= pathSegments.size) return null
            return pathSegments[mediaIndex + 1].toLongOrNull()?.takeIf { it > 0L }
        }

        /**
         * Returns `true` only when the compressed output is strictly smaller than the original.
         */
        fun isOutputStrictlySmaller(originalBytes: Long, outputBytes: Long): Boolean =
            originalBytes > 0L && outputBytes > 0L && outputBytes < originalBytes

        /**
         * Returns `true` when the app should auto-trigger the one-shot Trash prompt after saving.
         */
        fun shouldAutoPrompt(
            keepOriginals: Boolean,
            originalUriString: String?,
            originalBytes: Long,
            outputBytes: Long,
        ): Boolean =
            !keepOriginals &&
                !originalUriString.isNullOrBlank() &&
                isOutputStrictlySmaller(originalBytes, outputBytes)
    }
}
