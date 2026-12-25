package com.cleanspace.platform.settings

import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.SuggestedItem
import com.cleanspace.core.rules.AnalysisSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AnalysisCacheTest {
    @get:Rule val folder = TemporaryFolder()

    private fun video(id: String) = MediaItem(
        id = id, uri = "content://media/$id", path = "/DCIM/Camera/$id.mp4", displayName = "$id.mp4",
        mimeType = "video/mp4", type = MediaType.VIDEO, sizeBytes = 500_000_000L, dateModifiedMillis = 1L
    )

    private fun snapshot(vararg items: MediaItem) = AnalysisSnapshot(
        exactDuplicateGroups = emptyList(),
        largeVideos = items.map { SuggestedItem(it, CleanupCard.LARGE_VIDEOS, chips = listOf("Large")) },
        videoTakeGroups = emptyList(), notFromCameraItems = emptyList(), screenshotItems = emptyList(),
        probablyNotKeeperItems = emptyList(), bigSeriesGroups = emptyList(), similarSetGroups = emptyList(),
        fileItems = emptyList(), appUsageItems = emptyList(), monthSummaries = emptyList(),
        cardSummaries = emptyList(), skippedItemIds = emptySet()
    )

    @Test
    fun readsBackWhatWasSaved() {
        val cache = AnalysisCache(File(folder.root, "cache.json"))
        val a = video("a")
        val saved = CachedAnalysis(savedAtMillis = 5L, snapshot = snapshot(a), items = listOf(a), decisions = emptyList(), doneMonths = setOf("2026-01"))
        cache.write(saved)
        assertEquals(saved, cache.read())
    }

    @Test
    fun ignoresAMissingOrDamagedFile() {
        val file = File(folder.root, "cache.json")
        assertNull(AnalysisCache(file).read())
        file.writeText("{not json")
        assertNull(AnalysisCache(file).read())
    }

    @Test
    fun keepsOnlyTheItemsTheSuggestionsNeed() {
        val a = video("a")
        val b = video("b")
        assertEquals(listOf(a), AnalysisCache.referencedItems(snapshot(a), mapOf("a" to a, "b" to b)))
    }
}
