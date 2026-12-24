package dev.pixelslim.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.pixelslim.data.model.SampleArtStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural Canvas photography illustrations so previews, thumbnails, and the before/after
 * comparison slider render crisply without bundled raster assets or network calls.
 *
 * When [simulatedQuality] drops below 80, overlays subtle compression grid/softness cues so
 * users get immediate visual feedback when dragging the quality slider or split handle.
 */
@Composable
fun SamplePhotoArt(
    style: SampleArtStyle,
    modifier: Modifier = Modifier,
    simulatedQuality: Int = 100,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        when (style) {
            SampleArtStyle.ALPINE_LAKE -> drawAlpineLake()
            SampleArtStyle.CYBER_STREET -> drawCyberStreet()
            SampleArtStyle.MONSTERA_MACRO -> drawMonsteraMacro()
            SampleArtStyle.DESERT_ARCHES -> drawDesertArches()
            SampleArtStyle.COASTAL_SUNSET -> drawCoastalSunset()
            SampleArtStyle.STUDIO_BOKEH -> drawStudioBokeh()
            SampleArtStyle.MILKY_WAY -> drawMilkyWay()
            SampleArtStyle.COFFEE_FLATLAY -> drawCoffeeFlatlay()
            SampleArtStyle.CITY_SKYLINE -> drawCitySkyline()
            SampleArtStyle.AUTUMN_FOREST -> drawAutumnForest()
            SampleArtStyle.OCEAN_AERIAL -> drawOceanAerial()
            SampleArtStyle.MINIMAL_STAIRS -> drawMinimalStairs()
        }

        // Visual hint representing lossy compression intensity on the "After" preview.
        if (simulatedQuality < 90) {
            val strength = ((90 - simulatedQuality).coerceIn(0, 90)) / 90f
            drawRect(
                color = Color.Black.copy(alpha = strength * 0.08f),
                size = size,
            )
            val block = (8f + strength * 22f)
            var y = 0f
            var row = 0
            while (y < size.height) {
                var x = 0f
                var col = 0
                while (x < size.width) {
                    val checker = ((row * 7 + col * 13) % 5) - 2
                    val tintAlpha = strength * 0.055f * kotlin.math.abs(checker)
                    val color = if (checker >= 0) Color.White else Color.Black
                    drawRect(
                        color = color.copy(alpha = tintAlpha),
                        topLeft = Offset(x, y),
                        size = Size(block, block),
                    )
                    x += block
                    col++
                }
                y += block
                row++
            }
        }
    }
}

private fun DrawScope.drawAlpineLake() {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF1F3B73), Color(0xFF5D8AA8), Color(0xFFF6B88D)),
            endY = h * 0.6f,
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF3C7), Color(0x99F8B26A), Color.Transparent),
            center = Offset(w * 0.68f, h * 0.34f),
            radius = w * 0.28f,
        ),
        radius = w * 0.28f,
        center = Offset(w * 0.68f, h * 0.34f),
    )
    val farMountain = Path().apply {
        moveTo(0f, h * 0.62f)
        lineTo(w * 0.18f, h * 0.36f)
        lineTo(w * 0.38f, h * 0.54f)
        lineTo(w * 0.62f, h * 0.28f)
        lineTo(w * 0.85f, h * 0.50f)
        lineTo(w, h * 0.40f)
        lineTo(w, h * 0.62f)
        close()
    }
    drawPath(farMountain, Color(0xFF28435F))
    val nearMountain = Path().apply {
        moveTo(0f, h * 0.64f)
        lineTo(w * 0.26f, h * 0.44f)
        lineTo(w * 0.52f, h * 0.64f)
        close()
    }
    drawPath(nearMountain, Color(0xFF192B3D))
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF426A8A), Color(0xFF1B3048)),
            startY = h * 0.62f,
            endY = h,
        ),
        topLeft = Offset(0f, h * 0.62f),
        size = Size(w, h * 0.38f),
    )
    for (i in 0..6) {
        val ry = h * (0.67f + i * 0.045f)
        val rw = w * (0.30f - i * 0.025f)
        drawRoundRect(
            color = Color(0x55FFD6A5),
            topLeft = Offset(w * 0.68f - rw / 2f, ry),
            size = Size(rw, h * 0.012f),
            cornerRadius = CornerRadius(8f, 8f),
        )
    }
}

