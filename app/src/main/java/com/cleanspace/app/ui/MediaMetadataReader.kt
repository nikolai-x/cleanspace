package com.cleanspace.app.ui

import android.content.Context
import android.location.Geocoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.DateAndSourceRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale

data class ViewerMetadata(
    val dateMillis: Long,
    val folderTitle: String,
    val folderBreadcrumb: String,
    val gpsLabel: String? = null,
    val cameraLabel: String? = null,
    val resolutionLabel: String? = null
)

/**
 * Lightweight, strictly offline metadata reader for photos & videos shown in viewers.
 * Extracts capture date, GPS coordinates, and camera make/model from EXIF / MP4 containers
 * with an in-memory LRU cache so swiping between items stays instant.
 */
object MediaMetadataReader {
    private val cache = object : LruCache<String, ViewerMetadata>(96) {}
    private val iso6709Regex = Regex("""([+-][0-9]+(?:\.[0-9]+)?)([+-][0-9]+(?:\.[0-9]+)?)(?:[+-][0-9]+(?:\.[0-9]+)?)?/?""")
    private val videoDateFormats = listOf("uuuuMMdd'T'HHmmss", "uuuu-MM-dd'T'HH:mm:ss").map { pattern ->
        DateTimeFormatterBuilder()
            .appendPattern(pattern)
            .appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true)
            .appendOffset("+HHMM", "Z")
            .toFormatter(Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT)
    }

    fun initialFor(item: MediaItem): ViewerMetadata {
        val loc = Formatters.friendlyLocation(item.folderPath)
        val cam = listOfNotNull(
            item.cameraMake?.takeIf { it.isNotBlank() },
            item.cameraModel?.takeIf { it.isNotBlank() }
        ).distinct().joinToString(" ").takeIf { it.isNotBlank() }
        val res = if (item.width > 0 && item.height > 0) "${item.width}×${item.height}" else null
        return ViewerMetadata(
            dateMillis = DateAndSourceRules.effectiveDateMillis(item),
            folderTitle = loc.title,
            folderBreadcrumb = loc.breadcrumb,
            gpsLabel = null,
            cameraLabel = cam,
            resolutionLabel = res
        )
    }

    suspend fun read(context: Context, item: MediaItem): ViewerMetadata {
        val key = "${item.id}_${item.sizeBytes}_${item.dateModifiedMillis}"
        synchronized(cache) { cache.get(key) }?.let { return it }

        val base = initialFor(item)
        val enriched = withContext(Dispatchers.IO) {
            when (item.type) {
                MediaType.PHOTO -> readPhotoMetadata(context, item, base)
                MediaType.VIDEO -> readVideoMetadata(context, item.uri, item.path, base)
                MediaType.FILE -> base
            }
        }
        synchronized(cache) { cache.put(key, enriched) }
        return enriched
    }

    suspend fun readVideoUri(context: Context, uriString: String): ViewerMetadata {
        synchronized(cache) { cache.get("uri_$uriString") }?.let { return it }
        val base = ViewerMetadata(
            dateMillis = 0L,
            folderTitle = "",
            folderBreadcrumb = ""
        )
        val enriched = withContext(Dispatchers.IO) {
            readVideoMetadata(context, uriString, "", base)
        }
        synchronized(cache) { cache.put("uri_$uriString", enriched) }
        return enriched
    }

    private fun readPhotoMetadata(
        context: Context,
        item: MediaItem,
        base: ViewerMetadata
    ): ViewerMetadata = runCatching {
        val exif = openPhotoExif(context, item) ?: return@runCatching base
        val latLong = exif.latLong
        val gps = if (latLong != null && latLong.size >= 2 &&
            latLong[0] in -90.0..90.0 && latLong[1] in -180.0..180.0 &&
            !(latLong[0] == 0.0 && latLong[1] == 0.0)
        ) {
            placeLabel(context, latLong[0], latLong[1])
        } else null

        val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotBlank() }
        val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotBlank() }
        val camera = when {
            make != null && model != null && model.startsWith(make, ignoreCase = true) -> model
            make != null && model != null -> "$make $model"
            else -> model ?: make ?: base.cameraLabel
        }
        val exifDate = exif.dateTimeOriginal?.takeIf { it > 0L } ?: exif.dateTime?.takeIf { it > 0L }
        val bestDate = if (base.dateMillis > 0L) base.dateMillis else (exifDate ?: 0L)
        base.copy(
            dateMillis = bestDate,
            gpsLabel = gps,
            cameraLabel = camera
        )
    }.getOrDefault(base)

    private fun openPhotoExif(context: Context, item: MediaItem): ExifInterface? {
        val file = item.path.takeIf { it.isNotBlank() }?.let { File(it) }
        if (file != null && file.exists() && file.canRead()) {
            runCatching { return ExifInterface(file.absolutePath) }
        }
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull() ?: return null
        val originalUri = if (uri.scheme == "content") {
            runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
        } else uri
        return runCatching {
            context.contentResolver.openInputStream(originalUri)?.use { ExifInterface(it) }
        }.getOrNull() ?: runCatching {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
        }.getOrNull()
    }

    private fun readVideoMetadata(
        context: Context,
        uriString: String,
        path: String,
        base: ViewerMetadata
    ): ViewerMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            val file = path.takeIf { it.isNotBlank() }?.let { File(it) }
            val openedDirect = file != null && file.exists() && file.canRead() &&
                runCatching { retriever.setDataSource(file.absolutePath) }.isSuccess
            if (!openedDirect) {
                val uri = Uri.parse(uriString)
                if (uri.scheme == "content") {
                    val originalUri = runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
                    val okOrig = runCatching { retriever.setDataSource(context, originalUri) }.isSuccess
                    if (!okOrig) retriever.setDataSource(context, uri)
                } else {
                    retriever.setDataSource(uri.path ?: path)
                }
            }

            val rawLoc = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)?.trim()
            val gps = rawLoc?.let { parseIso6709(context, it) }
            val rawDate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.trim()
            val parsedDate = parseVideoDate(rawDate)
            val bestDate = when {
                parsedDate != null && parsedDate > 0L -> parsedDate
                base.dateMillis > 0L -> base.dateMillis
                else -> 0L
            }
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val res = if (w > 0 && h > 0) "${w}×${h}" else base.resolutionLabel

            base.copy(
                dateMillis = bestDate,
                gpsLabel = gps,
                resolutionLabel = res
            )
        } catch (_: Throwable) {
            base
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun parseIso6709(context: Context, tag: String): String? {
        val match = iso6709Regex.matchEntire(tag) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        if (lat == 0.0 && lon == 0.0) return null
        return placeLabel(context, lat, lon)
    }

    private val placeCache = LruCache<String, String>(64)

    /**
     * Turns coordinates into a readable place ("Zurich, Switzerland") using Android's built-in Geocoder.
     * The lookup is done by the system's geocoder service, not by this app (which has no network permission);
     * if it is unavailable or offline we fall back to plain coordinates.
     */
    @Suppress("DEPRECATION")
    private fun placeLabel(context: Context, lat: Double, lon: Double): String {
        val key = String.format(Locale.US, "%.3f,%.3f", lat, lon)
        synchronized(placeCache) { placeCache.get(key) }?.let { return it }
        val place = runCatching {
            if (!Geocoder.isPresent()) return@runCatching null
            val address = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                ?: return@runCatching null
            val city = address.locality ?: address.subAdminArea ?: address.adminArea
            val parts = listOfNotNull(
                address.subLocality?.takeIf { city != null && !it.equals(city, true) && address.locality == null },
                city,
                address.countryName
            ).distinct()
            parts.joinToString(", ").takeIf { it.isNotBlank() }
        }.getOrNull()
        if (place != null) synchronized(placeCache) { placeCache.put(key, place) }
        return place ?: Formatters.formatCoordinates(lat, lon)
    }

    private fun parseVideoDate(value: String?): Long? {
        val date = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 64 } ?: return null
        val parsed = runCatching { OffsetDateTime.parse(date) }.getOrNull()
            ?: videoDateFormats.firstNotNullOfOrNull { fmt ->
                runCatching { OffsetDateTime.parse(date, fmt) }.getOrNull()
            }
            ?: return null
        return runCatching { parsed.toInstant().toEpochMilli() }.getOrNull()?.takeIf { it > 0L }
    }
}
