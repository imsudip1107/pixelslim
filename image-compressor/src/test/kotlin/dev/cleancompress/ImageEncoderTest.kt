package dev.cleancompress

import dev.cleancompress.internal.SafeFileWriter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ImageEncoderTest {

    @Test
    fun `JPEG PNG and WEBP_LOSSY are supported on API 23 through 35`() {
        for (sdk in listOf(23, 26, 29, 30, 34, 35)) {
            assertTrue(ImageEncoder.isFormatSupported(OutputFormat.JPEG, sdk))
            assertTrue(ImageEncoder.isFormatSupported(OutputFormat.PNG, sdk))
            assertTrue(ImageEncoder.isFormatSupported(OutputFormat.WEBP_LOSSY, sdk))
        }
    }

    @Test
    fun `WEBP_LOSSLESS requires API 30 or higher`() {
        assertFalse(ImageEncoder.isFormatSupported(OutputFormat.WEBP_LOSSLESS, 23))
        assertFalse(ImageEncoder.isFormatSupported(OutputFormat.WEBP_LOSSLESS, 29))
        assertTrue(ImageEncoder.isFormatSupported(OutputFormat.WEBP_LOSSLESS, 30))
        assertTrue(ImageEncoder.isFormatSupported(OutputFormat.WEBP_LOSSLESS, 35))
    }

    @Test(expected = CompressionException.UnsupportedFormatException::class)
    fun `validateEncodeRequest rejects WEBP_LOSSLESS on API 29`() {
        ImageEncoder.validateEncodeRequest(OutputFormat.WEBP_LOSSLESS, 80, sdkInt = 29)
    }

    @Test(expected = CompressionException.InvalidOptionsException::class)
    fun `validateEncodeRequest rejects out-of-range quality`() {
        ImageEncoder.validateEncodeRequest(OutputFormat.JPEG, 150, sdkInt = 34)
    }

    @Test
    fun `alpha flattening triggers only for JPEG with alpha channel`() {
        assertTrue(ImageEncoder.shouldFlattenAlpha(OutputFormat.JPEG, hasAlpha = true))
        assertFalse(ImageEncoder.shouldFlattenAlpha(OutputFormat.JPEG, hasAlpha = false))
        assertFalse(ImageEncoder.shouldFlattenAlpha(OutputFormat.PNG, hasAlpha = true))
        assertFalse(ImageEncoder.shouldFlattenAlpha(OutputFormat.WEBP_LOSSY, hasAlpha = true))
        assertFalse(ImageEncoder.shouldFlattenAlpha(OutputFormat.WEBP_LOSSLESS, hasAlpha = true))
    }

    @Test
    fun `SafeFileWriter maps ENOSPC errors to InsufficientStorageException`() {
        val enospc = IOException("write failed: ENOSPC (No space left on device)")
        val mapped = SafeFileWriter.mapIoException("encode", enospc)
        assertTrue(mapped is CompressionException.InsufficientStorageException)

        val generic = IOException("Permission denied")
        val mappedGeneric = SafeFileWriter.mapIoException("encode", generic)
        assertTrue(mappedGeneric is CompressionException.OutputWriteException)
    }
}
