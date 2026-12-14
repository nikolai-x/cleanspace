package com.cleanspace.platform.compressor

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.abs

internal data class VideoCaptureLocation(
    val latitude: Float,
    val longitude: Float,
    val iso6709: String
) {
    // The standard MP4 location atom rounds decimal degrees to four places.
    fun matchesMp4Location(other: VideoCaptureLocation?): Boolean =
        other != null && abs(latitude - other.latitude) <= 0.00008f && abs(longitude - other.longitude) <= 0.00008f
}

private val recordingDateFormats = listOf("uuuuMMdd'T'HHmmss", "uuuu-MM-dd'T'HH:mm:ss").map { pattern ->
    DateTimeFormatterBuilder()
        .appendPattern(pattern)
        .appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true)
        .appendOffset("+HHMM", "Z")
        .toFormatter(Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
}

private val signedDegrees = """[+-][0-9]+(?:\.[0-9]+)?"""
private val locationTag = Regex("""($signedDegrees)($signedDegrees)(?:$signedDegrees)?/?""")

internal fun parseCaptureDate(value: String?): Long? {
    val date = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 64 } ?: return null
    val parsed = runCatching { OffsetDateTime.parse(date) }.getOrNull()
        ?: recordingDateFormats.firstNotNullOfOrNull { format ->
            runCatching { OffsetDateTime.parse(date, format) }.getOrNull()
        }
        ?: return null
    return runCatching { parsed.toInstant().toEpochMilli() }.getOrNull()?.takeIf { it > 0L }
}

internal fun parseCaptureLocation(value: String?): VideoCaptureLocation? {
    val tag = value?.trim()?.takeIf { it.length <= 96 } ?: return null
    val match = locationTag.matchEntire(tag) ?: return null
    val latitude = match.groupValues[1].toDoubleOrNull() ?: return null
    val longitude = match.groupValues[2].toDoubleOrNull() ?: return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return VideoCaptureLocation(latitude.toFloat(), longitude.toFloat(), tag.removeSuffix("/") + "/")
}
