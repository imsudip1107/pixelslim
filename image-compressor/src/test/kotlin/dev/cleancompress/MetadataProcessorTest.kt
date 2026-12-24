package dev.cleancompress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataProcessorTest {

    @Test
    fun `resolves all 8 EXIF orientation values accurately`() {
        assertTrue(MetadataProcessor.resolveOrientationTransform(0).isIdentity)
        assertTrue(MetadataProcessor.resolveOrientationTransform(1).isIdentity)

        assertEquals(
            OrientationTransform(rotationDegrees = 0f, flipHorizontal = true),
            MetadataProcessor.resolveOrientationTransform(2),
        )
        assertEquals(
            OrientationTransform(rotationDegrees = 180f),
            MetadataProcessor.resolveOrientationTransform(3),
        )
        assertEquals(
            OrientationTransform(rotationDegrees = 0f, flipVertical = true),
            MetadataProcessor.resolveOrientationTransform(4),
        )
        assertEquals(
            OrientationTransform(rotationDegrees = 90f, flipHorizontal = true),
            MetadataProcessor.resolveOrientationTransform(5),
        )
        assertEquals(
            OrientationTransform(rotationDegrees = 90f),
            MetadataProcessor.resolveOrientationTransform(6),
        )
        assertEquals(
            OrientationTransform(rotationDegrees = 270f, flipHorizontal = true),
            MetadataProcessor.resolveOrientationTransform(7),
        )
        assertEquals(
            OrientationTransform(rotationDegrees = 270f),
            MetadataProcessor.resolveOrientationTransform(8),
        )
    }

    @Test
    fun `swapsDimensions is true only for 90 and 270 degree orientations`() {
        assertTrue(MetadataProcessor.resolveOrientationTransform(5).swapsDimensions)
        assertTrue(MetadataProcessor.resolveOrientationTransform(6).swapsDimensions)
        assertTrue(MetadataProcessor.resolveOrientationTransform(7).swapsDimensions)
        assertTrue(MetadataProcessor.resolveOrientationTransform(8).swapsDimensions)

        assertFalse(MetadataProcessor.resolveOrientationTransform(1).swapsDimensions)
        assertFalse(MetadataProcessor.resolveOrientationTransform(2).swapsDimensions)
        assertFalse(MetadataProcessor.resolveOrientationTransform(3).swapsDimensions)
        assertFalse(MetadataProcessor.resolveOrientationTransform(4).swapsDimensions)
    }

    @Test
    fun `filterTags honors STRIP PRESERVE_NON_LOCATION and PRESERVE policies`() {
        val sample = mapOf(
            "Make" to "Google",
            "Model" to "Pixel",
            "DateTimeOriginal" to "2026:12:23 12:00:00",
            "GPSLatitude" to "37/1,25/1,0/1",
            "GPSLongitude" to "122/1,5/1,0/1",
            "MakerNote" to "proprietary-binary-blob",
            "ThumbnailImageLength" to "1234",
        )

        assertTrue(MetadataProcessor.filterTags(sample, ExifPolicy.STRIP).isEmpty())

        val nonLocation = MetadataProcessor.filterTags(sample, ExifPolicy.PRESERVE_NON_LOCATION)
        assertEquals(setOf("Make", "Model", "DateTimeOriginal"), nonLocation.keys)

        val preserved = MetadataProcessor.filterTags(sample, ExifPolicy.PRESERVE)
        assertEquals(
            setOf("Make", "Model", "DateTimeOriginal", "GPSLatitude", "GPSLongitude"),
            preserved.keys,
        )
    }

    @Test
    fun `isExifSupportedMimeType recognizes standard EXIF containers`() {
        assertTrue(MetadataProcessor.isExifSupportedMimeType("image/jpeg"))
        assertTrue(MetadataProcessor.isExifSupportedMimeType("image/webp"))
        assertTrue(MetadataProcessor.isExifSupportedMimeType("image/png"))
        assertTrue(MetadataProcessor.isExifSupportedMimeType("image/heic"))
        assertFalse(MetadataProcessor.isExifSupportedMimeType("image/bmp"))
    }
}
