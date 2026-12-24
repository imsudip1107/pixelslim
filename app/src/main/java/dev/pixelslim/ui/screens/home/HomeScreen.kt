package dev.pixelslim.ui.screens.home

import android.graphics.Bitmap
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.data.model.CompressionPreset
import dev.pixelslim.data.model.CompressionRecord
import dev.pixelslim.data.model.ThemeMode
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.FormatTag
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.MediaPreviewImage
import dev.pixelslim.ui.components.SavingsBadge
import dev.pixelslim.ui.components.SectionHeader
import dev.pixelslim.ui.theme.tabular

@Composable
fun HomeScreen(
    onCompressSingleClick: () -> Unit,
    onBatchOptimizeClick: () -> Unit,
    onPresetClick: (String) -> Unit,
    onRecordClick: (String) -> Unit,
    onViewAllHistoryClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenSettingsClick: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Minimal header: app name + single theme toggle (Settings lives in the bottom bar)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "PixelSlim",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = viewModel::cycleThemeMode,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = when (state.themeMode) {
                            ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Outlined.LightMode
                            ThemeMode.DARK -> Icons.Outlined.DarkMode
                        },
                        contentDescription = "Switch theme (${state.themeMode.label})",
                    )
                }
            }
        }

        // Calm tonal storage summary + direct primary action (no gradient hero / no tracked caps)
        item {
            SavingsSummaryCard(
                totalBytesSaved = state.totalBytesSaved,
                totalCompressedCount = state.totalCompressedCount,
                averageReductionPercent = state.averageReductionPercent,
                onCompressSingleClick = onCompressSingleClick,
                onBatchOptimizeClick = onBatchOptimizeClick,
            )
        }

        // Presets row
        item {
            Column {
                SectionHeader(title = "Presets")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.presets, key = { it.id }) { preset ->
                        PresetCard(
                            preset = preset,
                            onClick = { onPresetClick(preset.id) },
                        )
                    }
                }
            }
        }

        // Saved recently
        item {
            SectionHeader(
                title = "Saved recently",
                actionLabel = if (state.recentRecords.isNotEmpty()) "See all" else null,
                onActionClick = onViewAllHistoryClick,
            )
        }

        if (state.recentRecords.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = "No compressed photos yet",
                    description = "Use Compress a photo above to save a smaller copy to Pictures/PixelSlim.",
                )
            }
        } else {
            items(state.recentRecords, key = { it.id }) { record ->
                RecentRecordRow(
                    record = record,
                    loadThumbnail = viewModel::loadThumbnail,
                    onClick = { onRecordClick(record.id) },
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun SavingsSummaryCard(
    totalBytesSaved: Long,
    totalCompressedCount: Int,
    averageReductionPercent: Float,
    onCompressSingleClick: () -> Unit,
    onBatchOptimizeClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            if (totalCompressedCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Space saved",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "$totalCompressedCount ${if (totalCompressedCount == 1) "photo" else "photos"}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = Formatters.formatBytes(totalBytesSaved),
                    style = MaterialTheme.typography.displaySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (averageReductionPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Average reduction ${Formatters.formatPercent(averageReductionPercent)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
            } else {
                Text(
                    text = "Shrink photos on your phone",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Files stay private on your device and save copies to Pictures/PixelSlim.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
            }

            Button(
                onClick = onCompressSingleClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compress a photo")
            }
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onBatchOptimizeClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Outlined.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Batch optimize")
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: CompressionPreset,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .widthIn(min = 168.dp, max = 232.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FormatTag(label = preset.config.format.shortLabel)
                Text(
                    text = preset.badge,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = preset.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = preset.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecentRecordRow(
    record: CompressionRecord,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onClick: () -> Unit,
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
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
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
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${Formatters.formatBytes(record.originalSizeBytes)} → ${Formatters.formatBytes(record.outputSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatTag(label = record.outputFormat.shortLabel)
                    Text(
                        text = Formatters.formatDimensions(record.outputWidth, record.outputHeight),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            SavingsBadge(percentSaved = record.spaceSavedPercent)
        }
    }
}
