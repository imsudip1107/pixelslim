package dev.pixelslim.ui.screens.batch

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.BatchItemStatus
import dev.pixelslim.data.model.BatchQueueItem
import dev.pixelslim.data.model.ProcessingState
import dev.pixelslim.data.storage.MediaStoreOutputWriter
import dev.pixelslim.data.storage.StoragePermissionHelper
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.ExifPolicySegmentedRow
import dev.pixelslim.ui.components.FormatSelectorCard
import dev.pixelslim.ui.components.FormatTag
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.InfoBanner
import dev.pixelslim.ui.components.MaxEdgePresetRow
import dev.pixelslim.ui.components.MediaPreviewImage
import dev.pixelslim.ui.components.SavingsBadge
import dev.pixelslim.ui.theme.tabular
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchCompressionScreen(
    onNavigateBack: () -> Unit,
    onAddMoreClick: () -> Unit,
    onInspectResult: (String) -> Unit,
    onViewHistory: () -> Unit,
    viewModel: BatchCompressionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(true) }
    var pendingTrashIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var showLegacyDeleteDialog by remember { mutableStateOf(false) }

    val batchTrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingTrashIds.isNotEmpty()) {
            val count = pendingTrashIds.size
            viewModel.onOriginalsReplaced(pendingTrashIds)
            scope.launch {
                snackbarHostState.showSnackbar("Moved $count original(s) to Trash.")
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Originals kept. You can move them to Trash anytime here.")
            }
        }
        pendingTrashIds = emptyList()
    }

    val requestBatchReplace: () -> Unit = {
        val summary = state.replaceSummary
        if (summary.eligibleCount > 0) {
            if (summary.usesSystemTrash) {
                val intentSender = viewModel.buildBatchTrashIntentSender(summary.eligibleTargets)
                if (intentSender != null) {
                    pendingTrashIds = summary.eligibleTargets.map { it.first }
                    batchTrashLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("Could not open Trash prompt for selected originals.")
                    }
                }
            } else {
                showLegacyDeleteDialog = true
            }
        }
    }

    LaunchedEffect(state.autoPromptReplacePending, state.replaceSummary.eligibleCount) {
        if (state.autoPromptReplacePending && state.replaceSummary.eligibleCount > 0) {
            viewModel.consumeAutoPromptReplace()
            requestBatchReplace()
        }
    }

    if (showLegacyDeleteDialog) {
        val targets = state.replaceSummary.eligibleTargets
        AlertDialog(
            onDismissRequest = { showLegacyDeleteDialog = false },
            title = { Text("Delete ${targets.size} original(s)?") },
            text = {
                Text(
                    "Android 10 and below do not have a system Trash bin. " +
                        "Original files will be permanently deleted while compressed copies stay in Pictures/PixelSlim/."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLegacyDeleteDialog = false
                        scope.launch {
                            val (deletedIds, err) = viewModel.deleteLegacyBatchOriginals(targets)
                            if (deletedIds.isNotEmpty()) {
                                viewModel.onOriginalsReplaced(deletedIds)
                                snackbarHostState.showSnackbar("Deleted ${deletedIds.size} original(s).")
                            }
                            if (err != null) {
                                snackbarHostState.showSnackbar(err)
                            }
                        }
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLegacyDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startBatch()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Batch Queue (${state.items.size})") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!state.isRunning) {
                        IconButton(onClick = onAddMoreClick) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add more images")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (state.items.isNotEmpty()) {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when {
                            state.isRunning -> {
                                OutlinedButton(
                                    onClick = viewModel::pauseOrCancelBatch,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Cancel / Pause Batch")
                                }
                            }
                            state.allFinished -> {
                                OutlinedButton(
                                    onClick = viewModel::resetStatuses,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Re-run")
                                }
                                Button(
                                    onClick = onViewHistory,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Text("View History")
                                }
                            }
                            else -> {
                                Button(
                                    onClick = {
                                        val needed = StoragePermissionHelper.requiredWritePermission()
                                        if (needed != null && !StoragePermissionHelper.hasWriteAccess(context)) {
                                            writePermissionLauncher.launch(needed)
                                        } else {
                                            viewModel.startBatch()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (state.isPaused) "Resume Batch" else "Start Batch Compression")
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (state.items.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.Collections,
                title = "Batch queue is empty",
                description = "Pick multiple photos to apply uniform format, quality, and EXIF settings.",
                actionLabel = "Select Photos",
                onActionClick = onAddMoreClick,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Overall progress & ProcessingState summary card
            item {
                val estSaved = state.totalOriginalBytes - state.totalEstimatedOrActualBytes
                val estPct = if (state.totalOriginalBytes > 0L) {
                    (estSaved.toFloat() / state.totalOriginalBytes.toFloat()) * 100f
                } else {
                    0f
                }
                val (headline, subtitle) = when (val proc = state.processingState) {
                    is ProcessingState.Idle ->
                        "Queue Summary" to "${state.items.size} ready · ${Formatters.formatBytes(state.totalOriginalBytes)} → ~${Formatters.formatBytes(state.totalEstimatedOrActualBytes)}"
                    is ProcessingState.Loading ->
                        "Preparing Queue…" to proc.message
                    is ProcessingState.Processing ->
                        "Compressing ${proc.currentIndex} of ${proc.totalCount}" to (proc.currentFileName ?: "Processing…")
                    is ProcessingState.Success ->
                        "Saved ${Formatters.formatBytes(proc.totalSavedBytes)} in ${Formatters.formatDuration(proc.totalDurationMillis)}" to
                            "${proc.records.size} saved to ${MediaStoreOutputWriter.DISPLAY_FOLDER_PATH}/"
                    is ProcessingState.Cancelled ->
                        "Batch Paused / Cancelled" to "${proc.completedCount} of ${proc.totalCount} completed before cancel"
                    is ProcessingState.Error ->
                        "Batch Finished with Errors" to proc.message
                }

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = when (state.processingState) {
                        is ProcessingState.Error -> MaterialTheme.colorScheme.errorContainer
                        is ProcessingState.Success -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    },
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SavingsBadge(
                                percentSaved = (state.processingState as? ProcessingState.Success)?.compressionPercent ?: estPct
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { state.overallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            strokeCap = StrokeCap.Round,
                        )
                    }
                }
            }

            if (state.processingState is ProcessingState.Cancelled) {
                item {
                    InfoBanner(
                        icon = Icons.Outlined.Cancel,
                        text = "Cancelled safely. Partial files were cleaned up; tap Resume to finish remaining photos.",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.processingState is ProcessingState.Success && state.replaceSummary.eligibleCount > 0) {
                item {
                    val summary = state.replaceSummary
                    val count = summary.eligibleCount
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        tonalElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (summary.usesSystemTrash) {
                                    "Move $count ${if (count == 1) "original" else "originals"} to Trash (recoverable for 30 days)."
                                } else {
                                    "Delete $count original ${if (count == 1) "photo" else "photos"} permanently."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (summary.skippedUnavailableCount > 0) {
                                Text(
                                    text = "${summary.skippedUnavailableCount} cloud-only or non-smaller original(s) kept.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalButton(
                                onClick = requestBatchReplace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (summary.usesSystemTrash) {
                                        Icons.Outlined.RestoreFromTrash
                                    } else {
                                        Icons.Outlined.DeleteOutline
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (summary.usesSystemTrash) {
                                        "Move $count ${if (count == 1) "original" else "originals"} to Trash"
                                    } else {
                                        "Delete $count ${if (count == 1) "original" else "originals"}"
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (state.processingState is ProcessingState.Success && state.replaceSummary.replacedCount > 0) {
                item {
                    val count = state.replaceSummary.replacedCount
                    InfoBanner(
                        icon = Icons.Outlined.CheckCircle,
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            "Moved $count original(s) to Trash."
                        } else {
                            "Deleted $count original(s)."
                        },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            if (state.processingState !is ProcessingState.Success) {
                item {
                    InfoBanner(
                        icon = Icons.Outlined.FolderOpen,
                        text = "Outputs publish to ${MediaStoreOutputWriter.DISPLAY_FOLDER_PATH}/ via scoped storage.",
                    )
                }
            }

            // Collapsible batch settings
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSettings = !showSettings },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = "Batch Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${state.format.shortLabel} · Q${state.quality} · ${state.maxLongEdge?.let { "${it}px" } ?: "Original"} · ${state.exifPolicy.title}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (showSettings) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = "Toggle batch settings",
                            )
                        }
                        AnimatedVisibility(visible = showSettings && !state.isRunning) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                FormatSelectorCard(
                                    selectedFormat = state.format,
                                    onFormatSelected = viewModel::setFormat,
                                )
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("Quality", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = if (state.format == AppImageFormat.PNG) "Lossless" else "${state.quality}%",
                                            style = MaterialTheme.typography.labelLarge.tabular(),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Slider(
                                        value = state.quality.toFloat(),
                                        onValueChange = { viewModel.setQuality(it.roundToInt()) },
                                        valueRange = 0f..100f,
                                        enabled = state.format != AppImageFormat.PNG,
                                    )
                                }
                                Column {
                                    Text("Max Dimension", style = MaterialTheme.typography.labelLarge)
                                    Spacer(Modifier.height(6.dp))
                                    MaxEdgePresetRow(
                                        selectedEdge = state.maxLongEdge,
                                        onEdgeSelected = viewModel::setMaxLongEdge,
                                    )
                                }
                                Column {
                                    Text("EXIF Policy", style = MaterialTheme.typography.labelLarge)
                                    Spacer(Modifier.height(6.dp))
                                    ExifPolicySegmentedRow(
                                        selectedPolicy = state.exifPolicy,
                                        onPolicySelected = viewModel::setExifPolicy,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Queue items
            items(state.items, key = { it.image.id }) { item ->
                BatchItemRow(
                    item = item,
                    canEdit = !state.isRunning,
                    loadThumbnail = viewModel::loadThumbnail,
                    onRemove = { viewModel.removeItem(item.image.id) },
                    onRetry = { viewModel.retryItem(item.image.id) },
                    onInspect = {
                        item.resultRecord?.id?.let(onInspectResult)
                    },
                )
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun BatchItemRow(
    item: BatchQueueItem,
    canEdit: Boolean,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
    onInspect: () -> Unit,
) {
    val origBytes = item.resultRecord?.originalSizeBytes ?: item.image.sizeBytes
    val outputBytes = item.resultRecord?.outputSizeBytes ?: item.estimatedOutputBytes
    val savedPct = if (origBytes > 0L) {
        ((origBytes - outputBytes).toFloat() / origBytes.toFloat()) * 100f
    } else {
        0f
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = item.resultRecord != null, onClick = onInspect),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MaterialTheme.shapes.small),
                ) {
                    MediaPreviewImage(
                        uriString = item.image.pickedUriString,
                        artStyle = item.image.artStyle,
                        contentDescription = item.image.fileName,
                        loadBitmap = loadThumbnail,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.image.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (item.resultRecord != null) {
                            "${Formatters.formatBytes(origBytes)} → ${Formatters.formatBytes(outputBytes)} · ${Formatters.formatDuration(item.resultRecord.processingTimeMillis)}"
                        } else {
                            "${Formatters.formatBytes(origBytes)} → ~${Formatters.formatBytes(outputBytes)}"
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val statusLabel = when (item.status) {
                            BatchItemStatus.QUEUED -> "Queued"
                            BatchItemStatus.PROCESSING -> "${(item.progress * 100).toInt()}%"
                            BatchItemStatus.COMPLETED -> "Saved"
                            BatchItemStatus.FAILED -> "Failed"
                            BatchItemStatus.SKIPPED -> "Skipped"
                        }
                        FormatTag(
                            label = statusLabel,
                            containerColor = when (item.status) {
                                BatchItemStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
                                BatchItemStatus.PROCESSING -> MaterialTheme.colorScheme.primaryContainer
                                BatchItemStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = when (item.status) {
                                BatchItemStatus.COMPLETED -> MaterialTheme.colorScheme.onSecondaryContainer
                                BatchItemStatus.PROCESSING -> MaterialTheme.colorScheme.onPrimaryContainer
                                BatchItemStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (item.status == BatchItemStatus.COMPLETED) {
                            SavingsBadge(percentSaved = savedPct)
                            if (item.resultRecord?.originalReplaced == true) {
                                FormatTag(
                                    label = "Replaced",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                    if (item.errorMessage != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = item.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                when {
                    item.status == BatchItemStatus.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Completed",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    item.status == BatchItemStatus.FAILED -> {
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                    canEdit -> {
                        IconButton(onClick = onRemove) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove from queue")
                        }
                    }
                }
            }
            if (item.status == BatchItemStatus.PROCESSING) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    strokeCap = StrokeCap.Round,
                )
            }
        }
    }
}
