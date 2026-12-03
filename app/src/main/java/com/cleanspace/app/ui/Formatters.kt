package com.cleanspace.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    fun formatBytes(bytes: Long): String {
        val b = abs(bytes)
        val sign = if (bytes < 0) "-" else ""
        return when {
            b >= 1_073_741_824L -> "%s%.1f GB".format(Locale.US, sign, b / 1_073_741_824.0)
            b >= 1_048_576L -> "%s%.1f MB".format(Locale.US, sign, b / 1_048_576.0)
            b >= 1_024L -> "%s%.0f KB".format(Locale.US, sign, b / 1_024.0)
            else -> "$sign$b B"
        }
    }

    fun formatDuration(millis: Long): String {
        val totalSec = (millis / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return if (min > 0) "%d:%02d".format(min, sec) else "${sec} s"
    }

    fun formatShortDate(millis: Long): String {
        if (millis <= 0L) return "Unknown"
        return SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    }

    fun formatDayMonth(millis: Long): String {
        if (millis <= 0L) return "Unknown"
        return SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis))
    }
}