private fun DrawScope.drawCyberStreet() {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF0D0824), Color(0xFF25114A), Color(0xFF0B1F3A))
        )
    )
    drawRect(Color(0xFF130F26), Offset(0f, 0f), Size(w * 0.28f, h * 0.72f))
    drawRect(Color(0xFF181231), Offset(w * 0.72f, 0f), Size(w * 0.28f, h * 0.78f))
    drawRoundRect(Color(0xFFFF3E9D), Offset(w * 0.09f, h * 0.16f), Size(w * 0.12f, h * 0.28f), CornerRadius(10f, 10f))
    drawRoundRect(Color(0xFF00E5FF), Offset(w * 0.79f, h * 0.22f), Size(w * 0.11f, h * 0.32f), CornerRadius(10f, 10f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xAAFF4DAA), Color.Transparent),
            center = Offset(w * 0.15f, h * 0.30f),
            radius = w * 0.34f,
        ),
        radius = w * 0.34f,
        center = Offset(w * 0.15f, h * 0.30f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x9900E5FF), Color.Transparent),
            center = Offset(w * 0.85f, h * 0.38f),
            radius = w * 0.32f,
        ),
        radius = w * 0.32f,
        center = Offset(w * 0.85f, h * 0.38f),
    )
    val road = Path().apply {
        moveTo(w * 0.30f, h * 0.62f)
        lineTo(w * 0.70f, h * 0.62f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    // unslop-anything-ignore slop-gradient
    drawPath(road, Brush.verticalGradient(listOf(Color(0xFF14182E), Color(0xFF2B1C4F)), h * 0.62f, h))
    drawLine(Color(0xAAFF3E9D), Offset(w * 0.26f, h * 0.72f), Offset(w * 0.18f, h * 0.96f), strokeWidth = w * 0.04f)
    drawLine(Color(0xAA00E5FF), Offset(w * 0.74f, h * 0.72f), Offset(w * 0.82f, h * 0.96f), strokeWidth = w * 0.04f)
}

private fun DrawScope.drawMonsteraMacro() {
    val w = size.width
    val h = size.height
    drawRect(Brush.linearGradient(listOf(Color(0xFF0A2E24), Color(0xFF195843), Color(0xFF0E392C))))
    for (i in 0..4) {
        val cx = w * (0.18f + i * 0.18f)
        val cy = h * (0.20f + (i % 2) * 0.30f)
        drawCircle(Color(0x2856D69E), radius = w * 0.24f, center = Offset(cx, cy))
    }
    val leaf = Path().apply {
        moveTo(w * 0.15f, h * 0.92f)
        quadraticTo(w * 0.05f, h * 0.35f, w * 0.56f, h * 0.12f)
        quadraticTo(w * 0.95f, h * 0.38f, w * 0.80f, h * 0.88f)
        close()
    }
    drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF33B87A), Color(0xFF0F6B45))))
    drawLine(Color(0xFF8BE8B5), Offset(w * 0.24f, h * 0.86f), Offset(w * 0.56f, h * 0.22f), strokeWidth = w * 0.02f)
    for (k in 1..4) {
        val t = k / 5f
        val sx = w * (0.24f + t * 0.32f)
        val sy = h * (0.86f - t * 0.64f)
        drawLine(Color(0xAA7FE0AC), Offset(sx, sy), Offset(sx + w * 0.20f, sy + h * 0.08f), strokeWidth = w * 0.01f)
        drawLine(Color(0xAA7FE0AC), Offset(sx, sy), Offset(sx - w * 0.15f, sy - h * 0.06f), strokeWidth = w * 0.01f)
    }
    drawCircle(Color(0xBBFFFFFF), radius = w * 0.025f, center = Offset(w * 0.60f, h * 0.44f))
    drawCircle(Color(0x88FFFFFF), radius = w * 0.016f, center = Offset(w * 0.44f, h * 0.58f))
}

