package com.cleanspace.platform.settings

import com.cleanspace.core.model.Decision
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.rules.AnalysisSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** What the start screen needs to appear at once, before the library is loaded and analyzed again. */
@Serializable
data class CachedAnalysis(
    val version: Int = AnalysisCache.FORMAT_VERSION,
    val savedAtMillis: Long,
    val snapshot: AnalysisSnapshot,
    /** Only the items the suggestions refer to; the full library follows from the database. */
    val items: List<MediaItem>,
    val decisions: List<Decision>,
    val doneMonths: Set<String>
)

/**
 * Keeps the last analysis on disk. Reading it is far quicker than loading and analyzing the whole
 * library, which is what made the app look empty for a while after every start.
 */
class AnalysisCache(private val file: File) {
    companion object {
        const val FORMAT_VERSION = 1

        /** Every item a snapshot points to, so lists and groups can show thumbnails and sizes. */
        fun referencedItems(snapshot: AnalysisSnapshot, itemsById: Map<String, MediaItem>): List<MediaItem> {
            val ids = LinkedHashSet<String>()
            with(snapshot) {
                listOf(largeVideos, notFromCameraItems, screenshotItems, probablyNotKeeperItems, fileItems)
                    .forEach { list -> list.forEach { ids += it.item.id } }
                listOf(exactDuplicateGroups, videoTakeGroups, bigSeriesGroups, similarSetGroups)
                    .forEach { groups -> groups.forEach { group -> group.members.forEach { ids += it.itemId } } }
            }
            return ids.mapNotNull { itemsById[it] }
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Null when there is no usable cache; a damaged or outdated file is simply ignored. */
    fun read(): CachedAnalysis? = runCatching {
        if (!file.exists()) return null
        json.decodeFromString<CachedAnalysis>(file.readText()).takeIf { it.version == FORMAT_VERSION }
    }.getOrNull()

    fun write(cached: CachedAnalysis) {
        runCatching {
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(json.encodeToString(CachedAnalysis.serializer(), cached))
            if (!temp.renameTo(file)) temp.delete()
        }
    }

    fun clear() {
        runCatching { file.delete() }
    }
}
