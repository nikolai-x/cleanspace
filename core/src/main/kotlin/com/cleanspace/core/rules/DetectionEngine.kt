package com.cleanspace.core.rules

import com.cleanspace.core.config.DetectionThresholds
import com.cleanspace.core.config.ThresholdsConfig
import com.cleanspace.core.model.AppUsageInfo
import com.cleanspace.core.model.CardSummary
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.Decision
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.GroupKind
import com.cleanspace.core.model.GroupMember
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.Moment
import com.cleanspace.core.model.MonthSummary
import com.cleanspace.core.model.Sensitivity
import com.cleanspace.core.model.SuggestedItem
import com.cleanspace.core.safety.SafetyEngine
import kotlin.math.abs
import kotlinx.serialization.Serializable

@Serializable
data class AnalysisSnapshot(
    val exactDuplicateGroups: List<ItemGroup>,
    val largeVideos: List<SuggestedItem>,
    val videoTakeGroups: List<ItemGroup>,
    val notFromCameraItems: List<SuggestedItem>,
    val screenshotItems: List<SuggestedItem>,
    val probablyNotKeeperItems: List<SuggestedItem>,
    val bigSeriesGroups: List<ItemGroup>,
    val similarSetGroups: List<ItemGroup>,
    val fileItems: List<SuggestedItem>,
    val appUsageItems: List<AppUsageInfo>,
    val monthSummaries: List<MonthSummary>,
    val cardSummaries: List<CardSummary>,
    val skippedItemIds: Set<String>
)

/**
 * Pure-Kotlin CleanSpace detection, grouping, and progress engine.
 * Every rule and threshold lives here once so Android and iOS share identical behavior.
 */
object DetectionEngine {
    private const val DAY_MS = 86_400_000L
    private const val MB = 1024L * 1024L

    fun analyzeLibrary(
        allItems: List<MediaItem>,
        decisions: Map<String, Decision>,
        doneMonths: Set<String>,
        appUsage: List<AppUsageInfo>,
        sensitivity: Sensitivity = Sensitivity.BROAD,
        isFullFlavor: Boolean = true,
        includeHiddenFolders: Boolean = false,
        includeCrossFolderDuplicates: Boolean = true,
        nowMillis: Long,
        onlyNewSinceMillis: Long? = null
    ): AnalysisSnapshot {
        val t = ThresholdsConfig.forSensitivity(sensitivity)

        // Filter hidden (.nomedia) folders except known messenger folders unless enabled
        val visibleItems = allItems.filter { item ->
            if (item.isTrashed) return@filter false
            if (item.isInHiddenFolder && !includeHiddenFolders && !DateAndSourceRules.isKnownMessengerFolder(item.path)) {
                return@filter false
            }
            if (!isFullFlavor && (!item.isMediaStoreIndexed || item.type == MediaType.FILE)) {
                return@filter false
            }
            if (onlyNewSinceMillis != null && DateAndSourceRules.effectiveDateMillis(item) <= onlyNewSinceMillis) {
                return@filter false
            }
            true
        }

        val skippedIds = decisions.values
            .filter { it.state == DecisionState.SKIPPED }
            .map { it.itemId }
            .toSet()

        // 1. Exact duplicates (NEVER excluded by 3-day recency rule per spec)
        val duplicateGroups = detectExactDuplicates(
            items = visibleItems,
            decisions = decisions,
            includeCrossFolderDuplicates = includeCrossFolderDuplicates
        )

        // Non-duplicate suggestions exclude items from the last 3 days
        val nonRecentEligible = visibleItems.filter { item ->
            SafetyEngine.isEligibleForSuggestion(item, decisions[item.id]) &&
                !DateAndSourceRules.isRecentExcluded(item, nowMillis, t.recentExcludeDays)
        }

        // 2. Large videos + similar videos / multiple takes
        val (largeVideos, videoTakeGroups) = detectLargeVideosAndTakes(
            eligibleItems = nonRecentEligible,
            t = t,
            includeCrossFolderDuplicates = includeCrossFolderDuplicates
        )

        // 3. Biggest apps (full flavor only)
        val rankedApps = if (isFullFlavor) classifyApps(appUsage, nowMillis, t) else emptyList()

        // 4. Not from your camera (with WhatsApp Sent "Original in Camera" check)
        val cameraPhotos = visibleItems.filter {
            it.type == MediaType.PHOTO && DateAndSourceRules.isInCameraFolder(it.path) && it.dHash != null
        }
        val notFromCamera = detectNotFromCamera(nonRecentEligible, cameraPhotos, t)

        // 5. Screenshots (oldest first)
        val screenshots = detectScreenshots(nonRecentEligible)

        // 7. Similar sets (needed before Probably Not Keepers for relative sharpness & big series)
        val similarSets = detectSimilarSets(
            eligibleItems = nonRecentEligible,
            decisions = decisions,
            t = t,
            includeCrossFolderDuplicates = includeCrossFolderDuplicates
        )

        // 6. Probably not keepers (1 strong or 2 weak reasons + "Only photo from this moment")
        val (probablyNotKeepers, bigSeriesGroups) = detectProbablyNotKeepers(
            eligibleItems = nonRecentEligible,
            allVisibleItems = visibleItems,
            similarSets = similarSets,
            thresholds = t
        )

        // 9. Files (full flavor only)
        val fileItems = if (isFullFlavor) detectFiles(nonRecentEligible, nowMillis, t) else emptyList()

        // Deep pass by month
        val monthSummaries = buildMonthSummaries(visibleItems, decisions, doneMonths, t)

        // Card summaries in guided-path order (only active cards for this flavor/milestone)
        val cardSummaries = buildCardSummaries(
            isFullFlavor = isFullFlavor,
            duplicateGroups = duplicateGroups,
            largeVideos = largeVideos,
            videoTakeGroups = videoTakeGroups,
            rankedApps = rankedApps,
            notFromCamera = notFromCamera,
            screenshots = screenshots,
            probablyNotKeepers = probablyNotKeepers,
            similarSets = similarSets,
            fileItems = fileItems
        )

        return AnalysisSnapshot(
            exactDuplicateGroups = duplicateGroups,
            largeVideos = largeVideos,
            videoTakeGroups = videoTakeGroups,
            notFromCameraItems = notFromCamera,
            screenshotItems = screenshots,
            probablyNotKeeperItems = probablyNotKeepers,
            bigSeriesGroups = bigSeriesGroups,
            similarSetGroups = similarSets,
            fileItems = fileItems,
            appUsageItems = rankedApps,
            monthSummaries = monthSummaries,
            cardSummaries = cardSummaries,
            skippedItemIds = skippedIds
        )
    }