private fun DrawScope.drawDesertArches() {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF4F87C8), Color(0xFF9AC5EB), Color(0xFFF3D5B5))))
    drawRect(Color(0xFFD98E5C), Offset(0f, h * 0.22f), Size(w, h * 0.78f))
    drawRect(Color(0xFFB55F37), Offset(w * 0.55f, h * 0.22f), Size(w * 0.45f, h * 0.78f))
    drawArc(
        color = Color(0xFF6DA6DA),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(w * 0.20f, h * 0.38f),
        size = Size(w * 0.48f, h * 0.64f),
    )
    drawRect(Color(0xFF83B3DF), Offset(w * 0.20f, h * 0.68f), Size(w * 0.48f, h * 0.32f))
    val floor = Path().apply {
        moveTo(0f, h * 0.84f)
        lineTo(w, h * 0.78f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(floor, Color(0xFFE7B385))
}

private fun DrawScope.drawCoastalSunset() {
    val w = size.width
    val h = size.height
    // unslop-anything-ignore slop-gradient
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2D1E4F), Color(0xFFC4556E), Color(0xFFFFB26B))))
    drawCircle(Color(0xFFFFE599), radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.54f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3E4B7A), Color(0xFF1A2540))), Offset(0f, h * 0.60f), Size(w, h * 0.40f))
    val cliff = Path().apply {
        moveTo(0f, h * 0.72f)
        lineTo(w * 0.38f, h * 0.62f)
        lineTo(w * 0.46f, h * 0.74f)
        lineTo(0f, h * 0.84f)
        close()
    }
    drawPath(cliff, Color(0xFF1A1E2E))
    drawRect(Color(0xFFF4F4F4), Offset(w * 0.26f, h * 0.38f), Size(w * 0.07f, h * 0.28f))
    drawRect(Color(0xFFD94A4A), Offset(w * 0.255f, h * 0.35f), Size(w * 0.08f, h * 0.045f))
    drawCircle(Color(0xFFFFF2B2), radius = w * 0.03f, center = Offset(w * 0.295f, h * 0.40f))
}

private fun DrawScope.drawStudioBokeh() {
    val w = size.width
    val h = size.height
    drawRect(Brush.radialGradient(listOf(Color(0xFF47304F), Color(0xFF1B1528)), Offset(w * 0.5f, h * 0.45f), w * 0.9f))
    val dots = listOf(
        Triple(0.18f, 0.22f, Color(0x55FFB74D)),
        Triple(0.80f, 0.18f, Color(0x44F06292)),
        Triple(0.72f, 0.62f, Color(0x444FC3F7)),
        Triple(0.24f, 0.70f, Color(0x55FF8A65)),
        Triple(0.52f, 0.30f, Color(0x44FFE082)),
    )
    dots.forEach { (fx, fy, c) ->
        drawCircle(c, radius = w * 0.16f, center = Offset(w * fx, h * fy))
    }
    drawCircle(Color(0xFFE6C2A5), radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.42f))
    drawArc(Color(0xFF282038), 180f, 180f, true, Offset(w * 0.24f, h * 0.56f), Size(w * 0.52f, h * 0.56f))
}

