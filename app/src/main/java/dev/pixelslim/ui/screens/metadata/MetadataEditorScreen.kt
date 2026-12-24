package dev.pixelslim.ui.screens.metadata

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import dev.pixelslim.data.model.AppExifPolicy
import dev.pixelslim.ui.components.EmptyStateView
import dev.pixelslim.ui.components.ExifPolicySegmentedRow
import dev.pixelslim.ui.components.Formatters
import dev.pixelslim.ui.components.InfoBanner
import dev.pixelslim.ui.components.MediaPreviewImage
import dev.pixelslim.ui.theme.tabular
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditorScreen(
    onNavigateBack: () -> Unit,
    viewModel: MetadataEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showReadOnlySpecs by remember { mutableStateOf(true) }
    val image = state.image

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Metadata Editor") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.hasUnsavedChanges) {
                        TextButton(onClick = viewModel::resetChanges) {
                            Text("Reset")
                        }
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::resetChanges,
                            enabled = state.hasUnsavedChanges,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text("Revert")
                        }
                        Button(
                            onClick = {
                                viewModel.saveMetadata()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Metadata saved. Changes apply on next export.")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save")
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
                description = "Unable to load metadata for this photo.",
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
            // Image header strip
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(MaterialTheme.shapes.small),
                        ) {
                            MediaPreviewImage(
                                uriString = image.pickedUriString,
                                artStyle = image.artStyle,
                                contentDescription = image.fileName,
                                loadBitmap = viewModel::loadThumbnail,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = image.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${Formatters.formatDimensions(image.width, image.height)} · ${image.formatLabel} · ${Formatters.formatBytes(image.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Preservation policy
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("EXIF Export Policy", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        ExifPolicySegmentedRow(
                            selectedPolicy = state.policy,
                            onPolicySelected = viewModel::setPolicy,
                        )
                        if (state.policy == AppExifPolicy.STRIP_ALL) {
                            Spacer(Modifier.height(10.dp))
                            InfoBanner(
                                icon = Icons.Outlined.LocationOff,
                                text = "All EXIF fields below will be removed on export for maximum privacy.",
                            )
                        }
                    }
                }
            }

            // GPS privacy card
            item {
                Surface(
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = if (state.draft.hasGps) Icons.Outlined.LocationOn else Icons.Outlined.LocationOff,
                                    contentDescription = null,
                                    tint = if (state.draft.hasGps) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("GPS Location", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = state.draft.gpsLocation ?: "No GPS coordinates attached",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (state.draft.hasGps) {
                                Switch(
                                    checked = state.draft.includeGps,
                                    onCheckedChange = { checked ->
                                        viewModel.updateDraft { it.copy(includeGps = checked) }
                                    },
                                )
                            }
                        }
                        if (state.draft.hasGps) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = viewModel::stripGpsLocation) {
                                Icon(Icons.Outlined.LocationOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Remove GPS Coordinates Permanently")
                            }
                        }
                    }
                }
            }

            // Editable fields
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
                        Text("Editable Tags", style = MaterialTheme.typography.titleSmall)

                        ClearableMetadataField(
                            label = "Title / Description",
                            value = state.draft.title,
                            onValueChange = { v -> viewModel.updateDraft { it.copy(title = v) } },
                        )
                        ClearableMetadataField(
                            label = "Artist / Author",
                            value = state.draft.artist,
                            onValueChange = { v -> viewModel.updateDraft { it.copy(artist = v) } },
                        )
                        ClearableMetadataField(
                            label = "Copyright",
                            value = state.draft.copyright,
                            onValueChange = { v -> viewModel.updateDraft { it.copy(copyright = v) } },
                        )
                        ClearableMetadataField(
                            label = "Date & Time Taken",
                            value = state.draft.dateTaken,
                            onValueChange = { v -> viewModel.updateDraft { it.copy(dateTaken = v) } },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ClearableMetadataField(
                                label = "Camera Make",
                                value = state.draft.cameraMake,
                                onValueChange = { v -> viewModel.updateDraft { it.copy(cameraMake = v) } },
                                modifier = Modifier.weight(1f),
                            )
                            ClearableMetadataField(
                                label = "Camera Model",
                                value = state.draft.cameraModel,
                                onValueChange = { v -> viewModel.updateDraft { it.copy(cameraModel = v) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ClearableMetadataField(
                            label = "User Comment",
                            value = state.draft.userComment,
                            onValueChange = { v -> viewModel.updateDraft { it.copy(userComment = v) } },
                            singleLine = false,
                        )
                    }
                }
            }

            // Read-only optical info
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showReadOnlySpecs = !showReadOnlySpecs },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Read-Only Capture Data", style = MaterialTheme.typography.titleSmall)
                            Icon(
                                imageVector = if (showReadOnlySpecs) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = "Toggle capture specs",
                            )
                        }
                        AnimatedVisibility(visible = showReadOnlySpecs) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SpecRow("Aperture", state.draft.aperture)
                                SpecRow("Shutter Speed", state.draft.shutterSpeed)
                                SpecRow("ISO Sensitivity", state.draft.iso)
                                SpecRow("Focal Length", state.draft.focalLength)
                                SpecRow("Color Space", state.draft.colorSpace)
                                SpecRow("Orientation", state.draft.orientation)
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
private fun ClearableMetadataField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 3,
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Outlined.Clear, contentDescription = "Clear $label", modifier = Modifier.size(18.dp))
                }
            }
        } else {
            null
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
