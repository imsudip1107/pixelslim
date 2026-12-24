package dev.pixelslim.data.storage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import dev.pixelslim.data.model.SampleArtStyle
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders built-in gallery sample scenes into real software [Bitmap] instances so users can
 * execute the full real `ImageCompressor` pipeline even without selecting a device photo first.
 */
object SampleBitmapRenderer {

    private const val MAX_RENDER_EDGE = 1280

    fun render(style: SampleArtStyle, sourceWidth: Int, sourceHeight: Int): Bitmap {
        val scale = min(1f, MAX_RENDER_EDGE.toFloat() / maxOf(sourceWidth, sourceHeight, 1).toFloat())
        val w = (sourceWidth * scale).toInt().coerceAtLeast(320)
        val h = (sourceHeight * scale).toInt().coerceAtLeast(320)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val wf = w.toFloat()
        val hf = h.toFloat()

        when (style) {
            SampleArtStyle.ALPINE_LAKE -> {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, hf * 0.62f,
                    intArrayOf(0xFF1F3B73.toInt(), 0xFF5D8AA8.toInt(), 0xFFF6B88D.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf * 0.62f, paint)
                paint.shader = RadialGradient(
                    wf * 0.68f, hf * 0.34f, wf * 0.28f,
                    intArrayOf(0xFFFFF3C7.toInt(), 0x99F8B26A.toInt(), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(wf * 0.68f, hf * 0.34f, wf * 0.28f, paint)
                paint.shader = null
                paint.color = 0xFF28435F.toInt()
                canvas.drawPath(Path().apply {
                    moveTo(0f, hf * 0.62f); lineTo(wf * 0.18f, hf * 0.36f); lineTo(wf * 0.38f, hf * 0.54f)
                    lineTo(wf * 0.62f, hf * 0.28f); lineTo(wf * 0.85f, hf * 0.50f); lineTo(wf, hf * 0.40f)
                    lineTo(wf, hf * 0.62f); close()
                }, paint)
                paint.shader = LinearGradient(
                    0f, hf * 0.62f, 0f, hf,
                    0xFF426A8A.toInt(), 0xFF1B3048.toInt(), Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, hf * 0.62f, wf, hf, paint)
            }
            SampleArtStyle.CYBER_STREET -> {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    intArrayOf(0xFF0D0824.toInt(), 0xFF25114A.toInt(), 0xFF0B1F3A.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, paint)
                paint.shader = null
                paint.color = 0xFFFF3E9D.toInt()
                canvas.drawRect(wf * 0.09f, hf * 0.16f, wf * 0.21f, hf * 0.44f, paint)
                paint.color = 0xFF00E5FF.toInt()
                canvas.drawRect(wf * 0.79f, hf * 0.22f, wf * 0.90f, hf * 0.54f, paint)
            }
            SampleArtStyle.MONSTERA_MACRO -> {
                paint.shader = LinearGradient(
                    0f, 0f, wf, hf,
                    intArrayOf(0xFF0A2E24.toInt(), 0xFF195843.toInt(), 0xFF0E392C.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, paint)
                paint.shader = null
                paint.color = 0xFF2BA86D.toInt()
                canvas.drawOval(wf * 0.16f, hf * 0.12f, wf * 0.84f, hf * 0.88f, paint)
                paint.color = 0xFF8BE8B5.toInt()
                paint.strokeWidth = wf * 0.018f
                canvas.drawLine(wf * 0.50f, hf * 0.18f, wf * 0.50f, hf * 0.86f, paint)
            }
            SampleArtStyle.MILKY_WAY -> {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    intArrayOf(0xFF040712.toInt(), 0xFF0F1D3A.toInt(), 0xFF183459.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, paint)
                paint.shader = null
                paint.color = Color.WHITE
                for (i in 0..80) {
                    paint.alpha = 110 + (i % 5) * 30
                    val sx = ((i * 73) % 97) / 97f * wf
                    val sy = ((i * 41) % 61) / 61f * hf * 0.72f
                    canvas.drawCircle(sx, sy, if (i % 6 == 0) wf * 0.006f else wf * 0.003f, paint)
                }
                paint.alpha = 255
                paint.color = 0xFF080E1A.toInt()
                canvas.drawPath(Path().apply {
                    moveTo(0f, hf * 0.8f); lineTo(wf * 0.24f, hf * 0.58f); lineTo(wf * 0.44f, hf * 0.74f)
                    lineTo(wf * 0.68f, hf * 0.52f); lineTo(wf, hf * 0.78f); lineTo(wf, hf); lineTo(0f, hf); close()
                }, paint)
            }
            SampleArtStyle.AUTUMN_FOREST -> {
                canvas.drawColor(0xFF3E2723.toInt())
                val colors = intArrayOf(
                    0xFFE65100.toInt(), 0xFFF57C00.toInt(), 0xFFFFB300.toInt(),
                    0xFFBF360C.toInt(), 0xFFD84315.toInt(),
                )
                for (i in 0..32) {
                    val angle = i / 33.0 * Math.PI * 2.0
                    val cx = wf * (0.5f + 0.36f * cos(angle).toFloat() * ((i % 3) * 0.26f + 0.36f))
                    val cy = hf * (0.5f + 0.36f * sin(angle).toFloat() * ((i % 2) * 0.32f + 0.42f))
                    paint.color = colors[i % colors.size]
                    canvas.drawCircle(cx, cy, wf * (0.10f + (i % 4) * 0.025f), paint)
                }
            }
            else -> {
                val (c1, c2, c3) = when (style) {
                    SampleArtStyle.DESERT_ARCHES -> Triple(0xFF4F87C8.toInt(), 0xFFD98E5C.toInt(), 0xFFB55F37.toInt())
                    SampleArtStyle.COASTAL_SUNSET -> Triple(0xFF2D1E4F.toInt(), 0xFFC4556E.toInt(), 0xFFFFB26B.toInt())
                    SampleArtStyle.STUDIO_BOKEH -> Triple(0xFF47304F.toInt(), 0xFF282038.toInt(), 0xFFE6C2A5.toInt())
                    SampleArtStyle.COFFEE_FLATLAY -> Triple(0xFFE7DCD0.toInt(), 0xFFD5C3B0.toInt(), 0xFF6B4226.toInt())
                    SampleArtStyle.CITY_SKYLINE -> Triple(0xFF102542.toInt(), 0xFF2B5876.toInt(), 0xFF8AA8C7.toInt())
                    SampleArtStyle.OCEAN_AERIAL -> Triple(0xFF005F73.toInt(), 0xFF0A9396.toInt(), 0xFFE9D8A6.toInt())
                    else -> Triple(0xFFF3F4F6.toInt(), 0xFFDDE3EC.toInt(), 0xFF0057B8.toInt())
                }
                paint.shader = LinearGradient(0f, 0f, wf, hf, intArrayOf(c1, c2, c3), null, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, paint)
                paint.shader = null
                paint.color = Color.argb(65, 255, 255, 255)
                canvas.drawCircle(wf * 0.35f, hf * 0.42f, wf * 0.22f, paint)
                paint.color = Color.argb(45, 0, 0, 0)
                canvas.drawCircle(wf * 0.68f, hf * 0.62f, wf * 0.26f, paint)
            }
        }

        // Add subtle deterministic micro-detail so JPEG/WebP/PNG compression ratios behave naturally.
        paint.shader = null
        val dotSize = (wf / 160f).coerceAtLeast(2f)
        for (i in 0..240) {
            val x = ((i * 197) % 101) / 101f * wf
            val y = ((i * 313) % 97) / 97f * hf
            paint.color = if (i % 2 == 0) Color.argb(18, 255, 255, 255) else Color.argb(18, 0, 0, 0)
            canvas.drawRect(x, y, x + dotSize, y + dotSize, paint)
        }

        return bitmap
    }
}
