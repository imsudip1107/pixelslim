package dev.cleancompress

import android.graphics.Bitmap
import android.graphics.Matrix
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Computed pixel dimensions for a resize operation.
 */
public data class TargetDimensions(
    /** Target output width in pixels (`>= 1`). */
    public val width: Int,
    /** Target output height in pixels (`>= 1`). */
    public val height: Int,
)

/**
 * Abstraction for resizing and orienting bitmaps while preserving aspect ratio.
 */
public interface ImageResizer {

    /**
     * Resizes [bitmap] to fit within `[maxWidth, maxHeight]` while preserving aspect ratio.
     *
     * May return the exact same [bitmap] instance when no resizing is necessary.
     */
    public fun resizeToBounds(
        bitmap: Bitmap,
        maxWidth: Int?,
        maxHeight: Int?,
        allowUpscale: Boolean,
        progressiveDownscale: Boolean,
    ): Bitmap

    /**
     * Proportionally scales [bitmap] by [scaleFactor] in `(0.0, 1.0]`.
     *
     * May return the exact same [bitmap] instance when `scaleFactor >= 1.0` or dimensions match.
     */
    public fun scale(
        bitmap: Bitmap,
        scaleFactor: Double,
        progressiveDownscale: Boolean,
    ): Bitmap

    /**
     * Applies EXIF rotation and/or mirroring defined by [transform] to [bitmap].
     *
     * May return the exact same [bitmap] instance when [transform] is identity.
     */
    public fun applyOrientation(
        bitmap: Bitmap,
        transform: OrientationTransform,
    ): Bitmap

    public companion object {
        /**
         * Computes aspect-ratio-preserving dimensions fitting within optional [maxWidth]/[maxHeight].
         *
         * Never upscales unless [allowUpscale] is `true`. Output dimensions are clamped to `>= 1`.
         */
        public fun computeTargetDimensions(
            sourceWidth: Int,
            sourceHeight: Int,
            maxWidth: Int?,
            maxHeight: Int?,
            allowUpscale: Boolean = false,
        ): TargetDimensions {
            require(sourceWidth > 0 && sourceHeight > 0) {
                "Source dimensions must be positive, got ${sourceWidth}x$sourceHeight."
            }
            if (maxWidth != null) {
                require(maxWidth > 0) { "maxWidth must be positive, got $maxWidth." }
            }
            if (maxHeight != null) {
                require(maxHeight > 0) { "maxHeight must be positive, got $maxHeight." }
            }

            if (maxWidth == null && maxHeight == null) {
                return TargetDimensions(sourceWidth, sourceHeight)
            }

            val widthRatio = maxWidth?.let { it.toDouble() / sourceWidth.toDouble() }
            val heightRatio = maxHeight?.let { it.toDouble() / sourceHeight.toDouble() }

            val rawScale = when {
                widthRatio != null && heightRatio != null -> min(widthRatio, heightRatio)
                widthRatio != null -> widthRatio
                else -> heightRatio!!
            }

            val effectiveScale = if (!allowUpscale) min(1.0, rawScale) else rawScale
            if (effectiveScale == 1.0) {
                return TargetDimensions(sourceWidth, sourceHeight)
            }

            return TargetDimensions(
                width = max(1, (sourceWidth.toDouble() * effectiveScale).roundToInt()),
                height = max(1, (sourceHeight.toDouble() * effectiveScale).roundToInt()),
            )
        }

        /**
         * Computes proportionally scaled dimensions clamped to at least `1x1`.
         */
        public fun computeScaledDimensions(
            sourceWidth: Int,
            sourceHeight: Int,
            scaleFactor: Double,
        ): TargetDimensions {
            require(sourceWidth > 0 && sourceHeight > 0) {
                "Source dimensions must be positive, got ${sourceWidth}x$sourceHeight."
            }
            require(!scaleFactor.isNaN() && scaleFactor > 0.0) {
                "scaleFactor must be positive, got $scaleFactor."
            }
            return TargetDimensions(
                width = max(1, (sourceWidth.toDouble() * scaleFactor).roundToInt()),
                height = max(1, (sourceHeight.toDouble() * scaleFactor).roundToInt()),
            )
        }

        /**
         * Returns `true` when [target] differs from `[sourceWidth, sourceHeight]`.
         */
        public fun needsResize(
            sourceWidth: Int,
            sourceHeight: Int,
            target: TargetDimensions,
        ): Boolean = sourceWidth != target.width || sourceHeight != target.height
    }
}

