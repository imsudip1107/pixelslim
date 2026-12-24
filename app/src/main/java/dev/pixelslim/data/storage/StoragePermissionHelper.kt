package dev.pixelslim.data.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Centralizes Android scoped-storage permission checks across API 24–35.
 *
 * - Writing app-owned compressed files to `MediaStore.Images.Media` (`Pictures/PixelSlim`)
 *   requires **no** runtime permission on Android 10 (API 29) and higher.
 * - Android 7–9 (API 24–28) requires `WRITE_EXTERNAL_STORAGE` before writing to shared `Pictures`.
 * - Picking images via `ActivityResultContracts.PickVisualMedia` requires **no** permission.
 */
object StoragePermissionHelper {

    /** Returns `true` when the platform requires `WRITE_EXTERNAL_STORAGE` for saving to Pictures. */
    fun requiresLegacyWritePermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt < Build.VERSION_CODES.Q

    /** Permission string to request before saving outputs on legacy devices, or `null` if none needed. */
    fun requiredWritePermission(sdkInt: Int = Build.VERSION.SDK_INT): String? =
        if (requiresLegacyWritePermission(sdkInt)) Manifest.permission.WRITE_EXTERNAL_STORAGE else null

    /** Returns `true` if the app currently holds permission to save into `Pictures/PixelSlim`. */
    fun hasWriteAccess(context: Context): Boolean {
        val permission = requiredWritePermission() ?: return true
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    /** Optional read permission if a caller chooses to query the full MediaStore gallery directly. */
    fun requiredReadPermission(sdkInt: Int = Build.VERSION.SDK_INT): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
}
