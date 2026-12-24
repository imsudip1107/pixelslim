package dev.cleancompress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageResizerTest {

    @Test
    fun `preserves aspect ratio for landscape image inside square box`() {
        val result = ImageResizer.computeTargetDimensions(4000, 2000, 1000, 1000)
        assertEquals(TargetDimensions(1000, 500), result)
    }

    @Test
    fun `preserves aspect ratio for portrait image inside square box`() {
        val result = ImageResizer.computeTargetDimensions(2000, 4000, 1000, 1000)
        assertEquals(TargetDimensions(500, 1000), result)
    }

    @Test
    fun `does not upscale when allowUpscale is false`() {
        val result = ImageResizer.computeTargetDimensions(640, 480, 1920, 1080, allowUpscale = false)
        assertEquals(TargetDimensions(640, 480), result)
        assertFalse(ImageResizer.needsResize(640, 480, result))
    }

    @Test
    fun `upscales preserving aspect ratio when allowUpscale is true`() {
        val result = ImageResizer.computeTargetDimensions(400, 200, 1000, 1000, allowUpscale = true)
        assertEquals(TargetDimensions(1000, 500), result)
        assertTrue(ImageResizer.needsResize(400, 200, result))
    }

    @Test
    fun `handles single maxWidth constraint`() {
        val result = ImageResizer.computeTargetDimensions(2000, 1000, maxWidth = 500, maxHeight = null)
        assertEquals(TargetDimensions(500, 250), result)
    }

    @Test
    fun `handles single maxHeight constraint`() {
        val result = ImageResizer.computeTargetDimensions(2000, 1000, maxWidth = null, maxHeight = 250)
        assertEquals(TargetDimensions(500, 250), result)
    }

    @Test
    fun `returns original dimensions when both bounds are null`() {
        val result = ImageResizer.computeTargetDimensions(1234, 5678, null, null)
        assertEquals(TargetDimensions(1234, 5678), result)
    }

    @Test
    fun `clamps tiny scaled dimensions to at least 1x1`() {
        val result = ImageResizer.computeScaledDimensions(10, 5, 0.01)
        assertEquals(TargetDimensions(1, 1), result)
    }

    @Test
    fun `proportional scale multiplies both axes accurately`() {
        val result = ImageResizer.computeScaledDimensions(1000, 800, 0.5)
        assertEquals(TargetDimensions(500, 400), result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects non-positive source dimensions`() {
        ImageResizer.computeTargetDimensions(0, 100, 50, 50)
    }
}
