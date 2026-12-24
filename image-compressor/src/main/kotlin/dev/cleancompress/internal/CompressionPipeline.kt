package dev.cleancompress.internal

import dev.cleancompress.CompressionException
import dev.cleancompress.CompressionOptions
import dev.cleancompress.CompressionResult
import dev.cleancompress.ExifMetadata
import dev.cleancompress.OutputFormat
import dev.cleancompress.OutputSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pure-Kotlin generic orchestration engine driving [dev.cleancompress.ImageCompressor].
 *
 * Parameterizing on bitmap handle [B] enables full end-to-end JVM unit testing of decoding,
 * orientation, resizing, target-size binary search, encoding, metadata handling, atomic file
 * commits, recycling semantics, cancellation, and error propagation without Robolectric or mocks.
 */
internal class CompressionPipeline<B : Any>(
    private val defaultCacheDir: () -> File,
    private val isFormatSupported: (OutputFormat) -> Boolean,
    private val bitmapWidth: (B) -> Int,
    private val bitmapHeight: (B) -> Int,
    private val recycleBitmap: (B) -> Unit,
    private val resizeToBounds: (B, Int?, Int?, Boolean, Boolean) -> B,
    private val scaleBitmap: (B, Double, Boolean) -> B,
    private val applyOrientation: (B, dev.cleancompress.OrientationTransform) -> B,
    private val encodeToFile: (B, File, OutputFormat, Int, Int) -> Long,
    private val measureEncodedSize: (B, OutputFormat, Int, Int) -> Long,
    private val writeMetadata: (File, OutputFormat, ExifMetadata, dev.cleancompress.ExifPolicy, Boolean, Int, Int) -> Int,
    private val supportsNioMove: Boolean,
    private val ioDispatcher: CoroutineDispatcher,
    private val computationDispatcher: CoroutineDispatcher,
) {

    data class LoadedInput<B : Any>(
        val bitmap: B,
        val originalWidth: Int,
        val originalHeight: Int,
        val originalSizeBytes: Long?,
        val displayName: String?,
        val sampleSizeUsed: Int,
        val metadata: ExifMetadata,
        val ownedByPipeline: Boolean,
    )

    suspend fun execute(
        options: CompressionOptions,
        loadInput: suspend () -> LoadedInput<B>,
    ): CompressionResult {
        options.validate()

        if (!isFormatSupported(options.format)) {
            throw CompressionException.UnsupportedFormatException(
                "${options.format.name} encoding is not supported on this Android API level."
            )
        }

        val warnings = mutableListOf<String>()
        if (options.format == OutputFormat.PNG && options.quality != CompressionOptions.MAX_QUALITY && options.targetFileSizeBytes == null) {
            warnings += "PNG is lossless; Android's encoder ignores quality=${options.quality}. Use maxWidth/maxHeight or targetFileSizeBytes to reduce PNG size."
        }

        val loaded = withContext(ioDispatcher) {
            coroutineContext.ensureActive()
            loadInput()
        }

        var working: B = loaded.bitmap
        var workingOwned = loaded.ownedByPipeline
        var tempFile: File? = null

        try {
            // 1. CPU phase: orient + resize + optional target-size search.
            val prepared = withContext(computationDispatcher) {
                coroutineContext.ensureActive()

                if (options.autoOrient && !loaded.metadata.transform.isIdentity) {
                    val oriented = applyOrientation(working, loaded.metadata.transform)
                    if (oriented !== working) {
                        if (workingOwned) recycleBitmap(working)
                        working = oriented
                        workingOwned = true
                    }
                }

                coroutineContext.ensureActive()

                val resized = resizeToBounds(
                    working,
                    options.maxWidth,
                    options.maxHeight,
                    options.allowUpscale,
                    options.progressiveDownscale,
                )
                if (resized !== working) {
                    if (workingOwned) recycleBitmap(working)
                    working = resized
                    workingOwned = true
                }

                var chosenScale = 1.0
                var chosenQuality = options.quality

                val targetBytes = options.targetFileSizeBytes
                if (targetBytes != null) {
                    val solverOutcome = FileSizeSolver.solve(
                        targetBytes = targetBytes,
                        maxQuality = options.quality,
                        minQuality = CompressionOptions.MIN_QUALITY,
                        minScalePercent = 10,
                        toleranceRatio = options.targetSizeToleranceRatio,
                        searchQuality = options.format.supportsLossyQuality,
                    ) { scalePercent, quality ->
                        coroutineContext.ensureActive()
                        val factor = scalePercent / 100.0
                        val candidate = if (scalePercent < 100) {
                            scaleBitmap(working, factor, options.progressiveDownscale)
                        } else {
                            working
                        }
                        try {
                            measureEncodedSize(
                                candidate,
                                options.format,
                                quality,
                                options.jpegBackgroundColor,
                            )
                        } finally {
                            if (candidate !== working) {
                                recycleBitmap(candidate)
                            }
                        }
                    }

                    val solution = solverOutcome.solution
                        ?: throw CompressionException.TargetSizeUnreachableException(
                            targetBytes = targetBytes,
                            smallestAchievedBytes = solverOutcome.smallestAttemptBytes,
                        )

                    chosenScale = solution.scaleFactor
                    chosenQuality = solution.quality

                    if (solution.scalePercent < 100) {
                        val scaled = scaleBitmap(working, chosenScale, options.progressiveDownscale)
                        if (scaled !== working) {
                            if (workingOwned) recycleBitmap(working)
                            working = scaled
                            workingOwned = true
                        }
                    }
                }

                Triple(working, chosenScale, chosenQuality)
            }

            working = prepared.first
            val scaleApplied = prepared.second
            val qualityUsed = prepared.third
            val outputWidth = bitmapWidth(working)
            val outputHeight = bitmapHeight(working)

            // 2. I/O phase: resolve destination, encode to sibling temp file, apply EXIF, commit atomically.
            return withContext(ioDispatcher) {
                coroutineContext.ensureActive()

                val destination = resolveDestination(options.output, loaded.displayName, options.format)
                val overwrite = when (val spec = options.output) {
                    is OutputSpec.ToFile -> spec.overwrite
                    is OutputSpec.ToDirectory -> spec.overwrite
                    is OutputSpec.DefaultCache -> false
                }
                val tempParent = destination.parentFile ?: defaultCacheDir()
                tempFile = SafeFileWriter.createTempFile(tempParent, options.format.fileExtension)

                encodeToFile(
                    working,
                    tempFile!!,
                    options.format,
                    qualityUsed,
                    options.jpegBackgroundColor,
                )

                coroutineContext.ensureActive()

                val copiedTags = try {
                    writeMetadata(
                        tempFile!!,
                        options.format,
                        loaded.metadata,
                        options.exifPolicy,
                        options.autoOrient,
                        outputWidth,
                        outputHeight,
                    )
                } catch (e: CompressionException.MetadataException) {
                    if (options.strictMetadata) {
                        throw e
                    }
                    warnings += "Metadata write skipped: ${e.message}"
                    0
                }

                val finalSizeBytes = tempFile!!.length()
                SafeFileWriter.commit(
                    tempFile = tempFile!!,
                    destination = destination,
                    overwrite = overwrite,
                    supportsNioMove = supportsNioMove,
                )
                tempFile = null // Committed successfully; do not delete.

                CompressionResult(
                    outputFile = destination,
                    format = options.format,
                    mimeType = options.format.mimeType,
                    originalWidth = loaded.originalWidth,
                    originalHeight = loaded.originalHeight,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight,
                    originalSizeBytes = loaded.originalSizeBytes,
                    outputSizeBytes = finalSizeBytes,
                    qualityUsed = qualityUsed,
                    decodeSampleSize = loaded.sampleSizeUsed,
                    scaleApplied = scaleApplied,
                    exifTagsCopied = copiedTags,
                    warnings = warnings.toList(),
                )
            }
        } catch (e: CancellationException) {
            SafeFileWriter.deleteQuietly(tempFile)
            throw e
        } catch (e: Throwable) {
            SafeFileWriter.deleteQuietly(tempFile)
            throw e
        } finally {
            // Recycle pipeline-owned intermediate/decoded bitmaps, and caller input only if opted in.
            val isOriginalCallerInput = working === loaded.bitmap && !loaded.ownedByPipeline
            if (workingOwned && !isOriginalCallerInput) {
                recycleBitmap(working)
            }
            if (options.recycleInputBitmap && !loaded.ownedByPipeline) {
                recycleBitmap(loaded.bitmap)
            }
        }
    }

    private fun resolveDestination(
        output: OutputSpec,
        sourceDisplayName: String?,
        format: OutputFormat,
    ): File {
        return when (output) {
            is OutputSpec.DefaultCache -> {
                val dir = defaultCacheDir()
                SafeFileWriter.ensureDirectory(dir)
                FileNameSanitizer.resolveUniqueFile(
                    directory = dir,
                    baseName = sourceDisplayName,
                    extension = format.fileExtension,
                    overwrite = false,
                )
            }
            is OutputSpec.ToDirectory -> {
                SafeFileWriter.ensureDirectory(output.directory)
                FileNameSanitizer.resolveUniqueFile(
                    directory = output.directory,
                    baseName = output.baseName ?: sourceDisplayName,
                    extension = format.fileExtension,
                    overwrite = output.overwrite,
                )
            }
            is OutputSpec.ToFile -> {
                val parent = output.file.parentFile
                if (parent != null) {
                    SafeFileWriter.ensureDirectory(parent)
                }
                if (output.file.exists() && !output.overwrite) {
                    throw CompressionException.OutputWriteException(
                        "Destination file already exists and overwrite is disabled: ${output.file.absolutePath}"
                    )
                }
                output.file
            }
        }
    }
}
