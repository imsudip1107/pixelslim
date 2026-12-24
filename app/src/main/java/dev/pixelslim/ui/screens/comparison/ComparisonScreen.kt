package dev.pixelslim.ui.screens.comparison

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.data.model.ReplaceEligibility
import dev.pixelslim.data.storage.LegacyDeleteResult
import dev.pixelslim.ui.components.ComparisonMode
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.FormatTag
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.InfoBanner
import dev.pixelslim.ui.components.MetricCard
import dev.pixelslim.ui.components.PreviewLoadState
import dev.pixelslim.ui.components.SavingsBadge
import dev.pixelslim.ui.components.SplitComparisonView
import dev.pixelslim.ui.theme.tabular
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComparisonScreen(
    onNavigateBack: () -> Unit,
    onEditMetadata: (String) -> Unit,
    onRecompress: (String) -> Unit,
    onDoneHome: () -> Unit,
    viewModel: ComparisonViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val record = state.record
    var pendingLegacyDeleteUri by remember { mutableStateOf<Uri?>(null) }

    val replaceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onOriginalReplaced()
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        "Original moved to Trash."
                    } else {
                        "Original deleted."
                    }
                )
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        "Original kept. You can move it to Trash anytime here."
                    } else {
                        "Original kept."
                    }
                )
            }
        }
    }

    val requestReplace: (ReplaceEligibility.Eligible) -> Unit = { eligible ->
        if (eligible.usesSystemTrash) {
            val intentSender = viewModel.buildTrashIntentSender(eligible.targetUri)
            if (intentSender != null) {
                replaceLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar("Could not open Trash prompt for this photo.")
                }
            }
        } else {
            pendingLegacyDeleteUri = eligible.targetUri
        }
    }

    // One-shot automatic prompt when Settings -> Keep original files is OFF.
    LaunchedEffect(state.autoPromptPending, state.replaceEligibility) {
        val eligible = state.replaceEligibility as? ReplaceEligibility.Eligible ?: return@LaunchedEffect
        if (state.autoPromptPending) {
            viewModel.consumeAutoPrompt()
            if (eligible.isOutputSmaller) {
                requestReplace(eligible)
            }
        }
    }

    pendingLegacyDeleteUri?.let { targetUri ->
        AlertDialog(
            onDismissRequest = { pendingLegacyDeleteUri = null },
            title = { Text("Delete original photo?") },
            text = {
                Text(
                    "Android 10 and below do not have a system Trash bin. " +
                        "The original file will be permanently deleted while your compressed copy stays in Pictures/PixelSlim/."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingLegacyDeleteUri = null
                        scope.launch {
                            when (val outcome = viewModel.deleteLegacyOriginal(targetUri)) {
                                LegacyDeleteResult.Deleted -> {
                                    viewModel.onOriginalReplaced()
                                    snackbarHostState.showSnackbar("Original deleted.")
                                }
                                is LegacyDeleteResult.NeedsConsent -> {
                                    replaceLauncher.launch(
                                        IntentSenderRequest.Builder(outcome.intentSender).build()
                                    )
                                }
                                is LegacyDeleteResult.Failed -> {
                                    snackbarHostState.showSnackbar(outcome.message)
                                }
                            }
                        }
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLegacyDeleteUri = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    val originalSourceUri = if (record?.originalReplaced == true) null else record?.originalUriString
    val originalState by produceState<PreviewLoadState>(
        initialValue = PreviewLoadState.Loading,
        key1 = originalSourceUri,
    ) {
        if (originalSourceUri.isNullOrBlank()) {
            value = PreviewLoadState.Failed
        } else {
            val decoded = viewModel.loadPreviewBitmap(originalSourceUri)
            value = if (decoded != null && !decoded.isRecycled) PreviewLoadState.Loaded(decoded) else PreviewLoadState.Failed
        }
    }
    val compressedState by produceState<PreviewLoadState>(
        initialValue = PreviewLoadState.Loading,
        key1 = record?.outputUriString,
    ) {
        val uri = record?.outputUriString
        if (uri.isNullOrBlank()) {
            value = PreviewLoadState.Failed
        } else {
            val decoded = viewModel.loadPreviewBitmap(uri)
            value = if (decoded != null && !decoded.isRecycled) PreviewLoadState.Loaded(decoded) else PreviewLoadState.Failed
        }
    }
    val originalBitmap: Bitmap? = (originalState as? PreviewLoadState.Loaded)?.bitmap
    val compressedBitmap: Bitmap? = (compressedState as? PreviewLoadState.Loaded)?.bitmap
    val hasRealOriginal = !originalSourceUri.isNullOrBlank() || !record?.outputUriString.isNullOrBlank()
    val hasRealCompressed = !record?.outputUriString.isNullOrBlank()
    val isOriginalLoading = if (!originalSourceUri.isNullOrBlank()) {
        originalState is PreviewLoadState.Loading
    } else {
        hasRealCompressed && compressedState is PreviewLoadState.Loading
    }
    val isCompressedLoading = hasRealCompressed && compressedState is PreviewLoadState.Loading

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = "Before & After", maxLines = 1)
                        if (record != null) {
                            Text(
                                text = record.outputFileName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                    val outUri = record?.outputUriString
                    if (record != null && !outUri.isNullOrBlank()) {
                        IconButton(
                            onClick = {
                                runCatching {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = record.outputFormat.mimeType
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(outUri))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share compressed image")
                                    )
                                }.onFailure {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Unable to open share sheet for this file.")
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share compressed photo")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (record != null) {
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
                        OutlinedButton(
                            onClick = { onRecompress(record.imageId) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-adjust")
                        }
                        Button(
                            onClick = onDoneHome,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Done")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (record == null) {
            EmptyStateView(
                icon = Icons.Outlined.BrokenImage,
                title = "Result unavailable",
                description = "This compression record may have been removed from history.",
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
            // Mode selector
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = ComparisonMode.entries
                    modes.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = mode == state.viewMode,
                            onClick = { viewModel.setViewMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                            label = {
                                Text(mode.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            },
                        )
                    }
                }
            }

            // Interactive comparison canvas (displays real before/after bitmaps when available)
            item {
                SplitComparisonView(
                    artStyle = record.artStyle,
                    afterQuality = if (record.outputFormat.isLossy) record.qualityUsed else 100,
                    originalSizeLabel = Formatters.formatBytes(record.originalSizeBytes),
                    compressedSizeLabel = Formatters.formatBytes(record.outputSizeBytes),
                    mode = state.viewMode,
                    originalBitmap = originalBitmap ?: compressedBitmap,
                    compressedBitmap = compressedBitmap,
                    hasRealOriginal = hasRealOriginal,
                    hasRealCompressed = hasRealCompressed,
                    originalLoading = isOriginalLoading,
                    compressedLoading = isCompressedLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                )
            }

            // Saved destination banner (user-accessible path)
            if (!record.outputDisplayPath.isNullOrBlank()) {
                item {
                    InfoBanner(
                        icon = Icons.Outlined.FolderOpen,
                        text = "Saved to ${record.outputDisplayPath}",
                    )
                }
            }

            // Hero savings banner
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Saved Storage",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                            )
                            Text(
                                text = Formatters.formatBytes(record.spaceSavedBytes),
                                style = MaterialTheme.typography.headlineMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "${Formatters.formatBytes(record.originalSizeBytes)} → ${Formatters.formatBytes(record.outputSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        SavingsBadge(percentSaved = record.spaceSavedPercent)
                    }
                }
            }

            // Original photo replacement section (Compare first, then move original to Trash)
            when (val eligibility = state.replaceEligibility) {
                is ReplaceEligibility.Eligible -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Original Photo", style = MaterialTheme.typography.titleSmall)
                                    FormatTag(label = Formatters.formatBytes(record.originalSizeBytes))
                                }
                                if (eligibleWarningText(eligibility) != null) {
                                    InfoBanner(
                                        icon = Icons.Outlined.WarningAmber,
                                        text = eligibleWarningText(eligibility)!!,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                    TextButton(
                                        onClick = { requestReplace(eligibility) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            if (eligibility.usesSystemTrash) {
                                                "Move original to Trash anyway"
                                            } else {
                                                "Delete original anyway"
                                            }
                                        )
                                    }
                                } else {
                                    Text(
                                        text = if (eligibility.usesSystemTrash) {
                                            "Original is still kept. Move it to Gallery Trash (recoverable for 30 days) to free ${Formatters.formatBytes(record.originalSizeBytes)} once emptied."
                                        } else {
                                            "Original is still kept. Deleting permanently removes it on Android 10 and below."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FilledTonalButton(
                                        onClick = { requestReplace(eligibility) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (eligibility.usesSystemTrash) {
                                                Icons.Outlined.RestoreFromTrash
                                            } else {
                                                Icons.Outlined.DeleteOutline
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (eligibility.usesSystemTrash) {
                                                "Move original to Trash"
                                            } else {
                                                "Delete original"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                is ReplaceEligibility.Unavailable -> {
                    if (record.originalReplaced) {
                        item {
                            InfoBanner(
                                icon = Icons.Outlined.CheckCircle,
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    "Original moved to Trash · ${Formatters.formatBytes(record.originalSizeBytes)} freed once emptied"
                                } else {
                                    "Original deleted · ${Formatters.formatBytes(record.originalSizeBytes)} freed"
                                },
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    } else if (!eligibility.isSample) {
                        item {
                            InfoBanner(
                                icon = Icons.Outlined.Info,
                                text = eligibility.reason,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                ReplaceEligibility.Checking -> Unit
            }

            // Statistics grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Output Format",
                            value = record.outputFormat.shortLabel,
                            supportingText = "Q${record.qualityUsed}% from ${record.originalFormat}",
                            icon = Icons.Outlined.Image,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Dimensions",
                            value = Formatters.formatDimensions(record.outputWidth, record.outputHeight),
                            supportingText = "from ${Formatters.formatDimensions(record.originalWidth, record.originalHeight)}",
                            icon = Icons.Outlined.AspectRatio,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Compression Ratio",
                            value = Formatters.formatRatio(record.compressionRatio),
                            supportingText = "${Formatters.formatPercent(record.spaceSavedPercent)} reduction",
                            icon = Icons.Outlined.Compress,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Processing Time",
                            value = Formatters.formatDuration(record.processingTimeMillis),
                            supportingText = if (record.outputUriString != null) "ImageCompressor" else "Sample record",
                            icon = Icons.Outlined.Schedule,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Non-fatal engine warnings (e.g., PNG ignoring quality)
            if (record.warnings.isNotEmpty()) {
                item {
                    InfoBanner(
                        icon = Icons.Outlined.Info,
                        text = record.warnings.joinToString("\n"),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            // EXIF privacy summary & edit shortcut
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
                            Text(text = "Metadata Summary", style = MaterialTheme.typography.titleSmall)
                            FormatTag(label = record.exifPolicy.title)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (record.gpsRemoved) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = buildString {
                                    append("${record.exifTagsPreserved} EXIF tags retained")
                                    if (record.gpsRemoved) append(" · GPS stripped")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = { onEditMetadata(record.imageId) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("View / Edit Source Metadata")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

private fun eligibleWarningText(eligibility: ReplaceEligibility.Eligible): String? =
    if (!eligibility.isOutputSmaller) {
        "Compressed copy isn't smaller than the original — keeping the original is recommended."
    } else {
        null
    }
