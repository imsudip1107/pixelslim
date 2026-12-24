package dev.pixelslim.ui.screens.editor

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.ProcessingState
import dev.pixelslim.data.storage.MediaStoreOutputWriter
import dev.pixelslim.data.storage.StoragePermissionHelper
import dev.pixelslim.ui.components.ComparisonMode
import dev.pixelslim.ui.components.DimensionsEditorCard
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.ExifPolicySegmentedRow
import dev.pixelslim.ui.components.FormatSelectorCard
import dev.pixelslim.ui.components.FormatTag
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.InfoBanner
import dev.pixelslim.ui.components.PreviewLoadState
import dev.pixelslim.ui.components.QualitySliderCard
import dev.pixelslim.ui.components.RealPreviewContent
import dev.pixelslim.ui.components.SamplePhotoArt
import dev.pixelslim.ui.components.SavingsBadge
import dev.pixelslim.ui.components.SplitComparisonView
import dev.pixelslim.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressionEditorScreen(
    onNavigateBack: () -> Unit,
    onEditMetadata: (String) -> Unit,
    onCompressionComplete: (String) -> Unit,
    viewModel: CompressionEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSplitPreview by remember { mutableStateOf(false) }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startCompression()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.completedRecordId.collect { recordId ->
            onCompressionComplete(recordId)
        }
    }

    val image = state.image
    val hasRealUri = !image?.pickedUriString.isNullOrBlank()
    val previewState by produceState<PreviewLoadState>(
        initialValue = PreviewLoadState.Loading,
        key1 = image?.pickedUriString,
    ) {
        val uri = image?.pickedUriString
        if (uri.isNullOrBlank()) {
            value = PreviewLoadState.Failed
        } else {
            val decoded = viewModel.loadPreviewBitmap(uri)
            value = if (decoded != null && !decoded.isRecycled) {
                PreviewLoadState.Loaded(decoded)
            } else {
                PreviewLoadState.Failed
            }
        }
    }
    val realPreviewBitmap: Bitmap? = (previewState as? PreviewLoadState.Loaded)?.bitmap

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = image?.fileName ?: "Compression Editor",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.appliedPresetName != null) {
                            Text(
                                text = "Using ${state.appliedPresetName} preset",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            if (image != null) {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        // Explicit ProcessingState feedback
                        when (val proc = state.processingState) {
                            is ProcessingState.Loading -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = proc.message,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            is ProcessingState.Processing -> {
                                Column(modifier = Modifier.padding(bottom = 10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Compressing with ImageCompressor…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "${(proc.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { proc.progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        strokeCap = StrokeCap.Round,
                                    )
                                }
                            }
                            is ProcessingState.Error -> {
                                InfoBanner(
                                    icon = Icons.Outlined.ErrorOutline,
                                    text = proc.message,
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(bottom = 10.dp),
                                )
                            }
                            is ProcessingState.Cancelled -> {
                                InfoBanner(
                                    icon = Icons.Outlined.Cancel,
                                    text = "Compression cancelled. Temporary files were cleaned up.",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 10.dp),
                                )
                            }
                            else -> Unit
                        }

                        if (state.isBusy) {
                            OutlinedButton(
                                onClick = viewModel::cancelCompression,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Cancel Compression")
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (state.processingState is ProcessingState.Error || state.processingState is ProcessingState.Cancelled) {
                                    TextButton(onClick = viewModel::dismissStatus) {
                                        Text("Dismiss")
                                    }
                                }
                                Button(
                                    onClick = {
                                        val needed = StoragePermissionHelper.requiredWritePermission()
                                        if (needed != null && !StoragePermissionHelper.hasWriteAccess(context)) {
                                            writePermissionLauncher.launch(needed)
                                        } else {
                                            viewModel.startCompression()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                ) {
                                    Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (state.processingState is ProcessingState.Error) {
                                            "Retry Compression"
                                        } else {
                                            "Compress (~${Formatters.formatBytes(state.estimatedBytes)})"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (image == null) {
            EmptyStateView(
                icon = Icons.Outlined.BrokenImage,
                title = "Image not found",
                description = "Go back and select another image to compress.",
                actionLabel = "Go Back",
                onActionClick = onNavigateBack,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live Preview Card (shows real picked Bitmap when available)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(MaterialTheme.shapes.extraLarge),
                ) {
                    if (showSplitPreview) {
                        SplitComparisonView(
                            artStyle = image.artStyle,
                            afterQuality = if (state.config.format.isLossy) state.config.quality else 100,
                            originalSizeLabel = Formatters.formatBytes(image.sizeBytes),
                            compressedSizeLabel = Formatters.formatBytes(state.estimatedBytes),
                            mode = ComparisonMode.SPLIT,
                            originalBitmap = realPreviewBitmap,
                            compressedBitmap = realPreviewBitmap,
                            hasRealOriginal = hasRealUri,
                            hasRealCompressed = hasRealUri,
                            originalLoading = previewState is PreviewLoadState.Loading,
                            compressedLoading = previewState is PreviewLoadState.Loading,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        if (hasRealUri) {
                            RealPreviewContent(
                                loadState = previewState,
                                contentDescription = image.fileName,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            SamplePhotoArt(
                                style = image.artStyle,
                                simulatedQuality = if (state.config.format.isLossy) state.config.quality else 100,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "${Formatters.formatDimensions(image.width, image.height)} → ${Formatters.formatDimensions(state.estimatedWidth, state.estimatedHeight)}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = Color.White,
                            )
                        }
                    }

                    Surface(
                        onClick = { showSplitPreview = !showSplitPreview },
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.60f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = if (showSplitPreview) "Single View" else "Compare Split",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Output destination note
            item {
                InfoBanner(
                    icon = Icons.Outlined.FolderOpen,
                    text = if (state.keepOriginals) {
                        "Saves copies to ${MediaStoreOutputWriter.DISPLAY_FOLDER_PATH}/"
                    } else {
                        "Saves to ${MediaStoreOutputWriter.DISPLAY_FOLDER_PATH}/, then prompts to trash original"
                    },
                )
            }

            // Live estimated output size bar
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Estimated Output",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                AnimatedContent(
                                    targetState = Formatters.formatBytes(state.estimatedBytes),
                                    label = "estBytes",
                                ) { text ->
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.headlineSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                SavingsBadge(percentSaved = state.estimatedSavedPercent)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "from ${Formatters.formatBytes(image.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val ratio = (state.estimatedBytes.toFloat() / image.sizeBytes.coerceAtLeast(1L).toFloat())
                            .coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (state.estimatedSavedPercent >= 0f) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            strokeCap = StrokeCap.Round,
                        )
                    }
                }
            }

            // Format selector
            item {
                FormatSelectorCard(
                    selectedFormat = state.config.format,
                    onFormatSelected = viewModel::setFormat,
                )
            }

            // Quality slider
            item {
                QualitySliderCard(
                    quality = state.config.quality,
                    format = state.config.format,
                    onQualityChange = viewModel::setQuality,
                )
            }

            // Dimensions editor
            item {
                DimensionsEditorCard(
                    widthText = state.widthText,
                    heightText = state.heightText,
                    sourceWidth = image.width,
                    sourceHeight = image.height,
                    lockAspectRatio = state.config.lockAspectRatio,
                    onWidthChange = viewModel::onWidthTextChanged,
                    onHeightChange = viewModel::onHeightTextChanged,
                    onToggleLock = viewModel::toggleAspectLock,
                    onPresetEdge = viewModel::applyEdgePreset,
                )
            }

            // EXIF preservation & quick jump to Metadata Editor
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "EXIF Metadata",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FormatTag(label = "${image.metadata.editableTagCount} tags")
                        }
                        Spacer(Modifier.height(10.dp))
                        ExifPolicySegmentedRow(
                            selectedPolicy = state.config.exifPolicy,
                            onPolicySelected = viewModel::setExifPolicy,
                        )
                        if (image.metadata.hasGps) {
                            Spacer(Modifier.height(8.dp))
                            val willStripGps = state.config.exifPolicy != AppExifPolicy.PRESERVE_ALL || !image.metadata.includeGps
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (willStripGps) Icons.Outlined.LocationOff else Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (willStripGps) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (willStripGps) "GPS coordinates will be stripped" else "GPS coordinates will be kept",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onEditMetadata(image.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Edit Metadata Fields")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
