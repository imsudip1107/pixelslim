package dev.cleancompress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageDecoderTest {

    @Test
    fun `returns sampleSize 1 when no bounds or pixel cap exceeded`() {
        val sample = ImageDecoder.calculateInSampleSize(
            sourceWidth = 1920,
            sourceHeight = 1080,
            maxWidth = null,
            maxHeight = null,
            maxPixels = 16L * 1024L * 1024L,
        )
        assertEquals(1, sample)
    }

    @Test
    fun `chooses largest power of two keeping decoded dimensions above target`() {
        // 4000x3000 -> /2 = 2000x1500 (>= 1000x1000), /4 = 1000x750 (< 1000 height)
        val sample = ImageDecoder.calculateInSampleSize(
            sourceWidth = 4000,
            sourceHeight = 3000,
            maxWidth = 1000,
            maxHeight = 1000,
            maxPixels = 16L * 1024L * 1024L,
        )
        assertEquals(2, sample)
    }

    @Test
    fun `swaps dimensions when EXIF rotation is 90 or 270`() {
        // Raw 4000x2000 rotated 90 deg behaves as 2000x4000
        val effective = ImageDecoder.resolveEffectiveBounds(4000, 2000, 90f)
        assertEquals(Pair(2000, 4000), effective)

        val sample = ImageDecoder.calculateInSampleSize(
            sourceWidth = 4000,
            sourceHeight = 2000,
            maxWidth = 1000,
            maxHeight = 1000,
            maxPixels = 16L * 1024L * 1024L,
            swapDimensionsForExif = true,
        )
        assertEquals(2, sample)
    }

    @Test
    fun `enforces maxPixels ceiling even without explicit dimensions`() {
        // 12000x9000 = 108 MP -> /2 = 27 MP, /4 = 6.75 MP (<= 16 MP)
        val sample = ImageDecoder.calculateInSampleSize(
            sourceWidth = 12_000,
            sourceHeight = 9_000,
            maxWidth = null,
            maxHeight = null,
            maxPixels = 16_000_000L,
        )
        assertEquals(4, sample)
        assertTrue((12_000 / sample).toLong() * (9_000 / sample).toLong() <= 16_000_000L)
    }

    @Test
    fun `caps sampleSize at MAX_SAMPLE_SIZE for extreme inputs`() {
        val sample = ImageDecoder.calculateInSampleSize(
            sourceWidth = 100_000,
            sourceHeight = 100_000,
            maxWidth = 100,
            maxHeight = 100,
            maxPixels = 100_000L,
        )
        assertEquals(ImageDecoder.MAX_SAMPLE_SIZE, sample)
    }

    @Test
    fun `returns 1 for invalid non-positive source bounds`() {
        assertEquals(1, ImageDecoder.calculateInSampleSize(0, 100, 50, 50, 1_000_000L))
        assertEquals(1, ImageDecoder.calculateInSampleSize(100, -1, 50, 50, 1_000_000L))
        assertFalse(ImageDecoder.resolveEffectiveBounds(100, 200, 180f) == Pair(200, 100))
    }
}
