package dev.cleancompress.internal

import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Pure-JVM helpers for producing safe, filesystem-friendly output filenames and avoiding collisions.
 */
internal object FileNameSanitizer {

    private const val MAX_BASE_NAME_LENGTH = 100
    private val FORBIDDEN_CHARS_REGEX = Regex("""[\\/:*?"<>|%\u0000-\u001F]""")
    private val WHITESPACE_COLLAPSE_REGEX = Regex("""\s+""")
    private val UNDERSCORE_COLLAPSE_REGEX = Regex("""_+""")

    /**
     * Strips path separators, forbidden characters (including `%` which breaks some URI parsers),
     * control characters, and leading/trailing dots/spaces.
     */
    fun sanitizeBaseName(rawName: String?, fallbackPrefix: String = "compressed"): String {
        val candidate = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.let(::stripKnownImageExtension)
            ?.replace(FORBIDDEN_CHARS_REGEX, "_")
            ?.replace(WHITESPACE_COLLAPSE_REGEX, "_")
            ?.replace(UNDERSCORE_COLLAPSE_REGEX, "_")
            ?.trim('.', '_', ' ')
            .orEmpty()

        val safe = if (candidate.isEmpty() || candidate == "." || candidate == "..") {
            "${fallbackPrefix}_${shortToken()}"
        } else {
            candidate.take(MAX_BASE_NAME_LENGTH).trim('.', '_')
        }

        return safe.ifEmpty { "${fallbackPrefix}_${shortToken()}" }
    }

    /**
     * Builds a filename with the canonical [extension] (without duplicating an existing extension).
     */
    fun withExtension(baseName: String, extension: String): String {
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.ROOT)
        val cleanBase = sanitizeBaseName(baseName)
        return "$cleanBase.$cleanExt"
    }

    /**
     * Resolves a target [File] inside [directory], appending `_1`, `_2`, ... when [overwrite] is
     * `false` and the file already exists.
     */
    fun resolveUniqueFile(
        directory: File,
        baseName: String?,
        extension: String,
        overwrite: Boolean,
    ): File {
        val cleanBase = sanitizeBaseName(baseName)
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.ROOT)
        val initial = File(directory, "$cleanBase.$cleanExt")
        if (overwrite || !initial.exists()) {
            return initial
        }

        var counter = 1
        while (counter <= 10_000) {
            val candidate = File(directory, "${cleanBase}_$counter.$cleanExt")
            if (!candidate.exists()) {
                return candidate
            }
            counter++
        }
        return File(directory, "${cleanBase}_${shortToken()}.$cleanExt")
    }

    private fun stripKnownImageExtension(name: String): String {
        val dotIndex = name.lastIndexOf('.')
        if (dotIndex <= 0) return name
        val ext = name.substring(dotIndex + 1).lowercase(Locale.ROOT)
        return if (ext in KNOWN_IMAGE_EXTENSIONS) name.substring(0, dotIndex) else name
    }

    private fun shortToken(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    private val KNOWN_IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "tif", "tiff", "avif"
    )
}