    /**
     * Card 1: Exact duplicates.
     * Byte-identical files (same size -> same partial hash -> same full SHA-256).
     * Keeps copy in Camera, otherwise oldest. Pre-selects all extras (except protected/favorite).
     */
    fun detectExactDuplicates(
        items: List<MediaItem>,
        decisions: Map<String, Decision>,
        includeCrossFolderDuplicates: Boolean = true
    ): List<ItemGroup> {
        val byHash = items
            .filter { !it.fullSha256.isNullOrBlank() && it.sizeBytes > 0L }
            .groupBy { item ->
                val baseKey = "${item.sizeBytes}:${item.fullSha256}"
                if (includeCrossFolderDuplicates) baseKey
                else "${item.folderPath.replace('\\', '/').trimEnd('/').lowercase()}|$baseKey"
            }
            .filterValues { it.size >= 2 }

        val groups = mutableListOf<ItemGroup>()
        for ((hashKey, groupItems) in byHash) {
            // If all non-kept items are already decided KEEP/PROTECTED, skip
            val sorted = groupItems.sortedWith(
                compareByDescending<MediaItem> { it.isFavorite || decisions[it.id]?.state == DecisionState.PROTECTED }
                    .thenByDescending { DateAndSourceRules.isInCameraFolder(it.path) }
                    .thenBy { DateAndSourceRules.effectiveDateMillis(it) }
                    .thenBy { it.path }
            )
            val keeper = sorted.first()
            val extras = sorted.drop(1)
            val eligibleExtras = extras.filter { SafetyEngine.isEligibleForSuggestion(it, decisions[it.id]) }
            if (eligibleExtras.isEmpty()) continue

            val members = sorted.mapIndexed { index, item ->
                val isKeeper = item.id == keeper.id
                val canPreSelect = !isKeeper && SafetyEngine.allowPreSelection(item, decisions[item.id])
                val chips = buildList {
                    if (isKeeper) {
                        add(if (DateAndSourceRules.isInCameraFolder(item.path)) "★ Keep (Camera)" else "★ Keep (Oldest)")
                    } else {
                        add("Exact copy")
                    }
                    val folderName = item.folderPath.substringAfterLast('/', "Storage")
                    if (folderName.isNotBlank()) add(folderName)
                }
                GroupMember(
                    groupId = "dup_$hashKey",
                    itemId = item.id,
                    rank = index,
                    suggestedKeep = isKeeper,
                    preSelectedRemove = canPreSelect,
                    chips = chips
                )
            }

            val reclaimable = eligibleExtras.sumOf { it.sizeBytes }
            val preSelected = members.filter { it.preSelectedRemove }
                .sumOf { m -> sorted.first { it.id == m.itemId }.sizeBytes }

            groups += ItemGroup(
                id = "dup_$hashKey",
                kind = GroupKind.DUPLICATE,
                card = CleanupCard.EXACT_DUPLICATES,
                title = keeper.displayName,
                subtitle = "${sorted.size} identical copies",
                members = members,
                totalReclaimableBytes = reclaimable,
                preSelectedBytes = preSelected
            )
        }
        return groups.sortedByDescending { it.totalReclaimableBytes }
    }

