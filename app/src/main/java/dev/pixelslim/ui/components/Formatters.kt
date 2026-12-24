package dev.pixelslim.ui.components

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {

    fun formatBytes(bytes: Long): String {
        val absBytes = abs(bytes)
        val sign = if (bytes < 0) "-" else ""
        return when {
            absBytes >= 1_000_000_000L -> String.format(Locale.US, "%s%.2f GB", sign, absBytes / 1_000_000_000.0)
            absBytes >= 1_000_000L -> String.format(Locale.US, "%s%.2f MB", sign, absBytes / 1_000_000.0)
            absBytes >= 1_000L -> String.format(Locale.US, "%s%.0f KB", sign, absBytes / 1_000.0)
            else -> "$sign$absBytes B"
        }
    }

    fun formatPercent(percent: Float, showSign: Boolean = false): String {
        val formatted = String.format(Locale.US, "%.1f%%", abs(percent))
        return when {
            showSign && percent > 0.05f -> "-$formatted"
            showSign && percent < -0.05f -> "+$formatted"
            else -> formatted
        }
    }

    fun formatDimensions(width: Int, height: Int): String = "$width × $height"

    fun formatRatio(ratio: Float): String = String.format(Locale.US, "%.2f×", ratio)

    fun formatDuration(millis: Long): String {
        return if (millis >= 1_000L) {
            String.format(Locale.US, "%.2f s", millis / 1_000.0)
        } else {
            "$millis ms"
        }
    }

    fun formatRelativeDayGroup(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when {
            target.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) -> "Today"
            target.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) - 1 -> "Yesterday"
            else -> "Earlier"
        }
    }

    fun formatShortTime(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }
}
