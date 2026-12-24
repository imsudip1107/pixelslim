package dev.pixelslim

import dev.cleancompress.CompressionException
import dev.cleancompress.ExifPolicy
import dev.cleancompress.OutputFormat
import dev.cleancompress.OutputSpec
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.CompressionConfig
import dev.pixelslim.data.repository.CompressionMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CompressionMapperTest {

    @Test
    fun `maps all AppImageFormat values to matching engine OutputFormat`() {
        assertEquals(OutputFormat.JPEG, CompressionMapper.toEngineFormat(AppImageFormat.JPEG))
        assertEquals(OutputFormat.PNG, CompressionMapper.toEngineFormat(AppImageFormat.PNG))
        assertEquals(OutputFormat.WEBP_LOSSY, CompressionMapper.toEngineFormat(AppImageFormat.WEBP_LOSSY))
        assertEquals(OutputFormat.WEBP_LOSSLESS, CompressionMapper.toEngineFormat(AppImageFormat.WEBP_LOSSLESS))
    }

    @Test
    fun `maps all AppExifPolicy values to matching engine ExifPolicy`() {
        assertEquals(ExifPolicy.STRIP, CompressionMapper.toEngineExifPolicy(AppExifPolicy.STRIP_ALL))
        assertEquals(ExifPolicy.PRESERVE_NON_LOCATION, CompressionMapper.toEngineExifPolicy(AppExifPolicy.KEEP_CAMERA_ONLY))
        assertEquals(ExifPolicy.PRESERVE, CompressionMapper.toEngineExifPolicy(AppExifPolicy.PRESERVE_ALL))
    }

    @Test
    fun `toEngineOptions clamps quality guards zero dimensions and configures staging dir`() {
        val dir = File("build/tmp/staging")
        val options = CompressionMapper.toEngineOptions(
            config = CompressionConfig(
                format = AppImageFormat.WEBP_LOSSY,
                quality = 140,
                outputWidth = 0,
                outputHeight = 1080,
                exifPolicy = AppExifPolicy.KEEP_CAMERA_ONLY,
                autoOrient = true,
            ),
            stagingDir = dir,
            outputBaseName = "slim_sample",
        )

        assertEquals(OutputFormat.WEBP_LOSSY, options.format)
        assertEquals(100, options.quality)
        assertEquals(null, options.maxWidth)
        assertEquals(1080, options.maxHeight)
        assertFalse(options.allowUpscale)
        assertTrue(options.autoOrient)
        assertTrue(options.progressiveDownscale)
        assertEquals(ExifPolicy.PRESERVE_NON_LOCATION, options.exifPolicy)
        assertEquals(OutputSpec.ToDirectory(dir, "slim_sample", overwrite = false), options.output)
    }

    @Test
    fun `buildOutputBaseName strips original extension and sanitizes prefix`() {
        assertEquals(
            "slim_photo_2026",
            CompressionMapper.buildOutputBaseName("photo_2026.HEIC", "slim_"),
        )
        assertEquals(
            "a_b_cat",
            CompressionMapper.buildOutputBaseName("cat.png", "a/b%"),
        )
    }

    @Test
    fun `toUserMessage maps engine exceptions to actionable messages`() {
        val enospc = CompressionMapper.toUserMessage(
            CompressionException.InsufficientStorageException("ENOSPC")
        )
        assertTrue(enospc.contains("storage space", ignoreCase = true))

        val decode = CompressionMapper.toUserMessage(
            CompressionException.ImageDecodeException("bad bytes")
        )
        assertTrue(decode.contains("decode", ignoreCase = true))

        val unsupported = CompressionMapper.toUserMessage(
            CompressionException.UnsupportedFormatException("Requires API 30+")
        )
        assertTrue(unsupported.contains("API 30", ignoreCase = true))

        val sec = CompressionMapper.toUserMessage(SecurityException("Permission denied"))
        assertTrue(sec.contains("permission", ignoreCase = true))
    }
}