    /**
     * Card 2: Large videos (>= threshold) and similar videos / multiple takes.
     * Matches clips recorded in the same session (up to 30 min apart) using multi-frame visual
     * fingerprints (start / middle / end dHashes), so clips still match even when the opening
     * frame pans or starts slightly differently. Respects cross-folder protection.
     * Nothing starts pre-selected.
     */
    fun detectLargeVideosAndTakes(
        eligibleItems: List<MediaItem>,
        t: DetectionThresholds,
        includeCrossFolderDuplicates: Boolean = true
    ): Pair<List<SuggestedItem>, List<ItemGroup>> {
        val videos = eligibleItems
            .filter { it.type == MediaType.VIDEO }
            .sortedByDescending { it.sizeBytes }

        val largeVideos = videos
            .filter { it.sizeBytes >= t.largeVideoMinBytes }
            .map { video ->
                val chips = buildList {
                    val mb = video.sizeBytes / MB
                    add("${mb} MB")
                    if (video.width >= 3840 || video.height >= 3840) add("4K · Can shrink")
                    else if (video.width >= 1920 || video.height >= 1920) add("1080p")
                }
                SuggestedItem(
                    item = video,
                    card = CleanupCard.LARGE_VIDEOS,
                    chips = chips,
                    preSelectedRemove = false
                )
            }

        // Similar videos / multiple takes: multi-frame dHash matching within a 30-min session
        val sortedByTime = videos.sortedBy { DateAndSourceRules.effectiveDateMillis(it) }
        val takeGroups = mutableListOf<ItemGroup>()
        val used = mutableSetOf<String>()
        val maxGapMs = maxOf(t.videoTakeMaxGapSeconds, 1800) * 1000L // 30 minutes
        val quickRetakeGapMs = 90_000L

        fun videoHashes(v: MediaItem): List<Long> = listOfNotNull(
            v.dHash?.takeIf { it != 0L },
            v.videoMidDHash?.takeIf { it != 0L },
            v.videoEndDHash?.takeIf { it != 0L }
        )

        fun minVideoHashDistance(aHashes: List<Long>, bHashes: List<Long>): Int {
            var best = Int.MAX_VALUE
            for (ah in aHashes) {
                for (bh in bHashes) {
                    val d = DateAndSourceRules.hammingDistance64(ah, bh)
                    if (d < best) best = d
                }
            }
            return best
        }

        for (i in sortedByTime.indices) {
            val anchor = sortedByTime[i]
            if (anchor.id in used) continue
            val anchorHashes = videoHashes(anchor)
            if (anchorHashes.isEmpty()) continue
            val anchorTime = DateAndSourceRules.effectiveDateMillis(anchor)
            val anchorFolder = anchor.folderPath.replace('\\', '/').trimEnd('/').lowercase()

            val cluster = mutableListOf(anchor)
            for (j in (i + 1) until sortedByTime.size) {
                val candidate = sortedByTime[j]
                if (candidate.id in used) continue
                val candTime = DateAndSourceRules.effectiveDateMillis(candidate)
                val gap = candTime - anchorTime
                if (gap > maxGapMs) break

                if (!includeCrossFolderDuplicates) {
                    val candFolder = candidate.folderPath.replace('\\', '/').trimEnd('/').lowercase()
                    if (candFolder != anchorFolder) continue
                }

                val candHashes = videoHashes(candidate)
                if (candHashes.isEmpty()) continue
                val dist = minVideoHashDistance(anchorHashes, candHashes)
                val maxDist = if (gap <= quickRetakeGapMs) t.videoTakeMaxDHashDistance + 4 else t.videoTakeMaxDHashDistance
                if (dist <= maxDist) {
                    cluster += candidate
                }
            }
            if (cluster.size >= 2) {
                cluster.forEach { used += it.id }
                // Rank best take: clean (not shaky / dark) first, then higher resolution, then longer duration
                val ordered = cluster.sortedWith(
                    compareByDescending<MediaItem> { !it.videoIsShaky && (it.videoDarkOrBlurryFrames ?: 0) < t.darkOrBlurryVideoMinFrames }
                        .thenByDescending { it.width.toLong() * it.height.toLong() }
                        .thenByDescending { it.durationMillis }
                        .thenByDescending { it.sizeBytes }
                )
                val groupId = "takes_${ordered.first().id}"
                val members = ordered.mapIndexed { idx, v ->
                    val chips = buildList {
                        if (idx == 0) add("★ Best take") else add("Similar clip ${idx + 1}")
                        if (v.width >= 3840 || v.height >= 3840) add("4K")
                        else if (v.width >= 1920 || v.height >= 1920) add("1080p")
                        if (v.durationMillis >= 1000L) add("${v.durationMillis / 1000L} s")
                        val mb = v.sizeBytes / MB
                        if (mb > 0L) add("$mb MB")
                    }
                    GroupMember(
                        groupId = groupId,
                        itemId = v.id,
                        rank = idx,
                        suggestedKeep = idx == 0,
                        preSelectedRemove = false,
                        chips = chips
                    )
                }
                val reclaimable = ordered.drop(1).sumOf { it.sizeBytes }
                takeGroups += ItemGroup(
                    id = groupId,
                    kind = GroupKind.VIDEO_TAKES,
                    card = CleanupCard.LARGE_VIDEOS,
                    title = "${ordered.size} similar videos",
                    subtitle = DateAndSourceRules.epochMillisToYearMonth(anchorTime).label + " · " + ordered.first().displayName,
                    members = members,
                    totalReclaimableBytes = reclaimable,
                    preSelectedBytes = 0L
                )
            }
        }

        return largeVideos to takeGroups.sortedByDescending { it.totalReclaimableBytes }
    }

    /**
     * Card 3: Biggest apps (read-only), sorted by total size with per-app storage hints.
     */
    fun classifyApps(
        apps: List<AppUsageInfo>,
        nowMillis: Long,
        t: DetectionThresholds
    ): List<AppUsageInfo> {
        val unusedCutoff = nowMillis - (t.unusedAppDays * DAY_MS)
        return apps
            .sortedByDescending { it.totalBytes }
            .map { app ->
                val chips = buildList {
                    if (app.lastOpenedMillis != null && app.lastOpenedMillis < unusedCutoff) {
                        add("Not opened in ${t.unusedAppDays} days")
                    }
                    if (app.cacheBytes >= 200L * MB) {
                        add("${app.cacheBytes / MB} MB cache")
                    }
                }
                app.copy(
                    storageHint = app.storageHint ?: hintForPackage(app.packageName),
                    chips = chips
                )
            }
    }

