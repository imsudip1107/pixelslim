package dev.pixelslim.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.pixelslim.data.model.SampleArtStyle
import dev.pixelslim.ui.theme.tabular
import kotlin.math.roundToInt

enum class ComparisonMode(val label: String) {
    SPLIT("Split"),
    SIDE_BY_SIDE("Side by Side"),
    HOLD("Hold Original"),
}

@Composable
fun SplitComparisonView(
    artStyle: SampleArtStyle,
    afterQuality: Int,
    originalSizeLabel: String,
    compressedSizeLabel: String,
    mode: ComparisonMode,
    modifier: Modifier = Modifier,
    originalBitmap: Bitmap? = null,
    compressedBitmap: Bitmap? = null,
    hasRealOriginal: Boolean = false,
    hasRealCompressed: Boolean = false,
    originalLoading: Boolean = false,
    compressedLoading: Boolean = false,
) {
    when (mode) {
        ComparisonMode.SPLIT -> SplitCurtainPreview(
            artStyle = artStyle,
            afterQuality = afterQuality,
            originalSizeLabel = originalSizeLabel,
            compressedSizeLabel = compressedSizeLabel,
            originalBitmap = originalBitmap,
            compressedBitmap = compressedBitmap,
            hasRealOriginal = hasRealOriginal,
            hasRealCompressed = hasRealCompressed,
            originalLoading = originalLoading,
            compressedLoading = compressedLoading,
            modifier = modifier,
        )
        ComparisonMode.SIDE_BY_SIDE -> Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.large),
            ) {
                PreviewLayer(
                    bitmap = originalBitmap,
                    hasRealUri = hasRealOriginal,
                    isLoading = originalLoading,
                    artStyle = artStyle,
                    simulatedQuality = 100,
                    contentDescription = "Original image",
                )
                OverlayLabel(
                    text = "Before · $originalSizeLabel",
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.large),
            ) {
                PreviewLayer(
                    bitmap = compressedBitmap,
                    hasRealUri = hasRealCompressed,
                    isLoading = compressedLoading,
                    artStyle = artStyle,
                    simulatedQuality = afterQuality,
                    contentDescription = "Compressed image",
                )
                OverlayLabel(
                    text = "After · $compressedSizeLabel",
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                )
            }
        }
        ComparisonMode.HOLD -> {
            var holdingOriginal by remember { mutableStateOf(false) }
            Box(
                modifier = modifier
                    .clip(MaterialTheme.shapes.large)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                holdingOriginal = true
                                tryAwaitRelease()
                                holdingOriginal = false
                            },
                        )
                    },
            ) {
                PreviewLayer(
                    bitmap = if (holdingOriginal) originalBitmap else compressedBitmap,
                    hasRealUri = if (holdingOriginal) hasRealOriginal else hasRealCompressed,
                    isLoading = if (holdingOriginal) originalLoading else compressedLoading,
                    artStyle = artStyle,
                    simulatedQuality = if (holdingOriginal) 100 else afterQuality,
                    contentDescription = if (holdingOriginal) "Original image" else "Compressed image",
                )
                OverlayLabel(
                    text = if (holdingOriginal) "ORIGINAL · $originalSizeLabel" else "COMPRESSED · $compressedSizeLabel",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                )
                OverlayLabel(
                    text = "Press & hold to peek original",
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun SplitCurtainPreview(
    artStyle: SampleArtStyle,
    afterQuality: Int,
    originalSizeLabel: String,
    compressedSizeLabel: String,
    originalBitmap: Bitmap?,
    compressedBitmap: Bitmap?,
    hasRealOriginal: Boolean,
    hasRealCompressed: Boolean,
    originalLoading: Boolean,
    compressedLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.08f, 0.92f)
                }
            },
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val handleX = (widthPx * splitFraction).roundToInt()

        // Compressed ("After") fills the background.
        PreviewLayer(
            bitmap = compressedBitmap,
            hasRealUri = hasRealCompressed,
            isLoading = compressedLoading,
            artStyle = artStyle,
            simulatedQuality = afterQuality,
            contentDescription = "Compressed image",
        )

        // Original ("Before") clipped on the left half of the split line.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(right = size.width * splitFraction) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            PreviewLayer(
                bitmap = originalBitmap,
                hasRealUri = hasRealOriginal,
                isLoading = originalLoading,
                artStyle = artStyle,
                simulatedQuality = 100,
                contentDescription = "Original image",
            )
        }

        // Divider line.
        Box(
            modifier = Modifier
                .offset { IntOffset(handleX - 1, 0) }
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White),
        )

        // Draggable grip handle.
        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(handleX - with(density) { 18.dp.roundToPx() }, 0) }
                .size(36.dp),
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 4.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                    contentDescription = "Drag to compare",
                    tint = Color(0xFF181C22),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        OverlayLabel(
            text = "Before · $originalSizeLabel",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        )
        OverlayLabel(
            text = "After · $compressedSizeLabel",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
        )
    }
}

@Composable
private fun PreviewLayer(
    bitmap: Bitmap?,
    hasRealUri: Boolean,
    isLoading: Boolean,
    artStyle: SampleArtStyle,
    simulatedQuality: Int,
    contentDescription: String,
) {
    when {
        bitmap != null && !bitmap.isRecycled -> {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        hasRealUri -> NeutralPreviewPlaceholder(failed = !isLoading)
        else -> SamplePhotoArt(style = artStyle, simulatedQuality = simulatedQuality)
    }
}

@Composable
private fun OverlayLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = Color.White,
        )
    }
}
