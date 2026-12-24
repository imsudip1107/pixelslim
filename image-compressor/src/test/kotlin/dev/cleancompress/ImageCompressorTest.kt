package dev.cleancompress

import dev.cleancompress.internal.CompressionPipeline
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

class ImageCompressorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeBitmap(
        val id: Int,
        val width: Int,
        val height: Int,
        var recycled: Boolean = false,
    )

    private data class Harness(
        val pipeline: CompressionPipeline<FakeBitmap>,
        val cacheDir: File,
        val allocated: MutableList<FakeBitmap>,
        var writtenMetadataTags: Int,
        var metadataShouldFail: Boolean,
        var formatSupported: Boolean,
    )

    private fun createHarness(
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        formatSupported: Boolean = true,
        metadataShouldFail: Boolean = false,
    ): Harness {
        val cacheDir = tempFolder.newFolder("cache_${System.nanoTime()}")
        val allocated = mutableListOf<FakeBitmap>()
        var nextId = 1
        lateinit var harness: Harness

        val pipeline = CompressionPipeline<FakeBitmap>(
            defaultCacheDir = { cacheDir },
            isFormatSupported = { harness.formatSupported },
            bitmapWidth = { it.width },
            bitmapHeight = { it.height },
            recycleBitmap = { it.recycled = true },
            resizeToBounds = { bmp, maxW, maxH, allowUpscale, _ ->
                val target = ImageResizer.computeTargetDimensions(bmp.width, bmp.height, maxW, maxH, allowUpscale)
                if (!ImageResizer.needsResize(bmp.width, bmp.height, target)) {
                    bmp
                } else {
                    FakeBitmap(nextId++, target.width, target.height).also(allocated::add)
                }
            },
            scaleBitmap = { bmp, factor, _ ->
                if (factor >= 1.0) bmp
                else FakeBitmap(
                    nextId++,
                    max(1, (bmp.width * factor).roundToInt()),
                    max(1, (bmp.height * factor).roundToInt()),
                ).also(allocated::add)
            },
            applyOrientation = { bmp, transform ->
                if (transform.isIdentity) bmp
                else {
                    val w = if (transform.swapsDimensions) bmp.height else bmp.width
                    val h = if (transform.swapsDimensions) bmp.width else bmp.height
                    FakeBitmap(nextId++, w, h).also(allocated::add)
                }
            },
            encodeToFile = { bmp, outFile, _, quality, _ ->
                val bytes = ByteArray(max(64, (bmp.width * bmp.height / 100) * max(1, quality) / 10))
                outFile.writeBytes(bytes)
                bytes.size.toLong()
            },
            measureEncodedSize = { bmp, _, quality, _ ->
                max(64, (bmp.width * bmp.height / 100) * max(1, quality) / 10).toLong()
            },
            writeMetadata = { _, _, metadata, policy, _, _, _ ->
                if (harness.metadataShouldFail) {
                    throw CompressionException.MetadataException("Simulated EXIF write error")
                }
                val copied = MetadataProcessor.filterTags(metadata.attributes, policy).size
                harness.writtenMetadataTags = copied
                copied
            },
            supportsNioMove = false,
            ioDispatcher = dispatcher,
            computationDispatcher = dispatcher,
        )

        harness = Harness(
            pipeline = pipeline,
            cacheDir = cacheDir,
            allocated = allocated,
            writtenMetadataTags = 0,
            metadataShouldFail = metadataShouldFail,
            formatSupported = formatSupported,
        )
        return harness
    }

    @Test
    fun `orients resizes writes EXIF and recycles pipeline-owned bitmaps`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher)
        val source = FakeBitmap(id = 0, width = 4000, height = 2000)
        val exif = ExifMetadata(
            orientation = 6,
            transform = MetadataProcessor.resolveOrientationTransform(6),
            attributes = mapOf("Make" to "Pixel", "GPSLatitude" to "37/1,0/1,0/1"),
        )

        val result = harness.pipeline.execute(
            CompressionOptions(
                format = OutputFormat.JPEG,
                quality = 75,
                maxWidth = 1000,
                maxHeight = 1000,
                autoOrient = true,
                exifPolicy = ExifPolicy.PRESERVE_NON_LOCATION,
            )
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = source,
                originalWidth = 4000,
                originalHeight = 2000,
                originalSizeBytes = 2_000_000L,
                displayName = "camera photo%.jpg",
                sampleSizeUsed = 2,
                metadata = exif,
                ownedByPipeline = true,
            )
        }

        // Rotated 90 deg: 4000x2000 -> 2000x4000 -> fit 1000x1000 = 500x1000
        assertEquals(500, result.outputWidth)
        assertEquals(1000, result.outputHeight)
        assertEquals(1, result.exifTagsCopied) // GPS stripped
        assertEquals("camera_photo.jpg", result.outputFile.name)
        assertTrue(result.outputFile.exists())
        assertTrue(source.recycled)
        assertTrue(harness.allocated.all { it.recycled })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `preserves caller-owned Bitmap when recycleInputBitmap is false`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher)
        val callerBitmap = FakeBitmap(id = 0, width = 800, height = 600)

        val result = harness.pipeline.execute(
            CompressionOptions(
                format = OutputFormat.PNG,
                quality = 50,
                recycleInputBitmap = false,
            )
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = callerBitmap,
                originalWidth = 800,
                originalHeight = 600,
                originalSizeBytes = null,
                displayName = "icon",
                sampleSizeUsed = 1,
                metadata = ExifMetadata.EMPTY,
                ownedByPipeline = false,
            )
        }

        assertFalse(callerBitmap.recycled)
        assertEquals(OutputFormat.PNG, result.format)
        assertTrue(result.warnings.any { it.contains("PNG is lossless") })
    }

    @Test
    fun `recycles caller-owned Bitmap when recycleInputBitmap is true`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher)
        val callerBitmap = FakeBitmap(id = 0, width = 800, height = 600)

        harness.pipeline.execute(
            CompressionOptions(
                format = OutputFormat.JPEG,
                recycleInputBitmap = true,
            )
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = callerBitmap,
                originalWidth = 800,
                originalHeight = 600,
                originalSizeBytes = null,
                displayName = "temp",
                sampleSizeUsed = 1,
                metadata = ExifMetadata.EMPTY,
                ownedByPipeline = false,
            )
        }

        assertTrue(callerBitmap.recycled)
    }

    @Test
    fun `records warning on metadata failure when strictMetadata is false`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher, metadataShouldFail = true)
        val source = FakeBitmap(0, 1000, 1000)

        val result = harness.pipeline.execute(
            CompressionOptions(exifPolicy = ExifPolicy.PRESERVE, strictMetadata = false)
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = source,
                originalWidth = 1000,
                originalHeight = 1000,
                originalSizeBytes = 100_000L,
                displayName = "photo",
                sampleSizeUsed = 1,
                metadata = ExifMetadata(attributes = mapOf("Make" to "Test")),
                ownedByPipeline = true,
            )
        }

        assertEquals(0, result.exifTagsCopied)
        assertTrue(result.outputFile.exists())
        assertTrue(result.warnings.any { it.contains("Metadata write skipped") })
    }

    @Test(expected = CompressionException.MetadataException::class)
    fun `throws MetadataException when strictMetadata is true`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher, metadataShouldFail = true)
        val source = FakeBitmap(0, 1000, 1000)

        harness.pipeline.execute(
            CompressionOptions(exifPolicy = ExifPolicy.PRESERVE, strictMetadata = true)
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = source,
                originalWidth = 1000,
                originalHeight = 1000,
                originalSizeBytes = 100_000L,
                displayName = "photo",
                sampleSizeUsed = 1,
                metadata = ExifMetadata(attributes = mapOf("Make" to "Test")),
                ownedByPipeline = true,
            )
        }
    }

    @Test(expected = CompressionException.UnsupportedFormatException::class)
    fun `throws UnsupportedFormatException when encoder rejects format`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher, formatSupported = false)
        val source = FakeBitmap(0, 1000, 1000)

        harness.pipeline.execute(CompressionOptions(format = OutputFormat.WEBP_LOSSLESS)) {
            CompressionPipeline.LoadedInput(
                bitmap = source,
                originalWidth = 1000,
                originalHeight = 1000,
                originalSizeBytes = null,
                displayName = "lossless",
                sampleSizeUsed = 1,
                metadata = ExifMetadata.EMPTY,
                ownedByPipeline = true,
            )
        }
    }

    @Test
    fun `targetFileSizeBytes solves under budget and leaves no temp files`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher)
        val source = FakeBitmap(0, 2000, 2000)
        val outFile = File(tempFolder.newFolder("dest"), "budget.jpg")

        val result = harness.pipeline.execute(
            CompressionOptions(
                format = OutputFormat.JPEG,
                quality = 95,
                targetFileSizeBytes = 5_000L,
                output = OutputSpec.ToFile(outFile, overwrite = true),
            )
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = source,
                originalWidth = 2000,
                originalHeight = 2000,
                originalSizeBytes = 500_000L,
                displayName = "big.jpg",
                sampleSizeUsed = 1,
                metadata = ExifMetadata.EMPTY,
                ownedByPipeline = true,
            )
        }

        assertEquals(outFile, result.outputFile)
        assertTrue(result.outputSizeBytes <= 5_000L)
        val leftovers = outFile.parentFile?.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue("Expected no leftover temp files, found $leftovers", leftovers.isEmpty())
    }

    @Test(expected = CompressionException.TargetSizeUnreachableException::class)
    fun `throws TargetSizeUnreachableException when target is impossibly small`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher)
        val source = FakeBitmap(0, 2000, 2000)

        harness.pipeline.execute(
            CompressionOptions(
                format = OutputFormat.JPEG,
                quality = 90,
                targetFileSizeBytes = 10L, // Fake encode minimum is 64 bytes
            )
        ) {
            CompressionPipeline.LoadedInput(
                bitmap = source,
                originalWidth = 2000,
                originalHeight = 2000,
                originalSizeBytes = 500_000L,
                displayName = "tiny",
                sampleSizeUsed = 1,
                metadata = ExifMetadata.EMPTY,
                ownedByPipeline = true,
            )
        }
    }
}
