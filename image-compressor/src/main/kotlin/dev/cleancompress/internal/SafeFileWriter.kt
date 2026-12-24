package dev.cleancompress.internal

import android.os.Build
import dev.cleancompress.CompressionException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Handles crash-safe output file creation using a sibling temporary file and atomic replacement.
 *
 * Ensures partially encoded or failed outputs never overwrite an existing destination file.
 */
internal object SafeFileWriter {

    /**
     * Creates a unique temporary file in [directory] (creating parent directories if needed).
     */
    fun createTempFile(directory: File, extension: String): File {
        ensureDirectory(directory)
        val cleanExt = extension.trim().trimStart('.')
        val suffix = if (cleanExt.isEmpty()) ".tmp" else ".$cleanExt.tmp"
        val name = ".cleancompress_${UUID.randomUUID().toString().replace("-", "").take(12)}$suffix"
        val tempFile = File(directory, name)
        try {
            if (!tempFile.createNewFile()) {
                throw CompressionException.OutputWriteException(
                    "Unable to create temporary file: ${tempFile.absolutePath}"
                )
            }
            return tempFile
        } catch (e: IOException) {
            throw mapIoException("Failed to create temporary file in ${directory.absolutePath}", e)
        }
    }

    /**
     * Ensures [directory] exists and is writable.
     */
    fun ensureDirectory(directory: File) {
        if (directory.exists()) {
            if (!directory.isDirectory) {
                throw CompressionException.OutputWriteException(
                    "Output directory path is not a directory: ${directory.absolutePath}"
                )
            }
            return
        }
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw CompressionException.OutputWriteException(
                "Could not create output directory: ${directory.absolutePath}"
            )
        }
    }

    /**
     * Moves [tempFile] to [destination], preferring atomic rename and falling back to a safe
     * buffered copy when crossing filesystem boundaries.
     */
    fun commit(
        tempFile: File,
        destination: File,
        overwrite: Boolean,
        supportsNioMove: Boolean = false,
    ) {
        val parent = destination.parentFile
        if (parent != null) {
            ensureDirectory(parent)
        }
        if (destination.exists() && !overwrite) {
            throw CompressionException.OutputWriteException(
                "Destination file already exists and overwrite is disabled: ${destination.absolutePath}"
            )
        }

        try {
            // Fast atomic path via java.nio.file on Android API 26+ (short-circuits on JVM when false).
            if (supportsNioMove && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && tryAtomicMove(tempFile, destination)) {
                return
            }

            // POSIX rename(2) atomically replaces an existing file on the same filesystem on Android.
            if (tempFile.renameTo(destination)) {
                return
            }

            if (destination.exists()) {
                if (!destination.delete()) {
                    throw CompressionException.OutputWriteException(
                        "Unable to replace existing file: ${destination.absolutePath}"
                    )
                }
                if (tempFile.renameTo(destination)) {
                    return
                }
            }

            // Cross-volume fallback: buffered copy + fsync + delete temp.
            copyFile(tempFile, destination)
            tempFile.delete()
        } catch (e: CompressionException) {
            throw e
        } catch (e: IOException) {
            throw mapIoException("Failed to commit output to ${destination.absolutePath}", e)
        }
    }

    /**
     * Best-effort cleanup of a temporary file after an error or cancellation.
     */
    fun deleteQuietly(file: File?) {
        if (file == null) return
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Throwable) {
            // Ignore cleanup failures so the primary exception is never masked.
        }
    }

    /**
     * Maps [IOException] instances representing exhausted storage to
     * [CompressionException.InsufficientStorageException].
     */
    fun mapIoException(contextMessage: String, error: IOException): CompressionException {
        return if (isOutOfSpaceError(error)) {
            CompressionException.InsufficientStorageException(
                "$contextMessage: insufficient storage space.",
                error,
            )
        } else {
            CompressionException.OutputWriteException(
                "$contextMessage: ${error.message ?: error::class.java.simpleName}",
                error,
            )
        }
    }

    /**
     * Detects common `ENOSPC` / quota exhaustion messages across Android kernels and OEMs.
     */
    fun isOutOfSpaceError(error: Throwable): Boolean {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 5) {
            val msg = current.message?.lowercase().orEmpty()
            if (
                msg.contains("enospc") ||
                msg.contains("no space left on device") ||
                msg.contains("disk full") ||
                msg.contains("storage space")
            ) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.O)
    private fun tryAtomicMove(source: File, target: File): Boolean {
        return try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
            true
        } catch (_: UnsupportedOperationException) {
            false
        } catch (_: IOException) {
            false
        }
    }

    private fun copyFile(source: File, destination: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output, bufferSize = 16 * 1024)
                output.fd.sync()
            }
        }
    }
}
