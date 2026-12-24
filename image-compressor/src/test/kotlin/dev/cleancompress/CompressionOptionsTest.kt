package dev.cleancompress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class CompressionOptionsTest {

    @Test
    fun `default options pass validation`() {
        CompressionOptions().validate()
    }

    @Test
    fun `boundary quality values 0 and 100 are valid`() {
        CompressionOptions(quality = 0).validate()
        CompressionOptions(quality = 100).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `negative quality throws InvalidOptionsException`() {
        CompressionOptions(quality = -1).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `quality above 100 throws InvalidOptionsException`() {
        CompressionOptions(quality = 101).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `non-positive maxWidth throws InvalidOptionsException`() {
        CompressionOptions(maxWidth = 0).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `non-positive maxHeight throws InvalidOptionsException`() {
        CompressionOptions(maxHeight = -50).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `non-positive targetFileSizeBytes throws InvalidOptionsException`() {
        CompressionOptions(targetFileSizeBytes = 0L).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `tolerance ratio outside range throws InvalidOptionsException`() {
        CompressionOptions(targetSizeToleranceRatio = 0.75).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `NaN tolerance ratio throws InvalidOptionsException`() {
        CompressionOptions(targetSizeToleranceRatio = Double.NaN).validate()
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `non-positive maxDecodePixels throws InvalidOptionsException`() {
        CompressionOptions(maxDecodePixels = -1L).validate()
    }

    @Test
    fun `OutputFormat maps MIME types accurately`() {
        assertEquals(OutputFormat.JPEG, OutputFormat.fromMimeType("image/jpeg"))
        assertEquals(OutputFormat.JPEG, OutputFormat.fromMimeType("IMAGE/JPG"))
        assertEquals(OutputFormat.PNG, OutputFormat.fromMimeType("image/png"))
        assertEquals(OutputFormat.PNG, OutputFormat.fromMimeType("image/gif"))
        assertEquals(OutputFormat.WEBP_LOSSY, OutputFormat.fromMimeType("image/webp"))
        assertEquals(OutputFormat.JPEG, OutputFormat.fromMimeType("image/heic"))
        assertEquals(OutputFormat.JPEG, OutputFormat.fromMimeType(null))
    }

    @Test
    fun `CompressionResult computes savings metrics accurately`() {
        val result = CompressionResult(
            outputFile = File("out.jpg"),
            format = OutputFormat.JPEG,
            mimeType = "image/jpeg",
            originalWidth = 4000,
            originalHeight = 3000,
            outputWidth = 1000,
            outputHeight = 750,
            originalSizeBytes = 2_000_000L,
            outputSizeBytes = 500_000L,
            qualityUsed = 80,
            decodeSampleSize = 2,
            scaleApplied = 1.0,
            exifTagsCopied = 5,
        )

        assertEquals(1_500_000L, result.spaceSavedBytes)
        assertEquals(75.0, result.spaceSavedPercent!!, 0.0001)
        assertEquals(0.25, result.compressionRatio!!, 0.0001)
    }

    @Test
    fun `CompressionResult returns null savings when originalSizeBytes is null`() {
        val result = CompressionResult(
            outputFile = File("out.jpg"),
            format = OutputFormat.JPEG,
            mimeType = "image/jpeg",
            originalWidth = 800,
            originalHeight = 600,
            outputWidth = 800,
            outputHeight = 600,
            originalSizeBytes = null,
            outputSizeBytes = 40_000L,
            qualityUsed = 80,
            decodeSampleSize = 1,
            scaleApplied = 1.0,
            exifTagsCopied = 0,
        )

        assertNull(result.spaceSavedBytes)
        assertNull(result.spaceSavedPercent)
        assertNull(result.compressionRatio)
    }
}
