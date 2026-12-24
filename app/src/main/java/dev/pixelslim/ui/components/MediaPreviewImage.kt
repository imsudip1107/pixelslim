package dev.pixelslim.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.pixelslim.data.model.SampleArtStyle

sealed interface PreviewLoadState {
    data object Loading : PreviewLoadState
    data class Loaded(val bitmap: Bitmap) : PreviewLoadState
    data object Failed : PreviewLoadState
}

/**
 * Displays a real device/saved photo loaded asynchronously from [uriString], showing a neutral
 * tonal placeholder while loading or a subtle broken-image icon on decode failure.
 *
 * [SamplePhotoArt] is rendered ONLY when [uriString] is null/blank (explicit opt-in sample photos),
 * so real user photos never flash or fall back to fake cartoon artwork.
 */
@Composable
fun MediaPreviewImage(
    uriString: String?,
    artStyle: SampleArtStyle,
    contentDescription: String?,
    loadBitmap: suspend (String?) -> Bitmap?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    simulatedQuality: Int = 100,
) {
    if (uriString.isNullOrBlank()) {
        SamplePhotoArt(
            style = artStyle,
            modifier = modifier,
            simulatedQuality = simulatedQuality,
        )
        return
    }

    val loadState by produceState<PreviewLoadState>(
        initialValue = PreviewLoadState.Loading,
        key1 = uriString,
    ) {
        val decoded = loadBitmap(uriString)
        value = if (decoded != null && !decoded.isRecycled) {
            PreviewLoadState.Loaded(decoded)
        } else {
            PreviewLoadState.Failed
        }
    }

    RealPreviewContent(
        loadState = loadState,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
    )
}

@Composable
fun RealPreviewContent(
    loadState: PreviewLoadState,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    when (loadState) {
        is PreviewLoadState.Loaded -> {
            if (!loadState.bitmap.isRecycled) {
                Image(
                    bitmap = loadState.bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier.fillMaxSize(),
                )
            } else {
                NeutralPreviewPlaceholder(failed = true, modifier = modifier)
            }
        }
        PreviewLoadState.Loading -> NeutralPreviewPlaceholder(failed = false, modifier = modifier)
        PreviewLoadState.Failed -> NeutralPreviewPlaceholder(failed = true, modifier = modifier)
    }
}

@Composable
fun NeutralPreviewPlaceholder(
    failed: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Icon(
                imageVector = Icons.Outlined.BrokenImage,
                contentDescription = "Preview unavailable",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
