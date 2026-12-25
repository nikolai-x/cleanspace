package com.cleanspace.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class LocationCategory {
    CAMERA,
    WHATSAPP,
    TELEGRAM,
    DOWNLOADS,
    SCREENSHOTS,
    SOCIAL,
    FOLDER
}

data class FriendlyLocation(
    val title: String,
    val breadcrumb: String,
    val category: LocationCategory
)

object Formatters {
    fun friendlyLocation(fullOrFolderPath: String): FriendlyLocation {
        val normalized = fullOrFolderPath.replace('\\', '/').trimEnd('/')
        if (normalized.isBlank()) {
            return FriendlyLocation("Phone storage", "Internal storage", LocationCategory.FOLDER)
        }
        // Strip common Android internal storage prefixes
        val relative = normalized
            .removePrefix("/storage/emulated/0/")
            .removePrefix("/storage/emulated/0")
            .removePrefix("/sdcard/")
            .removePrefix("/sdcard")
            .trim('/')

        val lower = "/${relative.lowercase()}/"
        val cleanBreadcrumb = relative
            .replace(Regex("^Android/media/com\\.whatsapp/WhatsApp/Media/", RegexOption.IGNORE_CASE), "WhatsApp/")
            .replace(Regex("^Android/media/com\\.whatsapp/WhatsApp/", RegexOption.IGNORE_CASE), "WhatsApp/")
            .replace(Regex("^Android/media/org\\.telegram\\.messenger[^/]*/Telegram/", RegexOption.IGNORE_CASE), "Telegram/")
            .replace(Regex("^Android/media/org\\.telegram\\.messenger[^/]*/", RegexOption.IGNORE_CASE), "Telegram/")
            .split('/')
            .filter { it.isNotBlank() }
            .joinToString(" › ")
            .ifBlank { "Internal storage" }

        return when {
            lower.contains("/dcim/camera/") -> FriendlyLocation(
                title = "Camera",
                breadcrumb = cleanBreadcrumb,
                category = LocationCategory.CAMERA
            )
            lower.contains("screenshots") -> FriendlyLocation(
                title = "Screenshots",
                breadcrumb = cleanBreadcrumb,
                category = LocationCategory.SCREENSHOTS
            )
            lower.contains("whatsapp") -> {
                val isSent = lower.contains("/sent/")
                val kind = when {
                    lower.contains("video") -> "Videos"
                    lower.contains("image") -> "Images"
                    lower.contains("document") -> "Documents"
                    lower.contains("voice") || lower.contains("audio") -> "Audio"
                    else -> "Media"
                }
                FriendlyLocation(
                    title = if (isSent) "WhatsApp · Sent $kind" else "WhatsApp · $kind",
                    breadcrumb = cleanBreadcrumb,
                    category = LocationCategory.WHATSAPP
                )
            }
            lower.contains("telegram") -> {
                val sub = relative.substringAfterLast('/', "").takeIf { it.isNotBlank() && !it.equals("telegram", true) }
                FriendlyLocation(
                    title = if (sub != null) "Telegram · $sub" else "Telegram",
                    breadcrumb = cleanBreadcrumb,
                    category = LocationCategory.TELEGRAM
                )
            }
            lower.contains("/download/") || lower.contains("/downloads/") -> {
                val sub = relative.substringAfterLast('/', "").takeIf {
                    it.isNotBlank() && !it.equals("download", true) && !it.equals("downloads", true)
                }
                FriendlyLocation(
                    title = if (sub != null) "Downloads · $sub" else "Downloads",
                    breadcrumb = cleanBreadcrumb,
                    category = LocationCategory.DOWNLOADS
                )
            }
            lower.contains("instagram") -> FriendlyLocation("Instagram", cleanBreadcrumb, LocationCategory.SOCIAL)
            lower.contains("reddit") -> FriendlyLocation("Reddit", cleanBreadcrumb, LocationCategory.SOCIAL)
            lower.contains("tiktok") -> FriendlyLocation("TikTok", cleanBreadcrumb, LocationCategory.SOCIAL)
            lower.contains("messenger") -> FriendlyLocation("Messenger", cleanBreadcrumb, LocationCategory.SOCIAL)
            lower.contains("viber") -> FriendlyLocation("Viber", cleanBreadcrumb, LocationCategory.SOCIAL)
            lower.contains("snapchat") -> FriendlyLocation("Snapchat", cleanBreadcrumb, LocationCategory.SOCIAL)
            else -> {
                val segments = relative.split('/').filter { it.isNotBlank() }
                val title = when {
                    segments.size >= 2 && (segments[0].equals("DCIM", true) || segments[0].equals("Pictures", true) || segments[0].equals("Movies", true)) ->
                        segments.drop(1).joinToString(" › ")
                    segments.isNotEmpty() -> segments.last()
                    else -> "Internal storage"
                }
                FriendlyLocation(
                    title = title,
                    breadcrumb = cleanBreadcrumb,
                    category = LocationCategory.FOLDER
                )
            }
        }
    }
    fun itemCount(count: Int): String = if (count == 1) "1 item" else "$count items"

    fun formatBytes(bytes: Long): String {
        val b = abs(bytes)
        val sign = if (bytes < 0) "-" else ""
        return when {
            b >= 1_073_741_824L -> "%s%.1f GB".format(Locale.US, sign, b / 1_073_741_824.0)
            // From 100 MB on, a decimal only makes the number longer.
            b >= 104_857_600L -> "%s%.0f MB".format(Locale.US, sign, b / 1_048_576.0)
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

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Unknown date"
        return SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()).format(Date(millis))
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String {
        val ns = if (latitude >= 0.0) "N" else "S"
        val ew = if (longitude >= 0.0) "E" else "W"
        return String.format(Locale.US, "%.4f° %s, %.4f° %s", abs(latitude), ns, abs(longitude), ew)
    }

    fun formatDayMonth(millis: Long): String {
        if (millis <= 0L) return "Unknown"
        return SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis))
    }
}