    fun hintForPackage(packageName: String): String? = when (packageName) {
        "com.whatsapp" -> "In WhatsApp: Settings → Storage and data → Manage storage"
        "org.telegram.messenger", "org.telegram.messenger.web" -> "In Telegram: Settings → Data and Storage → Storage Usage"
        "com.instagram.android" -> "In Instagram: clear cache in Storage settings (safe — keeps login)"
        "com.spotify.music" -> "In Spotify: Settings → Storage → Remove downloads or Clear cache"
        "com.google.android.youtube" -> "In YouTube: Library → Downloads to remove offline videos"
        "com.google.android.apps.youtube.music" -> "In YT Music: Settings → Downloads & storage → Clear downloads"
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> "In TikTok: Profile → Settings → Free up space"
        "com.android.chrome" -> "In Chrome: Settings → Privacy → Delete browsing data (cached images)"
        "com.netflix.mediaclient" -> "In Netflix: My Netflix → Downloads → delete watched episodes"
        "com.snapchat.android" -> "In Snapchat: Settings → Clear Data → Clear Cache"
        "com.facebook.katana" -> "In Facebook: clear cache in Storage settings (safe)"
        "com.discord" -> "In Discord: Settings → Clear Cache"
        else -> null
    }

    /**
     * Card 4: Not from your camera, grouped by source, sorted by size descending.
     * WhatsApp Sent copies whose original exists in Camera get the "Original in Camera" chip.
     */
    fun detectNotFromCamera(
        eligibleItems: List<MediaItem>,
        cameraPhotos: List<MediaItem>,
        t: DetectionThresholds
    ): List<SuggestedItem> {
        val cameraHashes = LongArray(cameraPhotos.size)
        var cameraHashCount = 0
        for (cam in cameraPhotos) {
            val h = cam.dHash
            if (h != null) {
                cameraHashes[cameraHashCount++] = h
            }
        }
        val matcher by lazy { CameraHashMatcher(cameraHashes, cameraHashCount, t.nearIdenticalMaxDHashDistance) }
        val result = mutableListOf<SuggestedItem>()
        for (item in eligibleItems) {
            val source = DateAndSourceRules.detectNonCameraSource(item) ?: continue
            val chips = mutableListOf("From $source")
            val itemHash = item.dHash
            if (source == "WhatsApp Sent" && itemHash != null && matcher.matches(itemHash)) {
                chips += "Original in Camera"
            }
            result += SuggestedItem(
                item = item,
                card = CleanupCard.NOT_FROM_CAMERA,
                subGroup = source,
                chips = chips,
                preSelectedRemove = false
            )
        }
        return result.sortedByDescending { it.item.sizeBytes }
    }

    /**
     * Card 5: Screenshots, oldest first, grouped by month.
     */
    fun detectScreenshots(eligibleItems: List<MediaItem>): List<SuggestedItem> {
        return eligibleItems
            .filter { it.type == MediaType.PHOTO && DateAndSourceRules.isScreenshot(it) }
            .sortedBy { DateAndSourceRules.effectiveDateMillis(it) }
            .map { item ->
                val ym = DateAndSourceRules.epochMillisToYearMonth(DateAndSourceRules.effectiveDateMillis(item))
                SuggestedItem(
                    item = item,
                    card = CleanupCard.SCREENSHOTS,
                    subGroup = ym.label,
                    chips = listOf("Screenshot", ym.label),
                    preSelectedRemove = false
                )
            }
    }

    /**
     * Card 7: Similar sets.
     * - Near-identical: within 60 s and dHash distance <= 8 -> pre-selects all except ★ best.
     * - Broad similar: within 10 min and dHash distance <= 14 -> starts unselected.
     * Best shot = highest sharpness, tie-broken by resolution (width * height).
     */
    fun detectSimilarSets(
        eligibleItems: List<MediaItem>,
        decisions: Map<String, Decision>,
        t: DetectionThresholds,
        includeCrossFolderDuplicates: Boolean = true
    ): List<ItemGroup> {
        val photos = eligibleItems
            .filter { it.type == MediaType.PHOTO && !DateAndSourceRules.isScreenshot(it) && it.dHash != null }
            .sortedBy { DateAndSourceRules.effectiveDateMillis(it) }

        val groups = mutableListOf<ItemGroup>()
        val used = mutableSetOf<String>()
        val nearGapMs = t.nearIdenticalMaxGapSeconds * 1000L
        val broadGapMs = t.similarMaxGapSeconds * 1000L

        for (i in photos.indices) {
            val anchor = photos[i]
            if (anchor.id in used) continue
            val anchorHash = anchor.dHash ?: continue
            val anchorTime = DateAndSourceRules.effectiveDateMillis(anchor)
            val anchorFolder = anchor.folderPath.replace('\\', '/').trimEnd('/').lowercase()

            val cluster = mutableListOf(anchor)
            var allNearIdentical = true

            for (j in (i + 1) until photos.size) {
                val cand = photos[j]
                if (cand.id in used) continue
                val candTime = DateAndSourceRules.effectiveDateMillis(cand)
                val gap = candTime - anchorTime
                if (gap > broadGapMs) break

                if (!includeCrossFolderDuplicates) {
                    val candFolder = cand.folderPath.replace('\\', '/').trimEnd('/').lowercase()
                    if (candFolder != anchorFolder) continue
                }

                val candHash = cand.dHash ?: continue
                val dist = DateAndSourceRules.hammingDistance64(anchorHash, candHash)
                if (dist <= t.similarMaxDHashDistance) {
                    cluster += cand
                    if (gap > nearGapMs || dist > t.nearIdenticalMaxDHashDistance) {
                        allNearIdentical = false
                    }
                }
            }

            if (cluster.size >= 2) {
                cluster.forEach { used += it.id }
                val ranked = cluster.sortedWith(
                    compareByDescending<MediaItem> { it.sharpness ?: -1.0 }
                        .thenByDescending { it.width.toLong() * it.height.toLong() }
                        .thenByDescending { it.sizeBytes }
                )
                val best = ranked.first()
                val kind = if (allNearIdentical) GroupKind.SIMILAR_NEAR_IDENTICAL else GroupKind.SIMILAR_BROAD
                val groupId = "sim_${best.id}"

                val members = ranked.mapIndexed { idx, photo ->
                    val isBest = photo.id == best.id
                    val preSelect = allNearIdentical && !isBest && SafetyEngine.allowPreSelection(photo, decisions[photo.id])
                    val chips = buildList {
                        if (isBest) add("★ Sharpest in set")
                        else if (allNearIdentical) add("Near-identical")
                        else add("Similar shot")
                    }
                    GroupMember(
                        groupId = groupId,
                        itemId = photo.id,
                        rank = idx,
                        suggestedKeep = isBest,
                        preSelectedRemove = preSelect,
                        chips = chips
                    )
                }

                val reclaimable = ranked.drop(1).sumOf { it.sizeBytes }
                val preSelectedBytes = members.filter { it.preSelectedRemove }
                    .sumOf { m -> ranked.first { it.id == m.itemId }.sizeBytes }

                groups += ItemGroup(
                    id = groupId,
                    kind = kind,
                    card = CleanupCard.SIMILAR_SETS,
                    title = if (allNearIdentical) "Burst of ${ranked.size}" else "Similar set of ${ranked.size}",
                    subtitle = DateAndSourceRules.epochMillisToYearMonth(anchorTime).label,
                    members = members,
                    totalReclaimableBytes = reclaimable,
                    preSelectedBytes = preSelectedBytes
                )
            }
        }

        return groups.sortedByDescending { it.totalReclaimableBytes }
    }

