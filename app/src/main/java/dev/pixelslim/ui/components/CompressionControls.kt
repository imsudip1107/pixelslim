package dev.pixelslim.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.ui.theme.tabular
import kotlin.math.roundToInt

@Composable
fun FormatSelectorCard(
    selectedFormat: AppImageFormat,
    onFormatSelected: (AppImageFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = AppImageFormat.entries.chunked(2)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Output Format",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            // Balanced 2x2 grid avoids orphan chips on narrow and wide phones alike.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { format ->
                            FilterChip(
                                selected = format == selectedFormat,
                                onClick = { onFormatSelected(format) },
                                modifier = Modifier.weight(1f),
                                label = {
                                    Text(
                                        text = format.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }
            if (selectedFormat == AppImageFormat.PNG) {
                Spacer(Modifier.height(10.dp))
                InfoBanner(
                    icon = Icons.Outlined.Info,
                    text = "PNG is lossless. Resize dimensions below to reduce output size.",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            } else if (selectedFormat == AppImageFormat.WEBP_LOSSLESS) {
                Spacer(Modifier.height(10.dp))
                InfoBanner(
                    icon = Icons.Outlined.Info,
                    text = "Lossless WebP requires Android 11 (API 30+). Older versions fall back to lossy.",
                )
            }
        }
    }
}

@Composable
fun QualitySliderCard(
    quality: Int,
    format: AppImageFormat,
    onQualityChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val enabled = format != AppImageFormat.PNG
    val presets = listOf(45 to "Compact", 80 to "Balanced", 90 to "High", 100 to "Max")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (format == AppImageFormat.WEBP_LOSSLESS) "Compression Effort" else "Quality",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (enabled) "$quality%" else "Lossless",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Slider(
                value = quality.toFloat(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(0, 100)
                    if (next != quality && next % 5 == 0) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onQualityChange(next)
                },
                valueRange = 0f..100f,
                enabled = enabled,
            )
            if (enabled) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets) { (value, label) ->
                        FilterChip(
                            selected = quality == value,
                            onClick = { onQualityChange(value) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DimensionsEditorCard(
    widthText: String,
    heightText: String,
    sourceWidth: Int,
    sourceHeight: Int,
    lockAspectRatio: Boolean,
    onWidthChange: (String) -> Unit,
    onHeightChange: (String) -> Unit,
    onToggleLock: () -> Unit,
    onPresetEdge: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val edgePresets = listOf<Pair<String, Int?>>(
        "Original" to null,
        "2048 px" to 2048,
        "1920 px" to 1920,
        "1280 px" to 1280,
        "800 px" to 800,
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Output Dimensions",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Source ${Formatters.formatDimensions(sourceWidth, sourceHeight)}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = widthText,
                    onValueChange = { input -> onWidthChange(input.filter(Char::isDigit).take(5)) },
                    label = { Text("Width") },
                    suffix = { Text("px", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(
                        imageVector = if (lockAspectRatio) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        contentDescription = if (lockAspectRatio) "Unlock aspect ratio" else "Lock aspect ratio",
                        tint = if (lockAspectRatio) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { input -> onHeightChange(input.filter(Char::isDigit).take(5)) },
                    label = { Text("Height") },
                    suffix = { Text("px", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val maxCurrent = maxOf(widthText.toIntOrNull() ?: sourceWidth, heightText.toIntOrNull() ?: sourceHeight)
                items(edgePresets) { (label, edge) ->
                    val isSelected = if (edge == null) {
                        widthText.toIntOrNull() == sourceWidth && heightText.toIntOrNull() == sourceHeight
                    } else {
                        maxCurrent == edge
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { onPresetEdge(edge) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExifPolicySegmentedRow(
    selectedPolicy: AppExifPolicy,
    onPolicySelected: (AppExifPolicy) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val policies = AppExifPolicy.entries
            policies.forEachIndexed { index, policy ->
                SegmentedButton(
                    selected = policy == selectedPolicy,
                    onClick = { onPolicySelected(policy) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = policies.size),
                    label = {
                        Text(
                            text = policy.title,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = selectedPolicy.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun MaxEdgePresetRow(
    selectedEdge: Int?,
    onEdgeSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf("Original" to null, "2560" to 2560, "1920" to 1920, "1280" to 1280, "800" to 800)
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { (label, edge) ->
            FilterChip(
                selected = selectedEdge == edge,
                onClick = { onEdgeSelected(edge) },
                label = {
                    Text(
                        text = if (edge == null) label else "${label}px",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                    )
                },
            )
        }
    }
}
