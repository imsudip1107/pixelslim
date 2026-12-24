package dev.cleancompress

import java.io.File

/**
 * Supported encoded output formats backed by standard Android platform codecs.
 */
public enum class OutputFormat(
    /** Standard IANA MIME type for the encoded image. */
    public val mimeType: String,
    /** Canonical lowercase file extension without leading dot. */
    public val fileExtension: String,
    /** Whether the Android encoder uses `quality` as a lossy quality target (0..100). */
    public val supportsLossyQuality: Boolean,
    /** Whether the encoded format supports an alpha (transparency) channel. */
    public val supportsAlpha: Boolean,
    /** Whether EXIF metadata read/write is supported via AndroidX `ExifInterface`. */
    public val supportsExif: Boolean,
) {
    /** Baseline/standard lossy JPEG encoding via `Bitmap.CompressFormat.JPEG`. */
    JPEG(
        mimeType = "image/jpeg",
        fileExtension = "jpg",
        supportsLossyQuality = true,
        supportsAlpha = false,
        supportsExif = true,
    ),

    /**
     * Lossless PNG encoding via `Bitmap.CompressFormat.PNG`.
     *
     * Note: Android's PNG encoder ignores the `quality` integer parameter.
     * Combine with [CompressionOptions.maxWidth]/[CompressionOptions.maxHeight] or
     * [CompressionOptions.targetFileSizeBytes] to reduce PNG file size.
     */
    PNG(
        mimeType = "image/png",
        fileExtension = "png",
        supportsLossyQuality = false,
        supportsAlpha = true,
        supportsExif = true,
    ),

    /**
     * Lossy WebP encoding.
     *
     * Uses `Bitmap.CompressFormat.WEBP_LOSSY` on API 30+ and falls back to the
     * deprecated `Bitmap.CompressFormat.WEBP` constant on API 23–29.
     */
    WEBP_LOSSY(
        mimeType = "image/webp",
        fileExtension = "webp",
        supportsLossyQuality = true,
        supportsAlpha = true,
        supportsExif = true,
    ),

    /**
     * Lossless WebP encoding via `Bitmap.CompressFormat.WEBP_LOSSLESS`.
     *
     * Supported only on Android 11 (API 30) and above. Attempting to encode with
     * this format on API 23–29 throws [CompressionException.UnsupportedFormatException].
     * On API 30+, `quality` controls encoding effort/compression ratio rather than visual loss.
     */
    WEBP_LOSSLESS(
        mimeType = "image/webp",
        fileExtension = "webp",
        supportsLossyQuality = false,
        supportsAlpha = true,
        supportsExif = true,
    );

    public companion object {
        /** Android API level where `WEBP_LOSSY` and `WEBP_LOSSLESS` were introduced. */
        public const val API_LEVEL_MODERN_WEBP: Int = 30

        /**
         * Maps an input MIME type to a sensible default [OutputFormat].
         *
         * Unknown or non-encodable formats (such as HEIC/HEIF or BMP) fall back to [JPEG].
         * GIF maps to [PNG] to preserve transparency on single-frame decodes.
         */
        public fun fromMimeType(mimeType: String?): OutputFormat {
            return when (mimeType?.lowercase()?.trim()) {
                "image/png", "image/gif" -> PNG
                "image/webp" -> WEBP_LOSSY
                "image/jpeg", "image/jpg" -> JPEG
                else -> JPEG
            }
        }
    }
}

/**
 * Controls how EXIF metadata from the source image is handled in the output file.
 */
public enum class ExifPolicy {
    /** Copy allowlisted standard camera, optics, exposure, timestamp, and GPS tags. */
    PRESERVE,

    /** Copy allowlisted standard tags while explicitly omitting all GPS/location tags. */
    PRESERVE_NON_LOCATION,

    /** Do not copy any source EXIF tags into the output image (privacy-first default). */
    STRIP,
}

