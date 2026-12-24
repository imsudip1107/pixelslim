package dev.pixelslim

import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.model.ImageMetadata
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.model.SampleArtStyle
import dev.pixelslim.data.repository.SizeEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SizeEstimatorTest {

    private val sampleImage = MediaImage(
        id = "test_01",
        fileName = "test.jpg",
        mimeType = "image/jpeg",
        width = 4000,
        height = 3000,
        sizeBytes = 5_000_000L,
        artStyle = SampleArtStyle.ALPINE_LAKE,
        capturedTimestampMillis = 0L,
        metadata = ImageMetadata(gpsLocation = "37.77, -122.41"),
    )

    @Test
    fun `fitLongEdge scales proportionally without upscaling`() {
        assertEquals(Pair(1920, 1440), SizeEstimator.fitLongEdge(4000, 3000, 1920))
        assertEquals(Pair(960, 1280), SizeEstimator.fitLongEdge(3000, 4000, 1280))
        assertEquals(Pair(800, 600), SizeEstimator.fitLongEdge(800, 600, 1920))
        assertEquals(Pair(4000, 3000), SizeEstimator.fitLongEdge(4000, 3000, null))
    }

    @Test
    fun `aspect ratio helpers compute paired dimensions accurately`() {
        assertEquals(1500, SizeEstimator.heightForWidth(4000, 3000, 2000))
        assertEquals(2000, SizeEstimator.widthForHeight(4000, 3000, 1500))
    }

    @Test
    fun `lower quality reduces estimated JPEG size`() {
        val highQ = SizeEstimator.estimate(
            sampleImage,
            CompressionConfig(format = AppImageFormat.JPEG, quality = 95, exifPolicy = AppExifPolicy.STRIP_ALL),
        )
        val lowQ = SizeEstimator.estimate(
            sampleImage,
            CompressionConfig(format = AppImageFormat.JPEG, quality = 40, exifPolicy = AppExifPolicy.STRIP_ALL),
        )
        assertTrue("Expected Q40 (${lowQ.estimatedBytes}) < Q95 (${highQ.estimatedBytes})", lowQ.estimatedBytes < highQ.estimatedBytes)
    }

    @Test
    fun `WEBP_LOSSY estimates smaller than JPEG at matching quality`() {
        val jpg = SizeEstimator.estimate(
            sampleImage,
            CompressionConfig(format = AppImageFormat.JPEG, quality = 80, exifPolicy = AppExifPolicy.STRIP_ALL),
        )
        val webp = SizeEstimator.estimate(
            sampleImage,
            CompressionConfig(format = AppImageFormat.WEBP_LOSSY, quality = 80, exifPolicy = AppExifPolicy.STRIP_ALL),
        )
        assertTrue("Expected WebP (${webp.estimatedBytes}) < JPEG (${jpg.estimatedBytes})", webp.estimatedBytes < jpg.estimatedBytes)
    }

    @Test
    fun `preserving EXIF adds overhead over stripping`() {
        val stripped = SizeEstimator.estimate(
            sampleImage,
            CompressionConfig(format = AppImageFormat.JPEG, quality = 80, exifPolicy = AppExifPolicy.STRIP_ALL),
        )
        val preserved = SizeEstimator.estimate(
            sampleImage,
            CompressionConfig(format = AppImageFormat.JPEG, quality = 80, exifPolicy = AppExifPolicy.PRESERVE_ALL),
        )
        assertTrue(preserved.estimatedBytes > stripped.estimatedBytes)
    }
}