    /**
     * Card 6: Probably not keepers.
     * Suggested when an item has >= 1 strong reason OR >= 2 weak reasons.
     * Nothing starts pre-selected.
     * Adds "Only photo from this moment" chip when no other camera photo exists within 30 min.
     */
    fun detectProbablyNotKeepers(
        eligibleItems: List<MediaItem>,
        allVisibleItems: List<MediaItem>,
        similarSets: List<ItemGroup>,
        thresholds: DetectionThresholds
    ): Pair<List<SuggestedItem>, List<ItemGroup>> {
        // Compute sharpness percentiles ONLY over non-screenshot, >=0.5MP photos with valid sharpness
        val sharpnessSample = allVisibleItems
            .filter {
                it.type == MediaType.PHOTO &&
                    !DateAndSourceRules.isScreenshot(it) &&
                    it.megapixels >= thresholds.tinyImageMaxMegapixels &&
                    it.sharpness != null
            }
            .mapNotNull { it.sharpness }
            .sorted()

        val hasBaseline = sharpnessSample.size >= thresholds.minBaselinePhotosForPercentile
        val veryBlurryCutoff = if (hasBaseline) {
            percentile(sharpnessSample, thresholds.veryBlurryPercentile)
        } else null
        val somewhatBlurryCutoff = if (hasBaseline) {
            percentile(sharpnessSample, thresholds.somewhatBlurryPercentile)
        } else null

        // Map each item in a similar set to the sharpest value in its set + big-series membership
        val sharpestInSetByItemId = mutableMapOf<String, Double>()
        val weakestInBigSeriesIds = mutableMapOf<String, Int>()
        val bigSeriesGroups = mutableListOf<ItemGroup>()
        val itemsById = allVisibleItems.associateBy { it.id }

        for (set in similarSets) {
            val bestSharpness = set.members.mapNotNull { itemsById[it.itemId]?.sharpness }.maxOrNull()
            if (bestSharpness != null) {
                for (m in set.members) {
                    sharpestInSetByItemId[m.itemId] = bestSharpness
                }
            }
            if (set.members.size >= thresholds.bigSeriesMinSize) {
                bigSeriesGroups += set.copy(kind = GroupKind.BIG_SERIES, card = CleanupCard.PROBABLY_NOT_KEEPERS)
                for (m in set.members.drop(thresholds.bigSeriesKeepTop)) {
                    weakestInBigSeriesIds[m.itemId] = set.members.size
                }
            }
        }

        // Camera photo timestamps sorted ascending for O(N log N) "Only photo from this moment" check
        val sortedCameraPhotos = allVisibleItems
            .filter { it.type == MediaType.PHOTO && DateAndSourceRules.isInCameraFolder(it.path) }
            .map { it.id to DateAndSourceRules.effectiveDateMillis(it) }
            .sortedBy { it.second }
        val onlyPhotoIds = HashSet<String>()
        for (i in sortedCameraPhotos.indices) {
            val (id, tMs) = sortedCameraPhotos[i]
            val prevClose = i > 0 && (tMs - sortedCameraPhotos[i - 1].second) <= thresholds.onlyPhotoWindowMillis
            val nextClose = i < sortedCameraPhotos.lastIndex && (sortedCameraPhotos[i + 1].second - tMs) <= thresholds.onlyPhotoWindowMillis
            if (!prevClose && !nextClose) {
                onlyPhotoIds += id
            }
        }

        val suggestions = mutableListOf<SuggestedItem>()

        for (item in eligibleItems) {
            if (item.analysisFailed) continue
            var strong = 0
            var weak = 0
            val chips = mutableListOf<String>()

            if (item.type == MediaType.PHOTO && !DateAndSourceRules.isScreenshot(item)) {
                val sharp = item.sharpness
                val bestInSet = sharpestInSetByItemId[item.id]
                val isVeryBlurryByPercentile = sharp != null && veryBlurryCutoff != null && sharp <= veryBlurryCutoff
                val isVeryBlurryInSet = sharp != null && bestInSet != null && bestInSet > 0.0 &&
                    sharp < bestInSet * thresholds.veryBlurryRelativeToBestRatio

                if (isVeryBlurryByPercentile || isVeryBlurryInSet) {
                    strong++
                    chips += "Very blurry"
                } else if (sharp != null && somewhatBlurryCutoff != null && sharp <= somewhatBlurryCutoff) {
                    weak++
                    chips += "Somewhat blurry"
                }

                val bright = item.meanBrightness
                val edge = item.edgeDensity
                if (bright != null && bright < thresholds.pocketMaxBrightness &&
                    (edge == null || edge < thresholds.pocketMaxEdgeDensity)
                ) {
                    strong++
                    chips += "Very dark"
                } else if ((bright != null && bright < thresholds.darkMaxBrightness) ||
                    (item.brightPixelRatio != null && item.brightPixelRatio > thresholds.blownOutMinBrightRatio)
                ) {
                    weak++
                    chips += if (bright != null && bright < thresholds.darkMaxBrightness) "Too dark" else "Blown out"
                }

                if (item.width > 0 && item.height > 0 && item.megapixels < thresholds.tinyImageMaxMegapixels) {
                    strong++
                    chips += "Tiny image"
                }

                if (edge != null && edge < thresholds.almostEmptyMaxEdgeDensity && !chips.contains("Very dark")) {
                    weak++
                    chips += "Almost empty"
                }

                val seriesCount = weakestInBigSeriesIds[item.id]
                if (seriesCount != null) {
                    weak++
                    chips += "Weakest of $seriesCount"
                }
            } else if (item.type == MediaType.VIDEO) {
                if (item.durationMillis in 1L until thresholds.veryShortVideoMaxMillis) {
                    strong++
                    val secs = (item.durationMillis / 1000.0)
                    chips += if (secs < 1.0) "< 1 s video" else "${secs.toInt()} s video"
                }
                if ((item.videoDarkOrBlurryFrames ?: 0) >= thresholds.darkOrBlurryVideoMinFrames) {
                    strong++
                    chips += "Mostly dark or blurry"
                }
                if (item.videoIsShaky) {
                    weak++
                    chips += "Shaky"
                }
                if (item.durationMillis > thresholds.nothingChangesMinDurationMillis &&
                    item.videoFrameDiffMean != null &&
                    item.videoFrameDiffMean <= thresholds.nothingChangesMaxFrameDiff
                ) {
                    weak++
                    chips += "Nothing changes"
                }
            }

            if (strong >= 1 || weak >= 2) {
                if (item.id in onlyPhotoIds) {
                    chips += "Only photo from this moment"
                }
                suggestions += SuggestedItem(
                    item = item,
                    card = CleanupCard.PROBABLY_NOT_KEEPERS,
                    chips = chips,
                    preSelectedRemove = false,
                    strongReasons = strong,
                    weakReasons = weak
                )
            }
        }

        return suggestions.sortedByDescending { it.item.sizeBytes } to bigSeriesGroups
    }

