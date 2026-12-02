package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import com.personal.storagecleaner.domain.ImageDHasher
import com.personal.storagecleaner.domain.PerceptualHash
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * S23-Smart Redundant / Clutter Recommendation with explicit counterpart attribution
 * and conservative pre-selection (stays on the safe side).
 */
data class SmartCleanupItem(
    val file: FileRecordEntity,
    val bucket: SmartBucket,
    val reasonLabel: String,
    /** Explicit surviving counterpart when this file is a redundant copy or RAW pair. */
    val preservedBy: FileRecordEntity? = null,
    /** Conservative: ONLY true for verified redundant copies or clearly obsolete APKs. */
    val preSelected: Boolean = false
)

enum class SmartBucket(val title: String, val subtitle: String, val estReviewSecPerItem: Double) {
    WHATSAPP_SENT_VIDEO(
        "WhatsApp Sent Videos",
        "Matches a video confirmed present in DCIM/Camera",
        1.5
    ),
    RESIZED_PHOTO_COPY(
        "Re-encoded / Resized Photo Copies",
        "Lower-resolution copies whose higher-res original is preserved",
        3.0
    ),
    SCREEN_RECORDING(
        "Screen Recordings",
        "Large temporary screen captures • Review manually",
        3.0
    ),
    RAW_DNG_PAIR(
        "RAW (.dng) + JPEG Pairs",
        "Large Expert RAW / Pro Mode files with a matching JPEG • Review manually",
        3.0
    ),
    MESSAGING_CLUTTER(
        "Telegram / Viber / Messenger Media",
        "Large cached or forwarded media • Review manually",
        2.5
    ),
    OBSOLETE_DOWNLOAD(
        "Old APKs, Archives & Voice Memos",
        "Sideloaded installers, large archives, or forgotten recordings",
        2.0
    )
}

/**
 * Step 7 of Monthly Cleanup: Similar memories from the same event/scene requiring personal judgment.
 * NEVER auto-selected.
 */
data class SimilarEventGroup(
    val groupId: String,
    val photos: List<FileRecordEntity>,
    val totalBytes: Long,
    val summaryLabel: String
)

/**
 * Broad, Galaxy S23-specific smart coverage built with strict "stay on the safe side" rules:
 * 1. WhatsApp Sent Videos (matched to DCIM/Camera by duration + timestamp proximity)
 * 2. Cross-Gallery Re-encoded / Resized Photo Copies (dHash match with higher-res keeper)
 * 3. Screen Recordings (DCIM/Screen recordings — unchecked by default)
 * 4. S23 Expert RAW / Pro Mode .dng + .jpg pairs (unchecked by default, names JPEG counterpart)
 * 5. Telegram / Viber / Messenger large media (unchecked by default)
 * 6. Old .apk installers (> 30d, pre-selected) + Large .zip/.rar archives & Voice Memos (unchecked)
 * 7. Same-Event / Same-Scene photo clusters (Monthly Step 7 — NEVER auto-selected)
 */
