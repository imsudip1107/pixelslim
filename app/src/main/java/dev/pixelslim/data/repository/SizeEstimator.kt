package dev.pixelslim.data.repository

import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.MediaImage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure, deterministic estimator producing realistic output dimensions and byte sizes
 * for live UI previews before compression executes.
 */
object SizeEstimator {

    data class Estimate(
        val outputWidth: Int,
        val outputHeight: Int,
        val estimatedBytes: Long,
        val savedBytes: Long,
        val savedPercent: Float,
    )

    fun estimate(image: MediaImage, config: CompressionConfig): Estimate {
        val (outW, outH) = resolveDimensions(
            sourceWidth = image.width,
            sourceHeight = image.height,
            requestedWidth = config.outputWidth,
            requestedHeight = config.outputHeight,
        )

        val pixelRatio = (outW.toDouble() * outH.toDouble()) /
            max(1.0, image.width.toDouble() * image.height.toDouble())

        val q = config.quality.coerceIn(0, 100) / 100.0
        val formatFactor = when (config.format) {
            AppImageFormat.JPEG -> 0.14 + 0.72 * q.pow(1.45)
            AppImageFormat.WEBP_LOSSY -> 0.09 + 0.56 * q.pow(1.4)
            AppImageFormat.PNG -> 1.15
            AppImageFormat.WEBP_LOSSLESS -> 0.78 + 0.08 * (1.0 - q)
        }

        val sourcePenalty = when {
            image.mimeType.contains("png", ignoreCase = true) && config.format.isLossy -> 0.55
            image.mimeType.contains("webp", ignoreCase = true) && config.format == AppImageFormat.JPEG -> 1.12
            else -> 1.0
        }

        val exifOverhead = when (config.exifPolicy) {
            dev.pixelslim.data.model.AppExifPolicy.STRIP_ALL -> 0L
            dev.pixelslim.data.model.AppExifPolicy.KEEP_CAMERA_ONLY -> 4_096L
            dev.pixelslim.data.model.AppExifPolicy.PRESERVE_ALL -> 8_192L
        }

        val rawEstimate = (image.sizeBytes.toDouble() * pixelRatio * formatFactor * sourcePenalty)
            .roundToLong() + exifOverhead

        // Ensure sensible floor and avoid absurd spikes on lossless-to-lossless tiny inputs.
        val minBytes = max(4_096L, (outW.toLong() * outH.toLong()) / 80L)
        val estimatedBytes = max(minBytes, rawEstimate)
        val savedBytes = image.sizeBytes - estimatedBytes
        val savedPercent = if (image.sizeBytes > 0L) {
            (savedBytes.toFloat() / image.sizeBytes.toFloat()) * 100f
        } else {
            0f
        }

        return Estimate(
            outputWidth = outW,
            outputHeight = outH,
            estimatedBytes = estimatedBytes,
            savedBytes = savedBytes,
            savedPercent = savedPercent,
        )
    }

    /**
     * Resolves output dimensions fitting within optional requested bounds while never upscaling.
     */
    fun resolveDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        requestedWidth: Int?,
        requestedHeight: Int?,
    ): Pair<Int, Int> {
        if (sourceWidth <= 0 || sourceHeight <= 0) return Pair(1, 1)
        if (requestedWidth == null && requestedHeight == null) {
            return Pair(sourceWidth, sourceHeight)
        }

        val wRatio = requestedWidth?.takeIf { it > 0 }?.let { it.toDouble() / sourceWidth.toDouble() }
        val hRatio = requestedHeight?.takeIf { it > 0 }?.let { it.toDouble() / sourceHeight.toDouble() }

        val scale = when {
            wRatio != null && hRatio != null -> min(1.0, min(wRatio, hRatio))
            wRatio != null -> min(1.0, wRatio)
            hRatio != null -> min(1.0, hRatio)
            else -> 1.0
        }

        return Pair(
            max(1, (sourceWidth * scale).roundToInt()),
            max(1, (sourceHeight * scale).roundToInt()),
        )
    }

    /**
     * Computes scaled dimensions fitting the longest edge into [maxLongEdge] without upscaling.
     */
    fun fitLongEdge(sourceWidth: Int, sourceHeight: Int, maxLongEdge: Int?): Pair<Int, Int> {
        if (maxLongEdge == null || maxLongEdge <= 0) return Pair(sourceWidth, sourceHeight)
        val longest = max(sourceWidth, sourceHeight)
        if (longest <= maxLongEdge) return Pair(sourceWidth, sourceHeight)
        val ratio = maxLongEdge.toDouble() / longest.toDouble()
        return Pair(
            max(1, (sourceWidth * ratio).roundToInt()),
            max(1, (sourceHeight * ratio).roundToInt()),
        )
    }

    /**
     * Computes height from a manually edited width while keeping the source aspect ratio.
     */
    fun heightForWidth(sourceWidth: Int, sourceHeight: Int, newWidth: Int): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0 || newWidth <= 0) return max(1, sourceHeight)
        return max(1, ((newWidth.toDouble() / sourceWidth.toDouble()) * sourceHeight.toDouble()).roundToInt())
    }

    /**
     * Computes width from a manually edited height while keeping the source aspect ratio.
     */
    fun widthForHeight(sourceWidth: Int, sourceHeight: Int, newHeight: Int): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0 || newHeight <= 0) return max(1, sourceWidth)
        return max(1, ((newHeight.toDouble() / sourceHeight.toDouble()) * sourceWidth.toDouble()).roundToInt())
    }
}
