package com.personal.storagecleaner.ui

import java.util.Locale
import java.util.concurrent.TimeUnit

object Formatters {

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L ->
                String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L ->
                String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L ->
                String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    /** Splits formatted size into (number, unit) so numbers render in mint and units in crisp white. */
    fun splitBytesValueAndUnit(bytes: Long): Pair<String, String> {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L ->
                String.format(Locale.US, "%.1f", safe / (1024.0 * 1024.0 * 1024.0)) to "GB"
            safe >= 1024L * 1024L ->
                String.format(Locale.US, "%.1f", safe / (1024.0 * 1024.0)) to "MB"
            safe >= 1024L ->
                String.format(Locale.US, "%.0f", safe / 1024.0) to "KB"
            else -> "$safe" to "B"
        }
    }

    fun formatAge(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val days = TimeUnit.MILLISECONDS.toDays((nowMillis - timestampMillis).coerceAtLeast(0L))
        return when {
            days >= 365 -> "${days / 365} yr old"
            days >= 30 -> "${days / 30} mo old"
            days >= 1 -> "$days d old"
            else -> "Today"
        }
    }

    fun shortFolderPath(path: String): String {
        val normalized = path.replace('\\', '/')
        val marker = "/storage/emulated/0/"
        val idx = normalized.indexOf(marker, ignoreCase = true)
        return if (idx >= 0) {
            normalized.substring(idx + marker.length)
        } else {
            normalized.trimStart('/')
        }
    }
}