    /**
     * Card 9: Files (full flavor only).
     * Includes PDFs, documents, APKs, archives, and audio >= 100 KB, plus other files >= 1 MB,
     * grouped by file category and sorted by size descending.
     */
    fun detectFiles(
        eligibleItems: List<MediaItem>,
        nowMillis: Long,
        t: DetectionThresholds
    ): List<SuggestedItem> {
        val oldApkCutoff = nowMillis - (t.oldApkMinAgeDays * DAY_MS)
        val knownDocExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub")
        val archiveExts = setOf("zip", "rar", "7z", "tar", "gz")
        val audioExts = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")

        return eligibleItems
            .filter { file ->
                if (file.type != MediaType.FILE) return@filter false
                val ext = file.displayName.substringAfterLast('.', "").lowercase()
                val isKnown = ext == "apk" || ext in knownDocExts || ext in archiveExts || ext in audioExts
                val minSize = if (isKnown) 100L * 1024L else t.minFileBytes
                file.sizeBytes >= minSize
            }
            .sortedByDescending { it.sizeBytes }
            .map { file ->
                val ext = file.displayName.substringAfterLast('.', "").lowercase()
                val isApk = ext == "apk" || file.mimeType == "application/vnd.android.package-archive"
                val isPdf = ext == "pdf" || file.mimeType == "application/pdf"
                val isDoc = ext in knownDocExts && !isPdf
                val isArchive = ext in archiveExts
                val isAudio = ext in audioExts

                val subGroup = when {
                    isPdf || isDoc -> "PDFs & Documents"
                    isApk -> "App installers (APKs)"
                    isArchive -> "Archives"
                    isAudio -> "Audio"
                    else -> "Other large files"
                }

                val chips = buildList {
                    when {
                        isApk && file.dateModifiedMillis < oldApkCutoff -> {
                            val ageDays = ((nowMillis - file.dateModifiedMillis) / DAY_MS).coerceAtLeast(1L)
                            add(if (ageDays >= 30) "APK · ${ageDays / 30} mo old" else "APK · $ageDays d old")
                        }
                        isApk -> add("APK")
                        isPdf -> add("PDF")
                        isDoc -> add(ext.uppercase())
                        isArchive -> add("${ext.uppercase()} archive")
                        isAudio -> add("Audio")
                    }
                    if (file.sizeBytes >= t.largeFileChipBytes) {
                        add("${file.sizeBytes / MB} MB file")
                    }
                }
                SuggestedItem(
                    item = file,
                    card = CleanupCard.FILES,
                    subGroup = subGroup,
                    chips = chips,
                    preSelectedRemove = false
                )
            }
    }

