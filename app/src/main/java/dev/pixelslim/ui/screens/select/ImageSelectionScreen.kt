package dev.pixelslim.ui.screens.select

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.data.model.MediaImage
import dev.pixelslim.data.storage.StoragePermissionHelper
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.MediaPreviewImage
import dev.pixelslim.ui.theme.tabular
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageSelectionScreen(
    onNavigateBack: () -> Unit,
    onOpenEditor: (imageId: String, presetId: String?) -> Unit,
    onOpenBatch: () -> Unit,
    viewModel: ImageSelectionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.errorMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val proceedWithSelection: () -> Unit = {
        if (state.isBatchMode) {
            viewModel.commitBatchSelection()
            onOpenBatch()
        } else {
            val chosen = state.selectedIds.firstOrNull()
            if (chosen != null) {
                onOpenEditor(chosen, state.activePresetId)
            }
        }
    }

    // Legacy storage write permission requested ONLY on Android 7–9 (API 24–28).
    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            proceedWithSelection()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Storage permission is required on Android 9 and below to save to Pictures/PixelSlim."
                )
            }
        }
    }

    val singlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.addPickedUris(listOf(uri))
        }
    }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addPickedUris(uris)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (state.isBatchMode) "Select Photos" else "Select a Photo")
                        if (state.activePresetTitle != null) {
                            Text(
                                text = "Preset: ${state.activePresetTitle}",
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
                actions = {
                    IconButton(
                        onClick = {
                            val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            if (state.isBatchMode) multiPicker.launch(req) else singlePicker.launch(req)
                        },
                    ) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "Pick device photos")
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${state.selectedIds.size} selected",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (state.selectedTotalBytes > 0L) {
                                Formatters.formatBytes(state.selectedTotalBytes) + " total"
                            } else {
                                "Select photos to compress"
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            val requiredPermission = StoragePermissionHelper.requiredWritePermission()
                            if (requiredPermission != null && !StoragePermissionHelper.hasWriteAccess(context)) {
                                writePermissionLauncher.launch(requiredPermission)
                            } else {
                                proceedWithSelection()
                            }
                        },
                        enabled = state.selectedIds.isNotEmpty() && !state.isImportingUris,
                    ) {
                        Text(if (state.isBatchMode) "Configure Batch" else "Edit Photo")
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AnimatedVisibility(visible = state.isImportingUris) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Mode switch (Single / Batch)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    SegmentedButton(
                        selected = !state.isBatchMode,
                        onClick = { viewModel.setBatchMode(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        label = { Text("Single") },
                    )
                    SegmentedButton(
                        selected = state.isBatchMode,
                        onClick = { viewModel.setBatchMode(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        label = { Text("Multiple") },
                    )
                }
                if (state.isBatchMode) {
                    TextButton(
                        onClick = {
                            if (state.selectedIds.size == state.visibleImages.size && state.visibleImages.isNotEmpty()) {
                                viewModel.clearSelection()
                            } else {
                                viewModel.selectAllVisible()
                            }
                        },
                    ) {
                        Text(
                            if (state.selectedIds.size == state.visibleImages.size && state.visibleImages.isNotEmpty()) {
                                "Clear"
                            } else {
                                "Select all"
                            }
                        )
                    }
                }
            }

            // Filter chips (shown when photos exist)
            if (state.visibleImages.isNotEmpty() || state.activeFilter != GalleryFilter.ALL) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(GalleryFilter.entries) { filter ->
                        FilterChip(
                            selected = filter == state.activeFilter,
                            onClick = { viewModel.setFilter(filter) },
                            label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            if (state.visibleImages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EmptyStateView(
                        icon = Icons.Outlined.PhotoLibrary,
                        title = if (state.activeFilter != GalleryFilter.ALL) {
                            "No matching photos"
                        } else {
                            "Pick photos from your device"
                        },
                        description = if (state.activeFilter != GalleryFilter.ALL) {
                            "Clear the active filter to see all imported photos."
                        } else {
                            "Open the system photo picker to select images. No storage permission is needed on Android 11+."
                        },
                        actionLabel = if (state.activeFilter != GalleryFilter.ALL) {
                            "Show all"
                        } else {
                            "Pick from device"
                        },
                        onActionClick = {
                            if (state.activeFilter != GalleryFilter.ALL) {
                                viewModel.setFilter(GalleryFilter.ALL)
                            } else {
                                val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                if (state.isBatchMode) multiPicker.launch(req) else singlePicker.launch(req)
                            }
                        },
                    )
                    if (state.activeFilter == GalleryFilter.ALL) {
                        TextButton(
                            onClick = viewModel::loadSamplePhotos,
                            enabled = !state.isImportingUris,
                        ) {
                            Text("Try sample photos")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            if (state.isBatchMode) multiPicker.launch(req) else singlePicker.launch(req)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick from device")
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.visibleImages, key = { it.id }) { image ->
                        val selectionIndex = state.selectedIds.indexOf(image.id)
                        GalleryGridTile(
                            image = image,
                            isBatchMode = state.isBatchMode,
                            selectionOrder = if (selectionIndex >= 0) selectionIndex + 1 else null,
                            loadThumbnail = viewModel::loadThumbnail,
                            onClick = { viewModel.toggleImageSelection(image.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryGridTile(
    image: MediaImage,
    isBatchMode: Boolean,
    selectionOrder: Int?,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onClick: () -> Unit,
) {
    val selected = selectionOrder != null
    val scale by animateFloatAsState(
        targetValue = if (selected) 0.94f else 1f,
        label = "tileScale",
    )

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .scale(scale)
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (selected) {
                    Modifier.border(
                        BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                        MaterialTheme.shapes.medium,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
    ) {
        MediaPreviewImage(
            uriString = image.pickedUriString,
            artStyle = image.artStyle,
            contentDescription = image.fileName,
            loadBitmap = loadThumbnail,
            modifier = Modifier.fillMaxSize(),
        )

        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
            )
        }

        // Format badge top-left
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(
                text = image.formatLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }

        // Selection indicator top-right
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.35f)
                )
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                if (isBatchMode) {
                    Text(
                        text = selectionOrder.toString(),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Size & GPS bottom strip
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.52f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = Formatters.formatBytes(image.sizeBytes),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = Color.White,
            )
            if (image.metadata.hasGps) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = "Contains GPS",
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
