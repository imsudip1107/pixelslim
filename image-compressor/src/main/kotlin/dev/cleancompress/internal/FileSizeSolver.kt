package dev.cleancompress.internal

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Clean-room 2D binary search solver that finds `(scaleFactor, quality)` fitting within a byte budget.
 *
 * Complexity is bounded to `O(log(100) * log(100))` (~49 probes worst case for lossy formats,
 * ~7 probes for lossless formats where quality is fixed). Results are memoized per `(scalePercent, quality)`.
 */
internal object FileSizeSolver {

    data class Solution(
        val scalePercent: Int,
        val quality: Int,
        val sizeBytes: Long,
        val attempts: Int,
    ) {
        val scaleFactor: Double get() = scalePercent / 100.0
    }

    data class Outcome(
        val solution: Solution?,
        val smallestAttemptBytes: Long?,
        val attempts: Int,
    )

    private data class ProbeKey(val scalePercent: Int, val quality: Int)

    /**
     * Searches integer `scalePercent` in `[minScalePercent, 100]` and `quality` in `[minQuality, maxQuality]`.
     *
     * Prefers maximizing resolution first, then maximizing quality at that resolution.
     * Early-exits once a probe lands within `[targetBytes * (1 - toleranceRatio), targetBytes]`.
     */
    suspend fun solve(
        targetBytes: Long,
        maxQuality: Int,
        minQuality: Int = 0,
        minScalePercent: Int = 10,
        toleranceRatio: Double = 0.15,
        searchQuality: Boolean = true,
        probe: suspend (scalePercent: Int, quality: Int) -> Long,
    ): Outcome {
        require(targetBytes > 0L) { "targetBytes must be positive" }
        require(minScalePercent in 1..100) { "minScalePercent must be in 1..100" }
        val boundedMaxQ = maxQuality.coerceIn(0, 100)
        val boundedMinQ = minQuality.coerceIn(0, boundedMaxQ)
        val lowerAcceptable = max(
            1L,
            (targetBytes.toDouble() * (1.0 - toleranceRatio.coerceIn(0.0, 0.5))).roundToLong()
        )

        val cache = HashMap<ProbeKey, Long>()
        var attempts = 0
        var smallestBytes: Long? = null

        suspend fun measuredProbe(scalePercent: Int, quality: Int): Long {
            val key = ProbeKey(scalePercent, quality)
            cache[key]?.let { return it }
            attempts++
            val size = probe(scalePercent, quality)
            cache[key] = size
            smallestBytes = if (smallestBytes == null) size else min(smallestBytes!!, size)
            return size
        }

        // Fast path: check full resolution at requested maxQuality first.
        val initialSize = measuredProbe(100, boundedMaxQ)
        if (initialSize <= targetBytes) {
            return Outcome(
                solution = Solution(100, boundedMaxQ, initialSize, attempts),
                smallestAttemptBytes = smallestBytes,
                attempts = attempts,
            )
        }

        var bestOverall: Solution? = null
        var sLow = minScalePercent
        var sHigh = 100

        while (sLow <= sHigh) {
            val midScale = (sLow + sHigh) ushr 1
            val candidate = if (searchQuality && boundedMinQ < boundedMaxQ) {
                findBestQualityForScale(
                    scalePercent = midScale,
                    minQuality = boundedMinQ,
                    maxQuality = boundedMaxQ,
                    targetBytes = targetBytes,
                    lowerAcceptable = lowerAcceptable,
                    measure = ::measuredProbe,
                )
            } else {
                val size = measuredProbe(midScale, boundedMaxQ)
                if (size <= targetBytes) {
                    Pair(boundedMaxQ, size)
                } else {
                    null
                }
            }

            if (candidate != null) {
                val (q, size) = candidate
                val current = Solution(midScale, q, size, attempts)
                bestOverall = pickBetter(bestOverall, current)
                // Always try larger scales to preserve maximum resolution under the byte budget.
                sLow = midScale + 1
            } else {
                sHigh = midScale - 1
            }
        }

        return Outcome(
            solution = bestOverall?.copy(attempts = attempts),
            smallestAttemptBytes = smallestBytes,
            attempts = attempts,
        )
    }

    private suspend fun findBestQualityForScale(
        scalePercent: Int,
        minQuality: Int,
        maxQuality: Int,
        targetBytes: Long,
        lowerAcceptable: Long,
        measure: suspend (scalePercent: Int, quality: Int) -> Long,
    ): Pair<Int, Long>? {
        var qLow = minQuality
        var qHigh = maxQuality
        var best: Pair<Int, Long>? = null

        while (qLow <= qHigh) {
            val midQ = (qLow + qHigh) ushr 1
            val size = measure(scalePercent, midQ)
            if (size <= targetBytes) {
                best = Pair(midQ, size)
                if (size >= lowerAcceptable) {
                    return best
                }
                qLow = midQ + 1
            } else {
                qHigh = midQ - 1
            }
        }

        return best
    }

    private fun pickBetter(current: Solution?, candidate: Solution): Solution {
        if (current == null) return candidate
        return when {
            candidate.scalePercent > current.scalePercent -> candidate
            candidate.scalePercent == current.scalePercent && candidate.quality > current.quality -> candidate
            else -> current
        }
    }
}