    /**
     * Deep pass by month:
     * - Groups media into months; merges months with < 30 items into quarters (Q1 2019).
     * - Splits each month/quarter into moments separated by >= 2 hours.
     * - Sorted biggest unreviewed first by default.
     */
    fun buildMonthSummaries(
        visibleItems: List<MediaItem>,
        decisions: Map<String, Decision>,
        doneMonths: Set<String>,
        t: DetectionThresholds
    ): List<MonthSummary> {
        val mediaItems = visibleItems.filter { it.type != MediaType.FILE }
        val byMonth = mediaItems.groupBy {
            DateAndSourceRules.epochMillisToYearMonth(DateAndSourceRules.effectiveDateMillis(it))
        }

        val summaries = mutableListOf<MonthSummary>()
        val byYear = byMonth.entries.groupBy { it.key.year }

        for ((year, monthEntries) in byYear) {
            val largeMonths = monthEntries.filter { it.value.size >= t.smallMonthMergeMaxItems }
            val smallMonths = monthEntries.filter { it.value.size < t.smallMonthMergeMaxItems }

            for ((ym, items) in largeMonths) {
                summaries += createMonthSummary(
                    key = ym.key,
                    label = ym.label,
                    year = year,
                    monthStart = ym.month,
                    monthEnd = ym.month,
                    items = items,
                    decisions = decisions,
                    isDone = ym.key in doneMonths,
                    t = t
                )
            }

            // Merge small months in the same quarter
            val smallByQuarter = smallMonths.groupBy { it.key.quarter }
            for ((quarter, qEntries) in smallByQuarter) {
                val combined = qEntries.flatMap { it.value }
                if (combined.isEmpty()) continue
                val key = "%04d-Q%d".format(year, quarter)
                val label = "Q$quarter $year"
                val mStart = (quarter - 1) * 3 + 1
                val mEnd = mStart + 2
                summaries += createMonthSummary(
                    key = key,
                    label = label,
                    year = year,
                    monthStart = mStart,
                    monthEnd = mEnd,
                    items = combined,
                    decisions = decisions,
                    isDone = key in doneMonths,
                    t = t
                )
            }
        }

        return summaries.sortedByDescending { it.unreviewedBytes }
    }

    private fun createMonthSummary(
        key: String,
        label: String,
        year: Int,
        monthStart: Int,
        monthEnd: Int,
        items: List<MediaItem>,
        decisions: Map<String, Decision>,
        isDone: Boolean,
        t: DetectionThresholds
    ): MonthSummary {
        val unreviewed = items.filter { SafetyEngine.isEligibleForSuggestion(it, decisions[it.id]) }
        val moments = splitIntoMoments(items, t)
        return MonthSummary(
            key = key,
            label = label,
            year = year,
            monthStart = monthStart,
            monthEnd = monthEnd,
            totalItems = items.size,
            unreviewedItems = unreviewed.size,
            totalBytes = items.sumOf { it.sizeBytes },
            unreviewedBytes = unreviewed.sumOf { it.sizeBytes },
            moments = moments,
            isDone = isDone || unreviewed.isEmpty()
        )
    }

    fun splitIntoMoments(items: List<MediaItem>, t: DetectionThresholds): List<Moment> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedBy { DateAndSourceRules.effectiveDateMillis(it) }
        val moments = mutableListOf<Moment>()
        var current = mutableListOf(sorted.first())
        var lastTime = DateAndSourceRules.effectiveDateMillis(sorted.first())

