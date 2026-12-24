package dev.pixelslim.ui.screens.history

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.FormatTag
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.MetricCard
import dev.pixelslim.ui.components.MediaPreviewImage
import dev.pixelslim.ui.components.SavingsBadge
import dev.pixelslim.ui.theme.tabular
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    onRecordClick: (String) -> Unit,
    onStartCompressingClick: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear history?") },
            text = { Text("This removes the saved log entries. Compressed photos in Pictures/PixelSlim/ stay untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearDialog = false
                    },
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header (no redundant subtitle)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    if (state.hasAnyRecords) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear all history")
                        }
                    }
                }
            }

            if (state.hasAnyRecords) {
                // Summary pills (only when real history exists)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Saved",
                            value = Formatters.formatBytes(state.totalBytesSaved),
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Files",
                            value = state.totalCount.toString(),
                            modifier = Modifier.weight(0.75f),
                        )
                        MetricCard(
                            label = "Average",
                            value = Formatters.formatPercent(state.averageReductionPercent),
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                }

                // Search field
                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = { Text("Search filename") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = if (state.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Format filter chips
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(HistoryFormatFilter.entries) { filter ->
                            FilterChip(
                                selected = filter == state.formatFilter,
                                onClick = { viewModel.setFormatFilter(filter) },
                                label = { Text(filter.label) },
                            )
                        }
                    }
                }
            }

            if (state.groupedRecords.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.History,
                        title = if (state.hasAnyRecords) "No matching files" else "No compressions yet",
                        description = if (state.hasAnyRecords) {
                            "Adjust your search or format filter."
                        } else {
                            "Compressed photos and storage saved will appear here."
                        },
                        actionLabel = if (state.hasAnyRecords) "Clear Filters" else "Select a Photo",
                        onActionClick = {
                            if (state.hasAnyRecords) {
                                viewModel.setSearchQuery("")
                                viewModel.setFormatFilter(HistoryFormatFilter.ALL)
                            } else {
                                onStartCompressingClick()
                            }
                        },
                    )
                }
            } else {
                state.groupedRecords.forEach { (groupLabel, records) ->
                    item(key = "header_$groupLabel") {
                        Text(
                            text = groupLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(records, key = { it.id }) { record ->
                        HistoryRecordRow(
                            record = record,
                            loadThumbnail = viewModel::loadThumbnail,
                            onClick = { onRecordClick(record.id) },
                            onDelete = {
                                val removed = viewModel.deleteRecord(record.id) ?: return@HistoryRecordRow
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val result = snackbarHostState.showSnackbar(
                                        message = "Removed ${removed.fileName}",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.restoreRecord(removed)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun HistoryRecordRow(
    record: CompressionRecord,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(MaterialTheme.shapes.small),
            ) {
                MediaPreviewImage(
                    uriString = record.outputUriString ?: record.originalUriString,
                    artStyle = record.artStyle,
                    contentDescription = record.fileName,
                    loadBitmap = loadThumbnail,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${Formatters.formatBytes(record.originalSizeBytes)} → ${Formatters.formatBytes(record.outputSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FormatTag(label = record.outputFormat.shortLabel)
                    if (record.originalReplaced) {
                        FormatTag(
                            label = "Replaced",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Text(
                        text = Formatters.formatShortTime(record.completedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SavingsBadge(percentSaved = record.spaceSavedPercent)
            // Full 48dp touch target meeting Android accessibility floor; paired with Undo snackbar.
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove ${record.fileName} from history",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