/**
 * Preferred pixel storage format used during decoding.
 *
 * Represented independently of `android.graphics.Bitmap.Config` so options remain
 * pure-JVM unit-testable.
 */
public enum class PreferredPixelFormat {
    /** Automatically select `RGB_565` for opaque non-alpha targets where safe, or `ARGB_8888`. */
    AUTO,

    /** 32-bit color with alpha (4 bytes/pixel). Highest compatibility and fidelity. */
    ARGB_8888,

    /** 16-bit opaque color (2 bytes/pixel). Cuts decode heap usage in half for opaque images. */
    RGB_565,
}

/**
 * Defines where the compressed image output file should be written.
 */
public sealed interface OutputSpec {
    /**
     * Writes into an engine-managed cache directory using a collision-safe generated filename.
     */
    public data object DefaultCache : OutputSpec

    /**
     * Writes to a specific target [file].
     *
     * Output is first written and post-processed (EXIF) in a sibling temporary file,
     * then atomically moved to [file] to prevent partial/corrupted outputs.
     */
    public data class ToFile(
        public val file: File,
        public val overwrite: Boolean = true,
    ) : OutputSpec

    /**
     * Writes into [directory] using a sanitized [baseName] (or a generated name when `null`).
     *
     * When [overwrite] is `false`, a numeric suffix (`_1`, `_2`, ...) is appended if a file
     * with the target name already exists.
     */
    public data class ToDirectory(
        public val directory: File,
        public val baseName: String? = null,
        public val overwrite: Boolean = false,
    ) : OutputSpec
}

/**
 * Immutable configuration for a single image compression operation.
 *
 * Call [validate] before executing custom pipelines; [ImageCompressor] invokes it automatically.
 */