        for (item in sorted.drop(1)) {
            val time = DateAndSourceRules.effectiveDateMillis(item)
            if (time - lastTime >= t.momentGapMillis) {
                moments += toMoment(current, t)
                current = mutableListOf(item)
            } else {
                current += item
            }
            lastTime = time
        }
        moments += toMoment(current, t)
        return moments.sortedByDescending { it.totalBytes }
    }

    private fun toMoment(items: List<MediaItem>, t: DetectionThresholds): Moment {
        val start = DateAndSourceRules.effectiveDateMillis(items.first())
        val end = DateAndSourceRules.effectiveDateMillis(items.last())
        return Moment(
            id = "mom_${start}_${items.first().id}",
            startMillis = start,
            endMillis = end,
            itemIds = items.map { it.id },
            totalBytes = items.sumOf { it.sizeBytes },
            hasLargeVideo = items.any { it.type == MediaType.VIDEO && it.sizeBytes >= t.largeVideoMinBytes }
        )
    }

    private fun buildCardSummaries(
        isFullFlavor: Boolean,
        duplicateGroups: List<ItemGroup>,
        largeVideos: List<SuggestedItem>,
        videoTakeGroups: List<ItemGroup>,
        rankedApps: List<AppUsageInfo>,
        notFromCamera: List<SuggestedItem>,
        screenshots: List<SuggestedItem>,
        probablyNotKeepers: List<SuggestedItem>,
        similarSets: List<ItemGroup>,
        fileItems: List<SuggestedItem>
    ): List<CardSummary> {
        val activeCards = CleanupCard.entries
            .filter { !it.requiresImageModel } // Hide Milestone 5 Reference Photos until model exists
            .filter { isFullFlavor || !it.requiresFullFlavor }
            .sortedBy { it.orderIndex }

        return activeCards.map { card ->
            when (card) {
                CleanupCard.EXACT_DUPLICATES -> {
                    val count = duplicateGroups.sumOf { (it.members.size - 1).coerceAtLeast(0) }
                    val preCount = duplicateGroups.sumOf { g -> g.members.count { it.preSelectedRemove } }
                    CardSummary(
                        card = card,
                        totalItems = count,
                        unreviewedItems = count,
                        reclaimableBytes = duplicateGroups.sumOf { it.totalReclaimableBytes },
                        preSelectedCount = preCount,
                        preSelectedBytes = duplicateGroups.sumOf { it.preSelectedBytes },
                        isDone = count == 0
                    )
                }
                CleanupCard.LARGE_VIDEOS -> {
                    val total = largeVideos.size + videoTakeGroups.size
                    CardSummary(
                        card = card,
                        totalItems = total,
                        unreviewedItems = total,
                        reclaimableBytes = largeVideos.sumOf { it.item.sizeBytes },
                        preSelectedCount = 0,
                        preSelectedBytes = 0L,
                        isDone = total == 0
                    )
                }
                CleanupCard.BIGGEST_APPS -> CardSummary(
                    card = card,
                    totalItems = rankedApps.size,
                    unreviewedItems = rankedApps.size,
                    reclaimableBytes = rankedApps.sumOf { it.totalBytes },
                    preSelectedCount = 0,
                    preSelectedBytes = 0L,
                    isDone = false
                )
                CleanupCard.NOT_FROM_CAMERA -> {
                    val hasMessenger = notFromCamera.any {
                        it.subGroup.contains("WhatsApp") || it.subGroup.contains("Telegram")
                    }
                    CardSummary(
                        card = card,
                        totalItems = notFromCamera.size,
                        unreviewedItems = notFromCamera.size,
                        reclaimableBytes = notFromCamera.sumOf { it.item.sizeBytes },
                        preSelectedCount = 0,
                        preSelectedBytes = 0L,
                        isDone = notFromCamera.isEmpty(),
                        warningBanner = if (hasMessenger) {
                            "Removing WhatsApp or Telegram media will show it as missing inside those chats."
                        } else null
                    )
                }
                CleanupCard.SCREENSHOTS -> CardSummary(
                    card = card,
                    totalItems = screenshots.size,
                    unreviewedItems = screenshots.size,
                    reclaimableBytes = screenshots.sumOf { it.item.sizeBytes },
                    preSelectedCount = 0,
                    preSelectedBytes = 0L,
                    isDone = screenshots.isEmpty()
                )
                CleanupCard.PROBABLY_NOT_KEEPERS -> CardSummary(
                    card = card,
                    totalItems = probablyNotKeepers.size,
                    unreviewedItems = probablyNotKeepers.size,
                    reclaimableBytes = probablyNotKeepers.sumOf { it.item.sizeBytes },
                    preSelectedCount = 0,
                    preSelectedBytes = 0L,
                    isDone = probablyNotKeepers.isEmpty()
                )
                CleanupCard.SIMILAR_SETS -> {
                    val count = similarSets.sumOf { (it.members.size - 1).coerceAtLeast(0) }
                    val preCount = similarSets.sumOf { g -> g.members.count { it.preSelectedRemove } }
                    CardSummary(
                        card = card,
                        totalItems = count,
                        unreviewedItems = count,
                        reclaimableBytes = similarSets.sumOf { it.totalReclaimableBytes },
                        preSelectedCount = preCount,
                        preSelectedBytes = similarSets.sumOf { it.preSelectedBytes },
                        isDone = count == 0
                    )
                }
                CleanupCard.FILES -> CardSummary(
                    card = card,
                    totalItems = fileItems.size,
                    unreviewedItems = fileItems.size,
                    reclaimableBytes = fileItems.sumOf { it.item.sizeBytes },
                    preSelectedCount = 0,
                    preSelectedBytes = 0L,
                    isDone = fileItems.isEmpty()
                )
                CleanupCard.REFERENCE_PHOTOS -> CardSummary(
                    card = card,
                    totalItems = 0,
                    unreviewedItems = 0,
                    reclaimableBytes = 0L,
                    preSelectedCount = 0,
                    preSelectedBytes = 0L,
                    isDone = true
                )
            }
        }
    }

    private class CameraHashMatcher(
        private val hashes: LongArray,
        private val count: Int,
        private val distance: Int
    ) {
        // With distance + 1 bands, at least one band must match exactly for a valid candidate.
        private val bands = if (count >= 2_048 && distance in 4..8) {
            val bandCount = distance + 1
            List(bandCount) { index ->
                val start = index * Long.SIZE_BITS / bandCount
                val end = (index + 1) * Long.SIZE_BITS / bandCount
                HashBand(hashes, count, start, end - start)
            }
        } else emptyList()

        fun matches(query: Long): Boolean {
            if (bands.isNotEmpty()) return bands.any { it.matches(query, distance) }
            for (index in 0 until count) {
                if (DateAndSourceRules.hammingDistance64(query, hashes[index]) <= distance) return true
            }
            return false
        }
    }

    private class HashBand(
        private val hashes: LongArray,
        count: Int,
        private val shift: Int,
        width: Int
    ) {
        private val heads = IntArray(1 shl width) { -1 }
        private val next = IntArray(count)

        init {
            for (index in 0 until count) {
                val key = key(hashes[index])
                next[index] = heads[key]
                heads[key] = index
            }
        }

        private fun key(hash: Long): Int = (hash ushr shift).toInt() and heads.lastIndex

        fun matches(query: Long, distance: Int): Boolean {
            var index = heads[key(query)]
            while (index >= 0) {
                if (DateAndSourceRules.hammingDistance64(query, hashes[index]) <= distance) return true
                index = next[index]
            }
            return false
        }
    }

    private fun percentile(sorted: List<Double>, fraction: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = ((sorted.size - 1) * fraction).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