private fun DrawScope.drawMilkyWay() {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF040712), Color(0xFF0F1D3A), Color(0xFF183459))))
    drawLine(
        brush = Brush.linearGradient(listOf(Color(0x008EC5FC), Color(0x66A994FF), Color(0x00FFD6A5))),
        start = Offset(w * 0.15f, 0f),
        end = Offset(w * 0.85f, h * 0.78f),
        strokeWidth = w * 0.32f,
    )
    for (i in 0..42) {
        val sx = ((i * 73) % 97) / 97f * w
        val sy = ((i * 41) % 61) / 61f * h * 0.72f
        val r = if (i % 7 == 0) w * 0.008f else w * 0.004f
        drawCircle(Color.White.copy(alpha = 0.5f + (i % 5) * 0.1f), radius = r, center = Offset(sx, sy))
    }
    val peaks = Path().apply {
        moveTo(0f, h * 0.80f)
        lineTo(w * 0.24f, h * 0.58f)
        lineTo(w * 0.44f, h * 0.74f)
        lineTo(w * 0.68f, h * 0.52f)
        lineTo(w, h * 0.78f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(peaks, Color(0xFF080E1A))
}

private fun DrawScope.drawCoffeeFlatlay() {
    val w = size.width
    val h = size.height
    drawRect(Brush.linearGradient(listOf(Color(0xFFE7DCD0), Color(0xFFD5C3B0))))
    drawCircle(Color(0xFFFBF8F4), radius = w * 0.30f, center = Offset(w * 0.50f, h * 0.52f))
    drawCircle(Color(0xFFEADFD4), radius = w * 0.24f, center = Offset(w * 0.50f, h * 0.52f))
    drawCircle(Color(0xFF6B4226), radius = w * 0.20f, center = Offset(w * 0.50f, h * 0.52f))
    drawCircle(Color(0xFFEAD7C0), radius = w * 0.08f, center = Offset(w * 0.48f, h * 0.50f))
    drawCircle(Color(0xFF6B4226), radius = w * 0.045f, center = Offset(w * 0.50f, h * 0.52f))
    drawRoundRect(
        color = Color(0xFFFBF8F4),
        topLeft = Offset(w * 0.74f, h * 0.47f),
        size = Size(w * 0.12f, h * 0.10f),
        cornerRadius = CornerRadius(24f, 24f),
    )
}

private fun DrawScope.drawCitySkyline() {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF102542), Color(0xFF2B5876), Color(0xFF8AA8C7))))
    val towers = listOf(
        Triple(0.06f, 0.36f, 0.14f),
        Triple(0.22f, 0.20f, 0.16f),
        Triple(0.40f, 0.30f, 0.15f),
        Triple(0.57f, 0.14f, 0.14f),
        Triple(0.73f, 0.26f, 0.16f),
        Triple(0.90f, 0.42f, 0.12f),
    )
    towers.forEach { (fx, top, fw) ->
        drawRect(Color(0xFF0E1B2A), Offset(w * fx, h * top), Size(w * fw, h * (0.76f - top)))
        for (r in 0..5) {
            drawRect(
                color = Color(0x66FFD98A),
                topLeft = Offset(w * (fx + 0.025f), h * (top + 0.06f + r * 0.07f)),
                size = Size(w * (fw - 0.05f), h * 0.018f),
            )
        }
    }
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1B3A5C), Color(0xFF0B1626))), Offset(0f, h * 0.76f), Size(w, h * 0.24f))
}

private fun DrawScope.drawAutumnForest() {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3E2723), Color(0xFF6D4C41))))
    val canopyColors = listOf(
        Color(0xFFE65100), Color(0xFFF57C00), Color(0xFFFFB300),
        Color(0xFFBF360C), Color(0xFFD84315), Color(0xFF4E342E),
    )
    for (i in 0..18) {
        val angle = (i / 19.0) * 2.0 * PI
        val cx = w * (0.5f + 0.38f * cos(angle).toFloat() * ((i % 3) * 0.28f + 0.35f))
        val cy = h * (0.5f + 0.38f * sin(angle).toFloat() * ((i % 2) * 0.35f + 0.45f))
        drawCircle(canopyColors[i % canopyColors.size], radius = w * (0.14f + (i % 4) * 0.03f), center = Offset(cx, cy))
    }
}

private fun DrawScope.drawOceanAerial() {
    val w = size.width
    val h = size.height
    drawRect(Brush.linearGradient(listOf(Color(0xFF005F73), Color(0xFF0A9396), Color(0xFF94D2BD), Color(0xFFE9D8A6))))
    val wave1 = Path().apply {
        moveTo(0f, h * 0.62f)
        cubicTo(w * 0.32f, h * 0.50f, w * 0.68f, h * 0.72f, w, h * 0.58f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(wave1, Color(0xFFE9D8A6))
    val foam = Path().apply {
        moveTo(0f, h * 0.60f)
        cubicTo(w * 0.32f, h * 0.48f, w * 0.68f, h * 0.70f, w, h * 0.56f)
        lineTo(w, h * 0.62f)
        cubicTo(w * 0.68f, h * 0.76f, w * 0.32f, h * 0.54f, 0f, h * 0.66f)
        close()
    }
    drawPath(foam, Color(0xCCFFFFFF))
}

private fun DrawScope.drawMinimalStairs() {
    val w = size.width
    val h = size.height
    drawRect(Brush.linearGradient(listOf(Color(0xFFF3F4F6), Color(0xFFDDE3EC))))
    for (i in 0..5) {
        val t = i / 6f
        val shade = (0xFF334155L + (i * 0x111111L)).coerceAtMost(0xFFE2E8F0L)
        drawRect(
            color = Color(shade),
            topLeft = Offset(0f, h * (0.20f + t * 0.72f)),
            size = Size(w * (0.35f + t * 0.65f), h * 0.14f),
        )
    }
    drawLine(Color(0xFF0057B8), Offset(w * 0.12f, h * 0.16f), Offset(w * 0.88f, h * 0.84f), strokeWidth = w * 0.028f)
}