public data class CompressionOptions(
    /** Target output format. Defaults to [OutputFormat.JPEG]. */
    public val format: OutputFormat = OutputFormat.JPEG,
    /**
     * Encoding quality in `[0, 100]`.
     *
     * Higher values mean better visual quality and larger files for lossy formats.
     * Ignored by [OutputFormat.PNG] and used as effort hint by [OutputFormat.WEBP_LOSSLESS].
     */
    public val quality: Int = DEFAULT_QUALITY,
    /** Optional maximum output width in pixels (`> 0`). Aspect ratio is preserved. */
    public val maxWidth: Int? = null,
    /** Optional maximum output height in pixels (`> 0`). Aspect ratio is preserved. */
    public val maxHeight: Int? = null,
    /** Whether images smaller than `[maxWidth, maxHeight]` may be enlarged. Defaults to `false`. */
    public val allowUpscale: Boolean = false,
    /**
     * Whether to physically apply EXIF orientation (rotation/flip) to pixel data and reset
     * the output EXIF `Orientation` tag to normal (`1`). Defaults to `true`.
     */
    public val autoOrient: Boolean = true,
    /** Policy for preserving or stripping source EXIF metadata. Defaults to [ExifPolicy.STRIP]. */
    public val exifPolicy: ExifPolicy = ExifPolicy.STRIP,
    /**
     * Optional target maximum output size in bytes (`> 0`).
     *
     * When non-null, a bounded 2D binary search solves for `(scale, quality)` so the encoded
     * payload fits within this budget when achievable. Throws
     * [CompressionException.TargetSizeUnreachableException] if no valid parameters meet the cap.
     */
    public val targetFileSizeBytes: Long? = null,
    /**
     * Lower tolerance ratio `[0.0, 0.5]` used by [targetFileSizeBytes] search for early exit.
     *
     * For example, `0.15` accepts any valid encode within `[0.85 * target, target]` immediately.
     */
    public val targetSizeToleranceRatio: Double = DEFAULT_TARGET_TOLERANCE_RATIO,
    /**
     * ARGB background color used to flatten transparent pixels when encoding to [OutputFormat.JPEG],
     * preventing black backgrounds on transparent inputs. Defaults to opaque white (`0xFFFFFFFF`).
     */
    public val jpegBackgroundColor: Int = OPAQUE_WHITE_ARGB,
    /**
     * Uses multi-step halving downscale when shrinking by more than 2x to reduce aliasing artifacts.
     */
    public val progressiveDownscale: Boolean = true,
    /** Preferred pixel configuration used during decoding. */
    public val preferredPixelFormat: PreferredPixelFormat = PreferredPixelFormat.AUTO,
    /**
     * Hard upper bound on decoded pixel count (`width * height`) to protect against OOM crashes.
     *
     * Defaults to 16 megapixels (~64 MB in `ARGB_8888`, ~32 MB in `RGB_565`).
     */
    public val maxDecodePixels: Long = DEFAULT_MAX_DECODE_PIXELS,
    /** Destination strategy for the compressed output file. */
    public val output: OutputSpec = OutputSpec.DefaultCache,
    /**
     * If `true`, EXIF write errors fail the operation with [CompressionException.MetadataException].
     * If `false`, they are recorded in [CompressionResult.warnings] while keeping the valid image.
     */
    public val strictMetadata: Boolean = false,
    /**
     * If `true`, recycles a caller-supplied `Bitmap` once compression finishes.
     * Defaults to `false` so callers retain ownership of bitmaps they pass in.
     */
    public val recycleInputBitmap: Boolean = false,
) {
    /**
     * Validates all option values and throws [CompressionException.InvalidOptionsException]
     * if any constraint is violated.
     */
    public fun validate() {
        if (quality !in MIN_QUALITY..MAX_QUALITY) {
            throw CompressionException.InvalidOptionsException(
                "Compression quality must be in $MIN_QUALITY..$MAX_QUALITY, got $quality."
            )
        }
        if (maxWidth != null && maxWidth <= 0) {
            throw CompressionException.InvalidOptionsException(
                "maxWidth must be positive, got $maxWidth."
            )
        }
        if (maxHeight != null && maxHeight <= 0) {
            throw CompressionException.InvalidOptionsException(
                "maxHeight must be positive, got $maxHeight."
            )
        }
        if (targetFileSizeBytes != null && targetFileSizeBytes <= 0L) {
            throw CompressionException.InvalidOptionsException(
                "targetFileSizeBytes must be positive, got $targetFileSizeBytes."
            )
        }
        if (targetSizeToleranceRatio.isNaN() || targetSizeToleranceRatio !in 0.0..MAX_TOLERANCE_RATIO) {
            throw CompressionException.InvalidOptionsException(
                "targetSizeToleranceRatio must be in 0.0..$MAX_TOLERANCE_RATIO, got $targetSizeToleranceRatio."
            )
        }
        if (maxDecodePixels <= 0L) {
            throw CompressionException.InvalidOptionsException(
                "maxDecodePixels must be positive, got $maxDecodePixels."
            )
        }
    }

    public companion object {
        /** Default minimum allowed encoding quality. */
        public const val MIN_QUALITY: Int = 0

        /** Default maximum allowed encoding quality. */
        public const val MAX_QUALITY: Int = 100

        /** Balanced default encoding quality. */
        public const val DEFAULT_QUALITY: Int = 80

        /** Maximum allowed early-exit tolerance ratio for target-size search. */
        public const val MAX_TOLERANCE_RATIO: Double = 0.5

        /** Default early-exit tolerance ratio (15% below target size). */
        public const val DEFAULT_TARGET_TOLERANCE_RATIO: Double = 0.15

        /** Default decode pixel ceiling: 16 megapixels (4096 x 4096). */
        public const val DEFAULT_MAX_DECODE_PIXELS: Long = 16L * 1024L * 1024L

        /** Opaque white ARGB constant (`0xFFFFFFFF`) independent of Android framework stubs. */
        public const val OPAQUE_WHITE_ARGB: Int = 0xFFFFFFFF.toInt()
    }
}
