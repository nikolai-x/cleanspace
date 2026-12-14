package com.cleanspace.core

import com.cleanspace.core.config.ThresholdsConfig
import com.cleanspace.core.model.Decision
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.Sensitivity
import com.cleanspace.core.ports.FileVerification
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.DetectionEngine
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.safety.SafetyEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable
private data class SharedCaseSuite(
    val version: Int,
    val nowMillis: Long,
    val description: String,
    val cases: List<SharedCase>
)

@Serializable
private data class SharedCase(
    val name: String,
    val items: List<MediaItem>,
    val expectedDuplicateGroups: Int? = null,
    val expectedKeptId: String? = null,
    val expectedSimilarGroups: Int? = null,
    val expectedBestId: String? = null,
    val expectedPreSelectedIds: List<String>? = null,
    val expectedProbablyNotKeepers: Int? = null,
    val expectedChipsContain: List<String>? = null
)

class CoreRulesAndSafetyTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val nowMillis = 1_733_140_800_000L // 2024-12-02 UTC

    @Test
    fun sharedJsonCasesPass() {
        val stream = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("cases/shared_cases.json")
        ) { "Missing cases/shared_cases.json" }
        val suite = json.decodeFromString<SharedCaseSuite>(stream.bufferedReader().readText())

        for (tc in suite.cases) {
            val snap = DetectionEngine.analyzeLibrary(
                allItems = tc.items,
                decisions = emptyMap(),
                doneMonths = emptySet(),
                appUsage = emptyList(),
                sensitivity = Sensitivity.BROAD,
                isFullFlavor = true,
                nowMillis = suite.nowMillis
            )

            tc.expectedDuplicateGroups?.let { expected ->
                assertEquals(tc.name, expected, snap.exactDuplicateGroups.size)
                val group = snap.exactDuplicateGroups.first()
                tc.expectedKeptId?.let { keptId ->
                    assertEquals(tc.name, keptId, group.members.first { it.suggestedKeep }.itemId)
                }
                tc.expectedPreSelectedIds?.let { preIds ->
                    assertEquals(
                        tc.name,
                        preIds.toSet(),
                        group.members.filter { it.preSelectedRemove }.map { it.itemId }.toSet()
                    )
                }
            }

            tc.expectedSimilarGroups?.let { expected ->
                assertEquals(tc.name, expected, snap.similarSetGroups.size)
                val group = snap.similarSetGroups.first()
                tc.expectedBestId?.let { bestId ->
                    assertEquals(tc.name, bestId, group.members.first { it.suggestedKeep }.itemId)
                }
                tc.expectedPreSelectedIds?.let { preIds ->
                    assertEquals(
                        tc.name,
                        preIds.toSet(),
                        group.members.filter { it.preSelectedRemove }.map { it.itemId }.toSet()
                    )
                }
            }

            tc.expectedProbablyNotKeepers?.let { expected ->
                assertEquals(tc.name, expected, snap.probablyNotKeeperItems.size)
                val chips = snap.probablyNotKeeperItems.first().chips
                tc.expectedChipsContain?.forEach { expectedChip ->
                    assertTrue("${tc.name}: missing chip $expectedChip in $chips", expectedChip in chips)
                }
            }
        }
    }

    @Test
    fun safetyRule2_neverDeleteLastCopyInGroup() {
        val itemA = photo("a", "/storage/emulated/0/DCIM/Camera/a.jpg", sha256 = "same")
        val itemB = photo("b", "/storage/emulated/0/Download/a.jpg", sha256 = "same")
        val groups = DetectionEngine.detectExactDuplicates(listOf(itemA, itemB), emptyMap())
        val group = groups.single()

        // Confirm MUST be disabled if every item is set to Remove
        assertFalse(SafetyEngine.canConfirmSet(group, setOf("a", "b")))
        assertTrue(SafetyEngine.canConfirmSet(group, setOf("b")))

        // Even if caller forces both into verifyBeforeTrash, SafetyEngine rescues the keeper
        val verifications = mapOf(
            "a" to FileVerification("a", true, itemA.sizeBytes, itemA.dateModifiedMillis),
            "b" to FileVerification("b", true, itemB.sizeBytes, itemB.dateModifiedMillis)
        )
        val plan = SafetyEngine.verifyBeforeTrash(listOf(itemA, itemB), emptyMap(), groups, verifications)
        assertEquals(listOf("b"), plan.approvedToTrash.map { it.id })
        assertEquals(1, plan.skipped.size)
        assertEquals("a", plan.skipped.first().itemId)
    }

    @Test
    fun safetyRule3_recheckModifiedOrMissingKeptMateBlocksAction() {
        val kept = photo("kept", "/storage/emulated/0/DCIM/Camera/k.jpg", sha256 = "dup1")
        val extra = photo("extra", "/storage/emulated/0/Download/k.jpg", sha256 = "dup1")
        val groups = DetectionEngine.detectExactDuplicates(listOf(kept, extra), emptyMap())

        // Case A: extra changed size since review -> skipped
        val modifiedPlan = SafetyEngine.verifyBeforeTrash(
            requestedRemovals = listOf(extra),
            decisions = emptyMap(),
            groups = groups,
            verifications = mapOf(
                "kept" to FileVerification("kept", true, kept.sizeBytes, kept.dateModifiedMillis),
                "extra" to FileVerification("extra", true, extra.sizeBytes + 10, extra.dateModifiedMillis)
            )
        )
        assertTrue(modifiedPlan.approvedToTrash.isEmpty())
        assertEquals("File changed since review", modifiedPlan.skipped.single().reason)

        // Case B: kept copy disappeared on disk -> extra MUST be skipped
        val missingKeptPlan = SafetyEngine.verifyBeforeTrash(
            requestedRemovals = listOf(extra),
            decisions = emptyMap(),
            groups = groups,
            verifications = mapOf(
                "kept" to FileVerification("kept", false, 0L, 0L),
                "extra" to FileVerification("extra", true, extra.sizeBytes, extra.dateModifiedMillis)
            )
        )
        assertTrue(missingKeptPlan.approvedToTrash.isEmpty())
        assertTrue(missingKeptPlan.skipped.single().reason.contains("Kept copy"))
    }

    @Test
    fun safetyRule4_favoritesAndProtectedNeverSuggestedAndFailClosed() {
        val fav = photo("fav", "/storage/emulated/0/DCIM/Camera/fav.jpg", isFavorite = true, meanBrightness = 5.0)
        val prot = photo("prot", "/storage/emulated/0/DCIM/Camera/prot.jpg", meanBrightness = 5.0)
        val failed = photo("fail", "/storage/emulated/0/Download/fail.jpg", sha256 = "h1", analysisFailed = true)
        val good = photo("good", "/storage/emulated/0/DCIM/Camera/good.jpg", sha256 = "h1")

        val decisions = mapOf(
            "prot" to Decision("prot", DecisionState.PROTECTED, nowMillis, prot.sizeBytes, prot.dateModifiedMillis)
        )

        val snap = DetectionEngine.analyzeLibrary(
            allItems = listOf(fav, prot, failed, good),
            decisions = decisions,
            doneMonths = emptySet(),
            appUsage = emptyList(),
            nowMillis = nowMillis
        )

        assertTrue(snap.probablyNotKeeperItems.isEmpty())
        val dupGroup = snap.exactDuplicateGroups.single()
        val failedMember = dupGroup.members.first { it.itemId == "fail" }
        assertFalse("Fail-closed: failed analysis must never pre-select", failedMember.preSelectedRemove)
    }

    @Test
    fun recentItemsExcludedExceptExactDuplicates() {
        val recentMillis = nowMillis - (24L * 3600_000L) // 1 day ago (< 3 days)
        val recentShot = photo(
            id = "recent_shot",
            path = "/storage/emulated/0/Pictures/Screenshots/Screenshot_20241201.png",
            dateTakenMillis = recentMillis,
            dateModifiedMillis = recentMillis
        )
        val recentDup1 = photo(
            id = "rdup1",
            path = "/storage/emulated/0/DCIM/Camera/a.jpg",
            dateTakenMillis = recentMillis,
            dateModifiedMillis = recentMillis,
            sha256 = "recent_dup"
        )
        val recentDup2 = photo(
            id = "rdup2",
            path = "/storage/emulated/0/Download/a.jpg",
            dateTakenMillis = recentMillis,
            dateModifiedMillis = recentMillis,
            sha256 = "recent_dup"
        )

        val snap = DetectionEngine.analyzeLibrary(
            allItems = listOf(recentShot, recentDup1, recentDup2),
            decisions = emptyMap(),
            doneMonths = emptySet(),
            appUsage = emptyList(),
            nowMillis = nowMillis
        )

        assertTrue("Recent screenshot must be excluded", snap.screenshotItems.isEmpty())
        assertEquals("Recent exact duplicate must still appear", 1, snap.exactDuplicateGroups.size)
    }

    @Test
    fun filenameDateFallbackAndWhatsappOriginalChip() {
        val waSent = photo(
            id = "wa_sent",
            path = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/IMG-20230512-WA0003.jpg",
            displayName = "IMG-20230512-WA0003.jpg",
            dateTakenMillis = null,
            dateModifiedMillis = 1_700_000_000_000L,
            dHash = 999999L
        )
        val camOrig = photo(
            id = "cam_orig",
            path = "/storage/emulated/0/DCIM/Camera/IMG_20230512.jpg",
            dHash = 999998L
        )

        val ym = DateAndSourceRules.epochMillisToYearMonth(DateAndSourceRules.effectiveDateMillis(waSent))
        assertEquals(2023, ym.year)
        assertEquals(5, ym.month)

        val detected = DetectionEngine.detectNotFromCamera(
            eligibleItems = listOf(waSent, camOrig),
            cameraPhotos = listOf(camOrig),
            t = ThresholdsConfig.BROAD
        )
        assertEquals(1, detected.size)
        assertTrue("Original in Camera" in detected.single().chips)
        assertFalse("WhatsApp Sent starts unchecked per spec", detected.single().preSelectedRemove)
    }

    @Test
    fun videoCompressionEstimator_4kVsAlreadyCompact() {
        val mb = 1024L * 1024L
        // 60s 4K 60fps clip = 350 MB (~46.7 Mbps)
        val clip4k = MediaItem(
            id = "v4k",
            uri = "content://media/v4k",
            path = "/storage/emulated/0/DCIM/Camera/v4k.mp4",
            displayName = "v4k.mp4",
            mimeType = "video/mp4",
            type = MediaType.VIDEO,
            sizeBytes = 350L * mb,
            dateModifiedMillis = nowMillis,
            width = 3840,
            height = 2160,
            durationMillis = 60_000L
        )
        assertEquals(ShrinkTarget.P1080, VideoCompressionEstimator.recommendedTarget(clip4k))
        val est1080 = VideoCompressionEstimator.estimate(clip4k, ShrinkTarget.P1080)
        val est720 = VideoCompressionEstimator.estimate(clip4k, ShrinkTarget.P720)
        val est480 = VideoCompressionEstimator.estimate(clip4k, ShrinkTarget.P480)
        assertTrue("4K -> 1080p should save > 70%", est1080.estimatedSavedPercent >= 70)
        assertTrue("720p should save more than 1080p", est720.estimatedSavedBytes > est1080.estimatedSavedBytes)
        assertTrue("480p should save more than 720p", est480.estimatedSavedBytes > est720.estimatedSavedBytes)
        assertTrue(est1080.likelyWorthwhile)

        // Already-compressed 60s WhatsApp 720p clip = 8 MB (~1.07 Mbps)
        val compactClip = clip4k.copy(
            id = "vsmall",
            sizeBytes = 8L * mb,
            width = 1280,
            height = 720
        )
        val estCompact1080 = VideoCompressionEstimator.estimate(compactClip, ShrinkTarget.P1080)
        val estCompact480 = VideoCompressionEstimator.estimate(compactClip, ShrinkTarget.P480)
        assertFalse("Already compact 720p should not claim 1080p saves space", estCompact1080.likelyWorthwhile)
        assertFalse("Already compact 8 MB clip should not claim 480p saves >=15%", estCompact480.likelyWorthwhile)

        val portrait = compactClip.copy(width = 1080, height = 1920)
        assertEquals(ShrinkTarget.P1080, VideoCompressionEstimator.recommendedTarget(portrait))
        assertEquals(720, VideoCompressionEstimator.outputShortSide(compactClip, ShrinkTarget.P1080))
        assertEquals(
            VideoCompressionEstimator.targetVideoBitrate(clip4k, ShrinkTarget.P1080),
            VideoCompressionEstimator.targetVideoBitrate(portrait, ShrinkTarget.P1080)
        )
        assertTrue(
            VideoCompressionEstimator.targetVideoBitrate(portrait, ShrinkTarget.P1080, 60.0) >
                VideoCompressionEstimator.targetVideoBitrate(portrait, ShrinkTarget.P1080, 30.0)
        )
        assertTrue(VideoCompressionEstimator.estimateAllTargets(clip4k).any { it.target == ShrinkTarget.P1440 })
        assertFalse(VideoCompressionEstimator.estimateAllTargets(portrait).any { it.target == ShrinkTarget.P1440 })

        assertEquals(2160, VideoCompressionEstimator.outputShortSide(clip4k, ShrinkTarget.ORIGINAL))
        assertTrue(
            VideoCompressionEstimator.estimateAllTargets(clip4k, fps = 60.0)
                .first { it.target == ShrinkTarget.P1080 }.estimatedOutputBytes > est1080.estimatedOutputBytes
        )
        assertTrue(VideoCompressionEstimator.estimateAllTargets(clip4k).any { it.target == ShrinkTarget.ORIGINAL })
        assertFalse(VideoCompressionEstimator.estimateAllTargets(portrait).any { it.target == ShrinkTarget.ORIGINAL })

        val summary = VideoCompressionEstimator.estimateLibrarySavings(listOf(clip4k, compactClip))
        assertEquals(1, summary.shrinkableVideoCount)
        assertEquals(est1080.estimatedSavedBytes, summary.totalEstimatedSavedBytes)
    }

    @Test
    fun largeCameraLibraryMatchesTheSameWhatsAppHashesAsLinearSearch() {
        val random = kotlin.random.Random(42)
        val camera = List(3_000) { index ->
            photo("camera-$index", "/storage/emulated/0/DCIM/Camera/$index.jpg").copy(dHash = random.nextLong())
        }
        val threshold = ThresholdsConfig.forSensitivity(Sensitivity.BROAD)
        val queries = List(96) { index ->
            val hash = if (index % 2 == 0) {
                val flips = index % 17
                camera[index].dHash!! xor ((1L shl flips) - 1)
            } else random.nextLong()
            photo("sent-$index", "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/$index.jpg").copy(dHash = hash)
        }
        val indexedMatches = DetectionEngine.detectNotFromCamera(queries, camera, threshold)
            .filter { "Original in Camera" in it.chips }
            .map { it.item.id }.toSet()
        val expected = queries.filter { candidate ->
            camera.any {
                java.lang.Long.bitCount(candidate.dHash!! xor it.dHash!!) <= threshold.nearIdenticalMaxDHashDistance
            }
        }.map { it.id }.toSet()
        assertTrue(expected.isNotEmpty() && expected.size < queries.size)
        assertEquals(expected, indexedMatches)
    }

    @Test
    fun crossFolderIdenticalPhotosAreProtectedWhenCrossFolderDuplicatesDisabled() {
        val inCamera = photo(
            id = "cam",
            path = "/storage/emulated/0/DCIM/Camera/IMG_100.jpg",
            sha256 = "same_bytes",
            dHash = 123456L
        )
        val inAlbum = photo(
            id = "album",
            path = "/storage/emulated/0/Pictures/Vacation/IMG_100.jpg",
            sha256 = "same_bytes",
            dHash = 123456L
        )
        val sameFolderDup = photo(
            id = "cam_copy",
            path = "/storage/emulated/0/DCIM/Camera/IMG_100 (1).jpg",
            sha256 = "same_bytes",
            dHash = 123456L
        )

        val snap = DetectionEngine.analyzeLibrary(
            allItems = listOf(inCamera, inAlbum, sameFolderDup),
            decisions = emptyMap(),
            doneMonths = emptySet(),
            appUsage = emptyList(),
            includeCrossFolderDuplicates = false,
            nowMillis = nowMillis
        )

        // Only the two copies inside DCIM/Camera are grouped; the copy in Pictures/Vacation is untouched
        assertEquals(1, snap.exactDuplicateGroups.size)
        val dupMemberIds = snap.exactDuplicateGroups.single().members.map { it.itemId }.toSet()
        assertEquals(setOf("cam", "cam_copy"), dupMemberIds)

        // Pictures/Vacation copy is also never paired into Similar Sets with DCIM/Camera
        val similarIds = snap.similarSetGroups.flatMap { g -> g.members.map { it.itemId } }.toSet()
        assertFalse("album" in similarIds)
    }

    @Test
    fun multiFrameSimilarVideosMatchesMidFramesAndRespectsFolderBoundary() {
        val baseTime = 1_704_888_000_000L
        val vid1 = MediaItem(
            id = "v1",
            uri = "content://media/v1",
            path = "/storage/emulated/0/DCIM/Camera/VID_1.mp4",
            displayName = "VID_1.mp4",
            mimeType = "video/mp4",
            type = MediaType.VIDEO,
            sizeBytes = 90_000_000L,
            dateTakenMillis = baseTime,
            dateModifiedMillis = baseTime,
            width = 1920,
            height = 1080,
            durationMillis = 20_000L,
            dHash = 0x0F0F0F0F0F0F0F0FL, // Different opening frame
            videoMidDHash = 0x123456789ABCDEF0L, // Same mid-scene!
            videoEndDHash = 0x1111111111111111L,
            videoIsShaky = true
        )
        val vid2 = MediaItem(
            id = "v2",
            uri = "content://media/v2",
            path = "/storage/emulated/0/DCIM/Camera/VID_2.mp4",
            displayName = "VID_2.mp4",
            mimeType = "video/mp4",
            type = MediaType.VIDEO,
            sizeBytes = 110_000_000L,
            dateTakenMillis = baseTime + 20 * 60_000L, // 20 min later (within 30-min session)
            dateModifiedMillis = baseTime + 20 * 60_000L,
            width = 3840,
            height = 2160,
            durationMillis = 25_000L,
            dHash = -1L, // Completely different opening frame
            videoMidDHash = 0x123456789ABCDEF3L, // Hamming distance 2 from vid1 midHash!
            videoEndDHash = 0x2222222222222222L,
            videoIsShaky = false
        )
        val vidOtherFolder = vid2.copy(
            id = "v_other",
            path = "/storage/emulated/0/Movies/Saved/VID_2.mp4"
        )

        val snap = DetectionEngine.analyzeLibrary(
            allItems = listOf(vid1, vid2, vidOtherFolder),
            decisions = emptyMap(),
            doneMonths = emptySet(),
            appUsage = emptyList(),
            includeCrossFolderDuplicates = false,
            nowMillis = nowMillis
        )

        assertEquals(1, snap.videoTakeGroups.size)
        val group = snap.videoTakeGroups.single()
        assertEquals(setOf("v1", "v2"), group.members.map { it.itemId }.toSet())
        // Clean 4K non-shaky take should be ranked #1 (suggestedKeep)
        assertEquals("v2", group.members.first { it.suggestedKeep }.itemId)
    }

    private fun photo(
        id: String,
        path: String,
        displayName: String = path.substringAfterLast('/'),
        sizeBytes: Long = 3_000_000L,
        dateTakenMillis: Long? = 1_704_888_000_000L,
        dateModifiedMillis: Long = 1_704_888_000_000L,
        sha256: String? = null,
        dHash: Long? = null,
        sharpness: Double? = 200.0,
        meanBrightness: Double? = 128.0,
        isFavorite: Boolean = false,
        analysisFailed: Boolean = false
    ) = MediaItem(
        id = id,
        uri = "content://media/$id",
        path = path,
        displayName = displayName,
        mimeType = "image/jpeg",
        type = MediaType.PHOTO,
        sizeBytes = sizeBytes,
        dateTakenMillis = dateTakenMillis,
        dateModifiedMillis = dateModifiedMillis,
        width = 4000,
        height = 3000,
        fullSha256 = sha256,
        dHash = dHash,
        sharpness = sharpness,
        meanBrightness = meanBrightness,
        isFavorite = isFavorite,
        analysisFailed = analysisFailed
    )
}
