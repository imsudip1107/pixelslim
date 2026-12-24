package dev.cleancompress

import dev.cleancompress.internal.FileSizeSolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToLong

class FileSizeSolverTest {

    @Test
    fun `returns immediately when full resolution and max quality already fit`() = runTest {
        var calls = 0
        val outcome = FileSizeSolver.solve(
            targetBytes = 500_000L,
            maxQuality = 85,
        ) { scalePercent, quality ->
            calls++
            assertEquals(100, scalePercent)
            assertEquals(85, quality)
            250_000L
        }

        assertNotNull(outcome.solution)
        assertEquals(100, outcome.solution!!.scalePercent)
        assertEquals(85, outcome.solution!!.quality)
        assertEquals(1, calls)
    }

    @Test
    fun `finds valid scale and quality fitting within budget for lossy format`() = runTest {
        val target = 150_000L
        val outcome = FileSizeSolver.solve(
            targetBytes = target,
            maxQuality = 90,
            toleranceRatio = 0.15,
            searchQuality = true,
        ) { scalePercent, quality ->
            // Synthetic monotonic model: size proportional to pixels * quality factor.
            val areaFactor = (scalePercent / 100.0) * (scalePercent / 100.0)
            val qualityFactor = 0.15 + 0.85 * (quality / 100.0)
            (1_000_000.0 * areaFactor * qualityFactor).roundToLong()
        }

        val solution = outcome.solution
        assertNotNull(solution)
        assertTrue("Expected size <= target, got ${solution!!.sizeBytes}", solution.sizeBytes <= target)
        assertTrue("Expected bounded probe count, got ${outcome.attempts}", outcome.attempts <= 49)
    }

    @Test
    fun `scales resolution only when searchQuality is false for lossless formats`() = runTest {
        val observedQualities = mutableSetOf<Int>()
        val outcome = FileSizeSolver.solve(
            targetBytes = 200_000L,
            maxQuality = 100,
            searchQuality = false,
        ) { scalePercent, quality ->
            observedQualities += quality
            val areaFactor = (scalePercent / 100.0) * (scalePercent / 100.0)
            (1_000_000.0 * areaFactor).roundToLong()
        }

        assertEquals(setOf(100), observedQualities)
        assertNotNull(outcome.solution)
        assertTrue(outcome.solution!!.scalePercent < 100)
        assertTrue(outcome.solution!!.sizeBytes <= 200_000L)
        assertTrue(outcome.attempts <= 8)
    }

    @Test
    fun `returns null solution and tracks smallest achieved bytes when unreachable`() = runTest {
        val outcome = FileSizeSolver.solve(
            targetBytes = 5_000L,
            maxQuality = 80,
            minScalePercent = 20,
        ) { scalePercent, quality ->
            // Even at minScale=20 and quality=0, minimum output is 40_000 bytes.
            40_000L + scalePercent * 100L + quality * 50L
        }

        assertNull(outcome.solution)
        assertEquals(42_000L, outcome.smallestAttemptBytes)
    }
}