/**
 * Default [ImageResizer] using standard Android `Bitmap.createScaledBitmap` and `Matrix`.
 *
 * When [progressiveDownscale] is enabled and downscaling exceeds 2x, halves the image iteratively
 * before performing the final resize to minimize bilinear aliasing. Intermediate bitmaps are
 * recycled immediately, while the caller's input [Bitmap] is never recycled here.
 */
public class AndroidImageResizer : ImageResizer {

    override fun resizeToBounds(
        bitmap: Bitmap,
        maxWidth: Int?,
        maxHeight: Int?,
        allowUpscale: Boolean,
        progressiveDownscale: Boolean,
    ): Bitmap {
        val target = ImageResizer.computeTargetDimensions(
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            allowUpscale = allowUpscale,
        )
        if (!ImageResizer.needsResize(bitmap.width, bitmap.height, target)) {
            return bitmap
        }
        return scaleToExact(bitmap, target.width, target.height, progressiveDownscale)
    }

    override fun scale(
        bitmap: Bitmap,
        scaleFactor: Double,
        progressiveDownscale: Boolean,
    ): Bitmap {
        if (scaleFactor >= 1.0) return bitmap
        val target = ImageResizer.computeScaledDimensions(bitmap.width, bitmap.height, scaleFactor)
        if (!ImageResizer.needsResize(bitmap.width, bitmap.height, target)) {
            return bitmap
        }
        return scaleToExact(bitmap, target.width, target.height, progressiveDownscale)
    }

    override fun applyOrientation(
        bitmap: Bitmap,
        transform: OrientationTransform,
    ): Bitmap {
        if (transform.isIdentity) return bitmap

        val matrix = Matrix().apply {
            if (transform.flipHorizontal || transform.flipVertical) {
                val sx = if (transform.flipHorizontal) -1f else 1f
                val sy = if (transform.flipVertical) -1f else 1f
                postScale(sx, sy)
            }
            if (transform.rotationDegrees != 0f) {
                postRotate(transform.rotationDegrees)
            }
        }

        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: OutOfMemoryError) {
            throw CompressionException.ImageResizeException(
                "Insufficient memory to orient bitmap (${bitmap.width}x${bitmap.height}).",
                e,
            )
        } catch (e: IllegalArgumentException) {
            throw CompressionException.ImageResizeException(
                "Failed to apply orientation matrix: ${e.message}",
                e,
            )
        }
    }

    private fun scaleToExact(
        input: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        progressiveDownscale: Boolean,
    ): Bitmap {
        var current = input
        try {
            if (progressiveDownscale) {
                while (current.width / 2 > targetWidth && current.height / 2 > targetHeight) {
                    val stepW = max(targetWidth, current.width / 2)
                    val stepH = max(targetHeight, current.height / 2)
                    val step = Bitmap.createScaledBitmap(current, stepW, stepH, true)
                    if (current !== input && current !== step) {
                        current.recycle()
                    }
                    current = step
                }
            }

            val result = Bitmap.createScaledBitmap(current, targetWidth, targetHeight, true)
            if (current !== input && current !== result) {
                current.recycle()
            }
            return result
        } catch (e: OutOfMemoryError) {
            if (current !== input && !current.isRecycled) {
                current.recycle()
            }
            throw CompressionException.ImageResizeException(
                "Insufficient memory to resize bitmap from ${input.width}x${input.height} to ${targetWidth}x$targetHeight.",
                e,
            )
        }
    }
}