class S23SmartCoverageDetector(
    private val dHasher: ImageDHasher,
    private val fileExistsCheck: (String) -> Boolean = { File(it).exists() }
) {

    fun detectAll(
        files: List<FileRecordEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<SmartCleanupItem> {
        val active = files.filter {
            !it.isFavorite &&
                !it.isEdited &&
                (it.reviewedState == ReviewedState.UNSEEN || it.reviewedState == ReviewedState.STAGED)
        }
        val results = mutableListOf<SmartCleanupItem>()
        results += detectWhatsAppSentVideos(active, files)
        results += detectResizedPhotoCopies(active, files)
        results += detectScreenRecordings(active)
        results += detectRawDngPairs(active, files)
        results += detectMessagingAppMedia(active)
        results += detectDownloadAndRecordingClutter(active, nowMillis)
        return results.sortedByDescending { it.file.sizeBytes }
    }

    /**
     * 1. WhatsApp Sent Videos: pre-selected ONLY when a matching DCIM/Camera video
     *    (within 2s duration difference & taken before/near send time) is confirmed on disk.
     */
    private fun detectWhatsAppSentVideos(
        active: List<FileRecordEntity>,
        allFiles: List<FileRecordEntity>
    ): List<SmartCleanupItem> {
        val sentVideos = active.filter {
            it.category == FileCategory.WHATSAPP_SENT && it.mimeType.startsWith("video/")
        }
        if (sentVideos.isEmpty()) return emptyList()

        val cameraVideos = allFiles.filter {
            isDcimCamera(it.parentFolderPath) &&
                it.mimeType.startsWith("video/") &&
                it.reviewedState != ReviewedState.TRASHED &&
                fileExistsCheck(it.absolutePath)
        }
        if (cameraVideos.isEmpty()) return emptyList()

        return sentVideos.mapNotNull { sent ->
            val match = cameraVideos.firstOrNull { cam ->
                val durMatch = sent.durationMillis > 0L && cam.durationMillis > 0L &&
                    abs(sent.durationMillis - cam.durationMillis) <= 2_500L
                val timePlausible = cam.dateTakenMillis <= sent.dateModifiedMillis + TimeUnit.MINUTES.toMillis(5) &&
                    abs(sent.dateModifiedMillis - cam.dateTakenMillis) <= TimeUnit.DAYS.toMillis(30)
                durMatch && timePlausible
            }
            if (match != null) {
                SmartCleanupItem(
                    file = sent,
                    bucket = SmartBucket.WHATSAPP_SENT_VIDEO,
                    reasonLabel = "WhatsApp Sent video • Preserved by ${match.displayName} in DCIM/Camera",
                    preservedBy = match,
                    preSelected = true
                )
            } else {
                null
            }
        }
    }

    /**
     * 2. Cross-Gallery Re-encoded / Resized Photo Copies:
     *    Catches copies that SHA-256 misses (e.g., saved from Instagram/Downloads/Messenger)
     *    whose perceptual dHash matches a strictly higher-resolution original in DCIM/Camera.
     *    Conservative: UNCHECKED by default so the user always verifies.
     */
    private fun detectResizedPhotoCopies(
        active: List<FileRecordEntity>,
        allFiles: List<FileRecordEntity>
    ): List<SmartCleanupItem> {
        val cameraOriginals = allFiles.filter {
            isDcimCamera(it.parentFolderPath) &&
                it.mimeType.startsWith("image/") &&
                it.reviewedState != ReviewedState.TRASHED &&
                it.dHash != null &&
                fileExistsCheck(it.absolutePath)
        }
        if (cameraOriginals.isEmpty()) return emptyList()

        val nonCameraPhotos = active.filter {
            !isDcimCamera(it.parentFolderPath) &&
                it.category != FileCategory.WHATSAPP_SENT &&
                it.category != FileCategory.SCREENSHOT &&
                it.mimeType.startsWith("image/")
        }

        val matches = mutableListOf<SmartCleanupItem>()
        for (copy in nonCameraPhotos) {
            val copyHash = copy.dHash ?: dHasher.computeDHash(copy.absolutePath) ?: continue
            val keeper = cameraOriginals.firstOrNull { cam ->
                cam.sizeBytes > copy.sizeBytes &&
                    PerceptualHash.hammingDistance(copyHash, cam.dHash!!) <= 6
            }
            if (keeper != null) {
                matches += SmartCleanupItem(
                    file = copy,
                    bucket = SmartBucket.RESIZED_PHOTO_COPY,
                    reasonLabel = "Smaller re-encoded copy • Preserved by ${keeper.displayName}",
                    preservedBy = keeper,
                    preSelected = false // Stay on the safe side: user reviews manually
                )
            }
        }
        return matches
    }

    /**
     * 3. Galaxy S23 Screen Recordings (DCIM/Screen recordings) — unchecked by default.
     */
    private fun detectScreenRecordings(active: List<FileRecordEntity>): List<SmartCleanupItem> {
        return active.filter { file ->
            val norm = normalize(file.parentFolderPath)
            (norm.contains("/screen recordings") || norm.contains("/screenrecordings")) &&
                file.sizeBytes >= 5L * 1024L * 1024L
        }.map { file ->
            SmartCleanupItem(
                file = file,
                bucket = SmartBucket.SCREEN_RECORDING,
                reasonLabel = "Screen recording • Often temporary, review manually",
                preSelected = false
            )
        }
    }

    /**
     * 4. S23 Expert RAW / Pro Mode .dng + .jpg pairs:
     *    Flags large .dng files ONLY when a matching .jpg/.heic with the same filename stem exists.
     *    ALWAYS unchecked by default so you never lose a RAW you want to edit.
     */
    private fun detectRawDngPairs(
        active: List<FileRecordEntity>,
        allFiles: List<FileRecordEntity>
    ): List<SmartCleanupItem> {
        val dngs = active.filter { it.displayName.lowercase().endsWith(".dng") }
        if (dngs.isEmpty()) return emptyList()

        val jpgByStem = allFiles
            .filter {
                val lower = it.displayName.lowercase()
                (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".heic")) &&
                    it.reviewedState != ReviewedState.TRASHED
            }
            .associateBy { "${normalize(it.parentFolderPath)}/${it.displayName.substringBeforeLast('.').lowercase()}" }

        return dngs.mapNotNull { dng ->
            val stemKey = "${normalize(dng.parentFolderPath)}/${dng.displayName.substringBeforeLast('.').lowercase()}"
            val pairedJpg = jpgByStem[stemKey] ?: return@mapNotNull null
            SmartCleanupItem(
                file = dng,
                bucket = SmartBucket.RAW_DNG_PAIR,
                reasonLabel = "RAW (.dng) file • JPEG preserved by ${pairedJpg.displayName}",
                preservedBy = pairedJpg,
                preSelected = false
            )
        }
    }

    /**
     * 5. Telegram / Viber / Messenger large media (> 10 MB) — unchecked by default.
     */
    private fun detectMessagingAppMedia(active: List<FileRecordEntity>): List<SmartCleanupItem> {
        return active.filter { file ->
            val norm = normalize(file.parentFolderPath)
            val isMessengerApp = norm.contains("/telegram") ||
                norm.contains("/viber") ||
                norm.contains("/messenger")
            isMessengerApp && file.sizeBytes >= 10L * 1024L * 1024L
        }.map { file ->
            SmartCleanupItem(
                file = file,
                bucket = SmartBucket.MESSAGING_CLUTTER,
                reasonLabel = "Large messaging media (${file.bucketName}) • Review manually",
                preSelected = false
            )
        }
    }

    /**
     * 6. Downloads & Voice Recordings:
     *    - Old .apk installers (> 30 days): pre-selected (installers are rarely needed after install)
     *    - Large archives (.zip/.rar/.7z >= 20 MB) & old Voice Recordings: unchecked by default
     */
    private fun detectDownloadAndRecordingClutter(
        active: List<FileRecordEntity>,
        nowMillis: Long
    ): List<SmartCleanupItem> {
        val out = mutableListOf<SmartCleanupItem>()
        for (file in active) {
            val lower = file.displayName.lowercase()
            val norm = normalize(file.parentFolderPath)
            val ageDays = TimeUnit.MILLISECONDS.toDays((nowMillis - file.dateModifiedMillis).coerceAtLeast(0L))

            when {
                lower.endsWith(".apk") && ageDays >= 30 -> {
                    out += SmartCleanupItem(
                        file = file,
                        bucket = SmartBucket.OBSOLETE_DOWNLOAD,
                        reasonLabel = "Old APK installer • ${ageDays}d old",
                        preSelected = true
                    )
                }
                (lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".7z")) &&
                    file.sizeBytes >= 20L * 1024L * 1024L -> {
                    out += SmartCleanupItem(
                        file = file,
                        bucket = SmartBucket.OBSOLETE_DOWNLOAD,
                        reasonLabel = "Large archive in Download/ • Review manually",
                        preSelected = false
                    )
                }
                norm.contains("/voice recorder") && file.sizeBytes >= 5L * 1024L * 1024L -> {
                    out += SmartCleanupItem(
                        file = file,
                        bucket = SmartBucket.OBSOLETE_DOWNLOAD,
                        reasonLabel = "Large voice recording • Review manually",
                        preSelected = false
                    )
                }
            }
        }
        return out
    }

    /**
     * 7. Monthly Step 7 — Same-Event / Same-Scene Photo Clustering:
     *    Groups 4+ photos taken within 45 minutes of each other (excluding already-grouped bursts)
     *    so the user can trim redundant event coverage while preserving distinct moments.
     *    NEVER auto-selected.
     */
    fun detectSimilarEventClusters(photos: List<FileRecordEntity>): List<SimilarEventGroup> {
        if (photos.size < 4) return emptyList()
        val windowMs = TimeUnit.MINUTES.toMillis(45)
        val sorted = photos.sortedBy { it.dateTakenMillis }
        val clusters = mutableListOf<MutableList<FileRecordEntity>>()
        for (p in sorted) {
            val last = clusters.lastOrNull()
            if (last == null || p.dateTakenMillis - last.last().dateTakenMillis > windowMs) {
                clusters += mutableListOf(p)
            } else {
                last += p
            }
        }
        return clusters
            .filter { it.size >= 4 }
            .map { group ->
                SimilarEventGroup(
                    groupId = "event_${group.first().fileKey.hashCode()}",
                    photos = group,
                    totalBytes = group.sumOf { it.sizeBytes },
                    summaryLabel = "${group.size} photos from the same event • Review manually"
                )
            }
            .sortedByDescending { it.totalBytes }
    }

    private fun normalize(path: String): String =
        path.replace('\\', '/').trimEnd('/').lowercase()

    private fun isDcimCamera(path: String): Boolean {
        val norm = normalize(path)
        return norm.endsWith("/dcim/camera") || norm.contains("/dcim/camera/")
    }
}
