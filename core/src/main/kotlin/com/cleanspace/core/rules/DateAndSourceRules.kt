package com.cleanspace.core.rules

import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType

data class YearMonth(val year: Int, val month: Int) : Comparable<YearMonth> {
    override fun compareTo(other: YearMonth): Int {
        val y = year.compareTo(other.year)
        return if (y != 0) y else month.compareTo(other.month)
    }

    val key: String get() = "%04d-%02d".format(year, month)

    val monthName: String
        get() = when (month) {
            1 -> "January"
            2 -> "February"
            3 -> "March"
            4 -> "April"
            5 -> "May"
            6 -> "June"
            7 -> "July"
            8 -> "August"
            9 -> "September"
            10 -> "October"
            11 -> "November"
            12 -> "December"
            else -> "Month $month"
        }

    val label: String get() = "$monthName $year"
    val quarter: Int get() = ((month - 1) / 3) + 1
}

object DateAndSourceRules {
    private const val DAY_MS = 86_400_000L

    private val FILENAME_DATE_REGEX = Regex("""(?:^|[^0-9])(20\d{2}|19\d{2})[-_]?([01]\d)[-_]?([0-3]\d)(?:[^0-9]|$)""")

    val KNOWN_MESSENGER_PATH_MARKERS = listOf(
        "/whatsapp/",
        "/telegram/",
        "/viber/",
        "/signal/",
        "/messenger/"
    )

    /**
     * Date resolution priority (spec):
     * 1. Photo metadata date taken
     * 2. Date encoded in filename (e.g. IMG-20230512-WA0003, Screenshot_20240301-...)
     * 3. File's modified date
     */
    fun effectiveDateMillis(item: MediaItem): Long {
        if (item.dateTakenMillis != null && item.dateTakenMillis > 0L) {
            return item.dateTakenMillis
        }
        parseDateFromFilename(item.displayName)?.let { return it }
        return item.dateModifiedMillis
    }

    fun parseDateFromFilename(fileName: String): Long? {
        val match = FILENAME_DATE_REGEX.find(fileName) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (year !in 1990..2099 || month !in 1..12 || day !in 1..31) return null
        return utcDateToEpochMillis(year, month, day)
    }

    /**
     * Pure-Kotlin (KMP-safe) UTC civil date -> epoch millis (Howard Hinnant algorithm).
     */
    fun utcDateToEpochMillis(year: Int, month: Int, day: Int): Long {
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mAdj = month + if (month > 2) -3 else 9
        val doy = (153 * mAdj + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val daysSinceEpoch = era * 146097L + doe - 719468L
        return daysSinceEpoch * DAY_MS
    }

    /**
     * Pure-Kotlin (KMP-safe) epoch millis -> UTC YearMonth.
     */
    fun epochMillisToYearMonth(epochMillis: Long): YearMonth {
        val days = Math.floorDiv(epochMillis, DAY_MS)
        val z = days + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = (z - era * 146097L).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era.toInt() * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val m = mp + if (mp < 10) 3 else -9
        val year = y + if (m <= 2) 1 else 0
        return YearMonth(year, m)
    }

    fun isInCameraFolder(path: String): Boolean {
        val lower = path.replace('\\', '/').lowercase()
        return lower.contains("/dcim/camera/") || lower.endsWith("/dcim/camera")
    }

    fun isScreenshot(item: MediaItem): Boolean {
        val lower = item.path.replace('\\', '/').lowercase()
        return lower.contains("screenshots") || item.displayName.lowercase().startsWith("screenshot")
    }

    fun isWhatsAppSent(path: String): Boolean {
        val lower = path.replace('\\', '/').lowercase()
        return lower.contains("whatsapp") && lower.contains("/sent/")
    }

    fun isKnownMessengerFolder(path: String): Boolean {
        val lower = path.replace('\\', '/').lowercase()
        return KNOWN_MESSENGER_PATH_MARKERS.any { lower.contains(it) }
    }

    /**
     * Detects source label for "Not from your camera" card.
     * Prioritizes folder path first (WhatsApp, Telegram, Instagram, Downloads, Reddit),
     * and puts missing-EXIF items in a separate "Edited or saved images" subgroup.
     */
    fun detectNonCameraSource(item: MediaItem): String? {
        if (item.type == MediaType.FILE) return null
        if (isScreenshot(item)) return null

        val lower = item.path.replace('\\', '/').lowercase()
        return when {
            lower.contains("whatsapp") -> if (isWhatsAppSent(lower)) "WhatsApp Sent" else "WhatsApp"
            lower.contains("telegram") -> "Telegram"
            lower.contains("instagram") -> "Instagram"
            lower.contains("/download/") || lower.contains("/downloads/") -> "Downloads"
            lower.contains("reddit") -> "Reddit"
            lower.contains("messenger") || lower.contains("viber") -> "Messengers"
            item.source.isNotBlank() && item.source != "Camera" -> item.source
            item.type == MediaType.PHOTO &&
                item.cameraMake.isNullOrBlank() &&
                item.cameraModel.isNullOrBlank() &&
                !isInCameraFolder(lower) -> "Edited or saved images"
            else -> null
        }
    }

    fun isRecentExcluded(item: MediaItem, nowMillis: Long, recentDays: Long): Boolean {
        if (recentDays <= 0L) return false
        val cutoff = nowMillis - (recentDays * DAY_MS)
        return effectiveDateMillis(item) > cutoff
    }

    fun hammingDistance64(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
