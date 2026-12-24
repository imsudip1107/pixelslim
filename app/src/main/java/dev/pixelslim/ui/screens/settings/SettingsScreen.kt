package dev.pixelslim.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pixelslim.BuildConfig
import dev.pixelslim.data.model.AppImageFormat
import dev.pixelslim.data.model.ThemeMode
import dev.pixelslim.ui.components.ExifPolicySegmentedRow
import dev.pixelslim.ui.components.FormatSelectorCard
import dev.pixelslim.ui.components.FormatTag
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.InfoBanner
import dev.pixelslim.ui.components.MaxEdgePresetRow
import dev.pixelslim.ui.theme.tabular
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("Settings & About", style = MaterialTheme.typography.headlineMedium)
            }

            // Appearance
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Appearance", style = MaterialTheme.typography.titleSmall)
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val modes = ThemeMode.entries
                            modes.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = mode == settings.themeMode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                    label = { Text(mode.label, maxLines = 1) },
                                )
                            }
                        }
                        val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        SettingsToggleRow(
                            title = "Dynamic Color (Material You)",
                            subtitle = if (dynamicSupported) {
                                "Off keeps PixelSlim blue and teal palette"
                            } else {
                                "Requires Android 12 (API 31) or higher"
                            },
                            checked = settings.dynamicColor && dynamicSupported,
                            enabled = dynamicSupported,
                            onCheckedChange = viewModel::setDynamicColor,
                        )
                    }
                }
            }

            // Default compression format & quality
            item {
                FormatSelectorCard(
                    selectedFormat = settings.defaultFormat,
                    onFormatSelected = viewModel::setDefaultFormat,
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Default Compression Rules", style = MaterialTheme.typography.titleSmall)
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Default Quality", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (settings.defaultFormat == AppImageFormat.PNG) "Lossless" else "${settings.defaultQuality}%",
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = settings.defaultQuality.toFloat(),
                                onValueChange = { viewModel.setDefaultQuality(it.roundToInt()) },
                                valueRange = 0f..100f,
                                enabled = settings.defaultFormat != AppImageFormat.PNG,
                            )
                        }
                        Column {
                            Text("Default Max Dimension", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            MaxEdgePresetRow(
                                selectedEdge = settings.defaultMaxLongEdge,
                                onEdgeSelected = viewModel::setDefaultMaxLongEdge,
                            )
                        }
                        Column {
                            Text("Default EXIF Policy", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            ExifPolicySegmentedRow(
                                selectedPolicy = settings.defaultExifPolicy,
                                onPolicySelected = viewModel::setDefaultExifPolicy,
                            )
                        }
                    }
                }
            }

            // Output & storage
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Output & Storage", style = MaterialTheme.typography.titleSmall)
                        SettingsToggleRow(
                            title = "Auto-orient via EXIF",
                            subtitle = "Rotate portrait captures upright automatically",
                            checked = settings.autoOrient,
                            onCheckedChange = viewModel::setAutoOrient,
                        )
                        SettingsToggleRow(
                            title = "Keep original files",
                            subtitle = if (settings.keepOriginals) {
                                "Export compressed copies to Pictures/PixelSlim/"
                            } else {
                                "Prompt to move originals to Trash after saving"
                            },
                            checked = settings.keepOriginals,
                            onCheckedChange = viewModel::setKeepOriginals,
                        )
                        OutlinedTextField(
                            value = settings.outputPrefix,
                            onValueChange = viewModel::setOutputPrefix,
                            label = { Text("Output filename prefix") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("Temporary Cache", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = Formatters.formatBytes(settings.cacheSizeBytes),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    val freed = viewModel.clearCache()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Cleared ${Formatters.formatBytes(freed)} of temporary cache.")
                                    }
                                },
                                enabled = settings.cacheSizeBytes > 0L,
                            ) {
                                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            // About section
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("About PixelSlim", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} · Open-source Apache 2.0 UI scaffold",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        InfoBanner(
                            icon = Icons.Outlined.Info,
                            text = "Clean-room ImageCompressor engine active. Final compressed images save to Pictures/PixelSlim/ using scoped storage.",
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("Kotlin", "Jetpack Compose", "Material 3", "MVVM", "Hilt DI", "Coroutines", "Navigation Compose", "ImageCompressor", "MediaStore").forEach { tag ->
                                FormatTag(label = tag)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
